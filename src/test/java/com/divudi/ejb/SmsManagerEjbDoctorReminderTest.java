package com.divudi.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.MessageType;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.SmsFacade;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.Test;

/**
 * The doctor reminder check uses the session and the message type, not the message text,
 * and a failed reminder is tried again only a few times, with a wait (#27089). No database,
 * no SMS gateway.
 */
class SmsManagerEjbDoctorReminderTest {

    private static final long MINUTE = 60_000L;
    private final Date now = new Date(1_800_000_000_000L);

    private Sms sms(Boolean sent, long ageMinutes) {
        Sms s = new Sms();
        s.setSentSuccessfully(sent);
        s.setCreatedAt(new Date(now.getTime() - ageMinutes * MINUTE));
        return s;
    }

    @Test
    void noEarlierSmsMeansDue() {
        assertTrue(SmsManagerEjb.isDoctorReminderDue(Collections.emptyList(), now));
        assertTrue(SmsManagerEjb.isDoctorReminderDue(null, now));
    }

    @Test
    void sentReminderBlocksANewOne() {
        assertFalse(SmsManagerEjb.isDoctorReminderDue(Arrays.asList(sms(true, 60)), now));
    }

    @Test
    void reminderStillBeingSentBlocksANewOne() {
        assertFalse(SmsManagerEjb.isDoctorReminderDue(Arrays.asList(sms(null, 0)), now));
    }

    @Test
    void failedReminderIsNotRepeatedBeforeTheWaitHasPassed() {
        assertFalse(SmsManagerEjb.isDoctorReminderDue(Arrays.asList(sms(false, 1)), now));
        assertTrue(SmsManagerEjb.isDoctorReminderDue(Arrays.asList(sms(false, 6)), now));
    }

    @Test
    void failedReminderStopsAfterTheMaximumNumberOfAttempts() {
        List<Sms> failed = Arrays.asList(sms(false, 30), sms(false, 20), sms(false, 10));
        assertFalse(SmsManagerEjb.isDoctorReminderDue(failed, now));
        assertTrue(SmsManagerEjb.isDoctorReminderDue(failed.subList(0, 2), now));
    }

    @Test
    void failedThenSentBlocksANewOne() {
        assertFalse(SmsManagerEjb.isDoctorReminderDue(Arrays.asList(sms(false, 30), sms(true, 20)), now));
    }

    private SessionInstance session(long id, long booked) {
        Person p = new Person();
        p.setMobile("0710000000");
        Staff staff = new Staff();
        staff.setPerson(p);
        Institution ins = new Institution();
        ins.setName("Test Hospital");
        SessionInstance si = new SessionInstance();
        si.setId(id);
        si.setStaff(staff);
        si.setInstitution(ins);
        si.setStartingTime(now);
        si.setSessionDate(now);
        si.setBookedPatientCount(booked);
        si.setPaidPatientCount(0L);
        return si;
    }

    @Test
    void checkFindsEarlierSmsBySessionAndTypeNotByText() {
        List<String> queries = new ArrayList<>();
        List<Map<String, Object>> parameters = new ArrayList<>();
        List<Sms> earlier = new ArrayList<>();
        SmsManagerEjb manager = new SmsManagerEjb();
        manager.smsFacade = new SmsFacade() {
            @Override
            public List<Sms> findByJpql(String jpql, Map<String, Object> params, TemporalType tt) {
                queries.add(jpql);
                parameters.add(params);
                return earlier;
            }
        };
        manager.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public String getLongTextValueByKey(String key) {
                return "{booked} booked, {paid} paid";
            }
        };

        // the first run
        assertFalse(manager.checkSmsToDoctors(session(7L, 3)));
        assertTrue(queries.get(0).contains("s.sessionInstance.id = :sid"));
        assertTrue(queries.get(0).contains("s.smsType = :st"));
        assertEquals(7L, parameters.get(0).get("sid"));
        assertEquals(MessageType.ChannelDoctorReminder, parameters.get(0).get("st"));

        // a reminder that was sent with other counts in its text: the check must still block
        Sms sent = sms(true, 2);
        sent.setSendingMessage("2 booked, 0 paid");
        sent.setSessionInstance(session(7L, 2));
        earlier.add(sent);
        assertTrue(manager.checkSmsToDoctors(session(7L, 3)));
        assertEquals(7L, parameters.get(1).get("sid"));
    }
}
