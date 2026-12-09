# ShopSphere Access-Token and Session Lifecycle

## Scope

This document records the access-token session policy implemented by the current Phase 1 branch. It describes source-level behavior and operational requirements; it is not evidence that Redis persistence or the complete multi-service flow has been runtime-verified.

## Token model

- ShopSphere currently issues short-lived JWT access tokens. The configured default lifetime is 15 minutes.
- Tokens are signed with the shared application JWT signing key and carry the user ID, email subject, roles, phone-verification state, administrator-MFA assurance, issue/expiry timestamps, and a per-user `ver` token-version claim.
- There is no refresh-token endpoint or refresh-token persistence/rotation flow in the current implementation. When an access token expires or is revoked, the client must authenticate again. A refresh-token system should not be added without a separately designed rotation, reuse-detection, revocation, and secure-storage lifecycle.
- All services use the shared JWT verifier. A service must not independently accept or reinterpret JWT claims.
- The verifier requires both `iat` and `exp`; `exp` must be later than `iat`. JJWT's parser also rejects an expired token. The verifier requires `ver` to be a non-negative, exact integer representable as a Java `long`; fractional and overflowing values are rejected.
- A missing Redis version key means the current version is 0. This is different from a missing JWT `ver` claim: the claim is mandatory, and pre-version tokens without it are rejected and require a fresh sign-in. The optional `adminMfa` claim may be absent on older pre-MFA tokens and is interpreted as false.

## Session-version revocation

The current token-version key format is:

```text
shopsphere:security:token-version:<userId>
```

The Redis value is a monotonically incremented integer. A missing key represents version 0 for a user who has not had a revocation event. Newly issued JWTs include the current value. Every service validates the token signature, issuer, expiry, required claims, and current Redis version before creating the authenticated principal.

Password reset and authenticated password change increment the user's Redis version. Previously issued tokens then carry a stale version and are rejected by all services sharing this verifier and Redis deployment. Administrator MFA rollout also revokes legacy administrator sessions before issuing the restricted enrollment ticket.

The Redis increment occurs before the surrounding password database transaction commits:

- If Redis is unavailable or the increment cannot be confirmed, the operation fails and the database transaction rolls back.
- If the Redis increment succeeds but the database transaction later rolls back, the user may need to sign in again. This is an intentional safe failure: it invalidates sessions unnecessarily rather than retaining a session after a possibly changed credential.
- Redis read failures or malformed version values fail authentication closed. Do not change this to a permissive fallback.

## Redis durability and eviction policy

Session-version data is security state, not disposable cache data. If an acknowledged version increment is lost, an old token could match the restored version again.

The active `docker-compose.yml` Redis service therefore configures:

- AOF persistence (`appendonly yes`).
- Synchronous AOF fsync (`appendfsync always`) so an acknowledged revocation increment is flushed before Redis acknowledges the write.
- `maxmemory-policy noeviction` so session-version keys are not evicted under memory pressure.

The synchronous fsync setting increases write latency. It is a deliberate local Compose security trade-off, not a universal production Redis tuning recommendation. Production Redis must provide an equivalent durability guarantee for acknowledged session-version writes and must not evict these keys. Configure authenticated/TLS private access, monitored capacity, durable storage, backups, and tested restore procedures in the production environment.

Do not flush Redis, delete the session-version key prefix, or restore an older Redis snapshot while continuing to accept existing JWT signing keys. A stale restore could reintroduce an older version value. If Redis session-version state is lost or its integrity is uncertain, invalidate all outstanding access tokens by rotating the shared JWT signing key across every validating service as a coordinated deployment, then require users to authenticate again. Follow the organization's secret-rotation process; never commit or log key material.

## Operational acceptance checks

Before treating this mechanism as verified:

1. Start the active Compose Redis service with a persistent volume.
2. Issue a user token and confirm its `ver` claim matches the stored Redis version.
3. Increment the user's version through password reset/change and confirm every service rejects the old token while a newly issued token is accepted.
4. Restart Redis and confirm the version increment survives.
5. Confirm Redis write failure causes password reset/change to fail without committing the password update.
6. Confirm Redis read failure causes protected API authentication to fail closed.
7. Exercise the same behavior for an administrator session and verify that ADMIN authority remains gated by completed MFA.

These checks have not been run as part of the current source change. Do not report the session revocation mechanism as runtime-verified until evidence is recorded.

## Interview explanation

“JWTs are stateless in their signature and claims, but immediate revocation needs shared state. ShopSphere adds a per-user token version in Redis. Each token contains the version at issuance, and each service compares it with the current version during authentication. Password changes increment the version, invalidating all older access tokens. Because that Redis value is security-critical, the local Compose profile persists it with synchronous AOF writes and disables eviction. The trade-off is an extra Redis read on authenticated requests and higher write latency for revocation durability.”

## Automated cross-service revocation test evidence (2026-12-09)
GitHub Actions successfully executed the Redis Testcontainers integration suite with Docker available. The integration test uses three independent Redis clients to represent Product, Order, and Payment service instances and verifies that the old JWT is rejected by all three filters after a shared session-version increment, while a newly issued JWT is accepted. The test Redis instance is configured with AOF, `appendfsync always`, and `noeviction` to match the active Compose Redis security policy. This test does not restart the Redis container or prove persistence across a host/container restart or backup restore; those operational checks remain required.
