# ShopSphere Frontend

The ShopSphere customer storefront is a React 19 + TypeScript + Vite application. It uses React Router for navigation, TanStack Query for server-state caching, Axios for the API client, Tailwind CSS 4 for styling and Lucide icons.

## Storefront capabilities in this version

- Responsive marketplace homepage with category discovery and featured catalogue items.
- Product catalogue with API-backed search, category filtering, in-stock filter and client-side sorting.
- Product detail pages backed by `GET /api/products/{id}`.
- Browser-persisted guest cart with quantity limits and live product revalidation in the cart view.
- Existing email/password and social-auth screens retained.
- Existing authentication-protected order/account/checkout routes are retained.

## Run locally

From the project root, start the backend stack first so the product API is reachable through the Nginx gateway on port 8080. Then run:

```powershell
cd frontend
npm ci
npm run dev
```

Vite runs at `http://localhost:5173` and proxies `/api` to `http://localhost:8080`.

## Validate

```powershell
npm run lint
npm run build
```

## Product catalogue data

The backend owns authoritative names, descriptions, categories, prices and inventory. Product image URLs are optional and delivered as `imageUrl` in the product API. The product service adds this field through Flyway migration `V2__product_image_url.sql`. The sample catalogue seed script is `../scripts/seed-products.sql`; run it only after product-service migrations have completed. Sample names, descriptions, prices and stock are illustrative and must be replaced with verified supplier data before selling real goods. The seeded demo catalogue deliberately leaves image URLs empty; the UI shows category-specific artwork until actual seller-owned or properly licensed product photos are configured.

## Current checkout boundary

Checkout is available to authenticated users after the account cart synchronizes and the delivery phone is verified. The frontend sends a versioned delivery-address payload to `POST /api/orders/checkout`; the Order Service validates the address and returns the authoritative order total and status. COD orders complete through the existing order lifecycle.

When the payment service reports `RAZORPAY` from `GET /api/payments/mode`, the UI opens Razorpay Checkout using the server-created provider order and submits the provider response to `POST /api/payments/verify`. The payment service remains authoritative: the browser never decides the order total or payment status. In mock or unconfigured environments, the Razorpay option stays disabled and COD remains available.

Before enabling live selling, operators still need to configure production provider credentials, verify the deployed gateway callback route, run the approved database migrations, and complete a real provider acceptance test. Admin inventory and product operations are active; the Admin Orders, Customers, Analytics and Settings navigation entries remain explicitly non-operational placeholders until their backend workflows and access controls are implemented.
