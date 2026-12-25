/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.inward;

import com.divudi.bean.common.NotificationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.entity.Institution;

import com.divudi.core.data.inward.AdmissionTypeEnum;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Consultant;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.inward.GuardianRoom;
import com.divudi.core.entity.inward.TheatreRoom;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.inward.PatientRoom;
import com.divudi.core.entity.inward.RoomFacilityCharge;
import com.divudi.core.facade.AdmissionFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientRoomFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.facade.RoomFacade;
import com.divudi.core.facade.RoomFacilityChargeFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.AuditService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.Temporal;
import javax.persistence.TemporalType;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class RoomChangeController implements Serializable {

    private static final long serialVersionUID = 1L;
    @Inject
    SessionController sessionController;
    @Inject
    WebUserController webUserController;
    @Inject
    private RoomFacilityChargeController roomFacilityChargeController;
    @Inject
    BhtSummeryController bhtSummeryController;
    @Inject
    AdmissionController admissionController;
    @Inject
    NotificationController notificationController;
    @Inject
    private InwardBeanController inwardBean;
    @EJB
    private AuditService auditService;
    @EJB
    private AdmissionFacade ejbFacade;
    @EJB
    private PatientEncounterFacade patientEncounterFacade;
    @EJB
    private com.divudi.service.AdmissionFinalBillCheck admissionFinalBillCheck;
    @EJB
    private PersonFacade personFacade;
    @EJB
    private PatientFacade patientFacade;
    @EJB
    private PatientRoomFacade patientRoomFacade;
    @EJB
    private RoomFacade roomFacade;
    @EJB
    private RoomFacilityChargeFacade roomFacilityChargeFacade;

    private List<PatientRoom> patientRoom;
    private PatientRoom currentPatientRoom;
    private PatientRoom roomForReceipt;
    List<Admission> selectedItems;
    private Admission current;
    /**
     * Staging field for the Admit Room "Patient Selection" step
     * (admit_room.xhtml). The autocomplete there binds to this field, not
     * {@link #current} directly, so that selecting a patient does not flip
     * {@code current} — and therefore does not flip the {@code rendered}
     * condition on the surrounding panel — mid-lifecycle. If it bound to
     * {@code current} directly, an earlier ajax event (itemSelect) would
     * already leave {@code current} non-null by the time the "Continue"
     * button's own full postback runs, so JSF would evaluate the panel
     * (and the Continue button inside it) as not rendered for that
     * request and silently skip invoking its action. See #22911.
     */
    private Admission selectedAdmission;
    private List<Admission> items = null;
    private Institution institution;
    private List<Patient> patientList;
    String selectText = "";
    private RoomFacilityCharge newRoomFacilityCharge;
    @Temporal(TemporalType.TIMESTAMP)
    private Date changeAt;
    private double addLinenCharge = 0.0;

    // NEW FIELDS FOR CONSULTANT SELECTION
    private Consultant newConsultant;
    private Consultant newPrimeConsultant;

    public Consultant getNewConsultant() {
        return newConsultant;
    }

    public void setNewConsultant(Consultant newConsultant) {
        this.newConsultant = newConsultant;
    }

    public Consultant getNewPrimeConsultant() {
        return newPrimeConsultant;
    }

    public void setNewPrimeConsultant(Consultant newPrimeConsultant) {
        this.newPrimeConsultant = newPrimeConsultant;
    }

    public List<Admission> completePatientByInstitution(String query) {
        return admissionController.completePatientNotFinalizedByInstitution(query, getInstitution());
    }

    public List<Admission> completePatientFromWaitingRoomByInstitution(String query) {
        return admissionController.completePatientFromWaitingRoomByInstitution(query, getInstitution());
    }

    public void onInstitutionChange() {
        recreate();
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

// Helper method to save consultant information
    private void saveConsultantInfo(PatientRoom patientRoom) {
        boolean hasConsultant = false;

        if (newConsultant != null || newPrimeConsultant != null) {
            StringBuilder consultantInfo = new StringBuilder();

            if (newConsultant != null && newConsultant.getPerson() != null) {
                consultantInfo.append("Consultant:")
                        .append(newConsultant.getId())
                        .append(":")
                        .append(newConsultant.getPerson().getName())
                        .append(";");
                hasConsultant = true;
            }

            if (newPrimeConsultant != null && newPrimeConsultant.getPerson() != null) {
                consultantInfo.append("PrimeConsultant:")
                        .append(newPrimeConsultant.getId())
                        .append(":")
                        .append(newPrimeConsultant.getPerson().getName())
                        .append(";");
                hasConsultant = true;
            }

            String currentDesc = patientRoom.getDescription();
            if (currentDesc == null) {
                currentDesc = "";
            }

            if (!currentDesc.isEmpty() && !currentDesc.endsWith("|")) {
                currentDesc += "|";
            }

            patientRoom.setDescription(currentDesc + consultantInfo.toString());
            getPatientRoomFacade().edit(patientRoom);

            // ADD SUCCESS MESSAGE
            if (hasConsultant) {
                StringBuilder msg = new StringBuilder("Consultant information saved");
                if (newConsultant != null) {
                    msg.append(" - Consultant: ").append(newConsultant.getPerson().getNameWithTitle());
                }
                if (newPrimeConsultant != null) {
                    msg.append(" - Prime Consultant: ").append(newPrimeConsultant.getPerson().getNameWithTitle());
                }
                JsfUtil.addSuccessMessage(msg.toString());
            }
        }
    }

    /**
     * Refuses a step that adds room charges when the latest database state of
     * the admission is discharged or has a saved final bill (issue #26407).
     * After a refusal the page loads the fresh admission.
     */
    private boolean refuseNewRoomCharges(Admission admission) {
        return refuseNewRoomCharges(admission, false);
    }

    private boolean refuseNewRoomCharges(Admission admission, boolean guardianRooms) {
        if (!inwardBean.refuseChargesOnLatestState(admission)) {
            return false;
        }
        if (isShownAs(current, admission)) {
            reloadCurrent();
            // The room tables and the Admit Room page's current room come from the same reload.
            if (guardianRooms) {
                createGuardianRoom();
            } else {
                createPatientRoom();
            }
            if (currentPatientRoom != null && current != null && current.getCurrentPatientRoom() != null) {
                setCurrentPatientRoom(current.getCurrentPatientRoom());
            }
        }
        return true;
    }

    private static boolean isShownAs(PatientEncounter shown, PatientEncounter refused) {
        return shown != null && refused != null && shown.getId() != null
                && shown.getId().equals(refused.getId());
    }

    private void reloadCurrent() {
        PatientEncounter fresh = inwardBean.reloadAdmission(current);
        if (fresh instanceof Admission) {
            current = (Admission) fresh;
        }
    }

    /**
     * After a refused room step, loads the admission and its rooms again on the
     * room change pages and on the pages that list rooms from the BHT summary.
     */
    private void reloadAfterRefusal(PatientRoom pR) {
        PatientEncounter own = pR.getPatientEncounter();
        PatientEncounter parent = own.getParentEncounter();
        if (isShownAs(current, own) || isShownAs(current, parent)) {
            reloadCurrent();
            if (pR instanceof GuardianRoom) {
                createGuardianRoom();
            } else {
                createPatientRoom();
            }
        }
        PatientEncounter summary = bhtSummeryController.getPatientEncounter();
        if (isShownAs(summary, own) || isShownAs(summary, parent)) {
            // Read-only: a null room list would make the getter recalculate and save rooms.
            try {
                bhtSummeryController.showAdmissionRoomsReadOnly(inwardBean.reloadAdmission(summary));
            } catch (RuntimeException e) {
                java.util.logging.Logger.getLogger(RoomChangeController.class.getName())
                        .log(java.util.logging.Level.WARNING, "Reload after a refused room step failed", e);
                bhtSummeryController.clearRoomListsKeepAdmission();
            }
        }
    }

    /**
     * Refuses a step that closes, edits or removes a room when the final bill
     * is saved. Closing a room after the patient is discharged stays allowed,
     * because it is part of the discharge flow (issue #26407).
     */
    private boolean refuseRoomStepAfterFinalBill(PatientRoom pR, String step) {
        if (pR == null || pR.getPatientEncounter() == null) {
            return false;
        }
        PatientEncounter encounter = pR.getPatientEncounter();
        if (encounter.getParentEncounter() != null) {
            encounter = encounter.getParentEncounter();
        }
        if (!admissionFinalBillCheck.refuseAfterFinalBill(encounter, step)) {
            return false;
        }
        reloadAfterRefusal(pR);
        return true;
    }

    public void update(PatientRoom pR) {
        if (pR == null || pR.getRoomFacilityCharge() == null) {
            return;
        }
        if (refuseRoomStepAfterFinalBill(pR, "change the room charges")) {
            return;
        }

        pR.setCurrentAdministrationCharge(pR.getRoomFacilityCharge().getAdminstrationCharge());
        pR.setCurrentLinenCharge(pR.getRoomFacilityCharge().getLinenCharge());
        pR.setCurrentMaintananceCharge(pR.getRoomFacilityCharge().getMaintananceCharge());
        pR.setCurrentMedicalCareCharge(pR.getRoomFacilityCharge().getMedicalCareCharge());
        pR.setCurrentMoCharge(pR.getRoomFacilityCharge().getMoCharge());
        pR.setCurrentNursingCharge(pR.getRoomFacilityCharge().getNursingCharge());
        pR.setCurrentRoomCharge(pR.getRoomFacilityCharge().getRoomCharge());

        getPatientRoomFacade().edit(pR);
    }

    public String navigateToAdmitRoomFromMenu() {
        setCurrent(null);
        setSelectedAdmission(null);
        setCurrentPatientRoom(null);
        institution = sessionController.getInstitution();
        return "/inward/admit_room?faces-redirect=true";
    }

    public void selectRoomForAdmit() {
        if (selectedAdmission == null) {
            JsfUtil.addErrorMessage("No Patient Room Detected");
            return;
        }
        current = selectedAdmission;
        if (current.getCurrentPatientRoom() == null) {
            return;
        }
        setCurrentPatientRoom(current.getCurrentPatientRoom());
    }

    public void admitRoom() {
        if (currentPatientRoom == null) {
            JsfUtil.addErrorMessage("No Patient Room Detected");
            return;
        }

        if (getCurrentPatientRoom().getAdmittedAt() == null) {
            JsfUtil.addErrorMessage("Please select room admission time first");
            return;
        }

        if (getCurrentPatientRoom().getPatientEncounter().getDateOfAdmission().after(getCurrentPatientRoom().getAdmittedAt())) {
            JsfUtil.addErrorMessage(" Room admission time cannot be before patient admission time");
            return;
        }

        if (refuseNewRoomCharges(current)) {
            return;
        }

        inwardBean.admitPatientRoom(getCurrentPatientRoom(), getCurrentPatientRoom().getRoomFacilityCharge(), getCurrentPatientRoom().getAdmittedAt(), getSessionController().getWebUser());

        current.setRoomAdmitted(true);
        ejbFacade.edit(current);

        recordRoomAuditEvent(getCurrentPatientRoom(), "Room Admitted", null);
        notificationController.createNotification(getCurrentPatientRoom(), "Admit");

        JsfUtil.addSuccessMessage("Room admitted successfully");

    }

    public void getCurrentTime() {
        if (getCurrentPatientRoom() == null) {
            JsfUtil.addErrorMessage("No Patient Room Detected");
            return;
        }
        getCurrentPatientRoom().setAdmittedAt(new Date());
    }

    public void remove(PatientRoom pR) {
        if (pR == null) {
            JsfUtil.addErrorMessage("No Patient Room Detected");
            return;
        }
        if (refuseRoomStepAfterFinalBill(pR, "remove a room")) {
            return;
        }

        AdmissionTypeEnum admissionTypeEnum = pR.getPatientEncounter().getAdmissionType().getAdmissionTypeEnum();

        if (admissionTypeEnum == AdmissionTypeEnum.Admission
                && pR.getPreviousRoom() == null) {
            JsfUtil.addErrorMessage("To Delete Patient Room There should be Previus room U can ReSet Correct Room Facility and update");
            return;
        }

        if (admissionTypeEnum == AdmissionTypeEnum.Admission
                && pR.getNextRoom() != null && !pR.getNextRoom().isRetired() && pR.getPreviousRoom() != null
                && !pR.getPreviousRoom().isRetired()) {
            JsfUtil.addErrorMessage("You have to Remove Last one First");
            return;
        }

        if (admissionTypeEnum == AdmissionTypeEnum.Admission
                && pR.getNextRoom() != null && !pR.getNextRoom().isRetired()) {
            JsfUtil.addErrorMessage("To Delete Patient Room There next Room Should Be Empty");
            return;
        }

        Map<String, Object> beforeState = roomStateMap(pR);

        pR.setRetirer(getSessionController().getLoggedUser());
        pR.setRetired(true);
        pR.setRetiredAt(new Date());
        getPatientRoomFacade().edit(pR);

        // Repoint the encounter off a retired room so it never keeps referencing one that's
        // neither visible nor discharged. Previously this only ran for Admission-type encounters,
        // which left DayCase encounters with the same dangling-currentPatientRoom bug fixed in
        // removeRoom() (Issue #22955) - reading pR.getPatientEncounter() directly (not getCurrent())
        // also avoids the session-staleness trap noted in BhtSummeryController's discharge guard.
        PatientEncounter encounter = pR.getPatientEncounter();
        if (encounter != null && pR.equals(encounter.getCurrentPatientRoom())) {
            PatientRoom previousRoom = pR.getPreviousRoom();
            if (previousRoom != null && !previousRoom.isRetired()) {
                previousRoom.setDischarged(false);
                previousRoom.setDischargedAt(null);
                previousRoom.setDischargedBy(null);
                getPatientRoomFacade().edit(previousRoom);
                encounter.setCurrentPatientRoom(previousRoom);
            } else {
                encounter.setCurrentPatientRoom(null);
                encounter.setRoomAdmitted(false);
            }
            patientEncounterFacade.edit(encounter);
        }

        recordRoomAuditEvent(pR, "Room Removed", beforeState);
        bhtSummeryController.invalidateUnifiedGanttBarsCache();
    }

    public void discharge(PatientRoom pR) {
        if (refuseRoomStepAfterFinalBill(pR, "discharge the room")) {
            return;
        }
        if (pR.getDischargedAt() == null) {
            JsfUtil.addErrorMessage("Please Select Discharge Date");
            return;
        }

        if (isTheatreOpenForLastWardRoom(pR)) {
            return;
        }

        Map<String, Object> beforeState = roomStateMap(pR);

        pR.setDischarged(true);
        pR.setDischargedBy(getSessionController().getLoggedUser());
        getPatientRoomFacade().edit(pR);
        notificationController.createNotification(pR, "Discharge");

        // Sync room discharge to the parent encounter when this is the last (current) room
        if (pR.getNextRoom() == null && pR.getPatientEncounter() != null) {
            com.divudi.core.entity.PatientEncounter encounter = pR.getPatientEncounter();
            encounter.setRoomDischargeDateTime(pR.getDischargedAt());
            encounter.setRoomDischargedBy(getSessionController().getLoggedUser());
            patientEncounterFacade.edit(encounter);
        }

        recordRoomAuditEvent(pR, "Room Discharged", beforeState);
        bhtSummeryController.invalidateUnifiedGanttBarsCache();
    }

    /** Full guard of the room actions: a refused request, or a page of another admission, stops them. */
    private boolean refuseStaleRoomRequest() {
        return BhtSummeryController.stalePostWasRefused()
                || (bhtSummeryController != null && bhtSummeryController.refuseStaleRequest());
    }

    public void dischargeWithCurrentTime(PatientRoom pR) {
        if (refuseStaleRoomRequest()) {
            return;
        }
        if (refuseRoomStepAfterFinalBill(pR, "discharge the room")) {
            return;
        }
        if (isTheatreOpenForLastWardRoom(pR)) {
            return;
        }

        if (pR.getDischargedAt() == null) {
            pR.setDischargedAt(new Date());
        }
        List<PatientRoom> rooms = bhtSummeryController.getPatientRooms();
        if (rooms != null) {
            if (rooms.size() > 1) {
                int currentRoomIndex = rooms.indexOf(pR);
                if (currentRoomIndex > 0) {
                    PatientRoom previousRoom = rooms.get(currentRoomIndex - 1);

                    if (pR.getAdmittedAt() != null && previousRoom.getDischargedAt() != null) {
                        if (pR.getAdmittedAt().before(previousRoom.getDischargedAt())) {
                            JsfUtil.addErrorMessage("Admitted time must be after the discharge time of the previous room.");
                            return;
                        }
                    }
                }
            }
        }

        Map<String, Object> beforeState = roomStateMap(pR);

        pR.setDischarged(true);
        pR.setDischargedBy(getSessionController().getLoggedUser());
        getPatientRoomFacade().edit(pR);
        notificationController.createNotification(pR, "Discharge");

        // Sync room discharge to the parent encounter when this is the last (current) room
        if (pR.getNextRoom() == null && pR.getPatientEncounter() != null) {
            com.divudi.core.entity.PatientEncounter encounter = pR.getPatientEncounter();
            encounter.setRoomDischargeDateTime(pR.getDischargedAt());
            encounter.setRoomDischargedBy(getSessionController().getLoggedUser());
            patientEncounterFacade.edit(encounter);
        }

        // Record audit event
        recordRoomAuditEvent(pR, "Room Discharged", beforeState);
        bhtSummeryController.invalidateUnifiedGanttBarsCache();

        JsfUtil.addSuccessMessage("Successfully Discharged from Room");
    }

    /**
     * Discharging the patient's last ward room while a theatre stay is still
     * open would leave theatre charges running after the patient left (#24718).
     * Theatre and guardian stays themselves can still be discharged here.
     */
    private boolean isTheatreOpenForLastWardRoom(PatientRoom pR) {
        // A removed (retired) next room leaves the link in place, so only an
        // active next room means this is not the last ward room.
        if (pR == null || (pR.getNextRoom() != null && !pR.getNextRoom().isRetired()) || pR.getPatientEncounter() == null
                || pR instanceof TheatreRoom || pR instanceof GuardianRoom) {
            return false;
        }
        PatientEncounter admission = pR.getPatientEncounter().getParentEncounter() != null
                ? pR.getPatientEncounter().getParentEncounter() : pR.getPatientEncounter();
        PatientRoom openTheatreRoom = inwardBean.findOpenTheatreRoom(admission);
        if (openTheatreRoom == null) {
            return false;
        }
        JsfUtil.addErrorMessage(inwardBean.openTheatreRoomMessage(openTheatreRoom, "room discharge"));
        return true;
    }

    public void dischargeCancel(PatientRoom pR) {
        if (refuseStaleRoomRequest()) {
            return;
        }
        if (pR == null) {
            return;
        }
        if (refuseRoomStepAfterFinalBill(pR, "cancel the room discharge")) {
            return;
        }
        // Capture state before cancel for audit
        Map<String, Object> beforeState = roomStateMap(pR);

        pR.setDischarged(false);
        pR.setDischargedBy(null);
        pR.setDischargedAt(null);
        getPatientRoomFacade().edit(pR);

        // Record audit event
        recordRoomAuditEvent(pR, "Room Discharge Cancelled", beforeState);
        notificationController.createNotification(pR, "CancelDischarge");
        bhtSummeryController.invalidateUnifiedGanttBarsCache();

        JsfUtil.addSuccessMessage("Room Discharge Cancelled");
    }

    private Map<String, Object> roomStateMap(PatientRoom pr) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (pr == null) {
            return m;
        }
        m.put("room", pr.getRoomFacilityCharge() != null ? pr.getRoomFacilityCharge().getName() : null);
        m.put("admittedAt", pr.getAdmittedAt());
        m.put("discharged", pr.isDischarged());
        m.put("dischargedAt", pr.getDischargedAt());
        m.put("dischargedBy", pr.getDischargedBy() != null ? pr.getDischargedBy().getName() : null);
        m.put("retired", pr.isRetired());
        return m;
    }

    private void recordRoomAuditEvent(PatientRoom pr, String trigger, Map<String, Object> beforeState) {
        try {
            auditService.logEncounterAudit(
                    pr.getPatientEncounter(), trigger,
                    beforeState, roomStateMap(pr),
                    sessionController.getLoggedUser(),
                    pr.getClass().getSimpleName(), pr.getId(),
                    sessionController.getInstitution() != null ? sessionController.getInstitution().getId() : null,
                    sessionController.getDepartment() != null ? sessionController.getDepartment().getId() : null);
        } catch (Exception e) {
            // Audit failure should not block the user action, but leave a trace
            e.printStackTrace();
        }
    }

    public String navigateToRoomDischargeReceipt(PatientRoom pr) {
        if (refuseStaleRoomRequest()) {
            return "";
        }
        if (pr == null) {
            JsfUtil.addErrorMessage("No room selected");
            return "";
        }
        this.roomForReceipt = pr;
        return "/inward/inward_room_discharge_receipt?faces-redirect=true";
    }

    public PatientRoom getRoomForReceipt() {
        return roomForReceipt;
    }

    public void setRoomForReceipt(PatientRoom roomForReceipt) {
        this.roomForReceipt = roomForReceipt;
    }

    public void removeRoom(PatientRoom pR) {
        if (refuseStaleRoomRequest()) {
            return;
        }
        if (!webUserController.hasPrivilege("InwardRoomRoomChange")) {
            JsfUtil.addErrorMessage("You are not authorized to remove a patient room.");
            return;
        }
        if (pR == null) {
            JsfUtil.addErrorMessage("No Patient Room Detected");
            return;
        }
        if (refuseRoomStepAfterFinalBill(pR, "remove a room")) {
            return;
        }

        PatientEncounter encounter = pR.getPatientEncounter();
        AdmissionTypeEnum admissionTypeEnum = encounter != null && encounter.getAdmissionType() != null
                ? encounter.getAdmissionType().getAdmissionTypeEnum() : null;

        // Can't remove a room from the middle of the chain - the most recent one has to go first,
        // otherwise previousRoom/nextRoom linkage breaks. Mirrors the guard in remove() (Issue #22955).
        if (admissionTypeEnum == AdmissionTypeEnum.Admission
                && pR.getNextRoom() != null && !pR.getNextRoom().isRetired()) {
            JsfUtil.addErrorMessage("To Delete Patient Room There next Room Should Be Empty");
            return;
        }

        Map<String, Object> beforeState = roomStateMap(pR);
        pR.setRetired(true);
        pR.setRetiredAt(new Date());
        pR.setRetirer(sessionController.getWebUser());
        getPatientRoomFacade().edit(pR);

        // If the room being removed is the encounter's current room, repoint the encounter so it
        // never keeps referencing a retired, non-discharged room - that left discharge blocked
        // ("the current room has not been discharged") on a room nobody can see anymore (#22955).
        if (encounter != null && pR.equals(encounter.getCurrentPatientRoom())) {
            PatientRoom previousRoom = pR.getPreviousRoom();
            if (previousRoom != null && !previousRoom.isRetired()) {
                previousRoom.setDischarged(false);
                previousRoom.setDischargedAt(null);
                previousRoom.setDischargedBy(null);
                getPatientRoomFacade().edit(previousRoom);
                encounter.setCurrentPatientRoom(previousRoom);
            } else {
                // No usable previous room (this was the only/first room) - fall back to "not room
                // admitted" rather than leave a dangling reference. The room details page and the
                // discharge guard both already handle this state correctly.
                encounter.setCurrentPatientRoom(null);
                encounter.setRoomAdmitted(false);
            }
            patientEncounterFacade.edit(encounter);
        }

        bhtSummeryController.setPatientRooms(null);
        bhtSummeryController.invalidateUnifiedGanttBarsCache();
        recordRoomAuditEvent(pR, "Room Removed", beforeState);
    }

    public void removeGuardianRoom(PatientRoom pR) {
        if (refuseRoomStepAfterFinalBill(pR, "remove a room")) {
            return;
        }

        if (pR.getNextRoom() != null && !pR.getNextRoom().isRetired()) {
            JsfUtil.addErrorMessage("To Delete Patient Room There next Room Should Be Empty");
            return;
        }

        Map<String, Object> beforeState = roomStateMap(pR);
        pR.setRetirer(getSessionController().getLoggedUser());
        pR.setRetired(true);
        pR.setRetiredAt(new Date());
        getPatientRoomFacade().edit(pR);

        if (pR.getPreviousRoom() != null) {
            pR.getPreviousRoom().setDischarged(false);
            pR.getPreviousRoom().setDischargedAt(null);
            pR.getPreviousRoom().setDischargedBy(null);
            getPatientRoomFacade().edit(pR.getPreviousRoom());
        }

        recordRoomAuditEvent(pR, "Guardian Room Removed", beforeState);
        bhtSummeryController.invalidateUnifiedGanttBarsCache();
    }

    public void recreate() {
        patientRoom = null;
        selectedItems = null;
        current = null;
        selectedAdmission = null;
        items = null;
        patientList = null;
        changeAt = null;
        newRoomFacilityCharge = null;
        currentPatientRoom = null;
        // RESET CONSULTANT FIELDS
        newConsultant = null;
        newPrimeConsultant = null;
    }

    private PatientRoom updatePatientRoom(PatientRoom patientRoom1) {
        if (patientRoom1 == null) {
            return null;
        }

        if (patientRoom1.getAdmittedAt() != null
                && patientRoom1.getAdmittedAt().getTime() > getChangeAt().getTime()) {
            JsfUtil.addErrorMessage("U cant discharge early date than admitted");
            return null;
        }

        patientRoom1.setDischarged(true);
        patientRoom1.setDischargedAt(getChangeAt());
        patientRoom1.setDischargedBy(getSessionController().getLoggedUser());
        getPatientRoomFacade().edit(patientRoom1);
        return patientRoom1;
    }

    public void change() {
        if (getCurrent().getCurrentPatientRoom() == null) {
            JsfUtil.addErrorMessage("Can't Change Room Without a Room.");
            return;
        }

        if (newRoomFacilityCharge == null) {
            JsfUtil.addErrorMessage("There is No Room Selected");
            return;
        }
        if (refuseNewRoomCharges(getCurrent())) {
            return;
        }

        PatientRoom oldPatientRoom = updatePatientRoom(getCurrent().getCurrentPatientRoom());

        if (oldPatientRoom == null) {
            return;
        }

        if (sessionController.getApplicationPreference().isInwardMoChargeCalculateInitialTime()) {
            if (errorCheck()) {
                return;
            }
        }

        PatientRoom newPatientRoom = new PatientRoom();
        newPatientRoom = getInwardBean().savePatientRoom(newPatientRoom, oldPatientRoom, getNewRoomFacilityCharge(), current, changeAt, getSessionController().getLoggedUser());
        getCurrent().setCurrentPatientRoom(newPatientRoom);
        getEjbFacade().edit(getCurrent());

        oldPatientRoom.setNextRoom(newPatientRoom);
        getPatientRoomFacade().edit(oldPatientRoom);

        // Save consultant information
        saveConsultantInfo(newPatientRoom);

        Map<String, Object> beforeState = roomStateMap(oldPatientRoom);
        recordRoomAuditEvent(newPatientRoom, "Room Changed", beforeState);
        notificationController.createNotification(newPatientRoom, "Change");

        if (newConsultant != null || newPrimeConsultant != null) {
            JsfUtil.addSuccessMessage("Room changed with consultant details");
        } else {
            JsfUtil.addSuccessMessage("Successfully Room Changed");
        }

        newRoomFacilityCharge = null;
        changeAt = null;
        // Reset consultant fields
        newConsultant = null;
        newPrimeConsultant = null;
        createPatientRoom();
    }

    public void addNewRoom() {
        if (refuseNewRoomCharges(current)) {
            return;
        }
        if (sessionController.getApplicationPreference().isInwardMoChargeCalculateInitialTime()) {
            if (errorCheck()) {
                return;
            }
        }

        PatientRoom newPatientRoom = new PatientRoom();
        newPatientRoom = getInwardBean().savePatientRoom(newPatientRoom, getNewRoomFacilityCharge(), current, changeAt, getSessionController().getLoggedUser());
        if (newPatientRoom == null) {
            JsfUtil.addErrorMessage("Selected a Room to Add");
            return;
        }
        getCurrent().setCurrentPatientRoom(newPatientRoom);
        getCurrent().setRoomAdmitted(true);
        getEjbFacade().edit(getCurrent());

        // Save consultant information
        saveConsultantInfo(newPatientRoom);

        recordRoomAuditEvent(newPatientRoom, "Room Added", null);
        notificationController.createNotification(newPatientRoom, "Admit");

        JsfUtil.addSuccessMessage("Successfully Room Added");

        newRoomFacilityCharge = null;
        changeAt = null;
        // Reset consultant fields
        newConsultant = null;
        newPrimeConsultant = null;
        createPatientRoom();
    }

    public boolean errorCheck() {
        if (getNewRoomFacilityCharge().getTimedItemFee().getDurationDaysForMoCharge() == 0.0) {
            JsfUtil.addErrorMessage("Plase Add Duration Days For Mo Charge");
            return true;
        }
        if (getNewRoomFacilityCharge().getMoChargeForAfterDuration().equals(null) || getNewRoomFacilityCharge().getMoChargeForAfterDuration().equals("") || getNewRoomFacilityCharge().getMoChargeForAfterDuration().equals(0.0)) {
            JsfUtil.addErrorMessage("Plase Add Charge for After Duration Days");
            return true;
        }
        return false;
    }

    private PatientRoom getLastGuardianRoom() {

        HashMap hm = new HashMap();
        String sql = "SELECT pr FROM GuardianRoom pr "
                + " where pr.patientEncounter=:pe "
                + " order by pr.admittedAt desc";
        hm.put("pe", getCurrent());
        return getPatientRoomFacade().findFirstByJpql(sql, hm);
    }

    public void changeGurdianRoom() {
        if (refuseNewRoomCharges(current, true)) {
            return;
        }

        PatientRoom oldGaurdianRoom = updatePatientRoom(getLastGuardianRoom());

        GuardianRoom newGuardianRoom = new GuardianRoom();
        getInwardBean().savePatientRoom(newGuardianRoom, oldGaurdianRoom, getNewRoomFacilityCharge(), current, changeAt, getSessionController().getLoggedUser());
        //  getCurrent().setCurrentPatientRoom(cuPatientRoom);
        //     getEjbFacade().edit(getCurrent());

        if (oldGaurdianRoom != null) {
            oldGaurdianRoom.setNextRoom(newGuardianRoom);
            getPatientRoomFacade().edit(oldGaurdianRoom);
        }

        recordRoomAuditEvent(newGuardianRoom, "Guardian Room Changed", oldGaurdianRoom != null ? roomStateMap(oldGaurdianRoom) : null);
        notificationController.createNotification(newGuardianRoom, "Change");

        JsfUtil.addSuccessMessage("Successfully Guardian Room Changed");
        newRoomFacilityCharge = null;
        changeAt = null;
        createGuardianRoom();
    }

    public void addNewGuardianRoom() {
        if (refuseNewRoomCharges(current, true)) {
            return;
        }
        if (getNewRoomFacilityCharge() == null) {
            JsfUtil.addErrorMessage("Please select a room facility");
            return;
        }

        GuardianRoom newGuardianRoom = new GuardianRoom();
        newGuardianRoom = (GuardianRoom) getInwardBean().savePatientRoom(
                newGuardianRoom, getNewRoomFacilityCharge(), current, changeAt,
                getSessionController().getLoggedUser());

        if (newGuardianRoom == null) {
            JsfUtil.addErrorMessage("Failed to add guardian room");
            return;
        }

        recordRoomAuditEvent(newGuardianRoom, "Guardian Room Added", null);
        notificationController.createNotification(newGuardianRoom, "Admit");

        JsfUtil.addSuccessMessage("Successfully Added Guardian Room");
        newRoomFacilityCharge = null;
        changeAt = null;
        createGuardianRoom();
    }

    public List<Admission> getSelectedItems() {
        selectedItems = getFacade().findByJpql("select c from Admission c where c.retired=false and c.discharged!=true and (c.bhtNo) like :q or (c.patient.person.name) like :q order by c.bhtNo", java.util.Map.of("q", "%" + getSelectText().toUpperCase() + "%"));
        return selectedItems;
    }

    public void prepareAdd() {
        current = new Admission();
    }

    public void delete() {

        if (getCurrent() != null) {
            getCurrent().setRetired(true);
            getCurrent().setRetiredAt(new Date());
            getCurrent().setRetirer(getSessionController().getLoggedUser());
            getFacade().edit(getCurrent());
            JsfUtil.addSuccessMessage("Deleted Successfully");
        } else {
            JsfUtil.addErrorMessage("Nothing to Delete");
        }
        recreateModel();
        getItems();
        current = null;
        getCurrent();
    }

    public void setSelectedItems(List<Admission> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public String getSelectText() {
        return selectText;
    }

    private void recreateModel() {
        current = null;
        items = null;
    }

    public void setSelectText(String selectText) {
        this.selectText = selectText;
    }

    public AdmissionFacade getEjbFacade() {
        return ejbFacade;
    }

    public void setEjbFacade(AdmissionFacade ejbFacade) {
        this.ejbFacade = ejbFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public RoomChangeController() {
    }

    public Admission getCurrent() {
        return current;
    }

    public void setCurrent(Admission current) {
        this.current = current;
    }

    public Admission getSelectedAdmission() {
        return selectedAdmission;
    }

    public void setSelectedAdmission(Admission selectedAdmission) {
        this.selectedAdmission = selectedAdmission;
    }

    public void createPatientRoom() {

        HashMap hm = new HashMap();
        String sql = "SELECT pr FROM PatientRoom pr "
                + " where pr.patientEncounter=:pe "
                + " and type(pr)!=:class "
                + " order by pr.admittedAt";
        hm.put("pe", getCurrent());
        hm.put("class", GuardianRoom.class);
        patientRoom = getPatientRoomFacade().findByJpql(sql, hm);

    }

    public void createGuardianRoom() {

        HashMap hm = new HashMap();
        String sql = "SELECT pr FROM GuardianRoom pr "
                + " where pr.patientEncounter=:pe "
                + " order by pr.admittedAt";
        hm.put("pe", getCurrent());
        patientRoom = getPatientRoomFacade().findByJpql(sql, hm);

    }

    private AdmissionFacade getFacade() {
        return ejbFacade;
    }

    public List<Admission> getItems() {
        if (items == null) {
            String temSql;
            temSql = "SELECT i FROM Admission i where i.retired=false and i.discharged=false order by i.bhtNo";
            items = getFacade().findByJpql(temSql);
            if (items == null) {
                items = new ArrayList<>();
            }
        }

        return items;
    }

    public PersonFacade getPersonFacade() {
        return personFacade;
    }

    public void setPersonFacade(PersonFacade personFacade) {
        this.personFacade = personFacade;
    }

    public PatientFacade getPatientFacade() {
        return patientFacade;
    }

    public void setPatientFacade(PatientFacade patientFacade) {
        this.patientFacade = patientFacade;
    }

    public List<Patient> getPatientList() {
        if (patientList == null) {
            String temSql;
            temSql = "SELECT i FROM Patient i where i.retired=false ";
            patientList = getPatientFacade().findByJpql(temSql);
        }
        return patientList;
    }

    public void setPatientList(List<Patient> patientList) {
        this.patientList = patientList;
    }

    public List<PatientRoom> getPatientRoom() {
        if (patientRoom == null) {
            patientRoom = new ArrayList<>();
        }
        return patientRoom;
    }

    public void setPatientRoom(List<PatientRoom> patientRoom) {
        this.patientRoom = patientRoom;
    }

    public PatientRoomFacade getPatientRoomFacade() {
        return patientRoomFacade;
    }

    public void setPatientRoomFacade(PatientRoomFacade patientRoomFacade) {
        this.patientRoomFacade = patientRoomFacade;
    }

    public RoomFacade getRoomFacade() {

        return roomFacade;
    }

    public void setRoomFacade(RoomFacade roomFacade) {
        this.roomFacade = roomFacade;
    }

    public RoomFacilityCharge getNewRoomFacilityCharge() {
        return newRoomFacilityCharge;
    }

    public void setNewRoomFacilityCharge(RoomFacilityCharge newRoomFacilityCharge) {
        this.newRoomFacilityCharge = newRoomFacilityCharge;
    }

    public RoomFacilityChargeFacade getRoomFacilityChargeFacade() {
        return roomFacilityChargeFacade;
    }

    public void setRoomFacilityChargeFacade(RoomFacilityChargeFacade roomFacilityChargeFacade) {
        this.roomFacilityChargeFacade = roomFacilityChargeFacade;
    }

    public RoomFacilityChargeController getRoomFacilityChargeController() {
        return roomFacilityChargeController;
    }

    public void setRoomFacilityChargeController(RoomFacilityChargeController roomFacilityChargeController) {
        this.roomFacilityChargeController = roomFacilityChargeController;
    }

    public Date getChangeAt() {
        if (changeAt == null) {
            changeAt = Calendar.getInstance().getTime();
        }
        return changeAt;
    }

    public void setChangeAt(Date changeAt) {
        this.changeAt = changeAt;
    }

    public double getAddLinenCharge() {
        return addLinenCharge;
    }

    public void setAddLinenCharge(double addLinenCharge) {
        this.addLinenCharge = addLinenCharge;
    }

    public InwardBeanController getInwardBean() {
        return inwardBean;
    }

    public void setInwardBean(InwardBeanController inwardBean) {
        this.inwardBean = inwardBean;
    }

    public PatientRoom getCurrentPatientRoom() {
        return currentPatientRoom;
    }

    public void setCurrentPatientRoom(PatientRoom currentPatientRoom) {
        this.currentPatientRoom = currentPatientRoom;
    }

    /**
     *
     */
    @FacesConverter("rcc")
    public static class DischargeControllerConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.length() == 0) {
                return null;
            }
            RoomChangeController controller = (RoomChangeController) facesContext.getApplication().getELResolver().
                    getValue(facesContext.getELContext(), null, "dischargeController");
            return controller.getEjbFacade().find(getKey(value));
        }

        java.lang.Long getKey(String value) {
            java.lang.Long key;
            key = Long.valueOf(value);
            return key;
        }

        String getStringKey(java.lang.Long value) {
            StringBuilder sb = new StringBuilder();
            sb.append(value);
            return sb.toString();
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof Admission) {
                Admission o = (Admission) object;
                return getStringKey(o.getId());
            } else {
                throw new IllegalArgumentException("object " + object + " is of type "
                        + object.getClass().getName() + "; expected type: " + RoomChangeController.class.getName());
            }
        }
    }
}
