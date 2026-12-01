package com.seohamin.quiz_live.global.auth.google.client;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collections;

/**
 * 구글 ID 토큰을 검증하는 클라이언트
 * 구글 공개키로 서명, aud(우리 클라이언트 ID), 만료를 검증한다.
 */
@Component
public class GoogleAuthClient {

    private final GsonFactory jsonFactory = GsonFactory.getDefaultInstance();
    private final GoogleIdTokenVerifier verifier;

    public GoogleAuthClient(@Value("${google.client-id}") final String clientId) {
        this.verifier = new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), jsonFactory)
                .setAudience(Collections.singletonList(clientId))
                .build();
    }

    /**
     * 프론트에서 받은 구글 ID 토큰을 검증하고 payload를 꺼내는 메서드
     * 토큰이 잘못되었거나 만료되었으면 INVALID_TOKEN, 구글 공개키 조회 실패는 GOOGLE_REQUEST_ERROR
     * @param idToken 프론트에서 구글 로그인 후 받은 ID 토큰
     * @return 구글 유저 정보가 담긴 payload
     */
    public GoogleIdToken.Payload verifyIdToken(final String idToken) {

        // 1) 토큰 형식 파싱
        final GoogleIdToken googleIdToken;
        try {
            googleIdToken = GoogleIdToken.parse(jsonFactory, idToken);
        } catch (final IOException | IllegalArgumentException ex) {
            throw new CustomException(ExceptionCode.INVALID_TOKEN);
        }

        // 2) 구글 공개키로 서명, aud, 만료 검증
        final boolean verified;
        try {
            verified = verifier.verify(googleIdToken);
        } catch (final GeneralSecurityException | IOException ex) {
            throw new CustomException(ExceptionCode.GOOGLE_REQUEST_ERROR, ex);
        }

        if (!verified) {
            throw new CustomException(ExceptionCode.INVALID_TOKEN);
        }

        return googleIdToken.getPayload();
    }
}
