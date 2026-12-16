# Local Development Setup Guide

## 1. Prerequisites
- Java 21 (JDK 21)
- Maven 3.9+
- Docker & Docker Compose (for PostgreSQL, Redis, Kafka, and optional ClamAV)

## 2. Environment Variables
Copy `.env.example` to `.env` in the repository root and configure:
- `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`
- `JWT_SECRET` (minimum 32 bytes)
- `REDIS_HOST`, `REDIS_PORT`
- `KAFKA_BOOTSTRAP_SERVERS`
- Optional: `MAIL_ENABLED=true` + SMTP credentials, `CLAMAV_ENABLED=true` + `CLAMAV_HOST`/`CLAMAV_PORT`.

## 3. Start Dependencies & Run
```bash
docker compose -f infra/docker-compose.yml up -d postgres redis kafka
mvn -f backend/pom.xml spring-boot:run
```

## 4. Run Automated Tests
```bash
mvn -f backend/pom.xml clean verify
```
