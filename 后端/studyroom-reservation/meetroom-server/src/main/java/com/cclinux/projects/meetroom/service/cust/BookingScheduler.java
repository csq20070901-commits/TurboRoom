package com.cclinux.projects.meetroom.service.cust;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.slf4j.LoggerFactory;

@Component
@EnableScheduling
@ConditionalOnProperty(name="booking.scheduler-enabled",havingValue="true",matchIfMissing=true)
public class BookingScheduler {
    private final BookingEngine engine; private final JdbcTemplate db;
    private long waitingCursor;
    @Value("${booking.checkin-grace-minutes:15}") private int grace;
    public BookingScheduler(BookingEngine engine,JdbcTemplate db){this.engine=engine;this.db=db;}
    @Scheduled(fixedDelay=15000,initialDelay=15000)
    public void tick(){
        db.queryForList("SELECT id FROM meetroom_waitlist WHERE state='OFFERED' AND expires_at<? ORDER BY id LIMIT 100",Long.class,System.currentTimeMillis()).forEach(id->run(id,()->engine.expireOffer(id)));
        db.queryForList("SELECT MEET_JOIN_ID FROM meetroom_meet_join WHERE MEET_JOIN_STATUS=1 AND ((MEET_JOIN_IS_CHECK=1 AND STR_TO_DATE(CONCAT(MEET_JOIN_DAY,' ',RIGHT(MEET_JOIN_TIME,5)),'%Y-%m-%d %H:%i')<CONVERT_TZ(UTC_TIMESTAMP(),'+00:00','+08:00')) OR (MEET_JOIN_IS_CHECK=0 AND TIMESTAMPADD(MINUTE,?,STR_TO_DATE(CONCAT(MEET_JOIN_DAY,' ',LEFT(MEET_JOIN_TIME,5)),'%Y-%m-%d %H:%i'))<CONVERT_TZ(UTC_TIMESTAMP(),'+00:00','+08:00'))) ORDER BY MEET_JOIN_ID LIMIT 500",Long.class,grace).forEach(id->run(id,()->engine.lifecycle(id,grace)));
        // Rotate the scan so full earlier queues cannot starve other venues.
        java.util.List<Long> waiting=db.queryForList("SELECT id FROM meetroom_waitlist WHERE state='WAITING' AND id>? ORDER BY id LIMIT 500",Long.class,waitingCursor);
        if(waiting.isEmpty()) waitingCursor=0;
        else { for(long id:waiting)run(id,()->engine.promote(id)); waitingCursor=waiting.get(waiting.size()-1); }
        db.update("DELETE FROM meetroom_checkin_token WHERE expires_at<?",System.currentTimeMillis());
    }
    private void run(long id,Runnable action){try{action.run();}catch(Exception e){LoggerFactory.getLogger(getClass()).warn("Booking scheduler will retry record {}; errorType={}",id,e.getClass().getSimpleName());}}
}
