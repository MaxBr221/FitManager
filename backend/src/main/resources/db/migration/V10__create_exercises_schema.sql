CREATE TABLE exercises (
  id UUID PRIMARY KEY,
  academy_id UUID REFERENCES academies (id),
  name VARCHAR(120) NOT NULL,
  muscle_group VARCHAR(30),
  equipment VARCHAR(30),
  description VARCHAR(1000),
  video_url VARCHAR(500),
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  deactivated_at TIMESTAMPTZ,
  CONSTRAINT chk_exercises_name_not_blank CHECK (btrim(name) <> ''),
  CONSTRAINT chk_exercises_muscle_group CHECK (
    muscle_group IS NULL
    OR muscle_group IN (
      'CHEST',
      'BACK',
      'SHOULDERS',
      'BICEPS',
      'TRICEPS',
      'FOREARMS',
      'CORE',
      'QUADRICEPS',
      'HAMSTRINGS',
      'GLUTES',
      'CALVES',
      'FULL_BODY',
      'CARDIO',
      'MOBILITY',
      'OTHER'
    )
  ),
  CONSTRAINT chk_exercises_equipment CHECK (
    equipment IS NULL
    OR equipment IN (
      'BARBELL',
      'DUMBBELL',
      'MACHINE',
      'CABLE',
      'BODYWEIGHT',
      'KETTLEBELL',
      'RESISTANCE_BAND',
      'BENCH',
      'CARDIO_MACHINE',
      'OTHER'
    )
  ),
  CONSTRAINT chk_exercises_video_url CHECK (
    video_url IS NULL OR (btrim(video_url) <> '' AND video_url ~* '^https://')
  ),
  CONSTRAINT chk_exercises_deactivated_at CHECK (
    (active AND deactivated_at IS NULL)
    OR (NOT active AND deactivated_at IS NOT NULL)
  )
);

CREATE UNIQUE INDEX uq_exercises_global_name
  ON exercises (LOWER(name))
  WHERE academy_id IS NULL;

CREATE UNIQUE INDEX uq_exercises_academy_name
  ON exercises (academy_id, LOWER(name))
  WHERE academy_id IS NOT NULL;

CREATE INDEX idx_exercises_academy_active_name
  ON exercises (academy_id, active, LOWER(name), name, id);
