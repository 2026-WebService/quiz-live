package com.seohamin.quiz_live.domain.submission.controller;

import com.seohamin.quiz_live.domain.judge.dto.JudgeStatus;
import com.seohamin.quiz_live.domain.submission.dto.DrawingDetail;
import com.seohamin.quiz_live.domain.submission.dto.QuizResultsResponse;
import com.seohamin.quiz_live.domain.submission.dto.ReviewRequest;
import com.seohamin.quiz_live.domain.submission.dto.SubmissionCreatedResponse;
import com.seohamin.quiz_live.domain.submission.dto.SubmissionDetailResponse;
import com.seohamin.quiz_live.domain.submission.dto.SubmissionRequest;
import com.seohamin.quiz_live.domain.submission.dto.SubmissionResultResponse;
import com.seohamin.quiz_live.domain.submission.dto.SubmissionSummaryResponse;
import com.seohamin.quiz_live.domain.submission.service.SubmissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "Submission", description = "라이브 퀴즈 답안 제출 · 결과")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class SubmissionController {

    private final SubmissionService submissionService;

    @Operation(summary = "S1 답안 제출 - 객관식 · 코드 (학생)", description = "객관식 { choiceIndex } → 201, 코드 { language, sourceCode } → 202 (결과는 S2 폴링). 마감 전까지 다시 제출 가능, 마지막 제출이 최종.")
    @PostMapping(value = "/live-quizzes/{liveQuizId}/submissions", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SubmissionCreatedResponse> submit(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long liveQuizId,
            @RequestBody final SubmissionRequest request
    ) {
        final SubmissionCreatedResponse response = submissionService.submit(userIdStr, liveQuizId, request);
        // 코드는 채점 대기(PENDING)라 202
        final HttpStatus status = response.status() == JudgeStatus.DONE ? HttpStatus.CREATED : HttpStatus.ACCEPTED;
        return ResponseEntity.status(status).body(response);
    }

    @Operation(summary = "S1 답안 제출 - 그림 (학생)", description = "multipart image (PNG, 5MB 이하) → 201")
    @PostMapping(value = "/live-quizzes/{liveQuizId}/submissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SubmissionCreatedResponse> submitDrawing(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long liveQuizId,
            @RequestPart("image") final MultipartFile image
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(submissionService.submitDrawing(userIdStr, liveQuizId, image));
    }

    @Operation(summary = "S2 코드 채점 결과 (본인, 폴링)", description = "status가 DONE이 될 때까지 result는 null. 1초마다 호출.")
    @GetMapping("/submissions/{submissionId}/result")
    public ResponseEntity<SubmissionResultResponse> getResult(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long submissionId
    ) {
        return ResponseEntity.ok(submissionService.getResult(userIdStr, submissionId));
    }

    @Operation(summary = "S3 제출 상세 (본인 · 교수)", description = "문제 유형에 맞는 code · mcq · drawing 중 하나만 있다. 비공개 테스트 케이스의 출력은 null.")
    @GetMapping("/submissions/{submissionId}")
    public ResponseEntity<SubmissionDetailResponse> getDetail(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long submissionId
    ) {
        return ResponseEntity.ok(submissionService.getDetail(userIdStr, submissionId));
    }

    @Operation(summary = "S4 학생별 제출 목록 (교수)", description = "학생마다 마지막 제출 1건")
    @GetMapping("/live-quizzes/{liveQuizId}/submissions")
    public ResponseEntity<List<SubmissionSummaryResponse>> getSubmissions(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long liveQuizId
    ) {
        return ResponseEntity.ok(submissionService.getSubmissions(userIdStr, liveQuizId));
    }

    @Operation(summary = "S5 결과 집계 (교수)", description = "학생마다 마지막 제출 기준. 마감 전에도 호출 가능.")
    @GetMapping("/live-quizzes/{liveQuizId}/results")
    public ResponseEntity<QuizResultsResponse> getResults(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long liveQuizId
    ) {
        return ResponseEntity.ok(submissionService.getResults(userIdStr, liveQuizId));
    }

    @Operation(summary = "S6 내 제출 결과 (학생)", description = "S3 형식, 내 마지막 제출. 제출이 없으면 404.")
    @GetMapping("/live-quizzes/{liveQuizId}/submissions/me")
    public ResponseEntity<SubmissionDetailResponse> getMine(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long liveQuizId
    ) {
        return ResponseEntity.ok(submissionService.getMine(userIdStr, liveQuizId));
    }

    @Operation(summary = "S7 그림 이미지 (본인 · 교수)")
    @GetMapping("/submissions/{submissionId}/drawing")
    public ResponseEntity<Resource> getDrawing(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long submissionId
    ) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noCache().cachePrivate())
                .body(new FileSystemResource(submissionService.getDrawing(userIdStr, submissionId)));
    }

    @Operation(summary = "S8 그림 점수 · 코멘트 (교수)", description = "score는 0 ~ 문제의 maxScore. 다시 호출하면 덮어쓴다.")
    @PutMapping("/submissions/{submissionId}/review")
    public ResponseEntity<DrawingDetail> review(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long submissionId,
            @RequestBody final ReviewRequest request
    ) {
        return ResponseEntity.ok(submissionService.review(userIdStr, submissionId, request));
    }
}
