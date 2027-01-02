package com.divudi.service.lab;

import com.divudi.core.data.lab.AnalyzerMessageStatus;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.AnalyzerMessage;
import java.util.Calendar;
import java.util.Date;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AnalyzerMessageServiceTest {

    private MessageStoreKit kit;
    private WebUser user;
    private WebUser other;

    @BeforeEach
    void setUp() {
        kit = new MessageStoreKit();
        user = new WebUser();
        user.setId(11L);
        other = new WebUser();
        other.setId(12L);
    }

    private AnalyzerMessageDraft draft(String hash, boolean trusted) {
        AnalyzerMessageDraft d = new AnalyzerMessageDraft();
        d.endpoint = "middleware/test_results";
        d.user = user;
        d.body = "{}";
        d.contentHash = hash;
        d.analyzerText = "HumaLyte / 7";
        d.trustedTime = trusted;
        d.resultCount = 1;
        return d;
    }

    private Long save(AnalyzerMessageDraft d) {
        return kit.service.saveReceived(d);
    }

    @Test
    public void newRowHasTheHeaderAndStatusReceived() {
        AnalyzerMessageDraft d = draft("h1", false);
        d.ipAddress = "192.0.2.1";
        d.messageType = "OUL^R22";
        d.messageId = "C1";
        Long id = save(d);
        AnalyzerMessage m = kit.only();
        assertEquals(id, m.getId());
        assertEquals(AnalyzerMessageStatus.RECEIVED, m.getStatus());
        assertNotNull(m.getReceivedAt());
        assertEquals("h1", m.getContentHash());
        assertEquals("middleware/test_results", m.getEndpoint());
        assertSame(user, m.getWebUser());
        assertEquals(1, m.getResultCount());
        assertNull(m.getDuplicateOf());
    }

    @Test
    public void machineAndDepartmentMachineComeOnlyFromIdsThatExistAndAreNotRetired() {
        AnalyzerMessageDraft d = draft("h1", false);
        d.departmentMachineId = "9";
        d.machineId = "7";
        save(d);
        assertSame(kit.departmentMachine, kit.rows.get(0).getDepartmentMachine());
        assertSame(kit.machine, kit.rows.get(0).getMachine());

        AnalyzerMessageDraft none = draft("h2", false);
        none.departmentMachineId = "not a number";
        none.machineId = "99";
        save(none);
        assertNull(kit.rows.get(1).getDepartmentMachine());
        assertNull(kit.rows.get(1).getMachine());

        kit.departmentMachine.setRetired(true);
        kit.machine.setRetired(true);
        AnalyzerMessageDraft retired = draft("h3", false);
        retired.departmentMachineId = "9";
        retired.machineId = "7";
        save(retired);
        assertNull(kit.rows.get(2).getDepartmentMachine());
        assertNull(kit.rows.get(2).getMachine());
    }

    @Test
    public void textColumnsAreCutToTheirLength() {
        AnalyzerMessageDraft d = draft("h1", false);
        d.analyzerText = "a".repeat(400);
        d.errorText = "e".repeat(3000);
        save(d);
        assertEquals(255, kit.only().getAnalyzerText().length());
        assertEquals(1000, kit.only().getErrorText().length());
    }

    @Test
    public void sameMessageAgainIsLinkedToTheFirstAndFinishesAsDuplicate() {
        Long first = save(draft("h1", false));
        kit.service.finish(first, AnalyzerMessageStatus.PROCESSED, null, 1, 1);
        Long second = save(draft("h1", false));
        kit.service.finish(second, AnalyzerMessageStatus.PROCESSED, null, 1, 1);
        assertEquals(AnalyzerMessageStatus.PROCESSED, kit.statusOf(0));
        assertEquals(AnalyzerMessageStatus.DUPLICATE, kit.statusOf(1));
        assertSame(kit.rows.get(0), kit.rows.get(1).getDuplicateOf());
        // a third one points to the first one, not to the duplicate
        Long third = save(draft("h1", false));
        kit.service.finish(third, AnalyzerMessageStatus.PROCESSED, null, 1, 1);
        assertSame(kit.rows.get(0), kit.rows.get(2).getDuplicateOf());
        assertEquals(AnalyzerMessageStatus.DUPLICATE, kit.statusOf(2));
    }

    @Test
    public void duplicateThatFailsKeepsItsFailureStatusAndTheLink() {
        kit.service.finish(save(draft("h1", false)), AnalyzerMessageStatus.PROCESSED, null, 2, 2);
        Long second = save(draft("h1", false));
        kit.service.finish(second, AnalyzerMessageStatus.PARTIAL, "Not saved: 1 of 2", 2, 1);
        assertEquals(AnalyzerMessageStatus.PARTIAL, kit.statusOf(1));
        assertSame(kit.rows.get(0), kit.rows.get(1).getDuplicateOf());
        Long third = save(draft("h1", false));
        kit.service.finish(third, AnalyzerMessageStatus.FAILED, "Not saved: 2 of 2", 2, 0);
        assertEquals(AnalyzerMessageStatus.FAILED, kit.statusOf(2));
        assertNotNull(kit.rows.get(2).getDuplicateOf());
    }

    @Test
    public void earlierMessageThatDidNotSucceedMakesNoDuplicate() {
        for (AnalyzerMessageStatus s : new AnalyzerMessageStatus[]{AnalyzerMessageStatus.FAILED,
            AnalyzerMessageStatus.PARTIAL, AnalyzerMessageStatus.RECEIVED}) {
            kit = new MessageStoreKit();
            Long first = save(draft("h1", false));
            kit.service.finish(first, s, "x", 1, 0);
            save(draft("h1", false));
            assertNull(kit.rows.get(1).getDuplicateOf(), s.name());
        }
    }

    @Test
    public void withoutTrustedTimeTheEarlierMessageMustBeInsideTheWindow() {
        Long first = save(draft("h1", false));
        kit.service.finish(first, AnalyzerMessageStatus.PROCESSED, null, 1, 1);
        kit.rows.get(0).setReceivedAt(minutesAgo(11));
        save(draft("h1", false));
        assertNull(kit.rows.get(1).getDuplicateOf(), "11 minutes is outside the window of 10");

        kit.rows.get(0).setReceivedAt(minutesAgo(9));
        save(draft("h1", false));
        assertSame(kit.rows.get(0), kit.rows.get(2).getDuplicateOf(), "9 minutes is inside");

        kit.resendWindow = 30;
        kit.rows.get(0).setReceivedAt(minutesAgo(20));
        save(draft("h1", false));
        assertSame(kit.rows.get(0), kit.rows.get(3).getDuplicateOf(), "the window comes from the setting");
    }

    @Test
    public void withTrustedTimeThereIsNoTimeLimit() {
        kit.service.finish(save(draft("h1", true)), AnalyzerMessageStatus.PROCESSED, null, 1, 1);
        kit.rows.get(0).setReceivedAt(minutesAgo(60 * 24 * 40));
        save(draft("h1", true));
        assertSame(kit.rows.get(0), kit.rows.get(1).getDuplicateOf());
    }

    @Test
    public void differentHashEndpointUserOrAnalyzerIsNotADuplicate() {
        kit.service.finish(save(draft("h1", true)), AnalyzerMessageStatus.PROCESSED, null, 1, 1);
        save(draft("h2", true));
        AnalyzerMessageDraft e = draft("h1", true);
        e.endpoint = "limsmw/observation";
        save(e);
        AnalyzerMessageDraft u = draft("h1", true);
        u.user = other;
        save(u);
        AnalyzerMessageDraft a = draft("h1", true);
        a.analyzerText = "Other";
        save(a);
        AnalyzerMessageDraft n = draft("h1", true);
        n.analyzerText = null;
        save(n);
        for (int i = 1; i < kit.rows.size(); i++) {
            assertNull(kit.rows.get(i).getDuplicateOf(), "row " + i);
        }
    }

    @Test
    public void aFaultInTheDuplicateSearchDoesNotLoseTheRow() {
        kit.service.finish(save(draft("h1", false)), AnalyzerMessageStatus.PROCESSED, null, 1, 1);
        kit.failSearch = true;
        Long id = save(draft("h1", false));
        assertNotNull(id);
        assertEquals(2, kit.rows.size());
        assertNull(kit.rows.get(1).getDuplicateOf());
        kit.failSearch = false;
        kit.failEarlierRead = true;
        assertNotNull(save(draft("h1", false)));
        assertEquals(3, kit.rows.size());
        assertNull(kit.rows.get(2).getDuplicateOf());
    }

    @Test
    public void rowWithoutBodyAndHashIsNeverADuplicate() {
        AnalyzerMessageDraft d = draft(null, false);
        d.body = null;
        d.status = AnalyzerMessageStatus.FAILED;
        d.errorText = "Body could not be read; size 12";
        save(d);
        save(d);
        assertEquals(AnalyzerMessageStatus.FAILED, kit.statusOf(0));
        assertNull(kit.rows.get(1).getDuplicateOf());
        assertNull(kit.rows.get(1).getMessage());
    }

    @Test
    public void retentionSettingEmptyZeroOrNegativeWorksAsTwelve() {
        assertEquals(12, AnalyzerMessageService.retentionMonthsOf(null));
        assertEquals(12, AnalyzerMessageService.retentionMonthsOf(0L));
        assertEquals(12, AnalyzerMessageService.retentionMonthsOf(-3L));
        assertEquals(6, AnalyzerMessageService.retentionMonthsOf(6L));
        assertEquals(1200, AnalyzerMessageService.retentionMonthsOf(1_000_000L));
        assertEquals(1200, AnalyzerMessageService.retentionMonthsOf(1201L));
        assertEquals(1200, AnalyzerMessageService.retentionMonthsOf(1200L));
    }

    @Test
    public void retentionCutoffIsTheNumberOfMonthsBack() {
        Calendar now = Calendar.getInstance();
        now.set(2026, Calendar.DECEMBER, 27, 3, 20, 0);
        Date cutoff = AnalyzerMessageService.cutoffOf(now.getTime(), 12);
        Calendar c = Calendar.getInstance();
        c.setTime(cutoff);
        assertEquals(2025, c.get(Calendar.YEAR));
        assertEquals(Calendar.DECEMBER, c.get(Calendar.MONTH));
    }

    @Test
    public void purgeEmptiesOnlyOldBodiesAndKeepsHeaderHashAndRowsWithoutReceivedTime() {
        for (int i = 0; i < 3; i++) {
            save(draft("h" + i, false));
        }
        kit.rows.get(0).setReceivedAt(monthsAgo(13));
        kit.rows.get(1).setReceivedAt(monthsAgo(11));
        kit.rows.get(2).setReceivedAt(null);
        AnalyzerMessage old = kit.rows.get(0);
        int n = kit.service.purgeBodiesBefore(AnalyzerMessageService.cutoffOf(new Date(), 12));
        assertEquals(1, n);
        assertNull(old.getMessage());
        assertNotNull(old.getBodyClearedAt());
        assertEquals("h0", old.getContentHash());
        assertEquals(AnalyzerMessageStatus.RECEIVED, old.getStatus());
        assertEquals("{}", kit.rows.get(1).getMessage());
        assertEquals("{}", kit.rows.get(2).getMessage());
        assertNull(kit.rows.get(2).getBodyClearedAt());
    }

    @Test
    public void purgeWorksInBatchesAndStopsWhenNothingIsDue() {
        for (int i = 0; i < 1200; i++) {
            save(draft("h" + i, false));
            kit.rows.get(i).setReceivedAt(monthsAgo(14));
        }
        int n = kit.service.purgeBodiesBefore(AnalyzerMessageService.cutoffOf(new Date(), 12));
        assertEquals(1200, n);
        assertEquals(3, kit.clearCalls, "500 + 500 + 200");
        assertEquals(0, kit.service.purgeBodiesBefore(AnalyzerMessageService.cutoffOf(new Date(), 12)));
    }

    private static Date minutesAgo(long minutes) {
        return new Date(System.currentTimeMillis() - minutes * 60_000L);
    }

    private static Date monthsAgo(int months) {
        return AnalyzerMessageService.cutoffOf(new Date(), months);
    }

    @Test
    public void aFailedSaveLeavesTheMethodWithoutTheTextOfTheDatabaseError() {
        String marker = "MARKERVALUE123";
        java.sql.SQLException sql = new java.sql.SQLException("Data too long for column MESSAGE bind => [" + marker + "]", "22001", 1406);
        kit.createFault = new RuntimeException("Internal Exception: " + sql.getMessage(), sql);
        AnalyzerMessageSaveException e = assertThrows(AnalyzerMessageSaveException.class, () -> save(draft("h1", false)));
        assertFalse(e.getMessage().contains(marker), e.getMessage());
        assertNull(e.getCause(), "a cause would write its text to the log");
        assertTrue(e.isBodyDataError());
        assertNotNull(AnalyzerMessageSaveException.class.getAnnotation(javax.ejb.ApplicationException.class));

        kit.createFault = new RuntimeException("Table gone " + marker, new java.sql.SQLException("Table gone " + marker, "42S02", 1146));
        AnalyzerMessageSaveException other = assertThrows(AnalyzerMessageSaveException.class, () -> save(draft("h2", false)));
        assertFalse(other.getMessage().contains(marker));
        assertFalse(other.isBodyDataError());
    }

    @Test
    public void aFailedFinishLeavesTheMethodWithoutTheTextOfTheError() {
        Long id = save(draft("h1", false));
        kit.failEdit = true;
        AnalyzerMessageSaveException e = assertThrows(AnalyzerMessageSaveException.class,
                () -> kit.service.finish(id, AnalyzerMessageStatus.PROCESSED, null, 1, 1));
        assertNull(e.getCause());
    }
}
