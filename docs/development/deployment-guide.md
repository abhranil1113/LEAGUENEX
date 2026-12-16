# Deployment Guide

## Container Build
The backend uses a multi-stage Java 21 Alpine Dockerfile (`backend/Dockerfile`) running as a non-root user (`leaguenex`) with Actuator health checks (`/actuator/health`).

```bash
docker build -t leaguenex-backend:latest -f backend/Dockerfile backend
```

## Docker Compose
`infra/docker-compose.yml` provisions PostgreSQL 16, Redis 7, Apache Kafka (KRaft mode), Prometheus, and the LEAGUENEX backend.

## Kubernetes
Manifests under `infra/kubernetes/base/` define:
- `namespace.yaml` (`leaguenex`)
- `backend-deployment.yaml` (liveness/readiness probes on `/actuator/health`, resource requests/limits, secret/config env vars)
- `backend-service.yaml` (ClusterIP service on port 8080)
- `frontend-deployment.yaml` (placeholder deployment for the React frontend image)

## Production Checklist
1. Supply a strong `JWT_SECRET` (>= 32 bytes) and database credentials via Kubernetes Secrets or vault.
2. Set `CORS_ALLOWED_ORIGINS` to explicit production origin(s) (never `*`).
3. Enable `CLAMAV_ENABLED=true` with a reachable `clamd` service for malware scanning.
4. Enable `MAIL_ENABLED=true` with production SMTP credentials for password-reset and email notifications.
