package com.divudi.core.data.lab;

import com.divudi.core.entity.lab.AnalyzerEvent;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Machine;
import java.io.Serializable;
import java.util.EnumMap;
import java.util.Map;

/**
 * One analyzer line: the count of each event type, and (on the mark page) the
 * run status and the last event.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class AnalyzerEventCountRow implements Serializable {

    private static final long serialVersionUID = 1L;

    private Machine analyzer;
    private DepartmentMachine departmentAnalyzer;
    private AnalyzerStatus status = AnalyzerStatus.UNKNOWN;
    private AnalyzerEvent lastEvent;
    private final Map<AnalyzerConsumptionUsageType, Long> counts = new EnumMap<>(AnalyzerConsumptionUsageType.class);

    public AnalyzerEventCountRow() {
    }

    public AnalyzerEventCountRow(Machine analyzer) {
        this.analyzer = analyzer;
    }

    /**
     * A row of one department analyzer (mark page). The analyzer is its machine.
     */
    public AnalyzerEventCountRow(DepartmentMachine departmentAnalyzer) {
        this(departmentAnalyzer == null ? null : departmentAnalyzer.getMachine());
        this.departmentAnalyzer = departmentAnalyzer;
    }

    public void setCount(AnalyzerConsumptionUsageType type, long count) {
        if (type != null) {
            counts.put(type, count);
        }
    }

    public long getCount(AnalyzerConsumptionUsageType type) {
        if (type == null) {
            return 0L;
        }
        Long c = counts.get(type);
        return c == null ? 0L : c;
    }

    public long getStartupCount() {
        return getCount(AnalyzerConsumptionUsageType.STARTUP);
    }

    public long getMaintenanceCount() {
        return getCount(AnalyzerConsumptionUsageType.MAINTENANCE);
    }

    public long getBlankCount() {
        return getCount(AnalyzerConsumptionUsageType.BLANK);
    }

    public long getWashCount() {
        return getCount(AnalyzerConsumptionUsageType.WASH);
    }

    public long getShutdownCount() {
        return getCount(AnalyzerConsumptionUsageType.SHUTDOWN);
    }

    public long getTotal() {
        long sum = 0;
        for (Long c : counts.values()) {
            sum += c == null ? 0L : c;
        }
        return sum;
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
     * The department analyzer name, else the analyzer name.
     */
    public String getAnalyzerName() {
        if (departmentAnalyzer != null && departmentAnalyzer.getName() != null
                && !departmentAnalyzer.getName().trim().isEmpty()) {
            return departmentAnalyzer.getName();
        }
        return analyzer == null ? "-" : analyzer.getName();
    }

    /**
     * The department analyzer code, else the analyzer code.
     */
    public String getAnalyzerCode() {
        if (departmentAnalyzer != null && departmentAnalyzer.getCode() != null
                && !departmentAnalyzer.getCode().trim().isEmpty()) {
            return departmentAnalyzer.getCode();
        }
        return analyzer == null ? "" : analyzer.getCode();
    }

    /**
     * The equipment status set in Lab Administration, Department Analyzers
     * (Operational, Maintenance or Out of Service), or "Status not set".
     */
    public String getEquipmentStatus() {
        if (departmentAnalyzer == null || departmentAnalyzer.getStatus() == null
                || departmentAnalyzer.getStatus().trim().isEmpty()) {
            return "Status not set";
        }
        return departmentAnalyzer.getStatus().trim();
    }

    /**
     * A CSS suffix for the equipment status: op, maint, oos or none.
     */
    public String getEquipmentStatusCss() {
        String st = departmentAnalyzer == null ? null : departmentAnalyzer.getStatus();
        if (st == null) {
            return "none";
        }
        switch (st.trim().toLowerCase()) {
            case "operational":
                return "op";
            case "maintenance":
                return "maint";
            case "out of service":
                return "oos";
            default:
                return "none";
        }
    }

    /**
     * True when the equipment status is Maintenance or Out of Service: Startup is blocked.
     */
    public boolean isStartBlocked() {
        String css = getEquipmentStatusCss();
        return "maint".equals(css) || "oos".equals(css);
    }

    public AnalyzerStatus getStatus() {
        return status;
    }

    public void setStatus(AnalyzerStatus status) {
        this.status = status == null ? AnalyzerStatus.UNKNOWN : status;
    }

    public AnalyzerEvent getLastEvent() {
        return lastEvent;
    }

    public void setLastEvent(AnalyzerEvent lastEvent) {
        this.lastEvent = lastEvent;
    }
}
