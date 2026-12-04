-- Deterministic seed catalog data for CommerceAdda local development & browsing

INSERT INTO categories (id, name, slug, description, parent_id, active, created_at, updated_at)
VALUES
    ('22222222-2222-2222-2222-222222222001', 'Electronics', 'electronics', 'Consumer electronics, gadgets, and accessories', NULL, TRUE, NOW(), NOW()),
    ('22222222-2222-2222-2222-222222222002', 'Audio & Headphones', 'audio-headphones', 'Wireless headphones, earbuds, and speakers', '22222222-2222-2222-2222-222222222001', TRUE, NOW(), NOW()),
    ('22222222-2222-2222-2222-222222222003', 'Home & Kitchen', 'home-kitchen', 'Everyday kitchen appliances and home essentials', NULL, TRUE, NOW(), NOW()),
    ('22222222-2222-2222-2222-222222222004', 'Apparel & Accessories', 'apparel-accessories', 'Modern apparel, footwear, and bags', NULL, TRUE, NOW(), NOW())
ON CONFLICT (id) DO NOTHING;

INSERT INTO products (id, seller_id, sku, title, slug, description, price, currency, brand, active, created_at, updated_at)
VALUES
    ('33333333-3333-3333-3333-333333333001', '11111111-1111-1111-1111-111111111001', 'CA-AUDIO-001', 'CommerceAdda Pro ANC Wireless Headphones', 'commerceadda-pro-anc-headphones', 'Over-ear hybrid active noise-cancelling headphones with 40-hour battery life and USB-C fast charging.', 7499.00, 'INR', 'SoundCraft', TRUE, NOW(), NOW()),
    ('33333333-3333-3333-3333-333333333002', '11111111-1111-1111-1111-111111111001', 'CA-ELEC-002', 'Mechanical 75% Tactile Keyboard', 'mechanical-75-tactile-keyboard', 'Compact hot-swappable aluminum mechanical keyboard with PBT keycaps and tri-mode wireless connectivity.', 5299.00, 'INR', 'KeyForge', TRUE, NOW(), NOW()),
    ('33333333-3333-3333-3333-333333333003', '11111111-1111-1111-1111-111111111002', 'CA-HOME-003', 'Stainless Steel Pour-Over Electric Kettle', 'stainless-steel-electric-kettle', '1.0L precision temperature-control gooseneck electric kettle for pour-over coffee and tea.', 3499.00, 'INR', 'BrewHaus', TRUE, NOW(), NOW()),
    ('33333333-3333-3333-3333-333333333004', '11111111-1111-1111-1111-111111111002', 'CA-APPR-004', 'Weatherproof Commuter Laptop Backpack', 'weatherproof-commuter-backpack', '22L water-resistant everyday backpack with padded 16-inch laptop sleeve and luggage pass-through.', 2799.00, 'INR', 'TrailPack', TRUE, NOW(), NOW())
ON CONFLICT (id) DO NOTHING;

INSERT INTO product_categories (product_id, category_id)
VALUES
    ('33333333-3333-3333-3333-333333333001', '22222222-2222-2222-2222-222222222001'),
    ('33333333-3333-3333-3333-333333333001', '22222222-2222-2222-2222-222222222002'),
    ('33333333-3333-3333-3333-333333333002', '22222222-2222-2222-2222-222222222001'),
    ('33333333-3333-3333-3333-333333333003', '22222222-2222-2222-2222-222222222003'),
    ('33333333-3333-3333-3333-333333333004', '22222222-2222-2222-2222-222222222004')
ON CONFLICT DO NOTHING;

INSERT INTO product_images (id, product_id, url, alt_text, display_order, is_primary, created_at)
VALUES
    ('44444444-4444-4444-4444-444444444001', '33333333-3333-3333-3333-333333333001', 'https://cdn.commerceadda.dev/products/anc-headphones-front.jpg', 'Pro ANC Headphones front view', 0, TRUE, NOW()),
    ('44444444-4444-4444-4444-444444444002', '33333333-3333-3333-3333-333333333002', 'https://cdn.commerceadda.dev/products/mech-keyboard-top.jpg', 'Mechanical 75% Keyboard top view', 0, TRUE, NOW()),
    ('44444444-4444-4444-4444-444444444003', '33333333-3333-3333-3333-333333333003', 'https://cdn.commerceadda.dev/products/electric-kettle.jpg', 'Pour-over electric kettle', 0, TRUE, NOW()),
    ('44444444-4444-4444-4444-444444444004', '33333333-3333-3333-3333-333333333004', 'https://cdn.commerceadda.dev/products/commuter-backpack.jpg', 'Commuter laptop backpack', 0, TRUE, NOW())
ON CONFLICT (id) DO NOTHING;

INSERT INTO product_attributes (id, product_id, attr_key, attr_value)
VALUES
    ('55555555-5555-5555-5555-555555555001', '33333333-3333-3333-3333-333333333001', 'Battery Life', '40 hours'),
    ('55555555-5555-5555-5555-555555555002', '33333333-3333-3333-3333-333333333001', 'Connectivity', 'Bluetooth 5.3 / USB-C'),
    ('55555555-5555-5555-5555-555555555003', '33333333-3333-3333-3333-333333333002', 'Switch Type', 'Tactile Brown Hot-Swap'),
    ('55555555-5555-5555-5555-555555555004', '33333333-3333-3333-3333-333333333003', 'Capacity', '1.0 Litre'),
    ('55555555-5555-5555-5555-555555555005', '33333333-3333-3333-3333-333333333004', 'Laptop Fit', 'Up to 16 inch')
ON CONFLICT (id) DO NOTHING;
