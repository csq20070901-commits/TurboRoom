package com.cclinux.projects.meetroom.service.cust;

import com.cclinux.framework.exception.AppException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;

/** User -> room -> session lock order. Database state is shared by every browser/JVM. */
@Service
@Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
public class StudyRoomService {
    private final JdbcTemplate db;
    private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
    private static final long ONLINE_MS=90_000, CREDIT_GRACE_MS=45_000;
    public StudyRoomService(JdbcTemplate db){this.db=db;}
    private long num(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
    private Map<String,Object> first(String sql,Object... args){List<Map<String,Object>> rows=db.queryForList(sql,args);return rows.isEmpty()?null:rows.get(0);}
    private AppException error(String message){return new AppException(message);}
    private void lockUser(long uid){Map<String,Object> u=first("SELECT USER_STATUS FROM meetroom_user WHERE USER_ID=? FOR UPDATE",uid);if(u==null||num(u,"USER_STATUS")!=1)throw error("请使用有效的学生账号");}
    private Map<String,Object> member(long uid){return first("SELECT * FROM meetroom_study_member WHERE user_id=?",uid);}
    private Map<String,Object> active(long uid){return first("SELECT * FROM meetroom_focus_session WHERE user_id=? AND state IN ('RUNNING','PAUSED') FOR UPDATE",uid);}
    private String day(long now){return Instant.ofEpochMilli(now).atZone(ZONE).toLocalDate().toString();}

    public List<Map<String,Object>> rooms(){return db.queryForList("SELECT r.id,r.title,r.description,r.capacity,r.owner_id AS ownerId,(SELECT COUNT(*) FROM meetroom_study_member m JOIN meetroom_user u ON u.USER_ID=m.user_id WHERE m.room_id=r.id AND m.heartbeat_at>? AND u.USER_STATUS=1) AS online FROM meetroom_study_room r WHERE r.archived=0 ORDER BY r.id",System.currentTimeMillis()-ONLINE_MS);}

    public Map<String,Object> create(long uid,String title,String description,int capacity){
        lockUser(uid);title=Objects.toString(title,"").trim();description=Objects.toString(description,"").trim();
        if(title.isEmpty()||title.length()>40||description.length()>200||capacity<2||capacity>100)throw error("房间名称为 1～40 字，简介不超过 200 字，人数为 2～100 人");
        if(db.queryForObject("SELECT COUNT(*) FROM meetroom_study_room WHERE owner_id=? AND archived=0",Integer.class,uid)>=3)throw error("每个账号最多创建三个房间");
        db.update("INSERT INTO meetroom_study_room(title,description,capacity,owner_id,created_at) VALUES(?,?,?,?,?)",title,description,capacity,uid,System.currentTimeMillis());
        return Map.of("id",db.queryForObject("SELECT LAST_INSERT_ID()",Long.class));
    }

    public Map<String,Object> join(long uid,long rid){
        lockUser(uid);long now=System.currentTimeMillis();Map<String,Object> m=member(uid);
        if(m!=null && num(m,"room_id")!=rid)throw error("请先离开当前自习室，再加入其他房间");
        occupy(uid,rid,now);
        return snapshot(uid,now);
    }
    private void occupy(long uid,long rid,long now){
        Map<String,Object> room=first("SELECT * FROM meetroom_study_room WHERE id=? FOR UPDATE",rid);
        if(room==null||num(room,"archived")!=0)throw error("自习室不存在或已关闭，请离开后重新选择");
        int occupied=db.queryForObject("SELECT COUNT(*) FROM meetroom_study_member m JOIN meetroom_user u ON u.USER_ID=m.user_id WHERE m.room_id=? AND m.user_id<>? AND m.heartbeat_at>? AND u.USER_STATUS=1",Integer.class,rid,uid,now-ONLINE_MS);
        if(occupied>=num(room,"capacity"))throw error("自习室已满，请选择其他房间");
        db.update("INSERT INTO meetroom_study_member(user_id,room_id,joined_at,heartbeat_at) VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE heartbeat_at=VALUES(heartbeat_at)",uid,rid,now,now);
    }
    public Map<String,Object> state(long uid){lockUser(uid);return snapshot(uid,System.currentTimeMillis());}
    public Map<String,Object> heartbeat(long uid){
        lockUser(uid);long now=System.currentTimeMillis();Map<String,Object> m=member(uid);
        if(m!=null){occupy(uid,num(m,"room_id"),now);credit(active(uid),now);}
        return snapshot(uid,now);
    }
    public void leave(long uid){
        lockUser(uid);long now=System.currentTimeMillis();Map<String,Object> m=member(uid);
        if(m==null)return;
        first("SELECT id FROM meetroom_study_room WHERE id=? FOR UPDATE",m.get("room_id"));
        Map<String,Object> s=active(uid);if(s!=null){credit(s,now);if(!"COMPLETED".equals(s.get("state")))end(s,now,"ENDED");}
        db.update("DELETE FROM meetroom_study_member WHERE user_id=?",uid);
    }
    public Map<String,Object> start(long uid,int minutes,String goal){return start(uid,minutes,goal,0L);}
    public Map<String,Object> start(long uid,int minutes,String goal,long planId){
        lockUser(uid);long now=System.currentTimeMillis();Map<String,Object> m=member(uid);
        if(m==null)throw error("请先加入自习室");
        occupy(uid,num(m,"room_id"),now);
        goal=Objects.toString(goal,"").trim();if(goal.isEmpty()||goal.length()>120||!Arrays.asList(15,25,45,60).contains(minutes))throw error("请填写不超过 120 字的目标，并选择 15、25、45 或 60 分钟");
        if(active(uid)!=null)throw error("你已有专注任务，请先结束当前任务");
        if(num(preferences(uid),"restUntil")>now)throw error("正在休息，请等待休息结束，或点击跳过休息");
        if(planId>0 && db.queryForObject("SELECT COUNT(*) FROM meetroom_study_plan WHERE id=? AND user_id=? AND completed=FALSE",Integer.class,planId,uid)!=1)throw error("学习任务不存在、已完成或无权访问");
        db.update("INSERT INTO meetroom_focus_session(user_id,room_id,goal,target_ms,created_at,last_credit_at,plan_id) VALUES(?,?,?,?,?,?,?)",uid,m.get("room_id"),goal,minutes*60_000L,now,now,planId>0?planId:null);
        return snapshot(uid,now);
    }
    public Map<String,Object> control(long uid,long id,String action){
        lockUser(uid);long now=System.currentTimeMillis();Map<String,Object> m=member(uid);
        if(m!=null)first("SELECT id FROM meetroom_study_room WHERE id=? FOR UPDATE",m.get("room_id"));
        Map<String,Object> s=first("SELECT * FROM meetroom_focus_session WHERE id=? AND user_id=? FOR UPDATE",id,uid);
        if(s==null)throw error("专注任务不存在或无权操作");
        if(!Arrays.asList("pause","resume","finish").contains(action))throw error("无效操作");
        if(Arrays.asList("COMPLETED","ENDED").contains(s.get("state")))return snapshot(uid,now);
        if("resume".equals(action)){
            if(m==null)throw error("请先加入自习室");
            occupy(uid,num(m,"room_id"),now);
            if("PAUSED".equals(s.get("state")))db.update("UPDATE meetroom_focus_session SET state='RUNNING',last_credit_at=? WHERE id=?",now,id);
        }else{
            credit(s,now);
            if(!"COMPLETED".equals(s.get("state"))){
                if("finish".equals(action))end(s,now,"ENDED");
                else db.update("UPDATE meetroom_focus_session SET state='PAUSED',last_credit_at=? WHERE id=?",now,id);
            }
        }
        return snapshot(uid,now);
    }
    private void end(Map<String,Object> s,long now,String state){
        db.update("UPDATE meetroom_focus_session SET state=?,ended_at=?,last_credit_at=? WHERE id=?",state,now,now,s.get("id"));s.put("state",state);
    }
    private void credit(Map<String,Object> s,long now){
        if(s==null||!"RUNNING".equals(s.get("state")))return;
        long delta=Math.min(Math.min(Math.max(0,now-num(s,"last_credit_at")),CREDIT_GRACE_MS),num(s,"target_ms")-num(s,"accrued_ms"));
        long from=now-delta;
        // Attribute actual credited intervals to their Shanghai calendar dates, including midnight.
        while(from<now){long boundary=Instant.ofEpochMilli(from).atZone(ZONE).toLocalDate().plusDays(1).atStartOfDay(ZONE).toInstant().toEpochMilli();long until=Math.min(now,boundary);
            db.update("INSERT INTO meetroom_focus_daily(user_id,day,focus_ms) VALUES(?,?,?) ON DUPLICATE KEY UPDATE focus_ms=focus_ms+VALUES(focus_ms)",s.get("user_id"),day(from),until-from);from=until;}
        long accrued=num(s,"accrued_ms")+delta;
        db.update("UPDATE meetroom_focus_session SET accrued_ms=?,last_credit_at=? WHERE id=?",accrued,now,s.get("id"));
        s.put("accrued_ms",accrued);s.put("last_credit_at",now);
        if(accrued>=num(s,"target_ms")){
            end(s,now,"COMPLETED");
            db.update("INSERT INTO meetroom_focus_daily(user_id,day,completed_count) VALUES(?,?,1) ON DUPLICATE KEY UPDATE completed_count=completed_count+1",s.get("user_id"),day(now));
            long uid=num(s,"user_id");
            Map<String,Object> preference=preferences(uid);
            int count=db.queryForObject("SELECT completed_count FROM meetroom_focus_daily WHERE user_id=? AND day=?",Integer.class,uid,day(now));
            long minutes=num(preference,"breakMinutes")==0?0:num(preference,count%4==0?"longBreakMinutes":"breakMinutes");
            db.update("UPDATE meetroom_study_preference SET rest_until=? WHERE user_id=?",now+minutes*60000,uid);
        }
    }
    public Map<String,Object> checkin(long uid,String goal){
        lockUser(uid);goal=Objects.toString(goal,"").trim();if(goal.isEmpty()||goal.length()>120)throw error("请填写不超过 120 字的学习目标");long now=System.currentTimeMillis();
        db.update("INSERT IGNORE INTO meetroom_study_checkin(user_id,day,goal,created_at) VALUES(?,?,?,?)",uid,day(now),goal,now);
        return snapshot(uid,now);
    }
    public Map<String,Object> attendance(long uid){
        lockUser(uid);
        return attendanceSummary(uid,LocalDate.now(ZONE),false);
    }
    public Map<String,Object> dailyAttendance(long uid){
        lockUser(uid);
        LocalDate today=LocalDate.now(ZONE);long now=System.currentTimeMillis();
        int inserted=db.update("INSERT IGNORE INTO meetroom_study_attendance(user_id,day,created_at) VALUES(?,?,?)",uid,today.toString(),now);
        return attendanceSummary(uid,today,inserted==1);
    }
    private Map<String,Object> attendanceSummary(long uid,LocalDate today,boolean justCheckedIn){
        List<String> dates=db.queryForList("SELECT day FROM meetroom_study_attendance WHERE user_id=? ORDER BY day DESC",String.class,uid);
        Set<String> signed=new HashSet<>(dates);
        boolean checkedIn=signed.contains(today.toString());
        LocalDate streakDay=checkedIn?today:today.minusDays(1);
        int streak=0;
        while(signed.contains(streakDay.toString())){streak++;streakDay=streakDay.minusDays(1);}
        List<Map<String,Object>> week=new ArrayList<>();
        for(int offset=6;offset>=0;offset--){
            LocalDate date=today.minusDays(offset);
            week.add(Map.of("day",date.toString(),"weekday",date.getDayOfWeek().getValue(),"signed",signed.contains(date.toString())));
        }
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("today",today.toString());result.put("checkedIn",checkedIn);result.put("streak",streak);
        result.put("justCheckedIn",justCheckedIn);result.put("days",week);
        return result;
    }
    public List<Map<String,Object>> leaderboard(String window){
        if(!Arrays.asList("today","week").contains(window))throw error("请选择今日或近七天榜单");
        LocalDate today=LocalDate.now(ZONE);
        return db.queryForList("SELECT d.user_id AS userId,u.USER_NAME AS name,SUM(d.focus_ms) AS focusMs,SUM(d.completed_count) AS completedCount FROM meetroom_focus_daily d JOIN meetroom_user u ON u.USER_ID=d.user_id WHERE d.day BETWEEN ? AND ? AND u.USER_STATUS=1 GROUP BY d.user_id,u.USER_NAME HAVING SUM(d.focus_ms)>0 ORDER BY focusMs DESC,d.user_id LIMIT 20",today.minusDays("week".equals(window)?6:0).toString(),today.toString());
    }
    private Map<String,Object> preferences(long uid){
        db.update("INSERT IGNORE INTO meetroom_study_preference(user_id) VALUES(?)",uid);
        return first("SELECT daily_goal_minutes AS dailyGoalMinutes,break_minutes AS breakMinutes,long_break_minutes AS longBreakMinutes,rest_until AS restUntil FROM meetroom_study_preference WHERE user_id=?",uid);
    }
    public Map<String,Object> savePreferences(long uid,int dailyGoal,int shortBreak,int longBreak){
        lockUser(uid);
        if(dailyGoal<15||dailyGoal>720||!Arrays.asList(0,5,10,15).contains(shortBreak)||!Arrays.asList(15,20,30).contains(longBreak))throw error("每日目标为 15～720 分钟，请选择有效休息时长");
        preferences(uid);
        db.update("UPDATE meetroom_study_preference SET daily_goal_minutes=?,break_minutes=?,long_break_minutes=? WHERE user_id=?",dailyGoal,shortBreak,longBreak,uid);
        return snapshot(uid,System.currentTimeMillis());
    }
    public Map<String,Object> skipRest(long uid){lockUser(uid);preferences(uid);db.update("UPDATE meetroom_study_preference SET rest_until=0 WHERE user_id=?",uid);return snapshot(uid,System.currentTimeMillis());}
    public Map<String,Object> editRoom(long uid,long rid,String title,String description,int capacity){
        lockUser(uid);Map<String,Object> room=ownedRoom(uid,rid);
        title=Objects.toString(title,"").trim();description=Objects.toString(description,"").trim();
        if(title.isEmpty()||title.length()>40||description.length()>200||capacity<2||capacity>100)throw error("房间名称为 1～40 字，简介不超过 200 字，人数为 2～100 人");
        if(online(rid)>capacity)throw error("人数上限不能低于当前在线人数");
        db.update("UPDATE meetroom_study_room SET title=?,description=?,capacity=? WHERE id=?",title,description,capacity,rid);
        return Map.of("id",rid);
    }
    private Map<String,Object> ownedRoom(long uid,long rid){
        Map<String,Object> room=first("SELECT * FROM meetroom_study_room WHERE id=? FOR UPDATE",rid);
        if(room==null||room.get("owner_id")==null||num(room,"owner_id")!=uid||num(room,"archived")!=0)throw error("只能管理自己创建且未关闭的房间");
        return room;
    }
    private int online(long rid){return db.queryForObject("SELECT COUNT(*) FROM meetroom_study_member m JOIN meetroom_user u ON u.USER_ID=m.user_id WHERE m.room_id=? AND m.heartbeat_at>? AND u.USER_STATUS=1",Integer.class,rid,System.currentTimeMillis()-ONLINE_MS);}
    public void closeRoom(long uid,long rid){
        lockUser(uid);Map<String,Object> room=first("SELECT * FROM meetroom_study_room WHERE id=? FOR UPDATE",rid);
        if(room==null||room.get("owner_id")==null||num(room,"owner_id")!=uid)throw error("只能关闭自己创建的房间");
        if(num(room,"archived")!=0)return;
        if(online(rid)>0)throw error("房间仍有在线成员，请待所有人离开后关闭");
        db.update("UPDATE meetroom_study_room SET archived=1 WHERE id=?",rid);
    }
    public Map<String,Object> records(long uid,int page,String state,String date){
        lockUser(uid);date=Objects.toString(date,"");if(page<1||page>10000||!Arrays.asList("","RUNNING","PAUSED","COMPLETED","ENDED").contains(state))throw error("记录筛选条件无效");
        String where=" WHERE user_id=?";List<Object> args=new ArrayList<>();args.add(uid);
        if(!state.isEmpty()){where+=" AND state=?";args.add(state);}
        if(!date.isEmpty()){
            LocalDate selected;try{if(!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new IllegalArgumentException();selected=LocalDate.parse(date);}catch(RuntimeException ex){throw error("日期格式无效");}
            where+=" AND created_at>=? AND created_at<?";
            args.add(selected.atStartOfDay(ZONE).toInstant().toEpochMilli());args.add(selected.plusDays(1).atStartOfDay(ZONE).toInstant().toEpochMilli());
        }
        long total=db.queryForObject("SELECT COUNT(*) FROM meetroom_focus_session"+where,Long.class,args.toArray());
        args.add((page-1)*10);
        List<Map<String,Object>> items=db.queryForList("SELECT id,goal,target_ms AS targetMs,accrued_ms AS focusMs,state,created_at AS createdAt,ended_at AS endedAt FROM meetroom_focus_session"+where+" ORDER BY id DESC LIMIT 10 OFFSET ?",args.toArray());
        return Map.of("items",items,"total",total,"page",page,"size",10);
    }
    public Map<String,Object> stats(long uid){
        lockUser(uid);LocalDate today=LocalDate.now(ZONE);List<Map<String,Object>> days=new ArrayList<>();
        List<Map<String,Object>> rows=db.queryForList("SELECT day,focus_ms AS focusMs,completed_count AS completedCount FROM meetroom_focus_daily WHERE user_id=? AND day BETWEEN ? AND ?",uid,today.minusDays(6).toString(),today.toString());
        long total=0,completed=0;
        for(int offset=6;offset>=0;offset--){String d=today.minusDays(offset).toString();Map<String,Object> row=rows.stream().filter(x->d.equals(x.get("day").toString())).findFirst().orElse(Map.of("focusMs",0,"completedCount",0));total+=num(row,"focusMs");completed+=num(row,"completedCount");days.add(Map.of("day",d,"focusMs",row.get("focusMs"),"completedCount",row.get("completedCount")));}
        return Map.of("days",days,"focusMs",total,"completedCount",completed);
    }
    private Map<String,Object> snapshot(long uid,long now){
        Map<String,Object> out=new LinkedHashMap<>(),m=member(uid);
        Map<String,Object> preference=preferences(uid);out.put("preferences",preference);out.put("restUntil",preference.get("restUntil"));
        out.put("serverNow",now);out.put("presenceGraceMs",ONLINE_MS);out.put("creditGraceMs",CREDIT_GRACE_MS);
        out.put("room",m==null?null:first("SELECT r.*,m.heartbeat_at AS heartbeatAt FROM meetroom_study_room r JOIN meetroom_study_member m ON m.room_id=r.id WHERE m.user_id=?",uid));
        out.put("session",active(uid));
        out.put("members",m==null?Collections.emptyList():db.queryForList("SELECT u.USER_ID AS userId,u.USER_NAME AS name,CASE WHEN s.state='RUNNING' THEN 'FOCUSING' WHEN s.state='PAUSED' THEN 'PAUSED' WHEN COALESCE(p.rest_until,0)>? THEN 'RESTING' ELSE 'ONLINE' END AS state FROM meetroom_study_member m JOIN meetroom_user u ON u.USER_ID=m.user_id LEFT JOIN meetroom_focus_session s ON s.user_id=m.user_id AND s.active_guard=1 LEFT JOIN meetroom_study_preference p ON p.user_id=m.user_id WHERE m.room_id=? AND m.heartbeat_at>? AND u.USER_STATUS=1 ORDER BY m.joined_at,m.user_id LIMIT 100",now,m.get("room_id"),now-ONLINE_MS));
        Map<String,Object> total=first("SELECT focus_ms AS focusMs,completed_count AS completedCount FROM meetroom_focus_daily WHERE user_id=? AND day=?",uid,day(now));
        out.put("today",total==null?Map.of("focusMs",0,"completedCount",0):total);
        out.put("checkin",first("SELECT day,goal,created_at AS createdAt FROM meetroom_study_checkin WHERE user_id=? AND day=?",uid,day(now)));
        out.put("history",db.queryForList("SELECT id,goal,target_ms AS targetMs,accrued_ms AS focusMs,state,created_at AS createdAt,ended_at AS endedAt FROM meetroom_focus_session WHERE user_id=? ORDER BY id DESC LIMIT 10",uid));
        return out;
    }
}
