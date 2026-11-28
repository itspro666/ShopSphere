# ShopSphere V3.1 verification notes

## Fixes in this revision

- Added the missing `jakarta.validation.Valid` import in `order-service` `OrderDtos.java`. The previous build log showed this as the first Java compilation error.
- Changed Docker images to package the executable JARs built by `mvn clean verify` on the host. This removes the second, duplicate Maven dependency download from Docker builds and avoids the observed Docker-build Maven Central TLS handshake failure.
- Updated `.dockerignore` so service `target/*.jar` files are included in the Docker build context.
- Updated README setup commands for both PowerShell and Git Bash. `Copy-Item` is a PowerShell command; use `cp` in Git Bash.

## What the user's submitted log demonstrates

- `shopsphere-common`, `user-service`, and `product-service` compiled locally.
- `OtpHasherTest` (2 tests) and `ProductInventoryTest` (3 tests) passed.
- `order-service` compilation stopped because `OrderDtos.java` used `@Valid` without importing `jakarta.validation.Valid`.
- `payment-service` was skipped as a consequence of the reactor stopping at `order-service`; its build result was not established by that run.
- Docker image build failed separately while Maven inside the container was downloading `logback-classic:1.5.34`; the remote Maven Central TLS connection was terminated. This was a dependency-download/network error, not a Java compiler diagnostic.
- The Flyway community metadata HTTP 401 shown in the user's log was a warning and was not the cause of the Maven reactor failure.

## Verification status

The source-level patch and ZIP archive structure have been checked. This environment does not have Maven or Docker available, so this revision has **not** been compiled, tested or started here. Run `mvn clean verify` on the user's machine and proceed only on `BUILD SUCCESS`; then run `docker compose up --build -d`.
