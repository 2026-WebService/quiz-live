package com.seohamin.quiz_live.domain.live.repository;

import com.seohamin.quiz_live.domain.live.entity.LiveSession;
import com.seohamin.quiz_live.domain.live.entity.SessionMode;
import com.seohamin.quiz_live.domain.live.entity.SessionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LiveSessionRepository extends JpaRepository<LiveSession, Long> {

    // 상태를 바꾸는 작업(시작 · 재생 · 출제 · 마감 · 종료)이 동시에 들어와도 하나씩 처리되도록 행을 잠근다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from LiveSession s where s.id = :sessionId")
    Optional<LiveSession> findByIdForUpdate(@Param("sessionId") Long sessionId);

    // 서버 재시작 시 자동 진행을 다시 예약할 방
    @Query("select s.id from LiveSession s where s.status in :statuses")
    List<Long> findIdsByStatusIn(@Param("statuses") Collection<SessionStatus> statuses);

    // 라이브 방에 사용된 영상인지 (사용된 영상은 다시보기 때문에 삭제 불가)
    boolean existsByVideoId(Long videoId);

    // 학생 영상 시청 권한: 이 영상으로 시작된(진행 중이거나 끝난) 라이브 방이 있는지
    boolean existsByVideoIdAndStatusNot(Long videoId, SessionStatus status);

    // 수업별 진행 중인(종료되지 않은) 라이브 방, 수업마다 최대 1개 (수업 목록 · 상세의 activeSessionId)
    // 기간 수강(VOD) 방은 학생이 각자 보는 것이라 포함하지 않는다
    @Query("""
            select new com.seohamin.quiz_live.domain.live.repository.ActiveSessionRow(s.course.id, s.id)
            from LiveSession s
            where s.course.id in :courseIds and s.status <> :ended and s.mode = :mode
            """)
    List<ActiveSessionRow> findActiveSessions(
            @Param("courseIds") Collection<Long> courseIds,
            @Param("ended") SessionStatus ended,
            @Param("mode") SessionMode mode
    );

    boolean existsByCourseIdAndModeAndStatusNot(Long courseId, SessionMode mode, SessionStatus status);

    @EntityGraph(attributePaths = "video")
    List<LiveSession> findAllByCourseIdOrderByIdDesc(Long courseId);

    @EntityGraph(attributePaths = "video")
    List<LiveSession> findAllByCourseIdAndStatusOrderByIdDesc(Long courseId, SessionStatus status);
}
