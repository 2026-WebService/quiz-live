package com.seohamin.quiz_live.domain.video.infra;

/**
 * 변환에 필요한 영상 정보 (ffprobe 결과에서 추린 값)
 * @param height 첫 영상 스트림의 세로 크기 (화질 목록을 정하는 데 사용)
 */
public record VideoMediaInfo(
        double durationSec,
        int width,
        int height,
        boolean hasAudio
) {
}
