package com.seohamin.quiz_live.domain.chat.event;

import com.seohamin.quiz_live.domain.live.websocket.LiveDestinations;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 채팅 메시지를 방 채팅 구독자에게 보내는 컴포넌트
 * 저장이 커밋된 뒤에만 보낸다 (놓친 메시지는 M1로 다시 받을 수 있게 저장된 것만 보낸다)
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ChatMessageSender {

    private final SimpMessagingTemplate simpMessagingTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(final ChatMessageSent event) {
        try {
            simpMessagingTemplate.convertAndSend(LiveDestinations.chatTopic(event.message().sessionId()), event.message());
        } catch (final Exception ex) {
            log.error("chat send failed: messageId={}", event.message().messageId(), ex);
        }
    }
}
