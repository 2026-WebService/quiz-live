package com.seohamin.quiz_live.domain.replay.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 다시 풀기 코드 실행 횟수 제한: 사용자당 1분에 replay.practice.max-per-minute회 (기본 5, 노션 명세 R2)
 * 라이브 채점과 같은 실행기를 쓰므로 연습으로 대기열이 막히지 않게 한다
 */
@Component
public class PracticeRateLimiter {

    private static final long WINDOW_MILLIS = 60_000;

    private final int maxRuns;

    private final Map<Long, Deque<Long>> runTimes = new ConcurrentHashMap<>();

    public PracticeRateLimiter(@Value("${replay.practice.max-per-minute:5}") final int maxRuns) {
        this.maxRuns = maxRuns;
    }

    /**
     * 실행해도 되면 기록하고 true, 한도를 넘었으면 false
     */
    public boolean tryAcquire(final Long userId) {
        final long now = System.currentTimeMillis();
        final Deque<Long> times = runTimes.computeIfAbsent(userId, id -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && now - times.peekFirst() >= WINDOW_MILLIS) {
                times.pollFirst();
            }
            if (times.size() >= maxRuns) {
                return false;
            }
            times.addLast(now);
            return true;
        }
    }
}
