package com.seohamin.quiz_live.domain.course.dto;

import com.seohamin.quiz_live.domain.course.entity.Course;

import java.time.Instant;

public record CourseResponse(
        Long courseId,
        String title,
        String description,
        Long professorId,
        String professorName,
        String joinCode,
        Long activeSessionId,
        Instant createdAt
) {
    /**
     * @param activeSessionId 진행 중인(종료되지 않은) 라이브 방 ID, 없으면 null
     */
    public static CourseResponse from(final Course course, final Long activeSessionId) {
        return new CourseResponse(
                course.getId(),
                course.getTitle(),
                course.getDescription(),
                course.getProfessor().getId(),
                course.getProfessor().getName(),
                course.getJoinCode(),
                activeSessionId,
                course.getCreatedAt()
        );
    }
}
