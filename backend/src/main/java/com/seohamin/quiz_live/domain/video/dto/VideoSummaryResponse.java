package com.seohamin.quiz_live.domain.video.dto;

import com.seohamin.quiz_live.domain.video.entity.Video;
import com.seohamin.quiz_live.domain.video.entity.VideoStatus;

import java.time.Instant;

/**
 * V2 영상 목록 항목
 * @param durationSec READY일 때만 값이 있다
 */
public record VideoSummaryResponse(
        Long videoId,
        String title,
        VideoStatus status,
        Double durationSec,
        Instant createdAt
) {
    public static VideoSummaryResponse from(final Video video) {
        final boolean ready = video.getStatus() == VideoStatus.READY;
        return new VideoSummaryResponse(
                video.getId(),
                video.getTitle(),
                video.getStatus(),
                ready ? video.getDurationSec() : null,
                video.getCreatedAt()
        );
    }
}
