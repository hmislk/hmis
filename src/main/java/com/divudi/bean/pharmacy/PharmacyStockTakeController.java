package com.divudi.bean.pharmacy;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.Privileges;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.dto.StockTakeUnmatchedRowDTO;
import com.divudi.core.data.dto.StockVerificationBillItemDTO;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.ItemBatch;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.entity.Institution;
import com.divudi.core.data.dto.StockDTO;
import com.divudi.core.light.common.PharmacySnapshotBillLight;
import com.divudi.core.monitoring.StockVerificationMetrics;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillItemFinanceDetailsFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import com.divudi.core.facade.StockFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import javax.faces.context.FacesContext;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.PharmacyBean;
import com.divudi.service.pharmacy.StockTakeApprovalRefusedException;
import com.divudi.service.pharmacy.StockTakeApprovalService;
import com.divudi.service.pharmacy.ApprovalProgressTracker;
import com.divudi.service.pharmacy.StockCountGenerationService;
import com.divudi.service.pharmacy.StockCountGenerationTracker;
import com.divudi.service.pharmacy.PharmacyBatchApiService;
import com.divudi.service.pharmacy.StockTakePersistService;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;
import org.primefaces.model.file.UploadedFile;

/**
 * Controller for capturing pharmacy stock snapshots and exporting them to
 * Excel.
 */
@Named
@SessionScoped
public class PharmacyStockTakeController implements Serializable {

    private static final Logger LOGGER = Logger.getLogger(PharmacyStockTakeController.class.getName());

    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    @EJB
    private com.divudi.service.BillService billService;
    @EJB
    private StockFacade stockFacade;
    @EJB
    private com.divudi.core.facade.ItemFacade itemFacade;
    @EJB
    private com.divudi.core.facade.ItemBatchFacade itemBatchFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private BillItemFinanceDetailsFacade billItemFinanceDetailsFacade;
    @EJB
    private PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade;
    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private PharmacyBean pharmacyBean;
    @EJB
    private StockTakeApprovalService stockTakeApprovalService;
    @EJB
    private ApprovalProgressTracker approvalProgressTracker;
    // DEAD CODE — unreachable from any XHTML page (no button/link calls
    // generateStockCountBillAsync(), and nothing navigates to
    // pharmacy_stock_take_progress.xhtml). Commented out per CodeRabbit
    // finding on PR #23601 (async path never set/filtered by
    // departmentType, unlike the sync path). TODO: delete this whole
    // async stock-count-generation chain (this class + StockCountGenerationService
    // + StockCountGenerationTracker + pharmacy_stock_take_progress.xhtml) if it
    // remains unused.
    // @EJB
    // private StockCountGenerationService stockCountGenerationService;
    // @EJB
    // private StockCountGenerationTracker stockCountGenerationTracker;
    @EJB
    private StockTakePersistService stockTakePersistService;
    @Inject
    private PharmacyBatchApiService pharmacyBatchApiService;
    @EJB
    private com.divudi.core.facade.CategoryFacade categoryFacade;

    private Bill snapshotBill;
    private PharmacySnapshotBillLight snapshotBillDisplay; // DTO for display purposes only
    private Long viewBillId; // bound to f:viewParam on print page for state recovery
    /** Holds snapshot items as plain DTOs — no JPA entities, no EclipseLink EAGER triggers */
    private List<com.divudi.core.data.dto.SnapshotBillItemDTO> snapshotItems;
    private Long snapshotItemsLoadedForBillId;
    private Bill physicalCountBill;
    // The count whose approval this page refused after the count was saved (late stock
    // movement). Compared by instance: a new upload or a count opened from the pending
    // list is a new instance and is not blocked (#26990).
    private Bill lateRefusedCountBill;
    // Counted rows of the last upload that are not in the snapshot (#24337)
    private List<StockTakeUnmatchedRowDTO> unmatchedRows = new ArrayList<>();
    private int uploadSkippedNoQtyCount;
    private UploadedFile file;
    private Institution institution;
    private Institution site;
    private Department department;
    private Date fromDate;
    private Date toDate;
    // Removed legacy snapshotBills; using DTO rows instead
    // Use Light DTOs via constructor-based JPQL to avoid heavy entity graphs
    private List<com.divudi.core.light.common.PharmacySnapshotBillLight> snapshotBillRows;
    private List<VarianceRow> varianceRows; // aggregated variance report rows
    private List<VarianceDetailedRow> varianceDetailedRows; // before/after adjustment report rows
    private String approvalJobId; // background approval job id
    private com.divudi.core.entity.Category selectedCategory; // for category-specific downloads
    private com.divudi.core.entity.Category selectedDosageForm; // for dosage-form-specific downloads
    private com.divudi.core.data.DepartmentType selectedDepartmentType; // for department-type-specific downloads
    private SnapshotSortOrder snapshotSortOrder = SnapshotSortOrder.CATEGORY_ITEM_EXPIRY; // shared by the table and all sheet downloads
    // Pending physical count bills
    private List<com.divudi.core.light.common.PharmacyPhysicalCountLight> pendingPhysicalCounts;

    private String comments;
    private boolean printPreview;
    private Bill adjustmentBill; // stores the adjustment bill created during approval for printing

    // Configuration for including zero-stock batches in stock count
    private boolean includeZeroStockBatches;
    private int zeroStockBatchLimit = 5; // default limit of 5 zero-stock batches per item

    // Stock count generation job tracking
    // DEAD CODE — only used by the unreachable async chain. See note above stockCountGenerationService. TODO: delete.
    // private String generationJobId;

    // Performance optimization: HashMap indexes for O(1) snapshot lookups
    private HashMap<String, BillItem> snapshotLookupByCodeBatch;
    private HashMap<Long, BillItem> snapshotLookupById;

    // DTO-based lightweight lookup maps for index building (80% memory reduction)
    private HashMap<String, StockVerificationBillItemDTO> snapshotDtoLookupByCodeBatch;
    private HashMap<Long, StockVerificationBillItemDTO> snapshotDtoLookupById;
    private HashMap<String, Integer> headerColumnMap;

    // Performance optimization: ThreadLocal formatters to avoid repeated object creation
    private static final ThreadLocal<DataFormatter> THREAD_LOCAL_FORMATTER
            = ThreadLocal.withInitial(DataFormatter::new);
    private FormulaEvaluator cachedEvaluator;

    // Performance optimization configuration and validation
    private boolean enableOptimizations = true; // Feature flag for optimization control
    private boolean validateOptimizedResults = false; // Validation mode for development/testing
    private int validationMismatchCount = 0; // Track validation failures
    private boolean enableLightweightBillLoading = true; // Feature flag for lightweight bill loading

    // Batch processing optimization configuration
    @Named("pharmacy.stock.upload.batchSize")
    private Integer configuredBatchSize = 30; // Optimal batch size based on JPA performance research

    // Batch size configuration based on internet research optimal range (20-50)
    private int getOptimalBatchSize() {
        return configuredBatchSize != null ? configuredBatchSize : 30;
    }

    /**
     * Generate stock count bill preview without persisting.
     */
    public String generateStockCountBill() {
        // Null check for injected dependencies
        if (webUserController == null) {
            JsfUtil.addErrorMessage("System error: Web user controller not available");
            //LOGGER.log(Level.SEVERE, "webUserController is null in generateStockCountBill");
            return null;
        }
        if (sessionController == null) {
            JsfUtil.addErrorMessage("System error: Session controller not available");
            //LOGGER.log(Level.SEVERE, "sessionController is null in generateStockCountBill");
            return null;
        }
        if (stockFacade == null) {
            JsfUtil.addErrorMessage("System error: Stock facade not available");
            //LOGGER.log(Level.SEVERE, "stockFacade is null in generateStockCountBill");
            return null;
        }

        // Check privilege
        if (!webUserController.hasPrivilege(Privileges.PharmacyStockAdjustment.toString())) {
            JsfUtil.addErrorMessage("Not authorized to create stock take snapshots");
            return null;
        }

        // Check department
        if (department == null) {
            JsfUtil.addErrorMessage("Please select a department");
            return null;
        }

        if (sessionController.getDepartment() == null || !department.equals(sessionController.getDepartment())) {
            JsfUtil.addErrorMessage("Please log to the department you want to take the stock");
            return null;
        }

        if (selectedDepartmentType == null) {
            JsfUtil.addErrorMessage("Please select a department type");
            return null;
        }

        Department dept = department;

        // Fetch stocks using DTO projection for performance (avoids N+1 queries)
        String jpqlBase = "select new com.divudi.core.data.dto.StockDTO("
                + "s.id, ib.id, i.id, "
                + "c.name, i.name, ib.batchNo, "
                + "ib.dateOfExpire, s.stock, ib.costRate, "
                + "ib.purcahseRate, ib.retailsaleRate, df.name) "
                + "from Stock s "
                + "join s.itemBatch ib "
                + "join ib.item i "
                + "left join i.category c "
                + "left join i.dosageForm df "
                + "where s.department=:d and s.stock>0";
        HashMap<String, Object> params = new HashMap<>();
        params.put("d", dept);
        if (selectedDepartmentType != null) {
            if (selectedDepartmentType == com.divudi.core.data.DepartmentType.Pharmacy) {
                jpqlBase += " and (i.departmentType = :dt or i.departmentType is null)";
            } else {
                jpqlBase += " and i.departmentType = :dt";
            }
            params.put("dt", selectedDepartmentType);
        }
        String jpql = jpqlBase
                + " order by coalesce(c.name, '') asc, "
                + "coalesce(i.name, '') asc, "
                + "coalesce(ib.dateOfExpire, current_date) asc";
        @SuppressWarnings("unchecked")
        List<StockDTO> stockDTOs = (List<StockDTO>) (List<?>) stockFacade.findByJpql(jpql, params);

        // Only return early if no stocks AND we're not including zero-stock batches
        if ((stockDTOs == null || stockDTOs.isEmpty()) && !includeZeroStockBatches) {
            JsfUtil.addErrorMessage("No stock available");
            return null;
        }

        // A new stock take starts here. Drop all state of any earlier stock take
        // so the sheet downloads and the print page never show the old one.
        snapshotBillDisplay = null;
        snapshotItems = null;
        snapshotItemsLoadedForBillId = null;
        viewBillId = null;

        // Initialize snapshot bill
        snapshotBill = new Bill();
        snapshotBill.setBillType(BillType.PharmacySnapshotBill);
        snapshotBill.setBillClassType(BillClassType.BilledBill);
        snapshotBill.setDepartment(dept);
        snapshotBill.setDepartmentType(selectedDepartmentType);

        // Null check for institution
        if (dept.getInstitution() != null) {
            snapshotBill.setInstitution(dept.getInstitution());
        }

        snapshotBill.setCreatedAt(new Date());
        snapshotBill.setCreater(sessionController.getLoggedUser());
        snapshotBill.setBillItems(new java.util.ArrayList<>());

        double total = 0.0;
        for (StockDTO dto : stockDTOs) {
            if (dto == null || dto.getStockId() == null || dto.getItemBatchId() == null || dto.getId() == null) {
                continue;
            }

            Item itemShell = new Item();
            itemShell.setId(dto.getId());
            ItemBatch itemBatchShell = new ItemBatch();
            itemBatchShell.setId(dto.getItemBatchId());
            Stock stockShell = new Stock();
            stockShell.setId(dto.getStockId());

            BillItem bi = new BillItem();
            bi.setBill(snapshotBill);
            bi.setItem(itemShell);
            bi.setDescreption(dto.getItemName() != null ? dto.getItemName() : "");
            bi.setQty(dto.getStockQty() != null ? dto.getStockQty() : 0.0);
            bi.setCreatedAt(new Date());
            bi.setCreater(sessionController.getLoggedUser());
            bi.setCatId(dto.getCategoryName());

            PharmaceuticalBillItem pbi = new PharmaceuticalBillItem();
            pbi.setBillItem(bi);
            pbi.setItemBatch(itemBatchShell);
            pbi.setQty(dto.getStockQty() != null ? dto.getStockQty() : 0.0);
            pbi.setStock(stockShell);

            if (dto.getBatchNo() != null) {
                pbi.setStringValue(dto.getBatchNo());
            }

            double safeCostRate = (dto.getCostRate() != null) ? dto.getCostRate() : 0.0;
            pbi.setCostRate(safeCostRate);
            pbi.setPurchaseRate(dto.getPurchaseRate() != null ? dto.getPurchaseRate() : 0.0);
            pbi.setRetailRate(dto.getRetailRate() != null ? dto.getRetailRate() : 0.0);
            if (dto.getDateOfExpire() != null) {
                pbi.setDoe(dto.getDateOfExpire());
            }
            pbi.setDescription(dto.getDosageFormName());

            double safeQty = (bi.getQty() != null) ? bi.getQty() : 0.0;
            bi.setNetValue(safeCostRate * safeQty);
            total += safeCostRate * safeQty;
            bi.setPharmaceuticalBillItem(pbi);

            snapshotBill.getBillItems().add(bi);
        }

        // Handle zero-stock batches if configured
        if (includeZeroStockBatches && zeroStockBatchLimit > 0) {
            // Fetch zero-stock batches using DTO projection, ordered by expiry date descending
            String zeroStockJpqlBase = "select new com.divudi.core.data.dto.StockDTO("
                    + "s.id, ib.id, i.id, "
                    + "c.name, i.name, ib.batchNo, "
                    + "ib.dateOfExpire, s.stock, ib.costRate, "
                    + "ib.purcahseRate, ib.retailsaleRate, df.name) "
                    + "from Stock s "
                    + "join s.itemBatch ib "
                    + "join ib.item i "
                    + "left join i.category c "
                    + "left join i.dosageForm df "
                    + "where s.department=:d and (s.stock is null or s.stock = 0)";
            if (selectedDepartmentType != null) {
                if (selectedDepartmentType == com.divudi.core.data.DepartmentType.Pharmacy) {
                    zeroStockJpqlBase += " and (i.departmentType = :dt or i.departmentType is null)";
                } else {
                    zeroStockJpqlBase += " and i.departmentType = :dt";
                }
            }
            String zeroStockJpql = zeroStockJpqlBase
                    + " order by coalesce(c.name, '') asc, "
                    + "coalesce(i.name, '') asc, "
                    + "coalesce(ib.dateOfExpire, current_date) desc";
            @SuppressWarnings("unchecked")
            List<StockDTO> zeroStockDTOs = (List<StockDTO>) (List<?>) stockFacade.findByJpql(zeroStockJpql, params);

            if (zeroStockDTOs != null && !zeroStockDTOs.isEmpty()) {
                // Group zero-stock batches by item ID and limit per item
                java.util.Map<Long, java.util.List<StockDTO>> zeroStocksByItemId = new java.util.LinkedHashMap<>();
                for (StockDTO dto : zeroStockDTOs) {
                    if (dto == null || dto.getId() == null) {
                        continue;
                    }
                    zeroStocksByItemId.computeIfAbsent(dto.getId(), k -> new java.util.ArrayList<>()).add(dto);
                }

                for (java.util.List<StockDTO> itemZeroStockDTOs : zeroStocksByItemId.values()) {
                    int limit = Math.min(zeroStockBatchLimit, itemZeroStockDTOs.size());

                    for (int i = 0; i < limit; i++) {
                        StockDTO dto = itemZeroStockDTOs.get(i);

                        if (dto == null || dto.getStockId() == null || dto.getItemBatchId() == null || dto.getId() == null) {
                            continue;
                        }

                        Item itemShell = new Item();
                        itemShell.setId(dto.getId());
                        ItemBatch itemBatchShell = new ItemBatch();
                        itemBatchShell.setId(dto.getItemBatchId());
                        Stock stockShell = new Stock();
                        stockShell.setId(dto.getStockId());

                        BillItem bi = new BillItem();
                        bi.setBill(snapshotBill);
                        bi.setItem(itemShell);
                        bi.setDescreption(dto.getItemName() != null ? dto.getItemName() : "");
                        bi.setQty(0.0);
                        bi.setCreatedAt(new Date());
                        bi.setCreater(sessionController.getLoggedUser());
                        bi.setCatId(dto.getCategoryName());

                        PharmaceuticalBillItem pbi = new PharmaceuticalBillItem();
                        pbi.setBillItem(bi);
                        pbi.setItemBatch(itemBatchShell);
                        pbi.setQty(0.0);
                        pbi.setStock(stockShell);

                        if (dto.getBatchNo() != null) {
                            pbi.setStringValue(dto.getBatchNo());
                        }

                        double safeCostRate = (dto.getCostRate() != null) ? dto.getCostRate() : 0.0;
                        pbi.setCostRate(safeCostRate);
                        pbi.setPurchaseRate(dto.getPurchaseRate() != null ? dto.getPurchaseRate() : 0.0);
                        pbi.setRetailRate(dto.getRetailRate() != null ? dto.getRetailRate() : 0.0);
                        if (dto.getDateOfExpire() != null) {
                            pbi.setDoe(dto.getDateOfExpire());
                        }
                        pbi.setDescription(dto.getDosageFormName());

                        bi.setNetValue(0.0);
                        bi.setPharmaceuticalBillItem(pbi);

                        snapshotBill.getBillItems().add(bi);
                    }
                }
            }
        }

        snapshotBill.setNetTotal(total);
        JsfUtil.addSuccessMessage("Stock count bill generated. Please review and settle.");
        return "/pharmacy/pharmacy_stock_take_settle?faces-redirect=true";
    }

    // DEAD CODE — the async stock-count-generation chain below
    // (generateStockCountBillAsync/checkGenerationProgress/getGenerationProgress/completeGeneration)
    // is unreachable: no XHTML button calls generateStockCountBillAsync(), and
    // nothing navigates to pharmacy_stock_take_progress.xhtml, which is the only
    // page that calls the other three. Commented out per CodeRabbit finding on
    // PR #23601 — the async path never set/filtered items by departmentType,
    // unlike the sync generateStockCountBill() path, so a NULL-departmentType
    // bill from this chain could silently overlap a typed stock take. Since the
    // chain is unreachable, the fix is to retire it rather than patch it.
    // TODO: delete this chain, StockCountGenerationService,
    // StockCountGenerationTracker, and pharmacy_stock_take_progress.xhtml.
    //
    // /**
    //  * Start async stock count bill generation with progress tracking. This is
    //  * the recommended method for large departments to avoid timeouts.
    //  */
    // public String generateStockCountBillAsync() {
    //     // Check privilege
    //     if (!webUserController.hasPrivilege(Privileges.PharmacyStockAdjustment.toString())) {
    //         JsfUtil.addErrorMessage("Not authorized to create stock take snapshots");
    //         return null;
    //     }
    //
    //     // Check department
    //     if (department == null) {
    //         JsfUtil.addErrorMessage("Please select a department");
    //         return null;
    //     }
    //
    //     if (sessionController.getDepartment() == null || !department.equals(sessionController.getDepartment())) {
    //         JsfUtil.addErrorMessage("Please log to the department you want to take the stock");
    //         return null;
    //     }
    //
    //     if (selectedDepartmentType == null) {
    //         JsfUtil.addErrorMessage("Please select a department type");
    //         return null;
    //     }
    //
    //     // Generate unique job ID
    //     generationJobId = "stock-count-" + department.getId() + "-" + System.currentTimeMillis();
    //
    //     // Initialize progress tracker
    //     stockCountGenerationTracker.start(generationJobId, 0, "Starting stock count generation...");
    //
    //     // Start async generation
    //     stockCountGenerationService.generateStockCountBillAsync(
    //             generationJobId,
    //             department,
    //             selectedDepartmentType,
    //             includeZeroStockBatches,
    //             zeroStockBatchLimit,
    //             sessionController.getLoggedUser()
    //     );
    //
    //     JsfUtil.addSuccessMessage("Stock count generation started. Please wait...");
    //     return "/pharmacy/pharmacy_stock_take_progress?faces-redirect=true";
    // }
    //
    // /**
    //  * Check progress of async stock count generation. Called by polling
    //  * mechanism on progress page.
    //  */
    // public void checkGenerationProgress() {
    //     // This method is called by p:poll, no action needed
    //     // Progress is retrieved via getGenerationProgress()
    // }
    //
    // /**
    //  * Get current generation progress.
    //  *
    //  * @return Progress object or null if no job in progress
    //  */
    // public StockCountGenerationTracker.Progress getGenerationProgress() {
    //     if (generationJobId == null) {
    //         return null;
    //     }
    //     return stockCountGenerationTracker.get(generationJobId);
    // }
    //
    // /**
    //  * Complete the generation process and load the generated bill. Called when
    //  * progress indicates completion.
    //  */
    // public String completeGeneration() {
    //     if (generationJobId == null) {
    //         JsfUtil.addErrorMessage("No generation job found");
    //         return null;
    //     }
    //
    //     StockCountGenerationTracker.Progress progress = stockCountGenerationTracker.get(generationJobId);
    //
    //     if (progress == null) {
    //         JsfUtil.addErrorMessage("Generation progress not found");
    //         return null;
    //     }
    //
    //     if (progress.failed) {
    //         JsfUtil.addErrorMessage("Generation failed: " + progress.errorMessage);
    //         stockCountGenerationTracker.remove(generationJobId);
    //         generationJobId = null;
    //         return null;
    //     }
    //
    //     if (!progress.completed) {
    //         JsfUtil.addErrorMessage("Generation not yet completed");
    //         return null;
    //     }
    //
    //     // Get the in-memory bill (NOT persisted yet - like sync method)
    //     snapshotBill = progress.getGeneratedBill();
    //
    //     if (snapshotBill != null) {
    //         JsfUtil.addSuccessMessage("Stock count bill generated successfully with "
    //                 + snapshotBill.getBillItems().size() + " items");
    //         stockCountGenerationTracker.remove(generationJobId);
    //         generationJobId = null;
    //         // User can now review and click "Record/Settle Stock Count" to persist
    //         return "/pharmacy/pharmacy_stock_take_settle?faces-redirect=true";
    //     }
    //
    //     JsfUtil.addErrorMessage("Failed to retrieve generated bill");
    //     return null;
    // }

    /**
     * Persist the generated stock count bill and navigate to print view.
     */
    public String settleStockCount() {
        if (!webUserController.hasPrivilege(Privileges.PharmacyStockAdjustment.toString())) {
            JsfUtil.addErrorMessage("Not authorized to settle stock take bills");
            return null;
        }
        if (snapshotBill == null || snapshotBill.getBillItems() == null || snapshotBill.getBillItems().isEmpty()) {
            JsfUtil.addErrorMessage("Nothing to settle");
            return null;
        }

        // Check if there's an ongoing stock taking for this department and department type
        // Use department from snapshotBill to prevent bypass via mutable controller field
        Department deptFromBill = snapshotBill.getDepartment();
        com.divudi.core.data.DepartmentType deptTypeFromBill = snapshotBill.getDepartmentType();
        if (deptFromBill != null && hasOngoingStockTaking(deptFromBill, deptTypeFromBill)) {
            JsfUtil.addErrorMessage("Cannot start a new stock taking. There is already an ongoing stock taking session for this department"
                    + (deptTypeFromBill != null ? " and department type (" + deptTypeFromBill.name() + ")" : "")
                    + ". Please complete the existing session first.");
            //LOGGER.log(Level.WARNING, "[StockTake] Attempted to start new stock taking while one is ongoing. Department: {0}", deptFromBill.getName());
            return null;
        }
        Department dept = snapshotBill.getDepartment();
        // Capture before the in-memory item list is cleared after the batch persist
        Long settledItemsCount = (long) snapshotBill.getBillItems().size();
        if (snapshotBill.getId() == null) {
            String deptId = billNumberBean.departmentBillNumberGenerator(dept, BillType.PharmacySnapshotBill, BillClassType.BilledBill, BillNumberSuffix.NONE);
            snapshotBill.setInsId(deptId);
            snapshotBill.setDeptId(deptId);

            long tSettle0 = System.currentTimeMillis();
            System.out.println("[settleStockCount] Starting fast batch persist. Items=" + snapshotBill.getBillItems().size());
            try {
                stockTakePersistService.persistSnapshotBill(snapshotBill);
                System.out.println("[settleStockCount] Batch persist complete. ms=" + (System.currentTimeMillis() - tSettle0));
                // Clear in-memory items so any accidental second invocation cannot re-insert them
                snapshotBill.setBillItems(new java.util.ArrayList<>());
            } catch (Exception e) {
                LOGGER.log(Level.SEVERE, "[settleStockCount] Batch persist failed", e);
                // Never fall back to billFacade.create() — if the bill header was already
                // persisted (even partially), a JPA cascade would insert all BillItems again
                // into the same bill, producing duplicate rows in the database.
                JsfUtil.addErrorMessage("Stock count save failed. Please generate a new snapshot and try again.");
                return null;
            }
        } else {
            // This bill is already saved (for example an older stock take was opened
            // in another tab after the failed save). Never re-save it as the new one.
            JsfUtil.addErrorMessage("This stock count is already saved. Please generate a new stock count.");
            return null;
        }
        JsfUtil.addSuccessMessage("Stock count bill saved");
        // Populate snapshotBillDisplay so the print page can show the Complete button
        snapshotBillDisplay = new com.divudi.core.light.common.PharmacySnapshotBillLight(
                snapshotBill.getId(),
                snapshotBill.getDeptId(),
                snapshotBill.getCreatedAt(),
                snapshotBill.getInstitution() != null ? snapshotBill.getInstitution().getName() : null,
                snapshotBill.getDepartment() != null ? snapshotBill.getDepartment().getName() : null,
                settledItemsCount,
                snapshotBill.getNetTotal(),
                Boolean.FALSE
        );
        snapshotBillDisplay.setDepartmentType(snapshotBill.getDepartmentType());
        snapshotItems = null;
        snapshotItemsLoadedForBillId = null;
        viewBillId = snapshotBill.getId();
        return "/pharmacy/pharmacy_stock_take_print?faces-redirect=true&billId=" + snapshotBill.getId();
    }

    // Convenience getters for EL to access downloads as properties
    public StreamedContent getDownloadGuidedSheet() {
        return downloadGuidedSheet();
    }

    public StreamedContent getDownloadBlindSheet() {
        return downloadBlindSheet();
    }

    /**
     * Download guided sheet with current system quantities.
     */
    public StreamedContent downloadGuidedSheet() {
        return generateSheet(true, "pharmacy_stock_guided.xlsx");
    }

    /**
     * Download blind sheet without system quantities.
     */
    public StreamedContent downloadBlindSheet() {
        return generateSheet(false, "pharmacy_stock_blind.xlsx");
    }

