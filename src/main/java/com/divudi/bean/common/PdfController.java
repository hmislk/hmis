package com.divudi.bean.common;
import com.divudi.bean.channel.ChannelReportController;
import com.divudi.bean.channel.ChannelReportTemplateController.ChannelReportColumnModelBundle;
import com.divudi.bean.channel.ChannelReportController.PaymentMethodFlags;
import com.divudi.bean.hr.StaffImageController;
import com.divudi.bean.lab.CommonReportItemController;
import com.divudi.bean.lab.PatientInvestigationController;

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channel;

import javax.inject.Named;
import javax.enterprise.context.RequestScoped;

import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;

import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.data.ReportTemplateRowBundle;

import javax.inject.Inject;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.InvestigationItemValueType;
import com.divudi.core.data.ReportItemType;
import com.divudi.core.data.ChannelDoctorPaymentLine;
import com.divudi.core.data.ReportTemplateRow;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.inward.PatientRoom;
import com.divudi.core.entity.inward.RoomFacilityCharge;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.lab.CommonReportItem;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.entity.lab.PatientSampleComponant;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.itextpdf.kernel.pdf.canvas.draw.SolidLine;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.itextpdf.html2pdf.HtmlConverter;
import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.io.image.ImageData;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.colors.Color;
import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.*;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.Style;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.element.AreaBreak;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.LineSeparator;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.AreaBreakType;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;

import java.util.function.Supplier;
import com.itextpdf.kernel.colors.DeviceGray;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Div;

/**
 *
 * @author Dr M H B Ariyaratne buddhika.ari@gmail.com
 *
 */
@Named
@RequestScoped
public class PdfController {

    @Inject
    StaffImageController staffImageController;
    @Inject
    CommonReportItemController commonReportItemController;
    @Inject
    PatientInvestigationController patientInvestigationController;
    @Inject
    SearchController searchController;
    @Inject
    SessionController sessionController;
    @Inject
    WebUserController webUserController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    /**
     * Creates a new instance of PdfController
     */
    public PdfController() {
    }
    /**
     * Builds the immutable, full-replacement Final Bill PDF snapshot for an
     * approved Inward Final Bill (issue #23848). Content mirrors, in a single
     * document, everything that used to be spread across the live "Final
     * Bill", "Professional Bill", Custom Bill 2/3/4, Bundled Custom 1, Green
     * Sheet, and Credit Company Letter tabs on inward_reprint_bill_final.xhtml
     * (see also inward_final_bill_approve.xhtml, which now shows this same
     * frozen snapshot instead of a live re-render once a bill is approved).
     *
     * Built as an HTML string converted via iText html2pdf's
     * {@link HtmlConverter#convertToPdf(String, java.io.OutputStream)} rather
     * than low-level iText layout objects (Document/Table/Cell) - the same
     * technique the now-deleted InwardSearch.buildFinalBillPdf/buildFinalBillHtml
     * used - because it lets this much markup be written as near-literal HTML
     * instead of hand-built layout objects.
     *
     * Every field pulled from {@code bill}/{@code categoryTotals}/
     * {@code paymentBills} (and the {@code PatientEncounter} reached through
     * {@code bill}) is null-guarded: a missing relationship renders "N/A" or
     * is simply omitted, it never throws. Signature is unchanged from the
     * original thinner implementation so {@link com.divudi.service.FinalBillPdfSnapshotService#getOrCreateSnapshot(Bill)}
     * does not need to change.
     */
    public byte[] createFinalBillSnapshotPdf(Bill bill, List<Map.Entry<String, Double>> categoryTotals, List<Bill> paymentBills) throws IOException {
        String html = buildFinalBillSnapshotHtml(bill, categoryTotals, paymentBills);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        com.itextpdf.html2pdf.ConverterProperties converterProperties = new com.itextpdf.html2pdf.ConverterProperties();
        converterProperties.setFontProvider(buildFinalBillSnapshotFontProvider());
        HtmlConverter.convertToPdf(html, outputStream, converterProperties);
        return outputStream.toByteArray();
    }

    /**
     * A plain {@code HtmlConverter.convertToPdf(html, outputStream)} call
     * (no {@link com.itextpdf.html2pdf.ConverterProperties}) only has
     * iText's built-in standard PDF fonts available, none of which cover
     * non-Latin scripts (Sinhala, Tamil, etc.) - a patient, doctor, or
     * institution name in one of those scripts would silently render blank
     * or as missing-glyph boxes in the frozen, permanently-archived
     * snapshot. This repo does not bundle a dedicated Unicode font (no
     * Noto Sans Sinhala/Tamil or similar under
     * {@code src/main/webapp/resources/fonts}), so the best available fix
     * without adding new binary font assets is to also register whatever
     * Unicode-capable fonts are installed on the deployment host's OS
     * (e.g. a {@code fonts-noto}-family package on Linux) via
     * {@link com.itextpdf.layout.font.FontProvider#addSystemFonts()},
     * alongside iText's own standard fonts as a fallback. This is a real
     * improvement over the previous unconfigured default, but is only as
     * good as the fonts actually installed on the server - deployments
     * expecting non-Latin patient/doctor/institution names should verify a
     * suitable Unicode font package is installed on the host, or a
     * dedicated font should be bundled with the app and registered here via
     * {@link com.itextpdf.layout.font.FontProvider#addDirectory(String)}
     * instead.
     */
    private com.itextpdf.layout.font.FontProvider buildFinalBillSnapshotFontProvider() {
        com.itextpdf.layout.font.FontProvider fontProvider = new com.itextpdf.layout.font.FontProvider();
        fontProvider.addStandardPdfFonts();
        fontProvider.addSystemFonts();
        return fontProvider;
    }

    private String buildFinalBillSnapshotHtml(Bill bill, List<Map.Entry<String, Double>> categoryTotals, List<Bill> paymentBills) {
        DecimalFormat df = new DecimalFormat("#,##0.00");
        SimpleDateFormat dtf = new SimpleDateFormat("dd/MM/yyyy hh:mm a");

        StringBuilder sb = new StringBuilder();
        sb.append("<html><head><style>")
                .append("body{font-family:Helvetica,Arial,sans-serif;font-size:11px;color:#111;}")
                .append("h1,h2,h3{margin:4px 0;}")
                .append("table{width:100%;border-collapse:collapse;margin-bottom:10px;}")
                .append("th,td{border:1px solid #999;padding:3px 6px;text-align:left;font-size:11px;}")
                .append("th{background:#eee;}")
                .append(".txt-right{text-align:right;}")
                .append(".section{margin-top:14px;}")
                .append(".muted{color:#555;}")
                .append(".center{text-align:center;}")
                .append("</style></head><body>");

        appendFinalBillSnapshotLetterhead(sb, bill);
        appendFinalBillSnapshotIdentity(sb, bill, dtf);
        appendFinalBillSnapshotPatientInfo(sb, bill, dtf);
        appendFinalBillSnapshotFinancialSummary(sb, bill, df);
        appendFinalBillSnapshotCategoryTotals(sb, categoryTotals, df);
        appendFinalBillSnapshotPayments(sb, paymentBills, df, dtf);
        appendFinalBillSnapshotProfessionalFees(sb, bill, df);
        appendFinalBillSnapshotCreditCompanyLetter(sb, bill, df);

        sb.append("</body></html>");
        return sb.toString();
    }

    private void appendFinalBillSnapshotLetterhead(StringBuilder sb, Bill bill) {
        Institution institution = bill != null ? bill.getInstitution() : null;
        sb.append("<div class='center' style='margin-bottom:8px;'>");
        if (institution != null && institution.getName() != null) {
            sb.append("<div style='font-size:16px;font-weight:bold;'>").append(escapeHtml(institution.getName())).append("</div>");
        } else {
            sb.append("<div style='font-size:16px;font-weight:bold;'>Final Bill</div>");
        }
        if (institution != null) {
            List<String> contactParts = new ArrayList<>();
            addIfNotBlank(contactParts, institution.getAddress());
            addIfNotBlank(contactParts, institution.getPhone());
            addIfNotBlank(contactParts, institution.getFax());
            addIfNotBlank(contactParts, institution.getEmail());
            addIfNotBlank(contactParts, institution.getWeb());
            if (!contactParts.isEmpty()) {
                sb.append("<div class='muted' style='font-size:10px;'>")
                        .append(escapeHtml(String.join("  |  ", contactParts)))
                        .append("</div>");
            }
        }
        sb.append("</div><hr/>");
    }

    private void appendFinalBillSnapshotIdentity(StringBuilder sb, Bill bill, SimpleDateFormat dtf) {
        sb.append("<h2>Final Bill - ").append(escapeHtml(bill != null ? bill.getDeptId() : "N/A")).append("</h2>");
        sb.append("<table><tr>");
        Integer version = bill != null ? bill.getFinalBillVersionSerial() : null;
        sb.append("<td><b>Version</b></td><td>").append(version != null ? version : "N/A").append("</td>");
        sb.append("<td><b>Approved by</b></td><td>")
                .append(bill != null && bill.getApproveUser() != null ? escapeHtml(bill.getApproveUser().getName()) : "N/A")
                .append("</td>");
        sb.append("</tr><tr>");
        sb.append("<td><b>Approved on</b></td><td>")
                .append(bill != null && bill.getApproveAt() != null ? dtf.format(bill.getApproveAt()) : "N/A")
                .append("</td>");
        sb.append("<td><b>Generated on</b></td><td>").append(dtf.format(new Date())).append("</td>");
        sb.append("</tr></table>");
    }

    private void appendFinalBillSnapshotPatientInfo(StringBuilder sb, Bill bill, SimpleDateFormat dtf) {
        PatientEncounter pe = bill != null ? bill.getPatientEncounter() : null;

        String patientName = "N/A";
        if (pe != null && pe.getPatient() != null && pe.getPatient().getPerson() != null) {
            Person person = pe.getPatient().getPerson();
            patientName = person.getNameWithTitle() != null ? person.getNameWithTitle() : person.getName();
        }

        String bhtNo = pe != null && pe.getBhtNo() != null ? pe.getBhtNo() : "N/A";

        Date admissionDate = null;
        Date dischargeDate = null;
        String admissionTypeName = "N/A";
        String wardName = "N/A";
        if (pe != null) {
            admissionDate = pe.getPrintingAdmissionTime() != null ? pe.getPrintingAdmissionTime() : pe.getDateOfAdmission();
            dischargeDate = pe.getPrintingDischargeTime() != null ? pe.getPrintingDischargeTime() : pe.getDateOfDischarge();
            AdmissionType admissionType = pe.getAdmissionType();
            if (admissionType != null && admissionType.getName() != null) {
                admissionTypeName = admissionType.getName();
            }
            PatientRoom currentRoom = pe.getCurrentPatientRoom();
            if (currentRoom != null) {
                RoomFacilityCharge rfc = currentRoom.getRoomFacilityCharge();
                if (rfc != null && rfc.getName() != null) {
                    wardName = rfc.getName();
                }
            }
        }

        sb.append("<div class='section'><h3>Patient / Admission Details</h3><table>");
        sb.append("<tr><td><b>Patient</b></td><td>").append(escapeHtml(patientName)).append("</td>");
        sb.append("<td><b>BHT No</b></td><td>").append(escapeHtml(bhtNo)).append("</td></tr>");
        sb.append("<tr><td><b>Admission Date</b></td><td>").append(admissionDate != null ? dtf.format(admissionDate) : "N/A").append("</td>");
        sb.append("<td><b>Discharge Date</b></td><td>").append(dischargeDate != null ? dtf.format(dischargeDate) : "N/A").append("</td></tr>");
        sb.append("<tr><td><b>Admission Type</b></td><td>").append(escapeHtml(admissionTypeName)).append("</td>");
        sb.append("<td><b>Ward / Room</b></td><td>").append(escapeHtml(wardName)).append("</td></tr>");
        sb.append("</table></div>");
    }

    private void appendFinalBillSnapshotFinancialSummary(StringBuilder sb, Bill bill, DecimalFormat df) {
        double grantTotal = bill != null ? bill.getGrantTotal() : 0.0;
        double discount = bill != null ? bill.getDiscount() : 0.0;
        double claimableTotal = bill != null ? bill.getClaimableTotal() : 0.0;
        double netTotal = bill != null ? bill.getNetTotal() : 0.0;
        double paidAmount = bill != null ? bill.getPaidAmount() : 0.0;
        double due = netTotal - paidAmount;

        sb.append("<div class='section'><h3>Financial Summary</h3><table>");
        sb.append("<tr><td>Gross Total</td><td class='txt-right'>").append(df.format(grantTotal)).append("</td></tr>");
        sb.append("<tr><td>Discount</td><td class='txt-right'>").append(df.format(discount)).append("</td></tr>");
        if (bill != null && discount != 0.0 && bill.getDiscountCommentText() != null && !bill.getDiscountCommentText().isEmpty()) {
            sb.append("<tr><td colspan='2'>Discount Comment: ").append(escapeHtml(bill.getDiscountCommentText())).append("</td></tr>");
        }
        sb.append("<tr><td>Claimable Total</td><td class='txt-right'>").append(df.format(claimableTotal)).append("</td></tr>");
        sb.append("<tr><td><b>Net Total</b></td><td class='txt-right'><b>").append(df.format(netTotal)).append("</b></td></tr>");
        sb.append("<tr><td>Paid Amount</td><td class='txt-right'>").append(df.format(paidAmount)).append("</td></tr>");
        sb.append("<tr><td><b>Due</b></td><td class='txt-right'><b>").append(df.format(due)).append("</b></td></tr>");
        sb.append("</table></div>");
    }

    private void appendFinalBillSnapshotCategoryTotals(StringBuilder sb, List<Map.Entry<String, Double>> categoryTotals, DecimalFormat df) {
        sb.append("<div class='section'><h3>Charge Category Totals</h3><table>");
        sb.append("<tr><th>Charge Category</th><th>Amount</th></tr>");
        if (categoryTotals != null) {
            for (Map.Entry<String, Double> entry : categoryTotals) {
                if (entry == null) {
                    continue;
                }
                double amount = entry.getValue() != null ? entry.getValue() : 0.0;
                sb.append("<tr><td>").append(escapeHtml(entry.getKey())).append("</td><td class='txt-right'>")
                        .append(df.format(amount)).append("</td></tr>");
            }
        }
        sb.append("</table></div>");
    }

    private void appendFinalBillSnapshotPayments(StringBuilder sb, List<Bill> paymentBills, DecimalFormat df, SimpleDateFormat dtf) {
        sb.append("<div class='section'><h3>Payments / Deposits / Refunds</h3><table>");
        sb.append("<tr><th>Date</th><th>Type</th><th>Amount</th></tr>");
        if (paymentBills != null) {
            for (Bill paymentBill : paymentBills) {
                if (paymentBill == null) {
                    continue;
                }
                String date = paymentBill.getCreatedAt() != null ? dtf.format(paymentBill.getCreatedAt()) : "N/A";
                String type = paymentBill.getBillTypeAtomic() != null ? String.valueOf(paymentBill.getBillTypeAtomic()) : "N/A";
                sb.append("<tr><td>").append(escapeHtml(date)).append("</td><td>").append(escapeHtml(type))
                        .append("</td><td class='txt-right'>").append(df.format(paymentBill.getNetTotal())).append("</td></tr>");
            }
        }
        sb.append("</table></div>");
    }

    private void appendFinalBillSnapshotProfessionalFees(StringBuilder sb, Bill bill, DecimalFormat df) {
        if (bill == null || bill.getBillItems() == null) {
            return;
        }

        StringBuilder rows = new StringBuilder();
        for (BillItem billItem : bill.getBillItems()) {
            if (billItem == null || billItem.getInwardChargeType() != InwardChargeType.ProfessionalCharge) {
                continue;
            }
            if (billItem.getProFees() != null) {
                for (BillFee billFee : billItem.getProFees()) {
                    if (billFee == null) {
                        continue;
                    }
                    String doctorName = "N/A";
                    Staff staff = billFee.getStaff();
                    if (staff != null && staff.getPerson() != null && staff.getPerson().getNameWithTitle() != null) {
                        doctorName = staff.getPerson().getNameWithTitle();
                    }
                    double feeAdjusted = billFee.getFeeAdjusted();
                    String amountDisplay = feeAdjusted == 0.0 ? "Free of Charge" : df.format(feeAdjusted);
                    rows.append("<tr><td>").append(escapeHtml(doctorName)).append("</td><td class='txt-right'>")
                            .append(escapeHtml(amountDisplay)).append("</td></tr>");
                }
            }
            double unattributed = billItem.getUnattributedProfessionalFeeValue();
            if (unattributed != 0.0) {
                rows.append("<tr><td>Other Professional Charges</td><td class='txt-right'>")
                        .append(df.format(unattributed)).append("</td></tr>");
            }
            double itemNetValue = billItem.getNetValue();
            if (itemNetValue != 0.0) {
                rows.append("<tr><td><b>Total</b></td><td class='txt-right'><b>")
                        .append(df.format(itemNetValue)).append("</b></td></tr>");
            }
        }

        if (rows.length() == 0) {
            return;
        }

        sb.append("<div class='section'><h3>Professional Fee Breakdown</h3><table>");
        sb.append("<tr><th>Doctor</th><th>Amount</th></tr>");
        sb.append(rows);
        sb.append("</table></div>");
    }

    private void appendFinalBillSnapshotCreditCompanyLetter(StringBuilder sb, Bill bill, DecimalFormat df) {
        PatientEncounter pe = bill != null ? bill.getPatientEncounter() : null;
        Institution creditCompany = pe != null ? pe.getCreditCompany() : null;
        if (creditCompany == null) {
            return;
        }

        List<String> addressLines = new ArrayList<>();
        addIfNotBlank(addressLines, creditCompany.getTransAddress1());
        addIfNotBlank(addressLines, creditCompany.getTransAddress2());
        addIfNotBlank(addressLines, creditCompany.getTransAddress3());
        addIfNotBlank(addressLines, creditCompany.getTransAddress4());
        addIfNotBlank(addressLines, creditCompany.getTransAddress5());
        addIfNotBlank(addressLines, creditCompany.getTransAddress6());
        addIfNotBlank(addressLines, creditCompany.getTransAddress7());

        String patientName = "N/A";
        if (pe.getPatient() != null && pe.getPatient().getPerson() != null && pe.getPatient().getPerson().getNameWithTitle() != null) {
            patientName = pe.getPatient().getPerson().getNameWithTitle();
        }

        double netTotal = bill.getNetTotal();
        double paidAmount = bill.getPaidAmount();
        // The final bill's paid amount already counts credit company receipts (#26152).
        double dueForCreditCompany = netTotal - paidAmount;

        sb.append("<div class='section' style='page-break-inside:avoid;'><h3>Credit Company Letter</h3>");
        if (creditCompany.getName() != null) {
            sb.append("<div><b>").append(escapeHtml(creditCompany.getName())).append("</b></div>");
        }
        for (String line : addressLines) {
            sb.append("<div>").append(escapeHtml(line)).append("</div>");
        }
        sb.append("<p>Settlement of Hospital Charges Against Bill No: <b>")
                .append(escapeHtml(bill.getDeptId())).append("</b></p>");
        sb.append("<p>Patient: <b>").append(escapeHtml(patientName)).append("</b></p>");
        if (pe.getPolicyNo() != null && !pe.getPolicyNo().trim().isEmpty()) {
            sb.append("<p>Policy/Membership No: <b>").append(escapeHtml(pe.getPolicyNo())).append("</b></p>");
        }
        sb.append("<p>We wish to inform you that the above-named patient has received treatment at this Hospital. ")
                .append("Enclosed please find our bill total for the amount stated above, being Hospital and Professional Charges.</p>");
        sb.append("<p>Amount Due: <b>").append(df.format(dueForCreditCompany)).append("</b></p>");
        sb.append("</div>");
    }

    private void addIfNotBlank(List<String> parts, String value) {
        if (value != null && !value.trim().isEmpty()) {
            parts.add(value.trim());
        }
    }

