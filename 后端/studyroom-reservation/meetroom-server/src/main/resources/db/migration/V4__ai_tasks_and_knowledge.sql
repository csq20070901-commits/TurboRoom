CREATE TABLE meetroom_ai_task (
 id CHAR(36) PRIMARY KEY, owner_role VARCHAR(12) NOT NULL, owner_id BIGINT NOT NULL,
 conversation_id VARCHAR(80) NOT NULL, request_key VARCHAR(64) NOT NULL,
 payload MEDIUMTEXT NOT NULL, state VARCHAR(16) NOT NULL DEFAULT 'QUEUED',
 answer MEDIUMTEXT NOT NULL, error VARCHAR(500) NOT NULL DEFAULT '',
 created_at BIGINT NOT NULL, updated_at BIGINT NOT NULL, lease_until BIGINT NULL,
 UNIQUE KEY uk_ai_request(owner_role,owner_id,request_key),
 INDEX idx_ai_owner(owner_role,owner_id,created_at), INDEX idx_ai_queue(state,created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE meetroom_ai_quota (
 owner_role VARCHAR(12) NOT NULL, owner_id BIGINT NOT NULL, day DATE NOT NULL,
 request_count INT NOT NULL DEFAULT 0, PRIMARY KEY(owner_role,owner_id,day)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE meetroom_knowledge (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, title VARCHAR(200) NOT NULL,
 source VARCHAR(500) NOT NULL, version VARCHAR(80) NOT NULL,
 content TEXT NOT NULL, enabled BOOLEAN NOT NULL DEFAULT TRUE,
 updated_at BIGINT NOT NULL,
 FULLTEXT KEY ft_knowledge(title,content) WITH PARSER ngram
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO meetroom_knowledge(title,source,version,content,updated_at) VALUES
('TurboRoom 预约与签到规则','系统预约服务规则','2026-11-12',
 '当前每个账号的一笔预约占用一个名额，团体人数只用于筛选场地容量，不表示已整场包场。预约必须选择场地实际开放且尚未开始的日期时段；同一用户不能预约时间重叠的场地。未签到的有效预约可由本人取消，取消记录保留。签到码有效期60秒，只供现场管理员核验，签到窗口为开始前30分钟至开始后15分钟。默认开始15分钟后仍未签到会释放名额。候补收到名额后须在10分钟内且开始前确认，逾期自动释放。最终以实时查询和提交结果为准。',UNIX_TIMESTAMP()*1000);
