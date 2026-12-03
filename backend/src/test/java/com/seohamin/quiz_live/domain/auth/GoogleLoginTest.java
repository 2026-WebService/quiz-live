package com.seohamin.quiz_live.domain.auth;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.jayway.jsonpath.JsonPath;
import com.seohamin.quiz_live.domain.user.repository.UserRepository;
import com.seohamin.quiz_live.global.auth.google.client.GoogleAuthClient;
import com.seohamin.quiz_live.global.auth.jwt.JwtProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 구글 로그인 -> 역할 선택 -> API 사용 -> 토큰 재발급 흐름 확인
 * 구글 서버 통신은 목으로 대체
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class GoogleLoginTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private GoogleAuthClient googleAuthClient;

    @MockitoBean
    private RedisTemplate<String, String> redisTemplate;

    private final Map<String, String> refreshTokens = new ConcurrentHashMap<>();

    @Value("${jwt.secret}")
    private String jwtSecret;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        refreshTokens.clear();
        final ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        doAnswer(invocation -> {
            refreshTokens.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(valueOperations).set(anyString(), anyString(), any(Duration.class));
        given(valueOperations.getAndDelete(anyString()))
                .willAnswer(invocation -> refreshTokens.remove(invocation.getArgument(0)));
        given(redisTemplate.delete(anyString()))
                .willAnswer(invocation -> refreshTokens.remove(invocation.getArgument(0)) != null);

        //검증된 구글 ID 토큰 payload 흉내
        final GoogleIdToken.Payload payload = new GoogleIdToken.Payload()
                .setSubject("google-sub-1")
                .setEmail("prof@gmail.com");
        payload.set("name", "김교수");
        payload.set("picture", "https://lh3.googleusercontent.com/p.jpg");
        given(googleAuthClient.verifyIdToken(anyString())).willReturn(payload);
    }

    private String googleLogin() throws Exception {
        return mockMvc.perform(post("/api/v1/auth/oauth2/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idToken":"google-id-token"}
                                """))
                .andExpect(status().isOk())
                // 쿠키가 아니라 응답 본문으로만 토큰을 준다
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.exprTime").value(3600))
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void 첫_로그인후_역할을_선택하면_API를_쓸_수_있다() throws Exception {
        // 1) 첫 로그인시 NOT_REGISTERED로 가입됨
        final String loginResponse = googleLogin();
        assertThat((String) JsonPath.read(loginResponse, "$.role")).isEqualTo("NOT_REGISTERED");
        final String notRegisteredToken = JsonPath.read(loginResponse, "$.accessToken");

        // 2) 내 정보는 볼 수 있음
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + notRegisteredToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("prof@gmail.com"))
                .andExpect(jsonPath("$.name").value("김교수"))
                .andExpect(jsonPath("$.role").value("NOT_REGISTERED"));

        // 3) 역할 선택 전에는 다른 API 사용 불가
        mockMvc.perform(post("/api/v1/courses")
                        .header("Authorization", "Bearer " + notRegisteredToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"웹서비스개발\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_REQUIRED"));

        // 4) 교수 역할 선택하면 바뀐 역할이 담긴 토큰을 다시 받음
        final String roleResponse = mockMvc.perform(post("/api/v1/users/me/role")
                        .header("Authorization", "Bearer " + notRegisteredToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"PROFESSOR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("PROFESSOR"))
                .andReturn().getResponse().getContentAsString();
        final String professorToken = JsonPath.read(roleResponse, "$.accessToken");

        // 5) 새 토큰으로 교수 API 사용 가능
        mockMvc.perform(post("/api/v1/courses")
                        .header("Authorization", "Bearer " + professorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"웹서비스개발\"}"))
                .andExpect(status().isCreated());

        // 6) 역할은 다시 바꿀 수 없음
        mockMvc.perform(post("/api/v1/users/me/role")
                        .header("Authorization", "Bearer " + professorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"STUDENT\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROLE_ALREADY_SET"));

        // 7) 같은 구글 계정으로 다시 로그인하면 새로 가입되지 않고 역할 유지
        final long userCount = userRepository.count();
        assertThat((String) JsonPath.read(googleLogin(), "$.role")).isEqualTo("PROFESSOR");
        assertThat(userRepository.count()).isEqualTo(userCount);
    }

    @Test
    void ADMIN으로는_역할을_선택할_수_없다() throws Exception {
        final String accessToken = JsonPath.read(googleLogin(), "$.accessToken");

        mockMvc.perform(post("/api/v1/users/me/role")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void 리프레시_토큰으로_재발급하면_바뀐_역할이_반영된다() throws Exception {
        final String loginResponse = googleLogin();
        final String accessToken = JsonPath.read(loginResponse, "$.accessToken");
        final String refreshToken = JsonPath.read(loginResponse, "$.refreshToken");

        mockMvc.perform(post("/api/v1/users/me/role")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"STUDENT\"}"))
                .andExpect(status().isOk());

        final String refreshResponse = mockMvc.perform(post("/api/v1/auth/token/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk())
                // A3 응답에는 role 필드가 없다
                .andExpect(jsonPath("$.role").doesNotExist())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        // 새 액세스 토큰에는 DB의 현재 역할(STUDENT)이 들어가 있음
        final String newAccessToken = JsonPath.read(refreshResponse, "$.accessToken");
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + newAccessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("STUDENT"));
    }

    @Test
    void 사용한_리프레시_토큰은_다시_사용할_수_없다() throws Exception {
        final String refreshToken = JsonPath.read(googleLogin(), "$.refreshToken");
        final String requestBody = "{\"refreshToken\":\"" + refreshToken + "\"}";

        mockMvc.perform(post("/api/v1/auth/token/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/token/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void 로그아웃하면_리프레시_토큰을_다시_사용할_수_없다() throws Exception {
        final String loginResponse = googleLogin();
        final String accessToken = JsonPath.read(loginResponse, "$.accessToken");
        final String refreshToken = JsonPath.read(loginResponse, "$.refreshToken");
        final String requestBody = "{\"refreshToken\":\"" + refreshToken + "\"}";

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/token/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void 액세스_토큰으로는_재발급할_수_없다() throws Exception {
        final String accessToken = JsonPath.read(googleLogin(), "$.accessToken");

        mockMvc.perform(post("/api/v1/auth/token/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + accessToken + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void 리프레시_토큰은_액세스_토큰으로_쓸_수_없다() throws Exception {
        final String refreshToken = JsonPath.read(googleLogin(), "$.refreshToken");

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void 토큰이_없으면_401_UNAUTHORIZED() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.httpStatus").value("401 UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void 로그인하지_않으면_로그아웃할_수_없다() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"unused-refresh-token\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void 만료된_토큰이면_401_TOKEN_EXPIRED() throws Exception {
        final JwtProvider expiredJwtProvider = new JwtProvider(jwtSecret, -60, -60);
        final String expiredToken = expiredJwtProvider.createAccessToken(1L, "ROLE_STUDENT");

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
    }

    @Test
    void 만료된_리프레시_토큰이면_400_INVALID_TOKEN() throws Exception {
        final JwtProvider expiredJwtProvider = new JwtProvider(jwtSecret, -60, -60);
        final String expiredRefreshToken = expiredJwtProvider.createRefreshToken(1L, "expired-token-id");

        mockMvc.perform(post("/api/v1/auth/token/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + expiredRefreshToken + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void ID_토큰이_없으면_400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/oauth2/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
}
