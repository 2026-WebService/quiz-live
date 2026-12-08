package com.seohamin.quiz_live.domain.live.event;

import com.seohamin.quiz_live.domain.live.websocket.LiveDestinations;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 라이브 방 이벤트를 방 구독자에게 보내는 컴포넌트
 * 상태 변경이 커밋된 뒤에만 보낸다 (롤백된 변경이 전송되지 않게)
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class LiveSessionEventSender {

    private final SimpMessagingTemplate simpMessagingTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(final LiveSessionEvent event) {
        try {
            simpMessagingTemplate.convertAndSend(LiveDestinations.sessionTopic(event.sessionId()), event);
        } catch (final Exception ex) {
            // 전송 실패해도 상태 변경은 이미 커밋됨, 클라이언트는 L3 스냅샷으로 다시 맞출 수 있다
            log.error("live event send failed: type={}, sessionId={}", event.type(), event.sessionId(), ex);
        }
    }
}
