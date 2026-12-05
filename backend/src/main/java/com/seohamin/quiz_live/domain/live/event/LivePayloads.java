package com.seohamin.quiz_live.domain.live.event;

import com.seohamin.quiz_live.domain.live.dto.PlaybackResponse;
import com.seohamin.quiz_live.domain.question.dto.StudentQuestionResponse;

import java.time.Instant;

/**
 * 라이브 방 이벤트 payload 모음
 * PLAYBACK은 PlaybackResponse, QUIZ_CLOSED는 LiveQuizCloseResponse를 그대로 쓴다
 */
public final class LivePayloads {

    private LivePayloads() {}

    public record SessionStarted(
            Instant startedAt,
            PlaybackResponse playback
    ) {
    }

    // 학생도 받는 이벤트이므로 정답을 뺀 학생용 문제 형식
    public record QuizOpened(
            Long liveQuizId,
            StudentQuestionResponse question,
            Instant deadlineAt,
            PlaybackResponse playback
    ) {
    }

    public record SessionEnded(
            Instant endedAt
    ) {
    }
}
