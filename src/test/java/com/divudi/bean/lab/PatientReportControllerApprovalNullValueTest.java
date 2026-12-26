package com.divudi.bean.lab;

import com.divudi.core.data.BooleanMessage;
import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.InvestigationItemValueType;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A text result from an analyzer has no numeric value (null). The approval
 * check gives the same outcome as when such a result was stored as 0.0.
 */
public class PatientReportControllerApprovalNullValueTest {

    private static BooleanMessage check(Double number, String text, boolean low, boolean high, boolean emptyBlocks) {
        InvestigationItem ii = new InvestigationItem();
        ii.setIxItemType(InvestigationItemType.Value);
        ii.setIxItemValueType(InvestigationItemValueType.Double);
        ii.setCanNotApproveIfValueIsBelowAbsoluteLowValue(low);
        ii.setCanNotApproveIfValueIsAboveAbsoluteHighValue(high);
        ii.setAbsoluteLowValue(4);
        ii.setAbsoluteHighValue(100);
        ii.setCanNotApproveIfValueIsEmpty(emptyBlocks);
        ii.setEmptyValueWarning("Enter a number");
        ii.setBelowAbsoluteWarning("Below the low limit");
        ii.setAboveAbsoluteWarning("Above the high limit");
        PatientReportItemValue v = new PatientReportItemValue();
        v.setInvestigationItem(ii);
        v.setStrValue(text);
        v.setDoubleValue(number);
        PatientReport r = new PatientReport();
        r.getPatientReportItemValues().add(v);
        return new PatientReportController().canApproveThePatientReport(r);
    }

    @Test
    public void textResultWithLowLimitIsBlockedWithTheBelowLimitWarning() {
        BooleanMessage bm = check(null, "Positive", true, false, false);
        assertFalse(bm.isFlag());
        assertTrue(bm.getMessage().contains("Below the low limit"));
    }

    @Test
    public void textResultWithOnlyHighLimitIsApproved() {
        assertTrue(check(null, "Positive", false, true, false).isFlag());
    }

    @Test
    public void textResultIsNotEmptyWhenEmptyBlocksApproval() {
        assertTrue(check(null, "Positive", false, false, true).isFlag());
    }

    @Test
    public void itemWithNoValueAtAllStillBlocksWhenEmptyBlocksApproval() {
        BooleanMessage bm = check(null, null, false, false, true);
        assertFalse(bm.isFlag());
        assertTrue(bm.getMessage().contains("Enter a number"));
        assertFalse(check(null, "  ", false, false, true).isFlag());
    }

    @Test
    public void blankResultFromAnalyzerWithLowLimitIsBlockedWithoutException() {
        BooleanMessage bm = check(null, null, true, false, false);
        assertFalse(bm.isFlag());
        assertTrue(bm.getMessage().contains("Below the low limit"));
        assertTrue(check(null, null, false, true, false).isFlag());
    }

    @Test
    public void blankResultWithEmptyCheckAndLimitsGivesBothWarnings() {
        BooleanMessage bm = check(null, "", true, false, true);
        assertFalse(bm.isFlag());
        assertTrue(bm.getMessage().contains("Enter a number"));
        assertTrue(bm.getMessage().contains("Below the low limit"));
    }

    @Test
    public void numericResultsAreComparedWithTheLimits() {
        assertFalse(check(2.0, "2", true, true, false).isFlag());
        assertFalse(check(150.0, "150", true, true, false).isFlag());
        assertTrue(check(50.0, "50", true, true, false).isFlag());
    }

    @Test
    public void numberThatTheUserClearedIsEmpty() {
        BooleanMessage bm = check(null, "5.1", false, false, true);
        assertFalse(bm.isFlag());
        assertTrue(bm.getMessage().contains("Enter a number"));
    }
}
