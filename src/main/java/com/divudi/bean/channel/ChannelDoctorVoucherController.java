package com.divudi.bean.channel;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.ChannelDoctorVoucherGroup;
import com.divudi.core.data.ChannelDoctorVoucherRow;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.OnlineBooking;
import com.divudi.core.entity.Staff;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.ProfessionalPaymentService;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Data and PDF export for the channel doctor payment summary voucher (the
 * printed voucher) and the detailed voucher (one row for each patient).
 * Both vouchers are used by the Pay Doctor page, the Pay Session pages and the
 * payment reprint page when the configuration option
 * {@link #CONFIG_KEY} is on.
 */
@Named
@RequestScoped
public class ChannelDoctorVoucherController implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final String CONFIG_KEY
            = "Channel Doctor Payment - Print Summary Voucher and Show Detailed Voucher";

    @EJB
    private ProfessionalPaymentService professionalPaymentService;

    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private SessionController sessionController;

    private final Map<Long, List<ChannelDoctorVoucherGroup>> groupsByBillId = new HashMap<>();

    public boolean isEnabled() {
        return configOptionApplicationController.getBooleanValueByKey(CONFIG_KEY, false);
    }

    public List<ChannelDoctorVoucherGroup> groups(Bill bill) {
        if (bill == null || bill.getId() == null) {
            return new ArrayList<>();
        }
        return groupsByBillId.computeIfAbsent(bill.getId(),
                id -> professionalPaymentService.groupChannelPaymentBillItemsByService(bill));
    }

    public int totalPatients(Bill bill) {
        int count = 0;
        for (ChannelDoctorVoucherGroup g : groups(bill)) {
            count += g.getPatientCount();
        }
        return count;
    }

    /**
     * Running row number across all service groups (1-based).
     */
    public int rowNo(Bill bill, int groupIndex, int itemIndex) {
        List<ChannelDoctorVoucherGroup> gs = groups(bill);
        int before = 0;
        for (int i = 0; i < groupIndex && i < gs.size(); i++) {
            before += gs.get(i).getPatientCount();
        }
        return before + itemIndex + 1;
    }

    public double totalAmount(Bill bill) {
        BigDecimal total = BigDecimal.ZERO;
        for (ChannelDoctorVoucherGroup g : groups(bill)) {
            total = total.add(g.getExactSubtotal());
        }
        return total.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * One rounding rule for every printed amount: two decimals, half up.
     * The numeric Net Total and the amount in words both use it, so they
     * always agree.
     */
    public static double roundMoney(double amount) {
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    public Date sessionPeriodFrom(Bill bill) {
        Date from = null;
        for (ChannelDoctorVoucherGroup g : groups(bill)) {
            for (ChannelDoctorVoucherRow r : g.getRows()) {
                Date d = sessionDateOf(r.getBillItem());
                if (d != null && (from == null || d.before(from))) {
                    from = d;
                }
            }
        }
        return from;
    }

    public Date sessionPeriodTo(Bill bill) {
        Date to = null;
        for (ChannelDoctorVoucherGroup g : groups(bill)) {
            for (ChannelDoctorVoucherRow r : g.getRows()) {
                Date d = sessionDateOf(r.getBillItem());
                if (d != null && (to == null || d.after(to))) {
                    to = d;
                }
            }
        }
        return to;
    }

    public String amountInWords(double amount) {
        return CommonFunctions.convertToWord(roundMoney(Math.abs(amount)));
    }

    public String patientNameOf(BillItem paymentBillItem) {
        BillItem booked = paymentBillItem == null ? null : paymentBillItem.getReferanceBillItem();
        Bill bookedBill = booked == null ? null : booked.getBill();
        if (bookedBill == null) {
            return "";
        }
        if (bookedBill.getPatientEncounter() != null
                && bookedBill.getPatientEncounter().getPatient() != null
                && bookedBill.getPatientEncounter().getPatient().getPerson() != null) {
            return bookedBill.getPatientEncounter().getPatient().getPerson().getNameWithTitle();
        }
        if (bookedBill.getPatient() != null && bookedBill.getPatient().getPerson() != null) {
            return bookedBill.getPatient().getPerson().getNameWithTitle();
        }
        // Completed online bookings have no patient; the name is on the
        // online booking of the pending bill (see channel-online-booking-bills.md).
        OnlineBooking ob = bookedBill.getReferenceBill() == null ? null : bookedBill.getReferenceBill().getOnlineBooking();
        if (ob != null && ob.getPatientName() != null) {
            String title = ob.getTitle() == null || ob.getTitle().trim().isEmpty() ? "" : ob.getTitle().trim() + " ";
            return title + ob.getPatientName().trim();
        }
        return "";
    }

    /**
     * The paid doctor. Pay Session bills are saved without the staff, so
     * fall back to the staff of the paid fees.
     */
    public Staff payeeOf(Bill bill) {
        if (bill == null) {
            return null;
        }
        if (bill.getStaff() != null) {
            return bill.getStaff();
        }
        if (bill.getToStaff() != null) {
            return bill.getToStaff();
        }
        for (ChannelDoctorVoucherGroup g : groups(bill)) {
            for (ChannelDoctorVoucherRow r : g.getRows()) {
                for (BillItem bi : r.getPaymentBillItems()) {
                    if (bi.getPaidForBillFee() != null && bi.getPaidForBillFee().getStaff() != null) {
                        return bi.getPaidForBillFee().getStaff();
                    }
                }
            }
        }
        return null;
    }

    public String payeeNameOf(Bill bill) {
        Staff s = payeeOf(bill);
        if (s == null || s.getPerson() == null) {
            return "";
        }
        return s.getPerson().getNameWithTitle();
    }

    public String specialityNameOf(Bill bill) {
        Staff s = payeeOf(bill);
        if (s == null || s.getSpeciality() == null) {
            return "";
        }
        return s.getSpeciality().getName();
    }

    private static Date sessionDateOf(BillItem paymentBillItem) {
        BillSession bs = bookedSessionOf(paymentBillItem);
        return bs == null ? null : bs.getSessionDate();
    }

    private static BillSession bookedSessionOf(BillItem paymentBillItem) {
        BillItem booked = paymentBillItem == null ? null : paymentBillItem.getReferanceBillItem();
        return booked == null ? null : booked.getBillSession();
    }

    // ------------------------------------------------------------------
    // Detailed voucher PDF
    // ------------------------------------------------------------------
    public void downloadDetailedPdf(Bill bill) {
        downloadDetailedPdf(bill, false);
    }

    /**
     * @param duplicate true on the reprint page: the PDF shows "**Duplicate**",
     * the same as the detailed voucher on the screen.
     */
    public void downloadDetailedPdf(Bill bill, boolean duplicate) {
        if (bill == null || bill.getId() == null) {
            JsfUtil.addErrorMessage("No payment bill to export");
            return;
        }
        FacesContext facesContext = FacesContext.getCurrentInstance();
        ExternalContext externalContext = facesContext.getExternalContext();
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            writeDetailedPdf(bill, duplicate, baos);
            byte[] pdfBytes = baos.toByteArray();
            String billNo = bill.getDeptId() == null ? String.valueOf(bill.getId()) : bill.getDeptId();
            String fileName = "Channel_Doctor_Payment_Voucher_" + billNo.replaceAll("[^A-Za-z0-9_-]", "_") + "_Detailed.pdf";
            externalContext.responseReset();
            externalContext.setResponseContentType("application/pdf");
            externalContext.setResponseContentLength(pdfBytes.length);
            externalContext.setResponseHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
            OutputStream out = externalContext.getResponseOutputStream();
            out.write(pdfBytes);
            out.flush();
            facesContext.responseComplete();
        } catch (Exception e) {
            Logger.getLogger(ChannelDoctorVoucherController.class.getName()).log(Level.SEVERE,
                    "Error exporting channel doctor detailed voucher to PDF", e);
            JsfUtil.addErrorMessage("Failed to generate PDF: " + e.getMessage());
        }
    }

    private void writeDetailedPdf(Bill bill, boolean duplicate, OutputStream os) throws DocumentException {
        DecimalFormat money = new DecimalFormat("#,##0.00");
        money.setRoundingMode(RoundingMode.HALF_UP);
        SimpleDateFormat shortDate = new SimpleDateFormat("dd/MM/yyyy");
        SimpleDateFormat longDate = new SimpleDateFormat("dd MMMM yyyy");
        SimpleDateFormat dateTime = new SimpleDateFormat("dd MMM yyyy HH:mm:ss");

        Font hospFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13);
        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
        Font metaFont = FontFactory.getFont(FontFactory.HELVETICA, 9);
        Font headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f);
        Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 8.5f);
        Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f);
        Font netFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
        Font smallFont = FontFactory.getFont(FontFactory.HELVETICA, 8.5f);

        String voucherNo = bill.getDeptId() == null ? "" : bill.getDeptId();
        Document document = new Document(PageSize.A4, 34f, 34f, 34f, 40f);
        PdfWriter writer = PdfWriter.getInstance(document, os);
        writer.setPageEvent(new FooterEvent("Voucher No : " + voucherNo));
        document.open();

        String hospital = bill.getInstitution() != null && bill.getInstitution().getName() != null
                ? bill.getInstitution().getName() : "";
        Paragraph p = new Paragraph(hospital, hospFont);
        p.setAlignment(Element.ALIGN_CENTER);
        document.add(p);
        p = new Paragraph("CHANNEL DOCTOR PAYMENT VOUCHER", titleFont);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setSpacingAfter(4f);
        document.add(p);
        if (duplicate) {
            p = new Paragraph("**Duplicate**", titleFont);
            p.setAlignment(Element.ALIGN_CENTER);
            document.add(p);
        }
        if (bill.isCancelled()) {
            p = new Paragraph("**Cancelled**", titleFont);
            p.setAlignment(Element.ALIGN_CENTER);
            document.add(p);
        }

        Date from = sessionPeriodFrom(bill);
        Date to = sessionPeriodTo(bill);
        PdfPTable meta = new PdfPTable(new float[]{1.3f, 4f});
        meta.setWidthPercentage(100);
        meta.setSpacingBefore(6f);
        addMeta(meta, "Voucher No", voucherNo, metaFont);
        addMeta(meta, "Date", bill.getBillDate() == null ? "" : longDate.format(bill.getBillDate()), metaFont);
        addMeta(meta, "Speciality", specialityNameOf(bill), metaFont);
        addMeta(meta, "Payee", payeeNameOf(bill), metaFont);
        if (from != null) {
            addMeta(meta, "Session Period", shortDate.format(from) + " to " + shortDate.format(to), metaFont);
        }
        addMeta(meta, "Payment Method", bill.getPaymentMethod() == null ? "" : bill.getPaymentMethod().getLabel(), metaFont);
        document.add(meta);

        PdfPTable table = new PdfPTable(new float[]{0.7f, 1.7f, 1f, 2.3f, 5.2f, 1.8f, 1.9f});
        table.setWidthPercentage(100);
        table.setSpacingBefore(8f);
        table.setHeaderRows(1);
        String[] heads = {"No", "Session Date", "Ch. No", "Bill No", "Patient Name", "Service", "Amount (Rs)"};
        for (int i = 0; i < heads.length; i++) {
            PdfPCell c = new PdfPCell(new Phrase(heads[i], headFont));
            c.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            c.setPadding(3f);
            c.setHorizontalAlignment(i == 6 ? Element.ALIGN_RIGHT : (i == 2 ? Element.ALIGN_CENTER : Element.ALIGN_LEFT));
            table.addCell(c);
        }

        int n = 0;
        BigDecimal exactTotal = BigDecimal.ZERO;
        for (ChannelDoctorVoucherGroup g : groups(bill)) {
            PdfPCell gc = new PdfPCell(new Phrase(g.getHeading(), boldFont));
            gc.setColspan(7);
            gc.setBorder(Rectangle.BOTTOM);
            gc.setBackgroundColor(new Color(240, 240, 240));
            gc.setPadding(3f);
            table.addCell(gc);
            for (ChannelDoctorVoucherRow r : g.getRows()) {
                BillItem bi = r.getBillItem();
                n++;
                BillSession bs = bookedSessionOf(bi);
                Bill booked = bi.getReferanceBillItem() == null ? null : bi.getReferanceBillItem().getBill();
                addCell(table, String.valueOf(n), cellFont, Element.ALIGN_LEFT);
                addCell(table, bs == null || bs.getSessionDate() == null ? "" : shortDate.format(bs.getSessionDate()), cellFont, Element.ALIGN_LEFT);
                addCell(table, bs == null ? "" : String.valueOf(bs.getSerialNo()), cellFont, Element.ALIGN_CENTER);
                addCell(table, booked == null || booked.getDeptId() == null ? "" : booked.getDeptId(), cellFont, Element.ALIGN_LEFT);
                addCell(table, patientNameOf(bi), cellFont, Element.ALIGN_LEFT);
                addCell(table, g.getServiceName(), cellFont, Element.ALIGN_LEFT);
                addCell(table, money.format(r.getAmount()), cellFont, Element.ALIGN_RIGHT);
            }
            PdfPCell sl = new PdfPCell(new Phrase(g.getServiceName() + " Sub Total", boldFont));
            sl.setColspan(6);
            sl.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            sl.setPadding(3f);
            table.addCell(sl);
            PdfPCell sv = new PdfPCell(new Phrase(money.format(g.getSubtotal()), boldFont));
            sv.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            sv.setHorizontalAlignment(Element.ALIGN_RIGHT);
            sv.setPadding(3f);
            table.addCell(sv);
            exactTotal = exactTotal.add(g.getExactSubtotal());
        }
        double total = exactTotal.setScale(2, RoundingMode.HALF_UP).doubleValue();
        document.add(table);

        PdfPTable end = new PdfPTable(new float[]{3f, 1f});
        end.setWidthPercentage(100);
        end.setSpacingBefore(12f);
        end.setKeepTogether(true);
        PdfPCell nl = new PdfPCell(new Phrase("Net Total", netFont));
        nl.setBorder(Rectangle.TOP);
        nl.setPaddingTop(4f);
        end.addCell(nl);
        PdfPCell nv = new PdfPCell(new Phrase(money.format(total), netFont));
        nv.setBorder(Rectangle.TOP);
        nv.setHorizontalAlignment(Element.ALIGN_RIGHT);
        nv.setPaddingTop(4f);
        end.addCell(nv);
        addFullRow(end, new Phrase("Total Patients : " + n, smallFont));
        addFullRow(end, new Phrase("Amount in words :", boldFont));
        addFullRow(end, new Phrase("***" + amountInWords(total) + " only.***", boldFont));

        PdfPTable sig1 = new PdfPTable(2);
        sig1.setWidthPercentage(100);
        sig1.addCell(signature("Prepared By: " + userName(bill), smallFont));
        sig1.addCell(signature(payeeNameOf(bill), smallFont));
        PdfPCell s1 = new PdfPCell(sig1);
        s1.setColspan(2);
        s1.setBorder(Rectangle.NO_BORDER);
        s1.setPaddingTop(28f);
        end.addCell(s1);

        PdfPTable sig2 = new PdfPTable(3);
        sig2.setWidthPercentage(100);
        sig2.addCell(signature("Checked By", smallFont));
        sig2.addCell(signature("Approved By", smallFont));
        sig2.addCell(signature("Approved By", smallFont));
        PdfPCell s2 = new PdfPCell(sig2);
        s2.setColspan(2);
        s2.setBorder(Rectangle.NO_BORDER);
        s2.setPaddingTop(24f);
        end.addCell(s2);

        String printedBy = sessionController.getLoggedUser() != null
                && sessionController.getLoggedUser().getWebUserPerson() != null
                ? sessionController.getLoggedUser().getWebUserPerson().getName() : "";
        PdfPTable printed = new PdfPTable(2);
        printed.setWidthPercentage(100);
        PdfPCell pb = new PdfPCell(new Phrase("Printed by : " + printedBy, smallFont));
        pb.setBorder(Rectangle.NO_BORDER);
        printed.addCell(pb);
        PdfPCell pd = new PdfPCell(new Phrase("Printed Date : " + dateTime.format(new Date()), smallFont));
        pd.setBorder(Rectangle.NO_BORDER);
        pd.setHorizontalAlignment(Element.ALIGN_RIGHT);
        printed.addCell(pd);
        PdfPCell pr = new PdfPCell(printed);
        pr.setColspan(2);
        pr.setBorder(Rectangle.NO_BORDER);
        pr.setPaddingTop(14f);
        end.addCell(pr);
        document.add(end);

        document.close();
    }

    private String userName(Bill bill) {
        if (bill.getCreater() != null && bill.getCreater().getWebUserPerson() != null) {
            return bill.getCreater().getWebUserPerson().getName();
        }
        return "";
    }

    private static void addMeta(PdfPTable t, String key, String value, Font f) {
        PdfPCell k = new PdfPCell(new Phrase(key, f));
        k.setBorder(Rectangle.NO_BORDER);
        k.setPadding(0.8f);
        t.addCell(k);
        PdfPCell v = new PdfPCell(new Phrase(": " + (value == null ? "" : value), f));
        v.setBorder(Rectangle.NO_BORDER);
        v.setPadding(0.8f);
        t.addCell(v);
    }

    private static void addCell(PdfPTable t, String text, Font f, int align) {
        PdfPCell c = new PdfPCell(new Phrase(text == null ? "" : text, f));
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(new Color(210, 210, 210));
        c.setHorizontalAlignment(align);
        c.setPadding(2.5f);
        t.addCell(c);
    }

    private static void addFullRow(PdfPTable t, Phrase phrase) {
        PdfPCell c = new PdfPCell(phrase);
        c.setColspan(2);
        c.setBorder(Rectangle.NO_BORDER);
        c.setPaddingTop(3f);
        t.addCell(c);
    }

    private static PdfPCell signature(String label, Font f) {
        PdfPCell c = new PdfPCell(new Phrase("--------------------------------------------\n" + label, f));
        c.setBorder(Rectangle.NO_BORDER);
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        return c;
    }

    /**
     * Writes "Voucher No : X" and "Page n of m" at the foot of each page.
     */
    private static class FooterEvent extends PdfPageEventHelper {

        private final String leftText;
        private PdfTemplate totalPages;
        private BaseFont baseFont;

        FooterEvent(String leftText) {
            this.leftText = leftText;
        }

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            totalPages = writer.getDirectContent().createTemplate(30, 12);
            try {
                baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
            } catch (Exception e) {
                Logger.getLogger(ChannelDoctorVoucherController.class.getName()).log(Level.WARNING, "Footer font", e);
            }
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            if (baseFont == null) {
                return;
            }
            PdfContentByte cb = writer.getDirectContent();
            // Box round the page content, as on the printed voucher.
            cb.setLineWidth(0.8f);
            cb.rectangle(document.left() - 10f, document.bottom() - 8f,
                    (document.right() - document.left()) + 20f, (document.top() - document.bottom()) + 18f);
            cb.stroke();
            float y = document.bottom() - 20f;
            Font f = new Font(baseFont, 8);
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT, new Phrase(leftText, f), document.left(), y, 0);
            String pageText = "Page " + writer.getPageNumber() + " of ";
            float textWidth = baseFont.getWidthPoint(pageText, 8);
            float x = document.right() - textWidth - 12f;
            cb.beginText();
            cb.setFontAndSize(baseFont, 8);
            cb.setTextMatrix(x, y);
            cb.showText(pageText);
            cb.endText();
            cb.addTemplate(totalPages, x + textWidth, y);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            if (baseFont == null) {
                return;
            }
            totalPages.beginText();
            totalPages.setFontAndSize(baseFont, 8);
            totalPages.setTextMatrix(0, 0);
            totalPages.showText(String.valueOf(writer.getPageNumber() - 1));
            totalPages.endText();
        }
    }
}
