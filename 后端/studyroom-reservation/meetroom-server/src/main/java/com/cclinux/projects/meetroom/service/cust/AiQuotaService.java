package com.cclinux.projects.meetroom.service.cust;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import com.cclinux.framework.exception.AppException;
import java.util.Map;
@Service
public class AiQuotaService {
    private final JdbcTemplate db;
    public AiQuotaService(JdbcTemplate db){this.db=db;}
    @Transactional
    public void consume(String role,long uid){
        String day=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).toString();long minute=System.currentTimeMillis()/60000;
        db.update("INSERT IGNORE INTO meetroom_ai_quota(owner_role,owner_id,day) VALUES(?,?,?)",role,uid,day);
        Map<String,Object> row=db.queryForMap("SELECT * FROM meetroom_ai_quota WHERE owner_role=? AND owner_id=? AND day=? FOR UPDATE",role,uid,day);
        int total=((Number)row.get("request_count")).intValue(),count=((Number)row.get("minute_start")).longValue()==minute?((Number)row.get("minute_count")).intValue():0;
        if(total>=200 || count>=10)throw new AppException("AI 额度限制：每分钟最多10次，每天最多200次，请稍后重试");
        db.update("UPDATE meetroom_ai_quota SET request_count=request_count+1,minute_start=?,minute_count=? WHERE owner_role=? AND owner_id=? AND day=?",minute,count+1,role,uid,day);
    }
}
