package com.divudi.core.entity.lab;

import com.divudi.core.data.lab.AnalyzerConsumptionUsageType;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.WebUser;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.io.Serializable;
import java.util.Date;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.ManyToOne;
import javax.persistence.Temporal;
import javax.persistence.TemporalType;

/**
 * One analyzer event (startup, maintenance, blank, wash or shutdown) that lab
 * staff marked when it happened. The count of these events gives the task
 * counts of the Consumption Analysis report.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Entity
public class AnalyzerEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private Machine analyzer;

    /**
     * The department analyzer (the analyzer unit of a department) the event is
     * recorded for. The analyzer above is its machine, kept for the reports
     * that count by analyzer.
     */
    @ManyToOne
    private DepartmentMachine departmentAnalyzer;

    @Enumerated(EnumType.STRING)
    private AnalyzerConsumptionUsageType eventType;

    /**
     * When the event happened. It can be earlier than createdAt for a late entry.
     */
    @Temporal(TemporalType.TIMESTAMP)
    private Date eventAt;

    @ManyToOne
    private Department department;

    @ManyToOne
    private Institution institution;

    private String comments;

    //Created Properties
    @ManyToOne
    @JsonIgnore
    private WebUser creater;
    @JsonIgnore
    @Temporal(TemporalType.TIMESTAMP)
    private Date createdAt;

    //Retiring Properties
    @JsonIgnore
    private boolean retired;
    @JsonIgnore
    @ManyToOne
    private WebUser retirer;
    @JsonIgnore
    @Temporal(TemporalType.TIMESTAMP)
    private Date retiredAt;
    private String retireComments;

    public AnalyzerEvent() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Machine getAnalyzer() {
        return analyzer;
    }

    public void setAnalyzer(Machine analyzer) {
        this.analyzer = analyzer;
    }

    public DepartmentMachine getDepartmentAnalyzer() {
        return departmentAnalyzer;
    }

    public void setDepartmentAnalyzer(DepartmentMachine departmentAnalyzer) {
        this.departmentAnalyzer = departmentAnalyzer;
    }

    /**
     * The department analyzer name, else the analyzer name.
     */
    public String getAnalyzerDisplayName() {
        if (departmentAnalyzer != null && departmentAnalyzer.getName() != null
                && !departmentAnalyzer.getName().trim().isEmpty()) {
            return departmentAnalyzer.getName();
        }
        return analyzer == null ? "-" : analyzer.getName();
    }

    public AnalyzerConsumptionUsageType getEventType() {
        return eventType;
    }

    public void setEventType(AnalyzerConsumptionUsageType eventType) {
        this.eventType = eventType;
    }

    public Date getEventAt() {
        return eventAt;
    }

    public void setEventAt(Date eventAt) {
        this.eventAt = eventAt;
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

    public String getComments() {
        return comments;
    }

    public void setComments(String comments) {
        this.comments = comments;
    }

    public WebUser getCreater() {
        return creater;
    }

    public void setCreater(WebUser creater) {
        this.creater = creater;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    public boolean isRetired() {
        return retired;
    }

    public void setRetired(boolean retired) {
        this.retired = retired;
    }

    public WebUser getRetirer() {
        return retirer;
    }

    public void setRetirer(WebUser retirer) {
        this.retirer = retirer;
    }

    public Date getRetiredAt() {
        return retiredAt;
    }

    public void setRetiredAt(Date retiredAt) {
        this.retiredAt = retiredAt;
    }

    public String getRetireComments() {
        return retireComments;
    }

    public void setRetireComments(String retireComments) {
        this.retireComments = retireComments;
    }

    @Override
    public int hashCode() {
        int hash = 0;
        hash += (id != null ? id.hashCode() : 0);
        return hash;
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof AnalyzerEvent)) {
            return false;
        }
        AnalyzerEvent other = (AnalyzerEvent) object;
        if (this.id == null || other.id == null) {
            return this == other;
        }
        return this.id.equals(other.id);
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.lab.AnalyzerEvent[ id=" + id + " ]";
    }

}
