package com.cclinux.projects.meetroom.service.cust;
import cn.hutool.json.JSONUtil;
import com.cclinux.framework.exception.AppException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.EnableScheduling;
import java.util.*;
import java.util.concurrent.*;
import javax.annotation.PreDestroy;
import io.micrometer.core.instrument.MeterRegistry;

@Service
@EnableScheduling
public class AiTaskService {
    @org.springframework.beans.factory.annotation.Autowired private AiQuotaService quotaService;
    private final JdbcTemplate db; private final AiAssistantService ai; private final MeterRegistry metrics;
    private final ThreadPoolExecutor workers=new ThreadPoolExecutor(2,2,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(4),new ThreadPoolExecutor.AbortPolicy());
    private final ScheduledExecutorService streams=Executors.newScheduledThreadPool(1);
    public AiTaskService(JdbcTemplate db,AiAssistantService ai,MeterRegistry metrics){this.db=db;this.ai=ai;this.metrics=metrics;}
    @Transactional
    public Map<String,Object> create(String role,long uid,Map<String,Object> input){
        String question=Objects.toString(input.get("question"),"").trim(),key=Objects.toString(input.get("requestKey"),""),cid=Objects.toString(input.get("conversationId"),"");
        if(question.isEmpty() || question.length()>2000 || !key.matches("[a-zA-Z0-9_-]{8,64}") || cid.length()>80) throw new AppException("问题、会话或请求号格式错误");
        String payload=JSONUtil.toJsonStr(input); if(payload.length()>20000) throw new AppException("历史对话过长");
        // Quota row doubles as per-account cross-instance mutex.
        String day=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).toString();
        db.update("INSERT IGNORE INTO meetroom_ai_quota(owner_role,owner_id,day) VALUES(?,?,?)",role,uid,day);
        int quota=db.queryForObject("SELECT request_count FROM meetroom_ai_quota WHERE owner_role=? AND owner_id=? AND day=? FOR UPDATE",Integer.class,role,uid,day);
        List<Map<String,Object>> existing=db.queryForList("SELECT * FROM meetroom_ai_task WHERE owner_role=? AND owner_id=? AND request_key=?",role,uid,key);
        if(!existing.isEmpty()) {
            if(!payload.equals(existing.get(0).get("payload"))) throw new AppException("同一请求号不能用于不同问题");
            return publicTask(existing.get(0));
        }
        if(quota>=200) throw new AppException("今日 AI 请求额度已用完");
        if(db.queryForObject("SELECT COUNT(*) FROM meetroom_ai_task WHERE owner_role=? AND owner_id=? AND created_at>?",Integer.class,role,uid,System.currentTimeMillis()-60000)>=10) throw new AppException("提问过于频繁，请稍后重试");
        if(db.queryForObject("SELECT COUNT(*) FROM meetroom_ai_task WHERE owner_role=? AND owner_id=? AND state IN ('QUEUED','RUNNING')",Integer.class,role,uid)>=2) throw new AppException("最多同时运行两个 AI 任务");
        if(db.queryForObject("SELECT COUNT(*) FROM meetroom_ai_task WHERE state='QUEUED'",Integer.class)>=100) throw new AppException("服务繁忙，请稍后重试");
        String id=UUID.randomUUID().toString(); long now=System.currentTimeMillis();
        db.update("INSERT INTO meetroom_ai_task(id,owner_role,owner_id,conversation_id,request_key,payload,answer,created_at,updated_at) VALUES(?,?,?,?,?,?, '',?,?)",id,role,uid,cid,key,payload,now,now);
        quotaService.consume(role,uid);
        return get(role,uid,id);
    }
    public Map<String,Object> get(String role,long uid,String id){
        List<Map<String,Object>> rows=db.queryForList("SELECT * FROM meetroom_ai_task WHERE id=? AND owner_role=? AND owner_id=?",id,role,uid);
        if(rows.isEmpty()) throw new AppException("任务不存在或无权访问"); return publicTask(rows.get(0));
    }
    public List<Map<String,Object>> list(String role,long uid){
        List<Map<String,Object>> result=new ArrayList<>();
        db.queryForList("SELECT * FROM meetroom_ai_task WHERE owner_role=? AND owner_id=? ORDER BY created_at DESC LIMIT 100",role,uid).forEach(row->result.add(publicTask(row))); return result;
    }
    private Map<String,Object> publicTask(Map<String,Object> row){
        Map<String,Object> out=new LinkedHashMap<>();
        for(String k:Arrays.asList("id","conversation_id","state","answer","error","created_at","updated_at"))out.put(k,row.get(k));
        Map<String,Object> payload=JSONUtil.toBean(row.get("payload").toString(),Map.class);
        out.put("question",payload.get("question")); return out;
    }
    public void cancel(String role,long uid,String id){get(role,uid,id);db.update("UPDATE meetroom_ai_task SET state='CANCELLED',updated_at=? WHERE id=? AND owner_role=? AND owner_id=? AND state IN ('QUEUED','RUNNING')",System.currentTimeMillis(),id,role,uid);}
    @Scheduled(fixedDelay=1000)
    public void dispatch(){
        long now=System.currentTimeMillis();
        // A stale task is failed explicitly, never reissued silently to a billable model.
        db.update("UPDATE meetroom_ai_task SET state='FAILED',error='生成中断或超时，请手动重试',updated_at=? WHERE state='RUNNING' AND lease_until<?",now,now);
        if(workers.getActiveCount()>=2 || !workers.getQueue().isEmpty())return;
        for(Map<String,Object> row:db.queryForList("SELECT * FROM meetroom_ai_task WHERE state='QUEUED' ORDER BY created_at LIMIT 2")){
            String id=(String)row.get("id");
            if(db.update("UPDATE meetroom_ai_task SET state='RUNNING',lease_until=?,updated_at=? WHERE id=? AND state='QUEUED'",now+90000,now,id)!=1)continue;
            try {workers.execute(()->generate(row));}catch(RejectedExecutionException ex){db.update("UPDATE meetroom_ai_task SET state='QUEUED' WHERE id=? AND state='RUNNING'",id);}
        }
    }
    private void generate(Map<String,Object> row){
        String id=(String)row.get("id"); long started=System.nanoTime(); String outcome="failed";
        try{
            Map<String,Object> payload=JSONUtil.toBean(row.get("payload").toString(),Map.class);
            Object raw=payload.get("history"); List<Map<String,String>> history=raw instanceof List ? (List<Map<String,String>>)raw : Collections.emptyList();
            long[] last={0};
            String result=ai.generate(Objects.toString(payload.get("question"),""),Objects.toString(payload.get("scene"),""),history,answer->{
                if(System.currentTimeMillis()-last[0]<150)return;
                if(db.update("UPDATE meetroom_ai_task SET answer=?,updated_at=? WHERE id=? AND state='RUNNING'",answer,System.currentTimeMillis(),id)!=1)throw new AppException("任务已取消或失效");
                last[0]=System.currentTimeMillis();
            });
            if(db.update("UPDATE meetroom_ai_task SET state='COMPLETED',answer=?,updated_at=? WHERE id=? AND state='RUNNING'",result,System.currentTimeMillis(),id)==1)outcome="completed";
            else outcome="cancelled";
        }catch(Exception e){String text=e instanceof AppException?e.getMessage():"AI 请求失败，请稍后重试";db.update("UPDATE meetroom_ai_task SET state='FAILED',error=?,updated_at=? WHERE id=? AND state='RUNNING'",text,System.currentTimeMillis(),id);}
        finally{metrics.counter("turboroom.ai.tasks","outcome",outcome).increment();metrics.timer("turboroom.ai.duration").record(System.nanoTime()-started,TimeUnit.NANOSECONDS);}
    }
    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter events(String role,long uid,String id){
        get(role,uid,id);
        org.springframework.web.servlet.mvc.method.annotation.SseEmitter emitter=new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(65000L);
        final ScheduledFuture<?>[] task={null};
        Runnable close=()->{if(task[0]!=null)task[0].cancel(false);};
        emitter.onCompletion(close);emitter.onTimeout(close);emitter.onError(e->close.run());
        task[0]=streams.scheduleWithFixedDelay(()->{try{
            Map<String,Object> status=get(role,uid,id);emitter.send(org.springframework.web.servlet.mvc.method.annotation.SseEmitter.event().name("task").data(status));
            if(!Arrays.asList("QUEUED","RUNNING").contains(status.get("state"))){emitter.complete();close.run();}
        }catch(Exception e){emitter.complete();close.run();}},0,400,TimeUnit.MILLISECONDS);
        return emitter;
    }
    @PreDestroy public void close(){workers.shutdownNow();streams.shutdownNow();}
}
