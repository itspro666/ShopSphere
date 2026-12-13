# ShopSphere catalogue expansion — batch 2

Prepared: 13 December 2026  
Currency: INR  
Import file: `shopsphere-products-batch-2.csv`  
Batch size: 16 products — 4 per category.

Prices are retailer/listing snapshots checked on 13 December 2026 (or the latest available crawl near that date). They may vary by seller, size, location, offers and checkout. These are reference retail prices, not supplier quotations or recommended ShopSphere selling prices. Stock is set to 10 as placeholder development inventory and must be replaced with verified inventory before real orders.

## Electronics

| Product | Price used | Price reference | Image reference |
|---|---:|---|---|
| boAt Rockerz 110 Wireless Neckband | ₹999 | https://www.boat-lifestyle.com/products/rockerz-110 | https://www.boat-lifestyle.com/products/rockerz-110 |
| boAt Stone 350 Bluetooth Speaker | ₹1,249 | https://www.boat-lifestyle.com/products/stone-350 | https://www.boat-lifestyle.com/products/stone-350 |
| Samsung 25W USB-C Travel Adapter | ₹799 | https://www.reliancedigital.in/product/samsung-original-25-watt-type-c-travel-adapter-without-cable-white-lw0w95-7625923 | https://www.amazon.in/Samsung-Original-Type-C-Adaptor-without/dp/B0D2R2MXXJ |
| boAt Rockerz 255 Pro Plus Neckband | ₹999 | https://www.boat-lifestyle.com/products/boat-rockerz-255-pro-plus?variant=32112597663842 | https://www.boat-lifestyle.com/products/boat-rockerz-255-pro-plus |

## Fashion

| Product | Price used | Price reference | Image reference |
|---|---:|---|---|
| Puma Smashic Unisex White Sneakers | ₹1,575 | https://www.nykaafashion.com/puma-smashic-unisex-white-sneakers/p/9750191?skuId=9748725 | https://www.nykaa.com/puma-smashic-unisex-white-sneakers/p/9750191 |
| H&M Men's Black Loose Fit Hoodie | ₹1,499 | https://www2.hm.com/en_in/productpage.0970819001.html | https://www2.hm.com/en_in/productpage.0970819001.html |
| Puma Storm Black Backpack | ₹1,500 | https://www.nykaaman.com/puma-storm-black-backpack-ind/p/7726167 | https://www.nykaaman.com/puma-storm-black-backpack-ind/p/7726167 |
| Rangita Green Printed A-Line Kurta | ₹599 | https://rangita.com/products/cotton-printed-calf-length-a-line-kurta-we-kur-ss24-sn-120 | https://rangita.com/products/cotton-printed-a-line-calf-length-kurta-we-aw25-smgl-kur-ma-001 |

## Groceries

| Product | Pack | Price used | Price reference | Image reference |
|---|---|---:|---|---|
| Saffola Oats | 460 g | ₹164 | https://www.zepto.com/pip/zepto-grocery-delivered-in-mins/100003274 | https://www.apollopharmacy.in/otc/saffola-oats-1kg |
| Tata Sampann California Almonds | 500 g | ₹517.06 | https://bbnow.bigbasket.com/cl/gourmet-world-food/ | https://www.jiomart.com/p/groceries/tata-sampann-100-pure-california-almonds-500-g-badam-badam-giri-almond-kernel/609545331 |
| Amul Organic Basmati Rice | 1 kg | ₹180 | https://shop.amul.com/en/product/amul-organic-basmati-rice-1-kg | https://shop.amul.com/en/product/amul-organic-basmati-rice-1-kg |
| Nescafe Gold Blend Coffee | 100 g | ₹440 | https://bbnow.bigbasket.com/cl/gourmet-world-food/ | https://www.princeofficesolutions.com/nescafe-gold-blend-instant-coffee-powder-100-g.html |

## Home & Kitchen

