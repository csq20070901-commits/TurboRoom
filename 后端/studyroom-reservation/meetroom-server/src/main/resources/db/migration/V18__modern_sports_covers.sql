-- Update old bundled sports demo covers only. User-uploaded covers are preserved.
UPDATE meetroom_meet SET MEET_OBJ=JSON_SET(MEET_OBJ,'$.cover','/pic/campus/sports-v3/sport-badminton.jpg') WHERE JSON_VALID(MEET_OBJ) AND JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.cover'))='/pic/sport-badminton.png';
UPDATE meetroom_meet SET MEET_OBJ=JSON_SET(MEET_OBJ,'$.cover','/pic/campus/sports-v3/sport-basketball.jpg') WHERE JSON_VALID(MEET_OBJ) AND JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.cover'))='/pic/sport-basketball.png';
UPDATE meetroom_meet SET MEET_OBJ=JSON_SET(MEET_OBJ,'$.cover','/pic/campus/sports-v3/sport-football.jpg') WHERE JSON_VALID(MEET_OBJ) AND JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.cover'))='/pic/sport-football.png';
UPDATE meetroom_meet SET MEET_OBJ=JSON_SET(MEET_OBJ,'$.cover','/pic/campus/sports-v3/sport-volleyball.jpg') WHERE JSON_VALID(MEET_OBJ) AND JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.cover'))='/pic/sport-volleyball.png';
UPDATE meetroom_meet SET MEET_OBJ=JSON_SET(MEET_OBJ,'$.cover','/pic/campus/sports-v3/sport-shuttlecock.jpg') WHERE JSON_VALID(MEET_OBJ) AND JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.cover'))='/pic/sport-shuttlecock.png';
