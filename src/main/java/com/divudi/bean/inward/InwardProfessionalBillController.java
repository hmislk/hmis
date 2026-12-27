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
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.data.inward.PatientEncounterComponentType;
import com.divudi.core.data.inward.SurgeryBillType;
import com.divudi.ejb.BillNumberGenerator;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillEntry;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.inward.EncounterComponent;
import com.divudi.core.facade.BillEntryFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.EncounterComponentFacade;
import com.divudi.core.facade.FeeFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.service.inward.InwardProfessionalFeeClassificationService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.divudi.bean.common.ConfigOptionController;
import javax.ejb.EJB;
import com.divudi.bean.inward.SurgeryBillController;
import javax.enterprise.context.SessionScoped;
import javax.faces.event.AjaxBehaviorEvent;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.event.TabChangeEvent;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) formatics)
 */
@Named
@SessionScoped
public class InwardProfessionalBillController implements Serializable {

    private static final long serialVersionUID = 1L;
    @Inject
    SessionController sessionController;
    @Inject
    private WebUserController webUserController;
    @Inject
    AdmissionController admissionController;
    @Inject
    InwardSearch inwardSearch;
    @Inject
    SurgeryBillController surgeryBillController;
    @Inject
    BhtSummeryController bhtSummeryController;
    @Inject
    ConfigOptionController configOptionController;
    @Inject
    com.divudi.bean.common.ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private InwardProfessionalFeeClassificationService professionalFeeClassificationService;
    ////////////////////
    @EJB
    private BillFacade ejbFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    FeeFacade feeFacade;
    @EJB
    BillEntryFacade billEntryFacade;
    @EJB
    private BillFeeFacade billFeeFacade;
    @EJB
    private BillSessionFacade billSessionFacade;
    @EJB
    ItemFacade itemFacade;
    @EJB
    private StaffFacade staffFacade;
    ////////////////////
    @Inject
    private BillBeanController billBean;
    @EJB
    BillNumberGenerator billNumberBean;

    //////////////////
    private List<Bill> items = null;
    List<BillFee> lstBillFees;
    List<BillItem> lstBillItems;
    List<BillEntry> lstBillEntries;
    List<BillFee> encounterProfessionalFees;
    double totalProfessionalFeesForEncounter;
    List<BillFee> savedEstimatedProfessionalFees;
    double totalSavedEstimatedProfessionalFeesForEncounter;
    /////////////////
    String patientTabId = "tabNewPt";
    String selectText = "";
    private String ageText;
    private Speciality speciality;
    private Staff staff;
    private Map<Long, Staff> pendingPackageStaffByFeeId = new HashMap<>();
    private Bill current;
    private Institution institution;
    BillEntry removeBillEntry;
    private BillFee currentBillFee;
    /** The last Fee Category the system applied as a default (not chosen by the user). */
    private InwardChargeType lastAutoFeeCategory;
    private double billTotal;
    double cashPaid;
    double cashBalance;
    private Integer index;
    private Date newDob;
    boolean toClearBill = false;
    boolean printPreview;
    Bill batchBill;
    Bill selectedSurgeryBill;
    Bill lastSavedProfessionalFeeBill;
    boolean settlePreview = false;
    List<Bill> surgeryProfessionalFeeBills;
    EncounterComponent proEncounterComponent;
    List<EncounterComponent> proEncounterComponents;
    @EJB
    EncounterComponentFacade encounterComponentFacade;
    // Print config temp fields (loaded into dialog, not persisted directly)
    boolean profFeeA4;
    boolean profFee5x5;
    boolean profFeePos;

    public List<Staff> completeItems(String qry) {
        HashMap hm = new HashMap();
        String sql;
        sql = "select c from Staff c "
                + " where c.retired=false ";

        if (getProEncounterComponent() != null && getProEncounterComponent().getBillFee() != null && getProEncounterComponent().getBillFee().getSpeciality() != null) {
            sql += " and c.speciality=:sp";
            hm.put("sp", getProEncounterComponent().getBillFee().getSpeciality());
        }
        sql += " and ((c.person.name) like :q "
                + " or (c.code) like :q )"
                + " order by c.person.name";

        hm.put("q", "%" + qry.toUpperCase() + "%");
        List<Staff> s = getStaffFacade().findByJpql(sql, hm, 20);
        ////// // System.out.println("s = " + s);
        return s;
    }

    public EncounterComponentFacade getEncounterComponentFacade() {
        return encounterComponentFacade;
    }

    public void setEncounterComponentFacade(EncounterComponentFacade encounterComponentFacade) {
        this.encounterComponentFacade = encounterComponentFacade;
    }

    public List<EncounterComponent> getProEncounterComponents() {
        if (proEncounterComponents == null) {
            proEncounterComponents = new ArrayList<>();
        }
        return proEncounterComponents;
    }

    public void setProEncounterComponents(List<EncounterComponent> proEncounterComponents) {
        this.proEncounterComponents = proEncounterComponents;
    }

    public EncounterComponent getProEncounterComponent() {
        if (proEncounterComponent == null) {
            proEncounterComponent = new EncounterComponent();
            proEncounterComponent.setBillFee(new BillFee());
        }
        return proEncounterComponent;
    }

    public void setProEncounterComponent(EncounterComponent proEncounterComponent) {
        this.proEncounterComponent = proEncounterComponent;
    }

    private boolean generalChecking() {
        if (getBatchBill().getPatientEncounter() == null) {
            JsfUtil.addErrorMessage("Admission ?");
            return true;
        }
        if (getBatchBill().getProcedure().getItem() == null) {
            JsfUtil.addErrorMessage("Select Surgery");
            return true;
        }

        if (inwardBean.refuseChargesOnLatestState(getBatchBill().getPatientEncounter())) {
            getBatchBill().setPatientEncounter(inwardBean.reloadAdmission(getBatchBill().getPatientEncounter()));
            return true;
        }

        if (getBatchBill().getPatientEncounter().isNursingDischarged()
                && !webUserController.hasPrivilege("InwardAddChargesAfterNursingDischarge")) {
            JsfUtil.addErrorMessage("Cannot add charges: nursing discharge has been confirmed for this patient.");
            return true;
        }

        return false;

    }

    public void updateProFee(BillFee bf) {
        updateBillFee(bf);
    }

    private void updateBillItem(BillItem billItem) {
        double value = getBillBean().getTotalByBillFee(billItem);
        billItem.setNetValue(value);
        getBillItemFacade().edit(billItem);
    }

    private void updateBill(Bill bill) {
        double value = getBillBean().getTotalByBillItem(bill);
        bill.setTotal(value);
        bill.setNetTotal(value);
        getEjbFacade().edit(bill);
    }

