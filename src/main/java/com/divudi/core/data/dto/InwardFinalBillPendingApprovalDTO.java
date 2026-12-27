package com.divudi.core.data.dto;

import com.divudi.core.data.PaymentMethod;
import java.io.Serializable;
import java.util.Date;
import java.util.concurrent.TimeUnit;

/**
 * One row of the Final Bills Pending Approval list (issue #26804): an inward
 * final bill version that is not retired, not cancelled and not approved.
 *
 * Loaded directly by a SELECT NEW JPQL constructor query in
 * InwardFinalBillPendingApprovalController#search - never build this from an
 * entity-to-DTO conversion loop.
 */
public class InwardFinalBillPendingApprovalDTO implements Serializable {

    private Long id;
    private String deptId;
    private String bhtNo;
    private String patientName;
    private Date dateOfAdmission;
    private Date dateOfDischarge;
    private Integer finalBillVersionSerial;
    private Date createdAt;
    private String createrName;
    private Double netTotal;
    private Double claimableTotal;
    private PaymentMethod paymentMethod;

    public InwardFinalBillPendingApprovalDTO() {
    }

    public InwardFinalBillPendingApprovalDTO(
            Long id,
            String deptId,
            String bhtNo,
            String patientName,
            Date dateOfAdmission,
            Date dateOfDischarge,
            Integer finalBillVersionSerial,
            Date createdAt,
            String createrName,
            Double netTotal,
            Double claimableTotal,
            PaymentMethod paymentMethod) {
        this.id = id;
        this.deptId = deptId;
        this.bhtNo = bhtNo;
        this.patientName = patientName;
        this.dateOfAdmission = dateOfAdmission;
        this.dateOfDischarge = dateOfDischarge;
        this.finalBillVersionSerial = finalBillVersionSerial;
        this.createdAt = createdAt;
        this.createrName = createrName;
        this.netTotal = netTotal;
        this.claimableTotal = claimableTotal;
        this.paymentMethod = paymentMethod;
    }

    /**
     * Whole days from the bill creation time to now. Null when the creation
     * time is not known.
     */
    public Long getDaysWaiting() {
        return daysBetween(createdAt, new Date());
    }

    static Long daysBetween(Date from, Date to) {
        if (from == null || to == null) {
            return null;
        }
        long diff = to.getTime() - from.getTime();
        if (diff < 0) {
            return 0L;
        }
        return TimeUnit.MILLISECONDS.toDays(diff);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getDeptId() {
        return deptId;
    }

    public void setDeptId(String deptId) {
        this.deptId = deptId;
    }

    public String getBhtNo() {
        return bhtNo;
    }

    public void setBhtNo(String bhtNo) {
        this.bhtNo = bhtNo;
    }

    public String getPatientName() {
        return patientName;
    }

    public void setPatientName(String patientName) {
        this.patientName = patientName;
    }

    public Date getDateOfAdmission() {
        return dateOfAdmission;
    }

    public void setDateOfAdmission(Date dateOfAdmission) {
        this.dateOfAdmission = dateOfAdmission;
    }

    public Date getDateOfDischarge() {
        return dateOfDischarge;
    }

    public void setDateOfDischarge(Date dateOfDischarge) {
        this.dateOfDischarge = dateOfDischarge;
    }

    public Integer getFinalBillVersionSerial() {
        return finalBillVersionSerial;
    }

    public void setFinalBillVersionSerial(Integer finalBillVersionSerial) {
        this.finalBillVersionSerial = finalBillVersionSerial;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    public String getCreaterName() {
        return createrName;
    }

    public void setCreaterName(String createrName) {
        this.createrName = createrName;
    }

    public Double getNetTotal() {
        return netTotal;
    }

    public void setNetTotal(Double netTotal) {
        this.netTotal = netTotal;
    }

    public Double getClaimableTotal() {
        return claimableTotal;
    }

    public void setClaimableTotal(Double claimableTotal) {
        this.claimableTotal = claimableTotal;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }
}
