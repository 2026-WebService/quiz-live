package com.seohamin.quiz_live.domain.replay.dto;

import com.seohamin.quiz_live.domain.judge.dto.JudgeResult;
import com.seohamin.quiz_live.domain.judge.dto.JudgeStatus;

/**
 * R3 다시 풀기 코드 실행 결과 (폴링)
 * @param result status가 DONE이 될 때까지 null
 */
public record PracticeRunResponse(
        String practiceRunId,
        JudgeStatus status,
        JudgeResult result
) {
}
