-- Garante unicidade composta para integridade referencial de ficha+aluno e dia+ficha+academia.
ALTER TABLE workout_plans
    ADD CONSTRAINT uq_workout_plans_id_student_academy UNIQUE (id, student_id, academy_id);

ALTER TABLE workout_days
    ADD CONSTRAINT uq_workout_days_id_plan_academy UNIQUE (id, workout_plan_id, academy_id);

CREATE TABLE workout_sessions (
    id UUID NOT NULL,
    academy_id UUID NOT NULL,
    student_id UUID NOT NULL,
    workout_plan_id UUID,
    workout_day_id UUID,
    status VARCHAR(20) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_workout_sessions PRIMARY KEY (id),
    CONSTRAINT uq_workout_sessions_id_academy UNIQUE (id, academy_id),
    CONSTRAINT fk_workout_sessions_academy
        FOREIGN KEY (academy_id) REFERENCES academies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_workout_sessions_student_academy
        FOREIGN KEY (student_id, academy_id)
        REFERENCES students (id, academy_id) ON DELETE RESTRICT,
    CONSTRAINT fk_workout_sessions_plan_student_academy
        FOREIGN KEY (workout_plan_id, student_id, academy_id)
        REFERENCES workout_plans (id, student_id, academy_id) ON DELETE RESTRICT,
    CONSTRAINT fk_workout_sessions_day_plan_academy
        FOREIGN KEY (workout_day_id, workout_plan_id, academy_id)
        REFERENCES workout_days (id, workout_plan_id, academy_id) ON DELETE RESTRICT,
    CONSTRAINT chk_workout_sessions_plan_day_pairing CHECK (
        (workout_plan_id IS NULL AND workout_day_id IS NULL)
        OR (workout_plan_id IS NOT NULL AND workout_day_id IS NOT NULL)
    ),
    CONSTRAINT chk_workout_sessions_status CHECK (
        status IN ('IN_PROGRESS', 'COMPLETED', 'CANCELLED')
    ),
    CONSTRAINT chk_workout_sessions_status_timestamps CHECK (
        (status = 'IN_PROGRESS' AND completed_at IS NULL AND cancelled_at IS NULL)
        OR (
            status = 'COMPLETED'
            AND completed_at IS NOT NULL
            AND cancelled_at IS NULL
            AND completed_at >= started_at
        )
        OR (
            status = 'CANCELLED'
            AND cancelled_at IS NOT NULL
            AND completed_at IS NULL
            AND cancelled_at >= started_at
        )
    ),
    CONSTRAINT chk_workout_sessions_notes_not_blank CHECK (
        notes IS NULL OR char_length(btrim(notes)) > 0
    )
);

CREATE UNIQUE INDEX uq_workout_sessions_in_progress_student
    ON workout_sessions (student_id)
    WHERE status = 'IN_PROGRESS';

CREATE INDEX idx_workout_sessions_academy_student_started
    ON workout_sessions (academy_id, student_id, started_at DESC, id DESC);

CREATE INDEX idx_workout_sessions_academy_plan_started
    ON workout_sessions (academy_id, workout_plan_id, started_at DESC, id DESC)
    WHERE workout_plan_id IS NOT NULL;

CREATE INDEX idx_workout_sessions_academy_started
    ON workout_sessions (academy_id, started_at DESC, id DESC);

