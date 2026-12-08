package com.seohamin.quiz_live.domain.video.config;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 영상 변환에 쓸 수 있는 H.264 인코더 (설정 값은 이 목록에서만 고른다)
 */
@Getter
@AllArgsConstructor
public enum H264Encoder {

    LIBX264("libx264"),
    H264_NVENC("h264_nvenc"),
    H264_QSV("h264_qsv"),
    H264_VIDEOTOOLBOX("h264_videotoolbox"),
    H264_V4L2M2M("h264_v4l2m2m");

    // ffmpeg -c:v 값
    private final String ffmpegValue;

    public static H264Encoder fromFfmpegValue(final String value) {
        for (final H264Encoder encoder : values()) {
            if (encoder.ffmpegValue.equals(value)) {
                return encoder;
            }
        }
        throw new IllegalArgumentException("지원하지 않는 H.264 인코더입니다: " + value);
    }
}
