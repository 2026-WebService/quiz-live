package com.seohamin.quiz_live.domain.video.infra;

/**
 * 영상 변환 실패, 메시지는 영상의 failureReason으로 남는다
 */
public class TranscodeException extends RuntimeException {

    public TranscodeException(final String message) {
        super(message);
    }

    public TranscodeException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
