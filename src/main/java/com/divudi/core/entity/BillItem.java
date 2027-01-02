/*
* Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.entity;

import com.divudi.core.data.BillItemStatus;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.data.lab.Priority;
import com.divudi.core.entity.clinical.Prescription;
import com.divudi.core.entity.inward.InpatientPackageItem;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.pharmacy.Ampp;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.UserStock;
import com.divudi.core.entity.pharmacy.Vmpp;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import javax.persistence.CascadeType;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.ManyToOne;
import javax.persistence.OneToMany;
import javax.persistence.OneToOne;
import javax.persistence.OrderBy;
import javax.persistence.Temporal;
import javax.persistence.Transient;

/**
 *
 * @author buddhika
 */
@Entity
public class BillItem implements Serializable, RetirableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    static final long serialVersionUID = 1L;

    @OneToOne(mappedBy = "billItem", fetch = FetchType.LAZY)
    BillSession billSession;

    @ManyToOne
    private BillItem parentBillItem;

    @OneToOne(mappedBy = "billItem", fetch = FetchType.EAGER, cascade = CascadeType.ALL)
    private PharmaceuticalBillItem pharmaceuticalBillItem;

    Double qty = 0.0;
    @Transient
    private Double absoluteQty;
    @Lob
    String descreption;
    @ManyToOne
    PriceMatrix priceMatrix;
    double remainingQty;
    @OneToOne(cascade = CascadeType.ALL)
    private Prescription prescription;

    //Kown Typo, can not correct because of backword compatability issues
    double Rate;
    double discountRate;
    double marginRate;
    double netRate;

    double grossValue;
    double discount;
    // Manual discount entered at inward-charge-type level on the final bill
    // (level 2 of 3). `discount` on final-bill lines holds the combined
    // item-level + charge-type-level value.
    double chargeTypeDiscount;
    double vat;
    double netValue;
    @Transient
    private double absoluteNetValue;
    private double vatPlusNetValue;
    // Snapshot of item.vatPercentage at billing time, so later changes to the
    // item's VAT % don't retroactively alter historical bills/prints/reports.
    private double vatPercentage;

    private double marginValue;
    private double adjustedValue;
    private double hospitalFee;
    private double collectingCentreFee;
    private double staffFee;
    private double otherFee;
    private double reagentFee;

    @OneToOne(cascade = {CascadeType.PERSIST, CascadeType.MERGE},
              fetch = FetchType.EAGER,
              orphanRemoval = true)
    private BillItemFinanceDetails billItemFinanceDetails;

//    private double dblValue;
    @ManyToOne
    Item item;
    @ManyToOne
    Bill bill;
    @ManyToOne
    Bill expenseBill;
    boolean refunded;
    private boolean billItemRefunded;
    //Created Properties
    @ManyToOne
    WebUser creater;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date createdAt;
    //Edited Properties
    @ManyToOne
    private WebUser editor;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date editedAt;
    //Retairing properties
    boolean retired;
    @ManyToOne
    WebUser retirer;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date retiredAt;
    @Lob
    String retireComments;
    String insId;
    String deptId;
    String catId;
    String sessionId;
    String itemId;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date fromTime;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date toTime;
    @OneToOne(mappedBy = "billItem", fetch = FetchType.EAGER)
    private PatientInvestigation patientInvestigation;
    @OneToOne
    BillItem referanceBillItem;
    @OneToOne
    BillFee paidForBillFee;
    @ManyToOne
    PatientEncounter patientEncounter;
    @Temporal(javax.persistence.TemporalType.DATE)
    Date sessionDate;
    @ManyToOne
    Bill referenceBill;
    @Enumerated(EnumType.STRING)
    InwardChargeType inwardChargeType;
    private Double overriddenRate;
    @ManyToOne
    private InpatientPackageItem sourcePackageItem;
    String agentRefNo;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date billTime;
    @Enumerated(EnumType.STRING)
    private Priority priority;
    @Enumerated(EnumType.ORDINAL)
    private BillItemStatus billItemStatus;
    private double feeValue;
    @ManyToOne
    private Department requestedFromDepartment;
    @ManyToOne
    private Department requestedToDepartment;
    @ManyToOne
    private Department peformedDepartment;
    @Lob
    private String instructions;
    
    private boolean consideredForCosting = true;

//    @Transient
    int searialNo;
    @Transient
    double totalGrnQty;
    @Transient
    private List<Item> tmpSuggession;
    @Transient
    private double tmpQty;
    @Transient
    private double tmpFreeQty;
    @Transient
    private UserStock transUserStock;
    @Transient
    private BillItem transBillItem;
    @Transient
    private double previousRecieveQtyInUnit;
    @Transient
    private double previousRecieveFreeQtyInUnit;
    @Transient
    private double issuedPhamaceuticalItemQty;
    @ManyToOne
    private Staff primaryStaff;

    public double getIssuedPhamaceuticalItemQty() {
        return issuedPhamaceuticalItemQty;
    }

    public void setIssuedPhamaceuticalItemQty(double issuedPhamaceuticalItemQty) {
        this.issuedPhamaceuticalItemQty = issuedPhamaceuticalItemQty;
    }

