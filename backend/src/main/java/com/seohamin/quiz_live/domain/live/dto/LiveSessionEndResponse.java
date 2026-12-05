package com.seohamin.quiz_live.domain.live.dto;

import com.seohamin.quiz_live.domain.live.entity.LiveSession;
import com.seohamin.quiz_live.domain.live.entity.SessionStatus;

import java.time.Instant;

public record LiveSessionEndResponse(
        Long sessionId,
        SessionStatus status,
        Instant endedAt
) {
    public static LiveSessionEndResponse from(final LiveSession session) {
        return new LiveSessionEndResponse(session.getId(), session.getStatus(), session.getEndedAt());
    }
}
