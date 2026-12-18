CREATE TABLE meetroom_study_room (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 title VARCHAR(40) NOT NULL,
 description VARCHAR(200) NOT NULL DEFAULT '',
 capacity INT NOT NULL,
 owner_id BIGINT NULL,
 created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE meetroom_study_member (
 user_id BIGINT PRIMARY KEY,
 room_id BIGINT NOT NULL,
 joined_at BIGINT NOT NULL,
 heartbeat_at BIGINT NOT NULL,
 KEY idx_room_presence(room_id,heartbeat_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE meetroom_focus_session (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 user_id BIGINT NOT NULL,
 room_id BIGINT NOT NULL,
 goal VARCHAR(120) NOT NULL,
 target_ms BIGINT NOT NULL,
 accrued_ms BIGINT NOT NULL DEFAULT 0,
 state VARCHAR(16) NOT NULL DEFAULT 'RUNNING',
 created_at BIGINT NOT NULL,
 last_credit_at BIGINT NOT NULL,
 ended_at BIGINT NULL,
 active_guard TINYINT GENERATED ALWAYS AS (CASE WHEN state IN ('RUNNING','PAUSED') THEN 1 ELSE NULL END) STORED,
 UNIQUE KEY uk_user_focus(user_id,active_guard),
 KEY idx_focus_history(user_id,created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE meetroom_focus_daily (
 user_id BIGINT NOT NULL,
 day DATE NOT NULL,
 focus_ms BIGINT NOT NULL DEFAULT 0,
 completed_count INT NOT NULL DEFAULT 0,
 PRIMARY KEY(user_id,day),
 KEY idx_focus_day(day,focus_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE meetroom_study_checkin (
 user_id BIGINT NOT NULL,
 day DATE NOT NULL,
 goal VARCHAR(120) NOT NULL,
 created_at BIGINT NOT NULL,
 PRIMARY KEY(user_id,day)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO meetroom_study_room(title,description,capacity,created_at) VALUES
 ('静心自习室','放下杂念，和同学一起安静完成今天的学习计划。',40,0),
 ('考研同行','每天进步一点，陪你走过备考的每一程。',40,0),
 ('代码研习社','阅读、编码、复盘，专注解决眼前的一个问题。',30,0),
 ('晨读与晚修','给阅读留一段完整的时间，让坚持变得自然。',30,0);
