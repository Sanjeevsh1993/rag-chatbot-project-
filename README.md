# HR Policy RAG Chatbot

Production-grade **Retrieval-Augmented Generation (RAG)** chatbot that answers questions about HR policy documents using **Spring Boot**, **LangChain4j**, **Ollama**, and **Qdrant**.

---

## Architecture

### High-Level System Architecture

```mermaid
graph TB
    Client["Client (curl / UI)"]

    subgraph App ["Spring Boot App :9099"]
        DC["DocumentController\nPOST /documents/ingest"]
        CC["ChatController\nPOST /chat"]
        HC["HealthController\nGET /health"]

        subgraph Ingestion
            PDF["PdfLoaderService"] --> TC["TextCleaner"]
            TC --> CS["ChunkService"]
            CS --> ES["EmbeddingService"]
        end

        subgraph Retrieval
            QE["QueryEmbeddingService"]
            HS["HybridSearchService\nvector + BM25"]
            RK["RerankerService"]
        end

        subgraph Core
            QR["QueryRewriterService"]
            MEM["ConversationMemoryService"]
            SF["SafetyService"]
            CHAT["ChatService"]
        end
    end

    subgraph Infra ["Infrastructure"]
        OLL["Ollama :11434\nllama3 + nomic-embed-text"]
        QDR["Qdrant :6333/:6334\nvector store"]
        REDIS[("Redis :6379\noptional memory")]
    end

    Client --> DC & CC & HC
    DC --> PDF
    ES --> QDR
    CC --> CHAT
    CHAT --> SF & MEM & QR
    QR --> OLL
    CHAT --> QE --> HS --> RK
    HS --> QDR
    CHAT --> OLL
    MEM -.-> REDIS
```

### Ingestion Pipeline

```mermaid
flowchart LR
    A["Upload PDF\nPOST /documents/ingest"] --> B{"Hash\nalready\ningested?"}
    B -- Yes --> C["409 Conflict\nduplicate"]
    B -- No --> D["PdfLoaderService\nApache PDFBox"]
    D --> E["TextCleaner\nremove noise"]
    E --> F["ChunkService\n500 chars / 50 overlap"]
    F --> G["EmbeddingService\nnomic-embed-text 768d"]
    G --> H["VectorStoreService\nQdrant gRPC :6334"]
    H --> I["Register SHA-256\nhash in memory"]
    I --> J["200 OK\nchunksIngested: N"]
```

### Query Retrieval Pipeline

```mermaid
flowchart LR
    A["POST /chat\n{question, sessionId}"] --> B["SafetyService\nguardrail check"]
    B -- invalid --> C["400 rejected"]
    B -- ok --> D["Load conversation\nhistory"]
    D --> E["QueryRewriterService\nLLM standalone rewrite"]
    E --> F["QueryEmbeddingService\nnomic-embed-text"]
    F --> G["HybridSearchService\nvector + BM25 scoring"]
    G --> H["RerankerService\nkeyword overlap boost"]
    H --> I{"chunks\nfound?"}
    I -- No --> J["not found message"]
    I -- Yes --> K["Build Prompt\ncontext + history"]
    K --> L["Ollama llama3\ngenerate answer"]
    L --> M["Save memory\nuser + assistant turn"]
    M --> N["ChatResponse"]
```

### End-to-End Request Flow

```mermaid
sequenceDiagram
    participant C as Client
    participant API as Spring Boot :9099
    participant OLL as Ollama :11434
    participant QDR as Qdrant :6334

    C->>API: POST /chat {question, sessionId}
    API->>API: SafetyService.validate()
    API->>API: ConversationMemory.getHistory(sessionId)
    API->>OLL: QueryRewriter - rewrite if follow-up
    OLL-->>API: standalone question
    API->>OLL: embed rewritten question
    OLL-->>API: query vector [768d]
    API->>QDR: hybrid search topK candidates
    QDR-->>API: scored EmbeddingMatches
    API->>API: BM25 re-score + rerank
    API->>OLL: generate(context + history + question)
    OLL-->>API: answer text
    API->>API: ConversationMemory.save(Q, A)
    API-->>C: {answer, sources, chunksUsed, queryRewritten}
```

---

## Prerequisites

