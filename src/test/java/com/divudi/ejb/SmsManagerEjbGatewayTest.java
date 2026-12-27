package com.divudi.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.Sms;
import com.divudi.core.facade.SmsFacade;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * A refused or failed SMS gateway request returns false for every gateway type, and the
 * gateway's error text is kept in the SMS record (#27089). The gateway is a local
 * in-process HTTP server on localhost: no test reaches a real SMS gateway, and no
 * database is used. The password and the token below are fictional.
 */
class SmsManagerEjbGatewayTest {

    private static final String PASSWORD = "pw-secret-123";
    // JWT-shaped token that expires in the year 2100, so the test never calls a login URL
    private static final String TOKEN = "e30." + Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"exp\":4102444800}".getBytes(StandardCharsets.UTF_8)) + ".sig-secret-456";

    private HttpServer server;
    private int status;
    private String answer;
    private final List<String> requestPaths = new ArrayList<>();
    private final Map<String, String> text = new HashMap<>();
    private final Map<String, Boolean> flags = new HashMap<>();
    private final List<Sms> saved = new ArrayList<>();
    private SmsManagerEjb manager;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestPaths.add(exchange.getRequestURI().getPath());
            exchange.getRequestBody().readAllBytes();
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();

        manager = new SmsManagerEjb();
        manager.smsFacade = new SmsFacade() {
            @Override
            public void create(Sms entity) {
                saved.add(entity);
            }

            @Override
            public void edit(Sms entity) {
                saved.add(entity);
            }
        };
        manager.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public String getShortTextValueByKey(String key) {
                return text.get(key);
            }

            @Override
            public String getShortTextValueByKey(String key, String defaultValue) {
                return text.getOrDefault(key, defaultValue);
            }

            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return flags.getOrDefault(key, defaultValue);
            }

            @Override
            public void saveShortTextOption(String key, String value) {
                text.put(key, value);
            }
        };
        status = 200;
        answer = "";
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/send";
    }

    private Sms sms() {
        Sms s = new Sms();
        s.setReceipientNumber("0710000000");
        s.setSendingMessage("test message");
        return s;
    }

    private void configureOauth2() {
        text.put("OAuth2 SMS Gateway - URL", url());
        text.put("OAuth2 SMS Gateway - Access Token", TOKEN);
        text.put("OAuth2 SMS Gateway - Username", "user");
        text.put("OAuth2 SMS Gateway - Password", PASSWORD);
    }

    private void configureJson() {
        text.put("SMS Gateway with Basic Authentication - URL", url());
        text.put("SMS Gateway with Basic Authentication - Username", "user");
        text.put("SMS Gateway with Basic Authentication - Password", PASSWORD);
    }

    private void configureBasic() {
        configureJson();
        text.put("SMS Gateway with Basic Authentication - Username parameter", "u");
        text.put("SMS Gateway with Basic Authentication - Password parameter", "p");
        text.put("SMS Gateway with Basic Authentication - Phone Number parameter", "to");
        text.put("SMS Gateway with Basic Authentication - Message parameter", "msg");
    }

    private void configureSimpleJson() {
        text.put("SMS Gateway with Simple JSON - URL", url());
        text.put("SMS Gateway with Simple JSON - Username", "user");
        text.put("SMS Gateway with Simple JSON - Password", PASSWORD);
        text.put("SMS Gateway with Simple JSON - Additional parameter 1 value (Only Numbers)", "0");
    }

    private void assertKeptAsFailed(Sms s, String... expectedParts) {
        assertEquals(Boolean.FALSE, s.getSentSuccessfully());
        assertNotNull(s.getReceivedMessage());
        for (String part : expectedParts) {
            assertTrue(s.getReceivedMessage().contains(part), "error text lacks '" + part + "': " + s.getReceivedMessage());
        }
        assertFalse(s.getReceivedMessage().contains(PASSWORD), "password in the SMS record");
        assertFalse(s.getReceivedMessage().contains("sig-secret-456"), "token in the SMS record");
        assertFalse(saved.isEmpty(), "the SMS record must be saved");
    }

    @Test
    void oauth2RefusedRequestReturnsFalseAndKeepsGatewayErrorText() {
        configureOauth2();
        status = 403;
        answer = "{\"error\":\"mask not allowed\"}";
        Sms s = sms();
        assertFalse(manager.sendSmsByOauth2(s));
        assertKeptAsFailed(s, "403", "mask not allowed");
        assertEquals(1, requestPaths.size());
    }

    @Test
    void oauth2ServerErrorReturnsFalse() {
        configureOauth2();
        status = 500;
        answer = "gateway down";
        Sms s = sms();
        assertFalse(manager.sendSmsByOauth2(s));
        assertKeptAsFailed(s, "500", "gateway down");
    }

    @Test
    void oauth2AcceptedRequestReturnsTrue() {
        configureOauth2();
        status = 200;
        answer = "{\"serverRef\":\"1\"}";
        Sms s = sms();
        assertTrue(manager.sendSmsByOauth2(s));
        assertEquals(Boolean.TRUE, s.getSentSuccessfully());
        assertEquals("{\"serverRef\":\"1\"}", s.getReceivedMessage());
    }

    @Test
    void oauth2ErrorTextThatEchoesTheTokenIsCleaned() {
        configureOauth2();
        status = 401;
        answer = "bad token " + TOKEN + " and " + PASSWORD;
        Sms s = sms();
        assertFalse(manager.sendSmsByOauth2(s));
        assertKeptAsFailed(s, "401", "bad token");
    }

    @Test
    void oauth2GatewayThatDoesNotAnswerReturnsFalse() {
        configureOauth2();
        int port = server.getAddress().getPort();
        server.stop(0);
        text.put("OAuth2 SMS Gateway - URL", "http://127.0.0.1:" + port + "/send");
        Sms s = sms();
        assertFalse(manager.sendSmsByOauth2(s));
        assertKeptAsFailed(s, "No answer from the gateway");
        assertFalse(s.getReceivedMessage().contains("127.0.0.1"), "URL in the SMS record");
    }

    @Test
    void jsonGatewayRefusalReturnsFalseAndKeepsErrorText() {
        configureJson();
        status = 400;
        answer = "invalid number";
        Sms s = sms();
        assertFalse(manager.sendSmsWithJson(s));
        assertKeptAsFailed(s, "400", "invalid number");
    }

    @Test
    void jsonGatewayAnswerWithoutOkReturnsFalse() {
        configureJson();
        answer = "REJECTED";
        Sms s = sms();
        assertFalse(manager.sendSmsWithJson(s));
        assertKeptAsFailed(s, "REJECTED");
    }

    @Test
    void jsonGatewayOkReturnsTrue() {
        configureJson();
        answer = "OK 1234";
        Sms s = sms();
        assertTrue(manager.sendSmsWithJson(s));
        assertEquals(Boolean.TRUE, s.getSentSuccessfully());
    }

    @Test
    void basicGatewayRefusalReturnsFalseAndKeepsErrorText() {
        configureBasic();
        status = 403;
        answer = "account blocked";
        Sms s = sms();
        assertFalse(manager.sendSmsByBasicAuthentication(s));
        assertKeptAsFailed(s, "403", "account blocked");
    }

    @Test
    void basicGatewayOkReturnsTrue() {
        configureBasic();
        answer = "OK";
        Sms s = sms();
        assertTrue(manager.sendSmsByBasicAuthentication(s));
        assertEquals(Boolean.TRUE, s.getSentSuccessfully());
    }

    @Test
    void simpleJsonGatewayRefusalReturnsFalseAndKeepsErrorText() {
        configureSimpleJson();
        status = 422;
        answer = "text too long";
        Sms s = sms();
        assertFalse(manager.sendSmsWithSimpleJson(s));
        assertKeptAsFailed(s, "422", "text too long");
    }

    @Test
    void simpleJsonGatewayOkReturnsTrue() {
        configureSimpleJson();
        answer = "{\"status\":200}";
        Sms s = sms();
        assertTrue(manager.sendSmsWithSimpleJson(s));
        assertEquals(Boolean.TRUE, s.getSentSuccessfully());
    }

    @Test
    void eSmsGatewayReturnsFalseAndSaysWhy() {
        Sms s = sms();
        assertFalse(manager.sendSmsByESms(s));
        assertKeptAsFailed(s, "E-SMS");
    }

    @Test
    void sendSmsUsesTheConfiguredGatewayAndReturnsItsResult() {
        configureOauth2();
        flags.put("SMS Sent Using OAuth 2.0 Supported SMS Gateway", true);
        status = 403;
        answer = "refused";
        Sms s = sms();
        assertFalse(manager.sendSms(s));
        assertKeptAsFailed(s, "403", "refused");

        status = 200;
        answer = "accepted";
        Sms ok = sms();
        assertTrue(manager.sendSms(ok));
    }

    @Test
    void sendSmsWithNoGatewayConfiguredReturnsFalse() {
        assertFalse(manager.sendSms(sms()));
        assertTrue(requestPaths.isEmpty());
    }

    @Test
    void oldHelperMethodsStillReturnNullOnHttpError() throws IOException {
        status = 500;
        answer = "x";
        assertEquals(null, manager.executeJsonPost(url(), new org.json.JSONObject()));
        status = 200;
        answer = "fine";
        assertEquals("fine", manager.executeJsonPost(url(), new org.json.JSONObject()));
    }

    @Test
    void secretAtTheCutIsCleanedBeforeTheTextIsCut() {
        configureBasic();
        status = 403;
        // "HTTP 403: " is 10 characters; the password then starts 5 characters before the 2000 limit
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 1985; i++) {
            sb.append('x');
        }
        answer = sb + PASSWORD;
        Sms s = sms();
        assertFalse(manager.sendSmsByBasicAuthentication(s));
        assertTrue(s.getReceivedMessage().length() <= 2000);
        assertFalse(s.getReceivedMessage().contains(PASSWORD.substring(0, 5)), "part of the password at the cut");
    }

    @Test
    void urlEncodedEchoOfThePasswordIsCleaned() throws Exception {
        configureBasic();
        String odd = "p@ss word+&1";
        text.put("SMS Gateway with Basic Authentication - Password", odd);
        status = 403;
        answer = "bad request ?p=" + java.net.URLEncoder.encode(odd, "UTF-8") + " and " + odd;
        Sms s = sms();
        assertFalse(manager.sendSmsByBasicAuthentication(s));
        assertFalse(s.getReceivedMessage().contains("p%40ss"), s.getReceivedMessage());
        assertFalse(s.getReceivedMessage().contains("p@ss"), s.getReceivedMessage());
        assertTrue(s.getReceivedMessage().contains("bad request"));
    }

    @Test
    void jsonEscapedEchoOfThePasswordIsCleaned() {
        configureJson();
        String odd = "p\"w\\9/x";
        text.put("SMS Gateway with Basic Authentication - Password", odd);
        status = 400;
        answer = "{\"echo\":\"" + org.json.JSONObject.quote(odd).replaceAll("^\"|\"$", "") + "\"}";
        Sms s = sms();
        assertFalse(manager.sendSmsWithJson(s));
        assertFalse(s.getReceivedMessage().contains("w\\\\9"), s.getReceivedMessage());
        assertTrue(s.getReceivedMessage().contains("echo"));
    }

    @Test
    void urlAndJsonFormsOfTheOauth2TokenAreCleaned() {
        configureOauth2();
        String json = org.json.JSONObject.quote(TOKEN);
        status = 401;
        answer = "x " + TOKEN + " y " + json + " z";
        Sms s = sms();
        assertFalse(manager.sendSmsByOauth2(s));
        assertFalse(s.getReceivedMessage().contains("sig-secret"), s.getReceivedMessage());
    }

    @Test
    void successBodyIsCappedAndCleaned() {
        configureOauth2();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3000; i++) {
            sb.append('y');
        }
        answer = sb.toString() + PASSWORD;
        Sms s = sms();
        assertTrue(manager.sendSmsByOauth2(s));
        assertEquals(2000, s.getReceivedMessage().length());
    }

    @Test
    void passwordWithOuterSpacesIsCleanedAlsoWhenTheGatewayTrimsIt() {
        configureJson();
        text.put("SMS Gateway with Basic Authentication - Password", "  sp ace-pw  ");
        status = 403;
        answer = "line one\n  sp ace-pw  \r\nsp ace-pw\nend";
        Sms s = sms();
        assertFalse(manager.sendSmsWithJson(s));
        assertFalse(s.getReceivedMessage().contains("sp ace-pw"), s.getReceivedMessage());
        assertTrue(s.getReceivedMessage().contains("line one"));
        assertFalse(s.getReceivedMessage().contains("\n"));
    }

    @Test
    void veryLongAnswerIsReadOnlyUpToTheLimitAndSavedShort() {
        configureJson();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 300_000; i++) {
            sb.append('z');
        }
        status = 500;
        answer = sb.toString();
        Sms s = sms();
        assertFalse(manager.sendSmsWithJson(s));
        assertEquals(2000, s.getReceivedMessage().length());
        SmsManagerEjb.GatewayReply reply = manager.postJsonForReply(url(), new org.json.JSONObject());
        assertEquals(SmsManagerEjb.GatewayReply.MAX_BODY_LENGTH, reply.body.length());
        assertTrue(reply.truncated);
    }

    @Test
    void secretSplitAtTheReadLimitStaysHiddenEvenWhenCleaningShortensTheText() {
        configureJson();
        StringBuilder secret = new StringBuilder();
        for (int i = 0; i < 1000; i++) {
            secret.append((char) ('a' + (i * 7 + i / 26) % 26));
        }
        text.put("SMS Gateway with Basic Authentication - Password", secret.toString());
        StringBuilder sb = new StringBuilder();
        while (sb.length() < 70_000) {
            sb.append(secret);
        }
        status = 500;
        answer = sb.toString();
        Sms s = sms();
        assertFalse(manager.sendSmsWithJson(s));
        String saved = s.getReceivedMessage();
        assertTrue(saved.length() < 2000, "cleaning must shorten the text a lot: " + saved.length());
        assertFalse(saved.contains(secret.substring(0, 20)), "start of the secret at the read limit");
    }

    private static String oldNormalize(String text) {
        return text == null ? null : text.replaceAll("[ \\t]*[\\r\\n]+[ \\t]*", "").trim();
    }

    @Test
    void normalizeGivesTheSameTextAsBefore() {
        String[] inputs = {"", " ", "abc", "  abc  ", "a\nb", "a \n b", "a\r\nb", "a\n\nb", "a \n \n b", "\n", " \n ", "a\t\nb",
            "line one\n  line two  \r\n\tline three\n", "x  y", "a\rb", "a \t \r\n \t b", "\n\n a", "a \n\n "};
        for (String in : inputs) {
            assertEquals(oldNormalize(in), SmsManagerEjb.normalize(in), "input: [" + in + "]");
        }
        assertEquals(null, SmsManagerEjb.normalize(null));
    }

    @Test
    void normalizeIsFastOnLongRunsOfSpaces() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 65_536; i++) {
            sb.append(' ');
        }
        String spaces = sb.toString();
        assertTimeout(Duration.ofSeconds(2), () -> {
            assertEquals("", SmsManagerEjb.normalize(spaces));
            assertEquals(65_538, SmsManagerEjb.normalize("a" + spaces + "b").length());
            assertEquals("", SmsManagerEjb.cleanText(spaces, "pw-secret-123"));
        });
    }

    @Test
    void valueSplitByALineBreakIsCleaned() {
        String pw = "abcdef123456";
        assertFalse(SmsManagerEjb.cleanText("x abcdef\n123456 y", pw).contains("abcdef"));
        assertFalse(SmsManagerEjb.cleanText("x abc\r\n  def123456 y", pw).contains("def123456"));
        assertFalse(SmsManagerEjb.cleanText("x abcdef \r\n\t 123456 y", pw).contains("123456"));
        assertTrue(SmsManagerEjb.cleanText("x abcdef\n123456 y", pw).contains("***"));
    }

    @Test
    void valueSplitByTheReadLimitAndByLineBreaksIsCleaned() {
        String pw = "abcdefghij0123456789";
        String clean = SmsManagerEjb.cleanText("start line\nok " + pw.substring(0, 10), true, pw);
        assertFalse(clean.contains("abcdefghij"), clean);
        String clean2 = SmsManagerEjb.cleanText("start ab\ncdefghij0123456789 more ab\ncdefghi", true, pw);
        assertFalse(clean2.contains("abcdefghi"), clean2);
        assertFalse(clean2.endsWith("ab"), clean2);
    }

    @Test
    void splitValueSearchIsLinearForALongMessage() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 20_000; i++) {
            sb.append((char) ('a' + i % 3));
        }
        String message = sb.toString();
        assertTimeout(Duration.ofSeconds(2), () -> {
            String cleaned = SmsManagerEjb.cleanText(message + message.substring(0, 5000), true, message);
            assertFalse(cleaned.contains(message.substring(0, 50)));
        });
    }

    @Test
    void echoedMessageIsNotSavedAndTheResultStaysTheSame() {
        configureJson();
        String message = "Dear Test Person, your booking is at 10:30 with Dr. Test";
        answer = "OK received: " + message;
        Sms plain = sms();
        plain.setSendingMessage(message);
        assertTrue(manager.sendSmsWithJson(plain));
        assertFalse(plain.getReceivedMessage().contains("Dear Test Person"), plain.getReceivedMessage());
        assertTrue(plain.getReceivedMessage().contains("OK received"));

        String msg2 = "Say \"hello\" to Test Person at 10:30";
        status = 400;
        answer = "{\"text\":\"" + org.json.JSONObject.quote(msg2).replaceAll("^\"|\"$", "") + "\"}";
        Sms escaped = sms();
        escaped.setSendingMessage(msg2);
        assertFalse(manager.sendSmsWithJson(escaped));
        assertFalse(escaped.getReceivedMessage().contains("to Test Person"), escaped.getReceivedMessage());
        assertTrue(escaped.getReceivedMessage().contains("400"));
    }

    @Test
    void echoedMessageIsNotSavedOnTheOtherGatewayPaths() {
        String message = "Your appointment number 12 is at 10:30 tomorrow";
        configureOauth2();
        status = 403;
        answer = "refused: " + message;
        Sms a = sms();
        a.setSendingMessage(message);
        assertFalse(manager.sendSmsByOauth2(a));
        assertFalse(a.getReceivedMessage().contains("appointment number"), a.getReceivedMessage());

        configureBasic();
        Sms b = sms();
        b.setSendingMessage(message);
        assertFalse(manager.sendSmsByBasicAuthentication(b));
        assertFalse(b.getReceivedMessage().contains("appointment number"), b.getReceivedMessage());

        configureSimpleJson();
        Sms c = sms();
        c.setSendingMessage(message);
        assertFalse(manager.sendSmsWithSimpleJson(c));
        assertFalse(c.getReceivedMessage().contains("appointment number"), c.getReceivedMessage());
    }

    /** Sends one SMS through each of the four gateway paths that keep a gateway answer. */
    private List<Sms> sendOnAllFourPaths(String message) {
        List<Sms> results = new ArrayList<>();
        for (int path = 0; path < 4; path++) {
            Sms s = sms();
            s.setSendingMessage(message);
            if (path == 0) {
                configureOauth2();
                manager.sendSmsByOauth2(s);
            } else if (path == 1) {
                configureJson();
                manager.sendSmsWithJson(s);
            } else if (path == 2) {
                configureBasic();
                manager.sendSmsByBasicAuthentication(s);
            } else {
                configureSimpleJson();
                manager.sendSmsWithSimpleJson(s);
            }
            results.add(s);
        }
        assertEquals(4, requestPaths.size());
        return results;
    }

    @Test
    void messageThatOverlapsTheStartOfThePasswordDoesNotLeaveTheRestOfIt() {
        status = 403;
        answer = "Invalid password: " + PASSWORD;
        for (Sms s : sendOnAllFourPaths("Invalid password: p")) {
            assertKeptAsFailed(s, "403", "Invalid password: ***");
            assertFalse(s.getReceivedMessage().contains("w-secret"), s.getReceivedMessage());
        }
    }

    @Test
    void echoedMessageThatHoldsThePasswordIsNotSaved() {
        String message = "Test login text " + PASSWORD + " for Test Person";
        status = 403;
        answer = "refused: " + message;
        for (Sms s : sendOnAllFourPaths(message)) {
            assertKeptAsFailed(s, "403", "refused: ***");
            assertFalse(s.getReceivedMessage().contains("Test Person"), s.getReceivedMessage());
        }
    }

    @Test
    void longMessageWithACutAnswerIsCleanedQuickly() {
        String message = "a" + "b".repeat(19_999);
        status = 500;
        answer = "a".repeat(SmsManagerEjb.GatewayReply.MAX_BODY_LENGTH + 100);
        assertTimeout(Duration.ofSeconds(5), () -> {
            for (Sms s : sendOnAllFourPaths(message)) {
                assertKeptAsFailed(s, "500");
                assertEquals(2000, s.getReceivedMessage().length());
            }
        });
    }

    @Test
    void startOfTheMessageLeftByTheReadLimitIsNotSaved() {
        StringBuilder sb = new StringBuilder("Test Person booking ");
        for (int i = 0; sb.length() < 20_000; i++) {
            sb.append(i).append(' ');
        }
        String message = sb.toString().trim();
        status = 500;
        answer = message.repeat(4);
        for (Sms s : sendOnAllFourPaths(message)) {
            assertKeptAsFailed(s, "500", "***");
            assertFalse(s.getReceivedMessage().contains("Test Person"), s.getReceivedMessage());
        }
    }

    @Test
    void echoedMessageWithAPasswordSplitByALineBreakIsNotSaved() {
        String message = "Patient Alice pw-\nsecret-123";
        status = 403;
        answer = "refused: " + message;
        for (Sms s : sendOnAllFourPaths(message)) {
            assertKeptAsFailed(s, "403", "refused: ***");
            assertFalse(s.getReceivedMessage().contains("Alice"), s.getReceivedMessage());
        }
    }

    @Test
    void timeoutAndBrokenConnectionAreNoAnswerButARefusedConnectionIsNot() {
        assertTrue(SmsManagerEjb.isNoAnswerException(new java.net.SocketTimeoutException("Read timed out")));
        assertTrue(SmsManagerEjb.isNoAnswerException(new java.io.EOFException()));
        assertTrue(SmsManagerEjb.noAnswer(new java.net.SocketTimeoutException("Read timed out")).noAnswer);
        assertFalse(SmsManagerEjb.isNoAnswerException(new java.net.SocketTimeoutException("connect timed out")));
        assertFalse(SmsManagerEjb.isNoAnswerException(new java.net.ConnectException("refused")));
        assertFalse(SmsManagerEjb.isNoAnswerException(new java.net.UnknownHostException("host")));
    }

    @Test
    void onlyAReadPhaseFailureIsNoAnswer() {
        assertFalse(SmsManagerEjb.isNoAnswerException(new javax.net.ssl.SSLHandshakeException("handshake")));
        assertFalse(SmsManagerEjb.isNoAnswerException(new javax.net.ssl.SSLPeerUnverifiedException("peer")));
        assertFalse(SmsManagerEjb.isNoAnswerException(new IOException("HTTPS hostname wrong:  should be <x>")));
        assertFalse(SmsManagerEjb.isNoAnswerException(new IOException("Unable to tunnel through proxy. Proxy returns \"HTTP/1.1 403\"")));
        assertTrue(SmsManagerEjb.isNoAnswerException(new java.net.SocketTimeoutException("Read timed out")));
        assertTrue(SmsManagerEjb.isNoAnswerException(new java.net.SocketException("Connection reset")));
        assertTrue(SmsManagerEjb.isNoAnswerException(new java.net.SocketException("Broken pipe")));
        assertTrue(SmsManagerEjb.isNoAnswerException(new IOException("Unexpected end of file from server")));
        assertTrue(SmsManagerEjb.isNoAnswerException(new java.io.EOFException()));
    }
}
