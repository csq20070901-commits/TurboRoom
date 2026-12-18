package com.cclinux.projects.meetroom.service.admin;
import com.cclinux.framework.exception.AppException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class VenueScheduleGuardTest {
 @Test void rejectsOverlappingDuplicateAndInvalidSlots(){
  VenueScheduleGuard g=new VenueScheduleGuard(mock(JdbcTemplate.class));
  for(String pair:new String[]{"08:00-10:00,09:00-11:00","08:00-10:00,08:00-10:00","25:00-26:00","10:00-08:00"}){
   String obj="{\"time\":["+java.util.Arrays.stream(pair.split(",")).map(t->"{\"title\":\""+t+"\"}").collect(java.util.stream.Collectors.joining(","))+"]}";
   assertThrows(AppException.class,()->g.validateSlots(obj));
  }
  assertEquals(2,g.validateSlots("{\"time\":[{\"title\":\"08:00-10:00\"},{\"title\":\"10:00-12:00\"}]}").size());
 }
}
