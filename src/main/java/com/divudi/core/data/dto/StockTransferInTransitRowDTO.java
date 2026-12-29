package com.divudi.core.data.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Issued item used to calculate the Good In Transit Amount of the Stock
 * Transfer report (Summary view).
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class StockTransferInTransitRowDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long billItemId;
    private String departmentName;
    private Double issuedQty;
    private BigDecimal lineNetRate;

    public StockTransferInTransitRowDTO() {
    }

    public StockTransferInTransitRowDTO(Long billItemId, String departmentName, Double issuedQty, BigDecimal lineNetRate) {
        this.billItemId = billItemId;
        this.departmentName = departmentName;
        this.issuedQty = issuedQty;
        this.lineNetRate = lineNetRate;
    }

    public Long getBillItemId() {
        return billItemId;
    }

    public String getDepartmentName() {
        return departmentName;
    }

    public Double getIssuedQty() {
        return issuedQty;
    }

    public BigDecimal getLineNetRate() {
        return lineNetRate;
    }
}
