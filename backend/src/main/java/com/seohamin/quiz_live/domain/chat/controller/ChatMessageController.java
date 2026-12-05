package com.seohamin.quiz_live.domain.chat.controller;

import com.seohamin.quiz_live.domain.chat.dto.ChatSendRequest;
import com.seohamin.quiz_live.domain.chat.service.ChatService;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import com.seohamin.quiz_live.global.stomp.error.StompErrorSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.convert.ConversionFailedException;
import org.springframework.messaging.converter.MessageConversionException;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.handler.invocation.MethodArgumentResolutionException;
import org.springframework.stereotype.Controller;

import java.security.Principal;

/**
 * 채팅 보내기 (STOMP SEND /app/live-sessions/{sessionId}/chat)
 * 에러는 보낸 사람의 /user/queue/errors로 공통 에러 형식으로 보낸다
 */
@Controller
@RequiredArgsConstructor
@Slf4j
public class ChatMessageController {

    private final ChatService chatService;
    private final StompErrorSender stompErrorSender;

    @MessageMapping("/live-sessions/{sessionId}/chat")
    public void send(
            @DestinationVariable final Long sessionId,
            @Payload final ChatSendRequest request,
            final Principal principal
    ) {
        chatService.send(principal.getName(), sessionId, request == null ? null : request.content());
    }

    @MessageExceptionHandler(CustomException.class)
    public void handleCustomException(final CustomException ex, final Principal principal) {
        stompErrorSender.toUser(principal, ex.getExceptionCode());
    }

    // JSON 형식 오류, 경로의 sessionId가 숫자가 아님 등
    @MessageExceptionHandler({
            MessageConversionException.class,
            MethodArgumentResolutionException.class,
            ConversionFailedException.class
    })
    public void handleInvalidRequest(final Exception ex, final Principal principal) {
        stompErrorSender.toUser(principal, ExceptionCode.INVALID_REQUEST);
    }

    @MessageExceptionHandler(Exception.class)
    public void handleException(final Exception ex, final Principal principal) {
        log.error("chat send error: {}", ex.getMessage(), ex);
        stompErrorSender.toUser(principal, ExceptionCode.INTERNAL_SERVER_ERROR);
    }
}
