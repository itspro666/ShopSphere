# ShopSphere Frontend Update Notes

## Implemented in this update

- Reworked the customer homepage into a multi-category marketplace landing page.
- Added category discovery for Electronics, Audio, Accessories, Books, Groceries, Fashion, Home & Kitchen, Personal Care and Sports & Fitness.
- Improved the product catalogue with API-backed search, category filters, in-stock filter and sorting.
- Added product detail pages using the existing product detail API.
- Added a browser-persisted cart, cart badge, quantity changes, remove-item action and live product/stock revalidation in the cart view.
- Added responsive navigation, product artwork fallbacks, loading/error/empty states and focus-visible styling.
- Updated frontend metadata, title and setup documentation.
- Added optional `imageUrl` to the Product API model and the non-destructive Flyway V2 migration `V2__product_image_url.sql`.
- Expanded `scripts/seed-products.sql` to 28 idempotent sample records over nine categories. Existing V1 migration remains unchanged.

## Catalogue data and image policy

The 28 seeded listings are illustrative portfolio/demo catalogue entries. Prices, stock and product copy are not supplier quotes and must be validated before real sales. The seed leaves `image_url` empty on purpose: the storefront displays category-specific artwork until real seller-owned or appropriately licensed product photography is entered. Do not present a generic stock photo as a photo of the exact item customers will receive.

Run the product-service once so Flyway applies V2, then seed the product database from the project root using the command in `README.md`.

## Current integration boundaries

- The cart currently persists in the customer's browser. Server-side cart synchronization to the existing Redis cart API is a remaining integration step.
- The order API currently accepts a payment method and a delivery boolean; it does not accept or persist a delivery address. Checkout is intentionally disabled in the cart UI so the storefront does not collect shipping information that the backend would discard.
- Razorpay Checkout handoff and order-status polling are not yet wired into the React UI. The existing backend/payment harness remains separate.
- Product catalogue filters operate over the product list returned by the API. Backend pagination/faceted filtering should be added as catalogue size grows beyond the current 30-result service limit.

## Validation performed in this environment

- TypeScript project check (`tsc -b`): PASS.
- ESLint: PASS.
- Seed catalogue static checks: 28 rows, 28 unique SKUs.
- Vite production bundle: NOT VERIFIED. The supplied dependencies in this Linux environment did not contain the required Linux Rolldown native binding; an npm reinstall attempt timed out. Run `npm ci` and `npm run build` on the Windows development machine.
- Maven backend compile/tests: NOT RUN. Maven is not installed in this execution environment. Run `mvn clean verify` on the development machine.

## Protected configuration

No `.env`, `.env.*`, `env` or `environment` file was opened, read, edited or included in this update archive.
