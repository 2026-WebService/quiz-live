package com.seohamin.quiz_live.domain.replay.dto;

import java.time.Instant;
import java.util.List;

/**
 * R1 다시보기 정보
 * @param quizzes 라이브 때 출제된 퀴즈, 영상 위치순
 */
public record ReplayResponse(
        Long sessionId,
        Long videoId,
        String videoTitle,
        String hlsUrl,
        Instant endedAt,
        List<ReplayQuizResponse> quizzes
) {
}
