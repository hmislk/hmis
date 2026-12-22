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
            // the conditional update of the claim, run on the one row
            @Override
            public synchronized int updateByJpql(String jpql, Map<String, Object> parameters) {
                if (!jpql.contains("sentSuccessfully=false or e.sentSuccessfully is null")) {
                    throw new IllegalStateException("unexpected update: " + jpql);
                }
                if (rowSentSuccessfully == null || !rowSentSuccessfully) {
                    rowSentSuccessfully = true;
                    rowPending = false;
                    return 1;
                }
                return 0;
            }

            @Override
            public void edit(Sms entity) {
                saves++;
                rowSentSuccessfully = entity.getSentSuccessfully();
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
        assertTrue(saves >= 1);
        assertEquals(Boolean.TRUE, rowSentSuccessfully);
        // the same row cannot be resent again after a success
        assertNull(manager.resendFailedSms(failedSms(), null, null));
        assertEquals(1, posts.get());
    }

    @Test
    void failedSendReleasesTheRowAndKeepsTheNoteOnRetry() {
        answer = "FAIL";
        Sms s = failedSms();
        assertEquals(Boolean.FALSE, manager.resendFailedSms(s, "0720000002", "Previous number: 0710000001. "));
        assertEquals(Boolean.FALSE, rowSentSuccessfully);
        assertTrue(s.getReceivedMessage().startsWith("Previous number: 0710000001. "));
        // a later retry of the same row can claim again and keeps the note
        Sms again = failedSms();
        again.setReceivedMessage(s.getReceivedMessage());
        assertEquals(Boolean.FALSE, manager.resendFailedSms(again, null, "Previous number: 0710000001. "));
        assertEquals(2, posts.get());
        assertTrue(again.getReceivedMessage().startsWith("Previous number: 0710000001. "));
        assertFalse(again.getReceivedMessage().contains("Previous number: 0710000001. Previous number"));
    }
}
