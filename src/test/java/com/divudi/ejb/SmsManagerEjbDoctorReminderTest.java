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

    private Sms sms(Boolean sent) {
        Sms s = new Sms();
        s.setSentSuccessfully(sent);
        s.setCreatedAt(now);
        return s;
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

    private SmsManagerEjb manager(List<String> queries, List<Map<String, Object>> parameters,
            List<Sms> bySession, List<Sms> legacy) {
        SmsManagerEjb manager = new SmsManagerEjb();
        manager.smsFacade = new SmsFacade() {
            @Override
            public List<Sms> findByJpql(String jpql, Map<String, Object> params, TemporalType tt) {
                queries.add(jpql);
                parameters.add(params);
                return jpql.contains("s.sessionInstance.id = :sid") ? bySession : legacy;
            }
        };
        manager.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public String getLongTextValueByKey(String key) {
                return "{booked} booked, {paid} paid";
            }
        };
        return manager;
    }

    @Test
    void noEarlierRowMeansTheReminderIsSent() {
        List<String> queries = new ArrayList<>();
        List<Map<String, Object>> parameters = new ArrayList<>();
        SmsManagerEjb m = manager(queries, parameters, new ArrayList<>(), new ArrayList<>());
        assertFalse(m.checkSmsToDoctors(session(7L, 3)));
        assertEquals(2, queries.size());
        assertEquals(7L, parameters.get(0).get("sid"));
        // one reminder for each session and phone number
        assertTrue(queries.get(0).contains("s.receipientNumber = :rn"));
        assertEquals("0710000000", parameters.get(0).get("rn"));
        assertEquals(MessageType.ChannelDoctorReminder, parameters.get(0).get("st"));
        // the query by session has no text in it
        assertFalse(queries.get(0).contains("sendingMessage"));
        assertFalse(queries.get(0).contains(" or "));
    }

    @Test
    void anyEarlierRowOfTheSessionBlocks() {
        for (Boolean result : new Boolean[]{true, false, null}) {
            List<Sms> earlier = new ArrayList<>();
            Sms row = sms(result);
            row.setSendingMessage("2 booked, 0 paid"); // other counts than now
            earlier.add(row);
            SmsManagerEjb m = manager(new ArrayList<>(), new ArrayList<>(), earlier, new ArrayList<>());
            assertTrue(m.checkSmsToDoctors(session(7L, 3)), "result " + result);
        }
    }

    @Test
    void oldRowWithNoSessionStillBlocksAndIsFoundByTextAndNumber() {
        List<Map<String, Object>> parameters = new ArrayList<>();
        List<String> queries = new ArrayList<>();
        List<Sms> legacy = new ArrayList<>(Arrays.asList(sms(true)));
        SmsManagerEjb m = manager(queries, parameters, new ArrayList<>(), legacy);
        assertTrue(m.checkSmsToDoctors(session(7L, 3)));
        assertTrue(queries.get(1).contains("s.sessionInstance is null"));
        // only rows of the last 24 hours count for the fallback
        assertTrue(queries.get(1).contains("s.createdAt > :since"));
        long age = System.currentTimeMillis() - ((Date) parameters.get(1).get("since")).getTime();
        assertTrue(Math.abs(age - SmsManagerEjb.LEGACY_REMINDER_LOOKBACK_MILLIS) < 60_000L);
        assertEquals("3 booked, 0 paid", parameters.get(1).get("sm"));
        assertEquals("0710000000", parameters.get(1).get("rn"));
    }

    @Test
    void uncheckedPathAlsoSendsOneReminderForEachSession() {
        List<Sms> created = new ArrayList<>();
        SmsManagerEjb m = new SmsManagerEjb();
        m.smsFacade = new SmsFacade() {
            @Override
            public List<Sms> findByJpql(String jpql, Map<String, Object> params, TemporalType tt) {
                return jpql.contains("s.sessionInstance.id = :sid") ? new ArrayList<>(created) : new ArrayList<>();
            }

            @Override
            public void create(Sms entity) {
                created.add(entity);
            }

            @Override
            public void edit(Sms entity) {
            }
        };
        m.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public String getLongTextValueByKey(String key) {
                return "{booked} booked";
            }

            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return false; // no gateway: sendSms returns false and calls no network
            }
        };
        SessionInstance si = session(7L, 3);
        for (int run = 0; run < 5; run++) {
            si.setBookedPatientCount(3L + run); // the text changes between runs
            m.sendReminderIfNotSentBefore(si);
        }
        assertEquals(1, created.size());
        assertEquals(si, created.get(0).getSessionInstance());
    }

    @Test
    void correctedPhoneNumberGetsItsOwnReminder() {
        List<Map<String, Object>> parameters = new ArrayList<>();
        // the fake finds a row only for the old number, like the real query would
        SmsManagerEjb m = new SmsManagerEjb();
        m.smsFacade = new SmsFacade() {
            @Override
            public List<Sms> findByJpql(String jpql, Map<String, Object> params, TemporalType tt) {
                parameters.add(params);
                List<Sms> rows = new ArrayList<>();
                if (jpql.contains("s.sessionInstance.id = :sid") && "0710000000".equals(params.get("rn"))) {
                    rows.add(sms(true));
                }
                return rows;
            }
        };
        m.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public String getLongTextValueByKey(String key) {
                return "{booked} booked";
            }
        };
        assertTrue(m.checkSmsToDoctors(session(7L, 3)));
        SessionInstance corrected = session(7L, 3);
        corrected.getStaff().getPerson().setMobile("0720000000");
        assertFalse(m.checkSmsToDoctors(corrected));
    }

    private SmsManagerEjb countingManager(List<Sms> created, List<String> queries) {
        SmsManagerEjb m = new SmsManagerEjb();
        m.smsFacade = new SmsFacade() {
            @Override
            public List<Sms> findByJpql(String jpql, Map<String, Object> params, TemporalType tt) {
                queries.add(jpql);
                return new ArrayList<>();
            }

            @Override
            public void create(Sms entity) {
                created.add(entity);
            }

            @Override
            public void edit(Sms entity) {
            }
        };
        m.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public String getLongTextValueByKey(String key) {
                return "{booked} booked";
            }

            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return false; // no gateway configured: no network call
            }
        };
        return m;
    }

    @Test
    void doctorWithNoNumberGetsNoSmsRecordAndNoSend() {
        String[][] numbers = {{null, null}, {"", ""}, {"  ", " "}, {null, ""}};
        for (String[] pair : numbers) {
            List<Sms> created = new ArrayList<>();
            List<String> queries = new ArrayList<>();
            SmsManagerEjb m = countingManager(created, queries);
            SessionInstance si = session(7L, 3);
            si.getStaff().getPerson().setMobile(pair[0]);
            si.getStaff().getPerson().setPhone(pair[1]);
            for (int run = 0; run < 5; run++) {
                m.sendReminderIfNotSentBefore(si);
            }
            assertEquals(0, created.size());
            assertEquals(0, queries.size());
        }
    }

    @Test
    void blankMobileWithAPhoneUsesThePhoneInTheCheckAndInTheSend() {
        List<Sms> created = new ArrayList<>();
        List<Map<String, Object>> parameters = new ArrayList<>();
        SmsManagerEjb m = countingManager(created, new ArrayList<>());
        SmsFacade inner = m.smsFacade;
        m.smsFacade = new SmsFacade() {
            @Override
            public List<Sms> findByJpql(String jpql, Map<String, Object> params, TemporalType tt) {
                parameters.add(params);
                return new ArrayList<>();
            }

            @Override
            public void create(Sms entity) {
                inner.create(entity);
            }

            @Override
            public void edit(Sms entity) {
            }
        };
        SessionInstance si = session(7L, 3);
        si.getStaff().getPerson().setMobile("  ");
        si.getStaff().getPerson().setPhone("0112223344");
        m.sendReminderIfNotSentBefore(si);
        assertEquals("0112223344", parameters.get(0).get("rn"));
        assertEquals(1, created.size());
        assertEquals("0112223344", created.get(0).getReceipientNumber());
    }
}
