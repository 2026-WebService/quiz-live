package com.seohamin.quiz_live.domain.video.event;

/**
 * 영상 업로드 완료 (서버 내부 이벤트), 커밋되면 변환 대기열에 넣는다
 */
public record VideoUploaded(Long videoId) {
}
