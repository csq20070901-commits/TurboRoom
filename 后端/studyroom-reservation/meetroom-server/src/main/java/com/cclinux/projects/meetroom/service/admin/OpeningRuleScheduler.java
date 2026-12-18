package com.cclinux.projects.meetroom.service.admin;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;
@Component
public class OpeningRuleScheduler {
 private final OpeningRuleService service; public OpeningRuleScheduler(OpeningRuleService s){service=s;}
 @Scheduled(fixedDelay=3600000,initialDelay=30000) public void refresh(){for(long id:service.enabledIds())try{service.apply(id);}catch(Exception e){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Opening rule refresh failed for venue {}",id);}}
}
