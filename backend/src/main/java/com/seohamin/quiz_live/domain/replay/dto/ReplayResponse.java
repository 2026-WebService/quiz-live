package com.seohamin.quiz_live.domain.replay.dto;

import com.seohamin.quiz_live.domain.live.entity.SessionMode;
import com.seohamin.quiz_live.domain.live.entity.SessionStatus;

import java.time.Instant;
import java.util.List;

/**
 * R1 다시보기 정보
 * @param mode 라이브 수업(LIVE)인지 기간 수강(VOD)인지
 * @param status 기간 수강은 PLAYING(수강 중) 또는 ENDED(수강 종료)
 * @param availableUntil 기간 수강의 수강 종료 시각 (라이브는 null)
 * @param quizzes 라이브 때 출제된 퀴즈(기간 수강은 영상에 등록된 퀴즈), 영상 위치순
 */
public record ReplayResponse(
        Long sessionId,
        Long videoId,
        String videoTitle,
        String hlsUrl,
        SessionMode mode,
        SessionStatus status,
        Instant availableUntil,
        Instant endedAt,
        List<ReplayQuizResponse> quizzes
) {
}
