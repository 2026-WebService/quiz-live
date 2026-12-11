package com.seohamin.quiz_live.domain.replay.dto;

import com.seohamin.quiz_live.domain.live.entity.LiveQuiz;
import com.seohamin.quiz_live.domain.question.dto.StudentQuestionResponse;

/**
 * 다시보기에서 띄울 퀴즈
 * @param positionSec 라이브 때 출제된 영상 위치, 다시보기에서 이 위치에 오면 문제를 띄운다
 * @param mySubmissionId 학생이 이 퀴즈에 마지막으로 낸 제출 ID, 없으면(또는 학생이 아니면) null
 */
public record ReplayQuizResponse(
        Long liveQuizId,
        double positionSec,
        StudentQuestionResponse question,
        Long mySubmissionId
) {
    public static ReplayQuizResponse from(final LiveQuiz liveQuiz, final Long mySubmissionId) {
        return new ReplayQuizResponse(
                liveQuiz.getId(),
                liveQuiz.getPositionSec(),
                StudentQuestionResponse.from(liveQuiz.getQuestion()),
                mySubmissionId
        );
    }
}
