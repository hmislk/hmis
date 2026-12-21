package com.divudi.bean.opd;

import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.dto.OpdTechnicianChargeGroupDTO;
import com.divudi.core.data.dto.OpdTechnicianChargeRowDTO;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Staff;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.faces.context.FacesContext;
import javax.inject.Named;
import javax.persistence.TemporalType;
import javax.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * OPD Technician Charge Report (issue #26817): the staff-type fees of OPD bills whose
 * staff speciality is TECHNICIAN, grouped by technician with a subtotal per technician
 * and a grand total. Fees on the same service items with no staff selected are shown
 * as one "Unassigned" group. Cancellations and refunds are negative lines.
 * Amount = BillFee.feeValue (net of discount, without VAT).
 */
@Named
@SessionScoped
public class OpdTechnicianChargeReportController implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Speciality name that marks a technician (compared trimmed and upper-case). */
    private static final String TECHNICIAN_SPECIALITY = "TECHNICIAN";

    @EJB
    private BillFacade billFacade;
    @EJB
    private DepartmentFacade departmentFacade;
    @Inject
    private SessionController sessionController;

    private Date fromDate;
    private Date toDate;
    private Institution institution;
    private Institution site;
    private Department department;
    private Staff technician;

    private List<OpdTechnicianChargeGroupDTO> groups = new ArrayList<>();
    private double grandTotal;
    private boolean processed;
    private String filterSummary = "";

    public String navigateToTechnicianChargeReport() {
        Date today = new Date();
        fromDate = CommonFunctions.getStartOfDay(today);
        toDate = CommonFunctions.getEndOfDay(today);
        institution = null;
        site = null;
        // Default department is the user's own department; it can be changed, and empty means all.
        department = sessionController.getDepartment();
        technician = null;
        filterSummary = "";
        groups = new ArrayList<>();
        grandTotal = 0;
        processed = false;
        return "/opd/analytics/opd_technician_charge_report?faces-redirect=true";
    }

    public void clearTechnician() {
        technician = null;
    }

    public void clearDepartment() {
        department = null;
    }

    public void processReport() {
        groups = new ArrayList<>();
        grandTotal = 0;
        processed = false;
        if (fromDate == null || toDate == null) {
            JsfUtil.addErrorMessage("Select From Date and To Date");
            return;
        }
        try {
            List<OpdTechnicianChargeRowDTO> rows = fetchRows();
            double total = 0;
            Map<Long, OpdTechnicianChargeGroupDTO> byStaff = new LinkedHashMap<>();
            OpdTechnicianChargeGroupDTO unassigned = null;
            for (OpdTechnicianChargeRowDTO row : rows) {
                OpdTechnicianChargeGroupDTO g;
                if (row.getStaffId() == null) {
                    if (unassigned == null) {
                        unassigned = new OpdTechnicianChargeGroupDTO(row.getTechnicianName());
                    }
                    g = unassigned;
                } else {
                    g = byStaff.get(row.getStaffId());
                    if (g == null) {
                        g = new OpdTechnicianChargeGroupDTO(row.getTechnicianName());
                        byStaff.put(row.getStaffId(), g);
                    }
                }
                g.add(row);
                total += row.getFeeValue();
            }
            List<OpdTechnicianChargeGroupDTO> newGroups = new ArrayList<>(byStaff.values());
            if (unassigned != null) {
                newGroups.add(unassigned);
            }
            // Publish groups and total together, only after the whole run worked.
            groups = newGroups;
            grandTotal = total;
            filterSummary = buildFilterSummary();
            processed = true;
        } catch (Exception e) {
            Logger.getLogger(OpdTechnicianChargeReportController.class.getName()).log(Level.SEVERE, "Error loading OPD technician charge report", e);
            JsfUtil.addErrorMessage("Error loading OPD technician charge report data");
        }
    }

    /**
     * OPD sale bills with their cancellations and refunds. A pre-bill sent to the cashier
     * (OPD_BILL_TO_COLLECT_PAYMENT_AT_CASHIER) is not a sale: when the cashier settles it, a
     * settlement bill (OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER) is saved with its own copy of the
     * bill items and bill fees. The settlement bill is counted and the pre-bill is not, so each
     * sale counts once. A cancellation or refund of a settled sale points to the settlement bill.
     */
    private List<BillTypeAtomic> opdBillTypes() {
        List<BillTypeAtomic> bts = new ArrayList<>();
        bts.add(BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
        bts.add(BillTypeAtomic.OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER);
        bts.add(BillTypeAtomic.OPD_BILL_CANCELLATION);
        bts.add(BillTypeAtomic.OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION);
        bts.add(BillTypeAtomic.OPD_BILL_REFUND);
        bts.add(BillTypeAtomic.PACKAGE_OPD_BILL_WITH_PAYMENT);
        bts.add(BillTypeAtomic.PACKAGE_OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER);
        bts.add(BillTypeAtomic.PACKAGE_OPD_BILL_CANCELLATION);
        bts.add(BillTypeAtomic.PACKAGE_OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION);
        bts.add(BillTypeAtomic.PACKAGE_OPD_BILL_REFUND);
        return bts;
    }

    /** Cancellations made while cancelling a batch bill: the sale is the bill in referenceBill. */
    private List<BillTypeAtomic> batchCancellationTypes() {
        List<BillTypeAtomic> bts = new ArrayList<>();
        bts.add(BillTypeAtomic.OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION);
        bts.add(BillTypeAtomic.PACKAGE_OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION);
        return bts;
    }

    /** Single-bill cancellations and refunds: the sale is the bill in billedBill (or referenceBill). */
    private List<BillTypeAtomic> otherReversalTypes() {
        List<BillTypeAtomic> bts = new ArrayList<>();
        bts.add(BillTypeAtomic.OPD_BILL_CANCELLATION);
        bts.add(BillTypeAtomic.OPD_BILL_REFUND);
        bts.add(BillTypeAtomic.PACKAGE_OPD_BILL_CANCELLATION);
        bts.add(BillTypeAtomic.PACKAGE_OPD_BILL_REFUND);
        return bts;
    }

    /** "(b.billTypeAtomic = :p0 OR ...)": EclipseLink does not parse IN :list inside a CASE WHEN. */
    private String typeTest(List<BillTypeAtomic> types, String prefix, Map<String, Object> params) {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < types.size(); i++) {
            String p = prefix + i;
            params.put(p, types.get(i));
            sb.append(i > 0 ? " OR " : "").append("b.billTypeAtomic = :").append(p);
        }
        return sb.append(")").toString();
    }

    /** Ids of the departments of the chosen institution and site (retired ones too, for old bills). */
    private List<Long> scopeDepartmentIds() {
        Map<String, Object> m = new HashMap<>();
        String jpql = "SELECT d FROM Department d WHERE 1 = 1 ";
        if (institution != null) {
            m.put("ins", institution);
            jpql += "AND d.institution = :ins ";
        }
        if (site != null) {
            m.put("site", site);
            jpql += "AND d.site = :site ";
        }
        List<Department> deps = departmentFacade.findByJpql(jpql, m);
        List<Long> ids = new ArrayList<>();
        if (deps != null) {
            for (Department d : deps) {
                ids.add(d.getId());
            }
        }
        if (ids.isEmpty()) {
            ids.add(-1L);
        }
        return ids;
    }

    private List<OpdTechnicianChargeRowDTO> fetchRows() {
        Map<String, Object> params = new HashMap<>();
        params.put("bts", opdBillTypes());
        String batchRev = typeTest(batchCancellationTypes(), "batchRev", params);
        String otherRev = typeTest(otherReversalTypes(), "otherRev", params);
        params.put("staffFeeType", FeeType.Staff);
        params.put("tech", TECHNICIAN_SPECIALITY);

        // Fee values are already stored negative on cancellation and refund bills, so they are
        // summed as they are. Rule: a staff-type fee counts when its staff, its own speciality or
        // the fee's speciality is TECHNICIAN. A staff-type fee with no staff selected counts as
        // "Unassigned" when its service item has a TECHNICIAN staff fee defined and the fee is not
        // defined for another speciality.
        String jpql = "SELECT new com.divudi.core.data.dto.OpdTechnicianChargeRowDTO("
                + "st.id, "
                + "per.name, "
                + "per.title, "
                + "b.createdAt, "
                + "COALESCE(b.deptId, b.insId, ''), "
                + "CASE WHEN TYPE(b) = CancelledBill THEN 'Cancelled' "
                + "WHEN TYPE(b) = RefundBill THEN 'Returned' ELSE 'Fee' END, "
                + "CASE WHEN " + batchRev + " THEN COALESCE(rbd.name, bd.name, '') "
                + "WHEN " + otherRev + " THEN COALESCE(obd.name, rbd.name, bd.name, '') "
                + "ELSE COALESCE(bd.name, '') END, "
                + "COALESCE(it.name, ''), "
                + "bf.feeValue) "
                + "FROM BillFee bf "
                + "JOIN bf.bill b "
                + "JOIN bf.fee fe "
                + "LEFT JOIN b.department bd "
                + "LEFT JOIN b.referenceBill rb "
                + "LEFT JOIN rb.department rbd "
                + "LEFT JOIN b.billedBill ob "
                + "LEFT JOIN ob.department obd "
                + "LEFT JOIN bf.billItem bi "
                + "LEFT JOIN bi.item it "
                + "LEFT JOIN bf.staff st "
                + "LEFT JOIN st.person per "
                + "LEFT JOIN st.speciality ssp "
                + "LEFT JOIN bf.speciality bsp "
                + "LEFT JOIN fe.speciality fsp "
                + "WHERE bf.retired = false "
                + "AND b.retired = false "
                + "AND b.billTypeAtomic IN :bts "
                + "AND fe.feeType = :staffFeeType "
                + "AND ("
                + "(st IS NOT NULL AND (UPPER(TRIM(ssp.name)) = :tech OR UPPER(TRIM(bsp.name)) = :tech OR UPPER(TRIM(fsp.name)) = :tech)) "
                + "OR (st IS NULL AND (fsp IS NULL OR UPPER(TRIM(fsp.name)) = :tech) "
                + "AND EXISTS (SELECT tf.id FROM Fee tf JOIN tf.speciality tsp "
                + "WHERE tf.retired = false AND tf.feeType = :staffFeeType AND tf.item = it "
                + "AND UPPER(TRIM(tsp.name)) = :tech))) ";

        // Department of the sale: the billing department (Bill.department) of the sale bill. A
        // cancellation or refund line uses the department of the sale it reverses, so the pair
        // always falls in the same department.
        String ownerDeptId = "(CASE WHEN " + batchRev + " THEN COALESCE(rbd.id, bd.id) "
                + "WHEN " + otherRev + " THEN COALESCE(obd.id, rbd.id, bd.id) "
                + "ELSE bd.id END)";
        if (department != null) {
            params.put("depId", department.getId());
            jpql += "AND " + ownerDeptId + " = :depId ";
        } else if (institution != null || site != null) {
            params.put("scopeDepIds", scopeDepartmentIds());
            jpql += "AND " + ownerDeptId + " IN :scopeDepIds ";
        }
        if (technician != null) {
            params.put("technician", technician);
            jpql += "AND bf.staff = :technician ";
        }
        params.put("fromDate", fromDate);
        params.put("toDate", toDate);
        jpql += "AND b.createdAt BETWEEN :fromDate AND :toDate "
                + "ORDER BY per.name, st.id, b.createdAt, b.id";

        List<OpdTechnicianChargeRowDTO> result = (List<OpdTechnicianChargeRowDTO>) billFacade.findLightsByJpqlStrict(jpql, params, TemporalType.TIMESTAMP, Integer.MAX_VALUE);
        return result != null ? result : new ArrayList<>();
    }

    private String buildFilterSummary() {
        SimpleDateFormat f = new SimpleDateFormat("dd/MM/yyyy HH:mm");
        StringBuilder sb = new StringBuilder();
        sb.append("Bill Date: ").append(f.format(fromDate)).append(" to ").append(f.format(toDate));
        sb.append(" | Institution: ").append(institution != null ? institution.getName() : "All");
        sb.append(" | Site: ").append(site != null ? site.getName() : "All");
        sb.append(" | Department: ").append(department != null ? department.getName() : "All");
        sb.append(" | Technician: ").append(technician != null && technician.getPerson() != null
                ? technician.getPerson().getName() : "All Technicians");
        return sb.toString();
    }

    public void downloadExcel() {
        if (groups == null || groups.isEmpty()) {
            JsfUtil.addErrorMessage("No data to export. Please process the report first.");
            return;
        }
        FacesContext facesContext = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) facesContext.getExternalContext().getResponse();
        SimpleDateFormat dateFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm");
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            XSSFSheet sheet = workbook.createSheet("OPD Technician Charges");

            CellStyle headerStyle = workbook.createCellStyle();
            org.apache.poi.ss.usermodel.Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_50_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            DataFormat dataFormat = workbook.createDataFormat();
            CellStyle moneyStyle = workbook.createCellStyle();
            moneyStyle.setDataFormat(dataFormat.getFormat("#,##0.00"));
            org.apache.poi.ss.usermodel.Font bold = workbook.createFont();
            bold.setBold(true);
            CellStyle boldStyle = workbook.createCellStyle();
            boldStyle.setFont(bold);
            CellStyle boldMoneyStyle = workbook.createCellStyle();
            boldMoneyStyle.setFont(bold);
            boldMoneyStyle.setDataFormat(dataFormat.getFormat("#,##0.00"));

            int r = 0;
            sheet.createRow(r++).createCell(0).setCellValue("OPD Technician Charge Report");
            sheet.createRow(r++).createCell(0).setCellValue(filterSummary);
            r++;

            String[] headers = {"Bill No", "Type", "Bill Date", "Department", "Service", "Technician", "Fee Value"};
            Row headerRow = sheet.createRow(r++);
            for (int c = 0; c < headers.length; c++) {
                org.apache.poi.ss.usermodel.Cell cell = headerRow.createCell(c);
                cell.setCellValue(headers[c]);
                cell.setCellStyle(headerStyle);
            }

            for (OpdTechnicianChargeGroupDTO g : groups) {
                for (OpdTechnicianChargeRowDTO row : g.getRows()) {
                    Row x = sheet.createRow(r++);
                    x.createCell(0).setCellValue(row.getBillNo());
                    x.createCell(1).setCellValue(row.getType());
                    x.createCell(2).setCellValue(row.getBillDate() != null ? dateFormat.format(row.getBillDate()) : "");
                    x.createCell(3).setCellValue(row.getDepartmentName());
                    x.createCell(4).setCellValue(row.getServiceName());
                    x.createCell(5).setCellValue(row.getTechnicianName());
                    org.apache.poi.ss.usermodel.Cell v = x.createCell(6);
                    v.setCellValue(row.getFeeValue());
                    v.setCellStyle(moneyStyle);
                }
                writeTotalRow(sheet.createRow(r++), "Subtotal - " + g.getTechnicianName(), g.getFeeTotal(), boldStyle, boldMoneyStyle);
            }
            writeTotalRow(sheet.createRow(r++), "Grand Total", grandTotal, boldStyle, boldMoneyStyle);
            for (int c = 0; c < headers.length; c++) {
                sheet.autoSizeColumn(c);
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            workbook.write(baos);
            byte[] bytes = baos.toByteArray();
            String filename = "OPD_Technician_Charges_" + new SimpleDateFormat("yyyyMMdd_HHmm").format(new Date()) + ".xlsx";
            response.reset();
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename=" + filename);
            response.setContentLength(bytes.length);
            try (OutputStream out = response.getOutputStream()) {
                out.write(bytes);
            }
            facesContext.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(OpdTechnicianChargeReportController.class.getName()).log(Level.SEVERE, "Error exporting OPD technician charges to Excel", e);
            JsfUtil.addErrorMessage("Failed to generate Excel: " + e.getMessage());
        }
    }

    private void writeTotalRow(Row row, String label, double value, CellStyle boldStyle, CellStyle boldMoneyStyle) {
        org.apache.poi.ss.usermodel.Cell lbl = row.createCell(0);
        lbl.setCellValue(label);
        lbl.setCellStyle(boldStyle);
        org.apache.poi.ss.usermodel.Cell v = row.createCell(6);
        v.setCellValue(value);
        v.setCellStyle(boldMoneyStyle);
    }

    public Date getFromDate() {
        return fromDate == null ? CommonFunctions.getStartOfDay(new Date()) : fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        return toDate == null ? CommonFunctions.getEndOfDay(new Date()) : toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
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

    public Staff getTechnician() {
        return technician;
    }

    public void setTechnician(Staff technician) {
        this.technician = technician;
    }

    public List<OpdTechnicianChargeGroupDTO> getGroups() {
        return groups;
    }

    public double getGrandTotal() {
        return grandTotal;
    }

    public boolean isProcessed() {
        return processed;
    }

    public String getFilterSummary() {
        return filterSummary;
    }
}
