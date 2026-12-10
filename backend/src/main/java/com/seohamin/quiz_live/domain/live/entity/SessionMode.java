package com.seohamin.quiz_live.domain.live.entity;

public enum SessionMode {
    // 교수가 진행하는 라이브 수업 (재생 위치 · 퀴즈를 모든 학생에게 동기화)
    LIVE,
    // 정해진 기간 동안 학생이 각자 보는 영상 수강 (영상의 출제 위치에서 퀴즈가 자동으로 나온다)
    VOD
}
