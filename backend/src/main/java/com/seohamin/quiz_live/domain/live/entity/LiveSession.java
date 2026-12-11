package com.seohamin.quiz_live.domain.live.entity;

import com.seohamin.quiz_live.domain.course.entity.Course;
import com.seohamin.quiz_live.domain.video.entity.Video;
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

import java.time.Duration;
import java.time.Instant;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EntityListeners(AuditingEntityListener.class)
@Table(name = "live_sessions")
public class LiveSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "video_id", nullable = false)
    private Video video;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private SessionStatus status;

    // 라이브 수업(LIVE)인지 기간 수강(VOD)인지, 기존 방은 모두 LIVE
    @Enumerated(EnumType.STRING)
    @Column(length = 10, nullable = false, columnDefinition = "varchar(10) not null default 'LIVE'")
    private SessionMode mode = SessionMode.LIVE;

    // 기간 수강(VOD)의 수강 종료 시각, 이 시각에 서버가 방을 종료하고 퀴즈를 마감한다
    @Column(name = "available_until")
    private Instant availableUntil;

    // 영상 재생 중인지 (일시정지면 false)
    @Column(nullable = false)
    private Boolean playing;

    // 마지막 재생 제어 시점의 영상 위치 (초)
    @Column(name = "position_sec", nullable = false)
    private Double positionSec;

    // positionSec을 기록한 서버 시각 (재생 중이면 현재 위치 = positionSec + 경과 시간)
    @Column(name = "position_updated_at")
    private Instant positionUpdatedAt;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    // 예약 시작 시각, 있으면 이 시각에 서버가 수업을 시작한다
    @Column(name = "scheduled_start_at")
    private Instant scheduledStartAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    /**
     * 라이브 방 생성 (대기 상태, 영상 처음 위치에서 정지)
     * @param scheduledStartAt 예약 시작 시각, 없으면 교수가 직접 시작
     */
    public LiveSession(final Course course, final Video video, final Instant scheduledStartAt) {
        this.course = course;
        this.video = video;
        this.scheduledStartAt = scheduledStartAt;
        this.status = SessionStatus.WAITING;
        this.playing = false;
        this.positionSec = 0.0;
    }

    /**
     * 기간 수강(VOD) 방 생성
     * @param availableFrom 수강 시작 시각, 아직 안 됐으면 대기 상태로 두고 그 시각에 서버가 연다 (예약 시작 시각으로 저장)
     * @param availableUntil 수강 종료 시각
     */
    public static LiveSession vod(
            final Course course,
            final Video video,
            final Instant availableFrom,
            final Instant availableUntil,
            final Instant now
    ) {
        final LiveSession session = new LiveSession(course, video, availableFrom);
        session.mode = SessionMode.VOD;
        session.availableUntil = availableUntil;
        if (availableFrom == null || !availableFrom.isAfter(now)) {
            session.openVod(now);
        }
        return session;
    }

    public boolean isVod() {
        return mode == SessionMode.VOD;
    }

    /**
     * 기간 수강 열기: WAITING → PLAYING
     * 재생은 학생마다 따로 하므로 방의 재생 위치는 쓰지 않는다 (정지 상태 유지)
     */
    public void openVod(final Instant now) {
        this.status = SessionStatus.PLAYING;
        this.startedAt = now;
        updatePlayback(false, 0.0, now);
    }

    /**
     * now 시점의 영상 위치 (초)
     * 재생 중이면 마지막 기록 위치에 경과 시간을 더한다
     */
    public double currentPositionSec(final Instant now) {
        if (!playing || positionUpdatedAt == null) {
            return positionSec;
        }
        final long elapsedMillis = Math.max(0, Duration.between(positionUpdatedAt, now).toMillis());
        return positionSec + elapsedMillis / 1000.0;
    }

    /**
     * 수업 시작: WAITING → PLAYING, 0초부터 재생
     */
    public void start(final Instant now) {
        this.status = SessionStatus.PLAYING;
        this.startedAt = now;
        updatePlayback(true, 0.0, now);
    }

    /**
     * 재생 제어 (PLAY · PAUSE · SEEK)
     * 퀴즈 마감 상태에서 PLAY하면 PLAYING으로 바뀐다
     */
    public void controlPlayback(final PlaybackAction action, final double positionSec, final Instant now) {
        final boolean nextPlaying = switch (action) {
            case PLAY -> true;
            case PAUSE -> false;
            case SEEK -> this.playing;
        };
        updatePlayback(nextPlaying, positionSec, now);

        if (action == PlaybackAction.PLAY) {
            this.status = SessionStatus.PLAYING;
        }
    }

    /**
     * 퀴즈 출제: 영상을 positionSec 위치에서 멈추고 QUIZ_OPEN으로 바꾼다
     */
    public void openQuiz(final double positionSec, final Instant now) {
        updatePlayback(false, positionSec, now);
        this.status = SessionStatus.QUIZ_OPEN;
    }

    /**
     * 퀴즈 마감: QUIZ_OPEN → QUIZ_CLOSED (영상은 멈춘 상태 유지)
     */
    public void closeQuiz() {
        this.status = SessionStatus.QUIZ_CLOSED;
    }

    /**
     * 수업 종료: 영상을 positionSec 위치에서 멈추고 ENDED로 바꾼다
     */
    public void end(final double positionSec, final Instant now) {
        updatePlayback(false, positionSec, now);
        this.status = SessionStatus.ENDED;
        this.endedAt = now;
    }

    private void updatePlayback(final boolean playing, final double positionSec, final Instant now) {
        this.playing = playing;
        this.positionSec = positionSec;
        this.positionUpdatedAt = now;
    }
}
