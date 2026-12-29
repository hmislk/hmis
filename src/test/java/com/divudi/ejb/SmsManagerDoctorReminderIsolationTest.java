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
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.Deque;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class SmsManagerDoctorReminderIsolationTest {

    @Test
    void doctorReminderMethodsDeclareTheirTransactions() throws Exception {
        Method perSession = SmsManagerEjb.class.getMethod(
                "sendDoctorReminderForSession",
                SessionInstance.class
        );
        TransactionAttribute perSessionTx = perSession.getAnnotation(TransactionAttribute.class);
        assertNotNull(perSessionTx, "sendDoctorReminderForSession must declare @TransactionAttribute");
        assertEquals(TransactionAttributeType.NOT_SUPPORTED, perSessionTx.value());

        Method createRecord = SmsManagerEjb.class.getMethod("createDoctorReminderSmsRecord", Sms.class);
        TransactionAttribute createTx = createRecord.getAnnotation(TransactionAttribute.class);
        assertNotNull(createTx, "createDoctorReminderSmsRecord must declare @TransactionAttribute");
        assertEquals(TransactionAttributeType.REQUIRES_NEW, createTx.value());
    }

    @Test
    void failureInSecondSessionDoesNotRollbackFirstOrSkipThirdInWithoutChecksRun() throws Exception {
        SessionInstance s1 = createUpcomingSession(1L, "Dr. Alpha", "0771111111");
        SessionInstance s2 = createUpcomingSession(2L, "Dr. Beta", "0772222222");
        SessionInstance s3 = createUpcomingSession(3L, "Dr. Gamma", "0773333333");

        TxStore store = new TxStore();
        List<String> sentNumbers = new ArrayList<>();

        SmsManagerEjb ejb = createTransactionalEjb(store, sentNumbers, null);
        wireTransactionalTestDependencies(ejb, store, Arrays.asList(s1, s2, s3), "0772222222");

        store.runInRequired(() -> ejb.sendSmsToDoctorsBeforeSession());

        assertEquals(2, store.committed.size(), "First and third session SMS records must remain committed");
        assertEquals(Arrays.asList("0771111111", "0773333333"), sentNumbers);
        assertEquals(Arrays.asList(1L, 2L, 3L), store.sessionsThroughProxy,
                "Each session must go through the EJB proxy");
    }

    @Test
    void failureInSecondSessionDoesNotRollbackFirstOrSkipThirdInWithChecksRun() throws Exception {
        SessionInstance s1 = createUpcomingSession(10L, "Dr. One", "0711111111");
        SessionInstance s2 = createUpcomingSession(20L, "Dr. Two", "0722222222");
        SessionInstance s3 = createUpcomingSession(30L, "Dr. Three", "0733333333");

        TxStore store = new TxStore();
        List<String> sentNumbers = new ArrayList<>();

        SmsManagerEjb ejb = createTransactionalEjb(store, sentNumbers, null);
        wireTransactionalTestDependencies(ejb, store, Arrays.asList(s1, s2, s3), "0722222222");

        store.runInRequired(() -> ejb.sendSmsToDoctorsBeforeSessionWithChecks());

        assertEquals(2, store.committed.size(), "First and third session SMS records must remain committed");
        assertEquals(Arrays.asList("0711111111", "0733333333"), sentNumbers);
        assertEquals(Arrays.asList(10L, 20L, 30L), store.sessionsThroughProxy,
                "Each session must go through the EJB proxy");
    }

    @Test
    void gatewayExceptionSavesTheRowAsFailedAndOtherSessionsGoOn() throws Exception {
        SessionInstance s1 = createUpcomingSession(1L, "Dr. Alpha", "0771111111");
        SessionInstance s2 = createUpcomingSession(2L, "Dr. Beta", "0772222222");
        SessionInstance s3 = createUpcomingSession(3L, "Dr. Gamma", "0773333333");

        TxStore store = new TxStore();
        List<String> sentNumbers = new ArrayList<>();
        SmsManagerEjb ejb = createTransactionalEjb(store, sentNumbers, "0772222222");
        wireTransactionalTestDependencies(ejb, store, Arrays.asList(s1, s2, s3), "none");

        store.runInRequired(() -> ejb.sendSmsToDoctorsBeforeSession());

        assertEquals(Arrays.asList(1L, 2L, 3L), store.sessionsThroughProxy);
        assertEquals(Arrays.asList("0771111111", "0773333333"), sentNumbers);
        assertEquals(3, store.committed.size());
        assertEquals(3, store.edited.size(), "The result of each session must be saved");
        for (Sms sms : store.edited) {
            boolean failed = "0772222222".equals(sms.getReceipientNumber());
            assertEquals(!failed, Boolean.TRUE.equals(sms.getSentSuccessfully()));
            assertEquals(failed, Boolean.TRUE.equals(sms.getSendingFailed()));
        }
    }

    @Test
    void failedSaveOfTheGatewayAnswerDoesNotLoseTheResult() throws Exception {
        SessionInstance s1 = createUpcomingSession(1L, "Dr. Alpha", "0771111111");

        TxStore store = new TxStore();
        store.gatewayAnswerSaveFails = true;
        SmsManagerEjb ejb = createTransactionalEjb(store, new ArrayList<>(), null);
        wireTransactionalTestDependencies(ejb, store, Collections.singletonList(s1), "none");

        store.runInRequired(() -> ejb.sendSmsToDoctorsBeforeSession());

        assertEquals(1, store.committed.size());
        assertEquals(1, store.edited.size(), "The final result must be saved");
        assertEquals(Boolean.TRUE, store.edited.get(0).getSentSuccessfully());
    }

    @Test
    void sessionWithNoTimeDoesNotStopTheRun() throws Exception {
        SessionInstance s1 = createUpcomingSession(1L, "Dr. Alpha", "0771111111");
        s1.setSessionTime(null);
        SessionInstance s2 = createUpcomingSession(2L, "Dr. Beta", "0772222222");

        TxStore store = new TxStore();
        List<String> sentNumbers = new ArrayList<>();
        SmsManagerEjb ejb = createTransactionalEjb(store, sentNumbers, null);
        wireTransactionalTestDependencies(ejb, store, Arrays.asList(s1, s2), "none");

        ejb.sendSmsToDoctorsBeforeSession();

        assertEquals(Collections.singletonList("0772222222"), sentNumbers);
    }

    private static SmsManagerEjb createTransactionalEjb(TxStore store, List<String> sentNumbers, String gatewayFailsFor) {
        final SmsManagerEjb[] holder = new SmsManagerEjb[1];
        SmsManagerEjb txProxy = new SmsManagerEjb() {
            @Override
            public void sendDoctorReminderForSession(SessionInstance session) {
                store.sessionsThroughProxy.add(session.getId());
                store.runAsDeclared("sendDoctorReminderForSession", SessionInstance.class,
                        () -> holder[0].sendDoctorReminderForSession(session));
            }

            @Override
            public void createDoctorReminderSmsRecord(Sms sms) {
                store.runAsDeclared("createDoctorReminderSmsRecord", Sms.class,
                        () -> holder[0].createDoctorReminderSmsRecord(sms));
            }
        };

        SmsManagerEjb ejb = new SmsManagerEjb() {
            @Override
            public boolean sendSms(Sms sms) {
                if (sms.getReceipientNumber().equals(gatewayFailsFor)) {
                    throw new IllegalArgumentException("Simulated gateway fault");
                }
                sentNumbers.add(sms.getReceipientNumber());
                if (store.gatewayAnswerSaveFails) {
                    // As recordResult: the save fails and marks its transaction, the exception is caught
                    store.runInRequired(store::setRollbackOnly);
                }
                return true;
            }

            @Override
            protected SmsManagerEjb getDoctorReminderExecutor() {
                return txProxy;
            }
        };
        holder[0] = ejb;
        return ejb;
    }

    private static void wireTransactionalTestDependencies(
            SmsManagerEjb ejb,
            TxStore store,
            List<SessionInstance> sessions,
            String failingNumber
    ) throws Exception {
        SmsFacade fakeSmsFacade = new SmsFacade() {
            @Override
            public List<Sms> findByJpql(String jpql, Map<String, Object> parameters, TemporalType temporalType) {
                return Collections.emptyList();
            }

            @Override
            public void create(Sms entity) {
                store.persist(entity);
                if (failingNumber.equals(entity.getReceipientNumber())) {
                    store.setRollbackOnly();
                    throw new RuntimeException("Simulated persistence failure for " + failingNumber);
                }
            }

            @Override
            public void edit(Sms entity) {
                store.runInRequired(() -> store.stack.peek().edits.add(entity));
            }
        };

        SessionInstanceFacade fakeSessionFacade = new SessionInstanceFacade() {
            @Override
            public List<SessionInstance> findByJpql(String jpql, Map<String, Object> parameters, Map<String, TemporalType> temporalTypes) {
                return sessions;
            }
        };

        ChannelBean fakeChannelBean = new ChannelBean() {
            @Override
            public List<SessionInstance> listSessionInstances(Date fromDate, Date toDate, Boolean ongoing, Boolean completed, Boolean pending) {
                return sessions;
            }
        };

        ConfigOptionApplicationController fakeConfig = new ConfigOptionApplicationController() {
            @Override
            public String getLongTextValueByKey(String key) {
                return "Dear {doctor}, session has {booked} bookings";
            }
        };

        setField(ejb, "smsFacade", fakeSmsFacade);
        setField(ejb, "sessionInstanceFacade", fakeSessionFacade);
        setField(ejb, "channelBean", fakeChannelBean);
        setField(ejb, "configOptionApplicationController", fakeConfig);
    }

    private static final class TxFrame {
        final List<Sms> pending = new ArrayList<>();
        final List<Sms> edits = new ArrayList<>();
        boolean rollbackOnly;
    }

    private static final class TxStore {
        final List<Sms> committed = new ArrayList<>();
        final List<Sms> edited = new ArrayList<>();
        final List<Long> sessionsThroughProxy = new ArrayList<>();
        boolean gatewayAnswerSaveFails;
        /** The open transactions; null on top means that the transaction is suspended. */
        final Deque<TxFrame> stack = new LinkedList<>();

        /** Runs the call as the container does, with the transaction that the real method declares. */
        void runAsDeclared(String method, Class<?> parameter, Runnable work) {
            TransactionAttributeType type;
            try {
                type = SmsManagerEjb.class.getMethod(method, parameter).getAnnotation(TransactionAttribute.class).value();
            } catch (NoSuchMethodException ex) {
                throw new IllegalStateException(ex);
            }
            if (type == TransactionAttributeType.NOT_SUPPORTED) {
                stack.push(null);
                try {
                    work.run();
                } finally {
                    stack.pop();
                }
            } else {
                runInRequiresNew(work);
            }
        }

        void runInRequired(Runnable work) {
            if (stack.peek() != null) {
                work.run();
                return;
            }
            runInRequiresNew(work);
        }

        void runInRequiresNew(Runnable work) {
            TxFrame frame = new TxFrame();
            stack.push(frame);
            try {
                work.run();
                if (!frame.rollbackOnly) {
                    committed.addAll(frame.pending);
                    edited.addAll(frame.edits);
                }
            } finally {
                stack.pop();
            }
        }

        void persist(Sms sms) {
            TxFrame current = stack.peek();
            if (current == null) {
                committed.add(sms);
            } else {
                current.pending.add(sms);
            }
        }

        void setRollbackOnly() {
            TxFrame current = stack.peek();
            if (current != null) {
                current.rollbackOnly = true;
            }
        }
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
