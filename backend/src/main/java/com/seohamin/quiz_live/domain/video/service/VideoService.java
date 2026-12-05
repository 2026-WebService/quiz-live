package com.seohamin.quiz_live.domain.video.service;

import com.seohamin.quiz_live.domain.course.entity.Course;
import com.seohamin.quiz_live.domain.course.service.CourseMembershipService;
import com.seohamin.quiz_live.domain.live.entity.SessionStatus;
import com.seohamin.quiz_live.domain.live.repository.LiveSessionRepository;
import com.seohamin.quiz_live.domain.question.repository.QuestionRepository;
import com.seohamin.quiz_live.domain.video.dto.VideoResponse;
import com.seohamin.quiz_live.domain.video.dto.VideoStatusResponse;
import com.seohamin.quiz_live.domain.video.dto.VideoSummaryResponse;
import com.seohamin.quiz_live.domain.video.dto.VideoUploadResponse;
import com.seohamin.quiz_live.domain.video.entity.Video;
import com.seohamin.quiz_live.domain.video.entity.VideoStatus;
import com.seohamin.quiz_live.domain.video.event.VideoUploaded;
import com.seohamin.quiz_live.domain.video.infra.FfmpegProcessor;
import com.seohamin.quiz_live.domain.video.infra.VideoMediaInfo;
import com.seohamin.quiz_live.domain.video.infra.VideoStorage;
import com.seohamin.quiz_live.domain.video.repository.VideoRepository;
import com.seohamin.quiz_live.domain.video.transcode.VideoTranscoder;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.List;

/**
 * 영상 (V1 ~ V6)
 * 업로드한 영상은 HLS로 변환해서 라이브 방 · 다시보기에서 재생한다 (변환은 VideoTranscoder)
 */
@Service
@RequiredArgsConstructor
public class VideoService {

    private static final int TITLE_MAX = 255;
    private static final int DESCRIPTION_MAX = 1000;

    private final VideoRepository videoRepository;
    private final LiveSessionRepository liveSessionRepository;
    private final QuestionRepository questionRepository;
    private final CourseMembershipService courseMembershipService;
    private final VideoStorage videoStorage;
    private final FfmpegProcessor ffmpegProcessor;
    private final VideoTranscoder videoTranscoder;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;

    /**
     * V1 영상 업로드 (교수)
     * 파일을 임시 폴더에 받고 ffprobe로 영상인지 확인한 뒤 저장한다. 변환은 커밋 후 대기열에서 진행
     * 파일 저장 · 분석은 트랜잭션 밖에서 해서 그동안 DB 커넥션을 잡지 않는다
     */
    public VideoUploadResponse upload(
            final String userIdStr,
            final Long courseId,
            final MultipartFile file,
            final String title,
            final String description
    ) {
        final Long userId = Long.parseLong(userIdStr);
        final String trimmedTitle = title == null ? null : title.strip();
        final String trimmedDescription = description == null || description.isBlank() ? null : description.strip();
        if (file == null || file.isEmpty()
                || trimmedTitle == null || trimmedTitle.isEmpty() || trimmedTitle.length() > TITLE_MAX
                || (trimmedDescription != null && trimmedDescription.length() > DESCRIPTION_MAX)) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }

        // 파일을 받기 전에 권한부터 확인
        courseMembershipService.requireProfessor(courseId, userId);

