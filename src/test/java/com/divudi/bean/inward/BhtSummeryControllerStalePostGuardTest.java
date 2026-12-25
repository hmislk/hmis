package com.divudi.bean.inward;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.inward.PatientRoom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A refused post stops the request before any value is applied or action runs (#27191).
 * No facade or service is set: an action that reaches a write throws.
 */
class BhtSummeryControllerStalePostGuardTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();

    @BeforeEach
    void install() {
        faces.install();
    }

    @AfterEach
    void uninstall() {
        faces.uninstall();
    }

    private static class CountingController extends BhtSummeryController {

        int rebuilds;

        @Override
        String currentViewId(javax.faces.context.FacesContext fc) {
            return "/inward/inward_bill_intrim.xhtml";
        }

        @Override
        void rebuildForCurrentAdmission() {
            rebuilds++;
        }
    }

    private static CountingController controller(Long pageId) {
        CountingController c = new CountingController();
        PatientEncounter pe = new PatientEncounter();
        pe.setId(7L);
        c.setPatientEncounter(pe);
        c.setPageEncounterId(pageId);
        return c;
    }

    @Test
    void refuseStalePostSkipsUpdateModelAndInvokeApplication() {
        CountingController c = controller(7L);
        c.refuseStalePost(faces);
        assertTrue(faces.renderResponseCalled, "render response is requested");
        assertTrue(faces.validationFailed);
        assertTrue(BhtSummeryController.stalePostWasRefused());
        assertEquals(1, faces.messages.size());
    }

    @Test
    void postValidateOfAStalePostRequestsRenderResponse() {
        CountingController c = controller(7L);
        faces.requestParameters.put("pageForm:pageAdmissionId", "8");
        c.validatePostedPageAdmission(faces, "pageForm:pageAdmissionId");
        assertTrue(faces.renderResponseCalled);
        assertTrue(BhtSummeryController.stalePostWasRefused());
    }

    @Test
    void postValidateOfTheSameAdmissionLetsTheRequestRun() {
        CountingController c = controller(7L);
        faces.requestParameters.put("pageForm:pageAdmissionId", "7");
        c.validatePostedPageAdmission(faces, "pageForm:pageAdmissionId");
        assertFalse(faces.renderResponseCalled);
        assertFalse(BhtSummeryController.stalePostWasRefused());
    }

    @Test
    void everyActionOfTheThreePagesReturnsAtOnceOnARefusedRequest() throws Exception {
        CountingController c = controller(7L);
        c.refuseStalePost(faces);
        faces.messages.clear();
        c.discharge();
        c.dischargeCancel();
        c.addVat();
        c.updatePatientItem(null);
        c.stopTimedService(null);
        c.deleteTimedService(null);
        c.markTimedServiceAsChecked(null);
        c.markTimedServiceAsUnChecked(null);
        c.updatePatientRoom(null);
        c.updatePatientRoomFromEstimate(null);
        c.processFinalBill();
        c.prepareNewCreditCompany();
        c.prepareNewBill();
        c.viewDoctorFeeBreakdown(null);
        c.saveIssueComment(null);
        c.createTables();
        c.createTablesWithEstimatedProfessionalFees();
        c.clear();
        c.settle();
        c.settleOriginalBill();
        c.createTempBill();
        c.saveProvisionalBill();
        c.saveInterimDiscount();
        c.changeGroupedAdjustedValue(null);
        c.changeFeeAdjustedInBreakdown(null);
        c.changeAdjustedValueRoomCharge(null);
        c.changeAdjustedValueLinen(null);
        c.changeAdjustedValueMedicalCare(null);
        c.changeAdjustedValueAdministration(null);
        c.changeAdjustedValueNursing(null);
        c.changeAdjustedValueMo(null);
        c.changeAdjustedValueMaintain(null);
        c.changeDiscountListener(null);
        c.changeDiscountListenerPatientRoomRoomCharge(null);
        c.changeIsMade();
        c.updateTotal();
        c.listnerDiscountAmountTyped();
        c.listnerDiscountPercentChanged();
        c.recalculatePatientPortion();
        c.addNewCreditCompany();
        assertEquals("", c.createIntrimBillTable());
        assertEquals("", c.navigateToCollectPayment());
        assertEquals("", c.navigateToPatientRoomDetails());
        assertEquals("", c.navigateToInpatientProfile());
        assertEquals(null, c.toSettle());
        assertEquals(null, c.toPrintItrim());
        assertEquals(0, c.rebuilds, "nothing is rebuilt or saved by a refused request");
        assertTrue(faces.messages.isEmpty(), "the message of the refusal is shown once");
    }

    @Test
    void otherBeansOfThePagesReturnAtOnceOnARefusedRequest() {
        controller(7L).refuseStalePost(faces);
        new RoomChangeController().dischargeWithCurrentTime(new PatientRoom());
        new RoomChangeController().dischargeCancel(new PatientRoom());
        new InwardTimedItemController().removePatientItem(null);
        new PatientRoomController().edit(new PatientRoom());
    }

    @Test
    void roomUpdateWithoutPostedAdmissionIsRefusedNow() {
        // The room details page posts the page admission id; a request without it is refused.
        CountingController c = controller(null);
        c.updatePatientRoom(new PatientRoom());
        assertEquals(1, faces.messages.size());
        faces.messages.clear();
        c.checkBeforeUpdatePatientRoom(new PatientRoom());
        assertEquals(1, faces.messages.size());
    }

    @Test
    void roomUpdateFromEstimateRefusesWhenThePageAdmissionDiffers() {
        CountingController c = controller(8L);
        c.updatePatientRoomFromEstimate(new PatientRoom());
        assertEquals(1, faces.messages.size());
        assertEquals(1, c.rebuilds);
    }

    @Test
    void roomUpdateFromEstimateRefusesWhenThePageDidNotPostAnAdmission() {
        CountingController c = controller(null);
        c.updatePatientRoomFromEstimate(new PatientRoom());
        assertEquals(1, faces.messages.size());
        assertEquals(1, c.rebuilds);
    }

    @Test
    void dischargeRefusesWhenThePageAdmissionDiffers() {
        CountingController c = controller(8L);
        c.discharge();
        assertEquals(1, faces.messages.size());
        assertEquals(1, c.rebuilds);
        faces.messages.clear();
        c.dischargeCancel();
        assertEquals(1, faces.messages.size());
        assertEquals(2, c.rebuilds);
    }

    @Test
    void dischargeRefusesWhenThePageDidNotPostAnAdmission() {
        CountingController c = controller(null);
        c.discharge();
        c.dischargeCancel();
        assertEquals(2, faces.messages.size());
        assertEquals(2, c.rebuilds);
    }

    @Test
    void immediateNavigationRefusedWhenThePostedAdmissionDiffers() {
        CountingController c = controller(null);
        faces.requestParameters.put("pageForm:pageAdmissionId", "8");
        assertEquals("", c.navigateToInpatientProfile());
        assertEquals(1, faces.messages.size());
    }

    private CountingController getRequest(String requestedId, String attempt) {
        CountingController c = controller(null);
        faces.postback = false;
        if (requestedId != null) {
            faces.requestParameters.put("admissionId", requestedId);
        }
        if (attempt != null) {
            faces.requestParameters.put("attempt", attempt);
        }
        return c;
    }

    @Test
    void getRecheckDoesNothingWhenTheBeanHoldsTheRequestedAdmission() {
        CountingController c = getRequest("7", null);
        c.recheckRequestedAdmission();
        assertTrue(faces.redirects.isEmpty());
        assertFalse(c.isPageRenderBlocked());
    }

    @Test
    void getRecheckRedirectsOnceWithTheLoopGuard() {
        CountingController c = getRequest("8", null);
        c.recheckRequestedAdmission();
        assertEquals(1, faces.redirects.size());
        assertEquals("/app/faces/inward/inward_bill_intrim.xhtml?admissionId=8&attempt=1", faces.redirects.get(0));
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void getRecheckShowsTheMessageOnTheSecondAttemptAndBlocksTheMoneyPanels() {
        CountingController c = getRequest("8", "1");
        c.recheckRequestedAdmission();
        assertTrue(faces.redirects.isEmpty(), "no second redirect");
        assertEquals(1, faces.messages.size());
        assertEquals("This admission is open in another tab of this login. Open it again.", faces.messages.get(0));
        assertTrue(c.isPageRenderBlocked());
        assertEquals(1, faces.messages.size(), "the message is shown once");
    }

    @Test
    void pageIsBlockedWhenTheBeanChangesAfterTheRecheck() {
        CountingController c = getRequest("7", null);
        c.recheckRequestedAdmission();
        assertFalse(c.isPageRenderBlocked());
        PatientEncounter other = new PatientEncounter();
        other.setId(9L);
        c.setPatientEncounter(other);
        assertTrue(c.isPageRenderBlocked());
    }

    @Test
    void aPostIsNeverBlockedByTheAddressCheck() {
        CountingController c = getRequest("8", null);
        faces.postback = true;
        c.recheckRequestedAdmission();
        assertTrue(faces.redirects.isEmpty());
        assertFalse(c.isPageRenderBlocked());
    }

    @Test
    void refusedNormalPostDrawsABlockedPageWithNoAdmissionOrMoney() {
        CountingController c = controller(7L);
        faces.postback = true;
        c.refuseStalePost(faces);
        c.finishRefusedPost();

        BhtSummeryController.PageView view = c.getView();
        assertTrue(view.isBlocked(), "the page is blocked");
        assertTrue(c.isPageRenderBlocked());
        assertNull(view.getPatientEncounter(), "no admission is drawn");
        assertNull(view.getPageEncounterId(), "no page admission id of another admission");
        assertNull(c.getRenderedPageEncounterId());
        assertTrue(view.getChargeItemTotals().isEmpty());
        assertTrue(view.getPatientRooms().isEmpty());
        assertEquals(0.0, view.getGrantTotal(), 0.0);
        assertEquals(0.0, view.getDue(), 0.0);
        assertFalse(c.getBlockedPageMessage().isEmpty(), "a message stays on the page");
    }

    @Test
    void refusedNormalPostDoesNotRebuildOrSaveAnything() {
        CountingController c = controller(7L);
        faces.postback = true;
        c.refuseStalePost(faces);
        c.finishRefusedPost();
        assertEquals(0, c.rebuilds, "a refused post writes nothing: no rebuild");
        assertTrue(c.getView().isBlocked());
    }

    private static void injectRoomChange(RoomChangeController rc, BhtSummeryController bht) {
        rc.bhtSummeryController = bht;
    }

    /** Tab 1 shows room details of admission 8; tab 2 made the bean hold admission 7. */
    @Test
    void roomDetailsActionsOfAStalePageWriteNothing() {
        CountingController c = controller(8L);
        PatientRoom room = new PatientRoom();
        // No facade is set: any action that passes its guard throws on a write.
        c.checkBeforeUpdatePatientRoom(room);
        assertEquals(1, faces.messages.size(), "refused with the message");
        faces.messages.clear();
        c.updatePatientRoom(room);
        c.confirmUpdatePatientRoomWithOverlap();
        c.updateChargesForRoom(room);
        faces.messages.clear();
        RoomChangeController rc = new RoomChangeController();
        injectRoomChange(rc, c);
        rc.dischargeWithCurrentTime(room);
        rc.dischargeCancel(room);
        rc.removeRoom(room);
        assertEquals("", rc.navigateToRoomDischargeReceipt(room));
        assertNull(rc.getRoomForReceipt(), "the receipt page is not opened for a stale page");
        assertFalse(faces.messages.isEmpty(), "each refusal says why");
    }

    @Test
    void roomDetailsActionsRunWhenThePageMatchesTheAdmission() {
        CountingController c = controller(7L);
        PatientRoom room = new PatientRoom();
        assertFalse(c.refuseStaleRequest());
        RoomChangeController rc = new RoomChangeController();
        injectRoomChange(rc, c);
        assertEquals("/inward/inward_room_discharge_receipt?faces-redirect=true", rc.navigateToRoomDischargeReceipt(room));
    }

    @Test
    void roomDetailsActionsOfARefusedPostWriteNothing() {
        CountingController c = controller(7L);
        c.refuseStalePost(faces);
        faces.messages.clear();
        PatientRoom room = new PatientRoom();
        c.checkBeforeUpdatePatientRoom(room);
        c.updatePatientRoom(room);
        c.confirmUpdatePatientRoomWithOverlap();
        c.updateChargesForRoom(room);
        RoomChangeController rc = new RoomChangeController();
        injectRoomChange(rc, c);
        rc.removeRoom(room);
        assertEquals(0, c.rebuilds);
    }

    @Test
    void refusedAjaxPostKeepsThePageUnblocked() {
        CountingController c = controller(7L);
        faces.postback = true;
        faces.partialViewContext = new javax.faces.context.PartialViewContext() {
            private final java.util.List<String> ids = new java.util.ArrayList<>();
            public java.util.Collection<String> getExecuteIds() { return new java.util.ArrayList<>(); }
            public java.util.Collection<String> getRenderIds() { return ids; }
            public javax.faces.context.PartialResponseWriter getPartialResponseWriter() { return null; }
            public java.util.List<String> getEvalScripts() { return new java.util.ArrayList<>(); }
            public boolean isAjaxRequest() { return true; }
            public boolean isPartialRequest() { return true; }
            public boolean isExecuteAll() { return false; }
            public boolean isRenderAll() { return false; }
            public void setRenderAll(boolean renderAll) { }
            public void setPartialRequest(boolean isPartialRequest) { }
            public void processPartial(javax.faces.event.PhaseId phaseId) { }
            public void release() { }
        };
        c.refuseStalePost(faces);
        c.finishRefusedPost();
        assertFalse(c.getView().isBlocked(), "an ajax refusal renders only the growl");
        assertEquals(0, c.rebuilds, "an ajax refusal rebuilds and saves nothing either");
    }
}
