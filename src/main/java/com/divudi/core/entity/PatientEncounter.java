/*
* Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.entity;

import com.divudi.core.data.EncounterType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.SymanticType;
import com.divudi.core.data.inward.EncounterRegistrationFlag;
import com.divudi.core.data.inward.PatientEncounterType;
import com.divudi.core.entity.clinical.ClinicalEntity;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.entity.inward.AdmissionCancellationReason;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.inward.EncounterComponent;
import com.divudi.core.entity.inward.PatientRoom;
import com.divudi.core.entity.inward.Reservation;
import java.io.Serializable;
import java.text.DecimalFormat;
import java.util.*;
import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Inheritance;
import javax.persistence.Lob;
import javax.persistence.ManyToOne;
import javax.persistence.OneToMany;
import javax.persistence.PrePersist;
import javax.persistence.PreUpdate;
import javax.persistence.Temporal;
import javax.persistence.Transient;

import static com.divudi.core.util.CommonFunctions.formatDate;

/**
 *
 * @author buddhika
 */
@Entity
@Inheritance
public class PatientEncounter implements Serializable, RetirableEntity {
//    @OneToMany(mappedBy = "patientEncounter",cascade = CascadeType.ALL,fetch = FetchType.LAZY)
//     List<PatientRoom> patientRooms;

