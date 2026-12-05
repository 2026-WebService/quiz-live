package com.seohamin.quiz_live.domain.submission.dto;

/**
 * 제출 상세의 객관식 필드 (S3)
 */
public record McqDetail(
        int choiceIndex,
        boolean correct
) {
}
