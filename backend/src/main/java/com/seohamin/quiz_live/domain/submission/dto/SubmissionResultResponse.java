package com.seohamin.quiz_live.domain.submission.dto;

import com.seohamin.quiz_live.domain.judge.dto.JudgeResult;
import com.seohamin.quiz_live.domain.judge.dto.JudgeStatus;
import com.seohamin.quiz_live.domain.submission.entity.Submission;

/**
 * S2 코드 채점 결과 (폴링)
 * @param result status가 DONE이 될 때까지 null
 */
public record SubmissionResultResponse(
        Long submissionId,
        JudgeStatus status,
        JudgeResult result
) {
    public static SubmissionResultResponse from(final Submission submission) {
        return new SubmissionResultResponse(
                submission.getId(),
                submission.getStatus(),
                submission.getStatus() == JudgeStatus.DONE ? CodeDetail.toJudgeResult(submission) : null
        );
    }
}
