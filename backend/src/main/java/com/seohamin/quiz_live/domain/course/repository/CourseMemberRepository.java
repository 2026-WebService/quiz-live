package com.seohamin.quiz_live.domain.course.repository;

import com.seohamin.quiz_live.domain.course.entity.CourseMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CourseMemberRepository extends JpaRepository<CourseMember, Long> {

    boolean existsByCourseIdAndStudentId(Long courseId, Long studentId);

    List<CourseMember> findByStudentIdOrderByJoinedAtAscIdAsc(Long studentId);

    List<CourseMember> findByCourseIdOrderByJoinedAtAscIdAsc(Long courseId);
}
