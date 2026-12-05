package com.seohamin.quiz_live.domain.submission.entity;

import com.seohamin.quiz_live.domain.judge.dto.Verdict;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Lob;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 코드 제출의 테스트 케이스 하나의 결과 (submission_test_results)
 */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubmissionTestResult {

    @Column(nullable = false)
    private boolean sample;

    @Enumerated(EnumType.STRING)
    @Column(length = 30, nullable = false)
    private Verdict verdict;

    @Column(name = "time_ms", nullable = false)
    private long timeMs;

    // 공개(sample) 테스트 케이스만 값이 있다
    @Lob
    @Column(name = "actual_output", length = 65535)
    private String actualOutput;

    public SubmissionTestResult(final boolean sample, final Verdict verdict, final long timeMs, final String actualOutput) {
        this.sample = sample;
        this.verdict = verdict;
        this.timeMs = timeMs;
        this.actualOutput = actualOutput;
    }
}
