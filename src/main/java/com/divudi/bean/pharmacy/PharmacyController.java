/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Consultant (Health Informatics)
 * (94) 71 5812399
 * buddhika.ari@gmail.com
 *
 */
package com.divudi.bean.pharmacy;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.ItemController;
import com.divudi.bean.common.ReportTimerController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.*;
import com.divudi.core.data.dataStructure.DepartmentSale;
import com.divudi.core.data.dataStructure.DepartmentStock;
import com.divudi.core.data.dataStructure.InstitutionSale;
import com.divudi.core.data.dataStructure.InstitutionStock;
import com.divudi.core.data.dataStructure.ItemQuantityAndValues;
import com.divudi.core.data.dataStructure.ItemTransactionSummeryRow;
import com.divudi.core.data.dataStructure.StockAverage;

import com.divudi.core.data.reports.InventoryReports;
import com.divudi.core.entity.*;
import com.divudi.core.entity.pharmacy.*;
import com.divudi.core.facade.*;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.dataStructure.CategoryWithItem;
import com.divudi.core.data.dataStructure.PharmacySummery;
import com.divudi.core.data.dto.AmpDto;
import com.divudi.core.data.dto.ConsumptionBillDto;
import com.divudi.core.data.dto.ConsumptionBillItemDto;
import com.divudi.core.data.dto.ConsumptionCategoryItemDto;
import com.divudi.core.data.dto.DepartmentSaleIssueDTO;
import com.divudi.core.data.dto.PharmacyDepartmentWiseSaleDTO;
import com.divudi.core.data.dto.PharmacyDepartmentWiseSaleGroupDTO;
import com.divudi.core.data.dto.PharmacyGrnItemDTO;
import com.divudi.core.data.dto.BeforeStockTakingDTO;
import com.divudi.core.data.dto.PharmacyGrnReturnItemDTO;
import com.divudi.core.data.dto.PharmacyItemPurchaseDTO;
import com.divudi.core.data.dto.PharmacySaleByBillTypeDTO;
import com.divudi.core.data.dto.StockTransferDetailRowDTO;
import com.divudi.core.data.table.String1Value1;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.light.pharmacy.PharmaceuticalItemLight;
import com.divudi.ejb.PharmacyBean;
import com.divudi.ejb.PharmacyService;
import com.divudi.service.BillService;
import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
//import com.itextpdf.text.Font;
import com.itextpdf.text.FontFactory;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.OutputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.application.FacesMessage;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import javax.servlet.http.HttpServletResponse;
import javax.annotation.PostConstruct;
import com.divudi.bean.common.PageMetadataRegistry;
import com.divudi.core.data.admin.ConfigOptionInfo;
import com.divudi.core.data.admin.PageMetadata;
import com.divudi.core.data.admin.PrivilegeInfo;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFRow;

/**
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class PharmacyController implements Serializable {

    // <editor-fold defaultstate="collapsed" desc="Controllers">
    @Inject
    private SessionController sessionController;
    @Inject
    private AmpController ampController;
    @Inject
    private com.divudi.bean.store.StoreAmpController storeAmpController;
    @Inject
    private com.divudi.bean.lab.LabAmpController labAmpController;
    @Inject
    private com.divudi.bean.store.StoreVtmController storeVtmController;
    @Inject
    private com.divudi.bean.lab.LabVtmController labVtmController;
    @Inject
    private com.divudi.bean.store.StoreAtmController storeAtmController;
    @Inject
    private com.divudi.bean.lab.LabAtmController labAtmController;
    @Inject
    private com.divudi.bean.store.StoreVmpController storeVmpController;
    @Inject
    private com.divudi.bean.lab.LabVmpController labVmpController;
    @Inject
    VtmController vtmController;
    @Inject
    AtmController atmController;
    @Inject
    ManufacturerController manufaturerController;
    @Inject
    ImporterController importerController;
    @Inject
    DiscardCategoryController discardCategoryController;
    @Inject
    VmpController vmpController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    PharmacyErrorChecking pharmacyErrorChecking;
    @Inject
    PageMetadataRegistry pageMetadataRegistry;
    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="EJBs">
    @EJB
    BillService billService;
    @EJB
    ItemFacade itemFacade;
    @EJB
    VtmFacade vtmFacade;
    @EJB
    AtmFacade atmFacade;
    @EJB
    VmpFacade vmpFacade;
    @EJB
    AmpFacade ampFacade;
    @EJB
    VmppFacade vmppFacade;
    @EJB
    AmppFacade amppFacade;
    @EJB
    PharmaceuticalItemFacade piFacade;
    @EJB
    private DepartmentFacade departmentFacade;
    @EJB
    private StockFacade stockFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private ItemBatchFacade itemBatchFacade;
    @EJB
    private ReportTimerController reportTimerController;

    @EJB
    private PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade;

    @EJB
    PharmacyBean pharmacyBean;

    @EJB
    PharmacyService pharmacyService;

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Class Variables">
    private static final long serialVersionUID = 1L;
    private int pharmacyAdminIndex;
    private int pharmacySummaryIndex;
    private int pharmacyHistoryIndex;

    private Item pharmacyItem;
    boolean hasSale;
    boolean hasWholesale;
    boolean hasInward;
    boolean hasIssue;
    boolean hasTransferOut;
    boolean hasPurchase;
    boolean hasTransferIn;
    ////////
    //List<DepartmentStock> departmentStocks;
    private List<DepartmentSale> departmentSale;
    private List<BillItem> grns;
    private List<com.divudi.core.data.dto.PendingGrnDisplayDTO> pendingGrns;
    private List<com.divudi.core.data.dto.PharmacyGrnItemDTO> grnDtos;
    private List<com.divudi.core.data.dto.PharmacyGrnReturnItemDTO> grnReturnDtos;
    private List<BillItem> pos;
    private List<com.divudi.core.data.dto.PharmacyItemPoDTO> poDtos;
    private List<com.divudi.core.data.dto.PharmacyItemPoDTO> pendingPoDtos;
    private List<BillItem> directPurchase;
    private List<PharmacyItemPurchaseDTO> directPurchaseDtos;
    private List<Bill> bills;
    // GRN Summary Report "Stock Amount" column — bill.id -> summed BillItemFinanceDetails.valueAtPurchaseRate. See #23170.
    private Map<Long, BigDecimal> grnStockAmountsByBillId;
    List<ItemTransactionSummeryRow> itemTransactionSummeryRows;
    private int managePharamcyReportIndex = -1;
    double persentage;
    Category category;
    private DosageForm dosageForm;

    private PharmaceuticalItemLight selectedLight;
    private List<PharmaceuticalItemLight> selectedLights;
    private List<PharmaceuticalItemLight> allLights;

    private List<Atm> atms;
    private List<Vtm> vtms;
    private List<Vmp> vmps;
    private List<Amp> amps;
    private List<Vmpp> vmpps;
    private List<Ampp> ampps;

    private List<Atm> atmsSelected;
    private List<Vtm> vtmsSelected;
    private List<Vmp> vmpsSelected;
    private List<Amp> ampsSelected;
    private List<Vmpp> vmppsSelected;
    private List<Ampp> amppsSelected;

    private List<Amp> filteredAmps;

    // DTO properties for improved performance
    private List<com.divudi.core.data.dto.AmpDto> ampDtos;
    private List<com.divudi.core.data.dto.AmpDto> ampDtosSelected;
    private List<com.divudi.core.data.dto.AmpDto> filteredAmpDtos;

    private Atm atm;
    private Vtm vtm;
    private Vmp vmp;
    private Amp amp;
    private AmpDto selectedAmpDto;
    private Vmpp vmpp;
    private Ampp ampp;

    private Date fromDate;
    private Date toDate;
    private Department department;
    private Department dept;
    private Department fromDepartment;
    private Department toDepartment;
    private Institution site;
    private Institution toInstitution;
    private Institution fromInstitution;
    private PaymentMethod paymentMethod;
    private String reportType;
    // Purchase-type filter for the GRN Summary Report page (grn_summary_report.xhtml).
    // "grn" = GRNs + GRN cancellations, "direct" = Direct Purchases + their cancellations,
    // "grnReturn" = GRN Returns, "directReturn" = Direct Purchase Returns,
    // null/unset = all of them. Issues #22984, #24107.
    private String purchaseType;
    private double totalCreditPurchaseValue;
    private double totalCashPurchaseValue;
    private double totalCashCostValue;
    private double totalCreditCostValue;
    private double totalPurchase;
    private List<String1Value1> data;
    private double totalSaleValue;
    private double totalCreditSaleValue;
    private double totalCashSaleValue;
    private double totalCostValue;
    private double totalRetailValue;
    private double totalNetTotal;
    private double totalCashNetTotal;
    private double totalCreditNetTotal;
    private double totalGrnNetTotal;
    private double totalGrnNetTotalAbsolute;
    private double totalReturnAmount;
    private double totalActualNetValue;
    private double totalNetValueAdjustment;
    private double billTablePurchaseTotal;
    private double billTableRetailTotal;
    private double billTableCostTotal;
    private Item item;
    private List<BillItem> billItems;
    private List<PharmacyRow> pharmacyRows;
    private List<PharmacySummery> departmentSummaries;
    private List<CategoryWithItem> issueDepartmentCategoryWiseItems;
    private List<DepartmentCategoryWiseItems> resultsList;
    private Map<String, List<StockTransferDetailRowDTO>> departmentWiseRows;
    private Map<String, Double[]> departmentTotalsMap;
    private List<TransferBreakdownGroup> transferBreakdownGroups;
    private TransferBreakdownTotals transferBreakdownTotals;
    private String breakdownPrimaryColumnLabel;

    private String transferType;
    private Institution fromSite;
    private Institution toSite;

    private List<DepartmentWiseBill> departmentWiseBillList;
    private List<Stock> stockList;
    private double qty;

    private MeasurementUnit issueUnit;

    private Map<String, Map<String, Double[]>> departmentTotals = new HashMap<>();
    private Map<String, Double[]> pharmacyTotals = new HashMap<>();
    private Map<String, Map<String, List<DepartmentCategoryWiseItems>>> departmentCategoryMap = new HashMap<>();

    // </editor-fold>
    @PostConstruct
    public void init() {
        registerPageMetadata();
    }

    /**
     * Register page metadata for the admin configuration interface 🚨 CRITICAL:
     * Use ONLY the core ConfigOptionInfo class from com.divudi.core.data.admin
     */
    private void registerPageMetadata() {
        if (pageMetadataRegistry == null) {
            return;
        }

        PageMetadata metadata = new PageMetadata();
        metadata.setPagePath("pharmacy/pharmacy_analytics");
        metadata.setPageName("Pharmacy Analytics Dashboard");
        metadata.setDescription("Central dashboard for pharmacy analytics, reports and business intelligence");
        metadata.setControllerClass("PharmacyController");

        // Tab Visibility Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Summary Reports Tab",
                "Controls visibility of the Summary Reports tab section",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Financial Reports Tab",
                "Controls visibility of the Financial Reports tab section",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Stock Reports Tab",
                "Controls visibility of the Stock Reports tab section",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Item Reports Tab",
                "Controls visibility of the Item Reports tab section",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Movement Reports Tab",
                "Controls visibility of the Movement Reports tab section",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Retail Sale Reports Tab",
                "Controls visibility of the Retail Sale Reports tab section",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Wholesale Reports Tab",
                "Controls visibility of the Wholesale Reports tab section",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Inpatient Reports Tab",
                "Controls visibility of the Inpatient Reports tab section",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Procurement Reports Tab",
                "Controls visibility of the Procurement Reports tab section",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Disbursement Reports Tab",
                "Controls visibility of the Disbursement Reports tab section",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Adjustment Reports Tab",
                "Controls visibility of the Adjustment Reports tab section",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Analytics Disposal Reports Tab",
                "Controls visibility of the Disposal Reports tab section",
                OptionScope.APPLICATION
        ));

        // Summary Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Income Report",
                "Controls visibility of Pharmacy Income Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Income and Cost",
                "Controls visibility of Pharmacy Income and Cost report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Daily Stock Values",
                "Controls visibility of Daily Stock Values report buttons",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Bill Types",
                "Controls visibility of Bill Types report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Pharmacy Analytics - Show F 9B Report",
            "Controls visibility of F 9B Pharmacy Composite Report button",
            OptionScope.APPLICATION
        ));

        // Financial Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Cash In/Out Report",
                "Controls visibility of Cash In/Out Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Cashier Report",
                "Controls visibility of Cashier Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Cashier Summary",
                "Controls visibility of Cashier Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show All Cashier Report",
                "Controls visibility of All Cashier Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show All Cashier Summary",
                "Controls visibility of All Cashier Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Cashier Detailed Report by Department",
                "Controls visibility of Cashier Detailed Report by Department button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Sale Summary",
                "Controls visibility of Pharmacy Sale Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Sale Summary Date",
                "Controls visibility of Pharmacy Sale Summary Date button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show All Department Sale Summary",
                "Controls visibility of All Department Sale Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Sale Summary - By Bill Type",
                "Controls visibility of Sale Summary - By Bill Type button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Sale Summary - By Payment Method",
                "Controls visibility of Sale Summary - By Payment Method button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Sale Summary - By Payment Method (By Bill)",
                "Controls visibility of Sale Summary - By Payment Method (By Bill) button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock Overview Report",
                "Controls visibility of Stock Overview Report button",
                OptionScope.APPLICATION
        ));

        // Stock Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock Report by Batch",
                "Controls visibility of Stock Report by Batch buttons (default: true)",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock Report by Item",
                "Controls visibility of Stock Report by Item buttons",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock Report by Expiry",
                "Controls visibility of Stock Report by Expiry button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show All Staff Stock",
                "Controls visibility of All Staff Stock button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Expiring Stock Report by Batch",
                "Controls visibility of Expiring Stock Report by Batch button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Zero Stock Item Report",
                "Controls visibility of Zero Stock Item Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Suppliers Expiring Stocks",
                "Controls visibility of Suppliers Expiring Stocks button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock Report by Item - Order by VMP",
                "Controls visibility of Stock Report by Item - Order by VMP button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock Report by Product",
                "Controls visibility of Stock Report by Product button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock Report of Single Product",
                "Controls visibility of Stock Report of Single Product button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Supplier Stock Report",
                "Controls visibility of Supplier Stock Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Suppliers Stock Summary",
                "Controls visibility of Suppliers Stock Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Category Stock Report",
                "Controls visibility of Category Stock Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Category Stock Summary",
                "Controls visibility of Category Stock Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock History",
                "Controls visibility of Stock History button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Before Stock Taking Report",
                "Controls visibility of Before Stock Taking Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show After Stock Taking Report",
                "Controls visibility of After Stock Taking Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock Taking Report(New)",
                "Controls visibility of Stock Taking Report(New) button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock With Movement",
                "Controls visibility of Stock With Movement button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock Summary (with Suppliers)",
                "Controls visibility of Stock Summary (with Suppliers) button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock Report (with Suppliers)",
                "Controls visibility of Stock Report (with Suppliers) button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Stock Report by Batch for Export",
                "Controls visibility of Stock Report by Batch for Export button",
                OptionScope.APPLICATION
        ));

        // Item Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Bin Card",
                "Controls visibility of Bin Card button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Item Bin Card",
                "Controls visibility of Item Bin Card button (default: true)",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Batch Bin Card",
                "Controls visibility of Batch Bin Card button (default: true)",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Items (AMP) List",
                "Controls visibility of Items (AMP) List button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Medicine (VTM,ATM,VMP,AMP,VMPP and AMPP) List",
                "Controls visibility of Medicine (VTM,ATM,VMP,AMP,VMPP and AMPP) List button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Single Items Summary",
                "Controls visibility of Single Item Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show All Items Summary",
                "Controls visibility of All Items Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Items Without Distributor",
                "Controls visibility of Items Without Distributor button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Items With Suppliers and Prices",
                "Controls visibility of Items With Suppliers and Prices button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Items With Distributor",
                "Controls visibility of Items With Distributor button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Items With Multiple Distributor(Items Only)",
                "Controls visibility of Items With Multiple Distributor(Items Only) button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Item With Multiple Distributor",
                "Controls visibility of Item With Multiple Distributor button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show ROL and ROQ Management",
                "Controls visibility of ROL and ROQ Management button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Reorder Analysis",
                "Controls visibility of Reorder Analysis button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Movement Report Stock By Date",
                "Controls visibility of Movement Report Stock By Date button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Movement Report Stock By Date - By Batch",
                "Controls visibility of Movement Report Stock By Date - By Batch button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy All Report",
                "Controls visibility of Pharmacy All Report button",
                OptionScope.APPLICATION
        ));

        // Movement Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Movement Out by Sale, Issue, and Consumption with Current Stock Report",
                "Controls visibility of Movement Out by Sale, Issue, and Consumption with Current Stock Report button",
                OptionScope.APPLICATION
        ));

        // Retail Sale Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Sale Report",
                "Controls visibility of Sale Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Prescription Report",
                "Controls visibility of Prescription Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Institution Item Movement",
                "Controls visibility of Institution Item Movement button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Fast Moving",
                "Controls visibility of Fast Moving button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Slow Moving",
                "Controls visibility of Slow Moving button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Non Moving",
                "Controls visibility of Non Moving button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Prescription Summary",
                "Controls visibility of Prescription Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Referring Doctor Wise Sale Report",
                "Controls visibility of Referring Doctor Wise Sale Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Presciption List",
                "Controls visibility of Presciption List button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show List of Pharmacy Bills",
                "Controls visibility of List of Pharmacy Bills button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Retail Sale Bill List",
                "Controls visibility of Retail Sale Bill List button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Sale Detail - By Bill",
                "Controls visibility of Sale Detail - By Bill button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Sale Detail - By Bill Items",
                "Controls visibility of Sale Detail - By Bill Items button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Sale Detail - By Discount Scheme",
                "Controls visibility of Sale Detail - By Discount Scheme button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Sale Summary By Discount Scheme Summary",
                "Controls visibility of Sale Summary By Discount Scheme Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Sale Detail - By Payment Method",
                "Controls visibility of Sale Detail - By Payment Method button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Sale Report",
                "Controls visibility of Pharmacy Sale Report button",
                OptionScope.APPLICATION
        ));

        // Wholesale Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Wholesale Report",
                "Controls visibility of Pharmacy Wholesale Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Wholesale Credit Bills",
                "Controls visibility of Pharmacy Wholesale Credit Bills button",
                OptionScope.APPLICATION
        ));

        // Inpatient Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show BHT Issue - By Bill",
                "Controls visibility of BHT Issue - By Bill button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show BHT Issue - By Bill Item",
                "Controls visibility of BHT Issue - By Bill Item button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show BHT Issue - By Item",
                "Controls visibility of BHT Issue - By Item button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show BHT Issue - Staff",
                "Controls visibility of BHT Issue - Staff button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show BHT Issue With Margin Report",
                "Controls visibility of BHT Issue With Margin Report button",
                OptionScope.APPLICATION
        ));

        // Procurement Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Procurement Report",
                "Controls visibility of Pharmacy Procurement Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show GRN Summary",
                "Controls visibility of GRN Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Department Stock By Batch",
                "Controls visibility of Department Stock By Batch button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Purchase Orders Not Approved",
                "Controls visibility of the Purchase Order Status report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Department Stock By Batch to Upload",
                "Controls visibility of Department Stock By Batch to Upload button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Item-wise Procurement",
                "Controls visibility of Item-wise Procurement button (default: true)",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Purcharse Bill with Supplier",
                "Controls visibility of Purcharse Bill with Supplier button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy GRN Report",
                "Controls visibility of Pharmacy GRN Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy GRN and purchase Report",
                "Controls visibility of Pharmacy GRN and purchase Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show GRN Purchase Items by Supplier",
                "Controls visibility of GRN Purchase Items by Supplier button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show GRN Summary By Supplier",
                "Controls visibility of GRN Summary By Supplier button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show GRN Bill Item Report",
                "Controls visibility of GRN Bill Item Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show GRN Registry",
                "Controls visibility of GRN Registry button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show GRN Return List",
                "Controls visibility of GRN Return List button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Purchase Order Summary",
                "Controls visibility of Purchase Order Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Purchase Bills by Department",
                "Controls visibility of Purchase Bills by Department button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Purchase Summary By Supplier",
                "Controls visibility of Purchase Summary By Supplier button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Purchase Summary (Credit / Cash )",
                "Controls visibility of Purchase Summary (Credit / Cash ) button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Purchase and GRN Summary (Credit / Cash )",
                "Controls visibility of Purchase and GRN Summary (Credit / Cash ) button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Purchase Summary By Supplier (Credit / Cash)",
                "Controls visibility of Purchase Summary By Supplier (Credit / Cash) button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show GRN Payment Summary",
                "Controls visibility of GRN Payment Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show GRN Payment Summary By Supplier",
                "Controls visibility of GRN Payment Summary By Supplier button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Pharmacy Return Without Traising",
                "Controls visibility of Pharmacy Return Without Traising button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Procurement Bill Item List",
                "Controls visibility of Procurement Bill Item List button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Donation Bills",
                "Controls visibility of Donation Bills button (default: true, requires PharmacyDonation privilege)",
                OptionScope.APPLICATION
        ));

        // Disbursement Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Transfer Issue By Bill Item",
                "Controls visibility of Transfer Issue By Bill Item button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Transfer Issue by Bill",
                "Controls visibility of Transfer Issue by Bill button (default: true)",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Transfer Issue by Bill Summary",
                "Controls visibility of Transfer Issue by Bill Summary button (default: true)",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Transfer Receive By Bill Item",
                "Controls visibility of Transfer Receive By Bill Item button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Transfer Receive by Bill",
                "Controls visibility of Transfer Receive by Bill button (default: true)",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Transfer Receive by Bill Summary",
                "Controls visibility of Transfer Receive by Bill Summary button (default: true)",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Report Transfer Issued not Recieved",
                "Controls visibility of Report Transfer Issued not Recieved button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Staff Stock Report",
                "Controls visibility of Staff Stock Report button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Transfer Report Summary",
                "Controls visibility of Transfer Report Summary button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Transfer Issue Summary Report By Date",
                "Controls visibility of Transfer Issue Summary Report By Date button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Transfer Receive Vs BHT Issue Quntity Totals By Item",
                "Controls visibility of Transfer Receive Vs BHT Issue Quntity Totals By Item button",
                OptionScope.APPLICATION
        ));

        // Adjustment Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Item-vice adjustments",
                "Controls visibility of Item-wise adjustments button (default: true)",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Expiry adjustments",
                "Controls visibility of Expiry adjustments button (default: true)",
                OptionScope.APPLICATION
        ));

        // Disposal Reports Configuration Options
        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Unit Issue by bill",
                "Controls visibility of Unit Issue by bill button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Unit Issue by Department",
                "Controls visibility of Unit Issue by Department button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Unit Issue by Item (Batch)",
                "Controls visibility of Unit Issue by Item (Batch) button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Analytics - Show Unit Issue by Item",
                "Controls visibility of Unit Issue by Item button",
                OptionScope.APPLICATION
        ));

        // Privileges
        metadata.addPrivilege(new PrivilegeInfo(
                "Admin",
                "Administrative access to system configuration and settings",
                "Line 15: Config button visibility"
        ));

        metadata.addPrivilege(new PrivilegeInfo(
                "Developers",
                "Developer access to development and debugging features",
                "Line 215: Developer-only Stock Report by Batch section visibility"
        ));

        metadata.addPrivilege(new PrivilegeInfo(
                "PharmacyDonation",
                "Access to pharmacy donation management and reports",
                "Line 411: Donation Bills button requires this privilege"
        ));

        // Register the metadata
        pageMetadataRegistry.registerPage(metadata);
    }

    // <editor-fold defaultstate="collapsed" desc="Methods - Fill Data">
    public void fillDetails() {
        createStocksDto();
        createDepartmentSaleDto();
        createWholeSaleByBillTypeDto();
        createDepartmentWiseSaleDtos();
        createBatchDetailsDto();  // Add batch details with expiry information
        createInstitutionBhtIssue(); // TODO: Fix this
        createDepartmentSaleIssueDto();
        createDepartmentTransferIssueDto();
        createDepartmentTransferReceiveDto();
        createDepartmentDisposeIssueDto();
        createPendingGrnTable();
        createGrnTable();
        createGrnReturnTable();
        createPoTableDto();
        createPendingPoDto();
        createDirectPurchaseTableDto();

    }

    private void fillVtms() {
        String j = "select i "
                + " from Vtm i "
                + " where i.retired != true "
                + " order by i.name";
        vtms = vtmFacade.findByJpql(j);
    }

    private void fillAtms() {
        String j = "select i "
                + " from Atm i "
                + " where i.retired != true "
                + " order by i.name";
        atms = atmFacade.findByJpql(j);
    }

    private void fillVmps() {
        String j = "select i "
                + " from Vmp i "
                + " where i.retired != true "
                + " order by i.name";
        vmps = vmpFacade.findByJpql(j);
    }

    private void fillAmps() {
        String j = "select i "
                + " from Amp i "
                + " where i.retired != true "
                + " order by i.name";
        amps = ampFacade.findByJpql(j);
    }

    /**
     * Fill AMPs using DTO for improved performance Uses direct DTO query to
     * avoid loading full entity graph
     */
    public void fillAmpsDto() {
        String jpql = "SELECT new com.divudi.core.data.dto.AmpDto("
                + "a.id, "
                + "a.name, "
                + "a.category.id, "
                + "a.category.name, "
                + "a.discountAllowed, "
                + "a.allowFractions, "
                + "a.consumptionAllowed, "
                + "a.refundsAllowed) "
                + "FROM Amp a "
                + "WHERE a.retired = false "
                + "ORDER BY a.name";

        ampDtos = (List<com.divudi.core.data.dto.AmpDto>) ampFacade.findLightsByJpql(jpql);
    }

    private void fillVmpps() {
        String j = "select i "
                + " from Vmpp i "
                + " where i.retired != true "
                + " order by i.name";
        vmpps = vmppFacade.findByJpql(j);
    }

    private void fillAmpps() {
        String j = "select i "
                + " from Ampp i "
                + " where i.retired != true "
                + " order by i.name";
        ampps = amppFacade.findByJpql(j);
    }

    public void listPharmacyPurchaseBills() {
        try {
            StringBuilder jpql = new StringBuilder("select b from Bill b where b.retired=:ret");
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("ret", false);

            List<BillType> billTypes = new ArrayList<>();
            billTypes.add(BillType.PharmacyGrnReturn);
            billTypes.add(BillType.PharmacyGrnBill);
            billTypes.add(BillType.PharmacyPurchaseBill);
            jpql.append(" and b.billType in :bts");
            parameters.put("bts", billTypes);

            if (fromDate != null && toDate != null) {
                jpql.append(" and b.createdAt between :fd and :td");
                parameters.put("fd", fromDate);
                parameters.put("td", toDate);
            }

            if (institution != null) {
                jpql.append(" and b.fromInstitution=:fi");
                parameters.put("fi", institution);
            }

            bills = billFacade.findByJpql(jpql.toString(), parameters, TemporalType.TIMESTAMP);
        } catch (Exception e) {
            e.printStackTrace();
            // Handle the exception appropriately
        }
    }

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Methods - Navigation">
    public String navigateToBinCard() {
        if (pharmacyErrorChecking.getDepartment() == null) {
            pharmacyErrorChecking.setDepartment(getSessionController().getDepartment());
        }
        return "/pharmacy/bin_card_dto?faces-redirect=true";
    }

    public String navigateToItemBinCard() {
        if (pharmacyErrorChecking.getDepartment() == null) {
            pharmacyErrorChecking.setDepartment(getSessionController().getDepartment());
        }
        return "/pharmacy/bin_card_item?faces-redirect=true";
    }

    public String navigateToBatchBinCard() {
        if (pharmacyErrorChecking.getDepartment() == null) {
            pharmacyErrorChecking.setDepartment(getSessionController().getDepartment());
        }
        return "/pharmacy/bin_card_batch?faces-redirect=true";
    }

    public String navigateToItemsList() {
        return "/pharmacy/list_amps?faces-redirect=true";
    }

    public String navigateToMedicineList() {
        return "/pharmacy/list_medicines?faces-redirect=true";
    }

    public String navigateToItemsWithoutDistributor() {
        return "/pharmacy/pharmacy_report_list_amps_with_out_distributor?faces-redirect=true";
    }

    public String navigateToItemsWithSuppliersAndPrices() {
        return "/pharmacy/item_supplier_prices?faces-redirect=true";
    }

    public String navigateToItemsWithDistributor() {
        return "/pharmacy/pharmacy_report_list_distributor_with_distributor_items?faces-redirect=true";
    }

    public String navigateToItemsWithMultipleDistributorsItemsOnly() {
        return "/pharmacy/pharmacy_report_list_grater_than_one_distributor?faces-redirect=true";
    }

    public String navigateToItemWithMultipleDistributors() {
        return "/pharmacy/pharmacy_report_list_item_with_multiple_dealor?faces-redirect=true";
    }

    public String navigateToReorderAnalysis() {
        return "/pharmacy/ordering_data?faces-redirect=true";
    }

    public String navigateToReorderManagement() {
        return "/pharmacy/reorder_management?faces-redirect=true";
    }

    public String navigateToAllItemsTransactionSummary() {
        return "/pharmacy/raport_all_item_transaction_summery?faces-redirect=true";
    }

    public String navigateToItemTransactionDetails() {
        return "/pharmacy/pharmacy_item_transactions?faces-redirect=true";
    }

    public String navigateToStockTake() {
        return "/pharmacy/pharmacy_stock_take?faces-redirect=true";
    }

    public String navigateToListPharmaceuticals() {
        fillPharmaceuticalLights();
        return "/pharmacy/admin/items?faces-redirect=true";
    }

    public String navigateToPharmacyAnalytics() {
        return "/pharmacy/pharmacy_analytics?faces-redirect=true";
    }

    public String navigateToManagePharmaceuticals() {
        return "/pharmacy/admin/index?faces-redirect=true";
    }

    public String navigateToListAllPharmaceuticalItemsLight() {
        return "/pharmacy/admin/items?faces-redirect=true";
    }

    public String navigateToDosageForms() {
        return "/pharmacy/admin/dosage_forms?faces-redirect=true";
    }

    public String navigateToPharmaceuticalItemCategories() {
        return "/pharmacy/admin/pharmaceutical_item_category?faces-redirect=true";
    }

    public String navigateToAtc() {
        return "/pharmacy/admin/atc?faces-redirect=true";
    }

    public String navigateToAmp() {
        ampController.setItems(null);
        return "/pharmacy/admin/amp?faces-redirect=true";
    }

    public String navigateToStoreAmp() {
        storeAmpController.setItems(null);
        return "/pharmacy/admin/store_amp?faces-redirect=true";
    }

    public String navigateToLabAmp() {
        labAmpController.setItems(null);
        return "/pharmacy/admin/lab_amp?faces-redirect=true";
    }

    public String navigateToStoreVtm() {
        storeVtmController.clearDtoCache();
        return "/pharmacy/admin/store_vtm?faces-redirect=true";
    }

    public String navigateToLabVtm() {
        labVtmController.clearDtoCache();
        return "/pharmacy/admin/lab_vtm?faces-redirect=true";
    }

    public String navigateToAmpp() {
        return "/pharmacy/admin/ampp?faces-redirect=true";
    }

    public String navigateToAtm() {
        atmController.getItems();
        atmController.getCurrent();
        return "/pharmacy/admin/atm_dto?faces-redirect=true";
    }

    public String navigateToStoreAtm() {
        storeAtmController.clearDtoCache();
        return "/pharmacy/admin/store_atm?faces-redirect=true";
    }

    public String navigateToLabAtm() {
        labAtmController.clearDtoCache();
        return "/pharmacy/admin/lab_atm?faces-redirect=true";
    }

    public String navigateToStoreVmp() {
        return "/pharmacy/admin/store_vmp?faces-redirect=true";
    }

    public String navigateToLabVmp() {
        return "/pharmacy/admin/lab_vmp?faces-redirect=true";
    }

    public String navigateToManufacturers() {
        manufaturerController.getItems();
        manufaturerController.getCurrent();
        return "/pharmacy/pharmacy_manufacturer?faces-redirect=true";
    }

    public String navigateToDiscardCategory() {
        discardCategoryController.fillDiscardCategories();
        discardCategoryController.getItems();
        discardCategoryController.getCurrent();
        return "/pharmacy/pharmacy_discard_category?faces-redirect=true";
    }

//    public String navigateToVariantCategoryStockByItem() {
//        return "/pharmacy/pharmacy_variant_category_stock_by_item?faces-redirect=true";
//    }
//    public String navigateToVariantAdjustmentPreList() {
//        return "/pharmacy/pharmacy_variant_ajustment_pre_list?faces-redirect=true";
//    }
    public String navigateToImporters() {
        importerController.getItems();
        importerController.getCurrent();
        return "/pharmacy/pharmacy_importer?faces-redirect=true";
    }

    public String navigateToSuppliers() {
        return "/pharmacy/pharmacy_dealer?faces-redirect=true";
    }

    public String navigateToItemSuppliers() {
        return "/pharmacy/pharmacy_items_distributors?faces-redirect=true";
    }

    public String navigateToVmp() {
        return "/pharmacy/admin/vmp?faces-redirect=true";
    }

//    public String navigateToVtm() {
//        vtmController.fillItems();
//        return "/pharmacy/admin/vtm?faces-redirect=true";
//    }

    public String navigateToVtmDto() {
        vtmController.clearDtoCache(); // Ensure fresh DTO data
        return "/pharmacy/admin/vtm_dto?faces-redirect=true";
    }

    public String navigateToVmpp() {
        return "/pharmacy/admin/vmpp_dto?faces-redirect=true";
    }

    public String navigateToStoreVmpp() {
        return "/pharmacy/admin/store_vmpp?faces-redirect=true";
    }

    public String navigateToLabVmpp() {
        return "/pharmacy/admin/lab_vmpp?faces-redirect=true";
    }

    public String navigateToStoreAmpp() {
        return "/pharmacy/admin/store_ampp?faces-redirect=true";
    }

    public String navigateToLabAmpp() {
        return "/pharmacy/admin/lab_ampp?faces-redirect=true";
    }

    public String navigateToDosageFormsMultiple() {
        return "/pharmacy/admin/dosage_forms_multiple?faces-redirect=true";
    }

    public String navigateToAtcMultiple() {
        return "/pharmacy/admin/atc_multiple?faces-redirect=true";
    }

    public String navigateToAmpMultiple() {
        fillAmpsDto();
        return "/pharmacy/admin/amp_multiple?faces-redirect=true";
    }

    public String navigateToAmppMultiple() {
        fillAmpps();
        return "/pharmacy/admin/ampp_multiple?faces-redirect=true";
    }

    public String navigateToAtmMultiple() {
        fillAtms();
        return "/pharmacy/admin/atm_multiple?faces-redirect=true";
    }

    public String navigateToVmpMultiple() {
        fillVmps();
        return "/pharmacy/admin/vmp_multiple?faces-redirect=true";
    }

    public String navigateToVtmMultiple() {
        fillVtms();
        return "/pharmacy/admin/vtm_multiple?faces-redirect=true";
    }

    public String navigateToVmppMultiple() {
        fillVmpps();
        return "/pharmacy/admin/vmpp_multiple?faces-redirect=true";
    }

    public String navigateToItemMismatchReport() {
        return "/pharmacy/pharmacy_item_mismatch_report?faces-redirect=true";
    }

    public String navigateToItemImport() {
        return "/pharmacy/pharmacy_item_import?faces-redirect=true";
    }

    public String navigateToItemImportWithoutStock() {
        return "/pharmacy/pharmacy_item_import_without_stock?faces-redirect=true";
    }

    public String navigateToItemImportWithStock() {
        return "/pharmacy/pharmacy_item_import_with_stock?faces-redirect=true";
    }

    public String navigateToItemImportByBarcode() {
        return "/pharmacy/pharmacy_item_import_by_barcode?faces-redirect=true";
    }

    public String navigateToItemImportStocksByName() {
        return "/pharmacy/pharmacy_item_import_stocks_by_name?faces-redirect=true";
    }

    public String navigateToPurchaseOpeningStock() {
        return "/pharmacy/pharmacy_purchase_openning_stock?faces-redirect=true";
    }

    public String navigateToImporterCategory() {
        return "/pharmacy/pharmacy_importer_category?faces-redirect=true";
    }

    public String navigateToItemImportBarcode() {
        return "/pharmacy/pharmacy_item_import_barcode?faces-redirect=true";
    }

    public String navigateToErrorCorrection() {
        return "/pharmacy/pharmacy_error_correction?faces-redirect=true";
    }

    public String navigateToTransferRequestAll() {
        return "/pharmacy/pharmacy_transfer_request_all?faces-redirect=true";
    }

    public String navigateToItemDistributorImport() {
        return "/pharmacy/pharmacy_item_distributor_import?faces-redirect=true";
    }

    public String navigateToItemNameFromBarcode() {
        return "/pharmacy/pharmacy_item_name_from_barcode?faces-redirect=true";
    }

    public String navigateToItemNamesMissing() {
        return "/pharmacy/pharmacy_item_names_missing?faces-redirect=true";
    }

    public String navigateToItemNamesCorrectionBySnapshot() {
        return "/pharmacy/pharmacy_item_names_correction_by_snapshot?faces-redirect=true";
    }

    public String navigateToItemByDistributor() {
        return "/pharmacy/pharmacy_item_by_distributor?faces-redirect=true";
    }

    public String navigateToErrorChecking() {
        return "/pharmacy/pharmacy_error_checking?faces-redirect=true";
    }

    public String navigateToErrorCheckingByDate() {
        return "/pharmacy/pharmacy_error_checking_date?faces-redirect=true";
    }

    public String navigateToDepartmentErrorReport() {
        return "/pharmacy/pharmacy_report_department_error?faces-redirect=true";
    }

    public String navigateToDepartmentStockByBatchMinus() {
        return "/pharmacy/pharmacy_report_department_stock_by_batch_minus?faces-redirect=true";
    }

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Methods - Data Maniulation">
    public void deleteSingleVtm() {
        if (vtm == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        vtm.setRetired(true);
        vtmFacade.edit(vtm);
        fillVtms();
    }

    public void deleteSingleAtm() {
        if (atm == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        atm.setRetired(true);
        atmFacade.edit(atm);
        fillAtms();
    }

    public void deleteSingleVmp() {
        if (vmp == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        vmp.setRetired(true);
        vmpFacade.edit(vmp);
        fillVmps();
    }

    public void deleteSingleAmp() {
        if (amp == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        amp.setRetired(Boolean.TRUE);
        ampFacade.edit(amp);
        fillAmps();
    }

    public void deleteSingleVmpp() {
        if (vmpp == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        vmpp.setRetired(true);
        vmppFacade.edit(vmpp);
        fillVmpps();
    }

    public void deleteSingleAmpp() {
        if (ampp == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        ampp.setRetired(true);
        amppFacade.edit(ampp);
        fillAmpps();
    }

    public void deleteMultipleVtms() {
        if (vtmsSelected == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        if (vtmsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        for (Vtm i : vtmsSelected) {
            i.setRetired(true);
            //TODO: Write to AuditEvent
        }
        vtmFacade.batchEdit(vtmsSelected);
        fillVtms();
    }

    public void deleteMultipleVmps() {
        if (vmpsSelected == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        if (vmpsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        for (Vmp i : vmpsSelected) {
            i.setRetired(true);
            //TODO: Write to AuditEvent
        }
        vmpFacade.batchEdit(vmpsSelected);
        fillVmps();
    }

    public void assignIssueUnitToMultipleVmps() {
        if (issueUnit == null) {
            JsfUtil.addErrorMessage("No Issue Unit Selected");
            return;
        }
        if (vmpsSelected == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        if (vmpsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        for (Vmp i : vmpsSelected) {
            i.setIssueUnit(issueUnit);
            //TODO: Write to AuditEvent
        }
        vmpFacade.batchEdit(vmpsSelected);
        fillVmps();
    }

    public void deleteMultipleVmpps() {
        if (vmppsSelected == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        if (vmppsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        for (Vmpp i : vmppsSelected) {
            i.setRetired(true);
            //TODO: Write to AuditEvent
        }
        vmppFacade.batchEdit(vmppsSelected);
        fillVmpps();
    }

    public void deleteMultipleAmps() {
        if (ampsSelected == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        if (ampsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        for (Amp i : ampsSelected) {
            i.setRetired(true);
            //TODO: Write to AuditEvent
        }
        ampFacade.batchEdit(ampsSelected);
        fillAmps();
    }

    public void deleteMultipleAtms() {
        if (atmsSelected == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        if (atmsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        for (Atm i : atmsSelected) {
            i.setRetired(true);
            //TODO: Write to AuditEvent
        }
        atmFacade.batchEdit(atmsSelected);
        fillAtms();
    }

    public void deleteMultipleAmpps() {
        if (amppsSelected == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        if (amppsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        for (Ampp i : amppsSelected) {
            i.setRetired(true);
            //TODO: Write to AuditEvent
        }
        amppFacade.batchEdit(amppsSelected);
        fillAmpps();
    }

    // Bulk update methods for AMP boolean attributes
    public void bulkUpdateDiscountAllowed() {
        if (ampsSelected == null || ampsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        int count = 0;
        for (Amp i : ampsSelected) {
            i.setDiscountAllowed(true);
            count++;
        }
        ampFacade.batchEdit(ampsSelected);
        fillAmps();
        JsfUtil.addSuccessMessage(count + " AMP(s) marked as Discount Allowed");
    }

    public void bulkUpdateDiscountNotAllowed() {
        if (ampsSelected == null || ampsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        int count = 0;
        for (Amp i : ampsSelected) {
            i.setDiscountAllowed(false);
            count++;
        }
        ampFacade.batchEdit(ampsSelected);
        fillAmps();
        JsfUtil.addSuccessMessage(count + " AMP(s) marked as Discount Not Allowed");
    }

    public void bulkUpdateFractionsAllowed() {
        if (ampsSelected == null || ampsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        int count = 0;
        for (Amp i : ampsSelected) {
            i.setAllowFractions(true);
            count++;
        }
        ampFacade.batchEdit(ampsSelected);
        fillAmps();
        JsfUtil.addSuccessMessage(count + " AMP(s) marked as Fractions Allowed");
    }

    public void bulkUpdateFractionsNotAllowed() {
        if (ampsSelected == null || ampsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        int count = 0;
        for (Amp i : ampsSelected) {
            i.setAllowFractions(false);
            count++;
        }
        ampFacade.batchEdit(ampsSelected);
        fillAmps();
        JsfUtil.addSuccessMessage(count + " AMP(s) marked as Fractions Not Allowed");
    }

    public void bulkUpdateConsumptionAllowed() {
        if (ampsSelected == null || ampsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        int count = 0;
        for (Amp i : ampsSelected) {
            i.setConsumptionAllowed(true);
            count++;
        }
        ampFacade.batchEdit(ampsSelected);
        fillAmps();
        JsfUtil.addSuccessMessage(count + " AMP(s) marked as Consumption Allowed");
    }

    public void bulkUpdateConsumptionNotAllowed() {
        if (ampsSelected == null || ampsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        int count = 0;
        for (Amp i : ampsSelected) {
            i.setConsumptionAllowed(false);
            count++;
        }
        ampFacade.batchEdit(ampsSelected);
        fillAmps();
        JsfUtil.addSuccessMessage(count + " AMP(s) marked as Consumption Not Allowed");
    }

    public void bulkUpdateRefundsAllowed() {
        if (ampsSelected == null || ampsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        int count = 0;
        for (Amp i : ampsSelected) {
            i.setRefundsAllowed(true);
            count++;
        }
        ampFacade.batchEdit(ampsSelected);
        fillAmps();
        JsfUtil.addSuccessMessage(count + " AMP(s) marked as Refunds Allowed");
    }

    public void bulkUpdateRefundsNotAllowed() {
        if (ampsSelected == null || ampsSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        int count = 0;
        for (Amp i : ampsSelected) {
            i.setRefundsAllowed(false);
            count++;
        }
        ampFacade.batchEdit(ampsSelected);
        fillAmps();
        JsfUtil.addSuccessMessage(count + " AMP(s) marked as Refunds Not Allowed");
    }

    // DTO-based bulk update methods for improved performance
    public void bulkUpdateDiscountAllowedDto() {
        if (ampDtosSelected == null || ampDtosSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        List<Amp> ampsToUpdate = new ArrayList<>();
        for (com.divudi.core.data.dto.AmpDto dto : ampDtosSelected) {
            Amp amp = ampFacade.find(dto.getId());
            if (amp != null) {
                amp.setDiscountAllowed(true);
                ampsToUpdate.add(amp);
            }
        }
        ampFacade.batchEdit(ampsToUpdate);
        fillAmpsDto();
        JsfUtil.addSuccessMessage(ampsToUpdate.size() + " AMP(s) marked as Discount Allowed");
    }

    public void bulkUpdateDiscountNotAllowedDto() {
        if (ampDtosSelected == null || ampDtosSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        List<Amp> ampsToUpdate = new ArrayList<>();
        for (com.divudi.core.data.dto.AmpDto dto : ampDtosSelected) {
            Amp amp = ampFacade.find(dto.getId());
            if (amp != null) {
                amp.setDiscountAllowed(false);
                ampsToUpdate.add(amp);
            }
        }
        ampFacade.batchEdit(ampsToUpdate);
        fillAmpsDto();
        JsfUtil.addSuccessMessage(ampsToUpdate.size() + " AMP(s) marked as Discount Not Allowed");
    }

    public void bulkUpdateFractionsAllowedDto() {
        if (ampDtosSelected == null || ampDtosSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        List<Amp> ampsToUpdate = new ArrayList<>();
        for (com.divudi.core.data.dto.AmpDto dto : ampDtosSelected) {
            Amp amp = ampFacade.find(dto.getId());
            if (amp != null) {
                amp.setAllowFractions(true);
                ampsToUpdate.add(amp);
            }
        }
        ampFacade.batchEdit(ampsToUpdate);
        fillAmpsDto();
        JsfUtil.addSuccessMessage(ampsToUpdate.size() + " AMP(s) marked as Fractions Allowed");
    }

    public void bulkUpdateFractionsNotAllowedDto() {
        if (ampDtosSelected == null || ampDtosSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        List<Amp> ampsToUpdate = new ArrayList<>();
        for (com.divudi.core.data.dto.AmpDto dto : ampDtosSelected) {
            Amp amp = ampFacade.find(dto.getId());
            if (amp != null) {
                amp.setAllowFractions(false);
                ampsToUpdate.add(amp);
            }
        }
        ampFacade.batchEdit(ampsToUpdate);
        fillAmpsDto();
        JsfUtil.addSuccessMessage(ampsToUpdate.size() + " AMP(s) marked as Fractions Not Allowed");
    }

    public void bulkUpdateConsumptionAllowedDto() {
        if (ampDtosSelected == null || ampDtosSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        List<Amp> ampsToUpdate = new ArrayList<>();
        for (com.divudi.core.data.dto.AmpDto dto : ampDtosSelected) {
            Amp amp = ampFacade.find(dto.getId());
            if (amp != null) {
                amp.setConsumptionAllowed(true);
                ampsToUpdate.add(amp);
            }
        }
        ampFacade.batchEdit(ampsToUpdate);
        fillAmpsDto();
        JsfUtil.addSuccessMessage(ampsToUpdate.size() + " AMP(s) marked as Consumption Allowed");
    }

    public void bulkUpdateConsumptionNotAllowedDto() {
        if (ampDtosSelected == null || ampDtosSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        List<Amp> ampsToUpdate = new ArrayList<>();
        for (com.divudi.core.data.dto.AmpDto dto : ampDtosSelected) {
            Amp amp = ampFacade.find(dto.getId());
            if (amp != null) {
                amp.setConsumptionAllowed(false);
                ampsToUpdate.add(amp);
            }
        }
        ampFacade.batchEdit(ampsToUpdate);
        fillAmpsDto();
        JsfUtil.addSuccessMessage(ampsToUpdate.size() + " AMP(s) marked as Consumption Not Allowed");
    }

    public void bulkUpdateRefundsAllowedDto() {
        if (ampDtosSelected == null || ampDtosSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        List<Amp> ampsToUpdate = new ArrayList<>();
        for (com.divudi.core.data.dto.AmpDto dto : ampDtosSelected) {
            Amp amp = ampFacade.find(dto.getId());
            if (amp != null) {
                amp.setRefundsAllowed(true);
                ampsToUpdate.add(amp);
            }
        }
        ampFacade.batchEdit(ampsToUpdate);
        fillAmpsDto();
        JsfUtil.addSuccessMessage(ampsToUpdate.size() + " AMP(s) marked as Refunds Allowed");
    }

    public void bulkUpdateRefundsNotAllowedDto() {
        if (ampDtosSelected == null || ampDtosSelected.isEmpty()) {
            JsfUtil.addErrorMessage("No AMPs Selected");
            return;
        }
        List<Amp> ampsToUpdate = new ArrayList<>();
        for (com.divudi.core.data.dto.AmpDto dto : ampDtosSelected) {
            Amp amp = ampFacade.find(dto.getId());
            if (amp != null) {
                amp.setRefundsAllowed(false);
                ampsToUpdate.add(amp);
            }
        }
        ampFacade.batchEdit(ampsToUpdate);
        fillAmpsDto();
        JsfUtil.addSuccessMessage(ampsToUpdate.size() + " AMP(s) marked as Refunds Not Allowed");
    }

    /**
     * Select all AMPs in the current list (filtered or unfiltered)
     */
    public void selectAllAmpDtos() {
        if (filteredAmpDtos != null && !filteredAmpDtos.isEmpty()) {
            // If there's a filtered list, select all from filtered
            ampDtosSelected = new ArrayList<>(filteredAmpDtos);
            JsfUtil.addSuccessMessage(filteredAmpDtos.size() + " filtered AMP(s) selected");
        } else if (ampDtos != null && !ampDtos.isEmpty()) {
            // Otherwise select all from full list
            ampDtosSelected = new ArrayList<>(ampDtos);
            JsfUtil.addSuccessMessage(ampDtos.size() + " AMP(s) selected");
        } else {
            JsfUtil.addErrorMessage("No AMPs to select");
        }
    }

    /**
     * Deselect all AMPs
     */
    public void deselectAllAmpDtos() {
        ampDtosSelected = new ArrayList<>();
        JsfUtil.addSuccessMessage("All AMPs deselected");
    }

    public void clearItemHistory() {

        grantStock = 0.00;
        grantSaleQty = 0.00;
        grantSaleValue = 0.00;
        grantWholeSaleQty = 0.00;
        grantWholeSaleValue = 0.00;
        grantBhtIssueQty = 0.00;
        grantBhtValue = 0.00;
        grantTransferIssueQty = 0.00;
        grantTransferIssueValue = 0.00;
        grantTransferReceiveQty = 0.00;
        grantTransferReceiveValue = 0.00;
        grantIssueQty = 0.00;
        grantIssueValue = 0.00;

        fromDate = CommonFunctions.getStartOfDay(CommonFunctions.addDaysToDate(new Date(), -30L));
        toDate = CommonFunctions.getEndOfDay(new Date());

        pharmacyItem = null;
        institutionStocks = null;
        institutionSales = null;
        salesByBillType = null;
        wholeSaleByBillType = null;
        departmentWiseSaleGroups = null;
        transferIssuesByDepartment = null;
        transferReceivesByDepartment = null;
        disposeIssuesByDepartment = null;
        departmentSaleIssueDtos = null;
        grantDepartmentSaleIssueTotalQty = 0.0;
        grns = null;
        pendingGrns = null;
        institutionWholeSales = null;
        institutionBhtIssue = null;
        institutionTransferIssue = null;
        institutionTransferReceive = null;
        institutionIssue = null;
        pos = null;
        directPurchase = null;
        ampps = null;

    }

    public String generateFileNameForReport(String reportName) {
        if (reportName == null || reportName.trim().isEmpty()) {
            return ""; // Handle null or empty reportName
        }
        if (reportType != null && !reportType.trim().isEmpty()) {
            return reportName.trim() + " " + reportType.trim();
        }
        return reportName.trim();
    }

    @Deprecated
    public void generateGRNReportTableByBillItem(List<BillType> bt) {
        bills = null;
        totalCreditPurchaseValue = 0.0;
        totalCashPurchaseValue = 0.0;
        totalPurchase = 0.0;

//        billItems = new ArrayList<>();
//
//        String sql = "SELECT b FROM BillItem b WHERE b.bill.retired = false"
//                + " and b.bill.billType In :btp"
//                + " and b.bill.createdAt between :fromDate and :toDate";
//
//        Map<String, Object> tmp = new HashMap<>();
//
//        tmp.put("btp", bt);
//        tmp.put("fromDate", getFromDate());
//        tmp.put("toDate", getToDate());
//
//        if (institution != null) {
//            sql += " and b.bill.institution = :fIns";
//            tmp.put("fIns", institution);
//        }
//
//        if (site != null) {
//            sql += " and b.bill.department.site = :site";
//            tmp.put("site", site);
//        }
//
//        if (dept != null) {
//            sql += " and b.bill.department = :dept";
//            tmp.put("dept", dept);
//        }
//
//        if (paymentMethod != null) {
//            sql += " and b.bill.paymentMethod = :pm";
//            tmp.put("pm", paymentMethod);
//        }
//
//        if (fromInstitution != null) {
//            sql += " AND b.bill.fromInstitution = :supplier";
//            tmp.put("supplier", fromInstitution);
//        }
//
//        sql += " order by b.bill.id desc";
//
//        try {
//            billItems = getBillItemFacade().findByJpql(sql, tmp, TemporalType.TIMESTAMP);
//
//        } catch (Exception e) {
//            JsfUtil.addErrorMessage(e, " Something Went Worng!");
//        }
//        calculateTotals(bills);
//        calculateTotalsForBillItems(billItems);
    }

    public void fetchBillItemDetailsToPrint() {
        if (bills == null) {
            JsfUtil.addErrorMessage("No Bills");
            return;
        }
        if (bills.isEmpty()) {
            JsfUtil.addErrorMessage("Bill List Empty");
            return;
        }
        for (Bill b : bills) {
            if (b.getBillItems() == null || b.getBillItems().isEmpty()) {
                b.setBillItems(billService.fetchBillItems(b));
            }
        }
    }

    public String navigateToPrinteGeneratedGrnDetailedRportTable() {
        fetchBillItemDetailsToPrint();
        return "/reports/inventoryReports/grn_report_detail_print?faces-redirect=true";
    }

    public String navigateToPrinteGeneratedGrnReturnReportTable() {
        fetchBillItemDetailsToPrint();
        return "/reports/inventoryReports/grn_report_return_print?faces-redirect=true";
    }

    public String navigateToPrinteGeneratedGrnCancelReportTable() {
        fetchBillItemDetailsToPrint();
        return "/reports/inventoryReports/grn_report_cancel_print?faces-redirect=true";
    }

    public String navigateBackToGeneratedGrnDetailedRportTable() {
        return "/reports/inventoryReports/grn_report?faces-redirect=true";
    }

    public void generateGrnReportTable() {
        reportTimerController.trackReportExecution(() -> {
            resetFields();

            List<BillType> bt = new ArrayList<>();
            List<BillTypeAtomic> bta = new ArrayList<>();
            if ("returnReport".equals(reportType)) {
                bta.add(BillTypeAtomic.PHARMACY_GRN_RETURN);
                bta.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND);
            } else if ("cancellationReport".equals(reportType)) {
                bta.add(BillTypeAtomic.PHARMACY_GRN_CANCELLED);
                bta.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED);
            } else if ("summeryReport".equals(reportType) || "detailReport".equals(reportType)) {
                bta.add(BillTypeAtomic.PHARMACY_GRN);
                bta.add(BillTypeAtomic.PHARMACY_GRN_RETURN);
                bta.add(BillTypeAtomic.PHARMACY_GRN_CANCELLED);

                bta.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE);
                bta.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND);
                bta.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED);
            }

            bills = new ArrayList<>();

            String jpql = "SELECT b FROM Bill b "
                    + " WHERE b.retired = false"
                    + " and b.cancelled = false"
                    + " and b.completed = true"
                    + " and b.billTypeAtomic In :btas"
                    + " and b.createdAt between :fromDate and :toDate";

            Map<String, Object> params = new HashMap<>();

            params.put("btas", bta);
            params.put("fromDate", getFromDate());
            params.put("toDate", getToDate());

            if (institution != null) {
                jpql += " and b.institution = :fIns";
                params.put("fIns", institution);
            }

            if (site != null) {
                jpql += " and b.department.site = :site";
                params.put("site", site);
            }

            if (dept != null) {
                jpql += " and b.department = :dept";
                params.put("dept", dept);
            }

            if (paymentMethod != null) {
                jpql += " and b.paymentMethod = :pm";
                params.put("pm", paymentMethod);
            }

            if (fromInstitution != null) {
                jpql += " AND (b.fromInstitution = :supplier OR b.toInstitution = :supplier)";
                params.put("supplier", fromInstitution);
            }

            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                jpql += " AND b.departmentType IN :departmentTypes";
                params.put("departmentTypes", selectedDepartmentTypes);
            }

            if (category != null) {
                jpql += " AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item.category = :category)";
                params.put("category", category);
            }

            if (dosageForm != null) {
                jpql += " AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item.dosageForm = :df)";
                params.put("df", dosageForm);
            }

            jpql += " order by b.id desc";

            try {
                bills = getBillFacade().findByJpql(jpql, params, TemporalType.TIMESTAMP);
            } catch (Exception e) {
                JsfUtil.addErrorMessage(e, " Something Went Worng!");
            }

            // For detailReport, eagerly fetch billItems and their associations to avoid
            // LazyInitializationException when the JSF view iterates row.billItems
            if ("detailReport".equals(reportType) && bills != null && !bills.isEmpty()) {
                List<Long> ids = bills.stream().map(Bill::getId).collect(Collectors.toList());
                String fetchJpql = "SELECT DISTINCT b FROM Bill b"
                        + " LEFT JOIN FETCH b.billItems bi"
                        + " LEFT JOIN FETCH bi.pharmaceuticalBillItem pbi"
                        + " LEFT JOIN FETCH pbi.itemBatch"
                        + " WHERE b.id IN :ids"
                        + " ORDER BY b.id DESC";
                Map<String, Object> fetchParams = new HashMap<>();
                fetchParams.put("ids", ids);
                try {
                    bills = getBillFacade().findByJpql(fetchJpql, fetchParams);
                } catch (Exception e) {
                    Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error eagerly fetching bill items for detail report", e);
                }
            }

            // Use simplified calculation for detailReport and summeryReport, standard for others
            if ("detailReport".equals(reportType) || "summeryReport".equals(reportType)) {
                calculateTotalsForDetailReport(bills);
            } else {
                calculateTotals(bills);
            }
        }, InventoryReports.GRN_REPORT, sessionController.getLoggedUser());
    }

    public void generateGrnReturnVarianceReport() {
        reportTimerController.trackReportExecution(() -> {
            resetFields();

            List<BillTypeAtomic> bta = new ArrayList<>();
            bta.add(BillTypeAtomic.PHARMACY_GRN_RETURN);
            bta.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND);

            bills = new ArrayList<>();

            String jpql = "SELECT b FROM Bill b "
                    + " WHERE b.retired = false"
                    + " and b.cancelled = false"
                    + " and b.completed = true"
                    + " and b.billTypeAtomic In :btas"
                    + " and b.createdAt between :fromDate and :toDate";

            Map<String, Object> params = new HashMap<>();

            params.put("btas", bta);
            params.put("fromDate", getFromDate());
            params.put("toDate", getToDate());

            if (institution != null) {
                jpql += " and b.institution = :fIns";
                params.put("fIns", institution);
            }

            if (site != null) {
                jpql += " and b.department.site = :site";
                params.put("site", site);
            }

            if (dept != null) {
                jpql += " and b.department = :dept";
                params.put("dept", dept);
            }

            if (paymentMethod != null) {
                jpql += " and b.paymentMethod = :pm";
                params.put("pm", paymentMethod);
            }

            if (fromInstitution != null) {
                jpql += " AND (b.fromInstitution = :supplier OR b.toInstitution = :supplier)";
                params.put("supplier", fromInstitution);
            }

            jpql += " order by b.id desc";

            try {
                bills = getBillFacade().findByJpql(jpql, params, TemporalType.TIMESTAMP);
            } catch (Exception e) {
                JsfUtil.addErrorMessage(e, " Something Went Wrong!");
            }

            calculateGrnReturnVarianceTotals(bills);
        }, InventoryReports.GRN_RETURN_VARIANCE_REPORT, sessionController.getLoggedUser());
    }

    private void calculateGrnReturnVarianceTotals(List<Bill> billList) {
        totalGrnNetTotal = 0.0;
        totalGrnNetTotalAbsolute = 0.0;
        totalReturnAmount = 0.0;
        totalActualNetValue = 0.0;
        totalNetValueAdjustment = 0.0;

        // Track unique GRN IDs to avoid double-counting when multiple returns reference the same GRN
        Set<Long> processedGrnIds = new HashSet<>();

        for (Bill bill : billList) {
            // GRN Net Total (from reference bill) - only count each unique GRN once
            if (bill.getReferenceBill() != null) {
                Long grnId = bill.getReferenceBill().getId();
                if (grnId != null && !processedGrnIds.contains(grnId)) {
                    double grnNetTotal = bill.getReferenceBill().getNetTotal();
                    totalGrnNetTotal += grnNetTotal;
                    totalGrnNetTotalAbsolute += (grnNetTotal < 0 ? -grnNetTotal : grnNetTotal);
                    processedGrnIds.add(grnId);
                }
            }

            // Return Amount - apply negative sign for returns (following existing pattern)
            double returnAmount = 0.0;
            if (bill.getBillFinanceDetails() != null && bill.getBillFinanceDetails().getNetTotal() != null) {
                returnAmount = bill.getBillFinanceDetails().getNetTotal().doubleValue();
            } else {
                returnAmount = bill.getNetTotal();
            }
            // Make negative if positive (returns should be negative in accounting)
            totalReturnAmount += returnAmount > 0.0 ? -returnAmount : returnAmount;

            // Actual Net Value - apply negative sign for returns
            if (bill.getBillFinanceDetails() != null && bill.getBillFinanceDetails().getActualNetValue() != null) {
                double actualNetValue = bill.getBillFinanceDetails().getActualNetValue().doubleValue();
                totalActualNetValue += actualNetValue > 0.0 ? -actualNetValue : actualNetValue;
            }

            // Net Value Adjustment - use actual values without sign manipulation to match row display
            if (bill.getBillFinanceDetails() != null && bill.getBillFinanceDetails().getNetValueAdjustment() != null) {
                double netValueAdjustment = bill.getBillFinanceDetails().getNetValueAdjustment().doubleValue();
                totalNetValueAdjustment += netValueAdjustment;
            }
        }
    }

    public static String formatDate(Date date) {
        if (date == null) {
            return "";
        }

        UserPreference userPreference = new UserPreference();
        String pattern = userPreference.getLongDateTimeFormat();

        if (!pattern.contains("a")) {
            pattern = pattern.replace("HH", "hh") + " a";
        }

        SimpleDateFormat sdf = new SimpleDateFormat(pattern);
        return sdf.format(date);
    }
    
    public Map<String,Object> getFiltersForGRNDetailReport(){
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("From Date", fromDate != null ? sdf.format(fromDate) : "None");
        filters.put("To Date", toDate != null ? sdf.format(toDate) : "None");
        filters.put("Department Type", getSelectedDepartmentTypesString());
        filters.put("Institution", institution != null ? institution.getName() : "All");
        filters.put("Site", site != null ? site.getName() : "All");
        filters.put("Department", dept != null ? dept.getName() : "All");
        filters.put("Category", category != null ? category.getName() : "All");
        filters.put("Dosage Form", dosageForm != null ? dosageForm.getName() : "All");

        filters.put("Payment Method", paymentMethod != null ? paymentMethod.getLabel() : "All");
        filters.put("Supplier", fromInstitution != null ? fromInstitution.getName() : "All");
        filters.put("report type", reportType != null ? reportType : "All");


        return filters;
    }

    /**
     * Filters map for the standalone GRN Summary Report page
     * (reports/inventoryReports/grn_summary_report.xhtml), which only exposes
     * From/To Date, Institution, Site, Department/Store, Payment Mode and
     * Purchase Type as inputs. {@link #getFiltersForGRNDetailReport()} lists
     * fields (Department Type, Category, Dosage Form, Supplier) that belong to
     * the older combined GRN/Direct Purchase report (grn.xhtml) and are not
     * present on this page — using it here showed those as "All" on every PDF
     * and Excel export regardless of what the user actually filtered by. See
     * issue #23170.
     */
    public Map<String, Object> getFiltersForGRNSummaryReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("From Date", fromDate != null ? sdf.format(fromDate) : "None");
        filters.put("To Date", toDate != null ? sdf.format(toDate) : "None");
        filters.put("Institution", institution != null ? institution.getName() : "All Institutions");
        filters.put("Site", site != null ? site.getName() : "All Sites");
        filters.put("Department/Store", dept != null ? dept.getName() : "All Departments");
        filters.put("Payment Mode", paymentMethod != null ? paymentMethod.getLabel() : "All Modes");
        filters.put("Purchase Type", grnSummaryPurchaseTypeLabel());

        return filters;
    }

    public void exportGrnDetailReportToPdf() {
        boolean hasCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());
        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=GRN_Detail_Report_"+ dates + ".pdf");
        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);

            document.open();

            com.itextpdf.text.Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7);
            com.itextpdf.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 6);
            
            document.add(new Paragraph("GRN Detialed Report", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            document.add(new Paragraph("Date: " + sdf.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));
            
            Map<String, Object> filters = getFiltersForGRNDetailReport();
            PdfPTable infoTable =createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }
            PdfPTable mainTable = new PdfPTable(hasCosting ? 17 : 15);
            mainTable.setWidthPercentage(100);
            if (hasCosting) {
                mainTable.setWidths(new float[]{1.5f, 1.8f, 2f, 2f, 2.2f, 2.2f, 2f, 2f, 1.8f, 1.8f, 1.8f, 1.8f, 1.8f, 1.8f, 1.8f, 2f, 8f});
            } else {
                mainTable.setWidths(new float[]{1.5f, 1.8f, 2f, 2f, 2.2f, 2.2f, 2f, 2f, 1.8f, 1.8f, 1.8f, 1.8f, 1.8f, 2f, 8f});
            }

            String[] headers = {"GRN No", "Invoice No", "Created Date", "Approved Date", "Supplier Name", "Institution",
                "Site", "Department", "Po No", "Purchase Cash", "Purchase Credit", "Sale Cash", "Sale Credit", "Remark", "Purchase Details"};

            if (hasCosting) {
                headers = new String[]{"GRN No", "Invoice No", "Created Date", "Approved Date", "Supplier Name", "Institution",
                    "Site", "Department", "Po No", "Purchase Cash", "Purchase Credit", "Cost Cash", "Cost Credit", "Sale Cash", "Sale Credit", "Remark", "Purchase Details"};
            }

            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(header, boldFont));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                mainTable.addCell(cell);
            }

            for (Bill b : getBills()) {
                
                mainTable.addCell(new Phrase(b.getDeptId(), normalFont));
                mainTable.addCell(new Phrase(b.getInvoiceNumber() != null ? b.getInvoiceNumber() : b.getReferenceBill().getInvoiceNumber(), normalFont));
                mainTable.addCell(new Phrase(sdf.format(b.getCreatedAt()), normalFont));
                mainTable.addCell(new Phrase(sdf.format(b.getReferenceBill() != null ? b.getReferenceBill().getCreatedAt() : b.getCreatedAt()), normalFont));
                mainTable.addCell(new Phrase(
                        b.getFromInstitution() != null ? b.getFromInstitution().getName()
                        : (b.getToInstitution() != null ? b.getToInstitution().getName() : ""), normalFont));
                mainTable.addCell(new Phrase(b.getInstitution() != null ? b.getInstitution().getName() : "", normalFont));
                mainTable.addCell(new Phrase(b.getDepartment() != null && b.getDepartment().getSite() != null ? b.getDepartment().getSite().getName() : "", normalFont));
                mainTable.addCell(new Phrase(b.getDepartment() != null ? b.getDepartment().getName() : "", normalFont));
                mainTable.addCell(new Phrase(b.getReferenceBill() != null ? b.getReferenceBill().getDeptId() : "", normalFont));

                double purchaseCash = (b.getPaymentMethod() == PaymentMethod.Cash ? b.getNetTotal() : 0);
                double purchaseCredit = (b.getPaymentMethod() == PaymentMethod.Credit ? b.getNetTotal() : 0);
                double saleCash = (b.getPaymentMethod() == PaymentMethod.Cash ? b.getSaleValue() : 0);
                double saleCredit = (b.getPaymentMethod() == PaymentMethod.Credit ? b.getSaleValue() : 0);
                double costCash = hasCosting ? (b.getPaymentMethod() == PaymentMethod.Cash ? b.getBillFinanceDetails().getTotalCostValue() != null ? b.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0.0 : 0.0) : 0.0;
                double costCredit = hasCosting ? (b.getPaymentMethod() == PaymentMethod.Credit ? b.getBillFinanceDetails().getTotalCostValue() != null ? b.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0.0 : 0.0) : 0.0;

                if (b.getBillTypeAtomic().toString().contains("RETURN") || b.getBillTypeAtomic().toString().contains("CANCELLED") || b.getBillTypeAtomic().toString().contains("REFUND")) {
                    if (b.getReferenceBill() != null) {
                        if (b.getReferenceBill().getPaymentMethod() == PaymentMethod.Cash) {
                            purchaseCash = -Math.abs(b.getBillFinanceDetails().getLineNetTotal() != null ? b.getBillFinanceDetails().getLineNetTotal().doubleValue() : 0.0);
                            saleCash = -Math.abs(b.getBillFinanceDetails().getTotalRetailSaleValue() != null ? b.getBillFinanceDetails().getTotalRetailSaleValue().doubleValue() : 0.0);
                            if (hasCosting) {
                                costCash = -Math.abs(b.getBillFinanceDetails().getTotalCostValue() != null ? b.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0.0);
                            }
                        } else {
                            purchaseCash = 0;
                            saleCash = 0;
                            costCash = 0;
                        }
                        if (b.getReferenceBill().getPaymentMethod() == PaymentMethod.Credit) {
                            purchaseCredit = -Math.abs(b.getBillFinanceDetails().getLineNetTotal() != null ? b.getBillFinanceDetails().getLineNetTotal().doubleValue() : 0.0);
                            saleCredit = -Math.abs(b.getBillFinanceDetails().getTotalRetailSaleValue() != null ? b.getBillFinanceDetails().getTotalRetailSaleValue().doubleValue() : 0.0);
                            if (hasCosting) {
                                costCredit = -Math.abs(b.getBillFinanceDetails().getTotalCostValue() != null ? b.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0.0);
                            }
                        } else {
                            purchaseCredit = 0;
                            saleCredit = 0;
                            costCredit = 0;
                        }
                    }
                }

                mainTable.addCell(new Phrase(String.format("%,.2f", purchaseCash), normalFont));
                mainTable.addCell(new Phrase(String.format("%,.2f", purchaseCredit), normalFont));
                if (hasCosting) {
                    mainTable.addCell(new Phrase(String.format("%,.2f", costCash), normalFont));
                    mainTable.addCell(new Phrase(String.format("%,.2f", costCredit), normalFont));
                }
                mainTable.addCell(new Phrase(String.format("%,.2f", saleCash), normalFont));
                mainTable.addCell(new Phrase(String.format("%,.2f", saleCredit), normalFont));
                mainTable.addCell(new Phrase(b.getComments() != null ? b.getComments() : "", normalFont));

                PdfPTable nested = new PdfPTable(hasCosting ? 8 : 7);
                nested.setWidthPercentage(100);
                String[] nestedHeaders = {"Item", "Qty", "Free Qty", "Purchase Rate", "Discount Rate", "MRP", "Batch"};
                if (hasCosting) {
                    nestedHeaders = new String[]{"Item", "Qty", "Free Qty", "Purchase Rate", "Cost Rate", "Discount Rate", "MRP", "Batch"};
                }
                for (String h : nestedHeaders) {
                    PdfPCell nh = new PdfPCell(new Phrase(h, boldFont));
                    nh.setHorizontalAlignment(Element.ALIGN_CENTER);
                    nested.addCell(nh);
                }

                for (BillItem bi : b.getBillItems()) {
                    nested.addCell(new Phrase(bi.getItem().getName(), normalFont));
                    nested.addCell(new Phrase(String.valueOf(bi.getPharmaceuticalBillItem().getQty()), normalFont));
                    nested.addCell(new Phrase(String.valueOf(bi.getPharmaceuticalBillItem().getFreeQty()), normalFont));
                    nested.addCell(new Phrase(String.format("%,.2f", bi.getPharmaceuticalBillItem().getPurchaseRate()), normalFont));
                    if (hasCosting) {
                        nested.addCell(new Phrase(String.format("%,.2f", bi.getBillItemFinanceDetails().getLineCostRate()), normalFont));
                    }

                    Double discountRate = bi.getBillItemFinanceDetails().getLineDiscountRate() != null ? bi.getBillItemFinanceDetails().getLineDiscountRate().doubleValue() : null;
                    if (discountRate == null) {
                        if (bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate() != null) {
                            discountRate = bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate().doubleValue();
                        } else {
                            discountRate = 0.0;
                        }
                    }
                    nested.addCell(new Phrase(String.format("%,.2f", discountRate), normalFont));
                    nested.addCell(new Phrase(String.format("%,.2f", bi.getPharmaceuticalBillItem().getRetailRate()), normalFont));
                    nested.addCell(new Phrase(bi.getPharmaceuticalBillItem().getItemBatch().getBatchNo(), normalFont));
                }

                PdfPCell nestedCell = new PdfPCell(nested);
                mainTable.addCell(nestedCell);
            }

            PdfPCell footerLabel = new PdfPCell(new Phrase("Total", boldFont));
            footerLabel.setColspan(9);
            footerLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
            mainTable.addCell(footerLabel);

            mainTable.addCell(new Phrase(String.format("%,.2f", totalCashPurchaseValue), boldFont));
            mainTable.addCell(new Phrase(String.format("%,.2f", totalCreditPurchaseValue), boldFont));
            if (hasCosting) {
                mainTable.addCell(new Phrase(String.format("%,.2f", totalCashCostValue), boldFont));
                mainTable.addCell(new Phrase(String.format("%,.2f", totalCreditCostValue), boldFont));
            }
            mainTable.addCell(new Phrase(String.format("%,.2f", totalCashSaleValue), boldFont));
            mainTable.addCell(new Phrase(String.format("%,.2f", totalCreditSaleValue), boldFont));
            mainTable.addCell(new Phrase("", boldFont));
            mainTable.addCell(new Phrase("", boldFont));

            document.add(mainTable);
            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage());
        }
    }

    public void exportGrnDetailReportToExcel() {
        boolean hasCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=GRN_Detail_Report_"+ dates + ".xlsx");
        Map<String, Object> filters = getFiltersForGRNDetailReport();
       
        SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy hh:mm a");

        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("GRN Detail Report");
            int rowIndex = 0;

            if (filters != null && !filters.isEmpty()) {
                rowIndex = addMetaDataToExcelSheet(workbook, sheet, rowIndex, "GRN Detial Report", filters);
            }
            XSSFFont boldFont = workbook.createFont();
            boldFont.setBold(true);
            CellStyle boldStyle = workbook.createCellStyle();
            boldStyle.setFont(boldFont);


            String[] headers = {"GRN No", "Invoice No", "Created Date", "Approved Date", "Supplier Name", "Institution",
                "Site", "Department", "Po No", "Purchase Cash", "Purchase Credit", "Sale Cash", "Sale Credit", "Remark", "Purchase Details"};

            if (hasCosting) {
                headers = new String[]{"GRN No", "Invoice No", "Created Date", "Approved Date", "Supplier Name", "Institution",
                    "Site", "Department", "Po No", "Purchase Cash", "Purchase Credit", "Cost Cash", "Cost Credit",
                    "Sale Cash", "Sale Credit", "Remark", "Purchase Details"};
            }

            Row headerRow = sheet.createRow(rowIndex++);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(boldStyle);
            }

            double totalCashPurchase = 0;
            double totalCreditPurchase = 0;
            double totalCashSale = 0;
            double totalCreditSale = 0;
            double totalCashCost = 0;
            double totalCreditCost = 0;

            for (Bill b : getBills()) {
                Row row = sheet.createRow(rowIndex++);
                int col = 0;

                row.createCell(col++).setCellValue(b.getDeptId() != null ? b.getDeptId() : "");
                row.createCell(col++).setCellValue(b.getInvoiceNumber() != null ? b.getInvoiceNumber() : b.getReferenceBill() != null ? b.getReferenceBill().getInvoiceNumber() : "");
                row.createCell(col++).setCellValue(sdf.format(b.getCreatedAt()));
                row.createCell(col++).setCellValue(b.getReferenceBill() != null && b.getReferenceBill().getCreatedAt() != null ? sdf.format(b.getReferenceBill().getCreatedAt()) : "");
                row.createCell(col++).setCellValue(b.getFromInstitution() != null ? b.getFromInstitution().getName() : b.getToInstitution() != null ? b.getToInstitution().getName() : "");
                row.createCell(col++).setCellValue(b.getInstitution() != null ? b.getInstitution().getName() : "");
                row.createCell(col++).setCellValue(b.getDepartment() != null && b.getDepartment().getSite() != null ? b.getDepartment().getSite().getName() : "");
                row.createCell(col++).setCellValue(b.getDepartment() != null ? b.getDepartment().getName() : "");
                row.createCell(col++).setCellValue(b.getReferenceBill() != null ? b.getReferenceBill().getDeptId() : "");

                double purchaseCash = (b.getPaymentMethod() == PaymentMethod.Cash ? b.getNetTotal() : 0);
                double purchaseCredit = (b.getPaymentMethod() == PaymentMethod.Credit ? b.getNetTotal() : 0);
                double saleCash = (b.getPaymentMethod() == PaymentMethod.Cash ? b.getSaleValue() : 0);
                double saleCredit = (b.getPaymentMethod() == PaymentMethod.Credit ? b.getSaleValue() : 0);
                double costCash = hasCosting ? (b.getPaymentMethod() == PaymentMethod.Cash ? b.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0) : 0;
                double costCredit = hasCosting ? (b.getPaymentMethod() == PaymentMethod.Credit ? b.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0) : 0;

                if (b.getBillTypeAtomic().toString().contains("RETURN") || b.getBillTypeAtomic().toString().contains("CANCELLED") || b.getBillTypeAtomic().toString().contains("REFUND")) {
                    if (b.getReferenceBill() != null) {
                        if (b.getReferenceBill().getPaymentMethod() == PaymentMethod.Cash) {
                            purchaseCash = -Math.abs(b.getBillFinanceDetails().getLineNetTotal() != null ? b.getBillFinanceDetails().getLineNetTotal().doubleValue() : 0.0);
                            saleCash = -Math.abs(b.getBillFinanceDetails().getTotalRetailSaleValue() != null ? b.getBillFinanceDetails().getTotalRetailSaleValue().doubleValue() : 0.0);
                            if (hasCosting) {
                                costCash = -Math.abs(b.getBillFinanceDetails().getTotalCostValue() != null ? b.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0.0);
                            }
                        } else {
                            purchaseCash = 0;
                            saleCash = 0;
                            if (hasCosting) {
                                costCash = 0;
                            }
                        }
                        if (b.getReferenceBill().getPaymentMethod() == PaymentMethod.Credit) {
                            purchaseCredit = -Math.abs(b.getBillFinanceDetails().getLineNetTotal() != null ? b.getBillFinanceDetails().getLineNetTotal().doubleValue() : 0.0);
                            saleCredit = -Math.abs(b.getBillFinanceDetails().getTotalRetailSaleValue() != null ? b.getBillFinanceDetails().getTotalRetailSaleValue().doubleValue() : 0.0);
                            if (hasCosting) {
                                costCredit = -Math.abs(b.getBillFinanceDetails().getTotalCostValue() != null ? b.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0.0);
                            }
                        } else {
                            purchaseCredit = 0;
                            saleCredit = 0;
                            if (hasCosting) {
                                costCredit = 0;
                            }
                        }
                    }
                }

                totalCashPurchase += purchaseCash;
                totalCreditPurchase += purchaseCredit;
                totalCashSale += saleCash;
                totalCreditSale += saleCredit;
                if (hasCosting) {
                    totalCashCost += costCash;
                    totalCreditCost += costCredit;
                }

                row.createCell(col++).setCellValue(purchaseCash);
                row.createCell(col++).setCellValue(purchaseCredit);
                if (hasCosting) {
                    row.createCell(col++).setCellValue(costCash);
                    row.createCell(col++).setCellValue(costCredit);
                }
                row.createCell(col++).setCellValue(saleCash);
                row.createCell(col++).setCellValue(saleCredit);
                row.createCell(col++).setCellValue(b.getComments() != null ? b.getComments() : "");

                Row nestedHeader = sheet.createRow(rowIndex++);
                String[] nestedHeaders = {"Item Name", "Qty", "Free Qty", "Purchase Rate", "Discount Rate", "MRP", "Batch", "UOM"};
                if (hasCosting) {
                    nestedHeaders = new String[]{"Item Name", "Qty", "Free Qty", "Purchase Rate", "Cost Rate", "Discount Rate", "MRP", "Batch", "UOM"};
                }
                for (int i = 0; i < nestedHeaders.length; i++) {
                    Cell cell = hasCosting ? nestedHeader.createCell(i + 16) : nestedHeader.createCell(i + 14);
                    cell.setCellValue(nestedHeaders[i]);
                    cell.setCellStyle(boldStyle);
                }

                for (BillItem bi : b.getBillItems()) {
                    Row itemRow = sheet.createRow(rowIndex++);
                    itemRow.createCell(hasCosting ? 16 : 14).setCellValue(bi.getItem().getName());
                    itemRow.createCell(hasCosting ? 17 : 15).setCellValue(bi.getPharmaceuticalBillItem().getQty());
                    itemRow.createCell(hasCosting ? 18 : 16).setCellValue(bi.getPharmaceuticalBillItem().getFreeQty());
                    itemRow.createCell(hasCosting ? 19 : 17).setCellValue(bi.getPharmaceuticalBillItem().getPurchaseRate());
                    if (hasCosting) {
                        itemRow.createCell(20).setCellValue(bi.getBillItemFinanceDetails().getLineCostRate().doubleValue());
                    }

                    Double discountRate = bi.getBillItemFinanceDetails().getLineDiscountRate() != null ? bi.getBillItemFinanceDetails().getLineDiscountRate().doubleValue() : null;
                    if (discountRate == null) {
                        if (bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate() != null) {
                            discountRate = bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate().doubleValue();
                        } else {
                            discountRate = 0.0;
                        }
                    }

                    itemRow.createCell(hasCosting ? 21 : 18).setCellValue(discountRate);
                    itemRow.createCell(hasCosting ? 22 : 19).setCellValue(bi.getPharmaceuticalBillItem().getRetailRate());
                    itemRow.createCell(hasCosting ? 23 : 20).setCellValue(bi.getPharmaceuticalBillItem().getItemBatch().getBatchNo());
                    itemRow.createCell(hasCosting ? 24 : 21).setCellValue(bi.getItem().getMeasurementUnit() != null ? bi.getItem().getMeasurementUnit().getName() : "");
                }
            }

            Row footer = sheet.createRow(rowIndex++);
            Cell footerLabel = footer.createCell(0);
            footerLabel.setCellValue("Total");
            footerLabel.setCellStyle(boldStyle);
            sheet.addMergedRegion(new CellRangeAddress(rowIndex - 1, rowIndex - 1, 0, 8));

            footer.createCell(9).setCellValue(totalCashPurchase);
            footer.createCell(10).setCellValue(totalCreditPurchase);
            if (hasCosting) {
                footer.createCell(11).setCellValue(totalCashCost);
                footer.createCell(12).setCellValue(totalCreditCost);
            }
            footer.createCell(hasCosting ? 13 : 11).setCellValue(totalCashSale);
            footer.createCell(hasCosting ? 14 : 12).setCellValue(totalCreditSale);

            workbook.write(out);
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage());
        }
    }

    public void exportGrnReturnReportToPdf() {
        boolean hasCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=GRN_Return_Report_"+dates+".pdf");
        
        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            com.itextpdf.text.Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
            com.itextpdf.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 10);

            document.add(new Paragraph("GRN Return Report", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            document.add(new Paragraph("Date: " + sdf.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            Map<String, Object> filters = getFiltersForGRNDetailReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }
            PdfPTable mainTable = new PdfPTable(hasCosting ? 12 : 11);
            mainTable.setWidthPercentage(100);

            if (hasCosting) {
                mainTable.setWidths(new float[]{2f, 2f, 2f, 2f, 2.5f, 2f, 2f, 2f, 2f, 2f, 2f, 12f});
            } else {
                mainTable.setWidths(new float[]{2f, 2f, 2f, 2f, 2.5f, 2f, 2f, 2f, 2f, 2f, 12f});
            }

            String[] headers = {"Return No", "GRN No", "GRN Invoice No", "GRN Date", "Reference Institution", "Created At", "Approved At", "Supplier", "Purchase Value", "Sale Value", "Purchase Details"};
            if (hasCosting) {
                headers = new String[]{"Return No", "GRN No", "GRN Invoice No", "GRN Date", "Reference Institution", "Created At", "Approved At", "Supplier", "Purchase Value", "Cost Value", "Sale Value", "Purchase Details"};
            }

            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(header, boldFont));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                mainTable.addCell(cell);
            }

            double totalPurchase = 0;
            double totalSale = 0;
            double totalCost = 0;

            for (Bill r : getBills()) {

                mainTable.addCell(new Phrase(r.getDeptId(), normalFont));
                mainTable.addCell(new Phrase(r.getReferenceBill() != null ? r.getReferenceBill().getDeptId() : "", normalFont));
                mainTable.addCell(new Phrase(r.getReferenceBill() != null ? r.getReferenceBill().getInvoiceNumber() : "", normalFont));
                mainTable.addCell(new Phrase(r.getReferenceBill() != null && r.getReferenceBill().getCreatedAt() != null ? sdf.format(r.getReferenceBill().getCreatedAt()) : "", normalFont));
                mainTable.addCell(new Phrase(r.getReferenceBill() != null && r.getReferenceBill().getReferenceInstitution() != null ? r.getReferenceBill().getReferenceInstitution().getName() : "", normalFont));
                mainTable.addCell(new Phrase(r.getCreatedAt() != null ? sdf.format(r.getCreatedAt()) : "", normalFont));
                mainTable.addCell(new Phrase(r.getReferenceBill() != null && r.getReferenceBill().getCreatedAt() != null ? sdf.format(r.getReferenceBill().getCreatedAt()) : "", normalFont));
                mainTable.addCell(new Phrase(r.getToInstitution() != null ? r.getToInstitution().getName() : "", normalFont));

                double purchase = r.getBillFinanceDetails().getLineNetTotal() != null ? r.getBillFinanceDetails().getLineNetTotal().doubleValue() : 0.0;
                double sale = r.getBillFinanceDetails().getTotalRetailSaleValue() != null ? r.getBillFinanceDetails().getTotalRetailSaleValue().doubleValue() : 0.0;
                double cost = hasCosting ? (r.getBillFinanceDetails().getTotalCostValue() != null ? r.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0.0) : 0.0;

                double adjustedPurchase = purchase > 0 ? -purchase : purchase;
                double adjustedSale = sale > 0 ? -sale : sale;
                double adjustedCost = hasCosting ? (cost > 0 ? -cost : cost) : 0.0;

                totalPurchase += adjustedPurchase;
                totalSale += adjustedSale;
                totalCost += adjustedCost;

                mainTable.addCell(new Phrase(String.format("%,.2f", adjustedPurchase), normalFont));
                if (hasCosting) {
                    mainTable.addCell(new Phrase(String.format("%,.2f", adjustedCost), normalFont));
                }
                mainTable.addCell(new Phrase(String.format("%,.2f", adjustedSale), normalFont));

                PdfPTable nested = new PdfPTable(hasCosting ? 9 : 8);
                nested.setWidthPercentage(100);
                String[] nestedHeaders = {"Item Name", "Qty", "Free Qty", "Purchase Rate", "Discount Rate", "MRP", "Batch", "UOM"};
                if (hasCosting) {
                    nestedHeaders = new String[]{"Item Name", "Qty", "Free Qty", "Purchase Rate", "Cost Rate", "Discount Rate", "MRP", "Batch", "UOM"};
                }
                for (String h : nestedHeaders) {
                    PdfPCell nh = new PdfPCell(new Phrase(h, boldFont));
                    nh.setHorizontalAlignment(Element.ALIGN_CENTER);
                    nested.addCell(nh);
                }

                for (BillItem bi : r.getBillItems()) {
                    nested.addCell(new Phrase(bi.getItem().getName(), normalFont));
                    nested.addCell(new Phrase(String.valueOf(bi.getPharmaceuticalBillItem().getQty()), normalFont));
                    nested.addCell(new Phrase(String.valueOf(bi.getPharmaceuticalBillItem().getFreeQty()), normalFont));
                    nested.addCell(new Phrase(String.format("%,.2f", bi.getPharmaceuticalBillItem().getPurchaseRate()), normalFont));
                    if (hasCosting) {
                        nested.addCell(new Phrase(String.format("%,.2f", bi.getBillItemFinanceDetails().getLineCostRate()), normalFont));
                    }
                    Double discountRate = bi.getBillItemFinanceDetails().getLineDiscountRate() != null ? bi.getBillItemFinanceDetails().getLineDiscountRate().doubleValue() : null;
                    if (discountRate == null) {
                        if (bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate() != null) {
                            discountRate = bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate().doubleValue();
                        } else {
                            discountRate = 0.0;
                        }
                    }
                    nested.addCell(new Phrase(String.format("%,.2f", discountRate), normalFont));
                    nested.addCell(new Phrase(String.format("%,.2f", bi.getPharmaceuticalBillItem().getRetailRate()), normalFont));
                    nested.addCell(new Phrase(bi.getPharmaceuticalBillItem().getItemBatch().getBatchNo(), normalFont));
                    nested.addCell(new Phrase(bi.getItem().getMeasurementUnit() != null ? bi.getItem().getMeasurementUnit().getName() : "", normalFont));
                }

                PdfPCell nestedCell = new PdfPCell(nested);
                mainTable.addCell(nestedCell);
            }

            PdfPCell footerLabel = new PdfPCell(new Phrase("Total", boldFont));
            footerLabel.setColspan(8);
            footerLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
            mainTable.addCell(footerLabel);

            mainTable.addCell(new Phrase(String.format("%,.2f", totalPurchase), boldFont));
            if (hasCosting) {
                mainTable.addCell(new Phrase(String.format("%,.2f", totalCost), boldFont));
            }
            mainTable.addCell(new Phrase(String.format("%,.2f", totalSale), boldFont));
            mainTable.addCell(new Phrase("", boldFont));

            document.add(mainTable);
            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage());
        }
    }

    public void exportGrnReturnReportToExcel() {
        boolean hasCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=GRN_Return_Report_"+dates+".xlsx");

        SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy hh:mm a");
        Map<String, Object> filters = getFiltersForGRNDetailReport();
        
        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("GRN Return Report");
            int rowIndex = 0;
            if (filters != null && !filters.isEmpty()) {
                rowIndex = addMetaDataToExcelSheet(workbook, sheet, rowIndex, "GRN Return Report", filters);
            }
            XSSFFont boldFont = workbook.createFont();
            boldFont.setBold(true);

            CellStyle boldStyle = workbook.createCellStyle();
            boldStyle.setFont(boldFont);


            String[] headers = {"Return No", "GRN No", "GRN Invoice No", "GRN Date", "Reference Institution", "Created At", "Approved At", "Supplier", "Purchase Value", "Sale Value", "Purchase Details"};

            if (hasCosting) {
                headers = new String[]{"Return No", "GRN No", "GRN Invoice No", "GRN Date", "Reference Institution", "Created At", "Approved At", "Supplier", "Purchase Value", "Cost Value", "Sale Value", "Purchase Details"};
            }

            Row columnHeader = sheet.createRow(rowIndex++);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = columnHeader.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(boldStyle);
            }

            double totalPurchase = 0;
            double totalSale = 0;
            double totalCost = 0;

            for (Bill r : getBills()) {
                Row row = sheet.createRow(rowIndex++);
                int col = 0;

                row.createCell(col++).setCellValue(r.getDeptId());
                row.createCell(col++).setCellValue(r.getReferenceBill() != null ? r.getReferenceBill().getDeptId() : "");
                row.createCell(col++).setCellValue(r.getReferenceBill() != null ? r.getReferenceBill().getInvoiceNumber() : "");
                row.createCell(col++).setCellValue(r.getReferenceBill() != null && r.getReferenceBill().getCreatedAt() != null ? sdf.format(r.getReferenceBill().getCreatedAt()) : "");
                row.createCell(col++).setCellValue(r.getReferenceBill() != null && r.getReferenceBill().getReferenceInstitution() != null ? r.getReferenceBill().getReferenceInstitution().getName() : "");
                row.createCell(col++).setCellValue(r.getCreatedAt() != null ? sdf.format(r.getCreatedAt()) : "");
                row.createCell(col++).setCellValue(r.getReferenceBill() != null && r.getReferenceBill().getCreatedAt() != null ? sdf.format(r.getReferenceBill().getCreatedAt()) : "");
                row.createCell(col++).setCellValue(r.getToInstitution() != null ? r.getToInstitution().getName() : "");

                double purchase = r.getBillFinanceDetails().getLineNetTotal() != null ? r.getBillFinanceDetails().getLineNetTotal().doubleValue() : 0.0;
                double sale = r.getBillFinanceDetails().getTotalRetailSaleValue() != null ? r.getBillFinanceDetails().getTotalRetailSaleValue().doubleValue() : 0.0;
                double cost = hasCosting ? (r.getBillFinanceDetails().getTotalCostValue() != null ? r.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0.0) : 0.0;

                double adjustedPurchase = purchase > 0 ? -purchase : purchase;
                double adjustedSale = sale > 0 ? -sale : sale;
                double adjustedCost = hasCosting ? (cost > 0 ? -cost : cost) : 0.0;

                totalPurchase += adjustedPurchase;
                totalSale += adjustedSale;
                if (hasCosting) {
                    totalCost += adjustedCost;
                }

                row.createCell(col++).setCellValue(adjustedPurchase);
                if (hasCosting) {
                    row.createCell(col++).setCellValue(adjustedCost);
                }
                row.createCell(col++).setCellValue(adjustedSale);

                Row subHeader = sheet.createRow(rowIndex++);
                String[] nestedHeaders = {"Item Name", "Qty", "Free Qty", "Purchase Rate", "Discount Rate", "MRP", "Batch", "UOM"};
                if (hasCosting) {
                    nestedHeaders = new String[]{"Item Name", "Qty", "Free Qty", "Purchase Rate", "Cost Rate", "Discount Rate", "MRP", "Batch", "UOM"};
                }

                for (int i = 0; i < nestedHeaders.length; i++) {
                    Cell cell = hasCosting ? subHeader.createCell(i + 11) : subHeader.createCell(i + 10);
                    cell.setCellValue(nestedHeaders[i]);
                    cell.setCellStyle(boldStyle);
                }

                for (BillItem bi : r.getBillItems()) {
                    Row itemRow = sheet.createRow(rowIndex++);
                    itemRow.createCell(hasCosting ? 11 : 10).setCellValue(bi.getItem().getName());
                    itemRow.createCell(hasCosting ? 12 : 11).setCellValue(bi.getPharmaceuticalBillItem().getQty());
                    itemRow.createCell(hasCosting ? 13 : 12).setCellValue(bi.getPharmaceuticalBillItem().getFreeQty());
                    itemRow.createCell(hasCosting ? 14 : 13).setCellValue(bi.getPharmaceuticalBillItem().getPurchaseRate());
                    if (hasCosting) {
                        itemRow.createCell(15).setCellValue(bi.getBillItemFinanceDetails().getLineCostRate().doubleValue());
                    }

                    Double discountRate = bi.getBillItemFinanceDetails().getLineDiscountRate() != null ? bi.getBillItemFinanceDetails().getLineDiscountRate().doubleValue() : null;
                    if (discountRate == null) {
                        if (bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate() != null) {
                            discountRate = bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate().doubleValue();
                        } else {
                            discountRate = 0.0;
                        }
                    }

                    itemRow.createCell(hasCosting ? 16 : 14).setCellValue(discountRate);
                    itemRow.createCell(hasCosting ? 17 : 15).setCellValue(bi.getPharmaceuticalBillItem().getRetailRate());
                    itemRow.createCell(hasCosting ? 18 : 16).setCellValue(bi.getPharmaceuticalBillItem().getItemBatch().getBatchNo());
                    itemRow.createCell(hasCosting ? 19 : 17).setCellValue(bi.getItem().getMeasurementUnit() != null ? bi.getItem().getMeasurementUnit().getName() : "");
                }
            }

            Row footer = sheet.createRow(rowIndex++);
            Cell totalLabel = footer.createCell(0);
            totalLabel.setCellValue("Total");
            totalLabel.setCellStyle(boldStyle);
            sheet.addMergedRegion(new CellRangeAddress(rowIndex - 1, rowIndex - 1, 0, 7));

            Cell purchaseTotalCell = footer.createCell(8);
            purchaseTotalCell.setCellValue(totalPurchase);
            purchaseTotalCell.setCellStyle(boldStyle);

            if (hasCosting) {
                Cell costTotalCell = footer.createCell(9);
                costTotalCell.setCellValue(totalCost);
                costTotalCell.setCellStyle(boldStyle);
            }

            Cell saleTotalCell = footer.createCell(hasCosting ? 10 : 9);
            saleTotalCell.setCellValue(totalSale);
            saleTotalCell.setCellStyle(boldStyle);

            workbook.write(out);
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage());
        }
    }

    public void exportGrnCancellationReportToPdf() {
        boolean hasCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=GRN_Cancellation_Report_"+dates+".pdf");
        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            com.itextpdf.text.Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
            com.itextpdf.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 10);

            document.add(new Paragraph("GRN Cancellation Report", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            document.add(new Paragraph("Date: " + sdf.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            Map<String, Object> filters = getFiltersForGRNDetailReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }
            PdfPTable mainTable = new PdfPTable(hasCosting ? 12 : 11);
            mainTable.setWidthPercentage(100);
            if (hasCosting) {
                mainTable.setWidths(new float[]{2f, 2f, 2f, 2f, 2.5f, 2f, 2f, 2f, 2f, 2f, 2f, 6f});
            } else {
                mainTable.setWidths(new float[]{2f, 2f, 2f, 2f, 2.5f, 2f, 2f, 2f, 2f, 2f, 6f});
            }

            String[] headers = {"Cancelled No", "GRN No", "GRN Invoice No", "GRN Date", "Reference Institution", "Created At", "Approved At", "Supplier", "Purchase Value", "Sale Value", "Purchase Details"};
            if (hasCosting) {
                headers = new String[]{"Cancelled No", "GRN No", "GRN Invoice No", "GRN Date", "Reference Institution", "Created At", "Approved At", "Supplier", "Purchase Value", "Cost Value", "Sale Value", "Purchase Details"};
            }
            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(header, boldFont));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                mainTable.addCell(cell);
            }

            double totalPurchase = 0;
            double totalSale = 0;
            double totalCost = 0;

            for (Bill cb : getBills()) {

                mainTable.addCell(new Phrase(cb.getDeptId() != null ? cb.getDeptId() : "", normalFont));
                mainTable.addCell(new Phrase(cb.getReferenceBill() != null && cb.getReferenceBill().getDeptId() != null ? cb.getReferenceBill().getDeptId() : "", normalFont));
                mainTable.addCell(new Phrase(cb.getInvoiceNumber() != null ? cb.getInvoiceNumber() : "", normalFont));
                mainTable.addCell(new Phrase(cb.getReferenceBill() != null && cb.getReferenceBill().getCreatedAt() != null ? sdf.format(cb.getReferenceBill().getCreatedAt()) : "", normalFont));
                mainTable.addCell(new Phrase(cb.getReferenceInstitution() != null && cb.getReferenceInstitution().getName() != null ? cb.getReferenceInstitution().getName() : "", normalFont));
                mainTable.addCell(new Phrase(cb.getCreatedAt() != null ? sdf.format(cb.getCreatedAt()) : "", normalFont));
                mainTable.addCell(new Phrase(cb.getReferenceBill() != null && cb.getReferenceBill().getCreatedAt() != null ? sdf.format(cb.getReferenceBill().getCreatedAt()) : "", normalFont));
                mainTable.addCell(new Phrase(cb.getFromInstitution() != null && cb.getFromInstitution().getName() != null ? cb.getFromInstitution().getName() : "", normalFont));

                Double purchaseObj = cb.getBillFinanceDetails() != null ? cb.getBillFinanceDetails().getLineNetTotal().doubleValue() : null;
                Double saleObj = cb.getBillFinanceDetails() != null ? cb.getBillFinanceDetails().getTotalRetailSaleValue().doubleValue() : null;
                Double costObj = hasCosting ? (cb.getBillFinanceDetails() != null ? cb.getBillFinanceDetails().getTotalCostValue().doubleValue() : null) : null;

                double purchase = purchaseObj != null ? purchaseObj : 0;
                double sale = saleObj != null ? saleObj : 0;
                double cost = hasCosting ? (costObj != null ? costObj : 0) : 0;

                double adjustedPurchase = purchase > 0 ? -purchase : purchase;
                double adjustedSale = sale > 0 ? -sale : sale;
                double adjustedCost = hasCosting ? (cost > 0 ? -cost : cost) : 0.0;

                totalPurchase += adjustedPurchase;
                totalSale += adjustedSale;
                if (hasCosting) {
                    totalCost += adjustedCost;
                }

                mainTable.addCell(new Phrase(String.format("%,.2f", adjustedPurchase), normalFont));
                if (hasCosting) {
                    mainTable.addCell(new Phrase(String.format("%,.2f", adjustedCost), normalFont));
                }
                mainTable.addCell(new Phrase(String.format("%,.2f", adjustedSale), normalFont));

                PdfPTable nested = new PdfPTable(hasCosting ? 9 : 8);
                nested.setWidthPercentage(100);
                String[] nestedHeaders = {"Item Name", "Qty", "Free Qty", "Purchase Rate", "Discount Rate", "MRP", "Batch", "UOM"};
                if (hasCosting) {
                    nestedHeaders = new String[]{"Item Name", "Qty", "Free Qty", "Purchase Rate", "Cost Rate", "Discount Rate", "MRP", "Batch", "UOM"};
                }
                for (String h : nestedHeaders) {
                    PdfPCell nh = new PdfPCell(new Phrase(h, boldFont));
                    nh.setHorizontalAlignment(Element.ALIGN_CENTER);
                    nested.addCell(nh);
                }

                if (cb.getBillItems() != null) {
                    for (BillItem bi : cb.getBillItems()) {
                        nested.addCell(new Phrase(bi.getItem() != null && bi.getItem().getName() != null ? bi.getItem().getName() : "", normalFont));
                        nested.addCell(new Phrase(bi.getPharmaceuticalBillItem() != null ? String.valueOf(bi.getPharmaceuticalBillItem().getQty()) : "", normalFont));
                        nested.addCell(new Phrase(bi.getPharmaceuticalBillItem() != null ? String.valueOf(bi.getPharmaceuticalBillItem().getFreeQty()) : "", normalFont));
                        nested.addCell(new Phrase(bi.getPharmaceuticalBillItem() != null ? String.format("%,.2f", bi.getPharmaceuticalBillItem().getPurchaseRate()) : "", normalFont));
                        if (hasCosting) {
                            nested.addCell(new Phrase(bi.getBillItemFinanceDetails() != null ? String.format("%,.2f", bi.getBillItemFinanceDetails().getLineCostRate()) : "", normalFont));
                        }
                        Double discountRate = bi.getBillItemFinanceDetails().getLineDiscountRate() != null ? bi.getBillItemFinanceDetails().getLineDiscountRate().doubleValue() : null;
                        if (discountRate == null) {
                            if (bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate() != null) {
                                discountRate = bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate().doubleValue();
                            } else {
                                discountRate = 0.0;
                            }
                        }
                        nested.addCell(new Phrase(String.format("%,.2f", discountRate), normalFont));
                        nested.addCell(new Phrase(bi.getPharmaceuticalBillItem() != null ? String.format("%,.2f", bi.getPharmaceuticalBillItem().getRetailRate()) : "", normalFont));
                        nested.addCell(new Phrase(bi.getPharmaceuticalBillItem() != null && bi.getPharmaceuticalBillItem().getItemBatch() != null && bi.getPharmaceuticalBillItem().getItemBatch().getBatchNo() != null ? bi.getPharmaceuticalBillItem().getItemBatch().getBatchNo() : "", normalFont));
                        nested.addCell(new Phrase(bi.getItem() != null && bi.getItem().getMeasurementUnit() != null && bi.getItem().getMeasurementUnit().getName() != null ? bi.getItem().getMeasurementUnit().getName() : "", normalFont));
                    }
                }

                PdfPCell nestedCell = new PdfPCell(nested);
                mainTable.addCell(nestedCell);
            }

            PdfPCell footerLabel = new PdfPCell(new Phrase("Total", boldFont));
            footerLabel.setColspan(8);
            footerLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
            mainTable.addCell(footerLabel);

            mainTable.addCell(new Phrase(String.format("%,.2f", totalPurchase), boldFont));
            if (hasCosting) {
                mainTable.addCell(new Phrase(String.format("%,.2f", totalCost), boldFont));
            }
            mainTable.addCell(new Phrase(String.format("%,.2f", totalSale), boldFont));
            mainTable.addCell(new Phrase("", boldFont));

            document.add(mainTable);
            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage());
        }
    }

    public void exportGrnCancellationReportToExcel() {
        boolean hasCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());
        
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=GRN_Cancellation_Report_"+dates+".xlsx");

        SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy hh:mm a");
        Map<String, Object> filters = getFiltersForGRNDetailReport();
        
        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("GRN Cancellation Report");
            int rowIndex = 0;
            
            if (filters != null && !filters.isEmpty()) {
                rowIndex = addMetaDataToExcelSheet(workbook, sheet, rowIndex, "GRN Cancellation Report", filters);
            }

            XSSFFont boldFont = workbook.createFont();
            boldFont.setBold(true);

            CellStyle boldStyle = workbook.createCellStyle();
            boldStyle.setFont(boldFont);


            Row headerRow = sheet.createRow(rowIndex++);
            String[] headers = {"Cancelled No", "GRN No", "GRN Invoice No", "GRN Date", "Reference Institution", "Created At", "Approved At", "Supplier", "Purchase Value", "Sale Value", "Purchase Details"};
            if (hasCosting) {
                headers = new String[]{"Cancelled No", "GRN No", "GRN Invoice No", "GRN Date", "Reference Institution", "Created At", "Approved At", "Supplier", "Purchase Value", "Cost Value", "Sale Value", "Purchase Details"};
            }
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(boldStyle);
            }

            double totalPurchase = 0;
            double totalSale = 0;
            double totalCost = 0;

            for (Bill cb : getBills()) {
                Row row = sheet.createRow(rowIndex++);

                row.createCell(0).setCellValue(cb.getDeptId() != null ? cb.getDeptId() : "");
                row.createCell(1).setCellValue(cb.getReferenceBill() != null && cb.getReferenceBill().getDeptId() != null ? cb.getReferenceBill().getDeptId() : "");
                row.createCell(2).setCellValue(cb.getInvoiceNumber() != null ? cb.getInvoiceNumber() : "");
                row.createCell(3).setCellValue(cb.getReferenceBill() != null && cb.getReferenceBill().getCreatedAt() != null ? sdf.format(cb.getReferenceBill().getCreatedAt()) : "");
                row.createCell(4).setCellValue(cb.getReferenceInstitution() != null && cb.getReferenceInstitution().getName() != null ? cb.getReferenceInstitution().getName() : "");
                row.createCell(5).setCellValue(cb.getCreatedAt() != null ? sdf.format(cb.getCreatedAt()) : "");
                row.createCell(6).setCellValue(cb.getReferenceBill() != null && cb.getReferenceBill().getCreatedAt() != null ? sdf.format(cb.getReferenceBill().getCreatedAt()) : "");
                row.createCell(7).setCellValue(cb.getFromInstitution() != null && cb.getFromInstitution().getName() != null ? cb.getFromInstitution().getName() : "");

                Double purchaseObj = cb.getBillFinanceDetails() != null ? cb.getBillFinanceDetails().getLineNetTotal().doubleValue() : null;
                Double saleObj = cb.getBillFinanceDetails() != null ? cb.getBillFinanceDetails().getTotalRetailSaleValue().doubleValue() : null;
                Double costObj = hasCosting ? (cb.getBillFinanceDetails() != null ? cb.getBillFinanceDetails().getTotalCostValue().doubleValue() : null) : null;

                double purchase = purchaseObj != null ? purchaseObj : 0;
                double sale = saleObj != null ? saleObj : 0;
                double cost = hasCosting ? (costObj != null ? costObj : 0) : 0;

                double adjustedPurchase = purchase > 0 ? -purchase : purchase;
                double adjustedSale = sale > 0 ? -sale : sale;
                double adjustedCost = hasCosting ? (cost > 0 ? -cost : cost) : 0.0;

                totalPurchase += adjustedPurchase;
                totalSale += adjustedSale;
                if (hasCosting) {
                    totalCost += adjustedCost;
                }

                row.createCell(8).setCellValue(adjustedPurchase);
                if (hasCosting) {
                    row.createCell(9).setCellValue(adjustedCost);
                }
                row.createCell(hasCosting ? 10 : 9).setCellValue(adjustedSale);

                Row nestedHeader = sheet.createRow(rowIndex++);
                String[] nestedHeaders = {"Item Name", "Qty", "Free Qty", "Purchase Rate", "Discount Rate", "MRP", "Batch", "UOM"};
                if (hasCosting) {
                    nestedHeaders = new String[]{"Item Name", "Qty", "Free Qty", "Purchase Rate", "Cost Rate", "Discount Rate", "MRP", "Batch", "UOM"};
                }
                for (int i = 0; i < nestedHeaders.length; i++) {
                    Cell cell = hasCosting ? nestedHeader.createCell(i + 11) : nestedHeader.createCell(i + 10);
                    cell.setCellValue(nestedHeaders[i]);
                    cell.setCellStyle(boldStyle);
                }

                if (cb.getBillItems() != null) {
                    for (BillItem bi : cb.getBillItems()) {
                        Row itemRow = sheet.createRow(rowIndex++);
                        itemRow.createCell(hasCosting ? 11 : 10).setCellValue(bi.getItem() != null && bi.getItem().getName() != null ? bi.getItem().getName() : "");
                        itemRow.createCell(hasCosting ? 12 : 11).setCellValue(bi.getPharmaceuticalBillItem() != null ? bi.getPharmaceuticalBillItem().getQty() : 0);
                        itemRow.createCell(hasCosting ? 13 : 12).setCellValue(bi.getPharmaceuticalBillItem() != null ? bi.getPharmaceuticalBillItem().getFreeQty() : 0);
                        itemRow.createCell(hasCosting ? 14 : 13).setCellValue(bi.getPharmaceuticalBillItem() != null ? bi.getPharmaceuticalBillItem().getPurchaseRate() : 0);
                        if (hasCosting) {
                            itemRow.createCell(15).setCellValue(bi.getBillItemFinanceDetails() != null ? bi.getBillItemFinanceDetails().getLineCostRate().doubleValue() : 0);
                        }

                        Double discountRate = bi.getBillItemFinanceDetails().getLineDiscountRate() != null ? bi.getBillItemFinanceDetails().getLineDiscountRate().doubleValue() : null;
                        if (discountRate == null) {
                            if (bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate() != null) {
                                discountRate = bi.getReferanceBillItem().getBillItemFinanceDetails().getLineDiscountRate().doubleValue();
                            } else {
                                discountRate = 0.0;
                            }
                        }

                        itemRow.createCell(hasCosting ? 16 : 14).setCellValue(discountRate);
                        itemRow.createCell(hasCosting ? 17 : 15).setCellValue(bi.getPharmaceuticalBillItem() != null ? bi.getPharmaceuticalBillItem().getRetailRate() : 0);
                        itemRow.createCell(hasCosting ? 18 : 16).setCellValue(bi.getPharmaceuticalBillItem() != null && bi.getPharmaceuticalBillItem().getItemBatch() != null && bi.getPharmaceuticalBillItem().getItemBatch().getBatchNo() != null ? bi.getPharmaceuticalBillItem().getItemBatch().getBatchNo() : "");
                        itemRow.createCell(hasCosting ? 19 : 17).setCellValue(bi.getItem() != null && bi.getItem().getMeasurementUnit() != null && bi.getItem().getMeasurementUnit().getName() != null ? bi.getItem().getMeasurementUnit().getName() : "");
                    }
                }
            }

            Row footerRow = sheet.createRow(rowIndex++);
            Cell footerLabel = footerRow.createCell(0);
            footerLabel.setCellValue("Total");
            footerLabel.setCellStyle(boldStyle);
            sheet.addMergedRegion(new CellRangeAddress(rowIndex - 1, rowIndex - 1, 0, 7));

            Cell purchaseTotalCell = footerRow.createCell(8);
            purchaseTotalCell.setCellValue(totalPurchase);
            purchaseTotalCell.setCellStyle(boldStyle);

            if (hasCosting) {
                Cell costTotalCell = footerRow.createCell(9);
                costTotalCell.setCellValue(totalCost);
                costTotalCell.setCellStyle(boldStyle);
            }

            Cell saleTotalCell = footerRow.createCell(hasCosting ? 10 : 9);
            saleTotalCell.setCellValue(totalSale);
            saleTotalCell.setCellStyle(boldStyle);

            workbook.write(out);
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage());
        }
    }
    
    public void exportSummaryReportToPdf() {
        boolean hasCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=GRN_Summary_Report_" + dates + ".pdf");
        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            com.itextpdf.text.Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
            com.itextpdf.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 10);

            // ── Title & timestamp ──────────────────────────────────────────
            document.add(new Paragraph("GRN Summary Report",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            document.add(new Paragraph("Date: " + sdf.format(new Date()),
                    FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            // ── Optional filter info table (same pattern as reference) ─────
            Map<String, Object> filters = getFiltersForGRNDetailReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            // ── Decide column count based on costing flag ──────────────────
            //    Columns: Label | Purchase Value | Sale Value | [Cost Value] | Net Total
            int colCount = hasCosting ? 5 : 4;
            PdfPTable mainTable = new PdfPTable(colCount);
            mainTable.setWidthPercentage(100);

            if (hasCosting) {
                mainTable.setWidths(new float[]{6f, 3f, 3f, 3f, 3f});
            } else {
                mainTable.setWidths(new float[]{6f, 3f, 3f, 3f});
            }

            // ── Header row ─────────────────────────────────────────────────
            String[] headers = hasCosting
                    ? new String[]{"", "Purchase Value", "Sale Value", "Cost Value", "Net Total"}
                    : new String[]{"", "Purchase Value", "Sale Value", "Net Total"};

            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(header, boldFont));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setBackgroundColor(BaseColor.LIGHT_GRAY);
                mainTable.addCell(cell);
            }

            // ── Running totals ─────────────────────────────────────────────
            double grandTotalPurchase = 0;
            double grandTotalSale     = 0;
            double grandTotalCost     = 0;
            double grandTotalNet      = 0;

            // ── Data rows — driven by the same getData() list the table uses ─
            for (String1Value1 s : getData()) {

                // Label column (s.string)
                PdfPCell labelCell = new PdfPCell(new Phrase(
                        s.getString() != null ? s.getString() : "", normalFont));
                labelCell.setHorizontalAlignment(Element.ALIGN_LEFT);
                mainTable.addCell(labelCell);

                // Purchase Value (s.value)
                PdfPCell purchaseCell = new PdfPCell(new Phrase(
                        String.format("%,.2f", s.getValue()), normalFont));
                purchaseCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                mainTable.addCell(purchaseCell);

                // Sale Value (s.value2)
                PdfPCell saleCell = new PdfPCell(new Phrase(
                        String.format("%,.2f", s.getValue2()), normalFont));
                saleCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                mainTable.addCell(saleCell);

                // Cost Value (s.value3) — only when costing is enabled
                double cost = 0.0;
                if (hasCosting) {
                    cost = s.getValue3();
                    PdfPCell costCell = new PdfPCell(new Phrase(
                            String.format("%,.2f", cost), normalFont));
                    costCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                    mainTable.addCell(costCell);
                }

                // Net Total (s.value4)
                PdfPCell netCell = new PdfPCell(new Phrase(
                        String.format("%,.2f", s.getValue4()), normalFont));
                netCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                mainTable.addCell(netCell);

                // Accumulate totals
                grandTotalPurchase += s.getValue();
                grandTotalSale     += s.getValue2();
                grandTotalCost     += hasCosting ? s.getValue3() : 0.0;
                grandTotalNet      += s.getValue4();
                            }

            // ── Footer / totals row ────────────────────────────────────────
            PdfPCell footerLabel = new PdfPCell(new Phrase("Total", boldFont));
            footerLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
            footerLabel.setBackgroundColor(BaseColor.LIGHT_GRAY);
            mainTable.addCell(footerLabel);

            PdfPCell totalPurchaseCell = new PdfPCell(new Phrase(
                    String.format("%,.2f", grandTotalPurchase), boldFont));
            totalPurchaseCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totalPurchaseCell.setBackgroundColor(BaseColor.LIGHT_GRAY);
            mainTable.addCell(totalPurchaseCell);

            PdfPCell totalSaleCell = new PdfPCell(new Phrase(
                    String.format("%,.2f", grandTotalSale), boldFont));
            totalSaleCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totalSaleCell.setBackgroundColor(BaseColor.LIGHT_GRAY);
            mainTable.addCell(totalSaleCell);

            if (hasCosting) {
                PdfPCell totalCostCell = new PdfPCell(new Phrase(
                        String.format("%,.2f", grandTotalCost), boldFont));
                totalCostCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                totalCostCell.setBackgroundColor(BaseColor.LIGHT_GRAY);
                mainTable.addCell(totalCostCell);
            }

            PdfPCell totalNetCell = new PdfPCell(new Phrase(
                    String.format("%,.2f", grandTotalNet), boldFont));
            totalNetCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totalNetCell.setBackgroundColor(BaseColor.LIGHT_GRAY);
            mainTable.addCell(totalNetCell);

            document.add(mainTable);
            document.close();
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName())
                  .log(Level.SEVERE, e.getMessage());
        }
    }
    
    
    public void exportSummaryReportToExcel() {
        boolean hasCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=Summary_Report_" + dates + ".xlsx");

        SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy hh:mm a");
        Map<String, Object> filters = getFiltersForGRNDetailReport();

        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("Summary Report");
            int rowIndex = 0;

            // ── Meta / filter info block (same as reference) ───────────────
            if (filters != null && !filters.isEmpty()) {
                rowIndex = addMetaDataToExcelSheet(workbook, sheet, rowIndex, "Summary Report", filters);
            }

            // ── Font & cell styles ─────────────────────────────────────────
            XSSFFont boldFont = workbook.createFont();
            boldFont.setBold(true);

            CellStyle boldStyle = workbook.createCellStyle();
            boldStyle.setFont(boldFont);

            CellStyle boldRightStyle = workbook.createCellStyle();
            boldRightStyle.setFont(boldFont);
            boldRightStyle.setAlignment(HorizontalAlignment.RIGHT);

            CellStyle numberStyle = workbook.createCellStyle();
            DataFormat format = workbook.createDataFormat();
            numberStyle.setDataFormat(format.getFormat("#,##0.00"));
            numberStyle.setAlignment(HorizontalAlignment.RIGHT);

            CellStyle boldNumberStyle = workbook.createCellStyle();
            boldNumberStyle.setFont(boldFont);
            boldNumberStyle.setDataFormat(format.getFormat("#,##0.00"));
            boldNumberStyle.setAlignment(HorizontalAlignment.RIGHT);

            // ── Header row ─────────────────────────────────────────────────
            Row headerRow = sheet.createRow(rowIndex++);
            String[] headers = hasCosting
                    ? new String[]{"", "Purchase Value", "Sale Value", "Cost Value", "Net Total"}
                    : new String[]{"", "Purchase Value", "Sale Value", "Net Total"};

            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(boldStyle);
            }

            // ── Running totals ─────────────────────────────────────────────
            double grandTotalPurchase = 0;
            double grandTotalSale     = 0;
            double grandTotalCost     = 0;
            double grandTotalNet      = 0;

            // ── Data rows ──────────────────────────────────────────────────
            for (String1Value1 s : getData()) {  // replace getData() with your actual getter
                Row row = sheet.createRow(rowIndex++);

                // Column 0 — Label
                row.createCell(0).setCellValue(s.getString() != null ? s.getString() : "");

                // Column 1 — Purchase Value
                Cell purchaseCell = row.createCell(1);
                purchaseCell.setCellValue(s.getValue());
                purchaseCell.setCellStyle(numberStyle);

                // Column 2 — Sale Value
                Cell saleCell = row.createCell(2);
                saleCell.setCellValue(s.getValue2());
                saleCell.setCellStyle(numberStyle);

                // Column 3 — Cost Value (only when costing enabled)
                if (hasCosting) {
                    Cell costCell = row.createCell(3);
                    costCell.setCellValue(s.getValue3());
                    costCell.setCellStyle(numberStyle);
                }

                // Column 3 or 4 — Net Total
                Cell netCell = row.createCell(hasCosting ? 4 : 3);
                netCell.setCellValue(s.getValue4());
                netCell.setCellStyle(numberStyle);

                // Accumulate totals
                grandTotalPurchase += s.getValue();
                grandTotalSale     += s.getValue2();
                grandTotalCost     += hasCosting ? s.getValue3() : 0.0;
                grandTotalNet      += s.getValue4();
            }

            // ── Footer / totals row ────────────────────────────────────────
            Row footerRow = sheet.createRow(rowIndex++);

            Cell footerLabel = footerRow.createCell(0);
            footerLabel.setCellValue("Total");
            footerLabel.setCellStyle(boldStyle);

            Cell totalPurchaseCell = footerRow.createCell(1);
            totalPurchaseCell.setCellValue(grandTotalPurchase);
            totalPurchaseCell.setCellStyle(boldNumberStyle);

            Cell totalSaleCell = footerRow.createCell(2);
            totalSaleCell.setCellValue(grandTotalSale);
            totalSaleCell.setCellStyle(boldNumberStyle);

            if (hasCosting) {
                Cell totalCostCell = footerRow.createCell(3);
                totalCostCell.setCellValue(grandTotalCost);
                totalCostCell.setCellStyle(boldNumberStyle);
            }

            Cell totalNetCell = footerRow.createCell(hasCosting ? 4 : 3);
            totalNetCell.setCellValue(grandTotalNet);
            totalNetCell.setCellStyle(boldNumberStyle);

            // ── Auto-size all columns for clean layout ─────────────────────
            int totalCols = hasCosting ? 5 : 4;
            for (int i = 0; i < totalCols; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage());
        }
    }

    @Deprecated
    public void createConsumptionReportTable() {
        reportTimerController.trackReportExecution(() -> {
            resetFields();
            List<BillTypeAtomic> disposalBillTypes = new ArrayList<>();
            disposalBillTypes.add(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE);
            disposalBillTypes.add(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN);
            disposalBillTypes.add(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED);

            switch (reportType) {
                case "byBillItem":
                    generateConsumptionReportTableByBillItems(disposalBillTypes);
                    break;

                case "byBill":
                    if (item != null) {
                        JsfUtil.addErrorMessage("You can not use List By Bill when an item is selected");
                        return;
                    }
                    if (category != null) {
                        JsfUtil.addErrorMessage("You can not use List By Bill when a category is selected");
                        return;
                    }
                    generateConsumptionReportTableByBill(disposalBillTypes);
                    break;

                case "summeryReport":
                case "categoryWise":
                    generateConsumptionReportTableByDepartmentAndCategoryWise(disposalBillTypes);
                    break;

                default:
                    throw new IllegalArgumentException("Invalid report type: " + reportType);
            }
        }, InventoryReports.CONSUMPTION_REPORT, sessionController.getLoggedUser());
    }

    public void createConsumptionReportTableDto() {
        reportTimerController.trackReportExecution(() -> {
            resetConsumptionDtoFields();
            List<BillTypeAtomic> disposalBillTypes = new ArrayList<>();
            disposalBillTypes.add(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE);
            disposalBillTypes.add(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN);
            disposalBillTypes.add(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED);

            switch (reportType) {
                case "byBill":
                    generateConsumptionByBillDto(disposalBillTypes);
                    break;
                case "byBillItem":
                    generateConsumptionByBillItemDto(disposalBillTypes);
                    break;
                case "summeryReport":
                case "categoryWise":
                    generateConsumptionSummaryAndCategoryDto(disposalBillTypes);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid report type: " + reportType);
            }
        }, InventoryReports.CONSUMPTION_REPORT, sessionController.getLoggedUser());
    }

    private void resetConsumptionDtoFields() {
        consumptionBillDtos = new ArrayList<>();
        consumptionBillItemDtos = new ArrayList<>();
        consumptionCategoryDtoMap = new HashMap<>();
        totalPurchase = 0.0;
        totalCostValue = 0.0;
        totalRetailValue = 0.0;
        totalSaleValue = 0.0;
        departmentTotals = new HashMap<>();
    }

    public void generateConsumptionByBillDto(List<BillTypeAtomic> billTypeAtomics) {
        try {
            // With an item-level filter, each bill's values are the sum of its matching items only,
            // so the totals reconcile with the By Bill Item report under the same filters.
            boolean itemLevelFilter = item != null || category != null || dosageForm != null;
            String groupedColumns = "b.id, b.deptId, b.invoiceNumber, "
                    + "toDept.name, "
                    + "b.cancelled, b.fullReturned, "
                    + "cb.id, cb.deptId, "
                    + "rb.id, rb.deptId, "
                    + "obb.id, obb.deptId, ";
            String trailingColumns = "b.createdAt, wu.name, b.comments, b.billTypeAtomic ";

            StringBuilder jpql = new StringBuilder();
            jpql.append("SELECT ").append(groupedColumns);
            if (itemLevelFilter) {
                jpql.append("SUM(bifd.valueAtPurchaseRate), SUM(bifd.valueAtCostRate), SUM(bifd.valueAtRetailRate), ");
            } else {
                jpql.append("bfd.totalPurchaseValue, bfd.totalCostValue, bfd.totalRetailSaleValue, ");
            }
            jpql.append(trailingColumns);
            if (itemLevelFilter) {
                jpql.append("FROM BillItem bi ");
                jpql.append("JOIN bi.bill b ");
                jpql.append("LEFT JOIN bi.item i ");
                jpql.append("LEFT JOIN bi.billItemFinanceDetails bifd ");
            } else {
                jpql.append("FROM Bill b ");
                jpql.append("LEFT JOIN b.billFinanceDetails bfd ");
            }
            jpql.append("LEFT JOIN b.toDepartment toDept ");
            jpql.append("LEFT JOIN b.cancelledBill cb ");
            jpql.append("LEFT JOIN b.refundedBill rb ");
            jpql.append("LEFT JOIN b.billedBill obb ");
            jpql.append("LEFT JOIN b.creater cr ");
            jpql.append("LEFT JOIN cr.webUserPerson wu ");
            jpql.append("WHERE (b.retired = false OR b.retired IS NULL) ");
            if (itemLevelFilter) {
                jpql.append("AND (bi.retired = false OR bi.retired IS NULL) ");
            }
            jpql.append("AND (b.completed = true OR b.billTypeAtomic = :disposalCancelBta) ");
            jpql.append("AND b.billTypeAtomic IN :billTypeAtomics ");
            jpql.append("AND b.createdAt BETWEEN :fromDate AND :toDate ");

            Map<String, Object> params = new HashMap<>();
            params.put("billTypeAtomics", billTypeAtomics);
            params.put("disposalCancelBta", BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED);
            params.put("fromDate", fromDate);
            params.put("toDate", toDate);

            if (institution != null) {
                jpql.append("AND b.institution = :institution ");
                params.put("institution", institution);
            }
            if (site != null) {
                jpql.append("AND b.department.site = :site ");
                params.put("site", site);
            }
            if (dept != null) {
                jpql.append("AND b.department = :dept ");
                params.put("dept", dept);
            }
            if (item != null) {
                jpql.append("AND bi.item = :item ");
                params.put("item", item);
            }
            if (category != null) {
                jpql.append("AND i.category = :category ");
                params.put("category", category);
            }
            if (dosageForm != null) {
                jpql.append("AND i.dosageForm = :df ");
                params.put("df", dosageForm);
            }
            if (toDepartment != null) {
                jpql.append("AND b.toDepartment = :toDept2 ");
                params.put("toDept2", toDepartment);
            }
            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                jpql.append("AND b.departmentType IN :departmentTypes ");
                params.put("departmentTypes", selectedDepartmentTypes);
            }
            if (itemLevelFilter) {
                jpql.append("GROUP BY ").append(groupedColumns).append(trailingColumns);
            }
            jpql.append("ORDER BY b.createdAt ASC");

            List<Object[]> rows = getBillFacade().findObjectsArrayByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);

            consumptionBillDtos = new ArrayList<>();
            totalPurchase = 0.0;
            totalCostValue = 0.0;
            totalRetailValue = 0.0;

            for (Object[] row : rows) {
                BillTypeAtomic bta = row[18] != null ? (BillTypeAtomic) row[18] : null;
                double valueSign = consumptionValueSign(bta);

                double rawPurchase = row[12] != null ? ((Number) row[12]).doubleValue() : 0.0;
                double rawCost = row[13] != null ? ((Number) row[13]).doubleValue() : 0.0;
                double rawRetail = row[14] != null ? ((Number) row[14]).doubleValue() : 0.0;

                double purchase = valueSign * rawPurchase;
                double cost = valueSign * rawCost;
                double retail = valueSign * rawRetail;

                ConsumptionBillDto dto = new ConsumptionBillDto(
                        row[0] != null ? ((Number) row[0]).longValue() : null,
                        (String) row[1],
                        (String) row[2],
                        (String) row[3],
                        row[4] != null ? (Boolean) row[4] : false,
                        row[5] != null ? (Boolean) row[5] : false,
                        row[6] != null ? ((Number) row[6]).longValue() : null,
                        (String) row[7],
                        row[8] != null ? ((Number) row[8]).longValue() : null,
                        (String) row[9],
                        row[10] != null ? ((Number) row[10]).longValue() : null,
                        (String) row[11],
                        purchase, cost, retail,
                        (java.util.Date) row[15],
                        (String) row[16],
                        (String) row[17]
                );

                consumptionBillDtos.add(dto);
                totalPurchase += purchase;
                totalCostValue += cost;
                totalRetailValue += retail;
            }
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating consumption by bill DTO", e);
            JsfUtil.addErrorMessage(e, "Failed to generate Consumption By Bill report.");
        }
    }

    public void generateConsumptionByBillItemDto(List<BillTypeAtomic> billTypeAtomics) {
        try {
            StringBuilder jpql = new StringBuilder();
            jpql.append("SELECT bi.id, b.id, b.deptId, b.invoiceNumber, ");
            jpql.append("toDept.name, ");
            jpql.append("i.name, cat.name, df.name, ");
            jpql.append("bi.qty, ");
            jpql.append("b.cancelled, b.fullReturned, ");
            jpql.append("cb.id, cb.deptId, ");
            jpql.append("rb.id, rb.deptId, ");
            jpql.append("obb.id, obb.deptId, ");
            jpql.append("bifd.purchaseRate, bifd.valueAtPurchaseRate, ");
            jpql.append("bifd.retailSaleRate, bifd.valueAtRetailRate, ");
            jpql.append("bifd.costRate, bifd.valueAtCostRate, ");
            jpql.append("b.createdAt, wu.name, b.comments, b.billTypeAtomic ");
            jpql.append("FROM BillItem bi ");
            jpql.append("JOIN bi.bill b ");
            jpql.append("LEFT JOIN b.toDepartment toDept ");
            jpql.append("LEFT JOIN bi.item i ");
            jpql.append("LEFT JOIN i.category cat ");
            jpql.append("LEFT JOIN i.dosageForm df ");
            jpql.append("LEFT JOIN b.cancelledBill cb ");
            jpql.append("LEFT JOIN b.refundedBill rb ");
            jpql.append("LEFT JOIN b.billedBill obb ");
            jpql.append("LEFT JOIN bi.billItemFinanceDetails bifd ");
            jpql.append("LEFT JOIN b.creater cr ");
            jpql.append("LEFT JOIN cr.webUserPerson wu ");
            jpql.append("WHERE (bi.retired = false OR bi.retired IS NULL) ");
            jpql.append("AND (b.retired = false OR b.retired IS NULL) ");
            jpql.append("AND (b.completed = true OR b.billTypeAtomic = :disposalCancelBta) ");
            jpql.append("AND b.billTypeAtomic IN :billTypeAtomics ");
            jpql.append("AND b.createdAt BETWEEN :fromDate AND :toDate ");

            Map<String, Object> params = new HashMap<>();
            params.put("billTypeAtomics", billTypeAtomics);
            params.put("disposalCancelBta", BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED);
            params.put("fromDate", fromDate);
            params.put("toDate", toDate);

            if (institution != null) {
                jpql.append("AND b.institution = :institution ");
                params.put("institution", institution);
            }
            if (site != null) {
                jpql.append("AND b.department.site = :site ");
                params.put("site", site);
            }
            if (dept != null) {
                jpql.append("AND b.department = :department ");
                params.put("department", dept);
            }
            if (category != null) {
                jpql.append("AND i.category = :category ");
                params.put("category", category);
            }
            if (dosageForm != null) {
                jpql.append("AND i.dosageForm = :df ");
                params.put("df", dosageForm);
            }
            if (item != null) {
                jpql.append("AND bi.item = :item ");
                params.put("item", item);
            }
            if (toDepartment != null) {
                jpql.append("AND b.toDepartment = :toDepartment ");
                params.put("toDepartment", toDepartment);
            }
            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                jpql.append("AND b.departmentType IN :departmentTypes ");
                params.put("departmentTypes", selectedDepartmentTypes);
            }
            jpql.append("ORDER BY b.createdAt ASC");

            List<Object[]> rows = getBillItemFacade().findObjectsArrayByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);

            consumptionBillItemDtos = new ArrayList<>();
            totalPurchase = 0.0;
            totalCostValue = 0.0;
            totalRetailValue = 0.0;

            for (Object[] row : rows) {
                BillTypeAtomic bta = row[26] != null ? (BillTypeAtomic) row[26] : null;
                double valueSign = consumptionValueSign(bta);

                double rawPurchaseVal = row[18] != null ? ((Number) row[18]).doubleValue() : 0.0;
                double rawRetailVal = row[20] != null ? ((Number) row[20]).doubleValue() : 0.0;
                double rawCostVal = row[22] != null ? ((Number) row[22]).doubleValue() : 0.0;
                double rawQty = row[8] != null ? ((Number) row[8]).doubleValue() : 0.0;

                double purchaseVal = valueSign * rawPurchaseVal;
                double retailVal = valueSign * rawRetailVal;
                double costVal = valueSign * rawCostVal;
                double qty = consumptionQty(bta, rawQty);

                ConsumptionBillItemDto dto = new ConsumptionBillItemDto(
                        row[0] != null ? ((Number) row[0]).longValue() : null,
                        row[1] != null ? ((Number) row[1]).longValue() : null,
                        (String) row[2],
                        (String) row[3],
                        (String) row[4],
                        (String) row[5],
                        (String) row[6],
                        (String) row[7],
                        qty,
                        row[9] != null ? (Boolean) row[9] : false,
                        row[10] != null ? (Boolean) row[10] : false,
                        row[11] != null ? ((Number) row[11]).longValue() : null,
                        (String) row[12],
                        row[13] != null ? ((Number) row[13]).longValue() : null,
                        (String) row[14],
                        row[15] != null ? ((Number) row[15]).longValue() : null,
                        (String) row[16],
                        row[17] != null ? ((Number) row[17]).doubleValue() : 0.0,
                        purchaseVal,
                        row[19] != null ? ((Number) row[19]).doubleValue() : 0.0,
                        retailVal,
                        row[21] != null ? ((Number) row[21]).doubleValue() : 0.0,
                        costVal,
                        (java.util.Date) row[23],
                        (String) row[24],
                        (String) row[25]
                );

                consumptionBillItemDtos.add(dto);
                totalPurchase += purchaseVal;
                totalCostValue += costVal;
                totalRetailValue += retailVal;
            }
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating consumption by bill item DTO", e);
            JsfUtil.addErrorMessage(e, "Failed to generate Consumption By Bill Item report.");
        }
    }

    public void generateConsumptionSummaryAndCategoryDto(List<BillTypeAtomic> billTypeAtomics) {
        totalSaleValue = 0.0;
        totalCostValue = 0.0;
        totalPurchase = 0.0;
        totalRetailValue = 0.0;

        List<ConsumptionCategoryItemDto> allItems = new ArrayList<>();

        for (BillTypeAtomic billType : billTypeAtomics) {
            Map<String, Object> parameters = new HashMap<>();
            // [0]=sourceDept [1]=consumptionDept [2]=category [3]=item
            // [4]=purchaseVal [5]=costVal [6]=retailVal [7]=netTotal [8]=qty
            String jpql = "SELECT "
                    + "b.department.name, "
                    + "b.toDepartment.name, "
                    + "bi.item.category.name, "
                    + "bi.item.name, "
                    + "SUM(COALESCE(bi.billItemFinanceDetails.valueAtPurchaseRate, 0.0)), "
                    + "SUM(COALESCE(bi.billItemFinanceDetails.valueAtCostRate, 0.0)), "
                    + "SUM(COALESCE(bi.billItemFinanceDetails.valueAtRetailRate, 0.0)), "
                    + "SUM(COALESCE(bi.billItemFinanceDetails.netTotal, 0.0)), "
                    + consumptionQtySumJpql(billType) + " "
                    + "FROM BillItem bi "
                    + "JOIN bi.bill b "
                    + "WHERE (bi.retired = false OR bi.retired IS NULL) "
                    + "AND (b.retired = false OR b.retired IS NULL) "
                    + "AND (b.completed = true OR b.billTypeAtomic = :disposalCancelBta) "
                    + "AND bi.billItemFinanceDetails IS NOT NULL "
                    + "AND b.createdAt BETWEEN :fromDate AND :toDate "
                    + "AND b.billTypeAtomic = :billTypeAtomic ";

            parameters.put("fromDate", fromDate);
            parameters.put("toDate", toDate);
            parameters.put("billTypeAtomic", billType);
            parameters.put("disposalCancelBta", BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED);

            if (institution != null) {
                jpql += "AND b.institution = :institution ";
                parameters.put("institution", institution);
            }
            if (site != null) {
                jpql += "AND b.department.site = :site ";
                parameters.put("site", site);
            }
            if (dept != null) {
                jpql += "AND b.department = :department ";
                parameters.put("department", dept);
            }
            if (category != null) {
                jpql += "AND bi.item.category = :category ";
                parameters.put("category", category);
            }
            if (dosageForm != null) {
                jpql += "AND bi.item.dosageForm = :df ";
                parameters.put("df", dosageForm);
            }
            if (item != null) {
                jpql += "AND bi.item = :item ";
                parameters.put("item", item);
            }
            if (toDepartment != null) {
                jpql += "AND b.toDepartment = :toDepartment ";
                parameters.put("toDepartment", toDepartment);
            }
            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                jpql += "AND b.departmentType IN :departmentTypes ";
                parameters.put("departmentTypes", selectedDepartmentTypes);
            }

            jpql += "GROUP BY b.department.name, b.toDepartment.name, bi.item.category.name, bi.item.name "
                    + "ORDER BY b.department.name, b.toDepartment.name, bi.item.category.name, bi.item.name";

            try {
                List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(jpql, parameters, TemporalType.TIMESTAMP);
                double valueSign = consumptionValueSign(billType);

                for (Object[] row : results) {
                    String sourceDeptName = (String) row[0];
                    String deptName = (String) row[1];
                    String catName = (String) row[2];
                    String iName = (String) row[3];
                    Double purchase = row[4] != null ? valueSign * ((Number) row[4]).doubleValue() : 0.0;
                    Double cost = row[5] != null ? valueSign * ((Number) row[5]).doubleValue() : 0.0;
                    Double retail = row[6] != null ? valueSign * ((Number) row[6]).doubleValue() : 0.0;
                    Double net = row[7] != null ? ((Number) row[7]).doubleValue() : 0.0;
                    Double qty = row[8] != null ? consumptionQty(billType, ((Number) row[8]).doubleValue()) : 0.0;

                    ConsumptionCategoryItemDto dto = new ConsumptionCategoryItemDto(
                            sourceDeptName, deptName, catName, iName, qty, purchase, cost, retail, net);
                    allItems.add(dto);
                }
            } catch (Exception e) {
                Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating consumption summary/category DTO for " + billType, e);
            }
        }

        // Aggregate by sourceDept + consumptionDept + category + item
        Map<String, ConsumptionCategoryItemDto> aggregated = new LinkedHashMap<>();
        for (ConsumptionCategoryItemDto dto : allItems) {
            String key = dto.getSourceDepartmentName() + "||" + dto.getDepartmentName() + "||" + dto.getCategoryName() + "||" + dto.getItemName();
            ConsumptionCategoryItemDto existing = aggregated.get(key);
            if (existing == null) {
                aggregated.put(key, new ConsumptionCategoryItemDto(
                        dto.getSourceDepartmentName(), dto.getDepartmentName(), dto.getCategoryName(), dto.getItemName(),
                        dto.getQty(), dto.getTotalPurchaseValue(), dto.getTotalCostValue(),
                        dto.getTotalRetailValue(), dto.getNetTotal()));
            } else {
                existing.setQty(existing.getQty() + dto.getQty());
                existing.setTotalPurchaseValue(existing.getTotalPurchaseValue() + dto.getTotalPurchaseValue());
                existing.setTotalCostValue(existing.getTotalCostValue() + dto.getTotalCostValue());
                existing.setTotalRetailValue(existing.getTotalRetailValue() + dto.getTotalRetailValue());
                existing.setNetTotal(existing.getNetTotal() + dto.getNetTotal());
            }
        }

        List<ConsumptionCategoryItemDto> aggregatedList = new ArrayList<>(aggregated.values());

        // consumptionCategoryDtoMap: consumptionDept -> category -> items (for categoryWise view)
        Map<String, Map<String, List<ConsumptionCategoryItemDto>>> catMap = new TreeMap<>();
        // departmentTotals: sourceDept -> consumptionDept -> [purchase,cost,retail,net] (mirrors legacy summary)
        Map<String, Map<String, Double[]>> deptTotals = new TreeMap<>();
        // pharmacyTotals: sourceDept -> [purchase,cost,retail,net] (for excel/pdf export)
        Map<String, Double[]> pharmTotals = new TreeMap<>();

        for (ConsumptionCategoryItemDto dto : aggregatedList) {
            String sourceDeptName = dto.getSourceDepartmentName();
            String deptName = dto.getDepartmentName();
            String catName = dto.getCategoryName();
            if (deptName == null || deptName.trim().isEmpty()) continue;
            if (catName == null || catName.trim().isEmpty()) continue;
            // Skip only genuinely empty rows. A row whose quantities net to zero
            // (e.g. an item issued and then fully returned within the period) still
            // carries real value and MUST be shown here, otherwise this tab silently
            // under-reports versus the Consumption Summary / By Bill Item tabs, which
            // have no such filter. (Issue #23448: a 2025-05-28 sign regression on
            // BillItem.qty made ~74 Operation-Theatre-style groups net to zero.)
            if (dto.getQty() == 0.0
                    && dto.getTotalPurchaseValue() == 0.0
                    && dto.getTotalCostValue() == 0.0
                    && dto.getTotalRetailValue() == 0.0
                    && dto.getNetTotal() == 0.0) {
                continue;
            }

            // Category map: consumptionDept -> category -> items
            catMap.computeIfAbsent(deptName, k -> new TreeMap<>())
                    .computeIfAbsent(catName, k -> new ArrayList<>())
                    .add(dto);

            if (sourceDeptName != null && !sourceDeptName.trim().isEmpty()) {
                // Summary map: sourceDept -> consumptionDept -> [values]
                deptTotals.computeIfAbsent(sourceDeptName, k -> new TreeMap<>())
                        .merge(deptName,
                                new Double[]{dto.getTotalPurchaseValue(), dto.getTotalCostValue(), dto.getTotalRetailValue(), dto.getNetTotal()},
                                (ex, nv) -> new Double[]{ex[0] + nv[0], ex[1] + nv[1], ex[2] + nv[2], ex[3] + nv[3]});
                // Export totals: sourceDept -> [values]
                pharmTotals.merge(sourceDeptName,
                        new Double[]{dto.getTotalPurchaseValue(), dto.getTotalCostValue(), dto.getTotalRetailValue(), dto.getNetTotal()},
                        (ex, nv) -> new Double[]{ex[0] + nv[0], ex[1] + nv[1], ex[2] + nv[2], ex[3] + nv[3]});
            }

            totalPurchase += dto.getTotalPurchaseValue();
            totalCostValue += dto.getTotalCostValue();
            totalRetailValue += dto.getTotalRetailValue();
            totalSaleValue += dto.getNetTotal();
        }

        consumptionCategoryDtoMap = catMap;
        setDepartmentTotals(deptTotals);
        setPharmacyTotals(pharmTotals);
    }

    private void resetFields() {
        bills = null;
        billItems = null;
        departmentSummaries = null;
        issueDepartmentCategoryWiseItems = null;
        pharmacyRows = null;
        resultsList = null;
        totalCreditPurchaseValue = 0.0;
        totalCashPurchaseValue = 0.0;
        totalPurchase = 0.0;
        grantIssueQty = 0.0;
        transferBreakdownGroups = null;
        transferBreakdownTotals = null;
        breakdownPrimaryColumnLabel = null;
        billTablePurchaseTotal = 0.0;
        billTableRetailTotal = 0.0;
        billTableCostTotal = 0.0;
    }

    public void generateConsumptionReportTableByBill(BillType billType) {
        try {
            bills = new ArrayList<>();

            String jpql = "SELECT b FROM Bill b WHERE b.retired = false"
                    + " and b.billType = :btp"
                    + " and b.createdAt between :fromDate and :toDate";

            Map<String, Object> tmp = new HashMap<>();

            tmp.put("btp", billType);
            tmp.put("fromDate", getFromDate());
            tmp.put("toDate", getToDate());

            if (institution != null) {
                jpql += " and b.institution = :fIns";
                tmp.put("fIns", institution);
            }

            if (site != null) {
                jpql += " and b.department.site = :site";
                tmp.put("site", site);
            }

            if (dept != null) {
                jpql += " and b.department = :dept";
                tmp.put("dept", dept);
            }

            if (category != null) {
                jpql += " AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item.category = :category)";
                tmp.put("category", category);
            }

            if (dosageForm != null) {
                jpql += " AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item.dosageForm = :df)";
                tmp.put("df", dosageForm);
            }

            if (item != null) {
                jpql += " AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item = :item)";
                tmp.put("item", item);
            }

            if (toDepartment != null) {
                jpql += " AND b.toDepartment = :toDept";
                tmp.put("toDept", toDepartment);
            }

            jpql += " order by b.createdAt asc";

            bills = getBillFacade().findByJpql(jpql, tmp, TemporalType.TIMESTAMP);

            totalPurchase = 0.0;
            totalCostValue = 0.0;

            pharmacyRows = new ArrayList<>();
            Set<Item> allUniqueItems = new HashSet<>();

            for (Bill b : bills) {
                if (b != null && b.getBillItems() != null) {
                    for (BillItem bi : b.getBillItems()) {
                        if (bi.getItem() != null) {
                            allUniqueItems.add(bi.getItem());
                        }
                    }
                }
            }

            List<ItemBatch> allBatches = getItemBatchesByItems(new ArrayList<>(allUniqueItems));

            Map<Long, ItemBatch> latestBatchMap = allBatches.stream()
                    .filter(ib -> ib.getItem() != null && ib.getId() != null)
                    .collect(Collectors.toMap(
                            ib -> ib.getItem().getId(),
                            Function.identity(),
                            BinaryOperator.maxBy(Comparator.comparing(ItemBatch::getId))
                    ));

            for (Bill b : bills) {
                if (b != null && b.getBillItems() != null && !b.getBillItems().isEmpty()) {
                    PharmacyRow row = new PharmacyRow();
                    row.setBill(b);

                    double costRateTotal = 0.0;

                    for (BillItem bi : b.getBillItems()) {
                        Item item = bi.getItem();
                        if (item != null) {
                            ItemBatch latestBatch = latestBatchMap.get(item.getId());

                            if (latestBatch != null && latestBatch.getCostRate() != null) {
                                costRateTotal += latestBatch.getCostRate() * bi.getQty();
                            }
                        }
                    }

                    row.setCostValue(costRateTotal);
                    totalPurchase += b.getStockBill() != null ? b.getStockBill().getStockValueAtPurchaseRates() : 0.0;
                    totalCostValue += costRateTotal;

                    pharmacyRows.add(row);
                }
            }
        } catch (Exception e) {
            JsfUtil.addErrorMessage(e, " Something Went Wrong!");
        }
    }

    /**
     * Multiplier to convert a stored {@code valueAt*Rate} into consumption-direction value.
     *
     * <p>Stored {@code billItemFinanceDetails.valueAt*Rate} (and the matching
     * {@code billFinanceDetails.total*Value}) use a stock-direction sign: negative when
     * stock leaves the source department, positive when it comes back. Consumption
     * accounting is the inverse — an issue adds to consumption, a return/cancel subtracts.
     * For every disposal-issue bill in this convention the contribution to consumption
     * value is therefore {@code -valueAt*Rate}.</p>
     *
     * <p>See {@code DataAdministrationController.isFinanceValueNegative} for the canonical
     * sign rules.</p>
     */
    private static double consumptionValueSign(BillTypeAtomic bta) {
        if (bta == null) {
            return 1.0;
        }
        switch (bta) {
            case PHARMACY_DISPOSAL_ISSUE:
            case PHARMACY_DISPOSAL_ISSUE_RETURN:
            case PHARMACY_DISPOSAL_ISSUE_CANCELLED:
                return -1.0;
            default:
                return 1.0;
        }
    }

    /**
     * Consumption-direction quantity for a stored {@code billItem.qty}, decided by bill type
     * and independent of the stored sign (disposal issues store negative qty, returns store
     * positive qty since #23448). An issue is negative; a return or cancellation is positive,
     * matching the Stock Ledger. Other bill types keep the stored quantity.
     */
    /**
     * JPQL aggregate for the quantity column of the grouped consumption queries.
     * Disposal issues, returns and cancellations sum absolute quantities so a group
     * with mixed stored signs (rows saved before #23448) still adds up;
     * {@link #consumptionQty} then applies the direction. Other bill types keep the
     * signed sum.
     */
    private static String consumptionQtySumJpql(BillTypeAtomic bta) {
        if (bta == BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE
                || bta == BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN
                || bta == BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED) {
            return "SUM(ABS(bi.qty))";
        }
        return "SUM(bi.qty)";
    }

    private static double consumptionQty(BillTypeAtomic bta, double storedQty) {
        if (bta == null) {
            return storedQty;
        }
        switch (bta) {
            case PHARMACY_DISPOSAL_ISSUE:
                return -Math.abs(storedQty);
            case PHARMACY_DISPOSAL_ISSUE_RETURN:
            case PHARMACY_DISPOSAL_ISSUE_CANCELLED:
                return Math.abs(storedQty);
            default:
                return storedQty;
        }
    }

    public void generateConsumptionReportTableByBill(List<BillTypeAtomic> billTypeAtomics) {
        try {
            bills = new ArrayList<>();

            String jpql = "SELECT b FROM Bill b WHERE b.retired = false"
                    + " and b.billTypeAtomic in :btpAtomics"
                    + " and (b.retired = false OR b.retired IS NULL)  "
                    + " and (b.completed = true OR b.billTypeAtomic = :disposalCancelBta) "
                    + " and b.createdAt between :fromDate and :toDate";

            Map<String, Object> tmp = new HashMap<>();

            tmp.put("btpAtomics", billTypeAtomics);
            tmp.put("disposalCancelBta", BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED);
            tmp.put("fromDate", getFromDate());
            tmp.put("toDate", getToDate());

            if (institution != null) {
                jpql += " and b.institution = :fIns";
                tmp.put("fIns", institution);
            }

            if (site != null) {
                jpql += " and b.department.site = :site";
                tmp.put("site", site);
            }

            if (dept != null) {
                jpql += " and b.department = :dept";
                tmp.put("dept", dept);
            }

            // For Bill, we should not consider the item or category
//            if (category != null) {
//                jpql += " AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item.category = :category)";
//                tmp.put("category", category);
//            }
//
//            if (item != null) {
//                jpql += " AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item = :item)";
//                tmp.put("item", item);
//            }
            if (dosageForm != null) {
                jpql += " AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item.dosageForm = :df)";
                tmp.put("df", dosageForm);
            }

            if (toDepartment != null) {
                jpql += " AND b.toDepartment = :toDept";
                tmp.put("toDept", toDepartment);
            }

            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                jpql += " AND b.departmentType IN :departmentTypes";
                tmp.put("departmentTypes", selectedDepartmentTypes);
            }

            jpql += " order by b.createdAt asc";

            bills = getBillFacade().findByJpql(jpql, tmp, TemporalType.TIMESTAMP);

            totalPurchase = 0.0;
            totalCostValue = 0.0;
            totalRetailValue = 0.0;

            pharmacyRows = new ArrayList<>();

            for (Bill b : bills) {
                PharmacyRow row = new PharmacyRow();
                row.setBill(b);

                // Apply consumption-direction sign so returns/cancellations subtract
                // from net consumption rather than adding (issue #21025).
                if (b.getBillFinanceDetails() != null) {
                    double sign = consumptionValueSign(b.getBillTypeAtomic());

                    double rowPurchase = b.getBillFinanceDetails().getTotalPurchaseValue() != null
                            ? sign * b.getBillFinanceDetails().getTotalPurchaseValue().doubleValue() : 0.0;
                    double rowCost = b.getBillFinanceDetails().getTotalCostValue() != null
                            ? sign * b.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0.0;
                    double rowRetail = b.getBillFinanceDetails().getTotalRetailSaleValue() != null
                            ? sign * b.getBillFinanceDetails().getTotalRetailSaleValue().doubleValue() : 0.0;

                    row.setConsumptionPurchaseValue(rowPurchase);
                    row.setConsumptionCostValue(rowCost);
                    row.setConsumptionRetailValue(rowRetail);

                    totalPurchase += rowPurchase;
                    totalCostValue += rowCost;
                    totalRetailValue += rowRetail;
                }

                pharmacyRows.add(row);

            }

        } catch (Exception e) {
            JsfUtil.addErrorMessage(e, " Something Went Wrong!");
        }
    }

    public void generateConsumptionReportTableByBillItems(BillType billType) {
        try {
            billItems = new ArrayList<>();
            Map<String, Object> parameters = new HashMap<>();
            StringBuilder jpql = new StringBuilder();

            jpql.append("SELECT bi FROM BillItem bi WHERE bi.retired = false ");
            jpql.append("AND bi.bill.retired = false ");
            jpql.append("AND bi.bill.createdAt BETWEEN :fromDate AND :toDate ");
            jpql.append("AND bi.bill.billType = :billType ");

            parameters.put("fromDate", fromDate);
            parameters.put("toDate", toDate);
            parameters.put("billType", billType);

            if (institution != null) {
                jpql.append("AND bi.bill.institution = :institution ");
                parameters.put("institution", institution);
            }

            if (site != null) {
                jpql.append("AND bi.bill.department.site = :site ");
                parameters.put("site", site);
            }

            if (dept != null) {
                jpql.append("AND bi.bill.department = :department ");
                parameters.put("department", dept);
            }

            if (category != null) {
                jpql.append("AND bi.item.category = :category ");
                parameters.put("category", category);
            }

            if (dosageForm != null) {
                jpql.append("AND bi.item.dosageForm = :df ");
                parameters.put("df", dosageForm);
            }

            if (item != null) {
                jpql.append("AND bi.item = :item ");
                parameters.put("item", item);
            }

            if (toDepartment != null) {
                jpql.append("AND bi.bill.toDepartment = :toDepartment ");
                parameters.put("toDepartment", toDepartment);
            }

            jpql.append("ORDER BY bi.bill.createdAt ASC");

            billItems = getBillItemFacade().findByJpql(jpql.toString(), parameters, TemporalType.TIMESTAMP);
            Set<Item> uniqueItems = new HashSet<>();

            for (BillItem i : billItems) {
                if (i.getItem() != null) {
                    uniqueItems.add(i.getItem());
                }
            }

            if (billItems.isEmpty()) {
                pharmacyRows = new ArrayList<>();
                return;
            }

            List<Item> items = new ArrayList<>(uniqueItems);

            if (!items.isEmpty()) {
                List<ItemBatch> allBatches = getItemBatchesByItems(items);
                pharmacyRows = createPharmacyRowsByBillItemsAndItemBatch(billItems, allBatches);
            }

            totalPurchase = 0.0;
            totalCostValue = 0.0;

            for (PharmacyRow row : pharmacyRows) {
                totalPurchase += row.getBillItem().getPharmaceuticalBillItem().getPurchaseRate() * row.getBillItem().getQty();
                totalCostValue += row.getItemBatch().getCostRate() * row.getBillItem().getQty();
            }

        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating consumption report by bill items", e);
            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(FacesMessage.SEVERITY_ERROR, "Error", "Failed to generate report. Please try again."));
        }
    }

    public void generateConsumptionReportTableByBillItems(List<BillTypeAtomic> billTypeAtomics) {
        try {
            billItems = new ArrayList<>();
            Map<String, Object> parameters = new HashMap<>();
            StringBuilder jpql = new StringBuilder();

            jpql.append("SELECT bi FROM BillItem bi WHERE bi.retired = false ");
            jpql.append("AND bi.bill.retired = false ");
            jpql.append("AND (bi.bill.completed = true OR bi.bill.billTypeAtomic = :disposalCancelBta) ");
            jpql.append("AND bi.bill.createdAt BETWEEN :fromDate AND :toDate ");
            jpql.append("AND bi.bill.billTypeAtomic IN :billTypeAtomics ");

            parameters.put("fromDate", fromDate);
            parameters.put("toDate", toDate);
            parameters.put("billTypeAtomics", billTypeAtomics);
            parameters.put("disposalCancelBta", BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED);

            if (institution != null) {
                jpql.append("AND bi.bill.institution = :institution ");
                parameters.put("institution", institution);
            }

            if (site != null) {
                jpql.append("AND bi.bill.department.site = :site ");
                parameters.put("site", site);
            }

            if (dept != null) {
                jpql.append("AND bi.bill.department = :department ");
                parameters.put("department", dept);
            }

            if (category != null) {
                jpql.append("AND bi.item.category = :category ");
                parameters.put("category", category);
            }

            if (dosageForm != null) {
                jpql.append("AND bi.item.dosageForm = :df ");
                parameters.put("df", dosageForm);
            }

            if (item != null) {
                jpql.append("AND bi.item = :item ");
                parameters.put("item", item);
            }

            if (toDepartment != null) {
                jpql.append("AND bi.bill.toDepartment = :toDepartment ");
                parameters.put("toDepartment", toDepartment);
            }

            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                jpql.append("AND bi.bill.departmentType IN :departmentTypes ");
                parameters.put("departmentTypes", selectedDepartmentTypes);
            }

            jpql.append("ORDER BY bi.bill.createdAt ASC");

            billItems = getBillItemFacade().findByJpql(jpql.toString(), parameters, TemporalType.TIMESTAMP);
            Set<Item> uniqueItems = new HashSet<>();

            for (BillItem i : billItems) {
                if (i.getItem() != null) {
                    uniqueItems.add(i.getItem());
                }
            }

            if (billItems.isEmpty()) {
                pharmacyRows = new ArrayList<>();
                return;
            }

            List<Item> items = new ArrayList<>(uniqueItems);

            if (!items.isEmpty()) {
                List<ItemBatch> allBatches = getItemBatchesByItems(items);
                pharmacyRows = createPharmacyRowsByBillItemsAndItemBatch(billItems, allBatches);
            }

            totalPurchase = 0.0;
            totalCostValue = 0.0;
            totalRetailValue = 0.0;

            for (PharmacyRow row : pharmacyRows) {
                // Apply consumption-direction sign so returns/cancellations subtract
                // from net consumption rather than adding (issue #21025).
                if (row.getBillItem() != null && row.getBillItem().getBillItemFinanceDetails() != null) {
                    BigDecimal valueAtPurchase = row.getBillItem().getBillItemFinanceDetails().getValueAtPurchaseRate();
                    BigDecimal valueAtCost = row.getBillItem().getBillItemFinanceDetails().getValueAtCostRate();
                    BigDecimal valueAtRetail = row.getBillItem().getBillItemFinanceDetails().getValueAtRetailRate();

                    BillTypeAtomic bta = row.getBillItem().getBill() != null
                            ? row.getBillItem().getBill().getBillTypeAtomic()
                            : null;
                    double valueSign = consumptionValueSign(bta);

                    double rowPurchase = valueAtPurchase != null ? valueSign * valueAtPurchase.doubleValue() : 0.0;
                    double rowCost = valueAtCost != null ? valueSign * valueAtCost.doubleValue() : 0.0;
                    double rowRetail = valueAtRetail != null ? valueSign * valueAtRetail.doubleValue() : 0.0;
                    double rowQty = consumptionQty(bta, row.getBillItem().getQty() != null ? row.getBillItem().getQty() : 0.0);

                    row.setConsumptionPurchaseValue(rowPurchase);
                    row.setConsumptionCostValue(rowCost);
                    row.setConsumptionRetailValue(rowRetail);
                    row.setConsumptionQty(rowQty);

                    totalPurchase += rowPurchase;
                    totalCostValue += rowCost;
                    totalRetailValue += rowRetail;
                }
            }

        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating consumption report by bill items", e);
            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(FacesMessage.SEVERITY_ERROR, "Error", "Failed to generate report. Please try again."));
        }
    }

    public void generateConsumptionReportTableAsSummary(BillType billType) {
        // Initialize bill types
        List<BillType> bt = new ArrayList<>();
        bt.add(BillType.PharmacyIssue);

        // Prepare the SQL query
        String sql = "SELECT b.department.name, SUM(b.netTotal) FROM Bill b "
                + "WHERE b.retired = false "
                + "AND b.billType = :btp "
                + "AND b.createdAt BETWEEN :fromDate AND :toDate";

        Map<String, Object> parameters = new HashMap<>();
        parameters.put("btp", billType);
        parameters.put("fromDate", getFromDate());
        parameters.put("toDate", getToDate());

        // Add optional filters
        if (institution != null) {
            sql += " AND b.institution = :fIns";
            parameters.put("fIns", institution);
        }
        if (site != null) {
            sql += " AND b.department.site = :site";
            parameters.put("site", site);
        }
        if (dept != null) {
            sql += " AND b.department = :dept";
            parameters.put("dept", dept);
        }
        if (dosageForm != null) {
            sql += " AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item.dosageForm = :df)";
            parameters.put("df", dosageForm);
        }
        if (toDepartment != null) {
            sql += " AND b.toDepartment = :toDept";
            parameters.put("toDept", toDepartment);
        }

        // Group by department name and order by net total in descending order
        sql += " GROUP BY b.department.name ORDER BY SUM(b.netTotal) DESC";

        try {
            // Execute the query and fetch summarized data
            List<Object[]> results = getBillFacade().findObjectsArrayByJpql(sql, parameters, TemporalType.TIMESTAMP);

            // Process results into a summary list
            departmentSummaries = new ArrayList<>();
            double grandTotal = 0;

            for (Object[] result : results) {
                String departmentName = (String) result[0]; // Extract department name

                // Safe casting for netTotal - handle BigDecimal from SUM() function
                Object netTotalObj = result[1];
                Double netTotal = null;
                if (netTotalObj instanceof BigDecimal) {
                    netTotal = ((BigDecimal) netTotalObj).doubleValue();
                } else if (netTotalObj instanceof Double) {
                    netTotal = (Double) netTotalObj;
                } else if (netTotalObj instanceof Number) {
                    netTotal = ((Number) netTotalObj).doubleValue();
                }

                if (netTotal != null) {
                    grandTotal += netTotal;                     // Accumulate the grand total

                    // Add summary data
                    departmentSummaries.add(new PharmacySummery(departmentName, netTotal));
                }
            }

            // Add grand total
            departmentSummaries.add(new PharmacySummery("Total", grandTotal));

        } catch (Exception e) {
            JsfUtil.addErrorMessage(e, "Something Went Wrong!");
        }
    }

    @Deprecated
    public void generateConsumptionReportTableByDepartmentAndCategoryWise() {
        totalPurchase = 0.0;
        grantIssueQty = 0.0;

        Map<String, Object> parameters = new HashMap<>();
        StringBuilder sql = new StringBuilder();

        // Base query
        sql.append("SELECT bi.bill.toDepartment, ");
        sql.append("bi.item.category, ");
        sql.append("bi.item, ");
        sql.append("bi.pharmaceuticalBillItem.purchaseRate, ");
        sql.append("SUM(bi.qty), ");
        sql.append("SUM(bi.qty * bi.pharmaceuticalBillItem.purchaseRate) ");  // Total amount calculation
        sql.append("FROM BillItem bi ");
        sql.append("WHERE bi.retired = false ");
        sql.append("AND bi.bill.retired = false ");
        sql.append("AND bi.bill.createdAt BETWEEN :fromDate AND :toDate ");
        sql.append("AND bi.bill.billType = :billType ");

        // Mandatory parameters
        parameters.put("fromDate", fromDate);
        parameters.put("toDate", toDate);
        parameters.put("billType", BillType.PharmacyTransferIssue);

        // Dynamic filters
        if (institution != null) {
            sql.append("AND bi.bill.institution = :institution ");
            parameters.put("institution", institution);
        }

        if (site != null) {
            sql.append("AND bi.bill.department.site = :site ");
            parameters.put("site", site);
        }

        if (dept != null) {
            sql.append("AND bi.bill.department = :department ");
            parameters.put("department", dept);
        }

        if (category != null) {
            sql.append("AND bi.item.category = :category ");
            parameters.put("category", category);
        }

        if (dosageForm != null) {
            sql.append("AND bi.item.dosageForm = :df ");
            parameters.put("df", dosageForm);
        }

        if (item != null) {
            sql.append("AND bi.item = :item ");
            parameters.put("item", item);
        }

        if (toDepartment != null) {
            sql.append("AND bi.bill.toDepartment = :toDepartment ");
            parameters.put("toDepartment", toDepartment);
        }

        // Group by department and category
        sql.append("GROUP BY bi.bill.toDepartment, bi.item.category, bi.item, bi.pharmaceuticalBillItem.purchaseRate ");
        sql.append("ORDER BY bi.bill.toDepartment, bi.item.category");

        issueDepartmentCategoryWiseItems = new ArrayList<>();

        try {
            List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(sql.toString(), parameters, TemporalType.TIMESTAMP);

            if (results.isEmpty()) {
                FacesContext.getCurrentInstance().addMessage(null,
                        new FacesMessage(FacesMessage.SEVERITY_WARN, "No Data", "No records found for the selected criteria."));
                return;
            }

            for (Object[] result : results) {
                CategoryWithItem report = new CategoryWithItem();

                if (result[0] instanceof Department) {
                    report.setDepartment((Department) result[0]);
                }
                if (result[1] instanceof Category) {
                    report.setCategory((Category) result[1]);
                }
                if (result[2] instanceof Item) {
                    report.setItm((Item) result[2]);
                }

                // Safe casting for purchaseRate - handle BigDecimal from database
                if (result[3] != null) {
                    if (result[3] instanceof BigDecimal) {
                        report.setPurchaseRate(((BigDecimal) result[3]).doubleValue());
                    } else if (result[3] instanceof Number) {
                        report.setPurchaseRate(((Number) result[3]).doubleValue());
                    }
                }

                // Safe casting for qty - handle BigDecimal from SUM() function
                if (result[4] != null) {
                    if (result[4] instanceof BigDecimal) {
                        report.setQty(((BigDecimal) result[4]).doubleValue());
                    } else if (result[4] instanceof Number) {
                        report.setQty(((Number) result[4]).doubleValue());
                    }
                }

                // Safe casting for total - handle BigDecimal from SUM() function
                if (result[5] != null) {
                    if (result[5] instanceof BigDecimal) {
                        report.setTotal(((BigDecimal) result[5]).doubleValue());
                    } else if (result[5] instanceof Number) {
                        report.setTotal(((Number) result[5]).doubleValue());
                    }
                }

                issueDepartmentCategoryWiseItems.add(report);
            }
        } catch (Exception e) {
            e.printStackTrace();
            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(FacesMessage.SEVERITY_ERROR, "Error", "Failed to generate report. Please try again."));
        }

        for (CategoryWithItem i : issueDepartmentCategoryWiseItems) {
            totalPurchase += i.getTotal();
            grantIssueQty += i.getQty();
        }
    }

    public List<DepartmentCategoryWiseItems> generateConsumptionReportTableByDepartmentAndCategoryWise(BillType billType) {
        totalSaleValue = 0.0;
        totalCostValue = 0.0;
        qty = 0.0;

        Map<String, Object> parameters = new HashMap<>();
        String jpql = "SELECT new com.divudi.core.data.DepartmentCategoryWiseItems("
                + "bi.bill.department, "
                + "bi.bill.toDepartment, "
                + "bi.item, "
                + "bi.item.category, "
                + "SUM(bi.qty * bi.pharmaceuticalBillItem.purchaseRate), "
                + "COALESCE(ib.costRate, 0.0), "
                + "bi.pharmaceuticalBillItem.purchaseRate, "
                + "SUM(bi.qty)) "
                + "FROM BillItem bi "
                + "JOIN ItemBatch ib ON ib.item = bi.item "
                + "WHERE bi.retired = false AND bi.bill.retired = false "
                + "AND ib.id = (SELECT MAX(ib2.id) FROM ItemBatch ib2 WHERE ib2.item = bi.item) "
                + "AND bi.bill.createdAt BETWEEN :fromDate AND :toDate "
                + "AND bi.bill.billType = :billType ";

        // Mandatory parameters
        parameters.put("fromDate", fromDate);
        parameters.put("toDate", toDate);
        parameters.put("billType", billType);

        // Dynamic filters
        if (institution != null) {
            jpql += "AND bi.bill.institution = :institution ";
            parameters.put("institution", institution);
        }

        if (site != null) {
            jpql += "AND bi.bill.department.site = :site ";
            parameters.put("site", site);
        }

        if (dept != null) {
            jpql += "AND bi.bill.department = :department ";
            parameters.put("department", dept);
        }

        if (category != null) {
            jpql += "AND bi.item.category = :category ";
            parameters.put("category", category);
        }

        if (item != null) {
            jpql += "AND bi.item = :item ";
            parameters.put("item", item);
        }

        if (toDepartment != null) {
            jpql += "AND bi.bill.toDepartment = :toDepartment ";
            parameters.put("toDepartment", toDepartment);
        }

        // Group by clause
        jpql += "GROUP BY bi.bill.department, bi.bill.toDepartment, bi.item, bi.item.category, COALESCE(ib.costRate, 0.0), bi.pharmaceuticalBillItem.purchaseRate "
                + "ORDER BY bi.bill.toDepartment, bi.item.category";

        try {
            resultsList = (List<DepartmentCategoryWiseItems>) getBillItemFacade().findLightsByJpql(jpql, parameters, TemporalType.TIMESTAMP);

            if (resultsList.isEmpty()) {
                FacesContext.getCurrentInstance().addMessage(null,
                        new FacesMessage(FacesMessage.SEVERITY_WARN, "No Data", "No records found for the selected criteria."));
                return Collections.emptyList();
            }

            totalPurchase = 0.0;
            grantIssueQty = 0.0;
            for (DepartmentCategoryWiseItems i : resultsList) {
                totalPurchase += i.getNetTotal();
                grantIssueQty += i.getQty();
            }
            if ("summeryReport".equals(reportType)) {
                generateConsumptionReportTableAsDepartmentSummary(resultsList);
            } else if ("categoryWise".equals(reportType)) {
                generateConsumptionReportTableAsCategoryWise(resultsList);
            }
            return resultsList;
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating consumption report by department and category", e);
            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(FacesMessage.SEVERITY_ERROR, "Error", "Failed to generate report. Please try again."));
            return Collections.emptyList();
        }
    }

    public List<DepartmentCategoryWiseItems> generateConsumptionReportTableByDepartmentAndCategoryWise(List<BillTypeAtomic> billTypeAtomics) {
        totalSaleValue = 0.0;
        totalCostValue = 0.0;
        qty = 0.0;

        // Process each bill type separately with appropriate sign
        List<DepartmentCategoryWiseItems> combinedResults = new ArrayList<>();

        for (BillTypeAtomic billType : billTypeAtomics) {
            List<BillTypeAtomic> singleType = new ArrayList<>();
            singleType.add(billType);

            Map<String, Object> parameters = new HashMap<>();
            String jpql = "SELECT "
                    + "bi.bill.department, "
                    + "bi.bill.toDepartment, "
                    + "bi.item, "
                    + "SUM(COALESCE(bi.billItemFinanceDetails.valueAtPurchaseRate, 0.0)), "
                    + "SUM(COALESCE(bi.billItemFinanceDetails.valueAtCostRate, 0.0)), "
                    + "SUM(COALESCE(bi.billItemFinanceDetails.valueAtRetailRate, 0.0)), "
                    + "SUM(COALESCE(bi.billItemFinanceDetails.netTotal, 0.0)), "
                    + consumptionQtySumJpql(billType) + " "
                    + "FROM BillItem bi "
                    + "WHERE (bi.retired = false OR bi.retired IS NULL) "
                    + "AND (bi.bill.retired = false OR bi.bill.retired IS NULL)  "
                    + "AND (bi.bill.completed = true OR bi.bill.billTypeAtomic = :disposalCancelBta) "
                    + "AND bi.billItemFinanceDetails IS NOT NULL "
                    + "AND bi.bill.createdAt BETWEEN :fromDate AND :toDate "
                    + "AND bi.bill.billTypeAtomic = :billTypeAtomic ";

            // Mandatory parameters
            parameters.put("fromDate", fromDate);
            parameters.put("toDate", toDate);
            parameters.put("billTypeAtomic", billType);
            parameters.put("disposalCancelBta", BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED);

            // Dynamic filters
            if (institution != null) {
                jpql += "AND bi.bill.institution = :institution ";
                parameters.put("institution", institution);
            }

            if (site != null) {
                jpql += "AND bi.bill.department.site = :site ";
                parameters.put("site", site);
            }

            if (dept != null) {
                jpql += "AND bi.bill.department = :department ";
                parameters.put("department", dept);
            }

            if (category != null) {
                jpql += "AND bi.item.category = :category ";
                parameters.put("category", category);
            }

            if (item != null) {
                jpql += "AND bi.item = :item ";
                parameters.put("item", item);
            }

            if (toDepartment != null) {
                jpql += "AND bi.bill.toDepartment = :toDepartment ";
                parameters.put("toDepartment", toDepartment);
            }

            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                jpql += "AND bi.bill.departmentType IN :departmentTypes ";
                parameters.put("departmentTypes", selectedDepartmentTypes);
            }

            // Group by clause - group by item (category obtained from item entity in Java)
            jpql += "GROUP BY bi.bill.department, bi.bill.toDepartment, bi.item "
                    + "ORDER BY bi.bill.toDepartment";

            try {
                List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(jpql, parameters, TemporalType.TIMESTAMP);

                // Apply consumption-direction sign so returns/cancellations subtract
                // from net consumption rather than adding (issue #21025). netTotal is
                // already stored with the correct sign, so it does not need flipping.
                double valueSign = consumptionValueSign(billType);

                // Convert Object[] to DepartmentCategoryWiseItems
                for (Object[] row : results) {
                    Department mainDept = (Department) row[0];
                    Department consumptionDept = (Department) row[1];
                    Item item = (Item) row[2];
                    Category category = (item != null) ? item.getCategory() : null;
                    Double purchaseValue = row[3] != null ? valueSign * ((Number) row[3]).doubleValue() : 0.0;
                    Double costValue = row[4] != null ? valueSign * ((Number) row[4]).doubleValue() : 0.0;
                    Double retailValue = row[5] != null ? valueSign * ((Number) row[5]).doubleValue() : 0.0;
                    Double netTotal = row[6] != null ? ((Number) row[6]).doubleValue() : 0.0;
                    Double qty = row[7] != null ? consumptionQty(billType, ((Number) row[7]).doubleValue()) : 0.0;

                    DepartmentCategoryWiseItems dtoItem = new DepartmentCategoryWiseItems(
                            mainDept, consumptionDept, item, category,
                            purchaseValue, costValue, retailValue, netTotal, qty, "summary");

                    combinedResults.add(dtoItem);
                }

            } catch (Exception e) {
                Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating consumption report by department and category for " + billType, e);
                Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "JPQL Query: " + jpql, e);
                if (e.getCause() != null) {
                    Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Root cause: ", e.getCause());
                }
            }
        }

        // Process combined results
        try {
            if (combinedResults.isEmpty()) {
                FacesContext.getCurrentInstance().addMessage(null,
                        new FacesMessage(FacesMessage.SEVERITY_WARN, "No Data", "No records found for the selected criteria."));
                return Collections.emptyList();
            }

            // Aggregate results by department, consumption dept, item, and category
            resultsList = aggregateDepartmentCategoryWiseItems(combinedResults);

            totalPurchase = 0.0;
            grantIssueQty = 0.0;
            for (DepartmentCategoryWiseItems i : resultsList) {
                totalPurchase += i.getNetTotal();
                grantIssueQty += i.getQty();
            }
            if ("summeryReport".equals(reportType)) {
                generateConsumptionReportTableAsDepartmentSummary(resultsList);
            } else if ("categoryWise".equals(reportType)) {
                generateConsumptionReportTableAsCategoryWise(resultsList);
            }
            return resultsList;
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating consumption report by department and category", e);
            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(FacesMessage.SEVERITY_ERROR, "Error", "Failed to generate report. Please try again."));
            return Collections.emptyList();
        }
    }

    private List<DepartmentCategoryWiseItems> aggregateDepartmentCategoryWiseItems(List<DepartmentCategoryWiseItems> items) {
        // Group by key: department + consumption dept + item + category (rates removed)
        Map<String, DepartmentCategoryWiseItems> aggregatedMap = new HashMap<>();

        for (DepartmentCategoryWiseItems item : items) {
            String key = (item.getMainDepartment() != null ? item.getMainDepartment().getId() : "null") + "_"
                    + (item.getConsumptionDepartment() != null ? item.getConsumptionDepartment().getId() : "null") + "_"
                    + (item.getItem() != null ? item.getItem().getId() : "null") + "_"
                    + (item.getCategory() != null ? item.getCategory().getId() : "null");

            DepartmentCategoryWiseItems existing = aggregatedMap.get(key);
            if (existing != null) {
                // Aggregate all values
                existing.setNetTotal(existing.getNetTotal() + item.getNetTotal());
                existing.setQty(existing.getQty() + item.getQty());

                Double existingPurchaseValue = existing.getTotalPurchaseValue() != null ? existing.getTotalPurchaseValue() : 0.0;
                Double itemPurchaseValue = item.getTotalPurchaseValue() != null ? item.getTotalPurchaseValue() : 0.0;
                existing.setTotalPurchaseValue(existingPurchaseValue + itemPurchaseValue);

                Double existingCostValue = existing.getTotalCostValue() != null ? existing.getTotalCostValue() : 0.0;
                Double itemCostValue = item.getTotalCostValue() != null ? item.getTotalCostValue() : 0.0;
                existing.setTotalCostValue(existingCostValue + itemCostValue);

                Double existingRetailValue = existing.getTotalRetailValue() != null ? existing.getTotalRetailValue() : 0.0;
                Double itemRetailValue = item.getTotalRetailValue() != null ? item.getTotalRetailValue() : 0.0;
                existing.setTotalRetailValue(existingRetailValue + itemRetailValue);
            } else {
                // Create new entry
                aggregatedMap.put(key, item);
            }
        }

        return new ArrayList<>(aggregatedMap.values());
    }

    private static boolean zeroOrNull(Double v) {
        return v == null || v == 0.0;
    }

    public void generateConsumptionReportTableAsCategoryWise(final List<DepartmentCategoryWiseItems> list) {
        totalSaleValue = 0.0;
        totalCostValue = 0.0;
        totalRetailValue = 0.0;
        totalPurchase = 0.0;
        // Department Name -> Category Name -> Item List
        Map<String, Map<String, List<DepartmentCategoryWiseItems>>> departmentCategoryMap = new HashMap<>();
        // Category Name -> Item List
        Map<String, List<DepartmentCategoryWiseItems>> categorizedItems = new HashMap<>();
        // Department Name -> Category Name -> [Purchase Value, Cost Value, Retail Value, Net Total]
        Map<String, Map<String, Double[]>> departmentTotals = new TreeMap<>();

        for (DepartmentCategoryWiseItems item : list) {
            String departmentName = item.getConsumptionDepartment() != null ? item.getConsumptionDepartment().getName() : null;
            String categoryName = item.getCategory() != null ? item.getCategory().getName() : null;

            // Skip only genuinely empty rows. A row whose quantities net to zero
            // (e.g. an item issued and then fully returned within the period) still
            // carries real value and MUST be shown here, otherwise this tab silently
            // under-reports versus the Consumption Summary / By Bill Item tabs. (#23448)
            if (item.getQty() == 0
                    && zeroOrNull(item.getTotalPurchaseValue())
                    && zeroOrNull(item.getTotalCostValue())
                    && zeroOrNull(item.getTotalRetailValue())
                    && zeroOrNull(item.getNetTotal())) {
                continue;
            }

            if (departmentName == null || departmentName.trim().isEmpty()) {
                continue;
            }

            if (categoryName == null || categoryName.trim().isEmpty()) {
                continue;
            }

            departmentCategoryMap
                    .computeIfAbsent(departmentName, k -> new TreeMap<>())
                    .computeIfAbsent(categoryName, k -> new ArrayList<>())
                    .add(item);

            categorizedItems
                    .computeIfAbsent(categoryName, k -> new ArrayList<>())
                    .add(item);

            departmentTotals
                    .computeIfAbsent(departmentName, k -> new TreeMap<>())
                    .merge(categoryName,
                            new Double[]{
                                (item.getTotalPurchaseValue() != null ? item.getTotalPurchaseValue() : 0.0),
                                (item.getTotalCostValue() != null ? item.getTotalCostValue() : 0.0),
                                (item.getTotalRetailValue() != null ? item.getTotalRetailValue() : 0.0),
                                item.getNetTotal()
                            },
                            (existing, newValues) -> new Double[]{
                                existing[0] + newValues[0], // Sum purchase values
                                existing[1] + newValues[1], // Sum cost values
                                existing[2] + newValues[2], // Sum retail values
                                existing[3] + newValues[3] // Sum net totals
                            });

            totalPurchase += (item.getTotalPurchaseValue() != null ? item.getTotalPurchaseValue() : 0.0);
            totalCostValue += (item.getTotalCostValue() != null ? item.getTotalCostValue() : 0.0);
            totalRetailValue += (item.getTotalRetailValue() != null ? item.getTotalRetailValue() : 0.0);
            totalSaleValue += item.getNetTotal();
        }

        setDepartmentCategoryMap(departmentCategoryMap);
        setDepartmentTotals(departmentTotals);
    }

    // Array structure: [0]=Purchase, [1]=Cost, [2]=Retail, [3]=NetTotal
    public String getCategoryPurchaseTotalForConsumptionReport(final String departmentName, final String categoryName) {
        double total = departmentTotals
                .getOrDefault(departmentName, Collections.emptyMap())
                .getOrDefault(categoryName, new Double[]{0.0, 0.0, 0.0, 0.0})[0];
        return formatNumber(total);
    }

    public String getCategoryCostTotalForConsumptionReport(final String departmentName, final String categoryName) {
        double total = departmentTotals
                .getOrDefault(departmentName, Collections.emptyMap())
                .getOrDefault(categoryName, new Double[]{0.0, 0.0, 0.0, 0.0})[1];
        return formatNumber(total);
    }

    public String getCategoryRetailTotalForConsumptionReport(final String departmentName, final String categoryName) {
        double total = departmentTotals
                .getOrDefault(departmentName, Collections.emptyMap())
                .getOrDefault(categoryName, new Double[]{0.0, 0.0, 0.0, 0.0})[2];
        return formatNumber(total);
    }

    public String getCategoryNetTotalForConsumptionReport(final String departmentName, final String categoryName) {
        double total = departmentTotals
                .getOrDefault(departmentName, Collections.emptyMap())
                .getOrDefault(categoryName, new Double[]{0.0, 0.0, 0.0, 0.0})[3];
        return formatNumber(total);
    }

    // Deprecated - kept for backward compatibility
    public String getCategoryTotalForConsumptionReport(final String departmentName, final String categoryName) {
        return getCategoryNetTotalForConsumptionReport(departmentName, categoryName);
    }

    public String getDepartmentPurchaseTotalForConsumptionReport(final String departmentName) {
        double total = departmentTotals
                .getOrDefault(departmentName, Collections.emptyMap())
                .values()
                .stream()
                .mapToDouble(arr -> arr[0])
                .sum();
        return formatNumber(total);
    }

    public String getDepartmentCostTotalForConsumptionReport(final String departmentName) {
        double total = departmentTotals
                .getOrDefault(departmentName, Collections.emptyMap())
                .values()
                .stream()
                .mapToDouble(arr -> arr[1])
                .sum();
        return formatNumber(total);
    }

    public String getDepartmentRetailTotalForConsumptionReport(final String departmentName) {
        double total = departmentTotals
                .getOrDefault(departmentName, Collections.emptyMap())
                .values()
                .stream()
                .mapToDouble(arr -> arr[2])
                .sum();
        return formatNumber(total);
    }

    public String getDepartmentNetTotalForConsumptionReport(final String departmentName) {
        double total = departmentTotals
                .getOrDefault(departmentName, Collections.emptyMap())
                .values()
                .stream()
                .mapToDouble(arr -> arr[3])
                .sum();
        return formatNumber(total);
    }

    // Deprecated - kept for backward compatibility
    public String getDepartmentTotalForConsumptionReport(final String departmentName) {
        return getDepartmentNetTotalForConsumptionReport(departmentName);
    }

    private String formatNumber(double value) {
        DecimalFormat df = new DecimalFormat("#,##0.00");
        return df.format(value);
    }

    // DTO-aware helpers that read directly from consumptionCategoryDtoMap
    // (outer key = consumptionDept, inner key = category)
    public String getDtoDeptPurchaseTotalForConsumptionReport(final String deptName) {
        double total = consumptionCategoryDtoMap.getOrDefault(deptName, Collections.emptyMap())
                .values().stream().flatMap(List::stream)
                .mapToDouble(dto -> dto.getTotalPurchaseValue() != null ? dto.getTotalPurchaseValue() : 0.0).sum();
        return formatNumber(total);
    }

    public String getDtoDeptCostTotalForConsumptionReport(final String deptName) {
        double total = consumptionCategoryDtoMap.getOrDefault(deptName, Collections.emptyMap())
                .values().stream().flatMap(List::stream)
                .mapToDouble(dto -> dto.getTotalCostValue() != null ? dto.getTotalCostValue() : 0.0).sum();
        return formatNumber(total);
    }

    public String getDtoDeptRetailTotalForConsumptionReport(final String deptName) {
        double total = consumptionCategoryDtoMap.getOrDefault(deptName, Collections.emptyMap())
                .values().stream().flatMap(List::stream)
                .mapToDouble(dto -> dto.getTotalRetailValue() != null ? dto.getTotalRetailValue() : 0.0).sum();
        return formatNumber(total);
    }

    public String getDtoDeptNetTotalForConsumptionReport(final String deptName) {
        double total = consumptionCategoryDtoMap.getOrDefault(deptName, Collections.emptyMap())
                .values().stream().flatMap(List::stream)
                .mapToDouble(dto -> dto.getNetTotal() != null ? dto.getNetTotal() : 0.0).sum();
        return formatNumber(total);
    }

    public String getDtoCategoryPurchaseTotalForConsumptionReport(final String deptName, final String catName) {
        double total = consumptionCategoryDtoMap.getOrDefault(deptName, Collections.emptyMap())
                .getOrDefault(catName, Collections.emptyList()).stream()
                .mapToDouble(dto -> dto.getTotalPurchaseValue() != null ? dto.getTotalPurchaseValue() : 0.0).sum();
        return formatNumber(total);
    }

    public String getDtoCategoryCostTotalForConsumptionReport(final String deptName, final String catName) {
        double total = consumptionCategoryDtoMap.getOrDefault(deptName, Collections.emptyMap())
                .getOrDefault(catName, Collections.emptyList()).stream()
                .mapToDouble(dto -> dto.getTotalCostValue() != null ? dto.getTotalCostValue() : 0.0).sum();
        return formatNumber(total);
    }

    public String getDtoCategoryRetailTotalForConsumptionReport(final String deptName, final String catName) {
        double total = consumptionCategoryDtoMap.getOrDefault(deptName, Collections.emptyMap())
                .getOrDefault(catName, Collections.emptyList()).stream()
                .mapToDouble(dto -> dto.getTotalRetailValue() != null ? dto.getTotalRetailValue() : 0.0).sum();
        return formatNumber(total);
    }

    public String getDtoCategoryNetTotalForConsumptionReport(final String deptName, final String catName) {
        double total = consumptionCategoryDtoMap.getOrDefault(deptName, Collections.emptyMap())
                .getOrDefault(catName, Collections.emptyList()).stream()
                .mapToDouble(dto -> dto.getNetTotal() != null ? dto.getNetTotal() : 0.0).sum();
        return formatNumber(total);
    }

    public void generateConsumptionReportTableAsDepartmentSummary(final List<DepartmentCategoryWiseItems> list) {
        departmentSummaries = new ArrayList<>();
        totalSaleValue = 0.0;
        totalCostValue = 0.0;
        totalRetailValue = 0.0;
        totalPurchase = 0.0;

        // Main Department -> [Purchase Value, Cost Value, Retail Value, Net Total]
        Map<String, Map<String, Double[]>> departmentTotals = new TreeMap<>();
        // Pharmacy Department -> [Purchase Value, Cost Value, Retail Value, Net Total]
        Map<String, Double[]> pharmacyTotals = new TreeMap<>();

        for (DepartmentCategoryWiseItems item : list) {
            String mainDepartmentName = item.getMainDepartment() != null ? item.getMainDepartment().getName() : null;
            String consumptionDepartmentName = item.getConsumptionDepartment() != null ? item.getConsumptionDepartment().getName() : null;
            double purchaseValue = item.getTotalPurchaseValue() != null ? item.getTotalPurchaseValue() : 0.0;
            double costValue = item.getTotalCostValue() != null ? item.getTotalCostValue() : 0.0;
            double retailValue = item.getTotalRetailValue() != null ? item.getTotalRetailValue() : 0.0;
            double netTotal = item.getNetTotal();

            if (purchaseValue == 0.0 && netTotal == 0.0) {
                continue;
            }

            if (mainDepartmentName == null || mainDepartmentName.trim().isEmpty()) {
                continue;
            }

            if (consumptionDepartmentName == null || consumptionDepartmentName.trim().isEmpty()) {
                continue;
            }

            // Store purchase value at [0], cost value at [1], retail value at [2], net total at [3] for pharmacy totals
            pharmacyTotals.merge(mainDepartmentName,
                    new Double[]{purchaseValue, costValue, retailValue, netTotal},
                    (existing, newValues) -> new Double[]{
                        existing[0] + newValues[0], // Sum purchase values
                        existing[1] + newValues[1], // Sum cost values
                        existing[2] + newValues[2], // Sum retail values
                        existing[3] + newValues[3] // Sum net totals
                    });

            // Store purchase value at [0], cost value at [1], retail value at [2], net total at [3] for department totals
            departmentTotals
                    .computeIfAbsent(mainDepartmentName, k -> new TreeMap<>())
                    .merge(consumptionDepartmentName,
                            new Double[]{purchaseValue, costValue, retailValue, netTotal},
                            (existing, newValues) -> new Double[]{
                                existing[0] + newValues[0], // Sum purchase values
                                existing[1] + newValues[1], // Sum cost values
                                existing[2] + newValues[2], // Sum retail values
                                existing[3] + newValues[3] // Sum net totals
                            });

            totalPurchase += purchaseValue;
            totalCostValue += costValue;
            totalRetailValue += retailValue;
            totalSaleValue += netTotal;
        }

        setPharmacyTotals(pharmacyTotals);
        setDepartmentTotals(departmentTotals);
    }

    public void exportConsumptionReportCategoryWiseToExcel() {
        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=Category_Wise_Consumption_Report.xlsx");
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("Category Wise Report");
            int rowIndex = 0;

            XSSFCellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            XSSFCellStyle amountStyle = workbook.createCellStyle();
            amountStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));

            Row titleRow = sheet.createRow(rowIndex++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("Category Wise Issue Details by Department");
            titleCell.setCellStyle(headerStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 5));

            if (departmentCategoryMap == null || departmentCategoryMap.isEmpty()) {
                // If no data, create an empty sheet with just headers
                Row headerRow = sheet.createRow(rowIndex);
                String[] headers = {"Category", "Qty", "Purchase Value", "Cost Value", "Retail Value", "Net Total"};
                for (int i = 0; i < headers.length; i++) {
                    Cell cell = headerRow.createCell(i);
                    cell.setCellValue(headers[i]);
                    cell.setCellStyle(headerStyle);
                }
                workbook.write(out);
                out.flush();
                context.responseComplete();
                return;
            }

            for (Map.Entry<String, Map<String, List<DepartmentCategoryWiseItems>>> deptEntry : departmentCategoryMap.entrySet()) {
                String departmentName = deptEntry.getKey();

                Row deptRow = sheet.createRow(rowIndex++);
                Cell deptCell = deptRow.createCell(0);
                deptCell.setCellValue("Department: " + departmentName);
                deptCell.setCellStyle(headerStyle);
                sheet.addMergedRegion(new CellRangeAddress(rowIndex - 1, rowIndex - 1, 0, 5));

                Row headerRow = sheet.createRow(rowIndex++);
                String[] headers = {"Category", "Qty", "Purchase Value", "Cost Value", "Retail Value", "Net Total"};
                for (int i = 0; i < headers.length; i++) {
                    Cell cell = headerRow.createCell(i);
                    cell.setCellValue(headers[i]);
                    cell.setCellStyle(headerStyle);
                }

                Map<String, List<DepartmentCategoryWiseItems>> categoryMap = deptEntry.getValue();
                if (categoryMap == null) {
                    continue;
                }

                for (Map.Entry<String, List<DepartmentCategoryWiseItems>> categoryEntry : categoryMap.entrySet()) {
                    String categoryName = categoryEntry.getKey();
                    List<DepartmentCategoryWiseItems> items = categoryEntry.getValue();
                    if (items == null || items.isEmpty()) {
                        continue;
                    }

                    Row categoryRow = sheet.createRow(rowIndex++);
                    Cell categoryCell = categoryRow.createCell(0);
                    categoryCell.setCellValue(categoryName);
                    categoryCell.setCellStyle(headerStyle);
                    sheet.addMergedRegion(new CellRangeAddress(rowIndex - 1, rowIndex - 1, 0, 5));

                    for (DepartmentCategoryWiseItems item : items) {
                        if (item == null) {
                            continue;
                        }
                        Row dataRow = sheet.createRow(rowIndex++);
                        dataRow.createCell(0).setCellValue(item.getItem() != null ? item.getItem().getName() : "");
                        dataRow.createCell(1).setCellValue(item.getQty());
                        Cell purchaseValueCell = dataRow.createCell(2);
                        purchaseValueCell.setCellValue(item.getTotalPurchaseValue() != null ? item.getTotalPurchaseValue() : 0.0);
                        purchaseValueCell.setCellStyle(amountStyle);
                        Cell costValueCell = dataRow.createCell(3);
                        costValueCell.setCellValue(item.getTotalCostValue() != null ? item.getTotalCostValue() : 0.0);
                        costValueCell.setCellStyle(amountStyle);
                        Cell retailValueCell = dataRow.createCell(4);
                        retailValueCell.setCellValue(item.getTotalRetailValue() != null ? item.getTotalRetailValue() : 0.0);
                        retailValueCell.setCellStyle(amountStyle);
                        Cell netTotalCell = dataRow.createCell(5);
                        netTotalCell.setCellValue(item.getNetTotal() != null ? item.getNetTotal() : 0.0);
                        netTotalCell.setCellStyle(amountStyle);
                    }

                    Row categoryTotalRow = sheet.createRow(rowIndex++);
                    categoryTotalRow.createCell(0).setCellValue("Category Total:");
                    categoryTotalRow.createCell(1).setCellValue(""); // Qty total can be left empty for clarity
                    Cell categoryPurchaseCell = categoryTotalRow.createCell(2);
                    double categoryPurchaseTotal = departmentTotals
                            .getOrDefault(departmentName, Collections.emptyMap())
                            .getOrDefault(categoryName, new Double[]{0.0, 0.0, 0.0, 0.0})[0];
                    categoryPurchaseCell.setCellValue(categoryPurchaseTotal);
                    categoryPurchaseCell.setCellStyle(amountStyle);
                    Cell categoryCostCell = categoryTotalRow.createCell(3);
                    double categoryCostTotal = departmentTotals
                            .getOrDefault(departmentName, Collections.emptyMap())
                            .getOrDefault(categoryName, new Double[]{0.0, 0.0, 0.0, 0.0})[1];
                    categoryCostCell.setCellValue(categoryCostTotal);
                    categoryCostCell.setCellStyle(amountStyle);
                    Cell categoryRetailCell = categoryTotalRow.createCell(4);
                    double categoryRetailTotal = departmentTotals
                            .getOrDefault(departmentName, Collections.emptyMap())
                            .getOrDefault(categoryName, new Double[]{0.0, 0.0, 0.0, 0.0})[2];
                    categoryRetailCell.setCellValue(categoryRetailTotal);
                    categoryRetailCell.setCellStyle(amountStyle);
                    Cell categoryTotalCell = categoryTotalRow.createCell(5);
                    double categoryTotal = departmentTotals
                            .getOrDefault(departmentName, Collections.emptyMap())
                            .getOrDefault(categoryName, new Double[]{0.0, 0.0, 0.0, 0.0})[3];
                    categoryTotalCell.setCellValue(categoryTotal);
                    categoryTotalCell.setCellStyle(amountStyle);
                }

                Row departmentTotalRow = sheet.createRow(rowIndex++);
                departmentTotalRow.createCell(0).setCellValue("Department Total:");
                departmentTotalRow.createCell(1).setCellValue(""); // Qty total can be left empty for clarity
                Cell deptPurchaseCell = departmentTotalRow.createCell(2);
                double deptPurchaseTotal = departmentTotals
                        .getOrDefault(departmentName, Collections.emptyMap())
                        .values()
                        .stream()
                        .mapToDouble(arr -> arr[0])
                        .sum();
                deptPurchaseCell.setCellValue(deptPurchaseTotal);
                deptPurchaseCell.setCellStyle(amountStyle);
                Cell deptCostCell = departmentTotalRow.createCell(3);
                double deptCostTotal = departmentTotals
                        .getOrDefault(departmentName, Collections.emptyMap())
                        .values()
                        .stream()
                        .mapToDouble(arr -> arr[1])
                        .sum();
                deptCostCell.setCellValue(deptCostTotal);
                deptCostCell.setCellStyle(amountStyle);
                Cell deptRetailCell = departmentTotalRow.createCell(4);
                double deptRetailTotal = departmentTotals
                        .getOrDefault(departmentName, Collections.emptyMap())
                        .values()
                        .stream()
                        .mapToDouble(arr -> arr[2])
                        .sum();
                deptRetailCell.setCellValue(deptRetailTotal);
                deptRetailCell.setCellStyle(amountStyle);
                Cell departmentTotalCell = departmentTotalRow.createCell(5);
                double deptTotal = departmentTotals
                        .getOrDefault(departmentName, Collections.emptyMap())
                        .values()
                        .stream()
                        .mapToDouble(arr -> arr[3])
                        .sum();
                departmentTotalCell.setCellValue(deptTotal);
                departmentTotalCell.setCellStyle(amountStyle);
            }

            Row finalTotalRow = sheet.createRow(rowIndex++);
            finalTotalRow.createCell(0).setCellValue("Grand Total");
            finalTotalRow.createCell(1).setCellValue(""); // Qty total can be left empty for clarity
            Cell finalPurchaseCell = finalTotalRow.createCell(2);
            finalPurchaseCell.setCellValue(totalPurchase);
            finalPurchaseCell.setCellStyle(amountStyle);
            Cell finalCostCell = finalTotalRow.createCell(3);
            finalCostCell.setCellValue(totalCostValue);
            finalCostCell.setCellStyle(amountStyle);
            Cell finalRetailCell = finalTotalRow.createCell(4);
            finalRetailCell.setCellValue(totalRetailValue);
            finalRetailCell.setCellStyle(amountStyle);
            Cell finalTotalCell = finalTotalRow.createCell(5);
            finalTotalCell.setCellValue(totalSaleValue);
            finalTotalCell.setCellStyle(amountStyle);

            for (int i = 0; i < 6; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            out.flush();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage(), e);
            context.responseComplete();
        }
    }

    public void exportConsumptionReportCategoryWiseToPdf() {
        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=Category_Wise_Consumption_Report.pdf");
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            com.itextpdf.text.Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            Paragraph title = new Paragraph("Category Wise Issue Details by Department", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(20);
            document.add(title);

            com.itextpdf.text.Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            com.itextpdf.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 10);
            DecimalFormat decimalFormat = new DecimalFormat("#,##0.00");

            if (departmentCategoryMap == null || departmentCategoryMap.isEmpty()) {
                document.add(new Paragraph("No data available for the selected criteria.", normalFont));
                document.close();
                out.flush();
                context.responseComplete();
                return;
            }

            for (Map.Entry<String, Map<String, List<DepartmentCategoryWiseItems>>> deptEntry : departmentCategoryMap.entrySet()) {
                String departmentName = deptEntry.getKey();
                document.add(new Paragraph("Department: " + departmentName, boldFont));

                PdfPTable table = new PdfPTable(6);
                table.setWidthPercentage(100);
                table.setWidths(new float[]{3, 1, 2, 2, 2, 2});

                String[] headers = {"Category", "Qty", "Purchase Value", "Cost Value", "Retail Value", "Net Total"};
                for (String header : headers) {
                    PdfPCell cell = new PdfPCell(new Phrase(header, boldFont));
                    cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                    cell.setBackgroundColor(BaseColor.LIGHT_GRAY);
                    table.addCell(cell);
                }

                Map<String, List<DepartmentCategoryWiseItems>> categoryMap = deptEntry.getValue();
                if (categoryMap == null) {
                    continue;
                }

                for (Map.Entry<String, List<DepartmentCategoryWiseItems>> categoryEntry : categoryMap.entrySet()) {
                    String categoryName = categoryEntry.getKey();
                    List<DepartmentCategoryWiseItems> items = categoryEntry.getValue();
                    if (items == null || items.isEmpty()) {
                        continue;
                    }

                    PdfPCell categoryCell = new PdfPCell(new Phrase(categoryName, boldFont));
                    categoryCell.setColspan(6);
                    categoryCell.setBackgroundColor(BaseColor.LIGHT_GRAY);
                    table.addCell(categoryCell);

                    for (DepartmentCategoryWiseItems item : items) {
                        if (item == null) {
                            continue;
                        }
                        table.addCell(new PdfPCell(new Phrase(item.getItem() != null ? item.getItem().getName() : "", normalFont)));
                        table.addCell(new PdfPCell(new Phrase(String.valueOf(item.getQty()), normalFont)));
                        table.addCell(new PdfPCell(new Phrase(item.getTotalPurchaseValue() != null ? decimalFormat.format(item.getTotalPurchaseValue()) : "0.00", normalFont)));
                        table.addCell(new PdfPCell(new Phrase(item.getTotalCostValue() != null ? decimalFormat.format(item.getTotalCostValue()) : "0.00", normalFont)));
                        table.addCell(new PdfPCell(new Phrase(item.getTotalRetailValue() != null ? decimalFormat.format(item.getTotalRetailValue()) : "0.00", normalFont)));
                        table.addCell(new PdfPCell(new Phrase(item.getNetTotal() != null ? decimalFormat.format(item.getNetTotal()) : "0.00", normalFont)));
                    }

                    table.addCell(new PdfPCell(new Phrase("Category Total:", boldFont)));
                    table.addCell(new PdfPCell(new Phrase("", normalFont))); // Qty total can be left empty for clarity
                    table.addCell(new PdfPCell(new Phrase(getCategoryPurchaseTotalForConsumptionReport(departmentName, categoryName), boldFont)));
                    table.addCell(new PdfPCell(new Phrase(getCategoryCostTotalForConsumptionReport(departmentName, categoryName), boldFont)));
                    table.addCell(new PdfPCell(new Phrase(getCategoryRetailTotalForConsumptionReport(departmentName, categoryName), boldFont)));
                    table.addCell(new PdfPCell(new Phrase(getCategoryNetTotalForConsumptionReport(departmentName, categoryName), boldFont)));
                }

                table.addCell(new PdfPCell(new Phrase("Department Total:", boldFont)));
                table.addCell(new PdfPCell(new Phrase("", normalFont))); // Qty total can be left empty for clarity
                table.addCell(new PdfPCell(new Phrase(getDepartmentPurchaseTotalForConsumptionReport(departmentName), boldFont)));
                table.addCell(new PdfPCell(new Phrase(getDepartmentCostTotalForConsumptionReport(departmentName), boldFont)));
                table.addCell(new PdfPCell(new Phrase(getDepartmentRetailTotalForConsumptionReport(departmentName), boldFont)));
                table.addCell(new PdfPCell(new Phrase(getDepartmentNetTotalForConsumptionReport(departmentName), boldFont)));

                document.add(table);
            }

            PdfPTable grandTotalTable = new PdfPTable(5);
            grandTotalTable.setWidthPercentage(100);
            grandTotalTable.setWidths(new float[]{4, 2, 2, 2, 2});
            grandTotalTable.addCell(new PdfPCell(new Phrase("Grand Total", boldFont)));
            grandTotalTable.addCell(new PdfPCell(new Phrase(String.format("%.2f", totalPurchase), normalFont)));
            grandTotalTable.addCell(new PdfPCell(new Phrase(String.format("%.2f", totalCostValue), normalFont)));
            grandTotalTable.addCell(new PdfPCell(new Phrase(String.format("%.2f", totalRetailValue), normalFont)));
            grandTotalTable.addCell(new PdfPCell(new Phrase(String.format("%.2f", totalSaleValue), normalFont)));

            document.add(grandTotalTable);

            document.close();
            out.flush();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage(), e);
            context.responseComplete();
        }
    }

    public void exportConsumptionReportSummaryToExcel() {
        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=Consumption_Report.xlsx");
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("Consumption Report");
            int rowIndex = 0;

            XSSFCellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            XSSFCellStyle titleStyle = workbook.createCellStyle();
            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleStyle.setFont(titleFont);

            XSSFCellStyle amountStyle = workbook.createCellStyle();
            amountStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));

            SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy hh:mm a");

            // Title
            Row titleRow = sheet.createRow(rowIndex++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("Consumption Report - Department Summary");
            titleCell.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 5));

            // Filter details header
            Row dateRow = sheet.createRow(rowIndex++);
            dateRow.createCell(0).setCellValue("From: " + sdf.format(getFromDate()) + "    To: " + sdf.format(getToDate()));
            sheet.addMergedRegion(new CellRangeAddress(rowIndex - 1, rowIndex - 1, 0, 5));

            if (institution != null) {
                Row filterRow = sheet.createRow(rowIndex++);
                filterRow.createCell(0).setCellValue("Institution: " + institution.getName());
            }
            if (site != null) {
                Row filterRow = sheet.createRow(rowIndex++);
                filterRow.createCell(0).setCellValue("Site: " + site.getName());
            }
            if (dept != null) {
                Row filterRow = sheet.createRow(rowIndex++);
                filterRow.createCell(0).setCellValue("Department: " + dept.getName());
            }
            if (category != null) {
                Row filterRow = sheet.createRow(rowIndex++);
                filterRow.createCell(0).setCellValue("Category: " + category.getName());
            }
            if (dosageForm != null) {
                Row filterRow = sheet.createRow(rowIndex++);
                filterRow.createCell(0).setCellValue("Dosage Form: " + dosageForm.getName());
            }
            if (item != null) {
                Row filterRow = sheet.createRow(rowIndex++);
                filterRow.createCell(0).setCellValue("Item: " + item.getName());
            }
            if (toDepartment != null) {
                Row filterRow = sheet.createRow(rowIndex++);
                filterRow.createCell(0).setCellValue("Consumption Department: " + toDepartment.getName());
            }
            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                Row filterRow = sheet.createRow(rowIndex++);
                filterRow.createCell(0).setCellValue("Department Types: " + getSelectedDepartmentTypesString());
            }

            rowIndex++; // blank row before data

            Row headerRow = sheet.createRow(rowIndex++);
            Cell headerCell0 = headerRow.createCell(0);
            headerCell0.setCellValue("Department");
            headerCell0.setCellStyle(headerStyle);

            Cell headerCell1 = headerRow.createCell(1);
            headerCell1.setCellValue("Consumption Department");
            headerCell1.setCellStyle(headerStyle);

            Cell headerCell2 = headerRow.createCell(2);
            headerCell2.setCellValue("Purchase Value");
            headerCell2.setCellStyle(headerStyle);

            Cell headerCell3 = headerRow.createCell(3);
            headerCell3.setCellValue("Cost Value");
            headerCell3.setCellStyle(headerStyle);

            Cell headerCell4 = headerRow.createCell(4);
            headerCell4.setCellValue("Retail Value");
            headerCell4.setCellStyle(headerStyle);

            Cell headerCell5 = headerRow.createCell(5);
            headerCell5.setCellValue("Net Total");
            headerCell5.setCellStyle(headerStyle);

            for (Map.Entry<String, Map<String, Double[]>> departmentEntry : getDepartmentTotals().entrySet()) {
                String departmentName = departmentEntry.getKey();
                Map<String, Double[]> consumptionMap = departmentEntry.getValue();

                Row departmentRow = sheet.createRow(rowIndex++);
                Cell departmentCell = departmentRow.createCell(0);
                departmentCell.setCellValue(departmentName);
                departmentCell.setCellStyle(headerStyle);

                for (Map.Entry<String, Double[]> consumptionEntry : consumptionMap.entrySet()) {
                    String consumptionDepartment = consumptionEntry.getKey();
                    Double purchaseValue = consumptionEntry.getValue()[0];
                    Double costValue = consumptionEntry.getValue()[1];
                    Double retailValue = consumptionEntry.getValue()[2];
                    Double netTotal = consumptionEntry.getValue()[3];

                    Row dataRow = sheet.createRow(rowIndex++);
                    dataRow.createCell(0).setCellValue("");
                    dataRow.createCell(1).setCellValue(consumptionDepartment);
                    Cell purchaseCell = dataRow.createCell(2);
                    purchaseCell.setCellValue(purchaseValue);
                    purchaseCell.setCellStyle(amountStyle);
                    Cell costCell = dataRow.createCell(3);
                    costCell.setCellValue(costValue);
                    costCell.setCellStyle(amountStyle);
                    Cell retailCell = dataRow.createCell(4);
                    retailCell.setCellValue(retailValue);
                    retailCell.setCellStyle(amountStyle);
                    Cell netTotalCell = dataRow.createCell(5);
                    netTotalCell.setCellValue(netTotal);
                    netTotalCell.setCellStyle(amountStyle);
                }

                Row totalRow = sheet.createRow(rowIndex++);
                totalRow.createCell(1).setCellValue("Total:");
                Cell totalPurchaseCell = totalRow.createCell(2);
                totalPurchaseCell.setCellValue(getPharmacyTotals().get(departmentName)[0]);
                totalPurchaseCell.setCellStyle(amountStyle);
                Cell totalCostCell = totalRow.createCell(3);
                totalCostCell.setCellValue(getPharmacyTotals().get(departmentName)[1]);
                totalCostCell.setCellStyle(amountStyle);
                Cell totalRetailCell = totalRow.createCell(4);
                totalRetailCell.setCellValue(getPharmacyTotals().get(departmentName)[2]);
                totalRetailCell.setCellStyle(amountStyle);
                Cell totalNetCell = totalRow.createCell(5);
                totalNetCell.setCellValue(getPharmacyTotals().get(departmentName)[3]);
                totalNetCell.setCellStyle(amountStyle);
            }

            Row grandTotalRow = sheet.createRow(rowIndex++);
            grandTotalRow.createCell(1).setCellValue("Grand Total:");
            Cell grandTotalPurchaseCell = grandTotalRow.createCell(2);
            grandTotalPurchaseCell.setCellValue(getTotalPurchase());
            grandTotalPurchaseCell.setCellStyle(amountStyle);
            Cell grandTotalCostCell = grandTotalRow.createCell(3);
            grandTotalCostCell.setCellValue(getTotalCostValue());
            grandTotalCostCell.setCellStyle(amountStyle);
            Cell grandTotalRetailCell = grandTotalRow.createCell(4);
            grandTotalRetailCell.setCellValue(getTotalRetailValue());
            grandTotalRetailCell.setCellStyle(amountStyle);
            Cell grandTotalNetCell = grandTotalRow.createCell(5);
            grandTotalNetCell.setCellValue(getTotalSaleValue());
            grandTotalNetCell.setCellStyle(amountStyle);

            // Footer - printed time and user
            rowIndex++; // blank row
            Row footerRow = sheet.createRow(rowIndex++);
            String userName = sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getName() : "";
            footerRow.createCell(0).setCellValue("Printed by: " + userName);
            footerRow.createCell(4).setCellValue("Printed on: " + sdf.format(new Date()));

            for (int i = 0; i < 6; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            out.flush();
            context.responseComplete();

        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage(), e);
            context.responseComplete();
        }
    }

    public void exportConsumptionReportSummaryToPdf() {
        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=Consumption_Report.pdf");
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy hh:mm a");

            com.itextpdf.text.Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            Paragraph title = new Paragraph("Consumption Report - Department Summary", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(10);
            document.add(title);

            // Filter details header
            com.itextpdf.text.Font filterFont = FontFactory.getFont(FontFactory.HELVETICA, 9);
            com.itextpdf.text.Font filterBoldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);

            Paragraph datePara = new Paragraph();
            datePara.add(new Phrase("From: ", filterBoldFont));
            datePara.add(new Phrase(sdf.format(getFromDate()), filterFont));
            datePara.add(new Phrase("    To: ", filterBoldFont));
            datePara.add(new Phrase(sdf.format(getToDate()), filterFont));
            document.add(datePara);

            if (institution != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Institution: ", filterBoldFont));
                p.add(new Phrase(institution.getName(), filterFont));
                document.add(p);
            }
            if (site != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Site: ", filterBoldFont));
                p.add(new Phrase(site.getName(), filterFont));
                document.add(p);
            }
            if (dept != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Department: ", filterBoldFont));
                p.add(new Phrase(dept.getName(), filterFont));
                document.add(p);
            }
            if (category != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Category: ", filterBoldFont));
                p.add(new Phrase(category.getName(), filterFont));
                document.add(p);
            }
            if (dosageForm != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Dosage Form: ", filterBoldFont));
                p.add(new Phrase(dosageForm.getName(), filterFont));
                document.add(p);
            }
            if (item != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Item: ", filterBoldFont));
                p.add(new Phrase(item.getName(), filterFont));
                document.add(p);
            }
            if (toDepartment != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Consumption Department: ", filterBoldFont));
                p.add(new Phrase(toDepartment.getName(), filterFont));
                document.add(p);
            }
            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Department Types: ", filterBoldFont));
                p.add(new Phrase(getSelectedDepartmentTypesString(), filterFont));
                document.add(p);
            }

            document.add(new Paragraph(" ")); // spacing before table

            com.itextpdf.text.Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            com.itextpdf.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 10);
            PdfPTable table = new PdfPTable(6);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{2.0f, 3.0f, 2.0f, 2.0f, 2.0f, 2.0f});

            String[] headers = {"Department", "Consumption Department", "Purchase Value", "Cost Value", "Retail Value", "Net Total"};
            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(header, boldFont));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cell);
            }

            DecimalFormat decimalFormat = new DecimalFormat("#,##0.00");

            for (Map.Entry<String, Map<String, Double[]>> departmentEntry : getDepartmentTotals().entrySet()) {
                String departmentName = departmentEntry.getKey();
                Map<String, Double[]> consumptionMap = departmentEntry.getValue();

                PdfPCell departmentCell = new PdfPCell(new Phrase(departmentName, boldFont));
                departmentCell.setColspan(6);
                departmentCell.setBackgroundColor(BaseColor.LIGHT_GRAY);
                table.addCell(departmentCell);

                for (Map.Entry<String, Double[]> consumptionEntry : consumptionMap.entrySet()) {
                    String consumptionDepartment = consumptionEntry.getKey();
                    Double purchaseValue = consumptionEntry.getValue()[0];
                    Double costValue = consumptionEntry.getValue()[1];
                    Double retailValue = consumptionEntry.getValue()[2];
                    Double netTotal = consumptionEntry.getValue()[3];

                    table.addCell(new PdfPCell(new Phrase("", normalFont)));
                    table.addCell(new PdfPCell(new Phrase(consumptionDepartment, normalFont)));
                    table.addCell(new PdfPCell(new Phrase(decimalFormat.format(purchaseValue), normalFont)));
                    table.addCell(new PdfPCell(new Phrase(decimalFormat.format(costValue), normalFont)));
                    table.addCell(new PdfPCell(new Phrase(decimalFormat.format(retailValue), normalFont)));
                    table.addCell(new PdfPCell(new Phrase(decimalFormat.format(netTotal), normalFont)));
                }

                table.addCell(new PdfPCell(new Phrase("", normalFont)));
                table.addCell(new PdfPCell(new Phrase("Total:", boldFont)));
                table.addCell(new PdfPCell(new Phrase(decimalFormat.format(getPharmacyTotals().get(departmentName)[0]), boldFont)));
                table.addCell(new PdfPCell(new Phrase(decimalFormat.format(getPharmacyTotals().get(departmentName)[1]), boldFont)));
                table.addCell(new PdfPCell(new Phrase(decimalFormat.format(getPharmacyTotals().get(departmentName)[2]), boldFont)));
                table.addCell(new PdfPCell(new Phrase(decimalFormat.format(getPharmacyTotals().get(departmentName)[3]), boldFont)));
            }

            table.addCell(new PdfPCell(new Phrase("", normalFont)));
            table.addCell(new PdfPCell(new Phrase("Grand Total:", boldFont)));
            table.addCell(new PdfPCell(new Phrase(decimalFormat.format(getTotalPurchase()), boldFont)));
            table.addCell(new PdfPCell(new Phrase(decimalFormat.format(getTotalCostValue()), boldFont)));
            table.addCell(new PdfPCell(new Phrase(decimalFormat.format(getTotalRetailValue()), boldFont)));
            table.addCell(new PdfPCell(new Phrase(decimalFormat.format(getTotalSaleValue()), boldFont)));

            document.add(table);

            // Footer - printed time and user
            document.add(new Paragraph(" "));
            String userName = sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getName() : "";
            Paragraph footerPara = new Paragraph();
            footerPara.add(new Phrase("Printed by: " + userName, filterFont));
            footerPara.add(new Phrase("    Printed on: " + sdf.format(new Date()), filterFont));
            document.add(footerPara);

            document.close();
            out.flush();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage(), e);
            context.responseComplete();
        }
    }

    public List<String1Value1> calculateTotals(List<Bill> billList) {
        data = new ArrayList<>();
        totalPurchase = 0.0;
        totalSaleValue = 0.0;
        totalCostValue = 0.0;
        totalCreditPurchaseValue = 0.0;
        totalCreditSaleValue = 0.0;
        totalCashPurchaseValue = 0.0;
        totalCashSaleValue = 0.0;
        totalCashCostValue = 0.0;
        totalCreditCostValue = 0.0;

        double totalCardPurchaseValue = 0.0, totalCardSaleValue = 0.0, totalCardCostValue = 0.0;
        double totalChequePurchaseValue = 0.0, totalChequeSaleValue = 0.0, totalChequeCostValue = 0.0;
        double totalSlipPurchaseValue = 0.0, totalSlipSaleValue = 0.0, totalSlipCostValue = 0.0;
        double totalEwalletPurchaseValue = 0.0, totalEwalletSaleValue = 0.0, totalEwalletCostValue = 0.0;
        double totalNonePurchaseValue = 0.0, totalNoneSaleValue = 0.0, totalNoneCostValue = 0.0;
        double totalOtherPurchaseValue = 0.0, totalOtherSaleValue = 0.0, totalOtherCostValue = 0.0;

        for (Bill bill : billList) {
            boolean isCancelled = bill.getBillTypeAtomic().equals(BillTypeAtomic.PHARMACY_GRN_CANCELLED)
                    || bill.getBillTypeAtomic().equals(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED)
                    || bill.getBillTypeAtomic().equals(BillTypeAtomic.PHARMACY_GRN_RETURN)
                    || bill.getBillTypeAtomic().equals(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND);

            double netTotal = 0.0;
            double saleValue = 0.0;
            double costValue = 0.0;

            if (isCancelled) {
                if (bill.getBillFinanceDetails() != null && bill.getBillFinanceDetails().getLineNetTotal() != null) {
                    double lineNetTotalValue = bill.getBillFinanceDetails().getLineNetTotal().doubleValue();
                    netTotal = lineNetTotalValue > 0.0 ? -lineNetTotalValue : lineNetTotalValue;
                }

                if (bill.getBillFinanceDetails() != null && bill.getBillFinanceDetails().getTotalRetailSaleValue() != null) {
                    double retailSaleValue = bill.getBillFinanceDetails().getTotalRetailSaleValue().doubleValue();
                    saleValue = retailSaleValue > 0.0 ? -retailSaleValue : retailSaleValue;
                }

                if (bill.getBillFinanceDetails() != null && bill.getBillFinanceDetails().getTotalCostValue() != null) {
                    double totalCostValue = bill.getBillFinanceDetails().getTotalCostValue().doubleValue();
                    costValue = totalCostValue > 0.0 ? -totalCostValue : totalCostValue;
                }
            } else {
                netTotal = bill.getNetTotal();
                saleValue = bill.getSaleValue();
                costValue = bill.getBillFinanceDetails() != null ? (bill.getBillFinanceDetails().getTotalCostValue() != null
                        ? bill.getBillFinanceDetails().getTotalCostValue().doubleValue() : 0.0) : 0.0;
            }

            if (bill.getPaymentMethod() == null || (bill.getReferenceBill() != null && bill.getReferenceBill().getPaymentMethod() == null)) {
                Logger.getLogger(PharmacyController.class.getName()).log(Level.WARNING, "Bill {0} has no payment method", bill.getId());
                continue;
            }

            switch (bill.getPaymentMethod()) {
                case Credit:
                    totalCreditPurchaseValue += netTotal;
                    totalCreditSaleValue += saleValue;
                    totalCreditCostValue += costValue;
                    break;
                case Cash:
                    totalCashPurchaseValue += netTotal;
                    totalCashSaleValue += saleValue;
                    totalCashCostValue += costValue;
                    break;
                case Card:
                    totalCardPurchaseValue += netTotal;
                    totalCardSaleValue += saleValue;
                    totalCardCostValue += costValue;
                    break;
                case Cheque:
                    totalChequePurchaseValue += netTotal;
                    totalChequeSaleValue += saleValue;
                    totalChequeCostValue += costValue;
                    break;
                case Slip:
                    totalSlipPurchaseValue += netTotal;
                    totalSlipSaleValue += saleValue;
                    totalSlipCostValue += costValue;
                    break;
                case ewallet:
                    totalEwalletPurchaseValue += netTotal;
                    totalEwalletSaleValue += saleValue;
                    totalEwalletCostValue += costValue;
                    break;
                case None:
                    totalNonePurchaseValue += netTotal;
                    totalNoneSaleValue += saleValue;
                    totalNoneCostValue += costValue;
                    break;
                default:
                    totalOtherPurchaseValue += netTotal;
                    totalOtherSaleValue += saleValue;
                    totalOtherCostValue += costValue;
                    break;
            }

            totalPurchase += netTotal;
            totalSaleValue += saleValue;
            totalCostValue += costValue;
        }

        addIfNotZero(data, "Final Cash Total", totalCashPurchaseValue, totalCashSaleValue, totalCashCostValue);
        addIfNotZero(data, "Final Credit Total", totalCreditPurchaseValue, totalCreditSaleValue, totalCreditCostValue);
        addIfNotZero(data, "Final Card Total", totalCardPurchaseValue, totalCardSaleValue, totalCardCostValue);
        addIfNotZero(data, "Final Cheque Total", totalChequePurchaseValue, totalChequeSaleValue, totalChequeCostValue);
        addIfNotZero(data, "Final Slip Total", totalSlipPurchaseValue, totalSlipSaleValue, totalSlipCostValue);
        addIfNotZero(data, "Final eWallet Total", totalEwalletPurchaseValue, totalEwalletSaleValue, totalEwalletCostValue);
        addIfNotZero(data, "Final None Total", totalNonePurchaseValue, totalNoneSaleValue, totalNoneCostValue);
        addIfNotZero(data, "Final Other Total", totalOtherPurchaseValue, totalOtherSaleValue, totalOtherCostValue);
        addIfNotZero(data, "Final Net Total", totalPurchase, totalSaleValue, totalCostValue);

        return data;
    }

    /**
     * Calculates totals for Detail Report type. This method uses simplified
     * logic as values are already in plus or minus based on bill type. Only
     * distinguishes between Credit and non-Credit payment methods.
     *
     * @param billList List of bills to calculate totals from
     * @return List of String1Value1 objects containing the calculated totals
     */
    public List<String1Value1> calculateTotalsForDetailReport(List<Bill> billList) {
        data = new ArrayList<>();
        totalPurchase = 0.0;
        totalSaleValue = 0.0;
        totalCostValue = 0.0;
        totalCreditPurchaseValue = 0.0;
        totalCreditSaleValue = 0.0;
        totalCashPurchaseValue = 0.0;
        totalCashSaleValue = 0.0;
        totalCashCostValue = 0.0;
        totalCreditCostValue = 0.0;
        totalNetTotal = 0.0;
        totalCashNetTotal = 0.0;
        totalCreditNetTotal = 0.0;

        for (Bill bill : billList) {
            // Get values directly from bill - use as-is from database
            // Values are already in correct +/- format based on bill type
            double purchaseValue = 0.0;
            double saleValue = 0.0;
            double costValue = 0.0;

            if (bill.getBillFinanceDetails() != null) {
                purchaseValue = bill.getBillFinanceDetails().getTotalPurchaseValue() != null
                        ? bill.getBillFinanceDetails().getTotalPurchaseValue().doubleValue()
                        : 0.0;

                saleValue = bill.getBillFinanceDetails().getTotalRetailSaleValue() != null
                        ? bill.getBillFinanceDetails().getTotalRetailSaleValue().doubleValue()
                        : 0.0;

                costValue = bill.getBillFinanceDetails().getTotalCostValue() != null
                        ? bill.getBillFinanceDetails().getTotalCostValue().doubleValue()
                        : 0.0;
            }

            // Determine the correct payment method to use
            // For return/refund/cancellation bills, use the original bill's payment method
            PaymentMethod paymentMethod = null;
            if (bill.getReferenceBill() != null) {
                // This is a return/refund/cancellation bill - use reference bill's payment method
                paymentMethod = bill.getReferenceBill().getPaymentMethod();
            } else {
                // Regular bill - use its own payment method
                paymentMethod = bill.getPaymentMethod();
            }

            // If payment method is still null, log warning and treat as non-credit (cash/other)
            if (paymentMethod == null) {
                Logger.getLogger(PharmacyController.class.getName()).log(Level.WARNING,
                        "Bill {0} has no payment method (treating as non-credit)", bill.getId());
            }

            // Get net total value
            double netTotal = bill.getNetTotal();

            // Separate by Credit vs non-Credit (Cash and others)
            // Treat null payment method as non-credit (cash/other)
            if (paymentMethod == PaymentMethod.Credit) {
                totalCreditPurchaseValue += purchaseValue;
                totalCreditSaleValue += saleValue;
                totalCreditCostValue += costValue;
                totalCreditNetTotal += netTotal;
            } else {
                // All non-credit payments (Cash, Card, Cheque, etc.) go to "Cash" totals
                // This includes null payment methods
                totalCashPurchaseValue += purchaseValue;
                totalCashSaleValue += saleValue;
                totalCashCostValue += costValue;
                totalCashNetTotal += netTotal;
            }

            // Add to overall totals
            totalPurchase += purchaseValue;
            totalSaleValue += saleValue;
            totalCostValue += costValue;
            totalNetTotal += netTotal;
        }

        // Add summary rows
        addIfNotZero(data, "Final Cash Total", totalCashPurchaseValue, totalCashSaleValue, totalCashCostValue, totalCashNetTotal);
        addIfNotZero(data, "Final Credit Total", totalCreditPurchaseValue, totalCreditSaleValue, totalCreditCostValue, totalCreditNetTotal);
        addIfNotZero(data, "Final Net Total", totalPurchase, totalSaleValue, totalCostValue, totalNetTotal);

        return data;
    }

    private void addIfNotZero(List<String1Value1> data, String label, double value, double value2, double value3) {
        addIfNotZero(data, label, value, value2, value3, 0.0);
    }

    private void addIfNotZero(List<String1Value1> data, String label, double value, double value2, double value3, double value4) {
        if (value != 0 || value2 != 0 || value3 != 0 || value4 != 0) {
            String1Value1 entry = new String1Value1();
            entry.setString(label);
            entry.setValue(value);
            entry.setValue2(value2);
            entry.setValue3(value3);
            entry.setValue4(value4);
            data.add(entry);
        }
    }

    @Deprecated
    public List<String1Value1> calculateTotalsOld(List<Bill> billList) {
        data = new ArrayList<>();

        totalSaleValue = 0.0;
        totalCreditSaleValue = 0.0;
        totalCashSaleValue = 0.0;

        String1Value1 credit = new String1Value1();
        String1Value1 cash = new String1Value1();
        String1Value1 cashAndCredit = new String1Value1();

        cash.setString("Final Cash Total");
        credit.setString("Final Credit Total");
        cashAndCredit.setString("Final Cash and Credit Total");

        for (Bill bill : billList) {
            if (bill.getPaymentMethod() == PaymentMethod.Credit) {
                totalCreditPurchaseValue += bill.getNetTotal();
                totalCreditSaleValue += bill.getSaleValue();
            } else if (bill.getPaymentMethod() == PaymentMethod.Cash) {
                totalCashPurchaseValue += bill.getNetTotal();
                totalCashSaleValue += bill.getSaleValue();
            }
            totalPurchase += bill.getNetTotal();
            totalSaleValue += bill.getSaleValue();
        }
        credit.setValue(totalCreditPurchaseValue);
        credit.setValue2(totalCreditSaleValue);

        cash.setValue(totalCashPurchaseValue);
        cash.setValue2(totalCashSaleValue);

        cashAndCredit.setValue(totalPurchase);
        cashAndCredit.setValue2(totalSaleValue);

        data.add(cash);
        data.add(credit);
        data.add(cashAndCredit);

        return data;
    }

    public List<String1Value1> calculateTotalsForBillItems(List<BillItem> billItemList) {
        data = new ArrayList<>();

        totalSaleValue = 0.0;
        totalCreditSaleValue = 0.0;
        totalCashSaleValue = 0.0;

        String1Value1 credit = new String1Value1();
        String1Value1 cash = new String1Value1();
        String1Value1 cashAndCredit = new String1Value1();

        cash.setString("Final Cash Total");
        credit.setString("Final Credit Total");
        cashAndCredit.setString("Final Cash and Credit Total");

        // Use a set to keep track of processed bills
        Set<Long> processedBillIds = new HashSet<>();

        for (BillItem billItem : billItemList) {
            Bill bill = billItem.getBill(); // Access the associated Bill object

            // Process each bill only once
            if (!processedBillIds.contains(bill.getId())) {
                processedBillIds.add(bill.getId()); // Mark the bill as processed

                if (bill.getPaymentMethod() == PaymentMethod.Credit) {
                    totalCreditPurchaseValue += bill.getNetTotal();
                    totalCreditSaleValue += bill.getSaleValue();
                } else if (bill.getPaymentMethod() == PaymentMethod.Cash) {
                    totalCashPurchaseValue += bill.getNetTotal();
                    totalCashSaleValue += bill.getSaleValue();
                }
                totalPurchase += bill.getNetTotal();
                totalSaleValue += bill.getSaleValue();
            }
        }

        credit.setValue(totalCreditPurchaseValue);
        credit.setValue2(totalCreditSaleValue);

        cash.setValue(totalCashPurchaseValue);
        cash.setValue2(totalCashSaleValue);

        cashAndCredit.setValue(totalPurchase);
        cashAndCredit.setValue2(totalSaleValue);

        data.add(cash);
        data.add(credit);
        data.add(cashAndCredit);

        return data;
    }

    public void createStockTransferReport() {
        reportTimerController.trackReportExecution(() -> {
            resetFields();
//            BillType bt;

            List<BillTypeAtomic> billTypeAtomics = new ArrayList<>();
            if ("issue".equals(transferType)) {
//                bt = BillType.PharmacyTransferIssue;
                billTypeAtomics.add(BillTypeAtomic.PHARMACY_ISSUE);
                billTypeAtomics.add(BillTypeAtomic.PHARMACY_ISSUE_RETURN);
                billTypeAtomics.add(BillTypeAtomic.PHARMACY_ISSUE_CANCELLED);
            } else {
//                bt = BillType.PharmacyTransferReceive;
                billTypeAtomics.add(BillTypeAtomic.PHARMACY_RECEIVE);
                billTypeAtomics.add(BillTypeAtomic.PHARMACY_RECEIVE_CANCELLED);
            }

            if ("summeryReport".equals(reportType)) {
                generateReportAsSummary(billTypeAtomics);

            } else if ("detailReport".equals(reportType)) {
                generateReportByBillItems(billTypeAtomics);

            } else if ("byBill".equals(reportType)) {
                generateReportByDepartmentWiseBill(billTypeAtomics);

            } else if ("breakdownSummary".equals(reportType)) {
                boolean primaryFromDepartment = "issue".equals(transferType);
                breakdownPrimaryColumnLabel = primaryFromDepartment ? "Issued From" : "Received To";
                List<BillTypeAtomic> atomics = Collections.singletonList(
                        primaryFromDepartment ? BillTypeAtomic.PHARMACY_ISSUE : BillTypeAtomic.PHARMACY_RECEIVE
                );
                generateBreakdownSummary(atomics, primaryFromDepartment);

            }
        }, InventoryReports.STOCK_TRANSFER_REPORT, sessionController.getLoggedUser());
    }

    public void exportStockTransferDetailReportToExcel() {
        if (departmentWiseRows == null || departmentWiseRows.isEmpty()) {
            JsfUtil.addErrorMessage("No data available to export for the selected filters.");
            return;
        }
        
        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String filename = "Stock_Transfer_Detail_Report";
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        if (transferType != null) {
            filename += "_" + (transferType.equals("receive") ? "Receive" : "Issue");
        }
        if (dates != null && !dates.isEmpty()) {
            filename += "_" + dates;
        }
        filename += ".xlsx";

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=" + filename);

        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = getFiltersForStockTrasnferReport();

        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {

            XSSFSheet sheet = workbook.createSheet("Stock Transfer Detail Report");
            int rowIndex = 0;

            if (filters != null && !filters.isEmpty()) {
                rowIndex = addMetaDataToExcelSheet(workbook, sheet, rowIndex, "Stock Transfer Report", filters);
            }
            
            // Create header row
            Row headerRow = sheet.createRow(rowIndex++);
            headerRow.createCell(0).setCellValue("Department");
            headerRow.createCell(1).setCellValue("Bill No");
            headerRow.createCell(2).setCellValue("Approval Date");
            headerRow.createCell(3).setCellValue("Ref Bill No");
            headerRow.createCell(4).setCellValue("Ref Bill Approved Date and Time");
            headerRow.createCell(5).setCellValue("Item Description");
            headerRow.createCell(6).setCellValue("Item Code");
            headerRow.createCell(7).setCellValue("Quantity");
            headerRow.createCell(8).setCellValue("Unit");
            headerRow.createCell(9).setCellValue("Purchase Rate");
            headerRow.createCell(10).setCellValue("Purchase Value");

            boolean costingEnabled = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);
            if (costingEnabled) {
                headerRow.createCell(11).setCellValue("Cost Rate");
                headerRow.createCell(12).setCellValue("Cost Value");
                headerRow.createCell(13).setCellValue("Issue Approved User");
            } else {
                headerRow.createCell(11).setCellValue("Issue Approved User");
            }

            for (Map.Entry<String, List<StockTransferDetailRowDTO>> deptEntry : departmentWiseRows.entrySet()) {
                String departmentName = deptEntry.getKey();
                List<StockTransferDetailRowDTO> billItems = deptEntry.getValue();

                for (StockTransferDetailRowDTO i : billItems) {
                    Row dataRow = sheet.createRow(rowIndex++);
                    int colIndex = 0;

                    dataRow.createCell(colIndex++).setCellValue(departmentName);
                    dataRow.createCell(colIndex++).setCellValue(i.getBillDeptId() != null ? i.getBillDeptId() : "-");
                    dataRow.createCell(colIndex++).setCellValue(i.getBillCreatedAt() != null ? sdf.format(i.getBillCreatedAt()) : "-");
                    dataRow.createCell(colIndex++).setCellValue(i.getRefBillId() != null ? i.getRefBillDeptId() : "-");
                    dataRow.createCell(colIndex++).setCellValue(i.getRefBillCreatedAt() != null ? sdf.format(i.getRefBillCreatedAt()) : "-");
                    dataRow.createCell(colIndex++).setCellValue(i.getItemName() != null ? i.getItemName() : "-");
                    dataRow.createCell(colIndex++).setCellValue(i.getItemCode() != null ? i.getItemCode() : "-");
                    dataRow.createCell(colIndex++).setCellValue(i.getQty() != null ? i.getQty() : 0.0);
                    dataRow.createCell(colIndex++).setCellValue(i.getStrengthUnitName() != null ? i.getStrengthUnitName() : "-");
                    // Use BIFD purchase rate instead of PharmaceuticalBillItem purchase rate for consistency
                    double purchaseRate = i.getPurchaseRate() != null ? i.getPurchaseRate().doubleValue() : 0;
                    double purchaseValue = i.getValueAtPurchaseRate() != null ? i.getValueAtPurchaseRate().doubleValue() : 0;
                    dataRow.createCell(colIndex++).setCellValue(purchaseRate);
                    dataRow.createCell(colIndex++).setCellValue(purchaseValue);

                    if (costingEnabled) {
                        // Use BIFD cost rate instead of ItemBatch cost rate for consistency
                        double costRate = i.getCostRate() != null ? i.getCostRate().doubleValue() : 0;
                        double costValue = i.getValueAtCostRate() != null ? i.getValueAtCostRate().doubleValue() : 0;
                        dataRow.createCell(colIndex++).setCellValue(costRate);
                        dataRow.createCell(colIndex++).setCellValue(costValue);
                    }

                    dataRow.createCell(colIndex++).setCellValue(i.getCreaterName() != null ? i.getCreaterName() : "-");
                }
                Row footerRow = sheet.createRow(rowIndex++);
                Cell totalLabelCell = footerRow.createCell(0);
                totalLabelCell.setCellValue("Total");

                footerRow.createCell(10).setCellValue(departmentTotalsMap.get(departmentName)[0]);

                if (costingEnabled) {
                    footerRow.createCell(12).setCellValue(departmentTotalsMap.get(departmentName)[1]);
                }
            }

            Font boldFont = workbook.createFont();
            boldFont.setBold(true);

            CellStyle boldStyle = workbook.createCellStyle();
            boldStyle.setFont(boldFont);
            boldStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            boldStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            rowIndex++; // Add an empty row before grand total
            Row grandTotalRow = sheet.createRow(rowIndex++);
            // footer table headers
            grandTotalRow.createCell(0).setCellValue("");
            createCell(grandTotalRow, 1, "Purchase Value", boldStyle);
            createCell(grandTotalRow, 2, "Cost Value", boldStyle);
            createCell(grandTotalRow, 3, "Retail Value", boldStyle);

            // footer table values
            Row grandTotalValueRow = sheet.createRow(rowIndex++);
            createCell(grandTotalValueRow, 0, "Grand Total", boldStyle);
            createCell(grandTotalValueRow, 1, totalPurchase, boldStyle);
            createCell(grandTotalValueRow, 2, totalCostValue, boldStyle);
            createCell(grandTotalValueRow, 3, totalRetailValue, boldStyle);

            workbook.write(out);
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error exporting Stock Transfer Detail Report to Excel", e);
        }
    }

    public void exportStockTransferDetailReportToPDF() {
        if (departmentWiseRows == null || departmentWiseRows.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());
        String filename = "Stock_Transfer_Detail_Report";
        if (transferType != null) {
            filename += "_" + (transferType.equals("receive") ? "Receive" : "Issue");
        }
        if (dates != null && !dates.isEmpty()) {
            filename += "_" + dates;
        }
        filename += ".pdf";

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=" + filename);

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            if (!institutionName.isEmpty()) {
                document.add(new Paragraph(institutionName, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new Paragraph("Stock Transfer Detail Report", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            document.add(new Paragraph("Date: " + sdf.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            boolean costingEnabled = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);
            int columnCount = costingEnabled ? 14 : 12;

            Map<String, Object> filters = getFiltersForStockTrasnferReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {    
                document.add(infoTable);
            }

            PdfPTable table = new PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            if (costingEnabled) {
                columnWidths = new float[]{4f, 3f, 4f, 3f, 4f, 4f, 3f, 3f, 3f, 3f, 3f, 3f, 3f, 4f};
                headers = new String[]{"Department", "Bill No", "Approval Date", "Ref Bill No", "Ref Bill Approved Date", "Item Description", "Item Code", "Quantity", "Unit", "Purchase Rate", "Purchase Value", "Cost Rate", "Cost Value", "Issue Approved User"};
            } else {
                columnWidths = new float[]{4f, 3f, 4f, 3f, 4f, 4f, 3f, 3f, 3f, 3f, 3f, 4f};
                headers = new String[]{"Department", "Bill No", "Approval Date", "Ref Bill No", "Ref Bill Approved Date", "Item Description", "Item Code", "Quantity", "Unit", "Purchase Rate", "Purchase Value", "Issue Approved User"};
            }

            table.setWidths(columnWidths);

            for (String header : headers) {
                addCellToPdfTable(table, header, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_LEFT);
            }

            for (Map.Entry<String, List<StockTransferDetailRowDTO>> deptEntry : departmentWiseRows.entrySet()) {
                String departmentName = deptEntry.getKey();
                List<StockTransferDetailRowDTO> billItems = deptEntry.getValue();

                for (StockTransferDetailRowDTO i : billItems) {
                    addCellToPdfTable(table, departmentName, FontFactory.getFont(FontFactory.HELVETICA, 8));
                    addCellToPdfTable(table, i.getBillDeptId() != null ? i.getBillDeptId() : "-", FontFactory.getFont(FontFactory.HELVETICA, 8));
                    addCellToPdfTable(table, i.getBillCreatedAt() != null ? sdf.format(i.getBillCreatedAt()) : "-", FontFactory.getFont(FontFactory.HELVETICA, 8));
                    addCellToPdfTable(table, i.getRefBillId() != null ? i.getRefBillDeptId() : "-", FontFactory.getFont(FontFactory.HELVETICA, 8));
                    addCellToPdfTable(table, i.getRefBillCreatedAt() != null ? sdf.format(i.getRefBillCreatedAt()) : "-", FontFactory.getFont(FontFactory.HELVETICA, 8));
                    addCellToPdfTable(table, i.getItemName() != null ? i.getItemName() : "-", FontFactory.getFont(FontFactory.HELVETICA, 8));
                    addCellToPdfTable(table, i.getItemCode() != null ? i.getItemCode() : "-", FontFactory.getFont(FontFactory.HELVETICA, 8));
                    addCellToPdfTable(table, String.format("%,.1f", (i.getQty() != null ? i.getQty() : 0.0)), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                    addCellToPdfTable(table, i.getStrengthUnitName() != null ? i.getStrengthUnitName() : "-", FontFactory.getFont(FontFactory.HELVETICA, 8));
                    // Use BIFD purchase rate instead of PharmaceuticalBillItem purchase rate for consistency
                    double purchaseRate = i.getPurchaseRate() != null ? i.getPurchaseRate().doubleValue() : 0;
                    double purchaseValue = i.getValueAtPurchaseRate() != null ? i.getValueAtPurchaseRate().doubleValue() : 0;
                    addCellToPdfTable(table, String.format("%,.2f", purchaseRate), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                    addCellToPdfTable(table, String.format("%,.2f", purchaseValue), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);

                    if (costingEnabled) {
                        // Use BIFD cost rate instead of ItemBatch cost rate for consistency
                        double costRate = i.getCostRate() != null ? i.getCostRate().doubleValue() : 0;
                        double costValue = i.getValueAtCostRate() != null ? i.getValueAtCostRate().doubleValue() : 0;
                        addCellToPdfTable(table, String.format("%,.2f", costRate), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                        addCellToPdfTable(table, String.format("%,.2f", costValue), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                    }

                    addCellToPdfTable(table, i.getCreaterName() != null ? i.getCreaterName() : "-", FontFactory.getFont(FontFactory.HELVETICA, 8));
                }
                PdfPCell totalLabelCell = new PdfPCell(new Phrase("Total", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8)));
                totalLabelCell.setColspan(10);
                totalLabelCell.setHorizontalAlignment(Element.ALIGN_LEFT);
                totalLabelCell.setBackgroundColor(BaseColor.LIGHT_GRAY);
                table.addCell(totalLabelCell);
                addCellToPdfTable(table, String.format("%,.2f", (departmentTotalsMap.get(departmentName)[0])), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);

                if (costingEnabled) {
                    addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
                    addCellToPdfTable(table, String.format("%,.2f", (departmentTotalsMap.get(departmentName)[1])), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
                }

                addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
            }
            document.add(table);

            PdfPTable footerTable = new PdfPTable(4);
            footerTable.setWidthPercentage(100);
            footerTable.setWidths(new float[]{4f, 4f, 4f, 4f});
            footerTable.setSpacingBefore(10);
            
            // footerTable header
            addCellToPdfTable(footerTable, "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_LEFT);
            addCellToPdfTable(footerTable, "Purchase Value", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_LEFT);
            addCellToPdfTable(footerTable, "Cost Value", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_LEFT);
            addCellToPdfTable(footerTable, "Retail Value", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);

            // footerTable totals
            addCellToPdfTable(footerTable, "Grand Total", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_LEFT);
            addCellToPdfTable(footerTable, String.format("%,.2f", totalPurchase), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
            addCellToPdfTable(footerTable, String.format("%,.2f", totalCostValue), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
            addCellToPdfTable(footerTable, String.format("%,.2f", totalRetailValue), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);    
            document.add(footerTable);

            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error exporting Stock Transfer Detail Report to PDF", e);
        }
    }

    public void generateReportByDepartmentWiseBill(BillType billType) {
        Map<String, Object> parameters = new HashMap<>();
        StringBuilder sql = new StringBuilder(
                "SELECT b.toDepartment, "
                + "b.department, "
                + "b.deptId, "
                + "b.createdAt, "
                + "b.backwardReferenceBill, "
                + "b.backwardReferenceBill.deptId, "
                + "SUM(b.netTotal), "
                + "b "
                + "FROM Bill b "
                + "WHERE b.retired = false "
                + "AND b.createdAt BETWEEN :fromDate AND :toDate "
                + "AND b.billType = :billType "
        );

        parameters.put("billType", billType);
        parameters.put("fromDate", fromDate);
        parameters.put("toDate", toDate);

        additionalCommonFilltersForBillEntity(sql, parameters);

        sql.append(" GROUP BY b.toDepartment, b.department, b.deptId, b.createdAt, b.backwardReferenceBill, b.backwardReferenceBill.deptId, b");
        sql.append(" ORDER BY b.id");

        Map<Department, List<DepartmentWiseBill>> departmentWiseBillMap = new HashMap<>();

        try {
            List<Object[]> results = (List<Object[]>) getBillFacade()
                    .findLightsByJpql(sql.toString(), parameters, TemporalType.TIMESTAMP);

            departmentWiseBillList = new ArrayList<>();
            totalPurchase = 0;
            totalCostValue = 0;
            billTableCostTotal = 0.0;
            billTablePurchaseTotal = 0.0;
            billTableRetailTotal = 0.0;

            for (Object[] result : results) {
                Department toDepartment = (Department) result[0];

                // Safe casting for netTotal sum - handle BigDecimal from SUM() function
                Double netTotalSum = null;
                if (result[6] instanceof BigDecimal) {
                    netTotalSum = ((BigDecimal) result[6]).doubleValue();
                } else if (result[6] instanceof Double) {
                    netTotalSum = (Double) result[6];
                } else if (result[6] instanceof Number) {
                    netTotalSum = ((Number) result[6]).doubleValue();
                }

                DepartmentWiseBill departmentWiseBill = new DepartmentWiseBill(
                        (Department) result[1],
                        (String) result[2],
                        (Date) result[3],
                        (Bill) result[4],
                        (String) result[5],
                        netTotalSum,
                        (Bill) result[7]
                );

                departmentWiseBillMap
                        .computeIfAbsent(toDepartment, k -> new ArrayList<>())
                        .add(departmentWiseBill);

                departmentWiseBillList.add(departmentWiseBill);
                totalPurchase += departmentWiseBill.getBill().getNetTotal();

                Bill financeBill = departmentWiseBill.getBill();
                BillFinanceDetails financeDetails = financeBill != null ? financeBill.getBillFinanceDetails() : null;

                double costValue = Math.abs(financeDetails != null && financeDetails.getTotalCostValue() != null
                        ? financeDetails.getTotalCostValue().doubleValue() : 0.0);

                totalCostValue += financeBill.getNetTotal() < 0 ? -costValue : costValue;

                double purchaseValue = extractPositive(financeDetails != null ? financeDetails.getTotalPurchaseValue() : null);
                double retailValue = extractPositive(financeDetails != null ? financeDetails.getTotalRetailSaleValue() : null);

                billTableCostTotal += costValue;
                billTablePurchaseTotal += purchaseValue;
                billTableRetailTotal += retailValue;
            }

            departmentWiseBillList = departmentWiseBillMap.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey(Comparator.comparing(Department::getName)))
                    .flatMap(entry -> entry.getValue().stream())
                    .collect(Collectors.toList());

        } catch (Exception e) {
            JsfUtil.addErrorMessage(e, "Error occurred while generating the consumption report.");
        }
    }

    public void generateReportByDepartmentWiseBill(List<BillTypeAtomic> billTypeAtomics) {
        Map<String, Object> parameters = new HashMap<>();
        // LEFT JOINs keep bills whose optional relations are null; a path in SELECT would inner-join and drop them
        StringBuilder sql = new StringBuilder(
                "SELECT td, "
                + "d, "
                + "b.deptId, "
                + "b.createdAt, "
                + "brb, "
                + "brb.deptId, "
                + "SUM(b.netTotal), "
                + "b "
                + "FROM Bill b "
                + "LEFT JOIN b.toDepartment td "
                + "LEFT JOIN b.department d "
                + "LEFT JOIN b.backwardReferenceBill brb "
                + "WHERE b.retired = false "
                + "AND b.createdAt BETWEEN :fromDate AND :toDate "
                + "AND b.billTypeAtomic IN :billTypeAtomics "
        );

        parameters.put("billTypeAtomics", billTypeAtomics);
        parameters.put("fromDate", fromDate);
        parameters.put("toDate", toDate);

        additionalCommonFilltersForBillEntity(sql, parameters);

        sql.append(" GROUP BY td, d, b.deptId, b.createdAt, brb, brb.deptId, b");
        sql.append(" ORDER BY b.id");

        Map<Department, List<DepartmentWiseBill>> departmentWiseBillMap = new HashMap<>();

        try {
            List<Object[]> results = (List<Object[]>) getBillFacade()
                    .findLightsByJpql(sql.toString(), parameters, TemporalType.TIMESTAMP);

            departmentWiseBillList = new ArrayList<>();
            totalPurchase = 0;
            totalCostValue = 0;
            billTableCostTotal = 0.0;
            billTablePurchaseTotal = 0.0;
            billTableRetailTotal = 0.0;

            for (Object[] result : results) {
                Department toDepartment = (Department) result[0];

                // Safe casting for netTotal sum - handle BigDecimal from SUM() function
                Double netTotalSum = null;
                if (result[6] instanceof BigDecimal) {
                    netTotalSum = ((BigDecimal) result[6]).doubleValue();
                } else if (result[6] instanceof Double) {
                    netTotalSum = (Double) result[6];
                } else if (result[6] instanceof Number) {
                    netTotalSum = ((Number) result[6]).doubleValue();
                }

                DepartmentWiseBill departmentWiseBill = new DepartmentWiseBill(
                        (Department) result[1],
                        (String) result[2],
                        (Date) result[3],
                        (Bill) result[4],
                        (String) result[5],
                        netTotalSum,
                        (Bill) result[7]
                );

                departmentWiseBillMap
                        .computeIfAbsent(toDepartment, k -> new ArrayList<>())
                        .add(departmentWiseBill);

                departmentWiseBillList.add(departmentWiseBill);
                totalPurchase += departmentWiseBill.getBill().getNetTotal();

                Bill financeBill = departmentWiseBill.getBill();
                BillFinanceDetails financeDetails = financeBill != null ? financeBill.getBillFinanceDetails() : null;

                double costValue = Math.abs(financeDetails != null && financeDetails.getTotalCostValue() != null
                        ? financeDetails.getTotalCostValue().doubleValue() : 0.0);

                totalCostValue += financeBill.getNetTotal() < 0 ? -costValue : costValue;

                double purchaseValue = extractPositive(financeDetails != null ? financeDetails.getTotalPurchaseValue() : null);
                double retailValue = extractPositive(financeDetails != null ? financeDetails.getTotalRetailSaleValue() : null);

                billTableCostTotal += costValue;
                billTablePurchaseTotal += purchaseValue;
                billTableRetailTotal += retailValue;
            }

            departmentWiseBillList = departmentWiseBillMap.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey(Comparator.nullsLast(Comparator.comparing(Department::getName, Comparator.nullsLast(Comparator.naturalOrder())))))
                    .flatMap(entry -> entry.getValue().stream())
                    .collect(Collectors.toList());

        } catch (Exception e) {
            JsfUtil.addErrorMessage(e, "Error occurred while generating the consumption report.");
        }
    }

    private void addFilter(StringBuilder sql, Map<String, Object> parameters, String sqlField, String paramKey, Object value) {
        if (value != null) {
            sql.append(" AND ").append(sqlField).append(" = :").append(paramKey).append(" ");
            parameters.put(paramKey, value);
        }
    }

    private void additionalCommonFilltersForBillEntity(StringBuilder sql, Map<String, Object> parameters) {
        addFilter(sql, parameters, "b.fromInstitution", "fIns", fromInstitution);
        addFilter(sql, parameters, "b.fromDepartment.site", "fSite", fromSite);
        addFilter(sql, parameters, "b.fromDepartment", "fDept", fromDepartment);
        addFilter(sql, parameters, "b.toInstitution", "tIns", toInstitution);
        addFilter(sql, parameters, "b.toDepartment.site", "tSite", toSite);
        addFilter(sql, parameters, "b.toDepartment", "tDept", toDepartment);
        if (category != null) {
            sql.append(" AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item.category = :cat) ");
            parameters.put("cat", category);
        }
        if (dosageForm != null) {
            sql.append(" AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item.dosageForm = :df) ");
            parameters.put("df", dosageForm);
        }
        if (item != null) {
            sql.append(" AND EXISTS (SELECT bi FROM BillItem bi WHERE bi.bill = b AND bi.item = :item) ");
            parameters.put("item", item);
        }
        if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
            sql.append(" AND b.departmentType IN :departmentTypes ");
            parameters.put("departmentTypes", selectedDepartmentTypes);
        }
    }

    public void generateReportByBillItems(BillType billType) {
        try {
            boolean costingEnabled = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);

            departmentWiseRows = new HashMap<>();
            pharmacyRows = new ArrayList<>();
            billItems = new ArrayList<>();
            departmentTotalsMap = new HashMap<>();
            Map<String, Object> parameters = new HashMap<>();
            StringBuilder sql = new StringBuilder();

            sql.append("SELECT bi FROM BillItem bi WHERE bi.retired = false ")
                    .append("AND bi.bill.retired = false ")
                    .append("AND bi.bill.createdAt BETWEEN :fromDate AND :toDate ")
                    .append("AND bi.bill.billType = :billType ");

            parameters.put("fromDate", fromDate);
            parameters.put("toDate", toDate);
            parameters.put("billType", billType);

            addFilter(sql, parameters, "bi.bill.fromInstitution", "institution", fromInstitution);
            addFilter(sql, parameters, "bi.bill.fromDepartment.site", "fSite", fromSite);
            addFilter(sql, parameters, "bi.bill.fromDepartment", "fDept", fromDepartment);
            addFilter(sql, parameters, "bi.bill.toInstitution", "tIns", toInstitution);
            addFilter(sql, parameters, "bi.bill.toDepartment.site", "tSite", toSite);
            addFilter(sql, parameters, "bi.bill.toDepartment", "tDept", toDepartment);
            addFilter(sql, parameters, "bi.item", "item", item);
            addFilter(sql, parameters, "bi.item.category", "cat", category);
            addFilter(sql, parameters, "bi.item.dosageForm", "df", dosageForm);
            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                sql.append(" AND bi.bill.departmentType IN :departmentTypes ");
                parameters.put("departmentTypes", selectedDepartmentTypes);
            }

            sql.append(" ORDER BY bi.id DESC");

            billItems = getBillItemFacade().findByJpql(sql.toString(), parameters, TemporalType.TIMESTAMP);

            if (billItems.isEmpty()) {
                pharmacyRows = new ArrayList<>();
                return;
            }

            List<Item> items = billItems.stream()
                    .map(BillItem::getItem)
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.toList());

            if (!items.isEmpty()) {
                List<ItemBatch> allBatches = getItemBatchesByItems(items);
                pharmacyRows = createPharmacyRowsByBillItemsAndItemBatch(billItems, allBatches);

//                totalPurchase = pharmacyRows.stream()
//                        .filter(r -> r.getQuantity() != null && r.getPurchaseValue() != null)
//                        .mapToDouble(r -> r.getQuantity() * r.getPurchaseValue())
//                        .sum();
            }

            for (PharmacyRow row : pharmacyRows) {
                String departmentName = row.getBillItem().getBill().getToDepartment() != null
                        ? row.getBillItem().getBill().getToDepartment().getName()
                        : "Other";

                double purchaseValue = row.getBillItem().getBillItemFinanceDetails() != null
                        && row.getBillItem().getBillItemFinanceDetails().getValueAtPurchaseRate() != null
                        ? row.getBillItem().getBillItemFinanceDetails().getValueAtPurchaseRate().doubleValue() : 0.0;
                double costValue = costingEnabled && row.getBillItem().getBillItemFinanceDetails() != null
                        && row.getBillItem().getBillItemFinanceDetails().getValueAtCostRate() != null
                        ? row.getBillItem().getBillItemFinanceDetails().getValueAtCostRate().doubleValue() : 0.0;

                totalPurchase += purchaseValue;

                double retailValue = row.getBillItem().getBillItemFinanceDetails() != null
                        && row.getBillItem().getBillItemFinanceDetails().getValueAtRetailRate() != null
                        ? row.getBillItem().getBillItemFinanceDetails().getValueAtRetailRate().doubleValue() : 0.0;

                departmentTotalsMap.compute(departmentName, (k, v) -> {
                    if (v == null) {
                        return new Double[]{purchaseValue, costValue, retailValue};
                    } else {
                        v[0] += purchaseValue;
                        v[1] += costValue;
                        v[2] += retailValue;
                        return v;
                    }
                });
            }
        } catch (Exception e) {
            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(FacesMessage.SEVERITY_ERROR, "Error", "Failed to generate report. Please try again."));
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating report by bill items", e);
        }
    }

    public void generateReportByBillItems(List<BillTypeAtomic> billTypeAtomics) {
        try {
            boolean costingEnabled = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);

            departmentWiseRows = new HashMap<>();
            pharmacyRows = new ArrayList<>();
            billItems = new ArrayList<>();
            departmentTotalsMap = new HashMap<>();
            totalPurchase = 0.0;
            totalCostValue = 0.0;
            totalRetailValue = 0.0;
            Map<String, Object> parameters = new HashMap<>();
            StringBuilder sql = new StringBuilder();

            // Flat projection (#24745): loading BillItem entities pulled a huge eager graph per row.
            // Every optional relationship is an explicit LEFT JOIN so no row is dropped.
            sql.append("SELECT new com.divudi.core.data.dto.StockTransferDetailRowDTO(")
                    .append("b.id, b.deptId, b.createdAt, ")
                    .append("rb.id, rb.deptId, rb.createdAt, ")
                    .append("i.name, i.code, cat.name, df.name, su.name, ")
                    .append("pbi.qty, ")
                    .append("f.purchaseRate, f.valueAtPurchaseRate, f.costRate, f.valueAtCostRate, f.retailSaleRate, f.valueAtRetailRate, ")
                    .append("wp.name, td.name) ")
                    .append("FROM BillItem bi JOIN bi.bill b ")
                    .append("LEFT JOIN bi.pharmaceuticalBillItem pbi ")
                    .append("LEFT JOIN bi.billItemFinanceDetails f ")
                    .append("LEFT JOIN bi.item i ")
                    .append("LEFT JOIN i.category cat ")
                    .append("LEFT JOIN i.dosageForm df ")
                    .append("LEFT JOIN i.vmp vmp ")
                    .append("LEFT JOIN vmp.strengthUnit su ")
                    .append("LEFT JOIN b.backwardReferenceBill rb ")
                    .append("LEFT JOIN b.creater cr ")
                    .append("LEFT JOIN cr.webUserPerson wp ")
                    .append("LEFT JOIN b.toDepartment td ")
                    .append("WHERE bi.retired = false ")
                    .append("AND b.retired = false ")
                    .append("AND b.createdAt BETWEEN :fromDate AND :toDate ")
                    .append("AND b.billTypeAtomic IN :billTypeAtomics ");

            parameters.put("fromDate", fromDate);
            parameters.put("toDate", toDate);
            parameters.put("billTypeAtomics", billTypeAtomics);

            addFilter(sql, parameters, "bi.bill.fromInstitution", "institution", fromInstitution);
            addFilter(sql, parameters, "bi.bill.fromDepartment.site", "fSite", fromSite);
            addFilter(sql, parameters, "bi.bill.fromDepartment", "fDept", fromDepartment);
            addFilter(sql, parameters, "bi.bill.toInstitution", "tIns", toInstitution);
            addFilter(sql, parameters, "bi.bill.toDepartment.site", "tSite", toSite);
            addFilter(sql, parameters, "bi.bill.toDepartment", "tDept", toDepartment);
            addFilter(sql, parameters, "bi.item", "item", item);
            addFilter(sql, parameters, "bi.item.category", "cat", category);
            addFilter(sql, parameters, "bi.item.dosageForm", "df", dosageForm);
            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                sql.append(" AND bi.bill.departmentType IN :departmentTypes ");
                parameters.put("departmentTypes", selectedDepartmentTypes);
            }

            sql.append(" ORDER BY bi.id DESC");

            @SuppressWarnings("unchecked")
            List<StockTransferDetailRowDTO> rows = (List<StockTransferDetailRowDTO>) getBillItemFacade()
                    .findLightsByJpql(sql.toString(), parameters, TemporalType.TIMESTAMP);

            if (rows == null || rows.isEmpty()) {
                return;
            }

            for (StockTransferDetailRowDTO row : rows) {
                String departmentName = row.getToDepartmentName() != null ? row.getToDepartmentName() : "Other";

                double purchaseValue = row.getValueAtPurchaseRate() != null
                        ? row.getValueAtPurchaseRate().doubleValue() : 0.0;
                double costValue = costingEnabled && row.getValueAtCostRate() != null
                        ? row.getValueAtCostRate().doubleValue() : 0.0;
                double retailValue = row.getValueAtRetailRate() != null
                        ? row.getValueAtRetailRate().doubleValue() : 0.0;

                totalPurchase += purchaseValue;
                totalCostValue += costValue;
                totalRetailValue += retailValue;

                departmentWiseRows.computeIfAbsent(departmentName, k -> new ArrayList<>()).add(row);

                departmentTotalsMap.compute(departmentName, (k, v) -> {
                    if (v == null) {
                        return new Double[]{purchaseValue, costValue, retailValue};
                    } else {
                        v[0] += purchaseValue;
                        v[1] += costValue;
                        v[2] += retailValue;
                        return v;
                    }
                });
            }
        } catch (Exception e) {
            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(FacesMessage.SEVERITY_ERROR, "Error", "Failed to generate report. Please try again."));
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating report by bill items", e);
        }
    }

    public void generateBreakdownSummary(List<BillTypeAtomic> billTypeAtomics, boolean primaryFromDepartment) {
        transferBreakdownGroups = new ArrayList<>();
        transferBreakdownTotals = new TransferBreakdownTotals();

        if (billTypeAtomics == null || billTypeAtomics.isEmpty()) {
            return;
        }

        Map<String, Object> parameters = new HashMap<>();
        StringBuilder sql = new StringBuilder();

        sql.append("SELECT fd.name, td.name, pbi.qty, f.valueAtPurchaseRate, f.valueAtCostRate, f.valueAtRetailRate ")
                .append("FROM BillItem bi JOIN bi.bill b JOIN bi.pharmaceuticalBillItem pbi ")
                .append("LEFT JOIN bi.billItemFinanceDetails f ")
                .append("LEFT JOIN b.fromDepartment fd ")
                .append("LEFT JOIN b.toDepartment td ")
                .append("WHERE bi.retired = false ")
                .append("AND b.retired = false ")
                .append("AND b.createdAt BETWEEN :fromDate AND :toDate ")
                .append("AND b.billTypeAtomic IN :billTypeAtomics ")
                .append("AND bi.pharmaceuticalBillItem IS NOT NULL ");

        parameters.put("fromDate", fromDate);
        parameters.put("toDate", toDate);
        parameters.put("billTypeAtomics", billTypeAtomics);

        addFilter(sql, parameters, "bi.bill.fromInstitution", "institution", fromInstitution);
        addFilter(sql, parameters, "bi.bill.fromDepartment.site", "fSite", fromSite);
        addFilter(sql, parameters, "bi.bill.fromDepartment", "fDept", fromDepartment);
        addFilter(sql, parameters, "bi.bill.toInstitution", "tIns", toInstitution);
        addFilter(sql, parameters, "bi.bill.toDepartment.site", "tSite", toSite);
        addFilter(sql, parameters, "bi.bill.toDepartment", "tDept", toDepartment);
        addFilter(sql, parameters, "bi.item", "item", item);
        addFilter(sql, parameters, "bi.item.category", "cat", category);
        addFilter(sql, parameters, "bi.item.dosageForm", "df", dosageForm);
        if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
            sql.append(" AND bi.bill.departmentType IN :departmentTypes ");
            parameters.put("departmentTypes", selectedDepartmentTypes);
        }

        try {
            List<Object[]> rows = getBillItemFacade().findObjectArrayByJpql(sql.toString(), parameters, TemporalType.TIMESTAMP);

            if (rows == null || rows.isEmpty()) {
                return;
            }

            Map<String, TransferBreakdownGroup> groupAccumulator = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

            for (Object[] r : rows) {
                String fromDepartmentName = (String) r[0];
                String toDepartmentName = (String) r[1];
                Number qtyValue = (Number) r[2];

                double quantity = qtyValue != null ? Math.abs(qtyValue.doubleValue()) : 0.0;
                double purchaseValue = extractPositive((BigDecimal) r[3]);
                double costValue = extractPositive((BigDecimal) r[4]);
                double retailValue = extractPositive((BigDecimal) r[5]);

                if (quantity == 0.0 && purchaseValue == 0.0 && costValue == 0.0 && retailValue == 0.0) {
                    continue;
                }

                String primaryDepartmentName = resolveDepartmentName(primaryFromDepartment ? fromDepartmentName : toDepartmentName);
                String secondaryDepartmentName = resolveDepartmentName(primaryFromDepartment ? toDepartmentName : fromDepartmentName);

                TransferBreakdownGroup group = groupAccumulator.computeIfAbsent(primaryDepartmentName, TransferBreakdownGroup::new);
                group.addEntry(secondaryDepartmentName, quantity, purchaseValue, costValue, retailValue);

                transferBreakdownTotals.add(quantity, purchaseValue, costValue, retailValue);
            }

            transferBreakdownGroups = groupAccumulator.values().stream()
                    .peek(TransferBreakdownGroup::finalizeChildren)
                    .collect(Collectors.toList());
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating breakdown summary", e);
            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(FacesMessage.SEVERITY_ERROR, "Error", "Failed to prepare the breakdown summary."));
        }
    }

    private double extractPositive(BigDecimal value) {
        if (value == null) {
            return 0.0;
        }
        return Math.abs(value.doubleValue());
    }

    private String resolveDepartmentName(String departmentName) {
        if (departmentName == null || departmentName.trim().isEmpty()) {
            return "Unspecified Department";
        }
        return departmentName;
    }

    private String resolveDepartmentName(Department department) {
        if (department == null || department.getName() == null || department.getName().trim().isEmpty()) {
            return "Unspecified Department";
        }
        return department.getName();
    }

    private List<ItemBatch> getItemBatchesByItems(List<Item> items) {
        Map<String, Object> batchParams = new HashMap<>();
        batchParams.put("items", items);

        String batchQuery = "SELECT ib FROM ItemBatch ib WHERE ib.item IN :items";
        return itemBatchFacade.findByJpql(batchQuery, batchParams);
    }

    private List<PharmacyRow> createPharmacyRowsByBillItemsAndItemBatch(List<BillItem> billItems, List<ItemBatch> itemBatches) {
        // For Detail reports, we use BIFD rates instead of ItemBatch rates to avoid inconsistencies
        // ItemBatch is still provided for other data (batch number, expiry, etc.) but rates come from BIFD
        Map<Long, ItemBatch> latestBatchMap = itemBatches.stream()
                .filter(ib -> ib.getItem() != null)
                .collect(Collectors.toMap(ib -> ib.getItem().getId(), Function.identity(),
                        BinaryOperator.maxBy(Comparator.comparing(ItemBatch::getId))));

        return billItems.stream()
                .map(bi -> {
                    ItemBatch latestBatch = latestBatchMap.get(
                            bi.getItem() != null ? bi.getItem().getId() : null
                    );
                    // Create PharmacyRow with ItemBatch for non-rate data only
                    // Rates will be sourced from BillItemFinanceDetails in the UI
                    return new PharmacyRow(bi, latestBatch);
                })
                .collect(Collectors.toList());
    }

    public void generateReportAsSummary(List<BillTypeAtomic> billTypeAtomics) {
        departmentSummaries = new ArrayList<>();

        if (billTypeAtomics == null || billTypeAtomics.isEmpty()) {
            return;
        }

        Map<String, Object> parameters = new HashMap<>();
        StringBuilder sql = new StringBuilder();

        // Select all department information plus aggregate values
        // LEFT JOINs keep bills whose department or finance details are null; a path in SELECT would inner-join and drop them
        sql.append("SELECT ")
                .append("d.name, ")
                .append("fd.name, ")
                .append("td.name, ")
                .append("SUM(bfd.totalPurchaseValue), ")
                .append("SUM(bfd.totalCostValue), ")
                .append("SUM(bfd.totalRetailSaleValue) ")
                .append("FROM Bill b ")
                .append("LEFT JOIN b.department d ")
                .append("LEFT JOIN b.fromDepartment fd ")
                .append("LEFT JOIN b.toDepartment td ")
                .append("LEFT JOIN b.billFinanceDetails bfd ")
                .append("WHERE b.retired = false ")
                .append("AND b.billTypeAtomic IN :btAtomics ")
                .append("AND b.createdAt BETWEEN :fromDate AND :toDate ");

        parameters.put("fromDate", fromDate);
        parameters.put("toDate", toDate);
        parameters.put("btAtomics", billTypeAtomics);

        additionalCommonFilltersForBillEntity(sql, parameters);

        // Group by all three department fields to satisfy MySQL ONLY_FULL_GROUP_BY
        sql.append(" GROUP BY d.name, fd.name, td.name ");
        sql.append(" ORDER BY SUM(bfd.totalRetailSaleValue) DESC");

        try {
            List<Object[]> results = getBillFacade().findAggregates(sql.toString(), parameters, TemporalType.TIMESTAMP);

            // Create a map to group by main department (issued department)
            Map<String, PharmacySummery> departmentMap = new LinkedHashMap<>();
            Map<String, Map<String, List<PharmacySummery>>> departmentDetailsMap = new HashMap<>();

            for (Object[] result : results) {
                String mainDepartment = (String) result[0];        // department.name (main issuing dept)
                String fromDepartment = (String) result[1];        // fromDepartment.name
                String toDepartment = (String) result[2];          // toDepartment.name
                BigDecimal purchaseValue = (BigDecimal) result[3];
                BigDecimal costValue = (BigDecimal) result[4];
                BigDecimal retailValue = (BigDecimal) result[5];

                // Use the appropriate department based on transfer type
                String keyDepartment = "issue".equals(transferType) ? fromDepartment : toDepartment;
                if (keyDepartment == null) {
                    keyDepartment = mainDepartment;
                }
                if (keyDepartment == null) {
                    keyDepartment = "(No department)";
                }

                // Create or update main summary entry
                PharmacySummery mainSummary = departmentMap.get(keyDepartment);
                if (mainSummary == null) {
                    mainSummary = new PharmacySummery();
                    mainSummary.setDepartmentName(keyDepartment);
                    mainSummary.setIssuedDeptName(keyDepartment);
                    mainSummary.setTotalPurchaseValue(BigDecimal.ZERO);
                    mainSummary.setTotalCostValue(BigDecimal.ZERO.setScale(4, BigDecimal.ROUND_HALF_UP));
                    mainSummary.setTotalRetailSaleValue(BigDecimal.ZERO);
                    mainSummary.setSummeriesMap(new LinkedHashMap<>());
                    departmentMap.put(keyDepartment, mainSummary);
                    departmentDetailsMap.put(keyDepartment, new LinkedHashMap<>());
                }

                // Add to main totals
                if (purchaseValue != null) {
                    mainSummary.setTotalPurchaseValue(
                            mainSummary.getTotalPurchaseValue().add(purchaseValue)
                    );
                }
                if (costValue != null) {
                    // Ensure BigDecimal maintains database precision (4 decimal places)
                    BigDecimal scaledCostValue = costValue.setScale(4, BigDecimal.ROUND_HALF_UP);
                    mainSummary.setTotalCostValue(
                            mainSummary.getTotalCostValue().add(scaledCostValue)
                    );
                }
                if (retailValue != null) {
                    mainSummary.setTotalRetailSaleValue(
                            mainSummary.getTotalRetailSaleValue().add(retailValue)
                    );
                }

                // Create detail entry for breakdown
                PharmacySummery detailSummary = new PharmacySummery();
                detailSummary.setDepartmentName(mainDepartment);
                detailSummary.setIssuedDeptName(fromDepartment);
                detailSummary.setReceivedDeptName(toDepartment);
                detailSummary.setTotalPurchaseValue(purchaseValue != null ? purchaseValue : BigDecimal.ZERO);
                detailSummary.setTotalCostValue(costValue != null ? costValue.setScale(4, BigDecimal.ROUND_HALF_UP) : BigDecimal.ZERO.setScale(4, BigDecimal.ROUND_HALF_UP));
                detailSummary.setTotalRetailSaleValue(retailValue != null ? retailValue : BigDecimal.ZERO);

                // Determine category for grouping details
                String category;
                if ("issue".equals(transferType)) {
                    category = toDepartment != null ? "To: " + toDepartment : "Unknown Destination";
                } else {
                    category = fromDepartment != null ? "From: " + fromDepartment : "Unknown Source";
                }

                // Add to details map
                Map<String, List<PharmacySummery>> categoryMap = departmentDetailsMap.get(keyDepartment);
                List<PharmacySummery> categoryList = categoryMap.get(category);
                if (categoryList == null) {
                    categoryList = new ArrayList<>();
                    categoryMap.put(category, categoryList);
                }
                categoryList.add(detailSummary);
            }

            // Set the summeries map for each main summary
            for (Map.Entry<String, PharmacySummery> entry : departmentMap.entrySet()) {
                String dept = entry.getKey();
                PharmacySummery summary = entry.getValue();
                summary.setSummeriesMap(departmentDetailsMap.get(dept));
            }

            // Convert to list and add totals row
            departmentSummaries = new ArrayList<>(departmentMap.values());

            // Calculate and add total row
            if (!departmentSummaries.isEmpty()) {
                PharmacySummery totalRow = new PharmacySummery();
                totalRow.setDepartmentName("Total");
                totalRow.setIssuedDeptName("Total");

                BigDecimal totalPurchase = BigDecimal.ZERO;
                BigDecimal totalCost = BigDecimal.ZERO.setScale(4, BigDecimal.ROUND_HALF_UP);
                BigDecimal totalRetail = BigDecimal.ZERO;

                for (PharmacySummery summary : departmentSummaries) {
                    if (summary.getTotalPurchaseValue() != null) {
                        totalPurchase = totalPurchase.add(summary.getTotalPurchaseValue());
                    }
                    if (summary.getTotalCostValue() != null) {
                        totalCost = totalCost.add(summary.getTotalCostValue());
                    }
                    if (summary.getTotalRetailSaleValue() != null) {
                        totalRetail = totalRetail.add(summary.getTotalRetailSaleValue());
                    }
                }

                totalRow.setTotalPurchaseValue(totalPurchase);
                totalRow.setTotalCostValue(totalCost.setScale(4, BigDecimal.ROUND_HALF_UP));
                totalRow.setTotalRetailSaleValue(totalRetail);
                totalRow.setSummeriesMap(new HashMap<>()); // Empty map for total row

                departmentSummaries.add(totalRow);
            }

            // Calculate GIT amounts
            calculateGoodInTransitAmounts(billTypeAtomics);

            // Update totals for GIT amounts after GIT calculation
            if (!departmentSummaries.isEmpty()) {
                double totalGitAmount = 0.0;
                for (PharmacySummery summary : departmentSummaries) {
                    if (!"Total".equals(summary.getDepartmentName()) && !"Grand Total".equals(summary.getDepartmentName())) {
                        totalGitAmount += summary.getGoodInTransistAmount();
                    }
                }

                // Set GIT total for Total row
                for (PharmacySummery summary : departmentSummaries) {
                    if ("Total".equals(summary.getDepartmentName())) {
                        summary.setGoodInTransistAmount(totalGitAmount);
                        Logger.getLogger(PharmacyController.class.getName()).log(Level.INFO,
                                "Set Total GIT amount: " + totalGitAmount);
                        break;
                    }
                }
            }

        } catch (Exception e) {
            e.printStackTrace();
            JsfUtil.addErrorMessage("Error generating summary report: " + e.getMessage());
        }
    }

    /**
     * Calculates Good In Transit (GIT) amounts based on BillItem-level data
     * using a two-query approach.
     *
     * <p>
     * This method determines the value of items that have been issued but not
     * yet fully received by calculating the difference between issued and
     * received quantities, then multiplying by the lineNetRate from
     * BillItemFinanceDetails.</p>
     *
     * <p>
     * <b>Implementation Approach:</b></p>
     * <p>
     * Uses a two-query approach to work within JPQL limitations (JPQL does not
     * support LEFT JOIN with subqueries):</p>
     * <ol>
     * <li><b>Query 1:</b> Retrieves all received quantities grouped by the
     * original issue item ID (referanceBillItem.id)</li>
     * <li><b>Query 2:</b> Retrieves all issue items with their quantities and
     * rates</li>
     * <li><b>In-Memory Calculation:</b> Combines the results using a HashMap
     * lookup to calculate GIT per department</li>
     * </ol>
     *
     * <p>
     * <b>Calculation Logic:</b></p>
     * <ul>
     * <li>For each issue BillItem, calculate: (issued_qty - received_qty) *
     * lineNetRate</li>
     * <li>Only includes items where (issued_qty - received_qty) > 0.001</li>
     * <li>Received quantities are looked up from a Map populated by the first
     * query</li>
     * <li>Aggregates by department name for summary reporting</li>
     * </ul>
     *
     * <p>
     * <b>Key Relationships:</b></p>
     * <ul>
     * <li>Issue items have billTypeAtomic = PHARMACY_ISSUE</li>
     * <li>Receive items have billTypeAtomic = PHARMACY_RECEIVE</li>
     * <li>Receive items link to issue items via referanceBillItem.id</li>
     * </ul>
     *
     * <p>
     * <b>Data Validation:</b></p>
     * <ul>
     * <li>Filters out retired bills and items in both queries</li>
     * <li>Checks for non-null pharmaceuticalBillItem, billItemFinanceDetails,
     * and lineNetRate</li>
     * <li>Uses 0.001 tolerance for floating-point quantity comparisons</li>
     * <li>Handles null department names with "Unspecified Department"</li>
     * <li>Applies date filter: receive query uses createdAt <= toDate, issue
     * query uses BETWEEN fromDate AND toDate</li> <li>Applies common filters
     * (fromInstitution, fromDepartment, toInstitution, toDepartment, etc.) to
     * both queries</li>
     * </ul>
     *
     * @param billTypeAtomics List of bill type atomics to include in the
     * calculation (typically contains PHARMACY_ISSUE)
     */
    private void calculateGoodInTransitAmounts(List<BillTypeAtomic> billTypeAtomics) {
        // Filter to only include positive issue types for GIT calculation
        // Returns and cancellations have negative quantities and should not be considered "in transit"
        List<BillTypeAtomic> gitBillTypeAtomics = new ArrayList<>();
        for (BillTypeAtomic atomic : billTypeAtomics) {
            if (atomic == BillTypeAtomic.PHARMACY_ISSUE) {
                gitBillTypeAtomics.add(atomic);
            }
        }

        Logger.getLogger(PharmacyController.class.getName()).log(Level.INFO,
                "Starting GIT calculation for filtered billTypeAtomics: " + gitBillTypeAtomics
                + " (original: " + billTypeAtomics + ")"
                + ", fromDate: " + fromDate + ", toDate: " + toDate
                + ", filters: fromDept=" + fromDepartment + ", toDept=" + toDepartment);

        if (gitBillTypeAtomics.isEmpty()) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.INFO,
                    "No positive issue types found for GIT calculation");
            return;
        }

        // Create a map for quick lookup using department name
        Map<String, PharmacySummery> departmentMap = new HashMap<>();
        for (PharmacySummery summary : departmentSummaries) {
            if (!"Total".equals(summary.getDepartmentName())) {
                String key = summary.getDepartmentName();
                departmentMap.put(key, summary);
            }
        }

        try {
            // Step 1: Get received quantities per issue item ID
            // This query gets all received quantities grouped by the original issue item
            Map<Long, Double> receivedQuantitiesMap = new HashMap<>();

            StringBuilder receiveSql = new StringBuilder();
            receiveSql.append("SELECT receiveBi.referanceBillItem.id, SUM(receiveBi.pharmaceuticalBillItem.qty) ")
                    .append("FROM BillItem receiveBi ")
                    .append("WHERE receiveBi.bill.billTypeAtomic = :receiveType ")
                    .append("AND receiveBi.bill.retired = false ")
                    .append("AND receiveBi.retired = false ")
                    .append("AND receiveBi.referanceBillItem IS NOT NULL ")
                    .append("AND receiveBi.pharmaceuticalBillItem IS NOT NULL ")
                    .append("AND receiveBi.bill.createdAt <= :toDate ");

            Map<String, Object> receiveParameters = new HashMap<>();
            receiveParameters.put("receiveType", BillTypeAtomic.PHARMACY_RECEIVE);
            receiveParameters.put("toDate", toDate);

            // Apply additional filters for receive bills using 'receiveBi.bill' alias
            if (fromInstitution != null) {
                receiveSql.append("AND receiveBi.bill.fromInstitution = :fIns ");
                receiveParameters.put("fIns", fromInstitution);
            }
            if (fromSite != null) {
                receiveSql.append("AND receiveBi.bill.fromDepartment.site = :fSite ");
                receiveParameters.put("fSite", fromSite);
            }
            if (fromDepartment != null) {
                receiveSql.append("AND receiveBi.bill.fromDepartment = :fDept ");
                receiveParameters.put("fDept", fromDepartment);
            }
            if (toInstitution != null) {
                receiveSql.append("AND receiveBi.bill.toInstitution = :tIns ");
                receiveParameters.put("tIns", toInstitution);
            }
            if (toSite != null) {
                receiveSql.append("AND receiveBi.bill.toDepartment.site = :tSite ");
                receiveParameters.put("tSite", toSite);
            }
            if (toDepartment != null) {
                receiveSql.append("AND receiveBi.bill.toDepartment = :tDept ");
                receiveParameters.put("tDept", toDepartment);
            }

            receiveSql.append("GROUP BY receiveBi.referanceBillItem.id");

            List<Object[]> receiveResults = getBillItemFacade().findObjectsArrayByJpql(
                    receiveSql.toString(), receiveParameters, TemporalType.TIMESTAMP);

            Logger.getLogger(PharmacyController.class.getName()).log(Level.INFO,
                    "Receive query returned " + receiveResults.size() + " results");

            // Populate the map with received quantities
            for (Object[] result : receiveResults) {
                Long issueItemId = (Long) result[0];

                // Safe casting for receivedQty - handle BigDecimal from SUM() function
                Object receivedQtyObj = result[1];
                Double receivedQty = null;
                if (receivedQtyObj instanceof BigDecimal) {
                    receivedQty = ((BigDecimal) receivedQtyObj).doubleValue();
                } else if (receivedQtyObj instanceof Double) {
                    receivedQty = (Double) receivedQtyObj;
                } else if (receivedQtyObj instanceof Number) {
                    receivedQty = ((Number) receivedQtyObj).doubleValue();
                }

                if (issueItemId != null && receivedQty != null) {
                    receivedQuantitiesMap.put(issueItemId, receivedQty);
                }
            }

            // Step 2: Get issue items and calculate GIT using the received quantities map
            StringBuilder issueSql = new StringBuilder();
            issueSql.append("SELECT issueBi.id, issueBi.bill.department.name, ")
                    .append("issueBi.pharmaceuticalBillItem.qty, issueBi.billItemFinanceDetails.lineNetRate ")
                    .append("FROM BillItem issueBi ")
                    .append("WHERE issueBi.retired = false ")
                    .append("AND issueBi.bill.retired = false ")
                    .append("AND issueBi.bill.billTypeAtomic IN :btAtomics ")
                    .append("AND issueBi.bill.createdAt BETWEEN :fromDate AND :toDate ")
                    .append("AND issueBi.billItemFinanceDetails IS NOT NULL ")
                    .append("AND issueBi.billItemFinanceDetails.lineNetRate IS NOT NULL ")
                    .append("AND issueBi.pharmaceuticalBillItem IS NOT NULL ");

            Map<String, Object> issueParameters = new HashMap<>();
            issueParameters.put("fromDate", fromDate);
            issueParameters.put("toDate", toDate);
            issueParameters.put("btAtomics", gitBillTypeAtomics);

            // Apply additional filters for issue bills using 'issueBi.bill' alias
            if (fromInstitution != null) {
                issueSql.append("AND issueBi.bill.fromInstitution = :fIns ");
                issueParameters.put("fIns", fromInstitution);
            }
            if (fromSite != null) {
                issueSql.append("AND issueBi.bill.fromDepartment.site = :fSite ");
                issueParameters.put("fSite", fromSite);
            }
            if (fromDepartment != null) {
                issueSql.append("AND issueBi.bill.fromDepartment = :fDept ");
                issueParameters.put("fDept", fromDepartment);
            }
            if (toInstitution != null) {
                issueSql.append("AND issueBi.bill.toInstitution = :tIns ");
                issueParameters.put("tIns", toInstitution);
            }
            if (toSite != null) {
                issueSql.append("AND issueBi.bill.toDepartment.site = :tSite ");
                issueParameters.put("tSite", toSite);
            }
            if (toDepartment != null) {
                issueSql.append("AND issueBi.bill.toDepartment = :tDept ");
                issueParameters.put("tDept", toDepartment);
            }

            List<Object[]> issueResults = getBillItemFacade().findObjectsArrayByJpql(
                    issueSql.toString(), issueParameters, TemporalType.TIMESTAMP);

            Logger.getLogger(PharmacyController.class.getName()).log(Level.INFO,
                    "Issue query returned " + issueResults.size() + " results");

            // Step 3: Calculate GIT amounts by department
            Map<String, Double> departmentGitMap = new HashMap<>();

            for (Object[] result : issueResults) {
                Long issueItemId = (Long) result[0];
                String departmentName = (String) result[1];

                // Safe casting for issuedQty - handle BigDecimal from database
                Object issuedQtyObj = result[2];
                Double issuedQty = null;
                if (issuedQtyObj instanceof BigDecimal) {
                    issuedQty = ((BigDecimal) issuedQtyObj).doubleValue();
                } else if (issuedQtyObj instanceof Double) {
                    issuedQty = (Double) issuedQtyObj;
                } else if (issuedQtyObj instanceof Number) {
                    issuedQty = ((Number) issuedQtyObj).doubleValue();
                }

                // Safe casting for lineNetRate - handle BigDecimal from database
                Object lineNetRateObj = result[3];
                Double lineNetRate = null;
                if (lineNetRateObj instanceof BigDecimal) {
                    lineNetRate = ((BigDecimal) lineNetRateObj).doubleValue();
                } else if (lineNetRateObj instanceof Double) {
                    lineNetRate = (Double) lineNetRateObj;
                } else if (lineNetRateObj instanceof Number) {
                    lineNetRate = ((Number) lineNetRateObj).doubleValue();
                }

                // Handle null department names
                if (departmentName == null || departmentName.trim().isEmpty()) {
                    departmentName = "Unspecified Department";
                }

                // Skip if essential data is missing
                if (issuedQty == null || lineNetRate == null) {
                    continue;
                }

                // Get received quantity for this issue item (default to 0 if not received)
                Double receivedQty = receivedQuantitiesMap.getOrDefault(issueItemId, 0.0);

                // Calculate quantity in transit using absolute values
                // Issue quantities are negative (stock goes out), receive quantities are positive (stock comes in)
                double issuedQtyAbs = Math.abs(issuedQty);
                double receivedQtyAbs = Math.abs(receivedQty);
                double qtyInTransit = issuedQtyAbs - receivedQtyAbs;

                Logger.getLogger(PharmacyController.class.getName()).log(Level.INFO,
                        "Processing issue item ID=" + issueItemId + ", dept=" + departmentName
                        + ", issued=" + issuedQty + " (abs=" + issuedQtyAbs + ")"
                        + ", received=" + receivedQty + " (abs=" + receivedQtyAbs + ")"
                        + ", inTransit=" + qtyInTransit + ", rate=" + lineNetRate);

                // Only include if quantity in transit is positive (with tolerance for floating point)
                if (qtyInTransit > 0.001) {
                    double gitAmount = qtyInTransit * lineNetRate;
                    departmentGitMap.merge(departmentName, gitAmount, Double::sum);

                    Logger.getLogger(PharmacyController.class.getName()).log(Level.INFO,
                            "Added GIT amount: " + gitAmount + " for dept: " + departmentName);
                }
            }

            // Step 4: Update department summaries with calculated GIT amounts
            Logger.getLogger(PharmacyController.class.getName()).log(Level.INFO,
                    "GIT calculation results - departmentGitMap: " + departmentGitMap);

            for (Map.Entry<String, Double> entry : departmentGitMap.entrySet()) {
                String departmentName = entry.getKey();
                double gitAmount = entry.getValue();

                PharmacySummery summary = departmentMap.get(departmentName);
                if (summary != null) {
                    summary.setGoodInTransistAmount(gitAmount);
                    Logger.getLogger(PharmacyController.class.getName()).log(Level.INFO,
                            "Set GIT amount for department '" + departmentName + "': " + gitAmount);
                }
            }

        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE,
                    "Error calculating GIT amounts at BillItem level", e);
        }
    }

    private List<PharmacySummery> summaries;

    public void generateReportAsSummaryWithGiT(BillType billType, Map<String, PharmacySummery> departmentMap) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT b.toDepartment.name,")
                .append("SUM(CASE WHEN b.forwardReferenceBill IS NULL AND SIZE(b.forwardReferenceBills) = 0 THEN b.netTotal ELSE 0 END) ")
                .append("FROM Bill b ")
                .append("WHERE b.retired = false ")
                .append("AND b.billType = :billType ")
                .append("AND b.createdAt BETWEEN :fromDate AND :toDate ");

        Map<String, Object> parameters = new HashMap<>();
        parameters.put("billType", billType);
        parameters.put("fromDate", getFromDate());
        parameters.put("toDate", getToDate());

        additionalCommonFilltersForBillEntity(sql, parameters);

        sql.append(" GROUP BY b.toDepartment.name ");

        try {
            List<Object[]> results = getBillFacade().findObjectsArrayByJpql(sql.toString(), parameters, TemporalType.TIMESTAMP);

            summaries = new ArrayList<>();

            double goodInTransitTotal = 0.0;
            for (Object[] result : results) {
                String toDepartmentName = (String) result[0];
                double goodInTransit = (double) result[1];
                goodInTransitTotal += goodInTransit;

                if (departmentMap.containsKey(toDepartmentName)) {
                    PharmacySummery existingSummary = departmentMap.get(toDepartmentName);
                    existingSummary.setGoodInTransistAmount(goodInTransit);
                    summaries.add(existingSummary);
                }
            }

            PharmacySummery lastRow = departmentSummaries.get(departmentSummaries.size() - 1);
            if ("Total".equals(lastRow.getDepartmentName())) {
                lastRow.setGoodInTransistAmount(goodInTransitTotal);
            }
            summaries.add(new PharmacySummery("Total", lastRow.getNetTotal(), lastRow.getGoodInTransistAmount()));

        } catch (Exception e) {
            JsfUtil.addErrorMessage(e, "Something Went Wrong!");
        }
    }

    public void createBeforeStockTakingReport() {
        try {
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT new com.divudi.core.data.dto.BeforeStockTakingDTO(");
            sql.append("s.id, ");
            sql.append("i.code, ");
            sql.append("i.name, ");
            sql.append("COALESCE(s.stockLocator, ''), ");
            sql.append("ib.batchNo, ");
            sql.append("ib.dateOfExpire, ");
            sql.append("s.stock, ");
            sql.append("ib.purcahseRate, ");
            sql.append("ib.retailsaleRate, ");
            sql.append("COALESCE(c.name, ''), ");
            sql.append("c.id, ");
            sql.append("d.id, ");
            sql.append("COALESCE(d.name, '')) ");
            sql.append("FROM Stock s ");
            sql.append("JOIN s.itemBatch ib ");
            sql.append("JOIN ib.item i ");
            sql.append("LEFT JOIN i.category c ");
            sql.append("LEFT JOIN s.department d ");
            sql.append("WHERE s.retired = false ");
            sql.append("AND s.stock IS NOT NULL ");

            Map<String, Object> parameters = new HashMap<>();

            // Apply stock quantity filter
            if (transferType != null && Double.isFinite(qty)) {
                switch (transferType) {
                    case "equal":
                        sql.append(" AND s.stock = :stockQty ");
                        break;
                    case "notEqual":
                        sql.append(" AND s.stock <> :stockQty ");
                        break;
                    case "gThan":
                        sql.append(" AND s.stock > :stockQty ");
                        break;
                    case "lThan":
                        sql.append(" AND s.stock < :stockQty ");
                        break;
                    case "gThanOrEqual":
                        sql.append(" AND s.stock >= :stockQty ");
                        break;
                    case "lThanOrEqual":
                        sql.append(" AND s.stock <= :stockQty ");
                        break;
                }
                parameters.put("stockQty", qty);
            }

            // Apply department filter
            if (dept != null) {
                sql.append(" AND s.department = :department ");
                parameters.put("department", dept);
            }

            // Apply category filter
            if (category != null) {
                sql.append(" AND i.category = :category ");
                parameters.put("category", category);
            }

            // Order by item name for consistent results
            sql.append(" ORDER BY i.name, ib.batchNo ");

            // Execute query with DTO projection
            List<BeforeStockTakingDTO> stockDtos
                    = stockFacade.findBeforeStockTakingReport(sql.toString(), parameters);

            // Convert DTOs to Stock objects for backward compatibility
            // Or modify frontend to use DTOs directly
            stockList = convertDtosToStocks(stockDtos);

        } catch (Exception e) {
            JsfUtil.addErrorMessage(e, "Error generating before stock taking report");
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, null, e);
        }
    }

    private List<Stock> convertDtosToStocks(List<BeforeStockTakingDTO> dtos) {
        List<Stock> stocks = new ArrayList<>();
        if (dtos == null) {
            return stocks;
        }
        for (BeforeStockTakingDTO dto : dtos) {
            Stock stock = new Stock();
            stock.setId(dto.getId());
            stock.setStockLocator(dto.getStockLocator());
            stock.setStock(dto.getSystemStock());

            // Create minimal ItemBatch with necessary data
            ItemBatch itemBatch = new ItemBatch();
            itemBatch.setBatchNo(dto.getBatchCode());
            itemBatch.setDateOfExpire(dto.getExpiryDate());
            itemBatch.setPurcahseRate(dto.getPurchaseRate());
            itemBatch.setRetailsaleRate(dto.getRetailRate());

            // Create minimal Item with necessary data
            Item item = new Item();
            item.setCode(dto.getItemCode());
            item.setName(dto.getItemName());

            // Set category if needed
            if (dto.getCategoryId() != null) {
                Category category = new Category();
                category.setId(dto.getCategoryId());
                category.setName(dto.getCategoryName());
                item.setCategory(category);
            }

            itemBatch.setItem(item);
            stock.setItemBatch(itemBatch);

            // Set department if needed
            if (dto.getDepartmentId() != null) {
                Department department = new Department();
                department.setId(dto.getDepartmentId());
                department.setName(dto.getDepartmentName());
                stock.setDepartment(department);
            }

            stocks.add(stock);
        }

        return stocks;
    }

    public void deleteSelectedPharmaceuticalLight() {
        if (selectedLights == null || selectedLights.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing selected");
            return;
        }
        List<Item> itemsToUpdate = new ArrayList<>();
        for (PharmaceuticalItemLight l : selectedLights) {
            if (l.getId() == null) {
                continue;
            }
            Item i = itemFacade.find(l.getId());
            if (i == null) {
                continue;
            }
            i.setRetired(true);
            i.setRetirer(sessionController.getLoggedUser());
            i.setRetiredAt(new Date());
            itemsToUpdate.add(i);
        }
        itemFacade.batchEdit(itemsToUpdate);
        fillPharmaceuticalLights();
    }

    public void fillPharmaceuticalLights() {
//        String jpql = "select new com.divudi.bean.pharmacy.PharmaceuticalItemLight(p.id, p.name, p.clazz) "
//                + " from PharmaceuticalItem p "
//                + " where p.retired != true "
//                + " order by p.name";
        String jpql = "select new com.divudi.bean.pharmacy.PharmaceuticalItemLight(p.id, p.name, p.clazz) "
                + " from PharmaceuticalItem p ";
//        Map m = new HashMap();
//        m.put("ret", Boolean.TRUE);
//        allLights = (List<PharmaceuticalItemLight>) itemFacade.findLightsByJpql(jpql, m);
//        Map m = new HashMap();
//        m.put("ret", Boolean.TRUE);
//        allLights = (List<PharmaceuticalItemLight>) itemFacade.findLightsByJpql(jpql, m);
        allLights = (List<PharmaceuticalItemLight>) itemFacade.findLightsByJpql(jpql);

    }

    public void makeNull() {
        departmentSale = null;
//        departmentStocks = null;
        pos = null;
        grns = null;
        pendingGrns = null;
        institutionSales = null;
        salesByBillType = null;
        wholeSaleByBillType = null;
        departmentWiseSaleGroups = null;
        transferIssuesByDepartment = null;
        transferReceivesByDepartment = null;
        disposeIssuesByDepartment = null;
        institutionStocks = null;
        institutionTransferIssue = null;
        directPurchase = null;

    }

    public List<Stock> completeAllStocks(String qry) {
        List<Stock> items;
        String sql;
        Map m = new HashMap();
        m.put("d", getSessionController().getLoggedUser().getDepartment());
        double d = 0.0;
        m.put("n", "%" + qry.toUpperCase() + "%");
        sql = "select i from Stock i where i.department=:d and "
                + " ((i.itemBatch.item.name) like :n  or "
                + " (i.itemBatch.item.code) like :n  or  "
                + " (i.itemBatch.item.barcode) like :n ) "
                + " order by i.stock desc";
        items = getStockFacade().findByJpql(sql, m, 30);

        return items;
    }

    public List<Item> completeAllStockItems(String qry) {
        List<Item> items;
        String sql;
        Map m = new HashMap();
        m.put("d", getSessionController().getLoggedUser().getDepartment());
        double d = 0.0;
        m.put("n", "%" + qry.toUpperCase() + "%");
        sql = "select distinct(i.itemBatch.item) from Stock i where i.department=:d and "
                + " ((i.itemBatch.item.name) like :n  or "
                + " (i.itemBatch.item.code) like :n  or  "
                + " (i.itemBatch.item.barcode) like :n ) "
                + " and i.stock>0 ";
        if (getCategory() != null) {
            sql += " and i.itemBatch.item.category=:cat ";
            m.put("cat", getCategory());
        }
        sql += " order by i.itemBatch.item.name ";
        items = getItemFacade().findByJpql(sql, m);
        return items;
    }

    public List<Stock> completeStaffStocks(String qry) {
        List<Stock> items;
        String sql;
        Map m = new HashMap();
        double d = 0.0;
        m.put("s", d);
        m.put("n", "%" + qry.toUpperCase() + "%");
        sql = "select i from Stock i where i.stock >:s and "
                + "((i.staff.code) like :n or "
                + "(i.staff.person.name) like :n or "
                + "(i.itemBatch.item.name) like :n ) "
                + "order by i.itemBatch.item.name, i.itemBatch.dateOfExpire";
        items = getStockFacade().findByJpql(sql, m, 20);

        return items;
    }

    public List<Department> getInstitutionDepatrments(Institution ins) {
        List<Department> d;
        HashMap hm = new HashMap();
        String sql = "Select d From Department d where d.retired=false and d.institution=:ins";
        hm.put("ins", ins);
        d = getDepartmentFacade().findByJpql(sql, hm);

        return d;
    }

    public void createAllItemTransactionSummery() {
        Date startTime = new Date();

        hasInward = false;
        hasIssue = false;
        hasPurchase = false;
        hasTransferIn = false;
        hasSale = false;
        hasTransferOut = false;
        hasWholesale = false;
        String s;
        s = "select a "
                + " from BillItem bi join bi.item a "
                + " where type(a)=:t "
                + " and bi.bill.billType in :bts "
                + " and bi.bill.createdAt between :fd and :td "
                + " and bi.bill.department =:dep "
                + " group by a "
                + " order by a.name";
        BillType[] abts = new BillType[]{BillType.PharmacySale, BillType.PharmacyTransferReceive, BillType.PharmacyPurchaseBill, BillType.PharmacyGrnBill, BillType.PharmacyBhtPre, BillType.PharmacyTransferIssue, BillType.PharmacyIssue, BillType.PharmacyWholeSale};

        Map p = new HashMap();
        p
                .put("t", Amp.class
                );
        p.put("fd", fromDate);
        p.put("td", toDate);
        p.put("dep", department);
        p.put("bts", Arrays.asList(abts));

        List<Amp> allAmps = ampFacade.findByJpql(s, p);

        Map<Long, ItemTransactionSummeryRow> m = new HashMap();

        for (Amp a : allAmps) {
            ItemTransactionSummeryRow r = new ItemTransactionSummeryRow();
            r.setItem(a);
            m.put(a.getId(), r);
        }

        BillType[] bts = new BillType[]{BillType.PharmacySale};
        BillType[] rbts = new BillType[]{BillType.PharmacyPre};
        List<ItemQuantityAndValues> rs = findPharmacyTrnasactionQuantityAndValues(fromDate,
                toDate, null, department, null, bts, rbts);

        for (ItemQuantityAndValues v : rs) {
            if (v.getItem() == null || v.getItem().getId() == null) {
                continue;
            }
            ItemTransactionSummeryRow r = m.get(v.getItem().getId());
            if (r != null) {
                if (Math.abs(v.getQuantity()) > 0.0) {
                    hasSale = true;
                }

                r.setRetailSaleQty(Math.abs(v.getQuantity()));
                r.setRetailSaleVal(Math.abs(v.getValue()));
            }
        }

        bts = new BillType[]{BillType.PharmacyWholeSale};
        rbts = new BillType[]{BillType.PharmacyWholesalePre};
        rs = findPharmacyTrnasactionQuantityAndValues(fromDate,
                toDate, null, department, null, bts, rbts);
        for (ItemQuantityAndValues v : rs) {
            if (v.getItem() == null || v.getItem().getId() == null) {
                continue;
            }
            ItemTransactionSummeryRow r = m.get(v.getItem().getId());
            if (r != null) {
                if (Math.abs(v.getQuantity()) > 0.0) {
                    hasWholesale = true;
                }
                r.setWholeSaleQty(Math.abs(v.getQuantity()));
                r.setWholeSaleVal(Math.abs(v.getValue()));
            }
        }

        bts = new BillType[]{BillType.PharmacyIssue};
        rs = findPharmacyTrnasactionQuantityAndValues(fromDate,
                toDate, null, department, null, bts, rbts);
        for (ItemQuantityAndValues v : rs) {
            if (v.getItem() == null || v.getItem().getId() == null) {
                continue;
            }
            ItemTransactionSummeryRow r = m.get(v.getItem().getId());
            if (r != null) {
                r.setIssueQty(Math.abs(v.getQuantity()));
                if (Math.abs(v.getQuantity()) > 0.0) {
                    hasIssue = true;
                }
                r.setIssueVal(Math.abs(v.getValue()));
            }
        }

        bts = new BillType[]{BillType.PharmacyTransferIssue};
        rs = findPharmacyTrnasactionQuantityAndValues(fromDate,
                toDate, null, department, null, bts, rbts);
        for (ItemQuantityAndValues v : rs) {
            if (v.getItem() == null || v.getItem().getId() == null) {
                continue;
            }
            ItemTransactionSummeryRow r = m.get(v.getItem().getId());
            if (r != null) {
                if (Math.abs(v.getQuantity()) > 0.0) {
                    hasTransferOut = true;
                }
                r.setTransferOutQty(Math.abs(v.getQuantity()));
                r.setTransferOutVal(Math.abs(v.getValue()));
            }
        }

        bts = new BillType[]{BillType.PharmacyBhtPre};
        rs = findPharmacyTrnasactionQuantityAndValues(fromDate,
                toDate, null, department, null, bts, rbts);
        for (ItemQuantityAndValues v : rs) {
            if (v.getItem() == null || v.getItem().getId() == null) {
                continue;
            }
            ItemTransactionSummeryRow r = m.get(v.getItem().getId());
            if (r != null) {
                if (Math.abs(v.getQuantity()) > 0.0) {
                    hasInward = true;
                }
                r.setBhtSaleQty(Math.abs(v.getQuantity()));
                r.setBhtSaleVal(Math.abs(v.getValue()));
            }
        }

        bts = new BillType[]{BillType.PharmacyPurchaseBill, BillType.PharmacyGrnBill};
        rs = findPharmacyTrnasactionQuantityAndValues(fromDate,
                toDate, null, department, null, bts, null);
        for (ItemQuantityAndValues v : rs) {
            if (v.getItem() == null || v.getItem().getId() == null) {
                continue;
            }
            ItemTransactionSummeryRow r = m.get(v.getItem().getId());
            if (r != null) {
                if (Math.abs(v.getQuantity()) > 0.0) {
                    hasPurchase = true;
                }
                r.setPurchaseQty(Math.abs(v.getQuantity()));
                r.setPurchaseVal(Math.abs(v.getValue()));
            }
        }

        bts = new BillType[]{BillType.PharmacyTransferReceive};
        rs = findPharmacyTrnasactionQuantityAndValues(fromDate,
                toDate, null, department, null, bts, rbts);
        for (ItemQuantityAndValues v : rs) {
            if (v.getItem() == null || v.getItem().getId() == null) {
                continue;
            }
            ItemTransactionSummeryRow r = m.get(v.getItem().getId());
            if (r != null) {
                if (Math.abs(v.getQuantity()) > 0.0) {
                    hasTransferIn = true;
                }
                r.setTransferInQty(Math.abs(v.getQuantity()));
                r.setTransferInVal(Math.abs(v.getValue()));
            }
        }

//        //System.out.println("m = " + m);
        itemTransactionSummeryRows = new ArrayList<>(m.values());

        for (ItemTransactionSummeryRow r : itemTransactionSummeryRows) {
            if (r.getBhtSaleQty() == 0.0 && r.getIssueQty() == 0.0 && r.getPurchaseQty() == 0.0 && r.getRetailSaleQty() == 0.0
                    && r.getWholeSaleQty() == 0.0 && r.getTransferOutQty() == 0.0 && r.getTransferInQty() == 0.0) {
                itemTransactionSummeryRows.remove(r);
            }
        }

        Collections.sort(itemTransactionSummeryRows);

    }

    public List<ItemQuantityAndValues> findPharmacyTrnasactionQuantityAndValues(Date fromDate,
            Date toDate,
            Institution ins,
            Department department,
            Item item,
            BillType[] billTypes,
            BillType[] referenceBillTypes) {

//        if (false) {
//            BillItem bi = new BillItem();
//            bi.getNetValue();
//            bi.getPharmaceuticalBillItem().getQty();
//        }
        String sql;
        Map m = new HashMap();
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        sql = "select new com.divudi.core.data.dataStructure.ItemQuantityAndValues(i.item, "
                + "sum(i.pharmaceuticalBillItem.qty), "
                + "sum(i.netValue)) "
                + " from BillItem i "
                + " where i.bill.createdAt between :frm and :to  ";
        if (department != null) {
            m.put("dep", department);
            sql += " and i.bill.department=:dep";
        }
        if (item != null) {
            m.put("item", item);
            sql += " and i.item=:item ";
        }

        if (billTypes != null) {
            List<BillType> bts = Arrays.asList(billTypes);
            m.put("bts", bts);
            sql += " and i.bill.billType in :bts ";
        }

        if (referenceBillTypes != null) {
            List<BillType> rbts = Arrays.asList(referenceBillTypes);
            m.put("rbts", rbts);
            sql += " and i.bill.referenceBill.billType in :rbts ";
        }

        if (ins != null) {
            m.put("ins", ins);
            sql += " and (i.bill.institution=:ins or i.bill.department.institution=:ins) ";
        }
        sql += " group by i.item";
        sql += " order by i.item.name";
//        //System.out.println("m = " + m);
//        //System.out.println("sql = " + sql);
        List<ItemQuantityAndValues> lst = getBillItemFacade().findItemQuantityAndValuesList(sql, m, TemporalType.DATE);
        return lst;

    }

    public void averageByDatePercentage() {
        Calendar frm = Calendar.getInstance();
        frm.setTime(fromDate);
        Calendar to = Calendar.getInstance();
        to.setTime(toDate);

        long lValue = to.getTimeInMillis() - frm.getTimeInMillis();
        double dayCount = 0;
        if (lValue != 0) {
            dayCount = (double) lValue / (1000 * 60 * 60 * 24);
        }

        //System.err.println("Day Count " + dayCount);
        createStockAverageByPer(dayCount);

    }

    public void createStockAverageByPer(double dayCount) {

        stockAverages = new ArrayList<>();
        List<Item> items = getItemController().getDealorItem();
        List<Institution> insList = getCompany();
        for (Item i : items) {
            double itemStockTotal = 0;
            double itemAverageTotal = 0;
            StockAverage stockAverage = new StockAverage();
            stockAverage.setItem(i);
            stockAverage.setInstitutionStocks(new ArrayList<InstitutionStock>());

            for (Institution ins : insList) {
                double insStockTotal = 0;
                double insAverageTotal = 0;
                double insStock = 0.0;
                InstitutionStock newTable = new InstitutionStock();
                newTable.setInstitution(ins);
                newTable.setDepatmentStocks(new ArrayList<DepartmentStock>());
                List<Object[]> objs = calDepartmentStock(ins, i);
                double calPerStock = 0.0;
                for (Object[] obj : objs) {
//                    //System.err.println("Inside ");
                    DepartmentStock r = new DepartmentStock();
                    r.setDepartment((Department) obj[0]);

                    // Safe casting for stock - handle BigDecimal from SUM() function
                    double stockValue = 0.0;
                    if (obj[1] instanceof BigDecimal) {
                        stockValue = ((BigDecimal) obj[1]).doubleValue();
                    } else if (obj[1] instanceof Number) {
                        stockValue = ((Number) obj[1]).doubleValue();
                    }
                    r.setStock(stockValue);

                    double qty = calDepartmentSaleQtyByPer(r.getDepartment(), i);
                    qty = 0 - qty;
                    if (qty != 0 && dayCount != 0) {
                        double avg = qty / dayCount;
                        calPerStock = (avg * persentage) / 100;
                        insStock = r.getStock();
                        r.setAverage(avg);
                    }

//                    //////System.out.println("calPerStock = " + calPerStock);
//                    //////System.out.println("insStockTotal = " + insStockTotal);
//                    //////System.out.println("insAverageTotal = " + insAverageTotal);
                    if ((insStock < calPerStock) && r.getStock() != 0) {
                        //////System.out.println("*insStock = " + insStock);
                        //////System.out.println("*calPerStock = " + calPerStock);
                        insStockTotal += r.getStock();
                        insAverageTotal += r.getAverage();
                        newTable.getDepatmentStocks().add(r);
                    }

                }

//                //////System.out.println("calPerStock = " + calPerStock);
//                //////System.out.println("insStockTotal = " + insStockTotal);
//                //////System.out.println("insAverageTotal = " + insAverageTotal);
                newTable.setInstitutionTotal(insStockTotal);
                newTable.setInstitutionAverage(insAverageTotal);

                if ((insStockTotal != 0 || insAverageTotal != 0) && insStock < calPerStock) {
                    stockAverage.getInstitutionStocks().add(newTable);
                    itemStockTotal += insStockTotal;
                    itemAverageTotal += insAverageTotal;
                }
            }

            if (itemAverageTotal != 0 || itemStockTotal != 0) {
                stockAverage.setItemAverageTotal(itemAverageTotal);
                stockAverage.setItemStockTotal(itemStockTotal);
                stockAverages.add(stockAverage);
            }

        }

    }

    public void averageByMonthByPercentage() {
        Calendar frm = Calendar.getInstance();
        frm.setTime(fromDate);
        Calendar to = Calendar.getInstance();
        to.setTime(toDate);

        long lValue = to.getTimeInMillis() - frm.getTimeInMillis();
        double monthCount = 0;
        if (lValue != 0) {
            monthCount = (double) lValue / (1000 * 60 * 60 * 24 * 30);
        }

        //System.err.println("Month Count " + monthCount);
        createStockAverageByPer(Math.abs(monthCount));

    }

    public double calDepartmentSaleQtyByPer(Department department, Item itm) {

        if (itm instanceof Ampp) {
            itm = ((Ampp) pharmacyItem).getAmp();
        }

        String sql;
        Map m = new HashMap();
        m.put("itm", itm);
        m.put("dep", department);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyPre);
        m.put("refType", BillType.PharmacySale);
        sql = "select sum(i.pharmaceuticalBillItem.qty) "
                + " from BillItem i where i.bill.department=:dep"
                + " and i.bill.referenceBill.billType=:refType "
                + " and i.item=:itm and i.bill.billType=:btp and "
                + " i.createdAt between :frm and :to  ";

        return getBillItemFacade().findDoubleByJpql(sql, m, TemporalType.TIMESTAMP);

    }

    public void makeAllPharmaceuticalItemsToAllowDiscounts() {
        List<PharmaceuticalItem> pis = piFacade.findAll();
        for (PharmaceuticalItem pi : pis) {
            pi.setDiscountAllowed(true);
            piFacade.edit(pi);
        }
        JsfUtil.addSuccessMessage("All Pharmaceutical Items were made to allow discounts");

    }

    private double grantStock; // TODO: This is a typo. Will correct in later iterations

    public double getGrantStock() { // TODO: This is a typo. Will correct in later iterations
        return grantStock;
    }

    public double getTransferIssueValueByInstitution(Institution toIns, Item i) {
        //   List<Stock> items;
        String sql;
        Map m = new HashMap();
        m.put("toIns", toIns);
        m.put("frmIns", getSessionController().getInstitution());
        m.put("i", i);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyTransferIssue);
        //   m.put("refType", BillType.PharmacySale);
        sql = "select sum(i.pharmaceuticalBillItem.stock.itemBatch.purcahseRate*i.pharmaceuticalBillItem.qty) "
                + "from BillItem i where i.bill.toInstitution=:toIns and i.bill.fromInstitution=:frmIns "
                + " and i.item=:i and i.bill.billType=:btp and i.createdAt between :frm and :to ";
        return getBillItemFacade().findDoubleByJpql(sql, m, TemporalType.TIMESTAMP);

    }

    public double getTransferIssueValueByDepartmet(Department toDep, Item i) {
        //   List<Stock> items;
        String sql;
        Map m = new HashMap();
        m.put("tDep", toDep);
        m.put("fDep", getSessionController().getDepartment());
        m.put("i", i);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyTransferIssue);
        //   m.put("refType", BillType.PharmacySale);
        sql = "select sum(i.pharmaceuticalBillItem.stock.itemBatch.purcahseRate*i.pharmaceuticalBillItem.qty) "
                + " from BillItem i where i.bill.toDepartment=:tDep and i.bill.fromDepartment=:fDep "
                + " and i.item=:i and i.bill.billType=:btp and i.createdAt between :frm and :to ";
        return getBillItemFacade().findDoubleByJpql(sql, m, TemporalType.TIMESTAMP);

    }

    public double getTransferIssueQtyByDepartmet(Department tDep, Item i) {
        //   List<Stock> items;
        String sql;
        Map m = new HashMap();
        m.put("tDep", tDep);
        m.put("fDep", getSessionController().getDepartment());
        m.put("i", i);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyTransferIssue);
        //   m.put("refType", BillType.PharmacySale);
        sql = "select sum(i.pharmaceuticalBillItem.qty) from BillItem i where i.bill.toDepartment=:tDep"
                + " and  i.bill.fromDepartment=:fDep"
                + " and i.item=:i and i.bill.billType=:btp and i.createdAt between :frm and :to ";
        return getBillItemFacade().findDoubleByJpql(sql, m, TemporalType.TIMESTAMP);

    }

    public double getTransferIssueQtyByInstitution(Institution toIns, Item i) {
        //   List<Stock> items;
        String sql;
        Map m = new HashMap();
        m.put("tIns", toIns);
        m.put("fIns", getSessionController().getInstitution());
        m.put("i", i);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyTransferIssue);
        //   m.put("refType", BillType.PharmacySale);
        sql = "select sum(i.pharmaceuticalBillItem.qty) from BillItem i where "
                + " i.bill.toInstitution=:tIns and i.bill.fromInstitution=:fIns "
                + " and i.item=:i and i.bill.billType=:btp and i.createdAt between :frm and :to ";
        return getBillItemFacade().findDoubleByJpql(sql, m, TemporalType.TIMESTAMP);

    }

    private double grantSaleQty;
    private double grantBhtIssueQty;
    private double grantSaleValue;
    private double grantBhtValue;

    private double grantWholeSaleQty;
    private double grantWholeSaleValue;

    private double grantTransferIssueQty;
    private double grantIssueQty;
    private double grantTransferIssueValue;
    private double grantIssueValue;

    @EJB
    private InstitutionFacade institutionFacade;

    private List<Institution> getCompany() {
        String sql;
        HashMap hm = new HashMap();
        hm.put("type", InstitutionType.Company);
        sql = "select c from Institution c where c.retired=false and c.institutionType=:type order by c.name";

        return getInstitutionFacade().findByJpql(sql, hm);
    }

    private List<InstitutionStock> institutionStocks;
    private List<com.divudi.core.data.dto.PharmacyInstitutionStockDTO> institutionStockDtos;
    private List<com.divudi.core.data.dto.PharmacyDepartmentStockDTO> departmentStockDtos;
    private List<com.divudi.core.data.dto.PharmacyBatchStockDTO> batchDetailsDtos;
    private boolean batchDetailsEnabled = false;
    private Map<Long, Double> institutionTotals = new HashMap<>();
    private Set<Long> displayedInstitutionIds = new HashSet<>();

    public List<Object[]> calDepartmentStock(Institution institution) {
        //   //System.err.println("Cal Department Stock");
        Item item;

        if (pharmacyItem instanceof Ampp) {
            item = ((Ampp) pharmacyItem).getAmp();
        } else {
            item = pharmacyItem;
        }

        String sql;
        Map m = new HashMap();
        m.put("ins", institution);
        m.put("i", item);
        sql = "select i.department,sum(i.stock) from Stock i where "
                + " i.department.institution=:ins and i.itemBatch.item=:i"
                + " group by i.department"
                + " having sum(i.stock) > 0 ";

        return getBillItemFacade().findAggregates(sql, m, TemporalType.TIMESTAMP);

    }

    public List<Object[]> calDepartmentStock(Institution institution, Item itm) {
        //   //System.err.println("Cal Department Stock");

        if (itm instanceof Ampp) {
            itm = ((Ampp) itm).getAmp();
        }

        String sql;
        Map m = new HashMap();
        m.put("ins", institution);
        m.put("i", itm);
        sql = "select i.department,sum(i.stock) from Stock i where "
                + " i.department.institution=:ins and i.itemBatch.item=:i"
                + " group by i.department"
                + " having sum(i.stock) > 0 ";

        return getBillItemFacade().findAggregates(sql, m);

    }

    public List<Object[]> calDepartmentTransferIssue(Institution institution) {
        Item item;

        if (pharmacyItem instanceof Ampp) {
            item = ((Ampp) pharmacyItem).getAmp();
        } else {
            item = pharmacyItem;
        }

        String sql;
        Map m = new HashMap();
        m.put("curr", getSessionController().getDepartment());
        m.put("i", item);
        m.put("ins", institution);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyTransferIssue);
        //   m.put("refType", BillType.PharmacySale);
        sql = "select i.bill.toDepartment,"
                + " sum(i.pharmaceuticalBillItem.stock.itemBatch.purcahseRate*i.pharmaceuticalBillItem.qty),"
                + " sum(i.pharmaceuticalBillItem.qty) "
                + " from BillItem i "
                + " where i.bill.toDepartment.institution=:ins "
                + " and i.bill.department=:curr "
                + " and i.item=:i"
                + " and i.bill.billType=:btp "
                + " and i.createdAt between :frm and :to"
                + " group by i.bill.toDepartment";

        return getBillItemFacade().findAggregates(sql, m, TemporalType.TIMESTAMP);

    }

    public List<Object[]> calDepartmentIssue(Institution institution) {
        Item item;

        if (pharmacyItem instanceof Ampp) {
            item = ((Ampp) pharmacyItem).getAmp();
        } else {
            item = pharmacyItem;
        }

        String sql;
        Map m = new HashMap();
//        m.put("curr", getSessionController().getDepartment());
        m.put("i", item);
        m.put("ins", institution);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyIssue);
        //   m.put("refType", BillType.PharmacySale);
//        sql = "select i.bill.toDepartment,"
//                + " sum(i.pharmaceuticalBillItem.stock.itemBatch.purcahseRate*i.pharmaceuticalBillItem.qty),"
//                + " sum(i.pharmaceuticalBillItem.qty) "
//                + " from BillItem i "
//                + " where i.bill.toDepartment.institution=:ins "
//                + " and i.bill.department=:curr "
//                + " and i.item=:i"
//                + " and i.bill.billType=:btp "
//                + " and i.createdAt between :frm and :to"
//                + " group by i.bill.toDepartment";

        sql = "select i.billItem.bill.toDepartment,"
                + " sum(i.stock.itemBatch.purcahseRate*i.qty),"
                + " sum(i.qty) "
                + " from PharmaceuticalBillItem i "
                + " where i.billItem.bill.toDepartment.institution=:ins "
                //                + " and i.billItem.bill.department=:curr "
                + " and i.billItem.item=:i"
                + " and i.billItem.bill.billType=:btp "
                + " and i.billItem.createdAt between :frm and :to"
                + " group by i.billItem.bill.toDepartment";

        return getBillItemFacade().findAggregates(sql, m, TemporalType.TIMESTAMP);

    }

    public List<Object[]> calDepartmentTransferReceive(Institution institution) {
        Item item;

        if (pharmacyItem instanceof Ampp) {
            item = ((Ampp) pharmacyItem).getAmp();
        } else {
            item = pharmacyItem;
        }

        String sql;
        Map m = new HashMap();
        m.put("dep", getSessionController().getDepartment());
        m.put("i", item);
        m.put("ins", institution);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyTransferReceive);
        //   m.put("refType", BillType.PharmacySale);
        sql = "select i.bill.fromDepartment,sum(i.pharmaceuticalBillItem.stock.itemBatch.purcahseRate*i.pharmaceuticalBillItem.qty),"
                + " sum(i.pharmaceuticalBillItem.qty) "
                + " from BillItem i where i.bill.fromDepartment.institution=:ins and i.bill.department=:dep "
                + " and i.item=:i and i.bill.billType=:btp and i.createdAt between :frm and :to group by i.bill.fromDepartment";

        return getBillItemFacade().findAggregates(sql, m, TemporalType.TIMESTAMP);

    }

    public List<Object[]> calDepartmentBhtIssue(Institution institution, List<BillTypeAtomic> billTypeAtomics) {
        Item item;

        if (pharmacyItem instanceof Ampp) {
            item = ((Ampp) pharmacyItem).getAmp();
        } else {
            item = pharmacyItem;
        }

        String sql;
        Map m = new HashMap();
        m.put("itm", item);
        m.put("ins", institution);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btas", billTypeAtomics);
        sql = "select i.bill.department,"
                + " sum(i.netValue),"
                + " sum(i.pharmaceuticalBillItem.qty) "
                + " from BillItem i "
                + " where i.bill.department.institution=:ins"
                + " and i.item=:itm "
                + " and i.bill.billTypeAtomic in :btas "
                + " and i.createdAt between :frm and :to  "
                + " group by i.bill.department";

        return getBillItemFacade().findAggregates(sql, m, TemporalType.TIMESTAMP);

    }

    public double findAllOutTransactions(Item item) {
        if (item instanceof Amp) {
            return findAllOutTransactions(amp);
        } else if (item instanceof Vmp) {
            List<Amp> amps = vmpController.ampsOfVmp(item);
            return findAllOutTransactions(amps);
        } else {
            return 0.0;
        }
    }

    public double findAllOutTransactions(Amp item) {
        List<Amp> amps = new ArrayList<>();
        amps.add(item);
        return findAllOutTransactions(amps);
    }

    public double findAllOutTransactions(List<Amp> amps) {
        List<BillType> bts = new ArrayList<>();
        bts.add(BillType.PharmacyBhtPre);
        bts.add(BillType.PharmacyPre);
        return findTransactionStocks(null, null, bts, amps, fromDate, toDate);
    }

    public double findTransactionStocks(Department dep, Institution ins, List<BillType> billTypes, List<Amp> amps, Date fd, Date td) {
        StringBuilder jpqlBuilder = new StringBuilder();
        Map<String, Object> parameters = new HashMap<>();

        jpqlBuilder.append("select sum(abs(i.pharmaceuticalBillItem.qty)) from BillItem i where i.retired = false");

        if (dep != null) {
            jpqlBuilder.append(" and i.bill.department = :dep");
            parameters.put("dep", dep);
        }
        if (ins != null) {
            jpqlBuilder.append(" and i.bill.department.institution = :ins");
            parameters.put("ins", ins);
        }
        if (billTypes != null && !billTypes.isEmpty()) {
            jpqlBuilder.append(" and i.bill.billType in :btp");
            parameters.put("btp", billTypes);
        }
        if (amps != null && !amps.isEmpty()) {
            jpqlBuilder.append(" and i.item in :itm");
            parameters.put("itm", amps);
        }
        if (fd != null && td != null) {
            jpqlBuilder.append(" and i.createdAt between :frm and :to");
            parameters.put("frm", fd);
            parameters.put("to", td);
        }

        jpqlBuilder.append(" group by i.bill.department");

        String jpql = jpqlBuilder.toString();
        double qty = getBillItemFacade().findDoubleByJpql(jpql, parameters, TemporalType.TIMESTAMP);
        return qty;
    }

    public double findTransactionQuentity(Item item) {
        //TO DO Senula
        List<BillType> billTypes = new ArrayList<>();
        billTypes.add(BillType.PharmacySale);
        billTypes.add(BillType.InwardPharmacyRequest);
        return 0.0;
    }

    public double findTransactionQuentity(Institution institution, Amp item, List<BillType> billTypes) {
        //TO DO Senula
        return 0.0;
    }

    public double findTransactionQuentity(Institution institution, Item item, List<BillType> billTypes, Date fromDate, Date toDate) {
        //TO DO Senula
        if (pharmacyItem instanceof Ampp) {
            item = ((Ampp) pharmacyItem).getAmp();
        } else {
            item = pharmacyItem;
        }
//        String sql;

//        sql = "select i "
//                + " from BillItem i "
//                + " where i.bill.department.institution=:ins"
//                + " and i.bill.referenceBill.billType=:refType "
//                + " and i.bill.referenceBill.cancelled=false "
//                + " and i.item=:itm "
//                + " and i.bill.billType=:btp "
//                + " and i.createdAt between :frm and :to  "
//                + " order by i.bill.department.name,i.bill.insId ";
        Map m = new HashMap();

        m.put("itm", item);
        m.put("ins", institution);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyPre);
        m.put("refType", BillType.PharmacySale);
//
//        List<BillItem> billItems=getBillItemFacade().findByJpql(sql, m, TemporalType.TIMESTAMP);
//        if (billItems!=null) {
//            grns.addAll(billItems);
//        }
//        //System.out.println("billItems = " + billItems);
//        //System.out.println("institution.getName() = " + institution.getName());

//        for (BillItem bi : billItems) {
//            //System.out.println("bi.getBill().getDepartment().getName() = " + bi.getBill().getDepartment().getName());
//            //System.out.println("bi.getInsId() = " + bi.getInsId());
//            //System.out.println("bi.getDeptId() = " + bi.getDeptId());
//            //System.out.println("bi.getPharmaceuticalBillItem().getQty() = " + bi.getPharmaceuticalBillItem().getQty());
//        }
//        sql = "select i.bill.department,"
//                + " sum(i.netValue),"
//                + " sum(i.pharmaceuticalBillItem.qty) "
//                + " from BillItem i "
//                + " where i.bill.department.institution=:ins"
//                + " and i.bill.referenceBill.billType=:refType "
//                + " and i.bill.referenceBill.cancelled=false "
//                + " and i.item=:itm "
//                + " and i.bill.billType=:btp "
//                + " and i.createdAt between :frm and :to  "
//                + " group by i.bill.department";
        return 0.0;

    }

    public List<Object[]> calDepartmentSale(Institution institution) {
        Item selectedItem;
        if (pharmacyItem instanceof Ampp) {
            selectedItem = ((Ampp) pharmacyItem).getAmp();
        } else {
            selectedItem = pharmacyItem;
        }
        String sql;
        Map m = new HashMap();
        m.put("itm", selectedItem);
        m.put("ins", institution);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyPre);
        m.put("refType", BillType.PharmacySale);
        sql = "select i.bill.department,"
                + " sum(i.netValue),"
                + " sum(i.pharmaceuticalBillItem.qty) "
                + " from BillItem i "
                + " where i.bill.department.institution=:ins"
                + " and i.bill.referenceBill.billType=:refType "
                + " and i.bill.referenceBill.cancelled=false "
                + " and i.item=:itm "
                + " and i.bill.billType=:btp "
                + " and i.createdAt between :frm and :to  "
                + " group by i.bill.department";
        return getBillItemFacade().findAggregates(sql, m, TemporalType.TIMESTAMP);
    }

    /**
     * Retail sale bill types shown in the Sale and Department Wise Sale blocks
     * of the item history panel.
     */
    private List<BillTypeAtomic> retailSaleBillTypeAtomics() {
        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.PHARMACY_RETAIL_SALE);
        btas.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED);
        btas.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_TO_SETTLE_AT_CASHIER);
        btas.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_ADD_TO_STOCK);
        btas.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_ONLY);
        btas.add(BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS);
        return btas;
    }

    /**
     * Wholesale bill types shown in the Whole Sale block of the item history
     * panel.
     */
    private List<BillTypeAtomic> wholeSaleBillTypeAtomics() {
        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.PHARMACY_WHOLESALE);
        btas.add(BillTypeAtomic.PHARMACY_WHOLESALE_CANCELLED);
        btas.add(BillTypeAtomic.PHARMACY_WHOLESALE_REFUND);
        return btas;
    }

    public void createDepartmentSaleDto() {
        List<Item> relatedAmpAndAmpps = pharmacyService.findRelatedItems(pharmacyItem);

        List<BillTypeAtomic> btas = retailSaleBillTypeAtomics();

        boolean listOnlyDepartmentTransactions = configOptionApplicationController.getBooleanValueByKey(
                "Pharmacy History Lists Only Department Transactions for Sales", true);

        // pharmaceuticalBillItem.qty is stored negative for stock-out
        // movements, so negating makes a sale read positive. Cancellations and
        // returns are stored with the opposite sign and therefore come out
        // negative, which makes them subtract from the total rather than
        // inflate it. Do NOT use abs() here - that sums magnitudes and makes a
        // cancelled sale increase the figure.
        String jpql = "SELECT new com.divudi.core.data.dto.PharmacySaleByBillTypeDTO("
                + "i.bill.billTypeAtomic, "
                + "sum(i.pharmaceuticalBillItem.qty) * -1) "
                + "FROM BillItem i "
                + "WHERE (i.bill.retired is null or i.bill.retired=false) "
                + "AND i.item in :ris "
                + "AND i.bill.billTypeAtomic in :btas "
                + "AND i.createdAt between :frm and :to ";

        Map<String, Object> m = new HashMap<>();
        m.put("ris", relatedAmpAndAmpps);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btas", btas);

        if (listOnlyDepartmentTransactions) {
            jpql += "AND i.bill.department=:dep ";
            m.put("dep", sessionController.getDepartment());
        }

        jpql += "GROUP BY i.bill.billTypeAtomic";

        salesByBillType = (List<PharmacySaleByBillTypeDTO>) getBillItemFacade().findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);
    }

    /**
     * Builds the Whole Sale block's data. Previously the block reused
     * {@code salesByBillType} and filtered it in the view, which could never
     * match because that list only holds retail bill types.
     */
    public void createWholeSaleByBillTypeDto() {
        List<Item> relatedAmpAndAmpps = pharmacyService.findRelatedItems(pharmacyItem);

        // An empty list would bind to "i.item in :ris" and yield invalid SQL.
        if (relatedAmpAndAmpps == null || relatedAmpAndAmpps.isEmpty()) {
            wholeSaleByBillType = new ArrayList<>();
            return;
        }

        String jpql = "SELECT new com.divudi.core.data.dto.PharmacySaleByBillTypeDTO("
                + "i.bill.billTypeAtomic, "
                + "sum(i.pharmaceuticalBillItem.qty) * -1) "
                + "FROM BillItem i "
                + "WHERE (i.bill.retired is null or i.bill.retired=false) "
                + "AND i.item in :ris "
                + "AND i.bill.billTypeAtomic in :btas "
                + "AND i.createdAt between :frm and :to ";

        Map<String, Object> m = new HashMap<>();
        m.put("ris", relatedAmpAndAmpps);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btas", wholeSaleBillTypeAtomics());

        // Same department scoping rule as the retail Sale block.
        if (configOptionApplicationController.getBooleanValueByKey(
                "Pharmacy History Lists Only Department Transactions for Sales", true)) {
            jpql += "AND i.bill.department=:dep ";
            m.put("dep", sessionController.getDepartment());
        }

        jpql += "GROUP BY i.bill.billTypeAtomic";

        wholeSaleByBillType = (List<PharmacySaleByBillTypeDTO>) getBillItemFacade().findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);
    }

    /**
     * Builds the Department Wise Sale block: retail sale quantities grouped by
     * department and then by bill type, with a subtotal per department.
     *
     * Always spans every department regardless of the
     * "Pharmacy History Lists Only Department Transactions for Sales" option -
     * a per-department breakdown restricted to a single department would be
     * pointless.
     */
    public void createDepartmentWiseSaleDtos() {
        departmentWiseSaleGroups = new ArrayList<>();

        List<Item> relatedAmpAndAmpps = pharmacyService.findRelatedItems(pharmacyItem);

        // An empty list would bind to "i.item in :ris" and yield invalid SQL.
        if (relatedAmpAndAmpps == null || relatedAmpAndAmpps.isEmpty()) {
            return;
        }

        String jpql = "SELECT new com.divudi.core.data.dto.PharmacyDepartmentWiseSaleDTO("
                + "i.bill.department, "
                + "i.bill.billTypeAtomic, "
                + "sum(i.pharmaceuticalBillItem.qty) * -1) "
                + "FROM BillItem i "
                + "WHERE (i.bill.retired is null or i.bill.retired=false) "
                + "AND i.item in :ris "
                + "AND i.bill.billTypeAtomic in :btas "
                + "AND i.createdAt between :frm and :to "
                + "GROUP BY i.bill.department, i.bill.billTypeAtomic "
                + "ORDER BY i.bill.department, i.bill.billTypeAtomic";

        Map<String, Object> m = new HashMap<>();
        m.put("ris", relatedAmpAndAmpps);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btas", retailSaleBillTypeAtomics());

        List<PharmacyDepartmentWiseSaleDTO> rows
                = (List<PharmacyDepartmentWiseSaleDTO>) getBillItemFacade().findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);

        if (rows == null || rows.isEmpty()) {
            return;
        }

        // The query orders by department, so rows for one department arrive
        // together; a LinkedHashMap keeps that order in the rendered table.
        Map<Long, PharmacyDepartmentWiseSaleGroupDTO> groupsByDepartmentId = new LinkedHashMap<>();
        for (PharmacyDepartmentWiseSaleDTO row : rows) {
            Long departmentId = row.getDepartment() == null ? null : row.getDepartment().getId();
            PharmacyDepartmentWiseSaleGroupDTO group = groupsByDepartmentId.get(departmentId);
            if (group == null) {
                group = new PharmacyDepartmentWiseSaleGroupDTO(row.getDepartment());
                groupsByDepartmentId.put(departmentId, group);
            }
            group.addRow(row);
        }

        departmentWiseSaleGroups = new ArrayList<>(groupsByDepartmentId.values());
    }

    public void createDepartmentTransferIssueDto() {
        List<Item> relatedAmpAndAmpps = pharmacyService.findRelatedItems(pharmacyItem);

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.PHARMACY_ISSUE);
        btas.add(BillTypeAtomic.PHARMACY_ISSUE_CANCELLED);
        btas.add(BillTypeAtomic.PHARMACY_ISSUE_RETURN);
        btas.add(BillTypeAtomic.PHARMACY_DIRECT_ISSUE);
        btas.add(BillTypeAtomic.PHARMACY_DIRECT_ISSUE_CANCELLED);

        String jpql = "SELECT new com.divudi.core.data.dto.PharmacyTransferIssueByDepartmentDTO("
                + "i.bill.toDepartment, "
                + "sum(i.pharmaceuticalBillItem.qty) * -1) "
                + "FROM BillItem i "
                + "WHERE (i.bill.retired is null or i.bill.retired=false) "
                + "AND i.item in :ris "
                + "AND i.bill.billTypeAtomic in :btas "
                + "AND i.bill.createdAt between :frm and :to "
                + "AND i.bill.department=:dep "
                + "GROUP BY i.bill.toDepartment";

        Map<String, Object> m = new HashMap<>();
        m.put("ris", relatedAmpAndAmpps);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btas", btas);
        m.put("dep", sessionController.getDepartment());

        transferIssuesByDepartment = (List<com.divudi.core.data.dto.PharmacyTransferIssueByDepartmentDTO>) getBillItemFacade().findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);
    }

    public void createDepartmentTransferReceiveDto() {
        List<Item> relatedAmpAndAmpps = pharmacyService.findRelatedItems(pharmacyItem);

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.PHARMACY_RECEIVE);
        btas.add(BillTypeAtomic.PHARMACY_RECEIVE_CANCELLED);

        String jpql = "SELECT new com.divudi.core.data.dto.PharmacyTransferReceiveByDepartmentDTO("
                + "i.bill.fromDepartment, "
                + "sum(i.pharmaceuticalBillItem.qty)) "
                + "FROM BillItem i "
                + "WHERE (i.bill.retired is null or i.bill.retired=false) "
                + "AND i.item in :ris "
                + "AND i.bill.billTypeAtomic in :btas "
                + "AND i.bill.createdAt between :frm and :to "
                + "AND i.bill.toDepartment=:dep "
                + "GROUP BY i.bill.fromDepartment";

        Map<String, Object> m = new HashMap<>();
        m.put("ris", relatedAmpAndAmpps);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btas", btas);
        m.put("dep", sessionController.getDepartment());

        transferReceivesByDepartment = (List<com.divudi.core.data.dto.PharmacyTransferReceiveByDepartmentDTO>) getBillItemFacade().findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);
    }

    public void createDepartmentDisposeIssueDto() {
        List<Item> relatedAmpAndAmpps = pharmacyService.findRelatedItems(pharmacyItem);

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE);
        btas.add(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED);
        btas.add(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN);

        String jpql = "SELECT new com.divudi.core.data.dto.PharmacyDisposeIssueByDepartmentDTO("
                + "i.bill.toDepartment, "
                + "sum(i.pharmaceuticalBillItem.qty) * -1) "
                + "FROM BillItem i "
                + "WHERE (i.bill.retired is null or i.bill.retired=false) "
                + "AND i.item in :ris "
                + "AND i.bill.billTypeAtomic in :btas "
                + "AND i.bill.createdAt between :frm and :to "
                + "AND i.bill.fromDepartment=:dep "
                + "GROUP BY i.bill.toDepartment";

        Map<String, Object> m = new HashMap<>();
        m.put("ris", relatedAmpAndAmpps);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btas", btas);
        m.put("dep", sessionController.getDepartment());

        disposeIssuesByDepartment = (List<com.divudi.core.data.dto.PharmacyDisposeIssueByDepartmentDTO>) getBillItemFacade().findLightsByJpql(jpql, m, TemporalType.TIMESTAMP);
    }

    /**
     * Creates a consolidated department-wise view of retail sale, wholesale
     * sale, and inpatient issue quantities for the currently selected pharmacy
     * item and date range.
     *
     * Uses PharmaceuticalBillItem.qty (PBI qty) which carries the correct sign
     * — negative for outgoing (sale, issue), positive for incoming
     * (cancellation, return). The sign is reverted for display so that all
     * quantities are shown as positive numbers.
     *
     * Includes all bill types where stock movement occurs, including
     * cancellations and returns. The net PBI qty is obtained by summing all
     * matching BillItems — the sign naturally handles the netting.
     */
    public void createDepartmentSaleIssueDto() {
        List<Item> relatedItems = pharmacyService.findRelatedItems(pharmacyItem);

        if (relatedItems == null || relatedItems.isEmpty()) {
            departmentSaleIssueDtos = new ArrayList<>();
            grantDepartmentSaleIssueTotalQty = 0.0;
            return;
        }

        // --- Retail Sale bill types (including cancellations and returns) ---
        List<BillTypeAtomic> retailBtas = Arrays.asList(
                BillTypeAtomic.PHARMACY_RETAIL_SALE,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_TO_SETTLE_AT_CASHIER,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_ADD_TO_STOCK,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_ONLY,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS
        );

        // --- Wholesale Sale bill types (including cancellations and returns) ---
        List<BillTypeAtomic> wholesaleBtas = Arrays.asList(
                BillTypeAtomic.PHARMACY_WHOLESALE,
                BillTypeAtomic.PHARMACY_WHOLESALE_CANCELLED,
                BillTypeAtomic.PHARMACY_WHOLESALE_REFUND
        );

        // --- Inpatient Issue bill types (including cancellations and returns) ---
        List<BillTypeAtomic> inpatientBtas = Arrays.asList(
                BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE,
                BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION,
                BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_RETURN,
                BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE,
                BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_CANCELLATION,
                BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_RETURN,
                BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD,
                BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION,
                BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_RETURN
        );

        String baseJpql = "SELECT pbi.billItem.bill.department, sum(pbi.qty) "
                + "FROM PharmaceuticalBillItem pbi "
                + "WHERE (pbi.billItem.bill.retired is null or pbi.billItem.bill.retired = false) "
                + "AND pbi.billItem.item in :items "
                + "AND pbi.billItem.bill.billTypeAtomic in :btas "
                + "AND pbi.billItem.createdAt between :frm and :to "
                + "GROUP BY pbi.billItem.bill.department";

        // --- Query 1: Retail Sale by Department ---
        Map<String, Object> paramsRetail = new HashMap<>();
        paramsRetail.put("items", relatedItems);
        paramsRetail.put("btas", retailBtas);
        paramsRetail.put("frm", getFromDate());
        paramsRetail.put("to", getToDate());

        List<Object[]> retailResults = getBillItemFacade().findAggregates(baseJpql, paramsRetail, TemporalType.TIMESTAMP);

        Map<Long, Double> retailByDept = new HashMap<>();
        if (retailResults != null) {
            for (Object[] row : retailResults) {
            Department dept = (Department) row[0];
            Double qty = row[1] instanceof BigDecimal
                    ? ((BigDecimal) row[1]).doubleValue()
                    : ((Number) row[1]).doubleValue();
                retailByDept.put(dept.getId(), qty);
            }
        }

        // --- Query 2: Wholesale Sale by Department ---
        Map<String, Object> paramsWholesale = new HashMap<>();
        paramsWholesale.put("items", relatedItems);
        paramsWholesale.put("btas", wholesaleBtas);
        paramsWholesale.put("frm", getFromDate());
        paramsWholesale.put("to", getToDate());

        List<Object[]> wholesaleResults = getBillItemFacade().findAggregates(baseJpql, paramsWholesale, TemporalType.TIMESTAMP);

        Map<Long, Double> wholesaleByDept = new HashMap<>();
        if (wholesaleResults != null) {
            for (Object[] row : wholesaleResults) {
            Department dept = (Department) row[0];
            Double qty = row[1] instanceof BigDecimal
                    ? ((BigDecimal) row[1]).doubleValue()
                    : ((Number) row[1]).doubleValue();
                wholesaleByDept.put(dept.getId(), qty);
            }
        }

        // --- Query 3: Inpatient Issue by Department ---
        Map<String, Object> paramsInpatient = new HashMap<>();
        paramsInpatient.put("items", relatedItems);
        paramsInpatient.put("btas", inpatientBtas);
        paramsInpatient.put("frm", getFromDate());
        paramsInpatient.put("to", getToDate());

        List<Object[]> inpatientResults = getBillItemFacade().findAggregates(baseJpql, paramsInpatient, TemporalType.TIMESTAMP);

        Map<Long, Double> inpatientByDept = new HashMap<>();
        if (inpatientResults != null) {
            for (Object[] row : inpatientResults) {
                Department dept = (Department) row[0];
                Double qty = row[1] instanceof BigDecimal
                        ? ((BigDecimal) row[1]).doubleValue()
                        : ((Number) row[1]).doubleValue();
                inpatientByDept.put(dept.getId(), qty);
            }
        }

        // --- Collect all unique departments ---
        Set<Long> allDeptIds = new HashSet<>();
        allDeptIds.addAll(retailByDept.keySet());
        allDeptIds.addAll(wholesaleByDept.keySet());
        allDeptIds.addAll(inpatientByDept.keySet());

        // --- Build consolidated DTO list (reverting sign for display) ---
        departmentSaleIssueDtos = new ArrayList<>();
        grantDepartmentSaleIssueTotalQty = 0.0;

        // Build a lookup map from the query results
        Map<Long, Department> deptLookup = new HashMap<>();
        if (retailResults != null) {
            for (Object[] row : retailResults) {
                Department d = (Department) row[0];
                deptLookup.putIfAbsent(d.getId(), d);
            }
        }
        if (wholesaleResults != null) {
            for (Object[] row : wholesaleResults) {
                Department d = (Department) row[0];
                deptLookup.putIfAbsent(d.getId(), d);
            }
        }
        if (inpatientResults != null) {
            for (Object[] row : inpatientResults) {
                Department d = (Department) row[0];
                deptLookup.putIfAbsent(d.getId(), d);
            }
        }

        for (Long deptId : allDeptIds) {
            Department dept = deptLookup.get(deptId);
            if (dept == null) {
                continue;
            }

            // Revert sign: PBI qty is negative for outgoing (sale/issue),
            // positive for incoming (cancellation/return). For display we want
            // positive numbers representing what went out to each channel.
            Double retailQty = retailByDept.containsKey(deptId) ? -retailByDept.get(deptId) : 0.0;
            Double wholesaleQty = wholesaleByDept.containsKey(deptId) ? -wholesaleByDept.get(deptId) : 0.0;
            Double inpatientQty = inpatientByDept.containsKey(deptId) ? -inpatientByDept.get(deptId) : 0.0;

            DepartmentSaleIssueDTO dto = new DepartmentSaleIssueDTO(dept, retailQty, wholesaleQty, inpatientQty);
            departmentSaleIssueDtos.add(dto);
            grantDepartmentSaleIssueTotalQty += dto.getTotalQty();
        }

        // Sort by department name for consistent display
        departmentSaleIssueDtos.sort(Comparator.comparing(d -> d.getDepartment().getName()));
    }

    public List<Object[]> calDepartmentSalesAllInstitutions(List<Institution> institutions) {
        Item selectedItem;
        if (pharmacyItem instanceof Ampp) {
            selectedItem = ((Ampp) pharmacyItem).getAmp();
        } else {
            selectedItem = pharmacyItem;
        }

        String sql = "select i.bill.department.institution, i.bill.department,"
                + " sum(i.netValue),"
                + " sum(i.pharmaceuticalBillItem.qty) "
                + " from BillItem i "
                + " where i.bill.referenceBill.billType=:refType "
                + " and i.bill.referenceBill.cancelled=false "
                + " and i.item=:itm "
                + " and i.bill.billTypeAtomic=:btp "
                + " and i.createdAt between :frm and :to ";

        Map m = new HashMap();
        m.put("itm", selectedItem);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyPre);
        m.put("refType", BillType.PharmacySale);

        if (institutions != null && !institutions.isEmpty()) {
            sql += " and i.bill.department.institution in :ins";
            m.put("ins", institutions);
        }

        sql += " group by i.bill.department.institution, i.bill.department";

        return getBillItemFacade().findAggregates(sql, m, TemporalType.TIMESTAMP);
    }

    public List<Object[]> calDepartmentWholeSale(Institution institution) {
        Item item;

        if (pharmacyItem instanceof Ampp) {
            item = ((Ampp) pharmacyItem).getAmp();
        } else {
            item = pharmacyItem;
        }

        String sql;
        Map m = new HashMap();
        m.put("itm", item);
        m.put("ins", institution);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyWholesalePre);
        m.put("refType", BillType.PharmacyWholeSale);
        sql = "select i.bill.department,"
                + " sum(i.netValue),"
                + " sum(i.pharmaceuticalBillItem.qty) "
                + " from BillItem i "
                + " where i.bill.department.institution=:ins"
                + " and i.bill.referenceBill.billType=:refType "
                + " and i.item=:itm "
                + " and i.bill.billType=:btp "
                + " and i.createdAt between :frm and :to  "
                + " group by i.bill.department";

        return getBillItemFacade().findAggregates(sql, m, TemporalType.TIMESTAMP);

    }

    public double calDepartmentSaleQty(Department department, Item itm) {

        if (itm instanceof Ampp) {
            itm = ((Ampp) pharmacyItem).getAmp();
        }

        String sql;
        Map m = new HashMap();
        m.put("itm", itm);
        m.put("dep", department);
        m.put("frm", getFromDate());
        m.put("to", getToDate());
        m.put("btp", BillType.PharmacyPre);
        m.put("refType", BillType.PharmacySale);
        sql = "select sum(i.pharmaceuticalBillItem.qty) "
                + " from BillItem i where i.bill.department=:dep"
                + " and i.bill.referenceBill.billType=:refType "
                + " and i.item=:itm and i.bill.billType=:btp and "
                + " i.createdAt between :frm and :to  ";

        return getBillItemFacade().findDoubleByJpql(sql, m, TemporalType.TIMESTAMP);

    }

    private Institution institution;
    private List<DepartmentType> selectedDepartmentTypes;
    private List<StockAverage> stockAverages;

    @Inject
    private ItemController itemController;

    public void averageByDate() {
        Date startTime = new Date();

        Calendar frm = Calendar.getInstance();
        frm.setTime(fromDate);
        Calendar to = Calendar.getInstance();
        to.setTime(toDate);

        long lValue = to.getTimeInMillis() - frm.getTimeInMillis();
        double dayCount = 0;
        if (lValue != 0) {
            dayCount = lValue / (1000 * 60 * 60 * 24);
        }

        createStockAverage(dayCount);

    }

    public double getGrantWholeSaleQty() {
        return grantWholeSaleQty;
    }

    public void setGrantWholeSaleQty(double grantWholeSaleQty) {
        this.grantWholeSaleQty = grantWholeSaleQty;
    }

    public double getGrantWholeSaleValue() {
        return grantWholeSaleValue;
    }

    public void setGrantWholeSaleValue(double grantWholeSaleValue) {
        this.grantWholeSaleValue = grantWholeSaleValue;
    }

    public void averageByMonth() {
        Date startTime = new Date();

        Calendar frm = Calendar.getInstance();
        frm.setTime(fromDate);
        Calendar to = Calendar.getInstance();
        to.setTime(toDate);

        long lValue = to.getTimeInMillis() - frm.getTimeInMillis();
        double monthCount = 0;
        if (lValue != 0) {
            monthCount = (double) lValue / (1000 * 60 * 60 * 24 * 30);
        }

        createStockAverage(Math.abs(monthCount));

    }

    public void createStockAverage(double dayCount) {

        stockAverages = new ArrayList<>();
        List<Item> items = getItemController().getDealorItem();
        List<Institution> insList = getCompany();
        for (Item i : items) {
            double itemStockTotal = 0;
            double itemAverageTotal = 0;
            StockAverage stockAverage = new StockAverage();
            stockAverage.setItem(i);
            stockAverage.setInstitutionStocks(new ArrayList<InstitutionStock>());

            for (Institution ins : insList) {
                double insStockTotal = 0;
                double insAverageTotal = 0;
                InstitutionStock newTable = new InstitutionStock();
                newTable.setInstitution(ins);
                newTable.setDepatmentStocks(new ArrayList<DepartmentStock>());
                List<Object[]> objs = calDepartmentStock(ins, i);

                for (Object[] obj : objs) {
//                    System.err.println("Inside ");
                    DepartmentStock r = new DepartmentStock();
                    r.setDepartment((Department) obj[0]);

                    // Safe casting for stock - handle BigDecimal from SUM() function
                    double stockValue = 0.0;
                    if (obj[1] instanceof BigDecimal) {
                        stockValue = ((BigDecimal) obj[1]).doubleValue();
                    } else if (obj[1] instanceof Number) {
                        stockValue = ((Number) obj[1]).doubleValue();
                    }
                    r.setStock(stockValue);

                    double qty = calDepartmentSaleQty(r.getDepartment(), i);
                    qty = 0 - qty;
                    if (qty != 0 && dayCount != 0) {
                        double avg = qty / dayCount;
                        r.setAverage(avg);
                    }

                    insStockTotal += r.getStock();
                    insAverageTotal += r.getAverage();
                    newTable.getDepatmentStocks().add(r);

                }

                newTable.setInstitutionTotal(insStockTotal);
                newTable.setInstitutionAverage(insAverageTotal);

                if (insStockTotal != 0 || insAverageTotal != 0) {
                    stockAverage.getInstitutionStocks().add(newTable);
                    itemStockTotal += insStockTotal;
                    itemAverageTotal += insAverageTotal;
                }
            }

            stockAverage.setItemAverageTotal(itemAverageTotal);
            stockAverage.setItemStockTotal(itemStockTotal);
            stockAverages.add(stockAverage);
        }

    }

    /**
     * @deprecated Use createInstitutionStockDto() instead. This method uses
     * entity-based approach which is less efficient for display. The new
     * DTO-based method provides better performance for UI rendering. Reference:
     * createInstitutionStockDto()
     */
    @Deprecated
    public void createInstitutionStock() {
        //   //System.err.println("Institution Stock");
        List<Institution> insList = getCompany();

        institutionStocks = new ArrayList<>();
        grantStock = 0;

        for (Institution ins : insList) {
            InstitutionStock newTable = new InstitutionStock();
            List<DepartmentStock> list = new ArrayList<>();
            double totalStock = 0;
            List<Object[]> objs = calDepartmentStock(ins);

            for (Object[] obj : objs) {
                DepartmentStock r = new DepartmentStock();
                r.setDepartment((Department) obj[0]);

                // Safe casting for stock - handle BigDecimal from SUM() function
                double stockValue = 0.0;
                if (obj[1] instanceof BigDecimal) {
                    stockValue = ((BigDecimal) obj[1]).doubleValue();
                } else if (obj[1] instanceof Number) {
                    stockValue = ((Number) obj[1]).doubleValue();
                }
                r.setStock(stockValue);
                list.add(r);

                //Total Institution Stock
                totalStock += r.getStock();
                grantStock += r.getStock();

            }

            if (totalStock != 0) {
                newTable.setDepatmentStocks(list);
                newTable.setInstitution(ins);
                newTable.setInstitutionTotal(totalStock);

                institutionStocks.add(newTable);
            }
        }

    }

    /**
     * DTO-based method to replace createInstitutionStock() Gets department
     * stocks first, then aggregates by institution in Java More efficient than
     * entity-based approach for UI display
     */
    public void createStocksDto() {
        institutionStockDtos = new ArrayList<>();
        departmentStockDtos = new ArrayList<>();
        institutionTotals = new HashMap<>();
        displayedInstitutionIds = new HashSet<>(); // Reset for fresh display
        grantStock = 0;
        Item stockItem;
        if (pharmacyItem instanceof Ampp) {
            stockItem = ((Ampp) pharmacyItem).getAmp();
        } else {
            stockItem = pharmacyItem;
        }

        // Simplified approach: use constructor query directly
        // Scalar names only: the history view must not lazy-load Department.institution and Department.site per row.
        // Institution and site are optional on a department, hence the explicit LEFT JOINs.
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyDepartmentStockDTO("
                + "d.name, COALESCE(ins.name, ''), COALESCE(site.name, ''), SUM(i.stock)) "
                + "FROM Stock i "
                + "JOIN i.department d "
                + "LEFT JOIN d.institution ins "
                + "LEFT JOIN d.site site "
                + "WHERE i.itemBatch.item = :i "
                + "GROUP BY d.id, d.name, ins.name, site.name "
                + "HAVING SUM(i.stock) > 0 "
                + "ORDER BY ins.name, d.name";
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("i", stockItem);
        try {
            departmentStockDtos = (List<com.divudi.core.data.dto.PharmacyDepartmentStockDTO>) getBillItemFacade().findLightsByJpql(sql, parameters);
            for (com.divudi.core.data.dto.PharmacyDepartmentStockDTO dto : departmentStockDtos) {
                if (dto.getQty() != null) {
                    grantStock += dto.getQty();
                }
            }
        } catch (Exception e) {
            departmentStockDtos = new ArrayList<>();
            grantStock = 0;
        }
    }

    /**
     * Creates batch-level stock data with expiry information Performance
     * optimization: skips query if both block and tab are disabled
     */
    public void createBatchDetailsDto() {
        // Performance check: skip if both block and tab disabled
        if (!isBatchBlockEnabled() && !isBatchTabEnabled()) {
            batchDetailsEnabled = false;
            batchDetailsDtos = new ArrayList<>();
            return;
        }

        batchDetailsEnabled = true;
        batchDetailsDtos = new ArrayList<>();

        Item stockItem;
        if (pharmacyItem instanceof Ampp) {
            stockItem = ((Ampp) pharmacyItem).getAmp();
        } else {
            stockItem = pharmacyItem;
        }

        String jpql = "SELECT new com.divudi.core.data.dto.PharmacyBatchStockDTO("
                + "s.itemBatch.batchNo, "
                + "s.itemBatch.dateOfExpire, "
                + "s.department.institution, "
                + "s.department, "
                + "SUM(s.stock)) "
                + "FROM Stock s "
                + "WHERE s.itemBatch.item = :item "
                + "AND s.stock > 0 "
                + "GROUP BY s.itemBatch, s.department "
                + "ORDER BY s.itemBatch.dateOfExpire ASC, "
                + "s.department.institution.name, s.department.name";

        Map<String, Object> parameters = new HashMap<>();
        parameters.put("item", stockItem);

        try {
            batchDetailsDtos = (List<com.divudi.core.data.dto.PharmacyBatchStockDTO>) getBillItemFacade().findLightsByJpql(jpql, parameters, TemporalType.DATE, 100);
        } catch (Exception e) {
            batchDetailsDtos = new ArrayList<>();
            // Log error if needed
        }
    }

    /**
     * Checks if batch block is enabled via configuration
     */
    private boolean isBatchBlockEnabled() {
        return configOptionApplicationController.getBooleanValueByKey(
                "Pharmacy Item Details Section - Display Batch Block", true);
    }

    /**
     * Checks if batch tab is enabled via configuration
     */
    private boolean isBatchTabEnabled() {
        return configOptionApplicationController.getBooleanValueByKey(
                "Pharmacy Item Details Section - Display Batch Tab", true);
    }

    public void createInstitutionSale() {
        List<Institution> insList = getCompany();
        institutionSales = new ArrayList<>();
        grantSaleQty = 0;
        grantSaleValue = 0;

        Map<Institution, InstitutionSale> saleMap = new LinkedHashMap<>();
        for (Institution ins : insList) {
            InstitutionSale is = new InstitutionSale();
            is.setInstitution(ins);
            is.setDepartmentSales(new ArrayList<>());
            saleMap.put(ins, is);
        }

        List<Object[]> results = calDepartmentSalesAllInstitutions(insList);

        for (Object[] obj : results) {
            Institution ins = (Institution) obj[0];
            Department dep = (Department) obj[1];

            // Safe casting for val - handle BigDecimal from SUM() function
            Object valObj = obj[2];
            double val = 0.0;
            if (valObj instanceof BigDecimal) {
                val = ((BigDecimal) valObj).doubleValue();
            } else if (valObj instanceof Double) {
                val = (Double) valObj;
            } else if (valObj instanceof Number) {
                val = ((Number) valObj).doubleValue();
            }

            // Safe casting for qty - handle BigDecimal from SUM() function
            Object qtyObj = obj[3];
            double qty = 0.0;
            if (qtyObj instanceof BigDecimal) {
                qty = ((BigDecimal) qtyObj).doubleValue();
            } else if (qtyObj instanceof Double) {
                qty = (Double) qtyObj;
            } else if (qtyObj instanceof Number) {
                qty = ((Number) qtyObj).doubleValue();
            }

            InstitutionSale insSale = saleMap.get(ins);
            if (insSale == null) {
                insSale = new InstitutionSale();
                insSale.setInstitution(ins);
                insSale.setDepartmentSales(new ArrayList<>());
                saleMap.put(ins, insSale);
            }

            DepartmentSale dSale = new DepartmentSale();
            dSale.setDepartment(dep);
            dSale.setSaleValue(val);
            dSale.setSaleQty(qty);
            insSale.getDepartmentSales().add(dSale);

            insSale.setInstitutionValue(insSale.getInstitutionValue() + val);
            insSale.setInstitutionQty(insSale.getInstitutionQty() + qty);

            grantSaleValue += val;
            grantSaleQty += qty;
        }

        for (Institution ins : insList) {
            InstitutionSale is = saleMap.get(ins);
            if (is != null && (is.getInstitutionQty() != 0 || is.getInstitutionValue() != 0)) {
                institutionSales.add(is);
            }
        }
    }

    public void createInstitutionWholeSale() {
        List<Institution> insList = getCompany();

        institutionWholeSales = new ArrayList<>();
        grantWholeSaleQty = 0;
        grantWholeSaleValue = 0;

        for (Institution ins : insList) {
            InstitutionSale newTable = new InstitutionSale();
            List<DepartmentSale> list = new ArrayList<>();
            double totalValue = 0;
            double totalQty = 0;
            List<Object[]> objs = calDepartmentWholeSale(ins);

            for (Object[] obj : objs) {
                DepartmentSale r = new DepartmentSale();
                r.setDepartment((Department) obj[0]);

                // Safe casting for saleValue - handle BigDecimal from SUM() function
                double saleValue = 0.0;
                if (obj[1] instanceof BigDecimal) {
                    saleValue = ((BigDecimal) obj[1]).doubleValue();
                } else if (obj[1] instanceof Number) {
                    saleValue = ((Number) obj[1]).doubleValue();
                }
                r.setSaleValue(saleValue);

                // Safe casting for saleQty - handle BigDecimal from SUM() function
                double saleQty = 0.0;
                if (obj[2] instanceof BigDecimal) {
                    saleQty = ((BigDecimal) obj[2]).doubleValue();
                } else if (obj[2] instanceof Number) {
                    saleQty = ((Number) obj[2]).doubleValue();
                }
                r.setSaleQty(saleQty);
                list.add(r);
                //Total Institution Stock
                totalValue += r.getSaleValue();
                totalQty += r.getSaleQty();
                grantWholeSaleValue += r.getSaleValue();
                grantWholeSaleQty += r.getSaleQty();

            }

            if (totalQty != 0 || totalValue != 0) {
                newTable.setDepartmentSales(list);
                newTable.setInstitution(ins);
                newTable.setInstitutionQty(totalQty);
                newTable.setInstitutionValue(totalValue);

                institutionWholeSales.add(newTable);

            }
        }

    }

    public double getGrantBhtIssueQty() {
        return grantBhtIssueQty;
    }

    public void setGrantBhtIssueQty(double grantBhtIssueQty) {
        this.grantBhtIssueQty = grantBhtIssueQty;
    }

    public double getGrantBhtValue() {
        return grantBhtValue;
    }

    public void setGrantBhtValue(double grantBhtValue) {
        this.grantBhtValue = grantBhtValue;
    }

    public List<InstitutionSale> getInstitutionBhtIssue() {
        return institutionBhtIssue;
    }

    public void setInstitutionBhtIssue(List<InstitutionSale> institutionBhtIssue) {
        this.institutionBhtIssue = institutionBhtIssue;
    }

    public List<DepartmentSaleIssueDTO> getDepartmentSaleIssueDtos() {
        return departmentSaleIssueDtos;
    }

    public void setDepartmentSaleIssueDtos(List<DepartmentSaleIssueDTO> departmentSaleIssueDtos) {
        this.departmentSaleIssueDtos = departmentSaleIssueDtos;
    }

    public double getGrantDepartmentSaleIssueTotalQty() {
        return grantDepartmentSaleIssueTotalQty;
    }

    public void setGrantDepartmentSaleIssueTotalQty(double grantDepartmentSaleIssueTotalQty) {
        this.grantDepartmentSaleIssueTotalQty = grantDepartmentSaleIssueTotalQty;
    }

    public void createInstitutionBhtIssue() {
        List<Institution> insList = getCompany();

        institutionBhtIssue = new ArrayList<>();
        grantBhtIssueQty = 0;
        grantBhtValue = 0;

        for (Institution ins : insList) {
            InstitutionSale newTable = new InstitutionSale();
            List<DepartmentSale> list = new ArrayList<>();
            double totalValue = 0;
            double totalQty = 0;
            List<Object[]> objs = calDepartmentBhtIssue(ins, Arrays.asList(
                    BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE,
                    BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION,
                    BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_RETURN,
                    BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE,
                    BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_CANCELLATION,
                    BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_RETURN,
                    BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD,
                    BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION,
                    BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_RETURN
            ));

            for (Object[] obj : objs) {
                DepartmentSale r = new DepartmentSale();
                r.setDepartment((Department) obj[0]);

                // Safe casting for saleValue - handle BigDecimal from SUM() function
                double saleValue = 0.0;
                if (obj[1] instanceof BigDecimal) {
                    saleValue = ((BigDecimal) obj[1]).doubleValue();
                } else if (obj[1] instanceof Number) {
                    saleValue = ((Number) obj[1]).doubleValue();
                }
                r.setSaleValue(saleValue);

                // Safe casting for saleQty - handle BigDecimal from SUM() function.
                // PBI qty is negative for outgoing issues; revert sign for display
                // so the BHT Issue tab/block shows positive issued quantities.
                double saleQty = 0.0;
                if (obj[2] instanceof BigDecimal) {
                    saleQty = -((BigDecimal) obj[2]).doubleValue();
                } else if (obj[2] instanceof Number) {
                    saleQty = -((Number) obj[2]).doubleValue();
                }
                r.setSaleQty(saleQty);
                list.add(r);
                //Total Institution Stock
                totalValue += r.getSaleValue();
                totalQty += saleQty;
                grantBhtValue += r.getSaleValue();
                grantBhtIssueQty += saleQty;

            }

            if (totalQty != 0 || totalValue != 0) {
                newTable.setDepartmentSales(list);
                newTable.setInstitution(ins);
                newTable.setInstitutionQty(totalQty);
                newTable.setInstitutionValue(totalValue);

                institutionBhtIssue.add(newTable);

            }
        }

    }

    public List<InstitutionStock> getInstitutionStock() {
        return institutionStocks;
    }

    private List<InstitutionSale> institutionSales;
    private List<InstitutionSale> institutionWholeSales;
    private List<InstitutionSale> institutionBhtIssue;
    private List<com.divudi.core.data.dto.PharmacySaleByBillTypeDTO> salesByBillType;
    private List<com.divudi.core.data.dto.PharmacySaleByBillTypeDTO> wholeSaleByBillType;
    private List<com.divudi.core.data.dto.PharmacyDepartmentWiseSaleGroupDTO> departmentWiseSaleGroups;
    private List<com.divudi.core.data.dto.PharmacyTransferIssueByDepartmentDTO> transferIssuesByDepartment;
    private List<com.divudi.core.data.dto.PharmacyTransferReceiveByDepartmentDTO> transferReceivesByDepartment;
    private List<com.divudi.core.data.dto.PharmacyDisposeIssueByDepartmentDTO> disposeIssuesByDepartment;
    private List<DepartmentSaleIssueDTO> departmentSaleIssueDtos;
    private double grantDepartmentSaleIssueTotalQty;

    private List<ConsumptionBillDto> consumptionBillDtos;
    private List<ConsumptionBillItemDto> consumptionBillItemDtos;
    private Map<String, Map<String, List<ConsumptionCategoryItemDto>>> consumptionCategoryDtoMap = new HashMap<>();

    private List<InstitutionSale> institutionTransferIssue;
    private List<InstitutionSale> institutionIssue;

    public List<InstitutionSale> getInstitutionIssue() {
        return institutionIssue;
    }

    public void setInstitutionIssue(List<InstitutionSale> institutionIssue) {
        this.institutionIssue = institutionIssue;
    }

    public List<InstitutionSale> getInstitutionWholeSales() {
        return institutionWholeSales;
    }

    public void setInstitutionWholeSales(List<InstitutionSale> institutionWholeSales) {
        this.institutionWholeSales = institutionWholeSales;
    }

    private List<InstitutionSale> institutionTransferReceive;
    private double grantTransferReceiveQty = 0;
    private double grantTransferReceiveValue = 0;

    public void createInstitutionTransferIssue() {
        List<Institution> insList = getCompany();

        institutionTransferIssue = new ArrayList<>();
        grantTransferIssueQty = 0;
        grantTransferIssueValue = 0;

        for (Institution ins : insList) {
            InstitutionSale newTable = new InstitutionSale();
            List<DepartmentSale> list = new ArrayList<>();
            double totalValue = 0;
            double totalQty = 0;
            List<Object[]> objs = calDepartmentTransferIssue(ins);

            for (Object[] obj : objs) {
                DepartmentSale r = new DepartmentSale();
                r.setDepartment((Department) obj[0]);

                // Safe casting for saleValue - handle BigDecimal from SUM() function
                double saleValue = 0.0;
                if (obj[1] instanceof BigDecimal) {
                    saleValue = ((BigDecimal) obj[1]).doubleValue();
                } else if (obj[1] instanceof Number) {
                    saleValue = ((Number) obj[1]).doubleValue();
                }
                r.setSaleValue(saleValue);

                // Safe casting for saleQty - handle BigDecimal from SUM() function
                double saleQty = 0.0;
                if (obj[2] instanceof BigDecimal) {
                    saleQty = ((BigDecimal) obj[2]).doubleValue();
                } else if (obj[2] instanceof Number) {
                    saleQty = ((Number) obj[2]).doubleValue();
                }
                r.setSaleQty(saleQty);
                list.add(r);
                //Total Institution Stock
                totalValue += r.getSaleValue();
                totalQty += r.getSaleQty();
                grantTransferIssueValue += r.getSaleValue();
                grantTransferIssueQty += r.getSaleQty();

            }

            if (totalQty != 0 || totalValue != 0) {
                newTable.setDepartmentSales(list);
                newTable.setInstitution(ins);
                newTable.setInstitutionQty(totalQty);
                newTable.setInstitutionValue(totalValue);

                institutionTransferIssue.add(newTable);

            }
        }

    }

    public double getGrantIssueQty() {
        return grantIssueQty;
    }

    public void setGrantIssueQty(double grantIssueQty) {
        this.grantIssueQty = grantIssueQty;
    }

    public double getGrantIssueValue() {
        return grantIssueValue;
    }

    public void setGrantIssueValue(double grantIssueValue) {
        this.grantIssueValue = grantIssueValue;
    }

    public void createInstitutionIssue() {
        List<Institution> insList = getCompany();

        institutionIssue = new ArrayList<>();
        grantIssueQty = 0;
        grantIssueValue = 0;

        for (Institution ins : insList) {
            InstitutionSale newTable = new InstitutionSale();
            List<DepartmentSale> list = new ArrayList<>();
            double totalValue = 0;
            double totalQty = 0;
            List<Object[]> objs = calDepartmentIssue(ins);

            for (Object[] obj : objs) {
                DepartmentSale r = new DepartmentSale();
                r.setDepartment((Department) obj[0]);

                // Safe casting for saleValue - handle BigDecimal from SUM() function
                double saleValue = 0.0;
                if (obj[1] instanceof BigDecimal) {
                    saleValue = ((BigDecimal) obj[1]).doubleValue();
                } else if (obj[1] instanceof Number) {
                    saleValue = ((Number) obj[1]).doubleValue();
                }
                r.setSaleValue(saleValue);

                // Safe casting for saleQty - handle BigDecimal from SUM() function
                double saleQty = 0.0;
                if (obj[2] instanceof BigDecimal) {
                    saleQty = ((BigDecimal) obj[2]).doubleValue();
                } else if (obj[2] instanceof Number) {
                    saleQty = ((Number) obj[2]).doubleValue();
                }
                r.setSaleQty(saleQty);
                list.add(r);
                //Total Institution Stock
                totalValue += r.getSaleValue();
                totalQty += r.getSaleQty();
                grantIssueValue += r.getSaleValue();
                grantIssueQty += r.getSaleQty();

            }

            if (totalQty != 0 || totalValue != 0) {
                newTable.setDepartmentSales(list);
                newTable.setInstitution(ins);
                newTable.setInstitutionQty(totalQty);
                newTable.setInstitutionValue(totalValue);

                institutionIssue.add(newTable);

            }
        }

    }

    public void createInstitutionTransferReceive() {
        List<Institution> insList = getCompany();

        institutionTransferReceive = new ArrayList<>();
        grantTransferReceiveQty = 0;
        grantTransferReceiveValue = 0;

        for (Institution ins : insList) {
            InstitutionSale newTable = new InstitutionSale();
            List<DepartmentSale> list = new ArrayList<>();
            double totalValue = 0;
            double totalQty = 0;
            List<Object[]> objs = calDepartmentTransferReceive(ins);

            for (Object[] obj : objs) {
                DepartmentSale r = new DepartmentSale();
                r.setDepartment((Department) obj[0]);

                // Safe casting for saleValue - handle BigDecimal from SUM() function
                double saleValue = 0.0;
                if (obj[1] instanceof BigDecimal) {
                    saleValue = ((BigDecimal) obj[1]).doubleValue();
                } else if (obj[1] instanceof Number) {
                    saleValue = ((Number) obj[1]).doubleValue();
                }
                r.setSaleValue(saleValue);

                // Safe casting for saleQty - handle BigDecimal from SUM() function
                double saleQty = 0.0;
                if (obj[2] instanceof BigDecimal) {
                    saleQty = ((BigDecimal) obj[2]).doubleValue();
                } else if (obj[2] instanceof Number) {
                    saleQty = ((Number) obj[2]).doubleValue();
                }
                r.setSaleQty(saleQty);
                list.add(r);
                //Total Institution Stock
                totalValue += r.getSaleValue();
                totalQty += r.getSaleQty();
                grantTransferReceiveValue += r.getSaleValue();
                grantTransferReceiveQty += r.getSaleQty();

            }

            if (totalQty != 0 || totalValue != 0) {
                newTable.setDepartmentSales(list);
                newTable.setInstitution(ins);
                newTable.setInstitutionQty(totalQty);
                newTable.setInstitutionValue(totalValue);

                institutionTransferReceive.add(newTable);

            }
        }

    }

    public List<BillItem> getGrns() {
        return grns;
    }

    public List<com.divudi.core.data.dto.PendingGrnDisplayDTO> getPendingGrns() {
        return pendingGrns;
    }

    public List<com.divudi.core.data.dto.PharmacyGrnItemDTO> getGrnDtos() {
        return grnDtos;
    }

    public void setGrnDtos(List<com.divudi.core.data.dto.PharmacyGrnItemDTO> grnDtos) {
        this.grnDtos = grnDtos;
    }

    public List<com.divudi.core.data.dto.PharmacyGrnReturnItemDTO> getGrnReturnDtos() {
        return grnReturnDtos;
    }

    public void setGrnReturnDtos(List<com.divudi.core.data.dto.PharmacyGrnReturnItemDTO> grnReturnDtos) {
        this.grnReturnDtos = grnReturnDtos;
    }

    @Deprecated // Use fillDetails
    public void createTable() {
        createInstitutionSale();
        createInstitutionBhtIssue();
        createInstitutionStock();
        createInstitutionTransferIssue();
        createInstitutionIssue();
        createInstitutionTransferReceive();
        createGrnTable();
        createPoTable();
        createDirectPurchaseTable();
        createInstitutionIssue();
    }

    public void createGrnTable() {
        List<Item> relatedAmpAndAmpps = pharmacyService.findRelatedItems(pharmacyItem);
        String jpql = "SELECT new com.divudi.core.data.dto.PharmacyGrnItemDTO("
                + "b.bill.deptId, "
                + "b.bill.department.name, "
                + "b.bill.createdAt, "
                + "b.bill.referenceBill.deptId, "
                + "b.bill.fromInstitution.name, "
                + "b.item.name, "
                + "b.billItemFinanceDetails.quantity, "
                + "b.billItemFinanceDetails.freeQuantity, "
                + "b.pharmaceuticalBillItem.purchaseRate, "
                + "b.billItemFinanceDetails.totalCostRate, "
                + "b.billItemFinanceDetails.retailSaleRate, "
                + "b.billItemFinanceDetails.netTotal) "
                + "FROM BillItem b "
                + "WHERE (b.bill.retired is null or b.bill.retired=false) "
                + "AND b.bill.creater is not null "
                + "AND (b.retired is null or b.retired=false) "
                + "AND b.item IN :relatedAmpAndAmpps "
                + "AND b.bill.department=:dept "
                + "AND b.bill.billTypeAtomic IN :btas "
                + "AND b.createdAt between :frm and :to "
                + "AND b.bill.completed = true "
                + "order by b.id desc";

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.PHARMACY_GRN);
        btas.add(BillTypeAtomic.PHARMACY_GRN_CANCELLED);
        btas.add(BillTypeAtomic.PHARMACY_GRN_WHOLESALE);
        btas.add(BillTypeAtomic.PHARMACY_WHOLESALE_GRN_BILL);
        btas.add(BillTypeAtomic.PHARMACY_WHOLESALE_GRN_BILL_CANCELLED);

        Map<String, Object> params = new HashMap<>();
        params.put("relatedAmpAndAmpps", relatedAmpAndAmpps);
        params.put("dept", sessionController.getDepartment());
        params.put("frm", getFromDate());
        params.put("to", getToDate());
        params.put("btas", btas);

        grnDtos = (List<PharmacyGrnItemDTO>) getBillItemFacade().findLightsByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    @Deprecated // Will remove later when all bill corrected to add bill item finance details
    public void debugGrnReturnData() {

        List<Item> relatedItems = pharmacyService.findRelatedItems(pharmacyItem);

        if (relatedItems == null || relatedItems.isEmpty()) {
            return;
        }

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.PHARMACY_GRN_RETURN);
        btas.add(BillTypeAtomic.PHARMACY_GRN_REFUND);
        btas.add(BillTypeAtomic.PHARMACY_GRN_RETURN_CANCELLATION);

        String jpql = "SELECT b, b.billItemFinanceDetails, b.pharmaceuticalBillItem "
                + "FROM BillItem b "
                + "WHERE type(b.bill)=:class "
                + "AND b.bill.creater IS NOT NULL "
                + "AND b.retired=false "
                + "AND b.item IN :relatedItems "
                + "AND b.bill.billTypeAtomic IN :btas "
                + "AND b.createdAt BETWEEN :frm AND :to "
                + "ORDER BY b.id DESC";

        Map<String, Object> params = new HashMap<>();
        params.put("relatedItems", relatedItems);
        params.put("frm", getFromDate());
        params.put("to", getToDate());
        params.put("class", BilledBill.class);
        params.put("btas", btas);

        List<Object[]> results = getBillItemFacade().findRawResultsByJpql(jpql, params, TemporalType.TIMESTAMP);

        if (results == null || results.isEmpty()) {
            return;
        }

        for (Object[] row : results) {
            BillItem bi = (BillItem) row[0];
            BillItemFinanceDetails fd = (BillItemFinanceDetails) row[1];
            PharmaceuticalBillItem pbi = (PharmaceuticalBillItem) row[2];

        }
    }

    /**
     * Creates a table of GRN return items for the selected pharmacy item. Uses
     * BillItem and PharmaceuticalBillItem fields directly instead of
     * BillItemFinanceDetails because GRN return bills do not have finance
     * details populated.
     */
    public void createGrnReturnTable() {

        List<Item> relatedItems = pharmacyService.findRelatedItems(pharmacyItem);

        if (relatedItems == null || relatedItems.isEmpty()) {
            grnReturnDtos = new ArrayList<>();
            return;
        }

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.PHARMACY_GRN_RETURN); // GRN Return
        btas.add(BillTypeAtomic.PHARMACY_GRN_REFUND); // GRN Return
        btas.add(BillTypeAtomic.PHARMACY_GRN_RETURN_CANCELLATION); // GRN Cancelled
        btas.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND);
        btas.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED);

        String jpql = "SELECT new com.divudi.core.data.dto.PharmacyGrnReturnItemDTO("
                + "bi.bill.deptId, "
                + "bi.bill.department.name, "
                + "bi.bill.createdAt, "
                + "bi.bill.toInstitution.name, "
                + "bi.item.name, "
                + "bi.pharmaceuticalBillItem.qty, "
                + "bi.pharmaceuticalBillItem.freeQty, "
                + "bi.pharmaceuticalBillItem.purchaseRate, "
                + "bi.pharmaceuticalBillItem.retailRate, "
                + "bi.netRate, "
                + "bi.netValue, "
                + "bi.bill.billTypeAtomic "
                + ") "
                + "FROM BillItem bi "
                + "WHERE (bi.bill.retired IS NULL OR bi.bill.retired = FALSE) "
                + "AND (bi.retired IS NULL OR bi.retired = FALSE) "
                + "AND bi.item IN :relatedItems "
                + "AND bi.bill.billTypeAtomic IN :btas "
                + "AND bi.createdAt BETWEEN :frm AND :to "
                + "AND bi.bill.completed = true ";

        Map<String, Object> params = new HashMap<>();
        params.put("relatedItems", relatedItems);
        params.put("frm", getFromDate());
        params.put("to", getToDate());
        params.put("btas", btas);

        boolean pharmacyHistoryListOnlyDepartmentTransactions = configOptionApplicationController.getBooleanValueByKey("Pharmacy History Lists Only Department Transactions for Purchase Orders", true);
        if (pharmacyHistoryListOnlyDepartmentTransactions) {
            params.put("department", getSessionController().getDepartment());
            jpql += "AND bi.bill.department=:department ";
        }

        jpql += "ORDER BY bi.id DESC";
        try {
            grnReturnDtos = (List<PharmacyGrnReturnItemDTO>) getBillItemFacade().findLightsByJpql(jpql, params, TemporalType.TIMESTAMP);
            if (grnReturnDtos != null && !grnReturnDtos.isEmpty()) {
            } else {
            }
        } catch (Exception e) {
            e.printStackTrace();
            grnReturnDtos = new ArrayList<>();
        }

    }

    /**
     * @deprecated Use createDirectPurchaseTableDto() for better performance
     * with DTO-based queries
     */
    @Deprecated
    public void createDirectPurchaseTable() {
        List<Item> relatedItems = pharmacyService.findRelatedItems(pharmacyItem);
        if (relatedItems == null || relatedItems.isEmpty()) {
            directPurchase = new ArrayList<>();
            return;
        }

        // //System.err.println("Getting GRNS : ");
        String sql = "Select b From BillItem b where type(b.bill)=:class and b.bill.creater is not null "
                + " and b.bill.cancelled=false and b.retired=false and b.item IN :relatedItems "
                + " and b.bill.billType=:btp and b.createdAt between :frm and :to order by b.id desc ";
        HashMap hm = new HashMap();
        hm.put("relatedItems", relatedItems);
        hm.put("frm", getFromDate());
        hm.put("to", getToDate());
        hm.put("btp", BillType.PharmacyPurchaseBill);
        hm
                .put("class", BilledBill.class
                );
        directPurchase = getBillItemFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public void createDirectPurchaseTableDto() {
        List<Item> relatedItems = pharmacyService.findRelatedItems(pharmacyItem);
        if (relatedItems == null || relatedItems.isEmpty()) {
            directPurchaseDtos = new ArrayList<>();
            return;
        }

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE);
        btas.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED);
        btas.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND);

//        BillItem b = new BillItem();
//        b.getNetValue();
//        b.getBillItemFinanceDetails().getFreeQuantity();
        String jpql = "SELECT new com.divudi.core.data.dto.PharmacyItemPurchaseDTO("
                + "b.bill.id, "
                + "b.bill.deptId, "
                + "b.bill.fromInstitution.name, "
                + "b.bill.creater.webUserPerson.name, "
                + "b.bill.createdAt, "
                + "b.billItemFinanceDetails.purchaseRate, " //b.getBillItemFinanceDetails().getPurchaseRate();
                + "b.billItemFinanceDetails.costRate, " // b.getBillItemFinanceDetails().getCostRate();
                + "b.billItemFinanceDetails.retailSaleRate, " //  b.getBillItemFinanceDetails().getRetailSaleRate();
                + "b.billItemFinanceDetails.quantity, " //  b.getBillItemFinanceDetails().getQuantity()
                + "b.billItemFinanceDetails.freeQuantity, " // b.getBillItemFinanceDetails().getFreeQuantity();
                + "COALESCE(b.billItemFinanceDetails.netTotal, 0), " // Use BigDecimal netTotal from finance details, handle null for legacy data
                + "b.item.name) " // item name
                + "FROM BillItem b "
                + "WHERE (b.retired IS NULL OR b.retired = FALSE) "
                + "AND b.item IN :relatedItems "
                + "AND b.bill.billTypeAtomic in :btas "
                + "AND b.createdAt BETWEEN :frm AND :to "
                + "AND b.bill.completed = true ";

        boolean pharmacyHistoryListOnlyDepartmentTransactions = configOptionApplicationController.getBooleanValueByKey("Pharmacy History Lists Only Department Transactions for Direct Purchases", true);

        HashMap<String, Object> params = new HashMap<>();
        params.put("relatedItems", relatedItems);
        params.put("frm", getFromDate());
        params.put("to", getToDate());
        if (pharmacyHistoryListOnlyDepartmentTransactions) {
            params.put("department", getSessionController().getDepartment());
            jpql += "AND b.bill.department=:department ";
        }
        params.put("btas", btas);

        jpql += "ORDER BY b.id DESC";

        directPurchaseDtos = (List<PharmacyItemPurchaseDTO>) getBillItemFacade().findLightsByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    public List<BillItem> getPos() {
        return pos;
    }

    /**
     * @deprecated Use createPoTableDto() for DTO-based, efficient queries.
     */
    @Deprecated
    public void createPoTable() {
        List<Item> relatedItems = pharmacyService.findRelatedItems(pharmacyItem);
        if (relatedItems == null || relatedItems.isEmpty()) {
            pos = new ArrayList<>();
            return;
        }

        // //System.err.println("Getting POS : ");
        String sql = "Select b From BillItem b where type(b.bill)=:class and b.bill.creater is not null "
                + " and b.bill.cancelled=false and b.retired=false and b.item IN :relatedItems "
                + " and b.bill.billTypeAtomic=:bta and b.createdAt between :frm and :to order by b.id desc";
        HashMap hm = new HashMap();
        hm.put("relatedItems", relatedItems);
        hm.put("bta", BillTypeAtomic.PHARMACY_ORDER_APPROVAL);
        hm.put("frm", getFromDate());
        hm.put("to", getToDate());
        hm
                .put("class", BilledBill.class
                );
        pos = getBillItemFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

        for (BillItem t : pos) {
            //   t.setPharmaceuticalBillItem(getPoQty(t));
            t.setTotalGrnQty(getGrnQty(t));
        }

    }

    public void createPoTableDto() {
        List<Item> relatedItems = pharmacyService.findRelatedItems(pharmacyItem);
        if (relatedItems == null || relatedItems.isEmpty()) {
            poDtos = new ArrayList<>();
            return;
        }
        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.PHARMACY_ORDER_APPROVAL);

        String jpql = "SELECT new com.divudi.core.data.dto.PharmacyItemPoDTO("
                + "b.bill.id, "
                + "b.bill.deptId, "
                + "b.bill.createdAt, "
                + "b.bill.toInstitution.name, "
                + "b.bill.creater.webUserPerson.name, "
                + "b.item.name, "
                + "b.pharmaceuticalBillItem.qty, "
                + "b.pharmaceuticalBillItem.freeQty, "
                + "b.pharmaceuticalBillItem.completedQty, "
                + "b.pharmaceuticalBillItem.completedFreeQty, "
                + "b.pharmaceuticalBillItem.remainingQty, "
                + "b.pharmaceuticalBillItem.remainingFreeQty "
                + ") "
                + "FROM BillItem b "
                + "WHERE (b.bill.cancelled IS NULL OR b.bill.cancelled = FALSE) "
                + "AND (b.bill.retired IS NULL OR b.bill.retired = FALSE) "
                + "AND (b.retired IS NULL OR b.retired = FALSE) "
                + "AND b.item IN :relatedItems "
                + "AND b.bill.billTypeAtomic in :bta "
                + "AND b.createdAt BETWEEN :frm AND :to ";

        HashMap<String, Object> params = new HashMap<>();
        params.put("relatedItems", relatedItems);
        params.put("bta", btas);
        params.put("frm", getFromDate());
        params.put("to", getToDate());
        boolean pharmacyHistoryListOnlyDepartmentTransactions = configOptionApplicationController.getBooleanValueByKey("Pharmacy History Lists Only Department Transactions for Purchase Orders", true);
        if (pharmacyHistoryListOnlyDepartmentTransactions) {
            params.put("department", getSessionController().getDepartment());
            jpql += "AND b.bill.department=:department ";
        }
        jpql += "ORDER BY b.id DESC";
        poDtos = (List<com.divudi.core.data.dto.PharmacyItemPoDTO>) getBillItemFacade().findLightsByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    /**
     * Creates the list of pending Purchase Orders (POs) that have not been
     * fulfilled or cancelled. These are orders that are still waiting for goods
     * to be received via GRN.
     */
    public void createPendingPoDto() {
        long startTime = System.currentTimeMillis();
        List<Item> relatedItems = null;
        try {
            relatedItems = pharmacyService.findRelatedItems(pharmacyItem);
        } catch (Exception e) {
            relatedItems = new ArrayList<>();
            relatedItems.add(pharmacyItem); // Fallback to just the current item
        }
        long relatedItemsTime = System.currentTimeMillis() - startTime;

        // If finding related items is taking too long (>1 second), use a simpler approach
        if (relatedItemsTime > 1000) {
            relatedItems = new ArrayList<>();
            relatedItems.add(pharmacyItem);
        }

        if (relatedItems == null || relatedItems.isEmpty()) {
            pendingPoDtos = new ArrayList<>();
            return;
        }

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.PHARMACY_ORDER);

        String jpql = "SELECT new com.divudi.core.data.dto.PharmacyItemPoDTO("
                + "b.bill.id, "
                + "b.bill.deptId, "
                + "b.bill.createdAt, "
                + "b.bill.toInstitution.name, "
                + "b.bill.creater.webUserPerson.name, "
                + "b.item.name, "
                + "b.pharmaceuticalBillItem.qty, "
                + "b.pharmaceuticalBillItem.freeQty, "
                + "b.pharmaceuticalBillItem.completedQty, "
                + "b.pharmaceuticalBillItem.completedFreeQty "
                + ") "
                + "FROM BillItem b "
                + "WHERE (b.bill.cancelled IS NULL OR b.bill.cancelled = FALSE) "
                + "AND (b.bill.retired IS NULL OR b.bill.retired = FALSE) "
                + "AND (b.retired IS NULL OR b.retired = FALSE) "
                + "AND b.item IN :relatedItems "
                + "AND b.bill.billTypeAtomic in :bta "
                + "AND b.bill.referenceBill  IS NULL  "
                + "AND b.createdAt BETWEEN :frm AND :to ";

        HashMap<String, Object> params = new HashMap<>();
        params.put("relatedItems", relatedItems);
        params.put("bta", btas);
        params.put("frm", getFromDate());
        params.put("to", getToDate());
        startTime = System.currentTimeMillis();
        boolean pharmacyHistoryListOnlyDepartmentTransactions = configOptionApplicationController.getBooleanValueByKey("Pharmacy History Lists Only Department Transactions for Purchase Orders", true);

        if (pharmacyHistoryListOnlyDepartmentTransactions) {
            params.put("department", getSessionController().getDepartment());
            jpql += "AND b.bill.department=:department ";
        }
        jpql += "ORDER BY b.id DESC";
        startTime = System.currentTimeMillis();
        try {
            // Add reasonable limit to prevent hanging on large datasets
            pendingPoDtos = (List<com.divudi.core.data.dto.PharmacyItemPoDTO>) getBillItemFacade().findLightsByJpql(jpql, params, TemporalType.TIMESTAMP, 1000);
            long queryTime = System.currentTimeMillis() - startTime;
        } catch (Exception e) {
            long queryTime = System.currentTimeMillis() - startTime;
            pendingPoDtos = new ArrayList<>();
            e.printStackTrace();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyItemPoDTO> getPoDtos() {
        return poDtos;
    }

    public void setPoDtos(List<com.divudi.core.data.dto.PharmacyItemPoDTO> poDtos) {
        this.poDtos = poDtos;
    }

    /**
     * Creates the list of pending Goods Receipt Notes (GRNs) that have been
     * created but not yet approved. These are GRNs where checked = false or
     * null (not yet approved by management).
     */
    public void createPendingGrnTable() {
        long startTime = System.currentTimeMillis();
        List<Item> relatedItems = null;
        try {
            relatedItems = pharmacyService.findRelatedItems(pharmacyItem);
        } catch (Exception e) {
            relatedItems = new ArrayList<>();
            relatedItems.add(pharmacyItem); // Fallback to just the current item
        }
        long relatedItemsTime = System.currentTimeMillis() - startTime;

        // If finding related items is taking too long (>1 second), use a simpler approach
        if (relatedItemsTime > 1000) {
            relatedItems = new ArrayList<>();
            relatedItems.add(pharmacyItem);
        }

        if (relatedItems == null || relatedItems.isEmpty()) {
            pendingGrns = new ArrayList<>();
            return;
        }

        // Query for actual GRNs that are created but not yet approved
        // PHARMACY_GRN_PRE: Saved but not finalized
        // PHARMACY_GRN: Finalized but awaiting approval (when manage costing is true)
        // PERFORMANCE FIX: Simplified WHERE conditions and added limit
        // Scalar projection: the Pending GRN views must not lazy-load associations per row.
        // Nullable associations use explicit LEFT JOINs so rows without them are not dropped.
        String jpql = "SELECT new com.divudi.core.data.dto.PendingGrnDisplayDTO("
                + "b.deptId, b.createdAt, COALESCE(fi.name, ''), COALESCE(d.name, ''), COALESCE(rb.deptId, ''), "
                + "b.billTypeAtomic, it.name, pbi.qty, pbi.freeQty) "
                + "FROM BillItem bi "
                + "JOIN bi.bill b "
                + "JOIN bi.item it "
                + "LEFT JOIN bi.pharmaceuticalBillItem pbi "
                + "LEFT JOIN b.fromInstitution fi "
                + "LEFT JOIN b.department d "
                + "LEFT JOIN b.referenceBill rb "
                + "WHERE b.retired = false "
                + "AND bi.retired = false "
                + "AND b.cancelled = false "
                + "AND (b.checked IS NULL OR b.checked = false) "
                + "AND bi.item IN :relatedItems "
                + "AND b.billTypeAtomic IN :btaList "
                + "AND b.createdAt BETWEEN :frm AND :to ";

        Map<String, Object> params = new HashMap<>();
        params.put("relatedItems", relatedItems);
        params.put("btaList", Arrays.asList(BillTypeAtomic.PHARMACY_GRN_PRE, BillTypeAtomic.PHARMACY_GRN));
        params.put("frm", getFromDate());
        params.put("to", getToDate());

        boolean pharmacyHistoryListOnlyDepartmentTransactions = configOptionApplicationController.getBooleanValueByKey("Pharmacy History Lists Only Department Transactions for Purchase Orders", true);
        if (pharmacyHistoryListOnlyDepartmentTransactions) {
            params.put("department", getSessionController().getDepartment());
            jpql += "AND b.department=:department ";
        }

        jpql += " ORDER BY b.createdAt DESC ";

        startTime = System.currentTimeMillis();
        try {
            // Add reasonable limit to prevent hanging on large datasets
            pendingGrns = (List<com.divudi.core.data.dto.PendingGrnDisplayDTO>) getBillItemFacade().findLightsByJpql(jpql, params, TemporalType.TIMESTAMP, 1000);
            long queryTime = System.currentTimeMillis() - startTime;
        } catch (Exception e) {
            long queryTime = System.currentTimeMillis() - startTime;
            pendingGrns = new ArrayList<>();
            e.printStackTrace();
        }
    }

    private double getGrnQty(BillItem b) {
        String sql = "Select sum(b.pharmaceuticalBillItem.qty) From BillItem b where b.retired=false and b.creater is not null"
                + " and b.bill.cancelled=false and b.bill.billType=:btp and "
                + " b.referanceBillItem=:ref";
        HashMap hm = new HashMap();
        hm.put("ref", b);
        hm.put("btp", BillType.PharmacyGrnBill);
        double value = getBillFacade().findDoubleByJpql(sql, hm);
        return value;
    }

    public void generateGrnReport() {
        resetFields();

        // Each option covers a purchase type together with its own reversals, so the
        // period total nets correctly: a cancellation is counted in the period its
        // cancellation bill was made, whether the original GRN / Direct Purchase falls
        // inside the period or before the From date. Issue #24107.
        boolean allTypes = purchaseType == null || purchaseType.trim().isEmpty();
        List<BillTypeAtomic> bta = new ArrayList<>();
        if (allTypes || "grn".equals(purchaseType)) {
            bta.add(BillTypeAtomic.PHARMACY_GRN);
            bta.add(BillTypeAtomic.PHARMACY_GRN_CANCELLED);
        }
        if (allTypes || "direct".equals(purchaseType)) {
            bta.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE);
            bta.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED);
        }
        if (allTypes || "grnReturn".equals(purchaseType)) {
            bta.add(BillTypeAtomic.PHARMACY_GRN_RETURN);
            // Deprecated legacy GRN return type, still present in older databases.
            bta.add(BillTypeAtomic.PHARMACY_GRN_REFUND);
        }
        if (allTypes || "directReturn".equals(purchaseType)) {
            bta.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND);
        }

        bills = new ArrayList<>();

        // Returns count only once approved: unapproved ones never moved stock (issue
        // #24110). GRNs / Direct Purchases count only once they carry a bill number:
        // unnumbered ones are saved drafts that never moved stock. Cancellations and
        // legacy PHARMACY_GRN_REFUND bills (from a flow with no approval step) always count.
        String sql = "SELECT b FROM Bill b "
                + " WHERE b.retired = false"
                + " and b.billTypeAtomic In :btas"
                + " and b.createdAt between :fromDate and :toDate"
                + " and ((b.billTypeAtomic IN :returnBtas AND b.completed = true)"
                + " or (b.billTypeAtomic IN :purchaseBtas AND b.deptId IS NOT NULL)"
                + " or b.billTypeAtomic IN :alwaysIncludedBtas)";

        Map<String, Object> tmp = new HashMap<>();

        tmp.put("btas", bta);
        tmp.put("returnBtas", Arrays.asList(BillTypeAtomic.PHARMACY_GRN_RETURN, BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND));
        tmp.put("purchaseBtas", Arrays.asList(BillTypeAtomic.PHARMACY_GRN, BillTypeAtomic.PHARMACY_DIRECT_PURCHASE));
        tmp.put("alwaysIncludedBtas", Arrays.asList(BillTypeAtomic.PHARMACY_GRN_CANCELLED, BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED, BillTypeAtomic.PHARMACY_GRN_REFUND));
        tmp.put("fromDate", getFromDate());
        tmp.put("toDate", getToDate());

        if (institution != null) {
            sql += " and b.institution = :fIns";
            tmp.put("fIns", institution);
        }

        if (site != null) {
            sql += " and b.department.site = :site";
            tmp.put("site", site);
        }

        if (dept != null) {
            sql += " and b.department = :dept";
            tmp.put("dept", dept);
        }

        if (paymentMethod != null) {
            sql += " and b.paymentMethod = :pm";
            tmp.put("pm", paymentMethod);
        }

        if (fromInstitution != null) {
            sql += " AND (b.fromInstitution = :supplier OR (b.billTypeAtomic IN :refundBtas AND b.toInstitution = :supplier))";
            tmp.put("supplier", fromInstitution);
            List<BillTypeAtomic> refundBtas = new ArrayList<>();
            refundBtas.add(BillTypeAtomic.PHARMACY_GRN_RETURN);
            refundBtas.add(BillTypeAtomic.PHARMACY_GRN_REFUND);
            refundBtas.add(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND);
            tmp.put("refundBtas", refundBtas);
        }

        if (amp != null) {
            item = amp;
            sql += " AND EXISTS (SELECT bi FROM b.billItems bi WHERE bi.item = :itm)";
            tmp.put("itm", item);
        }

        if (category != null) {
            sql += " AND EXISTS (SELECT bi FROM b.billItems bi WHERE bi.item.category = :category)";
            tmp.put("category", category);
        }

        if (dosageForm != null) {
            sql += " AND EXISTS (SELECT bi FROM b.billItems bi WHERE bi.item.dosageForm = :df)";
            tmp.put("df", dosageForm);
        }

        if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
            sql += " AND b.departmentType IN :departmentTypes";
            tmp.put("departmentTypes", selectedDepartmentTypes);
        }

        if (toDepartment != null) {
            sql += " AND b.toDepartment = :toDepartment";
            tmp.put("toDepartment", toDepartment);
        }

        sql += " order by b.id desc";

        try {
            bills = getBillFacade().findByJpql(sql, tmp, TemporalType.TIMESTAMP);
        } catch (Exception e) {
            JsfUtil.addErrorMessage(e, " Something Went Worng!");
        }

        loadGrnStockAmounts();
    }

    /**
     * Batch-computes the "Stock Amount" (value at purchase rate) for each bill
     * currently loaded into {@link #bills}, summed from BillItemFinanceDetails.
     * <p>
     * Bill-level BillFinanceDetails.totalPurchaseValue is only populated via the
     * GRN Costing workflow (see GrnCostingController) or the GRN BFD backfill
     * service, so most GRNs never carry an aggregate on the bill itself. Summing
     * from the line-level finance details (already populated at GRN receipt time
     * for every bill item) avoids depending on that separate workflow having run.
     * See issue #23170.
     */
    private void loadGrnStockAmounts() {
        grnStockAmountsByBillId = new HashMap<>();
        if (bills == null || bills.isEmpty()) {
            return;
        }
        List<Long> billIds = new ArrayList<>();
        for (Bill b : bills) {
            if (b.getId() != null) {
                billIds.add(b.getId());
            }
        }
        if (billIds.isEmpty()) {
            return;
        }
        String stockAmountJpql = "SELECT bi.bill.id, SUM(bi.billItemFinanceDetails.valueAtPurchaseRate) "
                + " FROM BillItem bi "
                + " WHERE bi.bill.id IN :billIds AND bi.retired = false "
                + " GROUP BY bi.bill.id";
        Map<String, Object> stockAmountParams = new HashMap<>();
        stockAmountParams.put("billIds", billIds);
        try {
            List<Object[]> rows = getBillItemFacade().findObjectsArrayByJpql(stockAmountJpql, stockAmountParams, TemporalType.TIMESTAMP);
            if (rows != null) {
                for (Object[] row : rows) {
                    if (row[0] != null && row[1] != null) {
                        grnStockAmountsByBillId.put((Long) row[0], (BigDecimal) row[1]);
                    }
                }
            }
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error computing GRN stock amounts", e);
        }
    }

    /**
     * "Stock Amount" for a single bill row on the GRN Summary Report — see
     * {@link #loadGrnStockAmounts()}. Falls back to zero when nothing was
     * posted to stock (e.g. cancelled bills with no surviving bill items).
     */
    public BigDecimal getGrnStockAmount(Bill bill) {
        if (bill == null || bill.getId() == null || grnStockAmountsByBillId == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal amt = grnStockAmountsByBillId.get(bill.getId());
        return amt != null ? amt.abs().multiply(BigDecimal.valueOf(grnSummarySign(bill))) : BigDecimal.ZERO;
    }

    /**
     * Display sign of a GRN Summary Report row, decided by bill type rather than
     * by the stored sign of the bill's values. Stored signs are not consistent
     * across the legacy and workflow return screens: a GRN Return's netTotal can
     * be stored either positive or negative. Receipts (GRN, Direct Purchase)
     * read positive; cancellations and returns read negative, since they reverse
     * the purchase and stock value. See issues #24107 and #24108.
     */
    private int grnSummarySign(Bill bill) {
        if (bill == null || bill.getBillTypeAtomic() == null) {
            return 1;
        }
        switch (bill.getBillTypeAtomic()) {
            case PHARMACY_GRN_CANCELLED:
            case PHARMACY_DIRECT_PURCHASE_CANCELLED:
            case PHARMACY_GRN_RETURN:
            case PHARMACY_GRN_REFUND:
            case PHARMACY_DIRECT_PURCHASE_REFUND:
                return -1;
            default:
                return 1;
        }
    }

    private String grnSummaryPurchaseTypeLabel() {
        if (purchaseType == null || purchaseType.trim().isEmpty()) {
            return "All Types";
        }
        switch (purchaseType) {
            case "grn":
                return "GRN";
            case "direct":
                return "Direct Purchase";
            case "grnReturn":
                return "GRN Return";
            case "directReturn":
                return "Direct Purchase Return";
            default:
                return "All Types";
        }
    }

    /**
     * "Amount" column of the GRN Summary Report: the bill's net total, signed by
     * {@link #grnSummarySign(Bill)}. See issues #23604 and #24108.
     */
    public double getGrnDisplayAmount(Bill bill) {
        // "+ 0.0" normalises -0.0 so a zero value never renders as "-0.00".
        return bill == null ? 0.0 : grnSummarySign(bill) * Math.abs(bill.getNetTotal()) + 0.0;
    }

    /**
     * "Dis. Amount" column of the GRN Summary Report, signed the same way as
     * {@link #getGrnDisplayAmount(Bill)} so the column totals net correctly.
     */
    public double getGrnDisplayDiscount(Bill bill) {
        return bill == null ? 0.0 : grnSummarySign(bill) * Math.abs(bill.getDiscount()) + 0.0;
    }

    /**
     * Footer totals of the GRN Summary Report: the sums of the displayed row
     * values, so a footer always equals the rows above it. Issue #24107.
     */
    public double getGrnSummaryTotalAmount() {
        double total = 0.0;
        if (bills != null) {
            for (Bill bill : bills) {
                total += getGrnDisplayAmount(bill);
            }
        }
        return total;
    }

    public double getGrnSummaryTotalDiscount() {
        double total = 0.0;
        if (bills != null) {
            for (Bill bill : bills) {
                total += getGrnDisplayDiscount(bill);
            }
        }
        return total;
    }

    public BigDecimal getGrnSummaryTotalStockAmount() {
        BigDecimal total = BigDecimal.ZERO;
        if (bills != null) {
            for (Bill bill : bills) {
                total = total.add(getGrnStockAmount(bill));
            }
        }
        return total;
    }

    /**
     * Display-only magnitude of the "PO Sub Total" column on the GRN Summary
     * Report's Print view ({@code grn_summary_view.xhtml}) — mirrors
     * {@link #calculateTotalPOAmount()}'s per-row branching so the logic stays
     * identical, only the sign shown to the user changes. See issue #23604.
     */
    public double getGrnSummaryPrintPoSubTotal(Bill bill) {
        if (bill == null) {
            return 0.0;
        }
        BillTypeAtomic bta = bill.getBillTypeAtomic();
        double value;
        if (bta != null && (bta.equals(BillTypeAtomic.PHARMACY_GRN_CANCELLED) || bta.equals(BillTypeAtomic.PHARMACY_GRN_RETURN)
                || bta.equals(BillTypeAtomic.PHARMACY_GRN_REFUND))) {
            value = -1 * (bill.getReferenceBill() != null ? bill.getReferenceBill().getNetTotal() : 0);
        } else if (bta != null && (bta.equals(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED) || bta.equals(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND))) {
            value = -1 * bill.getNetTotal();
        } else if (bta != null && bta.equals(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE)) {
            value = bill.getNetTotal();
        } else {
            value = bill.getReferenceBill() != null ? bill.getReferenceBill().getNetTotal() : 0;
        }
        return Math.abs(value);
    }

    /**
     * Display-only sign-flip of the "GRN Sub Total" column on the GRN Summary
     * Report's Print view ({@code grn_summary_view.xhtml}) — same field and
     * same sign rule as {@link #getGrnDisplayAmount(Bill)}. See issue #23604.
     */
    public double getGrnSummaryPrintGrnSubTotal(Bill bill) {
        return getGrnDisplayAmount(bill);
    }

    /**
     * Display-only "PO Sub Total" footer total — the sum of each row's
     * {@link #getGrnSummaryPrintPoSubTotal(Bill)}, so the footer always
     * matches the values displayed above it. NOT {@code calculateTotalPOAmount()}
     * — that method nets reversals against their own netTotal rather than
     * their referenced bill's, a different (and, for a mixed purchase/refund
     * batch, materially different) calculation. See issue #23604.
     */
    public double getGrnSummaryPrintTotalPOAmount() {
        double total = 0.0;
        for (Bill bill : bills) {
            total += getGrnSummaryPrintPoSubTotal(bill);
        }
        return total;
    }

    /**
     * Display-only sign-flip of the Print view's "GRN Sub Total" footer total
     * — the sum of each row's {@link #getGrnSummaryPrintGrnSubTotal(Bill)}.
     * See issues #23604 and #24108.
     */
    public double getGrnSummaryPrintTotalGrnAmount() {
        return getGrnSummaryTotalAmount();
    }

    public Double calculateTotalGrnAmount() {
        double total = 0.0;

        for (Bill b : bills) {
            total += b.getNetTotal();
        }
        return total;
    }

    public Double calculateTotalPOAmount() {
        double total = 0.0;

        for (Bill b : bills) {
            BillTypeAtomic bta = b.getBillTypeAtomic();
            if (bta != null && (bta.equals(BillTypeAtomic.PHARMACY_GRN_CANCELLED) || bta.equals(BillTypeAtomic.PHARMACY_GRN_RETURN))) {
                total -= b.getNetTotal();
            } else if (bta != null && (bta.equals(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED) || bta.equals(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND))) {
                total -= b.getNetTotal();
            } else if (bta != null && bta.equals(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE)) {
                // Direct purchases have no separate PO, so use the bill's own net total
                total += b.getNetTotal();
            } else {
                total += (b.getReferenceBill() != null ? b.getReferenceBill().getNetTotal() : 0);
            }
        }
        return total;
    }

   public void exportGRNAndDirectPurchaseDetailReportToExcel() {
    if (bills == null || bills.isEmpty()) {
        JsfUtil.addErrorMessage("No data available to export");
        return;
    }

    FacesContext context = FacesContext.getCurrentInstance();
    HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();

    String fileName = "GRN_Detailed_report_" + fromDateFormatted() + "_to_" + toDateFormatted() + ".xlsx";
    response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

    SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());

    Map<String,Object> filters = getFiltersForGRNDetailReport();
    
    try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {

        XSSFSheet sheet = workbook.createSheet("GRN Detail Report");
        int rowIndex = 0;

        if (filters != null && !filters.isEmpty()){
            rowIndex = addMetaDataToExcelSheet(workbook, sheet, rowIndex, "GRN and Direct Purchase Report", filters);
        }
        
        // Add "Generated On" row with current date and time
        Row generatedOnRow = sheet.createRow(rowIndex++);
        CellStyle generatedOnStyle = workbook.createCellStyle();
        XSSFFont generatedOnFont = workbook.createFont();
        generatedOnFont.setBold(true);
        generatedOnStyle.setFont(generatedOnFont);

        Cell generatedLabelCell = generatedOnRow.createCell(0);
        generatedLabelCell.setCellValue("Generated On:");
        generatedLabelCell.setCellStyle(generatedOnStyle);

        Cell generatedValueCell = generatedOnRow.createCell(1);
        generatedValueCell.setCellValue(sdf.format(new Date()));

        // Add an empty row as spacing before the header
        sheet.createRow(rowIndex++);

        Row headerRow = sheet.createRow(rowIndex++);
        headerRow.createCell(0).setCellValue("S. No");
        headerRow.createCell(1).setCellValue("GRN No");
        headerRow.createCell(2).setCellValue("PO No");
        headerRow.createCell(3).setCellValue("Invoice No");
        headerRow.createCell(4).setCellValue("Store Name");
        headerRow.createCell(5).setCellValue("Item Category");
        headerRow.createCell(6).setCellValue("Code");
        headerRow.createCell(7).setCellValue("Item");
        headerRow.createCell(8).setCellValue("Receiving Time");
        headerRow.createCell(9).setCellValue("Qty");
        headerRow.createCell(10).setCellValue("UOM");
        headerRow.createCell(11).setCellValue("Rate");
        headerRow.createCell(12).setCellValue("Batch");
        headerRow.createCell(13).setCellValue("Expiry Date");
        headerRow.createCell(14).setCellValue("Supplier");
        headerRow.createCell(15).setCellValue("MRP");
        headerRow.createCell(16).setCellValue("Discount");
        headerRow.createCell(17).setCellValue("Amount");
        headerRow.createCell(18).setCellValue("Total Amount");
        headerRow.createCell(19).setCellValue("PO Sub Total");
        headerRow.createCell(20).setCellValue("GRN Sub Total");

        int count = 0;
        for (Bill bill : bills) {
            Row emptyRow = sheet.createRow(rowIndex++);
            emptyRow.createCell(0).setCellValue("-");
            emptyRow.createCell(1).setCellValue(bill.getDeptId());
            emptyRow.createCell(2).setCellValue(bill.getReferenceBill()!= null ? bill.getReferenceBill().getDeptId():"-");
            emptyRow.createCell(3).setCellValue(
                    bill.getInvoiceNumber() != null ? bill.getInvoiceNumber()
                    : (bill.getReferenceBill() != null && bill.getReferenceBill().getInvoiceNumber() != null
                    ? bill.getReferenceBill().getInvoiceNumber() : "-"));
            emptyRow.createCell(4).setCellValue("-");
            emptyRow.createCell(5).setCellValue("-");
            emptyRow.createCell(6).setCellValue("-");
            emptyRow.createCell(7).setCellValue("-");
            emptyRow.createCell(8).setCellValue(bill.getCreatedAt() != null ? sdf.format(bill.getCreatedAt()) : "-");
            emptyRow.createCell(9).setCellValue("-");
            emptyRow.createCell(10).setCellValue("-");
            emptyRow.createCell(11).setCellValue("-");
            emptyRow.createCell(12).setCellValue("-");
            emptyRow.createCell(13).setCellValue("-");
            emptyRow.createCell(14).setCellValue(
                    bill.getBillTypeAtomic() != null && bill.getBillTypeAtomic().equals(BillTypeAtomic.PHARMACY_GRN_RETURN)
                    ? (bill.getToInstitution() != null && bill.getToInstitution().getName() != null
                    ? bill.getToInstitution().getName() : "-")
                    : (bill.getFromInstitution() != null && bill.getFromInstitution().getName() != null
                    ? bill.getFromInstitution().getName() : "-"));
            emptyRow.createCell(15).setCellValue("-");
            emptyRow.createCell(16).setCellValue("-");
            emptyRow.createCell(17).setCellValue("-");
            emptyRow.createCell(18).setCellValue("-");
            emptyRow.createCell(19).setCellValue(getGrnSummaryPrintPoSubTotal(bill));
            emptyRow.createCell(20).setCellValue(getGrnSummaryPrintGrnSubTotal(bill));

            for (BillItem billItem : bill.getBillItems()) {
                Row emptyInnerRow = sheet.createRow(rowIndex++);
                count++;
                emptyInnerRow.createCell(0).setCellValue(count);
                emptyInnerRow.createCell(1).setCellValue("-");
                emptyInnerRow.createCell(2).setCellValue("-");
                emptyInnerRow.createCell(3).setCellValue("-");
                emptyInnerRow.createCell(4).setCellValue(
                        (billItem.getBill() != null && billItem.getBill().getToDepartment() != null && billItem.getBill().getToDepartment().getName() != null)
                        ? billItem.getBill().getToDepartment().getName()
                        : (billItem.getBill() != null && billItem.getBill().getReferenceBill() != null
                        && billItem.getBill().getReferenceBill().getToDepartment() != null
                        && billItem.getBill().getReferenceBill().getToDepartment().getName() != null)
                        ? billItem.getBill().getReferenceBill().getToDepartment().getName()
                        : "-");
                emptyInnerRow.createCell(5).setCellValue(
                        (billItem.getItem() != null && billItem.getItem().getCategory() != null
                        && billItem.getItem().getCategory().getName() != null)
                        ? billItem.getItem().getCategory().getName() : "-");
                emptyInnerRow.createCell(6).setCellValue(
                        (billItem.getItem() != null && billItem.getItem().getCode() != null)
                        ? billItem.getItem().getCode() : "-");
                emptyInnerRow.createCell(7).setCellValue(
                        (billItem.getItem() != null && billItem.getItem().getName() != null)
                        ? billItem.getItem().getName() : "-");
                emptyInnerRow.createCell(8).setCellValue("-");
                emptyInnerRow.createCell(9).setCellValue(billItem.getQty());
                emptyInnerRow.createCell(10).setCellValue(
                        (billItem.getItem() != null && billItem.getItem().getMeasurementUnit() != null
                        && billItem.getItem().getMeasurementUnit().getName() != null)
                        ? billItem.getItem().getMeasurementUnit().getName() : "-");
                if (billItem.getPharmaceuticalBillItem() != null) {
                    emptyInnerRow.createCell(11).setCellValue(billItem.getPharmaceuticalBillItem().getPurchaseRate());
                } else {
                    emptyInnerRow.createCell(11).setCellValue("-");
                }
                emptyInnerRow.createCell(12).setCellValue(
                        billItem.getPharmaceuticalBillItem() != null
                        && billItem.getPharmaceuticalBillItem().getItemBatch() != null
                        && billItem.getPharmaceuticalBillItem().getItemBatch().getBatchNo() != null
                        ? billItem.getPharmaceuticalBillItem().getItemBatch().getBatchNo() : "-");
                emptyInnerRow.createCell(13).setCellValue(
                        billItem.getPharmaceuticalBillItem() != null
                        && billItem.getPharmaceuticalBillItem().getItemBatch() != null
                        && billItem.getPharmaceuticalBillItem().getItemBatch().getDateOfExpire() != null
                        ? sdf.format(billItem.getPharmaceuticalBillItem().getItemBatch().getDateOfExpire()) : "-");
                emptyInnerRow.createCell(14).setCellValue("-");
                if (billItem.getPharmaceuticalBillItem() != null) {
                    emptyInnerRow.createCell(15).setCellValue(billItem.getPharmaceuticalBillItem().getRetailRate());
                } else {
                    emptyInnerRow.createCell(15).setCellValue("-");
                }
                emptyInnerRow.createCell(16).setCellValue(billItem.getDiscount());
                emptyInnerRow.createCell(17).setCellValue(billItem.getNetValue());
                emptyInnerRow.createCell(18).setCellValue(getGrnSummaryPrintGrnSubTotal(billItem.getBill()));
                emptyInnerRow.createCell(19).setCellValue("-");
                emptyInnerRow.createCell(20).setCellValue("-");
            }
        }

        // =====================
        // 4️⃣ Footer Row
        // =====================
        Row footerRow = sheet.createRow(rowIndex++);

        sheet.addMergedRegion(new CellRangeAddress(
                footerRow.getRowNum(), footerRow.getRowNum(), 0, 18));

        CellStyle footerStyle = workbook.createCellStyle();
        footerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        footerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        XSSFFont footerFont = workbook.createFont();
        footerFont.setBold(true);
        footerStyle.setFont(footerFont);

        for (int i = 0; i <= 20; i++) {
            footerRow.createCell(i).setCellStyle(footerStyle);
        }

        footerRow.getCell(0).setCellValue("TOTAL");
        footerRow.createCell(19).setCellValue(Math.round(getGrnSummaryPrintTotalPOAmount() * 100.0) / 100.0);
        footerRow.createCell(20).setCellValue(Math.round(getGrnSummaryPrintTotalGrnAmount() * 100.0) / 100.0);
        workbook.write(out);
        context.responseComplete();

    } catch (Exception e) {
        Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating GRN/Direct Purchase detail Excel report", e);
        context.responseComplete();
    }
}

    public double getLastPurchaseRate(Item item) {
        return pharmacyBean.getLastPurchaseRate(item, getSessionController().getDepartment());
    }

    public double getLastRetailRate(Item item) {
        return pharmacyBean.getLastRetailRate(item, getSessionController().getDepartment());
    }
    
    public String fromDateFormatted(){
        String format = sessionController.getApplicationPreference().getLongDateFormat();
        return new SimpleDateFormat(format).format(fromDate).replaceAll("[: /]", "_");
    }

    public String toDateFormatted(){
        String format = sessionController.getApplicationPreference().getLongDateFormat();
        return new SimpleDateFormat(format).format(toDate).replaceAll("[: /]", "_");
    }
    
    public String GRNHeader(){
        Map<String, Object> filters = getFiltersForGRNDetailReport();
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> entry : filters.entrySet()) {
            if (sb.length() > 0) {
                sb.append("   |   ");
            }
            sb.append(entry.getKey()).append(": ").append(entry.getValue());
        }
        return sb.toString();
    }

        private PdfPCell textCell(String text, com.itextpdf.text.Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "-" : text, font));
        cell.setPadding(2f); // smaller padding
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setHorizontalAlignment(Element.ALIGN_LEFT);
        return cell;
    }

    private PdfPCell numCell(Object val, com.itextpdf.text.Font font) {
        String s;
        if (val == null) {
            s = "-";
        } else if (val instanceof Double) {
            s = new java.text.DecimalFormat("#,##0.00").format((Double) val);
        } else if (val instanceof Float) {
            s = new java.text.DecimalFormat("#,##0.00").format((Float) val);
        } else if (val instanceof Long) {
            s = new java.text.DecimalFormat("#,##0").format((Long) val);
        } else if (val instanceof Integer) {
            s = String.valueOf(val);
        } else {
            s = String.valueOf(val);
        }
        PdfPCell cell = new PdfPCell(new Phrase(s, font));
        cell.setPadding(2f);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        return cell;
    }

    private PdfPCell headerCell(String text, com.itextpdf.text.Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "-" : text, font));
        cell.setBackgroundColor(BaseColor.LIGHT_GRAY);
        cell.setPadding(2f);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        return cell;
    }
    public void exportGRNAndDirectPurchaseDetailReportToPDF() {
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();

        String fileName = "GRN_Detailed_report_" + fromDateFormatted() + "_to_" + toDateFormatted() + ".pdf";
        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());

        // ✅ smaller fonts (like your pharmacy report)
        com.itextpdf.text.Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
        com.itextpdf.text.Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7);
        com.itextpdf.text.Font bodyFont   = FontFactory.getFont(FontFactory.HELVETICA, 6);
        com.itextpdf.text.Font footerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";
        
        try (OutputStream out = response.getOutputStream()) {

            // ✅ landscape + small margins (important for 21 columns)
            Document document = new Document(PageSize.A4.rotate(), 10f, 10f, 12f, 12f);
            PdfWriter.getInstance(document, out);
            document.open();

            if (!institutionName.isEmpty()) {
                document.add(new Paragraph(institutionName,
                        FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new Paragraph("GRN and Direct Purchase Report",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            document.add(new Paragraph("Generated On: " + sdf.format(new Date()),
                    FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));
            
            Map<String, Object> filters = getFiltersForGRNDetailReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            PdfPTable table = new PdfPTable(21);
            table.setWidthPercentage(100);
            table.setHeaderRows(1); // ✅ repeat header if table goes to next page

            float[] columnWidths = {2f, 3f, 3f, 3f, 4f, 3f, 3f, 4f, 4f, 3f, 3f, 3f, 3f, 3f, 4f, 3f, 3f, 3f, 4f, 4f, 4f};
            table.setWidths(columnWidths);

            String[] headers = {
                "S. No", "GRN No", "PO No", "Invoice No", "Store Name", "Item Category", "Code", "Item",
                "Receiving Time", "Qty", "UOM", "Rate", "Batch", "Expiry Date", "Supplier", "MRP",
                "Discount", "Amount", "Total Amount", "PO Sub Total", "GRN Sub Total"
            };

            for (String h : headers) {
                table.addCell(headerCell(h, headerFont));
            }

            int count = 0;

            for (Bill bill : bills) {

                // bill-level row (use small fonts + helper cells)
                table.addCell(textCell("-", bodyFont));
                table.addCell(textCell(bill.getDeptId(), bodyFont));
                table.addCell(textCell(bill.getReferenceBill() != null ? bill.getReferenceBill().getDeptId() : "-", bodyFont));

                String inv = bill.getInvoiceNumber() != null ? bill.getInvoiceNumber()
                        : (bill.getReferenceBill() != null ? bill.getReferenceBill().getInvoiceNumber() : "-");
                table.addCell(textCell(inv, bodyFont));

                table.addCell(textCell("-", bodyFont));
                table.addCell(textCell("-", bodyFont));
                table.addCell(textCell("-", bodyFont));
                table.addCell(textCell("-", bodyFont));

                table.addCell(textCell(
                        bill.getCreatedAt() != null
                                ? sdf.format(bill.getCreatedAt())
                                : "-",
                        bodyFont
                ));

                table.addCell(textCell("-", bodyFont));
                table.addCell(textCell("-", bodyFont));
                table.addCell(textCell("-", bodyFont));
                table.addCell(textCell("-", bodyFont));
                table.addCell(textCell("-", bodyFont));

                String supplier =
                        (bill.getBillTypeAtomic() != null && bill.getBillTypeAtomic().equals(BillTypeAtomic.PHARMACY_GRN_RETURN))
                                ? (bill.getToInstitution() != null ? bill.getToInstitution().getName() : "-")
                                : (bill.getFromInstitution() != null ? bill.getFromInstitution().getName() : "-");
                table.addCell(textCell(supplier, bodyFont));

                table.addCell(textCell("-", bodyFont));
                table.addCell(textCell("-", bodyFont));
                table.addCell(textCell("-", bodyFont));
                table.addCell(textCell("-", bodyFont));

                table.addCell(numCell(getGrnSummaryPrintPoSubTotal(bill), bodyFont));
                table.addCell(numCell(getGrnSummaryPrintGrnSubTotal(bill), bodyFont));

                // item-level rows
                for (BillItem billItem : bill.getBillItems()) {
                    count++;

                    table.addCell(numCell(count, bodyFont));
                    table.addCell(textCell("-", bodyFont));
                    table.addCell(textCell("-", bodyFont));
                    table.addCell(textCell("-", bodyFont));

                    table.addCell(textCell(
                            billItem.getBill() != null && billItem.getBill().getToDepartment() != null
                                    ? billItem.getBill().getToDepartment().getName()
                                    : "-",
                            bodyFont
                    ));

                    table.addCell(textCell(
                            billItem.getItem() != null && billItem.getItem().getCategory() != null
                                    ? billItem.getItem().getCategory().getName()
                                    : "-",
                            bodyFont
                    ));

                    table.addCell(textCell(billItem.getItem() != null ? billItem.getItem().getCode() : "-", bodyFont));
                    table.addCell(textCell(billItem.getItem() != null ? billItem.getItem().getName() : "-", bodyFont));

                    table.addCell(textCell("-", bodyFont));
                    table.addCell(numCell(billItem.getQty(), bodyFont));

                    table.addCell(textCell(
                            billItem.getItem() != null && billItem.getItem().getMeasurementUnit() != null
                                    ? billItem.getItem().getMeasurementUnit().getName()
                                    : "-",
                            bodyFont
                    ));

                    table.addCell(numCell(
                            billItem.getPharmaceuticalBillItem() != null
                                    ? billItem.getPharmaceuticalBillItem().getPurchaseRate()
                                    : "-",
                            bodyFont
                    ));

                    table.addCell(textCell(
                            billItem.getPharmaceuticalBillItem() != null
                                    && billItem.getPharmaceuticalBillItem().getItemBatch() != null
                                    ? billItem.getPharmaceuticalBillItem().getItemBatch().getBatchNo()
                                    : "-",
                            bodyFont
                    ));

                    table.addCell(textCell(
                            billItem.getPharmaceuticalBillItem() != null
                                    && billItem.getPharmaceuticalBillItem().getItemBatch() != null
                                    && billItem.getPharmaceuticalBillItem().getItemBatch().getDateOfExpire() != null
                                    ? sdf.format(billItem.getPharmaceuticalBillItem().getItemBatch().getDateOfExpire())
                                    : "-",
                            bodyFont
                    ));

                    table.addCell(textCell("-", bodyFont));

                    table.addCell(numCell(
                            billItem.getPharmaceuticalBillItem() != null ? billItem.getPharmaceuticalBillItem().getRetailRate() : "-",
                            bodyFont
                    ));

                    table.addCell(numCell(billItem.getDiscount(), bodyFont));
                    table.addCell(numCell(billItem.getNetValue(), bodyFont));

                    table.addCell(numCell(
                            billItem.getBill() != null ? getGrnSummaryPrintGrnSubTotal(billItem.getBill()) : null,
                            bodyFont
                    ));

                    table.addCell(textCell("-", bodyFont));
                    table.addCell(textCell("-", bodyFont));
                }
            }

            document.add(table);
            document.add(new Paragraph(" "));

            PdfPTable footerTable = new PdfPTable(2);
            footerTable.setWidthPercentage(100);
            footerTable.setWidths(new float[]{1f, 1f});

            java.text.DecimalFormat amtFmt = new java.text.DecimalFormat("#,##0.00");
            footerTable.addCell(new PdfPCell(new Phrase(
                    "Total PO Amount: " + amtFmt.format(getGrnSummaryPrintTotalPOAmount()),
                    footerFont
            )));
            footerTable.addCell(new PdfPCell(new Phrase(
                    "Total GRN Amount: " + amtFmt.format(getGrnSummaryPrintTotalGrnAmount()),
                    footerFont
            )));

            document.add(footerTable);

            document.close();
            context.responseComplete();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
    public void exportGRNAndDirectPurchaseSummaryReportToPDF(){
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();

        List<Bill> rows = getBills();
        if (rows == null || rows.isEmpty()) {
            JsfUtil.addErrorMessage("No data available to export");
            return;
        }

        String fileName = "GRN_Summary_report_" 
                + fromDateFormatted() + "_to_" + toDateFormatted() + ".pdf";

        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        com.itextpdf.text.Font bodyFontSmall =
                com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 7);
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";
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

           if (!institutionName.isEmpty()) {
                document.add(new Paragraph(institutionName,
                        FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new Paragraph("GRN and Direct Purchase Summary report",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            document.add(new Paragraph("Generated On: " + sdf.format(new Date()),
                    FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));
            
            Map<String, Object> filters = getFiltersForGRNDetailReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(8);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{1f, 3f, 3f, 2f, 3f, 3f, 2f, 2f});

            String[] headers = {
                "S.No", "GRN No.", "PO No.", "Invoice No.", "Receiving Time",
                "Supplier", "PO Sub Total", "GRN Sub Total"
            };

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell =
                        new com.itextpdf.text.pdf.PdfPCell(
                                new com.itextpdf.text.Phrase(header,
                                        com.itextpdf.text.FontFactory.getFont(
                                                com.itextpdf.text.FontFactory.HELVETICA_BOLD, 8)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }
            
            int index = 1;
            for (Bill f : rows) {
                table.addCell(numCell(index++, bodyFontSmall));
                table.addCell(textCell(f.getDeptId(), bodyFontSmall));
                table.addCell(textCell(f.getReferenceBill() != null ? f.getReferenceBill().getDeptId() : "-", bodyFontSmall));
                table.addCell(textCell(f.getInvoiceNumber() == null ? (f.getReferenceBill() != null ? f.getReferenceBill().getInvoiceNumber() : "-") : f.getInvoiceNumber() , bodyFontSmall));
                table.addCell(textCell(
                        f.getCreatedAt() != null ? sdf.format(f.getCreatedAt()) : "-",
                        bodyFontSmall));
                table.addCell(textCell(f.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_GRN_RETURN ? (f.getToInstitution()!= null ? f.getToInstitution().getName() : "-") : (f.getFromInstitution() != null ? f.getFromInstitution().getName() : "-"), bodyFontSmall));
                table.addCell(numCell(getGrnSummaryPrintPoSubTotal(f), bodyFontSmall));
                table.addCell(numCell(getGrnSummaryPrintGrnSubTotal(f), bodyFontSmall));
            }

            com.itextpdf.text.pdf.PdfPCell footerCell =
                    new com.itextpdf.text.pdf.PdfPCell(
                            new com.itextpdf.text.Phrase("Total",
                                    com.itextpdf.text.FontFactory.getFont(
                                            com.itextpdf.text.FontFactory.HELVETICA_BOLD, 10)));
            footerCell.setColspan(6);
            footerCell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            footerCell.setHorizontalAlignment(com.itextpdf.text.Element.ALIGN_CENTER);
            table.addCell(footerCell);

            table.addCell(numCell(getGrnSummaryPrintTotalPOAmount(), bodyFontSmall));
            table.addCell(numCell(getGrnSummaryPrintTotalGrnAmount(), bodyFontSmall));

            document.add(table);

        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating detailed PDF", e);
        } finally {
            if (document != null && document.isOpen()) {
                document.close();
            }
            context.responseComplete();
        }
    }
    
    /**
     * PDF export for the standalone GRN Summary Report page
     * (reports/inventoryReports/grn_summary_report.xhtml). Columns mirror that
     * page's on-screen table exactly and filters are scoped to just the inputs
     * that page actually exposes. See issue #23170.
     * <p>
     * NOT used by the older combined GRN/Direct Purchase report (grn.xhtml) —
     * that page keeps using {@link #exportGRNAndDirectPurchaseSummaryReportToPDF()}
     * unchanged, since its own on-screen "summary" table has a different,
     * narrower column set that method already matches.
     */
    public void exportGRNSummaryReportToPDF() {
        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();

        List<Bill> rows = getBills();
        if (rows == null || rows.isEmpty()) {
            JsfUtil.addErrorMessage("No data available to export");
            return;
        }

        String fileName = "GRN_Summary_Report_"
                + fromDateFormatted() + "_to_" + toDateFormatted() + ".pdf";

        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        SimpleDateFormat sdfDateOnly = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateFormat());
        com.itextpdf.text.Font bodyFontSmall =
                com.itextpdf.text.FontFactory.getFont(com.itextpdf.text.FontFactory.HELVETICA, 6);
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";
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

            if (!institutionName.isEmpty()) {
                document.add(new Paragraph(institutionName,
                        FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new Paragraph("GRN Summary Report",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            document.add(new Paragraph("Generated On: " + sdf.format(new Date()),
                    FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            Map<String, Object> filters = getFiltersForGRNSummaryReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            com.itextpdf.text.pdf.PdfPTable table = new com.itextpdf.text.pdf.PdfPTable(12);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{0.6f, 1.3f, 1.2f, 1.2f, 1.1f, 1.2f, 1.8f, 1.1f, 1f, 1f, 1f, 1.1f});

            String[] headers = {
                "S.No", "GRN No", "Purchase Type", "GRN Date", "Invoice No", "Invoice Date",
                "Vendor Name", "Payment Mode", "Amount", "Dis. Amount", "Stock Amount", "Status"
            };

            for (String header : headers) {
                com.itextpdf.text.pdf.PdfPCell cell =
                        new com.itextpdf.text.pdf.PdfPCell(
                                new com.itextpdf.text.Phrase(header,
                                        com.itextpdf.text.FontFactory.getFont(
                                                com.itextpdf.text.FontFactory.HELVETICA_BOLD, 7)));
                cell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }

            int index = 1;
            for (Bill f : rows) {
                BigDecimal stockAmount = getGrnStockAmount(f);

                table.addCell(numCell(index++, bodyFontSmall));
                table.addCell(textCell(f.getDeptId(), bodyFontSmall));
                table.addCell(textCell(f.getBillTypeAtomic() != null ? f.getBillTypeAtomic().getLabel() : "-", bodyFontSmall));
                table.addCell(textCell(f.getCreatedAt() != null ? sdfDateOnly.format(f.getCreatedAt()) : "-", bodyFontSmall));
                table.addCell(textCell(f.getInvoiceNumber(), bodyFontSmall));
                table.addCell(textCell(f.getInvoiceDate() != null ? sdfDateOnly.format(f.getInvoiceDate()) : "-", bodyFontSmall));
                table.addCell(textCell((f.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_GRN_RETURN || f.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_GRN_REFUND
                        || f.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND)
                        ? (f.getToInstitution() != null ? f.getToInstitution().getName() : "-")
                        : (f.getFromInstitution() != null ? f.getFromInstitution().getName() : "-"), bodyFontSmall));
                table.addCell(textCell(f.getPaymentMethod() != null ? f.getPaymentMethod().getLabel() : "-", bodyFontSmall));
                table.addCell(numCell(getGrnDisplayAmount(f), bodyFontSmall));
                table.addCell(numCell(getGrnDisplayDiscount(f), bodyFontSmall));
                table.addCell(numCell(stockAmount.doubleValue(), bodyFontSmall));
                table.addCell(textCell(grnSummaryStatusLabel(f), bodyFontSmall));
            }

            com.itextpdf.text.pdf.PdfPCell footerCell =
                    new com.itextpdf.text.pdf.PdfPCell(
                            new com.itextpdf.text.Phrase("Total",
                                    com.itextpdf.text.FontFactory.getFont(
                                            com.itextpdf.text.FontFactory.HELVETICA_BOLD, 8)));
            footerCell.setColspan(8);
            footerCell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            footerCell.setHorizontalAlignment(com.itextpdf.text.Element.ALIGN_CENTER);
            table.addCell(footerCell);

            table.addCell(numCell(getGrnSummaryTotalAmount(), bodyFontSmall));
            table.addCell(numCell(getGrnSummaryTotalDiscount(), bodyFontSmall));
            table.addCell(numCell(getGrnSummaryTotalStockAmount().doubleValue(), bodyFontSmall));
            com.itextpdf.text.pdf.PdfPCell blankStatusFooterCell = new com.itextpdf.text.pdf.PdfPCell(new com.itextpdf.text.Phrase(""));
            blankStatusFooterCell.setBackgroundColor(com.itextpdf.text.BaseColor.LIGHT_GRAY);
            table.addCell(blankStatusFooterCell);

            document.add(table);

        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error generating GRN Summary Report PDF", e);
        } finally {
            if (document != null && document.isOpen()) {
                document.close();
            }
            context.responseComplete();
        }
    }

    /**
     * "Status" column of the GRN Summary Report, shared by the on-screen table
     * (grn_summary_report.xhtml) and the PDF export so both always match.
     */
    public String grnSummaryStatusLabel(Bill bill) {
        if (bill == null || bill.getBillTypeAtomic() == null) {
            return "-";
        }
        BillTypeAtomic bta = bill.getBillTypeAtomic();
        if (bta == BillTypeAtomic.PHARMACY_GRN_CANCELLED || bta == BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED) {
            return "Cancelled";
        }
        if (bta == BillTypeAtomic.PHARMACY_GRN_RETURN || bta == BillTypeAtomic.PHARMACY_GRN_REFUND
                || bta == BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND) {
            return "Returned";
        }
        if (bta == BillTypeAtomic.PHARMACY_GRN || bta == BillTypeAtomic.PHARMACY_DIRECT_PURCHASE) {
            // Only numbered (received) GRNs / Direct Purchases reach this report, see
            // generateGrnReport(). A later cancellation is listed as its own negative
            // row, so the original and its cancellation net to zero. Issue #24107.
            return bill.isCancelled() ? "Approved (Cancelled)" : "Approved";
        }
        return "-";
    }

    // PostProcessor for grn and direct purchase summary report excel export
    public void postProcessGRNAndDirectPurchaseReportExcel(Object document) {
        postProcessGRNAndDirectPurchaseReportExcel(document, "GRN and Direct Purchase Report", getFiltersForGRNDetailReport());
    }

    public void postProcessGRNSummaryReportExcel(Object document) {
        postProcessGRNAndDirectPurchaseReportExcel(document, "GRN Summary Report", getFiltersForGRNSummaryReport());
    }

    private void postProcessGRNAndDirectPurchaseReportExcel(Object document, String reportTitle, Map<String, Object> filters) {
        if (document == null) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Document is null in postProcessBillWiseItemMovementReportExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, reportTitle);

        // Reserve exactly enough rows for the metadata block below: institution row +
        // title row + ceil(filterCount / 3) filter rows (addMetaDataToExcelSheet packs
        // 3 label/value pairs per row) + 1 blank spacer row (reused as the "Generated
        // On" row) + 1 trailing blank spacer before the report's own header row.
        // This used to be a hardcoded 7, tuned for exactly the GRN Summary Report's 7
        // filters — with the GRN/Direct Purchase Report's 11 filters (one more filter
        // row), the fixed rowIndex=5 for "Generated On" silently overwrote the last
        // filter row's Supplier/report-type values instead of landing on the blank
        // spacer. Computing both from the actual filter count keeps this correct for
        // either caller. See issue #23170 (CodeRabbit review on PR #23195).
        int filterCount = (filters != null) ? filters.size() : 0;
        int filterRows = (int) Math.ceil(filterCount / 3.0);
        int metadataContentRows = 2 + filterRows; // institution + title + filter rows
        int shiftAmount = metadataContentRows + 2; // + blank spacer (Generated On) + trailing blank
        sheet.shiftRows(0, sheet.getLastRowNum(), shiftAmount);

        int rowIndex = 0;
        if (filters != null && !filters.isEmpty()) {
            // addMetaDataToExcelSheet() returns the row index just past its own
            // trailing blank spacer row; back up one row to write "Generated On" into
            // that spacer row instead of appending a whole extra row after it.
            rowIndex = addMetaDataToExcelSheet(workbook, sheet, 0, reportTitle, filters) - 1;
        }
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        // Add "Generated On" row with current date and time
        Row generatedOnRow = sheet.createRow(rowIndex++);
        CellStyle generatedOnStyle = workbook.createCellStyle();
        XSSFFont generatedOnFont = workbook.createFont();
        generatedOnFont.setBold(true);
        generatedOnStyle.setFont(generatedOnFont);

        Cell generatedLabelCell = generatedOnRow.createCell(0);
        generatedLabelCell.setCellValue("Generated On:");
        generatedLabelCell.setCellStyle(generatedOnStyle);

        Cell generatedValueCell = generatedOnRow.createCell(1);
        generatedValueCell.setCellValue(sdf.format(new Date()));

        // Add an empty row as spacing before the header
        sheet.createRow(rowIndex++);
    }
    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public DepartmentFacade getDepartmentFacade() {
        return departmentFacade;
    }

    public void setDepartmentFacade(DepartmentFacade departmentFacade) {
        this.departmentFacade = departmentFacade;
    }

    public Item getPharmacyItem() {
        return pharmacyItem;
    }

    public void setPharmacyItem(Item pharmacyItem) {
        makeNull();
        grns = new ArrayList<>();
        pendingGrns = new ArrayList<>();
        this.pharmacyItem = pharmacyItem;
        fillDetails();
    }

    public void loadItemFromUrlParameter() {
        try {
            String itemIdParam = FacesContext.getCurrentInstance()
                    .getExternalContext()
                    .getRequestParameterMap()
                    .get("itemId");

            if (itemIdParam != null && !itemIdParam.trim().isEmpty()) {
                Long itemId = Long.parseLong(itemIdParam);
                Item item = itemFacade.find(itemId);

                if (item != null) {
                    setPharmacyItem(item);
                    JsfUtil.addSuccessMessage("Item loaded: " + item.getName());
                } else {
                    JsfUtil.addErrorMessage("Item not found for ID: " + itemId);
                }
            }
        } catch (NumberFormatException e) {
            JsfUtil.addErrorMessage("Invalid item ID format");
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error loading item: " + e.getMessage());
        }
    }

    public void fillItemDetails(Item pharmacyItem) {
        this.pharmacyItem = pharmacyItem;
        fillDetails();
    }

    public void selectItemForHistory(Item pharmacyItem) {
        makeNull();
        grns = new ArrayList<>();
        pendingGrns = new ArrayList<>();
        this.pharmacyItem = pharmacyItem;
        fillDetails();
    }

    public double findPharmacyMovement(Department department, Item itm, BillType[] bts, Date fd, Date td) {
        try {
            if (itm instanceof Ampp) {
                itm = ((Ampp) pharmacyItem).getAmp();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        String sql;
        Map m = new HashMap();
        m.put("itm", itm);
        m.put("dep", department);
        m.put("frm", fd);
        m.put("to", td);
        List<BillType> bts1 = Arrays.asList(bts);
        m.put("bts", bts1);
        sql = "select sum(i.pharmaceuticalBillItem.qty) "
                + " from BillItem i "
                + " where i.bill.department=:dep"
                + " and i.item=:itm "
                + " and i.bill.billType in :bts "
                + " and i.createdAt between :frm and :to  ";
        return getBillItemFacade().findDoubleByJpql(sql, m, TemporalType.TIMESTAMP);
    }

    public Date findFirstPharmacyMovementDate(Department department, Item itm, BillType[] bts, Date fd, Date td) {
        try {
            if (itm instanceof Ampp) {
                itm = ((Ampp) pharmacyItem).getAmp();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        String sql;
        Map m = new HashMap();
        m.put("itm", itm);
        m.put("dep", department);
        m.put("frm", fd);
        m.put("to", td);
        List<BillType> bts1 = Arrays.asList(bts);
        m.put("bts", bts1);
        sql = "select i "
                + " from BillItem i "
                + " where i.bill.department=:dep"
                + " and i.item=:itm "
                + " and i.bill.billType in :bts "
                + " and i.bill.createdAt between :frm and :to  "
                + " order by i.id";
        BillItem d = getBillItemFacade().findFirstByJpql(sql, m, TemporalType.TIMESTAMP);
        if (d == null) {
            return fd;
        } else if (d.getBill() != null && d.getBill().getCreatedAt() != null) {
            return d.getBill().getCreatedAt();
        } else if (d.getCreatedAt() != null) {
            return d.getCreatedAt();
        } else {
            return fd;
        }
    }

    // </editor-fold>
    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public StockFacade getStockFacade() {
        return stockFacade;
    }

    public void setStockFacade(StockFacade stockFacade) {
        this.stockFacade = stockFacade;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay();
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        makeNull();
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay(new Date());
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        makeNull();
        this.toDate = toDate;
    }

    public PharmaceuticalBillItemFacade getPharmaceuticalBillItemFacade() {
        return pharmaceuticalBillItemFacade;
    }

    public void setPharmaceuticalBillItemFacade(PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade) {
        this.pharmaceuticalBillItemFacade = pharmaceuticalBillItemFacade;
    }

    public AmpFacade getAmpFacade() {
        return ampFacade;
    }

    public void setAmpFacade(AmpFacade ampFacade) {
        this.ampFacade = ampFacade;
    }

    public List<DepartmentSale> getDepartmentSale() {
        return departmentSale;
    }

    public void setDepartmentSale(List<DepartmentSale> departmentSale) {
        this.departmentSale = departmentSale;
    }

    public InstitutionFacade getInstitutionFacade() {
        return institutionFacade;
    }

    public void setInstitutionFacade(InstitutionFacade institutionFacade) {
        this.institutionFacade = institutionFacade;
    }

    public List<BillItem> getDirectPurchase() {
        return directPurchase;
    }

    public void setDirectPurchase(List<BillItem> directPurchase) {
        this.directPurchase = directPurchase;
    }

    public List<PharmacyItemPurchaseDTO> getDirectPurchaseDtos() {
        return directPurchaseDtos;
    }

    public void setDirectPurchaseDtos(List<PharmacyItemPurchaseDTO> directPurchaseDtos) {
        this.directPurchaseDtos = directPurchaseDtos;
    }

    public List<InstitutionStock> getInstitutionStocks() {
        return institutionStocks;
    }

    public void setInstitutionStocks(List<InstitutionStock> institutionStocks) {
        this.institutionStocks = institutionStocks;
    }

    public List<com.divudi.core.data.dto.PharmacyInstitutionStockDTO> getInstitutionStockDtos() {
        return institutionStockDtos;
    }

    public void setInstitutionStockDtos(List<com.divudi.core.data.dto.PharmacyInstitutionStockDTO> institutionStockDtos) {
        this.institutionStockDtos = institutionStockDtos;
    }

    public List<com.divudi.core.data.dto.PharmacyDepartmentStockDTO> getDepartmentStockDtos() {
        return departmentStockDtos;
    }

    public void setDepartmentStockDtos(List<com.divudi.core.data.dto.PharmacyDepartmentStockDTO> departmentStockDtos) {
        this.departmentStockDtos = departmentStockDtos;
    }

    public List<com.divudi.core.data.dto.PharmacyBatchStockDTO> getBatchDetailsDtos() {
        return batchDetailsDtos;
    }

    public void setBatchDetailsDtos(List<com.divudi.core.data.dto.PharmacyBatchStockDTO> batchDetailsDtos) {
        this.batchDetailsDtos = batchDetailsDtos;
    }

    public double getTotalBatchQuantity() {
        if (batchDetailsDtos == null || batchDetailsDtos.isEmpty()) {
            return 0.0;
        }
        return batchDetailsDtos.stream()
                .mapToDouble(dto -> dto.getQuantity() != null ? dto.getQuantity() : 0.0)
                .sum();
    }

    public boolean isBatchDetailsEnabled() {
        return batchDetailsEnabled;
    }

    public void setBatchDetailsEnabled(boolean batchDetailsEnabled) {
        this.batchDetailsEnabled = batchDetailsEnabled;
    }

    /**
     * Aggregates department stocks by institution
     *
     * @return Map of Institution to total stock quantity
     */
    public Map<String, Double> getInstitutionStockAggregated() {
        Map<String, Double> institutionStocks = new LinkedHashMap<>();
        if (departmentStockDtos != null) {
            for (com.divudi.core.data.dto.PharmacyDepartmentStockDTO dto : departmentStockDtos) {
                if (dto.getQty() != null) {
                    String institutionName = dto.getInstitutionName() == null || dto.getInstitutionName().isEmpty()
                            ? "Unassigned" : dto.getInstitutionName();
                    institutionStocks.merge(institutionName, dto.getQty(), Double::sum);
                }
            }
        }
        return institutionStocks;
    }

    /**
     * Aggregates department stocks by site (Institution type)
     *
     * @return Map of Institution (site) to total stock quantity
     */
    public Map<String, Double> getSiteStocks() {
        Map<String, Double> siteStocks = new LinkedHashMap<>();
        if (departmentStockDtos != null) {
            for (com.divudi.core.data.dto.PharmacyDepartmentStockDTO dto : departmentStockDtos) {
                if (dto.getSiteName() != null && !dto.getSiteName().isEmpty() && dto.getQty() != null) {
                    siteStocks.merge(dto.getSiteName(), dto.getQty(), Double::sum);
                }
            }
        }
        return siteStocks;
    }

    public Map<Long, Double> getInstitutionTotals() {
        return institutionTotals;
    }

    public void setInstitutionTotals(Map<Long, Double> institutionTotals) {
        this.institutionTotals = institutionTotals;
    }

    /**
     * Helper method to determine if this is the first department of an
     * institution Used for displaying institution header rows only once per
     * institution Uses a Set to track which institutions have already been
     * displayed
     */
    public boolean isFirstDepartmentOfInstitution(com.divudi.core.data.dto.PharmacyInstitutionStockDTO dto) {
        if (dto == null || dto.getInstitutionId() == null) {
            return false;
        }

        // Check if we've already displayed this institution
        if (displayedInstitutionIds.contains(dto.getInstitutionId())) {
            return false; // Already displayed
        }

        // Mark this institution as displayed and return true
        displayedInstitutionIds.add(dto.getInstitutionId());
        return true;
    }

    /**
     * Helper method to get precomputed institution total for display Uses the
     * institutionTotals map populated by createStocksDto() O(1) lookup instead
     * of O(n) streaming operation
     */
    public Double getInstitutionTotal(Long institutionId) {
        if (institutionTotals == null || institutionId == null) {
            return 0.0;
        }
        return institutionTotals.getOrDefault(institutionId, 0.0);
    }

    public List<InstitutionSale> getInstitutionSales() {
        return institutionSales;
    }

    public void setInstitutionSales(List<InstitutionSale> institutionSales) {
        this.institutionSales = institutionSales;
    }

    public List<com.divudi.core.data.dto.PharmacySaleByBillTypeDTO> getSalesByBillType() {
        return salesByBillType;
    }

    public void setSalesByBillType(List<com.divudi.core.data.dto.PharmacySaleByBillTypeDTO> salesByBillType) {
        this.salesByBillType = salesByBillType;
    }

    public Double getTotalSalesByBillTypeQuantity() {
        if (salesByBillType == null || salesByBillType.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (com.divudi.core.data.dto.PharmacySaleByBillTypeDTO dto : salesByBillType) {
            if (dto.getQuantity() != null) {
                total += dto.getQuantity();
            }
        }
        return total;
    }

    public List<com.divudi.core.data.dto.PharmacySaleByBillTypeDTO> getWholeSaleByBillType() {
        return wholeSaleByBillType;
    }

    public void setWholeSaleByBillType(List<com.divudi.core.data.dto.PharmacySaleByBillTypeDTO> wholeSaleByBillType) {
        this.wholeSaleByBillType = wholeSaleByBillType;
    }

    public Double getTotalWholeSaleByBillTypeQuantity() {
        if (wholeSaleByBillType == null || wholeSaleByBillType.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (com.divudi.core.data.dto.PharmacySaleByBillTypeDTO dto : wholeSaleByBillType) {
            if (dto.getQuantity() != null) {
                total += dto.getQuantity();
            }
        }
        return total;
    }

    public List<com.divudi.core.data.dto.PharmacyDepartmentWiseSaleGroupDTO> getDepartmentWiseSaleGroups() {
        return departmentWiseSaleGroups;
    }

    public void setDepartmentWiseSaleGroups(List<com.divudi.core.data.dto.PharmacyDepartmentWiseSaleGroupDTO> departmentWiseSaleGroups) {
        this.departmentWiseSaleGroups = departmentWiseSaleGroups;
    }

    public Double getTotalDepartmentWiseSaleQuantity() {
        if (departmentWiseSaleGroups == null || departmentWiseSaleGroups.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (com.divudi.core.data.dto.PharmacyDepartmentWiseSaleGroupDTO group : departmentWiseSaleGroups) {
            if (group.getDepartmentTotal() != null) {
                total += group.getDepartmentTotal();
            }
        }
        return total;
    }

    public List<com.divudi.core.data.dto.PharmacyTransferIssueByDepartmentDTO> getTransferIssuesByDepartment() {
        return transferIssuesByDepartment;
    }

    public void setTransferIssuesByDepartment(List<com.divudi.core.data.dto.PharmacyTransferIssueByDepartmentDTO> transferIssuesByDepartment) {
        this.transferIssuesByDepartment = transferIssuesByDepartment;
    }

    public Double getTotalTransferIssuesByDepartmentQuantity() {
        if (transferIssuesByDepartment == null || transferIssuesByDepartment.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (com.divudi.core.data.dto.PharmacyTransferIssueByDepartmentDTO dto : transferIssuesByDepartment) {
            if (dto.getQuantity() != null) {
                total += dto.getQuantity();
            }
        }
        return total;
    }

    public List<com.divudi.core.data.dto.PharmacyTransferReceiveByDepartmentDTO> getTransferReceivesByDepartment() {
        return transferReceivesByDepartment;
    }

    public void setTransferReceivesByDepartment(List<com.divudi.core.data.dto.PharmacyTransferReceiveByDepartmentDTO> transferReceivesByDepartment) {
        this.transferReceivesByDepartment = transferReceivesByDepartment;
    }

    public Double getTotalTransferReceivesByDepartmentQuantity() {
        if (transferReceivesByDepartment == null || transferReceivesByDepartment.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (com.divudi.core.data.dto.PharmacyTransferReceiveByDepartmentDTO dto : transferReceivesByDepartment) {
            if (dto.getQuantity() != null) {
                total += dto.getQuantity();
            }
        }
        return total;
    }

    public List<com.divudi.core.data.dto.PharmacyDisposeIssueByDepartmentDTO> getDisposeIssuesByDepartment() {
        return disposeIssuesByDepartment;
    }

    public void setDisposeIssuesByDepartment(List<com.divudi.core.data.dto.PharmacyDisposeIssueByDepartmentDTO> disposeIssuesByDepartment) {
        this.disposeIssuesByDepartment = disposeIssuesByDepartment;
    }

    public List<ConsumptionBillDto> getConsumptionBillDtos() {
        return consumptionBillDtos;
    }

    public void setConsumptionBillDtos(List<ConsumptionBillDto> consumptionBillDtos) {
        this.consumptionBillDtos = consumptionBillDtos;
    }

    public List<ConsumptionBillItemDto> getConsumptionBillItemDtos() {
        return consumptionBillItemDtos;
    }

    public void setConsumptionBillItemDtos(List<ConsumptionBillItemDto> consumptionBillItemDtos) {
        this.consumptionBillItemDtos = consumptionBillItemDtos;
    }

    public Map<String, Map<String, List<ConsumptionCategoryItemDto>>> getConsumptionCategoryDtoMap() {
        return consumptionCategoryDtoMap;
    }

    public void setConsumptionCategoryDtoMap(Map<String, Map<String, List<ConsumptionCategoryItemDto>>> consumptionCategoryDtoMap) {
        this.consumptionCategoryDtoMap = consumptionCategoryDtoMap;
    }

    public Double getTotalDisposeIssuesByDepartmentQuantity() {
        if (disposeIssuesByDepartment == null || disposeIssuesByDepartment.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (com.divudi.core.data.dto.PharmacyDisposeIssueByDepartmentDTO dto : disposeIssuesByDepartment) {
            if (dto.getQuantity() != null) {
                total += dto.getQuantity();
            }
        }
        return total;
    }

    public List<InstitutionSale> getInstitutionTransferIssue() {
        return institutionTransferIssue;
    }

    public void setInstitutionTransferIssue(List<InstitutionSale> institutionTransferIssue) {
        this.institutionTransferIssue = institutionTransferIssue;
    }

    public void setGrns(List<BillItem> grns) {
        this.grns = grns;
    }

    public void setPendingGrns(List<com.divudi.core.data.dto.PendingGrnDisplayDTO> pendingGrns) {
        this.pendingGrns = pendingGrns;
    }

    public void setPos(List<BillItem> pos) {
        this.pos = pos;
    }

    public void setGrantStock(double grantStock) {
        this.grantStock = grantStock;
    }

    public double getGrantSaleQty() {
        return grantSaleQty;
    }

    public void setGrantSaleQty(double grantSaleQty) {
        this.grantSaleQty = grantSaleQty;
    }

    public double getGrantSaleValue() {
        return grantSaleValue;
    }

    public void setGrantSaleValue(double grantSaleValue) {
        this.grantSaleValue = grantSaleValue;
    }

    public double getGrantTransferIssueQty() {
        return grantTransferIssueQty;
    }

    public void setGrantTransferIssueQty(double grantTransferIssueQty) {
        this.grantTransferIssueQty = grantTransferIssueQty;
    }

    public double getGrantTransferIssueValue() {
        return grantTransferIssueValue;
    }

    public void setGrantTransferIssueValue(double grantTransferIssueValue) {
        this.grantTransferIssueValue = grantTransferIssueValue;
    }

    public List<InstitutionSale> getInstitutionTransferReceive() {
        return institutionTransferReceive;
    }

    public void setInstitutionTransferReceive(List<InstitutionSale> institutionTransferReceive) {
        this.institutionTransferReceive = institutionTransferReceive;
    }

    public Map<String, Double[]> getDepartmentTotalsMap() {
        return departmentTotalsMap;
    }

    public void setDepartmentTotalsMap(Map<String, Double[]> departmentTotalsMap) {
        this.departmentTotalsMap = departmentTotalsMap;
    }

    public double getGrantTransferReceiveQty() {
        return grantTransferReceiveQty;
    }

    public void setGrantTransferReceiveQty(double grantTransferReceiveQty) {
        this.grantTransferReceiveQty = grantTransferReceiveQty;
    }

    public double getGrantTransferReceiveValue() {
        return grantTransferReceiveValue;
    }

    public void setGrantTransferReceiveValue(double grantTransferReceiveValue) {
        this.grantTransferReceiveValue = grantTransferReceiveValue;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public List<StockAverage> getStockAverages() {
        return stockAverages;
    }

    public void setStockAverages(List<StockAverage> stockAverages) {
        this.stockAverages = stockAverages;
    }

    public ItemController getItemController() {
        return itemController;
    }

    public void setItemController(ItemController itemController) {
        this.itemController = itemController;
    }

    public double getPersentage() {
        return persentage;
    }

    public void setPersentage(double persentage) {
        this.persentage = persentage;
    }

    public Department getDepartment() {
        if (department == null) {
            department = getSessionController().getDepartment();
        }
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public List<ItemTransactionSummeryRow> getItemTransactionSummeryRows() {
        return itemTransactionSummeryRows;
    }

    public void setItemTransactionSummeryRows(List<ItemTransactionSummeryRow> itemTransactionSummeryRows) {
        this.itemTransactionSummeryRows = itemTransactionSummeryRows;
    }

    public boolean isHasSale() {
        return hasSale;
    }

    public void setHasSale(boolean hasSale) {
        this.hasSale = hasSale;
    }

    public boolean isHasWholesale() {
        return hasWholesale;
    }

    public void setHasWholesale(boolean hasWholesale) {
        this.hasWholesale = hasWholesale;
    }

    public boolean isHasInward() {
        return hasInward;
    }

    public void setHasInward(boolean hasInward) {
        this.hasInward = hasInward;
    }

    public boolean isHasIssue() {
        return hasIssue;
    }

    public void setHasIssue(boolean hasIssue) {
        this.hasIssue = hasIssue;
    }

    public boolean isHasTransferOut() {
        return hasTransferOut;
    }

    public void setHasTransferOut(boolean hasTransferOut) {
        this.hasTransferOut = hasTransferOut;
    }

    public boolean isHasPurchase() {
        return hasPurchase;
    }

    public void setHasPurchase(boolean hasPurchase) {
        this.hasPurchase = hasPurchase;
    }

    public boolean isHasTransferIn() {
        return hasTransferIn;
    }

    public void setHasTransferIn(boolean hasTransferIn) {
        this.hasTransferIn = hasTransferIn;
    }

    public ItemFacade getItemFacade() {
        return itemFacade;
    }

    public void setItemFacade(ItemFacade itemFacade) {
        this.itemFacade = itemFacade;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public DosageForm getDosageForm() {
        return dosageForm;
    }

    public void setDosageForm(DosageForm dosageForm) {
        this.dosageForm = dosageForm;
    }

    public int getPharmacyAdminIndex() {
        return pharmacyAdminIndex;
    }

    public void setPharmacyAdminIndex(int pharmacyAdminIndex) {
        this.pharmacyAdminIndex = pharmacyAdminIndex;
    }

    public int getPharmacySummaryIndex() {
        return pharmacySummaryIndex;
    }

    public void setPharmacySummaryIndex(int pharmacySummaryIndex) {
        this.pharmacySummaryIndex = pharmacySummaryIndex;
    }

    public int getManagePharamcyReportIndex() {
        return managePharamcyReportIndex;
    }

    public void setManagePharamcyReportIndex(int managePharamcyReportIndex) {
        this.managePharamcyReportIndex = managePharamcyReportIndex;
    }

    public PharmaceuticalItemLight getSelectedLight() {
        return selectedLight;
    }

    public void setSelectedLight(PharmaceuticalItemLight selectedLight) {
        this.selectedLight = selectedLight;
    }

    public List<PharmaceuticalItemLight> getSelectedLights() {
        return selectedLights;
    }

    public void setSelectedLights(List<PharmaceuticalItemLight> selectedLights) {
        this.selectedLights = selectedLights;
    }

    public List<PharmaceuticalItemLight> getAllLights() {
        return allLights;
    }

    public void setAllLights(List<PharmaceuticalItemLight> allLights) {
        this.allLights = allLights;
    }

    public AmpController getAmpController() {
        return ampController;
    }

    public void setAmpController(AmpController ampController) {
        this.ampController = ampController;
    }

    public List<Atm> getAtms() {
        return atms;
    }

    public void setAtms(List<Atm> atms) {
        this.atms = atms;
    }

    public List<Vtm> getVtms() {
        return vtms;
    }

    public void setVtms(List<Vtm> vtms) {
        this.vtms = vtms;
    }

    public List<Vmp> getVmps() {
        return vmps;
    }

    public void setVmps(List<Vmp> vmps) {
        this.vmps = vmps;
    }

    public List<Amp> getAmps() {
        return amps;
    }

    public void setAmps(List<Amp> amps) {
        this.amps = amps;
    }

    public List<Vmpp> getVmpps() {
        return vmpps;
    }

    public void setVmpps(List<Vmpp> vmpps) {
        this.vmpps = vmpps;
    }

    public List<Atm> getAtmsSelected() {
        return atmsSelected;
    }

    public void setAtmsSelected(List<Atm> atmsSelected) {
        this.atmsSelected = atmsSelected;
    }

    public List<Vtm> getVtmsSelected() {
        return vtmsSelected;
    }

    public void setVtmsSelected(List<Vtm> vtmsSelected) {
        this.vtmsSelected = vtmsSelected;
    }

    public List<Vmp> getVmpsSelected() {
        return vmpsSelected;
    }

    public void setVmpsSelected(List<Vmp> vmpsSelected) {
        this.vmpsSelected = vmpsSelected;
    }

    public List<Amp> getAmpsSelected() {
        return ampsSelected;
    }

    public void setAmpsSelected(List<Amp> ampsSelected) {
        this.ampsSelected = ampsSelected;
    }

    public List<Amp> getFilteredAmps() {
        return filteredAmps;
    }

    public void setFilteredAmps(List<Amp> filteredAmps) {
        this.filteredAmps = filteredAmps;
    }

    // DTO getters and setters for improved performance
    public List<com.divudi.core.data.dto.AmpDto> getAmpDtos() {
        return ampDtos;
    }

    public void setAmpDtos(List<com.divudi.core.data.dto.AmpDto> ampDtos) {
        this.ampDtos = ampDtos;
    }

    public List<com.divudi.core.data.dto.AmpDto> getAmpDtosSelected() {
        return ampDtosSelected;
    }

    public void setAmpDtosSelected(List<com.divudi.core.data.dto.AmpDto> ampDtosSelected) {
        this.ampDtosSelected = ampDtosSelected;
    }

    public List<com.divudi.core.data.dto.AmpDto> getFilteredAmpDtos() {
        return filteredAmpDtos;
    }

    public void setFilteredAmpDtos(List<com.divudi.core.data.dto.AmpDto> filteredAmpDtos) {
        this.filteredAmpDtos = filteredAmpDtos;
    }

    public List<Vmpp> getVmppsSelected() {
        return vmppsSelected;
    }

    public void setVmppsSelected(List<Vmpp> vmppsSelected) {
        this.vmppsSelected = vmppsSelected;
    }

    public List<Ampp> getAmppsSelected() {
        return amppsSelected;
    }

    public void setAmppsSelected(List<Ampp> amppsSelected) {
        this.amppsSelected = amppsSelected;
    }

    public Atm getAtm() {
        return atm;
    }

    public void setAtm(Atm atm) {
        this.atm = atm;
    }

    public Vtm getVtm() {
        return vtm;
    }

    public void setVtm(Vtm vtm) {
        this.vtm = vtm;
    }

    public Vmp getVmp() {
        return vmp;
    }

    public void setVmp(Vmp vmp) {
        this.vmp = vmp;
    }

    public Amp getAmp() {
        return amp;
    }

    public void setAmp(Amp amp) {
        this.amp = amp;
    }

    public AmpDto getSelectedAmpDto() {
        return selectedAmpDto;
    }

    public void setSelectedAmpDto(AmpDto selectedAmpDto) {
        this.selectedAmpDto = selectedAmpDto;
        if (selectedAmpDto != null && selectedAmpDto.getId() != null) {
            Amp found = ampFacade.find(selectedAmpDto.getId());
            if (found != null) {
                this.amp = found;
            }
        } else {
            this.amp = null;
        }
    }

    public Vmpp getVmpp() {
        return vmpp;
    }

    public void setVmpp(Vmpp vmpp) {
        this.vmpp = vmpp;
    }

    public Ampp getAmpp() {
        return ampp;
    }

    public void setAmpp(Ampp ampp) {
        this.ampp = ampp;
    }

    public List<Ampp> getAmpps() {
        return ampps;
    }

    public void setAmpps(List<Ampp> ampps) {
        this.ampps = ampps;
    }

    public MeasurementUnit getIssueUnit() {
        return issueUnit;
    }

    public void setIssueUnit(MeasurementUnit issueUnit) {
        this.issueUnit = issueUnit;
    }

    public List<Bill> getBills() {
        return bills;
    }

    public void setBills(List<Bill> bills) {
        this.bills = bills;
    }

    public Institution getSite() {
        return site;
    }

    public void setSite(Institution site) {
        this.site = site;
    }

    public Institution getToInstitution() {
        return toInstitution;
    }

    public void setToInstitution(Institution toInstitution) {
        this.toInstitution = toInstitution;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public String getPurchaseType() {
        return purchaseType;
    }

    public void setPurchaseType(String purchaseType) {
        this.purchaseType = purchaseType;
    }

    public Department getDept() {
        return dept;
    }

    public void setDept(Department dept) {
        this.dept = dept;
    }

    public Institution getFromInstitution() {
        return fromInstitution;
    }

    public void setFromInstitution(Institution fromInstitution) {
        this.fromInstitution = fromInstitution;
    }

    public String getReportType() {
        return reportType;
    }

    public void setReportType(String reportType) {
        this.reportType = reportType;
    }

    public double getTotalCreditPurchaseValue() {
        return totalCreditPurchaseValue;
    }

    public void setTotalCreditPurchaseValue(double totalCreditPurchaseValue) {
        this.totalCreditPurchaseValue = totalCreditPurchaseValue;
    }

    public double getTotalCashPurchaseValue() {
        return totalCashPurchaseValue;
    }

    public void setTotalCashPurchaseValue(double totalCashPurchaseValue) {
        this.totalCashPurchaseValue = totalCashPurchaseValue;
    }

    public double getTotalNetTotal() {
        return totalNetTotal;
    }

    public void setTotalNetTotal(double totalNetTotal) {
        this.totalNetTotal = totalNetTotal;
    }

    public double getTotalCashNetTotal() {
        return totalCashNetTotal;
    }

    public void setTotalCashNetTotal(double totalCashNetTotal) {
        this.totalCashNetTotal = totalCashNetTotal;
    }

    public double getTotalCreditNetTotal() {
        return totalCreditNetTotal;
    }

    public void setTotalCreditNetTotal(double totalCreditNetTotal) {
        this.totalCreditNetTotal = totalCreditNetTotal;
    }

    public double getTotalGrnNetTotal() {
        return totalGrnNetTotal;
    }

    public void setTotalGrnNetTotal(double totalGrnNetTotal) {
        this.totalGrnNetTotal = totalGrnNetTotal;
    }

    public double getTotalGrnNetTotalAbsolute() {
        return totalGrnNetTotalAbsolute;
    }

    public void setTotalGrnNetTotalAbsolute(double totalGrnNetTotalAbsolute) {
        this.totalGrnNetTotalAbsolute = totalGrnNetTotalAbsolute;
    }

    public double getTotalReturnAmount() {
        return totalReturnAmount;
    }

    public void setTotalReturnAmount(double totalReturnAmount) {
        this.totalReturnAmount = totalReturnAmount;
    }

    public double getTotalActualNetValue() {
        return totalActualNetValue;
    }

    public void setTotalActualNetValue(double totalActualNetValue) {
        this.totalActualNetValue = totalActualNetValue;
    }

    public double getTotalNetValueAdjustment() {
        return totalNetValueAdjustment;
    }

    public void setTotalNetValueAdjustment(double totalNetValueAdjustment) {
        this.totalNetValueAdjustment = totalNetValueAdjustment;
    }

    public double getTotalCreditCostValue() {
        return totalCreditCostValue;
    }

    public void setTotalCreditCostValue(double totalCreditCostValue) {
        this.totalCreditCostValue = totalCreditCostValue;
    }

    public double getTotalCashCostValue() {
        return totalCashCostValue;
    }

    public void setTotalCashCostValue(double totalCashCostValue) {
        this.totalCashCostValue = totalCashCostValue;
    }

    public double getTotalPurchase() {
        return totalPurchase;
    }

    public void setTotalPurchase(double totalPurchase) {
        this.totalPurchase = totalPurchase;
    }

    public double getBillTablePurchaseTotal() {
        return billTablePurchaseTotal;
    }

    public double getBillTableRetailTotal() {
        return billTableRetailTotal;
    }

    public double getBillTableCostTotal() {
        return billTableCostTotal;
    }

    public List<String1Value1> getData() {
        return data;
    }

    public void setData(List<String1Value1> data) {
        this.data = data;
    }

    public double getTotalSaleValue() {
        return totalSaleValue;
    }

    public void setTotalSaleValue(double totalSaleValue) {
        this.totalSaleValue = totalSaleValue;
    }

    public double getTotalCreditSaleValue() {
        return totalCreditSaleValue;
    }

    public void setTotalCreditSaleValue(double totalCreditSaleValue) {
        this.totalCreditSaleValue = totalCreditSaleValue;
    }

    public double getTotalCashSaleValue() {
        return totalCashSaleValue;
    }

    public void setTotalCashSaleValue(double totalCashSaleValue) {
        this.totalCashSaleValue = totalCashSaleValue;
    }

    public Department getFromDepartment() {
        return fromDepartment;
    }

    public void setFromDepartment(Department fromDepartment) {
        this.fromDepartment = fromDepartment;
    }

    public Item getItem() {
        return item;
    }

    public void setItem(Item item) {
        this.item = item;
    }

    public Department getToDepartment() {
        return toDepartment;
    }

    public void setToDepartment(Department toDepartment) {
        this.toDepartment = toDepartment;
    }

    public List<BillItem> getBillItems() {
        return billItems;
    }

    public void setBillItems(List<BillItem> billItems) {
        this.billItems = billItems;
    }

    public List<PharmacyRow> getPharmacyRows() {
        return pharmacyRows;
    }

    public void setPharmacyRows(List<PharmacyRow> pharmacyRows) {
        this.pharmacyRows = pharmacyRows;
    }

    public List<PharmacySummery> getDepartmentSummaries() {
        return departmentSummaries;
    }

    public void setDepartmentSummaries(List<PharmacySummery> departmentSummaries) {
        this.departmentSummaries = departmentSummaries;
    }

    public List<CategoryWithItem> getIssueDepartmentCategoryWiseItems() {
        return issueDepartmentCategoryWiseItems;
    }

    public void setIssueDepartmentCategoryWiseItems(List<CategoryWithItem> issueDepartmentCategoryWiseItems) {
        this.issueDepartmentCategoryWiseItems = issueDepartmentCategoryWiseItems;
    }

    public String getTransferType() {
        return transferType;
    }

    public void setTransferType(String transferType) {
        this.transferType = transferType;
    }

    public Institution getFromSite() {
        return fromSite;
    }

    public void setFromSite(Institution fromSite) {
        this.fromSite = fromSite;
    }

    public Institution getToSite() {
        return toSite;
    }

    public void setToSite(Institution toSite) {
        this.toSite = toSite;
    }

    public List<DepartmentCategoryWiseItems> getResultsList() {
        return resultsList;
    }

    public void setResultsList(List<DepartmentCategoryWiseItems> resultsList) {
        this.resultsList = resultsList;
    }

    public Map<String, List<StockTransferDetailRowDTO>> getDepartmentWiseRows() {
        return departmentWiseRows;
    }

    public void setDepartmentWiseRows(Map<String, List<StockTransferDetailRowDTO>> departmentWiseRows) {
        this.departmentWiseRows = departmentWiseRows;
    }

    public List<TransferBreakdownGroup> getTransferBreakdownGroups() {
        return transferBreakdownGroups;
    }

    public TransferBreakdownTotals getTransferBreakdownTotals() {
        if (transferBreakdownTotals == null) {
            transferBreakdownTotals = new TransferBreakdownTotals();
        }
        return transferBreakdownTotals;
    }

    public String getBreakdownPrimaryColumnLabel() {
        return breakdownPrimaryColumnLabel;
    }

    public List<DepartmentWiseBill> getDepartmentWiseBillList() {
        return departmentWiseBillList;
    }

    public void setDepartmentWiseBillList(List<DepartmentWiseBill> departmentWiseBillList) {
        this.departmentWiseBillList = departmentWiseBillList;
    }

    public List<Stock> getStockList() {
        return stockList;
    }

    public void setStockList(List<Stock> stockList) {
        this.stockList = stockList;
    }

    public double getQty() {
        return qty;
    }

    public void setQty(double qty) {
        this.qty = qty;
    }

    public List<PharmacySummery> getSummaries() {
        return summaries;
    }

    public void setSummaries(List<PharmacySummery> summaries) {
        this.summaries = summaries;
    }

    public Map<String, Map<String, Double[]>> getDepartmentTotals() {
        return departmentTotals;
    }

    public Map<String, Double[]> getPharmacyTotals() {
        return pharmacyTotals;
    }

    public void setDepartmentTotals(Map<String, Map<String, Double[]>> departmentTotals) {
        this.departmentTotals = departmentTotals;
    }

    public void setPharmacyTotals(Map<String, Double[]> pharmacyTotals) {
        this.pharmacyTotals = pharmacyTotals;
    }

    public Map<String, Map<String, List<DepartmentCategoryWiseItems>>> getDepartmentCategoryMap() {
        return departmentCategoryMap;
    }

    public void setDepartmentCategoryMap(Map<String, Map<String, List<DepartmentCategoryWiseItems>>> departmentCategoryMap) {
        this.departmentCategoryMap = departmentCategoryMap;
    }

    public double getTotalCostValue() {
        return totalCostValue;
    }

    public void setTotalCostValue(double totalCostValue) {
        this.totalCostValue = totalCostValue;
    }

    public double getTotalRetailValue() {
        return totalRetailValue;
    }

    public void setTotalRetailValue(double totalRetailValue) {
        this.totalRetailValue = totalRetailValue;
    }

    /**
     * Returns the appropriate PrimeFaces UI message CSS class based on item
     * expiry date
     *
     * @param dateOfExpire the expiry date of the item
     * @return PrimeFaces CSS class for styling
     */
    public String getExpiryStyleClass(Date dateOfExpire) {
        if (dateOfExpire == null) {
            return "ui-messages-success";
        }

        // Normalize dates to end-of-day for consistent comparison
        Date currentDateEndOfDay = CommonFunctions.getEndOfDay(new Date());
        Date dateOfExpireEndOfDay = CommonFunctions.getEndOfDay(dateOfExpire);
        Date threeMonthsFromNow = CommonFunctions.getDateAfterThreeMonthsCurrentDateTime();

        if (currentDateEndOfDay.after(dateOfExpireEndOfDay)) {
            return "ui-messages-fatal";
        } else if (threeMonthsFromNow.after(dateOfExpireEndOfDay)) {
            return "ui-messages-warn";
        }
        return "ui-messages-success";
    }

    /**
     * Returns the appropriate background style based on item expiry date
     *
     * @param dateOfExpire the expiry date of the item
     * @return CSS background style
     */
    public String getExpiryBackgroundStyle(Date dateOfExpire) {
        if (dateOfExpire == null) {
            return "background-color: #dff0d8";
        }

        // Normalize dates to end-of-day for consistent comparison
        Date currentDateEndOfDay = CommonFunctions.getEndOfDay(new Date());
        Date dateOfExpireEndOfDay = CommonFunctions.getEndOfDay(dateOfExpire);
        Date threeMonthsFromNow = CommonFunctions.getDateAfterThreeMonthsCurrentDateTime();

        if (currentDateEndOfDay.after(dateOfExpireEndOfDay)) {
            return "background-color: #f2dede";  // Light red for expired
        } else if (threeMonthsFromNow.after(dateOfExpireEndOfDay)) {
            return "background-color: #fcf8e3";  // Light yellow for expiring soon
        }
        return "background-color: #dff0d8";  // Light green for good expiry
    }

    /**
     * Creates stock variance report from stock taking adjustments
     *
     * @param fromDate start date for the report
     * @param toDate end date for the report
     * @param department specific department (optional)
     * @return list of stock variance data
     */
    public List<Map<String, Object>> createStockVarianceReport(Date fromDate, Date toDate, Department department) {
        List<Map<String, Object>> varianceData = new ArrayList<>();

        try {
            String jpql = "SELECT bi FROM BillItem bi "
                    + "WHERE bi.bill.billType = :billType "
                    + "AND bi.bill.createdAt BETWEEN :fromDate AND :toDate "
                    + "AND bi.bill.retired = false ";

            Map<String, Object> params = new HashMap<>();
            params.put("billType", BillType.PharmacyStockAdjustmentBill);
            params.put("fromDate", fromDate);
            params.put("toDate", toDate);

            if (department != null) {
                jpql += " AND bi.bill.department = :dept";
                params.put("dept", department);
            }

            List<BillItem> adjustmentItems = billItemFacade.findByJpql(jpql, params);

            for (BillItem bi : adjustmentItems) {
                if (bi.getPharmaceuticalBillItem() != null && bi.getPharmaceuticalBillItem().getItemBatch() != null) {
                    Map<String, Object> variance = new HashMap<>();
                    variance.put("itemName", bi.getItem() != null ? bi.getItem().getName() : "");
                    variance.put("batchNo", bi.getPharmaceuticalBillItem().getItemBatch().getBatchNo());
                    variance.put("expiryDate", bi.getPharmaceuticalBillItem().getItemBatch().getDateOfExpire());
                    variance.put("adjustmentQty", bi.getQty());
                    variance.put("adjustmentDate", bi.getBill().getCreatedAt());
                    variance.put("adjustmentBy", bi.getBill().getCreater() != null ? bi.getBill().getCreater().getName() : "");
                    variance.put("department", bi.getBill() != null && bi.getBill().getDepartment() != null ? bi.getBill().getDepartment().getName() : "");
                    varianceData.add(variance);
                }
            }

        } catch (Exception e) {
            // Handle exception appropriately

        }

        return varianceData;
    }

    /**
     * Gets stock variance report data
     *
     * @param fromDate start date
     * @param toDate end date
     * @param department department filter
     * @return variance report data
     */
    public List<Map<String, Object>> getStockVarianceReport(Date fromDate, Date toDate, Department department) {
        return createStockVarianceReport(fromDate, toDate, department);
    }

    public List<com.divudi.core.data.dto.PharmacyItemPoDTO> getPendingPoDtos() {
        return pendingPoDtos;
    }

    public void setPendingPoDtos(List<com.divudi.core.data.dto.PharmacyItemPoDTO> pendingPoDtos) {
        this.pendingPoDtos = pendingPoDtos;
    }

    public int getPharmacyHistoryIndex() {
        return pharmacyHistoryIndex;
    }

    public void setPharmacyHistoryIndex(int pharmacyHistoryIndex) {
        this.pharmacyHistoryIndex = pharmacyHistoryIndex;
    }

    public List<DepartmentType> getSelectedDepartmentTypes() {
        if (selectedDepartmentTypes == null) {
            selectedDepartmentTypes = new ArrayList<>();
        }
        return selectedDepartmentTypes;
    }

    public void setSelectedDepartmentTypes(List<DepartmentType> selectedDepartmentTypes) {
        this.selectedDepartmentTypes = selectedDepartmentTypes;
    }

    public List<DepartmentType> getAvailableDepartmentTypes() {
        return Arrays.asList(
            DepartmentType.Pharmacy,
            DepartmentType.Store,
            DepartmentType.Lab,
            DepartmentType.Kitchen
        );
    }

    // PDF Export: stock_transfer_report_summaryReport
    public void exportStockTransferSummaryReportToPDF() {
        if (departmentSummaries == null || departmentSummaries.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        String fileName = "Stock_Transfer_Summary_Report";
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());
        if (transferType != null) {
            fileName += "_" + (transferType.equals("receive") ? "Receive" : "Issue");
        }
        if (dates != null && !dates.isEmpty()) {
            fileName += "_" + dates;
        }
        fileName += ".pdf";

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=" + fileName);

        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        BaseColor mainRow = new BaseColor(240, 240, 240);  
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            if (!institutionName.isEmpty()) {
                document.add(new Paragraph(institutionName, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new Paragraph("Stock Transfer Summary Report", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            document.add(new Paragraph("Date: " + sdf.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            boolean costingEnabled = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);
            int columnCount = costingEnabled ? 8 : 7;

            Map<String, Object> filters = getFiltersForStockTrasnferReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {
                document.add(infoTable);
            }

            PdfPTable table = new PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            // Category / From Department / To Department carry the row-expansion breakdown shown on screen
            if (costingEnabled) {
                columnWidths = new float[]{5f, 4f, 5f, 5f, 3.5f, 3.5f, 3.5f, 3.5f};
                headers = new String[]{"Store", "Category", "From Department", "To Department", "Purchase Value", "Cost Value", "Retail Sale Value", "Good In Transit Amount"};
            } else {
                columnWidths = new float[]{5f, 4f, 5f, 5f, 3.5f, 3.5f, 3.5f};
                headers = new String[]{"Store", "Category", "From Department", "To Department", "Purchase Value", "Retail Sale Value", "Good In Transit Amount"};
            }

            table.setWidths(columnWidths);

            for (String header : headers) {
                addCellToPdfTable(table, header, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), BaseColor.LIGHT_GRAY, Element.ALIGN_LEFT);
            }
            table.setHeaderRows(1);

            for (PharmacySummery deptEntry : departmentSummaries) {

                addCellToPdfTable(table, deptEntry.getIssuedDeptName() != null ? deptEntry.getIssuedDeptName() : "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_LEFT);
                addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_LEFT);
                addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_LEFT);
                addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_LEFT);
                addCellToPdfTable(table, deptEntry.getTotalPurchaseValue() != null ? String.format("%,.2f", deptEntry.getTotalPurchaseValue()) : "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_RIGHT);

                if (costingEnabled) {
                    addCellToPdfTable(table, deptEntry.getTotalCostValue() != null ? String.format("%,.2f", deptEntry.getTotalCostValue()) : "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_RIGHT);
                }

                addCellToPdfTable(table, deptEntry.getTotalRetailSaleValue() != null ? String.format("%,.2f", deptEntry.getTotalRetailSaleValue().doubleValue()) : "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, String.format("%,.2f", deptEntry.getGoodInTransistAmount()), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_RIGHT);

                // Summary breakdown
                if (deptEntry.getDepartmentName() != null && deptEntry.getDepartmentName().equals("Total")) {
                    continue;
                }
                if (deptEntry.getSummeriesMap() == null || deptEntry.getSummeriesMap().isEmpty()) {
                    continue;
                }

                for (Map.Entry<String, List<PharmacySummery>> entry : deptEntry.getSummeriesMap().entrySet()) {
                    String categoryName = entry.getKey();
                    List<PharmacySummery> sumList = entry.getValue();
                    
                    if (sumList == null || sumList.isEmpty()) {
                        continue;
                    }

                    for (PharmacySummery summery : sumList) {
                        addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                        addCellToPdfTable(table, categoryName != null ? categoryName : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                        addCellToPdfTable(table, summery.getIssuedDeptName() != null ? summery.getIssuedDeptName() : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                        addCellToPdfTable(table, summery.getReceivedDeptName() != null ? summery.getReceivedDeptName() : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                        addCellToPdfTable(table, summery.getTotalPurchaseValue() != null ? String.format("%,.2f", summery.getTotalPurchaseValue()) : "", FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);

                        if (costingEnabled) {
                            addCellToPdfTable(table, summery.getTotalCostValue() != null ? String.format("%,.2f", summery.getTotalCostValue()) : "", FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                        }

                        addCellToPdfTable(table, summery.getTotalRetailSaleValue() != null ? String.format("%,.2f", summery.getTotalRetailSaleValue().doubleValue()) : "", FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                        addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                    }
                }
            }

            document.add(table);
            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error exporting Stock Transfer Summary Report to PDF", e);
        }
    }

    // Stock Transfer Summary Report By Bill PDF export
    public void exportStockTransferByBillToPDF() {
        if (departmentWiseBillList == null || departmentWiseBillList.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        String fileName = "Stock_Transfer_Report_By_Bill";
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());
        if (transferType != null) {
            fileName += "_" + (transferType.equals("receive") ? "Receive" : "Issue");
        }
        if (dates != null && !dates.isEmpty()) {
            fileName += "_" + dates;
        }
        fileName += ".pdf";

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=" + fileName);

        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            if (!institutionName.isEmpty()) {
                document.add(new Paragraph(institutionName, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new Paragraph("Stock Transfer Report By Bill", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            document.add(new Paragraph("Date: " + sdf.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            Map<String, Object> filters = getFiltersForStockTrasnferReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {    
                document.add(infoTable);
            }

            PdfPTable table = new PdfPTable(10);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            columnWidths = new float[]{4f, 4f, 4f, 4f, 4f, 4f, 4f, 4f, 4f, 4f};
            headers = new String[]{"Issue/Receive Department", "Bill No", "Date", "Ref Bill No", "Ref Bill Approved Date", "Cost Value", "Purchase Value", "Retail Value", "Transaction Value", "Net Total"};
            table.setWidths(columnWidths);

            for (String header : headers) {
                addCellToPdfTable(table, header, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_LEFT);
            }

            for (DepartmentWiseBill deptEntry : departmentWiseBillList) {
                BillFinanceDetails billFinanceDetails = deptEntry.getBill() != null ? deptEntry.getBill().getBillFinanceDetails() : null;
                double netTotal = deptEntry.getBill() != null ? deptEntry.getBill().getNetTotal() : 0;
                BigDecimal totalCostValue = (billFinanceDetails != null)
                        ? billFinanceDetails.getTotalCostValue()
                        : null;

                addCellToPdfTable(table, (deptEntry.getBill() != null && deptEntry.getBill().getToDepartment() != null && deptEntry.getBill().getToDepartment().getName() != null) ? deptEntry.getBill().getToDepartment().getName()  : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, deptEntry.getBillId() != null ? deptEntry.getBillId() : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, deptEntry.getCreatedDate() != null ? sdf.format(deptEntry.getCreatedDate()) : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, deptEntry.getBackwardReferenceBillId() != null ? deptEntry.getBackwardReferenceBillId() : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, (deptEntry.getBackwardReferenceBill() != null && deptEntry.getBackwardReferenceBill().getCreatedAt()  != null) ? sdf.format(deptEntry.getBackwardReferenceBill().getCreatedAt()) : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, (totalCostValue != null) ? String.format("%,.2f", deptEntry.getBill().getBillFinanceDetails().getTotalCostValue()) : "", FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, (billFinanceDetails != null && billFinanceDetails.getTotalPurchaseValue() != null) ? String.format("%,.2f", billFinanceDetails.getTotalPurchaseValue()) : "", FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, (billFinanceDetails != null && billFinanceDetails.getTotalRetailSaleValue() != null) ? String.format("%,.2f", billFinanceDetails.getTotalRetailSaleValue()) : "", FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);

                if (totalCostValue != null) {
                    if ((netTotal < 0 & totalCostValue.compareTo(BigDecimal.ZERO) > 0) || (netTotal > 0 & totalCostValue.compareTo(BigDecimal.ZERO) < 0)) {
                        addCellToPdfTable(table, String.format("%,.2f", totalCostValue.negate()), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                    } else {
                        addCellToPdfTable(table, String.format("%,.2f", totalCostValue), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                    }
                } else {
                    addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                }

                addCellToPdfTable(table, String.format("%,.2f", netTotal), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
            }

            PdfPCell totalLabelCell = new PdfPCell(new Phrase("", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8)));
            totalLabelCell.setColspan(5);
            totalLabelCell.setBackgroundColor(BaseColor.LIGHT_GRAY);
            table.addCell(totalLabelCell);
            addCellToPdfTable(table, String.format("%,.2f", billTableCostTotal), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);

            addCellToPdfTable(table, String.format("%,.2f", billTablePurchaseTotal), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
            addCellToPdfTable(table, String.format("%,.2f", billTableRetailTotal), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
            addCellToPdfTable(table, String.format("%,.2f", totalCostValue), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
            addCellToPdfTable(table, String.format("%,.2f", totalPurchase), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);

            document.add(table);
            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error exporting Stock Transfer By Bill Report to PDF", e);
        }
    }

    // PDF Export: info table creation using filters
    public PdfPTable createInfoTablePdfExport(SimpleDateFormat sdf, Map<String, Object> filters)
            throws DocumentException {

        if (filters == null || filters.isEmpty()) {
            return null; // or return an empty table if you prefer
        }
        PdfPTable infoTable = new PdfPTable(11);
        infoTable.setWidthPercentage(100);
        infoTable.setSpacingAfter(10);

        float[] colWidths = {1.5f, 2f, 0.1f, 1.5f, 2f, 0.1f, 1.5f, 2f, 0.1f, 1.5f, 2f};
        infoTable.setWidths(colWidths);

        com.itextpdf.text.Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
        com.itextpdf.text.Font dataFont = FontFactory.getFont(FontFactory.HELVETICA, 8);

        int pairsInRow = 0;  

        for (Map.Entry<String, Object> entry : filters.entrySet()) {

            // LABEL
            PdfPCell labelCell = new PdfPCell(new Phrase(entry.getKey(), labelFont));
            infoTable.addCell(labelCell);

            // VALUE
            String valueText = "";
            Object value = entry.getValue();

            if (value != null) {
                valueText = value.toString();
            }

            PdfPCell valueCell = new PdfPCell(new Phrase(valueText, dataFont));
            infoTable.addCell(valueCell);

            pairsInRow++;

            // Add spacer only if NOT the 4th pair
            if (pairsInRow < 4) {
                PdfPCell spacer = new PdfPCell(new Phrase(" "));
                infoTable.addCell(spacer);
            }

            // Reset after 4 pairs
            if (pairsInRow == 4) {
                pairsInRow = 0;
            }
        }

        // Fill remaining cells in last row 
        if (pairsInRow > 0) {
            int remainingPairs = 4 - pairsInRow;

            for (int i = 0; i < remainingPairs; i++) {
                PdfPCell emptyLabel = new PdfPCell(new Phrase(" "));
                infoTable.addCell(emptyLabel);

                PdfPCell emptyValue = new PdfPCell(new Phrase(" "));
                infoTable.addCell(emptyValue);

                if (i < remainingPairs - 1) {
                    PdfPCell spacer = new PdfPCell(new Phrase(" "));
                    infoTable.addCell(spacer);
                }
            }
        }

        return infoTable;

    }

    // Filters for Stock Transfer Report
    public Map<String, Object> getFiltersForStockTrasnferReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();
        
        String finalReportType;
        if (reportType == null) {
            finalReportType = "None";
        } else {
            switch (reportType) {
                case "summeryReport":
                    finalReportType = "Summary";
                    break;
                case "detailReport":
                    finalReportType = "Detail";
                    break;
                case "byBill":
                    finalReportType = "Bill";
                    break;
                case "breakdownSummary":
                    finalReportType = "Breakdown Summary";
                    break;
                default:
                    finalReportType = "None"; // Use raw value if it doesn't match known types
            }
        }
        filters.put("Report Type", finalReportType);

        filters.put("From Date", fromDate != null ? sdf.format(fromDate) : "None");
        filters.put("To Date", toDate != null ? sdf.format(toDate) : "None");
        filters.put("Issuing/Returning Institution", fromInstitution != null ? fromInstitution.getName() : "All");
        filters.put("Issuing/Returning Site", fromSite != null ? fromSite.getName() : "All");
        filters.put("Issuing/Returning Department", fromDepartment != null ? fromDepartment.getName() : "All");
        filters.put("Receiving Institution", toInstitution != null ? toInstitution.getName() : "All");
        filters.put("Receiving Site", toSite != null ? toSite.getName() : "All");
        filters.put("Receiving Department", toDepartment != null ? toDepartment.getName() : "All");
        filters.put("Category", category != null ? category.getName() : "All");
        filters.put("Dosage Form", dosageForm != null ? dosageForm.getName() : "All");
        filters.put("Item Name/Code", item != null ? item.getName() + " / " + item.getCode() : "-");
        filters.put("Transfer", transferType != null ?  transferType.equals("receive") ? "Receive" : "Issue" : "-");
        filters.put("Department Type", getSelectedDepartmentTypesString());
        
        return filters;
    }

    // Stock_transfer_report_bybill excel file name
    public String getStockTransferByBillExcelFileName() {
        String filename = "Stock_Transfer_Report_By_Bill";
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        if (transferType != null) {
            filename += "_" + (transferType.equals("receive") ? "Receive" : "Issue");
        }
        if (dates != null && !dates.isEmpty()) {
            filename += "_" + dates;
        }
        return filename;
    }

    // Helper method to convert selected department types to a comma-separated string
    public String getSelectedDepartmentTypesString() {

        if (selectedDepartmentTypes == null || selectedDepartmentTypes.isEmpty()) {
            return "All";
        }

        StringBuilder result = new StringBuilder();

        for (int i = 0; i < selectedDepartmentTypes.size(); i++) {
            DepartmentType dt = selectedDepartmentTypes.get(i);

            if (dt != null && dt.getLabel() != null) {
                result.append(dt.getLabel());
            }

            if (i < selectedDepartmentTypes.size() - 1) {
                result.append(", ");
            }
        }

        return result.toString();
    }

    // Excel Export: stock_summary_report_summaryReport
    public void exportStockTransferSummaryReportToExcel() {
        if (departmentSummaries == null || departmentSummaries.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String filename = "Stock_Transfer_Summary_Report";
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        if (transferType != null) {
            filename += "_" + (transferType.equals("receive") ? "Receive" : "Issue");
        }
        if (dates != null && !dates.isEmpty()) {
            filename += "_" + dates;
        }
        filename += ".xlsx";

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=" + filename);

        Map<String, Object> filters = getFiltersForStockTrasnferReport();

        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {

            XSSFSheet sheet = workbook.createSheet("Stock Transfer Summary Report");
            int rowIndex = 0;

            if (filters != null && !filters.isEmpty()) {
                rowIndex = addMetaDataToExcelSheet(workbook, sheet, rowIndex, "Stock Transfer Report", filters);
            }

            Font boldFont = workbook.createFont();
            boldFont.setBold(true);

            CellStyle headerCellStyle = workbook.createCellStyle();
            headerCellStyle.setFont(boldFont);
            headerCellStyle.setFillForegroundColor(IndexedColors.GREY_50_PERCENT.getIndex());
            headerCellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            CellStyle mainRowCellStyle = workbook.createCellStyle();
            mainRowCellStyle.setFont(boldFont);
            mainRowCellStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            mainRowCellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            
            // Create header row
            Row headerRow = sheet.createRow(rowIndex++);
            // Category / From Department / To Department carry the row-expansion breakdown shown on screen
            createCell(headerRow, 0, "Store", headerCellStyle);
            createCell(headerRow, 1, "Category", headerCellStyle);
            createCell(headerRow, 2, "From Department", headerCellStyle);
            createCell(headerRow, 3, "To Department", headerCellStyle);
            createCell(headerRow, 4, "Purchase Value", headerCellStyle);

            boolean costingEnabled = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);
            if (costingEnabled) {
                createCell(headerRow, 5, "Cost Value", headerCellStyle);
                createCell(headerRow, 6, "Retail Sale Value", headerCellStyle);
                createCell(headerRow, 7, "Good In Transit Amount", headerCellStyle);
            } else {
                createCell(headerRow, 5, "Retail Sale Value", headerCellStyle);
                createCell(headerRow, 6, "Good In Transit Amount", headerCellStyle);
            }

            PharmacySummery totalSummary = null;

            for (PharmacySummery deptEntry : departmentSummaries) {
                // The "Total" entry is written once, as the Grand Total row after the loop
                if (deptEntry.getDepartmentName() != null && deptEntry.getDepartmentName().equals("Total")) {
                    totalSummary = deptEntry;
                    continue;
                }

                Row dataRow = sheet.createRow(rowIndex++);
                int colIndex = 0;

                createCell(dataRow, colIndex++, (deptEntry.getDepartmentName() != null ? deptEntry.getDepartmentName() : "-"), mainRowCellStyle);
                createCell(dataRow, colIndex++, "", mainRowCellStyle);
                createCell(dataRow, colIndex++, "", mainRowCellStyle);
                createCell(dataRow, colIndex++, "", mainRowCellStyle);
                createCell(dataRow, colIndex++, (deptEntry.getTotalPurchaseValue() != null ? deptEntry.getTotalPurchaseValue().doubleValue() : 0), mainRowCellStyle);

                if (costingEnabled) {
                    createCell(dataRow, colIndex++, (deptEntry.getTotalCostValue() != null ? deptEntry.getTotalCostValue().doubleValue() : 0), mainRowCellStyle);
                }

                createCell(dataRow, colIndex++, (deptEntry.getTotalRetailSaleValue() != null ? deptEntry.getTotalRetailSaleValue().doubleValue() : 0), mainRowCellStyle);
                createCell(dataRow, colIndex++, ( deptEntry.getGoodInTransistAmount()), mainRowCellStyle);

                // Summary breakdown
                if (deptEntry.getSummeriesMap() == null || deptEntry.getSummeriesMap().isEmpty()) {
                    continue;
                }

                for (Map.Entry<String, List<PharmacySummery>> entry : deptEntry.getSummeriesMap().entrySet()) {
                    String categoryName = entry.getKey();
                    List<PharmacySummery> sumList = entry.getValue();
                    
                    if (sumList == null || sumList.isEmpty()) {
                        continue;
                    }

                    for (PharmacySummery summery : sumList) {
                        Row summaryRow = sheet.createRow(rowIndex++);
                        int summaryColIndex = 0;

                        createCell(summaryRow, summaryColIndex++, "", null);
                        createCell(summaryRow, summaryColIndex++, categoryName != null ? categoryName : "", null);
                        createCell(summaryRow, summaryColIndex++, summery.getIssuedDeptName() != null ? summery.getIssuedDeptName() : "", null);
                        createCell(summaryRow, summaryColIndex++, summery.getReceivedDeptName() != null ? summery.getReceivedDeptName() : "", null);
                        createCell(summaryRow, summaryColIndex++, (summery.getTotalPurchaseValue() != null ? summery.getTotalPurchaseValue().doubleValue() : 0), null);

                        if (costingEnabled) {
                            createCell(summaryRow, summaryColIndex++, (summery.getTotalCostValue() != null ? summery.getTotalCostValue().doubleValue() : 0), null);
                        }

                        createCell(summaryRow, summaryColIndex++, (summery.getTotalRetailSaleValue() != null ? summery.getTotalRetailSaleValue().doubleValue() : 0), null);
                        createCell(summaryRow, summaryColIndex++, "", null);
                    }
                }
            }

            if (totalSummary != null) {
                Row totalRow = sheet.createRow(rowIndex++);
                int colIndex = 0;

                createCell(totalRow, colIndex++, "Grand Total", mainRowCellStyle);
                createCell(totalRow, colIndex++, "", mainRowCellStyle);
                createCell(totalRow, colIndex++, "", mainRowCellStyle);
                createCell(totalRow, colIndex++, "", mainRowCellStyle);
                createCell(totalRow, colIndex++, (totalSummary.getTotalPurchaseValue() != null ? totalSummary.getTotalPurchaseValue().doubleValue() : 0), mainRowCellStyle);

                if (costingEnabled) {
                    createCell(totalRow, colIndex++, (totalSummary.getTotalCostValue() != null ? totalSummary.getTotalCostValue().doubleValue() : 0), mainRowCellStyle);
                }

                createCell(totalRow, colIndex++, (totalSummary.getTotalRetailSaleValue() != null ? totalSummary.getTotalRetailSaleValue().doubleValue() : 0), mainRowCellStyle);
                createCell(totalRow, colIndex++, ( totalSummary.getGoodInTransistAmount()), mainRowCellStyle);
            }

            int totalCols = costingEnabled ? 8 : 7;
            for (int i = 0; i < totalCols; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error exporting Stock Transfer Summary Report to Excel", e);
        }
    }

    // Excel Export: stock_trasnfer_report_byBill
    public void postProcessStockTransferByBillExcel(Object document) {
        if (document == null) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Document is null in postProcessStockTransferByBillExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "Stock Transfer Report By Bill");
        sheet.shiftRows(0, sheet.getLastRowNum(), 8);

        Map<String, Object> filters = getFiltersForStockTrasnferReport();
        if (filters != null && !filters.isEmpty()) {
            addMetaDataToExcelSheet(workbook, sheet, 0, "Stock Transfer Report By Bill", filters);
        }
        
    }

    // Excel Export: Consumption Report By Bill
    public void postProcessConsumptionByBillExcel(Object document) {
        if (document == null || !(document instanceof XSSFWorkbook)) {
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "Consumption Report By Bill");

        // Apply number format to Purchase Value (col 4), Cost Value (col 5), Retail Value (col 6)
        XSSFCellStyle amountStyle = workbook.createCellStyle();
        amountStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));

        int[] numericColumns = {4, 5, 6};
        // Start from row 1 (skip header row 0)
        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            for (int colIdx : numericColumns) {
                Cell cell = row.getCell(colIdx);
                if (cell == null) {
                    continue;
                }
                if (cell.getCellType() == CellType.STRING) {
                    String val = cell.getStringCellValue();
                    if (val != null && !val.isEmpty()) {
                        try {
                            String cleaned = val.replace(",", "");
                            double numVal = Double.parseDouble(cleaned);
                            cell.setCellValue(numVal);
                            cell.setCellStyle(amountStyle);
                        } catch (NumberFormatException e) {
                            // leave as-is (e.g. footer text)
                        }
                    }
                } else if (cell.getCellType() == CellType.NUMERIC) {
                    cell.setCellStyle(amountStyle);
                }
            }
        }

        // Add filter header rows
        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy hh:mm a");
        int headerRows = 2; // title + date range
        if (institution != null) headerRows++;
        if (site != null) headerRows++;
        if (dept != null) headerRows++;
        if (category != null) headerRows++;
        if (dosageForm != null) headerRows++;
        if (item != null) headerRows++;
        if (toDepartment != null) headerRows++;
        if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) headerRows++;
        headerRows++; // blank row before data

        sheet.shiftRows(0, sheet.getLastRowNum(), headerRows);

        XSSFCellStyle titleStyle = workbook.createCellStyle();
        Font titleFont = workbook.createFont();
        titleFont.setBold(true);
        titleFont.setFontHeightInPoints((short) 14);
        titleStyle.setFont(titleFont);

        int rowIndex = 0;
        Row titleRow = sheet.createRow(rowIndex++);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue("Consumption Report - By Bill");
        titleCell.setCellStyle(titleStyle);

        Row dateRow = sheet.createRow(rowIndex++);
        dateRow.createCell(0).setCellValue("From: " + sdf.format(getFromDate()) + "    To: " + sdf.format(getToDate()));

        if (institution != null) {
            sheet.createRow(rowIndex++).createCell(0).setCellValue("Institution: " + institution.getName());
        }
        if (site != null) {
            sheet.createRow(rowIndex++).createCell(0).setCellValue("Site: " + site.getName());
        }
        if (dept != null) {
            sheet.createRow(rowIndex++).createCell(0).setCellValue("Department: " + dept.getName());
        }
        if (category != null) {
            sheet.createRow(rowIndex++).createCell(0).setCellValue("Category: " + category.getName());
        }
        if (dosageForm != null) {
            sheet.createRow(rowIndex++).createCell(0).setCellValue("Dosage Form: " + dosageForm.getName());
        }
        if (item != null) {
            sheet.createRow(rowIndex++).createCell(0).setCellValue("Item: " + item.getName());
        }
        if (toDepartment != null) {
            sheet.createRow(rowIndex++).createCell(0).setCellValue("Consumption Department: " + toDepartment.getName());
        }
        if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
            sheet.createRow(rowIndex++).createCell(0).setCellValue("Department Types: " + getSelectedDepartmentTypesString());
        }

        // Footer with printed time and user
        int footerRowIndex = sheet.getLastRowNum() + 2;
        Row footerRow = sheet.createRow(footerRowIndex);
        footerRow.createCell(0).setCellValue("Printed on: " + sdf.format(new Date()));
        if (sessionController != null && sessionController.getLoggedUser() != null) {
            footerRow.createCell(3).setCellValue("Printed by: " + sessionController.getLoggedUser().getName());
        }
    }

    // PDF Export: Consumption Report By Bill
    public void exportConsumptionReportByBillToPdf() {
        if (pharmacyRows == null || pharmacyRows.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=Consumption_Report_By_Bill.pdf");
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy hh:mm a");
            DecimalFormat decimalFormat = new DecimalFormat("#,##0.00");

            com.itextpdf.text.Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            com.itextpdf.text.Font filterFont = FontFactory.getFont(FontFactory.HELVETICA, 9);
            com.itextpdf.text.Font filterBoldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            com.itextpdf.text.Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            com.itextpdf.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 8);

            // Title
            Paragraph title = new Paragraph("Consumption Report - By Bill", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(10);
            document.add(title);

            // Filter details
            Paragraph datePara = new Paragraph();
            datePara.add(new Phrase("From: ", filterBoldFont));
            datePara.add(new Phrase(sdf.format(getFromDate()), filterFont));
            datePara.add(new Phrase("    To: ", filterBoldFont));
            datePara.add(new Phrase(sdf.format(getToDate()), filterFont));
            document.add(datePara);

            if (institution != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Institution: ", filterBoldFont));
                p.add(new Phrase(institution.getName(), filterFont));
                document.add(p);
            }
            if (site != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Site: ", filterBoldFont));
                p.add(new Phrase(site.getName(), filterFont));
                document.add(p);
            }
            if (dept != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Department: ", filterBoldFont));
                p.add(new Phrase(dept.getName(), filterFont));
                document.add(p);
            }
            if (category != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Category: ", filterBoldFont));
                p.add(new Phrase(category.getName(), filterFont));
                document.add(p);
            }
            if (dosageForm != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Dosage Form: ", filterBoldFont));
                p.add(new Phrase(dosageForm.getName(), filterFont));
                document.add(p);
            }
            if (item != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Item: ", filterBoldFont));
                p.add(new Phrase(item.getName(), filterFont));
                document.add(p);
            }
            if (toDepartment != null) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Consumption Department: ", filterBoldFont));
                p.add(new Phrase(toDepartment.getName(), filterFont));
                document.add(p);
            }
            if (selectedDepartmentTypes != null && !selectedDepartmentTypes.isEmpty()) {
                Paragraph p = new Paragraph();
                p.add(new Phrase("Department Types: ", filterBoldFont));
                p.add(new Phrase(getSelectedDepartmentTypesString(), filterFont));
                document.add(p);
            }

            document.add(new Paragraph(" "));

            // Table
            PdfPTable table = new PdfPTable(7);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{2.5f, 2.5f, 1.5f, 1.5f, 1.5f, 1.5f, 2.0f});

            String[] headers = {"Bill No", "Consumption Dept", "Request No", "Purchase Value", "Cost Value", "Retail Value", "Created Date"};
            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(header, boldFont));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setBackgroundColor(BaseColor.LIGHT_GRAY);
                table.addCell(cell);
            }

            if (pharmacyRows != null) {
                for (PharmacyRow row : pharmacyRows) {
                    if (row == null || row.getBill() == null) {
                        continue;
                    }
                    Bill bill = row.getBill();

                    table.addCell(new PdfPCell(new Phrase(bill.getDeptId() != null ? bill.getDeptId() : "", normalFont)));
                    table.addCell(new PdfPCell(new Phrase(bill.getToDepartment() != null ? bill.getToDepartment().getName() : "", normalFont)));
                    table.addCell(new PdfPCell(new Phrase(bill.getInvoiceNumber() != null ? bill.getInvoiceNumber() : "", normalFont)));

                    PdfPCell purchaseCell = new PdfPCell(new Phrase(
                            decimalFormat.format(row.getConsumptionPurchaseValue()), normalFont));
                    purchaseCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                    table.addCell(purchaseCell);

                    PdfPCell costCell = new PdfPCell(new Phrase(
                            decimalFormat.format(row.getConsumptionCostValue()), normalFont));
                    costCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                    table.addCell(costCell);

                    PdfPCell retailCell = new PdfPCell(new Phrase(
                            decimalFormat.format(row.getConsumptionRetailValue()), normalFont));
                    retailCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                    table.addCell(retailCell);

                    table.addCell(new PdfPCell(new Phrase(
                            bill.getCreatedAt() != null ? sdf.format(bill.getCreatedAt()) : "", normalFont)));
                }
            }

            // Grand Total row
            PdfPCell totalLabelCell = new PdfPCell(new Phrase("Grand Total:", boldFont));
            totalLabelCell.setColspan(3);
            totalLabelCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            table.addCell(totalLabelCell);

            PdfPCell totalPurchaseCell = new PdfPCell(new Phrase(decimalFormat.format(totalPurchase), boldFont));
            totalPurchaseCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            table.addCell(totalPurchaseCell);

            PdfPCell totalCostCell = new PdfPCell(new Phrase(decimalFormat.format(totalCostValue), boldFont));
            totalCostCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            table.addCell(totalCostCell);

            PdfPCell totalRetailCell = new PdfPCell(new Phrase(decimalFormat.format(totalRetailValue), boldFont));
            totalRetailCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            table.addCell(totalRetailCell);

            table.addCell(new PdfPCell(new Phrase("", boldFont)));

            document.add(table);

            // Footer
            document.add(new Paragraph(" "));
            String userName = sessionController != null && sessionController.getLoggedUser() != null
                    ? sessionController.getLoggedUser().getName() : "";
            Paragraph footerPara = new Paragraph();
            footerPara.add(new Phrase("Printed by: " + userName, filterFont));
            footerPara.add(new Phrase("    Printed on: " + sdf.format(new Date()), filterFont));
            document.add(footerPara);

            document.close();
            out.flush();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, e.getMessage(), e);
            context.responseComplete();
        }
    }

    // Excel Export: filter info to excel
    public int addMetaDataToExcelSheet(XSSFWorkbook wb, XSSFSheet sheet, int rowIndex, String title, Map<String, Object> filters) {
        if (wb == null || sheet == null || title == null) {
            return rowIndex;
        }
        if (rowIndex < 0) {
            return 0;
        }
        
        // Bold style for labels
        CellStyle headerStyle = wb.createCellStyle();
        Font headerFont = wb.createFont();
        headerFont.setFontHeightInPoints((short) 14);
        headerFont.setBold(true);
        headerStyle.setFont(headerFont);
        headerStyle.setAlignment(HorizontalAlignment.CENTER);
        Font metaFontBold = wb.createFont();
        metaFontBold.setBold(true);
        CellStyle metaStyleBold = wb.createCellStyle();
        metaStyleBold.setFont(metaFontBold);

        CellStyle instStyle = wb.createCellStyle();
        Font instFont = wb.createFont();
        instFont.setFontHeightInPoints((short) 16);
        instFont.setBold(true);
        instStyle.setFont(instFont);
        instStyle.setAlignment(HorizontalAlignment.CENTER);

        String institutionName = sessionController.getInstitution() != null
                ? sessionController.getInstitution().getName()
                : "";

        if (!institutionName.isEmpty()) {
            sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, 7));
            Row institutionRow = sheet.createRow(rowIndex++);
            Cell institutionCell = institutionRow.createCell(0);
            institutionCell.setCellValue(institutionName);
            institutionCell.setCellStyle(instStyle);
        }

        if (title != null && !title.isEmpty()) {
            sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, 7));
            Row titleRow = sheet.createRow(rowIndex++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(title);
            titleCell.setCellStyle(headerStyle);
        }
        
        int pairCounter = 0;
        Row row = sheet.createRow(rowIndex++);

        for (Map.Entry<String, Object> entry : filters.entrySet()) {

            // LABEL CELL
            Cell labelCell = row.createCell(pairCounter * 3);
            labelCell.setCellValue(entry.getKey());
            labelCell.setCellStyle(metaStyleBold);

            // VALUE CELL
            Cell valueCell = row.createCell(pairCounter * 3 + 1);
            Object value = entry.getValue();

            if (value instanceof Date) {
                valueCell.setCellValue(new SimpleDateFormat("dd MMM yyyy hh:mm a").format(value));
            } else {
                valueCell.setCellValue((value != null) ? value.toString() : "");
            } 

            pairCounter++;

            // Start new row after 3 pairs
            if (pairCounter == 3) {
                pairCounter = 0;
                row = sheet.createRow(rowIndex++);
            }
        }

        // blank row after metadata
        rowIndex++;

        return rowIndex;
    }
    
    // Transfer type label for before stock taking report
    public String getTransferTypeForBeforeStockTakingReport() {
        if (transferType == null) {
            return "-";
        }
        switch (transferType) {
            case "equal":
                return "Equal to";
            case "notEqual":
                return "Not Equal To";
            case "gThan":
                return "Greater than";
            case "lThan":
                return "Less than";
            case "gThanOrEqual":
                return "Greater than or Equal to";
            case "lThanOrEqual":
                return "Less than or Equal to";
            default:
                return "-";
        }
    }

    // Filters for grn_return_variance_report
    public Map<String, Object> getFiltersForGrnReturnVarianceReport() {
        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("From Date", fromDate != null ? sdf.format(fromDate) : "None");
        filters.put("To Date", toDate != null ? sdf.format(toDate) : "None");
        filters.put("Institution", institution != null ? institution.getName() : "All");
        filters.put("Site", site != null ? site.getName() : "All");
        filters.put("Department", dept != null ? dept.getName() : "All");
        filters.put("Payment Method", paymentMethod != null ? paymentMethod.getLabel() : "All");
        filters.put("Supplier", fromInstitution != null ? fromInstitution.getName() : "All");
        
        return filters;
    }

    // Filters for before_stock_taking_report
    public Map<String, Object> getFiltersBeforeStockTakingReport() {
        Map<String, Object> filters = new LinkedHashMap<>();

        filters.put("System Stock", getTransferTypeForBeforeStockTakingReport());
        filters.put("Stock Quantity", String.format("%.2f", qty));
        filters.put("Department", dept != null ? dept.getName() : "All");
        filters.put("Category", category != null ? category.getName() : "All");
        
        return filters;
    }

    // PDF export: grn_return_variable_report
    public void exportGrnReturnVarianceReportToPDF() {
        if (bills == null || bills.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/pdf");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=GRN_Return_Variance_Report_" + dates + ".pdf");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=GRN_Return_Variance_Report.pdf");
        }

        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            if (!institutionName.isEmpty()) {
                document.add(new Paragraph(institutionName, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new Paragraph("GRN Return Variance Report", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            document.add(new Paragraph("Date: " + sdf.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            int columnCount = 13;

            Map<String, Object> filters = getFiltersForGrnReturnVarianceReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {    
                document.add(infoTable);
            }

            PdfPTable table = new PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            columnWidths = new float[]{4f, 4f, 4f, 4f, 3f, 3f, 3f, 3f, 3f, 3f, 3f, 3f, 3f};
            headers = new String[]{"Supplier", "Department", "GRN Bill No", "GRN Return Bill No", "GRN Net Total", "GRN Date",  "Return Date", "GRN Payment Method", "Return Amount", "Actual Net Value", "Net Value Adjustment", "Return Comments", "Return Payment Methods"};

            table.setWidths(columnWidths);

            for (String header : headers) {
                addCellToPdfTable(table, header, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_CENTER);
            }

            for (Bill b : bills) {
                Bill referenceBill = b.getReferenceBill();
                BillFinanceDetails billFinanceDetails = b.getBillFinanceDetails();

                addCellToPdfTable(table, (b.getToInstitution() != null && b.getToInstitution().getName() != null) ? b.getToInstitution().getName() : ((b.getFromInstitution() != null && b.getFromInstitution().getName() != null) ? b.getFromInstitution().getName() : ""), FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, (b.getDepartment() != null && b.getDepartment().getName() != null) ? b.getDepartment().getName() : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, (referenceBill != null && referenceBill.getDeptId() != null) ? referenceBill.getDeptId() : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, (b.getDeptId() != null) ? b.getDeptId() : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, referenceBill != null ? String.format("%,.2f", Math.abs(referenceBill.getNetTotal())) : "0.0", FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, (referenceBill != null && referenceBill.getCreatedAt()  != null) ? sdf.format(referenceBill.getCreatedAt()) : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, b.getCreatedAt() != null ? sdf.format(b.getCreatedAt()) : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, (referenceBill != null && referenceBill.getPaymentMethod() != null) ? referenceBill.getPaymentMethod().getLabel() : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, (billFinanceDetails != null && billFinanceDetails.getNetTotal() != null) ? String.format("%,.2f", billFinanceDetails.getNetTotal()) : String.format("%,.2f", b.getNetTotal()), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, (billFinanceDetails != null && billFinanceDetails.getActualNetValue() != null) ? String.format("%,.2f", billFinanceDetails.getActualNetValue()) : "0.0", FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, (billFinanceDetails != null && billFinanceDetails.getNetValueAdjustment() != null) ? String.format("%,.2f", billFinanceDetails.getNetValueAdjustment()) : "0.0", FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, (b.getComments() != null) ? b.getComments() : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
                addCellToPdfTable(table, (b.getPaymentMethod() != null) ? b.getPaymentMethod().getLabel() : "", FontFactory.getFont(FontFactory.HELVETICA, 8));
            }

            PdfPCell totalLabelCell = new PdfPCell(new Phrase("Total", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8)));
            totalLabelCell.setColspan(4);
            totalLabelCell.setBackgroundColor(BaseColor.LIGHT_GRAY);
            table.addCell(totalLabelCell);
            addCellToPdfTable(table, String.format("%,.2f", totalGrnNetTotalAbsolute), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
            addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_CENTER);
            addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_CENTER);
            addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_CENTER);

            addCellToPdfTable(table, String.format("%,.2f", totalReturnAmount), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
            addCellToPdfTable(table, String.format("%,.2f", totalActualNetValue), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
            addCellToPdfTable(table, String.format("%,.2f", totalNetValueAdjustment), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);

            addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_CENTER);
            addCellToPdfTable(table, "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), BaseColor.LIGHT_GRAY, Element.ALIGN_CENTER);

            document.add(table);
            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error exporting GRN Return Variance Report to PDF", e);
        }
    }
    
    // Excel Export: Grn Return Variance Report
    public void exportGrnReturnVarianceReportToExcel() {
        if (bills == null || bills.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        if (dates != null && !dates.isEmpty()) {
            response.setHeader("Content-Disposition", "attachment; filename=GRN_Return_Variance_Report_" + dates + ".xlsx");
        } else {
            response.setHeader("Content-Disposition", "attachment; filename=GRN_Return_Variance_Report.xlsx");
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        Map<String, Object> filters = getFiltersForGrnReturnVarianceReport();

        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {

            XSSFSheet sheet = workbook.createSheet("GRN Return Variance Report");
            int rowIndex = 0;

            if (filters != null && !filters.isEmpty()) {
                rowIndex = addMetaDataToExcelSheet(workbook, sheet, rowIndex, "GRN Return Variance Report", filters);
            }
            
            // Create header row
            Row headerRow = sheet.createRow(rowIndex++);
            headerRow.createCell(0).setCellValue("Supplier");
            headerRow.createCell(1).setCellValue("Department");
            headerRow.createCell(2).setCellValue("GRN Bill No");
            headerRow.createCell(3).setCellValue("GRN Return Bill No");
            headerRow.createCell(4).setCellValue("GRN Net Total");
            headerRow.createCell(5).setCellValue("GRN Date");
            headerRow.createCell(6).setCellValue("Return Date");
            headerRow.createCell(7).setCellValue("GRN Payment Method");
            headerRow.createCell(8).setCellValue("Return Amount");
            headerRow.createCell(9).setCellValue("Actual Net Rate");
            headerRow.createCell(10).setCellValue("Net Value Adjustment");
            headerRow.createCell(11).setCellValue("Return Comments");
            headerRow.createCell(12).setCellValue("Return Payment Method"); 

            for (Bill b : bills) {
                Row dataRow = sheet.createRow(rowIndex++);
                int colIndex = 0;
                
                BillFinanceDetails bfd = b.getBillFinanceDetails();
                Bill rb = b.getReferenceBill();

                dataRow.createCell(colIndex++).setCellValue(b.getToInstitution() != null ? (b.getToInstitution().getName() != null ? b.getToInstitution().getName() : "-") : b.getFromInstitution() != null ? (b.getFromInstitution().getName() != null ? b.getFromInstitution().getName() : "-") : "-");
                dataRow.createCell(colIndex++).setCellValue((b.getDepartment() != null && b.getDepartment().getName() != null) ? b.getDepartment().getName() : "-");
                dataRow.createCell(colIndex++).setCellValue((rb != null && rb.getDeptId() != null) ? rb.getDeptId() : "-");
                dataRow.createCell(colIndex++).setCellValue((b.getDeptId() != null) ? b.getDeptId() : "-");
                dataRow.createCell(colIndex++).setCellValue(rb != null ? Math.abs(rb.getNetTotal()): 0);
                dataRow.createCell(colIndex++).setCellValue(rb != null && rb.getCreatedAt() != null ? sdf.format(rb.getCreatedAt()) : "-");
                dataRow.createCell(colIndex++).setCellValue(b.getCreatedAt() != null ? sdf.format(b.getCreatedAt()) : "-");
                dataRow.createCell(colIndex++).setCellValue(rb != null && rb.getPaymentMethod() != null ? rb.getPaymentMethod().getLabel() : "-");
                dataRow.createCell(colIndex++).setCellValue(bfd != null && bfd.getNetTotal() != null ? bfd.getNetTotal().doubleValue() : b.getNetTotal());
                dataRow.createCell(colIndex++).setCellValue(bfd != null && bfd.getActualNetValue() != null ? bfd.getActualNetValue().doubleValue() : 0);
                dataRow.createCell(colIndex++).setCellValue(bfd != null && bfd.getNetValueAdjustment() != null ? bfd.getNetValueAdjustment().doubleValue() : 0);
                dataRow.createCell(colIndex++).setCellValue(b.getComments() != null ? b.getComments() : "-");
                dataRow.createCell(colIndex++).setCellValue(b.getPaymentMethod() != null ? b.getPaymentMethod().getLabel() : "-");
            }

            Row footerRow = sheet.createRow(rowIndex++);
            footerRow.createCell(0).setCellValue("Total");
            footerRow.createCell(4).setCellValue(totalGrnNetTotalAbsolute);
            footerRow.createCell(8).setCellValue(totalReturnAmount);
            footerRow.createCell(9).setCellValue(totalActualNetValue);
            footerRow.createCell(10).setCellValue(totalNetValueAdjustment);

            workbook.write(out);
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error exporting GRN Return Variance Report to Excel", e);
        }
    }


    // PDF Export: Before Stock Taking Report
    public void exportBeforeStockTakingReportToPDF() {
        if (stockList == null || stockList.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=Before_Stock_Taking_Report.pdf");

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        com.itextpdf.text.Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, 8);
        com.itextpdf.text.Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            if (!institutionName.isEmpty()) {
                document.add(new Paragraph(institutionName, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new Paragraph("Before Stock Taking Report", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            document.add(new Paragraph("Date: " + sdf.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            int columnCount = 14;

            Map<String, Object> filters = getFiltersBeforeStockTakingReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {    
                document.add(infoTable);
            }

            PdfPTable table = new PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths;
            String[] headers;

            columnWidths = new float[]{2.5f, 2.5f, 4f, 4f, 2.5f, 3f, 3f, 3f, 3f, 3f, 4f, 2.5f, 4f, 3f};
            headers = new String[]{"Uniqur Id", "Item Code", "Item Name", "Locator", "Batch Code", "Expiry Date",  "System Stock", "Physical Stock", "Rate(LKR)", "Mrp(LKR)", "User", "Is Stock Adjust Required", "Remarks", "Status"};

            table.setWidths(columnWidths);

            for (String header : headers) {
                addCellToPdfTable(table, header, boldFont, BaseColor.LIGHT_GRAY, Element.ALIGN_LEFT);
            }

            for (Stock s : stockList) {
                ItemBatch ib = s.getItemBatch();
                Item item = ib != null ? ib.getItem() : null;

                addCellToPdfTable(table, String.valueOf(s.getId()), normalFont);
                addCellToPdfTable(table, item != null && item.getCode() != null ? item.getCode() : "", normalFont);
                addCellToPdfTable(table, item != null && item.getName() != null ? item.getName() : "", normalFont);
                addCellToPdfTable(table, s.getStockLocator() != null ? s.getStockLocator() : "", normalFont);
                addCellToPdfTable(table, ib != null && ib.getBatchNo() != null ? ib.getBatchNo() : "", normalFont);
                addCellToPdfTable(table, ib != null && ib.getDateOfExpire() != null ? sdf.format(ib.getDateOfExpire()) : "", normalFont);
                addCellToPdfTable(table, s.getStock() != null ? String.format("%,.2f", s.getStock()) : "", normalFont, null, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, "0.0", normalFont, null, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, ib != null ? String.format("%,.2f", ib.getPurcahseRate()) : "", normalFont, null, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, ib != null ? String.format("%,.2f", ib.getRetailsaleRate()) : "", normalFont, null, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, "", normalFont);
                addCellToPdfTable(table, "NO", normalFont);
                addCellToPdfTable(table, "", normalFont);
                addCellToPdfTable(table, "", normalFont);
            }

            document.add(table);
            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error exporting Before Stock Taking Report to PDF", e);
        }
    }

    // Excel Export: Before Stock Taking Report
    public void postProcessBeforeStockTakingReportExcel(Object document) {
        if (document == null) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Document is null in postProcessBeforeStockTakingReportExcel");
            return;
        }
        if (!(document instanceof XSSFWorkbook)) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Expected document to be an instance of XSSFWorkbook, but got: {0}", document.getClass().getName());
            return;
        }
        XSSFWorkbook workbook = (XSSFWorkbook) document;
        XSSFSheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            return;
        }

        workbook.setSheetName(0, "Before Stock Taking Report");
        sheet.shiftRows(0, sheet.getLastRowNum(), 5);

        Map<String, Object> filters = getFiltersBeforeStockTakingReport();
        if (filters != null && !filters.isEmpty()) {
            addMetaDataToExcelSheet(workbook, sheet, 0, "Before Stock Taking Report", filters);
        }
        
    }

    // PDF Export: stock_transfer_breakdown_report
    public void exportStockTransferBreakdownReportToPDF() {
        if (transferBreakdownGroups == null || transferBreakdownGroups.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        ExternalContext externalContext = context.getExternalContext();
        HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
        String fileName = "Stock_Transfer_BreakDown_Summary_Report";
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());
        if (transferType != null) {
            fileName += "_" + (transferType.equals("receive") ? "Receive" : "Issue");
        }
        if (dates != null && !dates.isEmpty()) {
            fileName += "_" + dates;
        }
        fileName += ".pdf";

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=" + fileName);

        SimpleDateFormat sdf = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());
        BaseColor mainRow = new BaseColor(240, 240, 240);
        String institutionName = sessionController.getInstitution() != null ? sessionController.getInstitution().getName() : "";  

        try (OutputStream out = response.getOutputStream()) {
            Document document = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(document, out);
            document.open();

            if (!institutionName.isEmpty()) {
                document.add(new Paragraph(institutionName, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            }
            document.add(new Paragraph("Stock Transfer Breakdown Summary Report", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            document.add(new Paragraph("Date: " + sdf.format(new Date()), FontFactory.getFont(FontFactory.HELVETICA, 12)));
            document.add(new Paragraph(" "));

            Map<String, Object> filters = getFiltersForStockTrasnferReport();
            PdfPTable infoTable = createInfoTablePdfExport(sdf, filters);
            if (infoTable != null) {    
                document.add(infoTable);
            }

            int columnCount = 5;

            PdfPTable table = new PdfPTable(columnCount);
            table.setWidthPercentage(100);

            float[] columnWidths = new float[]{6f, 3f, 3f, 3f, 3f};
            String[] headers = new String[]{(breakdownPrimaryColumnLabel != null ? breakdownPrimaryColumnLabel : "Department"), "Quantity", "Purchase Value", "Cost Value", "Retail Value"};
            table.setWidths(columnWidths);

            for (String header : headers) {
                addCellToPdfTable(table, header, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), BaseColor.LIGHT_GRAY, Element.ALIGN_CENTER);
            }

            for (TransferBreakdownGroup group : transferBreakdownGroups) {
                addCellToPdfTable(table, group.getPrimaryDepartmentName() != null ? group.getPrimaryDepartmentName() : "", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8), mainRow, Element.ALIGN_LEFT);
                addCellToPdfTable(table, String.format("%,.0f", group.getTotalQuantity()), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, String.format("%,.2f", group.getTotalPurchaseValue()), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, String.format("%,.2f", group.getTotalCostValue()), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, String.format("%,.2f", group.getTotalRetailValue()), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), mainRow, Element.ALIGN_RIGHT);

                if (group.getChildren() == null || group.getChildren().isEmpty()) {
                    continue;
                }

                for (TransferBreakdownEntry entry : group.getChildren()) {
                    addCellToPdfTable(table, " " + (entry.getSecondaryDepartmentName() != null ? entry.getSecondaryDepartmentName() : ""), FontFactory.getFont(FontFactory.HELVETICA, 8));
                    addCellToPdfTable(table, String.format("%,.0f", entry.getQuantity()), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                    addCellToPdfTable(table, String.format("%,.2f", entry.getPurchaseValue()), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                    addCellToPdfTable(table, String.format("%,.2f", entry.getCostValue()), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                    addCellToPdfTable(table, String.format("%,.2f", entry.getRetailValue()), FontFactory.getFont(FontFactory.HELVETICA, 8), null, Element.ALIGN_RIGHT);
                }
            }

            if (transferBreakdownTotals != null) {
                addCellToPdfTable(table, "Total", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), BaseColor.LIGHT_GRAY, Element.ALIGN_CENTER);
                addCellToPdfTable(table, String.format("%,.0f", transferBreakdownTotals.getTotalQuantity()), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, String.format("%,.2f", transferBreakdownTotals.getTotalPurchaseValue()), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, String.format("%,.2f", transferBreakdownTotals.getTotalCostValue()), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
                addCellToPdfTable(table, String.format("%,.2f", transferBreakdownTotals.getTotalRetailValue()), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9), BaseColor.LIGHT_GRAY, Element.ALIGN_RIGHT);
            }

            document.add(table);
            document.close();
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error exporting Stock Transfer Breakdown Report to PDF", e);
        }
    }

    // Excel Export: stock_transfer_breakdown_report
    public void exportStockTransferBreakdownReportToExcel() {
        if (transferBreakdownGroups == null || transferBreakdownGroups.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }

        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        String filename = "Stock_Transfer_BreakDown_Summary_Report";
        String dates = CommonFunctions.dateRangeForFileName(fromDate, toDate, sessionController.getApplicationPreference().getLongDateFormat());

        if (transferType != null) {
            filename += "_" + (transferType.equals("receive") ? "Receive" : "Issue");
        }
        if (dates != null && !dates.isEmpty()) {
            filename += "_" + dates;
        }
        filename += ".xlsx";

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=" + filename);

        SimpleDateFormat sdf = new SimpleDateFormat("dd MM yyyy hh:mm:ss a");
        Map<String, Object> filters = getFiltersForStockTrasnferReport();

        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {

            XSSFSheet sheet = workbook.createSheet("Stock Transfer Breakdown Summary Report");
            int rowIndex = 0;

            if (filters != null && !filters.isEmpty()) {
                rowIndex = addMetaDataToExcelSheet(workbook, sheet, rowIndex, "Stock Transfer Breakdown Summary Report", filters);
            }

            Font boldFont = workbook.createFont();
            boldFont.setBold(true);

            CellStyle headerCellStyle = workbook.createCellStyle();
            headerCellStyle.setFont(boldFont);
            headerCellStyle.setFillForegroundColor(IndexedColors.GREY_50_PERCENT.getIndex());
            headerCellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            CellStyle mainRowCellStyle = workbook.createCellStyle();
            mainRowCellStyle.setFont(boldFont);
            mainRowCellStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            mainRowCellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);


            // Create header row
            Row headerRow = sheet.createRow(rowIndex++);
            createCell(headerRow, 0, (breakdownPrimaryColumnLabel != null ? breakdownPrimaryColumnLabel : "Department"), headerCellStyle);
            createCell(headerRow, 1, "Quantity", headerCellStyle);
            createCell(headerRow, 2, "Purchase Value", headerCellStyle);
            createCell(headerRow, 3, "Cost Value", headerCellStyle);
            createCell(headerRow, 4, "Retail Value", headerCellStyle);

            for (TransferBreakdownGroup group : transferBreakdownGroups) {
                Row dataRow = sheet.createRow(rowIndex++);
                int colIndex = 0;

                createCell(dataRow, colIndex++, (group.getPrimaryDepartmentName() != null ? group.getPrimaryDepartmentName() : ""), mainRowCellStyle);
                createCell(dataRow, colIndex++, group.getTotalQuantity(), mainRowCellStyle);
                createCell(dataRow, colIndex++, group.getTotalPurchaseValue(), mainRowCellStyle);
                createCell(dataRow, colIndex++, group.getTotalCostValue(), mainRowCellStyle);
                createCell(dataRow, colIndex++, group.getTotalRetailValue(), mainRowCellStyle);

                if (group.getChildren() == null || group.getChildren().isEmpty()) {
                    continue;
                }

                for (TransferBreakdownEntry entry : group.getChildren()) {
                    Row childRow = sheet.createRow(rowIndex++);
                    int childColIndex = 0;

                    createCell(childRow, childColIndex++, entry.getSecondaryDepartmentName() != null ? entry.getSecondaryDepartmentName() : "", null);
                    createCell(childRow, childColIndex++, entry.getQuantity(), null);
                    createCell(childRow, childColIndex++, entry.getPurchaseValue(), null);
                    createCell(childRow, childColIndex++, entry.getCostValue(), null);
                    createCell(childRow, childColIndex++, entry.getRetailValue(), null);
                }
            }

            // Add totals row
            if (transferBreakdownTotals != null) {
                Row totalRow = sheet.createRow(rowIndex++);
                int totalColIndex = 0;

                createCell(totalRow, totalColIndex++, "Total", headerCellStyle);
                createCell(totalRow, totalColIndex++, transferBreakdownTotals.getTotalQuantity(), headerCellStyle);
                createCell(totalRow, totalColIndex++, transferBreakdownTotals.getTotalPurchaseValue(), headerCellStyle);
                createCell(totalRow, totalColIndex++, transferBreakdownTotals.getTotalCostValue(), headerCellStyle);
                createCell(totalRow, totalColIndex++, transferBreakdownTotals.getTotalRetailValue(), headerCellStyle);
            }

            workbook.write(out);
            context.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(PharmacyController.class.getName()).log(Level.SEVERE, "Error exporting Stock Transfer Breakdown Report to Excel", e);
        }
    }

    // create Cell with custom styles
    private void createCell(Row row, int col, String value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value != null ? value : "");
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    private void createCell(Row row, int col, double value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value);
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    // PdfPCell Add to table
    private void addCellToPdfTable(PdfPTable table, String content, com.itextpdf.text.Font font) {
        addCellToPdfTable(table, content, font, null, Element.ALIGN_LEFT);
    }

    private void addCellToPdfTable(PdfPTable table, String content, com.itextpdf.text.Font font, BaseColor backgroundColor, int alignment) {
        if (font == null) {
            font = FontFactory.getFont(FontFactory.HELVETICA, 8);
        }

        PdfPCell cell = new PdfPCell(new Phrase(content != null ? content : "", font));

        if (alignment < Element.ALIGN_LEFT || alignment > Element.ALIGN_JUSTIFIED) {
            alignment = Element.ALIGN_LEFT;
        }

        cell.setHorizontalAlignment(alignment);
        if (backgroundColor != null) {
            cell.setBackgroundColor(backgroundColor);
        }
        table.addCell(cell);
    }

    public static class TransferBreakdownGroup implements Serializable {

        private static final long serialVersionUID = 1L;
        private final String primaryDepartmentName;
        private double totalQuantity;
        private double totalPurchaseValue;
        private double totalCostValue;
        private double totalRetailValue;
        private final Map<String, TransferBreakdownEntry> childEntries = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        private List<TransferBreakdownEntry> children;

        public TransferBreakdownGroup(String primaryDepartmentName) {
            this.primaryDepartmentName = primaryDepartmentName;
        }

        public void addEntry(String childName, double quantity, double purchaseValue, double costValue, double retailValue) {
            totalQuantity += quantity;
            totalPurchaseValue += purchaseValue;
            totalCostValue += costValue;
            totalRetailValue += retailValue;

            TransferBreakdownEntry entry = childEntries.computeIfAbsent(childName, TransferBreakdownEntry::new);
            entry.add(quantity, purchaseValue, costValue, retailValue);
        }

        public void finalizeChildren() {
            children = new ArrayList<>(childEntries.values());
        }

        public String getPrimaryDepartmentName() {
            return primaryDepartmentName;
        }

        public double getTotalQuantity() {
            return totalQuantity;
        }

        public double getTotalPurchaseValue() {
            return totalPurchaseValue;
        }

        public double getTotalCostValue() {
            return totalCostValue;
        }

        public double getTotalRetailValue() {
            return totalRetailValue;
        }

        public List<TransferBreakdownEntry> getChildren() {
            if (children == null) {
                finalizeChildren();
            }
            return children;
        }
    }

    public static class TransferBreakdownEntry implements Serializable {

        private static final long serialVersionUID = 1L;
        private final String secondaryDepartmentName;
        private double quantity;
        private double purchaseValue;
        private double costValue;
        private double retailValue;

        public TransferBreakdownEntry(String secondaryDepartmentName) {
            this.secondaryDepartmentName = secondaryDepartmentName;
        }

        public void add(double quantity, double purchaseValue, double costValue, double retailValue) {
            this.quantity += quantity;
            this.purchaseValue += purchaseValue;
            this.costValue += costValue;
            this.retailValue += retailValue;
        }

        public String getSecondaryDepartmentName() {
            return secondaryDepartmentName;
        }

        public double getQuantity() {
            return quantity;
        }

        public double getPurchaseValue() {
            return purchaseValue;
        }

        public double getCostValue() {
            return costValue;
        }

        public double getRetailValue() {
            return retailValue;
        }
    }

    public static class TransferBreakdownTotals implements Serializable {

        private static final long serialVersionUID = 1L;
        private double totalQuantity;
        private double totalPurchaseValue;
        private double totalCostValue;
        private double totalRetailValue;

        public void add(double quantity, double purchaseValue, double costValue, double retailValue) {
            totalQuantity += quantity;
            totalPurchaseValue += purchaseValue;
            totalCostValue += costValue;
            totalRetailValue += retailValue;
        }

        public double getTotalQuantity() {
            return totalQuantity;
        }

        public double getTotalPurchaseValue() {
            return totalPurchaseValue;
        }

        public double getTotalCostValue() {
            return totalCostValue;
        }

        public double getTotalRetailValue() {
            return totalRetailValue;
        }
    }
}
