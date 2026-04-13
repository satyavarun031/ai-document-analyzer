"""
Document Processor — AI Document Analyzer
Handles PDF/DOCX/TXT text extraction, smart chunking, and embedding via GCP Vertex AI.

Author: Satya Varun Bandi
"""

import os
import json
import time
import logging
from pathlib import Path
from typing import Generator

import vertexai
from vertexai.language_models import TextEmbeddingModel
import psycopg2
from psycopg2.extras import execute_values

# PDF + DOCX
try:
    import pdfplumber
    from docx import Document as DocxDocument
except ImportError:
    pass

logging.basicConfig(level=logging.INFO, format='%(asctime)s %(levelname)s %(message)s')
log = logging.getLogger(__name__)

# ─── CONFIG ─────────────────────────────────────────────────────────────────

GCP_PROJECT    = os.getenv("GCP_PROJECT_ID", "your-project-id")
GCP_LOCATION   = os.getenv("GCP_LOCATION", "us-central1")
EMBED_MODEL    = "textembedding-gecko@003"
CHUNK_SIZE     = 512       # tokens (approx words)
CHUNK_OVERLAP  = 64
DB_URL         = os.getenv("DATABASE_URL", "postgresql://postgres:postgres@localhost:5432/aidb")

# ─── INIT ────────────────────────────────────────────────────────────────────

vertexai.init(project=GCP_PROJECT, location=GCP_LOCATION)
embed_model = TextEmbeddingModel.from_pretrained(EMBED_MODEL)

# ─── TEXT EXTRACTION ─────────────────────────────────────────────────────────

def extract_text(filepath: str, filetype: str) -> str:
    """Extract plain text from PDF, DOCX, or TXT files."""
    path = Path(filepath)
    if filetype == "PDF":
        with pdfplumber.open(path) as pdf:
            pages = [page.extract_text() or "" for page in pdf.pages]
        return "\n\n".join(pages)
    elif filetype == "DOCX":
        doc = DocxDocument(path)
        return "\n".join(p.text for p in doc.paragraphs if p.text.strip())
    else:
        return path.read_text(encoding="utf-8")

# ─── CHUNKING ────────────────────────────────────────────────────────────────

def chunk_text(text: str, chunk_size: int = CHUNK_SIZE,
               overlap: int = CHUNK_OVERLAP) -> Generator[str, None, None]:
    """
    Sentence-aware chunking with overlap.
    Splits on sentence boundaries to preserve semantic coherence.
    """
    import re
    sentences = re.split(r'(?<=[.!?])\s+', text.strip())
    buffer = []
    buffer_len = 0

    for sentence in sentences:
        words = sentence.split()
        if buffer_len + len(words) > chunk_size and buffer:
            yield " ".join(buffer)
            # Keep last `overlap` words for context continuity
            overlap_words = buffer[-overlap:] if len(buffer) > overlap else buffer
            buffer = overlap_words.copy()
            buffer_len = len(buffer)
        buffer.extend(words)
        buffer_len += len(words)

    if buffer:
        yield " ".join(buffer)

# ─── EMBEDDING ───────────────────────────────────────────────────────────────

def embed_chunks(chunks: list[str], batch_size: int = 5) -> list[list[float]]:
    """
    Embed chunks in batches using textembedding-gecko@003.
    Returns 768-dimensional vectors.
    """
    embeddings = []
    for i in range(0, len(chunks), batch_size):
        batch = chunks[i:i + batch_size]
        results = embed_model.get_embeddings(batch)
        embeddings.extend([r.values for r in results])
        log.info(f"Embedded batch {i//batch_size + 1}/{(len(chunks)-1)//batch_size + 1}")
        time.sleep(0.1)  # respect rate limits
    return embeddings

# ─── STORAGE ─────────────────────────────────────────────────────────────────

def store_embeddings(document_id: str, collection_id: str, filename: str,
                     chunks: list[str], embeddings: list[list[float]]) -> int:
    """
    Store chunk embeddings in PostgreSQL with pgvector extension.
    Requires: CREATE EXTENSION vector; and the document_chunks table.
    """
    conn = psycopg2.connect(DB_URL)
    cur = conn.cursor()

    # Ensure pgvector extension and table exist
    cur.execute("CREATE EXTENSION IF NOT EXISTS vector;")
    cur.execute("""
        CREATE TABLE IF NOT EXISTS document_chunks (
            id          UUID DEFAULT gen_random_uuid() PRIMARY KEY,
            document_id TEXT NOT NULL,
            collection_id TEXT NOT NULL,
            chunk_index INTEGER NOT NULL,
            chunk_text  TEXT NOT NULL,
            filename    TEXT NOT NULL,
            embedding   vector(768),
            created_at  TIMESTAMPTZ DEFAULT NOW()
        );
        CREATE INDEX IF NOT EXISTS idx_chunks_collection
            ON document_chunks (collection_id);
        CREATE INDEX IF NOT EXISTS idx_chunks_embedding
            ON document_chunks USING ivfflat (embedding vector_cosine_ops)
            WITH (lists = 100);
    """)

    records = [
        (document_id, collection_id, idx, text, filename, embedding)
        for idx, (text, embedding) in enumerate(zip(chunks, embeddings))
    ]

    execute_values(cur, """
        INSERT INTO document_chunks
            (document_id, collection_id, chunk_index, chunk_text, filename, embedding)
        VALUES %s
    """, records, template="(%s, %s, %s, %s, %s, %s::vector)")

    conn.commit()
    cur.close()
    conn.close()
    return len(records)

# ─── MAIN PIPELINE ───────────────────────────────────────────────────────────

def process_document(document_id: str, filepath: str, filetype: str,
                     collection_id: str, filename: str) -> dict:
    """Full pipeline: extract → chunk → embed → store."""
    log.info(f"Processing document: {filename} ({document_id})")
    start = time.time()

    text = extract_text(filepath, filetype)
    log.info(f"Extracted {len(text)} characters from {filename}")

    chunks = list(chunk_text(text))
    log.info(f"Created {len(chunks)} chunks")

    embeddings = embed_chunks(chunks)
    log.info(f"Generated {len(embeddings)} embeddings")

    stored = store_embeddings(document_id, collection_id, filename, chunks, embeddings)

    elapsed = time.time() - start
    result = {
        "document_id":   document_id,
        "filename":      filename,
        "chunk_count":   stored,
        "processing_s":  round(elapsed, 2),
        "status":        "COMPLETED"
    }
    log.info(f"Done: {json.dumps(result)}")
    return result


if __name__ == "__main__":
    import sys
    if len(sys.argv) < 5:
        print("Usage: python processor.py <document_id> <filepath> <filetype> <collection_id> <filename>")
        sys.exit(1)
    result = process_document(sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4], sys.argv[5])
    print(json.dumps(result, indent=2))