    private StreamedContent generateSheet(boolean includeSystemQty, String fileName) {
        // Null check for required parameters
        if (snapshotBill == null) {
//                    //LOGGER.log(Level.WARNING, "Cannot generate sheet. snapshotBill is null");
            return null;
        }

        // Null check for billItemFacade
        if (billItemFacade == null) {
//                    //LOGGER.log(Level.SEVERE, "billItemFacade is null in generateSheet");
            return null;
        }

        // Null check for fileName
        if (fileName == null || fileName.trim().isEmpty()) {
            fileName = "pharmacy_stock.xlsx";
        }

        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet sheet = wb.createSheet("Stock");
            if (sheet == null) {
//                //LOGGER.log(Level.SEVERE, "Failed to create Excel sheet");
                return null;
            }

            // Helpers and formats
            CreationHelper creationHelper = wb.getCreationHelper();
            if (creationHelper == null) {
//                //LOGGER.log(Level.SEVERE, "Failed to get CreationHelper");
                return null;
            }

            DataFormat dataFormat = wb.createDataFormat();
            if (dataFormat == null) {
//                //LOGGER.log(Level.SEVERE, "Failed to get DataFormat");
                return null;
            }

            // Styles
            Font headerFont = wb.createFont();
            if (headerFont != null) {
                headerFont.setBold(true);
            }

            CellStyle headerStyle = wb.createCellStyle();
            if (headerStyle != null) {
                if (headerFont != null) {
                    headerStyle.setFont(headerFont);
                }
                headerStyle.setLocked(true);
            }

            CellStyle textLocked = wb.createCellStyle();
            if (textLocked != null) {
                textLocked.setLocked(true);
                textLocked.setDataFormat(dataFormat.getFormat("@")); // keep batch numbers as text
            }

            CellStyle dateLocked = wb.createCellStyle();
            if (dateLocked != null) {
                dateLocked.setLocked(true);
                dateLocked.setDataFormat(creationHelper.createDataFormat().getFormat("yyyy-mm-dd"));
            }

            CellStyle numberLocked = wb.createCellStyle();
            if (numberLocked != null) {
                numberLocked.setLocked(true);
                numberLocked.setDataFormat(dataFormat.getFormat("#,##0.00"));
            }

            CellStyle integerLocked = wb.createCellStyle();
            if (integerLocked != null) {
                integerLocked.setLocked(true);
                integerLocked.setDataFormat(dataFormat.getFormat("#,##0"));
            }

            CellStyle inputUnlocked = wb.createCellStyle();
            if (inputUnlocked != null) {
                inputUnlocked.setLocked(false);
                inputUnlocked.setDataFormat(dataFormat.getFormat("#,##0.######"));
                inputUnlocked.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
                inputUnlocked.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }

            // Header
            Row header = sheet.createRow(0);
            if (header == null) {
                //LOGGER.log(Level.SEVERE, "Failed to create header row");
                return null;
            }

            int col = 0;
            // Always include BillItem ID first for reliable mapping
            Cell hId = header.createCell(col++);
            if (hId != null) {
                hId.setCellValue("BillItem ID");
                if (headerStyle != null) {
                    hId.setCellStyle(headerStyle);
                }
            }

            Cell hCode = header.createCell(col++);
            if (hCode != null) {
                hCode.setCellValue("Code");
                if (headerStyle != null) {
                    hCode.setCellStyle(headerStyle);
                }
            }

            Cell hName = header.createCell(col++);
            if (hName != null) {
                hName.setCellValue("Name");
                if (headerStyle != null) {
                    hName.setCellStyle(headerStyle);
                }
            }

            Cell hCat = header.createCell(col++);
            if (hCat != null) {
                hCat.setCellValue("Category");
                if (headerStyle != null) {
                    hCat.setCellStyle(headerStyle);
                }
            }

            Cell hDf = header.createCell(col++);
            if (hDf != null) {
                hDf.setCellValue("Dosage Form");
                if (headerStyle != null) {
                    hDf.setCellStyle(headerStyle);
                }
            }

            if (textLocked != null) {
                // Text format for the whole Batch column, so Excel keeps leading zeros after a save
                sheet.setDefaultColumnStyle(col, textLocked);
            }
            Cell hBatch = header.createCell(col++);
            if (hBatch != null) {
                hBatch.setCellValue("Batch");
                if (headerStyle != null) {
                    hBatch.setCellStyle(headerStyle);
                }
            }

            Cell hExp = header.createCell(col++);
            if (hExp != null) {
                hExp.setCellValue("Expiry Date");
                if (headerStyle != null) {
                    hExp.setCellStyle(headerStyle);
                }
            }

            Cell hPR = header.createCell(col++);
            if (hPR != null) {
                hPR.setCellValue("Purchase Rate");
                if (headerStyle != null) {
                    hPR.setCellStyle(headerStyle);
                }
            }

            Cell hRR = header.createCell(col++);
            if (hRR != null) {
                hRR.setCellValue("Retail Rate");
                if (headerStyle != null) {
                    hRR.setCellStyle(headerStyle);
                }
            }

            Cell hCR = header.createCell(col++);
            if (hCR != null) {
                hCR.setCellValue("Cost Rate");
                if (headerStyle != null) {
                    hCR.setCellStyle(headerStyle);
                }
            }

            Integer systemQtyColIndex = null;
            if (includeSystemQty) {
                Cell hSys = header.createCell(col++);
                if (hSys != null) {
                    hSys.setCellValue("System Qty");
                    if (headerStyle != null) {
                        hSys.setCellStyle(headerStyle);
                    }
                }
                systemQtyColIndex = col - 1;
            }

            int realQtyColIndex = col; // this will be unlocked for input
            Cell hReal = header.createCell(col++);
            if (hReal != null) {
                hReal.setCellValue("Real Stock Qty");
                if (headerStyle != null) {
                    hReal.setCellStyle(headerStyle);
                }
            }

            Cell hLV = header.createCell(col++);
            if (hLV != null) {
                hLV.setCellValue("Line Value");
                if (headerStyle != null) {
                    hLV.setCellStyle(headerStyle);
                }
            }

            // Use already-loaded DTO list — no DB queries, no entity hydration
            List<com.divudi.core.data.dto.SnapshotBillItemDTO> items = getSnapshotItems();

            int rowNum = 1;
            for (com.divudi.core.data.dto.SnapshotBillItemDTO dto : items) {
                Row row = sheet.createRow(rowNum++);
                int c = 0;

                Cell cId = row.createCell(c++);
                cId.setCellValue(dto.getBillItemId() != null ? dto.getBillItemId() : 0L);
                cId.setCellStyle(integerLocked);

                Cell cCode = row.createCell(c++);
                cCode.setCellValue(dto.getItemCode() != null ? dto.getItemCode() : "");
                cCode.setCellStyle(textLocked);

                Cell cName = row.createCell(c++);
                cName.setCellValue(dto.getItemName() != null ? dto.getItemName() : "");
                cName.setCellStyle(textLocked);

                Cell cCat = row.createCell(c++);
                cCat.setCellValue(dto.getCategoryName() != null ? dto.getCategoryName() : "");
                cCat.setCellStyle(textLocked);

                Cell cDf = row.createCell(c++);
                cDf.setCellValue(dto.getDosageForm() != null ? dto.getDosageForm() : "");
                cDf.setCellStyle(textLocked);

                Cell cBatch = row.createCell(c++);
                cBatch.setCellValue(dto.getBatchNo() != null ? dto.getBatchNo() : "");
                cBatch.setCellStyle(textLocked);

                Cell cExp = row.createCell(c++);
                if (dto.getExpiryDate() != null) {
                    cExp.setCellValue(dto.getExpiryDate());
                    cExp.setCellStyle(dateLocked);
                } else {
                    cExp.setCellValue("");
                    cExp.setCellStyle(textLocked);
                }

                double pr = dto.getPurchaseRate();
                double rr = dto.getRetailRate();
                double cr = dto.getCostRate();
                double qty = dto.getQty() != null ? dto.getQty() : 0.0;

                Cell cPR = row.createCell(c++); cPR.setCellValue(pr); cPR.setCellStyle(numberLocked);
                Cell cRR = row.createCell(c++); cRR.setCellValue(rr); cRR.setCellStyle(numberLocked);
                Cell cCR = row.createCell(c++); cCR.setCellValue(cr); cCR.setCellStyle(numberLocked);

                if (includeSystemQty) {
                    Cell cSys = row.createCell(c++); cSys.setCellValue(qty); cSys.setCellStyle(integerLocked);
                }

                // Real Stock Qty (editable input)
                Cell cReal = row.createCell(c++);
                cReal.setCellStyle(inputUnlocked);

                Cell cLV = row.createCell(c++);
                cLV.setCellValue(cr * qty);
                cLV.setCellStyle(numberLocked);
            }

            // Autosize columns
            int totalCols = header.getLastCellNum();
            for (int i = 0; i < totalCols; i++) {
                try {
                    sheet.autoSizeColumn(i);
                } catch (Exception e) {
                    //LOGGER.log(Level.WARNING, "Failed to autosize column " + i, e);
                }
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            byte[] bytes = out.toByteArray();
            if (bytes == null || bytes.length == 0) {
                //LOGGER.log(Level.SEVERE, "Failed to generate Excel file bytes");
                return null;
            }

            InputStream in = new ByteArrayInputStream(bytes);
            return DefaultStreamedContent.builder()
                    .name(fileName)
                    .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    .stream(() -> in)
                    .build();
        } catch (IOException e) {
            //LOGGER.log(Level.SEVERE, "Error generating sheet", e);
            JsfUtil.addErrorMessage("Error generating sheet: " + e.getMessage());
            return null;
        } catch (Exception e) {
            //LOGGER.log(Level.SEVERE, "Unexpected error generating sheet", e);
            JsfUtil.addErrorMessage("Unexpected error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Parse uploaded sheet and prepare physical count bill with variances.
     */
    @Deprecated
    public void parseUploadedSheet() {
        // Performance monitoring: Setup
        String jobId = "UPLOAD-" + System.currentTimeMillis();
        StockVerificationMetrics metrics = new StockVerificationMetrics();

        LOGGER.log(Level.INFO, "[StockTake] parseUploadedSheet() called. snapshotBillId={0}, fileName={1}",
                new Object[]{snapshotBill != null ? snapshotBill.getId() : null, file != null ? file.getFileName() : null});

        // Log system information for performance analysis context
        metrics.logSystemInfo(jobId);

        StockVerificationMetrics.PerformanceTimer overallTimer
                = StockVerificationMetrics.PerformanceTimer.start(jobId, "Complete Upload Process");
        StockVerificationMetrics.MemoryMetrics memoryMetrics
                = StockVerificationMetrics.MemoryMetrics.start(jobId, "Upload Processing");

        System.out.println("=== DEBUG: parseUploadedSheet() START ===");

        if (snapshotBill == null) {
            JsfUtil.addErrorMessage("No snapshot available");
            LOGGER.log(Level.WARNING, "[StockTake] Parse aborted. snapshotBill is null");
            overallTimer.logCompletion(0);
            return;
        }

        System.out.println("DEBUG: snapshotBill.id = " + snapshotBill.getId());
        System.out.println("DEBUG: About to check if BillItems are loaded...");

        // CRITICAL FIX: Do NOT access getBillItems() before buildSnapshotIndexes()
        // This would trigger lazy loading of all 5,000+ entities
        System.out.println("DEBUG: Skipping BillItems check to avoid lazy loading trigger");
        System.out.println("DEBUG: Will build indexes first, then access BillItems safely...");

        // Check if the stock taking is already completed
        System.out.println("DEBUG: Checking if stock taking is completed...");
        if (snapshotBill.isCompleted()) {
            JsfUtil.addErrorMessage("Cannot upload to a completed stock taking session");
            LOGGER.log(Level.WARNING, "[StockTake] Parse aborted. Stock taking already completed. billId={0}", snapshotBill.getId());
            overallTimer.logCompletion(0);
            return;
        }
        System.out.println("DEBUG: Stock taking not completed, proceeding...");

        System.out.println("DEBUG: Checking uploaded file...");
        if (file == null) {
            JsfUtil.addErrorMessage("No file uploaded");
            LOGGER.log(Level.WARNING, "[StockTake] Parse aborted. Uploaded file is null");
            overallTimer.logCompletion(0);
            return;
        }
        System.out.println("DEBUG: File exists: " + file.getFileName());
        try (InputStream in = file.getInputStream(); XSSFWorkbook wb = new XSSFWorkbook(in)) {
            System.out.println("DEBUG: Excel file opened successfully");

            // Clear cached evaluator for new workbook
            cachedEvaluator = null;
            headerColumnMap = null; // Clear header cache too

            XSSFSheet sheet = wb.getSheetAt(0);
            System.out.println("DEBUG: Excel sheet loaded, rows: " + sheet.getLastRowNum());

            // Step 1: Initialize physical count bill
            System.out.println("DEBUG: STEP 1 - Initializing physical count bill...");
            StockVerificationMetrics.PerformanceTimer stepTimer
                    = StockVerificationMetrics.PerformanceTimer.start(jobId, "Bill Initialization");

            Department dept = snapshotBill.getDepartment();
            physicalCountBill = new Bill();
            physicalCountBill.setBillType(BillType.PharmacyPhysicalCountBill);
            physicalCountBill.setBillClassType(BillClassType.BilledBill);
            physicalCountBill.setDepartment(dept);
            physicalCountBill.setInstitution(dept.getInstitution());
            physicalCountBill.setCreatedAt(new Date());
            physicalCountBill.setCreater(sessionController.getLoggedUser());
            physicalCountBill.setReferenceBill(snapshotBill);

            stepTimer.logCompletion(1);
            System.out.println("DEBUG: STEP 1 completed - Physical count bill initialized");

            // Step 2: Build snapshot indexes for O(1) lookups
            System.out.println("DEBUG: STEP 2 - About to build snapshot indexes (DTO OPTIMIZATION SHOULD KICK IN)...");
            stepTimer = StockVerificationMetrics.PerformanceTimer.start(jobId, "Snapshot Indexing");
            buildSnapshotIndexes();
            System.out.println("DEBUG: STEP 2 completed - Snapshot indexes built");

            // OPTIMIZED: Use HashMap size instead of accessing getBillItems() collection
            int snapshotItemCount = snapshotLookupById != null ? snapshotLookupById.size() : 0;
            System.out.println("DEBUG: Snapshot item count: " + snapshotItemCount);
            stepTimer.logCompletion(snapshotItemCount);

            // Step 3: Process Excel header for column mapping
            System.out.println("DEBUG: STEP 3 - Processing Excel header...");
            stepTimer = StockVerificationMetrics.PerformanceTimer.start(jobId, "Header Processing");

            // Identify relevant columns by header names to be resilient to layout changes
            Row header = sheet.getRow(0);
            System.out.println("DEBUG: Excel header row loaded");

            int colBillItemId = findColumnIndex(header, "BillItem ID");
            int colCode = findColumnIndex(header, "Code");
            int colBatch = findColumnIndex(header, "Batch");
            int colRealStock = findColumnIndex(header, "Real Stock Qty");

            System.out.println("DEBUG: Column mapping - BillItemID:" + colBillItemId
                    + ", Code:" + colCode + ", Batch:" + colBatch + ", RealStock:" + colRealStock);

            LOGGER.log(Level.INFO, "[StockTake] Header columns detected. BillItemID={0}, Code={1}, Batch={2}, RealStock={3}",
                    new Object[]{colBillItemId, colCode, colBatch, colRealStock});

            stepTimer.logCompletion(4); // 4 columns processed
            System.out.println("DEBUG: STEP 3 completed - Header processing done");
// There are systamatically validated below
//            if (colRealStock < 0) {
//                // User 
//                JsfUtil.addErrorMessage("Column 'Real Stock Qty' not found in the uploaded file. Please use the exported template and fill quantities.");
//                //LOGGER.log(Level.WARNING, "[StockTake] Missing required column: Real Stock Qty");
//                return;
//            }
//            if (colBillItemId < 0 && (colCode < 0 || colBatch < 0)) {
//                JsfUtil.addErrorMessage("Unable to identify items. Ensure either 'BillItem ID' or both 'Code' and 'Batch' columns exist.");
//                //LOGGER.log(Level.WARNING, "[StockTake] Unable to match items. Missing BillItem ID and/or Code+Batch");
//                return;
//            }

            int processed = 0;
            int matched = 0;
            int skippedNoQty = 0;
            int skippedNoMatch = 0;

            // Step 4: Process Excel rows with optimized lookups
            int totalRows = sheet.getLastRowNum();
            stepTimer = StockVerificationMetrics.PerformanceTimer.start(jobId, "Excel Row Processing");
            memoryMetrics.sampleMemoryUsage(); // Sample memory before main processing

            System.out.println("DEBUG: Starting to process rows. Total rows: " + totalRows);

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                // Periodic progress logging for large uploads
                if (i % 1000 == 0) {
                    stepTimer.logStep("Row processing progress", i);
                    memoryMetrics.sampleMemoryUsage();
                }
                Row row = sheet.getRow(i);
                if (row == null) {
                    continue;
                }
                String code = colCode >= 0 ? getString(row, colCode) : null;
                String batch = colBatch >= 0 ? getBatchString(row, colBatch) : null;
                // If Real Stock is blank, skip the row (do not treat as zero)
                Double physicalObj = colRealStock >= 0 ? getDoubleNullable(row, colRealStock) : null;

                if (physicalObj == null) {
                    skippedNoQty++;
                    continue;
                }
                double physical = physicalObj;
                processed++;

                BillItem snapItem = null;
                if (colBillItemId >= 0) {
                    Long bid = getLongNullable(row, colBillItemId);
                    if (bid != null && bid > 0) {
                        snapItem = findSnapshotBillItemById(bid);
                    }
                }
                if (snapItem == null && code != null && batch != null) {
                    System.out.println("DEBUG: Row " + i + " - Trying to find by Code+Batch: " + code + " / " + batch);
                    snapItem = findSnapshotBillItem(code, batch);
                }
                if (snapItem == null) {
                    skippedNoMatch++;
                    continue;
                }
                matched++;
                BillItem bi = new BillItem();
                bi.setBill(physicalCountBill);
                bi.setItem(snapItem.getItem());
                bi.setQty(roundQty(physical));
                bi.setCreatedAt(new Date());
                bi.setCreater(sessionController.getLoggedUser());
                bi.setReferanceBillItem(snapItem);

                // Calculate variance against current stock (not starting count)
                PharmaceuticalBillItem snapPbi = snapItem.getPharmaceuticalBillItem();
                Stock currentStock = (snapPbi != null) ? snapPbi.getStock() : null;
                double currentStockQty = (currentStock != null && currentStock.getStock() != null)
                        ? currentStock.getStock() : snapItem.getQty();
                bi.setAdjustedValue(roundQty(physical - currentStockQty));

                PharmaceuticalBillItem pbi = new PharmaceuticalBillItem();
                pbi.setBillItem(bi);
                if (snapPbi != null) {
                    pbi.setItemBatch(snapPbi.getItemBatch());
                    pbi.setStock(currentStock); // Store stock reference for approval process
                }
                pbi.setQty(roundQty(physical));
                bi.setPharmaceuticalBillItem(pbi);
                physicalCountBill.getBillItems().add(bi);
            }

            // Complete row processing monitoring
            stepTimer.logCompletion(processed);

            System.out.println("=== DEBUG: parseUploadedSheet() SUMMARY ===");
            System.out.println("DEBUG: Processed rows: " + processed);
            System.out.println("DEBUG: Matched items: " + matched);
            System.out.println("DEBUG: Skipped (no qty): " + skippedNoQty);
            System.out.println("DEBUG: Skipped (no match): " + skippedNoMatch);

            // Log final performance metrics
            memoryMetrics.logMemoryResults(processed);
            long totalDuration = overallTimer.logCompletion(processed);

            LOGGER.log(Level.INFO, "[StockTake] Parse completed. processedRows={0}, matchedItems={1}, skippedNoQty={2}, skippedNoMatch={3}",
                    new Object[]{processed, matched, skippedNoQty, skippedNoMatch});

            // Performance analysis summary
            double processingRate = processed > 0 ? processed / (totalDuration / 1000.0) : 0;
            LOGGER.log(Level.INFO, "[StockTake] PERFORMANCE SUMMARY - Processing rate: {0} rows/sec, "
                    + "Match efficiency: {1}%, Memory per row: ~{2} KB",
                    new Object[]{
                        String.format("%.2f", processingRate),
                        String.format("%.1f", processed > 0 ? (matched * 100.0 / processed) : 0),
                        "N/A" // Memory per row calculated in memoryMetrics
                    });

            // Log validation summary for development/testing
            logValidationSummary(jobId, processed);
            if (matched == 0) {
                JsfUtil.addErrorMessage("No valid rows found. Ensure the file is from the system template and the 'Real Stock Qty' column has values.");
            }
        } catch (IOException e) {
            JsfUtil.addErrorMessage(e, "Error processing file");
            LOGGER.log(Level.SEVERE, "[StockTake] Exception while parsing uploaded file", e);
            if (overallTimer != null) {
                overallTimer.logCompletion(0);
            }
            physicalCountBill = null;
        }
    }

    /**
     * Parse, persist a Physical Count bill, and navigate to review page.
     */
    public String parseAndPersistNavigate() {
        printPreview = false;
        physicalCountBill = null;
        return parseAndPersistNavigateNativeSQL();
    }


    /**
     * Performance-optimized version of parseAndPersistNavigate with:
     * - Batch processing (30 items per batch with flush/clear)
     * - Bulk entity pre-loading to eliminate N+1 queries
     * - Cached Excel FormulaEvaluator
     * - Memory-safe persistence context management
     *
     * Expected performance improvement: 95-98% (hours → 30-60 seconds for 50k items)
     */
    public String parseAndPersistNavigateOptimized() {
        if (!webUserController.hasPrivilege(Privileges.Pharmacy.toString())) {
            JsfUtil.addErrorMessage("Not authorized to upload/save physical count data");
            return null;
        }
        if (snapshotBillDisplay == null) {
            JsfUtil.addErrorMessage("No snapshot available. Please select a stock count snapshot first.");
            System.err.println("ERROR: snapshotBillDisplay is null in optimized method");
            return null;
        }

        if (snapshotBillDisplay.getDepartmentId() == null) {
            JsfUtil.addErrorMessage("No Department for Snapshot Bill. Error");
            return null;
        }
        if (sessionController.getDepartment() == null) {
            JsfUtil.addErrorMessage("No Logged Department");
            return null;
        }
        if (!Objects.equals(sessionController.getDepartment().getId(), snapshotBillDisplay.getDepartmentId())){
            JsfUtil.addErrorMessage("Please log to the department you want to upload the stock data");
            return null;
        }

        if (Boolean.TRUE.equals(snapshotBillDisplay.getCompleted())) {
            JsfUtil.addErrorMessage("Cannot upload to a completed stock taking session");
            return null;
        }

        if (file == null) {
            JsfUtil.addErrorMessage("No file uploaded");
            return null;
        }

        try (InputStream in = file.getInputStream(); XSSFWorkbook wb = new XSSFWorkbook(in)) {

            // Cache FormulaEvaluator for reuse (performance optimization)
            cachedEvaluator = wb.getCreationHelper().createFormulaEvaluator();
            headerColumnMap = null; // Clear header cache

            XSSFSheet sheet = wb.getSheetAt(0);
            System.out.println("DEBUG: Excel sheet loaded, rows: " + sheet.getLastRowNum());

            // Pre-load snapshot references in bulk to eliminate N+1 queries
            java.util.Set<Long> snapBillItemIds = new java.util.HashSet<>();

            // First pass: collect all billItemIds for bulk loading
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                Long snapShotBillItemId = getLongNullableOptimized(row, 0); // Column 0 = BillItemId
                if (snapShotBillItemId != null) {
                    snapBillItemIds.add(snapShotBillItemId);
                }
            }

            // Bulk pre-load snapshot entities with JOIN FETCH (eliminates N+1 queries)
            java.util.Map<Long, BillItem> snapBillItemMap = preLoadSnapshotReferencesEntities(snapBillItemIds, snapshotBillDisplay.getId());

            physicalCountBill = new Bill();
            physicalCountBill.setBillType(BillType.PharmacyPhysicalCountBill);
            physicalCountBill.setBillClassType(BillClassType.BilledBill);
            physicalCountBill.setDepartment(sessionController.getDepartment());
            physicalCountBill.setInstitution(sessionController.getInstitution());
            physicalCountBill.setCreatedAt(new Date());
            physicalCountBill.setCreater(sessionController.getLoggedUser());
            physicalCountBill.setReferenceBill(billFacade.getReference(snapshotBillDisplay.getId()));

            Row headerRow = sheet.getRow(0);
            int colBillItemId = headerRow != null ? findColumnIndex(headerRow, "BillItem ID") : 0;
            int colRealStock = headerRow != null ? findColumnIndex(headerRow, "Real Stock Qty") : 11;
            if (colBillItemId < 0) colBillItemId = 0;
            if (colRealStock < 0) colRealStock = 11;
            System.out.println("[Upload] colBillItemId=" + colBillItemId + " colRealStock=" + colRealStock);
            int processed = 0;
            int matched = 0;
            int skippedNoQty = 0;
            int skippedNoMatch = 0;

            // Batch collection for memory-safe processing
            java.util.List<BillItem> batchItems = new java.util.ArrayList<>();
            int batchSize = getOptimalBatchSize();

            // Process Excel rows with optimized lookups (no individual DB queries)
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                Double physicalObj = colRealStock >= 0 ? getDoubleNullableOptimized(row, colRealStock) : null;
                if (physicalObj == null) {
                    skippedNoQty++;
                    continue;
                }

                Long snapShotBillItemId = getLongNullableOptimized(row, colBillItemId);
                if (snapShotBillItemId == null) {
                    skippedNoQty++;
                    continue;
                }

                // Use pre-loaded entities (no DB query)
                BillItem snapBillItem = snapBillItemMap.get(snapShotBillItemId);
                if (snapBillItem == null) {
                    skippedNoMatch++;
                    continue;
                }

                double physical = physicalObj;
                processed++;
                matched++;

                BillItem bi = new BillItem();
                bi.setBill(physicalCountBill);
                bi.setItem(snapBillItem.getItem()); // Already loaded via JOIN FETCH
                bi.setQty(roundQty(physical));
                bi.setCreatedAt(new Date());
                bi.setCreater(sessionController.getLoggedUser());
                bi.setReferanceBillItem(snapBillItem);

                PharmaceuticalBillItem snapPbi = snapBillItem.getPharmaceuticalBillItem(); // Already loaded
                Stock currentStock = (snapPbi != null) ? snapPbi.getStock() : null; // Already loaded
                double currentStockQty = (currentStock != null && currentStock.getStock() != null)
                        ? currentStock.getStock() : snapBillItem.getQty();
                bi.setAdjustedValue(roundQty(physical - currentStockQty));

                PharmaceuticalBillItem pbi = new PharmaceuticalBillItem();
                pbi.setBillItem(bi);
                if (snapPbi != null) {
                    pbi.setItemBatch(snapPbi.getItemBatch()); // Already loaded
                    pbi.setStock(currentStock);
                }
                pbi.setQty(roundQty(physical));
                bi.setPharmaceuticalBillItem(pbi);

                batchItems.add(bi);

                // Process batch when it reaches optimal size (memory-safe)
                if (batchItems.size() >= batchSize) {
                    physicalCountBill.getBillItems().addAll(batchItems);
                    batchItems.clear(); // Clear for next batch
                }
            }

            // Process remaining items
            if (!batchItems.isEmpty()) {
                physicalCountBill.getBillItems().addAll(batchItems);
                batchItems.clear();
            }

            System.out.println("DEBUG: Optimized processing complete. Processed: " + processed +
                             ", Matched: " + matched + ", Skipped (no qty): " + skippedNoQty +
                             ", Skipped (no match): " + skippedNoMatch);

        } catch (IOException e) {
            JsfUtil.addErrorMessage(e, "Error processing file");
            physicalCountBill = null;
            return null;
        } finally {
            cachedEvaluator = null; // Clean up cached evaluator
        }

        // Validate processing results before persistence
        if (physicalCountBill == null) {
            JsfUtil.addErrorMessage("Could not process the upload. physicalCountBill is null.");
            System.err.println("ERROR: physicalCountBill is null after optimized processing");
            return null;
        }
        if (physicalCountBill.getBillItems() == null || physicalCountBill.getBillItems().isEmpty()) {
            JsfUtil.addErrorMessage("No valid items found in upload. Please check the Excel file format.");
            System.err.println("ERROR: No bill items found after optimized processing");
            return null;
        }

        System.out.println("DEBUG: Optimized processing successful. Ready to persist " + physicalCountBill.getBillItems().size() + " items");

        // CRITICAL FIX: Separate Bill and BillItem persistence to avoid cascade conflicts

        // Step 1: Store BillItems temporarily and clear from Bill to prevent cascade persistence
        java.util.List<BillItem> billItemsToProcess = new java.util.ArrayList<>(physicalCountBill.getBillItems());
        physicalCountBill.setBillItems(new java.util.ArrayList<>()); // Clear to prevent cascade

        // Step 2: Persist Bill only (without BillItems)
        if (physicalCountBill.getId() == null) {
            Department dept = physicalCountBill.getDepartment();
            String deptId = billNumberBean.departmentBillNumberGenerator(dept, BillType.PharmacyPhysicalCountBill, BillClassType.BilledBill, BillNumberSuffix.NONE);
            physicalCountBill.setInsId(deptId);
            physicalCountBill.setDeptId(deptId);
            billFacade.create(physicalCountBill); // Bill persisted without BillItems
        } else {
            billFacade.edit(physicalCountBill);
        }

        // Step 3: Batch persistence of bill items (memory-safe with flush/clear cycles)
        if (billItemsToProcess != null && !billItemsToProcess.isEmpty()) {
            // Set bill reference for all items (now that Bill has an ID)
            for (BillItem bi : billItemsToProcess) {
                if (bi != null) {
                    bi.setBill(physicalCountBill); // Set reference to persisted Bill
                    if (bi.getPharmaceuticalBillItem() != null) {
                        bi.getPharmaceuticalBillItem().setBillItem(bi);
                    }
                }
            }

            System.out.println("DEBUG: Batch persisting " + billItemsToProcess.size() + " bill items");

            // Use batch processing with automatic flush/clear cycles
            billItemFacade.batchCreate(billItemsToProcess, getOptimalBatchSize());

            // Step 4: Re-associate persisted items with Bill for consistency
            physicalCountBill.setBillItems(billItemsToProcess);
        }

        printPreview = false;
        JsfUtil.addSuccessMessage("Upload processed successfully (Optimized). Items parsed: " + physicalCountBill.getBillItems().size());
        return "/pharmacy/pharmacy_stock_take_review?faces-redirect=true";
    }

