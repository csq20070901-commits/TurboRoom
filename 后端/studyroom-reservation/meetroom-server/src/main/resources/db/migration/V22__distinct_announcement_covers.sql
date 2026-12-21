-- Reuse existing approved campus imagery; preserve custom administrator covers.
UPDATE meetroom_news SET NEWS_OBJ=JSON_SET(NEWS_OBJ,'$.cover','/pic/campus/announcements/opening.jpg') WHERE NEWS_TITLE='场地预约开放通知' AND JSON_UNQUOTE(JSON_EXTRACT(NEWS_OBJ,'$.cover'))='/pic/news-library.png';
UPDATE meetroom_news SET NEWS_OBJ=JSON_SET(NEWS_OBJ,'$.cover','/pic/campus/announcements/rules.jpg') WHERE NEWS_TITLE='预约与取消规则说明' AND JSON_UNQUOTE(JSON_EXTRACT(NEWS_OBJ,'$.cover'))='/pic/news-library.png';
UPDATE meetroom_news SET NEWS_OBJ=JSON_SET(NEWS_OBJ,'$.cover','/pic/campus/announcements/etiquette.jpg') WHERE NEWS_TITLE='文明使用场地提醒' AND JSON_UNQUOTE(JSON_EXTRACT(NEWS_OBJ,'$.cover'))='/pic/news-library.png';
