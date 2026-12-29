package com.divudi.bean.common;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.ReportTemplateRow;
import com.divudi.core.data.ReportTemplateRowBundle;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.primefaces.model.StreamedContent;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Cashier Summary Excel and PDF exports include the Channel Paid Bookings,
 * Cancellations and Refunds sections (#26771, #26773, #26776), and a Multiple
 * Payment Methods bill shows each part under its own method.
 */
public class CashierSummaryChannelExportTest {

    private static ReportTemplateRowBundle channelBundle(String type, String name, BillTypeAtomic bta,
            String billNo, double net, double cash, double card) {
        Person person = new Person();
        person.setName("Patient " + billNo);
        Patient patient = new Patient();
        patient.setPerson(person);

        Bill bill = new BilledBill();
        bill.setDeptId(billNo);
        bill.setBillTypeAtomic(bta);
        bill.setCreatedAt(new Date());
        bill.setNetTotal(net);
        bill.setPatient(patient);

        ReportTemplateRow row = new ReportTemplateRow();
        row.setBill(bill);
        row.setCashValue(cash);
        row.setCardValue(card);

        List<ReportTemplateRow> rows = new ArrayList<>();
        rows.add(row);
        ReportTemplateRowBundle b = new ReportTemplateRowBundle();
        b.setReportTemplateRows(rows);
        b.calculateTotalsWithCredit();
        b.setBundleType(type);
        b.setName(name);
        return b;
    }

    private static ReportTemplateRowBundle cashierSummaryBundle() {
        ReportTemplateRowBundle root = new ReportTemplateRowBundle();
        root.setName("Cashier Summary Report");
        // A Multiple Payment Methods booking: Cash 5,000 + Card 3,000
        root.getBundles().add(channelBundle("ChannelBookingsWithPayment", "Channel Paid Bookings",
                BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT, "CHB-MPM-1", 8000, 5000, 3000));
        root.getBundles().add(channelBundle("ChannelBookingsCancellation", "Channel Paid Bookings Cancellations",
                BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT, "CHC-1", -2500, -2500, 0));
        root.getBundles().add(channelBundle("ChannelBookingsRefunds", "Channel Paid Bookings Refunds",
                BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT, "CHR-1", -1500, 0, -1500));
        return root;
    }

    private static void inject(Object target, String field, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static byte[] bytes(StreamedContent sc) throws Exception {
        assertNotNull(sc);
        try (InputStream in = sc.getStream().get(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    @Test
    public void excelExportHasTheThreeChannelSections() throws Exception {
        ExcelController excel = new ExcelController();
        inject(excel, "sessionController", new SessionController());
        inject(excel, "searchController", new SearchController());

        byte[] data = bytes(excel.createExcelForBundle(cashierSummaryBundle(), new Date(), new Date()));

        StringBuilder text = new StringBuilder();
        try (XSSFWorkbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(data))) {
            XSSFSheet sheet = wb.getSheetAt(0);
            for (Row r : sheet) {
                for (Cell c : r) {
                    text.append(c.toString()).append(" | ");
                }
                text.append('\n');
            }
        }
        String s = text.toString();
        assertTrue(s.contains("Channel Paid Bookings |"), "Paid Bookings section");
        assertTrue(s.contains("Channel Paid Bookings Cancellations"), "Cancellations section");
        assertTrue(s.contains("Channel Paid Bookings Refunds"), "Refunds section");
        assertTrue(s.contains("CHB-MPM-1") && s.contains("CHC-1") && s.contains("CHR-1"), "bill numbers");
        assertTrue(s.contains("5000.0") && s.contains("3000.0"), "Multiple Payment Methods parts in Cash and Card");
    }

    @Test
    public void pdfExportHasTheThreeChannelSections() throws Exception {
        PdfController pdf = new PdfController();
        byte[] data = bytes(pdf.createPdfForBundle(cashierSummaryBundle(), PageSize.A4, false));

        StringBuilder text = new StringBuilder();
        try (PdfDocument doc = new PdfDocument(new PdfReader(new java.io.ByteArrayInputStream(data)))) {
            for (int i = 1; i <= doc.getNumberOfPages(); i++) {
                text.append(PdfTextExtractor.getTextFromPage(doc.getPage(i))).append('\n');
            }
        }
        String s = text.toString();
        assertFalse(s.contains("Data for unknown type"), "no unknown-type placeholder");
        assertTrue(s.contains("Channel Paid Bookings Cancellations"), "Cancellations section");
        assertTrue(s.contains("Channel Paid Bookings Refunds"), "Refunds section");
        // Narrow PDF columns wrap long bill numbers over lines, so check the bill types and number parts
        assertTrue(s.contains("CHANNEL_BOOKING_WITH_PAYMENT"), "Paid Bookings rows");
        assertTrue(s.contains("CHANNEL_CANCELLATION_WITH_PAYMENT"), "Cancellation rows");
        assertTrue(s.contains("CHANNEL_REFUND_WITH_PAYMENT"), "Refund rows");
        assertTrue(s.contains("MPM-1") && s.contains("CHC-") && s.contains("CHR-"), "bill numbers");
        assertTrue(s.contains("5,000.00") && s.contains("3,000.00"), "Multiple Payment Methods parts in Cash and Card");
    }
}
