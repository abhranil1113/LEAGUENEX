# LEAGUENEX Apache Kafka Infrastructure (KRaft, Optional-by-Default)

## 1. Architecture & Compatibility
- **Broker Baseline:** Apache Kafka `4.4.0` in **KRaft-only** mode (no ZooKeeper).
- **Application Stack:** Java 21, Spring Boot `3.4.3`, `spring-kafka` (managed by Spring Boot parent), `org.testcontainers:kafka` for isolated integration tests.
- **Package:** `backend/src/main/java/com/leaguenex/infrastructure/kafka/`
  - `config/KafkaProperties.java`
  - `event/EventEnvelope.java`
  - `topic/KafkaTopicRegistry.java`
  - `producer/KafkaEventPublisher.java`
  - `health/KafkaHealthIndicator.java`
  - `metrics/KafkaMetrics.java`

## 2. Optional Kafka Mode (`KAFKA_ENABLED=false`)
- **Disabled (`KAFKA_ENABLED=false`, default):** Spring Boot starts normally without a Kafka broker, `KafkaEventPublisher` is a safe no-op returning `false`, and `KafkaHealthIndicator` reports `UP` (`kafka=DISABLED`).
- **Enabled (`KAFKA_ENABLED=true`):** Initializes Kafka producer/consumer/outbox relay and reports cluster health via `KafkaHealthIndicator` (degrading to `UP` with `DOWN_FALLBACK` if the broker is temporarily unreachable so core PostgreSQL workflows stay available).

## 3. KRaft Local Development Listeners
- **Internal Docker network:** `kafka:29092`
- **Host machine:** `localhost:9092`
- `auto.create.topics.enable=false` (topics are provisioned explicitly from `KafkaTopicRegistry`).

## 4. Transactional Outbox, Idempotency & Retry / DLQ
- Business services persist domain state and `outbox_events` atomically in PostgreSQL.
- `KafkaEventPublisher` publishes `EventEnvelope` (`1.0`, validated against `backend/src/main/resources/kafka/schemas/event-envelope.v1.json`) using stable aggregate `partitionKey`s (`leagueId`, `competitionId`, `matchId`, etc.).
- Consumers use `enable.auto.commit=false` with manual offset acknowledgement, idempotency checks via `processed_events`, bounded exponential-backoff retries, and `.dlq` dead-letter topics.

## 5. Kafka vs Redis vs PostgreSQL
- **PostgreSQL:** Permanent business records, transactional outbox, and processed-event idempotency.
- **Kafka:** Durable, partitioned event streaming, consumer groups, and replay within retention.
- **Redis:** Distributed cache, rate limiting, ephemeral Pub/Sub, and bounded operational Streams.

## 6. Enabling Kafka via `.env`
Set in `.env`:
```env
KAFKA_ENABLED=true
KAFKA_BOOTSTRAP_SERVERS=localhost:9092
KAFKA_CONSUMER_GROUP=leaguenex-group
```
Run unit tests (when `mvn` + JDK 21 are on `PATH`):
`mvn -f backend/pom.xml test -Dtest=KafkaInfrastructureTest`
