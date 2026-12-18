-- Existing business tables are retained. Import the base database before first startup.
CREATE TABLE meetroom_slot_stock (
 meet_id BIGINT NOT NULL, day DATE NOT NULL, slot VARCHAR(32) NOT NULL,
 capacity INT NOT NULL, used_count INT NOT NULL DEFAULT 0,
 PRIMARY KEY(meet_id,day,slot)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE meetroom_booking_request (
 user_id BIGINT NOT NULL, request_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 fingerprint CHAR(64) NOT NULL, booking_id BIGINT NOT NULL,
 PRIMARY KEY(user_id,request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE meetroom_booking_event (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, booking_id BIGINT NOT NULL,
 actor VARCHAR(64) NOT NULL, from_state VARCHAR(24) NOT NULL, to_state VARCHAR(24) NOT NULL,
 created_at BIGINT NOT NULL, INDEX idx_event_booking(booking_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE meetroom_waitlist (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL, meet_id BIGINT NOT NULL,
 day DATE NOT NULL, slot VARCHAR(32) NOT NULL, state VARCHAR(24) NOT NULL DEFAULT 'WAITING',
 booking_id BIGINT NULL, expires_at BIGINT NULL, created_at BIGINT NOT NULL,
 UNIQUE KEY uk_wait_user_slot(user_id,meet_id,day,slot), INDEX idx_wait_queue(meet_id,day,slot,state,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE meetroom_notification (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL, title VARCHAR(200) NOT NULL,
 body TEXT NOT NULL, booking_id BIGINT NULL, is_read BOOLEAN NOT NULL DEFAULT FALSE,
 created_at BIGINT NOT NULL, INDEX idx_notification_user(user_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
ALTER TABLE meetroom_user MODIFY USER_PASSWORD VARCHAR(100) NOT NULL;
ALTER TABLE meetroom_admin MODIFY ADMIN_PASSWORD VARCHAR(100) NOT NULL;
CREATE TABLE meetroom_checkin_token (
 token_hash CHAR(64) PRIMARY KEY, booking_id BIGINT NOT NULL, expires_at BIGINT NOT NULL,
 INDEX idx_checkin_expiry(expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
