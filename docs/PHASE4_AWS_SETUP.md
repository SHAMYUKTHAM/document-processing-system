# DocFlow Phase 4 — Complete AWS Event-Driven Setup Guide

> **Security Notice:** Replace all placeholders (`<AWS_ACCOUNT_ID>`, `<AWS_REGION>`, `<BUCKET_NAME>`, `<ENV>`) with your own AWS environment values. Never commit real access keys, secret keys, account IDs, or passwords into source control. Prefer IAM Roles (EC2 Instance Profile / ECS Task Role) over static IAM user keys in production.

---

## Architecture Overview

```text
Customer Browser
   │  1. POST /api/v1/documents/upload-url (authenticated JWT)
   ▼
Spring Boot API ──▶ Presigned S3 PUT URL (15 min expiry, strict MIME/size)
   │
   ▼  2. Direct HTTPS PUT to S3 (encrypted SSE-S3 / KMS)
Amazon S3 Bucket (documents/*)
   │  3. S3 Event Notification (s3:ObjectCreated:*)
   ▼
SQS Upload Queue (docflow-upload-queue-<ENV>) ──(after maxReceiveCount=3)──▶ SQS Upload DLQ
   │
   ▼  4. DocumentProcessingWorker validates metadata + signature, claims DB row
   ├── Image (PNG/JPEG) ──▶ Textract DetectDocumentText (sync) ──▶ Classify & Extract ──▶ DB COMPLETED
   └── PDF              ──▶ Textract StartDocumentTextDetection (NotificationChannel)
                                  │
                                  ▼  5. Completion JSON published to SNS
                            Amazon SNS Topic (docflow-textract-completion-<ENV>)
                                  │
                                  ▼  6. Raw/SNS Message Delivery
                            SQS Completion Queue (docflow-completion-queue-<ENV>) ──(after 3)──▶ SQS Completion DLQ
                                  │
                                  ▼  7. TextractResultHandler (GetDocumentTextDetection w/ NextToken pagination)
                            Phase 2 Classification + Phase 3 Extraction ──▶ DB COMPLETED
```

---

## Step-by-Step AWS Setup Checklist

### 1. Create the S3 Bucket & Encryption
- **Bucket name:** `docflow-documents-<ENV>-<AWS_ACCOUNT_ID>`
- **Region:** `<AWS_REGION>` (must match SQS, SNS, and Textract region!)
- **Block Public Access:** Enable **Block all public access**.
- **Default Encryption:** Enable **SSE-S3 (AES256)** or **SSE-KMS** (`aws/s3` or customer-managed CMK).
- **Versioning:** Recommended (`Enabled`) for audit recovery.

### 2. Configure S3 CORS Policy for Direct Browser Uploads
Apply on the S3 bucket so browser clients can PUT presigned uploads directly:
```json
[
  {
    "AllowedHeaders": ["*"],
    "AllowedMethods": ["PUT", "GET", "HEAD"],
    "AllowedOrigins": [
      "https://app.docflow.example.com",
      "http://localhost:5173"
    ],
    "ExposeHeaders": ["ETag"],
    "MaxAgeSeconds": 3000
  }
]
```

### 3. Create the Upload Dead-Letter Queue (Upload DLQ)
- **Type:** Standard SQS Queue
- **Name:** `docflow-upload-dlq-<ENV>`
- **Message Retention Period:** `1209600` seconds (14 days)
- **Encryption:** SQS-managed SSE (SSE-SQS) or KMS

### 4. Create the Textract Completion Dead-Letter Queue (Completion DLQ)
- **Type:** Standard SQS Queue
- **Name:** `docflow-completion-dlq-<ENV>`
- **Message Retention Period:** `1209600` seconds (14 days)

### 5. Create the Upload SQS Queue with Redrive Policy
- **Type:** Standard SQS Queue
- **Name:** `docflow-upload-queue-<ENV>`
- **Visibility Timeout:** `120` seconds (greater than worker validation + Textract call time)
- **Receive Message Wait Time (Long Polling):** `20` seconds
- **Message Retention:** `345600` seconds (4 days)
- **Redrive Policy:** Target `docflow-upload-dlq-<ENV>`, `maxReceiveCount: 3`

