package com.seohamin.quiz_live.domain.submission.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.seohamin.quiz_live.domain.judge.dto.JudgeStatus;
import com.seohamin.quiz_live.domain.question.entity.QuestionType;
import com.seohamin.quiz_live.domain.submission.entity.Submission;

import java.time.Instant;

/**
 * S3 제출 상세, S6 내 제출 결과
 * 문제 유형에 맞는 필드(code · mcq · drawing) 하나만 값이 있다
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SubmissionDetailResponse(
        Long submissionId,
        Long liveQuizId,
        Long studentId,
        String studentName,
        QuestionType type,
        JudgeStatus status,
        Instant submittedAt,
        CodeDetail code,
        McqDetail mcq,
        DrawingDetail drawing
) {
    public static SubmissionDetailResponse from(final Submission submission) {
        final QuestionType type = submission.getLiveQuiz().getQuestion().getType();
        return new SubmissionDetailResponse(
                submission.getId(),
                submission.getLiveQuiz().getId(),
                submission.getStudent().getId(),
                submission.getStudent().getDisplayName(),
                type,
                submission.getStatus(),
                submission.getSubmittedAt(),
                type == QuestionType.CODE ? CodeDetail.from(submission) : null,
                type == QuestionType.MCQ ? new McqDetail(submission.getChoiceIndex(), submission.getCorrect()) : null,
                type == QuestionType.DRAWING ? DrawingDetail.from(submission) : null
        );
    }
}
