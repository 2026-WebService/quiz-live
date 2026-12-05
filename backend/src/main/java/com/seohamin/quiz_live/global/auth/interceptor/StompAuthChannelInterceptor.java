package com.seohamin.quiz_live.global.auth.interceptor;

import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import com.seohamin.quiz_live.global.stomp.auth.JwtStompAuthenticator;
import com.seohamin.quiz_live.global.stomp.auth.StompSessionContext;
import com.seohamin.quiz_live.global.stomp.constants.StompConstants;
import com.seohamin.quiz_live.global.stomp.dto.StompAuthResultDto;
import com.seohamin.quiz_live.global.stomp.error.StompErrorSender;
import com.seohamin.quiz_live.global.stomp.subscription.StompSubscriptionValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Stomp 통신 과정에서 인증 인가를 처리하는 메서드
 * CONNECT에서만 JWT를 통한 인증 후 세션 인증한다.
 * 이후 과정에서는 JWT를 사용하지 않음.
 * 세션 인증시 JWT와 같은 만료 시간을 설정해서 JWT가 만료 되면 세션도 함께 만료 되게 함
 * SUBSCRIBE · SEND는 주소별 권한도 검사한다
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtStompAuthenticator jwtStompAuthenticator;
    private final StompSessionContext stompSessionContext;
    private final StompErrorSender stompErrorSender;
    private final List<StompSubscriptionValidator> subscriptionValidators;

    @Override
    public Message<?> preSend(
            final Message<?> message,
            final MessageChannel channel
    ){
        // 원본 메세지의 헤더를 직접 수정해야 CONNECT에서 지정한 유저가 세션에 등록됨 (/user/** 전송에 필요)
        // wrap()은 복사본을 만들어서 setUser가 원본에 반영되지 않음
        final StompHeaderAccessor existing = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        final StompHeaderAccessor accessor = existing != null ? existing : StompHeaderAccessor.wrap(message);

        try {
            // 0) HEARTBEAT 예외처리
            if(accessor.getCommand() == null) {
                return message;
            }

            //STOMP가 Connect 단계일 경우
            if (StompCommand.CONNECT.equals(accessor.getCommand())) {

                // 1) jwt인증
                final StompAuthResultDto stompAuthResultDto = jwtStompAuthenticator.authenticateFromAccessor(accessor);

                // 2) 세션에 정보 저장
                stompSessionContext.store(accessor, stompAuthResultDto);

                // 3) 접속 로깅
                log.info("STOMP CONNECT by userId: {}, sessionId: {}", stompAuthResultDto.userIdStr(), accessor.getSessionId());

                // 4) 메세지에 내용 저장을 확실히 하기 위해서 새로운 메세지로 리턴
                return MessageBuilder.createMessage(message.getPayload(), accessor.getMessageHeaders());
            }

            //연결 종료는 검사하지 않음 (만료된 세션도 정상적으로 끊을 수 있게)
            if (StompCommand.DISCONNECT.equals(accessor.getCommand())) {
                return message;
            }

            //STOMP가 Connect 단계가 아닌 다른 모든 경우에는 JWT검사 X
            // 1) 세션이 인증 되어있는지 검사
            //Principal이 없다면 attributes에서 복원
            if (accessor.getUser() == null) {
                // 인증 안되어있으면 예외 터짐
                stompSessionContext.restorePrincipalFromAttributes(accessor);
            }

            // 2) 세션 만료 시간 검사 (만료시 CustomException 터짐)
            stompSessionContext.assertNotExpired(accessor);

            // 3) 주소별 권한 검사
            if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
                assertSubscribable(accessor);
            }
            if (StompCommand.SEND.equals(accessor.getCommand())) {
                assertSendable(accessor);
            }

            return MessageBuilder.createMessage(message.getPayload(), accessor.getMessageHeaders());
        }
        //에러 메세지를 따로 보내기 위함
        catch (final CustomException ex){
            log.warn("STOMP client error: {}, sessionId: {}", ex.getExceptionCode().name(), accessor.getSessionId());
            sendError(accessor, ex.getExceptionCode());
            return null;
        }
        catch (final Exception ex) {
            log.error("STOMP client error: {}", ex.getMessage(), ex);
            sendError(accessor, ExceptionCode.INTERNAL_SERVER_ERROR);
            return null;
        }
    }

    /**
     * 구독 권한 검사
     * 개인 에러 큐 외에는 담당 Validator가 있는 주소만 구독 가능 (예: 라이브 방은 수업 멤버만)
     */
    private void assertSubscribable(final StompHeaderAccessor accessor) {
        final String destination = accessor.getDestination();
        if (destination == null) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }
        if (StompConstants.DEST_USER_ERROR_QUEUE.equals(destination)) {
            return;
        }

        final StompSubscriptionValidator validator = subscriptionValidators.stream()
                .filter(v -> v.supports(destination))
                .findFirst()
                .orElseThrow(() -> new CustomException(ExceptionCode.FORBIDDEN));
        validator.validate(destination, accessor.getUser().getName());
    }

    /**
     * 전송 권한 검사
     * 클라이언트는 /app/** 로만 보낼 수 있다 (/topic 등 브로커로 직접 보내서 방 이벤트를 위조하지 못하게)
     */
    private void assertSendable(final StompHeaderAccessor accessor) {
        final String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith(StompConstants.APP_DESTINATION_PREFIX)) {
            throw new CustomException(ExceptionCode.FORBIDDEN);
        }
    }

    /**
     * 인증된 세션이면 /user/queue/errors로, 아니면 ERROR 프레임으로 에러를 보내는 메서드
     */
    private void sendError(final StompHeaderAccessor accessor, final ExceptionCode exceptionCode) {
        // 1) 세션 아이디 없으면 종료
        final String sessionId = accessor.getSessionId();
        if (sessionId == null) {
            return;
        }

        // 2) CONNECT 실패 등 인증 전이면 ERROR 프레임 (연결 종료)
        if (StompCommand.CONNECT.equals(accessor.getCommand()) || accessor.getUser() == null) {
            stompErrorSender.toSession(sessionId, exceptionCode);
            return;
        }

        // 3) 인증된 세션이면 개인 에러 큐로 전송
        stompErrorSender.toUser(accessor.getUser(), exceptionCode);
    }
}
