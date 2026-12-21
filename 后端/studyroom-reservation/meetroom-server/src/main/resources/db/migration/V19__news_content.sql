-- Support both legacy installations and fresh dumps that already contain NEWS_CONTENT.
SET @news_content_ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='meetroom_news' AND COLUMN_NAME='NEWS_CONTENT')=0,
 'ALTER TABLE meetroom_news ADD COLUMN NEWS_CONTENT LONGTEXT NULL', 'SELECT 1');
PREPARE news_content_stmt FROM @news_content_ddl;
EXECUTE news_content_stmt;
DEALLOCATE PREPARE news_content_stmt;
UPDATE meetroom_news SET NEWS_CONTENT=JSON_UNQUOTE(JSON_EXTRACT(NEWS_OBJ,'$.content'))
WHERE (NEWS_CONTENT IS NULL OR NEWS_CONTENT='') AND JSON_VALID(NEWS_OBJ) AND JSON_EXTRACT(NEWS_OBJ,'$.content') IS NOT NULL;
