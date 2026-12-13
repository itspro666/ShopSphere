from fastapi import APIRouter, HTTPException

from app.agents import run_shopping_agent
from app.catalog import CatalogUnavailable, get_products
from app.config import settings
from app.ollama import OllamaUnavailable, describe_image, generate_reply
from app.retrieval import catalogue_context, rank_products, retrieve, semantic_retrieve
from app.schemas import (
    AgentRequest,
    ChatRequest,
    ChatResponse,
    RecommendationRequest,
    SearchRequest,
    VisualSearchRequest,
)
from app.vector_store import vector_status

router = APIRouter(prefix="/api/ai", tags=["ShopSphere AI"])


def _service_error(exc: Exception) -> HTTPException:
    return HTTPException(status_code=503, detail=str(exc))


@router.post("/chat", response_model=ChatResponse)
async def chat(request: ChatRequest) -> ChatResponse:
    message = request.message.strip()
    if len(message) > settings.max_message_chars:
        raise HTTPException(status_code=413, detail="Message is too long.")
    try:
        # Chat and dedicated search must share the same semantic catalogue retrieval.
        # semantic_retrieve falls back to query expansion + lexical ranking if Qdrant
        # or embeddings are temporarily unavailable.
        products = await semantic_retrieve(message, limit=8)
        context = catalogue_context(products)
        history = [{"role": item.role, "content": item.content} for item in request.history[-12:]]
        reply = await generate_reply(message, history, context)
    except (CatalogUnavailable, OllamaUnavailable) as exc:
        raise _service_error(exc) from exc
    return ChatResponse(reply=reply, model=settings.ollama_model, products=products)


@router.post("/search")
async def semantic_search(request: SearchRequest) -> dict:
    """Dense vector retrieval from Ollama embeddings and Qdrant."""
    try:
        matches = await semantic_retrieve(request.query, request.limit)
        mode = "qdrant_dense_vector" if await vector_status() else "catalogue_lexical_fallback"
        return {"query": request.query, "mode": mode, "products": matches}
    except (CatalogUnavailable, OllamaUnavailable) as exc:
        raise _service_error(exc) from exc


@router.post("/recommendations")
async def recommendations(request: RecommendationRequest) -> dict:
    try:
        products = await get_products()
    except CatalogUnavailable as exc:
        raise _service_error(exc) from exc
    filtered = [
        item for item in products
        if item["availableStock"] > 0
        and (not request.category or item["category"].casefold() == request.category.casefold())
        and (request.max_price is None or item["price"] <= request.max_price)
    ]
    return {"mode": "catalogue_signals", "products": rank_products(request.query, filtered, request.limit)}


@router.post("/agent")
async def shopping_agent(request: AgentRequest) -> dict:
    try:
        result = await run_shopping_agent(request.message)
        if result["products"]:
            result["answer"] = await generate_reply(
                request.message, [], catalogue_context(result["products"])
            )
        else:
            result["answer"] = "I couldn't find matching in-stock products. Try another product name or category."
        result["model"] = settings.ollama_model
        return result
    except (CatalogUnavailable, OllamaUnavailable) as exc:
        raise _service_error(exc) from exc


@router.post("/visual-search")
async def visual_search(request: VisualSearchRequest) -> dict:
    try:
        description = await describe_image(request.image_base64, request.mime_type)
        matches = await retrieve(description, request.limit)
        return {"mode": "vision_model_catalogue_search", "description": description, "products": matches}
    except OllamaUnavailable as exc:
        raise _service_error(exc) from exc
    except CatalogUnavailable as exc:
        raise _service_error(exc) from exc


@router.get("/capabilities")
async def capabilities() -> dict:
    available = await vector_status()
    return {
        "chat": True,
        "rag": True,
        "agents": True,
        "semantic_search": "qdrant_dense_vector" if available else "qdrant_configured_awaiting_index",
        "recommendations": True,
        "visual_search": bool(settings.vision_model),
        "vision_model_configured": bool(settings.vision_model),
        "vector_database": available,
        "embedding_model": settings.embedding_model,
        "embedding_dimensions": settings.embedding_dimensions,
    }
