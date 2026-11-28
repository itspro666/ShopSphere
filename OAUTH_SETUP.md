# ShopSphere Google and Facebook Sign-In Setup

ShopSphere uses Spring Security OAuth2 authorization-code login. Provider secrets remain in the user-service environment; the browser never receives provider client secrets or provider access tokens.

## 1. Local callback URLs

Register these exact callback URLs with each provider:

- Google: `http://localhost:8080/login/oauth2/code/google`
- Facebook: `http://localhost:8080/login/oauth2/code/facebook`

The frontend callback is `http://localhost:5173/oauth/callback`. It receives a short-lived, single-use exchange code, not a JWT.

## 2. Runtime environment variables

Add the following variables to the environment used by Docker Compose. Do not commit real values.

```text
GOOGLE_CLIENT_ID=
GOOGLE_CLIENT_SECRET=
FACEBOOK_CLIENT_ID=
FACEBOOK_CLIENT_SECRET=
OAUTH2_REDIRECT_BASE_URL=http://localhost:8080
OAUTH2_FRONTEND_SUCCESS_URL=http://localhost:5173/oauth/callback
OAUTH2_FRONTEND_FAILURE_URL=http://localhost:5173/login
SESSION_COOKIE_SECURE=false
```

A provider is considered enabled only when both its client ID and client secret are present. If credentials are absent, the service still starts and the corresponding UI button remains disabled.

## 3. Google Cloud configuration

Create an OAuth 2.0 Web application client in Google Cloud Console. Add the Google callback URL above as an authorized redirect URI. Configure the OAuth consent screen and request only `openid`, `profile`, and `email`.

Google sign-in is accepted only when Google returns `email_verified=true`.

## 4. Meta / Facebook configuration

Create a Meta app, add the Facebook Login product, and configure the Facebook callback URL above as a valid OAuth redirect URI. Enable the `email` and `public_profile` permissions required by the integration. The app may need to be in development mode with test users until Meta review and production approval are complete.

Facebook must return an email address for ShopSphere account creation/linking. If the app does not receive the email permission or the user has no email available to the app, sign-in is rejected rather than creating an account with an unusable identity.

## 5. Production deployment

For production, set `SESSION_COOKIE_SECURE=true`. Set `OAUTH2_REDIRECT_BASE_URL` to the public HTTPS origin of the gateway, for example `https://shop.example.com`, and register the matching HTTPS callback URLs with both providers. Set the frontend success/failure URLs to the production frontend origin. Do not use localhost callback URLs in production.

Use a managed secret store in production. Never commit client secrets, JWT secrets, database passwords, or OTP HMAC secrets. Restrict provider redirect URIs to the exact production domains.

## 6. Database migration

The integration adds Flyway migration `V3__social_account_identities.sql`. It does not modify V1 or V2. Apply migrations through the normal user-service startup process after taking a database backup.

## 7. Mock payment safety

Mock payment completion is disabled by default in Docker Compose. For local-only development, explicitly set `MOCK_PAYMENT_ENABLED=true`. Keep it `false` in every shared, staging, and production environment, and configure `PAYMENT_PROVIDER=razorpay` with real provider secrets for real payment processing.
