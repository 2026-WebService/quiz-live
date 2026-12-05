package com.seohamin.quiz_live.domain.submission.dto;

import com.seohamin.quiz_live.domain.submission.entity.Submission;

import java.time.Instant;

/**
 * 제출 상세의 그림 필드 (S3, S8 응답)
 * 채점 전이면 score · comment · reviewedAt이 null
 */
public record DrawingDetail(
        String imageUrl,
        Integer score,
        String comment,
        Instant reviewedAt
) {
    public static DrawingDetail from(final Submission submission) {
        return new DrawingDetail(
                "/api/v1/submissions/" + submission.getId() + "/drawing",
                submission.getScore(),
                submission.getComment(),
                submission.getReviewedAt()
        );
    }
}
