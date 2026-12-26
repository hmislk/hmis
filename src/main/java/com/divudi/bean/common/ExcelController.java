package com.divudi.bean.common;

import com.divudi.bean.channel.ChannelReportController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.ChannelDoctorPaymentLine;
import com.divudi.core.data.ReportTemplateRow;
import com.divudi.core.data.ReportTemplateRowBundle;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.channel.SessionInstance;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.inject.Named;
import javax.enterprise.context.RequestScoped;
import javax.inject.Inject;

import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;

/**
 *
 * @author Dr M H B Ariyaratne
 *
 */
@Named
@RequestScoped
public class ExcelController {

    @Inject
    SearchController searchController;

    @Inject
    SessionController sessionController;

    @Inject
    WebUserController webUserController;

    /**
     * Creates a new instance of ExcelController
     */
    public ExcelController() {
    }
    public StreamedContent createExcelForBundle(ReportTemplateRowBundle rootBundle) throws IOException{
        return createExcelForBundle(rootBundle,searchController.getFromDate(),searchController.getToDate());
    }

    public StreamedContent createExcelForDailyReturnBundle(ReportTemplateRowBundle rootBundle) throws IOException {
        if (rootBundle == null) {
            return null;
        }

        XSSFWorkbook workbook = new XSSFWorkbook();
        String safeName = WorkbookUtil.createSafeSheetName(rootBundle.getName());
        XSSFSheet dataSheet = workbook.createSheet(safeName);

        // Styles
        CellStyle centerBoldLargeStyle = workbook.createCellStyle();
        centerBoldLargeStyle.setAlignment(HorizontalAlignment.CENTER);
        centerBoldLargeStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font boldLargeFont = workbook.createFont();
        boldLargeFont.setBold(true);
        boldLargeFont.setFontHeightInPoints((short) 14);
        centerBoldLargeStyle.setFont(boldLargeFont);

        CellStyle centerBoldStyle = workbook.createCellStyle();
        centerBoldStyle.setAlignment(HorizontalAlignment.CENTER);
        centerBoldStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font boldFont = workbook.createFont();
        boldFont.setBold(true);
        boldFont.setFontHeightInPoints((short) 12);
        centerBoldStyle.setFont(boldFont);

        CellStyle centerStyle = workbook.createCellStyle();
        centerStyle.setAlignment(HorizontalAlignment.CENTER);
        centerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font normalFont = workbook.createFont();
        normalFont.setFontHeightInPoints((short) 11);
        centerStyle.setFont(normalFont);

        CellStyle leftSmallStyle = workbook.createCellStyle();
        leftSmallStyle.setAlignment(HorizontalAlignment.LEFT);
        leftSmallStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font smallFont = workbook.createFont();
        smallFont.setFontHeightInPoints((short) 9);
        leftSmallStyle.setFont(smallFont);

        CellStyle rightSmallStyle = workbook.createCellStyle();
        rightSmallStyle.setAlignment(HorizontalAlignment.RIGHT);
        rightSmallStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font smallFont2 = workbook.createFont();
        smallFont2.setFontHeightInPoints((short) 9);
        rightSmallStyle.setFont(smallFont2);

        int currentRow = 0;

        // Row 0: Institution Name (bold, large)
        Row institutionRow = dataSheet.createRow(currentRow++);
        Cell institutionCell = institutionRow.createCell(0);
        String institutionName = sessionController.getInstitution() != null
                ? sessionController.getInstitution().getName()
                : "";
        institutionCell.setCellValue(institutionName);
        institutionCell.setCellStyle(centerBoldLargeStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 6));

        // Row 1: Report Name (bold)
        Row reportNameRow = dataSheet.createRow(currentRow++);
        Cell reportNameCell = reportNameRow.createCell(0);
        String reportName = rootBundle.getName() != null ? rootBundle.getName() : "Daily Return";
        reportNameCell.setCellValue(reportName);
        reportNameCell.setCellStyle(centerBoldStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(1, 1, 0, 6));

        // Row 2: Description / filter values (normal)
        if (rootBundle.getDescription() != null && !rootBundle.getDescription().isEmpty()) {
            Row descRow = dataSheet.createRow(currentRow++);
            Cell descCell = descRow.createCell(0);
            descCell.setCellValue(rootBundle.getDescription());
            descCell.setCellStyle(centerStyle);
            dataSheet.addMergedRegion(new CellRangeAddress(currentRow - 1, currentRow - 1, 0, 6));
        }

        // Blank row before data
        currentRow++;

        // Data rows — process child bundles (same logic as createExcelForBundle for dailyReturn)
        if (rootBundle.getBundles() == null || rootBundle.getBundles().isEmpty()) {
            currentRow = addDataToExcel(dataSheet, currentRow, rootBundle, rootBundle.getBundleType());
        } else {
            for (ReportTemplateRowBundle childBundle : rootBundle.getBundles()) {
                if (childBundle.getBundleType() != null && !childBundle.getBundleType().equals("netCash")) {
                    currentRow = addDataToExcel(dataSheet, currentRow, childBundle, childBundle.getBundleType());
                    currentRow++;
                }
            }
        }

        // Blank row before footer
        currentRow++;

