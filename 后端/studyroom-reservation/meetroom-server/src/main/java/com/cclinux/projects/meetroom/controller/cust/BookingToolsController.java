package com.cclinux.projects.meetroom.controller.cust;
import com.cclinux.framework.core.domain.ApiResult;
import com.cclinux.projects.meetroom.service.cust.BookingEngine;
import org.springframework.web.bind.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import cn.hutool.core.map.MapUtil;
import java.util.Map;

@RestController
public class BookingToolsController extends BaseMyCustController {
    private final BookingEngine engine; private final JdbcTemplate db;
    public BookingToolsController(BookingEngine engine,JdbcTemplate db){this.engine=engine;this.db=db;}
    @PostMapping("/meet/waitlist") public ApiResult waitlist(@RequestAttribute long userId,@RequestBody Map<String,Object> in){return ApiResult.success(engine.waitlist(userId,MapUtil.getLong(in,"meetId",0L),MapUtil.getStr(in,"day"),MapUtil.getStr(in,"time")));}
    @PostMapping("/meet/waitlist/list") public ApiResult list(@RequestAttribute long userId){return ApiResult.success(db.queryForList("SELECT w.*,m.MEET_TITLE AS meetTitle FROM meetroom_waitlist w JOIN meetroom_meet m ON m.MEET_ID=w.meet_id WHERE w.user_id=? ORDER BY w.created_at DESC LIMIT 100",userId));}
    @PostMapping("/meet/waitlist/confirm") public ApiResult confirm(@RequestAttribute long userId,@RequestBody Map<String,Object> in){engine.confirmOffer(userId,MapUtil.getLong(in,"id",0L));return ApiResult.success();}
    @PostMapping("/meet/waitlist/cancel") public ApiResult cancel(@RequestAttribute long userId,@RequestBody Map<String,Object> in){engine.cancelWait(userId,MapUtil.getLong(in,"id",0L));return ApiResult.success();}
    @PostMapping("/meet/checkin/token") public ApiResult token(@RequestAttribute long userId,@RequestBody Map<String,Object> in){return ApiResult.success(engine.token(userId,MapUtil.getLong(in,"id",0L)));}
    @PostMapping("/notifications/list") public ApiResult notifications(@RequestAttribute long userId){return ApiResult.success(db.queryForList("SELECT * FROM meetroom_notification WHERE user_id=? ORDER BY id DESC LIMIT 100",userId));}
    @PostMapping("/notifications/read") public ApiResult read(@RequestAttribute long userId,@RequestBody Map<String,Object> in){db.update("UPDATE meetroom_notification SET is_read=TRUE WHERE id=? AND user_id=?",MapUtil.getLong(in,"id",0L),userId);return ApiResult.success();}
}
