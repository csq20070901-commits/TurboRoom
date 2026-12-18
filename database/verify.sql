-- 导入后执行。预期：7 张表、73 个活动场地、下面两个异常计数均为 0。
USE `dev`;
SELECT VERSION() AS mysql_version, DATABASE() AS database_name;
SELECT TABLE_NAME, ENGINE FROM information_schema.TABLES
WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME LIKE 'meetroom_%';
SELECT COUNT(*) AS active_venues FROM meetroom_meet WHERE MEET_STATUS=1;
SELECT COUNT(*) AS invalid_time_data FROM meetroom_meet
WHERE MEET_STATUS=1 AND
  (JSON_TYPE(JSON_EXTRACT(MEET_OBJ,'$.time')) <> 'ARRAY'
   OR JSON_EXTRACT(MEET_OBJ,'$.time') IS NULL
   OR JSON_LENGTH(JSON_EXTRACT(MEET_OBJ,'$.time'))=0);
SELECT COUNT(*) AS expired_venues FROM meetroom_meet
WHERE MEET_STATUS=1 AND NOT EXISTS (
  SELECT 1 FROM JSON_TABLE(MEET_DAYS, '$[*]'
    COLUMNS(day_value VARCHAR(10) PATH '$')) d
  WHERE d.day_value >= DATE_FORMAT(CURDATE(),'%Y-%m-%d')
);
SELECT SETUP_KEY FROM meetroom_setup;
