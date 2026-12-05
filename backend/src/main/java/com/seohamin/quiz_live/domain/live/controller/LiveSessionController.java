package com.seohamin.quiz_live.domain.live.controller;

import com.seohamin.quiz_live.domain.live.dto.LiveQuizCloseResponse;
import com.seohamin.quiz_live.domain.live.dto.LiveQuizCreateRequest;
import com.seohamin.quiz_live.domain.live.dto.LiveQuizResponse;
import com.seohamin.quiz_live.domain.live.dto.LiveSessionCreateRequest;
import com.seohamin.quiz_live.domain.live.dto.LiveSessionEndResponse;
import com.seohamin.quiz_live.domain.live.dto.LiveSessionResponse;
import com.seohamin.quiz_live.domain.live.dto.LiveSessionSnapshotResponse;
import com.seohamin.quiz_live.domain.live.dto.PlaybackRequest;
import com.seohamin.quiz_live.domain.live.dto.PlaybackResponse;
import com.seohamin.quiz_live.domain.live.entity.SessionStatus;
import com.seohamin.quiz_live.domain.live.service.LiveSessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "LiveSession", description = "라이브 방 (교수 제어 명령은 REST, 결과는 /topic/live-sessions.{sessionId} 이벤트)")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class LiveSessionController {

    private final LiveSessionService liveSessionService;

    @Operation(summary = "L1 라이브 방 생성 (교수)", description = "변환이 끝난(READY) 영상만 쓸 수 있고, 수업마다 진행 중인 방은 1개만 둘 수 있다.")
    @PostMapping("/courses/{courseId}/live-sessions")
    public ResponseEntity<LiveSessionResponse> createSession(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long courseId,
            @Valid @RequestBody final LiveSessionCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(liveSessionService.createSession(userIdStr, courseId, request));
    }

    @Operation(summary = "L2 라이브 방 목록 (멤버)", description = "최신순. status를 주면 해당 상태만 (예: ?status=ENDED).")
    @GetMapping("/courses/{courseId}/live-sessions")
    public ResponseEntity<List<LiveSessionResponse>> getSessions(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long courseId,
            @RequestParam(required = false) final SessionStatus status
    ) {
        return ResponseEntity.ok(liveSessionService.getSessions(userIdStr, courseId, status));
    }

    @Operation(summary = "L3 현재 상태 스냅샷 (멤버)", description = "입장 · 재접속할 때 호출. currentQuiz는 QUIZ_OPEN일 때만 있고, 교수에게는 정답이 포함된 문제가 간다.")
    @GetMapping("/live-sessions/{sessionId}")
    public ResponseEntity<LiveSessionSnapshotResponse> getSnapshot(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long sessionId
    ) {
        return ResponseEntity.ok(liveSessionService.getSnapshot(userIdStr, sessionId));
    }

    @Operation(summary = "L4 수업 시작 (교수)", description = "WAITING → PLAYING, 0초부터 재생. SESSION_STARTED 이벤트 발송.")
    @PostMapping("/live-sessions/{sessionId}/start")
    public ResponseEntity<LiveSessionSnapshotResponse> startSession(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long sessionId
    ) {
        return ResponseEntity.ok(liveSessionService.startSession(userIdStr, sessionId));
    }

    @Operation(summary = "L5 재생 제어 (교수)", description = "PLAYING, QUIZ_CLOSED에서만 가능. QUIZ_CLOSED에서 PLAY하면 PLAYING. PLAYBACK 이벤트 발송.")
    @PostMapping("/live-sessions/{sessionId}/playback")
    public ResponseEntity<PlaybackResponse> controlPlayback(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long sessionId,
            @Valid @RequestBody final PlaybackRequest request
    ) {
        return ResponseEntity.ok(liveSessionService.controlPlayback(userIdStr, sessionId, request));
    }

    @Operation(summary = "L6 퀴즈 출제 (교수)", description = "영상이 멈추고 QUIZ_OPEN으로 바뀐다. deadlineAt에 서버가 자동 마감. QUIZ_OPENED 이벤트 발송.")
    @PostMapping("/live-sessions/{sessionId}/quizzes")
    public ResponseEntity<LiveQuizResponse> openQuiz(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long sessionId,
            @Valid @RequestBody final LiveQuizCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(liveSessionService.openQuiz(userIdStr, sessionId, request));
    }

    @Operation(summary = "L7 퀴즈 조기 마감 (교수)", description = "즉시 QUIZ_CLOSED. QUIZ_CLOSED 이벤트 발송.")
    @PostMapping("/live-quizzes/{liveQuizId}/close")
    public ResponseEntity<LiveQuizCloseResponse> closeQuiz(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long liveQuizId
    ) {
        return ResponseEntity.ok(liveSessionService.closeQuiz(userIdStr, liveQuizId));
    }

    @Operation(summary = "L8 수업 종료 (교수)", description = "진행 중인 퀴즈가 있으면 함께 마감. SESSION_ENDED 이벤트 발송.")
    @PostMapping("/live-sessions/{sessionId}/end")
    public ResponseEntity<LiveSessionEndResponse> endSession(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long sessionId
    ) {
        return ResponseEntity.ok(liveSessionService.endSession(userIdStr, sessionId));
    }
}
