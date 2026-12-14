# DocFlow — AWS-Based Intelligent Document Processing System

DocFlow is a full-stack document processing platform built with **Java 21 / Spring Boot**, **React / TypeScript / Vite / Tailwind CSS**, **PostgreSQL**, and an **event-driven AWS architecture** (Amazon S3, SQS, SNS, and Amazon Textract) supporting classification and structured extraction for **Invoices**, **Resumes**, and **Marksheets**.

---

## Architecture Overview

```text
React SPA (Browser)
   │ 1. Auth (JWT) & Request Presigned PUT URL (POST /api/v1/documents/upload-url)
   ▼
Spring Boot API (Stateless JWT + RBAC + Rate Limiting)
   │ 2. Direct Upload to Private Amazon S3 Bucket (presigned URL, 15 min expiry)
   ▼
Amazon S3 ──(ObjectCreated:*)──▶ SQS Upload Queue ──(maxReceiveCount=3)──▶ Upload DLQ
                                       │
                                       ▼
                        DocumentProcessingWorker
                  (HeadObject + Range Magic-Byte Check + Atomic DB Claim)
                     ├── Images (PNG/JPG) ──▶ Textract DetectDocumentText
                     └── PDFs             ──▶ Textract StartDocumentTextDetection
                                                    │
                                                    ▼ (NotificationChannel)
                                              Amazon SNS ──▶ SQS Completion Queue ──▶ Completion DLQ
                                                                    │
                                                                    ▼
                                                       TextractResultHandler
                                                (Paginated GetDocumentTextDetection)
                                                                    │
                                                                    ▼
                                              Phase 2 Classification + Phase 3 Extraction
                                                                    │
                                                                    ▼
                                                PostgreSQL (documents + document_results)
```

---

## Key Features

- **Customer Portal:** Registration, JWT sign-in, drag-and-drop PDF/PNG/JPG upload (`AUTO`, `INVOICE`, `RESUME`, `MARKSHEET`), real-time processing status tracking, structured field extraction viewer, authorized presigned downloads, retry, and deletion.
- **Document Classification Engine:** Content-based classification (`INVOICE`, `RESUME`, `MARKSHEET`, `OTHER`) with confidence scoring (0.0–1.0), competing-score ambiguity detection, and manual review flagging.
- **Structured Extraction Engine:** Dedicated typed extractors (`InvoiceExtractor`, `ResumeExtractor`, `MarksheetExtractor`) storing structured JSON payloads alongside `extractionStatus` (`COMPLETED`, `PARTIAL`, `NEEDS_REVIEW`, `FAILED`).
- **Event-Driven Reliability:** Idempotent `confirm-upload` + S3 event parsing, non-blocking async PDF Textract completion via SNS/SQS, atomic DB status claims (`@Version` + conditional SQL), exponential backoff retry scheduler, and Upload/Completion Dead-Letter Queue workers.
- **Admin Operations Console:** Role-restricted `/admin` view with system KPIs, failed/DLQ filtering, retry triggers, and `GET /api/v1/admin/monitoring` operational counters.

---

## Technology Stack

| Layer | Technologies |
|---|---|
| Frontend | React 19, TypeScript, Vite, Tailwind CSS, React Router, Axios, Recharts |
| Backend | Java (Spring Boot 3.3.5, Spring Security, Spring Data JPA, Spring Cloud AWS SQS 3.2.1, JJWT 0.12.5) |
| AWS SDK | AWS SDK for Java v2 (`s3`, `textract`, `sqs`, `sns`, `sts`) |
| Database | PostgreSQL 16 (prod / Docker), H2 in-memory / file PostgreSQL-compatibility mode (`test` / `dev`) |
| Containers & CI | Multi-stage Dockerfiles, Nginx SPA/API proxy, Docker Compose, GitHub Actions CI |

---

## Project Structure

```text
document-processing-system/
├── .github/workflows/          # GitHub Actions CI & disabled AWS deployment template
├── backend/                    # Spring Boot API, workers, extractors, tests, Dockerfile
├── database/
│   ├── schema.sql              # Full PostgreSQL schema + indexes + triggers
│   └── migrations/             # Incremental SQL migrations V2 through V6
├── docs/                       # Phase 4 AWS setup & deployment strategy guides
├── frontend/                   # React + TypeScript + Vite SPA, Nginx config, Dockerfile
├── docker-compose.yml          # Postgres + Backend + Frontend local container stack
├── .env.example                # Environment variable template (no real secrets)
├── SECURITY.md                 # Security architecture, controls & limitations
├── DOCKER_SETUP.md             # Docker build & Compose run guide
└── PHASE5_PRODUCTION_CHECKLIST.md
```

