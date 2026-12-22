package com.divudi.bean.lab;

import com.divudi.bean.common.SessionController;
import com.divudi.core.data.lab.AnalyzerConsumptionUsageType;
import com.divudi.core.data.lab.AnalyzerEventCountRow;
import com.divudi.core.data.lab.AnalyzerStatus;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.lab.AnalyzerEvent;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.facade.MachineFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.lab.AnalyzerEventException;
import com.divudi.service.lab.AnalyzerEventService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.PrimeFaces;

/**
 * Lab staff mark analyzer events (startup, maintenance, blank, wash,
 * shutdown) and see the Analyzer Event Report.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Named
@SessionScoped
public class AnalyzerEventController implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private AnalyzerEventService analyzerEventService;
    @EJB
    private MachineFacade machineFacade;
    @Inject
    private SessionController sessionController;

    // Mark page
    private List<AnalyzerEventCountRow> analyzerCards = new ArrayList<>();
    private List<AnalyzerEvent> todayEvents = new ArrayList<>();
    private String analyzerSearch;

    // Mark dialog. The dialog posts the analyzer ID and type it was opened for,
    // so a dialog that another tab opened later cannot change this one.
    private Long pendingAnalyzerId;
    private AnalyzerConsumptionUsageType pendingType;
    private Date pendingEventAt;
    private String pendingComments;
    private String pendingWarning;

    // Delete dialog
    private Long retireEventId;
    private String retireReason;

    // Analyzer audit log
    private Long logAnalyzerId;
    private String logAnalyzerName;
    private Date logFromDate;
    private Date logToDate;
    private List<AnalyzerEvent> logEvents = new ArrayList<>();

    // Report
    private Date fromDate;
    private Date toDate;
    private Department reportDepartment;
    private Machine reportAnalyzer;
    private AnalyzerConsumptionUsageType reportType;
    private boolean showDeleted;
    private List<AnalyzerEventCountRow> reportRows = new ArrayList<>();
    private List<AnalyzerEvent> reportEvents = new ArrayList<>();

    public AnalyzerEventController() {
    }

    // <editor-fold defaultstate="collapsed" desc="Navigation">
    public String navigateToAnalyzerEvents() {
        analyzerSearch = null;
        clearPending();
        retireEventId = null;
        retireReason = null;
        refreshMarkPage();
        return "/lab/analyzer_events?faces-redirect=true";
    }

    public String navigateToAnalyzerEventReport() {
        fromDate = CommonFunctions.getStartOfDay();
        toDate = CommonFunctions.getEndOfDay();
        reportDepartment = null;
        reportAnalyzer = null;
        reportType = null;
        showDeleted = false;
        reportRows = new ArrayList<>();
        reportEvents = new ArrayList<>();
        return "/reportLab/analyzer_event_report?faces-redirect=true";
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Mark page">
    /**
     * Loads the analyzer cards (status, last event, today's counts) and
     * today's log of the logged department.
     */
    public void refreshMarkPage() {
        Department dept = sessionController.getDepartment();
        Date from = CommonFunctions.getStartOfDay();
        Date to = CommonFunctions.getEndOfDay();

        List<Machine> machines = fillAnalyzers();
        List<Long> ids = new ArrayList<>();
        for (Machine m : machines) {
            ids.add(m.getId());
        }
        Map<Long, AnalyzerStatus> statuses;
        Map<Long, AnalyzerEvent> lastEvents;
        Map<Long, AnalyzerEventCountRow> todayCounts;
        try {
            statuses = analyzerEventService.findStatuses(ids);
            lastEvents = analyzerEventService.findLastEvents(ids);
            todayCounts = analyzerEventService.countEvents(from, to, dept, null);
        } catch (AnalyzerEventException ex) {
            analyzerCards = new ArrayList<>();
            todayEvents = new ArrayList<>();
            JsfUtil.addErrorMessage(ex.getMessage());
            return;
        }

        analyzerCards = new ArrayList<>();
        for (Machine m : machines) {
            AnalyzerEventCountRow row = todayCounts.get(m.getId());
            if (row == null) {
                row = new AnalyzerEventCountRow(m);
            }
            row.setStatus(statuses.get(m.getId()));
            row.setLastEvent(lastEvents.get(m.getId()));
            analyzerCards.add(row);
        }
        todayEvents = analyzerEventService.findEvents(from, to, dept, null, null, false);
    }

    private List<Machine> fillAnalyzers() {
        StringBuilder jpql = new StringBuilder("select m from Machine m where m.retired = :ret ");
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        if (analyzerSearch != null && !analyzerSearch.trim().isEmpty()) {
            jpql.append(" and upper(m.name) like :q ");
            params.put("q", "%" + analyzerSearch.trim().toUpperCase() + "%");
        }
        jpql.append(" order by m.name");
        List<Machine> list = machineFacade.findByJpql(jpql.toString(), params);
        return list == null ? new ArrayList<>() : list;
    }

    /**
     * Opens the mark dialog for the analyzer and event type of the clicked
     * button, with the event time set to now.
     */
    public void prepareEvent(Machine analyzer, AnalyzerConsumptionUsageType type) {
        clearPending();
        if (analyzer == null || analyzer.getId() == null || type == null) {
            JsfUtil.addErrorMessage("Select an analyzer and an event");
            return;
        }
        String warning;
        try {
            if (type != AnalyzerConsumptionUsageType.STARTUP
                    && analyzerEventService.findStatus(analyzer) != AnalyzerStatus.RUNNING) {
                JsfUtil.addErrorMessage(analyzer.getName() + " is not running. Mark Startup first.");
                refreshMarkPage();
                return;
            }
            warning = analyzerEventService.findStatusWarning(analyzer, type);
        } catch (AnalyzerEventException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
            return;
        }
        pendingAnalyzerId = analyzer.getId();
        pendingType = type;
        pendingEventAt = new Date();
        pendingWarning = warning;
        PrimeFaces.current().executeScript("PF('dlgMarkEvent').show()");
    }

    public void saveEvent() {
        Machine analyzer = pendingAnalyzerId == null ? null : machineFacade.find(pendingAnalyzerId);
        try {
            AnalyzerEvent e = analyzerEventService.markEvent(analyzer, pendingType, pendingEventAt, pendingComments,
                    sessionController.getLoggedUser(), sessionController.getDepartment(), sessionController.getInstitution());
            JsfUtil.addSuccessMessage(e.getEventType().getLabel() + " marked for " + analyzer.getName());
        } catch (AnalyzerEventException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
            return;
        }
        clearPending();
        refreshMarkPage();
        PrimeFaces.current().executeScript("PF('dlgMarkEvent').hide()");
    }

    public void cancelEvent() {
        clearPending();
    }

    private void clearPending() {
        pendingAnalyzerId = null;
        pendingType = null;
        pendingEventAt = null;
        pendingComments = null;
        pendingWarning = null;
    }

    public void prepareRetire(AnalyzerEvent e) {
        retireEventId = null;
        retireReason = null;
        if (e == null || e.getId() == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return;
        }
        retireEventId = e.getId();
        PrimeFaces.current().executeScript("PF('dlgRetireEvent').show()");
    }

    public void retireEvent() {
        try {
            analyzerEventService.retireEvent(retireEventId, retireReason, sessionController.getLoggedUser());
            JsfUtil.addSuccessMessage("Deleted");
        } catch (AnalyzerEventException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
            return;
        }
        retireEventId = null;
        retireReason = null;
        refreshMarkPage();
        if (logAnalyzerId != null) {
            fillLog();
        }
        PrimeFaces.current().executeScript("PF('dlgRetireEvent').hide()");
    }

    public String getPendingAnalyzerName() {
        if (pendingAnalyzerId == null) {
            return "";
        }
        for (AnalyzerEventCountRow r : analyzerCards) {
            if (r.getAnalyzer() != null && pendingAnalyzerId.equals(r.getAnalyzer().getId())) {
                return r.getAnalyzerName();
            }
        }
        Machine m = machineFacade.find(pendingAnalyzerId);
        return m == null ? "" : m.getName();
    }

    public boolean isMaintenanceNoteRequired() {
        return pendingType == AnalyzerConsumptionUsageType.MAINTENANCE
                && analyzerEventService.isCommentsRequiredForMaintenance();
    }

    public Date getMinEventAt() {
        long hours = analyzerEventService.getMaxBackdateHours();
        if (hours <= 0) {
            return null;
        }
        return new Date(System.currentTimeMillis() - hours * 60L * 60L * 1000L);
    }

    public Date getMaxEventAt() {
        return new Date();
    }

    /**
     * The "Now" button of the mark dialog.
     */
    public void setEventTimeToNow() {
        pendingEventAt = new Date();
    }

    public AnalyzerConsumptionUsageType[] getPowerTypes() {
        return new AnalyzerConsumptionUsageType[]{AnalyzerConsumptionUsageType.STARTUP, AnalyzerConsumptionUsageType.SHUTDOWN};
    }

    public AnalyzerConsumptionUsageType[] getTaskTypes() {
        return new AnalyzerConsumptionUsageType[]{AnalyzerConsumptionUsageType.MAINTENANCE,
            AnalyzerConsumptionUsageType.BLANK, AnalyzerConsumptionUsageType.WASH};
    }

    public String getEventIcon(AnalyzerConsumptionUsageType type) {
        if (type == null) {
            return "fa fa-circle";
        }
        switch (type) {
            case STARTUP:
                return "fa fa-play";
            case SHUTDOWN:
                return "fa fa-stop";
            case MAINTENANCE:
                return "fa fa-wrench";
            case BLANK:
                return "fa fa-vial";
            case WASH:
                return "fa fa-tint";
            default:
                return "fa fa-circle";
        }
    }

    /**
     * True for the power button the analyzer is expected to need next: Shutdown
     * when it is running, else Startup.
     */
    public boolean isExpectedPowerEvent(AnalyzerEventCountRow row, AnalyzerConsumptionUsageType type) {
        if (row == null || type == null) {
            return false;
        }
        if (row.getStatus() == AnalyzerStatus.RUNNING) {
            return type == AnalyzerConsumptionUsageType.SHUTDOWN;
        }
        return type == AnalyzerConsumptionUsageType.STARTUP;
    }

    /**
     * Maintenance, Blank, Wash and Shutdown are enabled only when the analyzer
     * is running. Startup is always enabled.
     */
    public boolean isEventDisabled(AnalyzerEventCountRow row, AnalyzerConsumptionUsageType type) {
        if (row == null || type == null) {
            return true;
        }
        return type != AnalyzerConsumptionUsageType.STARTUP && row.getStatus() != AnalyzerStatus.RUNNING;
    }

    public long getRunningCount() {
        return countCards(AnalyzerStatus.RUNNING);
    }

    public long getOffCount() {
        return countCards(AnalyzerStatus.OFF);
    }

    private long countCards(AnalyzerStatus status) {
        long n = 0;
        for (AnalyzerEventCountRow r : analyzerCards) {
            if (r.getStatus() == status) {
                n++;
            }
        }
        return n;
    }

    public int getTodayEventCount() {
        return todayEvents == null ? 0 : todayEvents.size();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Analyzer audit log">
    /**
     * Opens the audit log of one analyzer: every event of the last 7 days,
     * deleted events too, newest first.
     */
    public void openLog(Machine analyzer) {
        logEvents = new ArrayList<>();
        if (analyzer == null || analyzer.getId() == null) {
            JsfUtil.addErrorMessage("Select an analyzer");
            return;
        }
        logAnalyzerId = analyzer.getId();
        logAnalyzerName = analyzer.getName();
        logToDate = CommonFunctions.getEndOfDay();
        logFromDate = CommonFunctions.getStartOfDay(new Date(System.currentTimeMillis() - 6L * 24L * 60L * 60L * 1000L));
        fillLog();
        PrimeFaces.current().executeScript("PF('dlgAnalyzerLog').show()");
    }

    public void fillLog() {
        logEvents = new ArrayList<>();
        if (logAnalyzerId == null) {
            return;
        }
        if (logFromDate == null || logToDate == null) {
            JsfUtil.addErrorMessage("Select the From and To dates");
            return;
        }
        Date from = CommonFunctions.getStartOfDay(logFromDate);
        Date to = CommonFunctions.getEndOfDay(logToDate);
        if (from.after(to)) {
            JsfUtil.addErrorMessage("From date must be before To date");
            return;
        }
        Machine m = machineFacade.find(logAnalyzerId);
        if (m == null) {
            JsfUtil.addErrorMessage("This analyzer is not available");
            return;
        }
        // Another tab can open another analyzer's log in this session: take the
        // title from the analyzer whose events are loaded.
        logAnalyzerName = m.getName();
        logEvents = analyzerEventService.findEvents(from, to, null, m, null, true);
    }

    /**
     * True when the event was marked more than 10 minutes after it happened.
     */
    public boolean isLateEntry(AnalyzerEvent e) {
        if (e == null || e.getEventAt() == null || e.getCreatedAt() == null) {
            return false;
        }
        return e.getCreatedAt().getTime() - e.getEventAt().getTime() > 10L * 60L * 1000L;
    }

    public long getLogActiveCount() {
        long n = 0;
        for (AnalyzerEvent e : logEvents) {
            if (!e.isRetired()) {
                n++;
            }
        }
        return n;
    }

    public long getLogDeletedCount() {
        return logEvents.size() - getLogActiveCount();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Report">
    public void processReport() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay();
        }
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay();
        }
        // Clear the old results first, so a failed Process never leaves results that do
        // not match the filters on the page (and in the print).
        reportRows = new ArrayList<>();
        reportEvents = new ArrayList<>();
        if (fromDate.after(toDate)) {
            JsfUtil.addErrorMessage("From date must be before To date");
            return;
        }
        try {
            reportRows = new ArrayList<>(analyzerEventService.countEvents(fromDate, toDate, reportDepartment, reportAnalyzer).values());
        } catch (AnalyzerEventException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
            return;
        }
        reportEvents = analyzerEventService.findEvents(fromDate, toDate, reportDepartment, reportAnalyzer, reportType, showDeleted);
    }

    public long getReportTotal(AnalyzerConsumptionUsageType type) {
        long s = 0;
        for (AnalyzerEventCountRow r : reportRows) {
            s += type == null ? r.getTotal() : r.getCount(type);
        }
        return s;
    }

    public long getReportTotalStartup() {
        return getReportTotal(AnalyzerConsumptionUsageType.STARTUP);
    }

    public long getReportTotalMaintenance() {
        return getReportTotal(AnalyzerConsumptionUsageType.MAINTENANCE);
    }

    public long getReportTotalBlank() {
        return getReportTotal(AnalyzerConsumptionUsageType.BLANK);
    }

    public long getReportTotalWash() {
        return getReportTotal(AnalyzerConsumptionUsageType.WASH);
    }

    public long getReportTotalShutdown() {
        return getReportTotal(AnalyzerConsumptionUsageType.SHUTDOWN);
    }

    public long getReportGrandTotal() {
        return getReportTotal(null);
    }

    /**
     * The time shown on the printed report.
     */
    public Date getPrintedAt() {
        return new Date();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Getters and Setters">
    public AnalyzerConsumptionUsageType[] getEventTypes() {
        return AnalyzerConsumptionUsageType.values();
    }

    public List<AnalyzerEventCountRow> getAnalyzerCards() {
        return analyzerCards;
    }

    public List<AnalyzerEvent> getTodayEvents() {
        return todayEvents;
    }

    public String getAnalyzerSearch() {
        return analyzerSearch;
    }

    public void setAnalyzerSearch(String analyzerSearch) {
        this.analyzerSearch = analyzerSearch;
    }

    public Long getPendingAnalyzerId() {
        return pendingAnalyzerId;
    }

    public void setPendingAnalyzerId(Long pendingAnalyzerId) {
        this.pendingAnalyzerId = pendingAnalyzerId;
    }

    public AnalyzerConsumptionUsageType getPendingType() {
        return pendingType;
    }

    public void setPendingType(AnalyzerConsumptionUsageType pendingType) {
        this.pendingType = pendingType;
    }

    public Date getPendingEventAt() {
        return pendingEventAt;
    }

    public void setPendingEventAt(Date pendingEventAt) {
        this.pendingEventAt = pendingEventAt;
    }

    public String getPendingComments() {
        return pendingComments;
    }

    public void setPendingComments(String pendingComments) {
        this.pendingComments = pendingComments;
    }

    public String getPendingWarning() {
        return pendingWarning;
    }

    public Long getRetireEventId() {
        return retireEventId;
    }

    public void setRetireEventId(Long retireEventId) {
        this.retireEventId = retireEventId;
    }

    public String getRetireReason() {
        return retireReason;
    }

    public void setRetireReason(String retireReason) {
        this.retireReason = retireReason;
    }

    public Long getLogAnalyzerId() {
        return logAnalyzerId;
    }

    public void setLogAnalyzerId(Long logAnalyzerId) {
        this.logAnalyzerId = logAnalyzerId;
    }

    public String getLogAnalyzerName() {
        return logAnalyzerName;
    }

    public Date getLogFromDate() {
        return logFromDate;
    }

    public void setLogFromDate(Date logFromDate) {
        this.logFromDate = logFromDate;
    }

    public Date getLogToDate() {
        return logToDate;
    }

    public void setLogToDate(Date logToDate) {
        this.logToDate = logToDate;
    }

    public List<AnalyzerEvent> getLogEvents() {
        return logEvents;
    }

    public Date getFromDate() {
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public Department getReportDepartment() {
        return reportDepartment;
    }

    public void setReportDepartment(Department reportDepartment) {
        this.reportDepartment = reportDepartment;
    }

    public Machine getReportAnalyzer() {
        return reportAnalyzer;
    }

    public void setReportAnalyzer(Machine reportAnalyzer) {
        this.reportAnalyzer = reportAnalyzer;
    }

    public AnalyzerConsumptionUsageType getReportType() {
        return reportType;
    }

    public void setReportType(AnalyzerConsumptionUsageType reportType) {
        this.reportType = reportType;
    }

    public boolean isShowDeleted() {
        return showDeleted;
    }

    public void setShowDeleted(boolean showDeleted) {
        this.showDeleted = showDeleted;
    }

    public List<AnalyzerEventCountRow> getReportRows() {
        return reportRows;
    }

    public List<AnalyzerEvent> getReportEvents() {
        return reportEvents;
    }
    // </editor-fold>
}
