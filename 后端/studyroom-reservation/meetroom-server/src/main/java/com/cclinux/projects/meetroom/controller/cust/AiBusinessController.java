package com.cclinux.projects.meetroom.controller.cust;
import org.springframework.web.bind.annotation.*;
import com.cclinux.framework.core.domain.ApiResult;
import com.cclinux.framework.exception.AppException;
import com.cclinux.projects.meetroom.service.cust.*;
import cn.hutool.core.map.MapUtil;
import javax.servlet.http.HttpServletRequest;
import java.util.*;
import java.time.*;
import java.util.regex.*;

@RestController
public class AiBusinessController extends BaseMyCustController {
    private final AiTaskService tasks; private final AiAssistantService ai; private final KnowledgeService knowledge;
    public AiBusinessController(AiTaskService tasks,AiAssistantService ai,KnowledgeService knowledge){this.tasks=tasks;this.ai=ai;this.knowledge=knowledge;}
    private String role(HttpServletRequest req){return req.getHeader("sub");}
    private long uid(HttpServletRequest req){Object id=req.getAttribute("admin".equals(role(req))?"adminId":"userId");if(!(id instanceof Number))throw new AppException("请先登录");return ((Number)id).longValue();}
    @PostMapping("/ai/capabilities") public ApiResult capabilities(){return ApiResult.success(Map.of("persistentTasks",true,"streaming",true,"businessSearch",true,"knowledgeRetrieval","mysql-ngram"));}
    @PostMapping("/ai/tasks/create") public ApiResult create(HttpServletRequest req,@RequestBody Map<String,Object> in){return ApiResult.success(tasks.create(role(req),uid(req),in));}
    @PostMapping("/ai/tasks/get") public ApiResult get(HttpServletRequest req,@RequestBody Map<String,Object> in){return ApiResult.success(tasks.get(role(req),uid(req),MapUtil.getStr(in,"id")));}
    @PostMapping("/ai/tasks/list") public ApiResult list(HttpServletRequest req){return ApiResult.success(tasks.list(role(req),uid(req)));}
    @PostMapping("/ai/tasks/cancel") public ApiResult cancel(HttpServletRequest req,@RequestBody Map<String,Object> in){tasks.cancel(role(req),uid(req),MapUtil.getStr(in,"id"));return ApiResult.success();}
    @GetMapping(value="/ai/tasks/events",produces="text/event-stream") public org.springframework.web.servlet.mvc.method.annotation.SseEmitter events(HttpServletRequest req,@RequestParam String id){return tasks.events(role(req),uid(req),id);}
    @PostMapping("/ai/knowledge/search") public ApiResult knowledge(@RequestBody Map<String,Object> in){String q=MapUtil.getStr(in,"question","");if(q.length()>2000)throw new AppException("问题过长");return ApiResult.success(knowledge.search(q));}
    @PostMapping("/ai/business/search") public ApiResult search(@RequestBody Map<String,Object> in){
        String q=MapUtil.getStr(in,"question","");if(q.length()>2000)throw new AppException("问题过长");
        Map<String,Object> conditions=new LinkedHashMap<>();
        for(String k:Arrays.asList("day","time","people","category","requirement"))if(in.get(k)!=null && !in.get(k).toString().isBlank())conditions.put(k,in.get(k));
        String retained=MapUtil.getStr(conditions,"requirement","");
        if(retained.length()>2000)throw new AppException("需求过长");
        Set<String> needs=new LinkedHashSet<>();
        for(String need:Arrays.asList("投影","插座","空调","白板","无障碍"))if(q.contains(need)||retained.contains(need))needs.add(need);
        conditions.put("requirement",String.join("、",needs));
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        Matcher date=Pattern.compile("\\d{4}-\\d{2}-\\d{2}").matcher(q);
        if(date.find())conditions.put("day",date.group());else if(q.contains("后天"))conditions.put("day",today.plusDays(2).toString());else if(q.contains("明天"))conditions.put("day",today.plusDays(1).toString());else if(q.contains("今天"))conditions.put("day",today.toString());
        Matcher people=Pattern.compile("(\\d{1,5})\\s*人").matcher(q);if(people.find())conditions.put("people",Integer.parseInt(people.group(1)));
        Matcher time=Pattern.compile("\\d{2}:\\d{2}-\\d{2}:\\d{2}").matcher(q);if(time.find())conditions.put("time",time.group());
        if(q.contains("电脑")||q.contains("计算机")||q.contains("机房"))conditions.put("category","计算机机房");
        else if(q.contains("体育"))conditions.put("category","体育场馆");else if(q.contains("实验"))conditions.put("category","专业实验室");
        List<String> missing=new ArrayList<>();for(String k:Arrays.asList("day","time","people"))if(!conditions.containsKey(k))missing.add(k);
        Map<String,Object> out=new LinkedHashMap<>();out.put("conditions",conditions);out.put("missing",missing);
        if(!missing.isEmpty()){out.put("message","请补充缺少的日期、明确时段或人数；下午不等于一个具体预约时段。");out.put("candidates",Collections.emptyList());}
        else {
            List<Map<String,Object>> candidates=ai.recommend(conditions.get("day").toString(),conditions.get("time").toString(),MapUtil.getInt(conditions,"people",0),MapUtil.getStr(conditions,"category"),MapUtil.getStr(conditions,"requirement"));
            out.put("candidates",candidates);out.put("message","推荐只查询余量，不会自动提交。每个账号预约占一个名额；团体包场请联系管理员。");
        }
        return ApiResult.success(out);
    }
}
