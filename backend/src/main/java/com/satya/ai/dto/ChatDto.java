package com.satya.ai.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;
import java.util.List;

public class ChatDto {

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class ChatRequest {
        @NotBlank
        private String question;
        @NotBlank
        private String collectionId;
        private String sessionId;
        private String userId; // set from auth context
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class ChatResponse {
        private String answer;
        private String sessionId;
        private List<SourceDoc> sourceDocuments;
        private long processingTimeMs;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class SourceDoc {
        private String documentId;
        private String filename;
        private double relevanceScore;
        private String excerpt;
    }
}
