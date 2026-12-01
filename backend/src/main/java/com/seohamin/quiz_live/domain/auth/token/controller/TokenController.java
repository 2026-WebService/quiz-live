package com.seohamin.quiz_live.domain.auth.token.controller;

import com.seohamin.quiz_live.domain.auth.token.dto.RefreshTokenRequestDto;
import com.seohamin.quiz_live.domain.auth.token.dto.TokenResponseDto;
import com.seohamin.quiz_live.domain.auth.token.service.TokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "로그인·토큰")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class TokenController {

    private final TokenService tokenService;

    @Operation(summary = "토큰 재발급", description = "리프레시 토큰으로 액세스 토큰과 리프레시 토큰을 새로 발급한다.")
    @PostMapping("/auth/token/refresh")
    public ResponseEntity<TokenResponseDto> refreshToken(
            @Valid @RequestBody final RefreshTokenRequestDto refreshTokenRequestDto
    ) {
        return ResponseEntity.ok(tokenService.refreshToken(refreshTokenRequestDto));
    }

    @Operation(summary = "로그아웃", description = "리프레시 토큰을 폐기한다. 프론트는 보관한 토큰을 지운다.")
    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal final String userIdStr,
            @Valid @RequestBody final RefreshTokenRequestDto refreshTokenRequestDto
    ) {
        tokenService.logout(userIdStr, refreshTokenRequestDto);
        return ResponseEntity.noContent().build();
    }
}
