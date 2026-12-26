ALTER TABLE storefront_orders ADD COLUMN delivery_method VARCHAR(16) NOT NULL DEFAULT 'SHIPPING';
ALTER TABLE storefront_orders ADD COLUMN inventory_consumed BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE storefront_orders ADD COLUMN picked_up_by VARCHAR(160);
ALTER TABLE sale_items ADD COLUMN bulk_stock_consumed BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE storefront_orders ADD COLUMN checkout_key UUID;
CREATE UNIQUE INDEX uk_storefront_orders_checkout_key ON storefront_orders (email, checkout_key);
ALTER TABLE licenses ADD COLUMN secondary_imei VARCHAR(1024);
ALTER TABLE software ADD COLUMN model VARCHAR(120);
ALTER TABLE software ADD COLUMN variant VARCHAR(120);
