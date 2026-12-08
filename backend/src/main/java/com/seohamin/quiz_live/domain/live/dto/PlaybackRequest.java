package com.seohamin.quiz_live.domain.live.dto;

import com.seohamin.quiz_live.domain.live.entity.PlaybackAction;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * 재생 제어 요청
 * @param positionSec 교수 플레이어의 현재 위치 (모든 action에 필수)
 */
public record PlaybackRequest(
        @NotNull PlaybackAction action,
        @NotNull @PositiveOrZero Double positionSec
) {
}