| Product | Price used | Price reference | Image reference |
|---|---:|---|---|
| Pacific Blithe Glass Canister 1 L | ₹179 | https://www.homecentre.in/Kitchen/Storage-and-Containers/Containers-and-Jars/HOMECENTRE-Pacific-Blithe-Glass-Canister--1000ml/p/1000012553361 | https://www.homecentre.in/in/en/Kitchen/Storage-and-Containers/Containers-and-Jars/HOMECENTRE-Pacific-Blithe-Glass-Canister--1000ml/p/1000012553361 |
| Marley Glass Water Bottle Set of 4 | ₹599 | https://www.homecentre.in/in/en/Diwali/Kitchen-Essentials/HOMECENTRE-Marley-Set-of-4-Glass-Water-Bottles--1L/p/1000008581862 | https://www.homecentre.in/in/en/Diwali/Kitchen-Essentials/HOMECENTRE-Marley-Set-of-4-Glass-Water-Bottles--1L/p/1000008581862 |
| Chef's Pride Amaze Glass Jar 1 L | ₹799 | https://www.homecentre.in/in/en/Diwali/Kitchen-Essentials/HOMECENTRE-Chefs-Pride-Amaze-Borosilicate-Glass-Jar-with-Acacia-Wood-Lid--1L/p/1000014742387 | https://www.homecentre.in/in/en/Diwali/Kitchen-Essentials/HOMECENTRE-Chefs-Pride-Amaze-Borosilicate-Glass-Jar-with-Acacia-Wood-Lid--1L/p/1000014742387 |
| Spinel Bamboo Chopping Boards Set of 2 | ₹499 | https://www.homecentre.in/in/en/Kitchen/Kitchenware/Chopping-Boards/HOMECENTRE-Spinel-Set-of-2-Bamboo-Chopping-Boards/p/1000012208420 | https://www.homecentre.in/in/en/Kitchen/Kitchenware/Chopping-Boards/HOMECENTRE-Spinel-Set-of-2-Bamboo-Chopping-Boards/p/1000012208420 |

## Import and launch notes

- All SKUs are new and unique to batch 2: SS-ELE-004–007, SS-FAS-004–007, SS-GRC-004–007 and SS-HOM-004–007.
- Category names exactly match the four ShopSphere storefront categories.
- Upload this batch-only CSV in Admin → Products → Bulk Import. Do not upload the previous batch-only file again unless you intend to receive duplicate-SKU row errors for already imported records.
- The product service validates and re-hosts images before saving valid rows. Check the import report for any image-host rejection.
- Verify image-use rights before commercial launch; retailer-hosted image URLs are references and do not grant ShopSphere reuse rights.
- Recheck live price, size/variant, seller and stock before public launch. Some apparel prices are size- and offer-dependent.

## Additional products added to batch 2

| Category | Product | Price used | Price reference | Image reference |
|---|---|---:|---|---|
| Electronics | boAt Rockerz 335 Wireless Neckband | ₹1,399 | https://www.boat-lifestyle.com/products/rockerz-335 | https://www.boat-lifestyle.com/products/rockerz-335 |
| Fashion | Puma Carina Slim Perf Women's Sneakers | ₹1,800 | https://www.nykaa.com/puma-carina-slim-perf-womens-off-white-pink-sneakers/p/12852474 | https://www.nykaa.com/puma-carina-slim-perf-womens-off-white-pink-sneakers/p/12852474 |
| Groceries | Amul Organic Goan Cashews 250 g | ₹500 | https://shop.amul.com/en/product/amul-organic-goan-cashews-250-g | https://shop.amul.com/en/product/amul-organic-goan-cashews-250-g |
| Home & Kitchen | Pacific Favola Glass Water Bottle 600 ml | ₹199 | https://www.homecentre.in/in/en/Kitchen/Storage-and-Containers/Bottles/HOMECENTRE-Pacific-Favola-Glass-Water-Bottle-with-Pouch--600ml/p/1000012541091 | https://www.homecentre.in/in/en/Kitchen/Storage-and-Containers/Bottles/HOMECENTRE-Pacific-Favola-Glass-Water-Bottle-with-Pouch--600ml/p/1000012541091 |
