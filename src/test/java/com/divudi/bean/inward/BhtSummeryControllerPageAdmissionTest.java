package com.divudi.bean.inward;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.dataStructure.ChargeItemTotal;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.bean.common.SessionController;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.LinkedHashSet;
import javax.faces.context.PartialViewContext;
import javax.faces.context.PartialResponseWriter;
import javax.faces.event.PhaseId;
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
        BhtSummeryController c = new CountingController();
        c.setPatientEncounter(encounter(7L));
        c.setChargeItemTotals(rows);
        c.setPageEncounterId(pageId);
        inject(c, "builtForEncounterId", builtFor);
        return c;
    }

    /** Counts the rebuilds a refusal asks for; the real rebuild needs services a unit test has none of. */
    private static class CountingController extends BhtSummeryController {

        int rebuilds;

        @Override
        void rebuildForCurrentAdmission() {
            rebuilds++;
        }
    }

    private static int rebuilds(BhtSummeryController c) {
        return ((CountingController) c).rebuilds;
    }

    private List<ChargeItemTotal> sentinel() {
        List<ChargeItemTotal> rows = new ArrayList<>();
        rows.add(new ChargeItemTotal());
        return rows;
    }

    private void assertRefusedWithNothingDone(BhtSummeryController c, List<ChargeItemTotal> rows, String what) {
        assertEquals(1, faces.messages.size(), what + " is refused");
        assertTrue(faces.messages.get(0).contains("Another tab opened a different admission. Open this admission again from the admission list."), what);
        assertSame(rows, c.chargeItemTotalsForTest(), what + " saved and changed nothing");
        assertEquals(1, rebuilds(c), what + " drops the typed values and rebuilds the rows once");
        ((CountingController) c).rebuilds = 0;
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

        c.setPageEncounterId(7L);
        c.changeDiscountListener(new ChargeItemTotal());

        assertEquals(1, faces.messages.size(), "the discount listener refuses");
        assertTrue(faces.messages.get(0).contains("recalculated in another tab"));
        assertFalse(c.refuseEditedFallbackRows(), "and clears the flag");
    }

    // ---- Process Validations check (the stale post never reaches Update Model) ----

    @Test
    void staleOrMissingPostIsRecognisedAndAMatchPasses() throws Exception {
        BhtSummeryController c = controller(7L, 7L, sentinel());
        assertFalse(c.pageAdmissionPostIsStale("7"), "same admission passes");
        assertFalse(c.pageAdmissionPostIsStale(" 7 "), "same admission passes");
        assertTrue(c.pageAdmissionPostIsStale("8"), "another admission fails");
        assertTrue(c.pageAdmissionPostIsStale(null), "a missing field fails");
        assertTrue(c.pageAdmissionPostIsStale("abc"), "an unreadable value fails");
        assertFalse(c.pageAdmissionPostIsStale(""), "the selection page shows no admission");
        BhtSummeryController none = new BhtSummeryController();
        assertFalse(none.pageAdmissionPostIsStale("8"), "a bean without an admission has nothing to protect");
    }

    @Test
    void staleValidationFailsTheWholeRequestAndTheTypedValuesAreNeverApplied() throws Exception {
        List<ChargeItemTotal> rows = sentinel();
        BhtSummeryController c = controller(null, 7L, rows);
        c.setBillLevelDiscount(5.0);
        c.setDiscountComment("kept");
        ChargeItemTotal row = rows.get(0);
        row.setChargeTypeDiscount(2.0);

        // Process Validations of a post from a tab that shows admission 8; the bean holds 7.
        assertTrue(c.pageAdmissionPostIsStale("8"));
        c.refuseStalePost(faces);

        assertTrue(faces.validationFailed, "validation of the whole request fails");
        assertEquals(1, faces.messages.size());
        assertTrue(faces.messages.get(0).contains("Another tab opened a different admission."));
        // The lifecycle skips Update Model and Invoke Application on a failed validation.
        if (!faces.validationFailed) {
            c.setBillLevelDiscount(99.0);
            c.setDiscountComment("typed in the other tab");
            row.setChargeTypeDiscount(99.0);
            c.settle();
        }
        assertEquals(5.0, c.getBillLevelDiscount(), 0.0001);
        assertEquals("kept", c.getDiscountComment());
        assertEquals(2.0, row.getChargeTypeDiscount(), 0.0001);
        assertEquals(0, rebuilds(c), "nothing is rebuilt before the render step");

        c.finishRefusedPost();
        assertEquals(0, rebuilds(c), "the render step of a refused post rebuilds and saves nothing");
        c.finishRefusedPost();
        assertEquals(0, rebuilds(c), "also on a second call");
    }

    @Test
    void matchingValidationDoesNotFailTheRequest() throws Exception {
        BhtSummeryController c = controller(7L, 7L, sentinel());
        assertFalse(c.pageAdmissionPostIsStale("7"));
        c.finishRefusedPost();
        assertFalse(faces.validationFailed);
        assertEquals(0, rebuilds(c));
        assertTrue(faces.messages.isEmpty());
    }

    // ---- Ajax listeners refuse a stale post and change no row ----

    @Test
    void everyAjaxListenerRefusesAStalePostAndChangesNoRow() throws Exception {
        List<ChargeItemTotal> rows = sentinel();
        BhtSummeryController c = controller(8L, 7L, rows);
        c.setBillLevelDiscount(5.0);
        c.setBillLevelDiscountPercent(3.0);
        c.setDiscountComment("kept");
        ChargeItemTotal row = rows.get(0);
        row.setChargeTypeDiscount(2.0);
        com.divudi.core.entity.inward.PatientRoom room = new com.divudi.core.entity.inward.PatientRoom();
        room.setDiscountRoomCharge(4.0);

        c.changeDiscountListener(row);
        assertRefusedWithNothingDone(c, rows, "changeDiscountListener");
        c.changeDiscountListenerPatientRoomRoomCharge(room);
        assertRefusedWithNothingDone(c, rows, "room charge listener");
        c.changeDiscountListenerPatientRoomMaintain(room);
        assertRefusedWithNothingDone(c, rows, "maintain listener");
        c.changeDiscountListenerPatientRoomLinen(room);
        assertRefusedWithNothingDone(c, rows, "linen listener");
        c.changeDiscountListenerPatientRoomMedicalCare(room);
        assertRefusedWithNothingDone(c, rows, "medical care listener");
        c.changeDiscountListenerPatientRoomAdministration(room);
        assertRefusedWithNothingDone(c, rows, "administration listener");
        c.changeDiscountListenerPatientRoomNursing(room);
        assertRefusedWithNothingDone(c, rows, "nursing listener");
        c.changeDiscountListenerPatientRoomMo(room);
        assertRefusedWithNothingDone(c, rows, "mo listener");
        c.listnerDiscountPercentChanged();
        assertRefusedWithNothingDone(c, rows, "discount percent listener");
        c.listnerDiscountAmountTyped();
        assertRefusedWithNothingDone(c, rows, "discount amount listener");
        c.updateTotal();
        assertRefusedWithNothingDone(c, rows, "updateTotal");
        c.changeIsMade();
        assertRefusedWithNothingDone(c, rows, "changeIsMade");
        c.recalculatePatientPortion();
        assertRefusedWithNothingDone(c, rows, "recalculatePatientPortion");
        c.addNewCreditCompany();
        assertRefusedWithNothingDone(c, rows, "addNewCreditCompany");
        c.onGroupedProfessionalFeeReorder(null);
        assertRefusedWithNothingDone(c, rows, "fee reorder");

        assertEquals(5.0, c.getBillLevelDiscount(), 0.0001);
        assertEquals(3.0, c.getBillLevelDiscountPercent(), 0.0001);
        assertEquals("kept", c.getDiscountComment());
        assertEquals(2.0, row.getChargeTypeDiscount(), 0.0001);
        assertEquals(4.0, room.getDiscountRoomCharge(), 0.0001);
        assertFalse(c.isChanged(), "changeIsMade did not mark the page as changed");
    }

    // ---- The address names the admission the page shows ----

    /** Records the rebuilds a GET asks for; the real rebuild needs services a unit test has none of. */
    private static class OpeningController extends BhtSummeryController {

        int tables;
        int estimatedTables;

        @Override
        public void createTables() {
            tables++;
        }

        @Override
        public void createTablesWithEstimatedProfessionalFees() {
            estimatedTables++;
        }
    }

    private static OpeningController openingController(int[] lookups) throws Exception {
        OpeningController c = new OpeningController();
        c.setPatientEncounter(encounter(7L));
        inject(c, "sessionController", new SessionController());
        inject(c, "patientEncounterFacade", new PatientEncounterFacade() {
            @Override
            public PatientEncounter findWithoutCache(Object id) {
                lookups[0]++;
                return encounter((Long) id);
            }
        });
        return c;
    }

    @Test
    void firstLoadWithAnotherAdmissionIdLoadsAndRebuildsThatAdmission() throws Exception {
        int[] lookups = new int[1];
        OpeningController c = openingController(lookups);
        List<ChargeItemTotal> rows = sentinel();
        c.setChargeItemTotals(rows);
        faces.requestParameters.put("admissionId", "9");

        c.openRequestedAdmissionForInterim();

        assertEquals(Long.valueOf(9L), c.getPatientEncounter().getId(), "the address wins over the bean");
        assertNotSame(rows, c.chargeItemTotalsForTest(), "rows of the other admission are dropped");
        assertEquals(1, c.tables);
        assertEquals(0, c.estimatedTables);
    }

    @Test
    void estimateFirstLoadRebuildsTheEstimate() throws Exception {
        OpeningController c = openingController(new int[1]);
        faces.requestParameters.put("admissionId", "9");

        c.openRequestedAdmissionForEstimate();

        assertEquals(Long.valueOf(9L), c.getPatientEncounter().getId());
        assertEquals(1, c.estimatedTables);
        assertEquals(0, c.tables);
    }

    @Test
    void firstLoadWithoutAdmissionIdOrWithTheSameIdKeepsTheBean() throws Exception {
        int[] lookups = new int[1];
        OpeningController c = openingController(lookups);
        List<ChargeItemTotal> rows = sentinel();
        c.setChargeItemTotals(rows);

        c.openRequestedAdmissionForInterim();
        faces.requestParameters.put("admissionId", "7");
        c.openRequestedAdmissionForInterim();
        faces.requestParameters.put("admissionId", "9");
        faces.postback = true;
        c.openRequestedAdmissionForInterim();

        assertEquals(Long.valueOf(7L), c.getPatientEncounter().getId());
        assertSame(rows, c.chargeItemTotalsForTest());
        assertEquals(0, lookups[0], "nothing is read");
        assertEquals(0, c.tables);
    }

    @Test
    void navigationOutcomesCarryTheAdmissionId() throws Exception {
        OpeningController c = openingController(new int[1]);
        assertEquals("/inward/inward_bill_intrim?faces-redirect=true&admissionId=9",
                c.navigateToIntrimBillFromPatientProfile(9L));
        assertEquals("/inward/inward_bill_intrim_estimate?faces-redirect=true&admissionId=9",
                c.navigateToIntrimBillEstimate(9L));
        assertEquals("inward_bill_final?faces-redirect=true&admissionId=9",
                c.withAdmissionId("inward_bill_final?faces-redirect=true"));
        assertEquals("/inward/inward_bill_intrim?faces-redirect=true",
                new BhtSummeryController().withAdmissionId("/inward/inward_bill_intrim?faces-redirect=true"),
                "no admission, no id");
    }

    // ---- A refused ajax request shows one message and repaints nothing else ----

    private static class AjaxContext extends PartialViewContext {

        boolean renderAll = true;
        final Collection<String> renderIds = new LinkedHashSet<>();

        @Override
        public boolean isAjaxRequest() {
            return true;
        }

        @Override
        public boolean isPartialRequest() {
            return true;
        }

        @Override
        public boolean isExecuteAll() {
            return false;
        }

        @Override
        public boolean isRenderAll() {
            return renderAll;
        }

        @Override
        public void setRenderAll(boolean renderAll) {
            this.renderAll = renderAll;
        }

        @Override
        public void setPartialRequest(boolean isPartialRequest) {
        }

        @Override
        public Collection<String> getRenderIds() {
            return renderIds;
        }

        @Override
        public Collection<String> getExecuteIds() {
            return new LinkedHashSet<>();
        }

        @Override
        public javax.faces.context.PartialResponseWriter getPartialResponseWriter() {
            return null;
        }

        @Override
        public void processPartial(PhaseId phaseId) {
        }

        @Override
        public List<String> getEvalScripts() {
            return new ArrayList<>();
        }

        @Override
        public void release() {
        }
    }

    @Test
    void refusedAjaxPostShowsOneMessageAndRepaintsOnlyTheMessageComponent() throws Exception {
        AjaxContext ajax = new AjaxContext();
        ajax.renderIds.add("pageForm:totals");
        ajax.renderIds.add("pageForm:header");
        faces.partialViewContext = ajax;
        BhtSummeryController c = controller(null, 7L, sentinel());

        c.refuseStalePost(faces);

        assertEquals(1, faces.messages.size(), "the message is added once");
        assertFalse(ajax.renderAll, "update=@all is cancelled");
        assertEquals(1, ajax.renderIds.size());
        assertTrue(ajax.renderIds.contains("growl"), "only the message component is rendered; the old panels stay");
        assertTrue(c.isRefusedRequest(), "the page hides its second message component");
    }

    @Test
    void refusedAjaxActionGuardRepaintsOnlyTheMessageComponent() throws Exception {
        AjaxContext ajax = new AjaxContext();
        ajax.renderIds.add("pageForm:totals");
        faces.partialViewContext = ajax;
        List<ChargeItemTotal> rows = sentinel();
        BhtSummeryController c = controller(8L, 7L, rows);

        c.createTempBill();

        assertEquals(1, faces.messages.size());
        assertTrue(ajax.renderIds.contains("growl") && ajax.renderIds.size() == 1);
        assertTrue(c.isRefusedRequest());
    }

    @Test
    void acceptedRequestKeepsItsPanelsAndShowsNoRefusal() throws Exception {
        AjaxContext ajax = new AjaxContext();
        ajax.renderIds.add("pageForm:totals");
        faces.partialViewContext = ajax;
        BhtSummeryController c = controller(7L, 7L, sentinel());

        assertFalse(c.refuseWhenPageAdmissionDiffers());

        assertTrue(ajax.renderAll);
        assertTrue(ajax.renderIds.contains("pageForm:totals"));
        assertFalse(c.isRefusedRequest());
    }
}
