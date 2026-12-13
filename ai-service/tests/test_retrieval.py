import unittest

from app.retrieval import _budget, rank_products, rerank_vector_matches, terms
from app.vector_store import _content_hash, _document, _payload_needs_refresh


PRODUCTS = [
    {"id": "1", "sku": "AUD-1", "name": "Wireless Bluetooth Headphones", "category": "Electronics", "description": "Noise cancelling audio", "price": 1999.0, "availableStock": 5, "imageUrl": ""},
    {"id": "2", "sku": "FAS-1", "name": "Cotton T Shirt", "category": "Fashion", "description": "Comfortable casual clothing", "price": 499.0, "availableStock": 8, "imageUrl": ""},
    {"id": "3", "sku": "AUD-2", "name": "Wired Earphones", "category": "Electronics", "description": "Audio accessory", "price": 299.0, "availableStock": 0, "imageUrl": ""},
    {"id": "4", "sku": "SPT-1", "name": "Baseball Glove", "category": "Sports & Fitness", "description": "Durable leather baseball glove", "price": 29.99, "availableStock": 50, "imageUrl": ""},
]


class RetrievalTests(unittest.TestCase):
    def test_terms_remove_common_words(self):
        self.assertEqual(terms("show me wireless headphones"), ["wireless", "headphones"])

    def test_budget_parser_handles_common_shopping_phrases(self):
        self.assertEqual(_budget("headphones under 1500"), 1500.0)
        self.assertEqual(_budget("gift below ₹2,000"), 2000.0)
        self.assertEqual(_budget("within rs. 750"), 750.0)
        self.assertEqual(_budget("show headphones"), None)

    def test_relevance_prefers_matching_product(self):
        result = rank_products("wireless headphones", PRODUCTS)
        self.assertEqual(result[0]["id"], "1")

    def test_budget_filter_is_respected(self):
        result = rank_products("headphones under 1000", PRODUCTS)
        self.assertEqual(result, [])

    def test_category_query_excludes_unrelated_catalogue_items(self):
        result = rank_products("electronics", PRODUCTS)
        self.assertEqual([item["id"] for item in result], ["1"])

    def test_category_and_budget_constraints_are_both_respected(self):
        result = rank_products("electronics under 1000", PRODUCTS)
        self.assertEqual(result, [])

    def test_out_of_stock_products_are_excluded(self):
        result = rank_products("earphones", PRODUCTS)
        self.assertEqual(result, [])

    def test_vector_reranking_rejects_unrelated_weak_matches(self):
        candidates = [
            {**PRODUCTS[0], "_similarity": 0.72},
            {**PRODUCTS[3], "_similarity": 0.39},
        ]
        result = rerank_vector_matches("music wirelessly headphones", candidates)
        self.assertEqual([item["id"] for item in result], ["1"])
        self.assertNotIn("_similarity", result[0])

    def test_vector_reranking_keeps_strong_semantic_match_without_keyword_overlap(self):
        candidate = {**PRODUCTS[0], "_similarity": 0.81}
        result = rerank_vector_matches("something for private listening", [candidate])
        self.assertEqual([item["id"] for item in result], ["1"])

    def test_vector_reranking_respects_explicit_category(self):
        candidates = [
            {**PRODUCTS[0], "_similarity": 0.90},
            {**PRODUCTS[3], "_similarity": 0.95},
        ]
        result = rerank_vector_matches("electronics", candidates)
        self.assertEqual([item["id"] for item in result], ["1"])

    def test_vector_reranking_respects_budget_and_stock(self):
        candidates = [
            {**PRODUCTS[0], "_similarity": 0.91},
            {**PRODUCTS[2], "_similarity": 0.95},
        ]
        result = rerank_vector_matches("headphones under 1000", candidates)
        self.assertEqual(result, [])

    def test_vector_reranking_rejects_other_sports_for_cricket_query(self):
        cricket = {
            "id": "5", "sku": "CRK-1", "name": "Cricket Bat",
            "category": "Sports & Fitness", "description": "English willow cricket bat",
            "price": 49.99, "availableStock": 40, "imageUrl": "",
            "_similarity": 0.74,
        }
        baseball = {**PRODUCTS[3], "_similarity": 0.82}
        result = rerank_vector_matches("cricket equipment", [cricket, baseball])
        self.assertEqual([item["id"] for item in result], ["5"])

    def test_payload_sync_skips_unchanged_catalogue_metadata(self):
        product = dict(PRODUCTS[0])
        document = _document(product)
        fingerprint = _content_hash(document)
        payload = {**product, "document": document, "content_hash": fingerprint}
        self.assertFalse(_payload_needs_refresh(payload, product, document, fingerprint))

    def test_payload_sync_detects_price_stock_and_image_changes(self):
        product = dict(PRODUCTS[0])
        document = _document(product)
        fingerprint = _content_hash(document)
        payload = {**product, "document": document, "content_hash": fingerprint}
        for field, value in (
            ("price", 2499.0),
            ("availableStock", 3),
            ("imageUrl", "/media/new-image.jpg"),
        ):
            changed = {**product, field: value}
            self.assertTrue(
                _payload_needs_refresh(payload, changed, document, fingerprint),
                msg=f"Expected {field} changes to refresh the Qdrant payload",
            )

    def test_product_document_hash_is_stable_and_semantic(self):
        original = dict(PRODUCTS[0])
        changed_price = {**original, "price": 2499.0, "availableStock": 2}
        changed_description = {**original, "description": "Studio noise cancelling headphones"}
        original_document = _document(original)
        self.assertEqual(_content_hash(original_document), _content_hash(_document(changed_price)))
        self.assertNotEqual(_content_hash(original_document), _content_hash(_document(changed_description)))


if __name__ == "__main__":
    unittest.main()
