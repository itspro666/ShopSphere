# ShopSphere Admin Multi-Factor Authentication — Security Design

## Status

**Design approved for implementation planning; not implemented or verified yet.** This document defines the security contract for a mandatory TOTP second factor on every ADMIN identity. Do not mark Admin MFA complete until the backend, all login paths, frontend enrollment/challenge UX, recovery controls, and acceptance checks are implemented.

## Security goals and invariants

1. A user with the ADMIN role must not receive effective ADMIN API authority from password login, Google OIDC, or Facebook OAuth alone.
2. Every successful administrator sign-in must prove a second factor before a normal ADMIN-authorized access token is issued.
3. An administrator who has not enrolled MFA must be restricted to self-service enrollment and session/account endpoints needed to finish setup. They must not call product, payment, order, notification, outbox, or other administrative APIs.
4. MFA enrollment must be confirmed with a valid TOTP before it becomes active. Merely requesting a secret or viewing a QR code must not enable MFA.
5. TOTP secrets must be encrypted at rest with authenticated encryption and a dedicated key. Never store plaintext TOTP secrets or log them.
6. Recovery codes must be high-entropy, one-time, stored only as password hashes, and consumed atomically.
7. TOTP verification must prevent replay of the same time-step and rate-limit failed attempts.
8. A lost authenticator device must not be recoverable through an email-only or phone-only shortcut. Account recovery requires an explicitly controlled administrative recovery procedure.
9. MFA must be enforced at the shared JWT authorization boundary so a missed endpoint annotation cannot accidentally grant ADMIN authority.
10. Customer sign-in behavior must remain unchanged.

## Authentication protocol

### Password login

- Validate email/password using the existing login path.
- If the account is CUSTOMER, issue the existing customer access token.
- If the account is ADMIN and has not enrolled MFA, issue only a short-lived, opaque enrollment-session ticket. Do not issue effective ADMIN authority.
- If the account is ADMIN and MFA is active, issue only a short-lived, opaque MFA-challenge ticket. Do not issue a normal access token yet.
- The ticket must be random, single-use, stored server-side (Redis), bound to the user and login method, and expire quickly (target: five minutes). Store only a hash of the ticket as the Redis key material where practical. Fail closed if the challenge store is unavailable.

### TOTP challenge

- The administrator submits the challenge ticket and a six-digit TOTP.
- Verify RFC 6238 TOTP using HMAC-SHA1, a 30-second time step, and a narrow clock-skew window of at most one step in either direction.
- Atomically persist the accepted time-step so the same TOTP time-step cannot be replayed.
- On success, consume the ticket and issue a normal short-lived access token with an explicit MFA-authenticated claim (for example, amr containing pwd and totp, or equivalent). Only such a token may carry effective ADMIN authority.
- Rate-limit attempts by challenge and account. A missing Redis/database result or storage error must fail closed.

### Recovery-code challenge

- Permit a recovery code as an alternative to TOTP only during the MFA challenge.
- Generate a finite set of cryptographically random, single-use recovery codes during enrollment (target: 10 codes with at least 128 bits of entropy each).
- Display the plaintext codes exactly once after successful enrollment. Never store or log plaintext codes.
- Store a slow password hash for each code (using the existing password encoder or a deliberately selected stronger password-hashing configuration). Consume one code atomically under a database lock. A consumed code can never be reused.
- Successful recovery-code login must be audited and should trigger a user-facing warning after sign-in. It must not silently disable MFA.

## Enrollment and lifecycle

1. A not-yet-enrolled ADMIN authenticates with their existing first factor and receives a restricted enrollment ticket/session.
2. The server creates a random TOTP secret and stores it only in encrypted pending state with a short expiry (target: 10 minutes).
3. The UI presents an otpauth provisioning URI as a QR code and a manual entry key over an authenticated TLS connection. Do not place the secret in URLs, analytics, browser logs, or persistent browser storage.
4. The administrator enters a valid TOTP. The server verifies it, activates the encrypted secret, records the accepted time-step, and creates recovery-code hashes in one transaction.
5. The UI displays recovery codes once and requires explicit acknowledgement that they have been saved. Do not allow the plaintext recovery-code response to be fetched again.
6. Issue a fresh MFA-authenticated access token only after enrollment confirmation.

### Rotation and disablement

- Replacing an authenticator requires a fresh MFA-authenticated session and confirmation with the current TOTP or a remaining recovery code.
- Generate a new pending secret and invalidate the old secret only when the new secret is confirmed.
- Disabling MFA must not be a self-service email-only operation. Prefer a documented, audited, out-of-band operator recovery procedure with identity verification and dual control for production.
- Recovery-code regeneration requires a fresh TOTP-authenticated session; atomically invalidate all prior recovery codes and show the new set once.
- Password reset, password change, and global session revocation must not silently disable or reset MFA.

## JWT and authorization enforcement

