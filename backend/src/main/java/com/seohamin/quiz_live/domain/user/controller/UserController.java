package com.seohamin.quiz_live.domain.user.controller;

import com.seohamin.quiz_live.domain.auth.oauth2.dto.Oauth2ResponseDto;
import com.seohamin.quiz_live.domain.auth.token.service.TokenService;
import com.seohamin.quiz_live.domain.user.dto.RoleSelectRequestDto;
import com.seohamin.quiz_live.domain.user.dto.UserResponseDto;
import com.seohamin.quiz_live.domain.user.entity.User;
import com.seohamin.quiz_live.domain.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "User", description = "내 정보·역할 선택")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final TokenService tokenService;

    @Operation(summary = "내 정보 조회")
    @GetMapping("/users/me")
    public ResponseEntity<UserResponseDto> getUser(
            @AuthenticationPrincipal final String userIdStr
    ) {
        return ResponseEntity.ok(userService.getUser(userIdStr));
    }

    @Operation(
            summary = "첫 로그인 역할 선택",
            description = "STUDENT 또는 PROFESSOR 중 하나를 한 번만 선택한다. 바뀐 역할이 담긴 JWT를 새로 발급한다."
    )
    @PostMapping("/users/me/role")
    public ResponseEntity<Oauth2ResponseDto> selectRole(
            @AuthenticationPrincipal final String userIdStr,
            @Valid @RequestBody final RoleSelectRequestDto request
    ) {
        final User user = userService.selectRole(userIdStr, request.role());
        return ResponseEntity.ok(Oauth2ResponseDto.of(user.getRole(), tokenService.createTokens(user.getId(), user.getRole())));
    }
}
