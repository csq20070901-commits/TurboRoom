-- Replace bundled legacy demo images only; preserve administrator uploads.
UPDATE meetroom_meet SET MEET_OBJ=JSON_SET(MEET_OBJ,'$.cover',CONCAT('/pic/campus/',
 CASE WHEN MEET_CATE_NAME LIKE '%图书%' THEN 'library'
 WHEN MEET_CATE_NAME LIKE '%自习%' OR MEET_CATE_NAME LIKE '%考研%' THEN 'postgraduate'
 WHEN MEET_CATE_NAME IN ('实验室','专业实验室','计算机机房','语音室') THEN 'lab'
 WHEN MEET_CATE_NAME IN ('院系楼','艺术教室','研讨室') THEN 'department'
 WHEN MEET_CATE_NAME IN ('教学楼','普通教室','阶梯教室') THEN 'teaching'
 ELSE 'more' END,'.jpg'))
WHERE JSON_VALID(MEET_OBJ) AND (
 JSON_EXTRACT(MEET_OBJ,'$.cover') IS NULL
 OR JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.cover')) IN ('','null')
 OR JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.cover')) REGEXP '^/pic/(cat-|lib-|teach-|meet-|lab-|dept-|ky-|other-)');
