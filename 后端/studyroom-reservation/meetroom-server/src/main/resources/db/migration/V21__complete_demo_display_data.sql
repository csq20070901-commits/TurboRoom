-- Fill empty display content only; all physical facility examples are restricted to tagged demo venues.
-- Preserve existing administrator content, IDs, bookings, users and personal activity.
UPDATE meetroom_meet SET MEET_OBJ=JSON_SET(COALESCE(NULLIF(MEET_OBJ,''),'{}'),'$.desc',
 JSON_ARRAY(JSON_OBJECT('type','text','val',CONCAT(MEET_TITLE,' · ',MEET_CATE_NAME)),
 JSON_OBJECT('type','text','val',CONCAT('系统登记容量为 ',MEET_MAX_CNT,' 人；每笔预约占用一个名额，不代表整场包场。')),
 JSON_OBJECT('type','text','val','请在页面选择可用日期和时段，并在提交后到“我的预约”核对凭证。图片为场景示意，具体设施与现场开放安排请以管理员确认的信息为准。')))
WHERE MEET_STATUS=1 AND (MEET_OBJ IS NULL OR MEET_OBJ='' OR JSON_VALID(MEET_OBJ))
AND (JSON_EXTRACT(COALESCE(NULLIF(MEET_OBJ,''),'{}'),'$.desc') IS NULL
 OR JSON_EXTRACT(MEET_OBJ,'$.desc')=JSON_ARRAY() OR JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.desc'))='');

UPDATE meetroom_setup SET SETUP_VALUE='[{"type": "text", "val": "TurboRoom 校园学习与场地预约平台"}, {"type": "text", "val": "平台提供场地分类与时段查询、预约凭证、选座、候补、校园公告，以及线上自习室、学习计划和专注记录等功能。管理员可维护场地、时段、座位和公告。"}, {"type": "text", "val": "AI助手辅助理解平台规则与查询场地；预约须经本人核对并提交，最终结果以系统实时返回的凭证为准。"}, {"type": "text", "val": "标注“示范”或“演示”的场地及设施用于功能展示，图片为生成场景示意，不代表已经核实的真实学校资产。"}]',EDIT_TIME=UNIX_TIMESTAMP()*1000 WHERE SETUP_KEY='SETUP_CONTENT_ABOUT' AND (TRIM(COALESCE(SETUP_VALUE,'')) IN ('','[]','null') OR SETUP_VALUE='[{"type": "text", "val": "TurboRoom 校园场地预约平台。"}]' OR (JSON_VALID(SETUP_VALUE) AND JSON_LENGTH(SETUP_VALUE)=1 AND JSON_UNQUOTE(JSON_EXTRACT(SETUP_VALUE,'$[0].val'))='TurboRoom 校园场地预约平台。'));
INSERT INTO meetroom_setup(SETUP_TYPE,SETUP_KEY,SETUP_VALUE,ADD_TIME,EDIT_TIME) SELECT '','SETUP_CONTENT_ABOUT','[{"type": "text", "val": "TurboRoom 校园学习与场地预约平台"}, {"type": "text", "val": "平台提供场地分类与时段查询、预约凭证、选座、候补、校园公告，以及线上自习室、学习计划和专注记录等功能。管理员可维护场地、时段、座位和公告。"}, {"type": "text", "val": "AI助手辅助理解平台规则与查询场地；预约须经本人核对并提交，最终结果以系统实时返回的凭证为准。"}, {"type": "text", "val": "标注“示范”或“演示”的场地及设施用于功能展示，图片为生成场景示意，不代表已经核实的真实学校资产。"}]',UNIX_TIMESTAMP()*1000,UNIX_TIMESTAMP()*1000 WHERE NOT EXISTS(SELECT 1 FROM meetroom_setup WHERE SETUP_KEY='SETUP_CONTENT_ABOUT');

UPDATE meetroom_setup SET SETUP_VALUE='[{"type": "text", "val": "平台使用说明"}, {"type": "text", "val": "请使用本人账号，按页面提供的日期和时段预约；每笔预约占用一个名额，团体人数筛选不表示整场包场。未签到的有效预约可在规定条件下取消，系统保留取消记录。"}, {"type": "text", "val": "签到须在配置的签到窗口向现场管理员出示动态码。候补尚未获得正式预约，收到名额后请在页面要求的期限内确认，最终以预约凭证为准。"}, {"type": "text", "val": "学习计划、线上专注计时和每日打卡属于学习辅助记录，与线下场地签到分别统计。摄像头辅助需要主动授权，可随时关闭；检测线索仅供学习提醒。"}, {"type": "text", "val": "请勿在AI对话中输入账号密码、密钥等敏感信息。AI回答可能存在误差，请核对实时页面、公告与管理员说明。演示场地、生成图片和示例设施不构成真实学校开放承诺。"}]',EDIT_TIME=UNIX_TIMESTAMP()*1000 WHERE SETUP_KEY='SETUP_YS' AND (TRIM(COALESCE(SETUP_VALUE,'')) IN ('','[]','null') OR SETUP_VALUE='[{"type": "text", "val": "请按预约时段使用场地，遵守场地管理规定。"}]' OR (JSON_VALID(SETUP_VALUE) AND JSON_LENGTH(SETUP_VALUE)=1 AND JSON_UNQUOTE(JSON_EXTRACT(SETUP_VALUE,'$[0].val'))='请按预约时段使用场地，遵守场地管理规定。'));
INSERT INTO meetroom_setup(SETUP_TYPE,SETUP_KEY,SETUP_VALUE,ADD_TIME,EDIT_TIME) SELECT '','SETUP_YS','[{"type": "text", "val": "平台使用说明"}, {"type": "text", "val": "请使用本人账号，按页面提供的日期和时段预约；每笔预约占用一个名额，团体人数筛选不表示整场包场。未签到的有效预约可在规定条件下取消，系统保留取消记录。"}, {"type": "text", "val": "签到须在配置的签到窗口向现场管理员出示动态码。候补尚未获得正式预约，收到名额后请在页面要求的期限内确认，最终以预约凭证为准。"}, {"type": "text", "val": "学习计划、线上专注计时和每日打卡属于学习辅助记录，与线下场地签到分别统计。摄像头辅助需要主动授权，可随时关闭；检测线索仅供学习提醒。"}, {"type": "text", "val": "请勿在AI对话中输入账号密码、密钥等敏感信息。AI回答可能存在误差，请核对实时页面、公告与管理员说明。演示场地、生成图片和示例设施不构成真实学校开放承诺。"}]',UNIX_TIMESTAMP()*1000,UNIX_TIMESTAMP()*1000 WHERE NOT EXISTS(SELECT 1 FROM meetroom_setup WHERE SETUP_KEY='SETUP_YS');

CREATE TEMPORARY TABLE turboroom_demo_seed_ids AS
SELECT MEET_ID,MEET_MAX_CNT FROM meetroom_meet m
WHERE MEET_STATUS=1 AND MEET_TITLE IN ('主图书馆 示范阅读区','考研基地 示范自习区')
AND JSON_CONTAINS(JSON_EXTRACT(MEET_OBJ,'$.tag'),JSON_QUOTE('演示场地'))
AND NOT EXISTS(SELECT 1 FROM meetroom_meet_join j WHERE j.MEET_JOIN_MEET_ID=m.MEET_ID AND j.MEET_JOIN_STATUS=1);
INSERT INTO meetroom_venue_feature(meet_id,location,equipment,`accessible`,updated_at)
SELECT m.MEET_ID,CONCAT('演示空间 / ',m.MEET_TITLE),'演示配置：插座、阅读灯、无线网络；仅供筛选与预约演示，非实地核验',FALSE,UNIX_TIMESTAMP()*1000
FROM meetroom_meet m JOIN turboroom_demo_seed_ids d ON d.MEET_ID=m.MEET_ID
WHERE NOT EXISTS(SELECT 1 FROM meetroom_venue_feature f WHERE f.meet_id=m.MEET_ID);
-- Do not replace existing seat layouts or maintenance decisions.
CREATE TEMPORARY TABLE turboroom_demo_new_seats AS
SELECT d.* FROM turboroom_demo_seed_ids d JOIN meetroom_meet m ON m.MEET_ID=d.MEET_ID
WHERE m.seat_mode=FALSE AND d.MEET_MAX_CNT BETWEEN 1 AND 200
AND NOT EXISTS(SELECT 1 FROM meetroom_seat s WHERE s.meet_id=d.MEET_ID);
INSERT INTO meetroom_seat(meet_id,seat_no,enabled)
SELECT d.MEET_ID,a.n*10+b.n+1,TRUE FROM turboroom_demo_new_seats d
JOIN (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) a
JOIN (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) b
WHERE a.n*10+b.n+1<=d.MEET_MAX_CNT;
UPDATE meetroom_meet m JOIN turboroom_demo_new_seats d ON d.MEET_ID=m.MEET_ID SET m.seat_mode=TRUE;
DROP TEMPORARY TABLE turboroom_demo_new_seats;
-- Create recurring schedules only for demonstrative venues without a configured rule.
INSERT INTO meetroom_open_rule(meet_id,weekdays,horizon,exclusions,enabled,updated_at)
SELECT d.MEET_ID,'[1,2,3,4,5,6,7]',14,'[]',TRUE,UNIX_TIMESTAMP()*1000 FROM turboroom_demo_seed_ids d
WHERE NOT EXISTS(SELECT 1 FROM meetroom_open_rule r WHERE r.meet_id=d.MEET_ID);
DROP TEMPORARY TABLE turboroom_demo_seed_ids;

INSERT INTO meetroom_knowledge(title,source,version,content,enabled,updated_at) SELECT 'TurboRoom 选座与场地筛选说明','TurboRoom 功能使用说明（非校方正式政策）','demo-v1','选座开启的场地可选择具体座位或自动分配；维护、已占用的座位不可选择，提交时仍会核验库存。设备和位置筛选依赖管理员维护的设施资料；没有资料不代表具备相应设备。“示范”场地的设施条目为演示数据，不能据此认定真实校园资产。',TRUE,UNIX_TIMESTAMP()*1000 WHERE NOT EXISTS(SELECT 1 FROM meetroom_knowledge WHERE title='TurboRoom 选座与场地筛选说明');

INSERT INTO meetroom_knowledge(title,source,version,content,enabled,updated_at) SELECT 'TurboRoom 线上自习与每日打卡说明','TurboRoom 功能使用说明（非校方正式政策）','demo-v1','在“线上自习室”选择房间加入，可记录学习目标、专注与休息、学习计划和历史记录。每日打卡记录学习坚持情况，和线下预约签到不同。摄像头辅助默认关闭，需要主动授权，可随时关闭，检测线索不作为纪律或处罚依据。',TRUE,UNIX_TIMESTAMP()*1000 WHERE NOT EXISTS(SELECT 1 FROM meetroom_knowledge WHERE title='TurboRoom 线上自习与每日打卡说明');

INSERT INTO meetroom_knowledge(title,source,version,content,enabled,updated_at) SELECT 'TurboRoom 公告与异常恢复说明','TurboRoom 功能使用说明（非校方正式政策）','demo-v1','在“校园公告”查看开放说明、预约取消规则和文明使用提示，可通过关键词搜索。列表或详情加载失败时使用重新加载入口。提交预约前核对日期、时段和座位；遇到提交响应异常请先查看“我的预约”，确认后再重试。',TRUE,UNIX_TIMESTAMP()*1000 WHERE NOT EXISTS(SELECT 1 FROM meetroom_knowledge WHERE title='TurboRoom 公告与异常恢复说明');

INSERT INTO meetroom_knowledge_chunk(document_id,chunk_no,title,content)
SELECT k.id,0,k.title,k.content FROM meetroom_knowledge k
WHERE k.version='demo-v1' AND k.source='TurboRoom 功能使用说明（非校方正式政策）'
AND CHAR_LENGTH(k.content)<=600
AND NOT EXISTS(SELECT 1 FROM meetroom_knowledge_chunk c WHERE c.document_id=k.id);
