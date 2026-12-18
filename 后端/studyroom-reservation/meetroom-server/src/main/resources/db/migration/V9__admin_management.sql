ALTER TABLE meetroom_admin ADD COLUMN auth_version BIGINT NOT NULL DEFAULT 0;
CREATE TABLE meetroom_admin_mutex (id BIGINT PRIMARY KEY) ENGINE=InnoDB;
INSERT INTO meetroom_admin_mutex VALUES(1);
CREATE TABLE meetroom_admin_audit (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, actor_id BIGINT NOT NULL, target_id BIGINT NOT NULL,
 action VARCHAR(40) NOT NULL, created_at BIGINT NOT NULL, KEY idx_admin_audit(target_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
