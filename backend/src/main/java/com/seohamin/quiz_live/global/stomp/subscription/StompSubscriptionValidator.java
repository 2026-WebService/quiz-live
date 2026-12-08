package com.seohamin.quiz_live.global.stomp.subscription;

/**
 * STOMP SUBSCRIBE 권한 검사
 * 각 도메인이 자기 구독 주소를 맡아서 구현한다 (예: 라이브 방 멤버만 방 이벤트 구독)
 * 어떤 구현도 맡지 않는 주소는 구독을 거부한다
 */
public interface StompSubscriptionValidator {

    /**
     * 이 구현이 검사하는 구독 주소인지
     */
    boolean supports(String destination);

    /**
     * 구독 권한 검사, 권한이 없으면 CustomException
     * @param userIdStr STOMP 세션의 유저 ID
     */
    void validate(String destination, String userIdStr);
}
