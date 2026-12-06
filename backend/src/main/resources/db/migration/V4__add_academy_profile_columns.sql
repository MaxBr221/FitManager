ALTER TABLE academies
  ADD COLUMN email VARCHAR(254),
  ADD COLUMN phone VARCHAR(30),
  ADD COLUMN address VARCHAR(255);

CREATE INDEX idx_academies_active_name ON academies (active, name, id);
