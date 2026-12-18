package com.cclinux.projects.meetroom.controller.cust;
import org.springframework.web.bind.annotation.*;
import com.cclinux.framework.core.domain.ApiResult;
import com.cclinux.projects.meetroom.service.cust.SeatService;
import cn.hutool.core.map.MapUtil;
import java.util.*;
@RestController
public class SeatController extends BaseMyCustController {
 private final SeatService seats;public SeatController(SeatService s){seats=s;}
 @PostMapping("/meet/seats") public ApiResult list(@RequestBody Map<String,Object> in){return ApiResult.success(seats.list(MapUtil.getLong(in,"meetId",0L),MapUtil.getStr(in,"day",""),MapUtil.getStr(in,"time","")));}
}
