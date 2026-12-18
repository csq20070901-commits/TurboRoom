package com.cclinux.projects.meetroom.service.cust;

import com.cclinux.projects.meetroom.mapper.MeetMapper;
import com.cclinux.projects.meetroom.mapper.MeetJoinMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MeetAvailabilityTest {
    private Map<String,Object> venue(long id,String days,String obj) {
        return Map.of("meetId",id,"meetTitle","教室"+id,"meetCateName","普通教室","meetMaxCnt",40,"meetDays",days,"meetObj",obj);
    }
    @Test void excludesClosedSlotsWrongDatesAndBadDataAndClampsRemaining() {
        MeetService service=new MeetService();
        MeetMapper mapper=mock(MeetMapper.class); MeetJoinMapper joins=mock(MeetJoinMapper.class);
        ReflectionTestUtils.setField(service,"meetMapper",mapper);
        ReflectionTestUtils.setField(service,"meetJoinMapper",joins);
        when(mapper.getAllListMap(any(),anyString())).thenReturn(Arrays.asList(
            venue(1,"[\"2030-01-01\"]","{\"time\":[{\"title\":\"08:00-10:00\"}]}"),
            venue(2,"[\"2030-01-01\"]","{\"time\":[{\"title\":\"14:00-16:00\"}]}"),
            venue(3,"[\"2030-01-02\"]","{\"time\":[{\"title\":\"08:00-10:00\"}]}"),
            venue(4,"[\"2030-01-01\"]","broken-json")));
        when(joins.selectMaps(any())).thenReturn(List.of(Map.of("meetJoinMeetId",1L,"cnt",45)));
        List<Map<String,Object>> result=service.getAvailability("2030-01-01","08:00-10:00",2,"");
        assertEquals(1,result.size()); assertEquals(1L,result.get(0).get("meetId"));
        assertEquals(0,result.get(0).get("remaining")); assertEquals(false,result.get(0).get("available"));
    }
}
