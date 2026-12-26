package com.divudi.bean.report;

import com.divudi.bean.common.*;
import com.divudi.bean.lab.PatientInvestigationController;
import com.divudi.bean.inward.InwardReportController;
import com.divudi.bean.pharmacy.PharmacyController;
import com.divudi.bean.pharmacy.PrescriptionListController;
import com.divudi.core.data.reports.*;
import com.divudi.core.entity.*;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.BillItemStatus;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.CategoryCount;
import com.divudi.core.data.InstitutionType;
import com.divudi.core.data.ItemCount;
import com.divudi.core.data.ItemLight;
import com.divudi.core.data.EncounterType;
import com.divudi.core.data.inward.PatientEncounterType;
import java.util.logging.Level;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.ReportTemplateRow;
import com.divudi.core.data.ReportTemplateRowBundle;
import com.divudi.core.data.ReportViewType;
import com.divudi.core.data.Sex;
import com.divudi.core.data.TestWiseCountReport;
import com.divudi.core.data.dataStructure.BillAndItemDataRow;
import com.divudi.core.data.dataStructure.ItemDetailsCell;
import com.divudi.core.data.lab.PatientInvestigationStatus;
import com.divudi.core.entity.channel.AgentReferenceBook;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.facade.AgentHistoryFacade;
import com.divudi.core.facade.AgentReferenceBookFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.PatientDepositHistoryFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.light.common.BillLight;
import com.divudi.core.light.common.PrescriptionSummaryReportRow;
import com.divudi.service.BillAnalyticsService;
import com.divudi.service.BillService;
import com.itextpdf.text.BaseColor;
import com.divudi.core.data.HistoryType;
import com.divudi.core.data.dto.ExpiryItemListDto;
import com.divudi.core.data.dto.DurationServiceReportDTO;
import com.divudi.core.data.dto.PatientJourneyRow;
import com.divudi.core.data.dto.InpatientDirectIssueBhtDTO;
import com.divudi.core.data.dto.InpatientDirectIssueDepartmentDTO;
import com.divudi.core.data.dto.InpatientDirectIssueItemDTO;
import com.divudi.core.data.dto.PatientEncounterDto;
import com.divudi.core.data.dto.PharmacySaleBhtBillDTO;
import com.divudi.core.data.dto.PharmacySaleDepartmentDTO;
import com.divudi.core.data.dto.PharmacySaleItemDTO;
import com.divudi.core.data.dto.ProfitMatrixRowDTO;
import com.divudi.core.data.dto.ReferringDoctorRevenueDetailDTO;
import com.divudi.core.data.dto.ReferringDoctorRevenueSummaryDTO;
import com.divudi.core.entity.inward.RoomCategory;
import com.divudi.core.facade.PatientEncounterFacade;

import java.io.IOException;
import java.io.OutputStream;
import javax.inject.Named;
import javax.enterprise.context.SessionScoped;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.ejb.EJB;
import javax.faces.context.ExternalContext;
import javax.inject.Inject;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import javax.faces.context.FacesContext;
import javax.persistence.TemporalType;
import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfTable;
import com.lowagie.text.pdf.PdfWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import java.util.logging.Logger;

/**
 * @author Senula Nanayakkara
 */
@Named
@SessionScoped
public class ReportController implements Serializable, ControllerWithReportFilters {

    @EJB
    BillItemFacade billItemFacade;
    @EJB
    BillFacade billFacade;
    @EJB
    InstitutionFacade institutionFacade;
    @EJB
    AgentHistoryFacade agentHistoryFacade;
    @EJB
    PatientDepositHistoryFacade patientDepositHistoryFacade;
    @EJB
    AgentReferenceBookFacade agentReferenceBookFacade;
    @EJB
    private ReportTimerController reportTimerController;
    @EJB
    PatientInvestigationFacade patientInvestigationFacade;
    @EJB
    BillService billService;
    @EJB
    BillAnalyticsService billAnalyticsService;
    @EJB
    PatientEncounterFacade peFacade;

    @Inject
    private InstitutionController institutionController;
    @Inject
    DoctorController doctorController;
    @Inject
    PrescriptionListController prescriptionListController;
    @Inject
    PersonController personController;
    @Inject
    ItemApplicationController itemApplicationController;
    @Inject
    ItemController itemController;
    @Inject
    PatientController patientController;
    @Inject
    WebUserController webUserController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private SessionController sessionController;
    @Inject
    PharmacyReportController pharmacyReportController;
    @Inject
    PatientInvestigationController patientInvestigationController;
    @Inject
    PharmacyController pharmacyController;
    @Inject
    InwardReportController inwardReportController;

    private int reportIndex;
    private Institution institution;
    private Institution site;
    private Department department;
    private Institution fromInstitution;
    private Institution toInstitution;
    private Department fromDepartment;
    private Department toDepartment;
    private Date fromDate;
    private Date toDate;
    private Category category;
    private Item item;
    private Machine machine;
    private String processBy;
    private Institution collectingCentre;
    private Route route;
    private Date financialYear;
    private String phn;
    private Doctor referingDoctor;
    private Staff toStaff;
    private WebUser webUser;

    private double investigationResult;
    private double hospitalFeeTotal;
    private double ccFeeTotal;
    private double professionalFeeTotal;
    private double entireTotal;
    private double totalCredit;
    private double totalDebit;

    private String visitType;
    private Patient patient;
    private String diagnosis;

    private Investigation investigation;
    private Speciality currentSpeciality;
    private Service service;

    private String priorityType;
    private String patientMrn;

    private BillItemStatus status;
    private Doctor doctor;
    private String totalAverage;
    private String visit;

    private List<Bill> bills;
    private List<BillItem> billItems;
    private List<ReferringDoctorRevenueDetailDTO> referringDoctorRevenueDetailDtos;
    private List<ReferringDoctorRevenueSummaryDTO> referringDoctorRevenueSummaryDtos;
    private List<ItemCount> reportLabTestCounts;
    private List<CategoryCount> reportList;
    private List<Institution> collectionCenters;
    private List<AgentHistory> agentHistories;
    private List<BillTypeAtomic> billTypeAtomics;
    private List<PatientJourneyRow> patientJourneyRows;

    private BillTypeAtomic billTypeAtomic;

    private Date warrentyStartDate;
    private Date warrentyEndDate;

    private Date amcStartDate;
    private Date amcEndDate;
    private PaymentMethod paymentMethod;

    private String invoiceNumber;

    private List<ItemLight> investigationsAndServices;
    private ItemLight itemLight;

    private List<PrescriptionSummaryReportRow> prescriptionSummaryReportRows;
    private List<BillLight> billLights;

    private List<ItemCount> reportOpdServiceCount;
    private ReportTemplateRowBundle bundle;

    private List<PatientDepositHistory> patientDepositHistories;

    private List<PatientInvestigation> patientInvestigations;
    private PatientInvestigationStatus patientInvestigationStatus;

    private List<AgentReferenceBook> agentReferenceBooks;

    private boolean showPaymentData;

    private List<BillAndItemDataRow> billAndItemDataRows;
    private BillAndItemDataRow headerBillAndItemDataRow;

    private double totalCount;
    private double totalHosFee;
    private double totalCCFee;
    private double totalProFee;
    private double totalDiscount;
    private double totalNetHosFee;
    private double totalInvoiceAmount;
    private double totalProfitMargin;
    private double totalNetTotal;
    private Double staffFeeTotal;
    private Double grossFeeTotal;
    private Double discountTotal;
    private Double netTotal;
    private double totalReagentFee;
    private double totalAdditionalFee;

    private List<String> voucherStatusOnDebtorSettlement;
    private String selectedVoucherStatusOnDebtorSettlement;
    private BillItem voucherItem;

    private String type;
    private String reportType;
    private Speciality speciality;
    private String reportTemplateFileIndexName;

    private List<String> siteIds;

    private ReportViewType reportViewType;
    private List<ReportViewType> reportViewTypes;

    private PaymentScheme paymentScheme;

    private AdmissionType admissionType;
    private List<AdmissionType> admissionTypes = new ArrayList<>();
    private List<RoomCategory> roomCategories;
    private Department serviceDepartment;
    private Department billedDepartment;
    private Date serviceAddedFromDate;
    private Date serviceAddedToDate;
    private Date invoiceFromDate;
    private Date invoiceToDate;
    private String serviceGroup;
    private List<DurationServiceReportDTO> durationServiceReportRows;
    private String bhtNo;
    private String patientName;
    private PatientEncounterDto patientEncounterDto;
    private PatientEncounterDto patientEncounterDtoForBhtNo;

    public String getTableRowColor(AgentHistory ah) {
        if (ah == null) {
            return ""; // Default style or no style
        }
        String style;
        if (ah.getHistoryType() == null) {
            style = ""; // Default style or no style
        } else {
            switch (ah.getHistoryType()) {
                case CollectingCentreDeposit:
                    style = configOptionApplicationController.getColorValueByKey("Collecting Centre Payment Received Bill Row Color in CC Statement", "#79f199");
                    break;
                case CollectingCentreDepositCancel:
                    style = configOptionApplicationController.getColorValueByKey("Collecting Centre Payment Cancel Bill Row Color in CC Statement", "#df8663");
                    break;
                default:
                    style = "";
                    // Default style or no style
                    break;
            }
        }
        return style;
    }

    public void generateItemMovementByBillReport() {
        reportTimerController.trackReportExecution(() -> {
            billAndItemDataRows = new ArrayList<>();
            Map<String, Object> params = new HashMap<>();
            List<BillTypeAtomic> bta = new ArrayList<>();
            bta.add(BillTypeAtomic.OPD_BATCH_BILL_TO_COLLECT_PAYMENT_AT_CASHIER);
            bta.add(BillTypeAtomic.OPD_BATCH_BILL_PAYMENT_COLLECTION_AT_CASHIER);
            bta.add(BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT);
            bta.add(BillTypeAtomic.OPD_BATCH_BILL_CANCELLATION);
            bta.add(BillTypeAtomic.OPD_BILL_TO_COLLECT_PAYMENT_AT_CASHIER);
            bta.add(BillTypeAtomic.OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER);
            bta.add(BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
            bta.add(BillTypeAtomic.OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION);
            bta.add(BillTypeAtomic.OPD_BILL_REFUND);
            bta.add(BillTypeAtomic.OPD_BILL_CANCELLATION);
            bta.add(BillTypeAtomic.OPD_PROFESSIONAL_PAYMENT_BILL);
            bta.add(BillTypeAtomic.OPD_PROFESSIONAL_PAYMENT_BILL_RETURN);

            // Update JPQL to include all bills, regardless of their status
            StringBuilder jpql = new StringBuilder("SELECT bi FROM BillItem bi WHERE bi.retired=:bir AND bi.bill.retired=:br AND bi.bill.createdAt BETWEEN :fd AND :td AND bi.bill.billTypeAtomic IN :bTypeList ");
            params.put("bir", false);
            params.put("br", false);
            params.put("fd", fromDate);
            params.put("td", toDate);
            params.put("bTypeList", bta);

            if (institution != null) {
                jpql.append(" AND bi.bill.institution=:ins");
                params.put("ins", institution);
            }
            if (department != null) {
                jpql.append(" AND bi.bill.department=:dep");
                params.put("dep", department);
            }
            if (site != null) {
                jpql.append(" AND bi.bill.department.site=:site");
                params.put("site", site);
            }
            if (category != null) {
                jpql.append(" AND (bi.item.category=:cat OR bi.item.category.parentCategory=:cat)");
                params.put("cat", category);
            }
            if (item != null) {
                jpql.append(" AND bi.item=:item");
                params.put("item", item);
            }
            if (phn != null && !phn.trim().equals("")) {
                jpql.append(" AND bi.bill.patient.phn=:phn");
                params.put("phn", phn);
            }
            if (toInstitution != null) {
                jpql.append(" AND bi.bill.toInstitution=:toIns");
                params.put("toIns", toInstitution);
            }
            if (toDepartment != null) {
                jpql.append(" AND bi.bill.toDepartment=:toDep");
                params.put("toDep", toDepartment);
            }
            jpql.append(" ORDER BY bi.id ");
            List<BillItem> tmpBillItems = billItemFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
            if (tmpBillItems == null) {
                return;
            }

            // Deduplicate and sort items for headers
            Set<Item> items = new TreeSet<>(Comparator.comparing(Item::getName));
            tmpBillItems.stream().map(BillItem::getItem).filter(Objects::nonNull).forEach(items::add);
            List<Item> sortedItems = new ArrayList<>(items);

            // Initialize header row with items and placeholders for totals
            headerBillAndItemDataRow = new BillAndItemDataRow();
            for (Item it : sortedItems) {
                ItemDetailsCell cell = new ItemDetailsCell();
                cell.setItem(it);
                cell.setQuentity(0.0);  // Initialize with zero for totals
                headerBillAndItemDataRow.getItemDetailCells().add(cell);
            }

            // Map to hold rows, mapped by Bill
            Map<Bill, BillAndItemDataRow> billMap = new HashMap<>();
            for (BillItem bi : tmpBillItems) {
                if (bi.getItem() == null) {
                    continue;
                }

                Bill bill = bi.getBill();
                BillAndItemDataRow row = billMap.getOrDefault(bill, new BillAndItemDataRow());
                row.setBill(bill);

                if (row.getItemDetailCells().isEmpty()) {
                    for (int i = 0; i < sortedItems.size(); i++) {
                        row.getItemDetailCells().add(new ItemDetailsCell());
                    }
                }

                int itemIndex = sortedItems.indexOf(bi.getItem());
                if (itemIndex != -1) {
                    ItemDetailsCell cell = row.getItemDetailCells().get(itemIndex);
                    // Adjust the quantity for cancelled/refunded items
                    boolean cancelledBill = bill instanceof CancelledBill;
                    boolean refundedBill = bill instanceof RefundBill;
                    if (cell.getQuentity() == null) {
                        cell.setQuentity(0.0);
                    }
                    if (bi.getQty() == 0.0) {
                        bi.setQty(1.0);
                    }
                    if (cancelledBill || refundedBill) {
                        cell.setQuentity(cell.getQuentity() - bi.getQtyAbsolute());
                    } else {
                        cell.setQuentity(cell.getQuentity() + bi.getQtyAbsolute());
                    }
                    double quantityToAdd = (cancelledBill || refundedBill) ? -bi.getQtyAbsolute() : bi.getQtyAbsolute();
                    row.setGrandTotal(row.getGrandTotal() + quantityToAdd);
                    row.getItemDetailCells().set(itemIndex, cell);

                    // Accumulate totals directly in the header row
                    ItemDetailsCell totalCell = headerBillAndItemDataRow.getItemDetailCells().get(itemIndex);
                    totalCell.setQuentity(totalCell.getQuentity() + (cancelledBill || refundedBill ? -bi.getQtyAbsolute() : bi.getQtyAbsolute()));
                }

                billMap.put(bill, row);
            }

            billAndItemDataRows = new ArrayList<>(billMap.values());

            netTotal = 0.0;

            for (BillAndItemDataRow bir : billAndItemDataRows) {
                netTotal += bir.getGrandTotal();
            }
        }, FinancialReport.BILL_WISE_ITEM_MOVEMENT_REPORT, sessionController.getLoggedUser());
    }

    @Deprecated
    public void generateItemMovementByBillReportOld() {
        billAndItemDataRows = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder("SELECT bi FROM BillItem bi WHERE bi.retired=:bir AND bi.bill.cancelled=:bc AND bi.refunded=:birf AND bi.bill.retired=:br AND bi.bill.createdAt BETWEEN :fd AND :td");
        params.put("bir", false);
        params.put("br", false);
        params.put("fd", fromDate);
        params.put("td", toDate);
        params.put("birf", false);
        params.put("bc", false);

        if (institution != null) {
            jpql.append(" AND bi.bill.institution=:ins");
            params.put("ins", institution);
        }
        if (department != null) {
            jpql.append(" AND bi.bill.department=:dep");
            params.put("dep", department);
        }
        if (site != null) {
            jpql.append(" AND bi.bill.department.site=:site");
            params.put("site", site);
        }
        if (category != null) {
            jpql.append(" AND (bi.item.category=:cat OR bi.item.category.parentCategory=:cat)");
            params.put("cat", category);
        }
        if (phn != null && !phn.isEmpty()) {
            jpql.append(" AND bi.bill.patient.phn=:mrn");
            params.put("mrn", phn);
        }
        if (item != null) {
            jpql.append(" AND bi.item=:item");
            params.put("item", item);
        }
        if (phn != null && phn.trim().equals("")) {
            jpql.append(" AND bi.bill.patient.phn=:phn");
            params.put("phn", phn);
        }

        List<BillItem> billItems = billItemFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
        if (billItems == null) {
            return;
        }

        // Deduplicate and sort items for headers
        Set<Item> items = new TreeSet<>(Comparator.comparing(Item::getName));
        billItems.stream().map(BillItem::getItem).filter(Objects::nonNull).forEach(items::add);
        List<Item> sortedItems = new ArrayList<>(items);

        // Initialize header row with items and placeholders for totals
        headerBillAndItemDataRow = new BillAndItemDataRow();
        for (Item it : sortedItems) {
            ItemDetailsCell cell = new ItemDetailsCell();
            cell.setItem(it);
            cell.setQuentity(0.0);  // Initialize with zero for totals
            headerBillAndItemDataRow.getItemDetailCells().add(cell);
        }

        // Map to hold rows, mapped by Bill
        Map<Bill, BillAndItemDataRow> billMap = new HashMap<>();
        for (BillItem bi : billItems) {
            if (bi.getItem() == null) {
                continue;
            }

            Bill bill = bi.getBill();
            BillAndItemDataRow row = billMap.getOrDefault(bill, new BillAndItemDataRow());
            row.setBill(bill);

            if (row.getItemDetailCells().isEmpty()) {
                for (int i = 0; i < sortedItems.size(); i++) {
                    row.getItemDetailCells().add(new ItemDetailsCell());
                }
            }

            int itemIndex = sortedItems.indexOf(bi.getItem());
            if (itemIndex != -1) {
                ItemDetailsCell cell = row.getItemDetailCells().get(itemIndex);
                cell.setItem(bi.getItem());
                cell.setQuentity(bi.getQty());
                row.getItemDetailCells().set(itemIndex, cell);

                // Accumulate totals directly in the header row
                ItemDetailsCell totalCell = headerBillAndItemDataRow.getItemDetailCells().get(itemIndex);
                totalCell.setQuentity(totalCell.getQuentity() + bi.getQty());
            }

            billMap.put(bill, row);
        }

        billAndItemDataRows = new ArrayList<>(billMap.values());
    }

    public void ccSummaryReportByItem() {
        reportTimerController.trackReportExecution(() -> {
            ReportTemplateRowBundle billedBundle = new ReportTemplateRowBundle();
            billedBundle.setName("Collecting Centre Report By Item");
            billedBundle.setDescription("From : to :");
            String jpql = "select new com.divudi.core.data.ReportTemplateRow("
                    + "b.collectingCentre, "
                    + "count(bi), "
                    + "sum(bi.hospitalFee), "
                    + "sum(bi.collectingCentreFee), "
                    + "sum(bi.staffFee), "
                    + "sum(bi.netValue) "
                    + ") "
                    + " from BillItem bi join bi.bill b "
                    + " where b.retired=:ret "
                    + " and b.createdAt between :fd and :td "
                    + " and b.billTypeAtomic in :bts ";
            List<BillTypeAtomic> bts = new ArrayList<>();
            bts.add(BillTypeAtomic.CC_BILL);
            Map m = new HashMap();
            m.put("ret", false);
            m.put("fd", fromDate);
            m.put("td", toDate);
            m.put("bts", bts);
            if (institution != null) {
                jpql += " and b.institution=:ins ";
                m.put("ins", institution);
            }
            if (department != null) {
                jpql += " and b.department=:dep ";
                m.put("dep", department);
            }
            if (site != null) {
                jpql += " and b.department.site=:site ";
                m.put("site", site);
            }
            if (collectingCentre != null) {
                jpql += " and b.collectingCentre=:cc ";
                m.put("cc", collectingCentre);
            }
            if (route != null) {
                jpql += " and b.collectingCentre.route=:rou ";
                m.put("rou", route);
            }
            jpql += " group by b.collectingCentre "
                    + "order by b.collectingCentre.name ";
            List<ReportTemplateRow> rows = billItemFacade.findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);

            // Calculate the aggregate values using stream.
            long totalCount = rows.stream()
                    .mapToLong(row -> Optional.ofNullable(row.getItemCount()).orElse(0L))
                    .sum();

            double totalHospitalFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemHospitalFee()).orElse(0.0))
                    .sum();

            double totalStaffFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemProfessionalFee()).orElse(0.0))
                    .sum();

            double totalCcFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemCollectingCentreFee()).orElse(0.0))
                    .sum();

            double totalNetValue = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemNetTotal()).orElse(0.0))
                    .sum();

            // Set the calculated values to the bundle.
            billedBundle.setCount(totalCount);
            billedBundle.setHospitalTotal(totalHospitalFee);
            billedBundle.setStaffTotal(totalStaffFee);
            billedBundle.setCcTotal(totalCcFee);
            billedBundle.setTotal(totalNetValue);
            billedBundle.setReportTemplateRows(rows);

            ReportTemplateRowBundle crBundle = new ReportTemplateRowBundle();
            crBundle.setName("Collecting Centre Report By Item");
            crBundle.setDescription("From : to :");
            jpql = "select new com.divudi.core.data.ReportTemplateRow("
                    + "b.collectingCentre, "
                    + "count(bi), "
                    + "sum(bi.hospitalFee), "
                    + "sum(bi.collectingCentreFee), "
                    + "sum(bi.staffFee), "
                    + "sum(bi.netValue) "
                    + ") "
                    + " from BillItem bi join bi.bill b "
                    + " where b.retired=:ret "
                    + " and b.createdAt between :fd and :td "
                    + " and b.billTypeAtomic in :bts ";
            bts = new ArrayList<>();
            bts.add(BillTypeAtomic.CC_BILL_CANCELLATION);
            bts.add(BillTypeAtomic.CC_BILL_REFUND);
            m = new HashMap();
            m.put("ret", false);
            m.put("fd", fromDate);
            m.put("td", toDate);
            m.put("bts", bts);
            if (institution != null) {
                jpql += " and b.institution=:ins ";
                m.put("ins", institution);
            }
            if (department != null) {
                jpql += " and b.department=:dep ";
                m.put("dep", department);
            }
            if (site != null) {
                jpql += " and b.department.site=:site ";
                m.put("site", site);
            }
            if (collectingCentre != null) {
                jpql += " and b.collectingCentre=:cc ";
                m.put("cc", collectingCentre);
            }
            if (route != null) {
                jpql += " and b.collectingCentre.route=:rou ";
                m.put("rou", route);
            }
            jpql += " group by b.collectingCentre "
                    + "order by b.collectingCentre.name ";
            rows = billItemFacade.findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);

            // Calculate the aggregate values using stream.
            totalCount = rows.stream()
                    .mapToLong(row -> Optional.ofNullable(row.getItemCount()).orElse(0L))
                    .sum();

            totalHospitalFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemHospitalFee()).orElse(0.0))
                    .sum();

            totalStaffFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemProfessionalFee()).orElse(0.0))
                    .sum();

            totalCcFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemCollectingCentreFee()).orElse(0.0))
                    .sum();

            totalNetValue = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemNetTotal()).orElse(0.0))
                    .sum();

            totalCount = 0 - Math.abs(totalCount);
            // Set the calculated values to the bundle.
            crBundle.setCount(totalCount);
            crBundle.setHospitalTotal(totalHospitalFee);
            crBundle.setStaffTotal(totalStaffFee);
            crBundle.setCcTotal(totalCcFee);
            crBundle.setTotal(totalNetValue);
            crBundle.setReportTemplateRows(rows);

            bundle = combineBundles(billedBundle, crBundle);
        }, CollectionCenterReport.CC_WISE_SUMMARY_REPORT, sessionController.getLoggedUser());
    }

    // Filters for collection_center_report_print
    public Map<String, Object> getFiltersForCollectionCenterWiseSummaryReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("From date", sdf.format(getFromDate()));
        filters.put("To date", sdf.format(getToDate()));
        filters.put("Institution", institution != null ? institution.getName() : "All");
        filters.put("CC Route", route != null ? route.getName() : "All");
        filters.put("CC Name", collectingCentre != null ? collectingCentre.getName() : "All");
        return filters;
    }

    // PostProcessor for collection center wise summary report excel export
    public void postProcessCollectionCenterWiseSummaryReportExcel(Object document) {
        if (document == null) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Document is null in postProcessBillWiseItemMovementReportExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "CC Wise Summary Report");
        sheet.shiftRows(0, sheet.getLastRowNum(), 7);

        Map<String, Object> filters = getFiltersForCollectionCenterWiseSummaryReport();

        if (filters != null && !filters.isEmpty()) {
            pharmacyController.addMetaDataToExcelSheet(workbook, sheet, 0, "Collection Center Wise Summary Report", filters);
        }
    }

    public void exportPatientJourneyReportToPDF() {
        if (patientJourneyRows == null || patientJourneyRows.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        com.itextpdf.text.Font bodyFontSmall = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 8);
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();

        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Patient_Journey_Report_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Patient_Journey_Report.pdf");
        }

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        SimpleDateFormat reportSdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            com.itextpdf.text.Document document = new com.itextpdf.text.Document(com.itextpdf.text.PageSize.A4.rotate());
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open();

            if (institutionName != null && !institutionName.isEmpty()) {
                document.add(new com.itextpdf.text.Paragraph(institutionName, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new com.itextpdf.text.Paragraph("Patient Journey Report", com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 16)));
            document.add(new com.itextpdf.text.Paragraph("Date: " + reportSdf.format(new Date()), com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 12)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            int columnCount = 7; 
            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths = new float[]{0.5f, 1.5f, 1.5f, 2f, 1.5f, 3f, 1.5f};
            String[] headers = new String[]{"S. No.", "Transaction Date", "Visit No", "Transaction Name", "Transaction Number", "Description", "User"};

            table.setWidths(columnWidths);

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase(header, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 8)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }

            int indexRow = 1;
            for (PatientJourneyRow row : patientJourneyRows) {
                table.addCell(textCell(String.valueOf(indexRow), bodyFontSmall));
                table.addCell(textCell(row.getTransactionDate() != null ? sdf.format(row.getTransactionDate()) : "-", bodyFontSmall));
                table.addCell(textCell(row.getVisitNo() != null ? row.getVisitNo() : "-", bodyFontSmall));
                table.addCell(textCell(row.getTransactionName() != null ? row.getTransactionName() : "-", bodyFontSmall));
                table.addCell(textCell(row.getTransactionNumber() != null ? row.getTransactionNumber() : "-", bodyFontSmall));
                table.addCell(textCell(row.getDescription() != null ? row.getDescription() : "-", bodyFontSmall));
                table.addCell(textCell(row.getUserName() != null ? row.getUserName() : "-", bodyFontSmall));
                indexRow++;
            }

            document.add(table);
            document.close();
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Error exporting Patient Journey Report to PDF", e);
        }
    }

    public void exportCollectionCenterWiseSummaryReportToPDF() {
        if (bundle == null || bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        com.itextpdf.text.Font bodyFontSmall = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 8);
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Cc_wise_summary_report_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Cc_wise_summary_report.pdf");
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        DecimalFormat df = new DecimalFormat("#,##0.##");
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            com.itextpdf.text.Document document = new com.itextpdf.text.Document(com.itextpdf.text.PageSize.A4.rotate());
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open();

            if (institutionName != null && !institutionName.isEmpty()) {
                document.add(new com.itextpdf.text.Paragraph(institutionName, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new com.itextpdf.text.Paragraph("Collection Center Wise Summary Report", com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 16)));
            document.add(new com.itextpdf.text.Paragraph("Date: " + sdf.format(new Date()), com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 12)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            int columnCount = 9;

            Map<String, Object> filters = getFiltersForCollectionCenterWiseSummaryReport();
            com.itextpdf.text.pdf.PdfPTable infoTable = pharmacyController.createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            columnWidths = new float[]{0.5f, 1f, 3f, 2f, 1f, 2f, 2f, 2f, 2f};
            headers = new String[]{"S. No.", "CC Code", "CC Name", "CC Route", "Count", "Hos. Fee", "CC Fee", "Staff Fee", "Net Total"};

            table.setWidths(columnWidths);

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase(header, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 8)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }
            int indexRow = 1;
            for (ReportTemplateRow row : bundle.getReportTemplateRows()) {
                table.addCell(textCell(String.valueOf(indexRow), bodyFontSmall));
                Institution cc = row.getInstitution();
                table.addCell(textCell(cc != null ? cc.getCode() : "-", bodyFontSmall));
                table.addCell(textCell(cc != null ? cc.getName() : "-", bodyFontSmall));
                table.addCell(textCell(cc != null && cc.getRoute() != null ? cc.getRoute().getName() : "-", bodyFontSmall));

                table.addCell(numCell(row.getItemCount(), bodyFontSmall));
                table.addCell(numCell(row.getItemHospitalFee(), bodyFontSmall));
                table.addCell(numCell(row.getItemCollectingCentreFee(), bodyFontSmall));
                table.addCell(numCell(row.getItemProfessionalFee(), bodyFontSmall));
                table.addCell(numCell(row.getItemNetTotal(), bodyFontSmall));
                indexRow++;

            }
            com.itextpdf.text.pdf.PdfPCell footerCell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase("Total", com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 10)));
            footerCell.setColspan(4);
            footerCell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            footerCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            table.addCell(footerCell);
            table.addCell(numCell(bundle.getCount(), bodyFontSmall));
            table.addCell(numCell(bundle.getHospitalTotal(), bodyFontSmall));
            table.addCell(numCell(bundle.getCcTotal(), bodyFontSmall));
            table.addCell(numCell(bundle.getStaffTotal(), bodyFontSmall));
            table.addCell(numCell(bundle.getTotal(), bodyFontSmall));

            document.add(table);
            document.close();
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(ReportController.class
                    .getName()).log(Level.SEVERE, "Error exporting Test Wise Count Report to PDF", e);
        }
    }

    public void ccSummaryReportByBill() {
        reportTimerController.trackReportExecution(() -> {
            ReportTemplateRowBundle billedBundle = new ReportTemplateRowBundle();
            billedBundle.setName("Collecting Centre Report By Item");
            billedBundle.setDescription("From : to :");
            String jpql = "select new com.divudi.core.data.ReportTemplateRow("
                    + "b.collectingCentre, "
                    + "count(b), "
                    + "sum(b.totalHospitalFee), "
                    + "sum(b.totalCenterFee), "
                    + "sum(b.totalStaffFee), "
                    + "sum(b.netTotal) "
                    + ") "
                    + " from Bill b "
                    + " where b.retired=:ret "
                    + " and b.createdAt between :fd and :td "
                    + " and b.billTypeAtomic in :bts ";
            List<BillTypeAtomic> bts = new ArrayList<>();
            bts.add(BillTypeAtomic.CC_BILL);
            Map m = new HashMap();
            m.put("ret", false);
            m.put("fd", fromDate);
            m.put("td", toDate);
            m.put("bts", bts);
            if (institution != null) {
                jpql += " and b.institution=:ins ";
                m.put("ins", institution);
            }
            if (department != null) {
                jpql += " and b.department=:dep ";
                m.put("dep", department);
            }
            if (site != null) {
                jpql += " and b.department.site=:site ";
                m.put("site", site);
            }
            if (collectingCentre != null) {
                jpql += " and b.collectingCentre=:cc ";
                m.put("cc", collectingCentre);
            }
            if (route != null) {
                jpql += " and b.collectingCentre.route=:rou ";
                m.put("rou", route);
            }
            jpql += " group by b.collectingCentre "
                    + "order by b.collectingCentre.name ";
            List<ReportTemplateRow> rows = billItemFacade.findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);

            // Calculate the aggregate values using stream.
            long totalCount = rows.stream()
                    .mapToLong(row -> Optional.ofNullable(row.getItemCount()).orElse(0L))
                    .sum();

            double totalHospitalFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemHospitalFee()).orElse(0.0))
                    .sum();

            double totalStaffFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemProfessionalFee()).orElse(0.0))
                    .sum();

            double totalCcFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemCollectingCentreFee()).orElse(0.0))
                    .sum();

            double totalNetValue = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemNetTotal()).orElse(0.0))
                    .sum();

            // Set the calculated values to the bundle.
            billedBundle.setCount(totalCount);
            billedBundle.setHospitalTotal(totalHospitalFee);
            billedBundle.setStaffTotal(totalStaffFee);
            billedBundle.setCcTotal(totalCcFee);
            billedBundle.setTotal(totalNetValue);
            billedBundle.setReportTemplateRows(rows);

            ReportTemplateRowBundle crBundle = new ReportTemplateRowBundle();
            crBundle.setName("Collecting Centre Report By Item");
            crBundle.setDescription("From : to :");
            jpql = "select new com.divudi.core.data.ReportTemplateRow("
                    + "b.collectingCentre, "
                    + "count(b), "
                    + "sum(b.totalHospitalFee), "
                    + "sum(b.totalCenterFee), "
                    + "sum(b.totalStaffFee), "
                    + "sum(b.netTotal) "
                    + ") "
                    + " from Bill b "
                    + " where b.retired=:ret "
                    + " and b.createdAt between :fd and :td "
                    + " and b.billTypeAtomic in :bts ";
            bts = new ArrayList<>();
            bts.add(BillTypeAtomic.CC_BILL_CANCELLATION);
            bts.add(BillTypeAtomic.CC_BILL_REFUND);
            m = new HashMap();
            m.put("ret", false);
            m.put("fd", fromDate);
            m.put("td", toDate);
            m.put("bts", bts);
            if (institution != null) {
                jpql += " and b.institution=:ins ";
                m.put("ins", institution);
            }
            if (department != null) {
                jpql += " and b.department=:dep ";
                m.put("dep", department);
            }
            if (site != null) {
                jpql += " and b.department.site=:site ";
                m.put("site", site);
            }
            if (collectingCentre != null) {
                jpql += " and b.collectingCentre=:cc ";
                m.put("cc", collectingCentre);
            }
            if (route != null) {
                jpql += " and b.collectingCentre.route=:rou ";
                m.put("rou", route);
            }
            jpql += " group by b.collectingCentre "
                    + "order by b.collectingCentre.name ";
            rows = billItemFacade.findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);

            // Calculate the aggregate values using stream.
            totalCount = rows.stream()
                    .mapToLong(row -> Optional.ofNullable(row.getItemCount()).orElse(0L))
                    .sum();

            totalHospitalFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemHospitalFee()).orElse(0.0))
                    .sum();

            totalStaffFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemProfessionalFee()).orElse(0.0))
                    .sum();

            totalCcFee = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemCollectingCentreFee()).orElse(0.0))
                    .sum();

            totalNetValue = rows.stream()
                    .mapToDouble(row -> Optional.ofNullable(row.getItemNetTotal()).orElse(0.0))
                    .sum();

            // Set the calculated values to the bundle.
            crBundle.setCount(totalCount);
            crBundle.setHospitalTotal(totalHospitalFee);
            crBundle.setStaffTotal(totalStaffFee);
            crBundle.setCcTotal(totalCcFee);
            crBundle.setTotal(totalNetValue);
            crBundle.setReportTemplateRows(rows);

            bundle = combineBundles(billedBundle, crBundle);
        }, CollectionCenterReport.CC_WISE_SUMMARY_REPORT, sessionController.getLoggedUser());
    }

    public ReportTemplateRowBundle combineBundles(ReportTemplateRowBundle billedBundle, ReportTemplateRowBundle crBundle) {
        ReportTemplateRowBundle combinedBundle = new ReportTemplateRowBundle();
        combinedBundle.setName("Combined Collecting Centre Report By Item");
        combinedBundle.setDescription("From : to :");

        Map<Institution, ReportTemplateRow> combinedResults = new HashMap<>();
        // Process the billed bundle
        // Process the billed bundle
        // Process the billed bundle
        // Process the billed bundle
        // Process the billed bundle
        // Process the billed bundle
        // Process the billed bundle
        // Process the billed bundle
        for (ReportTemplateRow row : billedBundle.getReportTemplateRows()) {
            Institution institution = row.getInstitution();
            combinedResults.putIfAbsent(institution, new ReportTemplateRow(institution, 0L, 0.0, 0.0, 0.0, 0.0));
            ReportTemplateRow existingRow = combinedResults.get(institution);

            existingRow.setItemCount(existingRow.getItemCount() + row.getItemCount());
            existingRow.setItemHospitalFee(existingRow.getItemHospitalFee() + row.getItemHospitalFee());
            existingRow.setItemCollectingCentreFee(existingRow.getItemCollectingCentreFee() + row.getItemCollectingCentreFee());
            existingRow.setItemProfessionalFee(existingRow.getItemProfessionalFee() + row.getItemProfessionalFee());
            existingRow.setItemNetTotal(existingRow.getItemNetTotal() + row.getItemNetTotal());

        }
        // Process the CR bundle and adjust by taking absolute values and subtracting
        // Process the CR bundle and adjust by taking absolute values and subtracting
        // Process the CR bundle and adjust by taking absolute values and subtracting
        // Process the CR bundle and adjust by taking absolute values and subtracting
        for (ReportTemplateRow row : crBundle.getReportTemplateRows()) {
            Institution institution = row.getInstitution();
            combinedResults.putIfAbsent(institution, new ReportTemplateRow(institution, 0L, 0.0, 0.0, 0.0, 0.0));
            ReportTemplateRow existingRow = combinedResults.get(institution);

            existingRow.setItemCount(existingRow.getItemCount() - row.getItemCount());  // Subtract the count
            existingRow.setItemHospitalFee(existingRow.getItemHospitalFee() - Math.abs(row.getItemHospitalFee()));  // Subtract the absolute value
            existingRow.setItemCollectingCentreFee(existingRow.getItemCollectingCentreFee() - Math.abs(row.getItemCollectingCentreFee()));
            existingRow.setItemProfessionalFee(existingRow.getItemProfessionalFee() + row.getItemProfessionalFee());  // Assuming this is correctly negative
            existingRow.setItemNetTotal(existingRow.getItemNetTotal() - Math.abs(row.getItemNetTotal()));

        }

        combinedBundle.setReportTemplateRows(new ArrayList<>(combinedResults.values()));
        // Debug output for totals
        // Debug output for totals
        // Debug output for totals
        // Debug output for totals
        // Debug output for totals
        // Debug output for totals
        long totalCount = combinedResults.values().stream().mapToLong(ReportTemplateRow::getItemCount).sum();
        double totalHospitalFee = combinedResults.values().stream().mapToDouble(ReportTemplateRow::getItemHospitalFee).sum();
        double totalCCFee = combinedResults.values().stream().mapToDouble(ReportTemplateRow::getItemCollectingCentreFee).sum();
        double totalProfessionalFee = combinedResults.values().stream().mapToDouble(ReportTemplateRow::getItemProfessionalFee).sum();
        double totalNet = combinedResults.values().stream().mapToDouble(ReportTemplateRow::getItemNetTotal).sum();

        combinedBundle.setCount(totalCount);
        combinedBundle.setTotal(totalNet);
        combinedBundle.setHospitalTotal(totalHospitalFee);
        combinedBundle.setCcTotal(totalCCFee);
        combinedBundle.setStaffTotal(totalProfessionalFee);

        return combinedBundle;
    }

    public void createPatientDepositSummary() {
        String jpql = "select pdh"
                + " from PatientDepositHistory pdh"
                + " where pdh.retired=:ret"
                + " and pdh.patientDeposit.patient = :p ";

        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        Patient pt = patientController.getCurrent();
        m.put("p", pt);

        jpql += " AND pdh.createdAt BETWEEN :fromDate AND :toDate";
        m.put("fromDate", getFromDate());
        m.put("toDate", getToDate());

        patientDepositHistories = patientDepositHistoryFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);

        calculateTotals();
    }

    private void calculateTotals() {

        // Check if patientDepositHistories contains data
        if (patientDepositHistories == null || patientDepositHistories.isEmpty()) {
            return;
        }

        totalCredit = 0.0;
        totalDebit = 0.0;

        for (PatientDepositHistory pdh : patientDepositHistories) {
            double transactionValue = pdh.getTransactionValue();

            // Add to totalCredit if transactionValue > 0
            if (transactionValue > 0) {
                totalCredit += transactionValue;
            } // Add to totalDebit if transactionValue < 0
            else if (transactionValue < 0) {
                totalDebit += transactionValue;
            }
        }

    }

    public void createReferringDoctorWiseRevenueReport() {
        reportTimerController.trackReportExecution(() -> {
            switch (reportType) {
                case "Detail":
                    createReferringDoctorWiseRevenueDetailedReport();
                    break;
                case "Summary":
                    createReferringDoctorWiseRevenueSummaryReport();
                    break;
                default:
                    createReferringDoctorWiseRevenueDetailedReport();
            }
        }, ManagementReports.REFERRING_DOCTOR_WISE_REVENUE_REPORT, sessionController.getLoggedUser());
    }

    public void createReferringDoctorWiseRevenueDetailedReport() {
        String jpql = "select bi"
                + " from BillItem bi"
                + " where bi.retired=:ret"
                + " and bi.bill.referredBy IS NOT NULL ";

        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);

        if (institution != null) {
            jpql += " AND (bi.bill.institution = :ins or bi.bill.toInstitution=:ins) ";
            params.put("ins", institution);
        }

        if (department != null) {
            jpql += " AND (bi.bill.department = :dep)";
            params.put("dep", department);
        }

        if (site != null) {
            jpql += " AND bi.bill.department.site = :site";
            params.put("site", site);
        }

        if (toInstitution != null) {
            jpql += " AND bi.bill.toInstitution = :toIns";
            params.put("toIns", toInstitution);
        }

        if (toDepartment != null) {
            jpql += " AND bi.bill.toDepartment = :toDep";
            params.put("toDep", toDepartment);
        }

        if (category != null) {
            jpql += " AND bi.item.category = :cat";
            params.put("cat", category);
        }

//        if (investigation != null) {
//            jpql += " AND bi.patientInvestigation.investigation = :inv";
//            m.put("inv", investigation);
//        }
        if (item != null) {
            jpql += " AND bi.item = :item";
            params.put("item", item);
        }

        if (type != null && (type.equalsIgnoreCase("cc") || type.equalsIgnoreCase("ip"))) {
            jpql += " AND bi.bill.ipOpOrCc = :type";
            params.put("type", type);
        }

        if (type != null && type.equalsIgnoreCase("op")) {
            jpql += " AND (bi.bill.ipOpOrCc = :type OR bi.bill.ipOpOrCc IS NULL)";
            params.put("type", type);
        }

        if (type != null && type.equalsIgnoreCase("cc")) {
            if (collectingCentre != null) {
                jpql += " AND bi.bill.collectingCentre = :cc";
                params.put("cc", collectingCentre);
            }
        } else {
            collectingCentre = null;
        }

        if (doctor != null) {
            jpql += " AND bi.bill.referredBy = :doc";
            params.put("doc", doctor);
        }

        if (speciality != null) {
            jpql += " AND bi.bill.referredBy.speciality = :speci";
            params.put("speci", speciality);
        }

        jpql += " AND bi.createdAt BETWEEN :fromDate AND :toDate";
        params.put("fromDate", getFromDate());
        params.put("toDate", getToDate());

        billItems = (List<BillItem>) billItemFacade.findLightsByJpql(jpql, params, TemporalType.TIMESTAMP);

        // Initialize totals
        hospitalFeeTotal = 0.0;
        ccFeeTotal = 0.0;
        staffFeeTotal = 0.0;
        grossFeeTotal = 0.0;
        discountTotal = 0.0;
        netTotal = 0.0;

        if (billItems != null) {
            for (BillItem billItem : billItems) {
                hospitalFeeTotal += billItem.getHospitalFee();
                ccFeeTotal += billItem.getCollectingCentreFee();
                staffFeeTotal += billItem.getStaffFee();
                grossFeeTotal += billItem.getGrossValue();
                discountTotal += billItem.getDiscount();
                netTotal += billItem.getNetValue();
            }
        }
    }

    public void createReferringDoctorWiseRevenueSummaryReport() {
        String jpql = "select new com.divudi.core.data.TestWiseCountReport("
                + "bi.bill.referredBy.person, "
                + "count(bi.item.name), "
                + "sum(bi.hospitalFee), "
                + "sum(bi.collectingCentreFee), "
                + "sum(bi.staffFee), "
                + "sum(bi.discount), "
                + "sum(bi.netValue), "
                + "bi "
                + ") "
                + "from BillItem bi "
                + "where bi.retired = :ret ";

        Map<String, Object> params = new HashMap<>();

        if (institution != null) {
            jpql += " AND (bi.bill.institution = :ins or bi.bill.toInstitution=:ins) ";
            params.put("ins", institution);
        }

        if (department != null) {
            jpql += "AND (bi.bill.department = :dep)";
            params.put("dep", department);
        }

        if (site != null) {
            jpql += " AND bi.bill.department.site = :site";
            params.put("site", site);
        }

        if (toInstitution != null) {
            jpql += " AND bi.bill.toInstitution = :toIns";
            params.put("toIns", toInstitution);
        }

        if (toDepartment != null) {
            jpql += " AND bi.bill.toDepartment = :toDep";
            params.put("toDep", toDepartment);
        }

        if (category != null) {
            jpql += " AND bi.item.category = :cat";
            params.put("cat", category);
        }

//        if (investigation != null) {
//            jpql += " AND bi.patientInvestigation.investigation = :inv";
//            params.put("inv", investigation);
//        }
        if (item != null) {
            jpql += " AND bi.item = :item";
            params.put("item", item);
        }

        if (type != null && (type.equalsIgnoreCase("cc") || type.equalsIgnoreCase("ip"))) {
            jpql += " AND bi.bill.ipOpOrCc = :type";
            params.put("type", type);
        }

        if (type != null && type.equalsIgnoreCase("op")) {
            jpql += " AND (bi.bill.ipOpOrCc = :type OR bi.bill.ipOpOrCc IS NULL)";
            params.put("type", type);
        }

        if (type != null && type.equalsIgnoreCase("cc")) {
            if (collectingCentre != null) {
                jpql += " AND bi.bill.collectingCentre = :cc";
                params.put("cc", collectingCentre);
            }
        } else {
            collectingCentre = null;
        }

        if (doctor != null) {
            jpql += " AND bi.bill.referredBy = :doc";
            params.put("doc", doctor);
        }

        if (speciality != null) {
            jpql += " AND bi.bill.referredBy.speciality = :speci";
            params.put("speci", speciality);
        }

        jpql += " AND bi.bill.createdAt between :fd and :td "
                + " AND bi.bill.referredBy IS NOT NULL "
                + " GROUP BY bi.bill.referredBy.person, bi";

        params.put("ret", false);
        params.put("fd", fromDate);
        params.put("td", toDate);

        List<TestWiseCountReport> rawResults = (List<TestWiseCountReport>) billItemFacade.findLightsByJpql(jpql, params, TemporalType.TIMESTAMP);

        Map<String, TestWiseCountReport> resultMap = new HashMap<>();

        for (TestWiseCountReport result : rawResults) {
            String doctorName = result.getDoctor().getNameWithTitle();
            TestWiseCountReport existingResult = resultMap.get(doctorName);

            boolean isCancelled = result.getBillItem().getBill() instanceof CancelledBill;
            boolean isRefunded = result.getBillItem().getBill() instanceof RefundBill;

            if (existingResult == null) {
                if (isCancelled || isRefunded) {
                    result.setCount(-Math.abs(result.getCount()));
                }
                existingResult = result;
            } else if (!(isCancelled || isRefunded)) {
                existingResult.setCount(existingResult.getCount() + result.getCount());
                existingResult.setHosFee(existingResult.getHosFee() + result.getHosFee());
                existingResult.setCcFee(existingResult.getCcFee() + result.getCcFee());
                existingResult.setProFee(existingResult.getProFee() + result.getProFee());
                existingResult.setTotal(existingResult.getTotal() + result.getTotal());
                existingResult.setDiscount(existingResult.getDiscount() + result.getDiscount());
            } else {
                existingResult.setCount(existingResult.getCount() - Math.abs(result.getCount()));
                existingResult.setHosFee(existingResult.getHosFee() - Math.abs(result.getHosFee()));
                existingResult.setCcFee(existingResult.getCcFee() - Math.abs(result.getCcFee()));
                existingResult.setProFee(existingResult.getProFee() - Math.abs(result.getProFee()));
                existingResult.setTotal(existingResult.getTotal() - Math.abs(result.getTotal()));
                existingResult.setDiscount(existingResult.getDiscount() - Math.abs(result.getDiscount()));
            }

            resultMap.put(doctorName, existingResult);
        }

        // Convert the map to a list for further processing or reporting
        testWiseCounts = new ArrayList<>(resultMap.values());

        // Initialize totals
        totalCount = 0.0;
        totalHosFee = 0.0;
        totalCCFee = 0.0;
        totalProFee = 0.0;
        totalNetTotal = 0.0;
        totalDiscount = 0.0;
        totalNetHosFee = 0.0;

        // Calculate total values based on `nonCancelledAndRefundedList`
        for (TestWiseCountReport twc : testWiseCounts) {
            totalCount += twc.getCount();
            totalHosFee += (twc.getHosFee());
            totalCCFee += twc.getCcFee();
            totalProFee += twc.getProFee();
            totalNetTotal += twc.getTotal();
            totalDiscount += twc.getDiscount();
            totalNetHosFee += twc.getHosFee();
        }

        // Use `cancelledAndRefundedList` and `nonCancelledAndRefundedList` as needed for further reporting
    }

    public String fromDateFormatted() {
        return new SimpleDateFormat("dd_MM_yyyy").format(fromDate);
    }

    public String toDateFormatted() {
        return new SimpleDateFormat("dd_MM_yyyy").format(toDate);
    }

    public String getReportHeader() {
        return "Date From: " + fromDateFormatted()
                + " To: " + toDateFormatted()
                + "   |   Site: " + (site == null ? "All institutions" : site.getName())
                + "   |   Department: " + (department == null ? "All departments" : department.getName())
                + "   |   Service Group: " + (category == null ? "All service groups" : category.getName())
                + "   |   Service Name: " + (item == null ? "All services" : item.getName())
                + "   |   Visit type: " + (type == null ? "All visit types" : type)
                + "   |   Speciality: " + (speciality == null ? "Any speciality" : speciality.getName())
                + "   |   Consultant: " + (doctor == null ? "All Consultants" : doctor.getName());
    }

    private String fmt(Object v) {
        if (v == null) {
            return "-";
        }
        if (v instanceof BigDecimal) {
            return ((BigDecimal) v).setScale(2, RoundingMode.HALF_UP).toString();
        }
        if (v instanceof Number) {
            return String.format("%,.2f", ((Number) v).doubleValue());
        }
        return v.toString();
    }

    private com.itextpdf.text.pdf.PdfPCell textCell(String text, com.itextpdf.text.Font font) {
        com.itextpdf.text.pdf.PdfPCell cell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase(text == null ? "-" : text, font));
        cell.setPadding(2f); // smaller padding
        cell.setVerticalAlignment(com.itextpdf.text.Element.ALIGN_MIDDLE);
        cell.setHorizontalAlignment(com.itextpdf.text.Element.ALIGN_LEFT);
        return cell;
    }

    private com.itextpdf.text.pdf.PdfPCell numCell(Object val, com.itextpdf.text.Font font) {
        String s = fmt(val);   // your existing formatter

        com.itextpdf.text.pdf.PdfPCell cell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase(s, font));
        cell.setPadding(2f);
        cell.setVerticalAlignment(com.itextpdf.text.Element.ALIGN_MIDDLE);
        cell.setHorizontalAlignment(com.itextpdf.text.Element.ALIGN_RIGHT);
        return cell;
    }

    public void exportReferringDoctorWiseRevenueDetailPDF() {
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();

        List<BillItem> rows = getBillItems();
        if (rows == null || rows.isEmpty()) {
            JsfUtil.addErrorMessage("No data available to export");
            return;
        }

        String fileName = "referring_doctor_wise_detailed_report_"
                + fromDateFormatted() + "_to_" + toDateFormatted() + ".pdf";

        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy HH:mm");
        com.itextpdf.text.Font bodyFontSmall
                = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 7);

        com.itextpdf.text.Document document = null;
        OutputStream out = null;

        try {
            externalContext.responseReset();
            externalContext.setResponseContentType("application/pdf");
            externalContext.setResponseHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

            out = externalContext.getResponseOutputStream();

            document = new com.itextpdf.text.Document(com.itextpdf.text.PageSize.A4.rotate(), 10f, 10f, 12f, 12f);
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open();

            document.add(new com.itextpdf.text.Paragraph(fileName,
                    com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 8)));
            document.add(new com.itextpdf.text.Paragraph(getReportHeader(),
                    com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 8)));
            document.add(new com.itextpdf.text.Paragraph("Generated On: " + sdf.format(new Date()),
                    com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 8)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(11);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{1f, 3f, 3f, 2f, 3f, 2f, 2f, 2f, 2f, 2f, 2f});

            String[] headers = {
                "S.No", "Invoice No.", "Referring Doctor", "Service Name", "Date",
                "Status", "CC Amount", "Hos. Amount", "Pro. Amount", "Dis. Amount", "Net Amount"
            };

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell
                        = new com.itextpdf.text.pdf.PdfPCell(
                                new com.itextpdf.text.Phrase(header,
                                        com.itextpdf.text.FontFactory.getFont(
                                                com.itextpdf.text.FontFactory.HELVETICA_BOLD, 8)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }

            int index = 1;
            for (BillItem f : rows) {
                table.addCell(numCell(index++, bodyFontSmall));
                table.addCell(textCell(f.getBill().getDeptId(), bodyFontSmall));
                table.addCell(textCell(
                        f.getBill().getReferredBy() != null && f.getBill().getReferredBy().getPerson() != null
                        ? f.getBill().getReferredBy().getPerson().getNameWithTitle()
                        : "-",
                        bodyFontSmall));
                table.addCell(textCell(f.getItem() != null ? f.getItem().getName() : "-", bodyFontSmall));
                table.addCell(textCell(
                        f.getBill().getCreatedAt() != null ? sdf.format(f.getBill().getCreatedAt()) : "-",
                        bodyFontSmall));

                PatientInvestigation pi = patientInvestigationController.getPatientInvestigationFromBillItem(f);
                String statusText = (pi != null && pi.getStatus() != null) ? pi.getStatus().toString() : "-";
                table.addCell(textCell(statusText, bodyFontSmall));

                table.addCell(numCell(f.getCollectingCentreFee(), bodyFontSmall));
                table.addCell(numCell(f.getHospitalFee(), bodyFontSmall));
                table.addCell(numCell(f.getStaffFee(), bodyFontSmall));
                table.addCell(numCell(f.getDiscount(), bodyFontSmall));
                table.addCell(numCell(f.getNetValue(), bodyFontSmall));
            }

            com.itextpdf.text.pdf.PdfPCell footerCell
                    = new com.itextpdf.text.pdf.PdfPCell(
                            new com.itextpdf.text.Phrase("Total",
                                    com.itextpdf.text.FontFactory.getFont(
                                            com.itextpdf.text.FontFactory.HELVETICA_BOLD, 10)));
            footerCell.setColspan(6);
            footerCell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            footerCell.setHorizontalAlignment(com.itextpdf.text.Element.ALIGN_CENTER);
            table.addCell(footerCell);

            table.addCell(numCell(ccFeeTotal, bodyFontSmall));
            table.addCell(numCell(hospitalFeeTotal, bodyFontSmall));
            table.addCell(numCell(staffFeeTotal, bodyFontSmall));
            table.addCell(numCell(discountTotal, bodyFontSmall));
            table.addCell(numCell(netTotal, bodyFontSmall));

            document.add(table);

        } catch (Exception e) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Error generating detailed PDF", e);
        } finally {
            if (document != null && document.isOpen()) {
                document.close();
            }
            context.responseComplete();
        }
    }

    public void referringDoctorWiseRevenueSummaryReportPDF() {
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();

        List<TestWiseCountReport> rows = getTestWiseCounts();
        if (rows == null || rows.isEmpty()) {
            JsfUtil.addErrorMessage("No data available to export");
            return;
        }

        String fileName = "referring_doctor_wise_summary_report_"
                + fromDateFormatted() + "_to_" + toDateFormatted() + ".pdf";

        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy HH:mm");
        com.itextpdf.text.Font bodyFontSmall
                = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 7);

        com.itextpdf.text.Document document = null;
        OutputStream out = null;

        try {
            externalContext.responseReset();
            externalContext.setResponseContentType("application/pdf");
            externalContext.setResponseHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

            out = externalContext.getResponseOutputStream();

            document = new com.itextpdf.text.Document(com.itextpdf.text.PageSize.A4.rotate(), 10f, 10f, 12f, 12f);
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open();

            document.add(new com.itextpdf.text.Paragraph(fileName,
                    com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 8)));
            document.add(new com.itextpdf.text.Paragraph(getReportHeader(),
                    com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 8)));
            document.add(new com.itextpdf.text.Paragraph("Generated On: " + sdf.format(new Date()),
                    com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 8)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(10);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{1f, 3f, 3f, 1f, 2f, 2f, 2f, 2f, 2f, 2f});

            String[] headers = {
                "S.No", "Referring Doctor", "Agent Name", "Total Count", "Gross Amount",
                "Hos. Amount", "CC Amount", "Dis. Amount", "Pro. Amount", "Net Amount"
            };

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell
                        = new com.itextpdf.text.pdf.PdfPCell(
                                new com.itextpdf.text.Phrase(header,
                                        com.itextpdf.text.FontFactory.getFont(
                                                com.itextpdf.text.FontFactory.HELVETICA_BOLD, 8)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }

            int index = 1;
            for (TestWiseCountReport f : rows) {
                table.addCell(numCell(index++, bodyFontSmall));

                table.addCell(textCell(
                        f.getDoctor() != null ? f.getDoctor().getNameWithTitle() : "-",
                        bodyFontSmall));

                table.addCell(textCell(
                        f.getBillItem() != null
                        && f.getBillItem().getBill() != null
                        && f.getBillItem().getBill().getCollectingCentre() != null
                        ? f.getBillItem().getBill().getCollectingCentre().getName()
                        : "-",
                        bodyFontSmall));

                table.addCell(numCell(f.getCount(), bodyFontSmall));
                table.addCell(numCell(f.getTotal() + f.getDiscount(), bodyFontSmall));
                table.addCell(numCell(f.getHosFee(), bodyFontSmall));
                table.addCell(numCell(f.getCcFee(), bodyFontSmall));
                table.addCell(numCell(f.getDiscount(), bodyFontSmall));
                table.addCell(numCell(f.getProFee(), bodyFontSmall));
                table.addCell(numCell(f.getTotal(), bodyFontSmall));
            }

            com.itextpdf.text.pdf.PdfPCell footerCell
                    = new com.itextpdf.text.pdf.PdfPCell(
                            new com.itextpdf.text.Phrase("Total",
                                    com.itextpdf.text.FontFactory.getFont(
                                            com.itextpdf.text.FontFactory.HELVETICA_BOLD, 10)));
            footerCell.setColspan(3);
            footerCell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            footerCell.setHorizontalAlignment(com.itextpdf.text.Element.ALIGN_RIGHT);
            table.addCell(footerCell);

            table.addCell(numCell(totalCount, bodyFontSmall));
            table.addCell(numCell(totalNetTotal + totalDiscount, bodyFontSmall));
            table.addCell(numCell(totalHosFee, bodyFontSmall));
            table.addCell(numCell(totalCCFee, bodyFontSmall));
            table.addCell(numCell(totalDiscount, bodyFontSmall));
            table.addCell(numCell(totalProFee, bodyFontSmall));
            table.addCell(numCell(totalNetTotal, bodyFontSmall));

            document.add(table);

        } catch (Exception e) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Error generating summary PDF", e);
        } finally {
            if (document != null && document.isOpen()) {
                document.close();
            }
            context.responseComplete();
        }
    }

    public void postProcessExcel(Object document) {
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0); // ✅ Sheet exists now

        // Shift all existing rows down by 2 to make room for title rows
        int titleRows = 2;
        sheet.shiftRows(0, sheet.getLastRowNum(), titleRows);

        // --- Row 0: Main Title ---
        XSSFRow titleRow = sheet.createRow(0);
        titleRow.setHeightInPoints(40);

        XSSFCell titleCell = titleRow.createCell(0);
        titleCell.setCellValue(getReportHeader());

        XSSFCellStyle titleStyle = workbook.createCellStyle();
        XSSFFont titleFont = workbook.createFont();
        titleFont.setBold(true);
        titleFont.setFontHeightInPoints((short) 12);
        titleFont.setColor(IndexedColors.BLACK.getIndex());
        titleStyle.setFont(titleFont);
        titleStyle.setWrapText(true);
        titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        titleStyle.setAlignment(HorizontalAlignment.CENTER);
        titleStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        titleStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        titleCell.setCellStyle(titleStyle);

        //     --- Row 1: Subtitle (date, etc.) ---
        XSSFRow subRow = sheet.createRow(1);
        subRow.setHeightInPoints(20);
        XSSFCell subCell = subRow.createCell(0);
        subCell.setCellValue("Generated on: " + new java.util.Date());

        XSSFCellStyle subStyle = workbook.createCellStyle();
        XSSFFont subFont = workbook.createFont();
        subFont.setItalic(true);
        subFont.setFontHeightInPoints((short) 12);
        subStyle.setFont(subFont);
        subStyle.setAlignment(HorizontalAlignment.CENTER);
        subCell.setCellStyle(subStyle);
        subCell.setCellStyle(subStyle);

        // --- Merge title across all columns ---
        XSSFRow headerRow = sheet.getRow(titleRows);
        int lastCol = headerRow != null ? headerRow.getLastCellNum() - 1 : 9;

        if (lastCol < 1) {
            lastCol = 9; // fallback
        }
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, lastCol));
        sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, lastCol));
    }

    public double getTotalCredit() {
        return totalCredit;
    }

    public double getTotalDebit() {
        return totalDebit;
    }

    public void processCollectionCenterBalance() {
        reportTimerController.trackReportExecution(() -> {
            bundle = new ReportTemplateRowBundle();
            String jpql;
            Map<String, Object> parameters = new HashMap<>();

            // JPQL query to fetch the last unique AgentHistory for each collecting centre (agency)
            jpql = "select new com.divudi.core.data.ReportTemplateRow(ah) "
                    + " from AgentHistory ah "
                    + " where ah.retired <> :ret "
                    + " and ah.createdAt < :hxDate "
                    + " and ah.agency.institutionType=:insType "
                    + " and ah.id = (select max(subAh.id) "
                    + " from AgentHistory subAh "
                    + " where subAh.retired <> :ret "
                    + " and subAh.agency = ah.agency "
                    + " and subAh.agency.institutionType=:insType  "
                    + " and subAh.createdAt < :hxDate)";

            Date nextDayStart = CommonFunctions.getNextDateStart(getFromDate());

            parameters.put("ret", true);
            parameters.put("hxDate", nextDayStart);  // Ensure this is the first millisecond of the next day
            parameters.put("insType", InstitutionType.CollectingCentre);  // Ensure correct type is passed

            if (collectingCentre != null) {
                jpql += " and ah.agency = :cc";
                parameters.put("cc", collectingCentre);
            }

            // Fetch the results and convert to ReportTemplateRow
            List<ReportTemplateRow> results = (List<ReportTemplateRow>) institutionFacade.findLightsByJpql(jpql, parameters, TemporalType.TIMESTAMP);

            bundle.setReportTemplateRows(results);
        }, CollectionCenterReport.COLLECTION_CENTER_BALANCE_REPORT, sessionController.getLoggedUser());
    }

    // Filters for collection_center_report_print
    public Map<String, Object> getFiltersForCollectionCenterBalanceReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("Date", sdf.format(getFromDate()));
        filters.put("Collection Center Name", collectingCentre != null ? collectingCentre.getName() : "All");
        return filters;
    }

    // PostProcessor for bill_wise_item_movement_report excel export
    public void postProcessCollectionCenterBalanceReportExcel(Object document) {
        if (document == null) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Document is null in postProcessBillWiseItemMovementReportExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "CC Balance Report");
        sheet.shiftRows(0, sheet.getLastRowNum(), 7);

        Map<String, Object> filters = getFiltersForCollectionCenterBalanceReport();

        if (filters != null && !filters.isEmpty()) {
            pharmacyController.addMetaDataToExcelSheet(workbook, sheet, 0, "Collection Center Balance Report", filters);
        }
    }

    public void exportCollectionCenterBalanceReportToPDF() {
        if (bundle == null || bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        com.itextpdf.text.Font bodyFontSmall = com.itextpdf.text.FontFactory.getFont(
                com.itextpdf.text.FontFactory.HELVETICA, 8);

        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();

        String dates = CommonFunctions.dateRangeForFileName(
                fromDate, toDate,
                sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition",
                    "attachment; filename=Collection_center_balance_report_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition",
                    "attachment; filename=Collection_center_balance_report.pdf");
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        String institutionName = sessionController.getInstitution() != null
                ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {

            com.itextpdf.text.Document document = new com.itextpdf.text.Document(
                    com.itextpdf.text.PageSize.A4.rotate());
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open(); // ✅ fixed from [document.open](http://document.open)()

            if (!institutionName.isEmpty()) {
                document.add(new com.itextpdf.text.Paragraph(institutionName,
                        com.itextpdf.text.FontFactory.getFont(
                                com.itextpdf.text.FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new com.itextpdf.text.Paragraph("Collection Center Balance Report",
                    com.itextpdf.text.FontFactory.getFont(
                            com.itextpdf.text.FontFactory.HELVETICA_BOLD, 16)));
            document.add(new com.itextpdf.text.Paragraph("Date: " + sdf.format(new Date()),
                    com.itextpdf.text.FontFactory.getFont(
                            com.itextpdf.text.FontFactory.HELVETICA, 12)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            // ✅ All colors now use iText BaseColor instead of java.awt.Color
            com.itextpdf.text.BaseColor black = new com.itextpdf.text.BaseColor(0, 0, 0);
            com.itextpdf.text.BaseColor lightGray = new com.itextpdf.text.BaseColor(245, 245, 245);
            com.itextpdf.text.BaseColor borderGray = new com.itextpdf.text.BaseColor(180, 180, 180);

            // ✅ Font now uses iText Font class with iText BaseColor
            com.itextpdf.text.Font labelFont = new com.itextpdf.text.Font(
                    com.itextpdf.text.Font.FontFamily.HELVETICA, 9f,
                    com.itextpdf.text.Font.BOLD, black);
            com.itextpdf.text.Font valueFont = new com.itextpdf.text.Font(
                    com.itextpdf.text.Font.FontFamily.HELVETICA, 9f,
                    com.itextpdf.text.Font.NORMAL, black);

            // ── Filter Table ──────────────────────────────────────────────────
            com.itextpdf.text.pdf.PdfPTable filterTable
                    = new com.itextpdf.text.pdf.PdfPTable(4);
            filterTable.setWidthPercentage(100f);
            filterTable.setWidths(new float[]{18f, 32f, 18f, 32f});
            filterTable.setSpacingAfter(10f);

            Map<String, Object> filters = getFiltersForCollectionCenterBalanceReport();
            List<Map.Entry<String, Object>> entries = new ArrayList<>(filters.entrySet());
            int totalEntries = entries.size();
            int cols = 2;

            for (Map.Entry<String, Object> entry : entries) {

                // ✅ Label cell — fully iText
                com.itextpdf.text.pdf.PdfPCell labelCell = new com.itextpdf.text.pdf.PdfPCell(
                        new com.itextpdf.text.Phrase(entry.getKey(), labelFont));
                labelCell.setBorderColor(borderGray);
                labelCell.setBorderWidth(0.5f);
                labelCell.setPadding(4f);
                labelCell.setBackgroundColor(lightGray);
                filterTable.addCell(labelCell);

                // ✅ Value cell — fully iText
                String val = entry.getValue() != null ? entry.getValue().toString() : "";
                com.itextpdf.text.pdf.PdfPCell valueCell = new com.itextpdf.text.pdf.PdfPCell(
                        new com.itextpdf.text.Phrase(val, valueFont));
                valueCell.setBorderColor(borderGray);
                valueCell.setBorderWidth(0.5f);
                valueCell.setPadding(4f);
                filterTable.addCell(valueCell);
            }

            // ── Pad last row if needed ────────────────────────────────────────
            int remainder = totalEntries % cols;
            if (remainder != 0) {
                int emptyCells = (cols - remainder) * 2;
                for (int i = 0; i < emptyCells; i++) {
                    // ✅ Empty cell — fully iText
                    com.itextpdf.text.pdf.PdfPCell empty = new com.itextpdf.text.pdf.PdfPCell(
                            new com.itextpdf.text.Phrase(""));
                    empty.setBorderColor(borderGray);
                    empty.setBorderWidth(0.5f);
                    empty.setPadding(4f);
                    filterTable.addCell(empty);
                }
            }
            document.add(filterTable);

            // ── Data Table ────────────────────────────────────────────────────
            int columnCount = 8;
            com.itextpdf.text.pdf.PdfPTable table
                    = new com.itextpdf.text.pdf.PdfPTable(columnCount);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{0.5f, 3f, 2f, 2f, 2f, 1f, 1f, 1f});

            // ✅ Fixed [S.No](http://S.No) markdown artifact → plain "S.No"
            String[] headers = {"S.No", "CC Name", "CC Route", "CC Code",
                "CC Phone No.", "CC Credit Limit", "Max Credit Limit", "CC Balance"};

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell = new com.itextpdf.text.pdf.PdfPCell(
                        new com.itextpdf.text.Phrase(header,
                                com.itextpdf.text.FontFactory.getFont(
                                        com.itextpdf.text.FontFactory.HELVETICA_BOLD, 7)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }

            List<ReportTemplateRow> rows = bundle.getReportTemplateRows();
            int indexNumber = 1;
            for (ReportTemplateRow row : rows) {
                AgentHistory ac = row.getAgentHistory();
                Institution acc = ac.getAgency();

                table.addCell(textCell(String.valueOf(indexNumber), bodyFontSmall));
                table.addCell(textCell(acc.getName(), bodyFontSmall));
                table.addCell(textCell(acc.getRoute() != null ? acc.getRoute().getName() : "-", bodyFontSmall));
                table.addCell(textCell(acc.getCode(), bodyFontSmall));
                table.addCell(textCell(acc.getPhone(), bodyFontSmall));
                table.addCell(numCell(acc.getAllowedCreditLimit(), bodyFontSmall));
                table.addCell(numCell(acc.getMaxCreditLimit(), bodyFontSmall)); // ⚠️ duplicate — verify correct field
                table.addCell(numCell(ac.getBalanceAfterTransaction(), bodyFontSmall));
                indexNumber++;
            }

            document.add(table);
            document.close();
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(ReportController.class.getName())
                    .log(Level.SEVERE, "Error exporting Collection Center Balance Report to PDF", e);
        }
    }

    public void processCurrentCollectionCenterBalance() {
        bundle = new ReportTemplateRowBundle();
        String jpql;
        Map<String, Object> parameters = new HashMap<>();

        // JPQL query to fetch the last unique AgentHistory for each collecting centre (agency)
        jpql = "select new com.divudi.core.data.ReportTemplateRow(cc) "
                + " from Institution cc "
                + " where cc.retired <> :ret "
                + " and cc.institutionType=:insType ";

        parameters.put("ret", true);
        parameters.put("insType", InstitutionType.CollectingCentre);

        if (collectingCentre != null) {
            jpql += " and cc=:cc";
            parameters.put("cc", collectingCentre);
        }

        // Fetch the results and convert to ReportTemplateRow
        List<ReportTemplateRow> results = (List<ReportTemplateRow>) institutionFacade.findLightsByJpql(jpql, parameters, TemporalType.TIMESTAMP);

        bundle.setReportTemplateRows(results);
    }

    public void processIncomeBillCounts() {
        try {
            if (reportViewType == null) {
                reportViewType = ReportViewType.BY_BILL;
            }
            switch (reportViewType) {
                case BY_BILL:
                    processIncomeBillCountsByBill();
                    break;
                case BY_BILL_ITEM:
                    processIncomeBillCountsByBillItem();
                    break;
                default:
                    processIncomeBillCountsByBillItem();
            }
        } catch (Exception e) {
            JsfUtil.addErrorMessage(e, "Error processing report");
        }
    }

    public void processIncomeBillCountsByBillItem() {
        bundle = new ReportTemplateRowBundle();
        ReportTemplateRowBundle opdServicesBundle = new ReportTemplateRowBundle("OPD Services");
        ReportTemplateRowBundle inpatientServicesBundle = new ReportTemplateRowBundle("Inpatient Services");
        ReportTemplateRowBundle outpatientPharmacyBundle = new ReportTemplateRowBundle("OPD Pharmacy");
        ReportTemplateRowBundle inpatientPharmacyBundle = new ReportTemplateRowBundle("Inpatient Pharmacy");
        ReportTemplateRowBundle ccBundle = new ReportTemplateRowBundle("Collection Centres");

        billAnalyticsService.fillBundleForOpdServiceCounts(opdServicesBundle, fromDate, toDate);
        billAnalyticsService.fillBundleForInpatientServiceCounts(inpatientServicesBundle, fromDate, toDate);
        billAnalyticsService.fillBundleForOpdPharmacyCounts(outpatientPharmacyBundle, fromDate, toDate);
        billAnalyticsService.fillBundleForInpatientPharmacyCounts(inpatientPharmacyBundle, fromDate, toDate);
        billAnalyticsService.fillBundleForCollectionCentreServiceCounts(ccBundle, fromDate, toDate);

        bundle.getBundles().add(opdServicesBundle);
        bundle.getBundles().add(inpatientServicesBundle);

        bundle.getBundles().add(outpatientPharmacyBundle);
        bundle.getBundles().add(inpatientPharmacyBundle);

        bundle.getBundles().add(ccBundle);

    }

    public void processIncomeBillCountsByBill() {
        JsfUtil.addErrorMessage("Not Supported Yet");
    }

    public void processCollectingCentreBook() {
        reportTimerController.trackReportExecution(() -> {
            String sql;
            HashMap m = new HashMap();
            sql = "select a from AgentReferenceBook a "
                    + " where a.retired=false "
                    + " and a.deactivate=false "
                    + " and a.createdAt between :fd and :td "
                    + " and a.fullyUtilized=false ";

            if (collectingCentre != null) {
                sql += "and a.institution=:ins order by a.id";
                m.put("ins", collectingCentre);
            }
            m.put("fd", fromDate);
            m.put("td", toDate);

            agentReferenceBooks = agentReferenceBookFacade.findByJpql(sql, m, TemporalType.TIMESTAMP);
        }, CollectionCenterReport.COLLECTION_CENTER_BOOK_REPORT, sessionController.getLoggedUser());
    }

    // Filters for laboratory_workload_report
    public Map<String, Object> getFiltersForCollectionCenterBookReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("From Date", sdf.format(getFromDate()));
        filters.put("To Date", sdf.format(getToDate()));
        filters.put("CC Name", collectingCentre != null ? collectingCentre.getName() : "All");

        return filters;
    }

    public void exportCollectionCenterBookReportToPDF() {
        if (agentReferenceBooks == null || agentReferenceBooks.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        com.itextpdf.text.Font bodyFontSmall = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 6);
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Collection_center_book_report_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Collection_center_book_report.pdf");
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        DecimalFormat df = new DecimalFormat("#,##0.##");
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            com.itextpdf.text.Document document = new com.itextpdf.text.Document(com.itextpdf.text.PageSize.A4.rotate());
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open();

            if (institutionName != null && !institutionName.isEmpty()) {
                document.add(new com.itextpdf.text.Paragraph(institutionName, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new com.itextpdf.text.Paragraph("Collection Center Book Report", com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 16)));
            document.add(new com.itextpdf.text.Paragraph("Date: " + sdf.format(new Date()), com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 12)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            int columnCount = 18;
            Map<String, Object> filters = getFiltersForCollectionCenterBookReport();
            com.itextpdf.text.pdf.PdfPTable infoTable = pharmacyController.createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            headers = new String[]{"S.No", "CC Code", "CC Name", "Contact person", "CC Phone No.", "Email", "Address", "Standard Credit", "Allowed Credit", "Max Credit", "Balance", "CC Book No.", "Starting Reference Number", "Ending Reference Number", "Creater", "Created Date", "Editor", "Edited Date"};
            columnWidths = new float[]{0.5f, 1f, 2f, 2f, 1f, 1f, 2f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 2f, 2f, 2f, 2f};

            table.setWidths(columnWidths);

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase(header, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 7)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }

            // list of the sanple carrier reports
            List<AgentReferenceBook> rows = agentReferenceBooks;
            int indexNumber = 1;
            for (AgentReferenceBook row : rows) {
                table.addCell(textCell(String.valueOf(indexNumber), bodyFontSmall));
                table.addCell(textCell(row.getInstitution().getCode(), bodyFontSmall));
                table.addCell(textCell(row.getInstitution().getName(), bodyFontSmall));
                table.addCell(textCell(row.getInstitution().getOwnerName(), bodyFontSmall));
                table.addCell(textCell(row.getInstitution().getPhone(), bodyFontSmall));
                table.addCell(textCell(row.getInstitution().getEmail(), bodyFontSmall));
                table.addCell(textCell(row.getInstitution().getAddress(), bodyFontSmall));
                table.addCell(numCell(row.getInstitution().getStandardCreditLimit(), bodyFontSmall));
                table.addCell(numCell(row.getInstitution().getAllowedCreditLimit(), bodyFontSmall));
                table.addCell(numCell(row.getInstitution().getMaxCreditLimit(), bodyFontSmall));
                table.addCell(numCell(row.getInstitution().getBallance(), bodyFontSmall));
                table.addCell(textCell(row.getStrbookNumber(), bodyFontSmall));
                table.addCell(textCell(String.valueOf(row.getStartingReferenceNumber()), bodyFontSmall));
                table.addCell(textCell(String.valueOf(row.getEndingReferenceNumber()), bodyFontSmall));
                table.addCell(textCell(row.getCreater().getWebUserPerson().getName(), bodyFontSmall));
                table.addCell(textCell(row.getCreatedAt() != null ? sdf.format(row.getCreatedAt()) : "-", bodyFontSmall));
                table.addCell(textCell(row.getEditor() != null ? row.getEditor().getName() : "-", bodyFontSmall));
                table.addCell(textCell(row.getEditedAt() != null ? sdf.format(row.getEditedAt()) : "-", bodyFontSmall));
                indexNumber += 1;
            }
            document.add(table);
            document.close();
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(ReportsController.class
                    .getName()).log(Level.SEVERE, "Error exporting Test Wise Count Report to PDF", e);
        }
    }

    // PostProcessor for collection center recipt report excel export
    public void postProcessCollectionCenterBookReportExcel(Object document) {
        if (document == null) {
            Logger.getLogger(ReportsController.class.getName()).log(Level.SEVERE, "Document is null in postProcessBillWiseItemMovementReportExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(ReportsController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "Collection Center Book Report");
        sheet.shiftRows(0, sheet.getLastRowNum(), 7);

        Map<String, Object> filters = getFiltersForCollectionCenterBookReport();

        if (filters != null && !filters.isEmpty()) {
            pharmacyController.addMetaDataToExcelSheet(workbook, sheet, 0, "Collection Center Book Report", filters);
        }
    }

    public void createDebtorSettlement() {
        reportTimerController.trackReportExecution(() -> {
            StringBuilder jpql = new StringBuilder(
                    "SELECT bi FROM BillItem bi "
                    + "WHERE bi.retired = :ret "
                    + "AND bi.bill.billTypeAtomic IN :btas");
            Map<String, Object> m = new HashMap<>();
            m.put("ret", false);
            List<BillTypeAtomic> btas = new ArrayList<>();
            btas.add(BillTypeAtomic.OPD_CREDIT_COMPANY_PAYMENT_RECEIVED);
            btas.add(BillTypeAtomic.OPD_CREDIT_COMPANY_PAYMENT_CANCELLATION);
            m.put("btas", btas);
            if (institution != null) {
                jpql.append(" AND bi.bill.fromInstitution = :cc");
                m.put("cc", institution);
            }
            jpql.append(" AND bi.createdAt BETWEEN :fromDate AND :toDate");
            m.put("fromDate", getFromDate());
            m.put("toDate", getToDate());

            billItems = billItemFacade.findByJpql(jpql.toString(), m, TemporalType.TIMESTAMP);

            if (selectedVoucherStatusOnDebtorSettlement != null) {
                // Filter the bills list based on the statusFilter
                billItems = filterBillsByStatus(billItems, selectedVoucherStatusOnDebtorSettlement);
            }

            Set<Bill> processedBills = new HashSet<>();
            netTotal = 0.0;

            for (BillItem bi : billItems) {
                Bill bill = bi.getBill();
                if (bill != null && !processedBills.contains(bill)) {
                    switch (bi.getBill().getBillTypeAtomic()) {
                        case OPD_CREDIT_COMPANY_PAYMENT_RECEIVED:
                            netTotal += Math.abs(bill.getTotal());
                            break;
                        case OPD_CREDIT_COMPANY_PAYMENT_CANCELLATION:
                            netTotal -= Math.abs(bill.getTotal());
                            break;
                        default:
                            continue;
                    }

                    processedBills.add(bill);
                }
            }
        }, FinancialReport.DEBTOR_SETTLEMENT_REPORT, sessionController.getLoggedUser());
    }

    private List<BillItem> filterBillsByStatus(List<BillItem> billItems, String statusFilter) {
        List<BillItem> filteredBillItems = new ArrayList<>();

        for (BillItem bi : billItems) {
            String status = classifyVoucherSettlementStatus(bi);

            // Only add bills that match the status filter
            if (status.equals(statusFilter)) {
                filteredBillItems.add(bi);
            }
        }

        return filteredBillItems; // Return the filtered list of bills
    }

    private String classifyVoucherSettlementStatus(BillItem billitem) {

        if (billitem == null) {
            return "Unsettled";
        }

        Bill ref = billitem.getReferenceBill();
        if (ref == null) {
            return "Unsettled";
        }
        // safe equality check
        if (Objects.equals(ref.getPaidAmount(), ref.getNetTotal())) {
            return "Settled";
        }
        // numeric comparison (primitive or compareTo for BigDecimal)
        if (ref.getNetTotal() > ref.getPaidAmount()) {
            return "Partially Settled";
        }

        return "Unsettled"; // Default case for safety
    }

    public void processPettyCashPayment() {
        reportTimerController.trackReportExecution(() -> {
            String jpql = "SELECT pc "
                    + "FROM Bill pc "
                    + "WHERE pc.retired = :ret "
                    + "AND pc.billTypeAtomic = :bta ";

            Map<String, Object> m = new HashMap<>();
            m.put("ret", false);
            m.put("bta", BillTypeAtomic.PETTY_CASH_PRE);

            if (toDepartment != null) {
                jpql += " AND pc.toDepartment=:dpt ";
                m.put("dpt", toDepartment);
            }

            if (toStaff != null) {
                jpql += " AND pc.staff=:st ";
                m.put("st", toStaff);
            }

            if (institution != null) {
                jpql += " AND pc.institution=:ins ";
                m.put("ins", institution);
            }

            if (site != null) {
                jpql += " AND pc.department.site=:site ";
                m.put("site", site);
            }

            if (department != null) {
                jpql += " AND pc.department=:dept ";
                m.put("dept", department);
            }

            if (webUser != null) {
                jpql += " AND pc.creater=:wu ";
                m.put("wu", webUser);
            }

            jpql += "AND pc.createdAt BETWEEN :fromDate AND :toDate";
            m.put("fromDate", getFromDate());
            m.put("toDate", getToDate());

            bills = billFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);

            netTotal = 0.0;

            for (Bill b : bills) {
                netTotal += b.getTotal();
            }
        }, FinancialReport.PETTY_CASH_REPORT, sessionController.getLoggedUser());
    }

    public String navigatetoOPDLabReportByMenu() {
        return "/lab/report_for_opd_print?faces-redirect=true";
    }

    public String navigateToPrescriptionSummaryReport() {
        return "/pharmacy/prescription_summary_report?faces-redirect=true";
    }

    public String navigateToPrescriptionList() {
        return prescriptionListController.navigateToPrescriptionList();
    }

    public String navigateToCourierLabReportsPrint() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/courier_lab_report_print?faces-redirect=true";
    }

    public String navigateToCCReportsPrint() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/collection_center_report_print?faces-redirect=true";
    }

    public String navigateToCCCurrentBalanceReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/collection_center_current_balance_report?faces-redirect=true";
    }

    public String navigateToCCBalanceReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/collection_center_balance_report?faces-redirect=true";
    }

    public String navigateToCCReceiptReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/collection_center_recipt_reports?faces-redirect=true";
    }

    public String navigateToCCBillWiseDetailReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/collection_center_bill_wise_detail_report?faces-redirect=true";
    }

    public String navigateToCCWiseInvoiceListReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/collection_center_wise_invoice_list_report?faces-redirect=true";
    }

    public String navigateToCCStatementReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/collection_center_statement_report?faces-redirect=true";
    }

    public String navigateToCCWiseSummaryReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/collection_center_wise_summary_report?faces-redirect=true";
    }

    public String navigateToTestWiseCountReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/collection_center_test_wise_count_report?faces-redirect=true";
    }

    public String navigateToCCRouteAnalysisReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/route_analysis_report?faces-redirect=true";
    }

    public String navigateToCCBookReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/collection_center_book_report?faces-redirect=true";
    }

    public String navigateToCCBookWiseDetail() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/collection_centre_book_wise_detail?faces-redirect=true";
    }

    public String navigateToCCInvestigationListReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/cc_investigation_list?faces-redirect=true";
    }

    public String navigateToCCBillItemListReport() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/collectionCenterReports/cc_bill_item_list?faces-redirect=true";
    }

    public String navigateToDashboard() {
        setReportTemplateFileIndexName("/reports/index.xhtml");
        return "/reports/dashboard/dashboard?faces-redirect=true";
    }

    private Person person;

    public String navigateToPrescriptionListFromPrescriptionSummery(Long personId) {
        if (personId == null || personId == 0) {
            JsfUtil.addErrorMessage("This row has no referring doctor to list bills for");
            return "";
        }

        person = personController.findPerson(personId);

        doctor = doctorController.findDoctor(person);

        if (doctor == null) {
            JsfUtil.addErrorMessage("No doctor record found for this referring doctor");
            return "";
        }

        return prescriptionListController.navigateToPrescriptionListForDoctor(doctor, fromDate, toDate, department);
    }

    public void makeNull() {
        doctor = null;
        prescriptionSummaryReportRows = null;
        fromDate = null;
        toDate = null;
        person = null;
    }

    public void processCollectingCentreBillWiseDetailReport() {
        String jpql = "select bill "
                + " from Bill bill "
                + " where bill.retired=:ret"
                + " and bill.billDate between :fd and :td "
                + " and bill.billType = :bType";

        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bType", BillType.CollectingCentreBill);

        if (route != null) {
            jpql += " and bill.fromInstitution.route = :route ";
            m.put("route", route);
        }

        if (institution != null) {
            jpql += " and bill.institution = :ins ";
            m.put("ins", institution);
        }

        if (collectingCentre != null) {
            jpql += " and bill.fromInstitution = :cc ";
            m.put("cc", collectingCentre);
        }

        if (toDepartment != null) {
            jpql += " and bill.toDepartment = :dep ";
            m.put("dep", toDepartment);
        }

        if (phn != null && !phn.isEmpty()) {
            jpql += " and bill.patient.phn = :phn ";
            m.put("phn", phn);
        }

        if (invoiceNumber != null && !invoiceNumber.isEmpty()) {
            jpql += " and bill.deptId = :inv ";
            m.put("inv", invoiceNumber);
        }

//        if (itemLight != null) {
//            jpql += " and bi.item.id = :item ";
//            m.put("item", itemLight.getId());
//        }
        if (doctor != null) {
            jpql += " and bill.referredBy = :refDoc ";
            m.put("refDoc", doctor);
        }

//        if (status != null) {
//            jpql += " and billItemStatus = :status ";
//            m.put("status", status);
//        }
        bills = billFacade.findByJpql(jpql, m);
    }

    public ReportController() {
    }

    public void processPatientJourney() {
        patientJourneyRows = new ArrayList<>();
        if (fromDate == null || toDate == null) {
            JsfUtil.addErrorMessage("Please select From Date and To Date.");
            return;
        }
        if (patient == null) {
            JsfUtil.addErrorMessage("Please select a patient.");
            return;
        }

        Map<String, Object> params = new HashMap<>();
        String jpql = "select new com.divudi.core.data.dto.PatientJourneyRow("
                + " b.createdAt,"
                + " b.deptId,"
                + " b.billTypeAtomic,"
                + " b.billType,"
                + " b.deptId,"
                + " b.comments,"
                + " b.paymentMemo,"
                + " cr.name)"
                + " from Bill b"
                + " left join b.creater cr"
                + " where b.retired=false"
                + " and coalesce(b.createdAt, b.billDate) between :fd and :td"
                + " and b.patient=:pt";
        params.put("fd", fromDate);
        params.put("td", toDate);
        params.put("pt", patient);

        List<PatientJourneyRow> billRows
                = (List<PatientJourneyRow>) billFacade.findLightsByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (billRows != null) {
            patientJourneyRows.addAll(billRows);
        }

        String peJpql = "select pe.dateOfAdmission, pe.timeOfAdmission, pe.fromTime, "
                + " pe.dateOfDischarge, pe.timeOfDischarge, pe.toTime, "
                + " pe.bhtNo, pe.encounterId, at.name, cr.name, "
                + " pe.patientEncounterType, pe.encounterType "
                + " from PatientEncounter pe"
                + " left join pe.admissionType at"
                + " left join pe.creater cr"
                + " where pe.retired=false"
                + " and pe.patient=:pt"
                + " and (coalesce(pe.dateOfAdmission, pe.timeOfAdmission, pe.fromTime) between :fd and :td"
                + " or coalesce(pe.dateOfDischarge, pe.timeOfDischarge, pe.toTime) between :fd and :td)";

        List<Object[]> encounters = peFacade.findObjectArrayByJpql(peJpql, params, TemporalType.TIMESTAMP);
        if (encounters != null) {
            for (Object[] row : encounters) {
                addEncounterRows(row);
            }
        }

        patientJourneyRows.sort(Comparator.comparing(
                PatientJourneyRow::getTransactionDate,
                Comparator.nullsLast(Date::compareTo)));
    }

    private void addEncounterRows(Object[] row) {
        if (row == null || row.length < 10) {
            return;
        }
        Date dateOfAdmission = (Date) row[0];
        Date timeOfAdmission = (Date) row[1];
        Date fromTime = (Date) row[2];
        Date dateOfDischarge = (Date) row[3];
        Date timeOfDischarge = (Date) row[4];
        Date toTime = (Date) row[5];
        String bhtNo = (String) row[6];
        Long encounterId = (Long) row[7];
        String admissionTypeName = (String) row[8];
        String userName = (String) row[9];
        PatientEncounterType patientEncounterType = null;
        EncounterType encounterType = null;
        if (row.length >= 12) {
            patientEncounterType = (PatientEncounterType) row[10];
            encounterType = (EncounterType) row[11];
        }
        boolean opdVisit = patientEncounterType == PatientEncounterType.OpdVisit
                || encounterType == EncounterType.Opd;

        String visitNo = firstNonEmpty(bhtNo, encounterId != null ? encounterId.toString() : null);

        Date admissionDate = firstNonNullDate(dateOfAdmission, timeOfAdmission, fromTime);
        if (admissionDate != null) {
            String description = admissionTypeName != null ? admissionTypeName : (opdVisit ? "OPD Visit" : "");
            patientJourneyRows.add(new PatientJourneyRow(
                    admissionDate,
                    visitNo,
                    opdVisit ? "OPD Visit" : "Admission",
                    visitNo,
                    description,
                    userName != null ? userName : ""));
        }

        Date dischargeDate = firstNonNullDate(dateOfDischarge, timeOfDischarge, toTime);
        if (dischargeDate != null) {
            patientJourneyRows.add(new PatientJourneyRow(
                    dischargeDate,
                    visitNo,
                    "Discharge",
                    visitNo,
                    "Discharged",
                    userName != null ? userName : ""));
        }
    }

    private String firstNonEmpty(String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return "";
    }

    private Date firstNonNullDate(Date... values) {
        if (values == null) {
            return null;
        }
        for (Date value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    // Modified by Dr M H B Ariyaratne with assistance from ChatGPT from OpenAI.
    public void processLabTestCount() {
        reportTimerController.trackReportExecution(() -> {
            String jpql = "select new com.divudi.core.data.ItemCount(bi.item.category.name, bi.item.name, count(bi.item)) "
                    + " from BillItem bi "
                    + " where bi.bill.createdAt between :fd and :td "
                    + " and bi.bill.billTypeAtomic IN :bType "
                    + " and TYPE(bi.item) = Investigation ";
            Map<String, Object> baseParams = new HashMap<>();
            baseParams.put("fd", fromDate);
            baseParams.put("td", toDate);

            if (fromInstitution != null) {
                jpql += " and bi.bill.fromInstitution=:fi ";
                baseParams.put("fi", fromInstitution);
            }

            if (toInstitution != null) {
                jpql += " and bi.bill.toInstitution=:ti ";
                baseParams.put("ti", toInstitution);
            }

            if (fromDepartment != null) {
                jpql += " and bi.bill.fromDepartment=:fdept ";
                baseParams.put("fdept", fromDepartment);
            }

            if (machine != null) {
                jpql += " and bi.item.machine=:machine ";
                baseParams.put("machine", machine);
            }

            if (institution != null) {
                jpql += " and bi.bill.institution = :ins ";
                baseParams.put("ins", institution);
            }

            if (department != null) {
                jpql += " and bi.bill.department = :dep ";
                baseParams.put("dep", department);
            }

            if (site != null) {
                jpql += " and bi.bill.department.site = :site ";
                baseParams.put("site", site);
            }

            if (siteIds != null && !siteIds.isEmpty()) {
                jpql += " and bi.bill.department.site.id in :siteIds";

                baseParams.put("siteIds", siteIds);
            }

            List<BillTypeAtomic> bTypes = Arrays.asList(
                    BillTypeAtomic.OPD_BILL_WITH_PAYMENT,
                    BillTypeAtomic.OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER,
                    BillTypeAtomic.CC_BILL,
                    BillTypeAtomic.PACKAGE_OPD_BILL_WITH_PAYMENT,
                    BillTypeAtomic.INWARD_SERVICE_BILL);

            jpql += " group by bi.item.category.name, bi.item.name ";
            jpql += " order by bi.item.category.name, bi.item.name";

            Map<String, Object> qParams = new HashMap<>(baseParams);
            qParams.put("bType", bTypes);  // Use 'bType' for IN clause// Unchecked cast here
            List<ItemCount> allLabTestCounts = (List<ItemCount>) billItemFacade.findLightsByJpql(jpql, qParams, TemporalType.TIMESTAMP);

            if (allLabTestCounts == null) {
                allLabTestCounts = new ArrayList<>();
            }

            qParams = new HashMap<>(baseParams);
            qParams.put("bType", Arrays.asList(BillTypeAtomic.OPD_BILL_CANCELLATION, BillTypeAtomic.OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION, BillTypeAtomic.PACKAGE_OPD_BILL_CANCELLATION, BillTypeAtomic.PACKAGE_OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION, BillTypeAtomic.CC_BILL_CANCELLATION, BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION, BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION));
            List<ItemCount> cancelTestCounts = (List<ItemCount>) billItemFacade.findLightsByJpql(jpql, qParams, TemporalType.TIMESTAMP);

            if (cancelTestCounts == null) {
                cancelTestCounts = new ArrayList<>();
            }

            // Now fetch results for OpdBillRefund (use a list for single bType)
            qParams = new HashMap<>(baseParams);
            qParams.put("bType", Arrays.asList(BillTypeAtomic.OPD_BILL_REFUND, BillTypeAtomic.PACKAGE_OPD_BILL_REFUND, BillTypeAtomic.CC_BILL_REFUND, BillTypeAtomic.INWARD_SERVICE_BILL_REFUND));
            List<ItemCount> refundTestCounts = (List<ItemCount>) billItemFacade.findLightsByJpql(jpql, qParams, TemporalType.TIMESTAMP);

            if (refundTestCounts == null) {
                refundTestCounts = new ArrayList<>();
            }

            Map<String, CategoryCount> categoryReports = new HashMap<>();

            List<ItemCount> adjustmentsList = new ArrayList<>();
            adjustmentsList.addAll(cancelTestCounts);
            adjustmentsList.addAll(refundTestCounts);

            for (ItemCount adjustment : adjustmentsList) {
                boolean found = false;
                for (ItemCount original : allLabTestCounts) {
                    if (original.getCategory().equals(adjustment.getCategory()) && original.getTestName().equals(adjustment.getTestName())) {
                        original.setTestCount(original.getTestCount() - adjustment.getTestCount());
                        found = true;
                        break;
                    }
                }

                if (!found) {
                    // If not found in allLabTestCounts, treat it as a new item with negative count
                    ItemCount negativeItem = new ItemCount(adjustment.getCategory(), adjustment.getTestName(), -adjustment.getTestCount());
                    allLabTestCounts.add(negativeItem);
                }
            }

            //Add All Lab Test Count
            for (ItemCount count : allLabTestCounts) {
//            if (count.getTestCount() != 0.0) {
                categoryReports.computeIfAbsent(count.getCategory(), k -> new CategoryCount(k, new ArrayList<>(), 0L)).getItems().add(count);
                categoryReports.get(count.getCategory()).setTotal(categoryReports.get(count.getCategory()).getTotal() + count.getTestCount());
//            }
            }

            // Convert the map values to a list to be used in the JSF page
            reportList = new ArrayList<>(categoryReports.values());

            calculateTotalTestCount();
        }, LaboratoryReport.COLLECTION_CENTER_STATEMENT_REPORT, sessionController.getLoggedUser());
    }

    public String returnSiteIdsString() {
        if (siteIds == null || siteIds.isEmpty()) {
            return "All";
        }
        StringBuilder sb = new StringBuilder();
        for (Object element : (List<?>) siteIds) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            Institution siteName = institutionController.findInstitution(String.valueOf(element));
            sb.append(siteName.getName());
        }
        return sb.toString();
    }

    // Filters for test count report
    public Map<String, Object> getFiltersForTestCountReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("From Date", sdf.format(getFromDate()));
        filters.put("To Date", sdf.format(getToDate()));
        filters.put("Analyzer", machine != null ? machine.getName() : "All");
        filters.put("Institution", institution != null ? institution.getName() : "All");
        filters.put("Site", siteIds != null && !siteIds.isEmpty() ? returnSiteIdsString() : "All");
        filters.put("Department", department != null ? department.getName() : "All");
        return filters;
    }

    // pdf exporting method for test count report
    public void exportTestCountReportToPDF() {
        if (reportList == null || reportList.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        com.itextpdf.text.Font headerFont = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 9);
        com.itextpdf.text.Font categoryFont = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 8);
        com.itextpdf.text.Font bodyFont = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 8);
        com.itextpdf.text.Font footerFont = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 9);

        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();

        String dates = CommonFunctions.dateRangeForFileName(
                fromDate, toDate,
                sessionController.getApplicationPreference().getLongDateFormat());
        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition",
                    "attachment; filename=Test_counts_report_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition",
                    "attachment; filename=Test_counts_report.pdf");
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        String institutionName = sessionController.getInstitution() != null
                ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            com.itextpdf.text.Document document
                    = new com.itextpdf.text.Document(com.itextpdf.text.PageSize.A4.rotate());
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open();

            // ── Title block ──────────────────────────────────────────────────────
            if (institutionName != null && !institutionName.isEmpty()) {
                document.add(new com.itextpdf.text.Paragraph(institutionName,
                        com.itextpdf.text.FontFactory.getFont(
                                com.itextpdf.text.FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new com.itextpdf.text.Paragraph("Test Counts Report",
                    com.itextpdf.text.FontFactory.getFont(
                            com.itextpdf.text.FontFactory.HELVETICA_BOLD, 16)));
            document.add(new com.itextpdf.text.Paragraph(
                    "Date: " + sdf.format(new Date()),
                    com.itextpdf.text.FontFactory.getFont(
                            com.itextpdf.text.FontFactory.HELVETICA, 12)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            // ── Optional filter info table ────────────────────────────────────────
            Map<String, Object> filters = getFiltersForTestCountReport();
            com.itextpdf.text.pdf.PdfPTable infoTable
                    = pharmacyController.createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }
            document.add(new com.itextpdf.text.Paragraph(" "));

            // ── Main table: 2 columns (Test Name | Test Count) ───────────────────
            com.itextpdf.text.pdf.PdfPTable table
                    = new com.itextpdf.text.pdf.PdfPTable(2);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{5f, 2f});

            // Column headers
            com.itextpdf.text.pdf.PdfPCell nameHeader
                    = new com.itextpdf.text.pdf.PdfPCell(
                            new com.itextpdf.text.Phrase("Test Name", headerFont));
            nameHeader.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            table.addCell(nameHeader);

            com.itextpdf.text.pdf.PdfPCell countHeader
                    = new com.itextpdf.text.pdf.PdfPCell(
                            new com.itextpdf.text.Phrase("Test Count", headerFont));
            countHeader.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            countHeader.setHorizontalAlignment(com.itextpdf.text.Element.ALIGN_RIGHT);
            table.addCell(countHeader);

            // ── Rows grouped by category (mirrors p:subTable) ────────────────────
            for (CategoryCount catReportObj : reportList) {
                // Cast to your actual category-report class
                // Replace "CategoryReport" with the real class name in your project
                CategoryCount catReport = (CategoryCount) catReportObj;

                // Sub-table header row: "Total for <Category> : <total>"
                String subHeader = "Total for " + catReport.getCategory()
                        + " : " + catReport.getTotal();
                com.itextpdf.text.pdf.PdfPCell categoryCell
                        = new com.itextpdf.text.pdf.PdfPCell(
                                new com.itextpdf.text.Phrase(subHeader, categoryFont));
                categoryCell.setColspan(2);
                categoryCell.setBackgroundColor(new com.itextpdf.text.BaseColor(220, 220, 220));
                categoryCell.setPadding(4f);
                table.addCell(categoryCell);

                // Item rows within this category
                if (catReport.getItems() != null) {
                    for (Object itemObj : catReport.getItems()) {
                        // Replace "CategoryReportItem" with the real class name
                        ItemCount item = (ItemCount) itemObj;

                        com.itextpdf.text.pdf.PdfPCell nameCell
                                = new com.itextpdf.text.pdf.PdfPCell(
                                        new com.itextpdf.text.Phrase(
                                                item.getTestName() != null ? item.getTestName() : "-",
                                                bodyFont));
                        nameCell.setPaddingLeft(8f);   // indent under category header
                        table.addCell(nameCell);

                        com.itextpdf.text.pdf.PdfPCell countCell
                                = new com.itextpdf.text.pdf.PdfPCell(
                                        new com.itextpdf.text.Phrase(
                                                String.valueOf(item.getTestCount()), bodyFont));
                        countCell.setHorizontalAlignment(com.itextpdf.text.Element.ALIGN_RIGHT);
                        table.addCell(countCell);
                    }
                }
            }

            // ── Footer row: Grand Total (mirrors <f:facet name="footer">) ─────────
            com.itextpdf.text.pdf.PdfPCell grandTotalLabelCell
                    = new com.itextpdf.text.pdf.PdfPCell(
                            new com.itextpdf.text.Phrase("Grand Total:", footerFont));
            grandTotalLabelCell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            grandTotalLabelCell.setPadding(4f);
            table.addCell(grandTotalLabelCell);

            com.itextpdf.text.pdf.PdfPCell grandTotalValueCell
                    = new com.itextpdf.text.pdf.PdfPCell(
                            new com.itextpdf.text.Phrase(
                                    String.valueOf(totalCount), footerFont));
            grandTotalValueCell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            grandTotalValueCell.setHorizontalAlignment(com.itextpdf.text.Element.ALIGN_RIGHT);
            grandTotalValueCell.setPadding(4f);
            table.addCell(grandTotalValueCell);

            document.add(table);
            document.close();
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(ReportController.class.getName())
                    .log(Level.SEVERE, "Error exporting Test Wise Count Report to PDF", e);
        }
    }

    private void calculateTotalTestCount() {
        totalCount = 0L;
        if (reportList != null) {
            for (CategoryCount categoryCount : reportList) {
                totalCount += categoryCount.getTotal();
            }
        }
    }

    public void filterOpdServiceCountBySelectedService(Long selectedItemId) {
        if (selectedItemId != null) {
            item = itemController.findItem(selectedItemId);
            doctor = null;
        }
        processOpdServiceCountDoctorWise();
    }

    public void filterOpdServiceCountBySelectedDoctor(Long selectedDoctorId) {
        if (selectedDoctorId != null) {
            doctor = doctorController.findDoctor(selectedDoctorId);
            item = null;
        }
        processOpdServiceCountDoctorWise();
    }

    public void processOpdServiceCountDoctorWise() {
        List<BillTypeAtomic> billtypes = new ArrayList<>();
        billtypes.add(BillTypeAtomic.OPD_BILL_TO_COLLECT_PAYMENT_AT_CASHIER);

        String jpql = "select new com.divudi.core.data.ItemCount(bi.bill.fromStaff.person.name, bi.bill.fromStaff.id, bi.item.name, bi.item.id, count(bi)) "
                + " from BillItem bi "
                + " where bi.bill.cancelled=:can "
                + " and bi.bill.billTypeAtomic IN :bt"
                + " and bi.bill.billDate between :fd and :td ";

        Map<String, Object> m = new HashMap<>();
        m.put("can", false);
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bt", billtypes);
        if (department != null) {
            jpql += " and bi.bill.department=:fdept ";
            m.put("fdept", department);
        }
        if (doctor != null) {
            jpql += " and bi.bill.fromStaff =:fs";
            m.put("fs", doctor);
        }
        if (item != null) {
            jpql += " and bi.item =:it";
            m.put("it", item);
        }

        jpql += " group by bi.item, bi.bill.fromStaff ";
        jpql += " order by bi.bill.fromStaff.person.name, bi.item.name";
        reportOpdServiceCount = (List<ItemCount>) billItemFacade.findLightsByJpql(jpql, m);
    }

    public void processCollectingCentreReportsToPrint() {
        String jpql = "select bi "
                + " from BillItem bi "
                + " where bi.retired=:ret"
                + " and bi.bill.billDate between :fd and :td "
                + " and bi.bill.billType = :bType";

        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bType", BillType.CollectingCentreBill);

        if (route != null) {
            jpql += " and bi.bill.fromInstitution.route = :route ";
            m.put("route", route);
        }

        if (institution != null) {
            jpql += " and bi.bill.institution = :ins ";
            m.put("ins", institution);
        }

        if (collectingCentre != null) {
            jpql += " and bi.bill.collectingCentre = :cc ";
            m.put("cc", collectingCentre);
        } else {
            jpql += " and bi.bill.collectingCentre is not null ";
        }

        if (toDepartment != null) {
            jpql += " and bi.bill.toDepartment = :dep ";
            m.put("dep", toDepartment);
        }

        if (phn != null && !phn.isEmpty()) {
            jpql += " and bi.bill.patient.phn = :phn ";
            m.put("phn", phn);
        }

        if (invoiceNumber != null && !invoiceNumber.isEmpty()) {
            jpql += " and bi.bill.deptId = :inv ";
            m.put("inv", invoiceNumber);
        }

        if (itemLight != null) {
            jpql += " and bi.item.id = :item ";
            m.put("item", itemLight.getId());
        }

        if (doctor != null) {
            jpql += " and bi.bill.referredBy = :refDoc ";
            m.put("refDoc", doctor);
        }

        if (status != null) {
            jpql += " and bi.billItemStatus = :status ";
            m.put("status", status);
        }

        billItems = billItemFacade.findByJpql(jpql, m);
    }

    //    Not COrrect
    public void listCcReportPrint() {
        reportTimerController.trackReportExecution(() -> {
            String jpql;
            Map<String, Object> params = new HashMap<>();

            jpql = "SELECT i "
                    + " FROM PatientInvestigation i "
                    + " WHERE i.retired = :ret ";

            jpql += " AND i.billItem.bill.createdAt BETWEEN :fd AND :td ";
            params.put("fd", getFromDate());
            params.put("td", getToDate());

            if (institution != null) {
                jpql += " AND i.billItem.bill.creater.institution.name = :orderedInstitution ";
                params.put("orderedInstitution", institution.getName());
            }

            if (department != null) {
                jpql += " AND i.billItem.bill.department = :orderedDepartment ";
                params.put("orderedDepartment", department);
            }

            if (site != null) {
                jpql += " AND i.billItem.bill.department.site=:site";
                params.put("site", site);
            }

            if (toInstitution != null) {
                jpql += " AND i.performInstitution = :peformingInstitution ";
                params.put("peformingInstitution", toInstitution);
            }

            if (toDepartment != null) {
                jpql += " AND i.performDepartment = :peformingDepartment ";
                params.put("peformingDepartment", toDepartment);
            }

            if (collectingCentre != null) {
                jpql += " AND (i.billItem.bill.collectingCentre = :collectionCenter OR i.billItem.bill.fromInstitution = :collectionCenter) ";
                params.put("collectionCenter", collectingCentre);
            } else {
                jpql += " AND (i.billItem.bill.collectingCentre is not null OR i.billItem.bill.fromInstitution.institutionType=:ccType) ";
                params.put("ccType", InstitutionType.CollectingCentre);
            }

            if (route != null) {
                jpql += " AND (i.billItem.bill.collectingCentre.route = :route OR i.billItem.bill.fromInstitution.route = :route) ";
                params.put("route", getRoute());
            }

            if (phn != null && !phn.trim().isEmpty()) {
                jpql += " AND i.billItem.bill.patient.phn=:phn ";
                params.put("phn", phn);
            }

            if (doctor != null) {
                jpql += " AND i.billItem.bill.referredBy.person.name = :referringDoctor ";
                params.put("referringDoctor", doctor.getPerson().getName());
            }

            if (investigation != null) {
                jpql += " AND i.investigation = :investigation ";
                params.put("investigation", getInvestigation());
            }

            if (category != null) {
                jpql += " AND i.investigation.category = :cat ";
                params.put("cat", category);
            }

            if (invoiceNumber != null && !invoiceNumber.isEmpty()) {
                jpql += " AND i.billItem.bill.deptId = :iNo ";
                params.put("iNo", invoiceNumber);
            }

            if (patientInvestigationStatus != null) {
                jpql += " AND i.status = :patientInvestigationStatus ";
                params.put("patientInvestigationStatus", getPatientInvestigationStatus());
            }

            jpql += " ORDER BY i.id DESC";

            params.put("ret", false);

            patientInvestigations = patientInvestigationFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        }, CollectionCenterReport.COLLECTION_CENTER_REPORTS_PRINT, sessionController.getLoggedUser());
    }

    // Filters for collection_center_report_print
    public Map<String, Object> getFiltersForCollectionCenterReportPrint() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("From Date", sdf.format(getFromDate()));
        filters.put("To Date", sdf.format(getToDate()));
        filters.put("Institution", institution != null ? institution.getName() : "All");
        filters.put("Site", site != null ? site.getName() : "All");
        filters.put("Department", department != null ? department.getName() : "All");
        filters.put("CC Route", route != null ? route.getName() : "All");
        filters.put("CC Name", collectingCentre != null ? collectingCentre.getName() : "All");
        filters.put("Category", category != null ? category.getName() : "All");
        filters.put("Investigation", investigation != null ? investigation.getName() : "All");
        filters.put("Result status", patientInvestigationStatus != null ? patientInvestigationStatus.getLabel() : "All");
        filters.put("Patient MRN", phn != null && !phn.trim().isEmpty() ? phn : "All");
        filters.put("Invoice No.", invoiceNumber != null && !invoiceNumber.trim().isEmpty() ? invoiceNumber : "All");
        filters.put("Referring Doctor", doctor != null ? doctor.getPerson().getNameWithTitle() : "All");
        return filters;
    }

    public void exportCollectionCenterReportPrintToPDF() {
        if (patientInvestigations == null || patientInvestigations.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        com.itextpdf.text.Font bodyFontSmall = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 6);
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Collection_Center_Reports_print_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Collection_Center_Reports_print.pdf");
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        DecimalFormat df = new DecimalFormat("#,##0.##");
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            com.itextpdf.text.Document document = new com.itextpdf.text.Document(com.itextpdf.text.PageSize.A4.rotate());
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open();

            if (institutionName != null && !institutionName.isEmpty()) {
                document.add(new com.itextpdf.text.Paragraph(institutionName, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new com.itextpdf.text.Paragraph("Collection Center Reports Print", com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 16)));
            document.add(new com.itextpdf.text.Paragraph("Date: " + sdf.format(new Date()), com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 12)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            int columnCount = 13;
            Map<String, Object> filters = getFiltersForCollectionCenterReportPrint();
            com.itextpdf.text.pdf.PdfPTable infoTable = pharmacyController.createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            headers = new String[]{"S. No", "CC Code", "Leaf No.", "MRN", "Patient", "Invoice No.", "Order Date", "CC Route", "Referred By", "Service Name", "Status", "Print", "Last Print Time"};
            columnWidths = new float[]{0.5f, 1f, 1f, 1f, 2f, 2f, 2f, 1f, 2f, 2f, 1f, 1f, 1f};

            table.setWidths(columnWidths);

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase(header, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 8)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }

            // list of the sanple carrier reports
            List<PatientInvestigation> rows = patientInvestigations;
            int indexNumber = 1;
            for (PatientInvestigation row : rows) {

                table.addCell(textCell(String.valueOf(indexNumber), bodyFontSmall));
                table.addCell(textCell(row.getBillItem().getBill().getFromInstitution().getCode(), bodyFontSmall));
                table.addCell(textCell(row.getBillItem().getBill().getReferenceNumber(), bodyFontSmall));
                table.addCell(textCell(row.getBillItem().getBill().getPatient().getPhn(), bodyFontSmall));
                table.addCell(textCell(row.getBillItem().getBill().getPatient().getPerson().getNameWithTitle(), bodyFontSmall));
                table.addCell(textCell(row.getBillItem().getBill().getDeptId(), bodyFontSmall));
                table.addCell(textCell(row.getInvestigation().getCreatedAt() != null ? sdf.format(row.getInvestigation().getCreatedAt()) : "-", bodyFontSmall));
                table.addCell(textCell(row.getBillItem().getBill().getFromInstitution().getRoute() != null ? row.getBillItem().getBill().getFromInstitution().getRoute().getName() : "-", bodyFontSmall));
                table.addCell(textCell(row.getBillItem().getBill().getReferredInstituteOrDoctor() != null ? row.getBillItem().getBill().getReferredInstituteOrDoctor().getName() : "-", bodyFontSmall));
                table.addCell(textCell(row.getInvestigation() != null ? row.getInvestigation().getName() : "-", bodyFontSmall));
                StringBuilder statusBuilder = new StringBuilder();
                statusBuilder.append(row.getStatus() != null ? row.getStatus().getLabel() : "-");

                if (row.getBillItem() != null
                        && row.getBillItem().getBill() != null) {
                    if (Boolean.TRUE.equals(row.getBillItem().getBill().isCancelled())) {
                        statusBuilder.append(" [Cancelled]");
                    }
                    if (Boolean.TRUE.equals(row.getBillItem().getBill().isRefunded())) {
                        statusBuilder.append(" [Refunded]");
                    }
                }

                table.addCell(textCell(statusBuilder.toString(), bodyFontSmall));
                table.addCell(textCell(row.getPrintingUser() != null ? row.getPrintingUser().getName() : "-", bodyFontSmall));
                table.addCell(textCell(row.getPrintingAt() != null ? sdf.format(row.getPrintingAt()) : "-", bodyFontSmall));
                indexNumber += 1;
            }
            document.add(table);
            document.close();
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(ReportController.class
                    .getName()).log(Level.SEVERE, "Error exporting Test Wise Count Report to PDF", e);
        }
    }

    // PostProcessor for bill_wise_item_movement_report excel export
    public void postProcessCollectionCenterReportPrintExcel(Object document) {
        if (document == null) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Document is null in postProcessBillWiseItemMovementReportExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "Collection Center Reports Print");
        sheet.shiftRows(0, sheet.getLastRowNum(), 7);

        Map<String, Object> filters = getFiltersForCollectionCenterReportPrint();

        if (filters != null && !filters.isEmpty()) {
            pharmacyController.addMetaDataToExcelSheet(workbook, sheet, 0, "Collection Center Report Print", filters);
        }
    }

    public void processCollectingCentreStatementReportNew() {
        reportTimerController.trackReportExecution(() -> {
            String jpql = "select ah "
                    + " from AgentHistory ah "
                    + " where ah.retired=:ret"
                    + " and ah.createdAt between :fd and :td "
                    + " and ah.historyType <> :ht ";

            Map<String, Object> m = new HashMap<>();
            m.put("ret", false);
            m.put("fd", fromDate);
            m.put("td", toDate);
            m.put("ht", HistoryType.CollectingCentreBalanceUpdateBill);

            jpql += " and ah.bill.retired = false ";

            if (collectingCentre != null) {
                jpql += " and ah.agency = :cc ";
                m.put("cc", collectingCentre);
            }

            if (institution != null) {
                jpql += " and ah.bill.institution = :ins ";
                m.put("ins", institution);
            }

            if (invoiceNumber != null && !invoiceNumber.isEmpty()) {
                jpql += " and (ah.bill.insId = :inv or ah.bill.deptId = :inv) ";
                m.put("inv", invoiceNumber);
            }
            jpql += " order by ah.bill.createdAt, ah.bill.id, ah.id ";
            agentHistories = agentHistoryFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        }, CollectionCenterReport.COLLECTION_CENTER_STATEMENT_REPORT, sessionController.getLoggedUser());
    }

    // Filters for sample_carrier_report
    public Map<String, Object> getFiltersForCollectionCenterStatementReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("From Date", sdf.format(getFromDate()));
        filters.put("To Date", sdf.format(getToDate()));
        filters.put("Institution/branch", institution != null ? institution.getName() : "All");
        filters.put("Collection Center", collectingCentre != null ? collectingCentre.getName() : "All");
        filters.put("Invoice No.", invoiceNumber != null && !invoiceNumber.trim().isEmpty() ? invoiceNumber : "All");
        return filters;
    }

    public void exportCollectionCenterStatementReportToPDF() {
        if (agentHistories == null || agentHistories.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        com.itextpdf.text.Font bodyFontSmall = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 6);
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Collection_Center_Statement_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Collection_Center_Statement.pdf");
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        DecimalFormat df = new DecimalFormat("#,##0.##");
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            com.itextpdf.text.Document document = new com.itextpdf.text.Document(com.itextpdf.text.PageSize.A4.rotate());
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open();

            if (institutionName != null && !institutionName.isEmpty()) {
                document.add(new com.itextpdf.text.Paragraph(institutionName, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new com.itextpdf.text.Paragraph("Collection Center Statement", com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 16)));
            document.add(new com.itextpdf.text.Paragraph("Date: " + sdf.format(new Date()), com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 12)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            int columnCount = 17;
            Map<String, Object> filters = getFiltersForCollectionCenterStatementReport();
            com.itextpdf.text.pdf.PdfPTable infoTable = pharmacyController.createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            headers = new String[]{"Bill No.", "Ref Bill No.", "Date & Time", "Bill Type", "History Type", "CC Code", "CC Name", "Leaf No.", "Hospital Fee", "Staff Fee", "CC Fee", "Received from CC", "Paid To CC", "Adjustment to CC balance", "CC Balance Before Transaction", "Transaction Amount", "CC Balance After Transation"};
            columnWidths = new float[]{2f, 2f, 2f, 1f, 1f, 1f, 2f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f};

            table.setWidths(columnWidths);

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase(header, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 8)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }

            // list of the sanple carrier reports
            List<AgentHistory> rows = agentHistories;
            for (AgentHistory row : rows) {
                table.addCell(textCell(row.getBill().getDeptId(), bodyFontSmall));
                table.addCell(textCell(row.getBill().getCancelledBill() != null ? row.getBill().getCancelledBill().getDeptId() : "-", bodyFontSmall));
                table.addCell(textCell(row.getCreatedAt() != null ? sdf.format(row.getCreatedAt()) : "-", bodyFontSmall));
                table.addCell(textCell(row.getBill().getBillTypeAtomic().getLabel(), bodyFontSmall));
                table.addCell(textCell(row.getHistoryType().name(), bodyFontSmall));
                String CCCodeString = !"RepaymentToCollectingCentre".equals(row.getHistoryType()) ? row.getBill().getFromInstitution().getCode() : row.getAgency().getCode();
                table.addCell(textCell(CCCodeString, bodyFontSmall));
                String CCNameString = !"RepaymentToCollectingCentre".equals(row.getHistoryType()) ? row.getBill().getFromInstitution().getName() : row.getAgency().getName();

                table.addCell(textCell(CCNameString, bodyFontSmall));
                table.addCell(textCell(row.getBill().getReferenceNumber() != null ? row.getBill().getReferenceNumber() : "-", bodyFontSmall));
                table.addCell(numCell(row.getCompanyTransactionValue(), bodyFontSmall));
                table.addCell(numCell(row.getStaffTrasnactionValue(), bodyFontSmall));
                table.addCell(numCell(row.getAgentTransactionValue(), bodyFontSmall));
                table.addCell(numCell(row.getPaidAmountByAgency(), bodyFontSmall));
                table.addCell(numCell(row.getPaidAmountToAgency(), bodyFontSmall));
                table.addCell(numCell(row.getAdjustmentToAgencyBalance(), bodyFontSmall));
                table.addCell(numCell(row.getBalanceBeforeTransaction(), bodyFontSmall));
                table.addCell(numCell(row.getTransactionValue(), bodyFontSmall));
                table.addCell(numCell(row.getBalanceAfterTransaction(), bodyFontSmall));

            }
            document.add(table);
            document.close();
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(ReportsController.class
                    .getName()).log(Level.SEVERE, "Error exporting Test Wise Count Report to PDF", e);
        }
    }

    // PostProcessor for bill_wise_item_movement_report excel export
    public void postProcessCollectionCenterStatementReportExcel(Object document) {
        if (document == null) {
            Logger.getLogger(ReportsController.class.getName()).log(Level.SEVERE, "Document is null in postProcessBillWiseItemMovementReportExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(ReportsController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "Collection Center Statement");
        sheet.shiftRows(0, sheet.getLastRowNum(), 7);

        Map<String, Object> filters = getFiltersForCollectionCenterStatementReport();

        if (filters != null && !filters.isEmpty()) {
            pharmacyController.addMetaDataToExcelSheet(workbook, sheet, 0, "Collection Center Statement", filters);
        }
    }

    private List<AgentHistory> detectBalanceContinuationErrors(List<AgentHistory> histories) {
        List<AgentHistory> errors = new ArrayList<>();
        AgentHistory previous = null;

        if (histories != null) {
            for (AgentHistory current : histories) {
                // Check for balance calculation errors within the current transaction
                double balanceBefore = CommonFunctions.roundToTwoDecimalsBigDecimal(current.getBalanceBeforeTransaction());
                double transactionValue = CommonFunctions.roundToTwoDecimalsBigDecimal(current.getTransactionValue());
                double balanceAfter = CommonFunctions.roundToTwoDecimalsBigDecimal(current.getBalanceAfterTransaction());
                double expectedBalanceAfter = balanceBefore + transactionValue;

                double transactionDiff = Math.abs(expectedBalanceAfter - balanceAfter);

                if (transactionDiff > 0.01) { // Transaction calculation error
                    if (!errors.contains(current)) {
                        errors.add(current);
                    }
                }

                // Check for balance continuation errors between transactions
                if (previous != null) {
                    double expectedBalanceBefore = CommonFunctions.roundToTwoDecimalsBigDecimal(previous.getBalanceAfterTransaction());
                    double actualBalanceBefore = CommonFunctions.roundToTwoDecimalsBigDecimal(current.getBalanceBeforeTransaction());

                    double continuationDiff = Math.abs(expectedBalanceBefore - actualBalanceBefore);

                    if (continuationDiff > 0.01) { // Balance continuation error
                        if (!errors.contains(previous)) {
                            errors.add(previous);
                        }
                        if (!errors.contains(current)) {
                            errors.add(current);
                        }
                    }
                }
                previous = current;
            }
        }
        return errors;
    }

    private List<AgentHistory> loadHistories(Institution collectingCentre) {
        Map<String, Object> m = new HashMap<>();
        String jpql = "select ah "
                + " from AgentHistory ah "
                + " where ah.retired = false "
                + " and ah.bill.retired = false "
                + " and ah.createdAt between :fd and :td "
                + " and ah.agency = :cc "
                + " order by ah.createdAt, ah.bill.id";

        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("cc", collectingCentre);

        return agentHistoryFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
    }

    public void processCollectingCentreBalanceContinuationErrors() {
        agentHistories = new ArrayList<>();

        if (collectingCentre == null) {
            JsfUtil.addErrorMessage("Please select a Collecting Centre before processing balance continuation errors.");
            return;
        }

        List<AgentHistory> histories = loadHistories(collectingCentre);
        agentHistories = detectBalanceContinuationErrors(histories);
    }

    public List<Institution> findCollectingCentresFromAgentHistories() {
        String jpql = "select distinct ah.agency "
                + " from AgentHistory ah "
                + " where ah.retired = false "
                + " and ah.bill.retired = false "
                + " and ah.agency is not null ";

        Map<String, Object> params = new HashMap<>();

        if (fromDate != null && toDate != null) {
            jpql += " and ah.createdAt between :fd and :td ";
            params.put("fd", fromDate);
            params.put("td", toDate);
        }

        jpql += " order by ah.agency.name";

        return institutionFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    public void processAllCollectingCentresBalanceContinuationErrors() {
        Set<AgentHistory> allErrors = new LinkedHashSet<>(); // To avoid duplicates and maintain order

        List<Institution> collectingCentres = findCollectingCentresFromAgentHistories();

        if (collectingCentres == null || collectingCentres.isEmpty()) {
            JsfUtil.addErrorMessage("No Collecting Centres found from Agent Histories.");
            return;
        }

        for (Institution cc : collectingCentres) {
            List<AgentHistory> histories = loadHistories(cc);
            allErrors.addAll(detectBalanceContinuationErrors(histories));
        }

        agentHistories = new ArrayList<>(allErrors);
    }

    public void processCollectingCentreStatementReport() {
        String jpql = "select bi "
                + " from BillItem bi "
                + " where bi.retired=:ret"
                + " and bi.bill.billDate between :fd and :td "
                + " and bi.bill.billType = :bType";

        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bType", BillType.CollectingCentreBill);

//        if (route != null) {
//            jpql += " and bi.bill.fromInstitution.route = :route ";
//            m.put("route", route);
//        }
        if (institution != null) {
            jpql += " and bi.bill.institution = :ins ";
            m.put("ins", institution);
        }

        if (collectingCentre != null) {
            jpql += " and bi.bill.fromInstitution = :cc ";
            m.put("cc", collectingCentre);
        }

//        if (toDepartment != null) {
//            jpql += " and bi.bill.toDepartment = :dep ";
//            m.put("dep", toDepartment);
//        }
//
//        if (phn != null && !phn.isEmpty()) {
//            jpql += " and bi.bill.patient.phn = :phn ";
//            m.put("phn", phn);
//        }
        if (invoiceNumber != null && !invoiceNumber.isEmpty()) {
            jpql += " and bi.bill.deptId = :inv ";
            m.put("inv", invoiceNumber);
        }

//        if (itemLight != null) {
//            jpql += " and bi.item.id = :item ";
//            m.put("item", itemLight.getId());
//        }
//
//        if (doctor != null) {
//            jpql += " and bi.bill.referredBy = :refDoc ";
//            m.put("refDoc", doctor);
//        }
//
//        if (status != null) {
//            jpql += " and bi.billItemStatus = :status ";
//            m.put("status", status);
//        }
        billItems = billItemFacade.findByJpql(jpql, m);
    }

    //
//    public void processPharmacySaleReferralCount() {
//        String jpql = "select new com.divudi.core.data.BillLight(bi.referredBy.person.name, count(bi), count(bi.netTotal)) "
//                + " from Bill bi "
//                + " where bi.cancelled=:can "
//                + " and bi.createdAt between :fd and :td "
//                + " and bi.billType=:bitype ";
//        Map m = new HashMap();
//
//        m.put("can", false);
//        m.put("fd", fromDate);
//        m.put("td", toDate);
//        m.put("bitype", BillType.PharmacySale);
//
//
//        if (department  != null) {
//            jpql += " and bi.fromDepartment=:fdept ";
//            m.put("fdept", department);
//        }
//
//        if (referingDoctor  != null) {
//            jpql += " and bi.referredBy=:refDoc ";
//            m.put("refDoc", referingDoctor);
//        }
//        jpql += " group by bi.referredBy.person.name ";
//        jpql += " order by bi.referredBy.person.name ";
//        prescriptionSummaryReportRows = (List<PrescriptionSummaryReportRow>) billFacade.findLightsByJpql(jpql, m);
//    }
//
    public void processPresciptionSummeryReport() {
        String jpql = "select new "
                + " com.divudi.core.light.common.PrescriptionSummaryReportRow(bi.referredBy.person.name, bi.referredBy.person.id, count(bi), sum(bi.netTotal)) "
                + " from Bill bi "
                + " where bi.cancelled=:can "
                + " and bi.billDate between :fd and :td "
                + " and bi.billType=:bitype ";
        Map m = new HashMap();

        m.put("can", false);
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bitype", BillType.PharmacySale);

        if (department != null) {
            jpql += " and bi.fromDepartment=:fdept ";
            m.put("fdept", department);
        }

        jpql += " group by bi.referredBy ";
        jpql += " order by bi.referredBy.person.name ";
        prescriptionSummaryReportRows = (List<PrescriptionSummaryReportRow>) billFacade.findLightsByJpql(jpql, m, TemporalType.DATE);
    }

    public void processPresciptionListEvenWhenNoPatientData() {
        String jpql = "select new "
                + " com.divudi.core.light.common.BillLight(bi.id, bi.deptId, bi.billDate, bi.billTime, "
                + " coalesce(p.person.name, 'No Patient'), bi.netTotal) "
                + " from Bill bi "
                + " left join bi.patient p "
                + " where bi.cancelled=:can "
                + " and bi.billDate between :fd and :td "
                + " and bi.billType=:bitype ";
        Map m = new HashMap();

        m.put("can", false);
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bitype", BillType.PharmacySale);

        if (department != null) {
            jpql += " and bi.fromDepartment=:fdept ";
            m.put("fdept", department);
        }

        if (doctor != null) {
            jpql += " and bi.referredBy=:refDoc ";
            m.put("refDoc", doctor);
        }

        jpql += " order by bi.id ";
        billLights = (List<BillLight>) billFacade.findLightsByJpql(jpql, m, TemporalType.DATE);
    }

    public void processPresciptionList() {
        String jpql = "select new "
                + " com.divudi.core.light.common.BillLight(bi.id, bi.deptId, bi.billDate, bi.billTime, bi.patient.person.name, bi.netTotal) "
                + " from Bill bi "
                + " where bi.cancelled=:can "
                + " and bi.billDate between :fd and :td "
                + " and bi.billType=:bitype ";
        Map m = new HashMap();

        m.put("can", false);
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bitype", BillType.PharmacySale);

        if (department != null) {
            jpql += " and bi.fromDepartment=:fdept ";
            m.put("fdept", department);
        }

        if (doctor != null) {
            jpql += " and bi.referredBy=:refDoc ";
            m.put("refDoc", doctor);
        }

        jpql += " order by bi.id ";
//        System.out.println("jpql = " + jpql);
//        System.out.println("m = " + m);
        billLights = (List<BillLight>) billFacade.findLightsByJpql(jpql, m, TemporalType.DATE);
    }

    public void processPharmacySaleItemCount() {
        String jpql = "select new com.divudi.core.data.ItemCount(bi.item.category.name, bi.item.name, count(bi.item)) "
                + " from BillItem bi "
                + " where bi.bill.cancelled=:can "
                + " and bi.bill.billDate between :fd and :td "
                + " and bi.bill.billType=:bitype ";
        Map<String, Object> m = new HashMap<>();

        m.put("can", false);
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bitype", BillType.PharmacySale);

        if (fromInstitution != null) {
            jpql += " and bi.bill.fromInstitution=:fi ";
            m.put("fi", fromInstitution);
        }

        if (fromDepartment != null) {
            jpql += " and bi.bill.fromDepartment=:fdept ";
            m.put("fdept", fromDepartment);
        }

        jpql += " group by bi.item.category.name, bi.item.name ";
        jpql += " order by bi.item.category.name, bi.item.name";

        // Unchecked cast here
        reportLabTestCounts = (List<ItemCount>) billItemFacade.findLightsByJpql(jpql, m);

        Map<String, CategoryCount> categoryReports = new HashMap<>();

        for (ItemCount count : reportLabTestCounts) {
            categoryReports.computeIfAbsent(count.getCategory(), k -> new CategoryCount(k, new ArrayList<>(), 0L))
                    .getItems().add(count);
            categoryReports.get(count.getCategory()).setTotal(categoryReports.get(count.getCategory()).getTotal() + count.getTestCount());
        }

        // Convert the map values to a list to be used in the JSF page
        reportList = new ArrayList<>(categoryReports.values());
    }

    public void processOpdServiceCount() {
        String jpql = "select new com.divudi.core.data.ItemCount(bi.item.category.name, bi.item.name, count(bi.item)) "
                + " from BillItem bi "
                + " where bi.bill.cancelled=:can "
                + " and bi.bill.billDate between :fd and :td "
                + " and bi.bill.billType=:bitype ";
        Map<String, Object> m = new HashMap<>();

        m.put("can", false);
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bitype", BillType.OpdBill);

        if (fromInstitution != null) {
            jpql += " and bi.bill.fromInstitution=:fi ";
            m.put("fi", fromInstitution);
        }

        if (fromDepartment != null) {
            jpql += " and bi.bill.fromDepartment=:fdept ";
            m.put("fdept", fromDepartment);
        }

        if (toInstitution != null) {
            jpql += " and bi.bill.toInstitution=:ti ";
            m.put("ti", toInstitution);
        }

        if (toDepartment != null) {
            jpql += " and bi.bill.toDepartment=:tdept ";
            m.put("tdept", toDepartment);
        }

        jpql += " group by bi.item.category.name, bi.item.name ";
        jpql += " order by bi.item.category.name, bi.item.name";

        // Unchecked cast here
        reportLabTestCounts = (List<ItemCount>) billItemFacade.findLightsByJpql(jpql, m);

        Map<String, CategoryCount> categoryReports = new HashMap<>();

        for (ItemCount count : reportLabTestCounts) {
            categoryReports.computeIfAbsent(count.getCategory(), k -> new CategoryCount(k, new ArrayList<>(), 0L))
                    .getItems().add(count);
            categoryReports.get(count.getCategory()).setTotal(categoryReports.get(count.getCategory()).getTotal() + count.getTestCount());
        }

        // Convert the map values to a list to be used in the JSF page
        reportList = new ArrayList<>(categoryReports.values());
    }

    public void processCollectingCentreTransactionReport() {
        String jpql = "select bill "
                + " from Bill bill "
                + " where bill.retired=:ret"
                + " and bill.billDate between :fd and :td "
                + " and bill.billType = :bType";

        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bType", BillType.CollectingCentreBill);

        if (route != null) {
            jpql += " and bill.fromInstitution.route = :route ";
            m.put("route", route);
        }

        if (institution != null) {
            jpql += " and bill.institution = :ins ";
            m.put("ins", institution);
        }

        if (collectingCentre != null) {
            jpql += " and bill.fromInstitution = :cc ";
            m.put("cc", collectingCentre);
        }

        if (toDepartment != null) {
            jpql += " and bill.toDepartment = :dep ";
            m.put("dep", toDepartment);
        }

        if (phn != null && !phn.isEmpty()) {
            jpql += " and bill.patient.phn = :phn ";
            m.put("phn", phn);
        }

        if (invoiceNumber != null && !invoiceNumber.isEmpty()) {
            jpql += " and bill.deptId = :inv ";
            m.put("inv", invoiceNumber);
        }

//        if (itemLight != null) {
//            jpql += " and bi.item.id = :item ";
//            m.put("item", itemLight.getId());
//        }
        if (doctor != null) {
            jpql += " and bill.referredBy = :refDoc ";
            m.put("refDoc", doctor);
        }

//        if (status != null) {
//            jpql += " and billItemStatus = :status ";
//            m.put("status", status);
//        }
        bills = billFacade.findByJpql(jpql, m);
    }

    public void processCollectingCentreAgentHistory() {
        String jpql = "select ah "
                + " from AgentHistory ah "
                + " where ah.retired=:ret"
                + " and ah.createdAt between :fd and :td ";

        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("fd", fromDate);
        m.put("td", toDate);

        if (collectingCentre != null) {
            jpql += " and ah.agency = :cc ";
            m.put("cc", collectingCentre);
        }

        agentHistories = agentHistoryFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
    }

    public void processCollectingCentreReciptReport() {
        reportTimerController.trackReportExecution(() -> {
            bundle = new ReportTemplateRowBundle();
            List<BillTypeAtomic> billtypes = new ArrayList<>();
            billtypes.add(BillTypeAtomic.CC_PAYMENT_MADE_BILL);
            billtypes.add(BillTypeAtomic.CC_PAYMENT_MADE_CANCELLATION_BILL);
            billtypes.add(BillTypeAtomic.CC_PAYMENT_RECEIVED_BILL);
            billtypes.add(BillTypeAtomic.CC_PAYMENT_CANCELLATION_BILL);

            String jpql = "select new com.divudi.core.data.ReportTemplateRow(bill) "
                    + " from Bill bill "
                    + " where bill.retired=:ret"
                    + " and bill.billDate between :fd and :td "
                    + " and bill.billTypeAtomic in :bTypes";

            Map<String, Object> m = new HashMap<>();
            m.put("ret", false);
            m.put("fd", fromDate);
            m.put("td", toDate);
            m.put("bTypes", billtypes);

            if (site != null) {
                jpql += " and bill.department.site = :route ";
                m.put("route", site);
            }

            if (route != null) {
                jpql += " and bill.fromInstitution.route = :route ";
                m.put("route", route);
            }

            if (institution != null) {
                jpql += " and bill.institution = :ins ";
                m.put("ins", institution);
            }

            if (collectingCentre != null) {
                jpql += " and bill.fromInstitution = :cc ";
                m.put("cc", collectingCentre);
            }

            if (toDepartment != null) {
                jpql += " and bill.toDepartment = :tdep ";
                m.put("tdep", toDepartment);
            }

            if (department != null) {
                jpql += " and bill.department = :dep ";
                m.put("dep", department);
            }

            if (phn != null && !phn.isEmpty()) {
                jpql += " and bill.patient.phn = :phn ";
                m.put("phn", phn);
            }

            if (invoiceNumber != null && !invoiceNumber.isEmpty()) {
                jpql += " and bill.deptId = :inv ";
                m.put("inv", invoiceNumber);
            }

            if (doctor != null) {
                jpql += " and bill.referredBy = :refDoc ";
                m.put("refDoc", doctor);
            }

            bundle.setReportTemplateRows((List<ReportTemplateRow>) billFacade.findLightsByJpql(jpql, m));
            bundle.calculateTotalByBills();
        }, CollectionCenterReport.COLLECTION_CENTER_RECEIPT_REPORT, sessionController.getLoggedUser());
    }

    // Filters for laboratory_workload_report
    public Map<String, Object> getFiltersForCollectionCenterReciptReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("From Date", sdf.format(getFromDate()));
        filters.put("To Date", sdf.format(getToDate()));
        filters.put("Institution", institution != null ? institution.getName() : "All");
        filters.put("Site", site != null ? site.getName() : "All");
        filters.put("Department", department != null ? department.getName() : "All");
        filters.put("CC Route", route != null ? route.getName() : "All");
        filters.put("CC Name", collectingCentre != null ? collectingCentre.getName() : "All");

        return filters;
    }

    // collection center receipt report pdf generation method
    public void exportCollectionCenterReciptReportToPDF() {
        if (bundle == null || bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        com.itextpdf.text.Font bodyFontSmall = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 8);
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Collection_center_receipt_report_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Collection_center_receipt_report.pdf");
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        DecimalFormat df = new DecimalFormat("#,##0.##");
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            com.itextpdf.text.Document document = new com.itextpdf.text.Document(com.itextpdf.text.PageSize.A4.rotate());
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open();

            if (institutionName != null && !institutionName.isEmpty()) {
                document.add(new com.itextpdf.text.Paragraph(institutionName, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new com.itextpdf.text.Paragraph("Collection Center Receipt Report", com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 16)));
            document.add(new com.itextpdf.text.Paragraph("Date: " + sdf.format(new Date()), com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 12)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            int columnCount = 9;

            Map<String, Object> filters = getFiltersForCollectionCenterReciptReport();
            com.itextpdf.text.pdf.PdfPTable infoTable = pharmacyController.createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            columnWidths = new float[]{0.5f, 3f, 2f, 2f, 1f, 1f, 3f, 2f, 2f};
            headers = new String[]{"S. No.", "Bill No.", "Billed At", "Billed By", "Payment Method", "Agent Code", "Agent Name", "Amount", "Comments"};

            table.setWidths(columnWidths);

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase(header, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 8)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }
            int indexRow = 1;
            for (ReportTemplateRow row : bundle.getReportTemplateRows()) {
                table.addCell(textCell(String.valueOf(indexRow), bodyFontSmall));
                Bill b = row.getBill();
                table.addCell(textCell(b.getDeptId() != null ? b.getDeptId() : "-", bodyFontSmall));
                table.addCell(textCell(b.getCreatedAt() != null ? sdf.format(b.getCreatedAt()) : "-", bodyFontSmall));
                table.addCell(textCell(b.getCreater() != null ? b.getCreater().getName() : "-", bodyFontSmall));
                table.addCell(textCell(b.getPaymentMethod() != null ? b.getPaymentMethod().getLabel() : "-", bodyFontSmall));
                table.addCell(textCell(b.getFromInstitution() != null ? b.getFromInstitution().getCode() : "-", bodyFontSmall));
                table.addCell(textCell(b.getFromInstitution() != null ? b.getFromInstitution().getName() : "-", bodyFontSmall));

                table.addCell(numCell(b.getTotal(), bodyFontSmall));
                table.addCell(textCell(b.getComments() != null ? b.getComments() : "-", bodyFontSmall));
                indexRow++;

            }
            com.itextpdf.text.pdf.PdfPCell footerCell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase("Total", com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 10)));
            footerCell.setColspan(7);
            footerCell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            footerCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            table.addCell(footerCell);
            table.addCell(numCell(bundle.getTotal(), bodyFontSmall));
            table.addCell(textCell("-", bodyFontSmall));

            document.add(table);
            document.close();
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(ReportController.class
                    .getName()).log(Level.SEVERE, "Error exporting Collection center receipt report to PDF", e);
        }
    }

    // PostProcessor for collection center recipt report excel export
    public void postProcessCollectionCenterReciptReportExcel(Object document) {
        if (document == null) {
            Logger.getLogger(ReportsController.class.getName()).log(Level.SEVERE, "Document is null in postProcessBillWiseItemMovementReportExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(ReportsController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "Collection Center Recipt Report");
        sheet.shiftRows(0, sheet.getLastRowNum(), 7);

        Map<String, Object> filters = getFiltersForCollectionCenterReciptReport();

        if (filters != null && !filters.isEmpty()) {
            pharmacyController.addMetaDataToExcelSheet(workbook, sheet, 0, "Collection Center Recipt Report", filters);
        }
    }

    private List<ProfitMatrixRowDTO> profitMatrixSummaryRows;
    private List<ProfitMatrixRowDTO> profitMatrixDetailRows;

    public void createProfitMatrixReport() {
        totalNetTotal = 0.0;
        profitMatrixSummaryRows = null;
        profitMatrixDetailRows = null;

        if ("detail".equalsIgnoreCase(reportType)) {
            createProfitMatrixDetailReport();
        } else {
            createProfitMatrixSummaryReport();
        }
    }

    public void createDurationServiceReport() {
        if ("OP".equalsIgnoreCase(visitType)) {
            durationServiceReportRows = new ArrayList<>();
            return;
        }

        Map<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder();

        jpql.append("SELECT new com.divudi.core.data.dto.DurationServiceReportDTO( ")
                .append("pi.id, ")
                .append("pe.bhtNo, ")
                .append("pat.phn, ")
                .append("per.title, ")
                .append("per.name, ")
                .append("COALESCE(procItem.name, biProcItem.name, (SELECT MAX(bfProcItem.name) FROM BillFee bf JOIN bf.patienEncounter bfProc JOIN bfProc.item bfProcItem WHERE bf.patientItem = pi AND bf.retired = false)), ")
                .append("COALESCE(proc.name, biProc.name, (SELECT MAX(bfProc.name) FROM BillFee bf JOIN bf.patienEncounter bfProc WHERE bf.patientItem = pi AND bf.retired = false)), ")
                // Where the service was actually delivered, recorded on the bill
                // since the bill-at-add change. Older rows have no bill, so they
                // fall back to the service item's own department.
                .append("COALESCE(billFromDept.name, dept.name), ")
                .append("timedItem.name, ")
                .append("cat.name, ")
                .append("pi.fromTime, ")
                .append("pi.toTime, ")
                .append("pi.serviceValue, ")
                .append("pi.discount, ")
                .append("pi.adjustedValue, ")
                .append("COALESCE(cPer.name, bPer.name, biPer.name), ")
                .append("COALESCE(cbPer.name, fcbPer.name), ")
                .append("fcbPer.name, ")
                .append("bill.checkeAt, ")
                .append("finalBill.checkeAt, ")
                .append("pi.createdAt, ")
                .append("bill.createdAt, ")
                .append("finalBill.createdAt, ")
                .append("cc.id, ")
                // Department that entered the charge; falls back to the bill's
                // own department, then the patient's current room department.
                .append("COALESCE(billToDept.name, bDept.name, rfcDept.name) ) ")
                .append("FROM PatientItem pi ")
                .append("JOIN pi.patientEncounter pe ")
                .append("LEFT JOIN pe.patient pat ")
                .append("LEFT JOIN pe.referringConsultant rc ")
                .append("LEFT JOIN rc.person per ")
                .append("LEFT JOIN pi.bill bill ")
                .append("LEFT JOIN bill.procedure proc ")
                .append("LEFT JOIN proc.item procItem ")
                .append("LEFT JOIN pi.billItem bi ")
                .append("LEFT JOIN bi.bill biBill ")
                .append("LEFT JOIN biBill.procedure biProc ")
                .append("LEFT JOIN biProc.item biProcItem ")
                .append("LEFT JOIN pe.finalBill finalBill ")
                .append("LEFT JOIN pi.item timedItem ")
                .append("LEFT JOIN timedItem.department dept ")
                .append("LEFT JOIN timedItem.category cat ")
                .append("LEFT JOIN pi.creater cUser ")
                .append("LEFT JOIN cUser.webUserPerson cPer ")
                .append("LEFT JOIN bill.creater bUser ")
                .append("LEFT JOIN bUser.webUserPerson bPer ")
                .append("LEFT JOIN biBill.creater biUser ")
                .append("LEFT JOIN biUser.webUserPerson biPer ")
                .append("LEFT JOIN bill.checkedBy cbUser ")
                .append("LEFT JOIN cbUser.webUserPerson cbPer ")
                .append("LEFT JOIN finalBill.checkedBy fcbUser ")
                .append("LEFT JOIN fcbUser.webUserPerson fcbPer ")
                .append("LEFT JOIN pe.creditCompany cc ")
                .append("LEFT JOIN pe.currentPatientRoom room ")
                .append("LEFT JOIN room.roomFacilityCharge rfc ")
                .append("LEFT JOIN bill.department bDept ")
                .append("LEFT JOIN bill.fromDepartment billFromDept ")
                .append("LEFT JOIN bill.toDepartment billToDept ")
                .append("LEFT JOIN rfc.department rfcDept ");

        jpql.append("WHERE pi.retired = :ret ")
                .append("AND timedItem.retired = :itemRet ")
                .append("AND pe.retired = :peRet ");
        params.put("ret", false);
        params.put("itemRet", false);
        params.put("peRet", false);

        if (fromDate != null && toDate != null) {
            jpql.append("AND pe.dateOfDischarge BETWEEN :fd AND :td ");
            params.put("fd", fromDate);
            params.put("td", toDate);
        }
        if (serviceAddedFromDate != null && serviceAddedToDate != null) {
            jpql.append("AND pi.createdAt BETWEEN :serviceFd AND :serviceTd ");
            params.put("serviceFd", serviceAddedFromDate);
            params.put("serviceTd", serviceAddedToDate);
        }
        if (invoiceFromDate != null && invoiceToDate != null) {
            jpql.append("AND (")
                    .append("bill.createdAt BETWEEN :invoiceFd AND :invoiceTd ")
                    .append("OR (bill.createdAt IS NULL AND finalBill.createdAt BETWEEN :invoiceFd AND :invoiceTd)")
                    .append(") ");
            params.put("invoiceFd", invoiceFromDate);
            params.put("invoiceTd", invoiceToDate);
        }
        if (item != null) {
            jpql.append("AND timedItem.id = :itemId ");
            params.put("itemId", item.getId());
        }
        if (admissionTypes != null && !admissionTypes.isEmpty()) {
            jpql.append("AND pe.admissionType IN :admissionTypes ");
            params.put("admissionTypes", admissionTypes);
        }
        if (roomCategories != null && !roomCategories.isEmpty()) {
            List<Long> roomCategoryIds = new ArrayList<>();
            for (RoomCategory roomCategory : roomCategories) {
                if (roomCategory != null && roomCategory.getId() != null) {
                    roomCategoryIds.add(roomCategory.getId());
                }
            }
            if (!roomCategoryIds.isEmpty()) {
                jpql.append("AND rfc.roomCategory.id IN :roomCategoryIds ");
                params.put("roomCategoryIds", roomCategoryIds);
            }
        }
        // Both filters mirror the COALESCE used for their columns, so filtering
        // never contradicts what the report shows: match the recorded
        // department when there is one, otherwise the fallback that is
        // displayed in its place.
        //
        // These compare the LEFT JOIN aliases rather than navigating
        // bill.fromDepartment directly. A path expression through the optional
        // bill would be resolved as an inner join and silently drop every row
        // that has no bill — exactly the older rows the fallback exists for.
        if (serviceDepartment != null) {
            jpql.append("AND (billFromDept = :serviceDepartment ")
                    .append("OR (billFromDept IS NULL AND dept = :serviceDepartment)) ");
            params.put("serviceDepartment", serviceDepartment);
        }
        if (billedDepartment != null) {
            jpql.append("AND (billToDept = :billedDepartment ")
                    .append("OR (billToDept IS NULL AND bDept = :billedDepartment) ")
                    .append("OR (billToDept IS NULL AND bDept IS NULL AND rfcDept = :billedDepartment)) ");
            params.put("billedDepartment", billedDepartment);
        }
        if (serviceGroup != null && !serviceGroup.trim().isEmpty()) {
            jpql.append("AND LOWER(timedItem.category.name) LIKE :serviceGroup ");
            params.put("serviceGroup", "%" + serviceGroup.trim().toLowerCase() + "%");
        }

        jpql.append("ORDER BY pe.dateOfDischarge, pe.bhtNo, timedItem.name, pi.fromTime ");
        System.out.println("jpql = " + jpql);
        System.out.println("params = " + params);

        List<DurationServiceReportDTO> results = (List<DurationServiceReportDTO>) (Object) billItemFacade.findLightsByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);

        if (results == null) {
            results = new ArrayList<>();
        }

        this.durationServiceReportRows = results;
    }

    public void exportDurationServiceReportToPDF() {
        if (durationServiceReportRows == null || durationServiceReportRows.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();

        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate,
                sessionController.getApplicationPreference().getLongDateFormat());
        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Duration_Service_Report_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Duration_Service_Report.pdf");
        }

        SimpleDateFormat generatedAtFormat = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        SimpleDateFormat dateTimeFormat = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            com.itextpdf.text.Document document = new com.itextpdf.text.Document(com.itextpdf.text.PageSize.A3.rotate(), 12, 12, 18, 18);
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open();

            if (institutionName != null && !institutionName.isEmpty()) {
                document.add(new com.itextpdf.text.Paragraph(institutionName,
                        com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 16)));
            }
            document.add(new com.itextpdf.text.Paragraph("Duration Service Report",
                    com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 14)));
            document.add(new com.itextpdf.text.Paragraph("Date: " + generatedAtFormat.format(new Date()),
                    com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 10)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            com.itextpdf.text.pdf.PdfPTable infoTable = pharmacyController.createInfoTablePdfExport(generatedAtFormat, getFiltersForDurationServiceReport());
            if (infoTable != null) {
                document.add(infoTable);
            }

            String[] headers = new String[]{
                "S. No.", "BHT No", "MRN No", "Consultant", "Surgery", "Service Dept.",
                "Billed Dept.", "Service", "Service Group", "Start Time", "End Time", "Duration",
                "Base Price", "Discount", "Sponsor Discount", "Sponsor Net.",
                "Patient Amt", "Adjusted Amt", "Creator", "Checked By", "Checked At"
            };
            float[] widths = new float[]{
                0.6f, 1.1f, 1.1f, 2.0f, 1.8f, 1.8f, 1.8f, 2.3f, 1.8f, 1.5f, 1.5f,
                1.1f, 1.1f, 1.1f, 1.1f, 1.1f, 1.1f, 1.1f, 1.5f, 1.5f, 1.5f
            };

            com.itextpdf.text.Font headerFont = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 6);
            com.itextpdf.text.Font bodyFont = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 6);
            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(headers.length);
            table.setWidthPercentage(100);
            table.setWidths(widths);
            table.setHeaderRows(1);

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase(header, headerFont));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                cell.setHorizontalAlignment(com.itextpdf.text.Element.ALIGN_CENTER);
                cell.setVerticalAlignment(com.itextpdf.text.Element.ALIGN_MIDDLE);
                cell.setPadding(2f);
                table.addCell(cell);
            }

            int index = 1;
            for (DurationServiceReportDTO row : durationServiceReportRows) {
                table.addCell(textCell(String.valueOf(index++), bodyFont));
                table.addCell(textCell(row.getBhtNo(), bodyFont));
                table.addCell(textCell(row.getMrnNo(), bodyFont));
                table.addCell(textCell(row.getConsultantName(), bodyFont));
                table.addCell(textCell(row.getSurgeryName(), bodyFont));
                table.addCell(textCell(row.getServiceDepartmentName(), bodyFont));
                table.addCell(textCell(row.getCreatingLocation(), bodyFont));
                table.addCell(textCell(row.getServiceName(), bodyFont));
                table.addCell(textCell(row.getServiceGroupName(), bodyFont));
                table.addCell(textCell(formatDate(row.getStartTime(), dateTimeFormat), bodyFont));
                table.addCell(textCell(formatDate(row.getEndTime(), dateTimeFormat), bodyFont));
                table.addCell(textCell(row.getDuration(), bodyFont));
                table.addCell(numCell(row.getBasePrice(), bodyFont));
                table.addCell(numCell(row.getDiscountAmount(), bodyFont));
                table.addCell(numCell(row.getSponsorDiscount(), bodyFont));
                table.addCell(numCell(row.getSponsorNet(), bodyFont));
                table.addCell(numCell(row.getPatientAmount(), bodyFont));
                table.addCell(numCell(row.getAdjustedAmount(), bodyFont));
                table.addCell(textCell(row.getCreatorName(), bodyFont));
                table.addCell(textCell(row.getCheckedByName(), bodyFont));
                table.addCell(textCell(formatDate(row.getCheckedAt(), dateTimeFormat), bodyFont));
            }

            document.add(table);
            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Error exporting Duration Service Report to PDF", e);
        }
    }

    private Map<String, Object> getFiltersForDurationServiceReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("Discharge Date From", fromDate != null ? sdf.format(fromDate) : "All");
        filters.put("Discharge Date To", toDate != null ? sdf.format(toDate) : "All");
        filters.put("Service Added Date From", serviceAddedFromDate != null ? sdf.format(serviceAddedFromDate) : "All");
        filters.put("Service Added Date To", serviceAddedToDate != null ? sdf.format(serviceAddedToDate) : "All");
        filters.put("Invoice Date From", invoiceFromDate != null ? sdf.format(invoiceFromDate) : "All");
        filters.put("Invoice Date To", invoiceToDate != null ? sdf.format(invoiceToDate) : "All");
        filters.put("Service Name", item != null ? item.getName() : "All Services");
        filters.put("Admission Types", namesForDurationServiceReport(admissionTypes));
        filters.put("Room Categories", namesForDurationServiceReport(roomCategories));
        filters.put("Service Department", serviceDepartment != null ? serviceDepartment.getName() : "All Service Departments");
        filters.put("Billed Department", billedDepartment != null ? billedDepartment.getName() : "All Billed Departments");
        filters.put("Visit Type", visitType != null && !visitType.trim().isEmpty() ? visitType : "All");
        filters.put("Service Group", serviceGroup != null && !serviceGroup.trim().isEmpty() ? serviceGroup.trim() : "All");
        return filters;
    }

    public void postProcessDurationServiceReportExcel(Object document) {
        if (document == null) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Document is null in postProcessDurationServiceReportExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }

        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "Duration Service Report");
        sheet.shiftRows(0, sheet.getLastRowNum(), 7);

        Map<String, Object> filters = getFiltersForDurationServiceReport();
        if (filters != null && !filters.isEmpty()) {
            pharmacyController.addMetaDataToExcelSheet(workbook, sheet, 0, "Duration Service Report", filters);
        }
    }

    private String namesForDurationServiceReport(List<?> values) {
        if (values == null || values.isEmpty()) {
            return "All";
        }
        StringBuilder names = new StringBuilder();
        for (Object value : values) {
            if (value == null) {
                continue;
            }
            String name = value.toString();
            if (value instanceof AdmissionType) {
                name = ((AdmissionType) value).getName();
            } else if (value instanceof RoomCategory) {
                name = ((RoomCategory) value).getName();
            }
            if (name == null || name.trim().isEmpty()) {
                continue;
            }
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(name);
        }
        return names.length() > 0 ? names.toString() : "All";
    }

    private String formatDate(Date date, SimpleDateFormat sdf) {
        return date != null ? sdf.format(date) : "-";
    }

    private String personName(Person person) {
        return person != null && person.getNameWithTitle() != null ? person.getNameWithInitials() : "";
    }

    private void createProfitMatrixSummaryReport() {
        Map<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder();
        jpql.append("SELECT new com.divudi.core.data.dto.ProfitMatrixRowDTO(")
                .append("fb.deptId, ")
                .append("pe.bhtNo, ")
                .append("pat.phn, ")
                .append("per.name, ")
                .append("CASE WHEN type(pe) = Admission THEN 'IP' ELSE 'OPD' END, ")
                .append("rdPer.name, ")
                .append("rdPer.title, ")
                .append("pe.grantTotal, ")
                .append("rfc.roomCategory, ")
                .append("pe.netTotal ")
                .append(") ")
                .append("FROM Admission pe ")
                .append("LEFT JOIN pe.finalBill fb ")
                .append("LEFT JOIN pe.patient pat ")
                .append("LEFT JOIN pat.person per ")
                .append("LEFT JOIN pe.referringConsultant rd ")
                .append("LEFT JOIN rd.person rdPer ")
                .append("LEFT JOIN pe.currentPatientRoom room ")
                .append("LEFT JOIN room.roomFacilityCharge rfc ");

        jpql.append("WHERE pe.retired = :ret ")
                .append("AND pe.dateOfAdmission BETWEEN :fd AND :td ")
                .append("AND pe.discharged = true ")
                .append("AND pe.paymentFinalized = true ");

        params.put("ret", false);
        params.put("fd", fromDate);
        params.put("td", toDate);

        if (institution != null) {
            jpql.append("AND pe.institution = :inst ");
            params.put("inst", institution);
        }
        if (site != null) {
            jpql.append("AND pe.department.site = :site ");
            params.put("site", site);
        }
        if (department != null) {
            jpql.append("AND pe.department = :dept ");
            params.put("dept", department);
        }
        if (roomCategories != null && !roomCategories.isEmpty()) {
            jpql.append("AND rfc.roomCategory.id IN :roomCatIds ");
            List<Long> roomCatIds = roomCategories.stream()
                    .map(rc -> rc.getId())
                    .collect(java.util.stream.Collectors.toList());
            params.put("roomCatIds", roomCatIds);
        }
        if (admissionTypes != null && !admissionTypes.isEmpty()) {
            jpql.append("AND pe.admissionType IN :admTypes ");
            params.put("admTypes", admissionTypes);
        }
        if (invoiceNumber != null && !invoiceNumber.trim().isEmpty()) {
            jpql.append("AND fb.deptId = :inv ");
            params.put("inv", invoiceNumber.trim());
        }
        if (patientEncounterDtoForBhtNo != null) {
            jpql.append("AND pe.bhtNo = :bht ");
            params.put("bht", patientEncounterDtoForBhtNo.getBhtNo());
        }
        if (patientEncounterDto != null) {
            jpql.append("AND per.name = :pn ");
            params.put("pn", patientEncounterDto.getPatientName());
        }
        jpql.append("ORDER BY pe.dateOfAdmission ");

        profitMatrixSummaryRows = (List<ProfitMatrixRowDTO>) peFacade.findLightsByJpql(
                jpql.toString(), params, TemporalType.TIMESTAMP);

        totalNetTotal = 0.0;
        totalInvoiceAmount = 0.0;
        totalProfitMargin = 0.0;
        if (profitMatrixSummaryRows != null) {
            for (ProfitMatrixRowDTO row : profitMatrixSummaryRows) {
                String pmJpql = "SELECT SUM(bi.netValue * bi.item.category.profitMargin) "
                        + "FROM BillItem bi "
                        + "WHERE bi.bill.patientEncounter.bhtNo = :bht "
                        + "AND bi.retired = false "
                        + "AND bi.bill.retired = false "
                        + "AND bi.bill.cancelled = false";
                Map<String, Object> pmParams = new HashMap<>();
                pmParams.put("bht", row.getAdmissionNo());
                Double pm = billItemFacade.findDoubleByJpql(pmJpql, pmParams);
                if (pm == null) {
                    pm = 0.0;
                }
                row.setProfitMargin(pm);
                double invAmt = row.getInvoiceAmount() != null ? row.getInvoiceAmount() : 0.0;
                row.setFinalAmount(invAmt + pm);

                if (row.getFinalAmount() != null) {
                    totalNetTotal += row.getFinalAmount();
                }
                if (row.getInvoiceAmount() != null) {
                    totalInvoiceAmount += row.getInvoiceAmount();
                }
                if (row.getProfitMargin() != null) {
                    totalProfitMargin += row.getProfitMargin();
                }
            }
        }
    }

    private void createProfitMatrixDetailReport() {
        Map<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder();

        jpql.append("SELECT new com.divudi.core.data.dto.ProfitMatrixRowDTO(")
                .append("COALESCE(fb.deptId, b.deptId), ")
                .append("pe.bhtNo, ")
                .append("pat.phn, ")
                .append("per.name, ")
                .append("CASE WHEN type(pe) = Admission THEN 'IP' ELSE 'OPD' END, ")
                .append("rdPer.name, ")
                .append("rdPer.title, ")
                .append("i.name, ")
                .append("i.inwardChargeType, ")
                .append("iDept.name, ")
                .append("pe.grantTotal, ")
                .append("bi.netValue, ")
                .append("pe.netTotal, ")
                .append(" cat.profitMargin ")
                .append(") ")
                .append("FROM BillItem bi ")
                .append("JOIN bi.bill b ")
                .append("JOIN b.patientEncounter pe ")
                .append("LEFT JOIN pe.finalBill fb ")
                .append("LEFT JOIN pe.patient pat ")
                .append("LEFT JOIN pat.person per ")
                .append("LEFT JOIN pe.referringConsultant rd ")
                .append("LEFT JOIN rd.person rdPer ")
                .append("LEFT JOIN bi.item i ")
                .append("LEFT JOIN i.category cat ")
                .append("LEFT JOIN i.department iDept ")
                .append("LEFT JOIN pe.currentPatientRoom room ")
                .append("LEFT JOIN room.roomFacilityCharge rfc ");

        jpql.append("WHERE bi.retired = :ret ")
                .append("AND b.retired = :bret ")
                .append("AND b.cancelled = :can ")
                .append("AND pe.retired = :peret ")
                .append("AND bi.netValue > 0.0 ")
                .append("AND pe.dateOfAdmission BETWEEN :fd AND :td ")
                .append("AND pe.discharged = true ")
                .append("AND pe.paymentFinalized = true ");

        params.put("ret", false);
        params.put("bret", false);
        params.put("can", false);
        params.put("peret", false);
        params.put("fd", fromDate);
        params.put("td", toDate);

        if (institution != null) {
            jpql.append("AND pe.institution = :inst ");
            params.put("inst", institution);
        }
        if (site != null) {
            jpql.append("AND pe.department.site = :site ");
            params.put("site", site);
        }
        if (department != null) {
            jpql.append("AND pe.department = :dept ");
            params.put("dept", department);
        }
        if (roomCategories != null && !roomCategories.isEmpty()) {
            jpql.append("AND rfc.roomCategory.id IN :roomCatIds ");
            List<Long> roomCatIds = roomCategories.stream()
                    .map(rc -> rc.getId())
                    .collect(java.util.stream.Collectors.toList());
            params.put("roomCatIds", roomCatIds);
        }
        if (admissionTypes != null && !admissionTypes.isEmpty()) {
            jpql.append("AND pe.admissionType IN :admTypes ");
            params.put("admTypes", admissionTypes);
        }
        if (invoiceNumber != null && !invoiceNumber.trim().isEmpty()) {
            jpql.append("AND b.deptId = :inv ");
            params.put("inv", invoiceNumber.trim());
        }
        if (patientEncounterDtoForBhtNo != null) {
            jpql.append("AND pe.bhtNo = :bht ");
            params.put("bht", patientEncounterDtoForBhtNo.getBhtNo());
        }
        if (patientEncounterDto != null) {
            String searchTerm = null;
            if (patientEncounterDto.getPatientName() != null
                    && !patientEncounterDto.getPatientName().trim().isEmpty()) {
                searchTerm = patientEncounterDto.getPatientName().trim().toLowerCase();
            } else if (patientEncounterDto.getPhn() != null
                    && !patientEncounterDto.getPhn().trim().isEmpty()) {
                searchTerm = patientEncounterDto.getPhn().trim().toLowerCase();
            }
            if (searchTerm != null) {
                jpql.append("AND (LOWER(per.name) LIKE :pn ")
                        .append("OR LOWER(pat.phn) LIKE :pn) ");
                params.put("pn", "%" + searchTerm + "%");
            }
        }

        jpql.append("ORDER BY pe.dateOfAdmission, b.deptId, i.name ");

        profitMatrixDetailRows = (List<ProfitMatrixRowDTO>) billItemFacade.findLightsByJpql(
                jpql.toString(), params, TemporalType.TIMESTAMP);

        totalNetTotal = 0.0;
        totalInvoiceAmount = 0.0;
        totalProfitMargin = 0.0;
        if (profitMatrixDetailRows != null) {
            Map<String, Double> pmMap = new HashMap<>();
            for (ProfitMatrixRowDTO row : profitMatrixDetailRows) {
                String inv = row.getAdmissionNo();
                if (inv != null) {
                    double pm = row.getProfitMargin() != null ? row.getProfitMargin() : 0.0;
                    pmMap.put(inv, pmMap.getOrDefault(inv, 0.0) + pm);
                }
            }

            Set<String> processedInvoices = new HashSet<>();
            for (ProfitMatrixRowDTO row : profitMatrixDetailRows) {
                String inv = row.getAdmissionNo();
                if (inv != null) {
                    double totalPm = pmMap.getOrDefault(inv, 0.0);
                    double invAmt = row.getInvoiceAmount() != null ? row.getInvoiceAmount() : 0.0;
                    row.setFinalAmount(invAmt + totalPm);
                }

                if (row.getInvoiceNo() != null && !processedInvoices.contains(row.getInvoiceNo())) {
                    processedInvoices.add(row.getInvoiceNo());
                    if (row.getFinalAmount() != null) {
                        totalNetTotal += row.getFinalAmount();
                    }
                    if (row.getInvoiceAmount() != null) {
                        totalInvoiceAmount += row.getInvoiceAmount();
                    }
                }
                if (row.getProfitMargin() != null) {
                    totalProfitMargin += row.getProfitMargin();
                }
            }
        }
    }

    public void downloadSummaryPdf() {
        if (profitMatrixSummaryRows == null || profitMatrixSummaryRows.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        Document document = null;
        try {
            FacesContext facesContext = FacesContext.getCurrentInstance();
            ExternalContext externalContext = facesContext.getExternalContext();
            externalContext.responseReset();
            externalContext.setResponseContentType("application/pdf");
            String fileName = "Profit_Matrix_Summary_" + new SimpleDateFormat("yyyyMMdd_HHmm").format(new Date()) + ".pdf";
            externalContext.setResponseHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

            OutputStream out = externalContext.getResponseOutputStream();
            document = new Document(PageSize.A3.rotate(), 20, 20, 30, 20);
            PdfWriter.getInstance(document, out);
            document.open();

            // ── Fonts ────────────────────────────────────────────────────────────
            com.lowagie.text.Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            com.lowagie.text.Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
            com.lowagie.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 7);
            com.lowagie.text.Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7);
            com.lowagie.text.Font grandFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);

            // ── Colors ───────────────────────────────────────────────────────────
            java.awt.Color headerBg = new java.awt.Color(33, 37, 41);   // dark header
            java.awt.Color headerFg = java.awt.Color.WHITE;
            java.awt.Color altRowBg = new java.awt.Color(245, 245, 245);
            java.awt.Color grandTotalBg = new java.awt.Color(52, 58, 64);

            // ── Fonts with white color for header ────────────────────────────────
            com.lowagie.text.Font headerFontWhite = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8,
                    com.lowagie.text.Font.NORMAL, headerFg);

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");

            // ── Title ─────────────────────────────────────────────────────────────
            Paragraph title = new Paragraph("Profit Matrix Summary Report", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(6);
            document.add(title);

            // ── Info table ────────────────────────────────────────────────────────
            PdfPTable infoTable = new PdfPTable(2);
            infoTable.setWidthPercentage(50);
            infoTable.setHorizontalAlignment(Element.ALIGN_LEFT);
            infoTable.setWidths(new float[]{1f, 2f});
            infoTable.setSpacingAfter(10);
            addInfoRow(infoTable, "Institution:", institution != null ? institution.getName() : "All", boldFont, normalFont);
            addInfoRow(infoTable, "From Date:", fromDate != null ? sdf.format(fromDate) : "-", boldFont, normalFont);
            addInfoRow(infoTable, "To Date:", toDate != null ? sdf.format(toDate) : "-", boldFont, normalFont);
            addInfoRow(infoTable, "Generated:", sdf.format(new Date()), boldFont, normalFont);
            document.add(infoTable);

            // ── Main table ────────────────────────────────────────────────────────
            String[] headers = {
                "#", "Invoice No", "Admission No", "MRN", "Patient Name",
                "Visit Type", "Referring Doctor", "Invoice Amount", "Profit Margin", "Final Amount"
            };
            float[] colWidths = {3f, 9f, 9f, 8f, 16f, 9f, 16f, 10f, 10f, 10f};

            PdfPTable table = new PdfPTable(headers.length);
            table.setWidthPercentage(100);
            table.setWidths(colWidths);
            table.setSpacingBefore(4);
            table.setHeaderRows(1);

            // Header row
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, headerFontWhite));
                cell.setBackgroundColor(headerBg);
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
                cell.setPadding(5);
                table.addCell(cell);
            }

            // Data rows
            double totalInvoice = 0, totalProfit = 0, totalFinal = 0;
            int idx = 1;
            for (ProfitMatrixRowDTO row : profitMatrixSummaryRows) {
                boolean alt = idx % 2 == 0;
                java.awt.Color bg = alt ? altRowBg : null;

                addPdfTextCell(table, String.valueOf(idx++), normalFont, bg, Element.ALIGN_CENTER);
                addPdfTextCell(table, nullSafe(row.getInvoiceNo()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getAdmissionNo()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getMrn()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getPatientName()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getVisitType()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getReferringDoctorName()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfNumberCell(table, row.getInvoiceAmount(), normalFont, bg);
                addPdfNumberCell(table, row.getProfitMargin(), normalFont, bg);
                addPdfNumberCell(table, row.getFinalAmount(), normalFont, bg);

                totalInvoice += row.getInvoiceAmount() != null ? row.getInvoiceAmount() : 0.0;
                totalProfit += row.getProfitMargin() != null ? row.getProfitMargin() : 0.0;
                totalFinal += row.getFinalAmount() != null ? row.getFinalAmount() : 0.0;
            }

            // Grand total row
            com.lowagie.text.Font grandFontWhite = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8,
                    com.lowagie.text.Font.NORMAL, headerFg);

            PdfPCell grandLabel = new PdfPCell(new Phrase("Grand Total:", grandFontWhite));
            grandLabel.setColspan(7);
            grandLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
            grandLabel.setBackgroundColor(grandTotalBg);
            grandLabel.setPadding(5);
            grandLabel.setBorderWidthTop(2);
            table.addCell(grandLabel);

            addPdfNumberCellBordered(table, totalInvoice, grandFontWhite, grandTotalBg);
            addPdfNumberCellBordered(table, totalProfit, grandFontWhite, grandTotalBg);
            addPdfNumberCellBordered(table, totalFinal, grandFontWhite, grandTotalBg);

            document.add(table);
            document.close();
            facesContext.responseComplete();

        } catch (DocumentException | IOException e) {
            JsfUtil.addErrorMessage("Error generating PDF: " + e.getMessage());
            if (document != null && document.isOpen()) {
                document.close();
            }
        }
    }

    public void downloadDetailPdf() {
        if (profitMatrixDetailRows == null || profitMatrixDetailRows.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        Document document = null;
        try {
            FacesContext facesContext = FacesContext.getCurrentInstance();
            ExternalContext externalContext = facesContext.getExternalContext();
            externalContext.responseReset();
            externalContext.setResponseContentType("application/pdf");
            String fileName = "Profit_Matrix_Detail_" + new SimpleDateFormat("yyyyMMdd_HHmm").format(new Date()) + ".pdf";
            externalContext.setResponseHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

            OutputStream out = externalContext.getResponseOutputStream();
            document = new Document(PageSize.A2.rotate(), 20, 20, 30, 20);
            PdfWriter.getInstance(document, out);
            document.open();

            // ── Fonts ─────────────────────────────────────────────────────────────
            com.lowagie.text.Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            com.lowagie.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 7);
            com.lowagie.text.Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7);

            // ── Colors ────────────────────────────────────────────────────────────
            java.awt.Color headerBg = new java.awt.Color(33, 37, 41);
            java.awt.Color headerFg = java.awt.Color.WHITE;
            java.awt.Color altRowBg = new java.awt.Color(245, 245, 245);
            java.awt.Color grandTotalBg = new java.awt.Color(52, 58, 64);

            com.lowagie.text.Font headerFontWhite = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8,
                    com.lowagie.text.Font.NORMAL, headerFg);
            com.lowagie.text.Font grandFontWhite = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8,
                    com.lowagie.text.Font.NORMAL, headerFg);

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");

            // ── Title ─────────────────────────────────────────────────────────────
            Paragraph title = new Paragraph("Profit Matrix Detail Report", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(6);
            document.add(title);

            // ── Info table ────────────────────────────────────────────────────────
            PdfPTable infoTable = new PdfPTable(2);
            infoTable.setWidthPercentage(50);
            infoTable.setHorizontalAlignment(Element.ALIGN_LEFT);
            infoTable.setWidths(new float[]{1f, 2f});
            infoTable.setSpacingAfter(10);
            addInfoRow(infoTable, "Institution:", institution != null ? institution.getName() : "All", boldFont, normalFont);
            addInfoRow(infoTable, "From Date:", fromDate != null ? sdf.format(fromDate) : "-", boldFont, normalFont);
            addInfoRow(infoTable, "To Date:", toDate != null ? sdf.format(toDate) : "-", boldFont, normalFont);
            addInfoRow(infoTable, "Generated:", sdf.format(new Date()), boldFont, normalFont);
            document.add(infoTable);

            // ── Main table ────────────────────────────────────────────────────────
            String[] headers = {
                "#", "Invoice No", "Admission No", "MRN", "Patient Name", "Visit Type",
                "Referring Doctor", "Service Name", "Service Dept",
                "Invoice Amt", "Service Val", "Profit Margin", "Matrix %", "Final Amt"
            };
            float[] colWidths = {3f, 7f, 7f, 7f, 12f, 7f, 12f, 12f, 10f, 8f, 8f, 8f, 7f, 8f};

            PdfPTable table = new PdfPTable(headers.length);
            table.setWidthPercentage(100);
            table.setWidths(colWidths);
            table.setSpacingBefore(4);
            table.setHeaderRows(1);

            // Header row
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, headerFontWhite));
                cell.setBackgroundColor(headerBg);
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
                cell.setPadding(5);
                table.addCell(cell);
            }

            // Data rows
            double totalInvoice = 0, totalServiceVal = 0, totalProfit = 0,
                    totalMatrix = 0, totalFinal = 0;
            int idx = 1;

            for (ProfitMatrixRowDTO row : profitMatrixDetailRows) {
                boolean alt = idx % 2 == 0;
                java.awt.Color bg = alt ? altRowBg : null;

                addPdfTextCell(table, String.valueOf(idx++), normalFont, bg, Element.ALIGN_CENTER);
                addPdfTextCell(table, nullSafe(row.getInvoiceNo()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getAdmissionNo()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getMrn()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getPatientName()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getVisitType()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getReferringDoctorName()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getServiceName()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfTextCell(table, nullSafe(row.getServiceDepartment()), normalFont, bg, Element.ALIGN_LEFT);
                addPdfNumberCell(table, row.getInvoiceAmount(), normalFont, bg);
                addPdfNumberCell(table, row.getServiceValue(), normalFont, bg);
                addPdfNumberCell(table, row.getProfitMargin(), normalFont, bg);
                addPdfNumberCell(table, row.getMatrixPercentage(), normalFont, bg);
                addPdfNumberCell(table, row.getFinalAmount(), normalFont, bg);

                totalInvoice += row.getInvoiceAmount() != null ? row.getInvoiceAmount() : 0.0;
                totalServiceVal += row.getServiceValue() != null ? row.getServiceValue() : 0.0;
                totalProfit += row.getProfitMargin() != null ? row.getProfitMargin() : 0.0;
                totalMatrix += row.getMatrixPercentage() != null ? row.getMatrixPercentage() : 0.0;
                totalFinal += row.getFinalAmount() != null ? row.getFinalAmount() : 0.0;
            }

            // Grand total row
            PdfPCell grandLabel = new PdfPCell(new Phrase("Grand Total:", grandFontWhite));
            grandLabel.setColspan(9);
            grandLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
            grandLabel.setBackgroundColor(grandTotalBg);
            grandLabel.setPadding(5);
            grandLabel.setBorderWidthTop(2);
            table.addCell(grandLabel);

            addPdfNumberCellBordered(table, totalInvoice, grandFontWhite, grandTotalBg);
            addPdfNumberCellBordered(table, totalServiceVal, grandFontWhite, grandTotalBg);
            addPdfNumberCellBordered(table, totalProfit, grandFontWhite, grandTotalBg);
            addPdfNumberCellBordered(table, totalMatrix, grandFontWhite, grandTotalBg);
            addPdfNumberCellBordered(table, totalFinal, grandFontWhite, grandTotalBg);

            document.add(table);
            document.close();
            facesContext.responseComplete();

        } catch (DocumentException | IOException e) {
            JsfUtil.addErrorMessage("Error generating PDF: " + e.getMessage());
            if (document != null && document.isOpen()) {
                document.close();
            }
        }
    }
    private List<PharmacySaleDepartmentDTO> pharmacySaleDepartments;

    public void processPharmacySaleReport() {
        pharmacySaleDepartments = null;
        grossFeeTotal = 0.0;
        discountTotal = 0.0;
        netTotal = 0.0;

        List<BillTypeAtomic> billtypes = new ArrayList<>();

        if ("OP".equals(reportType)) {
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_REFUND);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_ADD_TO_STOCK);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_PREBILL_SETTLED_AT_CASHIER);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEM_PAYMENTS);
        } else if ("IP".equals(reportType)) {
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE);
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION);
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_RETURN);
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE);
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_CANCELLATION);
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_RETURN);
            billtypes.add(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD);
            billtypes.add(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION);
            billtypes.add(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_RETURN);
            // Porter-based ward return (ward_pharmacy_return_to_pharmacy.xhtml, #21470/#21466)
            // is a separate return path from ISSUE_MEDICINE_ON_REQUEST_INWARD_RETURN and was
            // missing here, so those returns never netted against the original issue - the
            // issue kept being counted in full forever (issue #23210). Counted when the
            // pharmacy accepts the return, not when the ward sends it (#25509).
            billtypes.add(BillTypeAtomic.ACCEPT_RETURN_MEDICINE_INWARD);
        } else {
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_REFUND);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_ADD_TO_STOCK);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_PREBILL_SETTLED_AT_CASHIER);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS);
            billtypes.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEM_PAYMENTS);
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE);
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION);
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_RETURN);
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE);
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_CANCELLATION);
            billtypes.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_RETURN);
            billtypes.add(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD);
            billtypes.add(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION);
            billtypes.add(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_RETURN);
            billtypes.add(BillTypeAtomic.ACCEPT_RETURN_MEDICINE_INWARD);
        }

        StringBuilder jpql = new StringBuilder();
        jpql.append("SELECT NEW com.divudi.core.data.dto.PharmacySaleItemDTO(");
        jpql.append("bi.bill.department.id, ");
        jpql.append("bi.bill.department.name, ");
        jpql.append("pe.bhtNo, ");
        jpql.append("bi.bill.id, ");
        jpql.append("bi.bill.deptId, ");
        jpql.append("bi.bill.insId, ");
        jpql.append("bi.bill.createdAt, ");
        jpql.append("pt.phn, ");
        jpql.append("pn.name, ");
        jpql.append("item.id, ");
        jpql.append("item.name, ");
        jpql.append("bi.qty, ");
        jpql.append("pbi.retailRate, ");
        jpql.append("pbi.purchaseRate, ");
        jpql.append("bi.grossValue, ");
        jpql.append("bi.marginValue, ");
        jpql.append("bi.discount, ");
        jpql.append("bi.bill.netTotal, ");
        jpql.append("bi.bill.billTypeAtomic, ");
        jpql.append("bi.netValue) ");
        jpql.append("FROM BillItem bi ");
        jpql.append("JOIN bi.item item ");
        jpql.append("LEFT JOIN bi.pharmaceuticalBillItem pbi ");
        jpql.append("LEFT JOIN bi.bill.patientEncounter pe ");
        jpql.append("LEFT JOIN bi.bill.patient pt ");
        jpql.append("LEFT JOIN pt.person pn ");
        jpql.append("WHERE bi.bill.billTypeAtomic IN :bTypes ");
        jpql.append("AND bi.bill.createdAt BETWEEN :fd AND :td ");
        jpql.append("AND bi.retired = :retired ");
        // Only the pharmacy's ACCEPT_RETURN_MEDICINE_INWARD bill is counted for the porter
        // flow (#25509); a ward return cancelled before acceptance never gets one, so the
        // cancelled-return exclusion that used to sit here is no longer needed.

        Map<String, Object> m = new HashMap<>();
        m.put("retired", false);
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bTypes", billtypes);

        if (institution != null) {
            jpql.append("AND bi.bill.institution = :ins ");
            m.put("ins", institution);
        }

        if (site != null) {
            jpql.append("AND bi.bill.department.site = :site ");
            m.put("site", site);
        }

        if (department != null) {
            jpql.append("AND bi.bill.department = :dep ");
            m.put("dep", department);
        }

        jpql.append("ORDER BY bi.bill.department.name, pe.bhtNo, bi.bill.billDate, bi.id");

        List<PharmacySaleItemDTO> flatItems = (List<PharmacySaleItemDTO>) billItemFacade
                .findLightsByJpql(jpql.toString(), m, TemporalType.TIMESTAMP);

        pharmacySaleDepartments = buildHierarchy(flatItems);

        if (pharmacySaleDepartments != null) {
            for (PharmacySaleDepartmentDTO dept : pharmacySaleDepartments) {
                dept.calculateTotals();
                grossFeeTotal += dept.getTotalGrossValue() != null ? dept.getTotalGrossValue() : 0.0;
                discountTotal += dept.getTotalDiscount() != null ? dept.getTotalDiscount() : 0.0;
                netTotal += dept.getTotalNetValue() != null ? dept.getTotalNetValue() : 0.0;
            }
        }
    }

    private static final Set<BillTypeAtomic> RETURN_BILL_TYPES = new HashSet<>(Arrays.asList(
            BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_RETURN,
            BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_RETURN,
            BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_RETURN,
            // Pharmacy accept of a porter-based ward return - qty is stored positive
            // (PharmacyReturnFromWardReceiveController), so it needs forcing negative here
            // like the other return types (issue #23210, #25509).
            BillTypeAtomic.ACCEPT_RETURN_MEDICINE_INWARD,
            BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION,
            BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_CANCELLATION,
            BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION,
            BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED,
            BillTypeAtomic.PHARMACY_RETAIL_SALE_REFUND,
            BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS,
            BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEM_PAYMENTS
    ));

    private List<PharmacySaleDepartmentDTO> buildHierarchy(List<PharmacySaleItemDTO> flatItems) {
        if (flatItems == null || flatItems.isEmpty()) {
            return new ArrayList<>();
        }

        Map<Long, PharmacySaleDepartmentDTO> departmentMap = new LinkedHashMap<>();
        Map<Long, Map<Long, PharmacySaleBhtBillDTO>> deptBillMaps = new HashMap<>();

        for (PharmacySaleItemDTO item : flatItems) {
            Long deptKey = item.getDepartmentId();
            if (deptKey == null) {
                deptKey = 0L;
            }

            PharmacySaleDepartmentDTO deptDto = departmentMap.get(deptKey);
            if (deptDto == null) {
                deptDto = new PharmacySaleDepartmentDTO();
                deptDto.setDepartmentId(deptKey);
                deptDto.setDepartmentName(item.getDepartmentName());
                deptDto.setBhtBills(new ArrayList<>());
                departmentMap.put(deptKey, deptDto);
                deptBillMaps.put(deptKey, new LinkedHashMap<>());
            }

            Long billKey = item.getBillId() != null ? item.getBillId() : 0L;
            Map<Long, PharmacySaleBhtBillDTO> billMap = deptBillMaps.get(deptKey);

            PharmacySaleBhtBillDTO bhtDto = billMap.get(billKey);
            if (bhtDto == null) {
                bhtDto = new PharmacySaleBhtBillDTO();
                bhtDto.setBhtNumber(item.getBhtNumber());
                bhtDto.setBillId(item.getBillId());
                bhtDto.setDeptId(item.getDeptId());
                bhtDto.setInsId(item.getInsId());
                bhtDto.setBillDate(item.getBillDate());
                bhtDto.setPatientPhn(item.getPatientPhn());
                bhtDto.setPatientName(item.getPatientName());
                bhtDto.setItems(new ArrayList<>());
                billMap.put(billKey, bhtDto);
                deptDto.getBhtBills().add(bhtDto);
            }

            if (RETURN_BILL_TYPES.contains(item.getBillTypeAtomic())) {
                item.setQty(item.getQty() != null ? -Math.abs(item.getQty()) : null);
                item.setGrossValue(item.getGrossValue() != null ? -Math.abs(item.getGrossValue()) : null);
                item.setDiscount(item.getDiscount() != null ? -Math.abs(item.getDiscount()) : null);
                item.setNetValue(item.getNetValue() != null ? -Math.abs(item.getNetValue()) : null);
                item.setMarginValue(item.getMarginValue() != null ? -Math.abs(item.getMarginValue()) : null);
            }

            bhtDto.getItems().add(item);
        }

        return new ArrayList<>(departmentMap.values());
    }

    public void downloadPharmacySaleReportExcel() {
        if (pharmacySaleDepartments == null || pharmacySaleDepartments.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        SXSSFWorkbook workbook = null;
        try {
            // SXSSFWorkbook: streaming API, keeps only 100 rows in memory
            workbook = new SXSSFWorkbook(100);
            workbook.setCompressTempFiles(true);
            SXSSFSheet sheet = workbook.createSheet("Pharmacy Sale Report");

            // Pre-create all styles once
            ExcelStyleBundle styles = createStyleBundle(workbook);
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");

            int rowIdx = 0;

            // Title
            Row titleRow = sheet.createRow(rowIdx++);
            createCell(titleRow, 0, "Pharmacy Sale Report (OP/IP)", styles.title);

            rowIdx++; // blank

            // Report info
            rowIdx = writeInfoRow(sheet, rowIdx, "Institution:", institution != null ? institution.getName() : "All", styles);
            rowIdx = writeInfoRow(sheet, rowIdx, "Site:", site != null ? site.getName() : "All", styles);
            rowIdx = writeInfoRow(sheet, rowIdx, "Store/Department:", department != null ? department.getName() : "All", styles);
            rowIdx = writeInfoRow(sheet, rowIdx, "From Date:", fromDate != null ? sdf.format(fromDate) : "", styles);
            rowIdx = writeInfoRow(sheet, rowIdx, "To Date:", toDate != null ? sdf.format(toDate) : "", styles);

            rowIdx++; // blank

            // Column headers
            String[] headers = {
                "MRNO", "BHT No.", "Invoice No.", "Bill No.", "Invoice Date/Qty",
                "Item Rate", "Gross Value", "Gross Total",
                "Margin Value", "Margin Total",
                "Discount Value", "Discount Total",
                "Net Value", "Net Total"
            };
            Row headerRow = sheet.createRow(rowIdx++);
            for (int i = 0; i < headers.length; i++) {
                createCell(headerRow, i, headers[i], styles.header);
            }

            // Data
            for (PharmacySaleDepartmentDTO dept : pharmacySaleDepartments) {

                // Department header
                Row deptRow = sheet.createRow(rowIdx++);
                createCell(deptRow, 0, dept.getDepartmentName(), styles.deptHeader);
                for (int i = 1; i < 14; i++) {
                    createCell(deptRow, i, "", styles.deptHeader);
                }

                if (dept.getBhtBills() != null) {
                    for (PharmacySaleBhtBillDTO bht : dept.getBhtBills()) {

                        // Bill header
                        Row billRow = sheet.createRow(rowIdx++);
                        createCell(billRow, 0, bht.getPatientPhn(), styles.billHeader);
                        createCell(billRow, 1, bht.getBhtNumber(), styles.billHeader);
                        createCell(billRow, 2, bht.getDeptId(), styles.billHeader);
                        createCell(billRow, 3, bht.getInsId(), styles.billHeader);
                        createCell(billRow, 4, bht.getBillDate() != null ? sdf.format(bht.getBillDate()) : "", styles.billHeader);
                        for (int i = 5; i < 14; i++) {
                            createCell(billRow, i, "", styles.billHeader);
                        }

                        // Items
                        if (bht.getItems() != null) {
                            for (PharmacySaleItemDTO item : bht.getItems()) {
                                Row itemRow = sheet.createRow(rowIdx++);
                                createCell(itemRow, 0, "   " + nullSafe(item.getItemName()), styles.normal);
                                for (int i = 1; i < 4; i++) {
                                    createCell(itemRow, i, "", styles.normal);
                                }
                                createNumericCell(itemRow, 4, item.getQty(), styles.number);
                                createNumericCell(itemRow, 5, item.getRetailRate(), styles.number);
                                createNumericCell(itemRow, 6, item.getGrossValue(), styles.number);
                                createCell(itemRow, 7, "", styles.normal);
                                createNumericCell(itemRow, 8, item.getMarginValue(), styles.number);
                                createCell(itemRow, 9, "", styles.normal);
                                createNumericCell(itemRow, 10, item.getDiscount(), styles.number);
                                createCell(itemRow, 11, "", styles.normal);
                                createNumericCell(itemRow, 12, item.getNetValue(), styles.number);
                                createCell(itemRow, 13, "", styles.normal);
                            }
                        }

                        // BHT subtotal
                        Row bhtTotalRow = sheet.createRow(rowIdx++);
                        for (int i = 0; i < 4; i++) {
                            createCell(bhtTotalRow, i, "", styles.bhtTotal);
                        }
                        createCell(bhtTotalRow, 4, "BHT Total:", styles.bhtTotal);
                        createCell(bhtTotalRow, 5, "", styles.bhtTotal);
                        createCell(bhtTotalRow, 6, "", styles.bhtTotal);
                        createNumericCell(bhtTotalRow, 7, bht.getTotalGrossValue(), styles.bhtTotalNumber);
                        createCell(bhtTotalRow, 8, "", styles.bhtTotal);
                        createNumericCell(bhtTotalRow, 9, bht.getTotalMarginValue(), styles.bhtTotalNumber);
                        createCell(bhtTotalRow, 10, "", styles.bhtTotal);
                        createNumericCell(bhtTotalRow, 11, bht.getTotalDiscount(), styles.bhtTotalNumber);
                        createCell(bhtTotalRow, 12, "", styles.bhtTotal);
                        createNumericCell(bhtTotalRow, 13, bht.getTotalNetValue(), styles.bhtTotalNumber);
                    }
                }

                // Department subtotal
                Row deptTotalRow = sheet.createRow(rowIdx++);
                for (int i = 0; i < 4; i++) {
                    createCell(deptTotalRow, i, "", styles.deptTotal);
                }
                createCell(deptTotalRow, 4, dept.getDepartmentName() + " Total:", styles.deptTotal);
                createCell(deptTotalRow, 5, "", styles.deptTotal);
                createCell(deptTotalRow, 6, "", styles.deptTotal);
                createNumericCell(deptTotalRow, 7, dept.getTotalGrossValue(), styles.deptTotalNumber);
                createCell(deptTotalRow, 8, "", styles.deptTotal);
                createNumericCell(deptTotalRow, 9, dept.getTotalMarginValue(), styles.deptTotalNumber);
                createCell(deptTotalRow, 10, "", styles.deptTotal);
                createNumericCell(deptTotalRow, 11, dept.getTotalDiscount(), styles.deptTotalNumber);
                createCell(deptTotalRow, 12, "", styles.deptTotal);
                createNumericCell(deptTotalRow, 13, dept.getTotalNetValue(), styles.deptTotalNumber);

                rowIdx++; // blank between departments
            }

            // Grand total
            rowIdx++;
            Row grandRow = sheet.createRow(rowIdx++);
            for (int i = 0; i < 4; i++) {
                createCell(grandRow, i, "", styles.grandTotal);
            }
            createCell(grandRow, 4, "Grand Total:", styles.grandTotal);
            createCell(grandRow, 5, "", styles.grandTotal);
            createCell(grandRow, 6, "", styles.grandTotal);
            createNumericCell(grandRow, 7, grossFeeTotal, styles.grandTotalNumber);
            createCell(grandRow, 8, "", styles.grandTotal);
            createCell(grandRow, 9, "", styles.grandTotal);
            createCell(grandRow, 10, "", styles.grandTotal);
            createNumericCell(grandRow, 11, discountTotal, styles.grandTotalNumber);
            createCell(grandRow, 12, "", styles.grandTotal);
            createNumericCell(grandRow, 13, netTotal, styles.grandTotalNumber);

            // Set column widths manually (autoSizeColumn not available with SXSSF streaming)
            int[] colWidths = {3500, 3500, 3000, 3000, 4500, 3000, 3000, 3000, 3000, 3000, 3000, 3000, 3000, 3000};
            for (int i = 0; i < colWidths.length; i++) {
                sheet.setColumnWidth(i, colWidths[i]);
            }

            // Write to response
            FacesContext facesContext = FacesContext.getCurrentInstance();
            ExternalContext externalContext = facesContext.getExternalContext();
            externalContext.responseReset();
            externalContext.setResponseContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            String fileName = "Pharmacy_Sale_Report_" + new SimpleDateFormat("yyyyMMdd_HHmm").format(new Date()) + ".xlsx";
            externalContext.setResponseHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

            try (OutputStream out = externalContext.getResponseOutputStream()) {
                workbook.write(out);
                out.flush();
            }
            facesContext.responseComplete();

        } catch (IOException e) {
            JsfUtil.addErrorMessage("Error generating Excel: " + e.getMessage());
        } finally {
            if (workbook != null) {
                try {
                    workbook.dispose(); // Clean up SXSSF temp files
                    workbook.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public String getBhtNo() {
        return bhtNo;
    }

    public void setBhtNo(String bhtNo) {
        this.bhtNo = bhtNo;
    }

    public String getPatientName() {
        return patientName;
    }

    public void setPatientName(String patientName) {
        this.patientName = patientName;
    }

    public List<AdmissionType> getAdmissionTypes() {
        return admissionTypes;
    }

    public void setAdmissionTypes(List<AdmissionType> admissionTypes) {
        this.admissionTypes = admissionTypes;
    }

    public List<RoomCategory> getRoomCategories() {
        return roomCategories;
    }

    public void setRoomCategories(List<RoomCategory> roomCategories) {
        this.roomCategories = roomCategories;
    }

    public Department getServiceDepartment() {
        return serviceDepartment;
    }

    public void setServiceDepartment(Department serviceDepartment) {
        this.serviceDepartment = serviceDepartment;
    }

    public Department getBilledDepartment() {
        return billedDepartment;
    }

    public void setBilledDepartment(Department billedDepartment) {
        this.billedDepartment = billedDepartment;
    }

    public Date getServiceAddedFromDate() {
        return serviceAddedFromDate;
    }

    public void setServiceAddedFromDate(Date serviceAddedFromDate) {
        this.serviceAddedFromDate = serviceAddedFromDate;
    }

    public Date getServiceAddedToDate() {
        return serviceAddedToDate;
    }

    public void setServiceAddedToDate(Date serviceAddedToDate) {
        this.serviceAddedToDate = serviceAddedToDate;
    }

    public Date getInvoiceFromDate() {
        return invoiceFromDate;
    }

    public void setInvoiceFromDate(Date invoiceFromDate) {
        this.invoiceFromDate = invoiceFromDate;
    }

    public Date getInvoiceToDate() {
        return invoiceToDate;
    }

    public void setInvoiceToDate(Date invoiceToDate) {
        this.invoiceToDate = invoiceToDate;
    }

    public String getServiceGroup() {
        return serviceGroup;
    }

    public void setServiceGroup(String serviceGroup) {
        this.serviceGroup = serviceGroup;
    }

    public List<DurationServiceReportDTO> getDurationServiceReportRows() {
        if (durationServiceReportRows == null) {
            durationServiceReportRows = new ArrayList<>();
        }
        return durationServiceReportRows;
    }

    public void setDurationServiceReportRows(List<DurationServiceReportDTO> durationServiceReportRows) {
        this.durationServiceReportRows = durationServiceReportRows;
    }

    public List<ProfitMatrixRowDTO> getProfitMatrixSummaryRows() {
        return profitMatrixSummaryRows;
    }

    public void setProfitMatrixSummaryRows(List<ProfitMatrixRowDTO> profitMatrixSummaryRows) {
        this.profitMatrixSummaryRows = profitMatrixSummaryRows;
    }

    public List<ProfitMatrixRowDTO> getProfitMatrixDetailRows() {
        return profitMatrixDetailRows;
    }

    public void setProfitMatrixDetailRows(List<ProfitMatrixRowDTO> profitMatrixDetailRows) {
        this.profitMatrixDetailRows = profitMatrixDetailRows;
    }

    public PatientEncounterDto getPatientEncounterDto() {
        return patientEncounterDto;
    }

    public void setPatientEncounterDto(PatientEncounterDto patientEncounterDto) {
        this.patientEncounterDto = patientEncounterDto;
    }

    public PatientEncounterDto getPatientEncounterDtoForBhtNo() {
        return patientEncounterDtoForBhtNo;
    }

    public void setPatientEncounterDtoForBhtNo(PatientEncounterDto patientEncounterDtoForBhtNo) {
        this.patientEncounterDtoForBhtNo = patientEncounterDtoForBhtNo;
    }

    // ---- Inpatient Direct Issue report (#24760) ----
    private static final Set<BillTypeAtomic> DIRECT_ISSUE_ISSUE_TYPES = new HashSet<>(Arrays.asList(
            BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE,
            BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE));

    private static final Set<BillTypeAtomic> DIRECT_ISSUE_NEGATIVE_TYPES = new HashSet<>(Arrays.asList(
            BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION,
            BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_RETURN,
            BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_CANCELLATION,
            BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_RETURN));

    private List<InpatientDirectIssueDepartmentDTO> inpatientDirectIssueDepartments;
    private double inpatientDirectIssueTotalQty;
    private double inpatientDirectIssueTotalRetail;
    private double inpatientDirectIssueTotalCost;

    public boolean isInpatientDirectIssueCostingEnabled() {
        return configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);
    }

    private static double nzd(Double d) {
        return d != null ? d : 0.0;
    }

    public void processInpatientDirectIssueReport() {
        inpatientDirectIssueDepartments = null;
        inpatientDirectIssueTotalQty = 0.0;
        inpatientDirectIssueTotalRetail = 0.0;
        inpatientDirectIssueTotalCost = 0.0;

        if (fromDate == null || toDate == null) {
            JsfUtil.addErrorMessage("Please select the from and to dates.");
            return;
        }

        List<BillTypeAtomic> allTypes = new ArrayList<>(DIRECT_ISSUE_ISSUE_TYPES);
        allTypes.addAll(DIRECT_ISSUE_NEGATIVE_TYPES);

        StringBuilder jpql = new StringBuilder();
        jpql.append("SELECT NEW com.divudi.core.data.dto.InpatientDirectIssueItemDTO(");
        jpql.append("bi.id, b.id, b.deptId, b.createdAt, b.billTypeAtomic, d.id, d.name, ");
        jpql.append("pe.id, pe.bhtNo, pn.name, pt.phn, ");
        jpql.append("item.id, item.code, item.name, bi.qty, ");
        jpql.append("pbi.retailRate, pbi.costRate, pbi.purchaseRate, bi.grossValue) ");
        jpql.append("FROM BillItem bi JOIN bi.bill b JOIN bi.item item ");
        jpql.append("LEFT JOIN b.department d ");
        jpql.append("LEFT JOIN bi.pharmaceuticalBillItem pbi ");
        jpql.append("LEFT JOIN b.patientEncounter pe ");
        jpql.append("LEFT JOIN pe.patient pt ");
        jpql.append("LEFT JOIN pt.person pn ");
        jpql.append("LEFT JOIN b.referenceBill rb ");
        jpql.append("LEFT JOIN b.billedBill ob ");
        jpql.append("WHERE b.billTypeAtomic IN :bTypes ");
        // Legacy request-issue cancellations were stored under the direct-issue cancellation type;
        // keep a return/cancellation row only when its original bill is a direct issue.
        jpql.append("AND (b.billTypeAtomic IN :issueTypes OR rb.billTypeAtomic IN :issueTypes OR ob.billTypeAtomic IN :issueTypes) ");
        jpql.append("AND b.createdAt BETWEEN :fd AND :td ");
        jpql.append("AND bi.retired = false AND (b.retired = false OR b.retired IS NULL) ");

        Map<String, Object> m = new HashMap<>();
        m.put("bTypes", allTypes);
        m.put("issueTypes", new ArrayList<>(DIRECT_ISSUE_ISSUE_TYPES));
        m.put("fd", fromDate);
        m.put("td", toDate);

        if (institution != null) {
            jpql.append("AND b.institution.id = :insId ");
            m.put("insId", institution.getId());
        }
        if (site != null) {
            jpql.append("AND d.site.id = :siteId ");
            m.put("siteId", site.getId());
        }
        if (department != null) {
            jpql.append("AND d.id = :depId ");
            m.put("depId", department.getId());
        }
        if (patientEncounterDtoForBhtNo != null && patientEncounterDtoForBhtNo.getId() != null) {
            jpql.append("AND pe.id = :peId ");
            m.put("peId", patientEncounterDtoForBhtNo.getId());
        }
        if (item != null) {
            jpql.append("AND item.id = :itemId ");
            m.put("itemId", item.getId());
        }
        jpql.append("ORDER BY d.name, pe.bhtNo, b.createdAt, bi.id");

        @SuppressWarnings("unchecked")
        List<InpatientDirectIssueItemDTO> flat = (List<InpatientDirectIssueItemDTO>) billItemFacade
                .findLightsByJpql(jpql.toString(), m, TemporalType.TIMESTAMP);

        inpatientDirectIssueDepartments = buildInpatientDirectIssueHierarchy(flat);
    }

    private List<InpatientDirectIssueDepartmentDTO> buildInpatientDirectIssueHierarchy(List<InpatientDirectIssueItemDTO> flat) {
        Map<Long, InpatientDirectIssueDepartmentDTO> deptMap = new LinkedHashMap<>();
        Map<String, InpatientDirectIssueBhtDTO> bhtMap = new HashMap<>();
        if (flat == null) {
            return new ArrayList<>();
        }
        for (InpatientDirectIssueItemDTO dto : flat) {
            double q = Math.abs(nzd(dto.getQty()));
            double retail = dto.getRetailRate() != null && dto.getRetailRate() > 0
                    ? q * dto.getRetailRate() : Math.abs(nzd(dto.getGrossValue()));
            Double cr = dto.getCostRate() != null && dto.getCostRate() > 0 ? dto.getCostRate() : dto.getPurchaseRate();
            double cost = q * nzd(cr);
            boolean neg = DIRECT_ISSUE_NEGATIVE_TYPES.contains(dto.getBillTypeAtomic());
            int sign = neg ? -1 : 1;
            dto.setNegative(neg);
            dto.setSignedQty(sign * q);
            dto.setRetailValue(sign * retail);
            dto.setCostValue(sign * cost);

            Long deptKey = dto.getDepartmentId() != null ? dto.getDepartmentId() : -1L;
            InpatientDirectIssueDepartmentDTO dept = deptMap.get(deptKey);
            if (dept == null) {
                dept = new InpatientDirectIssueDepartmentDTO(dto.getDepartmentId(),
                        dto.getDepartmentName() != null ? dto.getDepartmentName() : "Unknown");
                deptMap.put(deptKey, dept);
            }
            String bhtKey = deptKey + "|" + (dto.getEncounterId() != null ? dto.getEncounterId() : -1L);
            InpatientDirectIssueBhtDTO bht = bhtMap.get(bhtKey);
            if (bht == null) {
                bht = new InpatientDirectIssueBhtDTO(dto.getEncounterId(), dto.getBhtNo(),
                        dto.getPatientName(), dto.getPatientPhn());
                bhtMap.put(bhtKey, bht);
                dept.getBhts().add(bht);
            }
            bht.getItems().add(dto);
        }
        List<InpatientDirectIssueDepartmentDTO> result = new ArrayList<>(deptMap.values());
        for (InpatientDirectIssueDepartmentDTO d : result) {
            d.calculateTotals();
            inpatientDirectIssueTotalQty += d.getTotalQty();
            inpatientDirectIssueTotalRetail += d.getTotalRetail();
            inpatientDirectIssueTotalCost += d.getTotalCost();
        }
        return result;
    }

    public void downloadInpatientDirectIssueExcel() {
        if (inpatientDirectIssueDepartments == null || inpatientDirectIssueDepartments.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }
        boolean costing = isInpatientDirectIssueCostingEnabled();
        SXSSFWorkbook workbook = null;
        try {
            workbook = new SXSSFWorkbook(100);
            workbook.setCompressTempFiles(true);
            SXSSFSheet sheet = workbook.createSheet("Inpatient Direct Issue");
            ExcelStyleBundle styles = createStyleBundle(workbook);
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");
            int rowIdx = 0;

            Row titleRow = sheet.createRow(rowIdx++);
            createCell(titleRow, 0, "Inpatient Direct Issue Report", styles.title);
            rowIdx++;
            rowIdx = writeInfoRow(sheet, rowIdx, "Institution:", institution != null ? institution.getName() : "All", styles);
            rowIdx = writeInfoRow(sheet, rowIdx, "Site:", site != null ? site.getName() : "All", styles);
            rowIdx = writeInfoRow(sheet, rowIdx, "Store/Department:", department != null ? department.getName() : "All", styles);
            rowIdx = writeInfoRow(sheet, rowIdx, "BHT:", patientEncounterDtoForBhtNo != null ? nullSafe(patientEncounterDtoForBhtNo.getBhtNo()) : "All", styles);
            rowIdx = writeInfoRow(sheet, rowIdx, "Item:", item != null ? nullSafe(item.getName()) : "All", styles);
            rowIdx = writeInfoRow(sheet, rowIdx, "From Date:", fromDate != null ? sdf.format(fromDate) : "", styles);
            rowIdx = writeInfoRow(sheet, rowIdx, "To Date:", toDate != null ? sdf.format(toDate) : "", styles);
            rowIdx++;

            String[] headers = costing
                    ? new String[]{"Date", "Bill No.", "BHT No.", "Patient", "Item", "Qty", "Retail Value", "Cost Value"}
                    : new String[]{"Date", "Bill No.", "BHT No.", "Patient", "Item", "Qty", "Retail Value"};
            int cols = headers.length;
            Row headerRow = sheet.createRow(rowIdx++);
            for (int i = 0; i < cols; i++) {
                createCell(headerRow, i, headers[i], styles.header);
            }

            for (InpatientDirectIssueDepartmentDTO dept : inpatientDirectIssueDepartments) {
                Row deptRow = sheet.createRow(rowIdx++);
                createCell(deptRow, 0, dept.getDepartmentName(), styles.deptHeader);
                for (int i = 1; i < cols; i++) {
                    createCell(deptRow, i, "", styles.deptHeader);
                }
                for (InpatientDirectIssueBhtDTO bht : dept.getBhts()) {
                    for (InpatientDirectIssueItemDTO it : bht.getItems()) {
                        Row r = sheet.createRow(rowIdx++);
                        createCell(r, 0, it.getBillDate() != null ? sdf.format(it.getBillDate()) : "", styles.normal);
                        createCell(r, 1, it.getBillNo(), styles.normal);
                        createCell(r, 2, bht.getBhtNo(), styles.normal);
                        createCell(r, 3, bht.getPatientName(), styles.normal);
                        createCell(r, 4, it.getItemName(), styles.normal);
                        createNumericCell(r, 5, it.getSignedQty(), styles.number);
                        createNumericCell(r, 6, it.getRetailValue(), styles.number);
                        if (costing) {
                            createNumericCell(r, 7, it.getCostValue(), styles.number);
                        }
                    }
                    Row t = sheet.createRow(rowIdx++);
                    for (int i = 0; i < 5; i++) {
                        createCell(t, i, i == 4 ? "BHT Total:" : "", styles.bhtTotal);
                    }
                    createNumericCell(t, 5, bht.getTotalQty(), styles.bhtTotalNumber);
                    createNumericCell(t, 6, bht.getTotalRetail(), styles.bhtTotalNumber);
                    if (costing) {
                        createNumericCell(t, 7, bht.getTotalCost(), styles.bhtTotalNumber);
                    }
                }
                Row dt = sheet.createRow(rowIdx++);
                for (int i = 0; i < 5; i++) {
                    createCell(dt, i, i == 4 ? dept.getDepartmentName() + " Total:" : "", styles.deptTotal);
                }
                createNumericCell(dt, 5, dept.getTotalQty(), styles.deptTotalNumber);
                createNumericCell(dt, 6, dept.getTotalRetail(), styles.deptTotalNumber);
                if (costing) {
                    createNumericCell(dt, 7, dept.getTotalCost(), styles.deptTotalNumber);
                }
                rowIdx++;
            }
            Row g = sheet.createRow(rowIdx++);
            for (int i = 0; i < 5; i++) {
                createCell(g, i, i == 4 ? "Grand Total:" : "", styles.grandTotal);
            }
            createNumericCell(g, 5, inpatientDirectIssueTotalQty, styles.grandTotalNumber);
            createNumericCell(g, 6, inpatientDirectIssueTotalRetail, styles.grandTotalNumber);
            if (costing) {
                createNumericCell(g, 7, inpatientDirectIssueTotalCost, styles.grandTotalNumber);
            }

            int[] colWidths = {4500, 3500, 3500, 5500, 7000, 3000, 3500, 3500};
            for (int i = 0; i < cols; i++) {
                sheet.setColumnWidth(i, colWidths[i]);
            }

            FacesContext facesContext = FacesContext.getCurrentInstance();
            ExternalContext externalContext = facesContext.getExternalContext();
            externalContext.responseReset();
            externalContext.setResponseContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            String fileName = "Inpatient_Direct_Issue_" + new SimpleDateFormat("yyyyMMdd_HHmm").format(new Date()) + ".xlsx";
            externalContext.setResponseHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
            try (OutputStream out = externalContext.getResponseOutputStream()) {
                workbook.write(out);
                out.flush();
            }
            facesContext.responseComplete();
        } catch (IOException e) {
            JsfUtil.addErrorMessage("Error generating Excel: " + e.getMessage());
        } finally {
            if (workbook != null) {
                workbook.dispose();
            }
        }
    }

    public List<InpatientDirectIssueDepartmentDTO> getInpatientDirectIssueDepartments() {
        return inpatientDirectIssueDepartments;
    }

    public double getInpatientDirectIssueTotalQty() {
        return inpatientDirectIssueTotalQty;
    }

    public double getInpatientDirectIssueTotalRetail() {
        return inpatientDirectIssueTotalRetail;
    }

    public double getInpatientDirectIssueTotalCost() {
        return inpatientDirectIssueTotalCost;
    }

    private static class ExcelStyleBundle {

        CellStyle title;
        CellStyle infoBold;
        CellStyle info;
        CellStyle header;
        CellStyle deptHeader;
        CellStyle billHeader;
        CellStyle normal;
        CellStyle number;
        CellStyle bhtTotal;
        CellStyle bhtTotalNumber;
        CellStyle deptTotal;
        CellStyle deptTotalNumber;
        CellStyle grandTotal;
        CellStyle grandTotalNumber;
    }

    private ExcelStyleBundle createStyleBundle(SXSSFWorkbook wb) {
        ExcelStyleBundle s = new ExcelStyleBundle();
        DataFormat df = wb.createDataFormat();
        short numFmt = df.getFormat("#,##0.00");

        // Fonts
        Font titleFont = wb.createFont();
        titleFont.setBold(true);
        titleFont.setFontHeightInPoints((short) 14);

        Font boldFont = wb.createFont();
        boldFont.setBold(true);

        Font normalFont = wb.createFont();
        normalFont.setFontHeightInPoints((short) 10);

        Font grandFont = wb.createFont();
        grandFont.setBold(true);
        grandFont.setFontHeightInPoints((short) 12);

        // Title
        s.title = wb.createCellStyle();
        s.title.setFont(titleFont);

        // Info
        s.infoBold = wb.createCellStyle();
        s.infoBold.setFont(boldFont);

        s.info = wb.createCellStyle();
        s.info.setFont(normalFont);

        // Header
        s.header = createBorderedStyle(wb);
        s.header.setFont(boldFont);
        s.header.setAlignment(HorizontalAlignment.CENTER);
        s.header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        s.header.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        // Dept header
        s.deptHeader = createBorderedStyle(wb);
        s.deptHeader.setFont(boldFont);
        s.deptHeader.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        s.deptHeader.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        // Bill header
        s.billHeader = createBorderedStyle(wb);
        s.billHeader.setFillForegroundColor(IndexedColors.LEMON_CHIFFON.getIndex());
        s.billHeader.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        // Normal
        s.normal = createBorderedStyle(wb);

        // Number
        s.number = createBorderedStyle(wb);
        s.number.setAlignment(HorizontalAlignment.RIGHT);
        s.number.setDataFormat(numFmt);

        // BHT total
        s.bhtTotal = createBorderedStyle(wb);
        s.bhtTotal.setFont(boldFont);
        s.bhtTotal.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
        s.bhtTotal.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        s.bhtTotalNumber = createBorderedStyle(wb);
        s.bhtTotalNumber.setFont(boldFont);
        s.bhtTotalNumber.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
        s.bhtTotalNumber.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        s.bhtTotalNumber.setAlignment(HorizontalAlignment.RIGHT);
        s.bhtTotalNumber.setDataFormat(numFmt);

        // Dept total
        s.deptTotal = createBorderedStyle(wb);
        s.deptTotal.setFont(boldFont);
        s.deptTotal.setFillForegroundColor(IndexedColors.LIGHT_GREEN.getIndex());
        s.deptTotal.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        s.deptTotal.setBorderTop(BorderStyle.MEDIUM);
        s.deptTotal.setBorderBottom(BorderStyle.MEDIUM);

        s.deptTotalNumber = createBorderedStyle(wb);
        s.deptTotalNumber.setFont(boldFont);
        s.deptTotalNumber.setFillForegroundColor(IndexedColors.LIGHT_GREEN.getIndex());
        s.deptTotalNumber.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        s.deptTotalNumber.setBorderTop(BorderStyle.MEDIUM);
        s.deptTotalNumber.setBorderBottom(BorderStyle.MEDIUM);
        s.deptTotalNumber.setAlignment(HorizontalAlignment.RIGHT);
        s.deptTotalNumber.setDataFormat(numFmt);

        // Grand total
        s.grandTotal = createBorderedStyle(wb);
        s.grandTotal.setFont(grandFont);
        s.grandTotal.setBorderTop(BorderStyle.DOUBLE);
        s.grandTotal.setBorderBottom(BorderStyle.DOUBLE);

        s.grandTotalNumber = createBorderedStyle(wb);
        s.grandTotalNumber.setFont(grandFont);
        s.grandTotalNumber.setBorderTop(BorderStyle.DOUBLE);
        s.grandTotalNumber.setBorderBottom(BorderStyle.DOUBLE);
        s.grandTotalNumber.setAlignment(HorizontalAlignment.RIGHT);
        s.grandTotalNumber.setDataFormat(numFmt);

        return s;
    }

    private CellStyle createBorderedStyle(SXSSFWorkbook wb) {
        CellStyle style = wb.createCellStyle();
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        return style;
    }

    private void createCell(Row row, int col, String value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value != null ? value : "");
        cell.setCellStyle(style);
    }

    private void createNumericCell(Row row, int col, double value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private int writeInfoRow(SXSSFSheet sheet, int rowIdx, String label, String value, ExcelStyleBundle styles) {
        Row row = sheet.createRow(rowIdx);
        createCell(row, 0, label, styles.infoBold);
        createCell(row, 1, value, styles.info);
        return rowIdx + 1;
    }

    private String nullSafe(String value) {
        return value != null ? value : "";
    }

    public void downloadPharmacySaleReportPdf() {
        if (pharmacySaleDepartments == null || pharmacySaleDepartments.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        Document document = null;
        try {
            FacesContext facesContext = FacesContext.getCurrentInstance();
            ExternalContext externalContext = facesContext.getExternalContext();
            externalContext.responseReset();
            externalContext.setResponseContentType("application/pdf");
            String fileName = "Pharmacy_Sale_Report_" + new SimpleDateFormat("yyyyMMdd_HHmm").format(new Date()) + ".pdf";
            externalContext.setResponseHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

            OutputStream out = externalContext.getResponseOutputStream();
            document = new Document(PageSize.A3.rotate(), 20, 20, 30, 20);
            PdfWriter.getInstance(document, out);
            document.open();

            // Fonts
            com.lowagie.text.Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            com.lowagie.text.Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
            com.lowagie.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 7);
            com.lowagie.text.Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7);
            com.lowagie.text.Font deptFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            com.lowagie.text.Font grandFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);

            // Colors
            java.awt.Color headerBg = new java.awt.Color(200, 200, 200);
            java.awt.Color deptBg = new java.awt.Color(233, 236, 239);
            java.awt.Color billBg = new java.awt.Color(248, 249, 250);
            java.awt.Color bhtTotalBg = new java.awt.Color(255, 243, 205);
            java.awt.Color deptTotalBg = new java.awt.Color(212, 237, 218);

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");

            // Title
            Paragraph title = new Paragraph("Pharmacy Sale Report (OP/IP)", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(10);
            document.add(title);

            // Info table
            PdfPTable infoTable = new PdfPTable(2);
            infoTable.setWidthPercentage(50);
            infoTable.setHorizontalAlignment(Element.ALIGN_LEFT);
            infoTable.setWidths(new float[]{1f, 2f});
            infoTable.setSpacingAfter(10);

            addInfoRow(infoTable, "Institution:", institution != null ? institution.getName() : "All", boldFont, normalFont);
            addInfoRow(infoTable, "Site:", site != null ? site.getName() : "All", boldFont, normalFont);
            addInfoRow(infoTable, "Store/Dept:", department != null ? department.getName() : "All", boldFont, normalFont);
            addInfoRow(infoTable, "From Date:", fromDate != null ? sdf.format(fromDate) : "", boldFont, normalFont);
            addInfoRow(infoTable, "To Date:", toDate != null ? sdf.format(toDate) : "", boldFont, normalFont);
            document.add(infoTable);

            // Column headers & widths
            String[] headers = {
                "MRNO", "BHT No.", "Invoice No.", "Bill No.", "Date/Qty",
                "Item Rate", "Gross Value", "Gross Total",
                "Margin Value", "Margin Total",
                "Discount Value", "Discount Total",
                "Net Value", "Net Total"
            };
            float[] colWidths = {8f, 8f, 7f, 7f, 10f, 6f, 7f, 7f, 7f, 7f, 7f, 7f, 7f, 7f};

            for (PharmacySaleDepartmentDTO dept : pharmacySaleDepartments) {

                PdfPTable table = new PdfPTable(14);
                table.setWidthPercentage(100);
                table.setWidths(colWidths);
                table.setSpacingBefore(5);
                table.setSpacingAfter(5);
                table.setHeaderRows(2); // header + dept name repeat on page break

                // Header row
                for (String h : headers) {
                    PdfPCell cell = new PdfPCell(new Phrase(h, headerFont));
                    cell.setBackgroundColor(headerBg);
                    cell.setHorizontalAlignment(h.equals("MRNO") || h.equals("BHT No.") || h.equals("Invoice No.") || h.equals("Bill No.") ? Element.ALIGN_LEFT : Element.ALIGN_CENTER);
                    cell.setPadding(3);
                    table.addCell(cell);
                }

                // Department header row
                PdfPCell deptCell = new PdfPCell(new Phrase(nullSafe(dept.getDepartmentName()), deptFont));
                deptCell.setColspan(14);
                deptCell.setBackgroundColor(deptBg);
                deptCell.setPadding(4);
                table.addCell(deptCell);

                if (dept.getBhtBills() != null) {
                    for (PharmacySaleBhtBillDTO bht : dept.getBhtBills()) {

                        // Bill header row
                        addPdfTextCell(table, nullSafe(bht.getPatientPhn()), normalFont, billBg, Element.ALIGN_LEFT);
                        addPdfTextCell(table, nullSafe(bht.getBhtNumber()), normalFont, billBg, Element.ALIGN_LEFT);
                        addPdfTextCell(table, nullSafe(bht.getDeptId()), normalFont, billBg, Element.ALIGN_LEFT);
                        addPdfTextCell(table, nullSafe(bht.getInsId()), normalFont, billBg, Element.ALIGN_LEFT);
                        addPdfTextCell(table, bht.getBillDate() != null ? sdf.format(bht.getBillDate()) : "", normalFont, billBg, Element.ALIGN_LEFT);
                        for (int i = 5; i < 14; i++) {
                            addPdfTextCell(table, "", normalFont, billBg, Element.ALIGN_LEFT);
                        }

                        // Item rows
                        if (bht.getItems() != null) {
                            for (PharmacySaleItemDTO item : bht.getItems()) {
                                PdfPCell nameCell = new PdfPCell(new Phrase("  " + nullSafe(item.getItemName()), normalFont));
                                nameCell.setColspan(4);
                                nameCell.setPadding(2);
                                table.addCell(nameCell);

                                addPdfNumberCell(table, item.getQty(), normalFont, null);
                                addPdfNumberCell(table, item.getRetailRate(), normalFont, null);
                                addPdfNumberCell(table, item.getGrossValue(), normalFont, null);
                                addPdfTextCell(table, "", normalFont, null, Element.ALIGN_RIGHT);
                                addPdfNumberCell(table, item.getMarginValue(), normalFont, null);
                                addPdfTextCell(table, "", normalFont, null, Element.ALIGN_RIGHT);
                                addPdfNumberCell(table, item.getDiscount(), normalFont, null);
                                addPdfTextCell(table, "", normalFont, null, Element.ALIGN_RIGHT);
                                addPdfNumberCell(table, item.getNetValue(), normalFont, null);
                                addPdfTextCell(table, "", normalFont, null, Element.ALIGN_RIGHT);
                            }
                        }

                        // BHT subtotal
                        PdfPCell bhtLabel = new PdfPCell(new Phrase("BHT Total:", boldFont));
                        bhtLabel.setColspan(5);
                        bhtLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
                        bhtLabel.setBackgroundColor(bhtTotalBg);
                        bhtLabel.setPadding(3);
                        table.addCell(bhtLabel);

                        addPdfTextCell(table, "", boldFont, bhtTotalBg, Element.ALIGN_RIGHT);
                        addPdfTextCell(table, "", boldFont, bhtTotalBg, Element.ALIGN_RIGHT);
                        addPdfNumberCell(table, bht.getTotalGrossValue(), boldFont, bhtTotalBg);
                        addPdfTextCell(table, "", boldFont, bhtTotalBg, Element.ALIGN_RIGHT);
                        addPdfNumberCell(table, bht.getTotalMarginValue(), boldFont, bhtTotalBg);
                        addPdfTextCell(table, "", boldFont, bhtTotalBg, Element.ALIGN_RIGHT);
                        addPdfNumberCell(table, bht.getTotalDiscount(), boldFont, bhtTotalBg);
                        addPdfTextCell(table, "", boldFont, bhtTotalBg, Element.ALIGN_RIGHT);
                        addPdfNumberCell(table, bht.getTotalNetValue(), boldFont, bhtTotalBg);
                    }
                }

                // Department subtotal
                PdfPCell deptTotalLabel = new PdfPCell(new Phrase(nullSafe(dept.getDepartmentName()) + " Total:", boldFont));
                deptTotalLabel.setColspan(5);
                deptTotalLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
                deptTotalLabel.setBackgroundColor(deptTotalBg);
                deptTotalLabel.setPadding(3);
                deptTotalLabel.setBorderWidthTop(2);
                table.addCell(deptTotalLabel);

                addPdfTextCell(table, "", boldFont, deptTotalBg, Element.ALIGN_RIGHT);
                addPdfTextCell(table, "", boldFont, deptTotalBg, Element.ALIGN_RIGHT);
                addPdfNumberCellBordered(table, dept.getTotalGrossValue(), boldFont, deptTotalBg);
                addPdfTextCell(table, "", boldFont, deptTotalBg, Element.ALIGN_RIGHT);
                addPdfNumberCellBordered(table, dept.getTotalMarginValue(), boldFont, deptTotalBg);
                addPdfTextCell(table, "", boldFont, deptTotalBg, Element.ALIGN_RIGHT);
                addPdfNumberCellBordered(table, dept.getTotalDiscount(), boldFont, deptTotalBg);
                addPdfTextCell(table, "", boldFont, deptTotalBg, Element.ALIGN_RIGHT);
                addPdfNumberCellBordered(table, dept.getTotalNetValue(), boldFont, deptTotalBg);

                document.add(table);
            }

            // Grand total table
            PdfPTable grandTable = new PdfPTable(14);
            grandTable.setWidthPercentage(100);
            grandTable.setWidths(colWidths);
            grandTable.setSpacingBefore(10);

            PdfPCell grandLabel = new PdfPCell(new Phrase("Grand Total:", grandFont));
            grandLabel.setColspan(5);
            grandLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
            grandLabel.setPadding(5);
            grandLabel.setBorderWidthTop(2);
            grandLabel.setBorderWidthBottom(2);
            grandTable.addCell(grandLabel);

            addPdfTextCell(grandTable, "", grandFont, null, Element.ALIGN_RIGHT);
            addPdfTextCell(grandTable, "", grandFont, null, Element.ALIGN_RIGHT);
            addPdfNumberCellBordered(grandTable, grossFeeTotal, grandFont, null);
            addPdfTextCell(grandTable, "", grandFont, null, Element.ALIGN_RIGHT);
            addPdfTextCell(grandTable, "", grandFont, null, Element.ALIGN_RIGHT);
            addPdfTextCell(grandTable, "", grandFont, null, Element.ALIGN_RIGHT);
            addPdfNumberCellBordered(grandTable, discountTotal, grandFont, null);
            addPdfTextCell(grandTable, "", grandFont, null, Element.ALIGN_RIGHT);
            addPdfNumberCellBordered(grandTable, netTotal, grandFont, null);

            document.add(grandTable);

            document.close();
            facesContext.responseComplete();

        } catch (DocumentException | IOException e) {
            JsfUtil.addErrorMessage("Error generating PDF: " + e.getMessage());
            if (document != null && document.isOpen()) {
                document.close();
            }
        }
    }

    private void addInfoRow(PdfPTable table, String label, String value,
            com.lowagie.text.Font labelFont, com.lowagie.text.Font valueFont) {
        PdfPCell labelCell = new PdfPCell(new Phrase(label, labelFont));
        labelCell.setBorder(0);
        labelCell.setPadding(2);
        table.addCell(labelCell);

        PdfPCell valueCell = new PdfPCell(new Phrase(value != null ? value : "", valueFont));
        valueCell.setBorder(0);
        valueCell.setPadding(2);
        table.addCell(valueCell);
    }

    private void addPdfTextCell(PdfPTable table, String text, com.lowagie.text.Font font,
            java.awt.Color bgColor, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", font));
        cell.setHorizontalAlignment(alignment);
        cell.setPadding(2);
        if (bgColor != null) {
            cell.setBackgroundColor(bgColor);
        }
        table.addCell(cell);
    }

    private void addPdfNumberCell(PdfPTable table, double value, com.lowagie.text.Font font,
            java.awt.Color bgColor) {
        PdfPCell cell = new PdfPCell(new Phrase(String.format("%,.2f", value), font));
        cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        cell.setPadding(2);
        if (bgColor != null) {
            cell.setBackgroundColor(bgColor);
        }
        table.addCell(cell);
    }

    private void addPdfNumberCell(PdfPTable table, Double value, com.lowagie.text.Font font,
            java.awt.Color bgColor) {
        addPdfNumberCell(table, value != null ? value : 0.0, font, bgColor);
    }

    private void addPdfNumberCellBordered(PdfPTable table, Double value, com.lowagie.text.Font font,
            java.awt.Color bgColor) {
        PdfPCell cell = new PdfPCell(new Phrase(String.format("%,.2f", value != null ? value : 0.0), font));
        cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        cell.setPadding(3);
        cell.setBorderWidthTop(2);
        cell.setBorderWidthBottom(2);
        if (bgColor != null) {
            cell.setBackgroundColor(bgColor);
        }
        table.addCell(cell);
    }

    private int insertMetaDataAtTop(Workbook workbook, Sheet sheet, String title, Map<String, Object> filters) {
        int metaRowCount = 1 + (filters != null ? filters.size() : 0) + 1; // title + filters + blank spacer

        // Shift all existing rows down to make room
        sheet.shiftRows(0, Math.max(sheet.getLastRowNum(), 0), metaRowCount);

        int rowIndex = 0;

        // --- Title Row ---
        CellStyle titleStyle = workbook.createCellStyle();
        Font titleFont = workbook.createFont();
        titleFont.setBold(true);
        titleFont.setFontHeightInPoints((short) 14);
        titleStyle.setFont(titleFont);

        Row titleRow = sheet.createRow(rowIndex++);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue(title);
        titleCell.setCellStyle(titleStyle);

        // --- Filter Summary Rows ---
        if (filters != null && !filters.isEmpty()) {
            CellStyle labelStyle = workbook.createCellStyle();
            Font labelFont = workbook.createFont();
            labelFont.setBold(true);
            labelStyle.setFont(labelFont);

            for (Map.Entry<String, Object> entry : filters.entrySet()) {
                Row filterRow = sheet.createRow(rowIndex++);

                Cell labelCell = filterRow.createCell(0);
                labelCell.setCellValue(entry.getKey() + ":");
                labelCell.setCellStyle(labelStyle);

                Cell valueCell = filterRow.createCell(1);
                valueCell.setCellValue(entry.getValue() != null ? entry.getValue().toString() : "");
            }
        }

        // --- Blank Spacer Row ---
        sheet.createRow(rowIndex++);

        return rowIndex;
    }

    public void downloadLabTestCount() {
        if (reportList == null || reportList.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        Workbook workbook = exportToExcel(reportList, "Test Count Report");

        Map<String, Object> filters = getFiltersForTestCountReport();

        Sheet sheet = workbook.getSheetAt(0);
        insertMetaDataAtTop(workbook, sheet, "Lab Test Count Report", filters);

        FacesContext fc = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) fc.getExternalContext().getResponse();
        response.reset();

        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/vnd.ms-excel");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Test_count_report_" + dates + ".xlsx");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Test_count_report.xlsx");
        }

        try (ServletOutputStream outputStream = response.getOutputStream()) {
            workbook.write(outputStream);
            fc.responseComplete();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void downloadPharmacySaleItemCount() {
        Workbook workbook = exportToExcel(reportList, "Sale Item Count");
        FacesContext fc = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) fc.getExternalContext().getResponse();
        response.reset();
        response.setContentType("application/vnd.ms-excel");
        response.setHeader("Content-Disposition", "attachment; filename=Sale_Item_Count.xlsx");

        try (ServletOutputStream outputStream = response.getOutputStream()) {
            workbook.write(outputStream);
            fc.responseComplete();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void downloadOpdServiceCount() {
        Workbook workbook = exportToExcel(reportList, "Opd Service Count");
        FacesContext fc = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) fc.getExternalContext().getResponse();
        response.reset();
        response.setContentType("application/vnd.ms-excel");
        response.setHeader("Content-Disposition", "attachment; filename=service_count.xlsx");

        try (ServletOutputStream outputStream = response.getOutputStream()) {
            workbook.write(outputStream);
            fc.responseComplete();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public Workbook exportToExcel(List<CategoryCount> reportList, String reportName) {
        Workbook workbook = new XSSFWorkbook();
        Sheet sheet = workbook.createSheet(reportName);
        int rowCount = 0;
        int cateColNo = 0;
        int itemColNo = 1;
        int catCountColNo = 2;
        int itemCountColNo = 3;
        Long grandTotal = 0l;

        Row reportHeaderRow = sheet.createRow(rowCount++);
        Cell headerRowCatCell = reportHeaderRow.createCell(cateColNo);
        headerRowCatCell.setCellValue("Category");
        Cell headerRowItemCell = reportHeaderRow.createCell(itemColNo);
        headerRowItemCell.setCellValue("Item");
        Cell headerRowCatCountCell = reportHeaderRow.createCell(catCountColNo);
        headerRowCatCountCell.setCellValue("Category Count");
        Cell headerRowItemCountCell = reportHeaderRow.createCell(itemCountColNo);
        headerRowItemCountCell.setCellValue("Item Count");

        for (CategoryCount catCount : reportList) {
            Row headerRow = sheet.createRow(rowCount++);
            Cell headerCell1 = headerRow.createCell(cateColNo);
            headerCell1.setCellValue(catCount.getCategory());
            Cell headerCell2 = headerRow.createCell(catCountColNo);
            headerCell2.setCellValue(catCount.getTotal());
            grandTotal += catCount.getTotal();

            for (ItemCount itemCount : catCount.getItems()) {
                Row itemRow = sheet.createRow(rowCount++);
                Cell cell1 = itemRow.createCell(itemColNo);
                cell1.setCellValue(itemCount.getTestName());
                Cell cell2 = itemRow.createCell(itemCountColNo);
                cell2.setCellValue(itemCount.getTestCount());
            }
        }

        Row reportFooterRow = sheet.createRow(rowCount++);
        Cell reportFooterCellTotal = reportFooterRow.createCell(cateColNo);
        reportFooterCellTotal.setCellValue("Grand Total");
        Cell reportFooterRowItemCell = reportFooterRow.createCell(itemCountColNo);
        reportFooterRowItemCell.setCellValue(grandTotal);

        return workbook;
    }

    public String navigateToAssetRegister() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }

        return "/reports/assets/asset_register?faces-redirect=true";
    }

    public String navigateToLabReportsTestCount() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/test_count?faces-redirect=true";
    }

    public String navigateToLabPeakHourStatistics() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/peak_hour_statistics?faces-redirect=true";
    }

    public String navigateToLabInvetigationWiseReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/investigation_wise_report?faces-redirect=true";
    }

    public String navigateToExternalLaboratoryWorkloadReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/external_laboratory_workload?faces-redirect=true";
    }

    public String navigateToLaboratoryWorkloadReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/laboratory_workload?faces-redirect=true";
    }

    public String navigateToSampleCarrierReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/sample_carrier?faces-redirect=true";
    }

    public String navigateToInvestigationMonthEndSummery() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/investigation_month_end_summery?faces-redirect=true";

    }

    public String navigateToInvestigationMonthEndDetails() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/investigation_month_end_detailed?faces-redirect=true";

    }

    public String navigateToLabOrganismAntibioticSensitivityReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/organism_antibiotic_sensitivity?faces-redirect=true";
    }

    public String navigateToLabRegisterReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/lab_register?faces-redirect=true";
    }

    public String navigateToTurnAroundTimeDetails() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/turn_around_time_details?faces-redirect=true";
    }

    public String navigateToTestWiseCountReports() {
        return "/reports/lab/test_wise_count_report?faces-redirect=true";
    }

    public String navigateToAnnualTestStatistics() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/annual_test_statistics?faces-redirect=true";
    }

    public String navigateToPoStatusReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }

        return "/reports/assets/po_status_report?faces-redirect=true";
    }

    public String navigateToEmployeeAssetIssue() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/assets/employee_asset_issue?faces-redirect=true";
    }

    public String navigateToFixedAssetIssue() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/assets/fixed_asset_issue?faces-redirect=true";
    }

    public String navigateToAssetWarentyExpireReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/assets/asset_warranty_expire_report?faces-redirect=true";
    }

    public String navigateToAssetGrnReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/assets/asset_grn_report?faces-redirect=true";
    }

    public String navigateToAssetTransferReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/assets/assest_transfer_report?faces-redirect=true";

    }

    public String navigateToAssetAmcExpiryReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/assets/assest_amc_expiry_report?faces-redirect=true";

    }

    public String navigateToAssetAmcReport() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/assets/amc_report?faces-redirect=true";

    }

    public String navigateToTurnAroundTimeHourly() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/turn_around_time_hourly?faces-redirect=true";

    }

    public String navigateToCollectionCenterStatement() {
        if (institutionController.getItems() == null) {
            institutionController.fillItems();
        }
        return "/reports/lab/collection_center_statement?faces-redirect=true";

    }

    public String navigateToManagementAdmissionCountReport() {
        reportType = "Summary";
        return "/reports/managementReports/referring_doctor_wise_revenue?faces-redirect=true";
    }

    public String navigateToReferringDoctorWiseRevenueDto() {
        reportType = "Summary";
        referringDoctorRevenueDetailDtos = null;
        referringDoctorRevenueSummaryDtos = null;
        return "/reports/managementReports/referring_doctor_wise_revenue_dto?faces-redirect=true";
    }

    public String navigateToOtRoomWiseSergeryCount() {

        return "/reports/managementReports/ot_room_wise_surgery_count?faces-redirect=true";
    }

    public String navigateToRoomOccupancyReport() {
        return "/reports/managementReports/room_occupancy_report?faces-redirect=true";

    }

    public String navigateToSugeryStatus() {
        return "/reports/managementReports/surgery_status";

    }

    public String navigateToReferringDoctorWiseRevenue() {

        return "/reports/managementReports/re?faces-redirect=true";
    }

    public String navigateToSurgeryWiseCount() {

        return "/reports/managementReports/surgery_wise_count?faces-redirect=true";
    }

    public String navigateToSurgeryCountDoctorWise() {

        return "/reports/managementReports/surgery_count_doctor_wise?faces-redirect=true";
    }

    public String navigateToSurgeryCountTypeWise() {

        return "/reports/managementReports/surgery_count_type?faces-redirect=true";
    }

    public String navigateToAdmissionCountConsultationWise() {
        inwardReportController.clearAdmissionCountConsultantWiseReport();
        return "/reports/managementReports/admission_count_consultant_wise?faces-redirect=true";
    }

    public String navigateToAdmissionCountPaymentTypeWise() {

        return "/reports/managementReports/admission_count_payment_type_wise?faces-redirect=true";
    }

    public String navigateToManagementHospitalCensusReport() {

        return "/reports/managementReports/hospital_census?faces-redirect=true";
    }

    public String navigateToROOMOCCUPANCY() {

        return "/reports/managementReports/ROOM_OCCUPANCY?faces-redirect=true";
    }

    public String navigateToOpdWeeklyReport() {

        return "/reports/managementReports/opd_weekly?faces-redirect=true";
    }

    public String navigateToSpecialityDoctorWiseIncome() {

        return "/reports/managementReports/specility_doctor_wise_income_report?faces-redirect=true";
    }

    public String navigateToSpecialityWiseDemograhicData() {

        return "/reports/statisticsReports/speciality_wise_demographic_data?faces-redirect=true";
    }

    public String navigateToLeaveReport() {

        return "/reports/HRReports/leave_report?faces-redirect=true";
    }

    public String navigateToLeaveReportSummery() {

        return "/reports/HRReports/leave_report_summery?faces-redirect=true";
    }

    public String navigateToLateLeaveDetails() {

        return "/reports/HRReports/late_leave_details?faces-redirect=true";
    }

    public String navigateToLeaveSummeryReport() {

        return "/reports/HRReports/leave_summery_report?faces-redirect=true";
    }

    public String navigateToDepartmentReports() {

        return "/reports/HRReports/department_report?faces-redirect=true";
    }

    public String navigateToEmployeeDetails() {

        return "/reports/HRReports/employee_details?faces-redirect=true";
    }

    public String navigateToEmployeeToRetired() {

        return "/reports/HRReports/employee_to_retired?faces-redirect=true";
    }

    public String navigateToStaffShiftReport() {

        return "/reports/HRReports/staff_shift_report?faces-redirect=true";
    }

    public String navigateToRosterTimeAndVerifyTime() {

        return "/reports/HRReports/rosterTabel_verify_time?faces-redirect=true";
    }

    public String navigateToEmployeeEndofProbation() {

        return "/reports/HRReports/employee_end_of_probation?faces-redirect=true";
    }

    public String navigateToAttendanceReport() {

        return "/reports/HRReports/attendance_report?faces-redirect=true";
    }

    public String navigateToLateInAndEarlyOut() {

        return "/reports/HRReports/late_in_and_early_out?faces-redirect=true";
    }

    public String navigateToStaffShiftDetailsByStaff() {

        return "/reports/HRReports/staff_shift_details_by_staff?faces-redirect=true";
    }

    public String navigateToVerifiedReport() {

        return "/reports/HRReports/verified_report?faces-redirect=true";
    }

    public String navigateToHeadCountReport() {

        return "/reports/HRReports/head_count?faces-redirect=true";
    }

    public String navigateToFingerPrintRecordByLogged() {

        return "/reports/HRReports/fingerprint_record_by_logged?faces-redirect=true";
    }

    public String navigateToFingerPrintRecordByVerified() {

        return "/reports/HRReports/fingerprint_record_by_verified?faces-redirect=true";
    }

    public String navigateToFingerPrintRecordNoShiftSettled() {

        return "/reports/HRReports/fingerprint_record_no_shift_settled?faces-redirect=true";
    }

    public String navigateToEmployeeWorkedDayReport() {

        return "/reports/HRReports/employee_worked_day_report?faces-redirect=true";
    }

    public String navigateToEmployeeWorkedDayReportSalaryCycle() {

        return "/reports/HRReports/employee_worked_day_report_salary_cycle?faces-redirect=true";
    }

    public String navigateToMonthendEmployeeWorkingTimeAndOvertime() {

        return "/reports/HRReports/monthend_employee_working_Time_and_overtime?faces-redirect=true";
    }

    public String navigateToMonthEndEmployeeNoPayReportByMinutes() {

        return "/reports/HRReports/month_end_employee_nopay_report_by_minutes?faces-redirect=true";
    }

    public String navigateToMonthEndEmployeeSummery() {

        return "/reports/HRReports/month_end_employee_summery?faces-redirect=true";
    }

    public String navigateToFingerAnalysisReportBySalaryCycle() {

        return "/reports/HRReports/finger_analysis_report_by_salary_cycle?faces-redirect=true";
    }

    public String navigateToFingerPrintApprove() {

        return "/reports/HRReports/fingerprint_approve?faces-redirect=true";
    }

    public String navigateToStaffPayrollAccountant() {
        return "/reports/salary_reports/staff_payroll_accountant?faces-redirect=true?faces-redirect=true";
    }

    public String navigateToNopayandSalaryAllowanceReport() {
        return "/reports/salary_reports/nopay_and_salary_allowance_report?faces-redirect=true";
    }

    public String navigateToStaffSalaryBankWise() {
        return "/reports/salary_reports/staff_salary_bank_wise?faces-redirect=true";
    }

    public String navigateToEPF() {
        return "/reports/salary_reports/EPF?faces-redirect=true";
    }

    public String navigateToETF() {
        return "/reports/salary_reports/ETF?faces-redirect=true";
    }

    public String navigateToLeaveForm() {

        return "/reports/HRReports/leave_form?faces-redirect=true";
    }

    public String navigateToAdditionalFormReportVerification() {

        return "/reports/HRReports/additional_form_report_veification?faces-redirect=true";
    }

    public String navigateToOnlineFormStatus() {

        return "/reports/HRReports/online_form_status?faces-redirect=true";
    }

    public String navigateToPatientJourney() {

        return "/reports/stastistic_reports/patient_journey?faces-redirect=true";
    }

    public String navigateToAdmissionDischargeReport() {

        return "/reports/inpatientReports/admission_discharge_report?faces-redirect=true";
    }

    public String navigateToGoodInTransit() {

        return "/reports/inventoryReports/good_in_transit?faces-redirect=true";
    }

    public String navigateToGrnReport() {

        return "/reports/inventoryReports/grn_report?faces-redirect=true";
    }

    public String navigateToGrnReturnVarianceReport() {

        return "/reports/inventoryReports/grn_return_variance_report?faces-redirect=true";
    }

    public String navigateToGrnSummaryReport() {
        return "/reports/inventoryReports/grn_summary_report?faces-redirect=true";
    }

    public String navigateToSlowFastNoneMovement() {

        return "/reports/inventoryReports/slow_fast_none_movement?faces-redirect=true";
    }

    public String navigateToGrn() {

        return "/reports/inventoryReports/grn?faces-redirect=true";
    }

    public String navigateToBeforeStockTaking() {

        return "/reports/inventoryReports/before_stock_taking?faces-redirect=true";
    }

    public String navigateToAfterStockTaking() {

        return "/reports/inventoryReports/after_stock_taking?faces-redirect=true";
    }

    public String navigateToStockLedger() {

        return "/reports/inventoryReports/stock_ledger?faces-redirect=true";
    }

    public String navigateToStockLedgerDto() {
        return "/reports/inventoryReports/stock_ledger_dto?faces-redirect=true";
    }

    public String navigateToExpiryItem() {
        pharmacyReportController.initExpiryReportDefaults();
        return "/reports/inventoryReports/expiry_item?faces-redirect=true";
    }

    public String navigateToIpUnsettledInvoices() {

        return "/reports/inpatientReports/ip_unsettled_invoices?faces-redirect=true";
    }

    public String navigateToRoomChange() {

        return "/reports/inpatientReports/room_change?faces-redirect=true";
    }

    @Deprecated
    public String navigateToconsumption() {
        return "/reports/inventoryReports/consumption?faces-redirect=true";
    }

    public String navigateToConsumptionDto() {
        return "/reports/inventoryReports/consumption_dto?faces-redirect=true";
    }

    public String navigateToCostOfGoodSoldReports() {
        pharmacyReportController.setBillItems(new ArrayList<>());
        pharmacyReportController.setNetTotal(0.0);
        pharmacyReportController.setStockConsumptionItemDtos(new ArrayList<>());
        pharmacyReportController.setDtoStockConsumptionPurchaseTotal(0.0);
        pharmacyReportController.setDtoStockConsumptionCostTotal(0.0);
        pharmacyReportController.setDtoStockConsumptionRetailTotal(0.0);

        if (reportTemplateFileIndexName == null) {
            return "";
        }

        switch (reportTemplateFileIndexName) {
            case "Stock Correction":
                return "/reports/inventoryReports/stock_correction?faces-redirect=true";
            case "GRN Cash":
                return "/reports/inventoryReports/grn_cash?faces-redirect=true";
            case "GRN Credit":
                return "/reports/inventoryReports/grn_credit?faces-redirect=true";
            case "Drug Return IP":
                return "/reports/inventoryReports/ip_drug_return?faces-redirect=true";
            case "Drug Return Op":
                return "/reports/inventoryReports/op_drug_return_dto?faces-redirect=true";
            case "Stock Consumption":
                return "/reports/inventoryReports/stock_consumption_dto?faces-redirect=true";
            case "Purchase Return":
                return "/reports/inventoryReports/purchase_return?faces-redirect=true";
            case "Stock Adjustment Receive":
                return "/reports/inventoryReports/stock_adjustment_receive?faces-redirect=true";
            case "Stock Adjustment Issue":
                return "/reports/inventoryReports/stock_adjustment_issue?faces-redirect=true";
            case "Transfer Issue":
                return "/reports/inventoryReports/transfer_issue?faces-redirect=true";
            case "Transfer Receive":
                return "/reports/inventoryReports/transfer_receive?faces-redirect=true";
            case "Sale Credit":
                return "/reports/inventoryReports/opd_credit?faces-redirect=true";
            case "BHT Issue":
                return "/reports/inventoryReports/bht_issue?faces-redirect=true";
            case "Sale ":
                return "/reports/inventoryReports/opd_sale?faces-redirect=true";
            case "Add to Stock Bills":
                return "/reports/inventoryReports/add_to_stock_bills?faces-redirect=true";
            case "Closing Stock":
            case "Opening Stock":
                return "/reports/inventoryReports/closing_stock_report?faces-redirect=true";
            case "Variance":
            case "Calculated Closing Stock Value":
                JsfUtil.addErrorMessage("No Given Report Template");
                return null;

            default:
                return "";
        }
    }

    public String navigateToClosingStockReport() {
        pharmacyReportController.setReportType("itemWise");
        reportTemplateFileIndexName = "Closing Stock Report";
        return "/reports/inventoryReports/closing_stock_report?faces-redirect=true";
    }

    public String navigateToBatchWiseStockReport() {
        pharmacyReportController.setReportType("batchWise");
        reportTemplateFileIndexName = "Batch Wise Stock Report";
        return "/reports/inventoryReports/closing_stock_report?faces-redirect=true";
    }

    public String navigateToAdmissionCategoryWiseAdmission() {

        return "/reports/inpatientReports/admission_category_wise_admission?faces-redirect=true";
    }

    public String navigateToAdmissionReport() {
        return "/reports/inpatientReports/ip_admission_report?faces-redirect=true";
    }

    public String navigateToIpServiceReport() {
        return "/reports/inpatientReports/ip_service_report?faces-redirect=true";
    }

    public String navigateToHospitalCensusReport() {
        return "/reports/inpatientReports/hospital_census_report?faces-redirect=true";
    }

    public String navigateToIncomeBillCountReport() {
        reportViewTypes = new ArrayList<>();
        reportViewTypes.add(ReportViewType.BY_BILL);
        reportViewTypes.add(ReportViewType.BY_BILL_ITEM);
        reportViewType = ReportViewType.BY_BILL_ITEM;
        return "/analytics/summaries/income_bill_counts?faces-redirect=true";
    }

    public String navigateToInpatientDirectIssueReport() {
        inpatientDirectIssueDepartments = null;
        inpatientDirectIssueTotalQty = 0.0;
        inpatientDirectIssueTotalRetail = 0.0;
        inpatientDirectIssueTotalCost = 0.0;
        item = null;
        patientEncounterDtoForBhtNo = null;
        return "/reports/inventoryReports/inpatient_direct_issue_report?faces-redirect=true";
    }

    public String navigateToStockTransferReport() {

        return "/reports/inventoryReports/stock_transfer_report?faces-redirect=true";
    }

    public String navigateToCostOfGoodsSold() {

        return "/reports/inventoryReports/cost_of_goods_sold?faces-redirect=true";
    }

    public String navigateToDiscount() {

        return "/reports/financialReports/discount?faces-redirect=true";
    }

    public String navigateToExcessSearchCreditCompany() {

        return "/reports/financialReports/credit_company_inward_excess?faces-redirect=true";
    }

    public String navigateToExcessAgeCreditCompany() {

        return "/reports/financialReports/credit_company_inward_excess_age?faces-redirect=true";
    }

    public String navigateToExcessSearch() {

        return "/reports/financialReports/cash_inward_excess?faces-redirect=true";
    }

    public String navigateToExcessAge() {

        return "/reports/financialReports/cash_inward_excess_age?faces-redirect=true";
    }

//    public String navigateToOutsideBillServiceReport(){
//    
//        return "/reports/financialReports/outside_bill_service_report?faces-redirect=true";
//    }
    public String navigateToOutsidePayment() {

        return "/reports/financialReports/outside_payment?faces-redirect=true";
    }

    public Department getFromDepartment() {
        return fromDepartment;
    }

    public void setFromDepartment(Department fromDepartment) {
        this.fromDepartment = fromDepartment;
    }

    public Department getToDepartment() {
        return toDepartment;
    }

    public void setToDepartment(Department toDepartment) {
        this.toDepartment = toDepartment;
    }

    public InstitutionController getInstitutionController() {
        return institutionController;
    }

    public void setInstitutionController(InstitutionController institutionController) {
        this.institutionController = institutionController;
    }

    public Institution getFromInstitution() {
        return fromInstitution;
    }

    public void setFromInstitution(Institution fromInstitution) {
        this.fromInstitution = fromInstitution;
    }

    public Institution getToInstitution() {
        return toInstitution;
    }

    public void setToInstitution(Institution toInstitution) {
        this.toInstitution = toInstitution;
    }

    public Machine getMachine() {
        return machine;
    }

    public void setMachine(Machine machine) {
        this.machine = machine;
    }

    public int getReportIndex() {
        return reportIndex;
    }

    public void setReportIndex(int reportIndex) {
        this.reportIndex = reportIndex;
    }

    @Override
    public Institution getInstitution() {
        return institution;
    }

    @Override
    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    @Override
    public Department getDepartment() {
        return department;
    }

    @Override
    public void setDepartment(Department department) {
        this.department = department;
    }

    public boolean hasFromDate() {
        return fromDate != null;
    }

    public boolean hasToDate() {
        return toDate != null;
    }

    @Override
    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay(new Date());
        }
        return fromDate;
    }

    @Override
    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    @Override
    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay(new Date());
        }
        return toDate;
    }

    @Override
    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public Item getItem() {
        return item;
    }

    public void setItem(Item item) {
        this.item = item;
    }

    public List<Bill> getBills() {
        return bills;
    }

    public void setBills(List<Bill> bills) {
        this.bills = bills;
    }

    public List<ItemCount> getReportLabTestCounts() {
        return reportLabTestCounts;
    }

    public void setReportLabTestCounts(List<ItemCount> reportLabTestCounts) {
        this.reportLabTestCounts = reportLabTestCounts;
    }

    public List<CategoryCount> getReportList() {
        return reportList;
    }

    public void setReportList(List<CategoryCount> reportList) {
        this.reportList = reportList;
    }

    public List<PatientJourneyRow> getPatientJourneyRows() {
        return patientJourneyRows;
    }

    public void setPatientJourneyRows(List<PatientJourneyRow> patientJourneyRows) {
        this.patientJourneyRows = patientJourneyRows;
    }

    public String getProcessBy() {
        return processBy;
    }

    public void setProcessBy(String processBy) {
        this.processBy = processBy;
    }

    public double getInvestigationResult() {
        return investigationResult;
    }

    public void setInvestigationResult(double investigationResult) {
        this.investigationResult = investigationResult;
    }

    public String getVisitType() {
        return visitType;
    }

    public Sex[] getSex() {
        return Sex.values();
    }

    public void setVisitType(String visitType) {
        this.visitType = visitType;
    }

    public Patient getPatient() {
        return patient;
    }

    public void setPatient(Patient patient) {
        this.patient = patient;
    }

    public String getDiagnosis() {
        return diagnosis;
    }

    public void setDiagnosis(String diagnosis) {
        this.diagnosis = diagnosis;
    }

    public Investigation getInvestigation() {
        return investigation;
    }

    public void setInvestigation(Investigation investigation) {
        this.investigation = investigation;
    }

    public String getPriorityType() {
        return priorityType;
    }

    public void setPriorityType(String priorityType) {
        this.priorityType = priorityType;
    }

    public String getPatientMrn() {
        return patientMrn;
    }

    public void setPatientMrn(String patientMrn) {
        this.patientMrn = patientMrn;
    }

    public String getTotalAverage() {
        return totalAverage;
    }

    public void setTotalAverage(String totalAverage) {
        this.totalAverage = totalAverage;
    }

    public String getVisit() {
        return visit;
    }

    public void setVisit(String visit) {
        this.visit = visit;
    }

    public Date getFinancialYear() {
        return financialYear;
    }

    public void setFinancialYear(Date financialYear) {
        this.financialYear = financialYear;
    }

    public Speciality getCurrentSpeciality() {
        return currentSpeciality;
    }

    public void setCurrentSpeciality(Speciality currentSpeciality) {
        this.currentSpeciality = currentSpeciality;
    }

    public Date getWarrentyStartDate() {
        if (warrentyStartDate == null) {
            warrentyStartDate = CommonFunctions.getEndOfDay();
        }
        return warrentyStartDate;
    }

    public void setWarrentyStartDate(Date warrentyStartDate) {
        this.warrentyStartDate = warrentyStartDate;
    }

    public Date getWarrentyEndDate() {
        if (warrentyEndDate == null) {
            warrentyEndDate = CommonFunctions.getEndOfMonth(toDate);
        }

        return warrentyEndDate;
    }

    public void setWarrentyEndDate(Date warrentyEndDate) {
        this.warrentyEndDate = warrentyEndDate;
    }

    public Date getAmcStartDate() {
        if (amcStartDate == null) {
            amcStartDate = CommonFunctions.getEndOfDay();
        }
        return amcStartDate;
    }

    public void setAmcStartDate(Date amcStartDate) {
        this.amcStartDate = amcStartDate;
    }

    public Date getAmcEndDate() {
        if (amcEndDate == null) {
            amcEndDate = CommonFunctions.getEndOfMonth(toDate);
        }

        return amcEndDate;
    }

    public void setAmcEndDate(Date amcEndDate) {
        this.amcEndDate = amcEndDate;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public Service getService() {
        return service;
    }

    public void setService(Service service) {
        this.service = service;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public void setInvoiceNumber(String invoiceNumber) {
        this.invoiceNumber = invoiceNumber;
    }

    public List<BillItem> getBillItems() {
        return billItems;
    }

    public void setBillItems(List<BillItem> billItems) {
        this.billItems = billItems;
    }

    public Institution getCollectingCentre() {
        return collectingCentre;
    }

    public void setCollectingCentre(Institution collectingCentre) {
        this.collectingCentre = collectingCentre;
    }

    public Route getRoute() {
        return route;
    }

    public void setRoute(Route route) {
        this.route = route;
    }

    public String getPhn() {
        return phn;
    }

    public void setPhn(String phn) {
        this.phn = phn;
    }

    public List<ItemLight> getInvestigationsAndServices() {
        if (investigationsAndServices == null) {
            investigationsAndServices = itemApplicationController.getInvestigationsAndServices();
        }
        return investigationsAndServices;
    }

    public void setInvestigationsAndServices(List<ItemLight> investigationsAndServices) {
        this.investigationsAndServices = investigationsAndServices;
    }

    public ItemLight getItemLight() {
        if (item == null) {
            itemLight = null;
        } else {
            itemLight = new ItemLight(item);
        }
        return itemLight;
    }

    public void setItemLight(ItemLight itemLight) {
        this.itemLight = itemLight;
        if (itemLight == null) {
            item = null;
        } else {
            item = itemController.findItem(itemLight.getId());
        }
    }

    public BillItemStatus getStatus() {
        return status;
    }

    public void setStatus(BillItemStatus status) {
        this.status = status;
    }

    public Doctor getDoctor() {
        return doctor;
    }

    /**
     * Sets the doctor associated with the report.
     *
     * @param doctor the Doctor instance to set
     */
    public void setDoctor(Doctor doctor) {
        this.doctor = doctor;
    }

    /**
     * Aggregates test-wise count report data for collecting centres by
     * combining billed items with cancellations and refunds.
     * <p>
     * This method executes two separate JPQL queries over a specified date
     * range to retrieve report data for both billed items and for
     * cancellations/refunds. The billed items query collects counts and fee
     * totals (hospital fee, collecting centre fee, staff fee, and net value)
     * for non-retired records, while the cancellations/refunds query gathers
     * similar metrics for cancellation and refund records. The
     * cancellation/refund values are converted into negatives and merged with
     * the billed item results to compute net totals. Final aggregated data are
     * stored in a list, and overall totals (count, hospital fee, collecting
     * centre fee, professional fee, and net total) are updated accordingly.
     * </p>
     */
    public void processCollectingCentreTestWiseCountReport() {
        reportTimerController.trackReportExecution(() -> {
            // 1. Query for Billed Items
            String jpqlBilled = "select new com.divudi.core.data.TestWiseCountReport("
                    + " bi.item.id, "
                    + " bi.item.code, "
                    + " bi.item.name, "
                    + " count(bi), "
                    + " sum(bi.hospitalFee), "
                    + " sum(bi.collectingCentreFee), "
                    + " sum(bi.staffFee), "
                    + " sum(bi.netValue)"
                    + ") "
                    + " from BillItem bi "
                    + " where (bi.retired is null or bi.retired = false) "
                    + " and bi.bill.createdAt between :fd and :td "
                    + " and bi.bill.billTypeAtomic = :billType ";

            Map mBilled = new HashMap();
            mBilled.put("fd", fromDate);
            mBilled.put("td", toDate);
            mBilled.put("billType", BillTypeAtomic.CC_BILL);

            // Keep your existing logic in both queries
            if (institution != null) {
                jpqlBilled += " and bi.bill.institution = :ins ";
                mBilled.put("ins", institution);
            }
            if (department != null) {
                jpqlBilled += " and bi.bill.department = :dep ";
                mBilled.put("dep", department);
            }
            if (site != null) {
                jpqlBilled += " and bi.bill.department.site = :site ";
                mBilled.put("site", site);
            }
            if (collectingCentre != null) {
                jpqlBilled += " and bi.bill.collectingCentre.id = :ccId ";
                mBilled.put("ccId", collectingCentre.getId());
            }

            jpqlBilled += " group by bi.item order by bi.item.name asc";

            List<TestWiseCountReport> billedReports
                    = billItemFacade.findLightsByJpql(jpqlBilled, mBilled, TemporalType.TIMESTAMP);

            // 2. Query for Cancellations and Refunds
            String jpqlCancelRefund = "select new com.divudi.core.data.TestWiseCountReport("
                    + " bi.item.id, "
                    + " bi.item.code, "
                    + " bi.item.name, "
                    + " count(bi), "
                    + " sum(bi.hospitalFee), "
                    + " sum(bi.collectingCentreFee), "
                    + " sum(bi.staffFee), "
                    + " sum(bi.netValue)"
                    + ") "
                    + " from BillItem bi "
                    + " where (bi.retired is null or bi.retired = false) "
                    + " and bi.bill.createdAt between :fd and :td "
                    + " and bi.bill.billTypeAtomic in :cancelTypes ";

            Map mCancelRefund = new HashMap();
            mCancelRefund.put("fd", fromDate);
            mCancelRefund.put("td", toDate);
            List<BillTypeAtomic> cancelTypes = new ArrayList<>();
            cancelTypes.add(BillTypeAtomic.CC_BILL_CANCELLATION);
            cancelTypes.add(BillTypeAtomic.CC_BILL_REFUND);
            mCancelRefund.put("cancelTypes", cancelTypes);

            // Repeat your filtering logic
            if (institution != null) {
                jpqlCancelRefund += " and bi.bill.institution = :ins ";
                mCancelRefund.put("ins", institution);
            }
            if (department != null) {
                jpqlCancelRefund += " and bi.bill.department = :dep ";
                mCancelRefund.put("dep", department);
            }
            if (site != null) {
                jpqlCancelRefund += " and bi.bill.department.site = :site ";
                mCancelRefund.put("site", site);
            }
            if (collectingCentre != null) {
                jpqlCancelRefund += " and bi.bill.collectingCentre.id = :ccId ";
                mCancelRefund.put("ccId", collectingCentre.getId());
            }

            jpqlCancelRefund += " group by bi.item order by bi.item.name asc";

            List<TestWiseCountReport> cancelRefundReports
                    = billItemFacade.findLightsByJpql(jpqlCancelRefund, mCancelRefund, TemporalType.TIMESTAMP);

            // 3. Combine in Java
            //    Store billed items in a map, then convert cancellation/refund fields to negative
            //    before adding them, so effectively "subtracting" them from the totals.
            Map<String, TestWiseCountReport> finalMap = new HashMap<>();

            // Put billed items in map
            if (billedReports != null) {
                for (TestWiseCountReport r : billedReports) {
                    finalMap.put(r.getTestId().toString(), r);
                }
            }

            // Turn all cancellation/refund amounts into negative values
            if (cancelRefundReports != null) {
                for (TestWiseCountReport cr : cancelRefundReports) {
                    // 3a: Convert them to absolute then make negative
                    cr.setCount(-Math.abs(cr.getCount()));
                    cr.setHosFee(-Math.abs(cr.getHosFee()));
                    cr.setCcFee(-Math.abs(cr.getCcFee()));
                    cr.setProFee(-Math.abs(cr.getProFee()));
                    cr.setTotal(-Math.abs(cr.getTotal()));

                    // 3b: Merge with existing item in finalMap, or add as new negative entry
                    TestWiseCountReport existing = finalMap.get(cr.getTestId().toString());
                    if (existing == null) {
                        // If there's no billed entry, just put the negative
                        finalMap.put(cr.getTestId().toString(), cr);
                    } else {
                        existing.setCount(existing.getCount() + cr.getCount());
                        existing.setHosFee(existing.getHosFee() + cr.getHosFee());
                        existing.setCcFee(existing.getCcFee() + cr.getCcFee());
                        existing.setProFee(existing.getProFee() + cr.getProFee());
                        existing.setTotal(existing.getTotal() + cr.getTotal());
                    }
                }
            }

            // 4. Build final list and sum totals
            testWiseCounts = new ArrayList<>(finalMap.values());

            totalCount = 0.0;
            totalHosFee = 0.0;
            totalCCFee = 0.0;
            totalProFee = 0.0;
            totalNetTotal = 0.0;

            for (TestWiseCountReport report : testWiseCounts) {
                totalCount += report.getCount();
                totalHosFee += report.getHosFee();
                totalCCFee += report.getCcFee();
                totalProFee += report.getProFee();
                totalNetTotal += report.getTotal();
            }
        }, CollectionCenterReport.COLLECTION_CENTER_TEST_WISE_COUNT_REPORT, sessionController.getLoggedUser());
    }

    /**
     * Generates a test-wise count report for collecting centers, excluding
     * cancellations and refunds.
     *
     * <p>
     * This method retrieves billed items by test (item name) within a specified
     * date range and bill type, applying optional filters for institution,
     * department, site, and collecting centre. It aggregates the number of
     * items and the sums of hospital fee, collecting centre fee, staff fee, and
     * net value for each test. The results are stored in the report list and
     * overall totals are updated accordingly.</p>
     */
    public void processCollectingCentreTestWiseCountReportWithoutCancellationsAndRefunds() {
        reportTimerController.trackReportExecution(() -> {
            String jpql = "select new  com.divudi.core.data.TestWiseCountReport("
                    + "bi.item.name, "
                    + "count(bi), "
                    + "sum(bi.hospitalFee) , "
                    + "sum(bi.collectingCentreFee), "
                    + "sum(bi.staffFee), "
                    + "sum(bi.netValue)"
                    + ") "
                    + " from BillItem bi "
                    + " where (bi.retired is null or bi.retired = false) "
                    + " and (bi.bill.cancelled is null or bi.bill.cancelled = false) "
                    + " and (bi.refunded is null or bi.refunded = false) "
                    + " and bi.bill.createdAt between :fd and :td "
                    + " and bi.bill.billTypeAtomic = :billTypeAtomic ";

            Map<String, Object> m = new HashMap<>();
            m.put("fd", fromDate);
            m.put("td", toDate);
            m.put("billTypeAtomic", BillTypeAtomic.CC_BILL);

            if (institution != null) {
                jpql += " and bi.bill.institution = :ins ";
                m.put("ins", institution);
            }

            if (department != null) {
                jpql += " and bi.bill.department = :dep ";
                m.put("dep", department);
            }

            if (site != null) {
                jpql += " and bi.bill.department.site = :site ";
                m.put("site", site);
            }

            if (collectingCentre != null) {
                jpql += " and bi.bill.collectingCentre.id = :ccId ";
                m.put("ccId", collectingCentre.getId());
            }
            jpql += " group by bi.item.name ORDER BY bi.item.name ASC";
            testWiseCounts = (List<TestWiseCountReport>) billItemFacade.findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);
            totalCount = 0.0;
            totalHosFee = 0.0;
            totalCCFee = 0.0;
            totalProFee = 0.0;
            totalNetTotal = 0.0;
            if (testWiseCounts != null) {
                for (TestWiseCountReport report : testWiseCounts) {
                    totalCount += report.getCount();
                    totalHosFee += report.getHosFee();
                    totalCCFee += report.getCcFee();
                    totalProFee += report.getProFee();
                    totalNetTotal += report.getTotal();

                }
            }
        }, CollectionCenterReport.COLLECTION_CENTER_TEST_WISE_COUNT_REPORT, sessionController.getLoggedUser());
    }

    public void processLabTestWiseCountReport() {
        String jpql = "select new com.divudi.core.data.TestWiseCountReport("
                + "bi.item.name, "
                + "count(bi.item.name), "
                + "sum(bi.hospitalFee), "
                + "sum(bi.collectingCentreFee), "
                + "sum(bi.staffFee), "
                + "sum(bi.reagentFee), "
                + "sum(bi.otherFee), "
                + "sum(bi.discount), "
                + "sum(bi.netValue)"
                + ") "
                + "from BillItem bi "
                + "where bi.retired = :ret "
                + "and bi.bill.createdAt between :fd and :td "
                + "and bi.bill.billTypeAtomic IN :bType " // Corrected IN clause
                + "and type(bi.item) = :invType ";

        // Adding filters for institution, department, site
        if (institution != null) {
            jpql += "and bi.bill.institution = :ins ";
        }
        if (department != null) {
            jpql += "and bi.bill.department = :dep ";
        }
        if (site != null) {
            jpql += "and bi.bill.department.site = :site ";
        }
        jpql += "group by bi.item.name";
        // Cancellations and refunds are stored with mixed signs; sum magnitudes so they always reduce the totals.
        String absJpql = jpql;
        for (String f : new String[]{"hospitalFee", "collectingCentreFee", "staffFee", "reagentFee", "otherFee", "discount", "netValue"}) {
            absJpql = absJpql.replace("sum(bi." + f + ")", "sum(abs(bi." + f + "))");
        }

        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("fd", fromDate);
        m.put("td", toDate);

        // Handle multiple bill types
        List<BillTypeAtomic> bTypes = Arrays.asList(
                BillTypeAtomic.OPD_BILL_WITH_PAYMENT,
                BillTypeAtomic.OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER,
                BillTypeAtomic.CC_BILL,
                BillTypeAtomic.PACKAGE_OPD_BILL_WITH_PAYMENT,
                BillTypeAtomic.INWARD_SERVICE_BILL);

        m.put("bType", bTypes);  // Use 'bType' for IN clause

        m.put("invType", Investigation.class);

        if (institution != null) {
            m.put("ins", institution);
        }
        if (department != null) {
            m.put("dep", department);
        }
        if (site != null) {
            m.put("site", site);
        }

        // Fetch results for OpdBill
        List<TestWiseCountReport> positiveResults = (List<TestWiseCountReport>) billItemFacade.findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);
        // Now fetch results for OpdBillCancel (use a list for single bType)
        m.put("bType", Arrays.asList(BillTypeAtomic.OPD_BILL_CANCELLATION, BillTypeAtomic.OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION, BillTypeAtomic.PACKAGE_OPD_BILL_CANCELLATION, BillTypeAtomic.PACKAGE_OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION, BillTypeAtomic.CC_BILL_CANCELLATION, BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION, BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION));
        List<TestWiseCountReport> cancelResults = (List<TestWiseCountReport>) billItemFacade.findLightsByJpql(absJpql, m, TemporalType.TIMESTAMP);

        // Now fetch results for OpdBillRefund (use a list for single bType)
        m.put("bType", Arrays.asList(BillTypeAtomic.OPD_BILL_REFUND, BillTypeAtomic.PACKAGE_OPD_BILL_REFUND, BillTypeAtomic.CC_BILL_REFUND, BillTypeAtomic.INWARD_SERVICE_BILL_REFUND));

        List<TestWiseCountReport> refundResults = (List<TestWiseCountReport>) billItemFacade.findLightsByJpql(absJpql, m, TemporalType.TIMESTAMP);

        // Subtract cancel and refund results from the main results
        Map<String, TestWiseCountReport> resultMap = new HashMap<>();

        for (TestWiseCountReport posResult : positiveResults) {
            resultMap.put(posResult.getTestName(), posResult);
        }

        // Subtract cancel results
        for (TestWiseCountReport cancelResult : cancelResults) {
            TestWiseCountReport posResult = resultMap.get(cancelResult.getTestName());
            if (posResult != null) {
                posResult.setCount(posResult.getCount() - Math.abs(cancelResult.getCount()));
                posResult.setHosFee(posResult.getHosFee() - Math.abs(cancelResult.getHosFee()));
                posResult.setCcFee(posResult.getCcFee() - Math.abs(cancelResult.getCcFee()));
                posResult.setProFee(posResult.getProFee() - Math.abs(cancelResult.getProFee()));
                posResult.setReagentFee(posResult.getReagentFee() - Math.abs(cancelResult.getReagentFee()));
                posResult.setOtherFee(posResult.getOtherFee() - Math.abs(cancelResult.getOtherFee()));
                posResult.setTotal(posResult.getTotal() - Math.abs(cancelResult.getTotal()));
                posResult.setDiscount(posResult.getDiscount() - Math.abs(cancelResult.getDiscount()));
            }
        }

        // Subtract refund results
        for (TestWiseCountReport refundResult : refundResults) {
            TestWiseCountReport posResult = resultMap.get(refundResult.getTestName());
            if (posResult != null) {
                posResult.setHosFee(posResult.getHosFee() - Math.abs(refundResult.getHosFee()));
                posResult.setCcFee(posResult.getCcFee() - Math.abs(refundResult.getCcFee()));
                posResult.setProFee(posResult.getProFee() - Math.abs(refundResult.getProFee()));
                posResult.setReagentFee(posResult.getReagentFee() - Math.abs(refundResult.getReagentFee()));
                posResult.setOtherFee(posResult.getOtherFee() - Math.abs(refundResult.getOtherFee()));
                posResult.setTotal(posResult.getTotal() - Math.abs(refundResult.getTotal()));
                posResult.setDiscount(posResult.getDiscount() - Math.abs(refundResult.getDiscount()));
            }
        }

        List<TestWiseCountReport> tempTestWiseCounts = new ArrayList<>(resultMap.values());

        testWiseCounts = new ArrayList<>();

        totalCount = 0.0;
        totalHosFee = 0.0;
        totalCCFee = 0.0;
        totalProFee = 0.0;
        totalReagentFee = 0.0;
        totalAdditionalFee = 0.0;
        totalNetTotal = 0.0;
        totalDiscount = 0.0;
        totalNetHosFee = 0.0;

        for (TestWiseCountReport twc : tempTestWiseCounts) {
            if (twc.getCount() > 0.0) {
                testWiseCounts.add(twc);

                totalCount += twc.getCount();
                totalHosFee += (twc.getHosFee());
                totalCCFee += twc.getCcFee();
                totalProFee += twc.getProFee();
                totalReagentFee += twc.getReagentFee();
                totalAdditionalFee += twc.getOtherFee();
                totalNetTotal += twc.getTotal();
                totalDiscount += twc.getDiscount();
                totalNetHosFee += twc.getHosFee() - twc.getDiscount();
            }
        }
    }

    // Filters for test_wise_count_report
    public Map<String, Object> getFiltersForTestWiseCountReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("From Date", fromDate != null ? sdf.format(fromDate) : "None");
        filters.put("To Date", toDate != null ? sdf.format(toDate) : "None");
        filters.put("Institution", institution != null ? institution.getName() : "All");
        filters.put("Site", site != null ? site.getName() : "All");
        filters.put("Department", department != null ? department.getName() : "All");
        return filters;
    }

    public void exportTestWiseCountReportToPDF() {
        if (testWiseCounts == null || testWiseCounts.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        com.itextpdf.text.Font bodyFontSmall = com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 6);
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Test_Wise_Count_Report_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Test_Wise_Count_Report.pdf");
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        DecimalFormat df = new DecimalFormat("#,##0.##");
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            com.itextpdf.text.Document document = new com.itextpdf.text.Document(com.itextpdf.text.PageSize.A4.rotate());
            com.itextpdf.text.pdf.PdfWriter.getInstance(document, out);
            document.open();

            if (institutionName != null && !institutionName.isEmpty()) {
                document.add(new com.itextpdf.text.Paragraph(institutionName, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new com.itextpdf.text.Paragraph("Test Wise Count Report", com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 16)));
            document.add(new com.itextpdf.text.Paragraph("Date: " + sdf.format(new Date()), com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 12)));
            document.add(new com.itextpdf.text.Paragraph(" "));

            int columnCount = 11;

            Map<String, Object> filters = getFiltersForTestWiseCountReport();
            com.itextpdf.text.pdf.PdfPTable infoTable = pharmacyController.createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            columnWidths = new float[]{1f, 3f, 1f, 2f, 2f, 2f, 2f, 2f, 2f, 2f, 2f};
            headers = new String[]{"No.", "Test Name", "Count", "Hospital Fee", "Professional Fee", "Reagent Fee", "CC Fee", "Other Fee", "Net Hos. Fee", "Discount", "Total Amount"};

            table.setWidths(columnWidths);

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase(header, com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 8)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }
            int indexRow = 1;
            for (TestWiseCountReport row : testWiseCounts) {
                table.addCell(textCell(String.valueOf(indexRow), bodyFontSmall));
                table.addCell(textCell(row.getTestName(), bodyFontSmall));

                table.addCell(textCell(String.valueOf(row.getCount()), bodyFontSmall));
                table.addCell(numCell(row.getHosFee(), bodyFontSmall));
                table.addCell(numCell(row.getProFee(), bodyFontSmall));
                table.addCell(numCell(row.getReagentFee(), bodyFontSmall));
                table.addCell(numCell(row.getCcFee(), bodyFontSmall));
                table.addCell(numCell(row.getOtherFee(), bodyFontSmall));
                table.addCell(numCell(row.getHosFee() - row.getDiscount(), bodyFontSmall));
                table.addCell(numCell(row.getDiscount(), bodyFontSmall));
                table.addCell(numCell(row.getTotal(), bodyFontSmall));
                indexRow++;

            }
            com.itextpdf.text.pdf.PdfPCell footerCell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase("Total", com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA_BOLD, 10)));
            footerCell.setColspan(2);
            footerCell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            footerCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            table.addCell(footerCell);
            table.addCell(numCell(totalCount, bodyFontSmall));
            table.addCell(numCell(totalHosFee, bodyFontSmall));
            table.addCell(numCell(totalProFee, bodyFontSmall));
            table.addCell(numCell(totalReagentFee, bodyFontSmall));
            table.addCell(numCell(totalCCFee, bodyFontSmall));
            table.addCell(numCell(totalAdditionalFee, bodyFontSmall));
            table.addCell(numCell(totalNetHosFee, bodyFontSmall));
            table.addCell(numCell(totalDiscount, bodyFontSmall));
            table.addCell(numCell(totalNetTotal, bodyFontSmall));

            document.add(table);
            document.close();
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(ReportController.class
                    .getName()).log(Level.SEVERE, "Error exporting Test Wise Count Report to PDF", e);
        }
    }

    // PostProcessor for lab report test_wise_count_report excel export
    public void postProcessTestWiseCountReportExcel(Object document) {
        if (document == null) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Document is null in postProcessTestWiseCountReportExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "Test Wise Count Report");
        sheet.shiftRows(0, sheet.getLastRowNum(), 6);

        Map<String, Object> filters = getFiltersForTestWiseCountReport();

        if (filters != null && !filters.isEmpty()) {
            pharmacyController.addMetaDataToExcelSheet(workbook, sheet, 0, "Test Wise Count Report", filters);
        }
    }

    private List<TestWiseCountReport> testWiseCounts;

    public List<TestWiseCountReport> getTestWiseCounts() {
        return testWiseCounts;
    }

    public void setTestWiseCounts(List<TestWiseCountReport> testWiseCounts) {
        this.testWiseCounts = testWiseCounts;
    }

    public List<Institution> getCollectionCenters() {
        return collectionCenters;
    }

    public void setCollectionCenters(List<Institution> collectionCenters) {
        this.collectionCenters = collectionCenters;
    }

    public List<PrescriptionSummaryReportRow> getPrescriptionSummaryReportRows() {
        return prescriptionSummaryReportRows;
    }

    public void setPrescriptionSummaryReportRows(List<PrescriptionSummaryReportRow> prescriptionSummaryReportRows) {
        this.prescriptionSummaryReportRows = prescriptionSummaryReportRows;
    }

    public List<BillLight> getBillLights() {
        return billLights;
    }

    public void setBillLights(List<BillLight> billLights) {
        this.billLights = billLights;
    }

    public Person getPerson() {
        return person;
    }

    public void setPerson(Person person) {
        this.person = person;
    }

    public List<ItemCount> getReportOpdServiceCount() {
        return reportOpdServiceCount;
    }

    public void setReportOpdServiceCount(List<ItemCount> reportOpdServiceCount) {
        this.reportOpdServiceCount = reportOpdServiceCount;
    }

    public String navigateToDynamicReportSummary() {
        return "/reports/dynamic_reports/dynamic_report_summary?faces-redirect=true";
    }

    public List<AgentHistory> getAgentHistories() {
        return agentHistories;
    }

    public void setAgentHistories(List<AgentHistory> agentHistories) {
        this.agentHistories = agentHistories;
    }

    public Doctor getReferingDoctor() {
        return referingDoctor;
    }

    public void setReferingDoctor(Doctor referingDoctor) {
        this.referingDoctor = referingDoctor;
    }

    public PatientInvestigationStatus getPatientInvestigationStatus() {
        return patientInvestigationStatus;
    }

    public void setPatientInvestigationStatus(PatientInvestigationStatus patientInvestigationStatus) {
        this.patientInvestigationStatus = patientInvestigationStatus;
    }

    @Override
    public Institution getSite() {
        return site;
    }

    @Override
    public void setSite(Institution site) {
        this.site = site;
    }

    public Staff getToStaff() {
        return toStaff;
    }

    public void setToStaff(Staff toStaff) {
        this.toStaff = toStaff;
    }

    public WebUser getWebUser() {
        return webUser;
    }

    public void setWebUser(WebUser webUser) {
        this.webUser = webUser;
    }

    public void setPatientInvestigations(List<PatientInvestigation> patientInvestigations) {
        this.patientInvestigations = patientInvestigations;

    }

    public ReportTemplateRowBundle getBundle() {
        return bundle;
    }

    public void setBundle(ReportTemplateRowBundle bundle) {
        this.bundle = bundle;
    }

    public List<PatientInvestigation> getPatientInvestigations() {
        return patientInvestigations;
    }

    public List<PatientDepositHistory> getPatientDepositHistories() {
        return patientDepositHistories;
    }

    public void setPatientDepositHistories(List<PatientDepositHistory> patientDepositHistories) {
        this.patientDepositHistories = patientDepositHistories;
    }

    public List<AgentReferenceBook> getAgentReferenceBooks() {
        return agentReferenceBooks;
    }

    public double getTotalNetTotal() {
        return totalNetTotal;
    }

    public void setTotalNetTotal(Double totalNetTotal) {
        this.totalNetTotal = totalNetTotal;
    }

    public double getTotalInvoiceAmount() {
        return totalInvoiceAmount;
    }

    public void setTotalInvoiceAmount(Double totalInvoiceAmount) {
        this.totalInvoiceAmount = totalInvoiceAmount;
    }

    public double getTotalProfitMargin() {
        return totalProfitMargin;
    }

    public void setTotalProfitMargin(Double totalProfitMargin) {
        this.totalProfitMargin = totalProfitMargin;
    }

    public void setAgentReferenceBooks(List<AgentReferenceBook> agentReferenceBooks) {
        this.agentReferenceBooks = agentReferenceBooks;
    }

    public boolean isShowPaymentData() {
        boolean allowedToChange;
        allowedToChange = webUserController.hasPrivilege("LabSummeriesLevel3");
        if (allowedToChange) {
            showPaymentData = false;
        }
        return showPaymentData;
    }

    public void setShowPaymentData(boolean showPaymentData) {
        this.showPaymentData = showPaymentData;
    }

    public List<BillAndItemDataRow> getBillAndItemDataRows() {
        if (billAndItemDataRows == null) {
            billAndItemDataRows = new ArrayList<>();
        }
        return billAndItemDataRows;
    }

    public void setBillAndItemDataRows(List<BillAndItemDataRow> billAndItemDataRows) {
        this.billAndItemDataRows = billAndItemDataRows;
    }

    public BillAndItemDataRow getHeaderBillAndItemDataRow() {
        return headerBillAndItemDataRow;
    }

    public void setHeaderBillAndItemDataRow(BillAndItemDataRow headerBillAndItemDataRow) {
        this.headerBillAndItemDataRow = headerBillAndItemDataRow;
    }

    public Double getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(Double totalCount) {
        this.totalCount = totalCount;
    }

    public Double getTotalHosFee() {
        return totalHosFee;
    }

    public void setTotalHosFee(Double totalHosFee) {
        this.totalHosFee = totalHosFee;
    }

    public Double getTotalCCFee() {
        return totalCCFee;
    }

    public void setTotalCCFee(Double totalCCFee) {
        this.totalCCFee = totalCCFee;
    }

    public Double getTotalProFee() {
        return totalProFee;
    }

    public void setTotalProFee(Double totalProFee) {
        this.totalProFee = totalProFee;
    }



    public double getHospitalFeeTotal() {
        return hospitalFeeTotal;
    }

    public void setHospitalFeeTotal(double hospitalFeeTotal) {
        this.hospitalFeeTotal = hospitalFeeTotal;
    }

    public double getCcFeeTotal() {
        return ccFeeTotal;
    }

    public void setCcFeeTotal(double ccFeeTotal) {
        this.ccFeeTotal = ccFeeTotal;
    }

    public double getProfessionalFeeTotal() {
        return professionalFeeTotal;
    }

    public void setProfessionalFeeTotal(double professionalFeeTotal) {
        this.professionalFeeTotal = professionalFeeTotal;
    }

    public double getEntireTotal() {
        return entireTotal;
    }

    public void setEntireTotal(double entireTotal) {
        this.entireTotal = entireTotal;
    }

    public List<String> getVoucherStatusOnDebtorSettlement() {
        voucherStatusOnDebtorSettlement = new ArrayList<>(Arrays.asList(
                "Settled",
                "Partially Settled",
                "Unsettled"
        ));
        return voucherStatusOnDebtorSettlement;
    }

    public void setVoucherStatusOnDebtorSettlement(List<String> voucherStatusOnDebtorSettlement) {
        this.voucherStatusOnDebtorSettlement = voucherStatusOnDebtorSettlement;
    }

    public String getSelectedVoucherStatusOnDebtorSettlement() {
        return selectedVoucherStatusOnDebtorSettlement;
    }

    public void setSelectedVoucherStatusOnDebtorSettlement(String selectedVoucherStatusOnDebtorSettlement) {
        this.selectedVoucherStatusOnDebtorSettlement = selectedVoucherStatusOnDebtorSettlement;
    }

    public BillItem getVoucherItem() {
        return voucherItem;
    }

    public void setVoucherItem(BillItem voucherItem) {
        this.voucherItem = voucherItem;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getReportType() {
        return reportType;
    }

    public void setReportType(String reportType) {
        this.reportType = reportType;
    }

    public double getTotalDiscount() {
        return totalDiscount;
    }

    public void setTotalDiscount(double totalDiscount) {
        this.totalDiscount = totalDiscount;
    }

    public double getTotalNetHosFee() {
        return totalNetHosFee;
    }

    public void setTotalNetHosFee(double totalNetHosFee) {
        this.totalNetHosFee = totalNetHosFee;
    }

    public Speciality getSpeciality() {
        return speciality;
    }

    public void setSpeciality(Speciality speciality) {
        this.speciality = speciality;
    }

    public Double getStaffFeeTotal() {
        return staffFeeTotal;
    }

    public void setStaffFeeTotal(Double staffFeeTotal) {
        this.staffFeeTotal = staffFeeTotal;
    }

    public Double getGrossFeeTotal() {
        return grossFeeTotal;
    }

    public void setGrossFeeTotal(Double grossFeeTotal) {
        this.grossFeeTotal = grossFeeTotal;
    }

    public Double getDiscountTotal() {
        return discountTotal;
    }

    public void setDiscountTotal(Double discountTotal) {
        this.discountTotal = discountTotal;
    }

    public Double getNetTotal() {
        return netTotal;
    }

    public void setNetTotal(Double netTotal) {
        this.netTotal = netTotal;
    }

    public List<String> getSiteIds() {
        return siteIds;
    }

    public void setSiteIds(List<String> siteIds) {
        this.siteIds = siteIds;
    }

    public String getReportTemplateFileIndexName() {
        return reportTemplateFileIndexName;
    }

    public void setReportTemplateFileIndexName(String reportTemplateFileIndexName) {
        this.reportTemplateFileIndexName = reportTemplateFileIndexName;
    }

    public List<BillTypeAtomic> getBillTypeAtomics() {
        return billTypeAtomics;
    }

    public void setBillTypeAtomics(List<BillTypeAtomic> billTypeAtomics) {
        this.billTypeAtomics = billTypeAtomics;
    }

    public BillTypeAtomic getBillTypeAtomic() {
        return billTypeAtomic;
    }

    public void setBillTypeAtomic(BillTypeAtomic billTypeAtomic) {
        this.billTypeAtomic = billTypeAtomic;
    }

    public double getTotalReagentFee() {
        return totalReagentFee;
    }

    public void setTotalReagentFee(double totalReagentFee) {
        this.totalReagentFee = totalReagentFee;
    }

    public double getTotalAdditionalFee() {
        return totalAdditionalFee;
    }

    public void setTotalAdditionalFee(double totalAdditionalFee) {
        this.totalAdditionalFee = totalAdditionalFee;
    }

    public ReportViewType getReportViewType() {
        return reportViewType;
    }

    public void setReportViewType(ReportViewType reportViewType) {
        this.reportViewType = reportViewType;
    }

    public List<ReportViewType> getReportViewTypes() {
        return reportViewTypes;
    }

    public void setReportViewTypes(List<ReportViewType> reportViewTypes) {
        this.reportViewTypes = reportViewTypes;
    }

    @Override
    public PaymentScheme getPaymentScheme() {
        return paymentScheme;
    }

    @Override
    public void setPaymentScheme(PaymentScheme paymentScheme) {
        this.paymentScheme = paymentScheme;
    }

    @Override
    public AdmissionType getAdmissionType() {
        return admissionType;
    }

    @Override
    public void setAdmissionType(AdmissionType admissionType) {
        this.admissionType = admissionType;
    }

    // ==================== DTO-Based Referring Doctor Revenue Report Methods ====================
    public void createReferringDoctorWiseRevenueReportDto() {
        reportTimerController.trackReportExecution(() -> {
            switch (reportType) {
                case "Detail":
                    createReferringDoctorWiseRevenueDetailedReportDto();
                    break;
                case "Summary":
                    createReferringDoctorWiseRevenueSummaryReportDto();
                    break;
                default:
                    createReferringDoctorWiseRevenueDetailedReportDto();
            }
        }, ManagementReports.REFERRING_DOCTOR_WISE_REVENUE_REPORT, sessionController.getLoggedUser());
    }

    public void createReferringDoctorWiseRevenueDetailedReportDto() {
        StringBuilder jpql = new StringBuilder();
        jpql.append("SELECT NEW com.divudi.core.data.dto.ReferringDoctorRevenueDetailDTO(");
        jpql.append("bi.id, ");
        jpql.append("bi.bill.id, ");
        jpql.append("bi.bill.deptId, ");
        jpql.append("bi.bill.cancelled, ");
        jpql.append("bi.refunded, ");
        jpql.append("bi.bill.referredBy.person.name, ");
        jpql.append("COALESCE(item.name, ''), ");
        jpql.append("bi.bill.createdAt, ");
        jpql.append("bi.collectingCentreFee, ");
        jpql.append("bi.hospitalFee, ");
        jpql.append("bi.staffFee, ");
        jpql.append("bi.discount, ");
        jpql.append("bi.netValue) ");
        jpql.append("FROM BillItem bi ");
        jpql.append("LEFT JOIN bi.item item ");
        jpql.append("WHERE bi.retired = :ret ");
        jpql.append("AND bi.bill.referredBy IS NOT NULL ");

        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);

        if (institution != null) {
            jpql.append("AND (bi.bill.institution = :ins OR bi.bill.toInstitution = :ins) ");
            params.put("ins", institution);
        }

        if (department != null) {
            jpql.append("AND bi.bill.department = :dep ");
            params.put("dep", department);
        }

        if (site != null) {
            jpql.append("AND bi.bill.department.site = :site ");
            params.put("site", site);
        }

        if (toInstitution != null) {
            jpql.append("AND bi.bill.toInstitution = :toIns ");
            params.put("toIns", toInstitution);
        }

        if (toDepartment != null) {
            jpql.append("AND bi.bill.toDepartment = :toDep ");
            params.put("toDep", toDepartment);
        }

        if (category != null) {
            jpql.append("AND item.category = :cat ");
            params.put("cat", category);
        }

        if (item != null) {
            jpql.append("AND item = :item ");
            params.put("item", item);
        }

        if (type != null && (type.equalsIgnoreCase("cc") || type.equalsIgnoreCase("ip"))) {
            jpql.append("AND bi.bill.ipOpOrCc = :type ");
            params.put("type", type);
        }

        if (type != null && type.equalsIgnoreCase("op")) {
            jpql.append("AND (bi.bill.ipOpOrCc = :type OR bi.bill.ipOpOrCc IS NULL) ");
            params.put("type", type);
        }

        if (type != null && type.equalsIgnoreCase("cc")) {
            if (collectingCentre != null) {
                jpql.append("AND bi.bill.collectingCentre = :cc ");
                params.put("cc", collectingCentre);
            }
        } else {
            collectingCentre = null;
        }

        if (doctor != null) {
            jpql.append("AND bi.bill.referredBy = :doc ");
            params.put("doc", doctor);
        }

        if (speciality != null) {
            jpql.append("AND bi.bill.referredBy.speciality = :speci ");
            params.put("speci", speciality);
        }

        jpql.append("AND bi.createdAt BETWEEN :fromDate AND :toDate ");
        jpql.append("ORDER BY bi.bill.referredBy.person.name, bi.bill.createdAt ");
        params.put("fromDate", getFromDate());
        params.put("toDate", getToDate());

        referringDoctorRevenueDetailDtos = (List<ReferringDoctorRevenueDetailDTO>) billItemFacade
                .findLightsByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);

        // Initialize totals
        hospitalFeeTotal = 0.0;
        ccFeeTotal = 0.0;
        staffFeeTotal = 0.0;
        grossFeeTotal = 0.0;
        discountTotal = 0.0;
        netTotal = 0.0;

        if (referringDoctorRevenueDetailDtos != null) {
            for (ReferringDoctorRevenueDetailDTO dto : referringDoctorRevenueDetailDtos) {
                hospitalFeeTotal += dto.getHospitalFee() != null ? dto.getHospitalFee() : 0.0;
                ccFeeTotal += dto.getCollectingCentreFee() != null ? dto.getCollectingCentreFee() : 0.0;
                staffFeeTotal += dto.getStaffFee() != null ? dto.getStaffFee() : 0.0;
                discountTotal += dto.getDiscount() != null ? dto.getDiscount() : 0.0;
                netTotal += dto.getNetValue() != null ? dto.getNetValue() : 0.0;
            }
            grossFeeTotal = netTotal + discountTotal;
        }
    }

    public void createReferringDoctorWiseRevenueSummaryReportDto() {
        StringBuilder jpql = new StringBuilder();
        jpql.append("SELECT NEW com.divudi.core.data.dto.ReferringDoctorRevenueSummaryDTO(");
        jpql.append("bi.bill.referredBy.id, ");
        jpql.append("bi.bill.referredBy.person.name, ");
        jpql.append("COALESCE(cc.name, ''), ");
        jpql.append("COUNT(bi), ");
        jpql.append("SUM(bi.hospitalFee), ");
        jpql.append("SUM(bi.collectingCentreFee), ");
        jpql.append("SUM(bi.staffFee), ");
        jpql.append("SUM(bi.discount), ");
        jpql.append("SUM(bi.netValue)) ");
        jpql.append("FROM BillItem bi ");
        jpql.append("LEFT JOIN bi.bill.collectingCentre cc ");
        jpql.append("WHERE bi.retired = :ret ");
        jpql.append("AND bi.bill.referredBy IS NOT NULL ");

        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);

        if (institution != null) {
            jpql.append("AND (bi.bill.institution = :ins OR bi.bill.toInstitution = :ins) ");
            params.put("ins", institution);
        }

        if (department != null) {
            jpql.append("AND bi.bill.department = :dep ");
            params.put("dep", department);
        }

        if (site != null) {
            jpql.append("AND bi.bill.department.site = :site ");
            params.put("site", site);
        }

        if (toInstitution != null) {
            jpql.append("AND bi.bill.toInstitution = :toIns ");
            params.put("toIns", toInstitution);
        }

        if (toDepartment != null) {
            jpql.append("AND bi.bill.toDepartment = :toDep ");
            params.put("toDep", toDepartment);
        }

        if (category != null) {
            jpql.append("AND bi.item.category = :cat ");
            params.put("cat", category);
        }

        if (item != null) {
            jpql.append("AND bi.item = :item ");
            params.put("item", item);
        }

        if (type != null && (type.equalsIgnoreCase("cc") || type.equalsIgnoreCase("ip"))) {
            jpql.append("AND bi.bill.ipOpOrCc = :type ");
            params.put("type", type);
        }

        if (type != null && type.equalsIgnoreCase("op")) {
            jpql.append("AND (bi.bill.ipOpOrCc = :type OR bi.bill.ipOpOrCc IS NULL) ");
            params.put("type", type);
        }

        if (type != null && type.equalsIgnoreCase("cc")) {
            if (collectingCentre != null) {
                jpql.append("AND cc = :cc ");
                params.put("cc", collectingCentre);
            }
        } else {
            collectingCentre = null;
        }

        if (doctor != null) {
            jpql.append("AND bi.bill.referredBy = :doc ");
            params.put("doc", doctor);
        }

        if (speciality != null) {
            jpql.append("AND bi.bill.referredBy.speciality = :speci ");
            params.put("speci", speciality);
        }

        jpql.append("AND bi.bill.createdAt BETWEEN :fd AND :td ");
        jpql.append("GROUP BY bi.bill.referredBy.id, bi.bill.referredBy.person.name, cc.name ");
        jpql.append("ORDER BY bi.bill.referredBy.person.name ");

        params.put("fd", fromDate);
        params.put("td", toDate);

        referringDoctorRevenueSummaryDtos = (List<ReferringDoctorRevenueSummaryDTO>) billItemFacade
                .findLightsByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);

        // Initialize totals
        totalCount = 0.0;
        totalHosFee = 0.0;
        totalCCFee = 0.0;
        totalProFee = 0.0;
        totalDiscount = 0.0;
        totalNetTotal = 0.0;

        if (referringDoctorRevenueSummaryDtos != null) {
            for (ReferringDoctorRevenueSummaryDTO dto : referringDoctorRevenueSummaryDtos) {
                totalCount += dto.getCount() != null ? dto.getCount() : 0L;
                totalHosFee += dto.getHosFee() != null ? dto.getHosFee() : 0.0;
                totalCCFee += dto.getCcFee() != null ? dto.getCcFee() : 0.0;
                totalProFee += dto.getProFee() != null ? dto.getProFee() : 0.0;
                totalDiscount += dto.getDiscount() != null ? dto.getDiscount() : 0.0;
                totalNetTotal += dto.getNetTotal() != null ? dto.getNetTotal() : 0.0;
            }
        }
    }

    public List<ReferringDoctorRevenueDetailDTO> getReferringDoctorRevenueDetailDtos() {
        return referringDoctorRevenueDetailDtos;
    }

    public void setReferringDoctorRevenueDetailDtos(List<ReferringDoctorRevenueDetailDTO> referringDoctorRevenueDetailDtos) {
        this.referringDoctorRevenueDetailDtos = referringDoctorRevenueDetailDtos;
    }

    public List<ReferringDoctorRevenueSummaryDTO> getReferringDoctorRevenueSummaryDtos() {
        return referringDoctorRevenueSummaryDtos;
    }

    public void setReferringDoctorRevenueSummaryDtos(List<ReferringDoctorRevenueSummaryDTO> referringDoctorRevenueSummaryDtos) {
        this.referringDoctorRevenueSummaryDtos = referringDoctorRevenueSummaryDtos;
    }

    public String getReferringDoctorRevenueExportFileName() {
        StringBuilder fileName = new StringBuilder("Referring_Doctor_Revenue");

        // Add report type
        if (reportType != null && !reportType.isEmpty()) {
            fileName.append("_").append(reportType);
        }

        // Add date range
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd");
        if (fromDate != null) {
            fileName.append("_").append(sdf.format(fromDate));
        }
        if (toDate != null) {
            fileName.append("_to_").append(sdf.format(toDate));
        }

        // Add institution
        if (institution != null && institution.getName() != null) {
            fileName.append("_").append(sanitizeFileName(institution.getName()));
        }

        // Add site
        if (site != null && site.getName() != null) {
            fileName.append("_").append(sanitizeFileName(site.getName()));
        }

        // Add department
        if (department != null && department.getName() != null) {
            fileName.append("_").append(sanitizeFileName(department.getName()));
        }

        return fileName.toString();
    }

    private String sanitizeFileName(String name) {
        if (name == null) {
            return "";
        }
        // Remove or replace characters that are invalid in filenames
        return name.replaceAll("[^a-zA-Z0-9\\-_]", "_").replaceAll("_+", "_");
    }

    public List<PharmacySaleDepartmentDTO> getPharmacySaleDepartments() {
        return pharmacySaleDepartments;
    }

    public void setPharmacySaleDepartments(List<PharmacySaleDepartmentDTO> pharmacySaleDepartments) {
        this.pharmacySaleDepartments = pharmacySaleDepartments;
    }

    // Get filters for petty_cash_payment report
    private Map<String, Object> getFiltersForPettyCasgPaymentReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("From Date", fromDate != null && sdf != null ? sdf.format(fromDate) : "N/A");
        filters.put("To Date", toDate != null && sdf != null ? sdf.format(toDate) : "N/A");
        filters.put("Paid To Department", toDepartment != null ? toDepartment.getName() : "All");
        filters.put("Paid To Staff", (toStaff != null && toStaff.getPerson() != null) ? toStaff.getPerson().getName() : "All");
        filters.put("Institution", institution != null ? institution.getName() : "All Institutions");
        filters.put("Site", site != null ? site.getName() : "All Sites");
        filters.put("department", department != null ? department.getName() : "All Departments");
        filters.put("User", (webUser != null && webUser.getWebUserPerson() != null) ? webUser.getWebUserPerson().getName() : "All");

        return filters;
    }

    // Excel Export: petty_cash_payment report
    public void exportPettyCashPaymentReportToExcel() {
        if (bills == null || bills.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        response.reset();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Petty_Cash_Payment_Report_" + dates + ".xlsx");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Petty_Cash_Payment_Report.xlsx");
        }

        Map<String, Object> filters = getFiltersForPettyCasgPaymentReport();

        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {

            XSSFSheet sheet = workbook.createSheet("Petty Cash Payment Report");
            int rowIndex = 0;

            if (filters != null && !filters.isEmpty()) {
                rowIndex = pharmacyController.addMetaDataToExcelSheet(workbook, sheet, rowIndex, "Petty Cash Payment Report", filters);
            }

            // Create header row 
            Row headerRow = sheet.createRow(rowIndex++);
            headerRow.createCell(0).setCellValue("S");
            headerRow.createCell(1).setCellValue("Cashier");
            headerRow.createCell(2).setCellValue("Bill No");
            headerRow.createCell(3).setCellValue("Bill Date");
            headerRow.createCell(4).setCellValue("Document No");
            headerRow.createCell(5).setCellValue("Date");
            headerRow.createCell(6).setCellValue("For Whom");
            headerRow.createCell(7).setCellValue("Paid For");
            headerRow.createCell(8).setCellValue("Purpose");
            headerRow.createCell(9).setCellValue("Status");
            headerRow.createCell(10).setCellValue("Amount");

            SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateFormat());
            int serialNumber = 1;

            for (Bill b : bills) {
                Row dataRow = sheet.createRow(rowIndex++);
                int colIndex = 0;

                dataRow.createCell(colIndex++).setCellValue(serialNumber);
                dataRow.createCell(colIndex++).setCellValue((b.getCreater() != null && b.getCreater().getWebUserPerson() != null) ? b.getCreater().getWebUserPerson().getName() : "");

                if (b.getCancelledBill() != null) {
                    dataRow.createCell(colIndex++).setCellValue((b.getDeptId() != null) ? (b.getCancelledBill().getDeptId() != null ? (b.getDeptId() + " (Cancelled - " + b.getCancelledBill().getDeptId() + ")") : (b.getDeptId() + " (Cancelled)")) : "");
                } else if (b.getRefundedBill() != null) {
                    dataRow.createCell(colIndex++).setCellValue((b.getDeptId() != null) ? (b.getRefundedBill().getDeptId() != null ? (b.getDeptId() + " (Refunded - " + b.getRefundedBill().getDeptId() + ")") : (b.getDeptId() + " (Refunded)")) : "");
                } else {
                    dataRow.createCell(colIndex++).setCellValue(b.getDeptId() != null ? b.getDeptId() : "");
                }

                dataRow.createCell(colIndex++).setCellValue(b.getBillDate() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat()).format(b.getBillDate()) : "");
                dataRow.createCell(colIndex++).setCellValue(b.getInvoiceNumber() != null ? b.getInvoiceNumber() : "");
                dataRow.createCell(colIndex++).setCellValue(b.getBillDate() != null ? sdf.format(b.getBillDate()) : "");

                if (b.getStaff() != null) {
                    dataRow.createCell(colIndex++).setCellValue((b.getStaff().getPerson() != null && b.getStaff().getPerson().getName() != null) ? b.getStaff().getPerson().getName() : "");
                } else if (b.getPerson() != null) {
                    dataRow.createCell(colIndex++).setCellValue(b.getPerson().getName() != null ? b.getPerson().getName() : "");
                } else {
                    dataRow.createCell(colIndex++).setCellValue("");
                }

                dataRow.createCell(colIndex++).setCellValue(b.getToDepartment() != null && b.getToDepartment().getName() != null ? b.getToDepartment().getName() : "");
                dataRow.createCell(colIndex++).setCellValue(b.getComments() != null ? b.getComments() : "");
                dataRow.createCell(colIndex++).setCellValue(b.getApproveUser() != null ? "Approved" : "Not Approved");
                dataRow.createCell(colIndex++).setCellValue((0 - b.getTotal()));
                serialNumber++;
            }

            Row footerRow = sheet.createRow(rowIndex++);
            footerRow.createCell(10).setCellValue(netTotal != null ? (0 - netTotal) : 0.0);

            workbook.write(out);
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Error exporting Petty Cash Payment Report to Excel", e);
        }
    }

    // PDF Export: petty_cash_payment report
    public void exportPettyCashPaymentReportToPDF() {
        if (bills == null || bills.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();

        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());
        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Petty_Cash_Payment_Report_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Petty_Cash_Payment_Report.pdf");
        }

        SimpleDateFormat sdf1 = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateFormat());
        SimpleDateFormat sdf2 = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            if (sessionController.getInstitution() != null && sessionController.getInstitution().getName() != null) {
                document.add(new Paragraph(sessionController.getInstitution().getName(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            }
            document.add(new Paragraph("Petty Cash Payment Report", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            document.add(new Paragraph("Date: " + sdf2.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            int columnCount = 11;

            Map<String, Object> filters = getFiltersForPettyCasgPaymentReport();

            PdfPTable infoTable = createInfoTable(filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            PdfPTable table = new PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            columnWidths = new float[]{1f, 4f, 6f, 3f, 4f, 4f, 5f, 4f, 4f, 3f, 4f};
            headers = new String[]{"S", "Cashier", "Bill No", "Bill Date", "Document No", "Date", "For Whom", "Paid For", "Purpose", "Status", "Amount"};

            table.setWidths(columnWidths);
            java.awt.Color lightGray = new java.awt.Color(192, 192, 192);
            com.lowagie.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 8);

            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(header, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8)));
                cell.setBackgroundColor(lightGray);
                table.addCell(cell);
            }

            int serialNo = 1;
            for (Bill b : bills) {
                addPdfTextCell(table, String.valueOf(serialNo++), normalFont, null, Element.ALIGN_RIGHT);
                addPdfTextCell(table, ((b.getCreater() != null && b.getCreater().getWebUserPerson() != null) ? b.getCreater().getWebUserPerson().getName() : ""), normalFont, null, Element.ALIGN_LEFT);

                String deptInfo = "";
                if (b.getCancelledBill() != null) {
                    deptInfo = (b.getDeptId() != null) ? (b.getCancelledBill().getDeptId() != null ? (b.getDeptId() + "\n(Cancelled - " + b.getCancelledBill().getDeptId() + ")") : (b.getDeptId() + "\n(Cancelled)")) : "";
                } else if (b.getRefundedBill() != null) {
                    deptInfo = (b.getDeptId() != null) ? (b.getRefundedBill().getDeptId() != null ? (b.getDeptId() + "\n(Refunded - " + b.getRefundedBill().getDeptId() + ")") : (b.getDeptId() + "\n(Refunded)")) : "";
                } else {
                    deptInfo = b.getDeptId() != null ? b.getDeptId() : "";
                }
                addPdfTextCell(table, deptInfo, normalFont, null, Element.ALIGN_LEFT);

                addPdfTextCell(table, b.getBillDate() != null ? sdf2.format(b.getBillDate()) : "", normalFont, null, Element.ALIGN_LEFT);
                addPdfTextCell(table, b.getInvoiceNumber() != null ? b.getInvoiceNumber() : "", normalFont, null, Element.ALIGN_LEFT);
                addPdfTextCell(table, b.getBillDate() != null ? sdf1.format(b.getBillDate()) : "", normalFont, null, Element.ALIGN_LEFT);

                String forWhom = "";
                if (b.getStaff() != null) {
                    forWhom = (b.getStaff().getPerson() != null && b.getStaff().getPerson().getName() != null) ? b.getStaff().getPerson().getName() : "";
                } else if (b.getPerson() != null) {
                    forWhom = b.getPerson().getName() != null ? b.getPerson().getName() : "";
                }
                addPdfTextCell(table, forWhom, normalFont, null, Element.ALIGN_LEFT);

                addPdfTextCell(table, b.getToDepartment() != null && b.getToDepartment().getName() != null ? b.getToDepartment().getName() : "", normalFont, null, Element.ALIGN_LEFT);
                addPdfTextCell(table, b.getComments() != null ? b.getComments() : "", normalFont, null, Element.ALIGN_LEFT);
                addPdfTextCell(table, b.getApproveUser() != null ? "Approved" : "Not Approved", normalFont, null, Element.ALIGN_LEFT);
                addPdfNumberCell(table, (0 - b.getTotal()), normalFont, null);
            }

            PdfPCell totalCell = new PdfPCell(new Phrase(""));
            totalCell.setColspan(columnCount - 1);
            totalCell.setBackgroundColor(lightGray);
            table.addCell(totalCell);
            addPdfNumberCell(table, netTotal != null ? (0 - netTotal) : 0.0, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), lightGray);

            document.add(table);
            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Error exporting Petty Cash Payment Report to PDF", e);
        }
    }

    private Map<String, Object> getFiltersForDebtorSettlementReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("From Date", fromDate != null ? sdf.format(fromDate) : "N/A");
        filters.put("To Date", toDate != null ? sdf.format(toDate) : "N/A");
        filters.put("Credit Company", institution != null ? institution.getName() : "All");
        filters.put("Settlement Status", selectedVoucherStatusOnDebtorSettlement != null ? selectedVoucherStatusOnDebtorSettlement : "All");
        return filters;
    }

    public void exportDebtorSettlementReportToPdf() {
        if (billItems == null || billItems.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        response.reset();

        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());
        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=Debtor_Settlement_Report_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=Debtor_Settlement_Report.pdf");
        }

        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            if (sessionController.getInstitution() != null && sessionController.getInstitution().getName() != null) {
                document.add(new Paragraph(sessionController.getInstitution().getName(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            }
            document.add(new Paragraph("Debtor Settlement Report", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            document.add(new Paragraph("Date: " + sdf.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            PdfPTable infoTable = createInfoTable(getFiltersForDebtorSettlementReport());
            if (infoTable != null) {
                document.add(infoTable);
            }

            int columnCount = 12;
            PdfPTable table = new PdfPTable(columnCount);
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            table.setWidths(new float[]{1f, 5f, 4f, 3f, 3f, 3f, 3f, 4f, 3f, 3f, 4f, 4f});
            String[] headers = new String[]{"S", "Credit Company", "Voucher No", "Voucher Amount", "Adjusted Amount", "Balance Amount",
                "Payment Method", "Narration", "Voucher Status", "Settlement Status", "Created By", "Approved By"};

            java.awt.Color lightGray = new java.awt.Color(192, 192, 192);
            com.lowagie.text.Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
            com.lowagie.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 8);

            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(header, headerFont));
                cell.setBackgroundColor(lightGray);
                table.addCell(cell);
            }

            int serialNo = 1;
            for (BillItem bi : billItems) {
                Bill b = bi.getBill();
                if (b == null) {
                    continue;
                }
                Bill cancelledBill = b.isCancelled() ? b.getCancelledBill() : null;

                addPdfTextCell(table, String.valueOf(serialNo++), normalFont, null, Element.ALIGN_RIGHT);
                addPdfTextCell(table, b.getFromInstitution() != null ? b.getFromInstitution().getName() : "", normalFont, null, Element.ALIGN_LEFT);

                String voucherNo = b.getDeptId() != null ? b.getDeptId() : "";
                if (cancelledBill != null && cancelledBill.getDeptId() != null) {
                    voucherNo += "\n(Cancelled - " + cancelledBill.getDeptId() + ")";
                }
                addPdfTextCell(table, voucherNo, normalFont, null, Element.ALIGN_LEFT);

                addPdfNumberCell(table, b.getTotal(), normalFont, null);
                addPdfNumberCell(table, b.getAdjustedTotal(), normalFont, null);
                addPdfNumberCell(table, b.getNetTotal(), normalFont, null);
                addPdfTextCell(table, b.getPaymentMethod() != null ? b.getPaymentMethod().getLabel() : "", normalFont, null, Element.ALIGN_LEFT);

                String narration = bi.getReferenceBill() != null && bi.getReferenceBill().getDeptId() != null ? bi.getReferenceBill().getDeptId() : "";
                if (cancelledBill != null && cancelledBill.getDeptId() != null) {
                    narration += "\nCancelled by " + cancelledBill.getDeptId();
                }
                addPdfTextCell(table, narration, normalFont, null, Element.ALIGN_LEFT);

                addPdfTextCell(table, b.getApproveUser() != null ? "Approved" : "Not Approved", normalFont, null, Element.ALIGN_LEFT);
                addPdfTextCell(table, classifyVoucherSettlementStatus(bi), normalFont, null, Element.ALIGN_LEFT);

                String createdBy = b.getCreater() != null && b.getCreater().getName() != null ? b.getCreater().getName() : "";
                if (cancelledBill != null && cancelledBill.getCreater() != null && cancelledBill.getCreater().getName() != null) {
                    createdBy += "\nCancelled by " + cancelledBill.getCreater().getName();
                }
                addPdfTextCell(table, createdBy, normalFont, null, Element.ALIGN_LEFT);
                addPdfTextCell(table, b.getApproveUser() != null && b.getApproveUser().getName() != null ? b.getApproveUser().getName() : "", normalFont, null, Element.ALIGN_LEFT);
            }

            PdfPCell totalLabel = new PdfPCell(new Phrase("Net Total", headerFont));
            totalLabel.setColspan(3);
            totalLabel.setBackgroundColor(lightGray);
            table.addCell(totalLabel);
            addPdfNumberCell(table, netTotal, headerFont, lightGray);
            PdfPCell totalFiller = new PdfPCell(new Phrase(""));
            totalFiller.setColspan(columnCount - 4);
            totalFiller.setBackgroundColor(lightGray);
            table.addCell(totalFiller);

            document.add(table);

            String generatedBy = sessionController.getLoggedUser() != null && sessionController.getLoggedUser().getName() != null
                    ? sessionController.getLoggedUser().getName() : "";
            document.add(new Paragraph("Generated by " + generatedBy + " @ " + sdf.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 8)));

            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Error exporting Debtor Settlement Report to PDF", e);
        }
    }

    private PdfPTable createInfoTable(Map<String, Object> filters) {
        if (filters != null && !filters.isEmpty()) {
            PdfPTable infoTable = new PdfPTable(11);
            infoTable.setWidthPercentage(100);
            infoTable.setSpacingAfter(10);
            float[] infoColumnWidths = new float[]{1.5f, 2f, 0.1f, 1.5f, 2f, 0.1f, 1.5f, 2f, 0.1f, 1.5f, 2f};
            infoTable.setWidths(infoColumnWidths);
            com.lowagie.text.Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
            com.lowagie.text.Font valueFont = FontFactory.getFont(FontFactory.HELVETICA, 8);

            int pairsInRow = 0;
            for (Map.Entry<String, Object> filter : filters.entrySet()) {
                addPdfTextCell(infoTable, filter.getKey(), labelFont, null, Element.ALIGN_LEFT);
                addPdfTextCell(infoTable, (filter.getValue() != null ? filter.getValue().toString() : ""), valueFont, null, Element.ALIGN_LEFT);

                pairsInRow++;
                if (pairsInRow < 4) {
                    PdfPCell spacer = new PdfPCell(new Phrase(""));
                    infoTable.addCell(spacer);
                }
                if (pairsInRow == 4) {
                    pairsInRow = 0;
                }
            }
            if (pairsInRow > 0) {
                int remainingPairs = 4 - pairsInRow;
                for (int i = 0; i < remainingPairs; i++) {
                    infoTable.addCell(new PdfPCell(new Phrase("")));
                    infoTable.addCell(new PdfPCell(new Phrase("")));

                    if (i < remainingPairs - 1) {
                        infoTable.addCell(new PdfPCell(new Phrase("")));
                    }
                }
            }
            return infoTable;
        }
        return null;
    }

    // PostProcessor for bill_wise_item_movement_report excel export
    public void postProcessBillWiseItemMovementReportExcel(Object document) {
        if (document == null) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Document is null in postProcessBillWiseItemMovementReportExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(ReportController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "Bill Wise Item Movement Report");
        sheet.shiftRows(0, sheet.getLastRowNum(), 7);

        Map<String, Object> filters = getFiltersForBillWiseItemMovementReport();

        if (filters != null && !filters.isEmpty()) {
            pharmacyController.addMetaDataToExcelSheet(workbook, sheet, 0, "Bill Wise Item Movement Report", filters);
        }
    }

    public String getBillWiseItemMovementReportFileName() {
        StringBuilder fileName = new StringBuilder("Bill_Wise_Item_Movement_Report");

        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());
        if (dates != null && !dates.isEmpty()) {
            fileName.append("_").append(dates);
        }

        return fileName.toString();
    }

    // Filters for bill_wise_item_movement_report
    private Map<String, Object> getFiltersForBillWiseItemMovementReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("From Date", fromDate != null ? sdf.format(fromDate) : "N/A");
        filters.put("To Date", toDate != null ? sdf.format(toDate) : "N/A");
        filters.put("Institution", institution != null ? institution.getName() : "All Institutions");
        filters.put("Site", site != null ? site.getName() : "All Sites");
        filters.put("Department", department != null ? department.getName() : "All Departments");
        filters.put("To Institutions", toInstitution != null ? toInstitution.getName() : "All Institutions");
        filters.put("To Departments", toDepartment != null ? toDepartment.getName() : "All Departments");
        filters.put("Patient MRN", phn != null ? phn : "All");
        filters.put("Category", category != null ? category.getName() : "All");
        filters.put("Item", item != null ? item.getName() : "All");
        return filters;
    }

}
