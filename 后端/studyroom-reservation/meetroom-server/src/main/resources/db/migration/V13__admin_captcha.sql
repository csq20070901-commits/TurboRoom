CREATE TABLE meetroom_admin_captcha (
 id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 answer_hash CHAR(64) CHARACTER SET ascii NOT NULL,
 expires_at BIGINT NOT NULL,
 INDEX idx_captcha_expiry (expires_at)
) ENGINE=InnoDB;
