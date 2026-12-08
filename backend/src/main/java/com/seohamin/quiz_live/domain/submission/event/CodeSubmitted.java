package com.seohamin.quiz_live.domain.submission.event;

import com.seohamin.quiz_live.domain.judge.dto.JudgeRequest;

/**
 * 코드 제출 저장 (커밋되면 채점 대기열에 넣는다)
 * @param judgeRequest 요청 트랜잭션에서 만든 채점 요청 (채점 스레드에서 지연 로딩하지 않도록)
 */
public record CodeSubmitted(Long submissionId, JudgeRequest judgeRequest) {
}
