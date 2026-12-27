package com.divudi.core.entity.membership;

import com.divudi.core.data.LoyaltyEntryType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.WebUser;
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
 * One loyalty point movement. The balance of a patient is the sum of the
 * points of the rows of that patient; it is never stored. Rows are never
 * edited or deleted. Issue #25848.
 */
@Entity
public class LoyaltyPointEntry implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private Patient patient;

    /** The bill that earned or redeemed the points (the original bill). */
    @ManyToOne
    private Bill bill;

    /** The cancellation or refund bill that caused this row. Empty for earn and redeem. */
    @ManyToOne
    private Bill referenceBill;

    @Enumerated(EnumType.STRING)
    private LoyaltyEntryType entryType;

    /** Signed whole points: positive adds to the balance, negative takes from it. */
    private long points;

    @Temporal(TemporalType.TIMESTAMP)
    private Date createdAt;
    @ManyToOne
    private WebUser creater;
    @ManyToOne
    private Department department;
    @ManyToOne
    private Institution institution;

    private String comments;

    /**
     * The row that this row reverses: an earn cancel or earn return points to the
     * EARN row of the bill; a redeem cancel or redeem return points to the REDEEM
     * row (a give-back after a failed save points to the debit row). Empty for
     * other rows. An unmerge moves a row together with the rows that reverse it.
     */
    @ManyToOne
    private LoyaltyPointEntry reversedEntry;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Patient getPatient() {
        return patient;
    }

    public void setPatient(Patient patient) {
        this.patient = patient;
    }

    public Bill getBill() {
        return bill;
    }

    public void setBill(Bill bill) {
        this.bill = bill;
    }

    public Bill getReferenceBill() {
        return referenceBill;
    }

    public void setReferenceBill(Bill referenceBill) {
        this.referenceBill = referenceBill;
    }

    public LoyaltyEntryType getEntryType() {
        return entryType;
    }

    public void setEntryType(LoyaltyEntryType entryType) {
        this.entryType = entryType;
    }

    public long getPoints() {
        return points;
    }

    public void setPoints(long points) {
        this.points = points;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    public WebUser getCreater() {
        return creater;
    }

    public void setCreater(WebUser creater) {
        this.creater = creater;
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

    public LoyaltyPointEntry getReversedEntry() {
        return reversedEntry;
    }

    public void setReversedEntry(LoyaltyPointEntry reversedEntry) {
        this.reversedEntry = reversedEntry;
    }

    @Override
    public int hashCode() {
        return id != null ? id.hashCode() : 0;
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof LoyaltyPointEntry)) {
            return false;
        }
        LoyaltyPointEntry other = (LoyaltyPointEntry) object;
        return (this.id != null || other.id == null) && (this.id == null || this.id.equals(other.id));
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.membership.LoyaltyPointEntry[ id=" + id + " ]";
    }
}
