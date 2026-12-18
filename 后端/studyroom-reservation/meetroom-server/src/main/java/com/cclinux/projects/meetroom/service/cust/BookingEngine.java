package com.cclinux.projects.meetroom.service.cust;

import cn.hutool.json.JSONUtil;
import com.cclinux.framework.exception.AppException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** All capacity-changing operations share database row locks across JVMs. One account occupies one seat. */
@Service
public class BookingEngine {
    @org.springframework.beans.factory.annotation.Value("${booking.checkin-grace-minutes:15}") private int graceMinutes=15;
    private final JdbcTemplate db;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    public BookingEngine(JdbcTemplate db) { this.db = db; }
    private AppException error(String text) { return new AppException(text); }
    private long n(Map<String,Object> m, String k) { return ((Number)m.get(k)).longValue(); }
    private Map<String,Object> one(String sql, Object... args) {
        List<Map<String,Object>> rows = db.queryForList(sql,args);
        if (rows.isEmpty()) throw error("记录不存在或无权操作");
        return rows.get(0);
    }
    private Map<String,Object> lockAccount(long uid) {
        return one("SELECT USER_STATUS FROM meetroom_user WHERE USER_ID=? FOR UPDATE",uid);
    }
    private void lockUser(long uid) {
        Map<String,Object> user = lockAccount(uid);
        if (n(user,"USER_STATUS") != 1) throw error("用户不可用");
    }
    private Map<String,Object> lockMeet(long mid) {
        return one("SELECT * FROM meetroom_meet WHERE MEET_ID=? FOR UPDATE",mid);
    }
    public static LocalDateTime start(String day,String slot) {
        try { return LocalDate.parse(day).atTime(LocalTime.parse(slot.substring(0,5))); }
        catch (RuntimeException e) { throw new AppException("日期或时段格式错误"); }
    }
    private void validate(Map<String,Object> meet,String day,String slot) {
        if (n(meet,"MEET_STATUS") != 1) throw error("该场地已经停止预约");
        if (slot == null || !slot.matches("(?:[01]\\d|2[0-3]):[0-5]\\d-(?:[01]\\d|2[0-3]):[0-5]\\d") || slot.substring(0,5).compareTo(slot.substring(6)) >= 0)
            throw error("请选择有效的预约时段");
        if (!start(day,slot).isAfter(LocalDateTime.now(ZONE))) throw error("该时段已开始，不能预约");
        List<Map<String,Object>> rules=db.queryForList("SELECT * FROM meetroom_open_rule WHERE meet_id=? AND enabled=TRUE",meet.get("MEET_ID"));
        if(!rules.isEmpty()){
            Map<String,Object> rule=rules.get(0);LocalDate date=LocalDate.parse(day),today=LocalDate.now(ZONE);
            if(!JSONUtil.parseArray(rule.get("weekdays")).toList(Integer.class).contains(date.getDayOfWeek().getValue()) || JSONUtil.parseArray(rule.get("exclusions")).contains(day) || date.isBefore(today) || !date.isBefore(today.plusDays(n(rule,"horizon"))))throw error("该日期不在当前开放规则内，已有预约仍保留");
        }
        try {
            if (!JSONUtil.parseArray(meet.get("MEET_DAYS")).contains(day)) throw error("该日期不开放预约");
            boolean found = JSONUtil.parseObj(meet.get("MEET_OBJ")).getJSONArray("time").stream()
                .anyMatch(t -> slot.equals(JSONUtil.parseObj(t).getStr("title")));
            if (!found) throw error("该时段不开放预约");
        } catch (AppException e) { throw e; }
        catch (RuntimeException e) { throw error("场地开放配置无效，请联系管理员"); }
    }
    private boolean conflict(long uid,String day,String slot) {
        return !db.queryForList("SELECT MEET_JOIN_ID FROM meetroom_meet_join WHERE MEET_JOIN_USER_ID=? AND MEET_JOIN_DAY=? AND MEET_JOIN_STATUS=1 AND LEFT(MEET_JOIN_TIME,5)<? AND RIGHT(MEET_JOIN_TIME,5)>?",uid,day,slot.substring(6),slot.substring(0,5)).isEmpty();
    }
    // Reconcile under the venue lock so existing records and older administrative paths are included.
    private int stock(Map<String,Object> meet,String day,String slot) {
        long mid = n(meet,"MEET_ID");
        int used = db.queryForList("SELECT MEET_JOIN_ID FROM meetroom_meet_join WHERE MEET_JOIN_MEET_ID=? AND MEET_JOIN_DAY=? AND MEET_JOIN_TIME=? AND MEET_JOIN_STATUS=1 FOR UPDATE",mid,day,slot).size();
        int capacity = ((Number)meet.get("MEET_MAX_CNT")).intValue();
        if(Boolean.TRUE.equals(meet.get("seat_mode")))capacity=Math.min(capacity,db.queryForObject("SELECT COUNT(*) FROM meetroom_seat WHERE meet_id=? AND enabled=TRUE",Integer.class,mid));
        db.update("INSERT INTO meetroom_slot_stock(meet_id,day,slot,capacity,used_count) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE capacity=VALUES(capacity),used_count=VALUES(used_count)",mid,day,slot,capacity,used);
        return Math.max(0,capacity-used);
    }
    private long insert(long uid,Map<String,Object> meet,String day,String slot,String forms,String obj) {return insert(uid,meet,day,slot,forms,obj,0);}
    private long insert(long uid,Map<String,Object> meet,String day,String slot,String forms,String obj,int requestedSeat) {
        long now=System.currentTimeMillis(), mid=n(meet,"MEET_ID");
        Integer seat=null;
        if(Boolean.TRUE.equals(meet.get("seat_mode"))){
            List<Integer> free=db.queryForList("SELECT s.seat_no FROM meetroom_seat s WHERE s.meet_id=? AND s.enabled=TRUE AND (?=0 OR s.seat_no=?) AND NOT EXISTS(SELECT 1 FROM meetroom_meet_join j WHERE j.MEET_JOIN_MEET_ID=s.meet_id AND j.seat_no=s.seat_no AND j.MEET_JOIN_DAY=? AND j.MEET_JOIN_TIME=? AND j.MEET_JOIN_STATUS=1) ORDER BY s.seat_no LIMIT 1",Integer.class,mid,requestedSeat,requestedSeat,day,slot);
            if(free.isEmpty())throw error("所选座位已占用或不可用，请刷新座位");seat=free.get(0);
        }else if(requestedSeat!=0)throw error("该场地未开启选座，请刷新页面");
        if (db.update("UPDATE meetroom_slot_stock SET used_count=used_count+1 WHERE meet_id=? AND day=? AND slot=? AND used_count<capacity",mid,day,slot)!=1) throw error("该时段已约满");
        db.update("INSERT INTO meetroom_meet_join(MEET_JOIN_USER_ID,MEET_JOIN_MEET_ID,MEET_JOIN_CODE,MEET_JOIN_FORMS,MEET_JOIN_OBJ,MEET_JOIN_STATUS,MEET_JOIN_TIME,MEET_JOIN_DAY,MEET_JOIN_MEET_TITLE,ADD_TIME,EDIT_TIME) VALUES(?,?,?,?,?,1,?,?,?,?,?)",uid,mid,UUID.randomUUID().toString().replace("-", "").substring(0,20),forms==null?"[]":forms,obj==null?"{}":obj,slot,day,meet.get("MEET_TITLE"),now,now);
        long id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        if(seat!=null)db.update("UPDATE meetroom_meet_join SET seat_no=? WHERE MEET_JOIN_ID=?",seat,id);
        event(id,"user:"+uid,"NONE","RESERVED");
        notify(uid,"预约成功","已为你保留一个名额，请按时到场签到。",id);
        return id;
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public long reserve(long uid,long mid,String day,String slot,String forms,String obj,String requestId) { return reserve(uid,mid,day,slot,forms,obj,requestId,0); }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public long reserve(long uid,long mid,String day,String slot,String forms,String obj,String requestId,int seatNo) {
        if(seatNo<0 || seatNo>200)throw error("座位编号无效");
        lockUser(uid);
        String fingerprint=hash(mid+"|"+day+"|"+slot+"|"+forms+"|"+obj+(seatNo==0?"":"|seat:"+seatNo));
        if(requestId!=null && !requestId.isBlank()) {
            if(!requestId.matches("[a-zA-Z0-9_-]{8,64}")) throw error("预约请求号格式错误");
            List<Map<String,Object>> requests=db.queryForList("SELECT * FROM meetroom_booking_request WHERE user_id=? AND request_id=?",uid,requestId);
            if(!requests.isEmpty()) {
                if(!fingerprint.equals(requests.get(0).get("fingerprint"))) throw error("同一请求号不能用于不同预约");
                return n(requests.get(0),"booking_id");
            }
        }
        Map<String,Object> meet=lockMeet(mid);
        validate(meet,day,slot);
        List<Map<String,Object>> existing=db.queryForList("SELECT MEET_JOIN_ID,seat_no FROM meetroom_meet_join WHERE MEET_JOIN_USER_ID=? AND MEET_JOIN_MEET_ID=? AND MEET_JOIN_DAY=? AND MEET_JOIN_TIME=? AND MEET_JOIN_STATUS=1 FOR UPDATE",uid,mid,day,slot);
        long id;
        if(!existing.isEmpty()){
            if(seatNo>0 && !java.util.Objects.equals(existing.get(0).get("seat_no"),seatNo))throw error("你已有该场次预约，如需换座请先取消");
            id=n(existing.get(0),"MEET_JOIN_ID");
        }
        else {
            if(conflict(uid,day,slot)) throw error("你在该时间已有其他预约，请先处理时间冲突");
            if(stock(meet,day,slot)<=0) throw error("该时段已约满，可加入候补");
            if(!db.queryForList("SELECT id FROM meetroom_waitlist WHERE meet_id=? AND day=? AND slot=? AND state='WAITING' LIMIT 1",mid,day,slot).isEmpty()) throw error("该时段正在按候补顺序分配，请加入候补");
            id=insert(uid,meet,day,slot,forms,obj,seatNo);
        }
        if(requestId!=null && !requestId.isBlank()) db.update("INSERT INTO meetroom_booking_request VALUES(?,?,?,?)",uid,requestId,fingerprint,id);
        return id;
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void cancel(long uid,long id) {
        cancelInternal(uid,id,true);
    }
    private void cancelInternal(long uid,long id,boolean requireActive) {
        if(requireActive) lockUser(uid); else lockAccount(uid);
        Map<String,Object> join=one("SELECT * FROM meetroom_meet_join WHERE MEET_JOIN_ID=? AND MEET_JOIN_USER_ID=?",id,uid);
        Map<String,Object> meet=lockMeet(n(join,"MEET_JOIN_MEET_ID"));
        join=one("SELECT * FROM meetroom_meet_join WHERE MEET_JOIN_ID=? FOR UPDATE",id);
        if(n(join,"MEET_JOIN_STATUS")==0) return;
        if(n(join,"MEET_JOIN_STATUS")!=1 || n(join,"MEET_JOIN_IS_CHECK")==1) throw error("当前预约状态不能取消");
        db.update("UPDATE meetroom_meet_join SET MEET_JOIN_STATUS=0,EDIT_TIME=? WHERE MEET_JOIN_ID=?",System.currentTimeMillis(),id);
        db.update("UPDATE meetroom_waitlist SET state='CANCELLED' WHERE booking_id=?",id);
        event(id,"user:"+uid,"RESERVED","CANCELLED");
        stock(meet,(String)join.get("MEET_JOIN_DAY"),(String)join.get("MEET_JOIN_TIME"));
        notify(uid,"预约已取消","名额已释放，取消记录仍可查阅。",id);
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Map<String,Object> waitlist(long uid,long mid,String day,String slot) {
        lockUser(uid); Map<String,Object> meet=lockMeet(mid); validate(meet,day,slot);
        if(conflict(uid,day,slot)) throw error("你在该时段已有预约");
        List<Map<String,Object>> rows=db.queryForList("SELECT * FROM meetroom_waitlist WHERE user_id=? AND meet_id=? AND day=? AND slot=?",uid,mid,day,slot);
        if(!rows.isEmpty() && Arrays.asList("WAITING","OFFERED").contains(rows.get(0).get("state"))) return rows.get(0);
        if(stock(meet,day,slot)>0 && db.queryForObject("SELECT COUNT(*) FROM meetroom_waitlist WHERE meet_id=? AND day=? AND slot=? AND state='WAITING'",Integer.class,mid,day,slot)==0) throw error("该时段有余量，请直接预约");
        db.update("INSERT INTO meetroom_waitlist(user_id,meet_id,day,slot,created_at) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE state='WAITING',booking_id=NULL,expires_at=NULL,created_at=VALUES(created_at)",uid,mid,day,slot,System.currentTimeMillis());
        return one("SELECT * FROM meetroom_waitlist WHERE user_id=? AND meet_id=? AND day=? AND slot=?",uid,mid,day,slot);
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void confirmOffer(long uid,long wid) {
        lockUser(uid);
        Map<String,Object> row=one("SELECT * FROM meetroom_waitlist WHERE id=? AND user_id=?",wid,uid);
        lockMeet(n(row,"meet_id"));
        row=one("SELECT * FROM meetroom_waitlist WHERE id=? FOR UPDATE",wid);
        if("CONFIRMED".equals(row.get("state"))) return;
        if(!"OFFERED".equals(row.get("state")) || n(row,"expires_at")<=System.currentTimeMillis()) throw error("候补确认已过期");
        Map<String,Object> booking=one("SELECT * FROM meetroom_meet_join WHERE MEET_JOIN_ID=? FOR UPDATE",row.get("booking_id"));
        if(n(booking,"MEET_JOIN_STATUS")!=1) throw error("预约已失效");
        db.update("UPDATE meetroom_waitlist SET state='CONFIRMED' WHERE id=?",wid);
        notify(uid,"候补确认成功","请按时到场签到。",n(row,"booking_id"));
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void cancelAsAdmin(long id,long aid) {
        Map<String,Object> row=one("SELECT MEET_JOIN_USER_ID FROM meetroom_meet_join WHERE MEET_JOIN_ID=?",id);
        cancelInternal(n(row,"MEET_JOIN_USER_ID"),id,false);
        event(id,"admin:"+aid,"CANCELLATION_REQUEST","CANCELLED");
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void cancelWait(long uid,long wid) {
        lockUser(uid); Map<String,Object> row=one("SELECT * FROM meetroom_waitlist WHERE id=? AND user_id=?",wid,uid);
        lockMeet(n(row,"meet_id")); row=one("SELECT * FROM meetroom_waitlist WHERE id=? FOR UPDATE",wid);
        if("OFFERED".equals(row.get("state"))) { cancel(uid,n(row,"booking_id")); }
        else db.update("UPDATE meetroom_waitlist SET state='CANCELLED' WHERE id=? AND state='WAITING'",wid);
    }
    // Called per candidate from a separate scheduler bean, through the transactional proxy.
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void promote(long wid) {
        Map<String,Object> row=one("SELECT * FROM meetroom_waitlist WHERE id=?",wid);
        long uid=n(row,"user_id"); Map<String,Object> account=lockAccount(uid); Map<String,Object> meet=lockMeet(n(row,"meet_id"));
        row=one("SELECT * FROM meetroom_waitlist WHERE id=? FOR UPDATE",wid);
        if(!"WAITING".equals(row.get("state"))) return;
        if(n(account,"USER_STATUS")!=1) { db.update("UPDATE meetroom_waitlist SET state='CANCELLED' WHERE id=?",wid); return; }
        String day=row.get("day").toString(),slot=(String)row.get("slot");
        try { validate(meet,day,slot); } catch(AppException ex) { db.update("UPDATE meetroom_waitlist SET state='EXPIRED' WHERE id=?",wid); return; }
        if(conflict(uid,day,slot)) { db.update("UPDATE meetroom_waitlist SET state='CONFLICT' WHERE id=?",wid); return; }
        if(stock(meet,day,slot)<=0) return;
        if(db.queryForObject("SELECT COUNT(*) FROM meetroom_waitlist WHERE meet_id=? AND day=? AND slot=? AND state='WAITING' AND (created_at<? OR (created_at=? AND id<?))",Integer.class,n(row,"meet_id"),day,slot,row.get("created_at"),row.get("created_at"),wid)>0) return;
        long bid=insert(uid,meet,day,slot,"[]","{}");
        long deadline=Math.min(System.currentTimeMillis()+10*60_000,start(day,slot).atZone(ZONE).toInstant().toEpochMilli());
        db.update("UPDATE meetroom_waitlist SET state='OFFERED',booking_id=?,expires_at=? WHERE id=?",bid,deadline,wid);
        notify(uid,"候补有空位，请限时确认","请在十分钟内且时段开始前确认，逾期自动释放。",bid);
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void expireOffer(long wid) {
        Map<String,Object> row=one("SELECT * FROM meetroom_waitlist WHERE id=?",wid);
        lockAccount(n(row,"user_id")); Map<String,Object> meet=lockMeet(n(row,"meet_id"));
        row=one("SELECT * FROM meetroom_waitlist WHERE id=? FOR UPDATE",wid);
        if(!"OFFERED".equals(row.get("state")) || n(row,"expires_at")>System.currentTimeMillis()) return;
        db.update("UPDATE meetroom_meet_join SET MEET_JOIN_STATUS=0,EDIT_TIME=? WHERE MEET_JOIN_ID=? AND MEET_JOIN_STATUS=1 AND MEET_JOIN_IS_CHECK=0",System.currentTimeMillis(),row.get("booking_id"));
        db.update("UPDATE meetroom_waitlist SET state='EXPIRED' WHERE id=?",wid);
        stock(meet,row.get("day").toString(),(String)row.get("slot"));
        event(n(row,"booking_id"),"scheduler","RESERVED","CANCELLED");
        notify(n(row,"user_id"),"候补确认已过期","名额已释放，可重新选择时段。",n(row,"booking_id"));
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void lifecycle(long id,int grace) {
        Map<String,Object> join=one("SELECT * FROM meetroom_meet_join WHERE MEET_JOIN_ID=?",id);
        lockAccount(n(join,"MEET_JOIN_USER_ID")); Map<String,Object> meet=lockMeet(n(join,"MEET_JOIN_MEET_ID"));
        join=one("SELECT * FROM meetroom_meet_join WHERE MEET_JOIN_ID=? FOR UPDATE",id);
        if(n(join,"MEET_JOIN_STATUS")!=1) return;
        String day=(String)join.get("MEET_JOIN_DAY"),slot=(String)join.get("MEET_JOIN_TIME");
        LocalDateTime now=LocalDateTime.now(ZONE),begin=start(day,slot),end=LocalDate.parse(day).atTime(LocalTime.parse(slot.substring(6)));
        int target=n(join,"MEET_JOIN_IS_CHECK")==1 ? (now.isAfter(end)?2:1) : (now.isAfter(begin.plusMinutes(grace))?3:1);
        if(target==1) return;
        db.update("UPDATE meetroom_meet_join SET MEET_JOIN_STATUS=?,EDIT_TIME=? WHERE MEET_JOIN_ID=?",target,System.currentTimeMillis(),id);
        stock(meet,day,slot); event(id,"scheduler",n(join,"MEET_JOIN_IS_CHECK")==1?"CHECKED_IN":"RESERVED",target==2?"COMPLETED":"NO_SHOW");
        notify(n(join,"MEET_JOIN_USER_ID"),target==2?"预约已完成":"未签到预约已释放",target==2?"感谢使用校园场地。":"已超过签到宽限时间，资源已释放。",id);
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Map<String,Object> token(long uid,long id) {
        lockUser(uid); Map<String,Object> join=one("SELECT * FROM meetroom_meet_join WHERE MEET_JOIN_ID=? AND MEET_JOIN_USER_ID=?",id,uid);
        lockMeet(n(join,"MEET_JOIN_MEET_ID")); join=one("SELECT * FROM meetroom_meet_join WHERE MEET_JOIN_ID=? FOR UPDATE",id);
        if(n(join,"MEET_JOIN_STATUS")!=1 || n(join,"MEET_JOIN_IS_CHECK")==1) throw error("当前状态不可生成签到码");
        if(db.queryForObject("SELECT COUNT(*) FROM meetroom_waitlist WHERE booking_id=? AND state='OFFERED'",Integer.class,id)>0) throw error("请先确认候补名额");
        String token=UUID.randomUUID().toString()+UUID.randomUUID(); long expiry=System.currentTimeMillis()+60_000;
        db.update("DELETE FROM meetroom_checkin_token WHERE booking_id=?",id);
        db.update("INSERT INTO meetroom_checkin_token VALUES(?,?,?)",hash(token),id,expiry);
        return Map.of("token",token,"expiresAt",expiry);
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void checkin(long id,int flag,String actor) {
        Map<String,Object> join=one("SELECT * FROM meetroom_meet_join WHERE MEET_JOIN_ID=?",id);
        lockMeet(n(join,"MEET_JOIN_MEET_ID")); join=one("SELECT * FROM meetroom_meet_join WHERE MEET_JOIN_ID=? FOR UPDATE",id);
        if(flag!=1) throw error("签到后不可撤销，请通过审计流程处理");
        if(n(join,"MEET_JOIN_STATUS")!=1) throw error("该预约已经失效");
        if(n(join,"MEET_JOIN_IS_CHECK")==1) return;
        if(db.queryForObject("SELECT COUNT(*) FROM meetroom_waitlist WHERE booking_id=? AND state='OFFERED'",Integer.class,id)>0) throw error("候补尚未确认");
        LocalDateTime now=LocalDateTime.now(ZONE),begin=start((String)join.get("MEET_JOIN_DAY"),(String)join.get("MEET_JOIN_TIME"));
        if(now.isBefore(begin.minusMinutes(30)) || now.isAfter(begin.plusMinutes(graceMinutes))) throw error("签到时间为开始前30分钟至开始后"+graceMinutes+"分钟");
        db.update("UPDATE meetroom_meet_join SET MEET_JOIN_IS_CHECK=1,MEET_JOIN_CHECK_TIME=? WHERE MEET_JOIN_ID=?",System.currentTimeMillis(),id);
        db.update("DELETE FROM meetroom_checkin_token WHERE booking_id=?",id);
        event(id,actor,"RESERVED","CHECKED_IN");
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void scan(long mid,String raw,long aid) {
        Map<String,Object> row=one("SELECT * FROM meetroom_checkin_token WHERE token_hash=?",hash(raw));
        Map<String,Object> join=one("SELECT * FROM meetroom_meet_join WHERE MEET_JOIN_ID=? AND MEET_JOIN_MEET_ID=?",row.get("booking_id"),mid);
        lockMeet(mid); row=one("SELECT * FROM meetroom_checkin_token WHERE token_hash=? FOR UPDATE",hash(raw));
        if(n(row,"expires_at")<=System.currentTimeMillis()) throw error("签到码已过期，请刷新");
        checkin(n(join,"MEET_JOIN_ID"),1,"admin:"+aid);
    }
    public void event(long id,String actor,String from,String to) { db.update("INSERT INTO meetroom_booking_event(booking_id,actor,from_state,to_state,created_at) VALUES(?,?,?,?,?)",id,actor,from,to,System.currentTimeMillis()); }
    public void notify(long uid,String title,String body,long bid) { db.update("INSERT INTO meetroom_notification(user_id,title,body,booking_id,created_at) VALUES(?,?,?,?,?)",uid,title,body,bid,System.currentTimeMillis()); }
    public static String hash(String text) {
        try { byte[] bytes=MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)); StringBuilder b=new StringBuilder(); for(byte x:bytes)b.append(String.format("%02x",x)); return b.toString(); }
        catch(Exception e) { throw new IllegalStateException(e); }
    }
}
