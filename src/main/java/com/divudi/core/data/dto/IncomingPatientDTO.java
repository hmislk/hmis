package com.divudi.core.data.dto;

import java.io.Serializable;
import java.util.Date;

/**
 * One patient that waits for acceptance into the logged department. Used by
 * the Incoming tab of the Nursing Work Bench (#26799).
 */
public class IncomingPatientDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long transferRequestId;
    private Long admissionId;
    private String bhtNo;
    private String toRoomName;
    private String fromRoomName;
    private String fromDepartmentName;
    private Date initiatedAt;
    private Long fromPatientRoomId;

    public IncomingPatientDTO() {
    }

    // Used by the JPQL query in NursingWorkBenchController.loadIncomingList()
    public IncomingPatientDTO(Long transferRequestId, Long admissionId, String bhtNo,
            String toRoomName, Long fromPatientRoomId, String fromRoomName,
            String fromDepartmentName, Date initiatedAt) {
        this.transferRequestId = transferRequestId;
        this.admissionId = admissionId;
        this.bhtNo = bhtNo;
        this.toRoomName = toRoomName;
        this.fromPatientRoomId = fromPatientRoomId;
        this.fromRoomName = fromRoomName;
        this.fromDepartmentName = fromDepartmentName;
        this.initiatedAt = initiatedAt;
    }

    /**
     * Same rule as the Type column of the Accept Patients page: a request with
     * no from-room is an admission handover, else it is a transfer.
     */
    public boolean isAdmissionHandover() {
        return fromPatientRoomId == null;
    }

    public String getTypeLabel() {
        return isAdmissionHandover() ? "Admission" : "Transfer";
    }

    /**
     * The sending ward. An admission handover has no from-room, so it shows
     * "Admission Desk", the same as the From column of the Accept Patients page.
     */
    public String getSendingWard() {
        if (isAdmissionHandover()) {
            return "Admission Desk";
        }
        if (fromDepartmentName != null && !fromDepartmentName.trim().isEmpty()) {
            return fromDepartmentName;
        }
        return fromRoomName;
    }

    public Long getTransferRequestId() {
        return transferRequestId;
    }

    public void setTransferRequestId(Long transferRequestId) {
        this.transferRequestId = transferRequestId;
    }

    public Long getAdmissionId() {
        return admissionId;
    }

    public void setAdmissionId(Long admissionId) {
        this.admissionId = admissionId;
    }

    public String getBhtNo() {
        return bhtNo;
    }

    public void setBhtNo(String bhtNo) {
        this.bhtNo = bhtNo;
    }

    public String getToRoomName() {
        return toRoomName;
    }

    public void setToRoomName(String toRoomName) {
        this.toRoomName = toRoomName;
    }

    public String getFromRoomName() {
        return fromRoomName;
    }

    public void setFromRoomName(String fromRoomName) {
        this.fromRoomName = fromRoomName;
    }

    public String getFromDepartmentName() {
        return fromDepartmentName;
    }

    public void setFromDepartmentName(String fromDepartmentName) {
        this.fromDepartmentName = fromDepartmentName;
    }

    public Date getInitiatedAt() {
        return initiatedAt;
    }

    public void setInitiatedAt(Date initiatedAt) {
        this.initiatedAt = initiatedAt;
    }

    public Long getFromPatientRoomId() {
        return fromPatientRoomId;
    }

    public void setFromPatientRoomId(Long fromPatientRoomId) {
        this.fromPatientRoomId = fromPatientRoomId;
    }
}
