package com.seohamin.quiz_live.domain.question.service;

import com.seohamin.quiz_live.domain.question.dto.StudentQuestionResponse;
import com.seohamin.quiz_live.domain.question.entity.Question;
import com.seohamin.quiz_live.domain.question.repository.QuestionRepository;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QuestionQueryService {

    private final QuestionRepository questionRepository;

    public Question getQuestionForVideo(final Long videoId, final Long questionId) {
        return questionRepository.findByIdAndVideoId(questionId, videoId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
    }

    // 영상에서 출제 위치(triggerSec)가 정해진 문제를 위치순으로 (기간 수강에서 자동으로 나올 문제)
    public List<Question> getTriggeredQuestions(final Long videoId) {
        return questionRepository.findAllByVideoIdOrderByCreatedAtAsc(videoId).stream()
                .filter(question -> question.getTriggerSec() != null)
                .sorted(Comparator.comparing(Question::getTriggerSec).thenComparing(Question::getId))
                .toList();
    }

    public StudentQuestionResponse getStudentQuestion(final Long videoId, final Long questionId) {
        return StudentQuestionResponse.from(getQuestionForVideo(videoId, questionId));
    }
}
