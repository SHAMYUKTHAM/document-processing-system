# DocFlow Phase 4 — Production Deployment Strategy

## 1. Backend Deployment (Java 21 + Spring Boot)
- **Artifact:** Build executable JAR with `mvn clean package -DskipTests` (run full test suite prior to packaging).
- **Compute Options:**
  - **Recommended:** Amazon ECS on AWS Fargate behind an Application Load Balancer (ALB), OR Elastic Beanstalk / EC2 Auto Scaling Group.
  - **IAM Credentials:** Assign the `DocFlowBackendRole` directly as the ECS Task Role / EC2 Instance Profile so `DefaultCredentialsProvider` obtains short-lived STS credentials automatically — never bake `AWS_ACCESS_KEY_ID` or `AWS_SECRET_ACCESS_KEY` into environment files or Docker images.
- **Startup Guardrails:** Activate `--spring.profiles.active=prod`. `ProductionConfigValidator` fails fast on startup if `AWS_S3_BUCKET`, SQS queue/DLQ URLs, SNS topic ARN, Textract notification role ARN, or non-placeholder `JWT_SECRET` are missing.

## 2. Frontend Deployment (React + TypeScript + Vite)
- **Build:** `npm run build` produces static assets in `frontend/dist/` using `VITE_API_BASE_URL=https://api.docflow.example.com/api/v1`.
- **Hosting:** Upload `frontend/dist/` to a private Amazon S3 bucket fronted by **Amazon CloudFront** with Origin Access Control (OAC), SPA fallback routing (`403`/`404` -> `/index.html`), and immutable cache headers for hashed assets.

## 3. Database & Schema Migrations (Amazon RDS PostgreSQL)
- **Engine:** Amazon RDS for PostgreSQL 16 (Multi-AZ for production high availability, encrypted storage with KMS, automated snapshots enabled).
- **Migrations:** Execute `database/schema.sql` (for fresh DB) or incremental migrations in order (`V2__add_document_classification.sql`, `V3__...`, `V4__...`, `V5__add_phase4_retry_and_monitoring.sql`) before rolling out new application containers.
- **Concurrency Safety:** Phase 4 atomic SQL claims (`claimForProcessing`, `claimForScheduledRetry`) and `@Version` optimistic locking guarantee multiple ECS tasks/instances can poll SQS and run `@Scheduled` retries simultaneously without double-processing or race conditions.

## 4. Network, TLS & Domain Security
- Terminate HTTPS TLS 1.3 on the ALB / CloudFront using AWS Certificate Manager (ACM).
- Restrict RDS security group ingress strictly to the ECS/EC2 security group on port `5432` with SSL (`sslmode=require`).
- Restrict `CORS_ALLOWED_ORIGINS` strictly to the production CloudFront origin.

## 5. Scaling & Concurrency Guidelines
- Tune `AWS_SQS_CONCURRENCY` (`app.aws.sqs.max-concurrent-messages`, default `5`) and `AWS_SQS_BATCH_SIZE` (`5`) alongside HikariCP `maximum-pool-size` (`20`) per task.
- Scale ECS Fargate service horizontally on `ApproximateNumberOfMessagesVisible` in `docflow-upload-queue-prod` and CPU utilization.
- Keep `PROCESSING_MAX_RETRIES=3` and exponential backoff (`PROCESSING_RETRY_BASE_DELAY_SECONDS=30`, `max=600`).

## 6. Monitoring, Retention & Backups
- Ship container stdout/stderr logs to Amazon CloudWatch Logs with 30–90 day retention; structured `[METRIC]` events avoid logging PII, extracted OCR text, or presigned URLs.
- Enable RDS automated daily backups (7–35 day retention) and S3 lifecycle rules (transition archived originals to S3 Standard-IA / Glacier after compliance window).
- Use `/actuator/health` for ALB target group health checks and `/api/v1/admin/monitoring` inside the Admin Dashboard for operational triage.
