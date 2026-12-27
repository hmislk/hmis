package com.divudi.bean.common;

import com.divudi.bean.lab.CommonReportItemController;
import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.InvestigationItemValueType;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.lab.CommonReportItem;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A text result of an item for numbers is printed in the PDF as plain text; it
 * is never read as HTML.
 */
public class PdfControllerTextResultTest {

    private static String pdfText(Double number, String text) throws Exception {
        InvestigationItem ii = new InvestigationItem();
        ii.setIxItemType(InvestigationItemType.Value);
        ii.setIxItemValueType(InvestigationItemValueType.Double);
        PatientReportItemValue v = new PatientReportItemValue();
        v.setInvestigationItem(ii);
        v.setDoubleValue(number);
        v.setStrValue(text);
        PatientReport r = new PatientReport();
        r.getPatientReportItemValues().add(v);
        PdfController controller = new PdfController();
        Field f = PdfController.class.getDeclaredField("commonReportItemController");
        f.setAccessible(true);
        f.set(controller, new CommonReportItemController() {
            @Override
            public List<CommonReportItem> listCommonRportItems(Category commonReportFormat) {
                return Collections.emptyList();
            }
        });
        try (PdfDocument pdf = new PdfDocument(new PdfReader(
                controller.createPdfForPatientReport(r).getStream().get()))) {
            return PdfTextExtractor.getTextFromPage(pdf.getPage(1)).trim();
        }
    }

    @Test
    public void textResultIsPrinted() throws Exception {
        assertEquals("<2.3", pdfText(null, "<2.3"));
        assertEquals("5.1", pdfText(5.1, "5.1"));
    }

    @Test
    public void textThatLooksLikeHtmlIsPrintedAsPlainText() throws Exception {
        assertEquals("<b>x</b>", pdfText(null, "<b>x</b>"));
    }
}
