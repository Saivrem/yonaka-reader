CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL);
INSERT INTO settings (key, value) VALUES ('theme', 'LIGHT'), ('zoom', '1.75');
PRAGMA user_version = 2;
