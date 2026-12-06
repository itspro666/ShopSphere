# ShopSphere WhatsApp Phone Verification

## Design

ShopSphere uses a customer-initiated WhatsApp message rather than sending an OTP template.

1. An authenticated customer submits an international-format phone number (E.164, including the leading `+`) to `POST /api/auth/phone/whatsapp/request`.
2. The User Service creates a cryptographically random challenge, stores only its SHA-256 hash in MySQL with a five-minute expiry, and returns a `wa.me` URL. Redis applies a 60-second per-account request cooldown.
3. The customer opens WhatsApp and sends the pre-filled `VERIFY <challenge>` message to the ShopSphere WhatsApp Business number.
4. Meta delivers the incoming message to `POST /api/webhooks/whatsapp`.
5. The webhook validates Meta's `X-Hub-Signature-256` HMAC using the app secret and checks the configured WhatsApp phone-number ID.
6. ShopSphere locks and consumes the challenge row in MySQL, matches the WhatsApp sender to the exact phone number on the authenticated account, and marks that number verified in the same database transaction.

No OTP or confirmation message is sent by ShopSphere. The user initiates the conversation, so this flow avoids an outbound authentication-template charge. Meta/WhatsApp account setup, business eligibility, hosting, and any provider/hosting charges are separate. Do not describe the whole integration as unconditionally free.

## API

- `POST /api/auth/phone/whatsapp/request` — authenticated; JSON body: `{"phone":"+919876543210"}`. Returns `verified`, `phone`, `whatsappUrl`, `expiresInSeconds`, and a user-facing message. The response is marked `Cache-Control: no-store` because the URL contains the short-lived verification challenge.
- `GET /api/auth/phone/whatsapp/status` — authenticated; returns the current phone, verification state, and a refreshed ShopSphere JWT when verification is complete.
- `GET /api/webhooks/whatsapp` — public Meta webhook subscription challenge.
- `POST /api/webhooks/whatsapp` — public endpoint, but accepts events only with a valid Meta HMAC signature and the configured phone-number ID.

The webhook rejects empty bodies and payloads larger than 256 KiB before JSON parsing; the gateway applies the same request-size ceiling. The Meta subscription challenge response is capped at 2,048 characters, and the signature header must contain exactly 64 hexadecimal digest characters after `sha256=`. The webhook does not trust a message's text alone. It requires a high-entropy, short-lived, single-use challenge and exact sender-number match. Challenges are consumed atomically in MySQL under a row lock, in the same transaction as the user update. A per-account cooldown limits challenge creation. A unique database index prevents one phone number from belonging to multiple accounts.

## Required environment variables

- `WHATSAPP_BUSINESS_PHONE` — ShopSphere WhatsApp Business number in international digits, without `+` (example: `919876543210`); used only to create the `wa.me` link.
- `WHATSAPP_PHONE_NUMBER_ID` — Meta Cloud API phone-number ID; webhook events for other numbers are ignored.
- `WHATSAPP_WEBHOOK_VERIFY_TOKEN` — a long random secret entered in Meta's webhook configuration.
- `WHATSAPP_APP_SECRET` — Meta app secret used to validate webhook HMAC signatures. Keep it secret; never put it in frontend code.

Configure the Meta app's WhatsApp webhook callback URL as:

`https://<your-public-api-domain>/api/webhooks/whatsapp`

Subscribe the app to the `messages` webhook field. The public callback must reach the API gateway and be routed to User Service. The Meta app must be connected to the intended WhatsApp Business Account and phone number.

## Deferred setup — do this only after the other ShopSphere checks

**Do not configure or activate the Meta integration yet.** The source code and configuration placeholders are prepared, but WhatsApp setup is intentionally deferred until the rest of ShopSphere has been tested and accepted.

When we are ready to enable WhatsApp, follow this checklist:

1. Create or select the Meta developer app and WhatsApp Business Account that will own the ShopSphere business number.
2. Complete Meta's required business/account setup and add or select the WhatsApp Business phone number.
3. Record the Cloud API `phone_number_id` and the business phone number. Do not put access tokens, app secrets, or verification tokens in source files.
4. Set `WHATSAPP_BUSINESS_PHONE`, `WHATSAPP_PHONE_NUMBER_ID`, `WHATSAPP_WEBHOOK_VERIFY_TOKEN`, and `WHATSAPP_APP_SECRET` in the local untracked `.env` for local verification, or in the deployment platform's secret manager for deployment. Keep real values out of GitHub commits, frontend variables, screenshots, and logs.
5. Make the API callback publicly reachable over HTTPS, then enter `https://<your-public-api-domain>/api/webhooks/whatsapp` and the same webhook verify token in Meta.
6. Subscribe the Meta app to the `messages` webhook field and confirm Meta's webhook subscription handshake.
7. Only then enable the WhatsApp option for users and run the dedicated end-to-end checks: valid sender/challenge, wrong sender, invalid signature, expired challenge, replayed challenge, duplicate phone, cooldown, and status/JWT refresh.

Until this deferred setup and verification are complete, treat WhatsApp phone verification as **not live**. Keep the existing SMS verification fallback available. Do not mark this workstream complete merely because the code is present.

## Operational and security notes

- This proves that the user controls the WhatsApp account receiving messages from the entered number. It is not independent proof of legal SIM ownership or the identity of the SIM subscriber.
- The customer must tap Send in WhatsApp; merely opening the chat does not verify anything.
- The challenge expires after five minutes and cannot be reused. A 60-second per-account cooldown applies when starting a challenge.
- The incoming webhook must be reachable over HTTPS. Configure Cloudflare/Tunnel and the gateway route before registering the callback in Meta.
- A database migration adds a unique constraint on `users.phone`; review any pre-existing duplicate non-null phone values before applying migrations.
- No Meta credentials are committed. Configure secrets through the deployment secret store or local `.env`.
- The Account & Security frontend now calls the request endpoint, opens the returned WhatsApp URL, polls status every 10 seconds, and replaces the browser session JWT when the backend reports verification. UI and real Meta callback behavior remain untested.
