from fastapi import APIRouter, HTTPException, status

from app.config import settings
from app.ollama import OllamaUnavailable, generate_reply
from app.schemas import ChatRequest, ChatResponse

router = APIRouter(prefix="/api/ai", tags=["AI assistant"])


@router.post("/chat", response_model=ChatResponse)
async def chat(request: ChatRequest) -> ChatResponse:
    if len(request.message) > settings.max_message_chars:
        raise HTTPException(
            status_code=status.HTTP_413_REQUEST_ENTITY_TOO_LARGE,
            detail="Message is too long.",
        )

    history = [
        {"role": item.role, "content": item.content}
        for item in request.history[-12:]
    ]

    try:
        reply = await generate_reply(request.message.strip(), history)
    except OllamaUnavailable as exc:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail=str(exc),
        ) from exc

    return ChatResponse(reply=reply, model=settings.ollama_model)
