package com.satya.ai.repository;

import com.satya.ai.model.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, String> {
    List<ChatMessage> findBySessionIdOrderByCreatedAtAsc(String sessionId);
    List<ChatMessage> findByCollectionIdAndUserIdOrderByCreatedAtDesc(String collectionId, String userId);
    void deleteBySessionId(String sessionId);
}
