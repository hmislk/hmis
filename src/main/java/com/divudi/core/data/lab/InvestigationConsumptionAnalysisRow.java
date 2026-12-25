package com.divudi.core.data.lab;

import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.Machine;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One investigation line of the Consumption Analysis report. The Patient Test count
 * comes from the system; QC, repeat, dilution, calibration and blank are entered by
 * the user. Each test type uses only the reagents set for that type: QC count x QC
 * reagents, and so on. Repeat runs are patient tests run again, so the Patient Test
 * reagents use (Patient Test count + Repeat count). A type with no reagent set uses
 * no reagent.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class InvestigationConsumptionAnalysisRow implements Serializable {

    private static final long serialVersionUID = 1L;

    private Investigation investigation;
    private Machine analyzer;
    private Long patientTestCount;
    private Long qcCount;
    private Long repeatCount;
    private Long dilutionCount;
    private Long calibrationCount;
    private Long blankCount;

    /**
     * Reagent id and unit ("id|unit") to (usage type to quantity set for that type).
     * Two setups for the same reagent, type and unit add together.
     */
    private final Map<String, Map<InvestigationConsumptionUsageType, ReagentQuantity>> reagentQuantities
            = new LinkedHashMap<>();

    public InvestigationConsumptionAnalysisRow() {
    }

    public InvestigationConsumptionAnalysisRow(Investigation investigation, Machine analyzer) {
        this.investigation = investigation;
        this.analyzer = analyzer;
    }

    public void addQuantity(InvestigationConsumptionUsageType type, ReagentQuantity quantity) {
        if (type == null || quantity == null || quantity.getReagentId() == null) {
            return;
        }
        String unit = quantity.getUnitName() == null ? "" : quantity.getUnitName().trim();
        String key = quantity.getReagentId() + "|" + unit;
        Map<InvestigationConsumptionUsageType, ReagentQuantity> byType = reagentQuantities
                .computeIfAbsent(key, k -> new EnumMap<>(InvestigationConsumptionUsageType.class));
        ReagentQuantity existing = byType.get(type);
        if (existing == null) {
            byType.put(type, new ReagentQuantity(quantity.getReagentId(), quantity.getReagentName(),
                    quantity.getUnitName(), quantity.getQuantity()));
        } else if (quantity.getQuantity() != null) {
            existing.setQuantity(existing.getQuantity() == null ? quantity.getQuantity()
                    : existing.getQuantity() + quantity.getQuantity());
        }
    }

    public Long getCount(InvestigationConsumptionUsageType type) {
        Long c;
        switch (type) {
            case PATIENT_TEST:
                c = patientTestCount;
                break;
            case QC:
                c = qcCount;
                break;
            case REPEAT:
                c = repeatCount;
                break;
            case DILUTION:
                c = dilutionCount;
                break;
            case CALIBRATION:
                c = calibrationCount;
                break;
            case BLANK:
                c = blankCount;
                break;
            default:
                c = null;
        }
        return c == null ? 0L : c;
    }

    /**
     * The run count a usage type's reagents are used for. Patient Test reagents are
     * used for patient tests and their repeats, so PATIENT_TEST counts both.
     */
    public long getReagentRunCount(InvestigationConsumptionUsageType type) {
        if (type == InvestigationConsumptionUsageType.PATIENT_TEST) {
            return getCount(InvestigationConsumptionUsageType.PATIENT_TEST)
                    + getCount(InvestigationConsumptionUsageType.REPEAT);
        }
        return getCount(type);
    }

    /**
     * Each reagent set for a usage type, with its quantity times the run count of
     * that type (Patient Test reagents: Patient Test + Repeat). A type with no
     * reagent set adds nothing.
     */
    public List<ReagentQuantity> getConsumedItems() {
        List<ReagentQuantity> out = new ArrayList<>();
        for (InvestigationConsumptionUsageType type : InvestigationConsumptionUsageType.values()) {
            for (Map<InvestigationConsumptionUsageType, ReagentQuantity> byType : reagentQuantities.values()) {
                ReagentQuantity rq = byType.get(type);
                if (rq == null || rq.getQuantity() == null) {
                    continue;
                }
                out.add(new ReagentQuantity(rq.getReagentId(), rq.getReagentName(), rq.getUnitName(),
                        rq.getQuantity() * getReagentRunCount(type)));
            }
        }
        return out;
    }

    public UnitQuantityTotals getConsumption() {
        UnitQuantityTotals t = new UnitQuantityTotals();
        for (ReagentQuantity rq : getConsumedItems()) {
            t.add(rq.getUnitName(), rq.getQuantity());
        }
        return t;
    }

    public String getConsumptionDisplay() {
        return getConsumption().toDisplay();
    }

    /**
     * The calculation for the details popup, grouped by test type: each reagent set
     * for the type with count x quantity. Types with no reagent set are left out.
     */
    public List<ConsumptionCalculationLine> getCalculationLines() {
        List<ConsumptionCalculationLine> out = new ArrayList<>();
        for (InvestigationConsumptionUsageType type : InvestigationConsumptionUsageType.values()) {
            boolean system = type == InvestigationConsumptionUsageType.PATIENT_TEST;
            int groupStart = out.size();
            for (Map<InvestigationConsumptionUsageType, ReagentQuantity> byType : reagentQuantities.values()) {
                ReagentQuantity rq = byType.get(type);
                if (rq == null || rq.getQuantity() == null) {
                    continue;
                }
                ConsumptionCalculationLine line = new ConsumptionCalculationLine(rq.getReagentName(),
                        system ? "Patient Test + Repeat" : type.getLabel(), system,
                        getReagentRunCount(type), rq.getQuantity(), rq.getUnitName(), "");
                if (system && getCount(InvestigationConsumptionUsageType.REPEAT) > 0) {
                    line.setCountBreakdown(UnitQuantityTotals.formatNumber((double) getCount(type)) + " + "
                            + UnitQuantityTotals.formatNumber((double) getCount(InvestigationConsumptionUsageType.REPEAT)));
                }
                out.add(line);
            }
            if (out.size() > groupStart) {
                out.get(groupStart).setFirstOfType(true);
            }
        }
        return out;
    }

    /**
     * Total amount per reagent and unit, for the calculation details popup.
     */
    public List<ReagentQuantity> getReagentTotals() {
        Map<String, ReagentQuantity> map = new LinkedHashMap<>();
        for (ReagentQuantity rq : getConsumedItems()) {
            String key = rq.getReagentId() + "|" + (rq.getUnitName() == null ? "" : rq.getUnitName());
            ReagentQuantity sum = map.get(key);
            if (sum == null) {
                map.put(key, new ReagentQuantity(rq.getReagentId(), rq.getReagentName(), rq.getUnitName(), rq.getQuantity()));
            } else {
                sum.setQuantity(sum.getQuantity() + rq.getQuantity());
            }
        }
        return new ArrayList<>(map.values());
    }

    /**
     * True when at least one reagent is set for the type. The popup shows only these types.
     */
    private boolean isUsed(InvestigationConsumptionUsageType type) {
        for (Map<InvestigationConsumptionUsageType, ReagentQuantity> byType : reagentQuantities.values()) {
            ReagentQuantity rq = byType.get(type);
            if (rq != null && rq.getQuantity() != null) {
                return true;
            }
        }
        return false;
    }

    public boolean isPatientTestUsed() {
        return isUsed(InvestigationConsumptionUsageType.PATIENT_TEST);
    }

    public boolean isQcUsed() {
        return isUsed(InvestigationConsumptionUsageType.QC);
    }

    public boolean isRepeatUsed() {
        return isUsed(InvestigationConsumptionUsageType.REPEAT);
    }

    public boolean isDilutionUsed() {
        return isUsed(InvestigationConsumptionUsageType.DILUTION);
    }

    public boolean isCalibrationUsed() {
        return isUsed(InvestigationConsumptionUsageType.CALIBRATION);
    }

    public boolean isBlankUsed() {
        return isUsed(InvestigationConsumptionUsageType.BLANK);
    }

    public long getNonPatientTests() {
        return getTotalTests() - getCount(InvestigationConsumptionUsageType.PATIENT_TEST);
    }

    public String getOverheadFormulaDisplay() {
        return "(" + UnitQuantityTotals.formatNumber((double) getTotalTests()) + " − "
                + UnitQuantityTotals.formatNumber((double) getCount(InvestigationConsumptionUsageType.PATIENT_TEST))
                + ") ÷ " + UnitQuantityTotals.formatNumber((double) getTotalTests()) + " × 100 = "
                + String.format(java.util.Locale.ENGLISH, "%.2f", getOverheadPercent()) + "%";
    }

    public String getItemDepartmentName() {
        return investigation == null || investigation.getDepartment() == null ? "-" : investigation.getDepartment().getName();
    }

    /**
     * Patient Test quantity per test, for example "0.25 mL"; several reagents join with " + ".
     */
    public String getPerTestDisplay() {
        StringBuilder sb = new StringBuilder();
        for (Map<InvestigationConsumptionUsageType, ReagentQuantity> byType : reagentQuantities.values()) {
            ReagentQuantity rq = byType.get(InvestigationConsumptionUsageType.PATIENT_TEST);
            if (rq == null || rq.getQuantity() == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(" + ");
            }
            sb.append(rq.getQuantityDisplay());
        }
        return sb.length() == 0 ? "Not set" : sb.toString();
    }

    public long getTotalTests() {
        long sum = 0;
        for (InvestigationConsumptionUsageType t : InvestigationConsumptionUsageType.values()) {
            sum += getCount(t);
        }
        return sum;
    }

    public double getOverheadPercent() {
        long total = getTotalTests();
        if (total == 0) {
            return 0.0;
        }
        return (total - getCount(InvestigationConsumptionUsageType.PATIENT_TEST)) * 100.0 / total;
    }

    public String getOverheadDisplay() {
        return "+" + String.format(java.util.Locale.ENGLISH, "%.2f", getOverheadPercent()) + "% overhead";
    }

    public Investigation getInvestigation() {
        return investigation;
    }

    public void setInvestigation(Investigation investigation) {
        this.investigation = investigation;
    }

    public String getInvestigationName() {
        return investigation == null ? "" : investigation.getName();
    }

    public Machine getAnalyzer() {
        return analyzer;
    }

    public void setAnalyzer(Machine analyzer) {
        this.analyzer = analyzer;
    }

    public String getAnalyzerName() {
        return analyzer == null ? "-" : analyzer.getName();
    }

    public Long getPatientTestCount() {
        return patientTestCount;
    }

    public void setPatientTestCount(Long patientTestCount) {
        this.patientTestCount = patientTestCount;
    }

    public Long getQcCount() {
        return qcCount;
    }

    public void setQcCount(Long qcCount) {
        this.qcCount = qcCount;
    }

    public Long getRepeatCount() {
        return repeatCount;
    }

    public void setRepeatCount(Long repeatCount) {
        this.repeatCount = repeatCount;
    }

    public Long getDilutionCount() {
        return dilutionCount;
    }

    public void setDilutionCount(Long dilutionCount) {
        this.dilutionCount = dilutionCount;
    }

    public Long getCalibrationCount() {
        return calibrationCount;
    }

    public void setCalibrationCount(Long calibrationCount) {
        this.calibrationCount = calibrationCount;
    }

    public Long getBlankCount() {
        return blankCount;
    }

    public void setBlankCount(Long blankCount) {
        this.blankCount = blankCount;
    }
}
