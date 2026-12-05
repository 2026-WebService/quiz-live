package com.seohamin.quiz_live.domain.video.transcode;

import com.seohamin.quiz_live.domain.video.config.VideoProperties;
import com.seohamin.quiz_live.domain.video.entity.VideoStatus;
import com.seohamin.quiz_live.domain.video.event.VideoUploaded;
import com.seohamin.quiz_live.domain.video.infra.FfmpegProcessor;
import com.seohamin.quiz_live.domain.video.infra.Rendition;
import com.seohamin.quiz_live.domain.video.infra.TranscodeException;
import com.seohamin.quiz_live.domain.video.infra.VideoMediaInfo;
import com.seohamin.quiz_live.domain.video.infra.VideoStorage;
import com.seohamin.quiz_live.domain.video.repository.VideoRepository;
import com.seohamin.quiz_live.global.exception.CustomException;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 영상 변환 대기열
 * - 업로드가 커밋되면 대기열에 넣고, video.transcode.max-concurrent개씩 순서대로 변환한다
 * - 서버가 재시작되면 끝나지 않은 영상(PENDING · TRANSCODING)을 처음부터 다시 변환한다 (원본은 변환이 끝날 때까지 남아 있다)
 * - 진행률은 메모리에만 둔다 (V4 폴링마다 DB를 쓰지 않도록)
 */
@Component
@Slf4j
public class VideoTranscoder {

    private final FfmpegProcessor ffmpegProcessor;
    private final VideoStorage videoStorage;
    private final VideoTranscodeStateService stateService;
    private final VideoRepository videoRepository;

    private final ThreadPoolTaskExecutor executor;

    // 영상 ID → 진행률 (대기 · 변환 중인 영상만)
    private final Map<Long, Integer> progress = new ConcurrentHashMap<>();
    // 서버 종료 중이면 true (중단된 변환을 실패로 기록하지 않는다)
    private volatile boolean shuttingDown;

    // 영상 ID → 실행 중인 ffmpeg (삭제 시 중단)
    private final Map<Long, Process> running = new ConcurrentHashMap<>();

    public VideoTranscoder(
            final FfmpegProcessor ffmpegProcessor,
            final VideoStorage videoStorage,
            final VideoTranscodeStateService stateService,
            final VideoRepository videoRepository,
            final VideoProperties videoProperties
    ) {
        this.ffmpegProcessor = ffmpegProcessor;
        this.videoStorage = videoStorage;
        this.stateService = stateService;
        this.videoRepository = videoRepository;

        this.executor = new ThreadPoolTaskExecutor();
        this.executor.setCorePoolSize(videoProperties.getMaxConcurrent());
        this.executor.setMaxPoolSize(videoProperties.getMaxConcurrent());
        this.executor.setThreadNamePrefix("video-transcode-");
        this.executor.initialize();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUploaded(final VideoUploaded event) {
        submit(event.videoId());
    }

    @EventListener(ApplicationReadyEvent.class)
    public void restoreUnfinished() {
        for (final Long videoId : videoRepository.findIdsByStatusIn(List.of(VideoStatus.PENDING, VideoStatus.TRANSCODING))) {
            log.info("video transcode resumed: videoId={}", videoId);
            submit(videoId);
        }
    }

    @PreDestroy
    public void shutdown() {
        // 서버 종료 시 실행 중인 ffmpeg도 함께 끝낸다
        // 이때 생기는 실패는 기록하지 않아서 TRANSCODING으로 남고, 재시작하면 처음부터 다시 변환한다
        shuttingDown = true;
        running.values().forEach(Process::destroyForcibly);
        executor.shutdown();
    }

    /**
     * 변환 진행률 (대기열에 없으면 0)
     */
    public int getProgress(final Long videoId) {
        return progress.getOrDefault(videoId, 0);
    }

    /**
     * 영상 삭제 시 진행 중인 변환 중단 (대기 중이면 차례가 왔을 때 건너뛴다)
     */
    public void cancel(final Long videoId) {
        final Process process = running.remove(videoId);
        if (process != null) {
            process.destroyForcibly();
        }
    }

    private void submit(final Long videoId) {
        progress.put(videoId, 0);
        executor.execute(() -> transcode(videoId));
    }

    private void transcode(final Long videoId) {
        try {
            if (!stateService.markTranscoding(videoId)) {
                return;
            }

            final Path source = videoStorage.sourcePath(videoId);
            if (!Files.isRegularFile(source)) {
                stateService.markFailed(videoId, "원본 영상 파일이 없습니다.");
                return;
            }

            final VideoMediaInfo info = ffmpegProcessor.probe(source);
            final List<Rendition> renditions = Rendition.forSource(info.width(), info.height());

            // 이전에 하다 만 변환 결과가 있으면 지우고 처음부터
            videoStorage.deleteHls(videoId);
            Files.createDirectories(videoStorage.hlsDir(videoId));

            ffmpegProcessor.transcodeToHls(
                    source,
                    videoStorage.hlsDir(videoId),
                    renditions,
                    info,
                    value -> progress.put(videoId, value),
                    process -> running.put(videoId, process)
            );

            if (!stateService.markReady(videoId, renditions, info.durationSec())) {
                // 변환 중에 영상이 삭제됐으면 만든 파일도 지운다
                videoStorage.deleteAll(videoId);
                return;
            }
            videoStorage.deleteSource(videoId);
            log.info("video transcode done: videoId={}, renditions={}", videoId,
                    renditions.stream().map(Rendition::name).toList());
        } catch (final TranscodeException ex) {
            fail(videoId, ex.getMessage(), ex);
        } catch (final CustomException ex) {
            fail(videoId, "영상으로 읽을 수 없는 파일입니다.", ex);
        } catch (final Exception ex) {
            fail(videoId, "영상 변환 중 서버 오류가 발생했습니다.", ex);
        } finally {
            progress.remove(videoId);
            running.remove(videoId);
        }
    }

    private void fail(final Long videoId, final String reason, final Exception ex) {
        if (shuttingDown) {
            // 서버 종료로 중단된 변환: 원본을 남겨 두고 재시작 후 다시 변환한다
            log.info("video transcode interrupted by shutdown, will resume on restart: videoId={}", videoId);
            return;
        }
        log.error("video transcode failed: videoId={}, reason={}", videoId, reason, ex);
        videoStorage.deleteHls(videoId);
        videoStorage.deleteSource(videoId);
        try {
            stateService.markFailed(videoId, reason);
        } catch (final Exception markEx) {
            log.error("video transcode fail mark failed: videoId={}", videoId, markEx);
        }
    }
}
