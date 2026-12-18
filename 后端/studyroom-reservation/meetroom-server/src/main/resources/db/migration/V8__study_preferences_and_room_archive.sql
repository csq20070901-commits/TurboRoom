ALTER TABLE meetroom_study_room ADD COLUMN archived TINYINT NOT NULL DEFAULT 0;
CREATE TABLE meetroom_study_preference (
 user_id BIGINT PRIMARY KEY,
 daily_goal_minutes INT NOT NULL DEFAULT 120,
 break_minutes INT NOT NULL DEFAULT 5,
 long_break_minutes INT NOT NULL DEFAULT 15,
 rest_until BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
