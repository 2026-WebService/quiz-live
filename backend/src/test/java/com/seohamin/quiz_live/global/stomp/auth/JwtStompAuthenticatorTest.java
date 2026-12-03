package com.seohamin.quiz_live.global.stomp.auth;

import com.seohamin.quiz_live.global.auth.jwt.JwtProvider;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import com.seohamin.quiz_live.global.stomp.dto.StompAuthResultDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtStompAuthenticatorTest {

    private static final String JWT_SECRET =
            "pmucswsdbjEmZ3+wEyqckRdpgSXevWrEAxq4c6ba4wanPfMvIFBkFDQNtK8IfkLRr2lejnBJ7RIGtUcWb7iZTg==";

    private JwtProvider jwtProvider;
    private JwtStompAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        jwtProvider = new JwtProvider(JWT_SECRET, 3600, 1209600);
        authenticator = new JwtStompAuthenticator(jwtProvider);
    }

    @Test
    void 유효한_액세스_토큰이면_STOMP_사용자_정보를_반환한다() {
        final String accessToken = jwtProvider.createAccessToken(7L, "ROLE_STUDENT");
        final StompHeaderAccessor accessor = connectAccessor("Bearer " + accessToken);

        final StompAuthResultDto result = authenticator.authenticateFromAccessor(accessor);

        assertThat(result.userIdStr()).isEqualTo("7");
        assertThat(result.authorities()).containsExactly(new SimpleGrantedAuthority("ROLE_STUDENT"));
        assertThat(result.exp()).isGreaterThan(System.currentTimeMillis());
    }

    @Test
    void Authorization_헤더가_없으면_UNAUTHORIZED() {
        final StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);

        assertExceptionCode(accessor, ExceptionCode.UNAUTHORIZED);
    }

    @Test
    void 리프레시_토큰으로는_STOMP에_연결할_수_없다() {
        final String refreshToken = jwtProvider.createRefreshToken(7L, "refresh-token-id");
        final StompHeaderAccessor accessor = connectAccessor("Bearer " + refreshToken);

        assertExceptionCode(accessor, ExceptionCode.UNAUTHORIZED);
    }

    @Test
    void 만료된_액세스_토큰이면_TOKEN_EXPIRED() {
        final JwtProvider expiredProvider = new JwtProvider(JWT_SECRET, -60, 1209600);
        final JwtStompAuthenticator expiredAuthenticator = new JwtStompAuthenticator(expiredProvider);
        final String expiredToken = expiredProvider.createAccessToken(7L, "ROLE_STUDENT");
        final StompHeaderAccessor accessor = connectAccessor("Bearer " + expiredToken);

        assertThatThrownBy(() -> expiredAuthenticator.authenticateFromAccessor(accessor))
                .isInstanceOf(CustomException.class)
                .satisfies(error -> assertThat(((CustomException) error).getExceptionCode())
                        .isEqualTo(ExceptionCode.TOKEN_EXPIRED));
    }

    private StompHeaderAccessor connectAccessor(final String authorization) {
        final StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", authorization);
        return accessor;
    }

    private void assertExceptionCode(
            final StompHeaderAccessor accessor,
            final ExceptionCode expected
    ) {
        assertThatThrownBy(() -> authenticator.authenticateFromAccessor(accessor))
                .isInstanceOf(CustomException.class)
                .satisfies(error -> assertThat(((CustomException) error).getExceptionCode())
                        .isEqualTo(expected));
    }
}
