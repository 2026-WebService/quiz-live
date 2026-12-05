package com.seohamin.quiz_live.domain.judge.dto;

/**
 * 채점 대기열 우선순위 (먼저 선언된 것이 먼저)
 */
public enum JudgePriority {
    // 라이브 퀴즈 제출 채점 (S1 · S2)
    LIVE,
    // 다시 풀기 연습 (R2 · R3)
    PRACTICE
}
