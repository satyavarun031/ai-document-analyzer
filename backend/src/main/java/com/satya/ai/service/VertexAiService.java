package com.satya.ai.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import java.util.*;

/**
 * GCP Vertex AI integration.
 * - textembedding-gecko@003 for embeddings (768-dim vectors)
 * - gemini-1.5-pro for text generation (streaming + non-streaming)
 *
 * @author Satya Varun Bandi
 */
@Slf4j
@Service
public class VertexAiService {

    private final WebClient webClient;

    @Value("${gcp.project-id}")
    private String projectId;

    @Value("${gcp.location:us-central1}")
    private String location;

    @Value("${gcp.embedding-model:textembedding-gecko@003}")
    private String embeddingModel;

    @Value("${gcp.generation-model:gemini-1.5-pro}")
    private String generationModel;

    public VertexAiService(WebClient.Builder builder,
                           @Value("${gcp.access-token:}") String accessToken) {
        this.webClient = builder
                .baseUrl("https://us-central1-aiplatform.googleapis.com")
                .defaultHeader("Authorization", "Bearer " + accessToken)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /**
     * Generate 768-dimension embedding vector for text using textembedding-gecko.
     */
    @SuppressWarnings("unchecked")
    public List<Float> embed(String text) {
        log.debug("Generating embedding for text of length {}", text.length());

        Map<String, Object> requestBody = Map.of(
                "instances", List.of(Map.of("content", text)),
                "parameters", Map.of("outputDimensionality", 768)
        );

        try {
            Map<String, Object> response = webClient.post()
                    .uri("/v1/projects/{projectId}/locations/{location}/publishers/google/models/{model}:predict",
                            projectId, location, embeddingModel)
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            List<Map<String, Object>> predictions = (List<Map<String, Object>>) response.get("predictions");
            Map<String, Object> embeddingData = (Map<String, Object>) predictions.get(0).get("embeddings");
            List<Number> values = (List<Number>) embeddingData.get("values");

            return values.stream().map(Number::floatValue).toList();
        } catch (Exception e) {
            log.error("Vertex AI embedding failed: {}", e.getMessage());
            // Return zero vector as fallback — caller should handle this
            return Collections.nCopies(768, 0.0f);
        }
    }

    /**
     * Non-streaming text generation via Gemini.
     */
    @SuppressWarnings("unchecked")
    public String generateAnswer(String prompt) {
        Map<String, Object> requestBody = Map.of(
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", List.of(Map.of("text", prompt))
                )),
                "generationConfig", Map.of(
                        "temperature", 0.2,
                        "topP", 0.8,
                        "topK", 40,
                        "maxOutputTokens", 2048
                ),
                "safetySettings", List.of(
                        Map.of("category", "HARM_CATEGORY_HATE_SPEECH", "threshold", "BLOCK_MEDIUM_AND_ABOVE"),
                        Map.of("category", "HARM_CATEGORY_DANGEROUS_CONTENT", "threshold", "BLOCK_MEDIUM_AND_ABOVE")
                )
        );

        try {
            Map<String, Object> response = webClient.post()
                    .uri("/v1/projects/{projectId}/locations/{location}/publishers/google/models/{model}:generateContent",
                            projectId, location, generationModel)
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            List<Map<String, Object>> candidates = (List<Map<String, Object>>) response.get("candidates");
            Map<String, Object> content = (Map<String, Object>) candidates.get(0).get("content");
            List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
            return (String) parts.get(0).get("text");
        } catch (Exception e) {
            log.error("Vertex AI generation failed: {}", e.getMessage());
            return "I encountered an error generating a response. Please try again.";
        }
    }

    /**
     * Streaming text generation — returns token-by-token Flux for SSE.
     */
    public Flux<String> generateAnswerStream(String prompt) {
        Map<String, Object> requestBody = Map.of(
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", List.of(Map.of("text", prompt))
                )),
                "generationConfig", Map.of("temperature", 0.2, "maxOutputTokens", 2048)
        );

        return webClient.post()
                .uri("/v1/projects/{projectId}/locations/{location}/publishers/google/models/{model}:streamGenerateContent",
                        projectId, location, generationModel)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToFlux(String.class)
                .onErrorReturn("[Error generating response]");
    }
}
