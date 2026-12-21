package com.cclinux.projects.meetroom.service.cust;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cclinux.framework.annotation.LoginIgnore;
import com.cclinux.framework.core.domain.PageParams;
import com.cclinux.framework.core.domain.PageResult;
import com.cclinux.framework.core.mapper.UpdateWhere;
import com.cclinux.framework.core.mapper.Where;
import com.cclinux.framework.core.mapper.WhereJoin;
import com.cclinux.framework.exception.AppException;
import com.cclinux.framework.helper.FormHelper;
import com.cclinux.framework.helper.TimeHelper;
import com.cclinux.projects.meetroom.mapper.MeetJoinMapper;
import com.cclinux.projects.meetroom.mapper.MeetMapper;
import com.cclinux.projects.meetroom.model.MeetJoinModel;
import com.cclinux.projects.meetroom.model.MeetModel;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @Notes: 预约模块业务逻辑
 * @Author: cclinux0730 (weixin)
 * @Date:  3/7 5:41
 * @Ver: ccminicloud-framework 3.2.1
 */

@Service("MeetRoomMeetService")
public class MeetService extends BaseMyCustService {
    @Resource private BookingEngine bookingEngine;
    @Resource private org.springframework.jdbc.core.JdbcTemplate db;

    @Resource(name = "MeetRoomMeetMapper")
    private MeetMapper meetMapper;

    @Resource(name = "MeetRoomMeetJoinMapper")
    private MeetJoinMapper meetJoinMapper;

    /**
     * 找出未过期的日期段
     */
    public List<String> calcDays(String days) {
        List<String> dayList = new ArrayList();

        String today = TimeHelper.time("yyyy-MM-dd");

        JSONArray daysArr = JSONUtil.parseArray(days);
        for (Object t : daysArr) {
            JSONObject object = new JSONObject();

            String day = Convert.toStr(t);
            if (day.compareTo(today) < 0) continue;

            dayList.add(day);
        }

        return dayList;
    }

    /**
     * 预约列表
     */
    @LoginIgnore
    public PageResult getMeetList(PageParams pageRequest) {

        Where<MeetModel> where = new Where<>();
        where.eq("MEET_STATUS", MeetModel.STATUS.NORMAL);

        long cateId = pageRequest.getParamLong("cateId");
        if (NumberUtil.compare(cateId, 0) > 0)
            where.eq("MEET_CATE_ID", cateId);

        // 关键字查询
        String search = pageRequest.getSearch();
        if (StrUtil.isNotEmpty(search)) {
            where.and(wrapper -> {
                wrapper.or().like("MEET_TITLE", search);
            });
        }

        String building = pageRequest.getParamStr("building");
        if (StrUtil.isNotEmpty(building)) where.like("MEET_TITLE", building);
        String roomType = pageRequest.getParamStr("roomType");
        if (StrUtil.isNotEmpty(roomType)) {
            Map<String, List<String>> groups = new HashMap<>();
            groups.put("教学楼", java.util.Arrays.asList("教学楼", "普通教室", "阶梯教室"));
            groups.put("实验室", java.util.Arrays.asList("实验室", "计算机机房", "专业实验室", "语音室"));
            groups.put("院系楼", java.util.Arrays.asList("院系楼", "艺术教室", "研讨室"));
            groups.put("考研自习室", java.util.Arrays.asList("考研自习室", "自习室"));
            groups.put("其他", java.util.Arrays.asList("其他", "形体健身房", "体育场馆", "会议室"));
            where.in("MEET_CATE_NAME", groups.getOrDefault(roomType, java.util.Collections.singletonList(roomType)));
        }
        String day = pageRequest.getParamStr("day");
        if (StrUtil.isNotEmpty(day)) where.like("MEET_DAYS", day);

        // 条件查询
        String sortType = pageRequest.getSortType();
        String sortVal = pageRequest.getSortVal();
        if (StrUtil.isNotEmpty(sortType) && StrUtil.isNotEmpty(sortVal)) {
            switch (sortType) {
                case "cateId": {
                    where.eq("MEET_CATE_ID", Convert.toLong(sortVal));
                    break;
                }
                case "sort": {
                    where.fmtOrderBySort(sortVal, "");
                    break;
                }
            }

        }

        // 排序
        where.orderByAsc("MEET_ORDER");
        where.orderByDesc("MEET_ID");


        Page page = new Page(pageRequest.getPage(), pageRequest.getSize());
        return meetMapper.getPageList(page, where, "MEET_DAYS,MEET_STATUS,MEET_ID,MEET_TITLE,MEET_OBJ," +
                " MEET_CATE_NAME,MEET_MAX_CNT");
    }

