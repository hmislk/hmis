package com.divudi.bean.report;

import com.divudi.core.data.dataStructure.LabTestsByIndividualGroup;
import com.divudi.core.data.dataStructure.LabTestsByIndividualRow;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import java.io.OutputStream;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.context.FacesContext;
import javax.inject.Named;
import javax.persistence.TemporalType;
import javax.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Controller for the "Number of Tests Done by Individuals (MLT)" report.
 * Counts lab tests (patient investigations) per user, either by the user who
 * entered the results or by the user who approved the report.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Named
@SessionScoped
public class LabTestsByIndividualReportController implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final String COUNT_BY_DATA_ENTRY = "DATA_ENTRY";
    public static final String COUNT_BY_APPROVED = "APPROVED";
    public static final String REPORT_TYPE_SUMMARY = "SUMMARY";
    public static final String REPORT_TYPE_BY_TEST = "BY_TEST";

    @EJB
    private PatientInvestigationFacade patientInvestigationFacade;

    private Date fromDate;
    private Date toDate;
    private String countBy = COUNT_BY_DATA_ENTRY;
    private String reportType = REPORT_TYPE_SUMMARY;
    private Institution institution;
    private Institution site;
    private Department department;

    private List<LabTestsByIndividualRow> rows;
    private Long totalCount;
    // Filters used for the rows on screen; the header and Excel use these,
    // not the live filter fields, so they always match the rows.
    private String processedCountBy;
    private String processedReportType;
    private Date processedFromDate;
    private Date processedToDate;
    private Institution processedInstitution;
    private Institution processedSite;
    private Department processedDepartment;
    // Rows grouped per staff member, highest total first.
    private List<LabTestsByIndividualGroup> groups;
    private Date processedAt;

    public LabTestsByIndividualReportController() {
    }

    public String navigateToReport() {
        rows = null;
        groups = null;
        totalCount = null;
        return "/reports/lab/tests_done_by_individuals?faces-redirect=true";
    }

    public void processReport() {
        rows = new ArrayList<>();
        groups = new ArrayList<>();
        totalCount = 0L;

        // Take one copy of the filters. The query and the processed header
        // both use this copy, so they always match.
        final Date fd = getFromDate();
        final Date td = getToDate();
        final String cb = countBy;
        final String rt = reportType;
        final Institution ins = institution;
        final Institution st = site;
        final Department dept = department;

        if (fd == null || td == null) {
            JsfUtil.addErrorMessage("Please select the From and To dates.");
            return;
        }
        if (fd.after(td)) {
            JsfUtil.addErrorMessage("The From date must be before the To date.");
            return;
        }

        boolean approved = COUNT_BY_APPROVED.equals(cb);
        boolean byTest = REPORT_TYPE_BY_TEST.equals(rt);

        String userPath = approved ? "pi.approveUser" : "pi.dataEntryUser";
        String flagPath = approved ? "pi.approved" : "pi.dataEntered";
        String datePath = approved ? "pi.approveAt" : "pi.dataEntryAt";
        String deptPath = approved ? "pi.approveDepartment" : "pi.dataEntryDepartment";

        Map<String, Object> m = new HashMap<>();
        StringBuilder jpql = new StringBuilder();
        jpql.append("SELECT new com.divudi.core.data.dataStructure.LabTestsByIndividualRow(");
        jpql.append("u.id, u.name, p.name");
        if (byTest) {
            jpql.append(", ix.code, ix.name");
        }
        jpql.append(", count(pi.id)) ");
        jpql.append("FROM PatientInvestigation pi ");
        jpql.append("JOIN ").append(userPath).append(" u ");
        jpql.append("LEFT JOIN u.webUserPerson p ");
        jpql.append("LEFT JOIN pi.billItem bi ");
        jpql.append("LEFT JOIN bi.bill b ");
        if (byTest) {
            jpql.append("LEFT JOIN pi.investigation ix ");
        }
        jpql.append("WHERE pi.retired = false ");
        jpql.append("AND (pi.cancelled is null or pi.cancelled = false) ");
        // A cancelled bill does not mark its investigations cancelled.
        jpql.append("AND (b is null or b.cancelled = false) ");
        jpql.append("AND ").append(flagPath).append(" = true ");
        jpql.append("AND ").append(datePath).append(" between :fd and :td ");
        if (dept != null) {
            jpql.append("AND ").append(deptPath).append(" = :dept ");
            m.put("dept", dept);
        }
        if (ins != null) {
            jpql.append("AND ").append(deptPath).append(".institution = :ins ");
            m.put("ins", ins);
        }
        if (st != null) {
            jpql.append("AND ").append(deptPath).append(".site = :site ");
            m.put("site", st);
        }
        jpql.append("GROUP BY u.id, u.name, p.name");
        if (byTest) {
            jpql.append(", ix.code, ix.name");
        }

        m.put("fd", fd);
        m.put("td", td);

        List<LabTestsByIndividualRow> result = (List<LabTestsByIndividualRow>) (List<?>) patientInvestigationFacade
                .findLightsByJpql(jpql.toString(), m, TemporalType.TIMESTAMP);
        rows = result == null ? new ArrayList<>() : new ArrayList<>(result);

        Comparator<LabTestsByIndividualRow> byUser = Comparator.comparing(
                r -> displayName(r).toLowerCase());
        if (byTest) {
            rows.sort(byUser.thenComparing(r -> r.getTestName() == null ? "" : r.getTestName().toLowerCase()));
        } else {
            rows.sort(Comparator.comparing((LabTestsByIndividualRow r) -> r.getCount() == null ? 0L : r.getCount())
                    .reversed().thenComparing(byUser));
        }

        for (LabTestsByIndividualRow r : rows) {
            if (r.getCount() != null) {
                totalCount += r.getCount();
            }
        }
        buildGroups(byTest);

        processedCountBy = cb;
        processedReportType = rt;
        processedFromDate = fd;
        processedToDate = td;
        processedInstitution = ins;
        processedSite = st;
        processedDepartment = dept;
        processedAt = new Date();
    }

    private void buildGroups(boolean byTest) {
        Map<Long, LabTestsByIndividualGroup> map = new LinkedHashMap<>();
        for (LabTestsByIndividualRow r : rows) {
            LabTestsByIndividualGroup g = map.computeIfAbsent(r.getUserId(),
                    id -> new LabTestsByIndividualGroup(id, r.getUserName(), r.getStaffName()));
            g.addToTotal(r.getCount());
            if (byTest) {
                g.getTests().add(r);
            }
        }
        groups = new ArrayList<>(map.values());
        groups.sort(Comparator.comparingLong(LabTestsByIndividualGroup::getTotal).reversed()
                .thenComparing(g -> g.getDisplayName().toLowerCase()));
        for (LabTestsByIndividualGroup g : groups) {
            g.getTests().sort(Comparator.comparing((LabTestsByIndividualRow r) -> r.getCount() == null ? 0L : r.getCount())
                    .reversed().thenComparing(r -> r.getTestName() == null ? "" : r.getTestName().toLowerCase()));
        }
        int rank = 0;
        long previousTotal = -1;
        for (int i = 0; i < groups.size(); i++) {
            LabTestsByIndividualGroup g = groups.get(i);
            // Equal totals share a rank (1, 2, 2, 4).
            if (g.getTotal() != previousTotal) {
                rank = i + 1;
                previousTotal = g.getTotal();
            }
            g.setRank(rank);
            g.setSharePercent(totalCount == null || totalCount == 0 ? 0 : g.getTotal() * 100.0 / totalCount);
        }
    }

    public int getStaffCount() {
        return groups == null ? 0 : groups.size();
    }

    public double getAveragePerStaff() {
        if (groups == null || groups.isEmpty() || totalCount == null) {
            return 0;
        }
        return (double) totalCount / groups.size();
    }


    private String displayName(LabTestsByIndividualRow r) {
        if (r.getStaffName() != null && !r.getStaffName().trim().isEmpty()) {
            return r.getStaffName();
        }
        return r.getUserName() == null ? "" : r.getUserName();
    }

    public String getCountByLabel() {
        return COUNT_BY_APPROVED.equals(processedCountBy) ? "Approved By" : "Data Entered By";
    }

    public boolean isByTestView() {
        return REPORT_TYPE_BY_TEST.equals(processedReportType);
    }

    public void downloadExcel() {
        if (rows == null || rows.isEmpty()) {
            JsfUtil.addErrorMessage("No data to download. Click Process first.");
            return;
        }

        FacesContext facesContext = FacesContext.getCurrentInstance();
        HttpServletResponse response
                = (HttpServletResponse) facesContext.getExternalContext().getResponse();
        boolean byTestView = isByTestView();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");

        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            XSSFSheet sheet = workbook.createSheet("Tests by Individual");
            final int colCount = byTestView ? 6 : 4;

            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            CellStyle titleStyle = workbook.createCellStyle();
            titleStyle.setFont(titleFont);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);

            CellStyle subtitleStyle = workbook.createCellStyle();
            subtitleStyle.setAlignment(HorizontalAlignment.CENTER);

            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_50_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);

            Font boldFont = workbook.createFont();
            boldFont.setBold(true);
            CellStyle totalStyle = workbook.createCellStyle();
            totalStyle.setFont(boldFont);

            int rowIdx = 0;
            Row title = sheet.createRow(rowIdx++);
            Cell titleCell = title.createCell(0);
            titleCell.setCellValue("Number of Tests Done by Individuals (MLT)");
            titleCell.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, colCount - 1));

            Row subtitle = sheet.createRow(rowIdx++);
            Cell subtitleCell = subtitle.createCell(0);
            subtitleCell.setCellValue("Count By: " + getCountByLabel()
                    + "   From: " + sdf.format(processedFromDate) + "   To: " + sdf.format(processedToDate)
                    + (processedInstitution != null ? "   Institution: " + processedInstitution.getName() : "")
                    + (processedSite != null ? "   Site: " + processedSite.getName() : "")
                    + (processedDepartment != null ? "   Department: " + processedDepartment.getName() : ""));
            subtitleCell.setCellStyle(subtitleStyle);
            sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, colCount - 1));
            rowIdx++;

            List<String> headers = new ArrayList<>();
            headers.add(byTestView ? "No" : "Rank");
            headers.add("Staff Name");
            headers.add("User Name");
            if (byTestView) {
                headers.add("Test Code");
                headers.add("Test");
            }
            headers.add("Test Count");
            Row header = sheet.createRow(rowIdx++);
            for (int i = 0; i < headers.size(); i++) {
                Cell c = header.createCell(i);
                c.setCellValue(headers.get(i));
                c.setCellStyle(headerStyle);
            }

            int no = 1;
            for (LabTestsByIndividualGroup g : groups) {
                List<LabTestsByIndividualRow> lines = byTestView ? g.getTests() : null;
                if (lines == null || lines.isEmpty()) {
                    Row row = sheet.createRow(rowIdx++);
                    // Summary rows show the shared rank, as on the screen.
                    row.createCell(0).setCellValue(byTestView ? no++ : g.getRank());
                    row.createCell(1).setCellValue(g.getStaffName() == null ? "" : g.getStaffName());
                    row.createCell(2).setCellValue(g.getUserName() == null ? "" : g.getUserName());
                    row.createCell(colCount - 1).setCellValue(g.getTotal());
                    continue;
                }
                for (LabTestsByIndividualRow r : lines) {
                    Row row = sheet.createRow(rowIdx++);
                    row.createCell(0).setCellValue(no++);
                    row.createCell(1).setCellValue(g.getStaffName() == null ? "" : g.getStaffName());
                    row.createCell(2).setCellValue(g.getUserName() == null ? "" : g.getUserName());
                    row.createCell(3).setCellValue(r.getTestCode() == null ? "" : r.getTestCode());
                    row.createCell(4).setCellValue(r.getTestDisplayName());
                    row.createCell(5).setCellValue(r.getCount() == null ? 0 : r.getCount());
                }
                Row sub = sheet.createRow(rowIdx++);
                Cell subLabel = sub.createCell(4);
                subLabel.setCellValue("Subtotal - " + g.getDisplayName());
                subLabel.setCellStyle(totalStyle);
                Cell subValue = sub.createCell(5);
                subValue.setCellValue(g.getTotal());
                subValue.setCellStyle(totalStyle);
            }

            Row total = sheet.createRow(rowIdx);
            Cell totalLabel = total.createCell(colCount - 2);
            totalLabel.setCellValue("Total");
            totalLabel.setCellStyle(totalStyle);
            Cell totalValue = total.createCell(colCount - 1);
            totalValue.setCellValue(totalCount == null ? 0 : totalCount);
            totalValue.setCellStyle(totalStyle);

            for (int i = 0; i < colCount; i++) {
                sheet.autoSizeColumn(i);
            }

            String filename = "Tests_Done_By_Individuals_"
                    + new SimpleDateFormat("yyyyMMdd_HHmm").format(new Date()) + ".xlsx";
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename=" + filename);
            try (OutputStream out = response.getOutputStream()) {
                workbook.write(out);
            }
            facesContext.responseComplete();
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Could not create the Excel file.");
        }
    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay();
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay();
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public String getCountBy() {
        return countBy;
    }

    public void setCountBy(String countBy) {
        this.countBy = countBy;
    }

    public String getReportType() {
        return reportType;
    }

    public void setReportType(String reportType) {
        this.reportType = reportType;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public Institution getSite() {
        return site;
    }

    public void setSite(Institution site) {
        this.site = site;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public List<LabTestsByIndividualGroup> getGroups() {
        return groups;
    }

    public Date getProcessedFromDate() {
        return processedFromDate;
    }

    public Date getProcessedToDate() {
        return processedToDate;
    }

    public Institution getProcessedInstitution() {
        return processedInstitution;
    }

    public Institution getProcessedSite() {
        return processedSite;
    }

    public Department getProcessedDepartment() {
        return processedDepartment;
    }

    public Date getProcessedAt() {
        return processedAt;
    }

    public List<LabTestsByIndividualRow> getRows() {
        return rows;
    }

    public Long getTotalCount() {
        return totalCount;
    }
}
