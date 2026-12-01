package com.seohamin.quiz_live.global.stomp.dto;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

/**
 * STOMP CONNECT에서 JWT 검증 후 세션에 저장할 유저 정보
 * @param exp JWT 만료 시각 (epoch millis), 세션도 이 시각에 만료
 */
public record StompAuthResultDto(
        String userIdStr,
        List<SimpleGrantedAuthority> authorities,
        long exp
) {
}
