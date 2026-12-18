-- MySQL 8.0.11+；已有库修复入口，不删除用户或历史预约。
-- 在同一连接执行整个文件（包含 DELIMITER）；勿与其他管理员同时运行。
USE `dev`;
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS `meetroom_setup` (
  `SETUP_ID` BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  `SETUP_TYPE` VARCHAR(255) NOT NULL DEFAULT '',
  `SETUP_KEY` VARCHAR(255) NOT NULL,
  `SETUP_VALUE` LONGTEXT NOT NULL,
  `ADD_TIME` BIGINT NOT NULL DEFAULT 0,
  `EDIT_TIME` BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY `uk_setup_key` (`SETUP_KEY`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO `meetroom_setup` (`SETUP_TYPE`,`SETUP_KEY`,`SETUP_VALUE`,`ADD_TIME`,`EDIT_TIME`)
SELECT '', 'SETUP_CONTENT_ABOUT', JSON_ARRAY(JSON_OBJECT('type','text','val','TurboRoom 校园场地预约平台。')), UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000
WHERE NOT EXISTS (SELECT 1 FROM `meetroom_setup` WHERE `SETUP_KEY`='SETUP_CONTENT_ABOUT');
INSERT INTO `meetroom_setup` (`SETUP_TYPE`,`SETUP_KEY`,`SETUP_VALUE`,`ADD_TIME`,`EDIT_TIME`)
SELECT '', 'SETUP_YS', JSON_ARRAY(JSON_OBJECT('type','text','val','请按预约时段使用场地，遵守场地管理规定。')), UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000
WHERE NOT EXISTS (SELECT 1 FROM `meetroom_setup` WHERE `SETUP_KEY`='SETUP_YS');

DROP PROCEDURE IF EXISTS `turboroom_refresh_venues`;
DELIMITER $$
CREATE PROCEDURE `turboroom_refresh_venues`()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    DROP TEMPORARY TABLE IF EXISTS `tmp_turboroom_seed`;
    RESIGNAL;
  END;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='meetroom_meet' AND ENGINE='InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='meetroom_meet must exist and use InnoDB';
  END IF;
  DROP TEMPORARY TABLE IF EXISTS `tmp_turboroom_seed`;
  CREATE TEMPORARY TABLE `tmp_turboroom_seed` LIKE `meetroom_meet`;
  START TRANSACTION;
SET @days = JSON_ARRAY(
  DATE_FORMAT(CURDATE(), '%Y-%m-%d'),
  DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 1 DAY), '%Y-%m-%d'),
  DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 2 DAY), '%Y-%m-%d'),
  DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 3 DAY), '%Y-%m-%d'),
  DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 4 DAY), '%Y-%m-%d')
);
SET @times = JSON_OBJECT('time', JSON_ARRAY(
  JSON_OBJECT('title', '08:00-10:00'), JSON_OBJECT('title', '10:00-12:00'),
  JSON_OBJECT('title', '14:00-16:00'), JSON_OBJECT('title', '16:00-18:00'),
  JSON_OBJECT('title', '19:00-21:00')
));

INSERT INTO `tmp_turboroom_seed`
(`MEET_TITLE`,`MEET_CATE_ID`,`MEET_CATE_NAME`,`MEET_STATUS`,`MEET_ORDER`,`MEET_VOUCH`,`MEET_DAYS`,`MEET_VIEW_CNT`,`MEET_MAX_CNT`,`MEET_FORMS`,`MEET_OBJ`,`ADD_TIME`,`EDIT_TIME`)
SELECT j.title, 1, '普通教室', 1, j.ord, 0, @days, 0, 40, '[]', JSON_SET(@times, '$.tag', JSON_ARRAY('普通教室')), UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000
FROM JSON_TABLE('["文观楼 201","文观楼 202","文观楼 203","文观楼 204","文观楼 205","文观楼 206","文观楼 301","文观楼 302","文观楼 303","文观楼 304","文观楼 305","文观楼 401","文观楼 402","文观楼 403","文观楼 501","文观楼 502","文观楼 503","文观楼 504","文观楼 505","文观楼 601","文观楼 602","群观楼 101","群观楼 102","群观楼 103","群观楼 104","群观楼 105","群观楼 201","群观楼 202","群观楼 203","群观楼 204","群观楼 205","群观楼 301","群观楼 302","群观楼 303","群观楼 304","群观楼 305"]', '$[*]' COLUMNS (ord FOR ORDINALITY, title VARCHAR(255) PATH '$')) j;

