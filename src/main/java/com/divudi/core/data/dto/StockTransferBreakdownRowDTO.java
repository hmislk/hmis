package com.divudi.core.data.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Transferred item of the Stock Transfer report (Breakdown Summary view).
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class StockTransferBreakdownRowDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String fromDepartmentName;
    private String toDepartmentName;
    private Double qty;
    private BigDecimal purchaseValue;
    private BigDecimal costValue;
    private BigDecimal retailValue;

    public StockTransferBreakdownRowDTO() {
    }

    public StockTransferBreakdownRowDTO(String fromDepartmentName, String toDepartmentName, Double qty,
            BigDecimal purchaseValue, BigDecimal costValue, BigDecimal retailValue) {
        this.fromDepartmentName = fromDepartmentName;
        this.toDepartmentName = toDepartmentName;
        this.qty = qty;
        this.purchaseValue = purchaseValue;
        this.costValue = costValue;
        this.retailValue = retailValue;
    }

    public String getFromDepartmentName() {
        return fromDepartmentName;
    }

    public String getToDepartmentName() {
        return toDepartmentName;
    }

    public Double getQty() {
        return qty;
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
