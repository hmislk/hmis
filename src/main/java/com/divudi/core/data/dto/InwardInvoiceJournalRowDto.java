package com.divudi.core.data.dto;

import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.inward.AdmissionType;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Date;
import java.util.EnumMap;
import java.util.Map;

/**
 * DTO for the Inpatient Invoice Journal report (Issue #19321).
 * One instance per PatientEncounter / BHT.
 *
 * Charge totals are keyed by InwardChargeType — one column per type.
 * Credit and deposit settlement details are included for the reconciliation
 * section (CA–CI in the reference spreadsheet).
 *
 * totalFinalPayment / totalDeposit / creditCompanyDue were added by issue
 * #23518 to distinguish the "Make a Payment" total (BillTypeAtomic.INWARD_PAYMENT)
 * from the genuine deposit total (BillTypeAtomic.INWARD_DEPOSIT) and the
 * outstanding amount still owed by a credit company against its commitment bill.
 */
public class InwardInvoiceJournalRowDto implements Serializable {

    // -------------------------------------------------------------------------
    // Patient / admission identity
    // -------------------------------------------------------------------------
    private Long   encounterDatabaseId;
    private String bhtNo;
    private String patientName;
    private Date   dateOfAdmission;
    private Date   dateOfDischarge;
    private String finalBillNo;
    private AdmissionType admissionType;

    // -------------------------------------------------------------------------
    // Charge totals — one entry per InwardChargeType
    // -------------------------------------------------------------------------
    private final Map<InwardChargeType, Double> chargesByType =
            new EnumMap<>(InwardChargeType.class);

    // -------------------------------------------------------------------------
    // Discount / service charge totals (per encounter, across all fees)
    // -------------------------------------------------------------------------
    private double totalDiscount;
    private double totalServiceCharge;

    // -------------------------------------------------------------------------
    // Discounts entered only on the Final Bill page, stored only on the final
    // bill and not on any service, issue or fee bill (issue #24937)
    // -------------------------------------------------------------------------
    private double chargeTypeDiscount;
    private double billLevelDiscount;
    private double adjustment;

    // -------------------------------------------------------------------------
    // Deposit / settlement summary
    // -------------------------------------------------------------------------
    /** "Make a Payment" total (BillTypeAtomic.INWARD_PAYMENT) — despite the old name, not a deposit. */
    private double totalFinalPayment;
    /** Genuine deposit total (BillTypeAtomic.INWARD_DEPOSIT). */
    private double totalDeposit;
    /** Outstanding amount still owed by credit company/companies against their commitment bill(s). */
    private double creditCompanyDue;
    private double creditSettlementTotal;
    private String creditCompanyName;
    /** Money returned by refund bills, positive. Already deducted in the payment totals (issue #27364). */
    private double refundTotal;
    /** Net of the Post Final Bill payments, their cancellations and refunds (issue #27364). */
    private double postFinalPayment;

    // -------------------------------------------------------------------------
    // Computed helpers
    // -------------------------------------------------------------------------

    public double getChargeForType(InwardChargeType type) {
        return chargesByType.getOrDefault(type, 0.0);
    }

    public void addCharge(InwardChargeType type, double amount) {
        if (type == null) {
            return;
        }
        chargesByType.merge(type, amount, Double::sum);
    }

