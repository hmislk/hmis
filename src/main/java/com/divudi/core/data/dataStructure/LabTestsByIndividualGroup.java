package com.divudi.core.data.dataStructure;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * One staff member in the "Number of Tests Done by Individuals (MLT)" report:
 * the total test count, the rank, the share of all tests and, in the "By Test"
 * view, the count for each test.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class LabTestsByIndividualGroup implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;
    private String userName;
    private String staffName;
    private long total;
    private int rank;
    private double sharePercent;
    private final List<LabTestsByIndividualRow> tests = new ArrayList<>();

    public LabTestsByIndividualGroup() {
    }

    public LabTestsByIndividualGroup(Long userId, String userName, String staffName) {
        this.userId = userId;
        this.userName = userName;
        this.staffName = staffName;
    }

    public String getDisplayName() {
        if (staffName != null && !staffName.trim().isEmpty()) {
            return staffName;
        }
        return userName == null ? "" : userName;
    }

    public void addToTotal(Long count) {
        if (count != null) {
            total += count;
        }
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

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public int getRank() {
        return rank;
    }

    public void setRank(int rank) {
        this.rank = rank;
    }

    public double getSharePercent() {
        return sharePercent;
    }

    public void setSharePercent(double sharePercent) {
        this.sharePercent = sharePercent;
    }

    public List<LabTestsByIndividualRow> getTests() {
        return tests;
    }

    public int getTestTypeCount() {
        return tests.size();
    }
}
