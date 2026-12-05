package com.seohamin.quiz_live.domain.chat.dto;

/**
 * 채팅 보내기 (/app/live-sessions/{sessionId}/chat)
 * 검증은 서비스에서 한다 (STOMP는 @Valid 에러를 공통 형식으로 돌려주기 어려워서)
 */
public record ChatSendRequest(
        String content
) {
}
