CREATE TABLE notification_email_outbox (
    id UUID NOT NULL,
    notification_id UUID NOT NULL,
    academy_id UUID NOT NULL,
    recipient_user_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL,
    locked_at TIMESTAMPTZ,
    sent_at TIMESTAMPTZ,
    last_error_code VARCHAR(80),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_notification_email_outbox PRIMARY KEY (id),
    CONSTRAINT uq_notification_email_outbox_notification UNIQUE (notification_id),
    CONSTRAINT fk_notif_email_outbox_notification
        FOREIGN KEY (notification_id) REFERENCES notifications (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notif_email_outbox_academy
        FOREIGN KEY (academy_id) REFERENCES academies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notif_email_outbox_recipient_user
        FOREIGN KEY (recipient_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_notif_email_outbox_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'FAILED', 'SKIPPED')),
    CONSTRAINT chk_notif_email_outbox_attempt_count
        CHECK (attempt_count >= 0),
    CONSTRAINT chk_notif_email_outbox_sent_at_pairing
        CHECK ((status = 'SENT') = (sent_at IS NOT NULL)),
    CONSTRAINT chk_notif_email_outbox_locked_at_pairing
        CHECK ((status = 'PROCESSING') = (locked_at IS NOT NULL)),
    CONSTRAINT chk_notif_email_outbox_updated_after_created
        CHECK (updated_at >= created_at)
);

CREATE INDEX idx_notif_email_outbox_due
    ON notification_email_outbox (next_attempt_at ASC, created_at ASC, id ASC)
    WHERE status = 'PENDING';

CREATE INDEX idx_notif_email_outbox_processing
    ON notification_email_outbox (locked_at ASC, id ASC)
    WHERE status = 'PROCESSING';
