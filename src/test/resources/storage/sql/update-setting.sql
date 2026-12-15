UPDATE settings
SET value = CASE key
    WHEN 'theme' THEN 'LIGHT'
    WHEN 'fit_mode' THEN 'not-a-mode'
    WHEN 'zoom' THEN ?
END
WHERE key IN ('theme', 'fit_mode', 'zoom')
