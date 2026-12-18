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
