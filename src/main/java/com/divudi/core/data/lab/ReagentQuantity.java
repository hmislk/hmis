package com.divudi.core.data.lab;

import java.io.Serializable;

/**
 * A reagent quantity with its unit, as one consumption record sets it.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class ReagentQuantity implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long reagentId;
    private String reagentName;
    private String unitName;
    private Double quantity;

    public ReagentQuantity() {
    }

    public ReagentQuantity(Long reagentId, String reagentName, String unitName, Double quantity) {
        this.reagentId = reagentId;
        this.reagentName = reagentName;
        this.unitName = unitName;
        this.quantity = quantity;
    }

    public Long getReagentId() {
        return reagentId;
    }

    public void setReagentId(Long reagentId) {
        this.reagentId = reagentId;
    }

    public String getReagentName() {
        return reagentName;
    }

    public void setReagentName(String reagentName) {
        this.reagentName = reagentName;
    }

    public String getUnitName() {
        return unitName;
    }

    public void setUnitName(String unitName) {
        this.unitName = unitName;
    }

    public Double getQuantity() {
        return quantity;
    }

    public void setQuantity(Double quantity) {
        this.quantity = quantity;
    }

    public String getQuantityDisplay() {
        String u = unitName == null || unitName.trim().isEmpty() ? "" : " " + unitName.trim();
        return UnitQuantityTotals.formatNumber(quantity) + u;
    }
}
