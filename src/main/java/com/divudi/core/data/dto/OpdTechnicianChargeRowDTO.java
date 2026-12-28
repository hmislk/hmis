package com.divudi.core.data.dto;

import com.divudi.core.data.Title;
import java.io.Serializable;
import java.util.Date;

/**
 * Flat, JPQL-projectable row for one technician staff fee ({@code BillFee}) on an
 * OPD bill, used by the OPD Technician Charge Report (issue #26817). The amount is
 * the net fee value (after discount, without VAT). It is stored negative on
 * cancellation and refund bills, so rows are summed as they are.
 */
public class OpdTechnicianChargeRowDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long staffId;
    private String staffName;
    private Title staffTitle;
    private Date billDate;
    private String billNo;
    private String type;
    private String departmentName;
    private String serviceName;
    private double feeValue;

    public OpdTechnicianChargeRowDTO() {
    }

    public OpdTechnicianChargeRowDTO(Long staffId, String staffName, Title staffTitle, Date billDate,
            String billNo, String type, String departmentName, String serviceName, Double feeValue) {
        this.staffId = staffId;
        this.staffName = staffName;
        this.staffTitle = staffTitle;
        this.billDate = billDate;
        this.billNo = billNo != null ? billNo : "";
        this.type = type != null ? type : "Fee";
        this.departmentName = departmentName != null ? departmentName : "";
        this.serviceName = serviceName != null ? serviceName : "";
        this.feeValue = feeValue != null ? feeValue : 0.0;
    }

    // Technician name prefixed with the title; "Unassigned" when no staff is selected on the fee.
    public String getTechnicianName() {
        if (staffId == null) {
            return "Unassigned";
        }
        if (staffName == null || staffName.trim().isEmpty()) {
            return "";
        }
        return staffTitle != null ? staffTitle.getLabel().trim() + " " + staffName.trim() : staffName.trim();
    }

    public Long getStaffId() {
        return staffId;
    }

    public void setStaffId(Long staffId) {
        this.staffId = staffId;
    }

    public String getStaffName() {
        return staffName;
    }

    public void setStaffName(String staffName) {
        this.staffName = staffName;
    }

    public Title getStaffTitle() {
        return staffTitle;
    }

    public void setStaffTitle(Title staffTitle) {
        this.staffTitle = staffTitle;
    }

    public Date getBillDate() {
        return billDate;
    }

    public void setBillDate(Date billDate) {
        this.billDate = billDate;
    }

    public String getBillNo() {
        return billNo;
    }

    public void setBillNo(String billNo) {
        this.billNo = billNo;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getDepartmentName() {
        return departmentName;
    }

    public void setDepartmentName(String departmentName) {
        this.departmentName = departmentName;
    }

    public String getServiceName() {
        return serviceName;
    }

    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }

    public double getFeeValue() {
        return feeValue;
    }

    public void setFeeValue(double feeValue) {
        this.feeValue = feeValue;
    }
}
