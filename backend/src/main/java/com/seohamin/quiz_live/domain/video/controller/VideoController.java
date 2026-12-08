package com.seohamin.quiz_live.domain.video.controller;

import com.seohamin.quiz_live.domain.video.dto.VideoResponse;
import com.seohamin.quiz_live.domain.video.dto.VideoStatusResponse;
import com.seohamin.quiz_live.domain.video.dto.VideoSummaryResponse;
import com.seohamin.quiz_live.domain.video.dto.VideoUploadResponse;
import com.seohamin.quiz_live.domain.video.service.VideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class VideoController {

    private static final MediaType M3U8 = MediaType.parseMediaType("application/vnd.apple.mpegurl");
    private static final MediaType TS = MediaType.parseMediaType("video/mp2t");

    private final VideoService videoService;

    // V1 영상 업로드 (202, 변환은 V4로 확인)
    @PostMapping(value = "/videos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<VideoUploadResponse> upload(
            @AuthenticationPrincipal final String userIdStr,
            @RequestParam("courseId") final Long courseId,
            @RequestPart("file") final MultipartFile file,
            @RequestParam("title") final String title,
            @RequestParam(value = "description", required = false) final String description
    ) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(videoService.upload(userIdStr, courseId, file, title, description));
    }

    // V2 영상 목록 (?courseId=)
    @GetMapping("/videos")
    public ResponseEntity<List<VideoSummaryResponse>> getVideos(
            @AuthenticationPrincipal final String userIdStr,
            @RequestParam("courseId") final Long courseId
    ) {
        return ResponseEntity.ok(videoService.getVideos(userIdStr, courseId));
    }

    // V3 영상 상세
    @GetMapping("/videos/{videoId}")
    public ResponseEntity<VideoResponse> getVideo(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long videoId
    ) {
        return ResponseEntity.ok(videoService.getVideo(userIdStr, videoId));
    }

    // V4 변환 상태 (폴링)
    @GetMapping("/videos/{videoId}/status")
    public ResponseEntity<VideoStatusResponse> getStatus(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long videoId
    ) {
        return ResponseEntity.ok(videoService.getStatus(userIdStr, videoId));
    }

    // V5 영상 삭제
    @DeleteMapping("/videos/{videoId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long videoId
    ) {
        videoService.delete(userIdStr, videoId);
        return ResponseEntity.noContent().build();
    }

    // V6 HLS 재생 파일 (master.m3u8 → {화질}/index.m3u8 → {화질}/seg_00000.ts)
    @GetMapping("/videos/{videoId}/hls/{*path}")
    public ResponseEntity<Resource> getHlsFile(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long videoId,
            @PathVariable final String path
    ) {
        final String relativePath = path.startsWith("/") ? path.substring(1) : path;
        final Path file = videoService.getHlsFile(userIdStr, videoId, relativePath);
        final boolean playlist = relativePath.endsWith(".m3u8");

        // 권한 검사를 거친 응답이므로 공용 캐시(프록시)에는 남기지 않는다. 변환이 끝난 파일은 바뀌지 않는다
        return ResponseEntity.ok()
                .contentType(playlist ? M3U8 : TS)
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                .body(new FileSystemResource(file));
    }
}
