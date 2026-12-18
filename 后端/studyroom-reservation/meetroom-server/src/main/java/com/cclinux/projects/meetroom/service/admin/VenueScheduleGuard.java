package com.cclinux.projects.meetroom.service.admin;

import cn.hutool.json.JSONUtil;
import com.cclinux.framework.exception.AppException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class VenueScheduleGuard {
    private final JdbcTemplate db;
    public VenueScheduleGuard(JdbcTemplate db){this.db=db;}
    public void lock(long id){
        if(db.queryForList("SELECT MEET_ID FROM meetroom_meet WHERE MEET_ID=? FOR UPDATE",id).isEmpty())throw new AppException("场地不存在");
    }
    public List<String> validateSlots(String obj){
        List<String> slots=new ArrayList<>();
        try{
            for(Object raw:JSONUtil.parseObj(obj).getJSONArray("time")){
                String slot=JSONUtil.parseObj(raw).getStr("title");
                if(slot==null || !slot.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]-(?:[01][0-9]|2[0-3]):[0-5][0-9]") || slot.substring(0,5).compareTo(slot.substring(6))>=0)throw new IllegalArgumentException();
                slots.add(slot);
            }
            if(slots.isEmpty() || slots.size()>15)throw new IllegalArgumentException();
            Collections.sort(slots);
            for(int i=1;i<slots.size();i++)if(slots.get(i).substring(0,5).compareTo(slots.get(i-1).substring(6))<0)throw new AppException("同一场地的预约时段不能重叠或重复");
            return slots;
        }catch(AppException e){throw e;}catch(Exception e){throw new AppException("请设置1至15个有效时段，例如08:00-10:00");}
    }
    public void validateChange(long id,long capacity,String obj){
        if(capacity<1 || capacity>10000)throw new AppException("人数上限须为1至10000");
        List<String> slots=validateSlots(obj);
        for(Map<String,Object> row:db.queryForList("SELECT MEET_JOIN_DAY AS day,MEET_JOIN_TIME AS slot,COUNT(*) AS total FROM meetroom_meet_join WHERE MEET_JOIN_MEET_ID=? AND MEET_JOIN_STATUS=1 GROUP BY MEET_JOIN_DAY,MEET_JOIN_TIME",id)){
            if(((Number)row.get("total")).longValue()>capacity)throw new AppException("容量不能低于已有有效预约数量："+row.get("day")+" "+row.get("slot"));
            if(!slots.contains(row.get("slot")))throw new AppException("该时段仍有有效预约，请先处理预约："+row.get("day")+" "+row.get("slot"));
        }
    }
    public void disableRule(long id){db.update("UPDATE meetroom_open_rule SET enabled=FALSE WHERE meet_id=?",id);}
    public void validateDays(long id,Collection<String> days){
        for(String day:db.queryForList("SELECT DISTINCT MEET_JOIN_DAY FROM meetroom_meet_join WHERE MEET_JOIN_MEET_ID=? AND MEET_JOIN_STATUS=1",String.class,id))if(!days.contains(day))throw new AppException("该日期仍有有效预约，请先处理预约："+day);
    }
}
