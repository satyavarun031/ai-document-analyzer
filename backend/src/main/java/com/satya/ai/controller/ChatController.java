package com.satya.ai.controller;

import com.satya.ai.dto.ChatDto;
import com.satya.ai.service.RagService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
@CrossOrigin(origins = {"http://localhost:3000", "https://satyavarun031.github.io"})
public class ChatController {

    private final RagService ragService;

    /** Synchronous Q&A */
    @PostMapping
    public ResponseEntity<ChatDto.ChatResponse> chat(
            @Valid @RequestBody ChatDto.ChatRequest request,
            @AuthenticationPrincipal UserDetails user) {
        request.setUserId(user.getUsername());
        return ResponseEntity.ok(ragService.chat(request));
    }

    /** Streaming Q&A via Server-Sent Events */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chatStream(
            @Valid @RequestBody ChatDto.ChatRequest request,
            @AuthenticationPrincipal UserDetails user) {
        request.setUserId(user.getUsername());
        return ragService.chatStream(request);
    }
}
