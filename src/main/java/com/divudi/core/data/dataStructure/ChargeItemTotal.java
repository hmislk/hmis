/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.data.dataStructure;

import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.inward.PatientRoom;
import java.util.ArrayList;
import java.util.List;

/**
 *
 * @author safrin
 */
public class ChargeItemTotal {

    /**
     * Set only on a display copy: called when a user value is typed into the copy,
     * so the owner can refuse the action instead of losing the value (#27115).
     */
    private transient Runnable onDisplayEdit;

    private InwardChargeType inwardChargeType;
    private double total = 0;
    private double discount = 0;
    private double chargeTypeDiscount = 0;
    private double netTotal = 0;
    private double adjustedTotal = 0.0;
    private double gross = 0;
    private double margin = 0;
    private double vat = 0;
    /**
     * Net amount of the items in this row that already carry their own VAT
     * (VAT above 0). Left out of the computed inward VAT base (issue #17491).
     */
    private double ownVatItemsAmount = 0;
    private String comments;
    private List<PatientRoom> patientRooms;
    List<BillFee> billFees;
    /**
     * The specific Outside Charge items (name + amount) whose value was
     * folded into this charge type's total (issue #22989). Populated only
     * for charge types that received an Outside Charge contribution; empty
     * otherwise. Display-only — the amounts here are already included in
     * {@link #total}; they are broken out separately so a caller can list
     * the items in place of the shared category total instead of double
     * counting. Does not itself affect total/discount/validation.
     */
    private List<AdditionalChargeItem> additionalChargeItems;

    /**
     * A detached copy for display (#27115): changes to this row later do not
     * change the copy. The lists are new lists; their elements are shared.
     */
    public void setOnDisplayEdit(Runnable onDisplayEdit) {
        this.onDisplayEdit = onDisplayEdit;
    }

    private void editedOnDisplayCopy() {
        Runnable callback = onDisplayEdit;
        if (callback != null) {
            callback.run();
        }
    }

    public ChargeItemTotal copyForDisplay() {
        ChargeItemTotal copy = new ChargeItemTotal();
        copy.inwardChargeType = inwardChargeType;
        copy.total = total;
        copy.discount = discount;
        copy.chargeTypeDiscount = chargeTypeDiscount;
        copy.netTotal = netTotal;
        copy.adjustedTotal = adjustedTotal;
        copy.gross = gross;
        copy.margin = margin;
        copy.vat = vat;
        copy.ownVatItemsAmount = ownVatItemsAmount;
        copy.comments = comments;
        copy.patientRooms = patientRooms == null ? null : new ArrayList<>(patientRooms);
        copy.billFees = billFees == null ? null : new ArrayList<>(billFees);
        copy.additionalChargeItems = additionalChargeItems == null ? null : new ArrayList<>(additionalChargeItems);
        return copy;
    }

    public List<AdditionalChargeItem> getAdditionalChargeItems() {
        if (additionalChargeItems == null) {
            additionalChargeItems = new ArrayList<>();
        }
        return additionalChargeItems;
    }

    public void setAdditionalChargeItems(List<AdditionalChargeItem> additionalChargeItems) {
        this.additionalChargeItems = additionalChargeItems;
    }

    /**
     * One Outside Charge item's name and the amount it contributed to its
     * charge type's total. See {@link #additionalChargeItems}.
     */
    public static class AdditionalChargeItem {

        private final String name;
        private final double amount;

        public AdditionalChargeItem(String name, double amount) {
            this.name = name;
            this.amount = amount;
        }

        public String getName() {
            return name;
        }

        public double getAmount() {
            return amount;
        }
    }

    public double getOwnVatItemsAmount() {
        return ownVatItemsAmount;
    }

    public void setOwnVatItemsAmount(double ownVatItemsAmount) {
        this.ownVatItemsAmount = ownVatItemsAmount;
    }

    public List<BillFee> getBillFees() {
        return billFees;
    }

    public void setBillFees(List<BillFee> billFees) {
        this.billFees = billFees;
    }

    public InwardChargeType getInwardChargeType() {
        return inwardChargeType;
    }

    public void setInwardChargeType(InwardChargeType inwardChargeType) {
        this.inwardChargeType = inwardChargeType;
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
        editedOnDisplayCopy();
    }

    public double getTotal() {
        return total;
    }

    public void setTotal(double total) {
        this.total = total;
    }

    public double getNetTotal() {
        netTotal = total - discount - chargeTypeDiscount;
        return netTotal;
    }



    public double getAdjustedTotal() {
        return adjustedTotal;
    }

    public void setAdjustedTotal(double adjustedTotal) {
        this.adjustedTotal = adjustedTotal;
        editedOnDisplayCopy();
    }

    public double getGross() {
        return gross;
    }

    public void setGross(double gross) {
        this.gross = gross;
    }

    public double getMargin() {
        return margin;
    }

    public void setMargin(double margin) {
        this.margin = margin;
    }

    public double getVat() {
        return vat;
    }

    public void setVat(double vat) {
        this.vat = vat;
    }

    public String getComments() {
        return comments;
    }

    public void setComments(String comments) {
        this.comments = comments;
        editedOnDisplayCopy();
    }

    public List<PatientRoom> getPatientRooms() {
        if (patientRooms == null) {
            patientRooms = new ArrayList<>();
        }
        return patientRooms;
    }

    public void setPatientRooms(List<PatientRoom> patientRooms) {
        this.patientRooms = patientRooms;
    }

}
