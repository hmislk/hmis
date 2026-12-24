package com.divudi.core.data.lab;

import java.io.Serializable;

/**
 * The part of a reagent rule that the usage calculation needs. The owner is the
 * analyzer of an analyzer rule, or the investigation of an investigation rule.
 */
public class ReagentRuleValue implements Serializable {

    private static final long serialVersionUID = 1L;

    private final Long ownerId;
    private final String testCode;
    private final InvestigationConsumptionUsageType usageType;
    private final Long reagentId;
    private final String reagentName;
    private final double quantity;
    private final Long unitId;
    private final String unitName;

    /**
     * An investigation rule.
     */
    public ReagentRuleValue(Long investigationId, InvestigationConsumptionUsageType usageType,
            Long reagentId, String reagentName, Double quantity, Long unitId, String unitName) {
        this(investigationId, null, usageType, reagentId, reagentName, quantity, unitId, unitName);
    }

    /**
     * An analyzer rule. The test code is null for a rule for each run.
     */
    public ReagentRuleValue(Long ownerId, String testCode, InvestigationConsumptionUsageType usageType,
            Long reagentId, String reagentName, Double quantity, Long unitId, String unitName) {
        this.ownerId = ownerId;
        this.testCode = testCode;
        this.usageType = usageType;
        this.reagentId = reagentId;
        this.reagentName = reagentName;
        this.quantity = quantity == null ? 0.0 : quantity;
        this.unitId = unitId;
        this.unitName = unitName;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public String getTestCode() {
        return testCode;
    }

    public InvestigationConsumptionUsageType getUsageType() {
        return usageType;
    }

    public Long getReagentId() {
        return reagentId;
    }

    public String getReagentName() {
        return reagentName;
    }

    public double getQuantity() {
        return quantity;
    }

    public Long getUnitId() {
        return unitId;
    }

    public String getUnitName() {
        return unitName;
    }
}
