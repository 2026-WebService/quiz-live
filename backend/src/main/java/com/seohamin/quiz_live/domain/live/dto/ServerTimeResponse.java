package com.seohamin.quiz_live.domain.live.dto;

import java.time.Instant;

/**
 * 서버 시각 (T1)
 * 클라이언트 시계 차이: offset = serverTime - (요청 보낸 시각 + 응답 받은 시각) / 2
 */
public record ServerTimeResponse(
        Instant serverTime
) {
}
