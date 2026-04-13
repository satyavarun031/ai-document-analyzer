package com.satya.ai.repository;

import com.satya.ai.model.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DocumentRepository extends JpaRepository<Document, String> {
    List<Document> findByCollectionIdAndUploadedBy(String collectionId, String uploadedBy);
    List<Document> findByCollectionId(String collectionId);
}
