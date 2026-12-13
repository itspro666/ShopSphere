import time
from typing import Any

import httpx

from app.config import settings


class CatalogUnavailable(RuntimeError):
    pass


_cache: list[dict[str, Any]] = []
_cache_at = 0.0


def _normalize(item: dict[str, Any]) -> dict[str, Any] | None:
    product_id = item.get("id")
    name = item.get("name")
    if product_id is None or not isinstance(name, str) or not name.strip():
        return None
    try:
        price = float(item.get("price", 0))
        stock = int(item.get("availableStock", item.get("stock", 0)))
    except (TypeError, ValueError):
        return None
    return {
        "id": str(product_id),
        "sku": str(item.get("sku") or ""),
        "name": name.strip(),
        "description": str(item.get("description") or ""),
        "category": str(item.get("category") or "Uncategorized"),
        "price": price,
        "availableStock": max(stock, 0),
        "imageUrl": str(item.get("imageUrl") or ""),
    }


async def get_products(force_refresh: bool = False) -> list[dict[str, Any]]:
    global _cache, _cache_at
    if _cache and not force_refresh and time.monotonic() - _cache_at < settings.catalog_cache_seconds:
        return list(_cache)
    try:
        async with httpx.AsyncClient(timeout=settings.catalog_timeout_seconds) as client:
            response = await client.get(f"{settings.product_service_url.rstrip('/')}/api/products")
            response.raise_for_status()
            payload = response.json()
    except (httpx.HTTPError, ValueError) as exc:
        if _cache:
            return list(_cache)
        raise CatalogUnavailable("ShopSphere catalogue is temporarily unavailable.") from exc
    if not isinstance(payload, list):
        raise CatalogUnavailable("ShopSphere catalogue returned an unexpected response.")
    _cache = [product for raw in payload if isinstance(raw, dict) if (product := _normalize(raw))]
    _cache_at = time.monotonic()
    return list(_cache)
