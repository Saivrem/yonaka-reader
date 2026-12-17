CREATE TRIGGER prevent_delete BEFORE DELETE ON reading_positions
BEGIN
    SELECT RAISE(ABORT,'test failure');
END;
