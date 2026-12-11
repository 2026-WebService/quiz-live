package com.seohamin.quiz_live.domain.replay.service;

import com.seohamin.quiz_live.domain.course.service.CourseMembershipService;
import com.seohamin.quiz_live.domain.judge.dto.JudgePriority;
import com.seohamin.quiz_live.domain.judge.dto.JudgeRequest;
import com.seohamin.quiz_live.domain.judge.dto.JudgeTestCase;
import com.seohamin.quiz_live.domain.judge.service.JudgeQueue;
import com.seohamin.quiz_live.domain.live.entity.LiveQuiz;
import com.seohamin.quiz_live.domain.live.entity.LiveSession;
import com.seohamin.quiz_live.domain.live.entity.SessionStatus;
import com.seohamin.quiz_live.domain.live.repository.LiveQuizRepository;
import com.seohamin.quiz_live.domain.live.repository.LiveSessionRepository;
import com.seohamin.quiz_live.domain.question.entity.Language;
import com.seohamin.quiz_live.domain.question.entity.Question;
import com.seohamin.quiz_live.domain.replay.dto.McqPracticeResponse;
import com.seohamin.quiz_live.domain.replay.dto.PracticeRequest;
import com.seohamin.quiz_live.domain.replay.dto.PracticeRunCreatedResponse;
import com.seohamin.quiz_live.domain.replay.dto.PracticeRunResponse;
import com.seohamin.quiz_live.domain.replay.dto.ReplayQuizResponse;
import com.seohamin.quiz_live.domain.replay.dto.ReplayResponse;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import com.seohamin.quiz_live.domain.submission.repository.SubmissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

