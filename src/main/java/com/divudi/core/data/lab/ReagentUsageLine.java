package com.divudi.core.data.lab;

import java.io.Serializable;

/**
 * The quantity of one reagent that one run used, from one rule.
 */
public class ReagentUsageLine implements Serializable {

    private static final long serialVersionUID = 1L;

    private final ReagentRuleLevel level;
    private final Long machineId;
    private final Long investigationId;
    private final String testCode;
    private final InvestigationConsumptionUsageType usageType;
    private final InvestigationConsumptionUsageType ruleUsageType;
    private final Long reagentId;
    private final String reagentName;
    private final Long unitId;
    private final String unitName;
    private final double ruleQuantity;
    private final long count;

    public ReagentUsageLine(ReagentRuleLevel level, Long machineId, Long investigationId, String testCode,
            InvestigationConsumptionUsageType usageType, InvestigationConsumptionUsageType ruleUsageType,
            Long reagentId, String reagentName,
            Long unitId, String unitName, double ruleQuantity, long count) {
        this.level = level;
        this.machineId = machineId;
        this.investigationId = investigationId;
        this.testCode = testCode;
        this.usageType = usageType;
        this.ruleUsageType = ruleUsageType;
        this.reagentId = reagentId;
        this.reagentName = reagentName;
        this.unitId = unitId;
        this.unitName = unitName;
        this.ruleQuantity = ruleQuantity;
        this.count = count;
    }

    public ReagentRuleLevel getLevel() {
        return level;
    }

    /**
     * The analyzer of the run, or null for a manual method.
     */
    public Long getMachineId() {
        return machineId;
    }

    /**
     * Set only for the INVESTIGATION level.
     */
    public Long getInvestigationId() {
        return investigationId;
    }

    /**
     * The test code of the rule, in capital letters. Set only for the ANALYZER_TEST level.
     */
    public String getTestCode() {
        return testCode;
    }

    /**
     * The usage type that the run or the result is counted under.
     */
    public InvestigationConsumptionUsageType getUsageType() {
        return usageType;
    }

    /**
     * The usage type of the rule. It differs from the usage type only for a
     * repeat: PATIENT_TEST is the patient test quantity that the repeat uses
     * again, and REPEAT is the extra quantity of the repeat.
     */
    public InvestigationConsumptionUsageType getRuleUsageType() {
        return ruleUsageType;
    }

    public Long getReagentId() {
        return reagentId;
    }

    public String getReagentName() {
        return reagentName;
    }

    public Long getUnitId() {
        return unitId;
    }

    public String getUnitName() {
        return unitName;
    }

    /**
     * The quantity of the rule, for a count of one.
     */
    public double getRuleQuantity() {
        return ruleQuantity;
    }

    public long getCount() {
        return count;
    }

    /**
     * The quantity used: rule quantity multiplied by the count.
     */
    public double getQuantity() {
        return ruleQuantity * count;
    }
}
