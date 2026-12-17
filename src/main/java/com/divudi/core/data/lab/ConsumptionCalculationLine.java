package com.divudi.core.data.lab;

import java.io.Serializable;

/**
 * One step of an investigation's consumption calculation: a reagent, a usage type,
 * the run count, the quantity per run and the amount (count x quantity). Shown in
 * the calculation details popup of the Consumption Analysis report.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class ConsumptionCalculationLine implements Serializable {

    private static final long serialVersionUID = 1L;

    private String reagentName;
    private String usageLabel;
    private boolean systemCount;
    private long count;
    private Double quantityPerRun;
    private String unitName;
    private String note;
    private boolean firstOfType;
    private String countBreakdown;

    public ConsumptionCalculationLine() {
    }

    public ConsumptionCalculationLine(String reagentName, String usageLabel, boolean systemCount, long count,
            Double quantityPerRun, String unitName, String note) {
        this.reagentName = reagentName;
        this.usageLabel = usageLabel;
        this.systemCount = systemCount;
        this.count = count;
        this.quantityPerRun = quantityPerRun;
        this.unitName = unitName;
        this.note = note;
    }

    /**
     * Count x quantity per run, or 0 when no quantity is set.
     */
    public double getAmount() {
        return quantityPerRun == null ? 0.0 : quantityPerRun * count;
    }

    private String unitSuffix() {
        return unitName == null || unitName.trim().isEmpty() ? "" : " " + unitName.trim();
    }

    public String getQuantityPerRunDisplay() {
        return quantityPerRun == null ? "Not set" : UnitQuantityTotals.formatNumber(quantityPerRun) + unitSuffix();
    }

    /**
     * The calculation as text, for example "412 x 0.25 mL".
     */
    public String getFormulaDisplay() {
        if (quantityPerRun == null) {
            return "-";
        }
        String countText = countBreakdown == null
                ? UnitQuantityTotals.formatNumber((double) count)
                : "(" + countBreakdown + ")";
        return countText + " × " + getQuantityPerRunDisplay();
    }

    public String getAmountDisplay() {
        return UnitQuantityTotals.formatNumber(getAmount()) + (quantityPerRun == null ? "" : unitSuffix());
    }

    public String getReagentName() {
        return reagentName;
    }

    public String getUsageLabel() {
        return usageLabel;
    }

    public boolean isSystemCount() {
        return systemCount;
    }

    public long getCount() {
        return count;
    }

    public Double getQuantityPerRun() {
        return quantityPerRun;
    }

    public String getUnitName() {
        return unitName;
    }

    public String getNote() {
        return note;
    }

    /**
     * True for the first line of a test type, so the popup shows the type and its
     * count once per group.
     */
    public boolean isFirstOfType() {
        return firstOfType;
    }

    public void setFirstOfType(boolean firstOfType) {
        this.firstOfType = firstOfType;
    }

    /**
     * How the count is made up when it adds two counts, for example "412 + 6" for
     * Patient Test plus Repeat. Null when the count is a single number.
     */
    public String getCountBreakdown() {
        return countBreakdown;
    }

    public void setCountBreakdown(String countBreakdown) {
        this.countBreakdown = countBreakdown;
    }
}
