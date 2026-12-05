package com.seohamin.quiz_live.domain.judge.dto;

/**
 * 채점할 테스트 케이스
 * @param sample 공개 테스트 케이스면 true (실제 출력을 결과에 남긴다)
 */
public record JudgeTestCase(
        String input,
        String expectedOutput,
        boolean sample
) {
}
