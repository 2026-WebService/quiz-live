package com.seohamin.quiz_live.domain.video.infra;

import java.util.ArrayList;
import java.util.List;

/**
 * HLS 화질 하나
 * @param name 화질 이름이자 폴더 이름 (예: 720p)
 * @param height 출력 세로 크기 (가로는 비율 유지)
 * @param videoBitrateK 영상 비트레이트 (kbps)
 */
public record Rendition(
        String name,
        int height,
        int videoBitrateK
) {
    // 만들 수 있는 화질 (원본보다 큰 화질은 만들지 않는다)
    private static final List<Rendition> LADDER = List.of(
            new Rendition("1080p", 1080, 5000),
            new Rendition("720p", 720, 2800),
            new Rendition("480p", 480, 1400)
    );
    private static final int SMALL_BITRATE_K = 800;

    /**
     * 원본 크기에 맞는 화질 목록 (높은 화질부터)
     * 원본이 가장 낮은 화질보다 작으면 원본 크기 하나만 만든다
     */
    public static List<Rendition> forSource(final int sourceWidth, final int sourceHeight) {
        // 세로 영상은 짧은 쪽을 기준으로 화질을 정한다
        final int shortSide = Math.min(sourceWidth, sourceHeight);

        final List<Rendition> renditions = new ArrayList<>();
        for (final Rendition rendition : LADDER) {
            if (rendition.height <= shortSide) {
                renditions.add(rendition);
            }
        }
        if (renditions.isEmpty()) {
            final int height = Math.max(2, shortSide - shortSide % 2);
            renditions.add(new Rendition(height + "p", height, SMALL_BITRATE_K));
        }
        return renditions;
    }
}
