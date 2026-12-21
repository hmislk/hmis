package com.divudi.core.data.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Lightweight DTO representing a pharmacy transfer request with minimal
 * information required for listing and navigation. Designed to be populated
 * directly from JPQL queries using {@code findLightsByJpql}.
 *
 * <p>Includes nested accessor classes to keep backward compatibility with
 * existing JSF expressions. New fields can be added without modifying existing
 * constructors.</p>
 */
public class PharmacyTransferRequestListDTO implements Serializable {

    private Long billId;
    private String deptId;
    private Date createdAt;
    private String fromDepartmentName;
    private String creatorName;
    private Boolean cancelled;
    private Date cancelledAt;
    private String cancellerName;
    private Boolean completed;
    private Boolean fullyIssued;
    private String toDepartmentName;
    private Boolean checked;
    private Boolean approved;
    private Double netTotal;
    private String cancellationReason;
    private List<PharmacyTransferRequestIssueDTO> issuedBills = new ArrayList<>();

    // ------------------------------------------------------------------
    // Constructors
    // ------------------------------------------------------------------

    public PharmacyTransferRequestListDTO() {
    }

    public PharmacyTransferRequestListDTO(Long billId, String deptId, Date createdAt,
            String fromDepartmentName, String creatorName, Boolean cancelled,
            Date cancelledAt, String cancellerName) {
        this.billId = billId;
        this.deptId = deptId;
        this.createdAt = createdAt;
        this.fromDepartmentName = fromDepartmentName;
        this.creatorName = creatorName;
        this.cancelled = cancelled;
        this.cancelledAt = cancelledAt;
        this.cancellerName = cancellerName;
        this.completed = false; // Default to not completed
    }

    /**
     * Constructor matching JPQL query without cancelled field.
     * Used when cancelled status is determined by filter conditions.
     */
    public PharmacyTransferRequestListDTO(Long billId, String deptId, Date createdAt,
            String fromDepartmentName, String creatorName,
            Date cancelledAt, String cancellerName) {
        this.billId = billId;
        this.deptId = deptId;
        this.createdAt = createdAt;
        this.fromDepartmentName = fromDepartmentName;
        this.creatorName = creatorName;
        this.cancelled = false; // Set to false since query filters out cancelled bills
        this.cancelledAt = cancelledAt;
        this.cancellerName = cancellerName;
        this.completed = false; // Default to not completed
    }

    /**
     * Simplified constructor for non-cancelled bills only.
     * Used when query filters out all cancelled bills.
     */
    public PharmacyTransferRequestListDTO(Long billId, String deptId, Date createdAt,
            String fromDepartmentName, String creatorName) {
        this.billId = billId;
        this.deptId = deptId;
        this.createdAt = createdAt;
        this.fromDepartmentName = fromDepartmentName;
        this.creatorName = creatorName;
        this.cancelled = false; // Query filters out cancelled bills
        this.cancelledAt = null;
        this.cancellerName = null;
        this.completed = false; // Default to not completed
    }

    /**
     * Constructor including completed status for non-cancelled bills.
     * Used for performance optimization to include completed flag.
     */
    public PharmacyTransferRequestListDTO(Long billId, String deptId, Date createdAt,
            String fromDepartmentName, String creatorName, Boolean completed) {
        this.billId = billId;
        this.deptId = deptId;
        this.createdAt = createdAt;
        this.fromDepartmentName = fromDepartmentName;
        this.creatorName = creatorName;
        this.cancelled = false; // Query filters out cancelled bills
        this.cancelledAt = null;
        this.cancellerName = null;
        this.completed = completed;
        this.fullyIssued = false; // Default to not fully issued
    }

    /**
     * Constructor including both completed and fullyIssued status for non-cancelled bills.
     * Used for performance optimization to include both flags.
     */
    public PharmacyTransferRequestListDTO(Long billId, String deptId, Date createdAt,
            String fromDepartmentName, String creatorName, Boolean completed, Boolean fullyIssued) {
        this.billId = billId;
        this.deptId = deptId;
        this.createdAt = createdAt;
        this.fromDepartmentName = fromDepartmentName;
        this.creatorName = creatorName;
        this.cancelled = false; // Query filters out cancelled bills
        this.cancelledAt = null;
        this.cancellerName = null;
        this.completed = completed;
        this.fullyIssued = fullyIssued;
    }

