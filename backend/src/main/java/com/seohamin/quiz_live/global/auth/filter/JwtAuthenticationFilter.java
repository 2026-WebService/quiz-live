package com.seohamin.quiz_live.global.auth.filter;

import com.seohamin.quiz_live.global.auth.jwt.JwtProvider;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 필터에 JWT 검증 과정 추가
 * 토큰이 없거나 검증에 실패하면 익명으로 진행됨 (인증 필요한 API는 인가 단계에서 401 처리)
 * 인증된 유저의 principal은 문자열 유저 ID
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    // 토큰이 만료된 경우 401 응답 코드를 TOKEN_EXPIRED로 주기 위해 남기는 request attribute
    public static final String AUTH_EXCEPTION_ATTRIBUTE = "authExceptionCode";

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtProvider jwtProvider;

    @Override
    protected void doFilterInternal(final HttpServletRequest request, final HttpServletResponse response, final FilterChain filterChain)
            throws ServletException, IOException {
        final String authorizationHeader = request.getHeader(HttpHeaders.AUTHORIZATION);

        //JWT를 제대로 가지고 있는지 검사, 없으면 익명으로 진행
        if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        final Claims claims;
        try {
            claims = jwtProvider.getClaims(authorizationHeader.substring(BEARER_PREFIX.length()));
        } catch (final CustomException ex) { //검증 실패시 익명으로 진행
            if (ex.getExceptionCode() == ExceptionCode.TOKEN_EXPIRED) {
                request.setAttribute(AUTH_EXCEPTION_ATTRIBUTE, ExceptionCode.TOKEN_EXPIRED);
            }
            filterChain.doFilter(request, response);
            return;
        }

        //권한 정보가 없는 토큰(리프레시 토큰)은 액세스 토큰으로 사용 불가, 익명으로 진행
        final List<SimpleGrantedAuthority> authorities = jwtProvider.getAuthorities(claims);
        if (authorities.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        //이미 JWT 검증으로 인증 완료됨
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(claims.getSubject(), null, authorities)
        );

        filterChain.doFilter(request, response);
    }
}
