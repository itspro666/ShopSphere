# ShopSphere Development Workflow

This document records the agreed local development workflow and project-specific guardrails. Check it before suggesting startup, rebuild, or verification commands.

## Local development ports

| Component | URL / port | Purpose |
|---|---|---|
| React + Vite development frontend | http://localhost:5173 | Primary frontend development and UI verification |
| Docker frontend (Nginx) | http://localhost:5174 | Separate containerized/production-style frontend |
| API Gateway | http://localhost:8080 | Backend API entry point |
| User Service | http://localhost:8081 | User and authentication service |
| Product Service | http://localhost:8082 | Product API |
| Order Service | http://localhost:8083 | Order API |
| Payment Service | http://localhost:8084 | Payment API |

**Important:** Ports 5173 and 5174 serve different frontend processes. Use port **5173** as the default while actively developing and checking UI changes. Port **5174** is the Docker/Nginx frontend. Do not silently switch the user between them or imply that one replaced the other.

## Usual frontend development sequence

Run from the Windows PowerShell terminal:

```powershell
cd D:\ShopSphere
git pull --ff-only origin codex/sprint-verification
cd frontend
npm run lint
npm run build
npm run dev
```

Open http://localhost:5173/ for the Vite development session. Keep the terminal running while using the dev server.

The lint and build commands should complete successfully before treating the frontend update as verified. A Vite bundle-size warning may be non-fatal; report it separately rather than calling the build failed.

## Docker environment

Docker Compose services may already be running independently of the Vite development server. Check before starting or rebuilding anything:

```powershell
cd D:\ShopSphere
docker compose ps
```

Do not restart containers, rebuild the Docker frontend, or run `start-shopsphere.ps1` unless the user asks for the Docker/public startup workflow or the task requires it. The startup script targets the Docker frontend on port 5174; it is not the normal Vite development-server command.

## Project guardrails

- Do **not** edit, overwrite, or regenerate any `.env` files.
- Do **not** change, bypass, or remove login OTP, MFA, or authentication flows when making unrelated changes.
- Preserve existing database data and Docker volumes. Do not run destructive cleanup commands or remove volumes.
- Prefer local verification (lint, build, tests, and focused runtime checks). Do not trigger GitHub Actions unless the user explicitly requests it; the user wants to conserve the available Actions runs.
- Before changing files, inspect the current branch/status and relevant implementation. Avoid overwriting unrelated local work.
- Keep the user informed about which frontend/port a command affects. Ask before changing the established workflow.

## Current working convention

For routine ShopSphere frontend development, assume:
- Repository: `itspro666/ShopSphere`
- Branch: `codex/sprint-verification`
- Local project path: `D:\ShopSphere`
- Primary frontend: Vite on `http://localhost:5173/`
- Backend gateway: `http://localhost:8080`

Re-check the actual running processes with `docker compose ps` and the Vite terminal output instead of assuming a port is active.


## Category storefront implementation

- The homepage reads the live category list from `GET /api/products/categories` and links each category to `/category/<slug>`.
- Category landing pages are generated from the live backend category list, with dedicated editorial copy, palette, hero treatment and discovery links for configured categories; unknown future categories receive a safe fallback theme.
- The original `/electronics`, `/fashion`, `/groceries`, and `/home-kitchen` routes remain available for backward compatibility.
- Product lists are loaded from the existing product API using the exact backend category name. Do not hardcode product prices, invent catalogue records, or alter cart/authentication behavior while styling these pages.
- After pulling storefront changes, verify with `npm run lint` and `npm run build` in `frontend`, then visually inspect the Vite app at `http://localhost:5173`.
