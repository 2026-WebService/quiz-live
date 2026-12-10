package com.seohamin.quiz_live.domain.auth.demo.dto;

import com.seohamin.quiz_live.domain.user.entity.Role;
import jakarta.validation.constraints.NotNull;

/**
 * 시연용 로그인 요청
 * @param role PROFESSOR 또는 STUDENT
 */
public record DemoLoginRequestDto(
        @NotNull Role role
) {
}
