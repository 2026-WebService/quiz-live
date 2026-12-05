package com.seohamin.quiz_live.domain.judge.dto;

import com.seohamin.quiz_live.domain.question.entity.Language;

import java.util.List;

/**
 * 채점 요청 (DB 엔티티와 분리된 값만 담는다: 채점 스레드에서 지연 로딩하지 않도록)
 */
public record JudgeRequest(
        Language language,
        String sourceCode,
        List<JudgeTestCase> testCases
) {
    public JudgeRequest {
        testCases = List.copyOf(testCases);
    }
}
