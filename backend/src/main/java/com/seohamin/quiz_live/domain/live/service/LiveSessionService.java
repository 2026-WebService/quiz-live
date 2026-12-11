package com.seohamin.quiz_live.domain.live.service;

import com.seohamin.quiz_live.domain.course.entity.Course;
import com.seohamin.quiz_live.domain.course.service.CourseMembershipService;
import com.seohamin.quiz_live.domain.live.dto.CurrentQuizResponse;
import com.seohamin.quiz_live.domain.live.dto.LiveQuizCloseResponse;
import com.seohamin.quiz_live.domain.live.dto.LiveQuizCreateRequest;
import com.seohamin.quiz_live.domain.live.dto.LiveQuizResponse;
import com.seohamin.quiz_live.domain.live.dto.LiveSessionCreateRequest;
import com.seohamin.quiz_live.domain.live.dto.LiveSessionEndResponse;
import com.seohamin.quiz_live.domain.live.dto.LiveSessionResponse;
import com.seohamin.quiz_live.domain.live.dto.LiveSessionSnapshotResponse;
import com.seohamin.quiz_live.domain.live.dto.PlaybackRequest;
import com.seohamin.quiz_live.domain.live.dto.PlaybackResponse;
import com.seohamin.quiz_live.domain.live.entity.LiveQuiz;
import com.seohamin.quiz_live.domain.live.entity.LiveSession;
import com.seohamin.quiz_live.domain.live.entity.PlaybackAction;
import com.seohamin.quiz_live.domain.live.entity.QuizCloseReason;
import com.seohamin.quiz_live.domain.live.entity.SessionMode;
import com.seohamin.quiz_live.domain.live.entity.SessionStatus;
import com.seohamin.quiz_live.domain.live.event.LiveEventType;
import com.seohamin.quiz_live.domain.live.event.LivePayloads;
import com.seohamin.quiz_live.domain.live.event.LiveSessionCreated;
import com.seohamin.quiz_live.domain.live.event.LiveSessionEvent;
import com.seohamin.quiz_live.domain.live.repository.LiveQuizRepository;
import com.seohamin.quiz_live.domain.live.repository.LiveSessionRepository;
import com.seohamin.quiz_live.domain.question.dto.QuestionResponse;
import com.seohamin.quiz_live.domain.question.dto.StudentQuestionResponse;
import com.seohamin.quiz_live.domain.question.entity.Question;
import com.seohamin.quiz_live.domain.question.service.QuestionQueryService;
import com.seohamin.quiz_live.domain.submission.entity.Submission;
import com.seohamin.quiz_live.domain.submission.repository.SubmissionRepository;
import com.seohamin.quiz_live.domain.video.entity.Video;
import com.seohamin.quiz_live.domain.video.entity.VideoStatus;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 라이브 방 (L1 ~ L8)
 * 교수의 제어 명령은 REST로 받고, 상태를 바꾼 뒤 커밋되면 방 이벤트를 보낸다 (LiveSessionEventSender)
 * 상태를 바꾸는 작업은 방 행을 잠가서 동시에 들어와도 하나씩 처리한다
 *
 * 자동 진행: 예약 시작 시각에 수업을 시작하고, 시작되면 교수가 아무것도 하지 않아도 서버가 영상 시간에 맞춰
 * 퀴즈 출제(문제의 triggerSec) → 제한 시간 뒤 마감 → 잠시 뒤 이어서 재생 → 영상 끝(durationSec)에서 수업 종료를 진행한다
 * 다음에 할 일과 시각은 방 상태에서 계산하고(nextAutoStepAt), LiveSessionScheduler가 그 시각에 advance를 부른다
 * 교수가 직접 제어(L5 ~ L8)하면 그 상태를 기준으로 다시 계산한다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LiveSessionService {

    // 재생 제어(L5)가 가능한 상태 (QUIZ_OPEN 동안 영상은 멈춰 있다)
    private static final Set<SessionStatus> PLAYBACK_ALLOWED = Set.of(SessionStatus.PLAYING, SessionStatus.QUIZ_CLOSED);
    // 퀴즈 출제(L6)가 가능한 상태
    private static final Set<SessionStatus> QUIZ_OPEN_ALLOWED = Set.of(SessionStatus.PLAYING, SessionStatus.QUIZ_CLOSED);

    private final LiveSessionRepository liveSessionRepository;
    private final LiveQuizRepository liveQuizRepository;
    private final SubmissionRepository submissionRepository;
    private final CourseMembershipService courseMembershipService;
    private final QuestionQueryService questionQueryService;
    private final ApplicationEventPublisher eventPublisher;
    private final EntityManager entityManager;

    // 자동 진행에서 퀴즈가 마감된 뒤 이어서 재생하기까지 기다리는 시간 (초)
    @Value("${live.quiz-resume-delay-sec:3}")
    private long quizResumeDelaySec;

    /**
     * L1 라이브 방 생성 (교수)
     * 수업은 영상이 속한 수업으로 정해진다
     */
    @Transactional
    public LiveSessionResponse createSession(final String userIdStr, final LiveSessionCreateRequest request) {
        final Long userId = Long.parseLong(userIdStr);

        // 같은 수업에 방 생성 요청이 동시에 들어와도 진행 중인 방이 1개만 생기도록 수업 행을 잠근다
        // 잠그기 전에 일반 조회를 하면 MariaDB 트랜잭션 스냅샷이 먼저 잡혀서 아래 중복 검사가 다른 요청의 방을 못 보므로,
        // 수업을 알아내는 영상 조회도 잠금 조회(공유 잠금)로 한다
        final Video video = entityManager.find(Video.class, request.videoId(), LockModeType.PESSIMISTIC_READ);
        if (video == null) {
            throw new CustomException(ExceptionCode.NOT_FOUND);
        }
        final Long courseId = video.getCourse().getId();
        entityManager.find(Course.class, courseId, LockModeType.PESSIMISTIC_WRITE);

        final Course course = courseMembershipService.requireProfessor(courseId, userId);
        if (video.getStatus() != VideoStatus.READY) {
            throw new CustomException(ExceptionCode.VIDEO_NOT_READY);
        }

        if (request.mode() == SessionMode.VOD) {
            return createVodSession(course, video, request);
        }

        if (liveSessionRepository.existsByCourseIdAndModeAndStatusNot(courseId, SessionMode.LIVE, SessionStatus.ENDED)) {
            throw new CustomException(ExceptionCode.ACTIVE_SESSION_EXISTS);
        }

        final LiveSession session = liveSessionRepository.save(new LiveSession(course, video, request.scheduledStartAt()));
        eventPublisher.publishEvent(new LiveSessionCreated(session.getId()));
        return LiveSessionResponse.from(session);
    }

    /**
     * 기간 수강 방 생성: 영상의 출제 위치가 정해진 문제를 모두 퀴즈로 만들어 둔다 (수강 기간이 끝날 때까지 열려 있다)
     * 라이브와 달리 같은 수업에 여러 개를 둘 수 있다
     */
    private LiveSessionResponse createVodSession(
            final Course course,
            final Video video,
            final LiveSessionCreateRequest request
    ) {
        final Instant now = now();
        final Instant availableFrom = request.scheduledStartAt();
        final Instant availableUntil = request.availableUntil();
        if (availableUntil == null || (availableFrom != null && !availableUntil.isAfter(availableFrom))) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }
        final LiveSession session = liveSessionRepository.save(LiveSession.vod(course, video, availableFrom, availableUntil, now));
        final Instant opensAt = availableFrom != null && availableFrom.isAfter(now) ? availableFrom : now;
        for (final Question question : questionQueryService.getTriggeredQuestions(video.getId())) {
            // 퀴즈로 만드는 동안 문제가 수정 · 삭제되지 않도록 문제 행을 잠근다
            entityManager.lock(question, LockModeType.PESSIMISTIC_READ);
            liveQuizRepository.save(LiveQuiz.forVod(session, question, opensAt, availableUntil));
        }
        eventPublisher.publishEvent(new LiveSessionCreated(session.getId()));
        return LiveSessionResponse.from(session);
    }

    /**
     * L2 라이브 방 목록 (멤버), 최신순
     * @param status 없으면 전체
     */
    public List<LiveSessionResponse> getSessions(
            final String userIdStr,
            final Long courseId,
            final SessionStatus status
    ) {
        final Long userId = Long.parseLong(userIdStr);

        courseMembershipService.requireMember(courseId, userId);

        final List<LiveSession> sessions = status == null
                ? liveSessionRepository.findAllByCourseIdOrderByIdDesc(courseId)
                : liveSessionRepository.findAllByCourseIdAndStatusOrderByIdDesc(courseId, status);
        return sessions.stream().map(LiveSessionResponse::from).toList();
    }

    /**
     * L3 현재 상태 스냅샷 (멤버)
     */
    public LiveSessionSnapshotResponse getSnapshot(final String userIdStr, final Long sessionId) {
        final Long userId = Long.parseLong(userIdStr);

        final LiveSession session = getSession(sessionId);
        courseMembershipService.requireMember(session.getCourse().getId(), userId);

        return toSnapshot(session, userId, now());
    }

    /**
     * L4 수업 시작 (교수): WAITING → PLAYING
     */
    @Transactional
    public LiveSessionSnapshotResponse startSession(final String userIdStr, final Long sessionId) {
        final Long userId = Long.parseLong(userIdStr);
        final Instant now = now();

        final LiveSession session = getSessionForProfessorUpdate(userId, sessionId);
        if (session.isVod() || session.getStatus() != SessionStatus.WAITING) {
            throw new CustomException(ExceptionCode.INVALID_SESSION_STATE);
        }

        startSession(session, now);
        return toSnapshot(session, userId, now);
    }

    /**
     * L5 재생 제어 (교수): PLAYING, QUIZ_CLOSED에서만 가능
     */
    @Transactional
    public PlaybackResponse controlPlayback(
            final String userIdStr,
            final Long sessionId,
            final PlaybackRequest request
    ) {
        final Long userId = Long.parseLong(userIdStr);
        final Instant now = now();

        final LiveSession session = getSessionForProfessorUpdate(userId, sessionId);
        if (session.isVod() || !PLAYBACK_ALLOWED.contains(session.getStatus())) {
            throw new CustomException(ExceptionCode.INVALID_SESSION_STATE);
        }

        session.controlPlayback(request.action(), request.positionSec(), now);

        final PlaybackResponse playback = PlaybackResponse.from(session);
        publish(session, LiveEventType.PLAYBACK, now, playback);
        return playback;
    }

    /**
     * L6 퀴즈 출제 (교수): 영상을 멈추고 QUIZ_OPEN으로 바꾼다
     * 방의 영상에 등록된 문제만 출제할 수 있다
     */
    @Transactional
    public LiveQuizResponse openQuiz(
            final String userIdStr,
            final Long sessionId,
            final LiveQuizCreateRequest request
    ) {
        final Long userId = Long.parseLong(userIdStr);
        final Instant now = now();

        final LiveSession session = getSessionForProfessorUpdate(userId, sessionId);
        if (session.isVod() || !QUIZ_OPEN_ALLOWED.contains(session.getStatus())) {
            throw new CustomException(ExceptionCode.INVALID_SESSION_STATE);
        }
        final Question question = questionQueryService.getQuestionForVideo(session.getVideo().getId(), request.questionId());

        return LiveQuizResponse.from(openQuiz(session, question, session.currentPositionSec(now), now));
    }

    /**
     * L7 퀴즈 조기 마감 (교수)
     */
    @Transactional
    public LiveQuizCloseResponse closeQuiz(final String userIdStr, final Long liveQuizId) {
        final Long userId = Long.parseLong(userIdStr);
        final Instant now = now();

        final LiveQuiz liveQuiz = liveQuizRepository.findById(liveQuizId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        final LiveSession session = getSessionForProfessorUpdate(userId, liveQuiz.getSession().getId());

        // 방을 잠근 뒤 최신 값으로 다시 읽어서 자동 마감과 겹쳐도 한 번만 마감되게 한다
        entityManager.refresh(liveQuiz, LockModeType.PESSIMISTIC_WRITE);
        if (liveQuiz.isClosed()) {
            throw new CustomException(ExceptionCode.INVALID_SESSION_STATE);
        }

        closeQuiz(session, liveQuiz, QuizCloseReason.MANUAL, now);
        return LiveQuizCloseResponse.from(liveQuiz);
    }

    /**
     * L8 수업 종료 (교수): 진행 중인 퀴즈가 있으면 함께 마감한다
     */
    @Transactional
    public LiveSessionEndResponse endSession(final String userIdStr, final Long sessionId) {
        final Long userId = Long.parseLong(userIdStr);
        final Instant now = now();

        final LiveSession session = getSessionForProfessorUpdate(userId, sessionId);
        if (session.getStatus() == SessionStatus.ENDED) {
            throw new CustomException(ExceptionCode.INVALID_SESSION_STATE);
        }

        endSession(session, session.currentPositionSec(now), now);
        return LiveSessionEndResponse.from(session);
    }

    /**
     * 자동 진행: 지금 할 일이 있으면 한다 (LiveSessionScheduler가 nextAutoStepAt 시각에 호출)
     * 방을 잠근 뒤 다시 계산하므로, 그 사이 교수가 제어했거나 같은 작업이 겹쳐도 한 번만 처리된다
     */
    @Transactional
    public void advance(final Long sessionId) {
        final LiveSession session = liveSessionRepository.findByIdForUpdate(sessionId).orElse(null);
        if (session == null) {
            return;
        }
        final Instant now = now();

        final AutoStep step = nextAutoStep(session, now);
        if (step == null || step.dueAt().isAfter(now)) {
            return;
        }

        switch (step) {
            case AutoStep.Start ignored -> {
                if (session.isVod()) {
                    session.openVod(now);
                } else {
                    startSession(session, now);
                }
            }
            case AutoStep.CloseQuiz close -> closeQuiz(session, close.liveQuiz(), QuizCloseReason.TIMEOUT, now);
            case AutoStep.Resume ignored -> {
                session.controlPlayback(PlaybackAction.PLAY, session.getPositionSec(), now);
                publish(session, LiveEventType.PLAYBACK, now, PlaybackResponse.from(session));
            }
            case AutoStep.OpenQuiz open -> openQuiz(session, open.question(), open.question().getTriggerSec(), now);
            case AutoStep.End end -> endSession(session, end.positionSec(), now);
            case AutoStep.EndVod ignored -> endSession(session, 0.0, now);
        }
    }

    /**
     * 자동 진행에서 다음에 할 일의 시각, 할 일이 없으면 null
     */
    public Instant nextAutoStepAt(final Long sessionId) {
        return liveSessionRepository.findById(sessionId)
                .map(session -> nextAutoStep(session, now()))
                .map(AutoStep::dueAt)
                .orElse(null);
    }

    /**
     * 방 상태로 다음에 할 일을 정한다
     * - WAITING: 예약 시작 시각이 있으면 그 시각에 시작
     * - QUIZ_OPEN: 제한 시간(deadlineAt)에 마감
     * - QUIZ_CLOSED: 마감 뒤 교수가 재생을 건드리지 않았으면 quizResumeDelaySec 뒤 이어서 재생
     * - PLAYING(재생 중): 다음 출제 위치에 도달하면 출제, 출제할 문제가 없으면 영상 끝에서 수업 종료
     * - 그 외(예약 없는 대기 · 일시정지 · 종료): 없음
     */
    private AutoStep nextAutoStep(final LiveSession session, final Instant now) {
        if (session.isVod()) {
            return nextVodStep(session);
        }
        return switch (session.getStatus()) {
            case QUIZ_OPEN -> liveQuizRepository.findFirstBySessionIdAndClosedAtIsNullOrderByIdDesc(session.getId())
                    .map(liveQuiz -> (AutoStep) new AutoStep.CloseQuiz(liveQuiz.getDeadlineAt(), liveQuiz))
                    .orElse(null);
            case QUIZ_CLOSED -> liveQuizRepository.findFirstBySessionIdOrderByIdDesc(session.getId())
                    .filter(liveQuiz -> liveQuiz.isClosed()
                            && !session.getPlaying()
                            && !session.getPositionUpdatedAt().isAfter(liveQuiz.getClosedAt()))
                    .map(liveQuiz -> (AutoStep) new AutoStep.Resume(liveQuiz.getClosedAt().plusSeconds(quizResumeDelaySec)))
                    .orElse(null);
            case PLAYING -> session.getPlaying() ? nextPlaybackStep(session) : null;
            case WAITING -> session.getScheduledStartAt() == null
                    ? null
                    : new AutoStep.Start(session.getScheduledStartAt());
            case ENDED -> null;
        };
    }

    // 기간 수강: 수강 시작 시각에 열고, 수강 종료 시각에 닫는다 (재생과 퀴즈는 학생마다 따로 진행한다)
    private AutoStep nextVodStep(final LiveSession session) {
        return switch (session.getStatus()) {
            case WAITING -> session.getScheduledStartAt() == null
                    ? null
                    : new AutoStep.Start(session.getScheduledStartAt());
            case PLAYING -> new AutoStep.EndVod(session.getAvailableUntil());
            default -> null;
        };
    }

    // 재생 중일 때 다음 출제 위치 또는 영상 끝에 도달하는 시각
    private AutoStep nextPlaybackStep(final LiveSession session) {
        final double fromSec = session.getPositionSec();
        final Double durationSec = session.getVideo().getDurationSec();

        final Question next = liveQuizRepository.findPendingTriggeredQuestions(
                session.getId(), session.getVideo().getId(), (int) Math.ceil(fromSec), PageRequest.of(0, 1)
        ).stream().findFirst().orElse(null);

        if (next != null && (durationSec == null || next.getTriggerSec() < durationSec)) {
            return new AutoStep.OpenQuiz(reachAt(session, next.getTriggerSec()), next);
        }
        if (durationSec != null) {
            return new AutoStep.End(reachAt(session, Math.max(durationSec, fromSec)), Math.max(durationSec, fromSec));
        }
        return null;
    }

    // 재생 중인 영상이 targetSec 위치에 도달하는 서버 시각
    private static Instant reachAt(final LiveSession session, final double targetSec) {
        final long millis = Math.round((targetSec - session.getPositionSec()) * 1000);
        return session.getPositionUpdatedAt().plusMillis(Math.max(0, millis));
    }

    // 수업 시작: WAITING → PLAYING, 0초부터 재생
    private void startSession(final LiveSession session, final Instant now) {
        session.start(now);
        publish(session, LiveEventType.SESSION_STARTED, now,
                new LivePayloads.SessionStarted(session.getStartedAt(), PlaybackResponse.from(session)));
    }

    private LiveQuiz openQuiz(
            final LiveSession session,
            final Question question,
            final double positionSec,
            final Instant now
    ) {
        // 출제하는 동안 문제가 수정 · 삭제되지 않도록 문제 행을 잠근다 (QuestionService와 같은 행)
        entityManager.lock(question, LockModeType.PESSIMISTIC_READ);
        session.openQuiz(positionSec, now);
        final LiveQuiz liveQuiz = liveQuizRepository.save(new LiveQuiz(session, question, positionSec, now));

        publish(session, LiveEventType.QUIZ_OPENED, now, new LivePayloads.QuizOpened(
                liveQuiz.getId(),
                StudentQuestionResponse.from(question),
                liveQuiz.getDeadlineAt(),
                PlaybackResponse.from(session)
        ));
        return liveQuiz;
    }

    // 수업 종료, 진행 중인 퀴즈가 있으면 함께 마감한다
    private void endSession(final LiveSession session, final double positionSec, final Instant now) {
        // 라이브는 열린 퀴즈가 최대 1개, 기간 수강은 여러 개가 함께 열려 있다
        final List<LiveQuiz> openQuizzes = liveQuizRepository.findAllBySessionIdAndClosedAtIsNull(session.getId());
        session.end(positionSec, now);
        for (final LiveQuiz liveQuiz : openQuizzes) {
            liveQuiz.close(now, session.isVod() ? QuizCloseReason.TIMEOUT : QuizCloseReason.MANUAL);
            if (!session.isVod()) {
                publish(session, LiveEventType.QUIZ_CLOSED, now, LiveQuizCloseResponse.from(liveQuiz));
            }
        }

        publish(session, LiveEventType.SESSION_ENDED, now, new LivePayloads.SessionEnded(session.getEndedAt()));
    }

    private void closeQuiz(
            final LiveSession session,
            final LiveQuiz liveQuiz,
            final QuizCloseReason reason,
            final Instant now
    ) {
        liveQuiz.close(now, reason);
        if (session.getStatus() == SessionStatus.QUIZ_OPEN) {
            session.closeQuiz();
        }
        publish(session, LiveEventType.QUIZ_CLOSED, now, LiveQuizCloseResponse.from(liveQuiz));
    }

    private LiveSessionSnapshotResponse toSnapshot(final LiveSession session, final Long userId, final Instant now) {
        final boolean professor = session.getCourse().getProfessor().getId().equals(userId);

        CurrentQuizResponse currentQuiz = null;
        if (session.getStatus() == SessionStatus.QUIZ_OPEN) {
            currentQuiz = liveQuizRepository.findFirstBySessionIdAndClosedAtIsNullOrderByIdDesc(session.getId())
                    .map(liveQuiz -> new CurrentQuizResponse(
                            liveQuiz.getId(),
                            professor
                                    ? QuestionResponse.from(liveQuiz.getQuestion())
                                    : StudentQuestionResponse.from(liveQuiz.getQuestion()),
                            liveQuiz.getDeadlineAt(),
                            // 학생이 이미 제출했으면 마지막 제출 ID (재접속해도 제출 상태 · 채점 결과를 다시 볼 수 있게)
                            professor ? null : submissionRepository
                                    .findFirstByLiveQuizIdAndStudentIdOrderByIdDesc(liveQuiz.getId(), userId)
                                    .map(Submission::getId)
                                    .orElse(null)
                    ))
                    .orElse(null);
        }

        return new LiveSessionSnapshotResponse(
                session.getId(),
                session.getCourse().getId(),
                session.getVideo().getId(),
                session.getVideo().getHlsUrl(),
                session.getStatus(),
                session.getScheduledStartAt(),
                PlaybackResponse.from(session),
                currentQuiz,
                now
        );
    }

    private LiveSession getSession(final Long sessionId) {
        return liveSessionRepository.findById(sessionId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
    }

    // 상태 변경용: 방 행을 잠그고 교수 권한을 확인한다
    private LiveSession getSessionForProfessorUpdate(final Long userId, final Long sessionId) {
        final LiveSession session = liveSessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        courseMembershipService.requireProfessor(session.getCourse().getId(), userId);
        return session;
    }

    private void publish(
            final LiveSession session,
            final LiveEventType type,
            final Instant now,
            final Object payload
    ) {
        eventPublisher.publishEvent(new LiveSessionEvent(type, session.getId(), session.getStatus(), now, payload));
    }

    // 자동 진행에서 할 일과 그 시각
    private sealed interface AutoStep {
        Instant dueAt();

        record Start(Instant dueAt) implements AutoStep {
        }

        record CloseQuiz(Instant dueAt, LiveQuiz liveQuiz) implements AutoStep {
        }

        record Resume(Instant dueAt) implements AutoStep {
        }

        record OpenQuiz(Instant dueAt, Question question) implements AutoStep {
        }

        record End(Instant dueAt, double positionSec) implements AutoStep {
        }

        record EndVod(Instant dueAt) implements AutoStep {
        }
    }

    // 응답 · 이벤트 시각은 밀리초 단위로 맞춘다
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
