# Performance evidence

## Query plans (`EXPLAIN ANALYZE`)

Setup: local PostgreSQL 18 (Docker, Apple Silicon). `perf/seed-bulk.sql` adds 2,000 restaurants × 50 dishes (100,000 menu items) and 200,000 orders. `perf/explain.sql` drops the indexes, runs the plans, recreates the indexes, and runs the plans again. Raw output: [`explain-output.txt`](explain-output.txt).

| Query | Without index | With index |
|---|---|---|
| Menu page: `menu_items WHERE restaurant_id = ? ORDER BY id` | Seq Scan over 100k rows, **2.53 ms** | Bitmap Index Scan on `(restaurant_id, id)`, **0.14 ms** (~18× faster) |
| Order history: `orders WHERE customer_id = ? ORDER BY created_at DESC LIMIT 20` | Index on `(customer_id, idempotency_key)`, reads all 100 rows and then sorts, 0.072 ms | Index on `(customer_id, created_at DESC)`, reads 21 rows, 0.063 ms |

These are single-query times on a warm cache. The menu index matters most because its cost grows with the table size.

## Load tests (k6 v2.4.0)

Setup: everything on one MacBook (Apple Silicon): k6, the Spring Boot app (`./gradlew bootRun`, Hikari pool 10), and PostgreSQL 18 in Docker. Data: 2,003 restaurants, 100,030 dishes. Each request reads the menu of a random restaurant (`GET /restaurant/{id}/menu`, 50 dishes). Constant arrival rate, 60 s per run, after a 20 s warm-up. Raw k6 output is in [`results/`](results/).

### Menu read, p95 latency (ms)

| RPS | No index, no cache | Index, no cache | Index + Caffeine cache | Failed requests |
|---|---|---|---|---|
| 200 | 5.50 | 3.39 | 3.85 | 0% |
| 500 | 3.93 | 2.03 | 2.74 | 0% |
| 2000 | — | 0.92 | 1.09 | 0% |

How to read this:

- **Compare columns only within the same row.** Across rows the numbers are not comparable: at higher RPS the Mac's CPU stays at full clock, so latency goes *down*.
- **The index helps under load**: p95 drops 5.50 → 3.39 ms at 200 RPS and 3.93 → 2.03 ms at 500 RPS (about 1.6–1.9×).
- **The cache shows no gain locally.** With the index, a menu query takes about 0.1 ms on a database on the same machine, so the cache has almost nothing to save. Its value shows up when the database is across a network and shared (RDS). Measure that against the deployed ECS + RDS stack before you put a cache number on a resume.

### Concurrent checkout race (`perf/k6/checkout.js`)

50 virtual users sign up, log in, add the same dish (stock 10), and check out at the same time. Each one then retries the checkout with the same `Idempotency-Key`.

| Result | Value |
|---|---|
| Orders placed (`201`) | **10** |
| Rejected at checkout, sold out (`409`) | 33 |
| Rejected at add-to-cart (already sold out) | 7 |
| Retries with the same key that returned the original order | 10 / 10 |
| Final stock | **0** (never negative) |
| Units sold in `order_lines` | **10** |

The latency in this run (p95 535 ms over all requests) is dominated by bcrypt in sign-up and login, which is slow on purpose. It is not a checkout latency.
