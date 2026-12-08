package com.seohamin.quiz_live.domain.video.dto;

import com.seohamin.quiz_live.domain.video.entity.Video;
import com.seohamin.quiz_live.domain.video.entity.VideoStatus;

/**
 * V1 영상 업로드 응답
 */
public record VideoUploadResponse(
        Long videoId,
        VideoStatus status
) {
    public static VideoUploadResponse from(final Video video) {
        return new VideoUploadResponse(video.getId(), video.getStatus());
    }
}