- Extend the common JWT principal/claim contract with an explicit MFA-authenticated indicator or authentication-method claim.
- The common JWT authentication filter must not grant ROLE_ADMIN from an ADMIN role claim unless the MFA-authenticated claim is valid. A token missing the claim is not MFA-authenticated.
- Apply the rule centrally in the shared authentication layer used by every service, not only in User Service controllers.
- MFA setup/challenge endpoints must be narrowly scoped to the authenticated user and must not require ADMIN authority while the user is still restricted.
- Existing ADMIN access tokens issued before deployment must not bypass the new rule. The rollout plan must revoke/invalidate existing administrator sessions at activation, and every service must use the updated common JWT verifier.
- Customer tokens and customer permissions must continue to work normally.

## OAuth2/OIDC compatibility

- Google and Facebook sign-in for CUSTOMER accounts continues to issue the existing customer session.
- If the resolved account has role ADMIN, the OAuth success handler must issue only the same short-lived MFA/enrollment ticket used by password login. It must never issue an effective ADMIN access token directly.
- The one-time OAuth exchange code must carry only the restricted challenge result for ADMIN identities, not a full ADMIN JWT.
- First-time Facebook account linking remains blocked until its separate verified-email/account-linking policy is implemented. MFA must not weaken that restriction.

## Data and cryptography requirements

- Add a forward-only User Service Flyway migration after the current V7. Never edit an applied migration.
- Use separate persisted records for MFA state and recovery codes, with foreign keys to the user and uniqueness constraints for code identifiers.
- Store the TOTP secret using AES-256-GCM with a fresh random nonce per encryption and authenticated context (user ID/purpose). The encryption key must come from a dedicated environment/secret-manager value, be validated at startup, and be independent of JWT, OTP-HMAC, OAuth, and database credentials.
- Do not commit the encryption key or sample real secret. Document key rotation and backup requirements before production activation; loss of the key makes encrypted TOTP secrets unrecoverable.
- Store the last accepted TOTP time-step and use a row lock/atomic update to prevent replay under concurrent requests.
- Store recovery codes as slow password hashes, never reversible encryption.
- Use UTC time and deterministic time injection for unit tests.

## Audit and abuse controls

- Record enrollment started/completed, successful TOTP challenge, recovery-code use, recovery-code regeneration, authenticator replacement, and operator-assisted recovery.
- Audit metadata should include user ID, event type, timestamp, and safe request context; never include TOTP values, secrets, recovery codes, QR payloads, or challenge tickets.
- Apply per-account and per-challenge attempt limits and cooldowns. Do not reveal whether an account has MFA enrolled in unauthenticated responses.
- Return generic authentication errors for invalid, expired, replayed, and exhausted challenges.
- Ensure challenge tickets and OAuth exchange codes are single-use and expire automatically.

## Frontend experience

- Password login must handle three server outcomes: normal customer session, ADMIN MFA challenge, or ADMIN MFA enrollment required.
- Google/Facebook callback exchange must handle the same restricted ADMIN outcomes.
- Add dedicated enrollment, TOTP challenge, and recovery-code challenge screens. Do not store TOTP secrets, challenge tickets, or recovery codes in localStorage/sessionStorage.
- Store only the final access token using the application's existing approved session strategy.
- After enrollment, show recovery codes once with a clear save acknowledgement.
- If an ADMIN session lacks MFA authentication, route to enrollment/challenge and do not render or call protected admin features.

## Implementation sequence

1. Add the forward-only MFA schema and encrypted-secret/key configuration contract.
2. Implement RFC 6238 TOTP generation/verification, AES-GCM secret protection, replay prevention, hashed recovery codes, and audit records.
3. Implement restricted login tickets and mandatory second-factor completion for password and OAuth administrator sign-in.
4. Enforce MFA centrally in the common JWT principal/filter so all services reject non-MFA ADMIN authority.
5. Add authenticated enrollment, rotation, recovery-code regeneration, and safe recovery endpoints.
6. Add frontend login outcome handling and dedicated enrollment/challenge/recovery screens.
7. Add unit/integration tests for TOTP vectors, clock skew, replay, concurrency, key/nonce errors, recovery-code one-time use, ticket expiry/replay, password/OAuth bypass attempts, and cross-service ADMIN denial.
8. Update deployment and operator runbooks, configure the encryption key through secret management, revoke existing ADMIN sessions at rollout, and verify on the user's Windows environment.

## Acceptance checklist

- [ ] Admin password login cannot access any ADMIN API without TOTP/recovery completion.
- [ ] Admin Google OIDC and Facebook OAuth cannot bypass the MFA challenge.
- [ ] Unenrolled ADMIN identities can access only the minimal enrollment flow.
- [ ] Customer login and customer authorization remain unchanged.
- [ ] TOTP secret is AES-GCM encrypted at rest; no plaintext secret is persisted or logged.
- [ ] TOTP replay, expired challenges, brute-force attempts, and concurrent recovery-code reuse are rejected.
- [ ] Recovery codes are shown once, hashed at rest, single-use, and audited.
- [ ] MFA reset/disable cannot be performed through email-only account recovery.
- [ ] Existing admin sessions are invalidated during rollout.
- [ ] Cross-service authorization and frontend flows are verified with automated and manual tests.

## Verification status

No MFA source code, migration, secret, provider configuration, or test has been added by this design-only increment. The design is not an implemented or active security control. Phase 1 remains IN PROGRESS.
