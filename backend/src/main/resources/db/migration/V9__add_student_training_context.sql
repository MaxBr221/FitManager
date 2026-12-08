ALTER TABLE students
  ADD COLUMN experience_level VARCHAR(20),
  ADD COLUMN availability VARCHAR(200),
  ADD COLUMN observations VARCHAR(1000),
  ADD CONSTRAINT chk_students_experience_level CHECK (
    experience_level IS NULL OR experience_level IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')
  );
