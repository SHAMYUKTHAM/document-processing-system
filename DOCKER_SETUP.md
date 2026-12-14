# Docker Setup Guide — DocFlow

This guide covers containerized local deployment of **PostgreSQL 16**, the **Spring Boot backend**, and the **React/Nginx frontend**.

---

## 1. Prerequisites

- **Docker Engine / Docker Desktop** with **Docker Compose v2** (`docker compose version`)
- At least 4 GB available RAM for multi-stage Maven/Java and Node builds

---

## 2. Environment Configuration

1. Copy the template file at the repository root:
   ```bash
   cp .env.example .env
   ```
2. Update `.env` with strong local credentials (do **not** commit `.env`):
   - `POSTGRES_PASSWORD`: strong database password
   - `JWT_SECRET`: random string of **at least 64 characters** (>= 32 bytes required by `JwtService`)
   - Leave `AWS_SQS_LISTENER_ENABLED=false` and `AWS_S3_STRICT_VALIDATION=false` until an AWS account and queues are provisioned.

---

## 3. Build and Start Containers

Run from the repository root (`document-processing-system/`):

```bash
docker compose up --build -d
```

Service endpoints after startup:
- **Frontend (Nginx SPA + `/api/` proxy):** `http://localhost:3000`
- **Backend Health Check:** `http://localhost:8080/api/v1/health`
- **PostgreSQL:** `localhost:5432` (database `document_db`)

---

## 4. Database Schema & Migrations in Containers

- On first boot with an empty `postgres_data` volume, `docker-compose.yml` mounts `./database/schema.sql` into `/docker-entrypoint-initdb.d/01-schema.sql`, creating all tables and indexes through Migration `V6`.
- If upgrading an existing PostgreSQL volume from an earlier phase, run the pending migration SQL files in order (`V2`..`V6`) from `database/migrations/`.

---

## 5. Inspect Logs & Shutdown

```bash
# View container status and health
docker compose ps

# Tail logs
docker compose logs -f backend frontend

# Stop containers (preserve database volume)
docker compose down

# Stop containers and remove database volume (destructive!)
docker compose down -v
```

---

## 6. Troubleshooting

- **Backend exits on startup with JWT error:** Ensure `JWT_SECRET` in `.env` is at least 32 bytes long. If `SPRING_PROFILES_ACTIVE=prod`, all AWS queue/topic/role variables must also be populated.
- **Port already in use (`5432`, `8080`, or `3000`):** Override `POSTGRES_PORT`, `BACKEND_PORT`, or `FRONTEND_PORT` in `.env`, or stop conflicting local services.
- **Nginx returns 502 on `/api/*`:** Wait for the `docflow-backend` healthcheck to become `healthy` (`docker compose logs backend`).
