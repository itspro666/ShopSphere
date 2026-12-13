# ShopSphere AI Service

A separate FastAPI service that uses the locally installed Ollama model.

## Runtime defaults

- Model: `qwen3:4b-instruct`
- Ollama URL from Docker: `http://host.docker.internal:11434`
- Service port: `8090`

The AI service is advisory only. Java services remain authoritative for catalogue,
inventory, customer identity, orders, and payments. This first slice provides the
assistant conversation endpoint; verified catalogue retrieval and other AI features
will be added in later phases.

## Run locally on Windows

From the repository root:

```powershell
cd ai-service
py -3.12 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
$env:AI_OLLAMA_BASE_URL = "http://localhost:11434"
$env:AI_OLLAMA_MODEL = "qwen3:4b-instruct"
uvicorn app.main:app --reload --port 8090
```

Check `http://localhost:8090/health` and `http://localhost:8090/docs`.

For Docker Compose, the service uses `host.docker.internal` to reach Ollama
running on the Windows host. No API key or repository `.env` change is required.
