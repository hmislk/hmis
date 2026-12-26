package com.divudi.core.entity.lab;

import com.divudi.core.data.lab.LabControlTargetSource;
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
 * The target mean and SD of one test on one department analyzer, for one control
 * lot and level. A target is never edited. A change makes a new record with a
 * later from date, so earlier results keep their limits.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
@Entity
public class LabControlTarget implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private LabControlLot controlLot;

    @ManyToOne
    private DepartmentMachine departmentAnalyzer;

    /**
     * The test code that the analyzer sends.
     */
    private String testCode;

    private String unit;

    private Double targetMean;

    private Double targetSd;

    @Enumerated(EnumType.STRING)
    private LabControlTargetSource source;

    /**
     * The time from which this target is in force.
     */
    @Temporal(TemporalType.TIMESTAMP)
    private Date fromDate;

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

    public LabControlTarget() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LabControlLot getControlLot() {
        return controlLot;
    }

    public void setControlLot(LabControlLot controlLot) {
        this.controlLot = controlLot;
    }

    public DepartmentMachine getDepartmentAnalyzer() {
        return departmentAnalyzer;
    }

    public void setDepartmentAnalyzer(DepartmentMachine departmentAnalyzer) {
        this.departmentAnalyzer = departmentAnalyzer;
    }

    public String getTestCode() {
        return testCode;
    }

    public void setTestCode(String testCode) {
        this.testCode = testCode;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public Double getTargetMean() {
        return targetMean;
    }

    public void setTargetMean(Double targetMean) {
        this.targetMean = targetMean;
    }

    public Double getTargetSd() {
        return targetSd;
    }

    public void setTargetSd(Double targetSd) {
        this.targetSd = targetSd;
    }

    public LabControlTargetSource getSource() {
        return source;
    }

    public void setSource(LabControlTargetSource source) {
        this.source = source;
    }

    public Date getFromDate() {
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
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
        if (!(object instanceof LabControlTarget)) {
            return false;
        }
        LabControlTarget other = (LabControlTarget) object;
        if (this.id == null || other.id == null) {
            return this == other;
        }
        return this.id.equals(other.id);
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.lab.LabControlTarget[ id=" + id + " ]";
    }

}
