package com.divudi.core.data.lab;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import java.io.Serializable;

/**
 * The display texts of the pending approval note of a lab report. Holds texts
 * only, no entity. A text that is not known is null and shows as blank.
 */
public class PendingReportNote implements Serializable {

    private static final long serialVersionUID = 1L;

    private String institutionName;
    private String patientName;
    private String testName;
    private String billNo;

    public PendingReportNote(PatientReport report) {
        PatientInvestigation pi = report == null ? null : report.getPatientInvestigation();
        if (pi == null) {
            return;
        }
        if (pi.getInvestigation() != null) {
            testName = pi.getInvestigation().getName();
        }
        Bill bill = pi.getBillItem() == null ? null : pi.getBillItem().getBill();
        if (bill == null) {
            return;
        }
        billNo = bill.getDeptId();
        if (bill.getInstitution() != null) {
            institutionName = bill.getInstitution().getChequePrintingName();
        }
        if (bill.getPatient() != null && bill.getPatient().getPerson() != null) {
            patientName = bill.getPatient().getPerson().getNameWithTitle();
        }
    }

    public String getInstitutionName() {
        return institutionName;
    }

    public String getPatientName() {
        return patientName;
    }

    public String getTestName() {
        return testName;
    }

    public String getBillNo() {
        return billNo;
    }
}
