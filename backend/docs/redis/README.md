# LEAGUENEX Redis Infrastructure

## 1. Architecture Overview
Redis is integrated into LEAGUENEX as an **optional** distributed infrastructure layer under `com.leaguenex.infrastructure.redis`. PostgreSQL remains the permanent source of truth; Redis provides distributed caching, stampede locking, ephemeral Pub/Sub, retained operational Streams, and atomic distributed rate limiting.

## 2. Package Structure
`backend/src/main/java/com/leaguenex/infrastructure/redis/`
- `config/`: `RedisProperties`
- `connection/`: `RedisAvailabilityService`
- `cache/`: `RedisCacheService`, `CacheKeyGenerator`, `CacheTtlPolicy`
- `cache/lock/`: `DistributedCacheLock`
- `pubsub/`: `RedisPubSubPublisher`
- `stream/`: `RedisStreamPublisher`
- `ratelimit/`: `RedisRateLimiter`, `RateLimitFilter`
- `health/`: `RedisHealthIndicator`
- `metrics/`: `RedisMetrics`

## 3. Environment Variables
Configured in `.env.example` and `backend/src/main/resources/application.yml`:
- `REDIS_ENABLED` (default `false`; set `true` when using Upstash or local Redis)
- `REDIS_URL` (default `redis://localhost:6379`; Upstash TLS: `rediss://default:YOUR_PASSWORD@YOUR_HOST:6379`; Docker: `redis://redis:6379`)
- `REDIS_CONNECT_TIMEOUT_MS`, `REDIS_COMMAND_TIMEOUT_MS`
- `REDIS_KEY_PREFIX` (default `leaguenex:`)
- `REDIS_CACHE_DEFAULT_TTL_SECONDS` (default `1800`), `REDIS_CACHE_JITTER_PERCENT` (default `15`), `REDIS_CACHE_NEGATIVE_TTL_SECONDS` (default `60`)
- `REDIS_RATE_LIMIT_ENABLED`, `REDIS_RATE_LIMIT_AUTH_PER_MINUTE`, `REDIS_RATE_LIMIT_API_PER_MINUTE`
- `REDIS_PUBSUB_ENABLED`, `REDIS_STREAM_ENABLED`, `REDIS_STREAM_MAX_LEN`, `REDIS_HEALTH_ENABLED`

## 3a. Upstash Hosted Redis & Environment Setup
1. **Create an Upstash Redis database** in the Upstash Console and copy the **Redis URL** (`rediss://default:PASSWORD@HOST:6379`).
2. **Local `.env`**: Set `REDIS_ENABLED=true` and `REDIS_URL=rediss://default:PASSWORD@HOST:6379` (never commit `.env`).
3. **Local Redis**: Use `REDIS_URL=redis://localhost:6379`.
4. **Docker Compose**: `infra/docker-compose.yml` defaults `REDIS_URL` to `redis://redis:6379` and allows overriding via environment.
5. **Kubernetes**: Inject `REDIS_URL` from `leaguenex-secrets` (`secretKeyRef`) in `infra/kubernetes/base/backend-deployment.yaml` rather than ConfigMaps.
6. **TLS & Auth**: `rediss://` enables TLS automatically in Spring Boot's Lettuce client; username (`default`) and password are parsed from the URL.
7. **Troubleshooting**: Verify `REDIS_ENABLED=true`, check `rediss://` scheme for Upstash, confirm outbound port `6379` is reachable, and tune `REDIS_CONNECT_TIMEOUT_MS` / `REDIS_COMMAND_TIMEOUT_MS` if needed.

## 4. Optional Redis Mode & Fallback
- **Disabled (`REDIS_ENABLED=false`)**: Application starts normally, `RedisCacheService` delegates directly to PostgreSQL loaders, and `RedisHealthIndicator` reports `UP` (`redis=DISABLED`).
- **Configured but Unavailable**: Cache reads/writes catch Redis transport errors, increment `leaguenex.redis.cache.errors`, and fall back to PostgreSQL without crashing business requests.

## 5. Cache-Aside, Thundering Herd, Avalanche & Penetration
- **Cache-Aside**: `RedisCacheService.getOrLoad(namespace, id, type, dbLoader)` checks Redis first, falls back to PostgreSQL on miss/error, and stores JSON via Jackson without unrestricted polymorphic typing.
- **Thundering Herd**: `DistributedCacheLock` acquires an atomic `SET NX EX` token and releases it via an atomic Lua ownership-check script (`GET` + `DEL`). Contending callers wait `lockWaitMs` and re-read Redis before falling back to DB.
- **Cache Avalanche**: `CacheTtlPolicy.withJitter` applies randomized `±jitterPercent%` offsets to prevent synchronized mass expiration.
- **Cache Penetration**: Empty `Optional.empty()` DB results are cached with a short `negativeTtlSeconds` sentinel (`__LEAGUENEX_NULL__`).

## 6. LRU vs LFU Memory Eviction
- **LFU (`allkeys-lfu`)**: Recommended default for LEAGUENEX read-heavy metadata (leagues, sports, standings) where hot-key access frequency matters most.
- **LRU (`allkeys-lru`)**: Preferable when recency dominates over frequency.
- Configure on the Redis server via `maxmemory` and `maxmemory-policy allkeys-lfu` (application properties cannot override Redis server eviction policies).

## 7. Pub/Sub vs Redis Streams vs Kafka / PostgreSQL
- **Redis Pub/Sub (`RedisPubSubPublisher`)**: Ephemeral, fire-and-forget real-time coordination messages.
- **Redis Streams (`RedisStreamPublisher`)**: Bounded (`MAXLEN ~ maxLen`) retained operational/telemetry event logs.
- **PostgreSQL Outbox + Kafka**: Permanent business-critical domain events and audit trails.

## 8. Distributed Rate Limiting
- `RedisRateLimiter` executes an atomic Lua `INCR` + `EXPIRE` window counter per `policy:identity` (`auth` vs `api`) and returns HTTP `429` with `Retry-After` via `RateLimitFilter`.
- When Redis is unavailable, `/api/v1/auth/**` endpoints use a conservative in-memory fallback (`authPerMinute`), while general API endpoints fail open.

## 9. Monitoring, Security & Testing
- Micrometer counters in `RedisMetrics`: `leaguenex.redis.cache.{hits,misses,errors,refreshes}`, `leaguenex.redis.lock.failures`, `leaguenex.redis.ratelimit.{allowed,blocked}`, `leaguenex.redis.{pubsub,stream}.errors`.
- Never cache passwords, JWTs, or private credentials; TLS and Redis ACL username/password are supported via env vars.
- Run unit tests (once `mvn` + JDK 21 are on `PATH`): `mvn -f backend/pom.xml test -Dtest=RedisInfrastructureTest`.
