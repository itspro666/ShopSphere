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

router = APIRouter(prefix="/api/ai", tags=["ShopSphere AI"])


def _service_error(exc: Exception) -> HTTPException:
    return HTTPException(status_code=503, detail=str(exc))


@router.post("/chat", response_model=ChatResponse)
async def chat(request: ChatRequest) -> ChatResponse:
    message = request.message.strip()
    if len(message) > settings.max_message_chars:
        raise HTTPException(status_code=413, detail="Message is too long.")
    try:
        products = await retrieve(message, limit=8)
        context = catalogue_context(products)
        history = [{"role": item.role, "content": item.content} for item in request.history[-12:]]
        reply = await generate_reply(message, history, context)
    except (CatalogUnavailable, OllamaUnavailable) as exc:
        raise _service_error(exc) from exc
    return ChatResponse(reply=reply, model=settings.ollama_model, products=products)


@router.post("/search")
async def semantic_search(request: SearchRequest) -> dict:
    """Low-memory model-assisted reranking; deliberately no vector/embedding dependency."""
    try:
        matches = await semantic_retrieve(request.query, request.limit)
        if not matches:
            return {"query": request.query, "mode": "catalogue_relevance", "products": []}
        prompt = (
            "Rank these exact ShopSphere catalogue candidates for the customer's intent. "
            "Return the product IDs in relevance order. Never invent IDs.\n"
            f"Query: {request.query}\nCandidates: {catalogue_context(matches)}"
        )
        ranking = await generate_reply(prompt, [], "Only rank the supplied candidate products.")
        ordered = [item for item in matches if item["id"] in ranking]
        ordered.extend(item for item in matches if item not in ordered)
        return {"query": request.query, "mode": "query_expansion_and_local_model_reranking", "products": ordered[:request.limit]}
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
    return {
        "chat": True,
        "rag": True,
        "agents": True,
        "semantic_search": "local_model_reranking",
        "recommendations": True,
        "visual_search": bool(settings.vision_model),
        "vision_model_configured": bool(settings.vision_model),
        "vector_database": False,
        "embedding_model": False,
    }
