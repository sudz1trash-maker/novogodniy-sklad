CREATE TABLE IF NOT EXISTS stock_orders (
  id BIGSERIAL PRIMARY KEY,
  product_id BIGINT NOT NULL,
  quantity INTEGER NOT NULL CHECK (quantity > 0),
  recipient VARCHAR(200) NOT NULL,
  comment TEXT,
  status VARCHAR(20) NOT NULL DEFAULT 'ISSUED',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
