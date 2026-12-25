ALTER TABLE notifications
    ADD CONSTRAINT uq_notifications_id_academy_recipient
    UNIQUE (id, academy_id, recipient_user_id);

ALTER TABLE notification_email_outbox
    DROP CONSTRAINT fk_notif_email_outbox_notification;

ALTER TABLE notification_email_outbox
    ADD CONSTRAINT fk_notif_email_outbox_notification_scope
    FOREIGN KEY (notification_id, academy_id, recipient_user_id)
    REFERENCES notifications (id, academy_id, recipient_user_id)
    ON DELETE RESTRICT;