### 6. Create the Textract Completion SQS Queue with Redrive Policy
- **Type:** Standard SQS Queue
- **Name:** `docflow-completion-queue-<ENV>`
- **Visibility Timeout:** `120` seconds
- **Receive Message Wait Time (Long Polling):** `20` seconds
- **Redrive Policy:** Target `docflow-completion-dlq-<ENV>`, `maxReceiveCount: 3`

### 7. Allow Amazon S3 to Publish to the Upload SQS Queue
Attach queue policy on `docflow-upload-queue-<ENV>`:
```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "AllowS3ObjectCreatedToSendMessage",
      "Effect": "Allow",
      "Principal": { "Service": "s3.amazonaws.com" },
      "Action": "sqs:SendMessage",
      "Resource": "arn:aws:sqs:<AWS_REGION>:<AWS_ACCOUNT_ID>:docflow-upload-queue-<ENV>",
      "Condition": {
        "ArnLike": {
          "aws:SourceArn": "arn:aws:s3:::<BUCKET_NAME>"
        },
        "StringEquals": {
          "aws:SourceAccount": "<AWS_ACCOUNT_ID>"
        }
      }
    }
  ]
}
```

### 8. Configure S3 Event Notification → Upload SQS Queue
In **S3 Bucket → Properties → Event notifications**:
- **Name:** `docflow-object-created-trigger`
- **Prefix:** `documents/` (matches `S3Service` key format `documents/<docId>/<uuid>_<filename>`)
- **Event types:** All object create events (`s3:ObjectCreated:*`)
- **Destination:** `docflow-upload-queue-<ENV>`

### 9. Create the SNS Topic for Textract Notifications
- **Type:** Standard SNS Topic (**Note:** Amazon Textract requires Standard SNS, not FIFO!)
- **Name:** `docflow-textract-completion-<ENV>`
- **Encryption:** Enable AWS KMS (`alias/aws/sns` or CMK).

### 10. Create the IAM Role for Amazon Textract (`TextractNotificationRole`)
Amazon Textract assumes this role (`AWS_TEXTRACT_NOTIFICATION_ROLE_ARN`) to publish completion notifications to SNS.

**Trust Policy:**
```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Principal": { "Service": "textract.amazonaws.com" },
      "Action": "sts:AssumeRole",
      "Condition": {
        "StringEquals": { "aws:SourceAccount": "<AWS_ACCOUNT_ID>" }
      }
    }
  ]
}
```

**Permissions Policy:**
```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "AllowPublishToTextractCompletionTopic",
      "Effect": "Allow",
      "Action": "sns:Publish",
      "Resource": "arn:aws:sns:<AWS_REGION>:<AWS_ACCOUNT_ID>:docflow-textract-completion-<ENV>"
    }
  ]
}
```

### 11. Allow SNS Topic to Deliver to Textract Completion SQS Queue
Attach queue policy on `docflow-completion-queue-<ENV>`:
```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "AllowSNSTopicToSendMessage",
      "Effect": "Allow",
      "Principal": { "Service": "sns.amazonaws.com" },
      "Action": "sqs:SendMessage",
      "Resource": "arn:aws:sqs:<AWS_REGION>:<AWS_ACCOUNT_ID>:docflow-completion-queue-<ENV>",
      "Condition": {
        "ArnEquals": {
          "aws:SourceArn": "arn:aws:sns:<AWS_REGION>:<AWS_ACCOUNT_ID>:docflow-textract-completion-<ENV>"
        }
      }
    }
  ]
}
```

### 12. Subscribe the Completion Queue to the SNS Topic
- **Protocol:** Amazon SQS
- **Endpoint:** `arn:aws:sqs:<AWS_REGION>:<AWS_ACCOUNT_ID>:docflow-completion-queue-<ENV>`
- **Raw message delivery:** Supported either **enabled** (direct `TextractNotification` JSON) or **disabled** (standard SNS envelope with `"Message"` string). `TextractResultHandler` supports both.

