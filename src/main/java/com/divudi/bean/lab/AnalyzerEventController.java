package com.divudi.bean.lab;

import com.divudi.bean.common.SessionController;
import com.divudi.core.data.lab.AnalyzerConsumptionUsageType;
import com.divudi.core.data.lab.AnalyzerEventCountRow;
import com.divudi.core.data.lab.AnalyzerStatus;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.lab.AnalyzerEvent;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.facade.DepartmentMachineFacade;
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
    private DepartmentMachineFacade departmentMachineFacade;
    @Inject
    private SessionController sessionController;

    // Mark page
    private List<AnalyzerEventCountRow> analyzerCards = new ArrayList<>();
    private List<AnalyzerEvent> todayEvents = new ArrayList<>();
    private String analyzerSearch;

    // Mark dialog. The dialog posts the department analyzer ID and type it was opened
    // for, so a dialog that another tab opened later cannot change this one.
    private Long pendingDepartmentAnalyzerId;
    private AnalyzerConsumptionUsageType pendingType;
    private Date pendingEventAt;
    private String pendingComments;
    private String pendingWarning;

    // Delete dialog
    private Long retireEventId;
    private String retireReason;

    // Analyzer audit log (one department analyzer)
    private Long logDepartmentAnalyzerId;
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
     * Loads the department analyzer cards (status, last event, today's counts)
     * and today's log of the logged department.
     */
    public void refreshMarkPage() {
        Department dept = sessionController.getDepartment();
        Date from = CommonFunctions.getStartOfDay();
        Date to = CommonFunctions.getEndOfDay();

        List<DepartmentMachine> analyzers = fillDepartmentAnalyzers();
        List<Long> ids = new ArrayList<>();
        for (DepartmentMachine da : analyzers) {
            ids.add(da.getId());
        }
        Map<Long, AnalyzerStatus> statuses;
        Map<Long, AnalyzerEvent> lastEvents;
        Map<Long, Map<AnalyzerConsumptionUsageType, Long>> todayCounts;
        try {
            statuses = analyzerEventService.findStatuses(ids);
            lastEvents = analyzerEventService.findLastEvents(ids);
            todayCounts = analyzerEventService.countDepartmentAnalyzerEvents(from, to, ids);
        } catch (AnalyzerEventException ex) {
            analyzerCards = new ArrayList<>();
            todayEvents = new ArrayList<>();
            JsfUtil.addErrorMessage(ex.getMessage());
            return;
        }

        analyzerCards = new ArrayList<>();
        for (DepartmentMachine da : analyzers) {
            AnalyzerEventCountRow row = new AnalyzerEventCountRow(da);
            Map<AnalyzerConsumptionUsageType, Long> counts = todayCounts.get(da.getId());
            if (counts != null) {
                for (Map.Entry<AnalyzerConsumptionUsageType, Long> c : counts.entrySet()) {
                    row.setCount(c.getKey(), c.getValue());
                }
            }
            row.setStatus(statuses.get(da.getId()));
            row.setLastEvent(lastEvents.get(da.getId()));
            analyzerCards.add(row);
        }
        todayEvents = analyzerEventService.findEvents(from, to, dept, null, null, false);
    }

    /**
     * The analyzers added to the logged department in Department Analyzers.
     * No department, no analyzers.
     */
    private List<DepartmentMachine> fillDepartmentAnalyzers() {
        Department dept = sessionController.getDepartment();
        if (dept == null || dept.getId() == null) {
            return new ArrayList<>();
        }
        StringBuilder jpql = new StringBuilder("select dm from DepartmentMachine dm "
                + " where dm.retired = :ret "
                + " and dm.department.id = :depId "
                + " and dm.machine is not null "
                + " and dm.machine.retired = :ret ");
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("depId", dept.getId());
        if (analyzerSearch != null && !analyzerSearch.trim().isEmpty()) {
            jpql.append(" and (upper(dm.name) like :q or upper(dm.machine.name) like :q) ");
            params.put("q", "%" + analyzerSearch.trim().toUpperCase() + "%");
        }
        jpql.append(" order by dm.machine.name, dm.name, dm.id");
        List<DepartmentMachine> list = departmentMachineFacade.findByJpql(jpql.toString(), params);
        return list == null ? new ArrayList<>() : list;
    }

    /**
     * The department analyzer with this ID, only if it is an active analyzer of
     * the logged department. Else null.
     */
    private DepartmentMachine findDepartmentAnalyzer(Long id) {
        Department dept = sessionController.getDepartment();
        if (id == null || dept == null || dept.getId() == null) {
            return null;
        }
        DepartmentMachine da = departmentMachineFacade.find(id);
        if (da == null || da.isRetired() || da.getMachine() == null || da.getMachine().isRetired()
                || da.getDepartment() == null || !dept.getId().equals(da.getDepartment().getId())) {
            return null;
        }
        return da;
    }

    /**
     * Opens the mark dialog for the department analyzer and event type of the
     * clicked button, with the event time set to now.
     */
    public void prepareEvent(DepartmentMachine departmentAnalyzer, AnalyzerConsumptionUsageType type) {
        clearPending();
        if (departmentAnalyzer == null || departmentAnalyzer.getId() == null || type == null) {
            JsfUtil.addErrorMessage("Select an analyzer and an event");
            return;
        }
        DepartmentMachine da = findDepartmentAnalyzer(departmentAnalyzer.getId());
        if (da == null) {
            JsfUtil.addErrorMessage("This analyzer is not an analyzer of this department");
            refreshMarkPage();
            return;
        }
        String warning;
        try {
            if (type != AnalyzerConsumptionUsageType.STARTUP
                    && analyzerEventService.findStatus(da) != AnalyzerStatus.RUNNING) {
                JsfUtil.addErrorMessage(analyzerEventService.displayName(da) + " is not running. Mark Startup first.");
                refreshMarkPage();
                return;
            }
            warning = analyzerEventService.findStatusWarning(da, type);
        } catch (AnalyzerEventException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
            return;
        }
        pendingDepartmentAnalyzerId = da.getId();
        pendingType = type;
        pendingEventAt = new Date();
        pendingWarning = warning;
        PrimeFaces.current().executeScript("PF('dlgMarkEvent').show()");
    }

    public void saveEvent() {
        DepartmentMachine da = findDepartmentAnalyzer(pendingDepartmentAnalyzerId);
        if (da == null) {
            JsfUtil.addErrorMessage("This analyzer is not an analyzer of this department");
            return;
        }
        try {
            AnalyzerEvent e = analyzerEventService.markEvent(da, pendingType, pendingEventAt, pendingComments,
                    sessionController.getLoggedUser(), sessionController.getDepartment(), sessionController.getInstitution());
            JsfUtil.addSuccessMessage(e.getEventType().getLabel() + " marked for " + analyzerEventService.displayName(da));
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
        pendingDepartmentAnalyzerId = null;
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
        if (logDepartmentAnalyzerId != null) {
            fillLog();
        }
        PrimeFaces.current().executeScript("PF('dlgRetireEvent').hide()");
    }

    public String getPendingAnalyzerName() {
        if (pendingDepartmentAnalyzerId == null) {
            return "";
        }
        for (AnalyzerEventCountRow r : analyzerCards) {
            if (r.getDepartmentAnalyzer() != null && pendingDepartmentAnalyzerId.equals(r.getDepartmentAnalyzer().getId())) {
                return r.getAnalyzerName();
            }
        }
        DepartmentMachine da = departmentMachineFacade.find(pendingDepartmentAnalyzerId);
        return da == null ? "" : analyzerEventService.displayName(da);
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
     * Opens the audit log of one department analyzer: every event of the last 7
     * days, deleted events too, newest first.
     */
    public void openLog(DepartmentMachine departmentAnalyzer) {
        logEvents = new ArrayList<>();
        DepartmentMachine da = departmentAnalyzer == null ? null : findDepartmentAnalyzer(departmentAnalyzer.getId());
        if (da == null) {
            JsfUtil.addErrorMessage("Select an analyzer of this department");
            return;
        }
        logDepartmentAnalyzerId = da.getId();
        logAnalyzerName = analyzerEventService.displayName(da);
        logToDate = CommonFunctions.getEndOfDay();
        logFromDate = CommonFunctions.getStartOfDay(new Date(System.currentTimeMillis() - 6L * 24L * 60L * 60L * 1000L));
        fillLog();
        PrimeFaces.current().executeScript("PF('dlgAnalyzerLog').show()");
    }

    public void fillLog() {
        logEvents = new ArrayList<>();
        if (logDepartmentAnalyzerId == null) {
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
        DepartmentMachine da = findDepartmentAnalyzer(logDepartmentAnalyzerId);
        if (da == null) {
            JsfUtil.addErrorMessage("This analyzer is not available");
            return;
        }
        // Another tab can open another analyzer's log in this session: take the
        // title from the analyzer whose events are loaded.
        logAnalyzerName = analyzerEventService.displayName(da);
        logEvents = analyzerEventService.findEvents(from, to, da, true);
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

    public Long getPendingDepartmentAnalyzerId() {
        return pendingDepartmentAnalyzerId;
    }

    public void setPendingDepartmentAnalyzerId(Long pendingDepartmentAnalyzerId) {
        this.pendingDepartmentAnalyzerId = pendingDepartmentAnalyzerId;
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

    public Long getLogDepartmentAnalyzerId() {
        return logDepartmentAnalyzerId;
    }

    public void setLogDepartmentAnalyzerId(Long logDepartmentAnalyzerId) {
        this.logDepartmentAnalyzerId = logDepartmentAnalyzerId;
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
