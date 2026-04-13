package com.satya.ai.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.List;

@Entity
@Table(name = "chat_messages")
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class ChatMessage {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String sessionId;

    @Column(nullable = false)
    private String collectionId;

    @Column(nullable = false)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @ElementCollection
    @CollectionTable(name = "message_sources", joinColumns = @JoinColumn(name = "message_id"))
    @Column(name = "source_document_id")
    private List<String> sourceDocumentIds;

    private Double relevanceScore;

    @Column(updatable = false)
    private Instant createdAt = Instant.now();

    public enum Role { USER, ASSISTANT }
}
