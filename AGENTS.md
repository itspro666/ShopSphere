# Instructions for AI agents working in ShopSphere

## Canonical startup command

The single canonical startup entrypoint for this Windows checkout is the existing PowerShell script:

```powershell
cd D:\ShopSphere
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
& ".\ShopSphere-Public-Startup-Manager(1).ps1"
```

The essential start command is:

```powershell
& ".\ShopSphere-Public-Startup-Manager(1).ps1"
```

Run it from the repository root in PowerShell. If the execution policy already permits the script, the process-scoped policy command may be unnecessary.

## Do not create additional startup scripts

- **Never create another startup script or launcher.** Do not add another `.ps1`, `.bat`, `.cmd`, shell script, startup manager, or duplicate entrypoint.
- Reuse and, only when explicitly needed, carefully modify the existing `ShopSphere-Public-Startup-Manager(1).ps1`.
- Do not tell the user to create or maintain a second startup command.
- Do not replace this workflow with a separate routine `docker compose up` command. The existing manager is the project's normal startup path.

## Startup manager responsibilities

The existing manager is responsible for:
1. Checking Docker Desktop and required project files.
2. Validating the existing Docker Compose configuration.
3. Building the production frontend and starting the existing services.
4. Checking backend and AI services over Docker's internal network.
5. Checking frontend-to-gateway product and AI routes.
6. Preparing a Cloudflare Quick Tunnel.
7. Applying temporary HTTPS OAuth settings, verifying the public storefront, and printing final status and log paths.

It prints the local storefront/API URLs and the temporary public Cloudflare URL. The Cloudflare URL changes between runs. Docker Desktop and the host computer must remain running while visitors use the tunnel.

## Safety and preservation requirements

- Never read, print, commit, or modify `.env` files unless the user explicitly requests a specific safe change. Never expose secrets.
- Never delete Docker volumes, MySQL data, Qdrant data, product media, or other persistent data.
- Do not use `docker compose down`, `docker compose down -v`, or `--remove-orphans` as routine troubleshooting.
- Do not weaken, skip, or fake health checks to make startup report success. Fix the actual service/configuration failure.
- Preserve existing authentication, OTP/MFA, payment, and security behavior unless the user explicitly requests a scoped change.
- Do not run GitHub Actions; the user has asked to preserve their free-run limit. Prefer appropriate local verification.
- Do not merge changes to `main` without the user's explicit approval.

## AI Service readiness reporting

The startup manager checks AI Service reachability and model availability. These are different states:
- A healthy AI Service and reachable gateway prove service/network availability.
- Qdrant availability and a populated collection prove vector storage is present.
- Ollama must also have the configured chat and embedding models available for full local inference.
- If the manager reports a missing model (for example, `MISSING:nomic-embed-text`), report the warning clearly. Do not claim full AI readiness merely because the public startup sequence completed.

## Change discipline

Before changing startup behavior, inspect the existing manager and Compose configuration. Make the smallest targeted fix, preserve the single-entrypoint rule, and explain what changed. Do not add scripts as a workaround for an existing script or service failure.
