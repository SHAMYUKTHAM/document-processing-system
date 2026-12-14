-- =============================================================================
-- Migration V6: Add Phase 5 composite performance indexes for ownership,
-- filtering, and dashboard pagination queries.
-- =============================================================================

CREATE INDEX IF NOT EXISTS idx_documents_user_uploaded_at
    ON documents(user_id, uploaded_at DESC);

CREATE INDEX IF NOT EXISTS idx_documents_user_status_uploaded_at
    ON documents(user_id, status, uploaded_at DESC);

CREATE INDEX IF NOT EXISTS idx_documents_status_uploaded_at
    ON documents(status, uploaded_at DESC);

CREATE INDEX IF NOT EXISTS idx_documents_detected_type_uploaded_at
    ON documents(detected_document_type, uploaded_at DESC);