    /**
     * 取得我的预约详情
     */
    public Map<String, Object> getMyMeetJoinDetail(long userId, long meetJoinId) {
        Where<MeetJoinModel> where = new Where<>();
        where.eq("MEET_JOIN_ID", meetJoinId);
        where.eq("MEET_JOIN_USER_ID", userId);
        Map<String, Object> ret = meetJoinMapper.getOneMap(where);
        if (ObjectUtil.isEmpty(ret)) return ret;

        long meetId = MapUtil.getLong(ret, "meetJoinMeetId");
        ret.put("meet", meetMapper.getOneMap(meetId, "MEET_TITLE,MEET_START,MEET_END"));

        return ret;
    }


    /**
     * 我的预约预约列表
     */
    @LoginIgnore
    public PageResult getMyMeetJoinList(long userId, PageParams pageRequest) {

        WhereJoin<MeetJoinModel> where = new WhereJoin<>();
        where.leftJoin(MeetModel.class, MeetModel::getMeetId, MeetJoinModel::getMeetJoinMeetId);

        where.eq("t.MEET_JOIN_USER_ID", userId);

        // 关键字查询
        String search = pageRequest.getSearch();
        if (StrUtil.isNotEmpty(search)) {
            where.and(wrapper -> {
                wrapper.or().like("t.MEET_JOIN_CODE", search);
                wrapper.or().like("t1.MEET_TITLE", search);
            });
        }

        // 条件查询
        String sortType = pageRequest.getSortType();
        String sortVal = pageRequest.getSortVal();
        if (StrUtil.isNotEmpty(sortType) && StrUtil.isNotEmpty(sortVal)) {
            switch (sortType) {
                case "sort": {
                    where.fmtOrderBySort(sortVal, "");
                    break;
                }
            }

        }

        // 排序
        where.orderByDesc("MEET_JOIN_ID");


        Page page = new Page(pageRequest.getPage(), pageRequest.getSize());
        return meetJoinMapper.getPageJoinList(page, where, "t.*,t1.MEET_TITLE");
    }

    /**
     * 单个浏览
     */
    @LoginIgnore
    public Map<String, Object> view(long id, long userId) {

        // PV
        UpdateWhere<MeetModel> uw = new UpdateWhere<>();
        uw.eq("MEET_ID", id);
        meetMapper.inc(uw, "MEET_VIEW_CNT");

        Where<MeetModel> where = new Where<>();
        where.eq("MEET_ID", id);
        where.eq("MEET_STATUS", MeetModel.STATUS.NORMAL);

        Map<String, Object> ret = meetMapper.getOneMap(where);
        if (ObjectUtil.isNull((ret))) return null;
        if(Boolean.TRUE.equals(ret.get("seatMode")))ret.put("meetMaxCnt",Math.min(Convert.toInt(ret.get("meetMaxCnt")),db.queryForObject("SELECT COUNT(*) FROM meetroom_seat WHERE meet_id=? AND enabled=TRUE",Integer.class,id)));


        String today = TimeHelper.time("yyyy-MM-dd");

        // 获得预约统计数据
        Where<MeetJoinModel> whereGroup = new Where<MeetJoinModel>();
        whereGroup.ge("MEET_JOIN_DAY", today);
        whereGroup.eq("MEET_JOIN_MEET_ID", id);
        whereGroup.eq("MEET_JOIN_STATUS", 1);
        whereGroup.select("MEET_JOIN_TIME,MEET_JOIN_DAY,count(0) as total ");
        whereGroup.groupBy("MEET_JOIN_TIME,MEET_JOIN_DAY");

        List<Map<String, Object>> listGroup = meetJoinMapper.selectMaps(whereGroup);
        Map<String, Integer> statMap = new HashMap<>();
        for (Map<String, Object> t : listGroup) {
            String key = DigestUtil.md5Hex(t.get("MEET_JOIN_DAY").toString() + t.get("MEET_JOIN_TIME").toString());
            statMap.put(key, Convert.toInt(t.get("total")));
        }

        JSONArray daysArr = JSONUtil.parseArray(ret.get("meetDays"));
        JSONObject obj = JSONUtil.parseObj(ret.get("meetObj"));

        JSONArray timesArr = obj.getJSONArray("time");

        // 取得时段
        List<String> timesList = new ArrayList();
        for (Object t : timesArr) {
            JSONObject tt = JSONUtil.parseObj(t);
            timesList.add(tt.getStr("title"));
        }

        List<Map<String, Object>> list = new ArrayList<>();
        for (Object t : daysArr) {
            JSONObject object = new JSONObject();

            String day = Convert.toStr(t);
            if (day.compareTo(today) < 0) continue;

            object.set("label", day);

            JSONArray timesObjArr = new JSONArray();
            for (Object tx : timesList) {

                JSONObject timeObj = new JSONObject();
                timeObj.set("label", Convert.toStr(tx));
                String key = DigestUtil.md5Hex(Convert.toStr(t) + Convert.toStr(tx));
                if (statMap.containsKey(key))
                    timeObj.set("cnt", Convert.toInt(statMap.get(key)));
                else
                    timeObj.set("cnt", 0);

                timesObjArr.add(timeObj);
            }

            object.set("times", timesObjArr);
            list.add(object);
        }
        ret.put("meetDays", list);


        return ret;

    }

