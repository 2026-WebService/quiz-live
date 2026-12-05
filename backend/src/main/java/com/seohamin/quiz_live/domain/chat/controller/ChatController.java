package com.seohamin.quiz_live.domain.chat.controller;

import com.seohamin.quiz_live.domain.chat.dto.ChatMessageListResponse;
import com.seohamin.quiz_live.domain.chat.service.ChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Chat", description = "채팅 (보내기는 STOMP /app/live-sessions/{sessionId}/chat, 받기는 /topic/live-sessions.{sessionId}.chat)")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @Operation(summary = "M1 채팅 기록 (멤버)", description = "오래된 순. 재접속하면 마지막으로 받은 messageId를 afterId로 넣어 놓친 메시지를 받는다.")
    @GetMapping("/live-sessions/{sessionId}/chat-messages")
    public ResponseEntity<ChatMessageListResponse> getMessages(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long sessionId,
            @RequestParam(required = false) final Long afterId,
            @RequestParam(required = false) final Integer size
    ) {
        return ResponseEntity.ok(chatService.getMessages(userIdStr, sessionId, afterId, size));
    }
}
