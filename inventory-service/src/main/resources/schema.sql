CREATE TABLE IF NOT EXISTS stock_balances (
  product_id BIGINT PRIMARY KEY,
  quantity INTEGER NOT NULL DEFAULT 0 CHECK (quantity >= 0),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS stock_movements (
  id BIGSERIAL PRIMARY KEY,
  product_id BIGINT NOT NULL,
  movement_type VARCHAR(20) NOT NULL CHECK (movement_type IN ('RECEIPT','ISSUE','ADJUSTMENT')),
  quantity INTEGER NOT NULL CHECK (quantity > 0),
  comment TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_stock_movements_product ON stock_movements(product_id);