    /**
     * 预约前获取关键信息
     */
    public Map<String, Object> detailForMeetJoin(long userId, long meetId, String day, String time) {

        // this.checkRules(userId, meetId, day, time);

        Where<MeetModel> where = new Where<>();
        where.eq("MEET_ID", meetId);
        where.eq("MEET_STATUS", MeetModel.STATUS.NORMAL);
        Map<String, Object> ret = meetMapper.getOneMap(where, "MEET_TITLE");
        if (ObjectUtil.isEmpty(ret)) throw new AppException("该预约项目不存在");
        logger.info(ret.toString());

        // 取出本人最近一次的填写表单
        Where<MeetJoinModel> whereJoin = new Where<>();
        whereJoin.eq("MEET_JOIN_USER_ID", userId);
        whereJoin.orderByDesc("MEET_JOIN_ID");
        Map<String, Object> retJoin = meetJoinMapper.getOneMap(whereJoin, "MEET_JOIN_FORMS");

        if (ObjectUtil.isEmpty(retJoin)) {
            ret.put("myForms", null);
        } else {
            ret.put("myForms", retJoin.get("meetJoinForms"));

        }

        return ret;
    }

    public void checkRules(long userId, long meetId, String day, String time) {
        Where<MeetModel> where = new Where<>();
        where.eq("MEET_ID", meetId);
        where.eq("MEET_STATUS", MeetModel.STATUS.NORMAL);
        MeetModel meet = meetMapper.getOne(where);
        if (ObjectUtil.isEmpty(meet))
            throw new AppException("该预约项目不存在或者已经停止");

        // 判断是否已经约满
        Where<MeetJoinModel> whereCnt = new Where<>();
        whereCnt.eq("MEET_JOIN_MEET_ID", meetId);
        whereCnt.eq("MEET_JOIN_DAY", day);
        whereCnt.eq("MEET_JOIN_TIME", time);
        long cnt = meetJoinMapper.count(whereCnt);
        if (cnt >= meet.getMeetMaxCnt())
            throw new AppException("该时段已经约满，请选择其他~");

        // 自己是否预约
        Where<MeetJoinModel> whereJoin = new Where<>();
        whereJoin.eq("MEET_JOIN_USER_ID", userId);
        whereJoin.eq("MEET_JOIN_MEET_ID", meetId);
        whereJoin.eq("MEET_JOIN_DAY", day);
        whereJoin.eq("MEET_JOIN_TIME", time);
        if (meetJoinMapper.exists(whereJoin))
            throw new AppException("您已经预约本时段，无须重复预约~");
    }

    /**
     * 预约
     */
    public long meetJoin(long userId, long meetId, String day, String time, String forms, String obj) {
        return bookingEngine.reserve(userId,meetId,day,time,forms,obj,null);
    }

    public void cancelMyMeetJoin(long userId, long meetJoinId) {
        bookingEngine.cancel(userId,meetJoinId);
    }


    /**
     * 按天获取预约项目
     */
    public List<Map<String, Object>> getMeetListByDay(String day) {

        Where<MeetModel> where = new Where<>();
        where.eq("MEET_STATUS", MeetModel.STATUS.NORMAL);
        where.like("MEET_DAYS", day);

        where.orderByAsc("MEET_ORDER");
        where.orderByDesc("MEET_ID");

        String fields = "MEET_ID,MEET_TITLE,MEET_OBJ";

        List<Map<String, Object>> list = meetMapper.getAllListMap(where, fields);

        for (Map<String, Object> record : list) {
            FormHelper.fmtDBObj(record, "meetObj", "cover,time");
        }

        return list;
    }

