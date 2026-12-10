package com.seohamin.quiz_live.domain.live.dto;

import com.seohamin.quiz_live.domain.live.entity.LiveSession;
import com.seohamin.quiz_live.domain.live.entity.SessionMode;
import com.seohamin.quiz_live.domain.live.entity.SessionStatus;

import java.time.Instant;

/**
 * 라이브 방 기본 정보 (L1 생성, L2 목록)
 */
public record LiveSessionResponse(
        Long sessionId,
        Long courseId,
        Long videoId,
        String videoTitle,
        SessionMode mode,
        SessionStatus status,
        Instant createdAt,
        Instant scheduledStartAt,
        Instant startedAt,
        Instant endedAt,
        Instant availableUntil
) {
    public static LiveSessionResponse from(final LiveSession session) {
        return new LiveSessionResponse(
                session.getId(),
                session.getCourse().getId(),
                session.getVideo().getId(),
                session.getVideo().getTitle(),
                session.getMode(),
                session.getStatus(),
                session.getCreatedAt(),
                session.getScheduledStartAt(),
                session.getStartedAt(),
                session.getEndedAt(),
                session.getAvailableUntil()
        );
    }
}
