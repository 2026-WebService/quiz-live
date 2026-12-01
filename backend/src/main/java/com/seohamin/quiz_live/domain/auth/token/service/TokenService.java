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
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TokenService {

    //리프레시 토큰 ID(jti) -> 유저 ID
    private static String refreshTokenKey(final String tokenId){ return "quiz-live:refresh-token:" + tokenId; }

    private final JwtProvider jwtProvider;
    private final UserService userService;
    private final RedisTemplate<String, String> redisTemplate;

    /**
     * 유저 ID와 role로 액세스 토큰, 리프레시 토큰을 발급하는 메서드
     * 리프레시 토큰은 로그아웃 · 재발급 때 폐기할 수 있도록 Redis에 저장한다
     * @param userId 유저 ID
     * @param role 유저 role
     * @return 발급된 JWT
     */
    public TokenResponseDto createTokens(final Long userId, final Role role) {

        // 1) 리프레시 토큰 발급
        final String tokenId = UUID.randomUUID().toString();
        final String refreshToken = jwtProvider.createRefreshToken(userId, tokenId);

        // 2) 리프레시 토큰 만료 시간만큼 Redis에 저장
        redisTemplate.opsForValue().set(
                refreshTokenKey(tokenId),
                userId.toString(),
                Duration.ofSeconds(jwtProvider.getRefreshTokenExpirationSeconds())
        );

        return new TokenResponseDto(
                jwtProvider.createAccessToken(userId, role.getKey()),
                jwtProvider.getTokenType(),
                jwtProvider.getAccessTokenExpirationSeconds(),
                refreshToken
        );
    }

    /**
     * 리프레시 토큰으로 JWT를 재발급하는 메서드
     * 사용한 리프레시 토큰은 Redis에서 폐기하므로 한 번만 쓸 수 있다
     * 새 액세스 토큰에는 DB의 현재 role을 넣는다
     * @param refreshTokenRequestDto 리프레시 토큰 담겨있는 DTO
     * @return 재발급된 JWT
     */
    @Transactional(readOnly = true)
    public TokenResponseDto refreshToken(final RefreshTokenRequestDto refreshTokenRequestDto) {

        // 1) 토큰 검증
        final Claims claims = getRefreshTokenClaims(refreshTokenRequestDto.refreshToken());

        // 2) Redis에서 꺼내면서 폐기, 없으면 로그아웃했거나 이미 사용한 토큰
        final String storedUserId = redisTemplate.opsForValue().getAndDelete(refreshTokenKey(claims.getId()));
        if (storedUserId == null || !storedUserId.equals(claims.getSubject())) {
            throw new CustomException(ExceptionCode.INVALID_TOKEN);
        }

        // 3) 유저 조회
        final User user = userService.getUserEntity(Long.parseLong(claims.getSubject()));

        // 4) 토큰 재발급
        return createTokens(user.getId(), user.getRole());
    }

    /**
     * 로그아웃하는 메서드
     * 리프레시 토큰을 Redis에서 폐기한다
     * @param userIdStr 문자열 유저 ID (JWT의 sub)
     * @param refreshTokenRequestDto 리프레시 토큰 담겨있는 DTO
     */
    public void logout(final String userIdStr, final RefreshTokenRequestDto refreshTokenRequestDto) {

        // 1) 토큰 검증
        final Claims claims = getRefreshTokenClaims(refreshTokenRequestDto.refreshToken());

        // 2) 본인의 리프레시 토큰인지 확인
        if (!claims.getSubject().equals(userIdStr)) {
            throw new CustomException(ExceptionCode.INVALID_TOKEN);
        }

        // 3) Redis에서 폐기
        redisTemplate.delete(refreshTokenKey(claims.getId()));
    }

    /**
     * 리프레시 토큰을 검증하고 claims를 꺼내는 메서드
     * 만료 · 위조 · 액세스 토큰 · ID 없는 토큰은 모두 INVALID_TOKEN
     */
    private Claims getRefreshTokenClaims(final String refreshToken) {
        final Claims claims;
        try {
            claims = jwtProvider.getClaims(refreshToken);
        } catch (final CustomException ex) {
            throw new CustomException(ExceptionCode.INVALID_TOKEN);
        }

        // 권한 정보가 있으면 액세스 토큰이므로 거절
        if (!jwtProvider.getAuthorities(claims).isEmpty() || claims.getId() == null) {
            throw new CustomException(ExceptionCode.INVALID_TOKEN);
        }

        return claims;
    }
}
