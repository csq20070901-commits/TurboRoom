-- If legacy active duplicates exist, migration stops rather than deleting user records.
-- Resolve duplicates with the operator and restart; cancelled records are unrestricted.
ALTER TABLE meetroom_meet_join
 ADD COLUMN ACTIVE_GUARD TINYINT GENERATED ALWAYS AS (CASE WHEN MEET_JOIN_STATUS=1 THEN 1 ELSE NULL END) STORED,
 ADD UNIQUE KEY uk_active_booking(MEET_JOIN_USER_ID,MEET_JOIN_MEET_ID,MEET_JOIN_DAY,MEET_JOIN_TIME,ACTIVE_GUARD);
