CREATE TABLE assistant_suggestion_events (
    id UUID PRIMARY KEY,
    academy_id UUID NOT NULL REFERENCES academies (id) ON DELETE RESTRICT,
    suggestion_id UUID NOT NULL REFERENCES assistant_suggestions (id) ON DELETE RESTRICT,
    student_id UUID NOT NULL,
    actor_user_id UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    event_type VARCHAR(20) NOT NULL,
    note VARCHAR(500),
    occurred_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_ase_student_academy
        FOREIGN KEY (student_id, academy_id) REFERENCES students (id, academy_id) ON DELETE RESTRICT,
    CONSTRAINT chk_ase_event_type
        CHECK (event_type IN ('CREATED', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_ase_note_not_blank
        CHECK (note IS NULL OR btrim(note) <> '')
);

CREATE INDEX idx_ase_academy_suggestion_occurred
    ON assistant_suggestion_events (academy_id, suggestion_id, occurred_at ASC, id ASC);

CREATE INDEX idx_ase_academy_student_occurred
    ON assistant_suggestion_events (academy_id, student_id, occurred_at DESC, id DESC);
