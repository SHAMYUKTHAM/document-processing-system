-- =============================================================================
-- Migration V2: Add multi-document classification metadata columns
-- Non-destructive upgrade from Option C (generic OCR) to Phase 1 multi-document
-- Preserves all existing rows with safe backward-compatible defaults.
-- =============================================================================

ALTER TABLE documents
    ADD COLUMN IF NOT EXISTS requested_document_type VARCHAR(50) NOT NULL DEFAULT 'AUTO',
    ADD COLUMN IF NOT EXISTS detected_document_type VARCHAR(50),
    ADD COLUMN IF NOT EXISTS classification_confidence DOUBLE PRECISION;

CREATE INDEX IF NOT EXISTS idx_documents_detected_document_type
    ON documents(detected_document_type);

ALTER TABLE document_results
    ADD COLUMN IF NOT EXISTS document_type VARCHAR(50) NOT NULL DEFAULT 'OTHER',
    ADD COLUMN IF NOT EXISTS schema_version VARCHAR(20) DEFAULT '1.0';