    /**
     * Constructor for the Issue for Requests list, which now shows cancelled
     * requests as well (#18282): the completed/fullyIssued flags plus the
     * request's cancelled flag and its cancellation time and canceller.
     */
    public PharmacyTransferRequestListDTO(Long billId, String deptId, Date createdAt,
            String fromDepartmentName, String creatorName, Boolean completed, Boolean fullyIssued,
            Boolean cancelled, Date cancelledAt, String cancellerName) {
        this(billId, deptId, createdAt, fromDepartmentName, creatorName, completed, fullyIssued);
        this.cancelled = cancelled != null && cancelled;
        this.cancelledAt = cancelledAt;
        this.cancellerName = cancellerName;
    }

    /**
     * Constructor for the Issue for Requests list when the request has a paired
     * bill (#26726): the row is cancelled if either the request or its paired
     * bill is cancelled, and the request's own cancellation time wins over the
     * paired bill's. The values are combined here because CASE and COALESCE in
     * a JPQL constructor argument do not return the parameter types (a COALESCE
     * of two timestamps returns LocalDateTime, not Date).
     */
    public PharmacyTransferRequestListDTO(Long billId, String deptId, Date createdAt,
            String fromDepartmentName, String creatorName, Boolean completed, Boolean fullyIssued,
            Boolean cancelled, Boolean referenceCancelled, Date cancelledAt, Date referenceCancelledAt,
            String cancellerName) {
        this(billId, deptId, createdAt, fromDepartmentName, creatorName, completed, fullyIssued,
                Boolean.TRUE.equals(cancelled) || Boolean.TRUE.equals(referenceCancelled),
                cancelledAt != null ? cancelledAt : referenceCancelledAt, cancellerName);
    }

    // Basic constructor without cancellation details
    public PharmacyTransferRequestListDTO(Long billId, Object deptId, Date createdAt,
            Object fromDepartmentName, Object creatorName) {

        this.billId = billId;
        this.deptId = deptId != null ? deptId.toString() : "";
        this.createdAt = createdAt;
        this.fromDepartmentName = fromDepartmentName != null ? fromDepartmentName.toString() : "";
        this.creatorName = creatorName != null ? creatorName.toString() : "";
        this.cancelled = false;  // Default to not cancelled
        this.cancelledAt = null;
        this.cancellerName = "";
    }

    /**
     * Constructor for the transfer-request search-for-approval page, adding
     * checked/approved flags on top of the existing 8-arg constructor.
     */
    public PharmacyTransferRequestListDTO(Long billId, String deptId, Date createdAt,
            String fromDepartmentName, String creatorName, Boolean cancelled,
            Date cancelledAt, String cancellerName, Boolean checked, Boolean approved) {
        this(billId, deptId, createdAt, fromDepartmentName, creatorName, cancelled, cancelledAt, cancellerName);
        this.checked = checked;
        this.approved = approved;
    }

    /**
     * Constructor for the transfer-request "to approve" list page, which shows
     * the destination department and requested value instead of the requester's
     * own department name.
     */
    public PharmacyTransferRequestListDTO(Long billId, String deptId, Date createdAt,
            String toDepartmentName, String creatorName, Boolean cancelled,
            Date cancelledAt, String cancellerName, Double netTotal) {
        this.billId = billId;
        this.deptId = deptId;
        this.createdAt = createdAt;
        this.toDepartmentName = toDepartmentName;
        this.creatorName = creatorName;
        this.cancelled = cancelled;
        this.cancelledAt = cancelledAt;
        this.cancellerName = cancellerName;
        this.completed = false;
        this.netTotal = netTotal;
    }

