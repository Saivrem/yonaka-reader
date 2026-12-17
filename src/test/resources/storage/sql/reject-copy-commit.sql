CREATE TABLE pending_copy (
    work_id TEXT REFERENCES library_works(id) DEFERRABLE INITIALLY DEFERRED
);

CREATE TRIGGER reject_copy_commit AFTER UPDATE OF marker_id ON file_openings
BEGIN
    INSERT INTO pending_copy VALUES (NEW.marker_id);
END;
