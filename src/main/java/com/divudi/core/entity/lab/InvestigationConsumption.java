package com.divudi.core.entity.lab;

import com.divudi.core.data.lab.InvestigationConsumptionUsageType;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.MeasurementUnit;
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
 * One record of a reagent quantity that an investigation uses (patient test,
 * repeat, dilution, QC, calibration or blank). The reagent is a Lab
 * type AMP.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Entity
public class InvestigationConsumption implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private Investigation investigation;

    @ManyToOne
    private Item reagent;

    @Enumerated(EnumType.STRING)
    private InvestigationConsumptionUsageType usageType;

    private Double quantity;

    @ManyToOne
    private MeasurementUnit unit;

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

    public InvestigationConsumption() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Investigation getInvestigation() {
        return investigation;
    }

    public void setInvestigation(Investigation investigation) {
        this.investigation = investigation;
    }

    public Item getReagent() {
        return reagent;
    }

    public void setReagent(Item reagent) {
        this.reagent = reagent;
    }

    public InvestigationConsumptionUsageType getUsageType() {
        return usageType;
    }

    public void setUsageType(InvestigationConsumptionUsageType usageType) {
        this.usageType = usageType;
    }

    public Double getQuantity() {
        return quantity;
    }

    public void setQuantity(Double quantity) {
        this.quantity = quantity;
    }

    public MeasurementUnit getUnit() {
        return unit;
    }

    public void setUnit(MeasurementUnit unit) {
        this.unit = unit;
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
        if (!(object instanceof InvestigationConsumption)) {
            return false;
        }
        InvestigationConsumption other = (InvestigationConsumption) object;
        if (this.id == null || other.id == null) {
            return this == other;
        }
        return this.id.equals(other.id);
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.lab.InvestigationConsumption[ id=" + id + " ]";
    }

}
