ALTER TABLE administrative_audit_events
  ALTER COLUMN academy_id DROP NOT NULL;

ALTER TABLE administrative_audit_events
  DROP CONSTRAINT chk_administrative_audit_events_target_type,
  ADD CONSTRAINT chk_administrative_audit_events_target_type
    CHECK (target_type IN ('ACADEMY', 'MEMBERSHIP', 'WORKOUT_PLAN', 'USER'));

ALTER TABLE administrative_audit_events
  DROP CONSTRAINT chk_administrative_audit_events_action,
  ADD CONSTRAINT chk_administrative_audit_events_action CHECK (action IN (
    'ACADEMY_CREATED',
    'ACADEMY_UPDATED',
    'ACADEMY_DEACTIVATED',
    'ACADEMY_REACTIVATED',
    'PROFESSIONAL_LINKED',
    'STUDENT_LINKED',
    'PROFESSIONAL_UPDATED',
    'PROFESSIONAL_INVITE_REISSUED',
    'PROFESSIONAL_DEACTIVATED',
    'PROFESSIONAL_REACTIVATED',
    'STUDENT_DEACTIVATED',
    'STUDENT_REACTIVATED',
    'WORKOUT_PLAN_CREATED',
    'WORKOUT_PLAN_UPDATED',
    'WORKOUT_PLAN_RELEASED',
    'WORKOUT_PLAN_ARCHIVED',
    'WORKOUT_PLAN_DUPLICATED',
    'USER_DEACTIVATED',
    'USER_REACTIVATED'
  ));

ALTER TABLE administrative_audit_events
  ADD CONSTRAINT chk_administrative_audit_events_academy_scope CHECK (
    (target_type = 'USER' AND academy_id IS NULL)
    OR (target_type <> 'USER' AND academy_id IS NOT NULL)
  );

ALTER TABLE administrative_audit_events
  ADD CONSTRAINT chk_administrative_audit_events_target_action_pair CHECK (
    (target_type = 'ACADEMY' AND action IN ('ACADEMY_CREATED', 'ACADEMY_UPDATED', 'ACADEMY_DEACTIVATED', 'ACADEMY_REACTIVATED'))
    OR (target_type = 'MEMBERSHIP' AND action IN ('PROFESSIONAL_LINKED', 'STUDENT_LINKED', 'PROFESSIONAL_UPDATED', 'PROFESSIONAL_INVITE_REISSUED', 'PROFESSIONAL_DEACTIVATED', 'PROFESSIONAL_REACTIVATED', 'STUDENT_DEACTIVATED', 'STUDENT_REACTIVATED'))
    OR (target_type = 'WORKOUT_PLAN' AND action IN ('WORKOUT_PLAN_CREATED', 'WORKOUT_PLAN_UPDATED', 'WORKOUT_PLAN_RELEASED', 'WORKOUT_PLAN_ARCHIVED', 'WORKOUT_PLAN_DUPLICATED'))
    OR (target_type = 'USER' AND action IN ('USER_DEACTIVATED', 'USER_REACTIVATED'))
  );

CREATE INDEX idx_administrative_audit_events_occurred
  ON administrative_audit_events (occurred_at DESC, id DESC);

CREATE INDEX idx_administrative_audit_events_target_type_occurred
  ON administrative_audit_events (target_type, occurred_at DESC, id DESC);
