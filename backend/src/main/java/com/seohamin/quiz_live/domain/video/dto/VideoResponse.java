package com.seohamin.quiz_live.domain.video.dto;

import com.seohamin.quiz_live.domain.video.entity.Video;
import com.seohamin.quiz_live.domain.video.entity.VideoStatus;

import java.time.Instant;
import java.util.List;

/**
 * V3 영상 상세
 * hlsUrl · durationSec · renditions는 READY일 때만, failureReason은 FAILED일 때만 값이 있다
 */
public record VideoResponse(
        Long videoId,
        Long courseId,
        String title,
        String description,
        VideoStatus status,
        Double durationSec,
        List<String> renditions,
        String hlsUrl,
        String failureReason,
        Instant createdAt
) {
    public static VideoResponse from(final Video video) {
        final boolean ready = video.getStatus() == VideoStatus.READY;
        final boolean failed = video.getStatus() == VideoStatus.FAILED;
        return new VideoResponse(
                video.getId(),
                video.getCourse().getId(),
                video.getTitle(),
                video.getDescription(),
                video.getStatus(),
                ready ? video.getDurationSec() : null,
                ready ? video.getRenditionList() : null,
                ready ? video.getHlsUrl() : null,
                failed ? video.getFailureReason() : null,
                video.getCreatedAt()
        );
    }
}
