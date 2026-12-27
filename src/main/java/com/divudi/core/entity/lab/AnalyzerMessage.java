package com.divudi.core.entity.lab;

import com.divudi.core.entity.Department;
import com.divudi.core.data.lab.AnalyzerMessageStatus;
import com.divudi.core.entity.WebUser;
import java.io.Serializable;
import java.util.Date;
import javax.persistence.Cacheable;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.ManyToOne;
import javax.persistence.Temporal;
import javax.persistence.TemporalType;

/**
 * One raw message that an analyzer or a middleware program sent. The text has
 * no login data and no image data (see AnalyzerMessageBody). The service
 * AnalyzerMessageService writes the rows; they are not edited by hand.
 *
 * @author buddh
 */
@Entity
@Cacheable(false)
public class AnalyzerMessage implements Serializable {

    private static final long serialVersionUID = 1L;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String messageType;
    private String messageId;
    @Lob
    private String message;
    @ManyToOne
    private WebUser webUser;
    @ManyToOne
    private Department department;

    public static final int LEN_TEXT = 255;
    public static final int LEN_HASH = 64;
    public static final int LEN_ERROR_TEXT = 1000;

    @Temporal(TemporalType.TIMESTAMP)
    private Date receivedAt;
    private String endpoint;
    @ManyToOne
    private DepartmentMachine departmentMachine;
    @ManyToOne
    private Machine machine;
    /** Name, ids and serial of the analyzer, as the message gave them. */
    private String analyzerText;
    private String ipAddress;
    @Column(length = LEN_HASH)
    private String contentHash;
    @Enumerated(EnumType.STRING)
    private AnalyzerMessageStatus status;
    @Column(length = LEN_ERROR_TEXT)
    private String errorText;
    /** Number of results in the message. */
    private Integer resultCount;
    /** Number of results of the message that were saved. */
    private Integer savedCount;
    /** True when every result of the message had a result time. */
    private boolean trustedTime;
    @ManyToOne(fetch = FetchType.LAZY)
    private AnalyzerMessage duplicateOf;
    @Temporal(TemporalType.TIMESTAMP)
    private Date bodyClearedAt;


    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }



    @Override
    public int hashCode() {
        int hash = 0;
        hash += (id != null ? id.hashCode() : 0);
        return hash;
    }

    @Override
    public boolean equals(Object object) {
        // TODO: Warning - this method won't work in the case the id fields are not set
        if (!(object instanceof AnalyzerMessage)) {
            return false;
        }
        AnalyzerMessage other = (AnalyzerMessage) object;
        if ((this.id == null && other.id != null) || (this.id != null && !this.id.equals(other.id))) {
            return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.lab.AnalyzerMessage[ id=" + id + " ]";
    }

    public String getMessageType() {
        return messageType;
    }

    public void setMessageType(String messageType) {
        this.messageType = messageType;
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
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

    public Date getReceivedAt() {
        return receivedAt;
    }

    public void setReceivedAt(Date receivedAt) {
        this.receivedAt = receivedAt;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public DepartmentMachine getDepartmentMachine() {
        return departmentMachine;
    }

    public void setDepartmentMachine(DepartmentMachine departmentMachine) {
        this.departmentMachine = departmentMachine;
    }

    public Machine getMachine() {
        return machine;
    }

    public void setMachine(Machine machine) {
        this.machine = machine;
    }

    public String getAnalyzerText() {
        return analyzerText;
    }

    public void setAnalyzerText(String analyzerText) {
        this.analyzerText = analyzerText;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public String getContentHash() {
        return contentHash;
    }

    public void setContentHash(String contentHash) {
        this.contentHash = contentHash;
    }

    public AnalyzerMessageStatus getStatus() {
        return status;
    }

    public void setStatus(AnalyzerMessageStatus status) {
        this.status = status;
    }

    public String getErrorText() {
        return errorText;
    }

    public void setErrorText(String errorText) {
        this.errorText = errorText;
    }

    public Integer getResultCount() {
        return resultCount;
    }

    public void setResultCount(Integer resultCount) {
        this.resultCount = resultCount;
    }

    public Integer getSavedCount() {
        return savedCount;
    }

    public void setSavedCount(Integer savedCount) {
        this.savedCount = savedCount;
    }

    public boolean isTrustedTime() {
        return trustedTime;
    }

    public void setTrustedTime(boolean trustedTime) {
        this.trustedTime = trustedTime;
    }

    public AnalyzerMessage getDuplicateOf() {
        return duplicateOf;
    }

    public void setDuplicateOf(AnalyzerMessage duplicateOf) {
        this.duplicateOf = duplicateOf;
    }

    public Date getBodyClearedAt() {
        return bodyClearedAt;
    }

    public void setBodyClearedAt(Date bodyClearedAt) {
        this.bodyClearedAt = bodyClearedAt;
    }

}
