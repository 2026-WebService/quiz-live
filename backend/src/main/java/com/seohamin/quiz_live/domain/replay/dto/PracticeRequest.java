package com.seohamin.quiz_live.domain.replay.dto;

import com.seohamin.quiz_live.domain.question.entity.Language;

/**
 * R2 다시 풀기 요청 (문제 유형에 맞는 필드만 보낸다)
 * @param choiceIndex 객관식 답 (0부터)
 * @param language 코드 언어
 * @param sourceCode 코드
 */
public record PracticeRequest(
        Integer choiceIndex,
        Language language,
        String sourceCode
) {
}
