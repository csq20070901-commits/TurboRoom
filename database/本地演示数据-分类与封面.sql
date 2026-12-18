-- 本机演示数据修复脚本（非官方安装脚本，重复执行安全）
-- 作用：把 dev 库的场地分类对齐新版前端六大类，并按楼宇/场地挂回 public/pic 里的实景图
-- 前置：数据库已导入 database/dev-dump.sql，后端已跑完 Flyway V2~V14
-- 用法：mysql -uroot -p --default-character-set=utf8mb4 dev < 本地演示数据-分类与封面.sql

SET NAMES utf8mb4;

-- ---------- 1. 分类对齐（旧分类名 -> 前端六大类） ----------
UPDATE meetroom_meet SET MEET_CATE_NAME='教学楼' WHERE MEET_CATE_NAME IN ('普通教室','阶梯教室');
UPDATE meetroom_meet SET MEET_CATE_NAME='实验室' WHERE MEET_CATE_NAME IN ('计算机机房','专业实验室','语音室');
UPDATE meetroom_meet SET MEET_CATE_NAME='院系楼' WHERE MEET_CATE_NAME IN ('艺术教室','研讨室');
UPDATE meetroom_meet SET MEET_CATE_NAME='其他'   WHERE MEET_CATE_NAME IN ('形体健身房','体育场馆','会议室');
UPDATE meetroom_meet SET MEET_CATE_NAME='考研自习室' WHERE MEET_CATE_NAME='自习室';

-- ---------- 2. 按楼宇/场地挂回实景封面 ----------
-- 教学楼：文观楼 5 张图轮换，群观楼 3 张图轮换
UPDATE meetroom_meet
SET MEET_OBJ = JSON_SET(MEET_OBJ, '$.cover',
  CASE
    WHEN MEET_TITLE LIKE '文观楼%' THEN ELT(1 + MOD(MEET_ID, 5),
      '/pic/teach-w101.png','/pic/meet-201.png','/pic/meet-202.png','/pic/meet-203.png','/pic/teach-m201.png')
    WHEN MEET_TITLE LIKE '群观楼%' THEN ELT(1 + MOD(MEET_ID, 3),
      '/pic/cat-classroom.png','/pic/meet-201.png','/pic/meet-203.png')
    ELSE '/pic/cat-classroom.png'
  END)
WHERE MEET_CATE_NAME = '教学楼';

-- 实验室：机房 / 语音室 / 实验实训分开
UPDATE meetroom_meet
SET MEET_OBJ = JSON_SET(MEET_OBJ, '$.cover',
  CASE
    WHEN MEET_TITLE LIKE '%语音%' THEN '/pic/cat-language.png'
    WHEN MEET_TITLE LIKE '%机房%' OR MEET_TITLE LIKE '%计算机%' OR MEET_TITLE LIKE '文观楼 51%' THEN '/pic/lab-pc.png'
    WHEN MOD(MEET_ID, 2) = 0 THEN '/pic/lab-s102.png'
    ELSE '/pic/cat-lab.png'
  END)
WHERE MEET_CATE_NAME = '实验室';

-- 院系楼：艺术 / 研讨
UPDATE meetroom_meet
SET MEET_OBJ = JSON_SET(MEET_OBJ, '$.cover',
  CASE
    WHEN MEET_TITLE LIKE '%艺术%' THEN '/pic/cat-art.png'
    WHEN MEET_TITLE LIKE '%研讨%' THEN '/pic/dept-jg3f.png'
    ELSE '/pic/dept-q202.png'
  END)
WHERE MEET_CATE_NAME = '院系楼';

-- 考研自习室：D301 与基地自习室各用自己的图
UPDATE meetroom_meet SET MEET_OBJ = JSON_SET(MEET_OBJ, '$.cover', '/pic/ky-d301.png') WHERE MEET_TITLE LIKE '%D301%';
UPDATE meetroom_meet SET MEET_OBJ = JSON_SET(MEET_OBJ, '$.cover', '/pic/ky-jidi.png') WHERE MEET_CATE_NAME='考研自习室' AND MEET_TITLE NOT LIKE '%D301%';

