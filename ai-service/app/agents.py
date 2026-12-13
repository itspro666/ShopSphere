from typing import Any

from app.catalog import get_products
from app.retrieval import rank_products


async def run_shopping_agent(message: str) -> dict[str, Any]:
    """A constrained agent: it can search and recommend, never transact."""
    products = await get_products()
    lowered = message.lower()
    if any(word in lowered for word in ("recommend", "suggest", "similar", "gift", "best")):
        intent = "recommendations"
    else:
        intent = "catalog_search"
    matches = rank_products(message, products, limit=6)
    # Never broaden a failed category/product query into unrelated catalogue items.
    # An empty result is safer than presenting products that do not match the request.
    return {
        "intent": intent,
        "products": matches,
        "tool_calls": [{"tool": "catalog_search", "result_count": len(matches)}],
        "safety": {
            "can_place_orders": False,
            "can_change_account": False,
            "can_process_payments": False,
        },
    }