    /**
     * 获取从某天开始可预约的日期
     *
     * @param {*} fromDay  日期 Y-M-D
     */
    public JSONArray  getMeetHasDaysFromDay(String fromDay) {
        long start = TimeHelper.time2Timestamp(fromDay + " 00:00:00");


        Where<MeetModel> where = new Where<>();
        where.eq("MEET_STATUS", MeetModel.STATUS.NORMAL);


        String fields = "MEET_DAYS";

        Map<String, String> ret = new HashMap<>();
       JSONArray arr = new JSONArray();

        List<MeetModel> list = meetMapper.getAllList(where, fields);

        String today = TimeHelper.time("yyyy-MM-dd");

        for (MeetModel meet : list) {
            JSONArray daysArr = JSONUtil.parseArray(meet.getMeetDays());
            for (Object t : daysArr) {
                JSONObject object = new JSONObject();

                String day = Convert.toStr(t);

                if (day.compareTo(today) < 0) continue;

                if (!ret.containsKey(day)) {
                    ret.put(day, day);
                    arr.add(day);
                }

            }
        }


        return arr;
    }

    /**
     * AI 推荐：获取指定日期时段的场地可用性
     */
    public List<Map<String, Object>> getAvailability(String day, String time, int people, String category) {
        Where<MeetModel> where = new Where<>();
        where.eq("MEET_STATUS", MeetModel.STATUS.NORMAL);
        where.ge("MEET_MAX_CNT", people);
        where.like("MEET_DAYS", day);
        if (StrUtil.isNotEmpty(category)) {
            where.eq("MEET_CATE_NAME", category);
        }
        where.orderByAsc("MEET_ORDER");

        List<Map<String, Object>> list = meetMapper.getAllListMap(where, "MEET_ID,MEET_TITLE,MEET_CATE_NAME,MEET_MAX_CNT,MEET_DAYS,MEET_OBJ,seat_mode");

        // 统计每个场地在该时段已预约人数
        Where<MeetJoinModel> joinWhere = new Where<>();
        joinWhere.eq("MEET_JOIN_DAY", day);
        joinWhere.eq("MEET_JOIN_TIME", time);
        joinWhere.eq("MEET_JOIN_STATUS", MeetJoinModel.STATUS.NORMAL);
        List<Map<String, Object>> joinStats = meetJoinMapper.selectMaps(
            joinWhere.select("MEET_JOIN_MEET_ID, count(0) as cnt").groupBy("MEET_JOIN_MEET_ID")
        );
        Map<Long, Integer> bookedMap = new HashMap<>();
        for (Map<String, Object> stat : joinStats) {
            bookedMap.put(Convert.toLong(stat.get("meetJoinMeetId")), Convert.toInt(stat.get("cnt")));
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> meet : list) {
            // 日期必须精确匹配，且所选时段必须由场地实际开放。
            try {
                if (!JSONUtil.parseArray(meet.get("meetDays")).contains(day)) continue;
                JSONArray slots = JSONUtil.parseObj(meet.get("meetObj")).getJSONArray("time");
                boolean open = false;
                if (slots != null) for (Object slot : slots) {
                    if (time.equals(JSONUtil.parseObj(slot).getStr("title"))) { open = true; break; }
                }
                if (!open) continue;
            } catch (RuntimeException invalidVenueData) { continue; }
            long meetId = Convert.toLong(meet.get("meetId"));
            int maxCnt = Convert.toInt(meet.get("meetMaxCnt"));
            if(Boolean.TRUE.equals(meet.get("seatMode")))maxCnt=Math.min(maxCnt,db.queryForObject("SELECT COUNT(*) FROM meetroom_seat WHERE meet_id=? AND enabled=TRUE",Integer.class,meetId));
            int booked = bookedMap.getOrDefault(meetId, 0);
            int remaining = Math.max(0, maxCnt - booked);
            Map<String, Object> item = new HashMap<>();
            item.put("meetId", meetId);
            item.put("meetTitle", meet.get("meetTitle"));
            item.put("meetCateName", meet.get("meetCateName"));
            item.put("meetMaxCnt", maxCnt);
            item.put("remaining", remaining);
            item.put("available", remaining >= people);
            result.add(item);
        }
        return result;
    }
}