        // Footer row: "Printed by: X" left, "Printed on: Y" right
        String userName = sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getName() : "";
        String printedTime = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());

        Row footerRow = dataSheet.createRow(currentRow);
        Cell printedByCell = footerRow.createCell(0);
        printedByCell.setCellValue("Printed by: " + userName);
        printedByCell.setCellStyle(leftSmallStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(currentRow, currentRow, 0, 3));

        Cell printedOnCell = footerRow.createCell(4);
        printedOnCell.setCellValue("Printed on: " + printedTime);
        printedOnCell.setCellStyle(rightSmallStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(currentRow, currentRow, 4, 6));

        // Write output
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        workbook.write(outputStream);
        workbook.close();

        InputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());
        String filename = generateExcelFilename(rootBundle.getName(), searchController.getFromDate(), searchController.getToDate());
        return DefaultStreamedContent.builder()
                .name(filename)
                .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .stream(() -> inputStream)
                .build();
    }
    public StreamedContent createExcelForBundle(ReportTemplateRowBundle rootBundle, Date fromDate, Date toDate) throws IOException {
        if (rootBundle == null) {
            return null;
        }
        StreamedContent excelSc;

        XSSFWorkbook workbook = new XSSFWorkbook();
        String safeName = WorkbookUtil.createSafeSheetName(rootBundle.getName());
        XSSFSheet dataSheet = workbook.createSheet(safeName);

        SimpleDateFormat dateTimeFormat = new SimpleDateFormat("dd MMM yyyy hh:mm:ss a");

        int currentRow = 0;

        // Styles
        CellStyle titleStyle = workbook.createCellStyle();
        titleStyle.setAlignment(HorizontalAlignment.CENTER);
        titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font titleFont = workbook.createFont();
        titleFont.setBold(true);
        titleFont.setFontHeightInPoints((short) 14);
        titleStyle.setFont(titleFont);

        CellStyle subTitleStyle = workbook.createCellStyle();
        subTitleStyle.setAlignment(HorizontalAlignment.CENTER);
        subTitleStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font subTitleFont = workbook.createFont();
        subTitleFont.setBold(true);
        subTitleFont.setFontHeightInPoints((short) 12);
        subTitleStyle.setFont(subTitleFont);

        CellStyle labelStyle = workbook.createCellStyle();
        org.apache.poi.ss.usermodel.Font labelFont = workbook.createFont();
        labelFont.setBold(true);
        labelStyle.setFont(labelFont);

        CellStyle valueStyle = workbook.createCellStyle();
        valueStyle.setWrapText(true);

        // ===== Header =====

        // Row 0 - Institution name
        Row institutionRow = dataSheet.createRow(currentRow++);
        Cell institutionCell = institutionRow.createCell(0);
        String institutionName = sessionController.getInstitution() != null
                ? sessionController.getInstitution().getName()
                : "Institution";
        institutionCell.setCellValue(institutionName);
        institutionCell.setCellStyle(titleStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 6));

        // Row 1 - Report title
        Row reportTitleRow = dataSheet.createRow(currentRow++);
        Cell reportTitleCell = reportTitleRow.createCell(0);
        reportTitleCell.setCellValue(rootBundle.getPrintableName() != null ? rootBundle.getPrintableName() : "Report");
        reportTitleCell.setCellStyle(subTitleStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(1, 1, 0, 6));

        // Blank row
        currentRow++;

        // Row 3 - From / To. Prefer the range the bundle was generated with;
        // fall back to the caller's arguments for bundles that do not snapshot
        // their filters.
        Date headerFromDate = rootBundle.getFromDate() != null ? rootBundle.getFromDate() : fromDate;
        Date headerToDate = rootBundle.getToDate() != null ? rootBundle.getToDate() : toDate;

        Row row1 = dataSheet.createRow(currentRow++);
        Cell c00 = row1.createCell(0);
        c00.setCellValue("From Date");
        c00.setCellStyle(labelStyle);

        Cell c01 = row1.createCell(1);
        c01.setCellValue(headerFromDate != null ? dateTimeFormat.format(headerFromDate) : "");
        c01.setCellStyle(valueStyle);

        Cell c03 = row1.createCell(3);
        c03.setCellValue("To Date");
        c03.setCellStyle(labelStyle);

        Cell c04 = row1.createCell(4);
        c04.setCellValue(headerToDate != null ? dateTimeFormat.format(headerToDate) : "");
        c04.setCellStyle(valueStyle);

        // This exporter is shared by every bundle report. Only spell out the
        // institution/site/department/cashier filters for a bundle whose
        // generator actually snapshotted them - otherwise the sheet would
        // claim "All Departments / All Users" on a report that never applied
        // those filters, which misstates the scope of a financial document.
        if (rootBundle.hasFilterSummary()) {
            // Row 4 - Institution / Site
            Row row2 = dataSheet.createRow(currentRow++);
            Cell c10 = row2.createCell(0);
            c10.setCellValue("Institution");
            c10.setCellStyle(labelStyle);

            Cell c11 = row2.createCell(1);
            c11.setCellValue(rootBundle.getFilterInstitution() != null
                    ? rootBundle.getFilterInstitution().getName()
                    : "All Institutions");
            c11.setCellStyle(valueStyle);

            Cell c13 = row2.createCell(3);
            c13.setCellValue("Site");
            c13.setCellStyle(labelStyle);

            Cell c14 = row2.createCell(4);
            c14.setCellValue(rootBundle.getFilterSite() != null
                    ? rootBundle.getFilterSite().getName()
                    : "All Sites");
            c14.setCellStyle(valueStyle);

            // Row 5 - Department / Cashier
            Row row3 = dataSheet.createRow(currentRow++);
            Cell c20 = row3.createCell(0);
            c20.setCellValue("Department");
            c20.setCellStyle(labelStyle);

            Cell c21 = row3.createCell(1);
            c21.setCellValue(rootBundle.getFilterDepartment() != null
                    ? rootBundle.getFilterDepartment().getName()
                    : "All Departments");
            c21.setCellStyle(valueStyle);

            Cell c23 = row3.createCell(3);
            c23.setCellValue("Cashier / User");
            c23.setCellStyle(labelStyle);

            Cell c24 = row3.createCell(4);
            c24.setCellValue(rootBundle.getFilterWebUser() != null
                    ? rootBundle.getFilterWebUserDisplayName()
                    : "All Users");
            c24.setCellStyle(valueStyle);
        }
        // Blank row before data
        currentRow++;

        if (rootBundle.getBundles() == null || rootBundle.getBundles().isEmpty()) {
            currentRow = addDataToExcel(dataSheet, currentRow, rootBundle, rootBundle.getBundleType());
        } else {
            // Process all child bundles EXCEPT netCash
            for (ReportTemplateRowBundle childBundle : rootBundle.getBundles()) {
                if (childBundle.getBundleType() != null && !childBundle.getBundleType().equals("netCash")) {
                    currentRow = addDataToExcel(dataSheet, currentRow, childBundle, childBundle.getBundleType());
                    currentRow++;
                }
            }

            // Add Net Collection summary at the end using the ROOT bundle (not for daily return)
            if (!"dailyReturn".equals(rootBundle.getBundleType())) {
                currentRow = addDataToExcelForTitleBundle(dataSheet, currentRow, rootBundle);
            }
        }

        // Write the output to a byte array
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        workbook.write(outputStream);
        workbook.close();

        InputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());

        // Set the downloading file with a meaningful filename
        String filename = generateExcelFilename(rootBundle.getName(), fromDate, toDate);
        excelSc = DefaultStreamedContent.builder()
                .name(filename)
                .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .stream(() -> inputStream)
                .build();

        return excelSc;
    }

    /**
     * Generates a meaningful filename for Excel export
     * Format: ReportName_FromDate_to_ToDate.xlsx
     * Example: CashierSummary_2024-01-01_to_2024-01-31.xlsx
     */
    private String generateExcelFilename(String bundleName, Date fromDate, Date toDate) {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd");

        // Clean up the bundle name by removing UUID patterns
        String cleanName = bundleName;
        if (bundleName != null) {
            // Remove UUID pattern (8-4-4-4-12 hex digits)
            cleanName = bundleName.replaceAll("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", "").trim();
            // Remove any trailing/leading spaces or special characters
            cleanName = cleanName.replaceAll("[\\s]+", "_");
            // Remove trailing underscores
            cleanName = cleanName.replaceAll("_+$", "");
        }

        // If clean name is empty, use a default
        if (cleanName == null || cleanName.trim().isEmpty()) {
            cleanName = "Report";
        }

        // Format the dates
        String fromDateStr = fromDate != null ? dateFormat.format(fromDate) : "NoStartDate";
        String toDateStr = toDate != null ? dateFormat.format(toDate) : "NoEndDate";

        // Construct the filename
        return cleanName + "_" + fromDateStr + "_to_" + toDateStr + ".xlsx";
    }

    private int addDataToExcel(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle, String type) {
        if (type == null || type.isEmpty()) {
            type = "BillList";
        }
        switch (type) {
            case "opdServiceCollection":
                return addDataToExcelForItemSummaryGroupedByCategory(dataSheet, startRow, addingBundle);
            case "pharmacyCollection":
                return addDataToExcelForDepartmentCollection(dataSheet, startRow, addingBundle);
            case "ccCollection":
                return addDataToExcelForCcDeposits(dataSheet, startRow, addingBundle);
            case "companyPaymentBillOpd":
            case "companyPaymentBillInward":
            case "companyPaymentBillPharmacy":
            case "companyPaymentBillChannelling":
                return addDataToExcelForCompanyCollection(dataSheet, startRow, addingBundle);
            case "patientDepositPayments":
                return addDataToExcelForPatientDeposits(dataSheet, startRow, addingBundle);
            case "collectionForTheDay":
                return addDataToExcelForCollectionForTheDay(dataSheet, startRow, addingBundle);
            case "netCash":
                // Net Cash is handled separately at the end of createExcelForBundle using root bundle
                return startRow;
            case "pettyCashPayments":
                return addDataToExcelForPettyCashPayments(dataSheet, startRow, addingBundle);
            case "ProfessionalPaymentBillReportOpd":
            case "ProfessionalPaymentBillReportChannelling":
            case "ProfessionalPaymentBillReportInward":
                return addDataToExcelForProfessionalPayments(dataSheet, startRow, addingBundle);
            case "paymentReportCards":
                return addDataToExcelForCreditCards(dataSheet, startRow, addingBundle);
            case "paymentReportStaffWelfare":
            case "paymentReportVoucher":
            case "paymentReportCheque":
                return addDataToExcelForChequePayments(dataSheet, startRow, addingBundle);
            case "paymentReportEwallet":
                return addDataToExcelForEwalletPayments(dataSheet, startRow, addingBundle);
            case "paymentReportSlip":
                return addDataToExcelForSlipPayments(dataSheet, startRow, addingBundle);
            case "opdServiceCollectionCredit":
                return addDataToExcelForCreditItemSummaryGroupedByCategory(dataSheet, startRow, addingBundle);
            case "netCashPlusCredit":
                return addDataToExcelForNetCashPlusCreditBundle(dataSheet, startRow, addingBundle);
            case "opdServiceBilled":
            case "opdServiceCancellations":
            case "opdServiceRefunds":
            case "cashierSummaryOpdCredit":
            case "opdServiceCancellationsCredit":
            case "opdServiceRefundsCredit":
            case "pharmacyNonCreditBills":
            case "ProfessionalPaymentsOPDCancel":
            case "ProfessionalPaymentsInward":
            case "ProfessionalPaymentsInwardCancel":
            case "PettyCashPayment":
            case "PettyCashPaymentCancel":
            case "InwardPayments":
            case "InwardPaymentsCancel":
            case "InwardPaymentsRefund":
            case "OpdCredit":
            case "OpdCreditCancelled":
            case "OpdCreditRefund":
                return addDataToExcelForopdServiceBilled(dataSheet, startRow, addingBundle);
            case "pharmacyServiceCancellations":
            case "pharmacyServiceRefunds":
                return addDataToExcelForpharmacyServiceCancellations(dataSheet, startRow, addingBundle);
            case "ProfessionalPaymentsOPD":
                return addDataToExcelForProfessionalPaymentsOPD(dataSheet, startRow, addingBundle);
            case "CreditCompanyPaymentOPReceive":
                return addDataToExcelForCreditCompanyPaymentOPReceive(dataSheet, startRow, addingBundle);
            case "CreditCompanyPaymentOPCancel":
            case "CreditCompanyPaymentIPReceive":
            case "CreditCompanyPaymentIPCancellation":
            case "PatientDeposit":
            case "PatientDepositCancel":
            case "PatientDepositRefund":
            case "PharmacyCreditBills":
            case "pharmacyCreditBills":
            case "PharmacyCreditCancel":
            case "PharmacyCreditRefund":
            case "AgencyDeposit":
            case "ChannelBookingsWithPayment":
                return addDataToExcelForCreditCompanyPaymentOPCancel(dataSheet, startRow, addingBundle);
            case "CollectingCentrePaymentReceive":
            case "CollectingCentrePaymentCancel":
                return addDataToExcelForCollectingCentrePaymentReceive(dataSheet, startRow, addingBundle);
            case "ChannelBookingsCancellation":
            case "ChannelBookingsRefunds":
                return addDataToExcelForChannelBookingsCancellation(dataSheet, startRow, addingBundle);
            case "CashierDetailChannelDoctorPayments":
            case "CashierDetailChannelDoctorPaymentsCancel":
                return addDataToExcelForChannelDoctorPaymentsDetailed(dataSheet, startRow, addingBundle);
            case "cashierSummaryOpd":
            case "OutpatientCreditSettling":
            case "OutpatientCreditSettlingCancel":
            case "OutpatientCreditSettlingAdjustments":
                return addDataToExcelForcashierSummaryOpd(dataSheet, startRow, addingBundle);
            case "patientDepositReceiptsSummary":
            case "carriedOutPatientDeposit":
                return addDataToExcelForSummaryOnlyBundle(dataSheet, startRow, addingBundle);
            case "patientDepositUtilization":
            case "patientDepositUtilizationSummary":
                return addDataToExcelForPatientDepositUtilization(dataSheet, startRow, addingBundle);
            case "opdPatientDepositPayments":
            case "pharmacyPatientDepositPayments":
                return addDataToExcelForOpdPatientDepositPayments(dataSheet, startRow, addingBundle);
            case "inwardPatientDepositPayments":
                return addDataToExcelForInwardPatientDepositPayments(dataSheet, startRow, addingBundle);
            case "dailyReturnNetCash":
            case "dailyReturnNetCashPlusCredit":
                return addDataToExcelForDailyReturnNetCash(dataSheet, startRow, addingBundle);
        }
        return startRow++;
    }

    private int addDataToExcelForcashierSummaryOpd(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Create title row only if there is data
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create title row with bundle name
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());

            // Calculate total columns needed for bill-level details
            int totalColumns = 6; // Serial, Date & Time, Bill No, Bill Type, Patient, Net Total
            if (addingBundle.isHasCashTransaction()) totalColumns++;
            if (addingBundle.isHasCardTransaction()) totalColumns++;
            if (addingBundle.isHasMultiplePaymentMethodsTransaction()) totalColumns++;
            if (addingBundle.isHasCreditTransaction()) totalColumns++;
            if (addingBundle.isHasStaffWelfareTransaction()) totalColumns++;
            if (addingBundle.isHasStaffTransaction()) totalColumns++;
            if (addingBundle.isHasVoucherTransaction()) totalColumns++;
            if (addingBundle.isHasIouTransaction()) totalColumns++;
            if (addingBundle.isHasAgentTransaction()) totalColumns++;
            if (addingBundle.isHasChequeTransaction()) totalColumns++;
            if (addingBundle.isHasSlipTransaction()) totalColumns++;
            if (addingBundle.isHasEWalletTransaction()) totalColumns++;
            if (addingBundle.isHasPatientDepositTransaction()) totalColumns++;
            if (addingBundle.isHasPatientPointsTransaction()) totalColumns++;
            if (addingBundle.isHasOnCallTransaction()) totalColumns++;

            // Merge title across all columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, totalColumns - 1));

            // Create header row for Excel
            Row headerRow = dataSheet.createRow(startRow++);
            int colIndex = 0;

            // Base columns that are always present (bill-level details)
            headerRow.createCell(colIndex++).setCellValue("Serial");
            headerRow.createCell(colIndex++).setCellValue("Date & Time");
            headerRow.createCell(colIndex++).setCellValue("Bill No");
            headerRow.createCell(colIndex++).setCellValue("Bill Type");
            headerRow.createCell(colIndex++).setCellValue("Patient");
            headerRow.createCell(colIndex++).setCellValue("Net Total");

            // Add conditional headers based on bundle properties
            if (addingBundle.isHasCashTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cash");
            }
            if (addingBundle.isHasCardTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Card");
            }
            if (addingBundle.isHasMultiplePaymentMethodsTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Multiple Payment Methods");
            }
            if (addingBundle.isHasCreditTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Credit");
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Staff Welfare");
            }
            if (addingBundle.isHasStaffTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Staff");
            }
            if (addingBundle.isHasVoucherTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Voucher");
            }
            if (addingBundle.isHasIouTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("IOU");
            }
            if (addingBundle.isHasAgentTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Agent");
            }
            if (addingBundle.isHasChequeTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cheque");
            }
            if (addingBundle.isHasSlipTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Slip");
            }
            if (addingBundle.isHasEWalletTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("eWallet");
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Deposit");
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Points");
            }
            if (addingBundle.isHasOnCallTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Online Settlement");
            }

            // Create date-time format for Excel
            CellStyle dateTimeStyle = dataSheet.getWorkbook().createCellStyle();
            CreationHelper createHelper = dataSheet.getWorkbook().getCreationHelper();
            dateTimeStyle.setDataFormat(createHelper.createDataFormat().getFormat("dd-mmm-yy hh:mm"));

            // Create number format for currency values
            CellStyle currencyStyle = dataSheet.getWorkbook().createCellStyle();
            currencyStyle.setDataFormat(createHelper.createDataFormat().getFormat("#,##0.00"));

            // Iterate through each row of the data and add to Excel
            int serialNumber = 1;
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                colIndex = 0;

                // Serial Number
                excelRow.createCell(colIndex++).setCellValue(serialNumber++);

                // Date & Time (from bill.createdAt)
                if (row.getBill() != null && row.getBill().getCreatedAt() != null) {
                    Cell dateCell = excelRow.createCell(colIndex++);
                    dateCell.setCellValue(row.getBill().getCreatedAt());
                    dateCell.setCellStyle(dateTimeStyle);
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill No (from bill.deptId)
                if (row.getBill() != null && row.getBill().getDeptId() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getDeptId());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill Type (from bill.billTypeAtomic)
                if (row.getBill() != null && row.getBill().getBillTypeAtomic() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getBillTypeAtomic().toString());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Patient Name
                if (row.getBill() != null && row.getBill().getPatient() != null &&
                    row.getBill().getPatient().getPerson() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getPatient().getPerson().getNameWithTitle());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Net Total (from bill.netTotal)
                if (row.getBill() != null) {
                    Cell netTotalCell = excelRow.createCell(colIndex++);
                    netTotalCell.setCellValue(row.getBill().getNetTotal());
                    netTotalCell.setCellStyle(currencyStyle);
                } else {
                    excelRow.createCell(colIndex++).setCellValue(0.0);
                }

                // Add conditional payment method columns with currency formatting
                if (addingBundle.isHasCashTransaction()) {
                    Cell cashCell = excelRow.createCell(colIndex++);
                    cashCell.setCellValue(row.getCashValue());
                    cashCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasCardTransaction()) {
                    Cell cardCell = excelRow.createCell(colIndex++);
                    cardCell.setCellValue(row.getCardValue());
                    cardCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasMultiplePaymentMethodsTransaction()) {
                    Cell multipleCell = excelRow.createCell(colIndex++);
                    multipleCell.setCellValue(row.getMultiplePaymentMethodsValue());
                    multipleCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasCreditTransaction()) {
                    Cell creditCell = excelRow.createCell(colIndex++);
                    creditCell.setCellValue(row.getCreditValue());
                    creditCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasStaffWelfareTransaction()) {
                    Cell staffWelfareCell = excelRow.createCell(colIndex++);
                    staffWelfareCell.setCellValue(row.getStaffWelfareValue());
                    staffWelfareCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasStaffTransaction()) {
                    Cell staffCell = excelRow.createCell(colIndex++);
                    staffCell.setCellValue(row.getStaffValue());
                    staffCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasVoucherTransaction()) {
                    Cell voucherCell = excelRow.createCell(colIndex++);
                    voucherCell.setCellValue(row.getVoucherValue());
                    voucherCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasIouTransaction()) {
                    Cell iouCell = excelRow.createCell(colIndex++);
                    iouCell.setCellValue(row.getIouValue());
                    iouCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasAgentTransaction()) {
                    Cell agentCell = excelRow.createCell(colIndex++);
                    agentCell.setCellValue(row.getAgentValue());
                    agentCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasChequeTransaction()) {
                    Cell chequeCell = excelRow.createCell(colIndex++);
                    chequeCell.setCellValue(row.getChequeValue());
                    chequeCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasSlipTransaction()) {
                    Cell slipCell = excelRow.createCell(colIndex++);
                    slipCell.setCellValue(row.getSlipValue());
                    slipCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasEWalletTransaction()) {
                    Cell ewalletCell = excelRow.createCell(colIndex++);
                    ewalletCell.setCellValue(row.getEwalletValue());
                    ewalletCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasPatientDepositTransaction()) {
                    Cell depositCell = excelRow.createCell(colIndex++);
                    depositCell.setCellValue(row.getPatientDepositValue());
                    depositCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasPatientPointsTransaction()) {
                    Cell pointsCell = excelRow.createCell(colIndex++);
                    pointsCell.setCellValue(row.getPatientPointsValue());
                    pointsCell.setCellStyle(currencyStyle);
                }
                if (addingBundle.isHasOnCallTransaction()) {
                    Cell onlineCell = excelRow.createCell(colIndex++);
                    onlineCell.setCellValue(row.getOnlineSettlementValue());
                    onlineCell.setCellStyle(currencyStyle);
                }
            }

            // Add footer row with totals
            Row footerRow = dataSheet.createRow(startRow++);
            colIndex = 0;

            // Empty cells for Serial, Date & Time, Bill No, Bill Type, Patient
            for (int i = 0; i < 5; i++) {
                footerRow.createCell(colIndex++).setCellValue("");
            }

            // Net Total footer
            Cell netTotalFooterCell = footerRow.createCell(colIndex++);
            netTotalFooterCell.setCellValue(addingBundle.getTotal());
            netTotalFooterCell.setCellStyle(currencyStyle);

            // Add conditional payment method totals with currency formatting
            if (addingBundle.isHasCashTransaction()) {
                Cell cashTotalCell = footerRow.createCell(colIndex++);
                cashTotalCell.setCellValue(addingBundle.getCashValue());
                cashTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasCardTransaction()) {
                Cell cardTotalCell = footerRow.createCell(colIndex++);
                cardTotalCell.setCellValue(addingBundle.getCardValue());
                cardTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasMultiplePaymentMethodsTransaction()) {
                Cell multipleTotalCell = footerRow.createCell(colIndex++);
                multipleTotalCell.setCellValue(addingBundle.getMultiplePaymentMethodsValue());
                multipleTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasCreditTransaction()) {
                Cell creditTotalCell = footerRow.createCell(colIndex++);
                creditTotalCell.setCellValue(addingBundle.getCreditValue());
                creditTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                Cell staffWelfareTotalCell = footerRow.createCell(colIndex++);
                staffWelfareTotalCell.setCellValue(addingBundle.getStaffWelfareValue());
                staffWelfareTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasStaffTransaction()) {
                Cell staffTotalCell = footerRow.createCell(colIndex++);
                staffTotalCell.setCellValue(addingBundle.getStaffValue());
                staffTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasVoucherTransaction()) {
                Cell voucherTotalCell = footerRow.createCell(colIndex++);
                voucherTotalCell.setCellValue(addingBundle.getVoucherValue());
                voucherTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasIouTransaction()) {
                Cell iouTotalCell = footerRow.createCell(colIndex++);
                iouTotalCell.setCellValue(addingBundle.getIouValue());
                iouTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasAgentTransaction()) {
                Cell agentTotalCell = footerRow.createCell(colIndex++);
                agentTotalCell.setCellValue(addingBundle.getAgentValue());
                agentTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasChequeTransaction()) {
                Cell chequeTotalCell = footerRow.createCell(colIndex++);
                chequeTotalCell.setCellValue(addingBundle.getChequeValue());
                chequeTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasSlipTransaction()) {
                Cell slipTotalCell = footerRow.createCell(colIndex++);
                slipTotalCell.setCellValue(addingBundle.getSlipValue());
                slipTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasEWalletTransaction()) {
                Cell ewalletTotalCell = footerRow.createCell(colIndex++);
                ewalletTotalCell.setCellValue(addingBundle.getEwalletValue());
                ewalletTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                Cell depositTotalCell = footerRow.createCell(colIndex++);
                depositTotalCell.setCellValue(addingBundle.getPatientDepositValue());
                depositTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                Cell pointsTotalCell = footerRow.createCell(colIndex++);
                pointsTotalCell.setCellValue(addingBundle.getPatientPointsValue());
                pointsTotalCell.setCellStyle(currencyStyle);
            }
            if (addingBundle.isHasOnCallTransaction()) {
                Cell onlineTotalCell = footerRow.createCell(colIndex++);
                onlineTotalCell.setCellValue(addingBundle.getOnlineSettlementValue());
                onlineTotalCell.setCellStyle(currencyStyle);
            }

            // Auto-size columns for better readability
            for (int i = 0; i < totalColumns; i++) {
                dataSheet.autoSizeColumn(i);
            }

        } else {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across multiple columns
            dataSheet.addMergedRegion(new CellRangeAddress(
            startRow - 1,
            startRow - 1,
            0,
            10));
        }

        return startRow;
    }

    private static final String[] CHANNEL_DOCTOR_PAYMENT_METHOD_LABELS = {"Cash", "Card", "Credit", "Staff Welfare", "Voucher", "IOU",
        "Agent", "Cheque", "Slip", "eWallet", "Patient Deposit", "Patient Points", "Online Settlement"};

    private boolean[] channelDoctorPaymentMethodFlags(ReportTemplateRowBundle b) {
        return new boolean[]{b.isHasCashTransaction(), b.isHasCardTransaction(), b.isHasCreditTransaction(),
            b.isHasStaffWelfareTransaction(), b.isHasVoucherTransaction(), b.isHasIouTransaction(),
            b.isHasAgentTransaction(), b.isHasChequeTransaction(), b.isHasSlipTransaction(),
            b.isHasEWalletTransaction(), b.isHasPatientDepositTransaction(), b.isHasPatientPointsTransaction(),
            b.isHasOnlineSettlementTransaction()};
    }

    private double[] channelDoctorPaymentMethodValues(ReportTemplateRow r) {
        return new double[]{r.getCashValue(), r.getCardValue(), r.getCreditValue(), r.getStaffWelfareValue(),
            r.getVoucherValue(), r.getIouValue(), r.getAgentValue(), r.getChequeValue(), r.getSlipValue(),
            r.getEwalletValue(), r.getPatientDepositValue(), r.getPatientPointsValue(), r.getOnlineSettlementValue()};
    }

    private double[] channelDoctorPaymentMethodTotals(ReportTemplateRowBundle b) {
        return new double[]{b.getCashValue(), b.getCardValue(), b.getCreditValue(), b.getStaffWelfareValue(),
            b.getVoucherValue(), b.getIouValue(), b.getAgentValue(), b.getChequeValue(), b.getSlipValue(),
            b.getEwalletValue(), b.getPatientDepositValue(), b.getPatientPointsValue(), b.getOnlineSettlementValue()};
    }

    /**
     * Writes channel doctor payments for the Cashier Detail report: one row
     * for each payment bill, then the booking lines that the bill paid. The
     * footer totals come from the payment bill rows only.
     */
    private int addDataToExcelForChannelDoctorPaymentsDetailed(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            return startRow;
        }
        boolean[] flags = channelDoctorPaymentMethodFlags(addingBundle);

        Row titleRow = dataSheet.createRow(startRow++);
        titleRow.createCell(0).setCellValue(addingBundle.getName());
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 18));

        Row headerRow = dataSheet.createRow(startRow++);
        int colIndex = 0;
        for (String header : new String[]{"Serial", "Date & Time", "Bill No", "Bill Type", "Doctor", "Net Total"}) {
            headerRow.createCell(colIndex++).setCellValue(header);
        }
        for (int i = 0; i < flags.length; i++) {
            if (flags[i]) {
                headerRow.createCell(colIndex++).setCellValue(CHANNEL_DOCTOR_PAYMENT_METHOD_LABELS[i]);
            }
        }

        CellStyle dateTimeStyle = dataSheet.getWorkbook().createCellStyle();
        dateTimeStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));
        CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
        dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd"));

        int serialNumber = 1;
        for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
            Bill bill = row.getBill();
            Row excelRow = dataSheet.createRow(startRow++);
            colIndex = 0;
            excelRow.createCell(colIndex++).setCellValue(serialNumber++);
            Cell dateCell = excelRow.createCell(colIndex++);
            if (bill != null && bill.getCreatedAt() != null) {
                dateCell.setCellValue(bill.getCreatedAt());
                dateCell.setCellStyle(dateTimeStyle);
            }
            excelRow.createCell(colIndex++).setCellValue(bill != null && bill.getDeptId() != null ? bill.getDeptId() : "");
            excelRow.createCell(colIndex++).setCellValue(bill != null && bill.getBillTypeAtomic() != null ? bill.getBillTypeAtomic().getLabel() : "");
            excelRow.createCell(colIndex++).setCellValue(row.getStaff() != null && row.getStaff().getPerson() != null
                    ? row.getStaff().getPerson().getNameWithTitle() : "");
            excelRow.createCell(colIndex++).setCellValue(bill != null ? bill.getNetTotal() : 0.0);
            double[] values = channelDoctorPaymentMethodValues(row);
            for (int i = 0; i < flags.length; i++) {
                if (flags[i]) {
                    excelRow.createCell(colIndex++).setCellValue(values[i]);
                }
            }

            if (!row.getChannelDoctorPaymentLines().isEmpty()) {
                Row lineHeaderRow = dataSheet.createRow(startRow++);
                int lineCol = 1;
                for (String header : new String[]{"Booking Bill No", "Session", "Session Date", "App No", "Patient", "Fee", "Paid"}) {
                    lineHeaderRow.createCell(lineCol++).setCellValue(header);
                }
                for (ChannelDoctorPaymentLine line : row.getChannelDoctorPaymentLines()) {
                    Row lineRow = dataSheet.createRow(startRow++);
                    lineCol = 1;
                    lineRow.createCell(lineCol++).setCellValue(line.getBookingBillNo() != null ? line.getBookingBillNo() : "");
                    lineRow.createCell(lineCol++).setCellValue(line.getSessionName() != null ? line.getSessionName() : "");
                    Cell sessionDateCell = lineRow.createCell(lineCol++);
                    if (line.getSessionDate() != null) {
                        sessionDateCell.setCellValue(line.getSessionDate());
                        sessionDateCell.setCellStyle(dateStyle);
                    }
                    Cell appNoCell = lineRow.createCell(lineCol++);
                    if (line.getAppointmentNo() != null) {
                        appNoCell.setCellValue(line.getAppointmentNo());
                    }
                    lineRow.createCell(lineCol++).setCellValue(line.getPatientName() != null ? line.getPatientName() : "");
                    lineRow.createCell(lineCol++).setCellValue(line.getFeeName() != null ? line.getFeeName() : "");
                    lineRow.createCell(lineCol++).setCellValue(line.getPaidValue());
                }
            }
        }

        Row footerRow = dataSheet.createRow(startRow++);
        colIndex = 0;
        footerRow.createCell(colIndex++).setCellValue("Total");
        for (int i = 0; i < 4; i++) {
            footerRow.createCell(colIndex++).setCellValue("");
        }
        footerRow.createCell(colIndex++).setCellValue(addingBundle.getTotal() != null ? addingBundle.getTotal() : 0.0);
        double[] totals = channelDoctorPaymentMethodTotals(addingBundle);
        for (int i = 0; i < flags.length; i++) {
            if (flags[i]) {
                footerRow.createCell(colIndex++).setCellValue(totals[i]);
            }
        }

        return startRow;
    }

    private int addDataToExcelForChannelBookingsCancellation(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Create title row only if there is data
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create title row with bundle name
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());

            // Merge title across all columns (adjust column count as needed)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 20));

            // Create header row for Excel
            Row headerRow = dataSheet.createRow(startRow++);

            // Base columns - Serial, Date & Time, Bill No, Original Bill No are always present
            String[] baseHeaders = {"Serial", "Date & Time", "Bill No", "Original Bill No"};
            int colIndex = 0;

            // Add base headers
            for (String header : baseHeaders) {
                Cell cell = headerRow.createCell(colIndex++);
                cell.setCellValue(header);
            }



            // Add Patient and Net Total columns
            headerRow.createCell(colIndex++).setCellValue("Patient");
            headerRow.createCell(colIndex++).setCellValue("Net Total");

            // Add conditional headers based on bundle properties (matching XHTML order)
            if (addingBundle.isHasCashTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cash");
            }
            if (addingBundle.isHasCardTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Card");
            }
            if (addingBundle.isHasCreditTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Credit");
            }
            if (addingBundle.isHasStaffTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Staff Credit");
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Staff Welfare");
            }
            if (addingBundle.isHasVoucherTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Voucher");
            }
            if (addingBundle.isHasIouTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("IOU");
            }
            if (addingBundle.isHasAgentTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Agent");
            }
            if (addingBundle.isHasChequeTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cheque");
            }
            if (addingBundle.isHasSlipTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Slip");
            }
            if (addingBundle.isHasEWalletTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("eWallet");
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Deposit");
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Points");
            }
            if (addingBundle.isHasOnlineSettlementTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Online Settlement");
            }

            // Iterate through each row of the data and add to Excel
            int serialNumber = 1;
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                colIndex = 0;

                // Serial number
                excelRow.createCell(colIndex++).setCellValue(serialNumber++);

                // Date & Time
                if (row.getBill() != null && row.getBill().getCreatedAt() != null) {
                    Cell dateCell = excelRow.createCell(colIndex++);
                    dateCell.setCellValue(row.getBill().getCreatedAt());
                    CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
                        dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));
                        dateCell.setCellStyle(dateStyle);
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill No
                if (row.getBill() != null && row.getBill().getDeptId() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getDeptId());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Original Bill No
                if (row.getBill() != null && row.getBill().getBilledBill() != null &&
                        row.getBill().getBilledBill().getDeptId() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getBilledBill().getDeptId());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }


                // Patient
                if (row.getBill() != null && row.getBill().getPatient() != null &&
                        row.getBill().getPatient().getPerson() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getPatient().getPerson().getNameWithTitle());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Net Total
                if (row.getBill() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getNetTotal());
                } else {
                    excelRow.createCell(colIndex++).setCellValue(0.0);
                }

                // Add conditional payment method columns (matching XHTML order)
                if (addingBundle.isHasCashTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCashValue());
                }
                if (addingBundle.isHasCardTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCardValue());
                }
                if (addingBundle.isHasCreditTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCreditValue());
                }
                if (addingBundle.isHasStaffTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getStaffValue());
                }
                if (addingBundle.isHasStaffWelfareTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getStaffWelfareValue());
                }
                if (addingBundle.isHasVoucherTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getVoucherValue());
                }
                if (addingBundle.isHasIouTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getIouValue());
                }
                if (addingBundle.isHasAgentTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getAgentValue());
                }
                if (addingBundle.isHasChequeTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getChequeValue());
                }
                if (addingBundle.isHasSlipTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getSlipValue());
                }
                if (addingBundle.isHasEWalletTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getEwalletValue());
                }
                if (addingBundle.isHasPatientDepositTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientDepositValue());
                }
                if (addingBundle.isHasPatientPointsTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientPointsValue());
                }
                if (addingBundle.isHasOnlineSettlementTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getOnlineSettlementValue());
                }
            }

            // Add footer row with totals
            Row footerRow = dataSheet.createRow(startRow++);
            colIndex = 0;

            // Empty cells for Serial, Date, Bill No, Original Bill No
            for (int i = 0; i < 4; i++) {
                footerRow.createCell(colIndex++).setCellValue("");
            }



            // Empty cell for Patient
            footerRow.createCell(colIndex++).setCellValue("");

            // Net Total footer
            footerRow.createCell(colIndex++).setCellValue(addingBundle.getTotal());

            // Add conditional payment method totals (matching XHTML order)
            if (addingBundle.isHasCashTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCashValue());
            }
            if (addingBundle.isHasCardTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCardValue());
            }
            if (addingBundle.isHasCreditTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCreditValue());
            }
            if (addingBundle.isHasStaffTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getStaffValue());
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getStaffWelfareValue());
            }
            if (addingBundle.isHasVoucherTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getVoucherValue());
            }
            if (addingBundle.isHasIouTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getIouValue());
            }
            if (addingBundle.isHasAgentTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getAgentValue());
            }
            if (addingBundle.isHasChequeTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getChequeValue());
            }
            if (addingBundle.isHasSlipTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getSlipValue());
            }
            if (addingBundle.isHasEWalletTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getEwalletValue());
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientDepositValue());
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientPointsValue());
            }
            if (addingBundle.isHasOnlineSettlementTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getOnlineSettlementValue());
            }

        } else {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across multiple columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 10));
        }

        return startRow;
    }

    private int addDataToExcelForCollectingCentrePaymentReceive(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Create title row only if there is data
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create title row with bundle name
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());

            // Merge title across all columns (adjust column count as needed)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 18));

            // Create header row for Excel
            Row headerRow = dataSheet.createRow(startRow++);

            // Base columns that are always present (matching XHTML template)
            String[] baseHeaders = {"Serial", "Date & Time", "Bill No", "Bill Type", "Collecting Center", "Net Total"};
            int colIndex = 0;

            // Add base headers
            for (String header : baseHeaders) {
                Cell cell = headerRow.createCell(colIndex++);
                cell.setCellValue(header);
            }

            // Add conditional headers based on bundle properties (matching XHTML order)
            if (addingBundle.isHasCashTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cash");
            }
            if (addingBundle.isHasCardTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Card");
            }
            if (addingBundle.isHasCreditTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Credit");
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Staff Welfare");
            }
            if (addingBundle.isHasVoucherTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Voucher");
            }
            if (addingBundle.isHasIouTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("IOU");
            }
            if (addingBundle.isHasAgentTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Agent");
            }
            if (addingBundle.isHasChequeTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cheque");
            }
            if (addingBundle.isHasSlipTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Slip");
            }
            if (addingBundle.isHasEWalletTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("eWallet");
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Deposit");
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Points");
            }
            if (addingBundle.isHasOnCallTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Online Settlement");
            }

            // Iterate through each row of the data and add to Excel
            int serialNumber = 1;
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                colIndex = 0;

                // Serial number
                excelRow.createCell(colIndex++).setCellValue(serialNumber++);

                // Date & Time
                if (row.getBill() != null && row.getBill().getCreatedAt() != null) {
                    Cell dateCell = excelRow.createCell(colIndex++);
                    dateCell.setCellValue(row.getBill().getCreatedAt());
                    CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
                    dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));
                    dateCell.setCellStyle(dateStyle);
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill No
                if (row.getBill() != null && row.getBill().getDeptId() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getDeptId());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill Type
                if (row.getBill() != null && row.getBill().getBillTypeAtomic() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getBillTypeAtomic().toString());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Collecting Center
                if (row.getBill() != null && row.getBill().getFromInstitution() != null) {
                    String code = row.getBill().getFromInstitution().getCode();
                    String name = row.getBill().getFromInstitution().getName();
                    String value = (code != null ? code : "") + " - " + (name != null ? name : "");
                    excelRow.createCell(colIndex++).setCellValue(value);
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }


                // Net Total
                if (row.getBill() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getNetTotal());
                } else {
                    excelRow.createCell(colIndex++).setCellValue(0.0);
                }

                // Add conditional payment method columns (matching XHTML order)
                if (addingBundle.isHasCashTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCashValue());
                }
                if (addingBundle.isHasCardTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCardValue());
                }
                if (addingBundle.isHasCreditTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCreditValue());
                }
                if (addingBundle.isHasStaffWelfareTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getStaffWelfareValue());
                }
                if (addingBundle.isHasVoucherTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getVoucherValue());
                }
                if (addingBundle.isHasIouTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getIouValue());
                }
                if (addingBundle.isHasAgentTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getAgentValue());
                }
                if (addingBundle.isHasChequeTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getChequeValue());
                }
                if (addingBundle.isHasSlipTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getSlipValue());
                }
                if (addingBundle.isHasEWalletTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getEwalletValue());
                }
                if (addingBundle.isHasPatientDepositTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientDepositValue());
                }
                if (addingBundle.isHasPatientPointsTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientPointsValue());
                }
                if (addingBundle.isHasOnCallTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getOnlineSettlementValue());
                }
            }

            // Add footer row with totals
            Row footerRow = dataSheet.createRow(startRow++);
            colIndex = 0;

            // Empty cells for Serial, Date, Bill No, Bill Type, Patient
            for (int i = 0; i < 5; i++) {
                footerRow.createCell(colIndex++).setCellValue("");
            }

            // Net Total footer
            footerRow.createCell(colIndex++).setCellValue(addingBundle.getTotal());

            // Add conditional payment method totals (matching XHTML order)
            if (addingBundle.isHasCashTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCashValue());
            }
            if (addingBundle.isHasCardTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCardValue());
            }
            if (addingBundle.isHasCreditTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCreditValue());
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getStaffWelfareValue());
            }
            if (addingBundle.isHasVoucherTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getVoucherValue());
            }
            if (addingBundle.isHasIouTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getIouValue());
            }
            if (addingBundle.isHasAgentTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getAgentValue());
            }
            if (addingBundle.isHasChequeTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getChequeValue());
            }
            if (addingBundle.isHasSlipTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getSlipValue());
            }
            if (addingBundle.isHasEWalletTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getEwalletValue());
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientDepositValue());
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientPointsValue());
            }
            if (addingBundle.isHasOnCallTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getOnlineSettlementValue());
            }

        } else {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across multiple columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 10));
        }

        return startRow;
    }

    private int addDataToExcelForCreditCompanyPaymentOPCancel(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Create title row only if there is data
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create title row with bundle name
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());

            // Merge title across all columns (adjust column count as needed)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 18));

            // Create header row for Excel
            Row headerRow = dataSheet.createRow(startRow++);

            // Base columns that are always present (matching XHTML template)
            String[] baseHeaders = {"Serial", "Date & Time", "Bill No", "Bill Type", "Patient", "Net Total"};
            int colIndex = 0;

            // Add base headers
            for (String header : baseHeaders) {
                Cell cell = headerRow.createCell(colIndex++);
                cell.setCellValue(header);
            }

            // Add conditional headers based on bundle properties (matching XHTML order)
            if (addingBundle.isHasCashTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cash");
            }
            if (addingBundle.isHasCardTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Card");
            }
            if (addingBundle.isHasCreditTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Credit");
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Staff Welfare");
            }
            if (addingBundle.isHasVoucherTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Voucher");
            }
            if (addingBundle.isHasIouTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("IOU");
            }
            if (addingBundle.isHasAgentTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Agent");
            }
            if (addingBundle.isHasChequeTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cheque");
            }
            if (addingBundle.isHasSlipTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Slip");
            }
            if (addingBundle.isHasEWalletTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("eWallet");
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Deposit");
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Points");
            }
            if (addingBundle.isHasOnCallTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Online Settlement");
            }

            // Iterate through each row of the data and add to Excel
            int serialNumber = 1;
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                colIndex = 0;

                // Serial number
                excelRow.createCell(colIndex++).setCellValue(serialNumber++);

                // Date & Time
                if (row.getBill() != null && row.getBill().getCreatedAt() != null) {
                    Cell dateCell = excelRow.createCell(colIndex++);
                    dateCell.setCellValue(row.getBill().getCreatedAt());
                    CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
                    dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));
                    dateCell.setCellStyle(dateStyle);
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill No
                if (row.getBill() != null && row.getBill().getDeptId() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getDeptId());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill Type
                if (row.getBill() != null && row.getBill().getBillTypeAtomic() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getBillTypeAtomic().toString());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Patient
                if (row.getBill() != null && row.getBill().getPatient() != null &&
                        row.getBill().getPatient().getPerson() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getPatient().getPerson().getNameWithTitle());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Net Total
                if (row.getBill() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getNetTotal());
                } else {
                    excelRow.createCell(colIndex++).setCellValue(0.0);
                }

                // Add conditional payment method columns (matching XHTML order)
                if (addingBundle.isHasCashTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCashValue());
                }
                if (addingBundle.isHasCardTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCardValue());
                }
                if (addingBundle.isHasCreditTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCreditValue());
                }
                if (addingBundle.isHasStaffWelfareTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getStaffWelfareValue());
                }
                if (addingBundle.isHasVoucherTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getVoucherValue());
                }
                if (addingBundle.isHasIouTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getIouValue());
                }
                if (addingBundle.isHasAgentTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getAgentValue());
                }
                if (addingBundle.isHasChequeTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getChequeValue());
                }
                if (addingBundle.isHasSlipTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getSlipValue());
                }
                if (addingBundle.isHasEWalletTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getEwalletValue());
                }
                if (addingBundle.isHasPatientDepositTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientDepositValue());
                }
                if (addingBundle.isHasPatientPointsTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientPointsValue());
                }
                if (addingBundle.isHasOnCallTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getOnlineSettlementValue());
                }
            }

            // Add footer row with totals
            Row footerRow = dataSheet.createRow(startRow++);
            colIndex = 0;

            // Empty cells for Serial, Date, Bill No, Bill Type, Patient
            for (int i = 0; i < 5; i++) {
                footerRow.createCell(colIndex++).setCellValue("");
            }

            // Net Total footer
            footerRow.createCell(colIndex++).setCellValue(addingBundle.getTotal());

            // Add conditional payment method totals (matching XHTML order)
            if (addingBundle.isHasCashTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCashValue());
            }
            if (addingBundle.isHasCardTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCardValue());
            }
            if (addingBundle.isHasCreditTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCreditValue());
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getStaffWelfareValue());
            }
            if (addingBundle.isHasVoucherTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getVoucherValue());
            }
            if (addingBundle.isHasIouTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getIouValue());
            }
            if (addingBundle.isHasAgentTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getAgentValue());
            }
            if (addingBundle.isHasChequeTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getChequeValue());
            }
            if (addingBundle.isHasSlipTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getSlipValue());
            }
            if (addingBundle.isHasEWalletTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getEwalletValue());
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientDepositValue());
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientPointsValue());
            }
            if (addingBundle.isHasOnCallTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getOnlineSettlementValue());
            }

        } else {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across multiple columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 10));
        }

        return startRow;
    }

    private int addDataToExcelForCreditCompanyPaymentOPReceive(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Create title row only if there is data
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create title row with bundle name
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());

            // Merge title across all columns (adjust column count as needed)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 18));

            // Create header row for Excel
            Row headerRow = dataSheet.createRow(startRow++);

            // Base columns that are always present (matching XHTML template)
            String[] baseHeaders = {"Serial", "Date & Time", "Bill No*", "Bill Type", "Net Total"};
            int colIndex = 0;

            // Add base headers
            for (String header : baseHeaders) {
                Cell cell = headerRow.createCell(colIndex++);
                cell.setCellValue(header);
            }

            // Add conditional headers based on bundle properties (matching XHTML order)
            if (addingBundle.isHasCashTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cash");
            }
            if (addingBundle.isHasCardTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Card");
            }
            if (addingBundle.isHasCreditTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Credit");
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Staff Welfare");
            }
            if (addingBundle.isHasVoucherTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Voucher");
            }
            if (addingBundle.isHasIouTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("IOU");
            }
            if (addingBundle.isHasAgentTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Agent");
            }
            if (addingBundle.isHasChequeTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cheque");
            }
            if (addingBundle.isHasSlipTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Slip");
            }
            if (addingBundle.isHasEWalletTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("eWallet");
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Deposit");
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Points");
            }
            if (addingBundle.isHasOnCallTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Online Settlement");
            }

            // Iterate through each row of the data and add to Excel
            int serialNumber = 1;
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                colIndex = 0;

                // Serial number
                excelRow.createCell(colIndex++).setCellValue(serialNumber++);

                // Date & Time
                if (row.getBill() != null && row.getBill().getCreatedAt() != null) {
                    Cell dateCell = excelRow.createCell(colIndex++);
                    dateCell.setCellValue(row.getBill().getCreatedAt());
                    CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
                    dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));
                    dateCell.setCellStyle(dateStyle);
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill No*
                if (row.getBill() != null && row.getBill().getDeptId() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getDeptId());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill Type
                if (row.getBill() != null && row.getBill().getBillTypeAtomic() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getBillTypeAtomic().toString());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Net Total
                if (row.getBill() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getNetTotal());
                } else {
                    excelRow.createCell(colIndex++).setCellValue(0.0);
                }

                // Add conditional payment method columns (matching XHTML order)
                if (addingBundle.isHasCashTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCashValue());
                }
                if (addingBundle.isHasCardTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCardValue());
                }
                if (addingBundle.isHasCreditTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCreditValue());
                }
                if (addingBundle.isHasStaffWelfareTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getStaffWelfareValue());
                }
                if (addingBundle.isHasVoucherTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getVoucherValue());
                }
                if (addingBundle.isHasIouTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getIouValue());
                }
                if (addingBundle.isHasAgentTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getAgentValue());
                }
                if (addingBundle.isHasChequeTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getChequeValue());
                }
                if (addingBundle.isHasSlipTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getSlipValue());
                }
                if (addingBundle.isHasEWalletTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getEwalletValue());
                }
                if (addingBundle.isHasPatientDepositTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientDepositValue());
                }
                if (addingBundle.isHasPatientPointsTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientPointsValue());
                }
                if (addingBundle.isHasOnCallTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getOnlineSettlementValue());
                }
            }

            // Add footer row with totals
            Row footerRow = dataSheet.createRow(startRow++);
            colIndex = 0;

            // Empty cells for Serial, Date, Bill No*, Bill Type
            for (int i = 0; i < 4; i++) {
                footerRow.createCell(colIndex++).setCellValue("");
            }

            // Net Total footer
            footerRow.createCell(colIndex++).setCellValue(addingBundle.getTotal());

            // Add conditional payment method totals (matching XHTML order)
            if (addingBundle.isHasCashTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCashValue());
            }
            if (addingBundle.isHasCardTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCardValue());
            }
            if (addingBundle.isHasCreditTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCreditValue());
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getStaffWelfareValue());
            }
            if (addingBundle.isHasVoucherTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getVoucherValue());
            }
            if (addingBundle.isHasIouTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getIouValue());
            }
            if (addingBundle.isHasAgentTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getAgentValue());
            }
            if (addingBundle.isHasChequeTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getChequeValue());
            }
            if (addingBundle.isHasSlipTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getSlipValue());
            }
            if (addingBundle.isHasEWalletTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getEwalletValue());
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientDepositValue());
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientPointsValue());
            }
            if (addingBundle.isHasOnCallTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getOnlineSettlementValue());
            }

        } else {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across multiple columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 10));
        }

        return startRow;
    }

    private int addDataToExcelForProfessionalPaymentsOPD(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Create title row only if there is data
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create title row with bundle name
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());

            // Merge title across all columns (adjust column count as needed)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 18));

            // Create header row for Excel
            Row headerRow = dataSheet.createRow(startRow++);

            // Base columns that are always present (matching XHTML template)
            String[] baseHeaders = {"Serial", "Date & Time", "Bill No", "Doctor", "Net Total"};
            int colIndex = 0;

            // Add base headers
            for (String header : baseHeaders) {
                Cell cell = headerRow.createCell(colIndex++);
                cell.setCellValue(header);
            }

            // Add conditional headers based on bundle properties (matching XHTML order)
            if (addingBundle.isHasCashTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cash");
            }
            if (addingBundle.isHasCardTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Card");
            }
            if (addingBundle.isHasCreditTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Credit");
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Staff Welfare");
            }
            if (addingBundle.isHasVoucherTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Voucher");
            }
            if (addingBundle.isHasIouTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("IOU");
            }
            if (addingBundle.isHasAgentTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Agent");
            }
            if (addingBundle.isHasChequeTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cheque");
            }
            if (addingBundle.isHasSlipTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Slip");
            }
            if (addingBundle.isHasEWalletTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("eWallet");
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Deposit");
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Points");
            }
            if (addingBundle.isHasOnCallTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Online Settlement");
            }

            // Iterate through each row of the data and add to Excel
            int serialNumber = 1;
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                colIndex = 0;

                // Serial number
                excelRow.createCell(colIndex++).setCellValue(serialNumber++);

                // Date & Time
                if (row.getBill() != null && row.getBill().getCreatedAt() != null) {
                    Cell dateCell = excelRow.createCell(colIndex++);
                    dateCell.setCellValue(row.getBill().getCreatedAt());
                    CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
                    dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));
                    dateCell.setCellStyle(dateStyle);
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill No
                if (row.getBill() != null && row.getBill().getDeptId() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getDeptId());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Doctor (instead of Patient, and instead of Bill Type which is hidden)
                if (row.getBill() != null && row.getBill().getStaff() != null &&
                        row.getBill().getStaff().getPerson() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getStaff().getPerson().getNameWithTitle());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Net Total
                if (row.getBill() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getNetTotal());
                } else {
                    excelRow.createCell(colIndex++).setCellValue(0.0);
                }

                // Add conditional payment method columns (matching XHTML order)
                if (addingBundle.isHasCashTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCashValue());
                }
                if (addingBundle.isHasCardTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCardValue());
                }
                if (addingBundle.isHasCreditTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCreditValue());
                }
                if (addingBundle.isHasStaffWelfareTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getStaffWelfareValue());
                }
                if (addingBundle.isHasVoucherTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getVoucherValue());
                }
                if (addingBundle.isHasIouTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getIouValue());
                }
                if (addingBundle.isHasAgentTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getAgentValue());
                }
                if (addingBundle.isHasChequeTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getChequeValue());
                }
                if (addingBundle.isHasSlipTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getSlipValue());
                }
                if (addingBundle.isHasEWalletTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getEwalletValue());
                }
                if (addingBundle.isHasPatientDepositTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientDepositValue());
                }
                if (addingBundle.isHasPatientPointsTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientPointsValue());
                }
                if (addingBundle.isHasOnCallTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getOnlineSettlementValue());
                }
            }

            // Add footer row with totals
            Row footerRow = dataSheet.createRow(startRow++);
            colIndex = 0;

            // Empty cells for Serial, Date, Bill No, Doctor
            for (int i = 0; i < 4; i++) {
                footerRow.createCell(colIndex++).setCellValue("");
            }

            // Net Total footer
            footerRow.createCell(colIndex++).setCellValue(addingBundle.getTotal());

            // Add conditional payment method totals (matching XHTML order)
            if (addingBundle.isHasCashTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCashValue());
            }
            if (addingBundle.isHasCardTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCardValue());
            }
            if (addingBundle.isHasCreditTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCreditValue());
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getStaffWelfareValue());
            }
            if (addingBundle.isHasVoucherTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getVoucherValue());
            }
            if (addingBundle.isHasIouTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getIouValue());
            }
            if (addingBundle.isHasAgentTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getAgentValue());
            }
            if (addingBundle.isHasChequeTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getChequeValue());
            }
            if (addingBundle.isHasSlipTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getSlipValue());
            }
            if (addingBundle.isHasEWalletTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getEwalletValue());
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientDepositValue());
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientPointsValue());
            }
            if (addingBundle.isHasOnCallTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getOnlineSettlementValue());
            }

        } else {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across multiple columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 10));
        }

        return startRow;
    }

    private int addDataToExcelForpharmacyServiceCancellations(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Create title row only if there is data
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create title row with name and total
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());
            Cell totalCell = titleRow.createCell(5); // Assuming 6th column is for total
            totalCell.setCellValue(addingBundle.getTotal()); // Assuming getTotal() returns formatted string

            // Merge title across all columns except the last (for total)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 4));

            // Create header row for Excel
            Row headerRow = dataSheet.createRow(startRow++);
            String[] columnHeaders = {
                    "Serial", "Date / Time", "Bill No", "Bill Type",
                    "Patient", "Net Total"
            };
            for (int i = 0; i < columnHeaders.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(columnHeaders[i]);
            }

            // Iterate through each row of the data and add to Excel
            int serialNumber = 1;


            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                String categoryOrItem = row.getCategory() != null ? row.getCategory().getName() : "";
                String itemName = row.getItem() != null ? row.getItem().getName() : "";

                // Serial number
                excelRow.createCell(0).setCellValue(serialNumber++);
                Cell dateCell = excelRow.createCell(1);
                dateCell.setCellValue(row.getBill().getCreatedAt());
                CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
                dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));
                dateCell.setCellStyle(dateStyle);
                excelRow.createCell(2).setCellValue(row.getBill().getInsId());
                excelRow.createCell(3).setCellValue(row.getBill().getBillTypeAtomic().toString());
                excelRow.createCell(4).setCellValue(row.getBill().getPatient().getPerson().getNameWithTitle());
                excelRow.createCell(5).setCellValue(row.getBill().getNetTotal());
            }
            // Add footer row with total (only for Net Total column)
            Row footerRow = dataSheet.createRow(startRow++);

            // Empty cells for Serial, Date, Bill No, Bill Type, Patient
            for (int i = 0; i < 5; i++) {
                footerRow.createCell(i).setCellValue("");
            }

            // Net Total footer
            footerRow.createCell(5).setCellValue(addingBundle.getTotal());


        } else {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across all columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 6));
        }

        return startRow;
    }

    private int addDataToExcelForopdServiceBilled(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Create title row only if there is data
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create title row with bundle name
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());

            // Merge title across all columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 18));

            // Create header row for Excel
            Row headerRow = dataSheet.createRow(startRow++);

            // Base columns that are always present
            String[] baseHeaders = {"Serial", "Date & Time", "Bill No", "Bill Type", "Patient", "Net Total"};
            int colIndex = 0;

            // Add base headers
            for (String header : baseHeaders) {
                Cell cell = headerRow.createCell(colIndex++);
                cell.setCellValue(header);
            }

            // Add conditional headers based on bundle properties
            if (addingBundle.isHasCashTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cash");
            }
            if (addingBundle.isHasCardTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Card");
            }
            if (addingBundle.isHasCreditTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Credit");
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Staff Welfare");
            }
            if (addingBundle.isHasVoucherTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Voucher");
            }
            if (addingBundle.isHasIouTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("IOU");
            }
            if (addingBundle.isHasAgentTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Agent");
            }
            if (addingBundle.isHasChequeTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Cheque");
            }
            if (addingBundle.isHasSlipTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Slip");
            }
            if (addingBundle.isHasEWalletTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("eWallet");
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Deposit");
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Patient Points");
            }
            if (addingBundle.isHasOnCallTransaction()) {
                headerRow.createCell(colIndex++).setCellValue("Online Settlement");
            }

            // Iterate through each row of the data and add to Excel
            int serialNumber = 1;
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                colIndex = 0;

                // Serial number
                excelRow.createCell(colIndex++).setCellValue(serialNumber++);

                // Date & Time
                if (row.getBill() != null && row.getBill().getCreatedAt() != null) {
                    Cell dateCell = excelRow.createCell(colIndex++);
                    dateCell.setCellValue(row.getBill().getCreatedAt());
                    CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
                    dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));
                    dateCell.setCellStyle(dateStyle);
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill No
                if (row.getBill() != null && row.getBill().getDeptId() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getDeptId());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Bill Type
                if (row.getBill() != null && row.getBill().getBillTypeAtomic() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getBillTypeAtomic().toString());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Patient
                if (row.getBill() != null && row.getBill().getPatient() != null &&
                        row.getBill().getPatient().getPerson() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getPatient().getPerson().getNameWithTitle());
                } else {
                    excelRow.createCell(colIndex++).setCellValue("");
                }

                // Net Total
                if (row.getBill() != null) {
                    excelRow.createCell(colIndex++).setCellValue(row.getBill().getNetTotal());
                } else {
                    excelRow.createCell(colIndex++).setCellValue(0.0);
                }

                // Add conditional payment method columns
                if (addingBundle.isHasCashTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCashValue());
                }
                if (addingBundle.isHasCardTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCardValue());
                }
                if (addingBundle.isHasCreditTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getCreditValue());
                }
                if (addingBundle.isHasStaffWelfareTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getStaffWelfareValue());
                }
                if (addingBundle.isHasVoucherTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getVoucherValue());
                }
                if (addingBundle.isHasIouTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getIouValue());
                }
                if (addingBundle.isHasAgentTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getAgentValue());
                }
                if (addingBundle.isHasChequeTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getChequeValue());
                }
                if (addingBundle.isHasSlipTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getSlipValue());
                }
                if (addingBundle.isHasEWalletTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getEwalletValue());
                }
                if (addingBundle.isHasPatientDepositTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientDepositValue());
                }
                if (addingBundle.isHasPatientPointsTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getPatientPointsValue());
                }
                if (addingBundle.isHasOnCallTransaction()) {
                    excelRow.createCell(colIndex++).setCellValue(row.getOnlineSettlementValue());
                }
            }

            // Add footer row with totals
            Row footerRow = dataSheet.createRow(startRow++);
            colIndex = 0;

            // Empty cells for Serial, Date, Bill No, Bill Type, Patient
            for (int i = 0; i < 5; i++) {
                footerRow.createCell(colIndex++).setCellValue("");
            }

            // Net Total footer
            footerRow.createCell(colIndex++).setCellValue(addingBundle.getTotal());

            // Add conditional payment method totals
            if (addingBundle.isHasCashTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCashValue());
            }
            if (addingBundle.isHasCardTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCardValue());
            }
            if (addingBundle.isHasCreditTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getCreditValue());
            }
            if (addingBundle.isHasStaffWelfareTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getStaffWelfareValue());
            }
            if (addingBundle.isHasVoucherTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getVoucherValue());
            }
            if (addingBundle.isHasIouTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getIouValue());
            }
            if (addingBundle.isHasAgentTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getAgentValue());
            }
            if (addingBundle.isHasChequeTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getChequeValue());
            }
            if (addingBundle.isHasSlipTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getSlipValue());
            }
            if (addingBundle.isHasEWalletTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getEwalletValue());
            }
            if (addingBundle.isHasPatientDepositTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientDepositValue());
            }
            if (addingBundle.isHasPatientPointsTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getPatientPointsValue());
            }
            if (addingBundle.isHasOnCallTransaction()) {
                footerRow.createCell(colIndex++).setCellValue(addingBundle.getOnlineSettlementValue());
            }

        } else {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across multiple columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 10));
        }

        return startRow;
    }

    private int addDataToExcelForNetCashPlusCreditBundle(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Row above for visual separation (mimicking <hr/>)
        Row upperSeparatorRow = dataSheet.createRow(startRow++);
        upperSeparatorRow.createCell(0).setCellValue(""); // Empty cell, you can optionally format it as a visual separator
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));

        // Create a title row for the report name and total
        Row titleRow = dataSheet.createRow(startRow++);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue(addingBundle.getName());  // Bundle name

        Cell totalCell = titleRow.createCell(5); // Total in the sixth column
        totalCell.setCellValue(addingBundle.getTotal());  // Total value
        // Merge cells for the title, leaving the last one for the total
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 4));

        // Row below for visual separation (mimicking <hr/>)
        Row lowerSeparatorRow = dataSheet.createRow(startRow++);
        lowerSeparatorRow.createCell(0).setCellValue(""); // Empty cell, can be formatted as a visual separator
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));

        // Adjust column widths to maintain uniform appearance
        for (int i = 0; i < 6; i++) {
            dataSheet.autoSizeColumn(i);
        }

        return startRow;
    }

    /**
     * Collection for the Day (collectionForTheDay).
     * Display: simple header bar with name and total, matching collectionForTheDay.xhtml
     */
    private int addDataToExcelForCollectionForTheDay(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        CellStyle numberStyle = dataSheet.getWorkbook().createCellStyle();
        numberStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("#,##0.00"));

        CellStyle boldStyle = dataSheet.getWorkbook().createCellStyle();
        org.apache.poi.ss.usermodel.Font boldFont = dataSheet.getWorkbook().createFont();
        boldFont.setBold(true);
        boldStyle.setFont(boldFont);

        CellStyle boldNumberStyle = dataSheet.getWorkbook().createCellStyle();
        boldNumberStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("#,##0.00"));
        boldNumberStyle.setFont(boldFont);

        Row row = dataSheet.createRow(startRow++);
        Cell nameCell = row.createCell(0);
        nameCell.setCellValue(addingBundle.getName());
        nameCell.setCellStyle(boldStyle);
        Cell valueCell = row.createCell(1);
        valueCell.setCellValue(addingBundle.getTotal());
        valueCell.setCellStyle(boldNumberStyle);

        return startRow;
    }

    private int addDataToExcelForDailyReturnNetCash(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        CellStyle boldStyle = dataSheet.getWorkbook().createCellStyle();
        org.apache.poi.ss.usermodel.Font boldFont = dataSheet.getWorkbook().createFont();
        boldFont.setBold(true);
        boldStyle.setFont(boldFont);

        CellStyle boldNumberStyle = dataSheet.getWorkbook().createCellStyle();
        boldNumberStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("#,##0.00"));
        boldNumberStyle.setFont(boldFont);

        // Separator row above
        dataSheet.createRow(startRow++);

        // Bold name + formatted total
        Row row = dataSheet.createRow(startRow++);
        Cell nameCell = row.createCell(0);
        nameCell.setCellValue(addingBundle.getName());
        nameCell.setCellStyle(boldStyle);
        Cell valueCell = row.createCell(1);
        valueCell.setCellValue(addingBundle.getTotal());
        valueCell.setCellStyle(boldNumberStyle);

        // Separator row below
        dataSheet.createRow(startRow++);

        return startRow;
    }

    private int addDataToExcelForTitleBundle(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Create number format style
        CellStyle numberStyle = dataSheet.getWorkbook().createCellStyle();
        CreationHelper createHelper = dataSheet.getWorkbook().getCreationHelper();
        numberStyle.setDataFormat(createHelper.createDataFormat().getFormat("#,##0.00"));

        // Create bold style for headers
        CellStyle boldStyle = dataSheet.getWorkbook().createCellStyle();
        org.apache.poi.ss.usermodel.Font boldFont = dataSheet.getWorkbook().createFont();
        boldFont.setBold(true);
        boldStyle.setFont(boldFont);

        // Row above for visual separation
        Row upperSeparatorRow = dataSheet.createRow(startRow++);
        upperSeparatorRow.createCell(0).setCellValue("");
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 1));

        // Header row: "Net Collection"
        Row headerRow = dataSheet.createRow(startRow++);
        Cell headerCell = headerRow.createCell(0);
        headerCell.setCellValue("Net Collection");
        headerCell.setCellStyle(boldStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 1));

        // Net Collection Total
        Row netCollectionRow = dataSheet.createRow(startRow++);
        netCollectionRow.createCell(0).setCellValue("Net Collection Total");
        Cell netCollectionValueCell = netCollectionRow.createCell(1);
        double netCollectionTotal = searchController.bundleCashierGrandTotal(addingBundle);
        netCollectionValueCell.setCellValue(netCollectionTotal);
        netCollectionValueCell.setCellStyle(numberStyle);

        // "Included in Collection Total" header
        Row includedHeaderRow = dataSheet.createRow(startRow++);
        Cell includedHeaderCell = includedHeaderRow.createCell(0);
        includedHeaderCell.setCellValue("Included in Collection Total");
        includedHeaderCell.setCellStyle(boldStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 1));

        // Calculate aggregated payment method values from all child bundles
        double cashTotal = 0, cardTotal = 0, creditTotal = 0, multipleTotal = 0, staffTotal = 0;
        double staffWelfareTotal = 0, voucherTotal = 0, iouTotal = 0, agentTotal = 0, chequeTotal = 0;
        double slipTotal = 0, ewalletTotal = 0, patientPointsTotal = 0, onlineSettlementTotal = 0;

        if (addingBundle.getBundles() != null && !addingBundle.getBundles().isEmpty()) {
            for (ReportTemplateRowBundle childBundle : addingBundle.getBundles()) {
                cashTotal += childBundle.getCashValue();
                cardTotal += childBundle.getCardValue();
                creditTotal += childBundle.getCreditValue();
                multipleTotal += childBundle.getMultiplePaymentMethodsValue();
                staffTotal += childBundle.getStaffValue();
                staffWelfareTotal += childBundle.getStaffWelfareValue();
                voucherTotal += childBundle.getVoucherValue();
                iouTotal += childBundle.getIouValue();
                agentTotal += childBundle.getAgentValue();
                chequeTotal += childBundle.getChequeValue();
                slipTotal += childBundle.getSlipValue();
                ewalletTotal += childBundle.getEWalletValue();
                patientPointsTotal += childBundle.getPatientPointsValue();
                onlineSettlementTotal += childBundle.getOnlineSettlementValue();
            }
        }

        // Add payment methods included in collection (only if non-zero)
        if (cashTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Cash");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(cashTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (cardTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Credit Card");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(cardTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (creditTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Credit");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(creditTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (multipleTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Multiple Payment Methods");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(multipleTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (staffTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Staff");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(staffTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (staffWelfareTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Staff Welfare");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(staffWelfareTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (voucherTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Voucher");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(voucherTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (iouTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("IOU");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(iouTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (agentTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Agent");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(agentTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (chequeTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Cheque");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(chequeTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (slipTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Slip");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(slipTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (ewalletTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("eWallet");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(ewalletTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (patientPointsTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Patient Points");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(patientPointsTotal);
            valueCell.setCellStyle(numberStyle);
        }
        if (onlineSettlementTotal != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Online Settlement");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(onlineSettlementTotal);
            valueCell.setCellStyle(numberStyle);
        }

        // Collection Total
        Row collectionTotalRow = dataSheet.createRow(startRow++);
        Cell collectionTotalLabelCell = collectionTotalRow.createCell(0);
        collectionTotalLabelCell.setCellValue("Collection Total");
        collectionTotalLabelCell.setCellStyle(boldStyle);
        Cell collectionTotalValueCell = collectionTotalRow.createCell(1);
        double collectionTotal = searchController.bundleCashierCollectionTotal(addingBundle);
        collectionTotalValueCell.setCellValue(collectionTotal);
        collectionTotalValueCell.setCellStyle(numberStyle);

        // "Not Included in Collection Total" header
        Row excludedHeaderRow = dataSheet.createRow(startRow++);
        Cell excludedHeaderCell = excludedHeaderRow.createCell(0);
        excludedHeaderCell.setCellValue("Not Included in Collection Total");
        excludedHeaderCell.setCellStyle(boldStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 1));

        // Add payment methods excluded from collection
        if (addingBundle.getPatientDepositValue() != 0) {
            Row row = dataSheet.createRow(startRow++);
            row.createCell(0).setCellValue("Patient Deposit");
            Cell valueCell = row.createCell(1);
            valueCell.setCellValue(addingBundle.getPatientDepositValue());
            valueCell.setCellStyle(numberStyle);
        }

        // Total NOT included in Collection Total
        Row excludedTotalRow = dataSheet.createRow(startRow++);
        Cell excludedTotalLabelCell = excludedTotalRow.createCell(0);
        excludedTotalLabelCell.setCellValue("Total NOT included in Collection Total");
        excludedTotalLabelCell.setCellStyle(boldStyle);
        Cell excludedTotalValueCell = excludedTotalRow.createCell(1);
        double excludedTotal = searchController.bundleCashierExcludedTotal(addingBundle);
        excludedTotalValueCell.setCellValue(excludedTotal);
        excludedTotalValueCell.setCellStyle(numberStyle);

        // Grand Total
        Row grandTotalRow = dataSheet.createRow(startRow++);
        Cell grandTotalLabelCell = grandTotalRow.createCell(0);
        grandTotalLabelCell.setCellValue("Grand Total");
        grandTotalLabelCell.setCellStyle(boldStyle);
        Cell grandTotalValueCell = grandTotalRow.createCell(1);
        double grandTotal = searchController.bundleCashierGrandTotal(addingBundle);
        grandTotalValueCell.setCellValue(grandTotal);
        grandTotalValueCell.setCellStyle(numberStyle);

        // Row below for visual separation
        Row lowerSeparatorRow = dataSheet.createRow(startRow++);
        lowerSeparatorRow.createCell(0).setCellValue("");
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 1));

        // Adjust column widths
        dataSheet.autoSizeColumn(0);
        dataSheet.autoSizeColumn(1);

        return startRow;
    }

    private int addDataToExcelForCreditCards(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across all columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 6));
        } else {
            // Create a title row for the report name and total
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());
            Cell totalCell = titleRow.createCell(6); // Total is in the seventh column
            totalCell.setCellValue(addingBundle.getTotal());

            // Merge title across all columns except the last (for total)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));

            // Create header row for Excel only when there is data
            Row headerRow = dataSheet.createRow(startRow++);
            String[] columnHeaders = {"Bill No", "Bill Class", "Bill Type", "Card Ref. Number", "Bank", "Reference Bill", "Fee"};
            for (int i = 0; i < columnHeaders.length; i++) {
                Cell headerCell = headerRow.createCell(i);
                headerCell.setCellValue(columnHeaders[i]);
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                // First column: Bill No
                Cell billNoCell = excelRow.createCell(0);
                billNoCell.setCellValue(row.getPayment() != null && row.getPayment().getBill() != null ? row.getPayment().getBill().getDeptId() : "N/A");

                // Second column: Bill Class
                Cell billClassCell = excelRow.createCell(1);
                billClassCell.setCellValue(row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getBillClassType() != null ? row.getPayment().getBill().getBillClassType().toString() : "N/A");

                // Third column: Bill Type
                Cell billTypeCell = excelRow.createCell(2);
                billTypeCell.setCellValue(row.getPayment() != null && row.getPayment().getBill() != null ? row.getPayment().getBill().getCreatedAt().toString() : "N/A");  // Assuming createdAt is a date

                // Fourth column: Card Ref. Number
                Cell cardRefCell = excelRow.createCell(3);
                cardRefCell.setCellValue(row.getPayment() != null ? row.getPayment().getCreditCardRefNo() : "N/A");

                // Fifth column: Bank
                Cell bankCell = excelRow.createCell(4);
                bankCell.setCellValue(row.getPayment() != null && row.getPayment().getBank() != null ? row.getPayment().getBank().getName() : "N/A");

                // Sixth column: Reference Bill
                Cell refBillCell = excelRow.createCell(5);
                refBillCell.setCellValue(row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getBackwardReferenceBill() != null ? row.getPayment().getBill().getBackwardReferenceBill().getDeptId() : "N/A");

                // Seventh column: Fee
                Cell feeCell = excelRow.createCell(6);
                feeCell.setCellValue(row.getPayment() != null ? row.getPayment().getPaidValue() : 0.0);
                CellStyle feeStyle = dataSheet.getWorkbook().createCellStyle();
                CreationHelper createHelper = dataSheet.getWorkbook().getCreationHelper();
                feeStyle.setDataFormat(createHelper.createDataFormat().getFormat("#,##0.00"));
                feeCell.setCellStyle(feeStyle);
            }
        }

        // Adjust column widths to fit the content
        for (int i = 0; i < 7; i++) {
            dataSheet.autoSizeColumn(i);
        }

        return startRow;
    }

    /**
     * Cheque Payments (paymentReportCheque).
     * Display: Bill No | Date & Time | Patient | Cheque No | Cheque Date | Bank | Cheque Value
     */
    private int addDataToExcelForChequePayments(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        CellStyle numberStyle = dataSheet.getWorkbook().createCellStyle();
        numberStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("#,##0.00"));

        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 6));
        } else {
            Row titleRow = dataSheet.createRow(startRow++);
            titleRow.createCell(0).setCellValue(addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));
            Cell totalCell = titleRow.createCell(6);
            totalCell.setCellValue(addingBundle.getTotal());
            totalCell.setCellStyle(numberStyle);

            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Bill No", "Date & Time", "Patient", "Cheque No", "Cheque Date", "Bank", "Cheque Value"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            CellStyle dateTimeStyle = dataSheet.getWorkbook().createCellStyle();
            dateTimeStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));
            CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
            dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd"));

            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                excelRow.createCell(0).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "");

                Cell dtCell = excelRow.createCell(1);
                if (row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getCreatedAt() != null) {
                    dtCell.setCellValue(row.getPayment().getBill().getCreatedAt());
                    dtCell.setCellStyle(dateTimeStyle);
                }

                excelRow.createCell(2).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "");

                excelRow.createCell(3).setCellValue(
                        row.getPayment() != null && row.getPayment().getReferenceNo() != null
                                ? row.getPayment().getReferenceNo() : "");

                Cell chqDateCell = excelRow.createCell(4);
                if (row.getPayment() != null && row.getPayment().getChequeDate() != null) {
                    chqDateCell.setCellValue(row.getPayment().getChequeDate());
                    chqDateCell.setCellStyle(dateStyle);
                }

                excelRow.createCell(5).setCellValue(
                        row.getPayment() != null && row.getPayment().getBank() != null
                                ? row.getPayment().getBank().getName() : "");

                Cell valueCell = excelRow.createCell(6);
                if (row.getPayment() != null) {
                    valueCell.setCellValue(row.getPayment().getPaidValue());
                }
                valueCell.setCellStyle(numberStyle);
            }
        }

        return startRow;
    }

    /**
     * E-Wallet Payments (paymentReportEwallet).
     * Display: Bill No | Date & Time | Patient | eWallet Provider | Transaction Ref | eWallet Value
     */
    private int addDataToExcelForEwalletPayments(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        CellStyle numberStyle = dataSheet.getWorkbook().createCellStyle();
        numberStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("#,##0.00"));

        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));
        } else {
            Row titleRow = dataSheet.createRow(startRow++);
            titleRow.createCell(0).setCellValue(addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 4));
            Cell totalCell = titleRow.createCell(5);
            totalCell.setCellValue(addingBundle.getTotal());
            totalCell.setCellStyle(numberStyle);

            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Bill No", "Date & Time", "Patient", "eWallet Provider", "Transaction Ref", "eWallet Value"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            CellStyle dateTimeStyle = dataSheet.getWorkbook().createCellStyle();
            dateTimeStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));

            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                excelRow.createCell(0).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "");

                Cell dtCell = excelRow.createCell(1);
                if (row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getCreatedAt() != null) {
                    dtCell.setCellValue(row.getPayment().getBill().getCreatedAt());
                    dtCell.setCellStyle(dateTimeStyle);
                }

                excelRow.createCell(2).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "");

                excelRow.createCell(3).setCellValue(
                        row.getPayment() != null && row.getPayment().getBank() != null
                                ? row.getPayment().getBank().getName() : "");

                excelRow.createCell(4).setCellValue(
                        row.getPayment() != null && row.getPayment().getReferenceNo() != null
                                ? row.getPayment().getReferenceNo() : "");

                Cell valueCell = excelRow.createCell(5);
                if (row.getPayment() != null) {
                    valueCell.setCellValue(row.getPayment().getPaidValue());
                }
                valueCell.setCellStyle(numberStyle);
            }
        }

        return startRow;
    }

    /**
     * Slip Payments (paymentReportSlip).
     * Display: Bill No | Date & Time | Patient | Slip Number | Bank/Institution | Fee
     */
    private int addDataToExcelForSlipPayments(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        CellStyle numberStyle = dataSheet.getWorkbook().createCellStyle();
        numberStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("#,##0.00"));

        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));
        } else {
            Row titleRow = dataSheet.createRow(startRow++);
            titleRow.createCell(0).setCellValue(addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 4));
            Cell totalCell = titleRow.createCell(5);
            totalCell.setCellValue(addingBundle.getTotal());
            totalCell.setCellStyle(numberStyle);

            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Bill No", "Date & Time", "Patient", "Slip Number", "Bank/Institution", "Fee"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            CellStyle dateTimeStyle = dataSheet.getWorkbook().createCellStyle();
            dateTimeStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));

            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                excelRow.createCell(0).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "");

                Cell dtCell = excelRow.createCell(1);
                if (row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getCreatedAt() != null) {
                    dtCell.setCellValue(row.getPayment().getBill().getCreatedAt());
                    dtCell.setCellStyle(dateTimeStyle);
                }

                excelRow.createCell(2).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "");

                excelRow.createCell(3).setCellValue(
                        row.getPayment() != null && row.getPayment().getReferenceNo() != null
                                ? row.getPayment().getReferenceNo() : "");

                excelRow.createCell(4).setCellValue(
                        row.getPayment() != null && row.getPayment().getBank() != null
                                ? row.getPayment().getBank().getName() : "");

                Cell valueCell = excelRow.createCell(5);
                if (row.getPayment() != null) {
                    valueCell.setCellValue(row.getPayment().getPaidValue());
                }
                valueCell.setCellStyle(numberStyle);
            }
        }

        return startRow;
    }

    private int addDataToExcelForProfessionalPayments(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across all columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 2));
        } else {
            // Create a title row for the report name and total
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());
            Cell totalCell = titleRow.createCell(2); // Total is in the third column
            totalCell.setCellValue(addingBundle.getTotal());

            // Merge title across all columns except the last (for total)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 1));

            // Create header row for Excel only when there is data
            Row headerRow = dataSheet.createRow(startRow++);
            String[] columnHeaders = {"Bill No", "Professional", "Fee"};
            for (int i = 0; i < columnHeaders.length; i++) {
                Cell headerCell = headerRow.createCell(i);
                headerCell.setCellValue(columnHeaders[i]);
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                // First column: Bill No
                Cell billNoCell = excelRow.createCell(0);
                billNoCell.setCellValue(row.getBill() != null ? row.getBill().getDeptId() : "N/A");

                // Second column: Professional
                Cell professionalCell = excelRow.createCell(1);
                professionalCell.setCellValue(row.getBill() != null && row.getBill().getStaff() != null && row.getBill().getStaff().getPerson() != null ? row.getBill().getStaff().getPerson().getNameWithTitle() : "N/A");

                // Third column: Fee
                Cell feeCell = excelRow.createCell(2);
                feeCell.setCellValue(row.getBill() != null ? row.getBill().getNetTotal() : 0.0);
                CellStyle feeStyle = dataSheet.getWorkbook().createCellStyle();
                CreationHelper createHelper = dataSheet.getWorkbook().getCreationHelper();
                feeStyle.setDataFormat(createHelper.createDataFormat().getFormat("#,##0.00"));
                feeCell.setCellStyle(feeStyle);
            }
        }

        // Adjust column widths to fit the content
        for (int i = 0; i < 3; i++) {
            dataSheet.autoSizeColumn(i);
        }

        return startRow;
    }

    private int addDataToExcelForPettyCashPayments(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across all columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));
        } else {
            // Create a title row for the report name and total
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());
            Cell totalCell = titleRow.createCell(5); // Total is in the sixth column
            totalCell.setCellValue(addingBundle.getTotal());

            // Merge title across all columns except the last (for total)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 4));

            // Create header row for Excel only when there is data
            Row headerRow = dataSheet.createRow(startRow++);
            String[] columnHeaders = {"Bill No", "Bill Type", "Fee", "Reference Bills"};
            for (int i = 0; i < columnHeaders.length; i++) {
                Cell headerCell = headerRow.createCell(i);
                headerCell.setCellValue(columnHeaders[i]);
            }
            // Merge columns for Reference Bills
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 3, 5));

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                // First column: Bill No
                Cell billNoCell = excelRow.createCell(0);
                billNoCell.setCellValue(row.getBill() != null ? row.getBill().getDeptId() : "N/A");

                // Second column: Bill Type
                Cell billTypeCell = excelRow.createCell(1);
                billTypeCell.setCellValue(row.getBill() != null ? row.getBill().getBillTypeAtomic().getLabel() : "N/A");

                // Third column: Fee
                Cell feeCell = excelRow.createCell(2);
                feeCell.setCellValue(row.getBill() != null ? row.getBill().getNetTotal() : 0.0);
                CellStyle feeStyle = dataSheet.getWorkbook().createCellStyle();
                CreationHelper createHelper = dataSheet.getWorkbook().getCreationHelper();
                feeStyle.setDataFormat(createHelper.createDataFormat().getFormat("#,##0.00"));
                feeCell.setCellStyle(feeStyle);

                // Fourth to sixth columns: Reference Bills
                Cell refBillCell = excelRow.createCell(3);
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
                refBillCell.setCellValue(refBills);
                excelRow.createCell(4); // For merged cell handling
                excelRow.createCell(5); // For merged cell handling
            }
            // Merge cells for Reference Bills in each data row
            for (int row = startRow - addingBundle.getReportTemplateRows().size(); row < startRow; row++) {
                dataSheet.addMergedRegion(new CellRangeAddress(row, row, 3, 5));
            }
        }

        // Adjust column widths to fit the content
        for (int i = 0; i < 6; i++) {
            dataSheet.autoSizeColumn(i);
        }

        return startRow;
    }

    private int addDataToExcelForPatientDeposits(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across all columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 3));
        } else {
            // Create a title row for the report name and total
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());
            Cell totalCell = titleRow.createCell(3); // Total is in the fourth column
            totalCell.setCellValue(addingBundle.getTotal());

            // Merge title across all columns except the last (for total)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 2));

            // Create header row for Excel only when there is data
            Row headerRow = dataSheet.createRow(startRow++);
            String[] columnHeaders = {"Bill No", "Patient", "Payment Method", "Value"};
            for (int i = 0; i < columnHeaders.length; i++) {
                Cell headerCell = headerRow.createCell(i);
                headerCell.setCellValue(columnHeaders[i]);
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                // First column: Bill No
                Cell billNoCell = excelRow.createCell(0);
                billNoCell.setCellValue(row.getBill() != null ? row.getBill().getDeptId() : "N/A");

                // Second column: Patient
                Cell patientCell = excelRow.createCell(1);
                patientCell.setCellValue(row.getBill() != null && row.getBill().getPatient() != null && row.getBill().getPatient().getPerson() != null ? row.getBill().getPatient().getPerson().getNameWithTitle() : "N/A");

                // Third column: Payment Method
                Cell paymentMethodCell = excelRow.createCell(2);
                paymentMethodCell.setCellValue(row.getBill() != null && row.getBill().getPaymentMethod() != null ? row.getBill().getPaymentMethod().getLabel() : "N/A");

                // Fourth column: Value, formatted as a number
                Cell valueCell = excelRow.createCell(3);
                valueCell.setCellValue(row.getBill() != null ? row.getBill().getNetTotal() : 0.0);
                CellStyle cellStyle = dataSheet.getWorkbook().createCellStyle();
                CreationHelper createHelper = dataSheet.getWorkbook().getCreationHelper();
                cellStyle.setDataFormat(createHelper.createDataFormat().getFormat("#,##0.00"));
                valueCell.setCellStyle(cellStyle);
            }
        }

        // Adjust column widths to fit the content
        for (int i = 0; i < 4; i++) {
            dataSheet.autoSizeColumn(i);
        }

        return startRow;
    }

    /**
     * Summary-only bundle (e.g., Patient Deposit Receipts Summary, Carried Out Patient Deposit).
     * Display: Name | Total (single row, no detail rows)
     */
    private int addDataToExcelForSummaryOnlyBundle(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        CellStyle numberStyle = dataSheet.getWorkbook().createCellStyle();
        numberStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("#,##0.00"));

        Row row = dataSheet.createRow(startRow++);
        row.createCell(0).setCellValue(addingBundle.getName());
        Cell valueCell = row.createCell(1);
        valueCell.setCellValue(addingBundle.getTotal());
        valueCell.setCellStyle(numberStyle);

        return startRow;
    }

    /**
     * Patient Deposit Utilization (patientDepositUtilizationSummary).
     * Display: Bill No | Date & Time | Patient | Bill Type | Value
     * Data comes from row.payment.bill
     */
    private int addDataToExcelForPatientDepositUtilization(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        CellStyle numberStyle = dataSheet.getWorkbook().createCellStyle();
        numberStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("#,##0.00"));
        // Create the date style one time and use it for all rows.
        CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
        dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));

        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 4));
        } else {
            // Title row with name and total
            Row titleRow = dataSheet.createRow(startRow++);
            titleRow.createCell(0).setCellValue(addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 3));
            Cell totalCell = titleRow.createCell(4);
            totalCell.setCellValue(addingBundle.getTotal());
            totalCell.setCellStyle(numberStyle);

            // Header row
            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Bill No", "Date & Time", "Patient", "Bill Type", "Value"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            // Data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                // Bill No
                excelRow.createCell(0).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "");

                // Date & Time
                Cell dateCell = excelRow.createCell(1);
                if (row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getCreatedAt() != null) {
                    dateCell.setCellValue(row.getPayment().getBill().getCreatedAt());
                    dateCell.setCellStyle(dateStyle);
                }

                // Patient
                excelRow.createCell(2).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "");

                // Bill Type
                excelRow.createCell(3).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getBillTypeAtomic() != null
                                ? row.getPayment().getBill().getBillTypeAtomic().getLabel() : "");

                // Value
                Cell valueCell = excelRow.createCell(4);
                if (row.getPayment() != null) {
                    valueCell.setCellValue(row.getPayment().getPaidValue());
                }
                valueCell.setCellStyle(numberStyle);
            }
        }

        return startRow;
    }

    /**
     * OPD/Pharmacy Patient Deposit Payments (opdPatientDepositPayments, pharmacyPatientDepositPayments).
     * Display: Bill No | Date & Time | Patient | Department | Value
     */
    private int addDataToExcelForOpdPatientDepositPayments(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        CellStyle numberStyle = dataSheet.getWorkbook().createCellStyle();
        numberStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("#,##0.00"));
        // Create the date style one time and use it for all rows.
        CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
        dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));

        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 4));
        } else {
            Row titleRow = dataSheet.createRow(startRow++);
            titleRow.createCell(0).setCellValue(addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 3));
            Cell totalCell = titleRow.createCell(4);
            totalCell.setCellValue(addingBundle.getTotal());
            totalCell.setCellStyle(numberStyle);

            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Bill No", "Date & Time", "Patient", "Department", "Value"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                excelRow.createCell(0).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "");

                Cell dateCell = excelRow.createCell(1);
                if (row.getPayment() != null && row.getPayment().getCreatedAt() != null) {
                    dateCell.setCellValue(row.getPayment().getCreatedAt());
                    dateCell.setCellStyle(dateStyle);
                }

                excelRow.createCell(2).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "");

                excelRow.createCell(3).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getDepartment() != null
                                ? row.getPayment().getBill().getDepartment().getName() : "");

                Cell valueCell = excelRow.createCell(4);
                if (row.getPayment() != null) {
                    valueCell.setCellValue(row.getPayment().getPaidValue());
                }
                valueCell.setCellStyle(numberStyle);
            }
        }

        return startRow;
    }

    /**
     * Inward Patient Deposit Payments (inwardPatientDepositPayments).
     * Display: Bill No | BHT | Date & Time | Patient | Department | Value
     */
    private int addDataToExcelForInwardPatientDepositPayments(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        CellStyle numberStyle = dataSheet.getWorkbook().createCellStyle();
        numberStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("#,##0.00"));
        // Create the date style one time and use it for all rows.
        CellStyle dateStyle = dataSheet.getWorkbook().createCellStyle();
        dateStyle.setDataFormat(dataSheet.getWorkbook().getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));

        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));
        } else {
            Row titleRow = dataSheet.createRow(startRow++);
            titleRow.createCell(0).setCellValue(addingBundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 4));
            Cell totalCell = titleRow.createCell(5);
            totalCell.setCellValue(addingBundle.getTotal());
            totalCell.setCellStyle(numberStyle);

            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Bill No", "BHT", "Date & Time", "Patient", "Department", "Value"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                excelRow.createCell(0).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null && row.getPayment().getBill().getDeptId() != null
                                ? row.getPayment().getBill().getDeptId() : "");

                excelRow.createCell(1).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatientEncounter() != null
                                && row.getPayment().getBill().getPatientEncounter().getBhtNo() != null
                                ? row.getPayment().getBill().getPatientEncounter().getBhtNo() : "");

                Cell dateCell = excelRow.createCell(2);
                if (row.getPayment() != null && row.getPayment().getCreatedAt() != null) {
                    dateCell.setCellValue(row.getPayment().getCreatedAt());
                    dateCell.setCellStyle(dateStyle);
                }

                excelRow.createCell(3).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getPatient() != null
                                && row.getPayment().getBill().getPatient().getPerson() != null
                                ? row.getPayment().getBill().getPatient().getPerson().getName() : "");

                excelRow.createCell(4).setCellValue(
                        row.getPayment() != null && row.getPayment().getBill() != null
                                && row.getPayment().getBill().getDepartment() != null
                                ? row.getPayment().getBill().getDepartment().getName() : "");

                Cell valueCell = excelRow.createCell(5);
                if (row.getPayment() != null) {
                    valueCell.setCellValue(row.getPayment().getPaidValue());
                }
                valueCell.setCellStyle(numberStyle);
            }
        }

        return startRow;
    }

    private int addDataToExcelForCompanyCollection(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across all columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 3));
        } else {
            // Create a title row for the report name and total
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());
            Cell totalCell = titleRow.createCell(3); // Total is in the fourth column
            totalCell.setCellValue(addingBundle.getTotal());

            // Merge title across all columns except the last (for total)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 2));

            // Create header row for Excel only when there is data
            Row headerRow = dataSheet.createRow(startRow++);
            String[] columnHeaders = {"Bill No", "Company", "Payment Method", "Value"};
            for (int i = 0; i < columnHeaders.length; i++) {
                Cell headerCell = headerRow.createCell(i);
                headerCell.setCellValue(columnHeaders[i]);
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                // First column: Bill No
                Cell billNoCell = excelRow.createCell(0);
                billNoCell.setCellValue(row.getBill() != null ? row.getBill().getDeptId() : "Not availbale");

                // Second column: Company
                Cell companyCell = excelRow.createCell(1);
                companyCell.setCellValue(row.getBill() != null && row.getBill().getFromInstitution() != null ? row.getBill().getFromInstitution().getName() : "Not availbale");

                // Third column: Payment Method
                Cell paymentMethodCell = excelRow.createCell(2);
                paymentMethodCell.setCellValue(row.getBill() != null && row.getBill().getPaymentMethod() != null ? row.getBill().getPaymentMethod().getLabel() : "Not availbale");

                // Fourth column: Value, formatted as a number
                Cell valueCell = excelRow.createCell(3);
                valueCell.setCellValue(row.getBill() != null ? row.getBill().getNetTotal() : 0.0);
                CellStyle cellStyle = dataSheet.getWorkbook().createCellStyle();
                CreationHelper createHelper = dataSheet.getWorkbook().getCreationHelper();
                cellStyle.setDataFormat(createHelper.createDataFormat().getFormat("#,##0.00"));
                valueCell.setCellStyle(cellStyle);
            }
        }

        // Adjust column widths to fit the content
        for (int i = 0; i < 4; i++) {
            dataSheet.autoSizeColumn(i);
        }

        return startRow;
    }

    private int addDataToExcelForCcDeposits(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across all columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 4));
        } else {
            // Create a title row for the report name and total
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());
            Cell totalCell = titleRow.createCell(4); // Total is in the fifth column
            totalCell.setCellValue(addingBundle.getTotal());

            // Merge title across all columns except the last (for total)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 3));

            // Create header row for Excel only when there is data
            Row headerRow = dataSheet.createRow(startRow++);
            String[] columnHeaders = {"Bill No", "Collecting Centre Name", "Collecting Centre Code", "Reference Bill", "Fee"};
            for (int i = 0; i < columnHeaders.length; i++) {
                Cell headerCell = headerRow.createCell(i);
                headerCell.setCellValue(columnHeaders[i]);
            }

            // Populate data rows
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);

                // First column: Bill No
                Cell billNoCell = excelRow.createCell(0);
                billNoCell.setCellValue(row.getBill() != null ? row.getBill().getDeptId() : "Not availbale");

                // Second column: Collecting Centre Name
                Cell ccNameCell = excelRow.createCell(1);
                ccNameCell.setCellValue(row.getBill() != null && row.getBill().getFromInstitution() != null ? row.getBill().getFromInstitution().getName() : "Not availbale");

                // Third column: Collecting Centre Code
                Cell ccCodeCell = excelRow.createCell(2);
                ccCodeCell.setCellValue(row.getBill() != null && row.getBill().getFromInstitution() != null ? row.getBill().getFromInstitution().getCode() : "Not availbale");

                // Fourth column: Reference Bill
                Cell refBillCell = excelRow.createCell(3);
                if (row.getBill() != null) {
                    // Concatenating all possible reference bills into a single cell
                    String refBills = Stream.of(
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
                    refBillCell.setCellValue(refBills);
                } else {
                    refBillCell.setCellValue("Not availbale");
                }

                // Fifth column: Fee
                Cell feeCell = excelRow.createCell(4);
                feeCell.setCellValue(row.getBill() != null ? row.getBill().getNetTotal() : 0.0);
                CellStyle cellStyle = dataSheet.getWorkbook().createCellStyle();
                CreationHelper createHelper = dataSheet.getWorkbook().getCreationHelper();
                cellStyle.setDataFormat(createHelper.createDataFormat().getFormat("#,##0.00"));
                feeCell.setCellStyle(cellStyle);
            }
        }

        // Adjust column widths to fit the content
        for (int i = 0; i < 5; i++) {
            dataSheet.autoSizeColumn(i);
        }

        return startRow;
    }

    private int addDataToExcelForDepartmentCollection(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Check if there are any data rows
        if (addingBundle.getReportTemplateRows() == null || addingBundle.getReportTemplateRows().isEmpty()) {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Pharmacy Collection");
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));
            return startRow;
        }

        // Create number format style
        CellStyle numberStyle = dataSheet.getWorkbook().createCellStyle();
        CreationHelper createHelper = dataSheet.getWorkbook().getCreationHelper();
        numberStyle.setDataFormat(createHelper.createDataFormat().getFormat("#,##0.00"));

        // Create title row with bundle name
        Row titleRow = dataSheet.createRow(startRow++);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue(addingBundle.getName());

        // Build dynamic column list based on which payment methods have values
        java.util.List<String> columns = new java.util.ArrayList<>();
        columns.add("Department");

        if (addingBundle.getCashValue() != 0) columns.add("Cash");
        if (addingBundle.getCardValue() != 0) columns.add("Card");
        if (addingBundle.getMultiplePaymentMethodsValue() != 0) columns.add("Multiple");
        if (addingBundle.getStaffValue() != 0) columns.add("Staff");
        if (addingBundle.getCreditValue() != 0) columns.add("Credit");
        if (addingBundle.getStaffWelfareValue() != 0) columns.add("Staff Welfare");
        if (addingBundle.getVoucherValue() != 0) columns.add("Voucher");
        if (addingBundle.getIouValue() != 0) columns.add("IOU");
        if (addingBundle.getAgentValue() != 0) columns.add("Agent");
        if (addingBundle.getChequeValue() != 0) columns.add("Cheque");
        if (addingBundle.getSlipValue() != 0) columns.add("Slip");
        if (addingBundle.getEWalletValue() != 0) columns.add("eWallet");
        if (addingBundle.getPatientDepositValue() != 0) columns.add("Patient Deposit");
        if (addingBundle.getPatientPointsValue() != 0) columns.add("Patient Points");
        if (addingBundle.getOnlineSettlementValue() != 0) columns.add("Online Settlement");

        columns.add("Grand Total");
        columns.add("Collection Total");
        columns.add("Total NOT included in Collection Total");

        // Create header row
        Row headerRow = dataSheet.createRow(startRow++);
        for (int i = 0; i < columns.size(); i++) {
            Cell headerCell = headerRow.createCell(i);
            headerCell.setCellValue(columns.get(i));
        }

        // Populate data rows
        for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
            Row excelRow = dataSheet.createRow(startRow++);
            int colIndex = 0;

            // Department
            excelRow.createCell(colIndex++).setCellValue(
                row.getDepartment() != null ? row.getDepartment().getName() : "Not available"
            );

            // Dynamic payment method columns
            if (addingBundle.getCashValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getCashValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getCardValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getCardValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getMultiplePaymentMethodsValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getMultiplePaymentMethodsValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getStaffValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getStaffValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getCreditValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getCreditValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getStaffWelfareValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getStaffWelfareValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getVoucherValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getVoucherValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getIouValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getIouValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getAgentValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getAgentValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getChequeValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getChequeValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getSlipValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getSlipValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getEWalletValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getEwalletValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getPatientDepositValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getPatientDepositValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getPatientPointsValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getPatientPointsValue());
                cell.setCellStyle(numberStyle);
            }
            if (addingBundle.getOnlineSettlementValue() != 0) {
                Cell cell = excelRow.createCell(colIndex++);
                cell.setCellValue(row.getOnlineSettlementValue());
                cell.setCellStyle(numberStyle);
            }

            // Always include these columns
            Cell grandTotalCell = excelRow.createCell(colIndex++);
            grandTotalCell.setCellValue(row.getCashierGrandTotal());
            grandTotalCell.setCellStyle(numberStyle);

            Cell collectionTotalCell = excelRow.createCell(colIndex++);
            collectionTotalCell.setCellValue(row.getCashierCollectionTotal());
            collectionTotalCell.setCellStyle(numberStyle);

            Cell excludedTotalCell = excelRow.createCell(colIndex++);
            excludedTotalCell.setCellValue(row.getCashierExcludedTotal());
            excludedTotalCell.setCellStyle(numberStyle);
        }

        // Add footer row with totals
        Row footerRow = dataSheet.createRow(startRow++);
        int colIndex = 0;

        footerRow.createCell(colIndex++).setCellValue(""); // Empty for Department column

        // Dynamic payment method totals
        if (addingBundle.getCashValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getCashValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getCardValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getCardValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getMultiplePaymentMethodsValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getMultiplePaymentMethodsValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getStaffValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getStaffValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getCreditValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getCreditValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getStaffWelfareValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getStaffWelfareValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getVoucherValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getVoucherValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getIouValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getIouValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getAgentValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getAgentValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getChequeValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getChequeValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getSlipValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getSlipValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getEWalletValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getEWalletValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getPatientDepositValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getPatientDepositValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getPatientPointsValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getPatientPointsValue());
            cell.setCellStyle(numberStyle);
        }
        if (addingBundle.getOnlineSettlementValue() != 0) {
            Cell cell = footerRow.createCell(colIndex++);
            cell.setCellValue(addingBundle.getOnlineSettlementValue());
            cell.setCellStyle(numberStyle);
        }

        // Always include footer totals
        Cell grandTotalFooter = footerRow.createCell(colIndex++);
        grandTotalFooter.setCellValue(addingBundle.getCashierGrandTotal());
        grandTotalFooter.setCellStyle(numberStyle);

        Cell collectionTotalFooter = footerRow.createCell(colIndex++);
        collectionTotalFooter.setCellValue(addingBundle.getCashierCollectionTotal());
        collectionTotalFooter.setCellStyle(numberStyle);

        Cell excludedTotalFooter = footerRow.createCell(colIndex++);
        excludedTotalFooter.setCellValue(addingBundle.getCashierExcludedTotal());
        excludedTotalFooter.setCellStyle(numberStyle);

        // Add notes
        startRow++; // Blank row
        Row noteRow1 = dataSheet.createRow(startRow++);
        noteRow1.createCell(0).setCellValue("Note: Credit bills are NOT listed in this section. See 'Pharmacy Collection Bills - Credit' section below for credit transactions.");
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, columns.size() - 1));

        // Adjust column widths to fit the content
        for (int i = 0; i < columns.size(); i++) {
            dataSheet.autoSizeColumn(i);
        }

        return startRow;
    }

    private int addDataToExcelForItemSummaryGroupedByCategory(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Create title row only if there is data
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create title row with name and total
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());
            Cell totalCell = titleRow.createCell(6); // Assuming 7th column is for total
            totalCell.setCellValue(addingBundle.getTotal()); // Assuming getTotal() returns formatted string

            // Merge title across all columns except the last (for total)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));

            // Create header row for Excel
            Row headerRow = dataSheet.createRow(startRow++);
            String[] columnHeaders = {
                "Category", "Item / Service", "Count", "Hospital Fee",
                "Professional Fee", "Discount", "Net Amount"
            };
            for (int i = 0; i < columnHeaders.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(columnHeaders[i]);
            }

            // Iterate through each row of the data and add to Excel
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                String categoryOrItem = row.getCategory() != null ? row.getCategory().getName() : "";
                String itemName = row.getItem() != null ? row.getItem().getName() : "";

                // Create cells for each column
                excelRow.createCell(0).setCellValue(categoryOrItem);
                excelRow.createCell(1).setCellValue(itemName);
                excelRow.createCell(2).setCellValue(row.getItemCount());
                excelRow.createCell(3).setCellValue(row.getItemHospitalFee());
                excelRow.createCell(4).setCellValue(row.getItemProfessionalFee());
                excelRow.createCell(5).setCellValue(row.getItemDiscountAmount());
                excelRow.createCell(6).setCellValue(row.getItemNetTotal());
            }

        } else {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across all columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 6));
        }

        return startRow;
    }

    private int addDataToExcelForCreditItemSummaryGroupedByCategory(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle addingBundle) {
        // Create title row only if there is data
        if (addingBundle.getReportTemplateRows() != null && !addingBundle.getReportTemplateRows().isEmpty()) {
            // Create title row with name and total
            Row titleRow = dataSheet.createRow(startRow++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(addingBundle.getName());
            Cell totalCell = titleRow.createCell(6); // Assuming 7th column is for total
            totalCell.setCellValue(addingBundle.getTotal()); // Assuming getTotal() returns formatted string

            // Merge title across all columns except the last (for total)
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));

            // Create header row for Excel
            Row headerRow = dataSheet.createRow(startRow++);
            String[] columnHeaders = {
                "Category", "Item / Service", "Count", "Hospital Fee",
                "Professional Fee", "Discount", "Net Amount"
            };
            for (int i = 0; i < columnHeaders.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(columnHeaders[i]);
            }

            // Iterate through each row of the data and add to Excel
            for (ReportTemplateRow row : addingBundle.getReportTemplateRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                String categoryOrItem = row.getCategory() != null ? row.getCategory().getName() : "";
                String itemName = row.getItem() != null ? row.getItem().getName() : "";

                // Create cells for each column
                excelRow.createCell(0).setCellValue(categoryOrItem);
                excelRow.createCell(1).setCellValue(itemName);
                excelRow.createCell(2).setCellValue(row.getItemCount());
                excelRow.createCell(3).setCellValue(row.getItemHospitalFee());
                excelRow.createCell(4).setCellValue(row.getItemProfessionalFee());
                excelRow.createCell(5).setCellValue(row.getItemDiscountAmount());
                excelRow.createCell(6).setCellValue(row.getItemNetTotal());
            }

        } else {
            // If no data, create a single row stating this
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + addingBundle.getName());
            // Merge the cell across all columns
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 6));
        }

        return startRow;
    }

    // New method for DTO-based bundles
    public StreamedContent createExcelForDtoBundle(com.divudi.core.data.dto.DailyReturnBundleDTO rootBundle) throws IOException {
        return createExcelForDtoBundle(rootBundle, new Date(), new Date());
    }
    
    public StreamedContent createExcelForDtoBundle(com.divudi.core.data.dto.DailyReturnBundleDTO rootBundle, Date fromDate, Date toDate) throws IOException {
        if (rootBundle == null) {
            return null;
        }
        StreamedContent excelSc;

        XSSFWorkbook workbook = new XSSFWorkbook();
        String safeName = WorkbookUtil.createSafeSheetName(rootBundle.getName());
        XSSFSheet dataSheet = workbook.createSheet(safeName);

        CellStyle style = workbook.createCellStyle();
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("yyyy-MM-dd HH:mm"));

        Row titleRow = dataSheet.createRow(0);
        Cell headerCell = titleRow.createCell(0);
        headerCell.setCellValue(rootBundle.getName() + "  -  " + CommonFunctions.getDateTimeFormat24(fromDate) + " to " + CommonFunctions.getDateTimeFormat24(toDate));
        headerCell.setCellStyle(style);
        dataSheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 6));

        // Add description row if available
        if (rootBundle.getDescription() != null && !rootBundle.getDescription().trim().isEmpty()) {
            Row descRow = dataSheet.createRow(1);
            Cell descCell = descRow.createCell(0);
            descCell.setCellValue(rootBundle.getDescription());
            descCell.setCellStyle(style);
            dataSheet.addMergedRegion(new CellRangeAddress(1, 1, 0, 6));
        }

        // Create currency style for monetary cells (#,##0.00)
        CellStyle currencyStyle = workbook.createCellStyle();
        currencyStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("#,##0.00"));

        int currentRow = 3;

        if (rootBundle.getBundles() == null || rootBundle.getBundles().isEmpty()) {
            currentRow = addDtoDataToExcel(dataSheet, currentRow, rootBundle, rootBundle.getBundleType(), currencyStyle);
        } else {
            for (com.divudi.core.data.dto.DailyReturnBundleDTO childBundle : rootBundle.getBundles()) {
                currentRow = addDtoDataToExcel(dataSheet, currentRow, childBundle, childBundle.getBundleType(), currencyStyle);
                currentRow++;
            }
        }

        // Write the output to a byte array
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        workbook.write(outputStream);
        workbook.close();

        // Create a ByteArrayInputStream from the byte array
        byte[] bytes = outputStream.toByteArray();
        InputStream inputStream = new ByteArrayInputStream(bytes);

        // Create and return StreamedContent
        excelSc = DefaultStreamedContent.builder()
                .name("daily_return_dto_" + CommonFunctions.getDateTimeFormat24(fromDate) + "_to_" + CommonFunctions.getDateTimeFormat24(toDate) + ".xlsx")
                .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .stream(() -> inputStream)
                .build();

        return excelSc;
    }
    
    private int addDtoDataToExcel(XSSFSheet dataSheet, int startRow, com.divudi.core.data.dto.DailyReturnBundleDTO addingBundle, String type, CellStyle currencyStyle) {
        if (addingBundle == null) {
            return startRow;
        }

        if (type == null) {
            type = "";
        }

        switch (type) {
            case "opdServiceCollection":
            case "opdServiceCollectionCredit":
                return addOpdServiceCollectionToExcel(dataSheet, startRow, addingBundle, currencyStyle);
            case "paymentReportCards":
                return addCardPaymentsToExcel(dataSheet, startRow, addingBundle, currencyStyle);
            case "patientDepositPayments":
                return addPatientDepositPaymentsToExcel(dataSheet, startRow, addingBundle, currencyStyle);
            case "companyPaymentBillOpd":
            case "companyPaymentBillInward":
            case "companyPaymentBillPharmacy":
            case "companyPaymentBillChannelling":
                return addCompanyPaymentToExcel(dataSheet, startRow, addingBundle, currencyStyle);
            case "pettyCashPayments":
                return addPettyCashPaymentsToExcel(dataSheet, startRow, addingBundle, currencyStyle);
            case "ProfessionalPaymentBillReportOpd":
            case "ProfessionalPaymentBillReportChannelling":
            case "ProfessionalPaymentBillReportInward":
                return addProfessionalPaymentsToExcel(dataSheet, startRow, addingBundle, currencyStyle);
            default:
                return addGenericDtoBundleToExcel(dataSheet, startRow, addingBundle, currencyStyle);
        }
    }

    /**
     * OPD Service Collection / OPD Service Collection Credit
     * Title row: Name | | Count | Hospital Fee | Staff Fee | Discount | Total
     * Headers: Category | Item / Service | Count | Hospital Fee | Professional Fee | Discount | Net Amount
     * Data rows use category/item hierarchy (category rows have empty itemName)
     */
    private int addOpdServiceCollectionToExcel(XSSFSheet dataSheet, int startRow, com.divudi.core.data.dto.DailyReturnBundleDTO bundle, CellStyle currencyStyle) {
        // Title row with summary totals matching the display header
        Row titleRow = dataSheet.createRow(startRow++);
        titleRow.createCell(0).setCellValue(bundle.getName());
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 1));
        titleRow.createCell(2).setCellValue(bundle.getCount() != null ? bundle.getCount() : 0L);
        createCurrencyCell(titleRow, 3, bundle.getHospitalTotal() != null ? bundle.getHospitalTotal() : 0.0, currencyStyle);
        createCurrencyCell(titleRow, 4, bundle.getStaffTotal() != null ? bundle.getStaffTotal() : 0.0, currencyStyle);
        createCurrencyCell(titleRow, 5, bundle.getDiscount() != null ? bundle.getDiscount() : 0.0, currencyStyle);
        createCurrencyCell(titleRow, 6, bundle.getTotal() != null ? bundle.getTotal() : 0.0, currencyStyle);

        if (bundle.getRows() != null && !bundle.getRows().isEmpty()) {
            // Column headers
            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Category", "Item / Service", "Count", "Hospital Fee", "Professional Fee", "Discount", "Net Amount"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            for (com.divudi.core.data.dto.DailyReturnRowDTO row : bundle.getRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                boolean isCategoryRow = row.getItemName() == null || row.getItemName().isEmpty();
                if (isCategoryRow) {
                    excelRow.createCell(0).setCellValue(row.getCategoryName() != null ? row.getCategoryName() : "");
                    excelRow.createCell(1).setCellValue("");
                } else {
                    excelRow.createCell(0).setCellValue("");
                    excelRow.createCell(1).setCellValue(row.getItemName() != null ? row.getItemName() : "");
                }
                excelRow.createCell(2).setCellValue(row.getItemCount() != null ? row.getItemCount() : 0L);
                createCurrencyCell(excelRow, 3, row.getItemHospitalFee() != null ? row.getItemHospitalFee() : 0.0, currencyStyle);
                createCurrencyCell(excelRow, 4, row.getItemProfessionalFee() != null ? row.getItemProfessionalFee() : 0.0, currencyStyle);
                createCurrencyCell(excelRow, 5, row.getItemDiscountAmount() != null ? row.getItemDiscountAmount() : 0.0, currencyStyle);
                createCurrencyCell(excelRow, 6, row.getItemNetTotal() != null ? row.getItemNetTotal() : 0.0, currencyStyle);
            }
        } else {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 6));
        }

        return startRow;
    }

    /**
     * Generic DTO bundle (pharmacyCollection, ccCollection, collectionForTheDay,
     * paymentReportStaffWelfare, paymentReportVoucher, paymentReportCheque,
     * paymentReportEwallet, paymentReportSlip, netCash, netCashPlusCredit)
     * Title row: Name | | Count | Hospital Fee | Staff Fee | Discount | Total
     * Headers: Category | Item / Service | Count | Hospital Fee | Professional Fee | Discount | Net Amount
     * Flat rows (no category/item hierarchy)
     * Summary-only bundles (no rows but has total) show just name + total
     */
    private int addGenericDtoBundleToExcel(XSSFSheet dataSheet, int startRow, com.divudi.core.data.dto.DailyReturnBundleDTO bundle, CellStyle currencyStyle) {
        boolean hasRows = bundle.getRows() != null && !bundle.getRows().isEmpty();
        double total = bundle.getTotal() != null ? bundle.getTotal() : 0.0;

        if (hasRows) {
            // Title row with summary totals
            Row titleRow = dataSheet.createRow(startRow++);
            titleRow.createCell(0).setCellValue(bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 1));
            titleRow.createCell(2).setCellValue(bundle.getCount() != null ? bundle.getCount() : 0L);
            createCurrencyCell(titleRow, 3, bundle.getHospitalTotal() != null ? bundle.getHospitalTotal() : 0.0, currencyStyle);
            createCurrencyCell(titleRow, 4, bundle.getStaffTotal() != null ? bundle.getStaffTotal() : 0.0, currencyStyle);
            createCurrencyCell(titleRow, 5, bundle.getDiscount() != null ? bundle.getDiscount() : 0.0, currencyStyle);
            createCurrencyCell(titleRow, 6, total, currencyStyle);

            // Column headers
            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Category", "Item / Service", "Count", "Hospital Fee", "Professional Fee", "Discount", "Net Amount"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            for (com.divudi.core.data.dto.DailyReturnRowDTO row : bundle.getRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                excelRow.createCell(0).setCellValue(row.getCategoryName() != null ? row.getCategoryName() : "");
                excelRow.createCell(1).setCellValue(row.getItemName() != null ? row.getItemName() : "");
                excelRow.createCell(2).setCellValue(row.getItemCount() != null ? row.getItemCount() : 0L);
                createCurrencyCell(excelRow, 3, row.getItemHospitalFee() != null ? row.getItemHospitalFee() : 0.0, currencyStyle);
                createCurrencyCell(excelRow, 4, row.getItemProfessionalFee() != null ? row.getItemProfessionalFee() : 0.0, currencyStyle);
                createCurrencyCell(excelRow, 5, row.getItemDiscountAmount() != null ? row.getItemDiscountAmount() : 0.0, currencyStyle);
                createCurrencyCell(excelRow, 6, row.getItemNetTotal() != null ? row.getItemNetTotal() : 0.0, currencyStyle);
            }
        } else if (total != 0.0) {
            // Summary-only bundle (like collectionForTheDay, netCash, netCashPlusCredit) - name + total
            Row titleRow = dataSheet.createRow(startRow++);
            titleRow.createCell(0).setCellValue(bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));
            createCurrencyCell(titleRow, 6, total, currencyStyle);
        } else {
            // No data
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 6));
        }

        return startRow;
    }

    /**
     * Credit Card Payments (paymentReportCards)
     * Display: Bill No | Bill Class | Date & Time | Card Ref. Number | Bank | From Department | Fee
     */
    private int addCardPaymentsToExcel(XSSFSheet dataSheet, int startRow, com.divudi.core.data.dto.DailyReturnBundleDTO bundle, CellStyle currencyStyle) {
        Row titleRow = dataSheet.createRow(startRow++);
        titleRow.createCell(0).setCellValue(bundle.getName());
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 5));
        createCurrencyCell(titleRow, 6, bundle.getTotal() != null ? bundle.getTotal() : 0.0, currencyStyle);

        if (bundle.getRows() != null && !bundle.getRows().isEmpty()) {
            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Bill No", "Bill Class", "Date & Time", "Card Ref. Number", "Bank", "From Department", "Fee"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm");
            for (com.divudi.core.data.dto.DailyReturnRowDTO row : bundle.getRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                excelRow.createCell(0).setCellValue(row.getBillNumber() != null ? row.getBillNumber() : "");
                excelRow.createCell(1).setCellValue(row.getCategoryName() != null ? row.getCategoryName() : "");
                excelRow.createCell(2).setCellValue(row.getCreatedAt() != null ? sdf.format(row.getCreatedAt()) : "");
                excelRow.createCell(3).setCellValue(row.getFeeName() != null ? row.getFeeName() : "");
                excelRow.createCell(4).setCellValue(row.getPaymentName() != null ? row.getPaymentName() : "");
                excelRow.createCell(5).setCellValue(row.getFromDepartmentName() != null ? row.getFromDepartmentName() : "");
                createCurrencyCell(excelRow, 6, row.getItemNetTotal() != null ? row.getItemNetTotal() : 0.0, currencyStyle);
            }
        } else {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 6));
        }

        return startRow;
    }

    /**
     * Patient Deposit Payments (patientDepositPayments)
     * Display: Bill No | Patient | Payment Method | Value
     */
    private int addPatientDepositPaymentsToExcel(XSSFSheet dataSheet, int startRow, com.divudi.core.data.dto.DailyReturnBundleDTO bundle, CellStyle currencyStyle) {
        Row titleRow = dataSheet.createRow(startRow++);
        titleRow.createCell(0).setCellValue(bundle.getName());
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 2));
        createCurrencyCell(titleRow, 3, bundle.getTotal() != null ? bundle.getTotal() : 0.0, currencyStyle);

        if (bundle.getRows() != null && !bundle.getRows().isEmpty()) {
            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Bill No", "Patient", "Payment Method", "Value"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            for (com.divudi.core.data.dto.DailyReturnRowDTO row : bundle.getRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                excelRow.createCell(0).setCellValue(row.getItemName() != null ? row.getItemName() : "");
                excelRow.createCell(1).setCellValue(row.getCategoryName() != null ? row.getCategoryName() : "");
                excelRow.createCell(2).setCellValue(row.getFeeName() != null ? row.getFeeName() : "");
                createCurrencyCell(excelRow, 3, row.getItemNetTotal() != null ? row.getItemNetTotal() : 0.0, currencyStyle);
            }
        } else {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 3));
        }

        return startRow;
    }

    /**
     * Company Payment Bills (companyPaymentBillOpd, companyPaymentBillInward, etc.)
     * Display: Bill No | Company | Payment Method | Value
     */
    private int addCompanyPaymentToExcel(XSSFSheet dataSheet, int startRow, com.divudi.core.data.dto.DailyReturnBundleDTO bundle, CellStyle currencyStyle) {
        Row titleRow = dataSheet.createRow(startRow++);
        titleRow.createCell(0).setCellValue(bundle.getName());
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 2));
        createCurrencyCell(titleRow, 3, bundle.getTotal() != null ? bundle.getTotal() : 0.0, currencyStyle);

        if (bundle.getRows() != null && !bundle.getRows().isEmpty()) {
            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Bill No", "Company", "Payment Method", "Value"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            for (com.divudi.core.data.dto.DailyReturnRowDTO row : bundle.getRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                excelRow.createCell(0).setCellValue(row.getItemName() != null ? row.getItemName() : "");
                excelRow.createCell(1).setCellValue(row.getCategoryName() != null ? row.getCategoryName() : "");
                excelRow.createCell(2).setCellValue(row.getPaymentName() != null ? row.getPaymentName() : "");
                createCurrencyCell(excelRow, 3, row.getItemNetTotal() != null ? row.getItemNetTotal() : 0.0, currencyStyle);
            }
        } else {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 3));
        }

        return startRow;
    }

    /**
     * Petty Cash Payments (pettyCashPayments)
     * Display: Bill No | Bill Type | Fee | Reference Bills
     */
    private int addPettyCashPaymentsToExcel(XSSFSheet dataSheet, int startRow, com.divudi.core.data.dto.DailyReturnBundleDTO bundle, CellStyle currencyStyle) {
        Row titleRow = dataSheet.createRow(startRow++);
        titleRow.createCell(0).setCellValue(bundle.getName());
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 2));
        createCurrencyCell(titleRow, 3, bundle.getTotal() != null ? bundle.getTotal() : 0.0, currencyStyle);

        if (bundle.getRows() != null && !bundle.getRows().isEmpty()) {
            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Bill No", "Bill Type", "Fee", "Reference Bills"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            for (com.divudi.core.data.dto.DailyReturnRowDTO row : bundle.getRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                excelRow.createCell(0).setCellValue(row.getItemName() != null ? row.getItemName() : "");
                excelRow.createCell(1).setCellValue(row.getCategoryName() != null ? row.getCategoryName() : "");
                createCurrencyCell(excelRow, 2, row.getItemNetTotal() != null ? row.getItemNetTotal() : 0.0, currencyStyle);
                excelRow.createCell(3).setCellValue(""); // Reference bills data not available in DTO
            }
        } else {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 3));
        }

        return startRow;
    }

    /**
     * Professional Payment Bills (ProfessionalPaymentBillReportOpd, etc.)
     * Display: Bill No | Professional | Fee
     */
    private int addProfessionalPaymentsToExcel(XSSFSheet dataSheet, int startRow, com.divudi.core.data.dto.DailyReturnBundleDTO bundle, CellStyle currencyStyle) {
        Row titleRow = dataSheet.createRow(startRow++);
        titleRow.createCell(0).setCellValue(bundle.getName());
        dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 1));
        createCurrencyCell(titleRow, 2, bundle.getTotal() != null ? bundle.getTotal() : 0.0, currencyStyle);

        if (bundle.getRows() != null && !bundle.getRows().isEmpty()) {
            Row headerRow = dataSheet.createRow(startRow++);
            String[] headers = {"Bill No", "Professional", "Fee"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            for (com.divudi.core.data.dto.DailyReturnRowDTO row : bundle.getRows()) {
                Row excelRow = dataSheet.createRow(startRow++);
                excelRow.createCell(0).setCellValue(row.getItemName() != null ? row.getItemName() : "");
                excelRow.createCell(1).setCellValue(row.getCategoryName() != null ? row.getCategoryName() : "");
                createCurrencyCell(excelRow, 2, row.getItemNetTotal() != null ? row.getItemNetTotal() : 0.0, currencyStyle);
            }
        } else {
            Row noDataRow = dataSheet.createRow(startRow++);
            noDataRow.createCell(0).setCellValue("No Data for " + bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 2));
        }

        return startRow;
    }

    /**
     * Helper to create a cell with currency formatting (#,##0.00).
     */
    private void createCurrencyCell(Row row, int columnIndex, double value, CellStyle currencyStyle) {
        Cell cell = row.createCell(columnIndex);
        cell.setCellValue(value);
        cell.setCellStyle(currencyStyle);
    }


    // Excel export: wht report/ ReportTemplateRow
    public StreamedContent createExcelForReportTemplateRows(ReportTemplateRowBundle bundle, Map<String, Object> filters, String fileName) throws IOException {
        if (bundle == null) {
            return null;
        }
        StreamedContent excelSc;

        XSSFWorkbook workbook = new XSSFWorkbook();
        String safeName = WorkbookUtil.createSafeSheetName(bundle.getName());
        XSSFSheet dataSheet = workbook.createSheet(safeName);

        // Create cell styles for headers
        CellStyle titleStyle = workbook.createCellStyle();
        titleStyle.setAlignment(HorizontalAlignment.CENTER);
        titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font boldFont = workbook.createFont();
        boldFont.setBold(true);
        boldFont.setFontHeightInPoints((short) 14);
        titleStyle.setFont(boldFont);

        CellStyle centerStyle = workbook.createCellStyle();
        centerStyle.setAlignment(HorizontalAlignment.CENTER);
        centerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font normalFont = workbook.createFont();
        normalFont.setBold(true);
        normalFont.setFontHeightInPoints((short) 12);
        centerStyle.setFont(normalFont);

        CellStyle centerSmallStyle = workbook.createCellStyle();
        centerSmallStyle.setAlignment(HorizontalAlignment.CENTER);
        centerSmallStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font smallFont = workbook.createFont();
        smallFont.setFontHeightInPoints((short) 10);
        centerSmallStyle.setFont(smallFont);

        int currentRow = 0;

        // Row 0: Institution Name
        Row institutionRow = dataSheet.createRow(currentRow++);
        Cell institutionCell = institutionRow.createCell(0);
        String institutionName = sessionController.getInstitution() != null
                ? sessionController.getInstitution().getName()
                : "Institution";
        institutionCell.setCellValue(institutionName);
        institutionCell.setCellStyle(titleStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 7));

        // Row 1: Report Title
        Row titleRow = dataSheet.createRow(currentRow++);
        Cell titleCell = titleRow.createCell(0);
        if (bundle.getName() != null) {
            titleCell.setCellValue(bundle.getName());
        } else {
            titleCell.setCellValue("Report");
        }
        titleCell.setCellStyle(centerStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(1, 1, 0, 7));

        // Row 2: Search Criteria
        if (filters != null && !filters.isEmpty()) {
            currentRow = addMetaDataToExcelSheet(workbook, dataSheet, currentRow, filters);
        } else {
            Row criteriaRow = dataSheet.createRow(currentRow++);
            Cell criteriaCell = criteriaRow.createCell(0);
            criteriaCell.setCellValue("Search Criteria: N/A");
            criteriaCell.setCellStyle(centerSmallStyle);
            dataSheet.addMergedRegion(new CellRangeAddress(2, 2, 0, 7));
            currentRow++;
        }

        if (bundle.getBundleType() == null) {
            JsfUtil.addErrorMessage("Unknown report type. Cannot export to Excel.");
            workbook.close();
            return null;
        }

        switch (bundle.getBundleType()) {
            case "whtIndividualReceipts":
            case "opdProfessionalPayments":
                addDataToWhtIndividualReceipts(dataSheet, currentRow, bundle);
                break;
            case "whtMonthlySummary":
            case "whtConsultantSummary":
                addDataToWhtSummary(dataSheet, currentRow, bundle);
                break;
            case "opdProfessionalFeePayments":
                addDataToOpdProfessionalFeePayments(dataSheet, currentRow, bundle);
                break;
            case "channelIncomeScanning":
                addDataToChannelScanningIncomeReport(dataSheet, currentRow, bundle);
                break;
            default:
                JsfUtil.addErrorMessage("Unsupported Report Type: " + bundle.getBundleType());
                workbook.close();
                return null;
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        workbook.write(outputStream);
        workbook.close();

        byte[] bytes = outputStream.toByteArray();
        InputStream inputStream = new ByteArrayInputStream(bytes);

        excelSc = DefaultStreamedContent.builder()
                .name(((fileName != null && !fileName.isEmpty()) ? fileName : "Report") + ".xlsx")
                .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .stream(() -> inputStream)
                .build();

        return excelSc;
    }

    // Excel export: wht_individualReceipts
    private void addDataToWhtIndividualReceipts(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle bundle) {
        if (bundle == null) {
            return;
        }

        if (bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
             Row noDataRow = dataSheet.createRow(startRow++);
             Cell noDataCell = noDataRow.createCell(0);
             noDataCell.setCellValue("No Data for " + bundle.getName());
             dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 7));
             return;
        }

        Row headerRow = dataSheet.createRow(startRow++);
        int colIndex = 0;

        if (webUserController.hasPrivilege("Developers")) {
             headerRow.createCell(colIndex++).setCellValue("ID");
             headerRow.createCell(colIndex++).setCellValue("Type");
        }
        headerRow.createCell(colIndex++).setCellValue("Date");
        headerRow.createCell(colIndex++).setCellValue("Time");
        headerRow.createCell(colIndex++).setCellValue("Receipt No");
        headerRow.createCell(colIndex++).setCellValue("Cashier");
        headerRow.createCell(colIndex++).setCellValue("Speciality");
        headerRow.createCell(colIndex++).setCellValue("Staff");
        headerRow.createCell(colIndex++).setCellValue("Gross");
        headerRow.createCell(colIndex++).setCellValue("WHT");
        headerRow.createCell(colIndex++).setCellValue("Value");

        for (ReportTemplateRow row : bundle.getReportTemplateRows()) {
            Row excelRow = dataSheet.createRow(startRow++);
            int cellIndex = 0;
            Bill bill = row.getBill();

            if (bill == null) {
                excelRow.createCell(cellIndex++).setCellValue("");
                continue;
            }
            if (webUserController.hasPrivilege("Developers")) {
                excelRow.createCell(cellIndex++).setCellValue(bill.getId() != null ? String.valueOf(bill.getId()) : "");
                excelRow.createCell(cellIndex++).setCellValue(bill.getBillTypeAtomic() != null ? bill.getBillTypeAtomic().toString() : "");
            }
            excelRow.createCell(cellIndex++).setCellValue(bill.getBillDate() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateFormat()).format(bill.getBillDate()) : "");
            excelRow.createCell(cellIndex++).setCellValue(bill.getBillTime() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getShortTimeFormat()).format(bill.getBillTime()) : "");
            excelRow.createCell(cellIndex++).setCellValue(bill.getDeptId() != null ? (bill.isCancelled() ? bill.getDeptId() + " (Cancelled)" : bill.isRefunded() ? bill.getDeptId() + " (Refunded)" : bill.getDeptId()) : "");
            excelRow.createCell(cellIndex++).setCellValue(bill.getCreater() != null && bill.getCreater().getWebUserPerson() != null && bill.getCreater().getWebUserPerson().getName() != null ? bill.getCreater().getName() != null ? bill.getCreater().getWebUserPerson().getName() + " (" + bill.getCreater().getName()+ ")" : bill.getCreater().getWebUserPerson().getName() : "");
            excelRow.createCell(cellIndex++).setCellValue(bill.getToStaff() != null && bill.getToStaff().getSpeciality() != null && bill.getToStaff().getSpeciality().getName() != null ? bill.getToStaff().getSpeciality().getName() : "");
            excelRow.createCell(cellIndex++).setCellValue(bill.getToStaff() != null && bill.getToStaff().getPerson() != null && bill.getToStaff().getPerson().getName() != null  ? bill.getToStaff().getPerson().getName() : "");
            excelRow.createCell(cellIndex++).setCellValue(bill.getTotal());
            excelRow.createCell(cellIndex++).setCellValue(bill.getTax());
            excelRow.createCell(cellIndex++).setCellValue(bill.getNetTotal());
        }

        Row totalRow = dataSheet.createRow(startRow++);
        int totalCellIndex;
        if (webUserController.hasPrivilege("Developers")) {
            totalCellIndex = 8;
        } else {
            totalCellIndex = 6;
        }
        totalRow.createCell(totalCellIndex++).setCellValue(bundle.getGrossTotal() != null ? bundle.getGrossTotal() : 0.0);
        totalRow.createCell(totalCellIndex++).setCellValue(bundle.getTax() != null ? bundle.getTax() : 0.0);
        totalRow.createCell(totalCellIndex++).setCellValue(bundle.getTotal() != null ? bundle.getTotal() : 0.0);


        return;
    }

    private void addDataToWhtSummary(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle bundle) {
        if (bundle == null) {
            return;
        }   

        if (bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 6));
            return;
        }

        Row headerRow = dataSheet.createRow(startRow++);

        if (bundle.getBundleType() != null && bundle.getBundleType().equals("whtMonthlySummary")) {
            headerRow.createCell(0).setCellValue("Month");
        } else if (bundle.getBundleType() != null && bundle.getBundleType().equals("whtConsultantSummary")) {
            headerRow.createCell(0).setCellValue("Consultant Name");
        } else {
            headerRow.createCell(0).setCellValue("Unknown Type");
        }
        headerRow.createCell(1).setCellValue("Total Amount");
        headerRow.createCell(2).setCellValue("Holding Tax");
        headerRow.createCell(3).setCellValue("Net Amount");

        for (ReportTemplateRow row : bundle.getReportTemplateRows()) {
            Row excelRow = dataSheet.createRow(startRow++);

            if (bundle.getBundleType() != null && bundle.getBundleType().equals("whtMonthlySummary")) {
                excelRow.createCell(0).setCellValue(row.getDate() != null ? new SimpleDateFormat("yyyy MMMM").format(row.getDate()) : "");
            } else if (bundle.getBundleType() != null && bundle.getBundleType().equals("whtConsultantSummary")) {
                excelRow.createCell(0).setCellValue(row.getStaff() != null && row.getStaff().getPerson() != null && row.getStaff().getPerson().getNameWithTitle() != null ? row.getStaff().getPerson().getNameWithTitle() : "");
            }
            excelRow.createCell(1).setCellValue(row.getGrossTotal() != null ? row.getGrossTotal() : 0.0);
            excelRow.createCell(2).setCellValue(row.getTax() != null ? row.getTax() : 0.0);
            excelRow.createCell(3).setCellValue(row.getTotal() != null ? row.getTotal() : 0.0);
        }

        Row totalRow = dataSheet.createRow(startRow++);
        totalRow.createCell(0).setCellValue("");
        totalRow.createCell(1).setCellValue(bundle.getGrossTotal() != null ? bundle.getGrossTotal() : 0.0);
        totalRow.createCell(2).setCellValue(bundle.getTax() != null ? bundle.getTax() : 0.0);
        totalRow.createCell(3).setCellValue(bundle.getTotal() != null ? bundle.getTotal() : 0.0);

        return;
    }

    // OPD Professional Fee Payments (opdProfessionalFeePayments)
    private void addDataToOpdProfessionalFeePayments(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle bundle) {
        if (bundle == null) {
            return;
        }

        if (bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 6));
            return;
        }

        Row headerRow = dataSheet.createRow(startRow++);
        headerRow.createCell(0).setCellValue("Paid Date");
        headerRow.createCell(1).setCellValue("Payment No");
        headerRow.createCell(2).setCellValue("Billed Date");
        headerRow.createCell(3).setCellValue("Bill");
        headerRow.createCell(4).setCellValue("Patient");
        headerRow.createCell(5).setCellValue("Professional");
        headerRow.createCell(6).setCellValue("Fee Value");

        for (ReportTemplateRow row : bundle.getReportTemplateRows()) {
            Row excelRow = dataSheet.createRow(startRow++);
            int colIndex = 0;

            if (row.getBillFee() == null) {
                excelRow.createCell(colIndex++).setCellValue("");
                excelRow.createCell(colIndex++).setCellValue("");
                excelRow.createCell(colIndex++).setCellValue("");
                excelRow.createCell(colIndex++).setCellValue("");
                excelRow.createCell(colIndex++).setCellValue("");
                excelRow.createCell(colIndex++).setCellValue("");
                excelRow.createCell(colIndex++).setCellValue("");
                continue;
            }

            Bill b = row.getBillFee() != null ? row.getBillFee().getBill() : null;
            Bill rbi = row.getBillFee() != null && row.getBillFee().getBillItem() != null && row.getBillFee().getBillItem().getReferanceBillItem() != null ? row.getBillFee().getBillItem().getReferanceBillItem().getBill() : null;

            excelRow.createCell(colIndex++).setCellValue(b != null && b.getBillDate() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getShortDateFormat()).format(b.getBillDate()) : "");
            
            String payNo = "";
            if (b != null && b.getDeptId() != null) {
                payNo += b.getDeptId();
            }
            if (b != null && b.getBillTypeAtomic() != null) {
                if (!payNo.isEmpty()) {
                    payNo += " ";
                }
                payNo += b.getBillTypeAtomic().toString();
            }
            excelRow.createCell(colIndex++).setCellValue(!payNo.isEmpty() ? payNo : "");
            excelRow.createCell(colIndex++).setCellValue(rbi != null && rbi.getCreatedAt() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getShortDateFormat()).format(rbi.getCreatedAt()) : "");
            
            if (rbi != null && rbi.getDeptId() != null) {
                excelRow.createCell(colIndex++).setCellValue((row.getBillFee().getBillItem() != null && row.getBillFee().getBillItem().getBill() != null && row.getBillFee().getBillItem().getBill() .isCancelled()) ? (rbi.getDeptId() + " (Cancelled)") : rbi.getDeptId());
            } else {
                excelRow.createCell(colIndex++).setCellValue("");
            }

            if (row.getBillFee().getReferenceBillFee() != null && row.getBillFee().getReferenceBillFee().getBill() != null && row.getBillFee().getReferenceBillFee().getBill().getPatient()  != null) {
                excelRow.createCell(colIndex++).setCellValue(row.getBillFee().getReferenceBillFee().getBill().getPatient().getPerson() != null && row.getBillFee().getReferenceBillFee().getBill().getPatient().getPerson().getNameWithTitle() != null ? row.getBillFee().getReferenceBillFee().getBill().getPatient().getPerson().getNameWithTitle() : "");
            } else {
                excelRow.createCell(colIndex++).setCellValue(row.getBillFee().getPatient() != null && row.getBillFee().getPatient().getPerson() != null && row.getBillFee().getPatient().getPerson().getNameWithTitle() != null ? row.getBillFee().getPatient().getPerson().getNameWithTitle() : "");
            }
            excelRow.createCell(colIndex++).setCellValue(b != null && b.getToStaff() != null && b.getToStaff().getPerson() != null && b.getToStaff().getPerson().getName() != null ? b.getToStaff().getPerson().getName() : "");
            excelRow.createCell(colIndex++).setCellValue(row.getBillFee().getFeeValue());
        }

        Row totalRow = dataSheet.createRow(startRow++);
        totalRow.createCell(6).setCellValue(bundle.getTotal() != null ? bundle.getTotal() : 0.0);

         return;

    }

    // Excel export: wht report/ ReportTemplateRow
    public StreamedContent createExcelForShiftEndSummary(List<Bill> bills, Map<String, Object> filters, String fileName) throws IOException {
        if (bills == null || bills.isEmpty()) {
            JsfUtil.addErrorMessage("No bills to export.");
            return null;
        }
        StreamedContent excelSc;

        XSSFWorkbook workbook = new XSSFWorkbook();
        String reportName = "Shift End Summary Report";
        String safeName = WorkbookUtil.createSafeSheetName(reportName);
        XSSFSheet dataSheet = workbook.createSheet(safeName);

        // Create cell styles for headers
        CellStyle titleStyle = workbook.createCellStyle();
        titleStyle.setAlignment(HorizontalAlignment.CENTER);
        titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font boldFont = workbook.createFont();
        boldFont.setBold(true);
        boldFont.setFontHeightInPoints((short) 14);
        titleStyle.setFont(boldFont);

        CellStyle centerStyle = workbook.createCellStyle();
        centerStyle.setAlignment(HorizontalAlignment.CENTER);
        centerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font normalFont = workbook.createFont();
        normalFont.setBold(true);
        normalFont.setFontHeightInPoints((short) 12);
        centerStyle.setFont(normalFont);

        CellStyle centerSmallStyle = workbook.createCellStyle();
        centerSmallStyle.setAlignment(HorizontalAlignment.CENTER);
        centerSmallStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font smallFont = workbook.createFont();
        smallFont.setFontHeightInPoints((short) 10);
        centerSmallStyle.setFont(smallFont);

        int currentRow = 0;

        // Row 0: Institution Name
        Row institutionRow = dataSheet.createRow(currentRow++);
        Cell institutionCell = institutionRow.createCell(0);
        String institutionName = sessionController.getInstitution() != null
                ? sessionController.getInstitution().getName()
                : "Institution";
        institutionCell.setCellValue(institutionName);
        institutionCell.setCellStyle(titleStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 7));

        // Row 1: Report Title
        Row titleRow = dataSheet.createRow(currentRow++);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue(reportName);
        titleCell.setCellStyle(centerStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(1, 1, 0, 7));

        // Row 2: Search Criteria
        if (filters != null && !filters.isEmpty()) {
            currentRow = addMetaDataToExcelSheet(workbook, dataSheet, currentRow, filters);
        } else {
            Row criteriaRow = dataSheet.createRow(currentRow++);
            Cell criteriaCell = criteriaRow.createCell(0);
            criteriaCell.setCellValue("Search Criteria: N/A");
            criteriaCell.setCellStyle(centerSmallStyle);
            dataSheet.addMergedRegion(new CellRangeAddress(2, 2, 0, 7));
            currentRow++;
        }
        // Column headers
        Row headerRow = dataSheet.createRow(currentRow++);
        String[] headers = {"ID", "Institution", "Site", "Department", "Date", "Staff", "Starting Bill", "Ending Bill", "Short or Excess"};
        for (int i = 0; i < headers.length; i++) {
            headerRow.createCell(i).setCellValue(headers[i]);
        }

        SimpleDateFormat dateFormat = new SimpleDateFormat(sessionController.getApplicationPreference().getShortDateTimeFormat());

        for (Bill bill : bills) {
            int colIndex = 0;
            Row excelRow = dataSheet.createRow(currentRow++);
            excelRow.createCell(colIndex++).setCellValue(bill.getId() != null ? String.valueOf(bill.getId()) : "");
            excelRow.createCell(colIndex++).setCellValue(bill.getInstitution() != null && bill.getInstitution().getName() != null ? bill.getInstitution().getName() : "");
            excelRow.createCell(colIndex++).setCellValue(bill.getDepartment() != null && bill.getDepartment().getSite() != null &&  bill.getDepartment().getSite().getName() != null ? bill.getDepartment().getSite().getName() : "");
            excelRow.createCell(colIndex++).setCellValue(bill.getDepartment() != null && bill.getDepartment().getName() != null ? bill.getDepartment().getName() : "");
            excelRow.createCell(colIndex++).setCellValue(bill.getCreatedAt() != null ? dateFormat.format(bill.getCreatedAt()) : "");
            excelRow.createCell(colIndex++).setCellValue(bill.getStaff() != null && bill.getStaff().getPerson() != null && bill.getStaff().getPerson().getName() != null ? bill.getStaff().getPerson().getName() : "");
            excelRow.createCell(colIndex++).setCellValue(bill.getReferenceBill() != null && bill.getReferenceBill().getBillTypeAtomic() != null ? bill.getReferenceBill().getBillTypeAtomic().toString() : "");
            excelRow.createCell(colIndex++).setCellValue(bill.getReferenceBill() != null && bill.getReferenceBill().getInsId() != null ? bill.getReferenceBill().getInsId() : "");
            excelRow.createCell(colIndex++).setCellValue("");
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        workbook.write(outputStream);
        workbook.close();

        byte[] bytes = outputStream.toByteArray();
        InputStream inputStream = new ByteArrayInputStream(bytes);

        excelSc = DefaultStreamedContent.builder()
                .name((fileName != null && !fileName.isEmpty() ? fileName : "Shift_End_Summary_Report") + ".xlsx")
                .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .stream(() -> inputStream)
                .build();

        return excelSc;
    }

    // Filter info to excel
    public int addMetaDataToExcelSheet(XSSFWorkbook wb, XSSFSheet sheet, int rowIndex, Map<String, Object> filters) {
        if (wb == null || sheet == null) {
            return rowIndex;
        }
        if (rowIndex < 0) {
            return 0;
        }
        
        // Bold style for labels
        CellStyle headerStyle = wb.createCellStyle();
        org.apache.poi.ss.usermodel.Font headerFont = wb.createFont();
        headerFont.setFontHeightInPoints((short) 14);
        headerFont.setBold(true);
        headerStyle.setFont(headerFont);
        headerStyle.setAlignment(HorizontalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font metaFontBold = wb.createFont();
        metaFontBold.setBold(true);
        CellStyle metaStyleBold = wb.createCellStyle();
        metaStyleBold.setFont(metaFontBold);
        
        int pairCounter = 0;
        Row row = sheet.createRow(rowIndex++);

        for (Map.Entry<String, Object> entry : filters.entrySet()) {

            // LABEL CELL
            Cell labelCell = row.createCell(pairCounter * 3);
            labelCell.setCellValue(entry.getKey());
            labelCell.setCellStyle(metaStyleBold);

            // VALUE CELL
            Cell valueCell = row.createCell(pairCounter * 3 + 1);
            Object value = entry.getValue();

            valueCell.setCellValue((value != null) ? value.toString() : "");

            pairCounter++;

            // Start new row after 3 pairs
            if (pairCounter == 3) {
                pairCounter = 0;
                row = sheet.createRow(rowIndex++);
            }
        }

        // blank row after metadata
        rowIndex++;

        return rowIndex;
    }

    // Excel Export: filter info to excel
    public int addMetaDataToExcelPostProcessor(XSSFWorkbook wb, XSSFSheet sheet, int rowIndex, String title, Map<String, Object> filters) {
        if (wb == null || sheet == null) {
            return rowIndex;
        }
        if (rowIndex < 0) {
            return 0;
        }
        
        // Bold style for labels
        CellStyle headerStyle = wb.createCellStyle();
        org.apache.poi.ss.usermodel.Font headerFont = wb.createFont();
        headerFont.setFontHeightInPoints((short) 14);
        headerFont.setBold(true);
        headerStyle.setFont(headerFont);
        headerStyle.setAlignment(HorizontalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font metaFontBold = wb.createFont();
        metaFontBold.setBold(true);
        CellStyle metaStyleBold = wb.createCellStyle();
        metaStyleBold.setFont(metaFontBold);

        CellStyle instStyle = wb.createCellStyle();
        org.apache.poi.ss.usermodel.Font instFont = wb.createFont();
        instFont.setFontHeightInPoints((short) 16);
        instFont.setBold(true);
        instStyle.setFont(instFont);
        instStyle.setAlignment(HorizontalAlignment.CENTER);

        String institutionName = sessionController.getInstitution() != null
                ? sessionController.getInstitution().getName()
                : "";

        if (!institutionName.isEmpty()) {
            sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, 7));
            Row institutionRow = sheet.createRow(rowIndex++);
            Cell institutionCell = institutionRow.createCell(0);
            institutionCell.setCellValue(institutionName);
            institutionCell.setCellStyle(instStyle);
        }

        if (title != null && !title.isEmpty()) {
            sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, 7));
            Row titleRow = sheet.createRow(rowIndex++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(title);
            titleCell.setCellStyle(headerStyle);
        }

        if (filters != null && !filters.isEmpty()) {
            int pairCounter = 0;
            Row row = sheet.createRow(rowIndex++);

            for (Map.Entry<String, Object> entry : filters.entrySet()) {

                // LABEL CELL
                Cell labelCell = row.createCell(pairCounter * 3);
                labelCell.setCellValue(entry.getKey());
                labelCell.setCellStyle(metaStyleBold);

                // VALUE CELL
                Cell valueCell = row.createCell(pairCounter * 3 + 1);
                Object value = entry.getValue();

                valueCell.setCellValue((value != null) ? value.toString() : "");

                pairCounter++;

                // Start new row after 3 pairs
                if (pairCounter == 3) {
                    pairCounter = 0;
                    row = sheet.createRow(rowIndex++);
                }
            }
        }
        
        // blank row after metadata
        rowIndex++;

        return rowIndex;
    }

    // Channel Income Reports Payment Method headers
    private int addPaymentMethodHeadersChannelIncomeReports(Row headerRow, int colIndex, ChannelReportController.PaymentMethodFlags f) {
        if (headerRow == null || f == null) {
            return colIndex;
        }

        if (f.hasCash)             { headerRow.createCell(colIndex++).setCellValue("Cash"); }
        if (f.hasCard)             { headerRow.createCell(colIndex++).setCellValue("Card"); }
        if (f.hasCredit)           { headerRow.createCell(colIndex++).setCellValue("Credit"); }
        if (f.hasStaffWelfare)     { headerRow.createCell(colIndex++).setCellValue("Staff Welfare"); }
        if (f.hasVoucher)          { headerRow.createCell(colIndex++).setCellValue("Voucher"); }
        if (f.hasIou)              { headerRow.createCell(colIndex++).setCellValue("IOU"); }
        if (f.hasAgent)            { headerRow.createCell(colIndex++).setCellValue("Agent"); }
        if (f.hasCheque)           { headerRow.createCell(colIndex++).setCellValue("Cheque"); }
        if (f.hasSlip)             { headerRow.createCell(colIndex++).setCellValue("Slip"); }
        if (f.hasEWallet)          { headerRow.createCell(colIndex++).setCellValue("eWallet"); }
        if (f.hasPatientDeposit)   { headerRow.createCell(colIndex++).setCellValue("Patient Deposit"); }
        if (f.hasPatientPoints)    { headerRow.createCell(colIndex++).setCellValue("Patient Points"); }
        if (f.hasOnlineSettlement) { headerRow.createCell(colIndex++).setCellValue("Online Settlement");}
        
        return colIndex;
    }

    // Channel Income Reports Payment Method Data
    private int addPaymentMethodDataChannelIncomeReports(Row dataRow, ReportTemplateRow row,int colIndex, ChannelReportController.PaymentMethodFlags f) {
        if (dataRow == null || f == null || row == null) {
            return colIndex;
        }

        if (f.hasCash)             { dataRow.createCell(colIndex++).setCellValue(row.getCashValue()); }
        if (f.hasCard)             { dataRow.createCell(colIndex++).setCellValue(row.getCardValue()); }
        if (f.hasCredit)           { dataRow.createCell(colIndex++).setCellValue(row.getCreditValue()); }
        if (f.hasStaffWelfare)     { dataRow.createCell(colIndex++).setCellValue(row.getStaffWelfareValue()); }
        if (f.hasVoucher)          { dataRow.createCell(colIndex++).setCellValue(row.getVoucherValue()); }
        if (f.hasIou)              { dataRow.createCell(colIndex++).setCellValue(row.getIouValue()); }
        if (f.hasAgent)            { dataRow.createCell(colIndex++).setCellValue(row.getAgentValue()); }
        if (f.hasCheque)           { dataRow.createCell(colIndex++).setCellValue(row.getChequeValue()); }
        if (f.hasSlip)             { dataRow.createCell(colIndex++).setCellValue(row.getSlipValue()); }
        if (f.hasEWallet)          { dataRow.createCell(colIndex++).setCellValue(row.getEwalletValue()); }
        if (f.hasPatientDeposit)   { dataRow.createCell(colIndex++).setCellValue(row.getPatientDepositValue()); }
        if (f.hasPatientPoints)    { dataRow.createCell(colIndex++).setCellValue(row.getPatientPointsValue()); }
        if (f.hasOnlineSettlement) { dataRow.createCell(colIndex++).setCellValue(row.getOnlineSettlementValue()); }
        
        return colIndex;
    }

    // Channel Income Reports Payment Method Footer
    private int addPaymentMethodFooterDataChannelIncomeReports(Row dataRow, ReportTemplateRowBundle bundle,int colIndex, ChannelReportController.PaymentMethodFlags f) {
        if (dataRow == null || f == null || bundle == null) {
            return colIndex;
        }

        if (f.hasCash)             { dataRow.createCell(colIndex++).setCellValue(bundle.getCashValue()); }
        if (f.hasCard)             { dataRow.createCell(colIndex++).setCellValue(bundle.getCardValue()); }
        if (f.hasCredit)           { dataRow.createCell(colIndex++).setCellValue(bundle.getCreditValue()); }
        if (f.hasStaffWelfare)     { dataRow.createCell(colIndex++).setCellValue(bundle.getStaffWelfareValue()); }
        if (f.hasVoucher)          { dataRow.createCell(colIndex++).setCellValue(bundle.getVoucherValue()); }
        if (f.hasIou)              { dataRow.createCell(colIndex++).setCellValue(bundle.getIouValue()); }
        if (f.hasAgent)            { dataRow.createCell(colIndex++).setCellValue(bundle.getAgentValue()); }
        if (f.hasCheque)           { dataRow.createCell(colIndex++).setCellValue(bundle.getChequeValue()); }
        if (f.hasSlip)             { dataRow.createCell(colIndex++).setCellValue(bundle.getSlipValue()); }
        if (f.hasEWallet)          { dataRow.createCell(colIndex++).setCellValue(bundle.getEwalletValue()); }
        if (f.hasPatientDeposit)   { dataRow.createCell(colIndex++).setCellValue(bundle.getPatientDepositValue()); }
        if (f.hasPatientPoints)    { dataRow.createCell(colIndex++).setCellValue(bundle.getPatientPointsValue()); }
        if (f.hasOnlineSettlement) { dataRow.createCell(colIndex++).setCellValue(bundle.getOnlineSettlementValue()); }
        
        return colIndex;
    }

    // Channel Scanning Income Report
    private void addDataToChannelScanningIncomeReport(XSSFSheet dataSheet, int startRow, ReportTemplateRowBundle bundle) {
        if (bundle == null) {
            return;
        }   

        if (bundle.getReportTemplateRows() == null || bundle.getReportTemplateRows().isEmpty()) {
            Row noDataRow = dataSheet.createRow(startRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for " + bundle.getName());
            dataSheet.addMergedRegion(new CellRangeAddress(startRow - 1, startRow - 1, 0, 6));
            return;
        }

        Row headerRow = dataSheet.createRow(startRow++);

        int headerColIndex = 0;

        // PaymentsMethod Column boolean values
        ChannelReportController.PaymentMethodFlags pmFlags = new ChannelReportController.PaymentMethodFlags();
        pmFlags.setFlagsReportTemplateRowBundle(bundle);

        headerRow.createCell(headerColIndex++).setCellValue("Serial No");
        headerRow.createCell(headerColIndex++).setCellValue("Bill Id");
        headerRow.createCell(headerColIndex++).setCellValue("Created At");
        headerRow.createCell(headerColIndex++).setCellValue("Bill No");
        headerRow.createCell(headerColIndex++).setCellValue("Patient");
        headerRow.createCell(headerColIndex++).setCellValue("Doctor");
        headerRow.createCell(headerColIndex++).setCellValue("Session");
        headerRow.createCell(headerColIndex++).setCellValue("Item");
        headerRow.createCell(headerColIndex++).setCellValue("Cashier");
        headerRow.createCell(headerColIndex++).setCellValue("Hospital Fee");
        headerRow.createCell(headerColIndex++).setCellValue("Doctor Fee");
        headerRow.createCell(headerColIndex++).setCellValue("Gross Total");

        // PaymentMethod Column Headers
        addPaymentMethodHeadersChannelIncomeReports(headerRow, headerColIndex, pmFlags);

        int serialNo = 1;
        int colIndex = 0;
        for (ReportTemplateRow row : bundle.getReportTemplateRows()) {
            Row excelRow = dataSheet.createRow(startRow++);
            colIndex = 0;
            Bill b = row.getBill();

            excelRow.createCell(colIndex++).setCellValue(serialNo++);
            if (b != null) { 
                excelRow.createCell(colIndex++).setCellValue(b.getId() != null ? b.getId() : null);
                excelRow.createCell(colIndex++).setCellValue(b.getCreatedAt() != null ? new SimpleDateFormat(sessionController.getApplicationPreference().getShortDateTimeFormat()).format(b.getCreatedAt()) : "");

                String billDept = b.getDeptId() != null ? b.getDeptId() : "";
                if (b.isCancelled()) {
                    billDept += " (Cancelled" + (b.getCancelledBill() != null && b.getCancelledBill().getDeptId() != null ? (" - " + b.getCancelledBill().getDeptId() + ")") : ")" );
                }
                if (b.isRefunded()) {
                    billDept += " (Refunded" + (b.getRefundedBill() != null && b.getRefundedBill().getDeptId() != null ? (" - " + b.getRefundedBill().getDeptId() + ")") : ")" );
                }
                if (b instanceof RefundBill) {
                    billDept += " (Refund Bill)";
                }
                if (b.getBillTypeAtomic() != null && b.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT) {
                    billDept += " (Cancel Bill)";
                }
                excelRow.createCell(colIndex++).setCellValue(billDept);

                excelRow.createCell(colIndex++).setCellValue((b.getPatient() != null && b.getPatient().getPerson() != null) ? b.getPatient().getPerson().getNameWithTitle() : "");
                excelRow.createCell(colIndex++).setCellValue((b.getSingleBillItem() != null && b.getSingleBillItem().getItem() != null && b.getSingleBillItem().getItem().getStaff() != null && b.getSingleBillItem().getItem().getStaff().getPerson() != null) ? b.getSingleBillItem().getItem().getStaff().getPerson().getNameWithTitle() : "");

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
                excelRow.createCell(colIndex++).setCellValue(sessionName);

                String itemNames = "";
                if (b.getBillItems() != null && !b.getBillItems().isEmpty()) {
                    for (BillItem bi : b.getBillItems()) {
                        if (bi.getItem() != null && !(bi.getItem() instanceof ServiceSession)) {
                            itemNames += bi.getItem().getName() + "/ ";
                        }
                    }
                }
                excelRow.createCell(colIndex++).setCellValue(itemNames);

                excelRow.createCell(colIndex++).setCellValue(b.getCreater() != null && b.getCreater().getName() != null ? b.getCreater().getName() : "");
                excelRow.createCell(colIndex++).setCellValue(b.getHospitalFee());
                excelRow.createCell(colIndex++).setCellValue(b.getStaffFee());
                excelRow.createCell(colIndex++).setCellValue(b.getTotal());
            } else {
                for (int i = 0; i < 11; i++) {
                    excelRow.createCell(colIndex++).setCellValue("");
                }
            }

            // PaymentMethod Column Data
            addPaymentMethodDataChannelIncomeReports(excelRow, row, colIndex, pmFlags);
        }

        // Footer Row
        Row footerRow = dataSheet.createRow(startRow++);
        int footerColIndex = 9;

        footerRow.createCell(footerColIndex++).setCellValue(bundle.getLong2() != null ? bundle.getLong2() : 0);
        footerRow.createCell(footerColIndex++).setCellValue(bundle.getLong3() != null ? bundle.getLong3() : 0);
        footerRow.createCell(footerColIndex++).setCellValue(bundle.getLong1() != null ? bundle.getLong1() : 0);

        // PaymentMethod Column Footers
        addPaymentMethodFooterDataChannelIncomeReports(footerRow, bundle, footerColIndex, pmFlags);

        return;
    }

    // Excel export: Channel Income Daily Summary Report
    public StreamedContent createExcelForChannelIncomeDailySummaryReport(ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto, Map<String, Object> filters, String fileName) throws IOException {
        if (wrapperDto == null) {
            return null;
        }

        String reportStatus = "";

        StreamedContent excelSc;

        XSSFWorkbook workbook = new XSSFWorkbook();
        String safeName = WorkbookUtil.createSafeSheetName("Detailed View");
        XSSFSheet dataSheet = workbook.createSheet(safeName);

        // Create cell styles for headers
        CellStyle titleStyle = workbook.createCellStyle();
        titleStyle.setAlignment(HorizontalAlignment.CENTER);
        titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font boldFont = workbook.createFont();
        boldFont.setBold(true);
        boldFont.setFontHeightInPoints((short) 14);
        titleStyle.setFont(boldFont);

        CellStyle centerStyle = workbook.createCellStyle();
        centerStyle.setAlignment(HorizontalAlignment.CENTER);
        centerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        org.apache.poi.ss.usermodel.Font normalFont = workbook.createFont();
        normalFont.setBold(true);
        normalFont.setFontHeightInPoints((short) 12);
        centerStyle.setFont(normalFont);

        CellStyle centerSmallStyle = workbook.createCellStyle();
        org.apache.poi.ss.usermodel.Font smallFont = workbook.createFont();
        smallFont.setFontHeightInPoints((short) 10);
        smallFont.setBold(true);
        centerSmallStyle.setFont(smallFont);

        int currentRow = 0;

        // Row 0: Institution Name
        Row institutionRow = dataSheet.createRow(currentRow);
        Cell institutionCell = institutionRow.createCell(0);
        String institutionName = sessionController.getInstitution() != null
                ? sessionController.getInstitution().getName()
                : "Institution";
        institutionCell.setCellValue(institutionName);
        institutionCell.setCellStyle(titleStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(currentRow, currentRow, 0, 7));
        currentRow++;

        // Row 1: Report Title
        Row titleRow = dataSheet.createRow(currentRow);
        Cell titleCell = titleRow.createCell(0);
        
        titleCell.setCellValue("Channel Income Daily Summary Report");
        titleCell.setCellStyle(centerStyle);
        dataSheet.addMergedRegion(new CellRangeAddress(currentRow, currentRow, 0, 7));
        currentRow++;
        // DateTime Formats
        SimpleDateFormat longDate = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateFormat());
        SimpleDateFormat longDateTime = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());

        // Row 2: Search Criteria
        if (filters != null && !filters.isEmpty()) {
            currentRow = addMetaDataToExcelSheet(workbook, dataSheet, currentRow, filters);
            reportStatus = Objects.toString(filters.get("Report Status"), null);
        } else {
            Row criteriaRow = dataSheet.createRow(currentRow);
            Cell criteriaCell = criteriaRow.createCell(0);
            criteriaCell.setCellValue("Search Criteria: N/A");
            criteriaCell.setCellStyle(centerSmallStyle);
            dataSheet.addMergedRegion(new CellRangeAddress(currentRow, currentRow, 0, 7));
            currentRow++;
        }

        if (wrapperDto.getIncomeDtos() != null && !wrapperDto.getIncomeDtos().isEmpty()) {
            Row detailHeaderRow = dataSheet.createRow(currentRow++);
            String[] detailHeaders = {"Serial No", "Bill Id", "Appointment Date", "Created Date", "Billed By", "Patient Name", "Payment Method", "Hospital Fee", "Doctor Fee", "Total Fee"};
            for (int i = 0; i < detailHeaders.length; i++) {
                detailHeaderRow.createCell(i).setCellValue(detailHeaders[i]);
            }

            int serial = 1;
            for (ChannelReportController.ChannelIncomeDetailDto dto : wrapperDto.getIncomeDtos()) {
                Row row = dataSheet.createRow(currentRow++);
                int col = 0;
                row.createCell(col++).setCellValue(serial++);
                row.createCell(col++).setCellValue(dto.getBillId());
                row.createCell(col++).setCellValue(dto.getAppoinmentDate() != null ? longDate.format(dto.getAppoinmentDate()) : "");
                row.createCell(col++).setCellValue(dto.getBilledDate()     != null ? longDateTime.format(dto.getBilledDate()) : "");
                row.createCell(col++).setCellValue(dto.getBilledBy()       != null ? dto.getBilledBy() : "");
                row.createCell(col++).setCellValue(dto.getPatientName()    != null ? dto.getPatientName() : "");
                row.createCell(col++).setCellValue(dto.getPaymentMethod()  != null ? dto.getPaymentMethod().toString() : "");
                row.createCell(col++).setCellValue(dto.getHosFee());
                row.createCell(col++).setCellValue(dto.getDoctorFee());
                row.createCell(col++).setCellValue(dto.getTotalAppoinmentFee());
            }

            Row detailFooterRow = dataSheet.createRow(currentRow);
            detailFooterRow.createCell(7).setCellValue(wrapperDto.getAllHosFeeTotal());
            detailFooterRow.createCell(8).setCellValue(wrapperDto.getAllDoctorFeeTotal());
            detailFooterRow.createCell(9).setCellValue(wrapperDto.getAllTotalAmount());
        } else {
            Row noDataRow = dataSheet.createRow(currentRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No Data for Detailed View");
        }

        if (reportStatus != null && !reportStatus.trim().isEmpty() && reportStatus.equalsIgnoreCase("Summary View")) {
            if (wrapperDto.getSummeryDtos() != null && !wrapperDto.getSummeryDtos().isEmpty()) {

                XSSFSheet summarySheet = workbook.createSheet("Summary View");
                int summaryRowIndex = 0;

                // Row 0: Institution Name
                Row institutionSRow = summarySheet.createRow(summaryRowIndex);
                Cell institutionSCell = institutionSRow.createCell(0);
                String institutionSName = sessionController.getInstitution() != null
                        ? sessionController.getInstitution().getName()
                        : "Institution";
                institutionSCell.setCellValue(institutionSName);
                institutionSCell.setCellStyle(titleStyle);
                summarySheet.addMergedRegion(new CellRangeAddress(summaryRowIndex, summaryRowIndex, 0, 7));
                summaryRowIndex++;

                // Row 1: Report Title
                Row titleSRow = summarySheet.createRow(summaryRowIndex);
                Cell titleSCell = titleSRow.createCell(0);
                titleSCell.setCellValue("Channel Income Daily Summary Report");
                titleSCell.setCellStyle(centerStyle);
                summarySheet.addMergedRegion(new CellRangeAddress(summaryRowIndex, summaryRowIndex, 0, 7));
                summaryRowIndex++;

                // Header Row
                Row dateSummaryHeader = summarySheet.createRow(summaryRowIndex++);
                String[] headers = {"Serial No", "Appointment Date", "Total Appointments", "Total Amount", "Total Doc Fee", "Total Hospital Fee"};
                for (int i = 0; i < headers.length; i++) {
                    dateSummaryHeader.createCell(i).setCellValue(headers[i]);
                }
                List<ChannelReportController.PaymentMethodCollectionDto> collections = wrapperDto.getCollections();
                for (int i = 0; i < collections.size(); i++) {
                    dateSummaryHeader.createCell(headers.length + i).setCellValue(collections.get(i).getLabel());
                }

                // Data Rows
                int serial = 1;
                for (ChannelReportController.ChannelIncomeSummeryDto dto : wrapperDto.getSummeryDtos()) {
                    Row row = summarySheet.createRow(summaryRowIndex++);
                    int col = 0;
                    row.createCell(col++).setCellValue(serial++);
                    row.createCell(col++).setCellValue(dto.getAppoimentDate() != null ? longDate.format(dto.getAppoimentDate()) : "");
                    row.createCell(col++).setCellValue(dto.getTotalActiveAppoinments());
                    row.createCell(col++).setCellValue(dto.getTotalAmount());
                    row.createCell(col++).setCellValue(dto.getTotalDocFee());
                    row.createCell(col++).setCellValue(dto.getTotalHosFee());
                    for (ChannelReportController.PaymentMethodCollectionDto c : collections) {
                        row.createCell(col++).setCellValue(dto.getMethodTotal(c.getPaymentMethod()));
                    }
                }

                Row dateSummaryFooter = summarySheet.createRow(summaryRowIndex++);
                dateSummaryFooter.createCell(3).setCellValue(wrapperDto.getAllTotalAmount());
                dateSummaryFooter.createCell(4).setCellValue(wrapperDto.getAllDoctorFeeTotal());
                dateSummaryFooter.createCell(5).setCellValue(wrapperDto.getAllHosFeeTotal());
                for (int i = 0; i < collections.size(); i++) {
                    dateSummaryFooter.createCell(headers.length + i).setCellValue(collections.get(i).getAmount());
                }

                summaryRowIndex += 2;
                
                Map<String, Double> summaryData = new LinkedHashMap<>();
                for (ChannelReportController.PaymentMethodCollectionDto c : collections) {
                    summaryData.put("Total " + c.getLabel() + " Collection", c.getAmount());
                }
                summaryData.put("Grand Total Collection",               wrapperDto.getGrandCollectionTotal());
                summaryData.put("Total Valid Appointments",             wrapperDto.getTotalValidAppoinments());
                summaryData.put("Cancel and Refund Collection",         wrapperDto.getAllCancelTotal() + wrapperDto.getAllRefundTotal());
                summaryData.put("Total Cancel Appointments",            wrapperDto.getAllCancelAppoinments());
                summaryData.put("Total Refund Appointments",            wrapperDto.getAllRefundAppoinments());
                summaryData.put("Total Cancel And Refund Appointments", wrapperDto.getAllCancelAppoinments() + wrapperDto.getAllRefundAppoinments());

                for (Map.Entry<String, Double> entry : summaryData.entrySet()) {
                    Row row = summarySheet.createRow(summaryRowIndex++);
                    Cell label = row.createCell(0);
                    label.setCellValue(entry.getKey());
                    label.setCellStyle(centerSmallStyle);
                    Cell data = row.createCell(1);
                    data.setCellValue(entry.getValue());
                    data.setCellStyle(centerSmallStyle);
                }
                
            }
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        workbook.write(outputStream);
        workbook.close();

        byte[] bytes = outputStream.toByteArray();
        InputStream inputStream = new ByteArrayInputStream(bytes);

        excelSc = DefaultStreamedContent.builder()
                .name(((fileName != null && !fileName.isEmpty()) ? fileName : "Report") + ".xlsx")
                .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .stream(() -> inputStream)
                .build();

        return excelSc;
    }

    // Excel export: Channel Summary Collection Report
    public StreamedContent createExcelForChannelSummaryCollectionReport(ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto, String fileName, Map<String, Object> filter) throws IOException {
        if (wrapperDto == null) {
            return null;
        }

        StreamedContent excelSc;

        XSSFWorkbook workbook = new XSSFWorkbook();
        SummaryCollectionStyles st = new SummaryCollectionStyles(workbook);
        String safeName = WorkbookUtil.createSafeSheetName("Detailed View");
        XSSFSheet dataSheet = workbook.createSheet(safeName);

        // DateTime Formats
        SimpleDateFormat longDate = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateFormat());
        SimpleDateFormat longDateTime = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat());

        // Widest detail table decides how far the title rows are merged
        int detailLastCol = 9;
        if (wrapperDto.getSections() != null) {
            for (ChannelReportController.PaymentMethodSectionDto section : wrapperDto.getSections()) {
                int cols = 10 + (section.isMultiple() ? section.getSplitMethods().size() + 1
                        : (section.getPaymentMethod() == com.divudi.core.data.PaymentMethod.Card
                        || section.getPaymentMethod() == com.divudi.core.data.PaymentMethod.Agent) ? 2 : 0);
                detailLastCol = Math.max(detailLastCol, cols - 1);
            }
        }

        int currentRow = writeSummaryCollectionHeader(dataSheet, st, wrapperDto, filter, longDateTime, detailLastCol);

        if (wrapperDto.getSections() != null && !wrapperDto.getSections().isEmpty()) {
            for (ChannelReportController.PaymentMethodSectionDto section : wrapperDto.getSections()) {
                // Header row
                List<String> headers = new java.util.ArrayList<>();
                headers.add("Serial");
                headers.add("Bill No");
                headers.add("Appointment Date");
                headers.add("Created");
                headers.add("Doctor / Consultant");
                headers.add("Patient Name");
                boolean isCardSection = section.getPaymentMethod() == com.divudi.core.data.PaymentMethod.Card;
                boolean isAgentSection = section.getPaymentMethod() == com.divudi.core.data.PaymentMethod.Agent;
                boolean isMultiSection = section.isMultiple();
                if (isCardSection) {
                    headers.add("Card Ref No");
                    headers.add("Bank");
                } else if (isAgentSection) {
                    headers.add("Agent");
                    headers.add("Agent Ref No");
                } else if (isMultiSection) {
                    for (com.divudi.core.data.PaymentMethod sm : section.getSplitMethods()) {
                        headers.add(sm == com.divudi.core.data.PaymentMethod.Card ? "Card (Credit/Debit)" : sm.getLabel());
                    }
                    headers.add("Collected");
                }
                int hosCol = headers.size();
                headers.add("Hospital Fee");
                headers.add("Doctor Fee");
                headers.add("Total Fee");
                headers.add("Status");
                int lastCol = headers.size() - 1;

                // Section title bar, like the table header facet in the print
                Row sectionTitleRow = dataSheet.createRow(currentRow);
                fillRow(sectionTitleRow, 0, lastCol, st.sectionHeader);
                sectionTitleRow.getCell(0).setCellValue(section.getLabel() + " (" + section.getBillCount() + " bills)");
                dataSheet.addMergedRegion(new CellRangeAddress(currentRow, currentRow, 0, lastCol));
                currentRow++;

                Row headerRow = dataSheet.createRow(currentRow++);
                for (int i = 0; i < headers.size(); i++) {
                    Cell hc = headerRow.createCell(i);
                    hc.setCellValue(headers.get(i));
                    hc.setCellStyle(st.columnHeader);
                }

                // Data rows
                int serial = 1;
                for (ChannelReportController.ChannelIncomeDetailDto dto : section.getRows()) {
                    Row row = dataSheet.createRow(currentRow++);
                    int col = 0;
                    setCell(row, col++, serial++, st.countCenter);
                    setCell(row, col++, dto.getBillDeptId(), st.textCenter);
                    setCell(row, col++, dto.getAppoinmentDate() != null ? longDate.format(dto.getAppoinmentDate()) : "", st.textCenter);
                    setCell(row, col++, dto.getBilledDate() != null ? longDateTime.format(dto.getBilledDate()) : "", st.textCenter);
                    setCell(row, col++, dto.getDoctorName(), st.text);
                    setCell(row, col++, dto.getPatientName(), st.text);
                    if (isCardSection) {
                        setCell(row, col++, dto.getCardRefNo(), st.text);
                        setCell(row, col++, dto.getCardBank(), st.text);
                    } else if (isAgentSection) {
                        setCell(row, col++, dto.getAgentName(), st.text);
                        setCell(row, col++, dto.getAgentRefNo(), st.text);
                    } else if (isMultiSection) {
                        for (com.divudi.core.data.PaymentMethod sm : section.getSplitMethods()) {
                            setCell(row, col++, dto.getSplitValue(sm), st.amount);
                        }
                        setCell(row, col++, dto.getCollectionValue(), st.amount);
                    }
                    setCell(row, col++, dto.getHosFee(), st.amount);
                    setCell(row, col++, dto.getDoctorFee(), st.amount);
                    setCell(row, col++, dto.getTotalAppoinmentFee(), st.amountBold);
                    String status = dto.getStatus();
                    boolean reversed = "Cancelled".equals(status) || "Cancellation".equals(status)
                            || "Refund".equals(status) || "Refunded".equals(status);
                    setCell(row, col++, status, reversed ? st.statusReversed : st.textCenter);
                }

                // Subtotal row (the table footer in the print)
                Row subtotalRow = dataSheet.createRow(currentRow);
                fillRow(subtotalRow, 0, lastCol, st.totalText);
                int labelLastCol = isMultiSection ? hosCol - section.getSplitMethods().size() - 2 : hosCol - 1;
                subtotalRow.getCell(0).setCellValue("Total");
                dataSheet.addMergedRegion(new CellRangeAddress(currentRow, currentRow, 0, labelLastCol));
                if (isMultiSection) {
                    int splitCol = labelLastCol + 1;
                    for (com.divudi.core.data.PaymentMethod sm : section.getSplitMethods()) {
                        setCell(subtotalRow, splitCol++, section.getSplitTotal(sm), st.totalAmount);
                    }
                    setCell(subtotalRow, splitCol, section.getCollectionTotal(), st.totalAmount);
                }
                setCell(subtotalRow, hosCol, section.getHosFeeTotal(), st.totalAmount);
                setCell(subtotalRow, hosCol + 1, section.getDoctorFeeTotal(), st.totalAmount);
                setCell(subtotalRow, hosCol + 2, section.getTotalAmount(), st.totalAmount);
                currentRow++;

                // Blank row
                currentRow++;
            }
        } else if (!wrapperDto.hasDoctorVoucherPayments()) {
            Row noDataRow = dataSheet.createRow(currentRow++);
            Cell noDataCell = noDataRow.createCell(0);
            noDataCell.setCellValue("No bills match the selected filters for this shift.");
            noDataCell.setCellStyle(st.metaValue);
            currentRow++;
        }

        // Same blocks as the print preview, below the detail tables
        currentRow = writeAppointmentDateSummary(dataSheet, st, wrapperDto, longDate, currentRow);
        currentRow = writeDoctorVoucherPayments(dataSheet, st, wrapperDto, longDate, longDateTime, currentRow);
        currentRow = writeShiftEndCollectionSummary(dataSheet, st, currentRow, wrapperDto);
        writeSignatureBlock(dataSheet, st, currentRow + 2, detailLastCol);

        int[] detailWidths = {8, 22, 16, 22, 28, 26, 16, 16, 16, 16, 16, 16, 16, 16};
        for (int c = 0; c <= detailLastCol; c++) {
            dataSheet.setColumnWidth(c, (c < detailWidths.length ? detailWidths[c] : 16) * 256);
        }
        setupSummaryCollectionPrint(dataSheet, detailLastCol);

        if (wrapperDto.getSummeryDtos() != null && !wrapperDto.getSummeryDtos().isEmpty()) {

            XSSFSheet summarySheet = workbook.createSheet("Summary View");
            int summaryMethodCount = wrapperDto.getSummaryMethods() != null ? wrapperDto.getSummaryMethods().size() : 0;
            int summaryLastCol = Math.max(5 + summaryMethodCount, 7);

            int summaryRowIndex = writeSummaryCollectionHeader(summarySheet, st, wrapperDto, filter, longDateTime, summaryLastCol);
            summaryRowIndex = writeAppointmentDateSummary(summarySheet, st, wrapperDto, longDate, summaryRowIndex);
            summaryRowIndex = writeShiftEndCollectionSummary(summarySheet, st, summaryRowIndex, wrapperDto);
            writeSignatureBlock(summarySheet, st, summaryRowIndex + 2, summaryLastCol);

            int[] summaryWidths = {8, 18, 18, 18, 18, 18};
            for (int c = 0; c <= summaryLastCol; c++) {
                summarySheet.setColumnWidth(c, (c < summaryWidths.length ? summaryWidths[c] : 18) * 256);
            }
            setupSummaryCollectionPrint(summarySheet, summaryLastCol);
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        workbook.write(outputStream);
        workbook.close();

        byte[] bytes = outputStream.toByteArray();
        InputStream inputStream = new ByteArrayInputStream(bytes);

        excelSc = DefaultStreamedContent.builder()
                .name(((fileName != null && !fileName.isEmpty()) ? fileName : "Report") + ".xlsx")
                .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .stream(() -> inputStream)
                .build();

        return excelSc;
    }

    /**
     * Cell styles for the channel Summary Collection Report workbook, modelled
     * on its print preview: grey title bars, bordered tables, bold totals.
     */
    private static class SummaryCollectionStyles {

        final CellStyle title;
        final CellStyle subtitle;
        final CellStyle metaLabel;
        final CellStyle metaValue;
        final CellStyle sectionHeader;
        final CellStyle columnHeader;
        final CellStyle text;
        final CellStyle textCenter;
        final CellStyle countCenter;
        final CellStyle count;
        final CellStyle amount;
        final CellStyle amountBold;
        final CellStyle statusReversed;
        final CellStyle totalText;
        final CellStyle totalCount;
        final CellStyle totalAmount;
        final CellStyle grandTotalText;
        final CellStyle grandTotalAmount;
        final CellStyle signature;

        SummaryCollectionStyles(XSSFWorkbook wb) {
            org.apache.poi.ss.usermodel.Font titleFont = wb.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            org.apache.poi.ss.usermodel.Font subtitleFont = wb.createFont();
            subtitleFont.setBold(true);
            subtitleFont.setFontHeightInPoints((short) 12);
            org.apache.poi.ss.usermodel.Font bold = wb.createFont();
            bold.setBold(true);
            org.apache.poi.ss.usermodel.Font red = wb.createFont();
            red.setColor(IndexedColors.RED.getIndex());

            short amountFormat = wb.createDataFormat().getFormat("#,##0.00");
            short countFormat = wb.createDataFormat().getFormat("#,##0");

            title = wb.createCellStyle();
            title.setFont(titleFont);
            title.setAlignment(HorizontalAlignment.CENTER);

            subtitle = wb.createCellStyle();
            subtitle.setFont(subtitleFont);
            subtitle.setAlignment(HorizontalAlignment.CENTER);
            subtitle.setBorderBottom(BorderStyle.THIN);

            metaLabel = wb.createCellStyle();
            metaLabel.setFont(bold);

            metaValue = wb.createCellStyle();

            sectionHeader = bordered(wb);
            sectionHeader.setFont(bold);
            fill(sectionHeader, new byte[]{(byte) 0xE9, (byte) 0xEC, (byte) 0xEF});

            columnHeader = bordered(wb);
            columnHeader.setFont(bold);
            columnHeader.setAlignment(HorizontalAlignment.CENTER);
            columnHeader.setVerticalAlignment(VerticalAlignment.CENTER);
            columnHeader.setWrapText(true);
            fill(columnHeader, new byte[]{(byte) 0xF2, (byte) 0xF2, (byte) 0xF2});

            text = bordered(wb);
            text.setVerticalAlignment(VerticalAlignment.TOP);
            text.setWrapText(true);

            textCenter = bordered(wb);
            textCenter.setAlignment(HorizontalAlignment.CENTER);
            textCenter.setVerticalAlignment(VerticalAlignment.TOP);

            countCenter = bordered(wb);
            countCenter.setAlignment(HorizontalAlignment.CENTER);
            countCenter.setVerticalAlignment(VerticalAlignment.TOP);

            count = bordered(wb);
            count.setDataFormat(countFormat);

            amount = bordered(wb);
            amount.setDataFormat(amountFormat);
            amount.setVerticalAlignment(VerticalAlignment.TOP);

            amountBold = bordered(wb);
            amountBold.setDataFormat(amountFormat);
            amountBold.setFont(bold);
            amountBold.setVerticalAlignment(VerticalAlignment.TOP);

            statusReversed = bordered(wb);
            statusReversed.setAlignment(HorizontalAlignment.CENTER);
            statusReversed.setVerticalAlignment(VerticalAlignment.TOP);
            statusReversed.setFont(red);

            totalText = bordered(wb);
            totalText.setFont(bold);

            totalCount = bordered(wb);
            totalCount.setFont(bold);
            totalCount.setDataFormat(countFormat);

            totalAmount = bordered(wb);
            totalAmount.setFont(bold);
            totalAmount.setDataFormat(amountFormat);

            byte[] grey = {(byte) 0xF2, (byte) 0xF2, (byte) 0xF2};
            grandTotalText = bordered(wb);
            grandTotalText.setFont(bold);
            fill(grandTotalText, grey);

            grandTotalAmount = bordered(wb);
            grandTotalAmount.setFont(bold);
            grandTotalAmount.setDataFormat(amountFormat);
            fill(grandTotalAmount, grey);

            signature = wb.createCellStyle();
            signature.setAlignment(HorizontalAlignment.CENTER);
            signature.setBorderTop(BorderStyle.THIN);
        }

        private static CellStyle bordered(XSSFWorkbook wb) {
            CellStyle s = wb.createCellStyle();
            s.setBorderTop(BorderStyle.THIN);
            s.setBorderBottom(BorderStyle.THIN);
            s.setBorderLeft(BorderStyle.THIN);
            s.setBorderRight(BorderStyle.THIN);
            return s;
        }

        private static void fill(CellStyle s, byte[] rgb) {
            ((org.apache.poi.xssf.usermodel.XSSFCellStyle) s).setFillForegroundColor(new org.apache.poi.xssf.usermodel.XSSFColor(rgb, null));
            s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
    }

    /**
     * Writes the institution, report title and cashier / shift details rows of
     * the channel Summary Collection Report and returns the next free row.
     */
    private int writeSummaryCollectionHeader(XSSFSheet sheet, SummaryCollectionStyles st, ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto, Map<String, Object> filter, SimpleDateFormat longDateTime, int lastCol) {
        int rowIndex = 0;

        Row institutionRow = sheet.createRow(rowIndex);
        Cell institutionCell = institutionRow.createCell(0);
        institutionCell.setCellValue(sessionController.getInstitution() != null
                ? sessionController.getInstitution().getName()
                : "Institution");
        institutionCell.setCellStyle(st.title);
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, lastCol));
        rowIndex++;

        Row titleRow = sheet.createRow(rowIndex);
        fillRow(titleRow, 0, lastCol, st.subtitle);
        titleRow.getCell(0).setCellValue("Summary Collection Report");
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, lastCol));
        rowIndex++;
        rowIndex++;

        Row metaRow1 = sheet.createRow(rowIndex++);
        setMeta(metaRow1, 0, "Cashier", wrapperDto.getCashierUserName(), st);
        setMeta(metaRow1, 3, "Shift Start", wrapperDto.getShiftStartAt() != null ? longDateTime.format(wrapperDto.getShiftStartAt()) : "", st);
        setMeta(metaRow1, 5, "Shift End", wrapperDto.getShiftEndAt() != null ? longDateTime.format(wrapperDto.getShiftEndAt()) : "Not Ended", st);

        Row metaRow2 = sheet.createRow(rowIndex++);
        setMeta(metaRow2, 0, "Processed By", wrapperDto.getProcessedBy(), st);
        setMeta(metaRow2, 3, "Processed At", wrapperDto.getProcessDate() != null ? longDateTime.format(wrapperDto.getProcessDate()) : "", st);

        if (filter != null && !filter.isEmpty()) {
            Row filterRow = sheet.createRow(rowIndex++);
            setMeta(filterRow, 0, "Category", filter.get("Category") != null ? filter.get("Category").toString() : "All", st);
            setMeta(filterRow, 3, "Payment Method", filter.get("Payment Method") != null ? filter.get("Payment Method").toString() : "All", st);
        }

        return rowIndex + 1;
    }

    /**
     * Writes the "Summary by Appointment Date" table of the channel Summary
     * Collection Report and returns the next free row.
     */
    private int writeAppointmentDateSummary(XSSFSheet sheet, SummaryCollectionStyles st, ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto, SimpleDateFormat longDate, int rowIndex) {
        if (wrapperDto.getSummeryDtos() == null || wrapperDto.getSummeryDtos().isEmpty()) {
            return rowIndex;
        }

        List<com.divudi.core.data.PaymentMethod> summaryMethods = wrapperDto.getSummaryMethods() != null
                ? wrapperDto.getSummaryMethods()
                : new java.util.ArrayList<com.divudi.core.data.PaymentMethod>();
        Map<com.divudi.core.data.PaymentMethod, String> collectionLabels = new LinkedHashMap<>();
        Map<com.divudi.core.data.PaymentMethod, Double> collectionAmounts = new LinkedHashMap<>();
        if (wrapperDto.getCollections() != null) {
            for (ChannelReportController.PaymentMethodCollectionDto c : wrapperDto.getCollections()) {
                collectionLabels.put(c.getPaymentMethod(), c.getLabel());
                collectionAmounts.put(c.getPaymentMethod(), c.getAmount());
            }
        }

        String[] headers = {"Serial", "Appointment Date", "Total Appointments", "Total Amount", "Total Doc Fee", "Total Hospital Fee"};
        int lastCol = headers.length + summaryMethods.size() - 1;

        Row titleRow = sheet.createRow(rowIndex);
        fillRow(titleRow, 0, lastCol, st.sectionHeader);
        titleRow.getCell(0).setCellValue("Summary by Appointment Date");
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, lastCol));
        rowIndex++;

        Row headerRow = sheet.createRow(rowIndex++);
        int hc = 0;
        for (; hc < headers.length; hc++) {
            setCell(headerRow, hc, headers[hc], st.columnHeader);
        }
        for (com.divudi.core.data.PaymentMethod sm : summaryMethods) {
            String lbl = collectionLabels.get(sm);
            setCell(headerRow, hc++, lbl != null ? lbl : sm.getLabel(), st.columnHeader);
        }

        int serial = 1;
        for (ChannelReportController.ChannelIncomeSummeryDto dto : wrapperDto.getSummeryDtos()) {
            Row row = sheet.createRow(rowIndex++);
            int col = 0;
            setCell(row, col++, serial++, st.countCenter);
            setCell(row, col++, dto.getAppoimentDate() != null ? longDate.format(dto.getAppoimentDate()) : "", st.textCenter);
            setCell(row, col++, dto.getTotalActiveAppoinments(), st.count);
            setCell(row, col++, dto.getTotalAmount(), st.amountBold);
            setCell(row, col++, dto.getTotalDocFee(), st.amount);
            setCell(row, col++, dto.getTotalHosFee(), st.amount);
            for (com.divudi.core.data.PaymentMethod sm : summaryMethods) {
                setCell(row, col++, dto.getMethodTotal(sm), st.amount);
            }
        }

        // Footer (totals)
        Row footer = sheet.createRow(rowIndex);
        fillRow(footer, 0, lastCol, st.totalText);
        footer.getCell(0).setCellValue("Total");
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, 1));
        setCell(footer, 2, wrapperDto.getTotalValidAppoinments(), st.totalCount);
        setCell(footer, 3, wrapperDto.getAllTotalAmount(), st.totalAmount);
        setCell(footer, 4, wrapperDto.getAllDoctorFeeTotal(), st.totalAmount);
        setCell(footer, 5, wrapperDto.getAllHosFeeTotal(), st.totalAmount);
        int fc = headers.length;
        for (com.divudi.core.data.PaymentMethod sm : summaryMethods) {
            Double amt = collectionAmounts.get(sm);
            setCell(footer, fc++, amt != null ? amt : 0.0, st.totalAmount);
        }
        rowIndex++;

        return rowIndex + 1;
    }

    /**
     * Writes the "Doctor Voucher Payments" block of the channel Summary Collection
     * Report with the same columns as the print preview. Nothing is written when
     * the shift has no doctor payments (#26849).
     */
    private int writeDoctorVoucherPayments(XSSFSheet sheet, SummaryCollectionStyles st, ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto, SimpleDateFormat longDate, SimpleDateFormat longDateTime, int rowIndex) {
        if (!wrapperDto.hasDoctorVoucherPayments()) {
            return rowIndex;
        }

        String[] headers = {"Serial", "Paid At", "Bill No", "Type", "Doctor", "Session", "Payment Method", "Amount"};
        int lastCol = headers.length - 1;

        Row titleRow = sheet.createRow(rowIndex);
        fillRow(titleRow, 0, lastCol, st.sectionHeader);
        titleRow.getCell(0).setCellValue("Doctor Voucher Payments");
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, lastCol));
        rowIndex++;

        Row headerRow = sheet.createRow(rowIndex++);
        for (int i = 0; i < headers.length; i++) {
            setCell(headerRow, i, headers[i], st.columnHeader);
        }

        int serial = 1;
        for (ChannelReportController.DoctorVoucherPaymentDto dp : wrapperDto.getDoctorVoucherPayments()) {
            Row row = sheet.createRow(rowIndex++);
            int col = 0;
            setCell(row, col++, serial++, st.countCenter);
            setCell(row, col++, dp.getPaidAt() != null ? longDateTime.format(dp.getPaidAt()) : "", st.textCenter);
            setCell(row, col++, dp.getBillDeptId(), st.textCenter);
            boolean cancelledPayment = dp.isCancelled() && !dp.isCancellation();
            String type = cancelledPayment ? dp.getType() + " (Cancelled)" : dp.getType();
            setCell(row, col++, type, dp.isCancellation() || cancelledPayment ? st.statusReversed : st.textCenter);
            setCell(row, col++, dp.getDoctorName(), st.text);
            String session = dp.getSessionDate() != null ? longDate.format(dp.getSessionDate()) : "";
            if (dp.getSessionName() != null && !dp.getSessionName().isEmpty()) {
                session = session.isEmpty() ? dp.getSessionName() : session + " - " + dp.getSessionName();
            }
            setCell(row, col++, session, st.text);
            setCell(row, col++, dp.getPaymentMethod() != null ? dp.getPaymentMethod().getLabel() : "", st.textCenter);
            setCell(row, col++, dp.getAmount(), st.amountBold);
        }

        // Footer (total = the Doctor Voucher Payments summary line)
        Row footer = sheet.createRow(rowIndex);
        fillRow(footer, 0, lastCol, st.totalText);
        footer.getCell(0).setCellValue("Total");
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, lastCol - 1));
        setCell(footer, lastCol, wrapperDto.getDoctorVoucherPaymentTotal(), st.totalAmount);
        rowIndex++;

        return rowIndex + 1;
    }

    /**
     * Writes the "Shift End Collection Summary" block of the channel Summary
     * Collection Report with the same rows and labels as the print preview.
     */
    private int writeShiftEndCollectionSummary(XSSFSheet sheet, SummaryCollectionStyles st, int rowIndex, ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto) {
        // Label spans columns 0-3, value sits in column 4
        int valueCol = 4;

        Row titleRow = sheet.createRow(rowIndex);
        fillRow(titleRow, 0, valueCol, st.sectionHeader);
        titleRow.getCell(0).setCellValue("Shift End Collection Summary");
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, valueCol));
        rowIndex++;

        // {label, value, isAmount}
        List<Object[]> lines = new java.util.ArrayList<>();
        if (wrapperDto.getCollections() != null) {
            for (ChannelReportController.PaymentMethodCollectionDto c : wrapperDto.getCollections()) {
                lines.add(new Object[]{"Total " + c.getLabel() + " Collection", c.getAmount(), true});
            }
        }
        int grandTotalLine = lines.size();
        lines.add(new Object[]{"Grand Total Collection", wrapperDto.getGrandCollectionTotal(), true});
        // Separate line; not deducted from Grand Total Collection (#26849)
        lines.add(new Object[]{"Doctor Voucher Payments", wrapperDto.getDoctorVoucherPaymentTotal(), true});
        lines.add(new Object[]{"Total Valid Appointments", wrapperDto.getTotalValidAppoinments(), false});
        lines.add(new Object[]{"Cancel and Refund Collection", wrapperDto.getAllCancelTotal() + wrapperDto.getAllRefundTotal(), true});
        lines.add(new Object[]{"Total Cancel Appointments", wrapperDto.getAllCancelAppoinments(), false});
        lines.add(new Object[]{"Total Refund Appointments", wrapperDto.getAllRefundAppoinments(), false});
        lines.add(new Object[]{"Total Cancel And Refund Appointments", wrapperDto.getAllCancelAppoinments() + wrapperDto.getAllRefundAppoinments(), false});

        for (int i = 0; i < lines.size(); i++) {
            Object[] line = lines.get(i);
            boolean grand = i == grandTotalLine;
            Row row = sheet.createRow(rowIndex);
            fillRow(row, 0, valueCol - 1, grand ? st.grandTotalText : st.totalText);
            row.getCell(0).setCellValue((String) line[0]);
            sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, valueCol - 1));
            CellStyle valueStyle = grand ? st.grandTotalAmount : ((Boolean) line[2] ? st.totalAmount : st.totalCount);
            setCell(row, valueCol, ((Number) line[1]).doubleValue(), valueStyle);
            rowIndex++;
        }
        return rowIndex;
    }

    /**
     * Writes the cashier / handover / received-by signature lines that close
     * the printed Summary Collection Report.
     */
    private void writeSignatureBlock(XSSFSheet sheet, SummaryCollectionStyles st, int rowIndex, int lastCol) {
        String[] labels = {"Cashier Signature", "Handover Date / Time", "Received By (Name & Signature)"};
        int span = Math.max((lastCol + 1) / 3, 1);
        Row row = sheet.createRow(rowIndex);
        for (int i = 0; i < labels.length; i++) {
            int first = i * span;
            int last = (i == labels.length - 1) ? Math.max(lastCol, first) : first + span - 1;
            // Leave a one-column gap between signature lines
            int lineLast = (i == labels.length - 1) ? last : Math.max(first, last - 1);
            fillRow(row, first, lineLast, st.signature);
            row.getCell(first).setCellValue(labels[i]);
            if (lineLast > first) {
                sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, first, lineLast));
            }
        }
    }

    /**
     * A4 landscape, fit to one page wide, header rows repeated, as the print.
     */
    private void setupSummaryCollectionPrint(XSSFSheet sheet, int lastCol) {
        sheet.getPrintSetup().setPaperSize(org.apache.poi.ss.usermodel.PrintSetup.A4_PAPERSIZE);
        sheet.getPrintSetup().setLandscape(true);
        sheet.setFitToPage(true);
        sheet.getPrintSetup().setFitWidth((short) 1);
        sheet.getPrintSetup().setFitHeight((short) 0);
        sheet.setHorizontallyCenter(true);
        sheet.getFooter().setRight("Page &P of &N");
        sheet.getWorkbook().setPrintArea(sheet.getWorkbook().getSheetIndex(sheet), 0, lastCol, 0, Math.max(sheet.getLastRowNum(), 0));
    }

    private void fillRow(Row row, int firstCol, int lastCol, CellStyle style) {
        for (int c = firstCol; c <= lastCol; c++) {
            Cell cell = row.getCell(c) != null ? row.getCell(c) : row.createCell(c);
            cell.setCellStyle(style);
        }
    }

    private void setCell(Row row, int col, String value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value != null ? value : "");
        cell.setCellStyle(style);
    }

    private void setCell(Row row, int col, double value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private void setMeta(Row row, int col, String label, String value, SummaryCollectionStyles st) {
        setCell(row, col, label + " : " + (value != null ? value : ""), st.metaLabel);
    }

    /**
     * Inserts a report title row followed by one row per filter (label/value
     * pair) above whatever the PrimeFaces {@code p:dataExporter} has already
     * written to row 0, by shifting the existing rows down. Intended to be
     * called from a report controller's {@code postProcessor} method
     * (issue #17615).
     *
     * @param sheet the sheet the dataExporter already wrote the table into
     * @param reportTitle the report name to show as the header title
     * @param filterPairs ordered {label, value} pairs, e.g. {"Institution",
     * "All Institutions"}; always pass every filter the report supports,
     * using "All" / "No" for unset ones so the printed header is complete
     * @param mergeCol the last column index (0-based) the header rows should
     * span, e.g. the report's number of exported columns minus one
     */
    public void insertExcelReportHeader(Sheet sheet, String reportTitle, List<String[]> filterPairs, int mergeCol) {
        if (sheet == null) {
            return;
        }
        org.apache.poi.ss.usermodel.Workbook wb = sheet.getWorkbook();

        org.apache.poi.ss.usermodel.Font titleFont = wb.createFont();
        titleFont.setBold(true);
        titleFont.setFontHeightInPoints((short) 14);
        CellStyle titleStyle = wb.createCellStyle();
        titleStyle.setFont(titleFont);
        titleStyle.setAlignment(HorizontalAlignment.CENTER);

        org.apache.poi.ss.usermodel.Font labelFont = wb.createFont();
        labelFont.setBold(true);
        CellStyle labelStyle = wb.createCellStyle();
        labelStyle.setFont(labelFont);

        CellStyle valueStyle = wb.createCellStyle();

        int headerRows = 1 + (filterPairs != null ? filterPairs.size() : 0);
        if (sheet.getLastRowNum() >= 0) {
            sheet.shiftRows(0, sheet.getLastRowNum(), headerRows);
        }

        int rowIndex = 0;
        Row titleRow = sheet.createRow(rowIndex++);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue(reportTitle != null ? reportTitle : "");
        titleCell.setCellStyle(titleStyle);
        if (mergeCol > 0) {
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, mergeCol));
        }

        if (filterPairs != null) {
            for (String[] pair : filterPairs) {
                Row row = sheet.createRow(rowIndex);
                Cell labelCell = row.createCell(0);
                labelCell.setCellValue((pair[0] != null ? pair[0] : "") + ":");
                labelCell.setCellStyle(labelStyle);
                Cell valueCell = row.createCell(1);
                valueCell.setCellValue(pair.length > 1 && pair[1] != null ? pair[1] : "All");
                valueCell.setCellStyle(valueStyle);
                if (mergeCol > 1) {
                    sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 1, mergeCol));
                }
                rowIndex++;
            }
        }
    }

    /**
     * Appends a "Printed by ... / Printed at ..." row after the last row
     * currently on the sheet. Call this after {@link
     * #insertExcelReportHeader} (or standalone) from a report controller's
     * {@code postProcessor} method (issue #17615).
     *
     * @param sheet the sheet to append the footer row to
     * @param mergeCol the last column index (0-based) the footer row may use;
     * the "Printed at" cell is placed at column {@code min(4, mergeCol)}
     */
    public void appendExcelPrintedByFooter(Sheet sheet, int mergeCol) {
        if (sheet == null) {
            return;
        }
        org.apache.poi.ss.usermodel.Workbook wb = sheet.getWorkbook();
        CellStyle footerStyle = wb.createCellStyle();
        org.apache.poi.ss.usermodel.Font footerFont = wb.createFont();
        footerFont.setFontHeightInPoints((short) 9);
        footerStyle.setFont(footerFont);

        String userName = sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getName() : "";
        String printedTime = new SimpleDateFormat(sessionController.getApplicationPreference().getLongDateTimeFormat()).format(new Date());

        int rowIndex = sheet.getLastRowNum() + 2;
        Row footerRow = sheet.createRow(rowIndex);

        Cell printedByCell = footerRow.createCell(0);
        printedByCell.setCellStyle(footerStyle);

        int printedAtCol = Math.min(4, mergeCol);
        if (printedAtCol == 0) {
            printedByCell.setCellValue("Printed by: " + userName + "     Printed at: " + printedTime);
            return;
        }

        printedByCell.setCellValue("Printed by: " + userName);
        Cell printedAtCell = footerRow.createCell(printedAtCol);
        printedAtCell.setCellValue("Printed at: " + printedTime);
        printedAtCell.setCellStyle(footerStyle);
    }
}
