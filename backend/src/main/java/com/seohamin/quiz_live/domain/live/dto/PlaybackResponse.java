package com.seohamin.quiz_live.domain.live.dto;

import com.seohamin.quiz_live.domain.live.entity.LiveSession;

import java.time.Instant;

/**
 * 재생 상태
 * 재생 중이면 현재 위치 = positionSec + (서버 현재 시각 - positionUpdatedAt)
 */
public record PlaybackResponse(
        boolean playing,
        double positionSec,
        Instant positionUpdatedAt
) {
    public static PlaybackResponse from(final LiveSession session) {
        return new PlaybackResponse(
                session.getPlaying(),
                session.getPositionSec(),
                session.getPositionUpdatedAt()
        );
    }
}
