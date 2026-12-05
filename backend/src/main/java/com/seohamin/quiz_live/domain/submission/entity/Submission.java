package com.seohamin.quiz_live.domain.submission.entity;

import com.seohamin.quiz_live.domain.judge.dto.JudgeResult;
import com.seohamin.quiz_live.domain.judge.dto.JudgeStatus;
import com.seohamin.quiz_live.domain.judge.dto.TestCaseResult;
import com.seohamin.quiz_live.domain.judge.dto.Verdict;
import com.seohamin.quiz_live.domain.live.entity.LiveQuiz;
import com.seohamin.quiz_live.domain.question.entity.Language;
import com.seohamin.quiz_live.domain.user.entity.User;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 라이브 퀴즈 답안 제출 (마감 전까지 여러 번 제출 가능, 학생의 마지막 제출이 최종)
 * 문제 유형에 맞는 필드만 값이 있다: 객관식(choiceIndex, correct), 코드(language ~ testResults), 그림(imagePath ~ reviewedAt)
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "submissions",
        // 학생의 마지막 제출 · 학생별 마지막 제출 조회
        indexes = @Index(name = "idx_submissions_quiz_student", columnList = "live_quiz_id, student_id")
)
public class Submission {

    public static final int SOURCE_CODE_MAX = 65_536;
    public static final int COMMENT_MAX = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "live_quiz_id", nullable = false)
    private LiveQuiz liveQuiz;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    // 채점 진행 상태 (객관식 · 그림은 바로 DONE)
    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private JudgeStatus status;

    // 객관식
    @Column(name = "choice_index")
    private Integer choiceIndex;

    private Boolean correct;

    // 코드
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Language language;

    @Lob
    @Column(name = "source_code", length = SOURCE_CODE_MAX * 4)
    private String sourceCode;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private Verdict verdict;

    @Lob
    @Column(name = "compile_message", length = 65535)
    private String compileMessage;

    @Column(name = "passed_count")
    private Integer passedCount;

    @Column(name = "total_count")
    private Integer totalCount;

    @ElementCollection
    @CollectionTable(name = "submission_test_results", joinColumns = @JoinColumn(name = "submission_id"))
    @OrderColumn(name = "case_index")
    private List<SubmissionTestResult> testResults = new ArrayList<>();

    // 그림
    @Column(name = "image_path", length = 255)
    private String imagePath;

    private Integer score;

    @Column(length = COMMENT_MAX)
    private String comment;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    private Submission(final LiveQuiz liveQuiz, final User student, final JudgeStatus status, final Instant submittedAt) {
        this.liveQuiz = liveQuiz;
        this.student = student;
        this.status = status;
        this.submittedAt = submittedAt;
    }

    public static Submission mcq(
            final LiveQuiz liveQuiz,
            final User student,
            final int choiceIndex,
            final boolean correct,
            final Instant submittedAt
    ) {
        final Submission submission = new Submission(liveQuiz, student, JudgeStatus.DONE, submittedAt);
        submission.choiceIndex = choiceIndex;
        submission.correct = correct;
        return submission;
    }

    public static Submission code(
            final LiveQuiz liveQuiz,
            final User student,
            final Language language,
            final String sourceCode,
            final int totalCount,
            final Instant submittedAt
    ) {
        final Submission submission = new Submission(liveQuiz, student, JudgeStatus.PENDING, submittedAt);
        submission.language = language;
        submission.sourceCode = sourceCode;
        submission.totalCount = totalCount;
        return submission;
    }

    public static Submission drawing(final LiveQuiz liveQuiz, final User student, final Instant submittedAt) {
        return new Submission(liveQuiz, student, JudgeStatus.DONE, submittedAt);
    }

    // 그림 파일 저장 위치 (저장소 기준 상대 경로)
    public void updateImagePath(final String imagePath) {
        this.imagePath = imagePath;
    }

    // 코드 채점 시작
    public void startJudging() {
        if (status == JudgeStatus.PENDING) {
            this.status = JudgeStatus.RUNNING;
        }
    }

    // 코드 채점 결과 기록
    public void applyJudgeResult(final JudgeResult result) {
        this.verdict = result.verdict();
        this.compileMessage = result.compileMessage();
        this.passedCount = result.passedCount();
        this.totalCount = result.totalCount();
        this.testResults.clear();
        for (final TestCaseResult testCase : result.testCaseResults()) {
            this.testResults.add(new SubmissionTestResult(
                    testCase.sample(), testCase.verdict(), testCase.timeMs(), testCase.actualOutput()
            ));
        }
        this.status = JudgeStatus.DONE;
    }

    // 채점기 오류 (학생 코드 문제가 아니므로 판정은 남기지 않는다)
    public void failJudging(final String message) {
        this.verdict = null;
        this.compileMessage = message;
        this.passedCount = 0;
        this.testResults.clear();
        this.status = JudgeStatus.DONE;
    }

    // 그림 채점 (다시 하면 덮어쓴다)
    public void review(final int score, final String comment, final Instant reviewedAt) {
        this.score = score;
        this.comment = comment;
        this.reviewedAt = reviewedAt;
    }
}
