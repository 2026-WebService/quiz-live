package com.seohamin.quiz_live.global.stomp.error;

import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import com.seohamin.quiz_live.global.exception.response.ExceptionResponse;
import com.seohamin.quiz_live.global.stomp.constants.StompConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.Principal;

/**
 * STOMP 에러를 공통 에러 형식(ExceptionResponse)으로 보내는 컴포넌트
 */
@Component
@RequiredArgsConstructor
public class StompErrorSender {

    //순환 참조 방지 지연 주입
    @Qualifier("clientOutboundChannel")
    private final ObjectProvider<MessageChannel> clientOutboundChannel;
    //순환 참조 방지 지연 주입
    private final ObjectProvider<SimpMessagingTemplate> simpMessagingTemplate;

    private final JsonMapper jsonMapper;

    /**
     * 세션에 STOMP ERROR 프레임을 보내는 메서드 (클라이언트 연결이 끊긴다)
     * 아직 인증되지 않은 CONNECT 실패에 사용
     * @param sessionId 오류 메세지 보낼 세션 ID
     * @param exceptionCode 오류 코드
     */
    public void toSession(
            final String sessionId,
            final ExceptionCode exceptionCode
    ){
        // 1) 메세지 헤더 설정
        final StompHeaderAccessor error = StompHeaderAccessor.create(StompCommand.ERROR);
        error.setSessionId(sessionId);
        error.setMessage(exceptionCode.name());
        error.setLeaveMutable(true);

        // 2) 메세지 본문 설정
        final Message<byte[]> payload = MessageBuilder
                .withPayload(jsonMapper.writeValueAsString(new ExceptionResponse(exceptionCode)).getBytes(StandardCharsets.UTF_8))
                .copyHeaders(error.getMessageHeaders())
                .build();

        // 3) 메세지 전송
        clientOutboundChannel.getObject()
                .send(payload);
    }

    /**
     * 유저에게 에러 발송하는 메서드 (/user/queue/errors)
     * 인증된 세션에서 난 에러에 사용
     * @param principal 에러 낸 유저 정보
     * @param exceptionCode 오류 코드
     */
    public void toUser(
            final Principal principal,
            final ExceptionCode exceptionCode
    ) {
        // 1) 유저 정보 없는 경우 에러 보내지 않음
        if (principal == null){
            return;
        }

        // 2) 오류 메세지 전송
        simpMessagingTemplate.getObject()
                .convertAndSendToUser(principal.getName(), StompConstants.DEST_ERROR_QUEUE, new ExceptionResponse(exceptionCode));
    }
}
