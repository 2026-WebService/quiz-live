package com.seohamin.quiz_live.domain.auth.token.service;

import com.seohamin.quiz_live.domain.auth.token.dto.RefreshTokenRequestDto;
import com.seohamin.quiz_live.domain.auth.token.dto.TokenResponseDto;
import com.seohamin.quiz_live.domain.user.entity.Role;
import com.seohamin.quiz_live.domain.user.entity.User;
import com.seohamin.quiz_live.domain.user.service.UserService;
import com.seohamin.quiz_live.global.auth.jwt.JwtProvider;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TokenService {

    private final JwtProvider jwtProvider;
    private final UserService userService;

    /**
     * 유저 ID와 role로 액세스 토큰, 리프레시 토큰을 발급하는 메서드
     * @param userId 유저 ID
     * @param role 유저 role
     * @return 발급된 JWT
     */
    public TokenResponseDto createTokens(final Long userId, final Role role) {
        return new TokenResponseDto(
                jwtProvider.createAccessToken(userId, role.getKey()),
                jwtProvider.getTokenType(),
                jwtProvider.getAccessTokenExpirationSeconds(),
                jwtProvider.createRefreshToken(userId)
        );
    }

    /**
     * 리프레시 토큰으로 JWT를 재발급하는 메서드
     * 새 액세스 토큰에는 DB의 현재 role을 넣는다
     * @param refreshTokenRequestDto 리프레시 토큰 담겨있는 DTO
     * @return 재발급된 JWT
     */
    @Transactional(readOnly = true)
    public TokenResponseDto refreshToken(final RefreshTokenRequestDto refreshTokenRequestDto) {

        // 1) 토큰 검증 (만료된 리프레시 토큰도 INVALID_TOKEN)
        final Claims claims;
        try {
            claims = jwtProvider.getClaims(refreshTokenRequestDto.refreshToken());
        } catch (final CustomException ex) {
            throw new CustomException(ExceptionCode.INVALID_TOKEN);
        }

        // 2) 권한 정보가 있으면 액세스 토큰이므로 거절
        if (!jwtProvider.getAuthorities(claims).isEmpty()) {
            throw new CustomException(ExceptionCode.INVALID_TOKEN);
        }

        // 3) 유저 조회
        final User user = userService.getUserEntity(Long.parseLong(claims.getSubject()));

        // 4) 토큰 재발급
        return createTokens(user.getId(), user.getRole());
    }
}
