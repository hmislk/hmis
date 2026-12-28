package com.divudi.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.Sms;
import com.divudi.core.facade.SmsFacade;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Two overlapping resends of one failed SMS: only the first claim wins and only it
 * calls the gateway (#27099). The gateway is a local in-process HTTP server and the
 * database is a fake with one row; no real gateway or database is used.
 */
class SmsManagerEjbResendClaimTest {

    private HttpServer server;
    private final AtomicInteger posts = new AtomicInteger();
    private String answer = "OK";
    private Boolean rowSentSuccessfully = false;
    private boolean rowPending = true;
    private int saves;
    private String rowNumber = "0710000001";
    private final java.util.List<String> updates = new java.util.ArrayList<>();
    private SmsManagerEjb manager;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            posts.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        manager = new SmsManagerEjb();
        manager.smsFacade = new SmsFacade() {
            // The row state is changed only by JPQL updates. edit() never changes it: a merge
            // of a stale loaded object can leave the claim value in the row (the real defect).
            @Override
            public synchronized int updateByJpql(String jpql, Map<String, Object> parameters) {
                updates.add(jpql);
                if (jpql.contains("sentSuccessfully=false or e.sentSuccessfully is null")) {
                    Object expected = parameters.get("expectedNumber");
                    if (expected != null && !expected.equals(rowNumber)) {
                        return 0;
                    }
                    if (expected == null && jpql.contains("receipientNumber is null") != (rowNumber == null)) {
                        return 0;
                    }
                    if (expected == null && !jpql.contains("receipientNumber is null")) {
                        throw new IllegalStateException("no recipient test in the claim");
                    }
                    if (rowSentSuccessfully == null || !rowSentSuccessfully) {
                        rowSentSuccessfully = true;
                        rowPending = false;
                        return 1;
                    }
                    return 0;
                }
                if (jpql.contains("e.sentSuccessfully=:sent")) {
                    rowSentSuccessfully = (Boolean) parameters.get("sent");
                    rowNumber = (String) parameters.get("num");
                    rowPending = false;
                    return 1;
                }
                throw new IllegalStateException("unexpected update: " + jpql);
            }

            @Override
            public void edit(Sms entity) {
                saves++;
            }
        };
        manager.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public String getShortTextValueByKey(String key) {
                return key.endsWith("URL") ? "http://127.0.0.1:" + server.getAddress().getPort() + "/send" : "x";
            }

            @Override
            public String getShortTextValueByKey(String key, String defaultValue) {
                return getShortTextValueByKey(key);
            }

            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return "SMS Sent Using Basic Authentication Supported SMS Gateway with JQON".equals(key) || defaultValue;
            }
        };
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private Sms failedSms() {
        Sms s = new Sms();
        s.setId(11L);
        s.setReceipientNumber("0710000001");
        s.setSendingMessage("test");
        s.setSentSuccessfully(false);
        s.setReceivedMessage("Gateway refused");
        return s;
    }

    @Test
    void secondOverlappingResendIsRefusedAndSendsNothing() {
        Sms first = failedSms();
        Sms second = failedSms();
        // both pages loaded the row as failed; the first claim wins before the send
        assertTrue(manager.claimForResend(first));
        assertFalse(rowPending);
        assertNull(manager.resendFailedSms(second, "0720000002", "Previous number: 0710000001. "));
        assertEquals(0, posts.get());
        assertEquals(0, saves);
        assertEquals("0710000001", second.getReceipientNumber());
    }

    @Test
    void winnerSendsOnceAndSavesTheResultWithTheNote() {
        Boolean sent = manager.resendFailedSms(failedSms(), "0720000002", "Previous number: 0710000001. ");
        assertEquals(Boolean.TRUE, sent);
        assertEquals(1, posts.get());
        assertEquals(Boolean.TRUE, rowSentSuccessfully);
        // the same row cannot be resent again after a success
        assertNull(manager.resendFailedSms(failedSms(), null, null));
        assertEquals(1, posts.get());
    }

    private Sms labSms(boolean sendingFailed, Boolean flag, long ageHours) {
        Sms s = failedSms();
        s.setSmsType(com.divudi.core.data.MessageType.LabReport);
        s.setPending(true);
        s.setSendingFailed(flag);
        s.setCreatedAt(new java.util.Date(System.currentTimeMillis() - ageHours * 3600_000L));
        return s;
    }

    @Test
    void queuedLabSmsIsRefusedButFailedOrOldLabSmsIsSentOnce() {
        // queued for the lab timer (pending, not failed, inside the 24 h window): refused, nothing sent
        Sms queued = labSms(false, null, 1);
        assertTrue(com.divudi.ejb.SmsManagerEjb.isQueuedLabSms(queued, new java.util.Date()));
        assertNull(manager.resendFailedSms(queued, null, null));
        assertEquals(0, posts.get());
        assertTrue(updates.isEmpty());
        // a failed lab SMS stays pending with sendingFailed true: claimed and sent once
        Sms failed = labSms(true, Boolean.TRUE, 1);
        assertFalse(com.divudi.ejb.SmsManagerEjb.isQueuedLabSms(failed, new java.util.Date()));
        assertEquals(Boolean.TRUE, manager.resendFailedSms(failed, null, null));
        assertEquals(1, posts.get());
        assertFalse(rowPending);
    }

    @Test
    void labSmsOlderThanTheTimerWindowIsClaimed() {
        rowSentSuccessfully = false;
        Sms old = labSms(false, null, 30);
        assertFalse(com.divudi.ejb.SmsManagerEjb.isQueuedLabSms(old, new java.util.Date()));
        assertEquals(Boolean.TRUE, manager.resendFailedSms(old, null, null));
        assertEquals(1, posts.get());
    }

    @Test
    void pendingChannelRowIsClaimedSoTheChannelTimerCannotSendIt() {
        Sms c = failedSms();
        c.setSmsType(com.divudi.core.data.MessageType.ChannelBooking);
        c.setPending(true);
        assertEquals(Boolean.TRUE, manager.resendFailedSms(c, null, null));
        assertEquals(1, posts.get());
        assertFalse(rowPending);
    }

    @Test
    void requestReadBeforeAnotherUsersCorrectionIsRefusedAndSendsNothing() {
        // another user corrected the number after this request loaded the row (old number saved)
        rowNumber = "0720000002";
        Sms stale = failedSms();
        assertNull(manager.resendFailedSms(stale, null, null));
        assertEquals(0, posts.get());
        assertEquals("0710000001", stale.getReceipientNumber());
        // a request that freshly loaded the corrected number is allowed
        Sms fresh = failedSms();
        fresh.setReceipientNumber("0720000002");
        assertEquals(Boolean.TRUE, manager.resendFailedSms(fresh, null, null));
        assertEquals(1, posts.get());
    }

    @Test
    void dialogSavedNumberIsTheExpectedRecipientOfTheClaim() {
        // dialog opened with saved number 0710000001; another user's failed resend left 0720000002
        rowNumber = "0720000002";
        Sms loadedFresh = failedSms();
        loadedFresh.setReceipientNumber("0720000002");
        // the controller sets the dialog's saved number on the loaded row before the claim
        loadedFresh.setReceipientNumber("0710000001");
        assertNull(manager.resendFailedSms(loadedFresh, null, null));
        assertEquals(0, posts.get());
    }

    @Test
    void nullRecipientClaimMatchesOnlyANullRecipientRow() {
        Sms noNumber = failedSms();
        noNumber.setReceipientNumber(null);
        rowNumber = "0720000002";
        assertNull(manager.resendFailedSms(noNumber, "0730000003", null));
        assertEquals(0, posts.get());
        rowNumber = null;
        assertEquals(Boolean.TRUE, manager.resendFailedSms(noNumber, "0730000003", null));
        assertEquals(1, posts.get());
    }

    @Test
    void failedSendReleasesTheRowAndKeepsTheNoteOnRetry() {
        answer = "FAIL";
        Sms s = failedSms();
        assertEquals(Boolean.FALSE, manager.resendFailedSms(s, "0720000002", "Previous number: 0710000001. "));
        // the row is set back to failed by an explicit update, not by a merge of the loaded object
        assertTrue(updates.get(updates.size() - 1).contains("e.sentSuccessfully=:sent"));
        assertEquals(Boolean.FALSE, rowSentSuccessfully);
        assertTrue(s.getReceivedMessage().startsWith("Previous number: 0710000001. "));
        // a failed resend marks the row complete, so a batch-claimed row is not held by the 10-minute gate
        assertTrue(updates.get(updates.size() - 1).contains("e.sendingFailed=true"));
        // a later retry of the same row can claim again and keeps the note
        Sms again = failedSms();
        again.setReceipientNumber("0720000002");
        again.setReceivedMessage(s.getReceivedMessage());
        assertEquals(Boolean.FALSE, manager.resendFailedSms(again, null, "Previous number: 0710000001. "));
        assertEquals(2, posts.get());
        assertTrue(again.getReceivedMessage().startsWith("Previous number: 0710000001. "));
        assertFalse(again.getReceivedMessage().contains("Previous number: 0710000001. Previous number"));
    }

    @Test
    void batchResultIsRetriedAndKeepsTheReasonText() {
        final int[] calls = {0};
        final java.util.List<String> sql = new java.util.ArrayList<>();
        final java.util.List<Object> msgs = new java.util.ArrayList<>();
        manager.smsFacade = new SmsFacade() {
            @Override
            public int updateByJpql(String jpql, Map<String, Object> parameters, javax.persistence.TemporalType tt) {
                calls[0]++;
                if (calls[0] == 1) {
                    throw new IllegalStateException("first write fails");
                }
                sql.add(jpql);
                msgs.add(parameters.get("msg"));
                return 1;
            }
        };
        Sms s = failedSms();
        s.setSentSuccessfully(false);
        s.setReceivedMessage("Gateway said no");
        manager.writeBatchResult(s);
        assertEquals(2, calls[0]);
        assertTrue(sql.get(0).contains("e.sendingFailed=true"));
        assertTrue(sql.get(0).contains("e.receivedMessage=:msg"));
        assertEquals("Gateway said no", msgs.get(0));
    }
}
