CREATE TABLE meetroom_knowledge_chunk (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, document_id BIGINT NOT NULL, chunk_no INT NOT NULL,
 title VARCHAR(200) NOT NULL, content TEXT NOT NULL,
 UNIQUE KEY uk_doc_chunk(document_id,chunk_no), FULLTEXT KEY ft_chunk(title,content) WITH PARSER ngram
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO meetroom_knowledge_chunk(document_id,chunk_no,title,content)
SELECT k.id,n.n,k.title,SUBSTRING(k.content,n.n*600+1,700)
FROM meetroom_knowledge k JOIN (
 SELECT a.n+b.n*10 AS n FROM (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) a CROSS JOIN (SELECT 0 n UNION ALL SELECT 1) b
) n ON n.n*600<CHAR_LENGTH(k.content);
