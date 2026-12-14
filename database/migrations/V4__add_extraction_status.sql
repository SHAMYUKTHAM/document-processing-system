-- =============================================================================
-- Migration V4: Add structured extraction_status column to document_results
-- Preserves all existing rows and JSONB extraction_metadata payloads.
-- =============================================================================

ALTER TABLE document_results
    ADD COLUMN IF NOT EXISTS extraction_status VARCHAR(30);
