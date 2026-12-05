package com.seohamin.quiz_live.domain.judge.service;

import com.seohamin.quiz_live.domain.judge.config.JudgeProperties;
import com.seohamin.quiz_live.domain.judge.dto.JudgePriority;
import com.seohamin.quiz_live.domain.judge.dto.JudgeRequest;
import com.seohamin.quiz_live.domain.judge.dto.JudgeResult;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 코드 채점 대기열
 * - judge.max-concurrent개의 채점 스레드가 각자 샌드박스 slot 하나씩 맡아 순서대로 처리한다
 * - 라이브 제출(LIVE)이 다시 풀기 연습(PRACTICE)보다 먼저, 같은 우선순위는 들어온 순서대로
 *
 * 사용 예 (S1 · S2 제출 채점):
 * <pre>
 * judgeQueue.submit(request, JudgePriority.LIVE, () -> 상태를 RUNNING으로)
 *         .whenComplete((result, error) -> 결과 저장, error면 채점 실패 처리);
 * </pre>
 * 콜백은 채점 스레드에서 불리므로 오래 걸리는 일은 하지 않는다
 */
@Component
@Slf4j
public class JudgeQueue {

    private final CodeJudge codeJudge;
    private final PriorityBlockingQueue<Job> queue = new PriorityBlockingQueue<>(
            64,
            Comparator.comparing(Job::priority).thenComparingLong(Job::sequence)
    );
    private final AtomicLong sequence = new AtomicLong();
    private final List<Thread> workers = new ArrayList<>();
    // 서버 종료 중이면 true (중단된 채점을 실패로 끝내지 않는다)
    private volatile boolean shuttingDown;

    public JudgeQueue(final CodeJudge codeJudge, final JudgeProperties properties) {
        this.codeJudge = codeJudge;
        for (int slot = 0; slot < properties.getMaxConcurrent(); slot++) {
            final int workerSlot = slot;
            workers.add(Thread.ofPlatform()
                    .name("judge-worker-" + slot)
                    .daemon(true)
                    .start(() -> work(workerSlot)));
        }
    }

    /**
     * 채점 요청을 대기열에 넣는다
     * @param onStart 채점을 시작할 때 호출 (상태를 RUNNING으로 바꾸는 데 사용, null 가능)
     * @return 채점 결과, 샌드박스 오류면 예외로 끝난다
     */
    public CompletableFuture<JudgeResult> submit(
            final JudgeRequest request,
            final JudgePriority priority,
            final Runnable onStart
    ) {
        final Job job = new Job(request, priority, sequence.incrementAndGet(), onStart, new CompletableFuture<>());
        queue.add(job);
        return job.future();
    }

    // 대기 중인 채점 수 (모니터링용)
    public int waitingCount() {
        return queue.size();
    }

    @PreDestroy
    public void shutdown() {
        shuttingDown = true;
        workers.forEach(Thread::interrupt);
    }

    private void work(final int slot) {
        while (!Thread.currentThread().isInterrupted()) {
            final Job job;
            try {
                job = queue.take();
            } catch (final InterruptedException ex) {
                return;
            }
            try {
                if (job.onStart() != null) {
                    job.onStart().run();
                }
                job.future().complete(codeJudge.judge(slot, job.request()));
            } catch (final Exception ex) {
                if (shuttingDown) {
                    // 서버 종료로 중단된 채점은 끝내지 않는다 (제출은 채점 중으로 남고 재시작 후 다시 채점된다)
                    log.info("judge interrupted by shutdown: slot={}", slot);
                    return;
                }
                log.error("judge failed: slot={}, language={}", slot, job.request().language(), ex);
                job.future().completeExceptionally(ex);
            }
        }
    }

    private record Job(
            JudgeRequest request,
            JudgePriority priority,
            long sequence,
            Runnable onStart,
            CompletableFuture<JudgeResult> future
    ) {
    }
}
