package com.divudi.ejb;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.SessionInstanceFacade;
import com.divudi.core.facade.SmsFacade;
import org.junit.jupiter.api.Test;

import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.TemporalType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class SmsManagerDoctorReminderIsolationTest {

    @Test
    void sendDoctorReminderForSessionUsesRequiresNewTransaction() throws Exception {
        Method method = SmsManagerEjb.class.getMethod(
                "sendDoctorReminderForSession",
                SessionInstance.class,
                boolean.class
        );
        TransactionAttribute txAttr = method.getAnnotation(TransactionAttribute.class);
        assertNotNull(txAttr, "sendDoctorReminderForSession must declare @TransactionAttribute");
        assertEquals(TransactionAttributeType.REQUIRES_NEW, txAttr.value());
    }

    @Test
    void failureInSecondSessionDoesNotRollbackFirstOrSkipThirdInWithoutChecksRun() throws Exception {
        SessionInstance s1 = createUpcomingSession(1L, "Dr. Alpha", "0771111111");
        SessionInstance s2 = createUpcomingSession(2L, "Dr. Beta", "0772222222");
        SessionInstance s3 = createUpcomingSession(3L, "Dr. Gamma", "0773333333");

        List<Sms> committedSms = new ArrayList<>();
        List<String> sentNumbers = new ArrayList<>();

        SmsFacade fakeSmsFacade = new SmsFacade() {
            @Override
            public void create(Sms entity) {
                if (entity.getReceipientNumber() != null && entity.getReceipientNumber().equals("0772222222")) {
                    throw new RuntimeException("Simulated persistence failure for session 2");
                }
                committedSms.add(entity);
            }

            @Override
            public void edit(Sms entity) {
                // No-op in unit test
            }
        };

        ChannelBean fakeChannelBean = new ChannelBean() {
            @Override
            public List<SessionInstance> listSessionInstances(Date fromDate, Date toDate, Boolean ongoing, Boolean completed, Boolean pending) {
                return java.util.Arrays.asList(s1, s2, s3);
            }
        };

        ConfigOptionApplicationController fakeConfig = new ConfigOptionApplicationController() {
            @Override
            public String getLongTextValueByKey(String key) {
                return "Dear {doctor}, session has {booked} bookings";
            }
        };

        SmsManagerEjb ejb = new SmsManagerEjb() {
            @Override
            public boolean sendSms(Sms sms) {
                sentNumbers.add(sms.getReceipientNumber());
                return true;
            }

            @Override
            protected SmsManagerEjb getDoctorReminderExecutor() {
                SmsManagerEjb delegate = this;
                return new SmsManagerEjb() {
                    @Override
                    public void sendDoctorReminderForSession(SessionInstance session, boolean checkSentBefore) {
                        // Simulate REQUIRES_NEW isolation boundary: commit on clean return, discard uncommitted state on throw
                        int beforeSize = committedSms.size();
                        try {
                            delegate.sendDoctorReminderForSession(session, checkSentBefore);
                        } catch (RuntimeException ex) {
                            while (committedSms.size() > beforeSize) {
                                committedSms.remove(committedSms.size() - 1);
                            }
                            throw ex;
                        }
                    }
                };
            }
        };

        setField(ejb, "smsFacade", fakeSmsFacade);
        setField(ejb, "channelBean", fakeChannelBean);
        setField(ejb, "configOptionApplicationController", fakeConfig);

        ejb.sendSmsToDoctorsBeforeSession();

        assertEquals(2, committedSms.size(), "First and third session SMS records must remain persisted");
        assertEquals(java.util.Arrays.asList("0771111111", "0773333333"), sentNumbers);
    }

    @Test
    void failureInSecondSessionDoesNotRollbackFirstOrSkipThirdInWithChecksRun() throws Exception {
        SessionInstance s1 = createUpcomingSession(10L, "Dr. One", "0711111111");
        SessionInstance s2 = createUpcomingSession(20L, "Dr. Two", "0722222222");
        SessionInstance s3 = createUpcomingSession(30L, "Dr. Three", "0733333333");

        List<Sms> committedSms = new ArrayList<>();
        List<String> sentNumbers = new ArrayList<>();

        SmsFacade fakeSmsFacade = new SmsFacade() {
            @Override
            public List<Sms> findByJpql(String jpql, Map<String, Object> parameters, TemporalType temporalType) {
                return Collections.emptyList();
            }

            @Override
            public void create(Sms entity) {
                if ("0722222222".equals(entity.getReceipientNumber())) {
                    throw new RuntimeException("Simulated persistence failure for session 2");
                }
                committedSms.add(entity);
            }

            @Override
            public void edit(Sms entity) {
                // No-op in unit test
            }
        };

        SessionInstanceFacade fakeSessionFacade = new SessionInstanceFacade() {
            @Override
            public List<SessionInstance> findByJpql(String jpql, Map<String, Object> parameters, Map<String, TemporalType> temporalTypes) {
                return java.util.Arrays.asList(s1, s2, s3);
            }
        };

        ConfigOptionApplicationController fakeConfig = new ConfigOptionApplicationController() {
            @Override
            public String getLongTextValueByKey(String key) {
                return "Dear {doctor}, session has {booked} bookings";
            }
        };

        SmsManagerEjb ejb = new SmsManagerEjb() {
            @Override
            public boolean sendSms(Sms sms) {
                sentNumbers.add(sms.getReceipientNumber());
                return true;
            }
        };

        setField(ejb, "smsFacade", fakeSmsFacade);
        setField(ejb, "sessionInstanceFacade", fakeSessionFacade);
        setField(ejb, "configOptionApplicationController", fakeConfig);

        ejb.sendSmsToDoctorsBeforeSessionWithChecks();

        assertEquals(2, committedSms.size(), "First and third session SMS records must remain persisted");
        assertEquals(java.util.Arrays.asList("0711111111", "0733333333"), sentNumbers);
    }

    private static SessionInstance createUpcomingSession(long id, String doctorName, String mobile) {
        Person person = new Person();
        person.setName(doctorName);
        person.setMobile(mobile);

        Staff staff = new Staff();
        staff.setPerson(person);

        Institution institution = new Institution();
        institution.setName("General Hospital");

        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.MINUTE, 45);
        Date target = cal.getTime();

        SessionInstance session = new SessionInstance();
        session.setId(id);
        session.setStaff(staff);
        session.setInstitution(institution);
        session.setSessionDate(target);
        session.setSessionTime(target);
        session.setStartingTime(target);
        session.setBookedPatientCount(3L);
        session.setPaidPatientCount(2L);
        session.setCancelled(false);
        return session;
    }

    private static void setField(Object target, String fieldName, Object value) throws Exception {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(fieldName);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(fieldName);
    }
}
