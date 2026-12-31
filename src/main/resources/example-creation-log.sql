CREATE TABLE IF NOT EXISTS example_creation_log (
    entity_id BIGINT NOT NULL,
    logged_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Keep rows written by previous versions of the example.
ALTER TABLE example_creation_log ADD COLUMN IF NOT EXISTS message_id UUID;
ALTER TABLE example_creation_log ADD COLUMN IF NOT EXISTS correlation_id UUID;
ALTER TABLE example_creation_log ADD COLUMN IF NOT EXISTS causation_id UUID;
