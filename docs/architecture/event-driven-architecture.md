# Event-Driven Architecture

LEAGUENEX guarantees at-least-once event publishing without dual-write inconsistency using the **Transactional Outbox** pattern plus **@TransactionalEventListener(AFTER_COMMIT)** for WebSocket fan-out.

```mermaid
sequenceDiagram
    participant Service as Domain Service (@Transactional)
    participant DB as PostgreSQL
    participant Outbox as OutboxPublisherWorker
    participant Kafka as Apache Kafka
    participant Consumer as IdempotentEventConsumer
    participant WS as WebSocketEventBroadcaster

    Service->>DB: Persist domain change + INSERT outbox_events
    Service-->>DB: COMMIT
    Service->>WS: ApplicationEvent (AFTER_COMMIT)
    WS-->>Client: STOMP /topic/* or /user/queue/*
    Outbox->>DB: SELECT ... FOR UPDATE SKIP LOCKED
    Outbox->>Kafka: Publish to leaguenex.events.<aggregate>
    Outbox->>DB: UPDATE status = PUBLISHED (or backoff / DLQ after 5 attempts)
    Kafka->>Consumer: Deliver record with event_id header
    Consumer->>DB: INSERT INTO processed_events ON CONFLICT DO NOTHING
```
