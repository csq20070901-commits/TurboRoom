package com.cclinux.projects.meetroom.service.cust;
import com.cclinux.framework.exception.AppException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
@Service
public class StudyPlanService {
 private final JdbcTemplate db; public StudyPlanService(JdbcTemplate db){this.db=db;}
 public List<Map<String,Object>> list(long uid){return db.queryForList("SELECT p.id,p.title,p.target_minutes AS targetMinutes,p.due_date AS dueDate,p.completed,COALESCE(SUM(s.accrued_ms),0) AS focusMs FROM meetroom_study_plan p LEFT JOIN meetroom_focus_session s ON s.plan_id=p.id AND s.user_id=p.user_id WHERE p.user_id=? GROUP BY p.id ORDER BY p.completed,p.due_date,p.id DESC LIMIT 100",uid);}
 @Transactional public void create(long uid,String title,int target,String due){
  title=Objects.toString(title,"").trim();LocalDate date;
  try{date=LocalDate.parse(due);}catch(Exception e){throw new AppException("请选择有效截止日期");}
  if(title.isEmpty()||title.length()>120||target<15||target>43200)throw new AppException("任务标题不超过120字，计划时长为15至43200分钟");
  db.queryForList("SELECT USER_ID FROM meetroom_user WHERE USER_ID=? FOR UPDATE",uid);
  if(db.queryForObject("SELECT COUNT(*) FROM meetroom_study_plan WHERE user_id=? AND completed=FALSE",Integer.class,uid)>=100)throw new AppException("最多保留100个未完成任务");
  db.update("INSERT INTO meetroom_study_plan(user_id,title,target_minutes,due_date,created_at) VALUES(?,?,?,?,?)",uid,title,target,date.toString(),System.currentTimeMillis());
 }
 @Transactional public void complete(long uid,long id,boolean completed){
  db.queryForList("SELECT USER_ID FROM meetroom_user WHERE USER_ID=? FOR UPDATE",uid);
  if(db.queryForObject("SELECT COUNT(*) FROM meetroom_study_plan WHERE id=? AND user_id=?",Integer.class,id,uid)!=1)throw new AppException("学习任务不存在或无权访问");
  if(db.queryForObject("SELECT COUNT(*) FROM meetroom_focus_session WHERE user_id=? AND plan_id=? AND state IN ('RUNNING','PAUSED')",Integer.class,uid,id)>0)throw new AppException("请先结束关联的专注任务");
  db.update("UPDATE meetroom_study_plan SET completed=? WHERE id=? AND user_id=?",completed,id,uid);
 }
}
