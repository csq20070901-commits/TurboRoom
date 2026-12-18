package com.cclinux.projects.meetroom.controller.cust;
import com.cclinux.framework.core.domain.ApiResult;
import com.cclinux.projects.meetroom.service.cust.StudyPlanService;
import cn.hutool.core.map.MapUtil;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController
public class StudyPlanController extends BaseMyCustController {
 private final StudyPlanService service; public StudyPlanController(StudyPlanService s){service=s;}
 @PostMapping("/study/plans") public ApiResult list(@RequestAttribute long userId){return ApiResult.success(service.list(userId));}
 @PostMapping("/study/plans/create") public ApiResult create(@RequestAttribute long userId,@RequestBody Map<String,Object> in){service.create(userId,MapUtil.getStr(in,"title",""),MapUtil.getInt(in,"targetMinutes",60),MapUtil.getStr(in,"dueDate",""));return ApiResult.success();}
 @PostMapping("/study/plans/complete") public ApiResult complete(@RequestAttribute long userId,@RequestBody Map<String,Object> in){service.complete(userId,MapUtil.getLong(in,"id",0L),MapUtil.getBool(in,"completed",true));return ApiResult.success();}
}