/**
 * 다시보기 (R1 다시보기 정보, R2 다시 풀기)
 * 끝난(ENDED) 라이브 방만 다시볼 수 있다. 다시 풀기는 연습이라 DB에 저장하지 않고 라이브 결과에 영향이 없다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReplayService {

    // 다시 풀기 코드 최대 길이
    private static final int SOURCE_CODE_MAX = 65_536;

    private final LiveSessionRepository liveSessionRepository;
    private final LiveQuizRepository liveQuizRepository;
    private final SubmissionRepository submissionRepository;
    private final CourseMembershipService courseMembershipService;
    private final JudgeQueue judgeQueue;
    private final PracticeRunStore practiceRunStore;
    private final PracticeRateLimiter practiceRateLimiter;

    /**
     * R1 다시보기 정보 (멤버)
     */
    public ReplayResponse getReplay(final String userIdStr, final Long sessionId) {
        final Long userId = Long.parseLong(userIdStr);

        final LiveSession session = liveSessionRepository.findById(sessionId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        courseMembershipService.requireMember(session.getCourse().getId(), userId);
        requireViewable(session);

        // 학생이 퀴즈마다 낸 마지막 제출 (기간 수강에서 이어 풀 때 어디까지 풀었는지 보여주는 데 쓴다)
        final Map<Long, Long> mySubmissionIds = new HashMap<>();
        if (courseMembershipService.isStudent(session.getCourse().getId(), userId)) {
            for (final Object[] row : submissionRepository.findLatestIdsByStudentInSession(userId, sessionId)) {
                mySubmissionIds.put((Long) row[0], (Long) row[1]);
            }
        }

        return new ReplayResponse(
                session.getId(),
                session.getVideo().getId(),
                session.getVideo().getTitle(),
                session.getVideo().getHlsUrl(),
                session.getMode(),
                session.getStatus(),
                session.getAvailableUntil(),
                session.getEndedAt(),
                liveQuizRepository.findAllBySessionIdOrderByPositionSecAscIdAsc(sessionId).stream()
                        .map(liveQuiz -> ReplayQuizResponse.from(liveQuiz, mySubmissionIds.get(liveQuiz.getId())))
                        .toList()
        );
    }

    /**
     * R2 다시 풀기 (학생)
     * - 객관식: 정답 여부를 바로 돌려준다
     * - 코드: 연습용 우선순위로 채점 대기열에 넣고 실행 ID를 돌려준다 (결과는 R3)
     * - 그림: 화면에서 그려보기만 하므로 이 API를 쓰지 않는다
     */
    public PracticeResult practice(final String userIdStr, final Long liveQuizId, final PracticeRequest request) {
        final Long userId = Long.parseLong(userIdStr);

        final LiveQuiz liveQuiz = liveQuizRepository.findById(liveQuizId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        final LiveSession session = liveQuiz.getSession();
        final Long courseId = session.getCourse().getId();
        if (!courseMembershipService.isStudent(courseId, userId)) {
            throw new CustomException(ExceptionCode.FORBIDDEN);
        }
        requireEnded(session);

        final Question question = liveQuiz.getQuestion();
        return switch (question.getType()) {
            case MCQ -> {
                final Integer choiceIndex = request == null ? null : request.choiceIndex();
                if (choiceIndex == null || choiceIndex < 0 || choiceIndex >= question.getChoices().size()) {
                    throw new CustomException(ExceptionCode.INVALID_REQUEST);
                }
                yield new PracticeResult.Mcq(new McqPracticeResponse(choiceIndex.equals(question.getAnswerIndex())));
            }
            case CODE -> new PracticeResult.Code(startCodeRun(userId, question, request));
            case DRAWING -> throw new CustomException(ExceptionCode.INVALID_REQUEST);
        };
    }

    /**
     * R3 다시 풀기 코드 실행 결과 (본인)
     */
    public PracticeRunResponse getPracticeRun(final String userIdStr, final String practiceRunId) {
        final Long userId = Long.parseLong(userIdStr);

        // 다른 사람의 실행은 있는지도 알려주지 않는다
        final PracticeRunStore.PracticeRun run = practiceRunStore.find(practiceRunId)
                .filter(found -> found.getUserId().equals(userId))
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        if (run.isFailed()) {
            throw new CustomException(ExceptionCode.INTERNAL_SERVER_ERROR);
        }
        return new PracticeRunResponse(run.getId(), run.getStatus(), run.getResult());
    }

    private PracticeRunCreatedResponse startCodeRun(
            final Long userId,
            final Question question,
            final PracticeRequest request
    ) {
        final Language language = request == null ? null : request.language();
        final String sourceCode = request == null ? null : request.sourceCode();
        if (language == null || sourceCode == null || sourceCode.isBlank() || sourceCode.length() > SOURCE_CODE_MAX) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }
        if (!question.getLanguages().contains(language)) {
            throw new CustomException(ExceptionCode.UNSUPPORTED_LANGUAGE);
        }
        if (!practiceRateLimiter.tryAcquire(userId)) {
            throw new CustomException(ExceptionCode.TOO_MANY_REQUESTS);
        }

        // 채점 스레드에서 지연 로딩하지 않도록 테스트 케이스를 값으로 옮겨 담는다
        final JudgeRequest judgeRequest = new JudgeRequest(
                language,
                sourceCode,
                question.getTestCases().stream()
                        .map(testCase -> new JudgeTestCase(testCase.getInput(), testCase.getExpectedOutput(), testCase.isSample()))
                        .toList()
        );

        final PracticeRunStore.PracticeRun run = practiceRunStore.create(userId);
        judgeQueue.submit(judgeRequest, JudgePriority.PRACTICE, run::markRunning)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        run.markFailed();
                    } else {
                        run.markDone(result);
                    }
                });
        return new PracticeRunCreatedResponse(run.getId());
    }

    /**
     * R2 결과: 객관식은 바로(200), 코드는 접수(202)
     */
    public sealed interface PracticeResult {
        record Mcq(McqPracticeResponse response) implements PracticeResult {
        }

        record Code(PracticeRunCreatedResponse response) implements PracticeResult {
        }
    }

    // 기간 수강은 수강이 열린 뒤(진행 중이거나 끝난)부터 볼 수 있다
    private static void requireViewable(final LiveSession session) {
        if (session.isVod() && session.getStatus() != SessionStatus.WAITING) {
            return;
        }
        requireEnded(session);
    }

    private static void requireEnded(final LiveSession session) {
        if (session.getStatus() != SessionStatus.ENDED) {
            throw new CustomException(ExceptionCode.REPLAY_NOT_AVAILABLE);
        }
    }
}
