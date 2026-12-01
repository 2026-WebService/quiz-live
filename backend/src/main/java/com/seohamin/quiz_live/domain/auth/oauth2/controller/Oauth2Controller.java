package com.seohamin.quiz_live.domain.auth.oauth2.controller;

import com.seohamin.quiz_live.domain.auth.oauth2.dto.Oauth2RequestDto;
import com.seohamin.quiz_live.domain.auth.oauth2.dto.Oauth2ResponseDto;
import com.seohamin.quiz_live.domain.auth.oauth2.service.Oauth2Service;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "로그인·토큰")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class Oauth2Controller {

    private final Oauth2Service oauth2Service;

    @Operation(
            summary = "구글 로그인",
            description = "프론트에서 받은 구글 ID 토큰을 검증하고 JWT를 발급한다. "
                    + "role이 NOT_REGISTERED면 역할 선택(POST /users/me/role)이 필요하다."
    )
    @PostMapping("/auth/oauth2/google")
    public ResponseEntity<Oauth2ResponseDto> googleOauth2(
            @Valid @RequestBody final Oauth2RequestDto oauth2RequestDto
    ) {
        return ResponseEntity.ok(oauth2Service.processGoogleOauth(oauth2RequestDto));
    }
}
