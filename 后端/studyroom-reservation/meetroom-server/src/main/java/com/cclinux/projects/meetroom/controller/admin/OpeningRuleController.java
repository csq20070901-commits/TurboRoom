package com.cclinux.projects.meetroom.controller.admin;
import com.cclinux.framework.core.domain.ApiResult;
import com.cclinux.projects.meetroom.service.admin.OpeningRuleService;
import cn.hutool.core.map.MapUtil;
import cn.hutool.json.JSONUtil;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController
public class OpeningRuleController extends BaseMyAdminController {
 private final OpeningRuleService rules;public OpeningRuleController(OpeningRuleService s){rules=s;}
 @PostMapping("/admin/meet/open-rule") public ApiResult get(@RequestBody Map<String,Object> in){return ApiResult.success(rules.get(MapUtil.getLong(in,"meetId",0L)));}
 @PostMapping("/admin/meet/open-rule/save") public ApiResult save(@RequestBody Map<String,Object> in){rules.save(MapUtil.getLong(in,"meetId",0L),JSONUtil.parseArray(in.get("weekdays")).toList(Integer.class),MapUtil.getInt(in,"horizon",14),JSONUtil.parseArray(in.get("exclusions")).toList(String.class),MapUtil.getBool(in,"enabled",true));return ApiResult.success();}
}
