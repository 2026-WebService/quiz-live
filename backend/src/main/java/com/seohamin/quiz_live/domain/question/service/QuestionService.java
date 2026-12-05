package com.seohamin.quiz_live.domain.question.service;

import com.seohamin.quiz_live.domain.course.service.CourseMembershipService;
import com.seohamin.quiz_live.domain.live.repository.LiveQuizRepository;
import com.seohamin.quiz_live.domain.question.dto.QuestionCreateRequest;
import com.seohamin.quiz_live.domain.question.dto.QuestionResponse;
import com.seohamin.quiz_live.domain.question.dto.QuestionTestCaseRequest;
import com.seohamin.quiz_live.domain.question.dto.QuestionUpdateRequest;
import com.seohamin.quiz_live.domain.question.entity.Language;
import com.seohamin.quiz_live.domain.question.entity.Question;
import com.seohamin.quiz_live.domain.question.entity.QuestionTestCase;
import com.seohamin.quiz_live.domain.question.repository.QuestionRepository;
import com.seohamin.quiz_live.domain.video.entity.Video;
import com.seohamin.quiz_live.domain.video.service.VideoQueryService;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * 교수용 문제 CRUD. 모든 작업은 문제가 속한 영상 → 수업의 교수만 할 수 있다.
 * 라이브 방에서 이미 출제된 문제는 수정·삭제할 수 없다(409 QUESTION_ALREADY_USED). 다시보기 · 제출 기록이 그 문제를 가리키기 때문
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QuestionService {

    private static final int MIN_CHOICES = 2;
    private static final int MAX_CHOICES = 10;
    private static final int MAX_TEST_CASES = 50;

    private final QuestionRepository questionRepository;
    private final LiveQuizRepository liveQuizRepository;
    private final VideoQueryService videoQueryService;
    private final CourseMembershipService courseMembershipService;

    @Transactional
    public QuestionResponse createQuestion(
            final String userIdStr,
            final Long videoId,
            final QuestionCreateRequest request
    ) {
        final Long userId = Long.parseLong(userIdStr);

        final Video video = videoQueryService.getVideo(videoId);
        courseMembershipService.requireProfessor(video.getCourse().getId(), userId);

        final Question question = switch (request.type()) {
            case MCQ -> {
                validateMcq(request.choices(), request.answerIndex());
                yield Question.mcq(video, request.title(), request.content(), request.timeLimitSec(),
                        request.choices(), request.answerIndex());
            }
            case CODE -> {
                validateCode(request.languages(), request.testCases());
                yield Question.code(video, request.title(), request.content(), request.timeLimitSec(),
                        request.languages(), toTestCases(request.testCases()));
            }
            case DRAWING -> {
                validateDrawing(request.maxScore());
                yield Question.drawing(video, request.title(), request.content(), request.timeLimitSec(),
                        request.maxScore());
            }
        };

        validateTriggerSec(video, request.triggerSec());
        question.updateTriggerSec(request.triggerSec());

        return QuestionResponse.from(questionRepository.save(question));
    }

    public List<QuestionResponse> getQuestions(final String userIdStr, final Long videoId) {
        final Long userId = Long.parseLong(userIdStr);

        final Video video = videoQueryService.getVideo(videoId);
        courseMembershipService.requireProfessor(video.getCourse().getId(), userId);

        return questionRepository.findAllByVideoIdOrderByCreatedAtAsc(videoId).stream()
                .map(QuestionResponse::from)
                .toList();
    }

    public QuestionResponse getQuestion(final String userIdStr, final Long questionId) {
        final Long userId = Long.parseLong(userIdStr);

        return QuestionResponse.from(getOwnedQuestion(userId, questionId));
    }

    @Transactional
    public QuestionResponse updateQuestion(
            final String userIdStr,
            final Long questionId,
            final QuestionUpdateRequest request
    ) {
        final Long userId = Long.parseLong(userIdStr);

        final Question question = getUnusedQuestionForUpdate(userId, questionId);

        switch (question.getType()) {
            case MCQ -> {
                validateMcq(request.choices(), request.answerIndex());
                question.updateMcq(request.choices(), request.answerIndex());
            }
            case CODE -> {
                validateCode(request.languages(), request.testCases());
                question.updateCode(request.languages(), toTestCases(request.testCases()));
            }
            case DRAWING -> {
                validateDrawing(request.maxScore());
                question.updateDrawing(request.maxScore());
            }
        }
        question.update(request.title(), request.content(), request.timeLimitSec());
        validateTriggerSec(question.getVideo(), request.triggerSec());
        question.updateTriggerSec(request.triggerSec());

        return QuestionResponse.from(question);
    }

    @Transactional
    public void deleteQuestion(final String userIdStr, final Long questionId) {
        final Long userId = Long.parseLong(userIdStr);

        questionRepository.delete(getUnusedQuestionForUpdate(userId, questionId));
    }

    private Question getOwnedQuestion(final Long userId, final Long questionId) {
        final Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        courseMembershipService.requireProfessor(question.getVideo().getCourse().getId(), userId);
        return question;
    }

    /**
     * 수정 · 삭제할 문제: 교수 권한과 출제 여부를 확인한다
     * 문제 행을 먼저 잠가서 출제(L6 · 자동 출제)와 동시에 들어와도 한쪽이 끝난 뒤에 처리한다
     * (잠그기 전에 일반 조회를 하면 MariaDB 트랜잭션 스냅샷이 먼저 잡혀서 방금 출제된 기록을 못 본다)
     */
    private Question getUnusedQuestionForUpdate(final Long userId, final Long questionId) {
        final Question question = questionRepository.findByIdForUpdate(questionId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        courseMembershipService.requireProfessor(question.getVideo().getCourse().getId(), userId);
        if (liveQuizRepository.existsByQuestionId(questionId)) {
            throw new CustomException(ExceptionCode.QUESTION_ALREADY_USED);
        }
        return question;
    }

    // 자동 출제 위치는 영상 길이를 알면 그 안이어야 한다
    private void validateTriggerSec(final Video video, final Integer triggerSec) {
        if (triggerSec != null && video.getDurationSec() != null && triggerSec >= video.getDurationSec()) {
            throw new CustomException(ExceptionCode.INVALID_QUESTION_OPTION);
        }
    }

    private void validateMcq(final List<String> choices, final Integer answerIndex) {
        if (choices == null || choices.size() < MIN_CHOICES || choices.size() > MAX_CHOICES) {
            throw new CustomException(ExceptionCode.INVALID_QUESTION_OPTION);
        }
        if (answerIndex == null || answerIndex < 0 || answerIndex >= choices.size()) {
            throw new CustomException(ExceptionCode.INVALID_QUESTION_OPTION);
        }
    }

    private void validateCode(final Set<Language> languages, final List<QuestionTestCaseRequest> testCases) {
        if (languages == null || languages.isEmpty()) {
            throw new CustomException(ExceptionCode.INVALID_QUESTION_OPTION);
        }
        if (testCases == null || testCases.isEmpty() || testCases.size() > MAX_TEST_CASES) {
            throw new CustomException(ExceptionCode.INVALID_QUESTION_OPTION);
        }
    }

    private void validateDrawing(final Integer maxScore) {
        if (maxScore == null || maxScore <= 0) {
            throw new CustomException(ExceptionCode.INVALID_QUESTION_OPTION);
        }
    }

    private List<QuestionTestCase> toTestCases(final List<QuestionTestCaseRequest> requests) {
        return requests.stream().map(QuestionTestCaseRequest::toEntity).toList();
    }
}
