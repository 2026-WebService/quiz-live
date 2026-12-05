package com.seohamin.quiz_live.global.stomp.constants;

public class StompConstants {

    private StompConstants() {}

    public static final String AUTH_HEADER = "Authorization";
    public static final String PREFIX_BEARER = "Bearer ";

    public static final String ATTR_USER_ID = "userId";
    public static final String ATTR_AUTHORITIES = "authorities";
    public static final String ATTR_EXP = "exp";

    // 개인 에러 전송 주소 (클라이언트는 /user/queue/errors 구독)
    public static final String DEST_ERROR_QUEUE = "/queue/errors";
    public static final String DEST_USER_ERROR_QUEUE = "/user" + DEST_ERROR_QUEUE;

    // 클라이언트가 SEND할 수 있는 주소 prefix (@MessageMapping으로 서버가 처리)
    public static final String APP_DESTINATION_PREFIX = "/app/";
}
