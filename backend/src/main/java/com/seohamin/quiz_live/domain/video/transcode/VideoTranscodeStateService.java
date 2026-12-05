package com.seohamin.quiz_live.domain.video.transcode;

import com.seohamin.quiz_live.domain.video.entity.Video;
import com.seohamin.quiz_live.domain.video.entity.VideoStatus;
import com.seohamin.quiz_live.domain.video.infra.Rendition;
import com.seohamin.quiz_live.domain.video.repository.VideoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 변환 작업의 영상 상태 변경 (변환 스레드에서 호출)
 * 변환 중에 영상이 삭제됐으면 아무것도 하지 않는다
 */
@Service
@RequiredArgsConstructor
public class VideoTranscodeStateService {

    private final VideoRepository videoRepository;

    /**
     * PENDING · TRANSCODING → TRANSCODING
     * @return 변환을 진행해도 되면 true (삭제됐거나 이미 끝난 영상이면 false)
     */
    @Transactional
    public boolean markTranscoding(final Long videoId) {
        final Video video = videoRepository.findById(videoId).orElse(null);
        if (video == null
                || (video.getStatus() != VideoStatus.PENDING && video.getStatus() != VideoStatus.TRANSCODING)) {
            return false;
        }
        video.startTranscoding();
        return true;
    }

    /**
     * @return 영상이 남아 있으면 true (변환 중에 삭제됐으면 false)
     */
    @Transactional
    public boolean markReady(final Long videoId, final List<Rendition> renditions, final double durationSec) {
        final Video video = videoRepository.findById(videoId).orElse(null);
        if (video == null) {
            return false;
        }
        video.updateDurationSec(durationSec);
        video.ready(hlsUrl(videoId), renditions.stream().map(Rendition::name).toList());
        return true;
    }

    @Transactional
    public void markFailed(final Long videoId, final String failureReason) {
        videoRepository.findById(videoId).ifPresent(video -> video.fail(failureReason));
    }

    // 플레이어가 처음 요청하는 재생목록 주소 (V6)
    public static String hlsUrl(final Long videoId) {
        return "/api/v1/videos/" + videoId + "/hls/master.m3u8";
    }
}
