ALTER TABLE users
  ADD COLUMN token_version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE users
  ADD CONSTRAINT chk_users_token_version_non_negative CHECK (token_version >= 0);

CREATE TABLE revoked_access_tokens (
  jti VARCHAR(64) PRIMARY KEY,
  user_id UUID NOT NULL REFERENCES users (id),
  expires_at TIMESTAMPTZ NOT NULL,
  revoked_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_revoked_access_tokens_expires_at
  ON revoked_access_tokens (expires_at);

CREATE INDEX idx_revoked_access_tokens_user_id
  ON revoked_access_tokens (user_id);
