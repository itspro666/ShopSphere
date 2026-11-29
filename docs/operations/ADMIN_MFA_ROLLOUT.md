# ShopSphere Administrator MFA — Rollout and Operations

## Current implementation state

The source implementation is present on the Phase 1 branch. It is **not verified or activated**. User Service database migration V8 has not been applied, no encryption key has been configured, and no tests/builds/provider or runtime checks have been run.

Do not deploy or allow administrator logins on a production deployment until the migration, shared key, backup procedure, and local acceptance checks below have been completed.

## Required configuration

User Service requires a dedicated Base64-encoded 32-byte AES key before an administrator can start enrollment.

Generate key material in a trusted environment, for example:

```bash
openssl rand -base64 32
```

Put the output in the deployment secret manager as `ADMIN_MFA_ENCRYPTION_KEY`. The same key must be securely available to every User Service instance that reads/writes administrator MFA credentials. Do not put the generated value in Git, an application file, a ticket, chat, or logs.

The repository's `.env.example` contains only an empty placeholder. Docker Compose passes the environment variable into User Service. In `APP_ENV=production` (or `prod`), User Service validates that the key is present, valid Base64, and decodes to exactly 32 bytes at startup. In development, the service may start without it, but enrollment and secret decryption fail closed when used.

Back up the key in the organization's approved secret manager/secure backup system. Losing it makes stored authenticator secrets undecryptable and requires a controlled operator recovery/re-enrollment procedure. The current schema does not include key-version metadata or dual-key rotation support: do not rotate this key while enrolled administrators exist until a versioned key-rotation procedure and code support have been implemented.

## Database migration

- New forward-only migration: `user-service/src/main/resources/db/migration/V8__admin_mfa_foundation.sql`.
- It creates credential, recovery-code, and audit-event tables. It includes a one-time legacy-session-revocation marker, accepted TOTP time-step, and optimistic row version.
- No migration was executed as part of this source change.
- Apply V8 only during the planned local/deployment migration window after taking and verifying the normal database backup.
- Do not edit V1–V7. Do not manually create or alter the new tables outside Flyway.

## Administrator sign-in behavior

1. Password and OAuth sign-in for CUSTOMER accounts retain the existing customer-token flow.
2. Password and OAuth sign-in for ADMIN accounts return a five-minute restricted ticket, not an access token.
3. On first admin login through the new code, existing admin token versions are revoked once and recorded in the credential row before the enrollment ticket is issued.
4. The admin enters a time-based authenticator secret manually using an authenticator application. The current frontend displays a Base32 setup key and a collapsed `otpauth://` manual URI; it does not render a QR code yet. Setup, challenge, login, OAuth-exchange, completion, and recovery-code responses carry `Cache-Control: no-store`.
5. The admin confirms enrollment with a six-digit code. The active secret is stored as AES-256-GCM ciphertext with a fresh 12-byte nonce and user/purpose-bound associated data.
6. Ten 128-bit recovery codes are displayed after enrollment. The database stores only BCrypt hashes. Each code can be used once.
7. Subsequent admin logins require a current TOTP code or an unused recovery code. TOTP is six digits, 30-second period, HMAC-SHA1, with a ±1 step window and persisted replay prevention.
8. Restricted tickets are random, five-minute Redis entries keyed by SHA-256(ticket), and are consumed after successful enrollment/challenge. Every ticket operation serializes on the account row and rechecks Redis after acquiring that lock, so a request that waited behind a successful operation cannot reuse a stale pre-lock read. Each ticket allows at most five verification submissions; ten failed codes against an account within 15 minutes trigger an account cooldown. Enrollment setup also checks the account cooldown, so a previously issued enrollment ticket cannot retrieve setup material during lockout. Increment and expiry are applied atomically with a Redis script so service interruption cannot leave a permanent counter. Redis failures fail closed.
9. The shared JWT verifier removes ADMIN from effective principal roles when the explicit `adminMfa` claim is absent or false. The shared filter also withholds `ROLE_ADMIN`. All services using this common module must be updated together.

## Operational restrictions and known gaps

- There is no self-service MFA disable/reset endpoint. Do not add an email-only reset shortcut.
- Authenticator replacement and operator-assisted recovery/dual-control workflow are not implemented yet.
- A backend endpoint and protected Admin → MFA & Recovery page support regeneration of recovery codes. The UI confirms that every existing code is invalidated and requires acknowledgement before leaving the new one-time set.
- Initial enrollment uses manual secret entry (Base32 key and otpauth URI). QR rendering remains a frontend improvement. The recovery-code screen now has an explicit acknowledgement gate and does not persist the admin bearer token until acknowledgement.
- Recovery-code sign-in is audited and produces a post-login warning that routes the administrator to recovery-code settings.
- The source has not been compiled or tested. Unit/integration tests must cover RFC 6238 vectors, skew, replay, AES-GCM AAD/nonce/key failures, ticket expiry/consumption/rate limits, concurrent recovery-code use, password/OAuth bypass, and cross-service admin authorization.

## Safe verification sequence (run later, not part of this change)

1. Configure a non-production test key in the local environment and take a database backup.
2. Apply User Service V8 through Flyway using the project's normal startup/migration process.
3. Build the common module and all services so every service uses the new JWT principal/filter.
4. Run TOTP, cryptography, recovery-code, challenge-ticket, and login/OAuth integration tests.
5. Verify a legacy admin JWT receives no ADMIN authority across User, Product, Order, and Payment services.
6. Enroll a test admin, save recovery codes, verify a TOTP sign-in, verify replay rejection, consume one recovery code, and prove it cannot be reused.
7. Verify customer password/OAuth login, registration, phone verification, and customer authorization remain unchanged.
8. Test key outage, Redis outage, ticket expiry, wrong user, disabled account, role downgrade, and concurrent challenge submissions.
9. Only after review and acceptance should production secrets and migration be scheduled.

No tests, builds, migrations, Docker checks, OAuth provider calls, or runtime checks were run while authoring this document. Phase 1 remains IN PROGRESS.
