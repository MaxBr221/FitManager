CREATE TABLE password_reset_tokens (
  id UUID PRIMARY KEY,
  user_id UUID NOT NULL REFERENCES users (id),
  token_hash VARCHAR(64) NOT NULL,
  expires_at TIMESTAMPTZ NOT NULL,
  used_at TIMESTAMPTZ,
  revoked_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT uq_password_reset_tokens_token_hash UNIQUE (token_hash),
  CONSTRAINT chk_password_reset_tokens_terminal_state CHECK (
    NOT (used_at IS NOT NULL AND revoked_at IS NOT NULL)
  )
);

CREATE INDEX idx_password_reset_tokens_user_id ON password_reset_tokens (user_id);
