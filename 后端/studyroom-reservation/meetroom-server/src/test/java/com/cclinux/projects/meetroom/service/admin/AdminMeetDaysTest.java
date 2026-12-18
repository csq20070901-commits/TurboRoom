package com.cclinux.projects.meetroom.service.admin;

import com.cclinux.framework.exception.AppException;
import com.cclinux.framework.core.mapper.UpdateWhere;
import com.cclinux.projects.meetroom.mapper.MeetMapper;
import com.cclinux.projects.meetroom.model.MeetModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminMeetDaysTest {
    private AdminMeetService service;
    private MeetMapper mapper;

    @BeforeEach
    void setup() {
        service = new AdminMeetService();
        mapper = mock(MeetMapper.class);
        ReflectionTestUtils.setField(service, "meetMapper", mapper);
        ReflectionTestUtils.setField(service, "scheduleGuard", mock(VenueScheduleGuard.class));
        when(mapper.getOne(1L)).thenReturn(new MeetModel());
    }

    @Test
    void rejectsInvalidDatesAndNonStringElementsWithoutWriting() {
        for (String dates : new String[]{"[\"2026-02-30\"]", "[\"2026-2-1\"]", "[null]", "[123]", "[{}]", "{}", "bad json", "null"}) {
            assertThrows(AppException.class, () -> service.setMeetDays(1L, dates), dates);
        }
        verify(mapper, never()).edit(any(UpdateWhere.class));
    }

    @Test
    void missingVenueCannotReportSuccessfulSave() {
        assertThrows(AppException.class, () -> service.setMeetDays(999L, "[\"2026-12-01\"]"));
        verify(mapper, never()).edit(any(UpdateWhere.class));
    }

    @Test
    void acceptsLeapDayAndAllowsClearingDates() {
        service.setMeetDays(1L, "[\"2028-02-29\"]");
        service.setMeetDays(1L, "[]");
        verify(mapper, times(2)).edit(any(UpdateWhere.class));
    }
}
