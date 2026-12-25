ALTER TABLE notifications DROP CONSTRAINT chk_notifications_type;

ALTER TABLE notifications
    ADD CONSTRAINT chk_notifications_type
    CHECK (type IN ('WORKOUT_PLAN_RELEASED', 'WORKOUT_PLAN_UPDATED', 'REMINDER'));

CREATE TABLE reminders (
    id UUID NOT NULL,
    academy_id UUID NOT NULL,
    user_id UUID NOT NULL,
    title VARCHAR(100) NOT NULL,
    message VARCHAR(280) NOT NULL,
    days_of_week_mask SMALLINT NOT NULL,
    time_of_day TIME NOT NULL,
    timezone VARCHAR(64) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    send_email BOOLEAN NOT NULL DEFAULT FALSE,
    next_trigger_at TIMESTAMPTZ,
    last_triggered_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_reminders PRIMARY KEY (id),
    CONSTRAINT fk_reminders_academy
        FOREIGN KEY (academy_id) REFERENCES academies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reminders_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_reminders_title_not_blank
        CHECK (char_length(btrim(title)) > 0),
    CONSTRAINT chk_reminders_message_not_blank
        CHECK (char_length(btrim(message)) > 0),
    CONSTRAINT chk_reminders_days_mask
        CHECK (days_of_week_mask >= 1 AND days_of_week_mask <= 127),
    CONSTRAINT chk_reminders_timezone_not_blank
        CHECK (char_length(btrim(timezone)) > 0),
    CONSTRAINT chk_reminders_enabled_next_trigger
        CHECK ((enabled = TRUE AND next_trigger_at IS NOT NULL)
            OR (enabled = FALSE AND next_trigger_at IS NULL)),
    CONSTRAINT chk_reminders_updated_after_created
        CHECK (updated_at >= created_at)
);

CREATE INDEX idx_reminders_due
    ON reminders (next_trigger_at ASC, id ASC)
    WHERE enabled = TRUE;

CREATE INDEX idx_reminders_academy_user_created
    ON reminders (academy_id, user_id, created_at DESC, id DESC);
