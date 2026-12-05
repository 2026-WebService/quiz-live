package com.seohamin.quiz_live.domain.live.scheduler;

import com.seohamin.quiz_live.domain.live.entity.SessionStatus;
import com.seohamin.quiz_live.domain.live.event.LiveSessionCreated;
import com.seohamin.quiz_live.domain.live.event.LiveSessionEvent;
import com.seohamin.quiz_live.domain.live.repository.LiveSessionRepository;
import com.seohamin.quiz_live.domain.live.service.LiveSessionService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;

/**
 * 라이브 방 자동 진행 예약 (예약 시작 · 퀴즈 출제 · 마감 · 이어서 재생 · 수업 종료)
 * - 방 상태가 바뀌면(방 이벤트가 커밋되면) 다음에 할 일의 시각을 다시 계산해서 예약한다 (방마다 예약 1개)
 * - 예약 시각이 되면 LiveSessionService.advance로 처리하고 다시 예약한다
 * - 서버가 재시작되면 진행 중인 방을 다시 예약한다 (시각이 이미 지났으면 바로 처리)
 * 실제로 할 일은 advance가 방을 잠근 뒤 다시 계산하므로, 예약이 늦거나 겹쳐도 상태가 틀어지지 않는다
 */
@Component
@Slf4j
public class LiveSessionScheduler {

    // 자동 진행할 일이 있을 수 있는 방 (예약 시작을 기다리는 WAITING 포함)
    private static final List<SessionStatus> IN_PROGRESS = List.of(
            SessionStatus.WAITING, SessionStatus.PLAYING, SessionStatus.QUIZ_OPEN, SessionStatus.QUIZ_CLOSED
    );
    // 처리 중 오류가 나면 바로 반복하지 않고 잠시 뒤 다시 시도한다
    private static final Duration RETRY_DELAY = Duration.ofSeconds(1);

    private final LiveSessionService liveSessionService;
    private final LiveSessionRepository liveSessionRepository;

    // 웹소켓 설정이 만드는 TaskScheduler 빈과 섞이지 않도록 전용 스케줄러를 쓴다
    private final ThreadPoolTaskScheduler taskScheduler;

    // 방 ID → 예약된 작업
    private final Map<Long, ScheduledFuture<?>> wakeups = new HashMap<>();

    public LiveSessionScheduler(
            final LiveSessionService liveSessionService,
            final LiveSessionRepository liveSessionRepository
    ) {
        this.liveSessionService = liveSessionService;
        this.liveSessionRepository = liveSessionRepository;

        this.taskScheduler = new ThreadPoolTaskScheduler();
        this.taskScheduler.setPoolSize(2);
        this.taskScheduler.setThreadNamePrefix("live-session-");
        this.taskScheduler.initialize();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSessionEvent(final LiveSessionEvent event) {
        // 커밋 직후 스레드에서 DB를 다시 읽지 않도록 별도 스레드에서 계산한다
        taskScheduler.execute(() -> reschedule(event.sessionId(), null));
    }

    // 방이 생성되면 예약 시작을 예약한다
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSessionCreated(final LiveSessionCreated event) {
        taskScheduler.execute(() -> reschedule(event.sessionId(), null));
    }

    @EventListener(ApplicationReadyEvent.class)
    public void restoreInProgressSessions() {
        for (final Long sessionId : liveSessionRepository.findIdsByStatusIn(IN_PROGRESS)) {
            taskScheduler.execute(() -> reschedule(sessionId, null));
        }
    }

    @PreDestroy
    public void shutdown() {
        taskScheduler.shutdown();
    }

    private void wake(final Long sessionId) {
        Instant notBefore = null;
        try {
            liveSessionService.advance(sessionId);
        } catch (final Exception ex) {
            log.error("live session auto step failed: sessionId={}", sessionId, ex);
            notBefore = Instant.now().plus(RETRY_DELAY);
        }
        reschedule(sessionId, notBefore);
    }

    // 다음에 할 일의 시각으로 예약을 바꾼다, 할 일이 없으면 예약을 지운다
    // 읽기와 예약을 한 번에 처리해서, 나중에 실행된 계산(더 최신 상태)이 항상 마지막 예약이 되게 한다
    private void reschedule(final Long sessionId, final Instant notBefore) {
        synchronized (wakeups) {
            final Instant dueAt;
            try {
                dueAt = liveSessionService.nextAutoStepAt(sessionId);
            } catch (final Exception ex) {
                log.error("live session auto step planning failed: sessionId={}", sessionId, ex);
                return;
            }

            final ScheduledFuture<?> previous = wakeups.remove(sessionId);
            if (previous != null) {
                // 지금 실행 중인 작업 자신일 수 있으므로 중단(interrupt)하지 않는다
                previous.cancel(false);
            }
            if (dueAt != null) {
                final Instant at = notBefore != null && notBefore.isAfter(dueAt) ? notBefore : dueAt;
                wakeups.put(sessionId, taskScheduler.schedule(() -> wake(sessionId), at));
            }
        }
    }
}
