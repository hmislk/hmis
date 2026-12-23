package com.divudi.bean.inward;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.dataStructure.ChargeItemTotal;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.facade.PatientEncounterFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A money action runs only for the admission the page shows (#27191). No facade or
 * service is set in most tests: any write would throw a NullPointerException.
 */
class BhtSummeryControllerPageAdmissionTest {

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

    /** A bean on admission 7 with rows built for builtFor and a page that posted pageId. */
    private static BhtSummeryController controller(Long pageId, Long builtFor, List<ChargeItemTotal> rows) throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(7L));
        c.setChargeItemTotals(rows);
        c.setPageEncounterId(pageId);
        inject(c, "builtForEncounterId", builtFor);
        return c;
    }

    private List<ChargeItemTotal> sentinel() {
        List<ChargeItemTotal> rows = new ArrayList<>();
        rows.add(new ChargeItemTotal());
        return rows;
    }

    private void assertRefusedWithNothingDone(BhtSummeryController c, List<ChargeItemTotal> rows, String what) {
        assertEquals(1, faces.messages.size(), what + " is refused");
        assertTrue(faces.messages.get(0).contains("Admission changed in another tab"), what);
        assertSame(rows, c.chargeItemTotalsForTest(), what + " rebuilt nothing");
        faces.messages.clear();
    }

    @Test
    void settleRefusedWhenPageAdmissionDiffersFromBean() throws Exception {
        List<ChargeItemTotal> rows = sentinel();
        BhtSummeryController c = controller(8L, 7L, rows);
        c.settle();
        assertRefusedWithNothingDone(c, rows, "settle");
    }

    @Test
    void everyMoneyActionRefusedWhenPageAdmissionDiffersFromBean() throws Exception {
        List<ChargeItemTotal> rows = sentinel();
        BhtSummeryController c = controller(8L, 7L, rows);
        c.saveProvisionalBill();
        assertRefusedWithNothingDone(c, rows, "saveProvisionalBill");
        c.createTempBill();
        assertRefusedWithNothingDone(c, rows, "createTempBill");
        c.settleOriginalBill();
        assertRefusedWithNothingDone(c, rows, "settleOriginalBill");
        c.saveInterimDiscount();
        assertRefusedWithNothingDone(c, rows, "saveInterimDiscount");
        assertEquals(null, c.toSettle());
        assertRefusedWithNothingDone(c, rows, "toSettle");
        assertEquals(null, c.toPrintItrim());
        assertRefusedWithNothingDone(c, rows, "toPrintItrim");
    }

    @Test
    void settleRefusedWhenThePageDidNotPostAnAdmission() throws Exception {
        List<ChargeItemTotal> rows = sentinel();
        BhtSummeryController c = controller(null, 7L, rows);
        c.settle();
        assertRefusedWithNothingDone(c, rows, "settle");
    }

    @Test
    void settleRefusedWhenRowsWereBuiltForAnotherAdmission() throws Exception {
        List<ChargeItemTotal> rows = sentinel();
        BhtSummeryController c = controller(7L, 6L, rows);
        c.settle();
        assertRefusedWithNothingDone(c, rows, "settle");
        c.saveProvisionalBill();
        assertRefusedWithNothingDone(c, rows, "saveProvisionalBill");
    }

    @Test
    void switchingTheAdmissionKeepsTheOldRowsMarkedForTheOldAdmission() throws Exception {
        List<ChargeItemTotal> rows = sentinel();
        BhtSummeryController c = controller(7L, 7L, rows);
        assertFalse(c.refuseWhenPageAdmissionDiffers(), "same admission passes");
        c.setPatientEncounter(encounter(9L));
        c.setPageEncounterId(9L);
        assertTrue(c.refuseWhenPageAdmissionDiffers(), "rows of admission 7 are not used for admission 9");
    }

    @Test
    void matchingPageAndRowsPassTheGuard() throws Exception {
        BhtSummeryController c = controller(7L, 7L, sentinel());
        assertFalse(c.refuseWhenPageAdmissionDiffers());
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void profileNavigationSetsTheAdmissionFromThePassedId() throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(7L));
        List<ChargeItemTotal> rows = sentinel();
        c.setChargeItemTotals(rows);
        inject(c, "patientEncounterFacade", new PatientEncounterFacade() {
            @Override
            public PatientEncounter findWithoutCache(Object id) {
                return encounter((Long) id);
            }
        });
        faces.requestParameters.put("admissionId", "9");
        try {
            c.navigateToIntrimBillFromPatientProfile();
        } catch (RuntimeException expectedWithoutDatabase) {
            // The rebuild reaches a service this unit test does not provide.
        }
        assertEquals(Long.valueOf(9L), c.getPatientEncounter().getId(), "the clicked admission, not the bean's");
        assertNotSame(rows, c.chargeItemTotalsForTest(), "rows of the other admission are dropped");
    }

    @Test
    void estimateNavigationSetsTheAdmissionFromThePassedId() throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(7L));
        inject(c, "patientEncounterFacade", new PatientEncounterFacade() {
            @Override
            public PatientEncounter findWithoutCache(Object id) {
                return encounter((Long) id);
            }
        });
        try {
            c.navigateToIntrimBillEstimate(9L);
        } catch (RuntimeException expectedWithoutDatabase) {
            // The rebuild reaches a service this unit test does not provide.
        }
        assertEquals(Long.valueOf(9L), c.getPatientEncounter().getId());
    }

    @Test
    void discountListenerRefusesWhenAFallbackRowWasEdited() {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(7L));
        List<ChargeItemTotal> rows = new ArrayList<>();
        rows.add(new ChargeItemTotal());
        c.setChargeItemTotals(rows);
        c.publishTotals();
        c.publishedRowsForTest().get(0).setAdjustedTotal(50.0);

        c.changeDiscountListener(new ChargeItemTotal());

        assertEquals(1, faces.messages.size(), "the discount listener refuses");
        assertTrue(faces.messages.get(0).contains("recalculated in another tab"));
        assertFalse(c.refuseEditedFallbackRows(), "and clears the flag");
    }
}
