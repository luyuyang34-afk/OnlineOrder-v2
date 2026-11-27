# 简历 ↔ 代码对照（QuickBite v2）

这份文档把目标简历上 QuickBite 的 5 条 bullet 对应到代码和测试。面试前看这份就够了。
**[X] 数字的规则**：只写真的跑出来的数。下表的「已有证据」一栏是现在就能写的；「还缺」一栏要先跑完再写。

| 简历 bullet | 代码位置 | 已有证据 | 还缺 |
|---|---|---|---|
| **1. Full-Stack Ordering Experience**：React/TS/TanStack Query/shadcn，路由懒加载、受保护页面、按 query 设 stale time、定向刷新购物车 | 前端 `src/App.tsx`（lazy + ProtectedRoute）、`src/lib/queries.ts`（staleTime：菜单 5 分钟、订单 30 秒、购物车 15 秒；`useCheckout` 只刷新受影响餐厅的菜单） | 浏览器里走通了：注册 → 加菜 → 改数量 → 超卖被拒 → 下单 → 订单页 | — |
| **2. Transactional Checkout**：PostgreSQL 事务、条件原子扣库存、数据库约束、幂等键防超卖和重复下单 | `CheckoutService.checkout`、`MenuItemRepository.decrementStock`、`OrderRepository.tryCreate`、`database-init.sql` 里的 CHECK / UNIQUE | `ConcurrentCheckoutIntegrationTests`：**32 个并发请求抢 5 份库存 → 恰好 5 单、库存 0**；**32 个相同幂等键的并发提交 → 只有 1 单** | 简历上的 [X] 可以写 32。另外 k6 实测：50 个用户同时抢 10 份 → 正好 10 单，库存 0，10 次同 key 重试都返回原订单 |
| **3. Database & Cache Optimization**：EXPLAIN ANALYZE、复合索引、Caffeine 分级 TTL、改价/改库存后显式失效；k6 测 P95 | `perf/explain.sql`、`CacheConfig`（10 分钟 / 30 秒）、`MenuCacheInvalidator`、`perf/k6/menu-read.js` | `perf/RESULTS.md`：10 万菜品时菜单查询 **2.53 ms → 0.14 ms**（Seq Scan → Index Scan）；k6 在 **500 RPS** 下菜单 p95 **3.93 ms → 2.03 ms**（加索引，0 失败）；`CheckoutIntegrationTests` 验证了缓存失效 | 本地测，开缓存后 p95 **没有**下降（数据库就在本机，加了索引后每次查询只要约 0.1 ms）。缓存效果要在 ECS + RDS 上测了再写 |
| **4. Authentication & Test Automation**：Spring Security、服务端 session、BCrypt；JUnit / Mockito / 数据库集成测试；覆盖率 | `AppConfig`、`CustomerService`；`src/test/**` 共 39 个测试 | `AuthIntegrationTests` 检查了库里存的是 `{bcrypt}$2...`；JaCoCo **行覆盖率 99.7%**（不含课程 demo 的 `hello` 包和 `DevRunner`） | 写 [X]% 时建议写「core service modules」的数，现在 service 包是 99.5% |
| **5. Cloud Deployment & Monitoring**：Buildpacks、ECR、ECS + ALB、RDS；健康检查、结构化日志、延迟/错误看板 | Actuator `/actuator/health/readiness`、`RequestLoggingFilter`、`application-prod.yaml`（ECS JSON 日志）、`infra/cloudwatch-dashboard.json` | 本地验证了 prod profile 输出的 JSON 日志带 `url_path` / `http_status` / `duration_ms` / `request_id` | **还没部署 v2 到 ECS**，看板也还没创建；[X] RPS 要在线上压测后再写 |

## 面试高频追问（一句话答案）

- **为什么用 `UPDATE ... WHERE stock >= q` 而不是先查再减？** 先查再减有 race：两个请求都看到库存 1，都减成功。条件 UPDATE 在一条语句里检查并修改，行锁保证只有一个成功；返回 0 行就是库存不够，抛异常整个事务回滚。
- **幂等键怎么实现？** `orders` 上有 `UNIQUE (customer_id, idempotency_key)`，用 `INSERT ... ON CONFLICT DO NOTHING` 抢 key。抢到就继续下单；没抢到说明之前处理过，直接返回原订单（HTTP 200）。并发的重复请求会在唯一索引上等第一个事务提交。
- **为什么按 menu_item_id 排序扣库存？** 所有事务按同一顺序加行锁，就不会出现 A 锁 1 等 2、B 锁 2 等 1 的死锁。
- **购物车总价怎么防 lost update？** 每次改购物车先 `SELECT ... FOR UPDATE` 锁购物车行，再用 SQL `SUM(price * quantity)` 重新算总价。
- **缓存为什么要 after-commit 失效？** 如果在事务提交前删缓存，另一个请求可能马上读到旧数据又放回缓存。`TransactionAwareCacheManagerProxy` 把 evict 推迟到提交之后。
- **多实例的问题？** Caffeine 缓存和 session 都在单个进程内存里。ECS 扩到 2 个 task 时会不一致，下一步是 Redis + Spring Session。

## 和原项目的区别

原项目（`OnlineOrder` / `quickbite` 的 `main`）没动。v2 在 `OnlineOrder-v2` / `quickbite-v2` 的 `resume-upgrade` 分支上，还没 commit。
