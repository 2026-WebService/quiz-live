package com.seohamin.quiz_live.domain.replay.dto;

/**
 * R2 객관식 다시 풀기 결과 (저장하지 않는다)
 */
public record McqPracticeResponse(
        boolean correct
) {
}
