/*
* Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.entity;

import com.divudi.core.data.CliantType;
import com.divudi.core.entity.Department;
import java.io.Serializable;
import java.util.Date;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.ManyToOne;
import javax.persistence.Temporal;
import javax.persistence.Transient;

/**
 *
 * @author buddhika
 *
 */
@Entity
public class PaymentScheme implements Serializable {

    static final long serialVersionUID = 1L;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    //Main Properties
    Long id;
    String name;
    String printingName;
    @Enumerated(EnumType.STRING)
    CliantType cliantType;
    @ManyToOne
    Institution institution;
    @ManyToOne
    Person person;
    @ManyToOne
    Department department;
    //Created Properties
    @ManyToOne
    WebUser creater;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date createdAt;
    //Retairing properties
    boolean retired;
    @ManyToOne
    WebUser retirer;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date retiredAt;
    String retireComments;
    int orderNo;
    @Column(name = "validForPayments")
    boolean validForPharmacy;
    boolean validForBilledBills;
//    boolean validForCrBills;
    private boolean validForInpatientBills;
    boolean validForChanneling;
    private boolean staffMemberRequired;
    private boolean membershipRequired;

    private boolean staffRequired;
    private boolean staffOrFamilyRequired;
    private boolean memberRequired;
    private boolean memberOrFamilyRequired;
    private boolean seniorCitizenRequired;
    private boolean pregnantMotherRequired;

    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date expiryDate;

    /**
     * Minimum bill gross total to qualify for the scheme discount. Null or 0 = no minimum.
     */
    private Double minimumBillValue;

    /**
     * True = every discountable item gets the one flat rate of the payment
     * method, when the option "Discount Schemes - Flat Rate Enabled" is on.
     * Null or false = item, category and department rates.
     */
    private Boolean flatRate;

    @Transient
    private Boolean expired;

    public int getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(int orderNo) {
        this.orderNo = orderNo;
    }

    public boolean isValidForPharmacy() {
        return validForPharmacy;
    }

    public void setValidForPharmacy(boolean validForPharmacy) {
        this.validForPharmacy = validForPharmacy;
    }

    public boolean isValidForBilledBills() {
        return validForBilledBills;
    }

    public void setValidForBilledBills(boolean validForBilledBills) {
        this.validForBilledBills = validForBilledBills;
    }

//    public boolean isValidForCrBills() {
//        return validForCrBills;
//    }
//
//    public void setValidForCrBills(boolean validForCrBills) {
//        this.validForCrBills = validForCrBills;
//    }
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

        if (!(object instanceof PaymentScheme)) {
            return false;
        }
        PaymentScheme other = (PaymentScheme) object;
        if ((this.id == null && other.id != null) || (this.id != null && !this.id.equals(other.id))) {
            return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.PaymentSheme[ id=" + id + " ]";
    }

//    public PaymentMethod getPaymentMethod() {
//        return paymentMethod;
//    }
//
//    public void setPaymentMethod(PaymentMethod paymentMethod) {
//        this.paymentMethod = paymentMethod;
//    }
    public Person getPerson() {
        return person;
    }

    public void setPerson(Person person) {
        this.person = person;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public CliantType getCliantType() {
        return cliantType;
    }

    public void setCliantType(CliantType cliantType) {
        this.cliantType = cliantType;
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

    public String getPrintingName() {
        return printingName;
    }

    public void setPrintingName(String printingName) {
        this.printingName = printingName;
    }

//    public double getDiscountPercent() {
//        return discountPercent;
//    }
//
//    public void setDiscountPercent(double discountPercent) {
//        this.discountPercent = discountPercent;
//    }
    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public boolean isValidForChanneling() {
        return validForChanneling;
    }

    public void setValidForChanneling(boolean validForChanneling) {
        this.validForChanneling = validForChanneling;
    }

    public boolean isValidForInpatientBills() {
        return validForInpatientBills;
    }

    public void setValidForInpatientBills(boolean validForInpatientBills) {
        this.validForInpatientBills = validForInpatientBills;
    }

    public boolean isStaffMemberRequired() {
        return staffMemberRequired;
    }

    public void setStaffMemberRequired(boolean staffMemberRequired) {
        this.staffMemberRequired = staffMemberRequired;
    }

    public boolean isMembershipRequired() {
        return membershipRequired;
    }

    public void setMembershipRequired(boolean membershipRequired) {
        this.membershipRequired = membershipRequired;
    }

    public boolean isStaffRequired() {
        return staffRequired;
    }

    public void setStaffRequired(boolean staffRequired) {
        this.staffRequired = staffRequired;
    }

    public boolean isStaffOrFamilyRequired() {
        return staffOrFamilyRequired;
    }

    public void setStaffOrFamilyRequired(boolean staffOrFamilyRequired) {
        this.staffOrFamilyRequired = staffOrFamilyRequired;
    }

    public boolean isMemberRequired() {
        return memberRequired;
    }

    public void setMemberRequired(boolean memberRequired) {
        this.memberRequired = memberRequired;
    }

    public boolean isMemberOrFamilyRequired() {
        return memberOrFamilyRequired;
    }

    public void setMemberOrFamilyRequired(boolean memberOrFamilyRequired) {
        this.memberOrFamilyRequired = memberOrFamilyRequired;
    }

    public boolean isSeniorCitizenRequired() {
        return seniorCitizenRequired;
    }

    public void setSeniorCitizenRequired(boolean seniorCitizenRequired) {
        this.seniorCitizenRequired = seniorCitizenRequired;
    }

    public boolean isPregnantMotherRequired() {
        return pregnantMotherRequired;
    }

    public void setPregnantMotherRequired(boolean pregnantMotherRequired) {
        this.pregnantMotherRequired = pregnantMotherRequired;
    }

    public Date getExpiryDate() {
        return expiryDate;
    }

    public void setExpirayDate(Date expiryDate) {
        this.expiryDate = expiryDate;
    }

    public Boolean getExpired() {
        if (expiryDate == null) {
            return false;
        }
        expired = new Date().after(expiryDate);
        return expired;
    }

    public void setExpiryDate(Date expiryDate) {
        this.expiryDate = expiryDate;
    }

    public Double getMinimumBillValue() {
        return minimumBillValue;
    }

    public void setMinimumBillValue(Double minimumBillValue) {
        this.minimumBillValue = minimumBillValue;
    }

    public boolean isFlatRate() {
        return flatRate != null && flatRate;
    }

    public void setFlatRate(boolean flatRate) {
        this.flatRate = flatRate;
    }

}
