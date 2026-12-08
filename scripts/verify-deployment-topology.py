#!/usr/bin/env python3
"""Validate ShopSphere's local/public Compose topology and Nginx syntax."""
import json
import os
import re
import subprocess
import sys
from pathlib import Path

def run(command):
    result = subprocess.run(command, text=True, capture_output=True)
    if result.returncode:
        sys.stderr.write(result.stdout)
        sys.stderr.write(result.stderr)
        raise SystemExit(result.returncode)
    return result.stdout

def require(condition, message):
    if not condition:
        raise SystemExit(f"deployment topology check failed: {message}")

config = json.loads(run([
    "docker", "compose", "--env-file", ".env.example",
    "-f", "docker-compose.yml", "-f", "docker-compose.public.yml",
    "config", "--format", "json",
]))
services = config["services"]
networks = config["networks"]
require(networks["backend_data"].get("internal") is True, "backend_data must remain internal")
require(networks["order_product"].get("internal") is True, "order_product must remain internal")
require("backend_data" not in services["gateway"].get("networks", {}), "gateway must not join backend_data")
require("backend_data" not in services["frontend"].get("networks", {}), "frontend must not join backend_data")
require(set(services["frontend"].get("networks", {})) == {"frontend_gateway"}, "public frontend must connect only to frontend_gateway")

expected = {
    "mysql": {"backend_data"}, "redis": {"backend_data"}, "kafka": {"backend_data"},
    "user-service": {"backend_data", "gateway_user"},
    "product-service": {"backend_data", "gateway_product", "order_product"},
    "order-service": {"backend_data", "gateway_order", "order_product"},
    "payment-service": {"backend_data", "gateway_payment"},
    "gateway": {"frontend_gateway", "gateway_user", "gateway_product", "gateway_order", "gateway_payment"},
}
for name, wanted in expected.items():
    actual = set(services[name].get("networks", {}))
    require(actual == wanted, f"{name} network membership is {actual}, expected {wanted}")
for name, service in services.items():
    for port in service.get("ports", []):
        require(port.get("host_ip") in ("127.0.0.1", "::1"),
                f"{name} publishes {port}; host_ip must be loopback")
print("Compose topology and loopback-only port bindings: PASS")

run(["docker", "run", "--rm", "--add-host", "user-service:127.0.0.1",
     "--add-host", "product-service:127.0.0.1", "--add-host", "order-service:127.0.0.1",
     "--add-host", "payment-service:127.0.0.1", "-v",
     f"{os.getcwd()}/gateway/nginx.conf:/etc/nginx/conf.d/default.conf:ro",
     "nginx:1.27-alpine", "nginx", "-t"])
run(["docker", "run", "--rm", "--add-host", "gateway:127.0.0.1", "-v",
     f"{os.getcwd()}/frontend/nginx.conf:/etc/nginx/conf.d/default.conf:ro",
     "nginx:1.27-alpine", "nginx", "-t"])
print("Gateway and frontend Nginx configuration syntax: PASS")

pattern = re.compile(r"^V([1-9][0-9]*)__([A-Za-z0-9][A-Za-z0-9_-]*)\.sql$")
migration_roots = sorted(Path(".").glob("*-service/src/main/resources/db/migration"))
require(bool(migration_roots), "no service Flyway migration directories were found")
for root in migration_roots:
    versions = {}
    for migration in sorted(root.iterdir()):
        if not migration.is_file():
            continue
        match = pattern.fullmatch(migration.name)
        require(match is not None, f"unsupported migration filename in {root}: {migration.name}")
        version = int(match.group(1))
        require(version not in versions, f"duplicate Flyway version V{version} in {root}")
        versions[version] = migration.name
    require(bool(versions), f"no versioned migrations found in {root}")
    print(f"{root}: {len(versions)} unique versioned migrations (highest V{max(versions)})")
print("Flyway migration filename/version uniqueness: PASS")
