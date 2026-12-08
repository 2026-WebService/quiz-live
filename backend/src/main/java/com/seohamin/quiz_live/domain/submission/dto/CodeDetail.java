package com.seohamin.quiz_live.domain.submission.dto;

import com.seohamin.quiz_live.domain.judge.dto.JudgeResult;
import com.seohamin.quiz_live.domain.judge.dto.TestCaseResult;
import com.seohamin.quiz_live.domain.judge.dto.Verdict;
import com.seohamin.quiz_live.domain.question.entity.Language;
import com.seohamin.quiz_live.domain.submission.entity.Submission;
import com.seohamin.quiz_live.domain.submission.entity.SubmissionTestResult;

import java.util.ArrayList;
import java.util.List;

/**
 * 제출 상세의 코드 필드 (S3)
 * 채점 전에는 verdict가 null이고 testCaseResults는 빈 배열. 채점기 오류면 verdict가 null이고 compileMessage에 이유
 */
public record CodeDetail(
        Language language,
        String sourceCode,
        Verdict verdict,
        String compileMessage,
        int passedCount,
        int totalCount,
        List<TestCaseResult> testCaseResults
) {
    public static CodeDetail from(final Submission submission) {
        final JudgeResult result = toJudgeResult(submission);
        return new CodeDetail(
                submission.getLanguage(),
                submission.getSourceCode(),
                result.verdict(),
                result.compileMessage(),
                result.passedCount(),
                result.totalCount(),
                result.testCaseResults()
        );
    }

    // 저장된 결과를 채점 결과 형식으로 (S2 result, S3 code)
    static JudgeResult toJudgeResult(final Submission submission) {
        final List<TestCaseResult> cases = new ArrayList<>();
        final List<SubmissionTestResult> stored = submission.getTestResults();
        for (int i = 0; i < stored.size(); i++) {
            final SubmissionTestResult r = stored.get(i);
            cases.add(new TestCaseResult(i + 1, r.isSample(), r.getVerdict(), r.getTimeMs(), r.getActualOutput()));
        }
        return new JudgeResult(
                submission.getVerdict(),
                submission.getCompileMessage(),
                submission.getPassedCount() == null ? 0 : submission.getPassedCount(),
                submission.getTotalCount() == null ? 0 : submission.getTotalCount(),
                cases
        );
    }
}
