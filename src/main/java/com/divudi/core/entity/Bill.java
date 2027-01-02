/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.entity;

import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.DepartmentType;
import static com.divudi.core.data.BillTypeAtomic.PHARMACY_GRN_RETURN;
import com.divudi.core.data.IdentifiableWithNameOrCode;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.inward.SurgeryBillType;
import com.divudi.core.data.lab.CollectingCentreBillingType;
import com.divudi.core.data.lab.PatientInvestigationStatus;
import com.divudi.core.data.lab.Priority;
import com.divudi.core.entity.cashTransaction.CashTransaction;
import com.divudi.core.entity.hr.BankAccount;
import com.divudi.core.entity.membership.MembershipScheme;
import com.divudi.core.entity.pharmacy.StockVarientBillItem;
import java.io.Serializable;
import java.lang.reflect.Field;
import java.text.DateFormat;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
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
import javax.persistence.OneToOne;
import javax.persistence.OrderBy;
import javax.persistence.Temporal;
import javax.persistence.Transient;

import static com.divudi.core.util.CommonFunctions.formatDate;
import javax.persistence.JoinColumn;

/**
 * @author buddhika
 */
@Entity
@Inheritance
public class Bill implements Serializable, RetirableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    static final long serialVersionUID = 1L;

    @ManyToOne
    private Item item;
    @ManyToOne
    private MembershipScheme membershipScheme;
    @Deprecated
    @OneToOne
    private CashTransaction cashTransaction;
    @OneToMany(mappedBy = "bill", fetch = FetchType.LAZY)
    private List<StockVarientBillItem> stockVarientBillItems = new ArrayList<>();
    @OneToMany(mappedBy = "backwardReferenceBill", fetch = FetchType.LAZY)
    private List<Bill> forwardReferenceBills = new ArrayList<>();
    @OneToMany(mappedBy = "forwardReferenceBill", fetch = FetchType.LAZY)
    private List<Bill> backwardReferenceBills = new ArrayList<>();
    @OneToMany(mappedBy = "billedBill", fetch = FetchType.LAZY)
    private List<Bill> returnPreBills = new ArrayList<>();
    @OneToMany(mappedBy = "billedBill", fetch = FetchType.LAZY)
    private List<Bill> returnBhtIssueBills = new ArrayList<>();
    @OneToMany(mappedBy = "referenceBill", fetch = FetchType.LAZY)
    private List<Bill> returnCashBills = new ArrayList<>();
    @OneToMany(mappedBy = "referenceBill", fetch = FetchType.LAZY)
    private List<Bill> cashBillsPre = new ArrayList<>();
    @OneToMany(mappedBy = "referenceBill", fetch = FetchType.LAZY)
    private List<Bill> cashBillsOpdPre = new ArrayList<>();
    @OneToMany(mappedBy = "billedBill", fetch = FetchType.LAZY)
    private List<Bill> refundBills = new ArrayList<>();

    @OneToOne
    private OnlineBooking onlineBooking;

    @Enumerated(EnumType.STRING)
    protected BillClassType billClassType;

    @ManyToOne(fetch = FetchType.LAZY)
    private Category category;
    @Transient
    boolean transError;

    private String ipOpOrCc;

    @OneToMany(mappedBy = "bill", cascade = CascadeType.ALL, fetch = FetchType.LAZY, orphanRemoval = true)
    private List<Payment> payments = new ArrayList<>();
    @OneToMany(mappedBy = "bill", cascade = CascadeType.ALL, fetch = FetchType.LAZY, orphanRemoval = true)
    private List<BillFee> billFees = new ArrayList<>();
    @OneToMany(mappedBy = "bill", cascade = CascadeType.ALL, fetch = FetchType.LAZY, orphanRemoval = true)
    @OrderBy("inwardChargeType, searialNo")
    private List<BillItem> billItems;

    @OneToMany(mappedBy = "expenseBill", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @OrderBy("searialNo")
    private List<BillItem> billExpenses;

    @OneToMany(mappedBy = "bill", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<BillComponent> billComponents = new ArrayList<>();
    ////////////////////////////////////////////////
    @Lob
    private String comments;
    @Lob
    private String paymentMemo;
    /**
     * Serialised breakdown of a Multiple Payment Methods settlement, held as a JSON
     * array of {@code {label, value, reference}} entries.
     *
     * Written where the components are entered but no {@link Payment} rows are created
     * yet - notably the pharmacy Sale for Cashier pre-bill, where the cashier collects
     * the money and writes the real Payment rows later against the settled bill. Without
     * this the split exists only in session state, so a reprint of the pre-bill loses the
     * breakdown that the slip handed to the customer showed (#22487).
     *
     * Print-only. It is never summed and must not be treated as evidence that money was
     * received - persisted Payment rows remain the single source of truth for that.
     *
     * On a "Record Shift End Cash" bill it holds the figures of the shift handover
     * receipt instead, see {@code ShiftHandoverReceipt} (#26827).
     */
    @Lob
    private String paymentBreakdown;
    @Lob
    private String indication;
    // Bank Detail
    private String creditCardRefNo;
    private String chequeRefNo;
    private boolean creditBill;
    private boolean consignment;
    private int creditDuration;
    @ManyToOne(fetch = FetchType.LAZY)
    private Institution bank;
    @Temporal(javax.persistence.TemporalType.DATE)
    private Date chequeDate;
    //Approve
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser approveUser;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date approveAt;
    //Pharmacy
    @Temporal(javax.persistence.TemporalType.DATE)
    private Date invoiceDate;
    //Theater
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date acceptedAt;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date releasedAt;
    //Enum
    @Enumerated(EnumType.STRING)
    private BillType billType;
    @Enumerated(EnumType.STRING)
    private BillTypeAtomic billTypeAtomic;
    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;
    @Enumerated(EnumType.STRING)
    private DepartmentType departmentType;
    @ManyToOne(fetch = FetchType.LAZY)
    private BillItem singleBillItem;
    @ManyToOne(fetch = FetchType.LAZY)
    private BillSession singleBillSession;
    String qutationNumber;
    @ManyToOne(fetch = FetchType.LAZY)
    private Institution referredByInstitution;
    @Column
    private String referenceNumber; //referenceNumber

    //Values
    /**
     * IMPORTANT: Despite the name, this field stores the SERVICE CHARGE value
     * for pharmacy bills. This is the PRIMARY field used for service charges.
     *
     * Data analysis (Dec 2024) shows:
     * - 23,065 bills have margin != 0 with serviceCharge = 0
     * - 7,476 bills have both fields with equal values
     * - 0 bills have serviceCharge used independently
     *
     * Current usage:
     * - Pharmacy reports use this field to display "Service Charge" column
     * - PharmacyBundle.populateRowFromBill() maps this to serviceCharge in PharmacyRow
     * - actualTotal is calculated as: total - margin
     *
     * @see #serviceCharge
     * @see com.divudi.core.data.PharmacyBundle#populateRowFromBill
     */
    private double margin;

    private double total;
    private double netTotal;
    private double discount;
    private double vat;
    private double vatPlusNetTotal;

    @Transient
    private double absoluteNetTotal;

    private double discountPercent;

    private double billTotal;
    private double paidAmount;
    private double settledAmountByPatient;
    private double settledAmountBySponsor;
    private double refundAmount;
    /** Sum of the approved write-offs of this credit bill (#25847). Null until the first one. Recomputed, never incremented. */
    private Double writtenOffAmount;
    private double balance;
    /**
     * WARNING: This field is DEPRECATED for pharmacy billing - use 'margin' instead.
     *
     * Data analysis (Dec 2024) confirms:
     * - This field is NEVER used independently (always 0 or equals margin)
     * - When populated, it mirrors the 'margin' field value exactly
     * - All pharmacy reports should use 'margin' for service charge values
     *
     * This naming confusion caused a bug in PharmacyBundle where actualTotal
     * was incorrectly calculated using this field instead of margin.
     *
     * @see #margin
     * @deprecated Use {@link #margin} for service charge values
     */
    private double serviceCharge;
    private Double tax = 0.0;
    private Double cashPaid = 0.0;
    private Double cashBalance = 0.0;
    private double saleValue = 0.0f;
    private double freeValue = 0.0f;
    private double performInstitutionFee;
    private double staffFee;
    private double billerFee;
    // This is a known typo, can not correct it because of backword compatibility. Its grandTotal
    private double grantTotal;
    private double expenseTotal;
    private double expensesTotalConsideredForCosting;
    private double expensesTotalNotConsideredForCosting;
    //with minus tax and discount
    private double grnNetTotal;

    private double hospitalFee;
    private double collctingCentreFee;
    private double professionalFee;

    //Institution
    @ManyToOne(fetch = FetchType.LAZY)
    private Institution paymentSchemeInstitution;
    @ManyToOne(fetch = FetchType.LAZY)
    private Institution collectingCentre;
    @ManyToOne(fetch = FetchType.LAZY)
    private Institution institution;
    @ManyToOne(fetch = FetchType.LAZY)
    private Institution site;
    @ManyToOne(fetch = FetchType.LAZY)
    private Institution fromInstitution;
    @ManyToOne(fetch = FetchType.LAZY)
    private Institution toInstitution;
    @ManyToOne(fetch = FetchType.LAZY)
    private Institution creditCompany;
    @ManyToOne(fetch = FetchType.LAZY)
    private Institution referenceInstitution;
    //Departments
    @ManyToOne(fetch = FetchType.LAZY)
    private Department referringDepartment;
    @ManyToOne(fetch = FetchType.LAZY)
    private Department department;
    @ManyToOne(fetch = FetchType.LAZY)
    private Department fromDepartment;
    @ManyToOne(fetch = FetchType.LAZY)
    private Department toDepartment;
    //Bill
    @ManyToOne(fetch = FetchType.LAZY)
    private Bill billedBill;
    @ManyToOne(fetch = FetchType.LAZY)
    private Bill cancelledBill;
    @ManyToOne(fetch = FetchType.LAZY)
    private Bill refundedBill;
    @ManyToOne(fetch = FetchType.LAZY)
    private Bill reactivatedBill;

    @ManyToOne(fetch = FetchType.LAZY)
    private Bill referenceBill;
    //Id's
    private String deptId;
    private String insId;
    private Long voucherNo;
    private String catId;
    private String sessionId;
    @Deprecated
    private String bookingId;
    private String invoiceNumber;
    @Transient
    private int intInvoiceNumber;
    //Staff
    @ManyToOne(fetch = FetchType.LAZY)
    private Staff staff;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser webUser;
    @ManyToOne(fetch = FetchType.LAZY)
    private Staff fromStaff;
    @ManyToOne(fetch = FetchType.LAZY)
    private Staff toStaff;
    //Booleans
    private boolean paid;
    private boolean cancelled;
    private boolean refunded;
    private boolean reactivated;
    //Created Properties
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser creater;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date createdAt;
    //Edited Properties
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser editor;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date editedAt;
    //Checking Property == Finalized
    private boolean checked = false;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser checkedBy;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    // Legacy field name: intentionally named "checkeAt" (not "checkedAt") for backward compatibility
    // This field is widely used across billing system - DO NOT rename to maintain database compatibility
    private Date checkeAt;
    //Retairing properties
    private boolean retired;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser retirer;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date retiredAt;
    private String retireComments;
    ////////////////
    @ManyToOne(fetch = FetchType.LAZY)
    private PaymentScheme paymentScheme;
    @Temporal(javax.persistence.TemporalType.DATE)
    private Date billDate;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date billTime;
    @Transient
    private String billClass;
    @ManyToOne(fetch = FetchType.LAZY)
    private Item billPackege;//BILLPACKEGE\\_ID
    @ManyToOne(fetch = FetchType.LAZY)
    private Person person;
    @ManyToOne(fetch = FetchType.LAZY)
    private Patient patient;
    @ManyToOne(fetch = FetchType.LAZY)
    private Doctor referredBy;
    @ManyToOne(fetch = FetchType.LAZY)
    private PatientEncounter patientEncounter;
    @ManyToOne(fetch = FetchType.LAZY)
    private PatientEncounter procedure;
    @Transient
    private List<Bill> listOfBill;

    @Transient
    private List<BillItem> transActiveBillItem;

    @ManyToOne(fetch = FetchType.LAZY)
    private Bill forwardReferenceBill;

    @ManyToOne(fetch = FetchType.LAZY)
    private Bill backwardReferenceBill;

    private Integer finalBillVersionSerial; // 1, 2, 3... for this admission's final-bill lineage; null for non-final-bill types
    private boolean confirmedFinalBill;     // denormalized flag, true iff pe.finalBill == this bill
    @ManyToOne(fetch = FetchType.LAZY)
    private Bill previousVersion;           // the bill this version was created from; null for the first version; display-only, not used in any query

    @Transient
    private double tmpReturnTotal;
    @Transient
    private boolean transBoolean;
    @Enumerated(EnumType.STRING)
    private SurgeryBillType surgeryBillType;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser toWebUser;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser fromWebUser;
    double claimableTotal;

    private BankAccount bankAccount;

    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date appointmentAt;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date paidAt;
    @ManyToOne(fetch = FetchType.LAZY)
    private Bill paidBill;
    double qty;

    //Sms Info
    private Boolean smsed = false;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser smsedUser;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date smsedAt;
    @OneToMany(mappedBy = "bill")
    private List<Sms> sentSmses;

    private boolean completed;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser completedBy;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date completedAt;

    private boolean fullyIssued;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser fullyIssuedBy;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date fullyIssuedAt;

    private boolean fullReturned;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser fullReturnedBy;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date fullReturnedAt;

    //Print Information
    private boolean printed;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser printedUser;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date printedAt;

    private boolean paymentGenerated;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser paymentGeneratedBy;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date paymentGeneratedAt;
    @Lob
    private String paymentGenerationComments;

    private boolean paymentApproved;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser paymentApprovedBy;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date paymentApprovedAt;
    @Lob
    private String paymentApprovalComments;

    private boolean paymentCompleted;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser paymentCompletedBy;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date paymentCompletedAt;
    @Lob
    private String paymentCompletionComments;

    //Print Information
    private boolean duplicatedPrinted;
    @ManyToOne(fetch = FetchType.LAZY)
    private WebUser duplicatePrintedUser;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date duplicatePrintedAt;

    @Transient
    private double transTotalSaleValue;
    @Transient
    private double transTotalCCFee;
    @Transient
    private double transTotalWithOutCCFee;
    @Transient
    private double transCurrentCCBalance;
    @Transient
    private AgentHistory agentHistory;
    @Transient
    private double vatCalulatedAmount;
    @Transient
    private double vatPlusStaffFee;
    @Transient
    private double vatPlusHosFee;
    @Transient
    private boolean approvedAnyTest = false;
    @Transient
    private IdentifiableWithNameOrCode referredInstituteOrDoctor;
    @Transient
    private String billPrint;
    @Transient
    private String billTemplate;
    @Transient
    private String ageAtBilledDate;
    @Transient
    private Bill tmpRefBill;
    @Transient
    private String tmpComments;
    @Transient
    private Date transLastSettlementDate;

    private String agentRefNo;
    private boolean billClosed;

    private String localNumber;

    private boolean billPaymentCompletelySettled;

    private double tenderedAmount;

    private double totalHospitalFee;
    private double totalCenterFee;
    private double totalStaffFee;

    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date fromDate;

    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date toDate;

    @Enumerated(EnumType.ORDINAL)
    private PatientInvestigationStatus status;

    // One-to-one relationship with PharmacyBill
    // Optional one-to-one relationship with PharmacyBill
    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private PharmacyBill pharmacyBill;

    private String externalDoctor;

    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private StockBill stockBill;

    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    @JoinColumn(name = "BILLFINANCEDETAILS_ID", unique = true)
    private BillFinanceDetails billFinanceDetails;

    @Transient
    private Institution transientSupplier;
    
    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private Request currentRequest;
    
    @ManyToOne(fetch = FetchType.LAZY)
    private Patient chiefHouseHolder;
    @ManyToOne(fetch = FetchType.LAZY)
    private Family memberFamily;
    @Enumerated(EnumType.STRING)
    private Priority priority;

    // Collecting Centre repayment voucher values (recorded at settlement time so
    // the CC payment voucher can be reprinted with the same figures later).
    private double ccBalanceBeforeTransaction;
    private double ccBalanceAfterTransaction;
    private double ccTotalReceived;
    private double ccTransactionAmount;
    private double ccTotalCenterValue;
    private double ccExcessAmount;

    @Enumerated(EnumType.STRING)
    private CollectingCentreBillingType ccBillingType;
    
    private boolean needSpecialAttention;

    public Bill() {
        if (status == null) {
            status = PatientInvestigationStatus.ORDERED;
        }
        completed = false;
        retired = false;
        reactivated = false;
        refunded = false;
        cancelled = false;
        consignment = false;
        billDate = new Date();
        billTime = new Date();
        createdAt = new Date();
        priority = Priority.NORMAL;
    }

    /**
     * The online booking to print on a receipt, also for a cancel bill and a rescheduled
     * booking (#27090). Null for a booking that staff made. Not stored.
     */
    public OnlineBooking getOnlineBookingForPrint() {
        return BillSession.onlineBookingForPrint(this);
    }

    public OnlineBooking getOnlineBooking() {
        return onlineBooking;
    }

    public void setOnlineBooking(OnlineBooking onlineBooking) {
        this.onlineBooking = onlineBooking;
    }

    private void generateBillPrintFromBillTemplate() {
        billPrint = "";
        if (billTemplate == null) {
            return;
        }
        if (billTemplate.trim().equals("")) {
            return;
        }
        billPrint = billTemplate;

        if (this.getPatient() != null) {
            Patient tmpPt = this.getPatient();
            if (tmpPt.getPerson() != null) {
                Person tmpPerson = tmpPt.getPerson();
                billPrint = billPrint.replaceAll("\\{patient\\_name\\}", tmpPerson.getNameWithTitle() != null ? tmpPerson.getNameWithTitle() : "");
                billPrint = billPrint.replaceAll("\\{patient\\_age\\}", tmpPerson.getAgeAsString() != null ? tmpPerson.getAgeAsString() : "");
                billPrint = billPrint.replaceAll("\\{patient\\_sex\\}", tmpPerson.getSex() != null ? tmpPerson.getSex().name() : "");
                billPrint = billPrint.replaceAll("\\{patient\\_address\\}", tmpPerson.getAddress() != null ? tmpPerson.getAddress() : "");
                billPrint = billPrint.replaceAll("\\{patient\\_phone\\}", tmpPerson.getPhone() != null ? tmpPerson.getPhone() : "");

                billPrint = billPrint.replaceAll("\\{name\\}", tmpPerson.getNameWithTitle() != null ? tmpPerson.getNameWithTitle() : "");
                billPrint = billPrint.replaceAll("\\{age\\}", tmpPerson.getAgeAsString() != null ? tmpPerson.getAgeAsString() : "");
                billPrint = billPrint.replaceAll("\\{gender\\}", tmpPerson.getSex() != null ? tmpPerson.getSex().name() : "");
                billPrint = billPrint.replaceAll("\\{phone\\_number\\}", tmpPerson.getPhone() != null ? tmpPerson.getPhone() : "");
                billPrint = billPrint.replaceAll("\\{address\\}", tmpPerson.getAddress() != null ? tmpPerson.getAddress() : "");
            }
            billPrint = billPrint.replaceAll("\\{patient\\_phn\\_number\\}", tmpPt.getPhn() != null ? tmpPt.getPhn() : "");
            billPrint = billPrint.replaceAll("\\{patient\\_id\\}", String.valueOf(tmpPt.getId()));
            billPrint = billPrint.replaceAll("\\{patient\\_code\\}", tmpPt.getCode() != null ? tmpPt.getCode() : "");
            billPrint = billPrint.replaceAll("\\{patient\\_mrn\\}", tmpPt.getPhn() != null ? tmpPt.getPhn() : "");
        }

        if (this.getPatientEncounter() != null) {
            PatientEncounter encounter = this.getPatientEncounter();
            billPrint = billPrint.replaceAll("\\{admission\\_number\\}", encounter.getBhtNo() != null ? encounter.getBhtNo() : "");
            billPrint = billPrint.replaceAll("\\{admission\\_date\\}", encounter.getDateOfAdmission() != null ? encounter.getDateOfAdmission().toString() : "");
        }

        if (this.getPaymentMethod() != null) {
            billPrint = billPrint.replaceAll("\\{payment\\_method\\}", this.getPaymentMethod().getLabel() != null ? this.getPaymentMethod().getLabel() : "");
        }

        billPrint = billPrint.replaceAll("\\{id\\}", this.getIdStr());

        String tmpBarcode = "<img id=\"barcode" + this.getId() + "\"/>";
        billPrint = billPrint.replaceAll("\\{barcode\\}", tmpBarcode);

        billPrint = billPrint.replaceAll("\\{ins\\_id\\}", this.getInsId());
        billPrint = billPrint.replaceAll("\\{dept\\_id\\}", this.getDeptId());

        String doubleFormat = "#,##0.00";

        String shortDateFormat = "d M yy";
        String shortTimeFormat = "d M yy hh:mm a";
        String longDateFormat = "dd MMMM yyyy";
        String longTimeFormat = "hh:mm:ss a";
        String shortDateTimeFormat = "d M yy hh:mm a";

        DecimalFormat df = new DecimalFormat(doubleFormat);

        if (this.getBillItems() != null) {
            String itemCount = Integer.toString(this.getBillItems().size());

            billPrint = billPrint.replaceAll("\\{gross\\_total\\}", df.format(this.getTotal()));
            billPrint = billPrint.replaceAll("\\{discount\\}", df.format(this.getDiscount()));
            billPrint = billPrint.replaceAll("\\{net\\_total\\}", df.format(this.getNetTotal()));

            billPrint = billPrint.replaceAll("\\{discount\\_percent\\}", df.format(this.getDiscountPercent()));
            billPrint = billPrint.replaceAll("\\{cash\\_tendered\\}", df.format(this.getCashPaid()));
            billPrint = billPrint.replaceAll("\\{cash\\_balance\\}", df.format(this.getCashBalance()));
            billPrint = billPrint.replaceAll("\\{outstanding\\_balance\\}", df.format(this.getBalance()));
            billPrint = billPrint.replaceAll("\\{number\\_of\\_item\\_types\\}", itemCount);
            billPrint = billPrint.replaceAll("\\{count\\_of\\_items\\}", itemCount);

        }

        billPrint = billPrint.replaceAll("\\{institution\\_id\\}", Objects.toString(this.getInsId(), ""));
        billPrint = billPrint.replaceAll("\\{department\\_id\\}", Objects.toString(this.getDeptId(), ""));
        billPrint = billPrint.replaceAll("\\{id\\}", Objects.toString(this.getIdStr(), ""));
        billPrint = billPrint.replaceAll("\\{id\\_barcode\\}", Objects.toString(this.getIdStr(), ""));
        billPrint = billPrint.replaceAll("\\{Bill Payment Completed Details\\}", Objects.toString(this.getIdStr(), ""));

        if (this.getPaidAt() != null) {
            Date tmpPaidAt = this.getPaidAt();

            DateFormat shortDateFormatter = new SimpleDateFormat(shortDateFormat);
            DateFormat shortTimeFormatter = new SimpleDateFormat(shortTimeFormat);
            DateFormat longDateFormatter = new SimpleDateFormat(longDateFormat);
            DateFormat longTimeFormatter = new SimpleDateFormat(longTimeFormat);
            DateFormat shortDateTimeFormatter = new SimpleDateFormat(shortDateTimeFormat);

            billPrint = billPrint.replaceAll("\\{paid\\_date\\}", longDateFormatter.format(tmpPaidAt));
            billPrint = billPrint.replaceAll("\\{paid\\_time\\}", longDateFormatter.format(tmpPaidAt));
            billPrint = billPrint.replaceAll("\\{paid\\_date\\_time\\}", longDateFormatter.format(tmpPaidAt));

            billPrint = billPrint.replaceAll("\\{paid\\_date\\_short\\}", shortDateFormatter.format(tmpPaidAt));
            billPrint = billPrint.replaceAll("\\{paid\\_time\\_short\\}", shortTimeFormatter.format(tmpPaidAt));
            billPrint = billPrint.replaceAll("\\{paid\\_date\\_time\\_short\\}", shortDateTimeFormatter.format(tmpPaidAt));

            billPrint = billPrint.replaceAll("\\{paid\\_date\\_long\\}", longDateFormatter.format(tmpPaidAt));
            billPrint = billPrint.replaceAll("\\{paid\\_time\\_long\\}", longTimeFormatter.format(tmpPaidAt));
            billPrint = billPrint.replaceAll("\\{paid\\_date\\_time\\_long\\}", longDateFormatter.format(tmpPaidAt) + " " + longTimeFormatter.format(tmpPaidAt));
        }

        if (this.getCreatedAt() != null) {
            Date createdDateTimeTmp = this.getCreatedAt();

            DateFormat shortDateFormatter = new SimpleDateFormat(shortDateFormat);
            DateFormat shortTimeFormatter = new SimpleDateFormat(shortTimeFormat);
            DateFormat longDateFormatter = new SimpleDateFormat(longDateFormat);
            DateFormat longTimeFormatter = new SimpleDateFormat(longTimeFormat);
            DateFormat shortDateTimeFormatter = new SimpleDateFormat(shortDateTimeFormat);

            billPrint = billPrint.replaceAll("\\{bill\\_date\\}", longDateFormatter.format(createdDateTimeTmp));
            billPrint = billPrint.replaceAll("\\{bill\\_time\\}", longDateFormatter.format(createdDateTimeTmp));
            billPrint = billPrint.replaceAll("\\{bill\\_date\\_time\\}", longDateFormatter.format(createdDateTimeTmp));

            billPrint = billPrint.replaceAll("\\{bill\\_date\\_short\\}", shortDateFormatter.format(createdDateTimeTmp));
            billPrint = billPrint.replaceAll("\\{bill\\_time\\_short\\}", shortTimeFormatter.format(createdDateTimeTmp));
            billPrint = billPrint.replaceAll("\\{bill\\_date\\_time\\_short\\}", shortDateTimeFormatter.format(createdDateTimeTmp));

            billPrint = billPrint.replaceAll("\\{bill\\_date\\_long\\}", longDateFormatter.format(createdDateTimeTmp));
            billPrint = billPrint.replaceAll("\\{bill\\_time\\_long\\}", longTimeFormatter.format(createdDateTimeTmp));
            billPrint = billPrint.replaceAll("\\{bill\\_date\\_time\\_long\\}", longDateFormatter.format(createdDateTimeTmp) + " " + longTimeFormatter.format(createdDateTimeTmp));
        }

        if (this.getInstitution() != null) {
            billPrint = billPrint.replaceAll("\\{institution\\_name\\}", safeReplace(this.getInstitution().getName()));
            billPrint = billPrint.replaceAll("\\{institution\\_address\\}", safeReplace(this.getInstitution().getAddress()));
            billPrint = billPrint.replaceAll("\\{institution\\_phone\\}", safeReplace(this.getInstitution().getPhone()));
            billPrint = billPrint.replaceAll("\\{institution\\_email\\}", safeReplace(this.getInstitution().getEmail()));
            billPrint = billPrint.replaceAll("\\{institution\\_website\\}", safeReplace(this.getInstitution().getWeb()));
        }

        if (this.getDepartment() != null) {
            billPrint = billPrint.replaceAll("\\{department\\_name\\}", safeReplace(this.getDepartment().getName()));
            billPrint = billPrint.replaceAll("\\{department\\_address\\}", safeReplace(this.getDepartment().getAddress()));
            billPrint = billPrint.replaceAll("\\{department\\_phone\\}", safeReplace(this.getDepartment().getTelephone1()));
            billPrint = billPrint.replaceAll("\\{department\\_email\\}", safeReplace(this.getDepartment().getEmail()));
        }

        if (this.getFromInstitution() != null) {
            billPrint = billPrint.replaceAll("\\{from\\_institution\\_name\\}", safeReplace(this.getFromInstitution().getName()));
            billPrint = billPrint.replaceAll("\\{from\\_institution\\_address\\}", safeReplace(this.getFromInstitution().getAddress()));
            billPrint = billPrint.replaceAll("\\{from\\_institution\\_phone\\}", safeReplace(this.getFromInstitution().getPhone()));
            billPrint = billPrint.replaceAll("\\{from\\_institution\\_email\\}", safeReplace(this.getFromInstitution().getEmail()));
            billPrint = billPrint.replaceAll("\\{from\\_institution\\}", safeReplace(this.getFromInstitution().getName()));
        }

        if (this.getFromDepartment() != null) {
            billPrint = billPrint.replaceAll("\\{from\\_department\\_name\\}", safeReplace(this.getFromDepartment().getName()));
            billPrint = billPrint.replaceAll("\\{from\\_department\\_address\\}", safeReplace(this.getFromDepartment().getAddress()));
            billPrint = billPrint.replaceAll("\\{from\\_department\\_phone\\}", safeReplace(this.getFromDepartment().getTelephone1()));
            billPrint = billPrint.replaceAll("\\{from\\_department\\_email\\}", safeReplace(this.getFromDepartment().getEmail()));
            billPrint = billPrint.replaceAll("\\{from\\_department\\}", safeReplace(this.getDepartment().getName()));
        }

        if (this.getToInstitution() != null) {
            billPrint = billPrint.replaceAll("\\{to\\_institution\\_name\\}", safeReplace(this.getToInstitution().getName()));
            billPrint = billPrint.replaceAll("\\{to\\_institution\\_address\\}", safeReplace(this.getToInstitution().getAddress()));
            billPrint = billPrint.replaceAll("\\{to\\_institution\\_phone\\}", safeReplace(this.getToInstitution().getPhone()));
            billPrint = billPrint.replaceAll("\\{to\\_institution\\_email\\}", safeReplace(this.getToInstitution().getEmail()));
            billPrint = billPrint.replaceAll("\\{to\\_institution\\}", safeReplace(this.getToInstitution().getName()));
        }

        if (this.getToDepartment() != null) {
            billPrint = billPrint.replaceAll("\\{to\\_department\\_name\\}", safeReplace(this.getToDepartment().getName()));
            billPrint = billPrint.replaceAll("\\{to\\_department\\_address\\}", safeReplace(this.getToDepartment().getAddress()));
            billPrint = billPrint.replaceAll("\\{to\\_department\\_phone\\}", safeReplace(this.getToDepartment().getTelephone1()));
            billPrint = billPrint.replaceAll("\\{to\\_department\\_email\\}", safeReplace(this.getToDepartment().getEmail()));
            billPrint = billPrint.replaceAll("\\{to\\_department\\}", safeReplace(this.getToDepartment().getName()));
        }

        if (this.getCreater() != null) {
            billPrint = billPrint.replaceAll("\\{bill\\_raised\\_user\\_username\\}", safeReplace(this.getCreater().getName()));

            if (this.getCreater().getWebUserPerson() != null) {
                billPrint = billPrint.replaceAll("\\{bill\\_raised\\_user\\_name\\}", safeReplace(this.getCreater().getWebUserPerson().getName()));
                billPrint = billPrint.replaceAll("\\{Bill Raised Details\\}", safeReplace(this.getCreater().getWebUserPerson().getName()));
            }

            billPrint = billPrint.replaceAll("\\{cashier\\_user\\_name\\}", safeReplace(this.getCreater().getName()));

            if (this.getCreater().getWebUserPerson() != null) {
                billPrint = billPrint.replaceAll("\\{cashier\\_name\\}", safeReplace(this.getCreater().getWebUserPerson().getName()));
            }

            billPrint = billPrint.replaceAll("\\{cashier\\_code\\}", safeReplace(this.getCreater().getCode()));
        }

        billPrint = billPrint.replaceAll("\\{item\\_qty\\_rate\\_value\\_table\\}", convertBillItemsToItemQtyRateValueTable(billItems));
        billPrint = billPrint.replaceAll("\\{item\\_value\\_table\\}", convertBillItemsToItemValueTable(billItems));
        billPrint = billPrint.replaceAll("\\{item\\_rate\\_qty\\_newline\\_value\\_table\\}", safeReplace(this.getIdStr()));

    }

    private String safeReplace(String value) {
        return value != null ? value : "";
    }

    private String convertBillItemsToItemQtyRateValueTable(List<BillItem> bis) {
        DecimalFormat df = new DecimalFormat("#,##0.00");
        StringBuilder str = new StringBuilder();

        // Add the table start, thead and headers
        str.append("<table class='table table-borderless'>")
                .append("<thead>")
                .append("<tr>")
                .append("<th>Item</th>")
                .append("<th>Quantity</th>")
                .append("<th>Rate</th>")
                .append("<th>Value</th>")
                .append("</tr>")
                .append("</thead>")
                .append("<tbody>");

        // Add the table data
        for (BillItem bi : bis) {
            String tmpItem = bi.getItem().getName();
            Double qty = bi.getQty();
            Double rate = bi.getNetRate();
            Double value = bi.getNetValue();

            str.append("<tr>")
                    .append("<td>").append(tmpItem).append("</td>")
                    .append("<td>").append(df.format(qty)).append("</td>")
                    .append("<td>").append(df.format(rate)).append("</td>")
                    .append("<td>").append(df.format(value)).append("</td>")
                    .append("</tr>");
        }

        // Add the table end
        str.append("</tbody>")
                .append("</table>");

        return str.toString();
    }

    private String convertBillItemsToItemValueTable(List<BillItem> bis) {
        DecimalFormat df = new DecimalFormat("#,##0.00");
        StringBuilder str = new StringBuilder();

        // Add the table start, thead and headers
        str.append("<table class='table-sm'>")
                .append("<thead>")
                .append("<tr>")
                .append("<th>Item</th>")
                .append("<th>Value</th>")
                .append("</tr>")
                .append("</thead>")
                .append("<tbody>");

        // Add the table data
        for (BillItem bi : bis) {
            String tmpItem = bi.getItem().getName();
            Double qty = bi.getQty();
            Double rate = bi.getNetRate();
            Double value = bi.getNetValue();

            str.append("<tr>")
                    .append("<td>").append(tmpItem).append("</td>")
                    .append("<td>").append(df.format(value)).append("</td>")
                    .append("</tr>");
        }

        // Add the table end
        str.append("</tbody>")
                .append("</table>");

        return str.toString();
    }

    public double getTransTotalSaleValue() {
        return transTotalSaleValue;
    }

    public void setTransTotalSaleValue(double transTotalSaleValue) {
        this.transTotalSaleValue = transTotalSaleValue;
    }

    public double getQty() {
        return qty;
    }

    public void setQty(double qty) {
        this.qty = qty;
    }

    public void invertQty() {
        this.qty = 0 - qty;
    }

    public MembershipScheme getMembershipScheme() {
        return membershipScheme;
    }

    public void setMembershipScheme(MembershipScheme membershipScheme) {
        this.membershipScheme = membershipScheme;
    }

    public double getBillTotal() {
        return billTotal;
    }

    public void setBillTotal(double billTotal) {
        this.billTotal = billTotal;
    }

    public Bill getPaidBill() {
        return paidBill;
    }

    public void setPaidBill(Bill paidBill) {
        this.paidBill = paidBill;
    }

    public BillClassType getBillClassType() {
        if (billClassType == null) {
            billClassType = BillClassType.Bill;
        }
        return billClassType;
    }

    public void setBillClassType(BillClassType billClassType) {
        this.billClassType = billClassType;
    }

    public WebUser getCheckedBy() {
        return checkedBy;
    }

    public void setCheckedBy(WebUser checkedBy) {
        this.checkedBy = checkedBy;
    }

    // Legacy method name: intentionally named "getCheckeAt" for backward compatibility
    // DO NOT rename to "getCheckedAt" - widely used across billing system
    public Date getCheckeAt() {
        return checkeAt;
    }

    // Legacy method name: intentionally named "setCheckeAt" for backward compatibility
    // DO NOT rename to "setCheckedAt" - widely used across billing system
    public void setCheckeAt(Date checkeAt) {
        this.checkeAt = checkeAt;
    }

    public double getAdjustedTotal() {
        return claimableTotal;
    }

    public void setAdjustedTotal(double dbl) {
        claimableTotal = dbl;
    }

    public BillItem getSingleBillItem() {
        return singleBillItem;
    }

    public void setSingleBillItem(BillItem singleBillItem) {
        this.singleBillItem = singleBillItem;
    }

    public double getClaimableTotal() {
        return claimableTotal;
    }

    public void setClaimableTotal(double claimableTotal) {
        this.claimableTotal = claimableTotal;
    }

    public double getVat() {
        return vat;
    }

    public void setVat(double vat) {
        this.vat = vat;
    }

    public void invertAndAssignValuesFromOtherBill(Bill bill) {
        staffFee = 0 - bill.getStaffFee();
        performInstitutionFee = 0 - bill.getPerformInstitutionFee();
        billerFee = 0 - bill.getBillerFee();
        discount = 0 - bill.getDiscount();
        vat = 0 - bill.getVat();
        vatPlusNetTotal = 0 - bill.getVatPlusNetTotal();
        netTotal = 0 - bill.getNetTotal();
        total = 0 - bill.getTotal();
        discountPercent = 0 - bill.getDiscountPercent();
        paidAmount = 0 - bill.getPaidAmount();
        balance = 0 - bill.getBalance();
        tax = 0 - tax;
        cashPaid = 0 - bill.getCashPaid();
        cashBalance = 0 - bill.getCashBalance();
        saleValue = 0 - bill.getSaleValue();
        freeValue = 0 - bill.getFreeValue();
        grantTotal = 0 - bill.getGrantTotal();
        staffFee = 0 - bill.getStaffFee();
        hospitalFee = 0 - bill.getHospitalFee();
        margin = 0 - bill.getMargin();
        grnNetTotal = 0 - bill.getGrnNetTotal();
        billTotal = 0 - bill.getBillTotal();
        refundAmount = 0 - bill.getRefundAmount();
        serviceCharge = 0 - bill.getServiceCharge();
        expenseTotal = 0 - bill.getExpenseTotal();
        expensesTotalConsideredForCosting = 0 - bill.getExpensesTotalConsideredForCosting();
        expensesTotalNotConsideredForCosting = 0 - bill.getExpensesTotalNotConsideredForCosting();
        claimableTotal = 0 - bill.getClaimableTotal();
        tenderedAmount = 0 - bill.getTenderedAmount();
        totalHospitalFee = 0 - bill.getTotalHospitalFee();
        totalCenterFee = 0 - bill.getTotalCenterFee();
        totalStaffFee = 0 - bill.getTotalStaffFee();
        // Check if the PharmacyBill exists and then call the method from PharmacyBill
        if (this.getPharmacyBill() != null && bill.getPharmacyBill() != null) {
            this.getPharmacyBill().invertAndAssignValues(bill.getPharmacyBill());
        }
    }

    public void invertValueOfThisBill() {
        staffFee = 0 - getStaffFee();
        performInstitutionFee = 0 - getPerformInstitutionFee();
        billerFee = 0 - getBillerFee();
        discount = 0 - getDiscount();
        vat = 0 - getVat();
        netTotal = 0 - getNetTotal();
        total = 0 - getTotal();
        discountPercent = 0 - getDiscountPercent();
        paidAmount = 0 - getPaidAmount();
        balance = 0 - getBalance();
        cashPaid = 0 - getCashPaid();
        cashBalance = 0 - getCashBalance();
        saleValue = 0 - getSaleValue();
        freeValue = 0 - getFreeValue();
        grantTotal = 0 - getGrantTotal();
        staffFee = 0 - getStaffFee();
        hospitalFee = 0 - getHospitalFee();
        grnNetTotal = 0 - getGrnNetTotal();
        tax = 0 - getTax();
        vatPlusNetTotal = 0 - getVatPlusNetTotal();
        billTotal = 0 - getBillTotal();
        refundAmount = 0 - getRefundAmount();
        serviceCharge = 0 - getServiceCharge();
        expenseTotal = 0 - getExpenseTotal();
        expensesTotalConsideredForCosting = 0 - getExpensesTotalConsideredForCosting();
        expensesTotalNotConsideredForCosting = 0 - getExpensesTotalNotConsideredForCosting();
        claimableTotal = 0 - getClaimableTotal();
        tenderedAmount = 0 - getTenderedAmount();
        totalHospitalFee = 0 - getTotalHospitalFee();
        totalCenterFee = 0 - getTotalCenterFee();
        totalStaffFee = 0 - getTotalStaffFee();
        settledAmountByPatient = 0 - getSettledAmountByPatient();
        settledAmountBySponsor = 0 - getSettledAmountBySponsor();
        // Invert values for the associated PharmacyBill, if present
        if (this.getPharmacyBill() != null) {
            this.getPharmacyBill().invertValues();
        }
    }

    public void copy(Bill bill) {
        billType = bill.getBillType();
        referenceNumber = bill.getReferenceNumber();
        membershipScheme = bill.getMembershipScheme();
        collectingCentre = bill.getCollectingCentre();
        catId = bill.getCatId();
        creditCompany = bill.getCreditCompany();
        staff = bill.getStaff();
        webUser = bill.getWebUser();
        toStaff = bill.getToStaff();
        fromStaff = bill.getFromStaff();
        toDepartment = bill.getToDepartment();
        toInstitution = bill.getToInstitution();
        fromDepartment = bill.getFromDepartment();
        fromInstitution = bill.getFromInstitution();
        discountPercent = bill.getDiscountPercent();
        patient = bill.getPatient();
        patientEncounter = bill.getPatientEncounter();
        referredBy = bill.getReferredBy();
        referringDepartment = bill.getReferringDepartment();
        surgeryBillType = bill.getSurgeryBillType();
        comments = bill.getComments();
        paymentMemo = bill.getPaymentMemo();
        indication = bill.getIndication();
        paymentMethod = bill.getPaymentMethod();
        paymentScheme = bill.getPaymentScheme();
        bank = bill.getBank();
        chequeDate = bill.getChequeDate();
        referenceInstitution = bill.getReferenceInstitution();
        bookingId = bill.getBookingId();
        appointmentAt = bill.getAppointmentAt();
        referredByInstitution = bill.getReferredByInstitution();
        invoiceNumber = bill.getInvoiceNumber();
        vat = bill.getVat();
        vatPlusNetTotal = bill.getVatPlusNetTotal();
        sessionId = bill.getSessionId();
        ipOpOrCc = bill.getIpOpOrCc();
        chequeRefNo = bill.getChequeRefNo();
        settledAmountByPatient = bill.getSettledAmountByPatient();
        settledAmountBySponsor = bill.getSettledAmountBySponsor();
        //      referenceBill=bill.getReferenceBill();
        if (bill.getPharmacyBill() != null) {
            pharmacyBill = bill.getPharmacyBill().cloneWithoutIdAndBill();
            pharmacyBill.setBill(this);
        }
        // Access field directly to avoid auto-creation
        if (bill.billFinanceDetails != null) {
            BillFinanceDetails clonedFinanceDetails = bill.billFinanceDetails.clone();
            clonedFinanceDetails.setBill(this);
            this.setBillFinanceDetails(clonedFinanceDetails);
        }
    }

    public void copyValue(Bill bill) {
        this.grantTotal = (bill.getGrantTotal());
        this.discount = (bill.getDiscount());
        this.netTotal = (bill.getNetTotal());
        this.total = (bill.getTotal());
        this.staffFee = bill.getStaffFee();
        this.hospitalFee = bill.getHospitalFee();
        this.margin = bill.getMargin();
        this.vat = bill.getVat();
        this.tax = bill.getTax();
        this.billTotal = bill.getBillTotal();
        this.vatPlusNetTotal = bill.getVatPlusNetTotal();
        this.consignment = bill.isConsignment();
        this.settledAmountByPatient = bill.getSettledAmountByPatient();
        this.settledAmountBySponsor = bill.getSettledAmountBySponsor();
        if (this.getPharmacyBill() != null && bill.getPharmacyBill() != null) {
            this.getPharmacyBill().copyValue(bill.getPharmacyBill());
        }
        // Access field directly to avoid auto-creation
        if (bill.billFinanceDetails != null) {
            BillFinanceDetails clonedFinanceDetails = bill.billFinanceDetails.clone();
            clonedFinanceDetails.setBill(this);
            this.setBillFinanceDetails(clonedFinanceDetails);
        }
    }

    public void clone(Bill bill) {
        billType = bill.getBillType();
        referenceNumber = bill.getReferenceNumber();
        membershipScheme = bill.getMembershipScheme();
        collectingCentre = bill.getCollectingCentre();
        catId = bill.getCatId();
        creditCompany = bill.getCreditCompany();
        staff = bill.getStaff();
        webUser = bill.getWebUser();
        toStaff = bill.getToStaff();
        fromStaff = bill.getFromStaff();
        toDepartment = bill.getToDepartment();
        toInstitution = bill.getToInstitution();
        fromDepartment = bill.getFromDepartment();
        fromInstitution = bill.getFromInstitution();
        discountPercent = bill.getDiscountPercent();
        patient = bill.getPatient();
        patientEncounter = bill.getPatientEncounter();
        referredBy = bill.getReferredBy();
        referringDepartment = bill.getReferringDepartment();
        surgeryBillType = bill.getSurgeryBillType();
        comments = bill.getComments();
        paymentMemo = bill.getPaymentMemo();
        indication = bill.getIndication();
        paymentMethod = bill.getPaymentMethod();
        paymentScheme = bill.getPaymentScheme();
        bank = bill.getBank();
        chequeDate = bill.getChequeDate();
        referenceInstitution = bill.getReferenceInstitution();
        bookingId = bill.getBookingId();
        appointmentAt = bill.getAppointmentAt();
        referredByInstitution = bill.getReferredByInstitution();
        invoiceNumber = bill.getInvoiceNumber();
        vat = bill.getVat();
        vatPlusNetTotal = bill.getVatPlusNetTotal();
        sessionId = bill.getSessionId();
        ipOpOrCc = bill.getIpOpOrCc();
        chequeRefNo = bill.getChequeRefNo();
        consignment = bill.isConsignment();
        settledAmountByPatient = bill.getSettledAmountByPatient();
        settledAmountBySponsor = bill.getSettledAmountBySponsor();
        qty = bill.getQty();
        hospitalFee = bill.getHospitalFee();
        totalHospitalFee = bill.getTotalHospitalFee();
        billItems = new ArrayList<>(BillItem.copyBillItems(bill.getBillItems()));
        //      referenceBill=bill.getReferenceBill();
        if (bill.getPharmacyBill() != null) {
            pharmacyBill = bill.getPharmacyBill().cloneWithoutIdAndBill();
            pharmacyBill.setBill(this);
        }

        if (bill.getReferenceBill() != null) {
            Bill referenceBill = new Bill();
            referenceBill.clone(bill.getReferenceBill());
            this.referenceBill = referenceBill;
        }

        setCancelled(bill.isCancelled());
        setRetired(bill.isRetired());
        netTotal = bill.getNetTotal();
        paidAmount = bill.getPaidAmount();

        // Access field directly to avoid auto-creation
        if (bill.billFinanceDetails != null) {
            BillFinanceDetails clonedFinanceDetails = bill.billFinanceDetails.clone();
            clonedFinanceDetails.setBill(this);
            this.setBillFinanceDetails(clonedFinanceDetails);
        }

        if (bill.paidBill != null) {
            this.paidBill = new Bill();
            this.paidBill.clone(bill.paidBill);
        }
    }

    public List<BillComponent> getBillComponents() {
        return billComponents;
    }

    public void setBillComponents(List<BillComponent> billComponents) {
        this.billComponents = billComponents;
    }

    public boolean checkActiveForwardReference() {
        for (Bill b : getForwardReferenceBills()) {
            if (b.getCreater() != null && !b.isCancelled() && !b.isRetired()) {
                return true;
            }
        }
        return false;
    }

    public boolean checkActiveBackwardReference() {
        for (Bill b : getBackwardReferenceBills()) {
            if (b.getCreater() != null && !b.isCancelled() && !b.isRetired()) {
                return true;
            }
        }
        return false;
    }

    public Field getField(String name) {
        try {
            //System.err.println("ss : " + name);
            for (Field f : this.getClass().getFields()) {
                //System.err.println(f.getName());
            }
            return this.getClass().getField(name);
        } catch (NoSuchFieldException | SecurityException e) {
            //System.err.println("Ex no " + e.getMessage());
            return null;
        }
    }

    public double getTotal() {
        return total;
    }

    public double getTransSaleBillTotalMinusDiscount() {
        return total - discount + vat;
    }

    public void setTotal(double total) {
        this.total = total;
    }

    public List<BillItem> getBillExpenses() {
        if (billExpenses == null) {
            billExpenses = new ArrayList<>();
        }
        return billExpenses;
    }

    public void setBillExpenses(List<BillItem> billExpenses) {
        this.billExpenses = billExpenses;
    }

    public double getExpenseTotal() {
        return expenseTotal;
    }

    public void setExpenseTotal(double expenseTotal) {
        this.expenseTotal = expenseTotal;
    }

    public double getExpensesTotalConsideredForCosting() {
        return expensesTotalConsideredForCosting;
    }

    public void setExpensesTotalConsideredForCosting(double expensesTotalConsideredForCosting) {
        this.expensesTotalConsideredForCosting = expensesTotalConsideredForCosting;
    }

    public double getExpensesTotalNotConsideredForCosting() {
        return expensesTotalNotConsideredForCosting;
    }

    public void setExpensesTotalNotConsideredForCosting(double expensesTotalNotConsideredForCosting) {
        this.expensesTotalNotConsideredForCosting = expensesTotalNotConsideredForCosting;
    }

    public double getDiscountPercentPharmacy() {
        if (!getBillItems().isEmpty() && getBillItems().get(0).getPriceMatrix() != null) {
            discountPercent = getBillItems().get(0).getPriceMatrix().getDiscountPercent();
        } else if (total != 0) {
            // priceMatrix is not persisted on BillItem for bills created via
            // native-SQL retail sale (issue #24479); derive the percentage
            // from total/discount instead of the never-populated discountPercent field.
            // Returned directly (not assigned to discountPercent) since this getter
            // can run during read-only rendering and must not dirty the persistent field.
            return (discount / total) * 100.0;
        }

        return discountPercent;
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

    public double getGrossAmount() {
        return total;
    }

    @Transient
    public Double getAbsoluteNetTotalTransient() {
        return Math.abs(netTotal);
    }

    @Transient
    public Double getAbsoluteGrossTotalTransient() {
        return Math.abs(total);
    }

    @Transient
    public Double getAbsoluteDiscountTransient() {
        return Math.abs(discount);
    }

    public void setNetTotal(double netTotal) {
        this.netTotal = netTotal;
    }

    public double getBalance() {
        return balance;
    }

    public void setBalance(double balance) {
        this.balance = balance;
    }

    public List<Bill> getListOfBill() {
        if (listOfBill == null) {
            listOfBill = new ArrayList<>();
        }
        return listOfBill;
    }

    public void setListOfBill(List<Bill> listOfBill) {
        this.listOfBill = listOfBill;
    }

    public int getIntInvoiceNumber() {
        return intInvoiceNumber;
    }

    public void setIntInvoiceNumber(int intInvoiceNumber) {
        this.intInvoiceNumber = intInvoiceNumber;
//        invoiceNumber = intInvoiceNumber + ""; change petty cash number to ruhunu hospital(Mr.Lahiru)
    }

    public List<Payment> getPayments() {
        return payments;
    }

    public void setPayments(List<Payment> payments) {
        this.payments = payments;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public DepartmentType getDepartmentType() {
        return departmentType;
    }

    public void setDepartmentType(DepartmentType departmentType) {
        this.departmentType = departmentType;
    }

    public Item getBillPackege() {
        return billPackege;
    }

    public void setBillPackege(Item billPackege) {
        this.billPackege = billPackege;
    }

    public String getBillClass() {
        return this.getClass().toString();
    }

    public void setBillClass(String billClass) {
        this.billClass = billClass;
    }

    public double getPerformInstitutionFee() {
        return performInstitutionFee;
    }

    public void setPerformInstitutionFee(double performInstitutionFee) {
        this.performInstitutionFee = performInstitutionFee;
    }

    public double getStaffFee() {
        return staffFee;
    }

    public void setStaffFee(double staffFee) {
        this.staffFee = staffFee;
    }

    public double getBillerFee() {
        return billerFee;
    }

    public void setBillerFee(double billerFee) {
        this.billerFee = billerFee;
    }

    public List<BillItem> getBillItems() {
        if (billItems == null) {
            billItems = new ArrayList<>();
        }

        return billItems;
    }

    public void setBillItems(List<BillItem> billItems) {
        this.billItems = billItems;
    }

    /**
     * Bill items excluding retired ones. Bill print templates should use
     * this instead of getBillItems() directly, so a line item removed
     * during draft editing (retired = true) doesn't still appear on the
     * printed bill (issue #21856).
     */
    public List<BillItem> getActiveBillItems() {
        List<BillItem> active = new ArrayList<>();
        for (BillItem bi : getBillItems()) {
            if (!bi.isRetired()) {
                active.add(bi);
            }
        }
        return active;
    }

    public Date getBillDate() {
        if (billDate == null) {
            billDate = createdAt;
        }
        return billDate;
    }

    public void setBillDate(Date billDate) {
        this.billDate = billDate;
    }

    public Date getBillTime() {
        if (billTime == null) {
            billTime = createdAt;
        }
        return billTime;
    }

    public void setBillTime(Date billTime) {
        this.billTime = billTime;
    }

    public Double getCashPaid() {
        return cashPaid;
    }

    public void setCashPaid(Double cashPaid) {
        this.cashPaid = cashPaid;
    }

    public Double getCashBalance() {
        return cashBalance;
    }

    public void setCashBalance(Double cashBalance) {
        this.cashBalance = cashBalance;
    }

    public PaymentScheme getPaymentScheme() {
        return paymentScheme;
    }

    public void setPaymentScheme(PaymentScheme paymentScheme) {
        this.paymentScheme = paymentScheme;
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

    public Institution getFromInstitution() {
        return fromInstitution;
    }

    public void setFromInstitution(Institution fromInstitution) {
        this.fromInstitution = fromInstitution;
    }

    public Institution getToInstitution() {
        return toInstitution;
    }

    public void setToInstitution(Institution toInstitution) {
        this.toInstitution = toInstitution;
    }

    public Department getFromDepartment() {
        return fromDepartment;
    }

    public void setFromDepartment(Department fromDepartment) {
        this.fromDepartment = fromDepartment;
    }

    public Department getToDepartment() {
        return toDepartment;
    }

    public void setToDepartment(Department toDepartment) {
        this.toDepartment = toDepartment;
    }

    public Staff getFromStaff() {
        return fromStaff;
    }

    public void setFromStaff(Staff fromStaff) {
        this.fromStaff = fromStaff;
    }

    public Staff getToStaff() {
        return toStaff;
    }

    public void setToStaff(Staff toStaff) {
        this.toStaff = toStaff;
    }

    public BillType getBillType() {
        return billType;
    }

    public void setBillType(BillType billType) {
        this.billType = billType;
    }

    public Institution getPaymentSchemeInstitution() {
        return paymentSchemeInstitution;
    }

    public void setPaymentSchemeInstitution(Institution paymentSchemeInstitution) {
        this.paymentSchemeInstitution = paymentSchemeInstitution;
    }

    public PatientEncounter getPatientEncounter() {
        return patientEncounter;
    }

    public void setPatientEncounter(PatientEncounter patientEncounter) {
        this.patientEncounter = patientEncounter;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getIdStr() {
        String formatted = String.format("%07d", id);
        return formatted;
    }

    @Override
    public int hashCode() {
        int hash = 0;
        hash += (id != null ? id.hashCode() : 0);
        return hash;
    }

    @Override
    public boolean equals(Object object) {

        if (!(object instanceof Bill)) {
            return false;
        }
        Bill other = (Bill) object;
        if ((this.id == null && other.id != null) || (this.id != null && !this.id.equals(other.id))) {
            return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return "com.divudi.core.entity.Bill[ id=" + id + " ]";
    }

    public WebUser getCreater() {
        return creater;
    }

    public void setCreater(WebUser creater) {
        this.creater = creater;
    }

    public Date getCreatedAt() {
        if (createdAt == null) {
            if (billDate != null && billTime != null) {
                Calendar dateCal = Calendar.getInstance();
                dateCal.setTime(billDate);

                Calendar timeCal = Calendar.getInstance();
                timeCal.setTime(billTime);

                dateCal.set(Calendar.HOUR_OF_DAY, timeCal.get(Calendar.HOUR_OF_DAY));
                dateCal.set(Calendar.MINUTE, timeCal.get(Calendar.MINUTE));
                dateCal.set(Calendar.SECOND, timeCal.get(Calendar.SECOND));
                dateCal.set(Calendar.MILLISECOND, timeCal.get(Calendar.MILLISECOND));

                createdAt = dateCal.getTime();
            } else {
                createdAt = new Date();
            }
        }
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    /**
     * Read-only accessor for createdAt. Unlike getCreatedAt(), never computes or
     * persists a fallback value - returns null if createdAt was never set. Use
     * for display/reporting where triggering a backfill write is undesirable.
     */
    public Date peekCreatedAt() {
        return createdAt;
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

    public Doctor getReferredBy() {
        return referredBy;
    }

    public void setReferredBy(Doctor referredBy) {
        this.referredBy = referredBy;
    }

    public Department getReferringDepartment() {
        return referringDepartment;
    }

    public void setReferringDepartment(Department referringDepartment) {
        this.referringDepartment = referringDepartment;
    }

    public void setTotal(Double total) {
        this.total = total;
    }

    public void setDiscount(Double discount) {
        this.discount = discount;
    }

    public double getDiscountPercent() {
        return discountPercent;
    }

    public void setDiscountPercent(double discountPercent) {
        this.discountPercent = discountPercent;
    }

    public void setNetTotal(Double netTotal) {
        this.netTotal = netTotal;
    }

    public double getGrnNetTotal() {
        return grnNetTotal;
    }

    public void setGrnNetTotal(double grnNetTotal) {
        this.grnNetTotal = grnNetTotal;

    }

    public void calGrnNetTotal() {
        this.grnNetTotal = total + tax + discount;

    }

    public double getPaidAmount() {
        return paidAmount;
    }

    public double getSettledAmountByPatient() {
        return settledAmountByPatient;
    }

    public void setSettledAmountByPatient(double settledAmountByPatient) {
        this.settledAmountByPatient = settledAmountByPatient;
    }

    public double getSettledAmountBySponsor() {
        return settledAmountBySponsor;
    }

    public void setSettledAmountBySponsor(double settledAmountBySponsor) {
        this.settledAmountBySponsor = settledAmountBySponsor;
    }

    public void setPaidAmount(double paidAmount) {
        this.paidAmount = paidAmount;
    }

    public void setBalance(Double balance) {
        this.balance = balance;
    }

    public String getDeptId() {
        return deptId;
    }

    public void setDeptId(String deptId) {
        this.deptId = deptId;
    }

    public Long getVoucherNo() {
        return voucherNo;
    }

    public void setVoucherNo(Long voucherNo) {
        this.voucherNo = voucherNo;
    }

    public String getInsId() {
        return insId;
    }

    public void setInsId(String insId) {
        this.insId = insId;
    }

    public String getCatId() {
        return catId;
    }

    public void setCatId(String catId) {
        this.catId = catId;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public Institution getCollectingCentre() {
        return collectingCentre;
    }

    public void setCollectingCentre(Institution collectingCentre) {
        this.collectingCentre = collectingCentre;
    }

    public Institution getCreditCompany() {
        return creditCompany;
    }

    public void setCreditCompany(Institution creditCompany) {
        this.creditCompany = creditCompany;
    }

    public Bill getCancelledBill() {
        return cancelledBill;
    }

    public void setCancelledBill(Bill cancelledBill) {
        this.cancelledBill = cancelledBill;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    public boolean isRefunded() {
        return refunded;
    }

    public void setRefunded(boolean refunded) {
        this.refunded = refunded;
    }

    public boolean isReactivated() {
        return reactivated;
    }

    public void setReactivated(boolean reactivated) {
        this.reactivated = reactivated;
    }

    public Bill getRefundedBill() {
        return refundedBill;
    }

    public void setRefundedBill(Bill refundedBill) {
        this.refundedBill = refundedBill;
    }

    public Bill getReactivatedBill() {
        return reactivatedBill;
    }

    public void setReactivatedBill(Bill reactivatedBill) {
        this.reactivatedBill = reactivatedBill;
    }

    public String getCreditCardRefNo() {
        return creditCardRefNo;
    }

    public void setCreditCardRefNo(String creditCardRefNo) {
        this.creditCardRefNo = creditCardRefNo;
    }

    public String getChequeRefNo() {
        return chequeRefNo;
    }

    public void setChequeRefNo(String chequeRefNo) {
        this.chequeRefNo = chequeRefNo;
    }

    public Institution getBank() {
        return bank;
    }

    public void setBank(Institution bank) {
        this.bank = bank;
    }

    public WebUser getApproveUser() {
        return approveUser;
    }

    public void setApproveUser(WebUser approveUser) {
        this.approveUser = approveUser;
    }

    public Date getApproveAt() {
        return approveAt;
    }

    public void setApproveAt(Date approveAt) {
        this.approveAt = approveAt;
    }

    public String getComments() {
        return comments;
    }

    public void setComments(String comments) {
        this.comments = comments;
    }

    private static final String DATA_CORRECTION_MARKER = "[Bill Data Correction]";

    /**
     * The patient-facing part of {@link #comments}: the text before the first
     * "[Bill Data Correction]" audit marker, trimmed. Not a column; derived
     * from comments, so no migration is needed.
     */
    public String getDiscountCommentText() {
        if (comments == null) {
            return null;
        }
        int idx = comments.indexOf(DATA_CORRECTION_MARKER);
        return (idx < 0 ? comments : comments.substring(0, idx)).trim();
    }

    /**
     * Replaces only the leading patient-facing part of {@link #comments} and
     * keeps any "[Bill Data Correction]" block after it unchanged.
     */
    public void setDiscountCommentText(String text) {
        String lead = text == null ? "" : text.trim();
        String audit = null;
        if (comments != null) {
            int idx = comments.indexOf(DATA_CORRECTION_MARKER);
            if (idx >= 0) {
                audit = comments.substring(idx);
            }
        }
        if (audit == null) {
            comments = lead.isEmpty() ? null : lead;
        } else {
            comments = lead.isEmpty() ? audit : lead + "\n\n" + audit;
        }
    }

    public String getPaymentMemo() {
        return paymentMemo;
    }

    public void setPaymentMemo(String paymentMemo) {
        this.paymentMemo = paymentMemo;
    }

    public String getPaymentBreakdown() {
        return paymentBreakdown;
    }

    public void setPaymentBreakdown(String paymentBreakdown) {
        this.paymentBreakdown = paymentBreakdown;
    }

    public Bill getReferenceBill() {
        return referenceBill;
    }

    public void setReferenceBill(Bill referenceBill) {
        this.referenceBill = referenceBill;
    }

    public Double getTax() {
        return tax;
    }

    public void setTax(Double tax) {
        this.tax = tax;
    }

    public Date getInvoiceDate() {
        return invoiceDate;
    }

    public void setInvoiceDate(Date invoiceDate) {
        this.invoiceDate = invoiceDate;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public void setInvoiceNumber(String invoiceNumber) {
        this.invoiceNumber = invoiceNumber;
    }

    public double getSaleValue() {
        return saleValue;
    }

    public void setSaleValue(double saleValue) {
        this.saleValue = saleValue;
    }

    public double getFreeValue() {
        return freeValue;
    }

    public void setFreeValue(double freeValue) {
        this.freeValue = freeValue;
    }

    public Person getPerson() {
        return person;
    }

    public void setPerson(Person person) {
        this.person = person;
    }

    public double getGrantTotal() {
        return grantTotal;
    }

    public void setGrantTotal(double grantTotal) {
        this.grantTotal = grantTotal;
    }

    public Date getChequeDate() {
        return chequeDate;
    }

    public void setChequeDate(Date chequeDate) {
        this.chequeDate = chequeDate;
    }

    public List<BillFee> getBillFees() {
        if (billFees == null) {
            billFees = new ArrayList<>();
        }
        return billFees;
    }

    @Transient
    public List<BillFee> getBillFeesWIthoutZeroValue() {
        if (billFees == null) {
            return null;
        }
        List<BillFee> feesWithoutZeros = new ArrayList<>();
        if (billFees.isEmpty()) {
            return feesWithoutZeros;
        }
        for (BillFee bf : billFees) {
            if (bf.getFeeValue() > 0 || bf.getFeeDiscount() > 0) {
                feesWithoutZeros.add(bf);
            }
        }
        return feesWithoutZeros;
    }

    public void setBillFees(List<BillFee> billFees) {
        this.billFees = billFees;
    }

    public double getHospitalFee() {
        return hospitalFee;
    }

    public void setHospitalFee(double hospitalFee) {
        this.hospitalFee = hospitalFee;
    }

    public double getProfessionalFee() {
        return professionalFee;
    }

    public void setProfessionalFee(double professionalFee) {
        this.professionalFee = professionalFee;
    }

    public Bill getBilledBill() {
        return billedBill;
    }

    public void setBilledBill(Bill billedBill) {
        this.billedBill = billedBill;
    }

    @Deprecated
    public String getBookingId() {
        return bookingId;
    }

    @Deprecated
    public void setBookingId(String bookingId) {
        this.bookingId = bookingId;
    }

    public Bill getTmpRefBill() {
        return tmpRefBill;
    }

    public void setTmpRefBill(Bill refBill) {
        this.tmpRefBill = refBill;
    }

    public double getTmpReturnTotal() {
        return tmpReturnTotal;
    }

    public void setTmpReturnTotal(double tmpReturnTotal) {
        this.tmpReturnTotal = tmpReturnTotal;
    }

    public Bill getForwardReferenceBill() {
        return forwardReferenceBill;
    }

    public void setForwardReferenceBill(Bill forwardReferenceBill) {
        this.forwardReferenceBill = forwardReferenceBill;
    }

    public Bill getBackwardReferenceBill() {
        return backwardReferenceBill;
    }

    public void setBackwardReferenceBill(Bill backwardReferenceBill) {
        this.backwardReferenceBill = backwardReferenceBill;
    }

    public Integer getFinalBillVersionSerial() {
        return finalBillVersionSerial;
    }

    public void setFinalBillVersionSerial(Integer finalBillVersionSerial) {
        this.finalBillVersionSerial = finalBillVersionSerial;
    }

    public boolean isConfirmedFinalBill() {
        return confirmedFinalBill;
    }

    public void setConfirmedFinalBill(boolean confirmedFinalBill) {
        this.confirmedFinalBill = confirmedFinalBill;
    }

    public Bill getPreviousVersion() {
        return previousVersion;
    }

    public void setPreviousVersion(Bill previousVersion) {
        this.previousVersion = previousVersion;
    }

    public List<Bill> getForwardReferenceBills() {
        if (forwardReferenceBills == null) {
            forwardReferenceBills = new ArrayList<>();
        }
        return forwardReferenceBills;
    }

    public void setForwardReferenceBills(List<Bill> forwardReferenceBills) {
        this.forwardReferenceBills = forwardReferenceBills;
    }

    public List<Bill> getBackwardReferenceBills() {
        if (backwardReferenceBills == null) {
            backwardReferenceBills = new ArrayList<>();
        }
        return backwardReferenceBills;
    }

    public void setBackwardReferenceBills(List<Bill> backwardReferenceBills) {
        this.backwardReferenceBills = backwardReferenceBills;
    }

    public List<BillItem> getTransActiveBillItem() {
        return transActiveBillItem;
    }

    public void setTransActiveBillItem(List<BillItem> transActiveBillItem) {
        this.transActiveBillItem = transActiveBillItem;
    }

    public PatientEncounter getProcedure() {
        return procedure;
    }

    public void setProcedure(PatientEncounter procedure) {
        this.procedure = procedure;
    }

    public SurgeryBillType getSurgeryBillType() {
        return surgeryBillType;
    }

    public void setSurgeryBillType(SurgeryBillType surgeryBillType) {
        this.surgeryBillType = surgeryBillType;
    }

    public List<Bill> getReturnPreBills() {
        List<Bill> bills = new ArrayList<>();

        for (Bill b : returnPreBills) {
            // Skip duplicates: the lazy inverse list may already hold a just-saved return (issue #24483).
            if (b instanceof RefundBill && b.getBillType() == BillType.PharmacyPre && !bills.contains(b)) {

                bills.add(b);
            }
        }
        returnPreBills = bills;

        return returnPreBills;
    }

    public List<Bill> getReturnBhtIssueBills() {
        List<Bill> bills = new ArrayList<>();
//        System.err.println("Size " + returnBhtIssueBills.size());
        for (Bill b : returnBhtIssueBills) {
//            System.err.println("1 " + b);
//            System.err.println("2 " + b.getBillClass());
//            System.err.println("3 " + b.getBillType());
            // Skip duplicates: a list already holding a return could have it appended again (issue #24109).
            if (b instanceof RefundBill && (b.getBillType() == BillType.PharmacyBhtPre || b.getBillType() == BillType.StoreBhtPre) && !bills.contains(b)) {
                bills.add(b);
            }
        }
        returnBhtIssueBills = bills;

        return returnBhtIssueBills;
    }

    public void setReturnPreBills(List<Bill> returnBills) {
        this.returnPreBills = returnBills;
    }

    public List<Bill> getReturnCashBills() {
        List<Bill> bills = new ArrayList<>();
        for (Bill b : returnCashBills) {
            // Skip duplicates (issue #24483).
            // The items-only refund payment is saved as a plain Bill, not a RefundBill (#26183).
            boolean refundPaymentBill = b instanceof RefundBill
                    || b.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEM_PAYMENTS;
            if (refundPaymentBill
                    && b.getBillType() == BillType.PharmacySale
                    && b.getBilledBill() == null
                    && !bills.contains(b)) {
                bills.add(b);
            }
        }
        returnCashBills = bills;

        return returnCashBills;
    }

    public boolean checkActiveReturnBhtIssueBills() {
        for (Bill b : getReturnBhtIssueBills()) {
            if (!b.isCancelled() && !b.isRetired()) {
                return true;
            }
        }
        return false;
    }

    public boolean checkActiveReturnCashBill() {
        for (Bill b : getReturnCashBills()) {
            if (!b.isCancelled() && !b.isRetired()) {
                return true;
            }
        }
        return false;
    }

    public void setReturnCashBills(List<Bill> returnCashBills) {
        this.returnCashBills = returnCashBills;
    }

    public List<Bill> getCashBillsPre() {
        List<Bill> bills = new ArrayList<>();
        for (Bill b : cashBillsPre) {
            if (b instanceof BilledBill && b.getBillType() == BillType.PharmacySale) {
                bills.add(b);
            }
        }
        cashBillsPre = bills;

        return cashBillsPre;
    }

    public List<Bill> getCashBillsOpdPre() {
        List<Bill> bills = new ArrayList<>();
        for (Bill b : cashBillsOpdPre) {
            if (b instanceof BilledBill && b.getBillType() == BillType.OpdBill) {
                bills.add(b);
            }
        }
        cashBillsOpdPre = bills;
        return cashBillsOpdPre;
    }

    public boolean checkActiveCashPreBill() {
        for (Bill b : getCashBillsPre()) {
            if (!b.isCancelled() && !b.isRetired()) {
                return true;
            }
        }
        return false;
    }

    public void setCashBillsPre(List<Bill> cashBillsPre) {
        this.cashBillsPre = cashBillsPre;
    }

    public void setReturnBhtIssueBills(List<Bill> returnBhtIssueBills) {
        this.returnBhtIssueBills = returnBhtIssueBills;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public WebUser getEditor() {
        return editor;
    }

    public void setEditor(WebUser editor) {
        this.editor = editor;
    }

    public Date getEditedAt() {
        return editedAt;
    }

    public void setEditedAt(Date editedAt) {
        this.editedAt = editedAt;
    }

    public List<StockVarientBillItem> getStockVarientBillItems() {
        return stockVarientBillItems;
    }

    public void setStockVarientBillItems(List<StockVarientBillItem> stockVarientBillItems) {
        this.stockVarientBillItems = stockVarientBillItems;
    }

    public boolean isTransBoolean() {
        return transBoolean;
    }

    public boolean getTransBoolean() {
        return transBoolean;
    }

    public void setTransBoolean(boolean transBoolean) {
        this.transBoolean = transBoolean;
    }

    public double getServiceCharge() {
        return serviceCharge;
    }

    public void setServiceCharge(double serviceCharge) {
        this.serviceCharge = serviceCharge;
    }

    public WebUser getFromWebUser() {
        return fromWebUser;
    }

    public void setFromWebUser(WebUser fromWebUser) {
        this.fromWebUser = fromWebUser;
    }

    @Deprecated
    public CashTransaction getCashTransaction() {
        return cashTransaction;
    }

    @Deprecated
    public void setCashTransaction(CashTransaction cashTransaction) {
        this.cashTransaction = cashTransaction;

    }

    public WebUser getToWebUser() {
        return toWebUser;
    }

    public void setToWebUser(WebUser toWebUser) {
        this.toWebUser = toWebUser;
    }

    public double getMargin() {
        return margin;
    }

    public void setMargin(double margin) {
        this.margin = margin;
    }

    public Institution getReferenceInstitution() {
        return referenceInstitution;
    }

    public void setReferenceInstitution(Institution referenceInstitution) {
        this.referenceInstitution = referenceInstitution;
    }

    /**
     * The session name for a channel receipt. A moved booking keeps its bill item, so the name comes
     * from the present session. A bill without a session uses the bill item. (#27542)
     */
    public String getChannelSessionName() {
        if (singleBillSession != null && singleBillSession.getServiceSession() != null
                && singleBillSession.getServiceSession().getName() != null) {
            return singleBillSession.getServiceSession().getName();
        }
        if (singleBillItem != null && singleBillItem.getItem() != null) {
            return singleBillItem.getItem().getName();
        }
        return null;
    }

    public BillSession getSingleBillSession() {
        return singleBillSession;
    }

    public void setSingleBillSession(BillSession singleBillSession) {
        this.singleBillSession = singleBillSession;
    }

    public Date getAppointmentAt() {
        return appointmentAt;
    }

    public void setAppointmentAt(Date appointmentAt) {
        this.appointmentAt = appointmentAt;
    }

    public Date getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(Date paidAt) {
        this.paidAt = paidAt;
    }

    public String getQutationNumber() {
        return qutationNumber;
    }

    public void setQutationNumber(String qutationNumber) {
        this.qutationNumber = qutationNumber;
    }

    public boolean isPaid() {
        return paid;
    }

    public void setPaid(boolean paid) {
        this.paid = paid;
    }

    public Institution getReferredByInstitution() {
        return referredByInstitution;
    }

    public void setReferredByInstitution(Institution referredByInstitution) {
        this.referredByInstitution = referredByInstitution;
    }

    public String getReferenceNumber() {
        return referenceNumber;
    }

    public void setReferenceNumber(String referenceNumber) {
        this.referenceNumber = referenceNumber;
    }

    public boolean isTransError() {
        return transError;
    }

    public void setTransError(boolean transError) {
        this.transError = transError;
    }

    public List<Sms> getSentSmses() {
        return sentSmses;
    }

    public void setSentSmses(List<Sms> sentSmses) {
        this.sentSmses = sentSmses;
    }

    public Boolean getSmsed() {
        return smsed;
    }

    public void setSmsed(Boolean smsed) {
        this.smsed = smsed;
    }

    public WebUser getSmsedUser() {
        return smsedUser;
    }

    public void setSmsedUser(WebUser smsedUser) {
        this.smsedUser = smsedUser;
    }

    public Date getSmsedAt() {
        return smsedAt;
    }

    public void setSmsedAt(Date smsedAt) {
        this.smsedAt = smsedAt;
    }

    public double getTransTotalCCFee() {
        return transTotalCCFee;
    }

    public void setTransTotalCCFee(double transTotalCCFee) {
        this.transTotalCCFee = transTotalCCFee;
    }

    public double getTransTotalWithOutCCFee() {
        return transTotalWithOutCCFee;
    }

    public void setTransTotalWithOutCCFee(double transTotalWithOutCCFee) {
        this.transTotalWithOutCCFee = transTotalWithOutCCFee;
    }

    public double getTransCurrentCCBalance() {
        return transCurrentCCBalance;
    }

    public void setTransCurrentCCBalance(double transCurrentCCBalance) {
        this.transCurrentCCBalance = transCurrentCCBalance;
    }

    public double getVatPlusNetTotal() {
        return vatPlusNetTotal;
    }

    public void setVatPlusNetTotal(double vatPlusNetTotal) {
        this.vatPlusNetTotal = vatPlusNetTotal;
    }

    public double getVatCalulatedAmount() {
        return vatCalulatedAmount;
    }

    public void setVatCalulatedAmount(double vatCalulatedAmount) {
        this.vatCalulatedAmount = vatCalulatedAmount;
    }

    public List<Bill> getRefundBills() {
        return refundBills;
    }

    public void setRefundBills(List<Bill> refundBills) {
        this.refundBills = refundBills;
    }

    public AgentHistory getAgentHistory() {
        return agentHistory;
    }

    public void setAgentHistory(AgentHistory agentHistory) {
        this.agentHistory = agentHistory;
    }

    public double getVatPlusStaffFee() {
        return vatPlusStaffFee;
    }

    public void setVatPlusStaffFee(double vatPlusStaffFee) {
        this.vatPlusStaffFee = vatPlusStaffFee;
    }

    public double getVatPlusHosFee() {
        return vatPlusHosFee;
    }

    public void setVatPlusHosFee(double vatPlusHosFee) {
        this.vatPlusHosFee = vatPlusHosFee;
    }

    public boolean isPrinted() {
        return printed;
    }

    public void setPrinted(boolean printed) {
        this.printed = printed;
    }

    public boolean isApprovedAnyTest() {
        return approvedAnyTest;
    }

    public void setApprovedAnyTest(boolean approvedAnyTest) {
        this.approvedAnyTest = approvedAnyTest;
    }

    public IdentifiableWithNameOrCode getReferredInstituteOrDoctor() {
        if (referenceInstitution != null) {
            referredInstituteOrDoctor = referenceInstitution;
        } else {
            referredInstituteOrDoctor = referredBy;
        }
        return referredInstituteOrDoctor;
    }

    public double getAbsoluteNetTotal() {
        absoluteNetTotal = Math.abs(netTotal);
        return absoluteNetTotal;
    }

    public String getBillPrint() {
        generateBillPrintFromBillTemplate();
        return billPrint;
    }

    public String getBillTemplate() {
        return billTemplate;
    }

    public void setBillTemplate(String billTemplate) {
        this.billTemplate = billTemplate;
    }

    public String getAgeAtBilledDate() {
        if (patient == null || patient.getPerson() == null) {
            ageAtBilledDate = "";
            return ageAtBilledDate;
        }

        Date ptDob = patient.getPerson().getDob();
        if (this.billDate == null) {
            billDate = new Date();
        }

        Calendar calDob = Calendar.getInstance();
        calDob.setTime(ptDob);
        Calendar calBill = Calendar.getInstance();
        calBill.setTime(billDate);

        int yearDiff = calBill.get(Calendar.YEAR) - calDob.get(Calendar.YEAR);
        int monthDiff = calBill.get(Calendar.MONTH) - calDob.get(Calendar.MONTH);
        int dayDiff = calBill.get(Calendar.DAY_OF_MONTH) - calDob.get(Calendar.DAY_OF_MONTH);

        if (dayDiff < 0) {
            monthDiff--;
            dayDiff += calBill.getActualMaximum(Calendar.DAY_OF_MONTH);
        }

        if (monthDiff < 0) {
            yearDiff--;
            monthDiff += 12;
        }

        if (yearDiff > 5) {
            ageAtBilledDate = yearDiff + " years";
        } else if (yearDiff >= 1) {
            ageAtBilledDate = yearDiff + " years and " + monthDiff + " months";
        } else {
            ageAtBilledDate = monthDiff * 30 + dayDiff + " days";
        }

        return ageAtBilledDate;
    }

    public int getCreditDuration() {
        return creditDuration;
    }

    public void setCreditDuration(int creditDuration) {
        this.creditDuration = creditDuration;
    }

    public double getRefundAmount() {
        return refundAmount;
    }

    public Double getWrittenOffAmount() {
        return writtenOffAmount == null ? 0.0 : writtenOffAmount;
    }

    public void setWrittenOffAmount(Double writtenOffAmount) {
        this.writtenOffAmount = writtenOffAmount;
    }

    public void setRefundAmount(double refundAmount) {
        this.refundAmount = refundAmount;
    }

    public BillTypeAtomic getBillTypeAtomic() {
        return billTypeAtomic;
    }

    public void setBillTypeAtomic(BillTypeAtomic billTypeAtomic) {
        this.billTypeAtomic = billTypeAtomic;
    }

    public WebUser getPrintedUser() {
        return printedUser;
    }

    public void setPrintedUser(WebUser printedUser) {
        this.printedUser = printedUser;
    }

    public Date getPrintedAt() {
        return printedAt;
    }

    public void setPrintedAt(Date printedAt) {
        this.printedAt = printedAt;
    }

    public boolean isDuplicatedPrinted() {
        return duplicatedPrinted;
    }

    public void setDuplicatedPrinted(boolean duplicatedPrinted) {
        this.duplicatedPrinted = duplicatedPrinted;
    }

    public WebUser getDuplicatePrintedUser() {
        return duplicatePrintedUser;
    }

    public void setDuplicatePrintedUser(WebUser duplicatePrintedUser) {
        this.duplicatePrintedUser = duplicatePrintedUser;
    }

    public Date getDuplicatePrintedAt() {
        return duplicatePrintedAt;
    }

    public void setDuplicatePrintedAt(Date duplicatePrintedAt) {
        this.duplicatePrintedAt = duplicatePrintedAt;
    }

    public String getAgentRefNo() {
        return agentRefNo;
    }

    public void setAgentRefNo(String agentRefNo) {
        this.agentRefNo = agentRefNo;
    }

    public boolean isBillClosed() {
        return billClosed;
    }

    public void setBillClosed(boolean billClosed) {
        this.billClosed = billClosed;
    }

    public String getLocalNumber() {
        return localNumber;
    }

    public void setLocalNumber(String localNumber) {
        this.localNumber = localNumber;
    }

    public String getIpOpOrCc() {
        ipOpOrCc = "OP";
        if (this.getPatientEncounter() != null) {
            ipOpOrCc = "IP";
        } else if (this.getCollectingCentre() != null) {
            ipOpOrCc = "CC";
        }
        return ipOpOrCc;
    }

    public void setIpOpOrCc(String ipOpOrCc) {
        this.ipOpOrCc = ipOpOrCc;
    }

    public boolean isBillPaymentCompletelySettled() {
        return billPaymentCompletelySettled;
    }

    public void setBillPaymentCompletelySettled(boolean billPaymentCompletelySettled) {
        this.billPaymentCompletelySettled = billPaymentCompletelySettled;
    }

    public double getTenderedAmount() {
        return tenderedAmount;
    }

    public void setTenderedAmount(double tenderedAmount) {
        this.tenderedAmount = tenderedAmount;
    }

    public double getTotalHospitalFee() {
        return totalHospitalFee;
    }

    public void setTotalHospitalFee(double totalHospitalFee) {
        this.totalHospitalFee = totalHospitalFee;
    }

    public double getTotalCenterFee() {
        return totalCenterFee;
    }

    public void setTotalCenterFee(double totalCenterFee) {
        this.totalCenterFee = totalCenterFee;
    }

    public double getTotalStaffFee() {
        return totalStaffFee;
    }

    public void setTotalStaffFee(double totalStaffFee) {
        this.totalStaffFee = totalStaffFee;
    }

    public PatientInvestigationStatus getStatus() {
        if (status == null) {
            status = PatientInvestigationStatus.ORDERED;
        }
        return status;
    }

    public void setStatus(PatientInvestigationStatus status) {
        this.status = status;
    }

    public Item getItem() {
        return item;
    }

    public void setItem(Item item) {
        this.item = item;
    }

    public Date getFromDate() {
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public boolean isCreditBill() {
        return creditBill;
    }

    public void setCreditBill(boolean creditBill) {
        this.creditBill = creditBill;
    }

    public boolean isConsignment() {
        return consignment;
    }

    public void setConsignment(boolean consignment) {
        this.consignment = consignment;
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public WebUser getWebUser() {
        return webUser;
    }

    public void setWebUser(WebUser webUser) {
        this.webUser = webUser;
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

    public boolean isFullyIssued() {
        return fullyIssued;
    }

    public void setFullyIssued(boolean fullyIssued) {
        this.fullyIssued = fullyIssued;
    }

    public WebUser getFullyIssuedBy() {
        return fullyIssuedBy;
    }

    public void setFullyIssuedBy(WebUser fullyIssuedBy) {
        this.fullyIssuedBy = fullyIssuedBy;
    }

    public Date getFullyIssuedAt() {
        return fullyIssuedAt;
    }

    public void setFullyIssuedAt(Date fullyIssuedAt) {
        this.fullyIssuedAt = fullyIssuedAt;
    }

    public boolean isFullReturned() {
        return fullReturned;
    }

    public void setFullReturned(boolean fullReturned) {
        this.fullReturned = fullReturned;
    }

    public WebUser getFullReturnedBy() {
        return fullReturnedBy;
    }

    public void setFullReturnedBy(WebUser fullReturnedBy) {
        this.fullReturnedBy = fullReturnedBy;
    }

    public Date getFullReturnedAt() {
        return fullReturnedAt;
    }

    public void setFullReturnedAt(Date fullReturnedAt) {
        this.fullReturnedAt = fullReturnedAt;
    }

    public BankAccount getBankAccount() {
        return bankAccount;
    }

    public void setBankAccount(BankAccount bankAccount) {
        this.bankAccount = bankAccount;
    }

    public double getCollctingCentreFee() {
        return collctingCentreFee;
    }

    public void setCollctingCentreFee(double collctingCentreFee) {
        this.collctingCentreFee = collctingCentreFee;
    }

    public Date getAcceptedAt() {
        return acceptedAt;
    }

    public void setAcceptedAt(Date acceptedAt) {
        this.acceptedAt = acceptedAt;
    }

    public Date getReleasedAt() {
        return releasedAt;
    }

    public void setReleasedAt(Date releasedAt) {
        this.releasedAt = releasedAt;
    }

    public PharmacyBill getPharmacyBill() {
        if (pharmacyBill == null) {
            pharmacyBill = new PharmacyBill();
            pharmacyBill.setBill(this);
        }
        return pharmacyBill;
    }

    public void setPharmacyBill(PharmacyBill pharmacyBill) {
        this.pharmacyBill = pharmacyBill;
    }

    public String getExternalDoctor() {
        return externalDoctor;
    }

    public void setExternalDoctor(String externalDoctor) {
        this.externalDoctor = externalDoctor;
    }

    public StockBill getStockBill() {
        if (stockBill == null) {
            stockBill = new StockBill();
        }
        return stockBill;
    }

    public void setStockBill(StockBill stockBill) {
        this.stockBill = stockBill;
    }

    public boolean isPaymentApproved() {
        return paymentApproved;
    }

    public void setPaymentApproved(boolean paymentApproved) {
        this.paymentApproved = paymentApproved;
    }

    public WebUser getPaymentApprovedBy() {
        return paymentApprovedBy;
    }

    public void setPaymentApprovedBy(WebUser paymentApprovedBy) {
        this.paymentApprovedBy = paymentApprovedBy;
    }

    public Date getPaymentApprovedAt() {
        return paymentApprovedAt;
    }

    public void setPaymentApprovedAt(Date paymentApprovedAt) {
        this.paymentApprovedAt = paymentApprovedAt;
    }

    public boolean isPaymentCompleted() {
        return paymentCompleted;
    }

    public void setPaymentCompleted(boolean paymentCompleted) {
        this.paymentCompleted = paymentCompleted;
    }

    public WebUser getPaymentCompletedBy() {
        return paymentCompletedBy;
    }

    public void setPaymentCompletedBy(WebUser paymentCompletedBy) {
        this.paymentCompletedBy = paymentCompletedBy;
    }

    public Date getPaymentCompletedAt() {
        return paymentCompletedAt;
    }

    public void setPaymentCompletedAt(Date paymentCompletedAt) {
        this.paymentCompletedAt = paymentCompletedAt;
    }

    public String getPaymentApprovalComments() {
        return paymentApprovalComments;
    }

    public void setPaymentApprovalComments(String paymentApprovalComments) {
        this.paymentApprovalComments = paymentApprovalComments;
    }

    public String getPaymentCompletionComments() {
        return paymentCompletionComments;
    }

    public void setPaymentCompletionComments(String paymentCompletionComments) {
        this.paymentCompletionComments = paymentCompletionComments;
    }

    public boolean isPaymentGenerated() {
        return paymentGenerated;
    }

    public void setPaymentGenerated(boolean paymentGenerated) {
        this.paymentGenerated = paymentGenerated;
    }

    public WebUser getPaymentGeneratedBy() {
        return paymentGeneratedBy;
    }

    public void setPaymentGeneratedBy(WebUser paymentGeneratedBy) {
        this.paymentGeneratedBy = paymentGeneratedBy;
    }

    public Date getPaymentGeneratedAt() {
        return paymentGeneratedAt;
    }

    public void setPaymentGeneratedAt(Date paymentGeneratedAt) {
        this.paymentGeneratedAt = paymentGeneratedAt;
    }

    public String getPaymentGenerationComments() {
        return paymentGenerationComments;
    }

    public void setPaymentGenerationComments(String paymentGenerationComments) {
        this.paymentGenerationComments = paymentGenerationComments;
    }

    public String getTmpComments() {
        return tmpComments;
    }

    public void setTmpComments(String tmpComments) {
        this.tmpComments = tmpComments;
    }

    public Date getTransLastSettlementDate() {
        return transLastSettlementDate;
    }

    public void setTransLastSettlementDate(Date transLastSettlementDate) {
        this.transLastSettlementDate = transLastSettlementDate;
    }

    public static Map<String, String> toMap(Bill b) {
        Map<String, String> m = new HashMap<>();
        if (b == null) {
            return m;
        }

        if (b.getInsId() != null) {
            m.put("{ins_id}", b.getInsId());
        }

        if (b.getDeptId() != null) {
            m.put("{dept_id}", b.getDeptId());
        }

        if (b.getId() != null) {
            m.put("{id}", b.getId() + "");
        }

        if (b.getDepartment() != null) {
            m.put("{department}", b.getDepartment().getName());
        }

        if (b.getInstitution() != null) {
            m.put("{institution}", b.getInstitution().getName());
        }

        if (b.getFromDepartment() != null) {
            m.put("{from_department}", b.getFromDepartment().getName());
        }

        if (b.getFromInstitution() != null) {
            m.put("{from_institution}", b.getFromInstitution().getName());
        }

        if (b.getToDepartment() != null) {
            m.put("{to_department}", b.getToDepartment().getName());
        }

        if (b.getToInstitution() != null) {
            m.put("{to_institution}", b.getToInstitution().getName());
        }
        DecimalFormat df = new DecimalFormat("0.00");

        m.put("{grand_total}", df.format(b.getGrantTotal()));
        m.put("{net_total}", df.format(b.getNetTotal()));
        m.put("{discount}", df.format(b.getDiscount()));
        m.put("{balance}", df.format(b.getBalance()));
        m.put("{paid}", df.format(b.getPaidAmount()));

        if (b.getBillDate() != null) {
            m.put("{date}", formatDate(b.getBillDate(), "dd/MMMM/yyyy"));
        }

        if (b.getBillTime() != null) {
            m.put("{time}", formatDate(b.getBillTime(), "hh:mm a"));
        }

        if (b.getCreater() != null) {
            m.put("{user}", b.getCreater().getName());
        }

        if (b.getPatientEncounter() != null) {
            Map<String, String> me = PatientEncounter.toMap(b.getPatientEncounter());
            me.forEach(m::putIfAbsent);
        } else if (b.getPatient() != null) {
            Map<String, String> mp = Patient.toMap(b.getPatient());
            mp.forEach(m::putIfAbsent);
        }
        return m;
    }

    public BillFinanceDetails getBillFinanceDetails() {
        if (billFinanceDetails == null) {
            billFinanceDetails = new BillFinanceDetails();
            billFinanceDetails.setBill(this);
        }
        return billFinanceDetails;
    }

    /**
     * Null-check for billFinanceDetails that does NOT auto-vivify a new instance
     * (unlike getBillFinanceDetails(), which lazily creates one on first call).
     * Use this when the presence/absence of BillFinanceDetails is itself meaningful,
     * e.g. as the fingerprint of "bill created before BFD population existed".
     */
    public boolean hasBillFinanceDetails() {
        return billFinanceDetails != null;
    }

    public void setBillFinanceDetails(BillFinanceDetails billFinanceDetails) {
        this.billFinanceDetails = billFinanceDetails;
        if (billFinanceDetails != null && billFinanceDetails.getBill() != this) {
            billFinanceDetails.setBill(this);
        }
    }

    public String getIndication() {
        return indication;
    }

    public void setIndication(String indication) {
        this.indication = indication;
    }

    public Institution getTransientSupplier() {
        if (this.getBillTypeAtomic() == null) {
            return transientSupplier = this.getFromInstitution();
        }
        switch (this.getBillTypeAtomic()) {
            case PHARMACY_GRN_RETURN:
                transientSupplier = this.getToInstitution();
                break;
            default:
                transientSupplier = this.getFromInstitution();
        }
        return transientSupplier;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean checked) {
        this.checked = checked;
    }

    public Institution getSite() {
        return site;
    }

    public void setSite(Institution site) {
        this.site = site;
    }

    public Request getCurrentRequest() {
        return currentRequest;
    }

    public void setCurrentRequest(Request currentRequest) {
        this.currentRequest = currentRequest;
    }

    public Patient getChiefHouseHolder() {
        return chiefHouseHolder;
    }

    public void setChiefHouseHolder(Patient chiefHouseHolder) {
        this.chiefHouseHolder = chiefHouseHolder;
    }

    public Family getMemberFamily() {
        return memberFamily;
    }

    public void setMemberFamily(Family memberFamily) {
        this.memberFamily = memberFamily;
    }

    public Priority getPriority() {
        return priority;
    }

    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    public double getCcBalanceBeforeTransaction() {
        return ccBalanceBeforeTransaction;
    }

    public void setCcBalanceBeforeTransaction(double ccBalanceBeforeTransaction) {
        this.ccBalanceBeforeTransaction = ccBalanceBeforeTransaction;
    }

    public double getCcBalanceAfterTransaction() {
        return ccBalanceAfterTransaction;
    }

    public void setCcBalanceAfterTransaction(double ccBalanceAfterTransaction) {
        this.ccBalanceAfterTransaction = ccBalanceAfterTransaction;
    }

    public double getCcTotalReceived() {
        return ccTotalReceived;
    }

    public void setCcTotalReceived(double ccTotalReceived) {
        this.ccTotalReceived = ccTotalReceived;
    }

    public double getCcTransactionAmount() {
        return ccTransactionAmount;
    }

    public void setCcTransactionAmount(double ccTransactionAmount) {
        this.ccTransactionAmount = ccTransactionAmount;
    }

    public double getCcTotalCenterValue() {
        return ccTotalCenterValue;
    }

    public void setCcTotalCenterValue(double ccTotalCenterValue) {
        this.ccTotalCenterValue = ccTotalCenterValue;
    }

    public double getCcExcessAmount() {
        return ccExcessAmount;
    }

    public void setCcExcessAmount(double ccExcessAmount) {
        this.ccExcessAmount = ccExcessAmount;
    }

    public CollectingCentreBillingType getCcBillingType() {
        return ccBillingType;
    }

    public void setCcBillingType(CollectingCentreBillingType ccBillingType) {
        this.ccBillingType = ccBillingType;
    }

    public boolean isNeedSpecialAttention() {
        return needSpecialAttention;
    }

    public void setNeedSpecialAttention(boolean needSpecialAttention) {
        this.needSpecialAttention = needSpecialAttention;
    }

}
