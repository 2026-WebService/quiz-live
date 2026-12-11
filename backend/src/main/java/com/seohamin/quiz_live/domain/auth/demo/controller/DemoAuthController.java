package com.seohamin.quiz_live.domain.auth.demo.controller;

import com.seohamin.quiz_live.domain.auth.demo.dto.DemoLoginRequestDto;
import com.seohamin.quiz_live.domain.auth.demo.dto.DemoStatusResponseDto;
import com.seohamin.quiz_live.domain.auth.demo.service.DemoAuthService;
import com.seohamin.quiz_live.domain.auth.oauth2.dto.Oauth2ResponseDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "로그인·토큰")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class DemoAuthController {

    private final DemoAuthService demoAuthService;

    @Operation(summary = "시연용 로그인 사용 가능 여부", description = "DEMO_LOGIN_ENABLED=true일 때만 enabled가 true.")
    @GetMapping("/auth/demo")
    public ResponseEntity<DemoStatusResponseDto> getStatus() {
        return ResponseEntity.ok(new DemoStatusResponseDto(demoAuthService.isEnabled()));
    }

    @Operation(summary = "시연용 로그인", description = "구글 없이 교수 · 학생으로 로그인해 JWT를 발급한다. 꺼져 있으면 404.")
    @PostMapping("/auth/demo")
    public ResponseEntity<Oauth2ResponseDto> demoLogin(@Valid @RequestBody final DemoLoginRequestDto request) {
        return ResponseEntity.ok(demoAuthService.login(request.role()));
    }
}
