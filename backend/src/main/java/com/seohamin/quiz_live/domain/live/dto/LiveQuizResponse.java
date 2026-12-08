package com.seohamin.quiz_live.domain.live.dto;

import com.seohamin.quiz_live.domain.live.entity.LiveQuiz;

import java.time.Instant;

/**
 * 퀴즈 출제 결과 (L6)
 * @param positionSec 출제 당시 영상 위치
 * @param deadlineAt 출제 시각 + 문제의 제한 시간, 서버가 이 시각에 자동 마감
 */
public record LiveQuizResponse(
        Long liveQuizId,
        Long questionId,
        double positionSec,
        Instant openedAt,
        Instant deadlineAt
) {
    public static LiveQuizResponse from(final LiveQuiz liveQuiz) {
        return new LiveQuizResponse(
                liveQuiz.getId(),
                liveQuiz.getQuestion().getId(),
                liveQuiz.getPositionSec(),
                liveQuiz.getOpenedAt(),
                liveQuiz.getDeadlineAt()
        );
    }
}
