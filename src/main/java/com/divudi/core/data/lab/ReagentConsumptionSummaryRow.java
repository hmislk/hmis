package com.divudi.core.data.lab;

import java.io.Serializable;

/**
 * One row of the reagent summary: a reagent in one unit, with the analyzer and
 * investigation consumption and their total.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class ReagentConsumptionSummaryRow implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long reagentId;
    private String reagentName;
    private String unitName;
    private double analyzerQuantity;
    private double investigationQuantity;

    public ReagentConsumptionSummaryRow() {
    }

    public ReagentConsumptionSummaryRow(Long reagentId, String reagentName, String unitName) {
        this.reagentId = reagentId;
        this.reagentName = reagentName;
        this.unitName = unitName;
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

    public double getAnalyzerQuantity() {
        return analyzerQuantity;
    }

    public void setAnalyzerQuantity(double analyzerQuantity) {
        this.analyzerQuantity = analyzerQuantity;
    }

    public double getInvestigationQuantity() {
        return investigationQuantity;
    }

    public void setInvestigationQuantity(double investigationQuantity) {
        this.investigationQuantity = investigationQuantity;
    }

    public double getTotalQuantity() {
        return analyzerQuantity + investigationQuantity;
    }

    public String getAnalyzerQuantityDisplay() {
        return UnitQuantityTotals.formatNumber(analyzerQuantity);
    }

    public String getInvestigationQuantityDisplay() {
        return UnitQuantityTotals.formatNumber(investigationQuantity);
    }

    public String getTotalQuantityDisplay() {
        return UnitQuantityTotals.formatNumber(getTotalQuantity());
    }
}