//    @Transient
//    private double totalHospitalFeeValueTransient;
//    @Transient
//    private double totalDoctorFeeValueTransient;
//    @Transient
//    private double totalProcedureFeeValueTransient;
    @OneToMany(mappedBy = "billItem", fetch = FetchType.EAGER, cascade = CascadeType.ALL)
    private List<BillFee> billFees = new ArrayList<>();
    @OneToMany(mappedBy = "referenceBillItem", fetch = FetchType.LAZY)
    // orderNo holds the manual (drag-and-drop) display order set at settle time;
    // feeAdjusted is the secondary key so historical bills (orderNo all 0) keep
    // their original adjusted-fee ordering.
    @OrderBy("orderNo, feeAdjusted")
    private List<BillFee> proFees = new ArrayList<>();
    @OneToMany(mappedBy = "parentBillItem")
    private List<BillItem> chiledBillItems;

    @Transient
    double transCCFee;
    @Transient
    double transWithOutCCFee;
    @Transient
    boolean transRefund;
    @Transient
    private boolean autoSubstituted = false;
    @Transient
    private String requestedItemName = null;

    public double getVat() {
        return vat;
    }

    public void setVat(double vat) {
        this.vat = vat;
    }

    public double getVatPercentage() {
        return vatPercentage;
    }

    public void setVatPercentage(double vatPercentage) {
        this.vatPercentage = vatPercentage;
    }

    public double getHospitalFee() {
        return hospitalFee;
    }

    public void setHospitalFee(double hospitalFee) {
        this.hospitalFee = hospitalFee;
    }

    public double getStaffFee() {
        return staffFee;
    }

    public void setStaffFee(double staffFee) {
        this.staffFee = staffFee;
    }

    public PriceMatrix getPriceMatrix() {
        return priceMatrix;
    }

    public void setPriceMatrix(PriceMatrix priceMatrix) {
        this.priceMatrix = priceMatrix;
    }

    public double getMarginValue() {
        return marginValue;
    }

    public void setMarginValue(double marginValue) {
        this.marginValue = marginValue;
    }

    public void copy(BillItem billItem) {
        item = billItem.getItem();
        sessionDate = billItem.getSessionDate();
        patientEncounter = billItem.getPatientEncounter();
        patientInvestigation = billItem.getPatientInvestigation();
        inwardChargeType = billItem.getInwardChargeType();
        agentRefNo = billItem.getAgentRefNo();
        item = billItem.getItem();
        qty = billItem.getQty();
        descreption = billItem.getDescreption();
        billTime = billItem.getBillTime();
        grossValue = billItem.getGrossValue();
        netValue = billItem.getNetValue();
        discount = billItem.getDiscount();
        chargeTypeDiscount = billItem.getChargeTypeDiscount();
        adjustedValue = billItem.getAdjustedValue();
        discountRate = billItem.getDiscountRate();
        staffFee = billItem.getStaffFee();
        hospitalFee = billItem.getHospitalFee();
        otherFee = billItem.getOtherFee();
        reagentFee = billItem.getReagentFee();
        Rate = billItem.getRate();
        marginRate = billItem.getMarginRate();
        netRate = billItem.getNetRate();
        searialNo = billItem.getSearialNo();
        tmpQty = billItem.tmpQty;
        referenceBill = billItem.getReferenceBill();
        marginValue = billItem.getMarginValue();
        priceMatrix = billItem.getPriceMatrix();
        agentRefNo = billItem.getAgentRefNo();
        vat = billItem.getVat();
        vatPlusNetValue = billItem.getVatPlusNetValue();
        vatPercentage = billItem.getVatPercentage();
        collectingCentreFee = billItem.getCollectingCentreFee();
        consideredForCosting = billItem.isConsideredForCosting();
        primaryStaff = billItem.getPrimaryStaff();
        overriddenRate = billItem.getOverriddenRate();
        sourcePackageItem = billItem.getSourcePackageItem();
        //  referanceBillItem=billItem.getReferanceBillItem();
        // Copy BillItemFinanceDetails if present (access field directly to avoid auto-creation)
        if (billItem.billItemFinanceDetails != null) {
            BillItemFinanceDetails clonedFinanceDetails = billItem.billItemFinanceDetails.clone();
            clonedFinanceDetails.setBillItem(this);
            this.setBillItemFinanceDetails(clonedFinanceDetails);
        }
    }

    public void copyWithPharmaceuticalAndFinancialData(BillItem billItem) {
        item = billItem.getItem();
        sessionDate = billItem.getSessionDate();
        patientEncounter = billItem.getPatientEncounter();
        patientInvestigation = billItem.getPatientInvestigation();
        inwardChargeType = billItem.getInwardChargeType();
        agentRefNo = billItem.getAgentRefNo();
        item = billItem.getItem();
        qty = billItem.getQty();
        descreption = billItem.getDescreption();
        billTime = billItem.getBillTime();
        grossValue = billItem.getGrossValue();
        netValue = billItem.getNetValue();
        discount = billItem.getDiscount();
        chargeTypeDiscount = billItem.getChargeTypeDiscount();
        adjustedValue = billItem.getAdjustedValue();
        discountRate = billItem.getDiscountRate();
        staffFee = billItem.getStaffFee();
        hospitalFee = billItem.getHospitalFee();
        otherFee = billItem.getOtherFee();
        reagentFee = billItem.getReagentFee();
        Rate = billItem.getRate();
        marginRate = billItem.getMarginRate();
        netRate = billItem.getNetRate();
        searialNo = billItem.getSearialNo();
        tmpQty = billItem.tmpQty;
        referenceBill = billItem.getReferenceBill();
        marginValue = billItem.getMarginValue();
        priceMatrix = billItem.getPriceMatrix();
        agentRefNo = billItem.getAgentRefNo();
        vat = billItem.getVat();
        vatPlusNetValue = billItem.getVatPlusNetValue();
        vatPercentage = billItem.getVatPercentage();
        collectingCentreFee = billItem.getCollectingCentreFee();
        consideredForCosting = billItem.isConsideredForCosting();
        primaryStaff = billItem.getPrimaryStaff();
        overriddenRate = billItem.getOverriddenRate();
        sourcePackageItem = billItem.getSourcePackageItem();

        // Access field directly to avoid auto-creation, then use getter for cloning
        if (billItem.billItemFinanceDetails != null) {
            BillItemFinanceDetails clonedFinanceDetails = billItem.billItemFinanceDetails.clone();
            clonedFinanceDetails.setBillItem(this);
            this.setBillItemFinanceDetails(clonedFinanceDetails);
        }

        PharmaceuticalBillItem clonedPharmaceuticalBillItem = new PharmaceuticalBillItem();
        clonedPharmaceuticalBillItem.copy(billItem.getPharmaceuticalBillItem());
        clonedPharmaceuticalBillItem.setBillItem(this);
        this.setPharmaceuticalBillItem(clonedPharmaceuticalBillItem);
    }

    public void copyWithoutFinancialData(BillItem billItem) {
        item = billItem.getItem();
        sessionDate = billItem.getSessionDate();
        patientEncounter = billItem.getPatientEncounter();
        patientInvestigation = billItem.getPatientInvestigation();
        inwardChargeType = billItem.getInwardChargeType();
        agentRefNo = billItem.getAgentRefNo();
        item = billItem.getItem();
        qty = billItem.getQty();
        descreption = billItem.getDescreption();
        billTime = billItem.getBillTime();
        searialNo = billItem.getSearialNo();
        tmpQty = billItem.tmpQty;
        referenceBill = billItem.getReferenceBill();
//        marginValue = billItem.getMarginValue();
        priceMatrix = billItem.getPriceMatrix();
        agentRefNo = billItem.getAgentRefNo();
        consideredForCosting = billItem.isConsideredForCosting();
        primaryStaff = billItem.getPrimaryStaff();
        sourcePackageItem = billItem.getSourcePackageItem();
    }

    public void resetValue() {
        qty = 1.0;
        grossValue = 0;
        netValue = 0;
        discount = 0;
        chargeTypeDiscount = 0;
        adjustedValue = 0;
        discountRate = 0.0;
        staffFee = 0.0;
        hospitalFee = 0.0;
        Rate = 0.0;
        marginRate = 0.0;
        netRate = 0.0;
        tmpQty = 0.0;
        marginValue = 0.0;
        vat = 0.0;
        vatPlusNetValue = 0.0;
        vatPercentage = 0.0;
    }

    public BillItem() {
    }

    public static List<BillItem> copyBillItems(List<BillItem> billItems) {
        List<BillItem> tmp = new ArrayList<>();
        for (BillItem b : billItems) {
            BillItem bi = new BillItem();
            bi.copy(b);
            tmp.add(bi);
        }
        return tmp;
    }

    public void invertValue(BillItem billItem) {
        if (billItem.getQty() != null) {
            qty = 0 - billItem.getQty();
        }
        // Rates should remain positive - they are unit prices, not values
        Rate = billItem.getRate();
        discount = 0 - billItem.getDiscount();
        chargeTypeDiscount = 0 - billItem.getChargeTypeDiscount();
        netRate = billItem.getNetRate();
        marginRate = billItem.getMarginRate();
        grossValue = 0 - billItem.getGrossValue();
        marginValue = 0 - billItem.getMarginValue();
        netValue = 0 - billItem.getNetValue();
        adjustedValue = 0 - billItem.getAdjustedValue();
        staffFee = 0 - billItem.getStaffFee();
        hospitalFee = 0 - billItem.getHospitalFee();
        vat = 0 - billItem.getVat();
        vatPlusNetValue = 0 - billItem.getVatPlusNetValue();
        // Percentage rate, not a value - stays positive like Rate/netRate/marginRate above
        vatPercentage = billItem.getVatPercentage();
        collectingCentreFee = 0 - billItem.getCollectingCentreFee();
        otherFee = 0 - billItem.getOtherFee();
        reagentFee = 0 - billItem.getReagentFee();
        feeValue = 0 - billItem.getFeeValue();
    }

    public void invertValue() {
        if (getQty() != null) {
            qty = 0 - getQty();
        }
        // Rates should remain positive - they are unit prices, not values
        // Rate = 0 - getRate(); // Do not invert rates
        discount = 0 - getDiscount();
        chargeTypeDiscount = 0 - getChargeTypeDiscount();
        // netRate = 0 - getNetRate(); // Do not invert rates
        grossValue = 0 - getGrossValue();
        marginValue = 0 - getMarginValue();
        netValue = 0 - getNetValue();
        adjustedValue = 0 - getAdjustedValue();
        staffFee = 0 - getStaffFee();
        hospitalFee = 0 - getHospitalFee();
        vat = 0 - getVat();
        vatPlusNetValue = 0 - getVatPlusNetValue();
        collectingCentreFee = 0 - getCollectingCentreFee();
        otherFee = 0 - getOtherFee();
        reagentFee = 0 - getReagentFee();
        feeValue = 0 - getFeeValue();
    }

    @Override
    public int hashCode() {
        int hash = 0;
        hash += (id != null ? id.hashCode() : 0);
        return hash;
    }

    @Override
    public boolean equals(Object object) {
        ////System.out.println("object = " + object);
        if (!(object instanceof BillItem)) {
            ////System.out.println("not a bill item = ");
            return false;
        }
        BillItem other = (BillItem) object;
        ////System.out.println("other = " + other);
        ////System.out.println("this id = " + this.id);
        ////System.out.println("other id = " + other.id);
        if ((this.id == null || this.id == 0) && (other.id == null || other.id == 0)) {
            if (this.searialNo == other.searialNo) {
                ////System.out.println("this = other");
                return true;
            } else {
                ////System.out.println("this not eq other");
                return false;
            }

        }
        ////System.out.println("not Null");
        if ((this.id == null && other.id != null) || (this.id != null && !this.id.equals(other.id))) {
            return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.BillItem[ id=" + id + " ]";
    }

    /** The pharmaceutical bill item if one exists; never creates one. */
    public PharmaceuticalBillItem getPharmaceuticalBillItemIfPresent() {
        return pharmaceuticalBillItem;
    }

    public PharmaceuticalBillItem getPharmaceuticalBillItem() {
        if (pharmaceuticalBillItem == null) {
            pharmaceuticalBillItem = new PharmaceuticalBillItem();
            pharmaceuticalBillItem.setBillItem(this);
        }
        return pharmaceuticalBillItem;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public double getRate() {
        return Rate;
    }

    public void setRate(double Rate) {
        this.Rate = Rate;
    }

    /**
     * Sets the rate to the unit gross value charged (grossValue / qty), so
     * the rate matches the fee used for the patient (local or foreign). If
     * the quantity is missing or zero, the quantity is taken as 1.
     */
    public void syncRateWithGrossValue() {
        double q = (qty == null || qty <= 0.0) ? 1.0 : qty;
        this.Rate = grossValue / q;
    }

    public double getDiscountRate() {
        return discountRate;
    }

    public void setDiscountRate(double discountRate) {
        this.discountRate = discountRate;
    }

    public double getNetRate() {
        return netRate;
    }

    public void setNetRate(double netRate) {
        this.netRate = netRate;
    }

    public double getGrossValue() {
        return grossValue;
    }

    public void setGrossValue(double grossValue) {
        this.grossValue = grossValue;
    }

    public double getDiscount() {
        return discount;
    }

    public void setDiscount(double discount) {
        this.discount = discount;
    }

    public double getChargeTypeDiscount() {
        return chargeTypeDiscount;
    }

    public void setChargeTypeDiscount(double chargeTypeDiscount) {
        this.chargeTypeDiscount = chargeTypeDiscount;
    }

    public double getNetValue() {
        return netValue;
    }

    public void setNetValue(double netValue) {
        this.netValue = netValue;
    }

    public Item getItem() {
        return item;
    }

    public void setItem(Item item) {
        this.item = item;
    }

    public Bill getBill() {
        return bill;
    }

    public void setBill(Bill bill) {
        this.bill = bill;
    }

    public boolean isRefunded() {
        return refunded;
    }

//    public boolean getRefunded() {
//        return refunded;
//    }
    public void setRefunded(boolean refunded) {
        this.refunded = refunded;
    }

    public WebUser getCreater() {
        return creater;
    }

    public void setCreater(WebUser creater) {
        this.creater = creater;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public boolean isRetired() {
        return retired;
    }

    @Override
    public void setRetired(boolean retired) {
        this.retired = retired;
    }

    @Override
    public WebUser getRetirer() {
        return retirer;
    }

    @Override
    public void setRetirer(WebUser retirer) {
        this.retirer = retirer;
    }

    @Override
    public Date getRetiredAt() {
        return retiredAt;
    }

    @Override
    public void setRetiredAt(Date retiredAt) {
        this.retiredAt = retiredAt;
    }

    @Override
    public String getRetireComments() {
        return retireComments;
    }

    @Override
    public void setRetireComments(String retireComments) {
        this.retireComments = retireComments;
    }

    public String getInsId() {
        return insId;
    }

    public void setInsId(String insId) {
        this.insId = insId;
    }

    public String getDeptId() {
        return deptId;
    }

    public void setDeptId(String deptId) {
        this.deptId = deptId;
    }

    public String getCatId() {
        return catId;
    }

    public void setCatId(String catId) {
        this.catId = catId;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getItemId() {
        return itemId;
    }

    public void setItemId(String itemId) {
        this.itemId = itemId;
    }

    public Date getFromTime() {
        return fromTime;
    }

    public void setFromTime(Date fromTime) {
        this.fromTime = fromTime;
    }

    public Date getToTime() {
        return toTime;
    }

    public void setToTime(Date toTime) {
        this.toTime = toTime;
    }

    public BillItem getReferanceBillItem() {
        return referanceBillItem;
    }

    public void setReferanceBillItem(BillItem referanceBillItem) {
        this.referanceBillItem = referanceBillItem;
    }

    public BillFee getPaidForBillFee() {
        return paidForBillFee;
    }

    public void setPaidForBillFee(BillFee paidForBillFee) {
        this.paidForBillFee = paidForBillFee;
    }

    public Date getSessionDate() {
        return sessionDate;
    }

    public void setSessionDate(Date sessionDate) {
        this.sessionDate = sessionDate;
    }

    public int getSearialNo() {
        return searialNo;
    }

    public Integer getSearialNoInteger() {
        return searialNo;
    }

    public void setSearialNo(int searialNo) {
        this.searialNo = searialNo;
    }

    /**
     * The booking session of this item. After a move on the old booking page, two sessions refer to
     * this item, and the database link can give the old one. The bill has the present session, so it
     * is used when it belongs to this item (#27095).
     */
    public BillSession getBillSession() {
        BillSession present = bill == null ? null : bill.getSingleBillSession();
        if (present != null && present != billSession && isItemOf(present)) {
            return present;
        }
        return billSession;
    }

    private boolean isItemOf(BillSession session) {
        BillItem item = session.getBillItem();
        return item != null && (item == this || (id != null && id.equals(item.getId())));
    }

    public void setBillSession(BillSession billSession) {
        this.billSession = billSession;
    }

    public Double getQty() {
        if (qty == null) {
            qty = 0.0;
        } else if (qty == 0.0) {
            qty = 0.0;
        }
        return qty;
    }

    @Transient
    public double getQtyAbsolute() {
        return Math.abs(getQty());
    }

    public void setQty(Double Qty) {
        this.qty = Qty;

    }

    public double getRemainingQty() {
        return remainingQty;
    }

    public void setRemainingQty(double remainingQty) {
        this.remainingQty = remainingQty;
    }

    public PatientEncounter getPatientEncounter() {
        return patientEncounter;
    }

    public void setPatientEncounter(PatientEncounter patientEncounter) {
        this.patientEncounter = patientEncounter;
    }

    public Bill getReferenceBill() {
        return referenceBill;
    }

    public void setReferenceBill(Bill referenceBill) {
        this.referenceBill = referenceBill;
    }

    public InwardChargeType getInwardChargeType() {
        return inwardChargeType;
    }

    public void setInwardChargeType(InwardChargeType inwardChargeType) {
        this.inwardChargeType = inwardChargeType;
    }

    public Double getOverriddenRate() {
        return overriddenRate;
    }

    public void setOverriddenRate(Double overriddenRate) {
        this.overriddenRate = overriddenRate;
    }

    public InpatientPackageItem getSourcePackageItem() {
        return sourcePackageItem;
    }

    public void setSourcePackageItem(InpatientPackageItem sourcePackageItem) {
        this.sourcePackageItem = sourcePackageItem;
    }

    public String getAgentRefNo() {
        return agentRefNo;
    }

    public void setAgentRefNo(String agentRefNo) {
        this.agentRefNo = agentRefNo;
    }

    public double getTotalGrnQty() {
        return totalGrnQty;
    }

    public void setTotalGrnQty(double totalGrnQty) {
        this.totalGrnQty = totalGrnQty;
    }

    public void setPharmaceuticalBillItem(PharmaceuticalBillItem pharmaceuticalBillItem) {
        this.pharmaceuticalBillItem = pharmaceuticalBillItem;
    }

//    public double getDblValue() {
//        return dblValue;
//    }
//
//    public void setDblValue(double dblValue) {
//        this.dblValue = dblValue;
//    }
    public List<Item> getTmpSuggession() {
        return tmpSuggession;
    }

    public void setTmpSuggession(List<Item> tmpSuggession) {
        this.tmpSuggession = tmpSuggession;
    }

    @Deprecated // Will be remnoved soon. Use other variables like qty, free qty
    public double getTmpQty() {
        if (getItem() instanceof Ampp || getItem() instanceof Vmpp) {
            return tmpQty / getItem().getDblValue();
        } else {
            return tmpQty;
        }
    }

    @Deprecated // Will be remnoved soon. Use other variables like qty, free qty
    public void setTmpQty(double tmpQty) {
        qty = tmpQty;
        if (getItem() instanceof Ampp || getItem() instanceof Vmpp) {
            this.tmpQty = tmpQty * getItem().getDblValue();
        } else {
            this.tmpQty = tmpQty;
        }

        if (getPharmaceuticalBillItem() != null) {
            getPharmaceuticalBillItem().setQty((double) this.tmpQty);
        }
    }

    public double getTmpFreeQty() {
        if (getItem() instanceof Ampp || getItem() instanceof Vmpp) {
            return tmpFreeQty / getItem().getDblValue();
        } else {
            return tmpFreeQty;
        }
    }

    public void setTmpFreeQty(double tmpFreeQty) {
        if (getItem() instanceof Ampp || getItem() instanceof Vmpp) {
            this.tmpFreeQty = tmpFreeQty * getItem().getDblValue();
        } else {
            this.tmpFreeQty = tmpFreeQty;
        }
        if (getPharmaceuticalBillItem() != null) {
            getPharmaceuticalBillItem().setFreeQty((double) this.tmpFreeQty);
        }
    }

    public UserStock getTransUserStock() {
        return transUserStock;
    }

    public void setTransUserStock(UserStock transUserStock) {
        this.transUserStock = transUserStock;
    }

//    public List<BillFee> getBillFees() {
//        System.out.println("getBillFees");
//        List<BillFee> tmp = new ArrayList<>();
//        System.out.println("billFees = " + billFees);
//        if (billFees == null) {
//            billFees= new ArrayList<>();
//            return billFees;
//        } else {
//            for (BillFee bf : billFees) {
//                if (!bf.isRetired()) {
//                    tmp.add(bf);
//                }
//            }
//        }
//        System.out.println("tmp = " + tmp);
//        return tmp;
//    }
    public void setBillFees(List<BillFee> billFees) {
        this.billFees = billFees;
    }

    public double getAdjustedValue() {
        return adjustedValue;
    }

    public void setAdjustedValue(double adjustedValue) {
        this.adjustedValue = adjustedValue;
    }

    public BillItem getTransBillItem() {
        return transBillItem;
    }

    public void setTransBillItem(BillItem transBillItem) {
        this.transBillItem = transBillItem;
    }

    public WebUser getEditor() {
        return editor;
    }

    public void setEditor(WebUser editor) {
        this.editor = editor;
    }

    public Date getEditedAt() {
        return editedAt;
    }

    public void setEditedAt(Date editedAt) {
        this.editedAt = editedAt;
    }

    public List<BillFee> getProFees() {
        return proFees;
    }

    public void setProFees(List<BillFee> proFees) {
        this.proFees = proFees;
    }

    /**
     * The part of this line's adjustedValue not covered by any doctor in
     * proFees — e.g. a service item typed ProfessionalCharge, whether or not
     * it carries a Staff fee, and whether or not that fee is attached to a
     * doctor. Used by final-bill print templates to show the part of the
     * Professional Charge total that is not listed against any doctor, so
     * the printed lines always add up (issue #23723).
     */
    public double getUnattributedProfessionalFeeValue() {
        double proFeesTotal = 0;
        if (proFees != null) {
            for (BillFee bf : proFees) {
                if (bf != null) {
                    proFeesTotal += bf.getFeeAdjusted();
                }
            }
        }
        double result = adjustedValue - proFeesTotal;
        return result < 0.005 ? 0 : result;
    }

    /**
     * True when this line lists at least one doctor free of charge (a zero
     * fee flagged {@code freeOfCharge}). Final-bill print templates use it to
     * print a ProfessionalCharge line whose total is 0 because every doctor
     * on it was free (issue #24085).
     */
    public boolean isHasFreeOfChargeProFee() {
        if (proFees == null) {
            return false;
        }
        for (BillFee bf : proFees) {
            if (bf != null && bf.isFreeOfCharge() && Math.abs(bf.getFeeAdjusted()) < 0.005) {
                return true;
            }
        }
        return false;
    }

    public String getDescreption() {
        return descreption;
    }

    public void setDescreption(String descreption) {
        this.descreption = descreption;
    }

    public Date getBillTime() {
        return billTime;
    }

    public void setBillTime(Date billTime) {
        this.billTime = billTime;
    }

    public Bill getExpenseBill() {
        return expenseBill;
    }

    public void setExpenseBill(Bill expenseBill) {
        this.expenseBill = expenseBill;
    }

    public double getMarginRate() {
        return marginRate;
    }

    public void setMarginRate(double marginRate) {
        this.marginRate = marginRate;
    }

    public BillItem getParentBillItem() {
        return parentBillItem;
    }

    public void setParentBillItem(BillItem parentBillItem) {
        this.parentBillItem = parentBillItem;
    }

    public List<BillItem> getChiledBillItems() {
        return chiledBillItems;
    }

    public void setChiledBillItems(List<BillItem> chiledBillItems) {
        this.chiledBillItems = chiledBillItems;
    }

    public double getTransCCFee() {
        return transCCFee;
    }

    public void setTransCCFee(double transCCFee) {
        this.transCCFee = transCCFee;
    }

    public double getTransWithOutCCFee() {
        return transWithOutCCFee;
    }

    public void setTransWithOutCCFee(double transWithOutCCFee) {
        this.transWithOutCCFee = transWithOutCCFee;
    }

    public boolean isTransRefund() {
        return transRefund;
    }

    public void setTransRefund(boolean transRefund) {
        this.transRefund = transRefund;
    }

    public boolean isAutoSubstituted() {
        return autoSubstituted;
    }

    public void setAutoSubstituted(boolean autoSubstituted) {
        this.autoSubstituted = autoSubstituted;
    }

    public String getRequestedItemName() {
        return requestedItemName;
    }

    public void setRequestedItemName(String requestedItemName) {
        this.requestedItemName = requestedItemName;
    }

    public double getVatPlusNetValue() {
        return vatPlusNetValue;
    }

    public void setVatPlusNetValue(double vatPlusNetValue) {
        this.vatPlusNetValue = vatPlusNetValue;
    }

    public Priority getPriority() {
        return priority;
    }

    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    public double getAbsoluteNetValue() {
        absoluteNetValue = Math.abs(netValue);
        return absoluteNetValue;
    }

    public Double getAbsoluteQty() {
        if (qty != null) {
            absoluteQty = Math.abs(qty);
        } else {
            absoluteQty = 0.0;
        }
        return absoluteQty;
    }

    public BillItemStatus getBillItemStatus() {
        return billItemStatus;
    }

    public void setBillItemStatus(BillItemStatus billItemStatus) {
        this.billItemStatus = billItemStatus;
    }

    public double getCollectingCentreFee() {
        return collectingCentreFee;
    }

    public void setCollectingCentreFee(double collectingCentreFee) {
        this.collectingCentreFee = collectingCentreFee;
    }

    public List<BillFee> getBillFees() {
        if (billFees == null) {
            billFees = new ArrayList<>();
        }
        return billFees;
    }

    public double getPreviousRecieveQtyInUnit() {
        return previousRecieveQtyInUnit;
    }

    public void setPreviousRecieveQtyInUnit(double previousRecieveQtyInUnit) {
        this.previousRecieveQtyInUnit = previousRecieveQtyInUnit;
    }

    public double getPreviousRecieveFreeQtyInUnit() {
        return previousRecieveFreeQtyInUnit;
    }

    public void setPreviousRecieveFreeQtyInUnit(double previousRecieveFreeQtyInUnit) {
        this.previousRecieveFreeQtyInUnit = previousRecieveFreeQtyInUnit;
    }

//    @Transient
//    private void calculateFeeTotals() {
//        totalHospitalFeeValueTransient = 0.0;
//        totalDoctorFeeValueTransient = 0.0;
//        totalProcedureFeeValueTransient = 0.0;
//        if (this.getBillFees() == null) {
//            return;
//        }
//        for (BillFee bf : this.getBillFees()) {
//            if (bf.getFee() == null) {
//                return;
//            }
//            if (bf.getFee().getFeeType() == null) {
//                return;
//            }
//            switch (bf.getFee().getFeeType()) {
//                case Staff:
//                    totalDoctorFeeValueTransient += bf.getFeeValue();
//                    break;
//                case OwnInstitution:
//                case Department:
//                case Service:
//                    totalHospitalFeeValueTransient += bf.getFeeValue();
//                default:
//                    throw new AssertionError();
//            }
//        }
//    }
//    public double getTotalHospitalFeeValueTransient() {
//        calculateFeeTotals();
//        return totalHospitalFeeValueTransient;
//    }
//
//    public double getTotalDoctorFeeValueTransient() {
//        calculateFeeTotals();
//        return totalDoctorFeeValueTransient;
//    }
//
//    public double getTotalProcedureFeeValueTransient() {
//        calculateFeeTotals();
//        return totalProcedureFeeValueTransient;
//    }
    public double getOtherFee() {
        return otherFee;
    }

    public void setOtherFee(double otherFee) {
        this.otherFee = otherFee;
    }

    public double getFeeValue() {
        return feeValue;
    }

    public void setFeeValue(double feeValue) {
        this.feeValue = feeValue;
    }

    public PatientInvestigation getPatientInvestigation() {
        return patientInvestigation;
    }

    public void setPatientInvestigation(PatientInvestigation patientInvestigation) {
        this.patientInvestigation = patientInvestigation;
    }

    public boolean isBillItemRefunded() {
        return billItemRefunded;
    }

    public void setBillItemRefunded(boolean billItemRefunded) {
        this.billItemRefunded = billItemRefunded;
    }

    public Department getRequestedFromDepartment() {
        return requestedFromDepartment;
    }

    public void setRequestedFromDepartment(Department requestedFromDepartment) {
        this.requestedFromDepartment = requestedFromDepartment;
    }

    public Department getRequestedToDepartment() {
        return requestedToDepartment;
    }

    public void setRequestedToDepartment(Department requestedToDepartment) {
        this.requestedToDepartment = requestedToDepartment;
    }

    public Department getPeformedDepartment() {
        return peformedDepartment;
    }

    public void setPeformedDepartment(Department peformedDepartment) {
        this.peformedDepartment = peformedDepartment;
    }

    public String getInstructions() {
        return instructions;
    }

    public void setInstructions(String instructions) {
        this.instructions = instructions;
    }

    public Prescription getPrescription() {
        if (prescription == null) {
            prescription = new Prescription();
        }
        return prescription;
    }

    /**
     * Returns true only when a Prescription has been explicitly associated with
     * this BillItem (i.e. it was persisted before or carries meaningful data).
     * Use this instead of {@code getPrescription() != null} to avoid the
     * auto-create side-effect of the getter.
     */
    public boolean hasPrescription() {
        return prescription != null && prescription.getId() != null;
    }

    /** The prescription as set, or null; unlike getPrescription() it never creates one. */
    public Prescription peekPrescription() {
        return prescription;
    }

    public void setPrescription(Prescription prescription) {
        this.prescription = prescription;
    }

    public double getReagentFee() {
        return reagentFee;
    }

    public void setReagentFee(double reagentFee) {
        this.reagentFee = reagentFee;
    }

    /** True when finance details exist, without creating them. */
    public boolean hasBillItemFinanceDetails() {
        return billItemFinanceDetails != null;
    }

    /**
     * TODO: MIGRATION NEEDED - Replace all callers with initializeBillItemFinanceDetails()
     * This getter currently auto-creates to maintain compatibility, but this causes
     * potential duplicate creation issues. Once all callers are migrated to use
     * the explicit initializeBillItemFinanceDetails() method, change this to:
     * return billItemFinanceDetails;
     */
    public BillItemFinanceDetails getBillItemFinanceDetails() {
        if (billItemFinanceDetails == null) {
            billItemFinanceDetails = new BillItemFinanceDetails();
            billItemFinanceDetails.setBillItem(this);
            billItemFinanceDetails.setCreatedAt(new Date());
        }
        return billItemFinanceDetails;
    }

    /**
     * Explicit method to initialize BillItemFinanceDetails.
     * Use this instead of relying on getter auto-creation to prevent duplicates.
     * PREFERRED: Use this method for new code and migrate existing callers here.
     */
    public void initializeBillItemFinanceDetails() {
        if (billItemFinanceDetails == null) {
            billItemFinanceDetails = new BillItemFinanceDetails();
            billItemFinanceDetails.setBillItem(this);
            billItemFinanceDetails.setCreatedAt(new Date());
        }
    }

    public void setBillItemFinanceDetails(BillItemFinanceDetails billItemFinanceDetails) {
        this.billItemFinanceDetails = billItemFinanceDetails;
        if (billItemFinanceDetails != null && billItemFinanceDetails.getBillItem() != this) {
            billItemFinanceDetails.setBillItem(this);
        }
    }

    public boolean isConsideredForCosting() {
        return consideredForCosting;
    }

    public void setConsideredForCosting(boolean consideredForCosting) {
        this.consideredForCosting = consideredForCosting;
    }

    public Staff getPrimaryStaff() {
        return primaryStaff;
    }

    public void setPrimaryStaff(Staff primaryStaff) {
        this.primaryStaff = primaryStaff;
    }

}
