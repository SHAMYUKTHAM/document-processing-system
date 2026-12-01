# Document Processing System - Run Instructions

## Prerequisites

### Local Development Environment
1. **Java 17+** - Already installed (Java 26 detected)
   - Set JAVA_HOME to your Java installation
   - Ensure `java` command is in PATH

2. **Node.js 20+** - Already installed
   - `node -v` returns v26.3.1
   - `npm -v` returns 11.16.0

3. **PostgreSQL 16+** - Required
   - Can run via Docker: `docker run -d --name doc-db -e POSTGRES_PASSWORD=postgres_password -e POSTGRES_DB=document_db -p 5432:5432 postgres:16-alpine`
   - Or install locally and ensure it's running

4. **AWS Account** - Optional for full features
   - S3 bucket, SQS queues, RDS, Textract, etc.
   - Or use local mocks

5. **Git** - Already configured with your credentials

## Quick Start (Backend)

### Option A: Using Maven Wrapper (Recommended)

The project includes a Maven wrapper in the works folder. If you have internet access:

```powershell
# Download Maven wrapper
cd backend
iwr https://raw.githubusercontent.com/apache/maven/main/trunk/bin/maven -UseBasicParsing -OutFile maven
.\maven -v
```

### Option B: Manual Maven Installation

If you have Maven installed separately:

```powershell
# Verify Maven
mvn --version

# Build and run
cd backend
mvn clean package -DskipTests
java -jar target/document-processing-system-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
```

### Option C: Using PowerShell with Chocolatey

```powershell
# Install Maven if Chocolatey is available
choco install maven -y

# Or use winget
winget install Apache.Maven

# Then build
cd backend
mvn clean package -DskipTests
java -jar target/document-processing-system-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
```

## Quick Start (Frontend)

```powershell
# Navigate to frontend
cd frontend

# Install dependencies
npm install

# Start development server
npm run dev

# Or build for production
npm run build
```

## Environment Configuration

### Backend (application.yml)

```properties
# Database
spring.datasource.url=jdbc:postgresql://localhost:5432/document_db
spring.datasource.username=postgres
spring.datasource.password=postgres_password

# JWT
app.jwt.secret=mySecretKeyForSigningTokensAtLeast256CharactersLongForHS256AlgorithmUsedForJWTTokenGeneration
app.jwt.expirationMs=86400000

# AWS (optional - for full cloud features)
app.aws.region=us-east-1
app.aws.s3.bucket=document-processing-bucket-dev
app.aws.sqs.processing-queue-url=https://sqs.us-east-1.amazonaws.com/123456789012/document-processing-queue
app.aws.sqs.completion-queue-url=https://sqs.us-east-1.amazonaws.com/123456789012/document-completion-queue
app.aws.sqs.dlq-url=https://sqs.us-east-1.amazonaws.com/123456789012/document-processing-dlq
app.aws.sns.textract-topic-arn=arn:aws:sns:us-east-1:123456789012:textract-completion-topic

# CORS
app.cors.allowed-origins=http://localhost:5173,http://127.0.0.1:5173
```

### Docker (Recommended for Local Dev)

```powershell
# Start PostgreSQL via Docker
docker-compose up -d postgres

# Or run manually
docker run -d \
  --name document-processing-db \
  -e POSTGRES_DB=document_db \
  -e POSTGRES_PASSWORD=postgres_password \
  -e POSTGRES_USER=postgres \
  -p 5432:5432 \
  -v postgres_data:/var/lib/postgresql/data \
  postgres:16-alpine
```

## Development Commands

### Build Backend

```powershell
# Clean build
cd backend
mvn clean package -DskipTests

# Run with dev profile
java -jar target/document-processing-system-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
```

### Run Frontend

```powershell
cd frontend
npm install        # First time only
npm run dev        # Development mode
npm run build      # Production build
```

### Test Backend Endpoints

