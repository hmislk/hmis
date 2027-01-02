package com.divudi.core.entity.inward;

import com.divudi.core.entity.WebUser;
import java.io.Serializable;
import java.util.Date;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.ManyToOne;
import javax.persistence.Temporal;

/**
 * The answers of a {@link PatientFormEntry} as they were at one save or
 * finalise. Rows are only added, never changed.
 */
@Entity
public class PatientFormEntryHistory implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private PatientFormEntry patientFormEntry;
    private Integer saveCount;
    @ManyToOne
    private WebUser savedBy;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date savedAt;
    @Lob
    private String answersJson;
    private String action;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public PatientFormEntry getPatientFormEntry() {
        return patientFormEntry;
    }

    public void setPatientFormEntry(PatientFormEntry patientFormEntry) {
        this.patientFormEntry = patientFormEntry;
    }

    public Integer getSaveCount() {
        return saveCount;
    }

    public void setSaveCount(Integer saveCount) {
        this.saveCount = saveCount;
    }

    public WebUser getSavedBy() {
        return savedBy;
    }

    public void setSavedBy(WebUser savedBy) {
        this.savedBy = savedBy;
    }

    public Date getSavedAt() {
        return savedAt;
    }

    public void setSavedAt(Date savedAt) {
        this.savedAt = savedAt;
    }

    public String getAnswersJson() {
        return answersJson;
    }

    public void setAnswersJson(String answersJson) {
        this.answersJson = answersJson;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    @Override
    public int hashCode() {
        return id != null ? id.hashCode() : 0;
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof PatientFormEntryHistory)) {
            return false;
        }
        PatientFormEntryHistory other = (PatientFormEntryHistory) object;
        return id == null ? this == other : id.equals(other.id);
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.inward.PatientFormEntryHistory[ id=" + id + " ]";
    }
}
