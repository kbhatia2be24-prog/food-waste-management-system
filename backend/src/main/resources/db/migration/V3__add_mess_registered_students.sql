-- A mess's current roll strength. meal.registered_students is a snapshot taken when the meal is
-- created; this column is the live figure the scheduler stamps onto new meals and the admin edits
-- when students join or leave.
ALTER TABLE mess ADD COLUMN registered_students INT NOT NULL DEFAULT 0;

-- Seed it from the most recent meal of each mess, so existing data stays consistent.
UPDATE mess m
SET registered_students = COALESCE((
    SELECT me.registered_students
    FROM meal me
    WHERE me.mess_id = m.id
    ORDER BY me.meal_date DESC, me.id DESC
    LIMIT 1
), 0);
