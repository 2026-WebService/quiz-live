package com.seohamin.quiz_live.domain.video.dto;

import com.seohamin.quiz_live.domain.video.entity.VideoStatus;

/**
 * V4 변환 상태 (폴링)
 * @param progress 변환 진행률 0~100 (PENDING 0, READY 100)
 * @param failureReason FAILED일 때만 값이 있다
 */
public record VideoStatusResponse(
        Long videoId,
        VideoStatus status,
        int progress,
        String failureReason
) {
}
