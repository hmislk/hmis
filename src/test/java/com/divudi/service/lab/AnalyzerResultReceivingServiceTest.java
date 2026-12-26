package com.divudi.service.lab;

import com.divudi.core.entity.Item;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.ejb.ApplicationException;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AnalyzerResultReceivingServiceTest {

    private static class RecordingService extends AnalyzerResultReceivingService {

        final List<String> calls = new ArrayList<>();
        PatientReport unapproved;
        PatientReport unsaved;
        boolean approvedExists;

        @Override
        protected List<PatientInvestigation> lockInOrder(List<Long> orderedIds) {
            calls.add("lock " + orderedIds);
            List<PatientInvestigation> l = new ArrayList<>();
            for (Long id : orderedIds) {
                PatientInvestigation pi = new PatientInvestigation();
                pi.setId(id);
                l.add(pi);
            }
            return l;
        }

        @Override
        protected PatientReport fetchUnapprovedReport(PatientInvestigation pi, Item item) {
            calls.add("find unapproved");
            return unapproved;
        }

        @Override
        protected PatientReport fetchUnsavedReport(PatientInvestigation pi) {
            calls.add("find unsaved");
            return unsaved;
        }

        @Override
        protected boolean fetchHasApprovedReport(PatientInvestigation pi) {
            calls.add("find approved");
            return approvedExists;
        }
    }

    @Test
    public void lockOrderIsAscendingWithoutRepeatsAndNulls() {
        assertEquals(Arrays.asList(3L, 7L, 9L),
                AnalyzerResultReceivingService.lockOrder(Arrays.asList(9L, 3L, null, 7L, 3L)));
        assertTrue(AnalyzerResultReceivingService.lockOrder(null).isEmpty());
    }

    @Test
    public void lockIsTheFirstCallAndIsInAscendingIdOrder() {
        RecordingService s = new RecordingService();
        List<String> seenByWork = new ArrayList<>();
        s.runLocked(Arrays.asList(12L, 5L, 12L), locked -> {
            seenByWork.addAll(s.calls);
            return locked.size();
        });
        assertEquals(Arrays.asList("lock [5, 12]"), s.calls);
        // when the work starts, the lock has been taken and nothing else has been read
        assertEquals(Arrays.asList("lock [5, 12]"), seenByWork);
    }

    @Test
    public void workGetsLockedInvestigationsInAscendingOrderAndItsAnswerIsReturned() {
        RecordingService s = new RecordingService();
        String answer = s.runLocked(Arrays.asList(8L, 2L), locked -> locked.get(0).getId() + "," + locked.get(1).getId());
        assertEquals("2,8", answer);
    }

    @Test
    public void failureOfTheWorkIsCarriedOutWithTheOriginalException() {
        RecordingService s = new RecordingService();
        NullPointerException original = new NullPointerException();
        AnalyzerResultSaveException e = assertThrows(AnalyzerResultSaveException.class,
                () -> s.runLocked(Arrays.asList(1L), locked -> {
                    throw original;
                }));
        assertSame(original, e.getOriginal());
        assertNull(e.getOriginal().getMessage());
    }

    @Test
    public void saveExceptionRollsBackAndRunLockedStartsANewTransaction() throws Exception {
        assertTrue(AnalyzerResultSaveException.class.getAnnotation(ApplicationException.class).rollback());
        TransactionAttribute ta = AnalyzerResultReceivingService.class
                .getMethod("runLocked", java.util.Collection.class, AnalyzerResultReceivingService.LockedWork.class)
                .getAnnotation(TransactionAttribute.class);
        assertNotNull(ta);
        assertEquals(TransactionAttributeType.REQUIRES_NEW, ta.value());
    }

    @Test
    public void existingUnapprovedReportIsUsedAndNoReportIsMade() {
        RecordingService s = new RecordingService();
        PatientReport existing = new PatientReport();
        s.unapproved = existing;
        int[] made = {0};
        PatientReport r = s.findOrCreateUnapprovedReport(new PatientInvestigation(), null, () -> {
            made[0]++;
            return new PatientReport();
        });
        assertSame(existing, r);
        assertEquals(0, made[0]);
    }

    @Test
    public void newReportIsMadeOnlyWhenNoUnapprovedReportExists() {
        RecordingService s = new RecordingService();
        PatientReport created = new PatientReport();
        int[] made = {0};
        PatientReport r = s.findOrCreateUnapprovedReport(new PatientInvestigation(), null, () -> {
            made[0]++;
            return created;
        });
        assertSame(created, r);
        assertEquals(1, made[0]);
    }

    @Test
    public void unsavedReportIsUsedBeforeANewOneIsMade() {
        RecordingService s = new RecordingService();
        PatientReport existing = new PatientReport();
        s.unsaved = existing;
        assertSame(existing, s.findOrCreateUnsavedReport(new PatientInvestigation(), () -> {
            throw new AssertionError("must not create");
        }));
        s.unsaved = null;
        PatientReport created = new PatientReport();
        assertSame(created, s.findOrCreateUnsavedReport(new PatientInvestigation(), () -> created));
    }

    @Test
    public void approvedReportAnswerComesFromTheDatabaseRead() {
        RecordingService s = new RecordingService();
        assertFalse(s.hasApprovedReport(new PatientInvestigation()));
        s.approvedExists = true;
        assertTrue(s.hasApprovedReport(new PatientInvestigation()));
    }
}
