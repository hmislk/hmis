package com.divudi.service.lab;

import com.divudi.core.data.lab.AnalyzerMessageStatus;
import com.divudi.core.entity.WebUser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AnalyzerMessageRecorderTest {

    private static AnalyzerMessageDraft draft(int count) {
        AnalyzerMessageDraft d = new AnalyzerMessageDraft();
        d.endpoint = "middleware/test_results";
        d.user = new WebUser();
        d.resultCount = count;
        return d;
    }

    @Test
    public void statusRuleAllSomeNone() {
        assertEquals(AnalyzerMessageStatus.PROCESSED, AnalyzerMessageRecorder.statusOf(3, 3, false, false));
        assertEquals(AnalyzerMessageStatus.PARTIAL, AnalyzerMessageRecorder.statusOf(3, 1, false, false));
        assertEquals(AnalyzerMessageStatus.FAILED, AnalyzerMessageRecorder.statusOf(3, 0, false, false));
        assertEquals(AnalyzerMessageStatus.FAILED, AnalyzerMessageRecorder.statusOf(0, 0, false, false));
        assertEquals(AnalyzerMessageStatus.PROCESSED, AnalyzerMessageRecorder.statusOf(0, 0, true, false));
        assertEquals(AnalyzerMessageStatus.FAILED, AnalyzerMessageRecorder.statusOf(0, 0, true, true), "a calibration with a fault");
        assertEquals(AnalyzerMessageStatus.PARTIAL, AnalyzerMessageRecorder.statusOf(3, 3, false, true), "all saved, then a fault: the sender gets an error");
        assertEquals(AnalyzerMessageStatus.PARTIAL, AnalyzerMessageRecorder.statusOf(1, 1, false, true));
    }

    @Test
    public void errorTextSaysWhatIsMissing() {
        assertEquals("Not saved: 2 of 5", AnalyzerMessageRecorder.errorTextOf(5, 3, null));
        assertEquals("No results in the message", AnalyzerMessageRecorder.errorTextOf(0, 0, null));
        assertEquals("Unknown message type", AnalyzerMessageRecorder.errorTextOf(0, 0, "Unknown message type"));
    }

    @Test
    public void countsGoToTheRowAndOnlyTheFirstFaultIsKept() {
        MessageStoreKit kit = new MessageStoreKit();
        kit.recorder.beginJson(draft(3), "{\"a\":1}");
        kit.recorder.resultReceived();
        kit.recorder.resultSaved();
        kit.recorder.fault(new IllegalStateException("first"));
        kit.recorder.fault(new IllegalArgumentException("second"));
        kit.recorder.finish();
        kit.recorder.finish();
        assertEquals(AnalyzerMessageStatus.PARTIAL, kit.only().getStatus());
        assertEquals(3, kit.only().getResultCount());
        assertEquals(1, kit.only().getSavedCount());
        assertEquals("IllegalStateException", kit.only().getErrorText());
    }

    @Test
    public void withoutBeginNothingIsWritten() {
        MessageStoreKit kit = new MessageStoreKit();
        kit.recorder.resultReceived();
        kit.recorder.resultSaved();
        kit.recorder.fault(new RuntimeException());
        kit.recorder.finish();
        assertTrue(kit.rows.isEmpty());
        assertFalse(kit.recorder.isActive());
    }

    @Test
    public void noFailureOfTheServiceEscapes() {
        MessageStoreKit failing = new MessageStoreKit();
        failing.failCreate = true;
        assertDoesNotThrow(() -> failing.recorder.beginJson(draft(1), "{}"));
        assertDoesNotThrow(() -> failing.recorder.finish());

        AnalyzerMessageRecorder noService = new AnalyzerMessageRecorder();
        assertDoesNotThrow(() -> noService.beginHl7(draft(1), "MSH|^~\\&|a"));
        assertDoesNotThrow(() -> noService.finish());

        MessageStoreKit failingFinish = new MessageStoreKit();
        failingFinish.failEdit = true;
        failingFinish.recorder.beginAstm(draft(1), "H|\\^&");
        assertDoesNotThrow(() -> failingFinish.recorder.finish());
    }

    @Test
    public void calibrationWithAFaultIsFailed() {
        MessageStoreKit kit = new MessageStoreKit();
        kit.recorder.beginText(draft(0), "C");
        kit.recorder.expectNoResults();
        kit.recorder.fault(new IllegalStateException("x"));
        kit.recorder.finish();
        assertEquals(AnalyzerMessageStatus.FAILED, kit.only().getStatus());
    }

    @Test
    public void ifTheRowWithABodyCannotBeSavedItIsSavedOnceMoreWithoutTheBody() {
        MessageStoreKit kit = new MessageStoreKit();
        kit.failCreateWithBody = true;
        kit.recorder.beginText(draft(1), "some text");
        kit.recorder.finish();
        assertNull(kit.only().getMessage());
        assertEquals(AnalyzerMessageBody.sha256("some text"), kit.only().getContentHash());
        assertEquals(AnalyzerMessageStatus.FAILED, kit.only().getStatus());
        assertEquals("Body could not be stored; size 9", kit.only().getErrorText());
    }

    @Test
    public void faultAfterAllResultsWereSavedIsPartialAndANormalMessageIsProcessed() {
        MessageStoreKit kit = new MessageStoreKit();
        kit.recorder.beginText(draft(2), "x");
        kit.recorder.resultReceived();
        kit.recorder.resultSaved();
        kit.recorder.resultReceived();
        kit.recorder.resultSaved();
        kit.recorder.fault(new IllegalStateException("late"));
        kit.recorder.finish();
        assertEquals(AnalyzerMessageStatus.PARTIAL, kit.only().getStatus());
        assertEquals("IllegalStateException", kit.only().getErrorText());

        MessageStoreKit normal = new MessageStoreKit();
        normal.recorder.beginText(draft(2), "x");
        normal.recorder.resultReceived();
        normal.recorder.resultSaved();
        normal.recorder.resultReceived();
        normal.recorder.resultSaved();
        normal.recorder.finish();
        assertEquals(AnalyzerMessageStatus.PROCESSED, normal.only().getStatus());
    }

    @Test
    public void onlyADataErrorIsTriedAgainWithoutTheBody() {
        java.sql.SQLException tooLong = new java.sql.SQLException("Data too long", "22001", 1406);
        assertTrue(AnalyzerMessageRecorder.isBodyDataError(new RuntimeException(new RuntimeException(tooLong))));
        assertTrue(AnalyzerMessageRecorder.isBodyDataError(new java.sql.SQLException("Incorrect string value", "HY000", 1366)));
        assertTrue(AnalyzerMessageRecorder.isBodyDataError(new java.sql.SQLException("Got a packet bigger than 'max_allowed_packet' bytes", "08S01", 1153)));
        assertFalse(AnalyzerMessageRecorder.isBodyDataError(new RuntimeException(new java.sql.SQLException("Table doesn't exist", "42S02", 1146))));
        assertFalse(AnalyzerMessageRecorder.isBodyDataError(new RuntimeException(new java.sql.SQLException("Communications link failure", "08S01", 0))));
        assertFalse(AnalyzerMessageRecorder.isBodyDataError(new RuntimeException(new java.sql.SQLException("Lock wait timeout exceeded", "40001", 1205))));
        assertFalse(AnalyzerMessageRecorder.isBodyDataError(new IllegalStateException("x")));

        for (java.sql.SQLException other : new java.sql.SQLException[]{
            new java.sql.SQLException("Table doesn't exist", "42S02", 1146),
            new java.sql.SQLException("Communications link failure", "08S01", 0),
            new java.sql.SQLException("Lock wait timeout exceeded", "40001", 1205)}) {
            MessageStoreKit kit = new MessageStoreKit();
            kit.createFault = new RuntimeException(other);
            kit.recorder.beginText(draft(1), "some text");
            assertEquals(1, kit.createCalls, "no second try for " + other.getSQLState());
            assertTrue(kit.rows.isEmpty());
        }
        MessageStoreKit data = new MessageStoreKit();
        data.failCreateWithBody = true;
        data.recorder.beginText(draft(1), "some text");
        assertEquals(2, data.createCalls);
    }

    @Test
    public void bodyThatCannotBeReadMakesAFailedRowWithNoBodyAndItsSize() {
        MessageStoreKit kit = new MessageStoreKit();
        kit.recorder.beginJson(draft(1), "[1,2");
        kit.recorder.finish();
        assertNull(kit.only().getMessage());
        assertNull(kit.only().getContentHash());
        assertEquals("Body could not be read; size 4", kit.only().getErrorText());
    }
}
