package com.seohamin.quiz_live.domain.judge.sandbox;

/**
 * 샌드박스 자체의 오류 (학생 코드의 오류가 아니다)
 */
public class SandboxException extends RuntimeException {

    public SandboxException(final String message) {
        super(message);
    }

    public SandboxException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
