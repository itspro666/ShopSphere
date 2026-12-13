# ShopSphere AI Service

A local-first FastAPI AI service. Java services remain the source of truth for catalogue,
inventory, identity, orders and payments.

## Runtime

- Python: 3.12
- Chat model: `qwen3:4b-instruct`
- Embedding model: `nomic-embed-text` (768 dimensions)
- Vector database: Qdrant, persisted in the `qdrant_data` Docker volume
- Ollama URL in Docker: `http://host.docker.internal:11434`
- Qdrant URL in Docker: `http://qdrant:6333`
- API port: `8090`

## Capabilities

| Capability | Implementation |
|---|---|
| Shopping assistant | Local Ollama chat grounded in live catalogue results |
| Product RAG | Live catalogue records embedded and indexed in Qdrant |
| Semantic search | Dense vector similarity using Ollama embeddings and Qdrant |
| Recommendations | In-stock, category, budget and relevance ranking from catalogue data |
| Agents | Constrained shopping agent with catalogue-search/recommendation tools only |
| Visual search | Optional Ollama vision-model adapter; disabled until a vision model is configured |

The vector collection is created automatically on first search. The current product catalogue
is re-embedded and upserted before vector search, so repeated requests update existing points
rather than duplicating them. Product IDs are stable Qdrant point IDs.

## First-time setup on Windows

Start Ollama on Windows, then pull the embedding model:

```powershell
ollama pull nomic-embed-text
ollama list
```

The existing `qwen3:4b-instruct` chat model is not replaced. No `.env` edit is required.

Start the vector database and AI service:

```powershell
cd D:\ShopSphere
docker compose config --quiet
docker compose up -d qdrant ai-service gateway
docker compose ps qdrant ai-service gateway
```

Check Qdrant:

```powershell
Invoke-RestMethod http://localhost:6333/collections
```

Check AI capabilities:

```powershell
Invoke-RestMethod http://localhost:8080/api/ai/capabilities
```

## API

- `GET /health`
- `GET /api/ai/capabilities`
- `POST /api/ai/chat` — `{"message":"Show wireless headphones","history":[]}`
- `POST /api/ai/search` — `{"query":"something for listening to music","limit":8}`
- `POST /api/ai/recommendations` — `{"query":"popular electronics","category":"Electronics","max_price":5000,"limit":8}`
- `POST /api/ai/agent` — `{"message":"Recommend a gift under 2000"}`
- `POST /api/ai/visual-search` — JSON with `image_base64` and `mime_type`; requires an existing vision model.
- Interactive API docs: `/docs`

## Retrieval behavior and resilience

Semantic search uses dense vectors when Ollama embeddings and Qdrant are available. If vector
infrastructure is temporarily unavailable, the endpoint falls back to the existing local-model
query expansion and lexical ranking. Budget and stock constraints are applied to vector results
using the authoritative product catalogue data.

## Tests

```powershell
$Python = "$env:LOCALAPPDATA\Programs\Python\Python312\python.exe"
cd D:\ShopSphere\ai-service
& $Python -m unittest discover -s tests -v
```

The assistant is advisory only. It cannot place orders, change account data, process payments,
or override Java-service security and business rules.
