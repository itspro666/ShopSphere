-- ShopSphere catalogue seed data.
-- Run against shopsphere_productdb only after the product-service Flyway migrations have completed.
-- Values are illustrative demo catalogue entries; validate supplier, SKU, stock and pricing before any real sales.
-- Product photographs are hotlinked from Unsplash. Replace these URLs with owned/CDN-managed product assets before production launch.

INSERT INTO products
    (id, sku, name, description, category, price, available_stock, active, version, image_url)
VALUES
    (UUID(), 'SS-PHN-001', 'Everyday Smartphone', '6.5-inch display, 128 GB storage and all-day battery for everyday tasks.', 'Electronics', 14999.00, 25, TRUE, 0, NULL),
    (UUID(), 'SS-AUD-001', 'Wireless Headphones', 'Over-ear wireless headphones with cushioned ear cups and an integrated microphone.', 'Audio', 1999.00, 40, TRUE, 0, NULL),
    (UUID(), 'SS-ACC-001', 'USB-C Multiport Hub', 'Compact USB-C hub for connecting essential laptop peripherals.', 'Accessories', 1299.00, 60, TRUE, 0, NULL),
    (UUID(), 'SS-BOOK-001', 'Java Backend Development', 'A practical beginner-friendly reference for Java and Spring backend development.', 'Books', 599.00, 30, TRUE, 0, NULL),
    (UUID(), 'SS-TEC-002', 'Aluminium Laptop Stand', 'Adjustable aluminium stand designed to raise a laptop to a more comfortable viewing height.', 'Accessories', 999.00, 32, TRUE, 0, NULL),
    (UUID(), 'SS-TEC-003', 'Precision Wireless Mouse', 'Ergonomic wireless mouse with a compact receiver and responsive tracking.', 'Accessories', 699.00, 55, TRUE, 0, NULL),
    (UUID(), 'SS-TEC-004', 'Mechanical Keyboard', 'Compact mechanical-style keyboard for focused work and everyday typing.', 'Accessories', 2499.00, 18, TRUE, 0, NULL),
    (UUID(), 'SS-TEC-005', 'Portable Power Bank', 'Portable backup battery for charging compatible devices while travelling.', 'Electronics', 1499.00, 27, TRUE, 0, NULL),
    (UUID(), 'SS-TEC-006', 'Everyday Smart Watch', 'Smart watch with activity tracking and notifications for compatible smartphones.', 'Electronics', 1999.00, 21, TRUE, 0, NULL),
    (UUID(), 'SS-GRC-001', 'Premium Basmati Rice', 'Long-grain basmati rice for everyday meals. Pack size: 5 kg.', 'Groceries', 699.00, 80, TRUE, 0, NULL),
    (UUID(), 'SS-GRC-002', 'Cold-Pressed Groundnut Oil', 'Groundnut cooking oil for everyday kitchen use. Pack size: 1 litre.', 'Groceries', 349.00, 45, TRUE, 0, NULL),
    (UUID(), 'SS-GRC-003', 'Whole Wheat Atta', 'Whole wheat flour for chapati and everyday home cooking. Pack size: 5 kg.', 'Groceries', 299.00, 70, TRUE, 0, NULL),
    (UUID(), 'SS-GRC-004', 'Split Moong Dal', 'Split yellow moong dal, suitable for daily meals. Pack size: 1 kg.', 'Groceries', 159.00, 64, TRUE, 0, NULL),
    (UUID(), 'SS-GRC-005', 'Arabica Ground Coffee', 'Medium-roast ground coffee for filter and drip brewing. Pack size: 250 g.', 'Groceries', 449.00, 38, TRUE, 0, NULL),
    (UUID(), 'SS-GRC-006', 'Rolled Breakfast Oats', 'Plain rolled oats for breakfast, baking and smoothies. Pack size: 1 kg.', 'Groceries', 199.00, 58, TRUE, 0, NULL),
    (UUID(), 'SS-GRC-007', 'Whole Almonds', 'Whole almonds for snacking and cooking. Pack size: 500 g.', 'Groceries', 399.00, 42, TRUE, 0, NULL),
    (UUID(), 'SS-FAS-001', 'Classic Cotton T-Shirt', 'Everyday cotton-blend crew-neck T-shirt with a regular fit.', 'Fashion', 499.00, 50, TRUE, 0, NULL),
    (UUID(), 'SS-FAS-002', 'Everyday Running Shoes', 'Lightweight casual trainers with a cushioned sole for daily use.', 'Fashion', 1999.00, 24, TRUE, 0, NULL),
    (UUID(), 'SS-FAS-003', 'Urban Day Backpack', 'A practical day backpack with multiple compartments for work and travel.', 'Fashion', 1299.00, 29, TRUE, 0, NULL),
    (UUID(), 'SS-HOM-001', 'Minimal Desk Lamp', 'Compact desk lamp for reading, study and home-office spaces.', 'Home & Kitchen', 899.00, 25, TRUE, 0, NULL),
    (UUID(), 'SS-HOM-002', 'Ceramic Dinner Set', 'Simple ceramic tableware set for everyday dining.', 'Home & Kitchen', 1499.00, 15, TRUE, 0, NULL),
    (UUID(), 'SS-HOM-003', 'Soft Cotton Bedsheet', 'Comfortable cotton-blend bedsheet set for everyday bedroom use.', 'Home & Kitchen', 1199.00, 20, TRUE, 0, NULL),
    (UUID(), 'SS-HOM-004', 'Reusable Steel Water Bottle', 'Reusable insulated-style bottle for carrying water throughout the day.', 'Home & Kitchen', 499.00, 44, TRUE, 0, NULL),
    (UUID(), 'SS-PER-001', 'Daily Hydrating Moisturizer', 'Lightweight daily moisturizer for a simple skincare routine. Net quantity: 100 ml.', 'Personal Care', 349.00, 36, TRUE, 0, NULL),
    (UUID(), 'SS-PER-002', 'Gentle Daily Shampoo', 'Everyday shampoo for regular hair cleansing. Net quantity: 200 ml.', 'Personal Care', 299.00, 31, TRUE, 0, NULL),
    (UUID(), 'SS-PER-003', 'Daily Sunscreen Lotion', 'Broad-spectrum daily sunscreen lotion. Check the product packaging for usage directions.', 'Personal Care', 449.00, 28, TRUE, 0, NULL),
    (UUID(), 'SS-FIT-001', 'Everyday Yoga Mat', 'Textured exercise mat for yoga, stretching and home workouts.', 'Sports & Fitness', 799.00, 23, TRUE, 0, NULL),
    (UUID(), 'SS-FIT-002', 'Resistance Band Set', 'Multi-resistance exercise bands for mobility and strength routines.', 'Sports & Fitness', 499.00, 33, TRUE, 0, NULL)
AS incoming
ON DUPLICATE KEY UPDATE
    name = incoming.name,
    description = incoming.description,
    category = incoming.category,
    price = incoming.price,
    available_stock = incoming.available_stock,
    active = incoming.active,
    image_url = incoming.image_url;
