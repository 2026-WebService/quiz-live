package com.seohamin.quiz_live.global.stomp.auth;

import com.seohamin.quiz_live.global.auth.jwt.JwtProvider;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import com.seohamin.quiz_live.global.stomp.constants.StompConstants;
import com.seohamin.quiz_live.global.stomp.dto.StompAuthResultDto;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtStompAuthenticator {

    private final JwtProvider jwtProvider;

    /**
     * 들어온 STOMP 메세지를 바탕으로 JWT 검사를 하는 메서드
     * 토큰이 없거나 잘못되었으면 UNAUTHORIZED, 만료되었으면 TOKEN_EXPIRED
     * @param accessor 처리할 STOMP 메세지의 헤더 정보를 포함하는 객체
     * @return StompAuthResultDto에 담긴 유저 정보
     */
    public StompAuthResultDto authenticateFromAccessor(final StompHeaderAccessor accessor) {
        // 1) 토큰 추출
        final String token = accessor.getFirstNativeHeader(StompConstants.AUTH_HEADER);

        // 2) 토큰 null 검사, Bearer로 시작하는지 검사
        if (token == null || !token.startsWith(StompConstants.PREFIX_BEARER)) {
            throw new CustomException(ExceptionCode.UNAUTHORIZED);
        }

        // 3) 토큰 검증 (만료는 TOKEN_EXPIRED 그대로, 그 외 검증 실패는 UNAUTHORIZED)
        final Claims claims;
        try {
            claims = jwtProvider.getClaims(token.substring(StompConstants.PREFIX_BEARER.length()));
        } catch (final CustomException ex) {
            if (ex.getExceptionCode() == ExceptionCode.TOKEN_EXPIRED) {
                throw ex;
            }
            throw new CustomException(ExceptionCode.UNAUTHORIZED);
        }

        // 4) 권한 정보가 없는 토큰(리프레시 토큰)은 사용 불가
        final List<SimpleGrantedAuthority> authorities = jwtProvider.getAuthorities(claims);
        if (authorities.isEmpty()) {
            throw new CustomException(ExceptionCode.UNAUTHORIZED);
        }

        // 5) StompAuthResultDto로 리턴
        return new StompAuthResultDto(
                claims.getSubject(),
                authorities,
                claims.getExpiration().getTime()
        );
    }
}
