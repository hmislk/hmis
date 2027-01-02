/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.clinical;

import com.divudi.bean.common.BillController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SearchController;
import com.divudi.bean.common.SessionController;

import com.divudi.bean.pharmacy.PharmacySaleController;
import com.divudi.core.data.BillType;
import com.divudi.core.data.SymanticType;
import com.divudi.core.data.clinical.ClinicalFindingValueType;
import com.divudi.core.data.clinical.DocumentTemplateType;
import com.divudi.core.data.clinical.PrescriptionTemplateType;
import com.divudi.core.data.inward.PatientEncounterType;
import com.divudi.core.data.lab.InvestigationResultForGraph;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.Doctor;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.clinical.ClinicalEntity;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.entity.clinical.DocumentTemplate;
import com.divudi.core.entity.clinical.ItemUsage;
import com.divudi.core.entity.clinical.Prescription;
import com.divudi.core.entity.clinical.PrescriptionTemplate;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.Vmp;
import com.divudi.core.data.clinical.IssuableMedicineSuggestion;
import com.divudi.core.entity.ConfigOption;
import com.divudi.bean.common.ConfigOptionController;
import com.divudi.bean.common.DepartmentController;
import com.divudi.core.data.DepartmentType;
import com.divudi.ejb.PharmacyBean;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.ConfigOptionFacade;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.ClinicalEntityFacade;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.core.facade.ItemUsageFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.facade.PrescriptionFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.bean.common.PageMetadataRegistry;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.OptionValueType;
import com.divudi.core.data.admin.ConfigOptionInfo;
import com.divudi.core.data.admin.PageMetadata;
import com.divudi.core.data.admin.PrivilegeInfo;
import com.divudi.bean.lab.CommonReportItemController;
import com.divudi.bean.lab.PatientReportController;
import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.facade.InvestigationItemFacade;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;

import com.divudi.core.util.CommonFunctions;
import org.primefaces.model.DefaultStreamedContent;
import javax.faces.context.FacesContext;
import javax.faces.context.PartialViewContext;
import javax.faces.event.PhaseEvent;
import javax.faces.event.PhaseId;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Calendar;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.faces.component.UIComponent;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;
import org.primefaces.event.CaptureEvent;
import org.primefaces.event.FileUploadEvent;
import org.primefaces.model.StreamedContent;
import org.primefaces.model.file.UploadedFile;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import java.io.ByteArrayOutputStream;

