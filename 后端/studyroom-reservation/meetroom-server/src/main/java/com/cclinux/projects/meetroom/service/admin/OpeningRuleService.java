package com.cclinux.projects.meetroom.service.admin;
import cn.hutool.json.JSONUtil;
import com.cclinux.framework.exception.AppException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
@Service
public class OpeningRuleService {
 private final JdbcTemplate db; private final VenueScheduleGuard guard;
 public OpeningRuleService(JdbcTemplate db,VenueScheduleGuard guard){this.db=db;this.guard=guard;}
 public Map<String,Object> get(long id){List<Map<String,Object>> rows=db.queryForList("SELECT * FROM meetroom_open_rule WHERE meet_id=?",id);return rows.isEmpty()?Collections.emptyMap():rows.get(0);}
 @Transactional public void save(long id,List<Integer> weekdays,int horizon,List<String> exclusions,boolean enabled){
  if(horizon<1||horizon>60||weekdays==null||weekdays.isEmpty()||weekdays.stream().anyMatch(d->d==null||d<1||d>7)||exclusions==null||exclusions.size()>366)throw new AppException("请选择开放星期，滚动天数为1至60天");
  try{for(String d:exclusions)LocalDate.parse(d);}catch(Exception e){throw new AppException("临时关闭日期无效");}
  guard.lock(id);
  db.update("INSERT INTO meetroom_open_rule VALUES(?,?,?,?,?,?) ON DUPLICATE KEY UPDATE weekdays=VALUES(weekdays),horizon=VALUES(horizon),exclusions=VALUES(exclusions),enabled=VALUES(enabled),updated_at=VALUES(updated_at)",id,JSONUtil.toJsonStr(weekdays),horizon,JSONUtil.toJsonStr(exclusions),enabled,System.currentTimeMillis());
  if(enabled)apply(id);
 }
 @Transactional public void apply(long id){
  guard.lock(id);Map<String,Object> rule=get(id);if(rule.isEmpty()||!Boolean.TRUE.equals(rule.get("enabled")))return;
  Set<Integer> weekdays=new HashSet<>(JSONUtil.parseArray(rule.get("weekdays")).toList(Integer.class));
  Set<String> excluded=new HashSet<>(JSONUtil.parseArray(rule.get("exclusions")).toList(String.class));
  SortedSet<String> dates=new TreeSet<>(); LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
  for(int i=0;i<((Number)rule.get("horizon")).intValue();i++){LocalDate d=today.plusDays(i);if(weekdays.contains(d.getDayOfWeek().getValue())&&!excluded.contains(d.toString()))dates.add(d.toString());}
  // Keep already committed bookings visible even when the recurring rule changes.
  dates.addAll(db.queryForList("SELECT DISTINCT MEET_JOIN_DAY FROM meetroom_meet_join WHERE MEET_JOIN_MEET_ID=? AND MEET_JOIN_STATUS=1",String.class,id));
  db.update("UPDATE meetroom_meet SET MEET_DAYS=? WHERE MEET_ID=?",JSONUtil.toJsonStr(dates),id);
 }
 public List<Long> enabledIds(){return db.queryForList("SELECT meet_id FROM meetroom_open_rule WHERE enabled=TRUE",Long.class);}
}
