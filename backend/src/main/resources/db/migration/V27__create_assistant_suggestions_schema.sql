CREATE TABLE assistant_suggestions (
    id UUID PRIMARY KEY,
    academy_id UUID NOT NULL REFERENCES academies (id) ON DELETE RESTRICT,
    student_id UUID NOT NULL,
    reference_exercise_id UUID REFERENCES exercises (id) ON DELETE SET NULL,
    category VARCHAR(40) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    title VARCHAR(160) NOT NULL,
    rationale VARCHAR(600) NOT NULL,
    window_days INTEGER NOT NULL,
    status VARCHAR(20) NOT NULL,
    requires_human_approval BOOLEAN NOT NULL DEFAULT TRUE,
    auto_applied BOOLEAN NOT NULL DEFAULT FALSE,
    generated_by_user_id UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    decided_by_user_id UUID REFERENCES users (id) ON DELETE RESTRICT,
    decision_note VARCHAR(500),
    decided_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_as_student_academy
        FOREIGN KEY (student_id, academy_id) REFERENCES students (id, academy_id) ON DELETE RESTRICT,
    CONSTRAINT chk_as_category
        CHECK (category IN (
            'LOW_FREQUENCY',
            'VOLUME_DROP',
            'LOAD_PROGRESSION_OPPORTUNITY',
            'LOAD_PLATEAU',
            'PENDING_EXERCISE_REQUESTS',
            'NO_RECENT_ASSESSMENT'
        )),
    CONSTRAINT chk_as_severity
        CHECK (severity IN ('INFO', 'ATTENTION')),
    CONSTRAINT chk_as_status
        CHECK (status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_as_title_not_blank
        CHECK (btrim(title) <> ''),
    CONSTRAINT chk_as_rationale_not_blank
        CHECK (btrim(rationale) <> ''),
    CONSTRAINT chk_as_window_days
        CHECK (window_days BETWEEN 7 AND 180),
    CONSTRAINT chk_as_requires_human_approval
        CHECK (requires_human_approval = TRUE),
    CONSTRAINT chk_as_never_auto_applied
        CHECK (auto_applied = FALSE),
    CONSTRAINT chk_as_decision_note_not_blank
        CHECK (decision_note IS NULL OR btrim(decision_note) <> ''),
    CONSTRAINT chk_as_decision_pair
        CHECK (
            (status = 'PENDING_REVIEW' AND decided_at IS NULL AND decided_by_user_id IS NULL)
            OR (status <> 'PENDING_REVIEW' AND decided_at IS NOT NULL AND decided_by_user_id IS NOT NULL)
        ),
    CONSTRAINT chk_as_updated_after_created
        CHECK (updated_at >= created_at)
);

CREATE INDEX idx_assistant_suggestions_academy_student_created
    ON assistant_suggestions (academy_id, student_id, created_at DESC, id DESC);

CREATE INDEX idx_assistant_suggestions_academy_status_created
    ON assistant_suggestions (academy_id, status, created_at DESC, id DESC);