CREATE TABLE executed_exercises (
    id UUID NOT NULL,
    academy_id UUID NOT NULL,
    workout_session_id UUID NOT NULL,
    exercise_id UUID NOT NULL,
    prescribed_exercise_id UUID,
    position INTEGER NOT NULL,
    prescribed_sets INTEGER,
    prescribed_reps VARCHAR(40),
    prescribed_load_kg NUMERIC(6, 2),
    prescribed_rest_seconds INTEGER,
    status VARCHAR(20) NOT NULL,
    notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_executed_exercises PRIMARY KEY (id),
    CONSTRAINT uq_executed_exercises_id_academy UNIQUE (id, academy_id),
    CONSTRAINT fk_executed_exercises_session_academy
        FOREIGN KEY (workout_session_id, academy_id)
        REFERENCES workout_sessions (id, academy_id) ON DELETE RESTRICT,
    CONSTRAINT fk_executed_exercises_exercise
        FOREIGN KEY (exercise_id) REFERENCES exercises (id) ON DELETE RESTRICT,
    CONSTRAINT fk_executed_exercises_prescribed_academy
        FOREIGN KEY (prescribed_exercise_id, academy_id)
        REFERENCES prescribed_exercises (id, academy_id)
        ON DELETE SET NULL (prescribed_exercise_id),
    CONSTRAINT uq_executed_exercises_session_position
        UNIQUE (workout_session_id, position) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT chk_executed_exercises_position_positive CHECK (position >= 1),
    CONSTRAINT chk_executed_exercises_snapshot_consistency CHECK (
        (prescribed_sets IS NOT NULL AND prescribed_reps IS NOT NULL)
        OR (
            prescribed_exercise_id IS NULL
            AND prescribed_sets IS NULL
            AND prescribed_reps IS NULL
            AND prescribed_load_kg IS NULL
            AND prescribed_rest_seconds IS NULL
        )
    ),
    CONSTRAINT chk_executed_exercises_prescribed_sets_range CHECK (
        prescribed_sets IS NULL OR (prescribed_sets >= 1 AND prescribed_sets <= 50)
    ),
    CONSTRAINT chk_executed_exercises_prescribed_reps_not_blank CHECK (
        prescribed_reps IS NULL OR char_length(btrim(prescribed_reps)) > 0
    ),
    CONSTRAINT chk_executed_exercises_prescribed_load_range CHECK (
        prescribed_load_kg IS NULL
        OR (prescribed_load_kg >= 0 AND prescribed_load_kg <= 9999.99)
    ),
    CONSTRAINT chk_executed_exercises_prescribed_rest_range CHECK (
        prescribed_rest_seconds IS NULL
        OR (prescribed_rest_seconds >= 0 AND prescribed_rest_seconds <= 600)
    ),
    CONSTRAINT chk_executed_exercises_status CHECK (
        status IN ('PENDING', 'COMPLETED', 'SKIPPED')
    ),
    CONSTRAINT chk_executed_exercises_notes_not_blank CHECK (
        notes IS NULL OR char_length(btrim(notes)) > 0
    )
);

CREATE INDEX idx_executed_exercises_academy_session_pos
    ON executed_exercises (academy_id, workout_session_id, position, id);

CREATE INDEX idx_executed_exercises_exercise
    ON executed_exercises (exercise_id);

CREATE INDEX idx_executed_exercises_prescribed
    ON executed_exercises (prescribed_exercise_id)
    WHERE prescribed_exercise_id IS NOT NULL;

CREATE TABLE executed_sets (
    id UUID NOT NULL,
    academy_id UUID NOT NULL,
    executed_exercise_id UUID NOT NULL,
    set_number INTEGER NOT NULL,
    performed_reps INTEGER,
    performed_load_kg NUMERIC(6, 2),
    completed BOOLEAN NOT NULL,
    notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_executed_sets PRIMARY KEY (id),
    CONSTRAINT fk_executed_sets_exercise_academy
        FOREIGN KEY (executed_exercise_id, academy_id)
        REFERENCES executed_exercises (id, academy_id) ON DELETE RESTRICT,
    CONSTRAINT uq_executed_sets_exercise_set_number
        UNIQUE (executed_exercise_id, set_number) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT chk_executed_sets_set_number_positive CHECK (set_number >= 1),
    CONSTRAINT chk_executed_sets_performed_reps_non_negative CHECK (
        performed_reps IS NULL OR performed_reps >= 0
    ),
    CONSTRAINT chk_executed_sets_performed_load_range CHECK (
        performed_load_kg IS NULL
        OR (performed_load_kg >= 0 AND performed_load_kg <= 9999.99)
    ),
    CONSTRAINT chk_executed_sets_notes_not_blank CHECK (
        notes IS NULL OR char_length(btrim(notes)) > 0
    )
);

CREATE INDEX idx_executed_sets_academy_exercise_set
    ON executed_sets (academy_id, executed_exercise_id, set_number, id);
