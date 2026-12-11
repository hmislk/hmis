/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.inward;

import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.ControllerWithPatient;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.inward.AdmissionCancellationRules;
import com.divudi.service.inward.AdmissionGuardianRules;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.Sex;
import com.divudi.core.data.Title;
import com.divudi.core.data.clinical.ClinicalFindingValueType;
import com.divudi.core.data.dataStructure.YearMonthDay;
import com.divudi.core.data.inward.EncounterRegistrationFlag;
import com.divudi.core.data.inward.SurgeryBillType;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.inward.AdmissionCancellationReason;
import com.divudi.core.entity.inward.EncounterComponent;
import com.divudi.core.entity.inward.PatientRoom;
import com.divudi.core.facade.AdmissionFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientRoomFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.facade.RoomFacade;
import com.divudi.core.util.CommonFunctions;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import com.divudi.service.AdmissionFinalBillCheck;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;
import javax.inject.Inject;
import javax.inject.Named;
import com.divudi.core.entity.EncounterCreditCompany;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.core.facade.EmailFacade;
import com.divudi.core.facade.EncounterCreditCompanyFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.EmailManagerEjb;
import com.divudi.service.AuditService;
import java.util.Map;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class BhtEditController implements Serializable, ControllerWithPatient {

    private static final long serialVersionUID = 1L;

    public BhtEditController() {
    }

    // <editor-fold defaultstate="collapsed" desc="Controller">
    @Inject
    SessionController sessionController;
    @Inject
    WebUserController webUserController;
    @Inject
    BillBeanController billBean;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private AdmissionController admissionController;
    @Inject
    private InpatientEmailComposeController inpatientEmailComposeController;
    @Inject
    InwardStaffPaymentBillController inwardStaffPaymentBillController;
    @Inject
    com.divudi.bean.common.PatientController patientController;
    /** Reuses the inward service bill reversal when an admission is cancelled. (Issue #23594) */
    @Inject
    private InwardSearch inwardSearch;
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="EJBs">
    @EJB
    private AdmissionFacade ejbFacade;
    @EJB
    private PersonFacade personFacade;
    @EJB
    private PatientFacade patientFacade;
    @EJB
    private PatientRoomFacade patientRoomFacade;
    @EJB
    private RoomFacade roomFacade;
    @EJB
    EncounterCreditCompanyFacade encounterCreditCompanyFacade;
    @EJB
    ClinicalFindingValueFacade clinicalFindingValueFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    PatientEncounterFacade patientEncounterFacade;
    @EJB
    EmailFacade emailFacade;
    @EJB
    AuditService auditService;
    @EJB
    BillNumberGenerator billNumberGenerator;
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Variables">
    private List<PatientRoom> patientRoom;
    List<Admission> selectedItems;
    private List<Admission> items = null;
    private List<Patient> patientList;
    private Patient newPatient;
    /////////////
    private Admission current;
    private Patient patient;
    private boolean patientDetailsEditable;
    /**
     * Distinguishes "a patient was tentatively picked in the search
     * autocomplete" from "Continue was clicked and
     * navigateToEditAdmissionDetails() finished loading the admission for
     * editing". Both states leave `current.bhtNo` non-null, so the
     * search-vs-edit panel toggle and the Continue button's enabled state
     * cannot be driven off `current.bhtNo` alone (issue #22977). This flag
     * only flips true once the edit form is actually ready to show.
     */
    private boolean admissionEditFormReady;
    String selectText = "";
    String comment;
    /** Cancellation reason from the admin list and who decided the cancellation (#25745). */
    private AdmissionCancellationReason cancellationReason;
    private Staff cancellationDecidedBy;

    private Institution institution;

    YearMonthDay yearMonthDay;
    private PaymentMethod paymentMethod;
    private PaymentScheme paymentScheme;

    private Speciality referringSpeciality;
    private Speciality opdSpeciality;
    private List<EncounterCreditCompany> encounterCreditCompanys;
    EncounterCreditCompany encounterCreditCompany;
    private EncounterCreditCompany newEncounterCreditCompany;
    private ClinicalFindingValue currentPatientAllergy;
    private List<ClinicalFindingValue> patientAllergies;
    private Long patientAllergiesLoadedForPatientId;
    Map<String, Object> originalAdmission;
    Map<String, Object> updatedAdmission;
    // </editor-fold>
    
    // <editor-fold defaultstate="collapsed" desc="Functons">
    public void addPatientAllergy() {
        if (currentPatientAllergy == null) {
            JsfUtil.addErrorMessage("Please select the allergy drug.");
            return;
        }
        String allergyError = currentPatientAllergy.validateAllergyInputs();
        if (allergyError != null) {
            JsfUtil.addErrorMessage(allergyError);
            return;
        }
        currentPatientAllergy.applyAllergyInputs();
        // Always the admission on this page: a form object created for an earlier
        // admission may still carry that patient.
        currentPatientAllergy.setPatient(getCurrent().getPatient());
        if (currentPatientAllergy.getClinicalFindingValueType() == null) {
            currentPatientAllergy.setClinicalFindingValueType(ClinicalFindingValueType.PatientAllergy);
        }
        clinicalFindingValueFacade.createAndFlush(currentPatientAllergy);
        auditService.logEncounterAudit(current, "Patient Allergy Added",
                null, allergyAuditMap(currentPatientAllergy), sessionController.getLoggedUser(),
                "ClinicalFindingValue", currentPatientAllergy.getId());
        patientAllergies.add(currentPatientAllergy);
        currentPatientAllergy = null;
    }

    /**
     * Snapshot of a patient allergy for audit events (#22239).
     */
    private Map<String, Object> allergyAuditMap(ClinicalFindingValue pa) {
        Map<String, Object> m = new HashMap<>();
        if (pa == null) {
            return m;
        }
        m.put("allergyType", pa.getAllergyTypeLabel());
        m.put("allergy", pa.getAllergyName());
        m.put("value", pa.getAllergyRemark());
        m.put("retired", pa.isRetired());
        return m;
    }

    public void removePatientAllergy(ClinicalFindingValue pa) {
        if (pa == null) {
            return;
        }
        Map<String, Object> before = allergyAuditMap(pa);
        pa.setRetired(true);
        clinicalFindingValueFacade.edit(pa);
        auditService.logEncounterAudit(current, "Patient Allergy Removed",
                before, allergyAuditMap(pa), sessionController.getLoggedUser(),
                "ClinicalFindingValue", pa.getId());
        patientAllergies.remove(pa);
    }

    public void savePatientAllergies() {
        if (patientAllergies == null) {
            return;
        }
        for (ClinicalFindingValue al : patientAllergies) {
            if (al.getPatient() == null) {
                al.setPatient(getCurrent().getPatient());
            }
            if (al.getId() == null) {
                clinicalFindingValueFacade.create(al);
            } else {
                clinicalFindingValueFacade.edit(al);
            }
        }
    }

    public void fillCurrentPatientAllergies(Patient pt) {
        if (pt == null) {
            return;
        }
        patientAllergies = new ArrayList<>();
        Map params = new HashMap<>();
        String s = "SELECT c FROM ClinicalFindingValue c WHERE c.retired = false AND c.patient = :pt AND c.clinicalFindingValueType in :types";
        params.put("pt", pt);
        params.put("types", ClinicalFindingValueType.patientAllergyTypes());
        patientAllergies = clinicalFindingValueFacade.findByJpql(s, params);
        patientAllergiesLoadedForPatientId = pt.getId();
    }

    public void setSelectedCompany(EncounterCreditCompany ecc) {
        current.setCreditCompany(ecc.getInstitution());
    }

    /**
     * Snapshot of an EncounterCreditCompany for credit-detail audit events (#22237).
     */
    private Map<String, Object> creditCompanyAuditMap(EncounterCreditCompany ecc) {
        Map<String, Object> m = new HashMap<>();
        if (ecc == null) {
            return m;
        }
        m.put("creditCompany", ecc.getInstitution() != null ? ecc.getInstitution().getName() : null);
        m.put("creditLimit", ecc.getCreditLimit());
        m.put("policyNo", ecc.getPolicyNo());
        m.put("referenceNo", ecc.getReferanceNo());
        m.put("retired", ecc.isRetired());
        return m;
    }

    /**
     * This removal is an immediate, independent soft-delete (sets {@code retired=true}
     * and persists right away via the facade) — it does NOT wait for the page's "Save"
     * button. The page's Save button only persists Payment Method / Discount Scheme /
     * Claimable (see {@link #saveCurrent()}); it never touches credit companies. This is
     * intentional by design, not a bug (ref: issue #24471).
     */
    public void removeCreditCompany(EncounterCreditCompany ecc) {
        if (!creditCompanyChangeAllowed()) {
            return;
        }
        boolean removingPrimary = current.getCreditCompany() != null
                && ecc.getInstitution() != null
                && current.getCreditCompany().equals(ecc.getInstitution());
        for (EncounterCreditCompany e : encounterCreditCompanys) {
            if (e == ecc) {
                Map<String, Object> before = creditCompanyAuditMap(e);
                e.setRetired(true);
                encounterCreditCompanyFacade.edit(e);
                auditService.logEncounterAudit(current, "Credit Company Removed",
                        before, creditCompanyAuditMap(e), sessionController.getLoggedUser(),
                        "EncounterCreditCompany", e.getId());
            }
        }
        fillCreditCompaniesByPatient();
        if (removingPrimary) {
            current.setCreditCompany(encounterCreditCompanys.isEmpty()
                    ? null : encounterCreditCompanys.get(0).getInstitution());
            getEjbFacade().edit(current);
        }
    }

    public void fillCreditCompaniesByPatient() {
        encounterCreditCompanys = new ArrayList<>();
        String sql = "select ecc from EncounterCreditCompany ecc"
                + "  where ecc.retired=false "
                + " and ecc.patientEncounter=:pEnc "
                + " order by ecc.id ";
        HashMap hm = new HashMap();
        hm.put("pEnc", current);
        encounterCreditCompanys = encounterCreditCompanyFacade.findByJpql(sql, hm);

    }

    public void addNewCreditCompany() {
        if (current == null) {
            JsfUtil.addErrorMessage("No admission selected");
            return;
        }
        if (newEncounterCreditCompany == null || newEncounterCreditCompany.getInstitution() == null) {
            JsfUtil.addErrorMessage("Please select a credit company");
            return;
        }
        if (!creditCompanyChangeAllowed()) {
            return;
        }
        newEncounterCreditCompany.setPatientEncounter(current);
        newEncounterCreditCompany.setCreatedAt(new Date());
        newEncounterCreditCompany.setCreater(sessionController.getLoggedUser());
        newEncounterCreditCompany.setRetired(false);
        encounterCreditCompanyFacade.create(newEncounterCreditCompany);
        auditService.logEncounterAudit(current, "Credit Company Added",
                null, creditCompanyAuditMap(newEncounterCreditCompany),
                sessionController.getLoggedUser(),
                "EncounterCreditCompany", newEncounterCreditCompany.getId());
        encounterCreditCompanys.add(newEncounterCreditCompany);
        // Issue #26077 follow-up: the admission's company follows the first company
        // in the added list, so adding the right company replaces a wrong one.
        syncAdmissionCompanyWithList();
        newEncounterCreditCompany = new EncounterCreditCompany();
        JsfUtil.addSuccessMessage("Credit company added");
    }

    private void syncAdmissionCompanyWithList() {
        if (encounterCreditCompanys == null || encounterCreditCompanys.isEmpty()) {
            return;
        }
        // Replace only a missing or unlisted company; a valid company that is in
        // the list stays as the billed company.
        if (current.getCreditCompany() != null && getUnlistedAdmissionCompany() == null) {
            return;
        }
        Institution first = encounterCreditCompanys.get(0).getInstitution();
        if (first != null && !first.equals(current.getCreditCompany())) {
            current.setCreditCompany(first);
            getEjbFacade().edit(current);
        }
    }

    /**
     * The company set on the admission when it is not in the added list (an
     * admission made before issue #26077 was fixed); null when there is none.
     * Existing data is not changed by showing it.
     */
    public Institution getUnlistedAdmissionCompany() {
        if (current == null || current.getCreditCompany() == null) {
            return null;
        }
        if (encounterCreditCompanys != null) {
            for (EncounterCreditCompany e : encounterCreditCompanys) {
                if (current.getCreditCompany().equals(e.getInstitution())) {
                    return null;
                }
            }
        }
        return current.getCreditCompany();
    }

    /**
     * Clears the admission's company that was never added to the list. Runs only
     * when the user clicks the button.
     */
    public void clearUnlistedAdmissionCompany() {
        Institution unlisted = getUnlistedAdmissionCompany();
        if (unlisted == null || !creditCompanyChangeAllowed()) {
            return;
        }
        Map<String, Object> before = new HashMap<>();
        before.put("admissionCreditCompany", unlisted.getName());
        current.setCreditCompany(null);
        getEjbFacade().edit(current);
        syncAdmissionCompanyWithList();
        Map<String, Object> after = new HashMap<>();
        after.put("admissionCreditCompany",
                current.getCreditCompany() != null ? current.getCreditCompany().getName() : null);
        auditService.logEncounterAudit(current, "Admission Credit Company Cleared",
                before, after, sessionController.getLoggedUser(),
                "PatientEncounter", current.getId());
        JsfUtil.addSuccessMessage("Company removed from the admission");
    }

    /**
     * Adds the admission's unlisted company to the credit company list, so it is
     * recorded properly.
     */
    public void addUnlistedAdmissionCompanyToList() {
        Institution unlisted = getUnlistedAdmissionCompany();
        if (unlisted == null || !creditCompanyChangeAllowed()) {
            return;
        }
        EncounterCreditCompany ecc = new EncounterCreditCompany();
        ecc.setInstitution(unlisted);
        ecc.setPatientEncounter(current);
        ecc.setCreatedAt(new Date());
        ecc.setCreater(sessionController.getLoggedUser());
        ecc.setRetired(false);
        encounterCreditCompanyFacade.create(ecc);
        auditService.logEncounterAudit(current, "Credit Company Added",
                null, creditCompanyAuditMap(ecc),
                sessionController.getLoggedUser(),
                "EncounterCreditCompany", ecc.getId());
        encounterCreditCompanys.add(ecc);
        JsfUtil.addSuccessMessage("Credit company added");
    }

    public void saveEncounterCreditCompany(EncounterCreditCompany ecc) {
        if (ecc == null) {
            return;
        }
        // Session entity already carries the edited values; read the persisted
        // row for the audit before-snapshot
        Map<String, Object> before = null;
        if (ecc.getId() != null) {
            EncounterCreditCompany persisted = encounterCreditCompanyFacade.findWithoutCache(ecc.getId());
            if (persisted != null) {
                before = creditCompanyAuditMap(persisted);
            }
        }
        encounterCreditCompanyFacade.edit(ecc);
        auditService.logEncounterAudit(current, "Credit Company Updated",
                before, creditCompanyAuditMap(ecc), sessionController.getLoggedUser(),
                "EncounterCreditCompany", ecc.getId());
        JsfUtil.addSuccessMessage("Saved");
    }

    public EncounterCreditCompany getNewEncounterCreditCompany() {
        if (newEncounterCreditCompany == null) {
            newEncounterCreditCompany = new EncounterCreditCompany();
        }
        return newEncounterCreditCompany;
    }

    public void setNewEncounterCreditCompany(EncounterCreditCompany newEncounterCreditCompany) {
        this.newEncounterCreditCompany = newEncounterCreditCompany;
    }

    public void resetSpecialities() {
        if (current == null) {
            return;
        }
        if (current.getOpdDoctor() != null) {
            getInwardStaffPaymentBillController().setSpeciality(current.getOpdDoctor().getSpeciality());
        }
        if (current.getReferringDoctor() != null) {
            getInwardStaffPaymentBillController().setReferringDoctorSpeciality(current.getReferringDoctor().getSpeciality());
        }
    }

    private boolean checkPaymentIsMade() {
        boolean flag = false;
        String sql = "select b from BilledBill b"
                + "  where b.retired=false "
                + " and b.patientEncounter=:pEnc "
                + " and b.cancelled=false ";
        HashMap hm = new HashMap();
        hm.put("pEnc", current);
        // The automatic admission charges (issue #23594) are not staff-added bills
        // the user has to clear first - cancelBht() reverses them itself. Leaving
        // them in would mean every admission at a hospital that configures this
        // feature could never be cancelled.
        if (current != null && current.getAdmissionChargeBatchBill() != null) {
            sql += " and (b.backwardReferenceBill is null or b.backwardReferenceBill<>:acb) ";
            hm.put("acb", current.getAdmissionChargeBatchBill());
        }
        List<Bill> bills = getBillFacade().findByJpql(sql, hm);
        if (bills.isEmpty()) {
            return flag;
        } else if (bills.size() == 1) {
            Bill b = bills.get(0);
            if (b.getSurgeryBillType() == SurgeryBillType.TimedService) {
                List<EncounterComponent> enc = getBillBean().getEncounterComponents(b);
                for (EncounterComponent e : enc) {
                    if (!e.getBillFee().getPatientItem().isRetired()) {
                        flag = true;
                    }
                }
            } else {
                flag = true;
            }
        }
        if (bills.size() > 1) {
            flag = true;
        }
        return flag;
    }

//      private boolean checkServiceAdded() {
//        String sql = "select b from BilledBill b"
//                + "  where b.retired=false "
//                + " and b.patientEncounter=:pEnc "
//                + " and b.cancelled=false ";
//        HashMap hm = new HashMap();
//        hm.put("pEnc", current);
//        Bill bill = getBillFacade().findFirstByJpql(sql, hm);
//        if (bill != null) {
//            return true;
//        }
//
//        return false;
//    }
    /**
     * Reverses the automatic admission charges billed at admission
     * (issue #23594) with the same contra-bill machinery the manual
     * <i>Cancel Inward Service Bill</i> screen uses.
     *
     * <p>Charges are billed on every admission at a hospital that configures
     * them, so requiring staff to clear them by hand before cancelling a wrongly
     * created admission would make cancellation impractical. A charge bill that
     * genuinely may not be reversed - checked, already returned, or with a
     * doctor payment against it - still blocks the cancellation, and says why.</p>
     *
     * @return the bills reversed, or {@code null} when the cancellation must not
     * proceed
     */
    private List<Bill> reverseAutomaticAdmissionCharges() {
        List<Bill> reversed = new ArrayList<>();
        if (current == null || current.getAdmissionChargeBatchBill() == null) {
            return reversed;
        }

        Map<String, Object> hm = new HashMap<>();
        hm.put("acb", current.getAdmissionChargeBatchBill());
        List<Bill> chargeBills = getBillFacade().findByJpql(
                "select b from BilledBill b "
                + " where b.retired=false "
                + " and b.backwardReferenceBill=:acb ", hm);

        if (chargeBills == null || chargeBills.isEmpty()) {
            return reversed;
        }

        for (Bill chargeBill : chargeBills) {
            String blocked = inwardSearch.inwardServiceBillReversalBlockedReason(chargeBill);
            if (blocked != null) {
                JsfUtil.addErrorMessage("This admission's automatic charges cannot be reversed: " + blocked
                        + ". Resolve that first, then cancel the admission.");
                return null;
            }
        }

        for (Bill chargeBill : chargeBills) {
            if (chargeBill.isCancelled()) {
                continue;
            }
            inwardSearch.reverseInwardServiceBill(chargeBill,
                    "Automatic admission charges reversed - admission cancelled",
                    BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION);
            reversed.add(chargeBill);
        }

        getBillBean().updateBatchBill(current.getAdmissionChargeBatchBill());

        return reversed;
    }

    public String cancelBht() {
        if (current == null) {
            return "";
        }

        String notes = getComment();
        AdmissionCancellationReason reason = cancellationReason;
        Staff decidedBy = cancellationDecidedBy;

        if (checkPaymentIsMade()) {
            JsfUtil.addErrorMessage("This BHT has one or more active (non-cancelled) bills. "
                    + "Please cancel all bills associated with BHT " + current.getBhtNo()
                    + " before cancelling the admission.");
            return "";
        }

        String missing = AdmissionCancellationRules.firstMissing(notes, reason, decidedBy);
        if (missing != null) {
            JsfUtil.addErrorMessage(missing);
            return "";
        }

        // Reverse the automatic admission charges before retiring the admission.
        // Done after every other check has passed, so a cancellation that is going
        // to be refused does not leave the charges already reversed. (Issue #23594)
        List<Bill> reversedChargeBills = reverseAutomaticAdmissionCharges();
        if (reversedChargeBills == null) {
            return "";
        }

        //Net to check if Any Payment Paid for this BHT
        Map<String, Object> beforeCancel = new HashMap<>();
        admissionToAuditMap(beforeCancel, current);
        beforeCancel.put("retired", current.isRetired());
        int retiredRoomCount = 0;
        for (PatientRoom pr : getPatientRoom()) {
            pr.setRetired(true);
            pr.setDischarged(true);
            pr.setRetiredAt(new Date());
            pr.setRetirer(getSessionController().getLoggedUser());
            getPatientRoomFacade().edit(pr);
            retiredRoomCount++;
        }
        current.setRetired(true);
        current.setRetireComments("BHT Cancel");
        current.setRetiredAt(new Date());
        current.setRetirer(getSessionController().getLoggedUser());
        current.setComments(notes);
        current.setCancellationReason(reason);
        current.setCancellationDecidedBy(decidedBy);
        getEjbFacade().edit(current);

        // Give the BHT number back to its series when it is still the last one
        // issued, as staff used to do by lowering the admission type's count. (#24672)
        boolean bhtNumberReturned = false;
        boolean returnBhtNumber = configOptionApplicationController.getBooleanValueByKey(
                "Return BHT Number of a Cancelled Admission to the Sequence When It Is the Last Number Issued", false);
        if (returnBhtNumber) {
            boolean institutionBasedBht = configOptionApplicationController
                    .getBooleanValueByKey("Generate Separate BHT Number Series for Each Institution");
            Integer admissionYear = null;
            if (current.getCreatedAt() != null) {
                Calendar createdAt = Calendar.getInstance();
                createdAt.setTime(current.getCreatedAt());
                admissionYear = createdAt.get(Calendar.YEAR);
            }
            try {
                bhtNumberReturned = billNumberGenerator.returnAdmissionNumber(current.getAdmissionType(),
                        current.getInstitution(), institutionBasedBht, current.getBhtLong(), admissionYear);
            } catch (RuntimeException e) {
                // The cancellation is already saved. If the counter row lock times out (#26694),
                // the number is simply not returned; the audit and the messages still follow.
                Logger.getLogger(BhtEditController.class.getName()).log(Level.WARNING,
                        "BHT number of cancelled admission " + current.getId() + " was not returned to the sequence", e);
                bhtNumberReturned = false;
            }
        }

        Map<String, Object> afterCancel = new HashMap<>();
        admissionToAuditMap(afterCancel, current);
        afterCancel.put("retired", current.isRetired());
        afterCancel.put("cancellationReason", notes);
        afterCancel.put("cancellationReasonCode", reason.getName());
        afterCancel.put("cancellationDecidedBy", decidedBy.getPerson() != null
                ? decidedBy.getPerson().getNameWithTitle() : decidedBy.getId());
        afterCancel.put("admissionDecidedBy", current.getReferringConsultant() != null
                && current.getReferringConsultant().getPerson() != null
                ? current.getReferringConsultant().getPerson().getNameWithTitle() : null);
        afterCancel.put("retiredRoomCount", retiredRoomCount);
        afterCancel.put("reversedAdmissionChargeBills", reversedChargeBills.size());
        afterCancel.put("bhtNumberReturned", bhtNumberReturned);
        auditService.logEncounterAudit(current, "Admission Cancelled",
                beforeCancel, afterCancel, sessionController.getLoggedUser());

        // Keep the messages across the redirect below, or they never show. (#24672)
        FacesContext.getCurrentInstance().getExternalContext().getFlash().setKeepMessages(true);
        JsfUtil.addSuccessMessage("Bht Successfully Cancelled");
        if (bhtNumberReturned) {
            JsfUtil.addSuccessMessage("BHT number " + current.getBhtNo()
                    + " was returned to the sequence. The next admission will reuse it.");
        } else if (returnBhtNumber) {
            JsfUtil.addWarningMessage("BHT number " + current.getBhtNo()
                    + " was not returned to the sequence because a later BHT number has already been issued"
                    + " or it was entered by hand. Adjust the sequence in Administration > Manage Inpatient Services > BHT Number Management if needed.");
        }
        prepereForNew();
        return "/inward/inward_edit_bht?faces-redirect=true";
    }

    public Title[] getTitle() {
        return Title.values();
    }

    public Sex[] getSex() {
        return Sex.values();
    }

    public List<Admission> getSelectedItems() {
        selectedItems = getFacade().findByJpql("select c from Admission c where c.retired=false and c.discharged!=true and (c.bhtNo) like :q or (c.patient.person.name) like :q order by c.bhtNo", java.util.Map.of("q", "%" + getSelectText().toUpperCase() + "%"));
        return selectedItems;
    }

    public List<Admission> completePatient(String query) {
        List<Admission> suggestions;
        String sql;
        HashMap h = new HashMap();
        if (query == null) {
            suggestions = new ArrayList<>();
        } else {
            sql = "select c from Admission c "
                    + " where c.retired=false "
                    + " and c.discharged=false "
                    + " and ((c.bhtNo) like :qlike "
                    + " or (c.patient.person.name) like :qlike "
                    + " or (c.patient.phn) =:q )"
                    + " order by c.bhtNo";

            h.put("q", query.toUpperCase());
            h.put("qlike", "%" + query.toUpperCase() + "%");
            suggestions = getFacade().findByJpql(sql, h, 20);
        }
        return suggestions;
    }

    public List<Admission> completePatientByInstitution(String query) {
        return admissionController.completePatientNotFinalizedByInstitution(query, getInstitution());
    }

    public void onInstitutionChange() {
        current = null;
        admissionEditFormReady = false;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public List<Admission> completePatientAll(String query) {
        List<Admission> suggestions;
        String sql;
        if (query == null) {
            suggestions = new ArrayList<>();
        } else {
            sql = "select c from Admission c where "
                    + " c.retired=false "
                    //                    + " and c.discharged=false "
                    + " and ((c.bhtNo) like :qlike or (c.patient.person.name) like :qlike or (c.patient.code) like :qlike) "
                    + " order by c.bhtNo ";
            HashMap<String, Object> hq = new HashMap<>();
            hq.put("qlike", "%" + query.toUpperCase() + "%");
            suggestions = getFacade().findByJpql(sql, hq);
        }
        return suggestions;
    }

    public void prepareAdd() {
        current = new Admission();
    }

    public Patient getNewPatient() {
        if (newPatient == null) {
            Person p = new Person();
            newPatient = new Patient();
            newPatient.setPerson(p);
        }
        return newPatient;
    }

    public void setNewPatient(Patient newPatient) {
        this.newPatient = newPatient;
    }

    public void delete() {

        if (getCurrent() != null) {
            Map<String, Object> before = new HashMap<>();
            admissionToAuditMap(before, getCurrent());
            before.put("retired", getCurrent().isRetired());
            getCurrent().setRetired(true);
            getCurrent().setRetiredAt(new Date());
            getCurrent().setRetirer(getSessionController().getLoggedUser());
            getFacade().edit(getCurrent());
            Map<String, Object> after = new HashMap<>();
            admissionToAuditMap(after, getCurrent());
            after.put("retired", getCurrent().isRetired());
            auditService.logEncounterAudit(getCurrent(), "Admission Deleted",
                    before, after, sessionController.getLoggedUser());
            JsfUtil.addSuccessMessage("Deleted Successfully");
        } else {
            JsfUtil.addErrorMessage("Nothing to Delete");
        }
        prepereForNew();
        getItems();
        current = null;
        getCurrent();
    }

    public void prepereForNew() {
        patientRoom = null;
        cancellationReason = null;
        cancellationDecidedBy = null;
        selectedItems = null;
        items = null;
        patientList = null;
        current = null;
        admissionEditFormReady = false;
        selectText = "";
        yearMonthDay = new YearMonthDay();
        institution = sessionController.getInstitution();
    }

    @Deprecated
    public void save() {
        String refusal = InwardPatientGuard.refusalMessage(getPatientFacade(), getCurrent().getPatient());
        if (refusal != null) {
            JsfUtil.addErrorMessage(refusal);
            return;
        }
        getPatientFacade().edit(getCurrent().getPatient());
        getPersonFacade().edit(getCurrent().getPatient().getPerson());
        getPersonFacade().edit(getCurrent().getGuardian());
        updateFirstPatientRoomAdmissionTime();
        getEjbFacade().edit(current);
        if (current.getFinalBill() != null) {
            getBillFacade().edit(current.getFinalBill());
            JsfUtil.addSuccessMessage("Final Bill Updated");
        }
        JsfUtil.addSuccessMessage("Detail Updated");
        prepereForNew();
    }

    public void saveCurrent() {
        if (getCurrent() == null) {
            JsfUtil.addErrorMessage("No admission record to save");
            return;
        }

        // Before any write, and before the automatic claimable marking below: the page's copy
        // can be older than the database. Keep the final bill and discharge state, and refuse
        // a payment change after the final bill (#26407).
        if (getCurrent().getId() != null && !applyLatestAdmissionState(getCurrent(), paymentScheme)) {
            return;
        }

        if (getCurrent().getPaymentMethod() == PaymentMethod.Credit && getCurrent().getCreditCompany() == null) {
            JsfUtil.addErrorMessage("Please add a credit company before saving a Credit admission");
            return;
        }

        // Re-apply the guardian / NIC configuration so the fields cannot be cleared after
        // admission. Opt-in (existing hospitals have old admissions with blank guardians).
        // Provisional Emergency admissions are filled in step by step on this screen, so
        // they are checked when marked complete instead. (Issue #25032)
        if (getCurrent().getEncounterRegistrationFlag() != EncounterRegistrationFlag.RAPID_TEMP_AE
                && configOptionApplicationController.getBooleanValueByKey(
                        "Inward Admission - Enforce Guardian Checks in Edit Admission Details", false)) {
            List<String> guardianErrors = AdmissionGuardianRules.validate(getCurrent(), configOptionApplicationController);
            if (!guardianErrors.isEmpty()) {
                for (String guardianError : guardianErrors) {
                    JsfUtil.addErrorMessage(guardianError);
                }
                return;
            }
        }

        boolean showClaimable = configOptionApplicationController.getBooleanValueByKey(
                "Inward Admission - Show Claimable Field", true);
        if (showClaimable) {
            PaymentMethod pm = getCurrent().getPaymentMethod();
            boolean autoMarkCredit = configOptionApplicationController.getBooleanValueByKey(
                    "Inward Admission - Auto Mark Claimable for Credit Admissions", false);
            if (autoMarkCredit && pm == PaymentMethod.Credit) {
                getCurrent().setClaimable(true);
            }
            boolean enforceForCredit = configOptionApplicationController.getBooleanValueByKey(
                    "Inward Admission - Enforce Claimable for Credit", false);
            if (enforceForCredit && pm == PaymentMethod.Credit && !getCurrent().isClaimable()) {
                JsfUtil.addErrorMessage("Credit admissions must be marked as Claimable");
                return;
            }
            if (!enforceForCredit && !autoMarkCredit) {
                String claimableRequiredFor = configOptionApplicationController.getShortTextValueByKey(
                        "Inward Admission - Claimable Required For", "Credit");
                boolean required = "All".equalsIgnoreCase(claimableRequiredFor)
                        || ("Credit".equalsIgnoreCase(claimableRequiredFor) && pm == PaymentMethod.Credit)
                        || ("Cash".equalsIgnoreCase(claimableRequiredFor) && pm == PaymentMethod.Cash);
                if (required && !getCurrent().isClaimable()) {
                    JsfUtil.addErrorMessage("Please mark the admission as Claimable");
                    return;
                }
            }
        }
        // Apply patient name capitalization based on configuration settings
        //patientController.applyPatientNameCapitalization(getCurrent().getPatient());

        // Before any write: the patient may have been merged after it was selected (#26631).
        String refusal = InwardPatientGuard.refusalMessage(getPatientFacade(), getCurrent().getPatient());
        if (refusal != null) {
            JsfUtil.addErrorMessage(refusal);
            return;
        }

        // Save Person FIRST (correct order - was backwards before!)
        Person person = getCurrent().getPatient().getPerson();
        if (person != null) {
            if (person.getId() != null) {
                getPersonFacade().edit(person);
            } else if (getCurrent().getPatient().getId() != null) {
                // Existing patient: the patient is merged below, so a new person is persisted here.
                // A new patient's create saves its person (Patient.person is cascade = ALL); persisting
                // it here as well wrote a second PERSON row (#23900).
                getPersonFacade().create(person);
            }
        }

        // Save Patient SECOND
        Patient patient = getCurrent().getPatient();
        if (patient != null) {
            if (patient.getId() == null) {
                getPatientFacade().create(patient);
            } else {
                getPatientFacade().edit(patient);
            }
        }

        // Save Guardian
        Person guardian = getCurrent().getGuardian();
        if (guardian != null) {
            if (guardian.getId() == null) {
                getPersonFacade().create(guardian);
            } else {
                getPersonFacade().edit(guardian);
            }
        }

        current.setPaymentScheme(paymentScheme);

        // Save Admission with immediate flush (flushes ALL entities without clear)
        if (current.getId() == null) {
            getEjbFacade().createAndFlush(current);  // SINGLE flush for ALL entities
        } else {
            updatedAdmission = new HashMap<>();
            admissionToAuditMap(updatedAdmission, current);
            
            getEjbFacade().editAndFlush(current);    // SINGLE flush for ALL entities
            
            auditService.logEncounterAudit(current, "UpdateAdmission", originalAdmission, updatedAdmission, sessionController.getLoggedUser());
            if (originalAdmission == null) {
                originalAdmission = new HashMap<>();
            }
            originalAdmission.putAll(updatedAdmission);
            updatedAdmission = null;
        }

        savePatientAllergies();

        JsfUtil.addSuccessMessage("Detail Updated");
    }

    /**
     * Reads the latest state of the admission from the database. Returns false,
     * after showing an error, when nothing may be saved: the read failed, or the
     * final bill is saved and a payment field was changed. Otherwise the final
     * bill and discharge state of the database is copied onto the page's copy, so
     * that an old copy cannot write it back (#26407).
     */
    boolean applyLatestAdmissionState(Admission page, PaymentScheme pageScheme) {
        return applyLatestAdmissionState(page, pageScheme, null);
    }

    /**
     * The credit company buttons write at once, outside saveCurrent(). They read the
     * latest state first, so an old copy cannot revert the final bill, and they are
     * refused after the final bill, like any other payment change (#26407).
     */
    boolean creditCompanyChangeAllowed() {
        if (current == null || current.getId() == null) {
            return true;
        }
        return applyLatestAdmissionState(current, paymentScheme, "change the credit companies");
    }

    /**
     * As above. When {@code refusedAfterFinalBill} is not null, the action it names is
     * refused whenever the final bill is saved.
     */
    boolean applyLatestAdmissionState(Admission page, PaymentScheme pageScheme, String refusedAfterFinalBill) {
        Object[] r = null;
        try {
            Map<String, Object> params = new HashMap<>();
            params.put("id", page.getId());
            List<?> rows = patientEncounterFacade.findLightsByJpqlStrict(
                    "select pe.paymentFinalized, fb.id, pe.discharged, pe.dateOfDischarge,"
                    + " pe.timeOfDischarge, pe.printingDischargeTime, pe.grantTotal, pe.discount,"
                    + " pe.netTotal, pe.creditUsedAmount, pe.paymentMethod, pe.claimable,"
                    + " cc.id, ps.id, fb.createdAt, p.name, u.name"
                    + " from PatientEncounter pe left join pe.finalBill fb"
                    + " left join fb.creater u left join u.webUserPerson p"
                    + " left join pe.creditCompany cc left join pe.paymentScheme ps"
                    + " where pe.id = :id", params);
            if (!rows.isEmpty()) {
                r = (Object[]) rows.get(0);
            }
        } catch (RuntimeException e) {
            Logger.getLogger(BhtEditController.class.getName()).log(Level.SEVERE, "Admission state lookup failed", e);
        }
        if (r == null) {
            JsfUtil.addErrorMessage("The system could not read the latest state of this admission, so you cannot save it now. Try again.");
            return false;
        }
        boolean finalized = Boolean.TRUE.equals(r[0]);
        if (finalized && refusedAfterFinalBill != null) {
            String who = AdmissionStateMessages.preferName((String) r[15], (String) r[16]);
            JsfUtil.addErrorMessage(AdmissionFinalBillCheck.message(who, (Date) r[14], refusedAfterFinalBill));
            return false;
        }
        if (finalized) {
            Long dbCompany = (Long) r[12];
            Long dbScheme = (Long) r[13];
            Long pageCompany = page.getCreditCompany() != null ? page.getCreditCompany().getId() : null;
            Long pageSchemeId = pageScheme != null ? pageScheme.getId() : null;
            // With no stored scheme, setCurrent() fills the patient's membership scheme. That
            // is not a change by the user, and the stored (empty) scheme is kept.
            boolean schemeAutoFilled = dbScheme == null && pageSchemeId != null
                    && java.util.Objects.equals(pageSchemeId, membershipSchemeId(page));
            boolean changed = r[10] != page.getPaymentMethod()
                    || Boolean.TRUE.equals(r[11]) != page.isClaimable()
                    || !java.util.Objects.equals(dbCompany, pageCompany)
                    || (!schemeAutoFilled && !java.util.Objects.equals(dbScheme, pageSchemeId));
            if (changed) {
                String who = AdmissionStateMessages.preferName((String) r[15], (String) r[16]);
                JsfUtil.addErrorMessage(AdmissionFinalBillCheck.message(who, (Date) r[14], "change the payment details"));
                return false;
            }
            if (schemeAutoFilled) {
                paymentScheme = null;
            }
        }
        Long dbFinalBillId = (Long) r[1];
        Long pageFinalBillId = page.getFinalBill() != null ? page.getFinalBill().getId() : null;
        if (!java.util.Objects.equals(dbFinalBillId, pageFinalBillId)) {
            Bill b = dbFinalBillId == null ? null : getBillFacade().find(dbFinalBillId);
            if (dbFinalBillId != null && b == null) {
                JsfUtil.addErrorMessage("The system could not read the final bill of this admission, so you cannot save it now. Try again.");
                return false;
            }
            page.setFinalBill(b);
        }
        page.setPaymentFinalized(finalized);
        page.setDischarged(Boolean.TRUE.equals(r[2]));
        page.setDateOfDischarge((Date) r[3]);
        page.setTimeOfDischarge((Date) r[4]);
        page.setPrintingDischargeTime((Date) r[5]);
        page.setGrantTotal(num(r[6]));
        page.setDiscount(num(r[7]));
        page.setNetTotal(num(r[8]));
        page.setCreditUsedAmount(num(r[9]));
        return true;
    }

    /** The id of the payment scheme that setCurrent() fills from the patient's membership, or null. */
    private static Long membershipSchemeId(Admission page) {
        if (page.getPatient() == null || page.getPatient().getPerson() == null
                || page.getPatient().getPerson().getMembershipScheme() == null
                || page.getPatient().getPerson().getMembershipScheme().getPaymentScheme() == null) {
            return null;
        }
        return page.getPatient().getPerson().getMembershipScheme().getPaymentScheme().getId();
    }

    /** A NULL column in an old row reads as 0. */
    private static double num(Object o) {
        return o instanceof Number ? ((Number) o).doubleValue() : 0.0;
    }

    public void updateFirstPatientRoomAdmissionTime() {
        HashMap hm = new HashMap();
        String sql = "SELECT pr FROM PatientRoom pr "
                + " where pr.retired=false "
                + " and pr.patientEncounter=:pe"
                + "  order by pr.admittedAt";
        hm.put("pe", getCurrent());
        PatientRoom tmp = getPatientRoomFacade().findFirstByJpql(sql, hm);

        if (tmp == null) {
            return;
        }

        tmp.setAdmittedAt(getCurrent().getDateOfAdmission());
        getPatientRoomFacade().edit(tmp);
    }

    public void dateChangeListen() {
        getCurrent().getPatient().getPerson().setDob(CommonFunctions.guessDob(yearMonthDay));

    }

    public Admission getCurrent() {
//        if (current == null) {
//            current = new Admission();
//            Person p = new Person();
//            Patient pp = new Patient();
//            pp.setPerson(p);
//            current.setPatient(pp);
//        }
        return current;
    }
    
    public String navigateToEditAdmissionDetails() {
        if (current == null) {
            JsfUtil.addErrorMessage("No Admission to edit");
            return "";
        }
        // Re-fetch fresh from the DB. 'current' may be a stale in-memory Admission
        // carried over from a @SessionScoped bean (e.g. admissionController) that
        // was loaded earlier in the session, before other flows (room edits, etc.)
        // updated related entities such as currentPatientRoom. (Issue #20463)
        if (current.getId() != null) {
            current = getFacade().find(current.getId());
        }

        // audit: store original details
        if (current.getId() != null) {
            originalAdmission = new HashMap<>();
            admissionToAuditMap(originalAdmission, current);
        }

        admissionController.setCurrent(current);
        createPatientRoom();
        fillCreditCompaniesByPatient();
        fillCurrentPatientAllergies(current.getPatient());
        admissionEditFormReady = true;
        return "/inward/inward_edit_bht?faces-redirect=true";
    }

    public String navigateToEditPaymentDetails() {
        if (!webUserController.hasPrivilege("InwardEditPaymentDetails")) {
            JsfUtil.addErrorMessage("You are not authorized to edit payment details.");
            return "";
        }
        if (current == null) {
            JsfUtil.addErrorMessage("No Admission selected");
            return "";
        }
        if (current.getId() != null) {
            originalAdmission = new HashMap<>();
            admissionToAuditMap(originalAdmission, current);
        }
        admissionController.setCurrent(current);
        fillCreditCompaniesByPatient();
        return "/inward/inward_edit_admission_payment?faces-redirect=true";
    }

    public String navigateToCancelAdmission() {
        if (current == null) {
            JsfUtil.addErrorMessage("No Admission selected");
            return "";
        }
        comment = null;
        cancellationReason = null;
        cancellationDecidedBy = null;
        createPatientRoom();
        return "/inward/inward_cancel_admission?faces-redirect=true";
    }

    public String navigateToManageAllergies() {
        if (current == null) {
            JsfUtil.addErrorMessage("No Admission Selected");
            return "";
        }
        // Drop an entry started for another admission, so it can't be saved to that patient.
        currentPatientAllergy = null;
        fillCurrentPatientAllergies(current.getPatient());
        return "/inward/inward_manage_allergies?faces-redirect=true";
    }

    public String navigateToSendMailToCompany(EncounterCreditCompany ecc) {
        return inpatientEmailComposeController.startComposeForCreditCompany(ecc);
    }

    private void createPatientRoom() {
        HashMap hm = new HashMap();
        String sql = "SELECT pr FROM PatientRoom pr where pr.retired=false"
                + " and pr.patientEncounter=:pe order by pr.createdAt";
        hm.put("pe", getCurrent());
        patientRoom = getPatientRoomFacade().findByJpql(sql, hm);

    }
    // </editor-fold>
    
    // <editor-fold defaultstate="collapsed" desc="Getter & Setters">
    public void setSelectedItems(List<Admission> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public String getSelectText() {
        return selectText;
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

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public AdmissionCancellationReason getCancellationReason() {
        return cancellationReason;
    }

    public void setCancellationReason(AdmissionCancellationReason cancellationReason) {
        this.cancellationReason = cancellationReason;
    }

    public Staff getCancellationDecidedBy() {
        return cancellationDecidedBy;
    }

    public void setCancellationDecidedBy(Staff cancellationDecidedBy) {
        this.cancellationDecidedBy = cancellationDecidedBy;
    }

    public boolean isAdmissionEditFormReady() {
        return admissionEditFormReady;
    }

    public void setCurrent(Admission current) {
        this.current = current;
        if (current != null && current.getPaymentScheme() != null) {
            paymentScheme = current.getPaymentScheme();
        } else if (current != null && current.getPatient() != null
                && current.getPatient().getPerson() != null
                && current.getPatient().getPerson().getMembershipScheme() != null) {
            paymentScheme = current.getPatient().getPerson().getMembershipScheme().getPaymentScheme();
        } else {
            paymentScheme = null;
        }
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
                items = new ArrayList<Admission>();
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

    public void displayDetails() {
        if (getCurrent() == null || getCurrent().getId() == null) {
            JsfUtil.addErrorMessage("Please select an admission to display details.");
            return;
        }

        current = getFacade().find(getCurrent().getId());

        if (current != null) {
            JsfUtil.addSuccessMessage("Details displayed successfully.");
        } else {
            JsfUtil.addErrorMessage("Failed to fetch admission details.");
        }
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

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public InwardStaffPaymentBillController getInwardStaffPaymentBillController() {
        return inwardStaffPaymentBillController;
    }

    public void setInwardStaffPaymentBillController(InwardStaffPaymentBillController inwardStaffPaymentBillController) {
        this.inwardStaffPaymentBillController = inwardStaffPaymentBillController;
    }

    public YearMonthDay getYearMonthDay() {
        if (yearMonthDay == null) {
            yearMonthDay = new YearMonthDay();
        }
        return yearMonthDay;
    }

    public void setYearMonthDay(YearMonthDay yearMonthDay) {
        this.yearMonthDay = yearMonthDay;
    }

    public BillBeanController getBillBean() {
        return billBean;
    }

    public void setBillBean(BillBeanController billBean) {
        this.billBean = billBean;
    }

    public Speciality getReferringSpeciality() {
        return referringSpeciality;
    }

    public void setReferringSpeciality(Speciality referringSpeciality) {
        this.referringSpeciality = referringSpeciality;
    }

    public Speciality getOpdSpeciality() {
        return opdSpeciality;
    }

    public void setOpdSpeciality(Speciality opdSpeciality) {
        this.opdSpeciality = opdSpeciality;
    }

    public List<EncounterCreditCompany> getEncounterCreditCompanys() {
        if (encounterCreditCompanys == null && current != null) {
            fillCreditCompaniesByPatient();
        }
        return encounterCreditCompanys;
    }

    public void setEncounterCreditCompanys(List<EncounterCreditCompany> encounterCreditCompanys) {
        this.encounterCreditCompanys = encounterCreditCompanys;
    }

    public List<ClinicalFindingValue> getPatientAllergies() {
        Patient pt = null;
        if (current != null && current.getPatient() != null) {
            pt = current.getPatient();
        } else if (admissionController.getCurrent() != null && admissionController.getCurrent().getPatient() != null) {
            pt = admissionController.getCurrent().getPatient();
        }
        if (pt == null) {
            return patientAllergies;
        }
        if (patientAllergies == null || !pt.getId().equals(patientAllergiesLoadedForPatientId)) {
            fillCurrentPatientAllergies(pt);
        }
        return patientAllergies;
    }

    /**
     * Allergies of the given patient. Used by the Inpatient Dashboard, which shows
     * admissionController's admission: {@link #getPatientAllergies()} prefers this
     * bean's own admission, which still holds the last one opened in Edit BHT or
     * Manage Allergies, so it could show another patient's allergies.
     */
    public List<ClinicalFindingValue> patientAllergiesOf(Patient pt) {
        if (pt == null || pt.getId() == null) {
            return new ArrayList<>();
        }
        // Own list, not patientAllergies: Manage Allergies (maybe in another tab, for
        // another patient) edits that one. Cached for this request only, so a save on
        // any page shows on the next load and two requests never share the list.
        FacesContext fc = FacesContext.getCurrentInstance();
        String cacheKey = "bhtEditController.dashboardAllergies." + pt.getId();
        if (fc != null) {
            @SuppressWarnings("unchecked")
            List<ClinicalFindingValue> cached = (List<ClinicalFindingValue>) fc.getAttributes().get(cacheKey);
            if (cached != null) {
                return cached;
            }
        }
        Map<String, Object> params = new HashMap<>();
        params.put("pt", pt);
        params.put("types", ClinicalFindingValueType.patientAllergyTypes());
        List<ClinicalFindingValue> loaded = clinicalFindingValueFacade.findByJpql(
                "SELECT c FROM ClinicalFindingValue c WHERE c.retired = false AND c.patient = :pt AND c.clinicalFindingValueType in :types",
                params);
        if (loaded == null) {
            loaded = new ArrayList<>();
        }
        if (fc != null) {
            fc.getAttributes().put(cacheKey, loaded);
        }
        return loaded;
    }

    public void setPatientAllergies(List<ClinicalFindingValue> patientAllergies) {
        this.patientAllergies = patientAllergies;
    }

    public ClinicalFindingValue getCurrentPatientAllergy() {
        if (currentPatientAllergy == null) {
            currentPatientAllergy = new ClinicalFindingValue();
            currentPatientAllergy.setClinicalFindingValueType(ClinicalFindingValueType.PatientAllergy);
            currentPatientAllergy.setPatient(getPatient());
        }
        return currentPatientAllergy;
    }

    public void setCurrentPatientAllergy(ClinicalFindingValue currentPatientAllergy) {
        this.currentPatientAllergy = currentPatientAllergy;
    }

    // </editor-fold>
    
    @Override
    public Patient getPatient() {
        if (current != null) {
            patient = getCurrent().getPatient();
        }
        if (patient == null) {
            Person p = new Person();
            patient = new Patient();
            patientDetailsEditable = true;
            patient.setPerson(p);
        }
        return patient;
    }

    @Override
    public void setPatient(Patient patient) {
        this.patient = patient;
    }

    @Override
    public boolean isPatientDetailsEditable() {
        return patientDetailsEditable;
    }

    @Override
    public void setPatientDetailsEditable(boolean patientDetailsEditable) {
        this.patientDetailsEditable = patientDetailsEditable;
    }

    @Override
    public void toggalePatientEditable() {
        // ToDo: Add Logic
    }

    @Override
    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    @Override
    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    @Override
    public void listnerForPaymentMethodChange() {
        if (current == null) {
            return;
        }
        boolean autoMarkCredit = configOptionApplicationController.getBooleanValueByKey(
                "Inward Admission - Auto Mark Claimable for Credit Admissions", false);
        if (autoMarkCredit && current.getPaymentMethod() == PaymentMethod.Credit) {
            current.setClaimable(true);
        }
    }

    public PaymentScheme getPaymentScheme() {
        return paymentScheme;
    }

    public void setPaymentScheme(PaymentScheme paymentScheme) {
        this.paymentScheme = paymentScheme;
    }

    // Admission edit: prepare data to log audit event
    public void admissionToAuditMap(Map<String, Object> m, Admission o) {
        if (o == null || m == null) {
            return;
        }
        
        m.put("encounterID", o.getId());
        m.put("bhtNo", o.getBhtNo());
        m.put("bhtLong", o.getBhtLong());
        m.put("encounterType", o.getEncounterType());
        m.put("dateOfAdmission", o.getDateOfAdmission());
        m.put("paymentMethod", o.getPaymentMethod());
        m.put("paymentScheme", o.getPaymentScheme() != null ? o.getPaymentScheme().getName() : null);
        m.put("creditCompany", o.getCreditCompany() != null ? o.getCreditCompany().getName() : null);
        m.put("creditLimit", o.getCreditLimit());
        m.put("policyNo", o.getPolicyNo());
        m.put("claimable", o.isClaimable());
        if (o.getGuardian() != null) {
            m.put("guardian_nic", o.getGuardian().getNic());
            m.put("guardian_phone", o.getGuardian().getPhone());
            m.put("guardian_mobile", o.getGuardian().getMobile());
            m.put("guardian_address", o.getGuardian().getAddress());
        }
        if (o.getGuardianRelationshipToPatient() != null) {
            m.put("guardian_relationship", o.getGuardianRelationshipToPatient().getName());
        }

        if (o.getReferringConsultant() != null) {
            m.put("consultant", o.getReferringConsultant().toString());
        }
        if (o.getOpdDoctor() != null) {
            m.put("medicalOfficer", o.getOpdDoctor().toString());
        }
        if (o.getDepartment() != null) {
            m.put("department", o.getDepartment().getName());
        }
        if (o.getPatient() != null) {
            m.put("patient_ID", o.getPatient().getId());
            if (o.getPatient().getPerson() != null) {
              m.put("patient_name", o.getPatient().getPerson().getName());           
            }
        }
        if (o.getGuardian() != null) {
            m.put("guardian_name", o.getGuardian().getName());
        }
    }

    /**
     *
     */
    @FacesConverter("bhtEdit")
    public static class DischargeControllerConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.length() == 0) {
                return null;
            }
            BhtEditController controller = (BhtEditController) facesContext.getApplication().getELResolver().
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
                        + object.getClass().getName() + "; expected type: " + BhtEditController.class.getName());
            }
        }
    }
}
