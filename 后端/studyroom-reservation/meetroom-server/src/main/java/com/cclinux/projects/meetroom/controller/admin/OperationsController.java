package com.cclinux.projects.meetroom.controller.admin;
import com.cclinux.framework.core.domain.ApiResult;
import com.cclinux.framework.exception.AppException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import cn.hutool.core.map.MapUtil;
import java.util.*;
@RestController
public class OperationsController extends BaseMyAdminController {
    @org.springframework.beans.factory.annotation.Autowired private com.cclinux.projects.meetroom.service.cust.KnowledgeService knowledge;
    private final JdbcTemplate db;
    public OperationsController(JdbcTemplate db){this.db=db;}
    @PostMapping("/admin/operations/summary") public ApiResult summary(){
        Map<String,Object> out=new LinkedHashMap<>();
        out.put("bookingStates",db.queryForList("SELECT MEET_JOIN_STATUS AS state,COUNT(*) AS total,SUM(MEET_JOIN_IS_CHECK=1) AS checkedIn FROM meetroom_meet_join GROUP BY MEET_JOIN_STATUS"));
        out.put("popularSlots",db.queryForList("SELECT MEET_JOIN_TIME AS slot,COUNT(*) AS total FROM meetroom_meet_join WHERE MEET_JOIN_STATUS<>0 GROUP BY MEET_JOIN_TIME ORDER BY total DESC LIMIT 10"));
        out.put("waitlistStates",db.queryForList("SELECT state,COUNT(*) AS total FROM meetroom_waitlist GROUP BY state"));
        out.put("aiStates",db.queryForList("SELECT state,COUNT(*) AS total,AVG(updated_at-created_at) AS averageElapsedMs FROM meetroom_ai_task GROUP BY state"));
        out.put("dailyBookings",db.queryForList("SELECT MEET_JOIN_DAY AS day,COUNT(*) AS total,SUM(MEET_JOIN_STATUS=0) AS cancelled,SUM(MEET_JOIN_IS_CHECK=1) AS checkedIn,SUM(MEET_JOIN_STATUS=3) AS noShow FROM meetroom_meet_join GROUP BY MEET_JOIN_DAY ORDER BY MEET_JOIN_DAY DESC LIMIT 30"));
        out.put("conversion",db.queryForList("SELECT COUNT(*) AS waitlistTotal,SUM(state='CONFIRMED') AS confirmed,SUM(state='EXPIRED') AS expired FROM meetroom_waitlist"));
        return ApiResult.success(out);
    }
    @PostMapping("/admin/knowledge/list") public ApiResult list(){return ApiResult.success(db.queryForList("SELECT * FROM meetroom_knowledge ORDER BY updated_at DESC LIMIT 100"));}
    @org.springframework.transaction.annotation.Transactional
    @PostMapping("/admin/knowledge/save") public ApiResult save(@RequestAttribute long adminId,@RequestBody Map<String,Object> in){
        String title=MapUtil.getStr(in,"title",""),source=MapUtil.getStr(in,"source",""),version=MapUtil.getStr(in,"version",""),content=MapUtil.getStr(in,"content","");
        if(title.isBlank()||title.length()>200||source.isBlank()||source.length()>500||version.isBlank()||version.length()>80||content.isBlank()||content.length()>10000)throw new AppException("请填写标题、来源、版本及不超过一万字的正文");
        long id=MapUtil.getLong(in,"id",0L);
        if(id==0){db.update("INSERT INTO meetroom_knowledge(title,source,version,content,enabled,updated_at) VALUES(?,?,?,?,?,?)",title,source,version,content,MapUtil.getBool(in,"enabled",true),System.currentTimeMillis());id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);}
        else db.update("UPDATE meetroom_knowledge SET title=?,source=?,version=?,content=?,enabled=?,updated_at=? WHERE id=?",title,source,version,content,MapUtil.getBool(in,"enabled",true),System.currentTimeMillis(),id);
        knowledge.rebuild(id);
        return ApiResult.success();
    }
    @PostMapping("/admin/venue/features") public ApiResult features(){return ApiResult.success(db.queryForList("SELECT m.MEET_ID AS meetId,m.MEET_TITLE AS title,COALESCE(f.location,'') AS location,COALESCE(f.equipment,'') AS equipment,COALESCE(f.`accessible`,FALSE) AS `accessible` FROM meetroom_meet m LEFT JOIN meetroom_venue_feature f ON f.meet_id=m.MEET_ID WHERE m.MEET_STATUS=1 ORDER BY m.MEET_ID LIMIT 500"));}
    @PostMapping("/admin/venue/features/save") public ApiResult saveFeature(@RequestBody Map<String,Object> in){
        long mid=MapUtil.getLong(in,"meetId",0L);String location=MapUtil.getStr(in,"location",""),equipment=MapUtil.getStr(in,"equipment","");
        if(location.length()>200 || equipment.length()>500 || db.queryForObject("SELECT COUNT(*) FROM meetroom_meet WHERE MEET_ID=?",Integer.class,mid)!=1)throw new AppException("场地或设施格式错误");
        db.update("INSERT INTO meetroom_venue_feature(meet_id,location,equipment,`accessible`,updated_at) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE location=VALUES(location),equipment=VALUES(equipment),`accessible`=VALUES(`accessible`),updated_at=VALUES(updated_at)",mid,location,equipment,MapUtil.getBool(in,"accessible",false),System.currentTimeMillis());
        return ApiResult.success();
    }
    @PostMapping("/admin/booking/events") public ApiResult events(@RequestBody Map<String,Object> in){return ApiResult.success(db.queryForList("SELECT * FROM meetroom_booking_event WHERE booking_id=? ORDER BY id",MapUtil.getLong(in,"id",0L)));}
}
