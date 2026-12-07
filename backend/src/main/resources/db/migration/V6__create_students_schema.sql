CREATE TABLE students (
  id UUID PRIMARY KEY,
  academy_id UUID NOT NULL REFERENCES academies (id),
  membership_id UUID NOT NULL REFERENCES academy_memberships (id),
  user_id UUID NOT NULL REFERENCES users (id),
  name VARCHAR(120) NOT NULL,
  email VARCHAR(254) NOT NULL,
  phone VARCHAR(30),
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT uq_students_membership_id UNIQUE (membership_id),
  CONSTRAINT uq_students_academy_user UNIQUE (academy_id, user_id)
);

CREATE INDEX idx_students_academy_name ON students (academy_id, LOWER(name), name, id);
