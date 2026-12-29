package com.divudi.bean.cashTransaction;

import com.divudi.bean.cashTransaction.CashierShiftEndSummaryController.SummaryLine;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillCategory;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;

/**
 * All Cashier Shift End Detail: the accountant view of one cashier shift.
 * Lists the shifts in a date range (one user or all users). For a selected
 * shift it lists every bill the cashier took or paid out, one table for each
 * department (OPD, Channel, Pharmacy, Inward) and one for the doctor voucher
 * payments, with a Summary at the end.
 *
 * Values come from the Payment records of the shift, so a bill paid with
 * Multiple Payment Methods is split into its own methods (Cash, Card, Others).
 * The shift filter and the bill types are the same as the Cashier Shift End
 * Summary (#26836).
 */
@Named
@SessionScoped
public class AllCashierShiftEndDetailController implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = Logger.getLogger(AllCashierShiftEndDetailController.class.getName());

    public static final String TITLE = "All Cashier Shift End Detail";
    private static final String PRIVILEGE_SHIFT_END_SUMMARY = "ReportsShiftStartAndEnd";
    private static final String PRIVILEGE_CASHIER_SUMMARY = "ReportsCashierSummary";
    private static final int ID_CHUNK = 500;
    private static final TimeZone COLOMBO = TimeZone.getTimeZone("Asia/Colombo");

    private static final String SEC_OPD = "OPD";
    private static final String SEC_CHANNEL = "CHANNEL";
    private static final String SEC_PHARMACY = "PHARMACY";
    private static final String SEC_INWARD = "INWARD";
    private static final String SEC_DOCTOR = "DOCTOR";

    @EJB
    private PaymentFacade paymentFacade;
    @EJB
    private BillFacade billFacade;
    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;

    // Screen 1
    private Date fromDate;
    private Date toDate;
    private WebUser webUser;
    private List<Bill> shiftStartBills;

    // Screen 2
    private Bill shiftStartBill;
    private Bill shiftEndBill;
    private Date generatedAt;
    private boolean loadFailed;
    private List<DetailSection> sections;
    private DetailSection doctorSection;
    private List<SummaryLine> summaryLines;
    private SummaryLine totalIncome;
    private SummaryLine totalDoctorPayments;
    private SummaryLine netTotal;
    private double cancelRefundTotal;
    private long cancelRefundCount;

    // <editor-fold defaultstate="collapsed" desc="Access and navigation">
    /**
     * A user with "12. Shift End Summary" or "2. Cashier Summary" can open the
     * report.
     */
    public boolean isCanView() {
        return webUserController.hasPrivilege(PRIVILEGE_SHIFT_END_SUMMARY)
                || webUserController.hasPrivilege(PRIVILEGE_CASHIER_SUMMARY);
    }

    public String navigateToAllCashierShiftEndDetail() {
        if (!isCanView()) {
            JsfUtil.addErrorMessage("You do not have the privilege to open this report.");
            return null;
        }
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay();
        }
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay();
        }
        clearShift();
        return "/reports/cashier_reports/all_cashier_shift_end_detail?faces-redirect=true";
    }

    public String navigateBackToShifts() {
        clearShift();
        return "/reports/cashier_reports/all_cashier_shift_end_detail?faces-redirect=true";
    }

    /**
     * Opens one shift from the shift list.
     */
    public String viewShift(Bill selectedShiftStartBill) {
        if (!isCanView()) {
            JsfUtil.addErrorMessage("You do not have the privilege to open this report.");
            return null;
        }
        if (selectedShiftStartBill == null || selectedShiftStartBill.getId() == null) {
            JsfUtil.addErrorMessage("Select a shift.");
            return null;
        }
        Bill start = billFacade.find(selectedShiftStartBill.getId());
        if (start == null || start.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_START_BILL) {
            JsfUtil.addErrorMessage("This is not a shift start bill.");
            return null;
        }
        shiftStartBill = start;
        shiftEndBill = start.getReferenceBill();
        processShift();
        return "/reports/cashier_reports/all_cashier_shift_end_detail?faces-redirect=true";
    }

    private void clearShift() {
        shiftStartBill = null;
        shiftEndBill = null;
        sections = null;
        doctorSection = null;
        summaryLines = null;
        totalIncome = null;
        totalDoctorPayments = null;
        netTotal = null;
        cancelRefundTotal = 0;
        cancelRefundCount = 0;
        loadFailed = false;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Shift list">
    /**
     * Lists the shift start bills in the date range, for the selected user or
     * for all users.
     */
    public void listShifts() {
        if (!isCanView()) {
            JsfUtil.addErrorMessage("You do not have the privilege to open this report.");
            return;
        }
        clearShift();
        if (fromDate == null || toDate == null) {
            JsfUtil.addErrorMessage("Select the From and To dates.");
            return;
        }
        String jpql = "select b from Bill b "
                + " where b.retired=:ret "
                + " and b.billTypeAtomic=:bta "
                + " and b.createdAt between :fd and :td ";
        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("bta", BillTypeAtomic.FUND_SHIFT_START_BILL);
        m.put("fd", fromDate);
        m.put("td", toDate);
        if (webUser != null) {
            jpql += " and b.creater=:user ";
            m.put("user", webUser);
        }
        jpql += " order by b.createdAt ";
        try {
            shiftStartBills = billFacade.findByJpqlWithoutCache(jpql, m, TemporalType.TIMESTAMP);
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "listShifts: could not list the shifts", e);
            shiftStartBills = new ArrayList<>();
            JsfUtil.addErrorMessage("Could not list the shifts. Please try again.");
            return;
        }
        if (shiftStartBills == null || shiftStartBills.isEmpty()) {
            JsfUtil.addErrorMessage("No shifts in this date range.");
        }
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Processing">
    /**
     * Reads the bills of the selected shift again. For an open shift this
     * brings the figures up to now.
     */
    public void processShift() {
        sections = new ArrayList<>();
        doctorSection = null;
        summaryLines = new ArrayList<>();
        totalIncome = new SummaryLine("Total Income");
        totalDoctorPayments = new SummaryLine("Doctor Voucher Payments");
        netTotal = new SummaryLine("Net Total");
        cancelRefundTotal = 0;
        cancelRefundCount = 0;
        generatedAt = new Date();
        loadFailed = false;
        if (!isCanView()) {
            // The privilege was removed, or another user signed in on this session.
            clearShift();
            return;
        }
        if (shiftStartBill == null || shiftStartBill.getId() == null) {
            return;
        }
        Map<BillTypeAtomic, String> sectionOf = new EnumMap<>(BillTypeAtomic.class);
        Map<BillTypeAtomic, String> doctorFrom = new EnumMap<>(BillTypeAtomic.class);
        mapTypes(sectionOf, ShiftReportBillTypes.opdIncome(), SEC_OPD);
        mapTypes(sectionOf, ShiftReportBillTypes.channellingIncome(), SEC_CHANNEL);
        mapTypes(sectionOf, ShiftReportBillTypes.pharmacyIncome(), SEC_PHARMACY);
        mapTypes(sectionOf, ShiftReportBillTypes.inwardIncome(), SEC_INWARD);
        for (BillTypeAtomic bta : ShiftReportBillTypes.channellingDoctorPayment()) {
            sectionOf.putIfAbsent(bta, SEC_DOCTOR);
            doctorFrom.putIfAbsent(bta, "Channel");
        }
        for (BillTypeAtomic bta : ShiftReportBillTypes.channellingDoctorPaymentReturn()) {
            sectionOf.putIfAbsent(bta, SEC_DOCTOR);
            doctorFrom.putIfAbsent(bta, "Channel");
        }
        for (BillTypeAtomic bta : ShiftReportBillTypes.inwardDoctorPayment()) {
            sectionOf.putIfAbsent(bta, SEC_DOCTOR);
            doctorFrom.putIfAbsent(bta, "Inward");
        }
        for (BillTypeAtomic bta : ShiftReportBillTypes.inwardDoctorPaymentReturn()) {
            sectionOf.putIfAbsent(bta, SEC_DOCTOR);
            doctorFrom.putIfAbsent(bta, "Inward");
        }

        Map<Long, DetailRow> rowsById;
        try {
            if (shiftEndBill == null) {
                // An open shift may have ended since it was opened: read the start bill again.
                Bill reloaded = billFacade.find(shiftStartBill.getId());
                if (reloaded != null) {
                    shiftStartBill = reloaded;
                    shiftEndBill = reloaded.getReferenceBill();
                }
            }
            rowsById = fetchRows(new ArrayList<>(sectionOf.keySet()));
            fillNames(rowsById);
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "processShift: could not load the shift bills", e);
            loadFailed = true;
            JsfUtil.addErrorMessage("Could not load the shift. Please try again.");
            return;
        }

        Map<String, DetailSection> byKey = new LinkedHashMap<>();
        byKey.put(SEC_OPD, new DetailSection("OPD Bills", "OPD (including Laboratory)", "Patient"));
        byKey.put(SEC_CHANNEL, new DetailSection("Channel Bills", "Channelling", "Patient"));
        byKey.put(SEC_PHARMACY, new DetailSection("Pharmacy Bills", "Pharmacy", "Patient"));
        byKey.put(SEC_INWARD, new DetailSection("Inward Bills", "Inward", "Patient (BHT)"));
        DetailSection doctors = new DetailSection("Doctor Voucher Payments", "Doctor Voucher Payments", "Doctor");

        for (DetailRow r : rowsById.values()) {
            String key = sectionOf.get(r.getBillTypeAtomic());
            if (SEC_DOCTOR.equals(key)) {
                r.setFrom(doctorFrom.get(r.getBillTypeAtomic()));
                doctors.addRow(r);
            } else if (key != null) {
                byKey.get(key).addRow(r);
                if (r.isReversal()) {
                    cancelRefundTotal += r.getTotal();
                    cancelRefundCount++;
                }
            }
        }

        for (DetailSection s : byKey.values()) {
            if (!s.getRows().isEmpty()) {
                sections.add(s);
                SummaryLine line = new SummaryLine(s.getSummaryLabel());
                line.addLine(s.getTotals());
                summaryLines.add(line);
                totalIncome.addLine(s.getTotals());
            }
        }
        if (!doctors.getRows().isEmpty()) {
            doctorSection = doctors;
            totalDoctorPayments.addLine(doctors.getTotals());
        }
        // Doctor payments are stored as negative values, so they are added.
        netTotal.addLine(totalIncome);
        netTotal.addLine(totalDoctorPayments);
    }

    private static void mapTypes(Map<BillTypeAtomic, String> sectionOf, List<BillTypeAtomic> btas, String key) {
        for (BillTypeAtomic bta : btas) {
            sectionOf.putIfAbsent(bta, key);
        }
    }

    /**
     * One row for each bill, with the paid value split into Cash, Credit Card
     * and Others. Same filter as the Cashier Shift End Summary: payments made
     * by the shift user on bills after the shift start bill and, for an ended
     * shift, before the shift end bill. A bill paid with Multiple Payment
     * Methods has one Payment for each method, so its parts go to their own
     * columns.
     */
    private Map<Long, DetailRow> fetchRows(List<BillTypeAtomic> btas) {
        Map<String, Object> m = new HashMap<>();
        StringBuilder jpql = new StringBuilder();
        jpql.append("select b.id, b.createdAt, b.deptId, b.billTypeAtomic, p.paymentMethod, sum(p.paidValue) ")
                .append(" from Payment p join p.bill b ")
                .append(" where p.retired=:ret ")
                .append(" and p.creater=:user ")
                .append(" and b.billTypeAtomic in :btas ")
                .append(" and b.id > :startId ");
        m.put("ret", false);
        m.put("user", shiftStartBill.getCreater());
        m.put("btas", btas);
        m.put("startId", shiftStartBill.getId());
        if (shiftEndBill != null && shiftEndBill.getId() != null) {
            jpql.append(" and b.id < :endId ");
            m.put("endId", shiftEndBill.getId());
        }
        jpql.append(" group by b.id, b.createdAt, b.deptId, b.billTypeAtomic, p.paymentMethod ")
                .append(" order by b.createdAt, b.id ");
        List<Object[]> result = paymentFacade.findObjectArrayByJpql(jpql.toString(), m, TemporalType.TIMESTAMP);
        Map<Long, DetailRow> rows = new LinkedHashMap<>();
        if (result == null) {
            return rows;
        }
        for (Object[] r : result) {
            if (r == null || r[0] == null || r[3] == null) {
                continue;
            }
            Long id = ((Number) r[0]).longValue();
            DetailRow row = rows.get(id);
            if (row == null) {
                row = new DetailRow(id, (Date) r[1], (String) r[2], (BillTypeAtomic) r[3]);
                rows.put(id, row);
            }
            double value = r[5] == null ? 0.0 : ((Number) r[5]).doubleValue();
            row.addValue((PaymentMethod) r[4], value);
        }
        return rows;
    }

    /**
     * Patient name and BHT number, and the doctor for doctor payments.
     */
    private void fillNames(Map<Long, DetailRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        List<Long> ids = new ArrayList<>(rows.keySet());
        for (int i = 0; i < ids.size(); i += ID_CHUNK) {
            List<Long> chunk = ids.subList(i, Math.min(i + ID_CHUNK, ids.size()));
            String jpql = "select b.id, per.name, enc.bhtNo, eper.name, sper.name "
                    + " from Bill b "
                    + " left join b.patient pt "
                    + " left join pt.person per "
                    + " left join b.patientEncounter enc "
                    + " left join enc.patient ept "
                    + " left join ept.person eper "
                    + " left join b.staff st "
                    + " left join st.person sper "
                    + " where b.id in :ids ";
            Map<String, Object> m = new HashMap<>();
            m.put("ids", new ArrayList<>(chunk));
            List<Object[]> result = billFacade.findObjectArrayByJpql(jpql, m, null);
            if (result == null) {
                continue;
            }
            for (Object[] r : result) {
                if (r == null || r[0] == null) {
                    continue;
                }
                DetailRow row = rows.get(((Number) r[0]).longValue());
                if (row == null) {
                    continue;
                }
                String patient = r[1] != null ? (String) r[1] : (String) r[3];
                row.setPatientName(patient);
                row.setBhtNo((String) r[2]);
                row.setDoctorName((String) r[4]);
            }
        }
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Excel">
    public StreamedContent getExcelFile() {
        if (!isReportReady()) {
            JsfUtil.addErrorMessage("Open a shift first.");
            return null;
        }
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet sh = wb.createSheet("Shift End Detail");
            CellStyle bold = wb.createCellStyle();
            Font boldFont = wb.createFont();
            boldFont.setBold(true);
            bold.setFont(boldFont);
            CellStyle title = wb.createCellStyle();
            Font titleFont = wb.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            title.setFont(titleFont);
            CellStyle header = wb.createCellStyle();
            header.setFont(boldFont);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            header.setBorderBottom(BorderStyle.THIN);
            CellStyle num = wb.createCellStyle();
            num.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
            CellStyle numBold = wb.createCellStyle();
            numBold.cloneStyleFrom(num);
            numBold.setFont(boldFont);
            numBold.setBorderTop(BorderStyle.THIN);
            CellStyle footer = wb.createCellStyle();
            footer.setFont(boldFont);
            footer.setBorderTop(BorderStyle.THIN);

            int r = 0;
            r = excelText(sh, r, 0, getInstitutionName(), title);
            r = excelText(sh, r, 0, TITLE, title);
            for (String[] info : headerInfo()) {
                Row row = sh.createRow(r++);
                cell(row, 0, info[0], bold);
                cell(row, 1, info[1], null);
            }
            r++;

            for (DetailSection s : sections) {
                r = excelSection(sh, r, s, false, bold, header, num, numBold, footer);
            }
            if (doctorSection != null) {
                r = excelSection(sh, r, doctorSection, true, bold, header, num, numBold, footer);
            }
            if (isNoBills()) {
                r = excelText(sh, r, 0, "No bills in this shift.", bold);
                r++;
            }

            r = excelText(sh, r, 0, "Summary", bold);
            Row h = sh.createRow(r++);
            String[] sumHeads = {"Department", "Bills", "Cash", "Credit Card", "Others", "Total"};
            for (int c = 0; c < sumHeads.length; c++) {
                cell(h, c, sumHeads[c], header);
            }
            for (SummaryLine l : summaryLines) {
                r = excelSummaryRow(sh, r, l, true, null, num);
            }
            r = excelSummaryRow(sh, r, totalIncome, true, footer, numBold);
            r = excelSummaryRow(sh, r, totalDoctorPayments, true, null, num);
            r = excelSummaryRow(sh, r, netTotal, false, footer, numBold);
            r++;
            for (CollectionLine cl : getCollectionLines()) {
                Row row = sh.createRow(r++);
                cell(row, 0, cl.getLabel(), cl.isHighlight() ? footer : null);
                if (cl.isCount()) {
                    numCell(row, 5, cl.getValue(), cl.isHighlight() ? footer : null);
                } else {
                    numCell(row, 5, cl.getValue(), cl.isHighlight() ? numBold : num);
                }
            }

            for (int c = 0; c < 9; c++) {
                sh.autoSizeColumn(c);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            byte[] bytes = out.toByteArray();
            return DefaultStreamedContent.builder()
                    .name(fileName() + ".xlsx")
                    .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    .stream(() -> new ByteArrayInputStream(bytes))
                    .build();
        } catch (IOException | RuntimeException e) {
            LOGGER.log(Level.SEVERE, "getExcelFile: could not create the Excel file", e);
            JsfUtil.addErrorMessage("Could not create the Excel file. Please try again.");
            return null;
        }
    }

    private int excelSection(XSSFSheet sh, int r, DetailSection s, boolean doctor,
            CellStyle bold, CellStyle header, CellStyle num, CellStyle numBold, CellStyle footer) {
        r = excelText(sh, r, 0, s.getTitle() + " (" + s.getRows().size() + ")", bold);
        Row h = sh.createRow(r++);
        List<String> heads = new ArrayList<>();
        heads.add("Time");
        heads.add(doctor ? "Voucher No" : "Bill No");
        heads.add("Type");
        heads.add(s.getNameHeader());
        if (doctor) {
            heads.add("From");
        }
        heads.add("Cash");
        heads.add("Card");
        heads.add("Others");
        heads.add("Total");
        for (int c = 0; c < heads.size(); c++) {
            cell(h, c, heads.get(c), header);
        }
        SimpleDateFormat df = dateFormat(dateTimeFormat());
        for (DetailRow d : s.getRows()) {
            Row row = sh.createRow(r++);
            int c = 0;
            cell(row, c++, d.getCreatedAt() == null ? "" : df.format(d.getCreatedAt()), null);
            cell(row, c++, d.getBillNo(), null);
            cell(row, c++, d.getTypeLabel(), null);
            cell(row, c++, doctor ? d.getDoctorName() : d.getPatientDisplay(), null);
            if (doctor) {
                cell(row, c++, d.getFrom(), null);
            }
            c = numCell(row, c, d.getCash(), num);
            c = numCell(row, c, d.getCard(), num);
            c = numCell(row, c, d.getOthers(), num);
            numCell(row, c, d.getTotal(), num);
        }
        Row f = sh.createRow(r++);
        int c = doctor ? 5 : 4;
        cell(f, 0, s.getTitle() + " Total", footer);
        for (int i = 1; i < c; i++) {
            cell(f, i, "", footer);
        }
        c = numCell(f, c, s.getTotals().getCash(), numBold);
        c = numCell(f, c, s.getTotals().getCard(), numBold);
        c = numCell(f, c, s.getTotals().getOthers(), numBold);
        numCell(f, c, s.getTotals().getTotal(), numBold);
        return r + 1;
    }

    private int excelSummaryRow(XSSFSheet sh, int r, SummaryLine l, boolean showCount, CellStyle text, CellStyle num) {
        Row row = sh.createRow(r);
        cell(row, 0, l.getLabel(), text);
        if (showCount) {
            numCell(row, 1, l.getBillCount(), text);
        } else {
            cell(row, 1, "", text);
        }
        int c = numCell(row, 2, l.getCash(), num);
        c = numCell(row, c, l.getCard(), num);
        c = numCell(row, c, l.getOthers(), num);
        numCell(row, c, l.getTotal(), num);
        return r + 1;
    }

    private static int excelText(XSSFSheet sh, int r, int col, String text, CellStyle style) {
        Row row = sh.createRow(r);
        cell(row, col, text, style);
        return r + 1;
    }

    private static void cell(Row row, int col, String value, CellStyle style) {
        org.apache.poi.ss.usermodel.Cell c = row.createCell(col);
        c.setCellValue(value == null ? "" : value);
        if (style != null) {
            c.setCellStyle(style);
        }
    }

    private static int numCell(Row row, int col, double value, CellStyle style) {
        org.apache.poi.ss.usermodel.Cell c = row.createCell(col);
        c.setCellValue(value);
        if (style != null) {
            c.setCellStyle(style);
        }
        return col + 1;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="PDF">
    public StreamedContent getPdfFile() {
        if (!isReportReady()) {
            JsfUtil.addErrorMessage("Open a shift first.");
            return null;
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PdfDocument pdf = new PdfDocument(new PdfWriter(out));
            Document doc = new Document(pdf, PageSize.A4);
            doc.setMargins(24, 24, 24, 24);
            PdfFont boldFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);

            doc.add(new Paragraph(getInstitutionName()).setFont(boldFont).setFontSize(13).setTextAlignment(TextAlignment.CENTER).setMarginBottom(0));
            doc.add(new Paragraph(TITLE).setFont(boldFont).setFontSize(12).setTextAlignment(TextAlignment.CENTER).setMarginTop(0));
            Table info = new Table(new float[]{2, 4, 2, 4}).useAllAvailableWidth();
            List<String[]> infos = headerInfo();
            for (String[] i : infos) {
                info.addCell(new Cell().add(new Paragraph(i[0]).setFont(boldFont).setFontSize(8)).setBorder(Border.NO_BORDER));
                info.addCell(new Cell().add(new Paragraph(i[1] == null ? "" : i[1]).setFontSize(8)).setBorder(Border.NO_BORDER));
            }
            if (infos.size() % 2 != 0) {
                info.addCell(new Cell(1, 2).setBorder(Border.NO_BORDER));
            }
            doc.add(info.setMarginBottom(6));

            for (DetailSection s : sections) {
                pdfSection(doc, s, false, boldFont);
            }
            if (doctorSection != null) {
                pdfSection(doc, doctorSection, true, boldFont);
            }
            if (isNoBills()) {
                doc.add(new Paragraph("No bills in this shift.").setFont(boldFont).setFontSize(10));
            }

            doc.add(new Paragraph("Summary").setFont(boldFont).setFontSize(10).setMarginTop(8).setMarginBottom(2));
            Table sum = new Table(new float[]{5, 1.2f, 2.5f, 2.5f, 2.5f, 2.5f}).useAllAvailableWidth();
            for (String hd : new String[]{"Department", "Bills", "Cash", "Credit Card", "Others", "Total"}) {
                sum.addHeaderCell(pdfCell(hd, boldFont, 8, true).setBackgroundColor(ColorConstants.LIGHT_GRAY));
            }
            for (SummaryLine l : summaryLines) {
                pdfSummaryRow(sum, l, true, null);
            }
            pdfSummaryRow(sum, totalIncome, true, boldFont);
            pdfSummaryRow(sum, totalDoctorPayments, true, null);
            pdfSummaryRow(sum, netTotal, false, boldFont);
            doc.add(sum);

            Table lines = new Table(new float[]{8, 3}).useAllAvailableWidth().setMarginTop(8);
            for (CollectionLine cl : getCollectionLines()) {
                PdfFont f = cl.isHighlight() ? boldFont : null;
                Cell lc = pdfCell(cl.getLabel(), f, 8, false);
                Cell vc = pdfCell(cl.isCount() ? String.valueOf((long) cl.getValue()) : money(cl.getValue()), f, 8, true);
                if (cl.isHighlight()) {
                    lc.setBackgroundColor(ColorConstants.LIGHT_GRAY);
                    vc.setBackgroundColor(ColorConstants.LIGHT_GRAY);
                }
                lines.addCell(lc);
                lines.addCell(vc);
            }
            doc.add(lines);

            Table sign = new Table(new float[]{1, 1, 1}).useAllAvailableWidth().setMarginTop(36);
            for (String label : new String[]{"Cashier Signature", "Checked By (Name & Signature)", "Date / Time"}) {
                sign.addCell(new Cell().add(new Paragraph("..................................\n" + label).setFontSize(8).setTextAlignment(TextAlignment.CENTER)).setBorder(Border.NO_BORDER));
            }
            doc.add(sign);
            doc.close();

            byte[] bytes = out.toByteArray();
            return DefaultStreamedContent.builder()
                    .name(fileName() + ".pdf")
                    .contentType("application/pdf")
                    .stream(() -> new ByteArrayInputStream(bytes))
                    .build();
        } catch (IOException | RuntimeException e) {
            LOGGER.log(Level.SEVERE, "getPdfFile: could not create the PDF file", e);
            JsfUtil.addErrorMessage("Could not create the PDF file. Please try again.");
            return null;
        }
    }

    private void pdfSection(Document doc, DetailSection s, boolean doctor, PdfFont boldFont) {
        doc.add(new Paragraph(s.getTitle() + " (" + s.getRows().size() + ")").setFont(boldFont).setFontSize(10).setMarginTop(6).setMarginBottom(2));
        float[] widths = doctor
                ? new float[]{2.2f, 2.6f, 3.4f, 3.2f, 1.6f, 2.2f, 2.2f, 2.2f, 2.4f}
                : new float[]{2.2f, 2.8f, 3.6f, 4f, 2.2f, 2.2f, 2.2f, 2.4f};
        Table t = new Table(widths).useAllAvailableWidth();
        List<String> heads = new ArrayList<>();
        heads.add("Time");
        heads.add(doctor ? "Voucher No" : "Bill No");
        heads.add("Type");
        heads.add(s.getNameHeader());
        if (doctor) {
            heads.add("From");
        }
        heads.add("Cash");
        heads.add("Card");
        heads.add("Others");
        heads.add("Total");
        for (int i = 0; i < heads.size(); i++) {
            t.addHeaderCell(pdfCell(heads.get(i), boldFont, 7, i >= heads.size() - 4).setBackgroundColor(ColorConstants.LIGHT_GRAY));
        }
        SimpleDateFormat df = dateFormat(dateTimeFormat());
        for (DetailRow d : s.getRows()) {
            t.addCell(pdfCell(d.getCreatedAt() == null ? "" : df.format(d.getCreatedAt()), null, 7, false));
            t.addCell(pdfCell(d.getBillNo(), null, 7, false));
            t.addCell(pdfCell(d.getTypeLabel(), null, 7, false));
            t.addCell(pdfCell(doctor ? d.getDoctorName() : d.getPatientDisplay(), null, 7, false));
            if (doctor) {
                t.addCell(pdfCell(d.getFrom(), null, 7, false));
            }
            t.addCell(pdfCell(money(d.getCash()), null, 7, true));
            t.addCell(pdfCell(money(d.getCard()), null, 7, true));
            t.addCell(pdfCell(money(d.getOthers()), null, 7, true));
            t.addCell(pdfCell(money(d.getTotal()), null, 7, true));
        }
        int span = doctor ? 5 : 4;
        t.addCell(new Cell(1, span).add(new Paragraph(s.getTitle() + " Total").setFont(boldFont).setFontSize(7)));
        t.addCell(pdfCell(money(s.getTotals().getCash()), boldFont, 7, true));
        t.addCell(pdfCell(money(s.getTotals().getCard()), boldFont, 7, true));
        t.addCell(pdfCell(money(s.getTotals().getOthers()), boldFont, 7, true));
        t.addCell(pdfCell(money(s.getTotals().getTotal()), boldFont, 7, true));
        doc.add(t);
    }

    private void pdfSummaryRow(Table t, SummaryLine l, boolean showCount, PdfFont font) {
        t.addCell(pdfCell(l.getLabel(), font, 8, false));
        t.addCell(pdfCell(showCount ? String.valueOf(l.getBillCount()) : "", font, 8, true));
        t.addCell(pdfCell(money(l.getCash()), font, 8, true));
        t.addCell(pdfCell(money(l.getCard()), font, 8, true));
        t.addCell(pdfCell(money(l.getOthers()), font, 8, true));
        t.addCell(pdfCell(money(l.getTotal()), font, 8, true));
    }

    private static Cell pdfCell(String text, PdfFont font, float size, boolean right) {
        Paragraph p = new Paragraph(text == null ? "" : text).setFontSize(size);
        if (font != null) {
            p.setFont(font);
        }
        if (right) {
            p.setTextAlignment(TextAlignment.RIGHT);
        }
        return new Cell().add(p).setPaddingTop(1).setPaddingBottom(1);
    }

    private static String money(double value) {
        return String.format("%,.2f", value);
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Collection summary">
    /**
     * The label and value lines at the end of the report, the same style as
     * the channel Summary Collection Report.
     */
    public List<CollectionLine> getCollectionLines() {
        List<CollectionLine> list = new ArrayList<>();
        if (totalIncome == null || netTotal == null || totalDoctorPayments == null) {
            return list;
        }
        list.add(new CollectionLine("Total Cash Collection", totalIncome.getCash(), false, false));
        list.add(new CollectionLine("Total Card Collection", totalIncome.getCard(), false, false));
        list.add(new CollectionLine("Total Others Collection", totalIncome.getOthers(), false, false));
        list.add(new CollectionLine("Grand Total Collection", totalIncome.getTotal(), false, true));
        list.add(new CollectionLine("Doctor Voucher Payments", totalDoctorPayments.getTotal(), false, false));
        list.add(new CollectionLine("Net Total (Grand Total Collection + Doctor Voucher Payments)", netTotal.getTotal(), false, true));
        list.add(new CollectionLine("Total Bills", totalIncome.getBillCount(), true, false));
        list.add(new CollectionLine("Cancel and Refund Collection", cancelRefundTotal, false, false));
        list.add(new CollectionLine("Total Cancel and Refund Bills", cancelRefundCount, true, false));
        list.add(new CollectionLine("Total Doctor Vouchers", totalDoctorPayments.getBillCount(), true, false));
        return list;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Helpers">
    private boolean isReportReady() {
        return isCanView() && shiftStartBill != null && sections != null && !loadFailed;
    }

    /**
     * The screen shows times in Asia/Colombo, so the exports use it too.
     */
    private static SimpleDateFormat dateFormat(String pattern) {
        SimpleDateFormat f = new SimpleDateFormat(pattern);
        f.setTimeZone(COLOMBO);
        return f;
    }

    private String dateTimeFormat() {
        String f = null;
        if (sessionController.getApplicationPreference() != null) {
            f = sessionController.getApplicationPreference().getLongDateTimeFormat();
        }
        return f == null || f.trim().isEmpty() ? "dd/MM/yyyy HH:mm" : f;
    }

    private String getInstitutionName() {
        String name = null;
        if (shiftStartBill != null && shiftStartBill.getDepartment() != null
                && shiftStartBill.getDepartment().getInstitution() != null) {
            name = shiftStartBill.getDepartment().getInstitution().getName();
        } else if (sessionController.getInstitution() != null) {
            name = sessionController.getInstitution().getName();
        }
        return name == null ? "" : name;
    }

    private List<String[]> headerInfo() {
        SimpleDateFormat df = dateFormat(dateTimeFormat());
        List<String[]> list = new ArrayList<>();
        list.add(new String[]{"Cashier", getCashierName()});
        list.add(new String[]{"Status", isShiftEnded() ? "FINAL" : "PROVISIONAL - SHIFT NOT ENDED"});
        list.add(new String[]{"Shift Start", shiftStartBill.getCreatedAt() == null ? "" : df.format(shiftStartBill.getCreatedAt())});
        list.add(new String[]{"Shift End", shiftEndBill == null || shiftEndBill.getCreatedAt() == null ? "Not ended" : df.format(shiftEndBill.getCreatedAt())});
        list.add(new String[]{"Start Bill", billNo(shiftStartBill)});
        list.add(new String[]{"End Bill", shiftEndBill == null ? "" : billNo(shiftEndBill)});
        list.add(new String[]{"Processed By", sessionController.getLoggedUser() == null || sessionController.getLoggedUser().getWebUserPerson() == null
            ? "" : sessionController.getLoggedUser().getWebUserPerson().getNameWithTitle()});
        list.add(new String[]{"Processed At", generatedAt == null ? "" : df.format(generatedAt)});
        return list;
    }

    private static String billNo(Bill b) {
        if (b == null) {
            return "";
        }
        if (b.getDeptId() != null && !b.getDeptId().trim().isEmpty()) {
            return b.getDeptId();
        }
        return b.getInsId() == null ? "" : b.getInsId();
    }

    private String fileName() {
        String name = "All_Cashier_Shift_End_Detail";
        if (shiftStartBill != null && shiftStartBill.getCreatedAt() != null) {
            name += "_" + dateFormat("yyyyMMdd_HHmm").format(shiftStartBill.getCreatedAt());
        }
        return name;
    }

    public String getCashierName() {
        if (shiftStartBill == null || shiftStartBill.getCreater() == null) {
            return "";
        }
        WebUser u = shiftStartBill.getCreater();
        if (u.getWebUserPerson() != null && u.getWebUserPerson().getNameWithTitle() != null) {
            return u.getWebUserPerson().getNameWithTitle();
        }
        return u.getName();
    }

    public String getShiftStartBillNo() {
        return billNo(shiftStartBill);
    }

    public String getShiftEndBillNo() {
        return billNo(shiftEndBill);
    }

    public boolean isNoBills() {
        return !loadFailed && sections != null && sections.isEmpty() && doctorSection == null;
    }

    public boolean isShiftEnded() {
        return shiftEndBill != null;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Getters and setters">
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

    public WebUser getWebUser() {
        return webUser;
    }

    public void setWebUser(WebUser webUser) {
        this.webUser = webUser;
    }

    public List<Bill> getShiftStartBills() {
        return shiftStartBills;
    }

    public Bill getShiftStartBill() {
        return shiftStartBill;
    }

    public Bill getShiftEndBill() {
        return shiftEndBill;
    }

    public Date getGeneratedAt() {
        return generatedAt;
    }

    public boolean isLoadFailed() {
        return loadFailed;
    }

    public List<DetailSection> getSections() {
        return sections;
    }

    public DetailSection getDoctorSection() {
        return doctorSection;
    }

    public List<SummaryLine> getSummaryLines() {
        return summaryLines;
    }

    public SummaryLine getTotalIncome() {
        return totalIncome;
    }

    public SummaryLine getTotalDoctorPayments() {
        return totalDoctorPayments;
    }

    public SummaryLine getNetTotal() {
        return netTotal;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Row classes">
    /**
     * One bill of the shift, with its paid value split into Cash, Card and
     * Others.
     */
    public static class DetailRow implements Serializable {

        private static final long serialVersionUID = 1L;
        private final Long billId;
        private final Date createdAt;
        private final String billNo;
        private final BillTypeAtomic billTypeAtomic;
        private double cash;
        private double card;
        private double others;
        private String patientName;
        private String bhtNo;
        private String doctorName;
        private String from;

        public DetailRow(Long billId, Date createdAt, String billNo, BillTypeAtomic billTypeAtomic) {
            this.billId = billId;
            this.createdAt = createdAt;
            this.billNo = billNo;
            this.billTypeAtomic = billTypeAtomic;
        }

        void addValue(PaymentMethod pm, double value) {
            if (pm == PaymentMethod.Cash) {
                cash += value;
            } else if (pm == PaymentMethod.Card) {
                card += value;
            } else {
                others += value;
            }
        }

        public Long getBillId() {
            return billId;
        }

        public Date getCreatedAt() {
            return createdAt;
        }

        public String getBillNo() {
            return billNo;
        }

        public BillTypeAtomic getBillTypeAtomic() {
            return billTypeAtomic;
        }

        public String getTypeLabel() {
            return billTypeAtomic == null ? "" : billTypeAtomic.getLabel();
        }

        /**
         * True for a cancellation or a refund (money back to the patient).
         */
        public boolean isReversal() {
            if (billTypeAtomic == null) {
                return false;
            }
            return billTypeAtomic.getBillCategory() == BillCategory.CANCELLATION
                    || billTypeAtomic.getBillCategory() == BillCategory.REFUND;
        }

        public double getCash() {
            return cash;
        }

        public double getCard() {
            return card;
        }

        public double getOthers() {
            return others;
        }

        public double getTotal() {
            return cash + card + others;
        }

        public String getPatientName() {
            return patientName;
        }

        void setPatientName(String patientName) {
            this.patientName = patientName;
        }

        public String getBhtNo() {
            return bhtNo;
        }

        void setBhtNo(String bhtNo) {
            this.bhtNo = bhtNo;
        }

        /**
         * Patient name, with the BHT number when the bill has one.
         */
        public String getPatientDisplay() {
            String n = patientName == null ? "" : patientName;
            if (bhtNo != null && !bhtNo.trim().isEmpty()) {
                return n.isEmpty() ? bhtNo : n + " (" + bhtNo + ")";
            }
            return n;
        }

        public String getDoctorName() {
            return doctorName;
        }

        void setDoctorName(String doctorName) {
            this.doctorName = doctorName;
        }

        public String getFrom() {
            return from;
        }

        void setFrom(String from) {
            this.from = from;
        }
    }

    /**
     * The bills of one department in the shift, with their totals.
     */
    public static class DetailSection implements Serializable {

        private static final long serialVersionUID = 1L;
        private final String title;
        private final String summaryLabel;
        private final String nameHeader;
        private final List<DetailRow> rows = new ArrayList<>();
        private final SummaryLine totals;

        public DetailSection(String title, String summaryLabel, String nameHeader) {
            this.title = title;
            this.summaryLabel = summaryLabel;
            this.nameHeader = nameHeader;
            this.totals = new SummaryLine(title + " Total");
        }

        void addRow(DetailRow row) {
            rows.add(row);
            totals.addValue(PaymentMethod.Cash, row.getCash());
            totals.addValue(PaymentMethod.Card, row.getCard());
            totals.addValue(null, row.getOthers());
            totals.addBillCount(1);
        }

        public String getTitle() {
            return title;
        }

        public String getSummaryLabel() {
            return summaryLabel;
        }

        public String getNameHeader() {
            return nameHeader;
        }

        public List<DetailRow> getRows() {
            return rows;
        }

        public SummaryLine getTotals() {
            return totals;
        }
    }

    /**
     * One label and value line of the collection summary.
     */
    public static class CollectionLine implements Serializable {

        private static final long serialVersionUID = 1L;
        private final String label;
        private final double value;
        private final boolean count;
        private final boolean highlight;

        public CollectionLine(String label, double value, boolean count, boolean highlight) {
            this.label = label;
            this.value = value;
            this.count = count;
            this.highlight = highlight;
        }

        public String getLabel() {
            return label;
        }

        public double getValue() {
            return value;
        }

        public boolean isCount() {
            return count;
        }

        public boolean isHighlight() {
            return highlight;
        }
    }
    // </editor-fold>
}
