package com.divudi.core.entity;

import com.divudi.core.data.ApplicationErrorStatus;
import java.io.Serializable;
import java.util.Date;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.ManyToOne;
import javax.persistence.Temporal;
import javax.persistence.TemporalType;

/**
 * One error that reached the general error page (issue #26396). The row stays
 * in the hospital database. The stack trace and message are stored as raw text;
 * escape them only when they are shown.
 */
@Entity
public class ApplicationError implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int LEN_REFERENCE_NO = 30;
    public static final int LEN_REQUEST_URI = 1000;
    public static final int LEN_STATUS_CODE = 20;
    public static final int LEN_EXCEPTION_TYPE = 500;
    public static final int LEN_USER_AGENT = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = LEN_REFERENCE_NO, unique = true)
    private String referenceNo;

    @Temporal(TemporalType.TIMESTAMP)
    private Date errorTime;

    @Temporal(TemporalType.TIMESTAMP)
    private Date lastOccurredAt;

    private int occurrenceCount = 1;

    @ManyToOne
    private WebUser webUser;
    @ManyToOne
    private Department department;
    @ManyToOne
    private Institution institution;

    @Column(length = LEN_REQUEST_URI)
    private String requestUri;
    @Column(length = LEN_STATUS_CODE)
    private String statusCode;
    @Column(length = LEN_EXCEPTION_TYPE)
    private String exceptionType;

    @Lob
    private String message;
    @Lob
    private String stackTrace;

    @Column(length = LEN_USER_AGENT)
    private String userAgent;

    private boolean reportedByUser = false;
    @Lob
    private String userNote;
    @Temporal(TemporalType.TIMESTAMP)
    private Date reportedAt;

    @Enumerated(EnumType.STRING)
    private ApplicationErrorStatus status = ApplicationErrorStatus.NEW;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getReferenceNo() {
        return referenceNo;
    }

    public void setReferenceNo(String referenceNo) {
        this.referenceNo = referenceNo;
    }

    public Date getErrorTime() {
        return errorTime;
    }

    public void setErrorTime(Date errorTime) {
        this.errorTime = errorTime;
    }

    public Date getLastOccurredAt() {
        return lastOccurredAt;
    }

    public void setLastOccurredAt(Date lastOccurredAt) {
        this.lastOccurredAt = lastOccurredAt;
    }

    public int getOccurrenceCount() {
        return occurrenceCount;
    }

    public void setOccurrenceCount(int occurrenceCount) {
        this.occurrenceCount = occurrenceCount;
    }

    public WebUser getWebUser() {
        return webUser;
    }

    public void setWebUser(WebUser webUser) {
        this.webUser = webUser;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public String getRequestUri() {
        return requestUri;
    }

    public void setRequestUri(String requestUri) {
        this.requestUri = requestUri;
    }

    public String getStatusCode() {
        return statusCode;
    }

    public void setStatusCode(String statusCode) {
        this.statusCode = statusCode;
    }

    public String getExceptionType() {
        return exceptionType;
    }

    public void setExceptionType(String exceptionType) {
        this.exceptionType = exceptionType;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getStackTrace() {
        return stackTrace;
    }

    public void setStackTrace(String stackTrace) {
        this.stackTrace = stackTrace;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public boolean isReportedByUser() {
        return reportedByUser;
    }

    public void setReportedByUser(boolean reportedByUser) {
        this.reportedByUser = reportedByUser;
    }

    public String getUserNote() {
        return userNote;
    }

    public void setUserNote(String userNote) {
        this.userNote = userNote;
    }

    public Date getReportedAt() {
        return reportedAt;
    }

    public void setReportedAt(Date reportedAt) {
        this.reportedAt = reportedAt;
    }

    public ApplicationErrorStatus getStatus() {
        return status;
    }

    public void setStatus(ApplicationErrorStatus status) {
        this.status = status;
    }

    @Override
    public int hashCode() {
        return id != null ? id.hashCode() : 0;
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof ApplicationError)) {
            return false;
        }
        ApplicationError other = (ApplicationError) object;
        return this.id != null && this.id.equals(other.id);
    }

    @Override
    public String toString() {
        return "ApplicationError[" + referenceNo + "]";
    }
}
