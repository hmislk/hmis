/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.data.dataStructure;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientDeposit;
import com.divudi.core.entity.Staff;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 *
 * @author safrin
 */
public class ComponentDetail {

    /**
     * Returns the last row that has a payment method, or null when there is
     * none. Rows added by "Add Payment" have no method until the user picks one.
     */
    public static ComponentDetail lastWithPaymentMethod(List<ComponentDetail> rows) {
        if (rows == null) {
            return null;
        }
        for (int i = rows.size() - 1; i >= 0; i--) {
            ComponentDetail row = rows.get(i);
            if (row != null && row.getPaymentMethod() != null) {
                return row;
            }
        }
        return null;
    }

    /**
     * The amount typed in the field of this row's payment method.
     * <p>
     * Returns 0 when the row has no method or no payment data. Returns 0 for
     * methods that have no amount field in {@link PaymentMethodData}, and for
     * methods that are not parts of a payment (MultiplePaymentMethods, OnCall,
     * None, OnlineBookingAgent). IOU and YouOweMe read the IOU field.
     */
    public double amountForPaymentMethod() {
        if (paymentMethod == null || paymentMethodData == null) {
            return 0;
        }
        PaymentMethodData d = paymentMethodData;
        switch (paymentMethod) {
            case Cash:
                return d.getCash().getTotalValue();
            case Card:
                return d.getCreditCard().getTotalValue();
            case Cheque:
                return d.getCheque().getTotalValue();
            case Slip:
                return d.getSlip().getTotalValue();
            case ewallet:
                return d.getEwallet().getTotalValue();
            case PatientDeposit:
                return d.getPatient_deposit().getTotalValue();
            case Credit:
                return d.getCredit().getTotalValue();
            case Staff:
                return d.getStaffCredit().getTotalValue();
            case Staff_Welfare:
                return d.getStaffWelfare().getTotalValue();
            case OnlineSettlement:
                return d.getOnlineSettlement().getTotalValue();
            case IOU:
            case YouOweMe:
                return d.getIou().getTotalValue();
            default:
                return 0;
        }
    }

    /**
     * The row that "receive the remaining amount" must fill, or null when no
     * row may be filled. It is the last row that has a payment method. When
     * that row is not the last row of the list, it is filled only if its own
     * amount is 0, so an amount the user already typed is never overwritten.
     * When it is the last row of the list, it is always filled.
     */
    public static ComponentDetail autoFillTarget(List<ComponentDetail> rows) {
        ComponentDetail target = lastWithPaymentMethod(rows);
        if (target == null) {
            return null;
        }
        boolean isLastRow = rows.get(rows.size() - 1) == target;
        if (!isLastRow && target.amountForPaymentMethod() != 0) {
            return null;
        }
        return target;
    }

    private String no;
    private String comment;
    private Institution institution;
    private Date date;
    private Patient patient;
    private double totalValue;
    private PaymentMethod paymentMethod;
    private List<ComponentDetail> multiplePaymentMethodComponentDetails;
    private PaymentMethodData paymentMethodData;
    private int creditDuration;
    private Staff toStaff;
    private String referralNo;
    private String referenceNo;
    private PatientDeposit patientDepost;

    public List<ComponentDetail> getMultiplePaymentMethodComponentDetails() {
        if (multiplePaymentMethodComponentDetails == null) {
            multiplePaymentMethodComponentDetails = new ArrayList<>();
        }
//        if (multiplePaymentMethodComponentDetails.isEmpty()) {
//            multiplePaymentMethodComponentDetails.add(new ComponentDetail());
//        }
        return multiplePaymentMethodComponentDetails;
    }

    public void addAnotherPaymentDetail() {
        ComponentDetail cd = new ComponentDetail();
        cd.setPaymentMethodData(new PaymentMethodData());
        getMultiplePaymentMethodComponentDetails().add(cd);
    }

    public void removePaymentDetail(ComponentDetail cd) {
        getMultiplePaymentMethodComponentDetails().remove(cd);
    }

    public void setMultiplePaymentMethodComponentDetails(List<ComponentDetail> multiplePaymentMethodComponentDetails) {
        this.multiplePaymentMethodComponentDetails = multiplePaymentMethodComponentDetails;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    /**
     * Returns the number, falling back to referenceNo if no is null or blank.
     * This getter is side-effect-free and computes the fallback on-the-fly.
     */
    public String getNo() {
        return (no == null || no.isBlank()) ? referenceNo : no;
    }

    public void setNo(String no) {
        this.no = no;
    }

    public Date getDate() {
        return date;
    }

    public void setDate(Date date) {
        this.date = date;
    }

    public String getComment() {
        if (comment == null) {
            comment = "";
        }
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public Patient getPatient() {
        return patient;
    }

    public void setPatient(Patient patient) {
        this.patient = patient;
    }

    public double getTotalValue() {
        return totalValue;
    }

    public void setTotalValue(double totalValue) {
        this.totalValue = totalValue;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public PaymentMethodData getPaymentMethodData() {
        if (paymentMethodData == null) {
            paymentMethodData = new PaymentMethodData();
        }
        return paymentMethodData;
    }

    public void setPaymentMethodData(PaymentMethodData paymentMethodData) {
        this.paymentMethodData = paymentMethodData;
    }

    public int getCreditDuration() {
        return creditDuration;
    }

    public void setCreditDuration(int creditDuration) {
        this.creditDuration = creditDuration;
    }

    public Staff getToStaff() {
        return toStaff;
    }

    public void setToStaff(Staff toStaff) {
        this.toStaff = toStaff;
    }

    public String getReferralNo() {
        return referralNo;
    }

    public void setReferralNo(String referralNo) {
        this.referralNo = referralNo;
    }

    /**
     * Returns the reference number, falling back to no if referenceNo is null or blank.
     * This getter is side-effect-free and computes the fallback on-the-fly.
     */
    public String getReferenceNo() {
        return (referenceNo == null || referenceNo.isBlank()) ? no : referenceNo;
    }

    public void setReferenceNo(String referenceNo) {
        this.referenceNo = referenceNo;
    }

    public PatientDeposit getPatientDepost() {
        return patientDepost;
    }

    public void setPatientDepost(PatientDeposit patientDepost) {
        this.patientDepost = patientDepost;
    }

}
