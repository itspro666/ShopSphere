#!/usr/bin/env python3
"""Validate ShopSphere's local/public Compose topology and Nginx syntax."""
import json
import os
from pathlib import Path
import subprocess
import sys


def run(command, env=None):
    result = subprocess.run(command, text=True, capture_output=True, env=env)
    if result.returncode:
        sys.stderr.write(result.stdout)
        sys.stderr.write(result.stderr)
        raise SystemExit(result.returncode)
    return result.stdout


config = json.loads(run([
    "docker", "compose", "--env-file", ".env.example",
    "-f", "docker-compose.yml", "-f", "docker-compose.public.yml",
    "config", "--format", "json",
], env={
    **os.environ,
    "APP_ENV": os.environ.get("APP_ENV", "development"),
    # Synthetic credentials used only to render Compose for static validation.
    "USER_DB_MIGRATION_PASSWORD": "ci-user-migrator-only",
    "PRODUCT_DB_MIGRATION_PASSWORD": "ci-product-migrator-only",
    "ORDER_DB_MIGRATION_PASSWORD": "ci-order-migrator-only",
    "PAYMENT_DB_MIGRATION_PASSWORD": "ci-payment-migrator-only",
}))
services = config["services"]
networks = config["networks"]


def require(condition, message):
    if not condition:
        raise SystemExit(f"deployment topology check failed: {message}")


require(networks["backend_data"].get("internal") is True,
        "backend_data must remain an internal network")
require(networks["order_product"].get("internal") is True,
        "order_product must remain an internal network")
require("backend_data" not in services["gateway"].get("networks", {}),
        "gateway must not join backend_data")
require("backend_data" not in services["frontend"].get("networks", {}),
        "frontend must not join backend_data")
require(set(services["frontend"].get("networks", {})) == {"frontend_gateway"},
        "public frontend must connect only to frontend_gateway")

expected_networks = {
    "mysql": {"backend_data"},
    "redis": {"backend_data"},
    "kafka": {"backend_data"},
    "user-service": {"backend_data", "gateway_user", "observability"},
    "product-service": {"backend_data", "gateway_product", "order_product", "observability"},
    "order-service": {"backend_data", "gateway_order", "order_product", "observability"},
    "payment-service": {"backend_data", "gateway_payment", "observability"},
    "gateway": {"frontend_gateway", "gateway_user", "gateway_product",
                "gateway_order", "gateway_payment"},
}
for name, expected in expected_networks.items():
    actual = set(services[name].get("networks", {}))
    require(actual == expected, f"{name} network membership is {actual}, expected {expected}")

# This repository's Compose profile is deliberately localhost-bound. The only
# public ingress is the separately operated Cloudflare Tunnel to frontend:5174.
for name, service in services.items():
    for port in service.get("ports", []):
        host_ip = port.get("host_ip")
        require(host_ip in ("127.0.0.1", "::1"),
                f"{name} publishes {port}; host_ip must be loopback, got {host_ip!r}")

print("Compose topology and loopback-only port bindings: PASS")

# Nginx validates its upstream hostnames at configuration load. Add deterministic
# temporary host entries; no service containers or application credentials needed.
run([
    "docker", "run", "--rm",
    "--add-host", "user-service:127.0.0.1",
    "--add-host", "product-service:127.0.0.1",
    "--add-host", "order-service:127.0.0.1",
    "--add-host", "payment-service:127.0.0.1",
    "-v", f"{os.getcwd()}/gateway/nginx.conf:/etc/nginx/conf.d/default.conf:ro",
    "nginx:1.27-alpine", "nginx", "-t",
])
run([
    "docker", "run", "--rm",
    "--add-host", "gateway:127.0.0.1",
    "-v", f"{os.getcwd()}/frontend/nginx.conf:/etc/nginx/conf.d/default.conf:ro",
    "nginx:1.27-alpine", "nginx", "-t",
])
print("Gateway and frontend Nginx configuration syntax: PASS")


# Payment API discovery surfaces are opt-in. Both OpenAPI JSON and Swagger UI
# must remain disabled unless an operator explicitly opts in for a trusted environment.
payment_config = Path("payment-service/src/main/resources/application.yml").read_text(encoding="utf-8")
for setting in ("api-docs", "swagger-ui"):
    expected = f'  {setting}:' + chr(10) + '    enabled: "${API_DOCS_ENABLED:false}"'
    require(expected in payment_config,
            f"payment-service springdoc.{setting} must default to disabled via API_DOCS_ENABLED=false")
print("Payment OpenAPI and Swagger UI opt-in defaults: PASS")


# Flyway versioned migrations must be uniquely ordered within each service.
# Duplicate versions make startup validation fail and can strand deployments;
# this source-only check is safe and does not connect to or mutate any database.
import re

migration_pattern = re.compile(r"^V([1-9][0-9]*)__([A-Za-z0-9][A-Za-z0-9_-]*)\.sql$")
# Guard the filename contract itself so escaping regressions are caught in CI.
for valid_name in ("V1__initial_schema.sql", "V12__add_order_status.sql"):
    require(migration_pattern.fullmatch(valid_name) is not None,
            f"valid Flyway migration filename was rejected: {valid_name}")
for invalid_name in ("V0__zero.sql", "V01__leading_zero.sql",
                     "V1_initial_schema.sql", "V1__bad name.sql",
                     "V1__initial_schema.SQL", "R__repeatable.sql"):
    require(migration_pattern.fullmatch(invalid_name) is None,
            f"invalid Flyway migration filename was accepted: {invalid_name}")
migration_roots = sorted(Path(".").glob("*-service/src/main/resources/db/migration"))
require(bool(migration_roots), "no service Flyway migration directories were found")
for migration_root in migration_roots:
    versions = {}
    for migration in sorted(migration_root.iterdir()):
        if not migration.is_file():
            continue
        match = migration_pattern.fullmatch(migration.name)
        require(match is not None,
                f"unsupported migration filename in {migration_root}: {migration.name}")
        version = int(match.group(1))
        require(version not in versions,
                f"duplicate Flyway version V{version} in {migration_root}: "
                f"{versions.get(version)} and {migration.name}")
        versions[version] = migration.name
    require(bool(versions), f"no versioned migrations found in {migration_root}")
    print(f"{migration_root}: {len(versions)} unique versioned migrations "
          f"(highest V{max(versions)})")
print("Flyway migration filename/version uniqueness: PASS")
