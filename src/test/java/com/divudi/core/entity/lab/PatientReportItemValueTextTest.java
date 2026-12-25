package com.divudi.core.entity.lab;

import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.InvestigationItemValueType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A text result (for example "&lt;2.3") of an item for numbers has no number.
 * The report shows its text. All other values show as before.
 */
public class PatientReportItemValueTextTest {

    private static PatientReportItemValue value(InvestigationItemType type, InvestigationItemValueType valueType,
            Double number, String text) {
        InvestigationItem ii = new InvestigationItem();
        ii.setIxItemType(type);
        ii.setIxItemValueType(valueType);
        PatientReportItemValue v = new PatientReportItemValue();
        v.setInvestigationItem(ii);
        v.setDoubleValue(number);
        v.setStrValue(text);
        return v;
    }

    private static String shown(Double number, String text) {
        return value(InvestigationItemType.Value, InvestigationItemValueType.Double, number, text).getDisplayValue();
    }

    @Test
    public void textResultIsShownWhenThereIsNoNumber() {
        assertEquals("<2.3", shown(null, "<2.3"));
        assertEquals("Positive", shown(null, " Positive "));
        assertEquals("----", shown(null, "----"));
        assertEquals("<2.3", value(InvestigationItemType.Value, InvestigationItemValueType.Long, null, "<2.3")
                .getDisplayValue());
    }

    @Test
    public void numberIsShownAsBeforeAndWinsOverTheText() {
        assertEquals("5.1", shown(5.1, "<2.3"));
        PatientReportItemValue v = value(InvestigationItemType.Value, InvestigationItemValueType.Double, 5.0, "<2.3");
        v.getInvestigationItem().setFormatString("0.00");
        assertEquals("5.00", v.getDisplayValue());
        assertEquals("", v.getTextWithoutNumber());
    }

    @Test
    public void numberThatTheUserClearedDoesNotComeBack() {
        assertEquals("", shown(null, "5.1"));
        assertEquals("", shown(null, " 13 "));
    }

    @Test
    public void noTextShowsNothing() {
        assertEquals("", shown(null, null));
        assertEquals("", shown(null, "  "));
        assertEquals("", shown(null, "null"));
        assertEquals("", new PatientReportItemValue().getTextWithoutNumber());
    }

    @Test
    public void onlyResultItemsForNumbersShowTheText() {
        for (InvestigationItemType type : new InvestigationItemType[]{InvestigationItemType.Flag,
            InvestigationItemType.DynamicLabel, InvestigationItemType.WarningFlag, InvestigationItemType.Calculation}) {
            assertEquals("", value(type, InvestigationItemValueType.Double, null, "Default text").getDisplayValue(), type.name());
        }
        PatientReportItemValue varchar = value(InvestigationItemType.Value, InvestigationItemValueType.Varchar, null, "Clear");
        assertEquals("", varchar.getTextWithoutNumber());
        assertEquals("Clear", varchar.getDisplayValue());
    }

    @Test
    public void getValueKeepsOnlyTheNumber() {
        assertEquals("", value(InvestigationItemType.Value, InvestigationItemValueType.Double, null, "<2.3").getValue());
    }
}
