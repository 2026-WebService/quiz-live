package com.seohamin.quiz_live.domain.course.controller;

import com.seohamin.quiz_live.domain.course.dto.CourseCreateRequest;
import com.seohamin.quiz_live.domain.course.dto.CourseJoinRequest;
import com.seohamin.quiz_live.domain.course.dto.CourseMemberResponse;
import com.seohamin.quiz_live.domain.course.dto.CourseResponse;
import com.seohamin.quiz_live.domain.course.service.CourseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Course", description = "수업 생성·참여")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CourseController {

    private final CourseService courseService;

    @Operation(summary = "내 수업 목록 조회")
    @GetMapping("/courses")
    public List<CourseResponse> getMyCourses(@AuthenticationPrincipal final String userIdStr) {
        return courseService.getMyCourses(userIdStr);
    }

    @Operation(summary = "수업 상세 조회 (멤버)")
    @GetMapping("/courses/{courseId}")
    public CourseResponse getCourse(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long courseId
    ) {
        return courseService.getCourse(userIdStr, courseId);
    }

    @Operation(summary = "참여 학생 목록 조회 (담당 교수)")
    @GetMapping("/courses/{courseId}/members")
    public List<CourseMemberResponse> getCourseMembers(
            @AuthenticationPrincipal final String userIdStr,
            @PathVariable final Long courseId
    ) {
        return courseService.getCourseMembers(userIdStr, courseId);
    }

    @Operation(summary = "수업 생성 (교수)", description = "6자리 참여 코드가 발급된다.")
    @PostMapping("/courses")
    public ResponseEntity<CourseResponse> createCourse(
            @AuthenticationPrincipal final String userIdStr,
            @Valid @RequestBody final CourseCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(courseService.createCourse(userIdStr, request));
    }

    @Operation(summary = "참여 코드로 수업 참여 (학생)")
    @PostMapping("/courses/join")
    public ResponseEntity<CourseResponse> joinCourse(
            @AuthenticationPrincipal final String userIdStr,
            @Valid @RequestBody final CourseJoinRequest request
    ) {
        return ResponseEntity.ok(courseService.joinCourse(userIdStr, request));
    }
}
