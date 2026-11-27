-- Compare query plans with and without the composite indexes.
--   docker exec -i onlineorder-v2-db-1 psql -U postgres -d onlineorder < perf/explain.sql
\set rid '(SELECT id FROM restaurants WHERE name = ''Load Test Kitchen 1500'')'
\set cid '(SELECT id FROM customers WHERE email = ''load1500@quickbite.test'')'

\echo '===== WITHOUT indexes'
DROP INDEX IF EXISTS idx_menu_items_restaurant_id_id;
DROP INDEX IF EXISTS idx_orders_customer_id_created_at;
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF) SELECT * FROM menu_items WHERE restaurant_id = :rid ORDER BY id;
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF) SELECT * FROM orders WHERE customer_id = :cid ORDER BY created_at DESC, id DESC LIMIT 20;

\echo '===== WITH indexes'
CREATE INDEX idx_menu_items_restaurant_id_id ON menu_items (restaurant_id, id);
CREATE INDEX idx_orders_customer_id_created_at ON orders (customer_id, created_at DESC);
ANALYZE;
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF) SELECT * FROM menu_items WHERE restaurant_id = :rid ORDER BY id;
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF) SELECT * FROM orders WHERE customer_id = :cid ORDER BY created_at DESC, id DESC LIMIT 20;
