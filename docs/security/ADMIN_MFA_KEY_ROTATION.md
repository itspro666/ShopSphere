# Administrator MFA encryption-key rotation

ShopSphere stores administrator TOTP secrets encrypted with AES-256-GCM. Each active and pending ciphertext records the key version used to encrypt it. The key version is metadata, not a replacement for the GCM authentication tag or the user/purpose AAD.

## Configuration

Configure the keyring as a comma-separated list of unique positive integer versions and Base64-encoded 32-byte keys:

`ADMIN_MFA_ENCRYPTION_KEYS=1:<base64-key-v1>,2:<base64-key-v2>`

Set `ADMIN_MFA_ACTIVE_KEY_VERSION=2` to encrypt newly-created secrets with version 2. Every running user-service instance must receive the complete keyring, including every version still referenced by a database row. Never reuse a version for different key material.

For compatibility with the original deployment, `ADMIN_MFA_ENCRYPTION_KEY` is accepted as version 1 when `ADMIN_MFA_ENCRYPTION_KEYS` is not set. Use a secrets manager; do not commit key material to application YAML, Compose files, CI variables in plaintext, or Git.

## Rotation behavior

1. Back up the user database and the current key material using the organization's protected backup procedure.
2. Add the new key under a new version while retaining all old key versions.
3. Deploy the full keyring to every user-service instance while keeping the old active version.
4. Set the active version to the new version and deploy consistently to all instances.
5. A pending enrollment secret is re-encrypted when its enrollment flow is resumed. An active secret is re-encrypted after a successful TOTP challenge. Both changes are persisted with the new version.
6. Keep old keys available for dormant administrators and any records not yet re-encrypted. A recovery-code login does not decrypt or rotate the TOTP secret.

The V9 migration assigns version 1 to existing active and pending ciphertext. V8 is immutable and must not be edited.

## Retirement gate

Do not remove an old key merely because the rollout is complete. First establish that no database row still references it, including pending enrollments. Example read-only inventory query:

```sql
SELECT
  secret_key_version,
  pending_secret_key_version,
  COUNT(*) AS credential_rows
FROM admin_mfa_credentials
GROUP BY secret_key_version, pending_secret_key_version
ORDER BY secret_key_version, pending_secret_key_version;
```

This grouped query is an inventory aid, not a complete per-version retirement proof because active and pending versions are separate columns. Before retiring a version, run separate counts for each column, confirm both are zero, confirm backups no longer require the key, and follow the organization's key-destruction approval process. No bulk re-encryption job is included in this change; accounts that never complete a TOTP challenge can continue to require an older key.

## Failure behavior and verification

Production startup fails if the configured active key version is missing or malformed. Decryption fails closed if the referenced historical version is unavailable or GCM authentication fails. Do not delete an old key to test this behavior against production data.

Source-level cryptography tests cover versioned encryption, decryption with a retained previous key, and rotation detection. They have not been executed. The V9 migration, mixed-version deployment, backup restoration, and live rotation remain unverified until the project verification phase.
