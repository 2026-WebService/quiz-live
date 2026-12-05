package com.seohamin.quiz_live.domain.replay.service;

import com.seohamin.quiz_live.domain.judge.dto.JudgeResult;
import com.seohamin.quiz_live.domain.judge.dto.JudgeStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 다시 풀기 코드 실행 결과 임시 보관 (DB에 저장하지 않는다)
 * 끝난 결과는 10분 뒤에 지운다. 서버가 재시작되면 사라진다 (R3에서 404)
 */
@Component
public class PracticeRunStore {

    private static final Duration KEEP_AFTER_DONE = Duration.ofMinutes(10);
    // 끝나지 않은 채로 오래 남은 것(채점 오류 등)도 정리
    private static final Duration KEEP_MAX = Duration.ofHours(1);

    private final Map<String, PracticeRun> runs = new ConcurrentHashMap<>();

    public PracticeRun create(final Long userId) {
        evictExpired();
        final PracticeRun run = new PracticeRun(UUID.randomUUID().toString(), userId, Instant.now());
        runs.put(run.id, run);
        return run;
    }

    public Optional<PracticeRun> find(final String id) {
        evictExpired();
        return Optional.ofNullable(runs.get(id));
    }

    private void evictExpired() {
        final Instant now = Instant.now();
        runs.values().removeIf(run -> run.createdAt.plus(KEEP_MAX).isBefore(now)
                || (run.finishedAt != null && run.finishedAt.plus(KEEP_AFTER_DONE).isBefore(now)));
    }

    /**
     * 실행 하나의 상태 (채점 스레드가 바꾸고 요청 스레드가 읽는다)
     */
    public static final class PracticeRun {
        private final String id;
        private final Long userId;
        private final Instant createdAt;
        private volatile JudgeStatus status = JudgeStatus.PENDING;
        private volatile JudgeResult result;
        private volatile boolean failed;
        private volatile Instant finishedAt;

        private PracticeRun(final String id, final Long userId, final Instant createdAt) {
            this.id = id;
            this.userId = userId;
            this.createdAt = createdAt;
        }

        public String getId() {
            return id;
        }

        public Long getUserId() {
            return userId;
        }

        public JudgeStatus getStatus() {
            return status;
        }

        public JudgeResult getResult() {
            return result;
        }

        public boolean isFailed() {
            return failed;
        }

        void markRunning() {
            this.status = JudgeStatus.RUNNING;
        }

        void markDone(final JudgeResult result) {
            this.result = result;
            this.finishedAt = Instant.now();
            this.status = JudgeStatus.DONE;
        }

        void markFailed() {
            this.failed = true;
            this.finishedAt = Instant.now();
            this.status = JudgeStatus.DONE;
        }
    }
}
