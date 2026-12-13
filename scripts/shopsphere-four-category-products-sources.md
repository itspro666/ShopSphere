# ShopSphere sample catalogue — price and image references

Prepared: 13 December 2026  
Currency: INR  
Import file: `shopsphere-four-category-products.csv`

This is a development catalogue batch: 12 products (3 per storefront). Prices below were checked against the linked retailer or price listing on the preparation date and can change by seller, size/variant, location, promotion or delivery pin code. These are not supplier quotations or a promise of ShopSphere's resale price. Stock is set to 10 units per row solely as placeholder development inventory; replace it with verified inventory before accepting orders.

## Electronics

| Product | Price used | Price source | Product image source |
|---|---:|---|---|
| OnePlus Nord Buds 3r | ₹1,849 | https://www.oneplus.in/product/product/oneplus-nord-buds-3r?sku=5481161244 | https://www.oneplus.in/product/oneplus-nord-buds-3r |
| Ambrane Capsule 10K Power Bank | ₹899 | https://ambraneindia.com/collections/power-bank-10000mah/products/ambrane-capsule-10k-10-000-mah-powerbank | https://ambraneindia.com/products/capsule-10k-10000-mah-li-polymer-powerbank |
| boAt Airdopes 311 PRO | ₹949 | https://www.boat-lifestyle.com/products/airdopes-311-pro-wireless-earbuds | https://www.boat-lifestyle.com/products/airdopes-311-pro-wireless-earbuds |

## Fashion

| Product | Price used | Price source | Product image source |
|---|---:|---|---|
| The Souled Store Joker Forever Evil Oversized T-Shirt | ₹949 | https://www.nykaaman.com/the-souled-store-official-joker-forever-evil-oversized-t-shirts-for-men/p/11742757 | https://www.nykaaman.com/the-souled-store-official-joker-forever-evil-oversized-t-shirts-for-men/p/11742757 |
| Jaipur Kurti Floral Print Straight Kurta | ₹1,699 | https://www.ajio.com/jaipur-kurti-floral-print-straight-kurta/p/465010114004 | https://www.ajio.com/jaipur-kurti-floral-print-straight-kurta/p/466516992_yellow |
| ANNI Women's Viscose Kurta Set | ₹499 | https://www.amazon.in/s?k=ANNI+Designer+Women%27s+Viscose+Straight+Printed+Kurta+with+Pant | https://wardrobecrush.com/products/anni-designer-women-s-viscose-rayon-kurta-with-trousers-and-dupatta-white-40 |

## Groceries

| Product | Price used | Price source | Product image source |
|---|---:|---|---|
| India Gate Classic Basmati Rice 1 kg | ₹199 | https://www.starquik.com/products/india-gate-classic-basmati-rice-1-kg | https://www.starquik.com/products/india-gate-classic-basmati-rice-1-kg |
| Aashirvaad Shudh Chakki Atta 5 kg | ₹244 | https://www.zepto.com/pn/aashirvaad-atta-shudh-chakki-atta-no-maida-pouch/pvid/e885d51e-6d37-47dd-9b02-42812c8f755e | https://sarvammart.company.site/Aashirvaad-Shudh-Chakki-Atta-5-kg-p265788281 |
| Tata Sampann Unpolished Toor Dal 1 kg | ₹180 | https://bbnow.bigbasket.com/pd/40000291/tata-sampann-unpolished-toor-dalarhar-dal-1-kg-pouch/ | https://www.starquik.com/products/tata-sampann-arhar-tur-dal-split-1-kg-sc-sm78 |

## Home & Kitchen

| Product | Price used | Price source | Product image source |
|---|---:|---|---|
| Orient Electric Cosmo LED Desk Lamp 7W | ₹859 | https://orientelectric.com/collections/desk-lamps | https://www.flipkart.com/orient-electric-cosmo-desk-lamp-table/p/itm0f240391627f2 |
| Bombay Dyeing Cotton Double Bedsheet | ₹1,280 | https://www.amazon.in/Bombay-Dyeing-Heritage-Essential-Bedsheet/dp/B0HKW4G2S5 | https://www.fnp.com/gift/bombay-dyeing-purple-cotton-double-bed-sheet |
| Zunvolt Stainless Steel Electric Kettle 1.5 L | ₹480 | https://blinkit.com/prn/zunvolt-electric-kettle-1500w-zv065-black/prid/615644 | https://blinkit.com/prn/zunvolt-electric-kettle-1500w-zv065-black/prid/615644 |

## Import notes

- The CSV uses the exact category names expected by the four ShopSphere storefronts: `Electronics`, `Fashion`, `Groceries`, and `Home & Kitchen`.
- Import through the ShopSphere Admin Products bulk CSV import. The product service validates and re-hosts image files before saving the valid rows.
- The import endpoint rejects duplicate SKUs and duplicate image files within a batch.
- The image links are retailer/manufacturer-hosted references; verify the right to use each image for a public commercial catalogue before production launch.
- Recheck prices and actual inventory immediately before making the catalogue public.