| Tool | Version | Install |
|------|---------|---------|
| Java | 17+ | [adoptium.net](https://adoptium.net/) |
| Maven | 3.8+ | [maven.apache.org](https://maven.apache.org/) |
| Docker | 24+ | [docker.com](https://www.docker.com/) |
| Ollama | latest | [ollama.com](https://ollama.com/download) |

---

## Installation & Setup

### 1. Pull Ollama models
```bash
ollama pull llama3            # LLM for answer generation (~4.7 GB)
ollama pull nomic-embed-text  # Embedding model, 768-dim (~274 MB)
```

### 2. Start infrastructure (Qdrant)
```bash
docker-compose up -d
```

> **Note:** Qdrant is pinned to `v1.7.4` to match LangChain4j Java client `1.7.1`.
> Do **not** change this to `latest` — it will break gRPC vector retrieval.

### 3. Start the application
```bash
mvn spring-boot:run
```

The app auto-creates the `hr-policy` Qdrant collection on startup.

### 4. Generate a sample HR policy PDF
```bash
mvn compile exec:java -Dexec.mainClass="com.example.rag.util.SamplePdfGenerator"
```

Creates `hr-policy.pdf` with 7 HR policy sections (leave, sick leave, WFH, etc.).

---

## Local URLs

| Service | URL |
|---------|-----|
| Spring Boot API | http://localhost:9099 |
| Health check | http://localhost:9099/health |
| Qdrant dashboard | http://localhost:6333/dashboard |
| Ollama API | http://localhost:11434 |

---

## API Documentation

### GET /health
```bash
curl http://localhost:9099/health
```
```json
{ "status": "UP", "service": "RAG Chatbot", "timestamp": "2026-03-06T12:00:00" }
```

---

### POST /documents/ingest

Upload a PDF and run the full ingestion pipeline.

```bash
curl -X POST http://localhost:9099/documents/ingest \
     -F "file=@hr-policy.pdf"

# Custom document name:
curl -X POST http://localhost:9099/documents/ingest \
     -F "file=@hr-policy.pdf" \
     -F "documentName=acme-hr-2025"
```

**Success (200):**
```json
{
  "status": "success",
  "document": "hr-policy.pdf",
  "chunksIngested": 16,
  "message": "Document ingested successfully. You can now ask questions about it."
}
```

**Duplicate (409):**
```json
{
  "status": "duplicate",
  "document": "hr-policy.pdf",
  "message": "Document 'hr-policy.pdf' is already ingested (hash: 3109bdce...)"
}
```

---

### POST /chat

**Stateless (no memory):**
```bash
curl -X POST http://localhost:9099/chat \
     -H "Content-Type: application/json" \
     -d '{"question": "What is the company leave policy?"}'
```

**Stateful (conversation memory with sessionId):**
```bash
# First question
curl -X POST http://localhost:9099/chat \
     -H "Content-Type: application/json" \
     -d '{"question": "What is the sick leave policy?", "sessionId": "user-123"}'

# Follow-up — query is automatically rewritten to standalone question
curl -X POST http://localhost:9099/chat \
     -H "Content-Type: application/json" \
     -d '{"question": "Can I carry it forward?", "sessionId": "user-123"}'
```

**Response:**
```json
{
  "answer": "Employees are entitled to 20 days of paid annual leave per calendar year...",
  "sources": ["hr-policy.pdf"],
  "chunksUsed": 5,
  "sessionId": "user-123",
  "queryRewritten": true,
  "rewrittenQuestion": "Can employees carry forward unused annual leave to the next year?"
}
```

**Prompt injection blocked:**
```json
{
  "answer": "I cannot process that request: Question contains disallowed content.",
  "sources": [],
  "chunksUsed": 0
}
```

---

## Configuration Reference

Edit `src/main/resources/application.yml`:

| Property | Default | Description |
|----------|---------|-------------|
| `server.port` | `9099` | HTTP port |
| `ollama.model` | `llama3` | LLM model |
| `ollama.embedding-model` | `nomic-embed-text` | Embedding model |
| `qdrant.collection` | `hr-policy` | Collection name |
| `qdrant.vector-size` | `768` | Embedding dimensions |
| `ingestion.chunk-size` | `500` | Characters per chunk |
| `ingestion.chunk-overlap` | `50` | Overlap between chunks |
| `retrieval.top-k` | `5` | Final chunks sent to LLM |
| `retrieval.hybrid-search.alpha` | `0.7` | Vector vs BM25 weight (1.0 = vector only) |
| `retrieval.reranker.keyword-weight` | `0.3` | Keyword reranker influence |
| `retrieval.query-rewriting.enabled` | `true` | LLM follow-up rewriting |
| `memory.max-turns` | `10` | Conversation window size |
| `guardrails.max-question-length` | `1000` | Max question characters |

---

## Project Structure

```
src/main/java/com/example/rag/
├── config/
│   ├── OllamaConfig.java              # EmbeddingModel + ChatLanguageModel beans
│   └── VectorDBConfig.java            # QdrantEmbeddingStore, auto-creates collection
├── controller/
│   ├── ChatController.java            # POST /chat
│   ├── DocumentController.java        # POST /documents/ingest
│   ├── GlobalExceptionHandler.java    # 503/409/500 JSON error responses
│   └── HealthController.java          # GET /health
├── guardrails/
│   └── SafetyService.java             # Input validation + prompt injection detection
├── ingestion/
│   ├── ChunkService.java              # Word-boundary-aware text chunker
│   ├── DocumentHashStore.java         # SHA-256 duplicate prevention
│   ├── DuplicateDocumentException.java
│   ├── EmbeddingService.java          # Batch embedding via Ollama
│   ├── IngestionRunner.java           # Pipeline orchestrator + CommandLineRunner
│   ├── PdfLoaderService.java          # Apache PDFBox text extraction
│   ├── TextCleaner.java               # Noise removal / normalisation
│   └── VectorStoreService.java        # Qdrant read/write wrapper
├── memory/
│   ├── ConversationMemoryService.java # In-memory session store (window capped)
│   └── ConversationTurn.java          # Single user/assistant message
├── model/
│   ├── ChatRequest.java               # { question, sessionId? }
│   └── ChatResponse.java              # { answer, sources, chunksUsed, sessionId, queryRewritten }
├── retrieval/
│   ├── HybridSearchService.java       # Vector + BM25 combined scoring
│   ├── QueryEmbeddingService.java     # Embed user query
│   ├── QueryRewriterService.java      # LLM-based follow-up rewriting
│   ├── RerankerService.java           # Keyword overlap + phrase boost reranking
│   └── RetrieverService.java          # Orchestrates embed → hybrid → rerank → filter
├── service/
│   └── ChatService.java               # Full RAG pipeline
└── util/
    └── SamplePdfGenerator.java        # Generates hr-policy.pdf for testing
```

---

## Feature Checklist

| Feature | Status |
|---------|--------|
| PDF upload + text extraction (PDFBox) | ✅ |
| Text cleaning + word-boundary chunking | ✅ |
| Batch embedding (nomic-embed-text 768d) | ✅ |
| Qdrant vector storage (gRPC) | ✅ |
| Duplicate ingestion prevention (SHA-256 hash) | ✅ |
| Vector similarity search | ✅ |
| Hybrid search (vector + BM25) | ✅ |
| Reranking (keyword overlap + phrase boost) | ✅ |
| Query rewriting for follow-up questions | ✅ |
| Conversation memory (sessionId-keyed, windowed) | ✅ |
| Safety guardrails (injection detection, length limit) | ✅ |
| Context-not-found guard (hallucination prevention) | ✅ |
| GET /health endpoint | ✅ |
| POST /chat | ✅ |
| POST /documents/ingest | ✅ |
| Docker Compose (Qdrant) | ✅ |
| Unit tests (22 tests, 0 failures) | ✅ |

---

## Running Tests

```bash
mvn test
```

Expected: **22 tests, 0 failures, BUILD SUCCESS**

---

## Troubleshooting

### "Cannot connect to Ollama at localhost:11434"
```bash
# Windows
"C:\Users\<user>\AppData\Local\Programs\Ollama\ollama.exe" serve
# macOS / Linux
ollama serve
```

### "Length of vector a (0) must be equal to the length of vector b (768)"
Qdrant Docker image version mismatch. Ensure `docker-compose.yml` uses `qdrant/qdrant:v1.7.4`:
```bash
docker-compose down && rm -rf qdrant_data && docker-compose up -d
```

### Port conflict
The app uses port `9099`. Docker Desktop occupies `8080/8090`. Change `server.port` in `application.yml` if needed.

### Ingestion returns 0 chunks
The PDF must be text-based (not a scanned image). Use `SamplePdfGenerator` to create a test PDF.

---

## Redis Conversation Memory (Optional)

To persist conversation history across app restarts:

1. Uncomment `redis:` service in `docker-compose.yml`
2. Add to `pom.xml`: `spring-boot-starter-data-redis`
3. Set `memory.type: redis` in `application.yml`
4. Implement `RedisConversationMemoryService` using `StringRedisTemplate`

---

## Cloud Deployment

The app is designed for cloud migration:

- **Docker image:** `mvn spring-boot:build-image`
- Swap `OllamaConfig` beans for **AWS Bedrock**, **Azure OpenAI**, or **Anthropic Claude**
- Replace Qdrant with **Pinecone**, **Weaviate Cloud**, or **pgvector on RDS**
- Use **AWS ElastiCache Redis** for persistent conversation memory
- Deploy with Kubernetes using standard Spring Boot Deployment + Service manifests
