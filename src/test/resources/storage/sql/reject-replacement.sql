CREATE TRIGGER reject_replacement BEFORE INSERT ON reading_positions
BEGIN
    SELECT RAISE(ABORT, 'Cannot save the new reading position');
END;
