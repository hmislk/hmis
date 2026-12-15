/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.common;

import com.divudi.bean.lab.InvestigationController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.dataStructure.BillListWithTotals;
import com.divudi.core.data.dataStructure.SearchKeyword;
import com.divudi.core.data.hr.ReportKeyWord;
import com.divudi.ejb.BillEjb;
import com.divudi.core.entity.*;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.Ampp;
import com.divudi.core.entity.pharmacy.ItemBatch;
import com.divudi.core.entity.pharmacy.PharmaceuticalItemCategory;
import com.divudi.core.facade.BillComponentFacade;
import com.divudi.core.facade.BillEntryFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillNumberFacade;
import com.divudi.core.facade.AuditDatabaseFacade;
import com.divudi.core.facade.CategoryFacade;
import com.divudi.core.facade.DatabaseMigrationFacade;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.ItemBatchFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PatientInvestigationItemValueFacade;
import com.divudi.core.facade.PatientReportFacade;
import com.divudi.core.facade.PatientReportItemValueFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import com.divudi.core.facade.PharmaceuticalItemCategoryFacade;
import com.divudi.core.facade.ServiceSessionFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.entity.WebUser;
import com.divudi.service.pharmacy.PharmacyBfdBackfillService;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.core.entity.cashTransaction.CashBook;
import com.divudi.core.entity.cashTransaction.CashBookEntry;
import com.divudi.core.entity.cashTransaction.CashTransaction;
import com.divudi.core.entity.cashTransaction.CashTransactionHistory;
import com.divudi.core.entity.cashTransaction.Drawer;
import com.divudi.core.entity.cashTransaction.DrawerEntry;
import com.divudi.core.entity.inward.PatientRoom;
import com.divudi.core.entity.lab.PatientSample;
import com.divudi.core.entity.lab.PatientSampleComponant;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.PharmaceuticalItem;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.entity.pharmacy.StockHistory;
import com.divudi.core.entity.pharmacy.StockVarientBillItem;
import com.divudi.core.entity.pharmacy.UserStock;
import com.divudi.core.entity.pharmacy.UserStockContainer;
import com.divudi.core.facade.AbstractFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.CashBookEntryFacade;
import com.divudi.core.facade.CashBookFacade;
import com.divudi.core.facade.CashTransactionFacade;
import com.divudi.core.facade.CashTransactionHistoryFacade;
import com.divudi.core.facade.DrawerEntryFacade;
import com.divudi.core.facade.DrawerFacade;
import com.divudi.core.facade.FamilyFacade;
import com.divudi.core.facade.FamilyMemberFacade;
import com.divudi.core.facade.PatientDepositFacade;
import com.divudi.core.facade.PatientDepositHistoryFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientFlagFacade;
import com.divudi.core.facade.PatientItemFacade;
import com.divudi.core.facade.PatientRoomFacade;
import com.divudi.core.facade.PatientSampleComponantFacade;
import com.divudi.core.facade.PatientSampleFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.PharmaceuticalItemFacade;
import com.divudi.core.facade.StockFacade;
import com.divudi.core.facade.StockHistoryFacade;
import com.divudi.core.facade.StockVarientBillItemFacade;
import com.divudi.core.facade.UserStockContainerFacade;
import com.divudi.core.facade.UserStockFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.service.DatabaseMigrationService;
import com.divudi.service.LogFileService;
import com.divudi.service.BillService;
import java.sql.SQLSyntaxErrorException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.enterprise.context.SessionScoped;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.persistence.Entity;
import javax.persistence.PersistenceException;
import javax.persistence.TemporalType;
import javax.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.reflections.Reflections;

import java.io.IOException;
import java.io.Serializable;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import javax.ejb.EJB;
import javax.inject.Named;
import org.primefaces.model.StreamedContent;

/**
 *
 * @author Administrator
 */
