package com.seohamin.quiz_live.domain.live.websocket;

/**
 * 라이브 방 STOMP 주소
 * RabbitMQ STOMP는 /topic/ 뒤에 '/'를 더 쓸 수 없어서 '.'으로 구분한다
 */
public final class LiveDestinations {

    private LiveDestinations() {}

    public static final String SESSION_TOPIC_PREFIX = "/topic/live-sessions.";
    public static final String CHAT_SUFFIX = ".chat";

    // 방 상태 · 재생 · 퀴즈 이벤트
    public static String sessionTopic(final Long sessionId) {
        return SESSION_TOPIC_PREFIX + sessionId;
    }

    // 채팅 메시지
    public static String chatTopic(final Long sessionId) {
        return SESSION_TOPIC_PREFIX + sessionId + CHAT_SUFFIX;
    }
}
