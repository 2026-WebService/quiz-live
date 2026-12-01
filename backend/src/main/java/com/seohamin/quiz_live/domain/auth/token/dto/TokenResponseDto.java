package com.seohamin.quiz_live.domain.auth.token.dto;

public record TokenResponseDto(
        String accessToken,
        String tokenType,
        Long exprTime,
        String refreshToken
) {
}