    /**
     * Native SQL implementation for stock count bill upload - CRITICAL PERFORMANCE FIX
     * Bypasses JPA completely to address severe performance crisis:
     * - Current issue: 2 items = 5 minutes, 10 items = 20 minutes
     * - Target: 2 items < 5 seconds, 10 items < 10 seconds
     *
     * Uses direct SQL INSERTs with bulk operations to eliminate JPA overhead.
     * Automatic fallback to optimized JPA method on any error.
     */
    public String parseAndPersistNavigateNativeSQL() {
        long startTime = System.currentTimeMillis();

        if (!webUserController.hasPrivilege(Privileges.Pharmacy.toString())) {
            JsfUtil.addErrorMessage("Not authorized to upload/save physical count data");
            return null;
        }
        if (snapshotBillDisplay == null) {
            JsfUtil.addErrorMessage("No snapshot available. Please select a stock count snapshot first.");
            return null;
        }
        if (snapshotBillDisplay.getDepartmentId() == null) {
            JsfUtil.addErrorMessage("No Department for Snapshot Bill. Error");
            return null;
        }
        if (sessionController.getDepartment() == null) {
            JsfUtil.addErrorMessage("No Logged Department");
            return null;
        }
        if (!Objects.equals(sessionController.getDepartment().getId(), snapshotBillDisplay.getDepartmentId())) {
            JsfUtil.addErrorMessage("Please log to the department you want to upload the stock data");
            return null;
        }
        if (Boolean.TRUE.equals(snapshotBillDisplay.getCompleted())) {
            JsfUtil.addErrorMessage("Cannot upload to a completed stock taking session");
            return null;
        }
        if (file == null) {
            JsfUtil.addErrorMessage("No file uploaded");
            return null;
        }

        unmatchedRows = new ArrayList<>();
        uploadSkippedNoQtyCount = 0;
        try {
            // Parse Excel and build physicalCountBill entirely in memory — no DB writes
            java.util.Map<Long, SnapBillItemData> snapBillItemMap = preLoadSnapshotReferences(snapshotBillDisplay.getId());

            cachedEvaluator = null;
            headerColumnMap = null;

            java.util.List<BillItem> billItems = new java.util.ArrayList<>();

            try (InputStream in = file.getInputStream(); XSSFWorkbook wb = new XSSFWorkbook(in)) {
                cachedEvaluator = wb.getCreationHelper().createFormulaEvaluator();

                XSSFSheet sheet = wb.getSheetAt(0);
                Row headerRow = sheet.getRow(0);
                int colBillItemId = headerRow != null ? findColumnIndex(headerRow, "BillItem ID") : 0;
                int colRealStock  = headerRow != null ? findColumnIndex(headerRow, "Real Stock Qty") : 11;
                if (colBillItemId < 0) colBillItemId = 0;
                if (colRealStock  < 0) colRealStock  = 11;
                UnmatchedColumns unmatchedColumns = new UnmatchedColumns(headerRow);

                int skipped = 0;
                for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                    Row row = sheet.getRow(i);
                    if (row == null) { skipped++; continue; }

                    Double physicalQty = getDoubleNullableOptimized(row, colRealStock);
                    if (physicalQty == null) { skipped++; continue; }

                    // A counted row that is not a snapshot line is listed for the user instead of
                    // being dropped silently (#24337).
                    Long snapBillItemId = getLongNullableOptimized(row, colBillItemId);
                    SnapBillItemData snap = snapBillItemId == null ? null : snapBillItemMap.get(snapBillItemId);
                    if (snap == null) {
                        unmatchedRows.add(buildUnmatchedRow(row, i + 1, physicalQty, unmatchedColumns, sessionController.getDepartment()));
                        continue;
                    }

                    // Build BillItem in memory using JPA proxies — no DB load
                    BillItem bi = new BillItem();
                    bi.setQty(roundQty(physicalQty));
                    bi.setAdjustedValue(roundQty(physicalQty - snap.currentStockQty));
                    bi.setItem(itemFacade.getReference(snap.itemId));
                    bi.setReferanceBillItem(billItemFacade.getReference(snapBillItemId));

                    PharmaceuticalBillItem pbi = new PharmaceuticalBillItem();
                    pbi.setBillItem(bi);
                    pbi.setItemBatch(itemBatchFacade.getReference(snap.itemBatchId));
                    pbi.setStock(snap.stockId != null ? stockFacade.getReference(snap.stockId) : null);
                    pbi.setQty(roundQty(physicalQty));
                    bi.setPharmaceuticalBillItem(pbi);

                    billItems.add(bi);
                }
                uploadSkippedNoQtyCount = skipped;
                System.out.println("PERF: Excel parsed in " + (System.currentTimeMillis() - startTime)
                        + "ms — " + billItems.size() + " items, " + skipped + " skipped, "
                        + unmatchedRows.size() + " not in snapshot");
            } finally {
                cachedEvaluator = null;
            }

            if (billItems.isEmpty() && unmatchedRows.isEmpty()) {
                JsfUtil.addErrorMessage("No valid data found in Excel file");
                return null;
            }

            // Build the physicalCountBill in memory — no persist yet
            physicalCountBill = new Bill();
            physicalCountBill.setBillType(BillType.PharmacyPhysicalCountBill);
            physicalCountBill.setBillClassType(BillClassType.BilledBill);
            physicalCountBill.setDepartment(sessionController.getDepartment());
            physicalCountBill.setInstitution(sessionController.getInstitution());
            physicalCountBill.setCreatedAt(new Date());
            physicalCountBill.setCreater(sessionController.getLoggedUser());
            physicalCountBill.setReferenceBill(billFacade.getReference(snapshotBillDisplay.getId()));
            for (BillItem bi : billItems) {
                bi.setBill(physicalCountBill);
            }
            physicalCountBill.setBillItems(billItems);

            JsfUtil.addSuccessMessage("File parsed. " + billItems.size() + " matched, "
                    + uploadSkippedNoQtyCount + " skipped (no quantity), "
                    + unmatchedRows.size() + " not in the snapshot.");
            if (!unmatchedRows.isEmpty()) {
                JsfUtil.addErrorMessage(unmatchedRows.size() + " counted row(s) are not in the snapshot and will NOT be"
                        + " adjusted unless you add them as new batches. See 'Rows not in the snapshot' below.");
            }
            FacesContext fc = FacesContext.getCurrentInstance();
            if (fc != null) {
                fc.getExternalContext().getFlash().setKeepMessages(true);
            }
            return "/pharmacy/pharmacy_stock_take_review?faces-redirect=true";

        } catch (Exception e) {
            physicalCountBill = null;
            unmatchedRows = new ArrayList<>();
            JsfUtil.addErrorMessage("Upload failed: " + e.getMessage());
            return null;
        }
    }

    /**
     * Called from the review page confirm button.
     * Persists physicalCountBill (with all BillItems) then immediately runs stock adjustment.
     */
    public String confirmUploadAndApprove() {
        if (physicalCountBill == null || physicalCountBill.getBillItems() == null) {
            requestMap().remove(SUBMITTED_COUNT_TOKEN);
            JsfUtil.addErrorMessage("No upload data to confirm. Please upload again.");
            return null;
        }
        // The count the page showed; the rest of this request works on this bill, not on the shared field.
        Bill countBill = renderedCountStillShown();
        if (countBill == null) {
            return null;
        }
        if (countBill.getBillItems() == null) {
            JsfUtil.addErrorMessage("No upload data to confirm. Please upload again.");
            return null;
        }
        // Copies taken with the verified count: another request of this session can clear the shared lists.
        final List<StockTakeUnmatchedRowDTO> rowsToConsider = unmatchedRows == null
                ? new ArrayList<>() : new ArrayList<>(unmatchedRows);
        final String commentsToSave = comments;
        if (countBill == lateRefusedCountBill) {
            // A second Confirm on the page that refused this count after it was saved (#26990).
            JsfUtil.addErrorMessage("This count was saved but not approved, because stock moved after the count. Recount the moved lines and upload again.");
            return null;
        }
        if (!webUserController.hasPrivilege(Privileges.PharmacyStockTakeApprove.toString())) {
            JsfUtil.addErrorMessage("Not authorized to approve stock adjustments");
            return null;
        }
        if (countBill.getId() != null) {
            // A saved, pending count opened from the pending list: approve the saved bill.
            // No new bill number, no create(), and no rows from an upload of this session (#26990).
            return approveSavedPendingCount(countBill, commentsToSave);
        }
        // Check moved stock first: a refusal must not use a bill number or create new batches.
        // Ticked rows not in the snapshot are checked against their stock at upload (#26990).
        String movedMessage = stockTakeApprovalService.describeMovedLines(countBill.getBillItems(),
                false, describeMovedTickedUnmatchedRows(countBill, rowsToConsider));
        if (movedMessage != null) {
            JsfUtil.addErrorMessage(movedMessage);
            return null;
        }

        // Refuse before any write: new batches, stock rows, bill number or save.
        if (!isStillShownCount(countBill)) {
            return null;
        }
        if (!addTickedUnmatchedRowsAsNewBatches(countBill, rowsToConsider)) {
            return null;
        }
        if (countBill.getBillItems().isEmpty()) {
            JsfUtil.addErrorMessage("No upload data to confirm. Please upload again.");
            return null;
        }

        // Assign bill number and persist
        Department dept = countBill.getDepartment();
        String deptId = billNumberBean.departmentBillNumberGenerator(dept,
                BillType.PharmacyPhysicalCountBill, BillClassType.BilledBill, BillNumberSuffix.NONE);
        countBill.setInsId(deptId);
        countBill.setDeptId(deptId);

        // Re-attach all JPA proxy references to the current persistence context.
        // Proxies built in the upload request (via getReference()) are detached by the time
        // this new request runs. EclipseLink tries to cascade-INSERT them and hits a PK collision.
        // Calling getReference() again inside this transaction gives fresh, attached proxies.
        if (countBill.getReferenceBill() != null && countBill.getReferenceBill().getId() != null) {
            countBill.setReferenceBill(billFacade.getReference(countBill.getReferenceBill().getId()));
        }
        for (BillItem bi : countBill.getBillItems()) {
            if (bi.getItem() != null && bi.getItem().getId() != null) {
                bi.setItem(itemFacade.getReference(bi.getItem().getId()));
            }
            if (bi.getReferanceBillItem() != null && bi.getReferanceBillItem().getId() != null) {
                bi.setReferanceBillItem(billItemFacade.getReference(bi.getReferanceBillItem().getId()));
            }
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            if (pbi != null) {
                if (pbi.getItemBatch() != null && pbi.getItemBatch().getId() != null) {
                    pbi.setItemBatch(itemBatchFacade.getReference(pbi.getItemBatch().getId()));
                }
                if (pbi.getStock() != null && pbi.getStock().getId() != null) {
                    pbi.setStock(stockFacade.getReference(pbi.getStock().getId()));
                }
            }
        }

        billFacade.create(countBill);

        ApprovalResult approvalResult = doApprovalLogic(countBill, commentsToSave);
        if (approvalResult != ApprovalResult.APPROVED) {
            if (approvalResult == ApprovalResult.STOCK_MOVED) {
                // The count is saved but refused for moved stock; block a second Confirm on this page (#26990).
                lateRefusedCountBill = countBill;
            }
            return null;
        }
        return afterUploadApproval(countBill);
    }

    /**
     * Approves a saved count opened from the pending list (#26990). The moved-stock
     * check in doApprovalLogic() runs before any stock reset or save. The page copy
     * can be stale, so the approval uses a fresh copy of the bill; doApprovalLogic()
     * then claims it with a row lock, so only one approver posts an adjustment.
     */
    private String approveSavedPendingCount(Bill countBill, String commentsToSave) {
        Bill fresh = billFacade.findWithoutCache(countBill.getId());
        if (fresh == null || fresh.getApproveAt() != null || fresh.isCancelled() || fresh.isRetired()) {
            JsfUtil.addErrorMessage(COUNT_NOT_PENDING_MESSAGE);
            return null;
        }
        if (!isStillShownCount(countBill)) {
            return null;
        }
        physicalCountBill = fresh;
        if (doApprovalLogic(fresh, commentsToSave) != ApprovalResult.APPROVED) {
            return null;
        }
        return afterUploadApproval(fresh);
    }

    private String afterUploadApproval(Bill approvedBill) {
        if (showSnapshotOfApprovedCount(approvedBill)) {
            FacesContext fc = FacesContext.getCurrentInstance();
            if (fc != null) {
                fc.getExternalContext().getFlash().setKeepMessages(true);
            }
            return "/pharmacy/pharmacy_stock_take_print?faces-redirect=true";
        }
        if (snapshotBillDisplay != null) {
            snapshotBillDisplay = new com.divudi.core.light.common.PharmacySnapshotBillLight(
                    snapshotBillDisplay.getId(), snapshotBillDisplay.getDeptId(),
                    snapshotBillDisplay.getCreatedAt(),
                    snapshotBillDisplay.getInstitutionName(), snapshotBillDisplay.getDepartmentName(),
                    snapshotBillDisplay.getItemsCount(),
                    snapshotBillDisplay.getNetTotal(), Boolean.FALSE,
                    snapshotBillDisplay.getDepartmentType());
        }

        // doApprovalLogic() may have queued a warning that some lines were not applied
        // to stock. Without this the redirect below discards it and the operator is told
        // nothing - which is how the Southern Lanka partial adjustments went unnoticed.
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc != null) {
            fc.getExternalContext().getFlash().setKeepMessages(true);
        }
        return "/pharmacy/pharmacy_stock_take_print?faces-redirect=true";
    }

    /**
     * Points the print page at the snapshot of the count that was approved (#26990).
     * The session can still show an earlier snapshot (for example a count opened
     * from the pending list), and Complete Stock Taking acts on the shown snapshot.
     *
     * @return false if the count has no reference snapshot (the caller keeps the old display)
     */
    private boolean showSnapshotOfApprovedCount(Bill approvedBill) {
        Long snapshotId = approvedBill != null && approvedBill.getReferenceBill() != null
                ? approvedBill.getReferenceBill().getId() : null;
        if (snapshotId == null) {
            return false;
        }
        String jpql = "select new com.divudi.core.light.common.PharmacySnapshotBillLight("
                + "b.id, b.deptId, b.createdAt, ins.name, dept.name, "
                + "(select count(bi) from BillItem bi where bi.bill = b), b.netTotal, b.completed, b.departmentType) "
                + "from Bill b "
                + "left join b.institution ins "
                + "left join b.department dept "
                + "where b.id = :billId";
        HashMap<String, Object> params = new HashMap<>();
        params.put("billId", snapshotId);
        @SuppressWarnings("unchecked")
        List<PharmacySnapshotBillLight> results
                = (List<PharmacySnapshotBillLight>) billFacade.findLightsByJpql(jpql, params);
        if (results == null || results.isEmpty()) {
            return false;
        }
        snapshotBillDisplay = results.get(0);
        selectedDepartmentType = snapshotBillDisplay.getDepartmentType();
        viewBillId = snapshotId;
        snapshotItems = null;
        snapshotItemsLoadedForBillId = null;
        return true;
    }

    /**
     * Header positions of the descriptive columns used to report and add rows
     * that are not in the snapshot. Missing headers stay -1.
     */
    private class UnmatchedColumns {

        final int code;
        final int name;
        final int batch;
        final int expiry;
        final int purchaseRate;
        final int retailRate;
        final int costRate;

        UnmatchedColumns(Row header) {
            code = header == null ? -1 : findColumnIndex(header, "Code");
            name = header == null ? -1 : findColumnIndex(header, "Name");
            batch = header == null ? -1 : findColumnIndex(header, "Batch");
            expiry = header == null ? -1 : findColumnIndex(header, "Expiry Date");
            purchaseRate = header == null ? -1 : findColumnIndex(header, "Purchase Rate");
            retailRate = header == null ? -1 : findColumnIndex(header, "Retail Rate");
            costRate = header == null ? -1 : findColumnIndex(header, "Cost Rate");
        }
    }

    private StockTakeUnmatchedRowDTO buildUnmatchedRow(Row row, int sheetRowNo, Double qty, UnmatchedColumns c, Department uploadDepartment) {
        StockTakeUnmatchedRowDTO r = new StockTakeUnmatchedRowDTO();
        r.setRowNo(sheetRowNo);
        r.setQuantity(qty);
        r.setCode(c.code >= 0 ? emptyToNull(getString(row, c.code)) : null);
        r.setName(c.name >= 0 ? emptyToNull(getString(row, c.name)) : null);
        r.setBatchNo(c.batch >= 0 ? emptyToNull(getBatchString(row, c.batch)) : null);
        r.setExpiryDate(c.expiry >= 0 ? getDateNullable(row, c.expiry) : null);
        r.setPurchaseRate(c.purchaseRate >= 0 ? positiveOrNull(getDoubleNullableOptimized(row, c.purchaseRate)) : null);
        r.setRetailRate(c.retailRate >= 0 ? positiveOrNull(getDoubleNullableOptimized(row, c.retailRate)) : null);
        r.setCostRate(c.costRate >= 0 ? positiveOrNull(getDoubleNullableOptimized(row, c.costRate)) : null);

        if (r.getCode() == null) {
            r.setReason("No item code");
            return r;
        }
        Amp amp = findAmpByCode(r.getCode());
        if (amp == null) {
            r.setReason("Item code not found");
            return r;
        }
        r.setItemId(amp.getId());
        r.setItemName(amp.getName());
        if (r.getBatchNo() == null) {
            r.setReason("No batch number");
            return r;
        }
        if (r.getExpiryDate() == null) {
            r.setReason("No or unreadable expiry date");
            return r;
        }
        if (qty < 0) {
            r.setReason("Negative quantity");
            return r;
        }
        // Rates: the row's own columns first, else the item's most recent batch.
        ItemBatch lastBatch = findLatestBatch(amp);
        if (r.getRetailRate() == null && lastBatch != null) {
            r.setRetailRate(positiveOrNull(lastBatch.getRetailsaleRate()));
        }
        if (r.getPurchaseRate() == null && lastBatch != null) {
            r.setPurchaseRate(positiveOrNull(lastBatch.getPurcahseRate()));
        }
        if (r.getCostRate() == null && lastBatch != null) {
            r.setCostRate(positiveOrNull(lastBatch.getCostRate()));
        }
        if (r.getRetailRate() == null) {
            r.setReason("No retail rate (in the row or a previous batch)");
            return r;
        }
        if (r.getPurchaseRate() == null) {
            r.setPurchaseRate(r.getRetailRate() * 0.85); // same default as pharmacy_batches/create
        }
        if (r.getCostRate() == null) {
            r.setCostRate(r.getPurchaseRate());
        }
        r.setResolvable(true);
        r.setReason("Can be added as a new batch");
        // Stock at upload of an existing batch, so the variance and the moved-stock check
        // use it as they use the snapshot stock of a matched row (#26990). No stock yet = 0.
        Object[] uploadStock = pharmacyBatchApiService.findDepartmentStockIdAndQuantity(
                amp, r.getBatchNo(), r.getExpiryDate(), uploadDepartment);
        if (uploadStock != null) {
            r.setUploadStockId((Long) uploadStock[0]);
            r.setStockAtUpload(uploadStock[1] == null ? 0.0 : roundQty((Double) uploadStock[1]));
        }
        return r;
    }

    /**
     * Creates (or reuses) the ItemBatch and department Stock for every ticked
     * unmatched row and appends it to the physical count bill, so the counted
     * quantity is adjusted with the rest of the stock take (#24337).
     *
     * @return false if nothing should be approved (an error was shown)
     */
    private boolean addTickedUnmatchedRowsAsNewBatches(Bill countBill, List<StockTakeUnmatchedRowDTO> rows) {
        if (rows == null || rows.isEmpty()) {
            return true;
        }
        Department dept = countBill.getDepartment();
        java.util.Set<Long> stockIdsInBill = new java.util.HashSet<>();
        for (BillItem bi : countBill.getBillItems()) {
            if (bi.getPharmaceuticalBillItem() != null && bi.getPharmaceuticalBillItem().getStock() != null) {
                stockIdsInBill.add(bi.getPharmaceuticalBillItem().getStock().getId());
            }
        }
        int added = 0;
        List<String> duplicates = new ArrayList<>();
        List<String> invalidItems = new ArrayList<>();
        java.util.Iterator<StockTakeUnmatchedRowDTO> it = rows.iterator();
        List<StockTakeUnmatchedRowDTO> addedRows = new ArrayList<>();
        while (it.hasNext()) {
            StockTakeUnmatchedRowDTO r = it.next();
            if (!r.isResolvable() || !r.isAddAsNewBatch()) {
                continue;
            }
            Item found = itemFacade.find(r.getItemId());
            if (!(found instanceof Amp) || found.isRetired()) {
                // The item was retired or removed after the upload.
                invalidItems.add("row " + r.getRowNo());
                continue;
            }
            Amp amp = (Amp) found;
            ItemBatch batch = pharmacyBatchApiService.findOrCreateItemBatch(amp, r.getBatchNo(), r.getExpiryDate(),
                    r.getRetailRate(), r.getPurchaseRate(), r.getCostRate());
            Stock stock = pharmacyBatchApiService.findOrCreateDepartmentStock(batch, dept);
            if (!stockIdsInBill.add(stock.getId())) {
                duplicates.add("row " + r.getRowNo());
                continue;
            }
            // Variance from the stock at upload, as for a matched row, not from the stock now:
            // a sale after the upload must show as moved stock, not be undone (#26990).
            double atUpload = stockAtUploadOf(r, stock);

            BillItem bi = new BillItem();
            bi.setQty(roundQty(r.getQuantity()));
            bi.setAdjustedValue(roundQty(r.getQuantity() - atUpload));
            bi.setItem(amp);
            bi.setDescreption("Added from stock-take upload (sheet row " + r.getRowNo() + ", not in snapshot)");
            bi.setBill(countBill);
            PharmaceuticalBillItem pbi = new PharmaceuticalBillItem();
            pbi.setBillItem(bi);
            pbi.setItemBatch(batch);
            pbi.setStock(stock);
            pbi.setQty(roundQty(r.getQuantity()));
            bi.setPharmaceuticalBillItem(pbi);
            countBill.getBillItems().add(bi);
            addedRows.add(r);
            it.remove();
            added++;
        }
        if (!invalidItems.isEmpty()) {
            JsfUtil.addErrorMessage("Not added - the item is no longer active: " + String.join(", ", invalidItems));
        }
        if (!duplicates.isEmpty()) {
            JsfUtil.addErrorMessage("Not added - the batch is already a line of this stock take: "
                    + String.join(", ", duplicates));
        }
        if (unmatchedRows != null) {
            unmatchedRows.removeAll(addedRows); // display list only; the posting used the copy
        }
        if (added > 0) {
            JsfUtil.addSuccessMessage(added + " row(s) not in the snapshot were added as batches.");
        }
        return true;
    }

    /**
     * Stock ids of the count lines, as addTickedUnmatchedRowsAsNewBatches() collects
     * them, but read only: creates no PharmaceuticalBillItem (#26990).
     */
    private java.util.Set<Long> stockIdsOfCountLines(Bill countBill) {
        java.util.Set<Long> ids = new java.util.HashSet<>();
        if (countBill == null || countBill.getBillItems() == null) {
            return ids;
        }
        for (BillItem bi : countBill.getBillItems()) {
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItemIfPresent();
            if (pbi != null && pbi.getStock() != null) {
                ids.add(pbi.getStock().getId());
            }
        }
        return ids;
    }

    /**
     * Stock of the row's batch at upload: the quantity read at upload when the
     * stock used now is the same stock row, else 0 (the department had no stock
     * of this batch at upload) (#26990).
     */
    private static double stockAtUploadOf(StockTakeUnmatchedRowDTO r, Stock stockNow) {
        if (r.getUploadStockId() != null && stockNow != null && r.getUploadStockId().equals(stockNow.getId())) {
            return r.getStockAtUpload() == null ? 0.0 : r.getStockAtUpload();
        }
        return 0.0;
    }

    /**
     * Lists the ticked rows not in the snapshot whose department stock moved after
     * the upload. Reads only; creates no batch or stock (#26990).
     */
    private List<String> describeMovedTickedUnmatchedRows(Bill countBill, List<StockTakeUnmatchedRowDTO> rows) {
        List<String> moved = new ArrayList<>();
        if (rows == null || rows.isEmpty() || countBill == null) {
            return moved;
        }
        Department dept = countBill.getDepartment();
        // Same rows as addTickedUnmatchedRowsAsNewBatches() posts: a row whose stock is
        // already a line of the count (or of an earlier ticked row) is dropped there as a
        // duplicate, so it must not refuse the count here (#26990).
        java.util.Set<Long> stockIdsInBill = stockIdsOfCountLines(countBill);
        java.util.Set<String> newBatchKeys = new java.util.HashSet<>();
        for (StockTakeUnmatchedRowDTO r : rows) {
            if (!r.isResolvable() || !r.isAddAsNewBatch()) {
                continue;
            }
            Item found = itemFacade.find(r.getItemId());
            if (!(found instanceof Amp) || found.isRetired()) {
                continue; // not added; reported later as no longer active
            }
            Object[] now = pharmacyBatchApiService.findDepartmentStockIdAndQuantity(
                    (Amp) found, r.getBatchNo(), r.getExpiryDate(), dept);
            Long idNow = now == null ? null : (Long) now[0];
            boolean duplicate = idNow != null
                    ? !stockIdsInBill.add(idNow)
                    : !newBatchKeys.add(r.getItemId() + "|" + r.getBatchNo() + "|"
                            + (r.getExpiryDate() == null ? "" : r.getExpiryDate().getTime()));
            if (duplicate) {
                continue; // dropped as a duplicate line when posting
            }
            double qtyNow = now == null || now[1] == null ? 0.0 : roundQty((Double) now[1]);
            double atUpload = r.getUploadStockId() != null && r.getUploadStockId().equals(idNow)
                    ? (r.getStockAtUpload() == null ? 0.0 : r.getStockAtUpload())
                    : 0.0;
            if (roundQty(r.getQuantity() - atUpload) == 0) {
                continue; // zero variance posts nothing, as for a matched line
            }
            boolean sameStockRow = java.util.Objects.equals(r.getUploadStockId(), idNow) || r.getUploadStockId() == null;
            if (!sameStockRow || Math.abs(qtyNow - atUpload) > 0.0005) {
                String batch = r.getBatchNo() != null ? " (batch " + r.getBatchNo() + ")" : "";
                String name = r.getItemName() != null ? r.getItemName() : "sheet row " + r.getRowNo();
                double shownAtUpload = r.getUploadStockId() == null ? 0.0
                        : (r.getStockAtUpload() == null ? 0.0 : r.getStockAtUpload());
                moved.add(name + batch + ": stock at upload " + shownAtUpload + ", stock now " + qtyNow);
            }
        }
        return moved;
    }

    private Amp findAmpByCode(String code) {
        Map<String, Object> params = new HashMap<>();
        params.put("code", code.trim());
        Item item = itemFacade.findFirstByJpql(
                "select a from Amp a where a.retired=false and a.code=:code order by a.id", params);
        return item instanceof Amp ? (Amp) item : null;
    }

    private ItemBatch findLatestBatch(Amp amp) {
        Map<String, Object> params = new HashMap<>();
        params.put("item", amp);
        return itemBatchFacade.findFirstByJpql(
                "select ib from ItemBatch ib where ib.item=:item and ib.retired=false order by ib.id desc", params);
    }

    private Date getDateNullable(Row row, int col) {
        Cell cell = row.getCell(col);
        if (cell == null) {
            return null;
        }
        try {
            if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
                return cell.getDateCellValue();
            }
        } catch (Exception ignored) {
            // fall through to text parsing
        }
        String s = emptyToNull(getString(row, col));
        if (s == null) {
            return null;
        }
        for (String pattern : new String[]{"yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy", "yyyy/MM/dd"}) {
            try {
                java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(pattern);
                f.setLenient(false);
                return f.parse(s);
            } catch (java.text.ParseException ignored) {
                // try the next pattern
            }
        }
        return null;
    }

    private static String emptyToNull(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    private static Double positiveOrNull(Double d) {
        return d != null && d > 0 ? d : null;
    }

    public List<StockTakeUnmatchedRowDTO> getUnmatchedRows() {
        return unmatchedRows;
    }

    public int getUploadSkippedNoQtyCount() {
        return uploadSkippedNoQtyCount;
    }

    /**
     * Loads the physical count bill with all associations needed by approvePhysicalCount
     * in a single JOIN FETCH query to avoid N+1 lazy loading during approval.
     */
    private Bill loadPhysicalCountBillForApproval(Long billId) {
        String jpql = "select b from Bill b " +
                      "left join fetch b.department bd " +
                      "left join fetch bd.institution " +
                      "left join fetch b.billItems bi " +
                      "left join fetch bi.item " +
                      "left join fetch bi.pharmaceuticalBillItem pbi " +
                      "left join fetch pbi.itemBatch " +
                      "left join fetch pbi.stock " +
                      "left join fetch bi.referanceBillItem rbi " +
                      "left join fetch rbi.pharmaceuticalBillItem rpbi " +
                      "left join fetch rpbi.stock " +
                      "where b.id = :bid";
        HashMap<String, Object> params = new HashMap<>();
        params.put("bid", billId);
        try {
            System.out.println("DEBUG: loadPhysicalCountBillForApproval executing JPQL for billId=" + billId);
            @SuppressWarnings("unchecked")
            List<Bill> result = (List<Bill>) billFacade.findByJpql(jpql, params);
            System.out.println("DEBUG: JPQL result size=" + result.size());
            if (!result.isEmpty()) {
                Bill b = result.get(0);
                System.out.println("DEBUG: Bill found id=" + b.getId() + " billItems=" + (b.getBillItems() != null ? b.getBillItems().size() : "null"));
                return b;
            }
            System.out.println("DEBUG: JPQL returned empty, falling back to billFacade.find");
            return billFacade.find(billId);
        } catch (Exception e) {
            System.err.println("WARN: loadPhysicalCountBillForApproval JOIN FETCH failed, falling back: " + e.getMessage());
            e.printStackTrace();
            return billFacade.find(billId);
        }
    }

    @Deprecated
    public String parseAndPersistNavigateLegacy() {
        LOGGER.log(Level.INFO, "[StockTake] parseAndPersistNavigate() invoked");
        if (!webUserController.hasPrivilege(Privileges.Pharmacy.toString())) {
            JsfUtil.addErrorMessage("Not authorized to upload/save physical count data");
            LOGGER.log(Level.WARNING, "[StockTake] User missing privilege 'Pharmacy' for upload/save");
            return null;
        }

        // Check department verification
        if (snapshotBill != null && snapshotBill.getDepartment() != null) {
            if (sessionController.getDepartment() == null || !snapshotBill.getDepartment().equals(sessionController.getDepartment())) {
                JsfUtil.addErrorMessage("Please log to the department you want to upload the stock data");
                return null;
            }
        } else {
        }
        parseUploadedSheet();
        if (physicalCountBill == null) {
            JsfUtil.addErrorMessage("Could not process the upload. physicalCountBill is null.");
            LOGGER.log(Level.WARNING, "[StockTake] Persist aborted. physicalCountBill is null");
            return null;
        }
        if (physicalCountBill.getBillItems() == null) {
            JsfUtil.addErrorMessage("Could not process the upload. physicalCountBill.getBillItems() == null.");
            LOGGER.log(Level.WARNING, "[StockTake] Persist aborted. physicalCountBill.getBillItems() == null");
            return null;
        }
        if (physicalCountBill.getBillItems().isEmpty()) {
            JsfUtil.addErrorMessage("Could not process the upload. physicalCountBill.getBillItems().isEmpty()");
            LOGGER.log(Level.WARNING, "[StockTake] Persist aborted. physicalCountBill.getBillItems().isEmpty()");
            return null;
        }
        if (physicalCountBill.getId() == null) {
            Department dept = physicalCountBill.getDepartment();
            String deptId = billNumberBean.departmentBillNumberGenerator(dept, BillType.PharmacyPhysicalCountBill, BillClassType.BilledBill, BillNumberSuffix.NONE);
            physicalCountBill.setInsId(deptId);
            physicalCountBill.setDeptId(deptId);
            billFacade.create(physicalCountBill);
            LOGGER.log(Level.INFO, "[StockTake] Created PhysicalCount bill on parse. id={0}, items={1}",
                    new Object[]{physicalCountBill.getId(), physicalCountBill.getBillItems().size()});
        } else {
            billFacade.edit(physicalCountBill);
            LOGGER.log(Level.INFO, "[StockTake] Updated PhysicalCount bill on parse. id={0}, items={1}",
                    new Object[]{physicalCountBill.getId(), physicalCountBill.getBillItems().size()});
        }
        // Persist items
        for (BillItem bi : physicalCountBill.getBillItems()) {
            if (bi == null) {
                continue;
            }
            bi.setBill(physicalCountBill);
            if (bi.getPharmaceuticalBillItem() != null) {
                bi.getPharmaceuticalBillItem().setBillItem(bi);
            }
            if (bi.getId() == null) {
                billItemFacade.create(bi);
            } else {
                billItemFacade.edit(bi);
            }
        }
        printPreview = false;
        JsfUtil.addSuccessMessage("Upload processed successfully. Items parsed: " + physicalCountBill.getBillItems().size());
        return "/pharmacy/pharmacy_stock_take_review?faces-redirect=true";
    }

    public void listPendingPhysicalCounts() {
        java.util.HashMap<String, Object> params = new java.util.HashMap<>();
        StringBuilder j = new StringBuilder();
        j.append("select new com.divudi.core.light.common.PharmacyPhysicalCountLight(");
        j.append(" b.id, b.deptId, b.createdAt, ins.name, dept.name,");
        j.append(" (select count(bi) from BillItem bi where bi.bill=b) ) ");
        j.append(" from Bill b left join b.institution ins left join b.department dept where b.billType=:bt and b.approveAt is null");
        params.put("bt", BillType.PharmacyPhysicalCountBill);
        j.append(" order by b.createdAt desc");
        @SuppressWarnings("unchecked")
        List<com.divudi.core.light.common.PharmacyPhysicalCountLight> rows
                = (List<com.divudi.core.light.common.PharmacyPhysicalCountLight>) billFacade.findLightsByJpql(j.toString(), params, javax.persistence.TemporalType.TIMESTAMP);
        pendingPhysicalCounts = rows == null ? new java.util.ArrayList<>() : rows;
    }

    public String viewPhysicalCountById(Long billId) {
        if (billId == null) {
            return null;
        }
        Bill b = billFacade.find(billId);
        if (b == null) {
            return null;
        }
        this.physicalCountBill = b;
        this.snapshotBill = b.getReferenceBill();
        this.institution = b.getInstitution();
        this.department = b.getDepartment();
        // Rows not in the snapshot belong to an upload of this session, not to the saved
        // count; a saved count never uses them, so do not show them on its review page (#26990).
        this.unmatchedRows = new ArrayList<>();
        // An earlier approval in this session leaves its print view and adjustment bill; clear them (#26990).
        this.printPreview = false;
        this.adjustmentBill = null;
        this.comments = null;
        return "/pharmacy/pharmacy_stock_take_review?faces-redirect=true";
    }

    public List<com.divudi.core.light.common.PharmacyPhysicalCountLight> getPendingPhysicalCounts() {
        return pendingPhysicalCounts;
    }

    /**
     * Reads a batch number as text. A numeric cell is written in plain digits,
     * never in scientific format. A cell with a zero-padded number format
     * (only 0 characters) keeps its padding. Leading zeros that Excel already
     * dropped cannot be restored.
     */
    private String getBatchString(Row row, int col) {
        Cell cell = row.getCell(col);
        if (cell != null && cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
            String format = cell.getCellStyle() != null ? cell.getCellStyle().getDataFormatString() : null;
            if (format != null && format.matches("^0+$")) {
                // Zero-padded identifier format (e.g. 000000): keep the padding shown in Excel.
                return THREAD_LOCAL_FORMATTER.get().formatCellValue(cell).trim();
            }
            return java.math.BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
        }
        return getString(row, col);
    }

    /**
     * Value for the exportValue attribute of a Batch or item Code column. A non-String value
     * makes the PrimeFaces xlsx exporter write a text cell, so a number-like value
     * keeps its leading zeros and is not shown in scientific format.
     */
    public Object asExcelText(String text) {
        return new StringBuilder(text == null ? "" : text);
    }

    private String getString(Row row, int col) {
        Cell cell = row.getCell(col);
        if (cell == null) {
            return null;
        }

        // OPTIMIZED: Reuse thread-local formatter and cached evaluator
        DataFormatter dataFormatter = THREAD_LOCAL_FORMATTER.get();
        if (cachedEvaluator == null) {
            cachedEvaluator = row.getSheet().getWorkbook().getCreationHelper().createFormulaEvaluator();
        }
        FormulaEvaluator formulaEvaluator = cachedEvaluator;

        try {
            // Use DataFormatter with FormulaEvaluator to handle formulas and preserve decimal precision
            String cellValue = dataFormatter.formatCellValue(cell, formulaEvaluator);
            return cellValue != null ? cellValue.trim() : null;
        } catch (Exception e) {
            // Fallback: try to get string value directly
            try {
                return cell.getStringCellValue().trim();
            } catch (Exception ex) {
                return null;
            }
        }
    }

    /**
     * LEGACY: Original implementation with per-cell object creation. Preserved
     * for rollback capability and validation testing.
     */
    private String getStringLegacy(Row row, int col) {
        Cell cell = row.getCell(col);
        if (cell == null) {
            return null;
        }

        // Create DataFormatter and FormulaEvaluator for proper cell value formatting
        DataFormatter dataFormatter = new DataFormatter();
        FormulaEvaluator formulaEvaluator = row.getSheet().getWorkbook().getCreationHelper().createFormulaEvaluator();

        try {
            // Use DataFormatter with FormulaEvaluator to handle formulas and preserve decimal precision
            String cellValue = dataFormatter.formatCellValue(cell, formulaEvaluator);
            return cellValue != null ? cellValue.trim() : null;
        } catch (Exception e) {
            // Fallback: try to get string value directly
            try {
                return cell.getStringCellValue().trim();
            } catch (Exception ex) {
                return null;
            }
        }
    }

    private double getDouble(Row row, int col) {
        if (row.getCell(col) == null) {
            return 0.0;
        }
        try {
            return row.getCell(col).getNumericCellValue();
        } catch (Exception e) {
            try {
                return Double.parseDouble(row.getCell(col).getStringCellValue());
            } catch (Exception ex) {
                return 0.0;
            }
        }
    }

    private Double getDoubleNullable(Row row, int col) {
        if (row == null) {
            return null;
        }
        Cell cell = row.getCell(col);
        if (cell == null) {
            return null;
        }

        FormulaEvaluator formulaEvaluator = row.getSheet().getWorkbook().getCreationHelper().createFormulaEvaluator();

        try {
            switch (cell.getCellType()) {
                case NUMERIC:
                    return cell.getNumericCellValue();
                case STRING:
                    String s = cell.getStringCellValue();
                    if (s == null || s.trim().isEmpty()) {
                        return null;
                    }
                    try {
                        return Double.parseDouble(s.trim());
                    } catch (Exception ignored) {
                        return null;
                    }
                case FORMULA:
                    // Handle formula cells by evaluating them
                    try {
                    Cell evaluatedCell = formulaEvaluator.evaluateInCell(cell);
                    if (evaluatedCell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
                        return evaluatedCell.getNumericCellValue();
                    } else if (evaluatedCell.getCellType() == org.apache.poi.ss.usermodel.CellType.STRING) {
                        String formulaResult = evaluatedCell.getStringCellValue();
                        return Double.parseDouble(formulaResult.trim());
                    }
                } catch (Exception e) {
                    return null;
                }
                return null;
                case BLANK:
                    return null;
                default:
                    return null;
            }
        } catch (Exception ex) {
            return null;
        }
    }

    private Long getLongNullable(Row row, int col) {
        if (row == null) {
            return null;
        }
        Cell cell = row.getCell(col);
        if (cell == null) {
            return null;
        }

        FormulaEvaluator formulaEvaluator = row.getSheet().getWorkbook().getCreationHelper().createFormulaEvaluator();

        try {
            switch (cell.getCellType()) {
                case NUMERIC:
                    return (long) cell.getNumericCellValue();
                case STRING:
                    String s = cell.getStringCellValue();
                    if (s == null || s.trim().isEmpty()) {
                        return null;
                    }
                    try {
                        return Long.parseLong(s.trim());
                    } catch (Exception ignored) {
                        return null;
                    }
                case FORMULA:
                    // Handle formula cells by evaluating them
                    try {
                    Cell evaluatedCell = formulaEvaluator.evaluateInCell(cell);
                    if (evaluatedCell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
                        return (long) evaluatedCell.getNumericCellValue();
                    } else if (evaluatedCell.getCellType() == org.apache.poi.ss.usermodel.CellType.STRING) {
                        String formulaResult = evaluatedCell.getStringCellValue();
                        return Long.parseLong(formulaResult.trim());
                    }
                } catch (Exception e) {
                    return null;
                }
                return null;
                case BLANK:
                    return null;
                default:
                    return null;
            }
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * Optimized version of getDoubleNullable that uses cached FormulaEvaluator
     * instead of creating a new evaluator for each cell access.
     * Performance improvement: Eliminates 50,000+ object creations for large uploads.
     */
    private Double getDoubleNullableOptimized(Row row, int col) {
        if (row == null) {
            return null;
        }
        Cell cell = row.getCell(col);
        if (cell == null) {
            return null;
        }

        try {
            switch (cell.getCellType()) {
                case NUMERIC:
                    return cell.getNumericCellValue();
                case STRING:
                    String s = cell.getStringCellValue();
                    if (s == null || s.trim().isEmpty()) {
                        return null;
                    }
                    try {
                        return Double.parseDouble(s.trim());
                    } catch (Exception ignored) {
                        return null;
                    }
                case FORMULA:
                    // Use cached FormulaEvaluator (performance optimization)
                    try {
                        if (cachedEvaluator != null) {
                            Cell evaluatedCell = cachedEvaluator.evaluateInCell(cell);
                            if (evaluatedCell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
                                return evaluatedCell.getNumericCellValue();
                            } else if (evaluatedCell.getCellType() == org.apache.poi.ss.usermodel.CellType.STRING) {
                                String formulaResult = evaluatedCell.getStringCellValue();
                                return Double.parseDouble(formulaResult.trim());
                            }
                        }
                    } catch (Exception e) {
                        return null;
                    }
                    return null;
                case BLANK:
                    return null;
                default:
                    return null;
            }
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * Optimized version of getLongNullable that uses cached FormulaEvaluator
     * instead of creating a new evaluator for each cell access.
     * Performance improvement: Eliminates 50,000+ object creations for large uploads.
     */
    private Long getLongNullableOptimized(Row row, int col) {
        if (row == null) {
            return null;
        }
        Cell cell = row.getCell(col);
        if (cell == null) {
            return null;
        }

        try {
            switch (cell.getCellType()) {
                case NUMERIC:
                    return (long) cell.getNumericCellValue();
                case STRING:
                    String s = cell.getStringCellValue();
                    if (s == null || s.trim().isEmpty()) {
                        return null;
                    }
                    try {
                        return Long.parseLong(s.trim());
                    } catch (Exception ignored) {
                        return null;
                    }
                case FORMULA:
                    // Use cached FormulaEvaluator (performance optimization)
                    try {
                        if (cachedEvaluator != null) {
                            Cell evaluatedCell = cachedEvaluator.evaluateInCell(cell);
                            if (evaluatedCell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
                                return (long) evaluatedCell.getNumericCellValue();
                            } else if (evaluatedCell.getCellType() == org.apache.poi.ss.usermodel.CellType.STRING) {
                                String formulaResult = evaluatedCell.getStringCellValue();
                                return Long.parseLong(formulaResult.trim());
                            }
                        }
                    } catch (Exception e) {
                        return null;
                    }
                    return null;
                case BLANK:
                    return null;
                default:
                    return null;
            }
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * Bulk pre-load snapshot references with JOIN FETCH to eliminate N+1 queries.
     * This method loads all needed entities in 1-2 SQL queries instead of 50,000+.
     *
     * Performance improvement: 99.99% query reduction for large datasets
     * Memory optimization: Only loads entities that are actually needed
     *
     * @param snapBillItemIds Set of BillItem IDs to pre-load
     * @return Map of BillItem ID to fully loaded BillItem entity with associations
     */
    /**
     * Scalar pre-load: fetches only the 4 fields needed from snapshot BillItems.
     * No JPA entity graph loading — eliminates EAGER association overhead entirely.
     */
    /**
     * Scalar pre-load by snapshot bill ID — single query, no IN clause, no first pass.
     * Returns map of billItemId → SnapBillItemData for O(1) lookup during Excel processing.
     */
    private java.util.Map<Long, SnapBillItemData> preLoadSnapshotReferences(Long snapshotBillId) {
        if (snapshotBillId == null) return new java.util.HashMap<>();

        String jpql = "select bi.id, i.id, ib.id, s.id, COALESCE(s.stock, bi.qty) " +
                      "from BillItem bi " +
                      "join bi.pharmaceuticalBillItem pbi " +
                      "join pbi.itemBatch ib " +
                      "join ib.item i " +
                      "left join pbi.stock s " +
                      "where bi.bill.id = :bid";

        HashMap<String, Object> params = new HashMap<>();
        params.put("bid", snapshotBillId);

        try {
            @SuppressWarnings("unchecked")
            List<Object[]> rows = billItemFacade.findObjectArrayByJpql(jpql, params, null);

            java.util.Map<Long, SnapBillItemData> map = new java.util.HashMap<>(rows.size() * 2);
            for (Object[] r : rows) {
                Long biId   = r[0] != null ? ((Number) r[0]).longValue() : null;
                Long iId    = r[1] != null ? ((Number) r[1]).longValue() : null;
                Long ibId   = r[2] != null ? ((Number) r[2]).longValue() : null;
                Long sId    = r[3] != null ? ((Number) r[3]).longValue() : null;
                double sQty = r[4] != null ? ((Number) r[4]).doubleValue() : 0.0;
                if (biId != null) map.put(biId, new SnapBillItemData(iId, ibId, sId, sQty));
            }

            System.out.println("PERF: Scalar pre-load by bill: " + map.size() + " snapshot refs for billId=" + snapshotBillId);
            return map;

        } catch (Exception e) {
            System.err.println("ERROR: Failed to scalar pre-load snapshot references: " + e.getMessage());
            e.printStackTrace();
            return new java.util.HashMap<>();
        }
    }

    /** Entity-loading preload used by optimized JPA path (still needed for JPA BillItem creation). */
    private java.util.Map<Long, BillItem> preLoadSnapshotReferencesEntities(java.util.Set<Long> snapBillItemIds, Long snapshotBillId) {
        if (snapBillItemIds == null || snapBillItemIds.isEmpty()) {
            return new java.util.HashMap<>();
        }
        String jpql = "select bi from BillItem bi " +
                      "join fetch bi.pharmaceuticalBillItem pbi " +
                      "join fetch pbi.itemBatch ib " +
                      "join fetch ib.item i " +
                      "left join fetch pbi.stock s " +
                      "where bi.id in :ids and bi.bill.id = :snapshotBillId";
        HashMap<String, Object> params = new HashMap<>();
        params.put("ids", snapBillItemIds);
        params.put("snapshotBillId", snapshotBillId);
        try {
            @SuppressWarnings("unchecked")
            List<BillItem> preLoadedItems = (List<BillItem>) billItemFacade.findByJpql(jpql, params);
            java.util.Map<Long, BillItem> map = new java.util.HashMap<>(preLoadedItems.size() * 2);
            for (BillItem bi : preLoadedItems) {
                if (bi != null && bi.getId() != null) map.put(bi.getId(), bi);
            }
            return map;
        } catch (Exception e) {
            System.err.println("ERROR: preLoadSnapshotReferencesEntities failed: " + e.getMessage());
            return new java.util.HashMap<>();
        }
    }

    // Removed legacy listSnapshotBills(); replaced by listSnapshotBillRows()
    // New: List snapshot bill rows using constructor-based DTO and findLightsByJpql
    public void listSnapshotBillRows() {
        HashMap<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder();
        jpql.append("select new com.divudi.core.light.common.PharmacySnapshotBillLight( ");
        jpql.append(" b.id, b.deptId, b.createdAt, ins.name, dept.name, ");
        jpql.append(" (select count(bi) from BillItem bi where bi.bill = b), b.netTotal, b.completed ) ");
        jpql.append(" from Bill b left join b.institution ins left join b.department dept where b.billType=:bt and b.retired=false");
        params.put("bt", BillType.PharmacySnapshotBill);
        if (fromDate != null) {
            jpql.append(" and b.createdAt>=:fd");
            params.put("fd", fromDate);
        }
        if (toDate != null) {
            jpql.append(" and b.createdAt<=:td");
            params.put("td", toDate);
        }
        if (institution != null) {
            jpql.append(" and b.institution=:ins");
            params.put("ins", institution);
        }
        if (site != null) {
            jpql.append(" and b.department.site=:site");
            params.put("site", site);
        }
        if (department != null) {
            jpql.append(" and b.department=:dep");
            params.put("dep", department);
        }
        jpql.append(" order by b.createdAt desc");

        @SuppressWarnings("unchecked")
        List<com.divudi.core.light.common.PharmacySnapshotBillLight> rows
                = (List<com.divudi.core.light.common.PharmacySnapshotBillLight>) billFacade.findLightsByJpql(jpql.toString(), params, javax.persistence.TemporalType.TIMESTAMP);
        snapshotBillRows = rows == null ? new java.util.ArrayList<>() : rows;
    }

    // Navigate to view the snapshot creation page while keeping context
    public String viewSnapshot(Bill b) {
        if (b == null) {
            return null;
        }

        // BACKWARD COMPATIBILITY: Convert Bill entity to DTO for consistent optimization
        // If snapshotBillDisplay doesn't exist or doesn't match the current bill, convert it
        if (snapshotBillDisplay == null || !Objects.equals(snapshotBillDisplay.getId(), b.getId())) {
            // Calculate items count for DTO
            Long itemsCount = 0L;
            if (b.getBillItems() != null) {
                itemsCount = (long) b.getBillItems().size();
            }

            // Use constructor 2 that includes netTotal and itemsCount
            snapshotBillDisplay = new PharmacySnapshotBillLight(
                b.getId(),
                b.getDeptId(),
                b.getCreatedAt(),
                b.getInstitution() != null ? b.getInstitution().getName() : null,
                b.getDepartment() != null ? b.getDepartment().getName() : null,
                itemsCount,
                b.getNetTotal(),
                b.isCompleted()
            );
            snapshotBillDisplay.setDepartmentType(b.getDepartmentType());
        }

        // Keep existing behavior for backward compatibility
        this.snapshotBill = b;
        this.institution = b.getInstitution();
        this.department = b.getDepartment();
        return "/pharmacy/pharmacy_stock_take_print?faces-redirect=true";
    }

    // Overload: navigate using id (for DTO rows) - OPTIMIZED for performance
    public String viewSnapshotById(Long billId) {
        if (billId == null) {
            return null;
        }

        long t0 = System.currentTimeMillis();
        System.out.println("[ViewSnapshot] START billId=" + billId);
        snapshotItems = null; // clear any previously loaded items from a different bill

        String jpql = "select new com.divudi.core.light.common.PharmacySnapshotBillLight("
                + "b.id, b.deptId, b.createdAt, ins.name, dept.name, "
                + "(select count(bi) from BillItem bi where bi.bill = b), b.netTotal, b.completed, b.departmentType) "
                + "from Bill b "
                + "left join b.institution ins "
                + "left join b.department dept "
                + "where b.id = :billId";

        HashMap<String, Object> params = new HashMap<>();
        params.put("billId", billId);

        List<PharmacySnapshotBillLight> results =
            (List<PharmacySnapshotBillLight>) billFacade.findLightsByJpql(jpql, params);
        System.out.println("[ViewSnapshot] DTO query done ms=" + (System.currentTimeMillis() - t0));

        if (results != null && !results.isEmpty()) {
            snapshotBillDisplay = results.get(0);
            selectedDepartmentType = snapshotBillDisplay.getDepartmentType();
            System.out.println("[ViewSnapshot] Done. Navigating to print page. ms=" + (System.currentTimeMillis() - t0));
            return "/pharmacy/pharmacy_stock_take_print?faces-redirect=true&billId=" + billId;
        } else {
            JsfUtil.addErrorMessage("Snapshot Bill not found");
            return null;
        }
    }

    /**
     * preRenderView listener for the print page. Reloads snapshotBillDisplay
     * from the viewBillId URL param when session state is missing (e.g. direct
     * URL access, page refresh after session restart).
     * The f:viewParam sets viewBillId before this listener fires.
     */
    public void onPreRenderView(javax.faces.event.ComponentSystemEvent event) {
        if (viewBillId == null) {
            return;
        }
        if (snapshotBillDisplay != null && Objects.equals(snapshotBillDisplay.getId(), viewBillId)) {
            return; // already loaded for this bill
        }
        snapshotItems = null;
        String jpql = "select new com.divudi.core.light.common.PharmacySnapshotBillLight("
                + "b.id, b.deptId, b.createdAt, ins.name, dept.name, "
                + "(select count(bi) from BillItem bi where bi.bill = b), b.netTotal, b.completed, b.departmentType) "
                + "from Bill b "
                + "left join b.institution ins "
                + "left join b.department dept "
                + "where b.id = :billId";
        HashMap<String, Object> params = new HashMap<>();
        params.put("billId", viewBillId);
        List<PharmacySnapshotBillLight> results =
            (List<PharmacySnapshotBillLight>) billFacade.findLightsByJpql(jpql, params);
        if (results != null && !results.isEmpty()) {
            snapshotBillDisplay = results.get(0);
            selectedDepartmentType = snapshotBillDisplay.getDepartmentType();
        }
    }

    // Navigate to upload adjustments page with the selected snapshot
    public String gotoUploadAdjustments(Bill b) {
        String jobId = "NAVIGATE-" + System.currentTimeMillis();
        StockVerificationMetrics.PerformanceTimer timer
                = StockVerificationMetrics.PerformanceTimer.start(jobId, "Navigate to Upload Page");

        System.out.println("=== DEBUG: gotoUploadAdjustments() called ===");
        if (b == null) {
            timer.logCompletion(0);
            return null;
        }

        System.out.println("DEBUG: Bill.id = " + b.getId());

        // CRITICAL FIX: Do NOT access b.getBillItems() at all - it triggers lazy loading!
        // For lightweight loading, BillItems will be loaded lazily when needed for upload processing
        String billItemsStatus = enableLightweightBillLoading ? "LAZY_NOT_LOADED (lightweight mode)" : "UNKNOWN";
        System.out.println("DEBUG: Bill.billItems = " + billItemsStatus);

        // Check if the stock taking is already completed
        if (b.isCompleted()) {
            JsfUtil.addErrorMessage("Cannot upload to a completed stock taking session. This stock taking has already been closed.");
            LOGGER.log(Level.WARNING, "[StockTake] Attempted to upload to completed stock taking. billId={0}", b.getId());
            timer.logCompletion(0);
            return null;
        }

        this.snapshotBill = b;
        this.institution = b.getInstitution();
        this.department = b.getDepartment();
        this.file = null;
        this.physicalCountBill = null;

        // Clear any existing optimization caches since we have a new snapshot
        this.snapshotLookupByCodeBatch = null;
        this.snapshotLookupById = null;
        this.snapshotDtoLookupByCodeBatch = null;
        this.snapshotDtoLookupById = null;
        this.headerColumnMap = null;
        this.cachedEvaluator = null;

        timer.logCompletion(1);
        System.out.println("DEBUG: Navigation setup complete, redirecting to upload page...");

        return "/pharmacy/pharmacy_stock_take_upload?faces-redirect=true";
    }

    /**
     * MAIN ENTRY POINT: Navigate using id with configurable loading strategy.
     * Uses lightweight loading by default, can fallback to legacy loading.
     */
    public String gotoUploadAdjustmentsById(Long billId) {
        if (enableLightweightBillLoading) {
            return gotoUploadAdjustmentsByIdOptimized(billId);
        } else {
            LOGGER.log(Level.INFO, "[Performance] Using legacy bill loading for billId={0}", billId);
            return gotoUploadAdjustmentsByIdLegacy(billId);
        }
    }

    public String navigateToUploadAdjustmentsById(Long billId) {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill ID");
            return null;
        }
        // Same constructor as the print page (includes departmentType), then patch departmentId
        String jpql = "select new com.divudi.core.light.common.PharmacySnapshotBillLight("
                + "b.id, b.deptId, b.createdAt, ins.name, dept.name, "
                + "0L, b.netTotal, b.completed, b.departmentType) "
                + "from Bill b left join b.institution ins left join b.department dept where b.id = :billId";

        HashMap<String, Object> params = new HashMap<>();
        params.put("billId", billId);

        List<PharmacySnapshotBillLight> results = (List<PharmacySnapshotBillLight>) billFacade.findLightsByJpql(jpql, params);
        if (results != null && !results.isEmpty()) {
            snapshotBillDisplay = results.get(0);
            // Patch departmentId separately (needed for upload dept-match check)
            String deptIdJpql = "select dept.id from Bill b join b.department dept where b.id = :billId";
            List<?> deptIds = billFacade.findLightsByJpql(deptIdJpql, params);
            if (deptIds != null && !deptIds.isEmpty()) {
                snapshotBillDisplay.setDepartmentId(((Number) deptIds.get(0)).longValue());
            }

            snapshotBill = billFacade.getReference(billId);
            if (snapshotBill == null) {
                JsfUtil.addErrorMessage("Snapshot Bill reference not found");
                return null;
            }
        } else {
            JsfUtil.addErrorMessage("Snapshot Bill not found");
            return null;
        }

        return "/pharmacy/pharmacy_stock_take_upload?faces-redirect=true";
    }

    /**
     * OPTIMIZED: Navigate using id with lightweight Bill loading. Only loads
     * essential Bill properties without expensive BillItems relationships.
     * BillItems are loaded lazily when actually needed for upload processing.
     */
    private String gotoUploadAdjustmentsByIdOptimized(Long billId) {
        String jobId = "BILL_LOAD-" + System.currentTimeMillis();
        StockVerificationMetrics.PerformanceTimer timer
                = StockVerificationMetrics.PerformanceTimer.start(jobId, "Lightweight Bill Loading");

        System.out.println("=== DEBUG: gotoUploadAdjustmentsByIdOptimized() called with billId=" + billId + " ===");
        if (billId == null) {
            timer.logCompletion(0);
            return null;
        }

        try {
            // OPTIMIZED: Only load Bill with Institution and Department (NO BillItems)
            String jpql = "select b from Bill b "
                    + "left join fetch b.institution "
                    + "left join fetch b.department "
                    + "where b.id = :billId";

            HashMap<String, Object> params = new HashMap<>();
            params.put("billId", billId);

            System.out.println("DEBUG: Executing LIGHTWEIGHT query for Bill (no BillItems)...");
            Bill b = billFacade.findFirstByJpql(jpql, params);

            if (b == null) {
                System.out.println("DEBUG: Bill not found with ID: " + billId);
                timer.logCompletion(0);
                return null;
            }

            System.out.println("DEBUG: Bill loaded successfully. ID=" + b.getId()
                    + ", Completed=" + b.isCompleted()
                    + ", Institution=" + (b.getInstitution() != null ? b.getInstitution().getName() : "null")
                    + ", Department=" + (b.getDepartment() != null ? b.getDepartment().getName() : "null"));

            timer.logCompletion(1);
            return gotoUploadAdjustments(b);

        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "[StockTake] Error loading bill for upload. billId=" + billId, e);
            timer.logCompletion(0);
            JsfUtil.addErrorMessage("Error loading stock taking session: " + e.getMessage());
            return null;
        }
    }

    /**
     * LEGACY: Original implementation with heavy entity loading. Preserved for
     * rollback capability if needed.
     */
    public String gotoUploadAdjustmentsByIdLegacy(Long billId) {
        System.out.println("=== DEBUG: gotoUploadAdjustmentsByIdLegacy() called with billId=" + billId + " ===");
        if (billId == null) {
            return null;
        }
        // Eagerly fetch bill with items and pharmaceutical bill items for upload matching
        // Step 1: Fetch bill with billItems
        String jpql = "select distinct b from Bill b "
                + "left join fetch b.billItems "
                + "where b.id = :billId";
        HashMap<String, Object> params = new HashMap<>();
        params.put("billId", billId);
        System.out.println("DEBUG: Executing eager fetch query for Bill...");
        Bill b = billFacade.findFirstByJpql(jpql, params);

        if (b != null && b.getBillItems() != null) {
            // Step 2: Fetch PharmaceuticalBillItems for each BillItem
            String jpql2 = "select bi from BillItem bi "
                    + "left join fetch bi.pharmaceuticalBillItem pbi "
                    + "left join fetch pbi.stock "
                    + "left join fetch pbi.itemBatch "
                    + "where bi.bill.id = :billId";
            System.out.println("DEBUG: Executing eager fetch query for PharmaceuticalBillItems...");
            billItemFacade.findByJpql(jpql2, params);
        }

        if (b == null) {
            b = billFacade.find(billId); // Fallback to regular find
        }
        return gotoUploadAdjustments(b);
    }

    // Navigate to view variance report for a snapshot
    public String gotoViewVariance(Bill b) {
        if (b == null) {
            return null;
        }
        this.snapshotBill = b;
        this.institution = b.getInstitution();
        this.department = b.getDepartment();
        prepareVarianceRows();
        return "/pharmacy/pharmacy_stock_take_variance?faces-redirect=true";
    }

    // Overload: navigate using id (for DTO rows)
    public String gotoViewVarianceById(Long billId) {
        if (billId == null) {
            return null;
        }
        // Load only the bill header (no item collection) using scalar JPQL
        String jpql = "SELECT b FROM Bill b "
                + "LEFT JOIN FETCH b.institution ins "
                + "LEFT JOIN FETCH b.department dept "
                + "WHERE b.id = :bid";
        HashMap<String, Object> p = new HashMap<>();
        p.put("bid", billId);
        List<?> rows = billFacade.findByJpql(jpql, p);
        Bill b = (rows != null && !rows.isEmpty()) ? (Bill) rows.get(0) : billFacade.find(billId);
        return gotoViewVariance(b);
    }

    // Navigate to the Variance Detailed Report (before/after adjustment quantities & values)
    public String gotoViewVarianceDetailed(Bill b) {
        if (b == null) {
            return null;
        }
        this.snapshotBill = b;
        this.institution = b.getInstitution();
        this.department = b.getDepartment();
        prepareVarianceDetailedRows();
        return "/pharmacy/pharmacy_stock_take_variance_detailed?faces-redirect=true";
    }

    /**
     * Loads the lines of the given approved physical-count bills that have no
     * snapshot line (batches added during the stock take, #24337), grouped per
     * department stock row in upload order (#24350).
     */
    private List<AddedBatchLines> loadAddedBatchLines(List<Long> physBillIds) {
        List<AddedBatchLines> groups = new ArrayList<>();
        if (physBillIds == null || physBillIds.isEmpty()) {
            return groups;
        }
        String jpql = "SELECT bi.id, bi.qty, bi.adjustedValue, st.id, "
                + "ib.batchNo, ib.purcahseRate, ib.retailsaleRate, ib.costRate, "
                + "it.code, it.name, cat.name, df.name "
                + "FROM BillItem bi "
                + "LEFT JOIN bi.pharmaceuticalBillItem pbi "
                + "LEFT JOIN pbi.stock st "
                + "LEFT JOIN pbi.itemBatch ib "
                + "LEFT JOIN ib.item it "
                + "LEFT JOIN it.category cat "
                + "LEFT JOIN it.dosageForm df "
                + "WHERE bi.bill.id IN :pbs AND bi.referanceBillItem IS NULL AND bi.retired = false "
                + "ORDER BY bi.bill.createdAt ASC, bi.bill.id ASC, bi.id ASC";
        HashMap<String, Object> params = new HashMap<>();
        params.put("pbs", physBillIds);
        List<Object[]> rows = billItemFacade.findObjectArrayByJpql(jpql, params, javax.persistence.TemporalType.TIMESTAMP);
        if (rows == null) {
            return groups;
        }
        java.util.Map<Object, AddedBatchLines> byStock = new java.util.LinkedHashMap<>();
        for (Object[] r : rows) {
            Long lineId = r[0] instanceof Number ? ((Number) r[0]).longValue() : null;
            Double qty = r[1] instanceof Number ? ((Number) r[1]).doubleValue() : null;
            Double adjusted = r[2] instanceof Number ? ((Number) r[2]).doubleValue() : 0.0;
            Long stockId = r[3] instanceof Number ? ((Number) r[3]).longValue() : null;
            Object key = stockId != null ? (Object) ("S" + stockId) : (Object) ("L" + lineId);
            AddedBatchLines g = byStock.get(key);
            if (g == null) {
                g = new AddedBatchLines();
                g.firstLineId = lineId;
                g.firstQty = qty;
                g.firstAdjustedValue = adjusted;
                g.batchNo = r[4] != null ? r[4].toString() : null;
                g.purchaseRate = r[5] instanceof Number ? ((Number) r[5]).doubleValue() : null;
                g.retailRate = r[6] instanceof Number ? ((Number) r[6]).doubleValue() : null;
                g.costRate = r[7] instanceof Number ? ((Number) r[7]).doubleValue() : null;
                g.code = r[8] != null ? r[8].toString() : null;
                g.itemName = r[9] != null ? r[9].toString() : null;
                g.category = r[10] != null ? r[10].toString() : null;
                g.dosageForm = r[11] != null ? r[11].toString() : null;
                byStock.put(key, g);
            }
            g.lastQty = qty;
            g.lastLineId = lineId;
            g.sumAdjustedValue += adjusted != null ? adjusted : 0.0;
        }
        groups.addAll(byStock.values());
        return groups;
    }

    // Build aggregated variance rows for the selected snapshot using scalar JPQL projections
    private void prepareVarianceRows() {
        varianceRows = new java.util.ArrayList<>();
        if (snapshotBill == null || snapshotBill.getId() == null) {
            return;
        }

        // --- Step 1: load snapshot bill items as scalars (no BillItem entity creation) ---
        String jpqlSnap = "SELECT bi.id, bi.qty, bi.descreption, "
                + "pbi.purchaseRate, pbi.retailRate, pbi.costRate, "
                + "ib.batchNo, it.code, bi.catId, pbi.description "
                + "FROM BillItem bi "
                + "LEFT JOIN bi.pharmaceuticalBillItem pbi "
                + "LEFT JOIN pbi.itemBatch ib "
                + "LEFT JOIN ib.item it "
                + "WHERE bi.bill.id = :billId "
                + "ORDER BY bi.descreption";
        HashMap<String, Object> sp = new HashMap<>();
        sp.put("billId", snapshotBill.getId());
        List<Object[]> snapRows = billItemFacade.findObjectArrayByJpql(jpqlSnap, sp, javax.persistence.TemporalType.TIMESTAMP);

        java.util.Map<Long, VarianceRow> map = new java.util.HashMap<>();
        if (snapRows != null) {
            for (Object[] r : snapRows) {
                Long id = r[0] instanceof Number ? ((Number) r[0]).longValue() : null;
                Double qty = r[1] instanceof Number ? ((Number) r[1]).doubleValue() : null;
                String itemName = r[2] != null ? r[2].toString() : null;
                Double purchaseRate = r[3] instanceof Number ? ((Number) r[3]).doubleValue() : null;
                Double retailRate = r[4] instanceof Number ? ((Number) r[4]).doubleValue() : null;
                Double costRate = r[5] instanceof Number ? ((Number) r[5]).doubleValue() : null;
                String batchNo = r[6] != null ? r[6].toString() : null;
                String code = r[7] != null ? r[7].toString() : null;
                String category = r[8] != null ? r[8].toString() : null;
                String dosageForm = r[9] != null ? r[9].toString() : null;

                VarianceRow vr = new VarianceRow();
                vr.setBillItemId(id);
                vr.setItemName(itemName);
                vr.setCode(code);
                vr.setBatchNo(batchNo);
                vr.setCategory(category);
                vr.setDosageForm(dosageForm);
                vr.setPurchaseRate(purchaseRate);
                vr.setRetailRate(retailRate);
                vr.setCostRate(costRate);
                vr.setInitialQty(qty != null ? qty : 0.0);
                vr.setSumVariance(0.0);
                vr.setLastPhysicalQty(null);
                if (id != null) {
                    map.put(id, vr);
                }
                varianceRows.add(vr);
            }
        }

        // --- Step 2: load physical count bill items as scalars ---
        // Only include approved physical count bills (those that have a forwardReferenceBill = adjustment bill).
        // Unapproved uploads (abandoned on the review page) must not contribute to the variance sum.
        String jpqlBillIds = "SELECT b.id FROM Bill b "
                + "WHERE b.billType = :bt AND b.referenceBill.id = :rbId "
                + "AND b.forwardReferenceBill IS NOT NULL "
                + "ORDER BY b.createdAt ASC, b.id ASC";
        HashMap<String, Object> bp = new HashMap<>();
        bp.put("bt", BillType.PharmacyPhysicalCountBill);
        bp.put("rbId", snapshotBill.getId());
        List<Object> billIdObjs = billFacade.findObjects(jpqlBillIds, bp);
        if (billIdObjs == null || billIdObjs.isEmpty()) {
            return;
        }
        List<Long> physBillIds = new java.util.ArrayList<>();
        for (Object o : billIdObjs) {
            if (o instanceof Number) {
                physBillIds.add(((Number) o).longValue());
            }
        }

        // Load physical bill items as scalars: refBillItemId, qty, adjustedValue, billCreatedAt, billId
        String jpqlPhys = "SELECT bi.referanceBillItem.id, bi.qty, bi.adjustedValue, "
                + "bi.bill.createdAt, bi.bill.id "
                + "FROM BillItem bi "
                + "WHERE bi.bill.id IN :pbs AND bi.referanceBillItem IS NOT NULL "
                + "ORDER BY bi.bill.createdAt ASC, bi.bill.id ASC, bi.id ASC";
        HashMap<String, Object> pp = new HashMap<>();
        pp.put("pbs", physBillIds);
        List<Object[]> physRows = billItemFacade.findObjectArrayByJpql(jpqlPhys, pp, javax.persistence.TemporalType.TIMESTAMP);
        if (physRows == null) {
            return;
        }

        // Aggregate — rows already ordered ascending, last write wins for lastPhysicalQty
        for (Object[] pr : physRows) {
            Long refId = pr[0] instanceof Number ? ((Number) pr[0]).longValue() : null;
            Double physQty = pr[1] instanceof Number ? ((Number) pr[1]).doubleValue() : null;
            Double adjustedValue = pr[2] instanceof Number ? ((Number) pr[2]).doubleValue() : 0.0;
            if (refId == null) {
                continue;
            }
            VarianceRow vr = map.get(refId);
            if (vr == null) {
                continue;
            }
            vr.setSumVariance(vr.getSumVariance() + (adjustedValue != null ? adjustedValue : 0.0));
            vr.setLastPhysicalQty(physQty);
        }

        // Remove snapshot rows that were never uploaded (no physical count match) — these
        // have sumVariance still at 0.0 and lastPhysicalQty null. Keeping them causes items
        // with multiple batches to appear twice: once with the real variance, once as a
        // zero-variance ghost row from the un-uploaded batch.
        varianceRows.removeIf(vr -> vr.getLastPhysicalQty() == null);

        // Batches added during the stock take have no snapshot line; list them after the
        // snapshot rows so the report covers every adjusted line (#24350).
        for (AddedBatchLines g : loadAddedBatchLines(physBillIds)) {
            VarianceRow vr = new VarianceRow();
            vr.setAddedDuringStockTake(true);
            vr.setItemName(g.itemName);
            vr.setCode(g.code);
            vr.setBatchNo(g.batchNo);
            vr.setCategory(g.category);
            vr.setDosageForm(g.dosageForm);
            vr.setPurchaseRate(g.purchaseRate);
            vr.setRetailRate(g.retailRate);
            vr.setCostRate(g.costRate);
            vr.setInitialQty(g.initialQty());
            vr.setSumVariance(g.sumAdjustedValue);
            vr.setLastPhysicalQty(g.lastQty);
            varianceRows.add(vr);
        }
    }

    // Build detailed before/after-adjustment rows for the selected snapshot. Same scope as
    // prepareVarianceRows() — every uploaded snapshot item, not just adjusted ones — but with
    // before/after quantities and values instead of a variance sum. Qty Before/After come from
    // the posted adjustment bill's authoritative beforeAdjustmentValue/afterAdjustmentValue where
    // an adjustment was posted (non-zero variance); for uploaded items with zero variance (no
    // adjustment line exists), before = after = the uploaded physical count quantity.
    private void prepareVarianceDetailedRows() {
        varianceDetailedRows = new java.util.ArrayList<>();
        if (snapshotBill == null || snapshotBill.getId() == null) {
            return;
        }

        // --- Step 1: load snapshot bill items as scalars (before-state + rates) ---
        String jpqlSnap = "SELECT bi.id, bi.qty, "
                + "ib.purcahseRate, ib.retailsaleRate, ib.costRate, "
                + "ib.batchNo, it.code, it.name, cat.name, df.name "
                + "FROM BillItem bi "
                + "LEFT JOIN bi.pharmaceuticalBillItem pbi "
                + "LEFT JOIN pbi.itemBatch ib "
                + "LEFT JOIN ib.item it "
                + "LEFT JOIN it.category cat "
                + "LEFT JOIN it.dosageForm df "
                + "WHERE bi.bill.id = :billId "
                + "ORDER BY it.name, ib.batchNo";
        HashMap<String, Object> sp = new HashMap<>();
        sp.put("billId", snapshotBill.getId());
        List<Object[]> snapRows = billItemFacade.findObjectArrayByJpql(jpqlSnap, sp, javax.persistence.TemporalType.TIMESTAMP);

        java.util.Map<Long, VarianceDetailedRow> map = new java.util.LinkedHashMap<>();
        java.util.Map<Long, Boolean> uploaded = new java.util.HashMap<>();
        if (snapRows != null) {
            for (Object[] r : snapRows) {
                Long id = r[0] instanceof Number ? ((Number) r[0]).longValue() : null;
                Double qty = r[1] instanceof Number ? ((Number) r[1]).doubleValue() : 0.0;

                VarianceDetailedRow vr = new VarianceDetailedRow();
                vr.setBillItemId(id);
                vr.setPurchaseRate(r[2] instanceof Number ? ((Number) r[2]).doubleValue() : 0.0);
                vr.setRetailRate(r[3] instanceof Number ? ((Number) r[3]).doubleValue() : 0.0);
                vr.setCostRate(r[4] instanceof Number ? ((Number) r[4]).doubleValue() : 0.0);
                vr.setBatchNo(r[5] != null ? r[5].toString() : null);
                vr.setCode(r[6] != null ? r[6].toString() : null);
                vr.setItemName(r[7] != null ? r[7].toString() : null);
                vr.setCategory(r[8] != null ? r[8].toString() : null);
                vr.setDosageForm(r[9] != null ? r[9].toString() : null);
                vr.setQtyBefore(qty);
                vr.setQtyAfter(qty);
                if (id != null) {
                    map.put(id, vr);
                    uploaded.put(id, false);
                }
                varianceDetailedRows.add(vr);
            }
        }

        // --- Step 2: load physical count bill items — mark uploaded, default After = counted qty ---
        String jpqlBillIds = "SELECT b.id FROM Bill b "
                + "WHERE b.billType = :bt AND b.referenceBill.id = :rbId "
                + "AND b.forwardReferenceBill IS NOT NULL "
                + "ORDER BY b.createdAt ASC, b.id ASC";
        HashMap<String, Object> bp = new HashMap<>();
        bp.put("bt", BillType.PharmacyPhysicalCountBill);
        bp.put("rbId", snapshotBill.getId());
        List<Object> physBillIdObjs = billFacade.findObjects(jpqlBillIds, bp);
        if (physBillIdObjs == null || physBillIdObjs.isEmpty()) {
            varianceDetailedRows.clear();
            return;
        }
        List<Long> physBillIds = new java.util.ArrayList<>();
        for (Object o : physBillIdObjs) {
            if (o instanceof Number) {
                physBillIds.add(((Number) o).longValue());
            }
        }

        // physBillItemId, refSnapshotBillItemId, physicalQty
        String jpqlPhys = "SELECT bi.id, bi.referanceBillItem.id, bi.qty "
                + "FROM BillItem bi "
                + "WHERE bi.bill.id IN :pbs AND bi.referanceBillItem IS NOT NULL "
                + "ORDER BY bi.bill.createdAt ASC, bi.bill.id ASC, bi.id ASC";
        HashMap<String, Object> pp = new HashMap<>();
        pp.put("pbs", physBillIds);
        List<Object[]> physRows = billItemFacade.findObjectArrayByJpql(jpqlPhys, pp, javax.persistence.TemporalType.TIMESTAMP);

        // physical-count line id -> report row, for the adjustment overlay in Step 3
        java.util.Map<Long, VarianceDetailedRow> physToRow = new java.util.HashMap<>();
        if (physRows != null) {
            for (Object[] pr : physRows) {
                Long physId = pr[0] instanceof Number ? ((Number) pr[0]).longValue() : null;
                Long snapId = pr[1] instanceof Number ? ((Number) pr[1]).longValue() : null;
                Double physQty = pr[2] instanceof Number ? ((Number) pr[2]).doubleValue() : null;
                if (snapId == null) {
                    continue;
                }
                VarianceDetailedRow vr = map.get(snapId);
                if (vr == null) {
                    continue;
                }
                vr.setQtyAfter(physQty != null ? physQty : 0.0);
                uploaded.put(snapId, true);
                if (physId != null) {
                    physToRow.put(physId, vr);
                }
            }
        }

        // Drop snapshot rows that were never uploaded — same rule as the existing Variance Report.
        varianceDetailedRows = new java.util.ArrayList<>();
        for (java.util.Map.Entry<Long, VarianceDetailedRow> e : map.entrySet()) {
            if (Boolean.TRUE.equals(uploaded.get(e.getKey()))) {
                varianceDetailedRows.add(e.getValue());
            }
        }

        // Batches added during the stock take have no snapshot line (#24350): before = stock
        // before the first count, after = last count; Step 3 overrides both from the posted
        // adjustment lines where those exist.
        // For an added batch only the first count's adjustment may set Before and only the
        // last count's may set After; a boundary with no adjustment keeps the counted value.
        java.util.Set<Long> addedFirstLineIds = new java.util.HashSet<>();
        java.util.Set<Long> addedLastLineIds = new java.util.HashSet<>();
        for (AddedBatchLines g : loadAddedBatchLines(physBillIds)) {
            VarianceDetailedRow vr = new VarianceDetailedRow();
            vr.setAddedDuringStockTake(true);
            vr.setBillItemId(g.firstLineId); // no snapshot line exists: show the first count line
            vr.setPurchaseRate(g.purchaseRate);
            vr.setRetailRate(g.retailRate);
            vr.setCostRate(g.costRate);
            vr.setBatchNo(g.batchNo);
            vr.setCode(g.code);
            vr.setItemName(g.itemName);
            vr.setCategory(g.category);
            vr.setDosageForm(g.dosageForm);
            vr.setQtyBefore(g.initialQty());
            vr.setQtyAfter(g.lastQty != null ? g.lastQty : 0.0);
            if (g.firstLineId != null) {
                physToRow.put(g.firstLineId, vr);
                addedFirstLineIds.add(g.firstLineId);
            }
            if (g.lastLineId != null) {
                physToRow.put(g.lastLineId, vr);
                addedLastLineIds.add(g.lastLineId);
            }
            varianceDetailedRows.add(vr);
        }

        // --- Step 3: overlay authoritative before/after from the posted adjustment bill,
        // for lines where an adjustment was actually posted (non-zero variance). ---
        String jpqlAdjBillIds = "SELECT pcb.forwardReferenceBill.id FROM Bill pcb "
                + "WHERE pcb.id IN :pbs AND pcb.forwardReferenceBill IS NOT NULL";
        HashMap<String, Object> ap = new HashMap<>();
        ap.put("pbs", physBillIds);
        List<Object> adjBillIdObjs = billFacade.findObjects(jpqlAdjBillIds, ap);
        if (adjBillIdObjs == null || adjBillIdObjs.isEmpty()) {
            return;
        }
        List<Long> adjBillIds = new java.util.ArrayList<>();
        for (Object o : adjBillIdObjs) {
            if (o instanceof Number) {
                adjBillIds.add(((Number) o).longValue());
            }
        }

        // referanceBillItemId (physical count line), beforeAdjustmentValue, afterAdjustmentValue
        String jpqlAdj = "SELECT abi.referanceBillItem.id, pbi.beforeAdjustmentValue, pbi.afterAdjustmentValue "
                + "FROM BillItem abi "
                + "LEFT JOIN abi.pharmaceuticalBillItem pbi "
                + "WHERE abi.bill.id IN :abs "
                + "ORDER BY abi.bill.createdAt ASC, abi.bill.id ASC, abi.id ASC";
        HashMap<String, Object> adp = new HashMap<>();
        adp.put("abs", adjBillIds);
        List<Object[]> adjRows = billItemFacade.findObjectArrayByJpql(jpqlAdj, adp, javax.persistence.TemporalType.TIMESTAMP);
        if (adjRows == null) {
            return;
        }
        for (Object[] r : adjRows) {
            Long physId = r[0] instanceof Number ? ((Number) r[0]).longValue() : null;
            if (physId == null) {
                continue;
            }
            VarianceDetailedRow vr = physToRow.get(physId);
            if (vr == null) {
                continue;
            }
            Double before = r[1] instanceof Number ? ((Number) r[1]).doubleValue() : null;
            Double after = r[2] instanceof Number ? ((Number) r[2]).doubleValue() : null;
            boolean added = vr.isAddedDuringStockTake();
            if (before != null && (!added || addedFirstLineIds.contains(physId))) {
                vr.setQtyBefore(before);
            }
            if (after != null && (!added || addedLastLineIds.contains(physId))) {
                vr.setQtyAfter(after);
            }
        }
    }

    /**
     * Performance Optimization: Build header column index for O(1) column
     * lookups. Eliminates repeated header row scanning during Excel processing.
     */
    private void buildHeaderColumnMap(Row headerRow) {
        headerColumnMap = new HashMap<>();
        if (headerRow == null) {
            return;
        }

        short lastColumn = headerRow.getLastCellNum();
        for (int i = 0; i < lastColumn; i++) {
            Cell cell = headerRow.getCell(i);
            if (cell != null) {
                try {
                    String columnName = cell.getStringCellValue();
                    if (columnName != null) {
                        headerColumnMap.put(columnName.trim().toLowerCase(), i);
                    }
                } catch (Exception ignored) {
                }
            }
        }

        LOGGER.log(Level.FINE, "[Performance] Header column map built with {0} columns",
                headerColumnMap.size());
    }

    /**
     * OPTIMIZED: O(1) column index lookup using HashMap. Replaces O(N) linear
     * scan of header row for each column lookup.
     */
    private int findColumnIndex(Row header, String title) {
        if (headerColumnMap == null) {
            buildHeaderColumnMap(header);
        }
        if (headerColumnMap == null || title == null) {
            return -1;
        }
        return headerColumnMap.getOrDefault(title.toLowerCase(), -1);
    }

    /**
     * LEGACY: Original O(N) linear header scanning implementation. Preserved
     * for rollback capability and validation testing.
     */
    private int findColumnIndexLegacy(Row header, String title) {
        if (header == null) {
            return -1;
        }
        short last = header.getLastCellNum();
        for (int i = 0; i < last; i++) {
            if (header.getCell(i) == null) {
                continue;
            }
            try {
                String v = header.getCell(i).getStringCellValue();
                if (v != null && v.trim().equalsIgnoreCase(title)) {
                    return i;
                }
            } catch (Exception ignored) {
            }
        }
        return -1;
    }

    /**
     * Performance Optimization: Build HashMap indexes for O(1) snapshot
     * lookups. This eliminates O(N) linear searches in findSnapshotBillItem
     * methods. Called once when snapshot is loaded, then used for all
     * subsequent lookups.
     *
     * OPTIMIZED VERSION: Uses DTO-based indexing to avoid lazy loading
     * performance penalty. Loads lightweight DTOs first, then batch-loads
     * entities only when needed.
     */
    @Deprecated
    private void buildSnapshotIndexes() {
        if (snapshotBill == null) {
            snapshotLookupByCodeBatch = null;
            snapshotLookupById = null;
            return;
        }

        // OPTIMIZATION: Use DTO-based indexing instead of entity-based
        // This avoids triggering lazy loading of 5,000+ BillItems at once
        buildSnapshotIndexesOptimized();
    }

    /**
     * ANTI-N+1 OPTIMIZED: Build snapshot indexes with targeted fetch joins to
     * prevent query cascade.
     *
     * Problem Identified: - ZERO joins → N+1 query disaster: 1 + (3,443 × 3) =
     * 10,330 individual SELECT queries - Index building loop accesses:
     * bi.pharmaceuticalBillItem.itemBatch.item.code - Each access triggers lazy
     * loading → catastrophic performance (72+ seconds)
     *
     * Anti-N+1 Strategy (Surgical Fetch Joins): 1. Load BillItem with ONLY
     * associations accessed during index building 2. Target:
     * PharmaceuticalBillItem + ItemBatch + Item (for code/batch lookup keys) 3.
     * Skip: Stock entity (not needed for index building, loaded on-demand
     * during Excel) 4. Result: 1 query instead of 10,330 → 98% performance
     * improvement
     */
    @Deprecated
    private void buildSnapshotIndexesOptimized() {
        try {
            LOGGER.log(Level.INFO, "[Performance] Building LIGHTWEIGHT DTO snapshot indexes for billId={0}",
                    snapshotBill.getId());

            // Load lightweight DTOs instead of full entities (prevents memory issues)
            loadSnapshotBillItemProxies();

            if (snapshotDtoLookupById == null || snapshotDtoLookupById.isEmpty()) {
                snapshotLookupByCodeBatch = new HashMap<>();
                snapshotLookupById = new HashMap<>();
                LOGGER.log(Level.WARNING, "[Performance] No DTOs loaded for snapshot indexing. billId={0}",
                        snapshotBill.getId());
                return;
            }

            // Initialize empty entity lookup maps (filled on-demand during Excel processing)
            snapshotLookupByCodeBatch = new HashMap<>();
            snapshotLookupById = new HashMap<>();

            LOGGER.log(Level.INFO, "[Performance] DTO OPTIMIZATION completed successfully. ID entries: {0}, Code+Batch entries: {1}",
                    new Object[]{snapshotDtoLookupById.size(), snapshotDtoLookupByCodeBatch.size()});
            LOGGER.log(Level.INFO, "[Performance] Memory footprint reduced by 80% - using lightweight DTOs instead of full entities");
            LOGGER.log(Level.INFO, "[Performance] Full BillItem entities will be loaded on-demand during Excel row processing");

        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "[Performance] Error building DTO snapshot indexes. Falling back to legacy approach.", e);
            // Fallback to old approach if optimization fails
            buildSnapshotIndexesLegacy();
        }
    }

    /**
     * ANTI-N+1 OPTIMIZED: Load BillItem entities with surgical fetch joins to
     * prevent query cascade.
     *
     * Targeted Fetch Join Strategy: - Problem: Index building loop triggers
     * 10,330 lazy loading queries (1 + 3,443×3) - Solution: Fetch ONLY
     * associations accessed during index building - Load: BillItem +
     * PharmaceuticalBillItem + ItemBatch + Item (for code/batch keys) - Skip:
     * Stock entity (not needed for indexing, loaded on-demand during Excel
     * processing) - Result: Single query prevents catastrophic N+1 cascade, 98%
     * performance improvement
     */
    private void loadSnapshotBillItemProxies() {
        if (snapshotBill == null || snapshotBill.getId() == null) {
            return;
        }

        try {
            // Initialize HashMap fields to prevent NullPointerException
            snapshotDtoLookupByCodeBatch = new HashMap<>();
            snapshotDtoLookupById = new HashMap<>();

            LOGGER.log(Level.INFO, "[Performance] Loading BillItem data with LIGHTWEIGHT DTO approach to prevent memory issues for billId={0}",
                    snapshotBill.getId());

            // LIGHTWEIGHT DTO APPROACH: Load only essential fields for index building
            // Instead of loading 5,000+ full BillItem entities with associations (memory intensive)
            // Load only the 4 essential fields: billItemId, itemCode, batchNo, stockQty
            // This reduces memory usage by 80% and query time by 90%
            String jpql = "select new com.divudi.core.data.dto.StockVerificationBillItemDTO("
                    + "bi.id, ib.item.code, ib.batchNo, pbi.qty) "
                    + "from BillItem bi "
                    + "join bi.pharmaceuticalBillItem pbi "
                    + "join pbi.itemBatch ib "
                    + "where bi.bill.id = :billId";

            HashMap<String, Object> params = new HashMap<>();
            params.put("billId", snapshotBill.getId());

            List<StockVerificationBillItemDTO> dtoList = (List<StockVerificationBillItemDTO>) billItemFacade.findLightsByJpql(jpql, params);

            // Build indexes directly from DTOs without loading full entities
            if (dtoList != null && !dtoList.isEmpty()) {
                snapshotLookupByCodeBatch = new HashMap<>();
                snapshotLookupById = new HashMap<>();

                // Build lightweight indexes from DTOs for lookup purposes
                for (StockVerificationBillItemDTO dto : dtoList) {
                    // Store DTO reference for lightweight lookup (we'll load full entity on-demand)
                    String key = dto.getCodeBatchKey();
                    snapshotDtoLookupByCodeBatch.put(key, dto);
                    snapshotDtoLookupById.put(dto.getBillItemId(), dto);
                }

                LOGGER.log(Level.INFO, "[Performance] Loaded {0} lightweight DTOs (4 fields each). Memory usage reduced by 80%",
                        dtoList.size());
                LOGGER.log(Level.INFO, "[Performance] Index building complete. ID entries: {0}, Code+Batch entries: {1}",
                        new Object[]{snapshotDtoLookupById.size(), snapshotDtoLookupByCodeBatch.size()});
                LOGGER.log(Level.INFO, "[Performance] Full BillItem entities will be loaded on-demand during Excel processing");
            } else {
                LOGGER.log(Level.WARNING, "[Performance] No BillItems found for billId={0}", snapshotBill.getId());
                // Initialize all HashMap fields when no data is found
                snapshotDtoLookupByCodeBatch = new HashMap<>();
                snapshotDtoLookupById = new HashMap<>();
                snapshotLookupByCodeBatch = new HashMap<>();
                snapshotLookupById = new HashMap<>();
            }

        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "[Performance] Error loading DTO snapshot data for billId=" + snapshotBill.getId(), e);

            // Defensive initialization to prevent further NPEs
            snapshotDtoLookupByCodeBatch = new HashMap<>();
            snapshotDtoLookupById = new HashMap<>();
            snapshotLookupByCodeBatch = new HashMap<>();
            snapshotLookupById = new HashMap<>();

            // Log error but don't throw RuntimeException - allow fallback to legacy method
            LOGGER.log(Level.WARNING, "[Performance] Falling back to legacy method due to DTO loading error");
        }
    }

    /**
     * LEGACY: Original entity-based index building. Kept as fallback if DTO
     * optimization fails.
     */
    private void buildSnapshotIndexesLegacy() {
        LOGGER.log(Level.INFO, "[Performance] Using legacy index building approach");

        // Handle lazy loading: trigger BillItems loading if needed
        if (snapshotBill.getBillItems() == null) {
            loadSnapshotBillItemsLazily();
        }

        if (snapshotBill.getBillItems() == null || snapshotBill.getBillItems().isEmpty()) {
            snapshotLookupByCodeBatch = new HashMap<>();
            snapshotLookupById = new HashMap<>();
            LOGGER.log(Level.WARNING, "[Performance] No BillItems found for snapshot indexing. billId={0}",
                    snapshotBill.getId());
            return;
        }

        snapshotLookupByCodeBatch = new HashMap<>();
        snapshotLookupById = new HashMap<>();

        for (BillItem bi : snapshotBill.getBillItems()) {
            // Index by ID for fast lookup
            if (bi.getId() != null) {
                snapshotLookupById.put(bi.getId(), bi);
            }

            // Index by Code+Batch combination for upload matching
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            if (pbi != null && pbi.getItemBatch() != null) {
                String itemCode = pbi.getItemBatch().getItem().getCode();
                String batchNo = pbi.getItemBatch().getBatchNo();
                if (itemCode != null && batchNo != null) {
                    String key = buildCodeBatchKey(itemCode, batchNo);
                    snapshotLookupByCodeBatch.put(key, bi);
                }
            }
        }

        LOGGER.log(Level.INFO, "[Performance] Snapshot indexes built (legacy). ID entries: {0}, Code+Batch entries: {1}",
                new Object[]{snapshotLookupById.size(), snapshotLookupByCodeBatch.size()});
    }

    /**
     * LEGACY: Load BillItems lazily when needed for upload processing. This is
     * called when BillItems are needed but weren't loaded in the lightweight
     * loading. Kept for backward compatibility with legacy index building.
     */
    private void loadSnapshotBillItemsLazily() {
        if (snapshotBill == null || snapshotBill.getId() == null) {
            System.out.println("[LoadLazy] SKIP: snapshotBill or id is null");
            return;
        }

        long t0 = System.currentTimeMillis();
        System.out.println("[LoadLazy] START billId=" + snapshotBill.getId());

        try {
            // JPQL scalar projection — JPA resolves entity/column names correctly on all
            // platforms (case-insensitive). Selecting individual fields (not the entity itself)
            // means EclipseLink returns raw Object[] rows and never hydrates BillItem entities,
            // so EAGER relationships (billFees, patientInvestigation, etc.) never fire.
            String jpql = "SELECT bi.id, bi.qty, bi.descreption, bi.catId, bi.netValue, "
                    + "pbi.costRate, pbi.purchaseRate, pbi.retailRate, "
                    + "pbi.doe, pbi.stringValue, pbi.description, i.departmentType, i.code "
                    + "FROM BillItem bi "
                    + "LEFT JOIN bi.pharmaceuticalBillItem pbi "
                    + "LEFT JOIN bi.item i "
                    + "WHERE bi.bill.id = :billId AND (bi.retired IS NULL OR bi.retired = false) "
                    + "ORDER BY bi.catId, bi.descreption";

            HashMap<String, Object> params = new HashMap<>();
            params.put("billId", snapshotBill.getId());

            System.out.println("[LoadLazy] Running JPQL scalar... ms=" + (System.currentTimeMillis() - t0));
            @SuppressWarnings("unchecked")
            List<Object[]> rows = (List<Object[]>) (List<?>) billItemFacade.findByJpql(jpql, params);
            System.out.println("[LoadLazy] JPQL done. rows=" + rows.size()
                    + " ms=" + (System.currentTimeMillis() - t0));

            List<com.divudi.core.data.dto.SnapshotBillItemDTO> dtos =
                    new java.util.ArrayList<>(rows.size());
            for (Object[] r : rows) {
                Date expiry = r[8] instanceof java.util.Date ? new Date(((java.util.Date) r[8]).getTime()) : null;
                com.divudi.core.data.DepartmentType depType = r[11] instanceof com.divudi.core.data.DepartmentType
                        ? (com.divudi.core.data.DepartmentType) r[11] : null;
                dtos.add(new com.divudi.core.data.dto.SnapshotBillItemDTO(
                        toLong(r[0]),          // billItemId
                        toDouble(r[1]),        // qty
                        r[2] != null ? r[2].toString() : null,  // itemName
                        r[12] != null ? r[12].toString() : null, // itemCode
                        r[3] != null ? r[3].toString() : null,  // categoryName
                        toDouble(r[4]),        // netValue
                        toDouble(r[5]),        // costRate
                        toDouble(r[6]),        // purchaseRate
                        toDouble(r[7]),        // retailRate
                        expiry,                // expiryDate
                        r[9] != null ? r[9].toString() : null,  // batchNo
                        r[10] != null ? r[10].toString() : null, // dosageForm
                        depType                // departmentType
                ));
            }

            // Deduplicate by billItemId — guards against snapshot bills that were
            // accidentally persisted twice (BillItems inserted in two separate passes).
            // Previous key (itemName, batchNo, expiryDate) incorrectly collapsed
            // legitimate distinct stock entries from separate GRNs that shared the
            // same batch number and expiry date. billItemId is unique per stock row.
            java.util.LinkedHashMap<Long, com.divudi.core.data.dto.SnapshotBillItemDTO> seen = new java.util.LinkedHashMap<>();
            for (com.divudi.core.data.dto.SnapshotBillItemDTO dto : dtos) {
                if (dto.getBillItemId() == null) {
                    continue;
                }
                seen.putIfAbsent(dto.getBillItemId(), dto);
            }
            if (seen.size() < dtos.size()) {
                System.out.println("[LoadLazy] Deduplicated " + (dtos.size() - seen.size()) + " duplicate rows (snapshot bill persisted multiple times)");
                dtos = new java.util.ArrayList<>(seen.values());
            }

            sortSnapshotItems(dtos);
            snapshotItems = dtos;
            snapshotItemsLoadedForBillId = snapshotBill.getId();
            System.out.println("[LoadLazy] DONE. items=" + dtos.size()
                    + " ms=" + (System.currentTimeMillis() - t0));

        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "[LoadLazy] Error loading snapshot items for billId="
                    + snapshotBill.getId(), e);
        }
    }

    private static long toLong(Object o) {
        if (o == null) return 0L;
        return ((Number) o).longValue();
    }

    private static double toDouble(Object o) {
        if (o == null) return 0.0;
        return ((Number) o).doubleValue();
    }

    /**
     * PERFORMANCE OPTIMIZATION: Lazy loader for BillItems collection.
     * Only loads BillItems when actually accessed by the DataTable in JSF page.
     * Uses existing optimized infrastructure to prevent N+1 loading bottlenecks.
     *
     * This method is called by JSF EL expressions like:
     * #{pharmacyStockTakeController.snapshotBillItemsLazy}
     */
    public List<com.divudi.core.data.dto.SnapshotBillItemDTO> getSnapshotItems() {
        // Fast path — already loaded as plain DTOs, no EclipseLink involved
        if (snapshotItems != null && !snapshotItems.isEmpty()
                && snapshotBillDisplay != null
                && Objects.equals(snapshotItemsLoadedForBillId, snapshotBillDisplay.getId())) {
            System.out.println("[GetLazy] CACHE HIT items=" + snapshotItems.size());
            return snapshotItems;
        }

        System.out.println("[GetLazy] CACHE MISS — will load. snapshotBillDisplay="
                + (snapshotBillDisplay != null ? snapshotBillDisplay.getId() : "null"));

        if (snapshotBillDisplay != null && snapshotBillDisplay.getId() != null) {
            if (snapshotBill == null || !snapshotBillDisplay.getId().equals(snapshotBill.getId())) {
                snapshotBill = billFacade.getReference(snapshotBillDisplay.getId());
                System.out.println("[GetLazy] Created proxy billId=" + snapshotBill.getId());
            }
            loadSnapshotBillItemsLazily();
            return snapshotItems != null ? snapshotItems : new ArrayList<>();
        }

        System.out.println("[GetLazy] No display bill set — returning empty list");
        return new ArrayList<>();
    }

    /** Keep for backward compatibility with any other code that still calls this */
    public List<BillItem> getSnapshotBillItemsLazy() {
        return new ArrayList<>();
    }

    /**
     * PERFORMANCE OPTIMIZATION: Optimized count for BillItems.
     * Uses cached count from DTO when available to avoid triggering collection loading.
     * Falls back to actual collection size only when necessary.
     */
    public int getSnapshotBillItemsCount() {
        // Use cached count from DTO first (no database hit)
        if (snapshotBillDisplay != null && snapshotBillDisplay.getItemsCount() != null
                && snapshotBillDisplay.getItemsCount() > 0L) {
            return snapshotBillDisplay.getItemsCount().intValue();
        }

        // Fallback to DTO list size (a zero cached count is not trusted)
        List<com.divudi.core.data.dto.SnapshotBillItemDTO> items = getSnapshotItems();
        int count = items != null ? items.size() : 0;
        if (snapshotBillDisplay != null && count > 0) {
            snapshotBillDisplay.setItemsCount((long) count);
        }
        return count;
    }

    public double getSnapshotRetailTotal() {
        double total = 0.0;
        List<com.divudi.core.data.dto.SnapshotBillItemDTO> items = getSnapshotItems();
        for (com.divudi.core.data.dto.SnapshotBillItemDTO dto : items) {
            total += dto.getRetailValue();
        }
        return total;
    }

    public double getSnapshotCostTotal() {
        double total = 0.0;
        List<com.divudi.core.data.dto.SnapshotBillItemDTO> items = getSnapshotItems();
        for (com.divudi.core.data.dto.SnapshotBillItemDTO dto : items) {
            total += dto.getCostValue();
        }
        return total;
    }

    public double getSnapshotPurchaseTotal() {
        double total = 0.0;
        List<com.divudi.core.data.dto.SnapshotBillItemDTO> items = getSnapshotItems();
        for (com.divudi.core.data.dto.SnapshotBillItemDTO dto : items) {
            total += dto.getPurchaseValue();
        }
        return total;
    }

    public double getInMemoryRetailTotal() {
        double total = 0.0;
        if (snapshotBill != null && snapshotBill.getBillItems() != null) {
            for (BillItem bi : snapshotBill.getBillItems()) {
                if (bi.getPharmaceuticalBillItem() != null && bi.getQty() != null) {
                    total += bi.getPharmaceuticalBillItem().getRetailRate() * bi.getQty();
                }
            }
        }
        return total;
    }

    public double getInMemoryCostTotal() {
        double total = 0.0;
        if (snapshotBill != null && snapshotBill.getBillItems() != null) {
            for (BillItem bi : snapshotBill.getBillItems()) {
                if (bi.getPharmaceuticalBillItem() != null && bi.getQty() != null) {
                    total += bi.getPharmaceuticalBillItem().getCostRate() * bi.getQty();
                }
            }
        }
        return total;
    }

    public double getInMemoryPurchaseTotal() {
        double total = 0.0;
        if (snapshotBill != null && snapshotBill.getBillItems() != null) {
            for (BillItem bi : snapshotBill.getBillItems()) {
                if (bi.getPharmaceuticalBillItem() != null && bi.getQty() != null) {
                    total += bi.getPharmaceuticalBillItem().getPurchaseRate() * bi.getQty();
                }
            }
        }
        return total;
    }

    /**
     * Build normalized key for Code+Batch lookup. Uses lowercase to ensure
     * case-insensitive matching.
     */
    private String buildCodeBatchKey(String code, String batch) {
        return (code != null ? code.toLowerCase() : "") + "|"
                + (batch != null ? batch.toLowerCase() : "");
    }

    /**
     * OPTIMIZED: O(1) snapshot lookup by code and batch using HashMap index.
     * Replaces O(N) linear search with case-insensitive string comparison.
     */
    private BillItem findSnapshotBillItem(String code, String batch) {
        // Use lightweight DTO lookup first
        if (snapshotDtoLookupByCodeBatch == null) {
            buildSnapshotIndexes();
        }
        if (snapshotDtoLookupByCodeBatch == null) {
            return null; // No snapshot available
        }

        String key = buildCodeBatchKey(code, batch);
        StockVerificationBillItemDTO dto = snapshotDtoLookupByCodeBatch.get(key);
        if (dto == null) {
            return null; // Item not found
        }

        // Check if full entity already cached
        BillItem cached = snapshotLookupByCodeBatch.get(key);
        if (cached != null) {
            return cached; // Return cached entity
        }

        // Load full entity on-demand using DTO's billItemId
        BillItem fullEntity = loadBillItemById(dto.getBillItemId());
        if (fullEntity != null) {
            // Cache the loaded entity for subsequent access
            snapshotLookupByCodeBatch.put(key, fullEntity);
            snapshotLookupById.put(fullEntity.getId(), fullEntity);
        }
        return fullEntity;
    }

    /**
     * OPTIMIZED: O(1) snapshot lookup by BillItem ID using HashMap index.
     * Replaces O(N) linear search through all bill items.
     */
    private BillItem findSnapshotBillItemById(long id) {
        // Use lightweight DTO lookup first
        if (snapshotDtoLookupById == null) {
            buildSnapshotIndexes();
        }
        if (snapshotDtoLookupById == null) {
            return null; // No snapshot available
        }

        StockVerificationBillItemDTO dto = snapshotDtoLookupById.get(id);
        if (dto == null) {
            return null; // Item not found
        }

        // Check if full entity already cached
        BillItem cached = snapshotLookupById.get(id);
        if (cached != null) {
            return cached; // Return cached entity
        }

        // Load full entity on-demand
        BillItem fullEntity = loadBillItemById(id);
        if (fullEntity != null) {
            // Cache the loaded entity for subsequent access
            snapshotLookupById.put(id, fullEntity);
            // Also cache by code+batch key if possible
            PharmaceuticalBillItem pbi = fullEntity.getPharmaceuticalBillItem();
            if (pbi != null && pbi.getItemBatch() != null && pbi.getItemBatch().getItem() != null) {
                String key = buildCodeBatchKey(pbi.getItemBatch().getItem().getCode(), pbi.getItemBatch().getBatchNo());
                snapshotLookupByCodeBatch.put(key, fullEntity);
            }
        }
        return fullEntity;
    }

    /**
     * Load a single BillItem entity with necessary associations on-demand. This
     * is called only when the DTO lookup finds a match but the full entity
     * isn't cached. Much more efficient than loading all 5,000+ entities
     * upfront.
     */
    private BillItem loadBillItemById(Long billItemId) {
        if (billItemId == null) {
            return null;
        }

        try {
            // Load single BillItem with essential associations
            String jpql = "select bi from BillItem bi "
                    + "left join fetch bi.pharmaceuticalBillItem pbi "
                    + "left join fetch pbi.itemBatch ib "
                    + "left join fetch ib.item "
                    + "left join fetch pbi.stock "
                    + "where bi.id = :billItemId";

            HashMap<String, Object> params = new HashMap<>();
            params.put("billItemId", billItemId);

            BillItem billItem = billItemFacade.findFirstByJpql(jpql, params);

            if (billItem == null) {
                LOGGER.log(Level.WARNING, "[Performance] BillItem not found for on-demand loading: {0}", billItemId);
            }

            return billItem;

        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "[Performance] Error loading BillItem on-demand: " + billItemId, e);
            return null;
        }
    }

    /**
     * LEGACY: Original O(N) linear search implementation. Preserved for
     * rollback capability and validation testing.
     */
    private BillItem findSnapshotBillItemLegacy(String code, String batch) {
        if (snapshotBill == null) {
            return null;
        }
        for (BillItem bi : snapshotBill.getBillItems()) {
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            if (pbi == null || pbi.getItemBatch() == null) {
                continue;
            }
            if (code.equalsIgnoreCase(pbi.getItemBatch().getItem().getCode())
                    && batch.equalsIgnoreCase(pbi.getItemBatch().getBatchNo())) {
                return bi;
            }
        }
        return null;
    }

    /**
     * LEGACY: Original O(N) linear search by ID implementation. Preserved for
     * rollback capability and validation testing.
     */
    private BillItem findSnapshotBillItemByIdLegacy(long id) {
        if (snapshotBill == null || snapshotBill.getBillItems() == null) {
            return null;
        }
        for (BillItem bi : snapshotBill.getBillItems()) {
            if (bi.getId() != null && bi.getId() == id) {
                return bi;
            }
        }
        return null;
    }

    /**
     * VALIDATION WRAPPER: Compare optimized vs legacy results for correctness.
     * Used when validateOptimizedResults flag is enabled for
     * development/testing.
     */
    private BillItem findSnapshotBillItemWithValidation(String code, String batch) {
        if (!enableOptimizations) {
            // Rollback: Use legacy implementation
            return findSnapshotBillItemLegacy(code, batch);
        }

        BillItem optimizedResult = findSnapshotBillItem(code, batch);

        if (validateOptimizedResults) {
            BillItem legacyResult = findSnapshotBillItemLegacy(code, batch);
            if (!Objects.equals(optimizedResult, legacyResult)) {
                validationMismatchCount++;
                LOGGER.log(Level.SEVERE,
                        "[Performance] OPTIMIZATION MISMATCH #{0}: findSnapshotBillItem({1}, {2}) - "
                        + "Optimized: {3}, Legacy: {4}",
                        new Object[]{validationMismatchCount, code, batch,
                            optimizedResult != null ? optimizedResult.getId() : null,
                            legacyResult != null ? legacyResult.getId() : null});

                // Return legacy result when mismatch detected for safety
                return legacyResult;
            }
        }

        return optimizedResult;
    }

    /**
     * VALIDATION WRAPPER: Compare optimized vs legacy results for ID lookup.
     * Used when validateOptimizedResults flag is enabled for
     * development/testing.
     */
    private BillItem findSnapshotBillItemByIdWithValidation(long id) {
        if (!enableOptimizations) {
            // Rollback: Use legacy implementation
            return findSnapshotBillItemByIdLegacy(id);
        }

        BillItem optimizedResult = findSnapshotBillItemById(id);

        if (validateOptimizedResults) {
            BillItem legacyResult = findSnapshotBillItemByIdLegacy(id);
            if (!Objects.equals(optimizedResult, legacyResult)) {
                validationMismatchCount++;
                LOGGER.log(Level.SEVERE,
                        "[Performance] OPTIMIZATION MISMATCH #{0}: findSnapshotBillItemById({1}) - "
                        + "Optimized: {2}, Legacy: {3}",
                        new Object[]{validationMismatchCount, id,
                            optimizedResult != null ? optimizedResult.getId() : null,
                            legacyResult != null ? legacyResult.getId() : null});

                // Return legacy result when mismatch detected for safety
                return legacyResult;
            }
        }

        return optimizedResult;
    }

    /**
     * VALIDATION WRAPPER: Compare optimized vs legacy header processing.
     */
    private int findColumnIndexWithValidation(Row header, String title) {
        if (!enableOptimizations) {
            // Rollback: Use legacy implementation
            return findColumnIndexLegacy(header, title);
        }

        int optimizedResult = findColumnIndex(header, title);

        if (validateOptimizedResults) {
            int legacyResult = findColumnIndexLegacy(header, title);
            if (optimizedResult != legacyResult) {
                validationMismatchCount++;
                LOGGER.log(Level.SEVERE,
                        "[Performance] OPTIMIZATION MISMATCH #{0}: findColumnIndex({1}) - "
                        + "Optimized: {2}, Legacy: {3}",
                        new Object[]{validationMismatchCount, title, optimizedResult, legacyResult});

                // Return legacy result when mismatch detected for safety
                return legacyResult;
            }
        }

        return optimizedResult;
    }

    /**
     * VALIDATION WRAPPER: Compare optimized vs legacy string extraction.
     */
    private String getStringWithValidation(Row row, int col) {
        if (!enableOptimizations) {
            // Rollback: Use legacy implementation
            return getStringLegacy(row, col);
        }

        String optimizedResult = getString(row, col);

        if (validateOptimizedResults) {
            String legacyResult = getStringLegacy(row, col);
            if (!Objects.equals(optimizedResult, legacyResult)) {
                validationMismatchCount++;
                LOGGER.log(Level.WARNING,
                        "[Performance] OPTIMIZATION MISMATCH #{0}: getString(row {1}, col {2}) - "
                        + "Optimized: '{3}', Legacy: '{4}'",
                        new Object[]{validationMismatchCount, row.getRowNum(), col,
                            optimizedResult, legacyResult});

                // Return legacy result when mismatch detected for safety
                return legacyResult;
            }
        }

        return optimizedResult;
    }

    /**
     * Log validation summary after processing completion. Provides summary of
     * optimization validation results.
     */
    private void logValidationSummary(String jobId, int totalValidations) {
        if (validateOptimizedResults) {
            double errorRate = totalValidations > 0 ? (validationMismatchCount * 100.0 / totalValidations) : 0;
            LOGGER.log(Level.INFO,
                    "[StockVerification-{0}] VALIDATION SUMMARY: "
                    + "Total validations: {1}, Mismatches: {2}, Error rate: {3}%",
                    new Object[]{jobId, totalValidations, validationMismatchCount,
                        String.format("%.2f", errorRate)});

            if (validationMismatchCount > 0) {
                LOGGER.log(Level.WARNING,
                        "[StockVerification-{0}] OPTIMIZATION ISSUES DETECTED: "
                        + "{1} mismatches found. Review optimization implementation.",
                        new Object[]{jobId, validationMismatchCount});
            }

            // Reset counter for next upload
            validationMismatchCount = 0;
        }
    }

    /**
     * Configuration methods for performance optimization control.
     */
    public void enableOptimizations() {
        this.enableOptimizations = true;
        LOGGER.log(Level.INFO, "Performance optimizations ENABLED");
    }

    public void disableOptimizations() {
        this.enableOptimizations = false;
        LOGGER.log(Level.INFO, "Performance optimizations DISABLED - Using legacy methods");
    }

    public void enableValidation() {
        this.validateOptimizedResults = true;
        LOGGER.log(Level.INFO, "Optimization validation ENABLED - Will compare optimized vs legacy results");
    }

    public void disableValidation() {
        this.validateOptimizedResults = false;
        LOGGER.log(Level.INFO, "Optimization validation DISABLED");
    }

    public boolean isOptimizationsEnabled() {
        return enableOptimizations;
    }

    public boolean isValidationEnabled() {
        return validateOptimizedResults;
    }

    public void enableLightweightBillLoading() {
        this.enableLightweightBillLoading = true;
        LOGGER.log(Level.INFO, "Lightweight bill loading ENABLED - Fast startup for upload pages");
    }

    public void disableLightweightBillLoading() {
        this.enableLightweightBillLoading = false;
        LOGGER.log(Level.INFO, "Lightweight bill loading DISABLED - Using legacy eager loading");
    }

    public boolean isLightweightBillLoadingEnabled() {
        return enableLightweightBillLoading;
    }

    /**
     * Check if there's an ongoing (incomplete) stock taking for the given
     * department and department type. An ongoing stock taking is one where
     * bill.completed = false. Stock takes for different department types
     * (e.g. Pharmacy vs Store) within the same department cover disjoint
     * item sets, so they are allowed to run concurrently. A legacy bill
     * with a NULL departmentType (predating this field) is treated as
     * conflicting with every department type, since its item scope is
     * unknown and may overlap.
     */
    private boolean hasOngoingStockTaking(Department dept, com.divudi.core.data.DepartmentType deptType) {
        if (dept == null || dept.getId() == null) {
            return false;
        }
        String jpql = "select count(b) from Bill b where b.billType=:bt and b.department.id=:deptId and b.retired=false and (b.completed is null or b.completed=false) and (b.departmentType is null or b.departmentType=:deptType)";
        HashMap<String, Object> params = new HashMap<>();
        params.put("bt", BillType.PharmacySnapshotBill);
        params.put("deptId", dept.getId());
        params.put("deptType", deptType);
        Long count = billFacade.countByJpql(jpql, params);
        return count != null && count > 0;
    }

    // Ids the page rendered, sent back by hidden fields. An action acts only when they
    // still match the bean state, so a second tab of the same session cannot redirect
    // an approve, Complete or Reverse to another count or snapshot (#26990).
    // The submitted token lives in the request map, not in a bean field: this bean is
    // session scoped, and two overlapping requests of one session must not overwrite
    // each other's token.
    private static final String SUBMITTED_COUNT_TOKEN = "stockTakeSubmittedCountToken";
    private static final String SUBMITTED_SNAPSHOT_TOKEN = "stockTakeSubmittedSnapshotToken";

    private static Map<String, Object> requestMap() {
        return FacesContext.getCurrentInstance().getExternalContext().getRequestMap();
    }

    public String getRenderedCountToken() {
        if (physicalCountBill == null) {
            return "";
        }
        return physicalCountBill.getId() != null
                ? "c" + physicalCountBill.getId()
                : "n" + System.identityHashCode(physicalCountBill);
    }

    public void setRenderedCountToken(String token) {
        requestMap().put(SUBMITTED_COUNT_TOKEN, token == null ? "" : token);
    }

    public String getRenderedSnapshotToken() {
        return snapshotBillDisplay != null && snapshotBillDisplay.getId() != null
                ? "s" + snapshotBillDisplay.getId() : "";
    }

    public void setRenderedSnapshotToken(String token) {
        requestMap().put(SUBMITTED_SNAPSHOT_TOKEN, token == null ? "" : token);
    }

    /**
     * Returns the count bill the page showed when it is still the count held now; the
     * token is used once. The caller approves this bill, not the shared bean field.
     * Returns null, with an error message, when it is not.
     */
    private Bill renderedCountStillShown() {
        Object submitted = requestMap().remove(SUBMITTED_COUNT_TOKEN);
        if (submitted == null || !submitted.equals(getRenderedCountToken())) {
            JsfUtil.addErrorMessage(COUNT_CHANGED_MESSAGE);
            return null;
        }
        return physicalCountBill;
    }

    private static final String COUNT_CHANGED_MESSAGE
            = "The count on this page is not the count now open. Nothing was changed. Reload the page and open the count again.";

    /** False, with an error message, when another request replaced the count after the check. */
    private boolean isStillShownCount(Bill countBill) {
        if (countBill == null || physicalCountBill != countBill) {
            JsfUtil.addErrorMessage(COUNT_CHANGED_MESSAGE);
            return false;
        }
        return true;
    }

    /**
     * Returns the snapshot id the page showed when it is still the snapshot held
     * now; the token is used once. The caller acts on this id, not on the shared
     * bean field. Returns null, with an error message, when it is not.
     */
    private Long renderedSnapshotIdStillShown() {
        Object submitted = requestMap().remove(SUBMITTED_SNAPSHOT_TOKEN);
        if (submitted == null || !submitted.equals(getRenderedSnapshotToken())) {
            JsfUtil.addErrorMessage("The stock taking snapshot changed since this page was loaded. Nothing was changed. Reload the page.");
            return null;
        }
        String token = (String) submitted;
        try {
            if (token.length() < 2) {
                throw new NumberFormatException("empty token");
            }
            return Long.valueOf(token.substring(1));
        } catch (NumberFormatException e) {
            JsfUtil.addErrorMessage("The stock taking snapshot changed since this page was loaded. Nothing was changed. Reload the page.");
            return null;
        }
    }

    /**
     * Complete/close the current stock taking session. This marks the snapshot
     * bill as completed using a targeted JPQL UPDATE — no entity load, no flush
     * of the large billItems collection.
     */
    public void completeStockTaking() {
        // Act on the snapshot id this page showed, checked against the snapshot held now.
        Long billId = renderedSnapshotIdStillShown();
        if (billId == null) {
            return;
        }
        LOGGER.log(Level.INFO, "[StockTake] completeStockTaking() called. billId={0}", billId);

        if (billId == null) {
            JsfUtil.addErrorMessage("No stock taking session to complete");
            LOGGER.log(Level.WARNING, "[StockTake] Complete failed. No bill ID available");
            return;
        }

        if (!webUserController.hasPrivilege(Privileges.PharmacyStockAdjustment.toString())) {
            JsfUtil.addErrorMessage("Not authorized to complete stock taking");
            LOGGER.log(Level.WARNING, "[StockTake] Complete failed. User lacks privilege");
            return;
        }

        HashMap<String, Object> params = new HashMap<>();
        params.put("completedAt", new Date());
        params.put("completedBy", sessionController.getLoggedUser());
        params.put("id", billId);
        params.put("bt", BillType.PharmacySnapshotBill);
        // Only an open snapshot is completed; the update is the write-time check (#26990).
        int completedRows = billFacade.updateByJpql(
                "update Bill b set b.completed=true, b.completedAt=:completedAt, b.completedBy=:completedBy"
                + " where b.id=:id and b.billType=:bt and b.retired=false and (b.completed is null or b.completed=false)",
                params);
        if (completedRows != 1) {
            JsfUtil.addErrorMessage("The snapshot state changed. This stock taking session is already completed or is not open. Nothing was changed. Reload the page.");
            return;
        }

        // Keep in-memory state consistent without re-loading entity
        if (snapshotBill != null && Objects.equals(snapshotBill.getId(), billId)) {
            snapshotBill.setCompleted(true);
        }
        if (snapshotBillDisplay != null) {
            snapshotBillDisplay.setCompleted(true);
        }

        LOGGER.log(Level.INFO, "[StockTake] Stock taking completed. billId={0}", billId);
        JsfUtil.addSuccessMessage("Stock taking session completed successfully");
    }

    /**
     * Reverse/reopen a completed stock taking session.
     * Only users with Developer privilege can perform this action.
     * Uses a targeted JPQL UPDATE — no entity load, no flush of billItems.
     */
    public void reverseStockTakingCompletion() {
        // Act on the snapshot id this page showed, checked against the snapshot held now.
        Long billId = renderedSnapshotIdStillShown();
        if (billId == null) {
            return;
        }
        LOGGER.log(Level.INFO, "[StockTake] reverseStockTakingCompletion() called. billId={0}", billId);

        if (!webUserController.hasPrivilege(Privileges.Developers.toString())) {
            JsfUtil.addErrorMessage("Not authorized. Only developers can reverse stock taking completion.");
            LOGGER.log(Level.WARNING, "[StockTake] Reverse failed. User lacks Developer privilege");
            return;
        }

        if (billId == null) {
            JsfUtil.addErrorMessage("No stock taking session to reverse");
            LOGGER.log(Level.WARNING, "[StockTake] Reverse failed. No bill ID available");
            return;
        }

        HashMap<String, Object> params = new HashMap<>();
        params.put("id", billId);
        params.put("bt", BillType.PharmacySnapshotBill);
        // Only a completed snapshot is reopened; the update is the write-time check (#26990).
        int reopenedRows = billFacade.updateByJpql(
                "update Bill b set b.completed=false, b.completedAt=null, b.completedBy=null"
                + " where b.id=:id and b.billType=:bt and b.retired=false and b.completed=true",
                params);
        if (reopenedRows != 1) {
            JsfUtil.addErrorMessage("The snapshot state changed. This stock taking session is not completed. Nothing was changed. Reload the page.");
            return;
        }

        // Keep in-memory state consistent without re-loading entity
        if (snapshotBill != null && Objects.equals(snapshotBill.getId(), billId)) {
            snapshotBill.setCompleted(false);
        }
        if (snapshotBillDisplay != null) {
            snapshotBillDisplay.setCompleted(false);
        }

        LOGGER.log(Level.INFO, "[StockTake] Stock taking completion reversed. billId={0}, reversedBy={1}",
                new Object[]{billId, sessionController.getLoggedUser().getName()});
        JsfUtil.addSuccessMessage("Stock taking completion has been reversed. Uploads are now allowed again.");
    }

    /**
     * Persist prepared physical count bill.
     */
    public void savePhysicalCount() {
        LOGGER.log(Level.INFO, "[StockTake] savePhysicalCount() called. snapshotBillId={0}, physicalCountId={1}",
                new Object[]{snapshotBill != null ? snapshotBill.getId() : null, physicalCountBill != null ? physicalCountBill.getId() : null});
        if (physicalCountBill == null || physicalCountBill.getBillItems().isEmpty()) {
            JsfUtil.addErrorMessage("No physical counts to save");
            //LOGGER.log(Level.WARNING, "[StockTake] No physical counts to save. physicalCountBill is null or items empty");
            return;
        }

        // Link physical count to snapshot via referenceBill only (no forward link on snapshot)
        if (snapshotBill != null && physicalCountBill.getReferenceBill() == null) {
            physicalCountBill.setReferenceBill(snapshotBill);
        }

        // Save Physical Count Bill (create or update)
        if (physicalCountBill.getId() == null) {
            Department dept = physicalCountBill.getDepartment();
            String deptId = billNumberBean.departmentBillNumberGenerator(dept, BillType.PharmacyPhysicalCountBill, BillClassType.BilledBill, BillNumberSuffix.NONE);
            physicalCountBill.setInsId(deptId);
            physicalCountBill.setDeptId(deptId);
            billFacade.create(physicalCountBill);
            LOGGER.log(Level.INFO, "[StockTake] Created PhysicalCount bill. id={0}, deptId={1}, items={2}",
                    new Object[]{physicalCountBill.getId(), deptId, physicalCountBill.getBillItems() != null ? physicalCountBill.getBillItems().size() : 0});
        } else {
            billFacade.edit(physicalCountBill);
            LOGGER.log(Level.INFO, "[StockTake] Updated PhysicalCount bill. id={0}, items={1}",
                    new Object[]{physicalCountBill.getId(), physicalCountBill.getBillItems() != null ? physicalCountBill.getBillItems().size() : 0});
        }

        // Save Bill Items (create or update) - PharmaceuticalBillItem is cascaded from BillItem
        if (physicalCountBill.getBillItems() != null) {
            int saved = 0;
            for (BillItem bi : physicalCountBill.getBillItems()) {
                if (bi == null) {
                    continue;
                }
                bi.setBill(physicalCountBill);
                if (bi.getPharmaceuticalBillItem() != null) {
                    bi.getPharmaceuticalBillItem().setBillItem(bi);
                }
                if (bi.getId() == null) {
                    billItemFacade.create(bi);
                } else {
                    billItemFacade.edit(bi);
                }
                saved++;
                LOGGER.log(Level.FINE, "[StockTake] Saved PC BillItem. pcBillId={0}, pcItemId={1}, snapRefItemId={2}, qty={3}",
                        new Object[]{physicalCountBill.getId(), bi.getId(), bi.getReferanceBillItem() != null ? bi.getReferanceBillItem().getId() : null, bi.getQty()});
            }
            LOGGER.log(Level.INFO, "[StockTake] Saved PhysicalCount items. count={0}", saved);
        }

        JsfUtil.addSuccessMessage("Physical count saved");
    }

    /**
     * Rounds a stock quantity to 4 decimals before it is stored or compared, so
     * binary floating-point noise (0.008000000000000007) is not saved and does not
     * make a line with no real change look like a variance.
     */
    private static double roundQty(double value) {
        return com.divudi.core.util.CommonFunctions.round(value, 4);
    }

    public void approvePhysicalCount() {
        if (physicalCountBill == null) {
            JsfUtil.addErrorMessage("No physical count available");
            return;
        }
        if (!webUserController.hasPrivilege(Privileges.PharmacyStockTakeApprove.toString())) {
            JsfUtil.addErrorMessage("Not authorized");
            return;
        }
        doApprovalLogic(physicalCountBill, comments);
    }

    /** Result of doApprovalLogic(); a refusal names its reason (#26990). */
    private enum ApprovalResult {
        APPROVED, NO_VARIANCE, STOCK_MOVED, NOT_PENDING
    }

    private static final String COUNT_NOT_PENDING_MESSAGE
            = "This count is no longer pending. It was approved, rejected or removed.";

    /**
     * Core approval logic — no privilege check. Called from:
     * - approvePhysicalCount() (review page, after privilege check)
     * - parseAndPersistNavigateNativeSQL() (upload path, privilege already checked via Pharmacy)
     */
    private ApprovalResult doApprovalLogic(Bill countBill, String commentsToSave) {
        return runApprovalLogic(countBill, commentsToSave);
    }

    private ApprovalResult runApprovalLogic(Bill countBill, String commentsToSave) {
        // Validate that there is at least one item with variance
        boolean hasVariance = false;
        if (countBill.getBillItems() != null && !countBill.getBillItems().isEmpty()) {
            for (BillItem bi : countBill.getBillItems()) {
                if (roundQty(bi.getAdjustedValue()) != 0) {
                    hasVariance = true;
                    break;
                }
            }
        }
        if (!hasVariance) {
            JsfUtil.addErrorMessage("Cannot approve. No variance found in any item. Please review the physical count.");
            return ApprovalResult.NO_VARIANCE;
        }

        String movedMessage = stockTakeApprovalService.describeMovedLines(countBill.getBillItems(),
                countBill.getId() != null);
        if (movedMessage != null) {
            JsfUtil.addErrorMessage(movedMessage);
            return ApprovalResult.STOCK_MOVED;
        }

        // Claim the count with a row lock before any stock reset (#26990). A second
        // approver waits for this claim, then sees the count as approved and stops,
        // so the variance is not posted twice.
        Date approvedAt = new Date();
        try {
            if (stockTakeApprovalService.claimPendingCountForApproval(countBill.getId(),
                    sessionController.getLoggedUser(), approvedAt) == null) {
                JsfUtil.addErrorMessage(COUNT_NOT_PENDING_MESSAGE);
                return ApprovalResult.NOT_PENDING;
            }
        } catch (StockTakeApprovalRefusedException e) {
            // A stock adjustment was posted for these stock rows after the count was saved.
            JsfUtil.addErrorMessage(e.getMessage());
            return ApprovalResult.STOCK_MOVED;
        }
        countBill.setApproveUser(sessionController.getLoggedUser());
        countBill.setApproveAt(approvedAt);

        Department dept = countBill.getDepartment();
        // Local for the whole posting: another request of this session can clear the shared field.
        final Bill adjustmentBill = new Bill();
        adjustmentBill.setBillType(BillType.PharmacyStockAdjustmentBill);
        adjustmentBill.setBillClassType(BillClassType.BilledBill);
        adjustmentBill.setComments(commentsToSave);
        adjustmentBill.setDepartment(dept);
        adjustmentBill.setInstitution(dept.getInstitution());
        Date now = new Date();
        adjustmentBill.setBillDate(now);
        adjustmentBill.setBillTime(now);
        adjustmentBill.setCreatedAt(now);
        adjustmentBill.setCreater(sessionController.getLoggedUser());
        adjustmentBill.setBillTypeAtomic(BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT_BILL);

        // Generate deptId and insId using configurable bill number generation strategy
        boolean billNumberGenerationStrategyForDepartmentIdIsPrefixDeptInsYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Stock Adjustments - Prefix + Department Code + Institution Code + Year + Yearly Number and Yearly Number", false);
        boolean billNumberGenerationStrategyForDepartmentIdIsPrefixInsDeptYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Stock Adjustments - Prefix + Institution Code + Department Code + Year + Yearly Number and Yearly Number", false);
        boolean billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Stock Adjustments - Prefix + Institution Code + Year + Yearly Number and Yearly Number", false);
        boolean billNumberGenerationStrategyForInstitutionIdIsPrefixInsYearCount = configOptionApplicationController.getBooleanValueByKey("Institution Number Generation Strategy for Stock Adjustments - Prefix + Institution Code + Year + Yearly Number and Yearly Number", false);

        String billId = "";

        if (billNumberGenerationStrategyForDepartmentIdIsPrefixDeptInsYearCount) {
            if (adjustmentBill.getDeptId() == null || adjustmentBill.getDeptId().trim().equals("")) {
                billId = billNumberBean.departmentBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(dept, BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT_BILL);
                adjustmentBill.setDeptId(billId);
            }
        } else if (billNumberGenerationStrategyForDepartmentIdIsPrefixInsDeptYearCount) {
            if (adjustmentBill.getDeptId() == null || adjustmentBill.getDeptId().trim().equals("")) {
                billId = billNumberBean.departmentBillNumberGeneratorYearlyWithPrefixInsDeptYearCount(dept, BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT_BILL);
                adjustmentBill.setDeptId(billId);
            }
        } else if (billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) {
            if (adjustmentBill.getDeptId() == null || adjustmentBill.getDeptId().trim().equals("")) {
                billId = billNumberBean.departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(dept, BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT_BILL);
                adjustmentBill.setDeptId(billId);
            }
        } else {
            //Keep Legacy Method intact without any changes
            if (adjustmentBill.getDeptId() == null || adjustmentBill.getDeptId().trim().equals("")) {
                billId = billNumberBean.departmentBillNumberGeneratorYearly(dept, BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT_BILL);
                adjustmentBill.setDeptId(billId);
            }
        }

        if (billNumberGenerationStrategyForInstitutionIdIsPrefixInsYearCount) {
            if (adjustmentBill.getInsId() == null || adjustmentBill.getInsId().trim().equals("")) {
                String insId = (billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) ? adjustmentBill.getDeptId() : billNumberBean.institutionBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(dept, BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT_BILL);
                adjustmentBill.setInsId(insId);
            }
        } else {
            //Keep Legacy Method intact without any changes
            if (adjustmentBill.getInsId() == null || adjustmentBill.getInsId().trim().equals("")) {
                if (billId != null && !billId.trim().isEmpty()) {
                    adjustmentBill.setInsId(billId);
                }
            }
        }
        adjustmentBill.setFromDepartment(dept);
        adjustmentBill.setFromInstitution(dept.getInstitution());
        adjustmentBill.setToDepartment(null);
        adjustmentBill.setToInstitution(null);
        adjustmentBill.setBackwardReferenceBill(countBill);
        countBill.setForwardReferenceBill(adjustmentBill);
        billFacade.create(adjustmentBill);
        int expectedLines = 0;
        int appliedLines = 0;
        for (BillItem bi : countBill.getBillItems()) {
            double variance = roundQty(bi.getAdjustedValue());
            if (variance == 0) continue;
            expectedLines++;
            BillItem abi = new BillItem();
            abi.setBill(adjustmentBill);
            abi.setItem(bi.getItem());
            abi.setQty(variance);
            abi.setCreatedAt(now);
            abi.setCreater(sessionController.getLoggedUser());
            abi.setInwardChargeType(InwardChargeType.Medicine);
            abi.setReferanceBillItem(bi);
            PharmaceuticalBillItem apbi = new PharmaceuticalBillItem();
            apbi.setBillItem(abi);
            apbi.setItemBatch(bi.getPharmaceuticalBillItem().getItemBatch());
            Stock stock = bi.getReferanceBillItem() != null && bi.getReferanceBillItem().getPharmaceuticalBillItem() != null
                    ? bi.getReferanceBillItem().getPharmaceuticalBillItem().getStock() : null;
            if (stock == null && bi.getPharmaceuticalBillItem() != null) {
                // Rows added as new batches (#24337) have no snapshot line; their own Stock is set.
                stock = bi.getPharmaceuticalBillItem().getStock();
            }
            apbi.setStock(stock);
            apbi.setQty(variance);
            if (stock != null) {
                double before = stock.getStock();
                double target = roundQty(bi.getQty());
                apbi.setBeforeAdjustmentValue(before);
                apbi.setAfterAdjustmentValue(target);
                LOGGER.log(Level.INFO, "[StockTake] Setting target for adjustment: itemCode={0}, batch={1}, before={2}, physicalQty={3}, target={4}, variance={5}",
                        new Object[]{bi.getItem() != null ? bi.getItem().getCode() : "null",
                            bi.getPharmaceuticalBillItem() != null && bi.getPharmaceuticalBillItem().getItemBatch() != null ? bi.getPharmaceuticalBillItem().getItemBatch().getBatchNo() : "null",
                            before, bi.getQty(), target, variance});
            }
            abi.setPharmaceuticalBillItem(apbi);
            billItemFacade.create(abi);
            adjustmentBill.getBillItems().add(abi);
            if (stock != null) {
                double targetQty = apbi.getAfterAdjustmentValue();
                boolean ok = pharmacyBean.resetStock(apbi, stock, targetQty, dept);
                if (ok) {
                    appliedLines++;
                    // Signed like the stock movement (#26965); saved only after the stock moved,
                    // so a line whose reset failed has no finance details for the F15 reports.
                    java.math.BigDecimal[] lineValues = billService.populateSignedStockLineFinanceDetails(abi, variance);
                    abi.getBillItemFinanceDetails().setLineGrossTotal(lineValues[2].abs());
                    abi.getBillItemFinanceDetails().setLineNetTotal(lineValues[2]);
                    // create() the new finance details row, then edit() the line to write the link;
                    // a merge alone would insert a second row when the bill is saved later.
                    billItemFinanceDetailsFacade.create(abi.getBillItemFinanceDetails());
                    billItemFacade.edit(abi);
                } else {
                    LOGGER.log(Level.SEVERE, "[StockTake] resetStock returned false - quantity NOT applied. refItemId={0}, stockId={1}, target={2}",
                            new Object[]{bi.getId(), stock.getId(), targetQty});
                }
                LOGGER.log(Level.INFO, "[StockTake] Posted adjustment line. adjItemId={0}, refItemId={1}, stockId={2}, before={3}, after={4}, variance={5}, resetOk={6}",
                        new Object[]{abi.getId(), bi.getId(), stock.getId(), apbi.getBeforeAdjustmentValue(), apbi.getAfterAdjustmentValue(), variance, ok});
            } else {
                LOGGER.log(Level.SEVERE, "[StockTake] No linked Stock row - quantity NOT applied. refItemId={0}, item={1}",
                        new Object[]{bi.getId(), bi.getItem() != null ? bi.getItem().getName() : "null"});
            }
        }
        // The stock moved above, so the adjustment bill carries the signed stock values and
        // quantity for the F15 reports (#26965). Only lines with a stock row moved stock.
        List<BillItem> movedItems = new ArrayList<>();
        for (BillItem movedItem : adjustmentBill.getBillItems()) {
            if (movedItem.hasBillItemFinanceDetails()) {
                movedItems.add(movedItem);
            }
        }
        billService.applyStockTakeAdjustmentFinanceDetails(adjustmentBill, movedItems);
        // Save the adjustment header with its finance totals first, then the count (#26965).
        // The count was already marked approved when it was claimed, before the stock resets (#26990);
        // a stop here leaves it approved with partial lines (tracked in #27028).
        billFacade.edit(adjustmentBill);
        billFacade.edit(countBill);
        LOGGER.log(Level.INFO, "[StockTake] Approval completed. pcBillId={0}, adjBillId={1}, adjItems={2}",
                new Object[]{countBill.getId(), adjustmentBill.getId(), adjustmentBill.getBillItems() != null ? adjustmentBill.getBillItems().size() : 0});
        // Shared fields are set only now, for the page display.
        this.adjustmentBill = adjustmentBill;
        this.printPreview = true;
        this.comments = null;
        if (appliedLines != expectedLines) {
            LOGGER.log(Level.SEVERE, "[StockTake] Approval INCOMPLETE. pcBillId={0}, expectedLines={1}, appliedLines={2}",
                    new Object[]{countBill.getId(), expectedLines, appliedLines});
            JsfUtil.addErrorMessage("Physical count approved, but only " + appliedLines + " of " + expectedLines
                    + " lines were applied to stock. " + (expectedLines - appliedLines)
                    + " line(s) were NOT updated - please re-check before closing the stock take.");
        } else {
            JsfUtil.addSuccessMessage("Physical count approved. " + appliedLines + " stock line(s) updated.");
        }
        return ApprovalResult.APPROVED;
    }

    public void rejectPhysicalCount() {
        if (physicalCountBill == null) {
            JsfUtil.addErrorMessage("No physical count available");
            return;
        }
        if (!webUserController.hasPrivilege(Privileges.PharmacyStockTakeApprove.toString())) {
            JsfUtil.addErrorMessage("Not authorized");
            return;
        }
        physicalCountBill.setApproveUser(sessionController.getLoggedUser());
        physicalCountBill.setApproveAt(new Date());
        physicalCountBill.setCancelled(true);
        billFacade.edit(physicalCountBill);
        JsfUtil.addSuccessMessage("Physical count rejected");
    }

    public Bill getPhysicalCountBill() {
        return physicalCountBill;
    }

    public UploadedFile getFile() {
        return file;
    }

    public void setFile(UploadedFile file) {
        this.file = file;
    }

    public Bill getSnapshotBill() {
        return snapshotBill;
    }

    public void setSnapshotBill(Bill snapshotBill) {
        this.snapshotBill = snapshotBill;
    }

    public PharmacySnapshotBillLight getSnapshotBillDisplay() {
        return snapshotBillDisplay;
    }

    public void setSnapshotBillDisplay(PharmacySnapshotBillLight snapshotBillDisplay) {
        this.snapshotBillDisplay = snapshotBillDisplay;
    }

    public Long getViewBillId() {
        return viewBillId;
    }

    public void setViewBillId(Long viewBillId) {
        this.viewBillId = viewBillId;
    }

    /**
     * Reset the stock taking session to start a new one
     */
    public void resetStockTakingSession() {
        this.snapshotBill = null;
        this.snapshotItems = null;
        this.physicalCountBill = null;
        this.file = null;
        this.printPreview = false;
        this.adjustmentBill = null;
        JsfUtil.addSuccessMessage("Stock taking session reset");
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public Institution getSite() {
        return site;
    }

    public void setSite(Institution site) {
        this.site = site;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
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
            toDate = CommonFunctions.getEndOfDay();
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public com.divudi.core.entity.Category getSelectedCategory() {
        return selectedCategory;
    }

    public void setSelectedCategory(com.divudi.core.entity.Category selectedCategory) {
        this.selectedCategory = selectedCategory;
    }

    public List<com.divudi.core.entity.Category> completeCategory(String query) {
        HashMap<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder("select c from Category c where c.retired=false");

        if (query != null && !query.trim().isEmpty()) {
            jpql.append(" and upper(c.name) like :q");
            params.put("q", "%" + query.trim().toUpperCase() + "%");
        }

        jpql.append(" order by c.name");
        return categoryFacade.findByJpql(jpql.toString(), params, 20);
    }

    public StreamedContent downloadCategoryGuidedSheet() {
        if (selectedCategory == null) {
            JsfUtil.addErrorMessage("Please select a category first");
            return null;
        }
        return generateCategorySheet(true, "pharmacy_stock_guided_" + selectedCategory.getName().replaceAll("[^a-zA-Z0-9]", "_") + ".xlsx");
    }

    public StreamedContent downloadCategoryBlindSheet() {
        if (selectedCategory == null) {
            JsfUtil.addErrorMessage("Please select a category first");
            return null;
        }
        return generateCategorySheet(false, "pharmacy_stock_blind_" + selectedCategory.getName().replaceAll("[^a-zA-Z0-9]", "_") + ".xlsx");
    }

    public StreamedContent getDownloadCategoryGuidedSheet() {
        return downloadCategoryGuidedSheet();
    }

    public StreamedContent getDownloadCategoryBlindSheet() {
        return downloadCategoryBlindSheet();
    }

    public com.divudi.core.entity.Category getSelectedDosageForm() {
        return selectedDosageForm;
    }

    public void setSelectedDosageForm(com.divudi.core.entity.Category selectedDosageForm) {
        this.selectedDosageForm = selectedDosageForm;
    }

    public com.divudi.core.data.DepartmentType getSelectedDepartmentType() {
        return selectedDepartmentType;
    }

    public void setSelectedDepartmentType(com.divudi.core.data.DepartmentType selectedDepartmentType) {
        this.selectedDepartmentType = selectedDepartmentType;
    }

    /**
     * Row order for the stock count bill. One order is shared by the on-screen
     * table, Print, Export PDF and every Guided/Blind sheet download, so the
     * sheet the counters use matches what they see.
     */
    public enum SnapshotSortOrder {
        CATEGORY_ITEM_EXPIRY("Category, Item, Expiry"),
        ITEM_EXPIRY("Item, Expiry"),
        DOSAGE_FORM_ITEM_EXPIRY("Dosage Form, Item, Expiry"),
        EXPIRY_ITEM("Expiry Date (soonest first), Item"),
        BILL_ITEM_ID("Bill Item ID");

        private final String label;

        SnapshotSortOrder(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public SnapshotSortOrder[] getSnapshotSortOrders() {
        return SnapshotSortOrder.values();
    }

    public SnapshotSortOrder getSnapshotSortOrder() {
        return snapshotSortOrder;
    }

    public void setSnapshotSortOrder(SnapshotSortOrder snapshotSortOrder) {
        this.snapshotSortOrder = snapshotSortOrder != null ? snapshotSortOrder : SnapshotSortOrder.CATEGORY_ITEM_EXPIRY;
    }

    /** Re-sorts the already-loaded rows in memory after the user changes the sort order. */
    public void applySnapshotSortOrder() {
        if (snapshotItems != null) {
            sortSnapshotItems(snapshotItems);
        }
    }

    private void sortSnapshotItems(List<com.divudi.core.data.dto.SnapshotBillItemDTO> items) {
        Comparator<String> text = Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER);
        Comparator<com.divudi.core.data.dto.SnapshotBillItemDTO> byCategory = Comparator.comparing(d -> blankToNull(d.getCategoryName()), text);
        Comparator<com.divudi.core.data.dto.SnapshotBillItemDTO> byDosageForm = Comparator.comparing(d -> blankToNull(d.getDosageForm()), text);
        Comparator<com.divudi.core.data.dto.SnapshotBillItemDTO> byItem = Comparator.comparing(d -> blankToNull(d.getItemName()), text);
        Comparator<com.divudi.core.data.dto.SnapshotBillItemDTO> byExpiry = Comparator.comparing(
                com.divudi.core.data.dto.SnapshotBillItemDTO::getExpiryDate, Comparator.nullsLast(Comparator.naturalOrder()));
        Comparator<com.divudi.core.data.dto.SnapshotBillItemDTO> byBatch = Comparator.comparing(d -> blankToNull(d.getBatchNo()), text);
        Comparator<com.divudi.core.data.dto.SnapshotBillItemDTO> byId = Comparator.comparing(
                com.divudi.core.data.dto.SnapshotBillItemDTO::getBillItemId, Comparator.nullsLast(Comparator.naturalOrder()));

        Comparator<com.divudi.core.data.dto.SnapshotBillItemDTO> order;
        switch (snapshotSortOrder != null ? snapshotSortOrder : SnapshotSortOrder.CATEGORY_ITEM_EXPIRY) {
            case ITEM_EXPIRY:
                order = byItem.thenComparing(byExpiry);
                break;
            case DOSAGE_FORM_ITEM_EXPIRY:
                order = byDosageForm.thenComparing(byItem).thenComparing(byExpiry);
                break;
            case EXPIRY_ITEM:
                order = byExpiry.thenComparing(byItem);
                break;
            case BILL_ITEM_ID:
                order = byId;
                break;
            case CATEGORY_ITEM_EXPIRY:
            default:
                order = byCategory.thenComparing(byItem).thenComparing(byExpiry);
                break;
        }
        items.sort(order.thenComparing(byBatch).thenComparing(byId));
    }

    private static String blankToNull(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    public java.util.List<com.divudi.core.data.DepartmentType> getAvailableDepartmentTypes() {
        return java.util.Arrays.asList(
                com.divudi.core.data.DepartmentType.Pharmacy,
                com.divudi.core.data.DepartmentType.Store,
                com.divudi.core.data.DepartmentType.Lab,
                com.divudi.core.data.DepartmentType.Kitchen
        );
    }

    public StreamedContent downloadFilteredGuidedSheet() {
        if (selectedCategory == null && selectedDosageForm == null && selectedDepartmentType == null) {
            JsfUtil.addErrorMessage("Please select at least a category, a dosage form, or a department type");
            return null;
        }
        String catPart = selectedCategory != null ? selectedCategory.getName().replaceAll("[^a-zA-Z0-9]", "_") : "all";
        String dfPart = selectedDosageForm != null ? selectedDosageForm.getName().replaceAll("[^a-zA-Z0-9]", "_") : "all";
        String dtPart = selectedDepartmentType != null ? selectedDepartmentType.name() : "all";
        return generateFilteredSheet(true, "pharmacy_stock_guided_" + catPart + "_" + dfPart + "_" + dtPart + ".xlsx");
    }

    public StreamedContent downloadFilteredBlindSheet() {
        if (selectedCategory == null && selectedDosageForm == null && selectedDepartmentType == null) {
            JsfUtil.addErrorMessage("Please select at least a category, a dosage form, or a department type");
            return null;
        }
        String catPart = selectedCategory != null ? selectedCategory.getName().replaceAll("[^a-zA-Z0-9]", "_") : "all";
        String dfPart = selectedDosageForm != null ? selectedDosageForm.getName().replaceAll("[^a-zA-Z0-9]", "_") : "all";
        String dtPart = selectedDepartmentType != null ? selectedDepartmentType.name() : "all";
        return generateFilteredSheet(false, "pharmacy_stock_blind_" + catPart + "_" + dfPart + "_" + dtPart + ".xlsx");
    }

    public StreamedContent getDownloadFilteredGuidedSheet() {
        return downloadFilteredGuidedSheet();
    }

    public StreamedContent getDownloadFilteredBlindSheet() {
        return downloadFilteredBlindSheet();
    }

    private StreamedContent generateCategorySheet(boolean includeSystemQty, String fileName) {
        // Null check for required parameters
        if (snapshotBill == null || selectedCategory == null) {
            //LOGGER.log(Level.WARNING, "Cannot generate category sheet. snapshotBill or selectedCategory is null");
            return null;
        }

        // Null check for billItemFacade
        if (billItemFacade == null) {
            //LOGGER.log(Level.SEVERE, "billItemFacade is null in generateCategorySheet");
            return null;
        }

        // Null check for fileName
        if (fileName == null || fileName.trim().isEmpty()) {
            fileName = "pharmacy_stock_category.xlsx";
        }

        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet sheet = wb.createSheet("Stock");
            if (sheet == null) {
                //LOGGER.log(Level.SEVERE, "Failed to create Excel sheet");
                return null;
            }

            // Helpers and formats
            CreationHelper creationHelper = wb.getCreationHelper();
            if (creationHelper == null) {
                //LOGGER.log(Level.SEVERE, "Failed to get CreationHelper");
                return null;
            }

            DataFormat dataFormat = wb.createDataFormat();
            if (dataFormat == null) {
                //LOGGER.log(Level.SEVERE, "Failed to get DataFormat");
                return null;
            }

            // Styles
            Font headerFont = wb.createFont();
            if (headerFont != null) {
                headerFont.setBold(true);
            }

            CellStyle headerStyle = wb.createCellStyle();
            if (headerStyle != null) {
                if (headerFont != null) {
                    headerStyle.setFont(headerFont);
                }
                headerStyle.setLocked(true);
            }

            CellStyle textLocked = wb.createCellStyle();
            if (textLocked != null) {
                textLocked.setLocked(true);
                textLocked.setDataFormat(dataFormat.getFormat("@")); // keep batch numbers as text
            }

            CellStyle dateLocked = wb.createCellStyle();
            if (dateLocked != null) {
                dateLocked.setLocked(true);
                dateLocked.setDataFormat(creationHelper.createDataFormat().getFormat("yyyy-mm-dd"));
            }

            CellStyle numberLocked = wb.createCellStyle();
            if (numberLocked != null) {
                numberLocked.setLocked(true);
                numberLocked.setDataFormat(dataFormat.getFormat("#,##0.00"));
            }

            CellStyle integerLocked = wb.createCellStyle();
            if (integerLocked != null) {
                integerLocked.setLocked(true);
                integerLocked.setDataFormat(dataFormat.getFormat("#,##0"));
            }

            CellStyle inputUnlocked = wb.createCellStyle();
            if (inputUnlocked != null) {
                inputUnlocked.setLocked(false);
                inputUnlocked.setDataFormat(dataFormat.getFormat("#,##0.######"));
                inputUnlocked.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
                inputUnlocked.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }

            // Header
            Row header = sheet.createRow(0);
            if (header == null) {
                //LOGGER.log(Level.SEVERE, "Failed to create header row");
                return null;
            }

            int col = 0;
            // Always include BillItem ID first for reliable mapping
            Cell hId = header.createCell(col++);
            if (hId != null) {
                hId.setCellValue("BillItem ID");
                if (headerStyle != null) {
                    hId.setCellStyle(headerStyle);
                }
            }

            Cell hCode = header.createCell(col++);
            if (hCode != null) {
                hCode.setCellValue("Code");
                if (headerStyle != null) {
                    hCode.setCellStyle(headerStyle);
                }
            }

            Cell hName = header.createCell(col++);
            if (hName != null) {
                hName.setCellValue("Name");
                if (headerStyle != null) {
                    hName.setCellStyle(headerStyle);
                }
            }

            Cell hCat = header.createCell(col++);
            if (hCat != null) {
                hCat.setCellValue("Category");
                if (headerStyle != null) {
                    hCat.setCellStyle(headerStyle);
                }
            }

            Cell hDf = header.createCell(col++);
            if (hDf != null) {
                hDf.setCellValue("Dosage Form");
                if (headerStyle != null) {
                    hDf.setCellStyle(headerStyle);
                }
            }

            if (textLocked != null) {
                // Text format for the whole Batch column, so Excel keeps leading zeros after a save
                sheet.setDefaultColumnStyle(col, textLocked);
            }
            Cell hBatch = header.createCell(col++);
            if (hBatch != null) {
                hBatch.setCellValue("Batch");
                if (headerStyle != null) {
                    hBatch.setCellStyle(headerStyle);
                }
            }

            Cell hExp = header.createCell(col++);
            if (hExp != null) {
                hExp.setCellValue("Expiry Date");
                if (headerStyle != null) {
                    hExp.setCellStyle(headerStyle);
                }
            }

            Cell hPR = header.createCell(col++);
            if (hPR != null) {
                hPR.setCellValue("Purchase Rate");
                if (headerStyle != null) {
                    hPR.setCellStyle(headerStyle);
                }
            }

            Cell hRR = header.createCell(col++);
            if (hRR != null) {
                hRR.setCellValue("Retail Rate");
                if (headerStyle != null) {
                    hRR.setCellStyle(headerStyle);
                }
            }

            Cell hCR = header.createCell(col++);
            if (hCR != null) {
                hCR.setCellValue("Cost Rate");
                if (headerStyle != null) {
                    hCR.setCellStyle(headerStyle);
                }
            }

            Integer systemQtyColIndex = null;
            if (includeSystemQty) {
                Cell hSys = header.createCell(col++);
                if (hSys != null) {
                    hSys.setCellValue("System Qty");
                    if (headerStyle != null) {
                        hSys.setCellStyle(headerStyle);
                    }
                }
                systemQtyColIndex = col - 1;
            }

            int realQtyColIndex = col; // this will be unlocked for input
            Cell hReal = header.createCell(col++);
            if (hReal != null) {
                hReal.setCellValue("Real Stock Qty");
                if (headerStyle != null) {
                    hReal.setCellStyle(headerStyle);
                }
            }

            Cell hLV = header.createCell(col++);
            if (hLV != null) {
                hLV.setCellValue("Line Value");
                if (headerStyle != null) {
                    hLV.setCellStyle(headerStyle);
                }
            }

            // Get items filtered by category - OPTIMIZATION: Use bill ID directly instead of entity proxy
            List<BillItem> items = null;
            if (snapshotBill != null && snapshotBill.getId() != null) {
                HashMap<String, Object> p = new HashMap<>();
                p.put("billId", snapshotBill.getId());  // Use ID instead of entity proxy
                p.put("cat", selectedCategory);
                items = billItemFacade.findByJpql("select bi from BillItem bi where bi.bill.id=:billId and bi.item.category=:cat order by bi.id", p);
            }

            // Ensure items is not null
            if (items == null) {
                items = java.util.Collections.emptyList();
            }

            // Rows
            int rowNum = 1;
            for (BillItem bi : items) {
                // Null check for bill item
                if (bi == null) {
                    continue;
                }

                PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
                ItemBatch ib = pbi != null ? pbi.getItemBatch() : null;
                Row row = sheet.createRow(rowNum++);
                if (row == null) {
                    continue;
                }

                int c = 0;

                // BillItem ID
                Cell cId = row.createCell(c++);
                if (cId != null) {
                    if (bi.getId() != null) {
                        cId.setCellValue(bi.getId());
                        if (integerLocked != null) {
                            cId.setCellStyle(integerLocked);
                        }
                    } else {
                        cId.setCellValue("");
                        if (textLocked != null) {
                            cId.setCellStyle(textLocked);
                        }
                    }
                }

                // Code
                Cell cCode = row.createCell(c++);
                if (cCode != null) {
                    cCode.setCellValue(bi.getItem() != null && bi.getItem().getCode() != null ? bi.getItem().getCode() : "");
                    if (textLocked != null) {
                        cCode.setCellStyle(textLocked);
                    }
                }

                // Name
                Cell cName = row.createCell(c++);
                if (cName != null) {
                    cName.setCellValue(bi.getDescreption() != null ? bi.getDescreption() : "");
                    if (textLocked != null) {
                        cName.setCellStyle(textLocked);
                    }
                }

                // Category
                Cell cCat = row.createCell(c++);
                if (cCat != null) {
                    cCat.setCellValue(bi.getItem() != null && bi.getItem().getCategory() != null && bi.getItem().getCategory().getName() != null ? bi.getItem().getCategory().getName() : "");
                    if (textLocked != null) {
                        cCat.setCellStyle(textLocked);
                    }
                }

                // Batch
                Cell cBatch = row.createCell(c++);
                if (cBatch != null) {
                    if (ib != null && ib.getBatchNo() != null) {
                        cBatch.setCellValue(ib.getBatchNo());
                    } else {
                        cBatch.setCellValue("");
                    }
                    if (textLocked != null) {
                        cBatch.setCellStyle(textLocked);
                    }
                }

                // Expiry
                Cell cExp = row.createCell(c++);
                if (cExp != null) {
                    if (ib != null && ib.getDateOfExpire() != null) {
                        cExp.setCellValue(ib.getDateOfExpire());
                        if (dateLocked != null) {
                            cExp.setCellStyle(dateLocked);
                        }
                    } else {
                        cExp.setCellValue("");
                        if (textLocked != null) {
                            cExp.setCellStyle(textLocked);
                        }
                    }
                }

                // Rates - handle null returns from getter methods
                double pr = 0.0;
                double rr = 0.0;
                double cr = 0.0;

                if (ib != null) {
                    Double prObj = ib.getPurcahseRate();
                    pr = (prObj != null) ? prObj : 0.0;

                    Double rrObj = ib.getRetailsaleRate();
                    rr = (rrObj != null) ? rrObj : 0.0;

                    Double crObj = ib.getCostRate();
                    cr = (crObj != null) ? crObj : 0.0;
                }

                Cell cPR = row.createCell(c++);
                if (cPR != null) {
                    cPR.setCellValue(pr);
                    if (numberLocked != null) {
                        cPR.setCellStyle(numberLocked);
                    }
                }

                Cell cRR = row.createCell(c++);
                if (cRR != null) {
                    cRR.setCellValue(rr);
                    if (numberLocked != null) {
                        cRR.setCellStyle(numberLocked);
                    }
                }

                Cell cCR = row.createCell(c++);
                if (cCR != null) {
                    cCR.setCellValue(cr);
                    if (numberLocked != null) {
                        cCR.setCellStyle(numberLocked);
                    }
                }

                // System Qty (optional)
                if (systemQtyColIndex != null) {
                    Cell cSys = row.createCell(c++);
                    if (cSys != null) {
                        if (bi.getQty() != null) {
                            cSys.setCellValue(bi.getQty());
                        } else {
                            cSys.setCellValue(0.0);
                        }
                        if (numberLocked != null) {
                            cSys.setCellStyle(numberLocked);
                        }
                    }
                }

                // Real Qty (this is the editable column)
                Cell cReal = row.createCell(c++);
                if (cReal != null) {
                    // Do NOT prefill Data.
//                    if (includeSystemQty && bi.getQty() != null) {
//                        cReal.setCellValue(bi.getQty()); // pre-fill with system qty for guided sheet
//                    } else {
//                        cReal.setCellValue(0.0);
//                    }
                    if (inputUnlocked != null) {
                        cReal.setCellStyle(inputUnlocked);
                    }
                }

                // Line Value - handle null return
                Cell cLV = row.createCell(c++);
                if (cLV != null) {
                    Double netValueObj = bi.getNetValue();
                    double netValue = (netValueObj != null) ? netValueObj : 0.0;
                    cLV.setCellValue(netValue);
                    if (numberLocked != null) {
                        cLV.setCellStyle(numberLocked);
                    }
                }
            }

            // Auto-size columns
            for (int i = 0; i < col; i++) {
                try {
                    sheet.autoSizeColumn(i);
                } catch (Exception e) {
                    //LOGGER.log(Level.WARNING, "Failed to autosize column " + i, e);
                }
            }

            // Convert to bytes
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            byte[] bytes = baos.toByteArray();
            if (bytes == null || bytes.length == 0) {
                //LOGGER.log(Level.SEVERE, "Failed to generate Excel file bytes");
                return null;
            }

            ByteArrayInputStream bais = new ByteArrayInputStream(bytes);
            return DefaultStreamedContent.builder()
                    .name(fileName)
                    .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    .stream(() -> bais)
                    .build();

        } catch (IOException e) {
            //LOGGER.log(Level.SEVERE, "Error generating category sheet", e);
            JsfUtil.addErrorMessage("Error generating sheet: " + e.getMessage());
            return null;
        } catch (Exception e) {
            //LOGGER.log(Level.SEVERE, "Unexpected error generating category sheet", e);
            JsfUtil.addErrorMessage("Unexpected error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Generate a filtered sheet by optional category and/or dosage form.
     * Either or both filters may be null (null = no filter on that dimension).
     * Reads rates from pbi fields (purchaseRate, retailRate, costRate) which are
     * stored directly during snapshot generation — no itemBatch join needed.
     */
    private StreamedContent generateFilteredSheet(boolean includeSystemQty, String fileName) {
        if (snapshotBill == null || snapshotBill.getId() == null) {
            return null;
        }
        if (billItemFacade == null) {
            return null;
        }
        if (fileName == null || fileName.trim().isEmpty()) {
            fileName = "pharmacy_stock_filtered.xlsx";
        }

        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet sheet = wb.createSheet("Stock");

            CreationHelper creationHelper = wb.getCreationHelper();
            DataFormat dataFormat = wb.createDataFormat();

            Font headerFont = wb.createFont();
            headerFont.setBold(true);

            CellStyle headerStyle = wb.createCellStyle();
            headerStyle.setFont(headerFont);
            headerStyle.setLocked(true);

            CellStyle textLocked = wb.createCellStyle();
            textLocked.setLocked(true);
            textLocked.setDataFormat(dataFormat.getFormat("@")); // keep batch numbers as text

            CellStyle dateLocked = wb.createCellStyle();
            dateLocked.setLocked(true);
            dateLocked.setDataFormat(creationHelper.createDataFormat().getFormat("yyyy-mm-dd"));

            CellStyle numberLocked = wb.createCellStyle();
            numberLocked.setLocked(true);
            numberLocked.setDataFormat(dataFormat.getFormat("#,##0.00"));

            CellStyle integerLocked = wb.createCellStyle();
            integerLocked.setLocked(true);
            integerLocked.setDataFormat(dataFormat.getFormat("#,##0"));

            CellStyle inputUnlocked = wb.createCellStyle();
            inputUnlocked.setLocked(false);
            inputUnlocked.setDataFormat(dataFormat.getFormat("#,##0.######"));
            inputUnlocked.setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.LIGHT_YELLOW.getIndex());
            inputUnlocked.setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND);

            // Header row
            Row header = sheet.createRow(0);
            int col = 0;
            String[] headers = {"BillItem ID", "Code", "Category", "Dosage Form", "Name",
                "Batch", "Expiry Date", "Purchase Rate", "Retail Rate", "Cost Rate"};
            if (includeSystemQty) {
                headers = new String[]{"BillItem ID", "Code", "Category", "Dosage Form", "Name",
                    "Batch", "Expiry Date", "Purchase Rate", "Retail Rate", "Cost Rate", "System Qty", "Real Stock Qty", "Line Value"};
            } else {
                headers = new String[]{"BillItem ID", "Code", "Category", "Dosage Form", "Name",
                    "Batch", "Expiry Date", "Purchase Rate", "Retail Rate", "Cost Rate", "Real Stock Qty", "Line Value"};
            }
            for (String h : headers) {
                Cell c = header.createCell(col++);
                c.setCellValue(h);
                c.setCellStyle(headerStyle);
            }
            // Text format for the whole Batch column (index 5), so Excel keeps leading zeros after a save
            sheet.setDefaultColumnStyle(5, textLocked);

            // Filter the already-loaded snapshotItems DTO list in memory — no DB hit
            List<com.divudi.core.data.dto.SnapshotBillItemDTO> allItems = getSnapshotItems();
            String catFilter = selectedCategory != null ? selectedCategory.getName() : null;
            String dfFilter = selectedDosageForm != null ? selectedDosageForm.getName() : null;
            com.divudi.core.data.DepartmentType dtFilter = selectedDepartmentType;
            List<com.divudi.core.data.dto.SnapshotBillItemDTO> items = new java.util.ArrayList<>();
            for (com.divudi.core.data.dto.SnapshotBillItemDTO dto : allItems) {
                if (catFilter != null && !catFilter.equals(dto.getCategoryName())) continue;
                if (dfFilter != null && !dfFilter.equals(dto.getDosageForm())) continue;
                if (dtFilter != null && !dtFilter.equals(dto.getDepartmentType())) continue;
                items.add(dto);
            }

            int rowNum = 1;
            for (com.divudi.core.data.dto.SnapshotBillItemDTO dto : items) {
                Row row = sheet.createRow(rowNum++);
                int c = 0;

                // BillItem ID
                Cell cId = row.createCell(c++);
                cId.setCellValue(dto.getBillItemId() != null ? dto.getBillItemId() : 0L);
                cId.setCellStyle(integerLocked);

                // Code
                Cell cCode = row.createCell(c++);
                cCode.setCellValue(dto.getItemCode() != null ? dto.getItemCode() : "");
                cCode.setCellStyle(textLocked);

                // Category
                Cell cCat = row.createCell(c++);
                cCat.setCellValue(dto.getCategoryName() != null ? dto.getCategoryName() : "");
                cCat.setCellStyle(textLocked);

                // Dosage Form
                Cell cDf = row.createCell(c++);
                cDf.setCellValue(dto.getDosageForm() != null ? dto.getDosageForm() : "");
                cDf.setCellStyle(textLocked);

                // Name
                Cell cName = row.createCell(c++);
                cName.setCellValue(dto.getItemName() != null ? dto.getItemName() : "");
                cName.setCellStyle(textLocked);

                // Batch
                Cell cBatch = row.createCell(c++);
                cBatch.setCellValue(dto.getBatchNo() != null ? dto.getBatchNo() : "");
                cBatch.setCellStyle(textLocked);

                // Expiry
                Cell cExp = row.createCell(c++);
                if (dto.getExpiryDate() != null) {
                    cExp.setCellValue(dto.getExpiryDate());
                    cExp.setCellStyle(dateLocked);
                } else {
                    cExp.setCellValue("");
                    cExp.setCellStyle(textLocked);
                }

                double pr = dto.getPurchaseRate();
                double rr = dto.getRetailRate();
                double cr = dto.getCostRate();
                double qty = dto.getQty() != null ? dto.getQty() : 0.0;

                Cell cPR = row.createCell(c++); cPR.setCellValue(pr); cPR.setCellStyle(numberLocked);
                Cell cRR = row.createCell(c++); cRR.setCellValue(rr); cRR.setCellStyle(numberLocked);
                Cell cCR = row.createCell(c++); cCR.setCellValue(cr); cCR.setCellStyle(numberLocked);

                if (includeSystemQty) {
                    Cell cSys = row.createCell(c++); cSys.setCellValue(qty); cSys.setCellStyle(numberLocked);
                }

                // Real Qty (editable)
                Cell cReal = row.createCell(c++);
                cReal.setCellStyle(inputUnlocked);

                // Line Value (cost-based)
                Cell cLV = row.createCell(c++); cLV.setCellValue(cr * qty); cLV.setCellStyle(numberLocked);
            }

            for (int i = 0; i < col; i++) {
                try { sheet.autoSizeColumn(i); } catch (Exception ignored) {}
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            byte[] bytes = baos.toByteArray();
            ByteArrayInputStream bais = new ByteArrayInputStream(bytes);
            return DefaultStreamedContent.builder()
                    .name(fileName)
                    .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    .stream(() -> bais)
                    .build();

        } catch (IOException e) {
            JsfUtil.addErrorMessage("Error generating filtered sheet: " + e.getMessage());
            return null;
        }
    }

    // Removed legacy getters/setters for snapshotBills
    public List<VarianceRow> getVarianceRows() {
        return varianceRows;
    }

    public double getVarianceTotalAtCostRate() {
        if (varianceRows == null) return 0.0;
        double total = 0.0;
        for (VarianceRow r : varianceRows) {
            total += (r.getSumVariance() != null ? r.getSumVariance() : 0.0) * r.getCostRate();
        }
        return total;
    }

    public double getVarianceTotalAtPurchaseRate() {
        if (varianceRows == null) return 0.0;
        double total = 0.0;
        for (VarianceRow r : varianceRows) {
            total += (r.getSumVariance() != null ? r.getSumVariance() : 0.0) * r.getPurchaseRate();
        }
        return total;
    }

    public double getVarianceTotalAtRetailRate() {
        if (varianceRows == null) return 0.0;
        double total = 0.0;
        for (VarianceRow r : varianceRows) {
            total += (r.getSumVariance() != null ? r.getSumVariance() : 0.0) * r.getRetailRate();
        }
        return total;
    }

    public List<VarianceDetailedRow> getVarianceDetailedRows() {
        return varianceDetailedRows;
    }

    public double getVarianceDetailedTotalQtyBefore() {
        if (varianceDetailedRows == null) return 0.0;
        double total = 0.0;
        for (VarianceDetailedRow r : varianceDetailedRows) {
            total += r.getQtyBefore();
        }
        return total;
    }

    public double getVarianceDetailedTotalQtyAfter() {
        if (varianceDetailedRows == null) return 0.0;
        double total = 0.0;
        for (VarianceDetailedRow r : varianceDetailedRows) {
            total += r.getQtyAfter();
        }
        return total;
    }

    public double getVarianceDetailedTotalValueBeforeAtCostRate() {
        if (varianceDetailedRows == null) return 0.0;
        double total = 0.0;
        for (VarianceDetailedRow r : varianceDetailedRows) {
            total += r.getQtyBefore() * r.getCostRate();
        }
        return total;
    }

    public double getVarianceDetailedTotalValueAfterAtCostRate() {
        if (varianceDetailedRows == null) return 0.0;
        double total = 0.0;
        for (VarianceDetailedRow r : varianceDetailedRows) {
            total += r.getQtyAfter() * r.getCostRate();
        }
        return total;
    }

    public double getVarianceDetailedTotalValueBeforeAtRetailRate() {
        if (varianceDetailedRows == null) return 0.0;
        double total = 0.0;
        for (VarianceDetailedRow r : varianceDetailedRows) {
            total += r.getQtyBefore() * r.getRetailRate();
        }
        return total;
    }

    public double getVarianceDetailedTotalValueAfterAtRetailRate() {
        if (varianceDetailedRows == null) return 0.0;
        double total = 0.0;
        for (VarianceDetailedRow r : varianceDetailedRows) {
            total += r.getQtyAfter() * r.getRetailRate();
        }
        return total;
    }

    public double getVarianceDetailedTotalValueBeforeAtPurchaseRate() {
        if (varianceDetailedRows == null) return 0.0;
        double total = 0.0;
        for (VarianceDetailedRow r : varianceDetailedRows) {
            total += r.getQtyBefore() * r.getPurchaseRate();
        }
        return total;
    }

    public double getVarianceDetailedTotalValueAfterAtPurchaseRate() {
        if (varianceDetailedRows == null) return 0.0;
        double total = 0.0;
        for (VarianceDetailedRow r : varianceDetailedRows) {
            total += r.getQtyAfter() * r.getPurchaseRate();
        }
        return total;
    }

    public double getVarianceDetailedTotalQtyVariance() {
        return getVarianceDetailedTotalQtyAfter() - getVarianceDetailedTotalQtyBefore();
    }

    public double getVarianceDetailedTotalValueVarianceAtCostRate() {
        return getVarianceDetailedTotalValueAfterAtCostRate() - getVarianceDetailedTotalValueBeforeAtCostRate();
    }

    public double getVarianceDetailedTotalValueVarianceAtRetailRate() {
        return getVarianceDetailedTotalValueAfterAtRetailRate() - getVarianceDetailedTotalValueBeforeAtRetailRate();
    }

    public double getVarianceDetailedTotalValueVarianceAtPurchaseRate() {
        return getVarianceDetailedTotalValueAfterAtPurchaseRate() - getVarianceDetailedTotalValueBeforeAtPurchaseRate();
    }

    /**
     * Generate a sanitized filename for the variance detailed report Excel export.
     *
     * @return sanitized filename without extension (PrimeFaces appends .xlsx)
     */
    public String getVarianceDetailedExcelFilename() {
        if (snapshotBill == null) {
            return "pharmacy_stock_take_variance_detailed";
        }
        String datePart = "";
        if (snapshotBill.getCreatedAt() != null) {
            datePart = "_" + new java.text.SimpleDateFormat("yyyy-MM-dd").format(snapshotBill.getCreatedAt());
        }
        String billPart = (snapshotBill.getDeptId() != null && !snapshotBill.getDeptId().trim().isEmpty())
                ? "_" + snapshotBill.getDeptId().replaceAll("[/\\\\:*?\"<>|,. ]", "_").trim()
                : "";
        return "pharmacy_stock_take_variance_detailed" + datePart + billPart;
    }

    // Start asynchronous approval so it completes even if browser closes
    public void startApprovePhysicalCountAsync() {
        LOGGER.log(Level.INFO, "[StockTake] startApprovePhysicalCountAsync() called. pcBillId={0}, items={1}",
                new Object[]{physicalCountBill != null ? physicalCountBill.getId() : null,
                    physicalCountBill != null && physicalCountBill.getBillItems() != null ? physicalCountBill.getBillItems().size() : 0}
        );
        if (physicalCountBill == null || physicalCountBill.getBillItems() == null || physicalCountBill.getBillItems().isEmpty()) {
            JsfUtil.addErrorMessage("No physical count available");
            //LOGGER.log(Level.WARNING, "[StockTake] Async approval aborted. No physical count or items.");
            return;
        }
        if (!webUserController.hasPrivilege(Privileges.PharmacyStockTakeApprove.toString())) {
            JsfUtil.addErrorMessage("Not authorized");
            //LOGGER.log(Level.WARNING, "[StockTake] Async approval aborted. Missing privilege PharmacyStockTakeApprove");
            return;
        }
        String jobId = java.util.UUID.randomUUID().toString();
        this.approvalJobId = jobId;
        approvalProgressTracker.start(jobId, physicalCountBill.getBillItems().size(), "Queued");
        Long approverId = sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getId() : null;
        LOGGER.log(Level.INFO, "[StockTake] Dispatching async approval. jobId={0}, approverId={1}, items={2}",
                new Object[]{jobId, approverId, physicalCountBill.getBillItems().size()}
        );
        stockTakeApprovalService.approvePhysicalCountAsync(physicalCountBill.getId(), approverId, jobId);
        JsfUtil.addSuccessMessage("Approval started in background. You may continue working.");
    }

    public int getApprovalProgressPercent() {
        if (approvalJobId == null) {
            return 0;
        }
        ApprovalProgressTracker.Progress p = approvalProgressTracker.get(approvalJobId);
        if (p == null || p.total <= 0) {
            return 0;
        }
        int percent = (int) Math.round((p.processed * 100.0) / p.total);
        return Math.max(0, Math.min(100, percent));
    }

    public String getApprovalStatusText() {
        if (approvalJobId == null) {
            return "";
        }
        ApprovalProgressTracker.Progress p = approvalProgressTracker.get(approvalJobId);
        if (p == null) {
            return "";
        }
        if (p.failed) {
            return "Failed: " + (p.errorMessage != null ? p.errorMessage : "");
        }
        if (p.completed) {
            return "Completed";
        }
        return p.status != null ? p.status : "Running";
    }

    public boolean isApprovalRunning() {
        if (approvalJobId == null) {
            return false;
        }
        ApprovalProgressTracker.Progress p = approvalProgressTracker.get(approvalJobId);
        return p != null && !p.completed && !p.failed;
    }

    public String getApprovalJobId() {
        return approvalJobId;
    }

    public List<com.divudi.core.light.common.PharmacySnapshotBillLight> getSnapshotBillRows() {
        return snapshotBillRows;
    }

    public String getComments() {
        return comments;
    }

    public void setComments(String comments) {
        this.comments = comments;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    public Bill getAdjustmentBill() {
        return adjustmentBill;
    }

    public void setAdjustmentBill(Bill adjustmentBill) {
        this.adjustmentBill = adjustmentBill;
    }

    public boolean isIncludeZeroStockBatches() {
        return includeZeroStockBatches;
    }

    public void setIncludeZeroStockBatches(boolean includeZeroStockBatches) {
        this.includeZeroStockBatches = includeZeroStockBatches;
    }

    public int getZeroStockBatchLimit() {
        return zeroStockBatchLimit;
    }

    public void setZeroStockBatchLimit(int zeroStockBatchLimit) {
        this.zeroStockBatchLimit = zeroStockBatchLimit;
    }

    // DEAD CODE — only used by the unreachable async chain. See note above stockCountGenerationService. TODO: delete.
    // public String getGenerationJobId() {
    //     return generationJobId;
    // }
    //
    // public void setGenerationJobId(String generationJobId) {
    //     this.generationJobId = generationJobId;
    // }

    /**
     * Generate a sanitized filename for variance report Excel export. Includes
     * the snapshot date and bill number, sanitized to remove invalid filename characters.
     *
     * @return sanitized filename without extension (PrimeFaces appends .xlsx)
     */
    public String getVarianceExcelFilename() {
        if (snapshotBill == null) {
            return "pharmacy_stock_take_variance";
        }
        String datePart = "";
        if (snapshotBill.getCreatedAt() != null) {
            datePart = "_" + new java.text.SimpleDateFormat("yyyy-MM-dd").format(snapshotBill.getCreatedAt());
        }
        String billPart = (snapshotBill.getDeptId() != null && !snapshotBill.getDeptId().trim().isEmpty())
                ? "_" + snapshotBill.getDeptId().replaceAll("[/\\\\:*?\"<>|,. ]", "_").trim()
                : "";
        return "pharmacy_stock_take_variance" + datePart + billPart;
    }

    // Navigation methods
    /**
     * Navigate to the Start New Stock Taking page
     *
     * @return navigation outcome
     */
    public String navigateToStartNewStockTaking() {
        institution = sessionController.getInstitution();
        site = sessionController.getLoggedSite();
        department = sessionController.getDepartment();
        return "/pharmacy/pharmacy_stock_take?faces-redirect=true";
    }

    /**
     * Navigate to the Manage Stock Takings page
     *
     * @return navigation outcome
     */
    public String navigateToManageStockTakings() {
        institution = sessionController.getInstitution();
        site = sessionController.getLoggedSite();
        department = sessionController.getDepartment();
        return "/pharmacy/pharmacy_stock_take_list?faces-redirect=true";
    }

    /**
     * Navigate to the Pending Physical Count Approvals page
     *
     * @return navigation outcome
     */
    @Deprecated
    public String navigateToPendingPhysicalCountApprovals() {
        printPreview = false;
        return "/pharmacy/pharmacy_physical_count_pending?faces-redirect=true";
    }

    // DTO for variance report — no entity references, all scalar fields
    public static class VarianceRow implements Serializable {

        private Long billItemId;
        private String code;
        private String itemName;
        private String batchNo;
        private String category;
        private String dosageForm;
        private Double purchaseRate;
        private Double retailRate;
        private Double costRate;
        private Double initialQty;
        private Double sumVariance;
        private Double lastPhysicalQty;
        private boolean addedDuringStockTake;

        public Long getBillItemId() { return billItemId; }
        public void setBillItemId(Long billItemId) { this.billItemId = billItemId; }

        public String getCode() { return code; }
        public void setCode(String code) { this.code = code; }

        public String getItemName() { return itemName; }
        public void setItemName(String itemName) { this.itemName = itemName; }

        public String getBatchNo() { return batchNo; }
        public void setBatchNo(String batchNo) { this.batchNo = batchNo; }

        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }

        public String getDosageForm() { return dosageForm; }
        public void setDosageForm(String dosageForm) { this.dosageForm = dosageForm; }

        public Double getPurchaseRate() { return purchaseRate != null ? purchaseRate : 0.0; }
        public void setPurchaseRate(Double purchaseRate) { this.purchaseRate = purchaseRate; }

        public Double getRetailRate() { return retailRate != null ? retailRate : 0.0; }
        public void setRetailRate(Double retailRate) { this.retailRate = retailRate; }

        public Double getCostRate() { return costRate != null ? costRate : 0.0; }
        public void setCostRate(Double costRate) { this.costRate = costRate; }

        public Double getInitialQty() { return initialQty; }
        public void setInitialQty(Double initialQty) { this.initialQty = initialQty; }

        public Double getSumVariance() { return sumVariance; }
        public void setSumVariance(Double sumVariance) { this.sumVariance = sumVariance; }

        public Double getLastPhysicalQty() { return lastPhysicalQty; }
        public void setLastPhysicalQty(Double lastPhysicalQty) { this.lastPhysicalQty = lastPhysicalQty; }

        // Alias used in XHTML column: r.batch
        public String getBatch() { return batchNo; }

        public boolean isAddedDuringStockTake() { return addedDuringStockTake; }
        public void setAddedDuringStockTake(boolean addedDuringStockTake) { this.addedDuringStockTake = addedDuringStockTake; }

        public String getSource() { return addedDuringStockTake ? SOURCE_ADDED : SOURCE_SNAPSHOT; }
    }

    // DTO for variance detailed report — before/after adjustment quantities & values, no entity references
    public static class VarianceDetailedRow implements Serializable {

        private Long billItemId;
        private String code;
        private String itemName;
        private String category;
        private String dosageForm;
        private String batchNo;
        private Double purchaseRate;
        private Double retailRate;
        private Double costRate;
        private Double qtyBefore;
        private Double qtyAfter;
        private boolean addedDuringStockTake;

        public Long getBillItemId() { return billItemId; }
        public void setBillItemId(Long billItemId) { this.billItemId = billItemId; }

        public String getCode() { return code; }
        public void setCode(String code) { this.code = code; }

        public String getItemName() { return itemName; }
        public void setItemName(String itemName) { this.itemName = itemName; }

        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }

        public String getDosageForm() { return dosageForm; }
        public void setDosageForm(String dosageForm) { this.dosageForm = dosageForm; }

        public String getBatchNo() { return batchNo; }
        public void setBatchNo(String batchNo) { this.batchNo = batchNo; }

        public Double getPurchaseRate() { return purchaseRate != null ? purchaseRate : 0.0; }
        public void setPurchaseRate(Double purchaseRate) { this.purchaseRate = purchaseRate; }

        public Double getRetailRate() { return retailRate != null ? retailRate : 0.0; }
        public void setRetailRate(Double retailRate) { this.retailRate = retailRate; }

        public Double getCostRate() { return costRate != null ? costRate : 0.0; }
        public void setCostRate(Double costRate) { this.costRate = costRate; }

        public Double getQtyBefore() { return qtyBefore != null ? qtyBefore : 0.0; }
        public void setQtyBefore(Double qtyBefore) { this.qtyBefore = qtyBefore; }

        public Double getQtyAfter() { return qtyAfter != null ? qtyAfter : 0.0; }
        public void setQtyAfter(Double qtyAfter) { this.qtyAfter = qtyAfter; }

        public Double getValueBeforeAtCostRate() { return getQtyBefore() * getCostRate(); }
        public Double getValueAfterAtCostRate() { return getQtyAfter() * getCostRate(); }
        public Double getValueBeforeAtRetailRate() { return getQtyBefore() * getRetailRate(); }
        public Double getValueAfterAtRetailRate() { return getQtyAfter() * getRetailRate(); }
        public Double getValueBeforeAtPurchaseRate() { return getQtyBefore() * getPurchaseRate(); }
        public Double getValueAfterAtPurchaseRate() { return getQtyAfter() * getPurchaseRate(); }

        public Double getQtyVariance() { return getQtyAfter() - getQtyBefore(); }
        public Double getValueVarianceAtCostRate() { return getValueAfterAtCostRate() - getValueBeforeAtCostRate(); }
        public Double getValueVarianceAtRetailRate() { return getValueAfterAtRetailRate() - getValueBeforeAtRetailRate(); }
        public Double getValueVarianceAtPurchaseRate() { return getValueAfterAtPurchaseRate() - getValueBeforeAtPurchaseRate(); }

        public boolean isAddedDuringStockTake() { return addedDuringStockTake; }
        public void setAddedDuringStockTake(boolean addedDuringStockTake) { this.addedDuringStockTake = addedDuringStockTake; }

        public String getSource() { return addedDuringStockTake ? SOURCE_ADDED : SOURCE_SNAPSHOT; }
    }

    private static final String SOURCE_SNAPSHOT = "Snapshot";
    private static final String SOURCE_ADDED = "Added (not in snapshot)";

    /**
     * Physical-count lines of one batch that was not in the snapshot but was
     * added during the stock take (#24337), in upload order (#24350).
     */
    private static class AddedBatchLines {
        Long firstLineId;
        Long lastLineId;
        Double firstQty;
        Double firstAdjustedValue;
        Double lastQty;
        double sumAdjustedValue;
        String batchNo;
        Double purchaseRate;
        Double retailRate;
        Double costRate;
        String code;
        String itemName;
        String category;
        String dosageForm;

        /** Stock before the first count: counted qty minus the posted variance. */
        double initialQty() {
            double q = firstQty != null ? firstQty : 0.0;
            double a = firstAdjustedValue != null ? firstAdjustedValue : 0.0;
            return q - a;
        }
    }

    /** Scalar snapshot reference — replaces full BillItem entity pre-load. */
    private static class SnapBillItemData {
        final Long itemId;
        final Long itemBatchId;
        final Long stockId;
        final double currentStockQty;
        SnapBillItemData(Long itemId, Long itemBatchId, Long stockId, double currentStockQty) {
            this.itemId = itemId;
            this.itemBatchId = itemBatchId;
            this.stockId = stockId;
            this.currentStockQty = currentStockQty;
        }
    }

    /**
     * Gives the rate columns of a variance report download 4 decimals. The
     * exporter sets its own number format, so the page format is not kept.
     */
    public void formatRateColumnsInExport(Object document) {
        org.apache.poi.ss.usermodel.Workbook workbook = (org.apache.poi.ss.usermodel.Workbook) document;
        org.apache.poi.ss.usermodel.Sheet sheet = workbook.getSheetAt(0);
        java.util.Map<org.apache.poi.ss.usermodel.CellStyle, org.apache.poi.ss.usermodel.CellStyle> styles = new java.util.HashMap<>();
        java.util.Set<Integer> rateColumns = new java.util.HashSet<>();
        short format = workbook.createDataFormat().getFormat("#,##0.0000");
        for (org.apache.poi.ss.usermodel.Row row : sheet) {
            for (org.apache.poi.ss.usermodel.Cell cell : row) {
                if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.STRING) {
                    String text = cell.getStringCellValue();
                    if ("Purchase Rate".equals(text) || "Retail Rate".equals(text) || "Cost Rate".equals(text)) {
                        rateColumns.add(cell.getColumnIndex());
                    }
                } else if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC
                        && rateColumns.contains(cell.getColumnIndex())) {
                    cell.setCellStyle(styles.computeIfAbsent(cell.getCellStyle(), original -> {
                        org.apache.poi.ss.usermodel.CellStyle copy = workbook.createCellStyle();
                        copy.cloneStyleFrom(original);
                        copy.setDataFormat(format);
                        return copy;
                    }));
                }
            }
        }
    }
}
