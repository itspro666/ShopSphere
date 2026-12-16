#!/usr/bin/env python3
"""Audit ShopSphere's staged four-category product CSV batches.

Run from the repository root:
    python scripts/validate-product-catalogue.py

This checks staged CSV files only. It does not connect to MySQL or import products.
"""
from __future__ import annotations

import csv
import re
import sys
from collections import Counter
from decimal import Decimal, InvalidOperation
from pathlib import Path
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1]
PRODUCT_SERVICE_CONFIG = ROOT / "product-service/src/main/resources/application.yml"
DOCKER_COMPOSE_CONFIG = ROOT / "docker-compose.yml"
BATCH_FILES = (
    ROOT / "scripts/shopsphere-four-category-products.csv",
    ROOT / "scripts/shopsphere-products-batch-2.csv",
    ROOT / "scripts/shopsphere-products-batch-3.csv",
)
EXPECTED_COLUMNS = {
    "sku", "name", "description", "category", "price",
    "currency", "stock", "imageUrl",
}
EXPECTED_CATEGORIES = {
    "Electronics", "Fashion", "Groceries", "Home & Kitchen",
}


def main() -> int:
    errors: list[str] = []
    seen_skus: dict[str, Path] = {}
    category_counts: Counter[str] = Counter()
    total = 0
    seen_image_hosts: set[str] = set()

    def configured_hosts(path: Path, pattern: str, label: str) -> set[str]:
        if not path.is_file():
            errors.append(f"Missing {label} image-host configuration")
            return set()
        content = path.read_text(encoding="utf-8")
        match = re.search(pattern, content)
        if not match:
            errors.append(f"Could not read the default {label} PRODUCT_IMAGE_ALLOWED_HOSTS setting")
            return set()
        return {
            host.strip().lower().rstrip(".")
            for host in match.group(1).split(",") if host.strip()
        }

    service_hosts = configured_hosts(
        PRODUCT_SERVICE_CONFIG,
        r'allowed-hosts:\\s*"\\$\\{PRODUCT_IMAGE_ALLOWED_HOSTS:([^}]+)\\}"',
        "Product Service",
    )
    compose_hosts = configured_hosts(
        DOCKER_COMPOSE_CONFIG,
        r'PRODUCT_IMAGE_ALLOWED_HOSTS:\\s*\\$\\{PRODUCT_IMAGE_ALLOWED_HOSTS:-([^}]+)\\}',
        "Docker Compose",
    )
    if service_hosts != compose_hosts:
        missing_from_compose = sorted(service_hosts - compose_hosts)
        missing_from_service = sorted(compose_hosts - service_hosts)
        if missing_from_compose:
            errors.append(
                "Docker Compose default image-host allowlist is missing: "
                + ", ".join(missing_from_compose)
            )
        if missing_from_service:
            errors.append(
                "Docker Compose default image-host allowlist has unexpected hosts: "
                + ", ".join(missing_from_service)
            )
    allowed_image_hosts = service_hosts & compose_hosts

    for path in BATCH_FILES:
        if not path.is_file():
            errors.append(f"Missing batch file: {path.relative_to(ROOT)}")
            continue

        with path.open(encoding="utf-8-sig", newline="") as handle:
            reader = csv.DictReader(handle)
            columns = set(reader.fieldnames or ())
            missing = EXPECTED_COLUMNS - columns
            if missing:
                errors.append(
                    f"{path.name}: missing columns: {', '.join(sorted(missing))}"
                )
                continue

            for line, row in enumerate(reader, start=2):
                if None in row:
                    errors.append(f"{path.name}:{line}: extra CSV fields")
                    continue
                blank_columns = [
                    column for column in EXPECTED_COLUMNS
                    if row.get(column) is None
                ]
                if blank_columns:
                    errors.append(
                        f"{path.name}:{line}: missing values for "
                        f"{', '.join(sorted(blank_columns))}"
                    )
                    continue

                total += 1
                sku = (row.get("sku") or "").strip()
                name = (row.get("name") or "").strip()
                category = (row.get("category") or "").strip()
                if not sku:
                    errors.append(f"{path.name}:{line}: blank SKU")
                elif sku in seen_skus:
                    errors.append(
                        f"{path.name}:{line}: duplicate SKU {sku} "
                        f"(also in {seen_skus[sku].name})"
                    )
                else:
                    seen_skus[sku] = path

                if not name:
                    errors.append(f"{path.name}:{line}: blank product name")
                if category not in EXPECTED_CATEGORIES:
                    errors.append(
                        f"{path.name}:{line}: unsupported category {category!r}"
                    )
                else:
                    category_counts[category] += 1

                if (row.get("currency") or "").strip() != "INR":
                    errors.append(f"{path.name}:{line}: currency must be INR")

                try:
                    price = Decimal((row.get("price") or "").strip())
                    if not price.is_finite() or price <= 0:
                        raise InvalidOperation
                except (InvalidOperation, ValueError):
                    errors.append(f"{path.name}:{line}: invalid positive price")

                try:
                    stock = int((row.get("stock") or "").strip())
                    if stock < 0:
                        raise ValueError
                except ValueError:
                    errors.append(f"{path.name}:{line}: invalid non-negative stock")

                image_url = (row.get("imageUrl") or "").strip()
                parsed = urlparse(image_url)
                if parsed.scheme != "https" or not parsed.hostname:
                    errors.append(
                        f"{path.name}:{line}: imageUrl must be an absolute HTTPS URL"
                    )
                else:
                    image_host = parsed.hostname.lower().rstrip(".")
                    seen_image_hosts.add(image_host)
                    if image_host not in allowed_image_hosts:
                        errors.append(
                            f"{path.name}:{line}: image host {image_host!r} "
                            "is not in the Product Service allowlist"
                        )

    print(f"Staged product rows: {total}")
    print(f"Unique SKUs: {len(seen_skus)}")
    print(f"Distinct image hosts: {len(seen_image_hosts)}")
    for category in sorted(EXPECTED_CATEGORIES):
        print(f"{category}: {category_counts[category]}")

    if errors:
        print(f"\nFAILED: {len(errors)} issue(s)")
        for error in errors:
            print(f"- {error}")
        return 1

    print("\nPASSED: CSV structure, SKU uniqueness, category, price, stock, HTTPS image URLs and matching Product Service/Docker Compose image-host allowlists.")
    print("Note: URL reachability, image correctness/rights, price freshness and database import are not checked.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
