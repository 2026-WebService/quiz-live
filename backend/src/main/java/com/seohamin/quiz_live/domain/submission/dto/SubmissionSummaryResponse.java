package com.seohamin.quiz_live.domain.submission.dto;

import com.seohamin.quiz_live.domain.judge.dto.JudgeStatus;
import com.seohamin.quiz_live.domain.judge.dto.Verdict;
import com.seohamin.quiz_live.domain.submission.entity.Submission;

import java.time.Instant;

/**
 * S4 학생별 제출 목록 항목 (학생마다 마지막 제출)
 * 객관식은 correct, 코드는 verdict, 그림은 score에 값이 있다
 */
public record SubmissionSummaryResponse(
        Long submissionId,
        Long studentId,
        String studentName,
        Instant submittedAt,
        JudgeStatus status,
        Boolean correct,
        Verdict verdict,
        Integer score
) {
    public static SubmissionSummaryResponse from(final Submission submission) {
        return new SubmissionSummaryResponse(
                submission.getId(),
                submission.getStudent().getId(),
                submission.getStudent().getDisplayName(),
                submission.getSubmittedAt(),
                submission.getStatus(),
                submission.getCorrect(),
                submission.getVerdict(),
                submission.getScore()
        );
    }
}
