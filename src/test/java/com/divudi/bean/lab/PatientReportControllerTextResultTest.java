package com.divudi.bean.lab;

import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.InvestigationItemValueType;
import com.divudi.core.data.InvestigationReportType;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A text result of an item for numbers in the e-mail, in an HTML template
 * report and in the calculation.
 */
public class PatientReportControllerTextResultTest {

    private static PatientReportItemValue value(Double number, String text) {
        InvestigationItem ii = new InvestigationItem();
        ii.setId(5L);
        ii.setName("TSH");
        ii.setIxItemType(InvestigationItemType.Value);
        ii.setIxItemValueType(InvestigationItemValueType.Double);
        PatientReportItemValue v = new PatientReportItemValue();
        v.setInvestigationItem(ii);
        v.setDoubleValue(number);
        v.setStrValue(text);
        return v;
    }

    @Test
    public void emailShowsTheEscapedTextAndNeverTheWordNull() {
        assertEquals("5.1", PatientReportController.numberOrTextForHtml(value(5.1, "5.1")));
        assertEquals("&lt;2.3", PatientReportController.numberOrTextForHtml(value(null, "<2.3")));
        assertEquals("", PatientReportController.numberOrTextForHtml(value(null, null)));
        assertEquals("", PatientReportController.numberOrTextForHtml(value(null, "5.1")));
    }

    @Test
    public void calculationKeepsATextResult() {
        PatientReportItemValue v = value(null, "<2.3");
        v.getInvestigationItem().setFormatString("0.0");
        PatientReportController.applyTypedValue(v);
        assertNull(v.getDoubleValue());
        assertEquals("<2.3", v.getStrValue());
    }

    @Test
    public void calculationFormatsANumberAndKeepsAnEmptyValueEmpty() {
        PatientReportItemValue number = value(5.14, "5.14");
        number.getInvestigationItem().setFormatString("0.0");
        PatientReportController.applyTypedValue(number);
        assertEquals(5.1, number.getDoubleValue());
        assertEquals("5.1", number.getStrValue());
        PatientReportItemValue empty = value(null, null);
        empty.getInvestigationItem().setFormatString("0.0");
        PatientReportController.applyTypedValue(empty);
        assertNull(empty.getDoubleValue());
        assertNull(empty.getStrValue());
        // The user cleared a saved number: its old text goes too, because charts read it as a fallback
        PatientReportItemValue cleared = value(null, "5.1");
        cleared.getInvestigationItem().setFormatString("0.0");
        PatientReportController.applyTypedValue(cleared);
        assertNull(cleared.getDoubleValue());
        assertNull(cleared.getStrValue());
    }

    private static PatientReportController withTemplateReport(PatientReportItemValue result) throws Exception {
        InvestigationItem html = new InvestigationItem();
        html.setId(6L);
        html.setIxItemType(InvestigationItemType.Html);
        html.setHtmltext("<p>TSH {TSH}</p>");
        Investigation ix = new Investigation();
        ix.setReportType(InvestigationReportType.HtmlTemplate);
        ix.getReportItems().add(html);
        PatientReportItemValue htmlValue = new PatientReportItemValue();
        htmlValue.setInvestigationItem(html);
        PatientReport r = new PatientReport();
        r.setItem(ix);
        r.getPatientReportItemValues().add(result);
        r.getPatientReportItemValues().add(htmlValue);
        PatientReportController c = new PatientReportController();
        Field f = PatientReportController.class.getDeclaredField("currentPatientReport");
        f.setAccessible(true);
        f.set(c, r);
        return c;
    }

    @Test
    public void htmlTemplateShowsTheEscapedText() throws Exception {
        assertEquals("<p>TSH &lt;2.3</p>", withTemplateReport(value(null, "<2.3")).getHtmlTemplateContent());
        assertEquals("<p>TSH 5.10</p>", withTemplateReport(value(5.1, "5.1")).getHtmlTemplateContent());
        assertEquals("<p>TSH </p>", withTemplateReport(value(null, "5.1")).getHtmlTemplateContent());
    }

    @Test
    public void savedHtmlTemplateHasTheEscapedText() throws Exception {
        PatientReportController c = withTemplateReport(value(null, "<b>x</b>"));
        c.updateTemplate();
        assertEquals("<p>TSH &lt;b&gt;x&lt;/b&gt;</p>",
                c.getCurrentPatientReport().getPatientReportItemValues().get(1).getLobValue());
    }
}
