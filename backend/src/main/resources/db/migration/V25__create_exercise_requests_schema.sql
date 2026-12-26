ALTER TABLE notifications DROP CONSTRAINT chk_notifications_type;

ALTER TABLE notifications
    ADD CONSTRAINT chk_notifications_type
    CHECK (type IN (
        'WORKOUT_PLAN_RELEASED',
        'WORKOUT_PLAN_UPDATED',
        'REMINDER',
        'EXERCISE_REQUEST_REVIEWED'
    ));

CREATE TABLE exercise_requests (
    id UUID PRIMARY KEY,
    academy_id UUID NOT NULL REFERENCES academies (id) ON DELETE RESTRICT,
    student_id UUID NOT NULL,
    current_exercise_id UUID REFERENCES exercises (id) ON DELETE SET NULL,
    request_type VARCHAR(30) NOT NULL,
    requested_exercise_name VARCHAR(120) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(20) NOT NULL,
    reviewed_by_user_id UUID REFERENCES users (id) ON DELETE RESTRICT,
    review_note VARCHAR(500),
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_exercise_requests_student_academy
        FOREIGN KEY (student_id, academy_id) REFERENCES students (id, academy_id) ON DELETE RESTRICT,
    CONSTRAINT chk_exercise_requests_type
        CHECK (request_type IN ('ADD_EXERCISE', 'REPLACE_EXERCISE')),
    CONSTRAINT chk_exercise_requests_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_exercise_requests_name_not_blank
        CHECK (btrim(requested_exercise_name) <> ''),
    CONSTRAINT chk_exercise_requests_reason_not_blank
        CHECK (btrim(reason) <> ''),
    CONSTRAINT chk_exercise_requests_review_note_not_blank
        CHECK (review_note IS NULL OR btrim(review_note) <> ''),
    CONSTRAINT chk_exercise_requests_review_pair
        CHECK (
            (status = 'PENDING' AND reviewed_at IS NULL AND reviewed_by_user_id IS NULL)
            OR (status <> 'PENDING' AND reviewed_at IS NOT NULL AND reviewed_by_user_id IS NOT NULL)
        ),
    CONSTRAINT chk_exercise_requests_updated_after_created
        CHECK (updated_at >= created_at)
);

CREATE INDEX idx_exercise_requests_academy_status_created
    ON exercise_requests (academy_id, status, created_at DESC, id DESC);

CREATE INDEX idx_exercise_requests_academy_student_created
    ON exercise_requests (academy_id, student_id, created_at DESC, id DESC);
