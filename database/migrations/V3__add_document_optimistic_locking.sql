-- =============================================================================
-- Migration V3: Add optimistic locking version column to documents
-- =============================================================================

ALTER TABLE documents
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
