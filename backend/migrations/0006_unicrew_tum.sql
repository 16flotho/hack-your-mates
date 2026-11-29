-- Preserve the existing description while identifying the demo group's university.
UPDATE groups
SET description = CASE
  WHEN trim(COALESCE(description, '')) = '' THEN 'TUM university friends.'
  ELSE trim(description) || ' (TUM)'
END
WHERE invite_code = 'UNICREW'
  AND instr(lower(COALESCE(description, '')), 'tum') = 0;