---

## Local Setup & Run Instructions

### Option A: Local `dev` Profile (H2 + Vite Dev Server, No AWS Account Required)

1. **Start Backend (`dev` profile):**
   ```powershell
   cd backend
   mvn package -DskipTests
   java -jar target/document-processing-system-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
   ```
   Backend health check: `http://localhost:8080/api/v1/health`

2. **Start Frontend:**
   ```powershell
   cd frontend
   npm install
   npm run dev
   ```
   Frontend UI: `http://localhost:5173/`

### Option B: Docker Compose (PostgreSQL + Backend + Frontend)
See [DOCKER_SETUP.md](file:///c:/Users/SHAMYUKTHA/OneDrive/Desktop/document-processing-system/DOCKER_SETUP.md) for `.env` setup and `docker compose up --build`.

---

## Key Environment Variables

| Variable | Description |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev`, `default`, or `prod` (`prod` enforces strict startup checks) |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL connection parameters |
| `JWT_SECRET` | HS256 signing key (minimum 32 bytes; must not use default in `prod`) |
| `CORS_ALLOWED_ORIGINS` | Comma-separated allowed browser origins |
| `AWS_REGION`, `AWS_S3_BUCKET` | Target AWS region and private S3 document bucket |
| `AWS_SQS_UPLOAD_QUEUE_URL`, `AWS_SQS_UPLOAD_DLQ_URL` | Upload SQS queue and DLQ URLs |
| `AWS_SQS_TEXTRACT_COMPLETION_QUEUE_URL`, `AWS_SQS_TEXTRACT_COMPLETION_DLQ_URL` | Textract completion SQS queue and DLQ URLs |
| `AWS_SNS_TEXTRACT_TOPIC_ARN`, `AWS_TEXTRACT_NOTIFICATION_ROLE_ARN` | Async Textract completion SNS channel & IAM role |
| `SECURITY_RATE_LIMIT_ENABLED` | Enables IP-scoped rate limiting (`true` by default) |

---

## API Overview

| Prefix / Route | Access | Purpose |
|---|---|---|
| `GET /api/v1/health` | Public | Liveness / health status |
| `POST /api/v1/auth/register`, `/login` | Public (Rate-limited) | User registration & JWT issuance |
| `GET /api/v1/auth/me` | Authenticated | Current user profile from verified JWT |
| `POST /api/v1/documents/upload-url` | Authenticated (Rate-limited) | Validate file metadata & generate presigned PUT URL |
| `POST /api/v1/documents/{id}/confirm-upload` | Owner | Idempotently enqueue processing event |
| `GET /api/v1/documents` | Authenticated | Paginated customer documents (`documentType` filter) |
| `GET /api/v1/documents/{id}`, `/status`, `/download`, `/result` | Owner or `ADMIN` | Metadata, presigned download URL, extraction JSON |
| `POST /api/v1/documents/{id}/retry`, `DELETE /{id}` | Owner or `ADMIN` | Manual retry of failed doc / delete doc + S3 object |
| `GET /api/v1/dashboard/statistics`, `/recent-documents` | Authenticated | Customer summary metrics & recent docs |
| `GET /api/v1/admin/*`, `POST /api/v1/admin/documents/{id}/retry` | `ADMIN` only | User list, global docs/failed docs, retry, `/monitoring` |

---

## Testing Instructions

```powershell
# Backend unit & integration tests (offline H2 + mocked AWS stubs)
cd backend
mvn test
mvn package -DskipTests

# Frontend typecheck, lint & production bundle
cd ../frontend
npx tsc -b
npm run lint
npm run build
```

For real AWS integration setup once an AWS account is ready, see [docs/PHASE4_AWS_SETUP.md](file:///c:/Users/SHAMYUKTHA/OneDrive/Desktop/document-processing-system/docs/PHASE4_AWS_SETUP.md).