@Named
@SessionScoped
public class DataAdministrationController implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * EJBs
     */
    @EJB
    PatientInvestigationItemValueFacade patientInvestigationItemValueFacade;
    @EJB
    PatientReportItemValueFacade patientReportItemValueFacade;
    @EJB
    PatientReportFacade patientReportFacade;
    @EJB
    PatientInvestigationFacade patientInvestigationFacade;
    @EJB
    BillComponentFacade billComponentFacade;
    @EJB
    BillFeeFacade billFeeFacade;
    @EJB
    BillEntryFacade billEntryFacade;
    @EJB
    BillItemFacade billItemFacade;
    @EJB
    BillFacade billFacade;
    @EJB
    PatientFacade patientFacade;
    @EJB
    FamilyMemberFacade familyMemberFacade;
    @EJB
    FamilyFacade familyFacade;
    @EJB
    PatientDepositFacade patientDepositFacade;
    @EJB
    PatientEncounterFacade patientEncounterFacade;
    @EJB
    PatientDepositHistoryFacade patientDepositHistoryFacade;
    @EJB
    PatientFlagFacade patientFlagFacade;
    @EJB
    PatientItemFacade patientItemFacade;
    @EJB
    PatientRoomFacade patientRoomFacade;
    @EJB
    PatientSampleFacade patientSampleFacade;
    @EJB
    PatientSampleComponantFacade patientSampleComponantFacade;
    @EJB
    BillNumberFacade billNumberFacade;
    @EJB
    PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade;
    @EJB
    InstitutionFacade institutionFacade;
    @EJB
    PharmaceuticalItemCategoryFacade pharmaceuticalItemCategoryFacade;
    @EJB
    protected BillSessionFacade billSessionFacade;

    @EJB
    protected PaymentFacade paymentFacade;

    @EJB
    protected CashBookFacade cashBookFacade;

    @EJB
    protected CashBookEntryFacade cashBookEntryFacade;

    @EJB
    protected CashTransactionFacade cashTransactionFacade;

    @EJB
    protected CashTransactionHistoryFacade cashTransactionHistoryFacade;

    @EJB
    protected DrawerFacade drawerFacade;

    @EJB
    protected DrawerEntryFacade drawerEntryFacade;

    @Inject
    SessionController sessionController;
    @Inject
    BillSearch billSearch;
    @Inject
    InstitutionController institutionController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    com.divudi.service.CacheAdminService cacheAdminService;
    @Inject
    com.divudi.service.pharmacy.PharmacyCostingService pharmacyCostingService;
    @EJB
    com.divudi.service.pharmacy.PharmacyBfdBackfillService pharmacyBfdBackfillService;

    @EJB
    ItemFacade itemFacade;
    @EJB
    AuditDatabaseFacade auditDatabaseFacade;
    @EJB
    CategoryFacade categoryFacade;
    @EJB
    ItemBatchFacade itemBatchFacade;
    @EJB
    StaffFacade staffFacade;
    @EJB
    PersonFacade personFacade;
    @EJB
    ServiceSessionFacade serviceSessionFacade;
    @EJB
    private DepartmentFacade departmentFacade;
    @EJB
    BillNumberGenerator billNumberGenerator;

    @EJB
    protected PharmaceuticalItemFacade pharmaceuticalItemFacade;

    @EJB
    protected StockFacade stockFacade;

    @EJB
    protected StockHistoryFacade stockHistoryFacade;

    @EJB
    protected StockVarientBillItemFacade stockVarientBillItemFacade;

    @EJB
    protected UserStockFacade userStockFacade;

    @EJB
    protected UserStockContainerFacade userStockContainerFacade;

    @EJB
    BillEjb billEjb;

    @EJB
    private LogFileService logService;
    @EJB
    private BillService billService;
    @EJB
    private DatabaseMigrationService databaseMigrationService;
    @EJB
    private com.divudi.service.DatabaseMigrationVersionCheckService databaseMigrationVersionCheckService;
    @EJB
    private DatabaseMigrationFacade databaseMigrationFacade;
    @EJB
    private com.divudi.core.facade.BillFinanceDetailsFacade billFinanceDetailsFacade;
    @EJB
    private com.divudi.core.facade.BillItemFinanceDetailsFacade billItemFinanceDetailsFacade;

    @Inject
    WebUserController webUserController;

    List<Bill> bills;
    List<Bill> selectedBills;
    List<Institution> institutions;
    List<Institution> selectedInstitutions;
    private List<Item> items;
    private List<Item> selectedItems;
    private List<Department> departments;
    private List<PatientInvestigation> patientInvestigations;
    List<PharmaceuticalItemCategory> pharmaceuticalItemCategorys;
    List<PharmaceuticalItemCategory> selectedPharmaceuticalItemCategorys;

    double val1;
    double val2;
    double val3;
    double val4;

    boolean bool1;
    boolean bool2;
    boolean bool3;
    boolean bool4;
    private boolean vatableItem = true;
    private boolean editableVatableItem = true;
    private boolean vatableStatus = false;

    private ReportKeyWord reportKeyWord;
    private String item;
    private Category itemCategory;
    private Double vatPrecentage = 0.0;
    private DepartmentType departmentType;
    private SearchKeyword searchKeyword;
    private int manageCheckEnteredDataIndex;
    private String errors;
    private String suggestedSql;
    private String allCreateStetements;
    private String createdSql;
    private String alterSql;
    private String executionFeedback;

    // Database selection and results for both databases
    private boolean runOnMainDatabase = true;
    private boolean runOnAuditDatabase = true;
    private String mainDatabaseErrors;
    private String auditDatabaseErrors;
    private String mainDatabaseSuggestedSql;
    private String auditDatabaseSuggestedSql;
    private String mainDatabaseExecutionFeedback;
    private String auditDatabaseExecutionFeedback;

    // Wiki DDL version tracking
    private static final String WIKI_DDL_RAW_URL = "https://raw.githubusercontent.com/wiki/hmislk/hmis/files/createDDL.sql";
    private static final String CONFIG_KEY_DDL_VERSION = "DATABASE_DDL_VERSION";
    private String wikiDdlVersion;
    // Full DDL fetched server-side from the wiki raw file. Deliberately NOT
    // bound to any form input: the script is ~650 KB, which URL-encodes past
    // Grizzly's max form POST size (GRIZZLY0205 "Post too large"), so it must
    // never be rendered into a textarea that a full-form submit would echo back.
    private String wikiFetchedDdl;
    private String wikiFetchedDdlInfo;
    // Table picked by the admin on the "Check Missing Fields and Add Fields"
    // tab to extract that table's CREATE TABLE statement out of wikiFetchedDdl
    // into createdSql, instead of requiring it to be hand-pasted.
    private String selectedWikiTableName;

    Date fromDate;
    Date toDate;

    private String name;
    private String code;

    private int tabIndex;
    private int tabIndexMissingFields;

    private int progress;
    private String progressMessage;
    int processedRecords = 0;
    int totalRecords = 0;

    private List<Path> logs;
    private Path selected;
    private Path logDir;

    private Path findLogDir(String p) {
        return Paths.get(p.trim()).normalize();
    }

    private String getExceptionMessage(Throwable throwable) {
        if (throwable == null) {
            return "Unknown exception";
        }
        return throwable.getMessage() != null ? throwable.getMessage() : throwable.getClass().getName();
    }

    public void refresh() {
        try {
            String configuredPath = getPayaraLogLocation();
            if (configuredPath == null || configuredPath.trim().isEmpty()) {
                logs = Collections.emptyList();
                JsfUtil.addErrorMessage("Payara log location is not configured.");
                return;
            }
            logDir = findLogDir(configuredPath);

            if (Files.isDirectory(logDir)) {
                logs = logService.list(logDir, fromDate, toDate);
            } else {
                logs = Collections.emptyList();
                JsfUtil.addErrorMessage("Log directory not found. Please set the configuration option for Payara Log File Path");
            }
        } catch (IOException e) {
            logs = Collections.emptyList();
            JsfUtil.addErrorMessage("Error accessing log directory: " + getExceptionMessage(e));
        }
    }

    public StreamedContent downloadFile(Path file) throws IOException {
        return logService.download(file);
    }

    private static LocalDate toLocalDate(Date d) {
        return d.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    public void convertNameToCode() {
        code = CommonFunctions.nameToCode(name);
    }

    public void addWholesalePrices() {
        List<ItemBatch> ibs = itemBatchFacade.findAll();
        for (ItemBatch ib : ibs) {
            if (ib.getItem() != null) {
                ////System.out.println("ib.getItem().getName() = " + ib.getItem().getName());
            }
            if (ib.getWholesaleRate() == 0) {
                ////System.out.println("ib.getPurcahseRate = " + ib.getPurcahseRate());
                ////System.out.println("ib.getWholesaleRate() = " + ib.getWholesaleRate());
                ib.setWholesaleRate((ib.getPurcahseRate() / 115) * 108);
                itemBatchFacade.edit(ib);
                ////System.out.println("ib.getWholesaleRate() = " + ib.getWholesaleRate());
            } else {
                ////System.out.println("no change");
            }
        }
    }

    public void removeUnsedPharmaceuticalCategories() {
        Map m = new HashMap();
        String sql;

        sql = "SELECT c FROM PharmaceuticalItemCategory c ";

        Set<Category> allCats = new HashSet<>(categoryFacade.findByJpql(sql, m));

        sql = "SELECT i.category "
                + " FROM Item i "
                + " GROUP BY i.category";

        ////System.out.println("sql = " + sql);
        m = new HashMap();

        Set<Category> usedCats = new HashSet<>(categoryFacade.findByJpql(sql, m));

        ////System.out.println("Used Cats " + usedCats.size());
        ////System.out.println("All Cats after removing " + allCats.size());
        allCats.removeAll(usedCats);
        ////System.out.println("All Cats after removing " + allCats.size());

        for (Category c : allCats) {
            ////System.out.println("c = " + c);
            ////System.out.println("c.getName() = " + c.getName());
            c.setRetired(true);
            c.setRetiredAt(new Date());
            c.setRetireComments("Bulk1");
            categoryFacade.edit(c);
        }
    }

    @Inject
    InvestigationController investigationController;
    @Inject
    BillController billController;

    public void addInstitutionToInvestigationsWithoutInstitution() {
        List<Investigation> lst = investigationController.getItems();
        for (Investigation ix : lst) {
            if (ix.getInstitution() == null) {
                ix.setInstitution(ix.getDepartment().getInstitution());
                itemFacade.edit(ix);
            }
        }
    }

    public void assignPharmacyDepartmentTypeToPharmaceuticalItems() {
        billController.setOutput(""); // Reset output

        try {
            Map<String, Object> params = new HashMap<>();
            String jpql = "SELECT p FROM PharmaceuticalItem p WHERE p.departmentType IS NULL AND p.retired = false";
            List<PharmaceuticalItem> items = pharmaceuticalItemFacade.findByJpql(jpql, params);

            billController.setOutput("Found " + items.size() + " PharmaceuticalItem(s) without department type.\n");

            int updatedCount = 0;
            for (PharmaceuticalItem item : items) {
                item.setDepartmentType(DepartmentType.Pharmacy);
                pharmaceuticalItemFacade.edit(item);
                updatedCount++;
            }

            billController.setOutput(billController.getOutput() + "Successfully updated " + updatedCount + " PharmaceuticalItem(s) with Pharmacy department type.");
        } catch (Exception e) {
            billController.setOutput("Error updating PharmaceuticalItems: " + getExceptionMessage(e));
            e.printStackTrace();
        }
    }

    public void correctCancellationAndRefundPaymentValues() {
        billController.setOutput("");

        StringBuilder output = new StringBuilder();
        try {
            Map<String, Object> params = new HashMap<>();
            params.put("ret", false);
            params.put("types", Arrays.asList(BillClassType.CancelledBill, BillClassType.RefundBill));

            StringBuilder jpql = new StringBuilder("SELECT b FROM Bill b WHERE b.retired = :ret AND b.billClassType IN :types");
            if (fromDate != null) {
                jpql.append(" AND b.createdAt >= :fromDate");
                params.put("fromDate", fromDate);
            }
            if (toDate != null) {
                jpql.append(" AND b.createdAt <= :toDate");
                params.put("toDate", toDate);
            }

            List<Bill> billsToProcess = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);

            if (billsToProcess == null || billsToProcess.isEmpty()) {
                billController.setOutput("No cancellation or refund bills found for payment correction.");
                return;
            }

            int billsUpdated = 0;
            int paymentsCorrected = 0;

            for (Bill candidate : billsToProcess) {
                Bill bill = billService.reloadBill(candidate);
                if (bill == null) {
                    continue;
                }

                List<Payment> payments = billService.fetchBillPayments(bill);
                if (payments == null || payments.isEmpty()) {
                    continue;
                }

                boolean billHadCorrections = false;
                for (Payment payment : payments) {
                    if (payment == null || payment.isRetired()) {
                        continue;
                    }

                    double paidValue = payment.getPaidValue();
                    if (paidValue > 0d) {
                        payment.setPaidValue(-Math.abs(paidValue));
                        paymentFacade.edit(payment);
                        paymentsCorrected++;
                        billHadCorrections = true;
                    }
                }

                if (billHadCorrections) {
                    billsUpdated++;
                }
            }

            output.append("Processed ").append(billsToProcess.size()).append(" cancellation/refund bills.\n");
            if (fromDate != null || toDate != null) {
                output.append("Filtered by createdAt ");
                if (fromDate != null) {
                    output.append("from ").append(fromDate);
                }
                if (fromDate != null && toDate != null) {
                    output.append(" to ");
                }
                if (toDate != null) {
                    if (fromDate == null) {
                        output.append("up to ");
                    }
                    output.append(toDate);
                }
                output.append(".\n");
            }
            output.append("Updated ").append(billsUpdated).append(" bills and corrected ")
                    .append(paymentsCorrected).append(" payment value(s).");
            billController.setOutput(output.toString());
        } catch (Exception e) {
            billController.setOutput("Error correcting payment values: " + getExceptionMessage(e));
            e.printStackTrace();
        }
    }

    /**
     * Corrects the sign of BillFinanceDetails totals (totalPurchaseValue, totalCostValue, totalRetailSaleValue)
     * for specific bill types. This method applies sign corrections based on bill type logic:
     * - PHARMACY_GRN_RETURN: Values should be negative (stock moving out/returning to supplier)
     *
     * Future bill types can be added with their specific sign correction logic.
     */
    public void correctBillFinanceDetailsSigns() {
        executionFeedback = "";
        StringBuilder output = new StringBuilder();

        try {
            Map<String, Object> params = new HashMap<>();
            params.put("ret", false);

            // Start with PHARMACY_GRN_RETURN, can add more types later
            List<BillTypeAtomic> billTypesToCorrect = Arrays.asList(
                BillTypeAtomic.PHARMACY_GRN_RETURN
            );

            params.put("types", billTypesToCorrect);

            StringBuilder jpql = new StringBuilder("SELECT b FROM Bill b WHERE b.retired = :ret AND b.billTypeAtomic IN :types");
            if (fromDate != null) {
                jpql.append(" AND b.createdAt >= :fromDate");
                params.put("fromDate", fromDate);
            }
            if (toDate != null) {
                jpql.append(" AND b.createdAt <= :toDate");
                params.put("toDate", toDate);
            }

            List<Bill> billsToProcess = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);

            if (billsToProcess == null || billsToProcess.isEmpty()) {
                executionFeedback = "No bills found for the selected bill types and date range.";
                return;
            }

            int billsProcessed = 0;
            int billsCorrected = 0;

            for (Bill bill : billsToProcess) {
                if (bill == null || bill.getBillFinanceDetails() == null) {
                    continue;
                }

                billsProcessed++;
                boolean billWasCorrected = false;

                BillFinanceDetails bfd = bill.getBillFinanceDetails();

                // Apply sign correction based on bill type
                if (bill.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_GRN_RETURN) {
                    // GRN Returns: Values should be NEGATIVE (stock moving out)
                    billWasCorrected = correctToNegative(bfd);
                }
                // Future: Add more bill types here with different correction logic
                // Example:
                // else if (bill.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_GRN) {
                //     // GRN: Values should be POSITIVE (stock moving in)
                //     billWasCorrected = correctToPositive(bfd);
                // }

                if (billWasCorrected) {
                    billFacade.edit(bill);
                    billsCorrected++;
                }
            }

            output.append("Processed ").append(billsProcessed).append(" bills.\n");
            if (fromDate != null || toDate != null) {
                output.append("Date range: ");
                if (fromDate != null) {
                    output.append("from ").append(fromDate);
                }
                if (fromDate != null && toDate != null) {
                    output.append(" to ");
                }
                if (toDate != null) {
                    if (fromDate == null) {
                        output.append("up to ");
                    }
                    output.append(toDate);
                }
                output.append(".\n");
            }
            output.append("Corrected ").append(billsCorrected).append(" bills with incorrect signs in BillFinanceDetails.");
            executionFeedback = output.toString();

        } catch (Exception e) {
            executionFeedback = "Error correcting bill finance details signs: " + getExceptionMessage(e);
            e.printStackTrace();
        }
    }

    /**
     * Updates historical StockHistory records with missing rate and value data
     * from their associated ItemBatch records.
     *
     * Fills in:
     * - purchaseRate, retailRate, costRate from ItemBatch
     * - stockPurchaseValue, stockSaleValue, stockCostValue (calculated from rates * stockQty)
     *
     * Only updates fields when existing values are null or zero (does not overwrite curated data).
     * Only persists to database when changes are actually made.
     * Uses the date range filter (fromDate/toDate) based on record creation timestamp.
     */
    public void updateHistoricalStockData() {
        executionFeedback = "";
        StringBuilder output = new StringBuilder();

        try {
            // Build JPQL query with JOIN FETCH to prevent N+1 queries
            // Filter on createdAt (audit timestamp)
            // Pre-filter to only records with missing data
            Map<String, Object> params = new HashMap<>();
            params.put("ret", false);

            StringBuilder jpql = new StringBuilder(
                "SELECT sh FROM StockHistory sh JOIN FETCH sh.itemBatch ib WHERE sh.retired = :ret"
            );

            if (fromDate != null) {
                jpql.append(" AND sh.createdAt >= :fromDate");
                params.put("fromDate", fromDate);
            }
            if (toDate != null) {
                jpql.append(" AND sh.createdAt <= :toDate");
                params.put("toDate", toDate);
            }

            // Only fetch records where at least one target field needs updating
            jpql.append(" AND (sh.purchaseRate IS NULL OR sh.purchaseRate <= 0")
                .append(" OR sh.retailRate IS NULL OR sh.retailRate <= 0")
                .append(" OR sh.costRate IS NULL OR sh.costRate <= 0")
                .append(" OR sh.stockPurchaseValue IS NULL OR sh.stockPurchaseValue <= 0")
                .append(" OR sh.stockSaleValue IS NULL OR sh.stockSaleValue <= 0")
                .append(" OR sh.stockCostValue IS NULL OR sh.stockCostValue <= 0)");

            List<StockHistory> stockHistories = stockHistoryFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);

            if (stockHistories == null || stockHistories.isEmpty()) {
                executionFeedback = "No stock history records found for the selected date range.";
                return;
            }

            int recordsProcessed = 0;
            int recordsUpdated = 0;
            int recordsSkipped = 0;

            for (StockHistory sh : stockHistories) {
                if (sh == null) {
                    continue;
                }

                recordsProcessed++;

                // Get the referenced ItemBatch
                ItemBatch ib = sh.getItemBatch();
                if (ib == null) {
                    recordsSkipped++;
                    continue;
                }

                // Check if any fields need updating and apply changes
                boolean changed = markIfChanged(sh, ib);

                // Only persist if changes were made
                if (changed) {
                    stockHistoryFacade.edit(sh);
                    recordsUpdated++;
                }
            }

            output.append("Historical Stock Data Update Results:\n");
            output.append("Total records processed: ").append(recordsProcessed).append("\n");
            output.append("Records updated: ").append(recordsUpdated).append("\n");
            output.append("Records skipped (no ItemBatch): ").append(recordsSkipped).append("\n");

            if (fromDate != null || toDate != null) {
                output.append("\nDate range: ");
                if (fromDate != null) {
                    output.append("from ").append(fromDate);
                }
                if (fromDate != null && toDate != null) {
                    output.append(" to ");
                }
                if (toDate != null) {
                    if (fromDate == null) {
                        output.append("up to ");
                    }
                    output.append(toDate);
                }
            }

            executionFeedback = output.toString();

        } catch (Exception e) {
            executionFeedback = "Error updating historical stock data: " + getExceptionMessage(e);
            e.printStackTrace();
        }
    }

    /**
     * Helper method to check if a numeric field should be updated.
     * Returns true if the existing value is null or <= 0.
     *
     * @param existing The current value in the database
     * @param candidate The new value from ItemBatch (not used in check, but kept for API clarity)
     * @return true if the field needs updating
     */
    private boolean shouldUpdate(Number existing, Number candidate) {
        if (existing == null) {
            return true;
        }
        double value = existing.doubleValue();
        return value <= 0.0;
    }

    /**
     * Applies selective updates to StockHistory from ItemBatch.
     * Only updates fields when existing values are null or zero.
     * Recomputes stock values only when underlying rates or stockQty changed.
     *
     * @param sh The StockHistory record to potentially update
     * @param ib The ItemBatch containing source data
     * @return true if any changes were made, false otherwise
     */
    private boolean markIfChanged(StockHistory sh, ItemBatch ib) {
        boolean changed = false;

        // Track if rates were updated (will trigger value recalculation)
        boolean ratesUpdated = false;

        // Update purchaseRate if missing
        if (shouldUpdate(sh.getPurchaseRate(), ib.getPurcahseRate())) {
            sh.setPurchaseRate(ib.getPurcahseRate());  // Note: typo in ItemBatch field name
            changed = true;
            ratesUpdated = true;
        }

        // Update retailRate if missing
        if (shouldUpdate(sh.getRetailRate(), ib.getRetailsaleRate())) {
            sh.setRetailRate(ib.getRetailsaleRate());
            changed = true;
            ratesUpdated = true;
        }

        // Update costRate if missing (handle null properly)
        if (shouldUpdate(sh.getCostRate(), null)) {
            Double costRate = ib.getCostRate();
            sh.setCostRate(costRate != null ? costRate : 0.0);
            changed = true;
            ratesUpdated = true;
        }

        // Recalculate stock values only if rates were updated or values are missing
        double stockQty = sh.getStockQty();

        if (ratesUpdated || shouldUpdate(sh.getStockPurchaseValue(), null)) {
            sh.setStockPurchaseValue(sh.getPurchaseRate() * stockQty);
            changed = true;
        }

        if (ratesUpdated || shouldUpdate(sh.getStockSaleValue(), null)) {
            sh.setStockSaleValue(sh.getRetailRate() * stockQty);
            changed = true;
        }

        if (ratesUpdated || shouldUpdate(sh.getStockCostValue(), null)) {
            sh.setStockCostValue(sh.getCostRate() * stockQty);
            changed = true;
        }

        return changed;
    }

    public void addCompletedStateToBills() {
        billController.setOutput("");

        StringBuilder output = new StringBuilder();
        try {
            List<BillTypeAtomic> pharmacyBillTypes = Arrays.asList(
                    BillTypeAtomic.PHARMACY_RETAIL_SALE,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_WITHOUT_STOCKS,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_WITHOUT_STOCKS,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_PREBILL_SETTLED_AT_CASHIER,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_TO_SETTLE_AT_CASHIER,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED_PRE,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_REFUND,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_ONLY,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEM_PAYMENTS,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS_PREBILL,
                    BillTypeAtomic.PHARMACY_SALE_WITHOUT_STOCK,
                    BillTypeAtomic.PHARMACY_SALE_WITHOUT_STOCK_PRE,
                    BillTypeAtomic.PHARMACY_SALE_WITHOUT_STOCK_CANCELLED,
                    BillTypeAtomic.PHARMACY_SALE_WITHOUT_STOCK_REFUND,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_ADD_TO_STOCK_BATCH_BILL,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_ADD_TO_STOCK,
                    BillTypeAtomic.PHARMACY_WHOLESALE,
                    BillTypeAtomic.PHARMACY_WHOLESALE_PRE,
                    BillTypeAtomic.PHARMACY_WHOLESALE_CANCELLED,
                    BillTypeAtomic.PHARMACY_WHOLESALE_REFUND,
                    BillTypeAtomic.PHARMACY_ORDER,
                    BillTypeAtomic.PHARMACY_ORDER_PRE,
                    BillTypeAtomic.PHARMACY_ORDER_CANCELLED,
                    BillTypeAtomic.PHARMACY_ORDER_APPROVAL,
                    BillTypeAtomic.PHARMACY_ORDER_APPROVAL_CANCELLED,
                    BillTypeAtomic.PHARMACY_DIRECT_PURCHASE,
                    BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED,
                    BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND,
                    BillTypeAtomic.PHARMACY_GRN_PAYMENT,
                    BillTypeAtomic.PHARMACY_GRN_PAYMENT_CANCELLED,
                    BillTypeAtomic.PHARMACY_ADJUSTMENT,
                    BillTypeAtomic.PHARMACY_ADJUSTMENT_CANCELLED,
                    BillTypeAtomic.PHARMACY_PURCHASE_RATE_ADJUSTMENT,
                    BillTypeAtomic.PHARMACY_RETAIL_RATE_ADJUSTMENT,
                    BillTypeAtomic.PHARMACY_COST_RATE_ADJUSTMENT,
                    BillTypeAtomic.PHARMACY_WHOLESALE_RATE_ADJUSTMENT,
                    BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT,
                    BillTypeAtomic.PHARMACY_STAFF_STOCK_ADJUSTMENT,
                    BillTypeAtomic.PHARMACY_TRANSFER_REQUEST,
                    BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_PRE,
                    BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_CANCELLED,
                    BillTypeAtomic.PHARMACY_ISSUE,
                    BillTypeAtomic.PHARMACY_ISSUE_CANCELLED,
                    BillTypeAtomic.PHARMACY_ISSUE_RETURN,
                    BillTypeAtomic.PHARMACY_DIRECT_ISSUE,
                    BillTypeAtomic.PHARMACY_DIRECT_ISSUE_CANCELLED,
                    BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE,
                    BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED,
                    BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN,
                    BillTypeAtomic.PHARMACY_RECEIVE,
                    BillTypeAtomic.PHARMACY_RECEIVE_PRE,
                    BillTypeAtomic.PHARMACY_RECEIVE_CANCELLED,
                    BillTypeAtomic.MULTIPLE_PHARMACY_ORDER_CANCELLED_BILL,
                    BillTypeAtomic.PHARMACY_RETURN_ITEMS_AND_PAYMENTS_CANCELLATION,
                    BillTypeAtomic.PHARMACY_STOCK_EXPIRY_DATE_AJUSTMENT,
                    BillTypeAtomic.PHARMACY_SNAPSHOT_GENERATION,
                    BillTypeAtomic.PHARMACY_PHYSICAL_COUNT_ENTRY,
                    BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT_BILL,
                    BillTypeAtomic.PHARMACY_RETURN_WITHOUT_TREASING
            );

            Map<String, Object> params = new HashMap<>();
            params.put("ret", false);
            params.put("completed", false);
            params.put("types", pharmacyBillTypes);

            StringBuilder jpql = new StringBuilder("SELECT b FROM Bill b WHERE b.retired = :ret AND b.completed = :completed AND b.billTypeAtomic IN :types");
            if (fromDate != null) {
                jpql.append(" AND b.createdAt >= :fromDate");
                params.put("fromDate", fromDate);
            }
            if (toDate != null) {
                jpql.append(" AND b.createdAt <= :toDate");
                params.put("toDate", toDate);
            }

            List<Bill> billsToProcess = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);

            if (billsToProcess == null || billsToProcess.isEmpty()) {
                billController.setOutput("No pharmacy bills found with completed=false for the given date range.");
                return;
            }

            int billsUpdated = 0;
            Date now = new Date();
            WebUser currentUser = sessionController.getLoggedUser();

            for (Bill candidate : billsToProcess) {
                Bill bill = billService.reloadBill(candidate);
                if (bill == null) {
                    continue;
                }

                bill.setCompleted(true);
                bill.setCompletedAt(now);
                bill.setCompletedBy(currentUser);
                billFacade.edit(bill);
                billsUpdated++;
            }

            output.append("Processed ").append(billsToProcess.size()).append(" pharmacy bills.\n");
            if (fromDate != null || toDate != null) {
                output.append("Filtered by createdAt ");
                if (fromDate != null) {
                    output.append("from ").append(fromDate);
                }
                if (fromDate != null && toDate != null) {
                    output.append(" to ");
                }
                if (toDate != null) {
                    if (fromDate == null) {
                        output.append("up to ");
                    }
                    output.append(toDate);
                }
                output.append(".\n");
            }
            output.append("Updated ").append(billsUpdated).append(" bills to completed=true.");
            billController.setOutput(output.toString());
        } catch (Exception e) {
            billController.setOutput("Error adding completed state to bills: " + getExceptionMessage(e));
            e.printStackTrace();
        }
    }

    public void markStaleHandoverCreateBillsAsCompleted() {
        executionFeedback = "";
        try {
            String jpql = "SELECT b FROM Bill b "
                    + "WHERE b.retired = false "
                    + "AND b.billTypeAtomic = :btype "
                    + "AND (b.completed = false OR b.completed IS NULL) "
                    + "AND (b.cancelled = false OR b.cancelled IS NULL) "
                    + "AND b.referenceBill IS NOT NULL "
                    + "AND b.referenceBill.completed = true";
            Map<String, Object> params = new HashMap<>();
            params.put("btype", BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);
            List<Bill> staleBills = billFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
            if (staleBills == null || staleBills.isEmpty()) {
                executionFeedback = "No stale handover create bills found. Nothing to update.";
                return;
            }
            Date now = new Date();
            WebUser currentUser = sessionController.getLoggedUser();
            int updatedCount = 0;
            for (Bill stale : staleBills) {
                Bill bill = billFacade.find(stale.getId());
                if (bill == null) {
                    continue;
                }
                if (bill.isCompleted() || bill.isCancelled()) {
                    continue;
                }
                if (bill.getReferenceBill() == null || !bill.getReferenceBill().isCompleted()) {
                    continue;
                }
                bill.setCompleted(true);
                bill.setCompletedAt(now);
                bill.setCompletedBy(currentUser);
                billFacade.edit(bill);
                updatedCount++;
            }
            executionFeedback = "Marked " + updatedCount + " stale handover create bill(s) as completed.";
        } catch (Exception e) {
            executionFeedback = "Error: " + getExceptionMessage(e);
        }
    }

    /**
     * Helper method to correct BillFinanceDetails values to NEGATIVE
     * Returns true if any correction was made
     */
    private boolean correctToNegative(BillFinanceDetails bfd) {
        boolean corrected = false;

        if (bfd.getTotalPurchaseValue() != null && bfd.getTotalPurchaseValue().compareTo(BigDecimal.ZERO) > 0) {
            bfd.setTotalPurchaseValue(bfd.getTotalPurchaseValue().abs().negate());
            corrected = true;
        }

        if (bfd.getTotalCostValue() != null && bfd.getTotalCostValue().compareTo(BigDecimal.ZERO) > 0) {
            bfd.setTotalCostValue(bfd.getTotalCostValue().abs().negate());
            corrected = true;
        }

        if (bfd.getTotalRetailSaleValue() != null && bfd.getTotalRetailSaleValue().compareTo(BigDecimal.ZERO) > 0) {
            bfd.setTotalRetailSaleValue(bfd.getTotalRetailSaleValue().abs().negate());
            corrected = true;
        }

        return corrected;
    }

    /**
     * Helper method to correct BillFinanceDetails values to POSITIVE
     * Returns true if any correction was made
     * (Reserved for future use - e.g., for GRN bills)
     */
    private boolean correctToPositive(BillFinanceDetails bfd) {
        boolean corrected = false;

        if (bfd.getTotalPurchaseValue() != null && bfd.getTotalPurchaseValue().compareTo(BigDecimal.ZERO) < 0) {
            bfd.setTotalPurchaseValue(bfd.getTotalPurchaseValue().abs());
            corrected = true;
        }

        if (bfd.getTotalCostValue() != null && bfd.getTotalCostValue().compareTo(BigDecimal.ZERO) < 0) {
            bfd.setTotalCostValue(bfd.getTotalCostValue().abs());
            corrected = true;
        }

        if (bfd.getTotalRetailSaleValue() != null && bfd.getTotalRetailSaleValue().compareTo(BigDecimal.ZERO) < 0) {
            bfd.setTotalRetailSaleValue(bfd.getTotalRetailSaleValue().abs());
            corrected = true;
        }

        return corrected;
    }

    public void correctPharmacyDisbursementSigns() {
        executionFeedback = "";
        StringBuilder out = new StringBuilder();
        try {
            List<BillTypeAtomic> targetTypes = Arrays.asList(
                    BillTypeAtomic.PHARMACY_ISSUE,
                    BillTypeAtomic.PHARMACY_ISSUE_CANCELLED,
                    BillTypeAtomic.PHARMACY_ISSUE_RETURN,
                    BillTypeAtomic.PHARMACY_DIRECT_ISSUE,
                    BillTypeAtomic.PHARMACY_DIRECT_ISSUE_CANCELLED,
                    BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE,
                    BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED,
                    BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN,
                    BillTypeAtomic.PHARMACY_RECEIVE,
                    BillTypeAtomic.PHARMACY_RECEIVE_PRE,
                    BillTypeAtomic.PHARMACY_RECEIVE_CANCELLED
            );

            Map<String, Object> params = new HashMap<>();
            params.put("types", targetTypes);
            StringBuilder jpql = new StringBuilder();
            jpql.append("SELECT b FROM Bill b WHERE b.retired = false AND b.billTypeAtomic IN :types");
            if (fromDate != null) {
                jpql.append(" AND b.createdAt >= :fd");
                params.put("fd", fromDate);
            }
            if (toDate != null) {
                jpql.append(" AND b.createdAt <= :td");
                params.put("td", toDate);
            }

            List<Bill> billsToFix = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
            int updatedBills = 0;
            int updatedItems = 0;

            for (Bill b : billsToFix) {
                Bill bill = billService.reloadBill(b);
                if (bill == null) {
                    continue;
                }
                BillTypeAtomic bta = bill.getBillTypeAtomic();
                if (bta == null) {
                    continue;
                }

                // Fix BillFinanceDetails totals for purchase/retail/wholesale values
                BillFinanceDetails bfd = bill.getBillFinanceDetails();
                if (bfd != null) {
                    boolean financeValueShouldBeNegative = isFinanceValueNegative(bta);
                    // Purchase values
                    bfd.setTotalPurchaseValue(applySign(bfd.getTotalPurchaseValue(), financeValueShouldBeNegative));
                    bfd.setTotalPurchaseValueFree(applySign(bfd.getTotalPurchaseValueFree(), financeValueShouldBeNegative));
                    bfd.setTotalPurchaseValueNonFree(applySign(bfd.getTotalPurchaseValueNonFree(), financeValueShouldBeNegative));
                    // Free item values
                    bfd.setTotalOfFreeItemValues(applySign(bfd.getTotalOfFreeItemValues(), financeValueShouldBeNegative));
                    bfd.setTotalOfFreeItemValuesFree(applySign(bfd.getTotalOfFreeItemValuesFree(), financeValueShouldBeNegative));
                    bfd.setTotalOfFreeItemValuesNonFree(applySign(bfd.getTotalOfFreeItemValuesNonFree(), financeValueShouldBeNegative));
                    // Retail values
                    bfd.setTotalRetailSaleValue(applySign(bfd.getTotalRetailSaleValue(), financeValueShouldBeNegative));
                    bfd.setTotalRetailSaleValueFree(applySign(bfd.getTotalRetailSaleValueFree(), financeValueShouldBeNegative));
                    bfd.setTotalRetailSaleValueNonFree(applySign(bfd.getTotalRetailSaleValueNonFree(), financeValueShouldBeNegative));
                    // Wholesale values
                    bfd.setTotalWholesaleValue(applySign(bfd.getTotalWholesaleValue(), financeValueShouldBeNegative));
                    bfd.setTotalWholesaleValueFree(applySign(bfd.getTotalWholesaleValueFree(), financeValueShouldBeNegative));
                    bfd.setTotalWholesaleValueNonFree(applySign(bfd.getTotalWholesaleValueNonFree(), financeValueShouldBeNegative));

                    // Financial fields (gross/net totals) - opposite sign to qty
                    // For ISSUE: positive (money comes in), for RECEIVE: negative (money goes out)
                    boolean bfdFinancialNegative = !isBillAndItemTotalsPositive(bta);
                    bfd.setLineGrossTotal(applySign(bfd.getLineGrossTotal(), bfdFinancialNegative));
                    bfd.setBillGrossTotal(applySign(bfd.getBillGrossTotal(), bfdFinancialNegative));
                    bfd.setGrossTotal(applySign(bfd.getGrossTotal(), bfdFinancialNegative));
                    bfd.setLineNetTotal(applySign(bfd.getLineNetTotal(), bfdFinancialNegative));
                    bfd.setBillNetTotal(applySign(bfd.getBillNetTotal(), bfdFinancialNegative));
                    bfd.setNetTotal(applySign(bfd.getNetTotal(), bfdFinancialNegative));

                    // Cost value fields - same sign as qty (stock valuation)
                    bfd.setTotalCostValue(applySign(bfd.getTotalCostValue(), financeValueShouldBeNegative));
                    bfd.setTotalCostValueFree(applySign(bfd.getTotalCostValueFree(), financeValueShouldBeNegative));
                    bfd.setTotalCostValueNonFree(applySign(bfd.getTotalCostValueNonFree(), financeValueShouldBeNegative));
                }

                // Fix Bill totals
                boolean billTotalsPositive = isBillAndItemTotalsPositive(bta);
                bill.setTotal(applySign(bill.getTotal(), !billTotalsPositive));
                bill.setNetTotal(applySign(bill.getNetTotal(), !billTotalsPositive));
                bill.setBillTotal(applySign(bill.getBillTotal(), !billTotalsPositive));
                bill.setGrantTotal(applySign(bill.getGrantTotal(), !billTotalsPositive));
                bill.setGrnNetTotal(applySign(bill.getGrnNetTotal(), !billTotalsPositive));

                // Fix items and related finance details/pharmaceutical values
                List<BillItem> items = billService.fetchBillItems(bill);
                if (items != null) {
                    for (BillItem bi : items) {
                        // BillItem values
                        boolean itemTotalsPositive = isBillAndItemTotalsPositive(bta);
                        bi.setNetRate(applySign(bi.getNetRate(), !itemTotalsPositive));
                        bi.setGrossValue(applySign(bi.getGrossValue(), !itemTotalsPositive));
                        bi.setNetValue(applySign(bi.getNetValue(), !itemTotalsPositive));

                        // BillItemFinanceDetails - financial totals (opposite sign to qty)
                        BillItemFinanceDetails bifd = bi.getBillItemFinanceDetails();
                        if (bifd != null) {
                            bifd.setLineGrossTotal(applySign(bifd.getLineGrossTotal(), !itemTotalsPositive));
                            bifd.setBillGrossTotal(applySign(bifd.getBillGrossTotal(), !itemTotalsPositive));
                            bifd.setGrossTotal(applySign(bifd.getGrossTotal(), !itemTotalsPositive));
                            bifd.setLineNetTotal(applySign(bifd.getLineNetTotal(), !itemTotalsPositive));
                            bifd.setBillNetTotal(applySign(bifd.getBillNetTotal(), !itemTotalsPositive));
                            bifd.setNetTotal(applySign(bifd.getNetTotal(), !itemTotalsPositive));

                            // BillItemFinanceDetails - stock valuation fields (same sign as qty)
                            boolean stockValueNegative = isFinanceValueNegative(bta);
                            bifd.setValueAtCostRate(applySign(bifd.getValueAtCostRate(), stockValueNegative));
                            bifd.setValueAtPurchaseRate(applySign(bifd.getValueAtPurchaseRate(), stockValueNegative));
                            bifd.setValueAtRetailRate(applySign(bifd.getValueAtRetailRate(), stockValueNegative));
                            bifd.setLineCost(applySign(bifd.getLineCost(), stockValueNegative));
                            bifd.setTotalCost(applySign(bifd.getTotalCost(), stockValueNegative));
                        }

                        // Pharmaceutical Bill Item values
                        com.divudi.core.entity.pharmacy.PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
                        if (pbi != null) {
                            boolean financeValueNegative = isFinanceValueNegative(bta);
                            pbi.setPurchaseValue(applySign(pbi.getPurchaseValue(), financeValueNegative));
                            pbi.setRetailValue(applySign(pbi.getRetailValue(), financeValueNegative));
                            pbi.setCostValue(applySign(pbi.getCostValue(), financeValueNegative));
                            pharmaceuticalBillItemFacade.edit(pbi);
                        }

                        billItemFacade.edit(bi);
                        updatedItems++;
                    }
                }

                billFacade.edit(bill);
                updatedBills++;
            }

            out.append("Processed Bills: ").append(billsToFix.size()).append("\n");
            out.append("Updated Bills: ").append(updatedBills).append("\n");
            out.append("Updated Bill Items: ").append(updatedItems).append("\n");
        } catch (Exception e) {
            out.append("Error: ").append(getExceptionMessage(e));
        }
        executionFeedback = out.toString();
    }

    /**
     * Fast native SQL version of correctPharmacyDisbursementSigns().
     * Uses bulk UPDATE statements instead of loading each entity individually.
     * Supports date range filtering via fromDate and toDate.
     */
    public void correctPharmacyDisbursementSignsNative() {
        executionFeedback = "";
        try {
            String result = billFacade.correctPharmacyDisbursementSignsNative(fromDate, toDate, false);
            executionFeedback = result;
            JsfUtil.addSuccessMessage("Sign correction completed. Check feedback for details.");
        } catch (Exception e) {
            executionFeedback = "Error: " + getExceptionMessage(e);
            JsfUtil.addErrorMessage("Error correcting signs: " + getExceptionMessage(e));
        }
    }

    /**
     * Dry-run version to preview what would be corrected without making changes.
     */
    public void previewPharmacyDisbursementSignsCorrection() {
        executionFeedback = "";
        try {
            String result = billFacade.correctPharmacyDisbursementSignsNative(fromDate, toDate, true);
            executionFeedback = result;
            JsfUtil.addSuccessMessage("Preview complete. Check feedback for details.");
        } catch (Exception e) {
            executionFeedback = "Error: " + getExceptionMessage(e);
            JsfUtil.addErrorMessage("Error previewing: " + getExceptionMessage(e));
        }
    }

    public void correctDirectIssueInwardMedicineCancellationStockValues() {
        executionFeedback = "";
        StringBuilder output = new StringBuilder();

        try {
            Map<String, Object> params = new HashMap<>();
            params.put("ret", false);

            List<BillTypeAtomic> billTypesToCorrect = Arrays.asList(
                BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION
            );

            params.put("types", billTypesToCorrect);

            StringBuilder jpql = new StringBuilder(
                "SELECT b FROM Bill b WHERE b.retired = :ret AND b.billTypeAtomic IN :types"
            );

            if (fromDate != null) {
                jpql.append(" AND b.createdAt >= :fromDate");
                params.put("fromDate", fromDate);
            }
            if (toDate != null) {
                jpql.append(" AND b.createdAt <= :toDate");
                params.put("toDate", toDate);
            }

            List<Bill> billsToProcess = billFacade.findByJpql(
                jpql.toString(),
                params,
                TemporalType.TIMESTAMP
            );

            if (billsToProcess == null || billsToProcess.isEmpty()) {
                executionFeedback = "No Direct Issue Inward Medicine Cancellation bills found in the specified date range.";
                return;
            }

            int billsProcessed = 0;
            int billsCorrected = 0;

            for (Bill bill : billsToProcess) {
                if (bill == null || bill.getBillFinanceDetails() == null) {
                    continue;
                }

                billsProcessed++;
                boolean billWasCorrected = false;

                BillFinanceDetails bfd = bill.getBillFinanceDetails();

                // For cancellations, stock comes back IN = POSITIVE values
                billWasCorrected = correctToPositive(bfd);

                if (billWasCorrected) {
                    billFacade.edit(bill);
                    billsCorrected++;
                }
            }

            output.append("Processed: ").append(billsProcessed).append(" bills\n");
            output.append("Corrected: ").append(billsCorrected).append(" bills with incorrect signs\n");

            if (fromDate != null || toDate != null) {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
                String fromStr = fromDate != null ? sdf.format(fromDate) : "beginning";
                String toStr = toDate != null ? sdf.format(toDate) : "now";
                output.append("Date range: ").append(fromStr).append(" to ").append(toStr);
            }

            executionFeedback = output.toString();

            JsfUtil.addSuccessMessage("Correction completed: " + billsCorrected + " bills corrected");

        } catch (Exception e) {
            executionFeedback = "Error correcting Direct Issue Inward Medicine Cancellation stock values: " + getExceptionMessage(e);
            JsfUtil.addErrorMessage("Error: " + getExceptionMessage(e));
            e.printStackTrace();
        }
    }

    /**
     * Backfills missing BillFinanceDetails and BillItemFinanceDetails for
     * PHARMACY_RETAIL_SALE_PRE_TO_SETTLE_AT_CASHIER bills that have no finance
     * data. These bills represent stock-movement events in the F15 report; without
     * BFD the totalRetailSaleValue is treated as 0 causing F15 discrepancies.
     *
     * Safe to re-run: skips bills whose BFD already has a non-zero totalRetailSaleValue.
     * Uses the date range selected at the top of the admin page.
     */
    public void backfillBfdForPreToSettleAtCashierBills() {
        executionFeedback = "";
        StringBuilder out = new StringBuilder();
        int processedBills = 0;
        int skippedBills = 0;
        int updatedBills = 0;
        int updatedItems = 0;

        try {
            List<BillTypeAtomic> targetTypes = Arrays.asList(
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_TO_SETTLE_AT_CASHIER
            );

            Map<String, Object> params = new HashMap<>();
            params.put("types", targetTypes);
            StringBuilder jpql = new StringBuilder();
            jpql.append("SELECT b FROM Bill b WHERE b.retired = false AND b.billTypeAtomic IN :types");
            if (fromDate != null) {
                jpql.append(" AND b.createdAt >= :fd");
                params.put("fd", fromDate);
            }
            if (toDate != null) {
                jpql.append(" AND b.createdAt <= :td");
                params.put("td", toDate);
            }

            List<Bill> candidates = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
            out.append("Found ").append(candidates.size()).append(" PRE_TO_SETTLE_AT_CASHIER bills in range.\n\n");

            for (Bill candidate : candidates) {
                processedBills++;
                Bill bill = billService.reloadBill(candidate);
                if (bill == null) {
                    continue;
                }

                // Skip if BFD already has a non-zero retail value (already processed)
                BillFinanceDetails bfd = bill.getBillFinanceDetails();
                if (bfd != null && bfd.getId() != null
                        && bfd.getTotalRetailSaleValue() != null
                        && bfd.getTotalRetailSaleValue().compareTo(BigDecimal.ZERO) != 0) {
                    skippedBills++;
                    continue;
                }

                if (bill.getBillItems() == null || bill.getBillItems().isEmpty()) {
                    skippedBills++;
                    continue;
                }

                // Ensure BFD exists
                if (bfd == null || bfd.getId() == null) {
                    bfd = new BillFinanceDetails();
                    bfd.setBill(bill);
                    bill.setBillFinanceDetails(bfd);
                }

                BigDecimal totalCostValue = BigDecimal.ZERO;
                BigDecimal totalPurchaseValue = BigDecimal.ZERO;
                BigDecimal totalRetailSaleValue = BigDecimal.ZERO;

                for (BillItem bi : bill.getBillItems()) {
                    if (bi == null || !bi.isConsideredForCosting()) {
                        continue;
                    }
                    PharmaceuticalBillItem pharmaItem = bi.getPharmaceuticalBillItem();
                    if (pharmaItem == null) {
                        continue;
                    }

                    BigDecimal qty = bi.getQty() != null
                            ? BigDecimal.valueOf(bi.getQty()) : BigDecimal.ZERO;

                    // Ensure BIFD exists on the item
                    BillItemFinanceDetails bifd = bi.getBillItemFinanceDetails();
                    if (bifd == null || bifd.getId() == null) {
                        bifd = new BillItemFinanceDetails();
                        bifd.setBillItem(bi);
                        bi.setBillItemFinanceDetails(bifd);
                    }

                    // Only populate if not already set
                    if (bifd.getValueAtRetailRate() == null
                            || bifd.getValueAtRetailRate().compareTo(BigDecimal.ZERO) == 0) {

                        bifd.setQuantity(qty);
                        bifd.setTotalQuantity(qty);

                        // Cost rate: prefer ItemBatch.costRate, fall back to purchaseRate
                        Double costRateValue = null;
                        if (pharmaItem.getItemBatch() != null) {
                            costRateValue = pharmaItem.getItemBatch().getCostRate();
                        }
                        if (costRateValue == null || costRateValue <= 0) {
                            costRateValue = pharmaItem.getPurchaseRate();
                        }
                        if (costRateValue != null && costRateValue > 0) {
                            BigDecimal costRate = BigDecimal.valueOf(costRateValue);
                            BigDecimal valueAtCost = qty.multiply(costRate).negate();
                            bifd.setCostRate(costRate);
                            bifd.setValueAtCostRate(valueAtCost);
                            totalCostValue = totalCostValue.add(valueAtCost);
                        }

                        // Purchase rate
                        if (pharmaItem.getPurchaseRate() > 0) {
                            BigDecimal purchaseRate = BigDecimal.valueOf(pharmaItem.getPurchaseRate());
                            BigDecimal valueAtPurchase = qty.multiply(purchaseRate).negate();
                            bifd.setPurchaseRate(purchaseRate);
                            bifd.setValueAtPurchaseRate(valueAtPurchase);
                            totalPurchaseValue = totalPurchaseValue.add(valueAtPurchase);
                        }

                        // Retail rate
                        if (pharmaItem.getRetailRate() > 0) {
                            BigDecimal retailRate = BigDecimal.valueOf(pharmaItem.getRetailRate());
                            BigDecimal valueAtRetail = qty.multiply(retailRate).negate();
                            bifd.setRetailSaleRate(retailRate);
                            bifd.setValueAtRetailRate(valueAtRetail);
                            totalRetailSaleValue = totalRetailSaleValue.add(valueAtRetail);
                        }

                        billItemFacade.edit(bi);
                        updatedItems++;
                    } else {
                        // Already populated — still include in bill-level totals
                        if (bifd.getValueAtCostRate() != null) {
                            totalCostValue = totalCostValue.add(bifd.getValueAtCostRate());
                        }
                        if (bifd.getValueAtPurchaseRate() != null) {
                            totalPurchaseValue = totalPurchaseValue.add(bifd.getValueAtPurchaseRate());
                        }
                        if (bifd.getValueAtRetailRate() != null) {
                            totalRetailSaleValue = totalRetailSaleValue.add(bifd.getValueAtRetailRate());
                        }
                    }
                }

                bfd.setTotalCostValue(totalCostValue);
                bfd.setTotalPurchaseValue(totalPurchaseValue);
                bfd.setTotalRetailSaleValue(totalRetailSaleValue);
                billFacade.edit(bill);
                updatedBills++;
            }

            out.append("=== Backfill Summary ===\n");
            out.append("Processed: ").append(processedBills).append(" bills\n");
            out.append("Updated:   ").append(updatedBills).append(" bills (").append(updatedItems).append(" items)\n");
            out.append("Skipped:   ").append(skippedBills).append(" bills (already had BFD or no items)\n");

        } catch (Exception e) {
            out.append("Error: ").append(getExceptionMessage(e));
            JsfUtil.addErrorMessage("Error during BFD backfill: " + getExceptionMessage(e));
            e.printStackTrace();
        }

        executionFeedback = out.toString();
    }

    /**
     * Reconstructs missing or zeroed BillFinanceDetails for pharmacy adjustment bills,
     * so F15's Adjustment Transactions section - which reads BillFinanceDetails rather
     * than bill.netTotal (#18774 / #17598 / #18767) - stops showing 0.00 for real stock
     * and price movements.
     *
     * <p>The derivation lives in {@link com.divudi.service.pharmacy.PharmacyBfdBackfillService},
     * shared with {@code POST /api/pharmacy/backfill_bfd} and the adjustment API's own
     * backfill endpoint. It used to be duplicated here with a different candidate filter
     * and a different rate fallback, so the button and the API produced different numbers
     * for the same bills. Issue #23411, originally #22580.</p>
     *
     * <p>Preview first: {@link #previewBackfillBfdForStockAdjustmentBills()} and
     * {@link #previewBackfillBfdForRetailRateAdjustmentBills()} run the identical
     * computation without persisting anything.</p>
     */
    public void backfillBfdForStockAdjustmentBills() {
        runBfdBackfill(Arrays.asList(BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT.name()),
                "Stock Adjustment", true);
    }

    /** Dry run of {@link #backfillBfdForStockAdjustmentBills()} - computes, persists nothing. */
    public void previewBackfillBfdForStockAdjustmentBills() {
        runBfdBackfill(Arrays.asList(BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT.name()),
                "Stock Adjustment", false);
    }

    /**
     * Backfill for PHARMACY_RETAIL_RATE_ADJUSTMENT bills - the price-change counterpart
     * of the stock-quantity backfill above. Until #23411 this was reachable only through
     * an API call, so an admin had no way to repair these bills from the website.
     */
    public void backfillBfdForRetailRateAdjustmentBills() {
        runBfdBackfill(Arrays.asList(BillTypeAtomic.PHARMACY_RETAIL_RATE_ADJUSTMENT.name()),
                "Retail Rate Adjustment", true);
    }

    /** Dry run of {@link #backfillBfdForRetailRateAdjustmentBills()}. */
    public void previewBackfillBfdForRetailRateAdjustmentBills() {
        runBfdBackfill(Arrays.asList(BillTypeAtomic.PHARMACY_RETAIL_RATE_ADJUSTMENT.name()),
                "Retail Rate Adjustment", false);
    }

    private void runBfdBackfill(List<String> billTypeAtomicNames, String label, boolean apply) {
        executionFeedback = "";
        StringBuilder out = new StringBuilder();

        if (fromDate == null || toDate == null) {
            executionFeedback = "Select both a From and a To date before running the backfill.";
            return;
        }

        try {
            WebUser user = sessionController.getLoggedUser();
            PharmacyBfdBackfillService.BackfillReport report =
                    pharmacyBfdBackfillService.backfillAdjustmentBfds(
                            billTypeAtomicNames,
                            null,
                            fromDate,
                            toDate,
                            apply,
                            label + " BFD backfill from the Admin Backfill page",
                            user == null ? "Unknown" : user.getName(),
                            user);

            out.append(apply ? "=== " : "=== DRY RUN - nothing was saved - ")
                    .append(label).append(" BFD Backfill ===\n");
            out.append("Candidates in range: ").append(report.getCandidatesFound()).append("\n");
            out.append(apply ? "Corrected:     " : "Would correct: ")
                    .append(apply ? report.getBackfilled() : report.getWouldUpdate()).append("\n");
            out.append("Skipped:       ").append(report.getSkipped()).append(" (nothing to correct)\n");
            out.append("Unresolved:    ").append(report.getUnresolved())
                    .append(" (stored values could not be interpreted - left untouched)\n");
            out.append("Errors:        ").append(report.getErrors()).append("\n");
            out.append("Net value ").append(apply ? "added to" : "that would be added to")
                    .append(" F15: ")
                    .append(report.getTotalNetChange().setScale(2, java.math.RoundingMode.HALF_UP))
                    .append("\n");

            appendBackfillDetail(out, report, apply);

        } catch (Exception e) {
            out.append("Error: ").append(getExceptionMessage(e));
            JsfUtil.addErrorMessage("Error during " + label + " BFD backfill: " + getExceptionMessage(e));
            e.printStackTrace();
        }

        executionFeedback = out.toString();
    }

    /**
     * Per-bill breakdown. A dry run lists every bill it would touch so the figures can be
     * checked before they are written; an applied run lists only what did not go through,
     * since that is what still needs a human.
     */
    private void appendBackfillDetail(StringBuilder out,
            PharmacyBfdBackfillService.BackfillReport report, boolean apply) {

        List<PharmacyBfdBackfillService.BillBackfillResult> interesting = new ArrayList<>();
        for (PharmacyBfdBackfillService.BillBackfillResult r : report.getResults()) {
            boolean needsAttention = r.getStatus() == PharmacyBfdBackfillService.BackfillStatus.UNRESOLVED
                    || r.getStatus() == PharmacyBfdBackfillService.BackfillStatus.ERROR;
            if (needsAttention
                    || (!apply && r.getStatus() == PharmacyBfdBackfillService.BackfillStatus.WOULD_UPDATE)) {
                interesting.add(r);
            }
        }
        if (interesting.isEmpty()) {
            return;
        }

        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        out.append("\nBill No           | Date             | Status       | Reading  | Net value\n");
        out.append("------------------|------------------|--------------|----------|-------------\n");
        for (PharmacyBfdBackfillService.BillBackfillResult r : interesting) {
            out.append(padRight(r.getDeptId(), 17)).append(" | ")
                    .append(padRight(r.getBillDate() == null ? "" : df.format(r.getBillDate()), 16)).append(" | ")
                    .append(padRight(String.valueOf(r.getStatus()), 12)).append(" | ")
                    .append(padRight(r.getSemantics() == null ? "-" : r.getSemantics().name(), 8)).append(" | ")
                    .append(r.getComputedNetTotal() == null
                            ? "-"
                            : r.getComputedNetTotal().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString())
                    .append("\n");
            if (r.getNote() != null
                    && r.getStatus() != PharmacyBfdBackfillService.BackfillStatus.WOULD_UPDATE) {
                out.append("    ").append(r.getNote()).append("\n");
            }
        }
    }

    private String padRight(String value, int width) {
        String v = (value == null) ? "" : value;
        if (v.length() >= width) {
            return v.substring(0, width);
        }
        StringBuilder sb = new StringBuilder(v);
        while (sb.length() < width) {
            sb.append(' ');
        }
        return sb.toString();
    }

    private boolean isFinanceValueNegative(BillTypeAtomic bta) {
        switch (bta) {
            case PHARMACY_ISSUE:
            case PHARMACY_DIRECT_ISSUE:
            case PHARMACY_DISPOSAL_ISSUE:
                return true; // Stock out flows negative for finance values
            case PHARMACY_ISSUE_CANCELLED:
            case PHARMACY_ISSUE_RETURN:
            case PHARMACY_DIRECT_ISSUE_CANCELLED:
            case PHARMACY_DISPOSAL_ISSUE_CANCELLED:
            case PHARMACY_DISPOSAL_ISSUE_RETURN:
            case PHARMACY_RECEIVE:
            case PHARMACY_RECEIVE_PRE:
                return false; // Positive
            case PHARMACY_RECEIVE_CANCELLED:
                return true; // Cancel receive => negative
            default:
                return false;
        }
    }

    private boolean isBillAndItemTotalsPositive(BillTypeAtomic bta) {
        switch (bta) {
            case PHARMACY_ISSUE:
            case PHARMACY_DIRECT_ISSUE:
            case PHARMACY_DISPOSAL_ISSUE:
                return true; // Positive totals on issues
            case PHARMACY_ISSUE_CANCELLED:
            case PHARMACY_ISSUE_RETURN:
            case PHARMACY_DIRECT_ISSUE_CANCELLED:
            case PHARMACY_DISPOSAL_ISSUE_CANCELLED:
            case PHARMACY_DISPOSAL_ISSUE_RETURN:
            case PHARMACY_RECEIVE:
            case PHARMACY_RECEIVE_PRE:
                return false; // Negative for returns/receives
            case PHARMACY_RECEIVE_CANCELLED:
                return true; // Positive on cancel receive
            default:
                return true;
        }
    }

    private BigDecimal applySign(BigDecimal v, boolean negative) {
        if (v == null) {
            return null;
        }
        BigDecimal abs = v.abs();
        return negative ? abs.negate() : abs;
    }

    private double applySign(double v, boolean negative) {
        double abs = Math.abs(v);
        return negative ? -abs : abs;
    }

    /**
     * Migrates existing pharmacy transfer bills to populate
     * BillItemFinanceDetails.lineNetTotal from BillItem.netValue for proper
     * reporting when transfer rate configurations are used.
     *
     * This addresses issue #13419 where disbursement reports show incorrect
     * purchase rates when "Pharmacy Transfer is by Retail Rate" option is
     * enabled.
     */
    public void migrateTransferBillItemFinanceDetails() {
        executionFeedback = ""; // Reset output

        try {
            StringBuilder result = new StringBuilder();
            int processedCount = 0;
            int updatedCount = 0;

            // Process PharmacyTransferIssue and PharmacyTransferReceive bills
            Map<String, Object> params = new HashMap<>();
            List<BillType> billTypes = Arrays.asList(BillType.PharmacyTransferIssue, BillType.PharmacyTransferReceive);
            params.put("billTypes", billTypes);

            StringBuilder jpqlBuilder = new StringBuilder();
            jpqlBuilder.append("SELECT DISTINCT bi.bill FROM BillItem bi WHERE ");
            jpqlBuilder.append("bi.bill.billType IN :billTypes AND bi.retired = false ");

            // Add date filtering if fromDate and toDate are provided
            if (fromDate != null && toDate != null) {
                jpqlBuilder.append(" AND bi.bill.createdAt >= :fromDate AND bi.bill.createdAt <= :toDate");
                params.put("fromDate", fromDate);
                params.put("toDate", toDate);
                result.append("Filtering by date range: ").append(fromDate).append(" to ").append(toDate).append("\n\n");
            } else if (fromDate != null) {
                jpqlBuilder.append(" AND bi.bill.createdAt >= :fromDate");
                params.put("fromDate", fromDate);
                result.append("Filtering from date: ").append(fromDate).append("\n\n");
            } else if (toDate != null) {
                jpqlBuilder.append(" AND bi.bill.createdAt <= :toDate");
                params.put("toDate", toDate);
                result.append("Filtering to date: ").append(toDate).append("\n\n");
            }

            String jpql = jpqlBuilder.toString();

            List<Bill> fixingBills = billItemFacade.findObjects(jpql, params, TemporalType.TIMESTAMP)
                    .stream()
                    .map(o -> (Bill) o)
                    .collect(Collectors.toList());

            result.append("Found ").append(fixingBills.size()).append(" transfer bills to migrate.\n\n");

            // Process in batches of 100 to avoid memory issues
            int batchSize = 100;
            for (int i = 0; i < fixingBills.size(); i += batchSize) {
                int endIndex = Math.min(i + batchSize, fixingBills.size());
                List<Bill> fixingBillBatch = fixingBills.subList(i, endIndex);

                for (Bill fixingBill : fixingBillBatch) {
                    try {

                        // A new BillFinanceDetails is created if it is null
                        BigDecimal totalNetValue = BigDecimal.ZERO;
                        BigDecimal totalGrossValue = BigDecimal.ZERO;
                        BigDecimal totalCostValue = BigDecimal.ZERO;
                        BigDecimal totalPurchaseValue = BigDecimal.ZERO;
                        BigDecimal totalRetailValue = BigDecimal.ZERO;

                        for (BillItem bi : fixingBill.getBillItems()) {
                            processedCount++;
                            if (bi.getBillItemFinanceDetails() == null) {
                                bi.setBillItemFinanceDetails(new BillItemFinanceDetails());
                                bi.getBillItemFinanceDetails().setBillItem(bi);
                            }

                            

                            if ((bi.getBillItemFinanceDetails().getLineNetTotal() == null || bi.getBillItemFinanceDetails().getLineNetTotal().doubleValue() == 0)
                                    && bi.getPharmaceuticalBillItem() != null
                                    && bi.getPharmaceuticalBillItem().getItemBatch() != null) {

                                ItemBatch itemBatch = bi.getPharmaceuticalBillItem().getItemBatch();
                                double qty = bi.getPharmaceuticalBillItem().getQty();
                                BigDecimal qtyBD = BigDecimal.valueOf(qty);

                                BigDecimal purchaseRate = BigDecimal.valueOf(itemBatch.getPurcahseRate());
                                BigDecimal retailRate = BigDecimal.valueOf(itemBatch.getRetailsaleRate());
                                BigDecimal costRate = BigDecimal.valueOf(itemBatch.getCostRate());
                                BigDecimal transferValue = BigDecimal.valueOf(bi.getNetValue());
                                BigDecimal grossValue = BigDecimal.valueOf(bi.getGrossValue());
                                
                                if(bi.getPharmaceuticalBillItem().getRetailValue()==0.0){
                                    bi.getPharmaceuticalBillItem().setRetailValue(bi.getPharmaceuticalBillItem().getRetailRate() * bi.getQty() * bi.getBillItemFinanceDetails().getUnitsPerPack().doubleValue());
                                }

                                if(bi.getNetRate()==0.0){
                                    bi.setNetRate(bi.getRate());
                                }
                                if(bi.getGrossValue()==0.0){
                                    bi.setGrossValue(bi.getNetValue());
                                }
                                
                                // Populate BillItemFinanceDetails
                                if (bi.getBillItemFinanceDetails().getQuantity() == null || bi.getBillItemFinanceDetails().getQuantity().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setQuantity(qtyBD);
                                }
                                if (bi.getBillItemFinanceDetails().getQuantityByUnits() == null || bi.getBillItemFinanceDetails().getQuantityByUnits().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setQuantityByUnits(qtyBD); // if no pack-unit conversion available
                                }
                                if (bi.getBillItemFinanceDetails().getLineNetRate() == null || bi.getBillItemFinanceDetails().getLineNetRate().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setLineNetRate(BigDecimal.valueOf(bi.getNetRate()));
                                }
                                if (bi.getBillItemFinanceDetails().getLineGrossRate() == null || bi.getBillItemFinanceDetails().getLineGrossRate().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setLineGrossRate(BigDecimal.valueOf(bi.getRate()));
                                }
                                if (bi.getBillItemFinanceDetails().getGrossRate() == null || bi.getBillItemFinanceDetails().getGrossRate().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setGrossRate(BigDecimal.valueOf(bi.getRate()));
                                }
                                if (bi.getBillItemFinanceDetails().getLineNetTotal() == null || bi.getBillItemFinanceDetails().getLineNetTotal().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setLineNetTotal(transferValue);
                                }
                                if (bi.getBillItemFinanceDetails().getNetTotal() == null || bi.getBillItemFinanceDetails().getNetTotal().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setNetTotal(transferValue);
                                }
                                if (bi.getBillItemFinanceDetails().getLineGrossTotal() == null || bi.getBillItemFinanceDetails().getLineGrossTotal().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setLineGrossTotal(grossValue);
                                }
                                if (bi.getBillItemFinanceDetails().getGrossTotal() == null || bi.getBillItemFinanceDetails().getGrossTotal().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setGrossTotal(grossValue);
                                }
                                if (bi.getBillItemFinanceDetails().getLineCostRate() == null || bi.getBillItemFinanceDetails().getLineCostRate().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setLineCostRate(costRate);
                                }
                                if (bi.getBillItemFinanceDetails().getLineCost() == null || bi.getBillItemFinanceDetails().getLineCost().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setLineCost(costRate.multiply(qtyBD));
                                }
                                if (bi.getBillItemFinanceDetails().getValueAtCostRate() == null || bi.getBillItemFinanceDetails().getValueAtCostRate().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setValueAtCostRate(costRate.multiply(qtyBD));
                                }
                                if (bi.getBillItemFinanceDetails().getValueAtPurchaseRate() == null || bi.getBillItemFinanceDetails().getValueAtPurchaseRate().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setValueAtPurchaseRate(purchaseRate.multiply(qtyBD));
                                }
                                if (bi.getBillItemFinanceDetails().getValueAtRetailRate() == null || bi.getBillItemFinanceDetails().getValueAtRetailRate().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setValueAtRetailRate(retailRate.multiply(qtyBD));
                                }
                                if (bi.getBillItemFinanceDetails().getRetailSaleRate() == null || bi.getBillItemFinanceDetails().getRetailSaleRate().compareTo(BigDecimal.ZERO) == 0) {
                                    bi.getBillItemFinanceDetails().setRetailSaleRate(retailRate);
                                }

                                billItemFacade.edit(bi);

                                // Aggregate totals for BillFinanceDetails
                                totalNetValue = totalNetValue.add(transferValue);
                                totalGrossValue = totalGrossValue.add(grossValue);
                                totalCostValue = totalCostValue.add(costRate.multiply(qtyBD));
                                totalPurchaseValue = totalPurchaseValue.add(purchaseRate.multiply(qtyBD));
                                totalRetailValue = totalRetailValue.add(retailRate.multiply(qtyBD));

                                updatedCount++;

                                if (updatedCount % 50 == 0) {
                                    result.append("Updated ").append(updatedCount).append(" items so far...\n");
                                }
                            }
                        }

                        if (fixingBill.getBillFinanceDetails().getNetTotal() == null || fixingBill.getBillFinanceDetails().getNetTotal().compareTo(BigDecimal.ZERO) == 0) {
                            fixingBill.getBillFinanceDetails().setNetTotal(totalNetValue);
                        }
                        if (fixingBill.getBillFinanceDetails().getGrossTotal() == null || fixingBill.getBillFinanceDetails().getGrossTotal().compareTo(BigDecimal.ZERO) == 0) {
                            fixingBill.getBillFinanceDetails().setGrossTotal(totalGrossValue);
                        }
                        if (fixingBill.getBillFinanceDetails().getTotalCostValue() == null || fixingBill.getBillFinanceDetails().getTotalCostValue().compareTo(BigDecimal.ZERO) == 0) {
                            fixingBill.getBillFinanceDetails().setTotalCostValue(totalCostValue);
                        }
                        if (fixingBill.getBillFinanceDetails().getTotalPurchaseValue() == null || fixingBill.getBillFinanceDetails().getTotalPurchaseValue().compareTo(BigDecimal.ZERO) == 0) {
                            fixingBill.getBillFinanceDetails().setTotalPurchaseValue(totalPurchaseValue);
                        }
                        if (fixingBill.getBillFinanceDetails().getTotalRetailSaleValue() == null || fixingBill.getBillFinanceDetails().getTotalRetailSaleValue().compareTo(BigDecimal.ZERO) == 0) {
                            fixingBill.getBillFinanceDetails().setTotalRetailSaleValue(totalRetailValue);
                        }

                        billFacade.edit(fixingBill);

                    } catch (Exception itemEx) {
                        result.append("Error processing bill ID ").append(fixingBill.getId())
                                .append(": ").append(getExceptionMessage(itemEx)).append("\n");
                    }
                }

                // Log batch progress
                result.append("Processed batch ").append((i / batchSize) + 1)
                        .append(" of ").append((fixingBills.size() + batchSize - 1) / batchSize).append("\n");
            }

            result.append("\n=== Migration Summary ===\n");
            result.append("Total bills processed: ").append(processedCount).append("\n");
            result.append("Items updated: ").append(updatedCount).append("\n");
            result.append("Items skipped (already had valid data): ").append(processedCount - updatedCount).append("\n");

            if (updatedCount > 0) {
                result.append("\nMigration completed successfully! ")
                        .append("Transfer disbursement reports should now show correct rates.\n");
            } else {
                result.append("\nNo items needed migration. All transfer bill items already have proper financial details.\n");
            }

            executionFeedback = result.toString();

        } catch (Exception e) {
            String errorMsg = "Error during transfer bill finance details migration: " + getExceptionMessage(e);
            executionFeedback = errorMsg;
            e.printStackTrace();
        }
    }

    public String getPayaraLogLocation() {
        return configOptionApplicationController.getLongTextValueByKey("Location of the Payara Log", "/opt/payara/logs/app/");
    }

    public void retireAllPharmacyRelatedData() {
        progress = 0;
        progressMessage = "Starting retirement process for pharmacy-related data...";

        Date retiredAt = new Date(); // Common timestamp for all retire operations
        WebUser retirer = sessionController.getLoggedUser(); // The user performing the operation
        String uuid = CommonFunctions.generateUuid();

        // Retrieve all entities and calculate the total record count in one go
        List<PharmaceuticalItem> pharmaceuticalItems = pharmaceuticalItemFacade.findAll();
        List<ItemBatch> itemBatches = itemBatchFacade.findAll();
        List<Stock> stocks = stockFacade.findAll();
        List<StockHistory> stockHistories = stockHistoryFacade.findAll();
        List<StockVarientBillItem> stockVarientBillItems = stockVarientBillItemFacade.findAll();
        List<UserStock> userStocks = userStockFacade.findAll();
        List<UserStockContainer> userStockContainers = userStockContainerFacade.findAll();

        totalRecords = safeCount(pharmaceuticalItems) + safeCount(itemBatches) + safeCount(stocks)
                + safeCount(stockHistories) + safeCount(stockVarientBillItems) + safeCount(userStocks)
                + safeCount(userStockContainers);

        if (totalRecords == 0) {
            progress = 100;
            progressMessage = "No pharmacy-related records to retire.";
            return;
        }

        // Retire all entities
        processedRecords += retireEntities(pharmaceuticalItems, retiredAt, retirer, uuid, pharmaceuticalItemFacade);
        processedRecords += retireEntities(itemBatches, retiredAt, retirer, uuid, itemBatchFacade);
        processedRecords += retireEntities(stocks, retiredAt, retirer, uuid, stockFacade);
        processedRecords += retireEntities(stockHistories, retiredAt, retirer, uuid, stockHistoryFacade);
        processedRecords += retireEntities(stockVarientBillItems, retiredAt, retirer, uuid, stockVarientBillItemFacade);
        processedRecords += retireEntities(userStocks, retiredAt, retirer, uuid, userStockFacade);
        processedRecords += retireEntities(userStockContainers, retiredAt, retirer, uuid, userStockContainerFacade);

        // Completion message
        progress = 100;
        progressMessage = "Retirement process for pharmacy-related data completed.";
    }

    public void retireAllBillRelatedData() {
        progress = 0;
        progressMessage = "Starting retirement process for bill-related data...";

        Date retiredAt = new Date(); // Common timestamp for all retire operations
        WebUser retirer = sessionController.getLoggedUser(); // The user performing the operation
        String uuid = CommonFunctions.generateUuid();

        // Retrieve all entities and calculate the total record count in one go
        List<Bill> bills = billFacade.findAll();
        List<BillItem> billItems = billItemFacade.findAll();
        List<BillComponent> billComponents = billComponentFacade.findAll();
        List<BillSession> billSessions = billSessionFacade.findAll();
        List<BillFee> billFees = billFeeFacade.findAll();
        List<Payment> payments = paymentFacade.findAll();
        List<BillEntry> billEntries = billEntryFacade.findAll();
        List<BillNumber> billNumbers = billNumberFacade.findAll();
        List<CashBook> cashBooks = cashBookFacade.findAll();
        List<CashBookEntry> cashBookEntries = cashBookEntryFacade.findAll();
        List<CashTransaction> cashTransactions = cashTransactionFacade.findAll();
        List<CashTransactionHistory> cashTransactionHistories = cashTransactionHistoryFacade.findAll();
        List<Drawer> drawers = drawerFacade.findAll();
        List<DrawerEntry> drawerEntries = drawerEntryFacade.findAll();
        List<PatientDeposit> deposits = patientDepositFacade.findAll();
        List<PatientDepositHistory> depositHistories = patientDepositHistoryFacade.findAll();
        List<PharmaceuticalBillItem> pharmaceuticalBillItems = pharmaceuticalBillItemFacade.findAll();

        totalRecords = safeCount(bills) + safeCount(billItems) + safeCount(billComponents) + safeCount(billSessions)
                + safeCount(billFees) + safeCount(payments) + safeCount(billEntries) + safeCount(billNumbers)
                + safeCount(cashBooks) + safeCount(cashBookEntries) + safeCount(cashTransactions) + safeCount(cashTransactionHistories)
                + safeCount(drawers) + safeCount(drawerEntries) + safeCount(deposits) + safeCount(depositHistories)
                + safeCount(pharmaceuticalBillItems);

        if (totalRecords == 0) {
            progress = 100;
            progressMessage = "No bill-related records to retire.";
            return;
        }

        // Retire all entities
        processedRecords += retireEntities(bills, retiredAt, retirer, uuid, billFacade);
        processedRecords += retireEntities(billItems, retiredAt, retirer, uuid, billItemFacade);
        processedRecords += retireEntities(billComponents, retiredAt, retirer, uuid, billComponentFacade);
        processedRecords += retireEntities(billSessions, retiredAt, retirer, uuid, billSessionFacade);
        processedRecords += retireEntities(billFees, retiredAt, retirer, uuid, billFeeFacade);
        processedRecords += retireEntities(payments, retiredAt, retirer, uuid, paymentFacade);
        processedRecords += retireEntities(billEntries, retiredAt, retirer, uuid, billEntryFacade);
        processedRecords += retireEntities(billNumbers, retiredAt, retirer, uuid, billNumberFacade);
        processedRecords += retireEntities(cashBooks, retiredAt, retirer, uuid, cashBookFacade);
        processedRecords += retireEntities(cashBookEntries, retiredAt, retirer, uuid, cashBookEntryFacade);
        processedRecords += retireEntities(cashTransactions, retiredAt, retirer, uuid, cashTransactionFacade);
        processedRecords += retireEntities(cashTransactionHistories, retiredAt, retirer, uuid, cashTransactionHistoryFacade);
        processedRecords += retireEntities(drawers, retiredAt, retirer, uuid, drawerFacade);
        processedRecords += retireEntities(drawerEntries, retiredAt, retirer, uuid, drawerEntryFacade);
        processedRecords += retireEntities(deposits, retiredAt, retirer, uuid, patientDepositFacade);
        processedRecords += retireEntities(depositHistories, retiredAt, retirer, uuid, patientDepositHistoryFacade);
        processedRecords += retireEntities(pharmaceuticalBillItems, retiredAt, retirer, uuid, pharmaceuticalBillItemFacade);

        // Completion message
        progress = 100;
        progressMessage = "Retirement process for bill-related data completed.";
    }

    public void retireAllMembershipData() {
        if (!requireAdmin()) {
            return;
        }
        progress = 0;
        progressMessage = "Starting retirement process...";
        String jpql = "Select f from Family f where f.retired=:ret";
        Map params = new HashMap();
        params.put("ret", false);
        List<Family> families;

        Date retiredAt = new Date(); // Common timestamp for all retire operations
        WebUser retirer = sessionController.getLoggedUser(); // The user performing the operation
        String uuid = CommonFunctions.generateUuid();

        families = familyFacade.findByJpql(jpql, params);
        for (Family f : families) {
            f.setRetired(true);
            f.setRetirer(retirer);
            f.setRetiredAt(retiredAt);
            f.setRetireComments(uuid);
            familyFacade.edit(f);
        }

        jpql = "Select p from Patient p where p.retired=:ret and p.person.membershipScheme is not null";
        params = new HashMap();
        params.put("ret", false);
        List<Patient> patients = patientFacade.findByJpql(jpql, params);
        for (Patient f : patients) {
            f.setRetired(true);
            f.setRetirer(retirer);
            f.setRetiredAt(retiredAt);
            f.setRetireComments(uuid);
            if (f.getPerson() != null) {
                f.getPerson().setRetired(true);
                f.getPerson().setRetirer(retirer);
                f.getPerson().setRetiredAt(retiredAt);
                f.getPerson().setRetireComments(uuid);
            }
            patientFacade.edit(f);
        }

        List<FamilyMember> familyMembers;
        jpql = "Select fm from FamilyMember fm where fm.retired=:ret";
        params = new HashMap();
        params.put("ret", false);
        familyMembers = patientFacade.findByJpql(jpql, params);
        for (FamilyMember f : familyMembers) {
            f.setRetired(true);
            f.setRetirer(retirer);
            f.setRetiredAt(retiredAt);
            f.setRetireComments(uuid);
            familyMemberFacade.edit(f);
        }

    }

    public void retireAllPatientInvestigationRelatedData() {
        progress = 0;
        progressMessage = "Starting retirement process...";

        Date retiredAt = new Date(); // Common timestamp for all retire operations
        WebUser retirer = sessionController.getLoggedUser(); // The user performing the operation
        String uuid = CommonFunctions.generateUuid();

        // Retrieve all entities and calculate the total record count in one go
        List<Patient> patients = patientFacade.findAll();
        List<Person> persons = new ArrayList<>();
        for (Patient pt : patients) {
            Person p = pt.getPerson();
            if (p != null) {
                persons.add(p);
            }
        }
        List<PatientInvestigation> investigations = patientInvestigationFacade.findAll();
        List<PatientReport> reports = patientReportFacade.findAll();
        List<PatientDeposit> deposits = patientDepositFacade.findAll();
        List<PatientReportItemValue> reportItemValues = patientReportItemValueFacade.findAll();
        List<PatientEncounter> encounters = patientEncounterFacade.findAll();
        List<PatientDepositHistory> depositHistories = patientDepositHistoryFacade.findAll();
        List<PatientFlag> flags = patientFlagFacade.findAll();
        List<PatientItem> items = patientItemFacade.findAll();
        List<PatientRoom> rooms = patientRoomFacade.findAll();
        List<PatientSample> samples = patientSampleFacade.findAll();
        List<PatientSampleComponant> sampleComponents = patientSampleComponantFacade.findAll();

        totalRecords = safeCount(patients) + safeCount(persons) + safeCount(investigations) + safeCount(reports) + safeCount(deposits)
                + safeCount(reportItemValues) + safeCount(encounters) + safeCount(depositHistories) + safeCount(flags)
                + safeCount(items) + safeCount(rooms) + safeCount(samples) + safeCount(sampleComponents);

        if (totalRecords == 0) {
            progress = 100;
            progressMessage = "No records to retire.";
            return;
        }

        // Retire all entities
        processedRecords += retireEntities(patients, retiredAt, retirer, uuid, patientFacade);
        processedRecords += retireEntities(persons, retiredAt, retirer, uuid, personFacade);
        processedRecords += retireEntities(investigations, retiredAt, retirer, uuid, patientInvestigationFacade);
        processedRecords += retireEntities(reports, retiredAt, retirer, uuid, patientReportFacade);
        processedRecords += retireEntities(deposits, retiredAt, retirer, uuid, patientDepositFacade);
        processedRecords += retireEntities(reportItemValues, retiredAt, retirer, uuid, patientReportItemValueFacade);
        processedRecords += retireEntities(encounters, retiredAt, retirer, uuid, patientEncounterFacade);
        processedRecords += retireEntities(depositHistories, retiredAt, retirer, uuid, patientDepositHistoryFacade);
        processedRecords += retireEntities(flags, retiredAt, retirer, uuid, patientFlagFacade);
        processedRecords += retireEntities(items, retiredAt, retirer, uuid, patientItemFacade);
        processedRecords += retireEntities(rooms, retiredAt, retirer, uuid, patientRoomFacade);
        processedRecords += retireEntities(samples, retiredAt, retirer, uuid, patientSampleFacade);
        processedRecords += retireEntities(sampleComponents, retiredAt, retirer, uuid, patientSampleComponantFacade);

        // Completion message
        progress = 100;
        progressMessage = "Retirement process completed.";
    }

    private <T> int retireEntities(List<T> entities, Date retiredAt, WebUser retirer, String uuid, AbstractFacade<T> facade) {
        if (entities == null || entities.isEmpty()) {
            return 0;
        }

        for (T entity : entities) {
            if (entity instanceof RetirableEntity) {
                RetirableEntity retirable = (RetirableEntity) entity;
                retirable.setRetired(true);
                retirable.setRetiredAt(retiredAt);
                retirable.setRetirer(retirer);
                retirable.setRetireComments(uuid);
                facade.edit(entity); // Use the specific facade passed as a parameter
            } else {
            }
            processedRecords++;
            updateProgress();
        }
        return entities.size();
    }

    private int safeCount(List<?> list) {
        return (list == null) ? 0 : list.size();
    }

    private void updateProgress() {
        progress = (processedRecords * 100) / totalRecords;
    }

    public void detectWholeSaleBills() {
        String sql;
        Map m = new HashMap();
        sql = "select b from Bill b where (b.billType=:bt1 or b.billType=:bt2) order by b.id desc";
        m.put("bt1", BillType.PharmacySale);
        m.put("bt2", BillType.PharmacyPre);
        List<Bill> bs = getBillFacade().findByJpql(sql, m, 20);
        for (Bill b : bs) {
            ////System.out.println("b = " + b);
            ////System.out.println("b.getBillType() = " + b.getBillType());
            if (b.getBillItems().get(0).getRate() == b.getBillItems().get(0).getPharmaceuticalBillItem().getStock().getItemBatch().getWholesaleRate()) {
                ////System.out.println("whole sale bill");
                if (b.getBillType() == BillType.PharmacySale) {
                    b.setBillType(BillType.PharmacyWholeSale);
                }
                if (b.getBillType() == BillType.PharmacyPre) {
                    b.setBillType(BillType.PharmacyWholesalePre);
                }
                getBillFacade().edit(b);
            }

        }

    }

    // OPD Billing Fee Aggregation Correction Methods (Issue: April 2025 - January 2026)

    /**
     * Corrects historical bill-level fee aggregation data affected by the
     * April 2025 OPD billing bug (when fee aggregation method was commented out).
     *
     * This method calls the BillFacade to perform bulk data correction using native SQL.
     * Covers the period from April 18, 2025 to January 22, 2026.
     */
    public void correctHistoricalOpdBillingFees() {
        try {
            // First do a dry run to see how many bills would be affected
            int billsToCorrect = billFacade.correctOpdBillingBugData(true);

            if (billsToCorrect == 0) {
                JsfUtil.addSuccessMessage("No bills found that need fee aggregation correction.");
                return;
            }

            // Show confirmation message
            JsfUtil.addSuccessMessage("Found " + billsToCorrect + " bills that need correction. Click 'Execute Correction' to proceed.");

        } catch (Exception e) {
            String exceptionMessage = getExceptionMessage(e);
            String errorMsg = buildBillingFeeCorrectionErrorMessage(
                    exceptionMessage,
                    "Error checking bills for correction: ",
                    ". This appears to be a database schema issue. Please check if the BILL and BILLITEM tables exist in your database.");

            JsfUtil.addErrorMessage(errorMsg);
            System.err.println("OPD Billing Fee Correction Error: " + errorMsg);
            e.printStackTrace();
        }
    }

    /**
     * Executes the actual correction of historical bill fee aggregation data.
     * Should be called after correctHistoricalOpdBillingFees() to perform the actual update.
     */
    public void executeHistoricalOpdBillingFeesCorrection() {
        try {
            // Execute the actual correction
            int correctedCount = billFacade.correctOpdBillingBugData(false);

            if (correctedCount > 0) {
                JsfUtil.addSuccessMessage("Successfully corrected fee aggregation for " + correctedCount + " bills.");
                System.out.println("Historical OPD billing fee correction completed. Bills corrected: " + correctedCount);
            } else {
                JsfUtil.addSuccessMessage("No bills required correction.");
            }

        } catch (Exception e) {
            String exceptionMessage = getExceptionMessage(e);
            String errorMsg = buildBillingFeeCorrectionErrorMessage(
                    exceptionMessage,
                    "Error correcting historical bill fees: ",
                    ". This appears to be a database schema issue. The correction failed due to table name case sensitivity or missing tables.");

            JsfUtil.addErrorMessage(errorMsg);
            System.err.println("OPD Billing Fee Correction Execution Error: " + errorMsg);
            e.printStackTrace();
        }
    }

    /**
     * Custom date range correction for bill fee aggregation.
     * Uses the fromDate and toDate from the admin page date controls.
     */
    public void correctCustomDateRangeBillingFees() {
        if (fromDate == null || toDate == null) {
            JsfUtil.addErrorMessage("Please select both from date and to date.");
            return;
        }

        try {
            // First show what would be corrected (dry run)
            int result = billFacade.correctHistoricalBillFeeAggregation(fromDate, toDate, true);

            if (result > 0) {
                JsfUtil.addSuccessMessage("Found " + result + " bills that would be corrected in the date range " +
                    fromDate + " to " + toDate + ". Click 'Execute Custom Range Correction' to proceed.");
            } else {
                JsfUtil.addSuccessMessage("No bills found that need fee aggregation correction in the selected date range.");
            }

        } catch (Exception e) {
            String exceptionMessage = getExceptionMessage(e);
            String errorMsg = buildBillingFeeCorrectionErrorMessage(
                    exceptionMessage,
                    "Error checking bills in custom date range: ",
                    ". Database schema issue detected. Check table names and database connectivity.");

            JsfUtil.addErrorMessage(errorMsg);
            System.err.println("Custom Date Range Check Error: " + errorMsg);
            e.printStackTrace();
        }
    }

    /**
     * Executes the custom date range correction for bill fee aggregation.
     */
    public void executeCustomDateRangeBillingFeesCorrection() {
        if (fromDate == null || toDate == null) {
            JsfUtil.addErrorMessage("Please select both from date and to date.");
            return;
        }

        try {
            int result = billFacade.correctHistoricalBillFeeAggregation(fromDate, toDate, false);

            if (result > 0) {
                JsfUtil.addSuccessMessage("Successfully corrected fee aggregation for " + result + " bills in the date range " +
                    fromDate + " to " + toDate + ".");
            } else {
                JsfUtil.addSuccessMessage("No bills required correction in the selected date range.");
            }

        } catch (Exception e) {
            String exceptionMessage = getExceptionMessage(e);
            String errorMsg = buildBillingFeeCorrectionErrorMessage(
                    exceptionMessage,
                    "Error correcting bills in custom date range: ",
                    ". Database execution failed due to schema issues. Verify table structure and permissions.");

            JsfUtil.addErrorMessage(errorMsg);
            System.err.println("Custom Date Range Correction Error: " + errorMsg);
            e.printStackTrace();
        }
    }

    private String buildBillingFeeCorrectionErrorMessage(String exceptionMessage, String prefix, String schemaGuidance) {
        String errorMsg = prefix + exceptionMessage;
        if (exceptionMessage.contains("doesn't exist") || exceptionMessage.contains("Table") || exceptionMessage.contains("SQLSyntaxErrorException")) {
            errorMsg += schemaGuidance;
        }

        return errorMsg;
    }

    public String navigateToCheckMissingFields() {
        allCreateStetements = "";
        executionFeedback = "";
        errors = "";
        createdSql = "";
        suggestedSql = "";
        return "/dataAdmin/missing_database_fields?faces-redirect=true";
    }

    public String navigateToDownloadLogFiles() {
        return "/dataAdmin/download_log_files?faces-redirect=true";
    }

    public String navigateToNameToCode() {
        return "/dataAdmin/name_to_code?faces-redirect=true";
    }

    public String navigateToReportExecutionLogs() {
        return "/dataAdmin/report_execution_logs?faces-redirect=true";
    }

    public String navigateToListOpdBillsAndBillItemsFields() {
        return "/dataAdmin/opd_bills_and_bill_items?faces-redirect=true";
    }

    public String navigateToListMissingBillDeptNumber() {
        return "/dataAdmin/fill_missing_dept_bill_number?faces-redirect=true";
    }

    public void addMissingDeptBillNumber(Bill bill) {
        Bill originalBill = billFacade.find(bill.getId());

        if (originalBill.getDeptId().trim().length() != 0) {
            JsfUtil.addErrorMessage("Already Add Dept Bill Number");
            return;
        }

        String genarateeddeptID = bill.getInsId();

        originalBill.setDeptId(genarateeddeptID);
        billFacade.edit(originalBill);

        JsfUtil.addSuccessMessage("Added Dept Bill Number");
    }

    /**
     * Hardening, tracked under #26862. Refuses unless the session has a normally
     * logged-in user holding the Admin privilege.
     */
    protected boolean requireAdmin() {
        boolean loggedIn = sessionController != null
                && sessionController.isLogged()
                && sessionController.getLoggedUser() != null
                && sessionController.getLoggedUser().getId() != null;
        if (loggedIn && webUserController.hasPrivilege("Admin")) {
            return true;
        }
        JsfUtil.addErrorMessage("You are not allowed to do this. Log in as an administrator.");
        return false;
    }

    public boolean canAccessMigrationPage() {
        if (databaseMigrationService.isMigrationPending()) {
            return true;
        }
        return sessionController.isLogged() && webUserController.hasPrivilege("Admin");
    }

    public boolean isMigrationPageAccessDenied() {
        return !canAccessMigrationPage();
    }

    public boolean isMigrationPending() {
        return databaseMigrationService.isMigrationPending();
    }

    public void markMigrationComplete() {
        if (!requireAdmin()) {
            return;
        }
        String version = fetchWikiDdlVersion();
        if (version != null) {
            configOptionApplicationController.saveShortTextOption(CONFIG_KEY_DDL_VERSION, version);
            wikiDdlVersion = version;
        } else {
            configOptionApplicationController.saveShortTextOption(CONFIG_KEY_DDL_VERSION, "CONFIRMED");
            JsfUtil.addInfoMessage("Wiki unreachable. Schema confirmation saved locally — banner will not return after restart.");
        }
        databaseMigrationService.markMigrationComplete();
        JsfUtil.addSuccessMessage("Migration marked as complete. The migration page is now restricted to administrators.");
    }

    public void markMigrationNotNecessary() {
        if (!requireAdmin()) {
            return;
        }
        String version = fetchWikiDdlVersion();
        if (version != null) {
            configOptionApplicationController.saveShortTextOption(CONFIG_KEY_DDL_VERSION, version);
            wikiDdlVersion = version;
        } else {
            configOptionApplicationController.saveShortTextOption(CONFIG_KEY_DDL_VERSION, "CONFIRMED");
            JsfUtil.addInfoMessage("Wiki unreachable. Schema confirmation saved locally — banner will not return after restart.");
        }
        databaseMigrationService.markMigrationNotNecessary();
        JsfUtil.addSuccessMessage("Migration marked as not necessary. The migration page is now restricted to administrators.");
    }

    public void checkMissingFieldsForced() {
        if (!requireAdmin()) {
            return;
        }
        suggestedSql = "";
        mainDatabaseSuggestedSql = "";
        auditDatabaseSuggestedSql = "";
        mainDatabaseErrors = "";
        auditDatabaseErrors = "";
        errors = "";
        if (runOnMainDatabase) {
            checkMissingFieldsForDatabase(itemFacade, "Main Database");
        }
        if (runOnAuditDatabase) {
            checkMissingFieldsForDatabase(auditDatabaseFacade, "Audit Database");
        }
    }

    /**
     * Delegates to {@link com.divudi.service.DatabaseMigrationVersionCheckService},
     * which also backs {@link DatabaseMigrationService}'s automatic
     * post-startup check — kept as a shared method so the wiki-fetch/regex
     * logic isn't duplicated between the manual and automatic paths.
     */
    public String fetchWikiDdlVersion() {
        return databaseMigrationVersionCheckService.fetchWikiDdlVersion();
    }

    /**
     * Fetch the full DDL script server-side from the wiki's raw file URL into
     * {@link #wikiFetchedDdl}. This exists because pasting the ~650 KB script
     * into the DDL textarea makes the browser POST exceed the server's max
     * form POST size (GRIZZLY0205 "Post too large") — the server downloading
     * it directly involves no large browser POST at all.
     */
    public void loadDdlFromWiki() {
        if (!requireAdmin()) {
            return;
        }
        executionFeedback = "";
        mainDatabaseExecutionFeedback = "";
        auditDatabaseExecutionFeedback = "";
        wikiFetchedDdl = null;
        wikiFetchedDdlInfo = null;
        java.net.HttpURLConnection conn = null;
        try {
            java.net.URL url = new java.net.URL(WIKI_DDL_RAW_URL);
            conn = (java.net.HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(60000);
            conn.setRequestProperty("User-Agent", "HMIS-Schema-Checker/1.0");
            int status = conn.getResponseCode();
            if (status != 200) {
                executionFeedback = "Could not download DDL from wiki (HTTP " + status + "). URL: " + WIKI_DDL_RAW_URL;
                JsfUtil.addErrorMessage(executionFeedback);
                return;
            }
            StringBuilder sb = new StringBuilder();
            try (java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(conn.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
                char[] buffer = new char[8192];
                int read;
                while ((read = reader.read(buffer)) != -1) {
                    sb.append(buffer, 0, read);
                }
            }
            String ddl = sb.toString();
            if (ddl.trim().isEmpty() || !ddl.toUpperCase().contains("CREATE TABLE")) {
                executionFeedback = "Downloaded file from wiki contains no CREATE TABLE statements — not applying.";
                JsfUtil.addErrorMessage(executionFeedback);
                return;
            }
            wikiFetchedDdl = ddl;
            int createCount = splitCreateTableParts(ddl).size();
            wikiFetchedDdlInfo = "Loaded from wiki: " + ddl.length() + " characters, "
                    + createCount + " CREATE TABLE statements. Click 'Update Database' to apply.";
            executionFeedback = wikiFetchedDdlInfo;
            JsfUtil.addSuccessMessage(wikiFetchedDdlInfo);
        } catch (Exception e) {
            executionFeedback = "Failed to download DDL from wiki: " + getExceptionMessage(e)
                    + " — if this server has no internet access, download " + WIKI_DDL_RAW_URL
                    + " on another machine and apply it in smaller parts, or increase the server's max POST size.";
            JsfUtil.addErrorMessage(executionFeedback);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /**
     * Single-click path: downloads the latest DDL from the wiki and applies it
     * to both the main and audit databases, with no manual database-selection
     * checkboxes or paste-a-snippet option. Requires an Admin user.
     */
    public void loadDdlFromWikiAndUpdateBothDatabases() {
        if (!requireAdmin()) {
            return;
        }
        allCreateStetements = "";
        runOnMainDatabase = true;
        runOnAuditDatabase = true;
        loadDdlFromWiki();
        if (wikiFetchedDdl == null || wikiFetchedDdl.trim().isEmpty()) {
            // loadDdlFromWiki() already set executionFeedback with the specific
            // download error — do not overwrite it with the generic "DDL content
            // is empty" message from createTablesAndFieldsForAllCreateStatements().
            return;
        }
        createTablesAndFieldsForAllCreateStatements();
    }

    /**
     * The DDL to operate on: manually pasted content (Tab 1 textarea) wins;
     * otherwise falls back to the script fetched server-side from the wiki.
     */
    /** For unit tests: set the wiki-fetched DDL without a download. */
    void setWikiFetchedDdlForTest(String ddl) {
        this.wikiFetchedDdl = ddl;
    }

    private String getEffectiveDdl() {
        if (allCreateStetements != null && !allCreateStetements.trim().isEmpty()) {
            return allCreateStetements;
        }
        return wikiFetchedDdl;
    }

    public String getWikiFetchedDdlInfo() {
        return wikiFetchedDdlInfo;
    }

    /**
     * Table names parsed out of {@link #wikiFetchedDdl} (populated by
     * {@link #loadDdlFromWiki()}), for the "Check Missing Fields and Add
     * Fields" tab's table picker. Uses the same split-by-"CREATE TABLE"
     * approach as {@link #createTablesOnDatabase}, so the list always
     * matches what that execution path would actually operate on.
     */
    public List<String> getWikiTableNames() {
        List<String> tableNames = new ArrayList<>();
        if (wikiFetchedDdl == null || wikiFetchedDdl.trim().isEmpty()) {
            return tableNames;
        }
        for (String createText : splitCreateTableParts(wikiFetchedDdl)) {
            String tableName = extractTableName(createText);
            if (tableName != null && !tableName.isEmpty()) {
                tableNames.add(tableName);
            }
        }
        Collections.sort(tableNames);
        return tableNames;
    }

    /**
     * Extracts the CREATE TABLE statement for {@link #selectedWikiTableName}
     * out of {@link #wikiFetchedDdl} and places it in {@link #createdSql},
     * so the admin doesn't need to already know and hand-paste it before
     * clicking "Generate Alter Statements".
     */
    public void loadCreateStatementForSelectedTable() {
        if (!requireAdmin()) {
            return;
        }
        if (wikiFetchedDdl == null || wikiFetchedDdl.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Load the latest DDL from wiki first.");
            return;
        }
        if (selectedWikiTableName == null || selectedWikiTableName.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Select a table first.");
            return;
        }
        for (String createText : splitCreateTableParts(wikiFetchedDdl)) {
            // Keep the CREATE TABLE only: standalone ALTER/INSERT lines can follow it in the wiki file
            String createStatement = splitPartIntoStatements(createText).get(0);
            String tableName = extractTableName(createStatement);
            if (selectedWikiTableName.equals(tableName)) {
                createdSql = createStatement;
                JsfUtil.addSuccessMessage("Loaded CREATE TABLE statement for '" + tableName + "'. Click 'Generate Alter Statements' to continue.");
                return;
            }
        }
        JsfUtil.addErrorMessage("Table '" + selectedWikiTableName + "' not found in the fetched DDL.");
    }

    public void checkMissingFields() {
        if (!requireAdmin()) {
            return;
        }
        // Clear all previous results
        suggestedSql = "";
        mainDatabaseSuggestedSql = "";
        auditDatabaseSuggestedSql = "";
        mainDatabaseErrors = "";
        auditDatabaseErrors = "";
        errors = "";

        // Check wiki DDL version first — issue #23679: this used to require
        // exact string equality between the stored and wiki versions (via
        // .equals()), so a stored version that was already current but not
        // byte-identical to the wiki's fell through to the expensive
        // per-entity probe below with nothing actually wrong. Now it's a
        // genuine "is the stored version older than the wiki's" comparison,
        // shared with DatabaseMigrationService's automatic post-startup
        // check via the same DatabaseMigrationVersionCheckService method.
        wikiDdlVersion = fetchWikiDdlVersion();
        if (wikiDdlVersion != null) {
            String storedVersion = configOptionApplicationController.getShortTextValueByKey(CONFIG_KEY_DDL_VERSION);
            if (!databaseMigrationVersionCheckService.isStoredVersionOlderThanWiki(storedVersion, wikiDdlVersion)) {
                databaseMigrationService.markMigrationComplete();
                errors = "Schema is up to date (Wiki DDL version: " + wikiDdlVersion + "). No missing fields expected.";
                return;
            }
        }

        // Stored version isn't confirmed current (older, unverified, or
        // unparseable), or the wiki is unreachable — run legacy check
        if (runOnMainDatabase) {
            checkMissingFieldsForDatabase(itemFacade, "Main Database");
        }
        if (runOnAuditDatabase) {
            checkMissingFieldsForDatabase(auditDatabaseFacade, "Audit Database");
        }
    }

    public void markSchemaAsCurrent() {
        if (!requireAdmin()) {
            return;
        }
        if (wikiDdlVersion == null) {
            wikiDdlVersion = fetchWikiDdlVersion();
        }
        if (wikiDdlVersion == null) {
            JsfUtil.addErrorMessage("Could not reach wiki to determine current DDL version.");
            return;
        }
        configOptionApplicationController.saveShortTextOption(CONFIG_KEY_DDL_VERSION, wikiDdlVersion);
        databaseMigrationService.markMigrationComplete();
        JsfUtil.addSuccessMessage("Schema version " + wikiDdlVersion + " saved. Migration banner cleared.");
    }

    private void markSchemaAsCurrentSilently(boolean executionPerformed) {
        if (!executionPerformed) {
            return;
        }
        try {
            String version = fetchWikiDdlVersion();
            if (version != null) {
                saveVersionAndMarkMigrationComplete(version);
                wikiDdlVersion = version;
                notifySuccess("Migration applied and schema marked up to date (version " + version + ").");
            }
        } catch (Exception e) {
            // Schema operations succeeded; version tracking is secondary — swallow silently
        }
    }

    public String getStoredDdlVersion() {
        try {
            return configOptionApplicationController.getShortTextValueByKey(CONFIG_KEY_DDL_VERSION);
        } catch (Exception e) {
            // Reading/creating this config option can fail on a database that is itself
            // mid-migration (e.g. config_option.id not yet AUTO_INCREMENT) — this page
            // exists to fix that exact situation, so it must not crash rendering because of it.
            return null;
        }
    }

    public String getWikiDdlVersion() {
        return wikiDdlVersion;
    }

    private void checkMissingFieldsForDatabase(AbstractFacade<?> facade, String databaseName) {
        List<EntityFieldError> missingFieldErrors = new ArrayList<>();
        List<EntityFieldError> missingTableErrors = new ArrayList<>();
        String databaseErrors = "";

        for (Class<?> entityClass : findEntityClassNames()) {
            // Get root entity class name (skip base classes like Item if needed)
            Class<?> rootEntityClass = entityClass;
            while (rootEntityClass.getSuperclass() != null
                    && rootEntityClass.getSuperclass().getAnnotation(javax.persistence.Entity.class) != null) {
                rootEntityClass = rootEntityClass.getSuperclass();
            }

            // Skip subclasses so we only evaluate root-level entities
            if (!entityClass.equals(rootEntityClass)) {
                continue;
            }

            String entityName = entityClass.getSimpleName();
            EntityFieldError entityFieldError = new EntityFieldError(entityName);
            String jpql = "SELECT e FROM " + entityName + " e";

            try {
                facade.executeQueryFirstResult(entityClass, jpql);
            } catch (Exception e) {
                Throwable cause = e.getCause();
                while (cause != null && !(cause instanceof SQLSyntaxErrorException)) {
                    cause = cause.getCause();
                }
                if (cause != null) {
                    String message = getExceptionMessage(cause);

                    // Check for missing table
                    Pattern tablePattern = Pattern.compile("Table '.*?\\.(.*?)' doesn't exist");
                    Matcher tableMatcher = tablePattern.matcher(message);
                    if (tableMatcher.find()) {
                        String missingTable = tableMatcher.group(1);
                        entityFieldError.addMissingField("Table not found: " + missingTable);
                        missingTableErrors.add(entityFieldError);
                        continue;
                    }

                    // Check for missing fields
                    Pattern columnPattern = Pattern.compile("Unknown column '([^']+)' in 'field list'");
                    Matcher columnMatcher = columnPattern.matcher(message);
                    while (columnMatcher.find()) {
                        String missingColumn = columnMatcher.group(1);
                        entityFieldError.addMissingField(missingColumn);
                    }

                    if (!entityFieldError.getMissingFields().isEmpty()) {
                        missingFieldErrors.add(entityFieldError);
                    }
                }
            }
        }

        StringBuilder outputBuilder = new StringBuilder();
        outputBuilder.append("=== ").append(databaseName).append(" ===\n");

        if (!missingTableErrors.isEmpty()) {
            outputBuilder.append("\n=== Missing Tables ===\n");
            for (EntityFieldError error : missingTableErrors) {
                for (String field : error.getMissingFields()) {
                    outputBuilder.append("Entity: ").append(error.getEntityName())
                            .append(", ").append(field).append("\n");
                }
            }
        }

        if (!missingFieldErrors.isEmpty()) {
            outputBuilder.append("\n=== Missing Fields ===\n");
            for (EntityFieldError error : missingFieldErrors) {
                outputBuilder.append(error.toString()).append("\n");
            }
        }

        String databaseResult = outputBuilder.toString().trim();

        // Store results based on database type
        if (databaseName.equals("Main Database")) {
            mainDatabaseErrors = databaseResult;
        } else {
            auditDatabaseErrors = databaseResult;
        }

        // Update the combined errors field
        if (errors.isEmpty()) {
            errors = databaseResult;
        } else {
            errors += "\n\n" + databaseResult;
        }
    }

    public List<Class<?>> findEntityClassNames() {
        List<Class<?>> lst = new ArrayList<>();
        Reflections reflections = new Reflections("com.divudi.core.entity");
        Set<Class<?>> annotated = reflections.getTypesAnnotatedWith(Entity.class);
        lst.addAll(annotated);
        return lst;
    }

    public void generateAlterStatementFromCreateTableStatement() {
        if (!requireAdmin()) {
            return;
        }
        alterSql = generateAlterStatements(createdSql);
        suggestedSql = alterSql;
    }

    public String generateAlterStatements(String createTableSql) {
        StringBuilder result = new StringBuilder();
        result.append("SET foreign_key_checks = 0;\n\n");

        // Extract the table name
        String tableName = extractTableName(createTableSql);
        if (tableName == null) {
            return "-- Could not read a table name and column list from the CREATE TABLE statement.\n";
        }

        // Extract column definitions
        List<String> columnDefinitions = extractColumnDefinitions(createTableSql);

        // Generate ALTER TABLE statements for columns
        for (String columnDef : columnDefinitions) {
            String alterStatement = generateAlterColumnStatement(tableName, columnDef);
            if (alterStatement != null) {
                result.append(alterStatement).append("\n");
            }
        }

        // Extract constraint definitions
        List<String> constraintDefinitions = extractConstraintDefinitions(createTableSql);

        // Generate ALTER TABLE statements for constraints
        for (String constraintDef : constraintDefinitions) {
            String alterStatement = generateAlterConstraintStatement(tableName, constraintDef);
            if (alterStatement != null) {
                result.append(alterStatement).append("\n");
            }
        }

        result.append("\nSET foreign_key_checks = 1;\n");
        return result.toString();
    }

    /**
     * @return the table name of a CREATE TABLE statement, or {@code null} when
     * the text has no CREATE TABLE, no table name or no "(".
     */
    static String extractTableName(String sql) {
        if (sql == null) {
            return null;
        }
        sql = sql.trim();
        int createIndex = sql.toUpperCase().indexOf("CREATE TABLE");
        if (createIndex < 0) {
            return null;
        }
        int startIndex = createIndex + "CREATE TABLE".length();
        int endIndex = sql.indexOf("(", startIndex);
        if (endIndex < 0) {
            return null;
        }
        String tableName = sql.substring(startIndex, endIndex).trim();
        tableName = tableName.replaceFirst("(?i)^IF\\s+NOT\\s+EXISTS\\s+", "");
        // Remove backticks or quotes if present
        tableName = tableName.replaceAll("[`\"']", "").trim();
        return tableName.isEmpty() ? null : tableName;
    }

    /**
     * Remove SQL comments that are outside quotes: "-- " and "#" to the end of
     * the line, and block comments including MySQL "/*! ... *&#47;" blocks. Line breaks are
     * kept. Text inside ', " or ` is not changed. A backslash escapes the next
     * character inside ' and " only (MySQL does not do this inside backticks).
     */
    static String stripSqlComments(String sql) {
        return stripSqlComments(sql, null);
    }

    /**
     * @return true when the text has a block comment that is opened and never
     * closed; everything after it is dropped by {@link #stripSqlComments}.
     */
    static boolean hasUnterminatedBlockComment(String sql) {
        boolean[] flag = new boolean[1];
        stripSqlComments(sql, flag);
        return flag[0];
    }

    private static String stripSqlComments(String sql, boolean[] unterminated) {
        if (sql == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(sql.length());
        char quote = 0;
        int n = sql.length();
        for (int i = 0; i < n; i++) {
            char c = sql.charAt(i);
            if (quote != 0) {
                out.append(c);
                if (c == '\\' && quote != '`' && i + 1 < n) {
                    out.append(sql.charAt(++i));
                } else if (c == quote) {
                    quote = 0;
                }
                continue;
            }
            if (c == '\'' || c == '"' || c == '`') {
                quote = c;
                out.append(c);
            } else if (c == '#'
                    || (c == '-' && i + 1 < n && sql.charAt(i + 1) == '-'
                    && (i + 2 >= n || Character.isWhitespace(sql.charAt(i + 2))))) {
                while (i + 1 < n && sql.charAt(i + 1) != '\n' && sql.charAt(i + 1) != '\r') {
                    i++;
                }
            } else if (c == '/' && i + 1 < n && sql.charAt(i + 1) == '*') {
                int close = sql.indexOf("*/", i + 2);
                if (close < 0 && unterminated != null) {
                    unterminated[0] = true;
                }
                i = close < 0 ? n : close + 1;
                out.append(' ');
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Split DDL text on CREATE TABLE after comments are removed. Every result
     * starts with "CREATE TABLE" and is not empty. Text before the first
     * CREATE TABLE is dropped here; Update Database reports it through
     * {@link #textBeforeFirstCreateTable}. This one method is used by Update Database, the
     * table picker and the single-table load, so all three see the same parts.
     */
    static String textBeforeFirstCreateTable(String ddl) {
        String[] rawParts = stripSqlComments(ddl).split("(?i)CREATE TABLE", -1);
        // a bare ";" left behind by a stripped /*!40101 ... */; header is not a statement
        return rawParts[0].replace(";", " ").trim();
    }

    static List<String> splitCreateTableParts(String ddl) {
        List<String> result = new ArrayList<>();
        // limit -1 keeps a trailing empty section; an empty section after a
        // CREATE TABLE keyword is kept so Update Database reports it as malformed.
        String[] rawParts = stripSqlComments(ddl).split("(?i)CREATE TABLE", -1);
        for (int i = 1; i < rawParts.length; i++) {
            result.add(("CREATE TABLE " + rawParts[i].trim()).trim());
        }
        return result;
    }

    private List<String> splitTopLevelDefinitions(String sql) {
        List<String> parts = new ArrayList<>();
        int start = sql.indexOf("(");
        int end = sql.lastIndexOf(")");
        String section = sql.substring(start + 1, end);

        StringBuilder current = new StringBuilder();
        int parens = 0;
        char quote = 0;

        boolean escaped = false;
        char[] chars = section.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            char c = chars[i];
            if (quote == 0 && c == '-' && i + 1 < chars.length && chars[i + 1] == '-'
                    && (i + 2 >= chars.length || Character.isWhitespace(chars[i + 2]))) {
                // "-- comment": skip to the end of the line (a comma inside it is not a separator)
                while (i + 1 < chars.length && chars[i + 1] != '\n') {
                    i++;
                }
                continue;
            }
            if (quote == 0 && (c == '\n' || c == '\r' || c == '\t')) {
                c = ' ';
            }
            if (quote != 0) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\' && quote != '`') {
                    escaped = true;
                } else if (c == quote) {
                    quote = 0;
                }
            } else if (c == '\'' || c == '"' || c == '`') {
                quote = c;
            } else if (c == '(') {
                parens++;
            } else if (c == ')') {
                parens--;
            }

            if (c == ',' && parens == 0 && quote == 0) {
                parts.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (current.toString().trim().length() > 0) {
            parts.add(current.toString().trim());
        }
        return parts;
    }

    private List<String> extractColumnDefinitions(String sql) {
        List<String> columns = new ArrayList<>();
        for (String def : splitTopLevelDefinitions(sql)) {
            if (!isConstraintDefinition(def)) {
                columns.add(def);
            }
        }
        return columns;
    }

    private boolean isConstraintDefinition(String def) {
        String upper = def.toUpperCase();
        return upper.startsWith("PRIMARY KEY")
                || upper.startsWith("FOREIGN KEY")
                || upper.startsWith("CONSTRAINT")
                || upper.startsWith("UNIQUE")
                || upper.startsWith("CHECK");
    }

    private List<String> extractConstraintDefinitions(String sql) {
        List<String> constraints = new ArrayList<>();
        for (String def : splitTopLevelDefinitions(sql)) {
            if (isConstraintDefinition(def)) {
                constraints.add(def);
            }
        }
        return constraints;
    }

    private String generateAlterColumnStatement(String tableName, String columnDef) {
        // Extract column name and definition
        int firstSpace = columnDef.indexOf(" ");
        if (firstSpace == -1) {
            return null;
        }
        String columnName = columnDef.substring(0, firstSpace).trim();
        String columnDefinition = columnDef.substring(firstSpace).trim();

        return String.format("ALTER TABLE %s ADD COLUMN %s %s;", tableName, columnName, columnDefinition);
    }

    private String generateAlterConstraintStatement(String tableName, String constraintDef) {
        // Handle constraints such as PRIMARY KEY, FOREIGN KEY, UNIQUE, etc.
        return String.format("ALTER TABLE %s ADD %s;", tableName, constraintDef);
    }

    public void createTablesAndFieldsForAllCreateStatements() {
        if (!requireAdmin()) {
            return;
        }
        // Clear previous execution feedback
        executionFeedback = "";
        mainDatabaseExecutionFeedback = "";
        auditDatabaseExecutionFeedback = "";

        // Require DDL content — do not mark schema current if nothing to apply
        String ddl = getEffectiveDdl();
        boolean hasDdl = ddl != null && !ddl.trim().isEmpty();
        if (!hasDdl) {
            executionFeedback = "DDL content is empty. Click 'Load Latest DDL from Wiki', or paste the createDDL.jdbc contents into the 'DDL Content' field, before clicking Update Database.";
            mainDatabaseExecutionFeedback = executionFeedback;
            auditDatabaseExecutionFeedback = executionFeedback;
            return;
        }

        // Run on both databases if enabled
        boolean executionPerformed = false;
        int realFailures = 0;
        if (runOnMainDatabase) {
            realFailures += createTablesOnDatabase(itemFacade, "Main Database");
            executionPerformed = true;
        }
        if (runOnAuditDatabase) {
            realFailures += createTablesOnDatabase(auditDatabaseFacade, "Audit Database");
            executionPerformed = true;
        }
        if (realFailures > 0) {
            // Do not save the DDL version and do not clear the pending state:
            // the schema is still missing something.
            notifyError(realFailures + " statements failed. The database is not marked as up to date. See Execution Feedback.");
            return;
        }
        markSchemaAsCurrentSilently(executionPerformed);
    }

    /**
     * MySQL vendor codes that mean the change is already in the database:
     * 1050 table exists, 1060 duplicate column, 1061 duplicate key name,
     * 1068 multiple primary key, 1022 duplicate key, 1826 duplicate foreign key.
     * 1062 duplicate entry counts as "already exists" only for an appended
     * INSERT (a sequence row inserted before); an ALTER that fails on
     * duplicate data is a real failure.
     */
    private static final java.util.Set<Integer> ALREADY_EXISTS_ERROR_CODES
            = new java.util.HashSet<>(java.util.Arrays.asList(1050, 1060, 1061, 1068, 1022, 1826));

    static boolean isAlreadyExistsError(Throwable throwable) {
        return isAlreadyExistsError(throwable, false);
    }

    static boolean isAlreadyExistsError(Throwable throwable, boolean insertStatement) {
        Throwable t = throwable;
        int depth = 0;
        while (t != null && depth++ < 10) {
            if (t instanceof java.sql.SQLException) {
                int code = ((java.sql.SQLException) t).getErrorCode();
                if (ALREADY_EXISTS_ERROR_CODES.contains(code) || (insertStatement && code == 1062)) {
                    return true;
                }
            }
            t = t.getCause();
        }
        return false;
    }

    static boolean isInsertStatement(String sql) {
        return sql != null && sql.trim().toUpperCase().startsWith("INSERT");
    }

    static boolean isAddPrimaryKeyStatement(String sql) {
        return sql != null && sql.trim().toUpperCase().matches("(?s)ALTER\\s+TABLE\\s+\\S+\\s+ADD\\s+PRIMARY\\s+KEY\\b.*");
    }

    /**
     * True when the table already has a primary key. When the check itself
     * fails, answers false so the ADD runs and is judged as before.
     */
    protected boolean tableHasPrimaryKey(String databaseName, String tableName) {
        try {
            if ("Main Database".equals(databaseName)) {
                return databaseMigrationFacade.tableHasPrimaryKey(tableName);
            }
            return auditDatabaseFacade.tableHasPrimaryKey(tableName);
        } catch (Exception e) {
            return false;
        }
    }

    protected void notifyError(String message) {
        JsfUtil.addErrorMessage(message);
    }

    protected void notifySuccess(String message) {
        JsfUtil.addSuccessMessage(message);
    }

    protected void saveVersionAndMarkMigrationComplete(String version) {
        configOptionApplicationController.saveShortTextOption(CONFIG_KEY_DDL_VERSION, version);
        databaseMigrationService.markMigrationComplete();
    }

    /**
     * @return the number of statements that failed for a reason other than
     * "already exists".
     */
    int createTablesOnDatabase(AbstractFacade<?> facade, String databaseName) {
        int realFailures = 0;
        StringBuilder executionResults = new StringBuilder();
        executionResults.append("=== ").append(databaseName).append(" ===<br/>");

        int skippedForeignKeys = 0;
        // Comments are dropped by the shared splitter. Other text before the first
        // CREATE TABLE is not run; it counts as one real failure.
        if (!textBeforeFirstCreateTable(getEffectiveDdl()).isEmpty()) {
            realFailures++;
            executionResults.append("<br/>Statements before the first CREATE TABLE were not run.");
        }
        if (hasUnterminatedBlockComment(getEffectiveDdl())) {
            realFailures++;
            executionResults.append("<br/>An unterminated /* comment was found; the text after it was not run.");
        }
        for (String createText : splitCreateTableParts(getEffectiveDdl())) {
            // The wiki DDL has the CREATE TABLE lines first and then standalone
            // ALTER and INSERT lines, so one part can hold more than one statement.
            List<String> partStatements = splitPartIntoStatements(createText);
            String createStatement = partStatements.get(0);
            boolean malformedCreate = extractTableName(createStatement) == null;
            if (malformedCreate) {
                // Counted once; the CREATE and the generated ALTER work are skipped,
                // the statements appended to this part still go through the checks below.
                realFailures++;
                executionResults.append("<br/>Skipped malformed CREATE TABLE statement (no table name or column list): ")
                        .append(createStatement);
            }

            try {
                // First execute the CREATE TABLE outside JTA (DDL causes implicit MySQL commit
                // which desyncs the JTA transaction manager if run via EntityManager)
                if (!malformedCreate) {
                    try {
                        executeDdlForDatabase(databaseName, createStatement);
                        executionResults.append("<br/>Successfully executed: ").append(createStatement);
                    } catch (Exception e) {
                        if (isAlreadyExistsError(e)) {
                            executionResults.append("<br/>CREATE TABLE failed (already exists): ").append(getExceptionMessage(e));
                        } else {
                            realFailures++;
                            executionResults.append("<br/>CREATE TABLE failed: ").append(getExceptionMessage(e));
                        }
                    }
                }

                // Run every following statement of the part (ALTER, INSERT) on its own
                for (int i = 1; i < partStatements.size(); i++) {
                    String extra = partStatements.get(i);
                    if (isForeignKeyStatement(extra)) {
                        // Foreign key constraint lines are skipped, as before.
                        skippedForeignKeys++;
                        continue;
                    }
                    if (!isAllowedAppendedStatement(extra)) {
                        realFailures++;
                        executionResults.append("<br/>Rejected statement: ").append(extra);
                        continue;
                    }
                    try {
                        executeDdlForDatabase(databaseName, extra);
                        executionResults.append("<br/>Successfully executed: ").append(extra);
                    } catch (Exception e) {
                        if (!isAlreadyExistsError(e, isInsertStatement(extra))) {
                            realFailures++;
                        }
                        executionResults.append("<br/>Failed to execute: ").append(extra);
                        executionResults.append("<br/>Error: ").append(getExceptionMessage(e));
                    }
                }

                // Proceed with ALTER logic
                String tableName = extractTableName(createStatement);
                if (malformedCreate || tableName == null || tableName.isEmpty()) {
                    continue;
                }

                String alterSql = generateAlterStatements(createStatement);

                String[] sqlStatements = alterSql.split(";");
                Boolean tableHasPk = null;
                for (String sql : sqlStatements) {
                    sql = sql.trim();
                    if (sql.isEmpty()) {
                        continue;
                    }
                    if (isAddPrimaryKeyStatement(sql)) {
                        if (tableHasPk == null) {
                            tableHasPk = tableHasPrimaryKey(databaseName, tableName);
                        }
                        if (tableHasPk) {
                            executionResults.append("<br/>Skipped (primary key already exists): ").append(sql);
                            continue;
                        }
                    }

                    try {
                        if (isValidSqlStatement(sql)) {
                            executeDdlForDatabase(databaseName, sql);
                            executionResults.append("<br/>Successfully executed: ").append(sql);
                        } else {
                            executionResults.append("<br/>Rejected potentially harmful SQL: ").append(sql);
                        }
                    } catch (Exception e) {
                        if (!isAlreadyExistsError(e)) {
                            realFailures++;
                        }
                        executionResults.append("<br/>Failed to execute: ").append(sql);
                        executionResults.append("<br/>Error: ").append(getExceptionMessage(e));
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
                realFailures++;
                executionResults.append("<br/>Error processing create statement: ").append(getExceptionMessage(e));
            }
        }

        if (skippedForeignKeys > 0) {
            executionResults.append("<br/>").append(skippedForeignKeys).append(" foreign key statements skipped");
        }

        String databaseResult = executionResults.toString();

        // Store results based on database type
        if (databaseName.equals("Main Database")) {
            mainDatabaseExecutionFeedback = databaseResult;
        } else {
            auditDatabaseExecutionFeedback = databaseResult;
        }

        // Update the combined execution feedback
        if (executionFeedback.isEmpty()) {
            executionFeedback = databaseResult;
        } else {
            executionFeedback += "<br/><br/>" + databaseResult;
        }
        return realFailures;
    }

    private static final java.util.regex.Pattern STATEMENT_START
            = java.util.regex.Pattern.compile("(?i)^(ALTER|INSERT|CREATE|SET|UPDATE|DELETE|DROP|TRUNCATE)\\s.*");

    /**
     * Split text that starts with one CREATE TABLE into its statements: the
     * CREATE TABLE (it may span lines; line breaks are kept) and each following line that starts a
     * new statement. A trailing semicolon is removed from the added statements.
     */
    static List<String> splitPartIntoStatements(String part) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        char quote = 0; // quote still open at the start of a line
        for (String line : part.split("\\r?\\n", -1)) {
            if (quote != 0) {
                // inside a quoted literal: keep the line exactly as it is
                current.append('\n').append(line);
            } else {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if (current.length() > 0 && STATEMENT_START.matcher(trimmed).matches()) {
                    statements.add(current.toString().trim());
                    current.setLength(0);
                }
                if (current.length() > 0) {
                    // Keep the line break: a "-- comment" must end at its own line.
                    current.append('\n');
                }
                current.append(trimmed);
                line = trimmed;
            }
            quote = quoteOpenAtEnd(line, quote);
        }
        if (current.length() > 0) {
            statements.add(current.toString().trim());
        }
        for (int i = 1; i < statements.size(); i++) {
            String st = statements.get(i);
            while (st.endsWith(";")) {
                st = st.substring(0, st.length() - 1).trim();
            }
            statements.set(i, st);
        }
        return statements;
    }

    /** The quote character still open at the end of the line, or 0. */
    private static char quoteOpenAtEnd(String line, char quote) {
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote != 0) {
                if (c == '\\' && quote != '`' && i + 1 < line.length()) {
                    i++;
                } else if (c == quote) {
                    quote = 0;
                }
            } else if (c == '\'' || c == '"' || c == '`') {
                quote = c;
            }
        }
        return quote;
    }

    private static final java.util.regex.Pattern HARMFUL_WORD
            = java.util.regex.Pattern.compile("(?i)\\b(drop|truncate|delete|update)\\b");

    private static final java.util.regex.Pattern FOREIGN_KEY_STATEMENT
            = java.util.regex.Pattern.compile("(?is)^\\s*ALTER\\s+TABLE\\s+.*\\bFOREIGN\\s+KEY\\b.*");

    static boolean isForeignKeyStatement(String sql) {
        return FOREIGN_KEY_STATEMENT.matcher(sql).matches();
    }

    private boolean isAllowedAppendedStatement(String sql) {
        String lower = sql.trim().toLowerCase();
        boolean allowedStart = lower.startsWith("alter table")
                || lower.startsWith("insert into")
                || lower.startsWith("create index")
                || lower.startsWith("create unique index")
                || lower.startsWith("set foreign_key_checks");
        return allowedStart && !HARMFUL_WORD.matcher(sql).find();
    }

    // Add this method to validate SQL statements
    private boolean isValidSqlStatement(String sql) {
        sql = sql.trim().toLowerCase();
        // Only allow CREATE TABLE, ALTER TABLE statements, and setting foreign key checks
        return (sql.startsWith("create table")
                || sql.startsWith("alter table")
                || sql.startsWith("set foreign_key_checks"))
                && !sql.contains("drop")
                && !sql.contains("truncate")
                && !sql.contains("delete")
                && !sql.contains("update");
    }

    /**
     * Detect missing fields for each entity and automatically apply ALTER TABLE
     * ADD COLUMN statements sourced from the pasted DDL content in
     * {@code allCreateStetements}. Uses {@link DatabaseMigrationFacade#executeDdlNative}
     * for the main database and {@link AuditDatabaseFacade#executeDdlNative} for
     * the audit database so that DDL runs outside JTA (avoids MySQL implicit-commit
     * desync).
     *
     * <p>Requires the full DDL file content to be pasted into the
     * "allCreateStetements" field (Tab 1) before calling this method. If no DDL
     * is available the method reports which entities still need attention.</p>
     */
    public void fixMissingFields() {
        if (!requireAdmin()) {
            return;
        }
        executionFeedback = "";
        mainDatabaseExecutionFeedback = "";
        auditDatabaseExecutionFeedback = "";

        String ddlForFix = getEffectiveDdl();
        if (ddlForFix == null || ddlForFix.trim().isEmpty()) {
            String msg = "DDL content is empty. In Tab 1, click 'Load Latest DDL from Wiki' or paste the createDDL.jdbc contents into the 'DDL Content' field first.";
            executionFeedback = msg;
            mainDatabaseExecutionFeedback = msg;
            auditDatabaseExecutionFeedback = msg;
            return;
        }

        if (runOnMainDatabase) {
            fixMissingFieldsForDatabase(itemFacade, "Main Database");
        }
        if (runOnAuditDatabase) {
            fixMissingFieldsForDatabase(auditDatabaseFacade, "Audit Database");
        }
    }

    /**
     * Fix any table whose BIGINT ID primary key is missing AUTO_INCREMENT.
     * Requires an Admin user. A database restored from a dump can lose
     * AUTO_INCREMENT on ID keys, which makes inserts fail with MySQL error 1364.
     */
    public void fixMissingAutoIncrement() {
        if (!requireAdmin()) {
            return;
        }
        executionFeedback = "";
        mainDatabaseExecutionFeedback = "";
        auditDatabaseExecutionFeedback = "";

        if (runOnMainDatabase) {
            mainDatabaseExecutionFeedback = fixAutoIncrementForMainDatabase();
        }
        if (runOnAuditDatabase) {
            auditDatabaseExecutionFeedback = fixAutoIncrementForAuditDatabase();
        }
    }

    private String fixAutoIncrementForMainDatabase() {
        try {
            List<String> altered = databaseMigrationFacade.applyAutoIncrementToAllEntityTables();
            return formatAutoIncrementResult("Main Database", altered);
        } catch (Exception e) {
            return "=== Main Database ===\nERROR: " + getExceptionMessage(e);
        }
    }

    private String fixAutoIncrementForAuditDatabase() {
        try {
            List<String> altered = auditDatabaseFacade.applyAutoIncrementToAllEntityTables();
            return formatAutoIncrementResult("Audit Database", altered);
        } catch (Exception e) {
            return "=== Audit Database ===\nERROR: " + getExceptionMessage(e);
        }
    }

    private String formatAutoIncrementResult(String databaseName, List<String> altered) {
        if (altered.isEmpty()) {
            return "=== " + databaseName + " ===\nNo tables needed fixing — AUTO_INCREMENT already present on every ID primary key.";
        }
        return "=== " + databaseName + " ===\nFixed AUTO_INCREMENT on: " + String.join(", ", altered);
    }

    private void fixMissingFieldsForDatabase(AbstractFacade<?> facade, String databaseName) {
        StringBuilder executionResults = new StringBuilder();
        executionResults.append("=== ").append(databaseName).append(" ===<br/>");

        for (Class<?> entityClass : findEntityClassNames()) {
            Class<?> rootEntityClass = entityClass;
            while (rootEntityClass.getSuperclass() != null
                    && rootEntityClass.getSuperclass().getAnnotation(javax.persistence.Entity.class) != null) {
                rootEntityClass = rootEntityClass.getSuperclass();
            }
            if (!entityClass.equals(rootEntityClass)) {
                continue;
            }

            String entityName = entityClass.getSimpleName();
            String jpql = "SELECT e FROM " + entityName + " e";

            try {
                facade.executeQueryFirstResult(entityClass, jpql);
            } catch (Exception e) {
                Throwable cause = e.getCause();
                while (cause != null && !(cause instanceof SQLSyntaxErrorException)) {
                    cause = cause.getCause();
                }
                if (cause == null) {
                    continue;
                }
                // Entity has at least one missing column — fix ALL columns for this entity
                // by generating ADD COLUMN statements from the CREATE TABLE in the DDL.
                String createStatement = findCreateStatementInDdl(entityName);
                if (createStatement == null) {
                    executionResults.append("<br/>No DDL found for entity: ").append(entityName)
                            .append(" — cannot auto-fix.");
                    continue;
                }
                String alterSql = generateAlterStatements(createStatement);
                String[] statements = alterSql.split(";");
                for (String stmt : statements) {
                    stmt = stmt.trim();
                    if (stmt.isEmpty()) {
                        continue;
                    }
                    String stmtLower = stmt.toLowerCase();
                    if (!stmtLower.contains("add column")) {
                        continue; // only apply ADD COLUMN fixes here
                    }
                    if (!isValidSqlStatement(stmt)) {
                        continue;
                    }
                    try {
                        executeDdlForDatabase(databaseName, stmt);
                        executionResults.append("<br/>Fixed [").append(entityName).append("]: ").append(stmt);
                    } catch (Exception ex) {
                        String errMsg = getExceptionMessage(ex);
                        if (errMsg != null && errMsg.toLowerCase().contains("duplicate column")) {
                            // Column already exists — not an error
                        } else {
                            executionResults.append("<br/>Failed [").append(entityName).append("]: ")
                                    .append(stmt).append(" | ").append(errMsg);
                        }
                    }
                }
            }
        }

        String databaseResult = executionResults.toString();
        if ("Main Database".equals(databaseName)) {
            mainDatabaseExecutionFeedback = databaseResult;
        } else {
            auditDatabaseExecutionFeedback = databaseResult;
        }
        if (executionFeedback.isEmpty()) {
            executionFeedback = databaseResult;
        } else {
            executionFeedback += "<br/><br/>" + databaseResult;
        }
    }

    /**
     * Find the full CREATE TABLE statement for the given entity name (case-insensitive)
     * within the pasted {@code allCreateStetements} DDL content.
     *
     * @return the CREATE TABLE statement string, or {@code null} if not found
     */
    private String findCreateStatementInDdl(String entityName) {
        String ddl = getEffectiveDdl();
        if (ddl == null || ddl.trim().isEmpty()) {
            return null;
        }
        String upperEntityName = entityName.toUpperCase();
        for (String createText : splitCreateTableParts(ddl)) {
            String trimmedPart = createText.substring("CREATE TABLE".length()).trim();
            if (trimmedPart.toUpperCase().startsWith(upperEntityName + " ")
                    || trimmedPart.toUpperCase().startsWith(upperEntityName + "(")) {
                return splitPartIntoStatements(createText).get(0);
            }
        }
        return null;
    }

    /**
     * Execute a DDL statement on the correct database (main or audit) using the
     * native JDBC path that bypasses JTA. This avoids the MySQL implicit-commit
     * desync that occurs when DDL runs through an EntityManager inside a JTA
     * transaction.
     */
    protected void executeDdlForDatabase(String databaseName, String sql) throws Exception {
        if ("Main Database".equals(databaseName)) {
            databaseMigrationFacade.executeDdlNative(sql);
        } else {
            auditDatabaseFacade.executeDdlNative(sql);
        }
    }

    public void addBillFeesToProfessionalCancelBills() {
        List<Bill> bs;
        String s;
        Map m = new HashMap();
        String newLine = System.getProperty("line.separator");

        s = "select b from Bill b where type(b) =:bct and b.billType=:bt and b.cancelledBill is not null order by b.id desc";

        m.put("bct", BilledBill.class);
        m.put("bt", BillType.PaymentBill);

        bs = billFacade.findByJpql(s, m);
        int i = 1;
        for (Bill b : bs) {
            Bill cb = b.getCancelledBill();
            int n = 0;
            for (BillItem bi : cb.getBillItems()) {
                bi.setPaidForBillFee(b.getBillItems().get(n).getPaidForBillFee());
                n++;
                billItemFacade.edit(bi);
            }
            ////System.out.println(newLine);
            ////System.out.println("Error number " + i + newLine);

            ////System.out.println("Bill Details " + newLine);
            ////System.out.println("\tIns Number = " + b.getInsId() + newLine);
            ////System.out.println("\tDep Number = " + b.getDeptId() + newLine);
            ////System.out.println("\tBill Date = " + b.getCreatedAt() + newLine);
            ////System.out.println("\tValue = " + b.getNetTotal() + newLine);
            ////System.out.println("Cancelled Bill Details " + newLine);
            ////System.out.println("\tIns Number = " + cb.getInsId() + newLine);
            ////System.out.println("\tDep Number = " + cb.getDeptId() + newLine);
            ////System.out.println("\tBill Date = " + cb.getCreatedAt() + newLine);
            ////System.out.println("\tValue = " + cb.getNetTotal() + newLine);
            i++;
        }
    }

    public void makeAllAmpsWithNullDepartmentTypeToPharmacyType() {
        String j = "Select a from Amp a where a.retired=false and a.departmentType is null";
        List<Item> amps = itemFacade.findByJpql(j);
        for (Item a : amps) {
            if (a instanceof Amp) {
                Amp amp = (Amp) a;
                if (amp.getDepartmentType() == null) {
                    amp.setDepartmentType(DepartmentType.Pharmacy);
                    itemFacade.edit(amp);
                }
            }
        }
    }

    public void addOPDBillFeesToProfessionalCancelBills() {
        List<Bill> bills;
        String s;
        Map m = new HashMap();

        s = "select distinct(b.cancelledBill) from BillItem bi join bi.bill b where "
                + " type(b) =:bct "
                + " and b.billType=:bt "
                + " and bi.referenceBill.billType=:rbt "
                + " and b.cancelledBill is not null "
                + " order by b.id ";

        m.put("bct", BilledBill.class);
        m.put("bt", BillType.PaymentBill);
        m.put("rbt", BillType.OpdBill);

//        bills = billFacade.findByJpql(s, m);
        bills = billFacade.findByJpql(s, m, 10);
        for (Bill cb : bills) {
            for (BillItem bi : cb.getBillItems()) {
                //System.out.println("bi = " + bi);
                //System.out.println("bi.getRetiredAt() = " + bi.getRetiredAt());
                //System.out.println("bi.isRetired() = " + bi.isRetired());
                //System.out.println("bi.getBill().getBillType() = " + bi.getBill().getBillType());
                if (bi.getReferanceBillItem() != null) {
                    if (bi.getReferanceBillItem().getBill() != null) {
                    } else {
                    }
                } else {
                }
                if (bi.getReferenceBill() != null) {
                }
                String sql;
                sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + bi.getId();
                List<BillFee> tmp = getBillFeeFacade().findByJpql(sql);
                if (tmp.size() > 0) {
                } else {
                    sql = "Select bi From BillItem bi where bi.retired=false and bi.referanceBillItem.id=" + bi.getReferanceBillItem().getId();
                    BillItem billItem = getBillItemFacade().findFirstByJpql(sql);
                    sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + billItem.getId();
                    tmp = getBillFeeFacade().findByJpql(sql);
                    if (tmp.size() > 0) {
                        billSearch.cancelBillFee(cb, bi, tmp);
                    } else {
                        saveBillFee(billItem);
                        sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + billItem.getId();
                        tmp = getBillFeeFacade().findByJpql(sql);
                        billSearch.cancelBillFee(cb, bi, tmp);
                    }
                }
            }
        }
    }

    public void updateAllServiseAndInvestigationAsVatable() {
        String sql;
        Map m = new HashMap();
        List<Item> items = new ArrayList<>();

        sql = "select i from Item i "
                + " where i.retired=false"
                + " and i.vatable=false "
                + " and type(i) in :tps ";

        m.put("tps", Arrays.asList(new Class[]{Investigation.class, Service.class}));

        items = itemFacade.findByJpql(sql, m);

        int j = 1;
        for (Item i : items) {
            i.setVatable(true);
            i.setVatPercentage(15.0);
            itemFacade.edit(i);
            j++;
        }

    }

    public void saveBillFee(BillItem bi) {
        BillFee bf = new BillFee();
        bf.setCreatedAt(Calendar.getInstance().getTime());
        bf.setCreater(bi.getCreater());
        bf.setBillItem(bi);
        bf.setPatienEncounter(bi.getBill().getPatientEncounter());
        bf.setPatient(bi.getBill().getPatient());
        bf.setFeeValue(0 - bi.getNetValue());
        bf.setFeeGrossValue(0 - bi.getGrossValue());
        bf.setSettleValue(0 - bi.getNetValue());
        bf.setCreatedAt(new Date());
        bf.setBill(bi.getBill());

        if (bf.getId() == null) {
            getBillFeeFacade().create(bf);
        }
    }

    public void restBillNumber() {
        String sql = "Select b from BillNumber b where b.retired=false";
        List<BillNumber> list = billNumberFacade.findByJpql(sql);
        for (BillNumber b : list) {
            b.setRetired(true);
            b.setRetiredAt(new Date());
            b.setRetirer(sessionController.getLoggedUser());
            billNumberFacade.edit(b);
        }
    }

    public PharmaceuticalBillItemFacade getPharmaceuticalBillItemFacade() {
        return pharmaceuticalBillItemFacade;
    }

    public void setPharmaceuticalBillItemFacade(PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade) {
        this.pharmaceuticalBillItemFacade = pharmaceuticalBillItemFacade;
    }

    public void makeRateFromPurchaseRateToSaleInTransferBills() {
        List<Bill> bills;
        String j;
        Map m = new HashMap();

        j = "select b from Bill b where b.billType in :bt";

        List<BillType> bts = new ArrayList<>();
        bts.add(BillType.PharmacyTransferIssue);
        bts.add(BillType.PharmacyTransferReceive);
        bts.add(BillType.PharmacyTransferRequest);
        ////System.out.println("arr" + bts);
        m.put("bt", bts);

//        j="select b from Bill b where (b.billType=: bts and b.billType=: bts2 and b.billType=: bts3)";
//        m.put("bts", BillType.PharmacyTransferIssue);
//        m.put("bts", BillType.PharmacyTransferReceive);
//        m.put("bts", BillType.PharmacyTransferRequest);
//
        bills = getBillFacade().findByJpql(j, m);

        for (Bill b : bills) {
            ////System.out.println("b = " + b);
            double gt = 0;
            double nt = 0;
            for (BillItem bi : b.getBillItems()) {
                ////System.out.println("billitem" + b.getBillItems());
                //////System.out.println("bi.getPharmaceuticalBillItem().getStock().getItemBatch().getRetailsaleRate() = " + bi.getPharmaceuticalBillItem().getStock().getItemBatch());

                ////System.out.println("bi.getRate() = " + bi.getRate());
                ////System.out.println("bi.getNetValue() = " + bi.getNetValue());
                ////System.out.println("bi.getQty() = " + bi.getQty());
                ////System.out.println("bi.getNetValue() = " + bi.getNetValue());
                bi.setRate((double) fetchPharmacyuticalBillitem(bi));
                ////System.out.println("Rate" + fetchPharmacyuticalBillitem(bi));
                ////System.out.println("getRate" + bi.getRate());
                bi.setNetRate((double) fetchPharmacyuticalBillitem(bi));

                //                bi.setRate(bi.getPharmaceuticalBillItem().getStock().getItemBatch().getRetailsaleRate());
//                bi.setNetRate(bi.getPharmaceuticalBillItem().getStock().getItemBatch().getRetailsaleRate());
                ////System.out.println("rate" + bi.getNetRate());
                ////System.out.println("Net rate" + bi.getNetValue());
                bi.setNetValue(bi.getNetRate() * bi.getQty());
                bi.setGrossValue(bi.getNetValue());

                billItemFacade.edit(bi);

                gt += bi.getNetValue();
                nt += bi.getGrossValue();

            }
            b.setNetTotal(gt);

            billFacade.edit(b);
        }

    }

    public double fetchPharmacyuticalBillitem(BillItem bi) {
        String sql;
        Map m = new HashMap();

        sql = "Select ph.stock.itemBatch.retailsaleRate from PharmaceuticalBillItem ph where ph.billItem =:bi ";
        m.put("bi", bi);

        return getPharmaceuticalBillItemFacade().findDoubleByJpql(sql, m);

    }

    public void createInwardServiceBillWithPaymentmethord() {
        bills = new ArrayList<>();
        String sql;
        Map temMap = new HashMap();
        sql = "select b from Bill b where "
                + " b.billType = :billType "
                + " and b.retired=false "
                + " and b.paymentMethod is not null "
                + " order by b.createdAt ";
        temMap.put("billType", BillType.InwardBill);

        bills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public void updateInwardServiceBillWithPaymentmethord() {
        if (selectedBills.isEmpty() || selectedBills == null) {
            JsfUtil.addErrorMessage("Nothing To Update");
            return;
        }
        for (Bill b : selectedBills) {
            b.setPaymentMethod(null);
            getBillFacade().edit(b);
        }
        createInwardServiceBillWithPaymentmethord();
    }

    public void fillAgencies() {
        institutions = institutionController.getAgencies();
    }

    public void changeCreditLimts() {
        if (selectedInstitutions.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing to Update");
        }
        if (bool1) {
            if (val1 == 0.0) {
                JsfUtil.addErrorMessage("U can't add 0.0 For S.C.L");
            }
        }
        if (bool2) {
            if (val2 == 0.0) {
                JsfUtil.addErrorMessage("U can't add 0.0 For A.C.L");
            }
        }
        if (bool3) {
            if (val3 == 0.0) {
                JsfUtil.addErrorMessage("U can't add 0.0 For M.C.L");
            }
        }
        if (bool4) {
            if (val4 == 0.0) {
                JsfUtil.addErrorMessage("U can't add 0.0 For Balance");
            }
        }
        for (Institution a : selectedInstitutions) {
            if (bool1) {
                if (val1 != 0.0) {
                    a.setStandardCreditLimit(val1);
                }
            }
            if (bool2) {
                if (val2 != 0.0) {
                    a.setAllowedCreditLimit(val2);
                }
            }
            if (bool3) {
                if (val3 != 0.0) {
                    a.setMaxCreditLimit(val3);
                }
            }
            if (bool4) {
                if (val4 != 0.0) {
                    institutionFacade.updateBalance(a, val4);
                }
            }
            institutionFacade.edit(a);
        }
    }

    /**
     * Creates a new instance of DataAdministrationController
     */
    public DataAdministrationController() {
    }

    public void removeAllBillsAndBillItems() {
        for (PatientReportItemValue v : getPatientReportItemValueFacade().findAll()) {
            getPatientReportItemValueFacade().remove(v);
        }
        JsfUtil.addErrorMessage("Removed all patient report items values");
        for (PatientReport r : getPatientReportFacade().findAll()) {
            getPatientReportFacade().remove(r);
        }
        JsfUtil.addErrorMessage("Removed all patient reports");
        for (BillFee f : getBillFeeFacade().findAll()) {
            getBillFeeFacade().remove(f);
        }
        JsfUtil.addErrorMessage("Removed all bill fees");
    }

    public void updateStaffSelectedIntitutionZoneCode() {
        if (reportKeyWord.getInstitution() != null) {
            JsfUtil.addErrorMessage("Please Select Institution..");
        }
        if (reportKeyWord.getString() != null || reportKeyWord.getString().equals("")) {
            JsfUtil.addErrorMessage("Please Enter Zone ... ");
        }

        String sql;
        Map m = new HashMap();

        List<Staff> staffs = new ArrayList<>();

        sql = " select s from Staff s where s.retired=false "
                + " and s.person.retired =false "
                + " and s.workingDepartment.institution=:ins ";

        m.put("ins", reportKeyWord.getInstitution());

        staffs = getStaffFacade().findByJpql(sql, m);
        for (Staff s : staffs) {
            s.getPerson().setZoneCode(reportKeyWord.getString());
            if (s.getPerson().getNic() != null && !s.getPerson().getNic().equals("")) {
                if (s.getPerson().getNic().length() >= 9) {
                    String s1 = s.getPerson().getNic().substring(0, 9);
                    s.getPerson().setNic(s1 + "V");
                }

            }
            getPersonFacade().edit(s.getPerson());
        }
        JsfUtil.addSuccessMessage("Successfully Updated...");
        createInvestigationsAndServiceTable();

    }

    //get vatable items to data table
    public void createInvestigationsAndServiceTable() {
        String sql;
        Map m = new HashMap();

        sql = "select i from Item i where i.retired=false ";
        if (vatableItem) {
            sql += " and i.vatable=true";
        } else {
            sql += " and i.vatable!=true ";
        }

        if (Integer.parseInt(item) == 1) {
            sql += " and (type(i)=:ins or type(i)=:ser) ";
            m.put("ins", Investigation.class);
            m.put("ser", Service.class);

        }
        if (Integer.parseInt(item) == 2) {
            sql += " and type(i)=:ins ";
            m.put("ins", Investigation.class);
            if (itemCategory != null) {
                sql += " and i.category=:cat ";
                m.put("cat", itemCategory);
            }
        }
        if (Integer.parseInt(item) == 3) {
            sql += " and type(i)=:ser ";
            m.put("ser", Service.class);

            if (itemCategory != null) {
                sql += " and i.category=:cat2 ";
                m.put("cat2", itemCategory);
            }
        }
        sql += " order by i.name ";
        items = itemFacade.findByJpql(sql, m);

    }

    // Edit vat precentage of vatable items
    public void editVatableOfVatableItems() {

        if (errorCheck()) {
            return;
        }
        if (vatableStatus == true) {
            for (Item i : selectedItems) {
                i.setVatPercentage(vatPrecentage);
                i.setVatable(true);
                itemFacade.edit(i);
            }
            JsfUtil.addSuccessMessage("Succesfully Edited VAT For " + selectedItems.size() + " records with vat status ");
        } else {
            for (Item i : selectedItems) {

                i.setVatPercentage(vatPrecentage);
                i.setVatable(false);
                itemFacade.edit(i);

            }
            JsfUtil.addSuccessMessage("Succesfully Edited VAT For " + selectedItems.size() + " records and items as without vat items");
        }
        createInvestigationsAndServiceTable();
    }

    // Edit vat precentage to vatable items
    public void addVatableToVatableItems() {
        if (errorCheck()) {
            return;
        }
        if (vatableStatus == true) {
            for (Item i : selectedItems) {
                i.setVatPercentage(vatPrecentage);
                i.setVatable(true);
                itemFacade.edit(i);
            }
            JsfUtil.addSuccessMessage("Succesfully Added VAT For " + selectedItems.size() + " records with vat status ");
        } else {
            for (Item i : selectedItems) {

                i.setVatPercentage(vatPrecentage);
                i.setVatable(false);
                itemFacade.edit(i);

            }
            JsfUtil.addSuccessMessage("Succesfully Added VAT For " + selectedItems.size() + " records and items as without vat items");
        }
        createInvestigationsAndServiceTable();

    }

    // remove vat precentage from vatable items
    public void removeVatableFromVatableItems() {
        if (selectedItems.isEmpty()) {
            JsfUtil.addErrorMessage("Please Select the item");
            return;
        }
        if (vatableStatus == true) {
            for (Item i : selectedItems) {

                i.setVatPercentage(vatPrecentage);
                i.setVatable(true);
                itemFacade.edit(i);
            }
            JsfUtil.addSuccessMessage("Succesfully Removed VAT For " + selectedItems.size() + " records with vat status ");
        } else {
            for (Item i : selectedItems) {

                i.setVatPercentage(vatPrecentage);
                i.setVatable(false);
                itemFacade.edit(i);

            }
            JsfUtil.addSuccessMessage("Succesfully Removed VAT For " + selectedItems.size() + " records and items as without vat");
        }
    }

    //error check
    public boolean errorCheck() {

        if (selectedItems.isEmpty()) {
            JsfUtil.addErrorMessage("Please Select the item");
            return true;
        }
        ////System.out.println("1.vatPrecentage = " + vatPrecentage);
        if (vatPrecentage == null) {
            // //System.out.println("2.vatPrecentage = " + vatPrecentage);
            JsfUtil.addErrorMessage("Pleace Check your VAT presentage Value");
            return true;

        }
        if (vatPrecentage <= 0.0) {
            ////System.out.println("3.vatPrecentage = " + vatPrecentage);
            JsfUtil.addErrorMessage("Pleace Check your VAT presentage Value");
            return true;
        }
        return false;
    }

    public void createAllSessionAsVatable() {
        for (ServiceSession s : fetchAllSessions()) {
            s.setVatable(true);
            serviceSessionFacade.edit(s);
        }
    }

    public void createAllSessionAsChannel() {
        for (ServiceSession s : fetchAllSessions()) {
            s.setForBillType(BillType.Channel);
            serviceSessionFacade.edit(s);
        }
    }

    public void createAllSessionAsNotVatable() {
        for (ServiceSession s : fetchAllSessions()) {
            s.setVatable(false);
            serviceSessionFacade.edit(s);
        }
    }

    public List<ServiceSession> fetchAllSessions() {
        String sql;
        Map m = new HashMap();
        List<ServiceSession> sessions = new ArrayList<>();
        sql = "Select s From ServiceSession s "
                + " where s.retired=false "
                + " and s.originatingSession is null "
                + " and type(s)=:class ";
        m.put("class", ServiceSession.class);

        sessions = serviceSessionFacade.findByJpql(sql, m);

        sql = "Select s From ServiceSession s where s.retired=false "
                + " and s.originatingSession is not null "
                + " and s.sessionDate >=:cd "
                + " and type(s)=:class ";
        m.put("cd", new Date());

        sessions.addAll(serviceSessionFacade.findByJpql(sql, m, TemporalType.TIMESTAMP));

        return sessions;
    }

    public void fillDepartmentss() {

        String sql;
        Map m = new HashMap();

        sql = "select d from Department d "
                + " where d.retired=false ";

        if (departmentType != null) {
            sql += " and d.departmentType=:depT";
            m.put("depT", departmentType);
        }

        departments = getDepartmentFacade().findByJpql(sql, m);

    }

    public void createAllBillTypesFirstAndLastBill() {
        bills = new ArrayList<>();
        List<Object> objects = fetchAllBilledBillTypes();
        for (Object ob : objects) {
            BillType bt = (BillType) ob;
            Bill b = fetchBill(bt, true);
            if (b != null) {
                bills.add(b);
            }
            b = fetchBill(bt, false);
            if (b != null) {
                bills.add(b);
            }
        }
    }

    public void createDuplicateBillTableByBillType() {
        bills = new ArrayList<>();
        BillListWithTotals totals = billEjb.findBillsAndTotals(fromDate, toDate, new BillType[]{reportKeyWord.getBillType()}, null, null, null, null);
        for (Bill b : totals.getBills()) {
//            System.err.println("Time For In = " + new Date());
            for (Bill bb : totals.getBills()) {
                try {
                    if (b.getInsId().equals(bb.getInsId()) && !b.getId().equals(bb.getId())) {
                        bills.add(b);
                    }
                } catch (Exception e) {
                }
            }
//            System.err.println("Time For Out = " + new Date());
        }

    }

    public void createBillTable() {
        bills = new ArrayList<>();
        BillListWithTotals totals = billEjb.findBillsAndTotals(fromDate, toDate, new BillType[]{reportKeyWord.getBillType()}, null, null, null, null);
        for (Bill b : totals.getBills()) {
            bills.add(b);
        }

    }

    private List<Object> fetchAllBilledBillTypes() {
        List<Object> objects = new ArrayList<>();
        String sql;

        sql = " select distinct(b.billType) from BilledBill b where "
                + " b.retired=false "
                + " and b.billType is not null ";

        objects = getBillFacade().findObjectByJpql(sql);

        return objects;
    }

    private Bill fetchBill(BillType bt, boolean frist) {
        Bill b = new BilledBill();
        String sql;
        Map m = new HashMap();
        sql = " select b from Bill b where "
                + " b.retired=false "
                + " and b.billType=:bt ";
        if (frist) {
            sql += " order by b.createdAt ";
        } else {
            sql += " order by b.createdAt desc";
        }
        m.put("bt", bt);
        b = getBillFacade().findFirstByJpql(sql, m);
        return b;
    }

    public void createCodeSelectedCategory() {
        Map m = new HashMap();
        String sql = "select c from Amp c "
                + " where c.retired=false";
        if (departmentType != null) {
            sql += " and c.departmentType=:dep ";
            m.put("dep", departmentType);
        }
        if (itemCategory != null) {
            sql += " and c.category=:cat ";
            m.put("cat", itemCategory);
        }
        sql += " order by c.name";
        items = itemFacade.findByJpql(sql, m);
    }

    public void createremoveAllCodes() {

        Map m = new HashMap();
        String sql = "select c from Amp c "
                + " where c.retired=false"
                //                + " and c.category=:cat "
                + " and (c.departmentType is null "
                + " or c.departmentType=:dep) "
                + " order by c.name";

        m.put("dep", DepartmentType.Pharmacy);
//        m.put("cat", itemCategory);

        items = itemFacade.findByJpql(sql, m);

        int j = 1;

        for (Item i : items) {
            i.setCode("");
            itemFacade.edit(i);
        }

    }

    public void createCodeSelectedCategoryStores() {
        if (itemCategory == null) {
            JsfUtil.addErrorMessage("Please Select Category");
            return;
        }
        if (itemCategory.getCode().equals("") || itemCategory.getCode() == null) {
            JsfUtil.addErrorMessage("Please Check Category Code");
            return;
        }
        Map m = new HashMap();
        String sql = "select c from Amp c "
                + " where c.retired=false "
                + " and c.category=:cat "
                + " and c.departmentType=:dep "
                + " order by c.name ";

        m.put("dep", DepartmentType.Store);
        m.put("cat", itemCategory);

        items = itemFacade.findByJpql(sql, m);

        int j = 1;

        for (Item i : items) {
            DecimalFormat df = new DecimalFormat("0000");
//            df=new DecimalFormat("####");
//            //System.out.println("df = " + df.format(j));
            i.setCode(itemCategory.getCode() + df.format(j));
            itemFacade.edit(i);
            j++;
        }

    }

    public void createremoveAllCodesStores() {
        Map m = new HashMap();
        String sql = "select c from Amp c "
                + " where c.retired=false "
                //                + " and c.category=:cat "
                + " and c.departmentType=:dep "
                + " order by c.name ";

        m.put("dep", DepartmentType.Store);
//        m.put("cat", itemCategory);

        items = itemFacade.findByJpql(sql, m);

        for (Item i : items) {
//            //System.out.println("i.getName() = " + i.getName());
//            DecimalFormat df = new DecimalFormat("0000");
//            //System.out.println("df = " + df.format(j));
//            df=new DecimalFormat("####");
//            //System.out.println("df = " + df.format(j));
            i.setCode("");
//            //System.out.println("i.getCode() = " + i.getCode());
            itemFacade.edit(i);
        }

    }

    public void createPatientInvestigationsTable() {
        Map temMap = new HashMap();
//        if (getSearchKeyword().getBillNo() == null && getSearchKeyword().getBillNo().trim().equals("")) {
//            JsfUtil.addErrorMessage("Please Select A bill Number");
//            return ;
//        }

        String sql = "select pi from PatientInvestigation pi join pi.investigation  "
                + " i join pi.billItem.bill b join b.patient.person p where "
                + " b.createdAt between :fromDate and :toDate  ";

        if (getSearchKeyword().getBillNo() != null && !getSearchKeyword().getBillNo().trim().equals("")) {
            sql += " and  ((b.insId) like :billNo )";
            temMap.put("billNo", "%" + getSearchKeyword().getBillNo().trim().toUpperCase() + "%");
        }

        if (getSearchKeyword().getItemName() != null && !getSearchKeyword().getItemName().trim().equals("")) {
            sql += " and  ((i.name) like :itm )";
            temMap.put("itm", "%" + getSearchKeyword().getItemName().trim().toUpperCase() + "%");
        }

        sql += " order by pi.id desc  ";

        temMap.put("toDate", getToDate());
        temMap.put("fromDate", getFromDate());

        patientInvestigations = getPatientInvestigationFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP, 50);

    }

    public void deActiveSelectedPatientReport(PatientReport pr) {
        pr.setRetired(true);
        pr.setRetiredAt(new Date());
        pr.setRetireComments("Admin Report Deactivated");
        getPatientReportFacade().edit(pr);
        JsfUtil.addSuccessMessage("Deactivated");
    }

    public void activeSelectedPatientReport(PatientReport pr) {
        pr.setRetired(false);
        pr.setRetiredAt(null);
        pr.setRetireComments("Admin Report Activated");
        getPatientReportFacade().edit(pr);
        JsfUtil.addSuccessMessage("Activated");
    }

    public void itemChangeListener() {
        itemCategory = null;
    }

    public Class[] getItemTypes() {

        Class[] items = {Investigation.class, Service.class};
        return items;

    }

    public void fillPharmacyCategory() {
        if (getReportKeyWord().getString().equals("0")) {
            pharmaceuticalItemCategorys = fetchPharmacyCategories(true);
        } else {
            pharmaceuticalItemCategorys = fetchPharmacyCategories(false);
        }
    }

    public void actveSelectedCategories() {
        if (selectedPharmaceuticalItemCategorys.isEmpty()) {
            JsfUtil.addErrorMessage("Please Select Category");
            return;
        }
        for (PharmaceuticalItemCategory c : selectedPharmaceuticalItemCategorys) {
            c.setRetired(false);
            c.setRetireComments("Category Bulk Activate");
            c.setRetiredAt(new Date());
            c.setRetirer(sessionController.getLoggedUser());
            getPharmaceuticalItemCategoryFacade().edit(c);
        }
        fillPharmacyCategory();
    }

    public void causeError() {
        throw new RuntimeException("This is a test exception to verify error handling.");
    }

    public void deActveSelectedCategories() {
        if (selectedPharmaceuticalItemCategorys.isEmpty()) {
            JsfUtil.addErrorMessage("Please Select Category");
            return;
        }
        for (PharmaceuticalItemCategory c : selectedPharmaceuticalItemCategorys) {
            c.setRetired(true);
            c.setRetireComments("Category Bulk De-Activate");
            c.setRetiredAt(new Date());
            c.setRetirer(sessionController.getLoggedUser());
            getPharmaceuticalItemCategoryFacade().edit(c);
        }
        fillPharmacyCategory();
    }

    public void downloadAsExcel() {
        getItems();
        try {
            // Create a new Excel workbook
            Workbook workbook = new XSSFWorkbook();
            Sheet sheet = workbook.createSheet("Doctor Data");

            // Create a header row
            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Category");
            headerRow.createCell(1).setCellValue("Name");
            headerRow.createCell(2).setCellValue("Code");
            headerRow.createCell(3).setCellValue("Barcode");
            headerRow.createCell(4).setCellValue("VMP");

            // Add more columns as needed
            // Populate the data rows
            int rowNum = 1;
            for (Item i : items) {
                Row row = sheet.createRow(rowNum++);
                if (i.getCategory().getName() != null || !i.getCategory().getName().trim().equals("")) {
                    row.createCell(0).setCellValue(i.getCategory().getName());
                }
                if (i.getName() != null || !i.getName().trim().equals("")) {
                    row.createCell(1).setCellValue(i.getName());
                }
                if (!i.getCode().trim().equals("")) {
                    row.createCell(2).setCellValue(i.getCode());
                }
                if (!i.getBarcode().trim().equals("")) {
                    row.createCell(3).setCellValue(i.getBarcode());
                }
                if (i.getVmp() != null) {
                    row.createCell(4).setCellValue(i.getVmp().getName());
                }

            }

            // Set the response headers to initiate the download
            FacesContext context = FacesContext.getCurrentInstance();
            HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename=\"amp_data.xlsx\"");

            // Write the workbook to the response output stream
            workbook.write(response.getOutputStream());
            workbook.close();
            context.responseComplete();
        } catch (Exception e) {
            // Handle any exceptions
            e.printStackTrace();
        }
    }

    private List<PharmaceuticalItemCategory> fetchPharmacyCategories(boolean active) {
//        items = getFacade().findAll("name", true);
        String sql = " select c from PharmaceuticalItemCategory c where ";
        if (active) {
            sql += " c.retired=false ";
        } else {
            sql += " c.retired!=false ";
        }
        sql += " order by c.description, c.name ";

        return getPharmaceuticalItemCategoryFacade().findByJpql(sql);
    }

//    Getters & Setters
    public PatientReportItemValueFacade getPatientReportItemValueFacade() {
        return patientReportItemValueFacade;
    }

    public void setPatientReportItemValueFacade(PatientReportItemValueFacade patientReportItemValueFacade) {
        this.patientReportItemValueFacade = patientReportItemValueFacade;
    }

    public PatientInvestigationItemValueFacade getPatientInvestigationItemValueFacade() {
        return patientInvestigationItemValueFacade;
    }

    public void setPatientInvestigationItemValueFacade(PatientInvestigationItemValueFacade patientInvestigationItemValueFacade) {
        this.patientInvestigationItemValueFacade = patientInvestigationItemValueFacade;
    }

    public PatientReportFacade getPatientReportFacade() {
        return patientReportFacade;
    }

    public void setPatientReportFacade(PatientReportFacade patientReportFacade) {
        this.patientReportFacade = patientReportFacade;
    }

    public PatientInvestigationFacade getPatientInvestigationFacade() {
        return patientInvestigationFacade;
    }

    public void setPatientInvestigationFacade(PatientInvestigationFacade patientInvestigationFacade) {
        this.patientInvestigationFacade = patientInvestigationFacade;
    }

    public BillComponentFacade getBillComponentFacade() {
        return billComponentFacade;
    }

    public void setBillComponentFacade(BillComponentFacade billComponentFacade) {
        this.billComponentFacade = billComponentFacade;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    public BillEntryFacade getBillEntryFacade() {
        return billEntryFacade;
    }

    public void setBillEntryFacade(BillEntryFacade billEntryFacade) {
        this.billEntryFacade = billEntryFacade;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public List<Bill> getBills() {
        return bills;
    }

    public void setBills(List<Bill> bills) {
        this.bills = bills;
    }

    public List<Bill> getSelectedBills() {
        return selectedBills;
    }

    public void setSelectedBills(List<Bill> selectedBills) {
        this.selectedBills = selectedBills;
    }

    public List<Institution> getInstitutions() {
        if (institutions == null) {
            institutions = new ArrayList<>();
        }
        return institutions;
    }

    public void setInstitutions(List<Institution> institutions) {
        this.institutions = institutions;
    }

    public List<Institution> getSelectedInstitutions() {
        if (selectedInstitutions == null) {
            selectedInstitutions = new ArrayList<>();
        }
        return selectedInstitutions;
    }

    public void setSelectedInstitutions(List<Institution> selectedInstitutions) {
        this.selectedInstitutions = selectedInstitutions;
    }

    public double getVal1() {
        return val1;
    }

    public void setVal1(double val1) {
        this.val1 = val1;
    }

    public double getVal2() {
        return val2;
    }

    public void setVal2(double val2) {
        this.val2 = val2;
    }

    public double getVal3() {
        return val3;
    }

    public void setVal3(double val3) {
        this.val3 = val3;
    }

    public double getVal4() {
        return val4;
    }

    public void setVal4(double val4) {
        this.val4 = val4;
    }

    public boolean isBool1() {
        return bool1;
    }

    public void setBool1(boolean bool1) {
        this.bool1 = bool1;
    }

    public boolean isBool2() {
        return bool2;
    }

    public void setBool2(boolean bool2) {
        this.bool2 = bool2;
    }

    public boolean isBool3() {
        return bool3;
    }

    public void setBool3(boolean bool3) {
        this.bool3 = bool3;
    }

    public boolean isBool4() {
        return bool4;
    }

    public void setBool4(boolean bool4) {
        this.bool4 = bool4;
    }

    public ReportKeyWord getReportKeyWord() {
        if (reportKeyWord == null) {
            reportKeyWord = new ReportKeyWord();
        }
        return reportKeyWord;
    }

    public void setReportKeyWord(ReportKeyWord reportKeyWord) {
        this.reportKeyWord = reportKeyWord;
    }

    public StaffFacade getStaffFacade() {
        return staffFacade;
    }

    public void setStaffFacade(StaffFacade staffFacade) {
        this.staffFacade = staffFacade;
    }

    public PersonFacade getPersonFacade() {
        return personFacade;
    }

    public void setPersonFacade(PersonFacade personFacade) {
        this.personFacade = personFacade;
    }

    public Category getItemCategory() {
        return itemCategory;
    }

    public void setItemCategory(Category itemCategory) {
        this.itemCategory = itemCategory;
    }

    public String getItem() {
        return item;
    }

    public void setItem(String item) {
        this.item = item;
    }

    public List<Item> getItems() {
        return items;
    }

    public void setItems(List<Item> items) {
        this.items = items;
    }

    public boolean isVatableItem() {
        return vatableItem;
    }

    public void setVatableItem(boolean vatableItem) {
        this.vatableItem = vatableItem;
    }

    public List<Item> getSelectedItems() {
        return selectedItems;
    }

    public void setSelectedItems(List<Item> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public boolean isEditableVatableItem() {
        return editableVatableItem;
    }

    public void setEditableVatableItem(boolean editableVatableItem) {
        this.editableVatableItem = editableVatableItem;
    }

    public Double getVatPrecentage() {
        return vatPrecentage;
    }

    public void setVatPrecentage(Double vatPrecentage) {
        this.vatPrecentage = vatPrecentage;
    }

    public boolean isVatableStatus() {
        return vatableStatus;
    }

    public void setVatableStatus(boolean vatableStatus) {
        this.vatableStatus = vatableStatus;
    }

    public DepartmentFacade getDepartmentFacade() {
        return departmentFacade;
    }

    public void setDepartmentFacade(DepartmentFacade departmentFacade) {
        this.departmentFacade = departmentFacade;
    }

    public List<Department> getDepartments() {
        if (departments == null) {
            departments = new ArrayList<>();
        }
        return departments;
    }

    public void setDepartments(List<Department> departments) {
        this.departments = departments;
    }

    public DepartmentType getDepartmentType() {
        return departmentType;
    }

    public void setDepartmentType(DepartmentType departmentType) {
        this.departmentType = departmentType;
    }

    public List<DepartmentType> completeDepartmentType(String qry) {
        List<DepartmentType> filteredTypes = new ArrayList<>();
        if (qry == null || qry.trim().isEmpty()) {
            return Arrays.asList(DepartmentType.values());
        }

        String query = qry.toLowerCase().trim();
        for (DepartmentType type : DepartmentType.values()) {
            String label = type.getLabel();
            boolean labelMatches = label != null && label.toLowerCase().contains(query);
            boolean nameMatches = type.name().toLowerCase().contains(query);
            if (labelMatches || nameMatches) {
                filteredTypes.add(type);
            }
        }
        return filteredTypes;
    }

    public List<DepartmentType> getDepartmentTypeList() {
        return Arrays.asList(DepartmentType.values());
    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfMonth(new Date());
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfMonth(new Date());
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public SearchKeyword getSearchKeyword() {
        if (searchKeyword == null) {
            searchKeyword = new SearchKeyword();
        }
        return searchKeyword;
    }

    public void setSearchKeyword(SearchKeyword searchKeyword) {
        this.searchKeyword = searchKeyword;
    }

    public List<PatientInvestigation> getPatientInvestigations() {
        return patientInvestigations;
    }

    public void setPatientInvestigations(List<PatientInvestigation> patientInvestigations) {
        this.patientInvestigations = patientInvestigations;
    }

    public PharmaceuticalItemCategoryFacade getPharmaceuticalItemCategoryFacade() {
        return pharmaceuticalItemCategoryFacade;
    }

    public void setPharmaceuticalItemCategoryFacade(PharmaceuticalItemCategoryFacade pharmaceuticalItemCategoryFacade) {
        this.pharmaceuticalItemCategoryFacade = pharmaceuticalItemCategoryFacade;
    }

    public List<PharmaceuticalItemCategory> getPharmaceuticalItemCategorys() {
        if (pharmaceuticalItemCategorys == null) {
            pharmaceuticalItemCategorys = new ArrayList<>();
        }
        return pharmaceuticalItemCategorys;
    }

    public void setPharmaceuticalItemCategorys(List<PharmaceuticalItemCategory> pharmaceuticalItemCategorys) {
        this.pharmaceuticalItemCategorys = pharmaceuticalItemCategorys;
    }

    public List<PharmaceuticalItemCategory> getSelectedPharmaceuticalItemCategorys() {
        if (selectedPharmaceuticalItemCategorys == null) {
            selectedPharmaceuticalItemCategorys = new ArrayList<>();
        }
        return selectedPharmaceuticalItemCategorys;
    }

    public void setSelectedPharmaceuticalItemCategorys(List<PharmaceuticalItemCategory> selectedPharmaceuticalItemCategorys) {
        this.selectedPharmaceuticalItemCategorys = selectedPharmaceuticalItemCategorys;
    }

    public int getManageCheckEnteredDataIndex() {
        return manageCheckEnteredDataIndex;
    }

    public void setManageCheckEnteredDataIndex(int manageCheckEnteredDataIndex) {
        this.manageCheckEnteredDataIndex = manageCheckEnteredDataIndex;
    }

    public String navigateToAdminDataAdministration() {
        return "/dataAdmin/admin_data_administration?faces-redirect=true";
    }

    public void clearAllJpaCaches() {
        try {
            if (cacheAdminService != null) {
                cacheAdminService.clearAll();
            }
            JsfUtil.addSuccessMessage("Cleared JPA shared caches.");
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Failed to clear caches: " + getExceptionMessage(e));
        }
    }

    public String getErrors() {
        return errors;
    }

    public void setErrors(String errors) {
        this.errors = errors;
    }

    public String getSuggestedSql() {
        return suggestedSql;
    }

    public void setSuggestedSql(String suggestedSql) {
        this.suggestedSql = suggestedSql;
    }

    public String getExecutionFeedback() {
        return executionFeedback;
    }

    public void setExecutionFeedback(String executionFeedback) {
        this.executionFeedback = executionFeedback;
    }

    // Getters and setters for dual database support
    public boolean isRunOnMainDatabase() {
        return runOnMainDatabase;
    }

    public void setRunOnMainDatabase(boolean runOnMainDatabase) {
        this.runOnMainDatabase = runOnMainDatabase;
    }

    public boolean isRunOnAuditDatabase() {
        return runOnAuditDatabase;
    }

    public void setRunOnAuditDatabase(boolean runOnAuditDatabase) {
        this.runOnAuditDatabase = runOnAuditDatabase;
    }

    public String getMainDatabaseErrors() {
        return mainDatabaseErrors;
    }

    public void setMainDatabaseErrors(String mainDatabaseErrors) {
        this.mainDatabaseErrors = mainDatabaseErrors;
    }

    public String getAuditDatabaseErrors() {
        return auditDatabaseErrors;
    }

    public void setAuditDatabaseErrors(String auditDatabaseErrors) {
        this.auditDatabaseErrors = auditDatabaseErrors;
    }

    public String getMainDatabaseSuggestedSql() {
        return mainDatabaseSuggestedSql;
    }

    public void setMainDatabaseSuggestedSql(String mainDatabaseSuggestedSql) {
        this.mainDatabaseSuggestedSql = mainDatabaseSuggestedSql;
    }

    public String getAuditDatabaseSuggestedSql() {
        return auditDatabaseSuggestedSql;
    }

    public void setAuditDatabaseSuggestedSql(String auditDatabaseSuggestedSql) {
        this.auditDatabaseSuggestedSql = auditDatabaseSuggestedSql;
    }

    /** Display-only text: feedback with HTML line-break markers turned into newlines. */
    private static String feedbackAsPlainText(String feedback) {
        return feedback == null ? null : feedback.replaceAll("(?i)<br\\s*/?>", "\n");
    }

    public String getExecutionFeedbackText() {
        return feedbackAsPlainText(executionFeedback);
    }

    public String getMainDatabaseExecutionFeedbackText() {
        return feedbackAsPlainText(mainDatabaseExecutionFeedback);
    }

    public String getAuditDatabaseExecutionFeedbackText() {
        return feedbackAsPlainText(auditDatabaseExecutionFeedback);
    }

    public String getMainDatabaseExecutionFeedback() {
        return mainDatabaseExecutionFeedback;
    }

    public void setMainDatabaseExecutionFeedback(String mainDatabaseExecutionFeedback) {
        this.mainDatabaseExecutionFeedback = mainDatabaseExecutionFeedback;
    }

    public String getAuditDatabaseExecutionFeedback() {
        return auditDatabaseExecutionFeedback;
    }

    public void setAuditDatabaseExecutionFeedback(String auditDatabaseExecutionFeedback) {
        this.auditDatabaseExecutionFeedback = auditDatabaseExecutionFeedback;
    }

    public String getCreatedSql() {
        return createdSql;
    }

    public void setCreatedSql(String createdSql) {
        this.createdSql = createdSql;
    }

    public String getSelectedWikiTableName() {
        return selectedWikiTableName;
    }

    public void setSelectedWikiTableName(String selectedWikiTableName) {
        this.selectedWikiTableName = selectedWikiTableName;
    }

    public String getAlterSql() {
        return alterSql;
    }

    public void setAlterSql(String alterSql) {
        this.alterSql = alterSql;
    }

    public int getTabIndex() {
        return tabIndex;
    }

    public void setTabIndex(int tabIndex) {
        this.tabIndex = tabIndex;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getProgress() {
        return progress;
    }

    public void setProgress(int progress) {
        this.progress = progress;
    }

    public String getProgressMessage() {
        return progressMessage;
    }

    public void setProgressMessage(String progressMessage) {
        this.progressMessage = progressMessage;
    }

    public String getAllCreateStetements() {
        return allCreateStetements;
    }

    public void setAllCreateStetements(String allCreateStetements) {
        this.allCreateStetements = allCreateStetements;
    }

    public int getTabIndexMissingFields() {
        return tabIndexMissingFields;
    }

    public void setTabIndexMissingFields(int tabIndexMissingFields) {
        this.tabIndexMissingFields = tabIndexMissingFields;
    }

    public List<Path> getLogs() {
        return logs;
    }

    public void setLogs(List<Path> logs) {
        this.logs = logs;
    }

    public Path getSelected() {
        return selected;
    }

    public void setSelected(Path selected) {
        this.selected = selected;
    }

    /**
     * Corrects BillItemFinanceDetails and BillFinanceDetails for historical
     * inpatient direct issue bills within the selected date range.
     *
     * Skips bills that already have BillFinanceDetails populated (non-zero totalCostValue).
     * Uses the same service method as new bill settlement for consistency.
     */
    public void correctInpatientDirectIssueBillFinanceDetails() {
        int processed = 0;
        int updated = 0;
        int skipped = 0;

        // Target bill types for inpatient direct issues
        List<BillTypeAtomic> targetTypes = Arrays.asList(
                BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE,
                BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE,
                BillTypeAtomic.DIRECT_ISSUE_THEATRE_MEDICINE,
                BillTypeAtomic.DIRECT_ISSUE_STORE_INWARD,
                BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD
        );

        // Build JPQL query with date range
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("types", targetTypes);

        StringBuilder jpql = new StringBuilder(
                "SELECT b FROM Bill b WHERE b.retired = :ret AND b.billTypeAtomic IN :types"
        );
        if (fromDate != null) {
            jpql.append(" AND b.createdAt >= :fromDate");
            params.put("fromDate", fromDate);
        }
        if (toDate != null) {
            jpql.append(" AND b.createdAt <= :toDate");
            params.put("toDate", toDate);
        }

        List<Bill> bills = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);

        for (Bill bill : bills) {
            processed++;

            // Skip if BillFinanceDetails already has data (non-zero totalCostValue)
            if (bill.getBillFinanceDetails() != null
                    && bill.getBillFinanceDetails().getTotalCostValue() != null
                    && bill.getBillFinanceDetails().getTotalCostValue().compareTo(BigDecimal.ZERO) != 0) {
                skipped++;
                continue;
            }

            // Call existing service method to populate BIFD and BFD
            billService.createBillFinancialDetailsForInpatientDirectIssueBill(bill);
            updated++;
        }

        // Build feedback message
        StringBuilder output = new StringBuilder();
        output.append("Inpatient Direct Issue Finance Details Correction\n");
        output.append("=================================================\n");
        output.append("Processed: ").append(processed).append(" bills\n");
        output.append("Updated: ").append(updated).append(" bills\n");
        output.append("Skipped (already populated): ").append(skipped).append(" bills\n");
        if (fromDate != null || toDate != null) {
            output.append("Date range: ").append(fromDate).append(" to ").append(toDate);
        }
        executionFeedback = output.toString();
    }

    /**
     * Corrects finance details for OPD and pharmacy retail sale bills.
     * This method populates BillItemFinanceDetails and BillFinanceDetails for historical
     * OPD and pharmacy retail sale bills with missing or incorrect stock values.
     * Stock values are made negative as stock goes out during sales.
     */
    public void correctOpdAndPharmacyRetailSaleBillFinanceDetails() {
        int processed = 0;
        int updated = 0;
        int skipped = 0;

        // Target bill types for OPD and pharmacy retail sales
        List<BillTypeAtomic> targetTypes = Arrays.asList(
                // OPD Bills with stock going out (OPD_IN service type)
                BillTypeAtomic.OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER,
                BillTypeAtomic.OPD_BILL_WITH_PAYMENT,
                BillTypeAtomic.PACKAGE_OPD_BATCH_BILL_PAYMENT_COLLECTION_AT_CASHIER,
                BillTypeAtomic.PACKAGE_OPD_BATCH_BILL_WITH_PAYMENT,
                BillTypeAtomic.PACKAGE_OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER,
                BillTypeAtomic.PACKAGE_OPD_BILL_WITH_PAYMENT,

                // Pharmacy Retail Sales with stock going out
                BillTypeAtomic.PHARMACY_RETAIL_SALE,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_PREBILL_SETTLED_AT_CASHIER
        );

        // Build JPQL query with date range
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("types", targetTypes);

        StringBuilder jpql = new StringBuilder(
                "SELECT b FROM Bill b WHERE b.retired = :ret AND b.billTypeAtomic IN :types"
        );
        if (fromDate != null) {
            jpql.append(" AND b.createdAt >= :fromDate");
            params.put("fromDate", fromDate);
        }
        if (toDate != null) {
            jpql.append(" AND b.createdAt <= :toDate");
            params.put("toDate", toDate);
        }

        List<Bill> bills = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);

        for (Bill bill : bills) {
            processed++;

            // Skip if BillFinanceDetails already has negative totalCostValue (already corrected)
            if (bill.getBillFinanceDetails() != null
                    && bill.getBillFinanceDetails().getTotalCostValue() != null
                    && bill.getBillFinanceDetails().getTotalCostValue().compareTo(BigDecimal.ZERO) <= 0) {
                skipped++;
                continue;
            }

            // Call service method to populate/correct BIFD and BFD
            billService.createBillFinancialDetailsForOpdAndPharmacyRetailSaleBill(bill);
            updated++;
        }

        // Build feedback message
        StringBuilder output = new StringBuilder();
        output.append("OPD and Pharmacy Retail Sale Finance Details Correction\n");
        output.append("======================================================\n");
        output.append("Processed: ").append(processed).append(" bills\n");
        output.append("Updated: ").append(updated).append(" bills\n");
        output.append("Skipped (already corrected): ").append(skipped).append(" bills\n");
        if (fromDate != null || toDate != null) {
            output.append("Date range: ").append(fromDate).append(" to ").append(toDate);
        }
        executionFeedback = output.toString();
    }

    // Batch processing configuration
    private static final int BATCH_SIZE_FOR_FINANCE_CORRECTION = 100; // Process 100 bills per batch

    /**
     * Corrects finance details for historical Return Without Tracing bills.
     * Creates BillItemFinanceDetails and BillFinanceDetails for bills that were created
     * before the BIFD/BFD implementation was added to the return process.
     * Uses batch processing for better performance with large datasets.
     */
    public void correctReturnWithoutTracingBillFinanceDetails() {
        long startTime = System.currentTimeMillis();
        int totalProcessed = 0;
        int totalUpdated = 0;
        int totalSkipped = 0;
        int batchNumber = 0;

        // Target Return Without Tracing bill type
        List<BillTypeAtomic> targetTypes = Arrays.asList(
                BillTypeAtomic.PHARMACY_RETURN_WITHOUT_TREASING
        );

        // Build base JPQL query with date range
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("types", targetTypes);

        StringBuilder jpql = new StringBuilder(
                "SELECT b FROM Bill b WHERE b.retired = :ret AND b.billTypeAtomic IN :types"
        );
        if (fromDate != null) {
            jpql.append(" AND b.createdAt >= :fromDate");
            params.put("fromDate", fromDate);
        }
        if (toDate != null) {
            jpql.append(" AND b.createdAt <= :toDate");
            params.put("toDate", toDate);
        }
        jpql.append(" ORDER BY b.id"); // Ensure consistent ordering for pagination

        // First, get total count for progress indication
        String countJpql = jpql.toString().replace("SELECT b FROM", "SELECT COUNT(b) FROM");
        Long totalCount = billFacade.findLongByJpql(countJpql, params, TemporalType.TIMESTAMP);
        if (totalCount == null) totalCount = 0L;

        StringBuilder progressOutput = new StringBuilder();
        progressOutput.append("Return Without Tracing Finance Details Correction\n");
        progressOutput.append("=================================================\n");
        progressOutput.append("Total bills to process: ").append(totalCount).append("\n");
        progressOutput.append("Batch size: ").append(BATCH_SIZE_FOR_FINANCE_CORRECTION).append("\n");
        progressOutput.append("Processing in batches...\n\n");

        boolean hasMoreBatches = true;
        int offset = 0;

        while (hasMoreBatches) {
            batchNumber++;
            int batchProcessed = 0;
            int batchUpdated = 0;
            int batchSkipped = 0;

            // Get next batch of bills (using fromRecord/toRecord pagination)
            int fromRecord = offset;
            int toRecord = offset + BATCH_SIZE_FOR_FINANCE_CORRECTION - 1;
            List<Bill> bills = billFacade.findByJpql(jpql.toString(), params, fromRecord, toRecord);

            if (bills == null || bills.isEmpty()) {
                hasMoreBatches = false;
                break;
            }

            progressOutput.append("Batch ").append(batchNumber).append(": Processing ")
                    .append(bills.size()).append(" bills (").append(offset + 1).append(" to ")
                    .append(offset + bills.size()).append(" of ").append(totalCount).append(")\n");

            for (Bill bill : bills) {
                batchProcessed++;
                totalProcessed++;

                // Skip if bill already has valid finance details for returns
                if (hasValidReturnFinanceDetails(bill)) {
                    batchSkipped++;
                    totalSkipped++;
                    continue;
                }

                try {
                    // Create financial details using the same logic as new returns
                    createFinanceDetailsForHistoricalReturnBill(bill);
                    batchUpdated++;
                    totalUpdated++;
                } catch (Exception e) {
                    // Log error but continue processing other bills
                    String errorMsg = "Error processing Return Without Tracing bill ID " + bill.getId() + ": " + getExceptionMessage(e);
                    System.err.println(errorMsg);
                    progressOutput.append("  ERROR: ").append(errorMsg).append("\n");
                    batchSkipped++;
                    totalSkipped++;
                }
            }

            progressOutput.append("  Batch ").append(batchNumber).append(" results: ")
                    .append(batchUpdated).append(" updated, ")
                    .append(batchSkipped).append(" skipped\n\n");

            offset += BATCH_SIZE_FOR_FINANCE_CORRECTION;

            // Check if we've processed all bills
            if (bills.size() < BATCH_SIZE_FOR_FINANCE_CORRECTION) {
                hasMoreBatches = false;
            }
        }

        long endTime = System.currentTimeMillis();
        long durationMs = endTime - startTime;
        long durationSeconds = durationMs / 1000;

        // Build final feedback message
        progressOutput.append("FINAL RESULTS\n");
        progressOutput.append("=============\n");
        progressOutput.append("Total processed: ").append(totalProcessed).append(" bills\n");
        progressOutput.append("Total updated: ").append(totalUpdated).append(" bills\n");
        progressOutput.append("Total skipped (already populated or errors): ").append(totalSkipped).append(" bills\n");
        progressOutput.append("Batches processed: ").append(batchNumber).append("\n");
        progressOutput.append("Processing time: ").append(durationSeconds).append(" seconds\n");
        if (fromDate != null || toDate != null) {
            progressOutput.append("Date range: ").append(fromDate).append(" to ").append(toDate).append("\n");
        }

        if (totalUpdated > 0) {
            double avgTimePerBill = (double) durationMs / totalUpdated;
            progressOutput.append("Average time per updated bill: ").append(String.format("%.2f", avgTimePerBill)).append(" ms\n");
        }

        executionFeedback = progressOutput.toString();
    }

    /**
     * Creates financial details for a historical Return Without Tracing bill.
     * Uses the same logic as the current implementation in PharmacyReturnwithouttresing.
     */
    private void createFinanceDetailsForHistoricalReturnBill(Bill bill) {
        if (bill == null || bill.getBillItems() == null || bill.getBillItems().isEmpty()) {
            return;
        }

        // Process each bill item
        for (BillItem billItem : bill.getBillItems()) {
            if (billItem.isRetired()) {
                continue;
            }
            createHistoricalBillItemFinanceDetails(billItem);
        }

        // Create bill-level finance details
        createHistoricalBillFinanceDetails(bill);

        // Persist the updated bill
        billFacade.edit(bill);
    }

    /**
     * Creates BIFD for historical bill item using comprehensive logic from PharmacyReturnwithouttresing.
     * Includes PharmacyCostingService integration and complete field population.
     */
    private void createHistoricalBillItemFinanceDetails(BillItem billItem) {
        PharmaceuticalBillItem phi = billItem.getPharmaceuticalBillItem();
        if (phi == null || phi.getStock() == null || phi.getStock().getItemBatch() == null) {
            return;
        }

        // Initialize BIFD (replicating billItem.initializeBillItemFinanceDetails())
        if (billItem.getBillItemFinanceDetails() == null) {
            billItem.setBillItemFinanceDetails(new BillItemFinanceDetails());
            billItem.getBillItemFinanceDetails().setBillItem(billItem);
        }

        BillItemFinanceDetails bifd = billItem.getBillItemFinanceDetails();

        // Set audit information
        bifd.setCreatedAt(new Date());

        // Calculate units per pack using PharmacyCostingService
        pharmacyCostingService.calculateUnitsPerPack(bifd);

        // Set quantities from PharmaceuticalBillItem (negative for returns)
        pharmacyCostingService.addBillItemFinanceDetailQuantitiesFromPharmaceuticalBillItem(phi, bifd);

        // Extract and set rates from ItemBatch (positive values)
        ItemBatch batch = phi.getStock().getItemBatch();
        bifd.setCostRate(BigDecimal.valueOf(batch.getCostRate() != null ? batch.getCostRate() : batch.getPurcahseRate()));
        bifd.setPurchaseRate(BigDecimal.valueOf(batch.getPurcahseRate()));
        bifd.setRetailSaleRate(BigDecimal.valueOf(batch.getRetailsaleRate()));

        // Set line rates (using purchase rate for return pricing)
        bifd.setLineGrossRate(bifd.getPurchaseRate());

        // Apply comprehensive line total calculation
        calculateHistoricalLineTotal(billItem);
    }

    /**
     * Comprehensive line total calculation for historical corrections.
     * Based on PharmacyReturnwithouttresing.calculateLineTotal() method.
     */
    private void calculateHistoricalLineTotal(BillItem bi) {
        BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
        PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();

        // Get current quantities and rates
        BigDecimal qty = fd.getQuantity();
        BigDecimal freeQty = fd.getFreeQuantity();
        BigDecimal rate = fd.getLineGrossRate();

        // Null safety
        if (qty == null) qty = BigDecimal.ZERO;
        if (freeQty == null) freeQty = BigDecimal.ZERO;
        if (rate == null) rate = BigDecimal.ZERO;

        // Use absolute values for calculation (quantities are already negative)
        qty = qty.abs();
        freeQty = freeQty.abs();

        // Calculate total quantity and line total
        BigDecimal totalQty = qty.add(freeQty);
        BigDecimal lineTotal = totalQty.multiply(rate);

        // Set total quantity (negative for returns - stock moving out)
        fd.setTotalQuantity(totalQty.abs().negate());

        // Set financial totals (positive for refund amounts)
        fd.setLineGrossTotal(lineTotal);
        fd.setLineNetTotal(lineTotal);

        // Calculate line net rate
        if (totalQty.compareTo(BigDecimal.ZERO) > 0) {
            fd.setLineNetRate(lineTotal.divide(totalQty, 4, RoundingMode.HALF_UP));
        } else {
            fd.setLineNetRate(BigDecimal.ZERO);
        }

        // Set bill-level rates and totals in BIFD
        fd.setGrossRate(rate);
        fd.setNetRate(fd.getLineNetRate());
        fd.setGrossTotal(lineTotal);
        fd.setNetTotal(lineTotal);

        // Set BillItem legacy fields (matching BIFD values)
        bi.setRate(rate.doubleValue());
        bi.setQty(qty.doubleValue());
        bi.setNetRate(fd.getLineNetRate() != null ? fd.getLineNetRate().doubleValue() : 0.0);
        bi.setGrossValue(lineTotal.doubleValue());
        bi.setNetValue(lineTotal.doubleValue());

        // Calculate unit-based quantities
        boolean isAmpp = bi.getItem() instanceof Ampp;
        BigDecimal unitsPerPack = fd.getUnitsPerPack() != null ? fd.getUnitsPerPack() : BigDecimal.ONE;
        BigDecimal qtyByUnits = isAmpp ? qty.multiply(unitsPerPack) : qty;
        BigDecimal freeQtyByUnits = isAmpp ? freeQty.multiply(unitsPerPack) : freeQty;
        BigDecimal totalQtyByUnits = qtyByUnits.add(freeQtyByUnits);

        // Update BIFD quantities (negative for returns - stock moving out)
        fd.setQuantity(qty.abs().negate());
        fd.setFreeQuantity(freeQty.abs().negate());
        fd.setQuantityByUnits(qtyByUnits.abs().negate());
        fd.setFreeQuantityByUnits(freeQtyByUnits.abs().negate());
        fd.setTotalQuantityByUnits(totalQtyByUnits.abs().negate());

        // Set cost rate fields for consistency
        if (fd.getCostRate() != null) {
            fd.setLineCostRate(fd.getCostRate());
            fd.setBillCostRate(fd.getCostRate());
            fd.setTotalCostRate(fd.getCostRate());

            // Calculate cost values (negative for returns)
            BigDecimal totalCostValue = fd.getCostRate().multiply(totalQtyByUnits.abs());
            fd.setLineCost(totalCostValue.negate());
            fd.setBillCost(totalCostValue.negate());
            fd.setTotalCost(totalCostValue.negate());
        }

        // Set BIFD value fields for aggregation by createHistoricalBillFinanceDetails()
        // Calculate stock valuation values (NEGATIVE for returns)
        if (fd.getCostRate() != null) {
            BigDecimal costValue = fd.getCostRate().multiply(totalQtyByUnits.abs()).negate();
            fd.setValueAtCostRate(costValue);
        }
        if (fd.getPurchaseRate() != null) {
            BigDecimal purchaseValue = fd.getPurchaseRate().multiply(totalQtyByUnits.abs()).negate();
            fd.setValueAtPurchaseRate(purchaseValue);
        }
        if (fd.getRetailSaleRate() != null) {
            BigDecimal retailValue = fd.getRetailSaleRate().multiply(totalQtyByUnits.abs()).negate();
            fd.setValueAtRetailRate(retailValue);
        }

        // Set PharmaceuticalBillItem stock values (negative for returns)
        if (phi != null) {
            double totalQtyInUnits = totalQtyByUnits.doubleValue();
            if (fd.getPurchaseRate() != null) {
                phi.setPurchaseValue(-Math.abs(totalQtyInUnits * fd.getPurchaseRate().doubleValue()));
            }
            if (fd.getCostRate() != null) {
                phi.setCostValue(-Math.abs(totalQtyInUnits * fd.getCostRate().doubleValue()));
                phi.setCostRate(fd.getCostRate().doubleValue());
            }
            if (fd.getRetailSaleRate() != null) {
                phi.setRetailValue(-Math.abs(totalQtyInUnits * fd.getRetailSaleRate().doubleValue()));
                phi.setRetailRate(fd.getRetailSaleRate().doubleValue());
            }
        }

        // Set zero-value fields (no discounts, taxes, or expenses on returns without tracing)
        fd.setLineDiscount(BigDecimal.ZERO);
        fd.setLineTax(BigDecimal.ZERO);
        fd.setLineExpense(BigDecimal.ZERO);
        fd.setBillDiscount(BigDecimal.ZERO);
        fd.setBillTax(BigDecimal.ZERO);
        fd.setBillExpense(BigDecimal.ZERO);
        fd.setTotalDiscount(BigDecimal.ZERO);
        fd.setTotalTax(BigDecimal.ZERO);
        fd.setTotalExpense(BigDecimal.ZERO);
    }

    /**
     * Creates BFD for historical bill with aggregated values.
     */
    private void createHistoricalBillFinanceDetails(Bill bill) {
        if (bill.getBillFinanceDetails() == null) {
            bill.setBillFinanceDetails(new BillFinanceDetails());
            bill.getBillFinanceDetails().setBill(bill);
        }

        BillFinanceDetails bfd = bill.getBillFinanceDetails();

        // Aggregate totals from bill items
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalCostValue = BigDecimal.ZERO;
        BigDecimal totalPurchaseValue = BigDecimal.ZERO;
        BigDecimal totalRetailValue = BigDecimal.ZERO;

        for (BillItem billItem : bill.getBillItems()) {
            if (billItem.isRetired() || billItem.getBillItemFinanceDetails() == null) {
                continue;
            }

            BillItemFinanceDetails bifd = billItem.getBillItemFinanceDetails();

            // Aggregate positive revenue
            if (bifd.getGrossTotal() != null) {
                totalGross = totalGross.add(bifd.getGrossTotal());
            }

            // Aggregate negative stock valuations
            if (bifd.getValueAtCostRate() != null) {
                totalCostValue = totalCostValue.add(bifd.getValueAtCostRate());
            }
            if (bifd.getValueAtPurchaseRate() != null) {
                totalPurchaseValue = totalPurchaseValue.add(bifd.getValueAtPurchaseRate());
            }
            if (bifd.getValueAtRetailRate() != null) {
                totalRetailValue = totalRetailValue.add(bifd.getValueAtRetailRate());
            }
        }

        // Set aggregated values
        bfd.setGrossTotal(totalGross);
        bfd.setNetTotal(totalGross);
        bfd.setTotalCostValue(totalCostValue);
        bfd.setTotalPurchaseValue(totalPurchaseValue);
        bfd.setTotalRetailSaleValue(totalRetailValue);
    }

    /**
     * Checks if a return without tracing bill already has valid finance details.
     * For returns, we expect:
     * - BillFinanceDetails with negative stock valuation values
     * - BillItemFinanceDetails for each bill item with proper calculations
     * - Consistent positive revenue totals
     */
    private boolean hasValidReturnFinanceDetails(Bill bill) {
        // Must have BillFinanceDetails
        BillFinanceDetails bfd = bill.getBillFinanceDetails();
        if (bfd == null) {
            return false;
        }

        // For returns, totalCostValue should be negative (stock moving out)
        if (bfd.getTotalCostValue() == null || bfd.getTotalCostValue().compareTo(BigDecimal.ZERO) >= 0) {
            return false;
        }

        // Must have at least one BillItemFinanceDetails that makes sense
        boolean hasValidBIFD = false;
        for (BillItem billItem : bill.getBillItems()) {
            if (billItem.isRetired()) {
                continue;
            }

            BillItemFinanceDetails bifd = billItem.getBillItemFinanceDetails();
            if (bifd == null) {
                return false; // Missing BIFD for active item
            }

            // Check if BIFD has sensible values for returns
            if (bifd.getValueAtCostRate() != null
                    && bifd.getValueAtCostRate().compareTo(BigDecimal.ZERO) < 0 // Should be negative
                    && bifd.getQuantity() != null
                    && bifd.getQuantity().compareTo(BigDecimal.ZERO) < 0 // Should be negative
                    && bifd.getGrossTotal() != null
                    && bifd.getGrossTotal().compareTo(BigDecimal.ZERO) > 0) { // Should be positive
                hasValidBIFD = true;
            }
        }

        return hasValidBIFD;
    }

    public class EntityFieldError {

        private String entityName;
        private Set<String> missingFields = new HashSet<>();

        public EntityFieldError(String entityName) {
            this.entityName = entityName;
        }

        public void addMissingField(String fieldName) {
            missingFields.add(fieldName);
        }

        @Override
        public String toString() {
            return "Entity: " + entityName + ", Missing Fields: " + String.join(", ", missingFields);
        }

        public String getEntityName() {
            return entityName;
        }

        public void setEntityName(String entityName) {
            this.entityName = entityName;
        }

        public Set<String> getMissingFields() {
            return missingFields;
        }

        public void setMissingFields(Set<String> missingFields) {
            this.missingFields = missingFields;
        }

    }

    public void dischargeOldDuplicateEncounters() {
        if (!requireAdmin()) {
            return;
        }
        try {
            String t = patientEncounterFacade.getTableName();
            String pr = patientRoomFacade.getTableName();
            // Group by the actual room (roomFacilityCharge_id in patientroom), not by the
            // PatientRoom assignment ID. Multiple PatientRoom records can point to the same
            // physical room, so grouping by currentPatientRoom_id only catches duplicates
            // within the same assignment, not across different admissions to the same room.
            String sql = "UPDATE " + t + " pe "
                    + "JOIN " + pr + " prm ON pe.currentPatientRoom_id = prm.id "
                    + "JOIN ( "
                    + "  SELECT MAX(pe2.id) AS keep_id, prm2.roomFacilityCharge_id "
                    + "  FROM " + t + " pe2 "
                    + "  JOIN " + pr + " prm2 ON pe2.currentPatientRoom_id = prm2.id "
                    + "  WHERE pe2.discharged = 0 AND pe2.paymentFinalized = 0 AND pe2.currentPatientRoom_id IS NOT NULL "
                    + "  GROUP BY prm2.roomFacilityCharge_id "
                    + ") latest ON prm.roomFacilityCharge_id = latest.roomFacilityCharge_id "
                    + "SET pe.discharged = 1, pe.currentPatientRoom_id = NULL, prm.discharged = 1, prm.dischargedAt = NOW() "
                    + "WHERE pe.discharged = 0 AND pe.paymentFinalized = 0 "
                    + "AND pe.id != latest.keep_id "
                    + "AND pe.currentPatientRoom_id IS NOT NULL";
            patientEncounterFacade.executeNativeSql(sql);
            JsfUtil.addSuccessMessage("Done. Old duplicate undischarged encounters have been discharged, and their current rooms have been released.");
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error: " + getExceptionMessage(e));
        }
    }

    private int staleEncounterDays = 60;

    public void dischargeStaleEncounters() {
        if (!requireAdmin()) {
            return;
        }
        if (staleEncounterDays <= 0) {
            JsfUtil.addErrorMessage("Please enter a value greater than 0 days.");
            return;
        }
        try {
            String t = patientEncounterFacade.getTableName();
            String pr = patientRoomFacade.getTableName();
            String sql = "UPDATE " + t + " pe "
                    + "JOIN " + pr + " prm ON pe.currentPatientRoom_id = prm.id "
                    + "SET pe.discharged = 1, pe.currentPatientRoom_id = NULL, prm.discharged = 1, prm.dischargedAt = NOW() "
                    + "WHERE pe.discharged = 0 AND pe.paymentFinalized = 0 "
                    + "AND pe.currentPatientRoom_id IS NOT NULL "
                    + "AND pe.createdAt < DATE_SUB(NOW(), INTERVAL " + staleEncounterDays + " DAY)";
            patientEncounterFacade.executeNativeSql(sql);
            JsfUtil.addSuccessMessage("Done. Undischarged encounters older than " + staleEncounterDays + " days have been marked as discharged and their current rooms have been released.");
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error: " + getExceptionMessage(e));
        }
    }

    public int getStaleEncounterDays() {
        return staleEncounterDays;
    }

    public void setStaleEncounterDays(int staleEncounterDays) {
        this.staleEncounterDays = staleEncounterDays;
    }

    /**
     * One-time migration: creates INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY
     * bills for old admissions that were settled before per-company billing was
     * introduced. Skips any encounter that already has such a bill.
     * Closes #19571
     */
    public void migrateInwardCreditCompanyBills() {
        executionFeedback = "";
        StringBuilder result = new StringBuilder();
        int created = 0;
        int skipped = 0;

        try {
            // Find finalized credit admissions that have no per-company bill yet
            String jpql = "Select pe From PatientEncounter pe "
                    + " where pe.retired = false "
                    + " and pe.paymentFinalized = true "
                    + " and pe.paymentMethod = :pm "
                    + " and pe.creditCompany is not null "
                    + " and pe.finalBill is not null "
                    + " and pe.id not in ("
                    + "   Select b.patientEncounter.id From Bill b "
                    + "   where b.retired = false "
                    + "   and b.billTypeAtomic = :bta "
                    + " )";
            Map<String, Object> params = new HashMap<>();
            params.put("pm", PaymentMethod.Credit);
            params.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);

            List<PatientEncounter> encounters = patientEncounterFacade.findByJpql(jpql, params);
            result.append("Found ").append(encounters.size()).append(" encounter(s) to migrate.\n\n");

            for (PatientEncounter pe : encounters) {
                try {
                    if (pe.getCreditCompany() == null || pe.getFinalBill() == null) {
                        skipped++;
                        continue;
                    }

                    double netTotal = Math.abs(pe.getCreditUsedAmount());
                    if (netTotal < 0.01 && pe.getFinalBill().getNetTotal() != 0) {
                        netTotal = Math.abs(pe.getFinalBill().getNetTotal());
                    }
                    if (netTotal < 0.01) {
                        skipped++;
                        continue;
                    }

                    double paidAmount = Math.abs(pe.getCreditPaidAmount());

                    Bill ccBill = new BilledBill();
                    ccBill.setGrantTotal(netTotal);
                    ccBill.setTotal(netTotal);
                    ccBill.setNetTotal(netTotal);
                    ccBill.setPaidAmount(paidAmount);
                    ccBill.setInstitution(pe.getFinalBill().getInstitution());
                    ccBill.setCreditCompany(pe.getCreditCompany());
                    ccBill.setPaymentMethod(PaymentMethod.Credit);
                    ccBill.setBillType(BillType.InwardFinalBillCCPayment);
                    ccBill.setBillTypeAtomic(BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);

                    ccBill.setDeptId(billNumberGenerator.departmentBillNumberGenerator(
                            pe.getFinalBill().getDepartment(), BillType.InwardFinalBillCCPayment,
                            BillClassType.BilledBill, BillNumberSuffix.INWFINALCCPAY));
                    ccBill.setInsId(billNumberGenerator.institutionBillNumberGenerator(
                            pe.getFinalBill().getInstitution(), BillType.InwardFinalBillCCPayment,
                            BillClassType.BilledBill, BillNumberSuffix.INWFINALCCPAY));

                    Date billDate = pe.getDateOfDischarge() != null ? pe.getDateOfDischarge()
                            : (pe.getFinalBill() != null && pe.getFinalBill().getCreatedAt() != null
                                    ? pe.getFinalBill().getCreatedAt() : pe.getCreatedAt());
                    ccBill.setBillDate(billDate);
                    ccBill.setBillTime(billDate);
                    ccBill.setCreatedAt(new Date()); // audit timestamp — when the migration ran
                    ccBill.setCreater(sessionController.getLoggedUser());

                    ccBill.setPatientEncounter(pe);
                    ccBill.setPatient(pe.getPatient());
                    ccBill.setReferenceBill(pe.getFinalBill());

                    billFacade.create(ccBill);
                    created++;

                    if (created % 50 == 0) {
                        result.append("Created ").append(created).append(" bills so far...\n");
                    }
                } catch (Exception ex) {
                    result.append("Error for encounter ID ").append(pe.getId())
                            .append(": ").append(ex.getMessage()).append("\n");
                    skipped++;
                }
            }

            result.append("\n=== Migration Summary ===\n");
            result.append("Bills created: ").append(created).append("\n");
            result.append("Skipped: ").append(skipped).append("\n");
            executionFeedback = result.toString();
            JsfUtil.addSuccessMessage("Migration complete. Created: " + created + ", Skipped: " + skipped);

        } catch (Exception e) {
            executionFeedback = "Error: " + getExceptionMessage(e);
            JsfUtil.addErrorMessage(executionFeedback);
        }
    }

}
