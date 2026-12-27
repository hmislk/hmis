/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.pharmacy;

import com.divudi.service.ItemAuditHelper;
import com.divudi.bean.common.CategoryController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.ItemController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.facade.BillItemFacade;

import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.ItemSupplierPrices;
import com.divudi.core.data.ItemType;
import com.divudi.core.data.SymanticType;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.PharmacyBean;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.Vmp;
import com.divudi.core.entity.pharmacy.Vtm;
import com.divudi.core.entity.pharmacy.VirtualProductIngredient;
import com.divudi.core.facade.AmpFacade;
import com.divudi.core.facade.StockFacade;
import com.divudi.core.facade.VmpFacade;
import com.divudi.core.facade.VirtualProductIngredientFacade;
import com.divudi.core.data.dto.AmpDto;
import com.divudi.core.facade.AuditEventFacade;
import com.divudi.bean.common.AuditEventController;
import com.divudi.core.entity.AuditEvent;
import com.divudi.service.AuditService;
import javax.persistence.TemporalType;

import java.io.Serializable;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.event.TabChangeEvent;
import org.primefaces.model.file.UploadedFile;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.util.Iterator;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class AmpController implements Serializable {
    @EJB
    private ItemAuditHelper itemAuditHelper;

    private static final long serialVersionUID = 1L;

    @EJB
    private AmpFacade ejbFacade;
    @EJB
    BillNumberGenerator billNumberBean;
    @EJB
    private VmpFacade vmpFacade;
    @EJB
    private VirtualProductIngredientFacade vivFacade;
    @EJB
    PharmacyBean pharmacyBean;
    @EJB
    StockFacade stockFacade;

    List<Amp> selectedItems;
    private Amp current;
    private Vtm vtm;
    private List<Amp> items = null;
    String selectText = "";
    private String tabId = "tabVmp";
    private VirtualProductIngredient addingVtmInVmp;
    private Vmp currentVmp;

    List<Amp> itemsByCode = null;
    List<Amp> listToRemove = null;
    Department department;
    List<Amp> itemList;
    List<ItemSupplierPrices> itemSupplierPrices;

    @Inject
    SessionController sessionController;
    @Inject
    ItemsDistributorsController itemDistributorsController;
    @Inject
    CategoryController categoryController;
    @Inject
    VmpController vmpController;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private ItemController itemController;
    @Inject
    private WebUserController webUserController;
    @EJB
    private BillItemFacade billItemFacade;

    // Retire / un-retire (issue 25459): reason and the warning figures shown before retiring
    private String retireReason;
    private double retireStockQty;
    private long retireBillItemCount;
    private Long retirePreparedAmpId;
    private Long unretirePreparedAmpId;

    // Audit-related injections
    @Inject
    private AuditService auditService;
    @EJB
    private AuditEventFacade auditEventFacade;
    @Inject
    private AuditEventController auditEventController;

    private boolean duplicateCode;
    private boolean editable;

    // DTO Management fields
    private AmpDto selectedAmpDto;
    private List<AmpDto> ampDtos;
    private List<AmpDto> pharmacyAmpListDtos;
    private List<AuditEvent> ampAuditEvents;

    // Filter state for active/inactive AMPs - using string like VMP
    private String filterStatus = "active"; // "active", "inactive", "retired", "all"

    private UploadedFile file;

    public UploadedFile getFile() {
        return file;
    }

    public void setFile(UploadedFile file) {
        this.file = file;
    }


    public String navigateToCreateItemList() {
        return "/pharmacy/list_amps?faces-redirect=true"; // Then navigate
    }

    public String navigateToCreateMedicineList() {
        return "/pharmacy/list_medicines?faces-redirect=true"; // Then navigate
    }

    public void uploadAmps() {
        try {
            Workbook workbook = new XSSFWorkbook(file.getInputStream());
            Sheet datatypeSheet = workbook.getSheetAt(0);
            Iterator<Row> iterator = datatypeSheet.iterator();

            while (iterator.hasNext()) {
                Row currentRow = iterator.next();
                Cell categoryNameCell = currentRow.getCell(0); // adjust the index as per your Excel file structure
                Cell vmpNameCell = currentRow.getCell(1); // adjust the index as per your Excel file structure
                Cell ampNameCell = currentRow.getCell(2); // adjust the index as per your Excel file structure
                Cell ampCodeCell = currentRow.getCell(3);
                Cell ampBarCodeCell = currentRow.getCell(4);

                String categoryName = categoryNameCell.getStringCellValue();
                String vmpName = vmpNameCell.getStringCellValue();
                String ampName = ampNameCell.getStringCellValue();
                String ampCode = null;
                if (ampCodeCell.getCellType() == CellType.STRING) {
                    ampCode = ampCodeCell.getStringCellValue();
                } else if (ampCodeCell.getCellType() == CellType.NUMERIC) {
                    double numericCellValue = ampCodeCell.getNumericCellValue();
                    ampCode = BigDecimal.valueOf(numericCellValue).toPlainString();
                }
                String ampBarcode = "";
                if (ampBarCodeCell.getCellType() == CellType.STRING) {
                    ampBarcode = ampBarCodeCell.getStringCellValue();
                } else if (ampBarCodeCell.getCellType() == CellType.NUMERIC) {
                    double numericCellValue = ampBarCodeCell.getNumericCellValue();
                    ampBarcode = BigDecimal.valueOf(numericCellValue).toPlainString();
                }

                Category cat = categoryController.findAndCreateCategoryByName(categoryName);
                Vmp vmp = vmpController.findOrCreateVmpByName(vmpName);

                Amp amp;

                amp = findAmpByName(ampName);
                if (amp == null) {
                    amp = new Amp();
                }
                Map<String, Object> beforeNames = amp.getId() == null ? null : ItemAuditHelper.snapshot(amp);
                amp.setCategory(cat);
                amp.setVmp(vmp);
                amp.setName(ampName);
                amp.setCode(ampCode);
                amp.setBarcode(ampBarcode);
                amp.setSymanticType(SymanticType.Pharmacologic_Substance);
                if (amp.getId() == null) {
                    getFacade().create(amp);
                } else {
                    getFacade().edit(amp);
                }
                itemAuditHelper.logSave(beforeNames, amp, getSessionController().getLoggedUser(), "UI upload");
            }

            workbook.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public String navigateToListAllAmps() {
        String jpql = "Select amp "
                + " from Amp amp "
                + " where amp.retired=:ret "
                + " and amp.departmentType=:dep "
                + " order by amp.name";
        Map m = new HashMap();
        m.put("ret", false);
        m.put("dep", DepartmentType.Pharmacy);
        items = getFacade().findByJpql(jpql, m);
        return "/emr/reports/amps?faces-redirect=true";
    }

    public Amp findOrCreateAmpByName(String ampName) {
        String jpql = "Select amp "
                + " from Amp amp "
                + " where amp.retired=:ret "
                + " and amp.name=:ampName "
                + " and amp.departmentType=:dep "
                + " order by amp.name";
        Map m = new HashMap();
        m.put("ret", false);
        m.put("ampName", ampName);
        m.put("dep", DepartmentType.Pharmacy);
        Amp amp = getFacade().findFirstByJpql(jpql, m);
        if (amp == null) {
            amp = new Amp();
            amp.setName(ampName);
            amp.setDepartmentType(DepartmentType.Pharmacy); // Set to Pharmacy
            amp.setItemType(ItemType.Amp);
            amp.setSymanticType(SymanticType.Pharmacologic_Substance);
            getFacade().create(amp);
            itemAuditHelper.logCreate(amp, getSessionController().getLoggedUser(), "UI find-or-create");
        }
        return amp;
    }

    public void fillItemsForItemSupplierPrices() {
        List<Amp> amps = getLongCodeItems();
        itemSupplierPrices = new ArrayList<>();
        for (Amp a : amps) {
            ItemSupplierPrices p = new ItemSupplierPrices();
            p.setItem(a);
            p.setAmp(a);
            p.setVmp(a.getVmp());
            itemSupplierPrices.add(p);
        }
//        for (ItemSupplierPrices p : itemSupplierPrices) {
//            p.setPp(getPharmacyBean().getLastPurchaseRate(p.getAmp()));
//        }
//        for (ItemSupplierPrices p : itemSupplierPrices) {
//            p.setSp(getPharmacyBean().getLastRetailRate(p.getAmp()));
//        }
//        for (ItemSupplierPrices p : itemSupplierPrices) {
//            p.setSupplier(itemDistributorsController.getDistributor(p.getAmp()));
//        }
    }

    public void fillPricesForItemSupplierPrices() {
//        List<Amp> amps = getLongCodeItems();
//        itemSupplierPrices = new ArrayList<>();
//        for (Amp a : amps) {
//            ItemSupplierPrices p = new ItemSupplierPrices();
//            p.setItem(a);
//            p.setAmp(a);
//            p.setVmp(a.getVmp());
//            itemSupplierPrices.add(p);
//        }
        for (ItemSupplierPrices p : itemSupplierPrices) {
            p.setPp(getPharmacyBean().getLastPurchaseRate(p.getAmp()));
            p.setSp(getPharmacyBean().getLastRetailRate(p.getAmp()));
        }
//        for (ItemSupplierPrices p : itemSupplierPrices) {
//            p.setSupplier(itemDistributorsController.getDistributor(p.getAmp()));
//        }
    }

    public void fillSuppliersForItemSupplierPrices() {
        for (ItemSupplierPrices p : itemSupplierPrices) {
            p.setSupplier(itemDistributorsController.getDistributor(p.getAmp()));
        }
    }

    public List<Amp> getListToRemove() {
        if (listToRemove == null) {
            listToRemove = new ArrayList<>();
        }
        return listToRemove;
    }

    public void setListToRemove(List<Amp> listToRemove) {
        this.listToRemove = listToRemove;
    }

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public PharmacyBean getPharmacyBean() {
        return pharmacyBean;
    }

    public void setPharmacyBean(PharmacyBean pharmacyBean) {
        this.pharmacyBean = pharmacyBean;
    }

    public StockFacade getStockFacade() {
        return stockFacade;
    }

    public void setStockFacade(StockFacade stockFacade) {
        this.stockFacade = stockFacade;
    }

    public List<Amp> getItemList() {
        return itemList;
    }

    public void setItemList(List<Amp> itemList) {
        this.itemList = itemList;
    }

    public double fetchStockQty(Item item) {

        String sql;
        Map m = new HashMap();
        m.put("i", item);
        sql = "select sum(s.stock) from Stock s where s.itemBatch.item=:i";
        return getStockFacade().findDoubleByJpql(sql, m);
    }

    public void removeSelectedItems() {
        for (Amp s : getListToRemove()) {
            double qty = fetchStockQty(s);

            if (qty != 0) {
                JsfUtil.addErrorMessage(s.getName() + " NOT Removed Beacause there is stock");
                continue;
            }

            Map<String, Object> beforeData = createAuditMap(s);
            s.setRetired(true);
            s.setRetiredAt(new Date());
            s.setRetireComments("Bulk Remove");
            s.setRetirer(getSessionController().getLoggedUser());
            getFacade().edit(s);
            auditService.logAudit(beforeData, createAuditMap(s),
                    getSessionController().getLoggedUser(),
                    "Amp", "Retire AMP (bulk remove, no stock)", s.getId());
        }

        listToRemove = null;
        createItemList();
    }

    public void createMedicineList() {
        Map m = new HashMap();
        m.put("dep", DepartmentType.Pharmacy);
        String sql = "select c from PharmaceuticalItem c "
                + " where c.retired=false "
                + " and (c.departmentType is null "
                + " or c.departmentType=:dep) "
                + " order by c.name";

        items = getFacade().findByJpql(sql, m);
    }

    public void createItemList() {
        Map m = new HashMap();
        m.put("dep", DepartmentType.Pharmacy);
        String sql = "select c from Amp c "
                + " where c.retired=false "
                + " and (c.departmentType is null "
                + " or c.departmentType=:dep) "
                + " order by c.name";

        items = getFacade().findByJpql(sql, m);
    }

    public void createItemListPharmacy() {
        Map m = new HashMap();
        m.put("dep", DepartmentType.Store);
        m.put("dep2", DepartmentType.Inventry);
        String sql = "select c from Amp c "
                + " where c.retired=false "
                + " and (c.departmentType is null "
                + " or c.departmentType!=:dep "
                + " or c.departmentType!=:dep2 )"
                + " order by c.name ";

        items = getFacade().findByJpql(sql, m);
    }

    public List<Amp> deleteOrNotItem(boolean b, DepartmentType dt) {
        Map m = new HashMap();
        String sql = " select c from Amp c where "
                + " (c.departmentType is null"
                + " or c.departmentType!=:dt )";
        if (b) {
            sql += " and c.retired=false ";
        } else {
            sql += " and c.retired=true ";
        }
        m.put("dt", dt);
        return getFacade().findByJpql(sql, m);
    }

    public List<Amp> deleteOrNotStoreItem(boolean b, DepartmentType dt) {
        Map m = new HashMap();
        String sql = " select c from Amp c where "
                + " c.departmentType=:dt ";
        if (b) {
            sql += " and c.retired=false ";
        } else {
            sql += " and c.retired=true ";
        }
        m.put("dt", dt);
        return getFacade().findByJpql(sql, m);
    }

    public void pharmacyDeleteItem() {
        itemList = deleteOrNotItem(false, DepartmentType.Store);
    }

    public void pharmacyNoDeleteItem() {
        itemList = deleteOrNotItem(true, DepartmentType.Store);
    }

    public void storeDeleteItem() {
        itemList = deleteOrNotStoreItem(false, DepartmentType.Store);
    }

    public void storeNoDeleteItem() {
        itemList = deleteOrNotStoreItem(true, DepartmentType.Store);
    }

    public void onTabChange(TabChangeEvent event) {
        setTabId(event.getTab().getId());
    }

    public List<Amp> getSelectedItems() {
        if (selectText.trim().isEmpty()) {
            selectedItems = getFacade().findByJpql("select c from Amp c where c.retired=false order by c.name");
        } else {
            selectedItems = getFacade().findByJpql("select c from Amp c where c.retired=false and (c.name) like :q order by c.name", java.util.Map.of("q", "%" + getSelectText().toUpperCase() + "%"));
        }
        return selectedItems;
    }

    public List<Amp> completeAmp(String qry) {
        List<Amp> suggestions;
        if (qry == null || qry.trim().isEmpty()) {
            suggestions = new ArrayList<>();
        } else {
            String jpql = "SELECT c FROM Amp c WHERE c.retired = false AND LOWER(c.name) LIKE :query "
                    + "AND c.departmentType=:dep ORDER BY c.name";
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("query", "%" + qry.trim().toLowerCase() + "%");
            parameters.put("dep", DepartmentType.Pharmacy);

            suggestions = getFacade().findByJpqlWithoutCache(jpql, parameters);
        }
        return suggestions;
    }

    public List<Amp> completeAmpAny(String qry) {
        List<Amp> suggestions;
        if (qry == null || qry.trim().isEmpty()) {
            suggestions = new ArrayList<>();
        } else {
            String jpql = "SELECT c FROM Amp c WHERE c.retired = false AND (LOWER(c.name) LIKE :query OR LOWER(c.code) LIKE :query) ORDER BY c.name";
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("query", "%" + qry.trim().toLowerCase() + "%");
            suggestions = getFacade().findByJpqlWithoutCache(jpql, parameters);
        }
        return suggestions;
    }

    public List<Amp> completeAmpWithRetired(String qry) {
        List<Amp> a = null;
        Map m = new HashMap();
        m.put("n", "%" + qry + "%");
        m.put("dep", DepartmentType.Store);
        if (qry != null) {
            a = getFacade().findByJpql("select c from Amp c where "
                    + " (c.departmentType!=:dep or c.departmentType is null) "
                    + " and ((c.name) like :n or (c.code)  "
                    + "like :n or (c.barcode) like :n) order by c.name", m, 30);
        }

        if (a == null) {
            a = new ArrayList<>();
        }
        return a;
    }

    List<Amp> ampList = null;

    public List<Item> getPharmaceuticalAndStoreItemAmp(String qry) {
        List<Item> a = new ArrayList<>();
        a.addAll(completeAmpWithRetired(qry));
        a.addAll(itemController.completeStoreItemOnlyWithRetired(qry));

        return a;
    }

    public List<Amp> completeAmpByName(String qry) {
        Map<String, Object> m = new HashMap<>();
        m.put("q", "%" + qry + "%");
        m.put("dep", DepartmentType.Store);

        if (qry != null) {
            ampList = getFacade().findByJpql("select c from Amp c where "
                    + " c.retired = false and "
                    + " (c.departmentType is null or c.departmentType != :dep) and "
                    + " (lower(c.name) like lower(:q) or lower(c.code) like lower(:q)) "
                    + " order by c.name", m, 15);
        }

        if (ampList == null) {
            ampList = new ArrayList<>();
        }

        return ampList;
    }

    public Amp findAmpByName(String name) {
        Map m = new HashMap();
        m.put("n", name);
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        String jpql = "select c "
                + " from Amp c "
                + " where "
                + " c.retired=:ret"
                + " and c.name=:n";
        m.put("ret", false);
        m.put("n", name);
        Amp amp = getFacade().findFirstByJpql(jpql, m);
        return amp;
    }

    public List<Vmp> completeVmpByName(String qry) {

        List<Vmp> vmps = new ArrayList<>();
        Map m = new HashMap();
        m.put("n", "%" + qry + "%");
        m.put("dep", DepartmentType.Store);
        if (qry != null) {
            vmps = getVmpFacade().findByJpql("select c from Vmp c where "
                    + " c.retired=false and"
                    + " (c.departmentType is null"
                    + " or c.departmentType!=:dep )and "
                    + "((c.name) like :n ) order by c.name", m, 30);
        }
        return vmps;
    }

    public void prepareAddNewVmp() {
        addingVtmInVmp = new VirtualProductIngredient();
    }

//    public List<Amp> completeAmpByCode(String qry) {
//
//        Map m = new HashMap();
//        m.put("n", "%" + qry + "%");
//        m.put("dep", DepartmentType.Store);
//        if (qry != null) {
//            ampList = getFacade().findByJpql("select c from Amp c where "
//                    + " c.retired=false and (c.departmentType is null or c.departmentType!=:dep) and "
//                    + "((c.code) like :n ) order by c.code", m, 30);
//        }
//        if (ampList == null) {
//            ampList = new ArrayList<>();
//        }
//        return ampList;
//    }
//    public List<Amp> completeAmpByBarCode(String qry) {
//
//        Map m = new HashMap();
//        m.put("n", "%" + qry + "%");
//        m.put("dep", DepartmentType.Store);
//        String sql = "select c from Amp c where "
//                + " c.retired=false and c.departmentType!=:dep and "
//                + "((c.barcode) like :n ) order by c.barcode";
//
//        if (qry != null) {
//            ampList = getFacade().findByJpql(sql, m, 30);
//        }
//        if (ampList == null) {
//            ampList = new ArrayList<>();
//        }
//        return ampList;
//    }
    public void prepareAdd() {
        current = new Amp();
        current.setItemType(ItemType.Amp);
        current.setDepartmentType(DepartmentType.Pharmacy); // Automatically set to Pharmacy
        selectedAmpDto = null; // Clear DTO selection
        ampAuditEvents = null; // Clear audit events
        editable = true;
    }

    public void edit() {
        if (current == null) {
            JsfUtil.addErrorMessage("Select one to edit");
            return;
        }
        // Sync the DTO with current entity
        if (current.getId() != null) {
            selectedAmpDto = createAmpDto(current);
        }
        fillNullFieldsFromVmp(current);
        editable = true;
    }

    /**
     * Back-fills null Category / Strength / Strength Unit / Dosage Form /
     * Issue Unit on the AMP from its linked VMP, so the user only needs to
     * override defaults rather than re-enter values the VMP already
     * specifies. Fields that already have a value are left untouched.
     * Issue #23051.
     */
    private void fillNullFieldsFromVmp(Amp amp) {
        if (amp == null || amp.getVmp() == null) {
            return;
        }
        Vmp vmp = amp.getVmp();
        if (amp.getCategory() == null) {
            amp.setCategory(vmp.getCategory());
        }
        if (amp.getStrengthOfAnIssueUnit() == null) {
            amp.setStrengthOfAnIssueUnit(vmp.getStrengthOfAnIssueUnit());
        }
        if (amp.getStrengthUnit() == null) {
            amp.setStrengthUnit(vmp.getStrengthUnit());
        }
        if (amp.getDosageForm() == null) {
            amp.setDosageForm(vmp.getDosageForm());
        }
        if (amp.getIssueUnit() == null) {
            amp.setIssueUnit(vmp.getIssueUnit());
        }
    }

    /**
     * Prepare edit - wrapper for edit() to maintain UI consistency
     */
    public void prepareEdit() {
        edit();
    }

    public void cancel() {
        current = null;
        selectedAmpDto = null;
        ampAuditEvents = null;
        editable = false;
    }

    public void listnerCategorySelect() {
        if (getCurrent().getCategory() == null) {
            JsfUtil.addErrorMessage("Please Select Category");
            getCurrent().setCode("");
            return;
        }
        if (getCurrent().getCategory().getDescription() == null || getCurrent().getCategory().getDescription().isEmpty()) {
            getCurrent().getCategory().setDescription(getCurrent().getName());
        }

        Map m = new HashMap();
        String sql = "select c from Amp c "
                + " where c.retired=false"
                + " and c.category=:cat "
                + " and c.code is not null "
                + " and (c.departmentType is null "
                + " or c.departmentType=:dep) "
                + " order by c.code desc";

        m.put("dep", DepartmentType.Pharmacy);
        m.put("cat", getCurrent().getCategory());

        Amp amp = getFacade().findFirstByJpql(sql, m);

        DecimalFormat df = new DecimalFormat("0000");
        if (amp != null && !amp.getCode().isEmpty()) {

            String s = amp.getCode().substring(2);

            int i = Integer.parseInt(s);
            i++;
            if (getCurrent().getId() != null) {
                Amp selectedAmp = getFacade().find(getCurrent().getId());
                if (!getCurrent().getCategory().equals(selectedAmp.getCategory())) {
                    getCurrent().setCode(getCurrent().getCategory().getDescription() + df.format(i));
                } else {
                    getCurrent().setCode(selectedAmp.getCode());
                }
            } else {
                getCurrent().setCode(getCurrent().getCategory().getDescription() + df.format(i));
            }
        } else {
            getCurrent().setCode(getCurrent().getCategory().getDescription() + df.format(1));
        }

    }

    public void setSelectedItems(List<Amp> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public String getSelectText() {

        return selectText;
    }

    private void recreateModel() {
        items = null;
    }

    private boolean errorCheck() {
//        if (getCurrent().getInstitution() == null) {
//            JsfUtil.addErrorMessage("Please Select Manufacturer");
//            return true;
//        }

//        listnerCategorySelect();
        if (current.getCategory() == null) {
//            listnerCategorySelect();
            JsfUtil.addErrorMessage("Please Select Category");
            return true;
        }

        if (getTabId().equals("tabVmp")) {
            if (getCurrent().getVmp() == null) {
                JsfUtil.addErrorMessage("Please Select VMP");
                return true;
            }
        }
        if (getCurrent().getCode() == null || getCurrent().getCode().isEmpty()) {
            JsfUtil.addErrorMessage("Code Empty.You Can't Save Item without Code.");
            return true;
        }

        return false;
    }

    private boolean errorCheckForGen() {
        if (addingVtmInVmp == null) {
            return true;
        }
        if (addingVtmInVmp.getVtm() == null) {
            JsfUtil.addErrorMessage("Select Vtm");
            return true;
        }

        if (currentVmp == null) {
            return true;
        }
        if (addingVtmInVmp.getStrength() == 0.0) {
            JsfUtil.addErrorMessage("Type Strength");
            return true;
        }
        if (currentVmp.getCategory() == null) {
            JsfUtil.addErrorMessage("Select Category");
            return true;
        }
        if (addingVtmInVmp.getStrengthUnit() == null) {
            JsfUtil.addErrorMessage("Select Strenth Unit");
            return true;
        }

        return false;
    }

    public String createVmpName() {
        return addingVtmInVmp.getVtm().getName()
                + " " + addingVtmInVmp.getStrength()
                + " " + addingVtmInVmp.getStrengthUnit().getName()
                + " " + currentVmp.getCategory().getName();
    }

    public String createAmpName() {
        if (getTabId().equals("tabGen")) {
            return getCurrentVmp().getName();
        } else {
            return getCurrent().getVmp().getName();
        }
    }

    private void saveVmp() {
        if (currentVmp.getName() == null || currentVmp.getName().isEmpty()) {
            currentVmp.setName(createVmpName());
        }

        if (currentVmp.getId() == null || currentVmp.getId() == 0) {
            getVmpFacade().create(currentVmp);
            itemAuditHelper.logCreate(currentVmp, getSessionController().getLoggedUser(), "UI");
        } else {
            Map<String, Object> beforeNames = itemAuditHelper.snapshotFromDb(currentVmp.getId());
            getVmpFacade().edit(currentVmp);
            itemAuditHelper.logUpdate(beforeNames, currentVmp, getSessionController().getLoggedUser(), "UI");
        }

    }

    public void save() {
        if (current == null) {
            JsfUtil.addErrorMessage("No AMP is selected");
            return;
        }

        if (current.getId() != null) {
            if (!configOptionApplicationController.getBooleanValueByKey("Enable edit and delete AMP from Pharmacy Administration.", false)) {
                JsfUtil.addErrorMessage("Deleting and Editing is disabled by Configuration Options.");
                return;
            }
        }

        if (current.getName() == null || current.getName().isEmpty()) {
            JsfUtil.addErrorMessage("Please add a name to AMP");
            return;
        }

        int maxCodeLeanth = Integer.parseInt(configOptionApplicationController.getShortTextValueByKey("Minimum Number of Characters to Search for Item", "4"));

        if (current.getCode() == null || current.getCode().trim().length() < maxCodeLeanth) {
            JsfUtil.addErrorMessage("Minimum " + maxCodeLeanth + " characters are Required for Item Code");
            return;
        }

        if (checkItemCode(current.getCode(), current)) {
            JsfUtil.addErrorMessage("This Code has Already been Used.");
            return;
        }

        // Set department type to Pharmacy for new AMPs
        if (current.getDepartmentType() == null) {
            current.setDepartmentType(DepartmentType.Pharmacy);
        }

        if (current.getVmp() == null) {
            JsfUtil.addErrorMessage("No VMP selected");
            return;
        }

        if (current.getCategory() == null) {
            if (current.getVmp().getCategory() != null) {
                current.setCategory(current.getVmp().getCategory());
                JsfUtil.addSuccessMessage("Taken the category from VMP");
            } else {
                JsfUtil.addErrorMessage("No category");
                return;
            }
        }

        if (current.getItemType() == null) {
            current.setItemType(ItemType.Amp);
        }

        itemController.warnIfItemNameDuplicated(getCurrent());

        if (getCurrent().getId() != null && getCurrent().getId() > 0) {
            // UPDATE - capture before state
            Amp beforeUpdate = getFacade().find(getCurrent().getId());
            Map<String, Object> beforeData = createAuditMap(beforeUpdate);

            // Update audit fields
            getCurrent().setEditedAt(new Date());
            getCurrent().setEditer(getSessionController().getLoggedUser());

            getFacade().edit(getCurrent());

            // Log audit for update
            Map<String, Object> afterData = createAuditMap(getCurrent());
            if (ItemAuditHelper.differs(beforeData, afterData)) {
                auditService.logAudit(beforeData, afterData,
                        getSessionController().getLoggedUser(),
                        "Amp", "Update AMP", getCurrent().getId());
            }

            JsfUtil.addSuccessMessage("AMP Updated Successfully.");
        } else {
            // CREATE - no before state, set creation fields
            getCurrent().setCreatedAt(new Date());
            getCurrent().setCreater(getSessionController().getLoggedUser());
            getCurrent().setItemType(ItemType.Amp); // Ensure correct item type
            getFacade().create(getCurrent());

            // Log audit for create
            Map<String, Object> afterData = createAuditMap(getCurrent());
            auditService.logAudit(null, afterData,
                    getSessionController().getLoggedUser(),
                    "Amp", "Create AMP", getCurrent().getId());

            JsfUtil.addSuccessMessage("AMP Created Successfully.");
        }

        // Refresh data and keep selection synced
        recreateModel();
        getItems();
        selectedAmpDto = createAmpDto(current);
        ampDtos = null;
        editable = false;
    }

    public boolean checkItemCode(String code, Amp savingAmp) {
        if (savingAmp == null) {
            return false;
        }
        Map m = new HashMap();
        String jpql = "select c from Amp c "
                + " where c.retired=false"
                + " and (c.code is not null and c.code=:icode)";
        if (savingAmp.getId() != null) {
            jpql += " and c.id <> :id ";
            m.put("id", savingAmp.getId());
        }
        m.put("icode", code);
        Amp amp = getFacade().findFirstByJpql(jpql, m);
        return amp != null;
    }

    public void checkCodeDuplicate() {
        duplicateCode = checkItemCode(current.getCode(), current);
        if (duplicateCode) {
            JsfUtil.addErrorMessage("This Code has Already been Used.");
        }
    }

    public void generateCode() {
        int length = configOptionApplicationController.getIntegerValueByKey("AMP_CODE_LENGTH", 4);
        String code = "";

        if (configOptionApplicationController.getBooleanValueByKey("AMP_CODE_NUMERIC_ONLY")) {
            code = generateNumericCode(length);
        } else if (configOptionApplicationController.getBooleanValueByKey("AMP_CODE_CHARACTERS_ONLY")) {
            code = generateCharacterCode(length);
        } else if (configOptionApplicationController.getBooleanValueByKey("AMP_CODE_ALPHANUMERIC")) {
            code = generateAlphaNumericCode(length);
        } else {
            // Default fallback if no generation mode is configured - use numeric
            code = generateNumericCode(length);
            JsfUtil.addSuccessMessage("Generated numeric code (default mode). Configure AMP_CODE_* options for other formats.");
        }

        if (code != null && !code.trim().isEmpty()) {
            current.setCode(code);
            checkCodeDuplicate();
            if (!duplicateCode) {
                JsfUtil.addSuccessMessage("Unique code generated successfully: " + code);
            }
        } else {
            JsfUtil.addErrorMessage("Failed to generate code. Please check configuration.");
        }
    }

    private String generateNumericCode(int length) {
        long max = 0;
        List<Amp> all = findItems();
        for (Amp a : all) {
            try {
                long val = Long.parseLong(a.getCode());
                if (val > max) {
                    max = val;
                }
            } catch (Exception e) {
            }
        }
        long next = max + 1;
        String format = "%0" + length + "d";
        String code = String.format(format, next);
        while (checkItemCode(code, current)) {
            next++;
            code = String.format(format, next);
        }
        return code;
    }

    private String generateCharacterCode(int length) {
        String base = generateShortCode(current.getName());
        if (base.isEmpty()) {
            base = "AMP"; // Default fallback
        }
        if (base.length() > length) {
            base = base.substring(0, length);
        }
        String code = base.toUpperCase();
        int index = 1;
        while (checkItemCode(code, current)) {
            String suffix = String.valueOf(index);
            int cut = Math.max(0, length - suffix.length());
            String prefix = base.length() > cut ? base.substring(0, cut) : base;
            code = (prefix + suffix).toUpperCase();
            index++;
        }
        if (code.length() > length) {
            code = code.substring(0, length);
        }
        return code;
    }

    private String generateAlphaNumericCode(int length) {
        String base = generateShortCode(current.getName()).toUpperCase();
        if (base.length() >= length) {
            base = base.substring(0, length - 1);
        }
        int digits = Math.max(1, length - base.length());
        long index = 1;
        String code;
        String format = "%0" + digits + "d";
        code = base + String.format(format, index);
        while (checkItemCode(code, current)) {
            index++;
            code = base + String.format(format, index);
        }
        return code;
    }

    private String generateShortCode(String name) {
        StringBuilder sc = new StringBuilder();
        if (name == null || name.trim().isEmpty()) {
            return "";
        }
        String[] words = name.split(" ");
        if (words.length == 1 && words[0].length() >= 3) {
            sc = new StringBuilder(words[0].substring(0, 3).toLowerCase());
        } else {
            for (String w : words) {
                if (!w.isEmpty()) {
                    sc.append(w.charAt(0));
                }
            }
            sc = new StringBuilder(sc.toString().toLowerCase());
        }
        return sc.toString();
    }

    public void saveSelected() {
        if (errorCheck()) {
            return;
        }
//
//        if (getTabId().toString().equals("tabGen")) {
//            if (errorCheckForGen()) {
//                return;
//            }
//
//            saveVmp();
//            getAddingVtmInVmp().setVmp(currentVmp);
//            if (getAddingVtmInVmp().getId() == null || getAddingVtmInVmp().getId() == null) {
//                getVivFacade().create(getAddingVtmInVmp());
//            } else {
//                getVivFacade().edit(getAddingVtmInVmp());
//            }
//
//            getCurrent().setVmp(currentVmp);
//        }

        if (current.getName() == null || current.getName().isEmpty()) {
            current.setName(createAmpName());
        }

        current.setDepartmentType(DepartmentType.Pharmacy);

        if (getCurrent().getId() != null && getCurrent().getId() > 0) {
            Map<String, Object> beforeNames = itemAuditHelper.snapshotFromDb(current.getId());
            getFacade().edit(current);
            itemAuditHelper.logUpdate(beforeNames, current, getSessionController().getLoggedUser(), "UI");
            JsfUtil.addSuccessMessage("Updated Successfully.");
        } else {
            current.setCreatedAt(new Date());
            current.setCreater(getSessionController().getLoggedUser());
            getFacade().create(current);
            itemAuditHelper.logCreate(current, getSessionController().getLoggedUser(), "UI");
            JsfUtil.addSuccessMessage("Saved Successfully");
        }
        recreateModel();
        // getItems();
        editable = false;
    }

    public void saveAmp(Amp amp) {
        if (amp == null) {
            return;
        }
        if (amp.getId() == null) {
            getFacade().create(amp);
            itemAuditHelper.logCreate(amp, getSessionController().getLoggedUser(), "UI");
        } else {
            Map<String, Object> beforeNames = itemAuditHelper.snapshotFromDb(amp.getId());
            getFacade().edit(amp);
            itemAuditHelper.logUpdate(beforeNames, amp, getSessionController().getLoggedUser(), "UI");
        }
    }

    public void setSelectText(String selectText) {
        this.selectText = selectText;
    }

    public AmpFacade getEjbFacade() {
        return ejbFacade;
    }

    public void setEjbFacade(AmpFacade ejbFacade) {
        this.ejbFacade = ejbFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public AmpController() {
    }

    public Amp getCurrent() {
        if (current == null) {
            current = new Amp();
        }
        return current;
    }

    public void setCurrent(Amp current) {
        this.current = current;
        currentVmp = new Vmp();
        addingVtmInVmp = new VirtualProductIngredient();
    }

    /**
     * Opens the retire confirmation: loads the stock quantity and the number
     * of transactions of the selected AMP so the user can decide knowingly.
     */
    public void prepareRetire() {
        retireReason = null;
        retireStockQty = 0;
        retireBillItemCount = 0;
        retirePreparedAmpId = null;
        if (current == null || current.getId() == null) {
            JsfUtil.addErrorMessage("No AMP Selected to Retire");
            return;
        }
        retirePreparedAmpId = current.getId();
        retireStockQty = fetchStockQty(current);
        Map<String, Object> m = new HashMap<>();
        m.put("i", current);
        m.put("ret", false);
        Long cnt = billItemFacade.findLongByJpql(
                "select count(bi) from BillItem bi where bi.item=:i and bi.retired=:ret", m);
        retireBillItemCount = cnt == null ? 0 : cnt;
        org.primefaces.PrimeFaces.current().ajax().addCallbackParam("canRetire", true);
    }

    public void prepareUnretire() {
        retireReason = null;
        unretirePreparedAmpId = null;
        if (current == null || current.getId() == null || !current.isRetired()) {
            JsfUtil.addErrorMessage("No retired AMP selected");
            return;
        }
        if (!webUserController.hasPrivilege("PharmacyItemUnretire")) {
            JsfUtil.addErrorMessage("You do not have the privilege to un-retire items");
            return;
        }
        unretirePreparedAmpId = current.getId();
        org.primefaces.PrimeFaces.current().ajax().addCallbackParam("canUnretire", true);
    }

    /**
     * Retires (soft deletes) the selected AMP. A reason is mandatory and the
     * change is audited.
     */
    public void delete() {
        if (current == null) {
            JsfUtil.addErrorMessage("No AMP Selected to Delete");
            return;
        }
        if (current.getId() == null || !current.getId().equals(retirePreparedAmpId)) {
            JsfUtil.addErrorMessage("The selected AMP changed. Open the retire dialog again.");
            return;
        }
        retireCurrent();
    }

    /**
     * Retires the selected AMP without the warning dialog (optician page,
     * where the item is chosen and retired in the same request). A reason is
     * still mandatory.
     */
    public void deleteWithReason() {
        if (current == null) {
            JsfUtil.addErrorMessage("No AMP Selected to Delete");
            return;
        }
        retireCurrent();
    }

    private void retireCurrent() {
        if (retireReason == null || retireReason.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter the reason for retiring this item");
            return;
        }
        {
            // Capture before state for audit
            Map<String, Object> beforeData = createAuditMap(current);

            // Perform soft delete (retirement)
            current.setRetired(true);
            current.setRetiredAt(new Date());
            current.setRetirer(getSessionController().getLoggedUser());
            current.setRetireComments(retireReason.trim());
            getFacade().edit(current);

            // Capture after state for audit
            Map<String, Object> afterData = createAuditMap(current);
            auditService.logAudit(beforeData, afterData,
                    getSessionController().getLoggedUser(),
                    "Amp", "Retire AMP", current.getId());

            JsfUtil.addSuccessMessage("AMP Retired Successfully");
            org.primefaces.PrimeFaces.current().ajax().addCallbackParam("done", true);
        }

        // Clear all selections and state
        recreateModel();
        getItems();
        current = null;
        selectedAmpDto = null; // Clear DTO selection
        ampAuditEvents = null; // Clear audit events
        retireReason = null;
        retirePreparedAmpId = null;
        getCurrent();
        editable = false;
    }

    /**
     * Reverses a retirement. Needs the PharmacyItemUnretire privilege and a
     * reason; the change is audited.
     */
    public void unretire() {
        if (current == null || !current.isRetired()) {
            JsfUtil.addErrorMessage("No retired AMP selected");
            return;
        }
        if (current.getId() == null || !current.getId().equals(unretirePreparedAmpId)) {
            JsfUtil.addErrorMessage("The selected AMP changed. Open the un-retire dialog again.");
            return;
        }
        if (!webUserController.hasPrivilege("PharmacyItemUnretire")) {
            JsfUtil.addErrorMessage("You do not have the privilege to un-retire items");
            return;
        }
        if (retireReason == null || retireReason.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter the reason for un-retiring this item");
            return;
        }
        Map<String, Object> beforeData = createAuditMap(current);
        if (checkItemCode(current.getCode(), current)) {
            JsfUtil.addErrorMessage("Another active item already uses this code. Change that item's code first.");
            return;
        }
        String reason = retireReason.trim();
        current.setRetired(false);
        current.setRetiredAt(null);
        current.setRetirer(null);
        current.setRetireComments(null);
        getFacade().edit(current);
        Map<String, Object> afterData = createAuditMap(current);
        afterData.put("unretireReason", reason);
        auditService.logAudit(beforeData, afterData,
                getSessionController().getLoggedUser(),
                "Amp", "Unretire AMP", current.getId());
        JsfUtil.addSuccessMessage("AMP Un-retired Successfully");
        org.primefaces.PrimeFaces.current().ajax().addCallbackParam("done", true);
        retireReason = null;
        unretirePreparedAmpId = null;
        recreateModel();
        ampDtos = null;
        current = null;
        selectedAmpDto = null;
        ampAuditEvents = null;
    }

    public String getRetireReason() {
        return retireReason;
    }

    public void setRetireReason(String retireReason) {
        this.retireReason = retireReason;
    }

    public double getRetireStockQty() {
        return retireStockQty;
    }

    public long getRetireBillItemCount() {
        return retireBillItemCount;
    }

    public boolean isRetireWarningNeeded() {
        return retireStockQty != 0 || retireBillItemCount > 0;
    }

    public boolean isUnretireAllowed() {
        return webUserController.hasPrivilege("PharmacyItemUnretire");
    }

    private AmpFacade getFacade() {
        return ejbFacade;
    }
    private List<Amp> filteredItems;

    public List<Amp> getItems() {
        if (items == null) {
            String jpql;
            Map<String, Object> params = new HashMap<>();
            jpql = "select a "
                    + " from Amp a "
                    + " where a.departmentType=:dep ";

            params.put("dep", DepartmentType.Pharmacy);

            // Apply status filter
            if ("active".equals(filterStatus)) {
                jpql += "and a.retired=:retired ";
                params.put("retired", false);
            } else if ("retired".equals(filterStatus)) {
                jpql += "and a.retired=:retired ";
                params.put("retired", true);
            } else if ("inactive".equals(filterStatus)) {
                jpql += "and a.retired=:retired ";
                params.put("retired", true);
            }
            // For "all", no additional filter needed

            jpql += "order by a.name";
            items = getFacade().findByJpql(jpql, params);
        }
        return items;
    }

    public List<Amp> findItems() {
        String jpql = "select a "
                + " from Amp a "
                + " where a.retired=:ret"
                + " and a.departmentType=:dep"
                + " order by a.name";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("dep", DepartmentType.Pharmacy);
        return getFacade().findByJpql(jpql, params);
    }

    public List<Amp> getLongCodeItems() {
        List<Amp> lst;
        String sql;
        sql = "select a from Amp a where a.retired=false and length(a.code) > 5";
        lst = getFacade().findByJpql(sql);
        return lst;
    }

    public Vtm getVtm() {
        return vtm;
    }

    public void setVtm(Vtm vtm) {
        this.vtm = vtm;
    }

    public String getTabId() {
        return tabId;
    }

    public void setTabId(String tabId) {
        this.tabId = tabId;
    }

    public VirtualProductIngredient getAddingVtmInVmp() {
        if (addingVtmInVmp == null) {
            addingVtmInVmp = new VirtualProductIngredient();
        }
        return addingVtmInVmp;
    }

    public void setAddingVtmInVmp(VirtualProductIngredient addingVtmInVmp) {
        this.addingVtmInVmp = addingVtmInVmp;
    }

    public Vmp getCurrentVmp() {
        if (currentVmp == null) {
            currentVmp = new Vmp();
        }
        return currentVmp;
    }

    public void setCurrentVmp(Vmp currentVmp) {
        this.currentVmp = currentVmp;
        getCurrent().setVmp(currentVmp);
    }

    public VmpFacade getVmpFacade() {
        return vmpFacade;
    }

    public void setVmpFacade(VmpFacade vmpFacade) {
        this.vmpFacade = vmpFacade;
    }

    public VirtualProductIngredientFacade getVivFacade() {
        return vivFacade;
    }

    public void setVivFacade(VirtualProductIngredientFacade vivFacade) {
        this.vivFacade = vivFacade;
    }

    public List<Amp> getFilteredItems() {
        return filteredItems;
    }

    public void setFilteredItems(List<Amp> filteredItems) {
        this.filteredItems = filteredItems;

    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public List<ItemSupplierPrices> getItemSupplierPrices() {
        return itemSupplierPrices;
    }

    public void setItemSupplierPrices(List<ItemSupplierPrices> itemSupplierPrices) {
        this.itemSupplierPrices = itemSupplierPrices;
    }

    public void setItems(List<Amp> items) {
        this.items = items;
    }

    public ConfigOptionApplicationController getConfigOptionApplicationController() {
        return configOptionApplicationController;
    }

    public void setConfigOptionApplicationController(ConfigOptionApplicationController configOptionApplicationController) {
        this.configOptionApplicationController = configOptionApplicationController;
    }

    public boolean isDuplicateCode() {
        return duplicateCode;
    }

    public void setDuplicateCode(boolean duplicateCode) {
        this.duplicateCode = duplicateCode;
    }

    public boolean isEditable() {
        return editable;
    }

    public void setEditable(boolean editable) {
        this.editable = editable;
    }

    // ========== BULK CODE GENERATION METHODS ==========

    /**
     * Finds all AMPs that need code generation or code improvement.
     * This includes AMPs with:
     * 1. Missing codes (null or empty)
     * 2. Codes shorter than the minimum length (default: 4 characters)
     */
    public List<Amp> findAmpsNeedingCodeGeneration() {
        int minCodeLength = configOptionApplicationController.getIntegerValueByKey("AMP_CODE_LENGTH", 4);

        String jpql = "select a from Amp a "
                + " where a.retired = false "
                + " and (a.code is null or a.code = '' or length(a.code) < :minLength)"
                + " order by a.name";

        Map<String, Object> params = new HashMap<>();
        params.put("minLength", minCodeLength);

        return getFacade().findByJpql(jpql, params);
    }

    /**
     * Gets count of AMPs that need code generation
     */
    public int getAmpsNeedingCodeGenerationCount() {
        int minCodeLength = configOptionApplicationController.getIntegerValueByKey("AMP_CODE_LENGTH", 4);

        String jpql = "select count(a) from Amp a "
                + " where a.retired = false "
                + " and (a.code is null or a.code = '' or length(a.code) < :minLength)";

        Map<String, Object> params = new HashMap<>();
        params.put("minLength", minCodeLength);

        Long count = getFacade().findLongByJpql(jpql, params);
        return count != null ? count.intValue() : 0;
    }

    /**
     * Prepares the bulk code generation by showing preview
     */
    public void prepareBulkCodeGeneration() {
        List<Amp> ampsToUpdate = findAmpsNeedingCodeGeneration();
        if (ampsToUpdate.isEmpty()) {
            JsfUtil.addSuccessMessage("All AMPs already have proper codes. No action needed.");
            return;
        }

        String message = String.format("Found %d AMPs that need code generation/improvement:%n%n", ampsToUpdate.size());
        StringBuilder details = new StringBuilder();
        int displayLimit = 10; // Show first 10 items

        for (int i = 0; i < Math.min(ampsToUpdate.size(), displayLimit); i++) {
            Amp amp = ampsToUpdate.get(i);
            String currentCode = amp.getCode();
            details.append(String.format("- %s (Current code: %s)%n",
                amp.getName(),
                (currentCode == null || currentCode.trim().isEmpty()) ? "MISSING" : "'" + currentCode + "'"));
        }

        if (ampsToUpdate.size() > displayLimit) {
            details.append(String.format("... and %d more items%n", ampsToUpdate.size() - displayLimit));
        }

        JsfUtil.addInfoMessage(message + details.toString());
    }

    /**
     * Performs bulk code generation for all AMPs that need it
     */
    public void performBulkCodeGeneration() {
        List<Amp> ampsToUpdate = findAmpsNeedingCodeGeneration();
        if (ampsToUpdate.isEmpty()) {
            JsfUtil.addSuccessMessage("All AMPs already have proper codes. No action needed.");
            return;
        }

        int successCount = 0;
        int errorCount = 0;
        int minCodeLength = configOptionApplicationController.getIntegerValueByKey("AMP_CODE_LENGTH", 4);

        StringBuilder errors = new StringBuilder();

        for (Amp amp : ampsToUpdate) {
            try {
                String existingCode = amp.getCode();
                String newCode = null;

                if (existingCode == null || existingCode.trim().isEmpty()) {
                    // Generate new code
                    newCode = generateCodeForAmp(amp);
                } else if (existingCode.length() < minCodeLength) {
                    // Pad existing short code with leading zeros
                    newCode = padCodeWithZeros(existingCode, minCodeLength);
                }

                if (newCode != null && !newCode.trim().isEmpty()) {
                    // Verify uniqueness
                    if (!checkItemCode(newCode, amp)) {
                        Map<String, Object> beforeNames = ItemAuditHelper.snapshot(amp);
                        amp.setCode(newCode);
                        amp.setEditedAt(new Date());
                        amp.setEditer(getSessionController().getLoggedUser());
                        getFacade().edit(amp);
                        itemAuditHelper.logUpdate(beforeNames, amp, getSessionController().getLoggedUser(), "UI bulk code generation");
                        successCount++;
                    } else {
                        errorCount++;
                        errors.append(String.format("Failed to generate unique code for %s%n", amp.getName()));
                    }
                } else {
                    errorCount++;
                    errors.append(String.format("Failed to generate code for %s%n", amp.getName()));
                }

            } catch (Exception e) {
                errorCount++;
                errors.append(String.format("Error processing %s: %s%n", amp.getName(), e.getMessage()));
            }
        }

        // Clear cache and refresh
        recreateModel();

        // Report results
        if (successCount > 0) {
            JsfUtil.addSuccessMessage(String.format("Successfully generated codes for %d AMPs.", successCount));
        }

        if (errorCount > 0) {
            JsfUtil.addErrorMessage(String.format("%d AMPs had errors:%n%s", errorCount, errors.toString()));
        }
    }

    /**
     * Generates a code for a specific AMP using current configuration
     */
    private String generateCodeForAmp(Amp amp) {
        int length = configOptionApplicationController.getIntegerValueByKey("AMP_CODE_LENGTH", 4);

        // Temporarily set the amp as current to use existing generation methods
        Amp originalCurrent = this.current;
        this.current = amp;

        String code = "";
        try {
            if (configOptionApplicationController.getBooleanValueByKey("AMP_CODE_NUMERIC_ONLY")) {
                code = generateNumericCode(length);
            } else if (configOptionApplicationController.getBooleanValueByKey("AMP_CODE_CHARACTERS_ONLY")) {
                code = generateCharacterCode(length);
            } else if (configOptionApplicationController.getBooleanValueByKey("AMP_CODE_ALPHANUMERIC")) {
                code = generateAlphaNumericCode(length);
            } else {
                // Default to numeric
                code = generateNumericCode(length);
            }
        } finally {
            // Restore original current
            this.current = originalCurrent;
        }

        return code;
    }

    /**
     * Pads a short code with leading zeros to reach minimum length
     */
    private String padCodeWithZeros(String existingCode, int minLength) {
        if (existingCode == null) {
            return null;
        }

        String trimmedCode = existingCode.trim();
        if (trimmedCode.length() >= minLength) {
            return trimmedCode;
        }

        // Check if the code is numeric - if so, pad with zeros
        try {
            Long.parseLong(trimmedCode);
            // It's numeric, pad with leading zeros
            String format = "%0" + minLength + "d";
            return String.format(format, Long.parseLong(trimmedCode));
        } catch (NumberFormatException e) {
            // It's not numeric, pad with zeros at the beginning
            StringBuilder padded = new StringBuilder();
            int zerosNeeded = minLength - trimmedCode.length();
            for (int i = 0; i < zerosNeeded; i++) {
                padded.append("0");
            }
            padded.append(trimmedCode);
            return padded.toString();
        }
    }

    // ===================== DTO Management Methods =====================

    /**
     * Get AMP DTOs with status filtering
     */
    public List<AmpDto> getAmpDtos() {
        String jpql = "SELECT new com.divudi.core.data.dto.AmpDto("
                + "a.id, a.name, a.code, a.barcode, a.inactive, "
                + "v.id, v.name) "
                + "FROM Amp a LEFT JOIN a.vmp v WHERE a.departmentType=:dep ";

        Map<String, Object> params = new HashMap<>();
        params.put("dep", DepartmentType.Pharmacy);

        // Apply status filter based on inactive attribute
        if ("active".equals(filterStatus)) {
            jpql += "AND a.inactive=:inactive ";
            params.put("inactive", false);
        } else if ("inactive".equals(filterStatus)) {
            jpql += "AND a.inactive=:inactive ";
            params.put("inactive", true);
        }
        // For "all", no additional filter needed

        jpql += "ORDER BY a.name";

        return (List<AmpDto>) getFacade().findLightsByJpql(jpql, params);
    }

    /**
     * Modern autocomplete with 2+ characters and multi-field search
     */
    public List<AmpDto> completeAmpDto(String query) {
        if (query == null || query.trim().length() < 2) {
            return new ArrayList<>();
        }

        String jpql = "SELECT new com.divudi.core.data.dto.AmpDto("
                + "a.id, a.name, a.code, a.barcode, a.inactive, "
                + "v.id, v.name) "
                + "FROM Amp a LEFT JOIN a.vmp v "
                + "WHERE (LOWER(a.name) LIKE :query OR LOWER(a.code) LIKE :query OR LOWER(a.barcode) LIKE :query) "
                + "AND a.departmentType=:dep "
                + "AND a.retired=:retiredFlag ";

        Map<String, Object> params = new HashMap<>();
        params.put("query", "%" + query.toLowerCase() + "%");
        params.put("dep", DepartmentType.Pharmacy);
        params.put("retiredFlag", "retired".equals(filterStatus));

        // Apply status filter based on inactive attribute
        if ("active".equals(filterStatus)) {
            jpql += "AND a.inactive=:inactive ";
            params.put("inactive", false);
        } else if ("inactive".equals(filterStatus)) {
            jpql += "AND a.inactive=:inactive ";
            params.put("inactive", true);
        }
        // For "all", no additional filter needed

        jpql += "ORDER BY a.name";

        return (List<AmpDto>) getFacade().findLightsByJpql(jpql, params);
    }

    /**
     * DTO selection with entity sync
     */
    public void setSelectedAmpDto(AmpDto selectedAmpDto) {
        this.selectedAmpDto = selectedAmpDto;
        if (selectedAmpDto != null && selectedAmpDto.getId() != null) {
            this.current = getFacade().find(selectedAmpDto.getId());
        } else {
            this.current = null;
        }
    }

    public AmpDto getSelectedAmpDto() {
        return selectedAmpDto;
    }

    /**
     * Entity-to-DTO conversion
     */
    public AmpDto createAmpDto(Amp amp) {
        if (amp == null) {
            return null;
        }
        return new AmpDto(amp.getId(), amp.getName(), amp.getCode(),
                amp.getBarcode(), amp.isInactive(),
                amp.getVmp() != null ? amp.getVmp().getId() : null,
                amp.getVmp() != null ? amp.getVmp().getName() : null);
    }

    // ===================== Filter Status Management (VMP Pattern) =====================

    public String getFilterStatus() {
        return filterStatus;
    }

    public void setFilterStatus(String filterStatus) {
        this.filterStatus = filterStatus;
    }

    public void setFilterToActive() {
        filterStatus = "active";
        refreshData();
    }

    public void setFilterToInactive() {
        filterStatus = "inactive";
        refreshData();
    }

    public void setFilterToRetired() {
        filterStatus = "retired";
        refreshData();
    }

    public void setFilterToAll() {
        filterStatus = "all";
        refreshData();
    }

    public void refreshData() {
        recreateModel();
        ampDtos = null; // Clear DTO cache
        pharmacyAmpListDtos = null;

        // Clear selection if current item doesn't match new filter
        if (current != null) {
            boolean shouldKeepSelection = false;
            switch (filterStatus) {
                case "active":
                    shouldKeepSelection = !current.isInactive();
                    break;
                case "inactive":
                    shouldKeepSelection = current.isInactive();
                    break;
                case "retired":
                    shouldKeepSelection = current.isRetired();
                    break;
                case "all":
                    shouldKeepSelection = !current.isRetired();
                    break;
            }

            if (current.isRetired() && !"retired".equals(filterStatus)) {
                shouldKeepSelection = false;
            }
            if (!shouldKeepSelection) {
                current = null;
                selectedAmpDto = null;
                ampAuditEvents = null;
            }
        }
    }

    public boolean isShowingActive() {
        return "active".equals(filterStatus);
    }

    public boolean isShowingInactive() {
        return "inactive".equals(filterStatus);
    }

    public boolean isShowingRetired() {
        return "retired".equals(filterStatus);
    }

    public boolean isShowingAll() {
        return "all".equals(filterStatus);
    }

    public String getFilterStatusDisplay() {
        switch (filterStatus) {
            case "active":
                return "Active AMPs";
            case "inactive":
                return "Inactive AMPs";
            case "retired":
                return "Retired AMPs";
            case "all":
                return "All AMPs";
            default:
                return "Active AMPs";
        }
    }

    // ===================== Audit Management Methods =====================

    /**
     * Create audit map with AMP-specific fields
     */
    private Map<String, Object> createAuditMap(Amp amp) {
        Map<String, Object> auditData = new HashMap<>();
        if (amp != null) {
            // Core identification
            auditData.put("id", amp.getId());
            auditData.put("name", amp.getName());
            auditData.put("code", amp.getCode());
            ItemAuditHelper.putNameFields(auditData, amp);
            auditData.put("barcode", amp.getBarcode());
            auditData.put("retired", amp.isRetired());
            auditData.put("retireComments", amp.getRetireComments());
            auditData.put("departmentType", amp.getDepartmentType() != null ?
                    amp.getDepartmentType().toString() : null);

            // VMP relationship
            auditData.put("vmpId", amp.getVmp() != null ? amp.getVmp().getId() : null);
            auditData.put("vmpName", amp.getVmp() != null ? amp.getVmp().getName() : null);

            // ATM relationship (if exists)
            auditData.put("atmId", amp.getAtm() != null ? amp.getAtm().getId() : null);
            auditData.put("atmName", amp.getAtm() != null ? amp.getAtm().getName() : null);

            // Category and type information
            auditData.put("categoryId", amp.getCategory() != null ? amp.getCategory().getId() : null);
            auditData.put("categoryName", amp.getCategory() != null ? amp.getCategory().getName() : null);
            auditData.put("itemType", amp.getItemType() != null ? amp.getItemType().toString() : null);

            // Business rules
            auditData.put("discountAllowed", amp.isDiscountAllowed());
            auditData.put("refundsAllowed", amp.isRefundsAllowed());
            auditData.put("consumptionAllowed", amp.isConsumptionAllowed());
            auditData.put("allowFractions", amp.isAllowFractions());

            // Strength and units
            auditData.put("strengthOfAnIssueUnit", amp.getStrengthOfAnIssueUnit());
            // Scalars only: a raw entity here makes Gson walk the graph back into the Amp and the audit row is lost
            auditData.put("strengthUnit", amp.getStrengthUnit() != null ? amp.getStrengthUnit().getName() : null);
            auditData.put("strengthUnitId", amp.getStrengthUnit() != null ? amp.getStrengthUnit().getId() : null);
            auditData.put("issueUnit", amp.getIssueUnit() != null ? amp.getIssueUnit().getName() : null);
            auditData.put("issueUnitId", amp.getIssueUnit() != null ? amp.getIssueUnit().getId() : null);
        }
        return auditData;
    }

    /**
     * The Activate / Deactivate button. Activation happens at once. For
     * deactivation the stock of the item is read
     * now and the page opens a dialog that shows it (#27357).
     *
     * @param shownItemId the item that the page shows
     * @param shownInactive the status that the page shows. An old page must not
     * do the opposite of its button.
     */
    public void onToggleStatusClick(String shownItemId, String shownInactive) {
        Amp item = current;
        if (!mayChangeStatus(item, shownItemId, shownInactive)) {
            return;
        }
        if (item.isInactive()) {
            saveStatus(item, false);
            return;
        }
        openDeactivationDialog(new DeactivationQuestion(item.getId(), item.getName(), stockForDialog(item)));
    }

    /** The stock for the dialog, or null if it could not be read. */
    Double stockForDialog(Item item) {
        try {
            return readStockQty(item);
        } catch (RuntimeException e) {
            Logger.getLogger(AmpController.class.getName()).log(Level.WARNING, "The stock for the deactivation dialog could not be read", e);
            return null;
        }
    }

    /** Unlike {@link #fetchStockQty(Item)}, a failed query throws. It does not return 0. */
    double readStockQty(Item item) {
        Map<String, Object> m = new HashMap<>();
        m.put("i", item);
        List<?> sums = getStockFacade().findLightsByJpqlStrict("select sum(s.stock) from Stock s where s.itemBatch.item=:i", m);
        Object sum = sums.isEmpty() ? null : sums.get(0);
        return sum == null ? 0 : ((Number) sum).doubleValue();
    }

    /** Refuses an old page or dialog, a retired item, and an item that is open for editing. */
    private boolean mayChangeStatus(Amp item, String shownItemId, String shownInactive) {
        if (item == null || item.isRetired()
                || !DeactivationQuestion.isShown(item.getId(), item.isInactive(), shownItemId, shownInactive)) {
            JsfUtil.addErrorMessage("The selected item or its status changed. Nothing was done.");
            return false;
        }
        if (editable) {
            JsfUtil.addErrorMessage("The item is open for editing. Save or cancel first. Nothing was done.");
            return false;
        }
        return true;
    }

    void openDeactivationDialog(DeactivationQuestion question) {
        FacesContext.getCurrentInstance().getExternalContext().getRequestMap()
                .put(DeactivationQuestion.REQUEST_KEY, question);
        org.primefaces.PrimeFaces.current().ajax().addCallbackParam("confirmDeactivate", true);
    }

    /**
     * Yes on the deactivation dialog. Only ever deactivates, and only the item
     * that this dialog shows, so a second click cannot activate it again.
     */
    public void confirmDeactivate(String shownItemId) {
        Amp item = current;
        if (!mayChangeStatus(item, shownItemId, "false")) {
            return;
        }
        saveStatus(item, true);
    }

    /**
     * Saves the status of this item, with audit logging. It does not read
     * {@link #current}: another tab can change that at any time.
     */
    void saveStatus(Amp item, boolean inactive) {
        // Capture before state for audit
        Map<String, Object> beforeData = createAuditMap(item);
        item.setInactive(inactive);
        JsfUtil.addSuccessMessage(inactive ? "AMP Deactivated Successfully" : "AMP Activated Successfully");

        getFacade().edit(item);

        // Log audit for status change
        Map<String, Object> afterData = createAuditMap(item);
        String action = inactive ? "Deactivate AMP" : "Activate AMP";
        auditService.logAudit(beforeData, afterData,
                getSessionController().getLoggedUser(),
                "Amp", action, item.getId());

        // Refresh displays
        recreateModel();
        ampDtos = null; // Force refresh of DTO list
    }

    public String getToggleStatusButtonText() {
        if (current == null || current.getId() == null) {
            return "Toggle Status";
        }
        return current.isInactive() ? "Activate" : "Deactivate";
    }

    public String getToggleStatusButtonIcon() {
        if (current == null || current.getId() == null) {
            return "fas fa-toggle-off";
        }
        return current.isInactive() ? "fas fa-check-circle" : "fas fa-times-circle";
    }

    public String getToggleStatusButtonClass() {
        if (current == null || current.getId() == null) {
            return "ui-button-secondary";
        }
        // If inactive, show green "Activate" button
        // If active, show orange "Deactivate" button
        return current.isInactive() ? "ui-button-success" : "ui-button-warning";
    }

    // ===================== Audit History Management =====================

    public void fillAmpAuditEvents() {
        if (current != null && current.getId() != null) {
            try {
                String jpql = "SELECT a FROM AuditEvent a WHERE a.objectId = :objectId "
                        + "AND a.entityType = :entityType ORDER BY a.eventDataTime DESC";
                Map<String, Object> parameters = new HashMap<>();
                parameters.put("objectId", current.getId());
                parameters.put("entityType", "Amp");

                ampAuditEvents = auditEventFacade.findByJpql(jpql, parameters);
            } catch (Exception e) {
                ampAuditEvents = new ArrayList<>();
                JsfUtil.addErrorMessage("Error loading audit history: " + e.getMessage());
            }
        } else {
            ampAuditEvents = new ArrayList<>();
        }
    }

    public String navigateToAmpAuditEvents() {
        fillAmpAuditEvents();
        return "/pharmacy/admin/amp_audit_events?faces-redirect=true";
    }

    public List<AuditEvent> getAmpAuditEvents() {
        if (ampAuditEvents == null) {
            fillAmpAuditEvents();
        }
        return ampAuditEvents;
    }

    public void refreshAuditEvents() {
        ampAuditEvents = null;
        fillAmpAuditEvents();
    }

    // ===================== List Page Methods =====================

    public List<AmpDto> getPharmacyAmpListDtos() {
        if (pharmacyAmpListDtos == null) {
            String jpql = "SELECT new com.divudi.core.data.dto.AmpDto("
                    + "a.id, a.name, a.code, a.barcode, a.inactive, "
                    + "v.name, df.name, cat.name, "
                    + "a.numberOfDaysToMarkAsShortExpiary, "
                    + "a.discountAllowed, a.refundsAllowed, "
                    + "a.consumptionAllowed, a.allowFractions) "
                    + "FROM Amp a "
                    + "LEFT JOIN a.vmp v "
                    + "LEFT JOIN a.dosageForm df "
                    + "LEFT JOIN a.category cat "
                    + "WHERE a.retired=false AND a.departmentType=:dep ";

            Map<String, Object> params = new HashMap<>();
            params.put("dep", DepartmentType.Pharmacy);

            if ("active".equals(filterStatus)) {
                jpql += "AND a.inactive=:inact ";
                params.put("inact", false);
            } else if ("inactive".equals(filterStatus)) {
                jpql += "AND a.inactive=:inact ";
                params.put("inact", true);
            }

            jpql += "ORDER BY a.name";

            pharmacyAmpListDtos = (List<AmpDto>) getEjbFacade().findLightsByJpql(jpql, params);
        }
        return pharmacyAmpListDtos;
    }

    public String navigateToAmpList() {
        filterStatus = "all";
        pharmacyAmpListDtos = null;
        getPharmacyAmpListDtos();
        return "/pharmacy/admin/amp_list?faces-redirect=true";
    }

    // ===================== JSF AmpDto Converter =====================

    @FacesConverter("ampDtoConverter")
    public static class AmpDtoConverter implements Converter {
        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.isEmpty()) {
                return null;
            }
            try {
                Long id = Long.parseLong(value);
                AmpController controller = (AmpController) facesContext.getApplication()
                        .getELResolver().getValue(facesContext.getELContext(), null, "ampController");

                Amp entity = controller.getFacade().find(id);
                return entity != null ? controller.createAmpDto(entity) : null;
            } catch (Exception e) {
                return null;
            }
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof AmpDto) {
                AmpDto dto = (AmpDto) object;
                return dto.getId() != null ? dto.getId().toString() : null;
            }
            throw new IllegalArgumentException("Expected AmpDto object");
        }
    }

    /**
     *
     */
    @FacesConverter(forClass = Amp.class)
    public static class AmpConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.isEmpty()) {
                return null;
            }
            AmpController controller = (AmpController) facesContext.getApplication().getELResolver().
                    getValue(facesContext.getELContext(), null, "ampController");
            return controller.getEjbFacade().find(getKey(value));
        }

        java.lang.Long getKey(String value) {
            long key;
            try {
                key = Long.parseLong(value);
            } catch (Exception e) {
                key = 0L;
            }
            return key;
        }

        String getStringKey(java.lang.Long value) {
            return String.valueOf(value);
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof Amp) {
                Amp o = (Amp) object;
                return getStringKey(o.getId());
            } else {
                throw new IllegalArgumentException("object " + object + " is of type "
                        + object.getClass().getName() + "; expected type: " + AmpController.class.getName());
            }
        }
    }
}
