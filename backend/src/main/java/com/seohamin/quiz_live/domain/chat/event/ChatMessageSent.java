package com.seohamin.quiz_live.domain.chat.event;

import com.seohamin.quiz_live.domain.chat.dto.ChatMessageResponse;

/**
 * 채팅 저장 완료 (커밋되면 방 채팅 구독자에게 보낸다)
 */
public record ChatMessageSent(ChatMessageResponse message) {
}