    @OneToMany(mappedBy = "patientEncounter", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    List<EncounterComponent> encounterComponents;

    static final long serialVersionUID = 1L;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    //Main Properties
    Long id;
    String bhtNo;
    @Enumerated
    private EncounterType encounterType;
    long bhtLong;
    private Long encounterId;
    @ManyToOne
    Patient patient;
    @ManyToOne
    Person guardian;
    @ManyToOne
    private Item guardianRelationshipToPatient;
    @ManyToOne
    private PatientRoom currentPatientRoom;
    @ManyToOne
    private Item item;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date fromTime;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date toTime;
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
    @Enumerated(EnumType.STRING)
    PaymentMethod paymentMethod;
    @ManyToOne
    private PaymentScheme paymentScheme;
    @ManyToOne
    Institution creditCompany;
    @ManyToOne
    private Staff referringDoctor;
    @ManyToOne
    private Staff opdDoctor;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date dateOfAdmission;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date timeOfAdmission;
    @ManyToOne
    AdmissionType admissionType;
    @javax.persistence.ManyToOne
    private com.divudi.core.entity.inward.InpatientPackage inpatientPackage;
    /**
     * The INWARD_SERVICE_BATCH_BILL holding the automatic admission charges
     * generated for this encounter (issue #23594). Null until they are
     * generated, and the idempotency key that stops a re-save from charging
     * twice - the batch bill itself carries only a patient, never an encounter,
     * so there is nothing else to key off.
     */
    @javax.persistence.ManyToOne
    private Bill admissionChargeBatchBill;
    Boolean discharged = false;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date timeOfDischarge;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date dateOfDischarge;

    // Clinical discharge — set on the parent admission when doctor confirms clinical clearance
    Boolean clinicallyDischarged = false;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date clinicalDischargeDateTime;
    @ManyToOne
    private WebUser clinicalDischargedBy;

    // Room discharge mirror — set on the parent admission when the last room is vacated
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date roomDischargeDateTime;
    @ManyToOne
    private WebUser roomDischargedBy;
    // Nursing discharge (stage 4) — nurse confirms patient education, meds explained, transport arranged
    private Boolean nursingDischarged = false;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date nursingDischargeDateTime;
    @ManyToOne
    private WebUser nursingDischargedBy;
    @Lob
    private String nursingDischargeNotes;
    // Professional payments hold — blocks professional fee payment (not charge entry) for this BHT
    private Boolean professionalPaymentsOnHold = false;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date professionalPaymentsHoldDateTime;
    @ManyToOne
    private WebUser professionalPaymentsHoldBy;
    @Lob
    private String professionalPaymentsHoldNotes;
    // Physical discharge (stage 5) — nurse marks time patient physically leaves the hospital
    private Boolean physicalDischarged = false;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date physicalDischargeDateTime;
    @ManyToOne
    private WebUser physicalDischargedBy;
    double creditLimit;
    double creditUsedAmount;
    private double creditPaidAmount;
    @Enumerated(EnumType.STRING)
    PatientEncounterType patientEncounterType;

    /**
     * Operational / clinical flag for this encounter, set at registration time.
     * Defaults to {@link EncounterRegistrationFlag#STANDARD} so existing and
     * normal admissions need no badge. Used to mark special scenarios such as
     * On Admission Death. (Issue #21182)
     */
    @Enumerated(EnumType.STRING)
    private EncounterRegistrationFlag encounterRegistrationFlag = EncounterRegistrationFlag.STANDARD;
    @OneToMany(mappedBy = "parentEncounter")
    List<PatientEncounter> childEncounters;
    @OneToMany(mappedBy = "encounter", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    List<ClinicalFindingValue> clinicalFindingValues;
    String name;
    @Temporal(javax.persistence.TemporalType.DATE)
    Date encounterDate;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date encounterDateTime;
    @ManyToOne
    PatientEncounter parentEncounter;
    @ManyToOne
    BillSession billSession;
    private boolean paymentFinalized;
    String referanceNo;
    String policyNo;
    boolean foriegner;
    boolean claimable;
    double grantTotal;
    double discount;
    double netTotal;
    double adjustedTotal;
    @Transient
    Date timePeriod;
    @Transient
    double transTotal;
    @Transient
    double transPaid;
    @Transient
    double transPaidByCompany;
    @Transient
    double transPaidByPatient;
    @Transient
    long transDayCount;
    @ManyToOne
    Bill finalBill;

    @ManyToOne
    Institution referredByInstitution;
    String referralId;

    @Deprecated
    private Double visitWeight = null;
    private Double weight = null;
    private Long sbp = null;
    private Long dbp = null;
    private Double bmi = null;
    private Long pr = null;
    private Double height = null;
    private Integer respiratoryRate = null;
    private Integer pfr = null;
    private Double saturation = null;
    private Double temperature = null;
    @ManyToOne
    private Institution workplace;
    @ManyToOne
    private Person referringPerson;
    @ManyToOne
    private Staff referringConsultant;
    @ManyToOne
    private Staff referringStaff;
    /** Why the admission was cancelled, from the admin-maintained list (#25745). Empty for older cancellations. */
    @ManyToOne
    private AdmissionCancellationReason cancellationReason;
    /** The doctor or staff member who decided the cancellation (#25745). Empty for older cancellations. */
    @ManyToOne
    private Staff cancellationDecidedBy;
    private boolean convertedToAnotherEncounter;
    @ManyToOne
    private ClinicalEntity primaryReason;
    private String referringMethod;
    private boolean roomAdmitted;

    @ManyToOne
    private Reservation encounterReservation;

    @Lob
    String comments;
    @Lob
    private String planOfAction;

    // Clinical discharge content fields — used on the child ClinicalDischarge record
    @ManyToOne
    private ClinicalEntity dischargeCondition;
    @Lob
    private String followUpPlan;
    @Lob
    private String activityInstructions;
    @Lob
    private String dietInstructions;
    @Transient
    List<ClinicalFindingValue> diagnosis;
    @ManyToOne
    Department department;
    @ManyToOne
    private Institution institution;

    @Transient
    List<ClinicalFindingValue> investigations;

    @Transient
    List<ClinicalFindingValue> symptoms;

    @Transient
    List<ClinicalFindingValue> signs;

    @Transient
    List<ClinicalFindingValue> procedures;

    @Transient
    List<ClinicalFindingValue> plans;

    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date printingAdmissionTime;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date printingDischargeTime;

    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date lastProcessAt;
    @ManyToOne
    private WebUser lastProcessBy;
    private double totalAtFinalProcessing;
    private double discountAvailableAtFinalProcessing;
    private double totalPatientPaidAtFinalProcessing;
    private double totalCompanyPaidAtFinalProcessing;
    private double amountDueAtFinalProcessing;

    // Discount (an amount) given at the Interim Bill stage. Null when none. Kept here so
    // the Final Bill can read it back (issue #26526).
    private Double interimBillDiscount;
    @Column(length = 500)
    private String interimDiscountComment;

    // Transient method for BP
    public String getBp() {
        if (getSbp() != null && getDbp() != null) {
            return sbp + "/" + dbp + " mmHg";
        }
        return ""; // or some default value
    }

    public void setBp(Long sdp, Long dbp) {
        this.sbp = sdp;
        this.dbp = dbp;

    }

    // Transient method for BMI
    public String getBmiFormatted() {
        if (bmi != null) {
            DecimalFormat df = new DecimalFormat("#.0");
            return df.format(bmi) + " kg/m²";
        }
        return ""; // or some default value
    }

    public double getTransPaidByCompany() {
        return transPaidByCompany;
    }

    public void setTransPaidByCompany(double transPaidByCompany) {
        this.transPaidByCompany = transPaidByCompany;
    }

    public double getTransPaidByPatient() {
        return transPaidByPatient;
    }

    public void setTransPaidByPatient(double transPaidByPatient) {
        this.transPaidByPatient = transPaidByPatient;
    }

    public double getTransTotal() {
        return transTotal;
    }

    public void setTransTotal(double transTotal) {
        this.transTotal = transTotal;
    }

    public double getTransPaid() {
        return transPaid;
    }

    public void setTransPaid(double transPaid) {
        this.transPaid = transPaid;
    }

    public boolean getRetired() {
        return retired;
    }

    public double getGrantTotal() {
        return grantTotal;
    }

    public void setGrantTotal(double grantTotal) {
        this.grantTotal = grantTotal;
    }

    public double getDiscount() {
        return discount;
    }

    public void setDiscount(double discount) {
        this.discount = discount;
    }

    public double getNetTotal() {
        return netTotal;
    }

    public void setNetTotal(double netTotal) {
        this.netTotal = netTotal;
    }

    public double getAdjustedTotal() {
        return adjustedTotal;
    }

    public void setAdjustedTotal(double adjustedTotal) {
        this.adjustedTotal = adjustedTotal;
    }

    public Date getTimePeriod() {
        Calendar calFrm = Calendar.getInstance();
        Calendar calTo = Calendar.getInstance();
        calFrm.setTime(fromTime);
        calTo.setTime(toTime);

        Long lg = calFrm.getTimeInMillis() - calTo.getTimeInMillis();

        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(lg);

        timePeriod = cal.getTime();

        return timePeriod;
    }

    public void setTimePeriod(Date timePeriod) {
        this.timePeriod = timePeriod;
    }

    public boolean isForiegner() {
        return foriegner;
    }

    public void setForiegner(boolean foriegner) {
        this.foriegner = foriegner;
    }

    public boolean isClaimable() {
        return claimable;
    }

    public void setClaimable(boolean claimable) {
        this.claimable = claimable;
    }

    public List<ClinicalFindingValue> getDiagnosis() {
        if (diagnosis == null) {
            diagnosis = new ArrayList<>();
            for (ClinicalFindingValue v : clinicalFindingValues) {

                if (v.getClinicalFindingItem().getSymanticType() == SymanticType.Disease_or_Syndrome) {
                    diagnosis.add(v);
                }
            }
        }
        return diagnosis;
    }

    public void setDiagnosis(List<ClinicalFindingValue> diagnosis) {
        this.diagnosis = diagnosis;
    }

    public List<ClinicalFindingValue> getInvestigations() {
        if (investigations == null) {
            investigations = new ArrayList<>();
            for (ClinicalFindingValue v : clinicalFindingValues) {
                if (v.getClinicalFindingItem().getSymanticType() == SymanticType.Laboratory_Procedure) {
                    investigations.add(v);
                }
            }

        }
        return investigations;
    }

    public void setInvestigations(List<ClinicalFindingValue> investigations) {
        this.investigations = investigations;
    }

    public List<ClinicalFindingValue> getSymptoms() {
        if (symptoms == null) {
            symptoms = new ArrayList<>();
            for (ClinicalFindingValue v : clinicalFindingValues) {
                if (v.getClinicalFindingItem().getSymanticType() == SymanticType.Symptom) {
                    symptoms.add(v);
                }
            }

        }
        return symptoms;
    }

    public void setSymptoms(List<ClinicalFindingValue> symptoms) {
        this.symptoms = symptoms;
    }

    public List<ClinicalFindingValue> getSigns() {
        if (signs == null) {
            signs = new ArrayList<>();
            for (ClinicalFindingValue v : clinicalFindingValues) {
                if (v.getClinicalFindingItem().getSymanticType() == SymanticType.Sign) {
                    signs.add(v);
                }
            }
        }
        return signs;
    }

    public void setSigns(List<ClinicalFindingValue> signs) {
        this.signs = signs;
    }

    public List<ClinicalFindingValue> getProcedures() {
        if (procedures == null) {
            procedures = new ArrayList<>();
            for (ClinicalFindingValue v : clinicalFindingValues) {
                if (v.getClinicalFindingItem().getSymanticType() == SymanticType.Therapeutic_Procedure) {
                    procedures.add(v);
                }
            }
        }
        return procedures;
    }

    public void setProcedures(List<ClinicalFindingValue> procedures) {
        this.procedures = procedures;
    }

    public List<ClinicalFindingValue> getPlans() {
        if (plans == null) {
            plans = new ArrayList<>();
            for (ClinicalFindingValue v : clinicalFindingValues) {
                if (v.getClinicalFindingItem().getSymanticType() == SymanticType.Preventive_Procedure) {
                    plans.add(v);
                }
            }
        }
        return plans;
    }

    public void setPlans(List<ClinicalFindingValue> plans) {
        this.plans = plans;
    }

    public BillSession getBillSession() {
        return billSession;
    }

    public void setBillSession(BillSession billSession) {
        this.billSession = billSession;
    }

    public List<PatientEncounter> getChildEncounters() {
        return childEncounters;
    }

    public void setChildEncounters(List<PatientEncounter> childEncounters) {
        this.childEncounters = childEncounters;
    }

    public PatientEncounter getParentEncounter() {
        return parentEncounter;
    }

    public void setParentEncounter(PatientEncounter parentEncounter) {
        this.parentEncounter = parentEncounter;
    }

    public List<ClinicalFindingValue> getClinicalFindingValues() {
        if (clinicalFindingValues == null) {
            clinicalFindingValues = new ArrayList<>();
        }
        return clinicalFindingValues;
    }

    public void setClinicalFindingValues(List<ClinicalFindingValue> clinicalFindingValues) {
        this.clinicalFindingValues = clinicalFindingValues;
    }

    public PatientEncounterType getPatientEncounterType() {
        return patientEncounterType;
    }

    public void setPatientEncounterType(PatientEncounterType patientEncounterType) {
        this.patientEncounterType = patientEncounterType;
    }

    public EncounterRegistrationFlag getEncounterRegistrationFlag() {
        // Legacy rows created before this feature load with a NULL column. There is
        // no meaningful "unknown" flag state — such an encounter simply was a
        // standard admission — so normalise NULL to STANDARD on read. (Issue #21182)
        return encounterRegistrationFlag == null
                ? EncounterRegistrationFlag.STANDARD
                : encounterRegistrationFlag;
    }

    public void setEncounterRegistrationFlag(EncounterRegistrationFlag encounterRegistrationFlag) {
        this.encounterRegistrationFlag = encounterRegistrationFlag;
    }

    /**
     * Guarantees the encounter flag is never persisted as NULL. New entities
     * already carry the STANDARD field default; this hook additionally
     * back-fills STANDARD on the next write of any legacy row whose column is
     * still NULL, so persisted rows progressively converge on a non-null value
     * alongside the one-time DB migration (v2.1.20). (Issue #21182)
     */
    @PrePersist
    @PreUpdate
    private void defaultEncounterRegistrationFlag() {
        if (encounterRegistrationFlag == null) {
            encounterRegistrationFlag = EncounterRegistrationFlag.STANDARD;
        }
    }

    public Institution getCreditCompany() {
        return creditCompany;
    }

    public void setCreditCompany(Institution creditCompany) {
        this.creditCompany = creditCompany;
    }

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

        if (!(object instanceof PatientEncounter)) {
            return false;
        }
        PatientEncounter other = (PatientEncounter) object;
        if ((this.id == null && other.id != null) || (this.id != null && !this.id.equals(other.id))) {
            return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.PatientEncounter[ id=" + id + " ]";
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

    public Patient getPatient() {
        return patient;
    }

    public void setPatient(Patient patient) {
        this.patient = patient;
    }

    public long getBhtLong() {
        return bhtLong;
    }

    public void setBhtLong(long bhtLong) {
        this.bhtLong = bhtLong;
    }

    public String getBhtNo() {
        return bhtNo;
    }

    public void setBhtNo(String bhtNo) {
        this.bhtNo = bhtNo;
    }

    public Person getGuardian() {
        if (guardian == null) {
            guardian = new Person();
        }
        return guardian;
    }

    public void setGuardian(Person guardian) {
        this.guardian = guardian;
    }

    public Date getDateOfAdmission() {
        return dateOfAdmission;
    }

    public void setDateOfAdmission(Date dateOfAdmission) {
        this.dateOfAdmission = dateOfAdmission;
        printingAdmissionTime = dateOfAdmission;
    }

    public Date getTimeOfAdmission() {
        return timeOfAdmission;
    }

    public void setTimeOfAdmission(Date timeOfAdmission) {
        this.timeOfAdmission = timeOfAdmission;
    }

    public AdmissionType getAdmissionType() {
        return admissionType;
    }

    public void setAdmissionType(AdmissionType admissionType) {
        this.admissionType = admissionType;
    }

    public com.divudi.core.entity.inward.InpatientPackage getInpatientPackage() {
        return inpatientPackage;
    }

    public void setInpatientPackage(com.divudi.core.entity.inward.InpatientPackage inpatientPackage) {
        this.inpatientPackage = inpatientPackage;
    }

    public Bill getAdmissionChargeBatchBill() {
        return admissionChargeBatchBill;
    }

    public void setAdmissionChargeBatchBill(Bill admissionChargeBatchBill) {
        this.admissionChargeBatchBill = admissionChargeBatchBill;
    }

    public Boolean isDischarged() {
        return discharged;
    }

    public Boolean getDischarged() {
        return discharged;
    }

    public void setDischarged(Boolean discharged) {
        this.discharged = discharged;
    }

    public Date getTimeOfDischarge() {
        return timeOfDischarge;
    }

    public void setTimeOfDischarge(Date timeOfDischarge) {
        this.timeOfDischarge = timeOfDischarge;
    }

    public Date getDateOfDischarge() {
        return dateOfDischarge;
    }

    public void setDateOfDischarge(Date dateOfDischarge) {
        this.dateOfDischarge = dateOfDischarge;
        this.printingDischargeTime = dateOfDischarge;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public PaymentScheme getPaymentScheme() {
        return paymentScheme;
    }

    public void setPaymentScheme(PaymentScheme paymentScheme) {
        this.paymentScheme = paymentScheme;
    }

    public double getCreditLimit() {
        return creditLimit;
    }

    public void setCreditLimit(double creditLimit) {
        this.creditLimit = creditLimit;
    }

    public double getCreditUsedAmount() {
        return creditUsedAmount;
    }

    public void setCreditUsedAmount(double creditUsedAmount) {
        this.creditUsedAmount = creditUsedAmount;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Date getEncounterDate() {
        if (encounterDate == null) {
            encounterDate = createdAt;
        }
        return encounterDate;
    }

    public void setEncounterDate(Date encounterDate) {
        this.encounterDate = encounterDate;
    }

    public List<EncounterComponent> getEncounterComponents() {
        return encounterComponents;
    }

    public void setEncounterComponents(List<EncounterComponent> encounterComponents) {
        this.encounterComponents = encounterComponents;
    }

//    public List<PatientRoom> getPatientRooms() {
//        return patientRooms;
//    }
//
//    public void setPatientRooms(List<PatientRoom> patientRooms) {
//        this.patientRooms = patientRooms;
//    }
//
//    public PatientRoom getLastPateintRoom(){
//        return getPatientRooms().get(getPatientRooms().size()-1);
//    }
    public Item getItem() {
        return item;
    }

    public void setItem(Item item) {
        this.item = item;
    }

    public Date getFromTime() {
        return fromTime;
    }

    public void setFromTime(Date fromTime) {
        this.fromTime = fromTime;
    }

    public Date getToTime() {
        return toTime;
    }

    public void setToTime(Date toTime) {
        this.toTime = toTime;
    }

    public boolean isPaymentFinalized() {
        return paymentFinalized;
    }

    public void setPaymentFinalized(boolean paymentFinalized) {
        this.paymentFinalized = paymentFinalized;
    }

    public PatientRoom getCurrentPatientRoom() {
        return currentPatientRoom;
    }

    public void setCurrentPatientRoom(PatientRoom currentPatientRoom) {
        this.currentPatientRoom = currentPatientRoom;
    }

    public String getReferanceNo() {
        return referanceNo;
    }

    public void setReferanceNo(String referanceNo) {
        this.referanceNo = referanceNo;
    }

    public String getPolicyNo() {
        return policyNo;
    }

    public void setPolicyNo(String policyNo) {
        this.policyNo = policyNo;
    }

    public Staff getReferringDoctor() {
        return referringDoctor;
    }

    public void setReferringDoctor(Staff referringDoctor) {
        this.referringDoctor = referringDoctor;
    }

    public Staff getOpdDoctor() {
        return opdDoctor;
    }

    public void setOpdDoctor(Staff opdDoctor) {
        this.opdDoctor = opdDoctor;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public String getComments() {
        return comments;
    }

    public void setComments(String comments) {
        this.comments = comments;
    }

    public String getPlanOfAction() {
        return planOfAction;
    }

    public void setPlanOfAction(String planOfAction) {
        this.planOfAction = planOfAction;
    }

    public double getCreditPaidAmount() {
        return creditPaidAmount;
    }

    public double getPaidByCreditCompany() {
        return 0 - creditPaidAmount;
    }

    public void setCreditPaidAmount(double creditPaidAmount) {
        this.creditPaidAmount = creditPaidAmount;
    }

    public Date getPrintingAdmissionTime() {
        if (printingAdmissionTime == null) {
            printingAdmissionTime = dateOfAdmission;
        }
        return printingAdmissionTime;
    }

    public void setPrintingAdmissionTime(Date printingAdmissionTime) {
        this.printingAdmissionTime = printingAdmissionTime;
    }

    public Date getPrintingDischargeTime() {
        if (printingDischargeTime == null) {
            printingDischargeTime = dateOfDischarge;
        }
        return printingDischargeTime;
    }

    public void setPrintingDischargeTime(Date printingDischargeTime) {
        this.printingDischargeTime = printingDischargeTime;
    }

    public Boolean getClinicallyDischarged() {
        return clinicallyDischarged;
    }

    public boolean isClinicallyDischarged() {
        return Boolean.TRUE.equals(clinicallyDischarged);
    }

    public void setClinicallyDischarged(Boolean clinicallyDischarged) {
        this.clinicallyDischarged = clinicallyDischarged;
    }

    public Date getClinicalDischargeDateTime() {
        return clinicalDischargeDateTime;
    }

    public void setClinicalDischargeDateTime(Date clinicalDischargeDateTime) {
        this.clinicalDischargeDateTime = clinicalDischargeDateTime;
    }

    public WebUser getClinicalDischargedBy() {
        return clinicalDischargedBy;
    }

    public void setClinicalDischargedBy(WebUser clinicalDischargedBy) {
        this.clinicalDischargedBy = clinicalDischargedBy;
    }

    public Date getRoomDischargeDateTime() {
        return roomDischargeDateTime;
    }

    public void setRoomDischargeDateTime(Date roomDischargeDateTime) {
        this.roomDischargeDateTime = roomDischargeDateTime;
    }

    public WebUser getRoomDischargedBy() {
        return roomDischargedBy;
    }

    public void setRoomDischargedBy(WebUser roomDischargedBy) {
        this.roomDischargedBy = roomDischargedBy;
    }

    public Boolean getNursingDischarged() {
        return nursingDischarged;
    }

    public boolean isNursingDischarged() {
        return Boolean.TRUE.equals(nursingDischarged);
    }

    public void setNursingDischarged(Boolean nursingDischarged) {
        this.nursingDischarged = nursingDischarged;
    }

    public Date getNursingDischargeDateTime() {
        return nursingDischargeDateTime;
    }

    public void setNursingDischargeDateTime(Date nursingDischargeDateTime) {
        this.nursingDischargeDateTime = nursingDischargeDateTime;
    }

    public WebUser getNursingDischargedBy() {
        return nursingDischargedBy;
    }

    public void setNursingDischargedBy(WebUser nursingDischargedBy) {
        this.nursingDischargedBy = nursingDischargedBy;
    }

    public String getNursingDischargeNotes() {
        return nursingDischargeNotes;
    }

    public void setNursingDischargeNotes(String nursingDischargeNotes) {
        this.nursingDischargeNotes = nursingDischargeNotes;
    }

    public Boolean getProfessionalPaymentsOnHold() {
        return professionalPaymentsOnHold;
    }

    public boolean isProfessionalPaymentsOnHold() {
        return Boolean.TRUE.equals(professionalPaymentsOnHold);
    }

    public void setProfessionalPaymentsOnHold(Boolean professionalPaymentsOnHold) {
        this.professionalPaymentsOnHold = professionalPaymentsOnHold;
    }

    public Date getProfessionalPaymentsHoldDateTime() {
        return professionalPaymentsHoldDateTime;
    }

    public void setProfessionalPaymentsHoldDateTime(Date professionalPaymentsHoldDateTime) {
        this.professionalPaymentsHoldDateTime = professionalPaymentsHoldDateTime;
    }

    public WebUser getProfessionalPaymentsHoldBy() {
        return professionalPaymentsHoldBy;
    }

    public void setProfessionalPaymentsHoldBy(WebUser professionalPaymentsHoldBy) {
        this.professionalPaymentsHoldBy = professionalPaymentsHoldBy;
    }

    public String getProfessionalPaymentsHoldNotes() {
        return professionalPaymentsHoldNotes;
    }

    public void setProfessionalPaymentsHoldNotes(String professionalPaymentsHoldNotes) {
        this.professionalPaymentsHoldNotes = professionalPaymentsHoldNotes;
    }

    public Boolean getPhysicalDischarged() {
        return physicalDischarged;
    }

    public boolean isPhysicalDischarged() {
        return Boolean.TRUE.equals(physicalDischarged);
    }

    public void setPhysicalDischarged(Boolean physicalDischarged) {
        this.physicalDischarged = physicalDischarged;
    }

    public Date getPhysicalDischargeDateTime() {
        return physicalDischargeDateTime;
    }

    public void setPhysicalDischargeDateTime(Date physicalDischargeDateTime) {
        this.physicalDischargeDateTime = physicalDischargeDateTime;
    }

    public WebUser getPhysicalDischargedBy() {
        return physicalDischargedBy;
    }

    public void setPhysicalDischargedBy(WebUser physicalDischargedBy) {
        this.physicalDischargedBy = physicalDischargedBy;
    }

    public ClinicalEntity getDischargeCondition() {
        return dischargeCondition;
    }

    public void setDischargeCondition(ClinicalEntity dischargeCondition) {
        this.dischargeCondition = dischargeCondition;
    }

    public String getFollowUpPlan() {
        return followUpPlan;
    }

    public void setFollowUpPlan(String followUpPlan) {
        this.followUpPlan = followUpPlan;
    }

    public String getActivityInstructions() {
        return activityInstructions;
    }

    public void setActivityInstructions(String activityInstructions) {
        this.activityInstructions = activityInstructions;
    }

    public String getDietInstructions() {
        return dietInstructions;
    }

    public void setDietInstructions(String dietInstructions) {
        this.dietInstructions = dietInstructions;
    }

    public Bill getFinalBill() {
        return finalBill;
    }

    public void setFinalBill(Bill finalBill) {
        this.finalBill = finalBill;
    }

    public Institution getReferredByInstitution() {
        return referredByInstitution;
    }

    public void setReferredByInstitution(Institution referredByInstitution) {
        this.referredByInstitution = referredByInstitution;
    }

    public String getReferralId() {
        return referralId;
    }

    public void setReferralId(String referralId) {
        this.referralId = referralId;
    }

    public long getTransDayCount() {
        return transDayCount;
    }

    public void setTransDayCount(long transDayCount) {
        this.transDayCount = transDayCount;
    }

    public EncounterType getEncounterType() {
        if (encounterType == null) {
            encounterType = EncounterType.Admission;
        }
        return encounterType;
    }

    public void setEncounterType(EncounterType encounterType) {
        this.encounterType = encounterType;
    }

    public Long getEncounterId() {
        return encounterId;
    }

    public void setEncounterId(Long encounterId) {
        this.encounterId = encounterId;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public Double getVisitWeight() {
        return visitWeight;
    }

    public void setVisitWeight(Double visitWeight) {
        this.visitWeight = visitWeight;
    }

    public Long getSbp() {
        return sbp;
    }

    public void setSbp(Long sbp) {
        this.sbp = sbp;
    }

    public Long getDbp() {
        return dbp;
    }

    public void setDbp(Long dbp) {
        this.dbp = dbp;
    }

    public Double getBmi() {
        return bmi;
    }

    public void setBmi(Double bmi) {
        this.bmi = bmi;
    }

    public Long getPr() {
        return pr;
    }

    public void setPr(Long pr) {
        this.pr = pr;
    }

    public Date getEncounterDateTime() {
        return encounterDateTime;
    }

    public void setEncounterDateTime(Date encounterDateTime) {
        this.encounterDateTime = encounterDateTime;
    }

    public Double getHeight() {
        return height;
    }

    public void setHeight(Double height) {
        this.height = height;
        calculateBmi();
    }

    public Double getWeight() {
        return weight;
    }

    public void setWeight(Double weight) {
        this.weight = weight;
        calculateBmi();
    }

    private void calculateBmi() {
        if (this.height == null || this.weight == null) {
            return;
        }

        double heightInMeters = this.height / 100;
        if (heightInMeters > 0) {
            this.bmi = this.weight / Math.pow(heightInMeters, 2);
        }
    }

    public Institution getWorkplace() {
        return workplace;
    }

    public void setWorkplace(Institution workplace) {
        this.workplace = workplace;
    }

    public Person getReferringPerson() {
        return referringPerson;
    }

    public void setReferringPerson(Person referringPerson) {
        this.referringPerson = referringPerson;
    }

    public Staff getReferringConsultant() {
        return referringConsultant;
    }

    public void setReferringConsultant(Staff referringConsultant) {
        this.referringConsultant = referringConsultant;
    }

    public AdmissionCancellationReason getCancellationReason() {
        return cancellationReason;
    }

    public void setCancellationReason(AdmissionCancellationReason cancellationReason) {
        this.cancellationReason = cancellationReason;
    }

    public Staff getCancellationDecidedBy() {
        return cancellationDecidedBy;
    }

    public void setCancellationDecidedBy(Staff cancellationDecidedBy) {
        this.cancellationDecidedBy = cancellationDecidedBy;
    }

    public Staff getReferringStaff() {
        return referringStaff;
    }

    public void setReferringStaff(Staff referringStaff) {
        this.referringStaff = referringStaff;
    }

    public Integer getRespiratoryRate() {
        return respiratoryRate;
    }

    public void setRespiratoryRate(Integer respiratoryRate) {
        this.respiratoryRate = respiratoryRate;
    }

    public Integer getPfr() {
        return pfr;
    }

    public void setPfr(Integer pfr) {
        this.pfr = pfr;
    }

    public Double getSaturation() {
        return saturation;
    }

    public void setSaturation(Double saturation) {
        this.saturation = saturation;
    }

    public Double getTemperature() {
        return temperature;
    }

    public void setTemperature(Double temperature) {
        this.temperature = temperature;
    }

    public Item getGuardianRelationshipToPatient() {
        return guardianRelationshipToPatient;
    }

    public void setGuardianRelationshipToPatient(Item guardianRelationshipToPatient) {
        this.guardianRelationshipToPatient = guardianRelationshipToPatient;
    }

    public boolean isConvertedToAnotherEncounter() {
        return convertedToAnotherEncounter;
    }

    public void setConvertedToAnotherEncounter(boolean convertedToAnotherEncounter) {
        this.convertedToAnotherEncounter = convertedToAnotherEncounter;
    }

    public ClinicalEntity getPrimaryReason() {
        return primaryReason;
    }

    public void setPrimaryReason(ClinicalEntity primaryReason) {
        this.primaryReason = primaryReason;
    }

    public static Map<String, String> toMap(PatientEncounter e) {
        Map<String, String> m = new HashMap<>();
        if (e == null) {
            return m;
        }
        if (e.getBhtNo() != null) {
            m.put("{bht}", e.getBhtNo());
        }
        if (e.getBhtNo() != null) {
            m.put("{bht}", e.getBhtNo());
        }
        if (e.getDateOfAdmission() != null) {
            m.put("{date_of_admission}", formatDate(e.getDateOfAdmission(), "dd/MMMM/yyyy"));
        }
        if (e.getDateOfDischarge() != null) {
            m.put("{date_of_discharge}", formatDate(e.getDateOfDischarge(), "dd/MMMM/yyyy"));
        }
        if (e.getBhtNo() != null) {
            m.put("{bht}", e.getBhtNo());
        }
        if (e.getOpdDoctor() != null) {
            m.put("{opd_doctor}", e.getOpdDoctor().getPerson().getNameWithTitle());
        }
        if (e.getReferringDoctor() != null) {
            m.put("{referring_doctor}", e.getReferringDoctor().getPerson().getNameWithTitle());
        }
        if (e.getPatient() != null) {
            Map<String, String> p = Patient.toMap(e.getPatient());
            p.forEach(m::putIfAbsent);
        }
        return m;
    }

    public String getReferringMethod() {
        return referringMethod;
    }

    public void setReferringMethod(String referringMethod) {
        this.referringMethod = referringMethod;
    }

    public boolean isRoomAdmitted() {
        return roomAdmitted;
    }

    public void setRoomAdmitted(boolean roomAdmitted) {
        this.roomAdmitted = roomAdmitted;
    }

    public Reservation getEncounterReservation() {
        return encounterReservation;
    }

    public void setEncounterReservation(Reservation encounterReservation) {
        this.encounterReservation = encounterReservation;
    }

    public Date getLastProcessAt() {
        return lastProcessAt;
    }

    public void setLastProcessAt(Date lastProcessAt) {
        this.lastProcessAt = lastProcessAt;
    }

    public WebUser getLastProcessBy() {
        return lastProcessBy;
    }

    public void setLastProcessBy(WebUser lastProcessBy) {
        this.lastProcessBy = lastProcessBy;
    }

    public double getTotalAtFinalProcessing() {
        return totalAtFinalProcessing;
    }

    public void setTotalAtFinalProcessing(double totalAtFinalProcessing) {
        this.totalAtFinalProcessing = totalAtFinalProcessing;
    }

    public double getTotalPatientPaidAtFinalProcessing() {
        return totalPatientPaidAtFinalProcessing;
    }

    public void setTotalPatientPaidAtFinalProcessing(double totalPatientPaidAtFinalProcessing) {
        this.totalPatientPaidAtFinalProcessing = totalPatientPaidAtFinalProcessing;
    }

    public double getTotalCompanyPaidAtFinalProcessing() {
        return totalCompanyPaidAtFinalProcessing;
    }

    public void setTotalCompanyPaidAtFinalProcessing(double totalCompanyPaidAtFinalProcessing) {
        this.totalCompanyPaidAtFinalProcessing = totalCompanyPaidAtFinalProcessing;
    }

    public double getAmountDueAtFinalProcessing() {
        return amountDueAtFinalProcessing;
    }

    public void setAmountDueAtFinalProcessing(double amountDueAtFinalProcessing) {
        this.amountDueAtFinalProcessing = amountDueAtFinalProcessing;
    }

    public Double getInterimBillDiscount() {
        return interimBillDiscount;
    }

    public void setInterimBillDiscount(Double interimBillDiscount) {
        this.interimBillDiscount = interimBillDiscount;
    }

    public String getInterimDiscountComment() {
        return interimDiscountComment;
    }

    public void setInterimDiscountComment(String interimDiscountComment) {
        this.interimDiscountComment = interimDiscountComment;
    }

    public double getDiscountAvailableAtFinalProcessing() {
        return discountAvailableAtFinalProcessing;
    }

    public void setDiscountAvailableAtFinalProcessing(double discountAvailableAtFinalProcessing) {
        this.discountAvailableAtFinalProcessing = discountAvailableAtFinalProcessing;
    }
}
