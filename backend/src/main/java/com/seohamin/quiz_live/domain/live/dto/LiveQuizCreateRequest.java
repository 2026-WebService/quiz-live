package com.seohamin.quiz_live.domain.live.dto;

import jakarta.validation.constraints.NotNull;

public record LiveQuizCreateRequest(
        @NotNull Long questionId
) {
}
