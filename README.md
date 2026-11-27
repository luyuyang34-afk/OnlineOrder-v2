# OnlineOrder — QuickBite Backend

Spring Boot REST API for **QuickBite**, a DoorDash-style food ordering web app. Users can browse restaurants and menus, sign up and log in, add dishes to a cart, and check out.

The frontend lives in a separate repo: [quickbite](https://github.com/luyuyang34-afk/quickbite). In production, the built frontend is copied into this project's `src/main/resources/public/`, so a single container serves both the UI and the API.

## Tech Stack

| Area | Technology |
|---|---|
| Language / build | Java 21, Gradle |
| Framework | Spring Boot 4.1, Spring MVC, Jackson (snake_case JSON) |
| Data access | Spring Data JDBC, PostgreSQL (constraints, composite indexes, row locks) |
| Auth | Spring Security form login, session cookie (`JSESSIONID`), bcrypt password hashing, `JdbcUserDetailsManager`, `ROLE_ADMIN` |
| Caching | Spring Cache + Caffeine, TTL per cache, evicted after commit |
| Validation / errors | Jakarta Bean Validation, RFC 9457 problem JSON (`400` / `404` / `409`) |
| Observability | Spring Boot Actuator health probes, JSON (ECS) access logs with request IDs, CloudWatch dashboard |
| Testing | JUnit 5, Mockito, Testcontainers (PostgreSQL), MockMvc, JaCoCo, k6 |
| DevOps | Docker Compose (local DB), Cloud Native Buildpacks (`bootBuildImage`), AWS ECR, ECS Express Mode, RDS for PostgreSQL |

## Architecture

```mermaid
flowchart LR
    B["Browser<br/>(React SPA)"] -->|HTTPS| LB["Load balancer<br/>(managed by ECS Express)"]
    LB --> APP["Spring Boot container<br/>static SPA + REST API"]
    APP --> DB[("Amazon RDS<br/>PostgreSQL")]
```

Inside the application, requests flow through three layers:

| Layer | Classes | Responsibility |
|---|---|---|
| `controller` | `MenuController`, `CartController`, `CustomerController` | Map HTTP requests; get the logged-in user via `@AuthenticationPrincipal` |
| `service` | `RestaurantService`, `MenuItemService`, `CartService`, `CustomerService` | Business logic, `@Transactional`, `@Cacheable` / `@CacheEvict` |
| `repository` | `ListCrudRepository` interfaces | Derived queries (e.g. `getByRestaurantId`) and custom SQL with `@Query` / `@Modifying` |
| `entity` / `model` | Java records | Entities map to tables; DTOs shape the JSON responses |

## API

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/restaurants/menu` | Public | All restaurants, each with its menu |
| GET | `/restaurant/{restaurantId}/menu` | Public | Menu of one restaurant |
| POST | `/signup` | Public | JSON `{email, password, first_name, last_name}`; creates the user and an empty cart; returns `201` |
| POST | `/login` | Public | Form-urlencoded `username` (email) and `password`; sets the `JSESSIONID` cookie |
| POST | `/logout` | Public | Ends the session |
| GET | `/cart` | Logged in | Current user's cart: items and total price |
| POST | `/cart` | Logged in | JSON `{"menu_id": 1}`; adds one of that dish. `404` unknown dish, `409` not enough stock |
| PUT | `/cart/items/{menuItemId}` | Logged in | JSON `{"quantity": 2}`; `0` removes the dish |
| POST | `/cart/checkout` | Logged in | Header `Idempotency-Key: <uuid>`. `201` order placed, `200` same key seen before (original order returned), `409` empty cart / sold out |
| GET | `/orders` | Logged in | 20 most recent orders with their lines |
| PATCH | `/admin/menu-items/{id}` | Admin | JSON `{"price": 9.99, "stock": 20}`; evicts the cached menu |
| GET | `/actuator/health/liveness`, `/actuator/health/readiness` | Public | Health probes (readiness includes the DB) |

Requests to protected endpoints without a valid session get `401 Unauthorized`.

Ready-made Postman requests are in [`postman/`](postman/).

## Data Model

```mermaid
erDiagram
    CUSTOMERS ||--|| CARTS : owns
    CUSTOMERS ||--o{ AUTHORITIES : has
    CARTS ||--o{ ORDER_ITEMS : contains
    MENU_ITEMS ||--o{ ORDER_ITEMS : "ordered as"
    RESTAURANTS ||--o{ MENU_ITEMS : offers
    CUSTOMERS ||--o{ ORDERS : places
    ORDERS ||--o{ ORDER_LINES : contains
```

- Each customer has exactly one cart. `order_items` are the cart lines (course naming): price at the time the dish was added, plus the quantity. `UNIQUE (cart_id, menu_item_id)`, `CHECK (quantity > 0)`.
- `menu_items.stock` is the inventory, with `CHECK (stock >= 0)`. Prices are `NUMERIC(10,2)` in SQL and `BigDecimal` in Java.
- `orders` has `UNIQUE (customer_id, idempotency_key)`; `order_lines` snapshot the dish name and price.
- Indexes: `menu_items (restaurant_id, id)` and `orders (customer_id, created_at DESC)`. PostgreSQL does not index foreign keys by itself. See [`perf/RESULTS.md`](perf/RESULTS.md) for the `EXPLAIN ANALYZE` comparison.
- The schema and seed data (3 restaurants with menus) are in [`database-init.sql`](src/main/resources/database-init.sql).

## Key Flows

- **Sign up.** In one transaction: create the user with a bcrypt-hashed password through `UserDetailsManager`, save the name, create an empty cart. A duplicate email returns `409`.
- **Cart writes** (add, change quantity). Each one first runs `SELECT ... FROM carts WHERE customer_id = ? FOR UPDATE`, so writes to the same cart run one at a time. The total is recalculated in SQL from the cart lines (`SUM(price * quantity)`), not by adding to a value read earlier, so concurrent requests cannot lose an update. Stock is checked here for quick feedback.
- **Checkout** (`CheckoutService`, one transaction):
  1. `INSERT INTO orders ... ON CONFLICT (customer_id, idempotency_key) DO NOTHING`. If the key was already used, return the original order (`200`). A concurrent duplicate waits on the unique index until the first request finishes.
  2. Lock the cart row. An empty cart returns `409`.
  3. For each line, ordered by `menu_item_id` (the same lock order everywhere, so no deadlocks): `UPDATE menu_items SET stock = stock - :q WHERE id = :id AND stock >= :q`. If 0 rows change, there is not enough stock: throw `409`, and everything rolls back, including the claimed key.
  4. Insert the order lines, set the order total, empty the cart, and evict the cached menus of the affected restaurants.
- **Caching.** `restaurants` and `menu` caches: 10-minute TTL, evicted explicitly after a price or stock change (admin update, checkout). `cart`: 30-second TTL, evicted on every cart write. The cache manager is wrapped in `TransactionAwareCacheManagerProxy`, so evictions run after commit and a concurrent reader cannot put old data back.
- **Restaurants and menus.** One query loads the restaurants and one loads all menu items, grouped in memory (no N+1). The cart's dishes are loaded in one batched `findAllById`.

## Run Locally

Prerequisites: JDK 21 and Docker.

```bash
docker compose up -d   # PostgreSQL 18 on localhost:5432
./gradlew bootRun      # API on http://localhost:8080
```

On every startup, `database-init.sql` drops and recreates all tables, then reloads the seed data. Set `INIT_DB=never` to keep existing data.

Run the tests. Docker must be running: the integration tests start their own PostgreSQL with Testcontainers.

```bash
./gradlew test   # 39 tests; coverage report in build/reports/jacoco/test/html/index.html
```

| Test class | Kind | What it proves |
|---|---|---|
| `CartServiceTests`, `CheckoutServiceTests` | Mockito unit | Branches: replayed key, empty cart, sold out, lock order, totals |
| `AuthIntegrationTests` | MockMvc + PostgreSQL | Sign-up / login / logout session, bcrypt storage, duplicate email, `401` / `403` |
| `CartIntegrationTests` | MockMvc + PostgreSQL | Quantities and totals, unknown dish `404`, sold out `409`, invalid input `400` |
| `CheckoutIntegrationTests` | MockMvc + PostgreSQL | Order saved, stock decremented, cart emptied; same key twice gives one order; rollback when one line is sold out; cache eviction |
| `ConcurrentCheckoutIntegrationTests` | 32 real threads + PostgreSQL | 32 buyers for 5 units: exactly 5 orders, stock 0, never negative; 32 identical submissions: 1 order; 32 parallel adds: no lost update |

Load and query tests are in [`perf/`](perf/).

### Configuration

| Environment variable | Default | Description |
|---|---|---|
| `DATABASE_URL` | `localhost` | Database host |
| `DATABASE_PORT` | `5432` | Database port |
| `DATABASE_USERNAME` | `postgres` | Database user |
| `DATABASE_PASSWORD` | `secret` | Database password (local default only) |
| `INIT_DB` | `always` | `always` runs `database-init.sql` on startup; `never` skips it |
| `ADMIN_EMAILS` | (empty) | Comma-separated emails that get `ROLE_ADMIN` at sign-up |
| `SPRING_PROFILES_ACTIVE` | (none) | `prod` switches the console logs to JSON (ECS format) for CloudWatch |
| `SQL_LOG_LEVEL` | `INFO` | `DEBUG` prints every SQL statement |
| `CACHE_ENABLED` | `true` | `false` disables Spring Cache (for load-test comparisons) |

## Deploy to AWS

1. **Bundle the frontend.** In the [quickbite](https://github.com/luyuyang34-afk/quickbite) repo, run `npm run build`. Copy the contents of `dist/` into `src/main/resources/public/`.
2. **Build the image** with Cloud Native Buildpacks. No Dockerfile is needed.
   ```bash
   ./gradlew bootBuildImage --imagePlatform=linux/amd64 \
     --imageName=<ACCOUNT_ID>.dkr.ecr.<REGION>.amazonaws.com/onlineorder:latest
   ```
3. **Push the image to ECR.**
   ```bash
   aws ecr get-login-password --region <REGION> | docker login --username AWS --password-stdin <ACCOUNT_ID>.dkr.ecr.<REGION>.amazonaws.com
   docker push <ACCOUNT_ID>.dkr.ecr.<REGION>.amazonaws.com/onlineorder:latest
   ```
4. **Create the database.** Create an RDS for PostgreSQL instance with a database named `onlineorder`.
5. **Create the service.** Create an ECS Express Mode service from the image:
   - container port `8080`
   - health check path `/actuator/health/readiness`
   - the environment variables above, plus `SPRING_PROFILES_ACTIVE=prod`

   ECS Express provisions the load balancer, HTTPS endpoint, and autoscaling.
6. **Dashboard (optional).** `ALB_NAME=app/... LOG_GROUP=/aws/ecs/... ./infra/create-dashboard.sh` creates a CloudWatch dashboard with ALB p50/p95/p99 latency, 4xx/5xx counts, and Logs Insights widgets (p95 per path, checkout outcomes).

## Future Improvements

- Move sessions and cache to Redis (Spring Session) so that multiple instances share state. Today each ECS task has its own Caffeine cache and sessions.
- Use Flyway migrations instead of `database-init.sql` (which drops every table when `INIT_DB=always`).
- Enable CSRF protection.
- Store the database password in AWS Secrets Manager.
- Charge the current menu price at checkout (today the price captured in the cart is used).
