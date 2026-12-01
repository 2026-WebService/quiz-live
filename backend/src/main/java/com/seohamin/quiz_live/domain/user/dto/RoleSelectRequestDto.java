package com.seohamin.quiz_live.domain.user.dto;

import com.seohamin.quiz_live.domain.user.entity.Role;
import jakarta.validation.constraints.NotNull;

/**
 * @param role STUDENT 또는 PROFESSOR
 */
public record RoleSelectRequestDto(
        @NotNull Role role
) {
}
