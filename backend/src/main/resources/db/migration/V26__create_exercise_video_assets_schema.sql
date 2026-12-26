CREATE TABLE exercise_video_assets (
    id UUID PRIMARY KEY,
    exercise_id UUID NOT NULL REFERENCES exercises (id) ON DELETE RESTRICT,
    academy_id UUID REFERENCES academies (id) ON DELETE RESTRICT,
    provider VARCHAR(20) NOT NULL,
    external_video_id VARCHAR(64) NOT NULL,
    embed_url VARCHAR(500) NOT NULL,
    title VARCHAR(120),
    duration_seconds INTEGER,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by_user_id UUID REFERENCES users (id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_eva_provider
        CHECK (provider IN ('YOUTUBE', 'VIMEO')),
    CONSTRAINT chk_eva_external_video_id_not_blank
        CHECK (btrim(external_video_id) <> ''),
    CONSTRAINT chk_eva_embed_url_https
        CHECK (embed_url LIKE 'https://%'),
    CONSTRAINT chk_eva_title_not_blank
        CHECK (title IS NULL OR btrim(title) <> ''),
    CONSTRAINT chk_eva_duration_range
        CHECK (duration_seconds IS NULL OR (duration_seconds BETWEEN 1 AND 3600)),
    CONSTRAINT chk_eva_primary_only_active
        CHECK (NOT is_primary OR active),
    CONSTRAINT chk_eva_updated_after_created
        CHECK (updated_at >= created_at)
);

CREATE UNIQUE INDEX uq_exercise_video_assets_primary
    ON exercise_video_assets (exercise_id)
    WHERE is_primary = TRUE AND active = TRUE;

CREATE UNIQUE INDEX uq_exercise_video_assets_active_provider_video
    ON exercise_video_assets (exercise_id, provider, external_video_id)
    WHERE active = TRUE;

CREATE INDEX idx_exercise_video_assets_exercise_order
    ON exercise_video_assets (exercise_id, active DESC, is_primary DESC, created_at DESC, id DESC);
