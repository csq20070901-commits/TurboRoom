package com.cclinux.projects.meetroom.controller.admin;
import org.springframework.web.bind.annotation.*;
import com.cclinux.framework.core.domain.ApiResult;
import com.cclinux.projects.meetroom.service.cust.SeatService;
import cn.hutool.core.map.MapUtil;
import cn.hutool.json.JSONUtil;
import java.util.*;
@RestController
public class AdminSeatController extends BaseMyAdminController {
 private final SeatService seats;public AdminSeatController(SeatService s){seats=s;}
 @PostMapping("/admin/meet/seats") public ApiResult list(@RequestBody Map<String,Object> in){return ApiResult.success(seats.list(MapUtil.getLong(in,"meetId",0L),"",""));}
 @PostMapping("/admin/meet/seats/save") public ApiResult save(@RequestBody Map<String,Object> in){seats.configure(MapUtil.getLong(in,"meetId",0L),MapUtil.getInt(in,"count",0),JSONUtil.parseArray(in.get("blocked")).toList(Integer.class),MapUtil.getBool(in,"enabled",false));return ApiResult.success();}
}
