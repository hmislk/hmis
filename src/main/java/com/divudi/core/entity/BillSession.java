/*
* Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.entity;

import com.divudi.core.data.dataStructure.ChannelFee;
import com.divudi.core.entity.channel.SessionInstance;
import java.io.Serializable;
import java.util.Date;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.ManyToOne;
import javax.persistence.OneToOne;
import javax.persistence.Temporal;
import javax.persistence.Transient;

/**
 *
 * @author www.divudi.com
 */
@Entity
public class BillSession implements Serializable, RetirableEntity  {

    static final long serialVersionUID = 1L;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne
    Packege packege;
    @ManyToOne
    Item item;
    String name;
    //Created Properties
    @ManyToOne
    WebUser creater;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date createdAt;
    //Completed Properties
    private Boolean markedToCancel;
    private Boolean markedToRefund;
    private Boolean nextInLine;
    private Boolean currentlyConsulted;
    private boolean completed;
    @ManyToOne
    private WebUser completedBy;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date completedAt;

    private Boolean firstVisit;

    @ManyToOne
    private WebUser markedToCancelBy;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date markedToCancelAt;
    @ManyToOne
    private WebUser markedToRefundBy;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date markedToRefundAt;

    //Retairing properties
    boolean retired;
    @ManyToOne
    WebUser retirer;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date retiredAt;
    String retireComments;

    @ManyToOne
    Institution institution;
    @ManyToOne
    Department department;
    @ManyToOne
    Staff staff;
    @ManyToOne
    @Deprecated //Use SessionInstance instead
    ServiceSession serviceSession;
    @ManyToOne
    private SessionInstance sessionInstance;
    @Deprecated
    @ManyToOne
    private ServiceSessionInstance serviceSessionInstance;
    @ManyToOne
    Category category;
    @Temporal(javax.persistence.TemporalType.DATE)
    Date sessionDate;
    @Temporal(javax.persistence.TemporalType.TIME)
    Date sessionTime;
    int serialNo;
    @Transient
    private String serialNoStr;
    //Present
    //  Boolean present = true;
    //Absent
    boolean absent = false;
    @ManyToOne
    WebUser absentMarkedUser;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date absentMarkedAt;
    @ManyToOne
    WebUser absentUnmarkedUser;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date absentUnmarkedAt;
    @ManyToOne
    PatientEncounter patientEncounter;
    @ManyToOne
    Bill bill;
    @OneToOne(fetch = FetchType.LAZY)
    BillItem billItem;
    @ManyToOne
    //Used to Save Billed Session and Cancell Bill Session Data
    BillSession referenceBillSession;
    @ManyToOne
    //Used in Credit Payment For BillSession
    BillSession paidBillSession;
    //Transient Only Reporting Purpose
    @Transient
    ChannelFee doctorFee;
    @Transient
    ChannelFee tax;
    @Transient
    ChannelFee hospitalFee;
    @Transient
    ChannelFee agentFee;
    @OneToOne(fetch = FetchType.LAZY)
    BillSession rescheduledFromBillSession;
    @OneToOne(fetch = FetchType.LAZY)
    BillSession rescheduledToBillSession;

    private boolean reservedBooking = false;
    private boolean recheduledSession = false;

    /**
     * Returns the bill session that now holds the booking. After a reschedule
     * the old bill session points to the new one; follow that link.
     */
    public static BillSession followReschedule(BillSession start) {
        BillSession current = start;
        int guard = 0;
        while (current != null && current.getRescheduledToBillSession() != null && guard < 10) {
            current = current.getRescheduledToBillSession();
            guard++;
        }
        return current;
    }

    /**
     * Returns the first bill session of a rescheduled chain: the one the booking
     * was first made on. Returns the same session when it was not rescheduled.
     */
    public static BillSession originOfReschedule(BillSession start) {
        BillSession current = start;
        int guard = 0;
        while (current != null && current.getRescheduledFromBillSession() != null && guard < 10) {
            current = current.getRescheduledFromBillSession();
            guard++;
        }
        return current;
    }

