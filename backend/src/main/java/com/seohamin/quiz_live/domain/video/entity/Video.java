package com.seohamin.quiz_live.domain.video.entity;

import com.seohamin.quiz_live.domain.course.entity.Course;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.List;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EntityListeners(AuditingEntityListener.class)
@Table(name = "videos")
public class Video {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(length = 255, nullable = false)
    private String title;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private VideoStatus status;

    @Column(name = "hls_url", length = 2048)
    private String hlsUrl;

    // 영상 길이 (초), 업로드할 때 ffprobe로 읽는다. 라이브 방은 이 시점에 자동 종료된다
    @Column(name = "duration_sec")
    private Double durationSec;

    // 변환된 화질 목록 (예: "1080p,720p"), READY일 때만 값이 있다
    @Column(length = 100)
    private String renditions;

    // 변환 실패 이유, FAILED일 때만 값이 있다
    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public Video(
            final Course course,
            final String title,
            final String description,
            final VideoStatus status,
            final String hlsUrl
    ) {
        this.course = course;
        this.title = title;
        this.description = description;
        this.status = status;
        this.hlsUrl = hlsUrl;
    }

    /**
     * 업로드 직후 영상 (변환 대기)
     */
    public static Video pending(
            final Course course,
            final String title,
            final String description,
            final double durationSec
    ) {
        final Video video = new Video(course, title, description, VideoStatus.PENDING, null);
        video.durationSec = durationSec;
        return video;
    }

    // 영상 길이 기록
    public void updateDurationSec(final Double durationSec) {
        this.durationSec = durationSec;
    }

    // 변환 시작 (서버 재시작으로 다시 변환할 때도 호출)
    public void startTranscoding() {
        this.status = VideoStatus.TRANSCODING;
        this.failureReason = null;
    }

    // 변환 완료
    public void ready(final String hlsUrl, final List<String> renditions) {
        this.status = VideoStatus.READY;
        this.hlsUrl = hlsUrl;
        this.renditions = String.join(",", renditions);
        this.failureReason = null;
    }

    // 변환 실패
    public void fail(final String failureReason) {
        this.status = VideoStatus.FAILED;
        this.hlsUrl = null;
        this.renditions = null;
        this.failureReason = failureReason;
    }

    public List<String> getRenditionList() {
        if (renditions == null || renditions.isBlank()) {
            return List.of();
        }
        return List.of(renditions.split(","));
    }
}
