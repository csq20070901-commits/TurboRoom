CREATE TABLE meetroom_open_rule (
 meet_id BIGINT PRIMARY KEY, weekdays VARCHAR(40) NOT NULL, horizon INT NOT NULL DEFAULT 14,
 exclusions TEXT NOT NULL, enabled BOOLEAN NOT NULL DEFAULT TRUE, updated_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE meetroom_study_plan (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, title VARCHAR(120) NOT NULL,
 target_minutes INT NOT NULL, due_date DATE NOT NULL, completed BOOLEAN NOT NULL DEFAULT FALSE,
 created_at BIGINT NOT NULL, KEY idx_plan_user(user_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
ALTER TABLE meetroom_focus_session ADD COLUMN plan_id BIGINT NULL, ADD KEY idx_focus_plan(user_id,plan_id);