    /**
     * The bill session that holds an agent booking now. Starts from the paid bill when
     * there is one (staff reschedule the paid bill session, not the pending one), then
     * follows any reschedule.
     */
    public static BillSession currentOfBooking(Bill bookingBill) {
        if (bookingBill == null) {
            return null;
        }
        Bill start = bookingBill.getPaidBill() != null ? bookingBill.getPaidBill() : bookingBill;
        BillSession current = followReschedule(start.getSingleBillSession());
        return current != null ? current : bookingBill.getSingleBillSession();
    }

    /**
     * The completed online (agent) payment bill that a bill session came from, or
     * null when the booking is not an eChannelling booking. Works for a booking
     * that staff rescheduled to another session.
     */
    public static Bill onlineOriginBill(BillSession session) {
        BillSession origin = originOfReschedule(session);
        if (origin == null || origin.getBill() == null) {
            return null;
        }
        Bill b = origin.getBill();
        if (b.getBillTypeAtomic() != com.divudi.core.data.BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
            return null;
        }
        return b;
    }

    /**
     * The OnlineBooking behind a booking bill: from its reference bill, or, for a bill
     * that staff made by rescheduling an online booking, from the online origin bill.
     * Null for a booking that staff made.
     */
    public static OnlineBooking onlineBookingOfBill(Bill bill) {
        if (bill == null) {
            return null;
        }
        return onlineBookingOfSession(bill.getSingleBillSession(), bill);
    }

    /**
     * Same as onlineBookingOfBill, for a bill session whose bill is known. A booking that
     * was not rescheduled costs no extra reads: only a session that has a
     * rescheduledFromBillSession walks the chain.
     */
    public static OnlineBooking onlineBookingOfSession(BillSession session, Bill bill) {
        if (bill == null) {
            return null;
        }
        if (bill.getReferenceBill() != null && bill.getReferenceBill().getOnlineBooking() != null) {
            return bill.getReferenceBill().getOnlineBooking();
        }
        if (session == null || session.getRescheduledFromBillSession() == null) {
            return null;
        }
        Bill origin = onlineOriginBill(session);
        if (origin == null || origin == bill || origin.getReferenceBill() == null) {
            return null;
        }
        return origin.getReferenceBill().getOnlineBooking();
    }

    /**
     * The online booking to print on a booking or cancel receipt: the one behind the bill, or
     * behind the bill that a cancel bill cancels (also after a reschedule). Null for a
     * booking that staff made.
     */
    public static OnlineBooking onlineBookingForPrint(Bill bill) {
        if (bill == null) {
            return null;
        }
        OnlineBooking ob = onlineBookingOfBill(bill);
        if (ob != null) {
            return ob;
        }
        Bill billed = bill.getBilledBill();
        if (billed == null || billed == bill) {
            return null;
        }
        return onlineBookingOfBill(billed);
    }

    /**
     * The online booking behind this bill session (its own, or the one of the first bill of
     * a reschedule chain), or null for a booking that staff made. Static methods cannot be
     * called from EL, so pages read this as bs.onlineBookingOfBillSession.
     */
    public OnlineBooking getOnlineBookingOfBillSession() {
        Bill b = getBill();
        // A moved booking whose bill has a patient: staff replaced the patient (Change Patient), so the pages show that patient.
        if (b != null && getRescheduledFromBillSession() != null && b.getPatient() != null) {
            return null;
        }
        return onlineBookingOfSession(this, b);
    }

    public void copy(BillSession billSession) {
        packege = billSession.getPackege();
        item = billSession.getItem();
        name = billSession.getName();
        institution = billSession.getInstitution();
        department = billSession.getDepartment();
        staff = billSession.getStaff();
        serviceSession = billSession.getServiceSession();
        sessionInstance = billSession.getSessionInstance();
        category = billSession.getCategory();
        sessionDate = billSession.getSessionDate();
        sessionTime = billSession.getSessionTime();
        serialNo = billSession.getSerialNo();
        absent = billSession.isAbsent();
        patientEncounter = billSession.getPatientEncounter();
    }

