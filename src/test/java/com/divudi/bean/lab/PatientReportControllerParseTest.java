package com.divudi.bean.lab;

import com.divudi.core.data.InvestigationItemValueType;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientReportItemValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

public class PatientReportControllerParseTest {

    @Test
    public void plainAndCommaNumbersParse() {
        assertEquals(12.5, PatientReportController.parseTypedNumber(" 12.5 "));
        assertEquals(1234.5, PatientReportController.parseTypedNumber("1,234.5"));
        assertEquals(0.0, PatientReportController.parseTypedNumber("0"));
    }

    @Test
    public void nonNumericTextIsNull() {
        assertNull(PatientReportController.parseTypedNumber(null));
        assertNull(PatientReportController.parseTypedNumber(""));
        assertNull(PatientReportController.parseTypedNumber("<0.001"));
        assertNull(PatientReportController.parseTypedNumber(">100"));
        assertNull(PatientReportController.parseTypedNumber("NaN"));
        assertNull(PatientReportController.parseTypedNumber("Infinity"));
    }

    @Test
    public void emptyFormattedDoubleItemStaysEmpty() {
        PatientReportController controller = new PatientReportController();
        InvestigationItem item = new InvestigationItem();
        item.setIxItemValueType(InvestigationItemValueType.Double);
        item.setFormatString("#,##0.00");

        PatientReportItemValue priv = new PatientReportItemValue();
        priv.setInvestigationItem(item);
        priv.setDoubleValue(null);
        priv.setStrValue(null);

        controller.applyTypedValue(priv);

        assertNull(priv.getDoubleValue());
        assertNull(priv.getStrValue());
    }

    @Test
    public void nonEmptyFormattedDoubleItemFormatsNormally() {
        PatientReportController controller = new PatientReportController();
        InvestigationItem item = new InvestigationItem();
        item.setIxItemValueType(InvestigationItemValueType.Double);
        item.setFormatString("#,##0.00");

        PatientReportItemValue priv = new PatientReportItemValue();
        priv.setInvestigationItem(item);
        priv.setDoubleValue(12.345);

        controller.applyTypedValue(priv);

        assertEquals(12.35, priv.getDoubleValue());
        assertEquals("12.35", priv.getStrValue());
    }
}
