CREATE TRIGGER reject_work_removal AFTER DELETE ON library_works
BEGIN
    SELECT RAISE(ABORT, 'Simulated failure after cascading work deletion');
END;
