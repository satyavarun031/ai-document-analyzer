package com.satya.ai.service;

import com.satya.ai.dto.ChatDto;
import com.satya.ai.model.ChatMessage;
import com.satya.ai.repository.ChatMessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.time.Instant;
import java.util.*;

/**
 * RAG (Retrieval-Augmented Generation) Service.
 *
 * Pipeline:
 * 1. Embed user question → GCP Vertex AI textembedding-gecko
 * 2. Vector similarity search → find top-K relevant chunks
 * 3. Assemble context from retrieved chunks
 * 4. Generate grounded answer → Vertex AI Gemini Pro (streaming)
 * 5. Persist conversation history for multi-turn context
 *
 * @author Satya Varun Bandi
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagService {

    private final VertexAiService vertexAiService;
    private final VectorSearchService vectorSearchService;
    private final ChatMessageRepository chatMessageRepo;

    @Value("${rag.top-k-chunks:5}")
    private int topKChunks;

    @Value("${rag.max-context-tokens:4096}")
    private int maxContextTokens;

    /**
     * Non-streaming chat completion.
     */
    public ChatDto.ChatResponse chat(ChatDto.ChatRequest request) {
        long start = System.currentTimeMillis();
        log.info("RAG chat request — collection={} session={}", request.getCollectionId(), request.getSessionId());

        // Step 1: Embed question
        List<Float> questionEmbedding = vertexAiService.embed(request.getQuestion());

        // Step 2: Retrieve top-K relevant chunks
        List<VectorSearchService.RetrievedChunk> chunks = vectorSearchService.search(
                request.getCollectionId(), questionEmbedding, topKChunks);

        // Step 3: Build context
        String context = buildContext(chunks);

        // Step 4: Get conversation history for multi-turn
        List<ChatMessage> history = chatMessageRepo
                .findBySessionIdOrderByCreatedAtAsc(request.getSessionId());

        // Step 5: Generate answer
        String prompt = buildPrompt(request.getQuestion(), context, history);
        String answer = vertexAiService.generateAnswer(prompt);

        // Step 6: Persist both messages
        ChatMessage userMsg = ChatMessage.builder()
                .sessionId(request.getSessionId())
                .collectionId(request.getCollectionId())
                .userId(request.getUserId())
                .role(ChatMessage.Role.USER)
                .content(request.getQuestion())
                .createdAt(Instant.now())
                .build();

        ChatMessage assistantMsg = ChatMessage.builder()
                .sessionId(request.getSessionId())
                .collectionId(request.getCollectionId())
                .userId(request.getUserId())
                .role(ChatMessage.Role.ASSISTANT)
                .content(answer)
                .sourceDocumentIds(chunks.stream().map(VectorSearchService.RetrievedChunk::documentId).toList())
                .relevanceScore(chunks.isEmpty() ? 0.0 : chunks.get(0).score())
                .createdAt(Instant.now())
                .build();

        chatMessageRepo.saveAll(List.of(userMsg, assistantMsg));

        long elapsed = System.currentTimeMillis() - start;
        log.info("RAG answer generated in {}ms — {} source chunks used", elapsed, chunks.size());

        return ChatDto.ChatResponse.builder()
                .answer(answer)
                .sessionId(request.getSessionId())
                .sourceDocuments(chunks.stream()
                        .map(c -> ChatDto.SourceDoc.builder()
                                .documentId(c.documentId())
                                .filename(c.filename())
                                .relevanceScore(c.score())
                                .excerpt(c.text().substring(0, Math.min(200, c.text().length())))
                                .build())
                        .toList())
                .processingTimeMs(elapsed)
                .build();
    }

    /**
     * Streaming chat completion via SSE.
     */
    public Flux<String> chatStream(ChatDto.ChatRequest request) {
        List<Float> questionEmbedding = vertexAiService.embed(request.getQuestion());
        List<VectorSearchService.RetrievedChunk> chunks = vectorSearchService.search(
                request.getCollectionId(), questionEmbedding, topKChunks);
        String context = buildContext(chunks);
        List<ChatMessage> history = chatMessageRepo
                .findBySessionIdOrderByCreatedAtAsc(request.getSessionId());
        String prompt = buildPrompt(request.getQuestion(), context, history);
        return vertexAiService.generateAnswerStream(prompt);
    }

    private String buildContext(List<VectorSearchService.RetrievedChunk> chunks) {
        if (chunks.isEmpty()) return "No relevant documents found in the collection.";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            sb.append("--- Source ").append(i + 1)
              .append(" (").append(chunks.get(i).filename()).append(") ---\n")
              .append(chunks.get(i).text()).append("\n\n");
        }
        return sb.toString();
    }

    private String buildPrompt(String question, String context, List<ChatMessage> history) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are an intelligent document assistant. Answer the user's question based ONLY on the provided context.\n");
        prompt.append("If the context does not contain enough information, say so clearly.\n\n");
        prompt.append("CONTEXT:\n").append(context).append("\n");

        if (!history.isEmpty()) {
            prompt.append("CONVERSATION HISTORY:\n");
            int start = Math.max(0, history.size() - 6); // last 3 turns
            for (int i = start; i < history.size(); i++) {
                ChatMessage m = history.get(i);
                prompt.append(m.getRole().name()).append(": ").append(m.getContent()).append("\n");
            }
            prompt.append("\n");
        }

        prompt.append("USER QUESTION: ").append(question).append("\n\nASSISTANT:");
        return prompt.toString();
    }
}
