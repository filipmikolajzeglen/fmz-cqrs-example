CREATE TABLE IF NOT EXISTS video_creation_log (
    video_id BIGINT NOT NULL,
    message_id UUID NOT NULL,
    correlation_id UUID,
    causation_id UUID,
    logged_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
