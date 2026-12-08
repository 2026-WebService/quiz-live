package com.seohamin.quiz_live.domain.video.infra;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * ffprobe -show_format -show_streams -of json 결과 (필요한 필드만)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FfprobeResult(
        List<Stream> streams,
        Format format
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Stream(
            @JsonProperty("codec_type") String codecType,
            Integer width,
            Integer height,
            Disposition disposition
    ) {
        public boolean isVideo() {
            // 음악 파일의 앨범 커버(attached_pic)는 영상으로 치지 않는다
            return "video".equals(codecType) && (disposition == null || disposition.attachedPic() != 1);
        }

        public boolean isAudio() {
            return "audio".equals(codecType);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Disposition(
            @JsonProperty("attached_pic") int attachedPic
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Format(
            @JsonProperty("format_name") String formatName,
            String duration
    ) {
    }
}
