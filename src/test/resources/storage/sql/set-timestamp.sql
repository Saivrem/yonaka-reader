UPDATE reading_positions SET updated_at=? WHERE opening_id=(SELECT id FROM file_openings WHERE source_path=? AND root='')
