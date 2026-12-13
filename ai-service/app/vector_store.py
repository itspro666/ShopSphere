import hashlib
import logging
from time import perf_counter
from typing import Any

import httpx

from app.config import settings

logger = logging.getLogger(__name__)


class VectorStoreUnavailable(RuntimeError):
    pass


def _document(product: dict[str, Any]) -> str:
    """Fields that affect semantic meaning; price and stock stay in live payloads."""
    return (
        f"Product: {product['name']}. Category: {product['category']}. "
        f"Description: {product['description']}. SKU: {product['sku']}."
    )


def _content_hash(document: str) -> str:
    return hashlib.sha256(document.encode("utf-8")).hexdigest()


def _point_id(product_id: str) -> str:
    # ShopSphere product IDs are UUIDs and are valid stable Qdrant point IDs.
    return product_id


async def _embed(client: httpx.AsyncClient, texts: list[str]) -> list[list[float]]:
    response = await client.post(
        f"{settings.ollama_base_url.rstrip('/')}/api/embed",
        json={
            "model": settings.embedding_model,
            "input": texts,
            "keep_alive": settings.ollama_keep_alive,
        },
    )
    response.raise_for_status()
    vectors = response.json().get("embeddings")
    if not isinstance(vectors, list) or len(vectors) != len(texts):
        raise VectorStoreUnavailable("Embedding service returned an invalid response.")
    if any(
        not isinstance(vector, list) or len(vector) != settings.embedding_dimensions
        for vector in vectors
    ):
        raise VectorStoreUnavailable(
            "Embedding dimensions do not match the configured Qdrant collection."
        )
    return vectors


async def _ensure_collection(client: httpx.AsyncClient) -> None:
    base = settings.qdrant_url.rstrip("/")
    response = await client.get(f"{base}/collections/{settings.qdrant_collection}")
    if response.status_code == 200:
        info = response.json().get("result", {})
        configured = info.get("config", {}).get("params", {}).get("vectors", {}).get("size")
        if configured != settings.embedding_dimensions:
            raise VectorStoreUnavailable(
                f"Qdrant collection dimension mismatch: expected "
                f"{settings.embedding_dimensions}, got {configured}."
            )
        return
    if response.status_code != 404:
        response.raise_for_status()
    created = await client.put(
        f"{base}/collections/{settings.qdrant_collection}",
        json={"vectors": {"size": settings.embedding_dimensions, "distance": "Cosine"}},
    )
    created.raise_for_status()


async def _existing_points(
    client: httpx.AsyncClient, product_ids: list[str]
) -> dict[str, dict[str, Any]]:
    if not product_ids:
        return {}
    response = await client.post(
        f"{settings.qdrant_url.rstrip('/')}/collections/{settings.qdrant_collection}/points",
        json={"ids": product_ids, "with_payload": True, "with_vector": False},
    )
    response.raise_for_status()
    points = response.json().get("result", [])
    return {str(point["id"]): point.get("payload") or {} for point in points}


def _payload_needs_refresh(
    existing_payload: dict[str, Any],
    product: dict[str, Any],
    document: str,
    fingerprint: str,
) -> bool:
    """Return true only when catalogue metadata stored in Qdrant is stale."""
    expected = {
        **product,
        "document": document,
        "content_hash": fingerprint,
    }
    return any(existing_payload.get(key) != value for key, value in expected.items())


async def _refresh_payload(
    client: httpx.AsyncClient, product: dict[str, Any], document: str, fingerprint: str
) -> None:
    payload = {
        **product,
        "document": document,
        "content_hash": fingerprint,
    }
    response = await client.post(
        f"{settings.qdrant_url.rstrip('/')}/collections/{settings.qdrant_collection}/points/payload",
        params={"wait": "true"},
        json={"payload": payload, "points": [_point_id(product["id"])]},
    )
    response.raise_for_status()


async def index_products(products: list[dict[str, Any]]) -> int:
    """Persist product vectors and embed only new or semantically changed products."""
    if not products:
        return 0

    base = settings.qdrant_url.rstrip("/")
    started_at = perf_counter()
    try:
        async with httpx.AsyncClient(timeout=settings.vector_timeout_seconds) as client:
            await _ensure_collection(client)
            documents = [_document(product) for product in products]
            fingerprints = [_content_hash(document) for document in documents]
            existing = await _existing_points(client, [p["id"] for p in products])

            changed_indices = [
                index for index, product in enumerate(products)
                if existing.get(_point_id(product["id"]), {}).get("content_hash")
                != fingerprints[index]
            ]

            # Refresh live catalogue metadata only when it actually changed.
            # This avoids one Qdrant write per product on every search request.
            refreshed_payloads = 0
            changed_index_set = set(changed_indices)
            for index, product in enumerate(products):
                if index in changed_index_set:
                    continue
                point_payload = existing.get(_point_id(product["id"]), {})
                if _payload_needs_refresh(
                    point_payload, product, documents[index], fingerprints[index]
                ):
                    await _refresh_payload(
                        client, product, documents[index], fingerprints[index]
                    )
                    refreshed_payloads += 1

            embeddings_skipped = len(products) - len(changed_indices)
            if not changed_indices:
                logger.info(
                    "Qdrant catalogue sync complete: checked=%d embedded=0 embeddings_skipped=%d payloads_refreshed=%d duration_ms=%.1f",
                    len(products),
                    embeddings_skipped,
                    refreshed_payloads,
                    (perf_counter() - started_at) * 1000,
                )
                return 0

            changed_documents = [documents[index] for index in changed_indices]
            vectors = await _embed(client, changed_documents)
            points = []
            for vector_index, product_index in enumerate(changed_indices):
                product = products[product_index]
                points.append({
                    "id": _point_id(product["id"]),
                    "vector": vectors[vector_index],
                    "payload": {
                        **product,
                        "document": documents[product_index],
                        "content_hash": fingerprints[product_index],
                    },
                })

            response = await client.put(
                f"{base}/collections/{settings.qdrant_collection}/points",
                params={"wait": "true"},
                json={"points": points},
            )
            response.raise_for_status()
            logger.info(
                "Qdrant catalogue sync complete: checked=%d embedded=%d embeddings_skipped=%d payloads_refreshed=%d duration_ms=%.1f",
                len(products),
                len(points),
                embeddings_skipped,
                refreshed_payloads,
                (perf_counter() - started_at) * 1000,
            )
            return len(points)
    except (httpx.HTTPError, ValueError, KeyError, TypeError) as exc:
        logger.warning("Vector indexing unavailable: %s", exc)
        raise VectorStoreUnavailable(
            "Product vector indexing is temporarily unavailable."
        ) from exc


async def search_products(query: str, limit: int = 30) -> list[dict[str, Any]]:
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
                    product = {
                        key: payload[key]
                        for key in (
                            "id", "sku", "name", "description", "category",
                            "price", "availableStock", "imageUrl"
                        )
                        if key in payload
                    }
                    product["_similarity"] = float(point.get("score", 0.0))
                    products.append(product)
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
