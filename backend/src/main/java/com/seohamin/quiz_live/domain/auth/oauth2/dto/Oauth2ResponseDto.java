package com.seohamin.quiz_live.domain.auth.oauth2.dto;

import com.seohamin.quiz_live.domain.auth.token.dto.TokenResponseDto;
import com.seohamin.quiz_live.domain.user.entity.Role;

/**
 * A1 로그인, A2 역할 선택 응답
 * @param role 역할을 아직 안 골랐으면 NOT_REGISTERED
 */
public record Oauth2ResponseDto(
        Role role,
        String accessToken,
        String tokenType,
        Long exprTime,
        String refreshToken
) {

    public static Oauth2ResponseDto of(final Role role, final TokenResponseDto token) {
        return new Oauth2ResponseDto(
                role,
                token.accessToken(),
                token.tokenType(),
                token.exprTime(),
                token.refreshToken()
        );
    }
}
