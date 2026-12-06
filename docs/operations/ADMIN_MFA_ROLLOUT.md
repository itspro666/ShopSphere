# ShopSphere Administrator MFA — Rollout and Operations

## Current implementation state

The source implementation is present on the Phase 1 branch. It is **not verified or activated**. User Service database migrations V8 and V9 have not been applied, no encryption key has been configured, and no tests/builds/provider or runtime checks have been run.

Do not deploy or allow administrator logins on a production deployment until the migration, shared key, backup procedure, and local acceptance checks below have been completed.

## Required configuration

User Service requires a dedicated Base64-encoded 32-byte AES key before an administrator can start enrollment.

Generate key material in a trusted environment, for example:

```bash
openssl rand -base64 32
```

For the initial version-1 deployment, put the output in the deployment secret manager as `ADMIN_MFA_ENCRYPTION_KEY`. For a versioned keyring, use `ADMIN_MFA_ENCRYPTION_KEYS` with comma-separated `version:Base64-key` entries and set `ADMIN_MFA_ACTIVE_KEY_VERSION`. Every User Service instance must receive every key version still referenced by persisted credentials. Do not put the generated value in Git, an application file, a ticket, chat, or logs.

The repository's `.env.example` contains placeholders only. Docker Compose passes the keyring settings into User Service. In `APP_ENV=production` (or `prod`), User Service validates that the active key exists and is valid Base64 with exactly 32 bytes at startup. In development, the service may start without a key, but enrollment and secret decryption fail closed when used.

Back up the key in the organization's approved secret manager/secure backup system. Losing it makes stored authenticator secrets undecryptable and requires a controlled operator recovery/re-enrollment procedure. Versioned rotation is implemented in source: V9 adds active/pending key-version columns and assigns existing ciphertext version 1. See `docs/security/ADMIN_MFA_KEY_ROTATION.md`. Keep every historical key until all corresponding active and pending ciphertext has been re-encrypted and backup-retention requirements are satisfied. There is no bulk re-encryption job; dormant accounts can continue to require an old key.

## Database migration

- New forward-only migrations: `V8__admin_mfa_foundation.sql` creates the credential, recovery-code, and audit-event tables; `V9__admin_mfa_encryption_key_versions.sql` adds active/pending key-version metadata and backfills existing ciphertext as version 1.
- It creates credential, recovery-code, and audit-event tables. It includes a one-time legacy-session-revocation marker, accepted TOTP time-step, and optimistic row version.
- No migration was executed as part of this source change.
- Apply V8 and V9 only during the planned local/deployment migration window after taking and verifying the normal database backup.
- Do not edit V1–V8. Do not manually create or alter the new tables outside Flyway.

## Administrator sign-in behavior

1. Password and OAuth sign-in for CUSTOMER accounts retain the existing customer-token flow.
2. Password and OAuth sign-in for ADMIN accounts return a five-minute restricted ticket, not an access token.
3. On first admin login through the new code, existing admin token versions are revoked once and recorded in the credential row before the enrollment ticket is issued.
4. The admin can scan a generated SVG QR code with an authenticator application or enter the Base32 setup key manually; a collapsed `otpauth://` URI remains available for manual setup. The enrollment response is marked `Cache-Control: no-store`. Setup, challenge, login, OAuth-exchange, completion, and recovery-code responses carry `Cache-Control: no-store`.
5. The admin confirms enrollment with a six-digit code. The active secret is stored as AES-256-GCM ciphertext with a fresh 12-byte nonce, user/purpose-bound associated data, and a persisted key version. A successful TOTP challenge re-encrypts it with the configured active key when needed.
6. Ten 128-bit recovery codes are displayed after enrollment. The database stores only BCrypt hashes. Each code can be used once.
7. Subsequent admin logins require a current TOTP code or an unused recovery code. TOTP is six digits, 30-second period, HMAC-SHA1, with a ±1 step window. Replay protection combines the credential's persisted last-accepted step with an atomic Redis `SET NX` claim keyed by administrator and accepted step (three-minute TTL). The Redis claim is written before the database transaction can commit, so a later database rollback cannot make the same code reusable; Redis failure fails closed.
8. Restricted tickets are random, five-minute Redis entries keyed by SHA-256(ticket), and are consumed after successful enrollment/challenge. Every ticket operation serializes on the account row and rechecks Redis after acquiring that lock, so a request that waited behind a successful operation cannot reuse a stale pre-lock read. Each ticket allows at most five verification submissions; ten failed codes against an account within 15 minutes trigger an account cooldown. Enrollment setup also checks the account cooldown, so a previously issued enrollment ticket cannot retrieve setup material during lockout. Increment and expiry are applied atomically with a Redis script so service interruption cannot leave a permanent counter. Redis failures fail closed.
9. The shared JWT verifier removes ADMIN from effective principal roles when the explicit `adminMfa` claim is absent or false. The shared filter also withholds `ROLE_ADMIN`. All services using this common module must be updated together.

