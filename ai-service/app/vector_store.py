import hashlib
import logging
from typing import Any

import httpx

from app.config import settings

logger = logging.getLogger(__name__)


class VectorStoreUnavailable(RuntimeError):
    pass


def _document(product: dict[str, Any]) -> str:
    return (
        f"Product: {product['name']}. Category: {product['category']}. "
        f"Description: {product['description']}. SKU: {product['sku']}. "
        f"Price: {product['price']}. Available stock: {product['availableStock']}."
    )


def _point_id(product_id: str) -> str:
    # Product IDs are UUIDs in ShopSphere; preserve them as stable Qdrant point IDs.
    return product_id


async def _embed(client: httpx.AsyncClient, texts: list[str]) -> list[list[float]]:
    response = await client.post(
        f"{settings.ollama_base_url.rstrip('/')}/api/embed",
        json={"model": settings.embedding_model, "input": texts},
    )
    response.raise_for_status()
    vectors = response.json().get("embeddings")
    if not isinstance(vectors, list) or len(vectors) != len(texts):
        raise VectorStoreUnavailable("Embedding service returned an invalid response.")
    if any(not isinstance(vector, list) or len(vector) != settings.embedding_dimensions for vector in vectors):
        raise VectorStoreUnavailable("Embedding dimensions do not match the configured Qdrant collection.")
    return vectors


async def _ensure_collection(client: httpx.AsyncClient) -> None:
    base = settings.qdrant_url.rstrip("/")
    response = await client.get(f"{base}/collections/{settings.qdrant_collection}")
    if response.status_code == 200:
        info = response.json().get("result", {})
        configured = info.get("config", {}).get("params", {}).get("vectors", {}).get("size")
        if configured != settings.embedding_dimensions:
            raise VectorStoreUnavailable(
                f"Qdrant collection dimension mismatch: expected {settings.embedding_dimensions}, got {configured}."
            )
        return
    if response.status_code != 404:
        response.raise_for_status()
    created = await client.put(
        f"{base}/collections/{settings.qdrant_collection}",
        json={"vectors": {"size": settings.embedding_dimensions, "distance": "Cosine"}},
    )
    created.raise_for_status()


async def index_products(products: list[dict[str, Any]]) -> int:
    if not products:
        return 0
    base = settings.qdrant_url.rstrip("/")
    try:
        async with httpx.AsyncClient(timeout=settings.vector_timeout_seconds) as client:
            await _ensure_collection(client)
            documents = [_document(product) for product in products]
            vectors = await _embed(client, documents)
            points = [
                {
                    "id": _point_id(product["id"]),
                    "vector": vector,
                    "payload": {**product, "document": documents[index]},
                }
                for index, (product, vector) in enumerate(zip(products, vectors))
            ]
            response = await client.put(
                f"{base}/collections/{settings.qdrant_collection}/points",
                params={"wait": "true"},
                json={"points": points},
            )
            response.raise_for_status()
            return len(points)
    except (httpx.HTTPError, ValueError, KeyError) as exc:
        logger.warning("Vector indexing unavailable: %s", exc)
        raise VectorStoreUnavailable("Product vector indexing is temporarily unavailable.") from exc


async def search_products(query: str, limit: int = 8) -> list[dict[str, Any]]:
    base = settings.qdrant_url.rstrip("/")
    try:
        async with httpx.AsyncClient(timeout=settings.vector_timeout_seconds) as client:
            await _ensure_collection(client)
            [vector] = await _embed(client, [query])
            response = await client.post(
                f"{base}/collections/{settings.qdrant_collection}/points/query",
                json={"query": vector, "limit": limit, "with_payload": True},
            )
            response.raise_for_status()
            points = response.json().get("result", {}).get("points", [])
            products = []
            for point in points:
                payload = point.get("payload") or {}
                if payload.get("availableStock", 0) > 0:
                    products.append({key: payload[key] for key in (
                        "id", "sku", "name", "description", "category",
                        "price", "availableStock", "imageUrl"
                    ) if key in payload})
            return products
    except (httpx.HTTPError, ValueError, KeyError, TypeError) as exc:
        logger.warning("Vector search unavailable: %s", exc)
        raise VectorStoreUnavailable("Vector search is temporarily unavailable.") from exc


async def vector_status() -> bool:
    try:
        async with httpx.AsyncClient(timeout=3.0) as client:
            response = await client.get(
                f"{settings.qdrant_url.rstrip('/')}/collections/{settings.qdrant_collection}"
            )
            return response.status_code == 200
    except httpx.HTTPError:
        return False
