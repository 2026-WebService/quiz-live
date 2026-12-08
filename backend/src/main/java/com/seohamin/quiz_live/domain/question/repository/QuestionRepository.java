package com.seohamin.quiz_live.domain.question.repository;

import com.seohamin.quiz_live.domain.question.entity.Question;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    Optional<Question> findByIdAndVideoId(Long questionId, Long videoId);

    // 수정 · 삭제용: 같은 문제가 동시에 출제되지 않도록 행을 잠근다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from Question q where q.id = :questionId")
    Optional<Question> findByIdForUpdate(@Param("questionId") Long questionId);

    List<Question> findAllByVideoIdOrderByCreatedAtAsc(Long videoId);
}
