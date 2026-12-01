# Document Processing System

A scalable cloud-based document processing platform using AWS and Java Spring Boot.

## Overview

This system automates document handling by:
- Allowing customers to upload PDF and image documents
- Storing files securely in Amazon S3
- Automatically triggering processing via event-driven architecture
- Extracting text using Amazon Textract
- Maintaining processing status in PostgreSQL

## Features

### Customer Features
- User registration and authentication (JWT)
- Document upload (PDF, PNG, JPG)
- Processing status tracking
- Extracted text viewing
- Secure document download

### Administrator Features
- Dashboard with status filters
- Document search and filtering
- Failed document management
- Manual retry capability

## Architecture

```
Customer Frontend → Spring Boot API → S3 (Upload) → SQS (Queue) → Java Worker → Textract → PostgreSQL
                        ↓                                                       ↑
                    Presigned URL                                                      SNS
                        ↓                                                               |
                  API Endpoint ←——————————————— SQS Message ←——————————————— S3 Event
```

## Technology Stack

| Layer | Technology |
|-------|------------|
| Backend | Java 17, Spring Boot 3.x, Maven |
| Database | PostgreSQL (Amazon RDS) |
| Storage | Amazon S3 |
| Queue | Amazon SQS |
| OCR | Amazon Textract |
| Notifications | Amazon SNS |
| Monitoring | Amazon CloudWatch |
| Frontend | HTML5, CSS3, Bootstrap 5, JavaScript, React |

## Project Status

| Component | Status |
|-----------|--------|
| Day 1: Spring Boot foundation, authentication, S3 integration | ✅ Complete |
| Day 2: SQS workers, Textract integration, async processing | ✅ Complete |
| Day 3: Dashboard, frontend integration, testing | ✅ In Progress |

## Prerequisites

- Java 17 JDK
- Maven 3.9+
- PostgreSQL 16+
- AWS CLI configured with appropriate credentials
- Docker (for containerized deployment)

## Quick Start (Local Development)

### 1. Clone the repository
```bash
git clone <repository-url>
cd document-processing-system
```

### 2. Start PostgreSQL (using Docker)
```bash
docker-compose up -d postgres
```

### 3. Configure environment variables
```bash
export DB_HOST=localhost
export DB_NAME=document_db
export DB_USERNAME=postgres
export DB_PASSWORD=postgres_password

export JWT_SECRET=your-secret-key-here-at-least-256-characters-long
export AWS_REGION=us-east-1
export S3_BUCKET=document-processing-bucket-dev
```

### 4. Build and run the application
```bash
cd backend
mvn clean install
java -jar target/document-processing-system-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
```

### 5. Access the application
- API: http://localhost:8080
- Health: http://localhost:8080/api/v1/health

## API Endpoints

### Authentication
- `POST /api/v1/auth/register` - Register new user
- `POST /api/v1/auth/login` - Login
- `GET /api/v1/auth/me` - Get current user

### Documents
- `POST /api/v1/documents/upload-url` - Generate S3 upload URL
- `POST /api/v1/documents/{id}/confirm-upload` - Confirm upload completion
- `GET /api/v1/documents` - List user documents
- `GET /api/v1/documents/{id}` - Get document details
- `GET /api/v1/documents/{id}/status` - Get document status

### Admin (requires ADMIN role)
- `GET /api/v1/admin/dashboard` - Get dashboard statistics
- `GET /api/v1/admin/documents` - List all documents
- `GET /api/v1/admin/documents/failed` - List failed documents
- `POST /api/v1/admin/documents/{id}/retry` - Retry failed document

## AWS Deployment

See [DEPLOYMENT.md](DEPLOYMENT.md) for detailed AWS deployment instructions.

## Project Structure

```
document-processing-system/
├── backend/                 # Spring Boot backend application
│   ├── src/main/java/com/documentprocessor/
│   │   ├── config/         # Spring configuration
│   │   ├── controller/     # REST API controllers
│   │   ├── dto/            # Data Transfer Objects
│   │   ├── entity/         # JPA entities
│   │   ├── exception/      # Exception handling
│   │   ├── repository/     # JPA repositories
│   │   ├── security/       # JWT security
│   │   ├── service/        # Business logic
│   │   ├── worker/         # Background processors
│   │   └── DocumentProcessingApplication.java
│   └── pom.xml             # Maven dependencies
├── database/
│   └── schema.sql          # PostgreSQL schema
├── frontend/
│   ├── src/
│   │   ├── App.tsx         # Main dashboard component
│   │   └── index.html      # Entry point
│   └── package.json        # Node.js dependencies
├── docker-compose.yml      # Docker configuration
└── README.md
```

## Security

- Passwords hashed with BCrypt
- JWT-based authentication
- Role-based access control
- Private S3 buckets
- Presigned URLs for secure uploads/downloads
- IAM least-privilege policies
- No AWS credentials in code

## Database Schema

### Users Table
| Column | Type | Description |
|--------|------|-------------|
| id | BIGINT | Primary key |
| name | VARCHAR | User name |
| email | VARCHAR | Unique email |
| password_hash | VARCHAR | BCrypt hashed password |
| role | VARCHAR | CUSTOMER or ADMIN |

### Documents Table
| Column | Type | Description |
|--------|------|-------------|
| id | BIGINT | Primary key |
| document_id | VARCHAR | Unique document identifier |
| user_id | BIGINT | Foreign key to users |
| file_name | VARCHAR | Original filename |
| file_type | VARCHAR | MIME type |
| file_size | BIGINT | Size in bytes |
| s3_bucket | VARCHAR | S3 bucket name |
| s3_key | VARCHAR | S3 object key |
| status | VARCHAR | PENDING/PROCESSING/COMPLETED/FAILED |
| error_message | TEXT | Error details if failed |
| retry_count | INTEGER | Number of retry attempts |
| textract_job_id | VARCHAR | Textract job reference |

## Development Timeline

- **Day 1**: ✅ Foundation and Storage - Spring Boot project, PostgreSQL schemas, S3 integration, presigned URLs, authentication, document upload
- **Day 2**: ✅ Event-driven Processing - SQS queues, workers, Textract integration (sync/async), SNS handling, retry logic, status transitions
- **Day 3**: 🔄 Dashboard and Integration - Customer dashboard, document management, admin features, testing

## License

This project is for internal use.