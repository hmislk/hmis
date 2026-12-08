package com.divudi.core.data.dto;

import com.divudi.core.data.LoyaltyEntryType;
import java.io.Serializable;
import java.util.Date;

/**
 * One row of the loyalty points ledger report (issue #26611). Filled by a
 * JPQL constructor query in LoyaltyPointService.
 */
public class LoyaltyLedgerRowDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long entryId;
    private Date createdAt;
    private Long patientId;
    private String patientCode;
    private String patientName;
    private LoyaltyEntryType entryType;
    private Long points;
    private String billNumber;
    private String comments;
    private String createrName;

    public LoyaltyLedgerRowDTO() {
    }

    public LoyaltyLedgerRowDTO(Long entryId, Date createdAt, Long patientId, String patientCode,
            String patientName, LoyaltyEntryType entryType, Long points, String billNumber,
            String comments, String createrName) {
        this.entryId = entryId;
        this.createdAt = createdAt;
        this.patientId = patientId;
        this.patientCode = patientCode;
        this.patientName = patientName;
        this.entryType = entryType;
        this.points = points;
        this.billNumber = billNumber;
        this.comments = comments;
        this.createrName = createrName;
    }

    public Long getEntryId() {
        return entryId;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public Long getPatientId() {
        return patientId;
    }

    public String getPatientCode() {
        return patientCode;
    }

    public String getPatientName() {
        return patientName;
    }

    public LoyaltyEntryType getEntryType() {
        return entryType;
    }

    public Long getPoints() {
        return points;
    }

    public String getBillNumber() {
        return billNumber;
    }

    public String getComments() {
        return comments;
    }

    public String getCreaterName() {
        return createrName;
    }
}