INSERT INTO `tmp_turboroom_seed` (`MEET_TITLE`,`MEET_CATE_ID`,`MEET_CATE_NAME`,`MEET_STATUS`,`MEET_ORDER`,`MEET_VOUCH`,`MEET_DAYS`,`MEET_VIEW_CNT`,`MEET_MAX_CNT`,`MEET_FORMS`,`MEET_OBJ`,`ADD_TIME`,`EDIT_TIME`)
SELECT j.title, 2, '阶梯教室', 1, 100+j.ord, 0, @days, 0, 150, '[]', JSON_SET(@times, '$.tag', JSON_ARRAY('阶梯教室','大座位量')), UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000 FROM JSON_TABLE('["群观楼 113","群观楼 114","群观楼 213","群观楼 214","群观楼 313"]', '$[*]' COLUMNS (ord FOR ORDINALITY, title VARCHAR(255) PATH '$')) j;
INSERT INTO `tmp_turboroom_seed` (`MEET_TITLE`,`MEET_CATE_ID`,`MEET_CATE_NAME`,`MEET_STATUS`,`MEET_ORDER`,`MEET_VOUCH`,`MEET_DAYS`,`MEET_VIEW_CNT`,`MEET_MAX_CNT`,`MEET_FORMS`,`MEET_OBJ`,`ADD_TIME`,`EDIT_TIME`) SELECT j.title,3,'计算机机房',1,200+j.ord,0,@days,0,60,'[]',JSON_SET(@times,'$.tag',JSON_ARRAY('计算机机房')),UNIX_TIMESTAMP()*1000,UNIX_TIMESTAMP()*1000 FROM JSON_TABLE('["文观楼 515","文观楼 516","文观楼 517","文观楼 518","群观楼 F111 财务管理专业机房"]','$[*]' COLUMNS(ord FOR ORDINALITY,title VARCHAR(255) PATH '$')) j;
INSERT INTO `tmp_turboroom_seed` (`MEET_TITLE`,`MEET_CATE_ID`,`MEET_CATE_NAME`,`MEET_STATUS`,`MEET_ORDER`,`MEET_VOUCH`,`MEET_DAYS`,`MEET_VIEW_CNT`,`MEET_MAX_CNT`,`MEET_FORMS`,`MEET_OBJ`,`ADD_TIME`,`EDIT_TIME`) SELECT j.title,4,'专业实验室',1,300+j.ord,0,@days,0,40,'[]',JSON_SET(@times,'$.tag',JSON_ARRAY('专业实验室')),UNIX_TIMESTAMP()*1000,UNIX_TIMESTAMP()*1000 FROM JSON_TABLE('["文观楼 100 新天地实训室","文观楼 103 康复医学实训中心","文观楼 404 装饰材料实验室","群观楼 F112 虚拟商业环境实训室","群观楼 F114 物理实验室（二）","群观楼 117 物理实验室","群观楼 315 健康管理综合实训室","影视教学实验实训室","工艺制作实验室"]','$[*]' COLUMNS(ord FOR ORDINALITY,title VARCHAR(255) PATH '$')) j;
INSERT INTO `tmp_turboroom_seed` (`MEET_TITLE`,`MEET_CATE_ID`,`MEET_CATE_NAME`,`MEET_STATUS`,`MEET_ORDER`,`MEET_VOUCH`,`MEET_DAYS`,`MEET_VIEW_CNT`,`MEET_MAX_CNT`,`MEET_FORMS`,`MEET_OBJ`,`ADD_TIME`,`EDIT_TIME`) SELECT j.title,5,'语音室',1,400+j.ord,0,@days,0,40,'[]',JSON_SET(@times,'$.tag',JSON_ARRAY('语音室')),UNIX_TIMESTAMP()*1000,UNIX_TIMESTAMP()*1000 FROM JSON_TABLE('["群观楼 112 智能语音室"]','$[*]' COLUMNS(ord FOR ORDINALITY,title VARCHAR(255) PATH '$')) j;
INSERT INTO `tmp_turboroom_seed` (`MEET_TITLE`,`MEET_CATE_ID`,`MEET_CATE_NAME`,`MEET_STATUS`,`MEET_ORDER`,`MEET_VOUCH`,`MEET_DAYS`,`MEET_VIEW_CNT`,`MEET_MAX_CNT`,`MEET_FORMS`,`MEET_OBJ`,`ADD_TIME`,`EDIT_TIME`) SELECT j.title,6,'形体健身房',1,500+j.ord,0,@days,0,30,'[]',JSON_SET(@times,'$.tag',JSON_ARRAY('形体健身房')),UNIX_TIMESTAMP()*1000,UNIX_TIMESTAMP()*1000 FROM JSON_TABLE('["文观楼 101 健身房","文观楼 605 形体室"]','$[*]' COLUMNS(ord FOR ORDINALITY,title VARCHAR(255) PATH '$')) j;
INSERT INTO `tmp_turboroom_seed` (`MEET_TITLE`,`MEET_CATE_ID`,`MEET_CATE_NAME`,`MEET_STATUS`,`MEET_ORDER`,`MEET_VOUCH`,`MEET_DAYS`,`MEET_VIEW_CNT`,`MEET_MAX_CNT`,`MEET_FORMS`,`MEET_OBJ`,`ADD_TIME`,`EDIT_TIME`) SELECT j.title,7,'艺术教室',1,600+j.ord,0,@days,0,40,'[]',JSON_SET(@times,'$.tag',JSON_ARRAY('艺术教室')),UNIX_TIMESTAMP()*1000,UNIX_TIMESTAMP()*1000 FROM JSON_TABLE('["文观楼 405 艺术教室","文观楼 406 艺术教室","文观楼 407 艺术教室","文观楼 408 艺术教室","冰雪艺术实验室"]','$[*]' COLUMNS(ord FOR ORDINALITY,title VARCHAR(255) PATH '$')) j;
INSERT INTO `tmp_turboroom_seed` (`MEET_TITLE`,`MEET_CATE_ID`,`MEET_CATE_NAME`,`MEET_STATUS`,`MEET_ORDER`,`MEET_VOUCH`,`MEET_DAYS`,`MEET_VIEW_CNT`,`MEET_MAX_CNT`,`MEET_FORMS`,`MEET_OBJ`,`ADD_TIME`,`EDIT_TIME`) SELECT j.title,8,'体育场馆',1,700+j.ord,0,@days,0,80,'[]',JSON_SET(@times,'$.tag',JSON_ARRAY('体育场馆')),UNIX_TIMESTAMP()*1000,UNIX_TIMESTAMP()*1000 FROM JSON_TABLE('["羽毛球场","足球场","足球场2","篮球场1","篮球场2","篮球场3","篮球场4","排球场1","排球场2","文观楼 102 毽球场地"]','$[*]' COLUMNS(ord FOR ORDINALITY,title VARCHAR(255) PATH '$')) j;

  -- 修复历史演示场地的旧字符串时段格式。
  UPDATE `meetroom_meet` SET `MEET_OBJ`=JSON_SET(`MEET_OBJ`, '$.time', JSON_EXTRACT(@times,'$.time'))
  WHERE JSON_TYPE(JSON_EXTRACT(`MEET_OBJ`,'$.time'))='STRING';
  -- 先准备全部新数据，再更新正式表。任何错误都会回滚场地变更。
  UPDATE `meetroom_meet` m
  JOIN `tmp_turboroom_seed` s ON m.`MEET_TITLE`=s.`MEET_TITLE`
  SET m.`MEET_CATE_ID`=s.`MEET_CATE_ID`,
    m.`MEET_CATE_NAME`=s.`MEET_CATE_NAME`,
    m.`MEET_STATUS`=s.`MEET_STATUS`,
    m.`MEET_ORDER`=s.`MEET_ORDER`,
    m.`MEET_VOUCH`=s.`MEET_VOUCH`,
    m.`MEET_DAYS`=s.`MEET_DAYS`,
    m.`MEET_MAX_CNT`=s.`MEET_MAX_CNT`,
    m.`MEET_FORMS`=s.`MEET_FORMS`,
    m.`EDIT_TIME`=s.`EDIT_TIME`,
    m.`MEET_OBJ`=JSON_SET(m.`MEET_OBJ`, '$.time', JSON_EXTRACT(s.`MEET_OBJ`,'$.time'));
  INSERT INTO `meetroom_meet` (`MEET_TITLE`,`MEET_CATE_ID`,`MEET_CATE_NAME`,`MEET_STATUS`,`MEET_ORDER`,`MEET_VOUCH`,`MEET_DAYS`,`MEET_VIEW_CNT`,`MEET_MAX_CNT`,`MEET_FORMS`,`MEET_OBJ`,`ADD_TIME`,`EDIT_TIME`)
  SELECT s.`MEET_TITLE`,s.`MEET_CATE_ID`,s.`MEET_CATE_NAME`,s.`MEET_STATUS`,s.`MEET_ORDER`,s.`MEET_VOUCH`,s.`MEET_DAYS`,s.`MEET_VIEW_CNT`,s.`MEET_MAX_CNT`,s.`MEET_FORMS`,s.`MEET_OBJ`,s.`ADD_TIME`,s.`EDIT_TIME`
  FROM `tmp_turboroom_seed` s
  WHERE NOT EXISTS (SELECT 1 FROM `meetroom_meet` m WHERE m.`MEET_TITLE`=s.`MEET_TITLE`);
  UPDATE `meetroom_meet` m SET m.`MEET_STATUS`=0
  WHERE m.`MEET_STATUS`=1 AND NOT EXISTS
    (SELECT 1 FROM `tmp_turboroom_seed` s WHERE s.`MEET_TITLE`=m.`MEET_TITLE`);
