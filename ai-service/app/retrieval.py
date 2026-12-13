import re
from typing import Any

from app.catalog import get_products
from app.config import settings
from app.ollama import generate_reply
from app.vector_store import VectorStoreUnavailable, index_products, search_products


STOP_WORDS = {"a", "an", "the", "for", "with", "and", "or", "of", "to", "in", "on", "me", "show", "find", "search", "recommend", "suggest", "please", "best", "some", "i", "want", "need", "under", "below", "less", "than", "rupees", "rs", "inr"}


def terms(text: str) -> list[str]:
    return [word for word in re.findall(r"[a-z0-9]+", text.lower()) if len(word) > 1 and word not in STOP_WORDS]


def _budget(query: str) -> float | None:
    match = re.search(r"(?:under|below|less than|within|budget of)\s*(?:₹|rs\.?\s*)?([0-9][0-9,]{1,9})", query.lower())
    return float(match.group(1).replace(",", "")) if match else None


def _requested_categories(query: str, products: list[dict[str, Any]]) -> set[str]:
    """Return catalogue categories explicitly named by the query."""
    query_terms = set(terms(query))
    if not query_terms:
        return set()
    categories = {str(item.get("category", "")).strip() for item in products}
    return {
        category for category in categories
        if category and set(terms(category)).issubset(query_terms)
    }


def _lexical_score(query: str, product: dict[str, Any]) -> float:
    query_terms = set(terms(query))
    if not query_terms:
        return 0.0
    name_terms = set(terms(product["name"]))
    category_terms = set(terms(product["category"]))
    description_terms = set(terms(product["description"]))
    return (
        5 * len(query_terms & name_terms)
        + 4 * len(query_terms & category_terms)
        + len(query_terms & description_terms)
    )


def rank_products(query: str, products: list[dict[str, Any]], limit: int = 8) -> list[dict[str, Any]]:
    budget = _budget(query)
    requested_categories = _requested_categories(query, products)
    ranked = []
    for product in products:
        if requested_categories and product.get("category", "").strip() not in requested_categories:
            continue
        if product["availableStock"] <= 0:
            continue
        if budget is not None and product["price"] > budget:
            continue
        score = _lexical_score(query, product)
        if not terms(query) or score > 0:
            ranked.append((score, product))
    ranked.sort(key=lambda pair: (pair[0], -pair[1]["price"]), reverse=True)
    return [product for _, product in ranked[:limit]]


def rerank_vector_matches(
    query: str,
    products: list[dict[str, Any]],
    limit: int = 8,
    min_similarity: float | None = None,
    strong_match_similarity: float | None = None,
) -> list[dict[str, Any]]:
    """Blend dense similarity with lexical evidence and reject weak unrelated matches."""
    minimum = settings.vector_min_score if min_similarity is None else min_similarity
    strong_match = (
        settings.vector_strong_match_score
        if strong_match_similarity is None else strong_match_similarity
    )
    budget = _budget(query)
    requested_categories = _requested_categories(query, products)
    ranked = []
    query_terms = set(terms(query))
    # If a query contains a distinctive term found in the candidate catalogue
    # (for example, "cricket"), require that term to appear in each result.
    # This prevents broad embedding neighbours such as baseball products from
    # leaking into a cricket-specific search. Pure semantic searches still work
    # when none of the query terms occur in the candidate catalogue.
    catalogue_terms = set()
    for candidate in products:
        catalogue_terms.update(terms(candidate.get("name", "")))
        catalogue_terms.update(terms(candidate.get("category", "")))
        catalogue_terms.update(terms(candidate.get("description", "")))
    anchor_terms = query_terms & catalogue_terms

    for product in products:
        if requested_categories and product.get("category", "").strip() not in requested_categories:
            continue
        if product.get("availableStock", 0) <= 0:
            continue
        if budget is not None and product.get("price", float("inf")) > budget:
            continue

        similarity = max(0.0, min(1.0, float(product.get("_similarity", 0.0))))
        lexical = _lexical_score(query, product)
        product_terms = (
            set(terms(product.get("name", "")))
            | set(terms(product.get("category", "")))
            | set(terms(product.get("description", "")))
        )
        if anchor_terms and not (anchor_terms & product_terms):
            continue
        # Semantic-only matches must be particularly strong when the catalogue
        # has no exact query-term anchor.
        if similarity < minimum:
            continue
        if lexical == 0 and similarity < strong_match:
            continue

        lexical_signal = min(lexical / 10.0, 1.0)
        combined = 0.75 * similarity + 0.25 * lexical_signal
        clean_product = {key: value for key, value in product.items() if key != "_similarity"}
        ranked.append((combined, clean_product))

    ranked.sort(key=lambda item: (item[0], -item[1].get("price", 0)), reverse=True)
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
    """Retrieve dense vector matches, rerank with catalogue signals, and fall back safely."""
    products = await get_products()
    try:
        # Qdrant stores fingerprints, so unchanged catalogue items are not re-embedded.
        await index_products(products)
        vector_matches = await search_products(query, limit=max(limit * 6, 30))
        # Reconcile vector candidates with the current authoritative product response.
        current_by_id = {str(item["id"]): item for item in products}
        authoritative_matches = []
        for match in vector_matches:
            current = current_by_id.get(str(match.get("id")))
            if current is not None:
                authoritative_matches.append({
                    **current,
                    "_similarity": match.get("_similarity", 0.0),
                })
        ranked = rerank_vector_matches(query, authoritative_matches, limit)
        if ranked:
            return ranked

        # Dense retrieval can miss exact catalogue matches when a query includes
        # constraints such as a budget. Fall back to authoritative lexical ranking;
        # it still enforces stock and budget filters and never invents products.
        return rank_products(query, products, limit)
    except VectorStoreUnavailable:
        expansion = await generate_reply(
            "Return only a short comma-separated list of product/category search terms and "
            "synonyms for this shopping intent. Do not answer the user or invent brands. "
            f"Shopping intent: {query}",
            [],
            "This is query understanding for catalogue retrieval.",
        )
        return rank_products(f"{query} {expansion[:500]}", products, limit)
