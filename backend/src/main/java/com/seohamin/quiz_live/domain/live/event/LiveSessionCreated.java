package com.seohamin.quiz_live.domain.live.event;

/**
 * 라이브 방 생성 (서버 내부 이벤트, 구독자에게 보내지 않는다)
 * 예약 시작 시각이 있으면 자동 시작을 예약하는 데 사용
 */
public record LiveSessionCreated(Long sessionId) {
}
