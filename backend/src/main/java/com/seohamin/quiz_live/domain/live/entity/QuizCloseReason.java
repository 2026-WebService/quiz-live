package com.seohamin.quiz_live.domain.live.entity;

public enum QuizCloseReason {
    // 제한 시간 종료
    TIMEOUT,
    // 교수 조기 마감 (수업 종료로 함께 마감된 경우 포함)
    MANUAL
}
