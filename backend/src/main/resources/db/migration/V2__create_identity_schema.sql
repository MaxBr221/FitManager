CREATE TABLE academies (
  id UUID PRIMARY KEY,
  name VARCHAR(120) NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE users (
  id UUID PRIMARY KEY,
  name VARCHAR(120) NOT NULL,
  email VARCHAR(254) NOT NULL,
  password_hash VARCHAR(255),
  status VARCHAR(32) NOT NULL,
  platform_admin BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT chk_users_status CHECK (status IN ('PENDING_ACTIVATION', 'ACTIVE', 'INACTIVE')),
  CONSTRAINT chk_users_active_password CHECK (status <> 'ACTIVE' OR password_hash IS NOT NULL)
);

CREATE UNIQUE INDEX uq_users_email_lower ON users (LOWER(email));

CREATE TABLE academy_memberships (
  id UUID PRIMARY KEY,
  user_id UUID NOT NULL REFERENCES users (id),
  academy_id UUID NOT NULL REFERENCES academies (id),
  role VARCHAR(32) NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  deactivated_at TIMESTAMPTZ,
  CONSTRAINT chk_academy_memberships_role CHECK (role IN ('PROFESSIONAL', 'STUDENT')),
  CONSTRAINT uq_academy_memberships_user_academy_role UNIQUE (user_id, academy_id, role)
);

CREATE INDEX idx_academy_memberships_user_active ON academy_memberships (user_id, active);
CREATE INDEX idx_academy_memberships_academy_active ON academy_memberships (academy_id, active);
