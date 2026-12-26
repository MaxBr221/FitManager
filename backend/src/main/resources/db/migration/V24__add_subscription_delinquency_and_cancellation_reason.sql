ALTER TABLE subscriptions
  ADD COLUMN past_due_since TIMESTAMPTZ,
  ADD COLUMN cancellation_reason VARCHAR(500);

UPDATE subscriptions
SET past_due_since = updated_at
WHERE status = 'PAST_DUE' AND past_due_since IS NULL;

ALTER TABLE subscriptions
  ADD CONSTRAINT chk_subscriptions_past_due_pair
    CHECK ((status = 'PAST_DUE') = (past_due_since IS NOT NULL)),
  ADD CONSTRAINT chk_subscriptions_cancellation_reason_only_cancelled
    CHECK (cancellation_reason IS NULL OR status = 'CANCELLED');

CREATE INDEX idx_subscriptions_status_past_due
  ON subscriptions (status, past_due_since);
