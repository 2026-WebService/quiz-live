package com.seohamin.quiz_live.domain.live.dto;

import com.seohamin.quiz_live.domain.live.entity.SessionMode;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/**
 * @param mode 없으면 LIVE
 * @param scheduledStartAt 예약 시작 시각 (선택), 있으면 그 시각에 서버가 수업을 시작한다 (교수가 L4로 먼저 시작해도 된다)
 *                         기간 수강(VOD)에서는 수강 시작 시각이고, 없으면 바로 연다
 * @param availableUntil 기간 수강(VOD)의 수강 종료 시각 (VOD는 필수, LIVE는 무시)
 */
public record LiveSessionCreateRequest(
        @NotNull Long videoId,
        SessionMode mode,
        @Future Instant scheduledStartAt,
        @Future Instant availableUntil
) {
}
