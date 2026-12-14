-- =============================================================================
-- Document Processing System
-- PostgreSQL Database Schema (Version 1.0)
-- =============================================================================
-- Based on Master Specification requirements for document processing system
-- =============================================================================

-- Enable required extensions
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- -----------------------------------------------------------------------------
-- TABLE 1: users
-- Stores customer and administrator information
-- -----------------------------------------------------------------------------
CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL DEFAULT 'CUSTOMER',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Create index on email for faster lookups
CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_role ON users(role);

-- -----------------------------------------------------------------------------
-- TABLE 2: documents
-- Maintains document metadata and processing status
-- -----------------------------------------------------------------------------
CREATE TABLE documents (
    id BIGSERIAL PRIMARY KEY,
    document_id VARCHAR(100) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    file_name VARCHAR(255) NOT NULL,
    file_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    s3_bucket VARCHAR(255) NOT NULL,
    s3_key VARCHAR(512) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    error_message TEXT,
    retry_count INTEGER NOT NULL DEFAULT 0,
    processing_attempts INTEGER NOT NULL DEFAULT 0,
    last_processing_attempt_at TIMESTAMP WITH TIME ZONE,
    next_retry_at TIMESTAMP WITH TIME ZONE,
    dlq_moved BOOLEAN NOT NULL DEFAULT FALSE,
    textract_job_id VARCHAR(255),
    requested_document_type VARCHAR(50) NOT NULL DEFAULT 'AUTO',
    detected_document_type VARCHAR(50),
    classification_confidence DOUBLE PRECISION,
    version BIGINT NOT NULL DEFAULT 0,
    uploaded_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Create required indexes
CREATE INDEX idx_documents_document_id ON documents(document_id);
CREATE INDEX idx_documents_user_id ON documents(user_id);
CREATE INDEX idx_documents_status ON documents(status);
CREATE INDEX idx_documents_uploaded_at ON documents(uploaded_at DESC);
CREATE INDEX idx_documents_file_type ON documents(file_type);
CREATE INDEX idx_documents_retry_count ON documents(retry_count);
CREATE INDEX idx_documents_textract_job_id ON documents(textract_job_id);
CREATE INDEX idx_documents_detected_document_type ON documents(detected_document_type);
CREATE INDEX idx_documents_s3_key ON documents(s3_key);
CREATE INDEX idx_documents_retry_schedule ON documents(status, dlq_moved, next_retry_at);
CREATE INDEX idx_documents_user_uploaded_at ON documents(user_id, uploaded_at DESC);
CREATE INDEX idx_documents_user_status_uploaded_at ON documents(user_id, status, uploaded_at DESC);
CREATE INDEX idx_documents_status_uploaded_at ON documents(status, uploaded_at DESC);
CREATE INDEX idx_documents_detected_type_uploaded_at ON documents(detected_document_type, uploaded_at DESC);

-- -----------------------------------------------------------------------------
-- TABLE 3: document_results
-- Stores extracted text and metadata from document processing
-- -----------------------------------------------------------------------------
CREATE TABLE document_results (
    id BIGSERIAL PRIMARY KEY,
    document_id BIGINT NOT NULL UNIQUE REFERENCES documents(id) ON DELETE CASCADE,
    extracted_text TEXT NOT NULL,
    extraction_metadata JSONB DEFAULT '{}'::jsonb,
    document_type VARCHAR(50) NOT NULL DEFAULT 'OTHER',
    schema_version VARCHAR(20) DEFAULT '1.0',
    extraction_status VARCHAR(30),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Create index for faster lookups
CREATE INDEX idx_document_results_document_id ON document_results(document_id);
CREATE INDEX idx_document_results_created_at ON document_results(created_at DESC);

-- -----------------------------------------------------------------------------
-- TRIGGERS FOR AUTOMATIC TIMESTAMP UPDATES
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ language 'plpgsql';

CREATE TRIGGER update_users_updated_at BEFORE UPDATE
    ON users FOR EACH ROW EXECUTE PROCEDURE update_updated_at_column();

CREATE TRIGGER update_documents_updated_at BEFORE UPDATE
    ON documents FOR EACH ROW EXECUTE PROCEDURE update_updated_at_column();