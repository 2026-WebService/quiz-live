package com.seohamin.quiz_live.domain.live.event;

import com.seohamin.quiz_live.domain.live.entity.SessionStatus;

import java.time.Instant;

/**
 * 라이브 방 이벤트 (/topic/live-sessions.{sessionId}로 전송)
 * 모든 이벤트는 같은 형식으로 감싼다
 * @param status 이벤트가 반영된 뒤의 방 상태
 * @param payload 이벤트 종류별 내용 (LivePayloads 참고)
 */
public record LiveSessionEvent(
        LiveEventType type,
        Long sessionId,
        SessionStatus status,
        Instant serverTime,
        Object payload
) {
}
