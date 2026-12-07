#!/usr/bin/env python3
"""Validate ShopSphere's local/public Compose topology and Nginx syntax."""
import json
import subprocess
import sys


def run(command):
    result = subprocess.run(command, text=True, capture_output=True)
    if result.returncode:
        sys.stderr.write(result.stdout)
        sys.stderr.write(result.stderr)
        raise SystemExit(result.returncode)
    return result.stdout


config = json.loads(run([
    "docker", "compose", "--env-file", ".env.example",
    "-f", "docker-compose.yml", "-f", "docker-compose.public.yml",
    "config", "--format", "json",
]))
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
    "user-service": {"backend_data", "gateway_user"},
    "product-service": {"backend_data", "gateway_product", "order_product"},
    "order-service": {"backend_data", "gateway_order", "order_product"},
    "payment-service": {"backend_data", "gateway_payment"},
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
    "-v", f"{__import__('os').getcwd()}/gateway/nginx.conf:/etc/nginx/conf.d/default.conf:ro",
    "nginx:1.27-alpine", "nginx", "-t",
])
run([
    "docker", "run", "--rm",
    "--add-host", "gateway:127.0.0.1",
    "-v", f"{__import__('os').getcwd()}/frontend/nginx.conf:/etc/nginx/conf.d/default.conf:ro",
    "nginx:1.27-alpine", "nginx", "-t",
])
print("Gateway and frontend Nginx configuration syntax: PASS")