    public void removeProEncFromList(EncounterComponent encounterComponent) {
        removeEncounterComponentFromList(encounterComponent, getProEncounterComponents());
    }

    private void removeEncounterComponentFromList(EncounterComponent encounterComponent, List<EncounterComponent> list) {
        list.remove(encounterComponent.getOrderNo());

        int index = 0;
        for (EncounterComponent ec : list) {
            ec.setOrderNo(index++);
        }

    }

    public void removeProEncFromDbase(EncounterComponent encounterComponent) {
        if (generalChecking()) {
            return;
        }

        if (encounterComponent.getBillFee().getPaidValue() != 0) {
            JsfUtil.addErrorMessage("Staff Payment Already Paid U cant Remove");
            return;
        }

        retiredEncounterComponent(encounterComponent);
        retiredBillFee(encounterComponent.getBillFee());

        updateBillItem(encounterComponent.getBillItem());
        updateBill(encounterComponent.getBillItem().getBill());
        getBillBean().updateSurgeryServiceBatchBillAfterSave(getBatchBill());

    }

    private void retiredEncounterComponent(EncounterComponent encounterComponent) {
        encounterComponent.setRetired(true);
        encounterComponent.setRetiredAt(new Date());
        encounterComponent.setRetirer(getSessionController().getLoggedUser());
        getEncounterComponentFacade().edit(encounterComponent);
    }

    private void retiredBillFee(BillFee removingFee) {

        if (removingFee != null) {
            removingFee.setRetired(true);
            removingFee.setRetiredAt(new Date());
            removingFee.setRetirer(getSessionController().getLoggedUser());
            getBillFeeFacade().edit(removingFee);

        }

    }

