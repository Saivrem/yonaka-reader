SELECT (SELECT count(*) FROM library_works) + (SELECT count(*) FROM library_chapters)
