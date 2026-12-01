package com.seohamin.quiz_live.global.stomp.auth;

import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import com.seohamin.quiz_live.global.stomp.constants.StompConstants;
import com.seohamin.quiz_live.global.stomp.dto.StompAuthResultDto;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class StompSessionContext {

    /**
     * 유저의 정보를 세션에 저장하는 메서드
     * @param accessor 저장을 진행할 STOMP 메세지의 헤더 정보를 포함한 객체
     * @param stompAuthResultDto 저장할 정보가 담긴 DTO
     */
    public void store(
            final StompHeaderAccessor accessor,
            final StompAuthResultDto stompAuthResultDto
    ) {
        // 1) 유저 Principal 지정
        accessor.setUser(new UsernamePasswordAuthenticationToken(
                stompAuthResultDto.userIdStr(),
                null,
                stompAuthResultDto.authorities()
        ));

        // 2) 복원용 attributes 설정
        final Map<String, Object> attributes = accessor.getSessionAttributes();
        attributes.put(StompConstants.ATTR_USER_ID, stompAuthResultDto.userIdStr()); //유저 ID 저장
        attributes.put(StompConstants.ATTR_AUTHORITIES, stompAuthResultDto.authorities()); //유저 authorities 저장
        attributes.put(StompConstants.ATTR_EXP, stompAuthResultDto.exp()); //세션 만료시간 지정 (jwt 남은 유효 시간과 같음)
    }

    /**
     * Attributes에 존재하는 정보를 바탕으로 Principal을 복원하는 메서드
     * @param accessor 복원을 진행할 STOMP 메세지의 헤더 정보를 포함한 객체
     */
    @SuppressWarnings("unchecked")
    public void restorePrincipalFromAttributes(final StompHeaderAccessor accessor) {

        // 1) attributes에서 정보 추출
        final Map<String, Object> attributes = accessor.getSessionAttributes();
        final Object userIdObj = attributes == null ? null : attributes.get(StompConstants.ATTR_USER_ID);
        final Object authoritiesObj = attributes == null ? null : attributes.get(StompConstants.ATTR_AUTHORITIES);

        // 2) null 검사 (CONNECT에서 인증되지 않은 세션)
        if (userIdObj == null || authoritiesObj == null) {
            throw new CustomException(ExceptionCode.UNAUTHORIZED);
        }

        // 3) 원래 클래스로 캐스팅
        final String userIdStr;
        final List<SimpleGrantedAuthority> authorities;
        try {
            userIdStr = (String) userIdObj;
            authorities = (List<SimpleGrantedAuthority>) authoritiesObj;
        } catch (final ClassCastException ex) {
            throw new CustomException(ExceptionCode.UNAUTHORIZED);
        }

        // 4) Principal 설정
        accessor.setUser(new UsernamePasswordAuthenticationToken(userIdStr, null, authorities));
    }

    /**
     * 세션이 만료 되지 않았음을 보장하는 메서드
     * JWT가 만료된 시각 이후의 프레임은 TOKEN_EXPIRED
     * @param accessor 검사를 진행할 STOMP 메세지의 헤더 정보를 포함한 객체
     */
    public void assertNotExpired(final StompHeaderAccessor accessor) {

        // 1) attributes에서 정보 추출
        final Map<String, Object> attributes = accessor.getSessionAttributes();
        final Object expObj = attributes == null ? null : attributes.get(StompConstants.ATTR_EXP);

        // 2) 원래 클래스로 캐스팅
        if (!(expObj instanceof Long exp)) {
            throw new CustomException(ExceptionCode.UNAUTHORIZED);
        }

        // 3) 만료 검사
        if (System.currentTimeMillis() > exp) {
            throw new CustomException(ExceptionCode.TOKEN_EXPIRED);
        }
    }
}
