package com.divudi.bean.lab;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.ReportTimerController;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.LoginPage;
import com.divudi.core.data.reports.CommonReports;
import com.divudi.core.data.PatientReportLight;
import com.divudi.core.data.ReportType;
import com.divudi.core.data.dto.PatientInvestigationDTO;
import com.divudi.core.data.dto.SampleDTO;
import com.divudi.core.data.lab.BillBarcode;
import com.divudi.core.data.lab.ListingEntity;
import com.divudi.core.data.lab.PatientInvestigationStatus;
import com.divudi.core.data.lab.PatientInvestigationWrapper;
import com.divudi.core.data.lab.PatientSampleWrapper;
import com.divudi.core.data.lab.Priority;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Route;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.Upload;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientSample;
import com.divudi.core.entity.lab.PatientSampleComponant;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PatientReportFacade;
import com.divudi.core.facade.PatientSampleComponantFacade;
import com.divudi.core.facade.PatientSampleFacade;
import com.divudi.core.facade.UploadFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import javax.enterprise.context.SessionScoped;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;

/**
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Named
@SessionScoped
public class LaboratoryManagementController implements Serializable {

    private static final long serialVersionUID = 1L;

    public LaboratoryManagementController() {
        activeIndex = 1;
        listingEntity = ListingEntity.BILLS; // Set default view
    }

    // <editor-fold defaultstate="collapsed" desc="EJBs">
    @EJB
    private BillFacade billFacade;
    @EJB
    private PatientSampleFacade patientSampleFacade;
    @EJB
    private PatientInvestigationFacade patientInvestigationFacade;
    @EJB
    private PatientSampleComponantFacade patientSampleComponantFacade;
    @EJB
    PatientReportFacade patientReportFacade;
    @EJB
    UploadFacade uploadFacade;
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Controllers">
    @Inject
    PatientReportController patientReportController;
    @Inject
    PatientReportUploadController patientReportUploadController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    SessionController sessionController;
    @Inject
    PatientInvestigationController patientInvestigationController;
    @Inject
    ReportTimerController reportTimerController;
    @Inject
    LaboratoryDoctorDashboardController laboratoryDoctorDashboardController;
    @Inject
    LaboratoryCommonController laboratoryCommonController;
    @Inject
    LabTestHistoryController labTestHistoryController;
    @Inject
    com.divudi.bean.common.WebUserController webUserController;
    @EJB
    private com.divudi.service.LabSampleLockService labSampleLockService;
    private String sampleCollectionCancelReason;
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Variables">
    private ListingEntity listingEntity;

    private int activeIndex = 0;
    private Date fromDate;
    private Date toDate;
    private String patientName;
    private String type;
    private Staff referringDoctor;
    private PatientInvestigationStatus patientInvestigationStatus;
    private Route route;
    private Institution collectionCenter;
    private Institution orderedInstitution;
    private Department orderedDepartment;
    private Institution performingInstitution;
    private Department performingDepartment;
    private String billNo;
    private String bhtNo;
    private List<PatientInvestigationStatus> availableStatus;
    private boolean selectAll = false;
    private String sampleId;
    private String sampleRejectionComment;
    private List<PatientSample> patientSamples;
    private List<PatientSample> selectedPatientSamples;
    private Staff sampleTransportedToLabByStaff;
    private List<BillBarcode> billBarcodes;
    private List<BillBarcode> selectedBillBarcodes;
    private Bill currentBill;
    private boolean printIndividualBarcodes;
    private List<Bill> bills = null;
    private List<PatientInvestigation> items;
    private String investigationName;
    private String filteringStatus;
    private String comment;
    private Department sampleSendingDepartment;
    private Department sampleReceiveFromDepartment;
    private List<PatientInvestigation> tempSelectedItems;
    private List<PatientInvestigation> selectedItems;

    private List<PatientInvestigationDTO> tempSelectedDTOItems;
    private List<PatientInvestigationDTO> selectedDTOItems;

    private Priority priority;

    private Staff reportHandoverStaff;

    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Navigation Method">
    public String navigateToLaboratoryManagementDashboard() {
        activeIndex = 1;
        listingEntity = ListingEntity.BILLS;
        if (configOptionApplicationController.getBooleanValueByKey("Only bills that have been sent to the Log department should be displayed.", false)) {
            performingInstitution = sessionController.getInstitution();
            performingDepartment = sessionController.getDepartment();
        }
        patientInvestigationStatus = PatientInvestigationStatus.ORDERED;
        return "/lab/laboratory_management_dashboard?faces-redirect=true";
    }

    public void navigateToLaboratoryBills() {
        activeIndex = 1;
        listingEntity = ListingEntity.BILLS;
        if (configOptionApplicationController.getBooleanValueByKey("Only bills that have been sent to the Log department should be displayed.", false)) {
            performingInstitution = sessionController.getInstitution();
            performingDepartment = sessionController.getDepartment();
        }
        patientInvestigationStatus = PatientInvestigationStatus.ORDERED;
    }

    public void navigateToInvestigation() {
        activeIndex = 2;
        listingEntity = ListingEntity.PATIENT_INVESTIGATIONS;
        performingInstitution = null;
        performingDepartment = null;
        patientInvestigationStatus = null;
    }

    public void navigateToWorkSheet() {
        activeIndex = 6;
        listingEntity = ListingEntity.WORK_SHEET;
        performingInstitution = null;
        performingDepartment = null;
        patientInvestigationStatus = null;
    }

    public void navigateToSamples() {
        activeIndex = 3;
        performingInstitution = null;
        performingDepartment = null;
        patientInvestigationStatus = null;
        selectAll = false;
        listingEntity = ListingEntity.PATIENT_SAMPLES;
    }

    public void navigateToReport() {
        activeIndex = 4;
        listingEntity = ListingEntity.PATIENT_REPORTS;
        performingInstitution = null;
        performingDepartment = null;
        patientInvestigationStatus = null;
    }

    public void navigateToReportPrint() {
        activeIndex = 5;
        listingEntity = ListingEntity.REPORT_PRINT;
        performingInstitution = null;
        performingDepartment = null;
        patientInvestigationStatus = null;
    }

    public String navigateToOtherPatientReport(Bill bill) {
        activeIndex = 4;
        if (sessionController.getLoggedUser().getLoginPage() == null) {
            if (configOptionApplicationController.getBooleanValueByKey("The system uses the Laboratory Dashboard as its default interface", false)) {
                listingEntity = ListingEntity.PATIENT_REPORTS;
                return "/lab/laboratory_management_dashboard?faces-redirect=true";
            } else {
                patientInvestigationController.setListingEntity(ListingEntity.PATIENT_REPORTS);
                return "/lab/generate_barcode_p?faces-redirect=true";
            }
        } else if (sessionController.getLoggedUser().getLoginPage() != null && sessionController.getLoggedUser().getLoginPage() == LoginPage.LABORATORY_DOCTER_DASHBOARD) {
            laboratoryDoctorDashboardController.setListingEntity(ListingEntity.PATIENT_REPORTS);
            return "/lab/laboratory_doctor_dashboard?faces-redirect=true";
        } else {
            if (configOptionApplicationController.getBooleanValueByKey("The system uses the Laboratory Dashboard as its default interface", false)) {
                listingEntity = ListingEntity.PATIENT_REPORTS;
                navigateToPatientReportsFromSelectedBill(bill);
                return "/lab/laboratory_management_dashboard?faces-redirect=true";
            } else {
                patientInvestigationController.setListingEntity(ListingEntity.PATIENT_REPORTS);
                return "/lab/generate_barcode_p?faces-redirect=true";
            }
        }
    }

    public String navigateToOtherPatientInvestigations(Bill bill) {
        activeIndex = 4;
        if (sessionController.getLoggedUser().getLoginPage() == null) {
            if (configOptionApplicationController.getBooleanValueByKey("The system uses the Laboratory Dashboard as its default interface", false)) {
                listingEntity = ListingEntity.PATIENT_INVESTIGATIONS;
                return "/lab/laboratory_management_dashboard?faces-redirect=true";
            } else {
                patientInvestigationController.setListingEntity(ListingEntity.PATIENT_INVESTIGATIONS);
                return "/lab/generate_barcode_p?faces-redirect=true";
            }
        } else if (sessionController.getLoggedUser().getLoginPage() != null && sessionController.getLoggedUser().getLoginPage() == LoginPage.LABORATORY_DOCTER_DASHBOARD) {
            laboratoryDoctorDashboardController.setListingEntity(ListingEntity.PATIENT_REPORTS);
            return "/lab/laboratory_doctor_dashboard?faces-redirect=true";
        } else {
            if (configOptionApplicationController.getBooleanValueByKey("The system uses the Laboratory Dashboard as its default interface", false)) {
                listingEntity = ListingEntity.PATIENT_INVESTIGATIONS;
                navigateToInvestigationsFromSelectedBill(bill);
                return "/lab/laboratory_management_dashboard?faces-redirect=true";
            } else {
                patientInvestigationController.setListingEntity(ListingEntity.PATIENT_INVESTIGATIONS);
                return "/lab/generate_barcode_p?faces-redirect=true";
            }
        }
    }

    private boolean canOpenAnyReportForEditing() {
        return webUserController.hasPrivilege("LabDataentry")
                || webUserController.hasPrivilege("LabAutherizing");
    }

    private boolean canOpenReportForEditing(PatientReport report) {
        if (canOpenAnyReportForEditing()) {
            return true;
        }
        if (!webUserController.hasPrivilege("LabApproveBypassSampleTests")) {
            return false;
        }
        return report != null
                && report.getPatientInvestigation() != null
                && report.getPatientInvestigation().getInvestigation() != null
                && report.getPatientInvestigation().getInvestigation().isBypassSampleWorkflow();
    }

    public String navigateToEditReport(Long patientReportID) {
        if (!canOpenAnyReportForEditing() && !webUserController.hasPrivilege("LabApproveBypassSampleTests")) {
            JsfUtil.addErrorMessage("You do not have the privilege to open this report");
            return null;
        }
        if (patientReportID == null) {
            JsfUtil.addErrorMessage("No Select Patient Report");
            return null;
        }
        PatientReport currentPatientReport = patientReportFacade.find(patientReportID);
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("Report not found");
            return null;
        }
        if (!canOpenReportForEditing(currentPatientReport)) {
            JsfUtil.addErrorMessage("You do not have the privilege to open this report");
            return null;
        }
        reportHandoverStaff = null;
        if (null == currentPatientReport.getReportType()) {
            patientReportController.setCurrentPatientReport(currentPatientReport);
            addViewReportHistory(currentPatientReport.getId());
            if (currentPatientReport.getPatientInvestigation().getInvestigation().isBypassSampleWorkflow()) {
                return "/lab/patient_report_without_sample_sending_process?faces-redirect=true";
            } else {
                return patientReportController.patientReportPageFor(currentPatientReport) + "?faces-redirect=true";
            }
        } else {
            switch (currentPatientReport.getReportType()) {
                case GENARATE:
                case INTERFACE:
                    patientReportController.setCurrentPatientReport(currentPatientReport);
                    patientReportController.fillReportFormats(currentPatientReport);
                    addViewReportHistory(currentPatientReport.getId());
                    if (currentPatientReport.getPatientInvestigation().getInvestigation().isBypassSampleWorkflow()) {
                        return "/lab/patient_report_without_sample_sending_process?faces-redirect=true";
                    } else {
                        return patientReportController.patientReportPageFor(currentPatientReport) + "?faces-redirect=true";
                    }
                case UPLOAD:

                    Upload u = patientReportController.loadUpload(currentPatientReport);

                    if (u != null) {
                        patientReportUploadController.setReportUpload(u);
                    } else {
                        patientReportUploadController.setReportUpload(null);
                    }

                    patientReportUploadController.setPatientInvestigation(currentPatientReport.getPatientInvestigation());
                    return "/lab/upload_patient_report?faces-redirect=true";
                default:
                    return "";
            }
        }
    }

    public String navigateToPrintReport(Long patientReportID) {
        if (patientReportID == null) {
            JsfUtil.addErrorMessage("No Select Patient Report");
            return "";
        }

        PatientReport currentPatientReport = patientReportFacade.find(patientReportID);

        if (currentPatientReport.getReportType() == null) {
            patientReportController.setCurrentPatientReport(currentPatientReport);
            addViewReportHistory(currentPatientReport.getId());
            return "/lab/patient_report_print?faces-redirect=true";
        } else {
            switch (currentPatientReport.getReportType()) {
                case GENARATE:
                case INTERFACE:
                    patientReportController.setCurrentPatientReport(currentPatientReport);
                    addViewReportHistory(currentPatientReport.getId());
                    return "/lab/patient_report_print?faces-redirect=true";
                case UPLOAD:
                    Upload currentReportUpload = patientReportController.loadUpload(currentPatientReport);
                    patientReportUploadController.setReportUpload(currentReportUpload);
                    return "/lab/upload_patient_report_print?faces-redirect=true";
                default:
                    return "";
            }
        }
    }

    public String navigateToPrintReportfromPrintPanel(Long patientReportID) {
        if (patientReportID == null) {
            JsfUtil.addErrorMessage("No Select Patient Report");
            return "";
        }

        PatientReport currentPatientReport = patientReportFacade.find(patientReportID);
        reportHandoverStaff = null;

        if (currentPatientReport.getReportType() == null) {
            patientReportController.setCurrentPatientReport(currentPatientReport);
            addViewReportHistory(currentPatientReport.getId());
            return "/lab/report_print?faces-redirect=true";
        } else {
            switch (currentPatientReport.getReportType()) {
                case GENARATE:
                case INTERFACE:
                    addViewReportHistory(currentPatientReport.getId());
                    patientReportController.setCurrentPatientReport(currentPatientReport);
                    return "/lab/report_print?faces-redirect=true";
                case UPLOAD:
                    Upload currentReportUpload = patientReportController.loadUpload(currentPatientReport);
                    patientReportUploadController.setReportUpload(currentReportUpload);
                    return "/lab/upload_patient_report_print?faces-redirect=true";
                default:
                    return "";
            }
        }
    }

    public String navigateToLaboratoryAdministration() {
        return "/admin/lims/index?faces-redirect=true";
    }

    public String navigateToBackDashBoardFromWorkSheet() {
        items = new ArrayList<>();
        activeIndex = 6;
        listingEntity = ListingEntity.WORK_SHEET;
        selectedItems = new ArrayList<>();
        tempSelectedItems = new ArrayList<>();
        return "/lab/laboratory_management_dashboard?faces-redirect=true";
    }

    public String navigateToPrintWorkSheetFromSelectedBill(Bill bill) {
        tempSelectedDTOItems = new ArrayList<>();
        navigateToDTOInvestigationsFromSelectedBill(bill);
        return "/lab/print_worksheet?faces-redirect=true";
    }

    public void processWorkSheet() {
        selectedItems = new ArrayList<>();
        for (PatientInvestigationDTO dto : tempSelectedDTOItems) {
            PatientInvestigation pi = patientInvestigationFacade.findWithoutCache(dto.getInvestigationId());
            if (pi == null) {
                JsfUtil.addErrorMessage("Error in PatientInvestigation");
                return;
            } else {
                selectedItems.add(pi);
            }
        }
    }

    public void navigateToInvestigationsFromSelectedBill(Bill bill) {
        items = new ArrayList<>();
        listingEntity = ListingEntity.PATIENT_INVESTIGATIONS;
        String jpql;
        Map<String, Object> params = new HashMap<>();

        jpql = "SELECT i "
                + " FROM PatientInvestigation i "
                + " WHERE i.retired = :ret "
                + " and i.billItem.bill =:bill"
                + " ORDER BY i.id DESC";

        params.put("ret", false);
        params.put("bill", bill);

        items = patientInvestigationFacade.findByJpqlWithoutCache(jpql, params);
    }

    public void navigateToDTOInvestigationsFromSelectedBill(Bill bill) {
        investigationDTO = new ArrayList<>();
        listingEntity = ListingEntity.PATIENT_INVESTIGATIONS;
        String jpql;
        Map<String, Object> params = new HashMap<>();

        jpql = "SELECT new com.divudi.core.data.dto.PatientInvestigationDTO( "
                + " COALESCE(i.id, 0), "
                + " COALESCE(i.billItem.item.name, ''), "
                + " i.billItem.priority, "
                + " COALESCE(i.billItem.bill.deptId, ''), "
                + " i.billItem.bill.createdAt, "
                + " COALESCE(i.billItem.bill.patient.id, 0 ), "
                + " i.billItem.bill.patient.person.title,"
                + " COALESCE(i.billItem.bill.patient.person.name, ''), "
                + " i.billItem.bill.patient.person.dob, "
                + " COALESCE(i.billItem.bill.patient.person.sex, ''), "
                + " COALESCE(i.billItem.bill.patient.person.mobile, ''), "
                + " COALESCE(i.billItem.bill.ipOpOrCc, ''), "
                + " i.status, "
                + " i.billItem.bill.cancelled, "
                + " i.billItem.refunded, "
                + " i.sampleAccepted, "
                + " COALESCE(i.billItem.bill.institution.name, ''), "
                + " COALESCE(i.billItem.bill.department.name, '') "
                + " )"
                + " FROM PatientInvestigation i "
                + " WHERE i.retired = :ret "
                + " and i.billItem.bill =:bill"
                + " ORDER BY i.id DESC";

        params.put("ret", false);
        params.put("bill", bill);

        investigationDTO = (List<PatientInvestigationDTO>) patientInvestigationFacade.findLightsByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP);
    }

    public void navigateToPatientReportsFromSelectedInvestigation(PatientInvestigation patientInvestigation) {
        items = new ArrayList<>();
        if (patientInvestigation == null || patientInvestigation.getId() == null) {
            return;
        }
        PatientInvestigation pi = patientInvestigationFacade.find(patientInvestigation.getId());
        items.add(pi);
        listingEntity = ListingEntity.REPORT_PRINT;

    }

    public void navigateToPatientReportsFromSelectedInvestigation(Long patientInvestigationId) {
        if (patientInvestigationId == null) {
            JsfUtil.addErrorMessage("Error in PatientInvestigation ID");
            return;
        }
        PatientInvestigation pi = patientInvestigationFacade.findWithoutCache(patientInvestigationId);

        navigateToPatientReportsFromSelectedInvestigation(pi);
        listingEntity = ListingEntity.REPORT_PRINT;

    }

    public void navigateToPatientReportsFromSelectedInvestigation(PatientInvestigationDTO dto) {
        if (dto == null) {
            JsfUtil.addErrorMessage("Error in PatientInvestigation ID");
            return;
        }
        investigationDTO = new ArrayList<>();
        investigationDTO.add(dto);

        listingEntity = ListingEntity.REPORT_PRINT;

    }

    public void navigateToPatientReportsFromSelectedBill(Bill bill) {
        items = new ArrayList<>();
        listingEntity = ListingEntity.PATIENT_REPORTS;
        String jpql;
        Map<String, Object> params = new HashMap<>();

        jpql = "SELECT i "
                + " FROM PatientInvestigation i "
                + " WHERE i.retired =:ret "
                + " and i.billItem.bill =:bill"
                + " ORDER BY i.id DESC";

        params.put("ret", false);
        params.put("bill", bill);

        items = patientInvestigationFacade.findByJpql(jpql, params);
    }

    public void navigateToPatientReportsFromSelectedPatientInvestigation(PatientInvestigation patientInvestigation) {
        items = new ArrayList<>();
        listingEntity = ListingEntity.PATIENT_REPORTS;

        items.add(patientInvestigation);
    }

    @Deprecated
    public void navigateToPatientReportsPrintFromSelectedBill(Bill bill) {
        items = new ArrayList<>();
        listingEntity = ListingEntity.REPORT_PRINT;
        String jpql;
        Map<String, Object> params = new HashMap<>();

        jpql = "SELECT i "
                + " FROM PatientInvestigation i "
                + " WHERE i.retired =:ret "
                + " and i.billItem.bill =:bill"
                + " ORDER BY i.id DESC";

        params.put("ret", false);
        params.put("bill", bill);

        items = patientInvestigationFacade.findByJpql(jpql, params);
    }

    public void navigateToPatientReportsPrintDTOFromSelectedBill(Bill bill) {
        investigationDTO = new ArrayList<>();
        listingEntity = ListingEntity.REPORT_PRINT;
        String jpql;
        Map<String, Object> params = new HashMap<>();

        jpql = "SELECT new com.divudi.core.data.dto.PatientInvestigationDTO( "
                + " COALESCE(i.id, 0), "
                + " COALESCE(i.billItem.item.name, ''), "
                + " i.billItem.priority, "
                + " COALESCE(i.billItem.bill.deptId, ''), "
                + " i.billItem.bill.createdAt, "
                + " COALESCE(i.billItem.bill.patient.id, 0 ), "
                + " i.billItem.bill.patient.person.title,"
                + " COALESCE(i.billItem.bill.patient.person.name, ''), "
                + " i.billItem.bill.patient.person.dob, "
                + " COALESCE(i.billItem.bill.patient.person.sex, ''), "
                + " COALESCE(i.billItem.bill.patient.person.mobile, ''), "
                + " COALESCE(i.billItem.bill.ipOpOrCc, ''), "
                + " i.status, "
                + " i.billItem.bill.cancelled, "
                + " i.billItem.refunded, "
                + " i.sampleAccepted, "
                + " COALESCE(i.billItem.bill.institution.name, ''), "
                + " COALESCE(i.billItem.bill.department.name, '') "
                + " )"
                + " FROM PatientInvestigation i "
                + " WHERE i.retired =:ret "
                + " and i.billItem.bill =:bill"
                + " ORDER BY i.id DESC";

        params.put("ret", false);
        params.put("bill", bill);

        investigationDTO = (List<PatientInvestigationDTO>) patientInvestigationFacade.findLightsByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP);
    }

    public String navigateToBackFormPatientReportEditingView() {
        if (sessionController.getLoggedUser().getLoginPage() == null) {
            if (configOptionApplicationController.getBooleanValueByKey("The system uses the Old Laboratory Dashboard as its default interface", false)) {
                return "/lab/search_for_reporting_ondemand?faces-redirect=true";
            } else if (configOptionApplicationController.getBooleanValueByKey("The system uses the Laboratory Dashboard as its default interface", false)) {
                listingEntity = ListingEntity.PATIENT_REPORTS;
                return "/lab/laboratory_management_dashboard?faces-redirect=true";
            } else {
                patientInvestigationController.setListingEntity(ListingEntity.PATIENT_REPORTS);
                return "/lab/generate_barcode_p?faces-redirect=true";
            }
        } else if (sessionController.getLoggedUser().getLoginPage() != null && sessionController.getLoggedUser().getLoginPage() == LoginPage.LABORATORY_DOCTER_DASHBOARD) {
            laboratoryDoctorDashboardController.setListingEntity(ListingEntity.PATIENT_REPORTS);
            return "/lab/laboratory_doctor_dashboard?faces-redirect=true";
        } else {
            if (configOptionApplicationController.getBooleanValueByKey("The system uses the Laboratory Dashboard as its default interface", false)) {
                listingEntity = ListingEntity.PATIENT_REPORTS;
                return "/lab/laboratory_management_dashboard?faces-redirect=true";
            } else {
                patientInvestigationController.setListingEntity(ListingEntity.PATIENT_REPORTS);
                return "/lab/generate_barcode_p?faces-redirect=true";
            }
        }
    }

    public String navigateToBackFormPatientReportPrintView() {
        if (sessionController.getLoggedUser().getLoginPage() == null) {
            if (configOptionApplicationController.getBooleanValueByKey("The system uses the Old Laboratory Dashboard as its default interface", false)) {
                return "/lab/search_for_reporting_ondemand?faces-redirect=true";
            } else if (configOptionApplicationController.getBooleanValueByKey("The system uses the Laboratory Dashboard as its default interface", false)) {
                listingEntity = ListingEntity.PATIENT_REPORTS;
                return "/lab/laboratory_management_dashboard?faces-redirect=true";
            } else {
                patientInvestigationController.setListingEntity(ListingEntity.PATIENT_REPORTS);
                return "/lab/generate_barcode_p?faces-redirect=true";
            }
        } else if (sessionController.getLoggedUser().getLoginPage() != null && sessionController.getLoggedUser().getLoginPage() == LoginPage.LABORATORY_DOCTER_DASHBOARD) {
            laboratoryDoctorDashboardController.setListingEntity(ListingEntity.PATIENT_REPORTS);
            return "/lab/laboratory_doctor_dashboard?faces-redirect=true";
        }else{
            if (configOptionApplicationController.getBooleanValueByKey("The system uses the Laboratory Dashboard as its default interface", false)) {
                listingEntity = ListingEntity.PATIENT_REPORTS;
                return "/lab/laboratory_management_dashboard?faces-redirect=true";
            } else {
                patientInvestigationController.setListingEntity(ListingEntity.PATIENT_REPORTS);
                return "/lab/generate_barcode_p?faces-redirect=true";
            }
        }
    }

    public String navigateToBackFormPatientReportPrintingView() {
        if (configOptionApplicationController.getBooleanValueByKey("The system uses the Laboratory Dashboard as its default interface", false)) {
            listingEntity = ListingEntity.REPORT_PRINT;
            return "/lab/laboratory_management_dashboard?faces-redirect=true";
        } else {
            patientInvestigationController.setListingEntity(ListingEntity.REPORT_PRINT);
            return "/lab/generate_barcode_p?faces-redirect=true";
        }
    }

    public String navigateToTestHistory(Long patientInvestigationId) {
        if (patientInvestigationId == null) {
            JsfUtil.addErrorMessage("Error in PatientInvestigation ID");
            return "";
        }

        PatientInvestigation currentInvestigation = patientInvestigationFacade.findWithoutCache(patientInvestigationId);
        if (currentInvestigation == null) {
            JsfUtil.addErrorMessage("Error in PatientInvestigation");
            return "";
        }

        patientInvestigationController.setCurrent(currentInvestigation);

        return "/lab/lab_test_history?faces-redirect=true";
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Function">
    public void makeNull() {
        this.bills = null;
        this.items = null;
        this.investigationName = null;
        this.filteringStatus = null;
        this.selectedBillBarcodes = null;
        this.currentBill = null;
        this.availableStatus = null;
        this.selectAll = false;
        this.sampleId = null;
        this.sampleRejectionComment = null;
        this.patientSamples = null;
        this.route = null;
        this.collectionCenter = null;
        this.orderedInstitution = null;
        this.orderedDepartment = null;
        this.performingInstitution = null;
        this.performingDepartment = null;
        this.billNo = null;
        this.bhtNo = null;
        this.patientName = null;
        this.selectedPatientSamples = null;
        this.sampleTransportedToLabByStaff = null;
        this.billBarcodes = null;
        this.type = null;
        this.referringDoctor = null;
        this.sampleSendingDepartment = null;
        this.tempSelectedItems = new ArrayList();
        this.selectedItems = new ArrayList();
        this.sampleDtos = new ArrayList<>();
        this.selectedSampleDtos = new ArrayList<>();
        this.investigationDTO = new ArrayList<>();
        this.tempSelectedDTOItems = new ArrayList<>();
        this.selectedDTOItems = new ArrayList<>();
        this.priority = null;
        this.reportHandoverStaff = null;
    }

    public void searchLabBillsForWorkSheet() {
        searchLabBills();
        listingEntity = ListingEntity.WORK_SHEET;
    }

    public void searchLabBills() {
        reportTimerController.trackReportExecution(() -> {
            listingEntity = ListingEntity.BILLS;
            String jpql;
            bills = new ArrayList();
            Map<String, Object> params = new HashMap<>();
            jpql = "SELECT pi.billItem.bill "
                    + " FROM PatientInvestigation pi"
                    + " WHERE pi.billItem.bill.retired = :ret"
                    + " AND pi.billItem.bill.createdAt BETWEEN :fd AND :td";

            if (billNo != null && !billNo.trim().isEmpty()) {
                jpql += " AND pi.billItem.bill.deptId LIKE :billNo";
                params.put("billNo", "%" + getBillNo().trim() + "%");
            }

            if (bhtNo != null && !bhtNo.trim().isEmpty()) {
                jpql += " AND pi.billItem.bill.patientEncounter is not null AND pi.billItem.bill.patientEncounter.bhtNo LIKE :bht";
                params.put("bht", "%" + getBhtNo().trim() + "%");
            }

            if (orderedInstitution != null) {
                jpql += " AND pi.billItem.bill.institution = :orderedInstitution";
                params.put("orderedInstitution", getOrderedInstitution());
            }

            if (orderedDepartment != null) {
                jpql += " AND pi.billItem.bill.department = :orderedDepartment";
                params.put("orderedDepartment", getOrderedDepartment());
            }

            if (performingInstitution != null) {
                jpql += " AND pi.billItem.bill.toInstitution = :performingInstitution";
                params.put("performingInstitution", performingInstitution);
            }

            if (performingDepartment != null) {
                jpql += " AND pi.billItem.bill.toDepartment = :performingDepartment";
                params.put("performingDepartment", performingDepartment);
            }

            if (collectionCenter != null) {
                jpql += " AND (pi.billItem.bill.collectingCentre = :collectionCenter OR pi.billItem.bill.fromInstitution = :collectionCenter)";
                params.put("collectionCenter", getCollectionCenter());
            }

            if (route != null) {
                jpql += " AND (pi.billItem.bill.collectingCentre.route = :route OR pi.billItem.bill.fromInstitution.route = :route)";
                params.put("route", getRoute());
            }

            if (patientName != null && !patientName.trim().isEmpty()) {
                jpql += " AND pi.billItem.bill.patient.person.name LIKE :patientName";
                params.put("patientName", "%" + getPatientName().trim() + "%");
            }

            if (type != null && !type.trim().isEmpty()) {
                jpql += " AND pi.billItem.bill.ipOpOrCc = :type";
                params.put("type", getType().trim());
            }

            if (referringDoctor != null) {
                jpql += " AND pi.billItem.bill.referredBy = :referringDoctor";
                params.put("referringDoctor", getReferringDoctor());
            }

            if (patientInvestigationStatus != null) {
                jpql += " AND pi.billItem.bill.status = :status";
                params.put("status", patientInvestigationStatus);
            }
            
            if (priority != null) {
                jpql += " AND pi.billItem.bill.priority = :prty";
                params.put("prty", priority);
            }

            jpql += " GROUP BY pi.billItem.bill ";

            jpql += " ORDER BY pi.billItem.bill.id DESC";

            params.put("ret", false);
            params.put("fd", getFromDate());
            params.put("td", getToDate());

            bills = billFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchLabBills", sessionController.getLoggedUser());
    }

    public void generateBarcodesForSelectedBill(Bill billForBarcode) {
        selectedBillBarcodes = new ArrayList<>();
        billBarcodes = new ArrayList<>();
        setCurrentBill(billForBarcode);
        if (billForBarcode == null) {
            JsfUtil.addErrorMessage("No Bills Seelcted");
            return;
        }

        if (billForBarcode.isCancelled()) {
            JsfUtil.addErrorMessage("This Bill is Already Cancel");
            return;
        }
        reportTimerController.trackReportExecution(() -> {
            BillBarcode bb = new BillBarcode(billForBarcode);
            List<PatientSampleWrapper> psws = new ArrayList<>();
            List<PatientSample> pss = patientInvestigationController.prepareSampleCollectionByBillsForPhlebotomyRoom(billForBarcode, sessionController.getLoggedUser());
            StringBuilder sampleIDs = new StringBuilder();
            if (pss != null) {
                for (PatientSample ps : pss) {
                    PatientSampleWrapper ptsw = new PatientSampleWrapper(ps);
                    psws.add(ptsw);
                    if (!sampleIDs.toString().contains(ps.getIdStr())) {
                        sampleIDs.append(ps.getIdStr()).append(" ");
                    }
                }
            }

            for (PatientInvestigationWrapper piw : bb.getPatientInvestigationWrappers()) {
                if (billForBarcode.getStatus() == PatientInvestigationStatus.ORDERED) {
                    piw.getPatientInvestigation().setBarcodeGenerated(true);
                    piw.getPatientInvestigation().setBarcodeGeneratedAt(new Date());

                }

                String[] idsToAdd = sampleIDs.toString().trim().split("\\s+");
                String existingSampleIds = piw.getPatientInvestigation().getSampleIds();
                for (String id : idsToAdd) {
                    if (!existingSampleIds.contains(id)) {
                        existingSampleIds += " " + id;
                    }
                }
                if (billForBarcode.getStatus() == PatientInvestigationStatus.ORDERED) {
                    piw.getPatientInvestigation().setBarcodeGeneratedBy(sessionController.getLoggedUser());
                    piw.getPatientInvestigation().setStatus(PatientInvestigationStatus.SAMPLE_GENERATED);
                }
                piw.getPatientInvestigation().setSampleIds(existingSampleIds.trim());

                patientInvestigationFacade.edit(piw.getPatientInvestigation());
            }
            if (billForBarcode.getStatus() == PatientInvestigationStatus.ORDERED) {
                billForBarcode.setStatus(PatientInvestigationStatus.SAMPLE_GENERATED);
            }

            billFacade.edit(billForBarcode);
            bb.setPatientSampleWrappers(psws);

            billBarcodes.add(bb);
            selectedBillBarcodes = billBarcodes;
            listingEntity = ListingEntity.VIEW_BARCODE;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.generateBarcodesForSelectedBill", sessionController.getLoggedUser());
    }

    @Deprecated
    public void searchPatientSamples() {
        reportTimerController.trackReportExecution(() -> {
            listingEntity = ListingEntity.PATIENT_SAMPLES;
            String jpql;
            patientSamples = new ArrayList();
            Map<String, Object> params = new HashMap<>();

            jpql = "SELECT ps FROM PatientSample ps JOIN ps.bill b WHERE ps.retired = :ret";

            jpql += " AND b.createdAt BETWEEN :fd AND :td";
            params.put("fd", getFromDate());
            params.put("td", getToDate());

            if (billNo != null && !billNo.trim().isEmpty()) {
                jpql += " AND b.deptId LIKE :billNo";
                params.put("billNo", "%" + getBillNo().trim() + "%");
            }

            if (bhtNo != null && !bhtNo.trim().isEmpty()) {
                jpql += " AND b.patientEncounter is not null AND b.patientEncounter.bhtNo LIKE :bht";
                params.put("bht", "%" + getBhtNo().trim() + "%");
            }

            if (orderedInstitution != null) {
                jpql += " AND b.institution = :orderedInstitution";
                params.put("orderedInstitution", getOrderedInstitution());
            }

            if (orderedDepartment != null) {
                jpql += " AND b.department = :orderedDepartment";
                params.put("orderedDepartment", getOrderedDepartment());
            }

            if (performingInstitution != null) {
                jpql += " AND ps.institution = :performingInstitution";
                params.put("performingInstitution", getPerformingInstitution());
            }

            if (performingDepartment != null) {
                jpql += " AND ps.department = :performingDepartment";
                params.put("performingDepartment", getPerformingDepartment());
            }

            if (collectionCenter != null) {
                jpql += " AND (b.collectingCentre = :collectionCenter OR b.fromInstitution = :collectionCenter)";
                params.put("collectionCenter", getCollectionCenter());
            }

            if (route != null) {
                jpql += " AND (b.collectingCentre.route = :route OR b.fromInstitution.route = :route)";
                params.put("route", getRoute());
            }

            if (patientName != null && !patientName.trim().isEmpty()) {
                jpql += " AND b.patient.person.name LIKE :patientName";
                params.put("patientName", "%" + getPatientName().trim() + "%");
            }

            if (type != null && !type.trim().isEmpty()) {
                jpql += " AND b.ipOpOrCc = :type";
                params.put("type", getType().trim());
            }

            if (patientInvestigationStatus != null) {
                jpql += " AND ps.status = :status";
                params.put("status", getPatientInvestigationStatus());
            }

            if (sampleId != null && !sampleId.trim().isEmpty()) {
                jpql += " AND (ps.sampleId like :smpid or ps.id like :smpId) ";
                params.put("smpid", "%" + String.valueOf(sampleId) + "%");
                params.put("smpId", "%" + String.valueOf(sampleId) + "%");
            }

            jpql += " ORDER BY ps.id DESC";

            params.put("ret", false);

            patientSamples = patientSampleFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);

            selectAll = false;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPatientSamples", sessionController.getLoggedUser());
    }

    private List<SampleDTO> sampleDtos;
    private List<SampleDTO> selectedSampleDtos;

    public void searchPatientSampleDTOs() {
        reportTimerController.trackReportExecution(() -> {
            listingEntity = ListingEntity.PATIENT_SAMPLES;
            String jpql;
            Map<String, Object> params = new HashMap<>();
            sampleDtos = new ArrayList<>();

            jpql = "SELECT new com.divudi.core.data.dto.SampleDTO( "
                    + " COALESCE(ps.id, 0), "
                    + " COALESCE(ps.tube.name, ''), "
                    + " COALESCE(ps.bill.deptId, ''), "
                    + " ps.bill.createdAt, "
                    + " COALESCE(ps.bill.patient.id, 0 ), "
                    + " ps.bill.patient.person.title,"
                    + " COALESCE(ps.bill.patient.person.name, ''), "
                    + " ps.bill.patient.person.dob, "
                    + " COALESCE(ps.bill.patient.person.sex, ''), "
                    + " COALESCE(ps.bill.patient.person.mobile, ''), "
                    + " COALESCE(ps.bill.ipOpOrCc, ''), "
                    + " ps.status, "
                    + " ps.bill.cancelled, "
                    + " ps.createdAt, "
                    + " ps.barcodeGenerated, "
                    + " ps.barcodeGeneratedAt, "
                    + " ps.sampleCollected, "
                    + " ps.sampleCollectedAt, "
                    + " ps.sampleSent, "
                    + " ps.sampleSentAt, "
                    + " ps.sampleReceivedAtLab, "
                    + " ps.sampleReceivedAtLabAt, "
                    + " ps.cancelled, "
                    + " ps.cancelledAt, "
                    + " ps.sampleRejected, "
                    + " ps.sampleRejectedAt "
                    + " )";

            jpql += " FROM PatientSample ps JOIN ps.bill b WHERE ps.retired = :ret";
            jpql += " AND b.createdAt BETWEEN :fd AND :td";
            params.put("fd", getFromDate());
            params.put("td", getToDate());

            if (billNo != null && !billNo.trim().isEmpty()) {
                jpql += " AND b.deptId LIKE :billNo";
                params.put("billNo", "%" + getBillNo().trim() + "%");
            }

            if (bhtNo != null && !bhtNo.trim().isEmpty()) {
                jpql += " AND b.patientEncounter is not null AND COALESCE(b.patientEncounter.bhtNo, '') LIKE :bht";
                params.put("bht", "%" + getBhtNo().trim() + "%");
            }

            if (orderedInstitution != null) {
                jpql += " AND b.institution = :orderedInstitution";
                params.put("orderedInstitution", getOrderedInstitution());
            }

            if (orderedDepartment != null) {
                jpql += " AND b.department = :orderedDepartment";
                params.put("orderedDepartment", getOrderedDepartment());
            }

            if (performingInstitution != null) {
                jpql += " AND ps.institution = :performingInstitution";
                params.put("performingInstitution", getPerformingInstitution());
            }

            if (performingDepartment != null) {
                jpql += " AND ps.department = :performingDepartment";
                params.put("performingDepartment", getPerformingDepartment());
            }

            if (collectionCenter != null) {
                jpql += " AND b.collectingCentre is not null AND (COALESCE(b.collectingCentre, '') = :collectionCenter OR COALESCE(b.fromInstitution, '') = :collectionCenter)";
                params.put("collectionCenter", getCollectionCenter());
            }

            if (route != null) {
                jpql += " AND b.collectingCentre is not null AND (COALESCE(b.collectingCentre.route, '') = :route OR COALESCE(b.fromInstitution.route, '') = :route)";
                params.put("route", getRoute());
            }

            if (patientName != null && !patientName.trim().isEmpty()) {
                jpql += " AND COALESCE(b.patient.person.name, '') LIKE :patientName";
                params.put("patientName", "%" + getPatientName().trim() + "%");
            }

            if (type != null && !type.trim().isEmpty()) {
                jpql += " AND b.ipOpOrCc = :type";
                params.put("type", getType().trim());
            }

            if (patientInvestigationStatus != null) {
                jpql += " AND ps.status = :status";
                params.put("status", getPatientInvestigationStatus());
            }

            if (sampleId != null && !sampleId.trim().isEmpty()) {
                jpql += " AND (ps.sampleId like :smpid or ps.id like :smpId) ";
                params.put("smpid", "%" + String.valueOf(sampleId) + "%");
                params.put("smpId", "%" + String.valueOf(sampleId) + "%");
            }

            jpql += " ORDER BY ps.id DESC";

            params.put("ret", false);

            sampleDtos = (List<SampleDTO>) patientSampleFacade.findLightsByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP);

            selectAll = false;

        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPatientSampleDTOs", sessionController.getLoggedUser());
    }

    public void fetchSamples(List<PatientInvestigationStatus> availableStatus) {
        reportTimerController.trackReportExecution(() -> {
            listingEntity = ListingEntity.PATIENT_SAMPLES;
            String jpql;
            Map<String, Object> params = new HashMap<>();

            jpql = "SELECT ps FROM PatientSample ps JOIN ps.bill b WHERE ps.retired = :ret";

            jpql += " AND b.createdAt BETWEEN :fd AND :td";
            params.put("fd", getFromDate());
            params.put("td", getToDate());

            if (orderedInstitution != null) {
                jpql += " AND b.institution = :orderedInstitution";
                params.put("orderedInstitution", getOrderedInstitution());
            }

            if (orderedDepartment != null) {
                jpql += " AND b.department = :orderedDepartment";
                params.put("orderedDepartment", getOrderedDepartment());
            }

            if (performingInstitution != null) {
                jpql += " AND ps.institution = :performingInstitution";
                params.put("performingInstitution", getPerformingInstitution());
            }

            if (performingDepartment != null) {
                jpql += " AND ps.department = :performingDepartment";
                params.put("performingDepartment", getPerformingDepartment());
            }

            if (availableStatus != null) {
                jpql += " AND ps.status in :status";
                params.put("status", availableStatus);
            }

            jpql += " ORDER BY ps.id DESC";

            params.put("ret", false);

            patientSamples = patientSampleFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);

            if (patientSamples == null) {
                patientSamples = new ArrayList();
            }
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.fetchSamples", sessionController.getLoggedUser());
    }

    @Deprecated
    public void nonCollectedSampleList() {
        reportTimerController.trackReportExecution(() -> {
            selectedPatientSamples = new ArrayList();

            String jpql = "SELECT ps FROM PatientSample ps "
                    + "WHERE ps.retired = :ret "
                    + "AND ps.bill.createdAt BETWEEN :fd AND :td "
                    + "AND ps.department = :department "
                    + "AND ps.status = :status "
                    + "ORDER BY ps.id DESC";

            Map<String, Object> params = new HashMap<>();
            params.put("fd", getFromDate());
            params.put("td", getToDate());
            params.put("department", sessionController.getDepartment());
            params.put("ret", false);
            params.put("status", PatientInvestigationStatus.SAMPLE_GENERATED);

            patientSamples = patientSampleFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);

            if (patientSamples == null) {
                patientSamples = new ArrayList<>();
            }

            selectAll = false;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.nonCollectedSampleList", sessionController.getLoggedUser());
    }

    public void nonCollectedSampleDTOList() {
        reportTimerController.trackReportExecution(() -> {
            sampleDtos = new ArrayList();

            String jpql = "SELECT new com.divudi.core.data.dto.SampleDTO( "
                    + " COALESCE(ps.id, 0), "
                    + " COALESCE(ps.tube.name, ''), "
                    + " COALESCE(ps.bill.deptId, ''), "
                    + " ps.bill.createdAt, "
                    + " COALESCE(ps.bill.patient.id, 0 ), "
                    + " ps.bill.patient.person.title,"
                    + " COALESCE(ps.bill.patient.person.name, ''), "
                    + " ps.bill.patient.person.dob, "
                    + " COALESCE(ps.bill.patient.person.sex, ''), "
                    + " COALESCE(ps.bill.patient.person.mobile, ''), "
                    + " COALESCE(ps.bill.ipOpOrCc, ''), "
                    + " ps.status, "
                    + " ps.bill.cancelled, "
                    + " ps.createdAt, "
                    + " ps.barcodeGenerated, "
                    + " ps.barcodeGeneratedAt, "
                    + " ps.sampleCollected, "
                    + " ps.sampleCollectedAt, "
                    + " ps.sampleSent, "
                    + " ps.sampleSentAt, "
                    + " ps.sampleReceivedAtLab, "
                    + " ps.sampleReceivedAtLabAt, "
                    + " ps.cancelled, "
                    + " ps.cancelledAt, "
                    + " ps.sampleRejected, "
                    + " ps.sampleRejectedAt "
                    + " )"
                    + " FROM PatientSample ps "
                    + " WHERE ps.retired = :ret "
                    + " AND ps.bill.createdAt BETWEEN :fd AND :td "
                    + " AND ps.department = :department "
                    + " AND ps.status = :status "
                    + " ORDER BY ps.id DESC";

            Map<String, Object> params = new HashMap<>();
            params.put("fd", getFromDate());
            params.put("td", getToDate());
            params.put("department", sessionController.getDepartment());
            params.put("ret", false);
            params.put("status", PatientInvestigationStatus.SAMPLE_GENERATED);

            sampleDtos = (List<SampleDTO>) patientSampleFacade.findLightsByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP);

            if (sampleDtos == null) {
                sampleDtos = new ArrayList<>();
            }

            selectAll = false;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.nonCollectedSampleDTOList", sessionController.getLoggedUser());
    }

    @Deprecated
    public void pendingSendSampleList() {
        reportTimerController.trackReportExecution(() -> {
            selectedPatientSamples = new ArrayList<>();

            String jpql = "SELECT ps FROM PatientSample ps "
                    + "WHERE ps.retired = :ret "
                    + "AND ps.bill.createdAt BETWEEN :fd AND :td "
                    + "AND ps.department = :department "
                    + "AND ps.status = :status "
                    + "AND ps.createdAt >= :fromDate "
                    + "ORDER BY ps.id DESC";

            Map<String, Object> params = new HashMap<>();
            params.put("fd", getFromDate());
            params.put("td", getToDate());
            params.put("department", sessionController.getDepartment());
            params.put("ret", false);
            params.put("status", PatientInvestigationStatus.SAMPLE_COLLECTED);

            int hours = configOptionApplicationController.getIntegerValueByKey(
                    "Limit pending sample listings to last hours", 24);
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.HOUR_OF_DAY, -hours);
            params.put("fromDate", cal.getTime());

            patientSamples = patientSampleFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);

            if (patientSamples == null) {
                patientSamples = new ArrayList<>();
            }

            selectAll = false;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.pendingSendSampleList", sessionController.getLoggedUser());
    }

    public void pendingSendDTOSampleList() {
        reportTimerController.trackReportExecution(() -> {
            sampleDtos = new ArrayList<>();

            String jpql = "SELECT new com.divudi.core.data.dto.SampleDTO( "
                    + " COALESCE(ps.id, 0), "
                    + " COALESCE(ps.tube.name, ''), "
                    + " COALESCE(ps.bill.deptId, ''), "
                    + " ps.bill.createdAt, "
                    + " COALESCE(ps.bill.patient.id, 0 ), "
                    + " ps.bill.patient.person.title,"
                    + " COALESCE(ps.bill.patient.person.name, ''), "
                    + " ps.bill.patient.person.dob, "
                    + " COALESCE(ps.bill.patient.person.sex, ''), "
                    + " COALESCE(ps.bill.patient.person.mobile, ''), "
                    + " COALESCE(ps.bill.ipOpOrCc, ''), "
                    + " ps.status, "
                    + " ps.bill.cancelled, "
                    + " ps.createdAt, "
                    + " ps.barcodeGenerated, "
                    + " ps.barcodeGeneratedAt, "
                    + " ps.sampleCollected, "
                    + " ps.sampleCollectedAt, "
                    + " ps.sampleSent, "
                    + " ps.sampleSentAt, "
                    + " ps.sampleReceivedAtLab, "
                    + " ps.sampleReceivedAtLabAt, "
                    + " ps.cancelled, "
                    + " ps.cancelledAt, "
                    + " ps.sampleRejected, "
                    + " ps.sampleRejectedAt "
                    + " )"
                    + "FROM PatientSample ps "
                    + "WHERE ps.retired = :ret "
                    + "AND ps.bill.createdAt BETWEEN :fd AND :td "
                    + "AND ps.department = :department "
                    + "AND ps.status = :status "
                    + "AND ps.createdAt >= :fromDate "
                    + "ORDER BY ps.id DESC";

            Map<String, Object> params = new HashMap<>();
            params.put("fd", getFromDate());
            params.put("td", getToDate());
            params.put("department", sessionController.getDepartment());
            params.put("ret", false);
            params.put("status", PatientInvestigationStatus.SAMPLE_COLLECTED);

            int hours = configOptionApplicationController.getIntegerValueByKey(
                    "Limit pending sample listings to last hours", 24);
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.HOUR_OF_DAY, -hours);
            params.put("fromDate", cal.getTime());

            sampleDtos = (List<SampleDTO>) patientSampleFacade.findLightsByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP);

            if (sampleDtos == null) {
                sampleDtos = new ArrayList<>();
            }

            selectAll = false;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.pendingSendDTOSampleList", sessionController.getLoggedUser());
    }

    @Deprecated
    public void nonReceivedSampleList() {
        reportTimerController.trackReportExecution(() -> {
            if (sampleReceiveFromDepartment == null) {
                JsfUtil.addErrorMessage("Please Select Sample from Department.");
                patientSamples = new ArrayList<>();
                return;
            }

            selectedPatientSamples = new ArrayList<>();

            String jpql = "SELECT ps FROM PatientSample ps "
                    + "WHERE ps.retired = :ret "
                    + "AND ps.sampleSentToDepartment = :toDepartment "
                    + "AND ps.bill.createdAt BETWEEN :fd AND :td "
                    + "AND ps.department = :fromDepartment "
                    + "AND ps.status = :status "
                    + "AND ps.createdAt >= :fromDate "
                    + "ORDER BY ps.id DESC";

            Map<String, Object> params = new HashMap<>();
            params.put("fd", getFromDate());
            params.put("td", getToDate());
            params.put("toDepartment", sessionController.getDepartment());
            params.put("fromDepartment", sampleReceiveFromDepartment);
            params.put("ret", false);
            params.put("status", PatientInvestigationStatus.SAMPLE_SENT);

            int hours = configOptionApplicationController.getIntegerValueByKey(
                    "Limit pending sample listings to last hours", 24);
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.HOUR_OF_DAY, -hours);
            params.put("fromDate", cal.getTime());

            patientSamples = patientSampleFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);

            if (patientSamples == null) {
                patientSamples = new ArrayList<>();
            }

            selectAll = false;
            sampleReceiveFromDepartment = null;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.nonReceivedSampleList", sessionController.getLoggedUser());
    }

    public void nonReceivedDTOSampleList() {
        reportTimerController.trackReportExecution(() -> {
            if (sampleReceiveFromDepartment == null) {
                JsfUtil.addErrorMessage("Please Select Sample from Department.");
                patientSamples = new ArrayList<>();
                return;
            }

            selectedPatientSamples = new ArrayList<>();

            String jpql = "SELECT new com.divudi.core.data.dto.SampleDTO( "
                    + " COALESCE(ps.id, 0), "
                    + " COALESCE(ps.tube.name, ''), "
                    + " COALESCE(ps.bill.deptId, ''), "
                    + " ps.bill.createdAt, "
                    + " COALESCE(ps.bill.patient.id, 0 ), "
                    + " ps.bill.patient.person.title,"
                    + " COALESCE(ps.bill.patient.person.name, ''), "
                    + " ps.bill.patient.person.dob, "
                    + " COALESCE(ps.bill.patient.person.sex, ''), "
                    + " COALESCE(ps.bill.patient.person.mobile, ''), "
                    + " COALESCE(ps.bill.ipOpOrCc, ''), "
                    + " ps.status, "
                    + " ps.bill.cancelled, "
                    + " ps.createdAt, "
                    + " ps.barcodeGenerated, "
                    + " ps.barcodeGeneratedAt, "
                    + " ps.sampleCollected, "
                    + " ps.sampleCollectedAt, "
                    + " ps.sampleSent, "
                    + " ps.sampleSentAt, "
                    + " ps.sampleReceivedAtLab, "
                    + " ps.sampleReceivedAtLabAt, "
                    + " ps.cancelled, "
                    + " ps.cancelledAt, "
                    + " ps.sampleRejected, "
                    + " ps.sampleRejectedAt "
                    + " )"
                    + "FROM PatientSample ps "
                    + "WHERE ps.retired = :ret "
                    + "AND ps.sampleSentToDepartment = :toDepartment "
                    + "AND ps.bill.createdAt BETWEEN :fd AND :td "
                    + "AND ps.department = :fromDepartment "
                    + "AND ps.status = :status "
                    + "AND ps.createdAt >= :fromDate "
                    + "ORDER BY ps.id DESC";

            Map<String, Object> params = new HashMap<>();
            params.put("fd", getFromDate());
            params.put("td", getToDate());
            params.put("toDepartment", sessionController.getDepartment());
            params.put("fromDepartment", sampleReceiveFromDepartment);
            params.put("ret", false);
            params.put("status", PatientInvestigationStatus.SAMPLE_SENT);

            int hours = configOptionApplicationController.getIntegerValueByKey(
                    "Limit pending sample listings to last hours", 24);
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.HOUR_OF_DAY, -hours);
            params.put("fromDate", cal.getTime());

            sampleDtos = (List<SampleDTO>) patientSampleFacade.findLightsByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP);

            if (sampleDtos == null) {
                sampleDtos = new ArrayList<>();
            }

            selectAll = false;
            sampleReceiveFromDepartment = null;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.nonReceivedSampleList", sessionController.getLoggedUser());
    }

    @Deprecated
    public void selectAllSamples() {
        reportTimerController.trackReportExecution(() -> {
            if (patientSamples == null) {
                JsfUtil.addErrorMessage("No samples selected");
                return;
            }
            selectedPatientSamples = new ArrayList();
            for (PatientSample ps : patientSamples) {
                selectedPatientSamples.add(ps);
            }
            selectAll = true;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.selectAllSamples", sessionController.getLoggedUser());
    }

    public void selectAllDTOSamples() {
        reportTimerController.trackReportExecution(() -> {
            if (sampleDtos == null) {
                JsfUtil.addErrorMessage("No samples selected");
                return;
            }
            selectedSampleDtos = new ArrayList();
            for (SampleDTO ps : sampleDtos) {
                selectedSampleDtos.add(ps);
            }
            selectAll = true;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.selectAllDTOSamples", sessionController.getLoggedUser());
    }

    @Deprecated
    public void unSelectAllSamples() {
        reportTimerController.trackReportExecution(() -> {
            selectedPatientSamples = new ArrayList();
            selectAll = false;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.unSelectAllSamples", sessionController.getLoggedUser());
    }

    public void unSelectAllDTOSamples() {
        reportTimerController.trackReportExecution(() -> {
            selectedSampleDtos = new ArrayList();
            selectAll = false;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.unSelectAllDTOSamples", sessionController.getLoggedUser());
    }

    @Deprecated
    public void collectSamples() {
        reportTimerController.trackReportExecution(() -> {
            if (selectedPatientSamples == null || selectedPatientSamples.isEmpty()) {
                JsfUtil.addErrorMessage("No samples selected");
                return;
            }

            List<PatientSample> canCollectSamples = new ArrayList<>();

            for (PatientSample ps : selectedPatientSamples) {
                if (ps.getBill().isCancelled()) {
                    JsfUtil.addErrorMessage("This Bill is Already Cancel");
                    return;
                }
                if (ps.getStatus() == PatientInvestigationStatus.SAMPLE_COLLECTED) {
                    JsfUtil.addErrorMessage("There are samples already colleted. Please unselect and click Collect again");
                    return;
                }
                if (ps.getStatus() == PatientInvestigationStatus.SAMPLE_GENERATED) {
                    canCollectSamples.add(ps);
                }
            }

            if (canCollectSamples.isEmpty()) {
                JsfUtil.addErrorMessage("There are no suitable samples to send from the selected samples.");
                return;
            }

            listingEntity = ListingEntity.PATIENT_SAMPLES;

            Map<Long, PatientInvestigation> collectedPtixs = new HashMap<>();
            Map<Long, Bill> collectedBills = new HashMap<>();

            // Update sample collection details and gather associated patient investigations
            for (PatientSample ps : canCollectSamples) {
                ps.setDepartment(sessionController.getDepartment());
                ps.setSampleCollected(true);
                ps.setSampleCollectedAt(new Date());
                ps.setSampleCollectedDepartment(sessionController.getDepartment());
                ps.setSampleCollectedInstitution(sessionController.getInstitution());
                ps.setSampleCollecter(sessionController.getLoggedUser());
                ps.setStatus(PatientInvestigationStatus.SAMPLE_COLLECTED);
                patientSampleFacade.edit(ps);

                // Retrieve and store PatientInvestigations by unique ID to avoid duplicates
                for (PatientInvestigation pi : patientInvestigationController.getPatientInvestigationsBySample(ps)) {
                    collectedPtixs.putIfAbsent(pi.getId(), pi);
                }
            }

            // Update patient investigations and collect associated bills
            for (PatientInvestigation tptix : collectedPtixs.values()) {
                tptix.setSampleCollected(true);
                tptix.setSampleCollectedAt(new Date());
                tptix.setSampleCollectedBy(sessionController.getLoggedUser());
                tptix.setStatus(PatientInvestigationStatus.SAMPLE_COLLECTED);
                patientInvestigationFacade.edit(tptix);
                collectedBills.putIfAbsent(tptix.getBillItem().getBill().getId(), tptix.getBillItem().getBill());
            }

            // Update bills status
            for (Bill tb : collectedBills.values()) {
                tb.setStatus(PatientInvestigationStatus.SAMPLE_COLLECTED);
                billFacade.edit(tb);
            }

            JsfUtil.addSuccessMessage("Selected Samples Collected");
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.collectSamples", sessionController.getLoggedUser());
    }

    public void collectDTOSamples() {
        reportTimerController.trackReportExecution(() -> {
            if (selectedSampleDtos == null || selectedSampleDtos.isEmpty()) {
                JsfUtil.addErrorMessage("No samples selected");
                return;
            }

            List<PatientSample> canCollectSamples = new ArrayList<>();

            for (SampleDTO dto : selectedSampleDtos) {
                if (dto.getBillCanceled()) {
                    JsfUtil.addErrorMessage("This Bill is Already Cancel");
                    return;
                }
                if (dto.getStatus() == PatientInvestigationStatus.SAMPLE_COLLECTED) {
                    JsfUtil.addErrorMessage("There are samples already colleted. Please unselect and click Collect again");
                    return;
                }
                if (dto.getStatus() == PatientInvestigationStatus.SAMPLE_GENERATED) {
                    PatientSample sample = patientSampleFacade.findWithoutCache(dto.getSampleId());

                    if (sample == null) {
                        JsfUtil.addErrorMessage("Error in Sample");
                        return;
                    }
                    canCollectSamples.add(sample);
                }
            }

            if (canCollectSamples.isEmpty()) {
                JsfUtil.addErrorMessage("There are no suitable samples to send from the selected samples.");
                return;
            }

            listingEntity = ListingEntity.PATIENT_SAMPLES;

            Map<Long, PatientInvestigation> collectedPtixs = new HashMap<>();
            Map<Long, Bill> collectedBills = new HashMap<>();

            // Update sample collection details and gather associated patient investigations
            for (PatientSample ps : canCollectSamples) {
                ps.setDepartment(sessionController.getDepartment());
                ps.setSampleCollected(true);
                ps.setSampleCollectedAt(new Date());
                ps.setSampleCollectedDepartment(sessionController.getDepartment());
                ps.setSampleCollectedInstitution(sessionController.getInstitution());
                ps.setSampleCollecter(sessionController.getLoggedUser());
                ps.setStatus(PatientInvestigationStatus.SAMPLE_COLLECTED);
                patientSampleFacade.edit(ps);

                // Retrieve and store PatientInvestigations by unique ID to avoid duplicates
                for (PatientInvestigation pi : patientInvestigationController.getPatientInvestigationsBySample(ps)) {
                    collectedPtixs.putIfAbsent(pi.getId(), pi);
                }
            }

            // Update patient investigations and collect associated bills
            for (PatientInvestigation tptix : collectedPtixs.values()) {
                tptix.setSampleCollected(true);
                tptix.setSampleCollectedAt(new Date());
                tptix.setSampleCollectedBy(sessionController.getLoggedUser());
                tptix.setStatus(PatientInvestigationStatus.SAMPLE_COLLECTED);
                patientInvestigationFacade.edit(tptix);
                collectedBills.putIfAbsent(tptix.getBillItem().getBill().getId(), tptix.getBillItem().getBill());
            }

            // Update bills status
            for (Bill tb : collectedBills.values()) {
                tb.setStatus(PatientInvestigationStatus.SAMPLE_COLLECTED);
                billFacade.edit(tb);
            }

            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                for (PatientSample ps : canCollectSamples) {
                    for (PatientInvestigation pi : patientInvestigationController.getPatientInvestigationsBySample(ps)) {
                        labTestHistoryController.addSampleCollectHistory(pi, ps);
                    }
                }
            }

            reloadSampleDTOList();
            selectedSampleDtos = new ArrayList<>();
            JsfUtil.addSuccessMessage("Selected Samples Collected");
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.collectDTOSamples", sessionController.getLoggedUser());
    }

    @Deprecated
    public void sendSamplesToLab() {
        reportTimerController.trackReportExecution(() -> {
            if (sampleTransportedToLabByStaff == null) {
                JsfUtil.addErrorMessage("The transport worker is not included.");
                return;
            }
            if (sampleSendingDepartment == null) {
                JsfUtil.addErrorMessage("The sending Department is Empty.");
                return;
            }

            if (selectedPatientSamples == null || selectedPatientSamples.isEmpty()) {
                JsfUtil.addErrorMessage("No samples selected");
                return;
            }

            List<PatientSample> canSentSamples = new ArrayList<>();

            for (PatientSample ps : selectedPatientSamples) {
                if (ps.getBill().isCancelled()) {
                    JsfUtil.addErrorMessage("This Bill is Already Cancel");
                    return;
                }
                if (ps.getStatus() != PatientInvestigationStatus.SAMPLE_COLLECTED) {
                    JsfUtil.addErrorMessage("There are samples which are yet to collect. Please select them and click the sent to lab button again");
                    return;
                }
                if (ps.getStatus() == PatientInvestigationStatus.SAMPLE_COLLECTED) {
                    canSentSamples.add(ps);
                }
            }

            if (canSentSamples.isEmpty()) {
                JsfUtil.addErrorMessage("There are no suitable samples to send from the selected samples.");
                return;
            }

            listingEntity = ListingEntity.PATIENT_SAMPLES;

            Map<Long, PatientInvestigation> samplePtixs = new HashMap<>();
            Map<Long, Bill> sampleBills = new HashMap<>();

            // Process each selected patient sample
            for (PatientSample ps : canSentSamples) {
                ps.setSampleTransportedToLabByStaff(sampleTransportedToLabByStaff);
                ps.setSampleSent(true);
                ps.setDepartment(sessionController.getDepartment());
                ps.setSampleSentBy(sessionController.getLoggedUser());
                ps.setSampleSentAt(new Date());
                ps.setSampleSentToInstitution(sampleSendingDepartment.getInstitution());
                ps.setSampleSentToDepartment(sampleSendingDepartment);
                ps.setStatus(PatientInvestigationStatus.SAMPLE_SENT);
                patientSampleFacade.edit(ps);

                // Retrieve and store PatientInvestigations by unique ID to avoid duplicates
                for (PatientInvestigation pi : patientInvestigationController.getPatientInvestigationsBySample(ps)) {
                    samplePtixs.putIfAbsent(pi.getId(), pi);
                }
            }

            // Update PatientInvestigations and store associated Bills by unique ID to avoid duplicates
            for (PatientInvestigation tptix : samplePtixs.values()) {
                tptix.setSampleSent(true);
                tptix.setSampleTransportedToLabByStaff(sampleTransportedToLabByStaff);
                tptix.setSampleSentAt(new Date());
                tptix.setSampleSentBy(sessionController.getLoggedUser());
                tptix.setStatus(PatientInvestigationStatus.SAMPLE_SENT);
                patientInvestigationFacade.edit(tptix);
                sampleBills.putIfAbsent(tptix.getBillItem().getBill().getId(), tptix.getBillItem().getBill());
            }

            // Update Bills
            for (Bill tb : sampleBills.values()) {
                tb.setStatus(PatientInvestigationStatus.SAMPLE_SENT);
                billFacade.edit(tb);
            }
            sampleTransportedToLabByStaff = null;
            JsfUtil.addSuccessMessage("Selected Samples Sent to Lab");
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.sendSamplesToLab", sessionController.getLoggedUser());
    }

    public void sendDTOSamplesToLab() {
        reportTimerController.trackReportExecution(() -> {
            if (sampleTransportedToLabByStaff == null) {
                JsfUtil.addErrorMessage("The transport worker is not included.");
                return;
            }
            if (sampleSendingDepartment == null) {
                JsfUtil.addErrorMessage("The sending Department is Empty.");
                return;
            }

            if (selectedSampleDtos == null || selectedSampleDtos.isEmpty()) {
                JsfUtil.addErrorMessage("No samples selected");
                return;
            }

            List<PatientSample> canSentSamples = new ArrayList<>();

            for (SampleDTO dto : selectedSampleDtos) {
                if (dto.getBillCanceled()) {
                    JsfUtil.addErrorMessage("This Bill is Already Cancel");
                    return;
                }
                if (dto.getStatus() != PatientInvestigationStatus.SAMPLE_COLLECTED) {
                    JsfUtil.addErrorMessage("There are samples which are yet to collect. Please select them and click the sent to lab button again");
                    return;
                }
                if (dto.getStatus() == PatientInvestigationStatus.SAMPLE_COLLECTED) {
                    PatientSample sample = patientSampleFacade.findWithoutCache(dto.getSampleId());

                    if (sample == null) {
                        JsfUtil.addErrorMessage("Error in Sample");
                        return;
                    }
                    canSentSamples.add(sample);
                }
            }

            if (canSentSamples.isEmpty()) {
                JsfUtil.addErrorMessage("There are no suitable samples to send from the selected samples.");
                return;
            }

            listingEntity = ListingEntity.PATIENT_SAMPLES;

            Map<Long, PatientInvestigation> samplePtixs = new HashMap<>();
            Map<Long, Bill> sampleBills = new HashMap<>();

            // Process each selected patient sample
            for (PatientSample ps : canSentSamples) {
                ps.setSampleTransportedToLabByStaff(sampleTransportedToLabByStaff);
                ps.setSampleSent(true);
                ps.setDepartment(sessionController.getDepartment());
                ps.setSampleSentBy(sessionController.getLoggedUser());
                ps.setSampleSentAt(new Date());
                ps.setSampleSentToInstitution(sampleSendingDepartment.getInstitution());
                ps.setSampleSentToDepartment(sampleSendingDepartment);
                ps.setStatus(PatientInvestigationStatus.SAMPLE_SENT);
                patientSampleFacade.edit(ps);

                // Retrieve and store PatientInvestigations by unique ID to avoid duplicates
                for (PatientInvestigation pi : patientInvestigationController.getPatientInvestigationsBySample(ps)) {
                    samplePtixs.putIfAbsent(pi.getId(), pi);
                }
            }

            // Update PatientInvestigations and store associated Bills by unique ID to avoid duplicates
            for (PatientInvestigation tptix : samplePtixs.values()) {
                tptix.setSampleSent(true);
                tptix.setSampleTransportedToLabByStaff(sampleTransportedToLabByStaff);
                tptix.setSampleSentAt(new Date());
                tptix.setSampleSentBy(sessionController.getLoggedUser());
                tptix.setStatus(PatientInvestigationStatus.SAMPLE_SENT);
                patientInvestigationFacade.edit(tptix);
                sampleBills.putIfAbsent(tptix.getBillItem().getBill().getId(), tptix.getBillItem().getBill());
            }

            // Update Bills
            for (Bill tb : sampleBills.values()) {
                tb.setStatus(PatientInvestigationStatus.SAMPLE_SENT);
                billFacade.edit(tb);
            }

            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                for (PatientSample ps : canSentSamples) {
                    for (PatientInvestigation pi : patientInvestigationController.getPatientInvestigationsBySample(ps)) {
                        if (sampleSendingDepartment.getDepartmentType() == DepartmentType.Lab) {
                            labTestHistoryController.addSampleInternalLabSentHistory(pi, ps, sampleTransportedToLabByStaff, sessionController.getDepartment(), sampleSendingDepartment);
                        } else {
                            labTestHistoryController.addSampleOutLabSentHistory(pi, ps, sampleTransportedToLabByStaff, sessionController.getDepartment(), sampleSendingDepartment);
                        }
                    }
                }
            }

            sampleTransportedToLabByStaff = null;
            reloadSampleDTOList();
            selectedSampleDtos = new ArrayList<>();
            JsfUtil.addSuccessMessage("Selected Samples Sent to Lab");
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.sendDTOSamplesToLab", sessionController.getLoggedUser());
    }

    @Deprecated
    public void receiveSamplesAtLab() {
        reportTimerController.trackReportExecution(() -> {
            if (selectedPatientSamples == null || selectedPatientSamples.isEmpty()) {
                JsfUtil.addErrorMessage("No samples selected");
                return;
            }

            List<PatientSample> canReciveSamples = new ArrayList<>();

            for (PatientSample ps : selectedPatientSamples) {
                if (ps.getBill().isCancelled()) {
                    JsfUtil.addErrorMessage("This Bill is Already Cancel");
                    return;
                }
                if (ps.getStatus() == PatientInvestigationStatus.SAMPLE_SENT) {
                    canReciveSamples.add(ps);
                }
            }

            if (canReciveSamples.isEmpty()) {
                JsfUtil.addErrorMessage("There are no suitable samples to send from the selected samples.");
                return;
            }

            listingEntity = ListingEntity.PATIENT_SAMPLES;

            Map<Long, PatientInvestigation> receivedPtixs = new HashMap<>();
            Map<Long, Bill> receivedBills = new HashMap<>();

            // Update sample details and collect associated patient investigations
            for (PatientSample ps : canReciveSamples) {
                ps.setSampleReceivedAtLab(true);
                ps.setSampleReceiverAtLab(sessionController.getLoggedUser());
                ps.setSampleReceivedAtLabDepartment(sessionController.getDepartment());
                ps.setSampleReceivedAtLabInstitution(sessionController.getInstitution());
                ps.setSampleReceivedAtLabAt(new Date());
                ps.setStatus(PatientInvestigationStatus.SAMPLE_ACCEPTED);
                patientSampleFacade.edit(ps);

                // Retrieve and store PatientInvestigations by unique ID to avoid duplicates
                for (PatientInvestigation pi : patientInvestigationController.getPatientInvestigationsBySample(ps)) {
                    receivedPtixs.putIfAbsent(pi.getId(), pi);
                }
            }

            // Update patient investigations and collect associated bills
            for (PatientInvestigation tptix : receivedPtixs.values()) {
                tptix.setSampleAccepted(true);
                tptix.setSampleAcceptedAt(new Date());
                tptix.setSampleAcceptedBy(sessionController.getLoggedUser());
                tptix.setReceived(true);
                tptix.setReceivedAt(new Date());
                tptix.setReceiveDepartment(sessionController.getDepartment());
                tptix.setReceiveInstitution(sessionController.getInstitution());
                tptix.setStatus(PatientInvestigationStatus.SAMPLE_ACCEPTED);
                patientInvestigationFacade.edit(tptix);
                receivedBills.putIfAbsent(tptix.getBillItem().getBill().getId(), tptix.getBillItem().getBill());
            }

            // Update bills status
            for (Bill tb : receivedBills.values()) {
                tb.setStatus(PatientInvestigationStatus.SAMPLE_ACCEPTED);
                billFacade.edit(tb);
            }

            JsfUtil.addSuccessMessage("Selected Samples Are Received at Lab");
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.receiveSamplesAtLab", sessionController.getLoggedUser());
    }

    public void receiveDTOSamplesAtLab() {
        reportTimerController.trackReportExecution(() -> {
            if (selectedSampleDtos == null || selectedSampleDtos.isEmpty()) {
                JsfUtil.addErrorMessage("No samples selected");
                return;
            }

            List<PatientSample> canReciveSamples = new ArrayList<>();

            for (SampleDTO dto : selectedSampleDtos) {
                if (dto.getBillCanceled()) {
                    JsfUtil.addErrorMessage("This Bill is Already Cancel");
                    return;
                }
                if (dto.getStatus() == PatientInvestigationStatus.SAMPLE_SENT) {
                    PatientSample sample = patientSampleFacade.findWithoutCache(dto.getSampleId());

                    if (sample == null) {
                        JsfUtil.addErrorMessage("Error in Sample");
                        return;
                    }
                    canReciveSamples.add(sample);
                }
            }

            if (canReciveSamples.isEmpty()) {
                JsfUtil.addErrorMessage("There are no suitable samples to send from the selected samples.");
                return;
            }

            listingEntity = ListingEntity.PATIENT_SAMPLES;

            Map<Long, PatientInvestigation> receivedPtixs = new HashMap<>();
            Map<Long, Bill> receivedBills = new HashMap<>();

            // Update sample details and collect associated patient investigations
            for (PatientSample ps : canReciveSamples) {
                ps.setSampleReceivedAtLab(true);
                ps.setSampleReceiverAtLab(sessionController.getLoggedUser());
                ps.setSampleReceivedAtLabDepartment(sessionController.getDepartment());
                ps.setSampleReceivedAtLabInstitution(sessionController.getInstitution());
                ps.setSampleReceivedAtLabAt(new Date());
                ps.setStatus(PatientInvestigationStatus.SAMPLE_ACCEPTED);
                patientSampleFacade.edit(ps);

                // Retrieve and store PatientInvestigations by unique ID to avoid duplicates
                for (PatientInvestigation pi : patientInvestigationController.getPatientInvestigationsBySample(ps)) {
                    receivedPtixs.putIfAbsent(pi.getId(), pi);
                }
            }

            // Update patient investigations and collect associated bills
            for (PatientInvestigation tptix : receivedPtixs.values()) {
                tptix.setSampleAccepted(true);
                tptix.setSampleAcceptedAt(new Date());
                tptix.setSampleAcceptedBy(sessionController.getLoggedUser());
                tptix.setReceived(true);
                tptix.setReceivedAt(new Date());
                tptix.setReceiveDepartment(sessionController.getDepartment());
                tptix.setReceiveInstitution(sessionController.getInstitution());
                tptix.setStatus(PatientInvestigationStatus.SAMPLE_ACCEPTED);
                patientInvestigationFacade.edit(tptix);
                receivedBills.putIfAbsent(tptix.getBillItem().getBill().getId(), tptix.getBillItem().getBill());
            }

            // Update bills status
            for (Bill tb : receivedBills.values()) {
                tb.setStatus(PatientInvestigationStatus.SAMPLE_ACCEPTED);
                billFacade.edit(tb);
            }

            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                for (PatientSample ps : canReciveSamples) {
                    for (PatientInvestigation pi : patientInvestigationController.getPatientInvestigationsBySample(ps)) {
                        labTestHistoryController.addSampleReceiveHistory(pi, ps);
                    }
                }
            }

            reloadSampleDTOList();
            selectedSampleDtos = new ArrayList<>();
            JsfUtil.addSuccessMessage("Selected Samples Are Received at Lab");
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.receiveDTOSamplesAtLab", sessionController.getLoggedUser());
    }

    public boolean canCancelSampleCollection(PatientSample ps) {
        return webUserController.hasPrivilege("LabRevertSample")
                && labSampleLockService.canCancelSampleCollection(ps);
    }

    /**
     * Cheap row-level check for the dashboard table (no queries): privilege
     * plus collected and not cancelled according to the row data.
     */
    public boolean canCancelSampleCollectionDto(SampleDTO dto) {
        return dto != null
                && webUserController.hasPrivilege("LabRevertSample")
                && Boolean.TRUE.equals(dto.getSampleCollected())
                && !Boolean.TRUE.equals(dto.getCancelled());
    }

    /**
     * Cancels the collection of the samples selected on the dashboard
     * (selectedSampleDtos), using sampleCollectionCancelReason.
     */
    public void cancelSampleCollection() {
        if (!webUserController.hasPrivilege("LabRevertSample")) {
            JsfUtil.addErrorMessage("You do not have the 'Lab Revert Sample' privilege.");
            return;
        }
        if (selectedSampleDtos == null || selectedSampleDtos.isEmpty()) {
            JsfUtil.addErrorMessage("No samples selected");
            return;
        }
        if (sampleCollectionCancelReason == null || sampleCollectionCancelReason.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter a reason for cancelling the sample collection.");
            return;
        }
        int done = 0;
        for (SampleDTO dto : selectedSampleDtos) {
            PatientSample ps = dto.getSampleId() == null ? null : patientSampleFacade.find(dto.getSampleId());
            String error = labSampleLockService.cancelSampleCollection(ps, sessionController.getLoggedUser(), sampleCollectionCancelReason);
            if (error != null) {
                JsfUtil.addErrorMessage(error);
                continue;
            }
            done++;
        }
        listingEntity = ListingEntity.PATIENT_SAMPLES;
        if (done > 0) {
            reloadSampleDTOList();
            selectedSampleDtos = new ArrayList<>();
            sampleCollectionCancelReason = null;
            JsfUtil.addSuccessMessage("Sample collection cancelled for " + done + " sample(s).");
        }
    }

    public String getSampleCollectionCancelReason() {
        return sampleCollectionCancelReason;
    }

    public void setSampleCollectionCancelReason(String sampleCollectionCancelReason) {
        this.sampleCollectionCancelReason = sampleCollectionCancelReason;
    }

    public void rejectSamples() {
        reportTimerController.trackReportExecution(() -> {
            if ((selectedPatientSamples == null || selectedPatientSamples.isEmpty())
                    && selectedSampleDtos != null && !selectedSampleDtos.isEmpty()) {
                // The dashboard sample table selects SampleDTO rows, not PatientSample entities.
                // Delegate to the Sample Management rejection so the same eligibility checks
                // (cancelled bill, refunded test, report exists, department, reason) apply.
                List<PatientSample> samples = new ArrayList<>();
                for (SampleDTO dto : selectedSampleDtos) {
                    PatientSample ps = dto.getSampleId() == null ? null : patientSampleFacade.find(dto.getSampleId());
                    if (ps != null) {
                        samples.add(ps);
                    }
                }
                patientInvestigationController.setSelectedPatientSamples(samples);
                patientInvestigationController.setSampleRejectionComment(sampleRejectionComment);
                patientInvestigationController.rejectSamples();
                sampleRejectionComment = "";
                listingEntity = ListingEntity.PATIENT_SAMPLES;
                // reloadSampleDTOList() refreshes only the selected rows, so clear the selection afterwards.
                reloadSampleDTOList();
                selectedSampleDtos = new ArrayList<>();
                return;
            }
            if (selectedPatientSamples == null || selectedPatientSamples.isEmpty()) {
                JsfUtil.addErrorMessage("No samples selected");
                return;
            }
            listingEntity = ListingEntity.PATIENT_SAMPLES;

            Map<Long, PatientInvestigation> rejectedPtixs = new HashMap<>();
            Map<Long, Bill> affectedBills = new HashMap<>();

            // Update sample rejection details and gather associated patient investigations
            for (PatientSample ps : selectedPatientSamples) {
                ps.setSampleReceivedAtLabComments(sampleRejectionComment);
                ps.setSampleRejected(true);
                ps.setSampleRejectedAt(new Date());
                ps.setSampleRejectedBy(sessionController.getLoggedUser());
                ps.setStatus(PatientInvestigationStatus.SAMPLE_REJECTED);
                patientSampleFacade.edit(ps);
                sampleRejectionComment = "";

                // Retrieve and store PatientInvestigations by unique ID to avoid duplicates
                for (PatientInvestigation pi : patientInvestigationController.getPatientInvestigationsBySample(ps)) {
                    rejectedPtixs.putIfAbsent(pi.getId(), pi);
                }
            }

            // Update patient investigations and gather associated bills
            for (PatientInvestigation tptix : rejectedPtixs.values()) {
                tptix.setSampleRejected(true);
                tptix.setSampleRejectedAt(new Date());
                tptix.setSampleRejectedBy(sessionController.getLoggedUser());
                tptix.setStatus(PatientInvestigationStatus.SAMPLE_REJECTED);
                patientInvestigationFacade.edit(tptix);
                affectedBills.putIfAbsent(tptix.getBillItem().getBill().getId(), tptix.getBillItem().getBill());
            }

            // Update bills status accordingly
            for (Bill tb : affectedBills.values()) {
                tb.setStatus(PatientInvestigationStatus.SAMPLE_REJECTED);
                billFacade.edit(tb);
            }

            for (PatientInvestigation rpi : rejectedPtixs.values()) {
                if (labSampleLockService.allSamplesRejected(rpi)) {
                    rpi.setSampleCollected(false);
                    rpi.setCollected(false);
                    patientInvestigationFacade.edit(rpi);
                }
            }

            JsfUtil.addSuccessMessage("Selected Samples Are Rejected");
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.rejectSamples", sessionController.getLoggedUser());
    }

    @Deprecated
    public void navigateToSamplesFromSelectedBill(Bill bill) {
        reportTimerController.trackReportExecution(() -> {
            patientSamples = new ArrayList<>();
            listingEntity = ListingEntity.PATIENT_SAMPLES;
            String jpql;
            Map<String, Object> params = new HashMap<>();

            jpql = "SELECT ps "
                    + "FROM PatientSample ps "
                    + "JOIN ps.bill b "
                    + "WHERE ps.retired = :ret "
                    + " and ps.bill =:bill ";

            jpql += " ORDER BY ps.id DESC";

            params.put("ret", false);
            params.put("bill", bill);

            patientSamples = patientSampleFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);

            selectAll = false;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.navigateToSamplesFromSelectedBill", sessionController.getLoggedUser());

    }

    public void navigateToDTOSamplesFromSelectedBill(Bill bill) {
        reportTimerController.trackReportExecution(() -> {
            sampleDtos = new ArrayList<>();
            listingEntity = ListingEntity.PATIENT_SAMPLES;
            String jpql;
            Map<String, Object> params = new HashMap<>();

            jpql = "SELECT new com.divudi.core.data.dto.SampleDTO( "
                    + " COALESCE(ps.id, 0), "
                    + " COALESCE(ps.tube.name, ''), "
                    + " COALESCE(ps.bill.deptId, ''), "
                    + " ps.bill.createdAt, "
                    + " COALESCE(ps.bill.patient.id, 0 ), "
                    + " ps.bill.patient.person.title,"
                    + " COALESCE(ps.bill.patient.person.name, ''), "
                    + " ps.bill.patient.person.dob, "
                    + " COALESCE(ps.bill.patient.person.sex, ''), "
                    + " COALESCE(ps.bill.patient.person.mobile, ''), "
                    + " COALESCE(ps.bill.ipOpOrCc, ''), "
                    + " ps.status, "
                    + " ps.bill.cancelled, "
                    + " ps.createdAt, "
                    + " ps.barcodeGenerated, "
                    + " ps.barcodeGeneratedAt, "
                    + " ps.sampleCollected, "
                    + " ps.sampleCollectedAt, "
                    + " ps.sampleSent, "
                    + " ps.sampleSentAt, "
                    + " ps.sampleReceivedAtLab, "
                    + " ps.sampleReceivedAtLabAt, "
                    + " ps.cancelled, "
                    + " ps.cancelledAt, "
                    + " ps.sampleRejected, "
                    + " ps.sampleRejectedAt "
                    + " )"
                    + " FROM PatientSample ps "
                    + " JOIN ps.bill b "
                    + " WHERE ps.retired = :ret "
                    + " and ps.bill =:bill ";

            jpql += " ORDER BY ps.id DESC";

            params.put("ret", false);
            params.put("bill", bill);

            sampleDtos = (List<SampleDTO>) patientSampleFacade.findLightsByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP);

            selectAll = false;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.navigateToDTOSamplesFromSelectedBill", sessionController.getLoggedUser());

    }

    @Deprecated
    public void searchPatientInvestigations() {
        reportTimerController.trackReportExecution(() -> {
            items = new ArrayList();

            if (sampleId != null) {
                try {
                    Long id = Long.valueOf(sampleId);
                    searchPatientInvestigationsWithSampleId(id);
                } catch (NumberFormatException e) {
                    searchPatientInvestigationsWithoutSampleId();
                }
            } else {
                searchPatientInvestigationsWithoutSampleId();
            }
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPatientInvestigations", sessionController.getLoggedUser());
    }

    private List<PatientInvestigationDTO> investigationDTO;

    public void searchDTOPatientInvestigations() {
        reportTimerController.trackReportExecution(() -> {
            investigationDTO = new ArrayList();

            if (sampleId != null) {
                try {
                    Long id = Long.valueOf(sampleId);
                    //searchPatientInvestigationsWithSampleId(id);
                } catch (NumberFormatException e) {
                    searchPatientInvestigationsDTOWithoutSampleId();
                }
            } else {
                searchPatientInvestigationsDTOWithoutSampleId();
            }
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPatientInvestigations", sessionController.getLoggedUser());
    }

    public void searchPatientInvestigationsWithSampleId(Long sampleID) {
        reportTimerController.trackReportExecution(() -> {
            listingEntity = ListingEntity.PATIENT_INVESTIGATIONS;
            String jpql;
            Map<String, Object> params = new HashMap<>();

            // Query PatientSampleComponent to get PatientInvestigations
            jpql = "SELECT i "
                    + "FROM PatientSampleComponant psc "
                    + " join psc.patientInvestigation i "
                    + " WHERE psc.retired = :ret "
                    + " AND psc.patientSample.id LIKE :sampleId "
                    + " AND i.billItem.bill.createdAt BETWEEN :fd AND :td "
                    + " AND i.retired = :ret ";

            params.put("ret", false);
            params.put("sampleId", "%" + sampleID + "%");
            params.put("fd", getFromDate());
            params.put("td", getToDate());

            if (billNo != null && !billNo.trim().isEmpty()) {
                jpql += " AND i.billItem.bill.deptId LIKE :billNo";
                params.put("billNo", "%" + getBillNo().trim() + "%");
            }

            if (bhtNo != null && !bhtNo.trim().isEmpty()) {
                jpql += " AND i.billItem.bill.patientEncounter is not null AND i.billItem.bill.patientEncounter.bhtNo LIKE :bht";
                params.put("bht", "%" + getBhtNo().trim() + "%");
            }

            if (orderedInstitution != null) {
                jpql += " AND i.billItem.bill.institution = :orderedInstitution ";
                params.put("orderedInstitution", getOrderedInstitution());
            }

            if (orderedDepartment != null) {
                jpql += " AND i.billItem.bill.department = :orderedDepartment ";
                params.put("orderedDepartment", getOrderedDepartment());
            }

            if (performingInstitution != null) {
                jpql += " AND i.performInstitution = :performingInstitution ";
                params.put("performingInstitution", getPerformingInstitution());
            }

            if (performingDepartment != null) {
                jpql += " AND i.performDepartment = :performingDepartment ";
                params.put("performingDepartment", getPerformingDepartment());
            }

            if (collectionCenter != null) {
                jpql += " AND (i.billItem.bill.collectingCentre = :collectionCenter OR i.billItem.bill.fromInstitution = :collectionCenter) ";
                params.put("collectionCenter", getCollectionCenter());
            }

            if (route != null) {
                jpql += " AND (i.billItem.bill.collectingCentre.route = :route OR i.billItem.bill.fromInstitution.route = :route) ";
                params.put("route", getRoute());
            }

            if (patientName != null && !patientName.trim().isEmpty()) {
                jpql += " AND i.billItem.bill.patient.person.name LIKE :patientName ";
                params.put("patientName", "%" + getPatientName().trim() + "%");
            }

            if (type != null && !type.trim().isEmpty()) {
                jpql += " AND i.billItem.bill.ipOpOrCc = :tp ";
                params.put("tp", getType().trim());
            }

            if (referringDoctor != null) {
                jpql += " AND i.billItem.bill.referringDoctor = :referringDoctor ";
                params.put("referringDoctor", getReferringDoctor());
            }

            if (investigationName != null && !investigationName.trim().isEmpty()) {
                jpql += " AND i.billItem.item.name like :investigation ";
                params.put("investigation", "%" + investigationName.trim() + "%");
            }

            if (patientInvestigationStatus != null) {
                jpql += " AND i.status = :patientInvestigationStatus ";
                params.put("patientInvestigationStatus", getPatientInvestigationStatus());
            }

            jpql += " ORDER BY i.id DESC";

            params.put("ret", false);

            items = patientInvestigationFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPatientInvestigationsWithSampleId", sessionController.getLoggedUser());
    }

    @Deprecated
    public void searchPatientInvestigationsWithoutSampleId() {
        reportTimerController.trackReportExecution(() -> {
            listingEntity = ListingEntity.PATIENT_INVESTIGATIONS;
            String jpql;
            Map<String, Object> params = new HashMap<>();

            jpql = "SELECT i "
                    + " FROM PatientInvestigation i "
                    + " WHERE i.retired = :ret "
                    + " AND i.billItem.bill.createdAt BETWEEN :fd AND :td ";
            params.put("fd", getFromDate());
            params.put("td", getToDate());

            if (billNo != null && !billNo.trim().isEmpty()) {
                jpql += " AND i.billItem.bill.deptId LIKE :billNo";
                params.put("billNo", "%" + getBillNo().trim() + "%");
            }

            if (bhtNo != null && !bhtNo.trim().isEmpty()) {
                jpql += " AND i.billItem.bill.patientEncounter is not null AND i.billItem.bill.patientEncounter.bhtNo LIKE :bht";
                params.put("bht", "%" + getBhtNo().trim() + "%");
            }

            if (orderedInstitution != null) {
                jpql += " AND i.billItem.bill.institution = :orderedInstitution ";
                params.put("orderedInstitution", getOrderedInstitution());
            }

            if (orderedDepartment != null) {
                jpql += " AND i.billItem.bill.department = :orderedDepartment ";
                params.put("orderedDepartment", getOrderedDepartment());
            }

            if (performingInstitution != null) {
                jpql += " AND i.performInstitution = :peformingInstitution ";
                params.put("peformingInstitution", getPerformingInstitution());
            }

            if (performingDepartment != null) {
                jpql += " AND i.performDepartment = :peformingDepartment ";
                params.put("peformingDepartment", getPerformingDepartment());
            }

            if (collectionCenter != null) {
                jpql += " AND (i.billItem.bill.collectingCentre = :collectionCenter OR i.billItem.bill.fromInstitution = :collectionCenter) ";
                params.put("collectionCenter", getCollectionCenter());
            }

            if (route != null) {
                jpql += " AND (i.billItem.bill.collectingCentre.route = :route OR i.billItem.bill.fromInstitution.route = :route) ";
                params.put("route", getRoute());
            }

            if (patientName != null && !patientName.trim().isEmpty()) {
                jpql += " AND i.billItem.bill.patient.person.name LIKE :patientName ";
                params.put("patientName", "%" + getPatientName().trim() + "%");
            }

            if (type != null && !type.trim().isEmpty()) {
                jpql += " AND i.billItem.bill.ipOpOrCc = :tp ";
                params.put("tp", getType().trim());
            }

            if (referringDoctor != null) {
                jpql += " AND i.billItem.bill.referringDoctor = :referringDoctor ";
                params.put("referringDoctor", getReferringDoctor());
            }

            if (investigationName != null && !investigationName.trim().isEmpty()) {
                jpql += " AND i.billItem.item.name like :investigation ";
                params.put("investigation", "%" + investigationName.trim() + "%");
            }

            if (patientInvestigationStatus != null) {
                jpql += " AND i.status = :patientInvestigationStatus ";
                params.put("patientInvestigationStatus", getPatientInvestigationStatus());
            }

            jpql += " ORDER BY i.id DESC";

            params.put("ret", false);

            items = patientInvestigationFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPatientInvestigationsWithoutSampleId", sessionController.getLoggedUser());
    }

    public void searchPatientInvestigationsDTOWithoutSampleId() {
        reportTimerController.trackReportExecution(() -> {
            listingEntity = ListingEntity.PATIENT_INVESTIGATIONS;
            String jpql;
            Map<String, Object> params = new HashMap<>();

            jpql = "SELECT new com.divudi.core.data.dto.PatientInvestigationDTO( "
                    + " COALESCE(i.id, 0), "
                    + " COALESCE(i.billItem.item.name, ''), "
                    + " i.billItem.priority, "
                    + " COALESCE(i.billItem.bill.deptId, ''), "
                    + " i.billItem.bill.createdAt, "
                    + " COALESCE(i.billItem.bill.patient.id, 0 ), "
                    + " i.billItem.bill.patient.person.title,"
                    + " COALESCE(i.billItem.bill.patient.person.name, ''), "
                    + " i.billItem.bill.patient.person.dob, "
                    + " COALESCE(i.billItem.bill.patient.person.sex, ''), "
                    + " COALESCE(i.billItem.bill.patient.person.mobile, ''), "
                    + " COALESCE(i.billItem.bill.ipOpOrCc, ''), "
                    + " i.status, "
                    + " i.billItem.bill.cancelled, "
                    + " i.billItem.refunded, "
                    + " i.sampleAccepted, "
                    + " COALESCE(i.billItem.bill.institution.name, ''), "
                    + " COALESCE(i.billItem.bill.department.name, '') "
                    + " )"
                    + " FROM PatientInvestigation i "
                    + " WHERE i.retired = :ret "
                    + " AND i.billItem.bill.createdAt BETWEEN :fd AND :td ";
            params.put("fd", getFromDate());
            params.put("td", getToDate());

            if (billNo != null && !billNo.trim().isEmpty()) {
                jpql += " AND COALESCE(i.billItem.bill.deptId, '') LIKE :billNo";
                params.put("billNo", "%" + getBillNo().trim() + "%");
            }

            if (bhtNo != null && !bhtNo.trim().isEmpty()) {
                jpql += " AND i.billItem.bill.patientEncounter is not null AND COALESCE(i.billItem.bill.patientEncounter.bhtNo, '') LIKE :bht";
                params.put("bht", "%" + getBhtNo().trim() + "%");
            }

            if (orderedInstitution != null) {
                jpql += " AND i.billItem.bill.institution = :orderedInstitution ";
                params.put("orderedInstitution", getOrderedInstitution());
            }

            if (orderedDepartment != null) {
                jpql += " AND i.billItem.bill.department = :orderedDepartment ";
                params.put("orderedDepartment", getOrderedDepartment());
            }

            if (performingInstitution != null) {
                jpql += " AND i.performInstitution = :peformingInstitution ";
                params.put("peformingInstitution", getPerformingInstitution());
            }

            if (performingDepartment != null) {
                jpql += " AND i.performDepartment = :peformingDepartment ";
                params.put("peformingDepartment", getPerformingDepartment());
            }

            if (collectionCenter != null) {
                jpql += " AND (i.billItem.bill.collectingCentre = :collectionCenter OR i.billItem.bill.fromInstitution = :collectionCenter) ";
                params.put("collectionCenter", getCollectionCenter());
            }

            if (route != null) {
                jpql += " AND (i.billItem.bill.collectingCentre.route = :route OR i.billItem.bill.fromInstitution.route = :route) ";
                params.put("route", getRoute());
            }

            if (patientName != null && !patientName.trim().isEmpty()) {
                jpql += " AND COALESCE(i.billItem.bill.patient.person.name, '') LIKE :patientName ";
                params.put("patientName", "%" + getPatientName().trim() + "%");
            }

            if (type != null && !type.trim().isEmpty()) {
                jpql += " AND i.billItem.bill.ipOpOrCc = :tp ";
                params.put("tp", getType().trim());
            }

            if (referringDoctor != null) {
                jpql += " AND i.billItem.bill.referringDoctor = :referringDoctor ";
                params.put("referringDoctor", getReferringDoctor());
            }

            if (investigationName != null && !investigationName.trim().isEmpty()) {
                jpql += " AND COALESCE(i.billItem.item.name, '') like :investigation ";
                params.put("investigation", "%" + investigationName.trim() + "%");
            }

            if (patientInvestigationStatus != null) {
                jpql += " AND i.status = :patientInvestigationStatus ";
                params.put("patientInvestigationStatus", getPatientInvestigationStatus());
            }
            if (priority != null) {
                jpql += " AND i.billItem.priority = :priority ";
                params.put("priority", priority);
            }

            jpql += " ORDER BY i.id DESC";

            params.put("ret", false);

            investigationDTO = (List<PatientInvestigationDTO>) patientInvestigationFacade.findLightsByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP);

        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPatientInvestigationsDTOWithoutSampleId", sessionController.getLoggedUser());
    }

    public List<Long> getPatientSampleComponentsByInvestigation(PatientInvestigation patientInvestigation) {

        List<Long> sampleIds = new ArrayList();
        String jpql = "SELECT psc.patientSample.id "
                + " FROM PatientSampleComponant psc "
                + " WHERE psc.retired=:retired "
                + " AND psc.patientInvestigation=:patientInvestigation";
        Map<String, Object> params = new HashMap<>();
        params.put("retired", false);  // Assuming you want only non-retired records
        params.put("patientInvestigation", patientInvestigation);
        sampleIds = patientSampleComponantFacade.findLongList(jpql, params);
        return sampleIds;
    }

    public List<Long> getPatientSampleComponentsByInvestigation(Long patientInvestigationId) {
        PatientInvestigation pi = patientInvestigationFacade.findWithoutCache(patientInvestigationId);
        List<Long> sampleIds = new ArrayList();
        if (pi == null) {
            return sampleIds;
        } else {
            sampleIds = getPatientSampleComponentsByInvestigation(pi);
            return sampleIds;
        }
    }

    public List<PatientReportLight> patientReports(Long patientInvestigationId) {
        String jpql = "SELECT new com.divudi.core.data.PatientReportLight("
                + " r.id, r.approved, r.printComplete, r.handoverComplete, r.sendSMSComplete, r.sendEmailComplete, r.reportType, r.qrCodeContentsLink)"
                + " from PatientReport r "
                + " where r.patientInvestigation.id=:piId"
                + " and r.retired = :ret ";
        Map params = new HashMap();
        params.put("piId", patientInvestigationId);
        params.put("ret", false);
        return patientReportFacade.findLightsByJpql(jpql, params);
    }

    @Deprecated
    public List<PatientReportLight> patientReports(PatientInvestigation pi) {
        String jpql = "SELECT new com.divudi.core.data.PatientReportLight("
                + " r.id, r.approved, r.printed, r.reportType, r.qrCodeContentsLink)"
                + " from PatientReport r "
                + " where r.patientInvestigation=:pi"
                + " and r.retired = :ret ";
        Map params = new HashMap();
        params.put("pi", pi);
        params.put("ret", false);
        return patientReportFacade.findLightsByJpql(jpql, params);
    }

    @Deprecated
    public boolean hasPatientReports(PatientInvestigation pi) {
        String jpql = "SELECT r"
                + " from PatientReport r "
                + " where r.patientInvestigation=:pi"
                + " and r.retired = :ret ";
        Map params = new HashMap();
        params.put("pi", pi);
        params.put("ret", false);
        PatientReport pr = patientReportFacade.findFirstByJpql(jpql, params);

        if (pr == null) {
            return false;
        } else {
            return true;
        }
    }

    public boolean hasPatientReports(Long patientInvestigationId) {
        String jpql = "SELECT r"
                + " from PatientReport r "
                + " where r.patientInvestigation.id=:piId"
                + " and r.retired = :ret ";
        Map params = new HashMap();
        params.put("piId", patientInvestigationId);
        params.put("ret", false);
        PatientReport pr = patientReportFacade.findFirstByJpql(jpql, params);

        if (pr == null) {
            return false;
        } else {
            return true;
        }
    }

    public void removePatientReport(Long patientReportID) {
        reportTimerController.trackReportExecution(() -> {
            PatientReport currentPatientReport = patientReportFacade.find(patientReportID);

            if (currentPatientReport == null) {
                JsfUtil.addErrorMessage("No Patient Report");
                return;
            }
            if (comment == null || comment.trim().isEmpty()) {
                JsfUtil.addErrorMessage("Add Comment");
                return;
            }

            currentPatientReport.setRetireComments(comment);
            currentPatientReport.setRetired(Boolean.TRUE);
            currentPatientReport.setRetiredAt(Calendar.getInstance().getTime());
            currentPatientReport.setRetirer(sessionController.getLoggedUser());

            if (currentPatientReport.getReportType() == ReportType.UPLOAD) {
                Upload currentReportUpload = patientReportUploadController.loadUploads(currentPatientReport);

                if (currentReportUpload != null) {
                    currentReportUpload.setRetireComments(comment);
                    currentReportUpload.setRetired(true);
                    currentReportUpload.setRetiredAt(new Date());
                    currentReportUpload.setRetirer(sessionController.getLoggedUser());
                    uploadFacade.edit(currentReportUpload);
                }
            }

            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                labTestHistoryController.addReportRemoveHistory(currentPatientReport.getPatientInvestigation(), currentPatientReport, comment);
            }

            patientReportFacade.edit(currentPatientReport);
            comment = null;
            JsfUtil.addSuccessMessage("Successfully Removed");
            searchPatientReports();
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.removePatientReport", sessionController.getLoggedUser());
    }

    private Staff labReportReceivingStaff;

    public void addViewReportHistory(Long reportID) {
        if (reportID == null) {
            JsfUtil.addErrorMessage("Error in Report ID");
            return;
        }
        PatientReport currenrReport = patientReportFacade.findWithoutCache(reportID);

        if (currenrReport.getApproved()) {
            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                if (configOptionApplicationController.getBooleanValueByKey("Need to record the history of viewing lab reports.", false)) {
                    labTestHistoryController.addReportViewHistory(currenrReport.getPatientInvestigation(), currenrReport);
                }
            }
        }
    }

    public void addReportPrintHistory(Long reportID) {
        if (reportID == null) {
            JsfUtil.addErrorMessage("Error in Report ID");
            return;
        }

        PatientReport currentReport = patientReportFacade.findWithoutCache(reportID);

        if (currentReport == null) {
            JsfUtil.addErrorMessage("Report not found");
            return;
        }

        if (!currentReport.getPrintComplete()) {
            currentReport.setPrintComplete(true);
            patientReportFacade.edit(currentReport);
        }

        if (currentReport.getApproved()) {
            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                if (configOptionApplicationController.getBooleanValueByKey("Need to record the history of printing lab reports.", false)) {
                    labTestHistoryController.addReportPrintHistory(currentReport.getPatientInvestigation(), currentReport);
                }
            }
        }
    }

    public void addPrintBarcodeHistory() {

        for (BillBarcode bCode : billBarcodes) {
            if(bCode == null || bCode.getBill() == null){
                continue;
            }
            
            List<PatientSampleComponant> list = patientInvestigationController.getPatientSampleComponentsByBill(bCode.getBill());
            
            if(list == null || list.isEmpty()){
                continue;
            }
            
            for (PatientSampleComponant componant : list) {
                if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                    if (configOptionApplicationController.getBooleanValueByKey("Need to record the history of Barcode Print.", false)) {
                        labTestHistoryController.addPrintBarcodeHistory(componant.getPatientInvestigation(), componant.getPatientSample());
                    }
                }
            }

        }
    }

    public void addIssueHistory() {
        PatientReport pt = patientReportFacade.findWithoutCache(patientReportController.getCurrentPatientReport().getId());
        if (pt == null) {
            JsfUtil.addErrorMessage("Error in Report ID");
            return;
        }

        Staff handedOverTo = reportHandoverStaff;
        boolean inward = pt.getPatientInvestigation() != null
                && pt.getPatientInvestigation().getBillItem() != null
                && pt.getPatientInvestigation().getBillItem().getBill() != null
                && pt.getPatientInvestigation().getBillItem().getBill().getPatientEncounter() != null;
        if (inward && handedOverTo == null) {
            // Validate before marking the handover complete, so a failed handover is not recorded.
            JsfUtil.addErrorMessage("Staff is Missing.");
            return;
        }

        if (!pt.getHandoverComplete()) {
            pt.setHandoverComplete(true);
            patientReportFacade.edit(pt);
        }

        addReportIssueHistory(pt.getId(), handedOverTo);
        reportHandoverStaff = null;
        if (inward) {
            String staffName = handedOverTo.getPerson() != null ? handedOverTo.getPerson().getNameWithTitle() : null;
            JsfUtil.addSuccessMessage(staffName != null && !staffName.trim().isEmpty()
                    ? "Report handed over to " + staffName
                    : "Report handed over to ward staff");
        } else {
            JsfUtil.addSuccessMessage("Report handed over to the patient");
        }

    }

    public void addReportIssueHistory(Long reportID, Staff issueToStaff) {
        if (reportID == null) {
            JsfUtil.addErrorMessage("Error in Report ID");
            return;
        }

        PatientReport currenrReport = patientReportFacade.findWithoutCache(reportID);
        // A test that is added in an EMR visit has no bill item.
        BillItem reportBillItem = currenrReport.getPatientInvestigation().getBillItem();
        Bill reportBill = reportBillItem == null ? null : reportBillItem.getBill();
        boolean inward = reportBill != null && reportBill.getPatientEncounter() != null;

        if (inward) {
            if (issueToStaff == null) {
                JsfUtil.addErrorMessage("Staff is Missing.");
                return;
            }
        }

        if (currenrReport.getApproved()) {
            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                if (configOptionApplicationController.getBooleanValueByKey("Need to record the history of issuing lab reports.", false)) {
                    if (inward) {
                        labTestHistoryController.addReportIssuetoStaffHistory(currenrReport.getPatientInvestigation(), currenrReport, issueToStaff);
                    } else {
                        labTestHistoryController.addReportIssueToPatientHistory(currenrReport.getPatientInvestigation(), currenrReport);
                    }
                }
            }
        }
    }

    public void addReportExportHistory(Long reportID) {
        if (reportID == null) {
            JsfUtil.addErrorMessage("Error in Report ID");
            return;
        }

        PatientReport currenrReport = patientReportFacade.findWithoutCache(reportID);

        if (currenrReport.getApproved()) {
            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                if (configOptionApplicationController.getBooleanValueByKey("Need to record the history of issuing lab reports.", false)) {
                    labTestHistoryController.addExportPDFReportHistory(currenrReport.getPatientInvestigation(), currenrReport);
                }
            }
        }
    }

    public void addUnapprovedReportPrintHistory(Long reportID) {
        if (reportID == null) {
            JsfUtil.addErrorMessage("Error in Report ID");
            return;
        }

        PatientReport currentReport = patientReportFacade.findWithoutCache(reportID);

        if (currentReport == null) {
            JsfUtil.addErrorMessage("Report not found");
            return;
        }

        if (currentReport.getApproved()) {
            return; // Not an unapproved report; nothing to record here
        }

        if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
            if (configOptionApplicationController.getBooleanValueByKey("Need to record the history of printing lab reports.", false)) {
                labTestHistoryController.addUnapprovedReportPrintHistory(currentReport.getPatientInvestigation(), currentReport);
            }
        }
    }

    public void addUnapprovedReportExportHistory(Long reportID) {
        if (reportID == null) {
            JsfUtil.addErrorMessage("Error in Report ID");
            return;
        }

        PatientReport currentReport = patientReportFacade.findWithoutCache(reportID);

        if (currentReport == null) {
            JsfUtil.addErrorMessage("Report not found");
            return;
        }

        if (currentReport.getApproved()) {
            return; // Not an unapproved report; nothing to record here
        }

        if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
            if (configOptionApplicationController.getBooleanValueByKey("Need to record the history of issuing lab reports.", false)) {
                labTestHistoryController.addUnapprovedReportExportPDFHistory(currentReport.getPatientInvestigation(), currentReport);
            }
        }
    }

    @Deprecated
    public void searchPatientReports() {
        reportTimerController.trackReportExecution(() -> {
            if (filteringStatus == null) {
                searchPatientInvestigations();
            } else if (filteringStatus.equalsIgnoreCase("Processing")) {
                searchProcessingPatientReports();
            } else {
                searchPendingAndApprovedPatientReports();
            }
            listingEntity = ListingEntity.PATIENT_REPORTS;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPatientReports", sessionController.getLoggedUser());

    }

    public void searchPatientReportsDTO() {
        reportTimerController.trackReportExecution(() -> {
            if (filteringStatus == null) {
                searchDTOPatientInvestigations();
            } else if (filteringStatus.equalsIgnoreCase("Processing")) {
                searchProcessingPatientReportsDTO();
            } else {
                searchPendingAndApprovedPatientReportsDTO();
            }
            listingEntity = ListingEntity.PATIENT_REPORTS;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPatientReportsDTO", sessionController.getLoggedUser());

    }

    @Deprecated
    public void searchProcessingPatientReports() {
        reportTimerController.trackReportExecution(() -> {
            searchPatientInvestigations();

            List<PatientInvestigation> processingList = new ArrayList<>();

            for (PatientInvestigation pi : items) {
                if (!hasPatientReports(pi)) {
                    processingList.add(pi);
                }
            }
            setItems(processingList);
            listingEntity = ListingEntity.PATIENT_REPORTS;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchProcessingPatientReports", sessionController.getLoggedUser());
    }

    public void searchProcessingPatientReportsDTO() {
        reportTimerController.trackReportExecution(() -> {
            searchDTOPatientInvestigations();

            List<PatientInvestigationDTO> processingList = new ArrayList<>();

            for (PatientInvestigationDTO piDto : investigationDTO) {
                if (!hasPatientReports(piDto.getInvestigationId())) {
                    processingList.add(piDto);
                }
            }
            setInvestigationDTO(processingList);
            listingEntity = ListingEntity.PATIENT_REPORTS;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchProcessingPatientReportsDTO", sessionController.getLoggedUser());
    }

    public void searchPatientReportPrint() {
        reportTimerController.trackReportExecution(() -> {
            if (filteringStatus == null) {
                searchPatientInvestigations();
            } else if (filteringStatus.equalsIgnoreCase("Processing")) {
                searchProcessingPatientReports();
            } else {
                searchPendingAndApprovedPatientReports();
            }
            listingEntity = ListingEntity.REPORT_PRINT;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPatientReportPrint", sessionController.getLoggedUser());
    }

    public void searchPatientReportPrintDTO() {

        reportTimerController.trackReportExecution(() -> {
            if (filteringStatus == null) {
                searchDTOPatientInvestigations();
            } else if (filteringStatus.equalsIgnoreCase("Processing")) {
                searchProcessingPatientReportsDTO();
            } else {
                searchPendingAndApprovedPatientReportsDTO();
            }
            listingEntity = ListingEntity.REPORT_PRINT;
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPatientReportPrintDTO", sessionController.getLoggedUser());
    }

    @Deprecated
    public void searchPendingAndApprovedPatientReports() {
        reportTimerController.trackReportExecution(() -> {
            listingEntity = ListingEntity.PATIENT_REPORTS;
            List<PatientReport> patientReports = new ArrayList<>();
            String jpql;
            Map<String, Object> params = new HashMap<>();

            jpql = "SELECT r "
                    + " FROM PatientReport r "
                    + " WHERE r.retired = :ret "
                    + " AND r.patientInvestigation.billItem.bill.createdAt BETWEEN :fd AND :td ";

            params.put("fd", getFromDate());
            params.put("td", getToDate());

            if (orderedInstitution != null) {
                jpql += " AND r.patientInvestigation.billItem.bill.institution = :orderedInstitution ";
                params.put("orderedInstitution", getOrderedInstitution());
            }

            if (orderedDepartment != null) {
                jpql += " AND r.patientInvestigation.billItem.bill.department = :orderedDepartment ";
                params.put("orderedDepartment", getOrderedDepartment());
            }

            if (performingInstitution != null) {
                jpql += " AND r.approveInstitution = :performingInstitution ";
                params.put("performingInstitution", getPerformingInstitution());
            }

            if (performingDepartment != null) {
                jpql += " AND r.approveDepartment = :performingDepartment ";
                params.put("performingDepartment", getPerformingDepartment());
            }

            if (collectionCenter != null) {
                jpql += " AND (r.patientInvestigation.billItem.bill.collectingCentre = :collectionCenter OR r.patientInvestigation.billItem.bill.fromInstitution = :collectionCenter) ";
                params.put("collectionCenter", getCollectionCenter());
            }

            if (route != null) {
                jpql += " AND (r.patientInvestigation.billItem.bill.collectingCentre.route = :route OR r.patientInvestigation.billItem.bill.fromInstitution.route = :route) ";
                params.put("route", getRoute());
            }

            if (patientName != null && !patientName.trim().isEmpty()) {
                jpql += " AND r.patientInvestigation.billItem.bill.patient.person.name LIKE :patientName ";
                params.put("patientName", "%" + getPatientName().trim() + "%");
            }

            if (type != null && !type.trim().isEmpty()) {
                jpql += " AND r.patientInvestigation.billItem.bill.ipOpOrCc = :tp ";
                params.put("tp", getType().trim());
            }

            if (referringDoctor != null) {
                jpql += " AND r.patientInvestigation.billItem.bill.referringDoctor = :referringDoctor ";
                params.put("referringDoctor", getReferringDoctor());
            }

            if (investigationName != null && !investigationName.trim().isEmpty()) {
                jpql += " AND r.patientInvestigation.billItem.item.name like :investigation ";
                params.put("investigation", "%" + investigationName.trim() + "%");
            }

            if (patientInvestigationStatus != null) {
                jpql += " AND r.status = :patientReportStatus ";
                params.put("patientReportStatus", patientInvestigationStatus);
            }

            if ("Pending".equals(filteringStatus)) {
                jpql += " AND r.approved = :approved ";
                params.put("approved", false);
            }

            if ("Approved".equals(filteringStatus)) {
                jpql += " AND r.approved = :approved ";
                params.put("approved", true);
            }

            jpql += " group by r, r.patientInvestigation ";
            jpql += " ORDER BY r.id DESC";
            params.put("ret", false);

            patientReports = patientReportFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);

            items = new ArrayList();

            for (PatientReport pr : patientReports) {
                if (!items.contains(pr.getPatientInvestigation())) {
                    items.add(pr.getPatientInvestigation());
                }
            }

        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPendingAndApprovedPatientReports", sessionController.getLoggedUser());
    }

    public void searchPendingAndApprovedPatientReportsDTO() {
        reportTimerController.trackReportExecution(() -> {
            listingEntity = ListingEntity.PATIENT_REPORTS;
            List<PatientInvestigationDTO> patientReports = new ArrayList<>();
            String jpql;
            Map<String, Object> params = new HashMap<>();

            jpql = "SELECT new com.divudi.core.data.dto.PatientInvestigationDTO( "
                    + " COALESCE(r.patientInvestigation.id, 0), "
                    + " COALESCE(r.patientInvestigation.billItem.item.name, ''), "
                    + " r.patientInvestigation.billItem.priority, "
                    + " COALESCE(r.patientInvestigation.billItem.bill.deptId, ''), "
                    + " r.patientInvestigation.billItem.bill.createdAt, "
                    + " COALESCE(r.patientInvestigation.billItem.bill.patient.id, 0 ), "
                    + " r.patientInvestigation.billItem.bill.patient.person.title,"
                    + " COALESCE(r.patientInvestigation.billItem.bill.patient.person.name, ''), "
                    + " r.patientInvestigation.billItem.bill.patient.person.dob, "
                    + " COALESCE(r.patientInvestigation.billItem.bill.patient.person.sex, ''), "
                    + " COALESCE(r.patientInvestigation.billItem.bill.patient.person.mobile, ''), "
                    + " COALESCE(r.patientInvestigation.billItem.bill.ipOpOrCc, ''), "
                    + " r.patientInvestigation.status, "
                    + " r.patientInvestigation.billItem.bill.cancelled, "
                    + " r.patientInvestigation.billItem.refunded, "
                    + " r.patientInvestigation.sampleAccepted, "
                    + " COALESCE(r.patientInvestigation.billItem.bill.institution.name, ''), "
                    + " COALESCE(r.patientInvestigation.billItem.bill.department.name, '') "
                    + " )"
                    + " FROM PatientReport r "
                    + " WHERE r.retired = :ret "
                    + " AND r.patientInvestigation.billItem.bill.createdAt BETWEEN :fd AND :td ";

            params.put("fd", getFromDate());
            params.put("td", getToDate());

            if (orderedInstitution != null) {
                jpql += " AND r.patientInvestigation.billItem.bill.institution = :orderedInstitution ";
                params.put("orderedInstitution", getOrderedInstitution());
            }

            if (orderedDepartment != null) {
                jpql += " AND r.patientInvestigation.billItem.bill.department = :orderedDepartment ";
                params.put("orderedDepartment", getOrderedDepartment());
            }

            if (performingInstitution != null) {
                jpql += " AND r.approveInstitution = :performingInstitution ";
                params.put("performingInstitution", getPerformingInstitution());
            }

            if (performingDepartment != null) {
                jpql += " AND r.approveDepartment = :performingDepartment ";
                params.put("performingDepartment", getPerformingDepartment());
            }

            if (collectionCenter != null) {
                jpql += " AND (r.patientInvestigation.billItem.bill.collectingCentre = :collectionCenter OR r.patientInvestigation.billItem.bill.fromInstitution = :collectionCenter) ";
                params.put("collectionCenter", getCollectionCenter());
            }

            if (route != null) {
                jpql += " AND (r.patientInvestigation.billItem.bill.collectingCentre.route = :route OR r.patientInvestigation.billItem.bill.fromInstitution.route = :route) ";
                params.put("route", getRoute());
            }

            if (patientName != null && !patientName.trim().isEmpty()) {
                jpql += " AND r.patientInvestigation.billItem.bill.patient.person.name LIKE :patientName ";
                params.put("patientName", "%" + getPatientName().trim() + "%");
            }

            if (type != null && !type.trim().isEmpty()) {
                jpql += " AND r.patientInvestigation.billItem.bill.ipOpOrCc = :tp ";
                params.put("tp", getType().trim());
            }

            if (referringDoctor != null) {
                jpql += " AND r.patientInvestigation.billItem.bill.referringDoctor = :referringDoctor ";
                params.put("referringDoctor", getReferringDoctor());
            }

            if (investigationName != null && !investigationName.trim().isEmpty()) {
                jpql += " AND r.patientInvestigation.billItem.item.name like :investigation ";
                params.put("investigation", "%" + investigationName.trim() + "%");
            }

            if (patientInvestigationStatus != null) {
                jpql += " AND r.status = :patientReportStatus ";
                params.put("patientReportStatus", patientInvestigationStatus);
            }

            if ("Pending".equals(filteringStatus)) {
                jpql += " AND r.approved = :approved ";
                params.put("approved", false);
            }

            if ("Approved".equals(filteringStatus)) {
                jpql += " AND r.approved = :approved ";
                params.put("approved", true);
            }
            if (priority != null) {
                jpql += " AND r.patientInvestigation.billItem.priority = :priority ";
                params.put("priority", priority);
            }

            jpql += " group by r, r.patientInvestigation ";
            jpql += " ORDER BY r.id DESC";
            params.put("ret", false);

            patientReports = (List<PatientInvestigationDTO>) patientReportFacade.findLightsByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP);

            investigationDTO = new ArrayList();

            for (PatientInvestigationDTO prDTO : patientReports) {
                if (!investigationDTO.contains(prDTO)) {
                    investigationDTO.add(prDTO);
                }
            }
        }, CommonReports.LAB_DASHBOARD, "LaboratoryManagementController.searchPendingAndApprovedPatientReportsDTO", sessionController.getLoggedUser());
    }

    public Department getDefaultSampleSendingDepartment() {
        if (configOptionApplicationController.getBooleanValueByKey("Set the default sample department as the parent department (Super Department) of the current department.", false)) {
            if (sessionController.getDepartment().getSuperDepartment() != null) {
                return sessionController.getDepartment().getSuperDepartment();
            } else {
                return sessionController.getDepartment();
            }
        }
        return sampleSendingDepartment;
    }

    public void reloadSampleDTOList() {
        for (int i = 0; i < sampleDtos.size(); i++) {
            SampleDTO dto = sampleDtos.get(i);
            if (selectedSampleDtos.contains(dto)) {
                SampleDTO updatedDto = laboratoryCommonController.refreshPatientSampleDTO(dto.getSampleId());

                // Replace the original DTO with the updated one
                sampleDtos.set(i, updatedDto);
            }
        }
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Getter & Setter">
    public ListingEntity getListingEntity() {
        return listingEntity;
    }

    public void setListingEntity(ListingEntity listingEntity) {
        this.listingEntity = listingEntity;
    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay(new Date());
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay(new Date());
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public String getPatientName() {
        return patientName;
    }

    public void setPatientName(String patientName) {
        this.patientName = patientName;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public Staff getReferringDoctor() {
        return referringDoctor;
    }

    public void setReferringDoctor(Staff referringDoctor) {
        this.referringDoctor = referringDoctor;
    }

    public PatientInvestigationStatus getPatientInvestigationStatus() {
        return patientInvestigationStatus;
    }

    public void setPatientInvestigationStatus(PatientInvestigationStatus patientInvestigationStatus) {
        this.patientInvestigationStatus = patientInvestigationStatus;
    }

    public Route getRoute() {
        return route;
    }

    public void setRoute(Route route) {
        this.route = route;
    }

    public Institution getCollectionCenter() {
        return collectionCenter;
    }

    public void setCollectionCenter(Institution collectionCenter) {
        this.collectionCenter = collectionCenter;
    }

    public Institution getOrderedInstitution() {
        return orderedInstitution;
    }

    public void setOrderedInstitution(Institution orderedInstitution) {
        this.orderedInstitution = orderedInstitution;
    }

    public Department getOrderedDepartment() {
        return orderedDepartment;
    }

    public void setOrderedDepartment(Department orderedDepartment) {
        this.orderedDepartment = orderedDepartment;
    }

    public Institution getPerformingInstitution() {
        return performingInstitution;
    }

    public void setPerformingInstitution(Institution performingInstitution) {
        this.performingInstitution = performingInstitution;
    }

    public Department getPerformingDepartment() {
        return performingDepartment;
    }

    public void setPerformingDepartment(Department performingDepartment) {
        this.performingDepartment = performingDepartment;
    }

    public List<Bill> getBills() {
        return bills;
    }

    public void setBills(List<Bill> bills) {
        this.bills = bills;
    }

    public String getBillNo() {
        return billNo;
    }

    public void setBillNo(String billNo) {
        this.billNo = billNo;
    }

    public String getBhtNo() {
        return bhtNo;
    }

    public void setBhtNo(String bhtNo) {
        this.bhtNo = bhtNo;
    }

    public int getActiveIndex() {
        return activeIndex;
    }

    public void setActiveIndex(int activeIndex) {
        this.activeIndex = activeIndex;
    }

    public List<BillBarcode> getBillBarcodes() {
        return billBarcodes;
    }

    public void setBillBarcodes(List<BillBarcode> billBarcodes) {
        this.billBarcodes = billBarcodes;
    }

    public List<BillBarcode> getSelectedBillBarcodes() {
        return selectedBillBarcodes;
    }

    public void setSelectedBillBarcodes(List<BillBarcode> selectedBillBarcodes) {
        this.selectedBillBarcodes = selectedBillBarcodes;
    }

    public Bill getCurrentBill() {
        return currentBill;
    }

    public void setCurrentBill(Bill currentBill) {
        this.currentBill = currentBill;
    }

    public boolean isPrintIndividualBarcodes() {
        return printIndividualBarcodes;
    }

    public void setPrintIndividualBarcodes(boolean printIndividualBarcodes) {
        this.printIndividualBarcodes = printIndividualBarcodes;
    }

    public String getSampleId() {
        return sampleId;
    }

    public void setSampleId(String sampleId) {
        this.sampleId = sampleId;
    }

    public List<PatientSample> getPatientSamples() {
        return patientSamples;
    }

    public void setPatientSamples(List<PatientSample> patientSamples) {
        this.patientSamples = patientSamples;
    }

    public List<PatientInvestigationStatus> getAvailableStatus() {
        return availableStatus;
    }

    public void setAvailableStatus(List<PatientInvestigationStatus> availableStatus) {
        this.availableStatus = availableStatus;
    }

    public List<PatientSample> getSelectedPatientSamples() {
        return selectedPatientSamples;
    }

    public void setSelectedPatientSamples(List<PatientSample> selectedPatientSamples) {
        this.selectedPatientSamples = selectedPatientSamples;
    }

    public boolean isSelectAll() {
        return selectAll;
    }

    public void setSelectAll(boolean selectAll) {
        this.selectAll = selectAll;
    }

    public String getSampleRejectionComment() {
        return sampleRejectionComment;
    }

    public void setSampleRejectionComment(String sampleRejectionComment) {
        this.sampleRejectionComment = sampleRejectionComment;
    }

    public Staff getSampleTransportedToLabByStaff() {
        return sampleTransportedToLabByStaff;
    }

    public void setSampleTransportedToLabByStaff(Staff sampleTransportedToLabByStaff) {
        this.sampleTransportedToLabByStaff = sampleTransportedToLabByStaff;
    }

    public List<PatientInvestigation> getItems() {
        return items;
    }

    public void setItems(List<PatientInvestigation> items) {
        this.items = items;
    }

    public String getInvestigationName() {
        return investigationName;
    }

    public void setInvestigationName(String investigationName) {
        this.investigationName = investigationName;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public String getFilteringStatus() {
        return filteringStatus;
    }

    public void setFilteringStatus(String filteringStatus) {
        this.filteringStatus = filteringStatus;
    }

    public Department getSampleSendingDepartment() {
        return getDefaultSampleSendingDepartment();
    }

    public void setSampleSendingDepartment(Department sampleSendingDepartment) {
        this.sampleSendingDepartment = sampleSendingDepartment;
    }

    public Department getSampleReceiveFromDepartment() {
        return sampleReceiveFromDepartment;
    }

    public void setSampleReceiveFromDepartment(Department sampleReceiveFromDepartment) {
        this.sampleReceiveFromDepartment = sampleReceiveFromDepartment;
    }

    public List<PatientInvestigation> getSelectedItems() {
        return selectedItems;
    }

    public void setSelectedItems(List<PatientInvestigation> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public List<PatientInvestigation> getTempSelectedItems() {
        return tempSelectedItems;
    }

    public void setTempSelectedItems(List<PatientInvestigation> tempSelectedItems) {
        this.tempSelectedItems = tempSelectedItems;
    }

    public List<SampleDTO> getSampleDtos() {
        return sampleDtos;
    }

    public void setSampleDtos(List<SampleDTO> sampleDtos) {
        this.sampleDtos = sampleDtos;
    }

    public List<SampleDTO> getSelectedSampleDtos() {
        return selectedSampleDtos;
    }

    public void setSelectedSampleDtos(List<SampleDTO> selectedSampleDtos) {
        this.selectedSampleDtos = selectedSampleDtos;
    }

    public List<PatientInvestigationDTO> getInvestigationDTO() {
        return investigationDTO;
    }

    public void setInvestigationDTO(List<PatientInvestigationDTO> investigationDTO) {
        this.investigationDTO = investigationDTO;
    }

    public List<PatientInvestigationDTO> getTempSelectedDTOItems() {
        return tempSelectedDTOItems;
    }

    public void setTempSelectedDTOItems(List<PatientInvestigationDTO> tempSelectedDTOItems) {
        this.tempSelectedDTOItems = tempSelectedDTOItems;
    }

    public List<PatientInvestigationDTO> getSelectedDTOItems() {
        return selectedDTOItems;
    }

    public void setSelectedDTOItems(List<PatientInvestigationDTO> selectedDTOItems) {
        this.selectedDTOItems = selectedDTOItems;
    }

    public Priority getPriority() {
        return priority;
    }

    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    public Staff getLabReportReceivingStaff() {
        return labReportReceivingStaff;
    }

    public void setLabReportReceivingStaff(Staff labReportReceivingStaff) {
        this.labReportReceivingStaff = labReportReceivingStaff;
    }

    public Staff getReportHandoverStaff() {
        return reportHandoverStaff;
    }

    public void setReportHandoverStaff(Staff reportHandoverStaff) {
        this.reportHandoverStaff = reportHandoverStaff;
    }
    // </editor-fold>

}
