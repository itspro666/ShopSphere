import re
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
    if intent == "recommendations" and not matches:
        budget_match = re.search(r"(?:under|below|less than)\\s*(?:₹|rs\\.?\\s*)?(\\d{2,8})", lowered)
        budget = float(budget_match.group(1)) if budget_match else None
        fallback = [
            item for item in products
            if item["availableStock"] > 0 and (budget is None or item["price"] <= budget)
        ]
        matches = sorted(fallback, key=lambda item: item["price"])[:6]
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