    private String escapeHtml(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    public StreamedContent createPdfForBundle(ReportTemplateRowBundle rootBundle) throws IOException {
        return createPdfForBundle(rootBundle, null);
    }

    public StreamedContent createA3PdfForBundle(ReportTemplateRowBundle rootBundle) throws IOException {
        return createPdfForBundle(rootBundle, PageSize.A3, true);
    }

    public StreamedContent createPdfForBundle(ReportTemplateRowBundle rootBundle, PageSize pageSize) throws IOException {
        return createPdfForBundle(rootBundle, pageSize, false);
    }

    public StreamedContent createPdfForBundle(ReportTemplateRowBundle rootBundle, PageSize pageSize, boolean withHeaderFooter) throws IOException {
        if (rootBundle == null) {
            return null;
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(outputStream);
        PdfDocument pdf = new PdfDocument(writer);
        Document document;
        if (pageSize != null) {
            document = new Document(pdf, pageSize);
        } else {
            document = new Document(pdf);
        }

        if (withHeaderFooter) {
            addReportHeader(document, rootBundle);
        }

        if (rootBundle.getBundles() == null || rootBundle.getBundles().isEmpty()) {
            addDataToPdf(document, rootBundle, rootBundle.getBundleType());
        } else {
            for (ReportTemplateRowBundle childBundle : rootBundle.getBundles()) {
                addDataToPdf(document, childBundle, childBundle.getBundleType());
            }
        }

        if (withHeaderFooter) {
            addReportFooter(document);
        }

        document.close();

        InputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());

        // Set the downloading file
        return DefaultStreamedContent.builder()
                .name(rootBundle.getName()+".pdf")
                .contentType("application/pdf")
                .stream(() -> inputStream)
                .build();
    }

    public StreamedContent createPdfForPatientReport(PatientReport report) throws IOException {
        System.out.println("createPdfForPatientReport");
        System.out.println("Report: " + report);
        if (report == null) {
            System.out.println("Report is null, returning null.");
            return null;
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(outputStream);
        PdfDocument pdfDoc = new PdfDocument(writer);
        Document document = new Document(pdfDoc, PageSize.A4);

        float pageWidth = pdfDoc.getDefaultPageSize().getWidth();
        float pageHeight = pdfDoc.getDefaultPageSize().getHeight();

        // <editor-fold defaultstate="collapsed" desc="Report Item Values">
        System.out.println("Processing patient report item values...");
        if (report.getPatientReportItemValues() != null) {
            for (PatientReportItemValue prv : report.getPatientReportItemValues()) {
                System.out.println("Processing PatientReportItemValue: " + prv);
                InvestigationItem item = prv.getInvestigationItem();
                if (item.isRetired()) {
                    System.out.println("Item is retired, skipping.");
                    continue;
                }

                String cssStyle = item.getCssStyle();
                System.out.println("CSS Style: " + cssStyle);
                Map<String, String> styleMap = parseCssStyle(cssStyle);
                System.out.println("Parsed Style Map: " + styleMap);

                float left = parseFloat(styleMap.get("left"), 0, pageWidth);
                float top = parseFloat(styleMap.get("top"), 0, pageHeight);
                float fontSize = parseFloat(styleMap.get("font-size"), 12, 0);
                String color = styleMap.get("color");

                System.out.println("Position - Left: " + left + ", Top: " + top + ", Font Size: " + fontSize + ", Color: " + color);

                String value = getValueBasedOnItemType(prv);
                System.out.println("Value to display: " + value);

                if (value != null && !value.isEmpty()) {
                    // Convert CSS top position to PDF coordinate (from bottom)
                    float yPosition = pageHeight - top;

                    // The text of a result comes from outside: it is never read as HTML
                    if (containsHtml(value) && prv.getTextWithoutNumber().isEmpty()) {
                        // Handling of HTML content at specific positions requires additional code
                        System.out.println("HTML content detected, adding to document.");

                        // For simplicity, render HTML content directly
                        // Note: Positioning HTML content at specific coordinates is complex
                        ByteArrayInputStream htmlStream = new ByteArrayInputStream(value.getBytes());
                        HtmlConverter.convertToPdf(htmlStream, pdfDoc);

                    } else {
                        // For plain text, use Paragraph and set fixed position
                        PdfFont font = PdfFontFactory.createFont(StandardFonts.HELVETICA);
                        Color colorRgb = parseColor(color);

                        Paragraph paragraph = new Paragraph(value)
                                .setFont(font)
                                .setFontSize(fontSize)
                                .setFontColor(colorRgb)
                                .setFixedPosition(left, yPosition, pageWidth - left);

                        document.add(paragraph);
                    }
                } else {
                    System.out.println("Value is null or empty, skipping.");
                }
            }
        } else {
            System.out.println("Patient report item values are null.");
        }

        // </editor-fold>
        // <editor-fold defaultstate="collapsed" desc="Report Labels">
        System.out.println("Processing report items (Labels)...");
        if (report.getItem() != null && report.getItem().getReportItems() != null) {
            for (InvestigationItem ii : report.getItem().getReportItems()) {
                System.out.println("Processing InvestigationItem: " + ii);
                if (ii.isRetired()) {
                    System.out.println("Item is retired, skipping.");
                    continue;
                }
                if (ii.getIxItemType() != InvestigationItemType.Label) {
                    System.out.println("Item is not a Label, skipping.");
                    continue;
                }
                String cssStyle = ii.getCssStyle();
                System.out.println("CSS Style: " + cssStyle);
                Map<String, String> styleMap = parseCssStyle(cssStyle);
                System.out.println("Parsed Style Map: " + styleMap);

                float left = parseFloat(styleMap.get("left"), 0, pageWidth);
                float top = parseFloat(styleMap.get("top"), 0, pageHeight);
                float fontSize = parseFloat(styleMap.get("font-size"), 12, 0);
                String color = styleMap.get("color");
                String cssColor = ii.getCssColor();
                if (color == null) {
                    color = cssColor;
                }

                System.out.println("Position - Left: " + left + ", Top: " + top + ", Font Size: " + fontSize + ", Color: " + color);

                String value = ii.getHtmltext(); // Assuming getHtmltext() method
                System.out.println("Value to display: " + value);

                if (value != null && !value.isEmpty()) {
                    // Convert CSS top position to PDF coordinate (from bottom)
                    float yPosition = pageHeight - top;

                    if (containsHtml(value)) {
                        // Handling of HTML content at specific positions
                        System.out.println("HTML content detected, adding to document at specific position.");

                        // Convert HTML content to elements
                        // Create a Div with absolute positioning
                        PdfFont font = PdfFontFactory.createFont(StandardFonts.HELVETICA);
                        Color colorRgb = parseColor(color);

                        // Create a Paragraph with the HTML content
                        Paragraph paragraph = new Paragraph();
                        paragraph.setFont(font)
                                .setFontSize(fontSize)
                                .setFontColor(colorRgb)
                                .setFixedPosition(left, yPosition, pageWidth - left);

                        // Add the HTML content to the Paragraph
                        // Note: iText doesn't parse HTML in Paragraphs directly
                        // We need to parse the HTML content and add elements
                        java.util.List<com.itextpdf.layout.element.IElement> elements
                                = HtmlConverter.convertToElements(value);

                        for (com.itextpdf.layout.element.IElement element : elements) {
                            paragraph.add((com.itextpdf.layout.element.IBlockElement) element);
                        }

                        document.add(paragraph);

                    } else {
                        // For plain text, use Paragraph and set fixed position
                        PdfFont font = PdfFontFactory.createFont(StandardFonts.HELVETICA);
                        Color colorRgb = parseColor(color);

                        Paragraph paragraph = new Paragraph(value)
                                .setFont(font)
                                .setFontSize(fontSize)
                                .setFontColor(colorRgb)
                                .setFixedPosition(left, yPosition, pageWidth - left);

                        document.add(paragraph);
                    }
                } else {
                    System.out.println("Value is null or empty, skipping.");
                }
            }
        } else {
            System.out.println("Report items are null.");
        }

        // </editor-fold>
        // <editor-fold defaultstate="collapsed" desc="Common Report Items">
        Category commonReportFormat = report.getReportFormat(); // Adjust as per your code

        // Get the list of common report items
        List<CommonReportItem> commonReportItems = commonReportItemController.listCommonRportItems(commonReportFormat);

        if (commonReportItems != null) {
            for (CommonReportItem myCli : commonReportItems) {

                System.out.println("myCli.getReportItemType() = " + myCli.getReportItemType());
                System.out.println("myCli.getItem() = " + myCli.getItem());
                System.out.println("myCli.getIxItemType() = " + myCli.getIxItemType());
                System.out.println("myCli.getInnerCssStyle() = " + myCli.getInnerCssStyle());
                System.out.println("myCli.getHtPix() = " + myCli.getHtPix());
                System.out.println("myCli.getWtPix() = " + myCli.getWtPix());

                if (myCli.isRetired()) {
                    continue;
                }

                // Parse CSS styles
                String cssStyle = myCli.getOuterCssStyle(); // Assuming getOuterCssStyle() method
                Map<String, String> styleMap = parseCssStyle(cssStyle);

                float left = parseFloat(styleMap.get("left"), 0, pageWidth);
                float top = parseFloat(styleMap.get("top"), 0, pageHeight);
                float fontSize = parseFloat(styleMap.get("font-size"), 12, 0);
                String color = styleMap.get("color");
                String innerCssStyle = myCli.getInnerCssStyle(); // Assuming getInnerCssStyle() method

                if (color == null) {
                    color = myCli.getCssColor(); // Assuming getCssColor() method
                }

                // Convert CSS top position to PDF coordinate (from bottom)
                float yPosition = pageHeight - top;

                // Determine the content to display based on item type
                String value = null;

                if (myCli.getIxItemType() == InvestigationItemType.Label) {
                    value = myCli.getName();
                } else if (myCli.getIxItemType() != InvestigationItemType.Label && myCli.getReportItemType() != null) {
                    ReportItemType reportItemType = myCli.getReportItemType();
                    value = getValueForReportItemType(reportItemType, report);
                }

                if (null != myCli.getReportItemType()) {
                    switch (myCli.getReportItemType()) {
                        case PatientName:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getPatient() != null
                                    && report.getPatientInvestigation().getPatient().getPerson() != null)
                                    ? report.getPatientInvestigation().getPatient().getPerson().getNameWithTitle() : "";
                            break;
                        case Phone:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getPatient() != null
                                    && report.getPatientInvestigation().getPatient().getPerson() != null)
                                    ? report.getPatientInvestigation().getPatient().getPerson().getPhone() : "";
                            break;
                        case PatientAge:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getPatient() != null
                                    && report.getPatientInvestigation().getPatient().getPerson() != null)
                                    ? report.getPatientInvestigation().getPatient().getPerson().getAgeAsShortString() : "";
                            break;
                        case PatientAgeOnBillDate:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getPatient() != null
                                    && report.getPatientInvestigation().getBillItem() != null && report.getPatientInvestigation().getBillItem().getBill() != null)
                                    ? report.getPatientInvestigation().getPatient().getAgeOnBilledDate(report.getPatientInvestigation().getBillItem().getBill().getCreatedAt()) : "";
                            break;
                        case PatientAgeandGender:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getPatient() != null
                                    && report.getPatientInvestigation().getPatient().getPerson() != null)
                                    ? report.getPatientInvestigation().getPatient().getPerson().getAgeAsShortString() + " / "
                                    + report.getPatientInvestigation().getPatient().getPerson().getSex() : "";
                            break;
                        case PatientSex:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getPatient() != null
                                    && report.getPatientInvestigation().getPatient().getPerson() != null)
                                    ? report.getPatientInvestigation().getPatient().getPerson().getSex().getLabel() : "";
                            break;
                        case InvestigationName:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getInvestigation() != null)
                                    ? report.getPatientInvestigation().getInvestigation().getName() : "";
                            break;
                        case Speciman:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getInvestigation() != null
                                    && report.getPatientInvestigation().getInvestigation().getSample() != null)
                                    ? report.getPatientInvestigation().getInvestigation().getSample().getName() : "";
                            break;
                        case SampledTime:
                            value = (report.getPatientInvestigation() != null)
                                    ? CommonFunctions.formatDate(report.getPatientInvestigation().getSampledAt(), "hh:mm a") : "";
                            break;
                        case CollectingCenter:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getBillItem() != null
                                    && report.getPatientInvestigation().getBillItem().getBill() != null
                                    && report.getPatientInvestigation().getBillItem().getBill().getCollectingCentre() != null)
                                    ? report.getPatientInvestigation().getBillItem().getBill().getCollectingCentre().getChequePrintingName() : "";
                            break;
                        case BilledDate:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getBillItem() != null
                                    && report.getPatientInvestigation().getBillItem().getBill() != null)
                                    ? CommonFunctions.formatDate(report.getPatientInvestigation().getBillItem().getBill().getCreatedAt(), "dd/MM/yyyy") : "";
                            break;
                        case BilledTime:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getBillItem() != null
                                    && report.getPatientInvestigation().getBillItem().getBill() != null)
                                    ? CommonFunctions.formatDate(report.getPatientInvestigation().getBillItem().getBill().getCreatedAt(), "hh:mm a") : "";
                            break;
                        case SampledDate:
                            value = (report.getPatientInvestigation() != null)
                                    ? CommonFunctions.formatDate(report.getPatientInvestigation().getSampledAt(), "dd/MM/yyyy") : "";
                            break;
                        case BillNo:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getBillItem() != null
                                    && report.getPatientInvestigation().getBillItem().getBill() != null)
                                    ? report.getPatientInvestigation().getBillItem().getBill().getDeptId() : "";
                            break;
                        case DepartmentBillNo:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getBillItem() != null
                                    && report.getPatientInvestigation().getBillItem().getBill() != null)
                                    ? report.getPatientInvestigation().getBillItem().getBill().getDeptId() : "";
                            break;
                        case ReportedDate:
                            value = (report.getCreatedAt() != null) ? CommonFunctions.formatDate(report.getCreatedAt(), "dd/MM/yyyy") : "";
                            break;
                        case ReportedTime:
                            value = (report.getCreatedAt() != null) ? CommonFunctions.formatDate(report.getCreatedAt(), "hh:mm a") : "";
                            break;
                        case ReferringDoctor:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getBillItem() != null
                                    && report.getPatientInvestigation().getBillItem().getBill() != null
                                    && report.getPatientInvestigation().getBillItem().getBill().getReferredBy() != null
                                    && report.getPatientInvestigation().getBillItem().getBill().getReferredBy().getPerson() != null)
                                    ? report.getPatientInvestigation().getBillItem().getBill().getReferredBy().getPerson().getNameWithTitle() : "";
                            break;
                        case SampledAt:
                            value = (report.getPatientInvestigation() != null)
                                    ? CommonFunctions.formatDate(report.getPatientInvestigation().getSampledAt(), "dd/MM/yyyy hh:mm a") : "";
                            break;
                        case ApprovedAt:
                            value = (report.getPatientInvestigation() != null)
                                    ? CommonFunctions.formatDate(report.getPatientInvestigation().getApproveAt(), "dd/MM/yyyy hh:mm a") : "";
                            break;
                        case ReceivedAt:
                            value = (report.getPatientInvestigation() != null)
                                    ? CommonFunctions.formatDate(report.getPatientInvestigation().getReceivedAt(), "dd/MM/yyyy hh:mm a") : "";
                            break;
                        case ReceivedOn:
                            value = (report.getPatientInvestigation() != null)
                                    ? CommonFunctions.formatDate(report.getPatientInvestigation().getReceivedAt(), "dd/MM/yyyy hh:mm a") : "";
                            break;
                        case PrintedAt:
                            value = (report.getPatientInvestigation() != null)
                                    ? CommonFunctions.formatDate(report.getPatientInvestigation().getPrintingAt(), "dd/MM/yyyy hh:mm a") : "";
                            break;
                        case AutherizedCode:
                            value = (report.getApproveUser() != null && report.getApproveUser().getStaff() != null)
                                    ? report.getApproveUser().getStaff().getCode() : "";
                            break;
                        case AutherizedPosition:
                            value = (report.getApproveUser() != null && report.getApproveUser().getStaff() != null)
                                    ? report.getApproveUser().getStaff().getSpeciality().getName() : "";
                            break;
                        case AutherizedQualification:
                            value = (report.getApproveUser() != null && report.getApproveUser().getStaff() != null)
                                    ? report.getApproveUser().getStaff().getQualification() : "";
                            break;
                        case MRN:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getPatient() != null)
                                    ? report.getPatientInvestigation().getPatient().getPhn() : "";
                            break;
                        case VisitType:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getBillItem() != null)
                                    ? report.getPatientInvestigation().getBillItem().getBill().getIpOpOrCc() : "";
                            break;
                        case BillingDepartment:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getBillItem() != null
                                    && report.getPatientInvestigation().getBillItem().getBill() != null
                                    && report.getPatientInvestigation().getBillItem().getBill().getDepartment() != null)
                                    ? report.getPatientInvestigation().getBillItem().getBill().getDepartment().getName() : "";
                            break;
                        case PerformDepartment:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getBillItem() != null
                                    && report.getPatientInvestigation().getBillItem().getBill() != null
                                    && report.getPatientInvestigation().getBillItem().getBill().getToDepartment() != null)
                                    ? report.getPatientInvestigation().getBillItem().getBill().getToDepartment().getName() : "";
                            break;
                        case BillingInstitution:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getBillItem() != null
                                    && report.getPatientInvestigation().getBillItem().getBill() != null
                                    && report.getPatientInvestigation().getBillItem().getBill().getInstitution() != null)
                                    ? report.getPatientInvestigation().getBillItem().getBill().getInstitution().getName() : "";
                            break;
                        case PerformInstitution:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getBillItem() != null
                                    && report.getPatientInvestigation().getBillItem().getBill() != null
                                    && report.getPatientInvestigation().getBillItem().getBill().getToInstitution() != null)
                                    ? report.getPatientInvestigation().getBillItem().getBill().getToInstitution().getName() : "";
                            break;
                        case BHT:
                            value = (report.getPatientInvestigation() != null && report.getPatientInvestigation().getEncounter() != null)
                                    ? report.getPatientInvestigation().getEncounter().getBhtNo() : "";
                            break;
                        case CollectedOn:
                            value = (report.getPatientInvestigation() != null)
                                    ? CommonFunctions.formatDate(report.getPatientInvestigation().getSampleCollectedAt(), "dd/MM/yyyy hh:mm a") : "";
                            break;
                        case SampledID:
                            List<PatientSampleComponant> pscs = patientInvestigationController.getPatientSampleComponentsByInvestigation(report.getPatientInvestigation());
                            String sampleIds = "";
                            System.out.println("pscs.size = " + pscs.size());
                            for (PatientSampleComponant psc : pscs) {
                                System.out.println("psc = " + psc);
                                System.out.println("psc.getSample() = " + psc.getPatientSample());
                                System.out.println("psc.getSample().getId() = " + psc.getPatientSample().getId());
                                System.out.println("");
                            }
                            value = sampleIds;

                            break;
                        default:
                            break;
                    }
                }

                if (value != null && !value.isEmpty()) {
                    // Handle content rendering
                    PdfFont font = PdfFontFactory.createFont(StandardFonts.HELVETICA);
                    Color colorRgb = parseColor(color);

                    Paragraph paragraph = new Paragraph(value)
                            .setFont(font)
                            .setFontSize(fontSize)
                            .setFontColor(colorRgb)
                            .setFixedPosition(left, yPosition, pageWidth - left);

                    document.add(paragraph);
                }
            }
        } else {
            System.out.println("Common report items are null.");
        }

        if (report.getApproveUser() != null && report.getApproveUser().getStaff() != null) {
            StreamedContent signatureContent = staffImageController.getSignatureForPatientReport(report);
            if (signatureContent != null && signatureContent.getStream() != null) {
                Supplier<InputStream> signatureStreamSupplier = signatureContent.getStream();
                if (signatureStreamSupplier != null) {
                    try (InputStream signatureStream = signatureStreamSupplier.get()) {
                        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                        int nRead;
                        byte[] data = new byte[16384];
                        while ((nRead = signatureStream.read(data, 0, data.length)) != -1) {
                            buffer.write(data, 0, nRead);
                        }
                        buffer.flush();
                        byte[] signatureBytes = buffer.toByteArray();

                        ImageData imageData = ImageDataFactory.create(signatureBytes);
                        Image signatureImage = new Image(imageData);
                        // Adjust the position based on the item's CSS styles
                        // For example, if you have a specific item for the signature
                        // You can retrieve its position and use it here
                        float signatureLeft = 100; // Adjust as needed
                        float signatureTop = 100; // Adjust as needed
                        signatureImage.setFixedPosition(signatureLeft, signatureTop); // Adjust position as needed
                        signatureImage.scaleToFit(100, 50); // Adjust size as needed
                        document.add(signatureImage);
                    } catch (IOException e) {
                        System.out.println("Error reading signature image: " + e.getMessage());
                    }
                } else {
                    System.out.println("Signature stream supplier is null.");
                }
            } else {
                System.out.println("Signature content is null or has no stream.");
            }
        }

        // </editor-fold>
        document.close();
        System.out.println("Document closed.");

        InputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());

        // Return the generated PDF as StreamedContent
        return DefaultStreamedContent.builder()
                .name("lab_report.pdf")
                .contentType("application/pdf")
                .stream(() -> inputStream)
                .build();
    }

    private String getValueForReportItemType(ReportItemType reportItemType, PatientReport report) {
        switch (reportItemType) {
            case PatientName:
                return report.getPatientInvestigation().getPatient().getPerson().getNameWithTitle();
            case Phn:
                return report.getPatientInvestigation().getPatient().getPhn();
            case Phone:
                return report.getPatientInvestigation().getPatient().getPerson().getPhone();
            case PatientAge:
                return report.getPatientInvestigation().getPatient().getPerson().getAgeAsShortString();
            case PatientSex:
                return report.getPatientInvestigation().getPatient().getPerson().getSex() != null
                        ? report.getPatientInvestigation().getPatient().getPerson().getSex().toString()
                        : "";
            case InvestigationName:
                return report.getPatientInvestigation().getInvestigation().getName();
            case Speciman:
                return report.getPatientInvestigation().getInvestigation().getSample() != null
                        ? report.getPatientInvestigation().getInvestigation().getSample().getName()
                        : "";
            case SampledTime:
                if (report.getPatientInvestigation().getSampledAt() != null) {
                    return new java.text.SimpleDateFormat("hh:mm a").format(report.getPatientInvestigation().getSampledAt());
                } else {
                    return "";
                }
            case BilledDate:
                if (report.getPatientInvestigation().getBillItem().getBill().getCreatedAt() != null) {
                    return new java.text.SimpleDateFormat("dd/MM/yyyy").format(report.getPatientInvestigation().getBillItem().getBill().getCreatedAt());
                } else {
                    return "";
                }
            case BilledTime:
                if (report.getPatientInvestigation().getBillItem().getBill().getCreatedAt() != null) {
                    return new java.text.SimpleDateFormat("hh:mm a").format(report.getPatientInvestigation().getBillItem().getBill().getCreatedAt());
                } else {
                    return "";
                }
            case BillNo:
                return report.getPatientInvestigation().getBillItem().getBill().getDeptId();
            case ReportedDate:
                if (report.getCreatedAt() != null) {
                    return new java.text.SimpleDateFormat("dd/MM/yyyy").format(report.getCreatedAt());
                } else {
                    return "";
                }
            case ReportedTime:
                if (report.getCreatedAt() != null) {
                    return new java.text.SimpleDateFormat("hh:mm a").format(report.getCreatedAt());
                } else {
                    return "";
                }
            case ReferringDoctor:
                if (report.getPatientInvestigation().getBillItem().getBill().getReferredBy() != null) {
                    return report.getPatientInvestigation().getBillItem().getBill().getReferredBy().getPerson().getNameWithTitle();
                } else {
                    return "";
                }
            // Add cases for other ReportItemTypes as needed
            default:
                return "";
        }
    }

    private Color parseColor(String colorStr) {
        if (colorStr == null || colorStr.isEmpty()) {
            return ColorConstants.BLACK;
        }
        colorStr = colorStr.trim();
        if (colorStr.startsWith("#")) {
            // Handle hex color codes
            int r = Integer.parseInt(colorStr.substring(1, 3), 16);
            int g = Integer.parseInt(colorStr.substring(3, 5), 16);
            int b = Integer.parseInt(colorStr.substring(5, 7), 16);
            return new DeviceRgb(r, g, b);
        } else if (colorStr.startsWith("rgb")) {
            // Handle rgb(r, g, b) format
            Pattern pattern = Pattern.compile("rgb\\s*\\(\\s*(\\d+),\\s*(\\d+),\\s*(\\d+)\\s*\\)");
            Matcher matcher = pattern.matcher(colorStr);
            if (matcher.matches()) {
                int r = Integer.parseInt(matcher.group(1));
                int g = Integer.parseInt(matcher.group(2));
                int b = Integer.parseInt(matcher.group(3));
                return new DeviceRgb(r, g, b);
            }
        }
        // Fallback or handle named colors
        return ColorConstants.BLACK;
    }

    private boolean containsHtml(String value) {
        return value != null && value.matches(".*\\<[^>]+>.*");
    }

    private Map<String, String> parseCssStyle(String cssStyle) {
        Map<String, String> styleMap = new HashMap<>();
        if (cssStyle != null) {
            String[] styles = cssStyle.split(";");
            for (String style : styles) {
                String[] keyValue = style.split(":");
                if (keyValue.length == 2) {
                    styleMap.put(keyValue[0].trim(), keyValue[1].trim());
                }
            }
        }
        return styleMap;
    }

    private float parseFloat(String value, float defaultValue, float relativeTo) {
        if (value == null || value.isEmpty()) {
            return defaultValue;
        }
        try {
            value = value.replaceAll("!important", "").trim();
            if (value.endsWith("%")) {
                value = value.replace("%", "").trim();
                float percentage = Float.parseFloat(value);
                return (percentage / 100f) * relativeTo;
            } else if (value.endsWith("pt")) {
                value = value.replace("pt", "").trim();
                return Float.parseFloat(value);
            } else {
                // Remove any non-numeric characters
                value = value.replaceAll("[^0-9.\\-]", "").trim();
                return Float.parseFloat(value);
            }
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private String getValueBasedOnItemType(PatientReportItemValue prv) {
        InvestigationItem item = prv.getInvestigationItem();
        InvestigationItemType ixItemType = item.getIxItemType();
        InvestigationItemValueType ixItemValueType = item.getIxItemValueType();

        if (ixItemType == InvestigationItemType.Value && ixItemValueType == InvestigationItemValueType.Memo) {
            return prv.getLobValue();
        } else if (ixItemType == InvestigationItemType.Template) {
            return prv.getLobValue();
        } else if (ixItemType == InvestigationItemType.Value && ixItemValueType == InvestigationItemValueType.Varchar) {
            return prv.getStrValue();
        } else if (ixItemType == InvestigationItemType.Value && ixItemValueType == InvestigationItemValueType.Double) {
            return prv.getDisplayValue();
        } else if (ixItemType == InvestigationItemType.DynamicLabel) {
            return prv.getStrValue();
        } else if (ixItemType == InvestigationItemType.Flag) {
            return prv.getStrValue();
        } else if (ixItemType == InvestigationItemType.Calculation) {
            if (ixItemValueType == InvestigationItemValueType.Double) {
                Double doubleValue = prv.getDoubleValue();
                if (doubleValue != null) {
                    return String.format("%.1f", doubleValue);
                }
            } else if (ixItemValueType == InvestigationItemValueType.Varchar) {
                return prv.getStrValue();
            }
        }
        return null;
    }

    private void addDataToPdf(Document document, ReportTemplateRowBundle addingBundle, String type) {
        if (type == null || type.isEmpty()) {
            type = "BillList";
        }

        // Create a new Table for each call
        Table table = new Table(new float[]{10, 40, 15, 15, 10, 10});
        table.useAllAvailableWidth();

        switch (type) {
            case "opdServiceCollection":
                populateTableForItemSummaryGroupedByCategory(document, addingBundle);
                break;
            case "pharmacyCollection":
                populateTableForDepartmentCollection(document, addingBundle);
                break;
            case "ccCollection":
                populateTableForCcDeposits(document, addingBundle);
                break;
            case "companyPaymentBillOpd":
            case "companyPaymentBillInward":
            case "companyPaymentBillPharmacy":
            case "companyPaymentBillChannelling":
                populateTableForCompanyCollection(document, addingBundle);
                break;
            case "patientDepositPayments":
                populateTableForPatientDeposits(document, addingBundle);
                break;
            case "collectionForTheDay":
                populateTitleBundleForPdf(document, addingBundle);
                break;
            case "pettyCashPayments":
                populateTableForPettyCashPayments(document, addingBundle);
                break;
            case "ProfessionalPaymentBillReportOpd":
            case "ProfessionalPaymentBillReportChannelling":
            case "ProfessionalPaymentBillReportInward":
                populateTableForProfessionalPayments(document, addingBundle);
                break;
            case "paymentReportCards":
                populateTableForCreditCards(document, addingBundle);
                break;
            case "paymentReportStaffWelfare":
            case "paymentReportVoucher":
                break;
            case "paymentReportCheque":
                populateTableForChequePayments(document, addingBundle);
                break;
            case "paymentReportEwallet":
                populateTableForEwalletPayments(document, addingBundle);
                break;
            case "paymentReportSlip":
                populateTableForSlipPayments(document, addingBundle);
                break;
            case "netCash":
                populateTitleBundleForPdf(document, addingBundle);
                break;
            case "dailyReturnNetCash":
                populateTitleBundleForPdf(document, addingBundle);
                break;
            case "income_breakdown_by_category_with_professional_fee":
                populateTableForIncomeByCategoryWithProfessionalFee(document, addingBundle);
                break;
            case "income_breakdown_by_category_with_out_professional_fee":
                populateTableForIncomeByCategoryWithoutProfessionalFee(document, addingBundle);
                break;
            case "itemized_sales_report_with_professional_fee":
                populateTableForItemizedSalesReportWithProfessionalFee(document, addingBundle);
                break;
            case "itemized_sales_report_without_professional_fee":
                populateTableForItemizedSalesReportWithoutProfessionalFee(document, addingBundle);
                break;
            case "opdServiceCollectionCredit":
                populateTableForCreditItemSummaryGroupedByCategory(document, addingBundle);
                break;
            case "netCashPlusCredit":
                populateTitleBundleForPdf(document, addingBundle);
                break;
            case "dailyReturnNetCashPlusCredit":
                populateTitleBundleForPdf(document, addingBundle);
                break;
            case "opdServiceBilled":
            case "opdServiceCancellations":
            case "opdServiceRefunds":
            case "cashierSummaryOpdCredit":
            case "opdServiceCancellationsCredit":
            case "opdServiceRefundsCredit":
            case "pharmacyNonCreditBills":
            case "ProfessionalPaymentsOPD":
            case "ProfessionalPaymentsOPDCancel":
            case "ProfessionalPaymentsInward":
            case "ProfessionalPaymentsInwardCancel":
            case "PettyCashPayment":
            case "PettyCashPaymentCancel":
            case "InwardPayments":
            case "InwardPaymentsCancel":
            case "InwardPaymentsRefund":
            case "ChannelBookingsWithPayment":
            case "ChannelBookingsCancellation":
            case "ChannelBookingsRefunds":
                populateTableForopdServiceBilled(document, addingBundle);
                break;
            case "CashierDetailChannelDoctorPayments":
            case "CashierDetailChannelDoctorPaymentsCancel":
                populateTableForChannelDoctorPaymentsDetailed(document, addingBundle);
                break;
            case "pharmacyServiceCancellations":
            case "pharmacyServiceRefunds":
                populateTableForpharmacyServiceCancellations(document, addingBundle);
                break;
            case "PharmacyCreditBills":
            case "pharmacyCreditBills":
            case "PharmacyCreditCancel":
            case "PharmacyCreditRefund":
                populateTableForopdServiceBilled(document, addingBundle);
                break;
            case "patientDepositReceiptsSummary":
            case "carriedOutPatientDeposit":
                populateSummaryOnlyBundleForPdf(document, addingBundle);
                break;
            case "patientDepositUtilization":
            case "patientDepositUtilizationSummary":
                populateTableForPatientDepositUtilization(document, addingBundle);
                break;
            case "opdPatientDepositPayments":
            case "pharmacyPatientDepositPayments":
                populateTableForOpdPatientDepositPayments(document, addingBundle);
                break;
            case "inwardPatientDepositPayments":
                populateTableForInwardPatientDepositPayments(document, addingBundle);
                break;
            default:
                table.addCell(new Cell().add(new Paragraph("Data for unknown type"))); // Default handling for unknown types
                break;
        }

        // Add the table to the document
        document.add(table);

        // Optionally, add spacing or a separator between tables
        document.add(new Paragraph("\n"));
    }


    /**
     * Channel doctor payments for the Cashier Detail report: one row for each
     * payment bill, then a table of the booking lines that the bill paid.
     * The totals come from the payment bill rows only.
     */
    private void populateTableForChannelDoctorPaymentsDetailed(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            Table noDataTable = new Table(1);
            noDataTable.setWidth(UnitValue.createPercentValue(100));
            noDataTable.addHeaderCell(new Cell()
                    .add(new Paragraph("No Data for " + addingBundle.getName()))
                    .setBackgroundColor(ColorConstants.DARK_GRAY)
                    .setFontColor(ColorConstants.WHITE)
                    .setPadding(8));
            document.add(noDataTable);
            return;
        }

        String[] methodLabels = {"Cash", "Card", "Credit", "Staff Welfare", "Voucher", "IOU", "Agent", "Cheque",
            "Slip", "eWallet", "Patient Deposit", "Patient Points", "Online Settlement"};
        boolean[] flags = {addingBundle.isHasCashTransaction(), addingBundle.isHasCardTransaction(),
            addingBundle.isHasCreditTransaction(), addingBundle.isHasStaffWelfareTransaction(),
            addingBundle.isHasVoucherTransaction(), addingBundle.isHasIouTransaction(),
            addingBundle.isHasAgentTransaction(), addingBundle.isHasChequeTransaction(),
            addingBundle.isHasSlipTransaction(), addingBundle.isHasEWalletTransaction(),
            addingBundle.isHasPatientDepositTransaction(), addingBundle.isHasPatientPointsTransaction(),
            addingBundle.isHasOnlineSettlementTransaction()};
        double[] totals = {addingBundle.getCashValue(), addingBundle.getCardValue(), addingBundle.getCreditValue(),
            addingBundle.getStaffWelfareValue(), addingBundle.getVoucherValue(), addingBundle.getIouValue(),
            addingBundle.getAgentValue(), addingBundle.getChequeValue(), addingBundle.getSlipValue(),
            addingBundle.getEwalletValue(), addingBundle.getPatientDepositValue(),
            addingBundle.getPatientPointsValue(), addingBundle.getOnlineSettlementValue()};

        List<String> baseColumns = Arrays.asList("Serial", "Date & Time", "Bill No", "Bill Type", "Doctor", "Net Total");
        List<String> methodColumns = new ArrayList<>();
        for (int i = 0; i < flags.length; i++) {
            if (flags[i]) {
                methodColumns.add(methodLabels[i]);
            }
        }
        int totalColumns = baseColumns.size() + methodColumns.size();
        float[] columnWidths = new float[totalColumns];
        float[] baseWidths = {6, 13, 12, 16, 18, 11};
        for (int i = 0; i < totalColumns; i++) {
            columnWidths[i] = i < baseWidths.length ? baseWidths[i] : 10;
        }

        Table table = new Table(columnWidths);
        table.setWidth(UnitValue.createPercentValue(100));
        table.addHeaderCell(new Cell(1, totalColumns)
                .add(new Paragraph(addingBundle.getName()))
                .setBackgroundColor(ColorConstants.DARK_GRAY)
                .setFontColor(ColorConstants.WHITE)
                .setPadding(8)
                .setTextAlignment(TextAlignment.LEFT));
        for (String header : baseColumns) {
            table.addHeaderCell(new Cell()
                    .add(new Paragraph(header))
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(5)
                    .setTextAlignment(header.equals("Net Total") ? TextAlignment.RIGHT : TextAlignment.LEFT));
        }
        for (String header : methodColumns) {
            table.addHeaderCell(new Cell()
                    .add(new Paragraph(header))
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(5)
                    .setTextAlignment(TextAlignment.RIGHT));
        }

        SimpleDateFormat dateTimeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd");
        int serialNumber = 1;
        for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
            Bill bill = row.getBill();
            table.addCell(new Cell().add(new Paragraph(String.valueOf(serialNumber++))).setPadding(4));
            table.addCell(new Cell().add(new Paragraph(bill != null && bill.getCreatedAt() != null
                    ? dateTimeFormat.format(bill.getCreatedAt()) : "")).setPadding(4));
            table.addCell(new Cell().add(new Paragraph(bill != null && bill.getDeptId() != null ? bill.getDeptId() : "")).setPadding(4));
            table.addCell(new Cell().add(new Paragraph(bill != null && bill.getBillTypeAtomic() != null
                    ? bill.getBillTypeAtomic().getLabel() : "")).setPadding(4));
            table.addCell(new Cell().add(new Paragraph(row.getStaff() != null && row.getStaff().getPerson() != null
                    ? row.getStaff().getPerson().getNameWithTitle() : "")).setPadding(4));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bill != null ? bill.getNetTotal() : 0.0)))
                    .setTextAlignment(TextAlignment.RIGHT).setPadding(4));
            double[] values = {row.getCashValue(), row.getCardValue(), row.getCreditValue(), row.getStaffWelfareValue(),
                row.getVoucherValue(), row.getIouValue(), row.getAgentValue(), row.getChequeValue(), row.getSlipValue(),
                row.getEwalletValue(), row.getPatientDepositValue(), row.getPatientPointsValue(),
                row.getOnlineSettlementValue()};
            for (int i = 0; i < flags.length; i++) {
                if (flags[i]) {
                    table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", values[i])))
                            .setTextAlignment(TextAlignment.RIGHT).setPadding(4));
                }
            }

            if (!row.getChannelDoctorPaymentLines().isEmpty()) {
                Table lineTable = new Table(new float[]{14, 16, 11, 7, 26, 14, 12});
                lineTable.setWidth(UnitValue.createPercentValue(100));
                for (String header : new String[]{"Booking Bill No", "Session", "Session Date", "App No", "Patient", "Fee", "Paid"}) {
                    lineTable.addHeaderCell(new Cell()
                            .add(new Paragraph(header))
                            .setFontSize(8)
                            .setPadding(2)
                            .setTextAlignment(header.equals("Paid") ? TextAlignment.RIGHT : TextAlignment.LEFT));
                }
                for (ChannelDoctorPaymentLine line : row.getChannelDoctorPaymentLines()) {
                    lineTable.addCell(new Cell().add(new Paragraph(line.getBookingBillNo() != null ? line.getBookingBillNo() : "")).setFontSize(8).setPadding(2));
                    lineTable.addCell(new Cell().add(new Paragraph(line.getSessionName() != null ? line.getSessionName() : "")).setFontSize(8).setPadding(2));
                    lineTable.addCell(new Cell().add(new Paragraph(line.getSessionDate() != null ? dateFormat.format(line.getSessionDate()) : "")).setFontSize(8).setPadding(2));
                    lineTable.addCell(new Cell().add(new Paragraph(line.getAppointmentNo() != null ? String.valueOf(line.getAppointmentNo()) : "")).setFontSize(8).setPadding(2));
                    lineTable.addCell(new Cell().add(new Paragraph(line.getPatientName() != null ? line.getPatientName() : "")).setFontSize(8).setPadding(2));
                    lineTable.addCell(new Cell().add(new Paragraph(line.getFeeName() != null ? line.getFeeName() : "")).setFontSize(8).setPadding(2));
                    lineTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", line.getPaidValue())))
                            .setFontSize(8).setPadding(2).setTextAlignment(TextAlignment.RIGHT));
                }
                table.addCell(new Cell(1, totalColumns).add(lineTable).setPaddingLeft(20).setPaddingTop(2).setPaddingBottom(4));
            }
        }

        table.addCell(new Cell(1, 5).add(new Paragraph("Total")).setBackgroundColor(ColorConstants.LIGHT_GRAY).setPadding(4));
        table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", addingBundle.getTotal() != null ? addingBundle.getTotal() : 0.0)))
                .setBackgroundColor(ColorConstants.LIGHT_GRAY).setTextAlignment(TextAlignment.RIGHT).setPadding(4));
        for (int i = 0; i < flags.length; i++) {
            if (flags[i]) {
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", totals[i])))
                        .setBackgroundColor(ColorConstants.LIGHT_GRAY).setTextAlignment(TextAlignment.RIGHT).setPadding(4));
            }
        }

        document.add(table);
    }

    private void populateTableForpharmacyServiceCancellations(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // Handle empty data case - create simple table with "No Data" message
            Table noDataTable = new Table(1);
            noDataTable.setWidth(UnitValue.createPercentValue(100));

            // Add header with bundle name
            Cell headerCell = new Cell()
                    .add(new Paragraph("No Data for " + addingBundle.getName()))
                    .setBackgroundColor(ColorConstants.DARK_GRAY)
                    .setFontColor(ColorConstants.WHITE)
                    .setPadding(8);
            noDataTable.addHeaderCell(headerCell);

            document.add(noDataTable);
            return;
        }

        boolean includeBillType = true;

        // Define column structure based on template
        int totalColumns = includeBillType ? 6 : 5;

        // Create column widths array
        float[] columnWidths;
        if (includeBillType) {
            columnWidths = new float[]{8, 20, 15, 15, 25, 17}; // Serial, Date&Time, Bill No, Bill Type, Patient, Net Total
        } else {
            columnWidths = new float[]{8, 20, 15, 32, 25}; // Serial, Date&Time, Bill No, Patient, Net Total
        }

        // Create table
        Table table = new Table(columnWidths);
        table.setWidth(UnitValue.createPercentValue(100));
        table.setMarginLeft(8); // Equivalent to m-2 class margin

        // Add table header with bundle name (equivalent to f:facet="header")
        Cell titleCell = new Cell(1, totalColumns)
                .add(new Paragraph(addingBundle.getName()))
                .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                .setPadding(8)
                .setTextAlignment(TextAlignment.LEFT)
                .setBold();
        table.addHeaderCell(titleCell);

        // Add column headers
        table.addHeaderCell(new Cell()
                .add(new Paragraph("Serial"))
                .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                .setPadding(5)
                .setTextAlignment(TextAlignment.CENTER));

        table.addHeaderCell(new Cell()
                .add(new Paragraph("Date & Time"))
                .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                .setPadding(5)
                .setTextAlignment(TextAlignment.LEFT));

        table.addHeaderCell(new Cell()
                .add(new Paragraph("Bill No"))
                .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                .setPadding(5)
                .setTextAlignment(TextAlignment.LEFT));

        if (includeBillType) {
            table.addHeaderCell(new Cell()
                    .add(new Paragraph("Bill Type"))
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(5)
                    .setTextAlignment(TextAlignment.LEFT));
        }

        table.addHeaderCell(new Cell()
                .add(new Paragraph("Patient"))
                .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                .setPadding(5)
                .setTextAlignment(TextAlignment.LEFT));

        table.addHeaderCell(new Cell()
                .add(new Paragraph("Net Total"))
                .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                .setPadding(5)
                .setTextAlignment(TextAlignment.RIGHT));

        // Add data rows
        int serialNumber = 1;
        for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
            // Serial number (n+1 equivalent)
            table.addCell(new Cell()
                    .add(new Paragraph(String.valueOf(serialNumber++)))
                    .setTextAlignment(TextAlignment.CENTER)
                    .setPadding(4));

            // Date & Time - try payment.bill first, fallback to row.bill for bill-based rows
            String dateTimeStr = "N/A";
            if (row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getCreatedAt() != null) {
                dateTimeStr = row.getPayment().getBill().getCreatedAt().toString();
            } else if (row.getBill() != null && row.getBill().getCreatedAt() != null) {
                dateTimeStr = row.getBill().getCreatedAt().toString();
            }
            table.addCell(new Cell().add(new Paragraph(dateTimeStr)));


            // Bill No - using insId instead of deptId as per the template
            table.addCell(new Cell()
                    .add(new Paragraph(row.getBill().getInsId() != null ? row.getBill().getInsId() : ""))
                    .setPadding(4));

            // Bill Type (conditional column)
            if (includeBillType) {
                table.addCell(new Cell()
                        .add(new Paragraph(row.getBill().getBillTypeAtomic() != null ?
                                row.getBill().getBillTypeAtomic().toString() : ""))
                        .setPadding(4));
            }

            // Patient
            String patientName = "";
            if (row.getBill().getPatient() != null &&
                    row.getBill().getPatient().getPerson() != null) {
                patientName = row.getBill().getPatient().getPerson().getNameWithTitle();
            }
            table.addCell(new Cell()
                    .add(new Paragraph(patientName))
                    .setPadding(4));

            // Net Total
            table.addCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", row.getBill().getNetTotal())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setPadding(4));
        }

        // Add footer row with total (equivalent to f:facet="footer")
        // Empty cells for non-total columns
        int emptyFooterCells = includeBillType ? 5 : 4;
        for (int i = 0; i < emptyFooterCells; i++) {
            table.addFooterCell(new Cell().add(new Paragraph("")).setPadding(4));
        }

        // Net Total footer
        table.addFooterCell(new Cell()
                .add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())))
                .setTextAlignment(TextAlignment.RIGHT)
                .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                .setBold()
                .setPadding(4));

        document.add(table);
    }

    private void populateTableForopdServiceBilled(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // Handle empty data case - create simple table with "No Data" message
            Table noDataTable = new Table(1);
            noDataTable.setWidth(UnitValue.createPercentValue(100));

            // Add header with bundle name
            Cell headerCell = new Cell()
                    .add(new Paragraph("No Data for " + addingBundle.getName()))
                    .setBackgroundColor(ColorConstants.DARK_GRAY)
                    .setFontColor(ColorConstants.WHITE)
                    .setPadding(8);
            noDataTable.addHeaderCell(headerCell);

            document.add(noDataTable);
            return;
        }

        // Calculate dynamic column count based on available transaction types
        List<String> dynamicColumns = new ArrayList<>();

        // Add base columns
        List<String> baseColumns = Arrays.asList("Serial", "Date & Time", "Bill No", "Bill Type", "Patient", "Net Total");

        // Add conditional payment type columns based on bundle properties
        if (addingBundle.isHasCashTransaction()) {
            dynamicColumns.add("Cash");
        }
        if (addingBundle.isHasCardTransaction()) {
            dynamicColumns.add("Card");
        }
        if (addingBundle.isHasCreditTransaction()) {
            dynamicColumns.add("Credit");
        }
        if (addingBundle.isHasStaffWelfareTransaction()) {
            dynamicColumns.add("Staff Welfare");
        }
        if (addingBundle.isHasVoucherTransaction()) {
            dynamicColumns.add("Voucher");
        }
        if (addingBundle.isHasIouTransaction()) {
            dynamicColumns.add("IOU");
        }
        if (addingBundle.isHasAgentTransaction()) {
            dynamicColumns.add("Agent");
        }
        if (addingBundle.isHasChequeTransaction()) {
            dynamicColumns.add("Cheque");
        }
        if (addingBundle.isHasSlipTransaction()) {
            dynamicColumns.add("Slip");
        }
        if (addingBundle.isHasEWalletTransaction()) {
            dynamicColumns.add("eWallet");
        }
        if (addingBundle.isHasPatientDepositTransaction()) {
            dynamicColumns.add("Patient Deposit");
        }
        if (addingBundle.isHasPatientPointsTransaction()) {
            dynamicColumns.add("Patient Points");
        }
        if (addingBundle.isHasOnCallTransaction()) { // Assuming this maps to Online Settlement
            dynamicColumns.add("Online Settlement");
        }

        // Calculate total columns
        int totalColumns = baseColumns.size() + dynamicColumns.size();

        // Create column widths array - adjust as needed
        float[] columnWidths = new float[totalColumns];
        columnWidths[0] = 8;  // Serial
        columnWidths[1] = 15; // Date & Time
        columnWidths[2] = 12; // Bill No
        columnWidths[3] = 12; // Bill Type
        columnWidths[4] = 20; // Patient
        columnWidths[5] = 12; // Net Total

        // Set equal widths for payment type columns
        float paymentColumnWidth = 10;
        for (int i = 6; i < totalColumns; i++) {
            columnWidths[i] = paymentColumnWidth;
        }

        // Create table
        Table table = new Table(columnWidths);
        table.setWidth(UnitValue.createPercentValue(100));

        // Add title header spanning all columns
        Cell titleCell = new Cell(1, totalColumns)
                .add(new Paragraph(addingBundle.getName()))
                .setBackgroundColor(ColorConstants.DARK_GRAY)
                .setFontColor(ColorConstants.WHITE)
                .setPadding(8)
                .setTextAlignment(TextAlignment.LEFT);
        table.addHeaderCell(titleCell);

        // Add column headers
        for (String header : baseColumns) {
            Cell headerCell = new Cell()
                    .add(new Paragraph(header))
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(5)
                    .setTextAlignment(header.equals("Serial") ? TextAlignment.CENTER :
                            (header.equals("Net Total") ? TextAlignment.RIGHT : TextAlignment.LEFT));
            table.addHeaderCell(headerCell);
        }

        for (String header : dynamicColumns) {
            Cell headerCell = new Cell()
                    .add(new Paragraph(header))
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(5)
                    .setTextAlignment(TextAlignment.RIGHT);
            table.addHeaderCell(headerCell);
        }

        // Add data rows
        int serialNumber = 1;
        for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
            // Serial number
            table.addCell(new Cell()
                    .add(new Paragraph(String.valueOf(serialNumber++)))
                    .setTextAlignment(TextAlignment.CENTER)
                    .setPadding(4));

            // Date & Time - try payment.bill first, fallback to row.bill for bill-based rows
            String dateTimeStr = "N/A";
            if (row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getCreatedAt() != null) {
                dateTimeStr = row.getPayment().getBill().getCreatedAt().toString();
            } else if (row.getBill() != null && row.getBill().getCreatedAt() != null) {
                dateTimeStr = row.getBill().getCreatedAt().toString();
            }
            table.addCell(new Cell().add(new Paragraph(dateTimeStr)));

            // Bill No
            table.addCell(new Cell()
                    .add(new Paragraph(row.getBill().getDeptId() != null ? row.getBill().getDeptId() : ""))
                    .setPadding(4));

            // Bill Type
            table.addCell(new Cell()
                    .add(new Paragraph(row.getBill().getBillTypeAtomic() != null ? row.getBill().getBillTypeAtomic().toString() : ""))
                    .setPadding(4));

            // Patient
            String patientName = "";
            if (row.getBill().getPatient() != null &&
                    row.getBill().getPatient().getPerson() != null) {
                patientName = row.getBill().getPatient().getPerson().getNameWithTitle();
            }
            table.addCell(new Cell()
                    .add(new Paragraph(patientName))
                    .setPadding(4));

            // Net Total
            table.addCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", row.getBill().getNetTotal())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setPadding(4));

            // Add dynamic payment columns
            if (addingBundle.isHasCashTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getCashValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasCardTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getCardValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasCreditTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getCreditValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getStaffWelfareValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasVoucherTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getVoucherValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasIouTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getIouValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasAgentTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getAgentValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasChequeTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getChequeValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasSlipTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getSlipValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasEWalletTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getEwalletValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getPatientDepositValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getPatientPointsValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
            if (addingBundle.isHasOnCallTransaction()) {
                table.addCell(new Cell()
                        .add(new Paragraph(String.format("%,.2f", row.getOnlineSettlementValue())))
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setPadding(4));
            }
        }

        // Add footer row with totals
        // Empty cells for first columns
        for (int i = 0; i < 5; i++) {
            table.addFooterCell(new Cell().add(new Paragraph("")).setPadding(4));
        }

        // Net Total footer
        table.addFooterCell(new Cell()
                .add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())))
                .setTextAlignment(TextAlignment.RIGHT)
                .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                .setPadding(4));

        // Add footer totals for payment columns
        if (addingBundle.isHasCashTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getCashValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasCardTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getCardValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasCreditTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getCreditValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasStaffWelfareTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getStaffWelfareValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasVoucherTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getVoucherValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasIouTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getIouValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasAgentTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getAgentValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasChequeTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getChequeValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasSlipTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getSlipValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasEWalletTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getEwalletValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasPatientDepositTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getPatientDepositValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasPatientPointsTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getPatientPointsValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }
        if (addingBundle.isHasOnCallTransaction()) {
            table.addFooterCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getOnlineSettlementValue())))
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setBackgroundColor(ColorConstants.LIGHT_GRAY)
                    .setPadding(4));
        }

        document.add(table);
    }


    private void populateTableForCreditCards(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, add a paragraph stating this
            Paragraph noDataParagraph = new Paragraph("No Data for " + addingBundle.getName());
            document.add(noDataParagraph);
        } else {
            // Create a new Table for each call
            Table table = new Table(new float[]{10, 10, 10, 15, 15, 15, 15}); // Adjust column widths as necessary
            table.useAllAvailableWidth();

            // Add title row with the report name and total
            table.addCell(new Cell(1, 6).add(new Paragraph(addingBundle.getName())));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT))); // Formatting total as a string

            // Add header row only when there is data
            String[] headers = {"Bill No", "Bill Class", "Bill Type", "Card Ref. Number", "Bank", "Reference Bill", "Fee"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header)));
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null ? row.getPayment().getBill().getDeptId() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getBillClassType() != null ? row.getPayment().getBill().getBillClassType().toString() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null ? row.getPayment().getBill().getCreatedAt().toString() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        (row.getPayment() != null && row.getPayment().getCreditCardRefNo() != null) ? row.getPayment().getCreditCardRefNo() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBank() != null ? row.getPayment().getBank().getName() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getBackwardReferenceBill() != null && row.getPayment().getBill().getBackwardReferenceBill().getDeptId() != null ? row.getPayment().getBill().getBackwardReferenceBill().getDeptId() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        String.format("%,.2f", row.getPayment() != null ? row.getPayment().getPaidValue() : 0.0)).setTextAlignment(TextAlignment.RIGHT))); // Format as string
            }

            // Add the table to the document
            document.add(table);
        }
    }

    private void populateTableForProfessionalPayments(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, add a paragraph stating this
            Paragraph noDataParagraph = new Paragraph("No Data for " + addingBundle.getName());
            document.add(noDataParagraph);
        } else {
            // Create a new Table for each call
            Table table = new Table(new float[]{10, 20, 10}); // Set column widths. Adjust as necessary
            table.useAllAvailableWidth();

            // Add title row with the report name and total
            table.addCell(new Cell(1, 2)
                    .add(new Paragraph(addingBundle.getName())));
            table.addCell(new Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT))); // Formatting total as a string

            // Add header row only when there is data
            String[] headers = {"Bill No", "Professional", "Fee"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header)));
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null ? row.getBill().getDeptId() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null && row.getBill().getStaff() != null && row.getBill().getStaff().getPerson() != null ? row.getBill().getStaff().getPerson().getNameWithTitle() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        String.format("%,.2f", row.getBill() != null ? row.getBill().getNetTotal() : 0.0)).setTextAlignment(TextAlignment.RIGHT))); // Format as string
            }

            // Add the table to the document
            document.add(table);
        }
    }

    private void populateTableForPettyCashPayments(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, add a paragraph stating this
            Paragraph noDataParagraph = new Paragraph("No Data for " + addingBundle.getName());
            document.add(noDataParagraph);
        } else {
            // Create a new Table for each call
            Table table = new Table(new float[]{10, 15, 15, 40}); // Adjust column widths
            table.useAllAvailableWidth();

            // Add title row with the report name and total
            table.addCell(new Cell(1, 3).add(new Paragraph(addingBundle.getName())));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT))); // Formatting total as a string

            // Add header row only when there is data
            String[] headers = {"Bill No", "Bill Type", "Fee", "Reference Bills"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header)));
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph((row.getBill() != null && row.getBill().getDeptId() != null) ? row.getBill().getDeptId() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(row.getBill() != null ? row.getBill().getBillTypeAtomic().getLabel() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        String.format("%,.2f", row.getBill() != null ? row.getBill().getNetTotal() : 0.0)).setTextAlignment(TextAlignment.RIGHT))); // Format as string

                String refBills = Stream.of(
                        row.getBill().getBackwardReferenceBill(),
                        row.getBill().getForwardReferenceBill(),
                        row.getBill().getReferenceBill(),
                        row.getBill().getRefundedBill(),
                        row.getBill().getCancelledBill(),
                        row.getBill().getBilledBill())
                        .filter(Objects::nonNull)
                        .map(b -> Optional.ofNullable(b.getDeptId()).orElse("N/A"))
                        .collect(Collectors.joining(", "));

                // Merge cells for Reference Bills
                Cell refBillCell = new Cell(1, 3).add(new Paragraph(refBills));
                table.addCell(refBillCell);
            }

            // Add the table to the document
            document.add(table);
        }
    }

    private void populateTableForPatientDeposits(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, add a paragraph stating this
            Paragraph noDataParagraph = new Paragraph("No Data for " + addingBundle.getName());
            document.add(noDataParagraph);
        } else {
            // Create a new Table for each call
            Table table = new Table(new float[]{10, 20, 20, 20}); // Set column widths. Adjust as necessary
            table.useAllAvailableWidth();

            // Add title row with the report name and total
            table.addCell(new com.itextpdf.layout.element.Cell(1, 3)
                    .add(new Paragraph(addingBundle.getName())));
            table.addCell(new com.itextpdf.layout.element.Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT))); // Formatting total as a string

            // Add header row only when there is data
            String[] headers = {"Bill No", "Patient", "Payment Method", "Value"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header)));
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null ? row.getBill().getDeptId() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null && row.getBill().getPatient() != null && row.getBill().getPatient().getPerson() != null ? row.getBill().getPatient().getPerson().getNameWithTitle() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null && row.getBill().getPaymentMethod() != null ? row.getBill().getPaymentMethod().getLabel() : "N/A")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null ? String.format("%,.2f", row.getBill().getNetTotal()) : "0.00").setTextAlignment(TextAlignment.RIGHT))); // Format as string
            }

            // Add the table to the document
            document.add(table);
        }
    }

    private void populateTableForCompanyCollection(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, add a paragraph stating this
            Paragraph noDataParagraph = new Paragraph("No Data for " + addingBundle.getName());
            document.add(noDataParagraph);
        } else {
            // Create a new Table for each call
            Table table = new Table(new float[]{10, 20, 20, 20}); // Set column widths. Adjust as necessary
            table.useAllAvailableWidth();

            // Add title row with the report name and total
            table.addCell(new com.itextpdf.layout.element.Cell(1, 3)
                    .add(new Paragraph(addingBundle.getName())));
            table.addCell(new com.itextpdf.layout.element.Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT))); // Formatting total as a string

            // Add header row only when there is data
            String[] headers = {"Bill No", "Company", "Payment Method", "Value"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header)));
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null ? row.getBill().getDeptId() : "Not available")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null && row.getBill().getFromInstitution() != null ? row.getBill().getFromInstitution().getName() : "Not available")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null && row.getBill().getPaymentMethod() != null ? row.getBill().getPaymentMethod().getLabel() : "Not available")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null ? String.format("%,.2f", row.getBill().getNetTotal()) : "0.00").setTextAlignment(TextAlignment.RIGHT))); // Format as string
            }

            // Add the table to the document
            document.add(table);
        }
    }

    private void populateTableForCcDeposits(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, add a paragraph stating this
            Paragraph noDataParagraph = new Paragraph("No Data for " + addingBundle.getName());
            document.add(noDataParagraph);
        } else {
            // Create a new Table for each call
            Table table = new Table(new float[]{10, 20, 20, 30, 20}); // Set column widths. Adjust as necessary
            table.useAllAvailableWidth();

            // Add title row with the report name and total
            table.addCell(new com.itextpdf.layout.element.Cell(1, 4)
                    .add(new Paragraph(addingBundle.getName())));
            table.addCell(new com.itextpdf.layout.element.Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT))); // Formatting total as a string

            // Add header row only when there is data
            String[] headers = {"Bill No", "Collecting Centre Name", "Collecting Centre Code", "Reference Bill", "Fee"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header)));
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null ? row.getBill().getDeptId() : "Not available")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null && row.getBill().getFromInstitution() != null ? row.getBill().getFromInstitution().getName() : "Not available")));

                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null && row.getBill().getFromInstitution() != null ? row.getBill().getFromInstitution().getCode() : "Not available")));

                String refBills = "";
                if (row.getBill() != null) {
                    // Concatenate all possible reference bills
                    refBills = Stream.of(
                            row.getBill().getBackwardReferenceBill(),
                            row.getBill().getForwardReferenceBill(),
                            row.getBill().getReferenceBill(),
                            row.getBill().getRefundedBill(),
                            row.getBill().getCancelledBill(),
                            row.getBill().getBilledBill())
                            .filter(Objects::nonNull)
                            .map(b -> b.getDeptId())
                            .filter(Objects::nonNull)
                            .collect(Collectors.joining(", "));
                }
                table.addCell(new Cell().add(new Paragraph(refBills.isEmpty() ? "Not available" : refBills)));

                table.addCell(new Cell().add(new Paragraph(
                        row.getBill() != null ? String.format("%,.2f", row.getBill().getNetTotal()) : "0.00").setTextAlignment(TextAlignment.RIGHT))); // Format as string
            }

            // Add the table to the document
            document.add(table);
        }
    }

    private void populateTableForItemSummaryGroupedByCategory(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create a new Table for each call
            Table table = new Table(new float[]{10, 40, 10, 10, 10, 10, 10}); // Example column widths
            table.useAllAvailableWidth();

            // Add title row with bundle name and total
            table.addCell(new com.itextpdf.layout.element.Cell(1, 6)
                    .add(new Paragraph(addingBundle.getName())));
            table.addCell(new com.itextpdf.layout.element.Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT))); // Formatting total as a string

            // Add headers
            String[] headers = {"Category", "Item / Service", "Count", "Hospital Fee", "Professional Fee", "Discount", "Net Amount"};
            for (String header : headers) {
                table.addHeaderCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(header)));
            }

            // Populate table with data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        row.getCategory() != null ? row.getCategory().getName() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        row.getItem() != null ? row.getItem().getName() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.valueOf(row.getItemCount())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemHospitalFee())).setTextAlignment(TextAlignment.RIGHT))); // Format as string
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemProfessionalFee())).setTextAlignment(TextAlignment.RIGHT))); // Format as string
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemDiscountAmount())).setTextAlignment(TextAlignment.RIGHT))); // Format as string
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemNetTotal())).setTextAlignment(TextAlignment.RIGHT))); // Format as string
            }

            // Add the table to the document
            document.add(table);
        } else {
            // Add a paragraph for no data
            Paragraph noDataParagraph = new Paragraph("No Data for " + addingBundle.getName());
            document.add(noDataParagraph);
        }
    }

    private void populateTableForCreditItemSummaryGroupedByCategory(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create a new Table for each call

            Table table = new Table(new float[]{40, 60, 10, 10, 10, 10, 10});
            table.useAllAvailableWidth();
            Style cellStyle = new Style().setFontSize(9);  // Set font size

            // Add title row with bundle name and total
            table.addCell(new com.itextpdf.layout.element.Cell(1, 6)
                    .add(new Paragraph(addingBundle.getName())));
            table.addCell(new com.itextpdf.layout.element.Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT))); // Formatting total as a string

            // Add headers
            String[] headers = {"Category", "Item / Service", "Count", "Hospital Fee", "Professional Fee", "Discount", "Net Amount"};
            for (String header : headers) {
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(header)));
            }

            // Populate table with data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        row.getCategory() != null ? row.getCategory().getName() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        row.getItem() != null ? row.getItem().getName() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.valueOf(row.getItemCount())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemHospitalFee())).setTextAlignment(TextAlignment.RIGHT))); // Format as string
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemProfessionalFee())).setTextAlignment(TextAlignment.RIGHT))); // Format as string
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemDiscountAmount())).setTextAlignment(TextAlignment.RIGHT))); // Format as string
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemNetTotal())).setTextAlignment(TextAlignment.RIGHT))); // Format as string
            }

            table.getChildren().forEach(element -> {
                if (element instanceof Cell) {
                    ((Cell) element).addStyle(cellStyle);
                }
            });

            // Add the table to the document
            document.add(table);
        } else {
            // Add a paragraph for no data
            Paragraph noDataParagraph = new Paragraph("No Data for " + addingBundle.getName());
            document.add(noDataParagraph);
        }
    }

    private void populateTableForIncomeByCategoryWithProfessionalFee(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {

            document.add(new Paragraph(addingBundle.getName()));
            document.add(new Paragraph(CommonFunctions.getDateTimeFormat(searchController.getFromDate()) + " to " + CommonFunctions.getDateTimeFormat(searchController.getToDate())));

            Table table = new Table(new float[]{55, 20, 25, 25, 25, 25, 25});
            table.setWidth(UnitValue.createPercentValue(100));

            // Add headers
            String[] headers = {"Category", "Count", "Gross Value", "Hospital Fee", "Professional Fee", "Discount", "Net Amount"};
            for (String header : headers) {
                table.addHeaderCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(header)));
            }

            table.addFooterCell(new com.itextpdf.layout.element.Cell(1, 6).add(new Paragraph("Total")));
            table.addFooterCell(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT));

            // Populate table with data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        row.getCategory() != null ? row.getCategory().getName() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.valueOf(row.getItemCount())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemTotal())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemHospitalFee())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemProfessionalFee())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemDiscountAmount())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemNetTotal())).setTextAlignment(TextAlignment.RIGHT)));
            }

            // Add the table to the document
            document.add(table);
        } else {
            // Add a paragraph for no data
            Paragraph noDataParagraph = new Paragraph("No Data for " + addingBundle.getName());
            document.add(noDataParagraph);
        }
    }

    private void populateTableForIncomeByCategoryWithoutProfessionalFee(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {

            document.add(new Paragraph(addingBundle.getName()));
            document.add(new Paragraph(CommonFunctions.getDateTimeFormat(searchController.getFromDate()) + " to " + CommonFunctions.getDateTimeFormat(searchController.getToDate())));

            Table table = new Table(new float[]{55, 20, 25, 25, 25, 25});
            table.setWidth(UnitValue.createPercentValue(100));

            // Add headers
            String[] headers = {"Category", "Count", "Gross Value", "Hospital Fee", "Discount", "Net Amount"};
            for (String header : headers) {
                table.addHeaderCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(header)));
            }

            table.addFooterCell(new com.itextpdf.layout.element.Cell(1, 5).add(new Paragraph("Total")));
            table.addFooterCell(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT));

            // Populate table with data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        row.getCategory() != null ? row.getCategory().getName() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.valueOf(row.getItemCount())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemTotal())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemHospitalFee())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemDiscountAmount())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(
                        String.format("%,.2f", row.getItemNetTotal())).setTextAlignment(TextAlignment.RIGHT)));
            }

            // Add the table to the document
            document.add(table);
        } else {
            // Add a paragraph for no data
            Paragraph noDataParagraph = new Paragraph("No Data for " + addingBundle.getName());
            document.add(noDataParagraph);
        }
    }

    private void populateTableForItemizedSalesReportWithProfessionalFee(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle != null && addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph(addingBundle.getName()));
            document.add(new Paragraph(CommonFunctions.getDateTimeFormat(searchController.getFromDate()) + " to " + CommonFunctions.getDateTimeFormat(searchController.getToDate())));

            Table table = new Table(new float[]{40, 10, 60, 10, 20, 20, 10, 10, 10, 10});
            table.setWidth(UnitValue.createPercentValue(100));

            Style cellStyle = new Style().setFontSize(8);  // Set font size

            // Add headers
            String[] headers = {"Category", "Code", "Item/Service", "Count", "Bill No", "Patient", "Hospital Fee", "Professional Fee", "Discount", "Net Amount"};
            for (String header : headers) {
                table.addHeaderCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(header)));
                table.addStyle(cellStyle);
            }

            table.addFooterCell(new com.itextpdf.layout.element.Cell(1, 9).add(new Paragraph("Total")));
            table.addFooterCell(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT));

            // Populate table with data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(row.getCategory() != null && row.getCategory().getName() != null ? row.getCategory().getName() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(row.getItem() != null && row.getItem().getCode() != null ? row.getItem().getCode() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(row.getItem() != null && row.getItem().getName() != null ? row.getItem().getName() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(String.valueOf(row.getItemCount())).setTextAlignment(TextAlignment.RIGHT)));

                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(row.getBillItem() != null && row.getBillItem().getBill() != null && row.getBillItem().getBill().getDeptId() != null ? row.getBillItem().getBill().getDeptId() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(row.getBillItem() != null && row.getBillItem().getBill() != null && row.getBillItem().getBill().getPatient() != null && row.getBillItem().getBill().getPatient().getPerson() != null ? row.getBillItem().getBill().getPatient().getPerson().getNameWithTitle() : "")));

                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(String.format("%,.2f", row.getItemHospitalFee() != null ? row.getItemHospitalFee() : 0)).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(String.format("%,.2f", row.getItemProfessionalFee())).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(String.format("%,.2f", row.getItemDiscountAmount() != null ? row.getItemDiscountAmount() : 0)).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(String.format("%,.2f", row.getItemNetTotal() != null ? row.getItemNetTotal() : 0)).setTextAlignment(TextAlignment.RIGHT)));
            }

            table.getChildren().forEach(element -> {
                if (element instanceof Cell) {
                    ((Cell) element).addStyle(cellStyle);
                }
            });

            // Add the table to the document
            document.add(table);
        } else {
            // Add a paragraph for no data
            Paragraph noDataParagraph = new Paragraph("No Data for " + (addingBundle != null ? addingBundle.getName() : "unknown"));
            document.add(noDataParagraph);
        }

    }

    private void populateTableForItemizedSalesReportWithoutProfessionalFee(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle != null && addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph(addingBundle.getName()));
            document.add(new Paragraph(CommonFunctions.getDateTimeFormat(searchController.getFromDate()) + " to " + CommonFunctions.getDateTimeFormat(searchController.getToDate())));

            Table table = new Table(new float[]{40, 10, 60, 10, 20, 20, 10, 10, 10});
            table.setWidth(UnitValue.createPercentValue(100));
            Style cellStyle = new Style().setFontSize(8);  // Set font size

            // Add headers
            String[] headers = {"Category", "Code", "Item/Service", "Count", "Bill No", "Patient", "Hospital Fee", "Discount", "Net Amount"};
            for (String header : headers) {
                table.addHeaderCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(header)));
                table.addStyle(cellStyle);
            }

            table.addFooterCell(new com.itextpdf.layout.element.Cell(1, 8).add(new Paragraph("Total")));
            table.addFooterCell(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT));

            // Populate table with data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(row.getCategory() != null && row.getCategory().getName() != null ? row.getCategory().getName() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(row.getItem() != null && row.getItem().getCode() != null ? row.getItem().getCode() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(row.getItem() != null && row.getItem().getName() != null ? row.getItem().getName() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(String.valueOf(row.getItemCount())).setTextAlignment(TextAlignment.RIGHT)));

                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(row.getBillItem() != null && row.getBillItem().getBill() != null && row.getBillItem().getBill().getDeptId() != null ? row.getBillItem().getBill().getDeptId() : "")));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(row.getBillItem() != null && row.getBillItem().getBill() != null && row.getBillItem().getBill().getPatient() != null && row.getBillItem().getBill().getPatient().getPerson() != null ? row.getBillItem().getBill().getPatient().getPerson().getNameWithTitle() : "")));

                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(String.format("%,.2f", row.getItemHospitalFee() != null ? row.getItemHospitalFee() : 0)).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(String.format("%,.2f", row.getItemDiscountAmount() != null ? row.getItemDiscountAmount() : 0)).setTextAlignment(TextAlignment.RIGHT)));
                table.addCell(new com.itextpdf.layout.element.Cell().add(new Paragraph(String.format("%,.2f", row.getItemNetTotal() != null ? row.getItemNetTotal() : 0)).setTextAlignment(TextAlignment.RIGHT)));
            }

            table.getChildren().forEach(element -> {
                if (element instanceof Cell) {
                    ((Cell) element).addStyle(cellStyle);
                }
            });

            // Add the table to the document
            document.add(table);
        } else {
            // Add a paragraph for no data
            Paragraph noDataParagraph = new Paragraph("No Data for " + (addingBundle != null ? addingBundle.getName() : "unknown"));
            document.add(noDataParagraph);
        }

    }

    private void populateTableForDepartmentCollection(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, add a paragraph stating this
            Paragraph noDataParagraph = new Paragraph("No Data for " + addingBundle.getName());
            document.add(noDataParagraph);
        } else {
            // Create a new Table for each call
            Table table = new Table(new float[]{10, 40}); // Set column widths. Adjust as necessary
            table.useAllAvailableWidth();

            // Add title row with the report name and total
            table.addCell(new com.itextpdf.layout.element.Cell(1, 1)
                    .add(new Paragraph(addingBundle.getName())));
            table.addCell(new com.itextpdf.layout.element.Cell()
                    .add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT))); // Formatting total as a string

            // Add header row only when there is data
            String[] headers = {"Department", "Collection"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header)));
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getDepartment() != null ? row.getDepartment().getName() : "Not available")));
                table.addCell(new Cell().add(new Paragraph(
                        String.format("%,.2f", row.getRowValue() != null ? row.getRowValue() : 0.0)).setTextAlignment(TextAlignment.RIGHT))); // Format as string
            }

            // Add the table to the document
            document.add(table);
        }
    }

    private void populateTitleBundleForPdf(Document document, ReportTemplateRowBundle addingBundle) {
        // Create a solid line separator
        SolidLine lineDrawer = new SolidLine(1f); // 1f is the line width
        LineSeparator lineSeparator = new LineSeparator(lineDrawer);
        lineSeparator.setStrokeColor(ColorConstants.BLACK); // Set color of the line

        // Visual separator before the title
        document.add(lineSeparator);

        // Create a table with two columns
        float[] columnWidths = {2, 1}; // Adjust column widths as needed
        Table table; // Remove table border
        table = new Table(columnWidths)
                .useAllAvailableWidth();

        // Left-aligned cell (Title)
        Cell titleCell = new Cell()
                .add(new Paragraph(addingBundle.getName()).setBold().setTextAlignment(TextAlignment.LEFT));
        titleCell.setBorder(Border.NO_BORDER);
        table.addCell(titleCell);

        // Right-aligned cell (Total)
        Cell totalCell = new Cell()
                .add(new Paragraph("Total  : " + String.format("%,.2f", addingBundle.getTotal())).setItalic().setTextAlignment(TextAlignment.RIGHT));
        totalCell.setBorder(Border.NO_BORDER);
        table.addCell(totalCell);
        table.setMarginBottom(8);
        table.setMarginTop(8);
        table.setBorder(Border.NO_BORDER);

        // Add the table to the document
        document.add(table);

        // Visual separator after the total
        document.add(lineSeparator);
    }

    /**
     * Date/time pattern for the report header and footer, taken from the
     * application preference so the exported PDF matches what the page shows
     * rather than a pattern hardcoded here. UserPreference already falls back
     * to "dd MMM yyyy HH:mm:ss" when unset; this guards the preference itself
     * being unavailable.
     */
    private String reportDateTimeFormat() {
        if (sessionController != null && sessionController.getApplicationPreference() != null) {
            String pattern = sessionController.getApplicationPreference().getLongDateTimeFormat();
            if (pattern != null && !pattern.trim().isEmpty()) {
                return pattern;
            }
        }
        return "dd MMM yyyy HH:mm:ss";
    }

    /**
     * Formatter for the configured pattern; an invalid stored pattern falls back
     * to the default instead of failing the whole PDF.
     */
    private SimpleDateFormat reportDateTimeFormatter() {
        try {
            return new SimpleDateFormat(reportDateTimeFormat());
        } catch (IllegalArgumentException e) {
            return new SimpleDateFormat("dd MMM yyyy HH:mm:ss");
        }
    }

    private void addReportHeader(Document document, ReportTemplateRowBundle bundle) {
        SimpleDateFormat sdf = reportDateTimeFormatter();

        String institutionName = sessionController.getInstitution() != null
                ? sessionController.getInstitution().getName()
                : "Institution";

        // ===== Main Title =====
        Paragraph hospitalPara = new Paragraph(institutionName)
                .setBold()
                .setFontSize(16)
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginBottom(2);
        document.add(hospitalPara);

        Paragraph reportTitlePara = new Paragraph(bundle.getPrintableName() != null ? bundle.getPrintableName() : "Report")
                .setFontSize(12)
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginBottom(12);
        document.add(reportTitlePara);

        if (bundle.getDescription() != null && !bundle.getDescription().isEmpty()) {
            Paragraph descPara = new Paragraph(bundle.getDescription())
                    .setFontSize(10)
                    .setTextAlignment(TextAlignment.CENTER)
                    .setMarginBottom(10);
            document.add(descPara);
        }

        // This header is shared by every bundle PDF, not just the cashier
        // reports. Only draw the filter box for a bundle whose generator
        // actually snapshotted its filters - otherwise every field reads null
        // and the box would claim "All Institutions / All Users" on a report
        // that never had those filters.
        if (!bundle.hasFilterSummary()) {
            SolidLine headerLine = new SolidLine(1.5f);
            LineSeparator headerSeparator = new LineSeparator(headerLine);
            headerSeparator.setStrokeColor(ColorConstants.BLACK);
            document.add(headerSeparator);
            document.add(new Paragraph("").setMarginBottom(5));
            return;
        }

        // ===== Filter Box (2 columns x 3 rows) =====
        Table filterTable = new Table(UnitValue.createPercentArray(new float[]{50f, 50f}))
                .useAllAvailableWidth();

        filterTable.addCell(createFilterCell(
                "FROM DATE",
                bundle.getFromDate() != null ? sdf.format(bundle.getFromDate()) : ""
        ));

        filterTable.addCell(createFilterCell(
                "TO DATE",
                bundle.getToDate() != null ? sdf.format(bundle.getToDate()) : ""
        ));

        filterTable.addCell(createFilterCell(
                "INSTITUTION",
                bundle.getFilterInstitution() != null
                        ? bundle.getFilterInstitution().getName()
                        : "All Institutions"
        ));

        filterTable.addCell(createFilterCell(
                "SITE",
                bundle.getFilterSite() != null
                        ? bundle.getFilterSite().getName()
                        : "All Sites"
        ));

        filterTable.addCell(createFilterCell(
                "DEPARTMENT",
                bundle.getFilterDepartment() != null
                        ? bundle.getFilterDepartment().getName()
                        : "All Departments"
        ));

        filterTable.addCell(createFilterCell(
                "CASHIER / USER",
                bundle.getFilterWebUser() != null
                        ? bundle.getFilterWebUserDisplayName()
                        : "All Users"
        ));

        document.add(filterTable);
        document.add(new Paragraph(" ").setMarginBottom(8));
    }
    
    private Cell createFilterCell(String label, String value) {
        Paragraph labelPara = new Paragraph(label)
                .setBold()
                .setFontSize(9)
                .setMarginBottom(4);

        Paragraph valuePara = new Paragraph(value != null ? value : "")
                .setFontSize(11)
                .setMarginBottom(0);

        Div content = new Div();
        content.add(labelPara);
        content.add(valuePara);

        return new Cell()
                .add(content)
                .setPaddingTop(10)
                .setPaddingBottom(10)
                .setPaddingLeft(12)
                .setPaddingRight(12)
                .setBorder(new SolidBorder(new DeviceGray(0.85f), 1));
    }

    private void addDtoReportHeader(Document document, com.divudi.core.data.dto.DailyReturnBundleDTO rootBundle) {
        String institutionName = "";
        if (sessionController != null && sessionController.getLoggedUser() != null
                && sessionController.getLoggedUser().getInstitution() != null) {
            institutionName = sessionController.getLoggedUser().getInstitution().getName();
        }

        if (!institutionName.isEmpty()) {
            Paragraph instPara = new Paragraph(institutionName)
                    .setBold()
                    .setFontSize(16)
                    .setTextAlignment(TextAlignment.CENTER)
                    .setMarginBottom(2);
            document.add(instPara);
        }

        Paragraph titlePara = new Paragraph(rootBundle.getName())
                .setBold()
                .setFontSize(14)
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginBottom(2);
        document.add(titlePara);

        if (rootBundle.getDescription() != null && !rootBundle.getDescription().isEmpty()) {
            Paragraph descPara = new Paragraph(rootBundle.getDescription())
                    .setFontSize(10)
                    .setTextAlignment(TextAlignment.CENTER)
                    .setMarginBottom(10);
            document.add(descPara);
        }

        SolidLine headerLine = new SolidLine(1.5f);
        LineSeparator headerSeparator = new LineSeparator(headerLine);
        headerSeparator.setStrokeColor(ColorConstants.BLACK);
        document.add(headerSeparator);
        document.add(new Paragraph("").setMarginBottom(5));
    }

    private void addReportFooter(Document document) {
        String userName = sessionController.getLoggedUser() != null
                ? sessionController.getLoggedUser().getName()
                : "";
        String printedTime = reportDateTimeFormatter().format(new Date());

        document.add(new Paragraph(" "));

        Table footerTable = new Table(UnitValue.createPercentArray(new float[]{50, 50}))
                .useAllAvailableWidth();

        footerTable.addCell(new Cell()
                .add(new Paragraph("Printed By : " + userName).setFontSize(9))
                .setBorder(Border.NO_BORDER)
                .setTextAlignment(TextAlignment.LEFT));

        footerTable.addCell(new Cell()
                .add(new Paragraph("Printed On : " + printedTime).setFontSize(9))
                .setBorder(Border.NO_BORDER)
                .setTextAlignment(TextAlignment.RIGHT));

        document.add(footerTable);
    }

    /**
     * Summary-only bundle (e.g., Patient Deposit Receipts Summary, Carried Out Patient Deposit).
     * Display: Name | Total (single row, no detail rows)
     */
    private void populateSummaryOnlyBundleForPdf(Document document, ReportTemplateRowBundle addingBundle) {
        float[] columnWidths = {2, 1};
        Table table = new Table(columnWidths).useAllAvailableWidth();

        Cell nameCell = new Cell()
                .add(new Paragraph(addingBundle.getName()).setBold().setTextAlignment(TextAlignment.LEFT));
        nameCell.setBorder(Border.NO_BORDER);
        table.addCell(nameCell);

        Cell valueCell = new Cell()
                .add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT));
        valueCell.setBorder(Border.NO_BORDER);
        table.addCell(valueCell);

        table.setBorder(Border.NO_BORDER);
        document.add(table);
    }

    /**
     * Patient Deposit Utilization (patientDepositUtilization, patientDepositUtilizationSummary).
     * Display: Bill No | Date & Time | Patient | Bill Type | Value
     */
    private void populateTableForPatientDepositUtilization(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph("No Data for " + addingBundle.getName()));
        } else {
            Table table = new Table(new float[]{15, 20, 20, 15, 15}).useAllAvailableWidth();

            table.addCell(new Cell(1, 4).add(new Paragraph(addingBundle.getName()).setBold()));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT)));

            String[] headers = {"Bill No", "Date & Time", "Patient", "Bill Type", "Value"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header).setBold()));
            }

            SimpleDateFormat dtFormat = new SimpleDateFormat("dd MMM yyyy hh:mm a");
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getCreatedAt() != null
                                ? dtFormat.format(row.getPayment().getBill().getCreatedAt()) : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getBillTypeAtomic() != null
                                ? row.getPayment().getBill().getBillTypeAtomic().getLabel() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        String.format("%,.2f", row.getPayment() != null ? row.getPayment().getPaidValue() : 0.0))
                        .setTextAlignment(TextAlignment.RIGHT)));
            }

            document.add(table);
        }
    }

    /**
     * OPD/Pharmacy Patient Deposit Payments.
     * Display: Bill No | Date & Time | Patient | Department | Value
     */
    private void populateTableForOpdPatientDepositPayments(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph("No Data for " + addingBundle.getName()));
        } else {
            Table table = new Table(new float[]{15, 20, 20, 15, 15}).useAllAvailableWidth();

            table.addCell(new Cell(1, 4).add(new Paragraph(addingBundle.getName()).setBold()));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT)));

            String[] headers = {"Bill No", "Date & Time", "Patient", "Department", "Value"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header).setBold()));
            }

            SimpleDateFormat dtFormat = new SimpleDateFormat("dd MMM yyyy hh:mm a");
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getCreatedAt() != null
                                ? dtFormat.format(row.getPayment().getCreatedAt()) : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getDepartment() != null
                                ? row.getPayment().getBill().getDepartment().getName() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        String.format("%,.2f", row.getPayment() != null ? row.getPayment().getPaidValue() : 0.0))
                        .setTextAlignment(TextAlignment.RIGHT)));
            }

            document.add(table);
        }
    }

    /**
     * Inward Patient Deposit Payments.
     * Display: Bill No | BHT | Date & Time | Patient | Department | Value
     */
    private void populateTableForInwardPatientDepositPayments(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph("No Data for " + addingBundle.getName()));
        } else {
            Table table = new Table(new float[]{15, 10, 18, 18, 15, 12}).useAllAvailableWidth();

            table.addCell(new Cell(1, 5).add(new Paragraph(addingBundle.getName()).setBold()));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT)));

            String[] headers = {"Bill No", "BHT", "Date & Time", "Patient", "Department", "Value"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header).setBold()));
            }

            SimpleDateFormat dtFormat = new SimpleDateFormat("dd MMM yyyy hh:mm a");
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatientEncounter() != null
                                && row.getPayment().getBill().getPatientEncounter().getBhtNo() != null
                                ? row.getPayment().getBill().getPatientEncounter().getBhtNo() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getCreatedAt() != null
                                ? dtFormat.format(row.getPayment().getCreatedAt()) : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getDepartment() != null
                                ? row.getPayment().getBill().getDepartment().getName() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        String.format("%,.2f", row.getPayment() != null ? row.getPayment().getPaidValue() : 0.0))
                        .setTextAlignment(TextAlignment.RIGHT)));
            }

            document.add(table);
        }
    }

    /**
     * Cheque Payments (paymentReportCheque).
     * Display: Bill No | Date & Time | Patient | Cheque No | Cheque Date | Bank | Cheque Value
     */
    private void populateTableForChequePayments(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph("No Data for " + addingBundle.getName()));
        } else {
            Table table = new Table(new float[]{15, 18, 15, 10, 12, 12, 12}).useAllAvailableWidth();

            table.addCell(new Cell(1, 6).add(new Paragraph(addingBundle.getName()).setBold()));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT)));

            String[] headers = {"Bill No", "Date & Time", "Patient", "Cheque No", "Cheque Date", "Bank", "Cheque Value"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header).setBold()));
            }

            SimpleDateFormat dtFormat = new SimpleDateFormat("dd MMM yyyy hh:mm a");
            SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy");
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getCreatedAt() != null
                                ? dtFormat.format(row.getPayment().getBill().getCreatedAt()) : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getReferenceNo() != null
                                ? row.getPayment().getReferenceNo() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getChequeDate() != null
                                ? dateFormat.format(row.getPayment().getChequeDate()) : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBank() != null
                                ? row.getPayment().getBank().getName() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        String.format("%,.2f", row.getPayment() != null ? row.getPayment().getPaidValue() : 0.0))
                        .setTextAlignment(TextAlignment.RIGHT)));
            }

            document.add(table);
        }
    }

    /**
     * E-Wallet Payments (paymentReportEwallet).
     * Display: Bill No | Date & Time | Patient | eWallet Provider | Transaction Ref | eWallet Value
     */
    private void populateTableForEwalletPayments(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph("No Data for " + addingBundle.getName()));
        } else {
            Table table = new Table(new float[]{15, 18, 18, 15, 15, 12}).useAllAvailableWidth();

            table.addCell(new Cell(1, 5).add(new Paragraph(addingBundle.getName()).setBold()));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT)));

            String[] headers = {"Bill No", "Date & Time", "Patient", "eWallet Provider", "Transaction Ref", "eWallet Value"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header).setBold()));
            }

            SimpleDateFormat dtFormat = new SimpleDateFormat("dd MMM yyyy hh:mm a");
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getCreatedAt() != null
                                ? dtFormat.format(row.getPayment().getBill().getCreatedAt()) : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBank() != null
                                ? row.getPayment().getBank().getName() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getReferenceNo() != null
                                ? row.getPayment().getReferenceNo() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        String.format("%,.2f", row.getPayment() != null ? row.getPayment().getPaidValue() : 0.0))
                        .setTextAlignment(TextAlignment.RIGHT)));
            }

            document.add(table);
        }
    }

    /**
     * Slip Payments (paymentReportSlip).
     * Display: Bill No | Date & Time | Patient | Slip Number | Bank/Institution | Fee
     */
    private void populateTableForSlipPayments(Document document, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph("No Data for " + addingBundle.getName()));
        } else {
            Table table = new Table(new float[]{15, 18, 18, 12, 15, 12}).useAllAvailableWidth();

            table.addCell(new Cell(1, 5).add(new Paragraph(addingBundle.getName()).setBold()));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", addingBundle.getTotal())).setTextAlignment(TextAlignment.RIGHT)));

            String[] headers = {"Bill No", "Date & Time", "Patient", "Slip Number", "Bank/Institution", "Fee"};
            for (String header : headers) {
                table.addCell(new Cell().add(new Paragraph(header).setBold()));
            }

            SimpleDateFormat dtFormat = new SimpleDateFormat("dd MMM yyyy hh:mm a");
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getCreatedAt() != null
                                ? dtFormat.format(row.getPayment().getBill().getCreatedAt()) : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getReferenceNo() != null
                                ? row.getPayment().getReferenceNo() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        row.getPayment() != null && row.getPayment().getBank() != null
                                ? row.getPayment().getBank().getName() : "")));
                table.addCell(new Cell().add(new Paragraph(
                        String.format("%,.2f", row.getPayment() != null ? row.getPayment().getPaidValue() : 0.0))
                        .setTextAlignment(TextAlignment.RIGHT)));
            }

            document.add(table);
        }
    }

    // New method for DTO-based bundles
    public StreamedContent createPdfForDtoBundle(com.divudi.core.data.dto.DailyReturnBundleDTO rootBundle) throws IOException {
        return createPdfForDtoBundle(rootBundle, PageSize.A3);
    }

    public StreamedContent createPdfForDtoBundle(com.divudi.core.data.dto.DailyReturnBundleDTO rootBundle, PageSize pageSize) throws IOException {
        if (rootBundle == null) {
            return null;
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(outputStream);
        PdfDocument pdf = new PdfDocument(writer);
        Document document;
        if (pageSize != null) {
            document = new Document(pdf, pageSize);
        } else {
            document = new Document(pdf);
        }

        addDtoReportHeader(document, rootBundle);

        if (rootBundle.getBundles() == null || rootBundle.getBundles().isEmpty()) {
            addDtoDataToPdf(document, rootBundle, rootBundle.getBundleType());
        } else {
            for (com.divudi.core.data.dto.DailyReturnBundleDTO childBundle : rootBundle.getBundles()) {
                addDtoDataToPdf(document, childBundle, childBundle.getBundleType());
            }
        }

        addReportFooter(document);

        document.close();

        // Create a ByteArrayInputStream from the byte array
        byte[] bytes = outputStream.toByteArray();
        InputStream inputStream = new ByteArrayInputStream(bytes);

        // Create and return StreamedContent
        StreamedContent pdfSc = DefaultStreamedContent.builder()
                .name("daily_return_dto_" + new Date().getTime() + ".pdf")
                .contentType("application/pdf")
                .stream(() -> inputStream)
                .build();

        return pdfSc;
    }
    
    private void addDtoDataToPdf(Document document, com.divudi.core.data.dto.DailyReturnBundleDTO addingBundle, String type) {
        if (addingBundle == null) {
            return;
        }

        try {
            PdfFont font = PdfFontFactory.createFont(StandardFonts.TIMES_ROMAN);
            PdfFont boldFont = PdfFontFactory.createFont(StandardFonts.TIMES_BOLD);

            // Add bundle title
            Paragraph title = new Paragraph(addingBundle.getName())
                    .setFont(boldFont)
                    .setFontSize(14)
                    .setMarginBottom(5)
                    .setTextAlignment(TextAlignment.LEFT);
            document.add(title);

            // Only add data table if there are rows to display
            if (addingBundle.getRows() != null && !addingBundle.getRows().isEmpty()) {
                // Create table with 7 columns
                Table table = new Table(UnitValue.createPercentArray(new float[]{2, 3, 1.5f, 2, 2, 1.5f, 2}));
                table.setWidth(UnitValue.createPercentValue(100));

                // Add header row
                String[] headers = {"Category", "Item / Service", "Count", "Hospital Fee", "Professional Fee", "Discount", "Net Amount"};
                for (String header : headers) {
                    Cell headerCell = new Cell()
                            .add(new Paragraph(header).setFont(boldFont).setFontSize(10))
                            .setTextAlignment(TextAlignment.CENTER)
                            .setBackgroundColor(new DeviceRgb(240, 240, 240));
                    table.addHeaderCell(headerCell);
                }

                // Add data rows
                for (com.divudi.core.data.dto.DailyReturnRowDTO row : addingBundle.getRows()) {
                    // Category
                    table.addCell(new Cell().add(new Paragraph(row.getCategoryName() != null ? row.getCategoryName() : "").setFont(font).setFontSize(9)));
                    // Item
                    table.addCell(new Cell().add(new Paragraph(row.getItemName() != null ? row.getItemName() : "").setFont(font).setFontSize(9)));
                    // Count
                    table.addCell(new Cell().add(new Paragraph(String.valueOf(row.getItemCount() != null ? row.getItemCount() : 0)).setFont(font).setFontSize(9)).setTextAlignment(TextAlignment.RIGHT));
                    // Hospital Fee
                    table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", row.getItemHospitalFee() != null ? row.getItemHospitalFee() : 0.0)).setFont(font).setFontSize(9)).setTextAlignment(TextAlignment.RIGHT));
                    // Professional Fee
                    table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", row.getItemProfessionalFee() != null ? row.getItemProfessionalFee() : 0.0)).setFont(font).setFontSize(9)).setTextAlignment(TextAlignment.RIGHT));
                    // Discount
                    table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", row.getItemDiscountAmount() != null ? row.getItemDiscountAmount() : 0.0)).setFont(font).setFontSize(9)).setTextAlignment(TextAlignment.RIGHT));
                    // Net Amount
                    table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", row.getItemNetTotal() != null ? row.getItemNetTotal() : 0.0)).setFont(font).setFontSize(9)).setTextAlignment(TextAlignment.RIGHT));
                }

                document.add(table);
            } else {
                // If no data, add a message
                Paragraph noData = new Paragraph("No Data for " + addingBundle.getName())
                        .setFont(font)
                        .setFontSize(10)
                        .setMarginBottom(5)
                        .setTextAlignment(TextAlignment.LEFT);
                document.add(noData);
            }

            // Add bundle total
            addDtoBundleTotal(document, addingBundle);

        } catch (IOException e) {
            // Handle font creation error
            System.err.println("Error creating PDF fonts: " + e.getMessage());
        }
    }
    
    private void addDtoBundleTotal(Document document, com.divudi.core.data.dto.DailyReturnBundleDTO addingBundle) {
        try {
            PdfFont boldFont = PdfFontFactory.createFont(StandardFonts.TIMES_BOLD);
            
            // Line separator before the total
            LineSeparator lineSeparator = new LineSeparator(new SolidLine());
            document.add(lineSeparator);

            // Create a table with 2 columns for the total (left aligned title, right aligned value)
            Table table = new Table(UnitValue.createPercentArray(new float[]{80, 20}));
            table.setWidth(UnitValue.createPercentValue(100));

            // Left-aligned cell (empty or can contain additional info)
            Cell titleCell = new Cell()
                    .add(new Paragraph("Total for " + addingBundle.getName()).setBold().setTextAlignment(TextAlignment.LEFT));
            titleCell.setBorder(Border.NO_BORDER);
            table.addCell(titleCell);

            // Right-aligned cell (Total)
            Cell totalCell = new Cell()
                    .add(new Paragraph("Total  : " + String.format("%,.2f", addingBundle.getTotal() != null ? addingBundle.getTotal() : 0.0)).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT));
            totalCell.setBorder(Border.NO_BORDER);
            table.addCell(totalCell);
            table.setMarginBottom(8);
            table.setMarginTop(8);
            table.setBorder(Border.NO_BORDER);

            // Add the table to the document
            document.add(table);

            // Visual separator after the total
            document.add(lineSeparator);
        } catch (IOException e) {
            // Handle font creation error
            System.err.println("Error creating PDF fonts for total: " + e.getMessage());
        }
    }

    // Export: WHT report
    public StreamedContent createPdfForReportTemplateRows(ReportTemplateRowBundle bundle, PageSize pageSize, boolean withHeaderFooter, Map<String, Object> filters, String fileName) throws IOException {
        if (bundle == null) {
            return null;
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(outputStream);
        PdfDocument pdf = new PdfDocument(writer);
        Document document;
        if (pageSize != null) {
            document = new Document(pdf, pageSize);
        } else {
            document = new Document(pdf);
        }

        if (withHeaderFooter) {
            String institutionName = "";
            if (sessionController != null && sessionController.getLoggedUser() != null
                    && sessionController.getLoggedUser().getInstitution() != null) {
                institutionName = sessionController.getLoggedUser().getInstitution().getName();
            }

            if (!institutionName.isEmpty()) {
                Paragraph instPara = new Paragraph(institutionName)
                        .setBold()
                        .setFontSize(16)
                        .setTextAlignment(TextAlignment.CENTER)
                        .setMarginBottom(2);
                document.add(instPara);
            }

            Paragraph titlePara = new Paragraph(bundle.getName())
                    .setBold()
                    .setFontSize(14)
                    .setTextAlignment(TextAlignment.CENTER)
                    .setMarginBottom(2);
            document.add(titlePara);

            if (filters != null && !filters.isEmpty()) {
                Table infoTable = createInfoTablePdfExport(filters);
                document.add(infoTable);
            }

            SolidLine headerLine = new SolidLine(1.5f);
            LineSeparator headerSeparator = new LineSeparator(headerLine);
            headerSeparator.setStrokeColor(ColorConstants.BLACK);
            document.add(headerSeparator);
            document.add(new Paragraph("").setMarginBottom(5));
        }        

        if (bundle.getBundleType() != null) {
            switch (bundle.getBundleType()) {
                case "whtIndividualReceipts":
                case "opdProfessionalPayments":
                    populateTableForWhtIndividualReceipts(document, bundle);
                    break;
                case "whtMonthlySummary":
                case "whtConsultantSummary":
                    populateTableForWhtSummary(document, bundle);
                    break;
                case "opdProfessionalFeePayments":
                    populateTableForOpdProfessionalFeePayments(document, bundle);
                    break;
                case "channelIncomeScanning":
                    populateTableForChannelIncomeScanningReport(document, bundle);
                    break;
                case "channelIncomeWithAgentBooking":
                    populateTableForIncomeWithAgentBookingReport(document, bundle);
                    break;
                default:
                    JsfUtil.addErrorMessage("Unsupported report type for PDF export: " + bundle.getBundleType());
                    document.close();
                    return null;
            }
        } else {
            JsfUtil.addErrorMessage("Report type is not specified for PDF export.");
            document.close();
            return null;
        }

        if (withHeaderFooter) {
            addReportFooter(document);
        }

        document.close();

        InputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());

        return DefaultStreamedContent.builder()
                .name(((fileName != null && !fileName.isEmpty()) ? fileName : "Report") + ".pdf")
                .contentType("application/pdf")
                .stream(() -> inputStream)
                .build();
    }

    private void populateTableForWhtIndividualReceipts(Document document, ReportTemplateRowBundle bundle) throws IOException {
        if (bundle == null || bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph("No Data Available"));
            return;
        }

        if (webUserController.hasPrivilege("Developers")) {
            Table table = new Table(new float[]{2f, 5.5f, 3f, 2.5f, 4f, 4f, 4f, 4f, 3.5f, 3.5f, 3.5f}).useAllAvailableWidth().setFixedLayout();
            String[] headers = {"Id", "Type", "Date", "Time", "Receipt No", "Cashier", "Speciality", "Staff", "Gross", "WHT", "Value"};

            for (String header : headers) {
                Cell headerCell = new Cell()
                        .add(new Paragraph(header).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)))
                        .setTextAlignment(TextAlignment.CENTER)
                        .setFontSize(8)
                        .setBackgroundColor(new DeviceRgb(192, 192, 192));
                table.addCell(headerCell);
            }

            for (ReportTemplateRow r : bundle.getReportTemplateRows()) {
                Bill bill = r.getBill();

                if (bill == null) {
                    table.addCell(new Cell(1, 11).add(new Paragraph(" - ")).setTextAlignment(TextAlignment.CENTER).setFontSize(8));
                    continue;
                }

                table.addCell(new Cell().add(new Paragraph(bill.getId() != null ? String.valueOf(bill.getId()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getBillTypeAtomic() != null ? bill.getBillTypeAtomic().toString() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getBillDate() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateFormat()).format(bill.getBillDate()) : "").setTextAlignment(TextAlignment.CENTER).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getBillTime() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getShortTimeFormat()).format(bill.getBillTime()) : "").setTextAlignment(TextAlignment.CENTER).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getDeptId() != null ? (bill.isCancelled() ? bill.getDeptId() + " (Cancelled)" : bill.isRefunded() ? bill.getDeptId() + " (Refunded)" : bill.getDeptId()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getCreater() != null && bill.getCreater().getWebUserPerson() != null && bill.getCreater().getWebUserPerson().getName() != null ? bill.getCreater().getName() != null ? bill.getCreater().getWebUserPerson().getName() + " (" + bill.getCreater().getName()+ ")" : bill.getCreater().getWebUserPerson().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getToStaff() != null && bill.getToStaff().getSpeciality() != null && bill.getToStaff().getSpeciality().getName() != null ? bill.getToStaff().getSpeciality().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getToStaff() != null && bill.getToStaff().getPerson() != null && bill.getToStaff().getPerson().getName() != null ? bill.getToStaff().getPerson().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bill.getTotal())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bill.getTax())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bill.getNetTotal())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
            } 
            
            table.addCell(new Cell(1, 8).add(new Paragraph("")).setBackgroundColor(new DeviceRgb(192, 192, 192)));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bundle.getGrossTotal())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bundle.getTax())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bundle.getTotal())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));

            document.add(table);

            return;

        } else {
            Table table = new Table(new float[]{ 3f, 2.5f, 4f, 4f, 4f, 4f, 4f, 4f, 4f}).useAllAvailableWidth().setFixedLayout();
            String[] headers = {"Date", "Time", "Receipt No", "Cashier", "Speciality", "Staff", "Gross", "WHT", "Value"};

            for (String header : headers) {
                Cell headerCell = new Cell()
                        .add(new Paragraph(header).setBold())
                        .setTextAlignment(TextAlignment.CENTER)
                        .setFontSize(8)
                        .setBackgroundColor(new DeviceRgb(240, 240, 240));
                table.addCell(headerCell);
            }

            for (ReportTemplateRow r : bundle.getReportTemplateRows()) {
                Bill bill = r.getBill();

                if (bill == null) {
                    table.addCell(new Cell(1, 9).add(new Paragraph("")).setTextAlignment(TextAlignment.CENTER).setFontSize(8));
                    continue;
                }

                table.addCell(new Cell().add(new Paragraph(bill.getBillDate() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateFormat()).format(bill.getBillDate()) : "").setTextAlignment(TextAlignment.CENTER).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getBillTime() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getShortTimeFormat()).format(bill.getBillTime()) : "").setTextAlignment(TextAlignment.CENTER).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getDeptId() != null ? (bill.isCancelled() ? bill.getDeptId() + " (Cancelled)" : bill.isRefunded() ? bill.getDeptId() + " (Refunded)" : bill.getDeptId()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getCreater() != null && bill.getCreater().getWebUserPerson() != null && bill.getCreater().getWebUserPerson().getName() != null ? bill.getCreater().getName() != null ? bill.getCreater().getWebUserPerson().getName() + " (" + bill.getCreater().getName()+ ")" : bill.getCreater().getWebUserPerson().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getToStaff() != null && bill.getToStaff().getSpeciality() != null && bill.getToStaff().getSpeciality().getName() != null ? bill.getToStaff().getSpeciality().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(bill.getToStaff() != null && bill.getToStaff().getPerson() != null && bill.getToStaff().getPerson().getName() != null ? bill.getToStaff().getPerson().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bill.getTotal())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bill.getTax())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bill.getNetTotal())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
            } 
            
            table.addCell(new Cell(1, 6).add(new Paragraph("")));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bundle.getGrossTotal())).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(8));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bundle.getTax())).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(8));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bundle.getTotal())).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(8));


            document.add(table);

            return;
        }
        
    }

    private void populateTableForWhtSummary(Document document, ReportTemplateRowBundle bundle) throws IOException {
        if (bundle == null || bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph("No Data Available"));
            return;
        }

        Table table;
        String[] headers;

        if (bundle.getBundleType() != null && bundle.getBundleType().equals("whtConsultantSummary")) {
            headers = new String[]{"Consultant Name", "Total Amount", "Holding Tax", "Net Amount"};
            table = new Table(new float[]{6f, 4f, 4f, 4f}).useAllAvailableWidth().setFixedLayout();
        } else {
            headers = new String[]{"Month", "Total Amount", "Holding Tax", "Net Amount"};
            table = new Table(new float[]{4f, 4f, 4f, 4f}).useAllAvailableWidth().setFixedLayout();
        }

        if (table == null || headers == null) {
            document.add(new Paragraph("Invalid table configuration for " + bundle.getName()));
            return;
        }

        for (String header : headers) {
            Cell headerCell = new Cell()
                    .add(new Paragraph(header).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)))
                    .setTextAlignment(TextAlignment.CENTER)
                    .setFontSize(8)
                    .setBackgroundColor(new DeviceRgb(192, 192, 192));
            table.addCell(headerCell);
        }

        for (ReportTemplateRow r : bundle.getReportTemplateRows()) {

            if (bundle.getBundleType() != null && bundle.getBundleType().equals("whtConsultantSummary")) {
                table.addCell(new Cell().add(new Paragraph(r.getStaff() != null && r.getStaff().getPerson() != null && r.getStaff().getPerson().getNameWithTitle() != null ? r.getStaff().getPerson().getNameWithTitle() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            } else if (bundle.getBundleType() != null && bundle.getBundleType().equals("whtMonthlySummary")) {
                table.addCell(new Cell().add(new Paragraph(r.getDate() != null ? new SimpleDateFormat("yyyy MMMM").format(r.getDate()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            } else {
                table.addCell(new Cell().add(new Paragraph("Unknown Type").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            }        
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", r.getGrossTotal() != null ? r.getGrossTotal() : 0.0)).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", r.getTax() != null ? r.getTax() : 0.0)).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", r.getTotal() != null ? r.getTotal() : 0.0)).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
        } 

        table.addCell(new Cell().add(new Paragraph("")).setBackgroundColor(new DeviceRgb(192, 192, 192)));
        table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bundle.getGrossTotal())).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
        table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bundle.getTax())).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
        table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", bundle.getTotal())).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));

        document.add(table);

        return;
        
    }

    // PDF Export: OPD Professional Fee Payments
    private void populateTableForOpdProfessionalFeePayments(Document document, ReportTemplateRowBundle bundle) throws IOException {
        if (bundle == null || bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph("No Data Available"));
            return;
        }

        Table table = new Table(new float[]{2f, 6f, 2f, 4f, 5f, 5f, 4f}).useAllAvailableWidth().setFixedLayout();
        String[] headers = {"Paid Date", "Payment No", "Billed Date", "Bill", "Patient", "Professional", "Fee Value"};

        for (String header : headers) {
            Cell headerCell = new Cell()
                    .add(new Paragraph(header).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)))
                    .setTextAlignment(TextAlignment.CENTER)
                    .setFontSize(8)
                    .setBackgroundColor(new DeviceRgb(192, 192, 192));
            table.addCell(headerCell);
        }

        for (ReportTemplateRow r : bundle.getReportTemplateRows()) {
            if (r.getBillFee() == null) {
                table.addCell(new Cell(1, 7).add(new Paragraph("")).setTextAlignment(TextAlignment.CENTER).setFontSize(8));
                continue;
            }

            Bill bill = r.getBillFee().getBill();
            Bill refBill = r.getBillFee().getBillItem() != null && r.getBillFee().getBillItem().getReferanceBillItem() != null ? r.getBillFee().getBillItem().getReferanceBillItem().getBill() : null;

            table.addCell(new Cell().add(new Paragraph(bill != null && bill.getBillDate() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getShortDateFormat()).format(bill.getBillDate()) : "").setTextAlignment(TextAlignment.CENTER).setFontSize(8)));

            String payNo = "";
            if (bill != null && bill.getDeptId() != null) {
                payNo += bill.getDeptId();
            }
            if (bill != null && bill.getBillTypeAtomic() != null) {
                if (!payNo.isEmpty()) {
                    payNo += " ";
                }
                payNo += bill.getBillTypeAtomic().toString();
            }
            Cell payNoCell = new Cell().add(new Paragraph(payNo).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
            payNoCell.setKeepTogether(true);
            table.addCell(payNoCell);
            table.addCell(new Cell().add(new Paragraph(refBill != null && refBill.getCreatedAt() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getShortDateFormat()).format(refBill.getCreatedAt()) : "").setTextAlignment(TextAlignment.CENTER).setFontSize(8)));
            
            if (refBill != null && refBill.getDeptId() != null) {
                table.addCell(new Cell().add(new Paragraph((r.getBillFee().getBillItem() != null && r.getBillFee().getBillItem().getBill() != null && r.getBillFee().getBillItem().getBill().isCancelled()) ? (refBill.getDeptId() + " (Cancelled)") : refBill.getDeptId())).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
            } else {
                table.addCell(new Cell().add(new Paragraph("")).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
            }

            if (r.getBillFee().getReferenceBillFee() != null && r.getBillFee().getReferenceBillFee().getBill() != null && r.getBillFee().getReferenceBillFee().getBill().getPatient() != null) {
                Patient refPatient = r.getBillFee().getReferenceBillFee().getBill().getPatient();
                table.addCell(new Cell().add(new Paragraph(refPatient.getPerson() != null && refPatient.getPerson().getNameWithTitle() != null ? refPatient.getPerson().getNameWithTitle() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            } else {
                table.addCell(new Cell().add(new Paragraph(r.getBillFee().getPatient() != null && r.getBillFee().getPatient().getPerson() != null && r.getBillFee().getPatient().getPerson().getNameWithTitle() != null ? r.getBillFee().getPatient().getPerson().getNameWithTitle() : "")).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
            }

            table.addCell(new Cell().add(new Paragraph(bill != null && bill.getStaff() != null && bill.getStaff().getPerson() != null && bill.getStaff().getPerson().getName() != null ? bill.getStaff().getPerson().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", r.getBillFee().getFeeValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
        }
         table.addCell(new Cell(1, 6).add(new Paragraph("")).setBackgroundColor(new DeviceRgb(192, 192, 192)));
         table.addCell(new Cell().add(new Paragraph(bundle.getTotal() != null ? String.format("%,.2f", bundle.getTotal()) : "0.0").setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));

        document.add(table);
        return;
    }

    // PDF Export: Shift End Summary (shift_starts_and_ends)
    public StreamedContent createPdfForShiftEndSummary(List<Bill> bills, PageSize pageSize, boolean withHeaderFooter, Map<String, Object> filters, String fileName) throws IOException {
        if (bills == null || bills.isEmpty()) {
            return null;
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(outputStream);
        PdfDocument pdf = new PdfDocument(writer);
        Document document;
        if (pageSize != null) {
            document = new Document(pdf, pageSize);
        } else {
            document = new Document(pdf);
        }

        if (withHeaderFooter) {
            String institutionName = "";
            if (sessionController != null && sessionController.getLoggedUser() != null
                    && sessionController.getLoggedUser().getInstitution() != null) {
                institutionName = sessionController.getLoggedUser().getInstitution().getName();
            }

            if (!institutionName.isEmpty()) {
                Paragraph instPara = new Paragraph(institutionName)
                        .setBold()
                        .setFontSize(16)
                        .setTextAlignment(TextAlignment.CENTER)
                        .setMarginBottom(2);
                document.add(instPara);
            }

            Paragraph titlePara = new Paragraph("Shift End Summary Report")
                    .setBold()
                    .setFontSize(14)
                    .setTextAlignment(TextAlignment.CENTER)
                    .setMarginBottom(2);
            document.add(titlePara);

            if (filters != null && !filters.isEmpty()) {
                Table infoTable = createInfoTablePdfExport(filters);
                document.add(infoTable);
            }

            SolidLine headerLine = new SolidLine(1.5f);
            LineSeparator headerSeparator = new LineSeparator(headerLine);
            headerSeparator.setStrokeColor(ColorConstants.BLACK);
            document.add(headerSeparator);
            document.add(new Paragraph("").setMarginBottom(5));
        }

        populateTableForShiftEndSummary(document, bills);

        if (withHeaderFooter) {
            addReportFooter(document);
        }

        document.close();

        InputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());

        return DefaultStreamedContent.builder()
                .name((fileName != null && !fileName.isEmpty() ?fileName : "Shift End Summary") + ".pdf")
                .contentType("application/pdf") 
                .stream(() -> inputStream)
                .build();
    }

    public void populateTableForShiftEndSummary(Document document, List<Bill> bills) throws IOException {
        if (bills == null || bills.isEmpty()) {
            document.add(new Paragraph("No Data Available"));
            return;
        }
        if (document == null) {
            return;
        }

        Table table = new Table(new float[]{2.5f, 5f, 5f, 5f, 2f, 4.5f, 5f, 5f, 2f}).useAllAvailableWidth().setFixedLayout();
        String[] headers = {"ID", "Institution", "Site", "Department", "Date", "Staff", "Starting Bill", "Ending Bill", "Short or Excess"};

        for (String header : headers) {
            Cell headerCell = new Cell()
                    .add(new Paragraph(header).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)))
                    .setTextAlignment(TextAlignment.CENTER)
                    .setFontSize(8)
                    .setBackgroundColor(new DeviceRgb(192, 192, 192));
            table.addCell(headerCell);
        }

        for (Bill bill : bills) {
            table.addCell(new Cell().add(new Paragraph(bill.getId() != null ? String.valueOf(bill.getId()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            table.addCell(new Cell().add(new Paragraph(bill.getInstitution() != null && bill.getInstitution().getName() != null ? bill.getInstitution().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            table.addCell(new Cell().add(new Paragraph((bill.getDepartment() != null && bill.getDepartment().getSite() != null && bill.getDepartment().getSite().getName() != null) ? bill.getDepartment().getSite().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            table.addCell(new Cell().add(new Paragraph(bill.getDepartment() != null && bill.getDepartment().getName() != null ? bill.getDepartment().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            table.addCell(new Cell().add(new Paragraph(bill.getCreatedAt() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getShortDateTimeFormat()).format(bill.getCreatedAt()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            table.addCell(new Cell().add(new Paragraph(bill.getStaff() != null && bill.getStaff().getPerson() != null && bill.getStaff().getPerson().getName() != null ? bill.getStaff().getPerson().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            table.addCell(new Cell().add(new Paragraph(bill.getReferenceBill() != null && bill.getReferenceBill().getBillTypeAtomic() != null ? bill.getReferenceBill().getBillTypeAtomic().toString() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            table.addCell(new Cell().add(new Paragraph(bill.getReferenceBill() != null && bill.getReferenceBill().getInsId() != null ? bill.getReferenceBill().getInsId() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
            table.addCell(new Cell().add(new Paragraph("").setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
        }

        document.add(table);
    }

    // Info Taable using filters
    public Table createInfoTablePdfExport(Map<String, Object> filters)
            throws IOException {

        if (filters == null || filters.isEmpty()) {
            return null; // or return an empty table if you prefer
        }
        float[] colWidths = {1.5f, 2f, 0.1f, 1.5f, 2f, 0.1f, 1.5f, 2f, 0.1f, 1.5f, 2f};
        Table infoTable = new Table(colWidths).useAllAvailableWidth().setFixedLayout();
        infoTable.setMarginBottom(10);

        int pairsInRow = 0;  

        for (Map.Entry<String, Object> entry : filters.entrySet()) {

            // LABEL
            Cell labelCell = new Cell().add(new Paragraph(entry.getKey()).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)).setFontSize(8).setTextAlignment(TextAlignment.LEFT));
            infoTable.addCell(labelCell);

            // VALUE
            String valueText = "";
            Object value = entry.getValue();

            if (value != null) {
                valueText = value.toString();
            }

            Cell valueCell = new Cell().add(new Paragraph(valueText).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
            infoTable.addCell(valueCell);

            pairsInRow++;

            // Add spacer only if NOT the 4th pair
            if (pairsInRow < 4) {
                Cell spacer = new Cell().add(new Paragraph(" "));
                infoTable.addCell(spacer);
            }

            // Reset after 4 pairs
            if (pairsInRow == 4) {
                pairsInRow = 0;
            }
        }

        // Fill remaining cells in last row 
        if (pairsInRow > 0) {
            int remainingPairs = 4 - pairsInRow;

            for (int i = 0; i < remainingPairs; i++) {
                Cell emptyLabel = new Cell().add(new Paragraph(" "));
                infoTable.addCell(emptyLabel);

                Cell emptyValue = new Cell().add(new Paragraph(" "));
                infoTable.addCell(emptyValue);

                if (i < remainingPairs - 1) {
                    Cell spacer = new Cell().add(new Paragraph(" "));
                    infoTable.addCell(spacer);
                }
            }
        }

        return infoTable;

    }

    // Channel Income Reports PaymentMethod Column Headers
    private static void addPaymentMethodHeadersChannelIncomeReports(List<String> headers, List<Float> colWidths, ChannelReportController.PaymentMethodFlags f) {
        if (headers == null || colWidths == null || f == null) {
            return;
        }

        if (f.hasCash)             { headers.add("Cash");              colWidths.add(4f); }
        if (f.hasCard)             { headers.add("Card");              colWidths.add(4f); }
        if (f.hasCredit)           { headers.add("Credit");            colWidths.add(4f); }
        if (f.hasStaffWelfare)     { headers.add("Staff Welfare");     colWidths.add(4f); }
        if (f.hasVoucher)          { headers.add("Voucher");           colWidths.add(4f); }
        if (f.hasIou)              { headers.add("IOU");               colWidths.add(4f); }
        if (f.hasAgent)            { headers.add("Agent");             colWidths.add(4f); }
        if (f.hasCheque)           { headers.add("Cheque");            colWidths.add(4f); }
        if (f.hasSlip)             { headers.add("Slip");              colWidths.add(4f); }
        if (f.hasEWallet)          { headers.add("eWallet");           colWidths.add(4f); }
        if (f.hasPatientDeposit)   { headers.add("Patient Deposit");   colWidths.add(4f); }
        if (f.hasPatientPoints)    { headers.add("Patient Points");    colWidths.add(4f); }
        if (f.hasOnlineSettlement) { headers.add("Online Settlement"); colWidths.add(4f); }
    }

    // Channel Income Reports PaymentMethod Data
    private static void addPaymentMethodDataChannelIncomeReports(Table table, ReportTemplateRow row, ChannelReportController.PaymentMethodFlags f, int fontSize) {
        if (table == null || row == null) {
            return;
        }
        String format = "%,.2f";

        if (f.hasCash)             { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getCashValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasCard)             { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getCardValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasCredit)           { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getCreditValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasStaffWelfare)     { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getStaffWelfareValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasVoucher)          { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getVoucherValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasIou)              { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getIouValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasAgent)            { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getAgentValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasCheque)           { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getChequeValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasSlip)             { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getSlipValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasEWallet)          { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getEwalletValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasPatientDeposit)   { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getPatientDepositValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasPatientPoints)    { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getPatientPointsValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
        if (f.hasOnlineSettlement) { table.addCell(new Cell().add(new Paragraph(String.format(format, row.getOnlineSettlementValue())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setKeepTogether(true)); }
    }

    // Channel Income Reports PaymentMethod Footer(totals)
    private static void addPaymentMethodFooterDataChannelIncomeReports(Table table, ReportTemplateRowBundle bundle, ChannelReportController.PaymentMethodFlags f, int fontSize) throws IOException {
        if (table == null || bundle == null) {
            return;
        }
        String format = "%,.2f";
        PdfFont boldFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
        DeviceRgb headerBg = new DeviceRgb(192, 192, 192);

        if (f.hasCash)             { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getCashValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasCard)             { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getCardValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasCredit)           { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getCreditValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasStaffWelfare)     { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getStaffWelfareValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasVoucher)          { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getVoucherValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasIou)              { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getIouValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasAgent)            { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getAgentValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasCheque)           { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getChequeValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasSlip)             { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getSlipValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasEWallet)          { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getEwalletValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasPatientDeposit)   { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getPatientDepositValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasPatientPoints)    { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getPatientPointsValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }
        if (f.hasOnlineSettlement) { table.addCell(new Cell().add(new Paragraph(String.format(format, bundle.getOnlineSettlementValue())).setFont(boldFont).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)).setBackgroundColor(headerBg).setKeepTogether(true)); }

    }

    // PDF Export: Income With Agent Booking Report
    private void populateTableForIncomeWithAgentBookingReport(Document document, ReportTemplateRowBundle bundle) throws IOException {
        if (bundle == null || bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph("No Data Available"));
            return;
        }

        Table table;
        int fontSize = 8;

        // PaymentsMethod Column boolean values
        ChannelReportController.PaymentMethodFlags pmFlags = new ChannelReportController.PaymentMethodFlags();
        pmFlags.setFlagsReportTemplateRowBundle(bundle);

        List<String> headers = new ArrayList<>(Arrays.asList("Serial No", "Bill Id", "Created At", "Bill No", "Patient", "Agent", "Ref No", "Cashier", "Hospital Fee", "Doctor Fee", "Gross Total"));

        List<Float> colWidths = new ArrayList<>(Arrays.asList(2f, 3f, 3f, 5f, 5f, 4f, 4f, 4f, 4f, 4f, 4f));

        // Payment Method columns
        addPaymentMethodHeadersChannelIncomeReports(headers, colWidths, pmFlags);

        DecimalFormat formatter = new DecimalFormat("#,##0.00");

        // Convert List<Float> to float[]
        float[] widthsArray = new float[colWidths.size()];
        for (int i = 0; i < colWidths.size(); i++) {
            widthsArray[i] = colWidths.get(i);
        }

        // Create table using dynamic widths
        table = new Table(widthsArray).useAllAvailableWidth().setFixedLayout();

        if (table == null || headers == null) {
            document.add(new Paragraph("Invalid table configuration"));
            return;
        }

        if (colWidths.size() > 15) {
            fontSize = 6;
        }

        for (String header : headers) {
            Cell headerCell = new Cell()
                    .add(new Paragraph(header).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)))
                    .setTextAlignment(TextAlignment.CENTER)
                    .setFontSize(fontSize)
                    .setBackgroundColor(new DeviceRgb(192, 192, 192));
            table.addCell(headerCell);
        }

        int serialNo = 1;

        for (ReportTemplateRow r : bundle.getReportTemplateRows()) {

            Bill b = r.getBill();

            table.addCell(new Cell().add(new Paragraph(String.valueOf(serialNo++)).setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize))); 
            if (b != null) { 
                table.addCell(new Cell().add(new Paragraph(String.valueOf(b.getId() != null ? b.getId() : "")).setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));
                table.addCell(new Cell().add(new Paragraph(b.getCreatedAt() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getShortDateTimeFormat()).format(b.getCreatedAt()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));

                String billDept = b.getDeptId() != null ? b.getDeptId() : "";
                if (b.isCancelled()) {
                    billDept += "\nCancelled" + (b.getCancelledBill() != null && b.getCancelledBill().getDeptId() != null ? (" - " + b.getCancelledBill().getDeptId()) : "" );
                }
                if (b.isRefunded()) {
                    billDept += "\nRefunded" + (b.getRefundedBill() != null && b.getRefundedBill().getDeptId() != null ? (" - " + b.getRefundedBill().getDeptId()) : "" );
                }
                if (b instanceof RefundBill) {
                    billDept += "\nRefund Bill";
                }
                if (b.getBillTypeAtomic() != null && b.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT) {
                    billDept += "\nCancel Bill";
                }
                table.addCell(new Cell().add(new Paragraph(billDept).setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));

                table.addCell(new Cell().add(new Paragraph((b.getPatient() != null && b.getPatient().getPerson() != null ) ? b.getPatient().getPerson().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));
                table.addCell(new Cell().add(new Paragraph((b.getCreditCompany() != null) ? b.getCreditCompany().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));

                String refNo = "";
                if (b instanceof BilledBill) {
                    refNo = b.getAgentRefNo() != null ? b.getAgentRefNo() : "";
                } else if ((b instanceof CancelledBill) || (b instanceof RefundBill)) {
                    refNo = (b.getBilledBill() != null && b.getBilledBill().getAgentRefNo() != null) ? b.getBilledBill().getAgentRefNo() : "";
                }
                table.addCell(new Cell().add(new Paragraph(refNo).setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));

                table.addCell(new Cell().add(new Paragraph(b.getCreater() != null && b.getCreater().getName() != null ? b.getCreater().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", b.getHospitalFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", b.getStaffFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", b.getTotal())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)));
            } else {
                for (int i = 0; i < 10; i++) {
                    table.addCell(new Cell().add(new Paragraph("").setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));
                }
            }

            // Columns for Payment Methods
            addPaymentMethodDataChannelIncomeReports(table, r, pmFlags, fontSize);
        } 

        table.addCell(new Cell(1, 8).add(new Paragraph("")).setBackgroundColor(new DeviceRgb(192, 192, 192)));
        table.addCell(new Cell().add(new Paragraph(bundle.getLong2() != null ? formatter.format(bundle.getLong2()) : "").setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize).setBackgroundColor(new DeviceRgb(192, 192, 192)));
        table.addCell(new Cell().add(new Paragraph(bundle.getLong3() != null ? formatter.format(bundle.getLong3()) : "").setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize).setBackgroundColor(new DeviceRgb(192, 192, 192)));
        table.addCell(new Cell().add(new Paragraph(bundle.getLong1() != null ? formatter.format(bundle.getLong1()) : "").setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize).setBackgroundColor(new DeviceRgb(192, 192, 192)));

        // footers for PaymentMethod columns
        addPaymentMethodFooterDataChannelIncomeReports(table, bundle, pmFlags, fontSize);
    
        document.add(table);

        return;
        
    }

    // PDF Export: Channel Income Scanning Report
    private void populateTableForChannelIncomeScanningReport(Document document, ReportTemplateRowBundle bundle) throws IOException {
        if (bundle == null || bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
            document.add(new Paragraph("No Data Available"));
            return;
        }

        Table table;
        int fontSize = 8;

        // PaymentsMethod Column boolean values
        ChannelReportController.PaymentMethodFlags pmFlags = new ChannelReportController.PaymentMethodFlags();
        pmFlags.setFlagsReportTemplateRowBundle(bundle);

        List<String> headers = new ArrayList<>(Arrays.asList("Serial No", "Bill Id", "Created At", "Bill No", "Patient", "Doctor", "Session", "Item", "Cashier", "Hospital Fee", "Doctor Fee", "Gross Total"));

        List<Float> colWidths = new ArrayList<>(Arrays.asList(2f, 3f, 3f, 5f, 5f, 5f, 4f, 5f, 4f, 4f, 4f, 4f));

        // Payment Method columns
        addPaymentMethodHeadersChannelIncomeReports(headers, colWidths, pmFlags);

        DecimalFormat formatter = new DecimalFormat("#,##0.00");

        // Convert List<Float> to float[]
        float[] widthsArray = new float[colWidths.size()];
        for (int i = 0; i < colWidths.size(); i++) {
            widthsArray[i] = colWidths.get(i);
        }

        // Create table using dynamic widths
        table = new Table(widthsArray).useAllAvailableWidth().setFixedLayout();

        if (table == null || headers == null) {
            document.add(new Paragraph("Invalid table configuration"));
            return;
        }

        if (colWidths.size() > 15) {
            fontSize = 6;
        }

        for (String header : headers) {
            Cell headerCell = new Cell()
                    .add(new Paragraph(header).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)))
                    .setTextAlignment(TextAlignment.CENTER)
                    .setFontSize(fontSize)
                    .setBackgroundColor(new DeviceRgb(192, 192, 192));
            table.addCell(headerCell);
        }

        int serialNo = 1;

        for (ReportTemplateRow r : bundle.getReportTemplateRows()) {

            Bill b = r.getBill();

            table.addCell(new Cell().add(new Paragraph(String.valueOf(serialNo++)).setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize))); 
            if (b != null) { 
                table.addCell(new Cell().add(new Paragraph(String.valueOf(b.getId() != null ? b.getId() : "")).setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));
                table.addCell(new Cell().add(new Paragraph(b.getCreatedAt() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getShortDateTimeFormat()).format(b.getCreatedAt()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));

                String billDept = b.getDeptId() != null ? b.getDeptId() : "";
                if (b.isCancelled()) {
                    billDept += "\nCancelled" + (b.getCancelledBill() != null && b.getCancelledBill().getDeptId() != null ? (" - " + b.getCancelledBill().getDeptId()) : "" );
                }
                if (b.isRefunded()) {
                    billDept += "\nRefunded" + (b.getRefundedBill() != null && b.getRefundedBill().getDeptId() != null ? (" - " + b.getRefundedBill().getDeptId()) : "" );
                }
                if (b instanceof RefundBill) {
                    billDept += "\nRefund Bill";
                }
                if (b.getBillTypeAtomic() != null && b.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT) {
                    billDept += "\nCancel Bill";
                }
                table.addCell(new Cell().add(new Paragraph(billDept).setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));

                table.addCell(new Cell().add(new Paragraph((b.getPatient() != null && b.getPatient().getPerson() != null ) ? b.getPatient().getPerson().getNameWithTitle() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));
                table.addCell(new Cell().add(new Paragraph((b.getSingleBillItem() != null && b.getSingleBillItem().getItem() != null && b.getSingleBillItem().getItem().getStaff() != null && b.getSingleBillItem().getItem().getStaff().getPerson() != null) ? b.getSingleBillItem().getItem().getStaff().getPerson().getNameWithTitle() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));

                SessionInstance si = b.getSingleBillSession() != null ? b.getSingleBillSession().getSessionInstance() : null;
                String sessionName = "";
                if (si != null) {
                    sessionName += si.getName();
                    if (si.getSessionDate() != null) {
                        sessionName += " " + new SimpleDateFormat(sessionController.getApplicationPreference().getShortDateFormat()).format(si.getSessionDate());
                    }
                    if (si.getSessionTime() != null) {
                        sessionName += " " + new SimpleDateFormat(sessionController.getApplicationPreference().getShortTimeFormat()).format(si.getSessionTime());
                    }
                }
                table.addCell(new Cell().add(new Paragraph(sessionName).setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));

                String itemNames = "";
                if (b.getBillItems() != null && !b.getBillItems().isEmpty()) {
                    for (BillItem bi : b.getBillItems()) {
                        if (bi.getItem() != null && !(bi.getItem() instanceof ServiceSession)) {
                            itemNames += bi.getItem().getName() + "/ ";
                        }
                    }
                }
                table.addCell(new Cell().add(new Paragraph(itemNames).setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));

                table.addCell(new Cell().add(new Paragraph(b.getCreater() != null && b.getCreater().getName() != null ? b.getCreater().getName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", b.getHospitalFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", b.getStaffFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)));
                table.addCell(new Cell().add(new Paragraph(String.format("%,.2f", b.getTotal())).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize)));
            } else {
                for (int i = 0; i < 11; i++) {
                    table.addCell(new Cell().add(new Paragraph("").setTextAlignment(TextAlignment.LEFT).setFontSize(fontSize)));
                }
            }

            // Columns for Payment Methods
            addPaymentMethodDataChannelIncomeReports(table, r, pmFlags, fontSize);
        } 

        table.addCell(new Cell(1, 9).add(new Paragraph("")).setBackgroundColor(new DeviceRgb(192, 192, 192)));
        table.addCell(new Cell().add(new Paragraph(bundle.getLong2() != null ? formatter.format(bundle.getLong2()) : "").setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize).setBackgroundColor(new DeviceRgb(192, 192, 192)));
        table.addCell(new Cell().add(new Paragraph(bundle.getLong3() != null ? formatter.format(bundle.getLong3()) : "").setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize).setBackgroundColor(new DeviceRgb(192, 192, 192)));
        table.addCell(new Cell().add(new Paragraph(bundle.getLong1() != null ? formatter.format(bundle.getLong1()) : "").setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD))).setTextAlignment(TextAlignment.RIGHT).setFontSize(fontSize).setBackgroundColor(new DeviceRgb(192, 192, 192)));

        // footers for PaymentMethod columns
        addPaymentMethodFooterDataChannelIncomeReports(table, bundle, pmFlags, fontSize);
    
        document.add(table);

        return;
        
    }

    // Export: Channel Income Daily Summary report
    public StreamedContent createPdfForChannelIncomeDailySummaryReport(ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto, PageSize pageSize, boolean withHeaderFooter, Map<String, Object> filters, String fileName) throws IOException {
        if (wrapperDto == null) {
            return null;
        }

        String reportStatus = (filters != null && filters.get("Report Status") != null) ? Objects.toString(filters.get("Report Status"), null) : "";

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(outputStream);
        PdfDocument pdf = new PdfDocument(writer);
        Document document;
        if (pageSize != null) {
            document = new Document(pdf, pageSize);
        } else {
            document = new Document(pdf);
        }

        if (withHeaderFooter) {
            String institutionName = "";
            if (sessionController != null && sessionController.getLoggedUser() != null
                    && sessionController.getLoggedUser().getInstitution() != null) {
                institutionName = sessionController.getLoggedUser().getInstitution().getName();
            }

            if (!institutionName.isEmpty()) {
                Paragraph instPara = new Paragraph(institutionName)
                        .setBold()
                        .setFontSize(16)
                        .setTextAlignment(TextAlignment.CENTER)
                        .setMarginBottom(2);
                document.add(instPara);
            }

            Paragraph titlePara = new Paragraph("Channel Income Daily Summary Report")
                    .setBold()
                    .setFontSize(14)
                    .setTextAlignment(TextAlignment.CENTER)
                    .setMarginBottom(2);
            document.add(titlePara);

            if (filters != null && !filters.isEmpty()) {
                Table infoTable = createInfoTablePdfExport(filters);
                document.add(infoTable);
            }

            SolidLine headerLine = new SolidLine(1.5f);
            LineSeparator headerSeparator = new LineSeparator(headerLine);
            headerSeparator.setStrokeColor(ColorConstants.BLACK);
            document.add(headerSeparator);
            document.add(new Paragraph("").setMarginBottom(5));
        }        

        // DateTime Formats
        SimpleDateFormat longDate = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateFormat());
        SimpleDateFormat longDateTime = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());

        // Detailed Table
        if (wrapperDto.getIncomeDtos() != null && !wrapperDto.getIncomeDtos().isEmpty()) {
            Paragraph tableTitle = new Paragraph("Detailed Report by Bill")
                    .setBold()
                    .setFontSize(12)
                    .setTextAlignment(TextAlignment.LEFT)
                    .setMarginBottom(2);
            document.add(tableTitle);

            Table detailTable = new Table(new float[]{2f, 4f, 3f, 3f, 4f, 5f, 3f, 4f, 4f, 4f}).useAllAvailableWidth().setFixedLayout();
            String[] headers = {"Serial No", "Bill Id", "Appointment Date", "Created Date", "Billed By", "Patient Name", "Payment Method", "Hospital Fee", "Doctor Fee", "Total Fee"};

            for (String header : headers) {
                Cell headerCell = new Cell()
                        .add(new Paragraph(header).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)))
                        .setTextAlignment(TextAlignment.CENTER)
                        .setFontSize(8)
                        .setBackgroundColor(new DeviceRgb(192, 192, 192));
                detailTable.addCell(headerCell);
            }

            int serial = 1;

            for (ChannelReportController.ChannelIncomeDetailDto dto : wrapperDto.getIncomeDtos()) {
                detailTable.addCell(new Cell().add(new Paragraph(String.valueOf(serial++)).setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(String.valueOf(dto.getBillId())).setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(dto.getAppoinmentDate() != null ? longDate.format(dto.getAppoinmentDate()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));

                Cell billedDate = new Cell().add(new Paragraph(dto.getBilledDate() != null ? longDateTime.format(dto.getBilledDate()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8));
                billedDate.setKeepTogether(true);
                detailTable.addCell(billedDate);
                
                detailTable.addCell(new Cell().add(new Paragraph(dto.getBilledBy() != null ? dto.getBilledBy() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(dto.getPatientName() != null ? dto.getPatientName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(dto.getPaymentMethod() != null ? dto.getPaymentMethod().toString() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", dto.getHosFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", dto.getDoctorFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", dto.getTotalAppoinmentFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
            }

            detailTable.addCell(new Cell(1, 7).add(new Paragraph("")).setBackgroundColor(new DeviceRgb(192, 192, 192)));
            detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllHosFeeTotal())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
            detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllDoctorFeeTotal())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
            detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllTotalAmount())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));

            document.add(detailTable);
        } else {
            document.add(new Paragraph("No Data for Detailed Table"));
        }

        if (reportStatus != null && !reportStatus.trim().isEmpty() && reportStatus.equals("Summary View")) {
            if (wrapperDto.getSummeryDtos() != null && !wrapperDto.getSummeryDtos().isEmpty()) {
                document.add(new AreaBreak(AreaBreakType.NEXT_PAGE));
                Paragraph tableTitle = new Paragraph("Summary Report by Appointment Date")
                        .setBold()
                        .setFontSize(12)
                        .setTextAlignment(TextAlignment.LEFT)
                        .setMarginBottom(2);
                document.add(tableTitle);

                List<ChannelReportController.PaymentMethodCollectionDto> collections = wrapperDto.getCollections();
                List<String> headers = new ArrayList<>(Arrays.asList("Serial No", "Appointment Date", "Total Appointments", "Total Amount", "Total Doc Fee", "Total Hospital Fee"));
                for (ChannelReportController.PaymentMethodCollectionDto c : collections) {
                    headers.add(c.getLabel());
                }
                float[] widths = new float[headers.size()];
                Arrays.fill(widths, 4f);
                widths[0] = 2f;
                widths[1] = 3f;
                Table dateSummaryTable = new Table(widths).useAllAvailableWidth().setFixedLayout();

                for (String header : headers) {
                    Cell headerCell = new Cell()
                            .add(new Paragraph(header).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)))
                            .setTextAlignment(TextAlignment.CENTER)
                            .setFontSize(8)
                            .setBackgroundColor(new DeviceRgb(192, 192, 192));
                    dateSummaryTable.addCell(headerCell);
                }

                int serial = 1;

                for (ChannelReportController.ChannelIncomeSummeryDto dto : wrapperDto.getSummeryDtos()) {
                    dateSummaryTable.addCell(new Cell().add(new Paragraph(String.valueOf(serial++)).setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                    dateSummaryTable.addCell(new Cell().add(new Paragraph(dto.getAppoimentDate() != null ? longDate.format(dto.getAppoimentDate()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                    dateSummaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.0f", dto.getTotalActiveAppoinments())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                    dateSummaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", dto.getTotalAmount())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                    dateSummaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", dto.getTotalDocFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                    dateSummaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", dto.getTotalHosFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                    for (ChannelReportController.PaymentMethodCollectionDto c : collections) {
                        dateSummaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", dto.getMethodTotal(c.getPaymentMethod()))).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                    }
                }

                dateSummaryTable.addCell(new Cell(1, 3).add(new Paragraph("")).setBackgroundColor(new DeviceRgb(192, 192, 192)));
                dateSummaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllTotalAmount())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
                dateSummaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllDoctorFeeTotal())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
                dateSummaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllHosFeeTotal())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
                for (ChannelReportController.PaymentMethodCollectionDto c : collections) {
                    dateSummaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", c.getAmount())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
                }

                document.add(dateSummaryTable);

                document.add(new AreaBreak(AreaBreakType.NEXT_PAGE));
                document.add(new Paragraph("").setMarginTop(15));

                Paragraph sumTableTitle = new Paragraph("Channeling Income Summary Report")
                        .setBold()
                        .setFontSize(12)
                        .setTextAlignment(TextAlignment.LEFT)
                        .setMarginBottom(2);
                document.add(sumTableTitle);

                Table summaryTable = new Table(new float[]{7f, 4f}).useAllAvailableWidth().setFixedLayout();

                for (ChannelReportController.PaymentMethodCollectionDto c : collections) {
                    summaryTable.addCell(new Cell().add(new Paragraph("Total " + c.getLabel() + " Collection").setBold()).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
                    summaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", c.getAmount())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8));
                }
                summaryTable.addCell(new Cell().add(new Paragraph("Grand Total Collection").setBold()).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
                summaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getGrandCollectionTotal())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8));
                summaryTable.addCell(new Cell().add(new Paragraph("Total Valid Appointments").setBold()).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
                summaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getTotalValidAppoinments())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8));
                summaryTable.addCell(new Cell().add(new Paragraph("Cancel and Refund Collection").setBold()).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
                summaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", (wrapperDto.getAllCancelTotal() + wrapperDto.getAllRefundTotal()))).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8));
                summaryTable.addCell(new Cell().add(new Paragraph("Total Cancel Appointments"  ).setBold()).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
                summaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllCancelAppoinments())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8));
                summaryTable.addCell(new Cell().add(new Paragraph("Total Refund Appointments").setBold()).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
                summaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllRefundAppoinments())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8));
                summaryTable.addCell(new Cell().add(new Paragraph("Total Cancel And Refund Appointments").setBold()).setTextAlignment(TextAlignment.LEFT).setFontSize(8));
                summaryTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", (wrapperDto.getAllCancelAppoinments() + wrapperDto.getAllRefundAppoinments()))).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8));
                
                document.add(summaryTable);

            } 
        }

        if (withHeaderFooter) {
            addReportFooter(document);
        }

        document.close();

        InputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());

        return DefaultStreamedContent.builder()
                .name(((fileName != null && !fileName.isEmpty()) ? fileName : "Report") + ".pdf")
                .contentType("application/pdf")
                .stream(() -> inputStream)
                .build();
    }

    // Export: Channel Card Income report
    public StreamedContent createPdfForChannelCardIncomeReport(ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto, PageSize pageSize, boolean withHeaderFooter, Map<String, Object> filters, String fileName) throws IOException {
        if (wrapperDto == null) {
            return null;
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(outputStream);
        PdfDocument pdf = new PdfDocument(writer);
        Document document;
        if (pageSize != null) {
            document = new Document(pdf, pageSize);
        } else {
            document = new Document(pdf);
        }

        if (withHeaderFooter) {
            String institutionName = "";
            if (sessionController != null && sessionController.getLoggedUser() != null
                    && sessionController.getLoggedUser().getInstitution() != null) {
                institutionName = sessionController.getLoggedUser().getInstitution().getName();
            }

            if (!institutionName.isEmpty()) {
                Paragraph instPara = new Paragraph(institutionName)
                        .setBold()
                        .setFontSize(16)
                        .setTextAlignment(TextAlignment.CENTER)
                        .setMarginBottom(2);
                document.add(instPara);
            }

            Paragraph titlePara = new Paragraph("Channel Card Income Report")
                    .setBold()
                    .setFontSize(14)
                    .setTextAlignment(TextAlignment.CENTER)
                    .setMarginBottom(2);
            document.add(titlePara);

            if (filters != null && !filters.isEmpty()) {
                Table infoTable = createInfoTablePdfExport(filters);
                document.add(infoTable);
            }

            SolidLine headerLine = new SolidLine(1.5f);
            LineSeparator headerSeparator = new LineSeparator(headerLine);
            headerSeparator.setStrokeColor(ColorConstants.BLACK);
            document.add(headerSeparator);
            document.add(new Paragraph("").setMarginBottom(5));
        }        

        // DateTime Formats
        SimpleDateFormat shortDateTime = new SimpleDateFormat(sessionController.getApplicationPreference().getShortDateTimeFormat());

        // Detailed Table
        if (wrapperDto.getIncomeDtos() != null && !wrapperDto.getIncomeDtos().isEmpty()) {
            Paragraph tableTitle = new Paragraph("Detailed Report by Bill")
                    .setBold()
                    .setFontSize(12)
                    .setTextAlignment(TextAlignment.LEFT)
                    .setMarginBottom(2);
            document.add(tableTitle);

            Table detailTable = new Table(new float[]{2f, 3f, 3f, 4f, 3.5f, 4f, 3f, 4f, 4f, 4f, 4f, 2.5f, 4f}).useAllAvailableWidth().setFixedLayout();
            String[] headers = {"Serial No", "Bill Id", "Created At", "Bill No", "Bill Type", "Patient", "Cashier", "Hospital Fee", "Doctor Fee", "Bill Gross Total", "Card Total", "Card Last 4 Numbers", "Bank"};

            for (String header : headers) {
                Cell headerCell = new Cell()
                        .add(new Paragraph(header).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)))
                        .setTextAlignment(TextAlignment.CENTER)
                        .setFontSize(8)
                        .setBackgroundColor(new DeviceRgb(192, 192, 192));
                detailTable.addCell(headerCell);
            }

            int serial = 1;

            for (ChannelReportController.ChannelIncomeDetailDto dto : wrapperDto.getIncomeDtos()) {
                detailTable.addCell(new Cell().add(new Paragraph(String.valueOf(serial++)).setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(String.valueOf(dto.getBillId())).setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(dto.getBilledDate() != null ? shortDateTime.format(dto.getBilledDate()) : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));

                String billDept = dto.getBillDeptId() != null ? dto.getBillDeptId() : "";
                if (dto.isIsCancelled()) {
                    billDept += "\nCancelled" + (dto.getCancelledBillDeptId() != null ? (" - " + dto.getCancelledBillDeptId()) : "");
                }
                if (dto.isIsRefunded()) {
                    billDept += "\nRefunded" + (dto.getRefundBillDeptId() != null ? (" - " + dto.getRefundBillDeptId()) : "" );
                }
                if (dto.getBillTypeAtomic() != null && dto.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT) {
                    billDept += "\nRefund Bill";
                }
                if (dto.getBillTypeAtomic() != null && dto.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT) {
                    billDept += "\nCancel Bill";
                }
                detailTable.addCell(new Cell().add(new Paragraph(billDept).setTextAlignment(TextAlignment.LEFT).setFontSize(8)));

                
                detailTable.addCell(new Cell().add(new Paragraph(dto.getBillType() != null ? dto.getBillType().toString() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(dto.getPatientName() != null ? dto.getPatientName() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(dto.getBilledBy() != null ? dto.getBilledBy() : "").setTextAlignment(TextAlignment.LEFT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", dto.getHosFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", dto.getDoctorFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", dto.getTotalAppoinmentFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", dto.getCardFee())).setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(dto.getPaymentReference() != null ? dto.getPaymentReference() : "").setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
                detailTable.addCell(new Cell().add(new Paragraph(dto.getCreditCompanyName() != null ? dto.getCreditCompanyName() : "").setTextAlignment(TextAlignment.RIGHT).setFontSize(8)));
            }

            detailTable.addCell(new Cell(1, 7).add(new Paragraph("")).setBackgroundColor(new DeviceRgb(192, 192, 192)));
            detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllHosFeeTotal())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
            detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllDoctorFeeTotal())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
            detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllTotalAmount())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));
            detailTable.addCell(new Cell().add(new Paragraph(String.format("%,.2f", wrapperDto.getAllCardTotal())).setBold()).setTextAlignment(TextAlignment.RIGHT).setFontSize(8).setBackgroundColor(new DeviceRgb(192, 192, 192)));

            document.add(detailTable);
        } else {
            document.add(new Paragraph("No Data for Detailed Table"));
        }

        if (withHeaderFooter) {
            addReportFooter(document);
        }

        document.close();

        InputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());

        return DefaultStreamedContent.builder()
                .name(((fileName != null && !fileName.isEmpty()) ? fileName : "Report") + ".pdf")
                .contentType("application/pdf")
                .stream(() -> inputStream)
                .build();
    }
}