    public int getSerialNo() {
        return serialNo;
    }

    public void setSerialNo(int serialNo) {
        this.serialNo = serialNo;
    }



    public Date getSessionDate() {
        return sessionDate;
    }

    public void setSessionDate(Date sessionDate) {
        this.sessionDate = sessionDate;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    @Deprecated
    public ServiceSession getServiceSession() {
        //Use SessionInstance instead
        return serviceSession;
    }

    @Deprecated
    public void setServiceSession(ServiceSession serviceSession) {
        //Use SessionInstance instead
        this.serviceSession = serviceSession;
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

        if (!(object instanceof BillSession)) {
            return false;
        }
        BillSession other = (BillSession) object;
        if ((this.id == null && other.id != null) || (this.id != null && !this.id.equals(other.id))) {
            return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.BillSession[ id=" + id + " ]";
    }

    public Packege getPackege() {
        return packege;
    }

    public void setPackege(Packege packege) {
        this.packege = packege;
    }

    public Item getItem() {
        return item;
    }

    public void setItem(Item item) {
        this.item = item;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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

    public Bill getBill() {
        return bill;
    }

    public void setBill(Bill bill) {
        this.bill = bill;
    }

    public BillItem getBillItem() {
        return billItem;
    }

    public void setBillItem(BillItem billItem) {
        this.billItem = billItem;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public Staff getStaff() {
        return staff;
    }

    public void setStaff(Staff staff) {
        this.staff = staff;
    }

    public Date getSessionTime() {
        return sessionTime;
    }

    public void setSessionTime(Date sessionTime) {
        this.sessionTime = sessionTime;
    }

    public ChannelFee getDoctorFee() {
        return doctorFee;
    }

    public void setDoctorFee(ChannelFee doctorFee) {
        this.doctorFee = doctorFee;
    }

    public ChannelFee getTax() {
        return tax;
    }

    public void setTax(ChannelFee tax) {
        this.tax = tax;
    }

    public ChannelFee getHospitalFee() {
        return hospitalFee;
    }

    public void setHospitalFee(ChannelFee hospitalFee) {
        this.hospitalFee = hospitalFee;
    }

    public ChannelFee getAgentFee() {
        return agentFee;
    }

    public void setAgentFee(ChannelFee agentFee) {
        this.agentFee = agentFee;
    }

    public boolean isAbsent() {
        return absent;
    }

    public void setAbsent(boolean absent) {
        this.absent = absent;
    }

    public WebUser getAbsentMarkedUser() {
        return absentMarkedUser;
    }

    public void setAbsentMarkedUser(WebUser absentMarkedUser) {
        this.absentMarkedUser = absentMarkedUser;
    }

    public Date getAbsentMarkedAt() {
        return absentMarkedAt;
    }

    public void setAbsentMarkedAt(Date absentMarkedAt) {
        this.absentMarkedAt = absentMarkedAt;
    }

    public WebUser getAbsentUnmarkedUser() {
        return absentUnmarkedUser;
    }

    public void setAbsentUnmarkedUser(WebUser absentUnmarkedUser) {
        this.absentUnmarkedUser = absentUnmarkedUser;
    }

    public Date getAbsentUnmarkedAt() {
        return absentUnmarkedAt;
    }

    public void setAbsentUnmarkedAt(Date absentUnmarkedAt) {
        this.absentUnmarkedAt = absentUnmarkedAt;
    }

    public PatientEncounter getPatientEncounter() {
        return patientEncounter;
    }

    public void setPatientEncounter(PatientEncounter patientEncounter) {
        this.patientEncounter = patientEncounter;
    }

    public BillSession getReferenceBillSession() {
        return referenceBillSession;
    }

    public void setReferenceBillSession(BillSession referenceBillSession) {
        this.referenceBillSession = referenceBillSession;
    }

    public BillSession getPaidBillSession() {
        return paidBillSession;
    }

    public void setPaidBillSession(BillSession paidBillSession) {
        this.paidBillSession = paidBillSession;
    }

    @Deprecated
    public ServiceSessionInstance getServiceSessionInstance() {
        // Use sessionInstance inatead
        return serviceSessionInstance;
    }

    @Deprecated
    public void setServiceSessionInstance(ServiceSessionInstance serviceSessionInstance) {
        // Use sessionInstance inatead
        this.serviceSessionInstance = serviceSessionInstance;
    }

    public SessionInstance getSessionInstance() {
        return sessionInstance;
    }

    public void setSessionInstance(SessionInstance sessionInstance) {
        this.sessionInstance = sessionInstance;
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public WebUser getCompletedBy() {
        return completedBy;
    }

    public void setCompletedBy(WebUser completedBy) {
        this.completedBy = completedBy;
    }

    public Date getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Date completedAt) {
        this.completedAt = completedAt;
    }

    public Boolean getMarkedToCancel() {
        return markedToCancel;
    }

    public void setMarkedToCancel(Boolean markedToCancel) {
        this.markedToCancel = markedToCancel;
    }

    public Boolean getMarkedToRefund() {
        return markedToRefund;
    }

    public void setMarkedToRefund(Boolean markedToRefund) {
        this.markedToRefund = markedToRefund;
    }

    public Boolean getNextInLine() {
        return nextInLine;
    }

    public void setNextInLine(Boolean nextInLine) {
        this.nextInLine = nextInLine;
    }

    public Boolean getCurrentlyConsulted() {
        return currentlyConsulted;
    }

    public void setCurrentlyConsulted(Boolean currentlyConsulted) {
        this.currentlyConsulted = currentlyConsulted;
    }

    public WebUser getMarkedToCancelBy() {
        return markedToCancelBy;
    }

    public void setMarkedToCancelBy(WebUser markedToCancelBy) {
        this.markedToCancelBy = markedToCancelBy;
    }

    public Date getMarkedToCancelAt() {
        return markedToCancelAt;
    }

    public void setMarkedToCancelAt(Date markedToCancelAt) {
        this.markedToCancelAt = markedToCancelAt;
    }

    public WebUser getMarkedToRefundBy() {
        return markedToRefundBy;
    }

    public void setMarkedToRefundBy(WebUser markedToRefundBy) {
        this.markedToRefundBy = markedToRefundBy;
    }

    public Date getMarkedToRefundAt() {
        return markedToRefundAt;
    }

    public void setMarkedToRefundAt(Date markedToRefundAt) {
        this.markedToRefundAt = markedToRefundAt;
    }

    public boolean isReservedBooking() {
        return reservedBooking;
    }

    public void setReservedBooking(boolean reservedBooking) {
        this.reservedBooking = reservedBooking;
    }

    public boolean isRecheduledSession() {
        return recheduledSession;
    }

    public void setRecheduledSession(boolean recheduledSession) {
        this.recheduledSession = recheduledSession;
    }

    public BillSession getRescheduledFromBillSession() {
        return rescheduledFromBillSession;
    }

    public BillSession setRescheduledFromBillSession(BillSession rescheduledFromBillSession) {
        this.rescheduledFromBillSession = rescheduledFromBillSession;
        return this;
    }

    public BillSession getRescheduledToBillSession() {
        return rescheduledToBillSession;
    }

    public BillSession setRescheduledToBillSession(BillSession rescheduledToBillSession) {
        this.rescheduledToBillSession = rescheduledToBillSession;
        return this;
    }

    public String getSerialNoStr() {
        serialNoStr = serialNo + "";
        return serialNoStr;
    }

    public Boolean getFirstVisit() {
        return firstVisit;
    }

    public void setFirstVisit(Boolean firstVisit) {
        this.firstVisit = firstVisit;
    }


}
