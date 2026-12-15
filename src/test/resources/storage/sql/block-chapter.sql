CREATE TRIGGER prevent_chapter BEFORE INSERT ON library_chapters
WHEN NEW.title = 'bad.zip'
BEGIN
    SELECT RAISE(ABORT,'test failure');
END;
