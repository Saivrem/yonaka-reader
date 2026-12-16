CREATE TRIGGER prevent_second_folder BEFORE INSERT ON root_directories
WHEN (SELECT COUNT(*) FROM root_directories) = 1
BEGIN
    SELECT RAISE(ABORT,'test failure');
END;
