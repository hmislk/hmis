package com.divudi.bean.lab;

import com.divudi.core.data.BillType;
import com.divudi.core.data.lab.AnalyzerConsumptionAnalysisRow;
import com.divudi.core.data.lab.AnalyzerConsumptionUsageType;
import com.divudi.core.data.lab.ConsumptionCountDateType;
import com.divudi.core.data.lab.InvestigationConsumptionAnalysisRow;
import com.divudi.core.data.lab.InvestigationConsumptionUsageType;
import com.divudi.core.data.lab.ReagentConsumptionSummaryRow;
import com.divudi.core.data.lab.ReagentQuantity;
import com.divudi.core.data.lab.UnitQuantityTotals;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.lab.AnalyzerConsumption;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationConsumption;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.facade.AnalyzerConsumptionFacade;
import com.divudi.core.facade.DepartmentMachineFacade;
import com.divudi.core.facade.MachineFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.InvestigationConsumptionFacade;
import com.divudi.core.facade.PatientReportFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.lab.AnalyzerEventException;
import com.divudi.service.lab.AnalyzerEventService;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.context.FacesContext;
import javax.inject.Named;
import javax.persistence.TemporalType;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.servlet.http.HttpServletResponse;

/**
 * Controller of the Consumption Analysis lab report. Combines the reagent quantities
 * set in the analyzer and investigation consumption admin pages with task counts
 * (analyzer tasks from the Analyzer Events log, investigation tasks entered by the user)
 * and the system Patient Test count.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Named
@SessionScoped
public class ConsumptionAnalysisController implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private AnalyzerConsumptionFacade analyzerConsumptionFacade;
    @EJB
    private InvestigationConsumptionFacade investigationConsumptionFacade;
    @EJB
    private PatientInvestigationFacade patientInvestigationFacade;
    @EJB
    private PatientReportFacade patientReportFacade;
    @EJB
    private AnalyzerEventService analyzerEventService;
    @EJB
    private DepartmentMachineFacade departmentMachineFacade;
    @EJB
    private MachineFacade machineFacade;

    private Date fromDate;
    private Date toDate;
    private ConsumptionCountDateType dateType = ConsumptionCountDateType.BILLED_DATE;
    private Machine analyzerFilter;
    private String investigationSearch;
    private Department itemDepartment;

    private Date processedFromDate;
    private Date processedToDate;
    private ConsumptionCountDateType processedDateType;
    private Department processedItemDepartment;
    private boolean processed;

    private List<AnalyzerConsumptionAnalysisRow> analyzerRows = new ArrayList<>();
    private List<InvestigationConsumptionAnalysisRow> investigationRows = new ArrayList<>();
    private List<ReagentConsumptionSummaryRow> reagentSummaryRows = new ArrayList<>();
    private InvestigationConsumptionAnalysisRow selectedInvestigationRow;
    private Date printedAt;

    public ConsumptionAnalysisController() {
    }

    // ------------------------------------------------------------------ navigation / actions

    public String navigateToConsumptionAnalysis() {
        analyzerRows = new ArrayList<>();
        investigationRows = new ArrayList<>();
        reagentSummaryRows = new ArrayList<>();
        analyzerFilter = null;
        investigationSearch = null;
        itemDepartment = null;
        processed = false;
        processedFromDate = null;
        processedToDate = null;
        processedDateType = null;
        processedItemDepartment = null;
        fromDate = CommonFunctions.getStartOfMonth();
        toDate = CommonFunctions.getEndOfDay();
        dateType = ConsumptionCountDateType.BILLED_DATE;
        return "/reportLab/consumption_analysis?faces-redirect=true";
    }

    /**
     * Opens the A4 print view of the generated report. The counts typed in the
     * table are already in this bean (each input posts on change).
     */
    public String navigateToPrint() {
        if (!processed) {
            JsfUtil.addErrorMessage("Click Generate first");
            return null;
        }
        rebuildReagentSummary();
        printedAt = new Date();
        return "/reportLab/consumption_analysis_print?faces-redirect=true";
    }

    /**
     * Goes back from the print view to the report, keeping the generated data and
     * the typed counts.
     */
    public String navigateBackToReport() {
        return "/reportLab/consumption_analysis?faces-redirect=true";
    }

    public Date getPrintedAt() {
        return printedAt;
    }

    public String getItemDepartmentDisplay() {
        return processedItemDepartment == null ? "All departments" : processedItemDepartment.getName();
    }

    /**
     * The date type used for the generated counts. A change in the filter has no
     * effect until Generate runs again.
     */
    public ConsumptionCountDateType getProcessedDateType() {
        return processedDateType == null ? ConsumptionCountDateType.BILLED_DATE : processedDateType;
    }

    public String getAnalyzerFilterDisplay() {
        return analyzerFilter == null ? "All analyzers" : analyzerFilter.getName();
    }

    public void process() {
        normaliseDates();
        analyzerFilter = null;
        investigationSearch = null;

        selectedInvestigationRow = null;
        String failure = null;
        try {
            buildAnalyzerRows();
        } catch (AnalyzerEventException ex) {
            failure = ex.getMessage();
        } catch (RuntimeException ex) {
            Logger.getLogger(ConsumptionAnalysisController.class.getName())
                    .log(Level.SEVERE, "Consumption Analysis: department analyzer lookup failed", ex);
            failure = "The department analyzers could not be loaded. Try again.";
        }
        if (failure != null) {
            // Never print or export the report with an empty analyzer section or zero task counts after a failed lookup.
            analyzerRows = new ArrayList<>();
            investigationRows = new ArrayList<>();
            reagentSummaryRows = new ArrayList<>();
            processed = false;
            JsfUtil.addErrorMessage(failure);
            return;
        }
        buildInvestigationRows();
        fillPatientTestCounts();

        processedFromDate = fromDate;
        processedToDate = toDate;
        processedDateType = dateType;
        processedItemDepartment = itemDepartment;
        processed = true;
        rebuildReagentSummary();
    }

    /**
     * Opens the calculation details popup for the investigation row the user
     * clicked. The button posts the investigation ID (request parameter
     * "ixId"), so a list that changed in another tab cannot open another row.
     */
    public void showCalculation() {
        selectedInvestigationRow = null;
        String value = FacesContext.getCurrentInstance().getExternalContext()
                .getRequestParameterMap().get("ixId");
        Long ixId = null;
        try {
            ixId = value == null ? null : Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            ixId = null;
        }
        if (ixId != null) {
            for (InvestigationConsumptionAnalysisRow r : investigationRows) {
                if (r.getInvestigation() != null && ixId.equals(r.getInvestigation().getId())) {
                    selectedInvestigationRow = r;
                    break;
                }
            }
        }
        if (selectedInvestigationRow == null) {
            JsfUtil.addErrorMessage("This investigation is not in the report. Click Generate again.");
        }
    }

    /**
     * How the Patient Test count was found, in words, for the calculation popup.
     */
    public String getPatientCountRuleText() {
        String range = getProcessedRangeDisplay();
        String bills = "OPD, Lab, Inward and Collecting Centre bills. Retired items, retired or cancelled bills and refunded items are not counted.";
        ConsumptionCountDateType type = getProcessedDateType();
        if (type == ConsumptionCountDateType.REPORT_CREATED_DATE) {
            return "Number of tests of this investigation with a report created in " + range
                    + " (one per test, even if the report was made again). Retired or cancelled reports and tests are not counted. " + bills;
        }
        if (type == ConsumptionCountDateType.REPORT_APPROVED_DATE) {
            return "Number of tests of this investigation with a report approved in " + range
                    + " (one per test). Retired or cancelled reports and tests are not counted. " + bills;
        }
        return "Number of tests of this investigation billed in " + range
                + " (tests billed in a package are counted too). Retired or cancelled tests are not counted. " + bills;
    }

    public InvestigationConsumptionAnalysisRow getSelectedInvestigationRow() {
        return selectedInvestigationRow;
    }

    public void recalculate() {
        rebuildReagentSummary();
    }

    public void exportCsv() {
        if (!processed) {
            JsfUtil.addErrorMessage("Process the report first");
            return;
        }
        rebuildReagentSummary();
        FacesContext fc = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) fc.getExternalContext().getResponse();
        try {
            response.reset();
            response.setContentType("text/csv; charset=UTF-8");
            response.setHeader("Content-Disposition", "attachment; filename=Consumption_Analysis_"
                    + new SimpleDateFormat("yyyyMMdd_HHmm").format(new Date()) + ".csv");
            PrintWriter w = new PrintWriter(new java.io.OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8));
            w.write('﻿');
            w.println("Consumption Analysis," + csv(getProcessedRangeDisplay()));
            w.println("Item Department," + csv(processedItemDepartment == null ? "All" : processedItemDepartment.getName()));
            w.println();
            w.println("Analyzer Consumption");
            w.println("Analyzer,Department,Startup,Maintenance,Blank,Wash,Shutdown,Total Tasks,Total Consumption");
            for (AnalyzerConsumptionAnalysisRow r : analyzerRows) {
                w.println(csv(r.getAnalyzerName()) + "," + csv(r.getDepartmentName()) + "," + nz(r.getStartupCount()) + "," + nz(r.getMaintenanceCount())
                        + "," + nz(r.getBlankCount()) + "," + nz(r.getWashCount()) + "," + nz(r.getShutdownCount())
                        + "," + r.getTotalTasks() + "," + csv(r.getTotalConsumptionDisplay()));
            }
            w.println("Total,," + getTotalStartup() + "," + getTotalMaintenance() + "," + getTotalAnalyzerBlank()
                    + "," + getTotalWash() + "," + getTotalShutdown() + "," + getTotalTasks()
                    + "," + csv(getAnalyzerConsumptionDisplay()));
            w.println();
            w.println("Investigation Consumption (" + csv(getProcessedDateType().getLabel()) + ")");
            w.println("Investigation,Analyzer,Per Test,Patient Test,QC,Repeat,Dilution,Calibration,Blank,Total Tests,Overhead %,Total Consumption");
            for (InvestigationConsumptionAnalysisRow r : getFilteredInvestigationRows()) {
                w.println(csv(r.getInvestigationName()) + "," + csv(r.getAnalyzerName()) + "," + csv(r.getPerTestDisplay())
                        + "," + nz(r.getPatientTestCount()) + "," + nz(r.getQcCount()) + "," + nz(r.getRepeatCount())
                        + "," + nz(r.getDilutionCount()) + "," + nz(r.getCalibrationCount()) + "," + nz(r.getBlankCount())
                        + "," + r.getTotalTests() + "," + String.format(Locale.ENGLISH, "%.2f", r.getOverheadPercent())
                        + "," + csv(r.getConsumptionDisplay()));
            }
            w.println("Total,,," + getTotalPatientTestFiltered() + "," + getTotalQcFiltered() + "," + getTotalRepeatFiltered()
                    + "," + getTotalDilutionFiltered() + "," + getTotalCalibrationFiltered()
                    + "," + getTotalInvestigationBlankFiltered() + "," + getTotalTestsFiltered()
                    + ",," + csv(getInvestigationConsumptionFilteredDisplay()));
            w.println();
            w.println("Reagent Summary");
            w.println("Reagent,Unit,Analyzer Qty,Investigation Qty,Total");
            for (ReagentConsumptionSummaryRow r : reagentSummaryRows) {
                w.println(csv(r.getReagentName()) + "," + csv(r.getUnitName()) + "," + r.getAnalyzerQuantityDisplay().replace(",", "")
                        + "," + r.getInvestigationQuantityDisplay().replace(",", "") + "," + r.getTotalQuantityDisplay().replace(",", ""));
            }
            w.flush();
            fc.responseComplete();
        } catch (IOException e) {
            JsfUtil.addErrorMessage(e, "Export failed");
        }
    }

    // ------------------------------------------------------------------ building rows

    private void normaliseDates() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfMonth();
        }
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay();
        }
        fromDate = CommonFunctions.getStartOfDay(fromDate);
        toDate = CommonFunctions.getEndOfDay(toDate);
        if (dateType == null) {
            dateType = ConsumptionCountDateType.BILLED_DATE;
        }
    }

    /**
     * Builds the department analyzer rows: one row for each active department
     * analyzer (and each retired one with events in the date range) and each
     * analyzer with consumption records. The row is for the current analyzer of
     * the department analyzer, plus one row for each other analyzer that has
     * events of that department analyzer in the date range (an event keeps the
     * analyzer it was recorded for). The five task counts come from the Analyzer
     * Events log and the reagent quantities from the Analyzer Consumption records
     * of the row's analyzer, so an event is never costed with the recipe of an
     * analyzer it was not recorded for.
     */
    private void buildAnalyzerRows() {
        analyzerRows = new ArrayList<>();
        String jpql = "select ac from AnalyzerConsumption ac "
                + "where ac.retired = false and ac.analyzer is not null and ac.usageType is not null "
                + "and ac.analyzer.retired = false "
                + "order by ac.analyzer.name, ac.id";
        List<AnalyzerConsumption> list = analyzerConsumptionFacade.findByJpql(jpql);
        if (list == null || list.isEmpty()) {
            return;
        }
        Map<Long, List<AnalyzerConsumption>> byMachineId = new LinkedHashMap<>();
        for (AnalyzerConsumption ac : list) {
            byMachineId.computeIfAbsent(ac.getAnalyzer().getId(), k -> new ArrayList<>()).add(ac);
        }

        // A department analyzer keeps its row when it has events in the date range (also when it is
        // retired or now on another analyzer), so a past period still shows its tasks.
        Set<Long> withEvents = analyzerEventService.findDepartmentAnalyzerIdsWithEvents(fromDate, toDate, byMachineId.keySet());
        String daJpql = "select dm from DepartmentMachine dm "
                + (withEvents.isEmpty()
                        ? " where dm.retired = :ret and dm.machine.id in :machineIds "
                        : " where ((dm.retired = :ret and dm.machine.id in :machineIds) or dm.id in :withEventIds) ")
                + " order by dm.department.name, dm.machine.name, dm.name, dm.id";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("machineIds", new ArrayList<>(byMachineId.keySet()));
        if (!withEvents.isEmpty()) {
            params.put("withEventIds", new ArrayList<>(withEvents));
        }
        // This overload throws on a query failure, so process() never shows a failed lookup as "no department analyzers".
        List<DepartmentMachine> departmentAnalyzers = departmentMachineFacade.findByJpql(daJpql, params,
                new HashMap<String, TemporalType>());
        if (departmentAnalyzers == null || departmentAnalyzers.isEmpty()) {
            return;
        }
        List<Long> daIds = new ArrayList<>();
        for (DepartmentMachine da : departmentAnalyzers) {
            daIds.add(da.getId());
        }
        Map<Long, Map<Long, Map<AnalyzerConsumptionUsageType, Long>>> counts
                = analyzerEventService.countDepartmentAnalyzerEventsByAnalyzer(fromDate, toDate, daIds);

        for (DepartmentMachine da : departmentAnalyzers) {
            Machine current = da.getMachine();
            Long currentId = current == null ? null : current.getId();
            // Counts by analyzer ID. An event with no analyzer goes to the current analyzer.
            Map<Long, Map<AnalyzerConsumptionUsageType, Long>> byAnalyzer = new LinkedHashMap<>();
            if (currentId != null && byMachineId.containsKey(currentId)) {
                byAnalyzer.put(currentId, new HashMap<>());
            }
            Map<Long, Map<AnalyzerConsumptionUsageType, Long>> daCounts = counts.get(da.getId());
            if (daCounts != null) {
                for (Map.Entry<Long, Map<AnalyzerConsumptionUsageType, Long>> e : daCounts.entrySet()) {
                    Long analyzerId = e.getKey() == null ? currentId : e.getKey();
                    if (analyzerId == null) {
                        continue;
                    }
                    Map<AnalyzerConsumptionUsageType, Long> target = byAnalyzer.computeIfAbsent(analyzerId, k -> new HashMap<>());
                    for (Map.Entry<AnalyzerConsumptionUsageType, Long> c : e.getValue().entrySet()) {
                        target.merge(c.getKey(), c.getValue(), Long::sum);
                    }
                }
            }
            for (Map.Entry<Long, Map<AnalyzerConsumptionUsageType, Long>> e : byAnalyzer.entrySet()) {
                Machine analyzer = e.getKey().equals(currentId) ? current : machineFacade.find(e.getKey());
                if (analyzer == null) {
                    continue;
                }
                AnalyzerConsumptionAnalysisRow row = new AnalyzerConsumptionAnalysisRow(da);
                row.setAnalyzer(analyzer);
                List<AnalyzerConsumption> recipe = byMachineId.get(analyzer.getId());
                if (recipe != null) {
                    for (AnalyzerConsumption ac : recipe) {
                        row.addQuantity(ac.getUsageType(), toQuantity(ac.getReagent() == null ? null : ac.getReagent().getId(),
                                ac.getReagent() == null ? null : ac.getReagent().getName(),
                                ac.getUnit() == null ? null : ac.getUnit().getName(), ac.getQuantity()));
                    }
                }
                Map<AnalyzerConsumptionUsageType, Long> c = e.getValue();
                row.setStartupCount(countOf(c, AnalyzerConsumptionUsageType.STARTUP));
                row.setMaintenanceCount(countOf(c, AnalyzerConsumptionUsageType.MAINTENANCE));
                row.setBlankCount(countOf(c, AnalyzerConsumptionUsageType.BLANK));
                row.setWashCount(countOf(c, AnalyzerConsumptionUsageType.WASH));
                row.setShutdownCount(countOf(c, AnalyzerConsumptionUsageType.SHUTDOWN));
                analyzerRows.add(row);
            }
        }
    }

    private long countOf(Map<AnalyzerConsumptionUsageType, Long> counts, AnalyzerConsumptionUsageType type) {
        if (counts == null) {
            return 0L;
        }
        Long c = counts.get(type);
        return c == null ? 0L : c;
    }

    private void buildInvestigationRows() {
        investigationRows = new ArrayList<>();
        String jpql = "select ic from InvestigationConsumption ic "
                + "where ic.retired = false and ic.investigation is not null and ic.usageType is not null "
                + "and ic.investigation.retired = false ";
        Map<String, Object> params = new HashMap<>();
        if (itemDepartment != null && itemDepartment.getId() != null) {
            jpql += "and ic.investigation.department.id = :depId ";
            params.put("depId", itemDepartment.getId());
        }
        jpql += "order by ic.investigation.name, ic.id";
        List<InvestigationConsumption> list = investigationConsumptionFacade.findByJpql(jpql, params);
        Map<Long, InvestigationConsumptionAnalysisRow> byId = new LinkedHashMap<>();
        for (InvestigationConsumption ic : list) {
            Investigation ix = ic.getInvestigation();
            InvestigationConsumptionAnalysisRow row = byId.get(ix.getId());
            if (row == null) {
                row = new InvestigationConsumptionAnalysisRow(ix, ix.getMachine());
                byId.put(ix.getId(), row);
            }
            if (ic.getReagent() == null) {
                continue;
            }
            row.addQuantity(ic.getUsageType(), toQuantity(ic.getReagent().getId(), ic.getReagent().getName(),
                    ic.getUnit() == null ? null : ic.getUnit().getName(), ic.getQuantity()));
        }
        investigationRows.addAll(byId.values());
    }

    private ReagentQuantity toQuantity(Long reagentId, String reagentName, String unitName, Double quantity) {
        return new ReagentQuantity(reagentId, reagentName, unitName, quantity);
    }

    private void fillPatientTestCounts() {
        for (InvestigationConsumptionAnalysisRow r : investigationRows) {
            r.setPatientTestCount(0L);
        }
        if (investigationRows.isEmpty()) {
            return;
        }
        List<Long> ixIds = new ArrayList<>();
        Map<Long, InvestigationConsumptionAnalysisRow> byId = new HashMap<>();
        for (InvestigationConsumptionAnalysisRow r : investigationRows) {
            ixIds.add(r.getInvestigation().getId());
            byId.put(r.getInvestigation().getId(), r);
        }

        Map<String, Object> m = new HashMap<>();
        m.put("ixIds", ixIds);
        m.put("billClass", BilledBill.class);
        m.put("bts", Arrays.asList(BillType.OpdBill, BillType.LabBill, BillType.InwardBill, BillType.CollectingCentreBill));
        m.put("fd", fromDate);
        m.put("td", toDate);

        String billRules = "and type(bi.bill) = :billClass "
                + "and bi.bill.billType in :bts "
                + "and bi.retired = false "
                + "and bi.bill.retired = false "
                + "and bi.bill.cancelled = false "
                + "and (bi.refunded is null or bi.refunded = false) ";

        List<Object[]> result;
        if (dateType == ConsumptionCountDateType.REPORT_CREATED_DATE
                || dateType == ConsumptionCountDateType.REPORT_APPROVED_DATE) {
            boolean approved = dateType == ConsumptionCountDateType.REPORT_APPROVED_DATE;
            String jpql = "select pi.investigation.id, count(distinct pi.id) "
                    + "from PatientReport pr join pr.patientInvestigation pi join pi.billItem bi "
                    + "where pi.investigation.id in :ixIds "
                    + "and pr.retired = false and (pr.cancelled is null or pr.cancelled = false) "
                    + "and pi.retired = false and (pi.cancelled is null or pi.cancelled = false) "
                    + billRules
                    + (approved ? "and pr.approved = true and pr.approveAt between :fd and :td "
                            : "and pr.createdAt between :fd and :td ")
                    + "group by pi.investigation.id";
            result = patientReportFacade.findObjectsArrayByJpql(jpql, m, TemporalType.TIMESTAMP);
        } else {
            // Count patient investigations, not bill items: a test billed in a package
            // has the package as its bill item, but its own investigation here.
            String jpql = "select pi.investigation.id, count(distinct pi.id) "
                    + "from PatientInvestigation pi join pi.billItem bi "
                    + "where pi.investigation.id in :ixIds "
                    + "and pi.retired = false and (pi.cancelled is null or pi.cancelled = false) "
                    + billRules
                    + "and bi.bill.createdAt between :fd and :td "
                    + "group by pi.investigation.id";
            result = patientInvestigationFacade.findObjectsArrayByJpql(jpql, m, TemporalType.TIMESTAMP);
        }
        for (Object[] o : result) {
            InvestigationConsumptionAnalysisRow r = byId.get((Long) o[0]);
            if (r != null) {
                r.setPatientTestCount(((Number) o[1]).longValue());
            }
        }
    }

    private void rebuildReagentSummary() {
        Map<String, ReagentConsumptionSummaryRow> map = new LinkedHashMap<>();
        for (AnalyzerConsumptionAnalysisRow r : analyzerRows) {
            for (ReagentQuantity rq : r.getConsumedItems()) {
                summaryRow(map, rq).setAnalyzerQuantity(summaryRow(map, rq).getAnalyzerQuantity() + nz(rq.getQuantity()));
            }
        }
        for (InvestigationConsumptionAnalysisRow r : investigationRows) {
            for (ReagentQuantity rq : r.getConsumedItems()) {
                summaryRow(map, rq).setInvestigationQuantity(summaryRow(map, rq).getInvestigationQuantity() + nz(rq.getQuantity()));
            }
        }
        List<ReagentConsumptionSummaryRow> list = new ArrayList<>(map.values());
        list.sort(Comparator.comparing((ReagentConsumptionSummaryRow x) -> x.getReagentName() == null ? "" : x.getReagentName().toLowerCase())
                .thenComparing(x -> x.getUnitName() == null ? "" : x.getUnitName()));
        reagentSummaryRows = list;
    }

    private ReagentConsumptionSummaryRow summaryRow(Map<String, ReagentConsumptionSummaryRow> map, ReagentQuantity rq) {
        String unit = rq.getUnitName() == null ? "" : rq.getUnitName().trim();
        String key = rq.getReagentId() + "|" + unit;
        ReagentConsumptionSummaryRow row = map.get(key);
        if (row == null) {
            row = new ReagentConsumptionSummaryRow(rq.getReagentId(), rq.getReagentName(), unit);
            map.put(key, row);
        }
        return row;
    }

    // ------------------------------------------------------------------ helpers

    private static double nz(Double d) {
        return d == null ? 0.0 : d;
    }

    private static long nz(Long l) {
        return l == null ? 0L : l;
    }

    private static String csv(String s) {
        if (s == null) {
            return "";
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    // ------------------------------------------------------------------ getters for the page

    public ConsumptionCountDateType[] getDateTypes() {
        return ConsumptionCountDateType.values();
    }

    public List<AnalyzerConsumptionAnalysisRow> getAnalyzerRows() {
        return analyzerRows;
    }

    public List<InvestigationConsumptionAnalysisRow> getInvestigationRows() {
        return investigationRows;
    }

    public List<InvestigationConsumptionAnalysisRow> getFilteredInvestigationRows() {
        String search = investigationSearch == null ? "" : investigationSearch.trim().toLowerCase();
        List<InvestigationConsumptionAnalysisRow> out = new ArrayList<>();
        for (InvestigationConsumptionAnalysisRow r : investigationRows) {
            if (analyzerFilter != null) {
                if (r.getAnalyzer() == null || !analyzerFilter.getId().equals(r.getAnalyzer().getId())) {
                    continue;
                }
            }
            if (!search.isEmpty() && !r.getInvestigationName().toLowerCase().contains(search)) {
                continue;
            }
            out.add(r);
        }
        return out;
    }

    public List<ReagentConsumptionSummaryRow> getReagentSummaryRows() {
        return reagentSummaryRows;
    }

    public List<Machine> getInvestigationAnalyzers() {
        Map<Long, Machine> map = new LinkedHashMap<>();
        for (InvestigationConsumptionAnalysisRow r : investigationRows) {
            if (r.getAnalyzer() != null) {
                map.put(r.getAnalyzer().getId(), r.getAnalyzer());
            }
        }
        List<Machine> list = new ArrayList<>(map.values());
        list.sort(Comparator.comparing(x -> x.getName() == null ? "" : x.getName().toLowerCase()));
        return list;
    }

    public String getProcessedRangeDisplay() {
        if (processedFromDate == null || processedToDate == null) {
            return "";
        }
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
        return f.format(processedFromDate) + " → " + f.format(processedToDate);
    }

    // cards

    public String getAnalyzerConsumptionDisplay() {
        return analyzerConsumptionTotals().toDisplay();
    }

    public String getInvestigationConsumptionDisplay() {
        return investigationConsumptionTotals(investigationRows).toDisplay();
    }

    public String getGrandTotalDisplay() {
        UnitQuantityTotals t = analyzerConsumptionTotals();
        t.addAll(investigationConsumptionTotals(investigationRows));
        return t.toDisplay();
    }

    public long getTotalPatientTests() {
        long s = 0;
        for (InvestigationConsumptionAnalysisRow r : investigationRows) {
            s += nz(r.getPatientTestCount());
        }
        return s;
    }

    public long getTotalTestRuns() {
        long s = 0;
        for (InvestigationConsumptionAnalysisRow r : investigationRows) {
            s += r.getTotalTests();
        }
        return s;
    }

    public double getNonPatientOverheadPercent() {
        long all = getTotalTestRuns();
        if (all == 0) {
            return 0.0;
        }
        return (all - getTotalPatientTests()) * 100.0 / all;
    }

    private UnitQuantityTotals analyzerConsumptionTotals() {
        UnitQuantityTotals t = new UnitQuantityTotals();
        for (AnalyzerConsumptionAnalysisRow r : analyzerRows) {
            t.addAll(r.getTotalConsumption());
        }
        return t;
    }

    private UnitQuantityTotals investigationConsumptionTotals(List<InvestigationConsumptionAnalysisRow> rows) {
        UnitQuantityTotals t = new UnitQuantityTotals();
        for (InvestigationConsumptionAnalysisRow r : rows) {
            t.addAll(r.getConsumption());
        }
        return t;
    }

    // analyzer footer

    public long getTotalStartup() {
        return sumAnalyzer(AnalyzerConsumptionUsageType.STARTUP);
    }

    public long getTotalMaintenance() {
        return sumAnalyzer(AnalyzerConsumptionUsageType.MAINTENANCE);
    }

    public long getTotalAnalyzerBlank() {
        return sumAnalyzer(AnalyzerConsumptionUsageType.BLANK);
    }

    public long getTotalWash() {
        return sumAnalyzer(AnalyzerConsumptionUsageType.WASH);
    }

    public long getTotalShutdown() {
        return sumAnalyzer(AnalyzerConsumptionUsageType.SHUTDOWN);
    }

    public long getTotalTasks() {
        long s = 0;
        for (AnalyzerConsumptionAnalysisRow r : analyzerRows) {
            s += r.getTotalTasks();
        }
        return s;
    }

    private long sumAnalyzer(AnalyzerConsumptionUsageType type) {
        long s = 0;
        for (AnalyzerConsumptionAnalysisRow r : analyzerRows) {
            s += r.getCount(type);
        }
        return s;
    }

    // investigation footer (filtered rows)

    public long getTotalPatientTestFiltered() {
        return sumInvestigation(InvestigationConsumptionUsageType.PATIENT_TEST);
    }

    public long getTotalQcFiltered() {
        return sumInvestigation(InvestigationConsumptionUsageType.QC);
    }

    public long getTotalRepeatFiltered() {
        return sumInvestigation(InvestigationConsumptionUsageType.REPEAT);
    }

    public long getTotalDilutionFiltered() {
        return sumInvestigation(InvestigationConsumptionUsageType.DILUTION);
    }

    public long getTotalCalibrationFiltered() {
        return sumInvestigation(InvestigationConsumptionUsageType.CALIBRATION);
    }

    public long getTotalInvestigationBlankFiltered() {
        return sumInvestigation(InvestigationConsumptionUsageType.BLANK);
    }

    public long getTotalTestsFiltered() {
        long s = 0;
        for (InvestigationConsumptionAnalysisRow r : getFilteredInvestigationRows()) {
            s += r.getTotalTests();
        }
        return s;
    }

    public String getInvestigationConsumptionFilteredDisplay() {
        return investigationConsumptionTotals(getFilteredInvestigationRows()).toDisplay();
    }

    private long sumInvestigation(InvestigationConsumptionUsageType type) {
        long s = 0;
        for (InvestigationConsumptionAnalysisRow r : getFilteredInvestigationRows()) {
            s += r.getCount(type);
        }
        return s;
    }

    // ------------------------------------------------------------------ plain getters and setters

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

    public ConsumptionCountDateType getDateType() {
        return dateType;
    }

    public void setDateType(ConsumptionCountDateType dateType) {
        this.dateType = dateType;
    }

    public Machine getAnalyzerFilter() {
        return analyzerFilter;
    }

    public void setAnalyzerFilter(Machine analyzerFilter) {
        this.analyzerFilter = analyzerFilter;
    }

    public String getInvestigationSearch() {
        return investigationSearch;
    }

    public void setInvestigationSearch(String investigationSearch) {
        this.investigationSearch = investigationSearch;
    }

    public Department getItemDepartment() {
        return itemDepartment;
    }

    public void setItemDepartment(Department itemDepartment) {
        this.itemDepartment = itemDepartment;
    }

    public boolean isProcessed() {
        return processed;
    }
}
