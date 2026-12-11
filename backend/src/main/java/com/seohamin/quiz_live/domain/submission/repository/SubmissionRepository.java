package com.seohamin.quiz_live.domain.submission.repository;

import com.seohamin.quiz_live.domain.judge.dto.JudgeStatus;
import com.seohamin.quiz_live.domain.submission.entity.Submission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    // 학생의 마지막 제출 (최종 답안)
    Optional<Submission> findFirstByLiveQuizIdAndStudentIdOrderByIdDesc(Long liveQuizId, Long studentId);

    // 학생마다 마지막 제출 1건 (S4 목록, S5 집계), 제출 시각순
    @Query("""
            select s from Submission s join fetch s.student
            where s.id in (
                select max(s2.id) from Submission s2
                where s2.liveQuiz.id = :liveQuizId
                group by s2.student.id
            )
            order by s.submittedAt asc, s.id asc
            """)
    List<Submission> findLatestPerStudent(@Param("liveQuizId") Long liveQuizId);

    // 학생이 방의 퀴즈마다 마지막으로 낸 제출 ID (퀴즈 ID, 제출 ID)
    @Query("""
            select s.liveQuiz.id, max(s.id) from Submission s
            where s.student.id = :studentId and s.liveQuiz.session.id = :sessionId
            group by s.liveQuiz.id
            """)
    List<Object[]> findLatestIdsByStudentInSession(
            @Param("studentId") Long studentId,
            @Param("sessionId") Long sessionId
    );

    // 서버 재시작 시 다시 채점할 코드 제출
    @Query("select s.id from Submission s where s.language is not null and s.status <> :done order by s.id")
    List<Long> findUnfinishedCodeIds(@Param("done") JudgeStatus done);
}
