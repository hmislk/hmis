package com.divudi.core.data.lab;

import com.divudi.core.entity.lab.AnalyzerEvent;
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
    private AnalyzerStatus status = AnalyzerStatus.UNKNOWN;
    private AnalyzerEvent lastEvent;
    private final Map<AnalyzerConsumptionUsageType, Long> counts = new EnumMap<>(AnalyzerConsumptionUsageType.class);

    public AnalyzerEventCountRow() {
    }

    public AnalyzerEventCountRow(Machine analyzer) {
        this.analyzer = analyzer;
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

    public String getAnalyzerName() {
        return analyzer == null ? "-" : analyzer.getName();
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
