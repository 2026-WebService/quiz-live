package com.seohamin.quiz_live.domain.live.dto;

import com.seohamin.quiz_live.domain.live.entity.LiveQuiz;
import com.seohamin.quiz_live.domain.live.entity.QuizCloseReason;

import java.time.Instant;

/**
 * 퀴즈 마감 결과 (L7 응답, QUIZ_CLOSED 이벤트 payload)
 */
public record LiveQuizCloseResponse(
        Long liveQuizId,
        Instant closedAt,
        QuizCloseReason reason
) {
    public static LiveQuizCloseResponse from(final LiveQuiz liveQuiz) {
        return new LiveQuizCloseResponse(
                liveQuiz.getId(),
                liveQuiz.getClosedAt(),
                liveQuiz.getCloseReason()
        );
    }
}
