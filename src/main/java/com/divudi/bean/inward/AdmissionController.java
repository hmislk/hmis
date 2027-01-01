/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.inward;

import com.divudi.bean.common.AppointmentController;
import com.divudi.bean.common.BillSearch;
import com.divudi.bean.common.ClinicalFindingValueController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.ConfigOptionController;
import com.divudi.bean.common.ControllerWithPatient;
import com.divudi.bean.common.PageMetadataRegistry;
import com.divudi.bean.common.PatientInsuranceController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.PatientRegistrationSource;
import com.divudi.core.data.admin.ConfigOptionInfo;
import com.divudi.core.data.admin.PageMetadata;

import com.divudi.core.data.ApplicationInstitution;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.Title;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.data.dataStructure.YearMonthDay;
import com.divudi.core.data.inward.AdmissionStatus;
import com.divudi.core.data.inward.AdmissionTypeEnum;

import com.divudi.core.entity.Appointment;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Doctor;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.EncounterCreditCompany;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.inward.PatientRoom;
import com.divudi.core.facade.AdmissionFacade;
import com.divudi.core.facade.AppointmentFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.entity.PatientInsurance;
import com.divudi.core.facade.EncounterCreditCompanyFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientInsuranceFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientRoomFacade;
import com.divudi.core.facade.PatientTransferRequestFacade;
import com.divudi.core.entity.inward.PatientTransferRequest;
import com.divudi.core.data.inward.EncounterRegistrationFlag;
import com.divudi.service.PatientMobileChangeGuard;
import com.divudi.service.inward.AdmissionGuardianRules;
import com.divudi.core.data.inward.TransferRequestStatus;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.facade.RoomFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.bean.pharmacy.PharmacyRequestForBhtController;
import java.util.logging.Level;
import java.util.logging.Logger;
import com.divudi.core.data.AppointmentStatus;
import com.divudi.core.data.AppointmentType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.clinical.ClinicalFindingValueType;
import com.divudi.core.data.dto.InwardBillReceiptDTO;
import com.divudi.core.data.dto.PatientEncounterDto;
import com.divudi.core.data.dto.PendingAppointmentDTO;
import com.divudi.core.entity.Area;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.inward.Reservation;
import com.divudi.core.entity.inward.RoomFacilityCharge;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.core.facade.ReservationFacade;
import com.divudi.core.util.CommonFunctions;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.application.FacesMessage;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import org.primefaces.event.TabChangeEvent;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class AdmissionController implements Serializable, ControllerWithPatient {

    private static final long serialVersionUID = 1L;
    private static final Logger logger = Logger.getLogger(AdmissionController.class.getName());
    @Inject
    SessionController sessionController;
    @Inject
    RoomOccupancyController roomOccupancyController;
    @Inject
    private InwardStaffPaymentBillController inwardStaffPaymentBillController;
    @Inject
    RoomChangeController roomChangeController;
    @Inject
    InpatientClinicalDataController inpatientClinicalDataController;
    @Inject
    InwardDocumentUploadController inwardDocumentUploadController;
    @Inject
    PharmacyRequestForBhtController pharmacyRequestForBhtController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    PageMetadataRegistry pageMetadataRegistry;
    @Inject
    WebUserController webUserController;

    ////////////
    @EJB
    private PatientMobileChangeGuard patientMobileChangeGuard;
    @EJB
    private com.divudi.service.AuditService auditService;
    @EJB
    private AdmissionFacade ejbFacade;
    @EJB
    private PatientEncounterFacade patientEncounterFacade;
    @EJB
    private PersonFacade personFacade;
    @EJB
    private PatientFacade patientFacade;
    @EJB
    private PatientRoomFacade patientRoomFacade;
    @EJB
    private RoomFacade roomFacade;
    @EJB
    private EncounterCreditCompanyFacade encounterCreditCompanyFacade;
    @EJB
    private PatientInsuranceFacade patientInsuranceFacade;
    @EJB
    ClinicalFindingValueFacade clinicalFindingValueFacade;
    @EJB
    ReservationFacade reservationFacade;
    @EJB
    private PatientTransferRequestFacade patientTransferRequestFacade;
    @EJB
    private com.divudi.ejb.InpatientPackageApplicationBean inpatientPackageApplicationBean;

    public com.divudi.ejb.InpatientPackageApplicationBean getInpatientPackageApplicationBean() {
        return inpatientPackageApplicationBean;
    }

    /** Bills the configured automatic admission charges. (Issue #23594) */
    @Inject
    private com.divudi.service.inward.AdmissionChargeApplicationBean admissionChargeApplicationBean;

    @Inject
    BhtEditController bhtEditController;
    @Inject
    BhtSummeryController bhtSummeryController;
    @Inject
    ClinicalFindingValueController clinicalFindingValueController;
    @Inject
    AppointmentController appointmentController;
    @Inject
    AdmissionTypeController admissionTypeController;
    @Inject
    BillSearch billSearch;
    @Inject
    private ConfigOptionController configOptionController;
    @Inject
    private PatientInsuranceController patientInsuranceController;

    ////////////////////////////
    ///////////////////////
    List<Admission> selectedItems;
    private Admission current;
    private Admission currentNonBht;
    private List<EncounterCreditCompany> encounterCreditCompanies;
    private EncounterCreditCompany encounterCreditCompany;
    private Admission parentAdmission;
    private PatientRoom patientRoom;
    private List<Admission> items = null;
    private List<Patient> patientList;
    private boolean printPreview;
    private List<Admission> currentAdmissions;
    ///////////////////////////
    String selectText = "";
    private String ageText = "";
    private String bhtText = "";
    // Snapshot of the suggested BHT/OPD-card text at the moment the admission
    // form loaded it into bhtText. Used at save time to detect whether the
    // user actually edited the field, instead of comparing against a fresh
    // peek (which can drift if another admission consumes the counter while
    // this form is still open, wrongly looking like a manual override). (#22583)
    private String suggestedBhtAtLoad = "";
    private String patientTabId = "tabNewPt";
    private int patientSearchTab;
    private Patient patient;
    private YearMonthDay yearMonthDay;
    private Bill appointmentBill;
    private PaymentMethodData paymentMethodData;
    private Date fromDate;
    private Date toDate;
    private String patientNameForSearch;
    private String patientIdentityNumberForSearch;
    private String patientPhoneNumberForSearch;
    private String patientCodeForSearch;
    private String patientNumberForSearch;
    private String bhtNumberForSearch;
    private Doctor referringDoctorForSearch;
    private Institution institutionForSearch;
    private String occupationForSearch;
    private Institution creditCompanyForSearch;
    private AdmissionStatus admissionStatusForSearch;
    private AdmissionType admissionTypeForSearch;
    private Admission perantAddmission;
    private List<Admission> childAdmissions;
    /** Id of the admission childAdmissions was loaded for. */
    private Long childAdmissionsParentId;
    private boolean patientDetailsEditable;
    private List<ClinicalFindingValue> patientAllergies;
    private ClinicalFindingValue currentPatientAllergy;
    private Institution lastCreditCompany;
    private Department loggedDepartment;
    private Institution site;

    private PaymentMethod paymentMethod;
    private PaymentScheme paymentScheme;
    private boolean admittingProcessStarted;
    private Reservation latestfoundReservation;

    private Reservation currentReservation;
    
    private boolean patientForiegner;

    /**
     * Drives the {@code dlgActiveAdmission} dialog's server-side {@code visible}
     * attribute. The "Admit" button is a non-ajax ({@code ajax="false"}) full
     * postback (see Issue #21175), so {@code PrimeFaces.current().executeScript()}
     * — which only queues JS into an ajax partial response — never reaches the
     * browser; binding {@code visible} to this flag instead makes the dialog show
     * on the resulting full page render. (Issue #23514)
     */
    private boolean showActiveAdmissionWarning;

    @PostConstruct
    public void init() {
        registerPageMetadata();
    }

    private void registerPageMetadata() {
        if (pageMetadataRegistry == null) {
            return;
        }

        PageMetadata metadata = new PageMetadata();
        metadata.setPagePath("inward/inward_admission");
        metadata.setPageName("Admit a Patient");
        metadata.setDescription("Patient admission page for inward services including BHT generation, room assignment, and guardian details");
        metadata.setControllerClass("AdmissionController");

        metadata.addConfigOption(new ConfigOptionInfo(
                "BHT Number can be edited at the time of admission",
                "Allow editing of the auto-generated BHT number during admission (default true)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        configOptionApplicationController.getBooleanValueByKey(
                "Return BHT Number of a Cancelled Admission to the Sequence When It Is the Last Number Issued", false);
        metadata.addConfigOption(new ConfigOptionInfo(
                "Return BHT Number of a Cancelled Admission to the Sequence When It Is the Last Number Issued",
                "When enabled, cancelling an admission whose BHT number is still the last one issued in its series moves the counter back, so the next admission reuses that number (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        configOptionApplicationController.getBooleanValueByKey(
                "Generate Separate BHT Number Series for Each Institution", false);
        metadata.addConfigOption(new ConfigOptionInfo(
                "Generate Separate BHT Number Series for Each Institution",
                "When enabled, each institution generates its own independent BHT number series with the institution code as a prefix (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        configOptionApplicationController.getBooleanValueByKey(
                "BHT Number Series Is Shared Across Admission Types", false);
        metadata.addConfigOption(new ConfigOptionInfo(
                "BHT Number Series Is Shared Across Admission Types",
                "When enabled, all admission types draw BHT numbers from one series (per institution when each institution has its own series); the shared series starts from the highest existing counter so numbers never go lower (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        configOptionApplicationController.getBooleanValueByKey(
                "Reset BHT Number Series Every Year", false);
        metadata.addConfigOption(new ConfigOptionInfo(
                "Reset BHT Number Series Every Year",
                "When enabled, the BHT number series restarts at 1 each calendar year, e.g. 2026/1, 2026/2, then 2027/1. The first time it is turned on, the first year's series can carry on from the existing lifetime counter (e.g. start at 501 after 500); a later year with no admissions starts at 1. Applies only when the BHT number shows the year (the preference that adds the year, or the year-and-number format); otherwise it is ignored (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        configOptionApplicationController.getBooleanValueByKey(
                "BHT Number Shows Only Year And Number", false);
        metadata.addConfigOption(new ConfigOptionInfo(
                "BHT Number Shows Only Year And Number",
                "When enabled, the BHT number is the year and the running number only, e.g. 2026/0001: no admission type code and no BHT prefix (the institution code is still added when each institution has its own series). All admission types then share one series (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        configOptionApplicationController.getIntegerValueByKey(
                "BHT Number Minimum Digits", 0);
        metadata.addConfigOption(new ConfigOptionInfo(
                "BHT Number Minimum Digits",
                "Pads the running number of the BHT number with leading zeros to at least this many digits, e.g. 4 gives 0001. 0 means no padding (default 0)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Patient admission and room assignment are simultaneous processes.",
                "Room is assigned at the time of admission (default true)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Patient Details Required in Patient Admission",
                "Require patient details (name, gender, age, etc.) during admission (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Guardian Details Required in Patient Admission",
                "Require guardian details during admission (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Guardian Title is Required in Patient Admission",
                "When Guardian Details are required, also require the guardian's title (default true)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Guardian Name is Required in Patient Admission",
                "When Guardian Details are required, also require the guardian's name (default true)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Guardian NIC is Required in Patient Admission",
                "When Guardian Details are required, also require the guardian's NIC/Passport (default true)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Guardian Address is Required in Patient Admission",
                "When Guardian Details are required, also require the guardian's address (default true)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Guardian Mobile Number is Required in Patient Admission",
                "When Guardian Details are required, also require the guardian's mobile number (default true)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Guardian Home Phone Number is Required in Patient Admission",
                "When Guardian Details are required, also require the guardian's home phone number (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Guardian Relationship is Required in Patient Admission",
                "When Guardian Details are required, also require the guardian's relationship to the patient (default true)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Inward Admission - Require Patient NIC or Guardian NIC",
                "Block the admission when both the patient NIC and the guardian NIC are blank; either one is enough. "
                + "Not applied to Provisional Emergency admissions at admit time. Turn off 'Guardian NIC is Required in Patient Admission' "
                + "if the guardian NIC should only be needed when the patient has none (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Inward Admission - Enforce Guardian Checks When Marking Provisional Emergency Complete",
                "Apply the guardian checks (and the patient/guardian NIC rule, if on) when a Provisional Emergency admission is marked as verified (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Inward Admission - Enforce Guardian Checks in Edit Admission Details",
                "Apply the guardian checks (and the patient/guardian NIC rule, if on) when saving Edit Admission Details, so the fields cannot be cleared after admission. "
                + "Provisional Emergency admissions are exempt (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Inward Admission - Guardian Checks Treat Whitespace-Only Values as Missing",
                "A guardian name, NIC, address or phone containing only spaces counts as missing in every guardian check (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Patient Admit - Enable Referred From in Patient Admission",
                "Show the Referred From field during admission (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Admission Needed Header and Logo",
                "Use BHT print template with header and logo (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Inward Admission - Find And Fill Last Used Credit Companies of a Patient",
                "Auto-fill last used credit companies when admitting a patient (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Inward Patient Admit - Credit Companies Require Reference Number",
                "Require a reference number for credit companies during admission (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Inward Admission - Patient NIC Required for Credit Admissions",
                "Refuse a Credit admission when the patient's National ID Number is blank; any value, even '-', is accepted. Baby and Rapid / Temp A&E admissions are exempt. Independent of 'Patient Details Required in Patient Admission' (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Inward Admission - Exempt Baby, Baby Of and Master Titles from Patient NIC Requirement",
                "A blank patient NIC does not block the admission when the patient's title is Baby, Baby Of or Master. Applies to both 'Patient NIC is Required in Patient Admission' and 'Inward Admission - Patient NIC Required for Credit Admissions'. A NIC that is entered is still saved (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Inward Admission - Require Guardian Name and NIC for Baby, Baby Of, Master Titles and Claimable Admissions",
                "Block the admission when the guardian name or guardian NIC is blank and the patient's title is Baby, Baby Of or Master, or the admission is Claimable (Credit). Applies when the admission is created; Provisional Emergency and On Admission Death admissions are exempt. A value of only spaces counts as blank (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Restirct Inward Admission Search to Logged Department of the User",
                "Restrict admission search results to the user's logged department (default false)",
                "inward/inward_admission",
                OptionScope.APPLICATION
        ));


        pageMetadataRegistry.registerPage(metadata);
    }

    public void addPatientAllergy() {
        if (currentPatientAllergy == null) {
            return;
        }
        String allergyError = currentPatientAllergy.validateAllergyInputs();
        if (allergyError != null) {
            JsfUtil.addErrorMessage(allergyError);
            return;
        }
        currentPatientAllergy.applyAllergyInputs();
        if (patientAllergies == null) {
            patientAllergies = new ArrayList<>();
        }
        patientAllergies.add(currentPatientAllergy);
        currentPatientAllergy = null;
    }

    public void removePatientAllergy(ClinicalFindingValue pa) {
        if (pa == null) {
            JsfUtil.addErrorMessage("Invalid allergy selection");
            return;
        }
        if (pa.getId() == null) {
            // Not saved yet: nothing is stored, so only drop the clicked entry.
            // equals() is true for any two entries without an id, so match the object itself.
            getPatientAllergies().removeIf(a -> a == pa);
            JsfUtil.addSuccessMessage("Allergy removed successfully");
            return;
        }
        try {
            Map<String, Object> before = new LinkedHashMap<>();
            before.put("allergyType", pa.getAllergyTypeLabel());
            before.put("allergy", pa.getAllergyName());
            before.put("retired", pa.isRetired());
            pa.setRetired(true);
            clinicalFindingValueFacade.edit(pa);
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("allergyType", pa.getAllergyTypeLabel());
            after.put("allergy", pa.getAllergyName());
            after.put("retired", pa.isRetired());
            auditService.logEncounterAudit(current, "Patient Allergy Removed",
                    before, after, getSessionController().getLoggedUser(),
                    "ClinicalFindingValue", pa.getId());
            getPatientAllergies().removeIf(a -> a == pa || pa.getId().equals(a.getId()));
            JsfUtil.addSuccessMessage("Allergy removed successfully");
        } catch (Exception e) {
            logger.log(Level.SEVERE, "Failed to remove patient allergy with ID: " + (pa != null ? pa.getId() : "null"), e);
            JsfUtil.addErrorMessage("Failed to remove allergy: " + e.getMessage());
        }
    }

    public void savePatientAllergies() {
        if (patientAllergies == null) {
            return;
        }
        for (ClinicalFindingValue al : patientAllergies) {
            if (al.getId() == null) {
                // A new entry always belongs to the patient being admitted, even if the
                // form object was created while another patient was on the page.
                al.setPatient(patient);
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
    }

    public void copyPatientAddressToGurdian() {
        current.getGuardian().setAddress(current.getPatient().getPerson().getAddress());
    }

    public void copyPatientPhoneNumberToGurdian() {
        current.getGuardian().setMobile(current.getPatient().getPerson().getMobile());
    }

    public PatientEncounterFacade getPatientEncounterFacade() {
        return patientEncounterFacade;
    }

    public void setPatientEncounterFacade(PatientEncounterFacade patientEncounterFacade) {
        this.patientEncounterFacade = patientEncounterFacade;
    }

    public void resetCreditDetail(PatientEncounter patientEncounter) {
        if (patientEncounter == null) {
            JsfUtil.addErrorMessage("Nuull");
            return;
        }

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("creditCompany", patientEncounter.getCreditCompany() != null
                ? patientEncounter.getCreditCompany().getName() : null);
        before.put("creditLimit", patientEncounter.getCreditLimit());
        before.put("creditPaidAmount", patientEncounter.getCreditPaidAmount());
        before.put("creditUsedAmount", patientEncounter.getCreditUsedAmount());

        patientEncounter.setCreditCompany(null);
        patientEncounter.setCreditLimit(0);
        patientEncounter.setCreditPaidAmount(0);
        patientEncounter.setCreditUsedAmount(0);
        getPatientEncounterFacade().edit(patientEncounter);

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("creditCompany", null);
        after.put("creditLimit", 0);
        after.put("creditPaidAmount", 0);
        after.put("creditUsedAmount", 0);
        auditService.logEncounterAudit(patientEncounter, "Credit Detail Reset",
                before, after, getSessionController().getLoggedUser());
    }

    public String navigateToInpatientClinicalData() {
        inpatientClinicalDataController.setCurrent(current);
        return inpatientClinicalDataController.navigateToEncounterClinicalData();
    }

    public String navigateToInpatientClinicalAssessmentList() {
        return inpatientClinicalDataController.navigateToAssessmentList(current);
    }

    public void addCreditCompnay() {
        if (encounterCreditCompany.getInstitution() != null) {
            encounterCreditCompany.setPatientEncounter(current);
            encounterCreditCompanies.add(encounterCreditCompany);
            current.setCreditLimit(current.getCreditLimit() + encounterCreditCompany.getCreditLimit());
            encounterCreditCompany = new EncounterCreditCompany();
        }
    }

    public void removeCreditCompany(EncounterCreditCompany encounterCreditCompany) {
        if (encounterCreditCompany != null) {
            Iterator<EncounterCreditCompany> it = encounterCreditCompanies.iterator();
            while (it.hasNext()) {
                if (it.next() == encounterCreditCompany) {
                    it.remove();
                    break;
                }
            }
            // Issue #26077: keep the admission's company in step with the added list
            if (current != null) {
                current.setCreditCompany(encounterCreditCompanies.isEmpty()
                        ? null : encounterCreditCompanies.get(0).getInstitution());
            }
            encounterCreditCompany = new EncounterCreditCompany();
        }
    }

    public String navigateToInpatientInvestigations() {
        inpatientClinicalDataController.setCurrent(current);
        return inpatientClinicalDataController.navigateToInvestigations();
    }

    public String navigateToInpatientImages() {
        inpatientClinicalDataController.setCurrent(current);
        return inpatientClinicalDataController.navigateToImages();
    }

    public String navigateToInpatientDocuments() {
        return inwardDocumentUploadController.navigateToDocumentsFromAdmissionProfile(current);
    }

    public String navigateToInpatientDiagnosisCard() {
        return inpatientClinicalDataController.navigateToDiagnosisCards(current);
    }

    public String navigateToInpatientLetters() {
        return inpatientClinicalDataController.navigateToInpatientLetters(current);
    }

    public void dateChangeListen() {
        getPatient().getPerson().setDob(CommonFunctions.guessDob(yearMonthDay));

    }

    public boolean onRoomFacilityChargeSelected() {
        List<Reservation> foundReservations = appointmentController.checkAppointmentsForRoom(patientRoom.getRoomFacilityCharge());
        if (foundReservations == null || foundReservations.isEmpty()) {
            latestfoundReservation = new Reservation();
            return false;
        } else {
            latestfoundReservation = foundReservations.get(0);
            String warnMessage = "You have an upcoming reservation for this room from " + CommonFunctions.getDateFormat(latestfoundReservation.getReservedFrom(), sessionController.getApplicationPreference().getLongDateFormat()) + " to " + CommonFunctions.getDateFormat(latestfoundReservation.getReservedTo(), sessionController.getApplicationPreference().getLongDateFormat());
            FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_WARN, "Warning", warnMessage));
            return true;
        }
    }

    public void admissionPaymentMethodChange() {
        if (current.getPaymentMethod() == PaymentMethod.Credit) {
            isPatientHaveALastUsedCreditCompany(current.getPatient());
        }
    }

    /**
     * Checks if the given patient has a previous non-retired admission with a
     * credit payment method and sets the last used credit company.
     *
     * @param p the patient to check for previous credit admissions
     * @return true if a previous credit admission exists and the last credit
     * company is set; false otherwise
     */
    public boolean isPatientHaveALastUsedCreditCompany(Patient p) {
        if (p == null) {
            return false;
        }

        Admission a = null;
        lastCreditCompany = null;
        String sql;
        HashMap hash = new HashMap();
        sql = "select c from Admission c "
                + " where c.patient=:pt "
                + " and c.paymentMethod= :pm"
                + " and c.retired=false "
                + " order by c.id desc";

        hash.put("pm", PaymentMethod.Credit);
        hash.put("pt", p);
        a = getFacade().findFirstByJpql(sql, hash);
        if (a == null) {
            return false;
        } else {
            lastCreditCompany = a.getCreditCompany();
            return true;
        }
    }

    /**
     * Retrieves the most recent credit-based admission for the current patient
     * and populates the current encounter's credit companies list with
     * associated institutions and credit limits.
     *
     * If the current patient has a previous admission with credit payment,
     * copies each linked, non-retired credit company to the current encounter
     * and accumulates their credit limits.
     */
    public void findLastUsedCreditCompanies() {
        encounterCreditCompanies = new ArrayList<>();
        encounterCreditCompany = new EncounterCreditCompany();
        if (configOptionApplicationController.getBooleanValueByKey("Inward Admission - Auto Apply Claimable For Credit", false)) {
            if (current.getPaymentMethod() == PaymentMethod.Credit) {
                current.setClaimable(true);
            } else {
                current.setClaimable(false);
            }
        }
        if (configOptionApplicationController.getBooleanValueByKey("Inward Admission - Auto Mark Claimable for Credit Admissions", false)) {
            if (current.getPaymentMethod() == PaymentMethod.Credit) {
                current.setClaimable(true);
            }
        }
        if (configOptionApplicationController.getBooleanValueByKey("Inward Admission - Show Claimable Field", true)
                && configOptionApplicationController.getBooleanValueByKey("Inward Admission - Enforce Claimable for Credit", false)) {
            if (current.getPaymentMethod() == PaymentMethod.Credit) {
                current.setClaimable(true);
            }
        }
        if (current.getPaymentMethod() == PaymentMethod.Credit && current.getPatient() != null) {
            // Prefer PatientInsurance profiles over last-admission lookup
            List<PatientInsurance> profiles = patientInsuranceController.findActiveProfiles(current.getPatient());
            if (!profiles.isEmpty()) {
                encounterCreditCompanies = new ArrayList<>();
                for (PatientInsurance pi : profiles) {
                    EncounterCreditCompany ecc = new EncounterCreditCompany();
                    ecc.setPatientEncounter(current);
                    ecc.setInstitution(pi.getCreditCompany());
                    ecc.setCreditLimit(pi.getCreditLimit());
                    ecc.setPolicyNo(pi.getPolicyNo());
                    ecc.setReferanceNo(pi.getReferenceNo());
                    ecc.setDescreption(pi.getDescription());
                    current.setCreditLimit(current.getCreditLimit() + ecc.getCreditLimit());
                    encounterCreditCompanies.add(ecc);
                    if (pi.isExpired() && configOptionApplicationController.getBooleanValueByKey("Patient Insurance - Show Expiry Alert on Admission", false)) {
                        JsfUtil.addWarningMessage("Insurance policy for " + pi.getCreditCompany().getName() + " expired on " + pi.getValidTo());
                    }
                }
                encounterCreditCompany = new EncounterCreditCompany();
                return;
            }
        }
        if (configOptionApplicationController.getBooleanValueByKey("Inward Admission - Find And Fill Last Used Credit Companies of a Patient", false)) {
            if (current.getPatient() == null) {
                return;
            }

            Admission a = null;
            String sql;
            HashMap hash = new HashMap();
            sql = "select c from Admission c "
                    + " where c.patient=:pt "
                    + " and c.paymentMethod= :pm"
                    + " and c.retired=false "
                    + " order by c.id desc";

            hash.put("pm", PaymentMethod.Credit);
            hash.put("pt", current.getPatient());
            a = getFacade().findFirstByJpql(sql, hash);

            if (a == null) {
                return;
            } else {
                List<EncounterCreditCompany> encounterCreditCompanys = new ArrayList<>();
                String jpql = "select ecc from EncounterCreditCompany ecc"
                        + "  where ecc.retired=false "
                        + " and ecc.patientEncounter=:pEnc ";
                HashMap hm = new HashMap();
                hm.put("pEnc", a);
                encounterCreditCompanys = encounterCreditCompanyFacade.findByJpql(jpql, hm);

                encounterCreditCompanies = new ArrayList<>();

                for (EncounterCreditCompany ecc : encounterCreditCompanys) {
                    encounterCreditCompany = new EncounterCreditCompany();
                    encounterCreditCompany.setPatientEncounter(current);
                    encounterCreditCompany.setInstitution(ecc.getInstitution());
                    encounterCreditCompany.setCreditLimit(ecc.getCreditLimit());
                    encounterCreditCompany.setPolicyNo(ecc.getPolicyNo());
                    encounterCreditCompany.setReferanceNo(ecc.getReferanceNo());
                    encounterCreditCompany.setDescreption(ecc.getDescreption());
                    current.setCreditLimit(current.getCreditLimit() + encounterCreditCompany.getCreditLimit());
                    encounterCreditCompanies.add(encounterCreditCompany);
                    encounterCreditCompany = new EncounterCreditCompany();
                }
            }
        }

    }

    public List<Bill> getCreditPaymentBillsBht(Institution institution) {
        String sql;
        HashMap hash = new HashMap();

        sql = "select b from Bill b "
                + " where b.retired=false "
                + " and b.creditCompany=:ins"
                + " and b.billTypeAtomic=:bta "
                + " and (b.cancelled=false or b.cancelled is null) "
                + " and b.patientEncounter.finalBill is not null "
                + " and b.referenceBill.id = b.patientEncounter.finalBill.id ";

        hash.put("ins", institution);
        hash.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        //     hash.put("pm", PaymentMethod.Credit);
        List<Bill> lst = getBillFacade().findByJpql(sql, hash);
        return lst;
    }

//    public List<Admission> completePatientPaymentDue(String qry) {
//        String sql = "Select b.patientEncounter From "
//                + " BilledBill b where"
//                + " b.retired=false "
//                + " and b.cancelled=false "
//                + " and b.billType=:btp "
//                + " and (abs(b.netTotal)-abs(b.paidAmount)) > :val "
//                + " and ((b.patientEncounter.bhtNo) like :q or"
//                + " (b.patientEncounter.patient.person.name) like :q ) "
//                + " order by b.patientEncounter.bhtNo";
//        HashMap hm = new HashMap();
//        hm.put("btp", BillType.InwardFinalBill);
//        hm.put("val", 0.1);
//        hm.put("q", "%" + qry.toUpperCase() + "%");
//
//        List<Admission> b = getEjbFacade().findByJpql(sql, hm, 20);
//
//        if (b == null) {
//            return new ArrayList<>();
//        }
//
//        return b;
//
//    }
//    public List<Admission> completePatientPaymentMax(String qry) {
//        String sql = "Select b.patientEncounter From "
//                + " BilledBill b where"
//                + " b.retired=false "
//                + " and b.cancelled=false "
//                + " and b.billType=:btp"
//                + " and (abs(b.paidAmount)- abs(b.netTotal)) > :val "
//                + " and ((b.patientEncounter.bhtNo) like :q or"
//                + " (b.patientEncounter.patient.person.name) like :q ) "
//                + " order by b.patientEncounter.bhtNo";
//        HashMap hm = new HashMap();
//        hm.put("btp", BillType.InwardFinalBill);
//        hm.put("val", 0.1);
//        hm.put("q", "%" + qry.toUpperCase() + "%");
//
//        List<Admission> b = getEjbFacade().findByJpql(sql, hm, 20);
//
//        if (b == null) {
//            return new ArrayList<>();
//        }
//
//        return b;
//
//    }
    public List<Admission> getSelectedItems() {
        selectedItems = getFacade().findByJpql("select c from Admission c where c.retired=false and (c.name) like :q order by c.name", java.util.Map.of("q", "%" + getSelectText().toUpperCase() + "%"));
        return selectedItems;
    }

    public void onTabChange(TabChangeEvent event) {
        setPatientTabId(event.getTab().getId());

    }

    public String navigateToEditAdmission() {
        if (current == null) {
            JsfUtil.addErrorMessage("No Admission to edit");
            return "";
        }
        bhtEditController.setCurrent(current);
        if (current.getPatient() != null) {
            current.getPatient().setEditingMode(true);
        }
        return bhtEditController.navigateToEditAdmissionDetails();
    }

    public String navigateToRoomOccupancy() {
        roomOccupancyController.openRoomOccupancy();
        return "/inward/inward_room_occupancy?faces-redirect=true";
    }

    public String navigateToBedBoard() {
        return "/inward/inward_bed_board?faces-redirect=true";
    }

    public String navigateToRoomVacancy() {
        roomOccupancyController.setRoomFacilityCharges(null);
        return "/inward/inward_room_vacant?faces-redirect=true";
    }

    public String navigateToRoomChange() {
//        roomChangeController.recreate();
        roomChangeController.createPatientRoom();
        roomChangeController.setInstitution(sessionController.getInstitution());
        return "/inward/inward_room_change?faces-redirect=true";
    }

    public String navigateToPackageChange() {
        return "/inward/inward_package_change?faces-redirect=true";
    }

    public String navigateToAddRoom() {
        roomChangeController.createPatientRoom();
        roomChangeController.setInstitution(sessionController.getInstitution());
        roomChangeController.setNewRoomFacilityCharge(null);
        roomChangeController.setChangeAt(null);
        roomChangeController.setNewConsultant(null);
        roomChangeController.setNewPrimeConsultant(null);
        return "/inward/inward_add_room?faces-redirect=true";
    }

    public String navigateToAddGuardianRoom() {
        roomChangeController.createGuardianRoom();
        roomChangeController.setInstitution(sessionController.getInstitution());
        roomChangeController.setNewRoomFacilityCharge(null);
        roomChangeController.setChangeAt(null);
        return "/inward/inward_add_guardian_room?faces-redirect=true";
    }

    public String navigateToGuardianRoomChange() {
//         roomChangeController.recreate();
        roomChangeController.createGuardianRoom();
        roomChangeController.setInstitution(sessionController.getInstitution());
        return "/inward/inward_room_change_guardian?faces-redirect=true";
    }

    public String navigateToPatientRoomDetails() {
        bhtSummeryController.setPatientEncounter(current);
        return bhtSummeryController.navigateToPatientRoomDetails();
    }

    /**
     * Returns the list of currently active (non-discharged, non-retired)
     * PatientRoom and GuardianRoom records for the current admission.
     * Used by the dashboard "Room Management" panel to display current room
     * assignments.
     */
    public List<com.divudi.core.entity.inward.PatientRoom> getActivePatientRooms() {
        if (current == null) {
            return java.util.Collections.emptyList();
        }
        List<com.divudi.core.entity.inward.PatientRoom> activeRooms = new java.util.ArrayList<>();
        try {
            // Theatre rooms tied to a specific surgery point at that
            // surgery's procedure encounter (a child of this admission), not
            // the admission itself - include children so an active theatre
            // stay still shows on this panel.
            List<PatientEncounter> encounters = new java.util.ArrayList<>();
            encounters.add(current);
            List<PatientEncounter> children = inwardBean.fetchChildPatientEncounter(current);
            if (children != null) {
                encounters.addAll(children);
            }
            String jpql = "SELECT pr FROM PatientRoom pr "
                    + "WHERE pr.retired = false "
                    + "AND pr.discharged = false "
                    + "AND pr.patientEncounter IN :encs "
                    + "ORDER BY pr.createdAt";
            java.util.HashMap<String, Object> params = new java.util.HashMap<>();
            params.put("encs", encounters);
            activeRooms = patientRoomFacade.findByJpql(jpql, params);
        } catch (Exception e) {
            logger.log(Level.SEVERE, "Failed to load active rooms for admission ID: "
                    + (current != null ? current.getId() : null), e);
            JsfUtil.addErrorMessage("Unable to load current room assignments.");
        }
        return activeRooms;
    }

    public String navigateToAddBabyAdmission() {
        // The disabled attribute on the "Add Baby Admission" buttons (Admission
        // Profile, Nursing Workbench) is a UI convenience only and can go stale
        // (page left open past discharge) or be bypassed (direct action call
        // with no admission selected). Re-check server-side before creating the
        // baby admission, since getCurrent() would otherwise happily hand back
        // a transient, unsaved Admission as the parent. (#22998 review)
        if (current == null || current.getId() == null || current.getId() <= 0) {
            JsfUtil.addErrorMessage("Select a saved admission before adding a baby admission.");
            return "";
        }
        // AdmissionController is @SessionScoped, so `current` can be a stale
        // snapshot from earlier in the session (e.g. another tab/request
        // discharged this same admission since it was loaded here). Re-read
        // the parent from the DB rather than trusting the in-memory copy.
        Admission persistedParent = getEjbFacade().findWithoutCache(current.getId());
        if (persistedParent == null || persistedParent.getPatient() == null
                || persistedParent.getPatient().getId() == null) {
            JsfUtil.addErrorMessage("Select a saved admission before adding a baby admission.");
            return "";
        }
        if (Boolean.TRUE.equals(persistedParent.getDischarged())) {
            JsfUtil.addErrorMessage("A discharged admission cannot have a baby admission.");
            return "";
        }
        if (persistedParent.getParentEncounter() != null) {
            // A baby admission's parentEncounter already points to the mother.
            // Do not allow a baby to have its own baby admission (e.g. grandmother
            // admits mother, mother admits daughter is not a realistic scenario).
            JsfUtil.addErrorMessage("A baby admission cannot have its own baby admission.");
            return "";
        }
        parentAdmission = persistedParent;
        Admission ad = new Admission();
        if (ad.getDateOfAdmission() == null) {
            ad.setDateOfAdmission(CommonFunctions.getCurrentDateTime());
        }
        setCurrent(ad);
        current.setParentEncounter(parentAdmission);
        // This @SessionScoped bean may still hold a room selection left over from
        // whatever admission was being edited before. Baby admissions never get
        // their own room (see bhtNumberCalculation()/errorCheck()), so start the
        // baby flow with a clean patientRoom to avoid carrying a stale selection
        // through to saveSelected() and double-charging the room fee. (#9900)
        patientRoom = new PatientRoom();
        patient = null;
        // An unsaved allergy left from the previous patient must not be saved for the baby.
        patientAllergies = null;
        currentPatientAllergy = null;
        encounterCreditCompanies = new ArrayList<>();
        encounterCreditCompany = new EncounterCreditCompany();
        yearMonthDay = null;
        getPatient();
        // A baby registered from the mother's admission profile is a newborn. The
        // source is stamped here on the freshly created patient so the later
        // savePatient() does not overwrite it with INWARD_ADMISSION. (Issue #21181)
        getPatient().setRegistrationSource(PatientRegistrationSource.NEWBORN);
        copyGuardianFromParentAdmission();
        setPrintPreview(false);
        return "/inward/inward_admission_child?faces-redirect=true";
    }

    private void copyGuardianFromParentAdmission() {
        if (parentAdmission == null) {
            return;
        }
        Person parentGuardian = parentAdmission.getGuardian();
        if (parentGuardian == null) {
            return;
        }
        Person babyGuardian = current.getGuardian();
        babyGuardian.setTitle(parentGuardian.getTitle());
        babyGuardian.setName(parentGuardian.getName());
        babyGuardian.setNic(parentGuardian.getNic());
        babyGuardian.setAddress(parentGuardian.getAddress());
        babyGuardian.setMobile(parentGuardian.getMobile());
        babyGuardian.setPhone(parentGuardian.getPhone());
        if (parentAdmission.getGuardianRelationshipToPatient() != null) {
            current.setGuardianRelationshipToPatient(parentAdmission.getGuardianRelationshipToPatient());
        }
    }

    /**
     * Copies address, area, and contact numbers from the mother's patient
     * record onto the baby's own patient record. Bound to a button on the
     * "Admit a Baby" page — babies usually share the mother's home address
     * and contact numbers, so this saves re-typing them. (#9900)
     */
    public void copyPatientDetailsFromParent() {
        if (parentAdmission == null || parentAdmission.getPatient() == null
                || parentAdmission.getPatient().getPerson() == null) {
            JsfUtil.addErrorMessage("No parent admission found to copy details from.");
            return;
        }
        if (current == null || current.getPatient() == null || current.getPatient().getPerson() == null) {
            return;
        }
        Person parentPerson = parentAdmission.getPatient().getPerson();
        Person babyPerson = current.getPatient().getPerson();
        babyPerson.setAddress(parentPerson.getAddress());
        babyPerson.setArea(parentPerson.getArea());
        babyPerson.setPhone(parentPerson.getPhone());
        babyPerson.setMobile(parentPerson.getMobile());
        JsfUtil.addSuccessMessage("Address and contact details copied from mother.");
    }

    public String navigateCancelBabyAdmission() {
        if (parentAdmission != null) {
            current = parentAdmission;
        }
        parentAdmission = null;
        patientRoom = null;
        encounterCreditCompanies = new ArrayList<>();
        encounterCreditCompany = new EncounterCreditCompany();
        bhtText = "";
        printPreview = false;
        return navigateToAdmissionProfilePage();
    }

    public String navigateToNewBabyAdmission() {
        if (parentAdmission == null) {
            JsfUtil.addErrorMessage("Select a saved admission before adding a baby admission.");
            return "";
        }
        current = parentAdmission;
        appointmentBill = null;
        currentReservation = null;
        patientForiegner = false;
        bhtText = "";
        String outcome = navigateToAddBabyAdmission();
        if (outcome == null || outcome.isEmpty()) {
            Admission refreshedParent = getEjbFacade().findWithoutCache(parentAdmission.getId());
            if (refreshedParent != null) {
                parentAdmission = refreshedParent;
            }
            FacesContext.getCurrentInstance().getExternalContext().getFlash().setKeepMessages(true);
            return navigateCancelBabyAdmission();
        }
        return outcome;
    }

//    // Services & Items Submenu Methods
//    public String navigateToAddServices() {
//        return "/inward/inward_bill_service?faces-redirect=true";
//    }
//    public String navigateToAddOutsideCharge() {
//        return "/inward/inward_bill_outside_charge?faces-redirect=true";
//    }
//    public String navigateToAddProfessionalFee() {
//        return "/inward/inward_bill_professional?faces-redirect=true";
//    }
    public String navigateToAddEstimatedProfessionalFee() {
        return "/inward/inward_bill_professional_estimate?faces-redirect=true";
    }

    public String navigateToPharmacyBhtRequest() {
        pharmacyRequestForBhtController.resetAll();
        pharmacyRequestForBhtController.setPatientEncounter(current);
        return "/ward/ward_pharmacy_bht_issue_request_bill?faces-redirect=true";
    }

    public String navigateToPharmacyBhtRequestFromMenu() {
        pharmacyRequestForBhtController.resetAll();
        return "/ward/ward_pharmacy_bht_issue_request_bill?faces-redirect=true";
    }

    public String navigateToSearchInwardBills() {
        return "/ward/ward_pharmacy_bht_issue_request_bill_search?faces-redirect=true";
    }

    public String navigateToSearchAdmissions() {
        bhtSummeryController.setPatientEncounterHasProvisionalBill(false);
        clearSearchValues();
        return "/inward/inpatient_search?faces-redirect=true";
    }

    public List<Admission> completePatient(String query) {
        List<Admission> suggestions;
        String sql;
        HashMap hm = new HashMap();
        sql = "select c from Admission c "
                + " where c.retired=false "
                + " and c.discharged=false "
                + " and ((c.bhtNo) like :q "
                + " or (c.patient.person.name) like :q "
                + " or (c.patient.code) like :q "
                + " or (c.patient.phn) like :q) "
                + " order by c.bhtNo ";

        hm.put("q", "%" + query.toUpperCase() + "%");
        suggestions = getFacade().findByJpql(sql, hm, 20);

        return suggestions;
    }

    public List<PatientEncounterDto> completePatientPaymentFinalizedWithPhn(String query) {
        List<PatientEncounterDto> suggestions;
        String sql;
        HashMap h = new HashMap();
        if (query == null || query.trim().isEmpty()) {
            suggestions = new ArrayList<>();
        } else {
            String normalizedQuery = query.trim().toLowerCase();
            sql = "select new com.divudi.core.data.dto.PatientEncounterDto(c.id, c.patient.person.name, c.bhtNo, c.patient.phn) "
                    + " from PatientEncounter c "
                    + " where c.retired=false "
                    + " AND c.discharged = true "
                    + " and c.paymentFinalized=true "
                    + " and ((lower(c.bhtNo)) like :q "
                    + " or (lower(c.patient.person.name)) like :q "
                    + " or (lower(c.patient.phn)) like :q) "
                    + " order by c.bhtNo";
            h.put("q", "%" + normalizedQuery + "%");
            suggestions = (List<PatientEncounterDto>) patientEncounterFacade.findLightsByJpql(sql, h, TemporalType.TIMESTAMP, 20);
        }
        return suggestions;
    }

    /**
     * BHT autocomplete for reports (#24760): any admission, discharged or not.
     */
    public List<PatientEncounterDto> completeBhtDtosForReports(String query) {
        List<PatientEncounterDto> suggestions;
        if (query == null || query.trim().isEmpty()) {
            suggestions = new ArrayList<>();
        } else {
            HashMap h = new HashMap();
            String sql = "select new com.divudi.core.data.dto.PatientEncounterDto(c.id, c.patient.person.name, c.bhtNo, c.patient.phn) "
                    + " from PatientEncounter c "
                    + " where c.retired=false "
                    + " and c.bhtNo is not null "
                    + " and ((lower(c.bhtNo)) like :q "
                    + " or (lower(c.patient.person.name)) like :q "
                    + " or (lower(c.patient.phn)) like :q) "
                    + " order by c.bhtNo";
            h.put("q", "%" + query.trim().toLowerCase() + "%");
            suggestions = (List<PatientEncounterDto>) patientEncounterFacade.findLightsByJpql(sql, h, TemporalType.TIMESTAMP, 20);
        }
        return suggestions;
    }

    public List<Admission> completePatientAdmissionFromWaitingRoom(String query) {
        List<Admission> suggestions;
        String sql;
        HashMap hm = new HashMap();
        sql = "select c from Admission c "
                + " where c.retired=false "
                + " and c.discharged=false "
                + " and c.roomAdmitted=false"
                + " and c.currentPatientRoom.roomFacilityCharge.department =:department"
                + " and ((c.bhtNo) like :q "
                + " or (c.patient.person.name) like :q "
                + " or (c.patient.code) like :q "
                + " or (c.patient.phn) like :q) "
                + " order by c.bhtNo ";

        hm.put("q", "%" + query.toUpperCase() + "%");
        hm.put("department", sessionController.getDepartment());
        suggestions = getFacade().findByJpql(sql, hm, 20);
        return suggestions;
    }

    public List<Admission> completePatientFromWaitingRoomByInstitution(String query, Institution institution) {
        List<Admission> suggestions;
        String sql;
        HashMap hm = new HashMap();
        sql = "select c from Admission c "
                + " where c.retired=false "
                + " and c.discharged=false "
                + " and c.roomAdmitted=false"
                + " and ((c.bhtNo) like :q "
                + " or (c.patient.person.name) like :q "
                + " or (c.patient.code) like :q "
                + " or (c.patient.phn) like :q) ";
        if (institution != null) {
            sql += " and c.institution = :ins ";
            hm.put("ins", institution);
        }
        sql += " order by c.bhtNo ";
        hm.put("q", "%" + query.toUpperCase() + "%");
        suggestions = getFacade().findByJpql(sql, hm, 20);
        return suggestions;
    }

    public void searchAdmissions() {
        searchAdmissions(null, null);
    }
    
    private Area patientArea;

    /**
     * @param currentRoomInstitutionFilter when non-null, restricts to admissions whose
     * current room belongs to this institution (RoomFacilityCharge.company), independent
     * of the admitted-time institutionForSearch field.
     * @param currentRoomDepartmentFilter when non-null, restricts to admissions whose
     * current room's department is this department or a child of it
     * (RoomFacilityCharge.department / .superDepartment). Passed as a method parameter
     * rather than an instance field so a scoped search never silently persists into a
     * later plain Search click on this @SessionScoped bean.
     */
    private void searchAdmissions(Institution currentRoomInstitutionFilter, Department currentRoomDepartmentFilter) {
        if (fromDate == null || toDate == null) {
            JsfUtil.addErrorMessage("Please select date");
            return;
        }

        String j;
        HashMap m = new HashMap();
        j = "select c from Admission c "
                + " where c.retired=:ret ";
        m.put("ret", false);
        j += " and c.dateOfAdmission between :fd and :td ";
        m.put("fd", fromDate);
        m.put("td", toDate);

        String patientNameFilter = normalizeSearchFilter(patientNameForSearch);
        String bhtNumberFilter = normalizeSearchFilter(bhtNumberForSearch);
        String patientNumberFilter = normalizeSearchFilter(patientNumberForSearch);
        String patientPhoneNumberFilter = normalizeSearchFilter(patientPhoneNumberForSearch);
        String patientIdentityNumberFilter = normalizeSearchFilter(patientIdentityNumberForSearch);

        if (patientNameFilter != null) {
            j += " and c.patient.person.name like :name ";
            m.put("name", "%" + patientNameFilter + "%");
        }
        if (bhtNumberFilter != null) {
            j += "  and c.bhtNo like :bht ";
            m.put("bht", "%" + bhtNumberFilter + "%");
        }
        
        if(patientArea != null){
            j += " and c.patient.person.area = :area ";
            m.put("area",  patientArea);
        }

        if (patientNumberFilter != null) {
            j += " and (c.patient.code =:phn or c.patient.phn =:phn)";
            m.put("phn", patientNumberFilter);
        }

        if (patientPhoneNumberFilter != null) {
            j += " and (c.patient.person.phone =:phone or c.patient.person.mobile =:phone)";
            m.put("phone", patientPhoneNumberFilter);
        }

        if (patientIdentityNumberFilter != null) {
            j += " and c.patient.person.nic =:nic";
            m.put("nic", patientIdentityNumberFilter);
        }

        if (referringDoctorForSearch != null) {
            j += " and c.referringDoctor=:refDoc ";
            m.put("refDoc", referringDoctorForSearch);
        }

        String occupationFilter = normalizeSearchFilter(occupationForSearch);
        if (occupationFilter != null) {
            j += " and c.patient.person.occupation.name like :occ ";
            m.put("occ", "%" + occupationFilter + "%");
        }

        if (creditCompanyForSearch != null) {
            j += " and (c.creditCompany=:cc or c.id in (select ecc.patientEncounter.id from EncounterCreditCompany ecc where ecc.retired=false and ecc.institution=:cc)) ";
            m.put("cc", creditCompanyForSearch);
        }

        if (admissionStatusForSearch != null) {
            if (null != admissionStatusForSearch) {
                switch (admissionStatusForSearch) {
                    case ADMITTED_BUT_NOT_DISCHARGED:
                        j += "  and c.discharged=:dis ";
                        m.put("dis", false);
                        break;
                    case DISCHARGED_BUT_FINAL_BILL_NOT_COMPLETED:
                        j += "  and c.discharged=:dis and c.paymentFinalized=:bf ";
                        m.put("dis", true);
                        m.put("bf", false);
                        break;
                    case DISCHARGED_AND_FINAL_BILL_COMPLETED:
                        j += "  and c.discharged=:dis and c.paymentFinalized=:bf ";
                        m.put("dis", true);
                        m.put("bf", true);
                        break;
                    case ANY_STATUS:
                        break;
                    default:
                        break;
                }
            }
        }
        if (institutionForSearch != null) {
            j += "  and c.institution=:ins ";
            m.put("ins", institutionForSearch);
        }

        if (loggedDepartment != null) {
            j += "  and c.department=:dept ";
            m.put("dept", loggedDepartment);
        }

        if (currentRoomInstitutionFilter != null) {
            j += "  and c.currentPatientRoom.roomFacilityCharge.department.institution=:curIns ";
            m.put("curIns", currentRoomInstitutionFilter);
        }

        if (currentRoomDepartmentFilter != null) {
            j += "  and (c.currentPatientRoom.roomFacilityCharge.department=:curDept "
                    + " or c.currentPatientRoom.roomFacilityCharge.department.superDepartment=:curDept) ";
            m.put("curDept", currentRoomDepartmentFilter);
        }

        if (parentAdmission != null) {
            j += "  and c.parentEncounter=:pent ";
            m.put("pent", parentAdmission);
        }

        if (admissionTypeForSearch != null) {
            j += "  and c.admissionType=:at ";
            m.put("at", admissionTypeForSearch);
        }

        items = getFacade().findByJpql(j, m, TemporalType.TIMESTAMP);
    }

    /**
     * Search-scope shortcut buttons (issue #22382). Each is gated by its own
     * privilege in the XHTML; the privilege re-check here is defense-in-depth
     * so a request forged without the button can't widen the search scope
     * beyond what the privilege allows.
     *
     * "By Admitted Department" scopes restrict on the admission-time
     * institution/department (institutionForSearch / loggedDepartment,
     * reused from the manual search fields — same as the plain Search
     * button). "By Current Department" scopes restrict on the patient's
     * current room instead (RoomFacilityCharge.company / .department),
     * passed as parameters to the private searchAdmissions() overload
     * rather than stored on the bean, so they can never leak into a later
     * plain Search click. At the "Any Institute" level neither grouping
     * applies an institution/department restriction, so both groups are
     * intentionally equivalent there — the distinction only matters once a
     * specific institute/department is being matched.
     */
    public void searchAdmissionsByAdmittedDepartmentAnyInstitute() {
        if (!webUserController.hasPrivilege("InwardSearchAdmissionsByAdmittedDepartmentAnyInstitute")) {
            return;
        }
        institutionForSearch = null;
        loggedDepartment = null;
        searchAdmissions(null, null);
    }

    public void searchAdmissionsByAdmittedDepartmentLoggedInstitute() {
        if (!webUserController.hasPrivilege("InwardSearchAdmissionsByAdmittedDepartmentLoggedInstitute")) {
            return;
        }
        institutionForSearch = sessionController.getInstitution();
        loggedDepartment = null;
        searchAdmissions(null, null);
    }

    public void searchAdmissionsByAdmittedDepartmentLoggedDepartment() {
        if (!webUserController.hasPrivilege("InwardSearchAdmissionsByAdmittedDepartmentLoggedDepartment")) {
            return;
        }
        institutionForSearch = sessionController.getInstitution();
        loggedDepartment = sessionController.getDepartment();
        searchAdmissions(null, null);
    }

    public void searchAdmissionsByCurrentDepartmentAnyInstitute() {
        if (!webUserController.hasPrivilege("InwardSearchAdmissionsByCurrentDepartmentAnyInstitute")) {
            return;
        }
        institutionForSearch = null;
        loggedDepartment = null;
        searchAdmissions(null, null);
    }

    public void searchAdmissionsByCurrentDepartmentLoggedInstitute() {
        if (!webUserController.hasPrivilege("InwardSearchAdmissionsByCurrentDepartmentLoggedInstitute")) {
            return;
        }
        institutionForSearch = null;
        loggedDepartment = null;
        searchAdmissions(sessionController.getInstitution(), null);
    }

    public void searchAdmissionsByCurrentDepartmentLoggedDepartment() {
        if (!webUserController.hasPrivilege("InwardSearchAdmissionsByCurrentDepartmentLoggedDepartment")) {
            return;
        }
        institutionForSearch = null;
        loggedDepartment = null;
        searchAdmissions(null, sessionController.getDepartment());
    }

    public void searchAdmissionsWithoutRoom() {
        if (fromDate == null || toDate == null) {
            JsfUtil.addErrorMessage("Please select date");
            return;
        }

        String j;
        HashMap m = new HashMap();
        j = "select c from Admission c "
                + " where c.retired=:ret "
                + " AND c.currentPatientRoom IS NULL ";
        m.put("ret", false);
        j += " and c.dateOfAdmission between :fd and :td ";
        m.put("fd", fromDate);
        m.put("td", toDate);

        String patientNameFilter = normalizeSearchFilter(patientNameForSearch);
        String bhtNumberFilter = normalizeSearchFilter(bhtNumberForSearch);
        String patientNumberFilter = normalizeSearchFilter(patientNumberForSearch);
        String patientPhoneNumberFilter = normalizeSearchFilter(patientPhoneNumberForSearch);
        String patientIdentityNumberFilter = normalizeSearchFilter(patientIdentityNumberForSearch);

        if (patientNameFilter != null) {
            j += " and c.patient.person.name like :name ";
            m.put("name", "%" + patientNameFilter + "%");
        }
        if (bhtNumberFilter != null) {
            j += "  and c.bhtNo like :bht ";
            m.put("bht", "%" + bhtNumberFilter + "%");
        }

        if (patientNumberFilter != null) {
            j += " and (c.patient.code =:phn or c.patient.phn =:phn)";
            m.put("phn", patientNumberFilter);
        }

        if (patientPhoneNumberFilter != null) {
            j += " and (c.patient.person.phone =:phone or c.patient.person.mobile =:phone)";
            m.put("phone", patientPhoneNumberFilter);
        }

        if (patientIdentityNumberFilter != null) {
            j += " and c.patient.person.nic =:nic";
            m.put("nic", patientIdentityNumberFilter);
        }

        if (referringDoctorForSearch != null) {
            j += " and c.referringDoctor=:refDoc ";
            m.put("refDoc", referringDoctorForSearch);
        }

        String occupationFilter = normalizeSearchFilter(occupationForSearch);
        if (occupationFilter != null) {
            j += " and c.patient.person.occupation.name like :occ ";
            m.put("occ", "%" + occupationFilter + "%");
        }

        if (creditCompanyForSearch != null) {
            j += " and (c.creditCompany=:cc or c.id in (select ecc.patientEncounter.id from EncounterCreditCompany ecc where ecc.retired=false and ecc.institution=:cc)) ";
            m.put("cc", creditCompanyForSearch);
        }

        if (admissionStatusForSearch != null) {
            if (null != admissionStatusForSearch) {
                switch (admissionStatusForSearch) {
                    case ADMITTED_BUT_NOT_DISCHARGED:
                        j += "  and c.discharged=:dis ";
                        m.put("dis", false);
                        break;
                    case DISCHARGED_BUT_FINAL_BILL_NOT_COMPLETED:
                        j += "  and c.discharged=:dis and c.paymentFinalized=:bf ";
                        m.put("dis", true);
                        m.put("bf", false);
                        break;
                    case DISCHARGED_AND_FINAL_BILL_COMPLETED:
                        j += "  and c.discharged=:dis and c.paymentFinalized=:bf ";
                        m.put("dis", true);
                        m.put("bf", true);
                        break;
                    case ANY_STATUS:
                        break;
                    default:
                        break;
                }
            }
        }
        if (institutionForSearch != null) {
            j += "  and c.institution=:ins ";
            m.put("ins", institutionForSearch);
        }

        if (loggedDepartment != null) {
            j += "  and c.department=:dept ";
            m.put("dept", loggedDepartment);
        }

        if (parentAdmission != null) {
            j += "  and c.parentEncounter=:pent ";
            m.put("pent", parentAdmission);
        }

        items = getFacade().findByJpql(j, m, TemporalType.TIMESTAMP);
    }

    private String normalizeSearchFilter(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Brings the stored financial snapshot shown on the Inpatient Dashboard up to
     * date when bills were added since it was last calculated. Call before
     * navigating to admission_profile.
     */
    public void refreshDashboardFinancials() {
        if (current == null) {
            return;
        }
        PatientEncounter refreshed = bhtSummeryController.refreshProcessingSnapshotIfStale(current);
        if (refreshed instanceof Admission) {
            current = (Admission) refreshed;
        }
    }

    /**
     * Opens the Inpatient Dashboard for an encounter selected outside this bean
     * (bed board, surgery bill). The dashboard renders {@code current}, so it is
     * set here rather than only on BhtSummeryController.
     */
    public String navigateToInpatientDashboard(PatientEncounter pe) {
        if (pe == null) {
            pe = current;
        }
        if (pe instanceof Admission) {
            current = (Admission) pe;
            refreshDashboardFinancials();
            pe = current;
        }
        bhtSummeryController.setPatientEncounter(pe);
        return bhtSummeryController.navigateToInpatientProfile();
    }

    public String navigateToAdmissionProfilePage() {
        if (current == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return "";
        }
        if (current.getPatient() == null) {
            JsfUtil.addErrorMessage("No Patient. Program Error");
            return "";
        }

        refreshDashboardFinancials();
        patientDetailsEditable = false;
        fetchChildAdmissions();
        if (configOptionApplicationController.getBooleanValueByKey("Patient admission and room assignment are simultaneous processes.", true)) {
            current.getPatient().setEditingMode(false);
            bhtSummeryController.setPatientEncounter(current);
            bhtSummeryController.setPatientEncounterHasProvisionalBill(isAddmissionHaveProvisionalBill((Admission) current));
            return bhtSummeryController.navigateToInpatientProfile();
        } else {
            // A legacy/converted encounter can still have no admission type. Treat that
            // as "room charges unknown" and send it to the dashboard rather than NPEing
            // here, which left the button doing nothing at all. (#23577)
            boolean roomChargesAllowed = current.getAdmissionType() != null
                    && current.getAdmissionType().isRoomChargesAllowed();
            // A baby admission never gets a room of its own - the baby stays in the
            // mother's room (#9900) - so isRoomAdmitted() is false forever and the
            // room-assignment diversion below would trap it permanently, leaving the
            // baby's dashboard unreachable from every entry point. (#23577)
            // PatientEncounter.discharged is a nullable Boolean, not a primitive, so
            // reading it as isDischarged() unboxes null and throws on a legacy row
            // where DISCHARGED IS NULL - leaving this button doing nothing, the exact
            // symptom #23577 set out to remove. Read it the way the rest of the
            // codebase does (navigateToBabyAdmission above, InwardReportControllerBht,
            // NursingDischargeController).
            if (isBabyAdmission() || current.isRoomAdmitted() || Boolean.TRUE.equals(current.getDischarged())
                    || current.isPaymentFinalized() || !roomChargesAllowed) {
                current.getPatient().setEditingMode(false);
                bhtSummeryController.setPatientEncounter(current);
                bhtSummeryController.setPatientEncounterHasProvisionalBill(isAddmissionHaveProvisionalBill((Admission) current));
                return bhtSummeryController.navigateToInpatientProfile();
            } else {
                roomChangeController.setCurrent(current);
                roomChangeController.setCurrentPatientRoom(current.getCurrentPatientRoom());
                return "/inward/admit_room?faces-redirect=true";
            }
        }

    }

    public List<Admission> completeAdmission(String query) {
        List<Admission> suggestions;
        String sql;
        HashMap hm = new HashMap();
        sql = "select c from Admission c "
                + " where c.retired=false "
                + " and c.discharged=false "
                + " and ((c.bhtNo) like :q "
                + " or (c.patient.person.name) like :q "
                + " or (c.patient.code) like :q) "
                + " order by c.bhtNo ";
        hm.put("q", "%" + query.toUpperCase() + "%");
        suggestions = getFacade().findByJpql(sql, hm, 20);

        return suggestions;
    }

    public List<Admission> findAdmissions(Staff admittingOfficer, Date fromDate, Date toDate) {
        List<Admission> admissions;
        String jpql;
        HashMap params = new HashMap();
        jpql = "select c from Admission c "
                + " where c.retired=:ret "
                + " and c.opdDoctor=:admittingOfficer "
                + " and c.dateOfAdmission between :fromDate and :toDate "
                + " order by c.bhtNo ";
        params.put("admittingOfficer", admittingOfficer);
        params.put("ret", false);
        params.put("fromDate", fromDate);
        params.put("toDate", toDate);
        admissions = getFacade().findByJpql(jpql, params, TemporalType.TIMESTAMP);
        return admissions;
    }

    public List<Admission> completePatientAll(String query) {
        List<Admission> suggestions;
        String sql;
        HashMap hm = new HashMap();
        sql = "select c from Admission c"
                + " where ((c.bhtNo) like :q or"
                + " (c.patient.person.name) like :q or"
                + " (c.patient.code) like :q ) "
                + " order by c.bhtNo";
        hm.put("q", "%" + query.toUpperCase() + "%");
        suggestions = getFacade().findByJpql(sql, hm);

        return suggestions;
    }

    public List<Admission> completePatientFinaled(String query) {
        List<Admission> suggestions;
        String sql;
        HashMap hm = new HashMap();
        sql = "select c from Admission c"
                + " where ((c.bhtNo) like :q or"
                + " (c.patient.person.name) like :q or"
                + " (c.patient.code) like :q ) "
                + " and c.paymentFinalized=true"
                + " order by c.bhtNo";
        hm.put("q", "%" + query.toUpperCase() + "%");
        suggestions = getFacade().findByJpql(sql, hm, 20);

        return suggestions;
    }

//    public List<Admission> completePatientCredit(String query) {
//        List<Admission> suggestions;
//        String sql;
//        HashMap hm = new HashMap();
//        if (query == null) {
//            suggestions = new ArrayList<>();
//        } else {
//            sql = "select c from Admission c where c.retired=false and c.paymentMethod=:pm  and ((c.bhtNo) like '%" + query.toUpperCase() + "%' or (c.patient.person.name) like '%" + query.toUpperCase() + "%') order by c.bhtNo";
//            hm.put("pm", PaymentMethod.Credit);
//            ////// // System.out.println(sql);
//            suggestions = getFacade().findByJpql(sql, hm, TemporalType.TIME, 20);
//        }
//        return suggestions;
//    }
    public List<Admission> completePatientDishcargedNotFinalized(String query) {
        List<Admission> suggestions;
        String sql;
        HashMap h = new HashMap();
        if (query == null) {
            suggestions = new ArrayList<>();
        } else {
            sql = "select c from Admission c where c.retired=false and "
                    + " ( c.paymentFinalized is null or c.paymentFinalized=false )"
                    + " and ( ((c.bhtNo) like :q )"
                    + " or ((c.patient.person.name) like :q ) "
                    + " or ((c.patient.phn =:phn )) "
                    + " or ((c.patient.code) like :q )) order by c.bhtNo";

            h.put("q", "%" + query.toUpperCase() + "%");
            h.put("phn", query.toUpperCase());
            suggestions = getFacade().findByJpql(sql, h, 20);
            System.out.println("sql = " + sql);
            System.out.println("h = " + h);
        }
        return suggestions;
    }

    public List<Admission> completePatientNotFinalizedByInstitution(String query, Institution institution) {
        List<Admission> suggestions;
        if (query == null) {
            return new ArrayList<>();
        }
        String sql = "select c from Admission c where c.retired=false "
                + " and ( c.paymentFinalized is null or c.paymentFinalized=false ) "
                + " and ( ((c.bhtNo) like :q ) "
                + " or ((c.patient.person.name) like :q ) "
                + " or ((c.patient.phn =:phn )) "
                + " or ((c.patient.code) like :q ) "
                + " or ((c.patient.person.phone) like :q ) "
                + " or ((c.patient.person.mobile) like :q ) ) ";
        HashMap h = new HashMap();
        h.put("q", "%" + query.toUpperCase() + "%");
        h.put("phn", query.toUpperCase());
        if (institution != null) {
            sql += " and c.institution = :ins ";
            h.put("ins", institution);
        }
        sql += " order by c.bhtNo";
        suggestions = getFacade().findByJpql(sql, h, 20);
        return suggestions;
    }

    public String navigateToListCurrentInpatients() {
        listCurrentInpatients();
        return "";

    }

    /**
     * Checks if the given admission has any non-retired, non-canceled
     * provisional bills.
     *
     * @param ad the admission to check for provisional bills
     * @return true if at least one provisional bill exists for the admission;
     * false otherwise
     */
    public boolean isAddmissionHaveProvisionalBill(Admission ad) {
        List<Bill> ads = new ArrayList<>();
        String sql;
        HashMap h = new HashMap();
        sql = "select b from Bill b where b.retired=false "
                + " and b.billTypeAtomic=:bt "
                + " and b.cancelled=false"
                + " and b.patientEncounter=:pe";
        h.put("bt", BillTypeAtomic.INWARD_PROVISIONAL_BILL);
        h.put("pe", ad);
        ads = getBillFacade().findByJpql(sql, h);

        if (ads.size() > 0 || !ads.isEmpty()) {
            return true;
        } else {
            return false;
        }

    }

    public void clearSearchValues() {
        institutionForSearch = null;
        patientNameForSearch = null;
        patientIdentityNumberForSearch = null;
        patientPhoneNumberForSearch = null;
        patientCodeForSearch = null;
        patientNumberForSearch = null;
        bhtNumberForSearch = null;
        referringDoctorForSearch = null;
        occupationForSearch = null;
        creditCompanyForSearch = null;
        institutionForSearch = null;
        admissionStatusForSearch = null;
        admissionTypeForSearch = null;
        parentAdmission = null;
        patientArea = null;
    }

    public String navigateToListAdmissions() {
        institutionForSearch = sessionController.getLoggedUser().getInstitution();
        if (configOptionApplicationController.getBooleanValueByKey("Restirct Inward Admission Search to Logged Department of the User")) {
            loggedDepartment = sessionController.getLoggedUser().getDepartment();
        }
        clearSearchValues();
        return "/inward/inpatient_search?faces-redirect=true";
    }

    public String navigateToListChildAdmissions() {
        perantAddmission = current;
        searchAdmissions();
        return "/inward/inpatient_search?faces-redirect=true";
    }

    public void onInstitutionForSearchChange() {
        site = null;
        loggedDepartment = null;
    }

    public void onSiteForSearchChange() {
        loggedDepartment = null;
    }

    public void listCurrentInpatients() {
        String sql;
        HashMap h = new HashMap();
        sql = "select c "
                + " from Admission c "
                + " where c.retired=false "
                + " and "
                + " (c.paymentFinalized is null or c.paymentFinalized=false)"
                + " order by c.bhtNo";
        currentAdmissions = getFacade().findByJpql(sql, h, 20);
    }

    public List<Admission> completePatientPaymentFinalized(String query) {
        List<Admission> suggestions;
        String sql;
        HashMap h = new HashMap();
        if (query == null) {
            suggestions = new ArrayList<>();
        } else {
            sql = "select c from Admission c "
                    + " where c.retired=false "
                    + " and c.paymentFinalized=true "
                    + " and ((c.bhtNo) like :q "
                    + " or (c.patient.person.name) like :q "
                    + " or (c.patient.code) like :q)"
                    + "  order by c.bhtNo";
            ////// // System.out.println(sql);
            //      h.put("btp", BillType.InwardPaymentBill);
            h.put("q", "%" + query.toUpperCase() + "%");
            suggestions = getFacade().findByJpql(sql, h, 20);
        }
        return suggestions;
    }

//    public List<Admission> completeDishcahrgedPatient(String query) {
//        List<Admission> suggestions;
//        String sql;
//        if (query == null) {
//            suggestions = new ArrayList<>();
//        } else {
//            sql = "select c from Admission c where c.retired=false and c.discharged=true and ((c.bhtNo) like '%" + query.toUpperCase() + "%' or (c.patient.person.name) like '%" + query.toUpperCase() + "%') order by c.bhtNo";
//            ////// // System.out.println(sql);
//            suggestions = getFacade().findByJpql(sql, 20);
//        }
//        return suggestions;
//    }
    public void prepareAdd() {
        current = new Admission();
    }

    List<Admission> admissionsWithErrors;

//    public List<Admission> getAdmissionsWithErrors() {
//        String sql;
//        sql = "select p from Admission p where c.patient.retired=false "
//                + "and (c.patient.patient is null or c.patient.bhtNo is null)";
//        admissionsWithErrors = getFacade().findByJpql(sql, 20);
//        if (admissionsWithErrors == null) {
//            admissionsWithErrors = new ArrayList<>();
//        }
//        return admissionsWithErrors;
//    }
    public void setAdmissionsWithErrors(List<Admission> admissionsWithErrors) {
        this.admissionsWithErrors = admissionsWithErrors;
    }

    public List<Admission> completeBht(String query) {
        List<Admission> suggestions;
        String sql;
        if (query == null || query.trim().equals("")) {
            suggestions = new ArrayList<>();
        } else {
            sql = "select p from Admission p where c.patient.retired=false and (c.patient.bhtNo) like :q";
            ////// // System.out.println(sql);
            suggestions = getFacade().findByJpql(sql, java.util.Map.of("q", "%" + query.toUpperCase() + "%"), 20);
        }
        if (suggestions == null) {
            suggestions = new ArrayList<>();
        }
        return suggestions;
    }

    public List<PatientEncounter> completePatientEncounter(String query) {
        List<PatientEncounter> suggestions;
        String sql;
        if (query == null || query.trim().equals("")) {
            suggestions = new ArrayList<>();
        } else {
            sql = "select p from PatientEncounter p where c.patient.retired=false and (c.patient.bhtNo) like :q";
            ////// // System.out.println(sql);
            suggestions = patientEncounterFacade.findByJpql(sql, java.util.Map.of("q", "%" + query.toUpperCase() + "%"), 20);
        }
        if (suggestions == null) {
            suggestions = new ArrayList<>();
        }
        return suggestions;
    }

    public void delete() {

        if (getCurrent() != null) {
            Map<String, Object> before = admissionSnapshotMap(getCurrent());
            getCurrent().setRetired(true);
            getCurrent().setRetiredAt(new Date());
            getCurrent().setRetirer(getSessionController().getLoggedUser());
            getFacade().edit(getCurrent());
            auditService.logEncounterAudit(getCurrent(), "Admission Deleted",
                    before, admissionSnapshotMap(getCurrent()),
                    getSessionController().getLoggedUser());
            JsfUtil.addSuccessMessage("Deleted Successfully");
        } else {
            JsfUtil.addErrorMessage("Nothing to Delete");
        }
        prepereToAdmitNewPatient();
//        getItems();
        current = null;
        getCurrent();
    }

    public void setSelectedItems(List<Admission> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public String getSelectText() {
        return selectText;
    }

    public String navigateToAdmitFromMenu() {
        prepereToAdmitNewPatient();
        getCurrent().setPatient(getPatient());
        return "/inward/inward_admission";
    }

    public String navigateToAdmissionConfig() {
        return configOptionController.navigateToApplicationOptionsWithFilter("Admission");
    }

    public boolean isClaimableAllowed() {
        if (!configOptionApplicationController.getBooleanValueByKey("Inward Admission - Show Claimable Field", true)) {
            return false;
        }
        PaymentMethod pm = getCurrent() != null ? getCurrent().getPaymentMethod() : null;
        if (configOptionApplicationController.getBooleanValueByKey("Inward Admission - Enforce Claimable for Credit", false)) {
            // Credit is always locked at true; all other payment methods fall through to normal logic
            if (pm == PaymentMethod.Credit) {
                return false;
            }
        }
        if (configOptionApplicationController.getBooleanValueByKey("Inward Admission - Auto Mark Claimable for Credit Admissions", false)) {
            return true;
        }
        String claimableRequiredFor = configOptionApplicationController.getShortTextValueByKey(
                "Inward Admission - Claimable Required For", "Credit");
        if ("None".equalsIgnoreCase(claimableRequiredFor)) {
            return false;
        }
        if ("All".equalsIgnoreCase(claimableRequiredFor)) {
            return true;
        } else if ("Credit".equalsIgnoreCase(claimableRequiredFor)) {
            return pm == PaymentMethod.Credit;
        } else if ("Cash".equalsIgnoreCase(claimableRequiredFor)) {
            return pm == PaymentMethod.Cash;
        }
        return false;
    }

    public void prepereToAdmitNewPatient() {
        current = null;
        // A new admission starts with no appointment or reservation carried over from an
        // earlier Select / "To Admit"; otherwise updateAppointment() would link it. (#25707)
        appointmentBill = null;
        currentReservation = null;
        // The previous patient's allergies must not show on, or save with, the next admission.
        patientAllergies = null;
        currentPatientAllergy = null;
        patientRoom = null;
        items = null;
        bhtText = "";
        ageText = null;
        patientList = null;
        patientTabId = "tabNewPt";
        patientSearchTab = 0;
        selectText = "";
        selectedItems = null;
        patient = null;
        yearMonthDay = null;
        printPreview = false;
        encounterCreditCompanies = new ArrayList<>();
        encounterCreditCompany = new EncounterCreditCompany();
        showActiveAdmissionWarning = false;
        loadPendingAppointments();
        bhtNumberCalculation();
    }

    /** The Admit button of a family member: a new admission with that member as the patient. */
    public String toAdmitAMember(Patient member) {
        if (member == null) {
            JsfUtil.addErrorMessage("No patient selected");
            return "";
        }
        prepereToAdmitNewPatient();
        patientTabId = "tabSearchPt";
        patientSearchTab = 1;
        getCurrent();
        setPatient(member);
        setPatientDetailsEditable(member.getId() == null);
        return "/inward/inward_admission";
    }

    public void discharge() {
        if (getCurrent().getId() == null || getCurrent().getId() == 0) {
            JsfUtil.addSuccessMessage("No Patient Data Found");
        } else {
            Map<String, Object> before = new LinkedHashMap<>();
            Admission persisted = getEjbFacade().findWithoutCache(getCurrent().getId());
            if (persisted != null) {
                before.put("discharged", persisted.isDischarged());
                before.put("dateOfDischarge", persisted.getDateOfDischarge());
            }
            getCurrent().setDischarged(Boolean.TRUE);
            getCurrent().setDateOfDischarge(new Date());
            getEjbFacade().edit(current);
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("discharged", getCurrent().isDischarged());
            after.put("dateOfDischarge", getCurrent().getDateOfDischarge());
            auditService.logEncounterAudit(getCurrent(), "Discharge",
                    before, after, getSessionController().getLoggedUser());
        }

    }

    /** Returns false when the admission must stop: the patient is retired in the database, or the check failed (#26631). */
    private boolean savePatient() {
        if (patientRefused()) {
            return false;
        }
        return savePatientChecked();
    }

    /** Shows the refusal message and answers true when the patient must not be written (#26631). */
    private boolean patientRefused() {
        String refusal = InwardPatientGuard.refusalMessage(getPatientFacade(), getPatient());
        if (refusal != null) {
            JsfUtil.addErrorMessage(refusal);
            return true;
        }
        return false;
    }

    /** Writes the patient; the caller has already run the retired-patient check. */
    private boolean savePatientChecked() {
        String tc = sessionController.getApplicationPreference().getChangeTextCasesPatientName();
        String updatedPersonName = CommonFunctions.changeTextCases(getPatient().getPerson().getName(), tc);
        String updatedAddress = CommonFunctions.changeTextCases(getPatient().getPerson().getAddress(), tc);
        if (updatedPersonName != null) {
            getPatient().getPerson().setName(updatedPersonName);
        }
        if (updatedAddress != null) {
            getPatient().getPerson().setAddress(updatedAddress);
        }

        Person person = getPatient().getPerson();
        // DON'T set to null - keep reference throughout

        // Persist the "Mark as Foreigner" checkbox state onto the patient. This
        // marks a new (or existing) patient as a foreigner when checked, and
        // clears the flag when unchecked, keeping the record in sync with the UI.
        getPatient().getPerson().setForeigner(patientForiegner);

        // Save Person first (no flush yet)
        if (person != null) {
            person.setCreatedAt(Calendar.getInstance().getTime());
            person.setCreater(getSessionController().getLoggedUser());

            if (person.getId() != null) {
                getPersonFacade().edit(person);
            } else if (getPatient().getId() != null) {
                // Existing patient: the patient is merged below, so a new person is persisted here.
                // For a new patient, Patient.person is cascade = ALL and the patient's create saves
                // the person; persisting it here as well wrote a second PERSON row (#23900).
                getPersonFacade().create(person);
            }
        }

        // Save Patient with immediate flush (flushes both Person and Patient)
        getPatient().setCreatedAt(Calendar.getInstance().getTime());
        getPatient().setCreater(getSessionController().getLoggedUser());

        if (getPatient().getId() == null) {
            // Stamp the registration source once, on the brand-new patient being
            // admitted. A baby admission has already set NEWBORN; everything else
            // registered at admission time is an inward admission. (Issue #21181)
            //
            // Dual-write rule: when the admission is flagged On Admission Death and
            // the patient record is being created now, the patient's registration
            // channel is the posthumous admission itself. For patients that already
            // existed (getId() != null, handled in the else branch below) we never
            // touch registrationSource — their original channel is preserved.
            // (Issue #21182)
            if (getPatient().getRegistrationSource() == null) {
                if (getCurrent() != null
                        && getCurrent().getEncounterRegistrationFlag() == EncounterRegistrationFlag.ON_ADMISSION_DEATH) {
                    getPatient().setRegistrationSource(PatientRegistrationSource.ON_ADMISSION_DEATH);
                } else if (getCurrent() != null
                        && getCurrent().getEncounterRegistrationFlag() == EncounterRegistrationFlag.RAPID_TEMP_AE) {
                    // Rapid / Temp A&E: the patient physically walked in (arrived
                    // alive) — only their demographics are incomplete. The
                    // registrationSource records HOW the patient was registered
                    // (walk-in); the encounter flag records the temporary state.
                    // (Issue #21183)
                    getPatient().setRegistrationSource(PatientRegistrationSource.WALK_IN);
                } else {
                    getPatient().setRegistrationSource(PatientRegistrationSource.INWARD_ADMISSION);
                }
            }
            getPatientFacade().createAndFlush(getPatient());  // Immediate flush
        } else {
            getPatientFacade().editAndFlush(getPatient());    // Immediate flush
        }

        // Ensure the admission references the persisted patient
        if (getCurrent() != null) {
            getCurrent().setPatient(patient);
        }
        return true;
    }

    private void saveGuardian() {
        Person temG = getCurrent().getGuardian();
        if (temG == null) {
            return;
        }
        temG.setCreatedAt(Calendar.getInstance().getTime());
        temG.setCreater(getSessionController().getLoggedUser());

        if (temG.getId() == null || temG.getId() == 0) {
            getPersonFacade().create(temG);
        } else {
            getPersonFacade().edit(temG);
        }

    }

    /**
     * True (with a message) when the appointment this admission is for is no longer free in
     * the database: Completed or Cancelled (status or flags), or already linked to another
     * admission. Covers every way the appointment was picked (To Admit, table Select,
     * autocomplete), because it loads the appointment by the same bill that
     * {@link #updateAppointment()} links. Checked before anything is saved, so a refused save
     * writes nothing (#25930). No appointment bill (a walk-in) = nothing to check.
     *
     * @param conversion true only from saveConvertSelected: an appointment linked to the
     * non-BHT encounter being converted is then allowed
     */
    private boolean appointmentNoLongerPending(boolean conversion) {
        if (getAppointmentBill() == null) {
            return false;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("b", getAppointmentBill());
        Appointment stored = getAppointmentFacade().findFirstByJpql(
                "select s from Appointment s where s.retired=false and s.bill=:b", m);
        if (stored == null) {
            // The appointment was removed after it was selected; updateAppointment() would fail after the save
            JsfUtil.addErrorMessage("This appointment no longer exists. Select it again.");
            return true;
        }
        // Older rows may have no status; they count as used only through the flags
        boolean used = stored.getStatus() == AppointmentStatus.COMPLETE
                || stored.getStatus() == AppointmentStatus.CANCEL
                || stored.isAppointmentComplete()
                || stored.isAppointmentCancel();
        PatientEncounter linked = stored.getPatientEncounter();
        // Linked to this admission is fine; so is, in a conversion only, the non-BHT encounter being converted
        boolean linkedElsewhere = linked != null && linked.getId() != null
                && !linked.getId().equals(getCurrent() == null ? null : getCurrent().getId())
                && !(conversion && linked.getId().equals(currentNonBht == null ? null : currentNonBht.getId()));
        if (used || linkedElsewhere) {
            JsfUtil.addErrorMessage("This appointment was already used or cancelled. Select it again.");
            return true;
        }
        return false;
    }

    // State of the admitted appointment before this save changed it, so a save that is
    // rolled back after the appointment was linked can put it back (#25725).
    private Long appointmentBeforeSaveId;
    private PatientEncounter appointmentEncounterBeforeSave;
    private boolean appointmentCompleteBeforeSave;
    private Date appointmentCompleteAtBeforeSave;
    private WebUser appointmentCompleteByBeforeSave;
    private AppointmentStatus appointmentStatusBeforeSave;
    private Long reservationBeforeSaveId;
    private PatientEncounter reservationEncounterBeforeSave;

    /**
     * True (with a message) when the admission on the form was cancelled by a rolled-back
     * save (automatic admission charges failed). Saving again would write to that retired
     * admission and re-link the appointment to it, so staff must start a new admission.
     * (#25725)
     */
    private boolean admissionWasRolledBack() {
        if (getCurrent() != null && getCurrent().getId() != null && getCurrent().isRetired()) {
            JsfUtil.addErrorMessage("This admission was cancelled. Open Admit Patient again to retry.");
            return true;
        }
        return false;
    }

    /**
     * Records the appointment (and its room reservation) as they are before the save
     * writes anything. Called right after the checks, in both save paths.
     */
    private void snapshotAppointmentBeforeSave() {
        appointmentBeforeSaveId = null;
        reservationBeforeSaveId = null;
        if (getAppointmentBill() == null) {
            return;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("b", getAppointmentBill());
        Appointment apt = getAppointmentFacade().findFirstByJpql(
                "select s from Appointment s where s.retired=false and s.bill=:b", m);
        if (apt == null) {
            return;
        }
        appointmentBeforeSaveId = apt.getId();
        appointmentEncounterBeforeSave = apt.getPatientEncounter();
        appointmentCompleteBeforeSave = apt.isAppointmentComplete();
        appointmentCompleteAtBeforeSave = apt.getAppointmentCompleteAt();
        appointmentCompleteByBeforeSave = apt.getAppointmentCompleteBy();
        appointmentStatusBeforeSave = apt.getStatus();
        if (currentReservation != null && currentReservation.getId() != null
                && currentReservation.getAppointment() != null
                && apt.getId().equals(currentReservation.getAppointment().getId())) {
            Reservation stored = reservationFacade.find(currentReservation.getId());
            if (stored != null) {
                reservationBeforeSaveId = stored.getId();
                reservationEncounterBeforeSave = stored.getReservationEncounter();
            }
        }
    }

    /**
     * After a save is rolled back (the admission retired because automatic admission
     * charges failed), puts the appointment and its reservation back as they were
     * before the save, so the appointment can be selected and admitted again (#25725).
     * Only rows this save linked to the retired admission are touched.
     */
    private void restoreAppointmentAfterRolledBackSave(PatientEncounter retiredAdmission) {
        if (retiredAdmission == null || retiredAdmission.getId() == null) {
            return;
        }
        if (appointmentBeforeSaveId != null) {
            Appointment apt = getAppointmentFacade().find(appointmentBeforeSaveId);
            if (apt != null && apt.getPatientEncounter() != null
                    && retiredAdmission.getId().equals(apt.getPatientEncounter().getId())) {
                apt.setPatientEncounter(appointmentEncounterBeforeSave);
                apt.setAppointmentComplete(appointmentCompleteBeforeSave);
                apt.setAppointmentCompleteAt(appointmentCompleteAtBeforeSave);
                apt.setAppointmentCompleteBy(appointmentCompleteByBeforeSave);
                apt.setStatus(appointmentStatusBeforeSave);
                getAppointmentFacade().edit(apt);
            }
        }
        if (reservationBeforeSaveId != null) {
            Reservation res = reservationFacade.find(reservationBeforeSaveId);
            if (res != null && res.getReservationEncounter() != null
                    && retiredAdmission.getId().equals(res.getReservationEncounter().getId())) {
                res.setReservationEncounter(reservationEncounterBeforeSave);
                reservationFacade.edit(res);
            }
        }
        appointmentBeforeSaveId = null;
        reservationBeforeSaveId = null;
        // The appointment is pending again: show it on the Admit page list
        loadPendingAppointments();
    }

    /**
     * Validates the current admission for required fields and
     * configuration-based constraints.
     *
     * Checks admission type, payment method, admission date, credit company
     * details, room assignment, referring consultant, patient, and guardian
     * information as per application settings. Returns {@code true} if any
     * validation fails and an error message is added; otherwise, returns
     * {@code false}.
     *
     * @return {@code true} if validation errors are found; {@code false}
     * otherwise
     */
    private boolean errorCheck() {
        if (getCurrent().getAdmissionType() == null) {
            JsfUtil.addErrorMessage("Please select Admission Type");
            return true;
        }
        if (!isRapidTempAe() && getCurrent().getParentEncounter() == null && getCurrent().getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Select Paymentmethod");
            return true;
        }

        if (getCurrent().getDateOfAdmission() == null) {
            JsfUtil.addErrorMessage("Pleace Select Admitted Time");
            return true;
        }

        boolean showClaimable = configOptionApplicationController.getBooleanValueByKey(
                "Inward Admission - Show Claimable Field", true);
        if (showClaimable) {
            boolean enforceForCredit = configOptionApplicationController.getBooleanValueByKey(
                    "Inward Admission - Enforce Claimable for Credit", false);
            if (enforceForCredit && getCurrent().getPaymentMethod() == PaymentMethod.Credit) {
                getCurrent().setClaimable(true);
            }
            boolean autoMarkCredit = configOptionApplicationController.getBooleanValueByKey(
                    "Inward Admission - Auto Mark Claimable for Credit Admissions", false);
            boolean claimableAllowed = isClaimableAllowed();
            boolean creditEnforced = enforceForCredit && getCurrent().getPaymentMethod() == PaymentMethod.Credit;
            if (!autoMarkCredit && !creditEnforced && !claimableAllowed && getCurrent().isClaimable()) {
                getCurrent().setClaimable(false);
                JsfUtil.addErrorMessage("Claimable is not applicable for the selected payment method");
                return true;
            }
            if (!autoMarkCredit && !creditEnforced && claimableAllowed && !getCurrent().isClaimable()) {
                JsfUtil.addErrorMessage("Please mark the admission as Claimable");
                return true;
            }
        }

        if (getCurrent().getPaymentMethod() == PaymentMethod.Credit) {
            // Issue #26077: a company only selected in Company Name (not added with
            // Add Credit Company) must not be admitted; the admission's company
            // comes only from the added list.
            if (getEncounterCreditCompany().getInstitution() != null || getEncounterCreditCompanies().isEmpty()) {
                getCurrent().setCreditCompany(null);
                JsfUtil.addErrorMessage("Please click Add Credit Company, or clear the Company Name");
                return true;
            }

            if (!getEncounterCreditCompanies().isEmpty()) {
                EncounterCreditCompany tec = getEncounterCreditCompanies().get(0);
                getCurrent().setCreditCompany(tec.getInstitution());
                getCurrent().setCreditLimit(tec.getCreditLimit());
                getCurrent().setPolicyNo(tec.getPolicyNo());
                getCurrent().setReferanceNo(tec.getReferanceNo());

                for (EncounterCreditCompany ecc : getEncounterCreditCompanies()) {
                    if (configOptionApplicationController.getBooleanValueByKey("Inward Patient Admit - Credit Companies Require Reference Number", false)) {
                        if (ecc.getReferanceNo() == null || ecc.getReferanceNo().isEmpty()) {
                            JsfUtil.addErrorMessage("Please Add the Reference Number for " + ecc.getInstitution().getName() + " Company");
                            return true;
                        }
                    }
                }

                //TO Do - add other fields
            }

        }

        // Rapid / Temp A&E admissions skip the "room is required" check and the
        // MO-charge validation, but room occupancy is always enforced when a room
        // is voluntarily provided — an occupied room must never be double-assigned
        // regardless of admission type. (Issue #21183)
        // Baby admissions also skip the room requirement: the baby stays in the
        // mother's room, so a separate PatientRoom would double-charge the room fee.
        if (!isRapidTempAe() && !isBabyAdmission()) {
            if (getCurrent().getAdmissionType().isRoomChargesAllowed()) {
                if (getPatientRoom().getRoomFacilityCharge() == null) {
                    JsfUtil.addErrorMessage("Select Room ");
                    return true;
                }
            }
            if (sessionController.getApplicationPreference().isInwardMoChargeCalculateInitialTime()) {
                if (getPatientRoom().getRoomFacilityCharge().getTimedItemFee().getDurationDaysForMoCharge() == 0.0) {
                    JsfUtil.addErrorMessage("Plase Add Duration Days For Mo Charge");
                    return true;
                }
                if (getPatientRoom().getRoomFacilityCharge().getMoChargeForAfterDuration() == null) {
                    JsfUtil.addErrorMessage("Plase Add Charge for After Duration Days");
                    return true;
                }
                if (getPatientRoom().getRoomFacilityCharge().getMoChargeForAfterDuration().equals("") || getPatientRoom().getRoomFacilityCharge().getMoChargeForAfterDuration().equals(0.0)) {
                    JsfUtil.addErrorMessage("Plase Add Charge for After Duration Days");
                    return true;
                }
            }
        }

        // Occupancy check applies to every admission whenever a room is provided,
        // including Provisional Emergency admissions where room selection is optional.
        if (getPatientRoom().getRoomFacilityCharge() != null
                && getInwardBean().isRoomFilled(getPatientRoom().getRoomFacilityCharge().getRoom())) {
            JsfUtil.addErrorMessage("Select Empty Room");
            return true;
        }

        if (!isRapidTempAe()) {
            if (getCurrent().getReferringConsultant() == null) {
                JsfUtil.addErrorMessage("Please Select Referring Doctor");
                return true;
            }

            if (getCurrent().getOpdDoctor() == null) {
                JsfUtil.addErrorMessage("Please Select Medical Officer");
                return true;
            }
        }

        if (getCurrent().getPatient() == null) {
            JsfUtil.addErrorMessage("Select Patient");
            return true;
        }

        // Hard block on duplicate active admissions (Issue #23514). Runs
        // unconditionally here — not just from the main "Admit" button's
        // pre-check — so it also covers baby admission and OPD->Inward
        // conversion (both call saveSelected()/saveConvertSelected() directly,
        // skipping proceedWithAdmissionCheck()), and so there is no UI path
        // (including the soft-warning dialog's own "Yes, Proceed" button) that
        // can override it once the config option is enabled.
        if (configOptionApplicationController.getBooleanValueByKey(
                "Inward Admission - Enforce Hard Block on Duplicate Active Admission", false)
                && isPatientAlreadyAdmitted()) {
            JsfUtil.addErrorMessage("This patient already has an active (undischarged) admission. "
                    + "Discharge the existing admission before admitting again.");
            return true;
        }

        // The form can send an empty date box after an age was typed (#24928)
        Person admittedPerson = getCurrent().getPatient().getPerson();
        if (admittedPerson != null) {
            admittedPerson.fillDobFromAgeComponentsIfMissing();
        }

        // Rapid / Temp A&E admissions are admitted with incomplete demographics
        // by design; blank name/address are placeholder-filled and the required
        // patient-detail checks below are skipped. (Issue #21183)
        if (!isRapidTempAe() && configOptionApplicationController.getBooleanValueByKey("Patient Details Required in Patient Admission", false)) {
            // Each check below is independent of the others, so all of them are
            // evaluated and reported together instead of stopping at the first
            // miss — otherwise a form missing several fields takes one
            // submit/fix round-trip per field. (Issue #24564)
            boolean patientDetailsHasError = false;
            if (configOptionApplicationController.getBooleanValueByKey("Patient Title is Required in Patient Admission", false)) {
                if (getCurrent().getPatient().getPerson().getTitle() == null) {
                    JsfUtil.addErrorMessage("Patient Title is Required");
                    patientDetailsHasError = true;
                }
            }
            if (configOptionApplicationController.getBooleanValueByKey("Patient Gender is Required in Patient Admission", false)) {
                if (getCurrent().getPatient().getPerson().getSex() == null) {
                    JsfUtil.addErrorMessage("Patient Gender is Required");
                    patientDetailsHasError = true;
                }
            }
            if (configOptionApplicationController.getBooleanValueByKey("Patient Age is Required in Patient Admission", false)) {
                if (getCurrent().getPatient().getPerson().getDob() == null) {
                    JsfUtil.addErrorMessage("Patient Age is Required");
                    patientDetailsHasError = true;
                }
            }
            if (configOptionApplicationController.getBooleanValueByKey("Patient Name is Required in Patient Admission", false)) {
                if (getCurrent().getPatient().getPerson().getName() == null || getCurrent().getPatient().getPerson().getName().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Patient Name is Required");
                    patientDetailsHasError = true;
                }
            }
            if (configOptionApplicationController.getBooleanValueByKey("Patient Address is Required in Patient Admission", false)) {
                if (getCurrent().getPatient().getPerson().getAddress() == null || getCurrent().getPatient().getPerson().getAddress().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Patient Address is Required");
                    patientDetailsHasError = true;
                }
            }
            if (configOptionApplicationController.getBooleanValueByKey("Patient Area is Required in Patient Admission", false)) {
                if (getCurrent().getPatient().getPerson().getArea() == null || getCurrent().getPatient().getPerson().getArea().getName().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Patient Area is Required");
                    patientDetailsHasError = true;
                }
            }
            if (configOptionApplicationController.getBooleanValueByKey("Patient Mail is Required in Patient Admission", false)) {
                if (getCurrent().getPatient().getPerson().getEmail() == null || getCurrent().getPatient().getPerson().getEmail().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Patient Mail is Required");
                    patientDetailsHasError = true;
                }
            }
            // Baby admissions typically have no NIC of their own yet, so this
            // admission-specific NIC-required check is skipped for them. (Issue #22998)
            if (!isBabyAdmission() && !isNicExemptTitle() && configOptionApplicationController.getBooleanValueByKey("Patient NIC is Required in Patient Admission", false)) {
                if (getCurrent().getPatient().getPerson().getNic() == null || getCurrent().getPatient().getPerson().getNic().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Patient NIC is Required");
                    patientDetailsHasError = true;
                }
            }
            // Baby admissions typically have no phone number of their own yet either
            // (staff use the "Copy Address & Phone to Baby" button when one is needed),
            // so this admission-specific phone-required check is skipped for them too,
            // matching the NIC exemption above. (Issue #23509)
            if (!isBabyAdmission() && configOptionApplicationController.getBooleanValueByKey("Patient Phone Number is Required in Patient Admission", false)) {
                if (getCurrent().getPatient().getPerson().getPhone() == null || getCurrent().getPatient().getPerson().getPhone().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Patient Phone Number is Required");
                    patientDetailsHasError = true;
                }
            }
            if (patientDetailsHasError) {
                return true;
            }
        }

        if (birthDateMissing()) {
            return true;
        }

        // Credit admissions need a patient NIC on record. Deliberately kept outside
        // the "Patient Details Required" block above, and on its own inward-only
        // option, so enabling it neither drags in the other patient-detail checks
        // nor affects OPD/channelling. Any non-blank value (even "-") is accepted.
        // Baby and Rapid / Temp A&E admissions are exempt, matching the existing
        // NIC check. (Issue #23978)
        if (!isRapidTempAe() && !isBabyAdmission() && !isNicExemptTitle()
                && getCurrent().getPaymentMethod() == PaymentMethod.Credit
                && configOptionApplicationController.getBooleanValueByKey("Inward Admission - Patient NIC Required for Credit Admissions", false)) {
            Person person = getCurrent().getPatient().getPerson();
            if (person == null || person.getNic() == null || person.getNic().trim().isEmpty()) {
                JsfUtil.addErrorMessage("National ID Number is required for credit admissions. Enter the NIC, or '-' if not available.");
                return true;
            }
        }

        if (getCurrent().getAdmissionType().getAdmissionTypeEnum().equals(AdmissionTypeEnum.DayCase) && sessionController.getApplicationPreference().getApplicationInstitution().equals(ApplicationInstitution.Cooperative)) {
            if (getCurrent().getComments() == null || getCurrent().getComments().isEmpty()) {
                JsfUtil.addErrorMessage("Please Add Reference No");
                return true;
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("Inward Admission - Mandatory Fields Enabled", false)) {
            // Independent per-field checks — accumulate and report all of them
            // together rather than stopping at the first. (Issue #24564)
            boolean mandatoryFieldsHasError = false;
            if (configOptionApplicationController.getBooleanValueByKey("Inward Admission - Medical Officer Required", false)) {
                if (getCurrent().getOpdDoctor() == null) {
                    JsfUtil.addErrorMessage("Medical Officer is Required");
                    mandatoryFieldsHasError = true;
                }
            }
            if (configOptionApplicationController.getBooleanValueByKey("Inward Admission - Primary Reason Required", false)) {
                if (getCurrent().getPrimaryReason() == null) {
                    JsfUtil.addErrorMessage("Primary Reason is Required");
                    mandatoryFieldsHasError = true;
                }
            }
            if (configOptionApplicationController.getBooleanValueByKey("Inward Admission - Comments Required", false)) {
                if (getCurrent().getComments() == null || getCurrent().getComments().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Comments / Reference No is Required");
                    mandatoryFieldsHasError = true;
                }
            }
            if (!isRapidTempAe() && configOptionApplicationController.getBooleanValueByKey("Inward Admission - Referring Doctor Required", false)) {
                if (getCurrent().getReferringDoctor() == null) {
                    JsfUtil.addErrorMessage("Doctor who referred the patient is Required");
                    mandatoryFieldsHasError = true;
                }
            }
            if (!isRapidTempAe() && configOptionApplicationController.getBooleanValueByKey("Inward Admission - Referring Staff Required", false)) {
                if (getCurrent().getReferringStaff() == null) {
                    JsfUtil.addErrorMessage("Staff who referred the patient is Required");
                    mandatoryFieldsHasError = true;
                }
            }
            if (!isRapidTempAe() && configOptionApplicationController.getBooleanValueByKey("Inward Admission - Referral Institution Required", false)) {
                if (getCurrent().getReferredByInstitution() == null) {
                    JsfUtil.addErrorMessage("Referral Institution is Required");
                    mandatoryFieldsHasError = true;
                }
            }
            if (configOptionApplicationController.getBooleanValueByKey("Inward Admission - Workplace Required", false)) {
                if (getCurrent().getWorkplace() == null) {
                    JsfUtil.addErrorMessage("Workplace is Required");
                    mandatoryFieldsHasError = true;
                }
            }
            if (!isRapidTempAe() && configOptionApplicationController.getBooleanValueByKey("Inward Admission - Referral Number Required", false)) {
                if (getCurrent().getReferralId() == null || getCurrent().getReferralId().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Referral Number is Required");
                    mandatoryFieldsHasError = true;
                }
            }
            if (!isRapidTempAe() && configOptionApplicationController.getBooleanValueByKey("Patient Admit - Require Referred From in Patient Admission", false)) {
                if (getCurrent().getReferringMethod() == null || getCurrent().getReferringMethod().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Referred From is Required");
                    mandatoryFieldsHasError = true;
                }
            }
            if (mandatoryFieldsHasError) {
                return true;
            }
        }

        // Guardian per-field checks and the "patient NIC, else guardian NIC" rule live in
        // AdmissionGuardianRules so Edit Admission Details and "Mark as Verified" enforce
        // exactly the same configuration. Provisional Emergency admissions are exempt
        // here and are checked when the registration is marked complete. All problems are
        // reported together. (Issues #24564, #25032)
        if (!isRapidTempAe()) {
            List<String> guardianErrors = AdmissionGuardianRules.validate(getCurrent(), configOptionApplicationController);
            // Guardian name and NIC for Baby / Baby Of / Master titles and Claimable
            // admissions. Admit-time only (not shared with Edit Admission Details or
            // Mark as Verified). Messages already reported above are not repeated.
            // (Issue #25190)
            if (getCurrent().getEncounterRegistrationFlag() != EncounterRegistrationFlag.ON_ADMISSION_DEATH
                    && isGuardianNameAndNicRequiredForTitleOrClaimable()) {
                Person guardian = getCurrent().getGuardian();
                // "Guardian is Required" (existing option) already covers a missing guardian.
                boolean guardianAlreadyReportedMissing = guardian == null && guardianErrors.contains("Guardian is Required");
                if (!guardianAlreadyReportedMissing && (guardian == null || isBlank(guardian.getName()))) {
                    addErrorOnce(guardianErrors, "Guardian Name is Required");
                }
                if (!guardianAlreadyReportedMissing && (guardian == null || isBlank(guardian.getNic()))) {
                    addErrorOnce(guardianErrors, "Guardian NIC is Required");
                }
            }
            if (!guardianErrors.isEmpty()) {
                for (String guardianError : guardianErrors) {
                    JsfUtil.addErrorMessage(guardianError);
                }
                return true;
            }
        }

        return false;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static void addErrorOnce(List<String> errors, String message) {
        if (!errors.contains(message)) {
            errors.add(message);
        }
    }

    private static boolean isBabyOrMasterTitle(Title title) {
        return title == Title.Baby || title == Title.Baby_Of || title == Title.Master;
    }

    /**
     * @return {@code true} when the option to exempt the Baby, Baby Of and
     * Master titles from the patient NIC requirement is on and the patient has
     * one of those titles. (Issue #25189)
     */
    private boolean isNicExemptTitle() {
        if (getCurrent() == null || getCurrent().getPatient() == null || getCurrent().getPatient().getPerson() == null) {
            return false;
        }
        return isBabyOrMasterTitle(getCurrent().getPatient().getPerson().getTitle())
                && configOptionApplicationController.getBooleanValueByKey("Inward Admission - Exempt Baby, Baby Of and Master Titles from Patient NIC Requirement", false);
    }

    /**
     * @return {@code true} when the guardian name and NIC option is on and the
     * patient's title is Baby, Baby Of or Master, or the admission is
     * Claimable (Credit). (Issue #25190)
     */
    private boolean isGuardianNameAndNicRequiredForTitleOrClaimable() {
        if (!configOptionApplicationController.getBooleanValueByKey("Inward Admission - Require Guardian Name and NIC for Baby, Baby Of, Master Titles and Claimable Admissions", false)) {
            return false;
        }
        boolean titleMatches = getCurrent().getPatient() != null
                && getCurrent().getPatient().getPerson() != null
                && isBabyOrMasterTitle(getCurrent().getPatient().getPerson().getTitle());
        boolean claimable = getCurrent().isClaimable()
                || getCurrent().getPaymentMethod() == PaymentMethod.Credit;
        return titleMatches || claimable;
    }

    @Inject
    private InwardPaymentController inwardPaymentController;
    @Inject
    private InwardDepositController inwardDepositController;
    @EJB
    private AppointmentFacade appointmentFacade;
    @EJB
    private BillFacade billFacade;

    private void updateAppointment() {
        String sql = "Select s from Appointment s"
                + " where s.retired=false "
                + " and s.bill=:b ";
        HashMap hm = new HashMap();
        hm.put("b", getAppointmentBill());
        Appointment apt = getAppointmentFacade().findFirstByJpql(sql, hm);
        apt.setPatientEncounter(getCurrent());
        // A procedure appointment has no reservation, so the reservation block of save did
        // not complete it; complete it here the same way, or it stays Pending. (#25716)
        if (!apt.isAppointmentComplete() && apt.getStatus() != AppointmentStatus.COMPLETE) {
            apt.setAppointmentComplete(true);
            apt.setAppointmentCompleteAt(new Date());
            apt.setAppointmentCompleteBy(sessionController.getLoggedUser());
            apt.setStatus(AppointmentStatus.COMPLETE);
        }
        getAppointmentFacade().edit(apt);
        // The admitted appointment must drop off the Admit page list. (#25707)
        loadPendingAppointments();

    }

    // <editor-fold defaultstate="collapsed" desc="Appointment Deposit Conversion (Issue #22719)">
    /**
     * The appointment (linked via {@link Appointment#getPatientEncounter()})
     * whose deposit bill is pending conversion into an Inward Deposit for the
     * current admission. Populated by {@link #navigateToAppointmentDepositConversion()}.
     */
    private Appointment pendingAppointmentConversion;

    /** Id of the INWARD_APPOINTMENT_CANCEL_BILL created by the last conversion. */
    private Long lastConversionCancelBillId;

    /** Id of the INWARD_DEPOSIT bill created by the last conversion. */
    private Long lastConversionDepositBillId;

    /** Lazily-loaded, request-lifetime cache for {@link #getConversionCancelReceipt()}. */
    private InwardBillReceiptDTO conversionCancelReceipt;

    /** Lazily-loaded, request-lifetime cache for {@link #getConversionDepositReceipt()}. */
    private InwardBillReceiptDTO conversionDepositReceipt;

    public Appointment getPendingAppointmentConversion() {
        return pendingAppointmentConversion;
    }

    /**
     * Finds the appointment linked to this admission (via
     * {@code Appointment.patientEncounter}, set by {@link #updateAppointment()}
     * at admission time) whose bill is still an un-cancelled
     * INWARD_APPOINTMENT_BILL — i.e. its deposit has not yet been converted
     * into an Inward Deposit for this admission.
     */
    private Appointment findPendingAppointmentDepositConversion(PatientEncounter enc) {
        if (enc == null || enc.getId() == null) {
            return null;
        }
        String jpql = "select a from Appointment a "
                + " where a.retired = false "
                + " and a.patientEncounter = :enc "
                + " and a.bill is not null "
                + " and a.bill.billTypeAtomic = :bta "
                + " and a.bill.cancelled = false "
                // an appointment booked with no payment has no deposit to convert
                + " and a.bill.total > 0 ";
        HashMap<String, Object> m = new HashMap<>();
        m.put("enc", enc);
        m.put("bta", BillTypeAtomic.INWARD_APPOINTMENT_BILL);
        return getAppointmentFacade().findFirstByJpql(jpql, m);
    }

    /**
     * Drives the Inpatient Dashboard warning banner — true when this
     * admission has an appointment deposit that has not yet been converted
     * into an Inward Deposit.
     */
    public boolean isHasPendingAppointmentDepositConversion() {
        return findPendingAppointmentDepositConversion(current) != null;
    }

    public String navigateToAppointmentDepositConversion() {
        printPreview = false;
        if (!webUserController.hasPrivilege("InwardEditPaymentDetails")) {
            JsfUtil.addErrorMessage("You are not authorized to convert appointment deposits.");
            return "";
        }
        if (current == null) {
            JsfUtil.addErrorMessage("No Admission Selected");
            return "";
        }
        pendingAppointmentConversion = findPendingAppointmentDepositConversion(current);
        if (pendingAppointmentConversion == null) {
            JsfUtil.addErrorMessage("No pending appointment deposit found for this admission.");
            return "";
        }
        return "/inward/appointment_deposit_conversion?faces-redirect=true";
    }

    /**
     * Converts the linked appointment's deposit into this admission's Inward
     * Deposit: properly cancels the original INWARD_APPOINTMENT_BILL (via
     * {@link AppointmentController#cancelAppointmentBillForConversion}, the
     * same cancel-bill pattern used by {@code AppointmentController.cancelAppointment()})
     * and then creates a new INWARD_DEPOSIT bill for the same amount — same
     * re-pay call the old auto-conversion used, just now explicit and
     * user-triggered instead of silent (issue #22719).
     */
    public void convertAppointmentDepositToInwardDeposit() {
        if (!webUserController.hasPrivilege("InwardEditPaymentDetails")) {
            JsfUtil.addErrorMessage("You are not authorized to convert appointment deposits.");
            return;
        }
        if (pendingAppointmentConversion == null || pendingAppointmentConversion.getBill() == null) {
            JsfUtil.addErrorMessage("No appointment deposit to convert.");
            return;
        }
        // Re-validate against the current admission and re-check cancellation
        // status right before acting: current is @SessionScoped and could have
        // changed in another tab, and this also rejects a second click on an
        // already-converted deposit (its bill.cancelled is now true, so it no
        // longer matches).
        Appointment revalidated = findPendingAppointmentDepositConversion(current);
        if (revalidated == null || !revalidated.getId().equals(pendingAppointmentConversion.getId())) {
            JsfUtil.addErrorMessage("This appointment deposit conversion is no longer valid for the current admission. Please retry from the dashboard.");
            pendingAppointmentConversion = null;
            return;
        }
        pendingAppointmentConversion = revalidated;
        Bill originalBill = pendingAppointmentConversion.getBill();
        double amount = originalBill.getTotal();

        Bill cancelBill = appointmentController.cancelAppointmentBillForConversion(
                originalBill,
                pendingAppointmentConversion,
                "Converted to Inward Deposit on Admission — BHT " + getCurrent().getBhtNo());
        lastConversionCancelBillId = cancelBill.getId();

        PaymentMethod appointmentPaymentMethod = originalBill.getPaymentMethod() != null
                ? originalBill.getPaymentMethod()
                : getCurrent().getPaymentMethod();
        PaymentMethodData conversionPaymentMethodData = buildPaymentMethodDataFromOriginalPayment(originalBill, appointmentPaymentMethod, amount);
        // A NEW deposit bill: the session's deposit bill may already be saved (#25641).
        getInwardDepositController().makeNull();
        if (conversionPaymentMethodData != null) {
            getInwardDepositController().setPaymentMethodData(conversionPaymentMethodData);
        }
        getInwardDepositController().setPaymentMethod(appointmentPaymentMethod);
        getInwardDepositController().getCurrent().setPaymentMethod(appointmentPaymentMethod);
        getInwardDepositController().getCurrent().setPatientEncounter(current);
        getInwardDepositController().getCurrent().setTotal(amount);
        getInwardDepositController().pay();
        Long savedDepositBillId = getInwardDepositController().getCurrent().getId();
        if (savedDepositBillId == null) {
            getInwardDepositController().makeNull();
            pendingAppointmentConversion = null;
            JsfUtil.addErrorMessage("The inward deposit was not saved. The appointment deposit was not converted. Please check the appointment bill and the admission before trying again.");
            return;
        }
        lastConversionDepositBillId = savedDepositBillId;
        getInwardDepositController().makeNull();

        pendingAppointmentConversion = null;
        printPreview = true;
        JsfUtil.addSuccessMessage("Appointment deposit converted to Inward Deposit.");
    }

    /**
     * Print DTO for the INWARD_APPOINTMENT_CANCEL_BILL receipt from the most
     * recent {@link #convertAppointmentDepositToInwardDeposit()} call. Null
     * until a conversion has succeeded (see {@link #isPrintPreview()}).
     */
    public InwardBillReceiptDTO getConversionCancelReceipt() {
        if (lastConversionCancelBillId == null) {
            return null;
        }
        if (conversionCancelReceipt == null || !lastConversionCancelBillId.equals(conversionCancelReceipt.getBillId())) {
            conversionCancelReceipt = getBillFacade().findInwardBillReceiptDTO(lastConversionCancelBillId);
        }
        return conversionCancelReceipt;
    }

    /**
     * Print DTO for the INWARD_DEPOSIT receipt from the most recent
     * {@link #convertAppointmentDepositToInwardDeposit()} call. Null until a
     * conversion has succeeded (see {@link #isPrintPreview()}).
     */
    public InwardBillReceiptDTO getConversionDepositReceipt() {
        if (lastConversionDepositBillId == null) {
            return null;
        }
        if (conversionDepositReceipt == null || !lastConversionDepositBillId.equals(conversionDepositReceipt.getBillId())) {
            conversionDepositReceipt = getBillFacade().findInwardBillReceiptDTO(lastConversionDepositBillId);
        }
        return conversionDepositReceipt;
    }

    /**
     * Builds the {@link PaymentMethodData} needed by
     * {@link InwardPaymentController#pay()} so the new Inward Deposit
     * carries the same bank/cheque/reference details as the original
     * appointment deposit payment — e.g. a cheque given as "Sampath Bank
     * 1134" for the appointment must produce a new deposit payment that
     * also reads "Sampath Bank 1134", not just the same amount and payment
     * method. Returns {@code null} for {@code Cash} (no extra data needed)
     * and for methods with no original {@link Payment} row to copy from.
     * {@code PatientDeposit} is intentionally not handled here — reversing
     * and re-consuming deposit balance correctly needs its own dedicated
     * fix and was already unsupported by this conversion flow before this
     * method existed.
     */
    private PaymentMethodData buildPaymentMethodDataFromOriginalPayment(Bill originalBill, PaymentMethod method, double amount) {
        if (method == null || method == PaymentMethod.Cash) {
            return null;
        }
        List<Payment> originalPayments = billSearch.fetchBillPayments(originalBill);
        if (originalPayments == null || originalPayments.isEmpty()) {
            return null;
        }
        Payment original = originalPayments.get(0);

        PaymentMethodData pmd = new PaymentMethodData();
        ComponentDetail cd;
        switch (method) {
            case Card:
                cd = pmd.getCreditCard();
                cd.setInstitution(original.getBank());
                cd.setNo(original.getCreditCardRefNo());
                cd.setComment(original.getComments());
                cd.setTotalValue(amount);
                break;
            case Cheque:
                cd = pmd.getCheque();
                cd.setInstitution(original.getBank());
                cd.setNo(original.getChequeRefNo());
                cd.setDate(original.getChequeDate());
                cd.setComment(original.getComments());
                cd.setTotalValue(amount);
                break;
            case Slip:
                cd = pmd.getSlip();
                cd.setInstitution(original.getBank());
                cd.setDate(original.getChequeDate() != null ? original.getChequeDate() : original.getPaymentDate());
                cd.setReferenceNo(original.getReferenceNo());
                cd.setComment(original.getComments());
                cd.setTotalValue(amount);
                break;
            case ewallet:
                cd = pmd.getEwallet();
                cd.setInstitution(original.getBank());
                cd.setReferenceNo(original.getReferenceNo());
                cd.setReferralNo(original.getPolicyNo());
                cd.setComment(original.getComments());
                cd.setTotalValue(amount);
                break;
            case OnlineSettlement:
                cd = pmd.getOnlineSettlement();
                cd.setInstitution(original.getBank());
                cd.setReferenceNo(original.getReferenceNo());
                cd.setDate(original.getPaymentDate());
                cd.setComment(original.getComments());
                cd.setTotalValue(amount);
                break;
            default:
                return null;
        }
        pmd.setPaymentMethod(method);
        return pmd;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Pending appointments list on the Admit page (#25707)">
    private List<PendingAppointmentDTO> pendingAppointments;
    private String pendingAppointmentsGlobalFilter;

    /**
     * Loads the table shown on the Appointment tab of the Admit page: inward
     * appointments that are still pending, i.e. not retired or cancelled, bill
     * not cancelled or refunded, and not yet linked to an admission
     * ({@code Appointment.patientEncounter}, which {@link #updateAppointment()}
     * sets when the patient is admitted). Paid state is derived from the
     * appointment bill total, so unpaid (zero value) appointments are listed.
     * Called from the navigation methods and after an admission is saved.
     */
    public void loadPendingAppointments() {
        pendingAppointmentsGlobalFilter = null;
        String jpql = "select new com.divudi.core.data.dto.PendingAppointmentDTO("
                + " a.id, b.id, a.appointmentNumber, a.appointmentDate, a.appointmentTimeFrom,"
                + " p.person.title, p.person.name, p.person.mobile, i.name, b.total)"
                + " from Appointment a"
                + " join a.bill b"
                + " join a.patient p"
                + " left join a.item i"
                + " where a.retired = false"
                + " and a.appointmentCancel = false"
                + " and a.appointmentType = :type"
                + " and a.status = :status"
                + " and b.retired = false"
                + " and b.cancelled = false"
                + " and b.refunded = false"
                + " and a.patientEncounter is null"
                + " order by a.appointmentDate, a.appointmentTimeFrom, a.id";
        Map<String, Object> m = new HashMap<>();
        m.put("type", AppointmentType.IP_APPOINTMENT);
        m.put("status", AppointmentStatus.PENDING);
        List<PendingAppointmentDTO> list = new ArrayList<>();
        List<?> rows = getAppointmentFacade().findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);
        List<Long> appointmentIds = new ArrayList<>();
        Map<Long, PendingAppointmentDTO> byAppointment = new HashMap<>();
        for (Object o : rows) {
            PendingAppointmentDTO d = (PendingAppointmentDTO) o;
            list.add(d);
            appointmentIds.add(d.getAppointmentId());
            byAppointment.put(d.getAppointmentId(), d);
        }
        if (!appointmentIds.isEmpty()) {
            Map<String, Object> rm = new HashMap<>();
            rm.put("ids", appointmentIds);
            // Which appointments are room bookings is kept apart from the room name, so a
            // failed name lookup still labels the row Room (blank name), not Procedure.
            try {
                String bj = "select r.appointment.id from Reservation r"
                        + " where r.retired = false and r.room is not null"
                        + " and r.appointment.id in :ids";
                List<?> bookingRows = reservationFacade.findLightsByJpql(bj, rm, TemporalType.TIMESTAMP);
                for (Object o : bookingRows) {
                    PendingAppointmentDTO d = byAppointment.get((Long) o);
                    if (d != null) {
                        d.setRoomBooking(true);
                    }
                }
            } catch (Exception e) {
                // Display-only; never let this interrupt the admission save.
                logger.log(Level.WARNING, "Pending appointments: room booking lookup failed", e);
            }
            try {
                String rj = "select r.appointment.id, r.room.name from Reservation r"
                        + " where r.retired = false and r.room is not null"
                        + " and r.appointment.id in :ids";
                List<Object[]> roomRows = reservationFacade.findObjectsArrayByJpql(rj, rm, TemporalType.TIMESTAMP);
                for (Object[] r : roomRows) {
                    PendingAppointmentDTO d = byAppointment.get((Long) r[0]);
                    if (d != null) {
                        d.setRoomName((String) r[1]);
                    }
                }
            } catch (Exception e) {
                logger.log(Level.WARNING, "Pending appointments: room name lookup failed", e);
            }
        }
        pendingAppointments = list;
    }

    /**
     * Select button of the pending appointments table: same effect as picking
     * the appointment bill in the autocomplete ({@link #listnerForAppoimentSelect(Bill)}),
     * plus the reservation, so the room is pre-filled for room appointments.
     */
    public void selectPendingAppointment(Long billId) {
        if (billId == null) {
            return;
        }
        Bill b = getBillFacade().find(billId);
        if (b == null) {
            JsfUtil.addErrorMessage("Appointment not found");
            return;
        }
        // The list is a session-held snapshot: re-check against the database that the
        // appointment is still pending and not linked to an admission, otherwise
        // updateAppointment() would move the link away from another admission.
        String cj = "select count(a) from Appointment a"
                + " join a.bill b"
                + " where b.id = :billId"
                + " and a.retired = false"
                + " and a.appointmentCancel = false"
                + " and a.appointmentType = :type"
                + " and a.status = :status"
                + " and b.retired = false"
                + " and b.cancelled = false"
                + " and b.refunded = false"
                + " and a.patientEncounter is null";
        Map<String, Object> cm = new HashMap<>();
        cm.put("billId", billId);
        cm.put("type", AppointmentType.IP_APPOINTMENT);
        cm.put("status", AppointmentStatus.PENDING);
        long stillPending = getAppointmentFacade().findLongByJpql(cj, cm, TemporalType.TIMESTAMP);
        if (stillPending == 0L) {
            JsfUtil.addErrorMessage("This appointment is no longer pending (it was cancelled, refunded, or already admitted). The list has been refreshed.");
            loadPendingAppointments();
            return;
        }
        String rj = "select r from Reservation r where r.retired = false"
                + " and r.appointment.bill.id = :billId order by r.id desc";
        Map<String, Object> m = new HashMap<>();
        m.put("billId", billId);
        setCurrentReservation(reservationFacade.findFirstByJpql(rj, m));
        setAppointmentBill(b);
        // The table Select is an explicit choice of one appointment: drop what an earlier
        // Select (or the autocomplete) prefilled, otherwise the previous room, consultant
        // and admission type would stay and the admission would take the wrong reservation.
        if (getCurrent() != null) {
            getCurrent().setReferringConsultant(null);
            getCurrent().setAdmissionType(null);
        }
        if (getPatientRoom() != null) {
            getPatientRoom().setRoomFacilityCharge(null);
        }
        listnerForAppoimentSelect(b);
    }

    public List<PendingAppointmentDTO> getPendingAppointments() {
        if (pendingAppointments == null) {
            loadPendingAppointments();
        }
        return pendingAppointments;
    }

    public String getPendingAppointmentsGlobalFilter() {
        return pendingAppointmentsGlobalFilter;
    }

    public void setPendingAppointmentsGlobalFilter(String pendingAppointmentsGlobalFilter) {
        this.pendingAppointmentsGlobalFilter = pendingAppointmentsGlobalFilter;
    }
    // </editor-fold>

    public void listnerForAppoimentSelect(Bill ap) {
        if (ap == null) {
            return;
        }
        // currentReservation belongs to the appointment chosen from the pending table or
        // the calendar. If another appointment is picked now (autocomplete), drop it, or
        // save would link that reservation to this admission and complete the wrong
        // appointment. The matching bill (table Select, calendar To Admit) keeps it. (#25707)
        if (currentReservation != null
                && (currentReservation.getAppointment() == null
                || currentReservation.getAppointment().getBill() == null
                || !currentReservation.getAppointment().getBill().equals(ap))) {
            currentReservation = null;
        }
        setPatient(ap.getPatient());
        prefillAdmissionFromAppointment(ap);
    }

    /**
     * Pre-fills the admission form from the appointment being admitted so staff
     * do not have to re-key what the appointment already captured. (#23620)
     *
     * <ul>
     *   <li>Consultant &larr; the appointment bill's referring doctor.</li>
     *   <li>Room &larr; the reservation's room, when the reservation is a room
     *       reservation and that room is still vacant.</li>
     *   <li>Admission Type &larr; the single {@link AdmissionType} whose fixed
     *       {@code roomFacilityCharge} is that room, and only when exactly one
     *       matches - otherwise it is left for staff to choose.</li>
     * </ul>
     *
     * Every field is only set when it is currently empty, so this never
     * overrides a value staff have already entered.
     */
    private void prefillAdmissionFromAppointment(Bill appointmentBill) {
        if (getCurrent() == null) {
            return;
        }
        if (getCurrent().getReferringConsultant() == null && appointmentBill.getReferredBy() != null) {
            getCurrent().setReferringConsultant(appointmentBill.getReferredBy());
        }
        Reservation res = getCurrentReservation();
        // currentReservation is @SessionScoped and is NOT set by every caller of
        // this listener (the admission form's own "Appointment" search tab calls
        // it without a reservation). Only trust it for the room / admission-type
        // prefill when it actually belongs to the appointment being admitted -
        // otherwise a stale reservation from an earlier, abandoned calendar
        // "To Admit" click would apply the wrong room. (#23620)
        if (res == null || res.getRoom() == null
                || res.getAppointment() == null || res.getAppointment().getBill() == null
                || !res.getAppointment().getBill().equals(appointmentBill)) {
            return;
        }
        RoomFacilityCharge reservedRoom = res.getRoom();
        if (reservedRoom.getRoom() != null && getInwardBean().isRoomFilled(reservedRoom.getRoom())) {
            // Reserved room has since been taken - leave selection to staff.
            return;
        }
        if (getPatientRoom() != null && getPatientRoom().getRoomFacilityCharge() == null) {
            getPatientRoom().setRoomFacilityCharge(reservedRoom);
        }
        if (getCurrent().getAdmissionType() == null) {
            AdmissionType matchedType = null;
            int matchCount = 0;
            for (AdmissionType at : admissionTypeController.getItems()) {
                if (reservedRoom.equals(at.getRoomFacilityCharge())) {
                    matchedType = at;
                    matchCount++;
                }
            }
            if (matchCount == 1) {
                getCurrent().setAdmissionType(matchedType);
            }
        }
    }

    @Inject
    private InwardBeanController inwardBean;

    public void addPatientRoom() {
        PatientRoom currentPatientRoom = getInwardBean().savePatientRoom(getPatientRoom(), null, getPatientRoom().getRoomFacilityCharge(), getCurrent(), getCurrent().getDateOfAdmission(), getSessionController().getLoggedUser());
        getCurrent().setCurrentPatientRoom(currentPatientRoom);
        getFacade().edit(getCurrent());
        JsfUtil.addSuccessMessage("Patient room added");
    }

    public void updateSelected() {
        if (current == null) {
            JsfUtil.addErrorMessage("No Admission");
            return;
        }
        getFacade().edit(current);
        JsfUtil.addSuccessMessage("Updated");
    }

    public void addPatient() {
        if (current == null) {
            JsfUtil.addErrorMessage("No Admission");
            return;
        }
        Person p = new Person();
        // Saved by the patient's create below (Patient.person is cascade = ALL, #23900).
        Patient pt = new Patient();
        patientDetailsEditable = true;
        pt.setPerson(p);
        pt.setRegistrationSource(PatientRegistrationSource.INWARD_ADMISSION);
        getPatientFacade().create(pt);
        getCurrent().setPatient(pt);
        getFacade().edit(current);
        JsfUtil.addSuccessMessage("Patient Added. Go to Edit BHT and edit. ALso add a patient room");

    }

    public void addGuardian() {
        if (current == null) {
            JsfUtil.addErrorMessage("No Admission");
            return;
        }
        Person p = new Person();
        getPersonFacade().create(p);
        getCurrent().setGuardian(p);
        JsfUtil.addSuccessMessage("Patient Added. Go to Edit BHT and edit. ALso add a patient room");

    }

    public void updateBHTNo() {
        if (current.getBhtNo() == null || current.getBhtNo().isEmpty()) {
            JsfUtil.addErrorMessage("BHT NO");
            return;
        }
        if (patientRoom.getRoomFacilityCharge() == null) {
            JsfUtil.addErrorMessage("Room...");
            return;
        }
        if (current.getAdmissionType() == null) {
            JsfUtil.addErrorMessage("Admission Type.");
            return;
        }
        String oldBhtNo = null;
        Long oldBhtLong = null;
        if (current.getId() != null) {
            HashMap<String, Object> bhtParams = new HashMap<>();
            bhtParams.put("id", current.getId());
            List<String> persisted = getFacade().findString(
                    "select a.bhtNo from Admission a where a.id=:id", bhtParams);
            if (persisted != null && !persisted.isEmpty()) {
                oldBhtNo = persisted.get(0);
            }
            List<Long> persistedBhtLong = getFacade().findLongList(
                    "select a.bhtLong from Admission a where a.id=:id", bhtParams);
            if (persistedBhtLong != null && !persistedBhtLong.isEmpty()) {
                oldBhtLong = persistedBhtLong.get(0);
            }
        }
        addPatient();
        addGuardian();
        addPatientRoom();
        getFacade().edit(current);
        if ((oldBhtNo != null && !oldBhtNo.equals(current.getBhtNo()))
                || (oldBhtLong == null ? current.getBhtLong() != 0 : oldBhtLong.longValue() != current.getBhtLong())) {
            Map<String, Object> before = new LinkedHashMap<>();
            before.put("bhtNo", oldBhtNo);
            before.put("bhtLong", oldBhtLong);
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("bhtNo", current.getBhtNo());
            after.put("bhtLong", current.getBhtLong());
            auditService.logEncounterAudit(current, "BHT Number Changed",
                    before, after, getSessionController().getLoggedUser());
        }
        current = new Admission();
        patientRoom = new PatientRoom();
    }

    /**
     * Checks whether the current patient already has an active (undischarged)
     * admission.
     *
     * @return true if an active admission exists for the patient
     */
    private boolean isPatientAlreadyAdmitted() {
        if (getCurrent().getPatient() == null) {
            return false;
        }
        String jpql = "SELECT COUNT(a) FROM Admission a "
                + "WHERE a.patient = :patient "
                + "AND a.retired = false "
                + "AND a.discharged = false";
        HashMap<String, Object> params = new HashMap<>();
        params.put("patient", getCurrent().getPatient());
        // Editing/re-saving an admission that is itself the active one must not
        // flag itself as a duplicate of itself. (Issue #23514)
        if (getCurrent().getId() != null) {
            jpql += " AND a.id != :currentAdmissionId";
            params.put("currentAdmissionId", getCurrent().getId());
        }
        long count = getFacade().findLongByJpql(jpql, params);
        return count > 0;
    }

    public boolean isShowActiveAdmissionWarning() {
        return showActiveAdmissionWarning;
    }

    /**
     * Server round-trip for the {@code dlgActiveAdmission} "Cancel" button so the
     * session-scoped {@link #showActiveAdmissionWarning} flag is actually cleared
     * — a purely client-side {@code hide()} would leave it {@code true} and the
     * dialog would reappear on the next unrelated full postback of this form.
     * (Issue #23514)
     */
    public void cancelActiveAdmissionWarning() {
        showActiveAdmissionWarning = false;
    }

    /**
     * Called by the "Admit" button (AJAX). If the patient already has an active
     * (undischarged) admission, shows a warning dialog. Otherwise proceeds with
     * the normal save.
     */
    public void checkBeforeAdmit() {
        // Standard admission flow — explicitly stamp STANDARD so a prior click on
        // the "On Admission Death" button on the same form does not leak its flag
        // into a subsequent normal admit. (Issue #21182)
        getCurrent().setEncounterRegistrationFlag(EncounterRegistrationFlag.STANDARD);
        proceedWithAdmissionCheck();
    }

    /**
     * Entry point for the secondary "On Admission Death" button. Flags the
     * encounter as {@link EncounterRegistrationFlag#ON_ADMISSION_DEATH} before
     * running the same pre-admission checks and save flow. The dual-write of
     * {@code patient.registrationSource} for brand-new patients happens in
     * {@link #savePatient()}. (Issue #21182)
     */
    public void checkBeforeAdmitOnAdmissionDeath() {
        getCurrent().setEncounterRegistrationFlag(EncounterRegistrationFlag.ON_ADMISSION_DEATH);
        proceedWithAdmissionCheck();
    }

    /**
     * Entry point for the secondary "Rapid / Temp Admit (A&E)" button. Intended
     * for emergency / A&E admissions where full demographics are not yet
     * available. Flags the encounter as
     * {@link EncounterRegistrationFlag#RAPID_TEMP_AE}, fills any blank patient
     * name/address with configurable placeholders, and bypasses the demographic
     * validations in {@link #errorCheck()} so the patient can be admitted
     * immediately. Demographics are completed later from the inpatient
     * dashboard. The patient's {@code registrationSource} is stamped
     * {@link PatientRegistrationSource#WALK_IN} in {@link #savePatient()} — the
     * patient physically arrived; only their details are incomplete.
     * (Issue #21183)
     */
    public void checkBeforeAdmitRapidTempAe() {
        getCurrent().setEncounterRegistrationFlag(EncounterRegistrationFlag.RAPID_TEMP_AE);
        // Placeholders are applied later in saveSelected(), only after the
        // non-demographic validations pass, so a failed/aborted admit never
        // mutates the patient and the placeholders cannot leak into a
        // subsequent standard admission. (Issue #21183)
        proceedWithAdmissionCheck();
    }

    /**
     * Fills blank patient name/address with site-configurable placeholders so a
     * Rapid / Temp A&E admission can proceed without demographic verification.
     * NIC, phone and other identifiers are intentionally left untouched (never
     * faked) — they are completed later. Called from {@link #saveSelected()}
     * only after {@link #errorCheck()} has passed. (Issue #21183)
     */
    private void applyRapidTempPlaceholders() {
        if (getCurrent() == null || getCurrent().getPatient() == null) {
            return;
        }
        Person person = getCurrent().getPatient().getPerson();
        if (person == null) {
            return;
        }
        if (person.getName() == null || person.getName().trim().isEmpty()) {
            person.setName(configOptionApplicationController.getShortTextValueByKey(
                    "Inward Admission - Rapid Temp A&E Placeholder Name", "Unidentified Patient"));
        }
        if (person.getAddress() == null || person.getAddress().trim().isEmpty()) {
            person.setAddress(configOptionApplicationController.getShortTextValueByKey(
                    "Inward Admission - Rapid Temp A&E Placeholder Address", "Unknown"));
        }
    }

    /**
     * @return {@code true} when the current encounter is being admitted as a
     * Rapid / Temp A&E registration, for which demographic-required validations
     * are skipped. (Issue #21183)
     */
    private boolean isRapidTempAe() {
        return getCurrent() != null
                && getCurrent().getEncounterRegistrationFlag() == EncounterRegistrationFlag.RAPID_TEMP_AE;
    }

    /**
     * An admission needs a birth date, and no option switches this off: an age of
     * 0 years, 0 months and 0 days writes no birth date, so staff select the date
     * of a newborn. A Rapid / Temp A&E admission is exempt, because its patient
     * details are completed later. (Issue #27434)
     *
     * @return {@code true} when the admission is refused, with the message shown
     */
    boolean birthDateMissing() {
        if (isRapidTempAe()) {
            return false;
        }
        Person person = getCurrent().getPatient().getPerson();
        if (person != null && person.getDob() != null) {
            return false;
        }
        JsfUtil.addErrorMessage("Select the birth date");
        return true;
    }

    /**
     * @return {@code true} when the current encounter is a baby admission
     * (i.e. it has a parent encounter). Babies stay in the mother's room, so
     * room selection is optional for them (#9900).
     */
    private boolean isBabyAdmission() {
        return getCurrent() != null && getCurrent().getParentEncounter() != null;
    }

    /**
     * Clears the {@link EncounterRegistrationFlag#RAPID_TEMP_AE} flag once staff
     * have completed the patient's demographics, returning the encounter to
     * {@link EncounterRegistrationFlag#STANDARD}. (Issue #21183)
     */
    public void markRapidTempAdmissionComplete() {
        if (getCurrent() == null) {
            JsfUtil.addErrorMessage("No admission selected");
            return;
        }
        // A provisional admission skips the guardian checks at admit time so the emergency
        // path stays fast. When this option is on, they are enforced here, before the
        // registration can be marked complete. (Issue #25032)
        if (configOptionApplicationController.getBooleanValueByKey(
                "Inward Admission - Enforce Guardian Checks When Marking Provisional Emergency Complete", false)) {
            List<String> guardianErrors = AdmissionGuardianRules.validate(getCurrent(), configOptionApplicationController);
            if (!guardianErrors.isEmpty()) {
                for (String guardianError : guardianErrors) {
                    JsfUtil.addErrorMessage(guardianError);
                }
                JsfUtil.addErrorMessage("The registration was not marked as complete. "
                        + "Add the missing details (Edit Admission Details) and try again.");
                return;
            }
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("registrationFlag", getCurrent().getEncounterRegistrationFlag());
        getCurrent().setEncounterRegistrationFlag(EncounterRegistrationFlag.STANDARD);
        getFacade().edit(getCurrent());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("registrationFlag", getCurrent().getEncounterRegistrationFlag());
        auditService.logEncounterAudit(getCurrent(), "Rapid Temp Admission Completed",
                before, after, getSessionController().getLoggedUser());
        JsfUtil.addSuccessMessage("Registration marked as complete.");
    }

    /**
     * Snapshot of the audit-relevant admission fields, used as before/after
     * JSON for admission-lifecycle audit events (#22235).
     */
    private Map<String, Object> admissionSnapshotMap(Admission a) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (a == null) {
            return m;
        }
        m.put("encounterID", a.getId());
        m.put("bhtNo", a.getBhtNo());
        m.put("encounterType", a.getEncounterType());
        m.put("admissionType", a.getAdmissionType() != null ? a.getAdmissionType().getName() : null);
        m.put("dateOfAdmission", a.getDateOfAdmission());
        m.put("paymentMethod", a.getPaymentMethod());
        m.put("creditCompany", a.getCreditCompany() != null ? a.getCreditCompany().getName() : null);
        m.put("registrationFlag", a.getEncounterRegistrationFlag());
        m.put("retired", a.isRetired());
        if (a.getReferringConsultant() != null) {
            m.put("consultant", a.getReferringConsultant().toString());
        }
        if (a.getOpdDoctor() != null) {
            m.put("medicalOfficer", a.getOpdDoctor().toString());
        }
        if (a.getDepartment() != null) {
            m.put("department", a.getDepartment().getName());
        }
        if (a.getPatient() != null) {
            m.put("patient_ID", a.getPatient().getId());
            if (a.getPatient().getPerson() != null) {
                m.put("patient_name", a.getPatient().getPerson().getName());
            }
        }
        if (a.getGuardian() != null) {
            m.put("guardian_name", a.getGuardian().getName());
        }
        if (a.getParentEncounter() != null) {
            m.put("parentEncounter_bhtNo", a.getParentEncounter().getBhtNo());
        }
        return m;
    }

    private void proceedWithAdmissionCheck() {
        showActiveAdmissionWarning = false;
        // Hard block (Issue #23514): errorCheck() enforces this unconditionally
        // on every save path (including the dialog's own "Yes, Proceed" button),
        // so when it's on there's no need for — and no correct way to show — the
        // soft-warning dialog first. Let saveSelected() -> errorCheck() reject it
        // with a proper error message instead.
        boolean hardBlockEnabled = configOptionApplicationController.getBooleanValueByKey(
                "Inward Admission - Enforce Hard Block on Duplicate Active Admission", false);
        if (!hardBlockEnabled && getCurrent().getPatient() != null && isPatientAlreadyAdmitted()) {
            showActiveAdmissionWarning = true;
        } else {
            saveSelected();
        }
    }

    public void saveSelected() {
        // Reached either past the duplicate-admission gate (proceedWithAdmissionCheck)
        // or via the warning dialog's own "Yes, Proceed" override — either way that
        // check is settled for this attempt, so clear it now rather than only on
        // success. Otherwise an unrelated errorCheck() failure below (e.g. missing
        // Payment Method) leaves the flag true and the dialog reappears on the
        // update="@form" response, on top of the real validation error. (Issue #23514,
        // CodeRabbit review on PR #23565)
        showActiveAdmissionWarning = false;
        if (admittingProcessStarted) {
            JsfUtil.addErrorMessage("Admittin process already started.");
            return;
        }
        if (admissionWasRolledBack()) {
            return;
        }

        if (getPatient() != null && getPatient().getId() != null && getPatient().isBlacklisted()) {
            JsfUtil.addErrorMessage("This patient is blacklisted from the system.");
            return;
        }

        patientMobileChangeGuard.applyRule(getPatient());

        admittingProcessStarted = true;

        // Auto-mark claimable for Credit admissions (server-side safety net)
        if (configOptionApplicationController.getBooleanValueByKey(
                "Inward Admission - Auto Mark Claimable for Credit Admissions", false)
                && getCurrent().getPaymentMethod() == PaymentMethod.Credit) {
            getCurrent().setClaimable(true);
        }

        if (errorCheck()) {
            admittingProcessStarted = false;
            return;
        }
        try {
            if (appointmentNoLongerPending(false)) {
                admittingProcessStarted = false;
                return;
            }
            snapshotAppointmentBeforeSave();
        } catch (RuntimeException ex) {
            // A failed appointment lookup must not leave the busy flag set, or every
            // later save is refused as "already started". Nothing is written yet.
            logger.log(Level.SEVERE, "Appointment check before admission save failed", ex);
            JsfUtil.addErrorMessage("Could not check the appointment. Please try again.");
            admittingProcessStarted = false;
            return;
        }
        // Rapid / Temp A&E: now that all non-demographic validations have
        // passed and we are committed to saving, backfill the placeholder
        // demographics. Doing it here (rather than at button-click time) keeps
        // the patient untouched on a failed admit and prevents the placeholders
        // from leaking into a standard admission. (Issue #21183)
        // Refuse a retired patient before the placeholders change the screen values (#26631).
        if (patientRefused()) {
            admittingProcessStarted = false;
            return;
        }
        if (isRapidTempAe()) {
            applyRapidTempPlaceholders();
        }
        final boolean isNewAdmission = getCurrent().getId() == null || getCurrent().getId() <= 0;
        if (!savePatientChecked()) {
            admittingProcessStarted = false;
            return;
        }
        savePatientAllergies();
        saveGuardian();
        boolean bhtCanBeEdited = configOptionApplicationController.getBooleanValueByKey("BHT Number can be edited at the time of admission");
        // Compare against the snapshot taken when the form loaded, not a fresh
        // peek — the counter may have moved on since then (another admission
        // saved while this form sat open), which would make an untouched
        // field look like a manual override and bypass the counter/lock,
        // silently colliding with a number already issued elsewhere. (#22583)
        boolean userOverrodeBht = bhtCanBeEdited && bhtText != null && !bhtText.trim().isEmpty()
                && !bhtText.trim().equals(suggestedBhtAtLoad.trim());

        long oldBhtLong = getCurrent().getBhtLong();
        String oldBhtNo = getCurrent().getBhtNo();

        if (userOverrodeBht) {
            // Staff-entered value — do not draw a counter number, do not touch bhtLong.
            getCurrent().setBhtNo(bhtText);
        } else {
            String generatedBht = getInwardBean().getBhtText(getCurrent().getAdmissionType()); // mutates, only when it will be used
            bhtText = generatedBht;
            getCurrent().setBhtNo(bhtText);
            if (getInwardBean().getLastGeneratedBhtLong() != null) {
                getCurrent().setBhtLong(getInwardBean().getLastGeneratedBhtLong());
            }
        }

        getCurrent().setPaymentScheme(paymentScheme);
        getCurrent().setForiegner(patientForiegner);

        if (getCurrent().getId() != null && getCurrent().getId() > 0) {
            getFacade().edit(getCurrent());
            JsfUtil.addSuccessMessage("Updated Successfully.");
        } else {
            getCurrent().setCreatedAt(new Date());
            getCurrent().setCreater(getSessionController().getLoggedUser());
            getCurrent().setInstitution(sessionController.getInstitution());
            getCurrent().setDepartment(sessionController.getDepartment());
            getFacade().create(getCurrent());
        }

        // Logged after create()/edit() so getCurrent().getId() is populated and the
        // audit event can be traced back to this admission (objectId/patientEncounterId).
        if ((oldBhtNo == null ? getCurrent().getBhtNo() != null : !oldBhtNo.equals(getCurrent().getBhtNo()))
                || oldBhtLong != getCurrent().getBhtLong()) {
            Map<String, Object> before = new LinkedHashMap<>();
            before.put("bhtNo", oldBhtNo);
            before.put("bhtLong", oldBhtLong);
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("bhtNo", getCurrent().getBhtNo());
            after.put("bhtLong", getCurrent().getBhtLong());
            auditService.logEncounterAudit(getCurrent(), "BHT Number Assigned", before, after,
                    getSessionController().getLoggedUser());
        }

        // Held outside the room block so the automatic admission charges below can
        // retire it if they fail - a room-less Rapid / Temp A&E admission simply
        // leaves it null. (Issue #23594)
        PatientRoom createdPatientRoom = null;

        // Only create a PatientRoom record when a facility charge is actually selected.
        // For Rapid / Temp A&E admissions the room validation is skipped, so
        // getRoomFacilityCharge() may be null; attempting to save it would NPE. (Issue #21183)
        if (getPatientRoom().getRoomFacilityCharge() != null) {
            PatientRoom currentPatientRoom = new PatientRoom();
            // Room is always fully set up (charges, admittedAt, admitted=true) at admission
            // time, regardless of the "simultaneous processes" config — that config only
            // controls whether a nurse handover request is also created below (Issue #23145).
            currentPatientRoom = getInwardBean().savePatientRoom(getPatientRoom(), null, getPatientRoom().getRoomFacilityCharge(), getCurrent(), getCurrent().getDateOfAdmission(), getSessionController().getLoggedUser(), true);
            getCurrent().setRoomAdmitted(true);
            createdPatientRoom = currentPatientRoom;

            getCurrent().setCurrentPatientRoom(currentPatientRoom);

            if (getCurrent().getInpatientPackage() != null) {
                // The admission and room above were each already committed in their
                // own EJB transaction (this controller is a CDI bean, not itself
                // transactional). applyPackageToAdmission runs in a further, separate
                // transaction, so a failure here cannot be rolled back by the
                // container - it would otherwise leave a package-linked admission
                // with none of its locked billing rows. Compensate explicitly by
                // retiring what was just created and surfacing a clear error instead.
                try {
                    getInpatientPackageApplicationBean().applyPackageToAdmission(
                            getCurrent(), currentPatientRoom, getSessionController().getLoggedUser());
                } catch (RuntimeException ex) {
                    logger.log(Level.SEVERE, "Package application failed for admission " + getCurrent().getBhtNo(), ex);
                    Date now = new Date();
                    currentPatientRoom.setRetired(true);
                    currentPatientRoom.setRetireComments("Auto-retired: package application failed - " + ex.getMessage());
                    currentPatientRoom.setRetirer(getSessionController().getLoggedUser());
                    currentPatientRoom.setRetiredAt(now);
                    patientRoomFacade.edit(currentPatientRoom);

                    getCurrent().setRetired(true);
                    getCurrent().setRetireComments("Auto-retired: package application failed - " + ex.getMessage());
                    getCurrent().setRetirer(getSessionController().getLoggedUser());
                    getCurrent().setRetiredAt(now);
                    getFacade().edit(getCurrent());

                    JsfUtil.addErrorMessage("Package could not be applied to this admission and it has been cancelled. Please retry. (" + ex.getMessage() + ")");
                    admittingProcessStarted = false;
                    return;
                }
            }

            if (!configOptionApplicationController.getBooleanValueByKey("Patient admission and room assignment are simultaneous processes.", true)
                    && currentPatientRoom != null && currentPatientRoom.getRoomFacilityCharge() != null) {
                PatientTransferRequest handoverRequest = new PatientTransferRequest();
                handoverRequest.setAdmission(getCurrent());
                handoverRequest.setFromPatientRoom(null);
                handoverRequest.setToRoomFacilityCharge(currentPatientRoom.getRoomFacilityCharge());
                handoverRequest.setStatus(TransferRequestStatus.PENDING);
                handoverRequest.setInitiatedAt(new Date());
                handoverRequest.setInitiatedBy(getSessionController().getLoggedUser());
                handoverRequest.setCreatedAt(new Date());
                handoverRequest.setCreater(getSessionController().getLoggedUser());
                patientTransferRequestFacade.create(handoverRequest);
            }
        }

        // Use the reservation only for the appointment actually being admitted; a stale
        // one (e.g. autocomplete cleared or changed after a table Select) is ignored. (#25707)
        boolean reservationMatchesAppointment = currentReservation != null
                && currentReservation.getAppointment() != null
                && currentReservation.getAppointment().getBill() != null
                && currentReservation.getAppointment().getBill().equals(getAppointmentBill());
        if (reservationMatchesAppointment) {
            System.out.println("DEBUG: currentReservation is not null. ID: " + currentReservation.getId());

            System.out.println("DEBUG: Setting encounterReservation on current Admission...");
            getCurrent().setEncounterReservation(currentReservation);
            System.out.println("DEBUG: Successfully set encounterReservation");

            System.out.println("DEBUG: Setting reservationEncounter on currentReservation...");
            currentReservation.setReservationEncounter(getCurrent());
            System.out.println("DEBUG: Successfully set reservationEncounter");

            System.out.println("DEBUG: Updating reservation in database...");
            reservationFacade.edit(currentReservation);
            System.out.println("DEBUG: Reservation updated successfully");

            System.out.println("DEBUG: Looking up appointment with ID: "
                    + (currentReservation.getAppointment() != null ? currentReservation.getAppointment().getId() : "Appointment is null"));

            Appointment apt = appointmentFacade.find(currentReservation.getAppointment().getId());

            if (apt != null) {
                System.out.println("DEBUG: Marking appointment as complete...");

                apt.setAppointmentComplete(true);
                System.out.println("DEBUG:   - AppointmentComplete set to true");

                apt.setAppointmentCompleteAt(new Date());
                System.out.println("DEBUG:   - AppointmentCompleteAt set to: " + apt.getAppointmentCompleteAt());

                apt.setAppointmentCompleteBy(sessionController.getLoggedUser());
                System.out.println("DEBUG:   - AppointmentCompleteBy set to user: "
                        + (sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getWebUserPerson().getName() : "null"));

                apt.setStatus(AppointmentStatus.COMPLETE);
                System.out.println("DEBUG:   - Status set to: " + AppointmentStatus.COMPLETE);

                System.out.println("DEBUG: Updating appointment in database...");
                appointmentFacade.edit(apt);

            } else {
            }
        } else {
        }

        getFacade().edit(getCurrent());

        // Issue #22719: Do NOT auto re-pay the appointment fee as a new Inward
        // Deposit here — that silently duplicated the payment (the appointment
        // bill was only ever flagged refunded=true, not properly cancelled, so
        // nothing offset the original INWARD_APPOINTMENT_BILL). Just link the
        // appointment to the new encounter; converting the appointment deposit
        // into an Inward Deposit is now an explicit, user-triggered action from
        // the Inpatient Dashboard (see navigateToAppointmentDepositConversion /
        // convertAppointmentDepositToInwardDeposit).
        if (getAppointmentBill() != null) {
            updateAppointment();
        }

        saveEncounterCreditCompanies(current);

        // Automatic admission charges — outside the room block on purpose, since a
        // room-less Rapid / Temp A&E admission still has to be charged. (Issue #23594)
        if (!applyAutomaticAdmissionCharges(createdPatientRoom)) {
            return;
        }

        if (isNewAdmission) {
            JsfUtil.addSuccessMessage("Patient admitted successfully with BHT No: " + getCurrent().getBhtNo());
            String auditTrigger = getCurrent().getParentEncounter() != null
                    ? "Baby Admission Created" : "Admission Created";
            auditService.logEncounterAudit(getCurrent(), auditTrigger,
                    null, admissionSnapshotMap(getCurrent()),
                    getSessionController().getLoggedUser());
        }

        // Save EncounterCreditCompanies
        // Need to create EncounterCredit
        admittingProcessStarted = false;
        currentReservation = null;
        appointmentBill = null;
        patientForiegner = false;
        printPreview = true;
    }

    public void saveConvertSelected() {
        if (admissionWasRolledBack()) {
            return;
        }
        if (errorCheck()) {
            return;
        }
        if (appointmentNoLongerPending(true)) {
            return;
        }
        snapshotAppointmentBeforeSave();
        Map<String, Object> conversionBefore = admissionSnapshotMap(getCurrentNonBht());
        if (!savePatient()) {
            return;
        }
        savePatientAllergies();
        saveGuardian();
        // Always reserve the next BHT number from the counter
        String generatedBht = getInwardBean().getBhtText(getCurrent().getAdmissionType());
        boolean bhtCanBeEdited = configOptionApplicationController.getBooleanValueByKey("BHT Number can be edited at the time of admission");
        if (bhtCanBeEdited && bhtText != null && !bhtText.trim().isEmpty()
                && !bhtText.trim().equals(generatedBht)) {
            // User explicitly overrode the BHT text — keep their value
        } else {
            bhtText = generatedBht;
        }
        getCurrent().setBhtNo(getBhtText());
        if (getInwardBean().getLastGeneratedBhtLong() != null) {
            getCurrent().setBhtLong(getInwardBean().getLastGeneratedBhtLong());
        }
        getCurrent().setPaymentScheme(paymentScheme);

        if (getCurrent().getId() != null && getCurrent().getId() > 0) {
            getFacade().edit(getCurrent());
            JsfUtil.addSuccessMessage("Updated Successfully.");
        } else {
            getCurrent().setCreatedAt(new Date());
            getCurrent().setCreater(getSessionController().getLoggedUser());
            getCurrent().setInstitution(sessionController.getInstitution());
            getCurrent().setDepartment(sessionController.getDepartment());
            getFacade().create(getCurrent());
        }

        // Held outside the room block so the automatic admission charges below can
        // retire it if they fail. (Issue #23594)
        PatientRoom createdPatientRoom = null;

        if (getCurrent().getAdmissionType().isRoomChargesAllowed() || getPatientRoom().getRoomFacilityCharge() != null) {
            PatientRoom currentPatientRoom = getInwardBean().savePatientRoom(getPatientRoom(), null, getPatientRoom().getRoomFacilityCharge(), getCurrent(), getCurrent().getDateOfAdmission(), getSessionController().getLoggedUser());
            getCurrent().setCurrentPatientRoom(currentPatientRoom);
            createdPatientRoom = currentPatientRoom;

            if (currentPatientRoom != null && currentPatientRoom.getRoomFacilityCharge() != null) {
                PatientTransferRequest handoverRequest = new PatientTransferRequest();
                handoverRequest.setAdmission(getCurrent());
                handoverRequest.setFromPatientRoom(null);
                handoverRequest.setToRoomFacilityCharge(currentPatientRoom.getRoomFacilityCharge());
                handoverRequest.setStatus(TransferRequestStatus.PENDING);
                handoverRequest.setInitiatedAt(new Date());
                handoverRequest.setInitiatedBy(getSessionController().getLoggedUser());
                handoverRequest.setCreatedAt(new Date());
                handoverRequest.setCreater(getSessionController().getLoggedUser());
                patientTransferRequestFacade.create(handoverRequest);
            }
        }

        getFacade().edit(getCurrent());

        // Issue #22719: see saveSelected() above — the automatic re-pay/refunded
        // flow was silently duplicating the appointment deposit. Only link the
        // appointment to the new encounter here; the deposit conversion is now
        // an explicit action from the Inpatient Dashboard.
        if (getAppointmentBill() != null) {
            updateAppointment();
        }

        saveEncounterCreditCompanies(current);

        // Automatic admission charges — same hook as saveSelected(). (Issue #23594)
        if (!applyAutomaticAdmissionCharges(createdPatientRoom)) {
            return;
        }

        JsfUtil.addSuccessMessage("Patient admitted successfully with BHT No: " + getCurrent().getBhtNo());

        getCurrentNonBht().setParentEncounter(current);
        getCurrentNonBht().setDischarged(true);
        getCurrentNonBht().setDateOfDischarge(new Date());
        getCurrentNonBht().setConvertedToAnotherEncounter(true);
        getFacade().edit(currentNonBht);
        currentNonBht = null;

        auditService.logEncounterAudit(getCurrent(), "Admission Type Converted",
                conversionBefore, admissionSnapshotMap(getCurrent()),
                getSessionController().getLoggedUser());

        // Save EncounterCreditCompanies
        // Need to create EncounterCredit
        currentReservation = null;
        appointmentBill = null;
        printPreview = true;
    }

    /**
     * Bills the configured automatic admission charges for the admission just
     * saved (issue #23594).
     *
     * <p>Compensating transaction, same pattern as the inpatient package
     * application above: this controller is a CDI bean and is not itself
     * transactional, so the admission and the room were each already committed
     * in earlier transactions. A failure here cannot be rolled back by the
     * container, and would otherwise leave a half-charged admission - so retire
     * what was created and surface a clear error instead.</p>
     *
     * @return {@code true} to carry on, {@code false} when the admission was
     * rolled back and the caller must stop
     */
    private boolean applyAutomaticAdmissionCharges(PatientRoom createdPatientRoom) {
        try {
            admissionChargeApplicationBean.applyAdmissionChargesToAdmission(
                    getCurrent(), getSessionController().getLoggedUser(), getSessionController().getDepartment());
            return true;
        } catch (RuntimeException ex) {
            logger.log(Level.SEVERE, "Automatic admission charges failed for admission " + getCurrent().getBhtNo(), ex);
            Date now = new Date();
            String reason = "Auto-retired: automatic admission charges failed - " + ex.getMessage();

            if (createdPatientRoom != null) {
                createdPatientRoom.setRetired(true);
                createdPatientRoom.setRetireComments(reason);
                createdPatientRoom.setRetirer(getSessionController().getLoggedUser());
                createdPatientRoom.setRetiredAt(now);
                patientRoomFacade.edit(createdPatientRoom);
            }

            getCurrent().setRetired(true);
            getCurrent().setRetireComments(reason);
            getCurrent().setRetirer(getSessionController().getLoggedUser());
            getCurrent().setRetiredAt(now);
            getFacade().edit(getCurrent());

            JsfUtil.addErrorMessage("Automatic admission charges could not be applied and this admission has been cancelled. Open Admit Patient again to retry. (" + ex.getMessage() + ")");
            admittingProcessStarted = false;
            try {
                restoreAppointmentAfterRolledBackSave(getCurrent());
            } catch (RuntimeException restoreEx) {
                logger.log(Level.SEVERE, "Could not free the appointment of rolled-back admission " + getCurrent().getId(), restoreEx);
                JsfUtil.addErrorMessage("The appointment of this admission could not be made pending again. Please inform the system administrator.");
            }
            return false;
        }
    }

    public void saveEncounterCreditCompanies(PatientEncounter current) {
        if (!getEncounterCreditCompanies().isEmpty() && current != null) {
            for (EncounterCreditCompany ecc : getEncounterCreditCompanies()) {
                ecc.setPatientEncounter(current);
                ecc.setCreatedAt(new Date());
                ecc.setCreater(sessionController.getLoggedUser());
                if (ecc.getInstitution() != null) {
                    getEncounterCreditCompanyFacade().create(ecc);
                    Map<String, Object> eccState = new LinkedHashMap<>();
                    eccState.put("creditCompany", ecc.getInstitution().getName());
                    eccState.put("creditLimit", ecc.getCreditLimit());
                    eccState.put("policyNo", ecc.getPolicyNo());
                    eccState.put("referenceNo", ecc.getReferanceNo());
                    auditService.logEncounterAudit(current, "Credit Company Added",
                            null, eccState, getSessionController().getLoggedUser(),
                            "EncounterCreditCompany", ecc.getId());
                    // Upsert back to patient-level insurance profile
                    patientInsuranceController.upsertFromEncounter(
                            current.getPatient(),
                            ecc.getInstitution(),
                            ecc.getPolicyNo(),
                            ecc.getReferanceNo(),
                            ecc.getCreditLimit());
                } else {
                    getEncounterCreditCompanyFacade().edit(ecc);
                }
            }
        }
        encounterCreditCompanies = new ArrayList<>();
        encounterCreditCompany = new EncounterCreditCompany();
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

    public AdmissionController() {
    }

    public Admission getCurrent() {
        if (current == null) {
            current = new Admission();
            current.setDateOfAdmission(new Date());
            EncounterCreditCompany encounterCreditCompany = new EncounterCreditCompany();
            encounterCreditCompany.setPatientEncounter(current);
        }
        return current;
    }

    public Admission getParentAdmission() {
        return parentAdmission;
    }

    public void setParentAdmission(Admission parentAdmission) {
        this.parentAdmission = parentAdmission;
    }

    public void createChildAdmission() {
        if (parentAdmission == null) {
            JsfUtil.addErrorMessage("Please select the mother encounter");
            return;
        }
        if (parentAdmission.getParentEncounter() != null) {
            JsfUtil.addErrorMessage("This mother encounter already has another Mother ENcounter, which is NOT possible. Select some other encounter");
            return;
        }

        current = null;
        getCurrent();

        current.setAdmissionType(parentAdmission.getAdmissionType());

    }

    public void setCurrent(Admission current) {
        this.current = current;
        if (current != null && current.getPaymentScheme() != null) {
            this.paymentScheme = current.getPaymentScheme();
        } else if (current != null && current.getPatient() != null
                && current.getPatient().getPerson() != null
                && current.getPatient().getPerson().getMembershipScheme() != null) {
            this.paymentScheme = current.getPatient().getPerson().getMembershipScheme().getPaymentScheme();
        } else {
            this.paymentScheme = null;
        }
    }

    /**
     * Navigate to the inpatient profile page for the given admission ID. Used
     * by the Admission Report page (Issue #19640) where only the ID is
     * available in the DTO.
     */
    public String navigateToAdmissionProfileById(Long admissionId) {
        if (admissionId == null) {
            return "";
        }
        Admission admission = getFacade().find(admissionId);
        if (admission == null) {
            return "";
        }
        current = admission;
        return navigateToAdmissionProfilePage();
    }

    private AdmissionFacade getFacade() {
        return ejbFacade;
    }

    public List<Admission> getItems() {
//        if (items == null) {
//            String temSql;
//            temSql = "SELECT i FROM Admission i where i.retired=false and i.discharged=false order by i.bhtNo";
//            items = getFacade().findByJpql(temSql);
//            if (items == null) {
//                items = new ArrayList<>();
//            }
//        }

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

    @Override
    public void toggalePatientEditable() {
        patientDetailsEditable = !patientDetailsEditable;
    }

    public PatientRoom getPatientRoom() {
        if (patientRoom == null) {
            patientRoom = new PatientRoom();
        }
        return patientRoom;
    }

    public void setPatientRoom(PatientRoom patientRoom) {
        this.patientRoom = patientRoom;
    }

    public String getAgeText() {
        ageText = getPatient().getAge();
        return ageText;
    }

    public void setAgeText(String ageText) {
        this.ageText = ageText;
        getPatient().getPerson().setDob(CommonFunctions.guessDob(ageText));
    }

    public PatientRoomFacade getPatientRoomFacade() {
        return patientRoomFacade;
    }

    public void setPatientRoomFacade(PatientRoomFacade patientRoomFacade) {
        this.patientRoomFacade = patientRoomFacade;
    }

    public void bhtNumberCalculation() {
        if (getCurrent() == null || getCurrent().getAdmissionType() == null) {
            return;
        }

        if (getCurrent().getAdmissionType().getAdmissionTypeEnum() == null) {
            JsfUtil.addErrorMessage("Please Set Admission Type DayCase/Admission For this this Admission ");
            return;
        }

        bhtText = getInwardBean().getBhtTextPreview(getCurrent().getAdmissionType());
        suggestedBhtAtLoad = bhtText;

        // Baby admissions never get a room of their own — the baby stays in the
        // mother's room. Skip applying the admission type's default/package room
        // facility charge here, otherwise picking a package-priced admission type
        // would silently create a PatientRoom and double-charge the room fee (#9900).
        if (!isBabyAdmission()) {
            getPatientRoom().setRoomFacilityCharge(getCurrent().getAdmissionType().getRoomFacilityCharge());
        }
    }

    public String getBhtText() {
        return bhtText;
    }

    public void setBhtText(String bhtText) {
        this.bhtText = bhtText;
    }

    public RoomFacade getRoomFacade() {
        return roomFacade;
    }

    public void setRoomFacade(RoomFacade roomFacade) {
        this.roomFacade = roomFacade;
    }

    public String getPatientTabId() {
        return patientTabId;
    }

    public void setPatientTabId(String patientTabId) {
        this.patientTabId = patientTabId;
    }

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
            if (current != null) {
                current.setPatient(patient);
            }
        }
        return patient;
    }

    @Override
    public void setPatient(Patient patient) {
        this.patient = patient;
        if (current != null) {
            current.setPatient(patient);
            patientAllergies = clinicalFindingValueController.findPatientAllergies(patient);
        }
        // When a patient is searched/selected, reflect their foreigner status on the
        // "Mark as Foreigner" checkbox so it is ticked automatically for foreigners.
        if (patient != null && patient.getPerson() != null) {
            patientForiegner = patient.getPerson().isForeigner();
        } else {
            patientForiegner = false;
        }
        selectPaymentSchemeAsPerPatientMembership();
    }

    private void selectPaymentSchemeAsPerPatientMembership() {
        if (patient == null) {
            paymentScheme = null;
            return;
        }
        if (patient.getPerson() == null || patient.getPerson().getMembershipScheme() == null) {
            paymentScheme = null;
        } else {
            paymentScheme = patient.getPerson().getMembershipScheme().getPaymentScheme();
        }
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

    public Bill getAppointmentBill() {
        return appointmentBill;
    }

    public void setAppointmentBill(Bill appointmentBill) {
        this.appointmentBill = appointmentBill;
    }

    public InwardPaymentController getInwardPaymentController() {
        return inwardPaymentController;
    }

    public void setInwardPaymentController(InwardPaymentController inwardPaymentController) {
        this.inwardPaymentController = inwardPaymentController;
    }

    public InwardDepositController getInwardDepositController() {
        return inwardDepositController;
    }

    public void setInwardDepositController(InwardDepositController inwardDepositController) {
        this.inwardDepositController = inwardDepositController;
    }

    public AppointmentFacade getAppointmentFacade() {
        return appointmentFacade;
    }

    public void setAppointmentFacade(AppointmentFacade appointmentFacade) {
        this.appointmentFacade = appointmentFacade;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public InwardBeanController getInwardBean() {
        return inwardBean;
    }

    public void setInwardBean(InwardBeanController inwardBean) {
        this.inwardBean = inwardBean;
    }

    public PaymentMethodData getPaymentMethodData() {
        if (paymentMethodData == null) {
            paymentMethodData = new PaymentMethodData();
        }
        return paymentMethodData;
    }

    public void setPaymentMethodData(PaymentMethodData paymentMethodData) {
        this.paymentMethodData = paymentMethodData;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    public int getPatientSearchTab() {
        return patientSearchTab;
    }

    public void setPatientSearchTab(int patientSearchTab) {
        this.patientSearchTab = patientSearchTab;
    }

    public Date getFromDate() {
        if (fromDate == null) {
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.DAY_OF_MONTH, -6);
            fromDate = CommonFunctions.getStartOfDay(cal.getTime());
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay();
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public String getPatientNameForSearch() {
        return patientNameForSearch;
    }

    public void setPatientNameForSearch(String patientNameForSearch) {
        this.patientNameForSearch = patientNameForSearch;
    }

    public String getBhtNumberForSearch() {
        return bhtNumberForSearch;
    }

    public void setBhtNumberForSearch(String bhtNumberForSearch) {
        this.bhtNumberForSearch = bhtNumberForSearch;
    }

    public Doctor getReferringDoctorForSearch() {
        return referringDoctorForSearch;
    }

    public void setReferringDoctorForSearch(Doctor referringDoctorForSearch) {
        this.referringDoctorForSearch = referringDoctorForSearch;
    }

    public String getOccupationForSearch() {
        return occupationForSearch;
    }

    public void setOccupationForSearch(String occupationForSearch) {
        this.occupationForSearch = occupationForSearch;
    }

    public Institution getCreditCompanyForSearch() {
        return creditCompanyForSearch;
    }

    public void setCreditCompanyForSearch(Institution creditCompanyForSearch) {
        this.creditCompanyForSearch = creditCompanyForSearch;
    }

    public InwardStaffPaymentBillController getInwardStaffPaymentBillController() {
        return inwardStaffPaymentBillController;
    }

    public void setInwardStaffPaymentBillController(InwardStaffPaymentBillController inwardStaffPaymentBillController) {
        this.inwardStaffPaymentBillController = inwardStaffPaymentBillController;
    }

    public List<Admission> getCurrentAdmissions() {
        return currentAdmissions;
    }

    public void setCurrentAdmissions(List<Admission> currentAdmissions) {
        this.currentAdmissions = currentAdmissions;
    }

    public String getPatientIdentityNumberForSearch() {
        return patientIdentityNumberForSearch;
    }

    public void setPatientIdentityNumberForSearch(String patientIdentityNumberForSearch) {
        this.patientIdentityNumberForSearch = patientIdentityNumberForSearch;
    }

    public String getPatientPhoneNumberForSearch() {
        return patientPhoneNumberForSearch;
    }

    public void setPatientPhoneNumberForSearch(String patientPhoneNumberForSearch) {
        this.patientPhoneNumberForSearch = patientPhoneNumberForSearch;
    }

    public Institution getInstitutionForSearch() {
        return institutionForSearch;
    }

    public void setInstitutionForSearch(Institution institutionForSearch) {
        this.institutionForSearch = institutionForSearch;
    }

    public AdmissionStatus getAdmissionStatusForSearch() {
        return admissionStatusForSearch;
    }

    public void setAdmissionStatusForSearch(AdmissionStatus admissionStatusForSearch) {
        this.admissionStatusForSearch = admissionStatusForSearch;
    }

    public String getPatientCodeForSearch() {
        return patientCodeForSearch;
    }

    public void setPatientCodeForSearch(String patientCodeForSearch) {
        this.patientCodeForSearch = patientCodeForSearch;
    }

    public String getPatientNumberForSearch() {
        return patientNumberForSearch;
    }

    public void setPatientNumberForSearch(String patientNumberForSearch) {
        this.patientNumberForSearch = patientNumberForSearch;
    }

    @Override
    public boolean isPatientDetailsEditable() {
        return patientDetailsEditable;
    }

    @Override
    public void setPatientDetailsEditable(boolean patientDetailsEditable) {
        this.patientDetailsEditable = patientDetailsEditable;
    }

    public List<EncounterCreditCompany> getEncounterCreditCompanies() {
        if (encounterCreditCompanies == null) {
            encounterCreditCompanies = new ArrayList<>();
        }
        return encounterCreditCompanies;
    }

    public void setEncounterCreditCompanies(List<EncounterCreditCompany> encounterCreditCompanies) {
        this.encounterCreditCompanies = encounterCreditCompanies;
    }

    public EncounterCreditCompany getEncounterCreditCompany() {
        if (encounterCreditCompany == null) {
            encounterCreditCompany = new EncounterCreditCompany();
            encounterCreditCompany.setPatientEncounter(current);
        }
        return encounterCreditCompany;
    }

    public void setEncounterCreditCompany(EncounterCreditCompany encounterCreditCompany) {
        this.encounterCreditCompany = encounterCreditCompany;
    }

    public EncounterCreditCompanyFacade getEncounterCreditCompanyFacade() {
        return encounterCreditCompanyFacade;
    }

    public void setEncounterCreditCompanyFacade(EncounterCreditCompanyFacade encounterCreditCompanyFacade) {
        this.encounterCreditCompanyFacade = encounterCreditCompanyFacade;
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

    public List<ClinicalFindingValue> getPatientAllergies() {
        if (patientAllergies == null) {
            patientAllergies = new ArrayList<>();
        }
        return patientAllergies;
    }

    public void setPatientAllergies(List<ClinicalFindingValue> patientAllergies) {
        this.patientAllergies = patientAllergies;
    }

    public Institution getLastCreditCompany() {
        return lastCreditCompany;
    }

    public void setLastCreditCompany(Institution lastCreditCompany) {
        this.lastCreditCompany = lastCreditCompany;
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

    public Department getLoggedDepartment() {
        return loggedDepartment;
    }

    public void setLoggedDepartment(Department loggedDepartment) {
        this.loggedDepartment = loggedDepartment;
    }

    public Institution getSite() {
        return site;
    }

    public void setSite(Institution site) {
        this.site = site;
    }

    public Admission getPerantAddmission() {
        return perantAddmission;
    }

    public void setPerantAddmission(Admission perantAddmission) {
        this.perantAddmission = perantAddmission;
    }

    private void fetchChildAdmissions() {
        if (current == null) {
            childAdmissions = new ArrayList<>();
            return;
        }
        String jpql = "select a from Admission a where a.retired = false and a.parentEncounter = :parent order by a.bhtNo";
        HashMap<String, Object> params = new HashMap<>();
        params.put("parent", current);
        childAdmissions = getFacade().findByJpql(jpql, params);
        childAdmissionsParentId = current.getId();
    }

    /**
     * The current admission's baby admissions. Many pages open the Inpatient
     * Dashboard by setting {@code current} directly (e.g. the Interim Bill's
     * Inpatient Dashboard button), so the list is reloaded whenever it was
     * loaded for a different admission (issue #24749).
     */
    public List<Admission> getChildAdmissions() {
        Long currentId = current != null ? current.getId() : null;
        if (childAdmissions == null || !java.util.Objects.equals(childAdmissionsParentId, currentId)) {
            fetchChildAdmissions();
            if (childAdmissions == null) {
                childAdmissions = new ArrayList<>();
            }
            childAdmissionsParentId = currentId;
        }
        return childAdmissions;
    }

    public void setChildAdmissions(List<Admission> childAdmissions) {
        this.childAdmissions = childAdmissions;
    }

    public Admission getCurrentNonBht() {
        return currentNonBht;
    }

    public void setCurrentNonBht(Admission currentNonBht) {
        this.currentNonBht = currentNonBht;
    }

    public boolean isAdmittingProcessStarted() {
        return admittingProcessStarted;
    }

    public void setAdmittingProcessStarted(boolean admittingProcessStarted) {
        this.admittingProcessStarted = admittingProcessStarted;
    }

    public AdmissionType getAdmissionTypeForSearch() {
        return admissionTypeForSearch;
    }

    public void setAdmissionTypeForSearch(AdmissionType admissionTypeForSearch) {
        this.admissionTypeForSearch = admissionTypeForSearch;
    }

    public Reservation getLatestfoundReservation() {
        return latestfoundReservation;
    }

    public void setLatestfoundReservation(Reservation latestfoundReservation) {
        this.latestfoundReservation = latestfoundReservation;
    }

    public Reservation getCurrentReservation() {
        return currentReservation;
    }

    public void setCurrentReservation(Reservation currentReservation) {
        this.currentReservation = currentReservation;
    }

    public boolean isPatientForiegner() {
        return patientForiegner;
    }

    public void setPatientForiegner(boolean patientForiegner) {
        this.patientForiegner = patientForiegner;
    }

    public Area getPatientArea() {
        return patientArea;
    }

    public void setPatientArea(Area patientArea) {
        this.patientArea = patientArea;
    }

    /**
     *
     */
    @FacesConverter(forClass = Admission.class)
    public static class AdmissionControllerConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.length() == 0) {
                return null;
            }
            AdmissionController controller = (AdmissionController) facesContext.getApplication().getELResolver().
                    getValue(facesContext.getELContext(), null, "admissionController");
            if (controller == null) {
                return null;
            }
            Long l = getKey(value);
            if (l == null) {
                return null;
            }
            return controller.getEjbFacade().find(l);
        }

        java.lang.Long getKey(String value) {
            if (value == null) {
                return null;
            }
            java.lang.Long key;
            key = Long.valueOf(value);
            return key;
        }

        String getStringKey(java.lang.Long value) {
            if (value == null) {
                return null;
            }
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
                        + object.getClass().getName() + "; expected type: " + AdmissionController.class.getName());
            }
        }
    }
}
