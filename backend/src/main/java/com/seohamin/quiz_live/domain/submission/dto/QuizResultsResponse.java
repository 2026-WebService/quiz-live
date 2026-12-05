package com.seohamin.quiz_live.domain.submission.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.seohamin.quiz_live.domain.judge.dto.Verdict;
import com.seohamin.quiz_live.domain.question.entity.QuestionType;

import java.util.List;
import java.util.Map;

/**
 * S5 결과 집계 (학생마다 마지막 제출 기준, 마감 전에도 그때까지의 집계)
 * - 객관식: correctCount, correctRate, choiceCounts (보기별 선택 수)
 * - 코드: correctCount(ACCEPTED 수), correctRate, verdictCounts (채점이 끝난 제출만)
 * - 그림: reviewedCount, averageScore (채점한 제출만, 없으면 null)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record QuizResultsResponse(
        Long liveQuizId,
        QuestionType type,
        boolean closed,
        int submittedCount,
        Integer correctCount,
        Double correctRate,
        List<Integer> choiceCounts,
        Map<Verdict, Integer> verdictCounts,
        Integer reviewedCount,
        Double averageScore
) {
}
