package com.seohamin.quiz_live.domain.live.dto;

import java.time.Instant;

/**
 * 진행 중인 퀴즈 (L3 스냅샷)
 * @param question 교수에게는 정답이 포함된 QuestionResponse, 학생에게는 StudentQuestionResponse
 * @param mySubmissionId 학생이 이미 제출했다면 마지막 제출 ID
 */
public record CurrentQuizResponse(
        Long liveQuizId,
        Object question,
        Instant deadlineAt,
        Long mySubmissionId
) {
}