-- Fill missing covers only. Existing administrator-provided covers are preserved.
UPDATE meetroom_meet
SET MEET_OBJ = JSON_SET(
  CASE WHEN JSON_VALID(MEET_OBJ) AND JSON_TYPE(MEET_OBJ) = 'OBJECT'
       THEN MEET_OBJ ELSE JSON_OBJECT() END,
  '$.cover',
  CASE
    WHEN MEET_CATE_NAME LIKE '%图书%' THEN '/pic/lib-main.png'
    WHEN MEET_CATE_NAME LIKE '%阶梯%' THEN '/pic/cat-classroom.png'
    WHEN MEET_CATE_NAME LIKE '%机房%' OR MEET_CATE_NAME LIKE '%计算机%' THEN '/pic/cat-computer.png'
    WHEN MEET_CATE_NAME LIKE '%实验%' THEN '/pic/cat-lab.png'
    WHEN MEET_CATE_NAME LIKE '%语音%' THEN '/pic/cat-language.png'
    WHEN MEET_CATE_NAME LIKE '%健身%' OR MEET_CATE_NAME LIKE '%形体%' THEN '/pic/cat-gym.png'
    WHEN MEET_CATE_NAME LIKE '%艺术%' THEN '/pic/cat-art.png'
    WHEN MEET_TITLE LIKE '%羽毛球%' THEN '/pic/sport-badminton.png'
    WHEN MEET_TITLE LIKE '%足球%' THEN '/pic/sport-football.png'
    WHEN MEET_TITLE LIKE '%篮球%' THEN '/pic/sport-basketball.png'
    WHEN MEET_TITLE LIKE '%排球%' THEN '/pic/sport-volleyball.png'
    WHEN MEET_TITLE LIKE '%毽球%' THEN '/pic/sport-shuttlecock.png'
    WHEN MEET_CATE_NAME LIKE '%体育%' THEN '/pic/cat-sports.png'
    ELSE '/pic/cat-classroom.png'
  END)
