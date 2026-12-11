package com.seohamin.quiz_live.domain.submission.service;

import com.seohamin.quiz_live.domain.course.service.CourseMembershipService;
import com.seohamin.quiz_live.domain.judge.dto.JudgeStatus;
import com.seohamin.quiz_live.domain.judge.dto.Verdict;
import com.seohamin.quiz_live.domain.live.entity.LiveQuiz;
import com.seohamin.quiz_live.domain.live.entity.SessionStatus;
import com.seohamin.quiz_live.domain.live.repository.LiveQuizRepository;
import com.seohamin.quiz_live.domain.question.entity.Question;
import com.seohamin.quiz_live.domain.question.entity.QuestionType;
import com.seohamin.quiz_live.domain.submission.dto.DrawingDetail;
import com.seohamin.quiz_live.domain.submission.dto.QuizResultsResponse;
import com.seohamin.quiz_live.domain.submission.dto.ReviewRequest;
import com.seohamin.quiz_live.domain.submission.dto.SubmissionCreatedResponse;
import com.seohamin.quiz_live.domain.submission.dto.SubmissionDetailResponse;
import com.seohamin.quiz_live.domain.submission.dto.SubmissionRequest;
import com.seohamin.quiz_live.domain.submission.dto.SubmissionResultResponse;
import com.seohamin.quiz_live.domain.submission.dto.SubmissionSummaryResponse;
import com.seohamin.quiz_live.domain.submission.entity.Submission;
import com.seohamin.quiz_live.domain.submission.event.CodeSubmitted;
import com.seohamin.quiz_live.domain.submission.repository.SubmissionRepository;
import com.seohamin.quiz_live.domain.user.entity.User;
import com.seohamin.quiz_live.domain.user.repository.UserRepository;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 라이브 퀴즈 답안 제출 · 결과 (S1 ~ S8)
 * - 마감 전까지 여러 번 제출할 수 있고 학생의 마지막 제출이 최종이다
 * - 마감 판단은 서버가 요청을 받은 시각 기준 (코드 채점이 마감 뒤에 끝나도 유효)
 * - 객관식 · 그림은 바로 DONE, 코드는 채점 대기열에서 채점한다 (SubmissionJudgeService)
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SubmissionService {

    // 그림 이미지 최대 크기
    private static final long DRAWING_MAX_BYTES = 5L * 1024 * 1024;
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private final SubmissionRepository submissionRepository;
    private final LiveQuizRepository liveQuizRepository;
    private final UserRepository userRepository;
    private final CourseMembershipService courseMembershipService;
    private final DrawingStorage drawingStorage;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * S1 객관식 · 코드 답안 제출 (학생)
     */
    @Transactional
    public SubmissionCreatedResponse submit(
            final String userIdStr,
            final Long liveQuizId,
            final SubmissionRequest request
    ) {
        final Long userId = Long.parseLong(userIdStr);
        final Instant now = now();

        final LiveQuiz liveQuiz = getOpenQuizForStudent(userId, liveQuizId, now);
        final Question question = liveQuiz.getQuestion();
        final User student = getUser(userId);

        return switch (question.getType()) {
            case MCQ -> {
                final Integer choiceIndex = request == null ? null : request.choiceIndex();
                if (choiceIndex == null || choiceIndex < 0 || choiceIndex >= question.getChoices().size()) {
                    throw new CustomException(ExceptionCode.INVALID_REQUEST);
                }
                final Submission submission = submissionRepository.save(Submission.mcq(
                        liveQuiz, student, choiceIndex, choiceIndex.equals(question.getAnswerIndex()), now
                ));
                yield SubmissionCreatedResponse.from(submission);
            }
            case CODE -> {
                if (request == null || request.language() == null || request.sourceCode() == null
                        || request.sourceCode().isBlank() || request.sourceCode().length() > Submission.SOURCE_CODE_MAX) {
                    throw new CustomException(ExceptionCode.INVALID_REQUEST);
                }
                if (!question.getLanguages().contains(request.language())) {
                    throw new CustomException(ExceptionCode.UNSUPPORTED_LANGUAGE);
                }
                final Submission submission = submissionRepository.save(Submission.code(
                        liveQuiz, student, request.language(), request.sourceCode(), question.getTestCases().size(), now
                ));
                // 커밋된 뒤에 채점 대기열에 넣는다
                eventPublisher.publishEvent(new CodeSubmitted(
                        submission.getId(), SubmissionJudgeService.toJudgeRequest(submission, question)
                ));
                yield SubmissionCreatedResponse.from(submission);
            }
            // 그림은 multipart로 보낸다
            case DRAWING -> throw new CustomException(ExceptionCode.INVALID_REQUEST);
        };
    }

    /**
     * S1 그림 답안 제출 (학생, multipart image: PNG)
     */
    @Transactional
    public SubmissionCreatedResponse submitDrawing(
            final String userIdStr,
            final Long liveQuizId,
            final MultipartFile image
    ) {
        final Long userId = Long.parseLong(userIdStr);
        final Instant now = now();

        final LiveQuiz liveQuiz = getOpenQuizForStudent(userId, liveQuizId, now);
        if (liveQuiz.getQuestion().getType() != QuestionType.DRAWING) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }
        final byte[] png = readPng(image);

        final Submission submission = submissionRepository.save(Submission.drawing(liveQuiz, getUser(userId), now));
        final String imagePath = drawingStorage.save(submission.getId(), png);
        submission.updateImagePath(imagePath);
        // 커밋에 실패하면 저장한 그림도 지운다
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(final int status) {
                if (status != STATUS_COMMITTED) {
                    drawingStorage.delete(imagePath);
                }
            }
        });
        return SubmissionCreatedResponse.from(submission);
    }

    /**
     * S2 코드 채점 결과 (본인, 폴링)
     */
    public SubmissionResultResponse getResult(final String userIdStr, final Long submissionId) {
        final Submission submission = getSubmission(submissionId);
        requireOwner(submission, Long.parseLong(userIdStr));
        if (submission.getLanguage() == null) {
            // 코드 제출에만 쓴다 (객관식 · 그림은 S1 응답에서 바로 DONE)
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }
        return SubmissionResultResponse.from(submission);
    }

    /**
     * S3 제출 상세 (본인 · 교수)
     */
    public SubmissionDetailResponse getDetail(final String userIdStr, final Long submissionId) {
        final Submission submission = getSubmission(submissionId);
        requireOwnerOrProfessor(submission, Long.parseLong(userIdStr));
        return SubmissionDetailResponse.from(submission);
    }

    /**
     * S4 학생별 제출 목록 (교수): 학생마다 마지막 제출 1건
     */
    public List<SubmissionSummaryResponse> getSubmissions(final String userIdStr, final Long liveQuizId) {
        getQuizForProfessor(Long.parseLong(userIdStr), liveQuizId);
        return submissionRepository.findLatestPerStudent(liveQuizId).stream()
                .map(SubmissionSummaryResponse::from)
                .toList();
    }

    /**
     * S5 결과 집계 (교수): 학생마다 마지막 제출 기준, 마감 전에도 호출 가능
     */
    public QuizResultsResponse getResults(final String userIdStr, final Long liveQuizId) {
        final LiveQuiz liveQuiz = getQuizForProfessor(Long.parseLong(userIdStr), liveQuizId);
        final Question question = liveQuiz.getQuestion();
        final List<Submission> latest = submissionRepository.findLatestPerStudent(liveQuizId);
        final int submittedCount = latest.size();

        return switch (question.getType()) {
            case MCQ -> {
                final List<Integer> choiceCounts = new ArrayList<>(Collections.nCopies(question.getChoices().size(), 0));
                int correctCount = 0;
                for (final Submission submission : latest) {
                    choiceCounts.set(submission.getChoiceIndex(), choiceCounts.get(submission.getChoiceIndex()) + 1);
                    if (Boolean.TRUE.equals(submission.getCorrect())) {
                        correctCount++;
                    }
                }
                yield new QuizResultsResponse(liveQuiz.getId(), QuestionType.MCQ, liveQuiz.isClosed(), submittedCount,
                        correctCount, rate(correctCount, submittedCount), choiceCounts, null, null, null);
            }
            case CODE -> {
                final Map<Verdict, Integer> verdictCounts = new EnumMap<>(Verdict.class);
                latest.stream()
                        .filter(submission -> submission.getStatus() == JudgeStatus.DONE && submission.getVerdict() != null)
                        .forEach(submission -> verdictCounts.merge(submission.getVerdict(), 1, Integer::sum));
                final int correctCount = verdictCounts.getOrDefault(Verdict.ACCEPTED, 0);
                yield new QuizResultsResponse(liveQuiz.getId(), QuestionType.CODE, liveQuiz.isClosed(), submittedCount,
                        correctCount, rate(correctCount, submittedCount), null, verdictCounts, null, null);
            }
            case DRAWING -> {
                final List<Integer> scores = latest.stream().map(Submission::getScore).filter(Objects::nonNull).toList();
                final Double averageScore = scores.isEmpty()
                        ? null
                        : Math.round(scores.stream().mapToInt(Integer::intValue).average().orElse(0) * 100) / 100.0;
                yield new QuizResultsResponse(liveQuiz.getId(), QuestionType.DRAWING, liveQuiz.isClosed(), submittedCount,
                        null, null, null, null, scores.size(), averageScore);
            }
        };
    }

    /**
     * S6 내 제출 결과 (학생): 마지막 제출, 없으면 404
     */
    public SubmissionDetailResponse getMine(final String userIdStr, final Long liveQuizId) {
        final Long userId = Long.parseLong(userIdStr);
        final LiveQuiz liveQuiz = getLiveQuiz(liveQuizId);
        if (!courseMembershipService.isStudent(liveQuiz.getSession().getCourse().getId(), userId)) {
            throw new CustomException(ExceptionCode.FORBIDDEN);
        }
        return submissionRepository.findFirstByLiveQuizIdAndStudentIdOrderByIdDesc(liveQuizId, userId)
                .map(SubmissionDetailResponse::from)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
    }

    /**
     * S7 그림 이미지 (본인 · 교수)
     */
    public Path getDrawing(final String userIdStr, final Long submissionId) {
        final Submission submission = getSubmission(submissionId);
        requireOwnerOrProfessor(submission, Long.parseLong(userIdStr));
        if (submission.getImagePath() == null) {
            throw new CustomException(ExceptionCode.NOT_FOUND);
        }
        return drawingStorage.resolve(submission.getImagePath());
    }

    /**
     * S8 그림 점수 · 코멘트 (교수), 다시 하면 덮어쓴다
     */
    @Transactional
    public DrawingDetail review(final String userIdStr, final Long submissionId, final ReviewRequest request) {
        final Submission submission = getSubmission(submissionId);
        final Question question = submission.getLiveQuiz().getQuestion();
        courseMembershipService.requireProfessor(submission.getLiveQuiz().getSession().getCourse().getId(), Long.parseLong(userIdStr));

        if (question.getType() != QuestionType.DRAWING || request == null || request.score() == null
                || request.score() < 0 || request.score() > question.getMaxScore()
                || (request.comment() != null && request.comment().length() > Submission.COMMENT_MAX)) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }
        final String comment = request.comment() == null || request.comment().isBlank() ? null : request.comment().strip();
        submission.review(request.score(), comment, now());
        return DrawingDetail.from(submission);
    }

    // 제출할 수 있는 퀴즈: 수업 학생이고 아직 마감 전 (요청을 받은 시각 기준)
    private LiveQuiz getOpenQuizForStudent(final Long userId, final Long liveQuizId, final Instant now) {
        final LiveQuiz liveQuiz = getLiveQuiz(liveQuizId);
        if (!courseMembershipService.isStudent(liveQuiz.getSession().getCourse().getId(), userId)) {
            throw new CustomException(ExceptionCode.FORBIDDEN);
        }
        // 수강 시작 전인 기간 수강(VOD)의 퀴즈는 아직 열리지 않았다
        if (liveQuiz.getSession().isVod() && liveQuiz.getSession().getStatus() == SessionStatus.WAITING) {
            throw new CustomException(ExceptionCode.QUIZ_CLOSED);
        }
        if (liveQuiz.isClosed() || !now.isBefore(liveQuiz.getDeadlineAt())) {
            throw new CustomException(ExceptionCode.QUIZ_CLOSED);
        }
        return liveQuiz;
    }

    private LiveQuiz getQuizForProfessor(final Long userId, final Long liveQuizId) {
        final LiveQuiz liveQuiz = getLiveQuiz(liveQuizId);
        courseMembershipService.requireProfessor(liveQuiz.getSession().getCourse().getId(), userId);
        return liveQuiz;
    }

    private LiveQuiz getLiveQuiz(final Long liveQuizId) {
        return liveQuizRepository.findById(liveQuizId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
    }

    private Submission getSubmission(final Long submissionId) {
        return submissionRepository.findById(submissionId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
    }

    private User getUser(final Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ExceptionCode.USER_NOT_EXIST));
    }

    private static void requireOwner(final Submission submission, final Long userId) {
        if (!submission.getStudent().getId().equals(userId)) {
            throw new CustomException(ExceptionCode.FORBIDDEN);
        }
    }

    private void requireOwnerOrProfessor(final Submission submission, final Long userId) {
        if (submission.getStudent().getId().equals(userId)) {
            return;
        }
        courseMembershipService.requireProfessor(submission.getLiveQuiz().getSession().getCourse().getId(), userId);
    }

    // PNG만 받는다 (파일 시그니처로 확인)
    private static byte[] readPng(final MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }
        if (image.getSize() > DRAWING_MAX_BYTES) {
            throw new CustomException(ExceptionCode.FILE_TOO_LARGE);
        }
        final byte[] bytes;
        try {
            bytes = image.getBytes();
        } catch (final IOException ex) {
            throw new UncheckedIOException(ex);
        }
        if (bytes.length < PNG_SIGNATURE.length
                || !Arrays.equals(Arrays.copyOf(bytes, PNG_SIGNATURE.length), PNG_SIGNATURE)) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }
        return bytes;
    }

    private static Double rate(final int count, final int total) {
        return total == 0 ? 0.0 : Math.round(count * 10000.0 / total) / 10000.0;
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
