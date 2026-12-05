package com.seohamin.quiz_live.domain.judge.dto;

/**
 * 코드 채점 결과 (전체 · 테스트 케이스별)
 */
public enum Verdict {
    ACCEPTED,
    WRONG_ANSWER,
    COMPILE_ERROR,
    RUNTIME_ERROR,
    TIME_LIMIT_EXCEEDED,
    MEMORY_LIMIT_EXCEEDED
}
