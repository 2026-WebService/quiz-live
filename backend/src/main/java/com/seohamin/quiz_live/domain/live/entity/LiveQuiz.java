package com.seohamin.quiz_live.domain.live.entity;

import com.seohamin.quiz_live.domain.question.entity.Question;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 라이브 방에서 출제된 퀴즈 (같은 문제를 여러 번 출제하면 각각 한 건)
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "live_quizzes")
public class LiveQuiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private LiveSession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    // 출제 당시 영상 위치 (초), 다시보기에서 같은 위치에 문제를 띄우는 데 사용
    @Column(name = "position_sec", nullable = false)
    private Double positionSec;

    @Column(name = "opened_at", nullable = false)
    private Instant openedAt;

    @Column(name = "deadline_at", nullable = false)
    private Instant deadlineAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "close_reason", length = 20)
    private QuizCloseReason closeReason;

    public LiveQuiz(
            final LiveSession session,
            final Question question,
            final double positionSec,
            final Instant openedAt
    ) {
        this.session = session;
        this.question = question;
        this.positionSec = positionSec;
        this.openedAt = openedAt;
        this.deadlineAt = openedAt.plusSeconds(question.getTimeLimitSec());
    }

    /**
     * 기간 수강(VOD)의 퀴즈: 문제의 출제 위치에 두고, 수강 기간이 끝날 때까지 열려 있다
     */
    public static LiveQuiz forVod(
            final LiveSession session,
            final Question question,
            final Instant openedAt,
            final Instant deadlineAt
    ) {
        final LiveQuiz liveQuiz = new LiveQuiz(session, question, question.getTriggerSec(), openedAt);
        liveQuiz.deadlineAt = deadlineAt;
        return liveQuiz;
    }

    public boolean isClosed() {
        return closedAt != null;
    }

    public void close(final Instant now, final QuizCloseReason reason) {
        this.closedAt = now;
        this.closeReason = reason;
    }
}
