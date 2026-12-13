import re
from typing import Any

from app.catalog import get_products
from app.ollama import generate_reply
from app.vector_store import VectorStoreUnavailable, index_products, search_products


STOP_WORDS = {"a", "an", "the", "for", "with", "and", "or", "of", "to", "in", "on", "me", "show", "find", "search", "recommend", "suggest", "please", "best", "some", "i", "want", "need", "under", "below", "less", "than", "rupees", "rs", "inr"}


def terms(text: str) -> list[str]:
    return [word for word in re.findall(r"[a-z0-9]+", text.lower()) if len(word) > 1 and word not in STOP_WORDS]


def _budget(query: str) -> float | None:
    match = re.search(r"(?:under|below|less than|within|budget of)\s*(?:₹|rs\.?\s*)?(\d{2,8})", query.lower())
    return float(match.group(1)) if match else None


def rank_products(query: str, products: list[dict[str, Any]], limit: int = 8) -> list[dict[str, Any]]:
    query_terms = terms(query)
    budget = _budget(query)
    ranked = []
    for product in products:
        if product["availableStock"] <= 0:
            continue
        if budget is not None and product["price"] > budget:
            continue
        name_terms = set(terms(product["name"]))
        category_terms = set(terms(product["category"]))
        description_terms = set(terms(product["description"]))
        score = 5 * len(set(query_terms) & name_terms)
        score += 4 * len(set(query_terms) & category_terms)
        score += len(set(query_terms) & description_terms)
        if not query_terms or score > 0:
            ranked.append((score, product))
    ranked.sort(key=lambda pair: (pair[0], -pair[1]["price"]), reverse=True)
    return [product for _, product in ranked[:limit]]


def catalogue_context(products: list[dict[str, Any]]) -> str:
    if not products:
        return "No matching in-stock catalogue products were found."
    rows = []
    for product in products[:12]:
        rows.append(
            f"ID: {product['id']} | Name: {product['name']} | Category: {product['category']} | "
            f"Price: ₹{product['price']:.2f} | Available stock: {product['availableStock']} | "
            f"Description: {product['description'][:500]}"
        )
    return "\n".join(rows)


async def retrieve(query: str, limit: int = 8) -> list[dict[str, Any]]:
    products = await get_products()
    return rank_products(query, products, limit)


async def semantic_retrieve(query: str, limit: int = 8) -> list[dict[str, Any]]:
    """Retrieve by dense embeddings, with lexical fallback if vector infrastructure is unavailable."""
    products = await get_products()
    try:
        await index_products(products)
        matches = await search_products(query, limit=max(limit * 3, 12))
        # Apply authoritative stock and budget constraints after vector similarity search.
        budget = _budget(query)
        matches = [
            item for item in matches
            if item.get("availableStock", 0) > 0
            and (budget is None or item.get("price", float("inf")) <= budget)
        ]
        return matches[:limit]
    except VectorStoreUnavailable:
        # Keep search usable during first-time model download or temporary Qdrant outages.
        expansion = await generate_reply(
            "Return only a short comma-separated list of product/category search terms and "
            "synonyms for this shopping intent. Do not answer the user or invent brands. "
            f"Shopping intent: {query}",
            [],
            "This is query understanding for catalogue retrieval.",
        )
        return rank_products(f"{query} {expansion[:500]}", products, limit)
