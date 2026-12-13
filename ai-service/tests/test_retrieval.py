import unittest

from app.retrieval import rank_products, terms


PRODUCTS = [
    {"id": "1", "name": "Wireless Bluetooth Headphones", "category": "Electronics", "description": "Noise cancelling audio", "price": 1999.0, "availableStock": 5},
    {"id": "2", "name": "Cotton T Shirt", "category": "Fashion", "description": "Comfortable casual clothing", "price": 499.0, "availableStock": 8},
    {"id": "3", "name": "Wired Earphones", "category": "Electronics", "description": "Audio accessory", "price": 299.0, "availableStock": 0},
]


class RetrievalTests(unittest.TestCase):
    def test_terms_remove_common_words(self):
        self.assertEqual(terms("show me wireless headphones"), ["wireless", "headphones"])

    def test_relevance_prefers_matching_product(self):
        result = rank_products("wireless headphones", PRODUCTS)
        self.assertEqual(result[0]["id"], "1")

    def test_budget_filter_is_respected(self):
        result = rank_products("headphones under 1000", PRODUCTS)
        self.assertEqual(result, [])

    def test_out_of_stock_products_are_excluded(self):
        result = rank_products("earphones", PRODUCTS)
        self.assertEqual(result, [])


if __name__ == "__main__":
    unittest.main()
