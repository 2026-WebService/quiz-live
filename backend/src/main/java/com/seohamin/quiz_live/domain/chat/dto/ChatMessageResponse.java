package com.seohamin.quiz_live.domain.chat.dto;

import com.seohamin.quiz_live.domain.chat.entity.ChatMessage;
import com.seohamin.quiz_live.domain.user.entity.Role;
import com.seohamin.quiz_live.domain.user.entity.User;

import java.time.Instant;

/**
 * 채팅 메시지 (M1 응답 항목, /topic/live-sessions.{sessionId}.chat 전송 형식)
 */
public record ChatMessageResponse(
        Long messageId,
        Long sessionId,
        Long senderId,
        String senderName,
        Role senderRole,
        String content,
        Instant sentAt
) {
    public static ChatMessageResponse from(final ChatMessage message) {
        final User sender = message.getSender();
        return new ChatMessageResponse(
                message.getId(),
                message.getSession().getId(),
                sender.getId(),
                // 구글 계정에 이름이 없으면 닉네임
                sender.getName() != null && !sender.getName().isBlank() ? sender.getName() : sender.getNickname(),
                sender.getRole(),
                message.getContent(),
                message.getSentAt()
        );
    }
}
