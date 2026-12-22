-- LEAGUENEX V40: Add product_id and quantity to shop_orders for atomic stock restoration on cancellation

ALTER TABLE shop_orders
    ADD COLUMN IF NOT EXISTS product_id UUID REFERENCES shop_products(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS quantity   INTEGER NOT NULL DEFAULT 1;
