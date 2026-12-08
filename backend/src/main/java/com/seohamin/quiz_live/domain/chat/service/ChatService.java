package com.seohamin.quiz_live.domain.chat.service;

import com.seohamin.quiz_live.domain.chat.dto.ChatMessageListResponse;
import com.seohamin.quiz_live.domain.chat.dto.ChatMessageResponse;
import com.seohamin.quiz_live.domain.chat.entity.ChatMessage;
import com.seohamin.quiz_live.domain.chat.event.ChatMessageSent;
import com.seohamin.quiz_live.domain.chat.repository.ChatMessageRepository;
import com.seohamin.quiz_live.domain.course.service.CourseMembershipService;
import com.seohamin.quiz_live.domain.live.entity.LiveSession;
import com.seohamin.quiz_live.domain.live.entity.SessionStatus;
import com.seohamin.quiz_live.domain.live.repository.LiveSessionRepository;
import com.seohamin.quiz_live.domain.user.entity.User;
import com.seohamin.quiz_live.domain.user.repository.UserRepository;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 라이브 방 채팅 (M1 기록 조회, 보내기)
 * 보내기는 STOMP(/app/live-sessions/{sessionId}/chat)로 받고, 저장이 커밋되면 방 채팅 구독자에게 보낸다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChatService {

    private static final int DEFAULT_SIZE = 50;
    private static final int MAX_SIZE = 100;

    private final ChatMessageRepository chatMessageRepository;
    private final LiveSessionRepository liveSessionRepository;
    private final UserRepository userRepository;
    private final CourseMembershipService courseMembershipService;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * M1 채팅 기록 (멤버), 오래된 순
     * @param afterId 이 ID 다음 메시지부터 (없으면 처음부터)
     * @param size 기본 50, 1~100
     */
    public ChatMessageListResponse getMessages(
            final String userIdStr,
            final Long sessionId,
            final Long afterId,
            final Integer size
    ) {
        final Long userId = Long.parseLong(userIdStr);
        final int pageSize = size == null ? DEFAULT_SIZE : size;
        if (pageSize < 1 || pageSize > MAX_SIZE || (afterId != null && afterId < 0)) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }

        final LiveSession session = getSession(sessionId);
        courseMembershipService.requireMember(session.getCourse().getId(), userId);

        // 하나 더 읽어서 다음 메시지가 있는지 판단
        final List<ChatMessage> found = chatMessageRepository.findBySessionIdAndIdGreaterThanOrderByIdAsc(
                sessionId, afterId == null ? 0L : afterId, Limit.of(pageSize + 1)
        );
        final boolean hasNext = found.size() > pageSize;
        final List<ChatMessageResponse> messages = found.stream()
                .limit(pageSize)
                .map(ChatMessageResponse::from)
                .toList();
        return new ChatMessageListResponse(messages, hasNext);
    }

    /**
     * 채팅 보내기 (멤버), 종료된 방에는 보낼 수 없다
     */
    @Transactional
    public ChatMessageResponse send(final String userIdStr, final Long sessionId, final String content) {
        final Long userId = Long.parseLong(userIdStr);
        // 길이는 프론트(JS)와 같은 UTF-16 기준으로 센다 (이모지는 2자). DB 기준(문자 수)보다 엄격해서 저장 시 넘치지 않는다
        if (content == null || content.isBlank() || content.length() > ChatMessage.CONTENT_MAX) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }

        final LiveSession session = getSession(sessionId);
        courseMembershipService.requireMember(session.getCourse().getId(), userId);
        if (session.getStatus() == SessionStatus.ENDED) {
            throw new CustomException(ExceptionCode.INVALID_SESSION_STATE);
        }

        final User sender = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ExceptionCode.USER_NOT_EXIST));
        final ChatMessage message = chatMessageRepository.save(
                new ChatMessage(session, sender, content, Instant.now().truncatedTo(ChronoUnit.MILLIS))
        );

        final ChatMessageResponse response = ChatMessageResponse.from(message);
        eventPublisher.publishEvent(new ChatMessageSent(response));
        return response;
    }

    private LiveSession getSession(final Long sessionId) {
        return liveSessionRepository.findById(sessionId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
    }
}
