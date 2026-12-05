package com.seohamin.quiz_live.domain.chat.dto;

import java.util.List;

/**
 * M1 채팅 기록
 * @param hasNext 이어서 읽을 메시지가 더 있으면 true (마지막 messageId를 afterId로 다시 요청)
 */
public record ChatMessageListResponse(
        List<ChatMessageResponse> messages,
        boolean hasNext
) {
}
