package com.seohamin.quiz_live.domain.auth.oauth2.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.seohamin.quiz_live.domain.auth.oauth2.dto.Oauth2RequestDto;
import com.seohamin.quiz_live.domain.auth.oauth2.dto.Oauth2ResponseDto;
import com.seohamin.quiz_live.domain.auth.token.service.TokenService;
import com.seohamin.quiz_live.domain.user.dto.OauthUserRequestDto;
import com.seohamin.quiz_live.domain.user.entity.User;
import com.seohamin.quiz_live.domain.user.service.oauth.UserOauth2Service;
import com.seohamin.quiz_live.global.auth.google.client.GoogleAuthClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class Oauth2Service {

    private static final String DEFAULT_NICKNAME = "사용자";

    private final GoogleAuthClient googleAuthClient;
    private final UserOauth2Service userOauth2Service;
    private final TokenService tokenService;

    /**
     * 구글 OAuth2 진행하는 메서드
     * 프론트에서 받은 구글 ID 토큰을 검증하고 JWT를 발급한다.
     * 처음 로그인한 유저는 역할이 빈 상태로 가입되고, A2에서 역할을 고른다.
     * @param oauth2RequestDto 구글 ID 토큰 담긴 DTO
     * @return JWT와 유저 Role
     */
    public Oauth2ResponseDto processGoogleOauth(final Oauth2RequestDto oauth2RequestDto) {

        // 1) ID 토큰 검증하고 payload 추출
        final GoogleIdToken.Payload payload = googleAuthClient.verifyIdToken(oauth2RequestDto.idToken());

        // 2) payload에서 정보 추출해서 DTO에 정보 주입 (ID 토큰 방식에서는 구글 refresh token 없음)
        final String name = (String) payload.get("name");
        final OauthUserRequestDto oauthUserRequestDto = new OauthUserRequestDto(
                payload.getSubject(),
                payload.getEmail(),
                toNickname(name, payload.getEmail()),
                name,
                (String) payload.get("picture"),
                null
        );

        // 3) 신규 유저면 가입, 기존 유저면 조회
        final User user = userOauth2Service.upsertGoogleUser(oauthUserRequestDto);

        // 4) 유저 아이디와 role로 JWT만들기
        return Oauth2ResponseDto.of(user.getRole(), tokenService.createTokens(user.getId(), user.getRole()));
    }

    //닉네임은 필수 값이므로 이름 -> 이메일 앞부분 -> 기본값 순서로 정함
    private String toNickname(final String name, final String email) {
        if (name != null && !name.isBlank()) {
            return name;
        }
        if (email != null && !email.isBlank()) {
            return email.split("@")[0];
        }
        return DEFAULT_NICKNAME;
    }
}