## Operational restrictions and known gaps

- There is no self-service MFA disable/reset endpoint. Do not add an email-only reset shortcut.
- Authenticator replacement is implemented as a self-service, current-TOTP-reauthenticated flow. Operator-assisted dual-control recovery is implemented in V10; it requires a separate eligible MFA-authenticated operator and cannot be approved by the requester or target.
- A backend endpoint and protected Admin → MFA & Recovery page support regeneration of recovery codes. The UI confirms that every existing code is invalidated and requires acknowledgement before leaving the new one-time set.
- Initial enrollment supports QR scanning and manual secret entry (Base32 key and otpauth URI). QR generation uses the ZXing core encoder and a numeric-only SVG renderer; no third-party QR service receives the secret. Authenticator replacement is available only from a completed MFA-authenticated admin session and requires a fresh valid code from the currently enrolled authenticator; recovery codes cannot authorize factor replacement. The old factor remains active while a separate REPLACE-purpose ticket and short-lived pending secret are issued. The replacement becomes active only after the new authenticator proves possession with a valid TOTP code. At that point all prior recovery codes are invalidated and a new one-time set is returned. A failed or abandoned replacement leaves the old active factor intact; the pending secret expires after 10 minutes and its ticket after 5 minutes. The recovery-code screen now has an explicit acknowledgement gate and does not persist the admin bearer token until acknowledgement.
- Recovery-code sign-in is audited and produces a post-login warning that routes the administrator to recovery-code settings.
- The source has not been compiled or tested. Unit/integration tests must cover RFC 6238 vectors, skew, replay, AES-GCM AAD/nonce/key failures, ticket expiry/consumption/rate limits, concurrent recovery-code use, password/OAuth bypass, and cross-service admin authorization.

## Safe verification sequence (run later, not part of this change)

1. Configure a non-production test key in the local environment and take a database backup.
2. Apply User Service V8 and V9 through Flyway using the project's normal startup/migration process.
3. Build the common module and all services so every service uses the new JWT principal/filter.
4. Run TOTP, cryptography, recovery-code, challenge-ticket, and login/OAuth integration tests.
5. Verify a legacy admin JWT receives no ADMIN authority across User, Product, Order, and Payment services.
6. Enroll a test admin, save recovery codes, verify a TOTP sign-in, verify replay rejection, consume one recovery code, and prove it cannot be reused.
7. Verify customer password/OAuth login, registration, phone verification, and customer authorization remain unchanged.
8. Test key outage, Redis outage, ticket expiry, wrong user, disabled account, role downgrade, and concurrent challenge submissions.
9. Exercise a staged key rotation with both old and new versions configured, verify active/pending ciphertext re-encryption, and confirm old-key retirement counts before any old key is removed.
10. Only after review and acceptance should production secrets and migration be scheduled.

No tests, builds, migrations, Docker checks, OAuth provider calls, or runtime checks were run while authoring this document. Phase 1 remains IN PROGRESS.


## Operator-assisted dual-control recovery (V10)

Use only when an administrator has lost both their authenticator and every recovery code. Normal authenticator replacement remains preferred when the current factor is available.

1. An eligible ADMIN with a completed MFA session enters the target administrator user ID, an incident/support case reference, a 20–500 character reason, and a fresh current TOTP code.
2. A durable PENDING request is stored for 24 hours. A target cannot have multiple unexpired pending requests. The requester cannot target themselves.
3. A second eligible ADMIN signs in with a completed MFA session, reviews pending requests, and approves using their own fresh TOTP code. The requester and target are both prohibited from approving.
4. Approval locks the approver and target account rows in deterministic ID order, then locks and rechecks the request. It clears active and pending TOTP ciphertext/key metadata, disables MFA, deletes every recovery code, revokes every target session, and marks the request APPROVED. Request creation uses the same deterministic account-lock ordering to avoid reciprocal requester/target lock inversion. The target must enroll a new factor at next sign-in.
5. The requester may cancel a still-pending request. Expired requests cannot be approved. Approval is one-time and terminal.

Both operators' TOTP steps are checked against replay state. Every accepted TOTP step is claimed atomically in Redis before the surrounding database transaction can commit; therefore a later database rollback cannot reopen that time step for replay. Redis replay-guard, throttle, or session-revocation failures fail closed. The database request, MFA reset, recovery-code deletion, and audit records are committed in the approval transaction. A failure after Redis session revocation can only force an extra safe logout.

Request and approval records retain target, requester, approver, case reference, reason, status, and timestamps. Audit events are written for the target and participating operators. Verify the affected administrator's identity using the organization's independent incident process; a case reference alone is not proof of identity.

V10 is forward-only and has not been applied. The implementation is source-authored only; compilation, tests, migration, concurrency, Redis outage, and end-to-end checks remain pending.
