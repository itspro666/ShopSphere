# ShopSphere — Cloudflare Quick Tunnel patch

This patch adds a production-built React storefront served by Nginx and exposes
only that storefront through a Cloudflare Quick Tunnel.

## Files in this patch

- `docker-compose.public.yml` — additive Compose overlay; it does not replace
  the existing `docker-compose.yml`.
- `frontend/Dockerfile` — builds the React app and copies the production output
  into Nginx.
- `frontend/nginx.conf` — serves React routes and proxies `/api`, `/media`,
  and OAuth2 paths to the existing API gateway.
- `frontend/.dockerignore` — excludes dependencies, build output, backups,
  logs and environment files from the frontend Docker build context.
- `gateway/nginx.conf` — preserves Cloudflare's HTTPS scheme and visitor IP
  when requests are proxied through the storefront.
- `start-shopsphere.ps1` — upgraded startup manager.

## Apply

Extract the patch ZIP into the existing ShopSphere project root and allow
these files to overwrite the matching files. New files are added. Keep the
existing project files and local environment configuration in place.

The startup script assumes the project root contains the existing
`docker-compose.yml` and the four existing Spring Boot services.

## Start

Open PowerShell and run:

```powershell
cd "C:\ShopSphere-Microservices-V3.1-Fix\ShopSphere"
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
.\start-shopsphere.ps1
```

The first frontend build may take several minutes. The startup manager checks
backend health and the complete frontend-to-API route from inside the Docker
network. It deliberately does not use the Windows-host published backend ports
for readiness checks. Subsequent runs do not rebuild the Java services.
The script starts the existing backend and infrastructure containers without
forcing a rebuild of all Java services, builds only the production frontend,
and then starts the frontend container.

It does not run `down`, `down -v`, volume deletion, database reset, or migration
commands. The frontend is published only on `127.0.0.1:5174`; Cloudflare
Quick Tunnel points to that local port. MySQL, Redis, Kafka and the service
ports remain bound to loopback as in the existing Compose file.

## Important product limitations

- A Quick Tunnel URL is temporary and changes when a new tunnel is created.
  The computer and Docker Desktop must remain running and connected to the
  internet while visitors use the site.
- The repository's frontend README says browser checkout is intentionally
  disabled until the backend persists delivery addresses and the frontend
  implements the payment handoff and order-status flow.
- If the mail adapter is in console mode, public visitors cannot receive
  registration or password-reset OTPs. Real visitor registration requires a
  working email delivery provider configured privately.
- Google/Facebook OAuth callback URLs must be allowlisted in each provider
  console for the current Quick Tunnel URL. Because the URL changes, provider
  settings may need updating after a new tunnel is created.
- A public Quick Tunnel is not a production hosting/SLA solution. Do not use
  live payment credentials or real customer data for an unreviewed demo.

## Secret handling

No `.env` file is included in this patch. The startup script does not open,
read, print or modify `.env` files. Docker Compose will use the existing local
runtime configuration when it starts the application.
