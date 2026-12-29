package com.divudi.core.data.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Bill totals of the Stock Transfer report (Summary view), grouped by billing,
 * issuing and receiving department.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class StockTransferSummaryRowDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String departmentName;
    private String fromDepartmentName;
    private String toDepartmentName;
    private BigDecimal purchaseValue;
    private BigDecimal costValue;
    private BigDecimal retailValue;

    public StockTransferSummaryRowDTO() {
    }

    public StockTransferSummaryRowDTO(String departmentName, String fromDepartmentName, String toDepartmentName,
            BigDecimal purchaseValue, BigDecimal costValue, BigDecimal retailValue) {
        this.departmentName = departmentName;
        this.fromDepartmentName = fromDepartmentName;
        this.toDepartmentName = toDepartmentName;
        this.purchaseValue = purchaseValue;
        this.costValue = costValue;
        this.retailValue = retailValue;
    }

    public String getDepartmentName() {
        return departmentName;
    }

    public String getFromDepartmentName() {
        return fromDepartmentName;
    }

    public String getToDepartmentName() {
        return toDepartmentName;
    }

    public BigDecimal getPurchaseValue() {
        return purchaseValue;
    }

    public BigDecimal getCostValue() {
        return costValue;
    }

    public BigDecimal getRetailValue() {
        return retailValue;
    }
}
