package com.cclinux.projects.meetroom.service.cust;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
@Service
public class VenueRankingService {
    private final JdbcTemplate db;
    public VenueRankingService(JdbcTemplate db){this.db=db;}
    public void enrich(List<Map<String,Object>> candidates,int people,String requirement){
        String text=requirement==null?"":requirement;
        Map<Long,Map<String,Object>> features=new HashMap<>();
        for(Map<String,Object> row:db.queryForList("SELECT * FROM meetroom_venue_feature"))features.put(((Number)row.get("meet_id")).longValue(),row);
        Iterator<Map<String,Object>> it=candidates.iterator();
        while(it.hasNext()){
            Map<String,Object> venue=it.next(),f=features.get(((Number)venue.get("meetId")).longValue());
            String equipment=f==null?"":Objects.toString(f.get("equipment"),""),location=f==null?"":Objects.toString(f.get("location"),"");
            boolean accessible=f!=null && Boolean.TRUE.equals(f.get("accessible"));
            if(text.contains("无障碍") && !accessible){it.remove();continue;}
            List<String> matched=new ArrayList<>(); boolean rejected=false;
            for(String need:Arrays.asList("投影","插座","空调","白板"))if(text.contains(need)){
                if(!equipment.contains(need)){rejected=true;break;} matched.add(need);
            }
            if(rejected){it.remove();continue;}
            long remaining=((Number)venue.get("remaining")).longValue();
            int fit=(int)Math.max(0,Math.min(60,60-((remaining-people)*30/Math.max(1,people))));
            int score=fit+Math.min(30,matched.size()*10)+(accessible && text.contains("无障碍")?10:0);
            venue.put("score",score);venue.put("equipment",equipment);venue.put("location",location);venue.put("accessible",accessible);
            venue.put("scoreReason","容量适配 "+fit+" 分；设备匹配 "+Math.min(30,matched.size()*10)+" 分"+(accessible&&text.contains("无障碍")?"；无障碍匹配 10 分":""));
        }
    }
}
