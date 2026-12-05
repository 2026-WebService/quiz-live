package com.seohamin.quiz_live.domain.judge.sandbox;

/**
 * 샌드박스 실행 결과
 * @param timeMs CPU 시간 (local 실행기는 경과 시간)
 * @param exitCode 정상 종료가 아니면 -1
 */
public record SandboxResult(
        Outcome outcome,
        long timeMs,
        int exitCode
) {
    public enum Outcome {
        // 종료 코드 0
        OK,
        TIME_LIMIT,
        MEMORY_LIMIT,
        // 0이 아닌 종료 코드, 시그널로 종료 (출력 크기 초과 포함)
        RUNTIME_ERROR
    }
}
