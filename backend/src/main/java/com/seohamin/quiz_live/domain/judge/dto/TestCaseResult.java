package com.seohamin.quiz_live.domain.judge.dto;

/**
 * 테스트 케이스 하나의 결과
 * @param index 1부터
 * @param timeMs CPU 시간
 * @param actualOutput 공개(sample) 테스트 케이스만 값이 있다 (비공개는 null)
 */
public record TestCaseResult(
        int index,
        boolean sample,
        Verdict verdict,
        long timeMs,
        String actualOutput
) {
}
