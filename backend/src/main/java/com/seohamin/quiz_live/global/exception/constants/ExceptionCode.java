package com.seohamin.quiz_live.global.exception.constants;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
@AllArgsConstructor
public enum ExceptionCode {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 정보가 잘못되어 있습니다."),
    INVALID_TOKEN(HttpStatus.BAD_REQUEST, "잘못된 토큰입니다."),
    INVALID_ENUM_VALUE(HttpStatus.BAD_REQUEST, "올바르지 않은 Enum입니다."),
    USER_NOT_EXIST(HttpStatus.BAD_REQUEST, "유저가 존재하지 않습니다."),
    INVALID_PAGING_PARAMETER(HttpStatus.BAD_REQUEST, "페이지네이션 파라미터가 잘못되어있습니다."),
    INVALID_QUESTION_OPTION(HttpStatus.BAD_REQUEST, "문제 유형에 필요한 값(보기·정답, 언어·테스트케이스, 배점)이 잘못되었습니다."),
    UNSUPPORTED_VIDEO_FORMAT(HttpStatus.BAD_REQUEST, "영상으로 읽을 수 없는 파일입니다."),
    UNSUPPORTED_LANGUAGE(HttpStatus.BAD_REQUEST, "이 문제에서 허용하지 않는 언어입니다."),

    VIDEO_NOT_READY(HttpStatus.CONFLICT, "변환이 완료되지 않은 영상입니다."),
    ALREADY_JOINED_COURSE(HttpStatus.CONFLICT, "이미 참여한 수업입니다."),
    ROLE_ALREADY_SET(HttpStatus.CONFLICT, "이미 역할을 선택했습니다."),
    ACTIVE_SESSION_EXISTS(HttpStatus.CONFLICT, "수업에 이미 진행 중인 라이브 방이 있습니다."),
    INVALID_SESSION_STATE(HttpStatus.CONFLICT, "현재 방 상태에서 할 수 없는 동작입니다."),
    VIDEO_IN_USE(HttpStatus.CONFLICT, "라이브 방에 사용된 영상은 삭제할 수 없습니다."),
    QUESTION_ALREADY_USED(HttpStatus.CONFLICT, "라이브 방에서 출제된 문제는 수정·삭제할 수 없습니다."),
    QUIZ_CLOSED(HttpStatus.CONFLICT, "마감된 퀴즈입니다."),

    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "업로드할 수 있는 파일 크기를 넘었습니다."),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 많습니다. 잠시 후 다시 시도하세요."),

    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "인증이 필요합니다."),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "토큰이 만료되었습니다."),

    FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없습니다."),
    ROLE_REQUIRED(HttpStatus.FORBIDDEN, "역할을 먼저 선택해야 합니다."),
    REPLAY_NOT_AVAILABLE(HttpStatus.FORBIDDEN, "수업이 끝난 뒤에 다시보기를 할 수 있습니다."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
    FORBIDDEN_USER_RESOURCE_ACCESS(HttpStatus.FORBIDDEN, "해당 정보에 접근할 수 없습니다."),

    NOT_FOUND(HttpStatus.NOT_FOUND, "리소스를 찾을 수 없습니다."),

    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버에서 에러가 발생했습니다."),
    GOOGLE_REQUEST_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "구글과 통신 중 오류가 발생했습니다."),
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "서비스를 사용할 수 없습니다.")
    ;

    private final HttpStatus httpStatus;
    private final String message;
}
