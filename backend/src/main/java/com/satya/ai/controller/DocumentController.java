package com.satya.ai.controller;

import com.satya.ai.model.Document;
import com.satya.ai.service.DocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@RestController
@RequestMapping("/api/v1/documents")
@RequiredArgsConstructor
@CrossOrigin(origins = {"http://localhost:3000", "https://satyavarun031.github.io"})
public class DocumentController {

    private final DocumentService documentService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Document> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("collectionId") String collectionId,
            @AuthenticationPrincipal UserDetails user) {
        Document doc = documentService.upload(file, collectionId, user.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(doc);
    }

    @GetMapping("/collections/{collectionId}")
    public ResponseEntity<List<Document>> listCollection(
            @PathVariable String collectionId,
            @AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(documentService.listByCollection(collectionId, user.getUsername()));
    }

    @DeleteMapping("/{documentId}")
    public ResponseEntity<Void> delete(
            @PathVariable String documentId,
            @AuthenticationPrincipal UserDetails user) {
        documentService.delete(documentId, user.getUsername());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{documentId}/status")
    public ResponseEntity<Document> status(@PathVariable String documentId) {
        return ResponseEntity.ok(documentService.getStatus(documentId));
    }
}
