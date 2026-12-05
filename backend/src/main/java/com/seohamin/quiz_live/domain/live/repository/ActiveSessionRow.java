package com.seohamin.quiz_live.domain.live.repository;

/**
 * 수업의 진행 중인(종료되지 않은) 라이브 방
 */
public record ActiveSessionRow(
        Long courseId,
        Long sessionId
) {
}
