# Deployment Guide

## AWS Infrastructure Setup

### 1. Create S3 Bucket

```bash
aws s3api create-bucket \
    --bucket document-processing-bucket \
    --region us-east-1 \
    --create-bucket-configuration LocationConstraint=us-east-1

# Enable Block Public Access
aws s3api put-public-access-block \
    --bucket document-processing-bucket \
    --public-access-block-configuration BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true
```

### 2. Create SQS Queues

```bash
# Main processing queue
aws sqs create-queue --queue-name document-processing-queue

# Completion queue for async Textract
aws sqs create-queue --queue-name document-completion-queue

# Dead-letter queue for failed processing
aws sqs create-queue --queue-name document-processing-dlq

# Get queue URLs
PROCESSING_QUEUE_URL=$(aws sqs get-queue-url --queue-name document-processing-queue --query QueueUrl --output text)
COMPLETION_QUEUE_URL=$(aws sqs get-queue-url --queue-name document-completion-queue --query QueueUrl --output text)
DLQ_URL=$(aws sqs get-queue-url --queue-name document-processing-dlq --query QueueUrl --output text)
```

### 3. Configure DLQ Redrive Policy

```bash
aws sqs set-queue-attributes \
    --queue-url $PROCESSING_QUEUE_URL \
    --attributes file://dlq-policy.json
```

Create `dlq-policy.json`:
```json
{
    "redrivePolicy": "{\"maxReceiveCount\":\"3\",\"deadLetterTargetArn\":\"arn:aws:sqs:us-east-1:YOUR_ACCOUNT_ID:document-processing-dlq\"}"
}
```

### 4. Create SNS Topic

```bash
aws sns create-topic --name textract-completion-topic

# Get topic ARN
TOPIC_ARN=$(aws sns list-topics --query "Topics[?contains(TopicArn, 'textract-completion-topic')].TopicArn" --output text)
```

### 5. Subscribe SNS to Completion Queue

```bash
aws sns subscribe \
    --topic-arn $TOPIC_ARN \
    --protocol sqs \
    --endpoint-arn arn:aws:sqs:us-east-1:YOUR_ACCOUNT_ID:document-completion-queue
```

### 6. Configure S3 Event Notifications

```bash
aws s3api put-bucket-notification-configuration \
    --bucket document-processing-bucket \
    --notification-configuration file://s3-notifications.json
```

Create `s3-notifications.json`:
```json
{
    "QueueConfigurations": [
        {
            "Id": "DocumentProcessingNotification",
            "QueueArn": "arn:aws:sqs:us-east-1:YOUR_ACCOUNT_ID:document-processing-queue",
            "Events": ["s3:ObjectCreated:*"],
            "Filter": {
                "Key": {
                    "FilterRules": [
                        {"Name": "prefix", "Value": "uploads/"},
                        {"Name": "suffix", "Value": ".pdf"},
                        {"Name": "suffix", "Value": ".png"},
                        {"Name": "suffix", "Value": ".jpg"},
                        {"Name": "suffix", "Value": ".jpeg"}
                    ]
                }
            }
        }
    ]
}
```

### 7. Create IAM Role for EC2

Create `iam-policy.json`:
```json
{
    "Version": "2012-10-17",
    "Statement": [
        {
            "Effect": "Allow",
            "Action": [
                "s3:GetObject",
                "s3:PutObject",
                "s3:DeleteObject",
                "s3:ListBucket"
            ],
            "Resource": [
                "arn:aws:s3:::document-processing-bucket/*",
                "arn:aws:s3:::document-processing-bucket"
            ]
        },
        {
            "Effect": "Allow",
            "Action": [
                "sqs:SendMessage",
                "sqs:ReceiveMessage",
                "sqs:DeleteMessage",
                "sqs:GetQueueAttributes"
            ],
            "Resource": [
                "arn:aws:sqs:us-east-1:YOUR_ACCOUNT_ID:document-processing-queue",
                "arn:aws:sqs:us-east-1:YOUR_ACCOUNT_ID:document-completion-queue",
                "arn:aws:sqs:us-east-1:YOUR_ACCOUNT_ID:document-processing-dlq"
            ]
        },
        {
            "Effect": "Allow",
            "Action": [
                "textract:StartDocumentTextDetection",
                "textract:GetDocumentTextDetection"
            ],
            "Resource": "*"
        },
        {
            "Effect": "Allow",
            "Action": [
                "sns:Receive",
                "sqs:Unsubscribe"
            ],
            "Resource": [
                "arn:aws:sns:us-east-1:YOUR_ACCOUNT_ID:textract-completion-topic"
            ]
        }
    ]
}
```

```bash
aws iam create-policy \
    --policy-name DocumentProcessingPolicy \
    --policy-document file://iam-policy.json

aws iam attach-role-policy \
    --role-name YourEC2Role \
    --policy-arn arn:aws:iam::YOUR_ACCOUNT_ID:policy/DocumentProcessingPolicy
```