### 13. Least-Privilege IAM Policy for Spring Boot Backend (`DocFlowBackendRole`)
Attach this policy to the EC2 Instance Profile / ECS Task Role (or local dev IAM role):
```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "S3DocumentStorageAccess",
      "Effect": "Allow",
      "Action": [
        "s3:PutObject",
        "s3:GetObject",
        "s3:DeleteObject",
        "s3:HeadObject"
      ],
      "Resource": "arn:aws:s3:::<BUCKET_NAME>/documents/*"
    },
    {
      "Sid": "S3BucketHeadAndList",
      "Effect": "Allow",
      "Action": [
        "s3:ListBucket",
        "s3:GetBucketLocation"
      ],
      "Resource": "arn:aws:s3:::<BUCKET_NAME>"
    },
    {
      "Sid": "TextractOcrExecution",
      "Effect": "Allow",
      "Action": [
        "textract:DetectDocumentText",
        "textract:StartDocumentTextDetection",
        "textract:GetDocumentTextDetection"
      ],
      "Resource": "*"
    },
    {
      "Sid": "PassTextractNotificationRole",
      "Effect": "Allow",
      "Action": "iam:PassRole",
      "Resource": "arn:aws:iam::<AWS_ACCOUNT_ID>:role/<TEXTRACT_NOTIFICATION_ROLE_NAME>",
      "Condition": {
        "StringEquals": {
          "iam:PassedToService": "textract.amazonaws.com"
        }
      }
    },
    {
      "Sid": "SqsQueuesAndDlqs",
      "Effect": "Allow",
      "Action": [
        "sqs:SendMessage",
        "sqs:ReceiveMessage",
        "sqs:DeleteMessage",
        "sqs:GetQueueAttributes",
        "sqs:ChangeMessageVisibility"
      ],
      "Resource": [
        "arn:aws:sqs:<AWS_REGION>:<AWS_ACCOUNT_ID>:docflow-upload-queue-<ENV>",
        "arn:aws:sqs:<AWS_REGION>:<AWS_ACCOUNT_ID>:docflow-upload-dlq-<ENV>",
        "arn:aws:sqs:<AWS_REGION>:<AWS_ACCOUNT_ID>:docflow-completion-queue-<ENV>",
        "arn:aws:sqs:<AWS_REGION>:<AWS_ACCOUNT_ID>:docflow-completion-dlq-<ENV>"
      ]
    }
  ]
}
```

### 14. Required Spring Boot Production Environment Variables
```bash
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:postgresql://<RDS_ENDPOINT>:5432/document_processing?sslmode=require
DB_USERNAME=<DB_USER>
DB_PASSWORD=<DB_PASSWORD>
JWT_SECRET=<STRONG_256_BIT_OR_LONGER_SECRET>
CORS_ALLOWED_ORIGINS=https://app.docflow.example.com

AWS_REGION=<AWS_REGION>
AWS_S3_BUCKET=<BUCKET_NAME>
AWS_SQS_UPLOAD_QUEUE_URL=https://sqs.<AWS_REGION>.amazonaws.com/<AWS_ACCOUNT_ID>/docflow-upload-queue-<ENV>
AWS_SQS_UPLOAD_DLQ_URL=https://sqs.<AWS_REGION>.amazonaws.com/<AWS_ACCOUNT_ID>/docflow-upload-dlq-<ENV>
AWS_SQS_TEXTRACT_COMPLETION_QUEUE_URL=https://sqs.<AWS_REGION>.amazonaws.com/<AWS_ACCOUNT_ID>/docflow-completion-queue-<ENV>
AWS_SQS_TEXTRACT_COMPLETION_DLQ_URL=https://sqs.<AWS_REGION>.amazonaws.com/<AWS_ACCOUNT_ID>/docflow-completion-dlq-<ENV>
AWS_SNS_TEXTRACT_TOPIC_ARN=arn:aws:sns:<AWS_REGION>:<AWS_ACCOUNT_ID>:docflow-textract-completion-<ENV>
AWS_TEXTRACT_NOTIFICATION_ROLE_ARN=arn:aws:iam::<AWS_ACCOUNT_ID>:role/<TEXTRACT_NOTIFICATION_ROLE_NAME>
```

### 15. CloudWatch Alarms (Recommended Production Minimums)
1. **Upload DLQ Depth (`ApproximateNumberOfMessagesVisible >= 1` for 1 period):** Trigger SNS/Ops alert immediately when any upload permanently fails queue redelivery.
2. **Completion DLQ Depth (`ApproximateNumberOfMessagesVisible >= 1`):** Alert on Textract completion handling failures.
3. **Upload Queue Age (`ApproximateAgeOfOldestMessage > 300` seconds):** Detect stalled workers or insufficient concurrency.
4. **Application Structured Metric Log Filter:** Create CloudWatch Logs Metric Filters matching `[METRIC] event=document_failure`, `[METRIC] event=dlq_message`, and `event=textract_job_failed`.
