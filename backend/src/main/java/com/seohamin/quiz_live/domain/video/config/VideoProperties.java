package com.seohamin.quiz_live.domain.video.config;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

import java.util.regex.Pattern;

/**
 * 영상 업로드 · 변환 설정 (application.yaml의 video.*)
 * 값이 없으면 기본값을 쓴다
 */
@Component
@Getter
public class VideoProperties {

    private static final Pattern PRESET = Pattern.compile("^[a-z0-9]{1,20}$");

    // 영상 저장 폴더 (원본 · HLS · 업로드 임시 파일)
    private final String storagePath;

    // ffmpeg · ffprobe 실행 파일 경로
    private final String ffmpeg;
    private final String ffprobe;

    // 동시에 변환할 영상 수 (나머지는 대기열에서 기다린다)
    private final int maxConcurrent;

    private final H264Encoder h264Encoder;
    private final HwAccel hwAccel;

    // libx264 인코딩 속도 · 압축률 (ultrafast ~ veryslow)
    private final String preset;

    // 업로드 가능한 영상 최대 크기
    private final DataSize maxFileSize;

    public VideoProperties(
            @Value("${video.storage-path:./video-data}") final String storagePath,
            @Value("${video.ffmpeg:ffmpeg}") final String ffmpeg,
            @Value("${video.ffprobe:ffprobe}") final String ffprobe,
            @Value("${video.transcode.max-concurrent:1}") final int maxConcurrent,
            @Value("${video.transcode.h264-encoder:libx264}") final String h264Encoder,
            @Value("${video.transcode.hwaccel:}") final String hwAccel,
            @Value("${video.transcode.preset:veryfast}") final String preset,
            @Value("${video.upload.max-file-size:5GB}") final DataSize maxFileSize
    ) {
        if (maxConcurrent < 1) {
            throw new IllegalArgumentException("video.transcode.max-concurrent는 1 이상이어야 합니다.");
        }
        if (!PRESET.matcher(preset).matches()) {
            throw new IllegalArgumentException("video.transcode.preset 값이 잘못되었습니다: " + preset);
        }

        this.storagePath = storagePath;
        this.ffmpeg = ffmpeg;
        this.ffprobe = ffprobe;
        this.maxConcurrent = maxConcurrent;
        this.h264Encoder = H264Encoder.fromFfmpegValue(h264Encoder);
        this.hwAccel = HwAccel.fromFfmpegValue(hwAccel);
        this.preset = preset;
        this.maxFileSize = maxFileSize;
    }
}
