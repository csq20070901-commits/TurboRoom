package com.cclinux.projects.meetroom.service.cust;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import com.cclinux.framework.exception.AppException;
import java.util.*;
@Service
public class SeatService {
 private final JdbcTemplate db;public SeatService(JdbcTemplate db){this.db=db;}
 public Map<String,Object> list(long mid,String day,String slot){
  List<Map<String,Object>> venues=db.queryForList("SELECT seat_mode AS enabled FROM meetroom_meet WHERE MEET_ID=?",mid);
  if(venues.isEmpty())throw new AppException("场地不存在");
  Map<String,Object> out=new LinkedHashMap<>(venues.get(0));
  out.put("seats",db.queryForList("SELECT s.seat_no AS number,s.enabled,EXISTS(SELECT 1 FROM meetroom_meet_join j WHERE j.MEET_JOIN_MEET_ID=s.meet_id AND j.seat_no=s.seat_no AND j.MEET_JOIN_DAY=? AND j.MEET_JOIN_TIME=? AND j.MEET_JOIN_STATUS=1) AS occupied FROM meetroom_seat s WHERE s.meet_id=? ORDER BY s.seat_no",day,slot,mid));return out;
 }
 @Transactional public void configure(long mid,int count,List<Integer> blocked,boolean enabled){
  List<Map<String,Object>> venues=db.queryForList("SELECT MEET_MAX_CNT,seat_mode FROM meetroom_meet WHERE MEET_ID=? FOR UPDATE",mid);
  if(venues.isEmpty())throw new AppException("场地不存在");
  if(count<1||count>200||count>((Number)venues.get(0).get("MEET_MAX_CNT")).intValue()||blocked==null||blocked.stream().anyMatch(n->n==null||n<1||n>count))throw new AppException("座位数量为1至200且不能超过场地容量，封锁编号须在范围内");
  for(Integer number:db.queryForList("SELECT seat_no FROM meetroom_meet_join WHERE MEET_JOIN_MEET_ID=? AND MEET_JOIN_STATUS=1 AND seat_no IS NOT NULL",Integer.class,mid))if(!enabled||number>count||blocked.contains(number))throw new AppException("座位仍有有效预约，不能关闭或移除："+number);
  int maximum=db.queryForObject("SELECT COALESCE(MAX(total),0) FROM (SELECT COUNT(*) AS total FROM meetroom_meet_join WHERE MEET_JOIN_MEET_ID=? AND MEET_JOIN_STATUS=1 GROUP BY MEET_JOIN_DAY,MEET_JOIN_TIME) active_bookings",Integer.class,mid);
  if(enabled&&count-new HashSet<>(blocked).size()<maximum)throw new AppException("可用座位数不能少于已有有效预约数量");
  db.update("DELETE FROM meetroom_seat WHERE meet_id=? AND seat_no>?",mid,count);
  for(int i=1;i<=count;i++)db.update("INSERT INTO meetroom_seat VALUES(?,?,?) ON DUPLICATE KEY UPDATE enabled=VALUES(enabled)",mid,i,!blocked.contains(i));
  db.update("UPDATE meetroom_meet SET seat_mode=? WHERE MEET_ID=?",enabled,mid);
 }
}
