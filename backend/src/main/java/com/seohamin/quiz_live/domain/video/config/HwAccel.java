package com.seohamin.quiz_live.domain.video.config;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 영상 디코딩 하드웨어 가속 (설정 값은 이 목록에서만 고른다)
 */
@Getter
@AllArgsConstructor
public enum HwAccel {

    NONE(""),
    CUDA("cuda"),
    QSV("qsv"),
    VIDEOTOOLBOX("videotoolbox"),
    V4L2M2M("v4l2m2m"),
    DRM("drm");

    // ffmpeg -hwaccel 값 (NONE이면 옵션을 붙이지 않는다)
    private final String ffmpegValue;

    public static HwAccel fromFfmpegValue(final String value) {
        if (value == null || value.isBlank()) {
            return NONE;
        }
        for (final HwAccel hwAccel : values()) {
            if (hwAccel.ffmpegValue.equals(value)) {
                return hwAccel;
            }
        }
        throw new IllegalArgumentException("지원하지 않는 하드웨어 가속입니다: " + value);
    }
}
