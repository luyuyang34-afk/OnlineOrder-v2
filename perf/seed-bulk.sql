-- Load-test data: 2,000 restaurants x 50 dishes = 100,000 menu items, plus 200,000 orders.
-- Run AFTER the app has created the schema:
--   docker exec -i onlineorder-v2-db-1 psql -U postgres -d onlineorder < perf/seed-bulk.sql
INSERT INTO restaurants (name, address)
SELECT 'Load Test Kitchen ' || g, g || ' Test Ave' FROM generate_series(1, 2000) g;

INSERT INTO menu_items (restaurant_id, name, description, price, stock)
SELECT r.id, 'Dish ' || d, 'Load test dish', (random() * 30 + 3)::numeric(10, 2), 1000
FROM restaurants r CROSS JOIN generate_series(1, 50) d
WHERE r.name LIKE 'Load Test Kitchen %';

INSERT INTO customers (email, password, first_name)
SELECT 'load' || g || '@quickbite.test', '{noop}unused', 'Load' FROM generate_series(1, 2000) g;

INSERT INTO orders (customer_id, idempotency_key, total_price, created_at)
SELECT c.id, md5(c.id || '-' || o), 20, now() - (o || ' minutes')::interval
FROM customers c CROSS JOIN generate_series(1, 100) o
WHERE c.email LIKE 'load%@quickbite.test';

ANALYZE;
