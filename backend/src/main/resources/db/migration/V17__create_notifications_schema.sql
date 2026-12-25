CREATE TABLE notifications (
    id UUID NOT NULL,
    academy_id UUID NOT NULL,
    recipient_user_id UUID NOT NULL,
    type VARCHAR(40) NOT NULL,
    reference_type VARCHAR(40),
    reference_id UUID,
    title VARCHAR(140) NOT NULL,
    message VARCHAR(500) NOT NULL,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_notifications PRIMARY KEY (id),
    CONSTRAINT fk_notifications_academy
        FOREIGN KEY (academy_id) REFERENCES academies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notifications_recipient_user
        FOREIGN KEY (recipient_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_notifications_type
        CHECK (type IN ('WORKOUT_PLAN_RELEASED', 'WORKOUT_PLAN_UPDATED')),
    CONSTRAINT chk_notifications_title_not_blank
        CHECK (char_length(btrim(title)) > 0),
    CONSTRAINT chk_notifications_message_not_blank
        CHECK (char_length(btrim(message)) > 0),
    CONSTRAINT chk_notifications_read_after_created
        CHECK (read_at IS NULL OR read_at >= created_at),
    CONSTRAINT chk_notifications_reference_pairing
        CHECK (
            (reference_type IS NULL AND reference_id IS NULL)
            OR (reference_type IS NOT NULL AND reference_id IS NOT NULL)
        )
);

CREATE INDEX idx_notifications_academy_recipient_created
    ON notifications (academy_id, recipient_user_id, created_at DESC, id DESC);

CREATE INDEX idx_notifications_academy_recipient_unread
    ON notifications (academy_id, recipient_user_id)
    WHERE read_at IS NULL;
