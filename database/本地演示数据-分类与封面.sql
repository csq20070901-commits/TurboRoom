-- 已由 Flyway V16 自动补齐缺少的演示分类、归档重复入口。
-- 新版图片在 /pic/campus/；请升级并重新打包后端，不要重新导入初始化脚本。
SELECT MEET_CATE_NAME, COUNT(*) AS active_count FROM meetroom_meet WHERE MEET_STATUS=1 GROUP BY MEET_CATE_NAME;
