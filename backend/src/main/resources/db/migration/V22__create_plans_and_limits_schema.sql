CREATE TABLE plans (
  id UUID PRIMARY KEY,
  code VARCHAR(40) NOT NULL,
  name VARCHAR(120) NOT NULL,
  description VARCHAR(500),
  monthly_price_brl NUMERIC(10, 2) NOT NULL,
  max_active_students INTEGER,
  max_active_professionals INTEGER,
  max_custom_exercises INTEGER,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT chk_plans_code_not_blank CHECK (btrim(code) <> ''),
  CONSTRAINT chk_plans_name_not_blank CHECK (btrim(name) <> ''),
  CONSTRAINT chk_plans_price_non_negative CHECK (monthly_price_brl >= 0),
  CONSTRAINT chk_plans_max_students_non_negative CHECK (max_active_students IS NULL OR max_active_students >= 0),
  CONSTRAINT chk_plans_max_professionals_non_negative CHECK (max_active_professionals IS NULL OR max_active_professionals >= 0),
  CONSTRAINT chk_plans_max_custom_exercises_non_negative CHECK (max_custom_exercises IS NULL OR max_custom_exercises >= 0)
);

CREATE UNIQUE INDEX uq_plans_code_upper
  ON plans (UPPER(code));

CREATE INDEX idx_plans_active_price
  ON plans (active, monthly_price_brl ASC, name ASC, id ASC);

INSERT INTO plans (
  id, code, name, description, monthly_price_brl,
  max_active_students, max_active_professionals, max_custom_exercises,
  active, created_at, updated_at
)
VALUES
  ('20000000-0000-4000-8000-000000000001', 'FREE', 'Gratuito', 'Ideal para testes e pequenos estúdios iniciantes.', 0.00, 5, 1, 5, TRUE, NOW(), NOW()),
  ('20000000-0000-4000-8000-000000000002', 'STARTER', 'Starter', 'Para personal trainers e estúdios em crescimento.', 99.90, 30, 2, 30, TRUE, NOW(), NOW()),
  ('20000000-0000-4000-8000-000000000003', 'PRO', 'Profissional', 'Para academias estruturadas com múltiplos treinadores.', 249.90, 150, 10, 150, TRUE, NOW(), NOW()),
  ('20000000-0000-4000-8000-000000000004', 'ENTERPRISE', 'Enterprise', 'Operação sem limites pré-fixados (condições sob consulta).', 0.00, NULL, NULL, NULL, TRUE, NOW(), NOW())
ON CONFLICT (id) DO NOTHING;

ALTER TABLE academies
  ADD COLUMN plan_id UUID REFERENCES plans (id) ON DELETE RESTRICT;

CREATE INDEX idx_academies_plan_id
  ON academies (plan_id);

ALTER TABLE administrative_audit_events
  DROP CONSTRAINT chk_administrative_audit_events_target_type,
  ADD CONSTRAINT chk_administrative_audit_events_target_type
    CHECK (target_type IN ('ACADEMY', 'MEMBERSHIP', 'WORKOUT_PLAN', 'USER', 'PLAN'));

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
    'PLAN_REACTIVATED'
  ));

ALTER TABLE administrative_audit_events
  DROP CONSTRAINT chk_administrative_audit_events_academy_scope,
  ADD CONSTRAINT chk_administrative_audit_events_academy_scope CHECK (
    (target_type IN ('USER', 'PLAN') AND academy_id IS NULL)
    OR (target_type NOT IN ('USER', 'PLAN') AND academy_id IS NOT NULL)
  );

ALTER TABLE administrative_audit_events
  DROP CONSTRAINT chk_administrative_audit_events_target_action_pair,
  ADD CONSTRAINT chk_administrative_audit_events_target_action_pair CHECK (
    (target_type = 'ACADEMY' AND action IN ('ACADEMY_CREATED', 'ACADEMY_UPDATED', 'ACADEMY_DEACTIVATED', 'ACADEMY_REACTIVATED', 'ACADEMY_PLAN_ASSIGNED'))
    OR (target_type = 'MEMBERSHIP' AND action IN ('PROFESSIONAL_LINKED', 'STUDENT_LINKED', 'PROFESSIONAL_UPDATED', 'PROFESSIONAL_INVITE_REISSUED', 'PROFESSIONAL_DEACTIVATED', 'PROFESSIONAL_REACTIVATED', 'STUDENT_DEACTIVATED', 'STUDENT_REACTIVATED'))
    OR (target_type = 'WORKOUT_PLAN' AND action IN ('WORKOUT_PLAN_CREATED', 'WORKOUT_PLAN_UPDATED', 'WORKOUT_PLAN_RELEASED', 'WORKOUT_PLAN_ARCHIVED', 'WORKOUT_PLAN_DUPLICATED'))
    OR (target_type = 'USER' AND action IN ('USER_DEACTIVATED', 'USER_REACTIVATED'))
    OR (target_type = 'PLAN' AND action IN ('PLAN_CREATED', 'PLAN_UPDATED', 'PLAN_DEACTIVATED', 'PLAN_REACTIVATED'))
  );