    private void saveBill(Bill bill, BillNumberSuffix billNumberSuffix) {
        if (bill.getId() == null) {
            bill.setForwardReferenceBill(getBatchBill());
            bill.setSurgeryBillType(SurgeryBillType.ProfessionalFee);
            bill.setCreatedAt(Calendar.getInstance().getTime());
            bill.setCreater(getSessionController().getLoggedUser());
            bill.setBillDate(new Date());
            bill.setBillTime(new Date());
            bill.setPatientEncounter(getBatchBill().getPatientEncounter());
            if (getBatchBill().getPatientEncounter() != null) {
                bill.setPatient(getBatchBill().getPatientEncounter().getPatient());
            }
            bill.setProcedure(getBatchBill().getProcedure());
            bill.setDepartment(getSessionController().getDepartment());
            bill.setInstitution(getSessionController().getInstitution());

            bill.setDeptId(getBillNumberBean().departmentBillNumberGenerator(getSessionController().getDepartment(), bill.getBillType(), BillClassType.BilledBill, billNumberSuffix));
            bill.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), bill.getBillType(), BillClassType.BilledBill, billNumberSuffix));

            getEjbFacade().create(bill);
        } else {
            getEjbFacade().edit(bill);
        }
    }

    private void saveBillItem(BillItem billItem, Bill bill) {
        if (billItem.getId() == null) {
            billItem.setBill(bill);
            billItem.setCreatedAt(new Date());
            billItem.setCreater(getSessionController().getLoggedUser());

            getBillItemFacade().create(billItem);
        } else {
            getBillItemFacade().edit(billItem);
        }

    }

    private void saveBillFee(BillFee bf, Bill bill, BillItem bIllItem, double value) {
        if (bf.getId() == null) {
            bf.setBill(bill);
            bf.setFee(getInwardBean().getStaffFeeForInward(getSessionController().getLoggedUser()));
            bf.setBillItem(bIllItem);
            bf.setCreatedAt(Calendar.getInstance().getTime());
            bf.setCreater(getSessionController().getLoggedUser());

            bf.setFeeAt(Calendar.getInstance().getTime());
            bf.setFeeValue(value);
            bf.setFeeGrossValue(value);
            bf.setDepartment(getSessionController().getDepartment());
            bf.setPatienEncounter(getBatchBill().getProcedure());
            bf.setPatient(getBatchBill().getPatientEncounter().getPatient());
            bf.setInstitution(getSessionController().getInstitution());

            getBillFeeFacade().create(bf);
        } else {
            getBillFeeFacade().edit(bf);
        }
    }

    private void saveEncounterComponent(BillItem billItem, EncounterComponent ec) {
        if (ec.getId() == null) {
            ec.setBillItem(billItem);
            ec.setCreatedAt(Calendar.getInstance().getTime());
            ec.setCreater(getSessionController().getLoggedUser());
            ec.setPatientEncounter(getBatchBill().getProcedure());
            if (ec.getBillFee() != null) {
                ec.setStaff(ec.getBillFee().getStaff());
            }
            getEncounterComponentFacade().create(ec);
        } else {
            getEncounterComponentFacade().edit(ec);
        }
    }

    private boolean saveProfessionalBill() {
        BillItem bItem;
        if (getCurrent().getId() == null) {
            saveBill(getCurrent(), BillNumberSuffix.INWPRO);
            bItem = new BillItem();
            saveBillItem(bItem, getCurrent());
        } else {
            getEjbFacade().edit(getCurrent());
            bItem = getBillBean().fetchFirstBillItem(getCurrent());
        }

        for (EncounterComponent ec : getProEncounterComponents()) {
            saveBillFee(ec.getBillFee(), getCurrent(), bItem, ec.getBillFee().getFeeValue());
            saveEncounterComponent(bItem, ec);
        }

        updateBillItem(bItem);
        getCurrent().setBillTypeAtomic(BillTypeAtomic.INWARD_THEATRE_PROFESSIONAL_FEE_BILL);
        updateBill(getCurrent());

        return false;
    }

    public void saveSurgeryProfessional() {
        saveSurgeryProfessionalChecked();
    }

    /**
     * Same save as {@link #saveSurgeryProfessional()}; returns false when the
     * admission-state check refused it (nothing saved), true when saved. Callers
     * that do more after the save use this so a refusal stops them too.
     */
    boolean saveSurgeryProfessionalChecked() {
        if (generalChecking()) {
            return false;
        }

        if (!getProEncounterComponents().isEmpty()) {
            saveProfessionalBill();
        }

        getBillBean().updateSurgeryServiceBatchBillAfterSave(getBatchBill());

        JsfUtil.addSuccessMessage("Surgery Detail Successfull Updated");

        //    makeNull();
        return true;
    }

    private void updateBillFee(BillFee bf) {
        getBillFeeFacade().edit(bf);
        updateBillItem(bf.getBillItem());
        updateBill(bf.getBill());
        getBillBean().updateSurgeryServiceBatchBillAfterSave(getBatchBill());
    }

    public void addProfessionalFee() {
        if (getBatchBill() != null && surgeryBillController.isSurgeryLockedForAdditions(getBatchBill())) {
            JsfUtil.addErrorMessage("This surgery has been validated and is locked. Revert validation to make changes.");
            return;
        }

        if (generalChecking()) {
            return;
        }

        if (getProEncounterComponent().getBillFee().getStaff() == null) {
            JsfUtil.addErrorMessage("Select Staff ");
            return;
        }

        if (getProEncounterComponent().getBillFee().getProfessionalFeeCategory() == null) {
            getProEncounterComponent().getBillFee().setProfessionalFeeCategory(
                    professionalFeeClassificationService.defaultCategoryFor(getProEncounterComponent().getBillFee().getStaff(),
                            getProEncounterComponent().getBillFee().getSpeciality()));
        }

        if (getProEncounterComponent().getPatientEncounterComponentType() == PatientEncounterComponentType.Performed_By) {
            getBatchBill().setStaff(getProEncounterComponent().getBillFee().getStaff());
        }

        proEncounterComponent.setPatientEncounter(getBatchBill().getPatientEncounter());
        proEncounterComponent.setChildEncounter(getBatchBill().getProcedure());
        proEncounterComponent.setOrderNo(getProEncounterComponents().size() + 1);
        getProEncounterComponents().add(proEncounterComponent);

        proEncounterComponent = null;
        JsfUtil.addSuccessMessage("Fee added. Click 'Save Bill' to confirm.");
    }

    public void onSurgeryProfessionalFeeStaffSelect(AjaxBehaviorEvent event) {
        if (proEncounterComponent != null) {
            applyDefaultFeeCategory(proEncounterComponent.getBillFee());
        }
    }

    /**
     * Re-applies the default Fee Category when the Speciality is changed on the
     * theatre form, including after a staff member is already picked (#23983).
     */
    public void onSurgeryProfessionalFeeSpecialitySelect(AjaxBehaviorEvent event) {
        if (proEncounterComponent != null) {
            applyDefaultFeeCategory(proEncounterComponent.getBillFee());
        }
    }

    /**
     * Presets the fee's category from the selected speciality / staff (see
     * {@link InwardProfessionalFeeClassificationService#defaultCategoryFor(Staff, Speciality)}).
     * With no staff yet, only a speciality that has a configured default sets it,
     * so picking an unconfigured speciality first never guesses a category.
     */
    private void applyDefaultFeeCategory(BillFee billFee) {
        if (billFee == null) {
            return;
        }
        if (billFee.getStaff() == null
                && (billFee.getSpeciality() == null || billFee.getSpeciality().getDefaultProfessionalFeeCategory() == null)) {
            return;
        }
        InwardChargeType newDefault
                = professionalFeeClassificationService.defaultCategoryFor(billFee.getStaff(), billFee.getSpeciality());
        // Keep a category the user chose; only replace an empty value or the last default applied here.
        billFee.setProfessionalFeeCategory(InwardProfessionalFeeClassificationService.keepUserChoiceOrApplyDefault(
                billFee.getProfessionalFeeCategory(), lastAutoFeeCategory, newDefault));
        lastAutoFeeCategory = newDefault;
    }

    /** Posts the Fee Category the user picked, so a later Doctor or Speciality pick does not replace it. */
    public void onFeeCategoryChange(AjaxBehaviorEvent event) {
        // The select value is already on the fee; nothing else to do.
    }

    public void saveProfessionalFeeBill() {
        if (getBatchBill() != null && surgeryBillController.isSurgeryLockedForAdditions(getBatchBill())) {
            JsfUtil.addErrorMessage("This surgery has been validated and is locked. Revert validation to make changes.");
            return;
        }

        if (generalChecking()) {
            return;
        }
        if (getProEncounterComponents().isEmpty()) {
            JsfUtil.addErrorMessage("Add at least one fee before saving.");
            return;
        }
        if (!saveSurgeryProfessionalChecked()) {
            return;
        }
        lastSavedProfessionalFeeBill = current;
        fetchSurgeryProfessionalFeeBills();
        makeNullList();
        current = null;
        settlePreview = true;
        surgeryBillController.refreshProEncounterComponents();
        // The Interim Bill (BhtSummeryController) is @SessionScoped and caches its
        // Professional Fees tab list (profesionallFee) until explicitly invalidated.
        // Many pages navigate straight to inward_bill_intrim.xhtml without going through
        // a BhtSummeryController navigation method that would refresh it, so without this
        // call a surgery professional fee saved here would not show up in the Interim Bill
        // until some unrelated action happened to reset the cache. See issue #20146.
        bhtSummeryController.refreshProfesionallFee();
        JsfUtil.addSuccessMessage("Professional fee bill saved.");
    }

    public void clearProfessionalFeeForm() {
        makeNullList();
        current = null;
        lastSavedProfessionalFeeBill = null;
        settlePreview = false;
    }

    public Bill getLastSavedProfessionalFeeBill() {
        return lastSavedProfessionalFeeBill;
    }

    public boolean isSettlePreview() {
        return settlePreview;
    }

    public void setSettlePreview(boolean settlePreview) {
        this.settlePreview = settlePreview;
    }

    public List<EncounterComponent> getEncounterComponentsForBill(Bill bill) {
        if (bill == null) {
            return new ArrayList<>();
        }
        String jpql = "SELECT ec FROM EncounterComponent ec"
                + " WHERE ec.retired=false AND ec.billItem.bill=:bill ORDER BY ec.orderNo";
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bill", bill);
        return getEncounterComponentFacade().findByJpql(jpql, hm);
    }

    public void loadProfFeeConfig() {
        profFeeA4 = configOptionController.getBooleanValueByKey("Surgery Professional Fee Bill is A4Paper", true);
        profFee5x5 = configOptionController.getBooleanValueByKey("Surgery Professional Fee Bill is FiveFivePaper", false);
        profFeePos = configOptionController.getBooleanValueByKey("Surgery Professional Fee Bill is PosPaper", false);
    }

    public void saveProfFeeConfig() {
        configOptionController.setBooleanValueByKey("Surgery Professional Fee Bill is A4Paper", profFeeA4);
        configOptionController.setBooleanValueByKey("Surgery Professional Fee Bill is FiveFivePaper", profFee5x5);
        configOptionController.setBooleanValueByKey("Surgery Professional Fee Bill is PosPaper", profFeePos);
        JsfUtil.addSuccessMessage("Print settings saved.");
    }

    public boolean isProfFeeA4() { return profFeeA4; }
    public void setProfFeeA4(boolean profFeeA4) { this.profFeeA4 = profFeeA4; }
    public boolean isProfFee5x5() { return profFee5x5; }
    public void setProfFee5x5(boolean profFee5x5) { this.profFee5x5 = profFee5x5; }
    public boolean isProfFeePos() { return profFeePos; }
    public void setProfFeePos(boolean profFeePos) { this.profFeePos = profFeePos; }

    public Bill getBatchBill() {
        return batchBill;
    }

    public void setBatchBill(Bill batchBill) {
        this.batchBill = batchBill;
    }

    public List<Staff> completeStaff(String query) {
        List<Staff> suggestions;
        String sql;
        HashMap hm = new HashMap();

        if (getCurrentBillFee() != null && getCurrentBillFee().getSpeciality() != null) {
            sql = " select p from Staff p where p.retired=false and "
                    + " ((p.person.name) like :q "
                    + " or  (p.code) like :q  ) "
                    + " and p.speciality=:spe order by p.person.name";
            hm.put("spe", getCurrentBillFee().getSpeciality());
        } else {
            sql = " select p from Staff p where p.retired=false and "
                    + " ((p.person.name) "
                    + " like :q or  (p.code) like :q "
                    + " ) order by p.person.name";
        }
        hm.put("q", "%" + query.toUpperCase() + "%");
        suggestions = getStaffFacade().findByJpql(sql, hm, 20);

        return suggestions;
    }

    public void onDoctorSelect(AjaxBehaviorEvent event) {
        if (currentBillFee != null && currentBillFee.getStaff() != null && currentBillFee.getStaff().getSpeciality() != null) {
            currentBillFee.setSpeciality(currentBillFee.getStaff().getSpeciality());
        }
        applyDefaultFeeCategory(currentBillFee);
    }

    /**
     * Re-applies the default Fee Category when the Speciality is changed on the
     * ward form, including after a staff member is already picked (#23983).
     */
    public void onSpecialitySelect(AjaxBehaviorEvent event) {
        applyDefaultFeeCategory(currentBillFee);
    }

    /** The 3 Fee Category choices offered on the professional-fee entry forms, in display order. */
    public List<InwardChargeType> getProfessionalFeeCategoryOptions() {
        return Arrays.asList(
                InwardChargeType.ProfessionalCharge,
                InwardChargeType.DoctorAndNurses,
                InwardChargeType.TechnicianAndParamedicalCharge);
    }

    public boolean isToClearBill() {
        return toClearBill;
    }

    public void setToClearBill(boolean toClearBill) {
        this.toClearBill = toClearBill;
    }

    public void updateFees(AjaxBehaviorEvent event) {
    }

    public double getCashPaid() {
        return cashPaid;
    }

    public void setCashPaid(double cashPaid) {
        this.cashPaid = cashPaid;
        cashBalance = cashPaid - current.getTotal();
    }

    public double getCashBalance() {
        return cashBalance;
    }

    public void setCashBalance(double cashBalance) {
        this.cashBalance = cashBalance;
    }

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public BillEntry getRemoveBillEntry() {
        return removeBillEntry;
    }

    public void setRemoveBillEntry(BillEntry removeBillEntry) {
        this.removeBillEntry = removeBillEntry;
    }

    public ItemFacade getItemFacade() {
        return itemFacade;
    }

    public void setItemFacade(ItemFacade itemFacade) {
        this.itemFacade = itemFacade;
    }

    public AdmissionController getAdmissionController() {
        return admissionController;
    }

    public List<Item> completeItem(String qry) {
        return getItemFacade().findByJpql("select c from Item c where c.retired=false and (type(c) = Service or type(c) = Packege ) and (c.name) like :q order by c.name", java.util.Map.of("q", "%" + qry.toUpperCase() + "%"));
    }

    public void setAdmissionController(AdmissionController admissionController) {
        this.admissionController = admissionController;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    public BillEntryFacade getBillEntryFacade() {
        return billEntryFacade;
    }

    public void setBillEntryFacade(BillEntryFacade billEntryFacade) {
        this.billEntryFacade = billEntryFacade;
    }

    public List<BillEntry> getLstBillEntries() {
        if (lstBillEntries == null) {
            lstBillEntries = new ArrayList<BillEntry>();
        }
        return lstBillEntries;
    }

    public void setLstBillEntries(List<BillEntry> lstBillEntries) {
        this.lstBillEntries = lstBillEntries;
    }

    public List<BillFee> getLstBillFees() {
        if (lstBillFees == null) {
            // lstBillFees = getBillBean().billFeesFromBillEntries(getLstBillEntries());
            lstBillFees = new ArrayList<>();
        }
        return lstBillFees;
    }

    public void setLstBillFees(List<BillFee> lstBillFees) {
        this.lstBillFees = lstBillFees;
    }

    public List<BillItem> getLstBillItems() {
        if (lstBillItems == null) {
            lstBillItems = getBillBean().billItemsFromBillEntries(getLstBillEntries());
        }
        return lstBillItems;
    }

    public void setLstBillItems(List<BillItem> lstBillItems) {
        this.lstBillItems = lstBillItems;
    }

    public String getPatientTabId() {
        return patientTabId;
    }

    public void setPatientTabId(String patientTabId) {
        this.patientTabId = patientTabId;
    }

    public FeeFacade getFeeFacade() {
        return feeFacade;
    }

    public void setFeeFacade(FeeFacade feeFacade) {
        this.feeFacade = feeFacade;
    }

    private void recreateBillItems() {
        //Only remove Total and BillComponenbts,Fee and Sessions. NOT bill Entries
        lstBillFees = null;
        lstBillItems = null;

        billTotal = 0.0;
    }

    public void addToProBill() {
        if (getCurrent().getId() == null) {
            // A new bill must be a regular professional bill, so the saved fee is found by the
            // "Collected by Doctor" notice even after an estimate was entered earlier.
            getCurrent().setBillType(BillType.InwardProfessional);
        }
        getCurrent().setBillTypeAtomic(BillTypeAtomic.INWARD_PROFESSIONAL_FEE_BILL);
        addToBill();
    }

    public void addToEstProBill() {
        getCurrent().setBillType(BillType.InwardProfessionalEstimates);
        getCurrent().setBillTypeAtomic(BillTypeAtomic.INWARD_ESTIMATED_PROFESSIONAL_FEE_BILL);
        addToBill();
    }

    private boolean freeOfChargeProfessionalPayment;

    public boolean isFreeOfChargeProfessionalPayment() {
        return freeOfChargeProfessionalPayment;
    }

    public void setFreeOfChargeProfessionalPayment(boolean freeOfChargeProfessionalPayment) {
        this.freeOfChargeProfessionalPayment = freeOfChargeProfessionalPayment;
    }

    /**
     * Set on the add page when the doctor collects this fee from the patient
     * directly. Only settable when the hospital has switched on
     * "Inward Professional Fee - Allow Fee Collected By Doctor".
     */
    private boolean feeCollectedByDoctorProfessionalPayment;

    public boolean isFeeCollectedByDoctorProfessionalPayment() {
        return feeCollectedByDoctorProfessionalPayment;
    }

    public void setFeeCollectedByDoctorProfessionalPayment(boolean feeCollectedByDoctorProfessionalPayment) {
        this.feeCollectedByDoctorProfessionalPayment = feeCollectedByDoctorProfessionalPayment;
    }

    /** True when the "Collected by Doctor" option may be offered on the add page. */
    public boolean isFeeCollectedByDoctorAllowed() {
        return configOptionApplicationController.isInwardProfessionalFeeCollectedByDoctorAllowed();
    }

    public void addToBill() {
        if (getCurrent().getPatientEncounter() == null) {
            JsfUtil.addErrorMessage("Please Select Patient Encounter");
            return;
        }

        if (inwardBean.refuseChargesOnLatestState(getCurrent().getPatientEncounter())) {
            getCurrent().setPatientEncounter(inwardBean.reloadAdmission(getCurrent().getPatientEncounter()));
            return;
        }

        if (getCurrent().getPatientEncounter().isNursingDischarged()
                && !webUserController.hasPrivilege("InwardAddChargesAfterNursingDischarge")) {
            JsfUtil.addErrorMessage("Cannot add charges: nursing discharge has been confirmed for this patient.");
            return;
        }

        if (currentBillFee == null) {
            JsfUtil.addErrorMessage("Nothing to add");
            return;
        }

        // A fee restored after a refused add may still carry the flags of the earlier attempt:
        // set both switch-derived flags from the current switches on every attempt.
        currentBillFee.setFreeOfCharge(isFreeOfChargeProfessionalPayment());
        currentBillFee.setCollectedByDoctorAtBilling(feeCollectedByDoctorProfessionalPayment
                && getCurrent().getBillTypeAtomic() == BillTypeAtomic.INWARD_PROFESSIONAL_FEE_BILL);

        if (currentBillFee.getSpeciality() == null) {
            JsfUtil.addErrorMessage("Please select a Speciality");
            return;
        } else if (currentBillFee.getStaff() == null) {
            JsfUtil.addErrorMessage("Please select a Staff");
            return;
        } else if (currentBillFee.getFeeValue() == 0.0 && !isFreeOfChargeProfessionalPayment()) {
            JsfUtil.addErrorMessage("Please add fee");
            return;
        } else if (currentBillFee.getFeeAt() == null) {
            JsfUtil.addErrorMessage("Please select Date");
            return;
        }

        // The switch was ticked while the option was on, and the option has since been turned off.
        if (feeCollectedByDoctorProfessionalPayment && !isFeeCollectedByDoctorAllowed()) {
            feeCollectedByDoctorProfessionalPayment = false;
            JsfUtil.addErrorMessage("Collected by Doctor is no longer allowed. Review the fee and add it again.");
            return;
        }

        // Check both switches before the fee is changed.
        if (isFreeOfChargeProfessionalPayment()) {
            if (currentBillFee.getFeeValue() != 0.0) {
                JsfUtil.addErrorMessage("Do not add fee when it marked free of charge.");
                return;
            }
            if (feeCollectedByDoctorProfessionalPayment) {
                JsfUtil.addErrorMessage("A fee cannot be both Free of Charge and Collected by Doctor.");
                return;
            }
        }

        // A fee the doctor collects directly from the patient (never for estimates).
        boolean collectedByDoctor = feeCollectedByDoctorProfessionalPayment
                && getCurrent().getBillTypeAtomic() == BillTypeAtomic.INWARD_PROFESSIONAL_FEE_BILL;
        if (collectedByDoctor) {
            if (getCurrent().getBillType() != BillType.InwardProfessional) {
                JsfUtil.addErrorMessage("Collected by Doctor cannot be added to this bill. Start a new professional fee bill.");
                return;
            }
            // paidValue/settleValue stay 0 so the bill can still be cancelled and the fee
            // removed or edited; the doctor payment due lists and reports skip this flag.
        }

        if (getCurrent().getId() == null) {
            getCurrent().setDepartment(getSessionController().getLoggedUser().getDepartment());
            getCurrent().setInstitution(getSessionController().getLoggedUser().getInstitution());
        }

        currentBillFee.setPatienEncounter(getCurrent().getPatientEncounter());
        currentBillFee.setOrderNo(getLstBillFees().size() + 1);
        BillFee addedFee = getCurrentBillFee();
        getLstBillFees().add(addedFee);

        calTotals();
        //    clearBillItemValues();

        currentBillFee = null;
        lastAutoFeeCategory = null;

        if (!saveChecked()) {
            // Refused: take back only the fee this attempt added and give the input back for a retry.
            getLstBillFees().removeIf(f -> f == addedFee);
            currentBillFee = addedFee;
            calTotals();
            return;
        }
        freeOfChargeProfessionalPayment = false;
        feeCollectedByDoctorProfessionalPayment = false;
        //   JsfUtil.addSuccessMessage("Fee Added");
    }

    public void assignStaffToPackageFee(BillFee billFee, Staff staff) {
        if (billFee == null || billFee.getSourcePackageItem() == null) {
            JsfUtil.addErrorMessage("This action is only for package-included professional fee roles.");
            return;
        }
        if (staff == null) {
            JsfUtil.addErrorMessage("Please select a Staff");
            return;
        }
        if (billFee.getSpeciality() != null
                && (staff.getSpeciality() == null || !staff.getSpeciality().equals(billFee.getSpeciality()))) {
            JsfUtil.addErrorMessage("Selected staff's speciality does not match this fee role's required speciality ("
                    + billFee.getSpeciality().getName() + ").");
            return;
        }
        double lockedFee = billFee.getOverriddenRate() != null ? billFee.getOverriddenRate() : billFee.getFeeValue();
        billFee.setStaff(staff);
        billFee.setProfessionalFeeCategory(professionalFeeClassificationService.defaultCategoryFor(staff, billFee.getSpeciality()));
        billFee.setFeeValue(lockedFee);
        billFee.setFeeGrossValue(lockedFee);
        getBillFeeFacade().edit(billFee);
        JsfUtil.addSuccessMessage("Staff assigned. Fee amount unchanged.");
    }

    public void feeChanged(BillFee bf) {
        lstBillItems = null;
        getLstBillItems();
        calTotals();

        getBillFeeFacade().edit(bf);
        getBillItemFacade().edit(billItem);
        getEjbFacade().edit(current);
    }

    private void calTotals() {
        double tot = 0.0;
        double dis = 0.0;
        int index = 0;
        for (BillFee bf : getLstBillFees()) {
            bf.setOrderNo(index++);
            // A fee collected by the doctor is not a hospital charge.
            if (bf.isCollectedByDoctorAtBilling()) {
                continue;
            }
            tot += bf.getFeeValue();
        }

        getBillItem().setGrossValue(tot);
        getBillItem().setNetValue(tot);

        getCurrent().setDiscount(dis);
        getCurrent().setTotal(tot);
        getCurrent().setNetTotal(tot - dis);

    }

    public void clearBillItemValues() {
        //setCurrentBillItem(null);
        // setCurrentBillFee(null);
        recreateBillItems();
    }

    public void onTabChange(TabChangeEvent event) {
        setPatientTabId(event.getTab().getId());

    }

    private void saveBill() {
        if (getCurrent().getId() == null) {

            getCurrent().setDeptId(getBillNumberBean().departmentBillNumberGenerator(getSessionController().getDepartment(), getCurrent().getBillType(), BillClassType.BilledBill, BillNumberSuffix.INWPRO));
            getCurrent().setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), getCurrent().getBillType(), BillClassType.BilledBill, BillNumberSuffix.INWPRO));

            getCurrent().setBillDate(new Date());
            getCurrent().setBillTime(new Date());
            if (getCurrent().getPatientEncounter() != null) {
                getCurrent().setPatient(getCurrent().getPatientEncounter().getPatient());
            }

            getCurrent().setCreatedAt(new Date());
            getCurrent().setCreater(getSessionController().getLoggedUser());

            getFacade().create(getCurrent());
        } else {
            getFacade().edit(getCurrent());
        }

    }

    private boolean errorCheck() {
        if (getCurrent().getPatientEncounter() == null) {
            JsfUtil.addErrorMessage("Selct Patient Encounter");
            return true;
        }

        if (inwardBean.refuseChargesOnLatestState(getCurrent().getPatientEncounter())) {
            getCurrent().setPatientEncounter(inwardBean.reloadAdmission(getCurrent().getPatientEncounter()));
            return true;
        }

        if (getCurrent().getPatientEncounter().isNursingDischarged()
                && !webUserController.hasPrivilege("InwardAddChargesAfterNursingDischarge")) {
            JsfUtil.addErrorMessage("Cannot add charges: nursing discharge has been confirmed for this patient.");
            return true;
        }

        if (lstBillFees.size() <= 0) {
            JsfUtil.addErrorMessage("Professional Fee Should Not Empty");
            return true;
        }

        return false;
    }

    public void save() {
        saveChecked();
    }

    /** Same as {@link #save()}; returns false when the checks refused the save. */
    boolean saveChecked() {
        if (errorCheck()) {
            return false;
        }

        saveBill();
        saveBillItem(getCurrent());

        for (BillFee bf : getLstBillFees()) {
            saveBillFee(getCurrent(), getBillItem(), bf);
        }

        fetchEncounterProfessionalFees();
        fetchSavedEstimatedProfessionalFees();
        // The Interim Bill (BhtSummeryController) is @SessionScoped and caches its
        // Professional Fees tab list (profesionallFee) until explicitly invalidated.
        // Without this call, a fee added here would not show up in the Interim Bill
        // until some unrelated action happened to reset the cache. Same class of bug
        // fixed for the surgery/theatre save path under #20146. See issue #24210.
        bhtSummeryController.refreshProfesionallFee();

        printPreview = true;

        JsfUtil.addSuccessMessage("Bill Saved");
        return true;
    }

    public void selectBatchBillListener() {
        makeNullList();
        Bill fetchedBill = getBillBean().fetchByForwardBill(getBatchBill(), SurgeryBillType.ProfessionalFee);
        if (fetchedBill != null) {
            setCurrent(fetchedBill);
            List<EncounterComponent> enc = getBillBean().getEncounterComponents(getCurrent());

            if (enc != null) {
                setProEncounterComponents(enc);
            }
        } else {
            current = null;
        }

    }

    public void makeNull() {
        Date startTime = new Date();
        Date fromDate = null;
        Date toDate = null;
        current = null;
        batchBill = null;
        selectedSurgeryBill = null;
        surgeryProfessionalFeeBills = null;
        lastSavedProfessionalFeeBill = null;
        settlePreview = false;
        printPreview = false;
        institution = sessionController.getInstitution();
        makeNullList();

    }

    public void addAnotherProfessionalFee() {
        PatientEncounter pe = null;
        if (current != null) {
            pe = current.getPatientEncounter();
        }
        current = null;
        printPreview = false;
        makeNullList();
        if (pe != null) {
            getCurrent().setPatientEncounter(pe);
            fetchEncounterProfessionalFees();
        }
    }

    public void selectPatientEncounter() {
        fetchEncounterProfessionalFees();
    }

    public List<Admission> completePatientByInstitution(String query) {
        return admissionController.completePatientNotFinalizedByInstitution(query, getInstitution());
    }

    public void onInstitutionChange() {
        makeNull();
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public String navigateToAddProfessionalFeesFromMenu() {
        makeNull();
        return "/inward/inward_bill_professional?faces-redirect=true";
    }

    public String navigateToAddProfessionalFeesFromInpatientProfile(PatientEncounter pe) {
        makeNull();
        getCurrent().setPatientEncounter(pe);
        fetchEncounterProfessionalFees();
        return "/inward/inward_bill_professional?faces-redirect=true";
    }

    public String navigateToAddEstimatedProfessionalFeeFromMenu() {
        makeNull();
        return "/inward/inward_bill_professional_estimate?faces-redirect=true";
    }

    public String navigateToAddEstimatedProfessionalFeeFromInpatientProfile() {
        return "/inward/inward_bill_professional_estimate?faces-redirect=true";
    }

    public String navigateToSurgeryProfessionalFees(Bill surgeryBill) {
        makeNull();
        selectedSurgeryBill = surgeryBill;
        batchBill = surgeryBill;
        getCurrent().setPatientEncounter(surgeryBill.getPatientEncounter());
        fetchEncounterProfessionalFees();
        fetchSurgeryProfessionalFeeBills();
        return "/theater/surgery_professional_fees?faces-redirect=true";
    }

    public String navigateToSurgeryProfessionalFeesList(Bill surgeryBill) {
        makeNull();
        selectedSurgeryBill = surgeryBill;
        fetchSurgeryProfessionalFeeBills();
        return "/theater/surgery_professional_fees_list?faces-redirect=true";
    }

    public String navigateToSurgeryProfessionalFeeCancel(Bill profFeeBill) {
        inwardSearch.setBill(profFeeBill);
        inwardSearch.setComment(null);
        inwardSearch.setPrintPreview(false);
        return "/theater/surgery_professional_fees_cancel?faces-redirect=true";
    }

    private void fetchSurgeryProfessionalFeeBills() {
        surgeryProfessionalFeeBills = null;
        if (selectedSurgeryBill == null) {
            return;
        }
        String jpql = "SELECT b FROM Bill b WHERE b.retired=false "
                + " AND b.forwardReferenceBill=:surg "
                + " AND b.billType=:bt ORDER BY b.createdAt DESC";
        HashMap hm = new HashMap();
        hm.put("surg", selectedSurgeryBill);
        hm.put("bt", BillType.InwardProfessional);
        surgeryProfessionalFeeBills = getEjbFacade().findByJpql(jpql, hm);
    }

    public List<Bill> getSurgeryProfessionalFeeBills() {
        if (surgeryProfessionalFeeBills == null) {
            fetchSurgeryProfessionalFeeBills();
        }
        return surgeryProfessionalFeeBills;
    }

    public void refreshSurgeryProfessionalFeeBills() {
        surgeryProfessionalFeeBills = null;
    }

    public void cancelSurgeryProfessionalFeeBill(Bill bill) {
        inwardSearch.setBill(bill);
        inwardSearch.cancelTheatreProfessionalFeeBill();
        surgeryProfessionalFeeBills = null;
        surgeryBillController.refreshSurgeryBillFromDb();
    }

    public void setSurgeryProfessionalFeeBills(List<Bill> surgeryProfessionalFeeBills) {
        this.surgeryProfessionalFeeBills = surgeryProfessionalFeeBills;
    }

    public Bill getSelectedSurgeryBill() {
        return selectedSurgeryBill;
    }

    public void setSelectedSurgeryBill(Bill selectedSurgeryBill) {
        this.selectedSurgeryBill = selectedSurgeryBill;
    }

    public void makeNullList() {
        currentBillFee = null;
        lastAutoFeeCategory = null;
        // Per-fee switch: cleared with the fee form (a failed add keeps both).
        feeCollectedByDoctorProfessionalPayment = false;
        billItem = null;
        lstBillEntries = null;
        lstBillFees = null;
        lstBillItems = null;
        proEncounterComponent = null;
        proEncounterComponents = null;
        encounterProfessionalFees = null;
        totalProfessionalFeesForEncounter = 0.0;
        savedEstimatedProfessionalFees = null;
        totalSavedEstimatedProfessionalFeesForEncounter = 0.0;
        pendingPackageStaffByFeeId.clear();
    }

    private void fetchEncounterProfessionalFees() {
        encounterProfessionalFees = null;
        totalProfessionalFeesForEncounter = 0.0;
        if (getCurrent().getPatientEncounter() == null) {
            return;
        }
        String sql = "select bf from BillFee bf "
                + " where bf.retired=false "
                + " and bf.bill.retired=false "
                + " and bf.bill.cancelled=false "
                + " and bf.bill.patientEncounter=:pe "
                + " and bf.bill.billType=:bt "
                + " order by bf.createdAt desc";
        HashMap hm = new HashMap();
        hm.put("pe", getCurrent().getPatientEncounter());
        hm.put("bt", BillType.InwardProfessional);
        encounterProfessionalFees = getBillFeeFacade().findByJpql(sql, hm);
        if (encounterProfessionalFees != null) {
            for (BillFee bf : encounterProfessionalFees) {
                totalProfessionalFeesForEncounter += bf.getFeeValue();
            }
        }
    }

    public List<BillFee> getEncounterProfessionalFees() {
        return encounterProfessionalFees;
    }

    public void setEncounterProfessionalFees(List<BillFee> encounterProfessionalFees) {
        this.encounterProfessionalFees = encounterProfessionalFees;
    }

    public double getTotalProfessionalFeesForEncounter() {
        return totalProfessionalFeesForEncounter;
    }

    public void setTotalProfessionalFeesForEncounter(double totalProfessionalFeesForEncounter) {
        this.totalProfessionalFeesForEncounter = totalProfessionalFeesForEncounter;
    }

    private void fetchSavedEstimatedProfessionalFees() {
        savedEstimatedProfessionalFees = null;
        totalSavedEstimatedProfessionalFeesForEncounter = 0.0;
        if (current == null || getCurrent().getPatientEncounter() == null) {
            return;
        }
        String sql = "select bf from BillFee bf "
                + " where bf.retired=false "
                + " and bf.bill.retired=false "
                + " and bf.bill.cancelled=false "
                + " and bf.bill.patientEncounter=:pe "
                + " and bf.bill.billType=:bt "
                + " order by bf.createdAt desc";
        HashMap hm = new HashMap();
        hm.put("pe", getCurrent().getPatientEncounter());
        hm.put("bt", BillType.InwardProfessionalEstimates);
        savedEstimatedProfessionalFees = getBillFeeFacade().findByJpql(sql, hm);
        if (savedEstimatedProfessionalFees != null) {
            for (BillFee bf : savedEstimatedProfessionalFees) {
                totalSavedEstimatedProfessionalFeesForEncounter += bf.getFeeValue();
            }
        }
    }

    public List<BillFee> getSavedEstimatedProfessionalFees() {
        if (savedEstimatedProfessionalFees == null) {
            fetchSavedEstimatedProfessionalFees();
        }
        return savedEstimatedProfessionalFees;
    }

    public void setSavedEstimatedProfessionalFees(List<BillFee> savedEstimatedProfessionalFees) {
        this.savedEstimatedProfessionalFees = savedEstimatedProfessionalFees;
    }

    public double getTotalSavedEstimatedProfessionalFeesForEncounter() {
        return totalSavedEstimatedProfessionalFeesForEncounter;
    }

    public void setTotalSavedEstimatedProfessionalFeesForEncounter(double totalSavedEstimatedProfessionalFeesForEncounter) {
        this.totalSavedEstimatedProfessionalFeesForEncounter = totalSavedEstimatedProfessionalFeesForEncounter;
    }

    public void removeSavedEstimatedProfessionalFee(BillFee bf) {
        if (bf == null) {
            return;
        }
        bf.setRetired(true);
        bf.setRetiredAt(new Date());
        bf.setRetirer(getSessionController().getLoggedUser());
        getBillFeeFacade().edit(bf);

        Bill parent = bf.getBill();
        if (parent != null) {
            String activeSql = "select count(b) from BillFee b "
                    + " where b.retired=false "
                    + " and b.bill=:bill ";
            HashMap hm = new HashMap();
            hm.put("bill", parent);
            long activeCount = getBillFeeFacade().findLongByJpql(activeSql, hm);
            if (activeCount == 0L) {
                parent.setRetired(true);
                parent.setRetiredAt(new Date());
                parent.setRetirer(getSessionController().getLoggedUser());
                parent.setCancelled(true);
                getEjbFacade().edit(parent);
            }
        }

        fetchSavedEstimatedProfessionalFees();
        JsfUtil.addSuccessMessage("Estimated professional fee removed.");
    }

    BillItem billItem;

    public BillItem getBillItem() {
        if (billItem == null) {
            billItem = new BillItem();
        }
        return billItem;
    }

    public void setBillItem(BillItem billItem) {
        this.billItem = billItem;
    }

    private void saveBillItem(Bill bill) {

        if (getBillItem().getId() == null) {

            getBillItem().setBill(bill);

            getBillItem().setCreatedAt(new Date());
            getBillItem().setCreater(getSessionController().getLoggedUser());

            getBillItemFacade().create(getBillItem());

        }

    }

    @Inject
    private InwardBeanController inwardBean;

    private void saveBillFee(Bill b, BillItem bItm, BillFee bf) {
        if (bf.getId() == null) {
            bf.setBillItem(bItm);
            bf.setBill(b);
            bf.setFee(getInwardBean().getStaffFeeForInward(getSessionController().getLoggedUser()));
            if (bf.getFeeAt() == null) {
                bf.setFeeAt(new Date());
            }
            bf.setPatienEncounter(getCurrent().getPatientEncounter());
            bf.setPatient(getCurrent().getPatientEncounter().getPatient());
            bf.setCreater(getSessionController().getLoggedUser());
            bf.setCreatedAt(Calendar.getInstance().getTime());

            getBillFeeFacade().create(bf);
        }

    }

    private void clearBillValues() {
        current = null;
        toClearBill = false;

        currentBillFee = new BillFee();
        //currentBillItem = new BillItem();
        setLstBillEntries(null);
    }

    public String getSelectText() {
        return selectText;
    }

    public void setSelectText(String selectText) {
        this.selectText = selectText;
    }

    public BillFacade getEjbFacade() {
        return ejbFacade;
    }

    public void setEjbFacade(BillFacade ejbFacade) {
        this.ejbFacade = ejbFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public InwardProfessionalBillController() {
    }

    public Bill getCurrent() {
        if (current == null) {
            current = new BilledBill();
            current.setBillType(BillType.InwardProfessional);
            current.setBillTypeAtomic(BillTypeAtomic.INWARD_THEATRE_PROFESSIONAL_FEE_BILL);
            current.setDepartment(getSessionController().getLoggedUser().getDepartment());
            current.setInstitution(getSessionController().getLoggedUser().getInstitution());
        }
        return current;
    }

    public void setCurrent(Bill current) {
        this.current = current;
    }

    private BillFacade getFacade() {
        return ejbFacade;
    }

    public void removeBillItem() {
        //TODO: Need to add Logic
        //////// // System.out.println(getIndex());
        if (getIndex() != null) {
            //   boolean remove;
            BillEntry temp = getLstBillEntries().get(getIndex());
            //////// // System.out.println("Removed Item:" + temp.getBillItem().getNetValue());
            recreateList(temp);
            // remove = getLstBillEntries().remove(getIndex());

            //  getLstBillEntries().remove(index);
            ////////// // System.out.println("Is Removed:" + remove);
            calTotals();
            //////// // System.out.println(getCurrent().getNetTotal());
        }
    }

    public void remove(BillFee bf) {
        bf.setRetiredAt(new Date());
        bf.setRetired(true);
        bf.setRetirer(getSessionController().getLoggedUser());
        getBillFeeFacade().edit(bf);

        getLstBillFees().remove(bf.getOrderNo());
        calTotals();
    }

    public void recreateList(BillEntry r) {
        List<BillEntry> temp = new ArrayList<>();
        for (BillEntry b : getLstBillEntries()) {
            if (b.getBillItem().getItem() != r.getBillItem().getItem()) {
                temp.add(b);
                //////// // System.out.println(b.getBillItem().getNetValue());
            }
        }
        lstBillEntries = temp;
        lstBillFees = getBillBean().billFeesFromBillEntries(lstBillEntries);
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public double getBillTotal() {
        if (billTotal == 0.0) {
            billTotal = getBillBean().billTotalFromBillEntries(getLstBillEntries());
        }
        return billTotal;
    }

    public void setBillTotal(double billTotal) {
        this.billTotal = billTotal;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    public BillSessionFacade getBillSessionFacade() {
        return billSessionFacade;
    }

    public void setBillSessionFacade(BillSessionFacade billSessionFacade) {
        this.billSessionFacade = billSessionFacade;
    }

    public Integer getIndex() {
        return index;
    }

    public void setIndex(Integer index) {
        this.index = index;
    }

    public Date getNewDob() {
        return newDob;
    }

    public void setNewDob(Date newDob) {
        this.newDob = newDob;
    }

    public Speciality getSpeciality() {
        return speciality;
    }

    public void setSpeciality(Speciality speciality) {
        this.speciality = speciality;
    }

    public String getAgeText() {
        return ageText;
    }

    public void setAgeText(String ageText) {
        this.ageText = ageText;
    }

    public Staff getStaff() {
        return staff;
    }

    public void setStaff(Staff staff) {
        this.staff = staff;
    }

    public Map<Long, Staff> getPendingPackageStaffByFeeId() {
        if (pendingPackageStaffByFeeId == null) {
            pendingPackageStaffByFeeId = new HashMap<>();
        }
        return pendingPackageStaffByFeeId;
    }

    public BillFee getCurrentBillFee() {
        if (currentBillFee == null) {
            currentBillFee = new BillFee();
            currentBillFee.setFeeAt(new Date());
        }

        return currentBillFee;
    }

    public void setCurrentBillFee(BillFee currentBillFee) {
        this.currentBillFee = currentBillFee;

    }

    public StaffFacade getStaffFacade() {
        return staffFacade;
    }

    public void setStaffFacade(StaffFacade staffFacade) {
        this.staffFacade = staffFacade;
    }

    public BillBeanController getBillBean() {
        return billBean;
    }

    public void setBillBean(BillBeanController billBean) {
        this.billBean = billBean;
    }

    public InwardBeanController getInwardBean() {
        return inwardBean;
    }

    public void setInwardBean(InwardBeanController inwardBean) {
        this.inwardBean = inwardBean;
    }
}