```powershell
# Health check
curl http://localhost:8080/api/v1/health

# Auth
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Test User","email":"test@test.com","password":"password123"}'

curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"test@test.com","password":"password123"}'

# Documents (use JWT token from login)
TOKEN="your-jwt-token"
curl http://localhost:8080/api/v1/documents \
  -H "Authorization: Bearer $TOKEN"

# Admin endpoints (require ADMIN role)
curl http://localhost:8080/api/v1/admin/dashboard \
  -H "Authorization: Bearer $TOKEN"
```

## Database Schema

The PostgreSQL schema is in `database/schema.sql` and includes:

### Tables:
1. **users** - Customer/administrator accounts
2. **documents** - Document metadata and processing status
3. **document_results** - Extracted text and metadata

### Key Columns:
- Users: id, name, email, password_hash, role (CUSTOMER/ADMIN)
- Documents: document_id, user_id, file_name, file_type, file_size, s3_bucket, s3_key, status (PENDING/PROCESSING/COMPLETED/FAILED), error_message, retry_count, textract_job_id
- document_results: document_id, extracted_text, extraction_metadata (JSONB), created_at

## Docker Compose

```powershell
# Start all services
docker-compose up -d

# Stop services
docker-compose down

# View logs
docker-compose logs -f postgres
```

## AWS Deployment

See `DEPLOYMENT.md` for complete AWS infrastructure setup:

1. **S3 Bucket**: document-processing-bucket with encryption and Block Public Access
2. **SQS Queues**: processing, completion, DLQ with 3-retry policy
3. **SNS Topic**: textract-completion-topic
4. **RDS PostgreSQL**: document_db instance
5. **EC2 Instances**: Java backend + worker processes
6. **IAM Policies**: Least-privilege for all AWS service access
6. **CloudWatch**: Monitoring and alerting setup

## Common Issues & Fixes

1. **"Cannot find PostgreSQL server"**
   - Ensure PostgreSQL is running
   - Check connection string in application.yml
   - Verify port 5432 is accessible

2. **"JWT validation failed"**
   - Ensure JWT_SECRET matches between application and your token generator
   - Check token format: `Bearer <token>`
   - Verify token hasn't expired

3. **"S3 Access Denied"**
   - Verify IAM role/permissions
   - Check bucket policy
   - Ensure S3 bucket name matches application.yml config

4. **"SQS message processing failed"**
   - Verify queue URLs in application.yml
   - Check worker is running
   - Monitor DLQ for failed messages

5. **"CORS policy blocks frontend"**
   - Update CORS allowed-origins in application.yml
   - Match frontend development server port

## Development Workflow

1. **Make code changes** in the appropriate directories
2. **Build backend**: `cd backend && mvn clean package -DskipTests`
3. **Build frontend**: `cd frontend && npm run build`
4. **Restart services**: `docker-compose restart` or restart Java process
5. **Test endpoints**: Use curl or Postman as shown above
6. **Verify changes**: Check browser at http://localhost:5173 or http://localhost:8080

## What's Already Implemented

✅ Day 1: Spring Boot foundation, authentication, S3 upload, database schemas  
✅ Day 2: SQS workers, Textract integration (sync/async), SNS notifications  
✅ Day 3: React dashboards (customer + admin), file upload, document listing  

## What Needs Manual Setup

⚠️ **AWS Cloud Resources**: Create S3, SQS, SNS, RDS in your AWS account  
⚠️ **Database Initialization**: Run `database/schema.sql` against your PostgreSQL instance  
⚠️ **Admin User**: Create admin user via registration or direct SQL insert  
⚠️ **S3 Bucket**: Create bucket and configure encryption/block-public-access  
⚠️ **SQS Queues**: Create queues and configure DLQ redrive policy  
⚠️ **Textract Access**: Ensure your AWS account has Textract service quotas enabled  

## Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

## License

This project is for internal use - Document Processing System MVP.