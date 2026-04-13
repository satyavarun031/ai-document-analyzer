package com.satya.ai.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.List;

@Entity
@Table(name = "documents")
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class Document {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String filename;

    @Column(nullable = false)
    private String originalFilename;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DocumentType type;

    @Column(nullable = false)
    private String collectionId;

    @Column(nullable = false)
    private String uploadedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProcessingStatus status;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    private Integer chunkCount;
    private Long fileSizeBytes;

    @Column(updatable = false)
    private Instant uploadedAt = Instant.now();

    private Instant processedAt;

    public enum DocumentType { PDF, DOCX, TXT, MD }
    public enum ProcessingStatus { PENDING, PROCESSING, COMPLETED, FAILED }
}
