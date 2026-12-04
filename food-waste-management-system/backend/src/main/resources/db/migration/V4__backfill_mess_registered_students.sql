-- V3 added mess.registered_students with a default of 0 and backfilled it from the most recent
-- meal, which leaves it at 0 on a database whose meals were loaded afterwards. The scheduler
-- stamps this number onto every meal it creates and the forecast reads it back, so a mess sitting
-- at 0 quietly predicts nobody will turn up. Derive it from the students actually enrolled.
--
-- Only rows still at 0 are touched: a figure an administrator has set by hand is a planning number
-- and stays as it is.
UPDATE mess m
SET registered_students = COALESCE((
    SELECT COUNT(*) FROM students s WHERE s.mess_id = m.id AND s.active = TRUE
), 0)
WHERE m.registered_students = 0;
