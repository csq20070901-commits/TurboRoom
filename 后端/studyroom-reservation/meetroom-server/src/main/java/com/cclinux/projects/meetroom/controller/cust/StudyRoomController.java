package com.cclinux.projects.meetroom.controller.cust;
import com.cclinux.framework.core.domain.ApiResult;
import com.cclinux.projects.meetroom.service.cust.StudyRoomService;
import cn.hutool.core.map.MapUtil;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
public class StudyRoomController extends BaseMyCustController {
    private final StudyRoomService study;
    public StudyRoomController(StudyRoomService study){this.study=study;}
    @PostMapping("/study/rooms") public ApiResult rooms(){return ApiResult.success(study.rooms());}
    @PostMapping("/study/create") public ApiResult create(@RequestAttribute long userId,@RequestBody Map<String,Object> in){return ApiResult.success(study.create(userId,MapUtil.getStr(in,"title",""),MapUtil.getStr(in,"description",""),MapUtil.getInt(in,"capacity",20)));}
    @PostMapping("/study/state") public ApiResult state(@RequestAttribute long userId){return ApiResult.success(study.state(userId));}
    @PostMapping("/study/join") public ApiResult join(@RequestAttribute long userId,@RequestBody Map<String,Object> in){return ApiResult.success(study.join(userId,MapUtil.getLong(in,"roomId",0L)));}
    @PostMapping("/study/leave") public ApiResult leave(@RequestAttribute long userId){study.leave(userId);return ApiResult.success();}
    @PostMapping("/study/heartbeat") public ApiResult heartbeat(@RequestAttribute long userId){return ApiResult.success(study.heartbeat(userId));}
    @PostMapping("/study/focus/start") public ApiResult start(@RequestAttribute long userId,@RequestBody Map<String,Object> in){return ApiResult.success(study.start(userId,MapUtil.getInt(in,"minutes",25),MapUtil.getStr(in,"goal",""),MapUtil.getLong(in,"planId",0L)));}
    @PostMapping("/study/focus/control") public ApiResult control(@RequestAttribute long userId,@RequestBody Map<String,Object> in){return ApiResult.success(study.control(userId,MapUtil.getLong(in,"id",0L),MapUtil.getStr(in,"action","")));}
    @PostMapping("/study/checkin") public ApiResult checkin(@RequestAttribute long userId,@RequestBody Map<String,Object> in){return ApiResult.success(study.checkin(userId,MapUtil.getStr(in,"goal","")));}
    @PostMapping("/study/attendance") public ApiResult attendance(@RequestAttribute long userId){return ApiResult.success(study.attendance(userId));}
    @PostMapping("/study/attendance/checkin") public ApiResult dailyAttendance(@RequestAttribute long userId){return ApiResult.success(study.dailyAttendance(userId));}
    @PostMapping("/study/leaderboard") public ApiResult leaderboard(@RequestBody Map<String,Object> in){return ApiResult.success(study.leaderboard(MapUtil.getStr(in,"window","today")));}
    @PostMapping("/study/preferences") public ApiResult preferences(@RequestAttribute long userId,@RequestBody Map<String,Object> in){return ApiResult.success(study.savePreferences(userId,MapUtil.getInt(in,"dailyGoalMinutes",120),MapUtil.getInt(in,"breakMinutes",5),MapUtil.getInt(in,"longBreakMinutes",15)));}
    @PostMapping("/study/rest/skip") public ApiResult skip(@RequestAttribute long userId){return ApiResult.success(study.skipRest(userId));}
    @PostMapping("/study/room/edit") public ApiResult edit(@RequestAttribute long userId,@RequestBody Map<String,Object> in){return ApiResult.success(study.editRoom(userId,MapUtil.getLong(in,"id",0L),MapUtil.getStr(in,"title",""),MapUtil.getStr(in,"description",""),MapUtil.getInt(in,"capacity",20)));}
    @PostMapping("/study/room/close") public ApiResult close(@RequestAttribute long userId,@RequestBody Map<String,Object> in){study.closeRoom(userId,MapUtil.getLong(in,"id",0L));return ApiResult.success();}
    @PostMapping("/study/records") public ApiResult records(@RequestAttribute long userId,@RequestBody Map<String,Object> in){return ApiResult.success(study.records(userId,MapUtil.getInt(in,"page",1),MapUtil.getStr(in,"state",""),MapUtil.getStr(in,"date","")));}
    @PostMapping("/study/stats") public ApiResult stats(@RequestAttribute long userId){return ApiResult.success(study.stats(userId));}
}

