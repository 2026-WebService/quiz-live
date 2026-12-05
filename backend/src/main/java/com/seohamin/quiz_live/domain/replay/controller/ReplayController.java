package com.seohamin.quiz_live.domain.replay.controller;

import com.seohamin.quiz_live.domain.replay.dto.PracticeRequest;
import com.seohamin.quiz_live.domain.replay.dto.PracticeRunResponse;
import com.seohamin.quiz_live.domain.replay.dto.ReplayResponse;
import com.seohamin.quiz_live.domain.replay.service.ReplayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Replay", description = "다시보기 (끝난 라이브 방만)")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ReplayController {

    private final ReplayService replayService;

    @Operation(summary = "R1 다시보기 정보 (멤버)", description = "영상 주소와 라이브 때 출제된 퀴즈(영상 위치순). 끝나지 않은 방은 REPLAY_NOT_AVAILABLE.")
    @GetMapping("/live-sessions/{sessionId}/replay")
    public ResponseEntity<ReplayResponse> getReplay(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long sessionId
    ) {
        return ResponseEntity.ok(replayService.getReplay(userIdStr, sessionId));
    }

    @Operation(summary = "R2 다시 풀기 (학생)", description = "객관식은 정답 여부를 바로(200), 코드는 실행 ID를 돌려주고(202) 결과는 R3로 폴링. 저장하지 않고 라이브 결과에 영향 없음. 코드 실행은 1분에 5회까지.")
    @PostMapping("/live-quizzes/{liveQuizId}/practice")
    public ResponseEntity<?> practice(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long liveQuizId,
            @RequestBody final PracticeRequest request
    ) {
        return switch (replayService.practice(userIdStr, liveQuizId, request)) {
            case ReplayService.PracticeResult.Mcq mcq -> ResponseEntity.ok(mcq.response());
            case ReplayService.PracticeResult.Code code -> ResponseEntity.status(HttpStatus.ACCEPTED).body(code.response());
        };
    }

    @Operation(summary = "R3 다시 풀기 코드 실행 결과 (본인, 폴링)", description = "status가 DONE이 될 때까지 result는 null. 1초마다 호출. 결과는 끝나고 10분 뒤 삭제(404).")
    @GetMapping("/practice-runs/{practiceRunId}")
    public ResponseEntity<PracticeRunResponse> getPracticeRun(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final String practiceRunId
    ) {
        return ResponseEntity.ok(replayService.getPracticeRun(userIdStr, practiceRunId));
    }
}
