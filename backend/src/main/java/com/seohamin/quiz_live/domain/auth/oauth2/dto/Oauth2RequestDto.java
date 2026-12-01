package com.seohamin.quiz_live.domain.auth.oauth2.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * @param idToken 프론트에서 Google Identity Services로 받은 구글 ID 토큰
 */
public record Oauth2RequestDto(
        @NotBlank String idToken
) {
}
