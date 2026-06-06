# HRMS — Worker Attendance & Overtime Settlement Engine

Forked from [amigoscode/spring-boot-fullstack-professional](https://github.com/amigoscode/spring-boot-fullstack-professional) — chosen because it has a clean Spring Boot + JPA + PostgreSQL structure that maps directly to what we need, without frontend complexity getting in the way of backend work.

---

## AI Tools Used

- **Claude Sonnet** — schema design review, business logic reasoning (overtime tiers, monthly cap edge cases), ticket diagnosis, Transactional event pattern for LF-204
- **GitHub Copilot** — inline completions for boilerplate (JPA annotations, Lombok, record DTOs)

I used AI to accelerate, not replace, thinking. Every design decision below is something I can explain and defend.

---

## Setup

### Prerequisites
- Java 17+
- Maven 3.8+
- PostgreSQL (Supabase or local)
- Redis (local or cloud)

### 1. Supabase Setup

1. Create a project at [supabase.com](https://supabase.com)
2. Go to **Settings → Database**
3. Use the **connection pooler** URL (port **6543**, PgBouncer) — NOT the direct connection (port 5432). Direct connections exhaust under load; PgBouncer is transaction-mode pooling designed for this.
4. Copy the connection string: `postgresql://postgres.[ref]:[password]@aws-0-ap-south-1.pooler.supabase.com:6543/postgres`

### 2. Redis Setup

Local:
```bash
# macOS
brew install redis && brew services start redis

# Linux
sudo apt install redis-server && sudo service redis start
```
Or use [Redis Cloud](https://redis.com/redis-enterprise-cloud/overview/) free tier.

### 3. Configure Environment

Set environment variables (or update `application.properties`):

```bash
export DB_URL=jdbc:postgresql://[supabase-pooler-host]:6543/postgres
export DB_USERNAME=postgres.[ref]
export DB_PASSWORD=your_password
export REDIS_HOST=localhost
export REDIS_PORT=6379
export CORS_ALLOWED_ORIGINS=http://localhost:3000
```

For staging, use `application-staging.properties` and activate profile:
```bash
export SPRING_PROFILES_ACTIVE=staging
```

### 4. Run

```bash
./mvnw spring-boot:run
```

The app starts on `http://localhost:8080`. JPA will auto-create tables on first run (`ddl-auto=update`).

---

## API Reference (curl examples)

### Attendance

**Clock In**
```bash
curl -X POST http://localhost:8080/api/attendance/clock-in \
  -H "Content-Type: application/json" \
  -d '{"workerId": 1, "siteId": 1}'
```

**Clock Out**
```bash
curl -X POST http://localhost:8080/api/attendance/clock-out \
  -H "Content-Type: application/json" \
  -d '{"workerId": 1}'
```

**Active Workers (from Redis)**
```bash
curl http://localhost:8080/api/attendance/active
```

**Attendance Log (paginated)**
```bash
curl "http://localhost:8080/api/attendance/log?workerId=1&from=2026-05-01T00:00:00&to=2026-05-31T23:59:59&page=0&size=20"
```

### Overtime

**Monthly Summary**
```bash
curl "http://localhost:8080/api/overtime/summary/1?month=2026-04"
```

**Settle Overtime**
```bash
curl -X POST "http://localhost:8080/api/overtime/settle/1?month=2026-04"
```

### Workers

**List All Workers**
```bash
curl http://localhost:8080/api/workers
```

**Update Worker (invalidates cache)**
```bash
curl -X PUT http://localhost:8080/api/workers/1 \
  -H "Content-Type: application/json" \
  -d '{"name": "Raju Kumar", "phone": "9876543210", "designation": "MASON", "dailyWageRate": 650.00, "active": true}'
```

---

## Error Response Format

All errors return:
```json
{
  "error": "DUPLICATE_CLOCK_IN",
  "message": "Worker is already clocked in at Site: Greenfield Phase 2",
  "timestamp": "2026-05-25T10:30:00Z"
}
```

HTTP status codes: `400` validation, `404` not found, `409` conflict (duplicate clock-in, already settled).

---

## Design Decisions

### Schema
- `AttendanceLog` has `LAZY` fetches for Worker and Site. All queries that need them use `@EntityGraph` or `JOIN FETCH` to load in one query — no N+1. `EAGER` was explicitly rejected because it would load related entities on every single `findByWorkerIdAndClockOutIsNull` call.
- `OvertimeEntry` is separate from `AttendanceLog`. Monthly cap, settlement status, and payout amount are concerns that outlive a single shift record. If they were on the attendance table, settlement queries would be scanning shift records, which grows faster than overtime entries.
- All monetary values are `BigDecimal(10,2)` — never `double` for money.
- Indexes on frequently-queried columns: `worker_id + clock_in` (history queries), `clock_out IS NULL` (active check), `worker_id + date` (overtime monthly queries).

### Overtime Rate Calculation
Standard shift = 8h. Overtime = hours beyond 8h in a single attendance record.
- Hours 1–2 of overtime: 1.5× (daily wage ÷ 8) per hour
- Hours 3+ of overtime: 2.0× per hour
- Monthly cap: 60 hours total across the month. If clock-out would push worker past 60h, cap the overtime entry at the remaining hours under the cap. Full shift is still recorded; only overtime calculation is capped.

### Redis Active Workers Cache
- Hash structure: one key `"active_workers"` → map of `workerId → ActiveWorkerCacheEntry`
- Per-entry TTL via a separate expiring key `worker_ttl:{workerId}` (16h). The hash itself doesn't expire — individual entries expire. This lets us track expiry without evicting the whole hash.
- All Redis operations wrapped in try/catch. If Redis is down, clock-in/out still works via the DB. The `GET /active` endpoint returns an empty list when Redis is unavailable — acceptable degradation.

### Settlement Transaction (LF-204)
The entire month's entries settle in one `@Transactional`. SMS fires via `@TransactionalEventListener(phase = AFTER_COMMIT)` — only after DB commit is durable. If DB rolls back, no SMS. If SMS fails after commit, settlement data is still correct (logged for retry).

### Connection Pool (LF-205)
For Supabase: use the **pooler URL on port 6543** (PgBouncer, transaction mode). Set `max-lifetime=290s` (just under Supabase's 300s idle timeout). `keepalive-time=60s` keeps connections warm. Any external API calls (e.g. government minimum wage rates) are fetched **before** entering `@Transactional` — the DB connection is held only during actual DB work.

### What I'd Do Differently With More Time
- Add JWT auth and role-based access (supervisor vs payroll operator)
- Extract overtime calculation into a `OvertimeCalculationStrategy` interface — makes it easy to change rates per designation or region
- Add a background job (Spring Scheduler) to auto-expire stale Redis entries and flag attendance records whose TTL ran out without a clock-out
- Write integration tests with Testcontainers (PostgreSQL + Redis) for the business logic edge cases
- The `GET /active` endpoint could fall back to DB when Redis is unavailable instead of returning empty — would need a DB query for `clockOut IS NULL` which we already have

