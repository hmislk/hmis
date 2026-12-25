package com.divudi.bean.inward;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.dataStructure.ChargeItemTotal;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.ejb.FinalBillLockBean;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Settle of a provisional bill (#27115): the refusal checks run before any
 * rebuild write, the tables are rebuilt on every accepted settle (also when the
 * bean already holds the same admission id), and a value typed into the busy
 * fallback rows is refused, not dropped.
 */
class BhtSummeryControllerSettleOrderTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();

    @BeforeEach
    void install() {
        faces.install();
    }

    @AfterEach
    void uninstall() {
        faces.uninstall();
    }

    private static PatientEncounter encounter(Long id) {
        PatientEncounter pe = new PatientEncounter();
        pe.setId(id);
        return pe;
    }

    private static void inject(BhtSummeryController c, String name, Object value) throws Exception {
        Field f = BhtSummeryController.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(c, value);
    }

    private static BhtSummeryController controller(long finalizedCount) throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        inject(c, "finalBillLockBean", new FinalBillLockBean());
        inject(c, "patientEncounterFacade", new PatientEncounterFacade() {
            @Override
            public long findLongByJpql(String jpql, Map<String, Object> parameters) {
                return finalizedCount;
            }
        });
        inject(c, "billFacade", new BillFacade() {
            @Override
            public long findLongByJpql(String jpql, Map<String, Object> parameters) {
                return 0;
            }
        });
        return c;
    }

    private static Bill provisionalOf(PatientEncounter pe) {
        Bill b = new Bill();
        b.setPatientEncounter(pe);
        return b;
    }

    @Test
    void refusedSettleMakesNoRebuildWrite() throws Exception {
        BhtSummeryController c = controller(1);
        c.setPatientEncounter(encounter(7L));
        List<ChargeItemTotal> sentinel = new ArrayList<>();
        sentinel.add(new ChargeItemTotal());
        c.setChargeItemTotals(sentinel);

        // A different admission that is already finalized.
        String outcome = c.settleProvisionalBill(provisionalOf(encounter(8L)));

        assertEquals("", outcome);
        // A rebuild would have cleared the rows first (makeNull) and written data.
        assertSame(sentinel, c.chargeItemTotalsForTest());
        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("Payment is Finalized")));
    }

    @Test
    void acceptedSettleRebuildsEvenWhenTheBeanHoldsTheSameAdmission() throws Exception {
        BhtSummeryController c = controller(0);
        c.setPatientEncounter(encounter(7L));
        List<ChargeItemTotal> stale = new ArrayList<>();
        stale.add(new ChargeItemTotal());
        c.setChargeItemTotals(stale);

        try {
            c.settleProvisionalBill(provisionalOf(encounter(7L)));
        } catch (RuntimeException expectedWithoutDatabase) {
            // The rebuild reaches a service this unit test does not provide.
        }

        assertNotSame(stale, c.chargeItemTotalsForTest(), "the cached rows were rebuilt for the same admission id");
    }

    @Test
    void editTypedIntoTheBusyFallbackRowsIsRefused() {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(7L));
        List<ChargeItemTotal> rows = new ArrayList<>();
        rows.add(new ChargeItemTotal());
        c.setChargeItemTotals(rows);
        c.publishTotals();
        assertFalse(c.refuseEditedFallbackRows(), "no edit yet");

        ChargeItemTotal shown = c.publishedRowsForTest().get(0);
        shown.setAdjustedTotal(123.0);

        assertTrue(c.refuseEditedFallbackRows(), "the typed value is refused with the busy message");
        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("recalculated in another tab")));
        assertFalse(c.refuseEditedFallbackRows(), "refused once");
    }

    private BhtSummeryController withEditedFallbackRow() {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(7L));
        c.setPageEncounterId(7L);
        List<ChargeItemTotal> rows = new ArrayList<>();
        rows.add(new ChargeItemTotal());
        c.setChargeItemTotals(rows);
        c.publishTotals();
        c.publishedRowsForTest().get(0).setAdjustedTotal(50.0);
        return c;
    }

    @Test
    void saveActionsRefuseBeforeAnyWriteWhenAFallbackRowWasEdited() {
        // No facade or service is set: any write would throw a NullPointerException.
        BhtSummeryController c = withEditedFallbackRow();
        c.settle();
        assertEquals(1, faces.messages.size(), "settle refused");

        c = withEditedFallbackRow();
        faces.messages.clear();
        c.saveProvisionalBill();
        assertEquals(1, faces.messages.size(), "saveProvisionalBill refused");

        c = withEditedFallbackRow();
        faces.messages.clear();
        c.createTempBill();
        assertEquals(1, faces.messages.size(), "createTempBill refused");

        c = withEditedFallbackRow();
        faces.messages.clear();
        c.processFinalBill();
        assertEquals(1, faces.messages.size(), "processFinalBill refused");

        c = withEditedFallbackRow();
        faces.messages.clear();
        c.settleOriginalBill();
        assertEquals(1, faces.messages.size(), "settleOriginalBill refused");

        c = withEditedFallbackRow();
        faces.messages.clear();
        assertEquals("", c.settleProvisionalBill(provisionalOf(encounter(7L))), "settleProvisionalBill refused");
        assertEquals(1, faces.messages.size());
    }

    @Test
    void theFlagIsClearedByARebuildAndByAnAdmissionChange() {
        BhtSummeryController c = withEditedFallbackRow();
        c.makeNull();
        assertFalse(c.refuseEditedFallbackRows(), "makeNull clears the flag");

        c = withEditedFallbackRow();
        c.setPatientEncounter(encounter(8L));
        assertFalse(c.refuseEditedFallbackRows(), "an admission change clears the flag");
    }

    @Test
    void theBlurListenerRefusesOnceAndClearsTheFlag() {
        BhtSummeryController c = withEditedFallbackRow();
        c.updateTotal();
        assertEquals(1, faces.messages.size(), "the blur listener refuses");
        assertFalse(c.refuseEditedFallbackRows(), "and clears the flag");
    }
}
