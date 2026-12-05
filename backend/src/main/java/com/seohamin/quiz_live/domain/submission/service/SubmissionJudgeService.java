package com.seohamin.quiz_live.domain.submission.service;

import com.seohamin.quiz_live.domain.judge.dto.JudgePriority;
import com.seohamin.quiz_live.domain.judge.dto.JudgeRequest;
import com.seohamin.quiz_live.domain.judge.dto.JudgeResult;
import com.seohamin.quiz_live.domain.judge.dto.JudgeStatus;
import com.seohamin.quiz_live.domain.judge.dto.JudgeTestCase;
import com.seohamin.quiz_live.domain.judge.service.JudgeQueue;
import com.seohamin.quiz_live.domain.question.entity.Question;
import com.seohamin.quiz_live.domain.submission.entity.Submission;
import com.seohamin.quiz_live.domain.submission.event.CodeSubmitted;
import com.seohamin.quiz_live.domain.submission.repository.SubmissionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;


/**
 * 코드 제출 채점 (라이브 우선순위로 JudgeQueue에 넣고 결과를 저장한다)
 * 서버가 재시작되면 채점이 끝나지 않은 제출을 다시 채점한다
 */
@Service
@Slf4j
public class SubmissionJudgeService {

    private static final String JUDGE_FAILED_MESSAGE = "채점 중 서버 오류가 발생했습니다. 다시 제출해 주세요.";

    private final SubmissionRepository submissionRepository;
    private final JudgeQueue judgeQueue;
    // 상태 변경은 트랜잭션이 걸린 프록시로 부른다 (채점 스레드에서 호출)
    private final SubmissionJudgeService self;

    public SubmissionJudgeService(
            final SubmissionRepository submissionRepository,
            final JudgeQueue judgeQueue,
            @Lazy final SubmissionJudgeService self
    ) {
        this.submissionRepository = submissionRepository;
        this.judgeQueue = judgeQueue;
        this.self = self;
    }

    /**
     * 제출 엔티티와 문제로 채점 요청을 만든다 (트랜잭션 안에서 호출)
     */
    public static JudgeRequest toJudgeRequest(final Submission submission, final Question question) {
        return new JudgeRequest(
                submission.getLanguage(),
                submission.getSourceCode(),
                question.getTestCases().stream()
                        .map(testCase -> new JudgeTestCase(testCase.getInput(), testCase.getExpectedOutput(), testCase.isSample()))
                        .toList()
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCodeSubmitted(final CodeSubmitted event) {
        enqueue(event.submissionId(), event.judgeRequest());
    }

    @EventListener(ApplicationReadyEvent.class)
    public void restoreUnfinished() {
        for (final Long submissionId : submissionRepository.findUnfinishedCodeIds(JudgeStatus.DONE)) {
            try {
                final JudgeRequest request = self.loadJudgeRequest(submissionId);
                log.info("submission judge resumed: submissionId={}", submissionId);
                enqueue(submissionId, request);
            } catch (final Exception ex) {
                log.error("submission judge restore failed: submissionId={}", submissionId, ex);
            }
        }
    }

    @Transactional(readOnly = true)
    public JudgeRequest loadJudgeRequest(final Long submissionId) {
        final Submission submission = submissionRepository.findById(submissionId).orElseThrow();
        return toJudgeRequest(submission, submission.getLiveQuiz().getQuestion());
    }

    @Transactional
    public void markRunning(final Long submissionId) {
        submissionRepository.findById(submissionId).ifPresent(Submission::startJudging);
    }

    @Transactional
    public void saveResult(final Long submissionId, final JudgeResult result) {
        submissionRepository.findById(submissionId).ifPresent(submission -> submission.applyJudgeResult(result));
    }

    @Transactional
    public void markFailed(final Long submissionId) {
        submissionRepository.findById(submissionId).ifPresent(submission -> submission.failJudging(JUDGE_FAILED_MESSAGE));
    }

    private void enqueue(final Long submissionId, final JudgeRequest request) {
        judgeQueue.submit(request, JudgePriority.LIVE, () -> self.markRunning(submissionId))
                .whenComplete((result, error) -> {
                    try {
                        if (error != null) {
                            self.markFailed(submissionId);
                        } else {
                            self.saveResult(submissionId, result);
                        }
                    } catch (final Exception ex) {
                        log.error("submission judge result save failed: submissionId={}", submissionId, ex);
                    }
                });
    }
}