    public double getGrossTotal() {
        return chargesByType.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    public double getGrandTotal() {
        return getGrossTotal() - totalDiscount + totalServiceCharge - chargeTypeDiscount - billLevelDiscount + adjustment;
    }

    /**
     * What the Net Total still lacks after the payment columns. Negative means
     * a refund is due. Refund is not subtracted: the payment totals already
     * have it deducted.
     */
    public double getPatientBalance() {
        return balanceOf(getGrandTotal(), totalFinalPayment, totalDeposit, creditSettlementTotal,
                creditCompanyDue, postFinalPayment);
    }

    /**
     * Net total less each part, with every figure first rounded as the page
     * prints it, so that the printed figures add up to zero.
     */
    public static double balanceOf(double netTotal, double... parts) {
        BigDecimal balance = asPrinted(netTotal);
        for (double part : parts) {
            balance = balance.subtract(asPrinted(part));
        }
        return balance.doubleValue();
    }

    /** The value to two decimals, rounded as f:convertNumber rounds it; never "-0.00". */
    public static double roundAsPrinted(double value) {
        return asPrinted(value).doubleValue();
    }

    private static BigDecimal asPrinted(double value) {
        return new BigDecimal(value).setScale(2, RoundingMode.HALF_EVEN);
    }

    // -------------------------------------------------------------------------
    // Getters / setters
    // -------------------------------------------------------------------------

    public Long getEncounterDatabaseId() { return encounterDatabaseId; }
    public void setEncounterDatabaseId(Long encounterDatabaseId) { this.encounterDatabaseId = encounterDatabaseId; }

    public String getBhtNo() { return bhtNo; }
    public void setBhtNo(String bhtNo) { this.bhtNo = bhtNo; }

    public String getPatientName() { return patientName; }
    public void setPatientName(String patientName) { this.patientName = patientName; }

    public Date getDateOfAdmission() { return dateOfAdmission; }
    public void setDateOfAdmission(Date dateOfAdmission) { this.dateOfAdmission = dateOfAdmission; }

    public Date getDateOfDischarge() { return dateOfDischarge; }
    public void setDateOfDischarge(Date dateOfDischarge) { this.dateOfDischarge = dateOfDischarge; }

    public String getFinalBillNo() { return finalBillNo != null ? finalBillNo : ""; }
    public void setFinalBillNo(String finalBillNo) { this.finalBillNo = finalBillNo; }

    public AdmissionType getAdmissionType() { return admissionType; }
    public void setAdmissionType(AdmissionType admissionType) { this.admissionType = admissionType; }

    public Map<InwardChargeType, Double> getChargesByType() { return chargesByType; }

    public double getTotalDiscount() { return totalDiscount; }
    public void setTotalDiscount(double totalDiscount) { this.totalDiscount = totalDiscount; }

    public double getTotalServiceCharge() { return totalServiceCharge; }
    public void setTotalServiceCharge(double totalServiceCharge) { this.totalServiceCharge = totalServiceCharge; }

    public double getChargeTypeDiscount() { return chargeTypeDiscount; }
    public void setChargeTypeDiscount(double chargeTypeDiscount) { this.chargeTypeDiscount = chargeTypeDiscount; }

    public double getBillLevelDiscount() { return billLevelDiscount; }
    public void setBillLevelDiscount(double billLevelDiscount) { this.billLevelDiscount = billLevelDiscount; }

    public double getAdjustment() { return adjustment; }
    public void setAdjustment(double adjustment) { this.adjustment = adjustment; }

    public double getTotalFinalPayment() { return totalFinalPayment; }
    public void setTotalFinalPayment(double totalFinalPayment) { this.totalFinalPayment = totalFinalPayment; }

    public double getTotalDeposit() { return totalDeposit; }
    public void setTotalDeposit(double totalDeposit) { this.totalDeposit = totalDeposit; }

    public double getCreditCompanyDue() { return creditCompanyDue; }
    public void setCreditCompanyDue(double creditCompanyDue) { this.creditCompanyDue = creditCompanyDue; }

    public double getCreditSettlementTotal() { return creditSettlementTotal; }
    public void setCreditSettlementTotal(double creditSettlementTotal) { this.creditSettlementTotal = creditSettlementTotal; }

    public double getRefundTotal() { return refundTotal; }
    public void setRefundTotal(double refundTotal) { this.refundTotal = refundTotal; }

    public double getPostFinalPayment() { return postFinalPayment; }
    public void setPostFinalPayment(double postFinalPayment) { this.postFinalPayment = postFinalPayment; }

    public String getCreditCompanyName() { return creditCompanyName != null ? creditCompanyName : ""; }
    public void setCreditCompanyName(String creditCompanyName) { this.creditCompanyName = creditCompanyName; }
}