        final Path tempFile = videoStorage.saveTemporarily(file);
        try {
            final VideoMediaInfo info = ffmpegProcessor.probe(tempFile);

            return transactionTemplate.execute(status -> {
                final Course course = courseMembershipService.requireProfessor(courseId, userId);
                final Video video = videoRepository.save(
                        Video.pending(course, trimmedTitle, trimmedDescription, info.durationSec())
                );
                videoStorage.moveToSource(tempFile, video.getId());
                // 커밋에 실패하면 옮긴 원본도 지운다
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(final int completionStatus) {
                        if (completionStatus != STATUS_COMMITTED) {
                            videoStorage.deleteAll(video.getId());
                        }
                    }
                });
                eventPublisher.publishEvent(new VideoUploaded(video.getId()));
                return VideoUploadResponse.from(video);
            });
        } finally {
            // 옮겼으면 이미 없다
            videoStorage.deleteQuietly(tempFile);
        }
    }

    /**
     * V2 영상 목록 (교수), 최신순
     */
    @Transactional(readOnly = true)
    public List<VideoSummaryResponse> getVideos(final String userIdStr, final Long courseId) {
        final Long userId = Long.parseLong(userIdStr);

        courseMembershipService.requireProfessor(courseId, userId);

        return videoRepository.findAllByCourseIdOrderByCreatedAtDesc(courseId).stream()
                .map(VideoSummaryResponse::from)
                .toList();
    }

    /**
     * V3 영상 상세 (교수)
     */
    @Transactional(readOnly = true)
    public VideoResponse getVideo(final String userIdStr, final Long videoId) {
        return VideoResponse.from(getOwnedVideo(Long.parseLong(userIdStr), videoId));
    }

    /**
     * V4 변환 상태 (교수, 폴링)
     */
    @Transactional(readOnly = true)
    public VideoStatusResponse getStatus(final String userIdStr, final Long videoId) {
        final Video video = getOwnedVideo(Long.parseLong(userIdStr), videoId);

        final int progress = switch (video.getStatus()) {
            case PENDING, FAILED -> 0;
            case TRANSCODING -> videoTranscoder.getProgress(videoId);
            case READY -> 100;
        };
        return new VideoStatusResponse(
                video.getId(),
                video.getStatus(),
                progress,
                video.getStatus() == VideoStatus.FAILED ? video.getFailureReason() : null
        );
    }

    /**
     * V5 영상 삭제 (교수)
     * 라이브 방에 사용된 영상은 다시보기 때문에 삭제할 수 없다. 영상에 등록된 문제도 함께 삭제한다
     */
    @Transactional
    public void delete(final String userIdStr, final Long videoId) {
        final Video video = getOwnedVideo(Long.parseLong(userIdStr), videoId);

        if (liveSessionRepository.existsByVideoId(videoId)) {
            throw new CustomException(ExceptionCode.VIDEO_IN_USE);
        }

        questionRepository.deleteAll(questionRepository.findAllByVideoIdOrderByCreatedAtAsc(videoId));
        videoRepository.delete(video);

        // 파일은 삭제가 커밋된 뒤에 지운다 (롤백되면 영상이 남아야 하므로)
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                videoTranscoder.cancel(videoId);
                videoStorage.deleteAll(videoId);
            }
        });
    }

    /**
     * V6 HLS 재생 파일
     * 시청 권한: 수업의 교수, 또는 이 영상으로 라이브 방이 시작된(진행 중 · 종료) 수업의 학생
     * @param relativePath hls/ 아래 경로 (master.m3u8, 720p/index.m3u8, 720p/seg_00000.ts)
     */
    @Transactional(readOnly = true)
    public Path getHlsFile(final String userIdStr, final Long videoId, final String relativePath) {
        final Long userId = Long.parseLong(userIdStr);

        final Video video = videoRepository.findById(videoId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        final Long courseId = video.getCourse().getId();

        courseMembershipService.requireMember(courseId, userId);
        final boolean professor = video.getCourse().getProfessor().getId().equals(userId);
        if (!professor && !liveSessionRepository.existsByVideoIdAndStatusNot(videoId, SessionStatus.WAITING)) {
            throw new CustomException(ExceptionCode.FORBIDDEN);
        }
        if (video.getStatus() != VideoStatus.READY) {
            throw new CustomException(ExceptionCode.NOT_FOUND);
        }

        return videoStorage.resolveHlsFile(videoId, relativePath)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
    }

    // 영상을 찾고 영상이 속한 수업의 교수인지 확인한다
    private Video getOwnedVideo(final Long userId, final Long videoId) {
        final Video video = videoRepository.findById(videoId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        courseMembershipService.requireProfessor(video.getCourse().getId(), userId);
        return video;
    }
}