## Application Deployment

### 1. Build the Application

```bash
cd backend
mvn clean package -DskipTests
```

### 2. Create RDS PostgreSQL Instance

```bash
aws rds create-db-instance \
    --db-instance-identifier document-processing-db \
    --db-instance-class db.t3.micro \
    --engine postgres \
    --engine-version 16 \
    --master-username postgres \
    --master-user-password your-password \
    --allocated-storage 20 \
    --backup-retention-period 7 \
    --storage-encrypted \
    --storage-type gp2
```

### 3. Launch EC2 Instance

```bash
# Create EC2 instance with IAM role
aws ec2 run-instances \
    --image-id ami-0abcdef1234567890 \
    --count 1 \
    --instance-type t3.medium \
    --key-name your-key-pair \
    --security-group-ids sg-xxxxxxxxx \
    --subnet-id subnet-xxxxxxxx \
    --iam-instance-profile Name=DocumentProcessingEC2Role \
    --user-data file://user-data.sh
```

Create `user-data.sh`:
```bash
#!/bin/bash
yum update -y
amazon-linux-extras enable java11
yum install docker -y
service docker start
docker run -d \
  -p 8080:8080 \
  -e DB_HOST=document-processing-db.cluster-xyz.us-east-1.rds.amazonaws.com \
  -e DB_NAME=document_db \
  -e DB_USERNAME=postgres \
  -e DB_PASSWORD=your-password \
  -e JWT_SECRET=your-256-char-secret-key-here \
  -e AWS_REGION=us-east-1 \
  -e S3_BUCKET=document-processing-bucket \
  -e SQS_PROCESSING_URL=https://sqs.us-east-1.amazonaws.com/YOUR_ACCOUNT/document-processing-queue \
  -v /var/run/docker.sock:/var/run/docker.sock \
  your-account/document-processing-system:latest
```

### 4. Container Deployment (Alternative)

Create `Dockerfile`:
```dockerfile
FROM openjdk:17-jdk-slim

WORKDIR /app

COPY target/document-processing-system-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar", "--spring.profiles.active=prod"]
```

Build and push:
```bash
docker build -t document-processing-system:latest .
docker tag document-processing-system:latest YOUR_ACCOUNT/document-processing-system:latest
docker push YOUR_ACCOUNT/document-processing-system:latest
```

### 5. Environment Variables

Required environment variables:

| Variable | Description |
|----------|-------------|
| DB_HOST | RDS endpoint |
| DB_NAME | Database name |
| DB_USERNAME | Database username |
| DB_PASSWORD | Database password |
| JWT_SECRET | Secret for JWT signing (min 256 chars) |
| AWS_REGION | AWS region |
| S3_BUCKET | S3 bucket name |
| SQS_PROCESSING_URL | Processing queue URL |
| SQS_COMPLETION_URL | Completion queue URL |
| SNS_TOPIC_ARN | Textract completion topic ARN |

## Post-deployment Steps

### 1. Initialize Database

```bash
# Run schema migrations or execute schema.sql
psql -h YOUR_RDS_ENDPOINT -U postgres -d document_db -f database/schema.sql
```

### 2. Create Admin User

Use the registration endpoint or insert directly:
```sql
INSERT INTO users (name, email, password_hash, role) 
VALUES ('Admin User', 'admin@example.com', '$2a$12$your-hashed-password', 'ADMIN');
```

### 3. Verify Services

```bash
# Check health
curl http://localhost:8080/api/v1/health

# Verify SQS connectivity
aws sqs get-queue-attributes --queue-url $PROCESSING_QUEUE_URL --attribute-names All
```

### 4. Set Up CloudWatch Monitoring

Create CloudWatch dashboards for:
- SQS queue depth
- DLQ message count
- Processing metrics
- Error rates

## Scaling Configuration

### Auto Scaling (EC2)
Configure auto scaling group based on:
- SQS queue depth
- CPU utilization
- Custom CloudWatch alarms

### Worker Scaling
Deploy additional worker instances as needed for high document volume.

## Troubleshooting

### Common Issues

1. **S3 Access Denied**
   - Verify IAM role attached to EC2
   - Check S3 bucket policy

2. **Textract Failures**
   - Verify file size limits (<15GB for documents, <9GB for images)
   - Check Textract service quotas

3. **SQS Message Processing Delays**
   - Check visibility timeout settings
   - Monitor DLQ for failures

4. **Database Connection Issues**
   - Verify security group allows inbound from EC2
   - Check authentication credentials

## Monitoring and Logging

- Backend logs to stdout (captured by CloudWatch)
- Track processing duration in metrics
- Monitor SQS queue depth
- Set alarms for DLQ message count