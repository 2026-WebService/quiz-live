package com.seohamin.quiz_live.domain.live.repository;

import com.seohamin.quiz_live.domain.live.entity.LiveQuiz;
import com.seohamin.quiz_live.domain.question.entity.Question;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LiveQuizRepository extends JpaRepository<LiveQuiz, Long> {

    // 방에서 아직 마감되지 않은 퀴즈 (QUIZ_OPEN 상태일 때 1건)
    Optional<LiveQuiz> findFirstBySessionIdAndClosedAtIsNullOrderByIdDesc(Long sessionId);

    // 방에서 아직 마감되지 않은 퀴즈 전부 (기간 수강은 퀴즈가 여러 개 동시에 열려 있다)
    List<LiveQuiz> findAllBySessionIdAndClosedAtIsNull(Long sessionId);

    // 다시보기: 방에서 출제된 퀴즈를 영상 위치순으로 (문제 함께 조회)
    @EntityGraph(attributePaths = "question")
    List<LiveQuiz> findAllBySessionIdOrderByPositionSecAscIdAsc(Long sessionId);

    // 라이브 방에서 출제된 적 있는 문제인지 (출제된 문제는 수정 · 삭제 불가)
    boolean existsByQuestionId(Long questionId);

    // 방에서 마지막으로 출제된 퀴즈
    Optional<LiveQuiz> findFirstBySessionIdOrderByIdDesc(Long sessionId);

    /**
     * 자동 출제할 다음 문제: 영상 fromSec초 이후에 출제 위치가 있고, 이 방에서 아직 출제되지 않은 문제를 위치순으로
     */
    @Query("""
            select q from Question q
            where q.video.id = :videoId
              and q.triggerSec is not null
              and q.triggerSec >= :fromSec
              and not exists (
                  select lq.id from LiveQuiz lq
                  where lq.session.id = :sessionId and lq.question.id = q.id
              )
            order by q.triggerSec asc, q.id asc
            """)
    List<Question> findPendingTriggeredQuestions(
            @Param("sessionId") Long sessionId,
            @Param("videoId") Long videoId,
            @Param("fromSec") int fromSec,
            Pageable pageable
    );
}
