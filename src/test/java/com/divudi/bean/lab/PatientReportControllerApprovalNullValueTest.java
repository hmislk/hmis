package com.divudi.bean.lab;

import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.InvestigationItemValueType;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A text result from an analyzer has no numeric value (null). The approval
 * check must not fail on it.
 */
public class PatientReportControllerApprovalNullValueTest {

    private PatientReport reportWithNumberItemAndNoNumber(boolean emptyBlocks) {
        InvestigationItem ii = new InvestigationItem();
        ii.setIxItemType(InvestigationItemType.Value);
        ii.setIxItemValueType(InvestigationItemValueType.Double);
        ii.setCanNotApproveIfValueIsAboveAbsoluteHighValue(true);
        ii.setCanNotApproveIfValueIsBelowAbsoluteLowValue(true);
        ii.setAbsoluteHighValue(100);
        ii.setAbsoluteLowValue(1);
        ii.setCanNotApproveIfValueIsEmpty(emptyBlocks);
        ii.setEmptyValueWarning("Enter a number");
        PatientReportItemValue v = new PatientReportItemValue();
        v.setInvestigationItem(ii);
        v.setStrValue("Positive");
        v.setDoubleValue(null);
        PatientReport r = new PatientReport();
        r.getPatientReportItemValues().add(v);
        return r;
    }

    @Test
    public void numberItemWithTextResultDoesNotFailTheApprovalCheck() {
        PatientReportController c = new PatientReportController();
        assertTrue(c.canApproveThePatientReport(reportWithNumberItemAndNoNumber(false)).isFlag());
    }

    @Test
    public void numberItemWithTextResultStillBlocksWhenEmptyBlocksApproval() {
        PatientReportController c = new PatientReportController();
        assertFalse(c.canApproveThePatientReport(reportWithNumberItemAndNoNumber(true)).isFlag());
    }
}
