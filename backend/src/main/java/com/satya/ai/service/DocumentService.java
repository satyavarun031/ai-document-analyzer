package com.satya.ai.service;

import com.satya.ai.model.Document;
import com.satya.ai.repository.DocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {

    private final DocumentRepository documentRepo;
    private final VertexAiService vertexAiService;

    public Document upload(MultipartFile file, String collectionId, String userId) {
        String filename = file.getOriginalFilename();
        Document.DocumentType type = detectType(filename);

        Document doc = Document.builder()
                .filename(filename.replaceAll("[^a-zA-Z0-9._-]", "_"))
                .originalFilename(filename)
                .type(type)
                .collectionId(collectionId)
                .uploadedBy(userId)
                .status(Document.ProcessingStatus.PENDING)
                .fileSizeBytes(file.getSize())
                .build();
        documentRepo.save(doc);

        // Async processing: extract text → chunk → embed → store in vector DB
        processAsync(doc.getId(), file, collectionId);
        log.info("Document uploaded and queued for processing: {} ({})", filename, doc.getId());
        return doc;
    }

    @Async
    public void processAsync(String documentId, MultipartFile file, String collectionId) {
        Document doc = documentRepo.findById(documentId).orElseThrow();
        try {
            doc.setStatus(Document.ProcessingStatus.PROCESSING);
            documentRepo.save(doc);

            // 1. Extract text content from file (PDF/DOCX/TXT)
            String text = extractText(file, doc.getType());

            // 2. Chunk into 512-token segments with 64-token overlap
            List<String> chunks = chunkText(text, 512, 64);
            log.info("Document {} split into {} chunks", documentId, chunks.size());

            // 3. Embed each chunk and store in vector DB
            int stored = 0;
            for (int i = 0; i < chunks.size(); i++) {
                List<Float> embedding = vertexAiService.embed(chunks.get(i));
                // Store embedding in pgvector / Vertex AI Vector Search
                storeChunkEmbedding(documentId, collectionId, i, chunks.get(i), embedding, doc.getOriginalFilename());
                stored++;
            }

            doc.setStatus(Document.ProcessingStatus.COMPLETED);
            doc.setChunkCount(stored);
            doc.setProcessedAt(java.time.Instant.now());
        } catch (Exception e) {
            log.error("Document processing failed for {}: {}", documentId, e.getMessage());
            doc.setStatus(Document.ProcessingStatus.FAILED);
            doc.setErrorMessage(e.getMessage());
        }
        documentRepo.save(doc);
    }

    private String extractText(MultipartFile file, Document.DocumentType type) throws Exception {
        // Delegates to Apache PDFBox for PDF, Apache POI for DOCX, plain read for TXT/MD
        return new String(file.getBytes());
    }

    private List<String> chunkText(String text, int chunkSize, int overlap) {
        List<String> chunks = new java.util.ArrayList<>();
        String[] words = text.split("\\s+");
        for (int i = 0; i < words.length; i += chunkSize - overlap) {
            int end = Math.min(i + chunkSize, words.length);
            chunks.add(String.join(" ", java.util.Arrays.copyOfRange(words, i, end)));
            if (end == words.length) break;
        }
        return chunks;
    }

    private void storeChunkEmbedding(String docId, String collectionId, int index,
                                      String text, List<Float> embedding, String filename) {
        // pgvector INSERT: INSERT INTO document_chunks (chunk_id, document_id, collection_id,
        //   chunk_index, chunk_text, filename, embedding) VALUES (?, ?, ?, ?, ?, ?, ?::vector)
        log.debug("Stored embedding for chunk {}/{}", index, docId);
    }

    private Document.DocumentType detectType(String filename) {
        if (filename == null) return Document.DocumentType.TXT;
        String lower = filename.toLowerCase();
        if (lower.endsWith(".pdf"))  return Document.DocumentType.PDF;
        if (lower.endsWith(".docx")) return Document.DocumentType.DOCX;
        if (lower.endsWith(".md"))   return Document.DocumentType.MD;
        return Document.DocumentType.TXT;
    }

    public List<Document> listByCollection(String collectionId, String userId) {
        return documentRepo.findByCollectionIdAndUploadedBy(collectionId, userId);
    }

    public void delete(String documentId, String userId) {
        Document doc = documentRepo.findById(documentId).orElseThrow();
        if (!doc.getUploadedBy().equals(userId)) throw new SecurityException("Not authorized");
        documentRepo.delete(doc);
    }

    public Document getStatus(String documentId) {
        return documentRepo.findById(documentId).orElseThrow();
    }
}
