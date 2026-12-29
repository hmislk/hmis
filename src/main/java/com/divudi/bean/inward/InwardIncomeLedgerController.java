package com.divudi.bean.inward;

import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.dto.InwardInvoiceJournalRowDto;
import com.divudi.core.data.inward.AdmissionStatus;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.data.inward.InwardIncomeLedger;
import com.divudi.core.data.inward.InwardIncomeLedger.Line;
import com.divudi.core.data.inward.InwardIncomeLedger.LineType;
import com.divudi.core.data.inward.InwardIncomeLedger.MedicineSource;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.inward.InwardBhtChargeAggregationService;
import com.divudi.service.inward.InwardProfessionalFeeClassificationService;
import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.enterprise.inject.Typed;
import javax.faces.context.FacesContext;
import javax.inject.Named;
import javax.persistence.TemporalType;
import javax.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Inpatient Income Ledger (issue #27477): the Inpatient Invoice Journal summed
 * to one line per service, with no patient rows.
 *
 * It extends the journal's controller so the filters, the admissions, the
 * charges, the discounts and the payments are the journal's own and the two
 * reports cannot drift apart. This class only adds the split by service. The
 * bean keeps its own filter values and result; {@code @Typed} stops it from
 * making an injection of the journal's controller ambiguous.
 */
@Named
@SessionScoped
@Typed(InwardIncomeLedgerController.class)
public class InwardIncomeLedgerController extends InwardInvoiceJournalController implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = Logger.getLogger(InwardIncomeLedgerController.class.getName());

    private static final String REPORT_NAME = "Inpatient Income Ledger";
    private static final String FILE_NAME = "Inpatient_Income_Ledger";
    private static final String[] HEADERS = {"Service", "Amount", "Service Charge", "Discount", "Net Amount"};

    @EJB
    private InwardBhtChargeAggregationService ledgerAggregationService;
    @EJB
    private InwardProfessionalFeeClassificationService feeClassificationService;
    @EJB
    private BillFacade ledgerBillFacade;

    private List<Line> lines;
    private List<Line> balanceLines;

    // Kept from the last Process, so an export never puts changed filters above old figures.
    private String periodText;
    private String dateBasisText;
    private String admissionStatusText;
    private String filterText;
    private int inpatientCount;

    // -------------------------------------------------------------------------
    // Generate
    // -------------------------------------------------------------------------

    @Override
    public void generateReport() {
        // Null and not empty until it succeeds: an empty list reads as "No records found".
        lines = null;
        balanceLines = null;
        try {
            buildReport();
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Inpatient Income Ledger could not be processed", e);
            JsfUtil.addErrorMessage("Could not process the report");
        }
    }

    private void buildReport() {
        super.generateReport();
        List<InwardInvoiceJournalRowDto> rows = getReportRows();
        captureHeading(rows.size());
        if (rows.isEmpty()) {
            lines = new ArrayList<>();
            balanceLines = new ArrayList<>();
            return;
        }

        List<Long> ids = new ArrayList<>();
        for (InwardInvoiceJournalRowDto row : rows) {
            ids.add(row.getEncounterDatabaseId());
        }
        List<PatientEncounter> encounters = ledgerAggregationService.fetchEncountersByIds(ids);

        Map<Long, Set<InwardChargeType>> packageCoveredTypes = new HashMap<>();
        Map<Long, Map<InwardChargeType, double[]>> marginAndDiscount
                = ledgerAggregationService.fetchMarginAndDiscountPerChargeType(encounters, packageCoveredTypes);
        Map<Long, Map<InwardChargeType, Double>> finalBillDiscounts = fetchFinalBillDiscountsByType(encounters);
        Map<MedicineSource, Map<Long, double[]>> issued = new EnumMap<>(MedicineSource.class);
        issued.put(MedicineSource.ETU,
                ledgerAggregationService.fetchMedicineTotalsByDepartmentType(encounters, DepartmentType.Etu));
        issued.put(MedicineSource.THEATRE,
                ledgerAggregationService.fetchMedicineTotalsByDepartmentType(encounters, DepartmentType.Theatre));
        issued.put(MedicineSource.PHARMACY,
                ledgerAggregationService.fetchMedicineTotalsByDepartmentType(encounters, DepartmentType.Pharmacy));
        issued.put(MedicineSource.OTHER,
                otherDepartments(ledgerAggregationService.fetchMedicineIssueTotals(encounters), issued.values()));
        Map<Long, Map<String, double[]>> medicineServices
                = ledgerAggregationService.fetchMedicineServicesByName(encounters);
        Map<Long, Map<String, double[]>> medicineStaffFees
                = ledgerAggregationService.fetchMedicineServiceStaffFeesByName(encounters);
        Map<Long, Map<InwardChargeType, double[]>> staffFees
                = ledgerAggregationService.fetchStaffFees(encounters, false);
        Map<Long, Map<InwardChargeType, double[]>> technicianFees
                = ledgerAggregationService.fetchStaffFees(encounters, true);

        InwardIncomeLedger ledger = new InwardIncomeLedger();
        for (InwardInvoiceJournalRowDto row : rows) {
            Long id = row.getEncounterDatabaseId();
            Set<InwardChargeType> packageTypes = packageCoveredTypes.getOrDefault(id, new HashSet<>());
            Map<InwardChargeType, Double> discounts
                    = finalBillDiscounts.getOrDefault(id, new EnumMap<>(InwardChargeType.class));
            Map<MedicineSource, Double> departmentDiscounts = InwardIncomeLedger.takeDepartmentDiscounts(discounts);
            Map<InwardChargeType, double[]> rowStaffFees = staffFees.getOrDefault(id, new HashMap<>());
            Map<InwardChargeType, double[]> rowTechnicianFees = technicianFees.getOrDefault(id, new HashMap<>());
            Map<String, double[]> services = medicineServices.getOrDefault(id, new HashMap<>());
            boolean medicineInPackage = packageTypes.contains(InwardChargeType.Medicine);
            // {amount, service charge, discount} of the doctors' and technicians' part of the medicine services
            double[] medicineFees = new double[3];
            if (!medicineInPackage && rowStaffFees.containsKey(InwardChargeType.Medicine)) {
                medicineFees = ledger.takeStaffFees(InwardChargeType.Medicine,
                        row.getChargeForType(InwardChargeType.Medicine), rowStaffFees.get(InwardChargeType.Medicine),
                        rowTechnicianFees.getOrDefault(InwardChargeType.Medicine, new double[3]),
                        discounts.getOrDefault(InwardChargeType.Medicine, 0.0));
                services = InwardIncomeLedger.withoutStaffFees(services,
                        medicineStaffFees.getOrDefault(id, new HashMap<>()));
            }
            addAdmission(ledger, row,
                    marginAndDiscount.getOrDefault(id, new EnumMap<>(InwardChargeType.class)), discounts,
                    departmentDiscounts, issuedTo(id, issued), services, medicineFees, medicineInPackage);
            moveStaffFees(ledger, row, packageTypes, discounts, rowStaffFees, rowTechnicianFees);
        }

        InwardIncomeLedger.JournalTotals journal = new InwardIncomeLedger.JournalTotals();
        journal.gross = getGrandTotalGross();
        journal.serviceCharge = getGrandTotalServiceCharge();
        journal.serviceDiscount = getGrandTotalDiscount() + getGrandTotalChargeTypeDiscount();
        journal.billLevelDiscount = getGrandTotalBillLevelDiscount();
        journal.adjustment = getGrandTotalAdjustment();
        journal.net = getGrandTotalCharges();
        lines = ledger.buildLines(getAllChargeTypes(), this::getChargeTypeLabel, journal);
        balanceLines = buildBalanceLines();
    }

    private void addAdmission(InwardIncomeLedger ledger, InwardInvoiceJournalRowDto row,
            Map<InwardChargeType, double[]> marginAndDiscount, Map<InwardChargeType, Double> finalBillDiscounts,
            Map<MedicineSource, Double> departmentDiscounts, Map<MedicineSource, double[]> issued,
            Map<String, double[]> medicineServices, double[] medicineFees, boolean packagePriced) {
        Set<InwardChargeType> types = EnumSet.noneOf(InwardChargeType.class);
        types.addAll(row.getChargesByType().keySet());
        types.addAll(marginAndDiscount.keySet());
        types.addAll(finalBillDiscounts.keySet());
        // Issues that net to zero over all departments still move value between them.
        types.add(InwardChargeType.Medicine);
        for (InwardChargeType type : types) {
            double[] md = marginAndDiscount.getOrDefault(type, new double[2]);
            double amount = row.getChargeForType(type);
            double discount = md[1] + finalBillDiscounts.getOrDefault(type, 0.0);
            if (type == InwardChargeType.Medicine) {
                ledger.addMedicine(amount - medicineFees[0], md[0] - medicineFees[1], discount - medicineFees[2],
                        departmentDiscounts, issued, medicineServices, packagePriced);
            } else {
                ledger.addCharge(type, amount, md[0], discount);
            }
        }
    }

    private static void moveStaffFees(InwardIncomeLedger ledger, InwardInvoiceJournalRowDto row,
            Set<InwardChargeType> packageTypes, Map<InwardChargeType, Double> finalBillDiscounts,
            Map<InwardChargeType, double[]> staffFees,
            Map<InwardChargeType, double[]> technicianFees) {
        for (Map.Entry<InwardChargeType, double[]> e : staffFees.entrySet()) {
            InwardChargeType type = e.getKey();
            // Medicine is done with its services; a package type shows the package's price, not the fees.
            if (type != InwardChargeType.Medicine && !packageTypes.contains(type)) {
                ledger.moveStaffFees(type, row.getChargeForType(type), e.getValue(),
                        technicianFees.getOrDefault(type, new double[3]), finalBillDiscounts.getOrDefault(type, 0.0));
            }
        }
        for (InwardChargeType type : packageTypes) {
            if (InwardIncomeLedger.isFeeType(type)) {
                double[] price = {row.getChargeForType(type), 0, 0};
                ledger.moveStaffFees(type, price[0], price,
                        type == InwardChargeType.TechnicianAndParamedicalCharge ? price : new double[3],
                        finalBillDiscounts.getOrDefault(type, 0.0));
            }
        }
    }

    /** All issues less those of the departments that have their own line. */
    private static Map<Long, double[]> otherDepartments(Map<Long, double[]> all,
            Collection<Map<Long, double[]>> shown) {
        Map<Long, double[]> result = new HashMap<>();
        for (Map.Entry<Long, double[]> e : all.entrySet()) {
            double[] rest = e.getValue().clone();
            for (Map<Long, double[]> source : shown) {
                double[] v = source.get(e.getKey());
                if (v != null) {
                    rest[0] -= v[0];
                    rest[1] -= v[1];
                }
            }
            result.put(e.getKey(), rest);
        }
        return result;
    }

    private static Map<MedicineSource, double[]> issuedTo(Long encounterId,
            Map<MedicineSource, Map<Long, double[]>> issued) {
        Map<MedicineSource, double[]> result = new EnumMap<>(MedicineSource.class);
        for (Map.Entry<MedicineSource, Map<Long, double[]>> e : issued.entrySet()) {
            double[] v = e.getValue().get(encounterId);
            if (v != null) {
                result.put(e.getKey(), v);
            }
        }
        return result;
    }

    /**
     * Charge type discounts entered on the final bill, per admission and type:
     * the journal's Charge Type Discount column before it is summed over the
     * types. Medicine by department keeps its own type.
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchFinalBillDiscountsByType(List<PatientEncounter> encounters) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();
        List<Long> finalBillIds = new ArrayList<>();
        for (PatientEncounter enc : encounters) {
            if (enc.getFinalBill() != null && enc.getFinalBill().getId() != null) {
                finalBillIds.add(enc.getFinalBill().getId());
            }
        }
        if (finalBillIds.isEmpty()) {
            return result;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("billIds", finalBillIds);
        List<Object[]> rows = ledgerBillFacade.findObjectArrayByJpql(
                "select bi.bill.patientEncounter.id, bi.inwardChargeType, sum(bi.chargeTypeDiscount)"
                + " from BillItem bi"
                + " where bi.retired = false"
                + " and bi.bill.id in :billIds"
                + " and bi.inwardChargeType is not null"
                + " group by bi.bill.patientEncounter.id, bi.inwardChargeType",
                params, TemporalType.TIMESTAMP);
        if (rows == null) {
            return result;
        }
        for (Object[] r : rows) {
            double value = r[2] == null ? 0.0 : ((Number) r[2]).doubleValue();
            if (value != 0.0) {
                result.computeIfAbsent((Long) r[0], k -> new EnumMap<>(InwardChargeType.class))
                        .merge(feeClassificationService.rowTypeFor((InwardChargeType) r[1]), value, Double::sum);
            }
        }
        return result;
    }

    private List<Line> buildBalanceLines() {
        List<Line> result = new ArrayList<>();
        double balance = getGrandTotalCharges() - getGrandTotalFinalPayment() - getGrandTotalDeposit()
                - getGrandTotalCreditCompanyDue() - getGrandTotalCreditSettlement();
        result.add(balanceLine(LineType.SUBTOTAL, "Net Total", getGrandTotalCharges()));
        result.add(balanceLine(LineType.ITEM, "Less: Final payments received", getGrandTotalFinalPayment()));
        result.add(balanceLine(LineType.ITEM, "Less: Deposits received", getGrandTotalDeposit()));
        result.add(balanceLine(LineType.ITEM, "Less: Credit company due", getGrandTotalCreditCompanyDue()));
        if (Math.abs(getGrandTotalCreditSettlement()) > 0.005) {
            result.add(balanceLine(LineType.ITEM, "Less: Credit settlement", getGrandTotalCreditSettlement()));
        }
        result.add(balanceLine(LineType.TOTAL, "Balance", Math.abs(balance) < 0.005 ? 0.0 : balance));
        return result;
    }

    private static Line balanceLine(LineType type, String label, double value) {
        return new Line(type, label, null, null, null, value);
    }

    private void captureHeading(int count) {
        periodText = dateText(getFromDate(), "00:00") + " to " + dateText(getToDate(), "23:59");
        // The journal filters admitted patients by admission date whatever the basis is.
        boolean byAdmission = "admissionDate".equals(getDateBasis())
                || getAdmissionStatus() == AdmissionStatus.ADMITTED_BUT_NOT_DISCHARGED;
        dateBasisText = byAdmission ? "Admission date" : "Discharge date";
        admissionStatusText = getAdmissionStatus() == null
                ? AdmissionStatus.ANY_STATUS.getLabel() : getAdmissionStatus().getLabel();
        filterText = "Institution: " + (getInstitution() == null ? "All" : getInstitution().getName())
                + " | Site: " + (getSite() == null ? "All" : getSite().getName())
                + " | Department: " + (getDepartment() == null ? "All" : getDepartment().getName())
                + " | Admission type: " + (getAdmissionType() == null ? "All" : getAdmissionType().getName())
                + " | Payment method: " + (getPaymentMethod() == null ? "All" : getPaymentMethod().getLabel());
        inpatientCount = count;
    }

    /** The time is shown only when it cuts the day short. */
    private static String dateText(Date date, String fullDayTime) {
        if (date == null) {
            return "";
        }
        boolean fullDay = new SimpleDateFormat("HH:mm").format(date).equals(fullDayTime);
        return new SimpleDateFormat(fullDay ? "dd MMM yyyy" : "dd MMM yyyy HH:mm").format(date);
    }

    @Override
    public void makeNull() {
        super.makeNull();
        lines = null;
        balanceLines = null;
    }

    @Override
    public String navigateToReport() {
        makeNull();
        return "/inward/inward_report_income_ledger?faces-redirect=true";
    }

    // -------------------------------------------------------------------------
    // Excel
    // -------------------------------------------------------------------------

    public void exportToExcel() {
        if (nothingToExport()) {
            return;
        }
        byte[] content;
        try {
            content = buildExcel();
        } catch (IOException | RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Inpatient Income Ledger Excel export failed", e);
            JsfUtil.addErrorMessage("Could not create the Excel file");
            return;
        }
        download("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", FILE_NAME + ".xlsx", content);
    }

    private byte[] buildExcel() throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
                ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("Income Ledger");
            Map<LineType, CellStyle[]> styles = new EnumMap<>(LineType.class);
            for (LineType type : LineType.values()) {
                styles.put(type, lineStyles(workbook, type));
            }

            int r = 0;
            textRow(sheet, r++, REPORT_NAME, excelStyle(workbook, true, null, false));
            textRow(sheet, r++, dateBasisText + ": " + periodText, null);
            textRow(sheet, r++, "Admission status: " + admissionStatusText, null);
            textRow(sheet, r++, "Number of inpatients: " + inpatientCount, null);
            textRow(sheet, r++, filterText, null);
            r++;

            int headerIndex = r;
            Row header = sheet.createRow(r++);
            XSSFCellStyle headText = excelStyle(workbook, true, "D9E1F2", false);
            XSSFCellStyle headNumber = excelStyle(workbook, true, "D9E1F2", true);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(i == 0 ? headText : headNumber);
            }

            for (Line line : lines) {
                lineRow(sheet, r++, line, line.getNet(), styles.get(line.getType()));
                if (line.getType() == LineType.SUBTOTAL) {
                    r++;
                }
            }
            r++;

            lineRow(sheet, r++, new Line(LineType.SECTION, "Balances", null, null, null, null), null,
                    styles.get(LineType.SECTION));
            for (Line line : balanceLines) {
                // In the sheet a deduction is negative, so the column adds up. + 0.0 turns -0.0 into 0.0.
                Double value = line.getType() == LineType.ITEM ? -line.getNet() + 0.0 : line.getNet();
                LineType look = line.getType() == LineType.TOTAL ? LineType.NET : line.getType();
                lineRow(sheet, r++, line, value, styles.get(look));
            }

            sheet.setColumnWidth(0, 44 * 256);
            for (int i = 1; i < HEADERS.length; i++) {
                sheet.setColumnWidth(i, 18 * 256);
            }
            sheet.setRepeatingRows(new CellRangeAddress(headerIndex, headerIndex, -1, -1));
            sheet.setFitToPage(true);
            sheet.getPrintSetup().setPaperSize(PrintSetup.A4_PAPERSIZE);
            sheet.getPrintSetup().setLandscape(false);
            sheet.getPrintSetup().setFitWidth((short) 1);
            sheet.getPrintSetup().setFitHeight((short) 0);
            workbook.write(buffer);
            return buffer.toByteArray();
        }
    }

    /** {style of the Service cell, style of the value cells} */
    private static CellStyle[] lineStyles(XSSFWorkbook workbook, LineType type) {
        boolean bold = isBold(type);
        String fill = type == LineType.SECTION ? "EAF1DD" : type == LineType.NET ? "FFF2CC" : null;
        XSSFCellStyle text = excelStyle(workbook, bold, fill, false);
        XSSFCellStyle number = excelStyle(workbook, bold, fill, true);
        if (type == LineType.ITEM) {
            text.setIndention((short) 2);
        }
        for (XSSFCellStyle s : new XSSFCellStyle[]{text, number}) {
            if (type == LineType.SUBTOTAL || type == LineType.TOTAL || type == LineType.NET) {
                s.setBorderTop(BorderStyle.THIN);
            }
            if (type == LineType.NET) {
                s.setBorderBottom(BorderStyle.DOUBLE);
            }
        }
        return new CellStyle[]{text, number};
    }

    private static XSSFCellStyle excelStyle(XSSFWorkbook workbook, boolean bold, String fill, boolean number) {
        XSSFCellStyle style = workbook.createCellStyle();
        if (bold) {
            XSSFFont font = workbook.createFont();
            font.setBold(true);
            style.setFont(font);
        }
        if (fill != null) {
            int rgb = Integer.parseInt(fill, 16);
            style.setFillForegroundColor(new XSSFColor(
                    new byte[]{(byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb}, null));
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        if (number) {
            style.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
            style.setAlignment(HorizontalAlignment.RIGHT);
        }
        return style;
    }

    private static void textRow(XSSFSheet sheet, int index, String text, CellStyle style) {
        Cell cell = sheet.createRow(index).createCell(0);
        cell.setCellValue(text);
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    private static void lineRow(XSSFSheet sheet, int index, Line line, Double net, CellStyle[] styles) {
        Row row = sheet.createRow(index);
        Cell label = row.createCell(0);
        label.setCellValue(line.getLabel());
        label.setCellStyle(styles[0]);
        Double[] values = {line.getAmount(), line.getServiceCharge(), line.getDiscount(), net};
        for (int i = 0; i < values.length; i++) {
            Cell cell = row.createCell(i + 1);
            cell.setCellStyle(styles[1]);
            if (values[i] != null) {
                cell.setCellValue(values[i]);
            }
        }
    }

    private static boolean isBold(LineType type) {
        return type != LineType.ITEM && type != LineType.DEDUCTION;
    }

    // -------------------------------------------------------------------------
    // PDF, A4 portrait
    // -------------------------------------------------------------------------

    public void exportToPdf() {
        if (nothingToExport()) {
            return;
        }
        byte[] content;
        try {
            content = buildPdf();
        } catch (DocumentException | RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Inpatient Income Ledger PDF export failed", e);
            JsfUtil.addErrorMessage("Could not create the PDF file");
            return;
        }
        download("application/pdf", FILE_NAME + ".pdf", content);
    }

    private byte[] buildPdf() throws DocumentException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 28, 28, 28, 28);
        PdfWriter.getInstance(document, buffer);
        document.open();
        document.add(new Paragraph(REPORT_NAME, pdfFont(13, true, BaseColor.BLACK)));
        document.add(new Paragraph(dateBasisText + ": " + periodText + "   |   Admission status: "
                + admissionStatusText + "   |   Inpatients: " + inpatientCount, pdfFont(8, false, BaseColor.BLACK)));
        document.add(new Paragraph(filterText, pdfFont(8, false, BaseColor.BLACK)));

        PdfPTable table = new PdfPTable(HEADERS.length);
        table.setWidthPercentage(100);
        table.setSpacingBefore(8);
        table.setWidths(new float[]{36, 16, 16, 16, 16});
        for (int i = 0; i < HEADERS.length; i++) {
            pdfCell(table, HEADERS[i], i > 0, pdfFont(8, true, BaseColor.BLACK), rgb(0xE3E9EF), 0, 1);
        }
        table.setHeaderRows(1);
        for (Line line : lines) {
            pdfLine(table, line, HEADERS.length);
        }
        document.add(table);

        PdfPTable balances = new PdfPTable(2);
        balances.setWidthPercentage(52);
        balances.setHorizontalAlignment(Element.ALIGN_LEFT);
        balances.setSpacingBefore(10);
        balances.setKeepTogether(true);
        balances.setWidths(new float[]{36, 16});
        pdfLine(balances, new Line(LineType.SECTION, "Balances", null, null, null, null), 2);
        for (Line line : balanceLines) {
            pdfLine(balances, line, 2);
        }
        document.add(balances);
        document.close();
        return buffer.toByteArray();
    }

    private static void pdfLine(PdfPTable table, Line line, int columns) {
        LineType type = line.getType();
        BaseColor fill = null;
        if (type == LineType.SECTION) {
            fill = rgb(0xDCEBF7);
        } else if (type == LineType.SUBTOTAL) {
            fill = rgb(0xF4F7F9);
        } else if (type == LineType.TOTAL) {
            fill = rgb(0xE9EEF2);
        } else if (type == LineType.NET) {
            fill = rgb(0x1F5F8B);
        }
        com.itextpdf.text.Font font = pdfFont(8, isBold(type), type == LineType.NET ? BaseColor.WHITE : BaseColor.BLACK);
        if (type == LineType.SECTION) {
            pdfCell(table, line.getLabel(), false, font, fill, 0, columns);
            return;
        }
        pdfCell(table, line.getLabel(), false, font, fill, type == LineType.ITEM ? 10 : 0, 1);
        if (columns > 2) {
            pdfCell(table, moneyText(line.getAmount()), true, font, fill, 0, 1);
            pdfCell(table, moneyText(line.getServiceCharge()), true, font, fill, 0, 1);
            pdfCell(table, moneyText(line.getDiscount()), true, font, fill, 0, 1);
        }
        pdfCell(table, moneyText(line.getNet()), true, font, fill, 0, 1);
    }

    /** BaseColor(int) reads the top byte as opacity, so a plain RGB value would be invisible. */
    private static BaseColor rgb(int value) {
        return new BaseColor(0xFF000000 | value);
    }

    private static String moneyText(Double value) {
        return value == null ? "" : String.format("%,.2f", value);
    }

    private static com.itextpdf.text.Font pdfFont(float size, boolean bold, BaseColor color) {
        return new com.itextpdf.text.Font(com.itextpdf.text.Font.FontFamily.HELVETICA, size,
                bold ? com.itextpdf.text.Font.BOLD : com.itextpdf.text.Font.NORMAL, color);
    }

    private static void pdfCell(PdfPTable table, String text, boolean right, com.itextpdf.text.Font font,
            BaseColor fill, float indent, int columns) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(right ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
        cell.setColspan(columns);
        cell.setPaddingLeft(4 + indent);
        cell.setPaddingRight(4);
        cell.setPaddingTop(1.5f);
        cell.setPaddingBottom(3);
        cell.setBorderColor(rgb(0xCFD6DD));
        if (fill != null) {
            cell.setBackgroundColor(fill);
        }
        table.addCell(cell);
    }

    // -------------------------------------------------------------------------
    // Download
    // -------------------------------------------------------------------------

    private boolean nothingToExport() {
        if (lines == null || lines.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing to export. Process the report first.");
            return true;
        }
        return false;
    }

    /** The file is complete before the response is touched, so a failed export never sends half a file. */
    private void download(String contentType, String fileName, byte[] content) {
        FacesContext context = FacesContext.getCurrentInstance();
        HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
        response.reset();
        response.setContentType(contentType);
        response.setHeader("Content-Disposition", "attachment; filename=" + fileName);
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setContentLength(content.length);
        try (OutputStream out = response.getOutputStream()) {
            out.write(content);
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Inpatient Income Ledger download was interrupted", e);
        }
        context.responseComplete();
    }

    // -------------------------------------------------------------------------
    // Getters
    // -------------------------------------------------------------------------

    public List<Line> getLines() { return lines; }
    public List<Line> getBalanceLines() { return balanceLines; }
    public String getPeriodText() { return periodText; }
    public String getDateBasisText() { return dateBasisText; }
    public String getAdmissionStatusText() { return admissionStatusText; }
    public String getFilterText() { return filterText; }
    public int getInpatientCount() { return inpatientCount; }
}
