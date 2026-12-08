package com.seohamin.quiz_live.domain.submission.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.seohamin.quiz_live.domain.judge.dto.JudgeStatus;
import com.seohamin.quiz_live.domain.submission.entity.Submission;

import java.time.Instant;

/**
 * S1 제출 응답 (객관식 201 + correct, 코드 202 PENDING, 그림 201)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SubmissionCreatedResponse(
        Long submissionId,
        JudgeStatus status,
        Boolean correct,
        Instant submittedAt
) {
    public static SubmissionCreatedResponse from(final Submission submission) {
        return new SubmissionCreatedResponse(
                submission.getId(),
                submission.getStatus(),
                submission.getCorrect(),
                submission.getSubmittedAt()
        );
    }
}
