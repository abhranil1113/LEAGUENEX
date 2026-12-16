# System Architecture

LEAGUENEX is implemented as a **Modular Monolith** in Java 21 / Spring Boot 3.4.3 backed by PostgreSQL, Redis, Apache Kafka, and STOMP WebSockets.

```mermaid
flowchart LR
    Client["React / TypeScript Client"] -->|REST + JWT| API["Spring Boot REST Controllers (34)"]
    Client -->|STOMP / SockJS + JWT| WS["WebSocketConfig + ChannelInterceptor"]
    API --> Services["Domain Application Services"]
    WS --> Services
    Services --> PG["PostgreSQL 13+ (Flyway V1-V20)"]
    Services --> Redis["Redis Cache (standings, settings)"]
    Services -->|Transactional Outbox| Outbox["outbox_events"]
    Outbox -->|FOR UPDATE SKIP LOCKED| Publisher["OutboxPublisherWorker"]
    Publisher --> Kafka["Apache Kafka"]
    Kafka --> Consumer["IdempotentEventConsumer (processed_events)"]
    Services -->|AFTER_COMMIT| Broadcaster["WebSocketEventBroadcaster"]
    Broadcaster --> WS
```