WHERE CASE
  WHEN NOT JSON_VALID(MEET_OBJ) OR MEET_OBJ IS NULL THEN TRUE
  ELSE COALESCE(JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ, '$.cover')), '') IN ('', 'null', '[]', '[""]')
END;

UPDATE meetroom_news
SET NEWS_OBJ = JSON_SET(
  CASE WHEN JSON_VALID(NEWS_OBJ) AND JSON_TYPE(NEWS_OBJ) = 'OBJECT'
       THEN NEWS_OBJ ELSE JSON_OBJECT() END,
  '$.cover', '/pic/news-library.png')
WHERE CASE
  WHEN NOT JSON_VALID(NEWS_OBJ) OR NEWS_OBJ IS NULL THEN TRUE
  ELSE COALESCE(JSON_UNQUOTE(JSON_EXTRACT(NEWS_OBJ, '$.cover')), '') IN ('', 'null', '[]', '[""]')
END;

  COMMIT;
  DROP TEMPORARY TABLE `tmp_turboroom_seed`;
END$$
DELIMITER ;
CALL `turboroom_refresh_venues`();
DROP PROCEDURE `turboroom_refresh_venues`;
SELECT `MEET_CATE_ID`,`MEET_CATE_NAME`,COUNT(*) AS venue_count
FROM `meetroom_meet` WHERE `MEET_STATUS`=1 GROUP BY `MEET_CATE_ID`,`MEET_CATE_NAME`;
