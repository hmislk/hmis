package com.divudi.core.data.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * Flat row for the Good In Transit report, its print page and its exports,
 * loaded by a direct JPQL constructor query instead of BillItem entities.
 *
 * The display values depend on the document status, so one of the
 * show...Values methods must be called after the row is loaded.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class GoodInTransitDTO implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final double QTY_TOLERANCE = 0.001;
    private static final String PACK_ITEM_CLASS = "Ampp";

    private Long billItemId;
    private Long billId;
    private String billDeptId;
    private String staffName;
    private String itemName;
    private String itemCode;
    private String dosageFormName;
    private String itemClass;
    private Double billItemQty;
    private Double qty;
    private BigDecimal unitsPerPack;
    private Date dateOfExpire;
    private String fromDepartmentName;
    private String toDepartmentName;
    private Date billCreatedAt;
    private BigDecimal valueAtRetailRate;
    private BigDecimal valueAtPurchaseRate;
    private BigDecimal valueAtCostRate;
    private String comments;

    private boolean packDetailsShown;
    private Double displayQty;
    private Double displayRetailValue;
    private Double displayPurchaseValue;
    private Double displayCostValue;

    public GoodInTransitDTO() {
    }

    public GoodInTransitDTO(Long billItemId, Long billId, String billDeptId, String staffName,
            String itemName, String itemCode, String dosageFormName, String itemClass,
            Double billItemQty, Double qty, BigDecimal unitsPerPack, Date dateOfExpire,
            String fromDepartmentName, String toDepartmentName, Date billCreatedAt,
            BigDecimal valueAtRetailRate, BigDecimal valueAtPurchaseRate, BigDecimal valueAtCostRate,
            String comments) {
        this.billItemId = billItemId;
        this.billId = billId;
        this.billDeptId = billDeptId;
        this.staffName = staffName;
        this.itemName = itemName;
        this.itemCode = itemCode;
        this.dosageFormName = dosageFormName;
        this.itemClass = itemClass;
        this.billItemQty = billItemQty;
        this.qty = qty;
        this.unitsPerPack = unitsPerPack;
        this.dateOfExpire = dateOfExpire;
        this.fromDepartmentName = fromDepartmentName;
        this.toDepartmentName = toDepartmentName;
        this.billCreatedAt = billCreatedAt;
        this.valueAtRetailRate = valueAtRetailRate;
        this.valueAtPurchaseRate = valueAtPurchaseRate;
        this.valueAtCostRate = valueAtCostRate;
        this.comments = comments;
    }

    /**
     * Any / Cancelled by Issuing: the full issued quantity and values. Pack
     * items are shown in units with the pack details; missing values are 0.
     */
    public void showIssuedValues() {
        packDetailsShown = PACK_ITEM_CLASS.equals(itemClass);
        if (packDetailsShown) {
            // One unit per pack is the default of BillItemFinanceDetails
            if (unitsPerPack == null) {
                unitsPerPack = BigDecimal.ONE;
            }
            displayQty = getPackQty() * Math.abs(unitsPerPack.doubleValue());
        } else {
            displayQty = qty != null ? Math.abs(qty) : 0.0;
        }
        displayRetailValue = valueAtRetailRate != null ? absolute(valueAtRetailRate) : 0.0;
        displayPurchaseValue = valueAtPurchaseRate != null ? absolute(valueAtPurchaseRate) : 0.0;
        displayCostValue = valueAtCostRate != null ? absolute(valueAtCostRate) : 0.0;
    }

    /**
     * Accepted: the received quantity and values. Missing values stay blank.
     */
    public void showReceivedValues() {
        packDetailsShown = false;
        displayQty = qty != null ? Math.abs(qty) : null;
        displayRetailValue = absolute(valueAtRetailRate);
        displayPurchaseValue = absolute(valueAtPurchaseRate);
        displayCostValue = absolute(valueAtCostRate);
    }

    /**
     * Pending: the quantity still in transit and its share of the issued
     * values. Issued quantities are stored negative and received ones
     * positive, so both are compared as absolute values.
     *
     * @param receivedQty quantity already received against this issue item
     * @return false when nothing is left in transit
     */
    public boolean showRemainingValues(double receivedQty) {
        packDetailsShown = false;
        if (qty == null) {
            return false;
        }
        double issuedQty = Math.abs(qty);
        double remainingQty = issuedQty - Math.abs(receivedQty);
        if (remainingQty <= QTY_TOLERANCE) {
            return false;
        }
        double remainingShare = remainingQty / issuedQty;
        displayQty = remainingQty;
        displayRetailValue = share(valueAtRetailRate, remainingShare);
        displayPurchaseValue = share(valueAtPurchaseRate, remainingShare);
        displayCostValue = share(valueAtCostRate, remainingShare);
        return true;
    }

    private static Double absolute(BigDecimal value) {
        return value != null ? Math.abs(value.doubleValue()) : null;
    }

    private static Double share(BigDecimal value, double share) {
        return value != null ? Math.abs(value.doubleValue()) * share : null;
    }

    public double getPackQty() {
        return billItemQty != null ? Math.abs(billItemQty) : 0.0;
    }

    public Long getBillItemId() {
        return billItemId;
    }

    public Long getBillId() {
        return billId;
    }

    public String getBillDeptId() {
        return billDeptId;
    }

    public String getStaffName() {
        return staffName;
    }

    public String getItemName() {
        return itemName;
    }

    public String getItemCode() {
        return itemCode;
    }

    public String getDosageFormName() {
        return dosageFormName;
    }

    public String getItemClass() {
        return itemClass;
    }

    public Double getBillItemQty() {
        return billItemQty;
    }

    public Double getQty() {
        return qty;
    }

    public BigDecimal getUnitsPerPack() {
        return unitsPerPack;
    }

    public Date getDateOfExpire() {
        return dateOfExpire;
    }

    public String getFromDepartmentName() {
        return fromDepartmentName;
    }

    public String getToDepartmentName() {
        return toDepartmentName;
    }

    public Date getBillCreatedAt() {
        return billCreatedAt;
    }

    public BigDecimal getValueAtRetailRate() {
        return valueAtRetailRate;
    }

    public BigDecimal getValueAtPurchaseRate() {
        return valueAtPurchaseRate;
    }

    public BigDecimal getValueAtCostRate() {
        return valueAtCostRate;
    }

    public String getComments() {
        return comments;
    }

    public boolean isPackDetailsShown() {
        return packDetailsShown;
    }

    public Double getDisplayQty() {
        return displayQty;
    }

    public Double getDisplayRetailValue() {
        return displayRetailValue;
    }

    public Double getDisplayPurchaseValue() {
        return displayPurchaseValue;
    }

    public Double getDisplayCostValue() {
        return displayCostValue;
    }
}
