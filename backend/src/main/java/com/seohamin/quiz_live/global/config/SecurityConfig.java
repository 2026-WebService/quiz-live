package com.seohamin.quiz_live.global.config;

import com.seohamin.quiz_live.domain.user.entity.Role;
import com.seohamin.quiz_live.global.auth.filter.JwtAuthenticationFilter;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import com.seohamin.quiz_live.global.exception.response.ExceptionResponse;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.NullSecurityContextRepository;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JsonMapper jsonMapper;

    @Bean
    protected SecurityFilterChain configure(final HttpSecurity httpSecurity) throws Exception {

        httpSecurity
                // CorsConfig의 corsConfigurationSource 사용
                .cors(Customizer.withDefaults())

                // JWT 사용하므로 CSRF, 폼 로그인, HTTP Basic 비활성화
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)

                // 세션 사용 X
                .securityContext(c -> c.securityContextRepository(new NullSecurityContextRepository()))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )

                .authorizeHttpRequests((authorizeHttpRequests) -> authorizeHttpRequests
                        // 로그아웃은 로그인한 유저만 사용 가능 (아래 /api/v1/auth/** 보다 먼저 검사)
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").authenticated()

                        // 인증 필요 없는 API
                        .requestMatchers(
                                "/api/swagger",
                                "/api/swagger-ui/**",
                                "/api/v1/auth/**",
                                "/ws/**" //웹소켓 대응 (STOMP CONNECT에서 인증)
                        ).permitAll()
                        // 서버 시각 (클라이언트 시계 보정용)
                        .requestMatchers(HttpMethod.GET, "/api/v1/time").permitAll()

                        // 역할 선택 전에도 쓸 수 있는 API
                        .requestMatchers(HttpMethod.GET, "/api/v1/users/me").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/users/me/role").authenticated()

                        // 어드민 API는 어드민만 사용 가능
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")

                        // 그 외 요청은 역할을 선택한 유저만 사용 가능
                        .anyRequest().hasAnyRole("STUDENT", "PROFESSOR", "ADMIN")
                )

                // 요청 헤더의 JWT 검증
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)

                // 인증 안된 사용자 접근시 401 (토큰 만료면 TOKEN_EXPIRED)
                // 권한 없는 사용자 접근시 403 (역할 선택 전이면 ROLE_REQUIRED)
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint((request, response, authException) ->
                                writeError(response,
                                        request.getAttribute(JwtAuthenticationFilter.AUTH_EXCEPTION_ATTRIBUTE) instanceof ExceptionCode code
                                                ? code
                                                : ExceptionCode.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeError(response,
                                        request.isUserInRole(Role.NOT_REGISTERED.name())
                                                ? ExceptionCode.ROLE_REQUIRED
                                                : ExceptionCode.FORBIDDEN))
                );

        return httpSecurity.build();
    }

    //공통 에러 응답 형식으로 응답
    private void writeError(final HttpServletResponse response, final ExceptionCode exceptionCode) throws IOException {
        response.setStatus(exceptionCode.getHttpStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        jsonMapper.writeValue(response.getWriter(), new ExceptionResponse(exceptionCode));
    }
}
