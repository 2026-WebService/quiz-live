package com.seohamin.quiz_live.domain.live.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/**
 * @param scheduledStartAt 예약 시작 시각 (선택), 있으면 그 시각에 서버가 수업을 시작한다 (교수가 L4로 먼저 시작해도 된다)
 */
public record LiveSessionCreateRequest(
        @NotNull Long videoId,
        @Future Instant scheduledStartAt
) {
}
