package com.divudi.core.data.lab;

import com.divudi.core.entity.lab.Machine;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One analyzer line of the Consumption Analysis report. The five task counts come
 * from the Analyzer Events log and the user can change them; the consumption is the reagent quantity of each usage type
 * times its count.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class AnalyzerConsumptionAnalysisRow implements Serializable {

    private static final long serialVersionUID = 1L;

    private Machine analyzer;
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

    public String getAnalyzerName() {
        return analyzer == null ? "-" : analyzer.getName();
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
