CREATE TABLE subscriptions (
  id UUID PRIMARY KEY,
  academy_id UUID NOT NULL REFERENCES academies (id) ON DELETE RESTRICT,
  plan_id UUID NOT NULL REFERENCES plans (id) ON DELETE RESTRICT,
  status VARCHAR(30) NOT NULL,
  gateway_provider VARCHAR(40) NOT NULL,
  external_subscription_id VARCHAR(120),
  checkout_url VARCHAR(500),
  amount_brl NUMERIC(10, 2) NOT NULL,
  current_period_start TIMESTAMPTZ,
  current_period_end TIMESTAMPTZ,
  cancelled_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT chk_subscriptions_status
    CHECK (status IN ('PENDING_PAYMENT', 'ACTIVE', 'PAST_DUE', 'CANCELLED', 'EXPIRED')),
  CONSTRAINT chk_subscriptions_provider_not_blank
    CHECK (btrim(gateway_provider) <> ''),
  CONSTRAINT chk_subscriptions_amount_non_negative
    CHECK (amount_brl >= 0),
  CONSTRAINT chk_subscriptions_period_order
    CHECK (current_period_end IS NULL OR current_period_start IS NULL OR current_period_end >= current_period_start),
  CONSTRAINT chk_subscriptions_cancelled_at_pair
    CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL))
);

CREATE UNIQUE INDEX uq_subscriptions_open_academy
  ON subscriptions (academy_id)
  WHERE status IN ('PENDING_PAYMENT', 'ACTIVE', 'PAST_DUE');

CREATE UNIQUE INDEX uq_subscriptions_external_id
  ON subscriptions (gateway_provider, external_subscription_id)
  WHERE external_subscription_id IS NOT NULL;

CREATE INDEX idx_subscriptions_created
  ON subscriptions (created_at DESC, id DESC);

CREATE TABLE billing_webhook_events (
  id UUID PRIMARY KEY,
  gateway_provider VARCHAR(40) NOT NULL,
  external_event_id VARCHAR(120) NOT NULL,
  event_type VARCHAR(60) NOT NULL,
  subscription_id UUID REFERENCES subscriptions (id) ON DELETE SET NULL,
  processed_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT uq_billing_webhook_provider_event
    UNIQUE (gateway_provider, external_event_id),
  CONSTRAINT chk_billing_webhook_event_type
    CHECK (event_type IN ('PAYMENT_CONFIRMED', 'PAYMENT_FAILED', 'SUBSCRIPTION_CANCELLED', 'SUBSCRIPTION_EXPIRED'))
);

ALTER TABLE administrative_audit_events
  DROP CONSTRAINT chk_administrative_audit_events_target_type,
  ADD CONSTRAINT chk_administrative_audit_events_target_type
    CHECK (target_type IN ('ACADEMY', 'MEMBERSHIP', 'WORKOUT_PLAN', 'USER', 'PLAN', 'SUBSCRIPTION'));

ALTER TABLE administrative_audit_events
  DROP CONSTRAINT chk_administrative_audit_events_action,
  ADD CONSTRAINT chk_administrative_audit_events_action CHECK (action IN (
    'ACADEMY_CREATED',
    'ACADEMY_UPDATED',
    'ACADEMY_DEACTIVATED',
    'ACADEMY_REACTIVATED',
    'ACADEMY_PLAN_ASSIGNED',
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
    'USER_REACTIVATED',
    'PLAN_CREATED',
    'PLAN_UPDATED',
    'PLAN_DEACTIVATED',
    'PLAN_REACTIVATED',
    'SUBSCRIPTION_CREATED',
    'SUBSCRIPTION_ACTIVATED',
    'SUBSCRIPTION_MARKED_PAST_DUE',
    'SUBSCRIPTION_CANCELLED',
    'SUBSCRIPTION_EXPIRED'
  ));

ALTER TABLE administrative_audit_events
  DROP CONSTRAINT chk_administrative_audit_events_target_action_pair,
  ADD CONSTRAINT chk_administrative_audit_events_target_action_pair CHECK (
    (target_type = 'ACADEMY' AND action IN ('ACADEMY_CREATED', 'ACADEMY_UPDATED', 'ACADEMY_DEACTIVATED', 'ACADEMY_REACTIVATED', 'ACADEMY_PLAN_ASSIGNED'))
    OR (target_type = 'MEMBERSHIP' AND action IN ('PROFESSIONAL_LINKED', 'STUDENT_LINKED', 'PROFESSIONAL_UPDATED', 'PROFESSIONAL_INVITE_REISSUED', 'PROFESSIONAL_DEACTIVATED', 'PROFESSIONAL_REACTIVATED', 'STUDENT_DEACTIVATED', 'STUDENT_REACTIVATED'))
    OR (target_type = 'WORKOUT_PLAN' AND action IN ('WORKOUT_PLAN_CREATED', 'WORKOUT_PLAN_UPDATED', 'WORKOUT_PLAN_RELEASED', 'WORKOUT_PLAN_ARCHIVED', 'WORKOUT_PLAN_DUPLICATED'))
    OR (target_type = 'USER' AND action IN ('USER_DEACTIVATED', 'USER_REACTIVATED'))
    OR (target_type = 'PLAN' AND action IN ('PLAN_CREATED', 'PLAN_UPDATED', 'PLAN_DEACTIVATED', 'PLAN_REACTIVATED'))
    OR (target_type = 'SUBSCRIPTION' AND action IN ('SUBSCRIPTION_CREATED', 'SUBSCRIPTION_ACTIVATED', 'SUBSCRIPTION_MARKED_PAST_DUE', 'SUBSCRIPTION_CANCELLED', 'SUBSCRIPTION_EXPIRED'))
  );
