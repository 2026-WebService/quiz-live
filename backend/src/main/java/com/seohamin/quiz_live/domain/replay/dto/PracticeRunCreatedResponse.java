package com.seohamin.quiz_live.domain.replay.dto;

/**
 * R2 코드 다시 풀기 접수 (202), 결과는 R3로 폴링
 */
public record PracticeRunCreatedResponse(
        String practiceRunId
) {
}