-- 其他：健身房 / 形体室 / 会议室 / 球场
UPDATE meetroom_meet SET MEET_OBJ = JSON_SET(MEET_OBJ, '$.cover', '/pic/other-gym.png') WHERE MEET_TITLE LIKE '%健身房%';
UPDATE meetroom_meet SET MEET_OBJ = JSON_SET(MEET_OBJ, '$.cover', '/pic/cat-gym.png')   WHERE MEET_TITLE LIKE '%形体%';
UPDATE meetroom_meet SET MEET_OBJ = JSON_SET(MEET_OBJ, '$.cover', '/pic/dept-q202.png') WHERE MEET_TITLE LIKE '%Q202%';

-- 图书馆
UPDATE meetroom_meet SET MEET_OBJ = JSON_SET(MEET_OBJ, '$.cover', '/pic/lib-main.png')  WHERE MEET_TITLE LIKE '%安静自习区%';
UPDATE meetroom_meet SET MEET_OBJ = JSON_SET(MEET_OBJ, '$.cover', '/pic/lib-salon.png') WHERE MEET_TITLE LIKE '%共享沙龙%';

-- 兜底：仍无封面的按分类补
UPDATE meetroom_meet
SET MEET_OBJ = JSON_SET(MEET_OBJ, '$.cover',
  CASE MEET_CATE_NAME
    WHEN '图书馆' THEN '/pic/lib-main.png'
    WHEN '教学楼' THEN '/pic/cat-classroom.png'
    WHEN '实验室' THEN '/pic/cat-lab.png'
    WHEN '院系楼' THEN '/pic/dept-jg3f.png'
    WHEN '考研自习室' THEN '/pic/ky-d301.png'
    ELSE '/pic/other-activity.png' END)
WHERE JSON_EXTRACT(MEET_OBJ,'$.cover') IS NULL OR JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.cover')) = '';

-- ---------- 3. 补齐 dump 里缺的示例场地（图书馆 / 考研基地 / 院系楼） ----------
SET @days  = JSON_ARRAY('2026-12-18','2026-12-19','2026-12-20','2026-12-21','2026-12-22');
SET @times = JSON_ARRAY(JSON_OBJECT('title','08:00-10:00'),JSON_OBJECT('title','10:00-12:00'),
                        JSON_OBJECT('title','14:00-16:00'),JSON_OBJECT('title','16:00-18:00'),
                        JSON_OBJECT('title','19:00-21:00'));

INSERT INTO meetroom_meet
(MEET_TITLE, MEET_CATE_ID, MEET_CATE_NAME, MEET_STATUS, MEET_ORDER, MEET_VOUCH, MEET_DAYS, MEET_VIEW_CNT, MEET_MAX_CNT, MEET_FORMS, MEET_OBJ, ADD_TIME, EDIT_TIME, seat_mode)
SELECT * FROM (SELECT '主图书馆 2F 安静自习区' t, 9 c1, '图书馆' c2, 1 c3, 100 c4, 0 c5, @days c6, 0 c7, 60 c8, '[]' c9,
  JSON_OBJECT('tag',JSON_ARRAY('图书馆'),'time',@times,'cover','/pic/lib-main.png') c10, UNIX_TIMESTAMP()*1000 c11, UNIX_TIMESTAMP()*1000 c12, 0 c13) x
WHERE NOT EXISTS (SELECT 1 FROM meetroom_meet WHERE MEET_TITLE='主图书馆 2F 安静自习区');

