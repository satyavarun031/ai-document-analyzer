# 🤖 AI Document Analyzer (RAG)

> Enterprise RAG system — GCP Vertex AI (textembedding-gecko + Gemini 1.5 Pro) + Spring Boot 3 + pgvector + React.

![Java](https://img.shields.io/badge/Java-17-orange?style=flat-square&logo=openjdk)
![GCP](https://img.shields.io/badge/GCP-Vertex%20AI-4285F4?style=flat-square&logo=googlecloud)
![Python](https://img.shields.io/badge/Python-3.11-blue?style=flat-square&logo=python)

## Architecture
```
Upload PDF/DOCX → Python Processor → textembedding-gecko (768-dim) → pgvector
                                                                          ↓
User Question → Embed Question → Vector Similarity Search → Top-K Chunks
                                                                  ↓
                                               Gemini 1.5 Pro (grounded answer)
                                                                  ↓
                                              React SSE Chat UI (streaming)
```

## Features
- Multi-format ingestion: PDF, DOCX, TXT, Markdown
- Sentence-aware chunking with 64-token overlap
- 768-dim embeddings via `textembedding-gecko@003`
- IVFFlat index on pgvector for fast ANN search
- Multi-turn conversation with session history
- Streaming responses via Server-Sent Events
- Source citations with relevance scores

## Quick Start
```bash
git clone https://github.com/satyavarun031/ai-document-analyzer
cd ai-document-analyzer

# Set GCP credentials
export GCP_PROJECT_ID=your-project-id
export GCP_ACCESS_TOKEN=$(gcloud auth print-access-token)

# Start backend
docker-compose up -d
cd backend && ./mvnw spring-boot:run

# Install Python processor
cd document-processor && pip install -r requirements.txt

# Start frontend
cd frontend && npm install && npm run dev
```

## Author
**Satya Varun Bandi** · [LinkedIn](https://www.linkedin.com/in/satya-varun/) · [Portfolio](https://satyavarun031.github.io)
