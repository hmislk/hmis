package com.divudi.bean.pharmacy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class StockTakeVarianceExportFormatTest {

    @Test
    void onlyRateColumnsGetFourDecimals() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            XSSFSheet sheet = workbook.createSheet();
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Cost Rate");
            header.createCell(1).setCellValue("Sum of Variances at Cost Rate");
            Row data = sheet.createRow(1);
            data.createCell(0).setCellValue(1234.5678);
            data.createCell(1).setCellValue(10.5);

            new PharmacyStockTakeController().formatRateColumnsInExport(workbook);

            assertEquals("#,##0.0000", data.getCell(0).getCellStyle().getDataFormatString());
            assertEquals("General", data.getCell(1).getCellStyle().getDataFormatString());
            assertEquals("Cost Rate", header.getCell(0).getStringCellValue());
        }
    }
}