    /**
     * Constructor for the transfer-request "to approve" list page, adding the
     * cancellation/rejection reason on top of the existing 9-arg constructor.
     * The reason is the cancellation bill's comment, which both the requesting
     * department's cancel and the approving store's reject record there.
     */
    public PharmacyTransferRequestListDTO(Long billId, String deptId, Date createdAt,
            String toDepartmentName, String creatorName, Boolean cancelled,
            Date cancelledAt, String cancellerName, Double netTotal,
            String cancellationReason) {
        this(billId, deptId, createdAt, toDepartmentName, creatorName, cancelled,
                cancelledAt, cancellerName, netTotal);
        this.cancellationReason = cancellationReason;
    }

    // ------------------------------------------------------------------
    // Getters & Setters
    // ------------------------------------------------------------------

    public Long getBillId() {
        return billId;
    }

    public void setBillId(Long billId) {
        this.billId = billId;
    }

    public String getDeptId() {
        return deptId;
    }

    public void setDeptId(String deptId) {
        this.deptId = deptId;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    public String getFromDepartmentName() {
        return fromDepartmentName;
    }

    public void setFromDepartmentName(String fromDepartmentName) {
        this.fromDepartmentName = fromDepartmentName;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
    }

    public Boolean getCancelled() {
        return cancelled;
    }

    public void setCancelled(Boolean cancelled) {
        this.cancelled = cancelled;
    }

    public Boolean getCompleted() {
        return completed;
    }

    public void setCompleted(Boolean completed) {
        this.completed = completed;
    }

    public Boolean getFullyIssued() {
        return fullyIssued;
    }

    public void setFullyIssued(Boolean fullyIssued) {
        this.fullyIssued = fullyIssued;
    }

    public String getToDepartmentName() {
        return toDepartmentName;
    }

    public void setToDepartmentName(String toDepartmentName) {
        this.toDepartmentName = toDepartmentName;
    }

    public Boolean getChecked() {
        return checked;
    }

    public void setChecked(Boolean checked) {
        this.checked = checked;
    }

    public Boolean getApproved() {
        return approved;
    }

    public void setApproved(Boolean approved) {
        this.approved = approved;
    }

    public Double getNetTotal() {
        return netTotal;
    }

    public void setNetTotal(Double netTotal) {
        this.netTotal = netTotal;
    }

    public Date getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(Date cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public String getCancellerName() {
        return cancellerName;
    }

    public void setCancellerName(String cancellerName) {
        this.cancellerName = cancellerName;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public void setCancellationReason(String cancellationReason) {
        this.cancellationReason = cancellationReason;
    }

    public List<PharmacyTransferRequestIssueDTO> getIssuedBills() {
        return issuedBills;
    }

    public void setIssuedBills(List<PharmacyTransferRequestIssueDTO> issuedBills) {
        this.issuedBills = issuedBills;
    }

    // ------------------------------------------------------------------
    // Nested accessors for backwards compatibility with existing JSF
    // expressions such as p.department.name or p.creater.webUserPerson.name
    // ------------------------------------------------------------------

    public Department getDepartment() {
        return new Department(fromDepartmentName);
    }

    public Creater getCreater() {
        return new Creater(creatorName);
    }

    public CancelledBill getCancelledBill() {
        return new CancelledBill(cancelledAt, cancellerName);
    }

    // Nested classes ----------------------------------------------------

    public static class Department {
        private String name;

        public Department(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }
    }

    public static class Creater {
        private WebUserPerson webUserPerson;

        public Creater(String name) {
            this.webUserPerson = new WebUserPerson(name);
        }

        public WebUserPerson getWebUserPerson() {
            return webUserPerson;
        }
    }

    public static class WebUserPerson {
        private String name;

        public WebUserPerson(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }
    }

    public static class CancelledBill {
        private Date createdAt;
        private Creater creater;

        public CancelledBill(Date createdAt, String cancellerName) {
            this.createdAt = createdAt;
            this.creater = new Creater(cancellerName);
        }

        public Date getCreatedAt() {
            return createdAt;
        }

        public Creater getCreater() {
            return creater;
        }
    }
}
