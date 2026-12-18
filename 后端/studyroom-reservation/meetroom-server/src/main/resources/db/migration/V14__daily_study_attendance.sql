CREATE TABLE meetroom_study_attendance (
 user_id BIGINT NOT NULL,
 day DATE NOT NULL,
 created_at BIGINT NOT NULL,
 PRIMARY KEY(user_id,day),
 KEY idx_study_attendance_day(day)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
