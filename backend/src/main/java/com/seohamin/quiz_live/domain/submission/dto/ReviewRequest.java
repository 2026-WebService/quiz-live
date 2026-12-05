package com.seohamin.quiz_live.domain.submission.dto;

/**
 * S8 그림 점수 · 코멘트 (score는 0 ~ 문제의 maxScore, comment는 선택)
 */
public record ReviewRequest(
        Integer score,
        String comment
) {
}
