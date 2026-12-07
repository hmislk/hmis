package com.divudi.core.data.dataStructure;

import java.io.Serializable;

/**
 * One row of the "Number of Tests Done by Individuals (MLT)" report: the
 * number of lab tests a user entered results for, or approved, in a period.
 * In the "By Test" view each row is one user and one test.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class LabTestsByIndividualRow implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;
    private String userName;
    private String staffName;
    private String testCode;
    private String testName;
    private Long count;

    public LabTestsByIndividualRow() {
    }

    // Used by the JPQL constructor query (summary view) in
    // com.divudi.bean.report.LabTestsByIndividualReportController#processReport()
    public LabTestsByIndividualRow(Long userId, String userName, String staffName, Long count) {
        this.userId = userId;
        this.userName = userName;
        this.staffName = staffName;
        this.count = count;
    }

    // Used by the JPQL constructor query (by-test view) in
    // com.divudi.bean.report.LabTestsByIndividualReportController#processReport()
    public LabTestsByIndividualRow(Long userId, String userName, String staffName, String testCode, String testName, Long count) {
        this.userId = userId;
        this.userName = userName;
        this.staffName = staffName;
        this.testCode = testCode;
        this.testName = testName;
        this.count = count;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public String getStaffName() {
        return staffName;
    }

    public void setStaffName(String staffName) {
        this.staffName = staffName;
    }

    public String getTestCode() {
        return testCode;
    }

    public void setTestCode(String testCode) {
        this.testCode = testCode;
    }

    public String getTestName() {
        return testName;
    }

    /**
     * Test name for display; "Unknown test" when the row has neither a test
     * name nor a test code.
     */
    public String getTestDisplayName() {
        if (testName == null && testCode == null) {
            return "Unknown test";
        }
        return testName == null ? "" : testName;
    }

    public void setTestName(String testName) {
        this.testName = testName;
    }

    public Long getCount() {
        return count;
    }

    public void setCount(Long count) {
        this.count = count;
    }
}
