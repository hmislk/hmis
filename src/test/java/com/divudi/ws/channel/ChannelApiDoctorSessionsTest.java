package com.divudi.ws.channel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.entity.ServiceSession;
import java.util.Date;
import org.junit.jupiter.api.Test;

// doctorSessions call: a session with a missing value is left out, not an HTTP 500.
class ChannelApiDoctorSessionsTest {

    private static SessionInstance complete() {
        SessionInstance s = new SessionInstance();
        s.setId(1L);
        s.setStartingTime(new Date());
        s.setSessionDate(new Date());
        s.setOriginatingSession(new ServiceSession());
        Institution i = new Institution();
        i.setId(2L);
        s.setInstitution(i);
        Staff st = new Staff();
        st.setId(3L);
        st.setPerson(new Person());
        Speciality sp = new Speciality();
        sp.setId(4L);
        st.setSpeciality(sp);
        s.setStaff(st);
        return s;
    }

    @Test
    void completeSessionIsKept() {
        assertNull(ChannelApi.incompleteSessionField(complete()));
    }

    @Test
    void missingStartTimeIsReported() {
        SessionInstance s = complete();
        s.setStartingTime(null);
        assertEquals("start time", ChannelApi.incompleteSessionField(s));
    }

    @Test
    void staffWithoutPersonIsStillKept() {
        SessionInstance s = complete();
        s.getStaff().setPerson(null);
        assertNull(ChannelApi.incompleteSessionField(s));
        assertEquals("", s.getStaff().getPerson().getNameWithTitle());
    }

    @Test
    void missingSpecialityIsReported() {
        SessionInstance s = complete();
        s.getStaff().setSpeciality(null);
        assertEquals("speciality", ChannelApi.incompleteSessionField(s));
    }

    @Test
    void missingStaffInstitutionAndOriginatingSessionAreReported() {
        SessionInstance s = complete();
        s.setStaff(null);
        assertEquals("staff", ChannelApi.incompleteSessionField(s));
        s = complete();
        s.setInstitution(null);
        assertEquals("institution", ChannelApi.incompleteSessionField(s));
        s = complete();
        s.setOriginatingSession(null);
        assertEquals("originating session", ChannelApi.incompleteSessionField(s));
    }
}
