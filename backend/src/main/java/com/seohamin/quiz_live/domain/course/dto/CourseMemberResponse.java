package com.seohamin.quiz_live.domain.course.dto;

import com.seohamin.quiz_live.domain.course.entity.CourseMember;

import java.time.Instant;

public record CourseMemberResponse(Long studentId, String name, Instant joinedAt) {
    public static CourseMemberResponse from(final CourseMember member) {
        return new CourseMemberResponse(
                member.getStudent().getId(),
                member.getStudent().getName() == null || member.getStudent().getName().isBlank()
                        ? member.getStudent().getNickname()
                        : member.getStudent().getName(),
                member.getJoinedAt()
        );
    }
}
