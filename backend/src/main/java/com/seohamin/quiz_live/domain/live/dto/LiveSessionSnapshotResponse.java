package com.seohamin.quiz_live.domain.live.dto;

import com.seohamin.quiz_live.domain.live.entity.SessionStatus;

import java.time.Instant;

/**
 * 라이브 방 현재 상태 스냅샷 (L3, L4)
 * 입장 · 재접속할 때 화면을 현재 상태로 맞추는 데 사용
 * @param scheduledStartAt 예약 시작 시각 (WAITING 화면의 카운트다운용), 예약하지 않았으면 null
 * @param currentQuiz QUIZ_OPEN일 때만 값이 있다
 */
public record LiveSessionSnapshotResponse(
        Long sessionId,
        Long courseId,
        Long videoId,
        String hlsUrl,
        SessionStatus status,
        Instant scheduledStartAt,
        PlaybackResponse playback,
        CurrentQuizResponse currentQuiz,
        Instant serverTime
) {
}
