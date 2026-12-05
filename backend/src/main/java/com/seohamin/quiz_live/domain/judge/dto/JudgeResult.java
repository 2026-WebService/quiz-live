package com.seohamin.quiz_live.domain.judge.dto;

import java.util.List;

/**
 * 채점 결과 (노션 명세 S2 · R3의 result 형식)
 * @param verdict 모든 케이스를 통과하면 ACCEPTED, 아니면 처음 틀린 케이스의 결과. 컴파일 실패면 COMPILE_ERROR
 * @param compileMessage COMPILE_ERROR일 때만 컴파일러 메시지
 * @param testCaseResults COMPILE_ERROR면 빈 배열
 */
public record JudgeResult(
        Verdict verdict,
        String compileMessage,
        int passedCount,
        int totalCount,
        List<TestCaseResult> testCaseResults
) {
    public static JudgeResult compileError(final String message, final int totalCount) {
        return new JudgeResult(Verdict.COMPILE_ERROR, message, 0, totalCount, List.of());
    }
}
