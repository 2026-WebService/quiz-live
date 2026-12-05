package com.seohamin.quiz_live.domain.live.websocket;

import com.seohamin.quiz_live.domain.course.service.CourseMembershipService;
import com.seohamin.quiz_live.domain.live.entity.LiveSession;
import com.seohamin.quiz_live.domain.live.repository.LiveSessionRepository;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import com.seohamin.quiz_live.global.stomp.subscription.StompSubscriptionValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 라이브 방 이벤트 · 채팅 구독은 해당 수업의 멤버(교수 또는 참여 학생)만 가능
 * /topic/live-sessions.{sessionId}, /topic/live-sessions.{sessionId}.chat
 */
@Component
@RequiredArgsConstructor
public class LiveSessionSubscriptionValidator implements StompSubscriptionValidator {

    // 와일드카드(*, #)로 여러 방을 한 번에 구독하지 못하도록 숫자 ID만 허용
    private static final Pattern LIVE_SESSION_TOPIC = Pattern.compile(
            "^" + Pattern.quote(LiveDestinations.SESSION_TOPIC_PREFIX) + "(\\d{1,18})(" + Pattern.quote(LiveDestinations.CHAT_SUFFIX) + ")?$"
    );

    private final LiveSessionRepository liveSessionRepository;
    private final CourseMembershipService courseMembershipService;

    @Override
    public boolean supports(final String destination) {
        return LIVE_SESSION_TOPIC.matcher(destination).matches();
    }

    @Override
    @Transactional(readOnly = true)
    public void validate(final String destination, final String userIdStr) {
        final Matcher matcher = LIVE_SESSION_TOPIC.matcher(destination);
        if (!matcher.matches()) {
            throw new CustomException(ExceptionCode.FORBIDDEN);
        }

        final Long sessionId = Long.parseLong(matcher.group(1));
        final LiveSession session = liveSessionRepository.findById(sessionId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        courseMembershipService.requireMember(session.getCourse().getId(), Long.parseLong(userIdStr));
    }
}
