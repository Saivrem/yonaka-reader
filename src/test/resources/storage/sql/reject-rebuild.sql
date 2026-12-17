CREATE TRIGGER reject_rebuild AFTER UPDATE OF stamp ON library_chapters
BEGIN
    SELECT RAISE(ABORT, 'Rebuilding a chapter failed');
END;
