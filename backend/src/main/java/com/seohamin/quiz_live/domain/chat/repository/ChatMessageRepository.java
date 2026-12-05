package com.seohamin.quiz_live.domain.chat.repository;

import com.seohamin.quiz_live.domain.chat.entity.ChatMessage;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    // 방의 afterId 다음 메시지부터 오래된 순 (보낸 사람 함께 조회)
    @EntityGraph(attributePaths = "sender")
    List<ChatMessage> findBySessionIdAndIdGreaterThanOrderByIdAsc(Long sessionId, Long afterId, Limit limit);
}
