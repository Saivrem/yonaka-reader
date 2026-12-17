CREATE TRIGGER reject_rebuild AFTER INSERT ON library_chapters
BEGIN
    SELECT RAISE(ABORT, 'Rebuilding a chapter failed');
END;
