CREATE TRIGGER prevent_delete BEFORE DELETE ON books
BEGIN
    SELECT RAISE(ABORT,'test failure');
END;
