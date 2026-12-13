import logging

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

# Uvicorn owns the handlers; set the application logger level so app INFO
# diagnostics (including Qdrant sync metrics) reach those handlers.
logging.getLogger("app").setLevel(logging.INFO)

from app.routes import router

app = FastAPI(
    title="ShopSphere AI Service",
    version="0.1.0",
    docs_url="/docs",
    redoc_url=None,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:5173", "http://127.0.0.1:5173"],
    allow_credentials=True,
    allow_methods=["GET", "POST"],
    allow_headers=["Authorization", "Content-Type"],
)

app.include_router(router)


@app.get("/health")
async def health() -> dict[str, str]:
    return {"status": "ok", "service": "shopsphere-ai"}
