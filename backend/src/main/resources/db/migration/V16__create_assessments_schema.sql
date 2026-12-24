CREATE TABLE assessments (
    id UUID NOT NULL,
    academy_id UUID NOT NULL,
    student_id UUID NOT NULL,
    author_user_id UUID NOT NULL,
    assessed_on DATE NOT NULL,
    weight_kg NUMERIC(5, 2),
    height_cm NUMERIC(5, 2),
    body_fat_percent NUMERIC(5, 2),
    neck_cm NUMERIC(5, 2),
    chest_cm NUMERIC(5, 2),
    waist_cm NUMERIC(5, 2),
    abdomen_cm NUMERIC(5, 2),
    hip_cm NUMERIC(5, 2),
    right_arm_cm NUMERIC(5, 2),
    left_arm_cm NUMERIC(5, 2),
    right_thigh_cm NUMERIC(5, 2),
    left_thigh_cm NUMERIC(5, 2),
    right_calf_cm NUMERIC(5, 2),
    left_calf_cm NUMERIC(5, 2),
    observations VARCHAR(2000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_assessments PRIMARY KEY (id),
    CONSTRAINT fk_assessments_academy
        FOREIGN KEY (academy_id) REFERENCES academies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_assessments_student_academy
        FOREIGN KEY (student_id, academy_id)
        REFERENCES students (id, academy_id) ON DELETE RESTRICT,
    CONSTRAINT fk_assessments_author_user
        FOREIGN KEY (author_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_assessments_weight_kg
        CHECK (weight_kg IS NULL OR (weight_kg > 0 AND weight_kg <= 500.00)),
    CONSTRAINT chk_assessments_height_cm
        CHECK (height_cm IS NULL OR (height_cm > 0 AND height_cm <= 300.00)),
    CONSTRAINT chk_assessments_body_fat_percent
        CHECK (body_fat_percent IS NULL OR (body_fat_percent >= 0 AND body_fat_percent <= 75.00)),
    CONSTRAINT chk_assessments_neck_cm
        CHECK (neck_cm IS NULL OR (neck_cm > 0 AND neck_cm <= 300.00)),
    CONSTRAINT chk_assessments_chest_cm
        CHECK (chest_cm IS NULL OR (chest_cm > 0 AND chest_cm <= 300.00)),
    CONSTRAINT chk_assessments_waist_cm
        CHECK (waist_cm IS NULL OR (waist_cm > 0 AND waist_cm <= 300.00)),
    CONSTRAINT chk_assessments_abdomen_cm
        CHECK (abdomen_cm IS NULL OR (abdomen_cm > 0 AND abdomen_cm <= 300.00)),
    CONSTRAINT chk_assessments_hip_cm
        CHECK (hip_cm IS NULL OR (hip_cm > 0 AND hip_cm <= 300.00)),
    CONSTRAINT chk_assessments_right_arm_cm
        CHECK (right_arm_cm IS NULL OR (right_arm_cm > 0 AND right_arm_cm <= 300.00)),
    CONSTRAINT chk_assessments_left_arm_cm
        CHECK (left_arm_cm IS NULL OR (left_arm_cm > 0 AND left_arm_cm <= 300.00)),
    CONSTRAINT chk_assessments_right_thigh_cm
        CHECK (right_thigh_cm IS NULL OR (right_thigh_cm > 0 AND right_thigh_cm <= 300.00)),
    CONSTRAINT chk_assessments_left_thigh_cm
        CHECK (left_thigh_cm IS NULL OR (left_thigh_cm > 0 AND left_thigh_cm <= 300.00)),
    CONSTRAINT chk_assessments_right_calf_cm
        CHECK (right_calf_cm IS NULL OR (right_calf_cm > 0 AND right_calf_cm <= 300.00)),
    CONSTRAINT chk_assessments_left_calf_cm
        CHECK (left_calf_cm IS NULL OR (left_calf_cm > 0 AND left_calf_cm <= 300.00)),
    CONSTRAINT chk_assessments_observations_not_blank
        CHECK (observations IS NULL OR char_length(btrim(observations)) > 0),
    CONSTRAINT chk_assessments_timestamps
        CHECK (updated_at >= created_at)
);

CREATE INDEX idx_assessments_academy_student_assessed
    ON assessments (academy_id, student_id, assessed_on DESC, created_at DESC, id DESC);
