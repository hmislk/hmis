package com.divudi.core.entity.lab;

import com.divudi.core.entity.WebUser;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.io.Serializable;
import java.util.Date;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.ManyToOne;
import javax.persistence.Temporal;
import javax.persistence.TemporalType;

/**
 * One level of one lot of a control material. A lot with two levels has two
 * records, because each level has its own sample number and its own targets.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
@Entity
public class LabControlLot implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private LabControlMaterial material;

    private String lotNumber;

    @Temporal(TemporalType.DATE)
    private Date expiryDate;

    /**
     * The level of the control, as text, for example 1, 2, Normal or High.
     */
    private String controlLevel;

    /**
     * The sample number (barcode) of this control, as it arrives from the
     * analyzer. It is text and can have letters.
     */
    private String registeredSampleNumber;

    @Temporal(TemporalType.DATE)
    private Date openDate;

    private boolean active;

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

    public LabControlLot() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LabControlMaterial getMaterial() {
        return material;
    }

    public void setMaterial(LabControlMaterial material) {
        this.material = material;
    }

    public String getLotNumber() {
        return lotNumber;
    }

    public void setLotNumber(String lotNumber) {
        this.lotNumber = lotNumber;
    }

    public Date getExpiryDate() {
        return expiryDate;
    }

    public void setExpiryDate(Date expiryDate) {
        this.expiryDate = expiryDate;
    }

    public String getControlLevel() {
        return controlLevel;
    }

    public void setControlLevel(String controlLevel) {
        this.controlLevel = controlLevel;
    }

    public String getRegisteredSampleNumber() {
        return registeredSampleNumber;
    }

    public void setRegisteredSampleNumber(String registeredSampleNumber) {
        this.registeredSampleNumber = registeredSampleNumber;
    }

    public Date getOpenDate() {
        return openDate;
    }

    public void setOpenDate(Date openDate) {
        this.openDate = openDate;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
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
        if (!(object instanceof LabControlLot)) {
            return false;
        }
        LabControlLot other = (LabControlLot) object;
        if (this.id == null || other.id == null) {
            return this == other;
        }
        return this.id.equals(other.id);
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.lab.LabControlLot[ id=" + id + " ]";
    }

}