import org.primefaces.model.charts.ChartData;
import org.primefaces.model.charts.line.LineChartDataSet;
import org.primefaces.model.charts.line.LineChartModel;
import org.primefaces.model.charts.line.LineChartOptions;
import org.primefaces.model.charts.optionconfig.title.Title;
import org.primefaces.model.charts.optionconfig.elements.Elements;
import org.primefaces.model.charts.optionconfig.elements.ElementsLine;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class PatientEncounterController implements Serializable {

    /**
     * EJBs
     */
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
    PatientInvestigationFacade piFacade;
    @EJB
    private ItemUsageFacade itemUsageFacade;
    @EJB
    private PrescriptionFacade prescriptionFacade;
    @EJB
    InvestigationItemFacade investigationItemFacade;
    @EJB
    PharmacyBean pharmacyBean;
    @EJB
    DepartmentFacade departmentFacade;
    @EJB
    ConfigOptionFacade configOptionFacade;

    /**
     * Controllers
     */
    @Inject
    SessionController sessionController;
    @EJB
    private com.divudi.service.AuditService auditService;
    @Inject
    PharmacySaleController pharmacySaleController;
    @Inject
    BillController billController;
    @Inject
    DocumentTemplateController documentTemplateController;
    @Inject
    SearchController searchController;
    @Inject
    CommonReportItemController commonReportItemController;
    @Inject
    private PatientReportController patientReportController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    ConfigOptionController configOptionController;
    @Inject
    PageMetadataRegistry pageMetadataRegistry;
    @Inject
    DepartmentController departmentController;
    @PostConstruct
    public void init() {
        registerPageMetadata();
    }

    private void registerPageMetadata() {
        if (pageMetadataRegistry == null) {
            return;
        }
        PageMetadata metadata = new PageMetadata();
        metadata.setPagePath("emr/opd_visit");
        metadata.setPageName("OPD Visit");
        metadata.setDescription("OPD patient encounter and prescription management");
        metadata.setControllerClass("PatientEncounterController");

        metadata.addConfigOption(new ConfigOptionInfo(
                "Default Outdoor Pharmacy Department",
                "Default pharmacy department for resolving issuable outdoor medicines during prescription",
                OptionScope.DEPARTMENT
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Default Indoor Pharmacy Department",
                "Default pharmacy department for resolving issuable indoor medicines during prescription",
                OptionScope.DEPARTMENT
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Long Date Format",
                "Date format pattern used for displaying dates",
                OptionScope.APPLICATION
        ));

        metadata.addPrivilege(new PrivilegeInfo(
                "Admin",
                "Administrative access to page configuration",
                "Config button visibility"
        ));

        pageMetadataRegistry.registerPage(metadata);
    }

    /**
     * Properties
     */
    List<String> completeStrings = null;
    private static final long serialVersionUID = 1L;
    //
    private List<PatientEncounter> selectedItems;
    private PatientEncounter current;
    private List<PatientEncounter> items = null;
    List<PatientEncounter> encounters;

    @Inject
    private FavouriteController favouriteController;

    private Patient patient;

    private List<DocumentTemplate> userDocumentTemplates;
    private DocumentTemplate selectedDocumentTemplate;

    // Medical Certificate date fields
    private Date medicalCertificateFromDate;
    private Date medicalCertificateToDate;

    private ClinicalFindingValue patientAllergy;
    private ClinicalFindingValue patientMedicine;
    private ClinicalFindingValue patientImage;
    private ClinicalFindingValue patientDiagnosis;
    private ClinicalFindingValue patientProcedure;
    private ClinicalFindingValue patientDiagnosticImage;
    private ClinicalFindingValue removingClinicalFindingValue;

    private List<ClinicalFindingValue> patientClinicalFindingValues;
    private List<ClinicalFindingValue> patientAllergies;
    private List<ClinicalFindingValue> patientMedicines;
    private List<ClinicalFindingValue> patientImages;
    private List<ClinicalFindingValue> patientDiagnoses;
    private List<ClinicalFindingValue> patientProcedures;
    private List<ClinicalFindingValue> patientDiagnosticImages;

    private ClinicalFindingValue encounterMedicine;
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
    private ClinicalFindingValue encounterPlanOfAction;
    private ClinicalFindingValue encounterInvestigationResult;

    private List<ClinicalFindingValue> encounterMedicines;
    private List<ClinicalFindingValue> encounterDiagnosticImages;
    private List<ClinicalFindingValue> encounterDiagnoses;
    private List<ClinicalFindingValue> encounterImages;
    private List<ClinicalFindingValue> encounterInvestigations;
    private List<ClinicalFindingValue> encounterProcedures;
    private List<ClinicalFindingValue> encounterDocuments;
    private List<ClinicalFindingValue> encounterPrescreptions;
    private List<ClinicalFindingValue> encounterFindingValues;
    private List<ClinicalFindingValue> encounterPlanOfActions;
    private List<ClinicalFindingValue> encounterInvestigationResults;

    private PatientInvestigation currentPtIx;
    private ClinicalFindingValue currentEIResult;
    private PatientReport currentPatientReport;
    private Investigation currentReportInvestigation;
    private BillItem currentBillItem;
    private Bill bill;

    private List<ClinicalFindingValue> pastPatientMedicineHistory;

    public List<ClinicalFindingValue> getEncounterPlanOfActions() {
        return encounterPlanOfActions;
    }

    public void setEncounterPlanOfActions(List<ClinicalFindingValue> encounterPlanOfActions) {
        this.encounterPlanOfActions = encounterPlanOfActions;
    }

    private List<ItemUsage> currentEncounterMedicines;
    private List<ItemUsage> currentEncounterDiagnosis;
    private List<Bill> patientBills;
    private List<Bill> opdBills;
    private List<Bill> opdVisits;
    private List<Bill> pharmacyBills;
    private List<Bill> channelBills;
    private List<PatientInvestigation> investigations;
    private List<PatientInvestigation> patientInvestigations;
    private String selectText = "";

    private Item diagnosis;
    private String diagnosisComments;
    private Investigation investigation;

    private ClinicalFindingValue removingCfv;
    private List<IssuableMedicineSuggestion> issuableSuggestions;
    private Department defaultOutdoorPharmacy;
    private Department defaultIndoorPharmacy;
    private List<Department> pharmacyDepartments;

    private PatientEncounter encounterToDisplay;
    private PatientEncounter startedEncounter;

    private Date fromDate;
    private Date toDate;
    private Institution institution;
    private Department department;
    private Doctor doctor;

    // Referral properties for document templates
    private Institution referralInstitution;
    private Staff referralDoctor;

    private String chartNameSeries;
    private String chartDataSeries1;
    private String chartDataSeries2;
    private String chartName;
    private String values1Name;
    private String values2Name;

    private LineChartModel bloodPressureChartModel;

    private String chartString;

    private InvestigationItem graphInvestigationItem;

    private UploadedFile uploadedFile;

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

        // If this is a referral template, save the referral information to the encounter
        if (selectedDocumentTemplate.getType() == DocumentTemplateType.Referral) {
            if (current != null) {
                current.setReferredByInstitution(referralInstitution);
                current.setReferringDoctor(referralDoctor);
            }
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

    public void addPlanOfAction() {
        if (current == null) {
            JsfUtil.addErrorMessage("Please select a visit");
            return;
        }
        if (encounterPlanOfAction == null) {
            JsfUtil.addErrorMessage("Please select a plan of action");
            return;
        }
        if (encounterPlanOfAction.getItemValue() == null) {
            JsfUtil.addErrorMessage("Please select a plan of action");
            return;
        }
        takeOpenVisit(encounterPlanOfAction);
        if (encounterPlanOfAction.getId() == null) {
            clinicalFindingValueFacade.create(encounterPlanOfAction);
        } else {
            clinicalFindingValueFacade.edit(encounterPlanOfAction);
        }

        current.getClinicalFindingValues().add(encounterPlanOfAction);
        getFacade().edit(current);

        getEncounterFindingValues().add(encounterPlanOfAction);
        setEncounterPlanOfActions(fillPlanOfAction(current));

        encounterPlanOfAction = null;

        JsfUtil.addSuccessMessage("Plan of Action added");

    }

    public void saveEncounterReferral() {
        if (encounterReferral == null) {
            JsfUtil.addErrorMessage("Nothing to save");
            return;
        }
        if (!isDocumentOfOpenVisit()) {
            return;
        }
        // Shown unescaped on the visit and card pages: keep formatting only
        encounterReferral.setLobValue(com.divudi.core.util.CardHtmlSanitizer.sanitizeExistingForStorage(encounterReferral.getLobValue()));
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
        encounterReferral.setLobValue(com.divudi.core.util.CardHtmlSanitizer.sanitizeExistingForStorage(encounterReferral.getLobValue()));
        encounterReferral.setRetired(true);
        encounterDocuments.remove(encounterReferral);
        if (encounterReferral.getId() == null) {
            clinicalFindingValueFacade.create(encounterReferral);
            JsfUtil.addSuccessMessage("Removed");
        } else {
            clinicalFindingValueFacade.edit(encounterReferral);
            JsfUtil.addSuccessMessage("Removed");
        }
    }

    public StreamedContent downloadAsWordDocument() {
        if (encounterReferral == null || encounterReferral.getLobValue() == null) {
            JsfUtil.addErrorMessage("No document selected or document content is empty");
            return null;
        }

        try {
            // Create a new Word document
            XWPFDocument document = new XWPFDocument();

            // Get the HTML content from the text editor
            String htmlContent = encounterReferral.getLobValue();

            // Convert HTML to plain text (basic conversion)
            String plainText = htmlContent
                    .replaceAll("(?i)<br[^>]*>", "\n")
                    .replaceAll("(?i)<p[^>]*>", "\n")
                    .replaceAll("(?i)</p>", "\n")
                    .replaceAll("(?i)<div[^>]*>", "\n")
                    .replaceAll("(?i)</div>", "\n")
                    .replaceAll("(?i)<[^>]+>", "")
                    .replaceAll("&nbsp;", " ")
                    .replaceAll("&amp;", "&")
                    .replaceAll("&lt;", "<")
                    .replaceAll("&gt;", ">")
                    .trim();

            // Create paragraphs from the text content
            String[] lines = plainText.split("\n");
            for (String line : lines) {
                if (line.trim().length() > 0) {
                    XWPFParagraph paragraph = document.createParagraph();
                    XWPFRun run = paragraph.createRun();
                    run.setText(line.trim());
                    run.setFontSize(12);
                    run.setFontFamily("Calibri");
                }
            }

            // Convert to byte array
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            document.write(outputStream);
            document.close();

            // Create the file name
            String fileName = "Document";
            if (encounterReferral.getStringValue() != null && !encounterReferral.getStringValue().isEmpty()) {
                fileName = encounterReferral.getStringValue().replaceAll("[^a-zA-Z0-9.-]", "_");
            }
            fileName += "_" + new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm").format(new Date()) + ".docx";

            // Create StreamedContent. Make a new stream for each read,
            // so that a second read does not get a used stream.
            byte[] documentBytes = outputStream.toByteArray();
            return DefaultStreamedContent.builder()
                    .name(fileName)
                    .contentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                    .stream(() -> new ByteArrayInputStream(documentBytes))
                    .build();

        } catch (IOException e) {
            Logger.getLogger(PatientEncounterController.class.getName())
                    .log(Level.SEVERE, "Error generating Word document", e);
            JsfUtil.addErrorMessage("Error generating Word document: " + e.getMessage());
            return null;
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

    public void createNewResultReport(ClinicalFindingValue pf) {
        currentPtIx = createPatientInvestigation(pf);

        patientReportController.setCurrentPtIx(currentPtIx);
        patientReportController.createNewReport(currentPtIx);
        PatientReport report = patientReportController.getCurrentPatientReport();
        if (report == null || report.getPatientInvestigation() != currentPtIx) {
            // No report was made. Do not link the report that was open before.
            throw new IllegalStateException("No report was made for the test");
        }
        pf.setPatientReport(report);
    }

    public void addEncounterInvestigationResults() {
        if (current == null) {
            JsfUtil.addErrorMessage("Please select a visit");
            return;
        }
        if (isPageOfAnotherVisit()) {
            // The getter did not keep the values of this page.
            JsfUtil.addErrorMessage(RESULT_OF_ANOTHER_VISIT);
            return;
        }
        if (encounterInvestigationResult == null) {
            JsfUtil.addErrorMessage("Please select a test");
            return;
        }
        if (hasTestOrNote(encounterInvestigationResult) && !isSameVisit(encounterInvestigationResult.getEncounter(), current)) {
            encounterInvestigationResult = null;
            JsfUtil.addErrorMessage(RESULT_OF_ANOTHER_VISIT);
            return;
        }
        if (encounterInvestigationResult.getItemValue() == null) {
            JsfUtil.addErrorMessage("Please select an investigation");
            return;
        }
        String refusal = resultReportRefusal(encounterInvestigationResult);
        if (refusal != null) {
            JsfUtil.addErrorMessage(refusal);
            return;
        }

        final ClinicalFindingValue result = encounterInvestigationResult;
        // The same visit can be read from the database again after the page made this entry.
        takeOpenVisit(result);

        Runnable openReportAgain = patientReportController.keepOpenReport();
        currentPtIx = null;
        try {
            if (result.getId() == null) {
                clinicalFindingValueFacade.create(result);
            } else {
                clinicalFindingValueFacade.edit(result);
            }
            createNewResultReport(result);
            clinicalFindingValueFacade.edit(result);
            current.getClinicalFindingValues().add(result);
            getFacade().edit(current);
        } catch (Exception e) {
            Logger.getLogger(PatientEncounterController.class.getName())
                    .log(Level.SEVERE, "Add Test Results failed", e);
            current.getClinicalFindingValues().removeIf(v -> v == result);
            boolean allRetired = retireFailedResult(result);
            openReportAgain.run();
            // Keep the entries of the user for the next try.
            encounterInvestigationResult = null;
            getEncounterInvestigationResult().setItemValue(result.getItemValue());
            getEncounterInvestigationResult().setLobValue(result.getLobValue());
            JsfUtil.addErrorMessage(allRetired
                    ? "The report could not be made, so the test result was not added. Please try again."
                    : "The result was not added completely. Open the visit again and check the list before you try again.");
            return;
        }

        getEncounterFindingValues().add(result);
        setEncounterInvestigationResults(fillEncounterInvestigationResults(current));
        encounterInvestigationResult = null;
        JsfUtil.addSuccessMessage("Investigation Report added");

    }

    private static final String RESULT_OF_ANOTHER_VISIT = "The test and the note were entered for another visit. "
            + "They were removed and nothing was saved. Please open the visit again and enter them again.";
    /** Name of the page attribute that holds the id of the visit on the page. */
    private static final String VISIT_OF_PAGE = "patientEncounterController.visitOfPage";
    private static final String PAGE_OF_ANOTHER_VISIT = "Nothing was saved. This page was opened for another visit. "
            + "Open that visit again and enter the values again.";
    /** The form of the visit page, and its message area. */
    private static final String VISIT_FORM = "formImage";
    private static final String VISIT_FORM_MESSAGES = VISIT_FORM + ":msg";

    /**
     * The visit page calls this before each phase. A click in an old browser
     * tab of another visit stops here, before the values of the page go into
     * the open visit. So no value is taken over and no action runs.
     */
    public void checkVisitOfPage(PhaseEvent event) {
        getCurrent();
        if (event.getPhaseId() == PhaseId.RENDER_RESPONSE) {
            rememberVisitOfPage();
            return;
        }
        FacesContext context = event.getFacesContext();
        if (event.getPhaseId() != PhaseId.APPLY_REQUEST_VALUES || !isVisitFormSubmitted(context)) {
            return;
        }
        if (context.getViewRoot().getAttributes().containsKey(VISIT_OF_PAGE) && !isPageOfAnotherVisit()) {
            return;
        }
        // First, because JSF goes on with the click when this method fails later.
        context.renderResponse();
        JsfUtil.addErrorMessage(PAGE_OF_ANOTHER_VISIT);
        context.validationFailed();
        PartialViewContext partial = context.getPartialViewContext();
        if (partial != null && partial.isPartialRequest()) {
            // The page keeps its content. Only the message is drawn, so that no part of the open visit shows in it.
            partial.getRenderIds().clear();
            partial.getRenderIds().add(VISIT_FORM_MESSAGES);
        }
    }

    /** The menu of the template has its own form. It must work in an old browser tab too. */
    private static boolean isVisitFormSubmitted(FacesContext context) {
        Map<String, String> parameters = context.getExternalContext().getRequestParameterMap();
        String source = parameters.get("javax.faces.source");
        return parameters.containsKey(VISIT_FORM) || (source != null && source.startsWith(VISIT_FORM + ":"));
    }

    /**
     * The open visit is in the session, so a browser tab can still show visit A
     * after visit B is opened in another tab. Each page keeps the id of its
     * visit in its own saved state. A partial update does not change the id,
     * because the page then still shows the patient of visit A.
     */
    private void rememberVisitOfPage() {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context == null || context.getViewRoot() == null || context.getCurrentPhaseId() != PhaseId.RENDER_RESPONSE) {
            return;
        }
        PartialViewContext partial = context.getPartialViewContext();
        if (partial != null && partial.isPartialRequest() && !partial.isRenderAll()) {
            return;
        }
        context.getViewRoot().getAttributes().put(VISIT_OF_PAGE, current.getId() == null ? keyOfUnsavedVisit() : current.getId());
    }

    /** A visit that is not saved has no id. The object stays the same when it is saved. */
    private String keyOfUnsavedVisit() {
        return "unsaved " + System.identityHashCode(current);
    }

    /**
     * True when the submitted page shows a visit that is not the open one.
     */
    private boolean isPageOfAnotherVisit() {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context == null || context.getViewRoot() == null) {
            return false;
        }
        Object visitOfPage = context.getViewRoot().getAttributes().get(VISIT_OF_PAGE);
        return visitOfPage != null && !visitOfPage.equals(current.getId()) && !visitOfPage.equals(keyOfUnsavedVisit());
    }

    private static boolean hasTestOrNote(ClinicalFindingValue result) {
        return result.getItemValue() != null
                || (result.getLobValue() != null && !result.getLobValue().trim().isEmpty());
    }

    /**
     * Two visits that are not saved have no id, so they are the same only when
     * they are the same object.
     */
    private static boolean isSameVisit(PatientEncounter a, PatientEncounter b) {
        return a == b || (a != null && b != null && a.getId() != null && a.getId().equals(b.getId()));
    }

    /**
     * Checks what a report needs before anything is saved.
     *
     * @return the message for the user, or null when the report can be made
     */
    private String resultReportRefusal(ClinicalFindingValue result) {
        if (current.getId() == null) {
            return "Please save the visit first";
        }
        Patient patient = current.getPatient();
        if (patient == null || patient.getId() == null || patient.getPerson() == null) {
            return "The visit has no saved patient";
        }
        // The same rule and messages as for a new report on the Laboratory Dashboard.
        Patient storedPatient = getPatientFacade().findWithoutCache(patient.getId());
        if (storedPatient == null || storedPatient.getPerson() == null) {
            return "The visit has no saved patient";
        }
        if (storedPatient.getPerson().getDob() == null) {
            return "Patient Age is Invalid or Missing";
        }
        if (storedPatient.getPerson().getSex() == null) {
            return "Patient Gender is Invalid or Missing";
        }
        if (!(result.getItemValue() instanceof Investigation)) {
            return "Please select an investigation";
        }
        Item reportedAs = result.getItemValue().getReportedAs();
        if (reportedAs != null && !(reportedAs instanceof Investigation)) {
            return "The report format of this test is not an investigation. Please correct the test.";
        }
        return null;
    }

    /**
     * Retires what a failed "Add Test Results" saved, so that no active
     * investigation stays without a report. Each step is tried even when
     * another one fails.
     *
     * @return false when a step failed, so that something can still be active
     */
    private boolean retireFailedResult(ClinicalFindingValue result) {
        boolean allRetired = true;
        final String comments = "The report could not be made";
        final PatientInvestigation failedPtIx = currentPtIx;
        currentPtIx = null;
        if (failedPtIx != null && failedPtIx.getId() != null) {
            try {
                failedPtIx.setRetired(true);
                failedPtIx.setRetiredAt(new Date());
                failedPtIx.setRetirer(sessionController.getLoggedUser());
                failedPtIx.setRetireComments(comments);
                getPiFacade().edit(failedPtIx);
            } catch (Exception e) {
                allRetired = false;
                Logger.getLogger(PatientEncounterController.class.getName())
                        .log(Level.SEVERE, "Could not retire the investigation of a failed test result", e);
            }
            try {
                patientReportController.retireReportsOfInvestigation(failedPtIx, comments);
            } catch (Exception e) {
                allRetired = false;
                Logger.getLogger(PatientEncounterController.class.getName())
                        .log(Level.SEVERE, "Could not retire the report of a failed test result", e);
            }
        }
        if (result.getId() != null) {
            try {
                result.setRetired(true);
                clinicalFindingValueFacade.edit(result);
            } catch (Exception e) {
                allRetired = false;
                Logger.getLogger(PatientEncounterController.class.getName())
                        .log(Level.SEVERE, "Could not retire a failed test result", e);
            }
        }
        return allRetired;
    }

    public PatientInvestigation createPatientInvestigation(ClinicalFindingValue pf) {
        PatientInvestigation pi = new PatientInvestigation();
        if (pf.getClinicalFindingValueType() != ClinicalFindingValueType.VisitInvestigationResult) {
            return pi;
        }
        pi.setCreatedAt(Calendar.getInstance().getTime());
        pi.setCreater(sessionController.getLoggedUser());
        pi.setApproved(Boolean.FALSE);
        pi.setCancelled(Boolean.FALSE);
        pi.setCollected(Boolean.TRUE);
        pi.setReceived(Boolean.TRUE);
        pi.setDataEntered(Boolean.FALSE);
        pi.setInvestigation((Investigation) pf.getItemValue());
        pi.setOutsourced(Boolean.FALSE);
        pi.setEncounter(pf.getEncounter());
        pi.setPatient(pf.getPatient());
        pi.setPerformed(Boolean.FALSE);
        pi.setPrinted(Boolean.FALSE);
        pi.setPrinted(Boolean.FALSE);
        pi.setReceived(Boolean.TRUE);
        pi.setRetired(false);
//        createBillItemForPatientInvestigation(pi);
        if (pi.getId() == null) {
            getPiFacade().create(pi);
        }

        return pi;
    }

//    public void createBillItemForPatientInvestigation(PatientInvestigation pi){
//        BillItem bi = new BillItem();
//        bi.setQty(1.0);
//        bi.setItem(pi.getInvestigation());
//        if(bill==null){
//            bill = new Bill();
//        }
//        bill.setPatient(pi.getPatient());
//        bill.setCreatedAt(new Date());
//        bill.setCreater(sessionController.getLoggedUser());
//        bill.setPatient(pi.getPatient());
//        bill.setBalance(0.0);
//        bi.setCreatedAt(bill.getCreatedAt());
//        bi.setCreater(sessionController.getLoggedUser());
//        if (bill.getId()==null){
//            billFacade.create(bill);
//        }
//
//        bi.setBill(bill);
//
//        if (bi.getId() == null) {
//            billItemFacade.create(bi);
//        }
//        pi.setBillItem(bi);
//    }
    public void addDx() {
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

    public void fillMedicines(Patient patient) {
        if (encounterMedicines == null) {
            encounterMedicines = new ArrayList<>();
        }
        List<ClinicalFindingValueType> temp = new ArrayList<>();
        temp.add(ClinicalFindingValueType.PatientMedicine);

        List<ClinicalFindingValue> tmpCli = fillCurrentPatientClinicalFindingValues(patient, temp);
        if (tmpCli == null || tmpCli.isEmpty()) {
            JsfUtil.addErrorMessage("No medications found on Patient Profile");
            return;
        }

        // Taken before the loop: profile rows of one item (e.g. morning and night) are all copied.
        Set<Long> visitMedicineItemIds = activeVisitMedicineItemIds();
        Set<String> skippedMedicines = new LinkedHashSet<>();
        int addedCount = 0;

        for (ClinicalFindingValue cli : tmpCli) {
            if (cli == null) {
                continue;
            }
            Prescription profilePrescription = cli.getPrescription();
            // A PatientMedicine row without a prescription returns a new, empty one.
            if (profilePrescription == null
                    || (profilePrescription.getId() == null && profilePrescription.getItem() == null)) {
                continue;
            }

            Item item = profilePrescription.getItem();
            if (item != null && item.getId() != null && visitMedicineItemIds.contains(item.getId())) {
                skippedMedicines.add(item.getName());
                continue;
            }

            Prescription copiedPrescription = copyPrescriptionForVisit(profilePrescription);
            prescriptionFacade.create(copiedPrescription);

            ClinicalFindingValue visitMedicine = new ClinicalFindingValue();
            visitMedicine.setEncounter(current);
            visitMedicine.setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
            visitMedicine.setOrderNo(cli.getOrderNo());
            visitMedicine.setPrescription(copiedPrescription);
            clinicalFindingValueFacade.create(visitMedicine);

            getEncounterFindingValues().add(visitMedicine);
            encounterMedicines.add(visitMedicine);
            addedCount++;
        }
        if (!skippedMedicines.isEmpty()) {
            String skipped = String.join(", ", skippedMedicines);
            if (addedCount == 0) {
                JsfUtil.addWarningMessage("Nothing was added. Already in this visit: " + skipped);
            } else {
                JsfUtil.addWarningMessage("Already in this visit, so not added again: " + skipped);
            }
        }
        if (addedCount == 0) {
            return;
        }
        refreshIssuableSuggestions();
        updateOrGeneratePrescription();
    }

    private Set<Long> activeVisitMedicineItemIds() {
        Set<Long> itemIds = new HashSet<>();
        for (ClinicalFindingValue cfv : getEncounterFindingValues()) {
            if (cfv == null || cfv.isRetired()
                    || cfv.getClinicalFindingValueType() != ClinicalFindingValueType.VisitMedicine
                    || cfv.getPrescription() == null) {
                continue;
            }
            Item item = cfv.getPrescription().getItem();
            if (item != null && item.getId() != null) {
                itemIds.add(item.getId());
            }
        }
        return itemIds;
    }

    private Prescription copyPrescriptionForVisit(Prescription source) {
        Prescription copy = new Prescription();
        if (source == null) {
            return copy;
        }
        copy.setItem(source.getItem());
        copy.setCategory(source.getCategory());
        copy.setDose(source.getDose());
        copy.setDoseUnit(source.getDoseUnit());
        copy.setFrequencyUnit(source.getFrequencyUnit());
        copy.setDuration(source.getDuration());
        copy.setDurationUnit(source.getDurationUnit());
        copy.setIssue(source.getIssue());
        copy.setIssueUnit(source.getIssueUnit());
        copy.setIndoor(source.isIndoor());
        copy.setOrderNo(source.getOrderNo());
        copy.setComment(source.getComment());
        copy.setRoute(source.getRoute());
        copy.setPriority(source.getPriority());
        copy.setPrn(source.isPrn());
        copy.setPrnIndication(source.getPrnIndication());
        copy.setPrescribedFrom(source.getPrescribedFrom());
        copy.setPrescribedTo(source.getPrescribedTo());
        return copy;
    }

    /**
     * Adds favourite medicines to the current encounter using a 3-tier priority
     * lookup: 1. By Weight Formula (currently under construction - returns
     * unsuccessful) 2. By Patient Weight Group (retrieves pre-programmed
     * medicine details if available) 3. By Patient Age Group (fallback when
     * weight data is unavailable)
     *
     * @param patient The patient for whom to add favourite medicines
     */
    public void addFavouriteMedicines(Patient patient) {
        if (patient == null) {
            JsfUtil.addErrorMessage("Patient not found");
            return;
        }

        if (current == null) {
            JsfUtil.addErrorMessage("Current encounter not found");
            return;
        }

        if (encounterMedicines == null) {
            encounterMedicines = new ArrayList<>();
        }

        // The medicine selected via the "Medicine" autocomplete (acMedicine). Favourite
        // lookups are scoped to this item so "Add Favourite" applies to the selected medicine.
        Item selectedMedicine = getEncounterMedicine().getPrescription() != null
                ? getEncounterMedicine().getPrescription().getItem() : null;

        if (selectedMedicine == null) {
            JsfUtil.addErrorMessage("Please select a medicine first");
            return;
        }

        List<PrescriptionTemplate> favouriteMedicines = new ArrayList<>();
        String lookupMethod = "";

        // Get patient weight from current encounter
        Double patientWeight = current.getWeight();

        // Get patient age in days
        Long patientAgeInDays = patient.getAgeInDays();

        // Method 1: By Weight Formula (currently under construction)
        // This method is not yet implemented and should return unsuccessful
        // Skip to Method 2
        // Method 2: By Patient Weight Group (if weight is available)
        if (patientWeight != null && patientWeight > 0) {
            favouriteMedicines = favouriteController.listFavouriteItems(
                    selectedMedicine,
                    PrescriptionTemplateType.FavouriteMedicine,
                    patientWeight,
                    null
            );
            if (!favouriteMedicines.isEmpty()) {
                lookupMethod = "weight group (" + patientWeight + " kg)";
            }
        }

        // Method 3: By Patient Age Group (fallback when weight is not available or no weight-based favourites found)
        if (favouriteMedicines.isEmpty() && patientAgeInDays != null && patientAgeInDays > 0) {
            favouriteMedicines = favouriteController.listFavouriteItems(
                    selectedMedicine,
                    PrescriptionTemplateType.FavouriteMedicine,
                    null,
                    patientAgeInDays
            );
            if (!favouriteMedicines.isEmpty()) {
                lookupMethod = "age group (" + (patientAgeInDays / 365) + " years)";
            }
        }

        // Method 4: No age/weight restriction — fallback when patient DOB and weight are not
        // recorded so the doctor still gets the favourite configuration.
        if (favouriteMedicines.isEmpty()) {
            favouriteMedicines = favouriteController.listFavouriteItems(
                    selectedMedicine,
                    PrescriptionTemplateType.FavouriteMedicine,
                    null,
                    null
            );
            if (!favouriteMedicines.isEmpty()) {
                lookupMethod = "medicine templates (no age/weight filter)";
            }
        }

        // Check if any favourites were found
        if (favouriteMedicines == null || favouriteMedicines.isEmpty()) {
            String message = "No favourite configuration found for " + selectedMedicine.getName();
            if (patientWeight != null && patientWeight > 0) {
                message += " at weight " + patientWeight + " kg";
            } else if (patientAgeInDays != null && patientAgeInDays > 0) {
                message += " at age " + (patientAgeInDays / 365) + " years";
            }
            JsfUtil.addWarningMessage(message);
            return;
        }

        // Add favourite medicines to encounter
        int addedCount = 0;
        for (PrescriptionTemplate template : favouriteMedicines) {
            if (template == null || template.getItem() == null) {
                continue;
            }

            try {
                // Create new prescription from template
                Prescription prescription = new Prescription();
                prescription.setItem(template.getItem());
                prescription.setDose(template.getDose());
                prescription.setDoseUnit(template.getDoseUnit());
                prescription.setFrequencyUnit(template.getFrequencyUnit());
                prescription.setDuration(template.getDuration());
                prescription.setDurationUnit(template.getDurationUnit());
                prescription.setIndoor(template.isIndoor());

                // Create ClinicalFindingValue wrapper
                ClinicalFindingValue cfv = new ClinicalFindingValue();
                cfv.setEncounter(current);
                cfv.setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
                cfv.setPrescription(prescription);

                // Persist prescription and clinical finding value
                if (prescription.getId() == null) {
                    prescriptionFacade.create(prescription);
                } else {
                    prescriptionFacade.edit(prescription);
                }

                if (cfv.getId() == null) {
                    clinicalFindingValueFacade.create(cfv);
                } else {
                    clinicalFindingValueFacade.edit(cfv);
                }

                getEncounterFindingValues().add(cfv);
                addedCount++;
            } catch (Exception e) {
                System.out.println("Error adding favourite medicine: " + e.getMessage());
            }
        }

        // Refresh encounter medicines list from DB
        encounterMedicines = fillEncounterMedicines(current);
        refreshIssuableSuggestions();

        // Update prescription document
        updateOrGeneratePrescription();

        setEncounterMedicine(null);

        // Show success message
        if (addedCount > 0) {
            JsfUtil.addSuccessMessage(addedCount + " favourite medicine(s) added from " + lookupMethod);
        }
    }

    /**
     * Adds the selected diagnosis and its associated favourite medicines to the current encounter
     */
    public void addFavouriteDiagnosis() {
        // First add the selected diagnosis (like addDx does)
        if (diagnosis == null) {
            JsfUtil.addErrorMessage("Please select a diagnosis");
            return;
        }
        if (current == null) {
            JsfUtil.addErrorMessage("Please select a visit");
            return;
        }

        // Add the diagnosis
        ClinicalFindingValue dx = new ClinicalFindingValue();
        dx.setItemValue(diagnosis);
        dx.setClinicalFindingValueType(ClinicalFindingValueType.VisitDiagnosis);
        dx.setEncounter(current);
        dx.setPerson(current.getPatient().getPerson());
        dx.setStringValue(diagnosis.getName());
        dx.setLobValue(diagnosisComments);
        clinicalFindingValueFacade.create(dx);
        getEncounterFindingValues().add(dx);  // CORRECT: Use getter method

        // Clear the diagnosis selection
        Item selectedDiagnosis = diagnosis; // Keep reference for medicine lookup
        diagnosis = null;
        diagnosisComments = "";
        encounterDiagnoses = fillEncounterDiagnoses(current);

        // Now find and add medicines for this diagnosis based on age group
        Patient patient = current.getPatient();
        if (patient == null) {
            JsfUtil.addSuccessMessage("Diagnosis added");
            return;
        }

        if (encounterMedicines == null) {
            encounterMedicines = new ArrayList<>();
        }

        List<PrescriptionTemplate> favouriteMedicines = new ArrayList<>();
        String lookupMethod = "";

        Double patientWeight = current.getWeight();
        Long patientAgeInDays = patient.getAgeInDays();

        // Step 1: Find which medicines are recommended for this diagnosis (from FavouriteDiagnosis)
        List<PrescriptionTemplate> diagnosisMedicineList = new ArrayList<>();

        // Method 1: By Patient Weight Group (if weight is available)
        if (patientWeight != null && patientWeight > 0) {
            diagnosisMedicineList = favouriteController.listFavouriteItems(
                    selectedDiagnosis,
                    PrescriptionTemplateType.FavouriteDiagnosis,
                    patientWeight,
                    null
            );
            if (diagnosisMedicineList != null && !diagnosisMedicineList.isEmpty()) {
                lookupMethod = "weight group (" + patientWeight + " kg)";
            }
        }

        // Method 2: By Patient Age Group (fallback when weight is not available or no weight-based favourites found)
        if ((diagnosisMedicineList == null || diagnosisMedicineList.isEmpty()) && patientAgeInDays != null && patientAgeInDays > 0) {
            diagnosisMedicineList = favouriteController.listFavouriteItems(
                    selectedDiagnosis,
                    PrescriptionTemplateType.FavouriteDiagnosis,
                    null,
                    patientAgeInDays
            );
            if (diagnosisMedicineList != null && !diagnosisMedicineList.isEmpty()) {
                lookupMethod = "age group (" + (patientAgeInDays / 365) + " years)";
            }
        }

        // Method 3: No age/weight restriction — used when patient weight and DOB are not
        // recorded (ageInDays == null or 0).  Returns all FavouriteDiagnosis templates for
        // this diagnosis regardless of age range so the doctor still gets suggestions.
        if (diagnosisMedicineList == null || diagnosisMedicineList.isEmpty()) {
            diagnosisMedicineList = favouriteController.listFavouriteItems(
                    selectedDiagnosis,
                    PrescriptionTemplateType.FavouriteDiagnosis,
                    null,
                    null
            );
            if (diagnosisMedicineList != null && !diagnosisMedicineList.isEmpty()) {
                lookupMethod = "diagnosis templates (no age/weight filter)";
            }
        }

        // Step 2: For each recommended medicine, get its detailed configuration from FavouriteMedicine
        if (diagnosisMedicineList != null && !diagnosisMedicineList.isEmpty()) {
            for (PrescriptionTemplate diagnosisTemplate : diagnosisMedicineList) {
                if (diagnosisTemplate == null || diagnosisTemplate.getItem() == null) {
                    continue;
                }

                List<PrescriptionTemplate> medicineConfigs = null;

                if (patientWeight != null && patientWeight > 0) {
                    medicineConfigs = favouriteController.listFavouriteItems(
                            diagnosisTemplate.getItem(),
                            PrescriptionTemplateType.FavouriteMedicine,
                            patientWeight,
                            null
                    );
                }

                if ((medicineConfigs == null || medicineConfigs.isEmpty()) && patientAgeInDays != null && patientAgeInDays > 0) {
                    medicineConfigs = favouriteController.listFavouriteItems(
                            diagnosisTemplate.getItem(),
                            PrescriptionTemplateType.FavouriteMedicine,
                            null,
                            patientAgeInDays
                    );
                }

                if (medicineConfigs == null || medicineConfigs.isEmpty()) {
                    medicineConfigs = favouriteController.listFavouriteItems(
                            diagnosisTemplate.getItem(),
                            PrescriptionTemplateType.FavouriteMedicine,
                            null,
                            null
                    );
                }

                if (medicineConfigs != null && !medicineConfigs.isEmpty()) {
                    favouriteMedicines.add(medicineConfigs.get(0));
                } else {
                    // No separate FavouriteMedicine configuration exists — fall back to the
                    // dose/frequency/duration stored on the FavouriteDiagnosis template itself.
                    favouriteMedicines.add(diagnosisTemplate);
                }
            }
        }

        // Add medicines if found
        int medicineCount = 0;
        if (favouriteMedicines != null && !favouriteMedicines.isEmpty()) {
            for (PrescriptionTemplate template : favouriteMedicines) {
                if (template == null || template.getItem() == null) {
                    continue;
                }

                ClinicalFindingValue cfv = new ClinicalFindingValue();
                cfv.setEncounter(current);
                cfv.setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);

                Prescription pres = new Prescription();
                pres.setItem(template.getItem());
                pres.setDose(template.getDose());
                pres.setDoseUnit(template.getDoseUnit());
                pres.setFrequencyUnit(template.getFrequencyUnit());
                pres.setDuration(template.getDuration());
                pres.setDurationUnit(template.getDurationUnit());
                pres.setIndoor(template.isIndoor());

                cfv.setPrescription(pres);

                try {
                    if (pres.getId() == null) {
                        prescriptionFacade.create(pres);
                    } else {
                        prescriptionFacade.edit(pres);
                    }
                    if (cfv.getId() == null) {
                        clinicalFindingValueFacade.create(cfv);
                    } else {
                        clinicalFindingValueFacade.edit(cfv);
                    }
                    getEncounterFindingValues().add(cfv);
                    medicineCount++;
                } catch (Exception e) {
                    // individual medicine failure should not abort the rest
                }
            }
            encounterMedicines = fillEncounterMedicines(current);
            refreshIssuableSuggestions();
            updateOrGeneratePrescription();
        }

        String message = "Diagnosis added";
        if (medicineCount > 0) {
            message += " with " + medicineCount + " medicine(s) from " + lookupMethod;
        }
        JsfUtil.addSuccessMessage(message);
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

    public void fillCurrentPatientLists(Patient patient) {
        encounters = fillPatientEncounters(patient, 10);

        investigations = fillPatientInvestigations(patient);
        patientClinicalFindingValues = fillCurrentPatientClinicalFindingValues(patient);
        opdBills = searchController.fillBills(BillType.OpdBill, null, null, patient, 10);
        channelBills = searchController.fillBills(BillType.Channel, null, null, patient, 10);
        patientAllergies = new ArrayList<>();
        patientDiagnoses = new ArrayList<>();
        patientProcedures = new ArrayList<>();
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
                case PatientProcedure:
                    patientProcedures.add(tcfv);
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

    /** Entries that are not saved, the document and the selected rows do not go from one visit to the next. */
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
        encounterPlanOfAction = null;
        encounterInvestigationResult = null;
        patientProcedure = null;
        referralInstitution = null;
        referralDoctor = null;
        bmiWeightData = new ArrayList<>();
        investigationChartData = new ArrayList<>();
        selectedInvestigationItem = null;
    }

    private boolean isDocumentOfOpenVisit() {
        if (isSameVisit(encounterReferral.getEncounter(), current)) {
            return true;
        }
        JsfUtil.addErrorMessage("This document belongs to another visit. Select the document again.");
        return false;
    }

    public void fillCurrentEncounterLists(PatientEncounter encounter) {
        forgetEntriesOfOtherVisit(encounter);
        encounterFindingValues = fillCurrentEncounterFindingValues(encounter, null);
        encounterMedicines = fillEncounterMedicines(encounter);
        encounterInvestigations = fillEncounterInvestigations(encounter);
        encounterProcedures = fillEncounterProcedures(encounter);
        encounterDiagnoses = fillEncounterDiagnoses(encounter);
        encounterImages = fillEncounterImages(encounter);
        encounterDiagnosticImages = fillEncounterDiadnosticImages(encounter);
        encounterDocuments = fillEncounterDocuments(encounter);
        encounterPrescreptions = fillEncounterPrescreptions(encounter);
        encounterPlanOfActions = fillPlanOfAction(encounter);
        encounterInvestigationResults = fillEncounterInvestigationResults(encounter);
        defaultOutdoorPharmacy = null;
        defaultIndoorPharmacy = null;
        pharmacyDepartments = null;
        refreshIssuableSuggestions();
    }

    /** Line-break marker used while a template value is built; see {@link #cardText}. */
    private static final String CARD_BR = "\u0001";

    /**
     * A placeholder value as safe HTML: its text is escaped (typed tags stay text),
     * then the line-break markers become {@code <br/>}.
     */
    private static String cardText(String s) {
        if (s == null) {
            return "";
        }
        return org.apache.commons.text.StringEscapeUtils.escapeHtml4(s).replace("'", "&#39;").replace(CARD_BR, "<br/>");
    }

    public String generateDocumentFromTemplate(DocumentTemplate t, PatientEncounter e) {

        if (t == null) {
            return "";
        }

        if (t.getContents() == null) {
            return "";
        }

        String input = t.getContents();
        String output = "";

        String name = e.getPatient().getPerson().getNameWithTitle();
        String age = e.getPatient().getPerson().getAgeAsString() != null ? e.getPatient().getPerson().getAgeAsString() : "";
        String sex = e.getPatient().getPerson().getSex() != null ? e.getPatient().getPerson().getSex().name() : "";
        String address = e.getPatient().getPerson().getAddress() != null ? e.getPatient().getPerson().getAddress() : "";
        String phone = e.getPatient().getPerson().getPhone() != null ? e.getPatient().getPerson().getPhone() : "";
        String nic = e.getPatient().getPerson().getNic() != null ? e.getPatient().getPerson().getNic() : "";
        String phn = e.getPatient().getPhn() != null ? e.getPatient().getPhn() : "";

        String visitDate = CommonFunctions.formatDate(e.getCreatedAt(), sessionController.getApplicationPreference().getLongDateFormat());
        String weight = CommonFunctions.formatNumber(e.getWeight(), "0.0") + " kg";
        String height = CommonFunctions.formatNumber(e.getHeight(), "0") + " cm";
        String bmi = e.getBmiFormatted();
        String bp = e.getBp() != null ? e.getBp() : "";
        String rr = e.getRespiratoryRate() != null ? e.getRespiratoryRate() + " bpm" : "";
        String comments = e.getComments();
        String pulseRate = e.getPr() != null ? e.getPr() + " bpm" : "";
        String pfr = e.getPfr() != null ? e.getPfr() + "" : "";
        String saturation = e.getSaturation() != null ? e.getSaturation() + "" : "";

        // Medical Certificate placeholders
        String medicalStartDate = "";
        String medicalEndDays = "";
        String medicalCertificateDuration = "";

        // Referral placeholders
        String referralInstitutionName = "";
        String referralDoctorName = "";

        if (e.getReferredByInstitution() != null) {
            referralInstitutionName = e.getReferredByInstitution().getName();
        }

        if (e.getReferringDoctor() != null) {
            referralDoctorName = e.getReferringDoctor().getPerson().getNameWithTitle();
        }

        // Use medical certificate dates if available, otherwise fall back to encounter dates
        Date startDate = medicalCertificateFromDate != null ? medicalCertificateFromDate : e.getFromTime();
        Date endDate = medicalCertificateToDate != null ? medicalCertificateToDate : e.getToTime();

        if (startDate != null) {
            medicalStartDate = CommonFunctions.formatDate(startDate, sessionController.getApplicationPreference().getLongDateFormat());
        }

        // Calculate medical certificate duration if both dates are available
        if (startDate != null && endDate != null) {
            long diffInMillies = endDate.getTime() - startDate.getTime();
            long diffInDays = diffInMillies / (24 * 60 * 60 * 1000) + 1; // Add 1 to include both start and end days
            medicalEndDays = String.valueOf(diffInDays);
            medicalCertificateDuration = diffInDays + " day" + (diffInDays != 1 ? "s" : "");
        }
        if (comments == null) {
            comments = "";
        }

        for (ClinicalFindingValue cf : getPatientDiagnoses()) {
            cf.getItemValue().getName();
            cf.getItemValue().getComments();
        }

        String medicinesAsString = "Rx" + CARD_BR;

        for (ClinicalFindingValue cf : getEncounterMedicines()) {
            if (cf != null && cf.getPrescription() != null) {
                String rxName = cf.getPrescription().getItem() != null ? cf.getPrescription().getItem().getName() : "";
                String dose = cf.getPrescription().getDose() != null ? String.format("%.0f", cf.getPrescription().getDose()) : "";
                String doseUnit = cf.getPrescription().getDoseUnit() != null ? cf.getPrescription().getDoseUnit().getName() : "";
                String frequencyUnit = cf.getPrescription().getFrequencyUnit() != null ? cf.getPrescription().getFrequencyUnit().getName() : "";
                String duration = cf.getPrescription().getDuration() != null ? String.format("%.0f", cf.getPrescription().getDuration()) : "";
                String durationUnit = cf.getPrescription().getDurationUnit() != null ? cf.getPrescription().getDurationUnit().getName() : "";

                medicinesAsString += rxName + " " + dose + " " + doseUnit + " " + frequencyUnit + " " + duration + " " + durationUnit + CARD_BR;
            }
        }

        String medicinesOutdoorAsString = "";
        for (ClinicalFindingValue cf : getEncounterMedicines()) {
            if (cf != null && cf.getPrescription() != null) {
                if (!cf.getPrescription().isIndoor()) {
                    String rxName = cf.getPrescription().getItem() != null ? cf.getPrescription().getItem().getName() : "";
                    String dose = cf.getPrescription().getDose() != null ? String.format("%.0f", cf.getPrescription().getDose()) : "";
                    String doseUnit = cf.getPrescription().getDoseUnit() != null ? cf.getPrescription().getDoseUnit().getName() : "";
                    String frequencyUnit = cf.getPrescription().getFrequencyUnit() != null ? cf.getPrescription().getFrequencyUnit().getName() : "";
                    String duration = cf.getPrescription().getDuration() != null ? String.format("%.0f", cf.getPrescription().getDuration()) : "";
                    String durationUnit = cf.getPrescription().getDurationUnit() != null ? cf.getPrescription().getDurationUnit().getName() : "";
                    medicinesOutdoorAsString += rxName;
                    if (!dose.trim().equals("")) {
                        medicinesOutdoorAsString += " - " + dose;
                    }
                    if (!doseUnit.trim().equals("")) {
                        medicinesOutdoorAsString += " " + doseUnit;
                    }
                    if (!frequencyUnit.trim().equals("")) {
                        medicinesOutdoorAsString += " - " + frequencyUnit;
                    }
                    if (!duration.trim().equals("")) {
                        medicinesOutdoorAsString += " - " + duration;
                    }
                    if (!durationUnit.trim().equals("")) {
                        medicinesOutdoorAsString += " " + durationUnit;
                    }
                    medicinesOutdoorAsString += CARD_BR;
                }
            }
        }

        String medicinesIndoorAsString = "";
        for (ClinicalFindingValue cf : getEncounterMedicines()) {
            if (cf != null && cf.getPrescription() != null && Boolean.TRUE.equals(cf.getPrescription().isIndoor())) {
                if (cf.getPrescription().isIndoor()) {
                    String rxName = cf.getPrescription().getItem() != null ? cf.getPrescription().getItem().getName() : "";
                    String dose = cf.getPrescription().getDose() != null ? String.format("%.0f", cf.getPrescription().getDose()) : "";
                    String doseUnit = cf.getPrescription().getDoseUnit() != null ? cf.getPrescription().getDoseUnit().getName() : "";
                    String frequencyUnit = cf.getPrescription().getFrequencyUnit() != null ? cf.getPrescription().getFrequencyUnit().getName() : "";
                    String duration = cf.getPrescription().getDuration() != null ? String.format("%.0f", cf.getPrescription().getDuration()) : "";
                    String durationUnit = cf.getPrescription().getDurationUnit() != null ? cf.getPrescription().getDurationUnit().getName() : "";
                    medicinesIndoorAsString += rxName;
                    if (!dose.trim().equals("")) {
                        medicinesIndoorAsString += " - " + dose;
                    }
                    if (!doseUnit.trim().equals("")) {
                        medicinesIndoorAsString += " " + doseUnit;
                    }
                    if (!frequencyUnit.trim().equals("")) {
                        medicinesIndoorAsString += " - " + frequencyUnit;
                    }
                    if (!duration.trim().equals("")) {
                        medicinesIndoorAsString += " - " + duration;
                    }
                    if (!durationUnit.trim().equals("")) {
                        medicinesIndoorAsString += " " + durationUnit;
                    }
                    medicinesIndoorAsString += CARD_BR;
                }
            }
        }

        String ixAsString = "";
        for (ClinicalFindingValue ix : getEncounterInvestigations()) {
            ixAsString += ix.getItemValue().getName();
            if (!ix.getLobValue().trim().equals("")) {
                ixAsString += " - " + ix.getLobValue();
            }
            ixAsString += CARD_BR;
        }
        String ixSameLine = "";

        List<ClinicalFindingValue> encounterInvestigations = getEncounterInvestigations();
        int totalInvestigations = encounterInvestigations.size();
        for (int i = 0; i < totalInvestigations; i++) {
            ClinicalFindingValue ix = encounterInvestigations.get(i);
            ixSameLine += ix.getItemValue().getName();
            if (i < totalInvestigations - 1) {
                ixSameLine += " / ";
            }
        }

        String bpPrSameLine = "";
        bpPrSameLine += (e.getBp() != null ? "BP - " + e.getBp() + "\u00A0\u00A0\u00A0\u00A0\u00A0" : "BP - \u00A0\u00A0\u00A0\u00A0\u00A0");
        bpPrSameLine += (e.getPr() != null ? "PR - " + e.getPr() : "PR - ");

        String visitDx = "";
        for (ClinicalFindingValue ix : getEncounterDiagnoses()) {
            visitDx += ix.getItemValue().getName();
            if (!ix.getLobValue().trim().equals("")) {
                visitDx += " - " + ix.getLobValue();
            }
            visitDx += CARD_BR;
        }

        String paAsString = "";
        for (ClinicalFindingValue pa : getEncounterPlanOfActions()) {
            paAsString += pa.getItemValue().getName() + CARD_BR;
        }

        String allergiesAsString = "";
        for (ClinicalFindingValue cf : getPatientAllergies()) {
            if (cf != null) {
                String allergyName = cf.getAllergyTypeAndName();
                String details = cf.getAllergyRemark();
                allergiesAsString += allergyName + (details == null || details.isEmpty() ? "" : " - " + details) + CARD_BR;
            }
        }

        String routineMedicinesAsString = "";
        for (ClinicalFindingValue rx : getPatientMedicines()) {
            if (rx != null && rx.getPrescription() != null) {
                String medicineName = rx.getPrescription().getItem() != null ? rx.getPrescription().getItem().getName() : "";
                String dose = rx.getPrescription().getDose() != null ? String.valueOf(rx.getPrescription().getDose()) : "";
                String doseUnit = rx.getPrescription().getDoseUnit() != null ? rx.getPrescription().getDoseUnit().getName() : "";
                String frequencyUnit = rx.getPrescription().getFrequencyUnit() != null ? rx.getPrescription().getFrequencyUnit().getName() : "";
                String duration = rx.getPrescription().getDuration() != null ? String.valueOf(rx.getPrescription().getDuration()) : "";
                String durationUnit = rx.getPrescription().getDurationUnit() != null ? rx.getPrescription().getDurationUnit().getName() : "";

                routineMedicinesAsString += medicineName + " " + dose + " " + doseUnit;
                if (!frequencyUnit.trim().equals("")) {
                    routineMedicinesAsString += " - " + frequencyUnit;
                }
                if (!duration.trim().equals("")) {
                    routineMedicinesAsString += " - " + duration;
                }
                if (!durationUnit.trim().equals("")) {
                    routineMedicinesAsString += " - " + durationUnit;
                }
                routineMedicinesAsString += CARD_BR;
            }
        }

        String diagnosesAsString = "";
        for (ClinicalFindingValue dx : getPatientDiagnoses()) {
            if (dx != null) {
                String diagnosisName = dx.getItemValue() != null && dx.getItemValue().getName() != null ? dx.getItemValue().getName() : "";
                String details = dx.getStringValue() != null ? dx.getStringValue() : "";

                diagnosesAsString += diagnosisName + (details.isEmpty() ? "" : " - " + details) + CARD_BR;
            }
        }

        output = input.replace("{patient_name}", cardText(name))
                .replace("{patient_age}", cardText(age))
                .replace("{comments}", cardText(comments))
                .replace("{sex}", cardText(sex))
                .replace("{address}", cardText(address))
                .replace("{phone}", cardText(phone))
                .replace("{medicines}", cardText(medicinesAsString))
                .replace("{outdoor}", cardText(medicinesOutdoorAsString))
                .replace("{indoor}", cardText(medicinesIndoorAsString))
                .replace("{ix}", cardText(ixAsString))
                .replace("{visit-dx}", cardText(visitDx))
                .replace("{ix-same-line}", cardText(ixSameLine))
                .replace("{bp-pr-sameLine}", cardText(bpPrSameLine))
                .replace("{rr}", cardText(rr))
                .replace("{pa}", cardText(paAsString))
                .replace("{past-dx}", cardText(diagnosesAsString))
                .replace("{routine-medicines}", cardText(routineMedicinesAsString))
                .replace("{allergies}", cardText(allergiesAsString))
                .replace("{visit-date}", cardText(visitDate))
                .replace("{height}", cardText(height))
                .replace("{weight}", cardText(weight))
                .replace("{bmi}", cardText(bmi))
                .replace("{bp}", cardText(bp))
                .replace("{pr}", cardText(pulseRate))
                .replace("{pfr}", cardText(pfr))
                .replace("{sat}", cardText(saturation))
                .replace("{patient_phn_number}", cardText(phn))
                .replace("{patient_nic}", cardText(nic))
                .replace("{medical_start_date}", cardText(medicalStartDate))
                .replace("{medical_end_days}", cardText(medicalEndDays))
                .replace("{medical_certificate_duration}", cardText(medicalCertificateDuration))
                .replace("{referral_institution}", cardText(referralInstitutionName))
                .replace("{referral_doctor}", cardText(referralDoctorName))
                .replace("{referring_doctor}", cardText(referralDoctorName));
        // Shown unescaped: substituted patient values must not become live markup
        return com.divudi.core.util.CardHtmlSanitizer.sanitizeForStorage(output);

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
                cfv.setClinicalFindingValueType(ClinicalFindingValueType.VisitPrescription);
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
        Map<String, Object> before = allergyAuditMap(getRemovingClinicalFindingValue());
        getRemovingClinicalFindingValue().setRetired(true);
        clinicalFindingValueFacade.edit(getRemovingClinicalFindingValue());
        auditService.logAudit(before, allergyAuditMap(getRemovingClinicalFindingValue()), sessionController.getLoggedUser(),
                "ClinicalFindingValue", "Patient Allergy Removed", getRemovingClinicalFindingValue().getId());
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

    public void removePatientProcedure() {
        if (getRemovingClinicalFindingValue() == null) {
            JsfUtil.addErrorMessage("Select Procedure");
            return;
        }
        getRemovingClinicalFindingValue().setRetired(true);
        clinicalFindingValueFacade.edit(getRemovingClinicalFindingValue());
        getPatientProcedures().remove(getRemovingClinicalFindingValue());
        setRemovingClinicalFindingValue(null);
    }

    /** Snapshot of a patient allergy for audit events, as on the inpatient pages. */
    private Map<String, Object> allergyAuditMap(ClinicalFindingValue pa) {
        Map<String, Object> m = new HashMap<>();
        if (pa == null) {
            return m;
        }
        m.put("allergyType", pa.getAllergyTypeLabel());
        m.put("allergy", pa.getAllergyName());
        m.put("value", pa.getAllergyRemark());
        m.put("retired", pa.isRetired());
        if (pa.getPatient() != null) {
            m.put("patientId", pa.getPatient().getId());
        }
        return m;
    }

    public void addPatientAllergy() {
        String allergyError = getPatientAllergy().validateAllergyInputs();
        if (allergyError != null) {
            JsfUtil.addErrorMessage(allergyError);
            return;
        }
        getPatientAllergy().applyAllergyInputs();
        getPatientAllergy().setPatient(patient);
        clinicalFindingValueFacade.createAndFlush(getPatientAllergy());
        auditService.logAudit(null, allergyAuditMap(getPatientAllergy()), sessionController.getLoggedUser(),
                "ClinicalFindingValue", "Patient Allergy Added", getPatientAllergy().getId());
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

    public void addPatientProcedure() {
        if (getPatientProcedure().getItemValue() == null) {
            JsfUtil.addErrorMessage("Select Surgery");
            return;
        }
        getPatientProcedure().setPatient(patient);
        getPatientProcedure().setClinicalFindingValueType(ClinicalFindingValueType.PatientProcedure);
        clinicalFindingValueFacade.create(getPatientProcedure());
        getPatientProcedures().add(getPatientProcedure());
        setPatientProcedure(null);
        JsfUtil.addSuccessMessage("Added");
    }

    public void addPatientMedicine() {
        if (getPatientMedicine().getPrescription().getItem() == null) {
            JsfUtil.addErrorMessage("Select Medicine");
            return;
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
        if (getEncounterMedicine().getPrescription().getItem() == null) {
            JsfUtil.addErrorMessage("Select Medicine");
            return;
        }
        getEncounterMedicine().setEncounter(current);
        getEncounterMedicine().setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
        if (getEncounterMedicine().getPrescription().getId() == null) {
            prescriptionFacade.create(getEncounterMedicine().getPrescription());
        } else {
            prescriptionFacade.edit(getEncounterMedicine().getPrescription());
        }
        if (getEncounterMedicine().getId() == null) {
            clinicalFindingValueFacade.create(getEncounterMedicine());
        } else {
            clinicalFindingValueFacade.edit(getEncounterMedicine());
        }

        getEncounterFindingValues().add(getEncounterMedicine());

        encounterMedicines = fillEncounterMedicines(current);
        refreshIssuableSuggestions();

        updateOrGeneratePrescription();
        setEncounterMedicine(null);

        JsfUtil.addSuccessMessage("Added");
    }

    public void refreshPrescription() {
        updateOrGeneratePrescription();
    }

    void updateOrGeneratePrescription() {
        if (userDocumentTemplates == null) {
            return;
        }
        if (encounterPrescreption != null) {
            encounterPrescreption.setLobValue(generateDocumentFromTemplate(encounterPrescreption.getDocumentTemplate(), current));
            if (encounterPrescreption.getClinicalFindingValueType() == null) {
                encounterPrescreption.setClinicalFindingValueType(ClinicalFindingValueType.VisitPrescription);
            }
            if (encounterPrescreption.getId() == null) {
                clinicalFindingValueFacade.create(encounterPrescreption);
            } else {
                clinicalFindingValueFacade.edit(encounterPrescreption);
            }
            return;
        } else {
            DocumentTemplate prescTemplate = null;
            for (DocumentTemplate dt : userDocumentTemplates) {
                if (dt.isDefaultTemplate() && dt.getType() == DocumentTemplateType.Prescription) {
                    prescTemplate = dt;
                    break;
                }
            }
            if (prescTemplate != null) {
                encounterPrescreption = new ClinicalFindingValue();
                encounterPrescreption.setClinicalFindingValueType(ClinicalFindingValueType.VisitPrescription);
                encounterPrescreption.setDocumentTemplate(prescTemplate);
                encounterPrescreption.setEncounter(current);
                encounterPrescreption.setLobValue(generateDocumentFromTemplate(prescTemplate, current));
                encounterPrescreption.setPatient(current.getPatient());
                encounterPrescreption.setPerson(current.getPatient().getPerson());
                encounterPrescreption.setStringValue(prescTemplate.getName());
                clinicalFindingValueFacade.create(encounterPrescreption);
                getEncounterPrescreptions().add(encounterPrescreption);
            }
        }

        for (DocumentTemplate dt : userDocumentTemplates) {
            if (dt.isAutoGenerate()) {
                for (ClinicalFindingValue cfv : getEncounterPrescreptions()) {
                    if (cfv.getDocumentTemplate().equals(dt)) {
                        cfv.setLobValue(generateDocumentFromTemplate(dt, current));
                        cfv.setStringValue(dt.getName());
                    }
                }
            }
        }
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
        removingCfv.setRetired(true);
        clinicalFindingValueFacade.edit(removingCfv);

        saveSelected();

        getEncounterFindingValues().remove(removingCfv);
        fillCurrentEncounterLists(current);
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

    public void removeEncounterInvestigationResult() {
        removeCfv();
        encounterInvestigations = fillEncounterInvestigationResults(current);
    }

    public void removeEncounterMedicine() {
        removeCfv();
        encounterMedicines = fillEncounterMedicines(current);
        refreshIssuableSuggestions();
        updateOrGeneratePrescription();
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

    public void generateBloodPressureChart() {
        System.out.println("=== Blood Pressure Chart Generation Started ===");

        bloodPressureChartModel = new LineChartModel();
        ChartData data = new ChartData();

        if (current == null) {
            return;
        }

        if (current.getPatient() == null) {
            return;
        }

        System.out.println("Patient: " + current.getPatient().getPerson().getNameWithTitle());
        System.out.println("Patient ID: " + current.getPatient().getId());

        // Direct JPQL query to get blood pressure data
        Map<String, Object> params = new HashMap<>();
        params.put("patient", current.getPatient());

        String jpql = "SELECT e.encounterDate, e.sbp, e.dbp FROM PatientEncounter e "
                + "WHERE e.patient = :patient "
                + "AND (e.sbp IS NOT NULL OR e.dbp IS NOT NULL) "
                + "ORDER BY e.encounterDate ASC";

        System.out.println("JPQL Query: " + jpql);
        System.out.println("Query Parameters: " + params);

        List<Object[]> bpData = ejbFacade.findObjectArrayByJpql(jpql, params, null);

        System.out.println("Query executed. Number of results: " + (bpData != null ? bpData.size() : "null"));

        // Create SBP dataset
        LineChartDataSet sbpDataSet = new LineChartDataSet();
        sbpDataSet.setLabel("Systolic BP (mmHg)");
        sbpDataSet.setBorderColor("rgb(255, 99, 132)");
        sbpDataSet.setBackgroundColor("rgba(255, 99, 132, 0.2)");
        sbpDataSet.setFill(false);
        sbpDataSet.setTension(0.1);

        // Create DBP dataset
        LineChartDataSet dbpDataSet = new LineChartDataSet();
        dbpDataSet.setLabel("Diastolic BP (mmHg)");
        dbpDataSet.setBorderColor("rgb(54, 162, 235)");
        dbpDataSet.setBackgroundColor("rgba(54, 162, 235, 0.2)");
        dbpDataSet.setFill(false);
        dbpDataSet.setTension(0.1);

        // Prepare data lists
        List<Object> sbpValues = new ArrayList<>();
        List<Object> dbpValues = new ArrayList<>();
        List<String> dateLabels = new ArrayList<>();

        SimpleDateFormat format = new SimpleDateFormat(configOptionApplicationController.getShortTextValueByKey("short date format", "dd MM yy"));
        // Process query results
        // Process query results
        // Process query results
        int recordCount = 0;
        for (Object[] row : bpData) {
            recordCount++;
            Date encounterDate = (Date) row[0];
            Long sbp = (Long) row[1];
            Long dbp = (Long) row[2];

            // Add date label
            if (encounterDate != null) {
                dateLabels.add(format.format(encounterDate));
            } else {
                dateLabels.add("N/A");
            }

            // Add BP values (null values will be handled by Chart.js as gaps)
            sbpValues.add(sbp);
            dbpValues.add(dbp);
        }

        // Only create chart if we have data
        if (!bpData.isEmpty()) {
            System.out.println("Creating chart with data...");

            // Set data to datasets
            sbpDataSet.setData(sbpValues);
            dbpDataSet.setData(dbpValues);

            // Add datasets to chart data
            data.addChartDataSet(sbpDataSet);
            data.addChartDataSet(dbpDataSet);
            data.setLabels(dateLabels);

            // Set chart options
            LineChartOptions options = new LineChartOptions();
            options.setMaintainAspectRatio(false);

            Title title = new Title();
            title.setDisplay(true);
            title.setText("Blood Pressure Trends - " + current.getPatient().getPerson().getNameWithTitle());
            options.setTitle(title);

            // Set chart data and options
            bloodPressureChartModel.setData(data);
            bloodPressureChartModel.setOptions(options);

            System.out.println("Chart created successfully!");
        } else {
        }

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
        // Before any write: the patient may have been merged after it was selected (#26640).
        String retiredRefusal = retiredPatientRefusal(current.getPatient());
        if (retiredRefusal != null) {
            JsfUtil.addErrorMessage(retiredRefusal);
            return;
        }
        getPersonFacade().edit(current.getPatient().getPerson());
        getPatientFacade().edit(current.getPatient());
    }

    /**
     * Returns null when the patient may be written. Returns the message to show when the
     * patient is retired (merged away) in the database, or when the check failed (#26640).
     * A new patient (no id) is never refused.
     */
    String retiredPatientRefusal(Patient p) {
        try {
            if (getPatientFacade().isRetiredInDatabase(p == null ? null : p.getId())) {
                return PatientFacade.RETIRED_PATIENT_MESSAGE;
            }
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.WARNING, "Patient retired check failed", e);
            return PatientFacade.PATIENT_CHECK_FAILED_MESSAGE;
        }
        return null;
    }

    public void refreshIssuableSuggestions() {
        issuableSuggestions = new ArrayList<>();
        Department outdoorPharmacy = resolveDefaultOutdoorPharmacy();
        Department indoorPharmacy = resolveDefaultIndoorPharmacy();
        if (outdoorPharmacy == null && indoorPharmacy == null) {
            return;
        }
        if (encounterMedicines == null || encounterMedicines.isEmpty()) {
            return;
        }
        for (ClinicalFindingValue cfv : encounterMedicines) {
            if (cfv == null || cfv.getPrescription() == null || cfv.getPrescription().getItem() == null) {
                continue;
            }
            Prescription rx = cfv.getPrescription();
            boolean indoor = rx.isIndoor();
            Department pharmacy = indoor ? indoorPharmacy : outdoorPharmacy;
            if (pharmacy == null) {
                continue;
            }
            Item prescribedItem = rx.getItem();
            List<Amp> amps = pharmacyBean.resolveAmps(prescribedItem);
            if (amps == null || amps.isEmpty()) {
                continue;
            }
            for (Amp amp : amps) {
                IssuableMedicineSuggestion suggestion = new IssuableMedicineSuggestion();
                suggestion.setAmp(amp);
                suggestion.setSourceCfv(cfv);
                suggestion.setIssueUnit(amp.getIssueUnit());
                double qty = pharmacyBean.calculateIssueQuantity(rx, amp);
                suggestion.setCalculatedIssueQty(qty);
                double stock = pharmacyBean.getItemStockQty(amp, pharmacy);
                suggestion.setAvailableStock(stock);
                suggestion.setInStock(stock > 0);
                boolean sameDf = false;
                if (prescribedItem.getDosageForm() != null && amp.getDosageForm() != null) {
                    sameDf = prescribedItem.getDosageForm().equals(amp.getDosageForm());
                }
                suggestion.setSameDosageForm(sameDf);
                String display = amp.getName();
                if (prescribedItem.getName() != null) {
                    display = prescribedItem.getName() + " → " + amp.getName();
                }
                suggestion.setDisplayText(display);
                suggestion.setSelected(false);
                issuableSuggestions.add(suggestion);
            }
        }
        // Sort: same dosage form first, then in-stock first
        issuableSuggestions.sort((a, b) -> {
            if (a.isSameDosageForm() != b.isSameDosageForm()) {
                return a.isSameDosageForm() ? -1 : 1;
            }
            if (a.isInStock() != b.isInStock()) {
                return a.isInStock() ? -1 : 1;
            }
            return Double.compare(b.getAvailableStock(), a.getAvailableStock());
        });
        // Auto-select the best (first in-stock, same dosage form) per source CFV
        java.util.Set<Long> selectedCfvIds = new java.util.HashSet<>();
        for (IssuableMedicineSuggestion s : issuableSuggestions) {
            if (s.getSourceCfv() != null && s.getSourceCfv().getId() != null) {
                Long cfvId = s.getSourceCfv().getId();
                if (!selectedCfvIds.contains(cfvId) && s.isInStock() && s.isSameDosageForm()) {
                    s.setSelected(true);
                    selectedCfvIds.add(cfvId);
                }
            }
        }
    }

    private Department resolvePharmacyFromConfig(String configKey) {
        Department currentDept = sessionController.getDepartment();
        if (currentDept == null) {
            return null;
        }
        ConfigOption option = configOptionController
                .getOptionValueByKeyForDepartment(configKey, currentDept);
        if (option != null && option.getOptionValue() != null && !option.getOptionValue().trim().isEmpty()) {
            try {
                Long deptId = Long.parseLong(option.getOptionValue().trim());
                return departmentFacade.find(deptId);
            } catch (NumberFormatException e) {
                // Invalid config value
            }
        }
        return null;
    }

    public Department resolveDefaultOutdoorPharmacy() {
        if (defaultOutdoorPharmacy == null) {
            defaultOutdoorPharmacy = resolvePharmacyFromConfig("Default Outdoor Pharmacy Department");
        }
        return defaultOutdoorPharmacy;
    }

    public Department resolveDefaultIndoorPharmacy() {
        if (defaultIndoorPharmacy == null) {
            defaultIndoorPharmacy = resolvePharmacyFromConfig("Default Indoor Pharmacy Department");
        }
        return defaultIndoorPharmacy;
    }

    public void saveDefaultOutdoorPharmacy() {
        savePharmacyConfig("Default Outdoor Pharmacy Department", defaultOutdoorPharmacy);
        issuableSuggestions = null;
        refreshIssuableSuggestions();
        JsfUtil.addSuccessMessage("Default outdoor pharmacy saved");
        debugIssuableSuggestions();
    }

    public void saveDefaultIndoorPharmacy() {
        savePharmacyConfig("Default Indoor Pharmacy Department", defaultIndoorPharmacy);
        issuableSuggestions = null;
        refreshIssuableSuggestions();
        JsfUtil.addSuccessMessage("Default indoor pharmacy saved");
        debugIssuableSuggestions();
    }

    private void debugIssuableSuggestions() {
        if (encounterMedicines == null || encounterMedicines.isEmpty()) {
            JsfUtil.addWarningMessage("Debug: No encounter medicines found");
            return;
        }
        for (ClinicalFindingValue cfv : encounterMedicines) {
            if (cfv == null || cfv.getPrescription() == null || cfv.getPrescription().getItem() == null) {
                JsfUtil.addWarningMessage("Debug: CFV with null prescription/item");
                continue;
            }
            Prescription rx = cfv.getPrescription();
            Item item = rx.getItem();
            List<Amp> amps = pharmacyBean.resolveAmps(item);
            JsfUtil.addWarningMessage("Debug: " + item.getName() + " (" + item.getClass().getSimpleName()
                    + ") indoor=" + rx.isIndoor() + " → " + (amps != null ? amps.size() : 0) + " AMPs");
        }
        JsfUtil.addWarningMessage("Debug: issuableSuggestions size=" + (issuableSuggestions != null ? issuableSuggestions.size() : "null"));
    }

    private void savePharmacyConfig(String configKey, Department dept) {
        Department currentDept = sessionController.getDepartment();
        if (currentDept == null) {
            return;
        }
        ConfigOption option = configOptionController
                .getOptionValueByKeyForDepartment(configKey, currentDept);
        if (option == null) {
            option = new ConfigOption();
            option.setOptionKey(configKey);
            option.setScope(OptionScope.DEPARTMENT);
            option.setDepartment(currentDept);
            option.setValueType(OptionValueType.LONG);
            option.setCreatedAt(new java.util.Date());
            option.setCreater(sessionController.getLoggedUser());
        }
        option.setOptionValue(dept != null ? String.valueOf(dept.getId()) : "");
        if (option.getId() == null) {
            configOptionFacade.create(option);
        } else {
            configOptionFacade.edit(option);
        }
    }

    public List<Department> getPharmacyDepartments() {
        if (pharmacyDepartments == null) {
            pharmacyDepartments = departmentController.getInstitutionDepatrments(
                    sessionController.getInstitution(), DepartmentType.Pharmacy);
        }
        return pharmacyDepartments;
    }

    public List<IssuableMedicineSuggestion> getIssuableSuggestions() {
        return issuableSuggestions;
    }

    public void setIssuableSuggestions(List<IssuableMedicineSuggestion> issuableSuggestions) {
        this.issuableSuggestions = issuableSuggestions;
    }

    public Department getDefaultOutdoorPharmacy() {
        if (defaultOutdoorPharmacy == null) {
            resolveDefaultOutdoorPharmacy();
        }
        return defaultOutdoorPharmacy;
    }

    public void setDefaultOutdoorPharmacy(Department defaultOutdoorPharmacy) {
        this.defaultOutdoorPharmacy = defaultOutdoorPharmacy;
    }

    public Department getDefaultIndoorPharmacy() {
        if (defaultIndoorPharmacy == null) {
            resolveDefaultIndoorPharmacy();
        }
        return defaultIndoorPharmacy;
    }

    public void setDefaultIndoorPharmacy(Department defaultIndoorPharmacy) {
        this.defaultIndoorPharmacy = defaultIndoorPharmacy;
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

    public PatientEncounterController() {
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
        if (!isSameVisit(this.current, current)) {
            // A test or a note of one patient must not go to another patient.
            encounterInvestigationResult = null;
        }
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
        setCurrent(null);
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

    public Institution getReferralInstitution() {
        return referralInstitution;
    }

    public void setReferralInstitution(Institution referralInstitution) {
        this.referralInstitution = referralInstitution;
    }

    public Staff getReferralDoctor() {
        return referralDoctor;
    }

    public void setReferralDoctor(Staff referralDoctor) {
        this.referralDoctor = referralDoctor;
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

    public void setPatientFacade(PatientFacade patientFacade) {
        this.patientFacade = patientFacade;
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
        clearPatientJourneyTimeline();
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

    public ClinicalFindingValue getEncounterMedicine() {
        if (encounterMedicine == null) {
            encounterMedicine = new ClinicalFindingValue();
            encounterMedicine.setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
            Prescription p = new Prescription();
            encounterMedicine.setPrescription(p);
        }
        return encounterMedicine;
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

    private List<ClinicalFindingValue> fillEncounterInvestigationResults(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitInvestigationResult);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    private List<ClinicalFindingValue> fillEncounterProcedures(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.VisitProcedure);
        return loadCurrentEncounterFindingValues(encounter, clinicalFindingValueTypes);
    }

    public List<ClinicalFindingValue> fillEncounterDiagnoses(PatientEncounter encounter) {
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
        if (encounterFindingValues == null) {
            encounterFindingValues = fillEncounterFindingValues(encounter);
        }
        if (encounterFindingValues == null) {
            encounterFindingValues = new ArrayList<>();
        }
        return findPrescriptions(encounterFindingValues);
    }

    static List<ClinicalFindingValue> findPrescriptions(List<ClinicalFindingValue> entries) {
        List<ClinicalFindingValue> vs = new ArrayList<>();
        for (ClinicalFindingValue v : entries) {
            if (v == null) {
                continue;
            }
            if (v.getClinicalFindingValueType() == ClinicalFindingValueType.VisitPrescription) {
                vs.add(v);
                continue;
            }
            // Legacy prescriptions were persisted with a null or VisitDocument type;
            // recognise them through their document template type instead.
            boolean legacyType = v.getClinicalFindingValueType() == null
                    || v.getClinicalFindingValueType() == ClinicalFindingValueType.VisitDocument;
            if (legacyType && v.getDocumentTemplate() != null
                    && v.getDocumentTemplate().getType() == DocumentTemplateType.Prescription) {
                vs.add(v);
            }
        }
        return vs;
    }

    private List<ClinicalFindingValue> fillPlanOfAction(PatientEncounter encounter) {
        List<ClinicalFindingValueType> clinicalFindingValueTypes = new ArrayList<>();
        clinicalFindingValueTypes.add(ClinicalFindingValueType.PlanOfAction);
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

    public String getEncounterReferralContentForDisplay() {
        if (encounterReferral == null || encounterReferral.getLobValue() == null) {
            return "";
        }
        // Old wholly-escaped documents are decoded once; markup documents keep escaped text as text
        return com.divudi.core.util.CardHtmlSanitizer.sanitize(
                com.divudi.core.util.CardHtmlSanitizer.decodeLegacy(encounterReferral.getLobValue()));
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

    public ClinicalFindingValue getEncounterPlanOfAction() {
        if (encounterPlanOfAction == null) {
            encounterPlanOfAction = new ClinicalFindingValue();
            encounterPlanOfAction.setEncounter(current);
            encounterPlanOfAction.setClinicalFindingValueType(ClinicalFindingValueType.PlanOfAction);
            if (current != null) {
                encounterPlanOfAction.setPatient(current.getPatient());
            }
            if (current.getPatient() != null) {
                encounterPlanOfAction.setPerson(current.getPatient().getPerson());
            }
        }
        return encounterPlanOfAction;
    }

    public void setEncounterPlanOfAction(ClinicalFindingValue encounterPlanOfAction) {
        this.encounterPlanOfAction = encounterPlanOfAction;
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
        if (userDocumentTemplates == null) {
            userDocumentTemplates = documentTemplateController.fillAllItems(sessionController.getLoggedUser());
        }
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

    public Date getMedicalCertificateFromDate() {
        return medicalCertificateFromDate;
    }

    public void setMedicalCertificateFromDate(Date medicalCertificateFromDate) {
        this.medicalCertificateFromDate = medicalCertificateFromDate;
    }

    public Date getMedicalCertificateToDate() {
        return medicalCertificateToDate;
    }

    public void setMedicalCertificateToDate(Date medicalCertificateToDate) {
        this.medicalCertificateToDate = medicalCertificateToDate;
    }

    public void refreshUserDocumentTemplates() {
        userDocumentTemplates = null; // Clear cached templates
        userDocumentTemplates = documentTemplateController.fillAllItems(sessionController.getLoggedUser());
        JsfUtil.addSuccessMessage("Document templates refreshed successfully");
    }

    public boolean isSelectedTemplateMedicalCertificate() {
        if (selectedDocumentTemplate == null || selectedDocumentTemplate.getType() == null) {
            return false;
        }
        return selectedDocumentTemplate.getType() == DocumentTemplateType.MedicalCertificate;
    }

    public boolean isSelectedTemplateReferral() {
        if (selectedDocumentTemplate == null || selectedDocumentTemplate.getType() == null) {
            return false;
        }
        return selectedDocumentTemplate.getType() == DocumentTemplateType.Referral;
    }

    public boolean hasDefaultPrescriptionTemplate() {
        if (userDocumentTemplates == null) {
            return false;
        }
        for (DocumentTemplate dt : userDocumentTemplates) {
            if (dt.isDefaultTemplate() && dt.getType() == DocumentTemplateType.Prescription) {
                return true;
            }
        }
        return false;
    }

    public String getPrescriptionWarningMessage() {
        if (!hasDefaultPrescriptionTemplate()) {
            return "No default prescription template is configured. Please set up a default prescription template in EMR Settings.";
        }
        return null;
    }

    public ClinicalFindingValue getEncounterInvestigationResult() {
        getCurrent();
        rememberVisitOfPage();
        if (isPageOfAnotherVisit()) {
            // Do not put the values of an old browser tab into the entry of the open visit.
            return new ClinicalFindingValue();
        }
        if (encounterInvestigationResult == null) {
            encounterInvestigationResult = new ClinicalFindingValue();
            encounterInvestigationResult.setEncounter(current);
            encounterInvestigationResult.setClinicalFindingValueType(ClinicalFindingValueType.VisitInvestigationResult);
            if (current != null) {
                encounterInvestigationResult.setPatient(current.getPatient());
            }
            if (current.getPatient() != null) {
                encounterInvestigationResult.setPerson(current.getPatient().getPerson());
            }
        }
        if (getCurrentBillItem().getItem() == null) {
            getCurrentBillItem().setItem(encounterInvestigationResult.getItemValue());
        }
        return encounterInvestigationResult;
    }

    public void setEncounterInvestigationResult(ClinicalFindingValue encounterInvestigationResult) {
        this.encounterInvestigationResult = encounterInvestigationResult;
    }

    public List<ClinicalFindingValue> getEncounterInvestigationResults() {
        return encounterInvestigationResults;
    }

    public void setEncounterInvestigationResults(List<ClinicalFindingValue> encounterInvestigationResults) {
        this.encounterInvestigationResults = encounterInvestigationResults;
    }

    public PatientInvestigation getCurrentPtIx() {
        return currentPtIx;
    }

    public void setCurrentPtIx(PatientInvestigation currentPtIx) {
        if (currentPtIx == null) {
            if (currentPatientReport != null) {
                currentPtIx = currentPatientReport.getPatientInvestigation();
            }

        }
        this.currentPtIx = currentPtIx;
    }

    public PatientReport getCurrentPatientReport() {
        return currentPatientReport;
    }

    public void setCurrentPatientReport(PatientReport currentPatientReport) {
        this.currentPatientReport = currentPatientReport;
    }

    public CommonReportItemController getCommonReportItemController() {
        return commonReportItemController;
    }

    public void setCommonReportItemController(CommonReportItemController commonReportItemController) {
        this.commonReportItemController = commonReportItemController;
    }

    public PatientReportController getPatientReportController() {
        return patientReportController;
    }

    public void setPatientReportController(PatientReportController patientReportController) {
        this.patientReportController = patientReportController;
    }

    public Investigation getCurrentReportInvestigation() {
        return currentReportInvestigation;
    }

    public void setCurrentReportInvestigation(Investigation currentReportInvestigation) {
        this.currentReportInvestigation = currentReportInvestigation;
    }

    public ClinicalFindingValue getCurrentEIResult() {
        if (currentEIResult == null) {
            currentEIResult = getEncounterInvestigationResult();
        }
        return currentEIResult;
    }

    public void setCurrentEIResult(ClinicalFindingValue currentEIResult) {
        this.currentEIResult = currentEIResult;
    }

    public List<ClinicalFindingValue> fillPastPatientDiagnosisHistory(PatientEncounter encounter) {
        List<ClinicalFindingValue> vs;
        Map<String, Object> m = new HashMap<>();
        m.put("p", encounter);
        m.put("ret", false);
        m.put("ts", ClinicalFindingValueType.VisitDiagnosis);
        String sql;
        sql = "Select e "
                + " from ClinicalFindingValue e "
                + " where e.encounter = :p "
                + " and e.retired = :ret "
                + " and e.clinicalFindingValueType = :ts ";

        sql += " order by e.orderNo";
        vs = clinicalFindingValueFacade.findByJpql(sql, m);
        if (vs == null) {
            vs = new ArrayList<>();
        }

        return vs;
    }

    public List<ClinicalFindingValue> fillPastPatientPlanOfActionHistory(PatientEncounter encounter) {
        List<ClinicalFindingValue> vs;
        Map<String, Object> m = new HashMap<>();
        m.put("p", encounter);
        m.put("ret", false);
        m.put("ts", ClinicalFindingValueType.PlanOfAction);
        String sql;
        sql = "Select e "
                + " from ClinicalFindingValue e "
                + " where e.encounter = :p "
                + " and e.retired = :ret "
                + " and e.clinicalFindingValueType = :ts ";

        sql += " order by e.orderNo";
        vs = clinicalFindingValueFacade.findByJpql(sql, m);
        if (vs == null) {
            vs = new ArrayList<>();
        }

        return vs;
    }

    public List<ClinicalFindingValue> fillPastPatientInvestigationsHistory(PatientEncounter encounter) {
        List<ClinicalFindingValue> vs;
        Map<String, Object> m = new HashMap<>();
        m.put("p", encounter);
        m.put("ret", false);
        m.put("ts", ClinicalFindingValueType.VisitInvestigation);
        String sql;
        sql = "Select e "
                + " from ClinicalFindingValue e "
                + " where e.encounter = :p "
                + " and e.retired = :ret "
                + " and e.clinicalFindingValueType = :ts ";

        sql += " order by e.orderNo";
        vs = clinicalFindingValueFacade.findByJpql(sql, m);
        if (vs == null) {
            vs = new ArrayList<>();
        }

        return vs;
    }

    public List<ClinicalFindingValue> fillPastPatientMedicineHistory(PatientEncounter encounter) {
        Map<String, Object> m = new HashMap<>();
        m.put("p", encounter);
        m.put("ret", false);
        m.put("ts", ClinicalFindingValueType.VisitMedicine);
        String sql;
        sql = "Select e "
                + " from ClinicalFindingValue e "
                + " where e.encounter = :p "
                + " and e.retired = :ret "
                + " and e.clinicalFindingValueType = :ts ";

        sql += " order by e.orderNo";

        pastPatientMedicineHistory = clinicalFindingValueFacade.findByJpql(sql, m);
        if (pastPatientMedicineHistory == null) {
            pastPatientMedicineHistory = new ArrayList<>();
        }
        return pastPatientMedicineHistory;
    }

    public void fillMedicinesFromPastVisitHistory() {
        for (ClinicalFindingValue cli : pastPatientMedicineHistory) {
            if (encounterMedicines == null) {
                encounterMedicines = new ArrayList<>();
            }
            cli.setEncounter(current);
            cli.setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
            if (cli.getPrescription().getId() == null) {
                prescriptionFacade.create(cli.getPrescription());
            } else {
                prescriptionFacade.edit(cli.getPrescription());
            }
            if (cli.getId() == null) {
                clinicalFindingValueFacade.create(cli);
            } else {
                clinicalFindingValueFacade.edit(cli);
            }
            getEncounterFindingValues().add(cli);
            encounterMedicines.add(cli);
        }

        updateOrGeneratePrescription();

    }

    public List<ClinicalFindingValue> getPastPatientMedicineHistory() {
        return pastPatientMedicineHistory;
    }

    public void setPastPatientMedicineHistory(List<ClinicalFindingValue> pastPatientMedicineHistory) {
        this.pastPatientMedicineHistory = pastPatientMedicineHistory;

    }

    public void fillMedicinesFromPastVisitHistory(ClinicalFindingValue cli) {
        if (encounterMedicines == null) {
            encounterMedicines = new ArrayList<>();
        }
        cli.setEncounter(current);
        cli.setClinicalFindingValueType(ClinicalFindingValueType.VisitMedicine);
        if (cli.getPrescription().getId() == null) {
            prescriptionFacade.create(cli.getPrescription());
        } else {
            prescriptionFacade.edit(cli.getPrescription());
        }
        if (cli.getId() == null) {
            clinicalFindingValueFacade.create(cli);
        } else {
            clinicalFindingValueFacade.edit(cli);
        }
        getEncounterFindingValues().add(cli);
        encounterMedicines.add(cli);

        updateOrGeneratePrescription();

    }

    public BillItem getCurrentBillItem() {
        if (currentBillItem == null) {
            currentBillItem = new BillItem();
            currentBillItem.setQty(1.0);
        }

        return currentBillItem;
    }

    public void setCurrentBillItem(BillItem currentBillItem) {
        this.currentBillItem = currentBillItem;
    }

    public Bill getBill() {
        if (bill == null) {
            bill = new Bill();
            Bill b = new Bill();

            bill.setBilledBill(b);
        }
        return bill;
    }

    public void setBill(Bill bill) {
        this.bill = bill;
    }

    public List<PatientInvestigation> getPatientInvestigations() {
        if (patientInvestigations == null) {
            patientInvestigations = new ArrayList<>();
        }
        return patientInvestigations;
    }

    public void setPatientInvestigations(List<PatientInvestigation> patientInvestigations) {
        this.patientInvestigations = patientInvestigations;
    }

    public ClinicalFindingValue getPatientProcedure() {
        if (patientProcedure == null) {
            patientProcedure = new ClinicalFindingValue();
            patientProcedure.setClinicalFindingValueType(ClinicalFindingValueType.PatientProcedure);
        }
        return patientProcedure;
    }

    public void setPatientProcedure(ClinicalFindingValue patientProcedure) {
        this.patientProcedure = patientProcedure;
    }

    public List<ClinicalFindingValue> getPatientProcedures() {
        if (patientProcedures == null) {
            patientProcedures = new ArrayList<>();
        }
        return patientProcedures;
    }

    public void setPatientProcedures(List<ClinicalFindingValue> patientProcedures) {
        this.patientProcedures = patientProcedures;
    }

    public List<Object[]> getBloodPressureData() {
        if (current == null || current.getPatient() == null) {
            return new ArrayList<>();
        }

        Map<String, Object> params = new HashMap<>();
        params.put("patient", current.getPatient());

        String jpql = "SELECT e.encounterDate, e.sbp, e.dbp FROM PatientEncounter e "
                + "WHERE e.patient = :patient "
                + "AND (e.sbp IS NOT NULL OR e.dbp IS NOT NULL) "
                + "ORDER BY e.encounterDate ASC";

        return ejbFacade.findObjectArrayByJpql(jpql, params, null);
    }

    // BMI and Weight chart data and methods
    private List<Object[]> bmiWeightData = new ArrayList<>();

    public void generateBmiWeightChart() {
        if (current == null || current.getPatient() == null) {
            return;
        }

        Map<String, Object> params = new HashMap<>();
        params.put("patient", current.getPatient());

        String jpql = "SELECT e.encounterDate, e.weight, e.bmi FROM PatientEncounter e "
                + "WHERE e.patient = :patient "
                + "AND (e.weight IS NOT NULL OR e.bmi IS NOT NULL) "
                + "ORDER BY e.encounterDate ASC";

        bmiWeightData = ejbFacade.findObjectArrayByJpql(jpql, params, null);
    }

    public List<Object[]> getBmiWeightData() {
        return bmiWeightData;
    }

    // Investigation chart data and methods
    private List<Object[]> investigationChartData = new ArrayList<>();
    private InvestigationItem selectedInvestigationItem;

    public void generateInvestigationChart() {
        if (current == null || current.getPatient() == null || selectedInvestigationItem == null) {
            investigationChartData = new ArrayList<>();
            return;
        }

        // High-performance DTO query using selected InvestigationItem
        Map<String, Object> params = new HashMap<>();
        params.put("pt", current.getPatient().getId());
        params.put("invItem", selectedInvestigationItem.getId());

        String jpql = "SELECT priv.doubleValue, priv.strValue, priv.patientReport.approveAt "
                + "FROM PatientReportItemValue priv "
                + "WHERE priv.patient.id = :pt "
                + "AND priv.investigationItem.id = :invItem "
                + "AND priv.patientReport.approveAt IS NOT NULL "
                + "AND (priv.doubleValue IS NOT NULL OR priv.strValue IS NOT NULL) "
                + "ORDER BY priv.patientReport.approveAt ASC";

        try {
            List<Object[]> rawData = ejbFacade.findObjectArrayByJpql(jpql, params, null);
            investigationChartData = new ArrayList<>();

            for (Object[] row : rawData) {
                try {
                    Double doubleVal = (Double) row[0];
                    String strVal = (String) row[1];
                    Date approveDate = (Date) row[2];

                    // Get numeric value with fallback logic
                    Double finalValue = null;
                    if (doubleVal != null) {
                        finalValue = doubleVal;
                    } else if (strVal != null && !strVal.trim().isEmpty()) {
                        try {
                            finalValue = Double.valueOf(strVal.trim());
                        } catch (NumberFormatException e) {
                            continue; // Skip non-numeric string values
                        }
                    }

                    // Add to chart data if value and date are available
                    if (finalValue != null && approveDate != null) {
                        Object[] chartRecord = {approveDate, finalValue};
                        investigationChartData.add(chartRecord);
                    }
                } catch (Exception e) {
                    // Skip problematic records
                    continue;
                }
            }
        } catch (Exception e) {
            investigationChartData = new ArrayList<>();
        }
    }

    public List<Object[]> getInvestigationChartData() {
        return investigationChartData;
    }

    // Getter and setter for selected investigation item
    public InvestigationItem getSelectedInvestigationItem() {
        return selectedInvestigationItem;
    }

    public void setSelectedInvestigationItem(InvestigationItem selectedInvestigationItem) {
        this.selectedInvestigationItem = selectedInvestigationItem;
    }

    // Patient Journey Timeline data
    private Long patientJourneyTimelinePatientId;
    private Date patientRegistrationDate;
    private List<Object[]> opdVisitEvents = new ArrayList<>();
    private List<Object[]> admissionStartEvents = new ArrayList<>();
    private List<Object[]> admissionEndEvents = new ArrayList<>();
    private List<Object[]> labEvents = new ArrayList<>();
    private List<Object[]> surgeryEvents = new ArrayList<>();

    private void clearPatientJourneyTimeline() {
        patientJourneyTimelinePatientId = null;
        patientRegistrationDate = null;
        opdVisitEvents = new ArrayList<>();
        admissionStartEvents = new ArrayList<>();
        admissionEndEvents = new ArrayList<>();
        labEvents = new ArrayList<>();
        surgeryEvents = new ArrayList<>();
    }

    public void generatePatientJourneyTimeline() {
        clearPatientJourneyTimeline();

        if (patient == null) {
            return;
        }

        patientJourneyTimelinePatientId = patient.getId();
        patientRegistrationDate = patient.getCreatedAt();

        Map<String, Object> patientOnlyParams = new HashMap<>();
        patientOnlyParams.put("patient", patient);

        Map<String, Object> opdParams = new HashMap<>(patientOnlyParams);
        opdParams.put("patientEncounterType", PatientEncounterType.OpdVisit);
        String opdJpql = "SELECT e.encounterDate, e.id FROM PatientEncounter e "
                + "WHERE e.patient = :patient AND e.patientEncounterType = :patientEncounterType "
                + "AND e.retired = false AND e.encounterDate IS NOT NULL ORDER BY e.encounterDate ASC";
        List<Object[]> opd = ejbFacade.findObjectArrayByJpql(opdJpql, opdParams, null);
        if (opd != null) {
            opdVisitEvents = opd;
        }

        String admJpql = "SELECT a.dateOfAdmission, a.timeOfAdmission, a.fromTime, "
                + "a.dateOfDischarge, a.timeOfDischarge, a.toTime, a.bhtNo "
                + "FROM Admission a "
                + "WHERE a.patient = :patient AND a.retired = false "
                + "ORDER BY coalesce(a.dateOfAdmission, a.timeOfAdmission, a.fromTime) ASC";
        List<Object[]> admissions = ejbFacade.findObjectArrayByJpql(admJpql, patientOnlyParams, null);
        if (admissions != null) {
            for (Object[] row : admissions) {
                Date startDate = firstNonNullDate((Date) row[0], (Date) row[1], (Date) row[2]);
                Date endDate   = firstNonNullDate((Date) row[3], (Date) row[4], (Date) row[5]);
                String bhtNo   = (String) row[6];
                if (startDate != null) {
                    admissionStartEvents.add(new Object[]{startDate, bhtNo});
                }
                if (endDate != null) {
                    admissionEndEvents.add(new Object[]{endDate, bhtNo});
                }
            }
        }

        String labJpql = "SELECT pi.sampledAt, pi.orderedAt, pi.createdAt, pi.id "
                + "FROM PatientInvestigation pi WHERE pi.patient = :patient AND pi.retired = false "
                + "AND (pi.cancelled = false OR pi.cancelled IS NULL) "
                + "ORDER BY coalesce(pi.sampledAt, pi.orderedAt, pi.createdAt) ASC";
        List<Object[]> labs = ejbFacade.findObjectArrayByJpql(labJpql, patientOnlyParams, null);
        if (labs != null) {
            for (Object[] row : labs) {
                Date labDate = firstNonNullDate((Date) row[0], (Date) row[1], (Date) row[2]);
                if (labDate != null) {
                    labEvents.add(new Object[]{labDate, row[3]});
                }
            }
        }

        Map<String, Object> surgeryParams = new HashMap<>(patientOnlyParams);
        surgeryParams.put("billType", BillType.SurgeryBill);
        String surgJpql = "SELECT b.createdAt, b.billDate, b.id FROM Bill b "
                + "WHERE b.patient = :patient AND b.billType = :billType "
                + "AND b.retired = false AND b.cancelled = false "
                + "ORDER BY coalesce(b.createdAt, b.billDate) ASC";
        List<Object[]> surgs = ejbFacade.findObjectArrayByJpql(surgJpql, surgeryParams, null);
        if (surgs != null) {
            for (Object[] row : surgs) {
                Date surgeryDate = firstNonNullDate((Date) row[0], (Date) row[1]);
                if (surgeryDate != null) {
                    surgeryEvents.add(new Object[]{surgeryDate, row[2]});
                }
            }
        }

        // Registration must be the earliest point on the timeline: clamp to the
        // earliest dated event across all categories when createdAt is missing/later.
        Date earliestEvent = minDate(
                earliestEventDate(opdVisitEvents),
                earliestEventDate(admissionStartEvents),
                earliestEventDate(admissionEndEvents),
                earliestEventDate(labEvents),
                earliestEventDate(surgeryEvents));
        if (earliestEvent != null && (patientRegistrationDate == null || earliestEvent.before(patientRegistrationDate))) {
            patientRegistrationDate = earliestEvent;
        }
    }

    private static Date earliestEventDate(List<Object[]> events) {
        if (events == null || events.isEmpty() || events.get(0)[0] == null) {
            return null;
        }
        return (Date) events.get(0)[0];
    }

    private static Date minDate(Date... dates) {
        Date min = null;
        if (dates == null) {
            return null;
        }
        for (Date d : dates) {
            if (d != null && (min == null || d.before(min))) {
                min = d;
            }
        }
        return min;
    }

    private static Date firstNonNullDate(Date... dates) {
        if (dates == null) {
            return null;
        }
        for (Date d : dates) {
            if (d != null) {
                return d;
            }
        }
        return null;
    }

    public boolean isPatientJourneyTimelineReadyForCurrentPatient() {
        return patient != null && patient.getId() != null
                && patient.getId().equals(patientJourneyTimelinePatientId)
                && patientRegistrationDate != null;
    }

    public Date getPatientRegistrationDate() {
        return patientRegistrationDate;
    }

    public List<Object[]> getOpdVisitEvents() {
        return opdVisitEvents;
    }

    public List<Object[]> getAdmissionStartEvents() {
        return admissionStartEvents;
    }

    public List<Object[]> getAdmissionEndEvents() {
        return admissionEndEvents;
    }

    public List<Object[]> getLabEvents() {
        return labEvents;
    }

    public List<Object[]> getSurgeryEvents() {
        return surgeryEvents;
    }

    // Autocomplete for all InvestigationItems (not patient-specific)
    public List<InvestigationItem> completeInvestigationItems(String query) {
        if (query == null || query.trim().length() < 2) {
            return new ArrayList<>();
        }

        Map<String, Object> params = new HashMap<>();
        params.put("query", "%" + query.trim().toUpperCase() + "%");

        // Select only Value, Calculation for ixitvts
        List<InvestigationItemType> ixitvts = new ArrayList<>();
        ixitvts.add(InvestigationItemType.Value);
        ixitvts.add(InvestigationItemType.Calculation);
        params.put("ixitvts", ixitvts);

        String jpql = "SELECT i "
                + "FROM InvestigationItem i "
                + "WHERE i.retired = false "
                + "AND UPPER(i.name) LIKE :query "
                + "AND i.ixItemType IN :ixitvts "
                + "AND i.item IS NOT NULL "
                + "ORDER BY i.name";

        try {
            List<InvestigationItem> results = investigationItemFacade.findByJpql(jpql, params);

            if (results != null && results.size() > 20) {
                return results.subList(0, 20);
            }

            return results != null ? results : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    @FacesConverter(forClass = PatientEncounter.class)
    public static class PatientEncounterConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.length() == 0) {
                return null;
            }
            PatientEncounterController controller = (PatientEncounterController) facesContext.getApplication().getELResolver().
                    getValue(facesContext.getELContext(), null, "patientEncounterController");
            return controller.getFacade().find(getKey(value));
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
            if (object instanceof PatientEncounter) {
                PatientEncounter o = (PatientEncounter) object;
                return getStringKey(o.getId());
            } else {
                throw new IllegalArgumentException("object " + object + " is of type "
                        + object.getClass().getName() + "; expected type: " + PatientEncounterController.class.getName());
            }
        }
    }

    public LineChartModel getBloodPressureChartModel() {
        return bloodPressureChartModel;
    }

    public void setBloodPressureChartModel(LineChartModel bloodPressureChartModel) {
        this.bloodPressureChartModel = bloodPressureChartModel;
    }

}

enum ClinicalField {

    History,
    Examination,
    Investigations,
    Treatments,
    Management,
}
