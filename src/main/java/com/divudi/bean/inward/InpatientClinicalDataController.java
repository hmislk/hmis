/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.inward;

import com.divudi.bean.clinical.*;
import com.divudi.bean.common.BillController;
import com.divudi.bean.common.SearchController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;

import com.divudi.bean.pharmacy.PharmacySaleController;
import com.divudi.core.data.BillType;
import com.divudi.core.data.MedicationAdministrationStatus;
import com.divudi.core.data.SymanticType;
import com.divudi.core.data.clinical.ClinicalFindingValueType;
import com.divudi.core.data.clinical.DocumentTemplateType;
import com.divudi.core.data.clinical.PrescriptionTemplateType;
import com.divudi.core.data.inward.PatientEncounterType;
import com.divudi.core.data.lab.InvestigationResultForGraph;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Doctor;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Upload;
import com.divudi.core.entity.clinical.ClinicalEntity;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.entity.clinical.DocumentTemplate;
import com.divudi.core.entity.clinical.ItemUsage;
import com.divudi.core.entity.clinical.MedicationAdministrationRecord;
import com.divudi.core.entity.clinical.Prescription;
import com.divudi.core.entity.clinical.PrescriptionTemplate;
import com.divudi.core.entity.pharmacy.MeasurementUnit;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.Vmp;
import com.divudi.core.data.inward.PatientEncounterComponentType;
import com.divudi.core.entity.inward.EncounterComponent;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.ClinicalEntityFacade;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.core.entity.EncounterCreditCompany;
import com.divudi.core.facade.EncounterComponentFacade;
import com.divudi.core.facade.EncounterCreditCompanyFacade;
import com.divudi.core.facade.ItemUsageFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.facade.PrescriptionFacade;
import com.divudi.ejb.PrescriptionService;
import com.divudi.core.util.HtmlDocumentConverter;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.util.CardHtmlSanitizer;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import javax.faces.context.FacesContext;
import javax.faces.event.PhaseEvent;
import javax.faces.event.PhaseId;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.ShownPageCheck;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.AiMessage;
import com.divudi.service.AnthropicApiService;
import org.primefaces.PrimeFaces;
import org.primefaces.event.CaptureEvent;
import org.primefaces.event.FileUploadEvent;
import org.primefaces.model.file.UploadedFile;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;
import org.primefaces.model.timeline.TimelineEvent;
import org.primefaces.model.timeline.TimelineGroup;
import org.primefaces.model.timeline.TimelineModel;
import org.primefaces.event.timeline.TimelineSelectEvent;
import java.time.LocalDateTime;
import java.time.ZoneId;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import java.util.function.Function;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class InpatientClinicalDataController implements Serializable {

    /**
     * EJBs
     */
    @EJB
    private com.divudi.service.AuditService auditService;
    @EJB
    private PatientEncounterFacade ejbFacade;
    @EJB
    ClinicalEntityFacade clinicalFindingItemFacade;
    @EJB
    private ClinicalFindingValueFacade clinicalFindingValueFacade;
    @EJB
    PersonFacade personFacade;
    @EJB
    PatientFacade patientFacade;
    @EJB
    BillFacade billFacade;
    @EJB
    EncounterComponentFacade encounterComponentFacade;
    @EJB
    PatientInvestigationFacade piFacade;
    @EJB
    private ItemUsageFacade itemUsageFacade;
    @EJB
    private PrescriptionFacade prescriptionFacade;
    @EJB
    private AnthropicApiService anthropicApiService;
    @EJB
    private PrescriptionService prescriptionService;
    @EJB
    private EncounterCreditCompanyFacade encounterCreditCompanyFacade;
    @EJB
    private com.divudi.core.facade.EmailFacade emailFacade;
    @EJB
    private com.divudi.ejb.EmailManagerEjb emailManagerEjb;
    /**
     * Controllers
     */
    @Inject
    SessionController sessionController;
    @Inject
    PharmacySaleController pharmacySaleController;
    @Inject
    BillController billController;
    @Inject
    DocumentTemplateController documentTemplateController;
    @Inject
    SearchController searchController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    com.divudi.bean.pharmacy.PharmacyRequestForBhtController pharmacyRequestForBhtController;
    @Inject
    com.divudi.bean.pharmacy.PharmacySaleBhtController pharmacySaleBhtController;
    @Inject
    com.divudi.bean.common.NotificationController notificationController;
    @Inject
    private MedicationAdministrationController medicationAdministrationController;
    @Inject
    private WebUserController webUserController;

    /**
     * Properties
     */
    List<String> completeStrings = null;
    private String diagnosisCardText;
    private static final long serialVersionUID = 1L;
    //
    private List<PatientEncounter> selectedItems;
    private PatientEncounter current;
    private List<PatientEncounter> items = null;
    List<PatientEncounter> encounters;

    private PatientEncounter parentAdmission;
    /** The records of the lists, so that a page never shows the lists of another record. */
    private PatientEncounter visitOfLists;
    private PatientEncounter admissionOfWardMedicines;
    private PatientEncounter admissionOfAssessments;
    private PatientEncounter admissionOfTimeline;
    private final ShownPageCheck.Opening opening = new ShownPageCheck.Opening();
    private List<PatientEncounter> clinicalAssessments;
    private boolean viewOnly;

    // Clinical discharge
    private PatientEncounter clinicalDischargeRecord;

    @Inject
    private FavouriteController favouriteController;

    private Patient patient;

    private List<DocumentTemplate> userDocumentTemplates;
    private List<DocumentTemplate> diagnosisCardTemplates;
    private List<DocumentTemplate> letterTemplates;
    private DocumentTemplate selectedDocumentTemplate;
    private boolean editingDiagnosisCard;
    private String emailRecipient;

    private List<EncounterCreditCompany> encounterCreditCompanies;
    private Long selectedEncounterCreditCompanyId;

    private ClinicalFindingValue patientAllergy;
    private ClinicalFindingValue patientMedicine;
    private ClinicalFindingValue patientImage;
    private ClinicalFindingValue patientDiagnosis;
    private ClinicalFindingValue patientDiagnosticImage;
    private ClinicalFindingValue removingClinicalFindingValue;

    private List<ClinicalFindingValue> patientClinicalFindingValues;
    private List<ClinicalFindingValue> patientAllergies;
    private List<ClinicalFindingValue> patientMedicines;
    private List<ClinicalFindingValue> patientImages;
    private List<ClinicalFindingValue> patientDiagnoses;
    private List<ClinicalFindingValue> patientDiagnosticImages;

    private ClinicalFindingValue encounterMedicine;
    private ClinicalFindingValue dischargeMedicine;
    private ClinicalFindingValue encounterDiagnosticImage;
    private ClinicalFindingValue encounterDiagnosis;
    private ClinicalFindingValue encounterImage;
    private ClinicalFindingValue encounterInvestigation;
    private ClinicalFindingValue encounterProcedure;
    private ClinicalFindingValue encounterMedicalFitnessCertificate;
    private ClinicalFindingValue encounterMedicalCertificate;
    private ClinicalFindingValue encounterReferral;
    /** The visit that the entries, the document and the selected rows belong to. */
    private PatientEncounter visitOfEntries;
    private ClinicalFindingValue encounterPrescreption;

    private List<ClinicalFindingValue> encounterMedicines;
    private List<ClinicalFindingValue> dischargeMedicines;
    private List<ClinicalFindingValue> encounterDiagnosticImages;
    private List<ClinicalFindingValue> encounterDiagnoses;
    private List<ClinicalFindingValue> encounterImages;
    private List<ClinicalFindingValue> encounterInvestigations;
    private List<ClinicalFindingValue> encounterProcedures;
    private List<ClinicalFindingValue> encounterDocuments;
    private List<ClinicalFindingValue> encounterPrescreptions;
    private List<ClinicalFindingValue> encounterFindingValues;

    private ClinicalFindingValue admissionWardMedicine;
    private List<ClinicalFindingValue> admissionWardMedicines;
    private List<ClinicalFindingValue> activeWardMedicines;
    private List<ClinicalFindingValue> pastWardMedicines;
    private ClinicalFindingValue selectedWardMedicineToOmit;
    private String omissionReason;
    private ClinicalFindingValue[] selectedWardMedicinesToRequest;
    private ClinicalFindingValue[] selectedDischargeMedicinesToIssue;
    private ClinicalFindingValue selectedWardMedicineToChange;
    private Double newDose;
    private MeasurementUnit newDoseUnit;
    private MeasurementUnit newFrequencyUnit;

    private TimelineModel<WardMedicineTimelineEntry, String> wardMedicineTimelineModel;
    private ClinicalFindingValue selectedTimelineMedicine;
    private MedicationAdministrationRecord selectedTimelineAdministration;
    private boolean hasWardMedicineTimelineEvents;

    /**
     * A single entry on the Ward Medicines Timeline (#21488): either a range
     * bar for a prescription's active period, or a point marker for a single
     * {@link MedicationAdministrationRecord} given/refused/held against it.
     */
    public static class WardMedicineTimelineEntry implements Serializable {

        private static final long serialVersionUID = 1L;

        private final ClinicalFindingValue medicine;
        private final MedicationAdministrationRecord administration;

        public WardMedicineTimelineEntry(ClinicalFindingValue medicine) {
            this.medicine = medicine;
            this.administration = null;
        }

        public WardMedicineTimelineEntry(MedicationAdministrationRecord administration) {
            this.medicine = null;
            this.administration = administration;
        }

        public ClinicalFindingValue getMedicine() {
            return medicine;
        }

        public MedicationAdministrationRecord getAdministration() {
            return administration;
        }

        public boolean isAdministrationEvent() {
            return administration != null;
        }
    }

    private List<ItemUsage> currentEncounterMedicines;
    private List<ItemUsage> currentEncounterDiagnosis;
    private List<Bill> patientBills;
    private List<Bill> opdBills;
    private List<Bill> opdVisits;
    private List<Bill> pharmacyBills;
    private List<Bill> channelBills;
    private List<PatientInvestigation> investigations;
    private String selectText = "";

    private Item diagnosis;
    private String diagnosisComments;
    private Investigation investigation;

    private ClinicalFindingValue removingCfv;

    private PatientEncounter encounterToDisplay;
    private PatientEncounter startedEncounter;

    private Date fromDate;
    private Date toDate;
    private Institution institution;
    private Department department;
    private Doctor doctor;

    private String chartNameSeries;
    private String chartDataSeries1;
    private String chartDataSeries2;
    private String chartName;
    private String values1Name;
    private String values2Name;

    private String chartString;

    private InvestigationItem graphInvestigationItem;

    private UploadedFile uploadedFile;

    private int inpatientClinicalDataTabIndex;

    private Upload selectedDiagnosisCardTemplate;
    private Upload selectedDiagnosisCard;

    @Deprecated
    public void calculateBmi() {
        if (current == null) {
            return;
        }
        if (current.getHeight() == null) {
            return;
        }
        if (current.getWeight() == null) {
            return;
        }
        Double htInMeters = current.getHeight() / 100;
        Double wtInKgs = current.getWeight();
        Double bmi = wtInKgs / (Math.pow(htInMeters, 2));
        current.setBmi(bmi);
    }

    public void createDiagnosisCard() {
        if (selectedDiagnosisCardTemplate == null || selectedDiagnosisCardTemplate.getComments() == null) {
            return;
        }
        Map<String, String> replacements = createReplacementsMap(current);
        selectedDiagnosisCard = findAndReplaceText(selectedDiagnosisCardTemplate, replacements);
        diagnosisCardText = selectedDiagnosisCard.getComments();
    }

    public StreamedContent downloadSampleWordFile() {
        try {
            selectedDiagnosisCard = createSimpleWordDocument(selectedDiagnosisCardTemplate);

            return DefaultStreamedContent.builder()
                    .name(selectedDiagnosisCard.getFileName())
                    .contentType(selectedDiagnosisCard.getFileType())
                    .stream(() -> new ByteArrayInputStream(selectedDiagnosisCard.getBaImage()))
                    .build();
        } catch (IOException ex) {
            Logger.getLogger(InpatientClinicalDataController.class.getName()).log(Level.SEVERE, null, ex);
            return null;
        }
    }

    public Map<String, String> createReplacementsMap(PatientEncounter encounter) {
        Map<String, String> replacements = new HashMap<>();
        // Extracting information from the encounter
        String name = encounter.getPatient().getPerson().getNameWithTitle();
        String age = encounter.getPatient().getPerson().getAgeAsString() != null ? encounter.getPatient().getPerson().getAgeAsString() : "";
        String sex = encounter.getPatient().getPerson().getSex() != null ? encounter.getPatient().getPerson().getSex().name() : "";
        String address = encounter.getPatient().getPerson().getAddress() != null ? encounter.getPatient().getPerson().getAddress() : "";
        String phone = encounter.getPatient().getPerson().getPhone() != null ? encounter.getPatient().getPerson().getPhone() : "";
        String visitDate = CommonFunctions.formatDate(encounter.getCreatedAt(), sessionController.getApplicationPreference().getLongDateFormat());
        String doa = CommonFunctions.formatDate(encounter.getDateOfAdmission(), sessionController.getApplicationPreference().getLongDateFormat());
        String dod;
        if (encounter.getDateOfDischarge() == null) {
            dod = CommonFunctions.formatDate(new Date(), sessionController.getApplicationPreference().getLongDateFormat());
        } else {
            dod = CommonFunctions.formatDate(encounter.getDateOfDischarge(), sessionController.getApplicationPreference().getLongDateFormat());
        }
        String bht = encounter.getBhtNo();
        String room = "";
        if (encounter.getCurrentPatientRoom() != null) {
            encounter.getCurrentPatientRoom().getName();
        }
        String weight = CommonFunctions.formatNumber(encounter.getWeight(), "0.0") + " kg";
        String height = CommonFunctions.formatNumber(encounter.getHeight(), "0") + " cm";
        String bmi = encounter.getBmiFormatted();
        String rr = encounter.getRespiratoryRate()+" bpm";
        String bp = encounter.getBp();
        String comments = encounter.getComments() != null ? encounter.getComments() : "";
        if (comments == null) {
            comments = "";
        }

        StringBuilder diagnosisTextBuilder = new StringBuilder();
        for (ClinicalFindingValue dx : getEncounterDiagnoses()) {
            if (dx != null && dx.getItemValue() != null) {
                diagnosisTextBuilder.append(dx.getItemValue().getName());
                if (dx.getLobValue() != null) {
                    diagnosisTextBuilder.append(" ").append(dx.getLobValue());
                }
                diagnosisTextBuilder.append("<br/>"); // Using <br> for new line in HTML
            }
        }
        String diagnosisText = diagnosisTextBuilder.toString();

        String inpatientRxStrat = "Rx" + "<br/>";
        String inpatientRx = inpatientRxStrat;
        for (ClinicalFindingValue cf : getEncounterMedicines()) {
            if (cf != null && cf.getPrescription() != null) {
                if (!cf.getPrescription().isIndoor()) {
                    String rxName = cf.getPrescription().getItem() != null ? cf.getPrescription().getItem().getName() : "";
                    String dose = cf.getPrescription().getDose() != null ? String.format("%.0f", cf.getPrescription().getDose()) : "";
                    String doseUnit = cf.getPrescription().getDoseUnit() != null ? cf.getPrescription().getDoseUnit().getName() : "";
                    String frequencyUnit = cf.getPrescription().getFrequencyUnit() != null ? cf.getPrescription().getFrequencyUnit().getName() : "";
                    String duration = cf.getPrescription().getDuration() != null ? String.format("%.0f", cf.getPrescription().getDuration()) : "";
                    String durationUnit = cf.getPrescription().getDurationUnit() != null ? cf.getPrescription().getDurationUnit().getName() : "";
                    inpatientRx += rxName + " " + dose + " " + doseUnit + " " + frequencyUnit + " " + duration + " " + durationUnit + "<br/>";
                }
            }
        }
        if (inpatientRx.equals(inpatientRxStrat)) {
            inpatientRx = "No inpatient treatment";
        }

        String drxStart = "Rx" + "<br/>";
        String drxAsString = drxStart;
        for (ClinicalFindingValue cf : getDischargeMedicines()) {
            if (cf != null && cf.getPrescription() != null) {

                String rxName = cf.getPrescription().getItem() != null ? cf.getPrescription().getItem().getName() : "";
                String dose = cf.getPrescription().getDose() != null ? String.format("%.0f", cf.getPrescription().getDose()) : "";
                String doseUnit = cf.getPrescription().getDoseUnit() != null ? cf.getPrescription().getDoseUnit().getName() : "";
                String frequencyUnit = cf.getPrescription().getFrequencyUnit() != null ? cf.getPrescription().getFrequencyUnit().getName() : "";
                String duration = cf.getPrescription().getDuration() != null ? String.format("%.0f", cf.getPrescription().getDuration()) : "";
                String durationUnit = cf.getPrescription().getDurationUnit() != null ? cf.getPrescription().getDurationUnit().getName() : "";
                drxAsString += rxName + " " + dose + " " + doseUnit + " " + frequencyUnit + " " + duration + " " + durationUnit + "<br/>";

            }
        }
        if (drxAsString.equals(drxStart)) {
            drxAsString = "No Discharge Treatment";
        }

        String ixStart = " " + "<br/>";
        String ixAsString = ixStart;
        for (ClinicalFindingValue ix : getEncounterInvestigations()) {
            ixAsString += ix.getItemValue().getName() + ixStart;
        }
        if (ixAsString.equals(ixStart)) {
            ixAsString = "No investigations peformed";
        }

        String allergyStart = "Allergies " + "<br/>";
        String allergiesAsString = allergyStart;
        for (ClinicalFindingValue cf : getPatientAllergies()) {
            if (cf != null) {
                String allergyName = cf.getAllergyTypeAndName();
                String details = cf.getAllergyRemark();
                allergiesAsString += allergyName + (details.isEmpty() ? "" : " - " + details) + "<br/>";
            }
        }
        if (allergiesAsString.equals(allergyStart)) {
            allergiesAsString = "No Allergies";
        }

        String routeineMedicineStart = "Routeine Medicines " + "<br/>";
        String routineMedicinesAsString = "";
        for (ClinicalFindingValue rx : getPatientMedicines()) {
            if (rx != null && rx.getPrescription() != null) {
                String medicineName = rx.getPrescription().getItem() != null ? rx.getPrescription().getItem().getName() : "";
                String dose = rx.getPrescription().getDose() != null ? String.valueOf(rx.getPrescription().getDose()) : "";
                String doseUnit = rx.getPrescription().getDoseUnit() != null ? rx.getPrescription().getDoseUnit().getName() : "";
                String frequency = rx.getPrescription().getFrequencyUnit() != null ? rx.getPrescription().getFrequencyUnit().getName() : "";
                String duration = rx.getPrescription().getDuration() != null ? String.valueOf(rx.getPrescription().getDuration()) : "";
                String durationUnit = rx.getPrescription().getDurationUnit() != null ? rx.getPrescription().getDurationUnit().getName() : "";

                routineMedicinesAsString += medicineName + " " + dose + " " + doseUnit + " - " + frequency + " - " + duration + " " + durationUnit + "<br/>";
            }
        }
        if (routineMedicinesAsString.equals(routeineMedicineStart)) {
            routineMedicinesAsString = "Not on any routeine medicines";
        }

        String pastDxStart = "Past History " + "<br/>";
        String pastDxAsString = pastDxStart;
        for (ClinicalFindingValue dx : getPatientDiagnoses()) {
            if (dx != null) {
                String diagnosisName = dx.getItemValue() != null && dx.getItemValue().getName() != null ? dx.getItemValue().getName() : "";
                String details = dx.getStringValue() != null ? dx.getStringValue() : "";
                pastDxAsString += diagnosisName + (details.isEmpty() ? "" : " - " + details) + "<br/>";
            }
        }
        if (pastDxAsString.equals(pastDxStart)) {
            pastDxAsString = "No Significant Past History";
        }

        //Procedures - {procedures}
        String prStart = " " + "<br/>";
        String prAsString = prStart;
        for (ClinicalFindingValue pr : getEncounterProcedures()) {
            prAsString += pr.getItemValue().getName();
        }
        if (prAsString.equals(prStart)) {
            prAsString = "No Procedures peformed";
        }
        //

        // Add more replacement keys and values as needed
        replacements.put("{name}", name);
        replacements.put("{age}", age); // Duplicate removed
        replacements.put("{sex}", sex); // Duplicate removed
        replacements.put("{address}", address); // Duplicate removed
        replacements.put("{phone}", phone); // Duplicate removed
        replacements.put("{visit-date}", visitDate); // Duplicate removed
        replacements.put("{doa}", doa);
        replacements.put("{dod}", dod);
        replacements.put("{room}", room);
        replacements.put("{bht}", bht);
        replacements.put("{height}", height); // Duplicate removed
        replacements.put("{weight}", weight); // Duplicate removed
        replacements.put("{bmi}", bmi); // Duplicate removed
        replacements.put("{bp}", bp); // Duplicate removed
        replacements.put("{comments}", comments); // Duplicate removed
        replacements.put("{rx}", inpatientRx);
        replacements.put("{drx}", drxAsString);
        replacements.put("{ix}", ixAsString);
        replacements.put("{procedures}", prAsString);
        replacements.put("{past-dx}", pastDxAsString);
        replacements.put("{routine-medicines}", routineMedicinesAsString);
        replacements.put("{allergies}", allergiesAsString);
        replacements.put("{dx}", diagnosisText);

        return replacements;
    }

    public Upload createSimpleWordDocument(Upload upload) throws IOException {
        if (upload == null) {
            throw new IllegalArgumentException("Upload object cannot be null.");
        }

        // Create a new document
        XWPFDocument document = new XWPFDocument();

        // Create a new paragraph
        XWPFParagraph paragraph = document.createParagraph();
        XWPFRun run = paragraph.createRun();
        run.setText("This is a sample Word document with some dummy text.");

        // Write the document to a ByteArrayOutputStream
        try ( ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            document.write(outputStream);
            upload.setBaImage(outputStream.toByteArray());
        }

        // Optionally set the filename, if your Upload object supports this
        upload.setFileName("sample.docx");

        return upload;
    }

    public Upload findAndReplaceText(Upload upload, Map<String, String> replacements) {
        if (upload == null || upload.getComments() == null || upload.getComments().trim().isEmpty()) {
            return null;
        }

        String updatedComments = upload.getComments();
        for (Map.Entry<String, String> replacement : replacements.entrySet()) {
            updatedComments = updatedComments.replace(replacement.getKey(), replacement.getValue());
        }
        upload.setComments(updatedComments);

        return upload;
    }

    public String generateDocumentFromTemplate(DocumentTemplate t, PatientEncounter e) {

        if (t == null) {
            return "";
        }

        if (t.getContents() == null) {
            return "";
        }

        String input = t.getContents();
        // p:textEditor escapes HTML entities and wraps lines in <p> tags.
        // Unescape so the template renders as actual HTML.
        input = CommonFunctions.unescapeTemplateHtml(input);
        String output = "";

        String name = e.getPatient().getPerson().getNameWithTitle();
        String age = e.getPatient().getPerson().getAgeAsString() != null ? e.getPatient().getPerson().getAgeAsString() : "";
        String sex = e.getPatient().getPerson().getSex() != null ? e.getPatient().getPerson().getSex().name() : "";
        String address = e.getPatient().getPerson().getAddress() != null ? e.getPatient().getPerson().getAddress() : "";
        String phone = e.getPatient().getPerson().getPhone() != null ? e.getPatient().getPerson().getPhone() : "";

        String visitDate = CommonFunctions.formatDate(e.getCreatedAt(), sessionController.getApplicationPreference().getLongDateFormat());
        String doa = CommonFunctions.formatDate(e.getDateOfAdmission(), sessionController.getApplicationPreference().getLongDateFormat());
        String dod;
        if (e.getDateOfDischarge() == null) {
            dod = CommonFunctions.formatDate(new Date(), sessionController.getApplicationPreference().getLongDateFormat());
        } else {
            dod = CommonFunctions.formatDate(e.getDateOfDischarge(), sessionController.getApplicationPreference().getLongDateFormat());
        }
        String bht = e.getBhtNo() != null ? e.getBhtNo() : "";

        // Vital sign series from clinical assessments belonging to this encounter (chronological)
        List<PatientEncounter> assessmentsForEncounter = fillAssessmentsForEncounter(e);

        // Use the latest clinical assessment for single-value vitals, falling back to the admission encounter
        PatientEncounter latestAssessment = assessmentsForEncounter.isEmpty() ? e : assessmentsForEncounter.get(assessmentsForEncounter.size() - 1);

        String weight = CommonFunctions.formatNumber(latestAssessment.getWeight() != null && latestAssessment.getWeight() > 0 ? latestAssessment.getWeight() : e.getWeight(), "0.0") + " kg";
        String height = CommonFunctions.formatNumber(latestAssessment.getHeight() != null && latestAssessment.getHeight() > 0 ? latestAssessment.getHeight() : e.getHeight(), "0") + " cm";
        String bmi = latestAssessment.getBmiFormatted() != null && !latestAssessment.getBmiFormatted().isEmpty() ? latestAssessment.getBmiFormatted() : e.getBmiFormatted();
        String bp = latestAssessment.getBp() != null ? latestAssessment.getBp() : (e.getBp() != null ? e.getBp() : "");
        String comments = latestAssessment.getComments() != null ? latestAssessment.getComments() : (e.getComments() != null ? e.getComments() : "");
        String pulseRate = latestAssessment.getPr() != null ? latestAssessment.getPr() + " bpm" : (e.getPr() != null ? e.getPr() + " bpm" : "");
        String rr = latestAssessment.getRespiratoryRate() != null ? latestAssessment.getRespiratoryRate() + " bpm" : (e.getRespiratoryRate() != null ? e.getRespiratoryRate() + " bpm" : "");
        String pfr = latestAssessment.getPfr() != null ? latestAssessment.getPfr() + "" : (e.getPfr() != null ? e.getPfr() + "" : "");
        String saturation = latestAssessment.getSaturation() != null ? latestAssessment.getSaturation() + "" : (e.getSaturation() != null ? e.getSaturation() + "" : "");
        String tempSeries = buildVitalSeries(assessmentsForEncounter, a -> a.getTemperature() != null ? a.getTemperature().toString() : null);
        String bpSeries = buildVitalSeries(assessmentsForEncounter, a -> a.getBp());
        String prSeries = buildVitalSeries(assessmentsForEncounter, a -> a.getPr() != null ? a.getPr().toString() : null);
        String rrSeries = buildVitalSeries(assessmentsForEncounter, a -> a.getRespiratoryRate() != null ? a.getRespiratoryRate().toString() : null);
        String satSeries = buildVitalSeries(assessmentsForEncounter, a -> a.getSaturation() != null ? a.getSaturation().toString() : null);
        if (comments == null) {
            comments = "";
        }

        for (ClinicalFindingValue cf : getPatientDiagnoses()) {
            cf.getItemValue().getName();
            cf.getItemValue().getComments();
        }

        String medicinesAsString = "Rx" + "<br/>";

        for (ClinicalFindingValue cf : getEncounterMedicines()) {
            if (cf != null && cf.getPrescription() != null) {
                String rxName = cf.getPrescription().getItem() != null ? cf.getPrescription().getItem().getName() : "";
                String dose = cf.getPrescription().getDose() != null ? String.format("%.0f", cf.getPrescription().getDose()) : "";
                String doseUnit = cf.getPrescription().getDoseUnit() != null ? cf.getPrescription().getDoseUnit().getName() : "";
                String frequencyUnit = cf.getPrescription().getFrequencyUnit() != null ? cf.getPrescription().getFrequencyUnit().getName() : "";
                String duration = cf.getPrescription().getDuration() != null ? String.format("%.0f", cf.getPrescription().getDuration()) : "";
                String durationUnit = cf.getPrescription().getDurationUnit() != null ? cf.getPrescription().getDurationUnit().getName() : "";

                medicinesAsString += escapeHtmlText(rxName + " " + dose + " " + doseUnit + " " + frequencyUnit + " " + duration + " " + durationUnit) + "<br/>";
            }
        }

        String inpatientRx = "Rx" + "<br/>";
        for (ClinicalFindingValue cf : getEncounterMedicines()) {
            if (cf != null && cf.getPrescription() != null) {
                if (!cf.getPrescription().isIndoor()) {
                    String rxName = cf.getPrescription().getItem() != null ? cf.getPrescription().getItem().getName() : "";
                    String dose = cf.getPrescription().getDose() != null ? String.format("%.0f", cf.getPrescription().getDose()) : "";
                    String doseUnit = cf.getPrescription().getDoseUnit() != null ? cf.getPrescription().getDoseUnit().getName() : "";
                    String frequencyUnit = cf.getPrescription().getFrequencyUnit() != null ? cf.getPrescription().getFrequencyUnit().getName() : "";
                    String duration = cf.getPrescription().getDuration() != null ? String.format("%.0f", cf.getPrescription().getDuration()) : "";
                    String durationUnit = cf.getPrescription().getDurationUnit() != null ? cf.getPrescription().getDurationUnit().getName() : "";
                    inpatientRx += escapeHtmlText(rxName + " " + dose + " " + doseUnit + " " + frequencyUnit + " " + duration + " " + durationUnit) + "<br/>";
                }
            }
        }

        String drxString = "Rx" + "<br/>";
        for (ClinicalFindingValue cf : getDischargeMedicines()) {
            if (cf != null && cf.getPrescription() != null && Boolean.TRUE.equals(cf.getPrescription().isIndoor())) {
                if (cf.getPrescription().isIndoor()) {
                    String rxName = cf.getPrescription().getItem() != null ? cf.getPrescription().getItem().getName() : "";
                    String dose = cf.getPrescription().getDose() != null ? String.format("%.0f", cf.getPrescription().getDose()) : "";
                    String doseUnit = cf.getPrescription().getDoseUnit() != null ? cf.getPrescription().getDoseUnit().getName() : "";
                    String frequencyUnit = cf.getPrescription().getFrequencyUnit() != null ? cf.getPrescription().getFrequencyUnit().getName() : "";
                    String duration = cf.getPrescription().getDuration() != null ? String.format("%.0f", cf.getPrescription().getDuration()) : "";
                    String durationUnit = cf.getPrescription().getDurationUnit() != null ? cf.getPrescription().getDurationUnit().getName() : "";
                    drxString += escapeHtmlText(rxName + " " + dose + " " + doseUnit + " " + frequencyUnit + " " + duration + " " + durationUnit) + "<br/>";
                }
            }
        }

        String ixStart = "Ix" + "<br/>";
        String ixAsString = ixStart;
        for (ClinicalFindingValue ix : getEncounterInvestigations()) {
            ixAsString += escapeHtmlText(ix.getItemValue().getName());
        }
        if (ixAsString.equals(ixStart)) {
            ixAsString = "No investigations peformed";
        }

        //Procedures - {procedures}
        String prStart = " " + "<br/>";
        String prAsString = prStart;
        for (ClinicalFindingValue pr : getEncounterProcedures()) {
            prAsString += escapeHtmlText(pr.getItemValue().getName());
        }
        if (prAsString.equals(prStart)) {
            prAsString = "No Procedures performed";
        }
        //

        String allergyStart = "Allergies " + "<br/>";
        String allergiesAsString = allergyStart;
        for (ClinicalFindingValue cf : getPatientAllergies()) {
            if (cf != null) {
                String allergyName = cf.getAllergyTypeAndName();
                String details = cf.getAllergyRemark();
                allergiesAsString += escapeHtmlText(allergyName + (details == null || details.isEmpty() ? "" : " - " + details)) + "<br/>";
            }
        }
        if (allergiesAsString.equals(allergyStart)) {
            allergiesAsString = "No Allergies";
        }

        String routeineMedicineStart = "Routeine Medicines " + "<br/>";
        String routineMedicinesAsString = "";
        for (ClinicalFindingValue rx : getPatientMedicines()) {
            if (rx != null && rx.getPrescription() != null) {
                String medicineName = rx.getPrescription().getItem() != null ? rx.getPrescription().getItem().getName() : "";
                String dose = rx.getPrescription().getDose() != null ? String.valueOf(rx.getPrescription().getDose()) : "";
                String doseUnit = rx.getPrescription().getDoseUnit() != null ? rx.getPrescription().getDoseUnit().getName() : "";
                String frequency = rx.getPrescription().getFrequencyUnit() != null ? rx.getPrescription().getFrequencyUnit().getName() : "";
                String duration = rx.getPrescription().getDuration() != null ? String.valueOf(rx.getPrescription().getDuration()) : "";
                String durationUnit = rx.getPrescription().getDurationUnit() != null ? rx.getPrescription().getDurationUnit().getName() : "";

                routineMedicinesAsString += escapeHtmlText(medicineName + " " + dose + " " + doseUnit + " - " + frequency + " - " + duration + " " + durationUnit) + "<br/>";
            }
        }
        if (routineMedicinesAsString.equals(routeineMedicineStart)) {
            routineMedicinesAsString = "Not on any routeine medicines";
        }

        String pastDxStart = " " + "<br/>";
        String pastDxAsString = pastDxStart;
        for (ClinicalFindingValue dx : getPatientDiagnoses()) {
            if (dx != null) {
                String diagnosisName = dx.getItemValue() != null && dx.getItemValue().getName() != null ? dx.getItemValue().getName() : "";
                String details = dx.getStringValue() != null ? dx.getStringValue() : "";
                pastDxAsString += escapeHtmlText(diagnosisName + (details.isEmpty() ? "" : " - " + details)) + "<br/>";
            }
        }
        if (pastDxAsString.equals(pastDxStart)) {
            pastDxAsString = "No Significant Past History";
        }

        String currentDxAsString = "";
        for (ClinicalFindingValue dx : getEncounterDiagnoses()) {
            if (dx != null) {
                String diagnosisName = dx.getItemValue() != null && dx.getItemValue().getName() != null ? dx.getItemValue().getName() : "";
                String details = dx.getStringValue() != null ? dx.getStringValue() : "";

                currentDxAsString += escapeHtmlText(diagnosisName + (details.isEmpty() ? "" : " - " + details)) + "<br/>";
            }
        }

        // Credit company placeholders — use the user-selected EncounterCreditCompany if set,
        // otherwise fall back to the first one linked to this encounter.
        String creditCompanyName = "";
        String creditCompanyAddress = "";
        String policyNo = "";
        String referenceNo = "";
        String creditLimit = "";
        String creditCompanyContact = "";
        String companyAmount = "";
        Institution creditCompanyInstitution = null;
        EncounterCreditCompany ecc = getSelectedEncounterCreditCompany();
        if (ecc == null) {
            String jpqlCC = "select ecc from EncounterCreditCompany ecc "
                    + "where ecc.retired = false and ecc.patientEncounter = :pe "
                    + "order by ecc.id asc";
            Map<String, Object> ccParams = new HashMap<>();
            ccParams.put("pe", e);
            List<EncounterCreditCompany> creditCompanies = encounterCreditCompanyFacade.findByJpql(jpqlCC, ccParams, 1);
            if (creditCompanies != null && !creditCompanies.isEmpty()) {
                ecc = creditCompanies.get(0);
            }
        }
        if (ecc != null) {
            if (ecc.getInstitution() != null) {
                creditCompanyName = ecc.getInstitution().getName() != null ? ecc.getInstitution().getName() : "";
                creditCompanyAddress = ecc.getInstitution().getAddress() != null ? ecc.getInstitution().getAddress() : "";
            }
            policyNo = ecc.getPolicyNo() != null ? ecc.getPolicyNo() : "";
            referenceNo = ecc.getReferanceNo() != null ? ecc.getReferanceNo() : "";
            creditLimit = ecc.getCreditLimit() > 0 ? String.format("%,.2f", ecc.getCreditLimit()) : "";
            creditCompanyInstitution = ecc.getInstitution();
            double commitment = fetchCreditCompanyCommitment(e, creditCompanyInstitution);
            if (commitment <= 0) {
                commitment = ecc.getCreditLimit();
            }
            companyAmount = commitment > 0 ? String.format("%,.2f", commitment) : "";
        } else if (e.getCreditCompany() != null) {
            creditCompanyInstitution = e.getCreditCompany();
            creditCompanyName = e.getCreditCompany().getName() != null ? e.getCreditCompany().getName() : "";
            creditCompanyAddress = e.getCreditCompany().getAddress() != null ? e.getCreditCompany().getAddress() : "";
            double commitment = fetchCreditCompanyCommitment(e, creditCompanyInstitution);
            if (commitment <= 0) {
                commitment = e.getCreditLimit();
            }
            companyAmount = commitment > 0 ? String.format("%,.2f", commitment) : "";
        }
        if (creditCompanyInstitution != null) {
            if (creditCompanyInstitution.getContactPerson() != null
                    && creditCompanyInstitution.getContactPerson().getName() != null) {
                creditCompanyContact = creditCompanyInstitution.getContactPerson().getName();
            }
            if (creditCompanyContact.trim().isEmpty() && creditCompanyInstitution.getContactPersonName() != null) {
                creditCompanyContact = creditCompanyInstitution.getContactPersonName();
            }
        }

        String finalBill = String.format("%,.2f", e.getNetTotal());
        String finalBillNo = e.getFinalBill() != null && e.getFinalBill().getDeptId() != null
                ? e.getFinalBill().getDeptId() : "";

        String institutionName = e.getInstitution() != null && e.getInstitution().getName() != null
                ? e.getInstitution().getName() : "";
        String departmentName = e.getDepartment() != null && e.getDepartment().getName() != null
                ? e.getDepartment().getName() : "";
        String doctorName = "";
        Staff doctor = e.getOpdDoctor() != null ? e.getOpdDoctor() : e.getReferringDoctor();
        if (doctor != null && doctor.getPerson() != null && doctor.getPerson().getNameWithTitle() != null) {
            doctorName = doctor.getPerson().getNameWithTitle();
        }
        String letterDate = CommonFunctions.formatDate(new Date(), sessionController.getApplicationPreference().getLongDateFormat());

        output = input.replace("{name}", escapeHtmlText(name))
                .replace("{age}", escapeHtmlText(age))
                .replace("{comments}", escapeHtmlText(comments))
                .replace("{sex}", escapeHtmlText(sex))
                .replace("{address}", escapeHtmlText(address))
                .replace("{phone}", escapeHtmlText(phone))
                .replace("{bht}", escapeHtmlText(bht))
                .replace("{doa}", escapeHtmlText(doa))
                .replace("{dod}", escapeHtmlText(dod))
                .replace("{medicines}", medicinesAsString)
                .replace("{rx}", inpatientRx)
                .replace("{drx}", drxString)
                .replace("{rr}", escapeHtmlText(rr))
                .replace("{ix}", ixAsString)
                .replace("{procedures}", prAsString)
                .replace("{past-dx}", pastDxAsString)
                .replace("{routine-medicines}", routineMedicinesAsString)
                .replace("{allergies}", allergiesAsString)
                .replace("{visit-date}", escapeHtmlText(visitDate))
                .replace("{height}", escapeHtmlText(height))
                .replace("{weight}", escapeHtmlText(weight))
                .replace("{bmi}", escapeHtmlText(bmi))
                .replace("{dx}", currentDxAsString)
                .replace("{bp}", escapeHtmlText(bp))
                .replace("{pr}", escapeHtmlText(pulseRate))
                .replace("{pfr}", escapeHtmlText(pfr))
                .replace("{sat}", escapeHtmlText(saturation))
                .replace("{temp-series}", escapeHtmlText(tempSeries))
                .replace("{bp-series}", escapeHtmlText(bpSeries))
                .replace("{pr-series}", escapeHtmlText(prSeries))
                .replace("{rr-series}", escapeHtmlText(rrSeries))
                .replace("{sat-series}", escapeHtmlText(satSeries))
                .replace("{credit_company}", escapeHtmlText(creditCompanyName))
                .replace("{credit_company_address}", escapeHtmlText(creditCompanyAddress))
                .replace("{policy_no}", escapeHtmlText(policyNo))
                .replace("{reference_no}", escapeHtmlText(referenceNo))
                .replace("{credit_limit}", escapeHtmlText(creditLimit))
                .replace("{credit_company_contact}", escapeHtmlText(creditCompanyContact))
                .replace("{company_amount}", escapeHtmlText(companyAmount))
                .replace("{final_bill_no}", escapeHtmlText(finalBillNo))
                .replace("{institution}", escapeHtmlText(institutionName))
                .replace("{department}", escapeHtmlText(departmentName))
                .replace("{doctor}", escapeHtmlText(doctorName))
                .replace("{letter_date}", escapeHtmlText(letterDate))
                .replace("{final_bill}", escapeHtmlText(finalBill))
                .replace("{patient_name}", escapeHtmlText(name))
                .replace("{patient_age}", escapeHtmlText(age))
                .replace("{patient_sex}", escapeHtmlText(sex));
        return CardHtmlSanitizer.sanitize(output);

    }

    /**
     * The amount the credit company committed to pay, as allocated when the
     * final bill was processed (one commitment bill per company). Returns 0
     * when the admission has not been finalised yet.
     */
    private double fetchCreditCompanyCommitment(PatientEncounter e, Institution company) {
        if (e == null || company == null || e.getFinalBill() == null) {
            return 0;
        }
        // Scoped to the current final bill: a re-versioned final bill leaves the
        // earlier version's commitment bill un-cancelled, so summing by encounter would double count.
        String jpql = "select sum(b.netTotal) from Bill b "
                + " where b.retired = false and b.cancelled = false "
                + " and b.billTypeAtomic = :bta "
                + " and b.referenceBill = :fb "
                + " and b.creditCompany = :cc";
        Map<String, Object> m = new HashMap<>();
        m.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        m.put("fb", e.getFinalBill());
        m.put("cc", company);
        return billFacade.findDoubleByJpql(jpql, m);
    }

    public StreamedContent getImage() throws IOException {
        FacesContext context = FacesContext.getCurrentInstance();

        if (context.getCurrentPhaseId() == PhaseId.RENDER_RESPONSE) {
            // So, we're rendering the HTML. Return a stub StreamedContent so that it will generate right URL.
            return DefaultStreamedContent.builder().build();
        } else {
            // So, browser is requesting the image. Get ID value from actual request param.
            String id = context.getExternalContext().getRequestParameterMap().get("id");
            ClinicalFindingValue image = clinicalFindingValueFacade.find(Long.valueOf(id)); // Assuming 'service' is your EJB session bean.
            String imageType = image.getImageType();
            if (imageType == null || imageType.trim().equals("")) {
                imageType = "image/png";
            }
            return DefaultStreamedContent.builder()
                    .contentType(imageType)
                    .stream(() -> new ByteArrayInputStream(image.getImageValue()))
                    .build();
        }
    }

    public void updateEncounterImages() {
    }

    public void listInstitutionEncounters() {
        String jpql = "select e "
                + " from PatientEncounter e "
                + " where e.retired=:ret "
                + " and e.institution=:ins "
                + " and e.encounterDate between :fd and :td "
                + "order by e.id";
        Map m = new HashMap();
        m.put("ret", false);
        m.put("ins", sessionController.getInstitution());
        m.put("fd", fromDate);
        m.put("td", toDate);
        items = getFacade().findByJpql(jpql, m);
    }

    public List<String> completeClinicalComments(String qry) {
        if (current == null || current.getComments() == null) {
            completeRx(qry);
            return completeStrings;
        }
        String c = current.getComments();
        int intHx = c.lastIndexOf(getSessionController().getUserPreference().getAbbreviationForHistory());
        int intEx = c.lastIndexOf(getSessionController().getUserPreference().getAbbreviationForExamination());
        int intIx = c.lastIndexOf(getSessionController().getUserPreference().getAbbreviationForInvestigations());
        int intRx = c.lastIndexOf(getSessionController().getUserPreference().getAbbreviationForTreatments());
        int intMx = c.lastIndexOf(getSessionController().getUserPreference().getAbbreviationForManagement());

        //   ////// // System.out.println("intHx = " + intHx);
        //   ////// // System.out.println("intEx = " + intEx);
        //   ////// // System.out.println("intIx = " + intIx);
        //   ////// // System.out.println("intRx = " + intRx);
        //   ////// // System.out.println("intMx = " + intMx);
        ClinicalField lastField = ClinicalField.History;
        int lastValue = intHx;

        if (intEx > lastValue) {
            lastField = ClinicalField.Examination;
            lastValue = intEx;
        }

        if (intIx > lastValue) {
            lastField = ClinicalField.Investigations;
            lastValue = intIx;
        }

        if (intRx > lastValue) {
            lastField = ClinicalField.Treatments;
            lastValue = intRx;
        }

        if (intMx > lastValue) {
            lastField = ClinicalField.Management;
            lastValue = intMx;
        }

        switch (lastField) {
            case History:
                completeHx(qry);
                break;
            case Examination:
                completeEx(qry);
                break;
            case Investigations:
                completeIx(qry);
                break;
            case Treatments:
                completeRx(qry);
                break;
            default:
                completeStrings = completeItem(qry);
        }

        return completeStrings;
    }

    public List<String> completeItem(String qry) {
        //   ////// // System.out.println("complete item");
        if (qry == null) {
            qry = "";
        }
        String sql;
        sql = "select c.name from Item c where c.retired=false and "
                + "(c.name) like :q "
                + "order by c.name";
        Map tmpMap = new HashMap();
        tmpMap.put("q", qry.toUpperCase() + "%");
        return getFacade().findString(sql, tmpMap);
    }

    public String createInvestigationChart() {

        String s = "";
        int i = 0;
        SimpleDateFormat format = new SimpleDateFormat("yy-MM-dd");
        String val = "";

        List<PatientReportItemValue> privs = fillPatientReportItemValue(current.getPatient(), graphInvestigationItem);
        List<InvestigationResultForGraph> grs = new ArrayList<>();

        for (PatientReportItemValue v : privs) {
            boolean dateFound = false;
            Double dblVal = null;
            try {
                if (v.getDoubleValue() != null) {
                    dblVal = v.getDoubleValue();
                } else if (v.getStrValue() != null) {
                    dblVal = Double.parseDouble(v.getStrValue());
                }
                if (dblVal != null) {

                    i++;

                    dateFound = true;

                    s += "'" + format.format(v.getPatientReport().getPatientInvestigation().getSampledAt()) + "'";
                    if (i != getEncounters().size()) {
                        s += ", ";
                    }

                    val += dblVal + "";
                    if (i != getEncounters().size()) {
                        val += ", ";
                    }
                }

            } catch (Exception e) {

            }
            for (InvestigationResultForGraph g : grs) {
                if (g.getDates().equals(v.getPatientReport().getApproveAt())) {

                }
            }

        }

        setChartNameSeries(s);
        setChartDataSeries1(val);
        setValues1Name(graphInvestigationItem.getName());
        setChartName(graphInvestigationItem.getName() + " Chart");
        setChartString(getSingleLineChartString());
        return "/emr/chart";
    }

    public List<PatientReportItemValue> fillPatientReportItemValue(Patient patient, InvestigationItem ii) {
        Map m = new HashMap();
        m.put("p", patient);
        m.put("it", ii);
        String sql;
        sql = "Select v "
                + " from PatientReportItemValue v "
                + " where "
                + " v.patientReport.patientInvestigation.patient=:p "
                + " and v.investigationItem=:it "
                + " order by v.patientReport.patientInvestigation.id";
        return getPiFacade().findByJpql(sql, m);
    }

    public void completeHx(String qry) {
        //   ////// // System.out.println("complete hx");
        if (qry == null) {
            qry = "";
        }
        String sql;
        sql = "select c.name from Item c where c.retired=false and "
                + "type(c)= :cls and "
                + "c.symanticType=:st and "
                + "(c.name) like :q "
                + "order by c.name";
        Map tmpMap = new HashMap();
        tmpMap.put("cls", ClinicalEntity.class);
        tmpMap.put("st", SymanticType.Symptom);
        tmpMap.put("q", qry.toUpperCase() + "%");
        completeStrings = getFacade().findString(sql, tmpMap, TemporalType.TIMESTAMP);
    }

    public void completeEx(String qry) {

        //   ////// // System.out.println("complete ex");
        if (qry == null) {
            qry = "";
        }
        String sql;
        sql = "select c.name from Item c where c.retired=false and "
                + "type(c)= :cls and "
                + "c.symanticType=:st and "
                + "(c.name) like :q "
                + "order by c.name";
        Map tmpMap = new HashMap();
        tmpMap.put("cls", ClinicalEntity.class);
        tmpMap.put("st", SymanticType.Sign);
        tmpMap.put("q", qry.toUpperCase() + "%");
        completeStrings = getFacade().findString(sql, tmpMap, TemporalType.TIMESTAMP);
    }

    public void completeIx(String qry) {
        //   ////// // System.out.println("complete Ix");
        if (qry == null) {
            qry = "";
        }
        String sql;
        sql = "select c.name from Investigation c where c.retired=false and "
                + "(c.name) like :q "
                + "order by c.name";
        Map tmpMap = new HashMap();
        tmpMap.put("q", qry.toUpperCase() + "%");
        completeStrings = getFacade().findString(sql, tmpMap, TemporalType.TIMESTAMP);
    }

    public void completeRx(String qry) {
        //   ////// // System.out.println("complete rx");
        //   ////// // System.out.println("qry = " + qry);
        if (qry == null) {
            qry = "";
        }
        String sql;
        sql = "select c.name from Item c where c.retired=false and "
                + "(type(c)= :amp or type(c)= :vmp or "
                + "type(c)= :vtm or "
                + "(type(c)= :ce and c.symanticType=:st)) "
                + "and (c.name) like :q "
                + "order by c.name";
        //////// // System.out.println(sql);
        Map tmpMap = new HashMap();
        tmpMap.put("amp", Amp.class);
        tmpMap.put("vmp", Vmp.class);
        tmpMap.put("vtm", Vmp.class);
        tmpMap.put("ce", ClinicalEntity.class);
        tmpMap.put("st", SymanticType.Pharmacologic_Substance);
        tmpMap.put("q", qry.toUpperCase() + "%");
        completeStrings = getFacade().findString(sql, tmpMap);
    }

    public String navigateToListInstitutionEncounters() {
        items = null;
        return "/emr/reports/visits";
    }

    public void generateAndAddDocumentFromTemplate() {
        if (selectedDocumentTemplate == null) {
            JsfUtil.addErrorMessage("Select a template");
            return;
        }
        if (requiresCreditCompanySelection()) {
            JsfUtil.addErrorMessage("This admission has multiple linked credit companies. Please select one before generating.");
            return;
        }
        String generatedDoc = generateDocumentFromTemplate(selectedDocumentTemplate, current);
        ClinicalFindingValue ref = new ClinicalFindingValue();
        ref.setClinicalFindingValueType(ClinicalFindingValueType.VisitDocument);
        ref.setItemValue(selectedDocumentTemplate.getItem());
        ref.setLobValue(generatedDoc);
        ref.setStringValue(selectedDocumentTemplate.getName());
        ref.setDocumentTemplate(selectedDocumentTemplate);
        ref.setEncounter(current);
        ref.setOrderNo(getEncounterDocuments().size() + 1);
        clinicalFindingValueFacade.create(ref);
        encounterReferral = ref;
        getEncounterDocuments().add(ref);
    }

    private static String escapeHtmlText(String s) {
        return s == null ? "" : org.apache.commons.text.StringEscapeUtils.escapeHtml4(s).replace("'", "&#39;");
    }

    /**
     * Card and letter HTML (AI output, or what the editor posts) is shown with
     * escape="false"; see {@link CardHtmlSanitizer}. Null becomes "".
     */
    private static String sanitizeCardHtml(String html) {
        return html == null ? "" : CardHtmlSanitizer.sanitize(html);
    }

    /**
     * True when an AI key is configured. AI generation is an optional extra;
     * diagnosis cards must never depend on it.
     */
    public boolean isAiConfigured() {
        String apiKey = configOptionApplicationController.getShortTextValueByKey("AI Chat - Claude API Key", "");
        return apiKey != null && !apiKey.trim().isEmpty();
    }

    /**
     * Creates a diagnosis card without AI: from the selected template (with
     * placeholders filled), or a blank editable card when no template is chosen.
     */
    public void createDiagnosisCardManually() {
        if (current == null) {
            JsfUtil.addErrorMessage("No encounter selected");
            return;
        }
        // No credit-company check here: the Diagnosis Cards page has no picker, and the
        // card is edited before printing. Template placeholders fall back to the first
        // linked credit company, as the AI card does.
        String html = "";
        String cardTitle = "Diagnosis Card";
        if (selectedDocumentTemplate != null) {
            html = generateDocumentFromTemplate(selectedDocumentTemplate, current);
            if (selectedDocumentTemplate.getName() != null && !selectedDocumentTemplate.getName().trim().isEmpty()) {
                cardTitle = selectedDocumentTemplate.getName();
            }
        }
        if (html == null || html.trim().isEmpty()) {
            html = "<p><br/></p>";
        }
        ClinicalFindingValue ref = new ClinicalFindingValue();
        ref.setClinicalFindingValueType(ClinicalFindingValueType.VisitDocument);
        if (selectedDocumentTemplate != null) {
            ref.setItemValue(selectedDocumentTemplate.getItem());
            ref.setDocumentTemplate(selectedDocumentTemplate);
        }
        ref.setLobValue(html);
        ref.setStringValue(cardTitle);
        ref.setEncounter(current);
        double maxOrderNo = 0;
        for (ClinicalFindingValue d : getEncounterDocuments()) {
            if (d.getOrderNo() > maxOrderNo) {
                maxOrderNo = d.getOrderNo();
            }
        }
        ref.setOrderNo(maxOrderNo + 1);
        clinicalFindingValueFacade.create(ref);
        encounterReferral = ref;
        getEncounterDocuments().add(ref);
        editingDiagnosisCard = true;
        JsfUtil.addSuccessMessage("Diagnosis card created. Edit it, then Save, then View, then Print.");
    }

    public void generateDiagnosisCardWithAi() {
        if (current == null) {
            JsfUtil.addErrorMessage("No encounter selected");
            return;
        }

        String apiKey = configOptionApplicationController.getShortTextValueByKey("AI Chat - Claude API Key", "");
        if (apiKey == null || apiKey.trim().isEmpty()) {
            JsfUtil.addErrorMessage("AI API key is not configured. Please set 'AI Chat - Claude API Key' in application settings.");
            return;
        }

        String model = configOptionApplicationController.getShortTextValueByKey("AI Chat - Claude Model", "claude-sonnet-4-20250514");
        Integer maxTokensConfig = configOptionApplicationController.getIntegerValueByKey("AI Chat - Max Tokens", 4096);
        int maxTokens = (maxTokensConfig != null && maxTokensConfig > 0) ? Math.max(maxTokensConfig, 8192) : 8192;

        String clinicalSummary = buildClinicalDataSummary(current);
        String systemPrompt = buildDiagnosisCardSystemPrompt();
        String cardTitle = "AI Generated Diagnosis Card";
        if (selectedDocumentTemplate != null
                && selectedDocumentTemplate.getContents() != null
                && !selectedDocumentTemplate.getContents().trim().isEmpty()) {
            systemPrompt += "\n\nTEMPLATE INSTRUCTIONS (follow these exactly while preserving the rules above):\n"
                    + selectedDocumentTemplate.getContents().trim();
            cardTitle = selectedDocumentTemplate.getName();
        }

        try {
            AnthropicApiService.AnthropicResponse response = anthropicApiService.sendMessage(
                    apiKey,
                    model,
                    maxTokens,
                    systemPrompt,
                    new ArrayList<>(),
                    clinicalSummary,
                    null,
                    null
            );

            if (response == null || response.getContent() == null || response.getContent().trim().isEmpty()) {
                JsfUtil.addErrorMessage("AI returned an empty response. Please try again.");
                return;
            }

            String html = response.getContent().trim();
            // Strip markdown fences if present
            if (html.startsWith("```html")) {
                html = html.substring(7);
            } else if (html.startsWith("```")) {
                html = html.substring(3);
            }
            if (html.endsWith("```")) {
                html = html.substring(0, html.length() - 3);
            }
            html = sanitizeCardHtml(html.trim());

            ClinicalFindingValue ref = new ClinicalFindingValue();
            ref.setClinicalFindingValueType(ClinicalFindingValueType.VisitDocument);
            ref.setLobValue(html);
            ref.setStringValue(cardTitle);
            ref.setEncounter(current);
            ref.setOrderNo(getEncounterDocuments().size() + 1);
            clinicalFindingValueFacade.create(ref);
            encounterReferral = ref;
            getEncounterDocuments().add(ref);
            JsfUtil.addSuccessMessage("Diagnosis card generated with AI");
        } catch (Exception ex) {
            Logger.getLogger(InpatientClinicalDataController.class.getName()).log(Level.SEVERE, "AI diagnosis card generation failed", ex);
            JsfUtil.addErrorMessage("AI generation failed: " + ex.getMessage());
        }
    }

    public void generateLetterWithAi() {
        if (current == null) {
            JsfUtil.addErrorMessage("No encounter selected");
            return;
        }
        if (requiresCreditCompanySelection()) {
            JsfUtil.addErrorMessage("This admission has multiple linked credit companies. Please select one before generating.");
            return;
        }

        String apiKey = configOptionApplicationController.getShortTextValueByKey("AI Chat - Claude API Key", "");
        if (apiKey == null || apiKey.trim().isEmpty()) {
            JsfUtil.addErrorMessage("AI API key is not configured. Please set 'AI Chat - Claude API Key' in application settings.");
            return;
        }

        String model = configOptionApplicationController.getShortTextValueByKey("AI Chat - Claude Model", "claude-sonnet-4-20250514");
        Integer maxTokensConfig = configOptionApplicationController.getIntegerValueByKey("AI Chat - Max Tokens", 4096);
        int maxTokens = (maxTokensConfig != null && maxTokensConfig > 0) ? Math.max(maxTokensConfig, 4096) : 4096;

        String clinicalSummary = buildLetterDataSummary(current);
        String systemPrompt = buildLetterSystemPrompt();
        String letterTitle = "AI Generated Letter";
        if (selectedDocumentTemplate != null
                && selectedDocumentTemplate.getContents() != null
                && !selectedDocumentTemplate.getContents().trim().isEmpty()) {
            systemPrompt += "\n\nTEMPLATE INSTRUCTIONS (follow these exactly while preserving the rules above):\n"
                    + selectedDocumentTemplate.getContents().trim();
            letterTitle = selectedDocumentTemplate.getName();
        }

        try {
            AnthropicApiService.AnthropicResponse response = anthropicApiService.sendMessage(
                    apiKey,
                    model,
                    maxTokens,
                    systemPrompt,
                    new ArrayList<>(),
                    clinicalSummary,
                    null,
                    null
            );

            if (response == null || response.getContent() == null || response.getContent().trim().isEmpty()) {
                JsfUtil.addErrorMessage("AI returned an empty response. Please try again.");
                return;
            }

            String html = response.getContent().trim();
            if (html.startsWith("```html")) html = html.substring(7);
            else if (html.startsWith("```")) html = html.substring(3);
            if (html.endsWith("```")) html = html.substring(0, html.length() - 3);
            html = sanitizeCardHtml(html.trim());

            ClinicalFindingValue ref = new ClinicalFindingValue();
            ref.setClinicalFindingValueType(ClinicalFindingValueType.VisitDocument);
            ref.setLobValue(html);
            ref.setStringValue(letterTitle);
            ref.setEncounter(current);
            ref.setOrderNo(getEncounterDocuments().size() + 1);
            clinicalFindingValueFacade.create(ref);
            encounterReferral = ref;
            getEncounterDocuments().add(ref);
            JsfUtil.addSuccessMessage("Letter generated with AI");
        } catch (Exception ex) {
            Logger.getLogger(InpatientClinicalDataController.class.getName()).log(Level.SEVERE, "AI letter generation failed", ex);
            JsfUtil.addErrorMessage("AI generation failed: " + ex.getMessage());
        }
    }

    private String buildLetterSystemPrompt() {
        return "You are a medical correspondence formatter for a hospital information system. "
                + "Your task is to generate a professional formal letter in HTML format based on the patient and admission data provided.\n\n"
                + "RULES:\n"
                + "1. Output ONLY the HTML markup. No markdown fencing, no explanations, no preamble.\n"
                + "2. Use inline CSS styles on every element. The output must be self-contained and suitable for printing.\n"
                + "3. Format as a formal letter: sender block (hospital/institution), date, recipient block (credit company or patient), salutation, body paragraphs, closing.\n"
                + "4. OMIT any field that has no meaningful data.\n"
                + "5. NEVER fabricate, infer, or add clinical or financial data that is not provided. Only use the data given.\n"
                + "6. The letter should fit on an A4 page when printed.\n"
                + "7. The INSTITUTION name must appear prominently in the header.\n"
                + "8. If credit company information is provided, address the letter to the credit company.\n"
                + "9. Include BHT number, admission date, patient name and diagnosis in the letter body.\n"
                + "10. The letter date must be today's date as provided in the data.\n"
                + "11. If a final bill value is provided, include it when referring to the outstanding/total amount.\n";
    }

    private String buildLetterDataSummary(PatientEncounter e) {
        StringBuilder sb = new StringBuilder(buildClinicalDataSummary(e));

        EncounterCreditCompany ecc = getSelectedEncounterCreditCompany();
        if (ecc == null) {
            String jpqlCC = "select ecc from EncounterCreditCompany ecc "
                    + "where ecc.retired = false and ecc.patientEncounter = :pe order by ecc.id asc";
            Map<String, Object> ccParams = new HashMap<>();
            ccParams.put("pe", e);
            List<EncounterCreditCompany> companies = encounterCreditCompanyFacade.findByJpql(jpqlCC, ccParams, 1);
            if (companies != null && !companies.isEmpty()) {
                ecc = companies.get(0);
            }
        }
        if (ecc != null) {
            sb.append("\nCREDIT COMPANY:\n");
            if (ecc.getInstitution() != null) {
                sb.append("  Name: ").append(ecc.getInstitution().getName() != null ? ecc.getInstitution().getName() : "").append("\n");
                sb.append("  Address: ").append(ecc.getInstitution().getAddress() != null ? ecc.getInstitution().getAddress() : "").append("\n");
            }
            if (ecc.getPolicyNo() != null && !ecc.getPolicyNo().isEmpty())
                sb.append("  Policy No: ").append(ecc.getPolicyNo()).append("\n");
            if (ecc.getReferanceNo() != null && !ecc.getReferanceNo().isEmpty())
                sb.append("  Reference No: ").append(ecc.getReferanceNo()).append("\n");
            if (ecc.getCreditLimit() > 0)
                sb.append("  Credit Limit: ").append(String.format("%.2f", ecc.getCreditLimit())).append("\n");
        } else if (e.getCreditCompany() != null) {
            sb.append("\nCREDIT COMPANY:\n");
            sb.append("  Name: ").append(e.getCreditCompany().getName() != null ? e.getCreditCompany().getName() : "").append("\n");
            sb.append("  Address: ").append(e.getCreditCompany().getAddress() != null ? e.getCreditCompany().getAddress() : "").append("\n");
        }
        sb.append("\nFINAL BILL VALUE: ").append(String.format("%.2f", e.getNetTotal())).append("\n");
        sb.append("\nLETTER DATE: ").append(CommonFunctions.formatDate(new Date(), sessionController.getApplicationPreference().getLongDateFormat())).append("\n");
        return sb.toString();
    }

    private String buildClinicalDataSummary(PatientEncounter e) {
        StringBuilder sb = new StringBuilder();

        String name = e.getPatient().getPerson().getNameWithTitle();
        String age = e.getPatient().getPerson().getAgeAsString() != null ? e.getPatient().getPerson().getAgeAsString() : "";
        String sex = e.getPatient().getPerson().getSex() != null ? e.getPatient().getPerson().getSex().name() : "";
        String bht = e.getBhtNo() != null ? e.getBhtNo() : "";
        String doa = CommonFunctions.formatDate(e.getDateOfAdmission(), sessionController.getApplicationPreference().getLongDateFormat());
        String institutionName = (e.getInstitution() != null && e.getInstitution().getName() != null)
                ? e.getInstitution().getName() : sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        // Prefer the confirmed clinical discharge datetime on the admission; fall back to encounter discharge date
        String dod;
        if (e.getClinicalDischargeDateTime() != null) {
            dod = CommonFunctions.formatDate(e.getClinicalDischargeDateTime(), sessionController.getApplicationPreference().getLongDateFormat());
        } else if (e.getDateOfDischarge() != null) {
            dod = CommonFunctions.formatDate(e.getDateOfDischarge(), sessionController.getApplicationPreference().getLongDateFormat());
        } else {
            dod = CommonFunctions.formatDate(new Date(), sessionController.getApplicationPreference().getLongDateFormat()) + " (still admitted)";
        }

        sb.append("INSTITUTION: ").append(institutionName).append("\n");
        sb.append("PATIENT: ").append(name).append(", ").append(age).append(", ").append(sex).append("\n");
        sb.append("BHT: ").append(bht).append(", DOA: ").append(doa).append(", DOD: ").append(dod).append("\n\n");

        List<PatientEncounter> assessments = fillAssessmentsForEncounter(e);
        PatientEncounter latest = assessments.isEmpty() ? e : assessments.get(assessments.size() - 1);

        sb.append("VITAL SIGNS:\n");
        String bp = latest.getBp() != null ? latest.getBp() : (e.getBp() != null ? e.getBp() : "");
        String pr = latest.getPr() != null ? latest.getPr() + " bpm" : (e.getPr() != null ? e.getPr() + " bpm" : "");
        String rr = latest.getRespiratoryRate() != null ? latest.getRespiratoryRate() + " bpm" : (e.getRespiratoryRate() != null ? e.getRespiratoryRate() + " bpm" : "");
        String sat = latest.getSaturation() != null ? latest.getSaturation() + "" : (e.getSaturation() != null ? e.getSaturation() + "" : "");
        String pfr = latest.getPfr() != null ? latest.getPfr() + "" : (e.getPfr() != null ? e.getPfr() + "" : "");
        String weight = CommonFunctions.formatNumber(latest.getWeight() != null && latest.getWeight() > 0 ? latest.getWeight() : e.getWeight(), "0.0") + " kg";
        String height = CommonFunctions.formatNumber(latest.getHeight() != null && latest.getHeight() > 0 ? latest.getHeight() : e.getHeight(), "0") + " cm";
        String bmi = latest.getBmiFormatted() != null && !latest.getBmiFormatted().isEmpty() ? latest.getBmiFormatted() : e.getBmiFormatted();
        sb.append("  BP: ").append(bp).append(", PR: ").append(pr).append(", RR: ").append(rr);
        sb.append(", SpO2: ").append(sat).append(", PFR: ").append(pfr).append("\n");
        sb.append("  Ht: ").append(height).append(", Wt: ").append(weight).append(", BMI: ").append(bmi).append("\n");

        String tempSeries = buildVitalSeries(assessments, a -> a.getTemperature() != null ? a.getTemperature().toString() : null);
        String bpSeries = buildVitalSeries(assessments, a -> a.getBp());
        String prSeries = buildVitalSeries(assessments, a -> a.getPr() != null ? a.getPr().toString() : null);
        String rrSeries = buildVitalSeries(assessments, a -> a.getRespiratoryRate() != null ? a.getRespiratoryRate().toString() : null);
        String satSeries = buildVitalSeries(assessments, a -> a.getSaturation() != null ? a.getSaturation().toString() : null);
        if (!tempSeries.isEmpty() || !bpSeries.isEmpty()) {
            sb.append("VITAL TRENDS:\n");
            if (!tempSeries.isEmpty()) sb.append("  Temp: ").append(tempSeries).append("\n");
            if (!bpSeries.isEmpty()) sb.append("  BP: ").append(bpSeries).append("\n");
            if (!prSeries.isEmpty()) sb.append("  PR: ").append(prSeries).append("\n");
            if (!rrSeries.isEmpty()) sb.append("  RR: ").append(rrSeries).append("\n");
            if (!satSeries.isEmpty()) sb.append("  SpO2: ").append(satSeries).append("\n");
        }
        sb.append("\n");

        sb.append("CURRENT DIAGNOSIS:\n");
        for (ClinicalFindingValue dx : getEncounterDiagnoses()) {
            if (dx != null) {
                String diagName = dx.getItemValue() != null && dx.getItemValue().getName() != null ? dx.getItemValue().getName() : "";
                String details = dx.getStringValue() != null ? dx.getStringValue() : "";
                sb.append("  - ").append(diagName);
                if (!details.isEmpty()) sb.append(" (").append(details).append(")");
                sb.append("\n");
            }
        }
        sb.append("\n");

        sb.append("PAST MEDICAL HISTORY:\n");
        boolean hasPastDx = false;
        for (ClinicalFindingValue dx : getPatientDiagnoses()) {
            if (dx != null) {
                String diagName = dx.getItemValue() != null && dx.getItemValue().getName() != null ? dx.getItemValue().getName() : "";
                String details = dx.getStringValue() != null ? dx.getStringValue() : "";
                sb.append("  - ").append(diagName);
                if (!details.isEmpty()) sb.append(" (").append(details).append(")");
                sb.append("\n");
                hasPastDx = true;
            }
        }
        if (!hasPastDx) sb.append("  No significant past history\n");
        sb.append("\n");

        sb.append("ALLERGIES:\n");
        boolean hasAllergies = false;
        for (ClinicalFindingValue cf : getPatientAllergies()) {
            if (cf != null) {
                String allergyName = cf.getAllergyTypeAndName();
                String details = cf.getAllergyRemark();
                sb.append("  - ").append(allergyName);
                if (!details.isEmpty()) sb.append(" (").append(details).append(")");
                sb.append("\n");
                hasAllergies = true;
            }
        }
        if (!hasAllergies) sb.append("  No known allergies\n");
        sb.append("\n");

        sb.append("INVESTIGATIONS:\n");
        boolean hasIx = false;
        for (ClinicalFindingValue ix : getEncounterInvestigations()) {
            sb.append("  - ").append(ix.getItemValue().getName()).append("\n");
            hasIx = true;
        }
        if (!hasIx) sb.append("  No investigations performed\n");
        sb.append("\n");

        sb.append("PROCEDURES:\n");
        boolean hasProc = false;
        for (ClinicalFindingValue proc : getEncounterProcedures()) {
            sb.append("  - ").append(proc.getItemValue().getName()).append("\n");
            hasProc = true;
        }
        if (!hasProc) sb.append("  No procedures performed\n");
        sb.append("\n");

        // Surgery details from theater
        Map<String, Object> surgParams = new HashMap<>();
        surgParams.put("bt", BillType.SurgeryBill);
        surgParams.put("pe", e);
        surgParams.put("ret", false);
        List<Bill> surgeryBills = billFacade.findByJpql(
                "select b from Bill b where b.billType=:bt and b.patientEncounter=:pe and b.retired=:ret order by b.createdAt",
                surgParams);
        if (surgeryBills != null && !surgeryBills.isEmpty()) {
            sb.append("SURGERIES / OPERATIONS:\n");
            for (Bill surgBill : surgeryBills) {
                PatientEncounter proc = surgBill.getProcedure();
                String surgName = (proc != null && proc.getItem() != null)
                        ? proc.getItem().getName()
                        : (surgBill.getItem() != null ? surgBill.getItem().getName() : "Surgery");
                sb.append("  Procedure: **").append(surgName).append("**\n");
                if (proc != null && proc.getFromTime() != null) {
                    sb.append("  Start: ").append(proc.getFromTime()).append("\n");
                }
                if (proc != null && proc.getToTime() != null) {
                    sb.append("  End: ").append(proc.getToTime()).append("\n");
                }
                if (proc != null) {
                    // Surgical team
                    Map<String, Object> compParams = new HashMap<>();
                    compParams.put("proc", proc);
                    compParams.put("ret", false);
                    List<EncounterComponent> components = encounterComponentFacade.findByJpql(
                            "select ec from EncounterComponent ec where ec.patientEncounter=:proc and ec.retired=:ret",
                            compParams);
                    if (components != null) {
                        for (EncounterComponent ec : components) {
                            if (ec.getPatientEncounterComponentType() == null || ec.getStaff() == null) continue;
                            String staffName = ec.getStaff().getPerson() != null ? ec.getStaff().getPerson().getNameWithTitle() : ec.getStaff().getName();
                            switch (ec.getPatientEncounterComponentType()) {
                                case Performed_By:
                                    sb.append("  Surgeon: ").append(staffName).append("\n");
                                    break;
                                case Assisted_by:
                                    sb.append("  Assistant: ").append(staffName).append("\n");
                                    break;
                                case Ananesthesia_by:
                                    sb.append("  Anaesthetist: ").append(staffName).append("\n");
                                    break;
                                default:
                                    break;
                            }
                        }
                    }
                    if (proc.getComments() != null && !proc.getComments().isEmpty()) {
                        sb.append("  Operative Notes: ").append(proc.getComments()).append("\n");
                    }
                }
            }
            sb.append("\n");
        }

        sb.append("INPATIENT MEDICATIONS (Rx):\n");
        boolean hasRx = false;
        for (ClinicalFindingValue cf : getEncounterMedicines()) {
            if (cf != null && cf.getPrescription() != null) {
                String rxName = cf.getPrescription().getItem() != null ? cf.getPrescription().getItem().getName() : "";
                String dose = cf.getPrescription().getDose() != null ? String.format("%.0f", cf.getPrescription().getDose()) : "";
                String doseUnit = cf.getPrescription().getDoseUnit() != null ? cf.getPrescription().getDoseUnit().getName() : "";
                String freqUnit = cf.getPrescription().getFrequencyUnit() != null ? cf.getPrescription().getFrequencyUnit().getName() : "";
                String dur = cf.getPrescription().getDuration() != null ? String.format("%.0f", cf.getPrescription().getDuration()) : "";
                String durUnit = cf.getPrescription().getDurationUnit() != null ? cf.getPrescription().getDurationUnit().getName() : "";
                sb.append("  - ").append(rxName).append(" ").append(dose).append(" ").append(doseUnit)
                  .append(" ").append(freqUnit).append(" ").append(dur).append(" ").append(durUnit).append("\n");
                hasRx = true;
            }
        }
        if (!hasRx) sb.append("  None\n");
        sb.append("\n");

        sb.append("DISCHARGE MEDICATIONS (DRx):\n");
        boolean hasDrx = false;
        for (ClinicalFindingValue cf : getDischargeMedicines()) {
            if (cf != null && cf.getPrescription() != null) {
                String rxName = cf.getPrescription().getItem() != null ? cf.getPrescription().getItem().getName() : "";
                String dose = cf.getPrescription().getDose() != null ? String.format("%.0f", cf.getPrescription().getDose()) : "";
                String doseUnit = cf.getPrescription().getDoseUnit() != null ? cf.getPrescription().getDoseUnit().getName() : "";
                String freqUnit = cf.getPrescription().getFrequencyUnit() != null ? cf.getPrescription().getFrequencyUnit().getName() : "";
                String dur = cf.getPrescription().getDuration() != null ? String.format("%.0f", cf.getPrescription().getDuration()) : "";
                String durUnit = cf.getPrescription().getDurationUnit() != null ? cf.getPrescription().getDurationUnit().getName() : "";
                sb.append("  - ").append(rxName).append(" ").append(dose).append(" ").append(doseUnit)
                  .append(" ").append(freqUnit).append(" ").append(dur).append(" ").append(durUnit).append("\n");
                hasDrx = true;
            }
        }
        if (!hasDrx) sb.append("  None\n");
        sb.append("\n");

        sb.append("ROUTINE MEDICINES:\n");
        for (ClinicalFindingValue rx : getPatientMedicines()) {
            if (rx != null && rx.getPrescription() != null) {
                String medName = rx.getPrescription().getItem() != null ? rx.getPrescription().getItem().getName() : "";
                String dose = rx.getPrescription().getDose() != null ? String.valueOf(rx.getPrescription().getDose()) : "";
                String doseUnit = rx.getPrescription().getDoseUnit() != null ? rx.getPrescription().getDoseUnit().getName() : "";
                String freq = rx.getPrescription().getFrequencyUnit() != null ? rx.getPrescription().getFrequencyUnit().getName() : "";
                sb.append("  - ").append(medName).append(" ").append(dose).append(" ").append(doseUnit).append(" ").append(freq).append("\n");
            }
        }
        sb.append("\n");

        // Clinical discharge details
        Map<String, Object> dischargeParams = new HashMap<>();
        dischargeParams.put("parent", e);
        dischargeParams.put("type", PatientEncounterType.ClinicalDischarge);
        dischargeParams.put("ret", false);
        List<PatientEncounter> dischargeRecords = ejbFacade.findByJpql(
                "select pe from PatientEncounter pe where pe.parentEncounter=:parent and pe.patientEncounterType=:type and pe.retired=:ret order by pe.id desc",
                dischargeParams, 1);
        if (dischargeRecords != null && !dischargeRecords.isEmpty()) {
            PatientEncounter dr = dischargeRecords.get(0);
            sb.append("CLINICAL DISCHARGE DETAILS:\n");
            if (dr.getDischargeCondition() != null && dr.getDischargeCondition().getName() != null) {
                sb.append("  Discharge Condition: ").append(dr.getDischargeCondition().getName()).append("\n");
            }
            if (dr.getComments() != null && !dr.getComments().isEmpty()) {
                sb.append("  Discharge Summary: ").append(dr.getComments()).append("\n");
            }
            List<ClinicalFindingValue> dischargeDiagnoses = fillEncounterDiagnoses(dr);
            if (dischargeDiagnoses != null && !dischargeDiagnoses.isEmpty()) {
                sb.append("  Discharge Diagnoses:\n");
                for (ClinicalFindingValue dx : dischargeDiagnoses) {
                    if (dx != null && dx.getItemValue() != null) {
                        sb.append("    - ").append(dx.getItemValue().getName()).append("\n");
                    }
                }
            }
            if (dr.getFollowUpPlan() != null && !dr.getFollowUpPlan().isEmpty()) {
                sb.append("  Follow-Up Plan: ").append(dr.getFollowUpPlan()).append("\n");
            }
            if (dr.getActivityInstructions() != null && !dr.getActivityInstructions().isEmpty()) {
                sb.append("  Activity Instructions: ").append(dr.getActivityInstructions()).append("\n");
            }
            if (dr.getDietInstructions() != null && !dr.getDietInstructions().isEmpty()) {
                sb.append("  Diet Instructions: ").append(dr.getDietInstructions()).append("\n");
            }
            sb.append("\n");
        }

        String comments = current.getComments() != null ? current.getComments() : "";
        if (!comments.isEmpty()) {
            sb.append("COMMENTS: ").append(comments).append("\n");
        }

        return sb.toString();
    }

    private String buildDiagnosisCardSystemPrompt() {
        return "You are a clinical document formatter for a hospital information system. "
                + "Your task is to generate a professional Diagnosis & Treatment Card in HTML format based on the clinical data provided.\n\n"
                + "RULES:\n"
                + "1. Output ONLY the HTML table markup. No markdown fencing, no explanations, no preamble.\n"
                + "2. Use inline CSS styles on every element. The output must be self-contained and suitable for printing.\n"
                + "3. Use a single <table> layout similar to the sample template below, but adapt sections as appropriate for the case.\n"
                + "4. OMIT any section that has no meaningful data (do not show empty sections).\n"
                + "5. NEVER fabricate, infer, or add clinical data that is not provided. Only use the data given.\n"
                + "6. Use professional medical formatting: proper headings, clean borders, readable font sizes.\n"
                + "7. The card should fit on an A4 page when printed.\n"
                + "8. The INSTITUTION name (if provided) must appear prominently in the header in bold.\n"
                + "9. Procedure/surgery names must always be rendered in <b>bold</b>.\n"
                + "10. Surgeon and Anaesthetist names (if provided) must appear clearly labelled under the surgery section.\n"
                + "11. DOD must be taken from the clinical discharge record date; if it shows '(still admitted)' render it in a distinct colour (e.g. orange).\n\n"
                + "SAMPLE TEMPLATE STRUCTURE (adapt loosely, do not copy verbatim):\n"
                + SAMPLE_DIAGNOSIS_CARD_TEMPLATE;
    }

    private static final String SAMPLE_DIAGNOSIS_CARD_TEMPLATE
            = "<table style=\"width:100%; border:1px solid #333; border-collapse:collapse; font-family:Arial,sans-serif; font-size:12px;\">\n"
            + "<tr><td colspan=\"4\" style=\"text-align:center; padding:10px; border-bottom:2px solid #333;\">\n"
            + "<div style=\"font-size:16px; font-weight:bold;\">HOSPITAL NAME</div>\n"
            + "<div style=\"font-size:14px; font-weight:bold; text-decoration:underline; margin-top:6px;\">DIAGNOSIS &amp; TREATMENT CARD</div>\n"
            + "</td></tr>\n"
            + "<tr><td style=\"padding:4px 8px; font-weight:bold;\">Name:</td><td colspan=\"3\">{name}</td></tr>\n"
            + "<tr><td style=\"padding:4px 8px; font-weight:bold;\">Age:</td><td>{age}</td><td style=\"font-weight:bold;\">Sex:</td><td>{sex}</td></tr>\n"
            + "<tr><td style=\"padding:4px 8px; font-weight:bold;\">BHT:</td><td>{bht}</td><td style=\"font-weight:bold;\">DOA:</td><td>{doa}</td></tr>\n"
            + "<tr><td colspan=\"4\" style=\"border-top:2px solid #333;\"></td></tr>\n"
            + "<tr><td colspan=\"4\" style=\"padding:6px 8px;\"><b>VITAL SIGNS</b><br/>BP, PR, RR, SpO2, Height, Weight, BMI</td></tr>\n"
            + "<tr><td colspan=\"4\" style=\"padding:6px 8px;\"><b>DIAGNOSIS</b><br/>{dx}</td></tr>\n"
            + "<tr><td colspan=\"4\" style=\"padding:6px 8px;\"><b>PAST MEDICAL HISTORY</b><br/>{past-dx}</td></tr>\n"
            + "<tr><td colspan=\"4\" style=\"padding:6px 8px;\"><b>ALLERGIES</b><br/>{allergies}</td></tr>\n"
            + "<tr><td colspan=\"4\" style=\"padding:6px 8px;\"><b>INVESTIGATIONS</b><br/>{ix}</td></tr>\n"
            + "<tr><td colspan=\"4\" style=\"padding:6px 8px;\"><b>PROCEDURES</b><br/>{procedures}</td></tr>\n"
            + "<tr><td colspan=\"4\" style=\"padding:6px 8px;\"><b>TREATMENT (Rx)</b><br/>{rx}</td></tr>\n"
            + "<tr><td colspan=\"4\" style=\"padding:6px 8px;\"><b>DISCHARGE TREATMENT (DRx)</b><br/>{drx}</td></tr>\n"
            + "<tr><td colspan=\"4\" style=\"border-top:2px solid #333; padding:8px;\">Date: {visit-date}</td></tr>\n"
            + "</table>";

    public String listAllEncounters() {
        Date startTime = new Date();

        String jpql;
        Map m = new HashMap();
        jpql = "select pe from PatientEncounter pe where pe.retired=false and pe.createdAt between :fd and :td ";
        m.put("fd", fromDate);
        m.put("td", toDate);
        if (institution != null) {
            jpql = jpql + " and pe.department.institution=:ins ";
            m.put("ins", institution);

        } else if (department != null) {
            jpql = jpql + " and pe.department=:dep ";
            m.put("dep", department);
        }
        if (doctor != null) {
            jpql = jpql + " and pe.opdDoctor=:doc ";
            m.put("doc", doctor);
        }
        items = getFacade().findByJpql(jpql, m, TemporalType.TIMESTAMP);

        return "/clinical/clinical_reports_all_opd_visits?faces-redirect=true";
    }

    public void listPeriodEncounters() {
        String jpql;
        Map m = new HashMap();
        jpql = "select pe from PatientEncounter pe where pe.retired=false and pe.createdAt between :fd and :td ";
        m.put("fd", fromDate);
        m.put("td", toDate);
        if (institution != null) {
            jpql = jpql + " and pe.department.institution=:ins ";
            m.put("ins", institution);

        } else if (department != null) {
            jpql = jpql + " and pe.department=:dep ";
            m.put("dep", department);
        }
        if (doctor != null) {
            jpql = jpql + " and pe.opdDoctor=:doc ";
            m.put("doc", doctor);
        }
        items = getFacade().findByJpql(jpql, m);

    }

    public void addEncounterProcedure() {
        if (current == null) {
            JsfUtil.addErrorMessage("Please select a visit");
            return;
        }
        if (encounterProcedure == null) {
            JsfUtil.addErrorMessage("Please select a procedure");
            return;
        }
        if (encounterProcedure.getItemValue() == null) {
            JsfUtil.addErrorMessage("Please select a procedure");
            return;
        }
        saveNewClinicalAssessmentBeforeAddingFindings();
        takeOpenVisit(encounterProcedure);
        if (encounterProcedure.getId() == null) {
            clinicalFindingValueFacade.create(encounterProcedure);
        } else {
            clinicalFindingValueFacade.edit(encounterProcedure);
        }

        current.getClinicalFindingValues().add(encounterProcedure);
        getFacade().edit(current);

        getEncounterFindingValues().add(encounterProcedure);
        setEncounterProcedures(fillEncounterProcedures(current));

        encounterProcedure = null;

        JsfUtil.addSuccessMessage("Procedure added");

    }

    public void saveEncounterReferral() {
        if (encounterReferral == null) {
            JsfUtil.addErrorMessage("Nothing to save");
            return;
        }
        if (!isDocumentOfOpenVisit()) {
            return;
        }
        // The editor posts the HTML through a hidden field; clean it before it is stored and shown unescaped
        encounterReferral.setLobValue(sanitizeCardHtml(encounterReferral.getLobValue()));
        if (encounterReferral.getId() == null) {
            clinicalFindingValueFacade.create(encounterReferral);
            JsfUtil.addSuccessMessage("Saved");
        } else {
            clinicalFindingValueFacade.edit(encounterReferral);
            JsfUtil.addSuccessMessage("Saved");
        }
    }

    public void removeEncounterReferral() {
        if (encounterReferral == null) {
            JsfUtil.addErrorMessage("Nothing to save");
            return;
        }
        if (!isDocumentOfOpenVisit()) {
            return;
        }
        encounterReferral.setRetired(true);
        if (encounterReferral.getLobValue() != null) {
            encounterReferral.setLobValue(sanitizeCardHtml(encounterReferral.getLobValue()));
        }
        encounterDocuments.remove(encounterReferral);
        if (encounterReferral.getId() == null) {
            clinicalFindingValueFacade.create(encounterReferral);
            JsfUtil.addSuccessMessage("Removed");
        } else {
            clinicalFindingValueFacade.edit(encounterReferral);
            JsfUtil.addSuccessMessage("Removed");
        }
    }

    public void addEncounterInvestigation() {
        if (current == null) {
            JsfUtil.addErrorMessage("Please select a visit");
            return;
        }
        if (encounterInvestigation == null) {
            JsfUtil.addErrorMessage("Please select a procedure");
            return;
        }
        if (encounterInvestigation.getItemValue() == null) {
            JsfUtil.addErrorMessage("Please select an investigation");
            return;
        }
        takeOpenVisit(encounterInvestigation);
        if (encounterInvestigation.getId() == null) {
            clinicalFindingValueFacade.create(encounterInvestigation);
        } else {
            clinicalFindingValueFacade.edit(encounterInvestigation);
        }
        current.getClinicalFindingValues().add(encounterInvestigation);
        getFacade().edit(current);

        getEncounterFindingValues().add(encounterInvestigation);
        setEncounterInvestigations(fillEncounterInvestigations(current));

        encounterInvestigation = null;

        JsfUtil.addSuccessMessage("Investigation added");

    }

    public void addDx() {
        if (diagnosis == null) {
            JsfUtil.addErrorMessage("Please select a diagnosis");
            return;
        }
        if (current == null) {
            JsfUtil.addErrorMessage("Please select a visit");
            return;
        }
        saveNewClinicalAssessmentBeforeAddingFindings();
        ClinicalFindingValue dx = new ClinicalFindingValue();
        dx.setItemValue(diagnosis);
//        dx.setClinicalEntity(diagnosis);
        dx.setClinicalFindingValueType(ClinicalFindingValueType.VisitDiagnosis);
        dx.setEncounter(current);
        dx.setPerson(current.getPatient().getPerson());
        dx.setStringValue(diagnosis.getName());
        dx.setLobValue(diagnosisComments);
        clinicalFindingValueFacade.create(dx);
        encounterFindingValues.add(dx);
        diagnosis = null;
        diagnosisComments = "";
        encounterDiagnoses = fillEncounterDiagnoses(current);
        JsfUtil.addSuccessMessage("Diagnosis added");
    }

    public void addDxAndRx() {
        if (diagnosis == null) {
            JsfUtil.addErrorMessage("Please select a diagnosis");
            return;
        }
        if (current == null) {
            JsfUtil.addErrorMessage("Please select a visit");
            return;
        }
        ClinicalFindingValue dx = new ClinicalFindingValue();
        dx.setItemValue(diagnosis);
//        dx.setClinicalEntity(diagnosis);
        dx.setEncounter(current);
        dx.setPerson(current.getPatient().getPerson());
        dx.setStringValue(diagnosis.getName());
        dx.setLobValue(diagnosisComments);
        current.getClinicalFindingValues().add(dx);
        getFacade().edit(current);

        List<PrescriptionTemplate> dxitems;

        if (getCurrent().getWeight() != null && getCurrent().getWeight() > 0.1) {
            dxitems = favouriteController.listFavouriteItems(diagnosis, PrescriptionTemplateType.FavouriteDiagnosis, current.getWeight());
        } else if (getCurrent().getPatient() != null && getCurrent().getPatient().getAgeInDays() != null) {
            Long ageInDays = getCurrent().getPatient().getAgeInDays();
            dxitems = favouriteController.listFavouriteItems(diagnosis, PrescriptionTemplateType.FavouriteDiagnosis, null, ageInDays);
        } else {
            return;
        }
        if (dxitems == null) {
            return;
        }
        if (dxitems.isEmpty()) {
            return;
        }
        for (PrescriptionTemplate iu : dxitems) {
            if (iu.getItem() == null) {
                continue;
            }

            List<PrescriptionTemplate> availableFavouriteMedicines = null;
            PrescriptionTemplate addingMedicine;

            if (getCurrent().getWeight() != null && getCurrent().getWeight() > 0.1) {
                availableFavouriteMedicines = favouriteController.listFavouriteItems(iu.getItem(), PrescriptionTemplateType.FavouriteMedicine, current.getWeight());
            } else if (getCurrent().getPatient() != null && getCurrent().getPatient().getAgeInDays() != null) {
                Long ageInDays = getCurrent().getPatient().getAgeInDays();
//                availableFavouriteMedicines = favouriteController.listFavouriteItems(iu.getItem(), PrescriptionTemplate.FavouriteMedicine, null, ageInDays);
            }

            if (availableFavouriteMedicines == null) {
                continue;
            }

            if (availableFavouriteMedicines.isEmpty()) {
                continue;
            }

            if (availableFavouriteMedicines.size() > 1) {
                //TODO: Need to select the best out of the available
                addingMedicine = availableFavouriteMedicines.get(0);
            } else {
                addingMedicine = availableFavouriteMedicines.get(0);

            }
            Prescription p = new Prescription();
            p.setItem(addingMedicine.getItem());
            p.setCategory(addingMedicine.getCategory());
            p.setDepartment(sessionController.getDepartment());
            p.setInstitution(sessionController.getInstitution());
            p.setDose(addingMedicine.getDose());
            p.setDoseUnit(addingMedicine.getDoseUnit());
            p.setDuration(addingMedicine.getDuration());
            p.setDurationUnit(addingMedicine.getDurationUnit());
            p.setEncounter(getCurrent());
            p.setFrequencyUnit(addingMedicine.getFrequencyUnit());
            p.setIssue(addingMedicine.getIssue());
            p.setIssueUnit(addingMedicine.getIssueUnit());
            //to do
            p.setOrderNo((double) getCurrent().getClinicalFindingValues().size() + 1);
            p.setPatient(getCurrent().getPatient());
            p.setWebUser(sessionController.getLoggedUser());

            p.setCreatedAt(new Date());
            p.setCreater(sessionController.getLoggedUser());
            try {

            } catch (Exception e) {

            }

            encounterMedicine.setPrescription(p);
            encounterMedicine.setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
            clinicalFindingValueFacade.create(encounterMedicine);
            //TO Do

        }

        save(getCurrent());

        getEncounterFindingValues().add(dx);
        fillEncounterDiagnoses(current);

        diagnosis = null;
        diagnosisComments = "";
        JsfUtil.addSuccessMessage("Diagnosis and Medicines added");
//        setCurrent(getFacade().find(current.getId()));
    }

    public void save(PatientEncounter encounter) {
        if (encounter.getId() != null) {
            getFacade().edit(encounter);
        } else {
            getFacade().create(encounter);
        }
    }

    public void addRxWithoutDx() {
//        if (diagnosis == null) {
//            JsfUtil.addErrorMessage("Please select a diagnosis");
//            return;
//        }
//        if (current == null) {
//            JsfUtil.addErrorMessage("Please select a visit");
//            return;
//        }
//        List<PrescriptionTemplate> dxitems;
//
//        if (getCurrent().getWeight() != null && getCurrent().getWeight() > 0.1) {
//            To Do
////            dxitems = favouriteController.listFavouriteItems(diagnosis, ItemUsageType.FavouriteDiagnosis, current.getWeight());
//        } else if (getCurrent().getPatient() != null && getCurrent().getPatient().getAgeInDays() != null) {
//            System.out.println("by age");
//            Long ageInDays = getCurrent().getPatient().getAgeInDays();
//            System.out.println("ageInDays = " + ageInDays);
//           To Do
//            //dxitems = favouriteController.listFavouriteItems(diagnosis, ItemUsageType.FavouriteDiagnosis, null, ageInDays);
//        } else {
//            return;
//        }
//        if (dxitems == null) {
//            return;
//        }
//        if (dxitems.isEmpty()) {
//            return;
//        }
//        for (PrescriptionTemplate iu : dxitems) {
//            if (iu.getItem() == null) {
//                continue;
//            }
//
//            List<ItemUsage> availableFavouriteMedicines = null;
//            ItemUsage addingMedicine;
//
//            if (getCurrent().getWeight() != null && getCurrent().getWeight() > 0.1) {
////                availableFavouriteMedicines = favouriteController.listFavouriteItems(iu.getItem(), ItemUsageType.FavouriteMedicine, current.getWeight());
//            } else if (getCurrent().getPatient() != null && getCurrent().getPatient().getAgeInDays() != null) {
//                System.out.println("by age");
//                Long ageInDays = getCurrent().getPatient().getAgeInDays();
//                System.out.println("ageInDays = " + ageInDays);
////                availableFavouriteMedicines = favouriteController.listFavouriteItems(iu.getItem(), ItemUsageType.FavouriteMedicine, null, ageInDays);
//            }
//
//            System.out.println("availableFavouriteMedicines = " + availableFavouriteMedicines);
//            if (availableFavouriteMedicines == null) {
//                continue;
//            }
//
//            System.out.println("availableFavouriteMedicines.isEmpty() = " + availableFavouriteMedicines.isEmpty());
//            if (availableFavouriteMedicines.isEmpty()) {
//                continue;
//            }
//
//            System.out.println("availableFavouriteMedicines.size() = " + availableFavouriteMedicines.size());
//            if (availableFavouriteMedicines.size() > 1) {
//                //TODO: Need to select the best out of the available
//                addingMedicine = availableFavouriteMedicines.get(0);
//            } else {
//                addingMedicine = availableFavouriteMedicines.get(0);
//
//            }
//            Prescription p = new Prescription();
//            System.out.println("addingMedicine = " + addingMedicine);
//            p.setItem(addingMedicine.getItem());
//            p.setCategory(addingMedicine.getCategory());
//            p.setDepartment(sessionController.getDepartment());
//            p.setInstitution(sessionController.getInstitution());
//            p.setDose(addingMedicine.getDose());
//            p.setDoseUnit(addingMedicine.getDoseUnit());
//            p.setDuration(addingMedicine.getDuration());
//            p.setDurationUnit(addingMedicine.getDurationUnit());
//            p.setEncounter(getCurrent());
//            p.setFrequencyUnit(addingMedicine.getFrequencyUnit());
//            p.setIssue(addingMedicine.getIssue());
//            p.setIssueUnit(addingMedicine.getIssueUnit());
//            p.setOrderNo((double) getCurrent().getPrescriptions().size() + 1);
//            p.setPatient(getCurrent().getPatient());
//            p.setWebUser(sessionController.getLoggedUser());
//
//            p.setCreatedAt(new Date());
//            p.setCreater(sessionController.getLoggedUser());
//            try {
//
//            } catch (Exception e) {
//
//            }
//            System.out.println("getCurrent().getPrescriptions() = " + getCurrent().getPrescriptions());
//            getCurrent().getPrescriptions().add(p);
//            System.out.println("p = " + p);
//            System.out.println("getCurrent().getPrescriptions() = " + getCurrent().getPrescriptions());
//
//        }
//
//        save(getCurrent());
//
//        diagnosis = null;
//        diagnosisComments = "";
//        JsfUtil.addSuccessMessage("Medicines for Diagnosis added.");
////        setCurrent(getFacade().find(current.getId()));
    }

    public List<PatientEncounter> getEncounters() {
        return encounters;
    }

    public List<PatientEncounter> fillCurrentPatientEncounters(PatientEncounter pe) {
        Map m = new HashMap();
        m.put("p", pe.getPatient());
        m.put("pe", pe);
        String sql;
        sql = "Select e from PatientEncounter e where e.patient=:p and e!=:pe order by e.id desc";
        return getFacade().findByJpql(sql, m);
    }

    public List<ClinicalFindingValue> fillPatientAllergies(Patient patient) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>(ClinicalFindingValueType.patientAllergyTypes());
        return fillCurrentPatientClinicalFindingValues(patient, clinicalFindingValueTypes);
    }

    public List<ClinicalFindingValue> fillPatientDiagnoses(Patient patient) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.PatientDiagnosis);
        return fillCurrentPatientClinicalFindingValues(patient, clinicalFindingValueTypes);
    }

    public List<ClinicalFindingValue> fillPatientMedicines(Patient patient) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.PatientMedicine);
        return fillCurrentPatientClinicalFindingValues(patient, clinicalFindingValueTypes);
    }

    public List<ClinicalFindingValue> fillEncounterMedicines(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitMedicine);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    public List<ClinicalFindingValue> fillDischargeMedicines(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitDischargeMedicine);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    public List<ClinicalFindingValue> fillPatientImages(Patient patient) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.PatientImage);
        return fillCurrentPatientClinicalFindingValues(patient, clinicalFindingValueTypes);
    }

    public List<ClinicalFindingValue> fillPatientDiadnosticImages(Patient patient) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.PatientDiagnosticImage);
        return fillCurrentPatientClinicalFindingValues(patient, clinicalFindingValueTypes);
    }

    public List<ClinicalFindingValue> fillCurrentPatientClinicalFindingValues(Patient patient) {
        return fillCurrentPatientClinicalFindingValues(patient, null);
    }

    public List<ClinicalFindingValue> fillCurrentPatientClinicalFindingValues(Patient patient, List<ClinicalFindingValueType> clinicalFindingValueTypes) {
        Map m = new HashMap();
        m.put("p", patient);

        m.put("ret", false);
        String jpql;
        ClinicalFindingValue e = new ClinicalFindingValue();
        e.getPatient();
        jpql = "Select e "
                + " from ClinicalFindingValue e "
                + " where e.patient=:p "
                + " and e.retired=:ret ";

        if (clinicalFindingValueTypes != null) {
            m.put("ts", clinicalFindingValueTypes);
            jpql += " and e.clinicalFindingValueType in :ts ";
        }

        jpql += " order by e.orderNo";
        return clinicalFindingValueFacade.findByJpql(jpql, m);
    }

    public List<ClinicalFindingValue> fillCurrentEncounterFindingValues(PatientEncounter encounter, List<ClinicalFindingValueType> clinicalFindingValueTypes) {
        List<ClinicalFindingValue> vs;
        Map m = new HashMap();
        m.put("e", encounter);
        m.put("ret", false);
        String sql;
        ClinicalFindingValue e = new ClinicalFindingValue();
        e.getPatient();
        sql = "Select e "
                + " from ClinicalFindingValue e "
                + " where e.encounter=:e "
                + " and e.retired=:ret ";
        if (clinicalFindingValueTypes != null) {
            sql += " and e.clinicalFindingValueType in :ts ";
            m.put("ts", clinicalFindingValueTypes);
        }
        sql += " order by e.orderNo";
        vs = clinicalFindingValueFacade.findByJpql(sql, m);
        if (vs == null) {
            vs = new ArrayList<>();
        }
        return vs;
    }

    public List<ClinicalFindingValue> loadCurrentEncounterFindingValues(PatientEncounter encounter, List<ClinicalFindingValueType> clinicalFindingValueTypes) {
        List<ClinicalFindingValue> vs = new ArrayList<>();
        if (encounterFindingValues == null) {
            encounterFindingValues = fillEncounterFindingValues(current);
        }
        if (encounterFindingValues == null) {
            encounterFindingValues = new ArrayList<>();
        }
        for (ClinicalFindingValue v : encounterFindingValues) {
            if (v == null) {
                continue;
            }
            boolean canAdd = false;
            for (ClinicalFindingValueType t : clinicalFindingValueTypes) {
                if (v.getClinicalFindingValueType() != null) {
                    if (v.getClinicalFindingValueType() == t) {
                        canAdd = true;
                    }
                }
            }
            if (canAdd) {
                vs.add(v);
            }
        }
        return vs;
    }

    public String navigateToOldOpdVisitFromSearch() {
        if (current == null) {
            JsfUtil.addErrorMessage("Nothing");
            return "";
        }
        if (current.getPatientEncounterType() == null) {
            JsfUtil.addErrorMessage("No Encounter Type");
            return "";
        }
        if (current.getPatient() == null) {
            JsfUtil.addErrorMessage("No Patient");
            return "";
        }
        PatientEncounter opdVisit = current;
        opdVisit.setPatientEncounterType(PatientEncounterType.OpdVisit);
        setStartedEncounter(opdVisit);
        fillCurrentPatientLists(current.getPatient());
        fillCurrentEncounterLists(opdVisit);
        return "/emr/opd_visit";
    }

    private static final String PAGE_OF_ANOTHER_ADMISSION = "Nothing was saved. Another record was opened after this page. "
            + "Open the record of this page again and enter the values again.";

    /** The clinical pages of an admission call this before each phase. See {@link ShownPageCheck}. */
    public void checkVisitOfPage(PhaseEvent event) {
        if (isPageOfOpenRecords(event) && isBeforeUse(event) && current != null && current.getId() != null
                && !isSameVisit(visitOfLists, current)) {
            fillCurrentPatientLists(current.getPatient());
            fillCurrentEncounterLists(current);
        }
    }

    /** The ward medicine page calls this before each phase. */
    public void checkAdmissionOfWardMedicines(PhaseEvent event) {
        if (isPageOfOpenRecords(event) && isBeforeUse(event) && parentAdmission != null
                && !isSameVisit(admissionOfWardMedicines, parentAdmission)) {
            fillAdmissionWardMedicines(parentAdmission);
        }
    }

    /** The timeline of the ward medicines calls this before each phase. */
    public void checkAdmissionOfTimeline(PhaseEvent event) {
        if (isPageOfOpenRecords(event) && isBeforeUse(event) && parentAdmission != null) {
            if (!isSameVisit(admissionOfWardMedicines, parentAdmission)) {
                fillAdmissionWardMedicines(parentAdmission);
            }
            if (!isSameVisit(admissionOfTimeline, parentAdmission)) {
                buildWardMedicineTimeline();
            }
        }
    }

    /** The list of assessments uses only the admission. */
    public void checkAdmissionOfAssessments(PhaseEvent event) {
        if (ShownPageCheck.check(event, PAGE_OF_ANOTHER_ADMISSION, "growl", shown(parentAdmission)) && isBeforeUse(event)
                && !isSameVisit(admissionOfAssessments, parentAdmission)) {
            fillClinicalAssessments();
        }
    }

    private boolean isPageOfOpenRecords(PhaseEvent event) {
        ShownPageCheck.Shown visit = shown(getCurrent());
        ShownPageCheck.Shown admission = shown(parentAdmission);
        if (opening.isChangedTo(visit, admission)) {
            forgetEntriesOfOtherRecords();
        }
        return ShownPageCheck.check(event, PAGE_OF_ANOTHER_ADMISSION, "growl", visit, admission, opening.asShown());
    }

    /** Entries that are not saved, and selected rows, must not go from one record to the next. */
    private void forgetEntriesOfOtherRecords() {
        encounterInvestigation = keepEntryOfOpenVisit(encounterInvestigation);
        encounterProcedure = keepEntryOfOpenVisit(encounterProcedure);
        encounterImage = keepEntryOfOpenVisit(encounterImage);
        encounterReferral = keepEntryOfOpenVisit(encounterReferral);
        encounterMedicine = null;
        dischargeMedicine = null;
        admissionWardMedicine = null;
        diagnosis = null;
        diagnosisComments = "";
        removingCfv = null;
        removingClinicalFindingValue = null;
        selectedDischargeMedicinesToIssue = null;
        selectedWardMedicinesToRequest = null;
        selectedWardMedicineToOmit = null;
        selectedWardMedicineToChange = null;
        selectedTimelineMedicine = null;
        selectedTimelineAdministration = null;
        medicationAdministrationController.closeDialogs();
    }

    private ClinicalFindingValue keepEntryOfOpenVisit(ClinicalFindingValue entry) {
        return entry != null && isSameVisit(entry.getEncounter(), current) ? entry : null;
    }

    private static ShownPageCheck.Shown shown(PatientEncounter encounter) {
        return new ShownPageCheck.Shown(encounter, encounter == null ? null : encounter.getId());
    }

    /** Before the page reads a click, and before it is drawn in full. */
    private static boolean isBeforeUse(PhaseEvent event) {
        return event.getPhaseId() == PhaseId.APPLY_REQUEST_VALUES
                || (event.getPhaseId() == PhaseId.RENDER_RESPONSE && ShownPageCheck.isFullRender(event.getFacesContext()));
    }

    public String navigateToEncounterClinicalData() {
        if (current == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return "";
        }
        setStartedEncounter(current);
        fillCurrentPatientLists(current.getPatient());
        fillCurrentEncounterLists(current);
        return "/inward/clinical_data?faces-redirect=true";
    }

    public String navigateToAssessmentList(PatientEncounter admission) {
        this.parentAdmission = admission;
        fillClinicalAssessments();
        return "/inward/inward_clinical_assessment_list?faces-redirect=true";
    }

    public void fillClinicalAssessments() {
        admissionOfAssessments = null;
        if (parentAdmission == null) {
            clinicalAssessments = new ArrayList<>();
            return;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("parent", parentAdmission);
        m.put("type", PatientEncounterType.ClinicalAssessment);
        m.put("ret", false);
        String sql = "select e from PatientEncounter e "
                + "where e.parentEncounter=:parent "
                + "and e.patientEncounterType=:type "
                + "and e.retired=:ret "
                + "order by e.encounterDateTime desc";
        clinicalAssessments = ejbFacade.findByJpql(sql, m);
        if (clinicalAssessments == null) {
            clinicalAssessments = new ArrayList<>();
        }
        admissionOfAssessments = parentAdmission;
    }

    /**
     * Clears session-scoped per-form helpers so that switching between
     * assessments never leaks state from a previous assessment into the next.
     */
    private void resetAssessmentFormState() {
        diagnosis = null;
        diagnosisComments = "";
        encounterProcedure = null;
        removingCfv = null;
    }

    public String newClinicalAssessment() {
        resetAssessmentFormState();
        current = new PatientEncounter();
        current.setParentEncounter(parentAdmission);
        current.setPatient(parentAdmission.getPatient());
        current.setPatientEncounterType(PatientEncounterType.ClinicalAssessment);
        current.setEncounterDateTime(new Date());
        current.setInstitution(sessionController.getInstitution());
        current.setDepartment(sessionController.getDepartment());
        viewOnly = false;
        fillCurrentPatientLists(current.getPatient());
        fillCurrentEncounterLists(current);
        return "/inward/inward_clinical_assessment?faces-redirect=true";
    }

    public String viewClinicalAssessment(PatientEncounter exam) {
        resetAssessmentFormState();
        current = exam;
        viewOnly = true;
        fillCurrentPatientLists(current.getPatient());
        fillCurrentEncounterLists(current);
        return "/inward/inward_clinical_assessment?faces-redirect=true";
    }

    public String editClinicalAssessment(PatientEncounter exam) {
        resetAssessmentFormState();
        current = exam;
        viewOnly = false;
        fillCurrentPatientLists(current.getPatient());
        fillCurrentEncounterLists(current);
        return "/inward/inward_clinical_assessment?faces-redirect=true";
    }

    /**
     * A diagnosis or procedure is saved against the assessment, so a new
     * assessment is saved first when one is added before the user clicks
     * Save. Only clinical assessments are saved this way.
     */
    private void saveNewClinicalAssessmentBeforeAddingFindings() {
        if (current == null || current.getId() != null) {
            return;
        }
        if (current.getPatientEncounterType() != PatientEncounterType.ClinicalAssessment
                && current.getPatientEncounterType() != PatientEncounterType.ClinicalDischarge) {
            return;
        }
        current.setDepartment(sessionController.getDepartment());
        current.setCreatedAt(new Date());
        current.setCreater(sessionController.getLoggedUser());
        getFacade().create(current);
    }

    public String saveClinicalAssessment() {
        current.setDepartment(sessionController.getDepartment());
        if (current.getId() != null) {
            getFacade().edit(current);
            JsfUtil.addSuccessMessage("Assessment Updated Successfully.");
        } else {
            current.setCreatedAt(new Date());
            current.setCreater(sessionController.getLoggedUser());
            getFacade().create(current);
            JsfUtil.addSuccessMessage("Assessment Saved Successfully.");
        }
        fillClinicalAssessments();
        FacesContext.getCurrentInstance().getExternalContext().getFlash().setKeepMessages(true);
        return "/inward/inward_clinical_assessment_list?faces-redirect=true";
    }

    public String navigateToAssessmentListFromCapturePage() {
        fillClinicalAssessments();
        return "/inward/inward_clinical_assessment_list?faces-redirect=true";
    }

    public String navigateToCurrentAssessment() {
        if (current == null) {
            return "/inward/inward_clinical_assessment_list?faces-redirect=true";
        }
        fillCurrentPatientLists(current.getPatient());
        fillCurrentEncounterLists(current);
        return "/inward/inward_clinical_assessment?faces-redirect=true";
    }

    public String navigateToAssessmentInwardMedicines() {
        if (current == null) {
            JsfUtil.addErrorMessage("No assessment selected.");
            return "";
        }
        fillCurrentPatientLists(current.getPatient());
        fillCurrentEncounterLists(current);
        return "/inward/inward_assessment_inward_medicines?faces-redirect=true";
    }

    public String navigateToAssessmentDischargeMedicines() {
        if (current == null) {
            JsfUtil.addErrorMessage("No assessment selected.");
            return "";
        }
        fillCurrentPatientLists(current.getPatient());
        fillCurrentEncounterLists(current);
        return "/inward/inward_assessment_discharge_medicines?faces-redirect=true";
    }

    public String navigateToInwardMedicinesFromAdmission(PatientEncounter admission) {
        if (admission == null) {
            JsfUtil.addErrorMessage("No admission selected.");
            return "";
        }
        this.parentAdmission = admission;
        this.current = admission;
        forgetEntriesOfOtherVisit(admission);
        this.patient = admission.getPatient();
        this.admissionWardMedicine = null;
        this.selectedWardMedicineToOmit = null;
        this.omissionReason = null;
        this.selectedWardMedicinesToRequest = null;
        this.selectedWardMedicineToChange = null;
        this.newDose = null;
        this.newDoseUnit = null;
        this.newFrequencyUnit = null;
        fillAdmissionWardMedicines(admission);
        return "/inward/inward_ward_medicines?faces-redirect=true";
    }

    public void fillAdmissionWardMedicines(PatientEncounter admission) {
        admissionOfWardMedicines = null;
        Map<String, Object> m = new HashMap<>();
        m.put("admission", admission);
        m.put("type", ClinicalFindingValueType.VisitMedicine);
        m.put("ret", false);
        String sql = "SELECT e FROM ClinicalFindingValue e "
                + " WHERE (e.encounter = :admission OR e.encounter.parentEncounter = :admission) "
                + " AND e.clinicalFindingValueType = :type "
                + " AND e.retired = :ret "
                + " ORDER BY e.id DESC";
        admissionWardMedicines = clinicalFindingValueFacade.findByJpql(sql, m);
        if (admissionWardMedicines == null) {
            admissionWardMedicines = new ArrayList<>();
        }
        splitActiveAndPastMedicines();
        admissionOfWardMedicines = admission;
    }

    private void splitActiveAndPastMedicines() {
        activeWardMedicines = new ArrayList<>();
        pastWardMedicines = new ArrayList<>();
        Date now = new Date();
        for (ClinicalFindingValue cfv : admissionWardMedicines) {
            Prescription rx = cfv.getPrescription();
            if (rx != null && ((rx.getOmittedAt() != null && rx.getOmittedAt().before(now))
                    || (rx.getPrescribedTo() != null && rx.getPrescribedTo().before(now)))) {
                pastWardMedicines.add(cfv);
            } else {
                activeWardMedicines.add(cfv);
            }
        }
    }

    /**
     * Returns a warning string if the given item matches any recorded patient
     * allergy, or null if no match. Allergies are recorded at VTM level; the
     * prescribed item may be an AMP/VMP whose VTM is reached through the
     * AMP -> VMP -> VTM chain (AMP creation only sets {@code vmp}, so an AMP's
     * own {@code vtm} is often null). A direct match (item == allergy item) is
     * also caught.
     * <p>
     * The {@link #patientAllergies} session list is refreshed for the current
     * {@link #patient} when it is empty, because some navigation paths (e.g. the
     * ward-medicine page) set the patient without reloading allergies.
     */
    private String getAllergyWarning(Item prescribedItem) {
        return getAllergyWarning(prescribedItem, patient);
    }

    /**
     * Allergy check against the given patient, the one the medicine is saved for.
     * The session {@link #patient} can belong to another page (e.g. ward medicines
     * opened for another patient), so callers pass the patient explicitly.
     */
    private String getAllergyWarning(Item prescribedItem, Patient forPatient) {
        if (prescribedItem == null) {
            return null;
        }
        List<ClinicalFindingValue> allergies = forPatient == null ? patientAllergies : fillPatientAllergies(forPatient);
        // Refresh the session list only when it belongs to the same patient
        Patient ofLists = visitOfLists == null ? null : visitOfLists.getPatient();
        if (forPatient != null && ofLists != null && forPatient.getId() != null
                && forPatient.getId().equals(ofLists.getId())) {
            patientAllergies = allergies;
        }
        if (allergies == null || allergies.isEmpty()) {
            return null;
        }
        Set<Long> prescribedVtmIds = collectVtmIds(prescribedItem);
        for (ClinicalFindingValue allergy : allergies) {
            if (allergy == null || allergy.getItemValue() == null) {
                continue;
            }
            Item allergen = allergy.getItemValue();
            if (allergen.getId() == null) {
                continue;
            }
            // Direct match: the exact item is recorded as an allergy.
            if (allergen.getId().equals(prescribedItem.getId())) {
                return prescribedItem.getName() + " matches recorded allergy: " + allergen.getName();
            }
            // VTM-level match: any VTM the prescribed item resolves to is the allergen.
            if (prescribedVtmIds.contains(allergen.getId())) {
                return prescribedItem.getName() + " matches recorded allergy: " + allergen.getName();
            }
        }
        return null;
    }

    /**
     * Collects the VTM ids a prescribed item resolves to: its own
     * {@code vtm}, and — for an AMP — the VTM of its VMP
     * ({@code amp.getVmp().getVtm()}), since AMPs link to their VTM through the
     * VMP rather than directly.
     */
    private Set<Long> collectVtmIds(Item prescribedItem) {
        Set<Long> vtmIds = new HashSet<>();
        if (prescribedItem == null) {
            return vtmIds;
        }
        if (prescribedItem.getVtm() != null && prescribedItem.getVtm().getId() != null) {
            vtmIds.add(prescribedItem.getVtm().getId());
        }
        if (prescribedItem instanceof Amp) {
            Vmp vmp = ((Amp) prescribedItem).getVmp();
            if (vmp != null && vmp.getVtm() != null && vmp.getVtm().getId() != null) {
                vtmIds.add(vmp.getVtm().getId());
            }
        }
        return vtmIds;
    }

    public void addAdmissionWardMedicine() {
        if (parentAdmission == null || parentAdmission.getId() == null) {
            JsfUtil.addErrorMessage("No admission selected.");
            return;
        }
        if (getAdmissionWardMedicine().getPrescription().getItem() == null) {
            JsfUtil.addErrorMessage("Select Medicine");
            return;
        }
        String allergyWarning = getAllergyWarning(getAdmissionWardMedicine().getPrescription().getItem(), parentAdmission.getPatient());
        if (allergyWarning != null) {
            JsfUtil.addWarningMessage("ALLERGY ALERT: " + allergyWarning);
        }
        Prescription rx = getAdmissionWardMedicine().getPrescription();
        rx.setEncounter(parentAdmission);
        rx.setPatient(parentAdmission.getPatient());
        rx.setIndoor(true);
        rx.setPrescribedAt(new Date());
        rx.setPrescribedBy(sessionController.getLoggedUser());
        rx.setPrescribingDepartment(sessionController.getDepartment());
        rx.setPrescribedFrom(new Date());
        if (rx.getDuration() != null && rx.getDuration() > 0 && rx.getDurationUnit() == null) {
            JsfUtil.addErrorMessage("Please select a duration unit.");
            return;
        }
        if (rx.getDuration() != null && rx.getDuration() > 0 && rx.getDurationUnit() != null) {
            Date endDate = prescriptionService.calculateToDateFromDuration(
                    rx.getPrescribedFrom(), rx.getDuration(), rx.getDurationUnit());
            if (endDate != null) {
                rx.setPrescribedTo(endDate);
            }
        }
        getAdmissionWardMedicine().setEncounter(parentAdmission);
        getAdmissionWardMedicine().setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
        if (rx.getId() == null) {
            prescriptionFacade.create(rx);
        } else {
            prescriptionFacade.edit(rx);
        }
        if (getAdmissionWardMedicine().getId() == null) {
            clinicalFindingValueFacade.create(getAdmissionWardMedicine());
        } else {
            clinicalFindingValueFacade.edit(getAdmissionWardMedicine());
        }
        admissionWardMedicine = null;
        fillAdmissionWardMedicines(parentAdmission);
        JsfUtil.addSuccessMessage("Medicine Added");
    }

    public void omitAdmissionWardMedicine() {
        if (selectedWardMedicineToOmit == null || selectedWardMedicineToOmit.getPrescription() == null) {
            JsfUtil.addErrorMessage("No medicine selected to omit.");
            return;
        }
        if (!ShownPageCheck.isEntryOfDialog(selectedWardMedicineToOmit.getId())) {
            return;
        }
        if (omissionReason == null || omissionReason.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Enter an omission reason.");
            return;
        }
        Prescription rx = selectedWardMedicineToOmit.getPrescription();
        rx.setOmittedAt(new Date());
        rx.setOmittedBy(sessionController.getLoggedUser());
        rx.setOmittingDepartment(sessionController.getDepartment());
        rx.setOmissionReason(omissionReason.trim());
        prescriptionFacade.edit(rx);
        selectedWardMedicineToOmit = null;
        omissionReason = null;
        fillAdmissionWardMedicines(parentAdmission);
        JsfUtil.addSuccessMessage("Medicine Omitted");
    }

    /**
     * Pre-fills a BHT pharmacy request from the active ward medications the user
     * ticked, then navigates to the BHT request page. The user still picks (or
     * confirms the defaulted) requesting pharmacy there before settling.
     */
    public String requestSelectedWardMedicinesFromPharmacy() {
        if (parentAdmission == null || parentAdmission.getId() == null) {
            JsfUtil.addErrorMessage("No admission selected.");
            return "";
        }
        if (selectedWardMedicinesToRequest == null || selectedWardMedicinesToRequest.length == 0) {
            JsfUtil.addErrorMessage("Select at least one medicine to request.");
            return "";
        }
        if (parentAdmission.isDischarged()) {
            JsfUtil.addErrorMessage("Sorry, patient is discharged.");
            return "";
        }

        pharmacyRequestForBhtController.resetAll();
        pharmacyRequestForBhtController.setPatientEncounter(parentAdmission);

        Long admissionId = parentAdmission.getId();
        int added = 0;
        int skippedOtherAdmission = 0;
        for (ClinicalFindingValue cfv : selectedWardMedicinesToRequest) {
            if (cfv == null || cfv.getPrescription() == null || cfv.getEncounter() == null) {
                continue;
            }
            // Guard against a stale (session-scoped) selection carried over from
            // a previously-viewed admission: only request medicines that belong
            // to the current admission. Mirrors the fillAdmissionWardMedicines
            // query (encounter == admission OR encounter.parentEncounter == admission).
            Long encounterId = cfv.getEncounter().getId();
            Long parentEncounterId = cfv.getEncounter().getParentEncounter() != null
                    ? cfv.getEncounter().getParentEncounter().getId()
                    : null;
            if (!admissionId.equals(encounterId) && !admissionId.equals(parentEncounterId)) {
                skippedOtherAdmission++;
                continue;
            }
            if (pharmacyRequestForBhtController.addBillItemFromPrescription(cfv.getPrescription())) {
                added++;
            }
        }

        if (added == 0) {
            selectedWardMedicinesToRequest = null;
            if (skippedOtherAdmission > 0) {
                JsfUtil.addErrorMessage("The selected medicines do not belong to this admission. Please re-select.");
            } else {
                JsfUtil.addErrorMessage("Could not add any of the selected medicines to the request.");
            }
            return "";
        }

        // Intentionally do NOT pre-set the requesting pharmacy here. Setting
        // it would hide the department-pick panel on the request page (which
        // renders only while department is null) and lock the pharmacy
        // autocomplete, so the user could not change it without starting a
        // new bill and losing these prefilled medicines. Instead the request
        // page surfaces the ward's default + recent pharmacies as one-click
        // chips (default first), leaving the choice explicit and changeable.
        selectedWardMedicinesToRequest = null;
        return "/ward/ward_pharmacy_bht_issue_request_bill?faces-redirect=true";
    }

    public ClinicalFindingValue[] getSelectedWardMedicinesToRequest() {
        return selectedWardMedicinesToRequest;
    }

    public void setSelectedWardMedicinesToRequest(ClinicalFindingValue[] selectedWardMedicinesToRequest) {
        this.selectedWardMedicinesToRequest = selectedWardMedicinesToRequest;
    }

    /**
     * Converts the discharge-medicine prescriptions the user ticked into a
     * discharge issue bill (no inward service charge) dispensed from the
     * logged-in pharmacy, then navigates to the discharge issue page where the
     * pharmacist reviews batch/quantity and settles. Mirrors
     * {@link #requestSelectedWardMedicinesFromPharmacy()} for the discharge flow.
     * Issue #21334.
     */
    public String createDischargeIssueBillFromSelected() {
        // The discharge issue bill must be attributed to the admission. When the
        // page is reached from the assessment list, current is the assessment
        // encounter and parentAdmission holds the admission; from the dashboard
        // both are the admission. Prefer parentAdmission, fall back to current.
        PatientEncounter admission = parentAdmission != null ? parentAdmission : current;
        if (admission == null || admission.getId() == null) {
            JsfUtil.addErrorMessage("No admission selected.");
            return "";
        }
        if (selectedDischargeMedicinesToIssue == null || selectedDischargeMedicinesToIssue.length == 0) {
            JsfUtil.addErrorMessage("Select at least one discharge medicine to issue.");
            return "";
        }

        Long admissionId = admission.getId();
        List<ClinicalFindingValue> currentDischargeMedicines = getDischargeMedicines();
        List<com.divudi.core.entity.clinical.Prescription> prescriptions = new ArrayList<>();
        int skippedOtherAdmission = 0;
        int skippedStale = 0;
        for (ClinicalFindingValue cfv : selectedDischargeMedicinesToIssue) {
            if (cfv == null || cfv.getPrescription() == null || cfv.getEncounter() == null) {
                continue;
            }
            // Selection is session-scoped: reject any row that was deleted/retired
            // (removed from the current discharge list) since it was selected, so a
            // stale tick can never be converted into an issue line.
            if (cfv.isRetired() || !currentDischargeMedicines.contains(cfv)) {
                skippedStale++;
                continue;
            }
            // Guard against a stale (session-scoped) selection carried over from a
            // previously-viewed admission: only issue medicines that belong to the
            // current admission.
            Long encounterId = cfv.getEncounter().getId();
            Long parentEncounterId = cfv.getEncounter().getParentEncounter() != null
                    ? cfv.getEncounter().getParentEncounter().getId()
                    : null;
            if (!admissionId.equals(encounterId) && !admissionId.equals(parentEncounterId)) {
                skippedOtherAdmission++;
                continue;
            }
            prescriptions.add(cfv.getPrescription());
        }
        if (skippedStale > 0) {
            JsfUtil.addWarningMessage(skippedStale
                    + " selected medicine(s) were removed from the list and were skipped.");
        }

        if (prescriptions.isEmpty()) {
            selectedDischargeMedicinesToIssue = null;
            if (skippedOtherAdmission > 0) {
                JsfUtil.addErrorMessage("The selected medicines do not belong to this admission. Please re-select.");
            } else {
                JsfUtil.addErrorMessage("Could not add any of the selected discharge medicines.");
            }
            return "";
        }

        String outcome = pharmacySaleBhtController.prepareDischargeIssueFromPrescriptions(admission, prescriptions);
        selectedDischargeMedicinesToIssue = null;
        return outcome;
    }

    public ClinicalFindingValue[] getSelectedDischargeMedicinesToIssue() {
        return selectedDischargeMedicinesToIssue;
    }

    public void setSelectedDischargeMedicinesToIssue(ClinicalFindingValue[] selectedDischargeMedicinesToIssue) {
        this.selectedDischargeMedicinesToIssue = selectedDischargeMedicinesToIssue;
    }

    public String navigateToWardMedicinesTimeline(PatientEncounter admission) {
        if (admission == null) {
            JsfUtil.addErrorMessage("No admission selected.");
            return "";
        }
        this.parentAdmission = admission;
        this.current = admission;
        forgetEntriesOfOtherVisit(admission);
        this.patient = admission.getPatient();
        this.selectedTimelineMedicine = null;
        this.selectedTimelineAdministration = null;
        medicationAdministrationController.resetAdministrationHistoryCache();
        fillAdmissionWardMedicines(admission);
        buildWardMedicineTimeline();
        return "/inward/inward_ward_medicines_timeline?faces-redirect=true";
    }

    private void buildWardMedicineTimeline() {
        admissionOfTimeline = parentAdmission;
        selectedTimelineMedicine = null;
        selectedTimelineAdministration = null;
        wardMedicineTimelineModel = new TimelineModel<>();
        hasWardMedicineTimelineEvents = false;
        if (admissionWardMedicines == null || admissionWardMedicines.isEmpty()) {
            return;
        }
        Date now = new Date();
        int groupIndex = 0;
        for (ClinicalFindingValue cfv : admissionWardMedicines) {
            Prescription rx = cfv.getPrescription();
            if (rx == null || rx.getPrescribedAt() == null) {
                continue;
            }
            String medicineName = rx.getItem() != null ? rx.getItem().getName() : "Unknown";
            String groupId = "g" + groupIndex;
            groupIndex++;
            TimelineGroup<String> group = new TimelineGroup<>(groupId, medicineName);
            wardMedicineTimelineModel.addGroup(group);

            LocalDateTime start = rx.getPrescribedAt().toInstant()
                    .atZone(ZoneId.systemDefault()).toLocalDateTime();

            Date endDate;
            String styleClass;
            if (rx.getOmittedAt() != null && rx.getOmittedAt().before(now)) {
                endDate = rx.getOmittedAt();
                styleClass = "timeline-omitted";
            } else if (rx.getPrescribedTo() != null && rx.getPrescribedTo().before(now)) {
                endDate = rx.getPrescribedTo();
                styleClass = "timeline-expired";
            } else {
                endDate = now;
                styleClass = "timeline-active";
            }
            LocalDateTime end = endDate.toInstant()
                    .atZone(ZoneId.systemDefault()).toLocalDateTime();

            TimelineEvent<WardMedicineTimelineEntry> event = TimelineEvent.<WardMedicineTimelineEntry>builder()
                    .data(new WardMedicineTimelineEntry(cfv))
                    .startDate(start)
                    .endDate(end)
                    .group(groupId)
                    .styleClass(styleClass)
                    .build();
            wardMedicineTimelineModel.add(event);
            hasWardMedicineTimelineEvents = true;

            for (MedicationAdministrationRecord mar : medicationAdministrationController.getAdministrationHistory(rx)) {
                if (mar.getAdministeredAt() == null) {
                    continue;
                }
                LocalDateTime administeredAt = mar.getAdministeredAt().toInstant()
                        .atZone(ZoneId.systemDefault()).toLocalDateTime();
                TimelineEvent<WardMedicineTimelineEntry> marEvent = TimelineEvent.<WardMedicineTimelineEntry>builder()
                        .data(new WardMedicineTimelineEntry(mar))
                        .startDate(administeredAt)
                        .type("point")
                        .group(groupId)
                        .styleClass(administrationStyleClass(mar.getStatus()))
                        .title(administrationTitle(mar))
                        .build();
                wardMedicineTimelineModel.add(marEvent);
            }
        }
    }

    private String administrationStyleClass(MedicationAdministrationStatus status) {
        if (status == null) {
            return "mar-given";
        }
        switch (status) {
            case REFUSED:
                return "mar-refused";
            case HELD:
                return "mar-held";
            default:
                return "mar-given";
        }
    }

    private String administrationTitle(MedicationAdministrationRecord mar) {
        StringBuilder sb = new StringBuilder();
        sb.append(mar.getStatus() != null ? mar.getStatus().getLabel() : "Administered");
        if (mar.getQty() != null && mar.getItem() != null) {
            sb.append(" - ").append(mar.getQty()).append(" ").append(mar.getItem().getName());
        }
        if (mar.getItemBatch() != null && mar.getItemBatch().getBatchNo() != null) {
            sb.append(" (Batch ").append(mar.getItemBatch().getBatchNo()).append(")");
        }
        if (mar.getAdministeredBy() != null && mar.getAdministeredBy().getPerson() != null
                && mar.getAdministeredBy().getPerson().getName() != null) {
            sb.append(" by ").append(mar.getAdministeredBy().getPerson().getName());
        }
        return sb.toString();
    }

    public void onTimelineSelect(TimelineSelectEvent<WardMedicineTimelineEntry> e) {
        if (e == null || e.getTimelineEvent() == null || e.getTimelineEvent().getData() == null) {
            return;
        }
        WardMedicineTimelineEntry entry = e.getTimelineEvent().getData();
        if (entry.isAdministrationEvent()) {
            selectedTimelineAdministration = entry.getAdministration();
            selectedTimelineMedicine = null;
            PrimeFaces.current().executeScript("PF('dlgAdministrationDetail').show();");
        } else {
            selectedTimelineMedicine = entry.getMedicine();
            selectedTimelineAdministration = null;
            PrimeFaces.current().executeScript("PF('dlgMedicineDetail').show();");
        }
    }

    public TimelineModel<WardMedicineTimelineEntry, String> getWardMedicineTimelineModel() {
        return wardMedicineTimelineModel;
    }

    public MedicationAdministrationRecord getSelectedTimelineAdministration() {
        return selectedTimelineAdministration;
    }

    public void setSelectedTimelineAdministration(MedicationAdministrationRecord selectedTimelineAdministration) {
        this.selectedTimelineAdministration = selectedTimelineAdministration;
    }

    public ClinicalFindingValue getSelectedTimelineMedicine() {
        return selectedTimelineMedicine;
    }

    public void setSelectedTimelineMedicine(ClinicalFindingValue selectedTimelineMedicine) {
        this.selectedTimelineMedicine = selectedTimelineMedicine;
    }

    public boolean isHasWardMedicineTimelineEvents() {
        return hasWardMedicineTimelineEvents;
    }

    public void prepareChangeDoseFrequency(ClinicalFindingValue cfv) {
        if (cfv == null || cfv.getPrescription() == null) {
            return;
        }
        selectedWardMedicineToChange = cfv;
        Prescription rx = cfv.getPrescription();
        newDose = rx.getDose();
        newDoseUnit = rx.getDoseUnit();
        newFrequencyUnit = rx.getFrequencyUnit();
    }

    public void changeDoseFrequencyWardMedicine() {
        if (selectedWardMedicineToChange == null || selectedWardMedicineToChange.getPrescription() == null) {
            JsfUtil.addErrorMessage("No medicine selected to change.");
            return;
        }
        if (!ShownPageCheck.isEntryOfDialog(selectedWardMedicineToChange.getId())) {
            return;
        }
        Prescription originalRx = selectedWardMedicineToChange.getPrescription();

        // Clone original prescription for the new record
        Prescription newRx = originalRx.cloneForNewEntity();
        newRx.setParent(originalRx);
        newRx.setDose(newDose);
        newRx.setDoseUnit(newDoseUnit);
        newRx.setFrequencyUnit(newFrequencyUnit);
        newRx.setPrescribedAt(new Date());
        newRx.setPrescribedBy(sessionController.getLoggedUser());
        newRx.setPrescribingDepartment(sessionController.getDepartment());
        newRx.setPrescribedFrom(new Date());
        // Carry over duration: recalculate prescribedTo from new start date
        if (newRx.getDuration() != null && newRx.getDuration() > 0 && newRx.getDurationUnit() != null) {
            Date endDate = prescriptionService.calculateToDateFromDuration(
                    newRx.getPrescribedFrom(), newRx.getDuration(), newRx.getDurationUnit());
            if (endDate != null) {
                newRx.setPrescribedTo(endDate);
            }
        }
        // Clear omission fields on the new prescription
        newRx.setOmittedAt(null);
        newRx.setOmittedBy(null);
        newRx.setOmittingDepartment(null);
        newRx.setOmissionReason(null);

        // Auto-omit the original prescription
        originalRx.setOmittedAt(new Date());
        originalRx.setOmittedBy(sessionController.getLoggedUser());
        originalRx.setOmittingDepartment(sessionController.getDepartment());
        originalRx.setOmissionReason("Dose/frequency changed");

        prescriptionFacade.create(newRx);
        prescriptionFacade.edit(originalRx);

        // Create new ClinicalFindingValue for the new prescription
        ClinicalFindingValue newCfv = new ClinicalFindingValue();
        newCfv.setEncounter(parentAdmission);
        newCfv.setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
        newCfv.setPrescription(newRx);
        clinicalFindingValueFacade.create(newCfv);

        selectedWardMedicineToChange = null;
        newDose = null;
        newDoseUnit = null;
        newFrequencyUnit = null;
        fillAdmissionWardMedicines(parentAdmission);
        JsfUtil.addSuccessMessage("Dose/Frequency Changed");
    }

    public String navigateToDischargeMedicinesFromAdmission(PatientEncounter admission) {
        this.parentAdmission = admission;
        this.current = admission;
        fillCurrentPatientLists(admission.getPatient());
        fillCurrentEncounterLists(admission);
        return "/inward/inward_assessment_discharge_medicines?faces-redirect=true";
    }

    public String navigateToClinicalDischargeFromAdmission(PatientEncounter admission) {
        this.parentAdmission = admission;
        clinicalDischargeRecord = findOrCreateClinicalDischargeRecord(admission);
        this.current = clinicalDischargeRecord;
        fillCurrentPatientLists(admission.getPatient());
        fillCurrentEncounterLists(clinicalDischargeRecord);
        return "/inward/inward_clinical_discharge?faces-redirect=true";
    }

    private PatientEncounter findOrCreateClinicalDischargeRecord(PatientEncounter admission) {
        Map<String, Object> m = new HashMap<>();
        m.put("parent", admission);
        m.put("type", PatientEncounterType.ClinicalDischarge);
        m.put("ret", false);
        String sql = "select e from PatientEncounter e "
                + "where e.parentEncounter=:parent "
                + "and e.patientEncounterType=:type "
                + "and e.retired=:ret "
                + "order by e.id desc";
        List<PatientEncounter> existing = ejbFacade.findByJpql(sql, m, 1);
        if (existing != null && !existing.isEmpty()) {
            return existing.get(0);
        }
        PatientEncounter record = new PatientEncounter();
        record.setParentEncounter(admission);
        record.setPatient(admission.getPatient());
        record.setPatientEncounterType(PatientEncounterType.ClinicalDischarge);
        record.setEncounterDateTime(new Date());
        record.setInstitution(sessionController.getInstitution());
        record.setDepartment(sessionController.getDepartment());
        return record;
    }

    public void saveClinicalDischarge() {
        if (clinicalDischargeRecord == null) {
            JsfUtil.addErrorMessage("No clinical discharge record found.");
            return;
        }
        clinicalDischargeRecord.setDepartment(sessionController.getDepartment());
        if (clinicalDischargeRecord.getId() != null) {
            getFacade().edit(clinicalDischargeRecord);
            JsfUtil.addSuccessMessage("Clinical discharge details saved.");
        } else {
            clinicalDischargeRecord.setCreatedAt(new Date());
            clinicalDischargeRecord.setCreater(sessionController.getLoggedUser());
            getFacade().create(clinicalDischargeRecord);
            JsfUtil.addSuccessMessage("Clinical discharge record created.");
        }
        fillCurrentEncounterLists(clinicalDischargeRecord);
    }

    public void confirmClinicalDischarge() {
        if (clinicalDischargeRecord == null) {
            JsfUtil.addErrorMessage("No clinical discharge record found.");
            return;
        }
        saveClinicalDischarge();
        java.util.Map<String, Object> before = clinicalDischargeStateMap();
        parentAdmission.setClinicallyDischarged(Boolean.TRUE);
        parentAdmission.setClinicalDischargeDateTime(new Date());
        parentAdmission.setClinicalDischargedBy(sessionController.getLoggedUser());
        getFacade().edit(parentAdmission);
        auditService.logEncounterAudit(parentAdmission, "Clinical Discharge",
                before, clinicalDischargeStateMap(), sessionController.getLoggedUser());
        notificationController.createNotification(parentAdmission, "ClinicalDischarge");
        JsfUtil.addSuccessMessage("Clinical discharge confirmed.");
    }

    /**
     * Snapshot of the clinical discharge flags for audit events (#22236).
     */
    private java.util.Map<String, Object> clinicalDischargeStateMap() {
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        if (parentAdmission == null) {
            return m;
        }
        m.put("clinicallyDischarged", parentAdmission.isClinicallyDischarged());
        m.put("clinicalDischargeDateTime", parentAdmission.getClinicalDischargeDateTime());
        m.put("clinicalDischargedBy", parentAdmission.getClinicalDischargedBy() != null
                ? parentAdmission.getClinicalDischargedBy().getName() : null);
        return m;
    }

    public void cancelClinicalDischarge() {
        if (parentAdmission == null) {
            JsfUtil.addErrorMessage("No admission found.");
            return;
        }
        java.util.Map<String, Object> before = clinicalDischargeStateMap();
        parentAdmission.setClinicallyDischarged(Boolean.FALSE);
        parentAdmission.setClinicalDischargeDateTime(null);
        parentAdmission.setClinicalDischargedBy(null);
        getFacade().edit(parentAdmission);
        auditService.logEncounterAudit(parentAdmission, "Clinical Discharge Cancelled",
                before, clinicalDischargeStateMap(), sessionController.getLoggedUser());
        JsfUtil.addSuccessMessage("Clinical discharge cancelled.");
    }

    public PatientEncounter getClinicalDischargeRecord() {
        return clinicalDischargeRecord;
    }

    public void setClinicalDischargeRecord(PatientEncounter clinicalDischargeRecord) {
        this.clinicalDischargeRecord = clinicalDischargeRecord;
    }

    public PatientEncounter getParentAdmission() {
        return parentAdmission;
    }

    public void setParentAdmission(PatientEncounter parentAdmission) {
        this.parentAdmission = parentAdmission;
    }

    public List<PatientEncounter> getClinicalAssessments() {
        return clinicalAssessments;
    }

    public void setClinicalAssessments(List<PatientEncounter> clinicalAssessments) {
        this.clinicalAssessments = clinicalAssessments;
    }

    public boolean isViewOnly() {
        return viewOnly;
    }

    public void setViewOnly(boolean viewOnly) {
        this.viewOnly = viewOnly;
    }

    public String navigateToDiagnosisCard() {
        if (current == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return "";
        }
        setStartedEncounter(current);
        fillCurrentPatientLists(current.getPatient());
        fillCurrentEncounterLists(current);
        generateDocumentsFromDocumentTemplates(current);
        return "/inward/clinical_data_diagnosis_card?faces-redirect=true";
    }

    public String navigateToImages() {
        if (current == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return "";
        }
        setStartedEncounter(current);
        fillCurrentPatientLists(current.getPatient());
        fillCurrentEncounterLists(current);
        generateDocumentsFromDocumentTemplates(current);
        return "/inward/clinical_data_images?faces-redirect=true";
    }

    public String navigateToInvestigations() {
        if (current == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return "";
        }
        setStartedEncounter(current);
        fillCurrentPatientLists(current.getPatient());
        fillCurrentEncounterLists(current);
        generateDocumentsFromDocumentTemplates(current);
        return "/inward/clinical_data_investigations?faces-redirect=true";
    }
    //clinical_data_investigations
    //clinical_data_images
    //clinical_data_diagnosis_card

    public void fillCurrentPatientLists(Patient patient) {
        encounters = fillPatientEncounters(patient, 10);

        investigations = fillPatientInvestigations(patient);
        patientClinicalFindingValues = fillCurrentPatientClinicalFindingValues(patient);
        opdBills = searchController.fillBills(BillType.OpdBill, null, null, patient, 10);
        channelBills = searchController.fillBills(BillType.Channel, null, null, patient, 10);
        patientAllergies = new ArrayList<>();
        patientDiagnoses = new ArrayList<>();
        patientImages = new ArrayList<>();
        patientDiagnosticImages = new ArrayList<>();
        patientMedicines = new ArrayList<>();

        if (patientClinicalFindingValues == null) {
            return;
        }

        for (ClinicalFindingValue tcfv : patientClinicalFindingValues) {
            if (tcfv.getClinicalFindingValueType() == null) {
                continue;
            }
            switch (tcfv.getClinicalFindingValueType()) {
                case PatientAllergy:
                case PatientFoodAllergy:
                case PatientPlasterAllergy:
                case PatientOtherAllergy:
                    patientAllergies.add(tcfv);
                    break;
                case PatientDiagnosis:
                    patientDiagnoses.add(tcfv);
                    break;
                case PatientDiagnosticImage:
                    patientDiagnosticImages.add(tcfv);
                    break;
                case PatientImage:
                    patientImages.add(tcfv);
                    break;
                case PatientMedicine:
                    patientMedicines.add(tcfv);
                    break;
            }
        }
    }

    /** The empty entry can be made before the visit is opened, so it takes the open visit when it is saved. */
    private void takeOpenVisit(ClinicalFindingValue entry) {
        entry.setEncounter(current);
        entry.setPatient(current.getPatient());
        entry.setPerson(current.getPatient() == null ? null : current.getPatient().getPerson());
    }

    /** Entries that are not saved, the document and the selected rows do not go from one admission or assessment to the next. */
    private void forgetEntriesOfOtherVisit(PatientEncounter visit) {
        if (isSameVisit(visit, visitOfEntries)) {
            return;
        }
        visitOfEntries = visit;
        encounterInvestigation = null;
        encounterProcedure = null;
        encounterMedicine = null;
        encounterImage = null;
        encounterReferral = null;
        encounterPrescreption = null;
        patientAllergy = null;
        patientMedicine = null;
        patientDiagnosis = null;
        diagnosis = null;
        diagnosisComments = "";
        removingCfv = null;
        removingClinicalFindingValue = null;
        dischargeMedicine = null;
        admissionWardMedicine = null;
        selectedDischargeMedicinesToIssue = null;
        selectedWardMedicinesToRequest = null;
        selectedWardMedicineToOmit = null;
        selectedWardMedicineToChange = null;
        selectedTimelineMedicine = null;
        selectedTimelineAdministration = null;
    }

    private static boolean isSameVisit(PatientEncounter a, PatientEncounter b) {
        return a == b || (a != null && b != null && a.getId() != null && a.getId().equals(b.getId()));
    }

    private boolean isDocumentOfOpenVisit() {
        if (isSameVisit(encounterReferral.getEncounter(), current)) {
            return true;
        }
        JsfUtil.addErrorMessage("This document belongs to another admission or assessment. Select the document again.");
        return false;
    }

    public void fillCurrentEncounterLists(PatientEncounter encounter) {
        forgetEntriesOfOtherVisit(encounter);
        visitOfLists = null;
        encounterFindingValues = fillCurrentEncounterFindingValues(encounter, null);
        encounterMedicines = fillEncounterMedicines(encounter);
        dischargeMedicines = fillDischargeMedicines(encounter);
        encounterInvestigations = fillEncounterInvestigations(encounter);
        encounterProcedures = fillEncounterProcedures(encounter);
        encounterDiagnoses = fillEncounterDiagnoses(encounter);
        encounterImages = fillEncounterImages(encounter);
        encounterDiagnosticImages = fillEncounterDiadnosticImages(encounter);
        encounterDocuments = fillEncounterDocuments(encounter);
        encounterPrescreptions = fillEncounterPrescreptions(encounter);
        visitOfLists = encounter;
    }

    public void generateDocumentsFromDocumentTemplates(PatientEncounter encounter) {
        List<DocumentTemplate> dts;
        encounterPrescreption = null;
        if (userDocumentTemplates == null) {
            userDocumentTemplates = documentTemplateController.fillAllItems(sessionController.getLoggedUser());
        }
        if (userDocumentTemplates == null) {
            return;
        }
        dts = userDocumentTemplates;
        for (DocumentTemplate t : dts) {
            if (t.isDefaultTemplate()) {
                ClinicalFindingValue cfv = new ClinicalFindingValue();
                cfv.setEncounter(encounter);
                cfv.setDocumentTemplate(t);
                cfv.setStringValue(t.getName());
                cfv.setLobValue(generateDocumentFromTemplate(t, encounter));
                getEncounterPrescreptions().add(cfv);
                setEncounterPrescreption(cfv);
                break;
            }
        }
    }

    public void removeClinicalFindingValueForComposite(List<ClinicalFindingValue> cfvs, ClinicalFindingValue cfv) {
        if (cfvs == null || cfv == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        cfv.setRetired(true);
        clinicalFindingValueFacade.edit(cfv);
        cfvs.remove(cfv);
        JsfUtil.addSuccessMessage("Removed");
    }

    public void removePatientAllergy() {
        if (getRemovingClinicalFindingValue() == null) {
            JsfUtil.addErrorMessage("Select Allergy");
            return;
        }
        getRemovingClinicalFindingValue().setRetired(true);
        clinicalFindingValueFacade.edit(getRemovingClinicalFindingValue());
        getPatientAllergies().remove(getRemovingClinicalFindingValue());
        setRemovingClinicalFindingValue(null);
    }

    public void removePatientMedicine() {
        if (getRemovingClinicalFindingValue() == null) {
            JsfUtil.addErrorMessage("Select Allergy");
            return;
        }
        getRemovingClinicalFindingValue().setRetired(true);
        clinicalFindingValueFacade.edit(getRemovingClinicalFindingValue());
        getPatientMedicines().remove(getRemovingClinicalFindingValue());
        setRemovingClinicalFindingValue(null);
    }

    public void removePatientDiagnosis() {
        if (getRemovingClinicalFindingValue() == null) {
            JsfUtil.addErrorMessage("Select Allergy");
            return;
        }
        getRemovingClinicalFindingValue().setRetired(true);
        clinicalFindingValueFacade.edit(getRemovingClinicalFindingValue());
        getPatientDiagnoses().remove(getRemovingClinicalFindingValue());
        setRemovingClinicalFindingValue(null);
    }

    public void addPatientAllergy() {
        String allergyError = getPatientAllergy().validateAllergyInputs();
        if (allergyError != null) {
            JsfUtil.addErrorMessage(allergyError);
            return;
        }
        getPatientAllergy().applyAllergyInputs();
        getPatientAllergy().setPatient(patient);
        clinicalFindingValueFacade.create(getPatientAllergy());
        getPatientAllergies().add(getPatientAllergy());
        setPatientAllergy(null);
        JsfUtil.addSuccessMessage("Added");
    }

    public void addPatientDiagnosis() {
        if (getPatientDiagnosis().getItemValue() == null) {
            JsfUtil.addErrorMessage("Select Allergy");
            return;
        }
        getPatientDiagnosis().setPatient(patient);
        getPatientDiagnosis().setClinicalFindingValueType(ClinicalFindingValueType.PatientDiagnosis);
        clinicalFindingValueFacade.create(getPatientDiagnosis());
        getPatientDiagnoses().add(getPatientDiagnosis());
        setPatientDiagnosis(null);
        JsfUtil.addSuccessMessage("Added");
    }

    public void addPatientMedicine() {
        if (getPatientMedicine().getPrescription().getItem() == null) {
            JsfUtil.addErrorMessage("Select Medicine");
            return;
        }
        String allergyWarning = getAllergyWarning(getPatientMedicine().getPrescription().getItem());
        if (allergyWarning != null) {
            JsfUtil.addWarningMessage("ALLERGY ALERT: " + allergyWarning);
        }
        getPatientMedicine().setPatient(patient);
        getPatientMedicine().setClinicalFindingValueType(ClinicalFindingValueType.PatientMedicine);
        prescriptionFacade.create(getPatientMedicine().getPrescription());
        clinicalFindingValueFacade.create(getPatientMedicine());
        getPatientMedicines().add(getPatientMedicine());
        setPatientMedicine(null);
        JsfUtil.addSuccessMessage("Added");
    }

    public void addEncounterMedicine() {
        if (current == null || current.getId() == null) {
            JsfUtil.addErrorMessage("Save the assessment before adding medicines.");
            return;
        }
        boolean nursingDischarged = current.isNursingDischarged()
                || (current.getParentEncounter() != null && current.getParentEncounter().isNursingDischarged());
        if (nursingDischarged && !webUserController.hasPrivilege("InwardAddChargesAfterNursingDischarge")) {
            JsfUtil.addErrorMessage("Cannot add charges: nursing discharge has been confirmed for this patient.");
            return;
        }
        if (getEncounterMedicine().getPrescription().getItem() == null) {
            JsfUtil.addErrorMessage("Select Medicine");
            return;
        }
        String allergyWarning = getAllergyWarning(getEncounterMedicine().getPrescription().getItem(), current.getPatient());
        if (allergyWarning != null) {
            JsfUtil.addWarningMessage("ALLERGY ALERT: " + allergyWarning);
        }
        getEncounterMedicine().setEncounter(current);
        getEncounterMedicine().setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
        Prescription erx = getEncounterMedicine().getPrescription();
        erx.setEncounter(current);
        erx.setPatient(current.getPatient());
        erx.setIndoor(true);
        erx.setPrescribedAt(new Date());
        erx.setPrescribedBy(sessionController.getLoggedUser());
        erx.setPrescribingDepartment(sessionController.getDepartment());
        erx.setPrescribedFrom(new Date());
        if (erx.getDuration() != null && erx.getDuration() > 0 && erx.getDurationUnit() == null) {
            JsfUtil.addErrorMessage("Please select a duration unit.");
            return;
        }
        if (erx.getDuration() != null && erx.getDuration() > 0 && erx.getDurationUnit() != null) {
            Date endDate = prescriptionService.calculateToDateFromDuration(
                    erx.getPrescribedFrom(), erx.getDuration(), erx.getDurationUnit());
            if (endDate != null) {
                erx.setPrescribedTo(endDate);
            }
        }
        if (erx.getId() == null) {
            prescriptionFacade.create(erx);
        } else {
            prescriptionFacade.edit(erx);
        }
        if (getEncounterMedicine().getId() == null) {
            clinicalFindingValueFacade.create(getEncounterMedicine());
        } else {
            clinicalFindingValueFacade.edit(getEncounterMedicine());
        }
        getEncounterFindingValues().add(getEncounterMedicine());
        encounterMedicines = fillEncounterMedicines(current);
        setEncounterMedicine(null);
        saveSelected();
        JsfUtil.addSuccessMessage("Added");
    }

    public void addDischargeMedicine() {
        if (current == null || current.getId() == null) {
            JsfUtil.addErrorMessage("Save the assessment before adding medicines.");
            return;
        }
        if (getDischargeMedicine().getPrescription().getItem() == null) {
            JsfUtil.addErrorMessage("Select Medicine");
            return;
        }
        getDischargeMedicine().setEncounter(current);
        getDischargeMedicine().setClinicalFindingValueType(ClinicalFindingValueType.VisitDischargeMedicine);
        if (getDischargeMedicine().getPrescription().getId() == null) {
            prescriptionFacade.create(getDischargeMedicine().getPrescription());
        } else {
            prescriptionFacade.edit(getDischargeMedicine().getPrescription());
        }
        if (getDischargeMedicine().getId() == null) {
            clinicalFindingValueFacade.create(getDischargeMedicine());
        } else {
            clinicalFindingValueFacade.edit(getDischargeMedicine());
        }

        getEncounterFindingValues().add(getDischargeMedicine());
        dischargeMedicines = fillDischargeMedicines(current);

        setDischargeMedicine(null);

        // Persist the assessment quietly. saveSelected() emits its own generic
        // messages ("Updated Successfully." + "Saved"), which together with the
        // line below produced three confusing messages for a single add.
        current.setDepartment(sessionController.getDepartment());
        if (current.getEncounterDate() == null) {
            current.setEncounterDate(new Date());
        }
        getFacade().edit(current);

        JsfUtil.addSuccessMessage("Discharge medicine added");
    }

    public List<Bill> fillPatientBills(Patient patient) {
        return fillPatientBills(patient, null, null);
    }

    public List<Bill> fillPatientBills(Patient patient, List<BillType> bts, Integer count) {
        Map m = new HashMap();
        m.put("p", patient);
        m.put("ret", false);
        String jpql;
        Bill b = new Bill();
        b.getBillType();
        jpql = "Select e "
                + " from Bill e "
                + " where e.patient=:p "
                + " and e.retired=:ret ";
        if (bts == null) {
            jpql += " and e.billType in :bts";
            m.put("bts", bts);
        }
        jpql += " order by e.id desc";
        if (count != null) {
            return getBillFacade().findByJpql(jpql, m, count);
        } else {
            return getBillFacade().findByJpql(jpql, m);
        }
    }

    public List<Bill> fillPatientPharmacyBills(Patient patient) {
        List<BillType> bts = new ArrayList<>();
        bts.add(BillType.PharmacySale);
        return fillPatientBills(patient, bts, 10);
    }

    public List<Bill> fillPatientOpdBills(Patient patient) {
        List<BillType> bts = new ArrayList<>();
        bts.add(BillType.OpdBill);
        return fillPatientBills(patient, bts, 10);
    }

    public List<Bill> fillPatientChannellingBills(Patient patient) {
        List<BillType> bts = new ArrayList<>();
        bts.add(BillType.Channel);
        return fillPatientBills(patient, bts, 10);
    }

    public List<Bill> fillPatientChannelBills(Patient patient) {
        Map m = new HashMap();
        m.put("p", patient);
        BillType[] bts = {BillType.ChannelCash, BillType.ChannelAgent, BillType.ChannelStaff, BillType.ChannelOnCall};
        List<BillType> billTypes = Arrays.asList(bts);
        m.put("bts", billTypes);
        String sql;
        sql = "Select b from Bill b where b.patient=:p and b.billType in :bts order by b.id desc";
        return getBillFacade().findByJpql(sql, m, 10);
    }

    public List<PatientInvestigation> fillPatientInvestigations(Patient patient) {
        Map m = new HashMap();
        m.put("p", patient);
        m.put("ret", false);
        String sql;
        sql = "Select e "
                + " from PatientInvestigation e "
                + " where e.patient=:p "
                + " and e.retired=:ret "
                + "order by e.id desc";
        return getPiFacade().findByJpql(sql, m, 10);
    }

    public List<PatientEncounter> fillPatientEncounters(Patient patient, Integer count) {
        Map m = new HashMap();
        m.put("p", patient);
        String sql;
        sql = "Select e from PatientEncounter e where e.patient=:p order by e.id desc";
        if (count != null) {
            return getFacade().findByJpql(sql, m, count);
        } else {
            return getFacade().findByJpql(sql, m);
        }
    }

    public List<PatientEncounter> fillPatientEncounters(Patient patient) {
        return fillPatientEncounters(patient, null);
    }

    public void removeCfv() {
        if (current == null) {
            JsfUtil.addErrorMessage("No Patient Encounter");
            return;
        }
        if (removingCfv == null) {
            JsfUtil.addErrorMessage("No Finding selected to remove");
            return;
        }
        current.getClinicalFindingValues().remove(removingCfv);
        // Removing it from the list alone leaves the row in the database, so retire it
        // (same as PatientEncounterController.removeCfv).
        if (removingCfv.getId() != null) {
            removingCfv.setRetired(true);
            clinicalFindingValueFacade.edit(removingCfv);
        }
        saveSelected();
        getEncounterFindingValues().remove(removingCfv);
        JsfUtil.addSuccessMessage("Removed");
    }

    public void removeEncounterProcedure() {
        removeCfv();
        encounterProcedures = fillEncounterProcedures(current);
    }

    public void removeEncounterInvestigation() {
        removeCfv();
        encounterInvestigations = fillEncounterInvestigations(current);
    }

    public void removeEncounterMedicine() {
        removeCfv();
        encounterMedicines = fillEncounterMedicines(current);
    }

    public void removeEncounterDiagnosticImage() {
        removeCfv();
        encounterDiagnosticImages = fillEncounterImages(current);
    }

    public void removeEncounterDiagnoses() {
        removeCfv();
        encounterDiagnoses = fillEncounterDiagnoses(current);
    }

    public void removeEncounterImage() {
        removeCfv();
        encounterImages = fillEncounterImages(current);
    }

    public void removeEncounterDocument() {
        removeCfv();
        encounterDocuments = fillEncounterDocuments(current);
    }

    public void removeEncounterPrescription() {
        removeCfv();
        encounterPrescreptions = fillEncounterPrescreptions(current);
    }

    public Item getDiagnosis() {
        return diagnosis;
    }

    public void setDiagnosis(Item diagnosis) {
        this.diagnosis = diagnosis;
    }

    public Investigation getInvestigation() {
        return investigation;
    }

    public void setInvestigation(Investigation investigation) {
        this.investigation = investigation;
    }

//    public List<PatientEncounter> getSelectedItems() {
//        selectedItems = getFacade().findByJpql("select c from PatientEncounter c where c.retired=false and i.institutionType = com.divudi.core.data.PatientEncounterType.Agency and (c.name) like '%" + getSelectText().toUpperCase() + "%' order by c.name");
//        return selectedItems;
//    }
    public void prepareAdd() {
        setCurrent(new PatientEncounter());
    }

    public String getSelectText() {
        return selectText;
    }

    private void recreateModel() {
        items = null;
    }

    public String createWtChart() {
        setChartNameSeries(getCurrentPatientEncountersDateStrings());
        setChartDataSeries1(getCurrentPatientEncountersWeightStrings());
        setValues1Name("Weight");
        setChartName("Weight Chart");
        setChartString(getSingleLineChartString());
        return "/chart";
    }

    public String getSingleLineChartString() {
        String s = "<br/>"
                + "		var MONTHS = [N1N1N1N1N1N1N1N1];\n"
                + "		var config = {\n"
                + "			type: 'line',\n"
                + "			data: {\n"
                + "				labels: [N1N1N1N1N1N1N1N1],\n"
                + "				datasets: [{\n"
                + "					label: 'My First dataset',\n"
                + "					backgroundColor: window.chartColors.red,\n"
                + "					borderColor: window.chartColors.red,\n"
                + "					data: [\n"
                + "						D1D1D1D1D1D1D1D1 \n"
                + "					],\n"
                + "					fill: false,\n"
                + "				}]\n"
                + "			},\n"
                + "			options: {\n"
                + "				responsive: true,\n"
                + "				title: {\n"
                + "					display: true,\n"
                + "					text: 'Chart.js Line Chart'\n"
                + "				},\n"
                + "				tooltips: {\n"
                + "					mode: 'index',\n"
                + "					intersect: false,\n"
                + "				},\n"
                + "				hover: {\n"
                + "					mode: 'nearest',\n"
                + "					intersect: true\n"
                + "				},\n"
                + "				scales: {\n"
                + "					xAxes: [{\n"
                + "						display: true,\n"
                + "						scaleLabel: {\n"
                + "							display: true,\n"
                + "							labelString: 'Month'\n"
                + "						}\n"
                + "					}],\n"
                + "					yAxes: [{\n"
                + "						display: true,\n"
                + "						scaleLabel: {\n"
                + "							display: true,\n"
                + "							labelString: 'Value'\n"
                + "						}\n"
                + "					}]\n"
                + "				}\n"
                + "			}\n"
                + "		};\n"
                + "<br/>"
                + "		window.onload = function() {\n"
                + "			var ctx = document.getElementById('canvas').getContext('2d');\n"
                + "			window.myLine = new Chart(ctx, config);\n"
                + "		};\n"
                + "<br/>"
                + "		document.getElementById('randomizeData').addEventListener('click', function() {\n"
                + "			config.data.datasets.forEach(function(dataset) {\n"
                + "				dataset.data = dataset.data.map(function() {\n"
                + "					return randomScalingFactor();\n"
                + "				});\n"
                + "<br/>"
                + "			});\n"
                + "<br/>"
                + "			window.myLine.update();\n"
                + "		});\n"
                + "<br/>"
                + "		var colorNames = Object.keys(window.chartColors);\n"
                + "		document.getElementById('addDataset').addEventListener('click', function() {\n"
                + "			var colorName = colorNames[config.data.datasets.length % colorNames.length];\n"
                + "			var newColor = window.chartColors[colorName];\n"
                + "			var newDataset = {\n"
                + "				label: 'Dataset ' + config.data.datasets.length,\n"
                + "				backgroundColor: newColor,\n"
                + "				borderColor: newColor,\n"
                + "				data: [],\n"
                + "				fill: false\n"
                + "			};\n"
                + "<br/>"
                + "			for (var index = 0; index < config.data.labels.length; ++index) {\n"
                + "				newDataset.data.push(randomScalingFactor());\n"
                + "			}\n"
                + "<br/>"
                + "			config.data.datasets.push(newDataset);\n"
                + "			window.myLine.update();\n"
                + "		});\n"
                + "	";

        s = s.replace("D1D1D1D1D1D1D1D1", getChartDataSeries1());
        s = s.replace("N1N1N1N1N1N1N1N1", getChartNameSeries());
        s = s.replace("My First dataset", getValues1Name());
        s = s.replace("Chart.js Line Chart", getChartName());
        return s;
    }

    public String getCurrentPatientEncountersDateStrings() {
        String s = "";
        int i = 0;
        SimpleDateFormat format = new SimpleDateFormat("yy-MM-dd");

        List<PatientEncounter> re = new ArrayList<>();
        re.addAll(getEncounters());
        Collections.reverse(re);

        for (PatientEncounter e : re) {
            i++;
            s += "'" + format.format(e.getCreatedAt()) + "'";
            if (i != getEncounters().size()) {
                s += ", ";
            }
        }
        return s;
    }

    public String getCurrentPatientEncountersSbpStrings() {
        String val = "";
        int i = 0;

        List<PatientEncounter> re = new ArrayList<>();
        re.addAll(getEncounters());
        Collections.reverse(re);

        for (PatientEncounter e : re) {
            i++;
            val += e.getSbp();
            if (i != getEncounters().size()) {
                val += ", ";
            }
        }
        return val;
    }

    public String getCurrentPatientEncountersDbpStrings() {
        String s = "";
        int i = 0;

        List<PatientEncounter> re = new ArrayList<>();
        re.addAll(getEncounters());
        Collections.reverse(re);

        for (PatientEncounter e : re) {
            i++;
            s += e.getDbp();
            if (i != getEncounters().size()) {
                s += ", ";
            }
        }
        return s;
    }

    public String getCurrentPatientEncountersHeightStrings() {
        String s = "";
        int i = 0;

        List<PatientEncounter> re = new ArrayList<>();
        re.addAll(getEncounters());
        Collections.reverse(re);

        for (PatientEncounter e : re) {
            i++;
            s += e.getHeight();
            if (i != getEncounters().size()) {
                s += ", ";
            }
        }
        return s;
    }

    public String getCurrentPatientEncountersWeightStrings() {
        String s = "";
        int i = 0;

        List<PatientEncounter> re = new ArrayList<>();
        re.addAll(getEncounters());
        Collections.reverse(re);

        for (PatientEncounter e : re) {
            i++;
            s += e.getWeight();
            if (i != getEncounters().size()) {
                s += ", ";
            }
        }
        return s;
    }

    public String createBpChart() {
        setChartNameSeries(getCurrentPatientEncountersDateStrings());
        setChartDataSeries1(getCurrentPatientEncountersSbpStrings());
        setChartDataSeries2(getCurrentPatientEncountersDbpStrings());
        setValues1Name("SBP");
        setValues2Name("DBP");
        setChartName("Blood Pressure Chart");
        setChartString(getDoubleLineChartString());
        return "/chart";
    }

    public String getDoubleLineChartString() {
        String s = "<br/>"
                + "		var MONTHS = [N1N1N1N1N1N1N1N1];\n"
                + "		var config = {\n"
                + "			type: 'line',\n"
                + "			data: {\n"
                + "				labels: [N1N1N1N1N1N1N1N1],\n"
                + "				datasets: [{\n"
                + "					label: 'My First dataset',\n"
                + "					backgroundColor: window.chartColors.red,\n"
                + "					borderColor: window.chartColors.red,\n"
                + "					data: [\n"
                + "						D1D1D1D1D1D1D1D1 \n"
                + "					],\n"
                + "					fill: false,\n"
                + "				}, {\n"
                + "					label: 'My Second dataset',\n"
                + "					fill: false,\n"
                + "					backgroundColor: window.chartColors.blue,\n"
                + "					borderColor: window.chartColors.blue,\n"
                + "					data: [\n"
                + "						D2D2D2D2D2D2D2D2\n"
                + "					],\n"
                + "				}]\n"
                + "			},\n"
                + "			options: {\n"
                + "				responsive: true,\n"
                + "				title: {\n"
                + "					display: true,\n"
                + "					text: 'Chart.js Line Chart'\n"
                + "				},\n"
                + "				tooltips: {\n"
                + "					mode: 'index',\n"
                + "					intersect: false,\n"
                + "				},\n"
                + "				hover: {\n"
                + "					mode: 'nearest',\n"
                + "					intersect: true\n"
                + "				},\n"
                + "				scales: {\n"
                + "					xAxes: [{\n"
                + "						display: true,\n"
                + "						scaleLabel: {\n"
                + "							display: true,\n"
                + "							labelString: 'Month'\n"
                + "						}\n"
                + "					}],\n"
                + "					yAxes: [{\n"
                + "						display: true,\n"
                + "						scaleLabel: {\n"
                + "							display: true,\n"
                + "							labelString: 'Value'\n"
                + "						}\n"
                + "					}]\n"
                + "				}\n"
                + "			}\n"
                + "		};\n"
                + "<br/>"
                + "		window.onload = function() {\n"
                + "			var ctx = document.getElementById('canvas').getContext('2d');\n"
                + "			window.myLine = new Chart(ctx, config);\n"
                + "		};\n"
                + "<br/>"
                + "		document.getElementById('randomizeData').addEventListener('click', function() {\n"
                + "			config.data.datasets.forEach(function(dataset) {\n"
                + "				dataset.data = dataset.data.map(function() {\n"
                + "					return randomScalingFactor();\n"
                + "				});\n"
                + "<br/>"
                + "			});\n"
                + "<br/>"
                + "			window.myLine.update();\n"
                + "		});\n"
                + "<br/>"
                + "		var colorNames = Object.keys(window.chartColors);\n"
                + "		document.getElementById('addDataset').addEventListener('click', function() {\n"
                + "			var colorName = colorNames[config.data.datasets.length % colorNames.length];\n"
                + "			var newColor = window.chartColors[colorName];\n"
                + "			var newDataset = {\n"
                + "				label: 'Dataset ' + config.data.datasets.length,\n"
                + "				backgroundColor: newColor,\n"
                + "				borderColor: newColor,\n"
                + "				data: [],\n"
                + "				fill: false\n"
                + "			};\n"
                + "<br/>"
                + "			for (var index = 0; index < config.data.labels.length; ++index) {\n"
                + "				newDataset.data.push(randomScalingFactor());\n"
                + "			}\n"
                + "<br/>"
                + "			config.data.datasets.push(newDataset);\n"
                + "			window.myLine.update();\n"
                + "		});\n"
                + "	";

        s = s.replace("D1D1D1D1D1D1D1D1", getChartDataSeries1());
        s = s.replace("D2D2D2D2D2D2D2D2", getChartDataSeries2());
        s = s.replace("N1N1N1N1N1N1N1N1", getChartNameSeries());
        s = s.replace("My First dataset", getValues1Name());
        s = s.replace("My Second dataset", getValues2Name());
        s = s.replace("Chart.js Line Chart", getChartName());
        return s;
    }

    public void saveSelected() {
        current.setDepartment(sessionController.getDepartment());
        if (getCurrent().getId() != null) {
            if (current.getEncounterDate() == null) {
                current.setEncounterDate(new Date());
            }
            getFacade().edit(current);
            JsfUtil.addSuccessMessage("Updated Successfully.");
        } else {
            current.setCreatedAt(new Date());
            current.setEncounterDate(new Date());
            current.setCreater(getSessionController().getLoggedUser());
            getFacade().create(current);
            JsfUtil.addSuccessMessage("Saved Successfully");
        }
        JsfUtil.addSuccessMessage("Saved");
    }

    public void saveEncounter(PatientEncounter pe) {
        if (pe.getId() != null && pe.getId() > 0) {
            getFacade().edit(pe);
            JsfUtil.addSuccessMessage("Updated Successfully.");
        } else {
            getFacade().create(pe);
        }
    }

    public void updateComments() {
        //   ////// // System.out.println("updating comments");
        //   ////// // System.out.println("current.getComments() = " + current.getComments());
        if (getCurrent().getId() != null && getCurrent().getId() > 0) {
            getFacade().edit(current);
        } else {
            current.setCreatedAt(new Date());
            current.setCreater(getSessionController().getLoggedUser());
            getFacade().create(current);
        }
    }

    public void updatePerson() {
        //   ////// // System.out.println("updating person");
        if (current == null) {
            //   ////// // System.out.println("current = " + current);
            return;
        }
        if (current.getPatient() == null) {
            //   ////// // System.out.println("current.getPatient()  = " + current.getPatient());
            return;
        }
        if (current.getPatient().getPerson() == null) {
            //   ////// // System.out.println("current.getPatient().getPerson() = " + current.getPatient().getPerson());
            return;
        }
        getPersonFacade().edit(current.getPatient().getPerson());
        getPatientFacade().edit(current.getPatient());
    }

    public String issueItems() {
        if (current == null) {
            return "";
        }
        getPharmacySaleController().setPatient(current.getPatient());
        getPharmacySaleController().setPatientSearchTab(1);
        getPharmacySaleController().setOpdEncounterComments(current.getComments());
        getPharmacySaleController().setFromOpdEncounter(true);
        getPharmacySaleController().setPatientTabId("tabSearchPt");
//        getPharmacySaleController().getBill().setPatientEncounter(current);
//        getPharmacySaleController().getBill().setPatient(current.getPatient());
        return "/clinical/clinical_pharmacy_sale";
    }

    public String issueServices() {
        if (current == null) {
            return "";
        }
        getBillController().prepareNewBill();
        getBillController().setSearchedPatient(current.getPatient());
        getBillController().setFromOpdEncounter(true);
        getBillController().setOpdEncounterComments(current.getComments());
        getBillController().setPatientSearchTab(1);
        getBillController().setPatientTabId("tabSearchPt");
        getBillController().setReferredBy(doctor);
        //        getPharmacySaleController().getBill().setPatientEncounter(current);
        //        getPharmacySaleController().getBill().setPatient(current.getPatient());
        return "/opd/opd_bill";
    }

    public PatientEncounter getEncounterToDisplay() {
        return encounterToDisplay;
    }

    public void setEncounterToDisplay(PatientEncounter encounterToDisplay) {
        this.encounterToDisplay = encounterToDisplay;
    }

    public PatientEncounter getStartedEncounter() {
        return startedEncounter;
    }

    public void setStartedEncounter(PatientEncounter startedEncounter) {
        this.startedEncounter = startedEncounter;
    }

    public String prepareToDisplayPastVisit() {
        if (current == null) {
            JsfUtil.addErrorMessage("No visit");
            return "";
        }
        if (encounterToDisplay == null) {
            JsfUtil.addErrorMessage("Select Visit");
            return "";
        }
        setCurrent(encounterToDisplay);
        return "";
    }

    public void backToStartingEncounter() {
        if (startedEncounter == null) {
            JsfUtil.addErrorMessage("No visit");
            return;
        }
        setCurrent(startedEncounter);
    }

    public void setSelectText(String selectText) {
        this.selectText = selectText;
    }

    public PatientEncounterFacade getEjbFacade() {
        return ejbFacade;
    }

    public void setEjbFacade(PatientEncounterFacade ejbFacade) {
        this.ejbFacade = ejbFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public InpatientClinicalDataController() {
    }

    public PatientEncounter getCurrent() {
        if (current == null) {
            current = new PatientEncounter();
            Patient pt = new Patient();
            Person p = new Person();
            pt.setPerson(p);
            current.setPatient(pt);
        }
        return current;
    }

    public void setCurrent(PatientEncounter current) {
        this.current = current;
        forgetEntriesOfOtherVisit(current);
    }

    public void delete() {

        if (current != null) {
            current.setRetired(true);
            current.setRetiredAt(new Date());
            current.setRetirer(getSessionController().getLoggedUser());
            getFacade().edit(current);
            JsfUtil.addSuccessMessage("Deleted Successfully");
        } else {
            JsfUtil.addErrorMessage("Nothing to Delete");
        }
        recreateModel();
        getItems();
        current = null;
        getCurrent();
    }

    private PatientEncounterFacade getFacade() {
        return ejbFacade;
    }

    public List<PatientEncounter> getItems() {
        return items;
    }

    public String getDiagnosisComments() {
        return diagnosisComments;
    }

    public void setDiagnosisComments(String diagnosisComments) {
        this.diagnosisComments = diagnosisComments;
    }

    public ClinicalFindingValue getRemovingCfv() {
        return removingCfv;
    }

    public void setRemovingCfv(ClinicalFindingValue removingCfv) {
        this.removingCfv = removingCfv;
    }

    public PharmacySaleController getPharmacySaleController() {
        return pharmacySaleController;
    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = new Date();
            fromDate = CommonFunctions.getStartOfDay(fromDate);
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = new Date();
            toDate = CommonFunctions.getEndOfDay(toDate);
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public Doctor getDoctor() {
        return doctor;
    }

    public void setDoctor(Doctor doctor) {
        this.doctor = doctor;
    }

    public ClinicalEntityFacade getClinicalEntityFacade() {
        return clinicalFindingItemFacade;
    }

    public BillController getBillController() {
        return billController;
    }

    public PersonFacade getPersonFacade() {
        return personFacade;
    }

    public PatientFacade getPatientFacade() {
        return patientFacade;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public PatientInvestigationFacade getPiFacade() {
        return piFacade;
    }

    public List<Bill> getOpdBills() {
        return opdBills;
    }

    public List<PatientInvestigation> getInvestigations() {
        return investigations;
    }

    public List<String> getCompleteStrings() {
        return completeStrings;
    }

    public void setCompleteStrings(List<String> completeStrings) {
        this.completeStrings = completeStrings;
    }

    public List<Bill> getChannelBills() {
        return channelBills;
    }

    public void setChannelBills(List<Bill> channelBills) {
        this.channelBills = channelBills;
    }

    public InvestigationItem getGraphInvestigationItem() {
        return graphInvestigationItem;
    }

    public void setGraphInvestigationItem(InvestigationItem graphInvestigationItem) {
        this.graphInvestigationItem = graphInvestigationItem;
    }

    public List<PatientEncounter> getSelectedItems() {
        return selectedItems;
    }

    public void setSelectedItems(List<PatientEncounter> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public List<Bill> getPharmacyBills() {
        return pharmacyBills;
    }

    public void setPharmacyBills(List<Bill> pharmacyBills) {
        this.pharmacyBills = pharmacyBills;
    }

    public List<ItemUsage> getCurrentEncounterMedicines() {
        return currentEncounterMedicines;
    }

    public void setCurrentEncounterMedicines(List<ItemUsage> currentEncounterMedicines) {
        this.currentEncounterMedicines = currentEncounterMedicines;
    }

    public List<ItemUsage> getCurrentEncounterDiagnosis() {
        return currentEncounterDiagnosis;
    }

    public void setCurrentEncounterDiagnosis(List<ItemUsage> currentEncounterDiagnosis) {
        this.currentEncounterDiagnosis = currentEncounterDiagnosis;
    }

    public List<ClinicalFindingValue> getPatientAllergies() {
        return patientAllergies;
    }

    public void setPatientAllergies(List<ClinicalFindingValue> patientAllergies) {
        this.patientAllergies = patientAllergies;
    }

    public List<ClinicalFindingValue> getPatientMedicines() {
        return patientMedicines;
    }

    public void setPatientMedicines(List<ClinicalFindingValue> patientMedicines) {
        this.patientMedicines = patientMedicines;
    }

    public List<ClinicalFindingValue> getPatientImages() {
        return patientImages;
    }

    public void setPatientImages(List<ClinicalFindingValue> patientImages) {
        this.patientImages = patientImages;
    }

    public List<ClinicalFindingValue> getPatientDiagnoses() {
        return patientDiagnoses;
    }

    public void setPatientDiagnoses(List<ClinicalFindingValue> patientDiagnoses) {
        this.patientDiagnoses = patientDiagnoses;
    }

    public List<ClinicalFindingValue> getPatientDiagnosticImages() {
        return patientDiagnosticImages;
    }

    public void setPatientDiagnosticImages(List<ClinicalFindingValue> patientDiagnosticImages) {
        this.patientDiagnosticImages = patientDiagnosticImages;
    }

    public ClinicalFindingValue getPatientAllergy() {
        if (patientAllergy == null) {
            patientAllergy = new ClinicalFindingValue();
            patientAllergy.setClinicalFindingValueType(ClinicalFindingValueType.PatientAllergy);
        }
        return patientAllergy;
    }

    public void setPatientAllergy(ClinicalFindingValue patientAllergy) {
        this.patientAllergy = patientAllergy;
    }

    public ClinicalFindingValue getPatientMedicine() {
        if (patientMedicine == null) {
            patientMedicine = new ClinicalFindingValue();
            patientMedicine.setClinicalFindingValueType(ClinicalFindingValueType.PatientMedicine);
            Prescription p = new Prescription();
            patientMedicine.setPrescription(p);
        }
        return patientMedicine;
    }

    public void setPatientMedicine(ClinicalFindingValue patientMedicine) {
        this.patientMedicine = patientMedicine;
    }

    public ClinicalFindingValue getPatientImage() {
        if (patientImage == null) {
            patientImage = new ClinicalFindingValue();
            patientImage.setClinicalFindingValueType(ClinicalFindingValueType.PatientImage);
        }
        return patientImage;
    }

    public void setPatientImage(ClinicalFindingValue patientImage) {
        this.patientImage = patientImage;
    }

    public ClinicalFindingValue getPatientDiagnosis() {
        if (patientDiagnosis == null) {
            patientDiagnosis = new ClinicalFindingValue();
            patientDiagnosis.setClinicalFindingValueType(ClinicalFindingValueType.PatientDiagnosis);
        }
        return patientDiagnosis;
    }

    public void setPatientDiagnosis(ClinicalFindingValue patientDiagnosis) {
        this.patientDiagnosis = patientDiagnosis;
    }

    public ClinicalFindingValue getPatientDiagnosticImage() {
        if (patientDiagnosticImage == null) {
            patientDiagnosticImage = new ClinicalFindingValue();
            patientDiagnosticImage.setClinicalFindingValueType(ClinicalFindingValueType.PatientDiagnosticImage);
        }
        return patientDiagnosticImage;
    }

    public void setPatientDiagnosticImage(ClinicalFindingValue patientDiagnosticImage) {
        this.patientDiagnosticImage = patientDiagnosticImage;
    }

    public ClinicalFindingValue getRemovingClinicalFindingValue() {
        return removingClinicalFindingValue;
    }

    public void setRemovingClinicalFindingValue(ClinicalFindingValue removingClinicalFindingValue) {
        this.removingClinicalFindingValue = removingClinicalFindingValue;
        this.removingCfv = removingClinicalFindingValue;
    }

    public Patient getPatient() {
        return patient;
    }

    public void setPatient(Patient patient) {
        this.patient = patient;
    }

    public ClinicalFindingValueFacade getClinicalFindingValueFacade() {
        return clinicalFindingValueFacade;
    }

    public void setClinicalFindingValueFacade(ClinicalFindingValueFacade clinicalFindingValueFacade) {
        this.clinicalFindingValueFacade = clinicalFindingValueFacade;
    }

    public ItemUsageFacade getItemUsageFacade() {
        return itemUsageFacade;
    }

    public void setItemUsageFacade(ItemUsageFacade itemUsageFacade) {
        this.itemUsageFacade = itemUsageFacade;
    }

    public PrescriptionFacade getPrescriptionFacade() {
        return prescriptionFacade;
    }

    public void setPrescriptionFacade(PrescriptionFacade prescriptionFacade) {
        this.prescriptionFacade = prescriptionFacade;
    }

    public List<Bill> getOpdVisits() {
        return opdVisits;
    }

    public void setOpdVisits(List<Bill> opdVisits) {
        this.opdVisits = opdVisits;
    }

    public String getChartNameSeries() {
        return chartNameSeries;
    }

    public void setChartNameSeries(String chartNameSeries) {
        this.chartNameSeries = chartNameSeries;
    }

    public String getChartDataSeries1() {
        return chartDataSeries1;
    }

    public void setChartDataSeries1(String chartDataSeries1) {
        this.chartDataSeries1 = chartDataSeries1;
    }

    public String getChartDataSeries2() {
        return chartDataSeries2;
    }

    public void setChartDataSeries2(String chartDataSeries2) {
        this.chartDataSeries2 = chartDataSeries2;
    }

    public String getChartName() {
        return chartName;
    }

    public void setChartName(String chartName) {
        this.chartName = chartName;
    }

    public String getValues1Name() {
        return values1Name;
    }

    public void setValues1Name(String values1Name) {
        this.values1Name = values1Name;
    }

    public String getValues2Name() {
        return values2Name;
    }

    public void setValues2Name(String values2Name) {
        this.values2Name = values2Name;
    }

    public String getChartString() {
        return chartString;
    }

    public void setChartString(String chartString) {
        this.chartString = chartString;
    }

    public FavouriteController getFavouriteController() {
        return favouriteController;
    }

    public void setFavouriteController(FavouriteController favouriteController) {
        this.favouriteController = favouriteController;
    }

    public ClinicalFindingValue getAdmissionWardMedicine() {
        if (admissionWardMedicine == null) {
            admissionWardMedicine = new ClinicalFindingValue();
            admissionWardMedicine.setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
            Prescription p = new Prescription();
            admissionWardMedicine.setPrescription(p);
        }
        return admissionWardMedicine;
    }

    public void setAdmissionWardMedicine(ClinicalFindingValue admissionWardMedicine) {
        this.admissionWardMedicine = admissionWardMedicine;
    }

    public List<ClinicalFindingValue> getAdmissionWardMedicines() {
        return admissionWardMedicines;
    }

    public void setAdmissionWardMedicines(List<ClinicalFindingValue> admissionWardMedicines) {
        this.admissionWardMedicines = admissionWardMedicines;
    }

    public List<ClinicalFindingValue> getActiveWardMedicines() {
        return activeWardMedicines;
    }

    public void setActiveWardMedicines(List<ClinicalFindingValue> activeWardMedicines) {
        this.activeWardMedicines = activeWardMedicines;
    }

    public List<ClinicalFindingValue> getPastWardMedicines() {
        return pastWardMedicines;
    }

    public void setPastWardMedicines(List<ClinicalFindingValue> pastWardMedicines) {
        this.pastWardMedicines = pastWardMedicines;
    }

    public ClinicalFindingValue getSelectedWardMedicineToOmit() {
        return selectedWardMedicineToOmit;
    }

    public void setSelectedWardMedicineToOmit(ClinicalFindingValue selectedWardMedicineToOmit) {
        this.selectedWardMedicineToOmit = selectedWardMedicineToOmit;
    }

    public String getOmissionReason() {
        return omissionReason;
    }

    public void setOmissionReason(String omissionReason) {
        this.omissionReason = omissionReason;
    }

    public ClinicalFindingValue getSelectedWardMedicineToChange() {
        return selectedWardMedicineToChange;
    }

    public void setSelectedWardMedicineToChange(ClinicalFindingValue selectedWardMedicineToChange) {
        this.selectedWardMedicineToChange = selectedWardMedicineToChange;
    }

    public Double getNewDose() {
        return newDose;
    }

    public void setNewDose(Double newDose) {
        this.newDose = newDose;
    }

    public MeasurementUnit getNewDoseUnit() {
        return newDoseUnit;
    }

    public void setNewDoseUnit(MeasurementUnit newDoseUnit) {
        this.newDoseUnit = newDoseUnit;
    }

    public MeasurementUnit getNewFrequencyUnit() {
        return newFrequencyUnit;
    }

    public void setNewFrequencyUnit(MeasurementUnit newFrequencyUnit) {
        this.newFrequencyUnit = newFrequencyUnit;
    }

    public ClinicalFindingValue getEncounterMedicine() {
        if (encounterMedicine == null) {
            encounterMedicine = new ClinicalFindingValue();
            encounterMedicine.setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
            Prescription p = new Prescription();
            encounterMedicine.setPrescription(p);
        }
        return encounterMedicine;
    }

    public ClinicalFindingValue getDischargeMedicine() {
        if (dischargeMedicine == null) {
            dischargeMedicine = new ClinicalFindingValue();
            dischargeMedicine.setClinicalFindingValueType(ClinicalFindingValueType.VisitDischargeMedicine);
            Prescription p = new Prescription();
            dischargeMedicine.setPrescription(p);
        }
        return dischargeMedicine;
    }

    public void setEncounterMedicine(ClinicalFindingValue encounterMedicine) {
        this.encounterMedicine = encounterMedicine;
    }

    public List<ClinicalFindingValue> getEncounterMedicines() {
        return encounterMedicines;
    }

    public void setEncounterMedicines(List<ClinicalFindingValue> encounterMedicines) {
        this.encounterMedicines = encounterMedicines;
    }

    public List<ClinicalFindingValue> getEncounterDiagnosticImages() {
        return encounterDiagnosticImages;
    }

    public void setEncounterDiagnosticImages(List<ClinicalFindingValue> encounterDiagnosticImages) {
        this.encounterDiagnosticImages = encounterDiagnosticImages;
    }

    public List<ClinicalFindingValue> getEncounterDiagnoses() {
        if (encounterDiagnoses == null) {
            encounterDiagnoses = new ArrayList<>();
        }
        return encounterDiagnoses;
    }

    public void setEncounterDiagnoses(List<ClinicalFindingValue> encounterDiagnoses) {
        this.encounterDiagnoses = encounterDiagnoses;
    }

    public List<ClinicalFindingValue> getEncounterInvestigations() {
        return encounterInvestigations;
    }

    public void setEncounterInvestigations(List<ClinicalFindingValue> encounterInvestigations) {
        this.encounterInvestigations = encounterInvestigations;
    }

    public List<ClinicalFindingValue> getEncounterImages() {
        return encounterImages;
    }

    public void setEncounterImages(List<ClinicalFindingValue> encounterImages) {
        this.encounterImages = encounterImages;
    }

    private List<ClinicalFindingValue> fillEncounterFindingValues(PatientEncounter encounter) {
        return fillCurrentEncounterFindingValues(encounter, null);
    }

    private List<ClinicalFindingValue> fillEncounterInvestigations(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitInvestigation);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    private List<ClinicalFindingValue> fillEncounterProcedures(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitProcedure);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    private List<ClinicalFindingValue> fillEncounterDiagnoses(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitDiagnosis);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    public List<ClinicalFindingValue> fillEncounterImages(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitImage);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    public List<ClinicalFindingValue> fillEncounterDiagnosticImages(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitDiagnosticImage);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    private List<ClinicalFindingValue> fillEncounterDiadnosticImages(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitDiagnosticImage);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    private List<ClinicalFindingValue> fillEncounterDocuments(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitDocument);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    private List<ClinicalFindingValue> fillEncounterPrescreptions(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitPrescription);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    public ClinicalFindingValue getEncounterDiagnosticImage() {
        return encounterDiagnosticImage;
    }

    public void setEncounterDiagnosticImage(ClinicalFindingValue encounterDiagnosticImage) {
        this.encounterDiagnosticImage = encounterDiagnosticImage;
    }

    public ClinicalFindingValue getEncounterDiagnosis() {
        return encounterDiagnosis;
    }

    public void setEncounterDiagnosis(ClinicalFindingValue encounterDiagnosis) {
        this.encounterDiagnosis = encounterDiagnosis;
    }

    public ClinicalFindingValue getEncounterImage() {
        if (encounterImage == null) {
            encounterImage = new ClinicalFindingValue();
            encounterImage.setClinicalFindingValueType(ClinicalFindingValueType.VisitImage);
            if (current != null) {
                encounterImage.setEncounter(current);
                if (current.getPatient() != null) {
                    encounterImage.setPatient(current.getPatient());
                }
                if (current.getPatient().getPerson() != null) {
                    encounterImage.setPerson(current.getPatient().getPerson());
                }
            }
        }
        return encounterImage;
    }

    public void setEncounterImage(ClinicalFindingValue encounterImage) {
        this.encounterImage = encounterImage;
    }

    public ClinicalFindingValue getEncounterInvestigation() {
        if (encounterInvestigation == null) {
            encounterInvestigation = new ClinicalFindingValue();
            encounterInvestigation.setEncounter(current);
            encounterInvestigation.setClinicalFindingValueType(ClinicalFindingValueType.VisitInvestigation);
            if (current != null) {
                encounterInvestigation.setPatient(current.getPatient());
            }
            if (current.getPatient() != null) {
                encounterInvestigation.setPerson(current.getPatient().getPerson());
            }
        }
        return encounterInvestigation;
    }

    public void setEncounterInvestigation(ClinicalFindingValue encounterInvestigation) {
        this.encounterInvestigation = encounterInvestigation;
    }

    public ClinicalFindingValue getEncounterMedicalFitnessCertificate() {
        return encounterMedicalFitnessCertificate;
    }

    public void setEncounterMedicalFitnessCertificate(ClinicalFindingValue encounterMedicalFitnessCertificate) {
        this.encounterMedicalFitnessCertificate = encounterMedicalFitnessCertificate;
    }

    public ClinicalFindingValue getEncounterMedicalCertificate() {
        return encounterMedicalCertificate;
    }

    public void setEncounterMedicalCertificate(ClinicalFindingValue encounterMedicalCertificate) {
        this.encounterMedicalCertificate = encounterMedicalCertificate;
    }

    public ClinicalFindingValue getEncounterReferral() {
        return encounterReferral;
    }

    public void setEncounterReferral(ClinicalFindingValue encounterReferral) {
        this.encounterReferral = encounterReferral;
    }

    public ClinicalFindingValue getEncounterPrescreption() {
        return encounterPrescreption;
    }

    public void setEncounterPrescreption(ClinicalFindingValue encounterPrescreption) {
        this.encounterPrescreption = encounterPrescreption;
    }

    public List<ClinicalFindingValue> getEncounterDocuments() {
        return encounterDocuments;
    }

    public void setEncounterDocuments(List<ClinicalFindingValue> encounterDocuments) {
        this.encounterDocuments = encounterDocuments;
    }

    public List<ClinicalFindingValue> getEncounterPrescreptions() {
        return encounterPrescreptions;
    }

    public void setEncounterPrescreptions(List<ClinicalFindingValue> encounterPrescreptions) {
        this.encounterPrescreptions = encounterPrescreptions;
    }

    public List<Bill> getPatientBills() {
        return patientBills;
    }

    public void setPatientBills(List<Bill> patientBills) {
        this.patientBills = patientBills;
    }

    public List<ClinicalFindingValue> getEncounterProcedures() {
        return encounterProcedures;
    }

    public void setEncounterProcedures(List<ClinicalFindingValue> encounterProcedures) {
        this.encounterProcedures = encounterProcedures;
    }

    public ClinicalFindingValue getEncounterProcedure() {
        if (encounterProcedure == null) {
            encounterProcedure = new ClinicalFindingValue();
            encounterProcedure.setEncounter(current);
            encounterProcedure.setClinicalFindingValueType(ClinicalFindingValueType.VisitProcedure);
            if (current != null) {
                encounterProcedure.setPatient(current.getPatient());
            }
            if (current.getPatient() != null) {
                encounterProcedure.setPerson(current.getPatient().getPerson());
            }
        }
        return encounterProcedure;
    }

    public void setEncounterProcedure(ClinicalFindingValue encounterProcedure) {
        this.encounterProcedure = encounterProcedure;
    }

    public List<ClinicalFindingValue> getEncounterFindingValues() {
        if (encounterFindingValues == null) {
            encounterFindingValues = fillEncounterFindingValues(current);
            if (encounterFindingValues == null) {
                encounterFindingValues = new ArrayList<>();
            }
        }
        return encounterFindingValues;
    }

    public void setEncounterFindingValues(List<ClinicalFindingValue> encounterFindingValues) {
        this.encounterFindingValues = encounterFindingValues;
    }

    public void uploadPhoto(FileUploadEvent event) {
        if (getCurrent() == null || getCurrent().getId() == null) {
            JsfUtil.addErrorMessage("Select Encounter");
            return;
        }
        if (getCurrent().getId() == null) {
            saveSelected();
        }
        byte[] fileBytes;
        try {
            uploadedFile = event.getFile();
            fileBytes = uploadedFile.getContent();
            getEncounterImage().setImageValue(fileBytes);
        } catch (Exception ex) {
            Logger.getLogger(PhotoCamBean.class.getName()).log(Level.SEVERE, null, ex);
            JsfUtil.addErrorMessage("Error");
            return;
        }

        getEncounterImage().setImageName("encounter_image_" + "000" + ".png");
        getEncounterImage().setImageType(event.getFile().getContentType());
        getEncounterImage().setEncounter(getCurrent());
        getEncounterImage().setClinicalFindingValueType(ClinicalFindingValueType.VisitImage);
        if (getEncounterImage().getId() == null) {
            clinicalFindingValueFacade.create(getEncounterImage());
        } else {
            clinicalFindingValueFacade.edit(getEncounterImage());
        }
        getEncounterImage().setImageName("encounter_image_" + getEncounterImage().getId() + ".png");
        clinicalFindingValueFacade.edit(getEncounterImage());
        getEncounterImages().add(getEncounterImage());
        getEncounterFindingValues().add(getEncounterImage());
        setEncounterImages(fillEncounterImages(getCurrent()));
        fillEncounterImages(getCurrent());
        setEncounterImage(null);
    }

    public void oncaptureVisitPhoto(CaptureEvent captureEvent) {
        if (getCurrent() == null) {
            JsfUtil.addErrorMessage("Select Encounter");
            return;
        }
        if (getCurrent().getId() == null) {
            saveSelected();
        }
        getEncounterImage().setImageValue(captureEvent.getData());
        getEncounterImage().setImageName("encounter_image_" + "000" + ".png");
        getEncounterImage().setImageType("image/png");
        getEncounterImage().setEncounter(getCurrent());
        getEncounterImage().setClinicalFindingValueType(ClinicalFindingValueType.VisitImage);
        if (getEncounterImage().getId() == null) {
            clinicalFindingValueFacade.create(getEncounterImage());
        } else {
            clinicalFindingValueFacade.edit(getEncounterImage());
        }
        getEncounterImage().setImageName("encounter_image_" + getEncounterImage().getId() + ".png");
        clinicalFindingValueFacade.edit(getEncounterImage());
        getEncounterImages().add(getEncounterImage());
        getEncounterFindingValues().add(getEncounterImage());
        setEncounterImages(fillEncounterImages(getCurrent()));
        setEncounterImage(null);
    }

    public UploadedFile getUploadedFile() {
        return uploadedFile;
    }

    public void setUploadedFile(UploadedFile uploadedFile) {
        this.uploadedFile = uploadedFile;
    }

    public List<DocumentTemplate> getUserDocumentTemplates() {
        return userDocumentTemplates;
    }

    public void setUserDocumentTemplates(List<DocumentTemplate> userDocumentTemplates) {
        this.userDocumentTemplates = userDocumentTemplates;
    }

    public DocumentTemplate getSelectedDocumentTemplate() {
        return selectedDocumentTemplate;
    }

    public void setSelectedDocumentTemplate(DocumentTemplate selectedDocumentTemplate) {
        this.selectedDocumentTemplate = selectedDocumentTemplate;
    }

    public int getInpatientClinicalDataTabIndex() {
        return inpatientClinicalDataTabIndex;
    }

    public void setInpatientClinicalDataTabIndex(int inpatientClinicalDataTabIndex) {
        this.inpatientClinicalDataTabIndex = inpatientClinicalDataTabIndex;
    }

    public List<ClinicalFindingValue> getDischargeMedicines() {
        if (dischargeMedicines == null) {
            dischargeMedicines = new ArrayList<>();
        }
        return dischargeMedicines;
    }

    public void setDischargeMedicines(List<ClinicalFindingValue> dischargeMedicines) {
        this.dischargeMedicines = dischargeMedicines;
    }

    public void setDischargeMedicine(ClinicalFindingValue dischargeMedicine) {
        this.dischargeMedicine = dischargeMedicine;
    }

    public Upload getSelectedDiagnosisCardTemplate() {
        return selectedDiagnosisCardTemplate;
    }

    public void setSelectedDiagnosisCardTemplate(Upload selectedDiagnosisCardTemplate) {
        this.selectedDiagnosisCardTemplate = selectedDiagnosisCardTemplate;
    }

    public Upload getSelectedDiagnosisCard() {
        return selectedDiagnosisCard;
    }

    public void setSelectedDiagnosisCard(Upload selectedDiagnosisCard) {
        this.selectedDiagnosisCard = selectedDiagnosisCard;
    }

    public String getDiagnosisCardText() {
        return diagnosisCardText;
    }

    public void setDiagnosisCardText(String diagnosisCardText) {
        this.diagnosisCardText = diagnosisCardText;
    }

    public String navigateToDiagnosisCards(PatientEncounter admission) {
        if (admission == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return "";
        }
        this.parentAdmission = admission;
        this.current = admission;
        fillClinicalAssessments();
        fillCurrentPatientLists(admission.getPatient());
        fillCurrentEncounterLists(admission);
        diagnosisCardTemplates = documentTemplateController.fillByType(DocumentTemplateType.InpatientDiagnosisCard);
        refreshEncounterCreditCompanies();
        return "/inward/inward_diagnosis_cards?faces-redirect=true";
    }

    public List<DocumentTemplate> getDiagnosisCardTemplates() {
        if (diagnosisCardTemplates == null) {
            diagnosisCardTemplates = documentTemplateController.fillByType(DocumentTemplateType.InpatientDiagnosisCard);
        }
        return diagnosisCardTemplates;
    }

    public void refreshDiagnosisCardTemplates() {
        diagnosisCardTemplates = documentTemplateController.fillByType(DocumentTemplateType.InpatientDiagnosisCard);
    }

    public String navigateToInpatientLetters(PatientEncounter admission) {
        if (admission == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return "";
        }
        this.parentAdmission = admission;
        this.current = admission;
        fillClinicalAssessments();
        fillCurrentPatientLists(admission.getPatient());
        fillCurrentEncounterLists(admission);
        letterTemplates = documentTemplateController.fillByType(DocumentTemplateType.InpatientLetter);
        clearInvalidSelectedLetterTemplate();
        refreshEncounterCreditCompanies();
        return "/inward/inward_letters?faces-redirect=true";
    }

    private void clearInvalidSelectedLetterTemplate() {
        if (selectedDocumentTemplate != null
                && (letterTemplates == null || !letterTemplates.contains(selectedDocumentTemplate))) {
            selectedDocumentTemplate = null;
        }
    }

    public List<EncounterCreditCompany> getEncounterCreditCompanies() {
        if (encounterCreditCompanies == null) {
            refreshEncounterCreditCompanies();
        }
        return encounterCreditCompanies;
    }

    public void refreshEncounterCreditCompanies() {
        String jpql = "select ecc from EncounterCreditCompany ecc "
                + "where ecc.retired = false and ecc.patientEncounter = :pe "
                + "order by ecc.id asc";
        Map<String, Object> params = new HashMap<>();
        params.put("pe", current);
        encounterCreditCompanies = encounterCreditCompanyFacade.findByJpql(jpql, params);
        if (encounterCreditCompanies == null) {
            encounterCreditCompanies = new ArrayList<>();
        }
        if (encounterCreditCompanies.size() == 1) {
            selectedEncounterCreditCompanyId = encounterCreditCompanies.get(0).getId();
        } else {
            selectedEncounterCreditCompanyId = null;
        }
    }

    public Long getSelectedEncounterCreditCompanyId() {
        return selectedEncounterCreditCompanyId;
    }

    public void setSelectedEncounterCreditCompanyId(Long selectedEncounterCreditCompanyId) {
        this.selectedEncounterCreditCompanyId = selectedEncounterCreditCompanyId;
    }

    /**
     * Returns true when the admission has more than one linked, non-retired
     * credit company and the user has not yet picked which one to use.
     * Letter generation must be blocked in this case to avoid silently
     * addressing the letter to the wrong insurer/guarantor.
     */
    private boolean requiresCreditCompanySelection() {
        return encounterCreditCompanies != null
                && encounterCreditCompanies.size() > 1
                && getSelectedEncounterCreditCompany() == null;
    }

    private EncounterCreditCompany getSelectedEncounterCreditCompany() {
        if (selectedEncounterCreditCompanyId == null || encounterCreditCompanies == null) {
            return null;
        }
        for (EncounterCreditCompany ecc : encounterCreditCompanies) {
            if (ecc.getId() != null && ecc.getId().equals(selectedEncounterCreditCompanyId)) {
                return ecc;
            }
        }
        return null;
    }

    public List<DocumentTemplate> getLetterTemplates() {
        if (letterTemplates == null) {
            letterTemplates = documentTemplateController.fillByType(DocumentTemplateType.InpatientLetter);
        }
        return letterTemplates;
    }

    public void refreshLetterTemplates() {
        letterTemplates = documentTemplateController.fillByType(DocumentTemplateType.InpatientLetter);
        clearInvalidSelectedLetterTemplate();
    }

    public boolean isEditingDiagnosisCard() {
        return editingDiagnosisCard;
    }

    public void setEditingDiagnosisCard(boolean editingDiagnosisCard) {
        this.editingDiagnosisCard = editingDiagnosisCard;
    }

    public void toggleEditingDiagnosisCard() {
        editingDiagnosisCard = !editingDiagnosisCard;
    }

    private List<PatientEncounter> fillAssessmentsForEncounter(PatientEncounter encounter) {
        if (encounter == null || encounter.getId() == null) {
            return new ArrayList<>();
        }
        java.util.Map<String, Object> m = new HashMap<>();
        m.put("parent", encounter);
        m.put("type", PatientEncounterType.ClinicalAssessment);
        m.put("ret", false);
        String sql = "select e from PatientEncounter e "
                + "where e.parentEncounter=:parent "
                + "and e.patientEncounterType=:type "
                + "and e.retired=:ret "
                + "order by e.encounterDateTime asc";
        List<PatientEncounter> result = ejbFacade.findByJpql(sql, m);
        return result != null ? result : new ArrayList<>();
    }

    public String buildVitalSeries(List<PatientEncounter> assessments, Function<PatientEncounter, String> extractor) {
        if (assessments == null || assessments.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (PatientEncounter a : assessments) {
            String val = extractor.apply(a);
            if (val != null && !val.trim().isEmpty()) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(val.trim());
            }
        }
        return sb.toString();
    }

    public String getEmailRecipient() {
        return emailRecipient;
    }

    public void setEmailRecipient(String emailRecipient) {
        this.emailRecipient = emailRecipient;
    }

    public void prepareDocumentEmailDialog() {
        if (encounterReferral == null || encounterReferral.getLobValue() == null) {
            JsfUtil.addErrorMessage("No document selected or document content is empty");
            return;
        }
        emailRecipient = resolveDefaultEmailRecipient();
    }

    private String resolveDefaultEmailRecipient() {
        EncounterCreditCompany selected = getSelectedEncounterCreditCompany();
        if (selected != null && selected.getInstitution() != null) {
            String e = validEmailOrNull(selected.getInstitution().getEmail());
            if (e != null) {
                return e;
            }
        }
        if (encounterCreditCompanies != null) {
            for (EncounterCreditCompany ecc : encounterCreditCompanies) {
                if (ecc.getInstitution() != null) {
                    String e = validEmailOrNull(ecc.getInstitution().getEmail());
                    if (e != null) {
                        return e;
                    }
                }
            }
        }
        if (current != null && current.getPatient() != null && current.getPatient().getPerson() != null) {
            String e = validEmailOrNull(current.getPatient().getPerson().getEmail());
            if (e != null) {
                return e;
            }
        }
        if (current != null && current.getGuardian() != null) {
            String e = validEmailOrNull(current.getGuardian().getEmail());
            if (e != null) {
                return e;
            }
        }
        return "";
    }

    /** Returns the trimmed value only if it is a valid email address; master-data fields may hold free text. */
    private String validEmailOrNull(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        return !v.isEmpty() && CommonFunctions.isValidEmail(v) ? v : null;
    }

    /**
     * Builds an EmailAttachment from a generated letter/diagnosis card
     * (ClinicalFindingValue.getLobValue() is the rendered HTML content), for
     * use by any compose flow that needs to attach this admission's saved
     * documents. Returns null if the letter has no rendered content.
     */
    public com.divudi.core.data.EmailAttachment toEmailAttachment(ClinicalFindingValue letterOrCard) {
        if (letterOrCard == null || letterOrCard.getLobValue() == null || letterOrCard.getLobValue().isEmpty()) {
            return null;
        }
        String name = letterOrCard.getStringValue() != null && !letterOrCard.getStringValue().trim().isEmpty()
                ? letterOrCard.getStringValue().trim() : "Document";
        name = name.replaceAll("[^a-zA-Z0-9.-]", "_");
        return new com.divudi.core.data.EmailAttachment(
                name + ".html",
                "text/html",
                java.util.Base64.getEncoder().encodeToString(letterOrCard.getLobValue().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    public void sendDocumentEmail() {
        if (encounterReferral == null || encounterReferral.getLobValue() == null) {
            JsfUtil.addErrorMessage("No document selected or document content is empty");
            return;
        }
        if (emailRecipient == null || emailRecipient.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter recipient email");
            return;
        }
        String recipient = emailRecipient.trim();
        if (!CommonFunctions.isValidEmail(recipient)) {
            JsfUtil.addErrorMessage("Please enter a valid email address");
            return;
        }

        String subject = encounterReferral.getStringValue() != null
                ? encounterReferral.getStringValue() : "Inpatient Document";
        String body = encounterReferral.getLobValue();

        com.divudi.core.entity.AppEmail email = new com.divudi.core.entity.AppEmail();
        email.setCreatedAt(new Date());
        email.setCreater(sessionController.getLoggedUser());
        email.setReceipientEmail(recipient);
        email.setMessageSubject(subject);
        email.setMessageBody(body);
        email.setDepartment(sessionController.getLoggedUser().getDepartment());
        email.setInstitution(sessionController.getLoggedUser().getInstitution());
        email.setPatientEncounter(current);
        email.setMessageType(com.divudi.core.data.MessageType.InpatientClinicalDocument);
        email.setSentSuccessfully(false);
        email.setPending(true);
        emailFacade.create(email);

        try {
            boolean success = emailManagerEjb.sendEmail(
                    Collections.singletonList(recipient),
                    body,
                    subject,
                    true
            );
            email.setSentSuccessfully(success);
            email.setPending(!success);
            if (success) {
                email.setSentAt(new Date());
                JsfUtil.addSuccessMessage("Email Sent Successfully");
            } else {
                JsfUtil.addErrorMessage("Sending Email Failed");
            }
            emailFacade.edit(email);
        } catch (Exception ex) {
            JsfUtil.addErrorMessage("Sending Email Failed");
        }
    }

    public StreamedContent downloadAsPdf() {
        if (encounterReferral == null || encounterReferral.getLobValue() == null) {
            JsfUtil.addErrorMessage("No document selected or document content is empty");
            return null;
        }
        try {
            String htmlContent = encounterReferral.getLobValue();
            // Wrap in a full HTML document for proper rendering
            String fullHtml = "<html><head><style>"
                    + "body { font-family: Arial, sans-serif; font-size: 12px; }"
                    + "table { border-collapse: collapse; }"
                    + "</style></head><body>"
                    + htmlContent
                    + "</body></html>";

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            com.itextpdf.html2pdf.HtmlConverter.convertToPdf(fullHtml, outputStream);

            String fileName = "DiagnosisCard";
            if (encounterReferral.getStringValue() != null && !encounterReferral.getStringValue().isEmpty()) {
                fileName = encounterReferral.getStringValue().replaceAll("[^a-zA-Z0-9.-]", "_");
            }
            fileName += "_" + new SimpleDateFormat("yyyy-MM-dd_HH-mm").format(new Date()) + ".pdf";
            ByteArrayInputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());
            return DefaultStreamedContent.builder()
                    .name(fileName)
                    .contentType("application/pdf")
                    .stream(() -> inputStream)
                    .build();
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error generating PDF: " + e.getMessage());
            return null;
        }
    }

    /**
     * The selected diagnosis card as an editable Word file, converted from
     * the same rendered HTML the screen and the PDF use (#25614).
     */
    public StreamedContent downloadAsWord() {
        return downloadEditable("docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    }

    /**
     * The selected diagnosis card as an RTF file (#25614).
     */
    public StreamedContent downloadAsRtf() {
        return downloadEditable("rtf", "application/rtf");
    }

    private StreamedContent downloadEditable(String extension, String contentType) {
        if (encounterReferral == null || encounterReferral.getLobValue() == null) {
            JsfUtil.addErrorMessage("No document selected or document content is empty");
            return null;
        }
        try {
            String html = encounterReferral.getLobValue();
            HtmlDocumentConverter.ImageResolver resolver = this::loadAppImage;
            byte[] bytes = "rtf".equals(extension)
                    ? HtmlDocumentConverter.toRtf(html, resolver)
                    : HtmlDocumentConverter.toDocx(html, resolver);
            String fileName = "DiagnosisCard";
            if (encounterReferral.getStringValue() != null && !encounterReferral.getStringValue().isEmpty()) {
                fileName = encounterReferral.getStringValue().replaceAll("[^a-zA-Z0-9.-]", "_");
            }
            fileName += "_" + new SimpleDateFormat("yyyy-MM-dd_HH-mm").format(new Date()) + "." + extension;
            return DefaultStreamedContent.builder()
                    .name(fileName)
                    .contentType(contentType)
                    .stream(() -> new ByteArrayInputStream(bytes))
                    .build();
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error generating the " + extension.toUpperCase() + " file: " + e.getMessage());
            return null;
        }
    }

    /**
     * Bytes of an image the card references by a path inside this
     * application (e.g. /rh/resources/image/logo.png); null for anything
     * else, so the file is never built from an outside URL.
     */
    private byte[] loadAppImage(String src) {
        if (src == null || src.contains("://") || src.startsWith("//")) {
            return null;
        }
        javax.faces.context.FacesContext fc = javax.faces.context.FacesContext.getCurrentInstance();
        if (fc == null) {
            return null;
        }
        javax.faces.context.ExternalContext ec = fc.getExternalContext();
        String[] parts = src.split("[?#]");
        if (parts.length == 0 || parts[0].isEmpty() || parts[0].contains("%")) {
            return null;
        }
        String path;
        try {
            // Hardening, tracked under #25614.
            path = new java.net.URI(null, null, parts[0], null).normalize().getPath();
        } catch (java.net.URISyntaxException e) {
            return null;
        }
        if (path == null) {
            return null;
        }
        path = path.replaceAll("/{2,}", "/");
        String contextPath = ec.getRequestContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath + "/")) {
            path = path.substring(contextPath.length());
        }
        // Hardening, tracked under #25614: only image files outside WEB-INF/META-INF.
        String lower = path.toLowerCase(java.util.Locale.ROOT);
        if (!path.startsWith("/") || path.contains("..") || path.contains("\\")
                || lower.startsWith("/web-inf") || lower.startsWith("/meta-inf")
                || !lower.matches(".*\\.(png|jpe?g|gif|bmp)$")) {
            return null;
        }
        try (java.io.InputStream in = ec.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) != -1) {
                out.write(buf, 0, r);
                if (out.size() > 5_000_000) {
                    return null;
                }
            }
            return out.toByteArray();
        } catch (java.io.IOException e) {
            return null;
        }
    }

}

enum ClinicalField {

    History,
    Examination,
    Investigations,
    Treatments,
    Management,
}
