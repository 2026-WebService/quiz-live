package com.seohamin.quiz_live.global.auth.google;

import com.seohamin.quiz_live.global.auth.google.client.GoogleAuthClient;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 형식이 잘못된 ID 토큰은 구글에 공개키를 요청하기 전에 INVALID_TOKEN으로 거절
 */
class GoogleAuthClientTest {

    private final GoogleAuthClient googleAuthClient = new GoogleAuthClient("test-client-id");

    @Test
    void 형식이_잘못된_ID_토큰이면_INVALID_TOKEN() {
        assertThatThrownBy(() -> googleAuthClient.verifyIdToken("not-a-jwt"))
                .isInstanceOf(CustomException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.INVALID_TOKEN);
    }
}
