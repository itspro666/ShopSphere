from typing import Literal

from pydantic import BaseModel, Field


class ChatMessage(BaseModel):
    role: Literal["user", "assistant"]
    content: str = Field(min_length=1, max_length=4000)


class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=4000)
    history: list[ChatMessage] = Field(default_factory=list, max_length=12)


class ChatResponse(BaseModel):
    reply: str
    model: str
    products: list[dict] = Field(default_factory=list)
    mode: str = "catalogue_rag"


class SearchRequest(BaseModel):
    query: str = Field(min_length=2, max_length=300)
    limit: int = Field(default=8, ge=1, le=20)


class RecommendationRequest(BaseModel):
    query: str = Field(default="popular products", max_length=300)
    category: str | None = Field(default=None, max_length=80)
    max_price: float | None = Field(default=None, gt=0)
    limit: int = Field(default=8, ge=1, le=20)


class AgentRequest(BaseModel):
    message: str = Field(min_length=2, max_length=1000)


class VisualSearchRequest(BaseModel):
    image_base64: str = Field(min_length=100, max_length=5_000_000)
    mime_type: Literal["image/jpeg", "image/png", "image/webp"] = "image/jpeg"
    limit: int = Field(default=8, ge=1, le=20)
