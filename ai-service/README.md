# ShopSphere AI Service

A low-memory FastAPI service using the existing local Ollama model. Java services remain
the source of truth for catalogue, inventory, identity, orders and payments.

## Runtime

- Python: 3.12
- Chat model: `qwen3:4b-instruct`
- Ollama URL in Docker: `http://host.docker.internal:11434`
- API port: `8090`
- No vector database, embedding model, PyTorch, Transformers or new model download is required.

## Capabilities

| Capability | Implementation |
|---|---|
| Shopping assistant | Local Ollama chat grounded in live catalogue results |
| RAG | Retrieves current product records and supplies verified context to the model |
| Agents | Constrained shopping agent with catalogue-search/recommendation tools only |
| Semantic-style search | Local-model relevance reranking over catalogue candidates; not vector embeddings |
| Recommendations | In-stock, category, budget and relevance ranking from catalogue data |
| Visual search | Optional Ollama vision-model adapter; disabled unless an already-installed vision model is configured |

Visual search is implemented but returns HTTP 503 until a vision model is configured.
The installed Qwen3 4B Instruct model is used for text tasks; no vision capability is assumed.
The semantic search endpoint uses model-assisted reranking, not embedding vectors.

## API

- `GET /health`
- `GET /api/ai/capabilities`
- `POST /api/ai/chat` — `{"message":"Show wireless headphones under 3000","history":[]}`
- `POST /api/ai/search` — `{"query":"something for listening to music","limit":8}`
- `POST /api/ai/recommendations` — `{"query":"popular electronics","category":"Electronics","max_price":5000,"limit":8}`
- `POST /api/ai/agent` — `{"message":"Recommend a gift under 2000"}`
- `POST /api/ai/visual-search` — JSON with `image_base64` and `mime_type`; requires an existing vision model.
- Interactive API docs: `/docs`

## Run locally on Windows

```powershell
$Python = "$env:LOCALAPPDATA\Programs\Python\Python312\python.exe"
cd ai-service
$env:AI_OLLAMA_BASE_URL = "http://localhost:11434"
$env:AI_OLLAMA_MODEL = "qwen3:4b-instruct"
$env:AI_PRODUCT_SERVICE_URL = "http://localhost:8082"
& $Python -m uvicorn app.main:app --host 127.0.0.1 --port 8090
```

For Docker Compose, the service uses `host.docker.internal` to reach Ollama and
`product-service:8082` for the catalogue. No repository `.env` change is required.

## Tests

```powershell
& $Python -m unittest discover -s tests -v
```

The AI assistant is advisory only. It cannot place orders, change account data, process
payments, or override Java-service security and business rules.
