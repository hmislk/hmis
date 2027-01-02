package com.divudi.core.data.lab;

import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Machine;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One department analyzer and analyzer line of the Consumption Analysis report.
 * The five task counts come from the Analyzer Events log of that department
 * analyzer, recorded for that analyzer, and are read-only; the consumption is the
 * reagent quantity of each usage type (set for that analyzer) times its count.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class AnalyzerConsumptionAnalysisRow implements Serializable {

    private static final long serialVersionUID = 1L;

    private Machine analyzer;
    private DepartmentMachine departmentAnalyzer;
    private Long startupCount;
    private Long maintenanceCount;
    private Long blankCount;
    private Long washCount;
    private Long shutdownCount;

    private final Map<AnalyzerConsumptionUsageType, List<ReagentQuantity>> quantities
            = new EnumMap<>(AnalyzerConsumptionUsageType.class);

    public AnalyzerConsumptionAnalysisRow() {
    }

    public AnalyzerConsumptionAnalysisRow(Machine analyzer) {
        this.analyzer = analyzer;
    }

    public AnalyzerConsumptionAnalysisRow(DepartmentMachine departmentAnalyzer) {
        this(departmentAnalyzer == null ? null : departmentAnalyzer.getMachine());
        this.departmentAnalyzer = departmentAnalyzer;
    }

    public void addQuantity(AnalyzerConsumptionUsageType type, ReagentQuantity quantity) {
        if (type == null || quantity == null) {
            return;
        }
        quantities.computeIfAbsent(type, k -> new ArrayList<>()).add(quantity);
    }

    public Long getCount(AnalyzerConsumptionUsageType type) {
        Long c;
        switch (type) {
            case STARTUP:
                c = startupCount;
                break;
            case MAINTENANCE:
                c = maintenanceCount;
                break;
            case BLANK:
                c = blankCount;
                break;
            case WASH:
                c = washCount;
                break;
            case SHUTDOWN:
                c = shutdownCount;
                break;
            default:
                c = null;
        }
        return c == null ? 0L : c;
    }

    private String hint(AnalyzerConsumptionUsageType type) {
        List<ReagentQuantity> list = quantities.get(type);
        if (list == null || list.isEmpty()) {
            return "Not set";
        }
        long count = getCount(type);
        StringBuilder sb = new StringBuilder();
        for (ReagentQuantity rq : list) {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            double q = rq.getQuantity() == null ? 0.0 : rq.getQuantity();
            ReagentQuantity total = new ReagentQuantity(rq.getReagentId(), rq.getReagentName(), rq.getUnitName(), q * count);
            sb.append(rq.getQuantityDisplay()).append(" each = ").append(total.getQuantityDisplay());
        }
        return sb.toString();
    }

    /**
     * Each reagent record with its quantity already multiplied by the count of its usage type.
     */
    public List<ReagentQuantity> getConsumedItems() {
        List<ReagentQuantity> out = new ArrayList<>();
        for (Map.Entry<AnalyzerConsumptionUsageType, List<ReagentQuantity>> e : quantities.entrySet()) {
            long count = getCount(e.getKey());
            for (ReagentQuantity rq : e.getValue()) {
                double q = rq.getQuantity() == null ? 0.0 : rq.getQuantity();
                out.add(new ReagentQuantity(rq.getReagentId(), rq.getReagentName(), rq.getUnitName(), q * count));
            }
        }
        return out;
    }

    public UnitQuantityTotals getTotalConsumption() {
        UnitQuantityTotals t = new UnitQuantityTotals();
        for (ReagentQuantity rq : getConsumedItems()) {
            t.add(rq.getUnitName(), rq.getQuantity());
        }
        return t;
    }

    public String getTotalConsumptionDisplay() {
        return getTotalConsumption().toDisplay();
    }

    public long getTotalTasks() {
        long sum = 0;
        for (AnalyzerConsumptionUsageType t : AnalyzerConsumptionUsageType.values()) {
            sum += getCount(t);
        }
        return sum;
    }

    public String getStartupHint() {
        return hint(AnalyzerConsumptionUsageType.STARTUP);
    }

    public String getMaintenanceHint() {
        return hint(AnalyzerConsumptionUsageType.MAINTENANCE);
    }

    public String getBlankHint() {
        return hint(AnalyzerConsumptionUsageType.BLANK);
    }

    public String getWashHint() {
        return hint(AnalyzerConsumptionUsageType.WASH);
    }

    public String getShutdownHint() {
        return hint(AnalyzerConsumptionUsageType.SHUTDOWN);
    }

    public Machine getAnalyzer() {
        return analyzer;
    }

    public void setAnalyzer(Machine analyzer) {
        this.analyzer = analyzer;
    }

    public DepartmentMachine getDepartmentAnalyzer() {
        return departmentAnalyzer;
    }

    public void setDepartmentAnalyzer(DepartmentMachine departmentAnalyzer) {
        this.departmentAnalyzer = departmentAnalyzer;
    }

    /**
     * The department analyzer name, or the analyzer name when the department
     * analyzer has no name. When the row is for an analyzer that is not the
     * current analyzer of the department analyzer (events recorded before it
     * moved), the analyzer name is added in brackets.
     */
    public String getAnalyzerName() {
        String analyzerName = analyzer == null ? "-" : analyzer.getName();
        if (departmentAnalyzer != null && departmentAnalyzer.getName() != null
                && !departmentAnalyzer.getName().trim().isEmpty()) {
            if (isPreviousAnalyzer()) {
                return departmentAnalyzer.getName() + " (" + analyzerName + ")";
            }
            return departmentAnalyzer.getName();
        }
        return analyzerName;
    }

    private boolean isPreviousAnalyzer() {
        Machine current = departmentAnalyzer == null ? null : departmentAnalyzer.getMachine();
        return analyzer != null && analyzer.getId() != null
                && (current == null || !analyzer.getId().equals(current.getId()));
    }

    public String getDepartmentName() {
        if (departmentAnalyzer == null || departmentAnalyzer.getDepartment() == null) {
            return "";
        }
        return departmentAnalyzer.getDepartment().getName();
    }

    /**
     * A key that is unique in the table: the department analyzer ID with the
     * analyzer ID (one department analyzer can have a row for each analyzer it
     * has events for), else the analyzer ID.
     */
    public String getRowKey() {
        if (departmentAnalyzer != null && departmentAnalyzer.getId() != null) {
            return "da" + departmentAnalyzer.getId() + (analyzer == null || analyzer.getId() == null ? "" : "m" + analyzer.getId());
        }
        return analyzer == null || analyzer.getId() == null ? "" : "m" + analyzer.getId();
    }

    public Long getStartupCount() {
        return startupCount;
    }

    public void setStartupCount(Long startupCount) {
        this.startupCount = startupCount;
    }

    public Long getMaintenanceCount() {
        return maintenanceCount;
    }

    public void setMaintenanceCount(Long maintenanceCount) {
        this.maintenanceCount = maintenanceCount;
    }

    public Long getBlankCount() {
        return blankCount;
    }

    public void setBlankCount(Long blankCount) {
        this.blankCount = blankCount;
    }

    public Long getWashCount() {
        return washCount;
    }

    public void setWashCount(Long washCount) {
        this.washCount = washCount;
    }

    public Long getShutdownCount() {
        return shutdownCount;
    }

    public void setShutdownCount(Long shutdownCount) {
        this.shutdownCount = shutdownCount;
    }
}
