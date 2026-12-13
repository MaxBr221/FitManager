ALTER TABLE students
  ADD CONSTRAINT uq_students_id_academy UNIQUE (id, academy_id);

CREATE TABLE workout_plans (
  id UUID PRIMARY KEY,
  academy_id UUID NOT NULL REFERENCES academies (id),
  student_id UUID NOT NULL,
  created_by_user_id UUID NOT NULL REFERENCES users (id),
  source_plan_id UUID,
  title VARCHAR(120) NOT NULL,
  goal VARCHAR(200),
  notes VARCHAR(2000),
  status VARCHAR(20) NOT NULL,
  starts_on DATE,
  ends_on DATE,
  released_at TIMESTAMPTZ,
  archived_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT uq_workout_plans_id_academy UNIQUE (id, academy_id),
  CONSTRAINT fk_workout_plans_student_academy
    FOREIGN KEY (student_id, academy_id) REFERENCES students (id, academy_id),
  CONSTRAINT fk_workout_plans_source_plan_academy
    FOREIGN KEY (source_plan_id, academy_id) REFERENCES workout_plans (id, academy_id),
  CONSTRAINT chk_workout_plans_title_not_blank CHECK (btrim(title) <> ''),
  CONSTRAINT chk_workout_plans_status CHECK (status IN ('DRAFT', 'RELEASED', 'ARCHIVED')),
  CONSTRAINT chk_workout_plans_dates CHECK (
    ends_on IS NULL OR starts_on IS NULL OR ends_on >= starts_on
  ),
  CONSTRAINT chk_workout_plans_lifecycle_timestamps CHECK (
    (status = 'DRAFT' AND released_at IS NULL AND archived_at IS NULL)
    OR (status = 'RELEASED' AND released_at IS NOT NULL AND archived_at IS NULL)
    OR (status = 'ARCHIVED' AND archived_at IS NOT NULL)
  ),
  CONSTRAINT chk_workout_plans_source_not_self CHECK (
    source_plan_id IS NULL OR source_plan_id <> id
  )
);

CREATE UNIQUE INDEX uq_workout_plans_released_student
  ON workout_plans (student_id)
  WHERE status = 'RELEASED';

CREATE INDEX idx_workout_plans_academy_student_created
  ON workout_plans (academy_id, student_id, created_at DESC, id DESC);

CREATE INDEX idx_workout_plans_academy_status
  ON workout_plans (academy_id, status, updated_at DESC, id DESC);

CREATE TABLE workout_days (
  id UUID PRIMARY KEY,
  academy_id UUID NOT NULL REFERENCES academies (id),
  workout_plan_id UUID NOT NULL,
  division_code VARCHAR(16),
  title VARCHAR(120) NOT NULL,
  position INTEGER NOT NULL,
  notes VARCHAR(500),
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT uq_workout_days_id_academy UNIQUE (id, academy_id),
  CONSTRAINT fk_workout_days_plan_academy
    FOREIGN KEY (workout_plan_id, academy_id) REFERENCES workout_plans (id, academy_id),
  CONSTRAINT chk_workout_days_title_not_blank CHECK (btrim(title) <> ''),
  CONSTRAINT chk_workout_days_division_code_not_blank CHECK (
    division_code IS NULL OR btrim(division_code) <> ''
  ),
  CONSTRAINT chk_workout_days_position_positive CHECK (position >= 1),
  CONSTRAINT uq_workout_days_plan_position
    UNIQUE (workout_plan_id, position) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX idx_workout_days_academy_plan_position
  ON workout_days (academy_id, workout_plan_id, position, id);

CREATE TABLE prescribed_exercises (
  id UUID PRIMARY KEY,
  academy_id UUID NOT NULL REFERENCES academies (id),
  workout_day_id UUID NOT NULL,
  exercise_id UUID NOT NULL REFERENCES exercises (id),
  position INTEGER NOT NULL,
  sets INTEGER NOT NULL,
  reps VARCHAR(40) NOT NULL,
  suggested_load_kg NUMERIC(6, 2),
  rest_seconds INTEGER,
  notes VARCHAR(500),
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT uq_prescribed_exercises_id_academy UNIQUE (id, academy_id),
  CONSTRAINT fk_prescribed_exercises_day_academy
    FOREIGN KEY (workout_day_id, academy_id) REFERENCES workout_days (id, academy_id),
  CONSTRAINT chk_prescribed_exercises_position_positive CHECK (position >= 1),
  CONSTRAINT chk_prescribed_exercises_sets_range CHECK (sets BETWEEN 1 AND 50),
  CONSTRAINT chk_prescribed_exercises_reps_not_blank CHECK (btrim(reps) <> ''),
  CONSTRAINT chk_prescribed_exercises_load_non_negative CHECK (
    suggested_load_kg IS NULL OR suggested_load_kg >= 0
  ),
  CONSTRAINT chk_prescribed_exercises_rest_range CHECK (
    rest_seconds IS NULL OR rest_seconds BETWEEN 0 AND 600
  ),
  CONSTRAINT uq_prescribed_exercises_day_position
    UNIQUE (workout_day_id, position) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX idx_prescribed_exercises_academy_day_position
  ON prescribed_exercises (academy_id, workout_day_id, position, id);

CREATE INDEX idx_prescribed_exercises_exercise
  ON prescribed_exercises (exercise_id);
