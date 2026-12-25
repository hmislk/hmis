package com.divudi.core.data.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Lightweight DTO holding the three rates needed for transfer request item
 * entry: purchase, retail, and cost. Populated from a single BillItem query,
 * replacing three separate entity-loading rate calls.
 */
public class ItemRatesDTO implements Serializable {

    private double purchaseRate;
    private double retailRate;
    private double costRate;

    public ItemRatesDTO() {
    }

    public ItemRatesDTO(double purchaseRate, double retailRate, double costRate) {
        this.purchaseRate = purchaseRate;
        this.retailRate = retailRate;
        this.costRate = costRate;
    }

    /**
     * Converts the rates of one GRN / Direct Purchase line to per-unit rates.
     * {@code lineGrossRate} and {@code retailSaleRate} are per entered quantity
     * (per pack on a pack line), so they are divided by the line's units per
     * pack. {@code totalCostRate} and {@code retailSaleRatePerUnit} are already
     * per unit. {@code retailSaleRatePerUnit} is used only when the line has no
     * retail sale rate.
     */
    public static ItemRatesDTO perUnit(BigDecimal lineGrossRate, BigDecimal retailSaleRate,
            BigDecimal retailSaleRatePerUnit, BigDecimal totalCostRate, BigDecimal unitsPerPack) {
        double units = unitsPerPack != null && unitsPerPack.signum() > 0 ? unitsPerPack.doubleValue() : 1.0;
        double purchase = lineGrossRate == null ? 0.0 : lineGrossRate.doubleValue() / units;
        double retail;
        if (retailSaleRate != null && retailSaleRate.signum() != 0) {
            retail = retailSaleRate.doubleValue() / units;
        } else {
            retail = retailSaleRatePerUnit == null ? 0.0 : retailSaleRatePerUnit.doubleValue();
        }
        double cost = totalCostRate == null ? 0.0 : totalCostRate.doubleValue();
        return new ItemRatesDTO(purchase, retail, cost);
    }

    public double getPurchaseRate() {
        return purchaseRate;
    }

    public void setPurchaseRate(double purchaseRate) {
        this.purchaseRate = purchaseRate;
    }

    public double getRetailRate() {
        return retailRate;
    }

    public void setRetailRate(double retailRate) {
        this.retailRate = retailRate;
    }

    public double getCostRate() {
        return costRate;
    }

    public void setCostRate(double costRate) {
        this.costRate = costRate;
    }
}