INSERT INTO meetroom_meet
(MEET_TITLE, MEET_CATE_ID, MEET_CATE_NAME, MEET_STATUS, MEET_ORDER, MEET_VOUCH, MEET_DAYS, MEET_VIEW_CNT, MEET_MAX_CNT, MEET_FORMS, MEET_OBJ, ADD_TIME, EDIT_TIME, seat_mode)
SELECT * FROM (SELECT '主图书馆 1F 共享沙龙' t, 9 c1, '图书馆' c2, 1 c3, 101 c4, 0 c5, @days c6, 0 c7, 40 c8, '[]' c9,
  JSON_OBJECT('tag',JSON_ARRAY('图书馆'),'time',@times,'cover','/pic/lib-salon.png') c10, UNIX_TIMESTAMP()*1000 c11, UNIX_TIMESTAMP()*1000 c12, 0 c13) x
WHERE NOT EXISTS (SELECT 1 FROM meetroom_meet WHERE MEET_TITLE='主图书馆 1F 共享沙龙');

INSERT INTO meetroom_meet
(MEET_TITLE, MEET_CATE_ID, MEET_CATE_NAME, MEET_STATUS, MEET_ORDER, MEET_VOUCH, MEET_DAYS, MEET_VIEW_CNT, MEET_MAX_CNT, MEET_FORMS, MEET_OBJ, ADD_TIME, EDIT_TIME, seat_mode)
SELECT * FROM (SELECT '考研基地 D301 自习室' t, 3 c1, '考研自习室' c2, 1 c3, 102 c4, 0 c5, @days c6, 0 c7, 80 c8, '[]' c9,
  JSON_OBJECT('tag',JSON_ARRAY('考研自习室'),'time',@times,'cover','/pic/ky-d301.png') c10, UNIX_TIMESTAMP()*1000 c11, UNIX_TIMESTAMP()*1000 c12, 0 c13) x
WHERE NOT EXISTS (SELECT 1 FROM meetroom_meet WHERE MEET_TITLE='考研基地 D301 自习室');

INSERT INTO meetroom_meet
(MEET_TITLE, MEET_CATE_ID, MEET_CATE_NAME, MEET_STATUS, MEET_ORDER, MEET_VOUCH, MEET_DAYS, MEET_VIEW_CNT, MEET_MAX_CNT, MEET_FORMS, MEET_OBJ, ADD_TIME, EDIT_TIME, seat_mode)
SELECT * FROM (SELECT '经管楼 3F 研讨室' t, 7 c1, '院系楼' c2, 1 c3, 103 c4, 0 c5, @days c6, 0 c7, 12 c8, '[]' c9,
  JSON_OBJECT('tag',JSON_ARRAY('院系楼'),'time',@times,'cover','/pic/dept-jg3f.png') c10, UNIX_TIMESTAMP()*1000 c11, UNIX_TIMESTAMP()*1000 c12, 0 c13) x
WHERE NOT EXISTS (SELECT 1 FROM meetroom_meet WHERE MEET_TITLE='经管楼 3F 研讨室');

-- ---------- 4. 打开原先关闭的两条场地，并把日期刷成近期 ----------
UPDATE meetroom_meet
SET MEET_STATUS=1, MEET_CATE_NAME='考研自习室', MEET_CATE_ID=3, MEET_DAYS=@days,
    MEET_OBJ=JSON_OBJECT('tag',JSON_ARRAY('考研自习室'),'time',@times,'cover','/pic/teach-w101.png'),
    EDIT_TIME=UNIX_TIMESTAMP()*1000
WHERE MEET_TITLE='文观楼 W301 自习室';

UPDATE meetroom_meet
SET MEET_STATUS=1, MEET_CATE_NAME='其他', MEET_DAYS=@days,
    MEET_OBJ=JSON_OBJECT('tag',JSON_ARRAY('会议室'),'time',@times,'cover','/pic/dept-q202.png'),
    EDIT_TIME=UNIX_TIMESTAMP()*1000
WHERE MEET_TITLE='群观楼 Q202 会议室';

-- ---------- 5. 结果核对 ----------
SELECT MEET_CATE_NAME AS 分类, COUNT(*) AS 场地数,
       COUNT(DISTINCT JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.cover'))) AS 图片种类
FROM meetroom_meet WHERE MEET_STATUS=1 GROUP BY MEET_CATE_NAME ORDER BY 场地数 DESC;
