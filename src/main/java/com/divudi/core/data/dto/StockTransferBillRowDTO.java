package com.divudi.core.data.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * Flat row for the Stock Transfer report (Bill view, its print page and its
 * exports), loaded by a direct JPQL constructor query instead of Bill entities.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class StockTransferBillRowDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long billId;
    private String billDeptId;
    private Date billCreatedAt;
    private Long refBillId;
    private String refBillDeptId;
    private Date refBillCreatedAt;
    private Long toDepartmentId;
    private String toDepartmentName;
    private BigDecimal totalCostValue;
    private BigDecimal totalPurchaseValue;
    private BigDecimal totalRetailSaleValue;
    private Double netTotal;

    public StockTransferBillRowDTO() {
    }

    public StockTransferBillRowDTO(Long billId, String billDeptId, Date billCreatedAt,
            Long refBillId, String refBillDeptId, Date refBillCreatedAt,
            Long toDepartmentId, String toDepartmentName,
            BigDecimal totalCostValue, BigDecimal totalPurchaseValue, BigDecimal totalRetailSaleValue,
            Double netTotal) {
        this.billId = billId;
        this.billDeptId = billDeptId;
        this.billCreatedAt = billCreatedAt;
        this.refBillId = refBillId;
        this.refBillDeptId = refBillDeptId;
        this.refBillCreatedAt = refBillCreatedAt;
        this.toDepartmentId = toDepartmentId;
        this.toDepartmentName = toDepartmentName;
        this.totalCostValue = totalCostValue;
        this.totalPurchaseValue = totalPurchaseValue;
        this.totalRetailSaleValue = totalRetailSaleValue;
        this.netTotal = netTotal != null ? netTotal : 0.0;
    }

    /**
     * Cost value with the sign of the net total.
     */
    public BigDecimal getTransactionValue() {
        if (totalCostValue == null || netTotal == null) {
            return totalCostValue;
        }
        boolean oppositeSigns = (netTotal < 0 && totalCostValue.signum() > 0)
                || (netTotal > 0 && totalCostValue.signum() < 0);
        return oppositeSigns ? totalCostValue.negate() : totalCostValue;
    }

    public Long getBillId() {
        return billId;
    }

    public String getBillDeptId() {
        return billDeptId;
    }

    public Date getBillCreatedAt() {
        return billCreatedAt;
    }

    public Long getRefBillId() {
        return refBillId;
    }

    public String getRefBillDeptId() {
        return refBillDeptId;
    }

    public Date getRefBillCreatedAt() {
        return refBillCreatedAt;
    }

    public Long getToDepartmentId() {
        return toDepartmentId;
    }

    public String getToDepartmentName() {
        return toDepartmentName;
    }

    public BigDecimal getTotalCostValue() {
        return totalCostValue;
    }

    public BigDecimal getTotalPurchaseValue() {
        return totalPurchaseValue;
    }

    public BigDecimal getTotalRetailSaleValue() {
        return totalRetailSaleValue;
    }

    public Double getNetTotal() {
        return netTotal;
    }
}
