CREATE TABLE administrative_audit_events (
  id UUID PRIMARY KEY,
  occurred_at TIMESTAMPTZ NOT NULL,
  actor_user_id UUID NOT NULL,
  origin VARCHAR(32) NOT NULL,
  academy_id UUID NOT NULL,
  action VARCHAR(64) NOT NULL,
  target_type VARCHAR(32) NOT NULL,
  target_id UUID NOT NULL,
  CONSTRAINT chk_administrative_audit_events_origin
    CHECK (origin IN ('PLATFORM_ADMIN', 'ACADEMY_SCOPE')),
  CONSTRAINT chk_administrative_audit_events_target_type
    CHECK (target_type IN ('ACADEMY', 'MEMBERSHIP')),
  CONSTRAINT chk_administrative_audit_events_action CHECK (action IN (
    'ACADEMY_CREATED',
    'ACADEMY_UPDATED',
    'ACADEMY_DEACTIVATED',
    'ACADEMY_REACTIVATED',
    'PROFESSIONAL_LINKED',
    'STUDENT_LINKED',
    'PROFESSIONAL_UPDATED',
    'PROFESSIONAL_INVITE_REISSUED',
    'PROFESSIONAL_DEACTIVATED',
    'PROFESSIONAL_REACTIVATED'
  ))
);

CREATE INDEX idx_administrative_audit_events_academy_occurred
  ON administrative_audit_events (academy_id, occurred_at DESC, id DESC);
