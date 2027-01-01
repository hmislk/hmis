/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.inward;

import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.BillController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.ConfigOptionController;
import com.divudi.bean.common.EnumController;
import com.divudi.bean.common.NotificationController;
import com.divudi.bean.common.PriceMatrixController;
import com.divudi.bean.cashTransaction.FinancialTransactionController;
import com.divudi.bean.common.SessionController;

import com.divudi.bean.common.WebUserController;
import com.divudi.bean.membership.MembershipSchemeController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.CountedServiceType;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ChargeItemTotal;
import com.divudi.core.data.inward.InwardChargeTypeDisplay;
import com.divudi.core.data.dataStructure.DepartmentBillItems;
import com.divudi.core.data.dataStructure.InwardBillItem;
import com.divudi.core.data.dto.FinalBillPrintRowDTO;
import com.divudi.core.data.inward.AdmissionTypeEnum;
import com.divudi.core.data.inward.AdmissionTypeTimeline;
import com.divudi.core.data.inward.InwardChargeType;
import static com.divudi.core.data.inward.InwardChargeType.RoomCharges;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.FinalBillLockBean;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.PatientItem;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.inward.GuardianRoom;
import com.divudi.core.entity.inward.InpatientPackage;
import com.divudi.core.entity.inward.PatientRoom;
import com.divudi.core.entity.inward.PatientRoomTimedItemCharge;
import com.divudi.core.entity.inward.RoomFacilityCharge;
import com.divudi.core.entity.inward.TheatreRoom;
import com.divudi.core.entity.inward.TimedItem;
import com.divudi.core.entity.inward.TimedItemFee;
import com.divudi.core.entity.membership.InwardMemberShipDiscount;
import com.divudi.core.facade.AdmissionTypeFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.util.InterimBillDiscount;
import com.divudi.core.facade.PatientItemFacade;
import com.divudi.core.data.inward.TheatreTransferType;
import com.divudi.core.entity.inward.PatientTransferRequest;
import com.divudi.core.facade.PatientRoomFacade;
import com.divudi.core.facade.PatientRoomTimedItemChargeFacade;
import com.divudi.core.facade.PatientTransferRequestFacade;
import com.divudi.core.facade.ServiceFacade;
import com.divudi.core.facade.TimedItemFeeFacade;
import com.divudi.core.util.FinalBillPdfSnapshotCacheEntry;
import com.divudi.core.util.InpatientPackagePricing;
import com.divudi.core.util.InwardDiscountableSpread;
import com.divudi.core.util.InwardFinalBillPrintAmounts;
import com.divudi.core.util.InwardVatCalculator;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.dataStructure.CreditCompanyAllocation;
import com.divudi.core.entity.EncounterCreditCompany;
import com.divudi.core.entity.Staff;
import com.divudi.core.facade.EncounterCreditCompanyFacade;
import com.divudi.core.util.CommonFunctions;

import java.io.ByteArrayInputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.component.EditableValueHolder;
import javax.faces.component.UIComponent;
import javax.faces.component.UIData;
import javax.faces.component.UIViewRoot;
import javax.faces.component.visit.VisitContext;
import javax.faces.component.visit.VisitResult;
import javax.faces.context.FacesContext;
import javax.faces.context.PartialViewContext;
import javax.faces.event.ComponentSystemEvent;
import javax.faces.event.PhaseId;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import org.primefaces.PrimeFaces;
import org.primefaces.util.ComponentTraversalUtils;
import org.primefaces.event.ReorderEvent;
import org.primefaces.event.RowEditEvent;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class BhtSummeryController implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private PatientRoomFacade patientRoomFacade;
    @EJB
    private com.divudi.service.AdmissionFinalBillCheck admissionFinalBillCheck;
    @EJB
    private PatientRoomTimedItemChargeFacade patientRoomTimedItemChargeFacade;
    @EJB
    private PatientTransferRequestFacade patientTransferRequestFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private BillFeeFacade billFeeFacade;
    @EJB
    private ServiceFacade serviceFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    private PatientItemFacade patientItemFacade;
    @EJB
    private TimedItemFeeFacade timedItemFeeFacade;
    @EJB
    private PatientEncounterFacade patientEncounterFacade;
    @EJB
    AdmissionTypeFacade admissionTypeFacade;
    @EJB
    EncounterCreditCompanyFacade encounterCreditCompanyFacade;
    ////////////////////////////

    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private FinalBillLockBean finalBillLockBean;

    /*
     * Two tabs, one session (#27115). This bean is session scoped, so two tabs
     * share its tables and totals. tablesLock lets one request at a time rebuild
     * the tables, change the totals or settle.
     * Lock order: tablesLock (session) first, then FinalBillLockBean per-admission
     * lock; never take tablesLock inside withFinalBillVersionLock.
     * Pages read through tryTablesLockForRender(), which waits at most
     * RENDER_LOCK_WAIT_SECONDS and then shows the last published values.
     */
    private volatile ReentrantLock tablesLock = new ReentrantLock();
    private static final Object TABLES_LOCK_INIT = new Object();
    static final long RENDER_LOCK_WAIT_SECONDS = 30;
    long renderLockWaitMillis = TimeUnit.SECONDS.toMillis(RENDER_LOCK_WAIT_SECONDS);
    static final String TABLES_BUSY_MESSAGE = "This bill is being recalculated in another tab. Please wait and try again.";
    /** True when a user typed into a published display copy of a row (the busy fallback); see updateTotal(). */
    private volatile transient boolean editedOnPublishedRows;
    /** The admission the current rows and totals were built for; cleared by makeNull(), set when a rebuild finishes. */
    private volatile transient Long builtForEncounterId;
    private volatile transient boolean builtWithEstimatedFees;
    /** The admission id the page posted; used only when no Faces request is running (tests). */
    private transient Long postedPageEncounterIdFallback;
    private static final String STALE_POST_REFUSED_KEY = BhtSummeryController.class.getName() + ".stalePostRefused";
    private static final String POSTED_PAGE_ENCOUNTER_KEY = BhtSummeryController.class.getName() + ".postedPageEncounterId";
    private static final String REFUSED_REQUEST_KEY = BhtSummeryController.class.getName() + ".requestRefused";
    /** Client id of the template growl, outside every form. */
    private static final String PAGE_BLOCKED_KEY = BhtSummeryController.class.getName() + ".pageBlocked";
    private static final String REQUESTED_UNAVAILABLE_KEY = BhtSummeryController.class.getName() + ".requestedUnavailable";
    static final String REQUESTED_ADMISSION_ATTEMPT_PARAM = "attempt";
    static final String ADMISSION_OPEN_IN_OTHER_TAB_MESSAGE = "This admission is open in another tab of this login. Open it again.";
    static final String MESSAGE_COMPONENT_CLIENT_ID = "growl";
    static final String ADMISSION_CHANGED_IN_OTHER_TAB_MESSAGE = "Another tab opened a different admission. Open this admission again from the admission list.";
    private static final String TABLES_BUSY_REQUEST_KEY = BhtSummeryController.class.getName() + ".tablesBusy";
    /** The last totals a finished rebuild published; a render that cannot wait shows these. */
    private transient volatile PublishedTotals publishedTotals;

    @Inject
    WebUserController webUserController;
    @Inject
    private InwardBalanceDisplay inwardBalanceDisplay;
    @Inject
    PriceMatrixController priceMatrixController;
    //////////////////////////
    @EJB
    private com.divudi.service.AuditService auditService;
    @Inject
    private NotificationController notificationController;
    @Inject
    private SessionController sessionController;
    @Inject
    private InwardTimedItemController inwardTimedItemController;
    @Inject
    private SurgeryBillController surgeryBillController;
    @Inject
    private DischargeController dischargeController;
    @Inject
    BillController billController;
    @Inject
    RoomChangeController roomChangeController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    FinancialTransactionController financialTransactionController;
    @Inject
    ConfigOptionController configOptionController;
    @Inject
    AdmissionController admissionController;
    @Inject
    InwardPaymentController inwardPaymentController;
    @Inject
    InwardRefundController inwardRefundController;
    @Inject
    PostFinalBillInwardPaymentController postFinalBillInwardPaymentController;
    @Inject
    InwardDepositController inwardDepositController;
    @EJB
    private com.divudi.service.FinalBillPdfSnapshotService finalBillPdfSnapshotService;
    @EJB
    private com.divudi.service.inward.InwardProfessionalFeeClassificationService professionalFeeClassificationService;
    @EJB
    private com.divudi.service.inward.InwardRoomChargeCalculationService inwardRoomChargeCalculationService;
    /** Which admission type was in force at a date (#25814). */
    @EJB
    private com.divudi.service.inward.AdmissionTypeHistoryService admissionTypeHistoryService;
    @EJB
    private com.divudi.service.inward.InpatientPackagePricingService inpatientPackagePricingService;
    ////////////////////////
    private List<DepartmentBillItems> departmentBillItems;
    private Map<Long, BillItem> latestCheckedBillItemsByItem;
    private List<BillFee> profesionallFee;
    private List<BillFee> doctorAndNurseFee;
    private List<BillFee> technicianFee;
    // Holds the doctor whose fee breakdown is shown in the "how the total is calculated" popup.
    private DoctorFeeGroup selectedDoctorFeeGroup;
    List<BillItem> pharmacyItems;
    private List<Bill> paymentBill;
    private List<Bill> postFinalPaymentBill;
    private List<Bill> pharmacyIssues;

    //Groping Medicine by Issueing Department
    private List<Bill> etuMedicineIssues;
    private List<Bill> pharmacyMedicineIssues;
    private List<Bill> inwardMedicineIssues;
    private List<Bill> theatreMedicineIssues;
    private List<Bill> storeMedicineIssues;
    private List<Bill> inventryMedicineIssues;

    List<Bill> storeIssues;
    private List<Bill> surgeryBills;
    private Bill surgeryBill;
    List<PatientItem> patientItems;
    private List<ChargeItemTotal> chargeItemTotals;
    /** The package allocation that produced chargeItemTotals; VAT and discount read this, not a fresh lookup. */
    private Map<InwardChargeType, Double> packageAllocationsOfRows;
    List<PatientRoom> patientRooms;
    private PatientRoom pendingOverlapRoom;
    /** Fallback when no shortDateTimeFormat preference is resolvable. */
    private static final String DEFAULT_STAY_WINDOW_PATTERN = "dd MMM yyyy HH:mm";
    private List<CreditCompanyAllocation> creditCompanyAllocations;
    private EncounterCreditCompany newEncounterCreditCompany;
    private static final int SETTLE_DONE = 0;
    private static final int SETTLE_FINALIZED = 1;
    private static final int SETTLE_ADMISSION_CHANGED = 2;
    private static final String PAYMENT_FINALIZED_MESSAGE = "Payment is Finalized U need to cancel Previuios Final Bill of This Bht";
    private static final String INTERIM_DISCOUNT_CHANGED_MESSAGE = "The discount saved at the Interim Bill was changed in another session"
            + " after this page was opened. Nothing was saved. Open the Final Bill again to see the current discount.";
    private static final String FINAL_BILL_SAVED_ELSEWHERE_MESSAGE = "A final bill is already saved for this admission,"
            + " possibly in another session. Nothing was changed. Open the Interim Bill again to see the current state.";
    private static final String DISCHARGED_ELSEWHERE_MESSAGE = "This admission was already discharged, possibly in another session."
            + " Nothing was changed. Open the Interim Bill again to see the current state.";

    private boolean creatingNewVersion;
    //////////////////////////
    private double grantTotal = 0.0;
    private double discount;
    private double billLevelDiscount = 0.0;
    /** Helper input only: the percentage the user typed; the stored discount is always the amount. */
    private double billLevelDiscountPercent = 0.0;
    private String discountComment;
    private double itemDiscountTotal = 0.0;
    private double chargeTypeDiscountTotal = 0.0;
    private double due;
    private double paid;
    private double paidByPatient;
    private double paidByCompany;
    private PatientItem tmpPI;
    private PatientEncounter patientEncounter;
    // Admission picked on the Interim Bill search panel. Kept apart from
    // patientEncounter so that picking it does not hide the search panel
    // before Continue's action can run (issue #24582).
    private PatientEncounter admissionToOpen;
    private Bill current;
    private Bill originalBill;
    private Bill tempBill;
    private Date currentTime;
    private Date toTime;
    Date fromDate;
    Date toDate;
    private Date date;
    private boolean printPreview;
    /**
     * Frozen final-bill PDF snapshot cache (bill id + bytes, as one atomic
     * pair - see {@link FinalBillPdfSnapshotCacheEntry}) for {@link #current},
     * mirroring {@code InwardSearch.finalBillPdfSnapshotCacheEntry} / the
     * getter/refresh pattern there (issue #23848 finding I8:
     * inward_bill_final.xhtml was the one route into a live, recomputable
     * {@code bi:finalBill} composite for an approved bill that the rest of
     * the PR's approval-gating missed). Populated only by
     * {@link #refreshFinalBillPdfSnapshot()}; must never be populated from
     * inside {@link #getFinalBillPdfSnapshotStream()} itself, same "getters
     * are pure reads" rule as InwardSearch. Always assigned in a single
     * statement from a single freshly-constructed
     * {@link FinalBillPdfSnapshotCacheEntry} - never by separately assigning
     * a bytes field and an id field - so a concurrent request refreshing
     * this same session-scoped field for a different bill can only ever
     * leave either the old or the new (billId, bytes) pair here, never a
     * mix of the two (a real, if narrow, cross-patient leak the
     * two-separate-field version allowed).
     */
    private FinalBillPdfSnapshotCacheEntry finalBillPdfSnapshotCacheEntry;
    //////////////////////////
    // Custom2 (Custom Bills tab) print-format settings
    private boolean custom2ShowAddress;
    private boolean custom2ShowNic;
    private boolean custom2ShowPhone;
    private boolean custom2ShowGuardian;
    private boolean custom2ShowCorporateSponsor;
    // Custom4 (Custom Bills tab - letterhead) print-format settings
    // Custom Bills tab - which custom format(s) are shown to end users.
    // An admin flips these via the Settings dialog; end users never pick a
    // format at print time (department-wide choice, not a per-print option).
    private boolean showCustomBill2Format;
    private boolean showCustomBill3Format;
    private boolean showCustomBill4Format;
    private boolean showBundledCustom1Format;
    @Inject
    private InwardMemberShipDiscount inwardMemberShipDiscount;
    @Inject
    BillBhtController billBhtController;
    private Item item;
    boolean changed = false;
    boolean showOrginalBill = false;
    private String duration;
    private boolean patientEncounterHasProvisionalBill = false;
    private List<PatientEncounter> childPatientEncouters;
    private Institution institution;
    private boolean estimatedBillView = false;

    public String navigateToIntrimBillEstimate() {
        return navigateToIntrimBillEstimate(requestParameterAsLong("admissionId"));
    }

    String navigateToIntrimBillEstimate(Long admissionId) {
        return underTablesLock(() -> {
            if (!selectPassedAdmission(admissionId)) {
                return "";
            }
            return navigateToIntrimBillEstimateUnderLock();
        });
    }

    private String navigateToIntrimBillEstimateUnderLock() {
        institution = sessionController.getInstitution();
        createTablesWithEstimatedProfessionalFees();
        return withAdmissionId("/inward/inward_bill_intrim_estimate?faces-redirect=true");
    }

    public String navigateToPatientRoomDetails() {
        if (stalePostWasRefused()) {
            return "";
        }
        return underTablesLock(() -> navigateToPatientRoomDetailsUnderLock());
    }

    private String navigateToPatientRoomDetailsUnderLock() {
        if (reloadIfChangedElsewhere()) {
            return null;
        }
        if (patientEncounter == null) {
            JsfUtil.addErrorMessage("No Admission Selected");
            return "";
        }
        createTables();
        return withAdmissionId("/inward/inward_patient_room_details?faces-redirect=true");
    }

    public List<RoomGanttBar> getRoomGanttBars() {
        List<PatientRoom> rooms = getPatientRooms();
        if (rooms == null || rooms.isEmpty()) {
            return new ArrayList<>();
        }
        Date now = new Date();
        Date spanStart = null;
        Date spanEnd = null;
        for (PatientRoom r : rooms) {
            if (r.getAdmittedAt() != null) {
                if (spanStart == null || r.getAdmittedAt().before(spanStart)) {
                    spanStart = r.getAdmittedAt();
                }
            }
            Date end = r.getDischargedAt() != null ? r.getDischargedAt() : now;
            if (spanEnd == null || end.after(spanEnd)) {
                spanEnd = end;
            }
        }
        if (spanStart == null || spanEnd == null || !spanEnd.after(spanStart)) {
            return new ArrayList<>();
        }
        long totalMs = spanEnd.getTime() - spanStart.getTime();
        List<RoomGanttBar> bars = new ArrayList<>();
        for (PatientRoom r : rooms) {
            if (r.getAdmittedAt() == null) {
                continue;
            }
            if (r instanceof TheatreRoom) {
                continue;
            }
            Date barEnd = r.getDischargedAt() != null ? r.getDischargedAt() : now;
            long offsetMs = r.getAdmittedAt().getTime() - spanStart.getTime();
            long durationMs = barEnd.getTime() - r.getAdmittedAt().getTime();
            double rawOffset = (offsetMs * 100.0) / totalMs;
            double rawWidth = Math.max((durationMs * 100.0) / totalMs, 1.0);
            boolean guardian = "class com.divudi.core.entity.inward.GuardianRoom"
                    .equals(r.getPatientRoomClass());
            bars.add(new RoomGanttBar(
                    r.getRoomFacilityCharge() != null ? r.getRoomFacilityCharge().getName() : "—",
                    guardian,
                    !r.isDischarged(),
                    String.format(java.util.Locale.US, "%.3f", rawOffset),
                    String.format(java.util.Locale.US, "%.3f", rawWidth),
                    rawWidth > 8.0
            ));
        }
        return bars;
    }

    /**
     * Gantt bars merging ward room stays and theatre visits for the unified
     * patient timeline. Theatre bars are amber (active) or grey (completed).
     */
    private transient List<RoomGanttBar> cachedUnifiedGanttBars;
    private transient long cachedUnifiedGanttBarsComputedAtMillis;
    private static final long UNIFIED_GANTT_BARS_CACHE_TTL_MILLIS = 5000;

    /**
     * Clears the Gantt bar cache immediately. The 5s TTL above is a safety net
     * for the wall-clock "Now" marker, which has no explicit save event to hook
     * into - but any action that actually persists a room's
     * admitted/discharged/retired state must call this so the same AJAX
     * response reflects the change instead of waiting out the TTL.
     */
    public void invalidateUnifiedGanttBarsCache() {
        cachedUnifiedGanttBars = null;
        cachedUnifiedGanttBarsComputedAtMillis = 0;
    }

    public List<RoomGanttBar> getUnifiedGanttBars() {
        if (cachedUnifiedGanttBars != null
                && (System.currentTimeMillis() - cachedUnifiedGanttBarsComputedAtMillis) < UNIFIED_GANTT_BARS_CACHE_TTL_MILLIS) {
            return cachedUnifiedGanttBars;
        }
        List<PatientRoom> rooms = getPatientRooms();
        List<PatientTransferRequest> theatreRequests = loadTheatreRequestsForTimeline();

        if ((rooms == null || rooms.isEmpty()) && theatreRequests.isEmpty()) {
            return new ArrayList<>();
        }
        if (rooms == null) {
            rooms = new ArrayList<>();
        }

        Date now = new Date();
        Date spanStart = null;
        Date spanEnd = null;

        for (PatientRoom r : rooms) {
            if (r.getAdmittedAt() != null) {
                if (spanStart == null || r.getAdmittedAt().before(spanStart)) {
                    spanStart = r.getAdmittedAt();
                }
            }
            Date end = r.getDischargedAt() != null ? r.getDischargedAt() : now;
            if (spanEnd == null || end.after(spanEnd)) {
                spanEnd = end;
            }
        }

        for (PatientTransferRequest req : theatreRequests) {
            if (req.getInitiatedAt() == null) {
                continue;
            }
            Date end = req.getReturnedToWardAt() != null ? req.getReturnedToWardAt() : now;
            if (spanStart == null || req.getInitiatedAt().before(spanStart)) {
                spanStart = req.getInitiatedAt();
            }
            if (spanEnd == null || end.after(spanEnd)) {
                spanEnd = end;
            }
        }

        if (spanStart == null || spanEnd == null || !spanEnd.after(spanStart)) {
            cachedUnifiedGanttBars = getRoomGanttBars();
            cachedUnifiedGanttBarsComputedAtMillis = System.currentTimeMillis();
            return cachedUnifiedGanttBars;
        }

        long totalMs = spanEnd.getTime() - spanStart.getTime();
        List<RoomGanttBar> bars = new ArrayList<>();

        // Ward room bars (same colour logic as getRoomGanttBars)
        for (PatientRoom r : rooms) {
            if (r.getAdmittedAt() == null) {
                continue;
            }
            if (r instanceof TheatreRoom) {
                continue;
            }
            Date barEnd = r.getDischargedAt() != null ? r.getDischargedAt() : now;
            long offsetMs = r.getAdmittedAt().getTime() - spanStart.getTime();
            long durationMs = barEnd.getTime() - r.getAdmittedAt().getTime();
            double rawOffset = (offsetMs * 100.0) / totalMs;
            double rawWidth = Math.max((durationMs * 100.0) / totalMs, 1.0);
            boolean guardian = "class com.divudi.core.entity.inward.GuardianRoom"
                    .equals(r.getPatientRoomClass());
            bars.add(new RoomGanttBar(
                    r.getRoomFacilityCharge() != null ? r.getRoomFacilityCharge().getName() : "—",
                    guardian,
                    !r.isDischarged(),
                    String.format(java.util.Locale.US, "%.3f", rawOffset),
                    String.format(java.util.Locale.US, "%.3f", rawWidth),
                    rawWidth > 8.0
            ));
        }

        // Theatre visit bars — amber while active, grey when returned
        for (PatientTransferRequest req : theatreRequests) {
            if (req.getInitiatedAt() == null) {
                continue;
            }
            Date barEnd = req.getReturnedToWardAt() != null ? req.getReturnedToWardAt() : now;
            boolean active = req.getReturnedToWardAt() == null;
            long offsetMs = req.getInitiatedAt().getTime() - spanStart.getTime();
            long durationMs = barEnd.getTime() - req.getInitiatedAt().getTime();
            double rawOffset = (offsetMs * 100.0) / totalMs;
            double rawWidth = Math.max((durationMs * 100.0) / totalMs, 1.0);
            String theatreName = req.getToRoomFacilityCharge() != null
                    ? req.getToRoomFacilityCharge().getName() : "Theatre";
            String barColor = active
                    ? "linear-gradient(90deg,#fd7e14,#ffc107)"
                    : "linear-gradient(90deg,#adb5bd,#ced4da)";
            bars.add(new RoomGanttBar(
                    theatreName,
                    barColor,
                    String.format(java.util.Locale.US, "%.3f", rawOffset),
                    String.format(java.util.Locale.US, "%.3f", rawWidth),
                    rawWidth > 8.0
            ));
        }

        cachedUnifiedGanttBars = bars;
        cachedUnifiedGanttBarsComputedAtMillis = System.currentTimeMillis();
        return cachedUnifiedGanttBars;
    }

    private List<PatientTransferRequest> loadTheatreRequestsForTimeline() {
        if (!(patientEncounter instanceof Admission)) {
            return new ArrayList<>();
        }
        HashMap<String, Object> params = new HashMap<>();
        params.put("admission", patientEncounter);
        params.put("type", TheatreTransferType.SEND_TO_THEATRE);
        String jpql = "SELECT r FROM PatientTransferRequest r "
                + "WHERE r.admission = :admission "
                + "AND r.theatreTransferType = :type "
                + "AND r.retired = false "
                + "ORDER BY r.initiatedAt";
        List<PatientTransferRequest> result = patientTransferRequestFacade.findByJpql(jpql, params);
        return result != null ? result : new ArrayList<>();
    }

    public String navigateToInpatientProfile() {
        if (refuseWhenRawPostedPageAdmissionDiffers()) {
            return "";
        }
        if (patientEncounter == null) {
            JsfUtil.addErrorMessage("No Admission Selected");
            return "";
        }
        if (patientEncounter.getId() == null) {
            JsfUtil.addErrorMessage("This admission is not saved. Open the patient's admission from the admission list.");
            return "";
        }
        fillSurgeryBills();
        return "/inward/admission_profile.xhtml?faces-redirect=true";
    }

    private void fillSurgeryBills() {
        surgeryBills = billController.fillPatientSurgeryBills(patientEncounter);
        if (surgeryBills == null || surgeryBills.isEmpty()) {
            surgeryBill = null;
        } else {
            surgeryBill = surgeryBills.get(0);
        }
    }

    // <editor-fold defaultstate="collapsed" desc="Custom Bills tab - Custom2 print format">
    private void loadCustomBillFormatVisibility() {
        showCustomBill2Format = configOptionController.getBooleanValueByKeyReadOnly("Inward Final Bill - Show Custom Bill 2 Format", true);
        showCustomBill3Format = configOptionController.getBooleanValueByKeyReadOnly("Inward Final Bill - Show Custom Bill 3 Format", false);
        showCustomBill4Format = configOptionController.getBooleanValueByKeyReadOnly("Inward Final Bill - Show Custom Bill 4 Format", false);
        showBundledCustom1Format = configOptionController.getBooleanValueByKeyReadOnly("Inward Final Bill - Show Bundled Custom 1 Format", false);
    }

    private void persistCustomBillFormatVisibility() {
        configOptionController.setBooleanValueByKey("Inward Final Bill - Show Custom Bill 2 Format", showCustomBill2Format);
        configOptionController.setBooleanValueByKey("Inward Final Bill - Show Custom Bill 3 Format", showCustomBill3Format);
        configOptionController.setBooleanValueByKey("Inward Final Bill - Show Custom Bill 4 Format", showCustomBill4Format);
        configOptionController.setBooleanValueByKey("Inward Final Bill - Show Bundled Custom 1 Format", showBundledCustom1Format);
    }

    public void loadCustom2Config() {
        loadCustomBillFormatVisibility();
        custom2ShowAddress = configOptionController.getBooleanValueByKey("Inward Final Bill Custom2 - Show Patient Address", false);
        custom2ShowNic = configOptionController.getBooleanValueByKey("Inward Final Bill Custom2 - Show Patient NIC", false);
        custom2ShowPhone = configOptionController.getBooleanValueByKey("Inward Final Bill Custom2 - Show Patient Phone", false);
        custom2ShowGuardian = configOptionController.getBooleanValueByKey("Inward Final Bill Custom2 - Show Guardian", true);
        custom2ShowCorporateSponsor = configOptionController.getBooleanValueByKey("Inward Final Bill Custom2 - Show Corporate Sponsor", true);
    }

    public void saveCustom2Config() {
        if (!webUserController.hasPrivilege("ChangeReceiptPrintingPaperTypes")) {
            JsfUtil.addErrorMessage("You do not have privilege to change Custom Bills configuration");
            return;
        }
        try {
            persistCustomBillFormatVisibility();
            configOptionController.setBooleanValueByKey("Inward Final Bill Custom2 - Show Patient Address", custom2ShowAddress);
            configOptionController.setBooleanValueByKey("Inward Final Bill Custom2 - Show Patient NIC", custom2ShowNic);
            configOptionController.setBooleanValueByKey("Inward Final Bill Custom2 - Show Patient Phone", custom2ShowPhone);
            configOptionController.setBooleanValueByKey("Inward Final Bill Custom2 - Show Guardian", custom2ShowGuardian);
            configOptionController.setBooleanValueByKey("Inward Final Bill Custom2 - Show Corporate Sponsor", custom2ShowCorporateSponsor);
            JsfUtil.addSuccessMessage("Custom Bills configuration saved successfully");
            loadCustom2Config();
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error saving Custom Bills configuration: " + e.getMessage());
        }
    }

    /**
     * Charges grouped by inward charge type (excluding Professional Charge,
     * which is printed separately on the Professional Bill section),
     * alphabetical by display name, for the Custom2 "Final Bill" totals-only
     * section. When {@link #isBundleGroupedChargeTypesOnFinalBill()} is enabled,
     * charge types sharing a group text print as one summed line (see
     * {@link #foldInwardCategoryTotals(Bill)}); otherwise behaviour is
     * unchanged.
     */
    public List<Map.Entry<String, Double>> getCustom2CategoryTotals(Bill bill) {
        return foldInwardCategoryTotals(bill);
    }

    /**
     * Charges grouped by inward charge type (excluding Professional Charge,
     * which is now listed as individual per-doctor fee lines), alphabetical
     * by display name, for the Custom3 5x5 impact-printer bill ("Custom Bill
     * 2" in the UI). When {@link #isBundleGroupedChargeTypesOnFinalBill()} is
     * enabled, charge types sharing a group text print as one summed line (see
     * {@link #foldInwardCategoryTotals(Bill)}); otherwise behaviour is
     * unchanged.
     */
    public List<Map.Entry<String, Double>> getCustom3CategoryTotals(Bill bill) {
        return foldInwardCategoryTotals(bill);
    }

    /**
     * Shared implementation for {@link #getCustom2CategoryTotals(Bill)} and
     * {@link #getCustom3CategoryTotals(Bill)}: charges summed by inward charge
     * type keyed on the display label, Professional Charge excluded,
     * DoctorAndNurses kept, alphabetical (TreeMap) by key.
     *
     * When {@link #isBundleGroupedChargeTypesOnFinalBill()} is false the result
     * is byte-identical to the pre-grouping logic (returned early, before any
     * group lookup). When it is true, any charge type whose
     * "Inward Charge Type Final Bill Group - X" value is non-blank (after trim)
     * is folded under that group text instead of its own label, matching the
     * "Bundled Custom 1" behaviour. The per-type group reads are wrapped in
     * {@code configOptionApplicationController.seedInBatch(...)} — the same
     * helper {@code InwardChargeTypeLabelController.init()} uses — so a batch of
     * missing rows triggers at most one synchronized cache reload, after the
     * loop, instead of one per lazily created row.
     */
    public List<Map.Entry<String, Double>> foldInwardCategoryTotals(Bill bill) {
        Map<String, Double> totals = new TreeMap<>();
        if (bill == null || bill.getBillItems() == null) {
            return new ArrayList<>(totals.entrySet());
        }
        if (!isBundleGroupedChargeTypesOnFinalBill() && isUseConfiguredChargeTypeOrderAndLabels()) {
            Map<String, Double> ordered = new java.util.LinkedHashMap<>();
            for (BillItem bi : getDisplayOrderedBillItems(bill.getBillItems())) {
                InwardChargeType type = bi.getInwardChargeType();
                if (type == InwardChargeType.ProfessionalCharge || bi.getAdjustedValue() == 0.0) {
                    continue;
                }
                ordered.merge(getInterimChargeTypeLabel(type), printedLineAmount(bi), Double::sum);
            }
            return new ArrayList<>(ordered.entrySet());
        }
        if (!isBundleGroupedChargeTypesOnFinalBill()) {
            for (BillItem bi : bill.getBillItems()) {
                InwardChargeType type = bi.getInwardChargeType();
                if (type == InwardChargeType.ProfessionalCharge) {
                    continue;
                }
                if (bi.getAdjustedValue() == 0.0) {
                    continue;
                }
                totals.merge(getChargeTypeLabel(type), printedLineAmount(bi), Double::sum);
            }
            return new ArrayList<>(totals.entrySet());
        }
        configOptionApplicationController.seedInBatch(() -> {
            for (BillItem bi : bill.getBillItems()) {
                InwardChargeType type = bi.getInwardChargeType();
                if (type == InwardChargeType.ProfessionalCharge) {
                    continue;
                }
                if (bi.getAdjustedValue() == 0.0) {
                    continue;
                }
                String group = configOptionApplicationController.getInwardChargeTypeFinalBillGroup(type);
                String label = (group != null && !group.trim().isEmpty()) ? group.trim() : getChargeTypeLabel(type);
                totals.merge(label, printedLineAmount(bi), Double::sum);
            }
        });
        return new ArrayList<>(totals.entrySet());
    }

    /**
     * "Paid By Patient" breakdown rows for a final bill print — the
     * admission's deposits, payments and their refunds, read from the
     * admission itself. See
     * {@link InwardBeanController#fetchPatientPaymentBillsForFinalBill(PatientEncounter)}.
     */
    public List<Bill> getPatientPaymentBillsForFinalBill(Bill bill) {
        if (bill == null) {
            return new ArrayList<>();
        }
        return getInwardBean().fetchPatientPaymentBillsForFinalBill(bill.getPatientEncounter());
    }

    /**
     * Sum of prior payments/receipts recorded against this admission — the
     * Custom3 bill's "Deposit" line. Same source as the "Paid By Patient"
     * breakdown ({@link #getPatientPaymentBillsForFinalBill(Bill)}), just
     * summed instead of rendered row by row.
     */
    public double getCustom3DepositTotal(Bill bill) {
        double total = 0.0;
        for (Bill b : getPatientPaymentBillsForFinalBill(bill)) {
            total += b.getNetTotal();
        }
        return total;
    }

    public boolean isCustom2ShowAddress() {
        return custom2ShowAddress;
    }

    public void setCustom2ShowAddress(boolean custom2ShowAddress) {
        this.custom2ShowAddress = custom2ShowAddress;
    }

    public boolean isCustom2ShowNic() {
        return custom2ShowNic;
    }

    public void setCustom2ShowNic(boolean custom2ShowNic) {
        this.custom2ShowNic = custom2ShowNic;
    }

    public boolean isCustom2ShowPhone() {
        return custom2ShowPhone;
    }

    public void setCustom2ShowPhone(boolean custom2ShowPhone) {
        this.custom2ShowPhone = custom2ShowPhone;
    }

    public boolean isCustom2ShowGuardian() {
        return custom2ShowGuardian;
    }

    public void setCustom2ShowGuardian(boolean custom2ShowGuardian) {
        this.custom2ShowGuardian = custom2ShowGuardian;
    }

    public boolean isCustom2ShowCorporateSponsor() {
        return custom2ShowCorporateSponsor;
    }

    public void setCustom2ShowCorporateSponsor(boolean custom2ShowCorporateSponsor) {
        this.custom2ShowCorporateSponsor = custom2ShowCorporateSponsor;
    }

    public boolean isShowCustomBill2Format() {
        return showCustomBill2Format;
    }

    public void setShowCustomBill2Format(boolean showCustomBill2Format) {
        this.showCustomBill2Format = showCustomBill2Format;
    }

    public boolean isShowCustomBill3Format() {
        return showCustomBill3Format;
    }

    public void setShowCustomBill3Format(boolean showCustomBill3Format) {
        this.showCustomBill3Format = showCustomBill3Format;
    }

    public boolean isShowCustomBill4Format() {
        return showCustomBill4Format;
    }

    public void setShowCustomBill4Format(boolean showCustomBill4Format) {
        this.showCustomBill4Format = showCustomBill4Format;
    }

    public boolean isShowBundledCustom1Format() {
        return showBundledCustom1Format;
    }

    public void setShowBundledCustom1Format(boolean showBundledCustom1Format) {
        this.showBundledCustom1Format = showBundledCustom1Format;
    }
    // </editor-fold>


    public String navigateToAddServiceFromSurgeriesFromAdmissionProfile() {
        if (surgeryBills == null) {
            JsfUtil.addErrorMessage("No Surgeries added yet");
            return null;
        }
        if (surgeryBills.isEmpty()) {
            JsfUtil.addErrorMessage("No Surgeries added yet");
            return null;
        }
        if (surgeryBill == null) {
            surgeryBill = surgeryBills.get(0);
        }
        billBhtController.resetBillData();
        billBhtController.setBills(surgeryBills);
        billBhtController.setBatchBill(surgeryBill);
        return "/theater/inward_bill_surgery_service";
    }

    public List<PatientRoom> getPatientRooms() {
        if (!tryTablesLockForRender()) {
            // A rebuild in another tab did not finish in time: show the rooms as they are, never null.
            List<PatientRoom> rooms = patientRooms;
            return rooms != null ? rooms : new ArrayList<>();
        }
        try {
            if (patientRooms == null) {
                patientRooms = createPatientRooms();
            }
            return patientRooms;
        } finally {
            tablesLock().unlock();
        }
    }

    public void setPatientRooms(List<PatientRoom> patientRooms) {
        runUnderTablesLock(() -> this.patientRooms = patientRooms);
    }

    public List<BillFee> getDoctorAndNurseFee() {
        if (doctorAndNurseFee == null) {
            List<PatientEncounter> cpts = getInwardBean().fetchChildPatientEncounter(getPatientEncounter());
            doctorAndNurseFee = getInwardBean().createDoctorAndNurseFee(getPatientEncounter(), cpts);
        }
        return doctorAndNurseFee;
    }

    public void setDoctorAndNurseFee(List<BillFee> doctorAndNurseFee) {
        this.doctorAndNurseFee = doctorAndNurseFee;
    }

    /**
     * Technician/paramedical fees (issue #23982) — their own bucket whether or
     * not professional and assisting fees are merged, so they are in neither
     * {@link #getProfesionallFee()} nor {@link #getDoctorAndNurseFee()}.
     */
    public List<BillFee> getTechnicianFee() {
        if (technicianFee == null) {
            List<PatientEncounter> cpts = getInwardBean().fetchChildPatientEncounter(getPatientEncounter());
            technicianFee = getInwardBean().createTechnicianFee(getPatientEncounter(), cpts, estimatedBillView);
        }
        return technicianFee;
    }

    public void setTechnicianFee(List<BillFee> technicianFee) {
        this.technicianFee = technicianFee;
    }

    /**
     * Every staff fee on the admission — consultant, assistant and technician —
     * for the Professional Fees tab, which shows each fee's category per row.
     * The per-category lists stay separate because the bill totals are built
     * from them bucket by bucket.
     */
    public List<BillFee> getAllStaffFees() {
        List<BillFee> all = new ArrayList<>(getProfesionallFee());
        all.addAll(getDoctorAndNurseFee());
        all.addAll(getTechnicianFee());
        // Issue #25993: some hospitals do not want the cancellation (negative)
        // fee listed as its own row; the original fee stays, labelled cancelled.
        if (configOptionApplicationController.getBooleanValueByKey(
                "Inward Interim Bill - Hide Cancellation Rows In Professional Fees", false)) {
            all.removeIf(bf -> bf.getBill() != null && !(bf.getBill() instanceof BilledBill));
        }
        return all;
    }

    /** The label of the category a saved fee is billed under, for the Professional Fees tab. */
    public String getFeeCategoryLabel(BillFee billFee) {
        if (billFee == null) {
            return "";
        }
        return getChargeTypeLabel(professionalFeeClassificationService.chargeTypeOf(billFee));
    }

    public PriceMatrixController getPriceMatrixController() {
        return priceMatrixController;
    }

    public void setPriceMatrixController(PriceMatrixController priceMatrixController) {
        this.priceMatrixController = priceMatrixController;
    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay(new Date());
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay(new Date());
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    /**
     * Snapshot of a room's per-charge discount values for audit events
     * (#22238).
     */
    private Map<String, Object> roomDiscountAuditMap(PatientRoom pr) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (pr == null) {
            return m;
        }
        m.put("room", pr.getRoomFacilityCharge() != null ? pr.getRoomFacilityCharge().getName() : null);
        m.put("discountRoomCharge", pr.getDiscountRoomCharge());
        m.put("discountMaintainCharge", pr.getDiscountMaintainCharge());
        m.put("discountLinenCharge", pr.getDiscountLinenCharge());
        m.put("discountMedicalCareCharge", pr.getDiscountMedicalCareCharge());
        m.put("discountAdministrationCharge", pr.getDiscountAdministrationCharge());
        m.put("discountNursingCharge", pr.getDiscountNursingCharge());
        m.put("discountMoCharge", pr.getDiscountMoCharge());
        return m;
    }

    private void auditRoomDiscountChange(Map<String, Object> before, PatientRoom pr) {
        auditService.logEncounterAudit(getPatientEncounter(), "Room Discount Changed",
                before, roomDiscountAuditMap(pr), sessionController.getLoggedUser(),
                "PatientRoom", pr.getId());
    }

    public void changeDiscountListener(ChargeItemTotal cit) {
        runUnderTablesLock(() -> {
            List<ChargeItemTotal> before = chargeItemTotals == null ? new ArrayList<>() : new ArrayList<>(chargeItemTotals);
            changeDiscountListenerUnderLock(cit);
            refreshChargeTypeRows(!sameRows(before, chargeItemTotals));
        });
    }

    /** True when both lists hold the same row objects; a sort of the table does not count as a change. */
    static boolean sameRows(List<ChargeItemTotal> before, List<ChargeItemTotal> after) {
        if (after == null || before.size() != after.size()) {
            return after == null && before.isEmpty();
        }
        Set<ChargeItemTotal> rows = Collections.newSetFromMap(new IdentityHashMap<>());
        rows.addAll(before);
        return rows.containsAll(after);
    }

    /**
     * Refreshes the Charge Types table after a Type Discount change: the whole table when its rows
     * changed (VAT row added or removed, admission reloaded), else only the cells of the VAT row, so
     * that text the user types in another box stays.
     */
    private void refreshChargeTypeRows(boolean rowsChanged) {
        FacesContext context = facesContextOrNull();
        if (context == null || context.getViewRoot() == null) {
            return;
        }
        UIComponent found = ComponentTraversalUtils.firstWithId("dList", context.getViewRoot());
        if (!(found instanceof UIData)) {
            return;
        }
        UIData table = (UIData) found;
        int currentRow = table.getRowIndex();
        try {
            table.setRowIndex(-1);
            if (rowsChanged) {
                PrimeFaces.current().ajax().update(table.getClientId(context));
                return;
            }
            for (int i = 0; i < table.getRowCount(); i++) {
                table.setRowIndex(i);
                if (table.isRowAvailable()
                        && ((ChargeItemTotal) table.getRowData()).getInwardChargeType() == InwardChargeType.ComputedVAT) {
                    String row = table.getClientId(context) + ":";
                    PrimeFaces.current().ajax().update(row + "catTotal", row + "catNetTotal", row + "catAdj");
                }
            }
        } finally {
            table.setRowIndex(currentRow);
        }
    }

    private void changeDiscountListenerUnderLock(ChargeItemTotal cit) {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (refuseEditedFallbackRows()) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("chargeType", cit.getInwardChargeType());
        before.put("total", cit.getTotal());
        before.put("itemDiscount", cit.getDiscount());
        before.put("requestedChargeTypeDiscount", cit.getChargeTypeDiscount());
        if (cit.getChargeTypeDiscount() < 0) {
            cit.setChargeTypeDiscount(0);
            JsfUtil.addErrorMessage("Charge type discount cannot be negative");
        }
        double maxAllowed = cit.getTotal() - cit.getDiscount();
        if (cit.getChargeTypeDiscount() > maxAllowed) {
            cit.setChargeTypeDiscount(0);
            JsfUtil.addErrorMessage("Charge type discount cannot exceed the remaining net for this charge type");
        }
        recomputeTotals();
        rebuildCreditCompanyAllocations();

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("chargeType", cit.getInwardChargeType());
        after.put("total", cit.getTotal());
        after.put("itemDiscount", cit.getDiscount());
        after.put("appliedChargeTypeDiscount", cit.getChargeTypeDiscount());
        after.put("adjustedTotal", cit.getAdjustedTotal());
        auditService.logEncounterAudit(getPatientEncounter(), "Settlement Discount Changed",
                before, after, sessionController.getLoggedUser());
    }

    public void changeDiscountListenerPatientRoomRoomCharge(PatientRoom pR) {
        runUnderTablesLock(() -> changeDiscountListenerPatientRoomRoomChargeUnderLock(pR));
    }

    private void changeDiscountListenerPatientRoomRoomChargeUnderLock(PatientRoom pR) {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        Map<String, Object> before = roomDiscountAuditMap(getPatientRoomFacade().findWithoutCache(pR.getId()));
        getPatientRoomFacade().edit(pR);
        double disCountPercent = 0;

        //Room Charge
        if (pR.getDiscountRoomCharge() != 0 && pR.getCalculatedRoomCharge() != 0) {
            disCountPercent = (pR.getDiscountRoomCharge() * 100) / pR.getCalculatedRoomCharge();
            updatePatientRoomCharge(pR, disCountPercent);
        }

        updateRoomChargeTypeTotal();
        auditRoomDiscountChange(before, pR);

        patientRooms = getInwardBean().fetchPatientRoomAll(getPatientEncounter(), childPatientEncouters);
    }

    public void changeDiscountListenerPatientRoomMaintain(PatientRoom pR) {
        runUnderTablesLock(() -> changeDiscountListenerPatientRoomMaintainUnderLock(pR));
    }

    private void changeDiscountListenerPatientRoomMaintainUnderLock(PatientRoom pR) {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        Map<String, Object> before = roomDiscountAuditMap(getPatientRoomFacade().findWithoutCache(pR.getId()));
        getPatientRoomFacade().edit(pR);
        double disCountPercent = 0;

        //Maintain
        if (pR.getDiscountMaintainCharge() != 0 && pR.getCalculatedMaintainCharge() != 0) {
            disCountPercent = (pR.getDiscountMaintainCharge() * 100) / pR.getCalculatedMaintainCharge();
            updatePatientMaintainCharge(pR, disCountPercent);
        }

        updateRoomChargeTypeTotal();
        auditRoomDiscountChange(before, pR);

        patientRooms = getInwardBean().fetchPatientRoomAll(getPatientEncounter(), childPatientEncouters);
    }

    public void changeDiscountListenerPatientRoomLinen(PatientRoom pR) {
        runUnderTablesLock(() -> changeDiscountListenerPatientRoomLinenUnderLock(pR));
    }

    private void changeDiscountListenerPatientRoomLinenUnderLock(PatientRoom pR) {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        Map<String, Object> before = roomDiscountAuditMap(getPatientRoomFacade().findWithoutCache(pR.getId()));
        getPatientRoomFacade().edit(pR);
        double disCountPercent = 0;

        //Linen
        if (pR.getDiscountLinenCharge() != 0 && pR.getCalculatedLinenCharge() != 0) {
            disCountPercent = (pR.getDiscountLinenCharge() * 100) / pR.getCalculatedLinenCharge();
            updatePatientLinenCharge(pR, disCountPercent);
        }

        updateRoomChargeTypeTotal();
        auditRoomDiscountChange(before, pR);

        patientRooms = getInwardBean().fetchPatientRoomAll(getPatientEncounter(), childPatientEncouters);
    }

    public void changeDiscountListenerPatientRoomMedicalCare(PatientRoom pR) {
        runUnderTablesLock(() -> changeDiscountListenerPatientRoomMedicalCareUnderLock(pR));
    }

    private void changeDiscountListenerPatientRoomMedicalCareUnderLock(PatientRoom pR) {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        Map<String, Object> before = roomDiscountAuditMap(getPatientRoomFacade().findWithoutCache(pR.getId()));
        getPatientRoomFacade().edit(pR);
        double disCountPercent = 0;

        //Medical Care Charge
        if (pR.getDiscountMedicalCareCharge() != 0 && pR.getCalculatedMedicalCareCharge() != 0) {
            disCountPercent = (pR.getDiscountMedicalCareCharge() * 100) / pR.getCalculatedMedicalCareCharge();
            updatePatientMedicalCareIcuCharge(pR, disCountPercent);
        }

        updateRoomChargeTypeTotal();
        auditRoomDiscountChange(before, pR);

        patientRooms = getInwardBean().fetchPatientRoomAll(getPatientEncounter(), childPatientEncouters);
    }

    public void changeDiscountListenerPatientRoomAdministration(PatientRoom pR) {
        runUnderTablesLock(() -> changeDiscountListenerPatientRoomAdministrationUnderLock(pR));
    }

    private void changeDiscountListenerPatientRoomAdministrationUnderLock(PatientRoom pR) {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        Map<String, Object> before = roomDiscountAuditMap(getPatientRoomFacade().findWithoutCache(pR.getId()));
        getPatientRoomFacade().edit(pR);
        double disCountPercent = 0;
        //Administration Charge
        if (pR.getDiscountAdministrationCharge() != 0 && pR.getCalculatedAdministrationCharge() != 0) {
            disCountPercent = (pR.getDiscountAdministrationCharge() * 100) / pR.getCalculatedAdministrationCharge();
            updatePatientAdministrationCharge(pR, disCountPercent);
        }

        updateRoomChargeTypeTotal();
        auditRoomDiscountChange(before, pR);

        patientRooms = getInwardBean().fetchPatientRoomAll(getPatientEncounter(), childPatientEncouters);
    }

    public void changeDiscountListenerPatientRoomNursing(PatientRoom pR) {
        runUnderTablesLock(() -> changeDiscountListenerPatientRoomNursingUnderLock(pR));
    }

    private void changeDiscountListenerPatientRoomNursingUnderLock(PatientRoom pR) {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        Map<String, Object> before = roomDiscountAuditMap(getPatientRoomFacade().findWithoutCache(pR.getId()));
        getPatientRoomFacade().edit(pR);
        double disCountPercent = 0;

        //Nursing
        if (pR.getDiscountNursingCharge() != 0 && pR.getCalculatedNursingCharge() != 0) {
            disCountPercent = (pR.getDiscountNursingCharge() * 100) / pR.getCalculatedNursingCharge();
            updatePatientNursingCharge(pR, disCountPercent);
        }

        updateRoomChargeTypeTotal();
        auditRoomDiscountChange(before, pR);

        patientRooms = getInwardBean().fetchPatientRoomAll(getPatientEncounter(), childPatientEncouters);
    }

    public void changeDiscountListenerPatientRoomMo(PatientRoom pR) {
        runUnderTablesLock(() -> changeDiscountListenerPatientRoomMoUnderLock(pR));
    }

    private void changeDiscountListenerPatientRoomMoUnderLock(PatientRoom pR) {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        Map<String, Object> before = roomDiscountAuditMap(getPatientRoomFacade().findWithoutCache(pR.getId()));
        getPatientRoomFacade().edit(pR);
        double disCountPercent = 0;

        //MO
        if (pR.getDiscountMoCharge() != 0 && pR.getCalculatedMoCharge() != 0) {
            disCountPercent = (pR.getDiscountMoCharge() * 100) / pR.getCalculatedMoCharge();
            updatePatientMoCharge(pR, disCountPercent);
        }

        updateRoomChargeTypeTotal();
        auditRoomDiscountChange(before, pR);

        patientRooms = getInwardBean().fetchPatientRoomAll(getPatientEncounter(), childPatientEncouters);
    }

    private void updateRoomChargeTypeTotal() {
        runUnderTablesLock(() -> updateRoomChargeTypeTotalUnderLock());
    }

    private void updateRoomChargeTypeTotalUnderLock() {
        for (ChargeItemTotal chargeItemTotal : chargeItemTotals) {
            switch (chargeItemTotal.getInwardChargeType()) {
                case AdministrationCharge:
                    chargeItemTotal.setDiscount(getInwardBean().calPatientRoomAdminChargeDiscount(getPatientEncounter()));
                    //    chargeItemTotal.setAdjustedTotal(chargeItemTotal.getTotal());
                    break;
                case MedicalCareICU:
                    chargeItemTotal.setDiscount(getInwardBean().calPatientRoomMadicalCareChargeDiscount(getPatientEncounter()));
                    //chargeItemTotal.setAdjustedTotal(chargeItemTotal.getTotal());
                    break;
                case LinenCharges:
                    chargeItemTotal.setDiscount(getInwardBean().calPatientRoomLinenChargeDiscount(getPatientEncounter()));
                    ///   chargeItemTotal.setAdjustedTotal(chargeItemTotal.getTotal());
                    break;
                case RoomCharges:
                    chargeItemTotal.setDiscount(getInwardBean().calPatientRoomChargeDiscount(getPatientEncounter()));
                    //   chargeItemTotal.setAdjustedTotal(chargeItemTotal.getTotal());
                    break;
                case MOCharges:
                    chargeItemTotal.setDiscount(getInwardBean().calPatientMoChargeDiscount(getPatientEncounter()));
                    // chargeItemTotal.setAdjustedTotal(chargeItemTotal.getTotal());
                    break;
                case MaintainCharges:
                    chargeItemTotal.setDiscount(getInwardBean().calPatientMaintananceChargeDiscount(getPatientEncounter()));
                    ///   chargeItemTotal.setAdjustedTotal(chargeItemTotal.getTotal());
                    break;
                case NursingCharges:
                    chargeItemTotal.setDiscount(getInwardBean().calPatientNursingChargeDiscount(getPatientEncounter()));
                    //  chargeItemTotal.setAdjustedTotal(chargeItemTotal.getTotal());
                    break;
            }

        }

        recomputeTotals();
    }

    /**
     * ProfessionalCharge adjusted total as a delta off the category total: the
     * category total plus, for each fee, how far its effective adjusted value
     * ({@code feeAdjusted != 0 ? feeAdjusted : feeValue}) has moved from its
     * own feeValue. Delta-based so it never drops the service-item part
     * (service items typed ProfessionalCharge), hospital-fee-only items,
     * timed charges, or additional charges folded into the category total —
     * only ever applying the doctor-level adjustments the user actually made.
     * Static and CDI-free so it can be unit tested directly.
     */
    static double professionalAdjustedTotal(double total, List<BillFee> editableFees) {
        double delta = 0;
        if (editableFees != null) {
            for (BillFee bf : editableFees) {
                double effectiveAdjusted = bf.getFeeAdjusted() != 0 ? bf.getFeeAdjusted() : bf.getFeeValue();
                delta += effectiveAdjusted - bf.getFeeValue();
            }
        }
        return total + delta;
    }

    public void changeAdjustedProValue(BillFee billFee) {
        runUnderTablesLock(() -> changeAdjustedProValueUnderLock(billFee));
    }

    private void changeAdjustedProValueUnderLock(BillFee billFee) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        getBillFeeFacade().edit(billFee);
        refreshProfessionalChargeAdjustedTotal();
        recomputeTotals();
    }

    /**
     * Handles drag-and-drop reordering of the doctor rows in the grouped
     * Professional Fee table. The grouped list is rebuilt fresh on each render
     * (so PrimeFaces' in-place reorder would be lost); instead we take the
     * displayed order, apply the move via the event's from/to indices, and
     * write a sequential orderNo onto every underlying fee. The next render
     * re-groups ordered by orderNo, and the printed bill reproduces it via
     * &#64;OrderBy("orderNo, feeAdjusted").
     */
    public void onGroupedProfessionalFeeReorder(ReorderEvent event) {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        List<DoctorFeeGroup> groups = getGroupedProfessionalFees();
        int from = event.getFromIndex();
        int to = event.getToIndex();
        if (from < 0 || to < 0 || from >= groups.size() || to >= groups.size()) {
            return;
        }
        DoctorFeeGroup moved = groups.remove(from);
        groups.add(to, moved);

        int serial = 0;
        for (DoctorFeeGroup grp : groups) {
            for (BillFee bf : grp.getFees()) {
                bf.setOrderNo(serial++);
                getBillFeeFacade().edit(bf);
            }
        }
        JsfUtil.addSuccessMessage("Doctor order updated");
    }

    /**
     * Captures the professional fee list in its current displayed (grouped,
     * doctor-by-doctor) order into orderNo. Called when Save Provisional Bill
     * or Settle is clicked so the saved bill keeps exactly the order shown on
     * screen, which the combined-doctor print preview then reproduces via
     * &#64;OrderBy("orderNo, feeAdjusted").
     */
    private void persistGroupedProfessionalFeeOrder() {
        int serial = 0;
        for (DoctorFeeGroup grp : getGroupedProfessionalFees()) {
            for (BillFee bf : grp.getFees()) {
                bf.setOrderNo(serial++);
                getBillFeeFacade().edit(bf);
            }
        }
    }

    /**
     * Groups the professional fee list by doctor so the final bill shows a
     * single line per doctor with the combined total. Each group keeps its
     * individual fees so the breakdown popup can show how the total was
     * calculated. Only the fees that are actually billed (not cancelled, real
     * billed bill, non-zero amount) are included, matching what the per-fee
     * table displayed.
     */
    public List<DoctorFeeGroup> getGroupedProfessionalFees() {
        Map<Staff, DoctorFeeGroup> groups = new LinkedHashMap<>();
        if (profesionallFee != null) {
            for (BillFee bf : profesionallFee) {
                if (bf.getStaff() == null || bf.getBill() == null) {
                    continue;
                }
                if (bf.getBill().isCancelled() || !(bf.getBill() instanceof BilledBill)) {
                    continue;
                }
                // A free-of-charge fee (value 0) is still listed so the screen
                // matches the printed final bill (issue #24085).
                if (bf.getFeeValue() == 0 && !bf.isFreeOfCharge()) {
                    continue;
                }
                double adjusted = bf.getFeeAdjusted() != 0 ? bf.getFeeAdjusted() : bf.getFeeValue();
                DoctorFeeGroup group = groups.get(bf.getStaff());
                if (group == null) {
                    group = new DoctorFeeGroup(bf.getStaff());
                    groups.put(bf.getStaff(), group);
                }
                group.getFees().add(bf);
                group.setTotal(group.getTotal() + bf.getFeeValue());
                group.setTotalAdjusted(group.getTotalAdjusted() + adjusted);
            }
        }
        List<DoctorFeeGroup> result = new ArrayList<>(groups.values());
        // Order doctors by the smallest orderNo among their fees so a manual
        // drag-reorder (which writes orderNo) is reproduced. A stable sort keeps
        // first-appearance order when nothing has been reordered (all orderNo 0).
        result.sort(Comparator.comparingInt(grp -> {
            int min = Integer.MAX_VALUE;
            for (BillFee bf : grp.getFees()) {
                min = Math.min(min, bf.getOrderNo());
            }
            return min;
        }));
        return result;
    }

    /**
     * Applies an edited doctor-level Adjusted Value back onto that doctor's
     * individual fees, split in proportion to their current adjusted amounts so
     * the persisted bill and the printout stay consistent. The last fee absorbs
     * any rounding remainder so the parts always sum to the entered total.
     */
    public void changeGroupedAdjustedValue(DoctorFeeGroup group) {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> changeGroupedAdjustedValueUnderLock(group));
    }

    private void changeGroupedAdjustedValueUnderLock(DoctorFeeGroup group) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        if (group == null || group.getFees().isEmpty()) {
            return;
        }
        double newTotal = group.getTotalAdjusted();
        List<BillFee> fees = group.getFees();

        double oldSum = 0;
        for (BillFee bf : fees) {
            oldSum += bf.getFeeAdjusted() != 0 ? bf.getFeeAdjusted() : bf.getFeeValue();
        }

        double allocated = 0;
        for (int k = 0; k < fees.size(); k++) {
            BillFee bf = fees.get(k);
            double share;
            if (k == fees.size() - 1) {
                share = newTotal - allocated;
            } else if (oldSum != 0) {
                double base = bf.getFeeAdjusted() != 0 ? bf.getFeeAdjusted() : bf.getFeeValue();
                share = Math.round((newTotal * base / oldSum) * 100.0) / 100.0;
                allocated += share;
            } else {
                share = Math.round((newTotal / fees.size()) * 100.0) / 100.0;
                allocated += share;
            }
            bf.setFeeAdjusted(share);
            getBillFeeFacade().edit(bf);
        }

        refreshProfessionalChargeAdjustedTotal();
        recomputeTotals();
    }

    /**
     * Refreshes the ProfessionalCharge category adjusted total as a delta off
     * the category total ({@link #professionalAdjustedTotal}), using every fee
     * the user actually sees in the grouped doctor table. Delta-based — rather
     * than replacing the total outright — because the category total also
     * contains service items typed ProfessionalCharge (plus timed/additional
     * charges), which the doctor rows never cover; applying only the delta
     * from the doctor-level adjustments actually made leaves that part of the
     * total untouched. This also keeps the total consistent when the config
     * flag merges assisting fees into {@code profesionallFee}, since those are
     * included via the same grouped list.
     */
    private void refreshProfessionalChargeAdjustedTotal() {
        List<BillFee> fees = new ArrayList<>();
        for (DoctorFeeGroup g : getGroupedProfessionalFees()) {
            fees.addAll(g.getFees());
        }
        for (ChargeItemTotal chargeItemTotal : chargeItemTotals) {
            if (chargeItemTotal.getInwardChargeType() == InwardChargeType.ProfessionalCharge) {
                chargeItemTotal.setAdjustedTotal(professionalAdjustedTotal(chargeItemTotal.getTotal(), fees));
            }
        }
    }

    /**
     * Selects the doctor whose fee breakdown should be shown in the popup.
     */
    public void viewDoctorFeeBreakdown(DoctorFeeGroup group) {
        if (refuseStaleRequest()) {
            return;
        }
        selectedDoctorFeeGroup = group;
    }

    /**
     * Persists an Adjusted Value edited directly on a single fee inside the
     * breakdown popup, then refreshes the doctor's adjusted total (popup footer
     * and grouped row) and the professional charge totals.
     */
    public void changeFeeAdjustedInBreakdown(BillFee billFee) {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> changeFeeAdjustedInBreakdownUnderLock(billFee));
    }

    private void changeFeeAdjustedInBreakdownUnderLock(BillFee billFee) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        getBillFeeFacade().edit(billFee);
        if (selectedDoctorFeeGroup != null) {
            double sum = 0;
            for (BillFee bf : selectedDoctorFeeGroup.getFees()) {
                sum += bf.getFeeAdjusted() != 0 ? bf.getFeeAdjusted() : bf.getFeeValue();
            }
            selectedDoctorFeeGroup.setTotalAdjusted(sum);
        }
        refreshProfessionalChargeAdjustedTotal();
        recomputeTotals();
    }

    public DoctorFeeGroup getSelectedDoctorFeeGroup() {
        return selectedDoctorFeeGroup;
    }

    public void setSelectedDoctorFeeGroup(DoctorFeeGroup selectedDoctorFeeGroup) {
        this.selectedDoctorFeeGroup = selectedDoctorFeeGroup;
    }

    /**
     * The part of the ProfessionalCharge category total that is not listed
     * against any doctor row in {@link #getGroupedProfessionalFees()} — i.e.
     * everything charged through service items typed ProfessionalCharge
     * (whether or not they carry a Staff fee, and whether or not that fee is
     * attached to a doctor). Shown on the final bill page as a single "Other
     * Professional Charges" line under Professional Charge so the printed
     * lines always add up to the category total (issue #23723).
     */
    public double getUnattributedProfessionalChargeTotal() {
        double proTotal = 0;
        if (chargeItemTotals != null) {
            for (ChargeItemTotal cit : chargeItemTotals) {
                if (cit.getInwardChargeType() == InwardChargeType.ProfessionalCharge) {
                    proTotal = cit.getTotal();
                    break;
                }
            }
        }
        double grouped = 0;
        for (DoctorFeeGroup g : getGroupedProfessionalFees()) {
            grouped += g.getTotal();
        }
        double unattributed = proTotal - grouped;
        return unattributed < 0.005 ? 0 : unattributed;
    }

    public List<Bill> getEtuMedicineIssues() {
        if (etuMedicineIssues == null && patientEncounter != null) {
            etuMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Etu);
        }
        return etuMedicineIssues;
    }

    public void setEtuMedicineIssues(List<Bill> etuMedicineIssues) {
        this.etuMedicineIssues = etuMedicineIssues;
    }

    public List<Bill> getPharmacyMedicineIssues() {
        if (pharmacyMedicineIssues == null && patientEncounter != null) {
            pharmacyMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Pharmacy);
        }
        return pharmacyMedicineIssues;
    }

    public void setPharmacyMedicineIssues(List<Bill> pharmacyMedicineIssues) {
        this.pharmacyMedicineIssues = pharmacyMedicineIssues;
    }

    public List<Bill> getInwardMedicineIssues() {
        if (inwardMedicineIssues == null && patientEncounter != null) {
            inwardMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Inward);
        }
        return inwardMedicineIssues;
    }

    public void setInwardMedicineIssues(List<Bill> inwardMedicineIssues) {
        this.inwardMedicineIssues = inwardMedicineIssues;
    }

    public List<Bill> getTheatreMedicineIssues() {
        if (theatreMedicineIssues == null && patientEncounter != null) {
            theatreMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Theatre);
        }
        return theatreMedicineIssues;
    }

    public void setTheatreMedicineIssues(List<Bill> theatreMedicineIssues) {
        this.theatreMedicineIssues = theatreMedicineIssues;
    }

    public List<Bill> getStoreMedicineIssues() {
        if (storeMedicineIssues == null && patientEncounter != null) {
            storeMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Store);
        }
        return storeMedicineIssues;
    }

    public void setStoreMedicineIssues(List<Bill> storeMedicineIssues) {
        this.storeMedicineIssues = storeMedicineIssues;
    }

    public List<Bill> getInventryMedicineIssues() {
        if (inventryMedicineIssues == null && patientEncounter != null) {
            inventryMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Inventry);
        }
        return inventryMedicineIssues;
    }

    public void setInventryMedicineIssues(List<Bill> inventryMedicineIssues) {
        this.inventryMedicineIssues = inventryMedicineIssues;
    }

    /**
     * View model for one doctor's combined professional fee row on the final
     * bill, carrying the summed total and the individual fees behind it.
     */
    public static class DoctorFeeGroup implements Serializable {

        private static final long serialVersionUID = 1L;

        private Staff staff;
        private final List<BillFee> fees = new ArrayList<>();
        private double total;
        private double totalAdjusted;

        public DoctorFeeGroup() {
        }

        public DoctorFeeGroup(Staff staff) {
            this.staff = staff;
        }

        public Staff getStaff() {
            return staff;
        }

        public void setStaff(Staff staff) {
            this.staff = staff;
        }

        public List<BillFee> getFees() {
            return fees;
        }

        public double getTotal() {
            return total;
        }

        public void setTotal(double total) {
            this.total = total;
        }

        public double getTotalAdjusted() {
            return totalAdjusted;
        }

        public void setTotalAdjusted(double totalAdjusted) {
            this.totalAdjusted = totalAdjusted;
        }
    }

    public void changeAdjustedValueRoomCharge(PatientRoom pR) {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> changeAdjustedValueRoomChargeUnderLock(pR));
    }

    private void changeAdjustedValueRoomChargeUnderLock(PatientRoom pR) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        getPatientRoomFacade().edit(pR);
        double value = 0;
        for (ChargeItemTotal chargeItemTotal : chargeItemTotals) {
            switch (chargeItemTotal.getInwardChargeType()) {
                case RoomCharges:
                    value = getInwardBean().calPatientRoomChargeAdjusted(getPatientEncounter());
                    value += getInwardBean().calServiceBillItemsTotalByInwardChargeType(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    value += getInwardBean().caltValueFromAdditionalCharge(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    chargeItemTotal.setAdjustedTotal(value);
                    break;
            }

        }

        recomputeTotals();
    }

    public void changeAdjustedValueLinen(PatientRoom pR) {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> changeAdjustedValueLinenUnderLock(pR));
    }

    private void changeAdjustedValueLinenUnderLock(PatientRoom pR) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        getPatientRoomFacade().edit(pR);
        double value = 0;
        for (ChargeItemTotal chargeItemTotal : chargeItemTotals) {
            switch (chargeItemTotal.getInwardChargeType()) {

                case LinenCharges:
                    value = getInwardBean().calPatientRoomLinenChargeAdjusted(getPatientEncounter());
                    value += getInwardBean().calServiceBillItemsTotalByInwardChargeType(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    value += getInwardBean().caltValueFromAdditionalCharge(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    chargeItemTotal.setAdjustedTotal(value);
                    break;

            }

        }

        recomputeTotals();
    }

    public void changeAdjustedValueMedicalCare(PatientRoom pR) {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> changeAdjustedValueMedicalCareUnderLock(pR));
    }

    private void changeAdjustedValueMedicalCareUnderLock(PatientRoom pR) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        getPatientRoomFacade().edit(pR);
        double value = 0;
        for (ChargeItemTotal chargeItemTotal : chargeItemTotals) {
            switch (chargeItemTotal.getInwardChargeType()) {

                case MedicalCareICU:
                    value = getInwardBean().calPatientRoomMadicalCareAdjusted(getPatientEncounter());
                    value += getInwardBean().calServiceBillItemsTotalByInwardChargeType(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    value += getInwardBean().caltValueFromAdditionalCharge(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    chargeItemTotal.setAdjustedTotal(value);
                    break;

            }

        }

        recomputeTotals();
    }

    public void changeAdjustedValueAdministration(PatientRoom pR) {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> changeAdjustedValueAdministrationUnderLock(pR));
    }

    private void changeAdjustedValueAdministrationUnderLock(PatientRoom pR) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        getPatientRoomFacade().edit(pR);
        double value = 0;
        for (ChargeItemTotal chargeItemTotal : chargeItemTotals) {
            switch (chargeItemTotal.getInwardChargeType()) {

                case AdministrationCharge:
                    value = getInwardBean().calPatientRoomAdminAdjusted(getPatientEncounter());
                    value += getInwardBean().calServiceBillItemsTotalByInwardChargeType(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    value += getInwardBean().caltValueFromAdditionalCharge(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    chargeItemTotal.setAdjustedTotal(value);
                    break;

            }

        }

        recomputeTotals();
    }

    public void changeAdjustedValueNursing(PatientRoom pR) {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> changeAdjustedValueNursingUnderLock(pR));
    }

    private void changeAdjustedValueNursingUnderLock(PatientRoom pR) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        getPatientRoomFacade().edit(pR);
        double value = 0;
        for (ChargeItemTotal chargeItemTotal : chargeItemTotals) {
            switch (chargeItemTotal.getInwardChargeType()) {

                case NursingCharges:
                    value = getInwardBean().calPatientNursingChargeAdjusted(getPatientEncounter());
                    value += getInwardBean().calServiceBillItemsTotalByInwardChargeType(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    value += getInwardBean().caltValueFromAdditionalCharge(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    chargeItemTotal.setAdjustedTotal(value);
                    break;

            }

        }

        recomputeTotals();
    }

    public void changeAdjustedValueMo(PatientRoom pR) {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> changeAdjustedValueMoUnderLock(pR));
    }

    private void changeAdjustedValueMoUnderLock(PatientRoom pR) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        getPatientRoomFacade().edit(pR);
        double value = 0;
        for (ChargeItemTotal chargeItemTotal : chargeItemTotals) {
            switch (chargeItemTotal.getInwardChargeType()) {

                case MOCharges:
                    value = getInwardBean().calPatientMoChargeAdjusted(getPatientEncounter());
                    value += getInwardBean().calServiceBillItemsTotalByInwardChargeType(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    value += getInwardBean().caltValueFromAdditionalCharge(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    chargeItemTotal.setAdjustedTotal(value);
                    break;
            }

        }

        recomputeTotals();
    }

    public void changeAdjustedValueMaintain(PatientRoom pR) {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> changeAdjustedValueMaintainUnderLock(pR));
    }

    private void changeAdjustedValueMaintainUnderLock(PatientRoom pR) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        getPatientRoomFacade().edit(pR);
        double value = 0;
        for (ChargeItemTotal chargeItemTotal : chargeItemTotals) {
            switch (chargeItemTotal.getInwardChargeType()) {
                case MaintainCharges:
                    value = getInwardBean().calPatientMaintananceChargeAdjusted(getPatientEncounter());
                    value += getInwardBean().calServiceBillItemsTotalByInwardChargeType(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    value += getInwardBean().caltValueFromAdditionalCharge(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
                    chargeItemTotal.setAdjustedTotal(value);
                    break;
            }

        }

        recomputeTotals();
    }

    /**
     * Values looked up once per {@link #calculateDiscount()} run and reused by the
     * per-fee and per-room steps, so they are not read again for every fee (#17562).
     * All are null outside a run, when each step reads its own.
     */
    private AdmissionTypeTimeline runTimeline;
    private List<PatientRoom> runPatientRooms;
    private InwardBeanController.DiscountRunCache runDiscountCache;
    private InwardChargeTypeRunData runChargeTypeData;
    private Map<List<Object>, PriceMatrix> runMembershipMatrices;

    private AdmissionTypeTimeline timelineForRun() {
        return runTimeline != null ? runTimeline : admissionTypeHistoryService.timelineFor(getPatientEncounter());
    }

    private List<PatientRoom> patientRoomsForRun() {
        return runPatientRooms != null ? runPatientRooms
                : getInwardBean().fetchPatientRoomAll(getPatientEncounter(), childPatientEncouters);
    }

    private List<BillFee> serviceBillFeesForRun(InwardChargeType type) {
        return runChargeTypeData != null ? runChargeTypeData.serviceFees(type)
                : getInwardBean().getServiceBillFeesByInwardChargeType(type, getPatientEncounter());
    }

    private List<BillItem> serviceBillItemsForRun(InwardChargeType type) {
        return runChargeTypeData != null ? runChargeTypeData.serviceItems(type)
                : getInwardBean().getServiceBillItemByInwardChargeType(type, getPatientEncounter());
    }

    private List<Object[]> timedServiceBillItemRowsForRun(InwardChargeType type) {
        return runChargeTypeData != null ? runChargeTypeData.timedItemRows(type)
                : getInwardBean().fetchTimedServiceBillItemRows(type, getPatientEncounter());
    }

    private List<PatientItem> timedPatientItemsForRun(InwardChargeType type) {
        return runChargeTypeData != null ? runChargeTypeData.timedPatientItems(type)
                : getInwardBean().fetchTimedPatientItemByInwardChargeType(type, getPatientEncounter());
    }

    /**
     * True inside a run when the charge type has no service fee, service item,
     * timed item or timed patient item, so its discount step changes nothing
     * and is worth 0.
     */
    private boolean nothingToDiscountForRun(InwardChargeType type) {
        return runChargeTypeData != null && runChargeTypeData.isEmpty(type);
    }

    /** The inward membership-discount row for the type, looked up once per run. */
    private PriceMatrix membershipMatrixForRun(InwardChargeType type, AdmissionType admissionType) {
        PatientEncounter pe = getPatientEncounter();
        if (runMembershipMatrices == null) {
            return getPriceMatrixController().getInwardMemberDisCount(pe.getPaymentMethod(), null, pe.getCreditCompany(), type, admissionType);
        }
        List<Object> key = Arrays.<Object>asList(type, admissionType);
        if (!runMembershipMatrices.containsKey(key)) {
            runMembershipMatrices.put(key, getPriceMatrixController().getInwardMemberDisCount(pe.getPaymentMethod(), null, pe.getCreditCompany(), type, admissionType));
        }
        return runMembershipMatrices.get(key);
    }

    public void calculateDiscount() {
        runUnderTablesLock(() -> calculateDiscountUnderLock());
    }

    private void calculateDiscountUnderLock() {
        if (getPatientEncounter() != null) {
            runTimeline = admissionTypeHistoryService.timelineFor(getPatientEncounter());
            runPatientRooms = getInwardBean().fetchPatientRoomAll(getPatientEncounter(), childPatientEncouters);
            runDiscountCache = new InwardBeanController.DiscountRunCache();
            runChargeTypeData = getInwardBean().loadChargeTypeRunData(getPatientEncounter());
            runMembershipMatrices = new HashMap<>();
        }
        try {
            calculateDiscountInRun();
        } finally {
            runTimeline = null;
            runPatientRooms = null;
            runDiscountCache = null;
            runChargeTypeData = null;
            runMembershipMatrices = null;
        }
    }

    private void calculateDiscountInRun() {
        Map<InwardChargeType, Double> packageAllocations = packageAllocationsOfRows != null ? packageAllocationsOfRows
                : getPatientEncounter() != null
                ? resolvePackageChargeTypeAllocationsIfApplicable(getPatientEncounter().getInpatientPackage(), getPatientEncounter()) : new HashMap<>();
        for (ChargeItemTotal cit : chargeItemTotals) {
            double discountValue = 0;
            switch (cit.getInwardChargeType()) {
                case MaintainCharges:
                    discountValue = updatePatientMaintainCharge(cit.getInwardChargeType());
                    break;
                case MOCharges:
                    discountValue = updatePatientMoCharge(cit.getInwardChargeType());
                    break;
                case NursingCharges:
                    discountValue = updatePatientNursingCharge(cit.getInwardChargeType());
                    break;
                case RoomCharges:
                    discountValue = updatePatientRoomCharge(cit.getInwardChargeType());
                    break;
                case MedicalCareICU:
                    discountValue = updatePatientMedicalCareIcuCharge(cit.getInwardChargeType());
                    break;
                case AdministrationCharge:
                    discountValue = updatePatientAdministrationCharge(cit.getInwardChargeType());
                    break;
                case LinenCharges:
                    discountValue = updatePatientLinenCharge(cit.getInwardChargeType());
                    break;
                case OperationTheatreCharges:
                    discountValue = discountSet(cit);
                    if (getInwardBean().billTheatreTimeAsOt()) {
                        discountValue += updateTheatreRoomMembershipDiscounts();
                    }
                    break;
                case ComputedVAT:
                    // Computed by applyComputedVat() after the discounts are known;
                    // it is never discounted and never has a price-matrix row.
                    break;
                case Medicine:
                    // Discount/margin for pharmacy issues (PharmacyBhtPre) is already
                    // calculated and persisted on the BillItem/Bill at issue time.
                    // Recomputing here at final-bill time was the slow path that hung
                    // on heavy patients (Issue #20081). Skipping is safe — the totals
                    // shown in the summary panel come from chargeItemTotals which is
                    // populated separately in createChargeItemTotals().
                    // discountValue = updateIssueBillFees(cit.getInwardChargeType(), BillType.PharmacyBhtPre);
                    break;
                case GeneralIssuing:
                    // Same as Medicine above — store issues (StoreBhtPre) already have
                    // their discount/margin persisted at issue time. Skip recompute.
                    // discountValue = updateIssueBillFees(cit.getInwardChargeType(), BillType.StoreBhtPre);
                    break;
                default:
                    discountValue = discountSet(cit);
                    if (cit.getInwardChargeType() == InwardChargeType.ProfessionalCharge
                            && professionalFeeClassificationService.isSuppressed(InwardChargeType.DoctorAndNurses)) {
                        // Merged hospital: Assistant Fee services are shown on this
                        // row (issue #25031) but have no row of their own, so run the
                        // discount step that row would have run. It is a staff charge,
                        // so it clears their fee discounts and adds nothing here.
                        ChargeItemTotal assistantServices = new ChargeItemTotal();
                        assistantServices.setInwardChargeType(InwardChargeType.DoctorAndNurses);
                        discountValue += discountSet(assistantServices);
                    }
            }

            // Package-covered rows are held at the package's flat allocated
            // price (see applyPackagePricingIfApplicable()) — a price-matrix
            // discount computed against the real underlying charge must not
            // be copied onto that flat row (it would silently reduce the
            // package price at settle time). The matrix recalculation above
            // still runs and still updates the real PatientRoom/BillFee
            // discount fields; only the flat package row's own discount is
            // held at zero. chargeTypeDiscount (the manual staff adjustment)
            // is untouched either way.
            cit.setDiscount(packageAllocations.containsKey(cit.getInwardChargeType()) ? 0.0 : discountValue);
            cit.setAdjustedTotal(cit.getTotal());

        }
        // Item discounts were rewritten above; re-read the own-VAT amounts so the
        // amount left out of the VAT base is not stale (#17491).
        refreshOwnVatServiceAmounts();
    }

    /**
     * Net of the service items carrying their own VAT, per charge type, as last
     * read; the service part of each row's ownVatItemsAmount.
     */
    private Map<InwardChargeType, Double> ownVatServiceNets = new HashMap<>();

    /**
     * Re-reads the service own-VAT amounts and swaps them into each row, leaving
     * the staff-fee part of the row's amount as it is.
     */
    private void refreshOwnVatServiceAmounts() {
        if (chargeItemTotals == null || getPatientEncounter() == null) {
            return;
        }
        Map<InwardChargeType, Double> fresh = getInwardBean().calServiceBillItemsOwnVatNetByInwardChargeTypeBulk(getPatientEncounter(), childPatientEncouters);
        for (ChargeItemTotal cit : chargeItemTotals) {
            double old = ownVatServiceNets.getOrDefault(cit.getInwardChargeType(), 0.0);
            double now = fresh.getOrDefault(cit.getInwardChargeType(), 0.0);
            cit.setOwnVatItemsAmount(cit.getOwnVatItemsAmount() - old + now);
        }
        ownVatServiceNets = fresh;
    }

    /**
     * The package's price broken down per InwardChargeType, or an empty map
     * when {@code inpatientPackage} is null. Shared by
     * {@link #applyPackagePricingIfApplicable()} and {@link #calculateDiscount()}
     * so both agree on exactly which charge types the package covers.
     */
    private Map<InwardChargeType, Double> resolvePackageChargeTypeAllocationsIfApplicable(InpatientPackage inpatientPackage, PatientEncounter admission) {
        // Shared with the inward charge aggregation service (issue #24744).
        return inpatientPackagePricingService.allocationsFor(inpatientPackage, admission);
    }

    public double discountSet(ChargeItemTotal cit, double discountPercent) {
        if (discountPercent == 0 || cit.getTotal() == 0
                || cit.getInwardChargeType() == InwardChargeType.ProfessionalCharge
                || cit.getInwardChargeType() == InwardChargeType.DoctorAndNurses
                || cit.getInwardChargeType() == InwardChargeType.TechnicianAndParamedicalCharge) {

            cit.setDiscount(0);
            cit.setAdjustedTotal(cit.getTotal());
            return 0;
        }

        double dis = 0;

        dis += updateServiceBillFees(cit.getInwardChargeType(), discountPercent);
        dis += updatePatientItems(cit.getInwardChargeType(), discountPercent);

        //Unknown Total Discount
        //   dis += (getValueForDiscount(cit) * discountPercent) / 100;
        return dis;
    }

    @Inject
    MembershipSchemeController membershipSchemeController;

    /** When the room started, used to pick the admission type in force for it. */
    private static Date roomStartOf(PatientRoom room) {
        return room.getAdmittedAt() != null ? room.getAdmittedAt() : room.getCreatedAt();
    }

    /** Date the fee's bill was made, used to pick the admission type in force. */
    private static Date billDateOf(BillFee bf) {
        return bf != null && bf.getBillItem() != null && bf.getBillItem().getBill() != null
                ? bf.getBillItem().getBill().getCreatedAt() : null;
    }

    /**
     * {@link #discountSet(ChargeItemTotal)} for an admission whose type was
     * changed: each stretch of the stay is discounted under the type in force
     * then. The rule in each stretch is the one the single-type code applies.
     */
    private double discountSetByPeriods(ChargeItemTotal cit, AdmissionTypeTimeline timeline) {
        boolean staffCharge = cit.getInwardChargeType() == InwardChargeType.ProfessionalCharge
                || cit.getInwardChargeType() == InwardChargeType.DoctorAndNurses
                || cit.getInwardChargeType() == InwardChargeType.TechnicianAndParamedicalCharge;
        double dis = 0;
        if (nothingToDiscountForRun(cit.getInwardChargeType())) {
            cit.setDiscount(0);
            cit.setAdjustedTotal(cit.getTotal());
            return 0;
        }
        for (AdmissionTypeTimeline.Period period : timeline.periods()) {
            PriceMatrix pm = membershipMatrixForRun(cit.getInwardChargeType(), period.getAdmissionType());
            if (staffCharge) {
                clearServicesAndItems(cit.getInwardChargeType(), period.getFromDate(), period.getToDate());
            } else if (pm == null) {
                updatePatientItems(cit.getInwardChargeType(), 0, period.getFromDate(), period.getToDate());
                dis += reapplyInwardDiscountMatrixToServiceBillFees(cit.getInwardChargeType(), period.getFromDate(), period.getToDate());
            } else if (pm.getDiscountPercent() == 0 || cit.getTotal() == 0) {
                clearServicesAndItems(cit.getInwardChargeType(), period.getFromDate(), period.getToDate());
            } else {
                dis += updateServiceBillFees(cit.getInwardChargeType(), pm.getDiscountPercent(), period.getFromDate(), period.getToDate());
                dis += updatePatientItems(cit.getInwardChargeType(), pm.getDiscountPercent(), period.getFromDate(), period.getToDate());
            }
        }
        cit.setDiscount(dis);
        cit.setAdjustedTotal(cit.getTotal());
        return dis;
    }

    /** Removes the discounts from the services and timed items of a stretch (no matrix applies). */
    private void clearServicesAndItems(InwardChargeType type, Date from, Date to) {
        updateServiceBillFees(type, 0, from, to);
        updatePatientItems(type, 0, from, to);
    }

    public double discountSet(ChargeItemTotal cit) {
        if (nothingToDiscountForRun(cit.getInwardChargeType())) {
            // No row of this charge type to discount or clear: the steps below
            // would only look the matrix up and find nothing to change.
            cit.setDiscount(0);
            cit.setAdjustedTotal(cit.getTotal());
            return 0;
        }
        AdmissionTypeTimeline admissionTypeTimeline = timelineForRun();
        if (admissionTypeTimeline.hasHistory()) {
            return discountSetByPeriods(cit, admissionTypeTimeline);
        }
//        MembershipScheme membershipScheme = membershipSchemeController.fetchPatientMembershipScheme(getPatientEncounter().getPatient(), getSessionController().getApplicationPreference().isMembershipExpires());
        PriceMatrix pm = membershipMatrixForRun(cit.getInwardChargeType(), getPatientEncounter().getAdmissionType());
        if (pm == null || pm.getDiscountPercent() == 0 || cit.getTotal() == 0
                || cit.getInwardChargeType() == InwardChargeType.ProfessionalCharge
                || cit.getInwardChargeType() == InwardChargeType.DoctorAndNurses
                || cit.getInwardChargeType() == InwardChargeType.TechnicianAndParamedicalCharge) {

            boolean staffCharge = cit.getInwardChargeType() == InwardChargeType.ProfessionalCharge
                    || cit.getInwardChargeType() == InwardChargeType.DoctorAndNurses
                    || cit.getInwardChargeType() == InwardChargeType.TechnicianAndParamedicalCharge;
            updatePatientItemsWithOutMatrix(cit.getInwardChargeType());
            if (pm == null && !staffCharge) {
                // No membership-discount row: apply the Inward Discount Matrix
                // instead of clearing the fee discounts it set at billing time
                // (issue #24011 - clearing wiped every service discount at
                // final-bill settle). Re-applying also picks up a discount
                // scheme set on the admission after the services were billed.
                double dis = reapplyInwardDiscountMatrixToServiceBillFees(cit.getInwardChargeType());
                cit.setDiscount(dis);
                cit.setAdjustedTotal(cit.getTotal());
                return dis;
            }
            updateServiceBillFeesWithOutMatrix(cit.getInwardChargeType());
            cit.setDiscount(0);
            cit.setAdjustedTotal(cit.getTotal());
            return 0;
        }

        double dis = 0;

        dis += updateServiceBillFees(cit.getInwardChargeType(), pm.getDiscountPercent());
        dis += updatePatientItems(cit.getInwardChargeType(), pm.getDiscountPercent());

        //Unknown Total Discount
        //  dis += (getValueForDiscount(cit) * pm.getDiscountPercent()) / 100;
        return dis;
    }

    private double getValueForDiscount(ChargeItemTotal chargeItemTotal) {
        double total = chargeItemTotal.getTotal();

        double serviceValue = getInwardBean().calServiceBillItemsTotalByInwardChargeType(chargeItemTotal.getInwardChargeType(), getPatientEncounter(), childPatientEncouters);
        double patientItemTotal = getInwardBean().calTimedPatientItemByInwardChargeType(chargeItemTotal.getInwardChargeType(), getPatientEncounter());
        double outSide = getInwardBean().calOutSideBillItemsTotalByInwardChargeType(chargeItemTotal.getInwardChargeType(), getPatientEncounter());

        double value = total - (serviceValue + patientItemTotal + outSide);

        return value;
    }

    private double updateServiceBillFees(InwardChargeType inwardChargeType, double discountPercent) {
        return updateServiceBillFees(inwardChargeType, discountPercent, null, null);
    }

    /**
     * True when the date falls in the window [from, to); a null bound is open.
     * A null date counts only in a window with no end (the stretch in force now).
     * With both bounds null every date is in the window (#25814).
     */
    public static boolean inWindow(Date date, Date from, Date to) {
        if (from == null && to == null) {
            return true;
        }
        if (date == null) {
            return to == null;
        }
        return (from == null || !date.before(from)) && (to == null || date.before(to));
    }

    /** Service fees of the charge type whose bill was made in the window [from, to). */
    private double updateServiceBillFees(InwardChargeType inwardChargeType, double discountPercent, Date from, Date to) {
        double disTot = 0;
        List<BillFee> list = serviceBillFeesForRun(inwardChargeType);

        if (list == null || list.isEmpty()) {
            return disTot;
        }

        for (BillFee bf : list) {
            if (!inWindow(billDateOf(bf), from, to)) {
                continue;
            }
            double value = bf.getFeeGrossValue() + bf.getFeeMargin();
            double dis = (value * discountPercent) / 100;
            disTot += dis;
            boolean changed = Double.compare(bf.getFeeDiscount(), dis) != 0
                    || Double.compare(bf.getFeeValue(), value - dis) != 0;
            bf.setFeeDiscount(dis);
            bf.setFeeValue(value - dis);
            if (changed) {
                getBillFeeFacade().edit(bf);
            }
        }

        List<BillItem> listBillItems = serviceBillItemsForRun(inwardChargeType);

        for (BillItem b : listBillItems) {
            getBillBean().updateBillItemByBillFeeColumnsOnly(b);
        }

        return disTot;
    }

    /**
     * Re-applies the Inward Discount Matrix to every non-staff service fee of
     * this charge type on the admission (the same rule used when the service
     * was billed, InwardBeanController.applyInwardDiscountToBillFee) and
     * returns the total fee discount.
     */
    private double reapplyInwardDiscountMatrixToServiceBillFees(InwardChargeType inwardChargeType) {
        return reapplyInwardDiscountMatrixToServiceBillFees(inwardChargeType, null, null);
    }

    /**
     * As above, for the fees whose bill was made in the window [from, to). Each
     * fee is discounted under the admission type in force on its bill date.
     */
    private double reapplyInwardDiscountMatrixToServiceBillFees(InwardChargeType inwardChargeType, Date from, Date to) {
        double disTot = 0;
        List<BillFee> list = serviceBillFeesForRun(inwardChargeType);
        if (list == null || list.isEmpty()) {
            return disTot;
        }
        AdmissionTypeTimeline timeline = timelineForRun();
        for (BillFee bf : list) {
            if (!inWindow(billDateOf(bf), from, to)) {
                continue;
            }
            Item item = bf.getBillItem() != null ? bf.getBillItem().getItem() : null;
            double oldDiscount = bf.getFeeDiscount();
            double oldValue = bf.getFeeValue();
            Double oldUnitDiscount = bf.getFeeUnitDiscount();
            getInwardBean().applyInwardDiscountToBillFee(bf, item, getPatientEncounter(), timeline.typeAt(billDateOf(bf)), runDiscountCache);
            double dis = bf.getFeeDiscount();
            bf.setFeeValue(bf.getFeeGrossValue() + bf.getFeeMargin() - dis);
            boolean changed = Double.compare(oldDiscount, dis) != 0
                    || Double.compare(oldValue, bf.getFeeValue()) != 0
                    || !java.util.Objects.equals(oldUnitDiscount, bf.getFeeUnitDiscount());
            if (changed) {
                getBillFeeFacade().edit(bf);
            }
            disTot += dis;
        }
        for (BillItem b : serviceBillItemsForRun(inwardChargeType)) {
            getBillBean().updateBillItemByBillFeeColumnsOnly(b);
        }
        return disTot;
    }

    private void updateServiceBillFeesWithOutMatrix(InwardChargeType inwardChargeType) {
        getInwardBean().bulkClearServiceBillFeesWithOutMatrix(inwardChargeType, getPatientEncounter());
    }

    private double updateIssueBillFees(InwardChargeType inwardChargeType, double discountPercent, BillType billType) {
        List<BillItem> listBillItems = getInwardBean().getIssueBillItemByInwardChargeType(getPatientEncounter(), billType);

        double disTot = 0;
        if (listBillItems == null || listBillItems.isEmpty()) {
            return disTot;
        }

        for (BillItem bf : listBillItems) {
            double value = bf.getGrossValue() + bf.getMarginValue();
            double dis = (value * discountPercent) / 100;
            disTot += dis;
            bf.setDiscount(dis);
            bf.setNetValue(value - dis);
            getBillItemFacade().edit(bf);
        }

        disTot += calDiscountServicePatientItems(inwardChargeType, discountPercent);

        return disTot;
    }

    private double updatePatientItems(InwardChargeType inwardChargeType, double discountPercent) {
        return updatePatientItems(inwardChargeType, discountPercent, null, null);
    }

    /** Timed items of the charge type that started in the window [from, to). */
    private double updatePatientItems(InwardChargeType inwardChargeType, double discountPercent, Date from, Date to) {
        double disTot = updateTimedServiceBillItems(inwardChargeType, discountPercent, from, to);

        List<PatientItem> list = timedPatientItemsForRun(inwardChargeType);
        if (list == null || list.isEmpty()) {
            return disTot;
        }

        for (PatientItem bf : list) {
            if (!inWindow(bf.getFromTime() != null ? bf.getFromTime() : bf.getCreatedAt(), from, to)) {
                continue;
            }
            double value = bf.getServiceValue();
            double dis = (value * discountPercent) / 100;
            disTot += dis;
            boolean changed = Double.compare(bf.getDiscount(), dis) != 0;
            bf.setDiscount(dis);
            if (changed) {
                getPatientItemFacade().edit(bf);
            }
        }

        return disTot;
    }

    /**
     * Discounts timed services that carry their charge on a BillItem.
     * <p>
     * A timed service added from the consume page now creates its own Bill and
     * BillItem, and the inward total for it is summed from the BillItem side —
     * so the discount has to land there. It cannot go through
     * {@code updateServiceBillFees}, because a timed service has no BillFee and
     * recomputing its net value from fees would zero the charge. The matching
     * PatientItem is kept in step so the breakdown screens agree with the bill.
     */
    private double updateTimedServiceBillItems(InwardChargeType inwardChargeType, double discountPercent, Date from, Date to) {
        List<Object[]> rows = timedServiceBillItemRowsForRun(inwardChargeType);
        TimedDiscountPlan plan = planTimedServiceDiscount(rows, discountPercent, from, to);
        if (plan.ids.isEmpty()) {
            return plan.total;
        }
        getInwardBean().applyDiscountPercentToBillItems(plan.ids, discountPercent);
        for (Map.Entry<Double, List<Long>> e : plan.idsByDiscount.entrySet()) {
            getInwardBean().mirrorDiscountToPatientItems(e.getValue(), e.getKey());
        }
        return plan.total;
    }

    /** What one timed-service discount step changes: the rows, their discounts and the total. */
    static final class TimedDiscountPlan {

        final List<Long> ids = new ArrayList<>();
        final Map<Double, List<Long>> idsByDiscount = new LinkedHashMap<>();
        double total;
    }

    /**
     * Works out, from the rows (id, gross, margin, bill time) the discount of
     * each timed-service BillItem in the window [from, to): the same formula
     * and the same summing order as the old per-row loop.
     */
    static TimedDiscountPlan planTimedServiceDiscount(List<Object[]> rows, double discountPercent, Date from, Date to) {
        TimedDiscountPlan plan = new TimedDiscountPlan();
        if (rows == null) {
            return plan;
        }
        for (Object[] row : rows) {
            if (!inWindow((Date) row[3], from, to)) {
                continue;
            }
            double value = toDouble(row[1]) + toDouble(row[2]);
            double dis = (value * discountPercent) / 100;
            plan.total += dis;
            Long id = ((Number) row[0]).longValue();
            plan.ids.add(id);
            plan.idsByDiscount.computeIfAbsent(dis, k -> new ArrayList<>()).add(id);
        }
        return plan;
    }

    private static double toDouble(Object o) {
        return o == null ? 0.0 : ((Number) o).doubleValue();
    }

    private void updatePatientItemsWithOutMatrix(InwardChargeType inwardChargeType) {
        getInwardBean().bulkClearPatientItemsWithOutMatrix(inwardChargeType, getPatientEncounter());
        getInwardBean().bulkClearTimedServiceBillItemsWithOutMatrix(inwardChargeType, getPatientEncounter());
    }

    /**
     * Membership discount for theatre rooms billed under Operation Theatre
     * Charges: for each theatre room, looks up the discount under each of the
     * seven room-component types (same lookup as the per-type loops) and
     * applies it to the room's matching discount field.
     */
    private double updateTheatreRoomMembershipDiscounts() {
        List<PatientRoom> list = patientRoomsForRun();
        AdmissionTypeTimeline roomTimeline = timelineForRun();
        double disTot = 0;
        if (list == null || list.isEmpty()) {
            return disTot;
        }
        InwardChargeType[] roomTypes = {
            InwardChargeType.RoomCharges, InwardChargeType.MOCharges, InwardChargeType.NursingCharges,
            InwardChargeType.MaintainCharges, InwardChargeType.MedicalCareICU,
            InwardChargeType.AdministrationCharge, InwardChargeType.LinenCharges};
        for (PatientRoom bf : list) {
            if (!getInwardBean().isTheatreTimeAsOt(bf)) {
                continue;
            }
            for (InwardChargeType type : roomTypes) {
                PriceMatrix pm = getPriceMatrixController().getInwardMemberDisCount(
                        getPatientEncounter().getPaymentMethod(), null, getPatientEncounter().getCreditCompany(), type, roomTimeline.typeAt(roomStartOf(bf)), bf.getRoomFacilityCharge().getRoomCategory());
                if (pm == null) {
                    continue;
                }
                double percent = pm.getDiscountPercent();
                switch (type) {
                    case RoomCharges:
                        disTot += updatePatientRoomCharge(bf, percent);
                        break;
                    case MOCharges:
                        disTot += updatePatientMoCharge(bf, percent);
                        break;
                    case NursingCharges:
                        disTot += updatePatientNursingCharge(bf, percent);
                        break;
                    case MaintainCharges:
                        disTot += updatePatientMaintainCharge(bf, percent);
                        break;
                    case MedicalCareICU:
                        disTot += updatePatientMedicalCareIcuCharge(bf, percent);
                        break;
                    case AdministrationCharge:
                        disTot += updatePatientAdministrationCharge(bf, percent);
                        break;
                    case LinenCharges:
                        disTot += updatePatientLinenCharge(bf, percent);
                        break;
                    default:
                        break;
                }
            }
        }
        return disTot;
    }

    private double updatePatientRoomCharge(InwardChargeType inwardChargeType) {
        List<PatientRoom> list = patientRoomsForRun();
        AdmissionTypeTimeline roomTimeline = timelineForRun();
        double disTot = 0;
        if (list == null || list.isEmpty()) {
            return disTot;
        }

        for (PatientRoom bf : list) {
            if (getInwardBean().isTheatreTimeAsOt(bf)) {
                continue;
            }
            PriceMatrix pm = getPriceMatrixController().getInwardMemberDisCount(
                    getPatientEncounter().getPaymentMethod(), null, getPatientEncounter().getCreditCompany(), inwardChargeType, roomTimeline.typeAt(roomStartOf(bf)), bf.getRoomFacilityCharge().getRoomCategory());

            if (pm != null) {
                disTot += updatePatientRoomCharge(bf, pm.getDiscountPercent());
            }
            // No membership-discount row: keep the Inward Discount Matrix
            // discount that setPatientRoomData() has just applied per room
            // category (issue #24011). It is already netted into the room
            // line total, so nothing is added to the returned discount.
        }

        disTot += calDiscountServicePatientItems(inwardChargeType);

        return disTot;
    }

    private double updatePatientRoomCharge(PatientRoom patientRoom, double discountPercent) {

        double value = patientRoom.getCalculatedRoomCharge();
        double dis = (value * discountPercent) / 100;

        boolean changed = Double.compare(patientRoom.getDiscountRoomCharge(), dis) != 0;
        patientRoom.setDiscountRoomCharge(dis);
        //   patientRoom.setAdjustedRoomCharge(value);
        if (changed) {
            getPatientRoomFacade().edit(patientRoom);
        }

        return dis;
    }

    private double updatePatientMaintainCharge(InwardChargeType inwardChargeType) {
        List<PatientRoom> list = patientRoomsForRun();
        AdmissionTypeTimeline roomTimeline = timelineForRun();
        double disTot = 0;
        if (list == null || list.isEmpty()) {
            return disTot;
        }

        PriceMatrix pm;
        for (PatientRoom bf : list) {
            if (getInwardBean().isTheatreTimeAsOt(bf)) {
                continue;
            }
            pm = getPriceMatrixController().getInwardMemberDisCount(getPatientEncounter().getPaymentMethod(),
                    null, getPatientEncounter().getCreditCompany(), inwardChargeType, roomTimeline.typeAt(roomStartOf(bf)), bf.getRoomFacilityCharge().getRoomCategory());

            if (pm != null) {
                disTot += updatePatientMaintainCharge(bf, pm.getDiscountPercent());
            }
            // No membership-discount row: keep the Inward Discount Matrix
            // discount that setPatientRoomData() has just applied per room
            // category (issue #24011). It is already netted into the room
            // line total, so nothing is added to the returned discount.
        }

        disTot += calDiscountServicePatientItems(inwardChargeType);

        return disTot;
    }

    private double calDiscountServicePatientItems(InwardChargeType inwardChargeType) {
        AdmissionTypeTimeline admissionTypeTimeline = timelineForRun();
        if (admissionTypeTimeline.hasHistory()) {
            double dis = 0;
            for (AdmissionTypeTimeline.Period period : admissionTypeTimeline.periods()) {
                PriceMatrix periodMatrix = getPriceMatrixController().getInwardMemberDisCount(getPatientEncounter().getPaymentMethod(),
                        null, getPatientEncounter().getCreditCompany(), inwardChargeType, period.getAdmissionType());
                if (periodMatrix != null) {
                    dis += updateServiceBillFees(inwardChargeType, periodMatrix.getDiscountPercent(), period.getFromDate(), period.getToDate());
                    dis += updatePatientItems(inwardChargeType, periodMatrix.getDiscountPercent(), period.getFromDate(), period.getToDate());
                } else {
                    clearServicesAndItems(inwardChargeType, period.getFromDate(), period.getToDate());
                }
            }
            return dis;
        }
        PriceMatrix pm = getPriceMatrixController().getInwardMemberDisCount(getPatientEncounter().getPaymentMethod(),
                null, getPatientEncounter().getCreditCompany(), inwardChargeType, getPatientEncounter().getAdmissionType());
        double disTot = 0;
        if (pm != null) {
            disTot += updateServiceBillFees(inwardChargeType, pm.getDiscountPercent());
            disTot += updatePatientItems(inwardChargeType, pm.getDiscountPercent());
        } else {
            updateServiceBillFeesWithOutMatrix(inwardChargeType);
            updatePatientItemsWithOutMatrix(inwardChargeType);
        }

        return disTot;
    }

    private double calDiscountServicePatientItems(InwardChargeType inwardChargeType, double discount) {
        double disTot = 0;

        disTot += updateServiceBillFees(inwardChargeType, discount);
        disTot += updatePatientItems(inwardChargeType, discount);

        return disTot;
    }

    private double updatePatientMaintainCharge(PatientRoom patientRoom, double discountPercent) {

        double value = patientRoom.getCalculatedMaintainCharge();
        double dis = (value * discountPercent) / 100;
        boolean changed = Double.compare(patientRoom.getDiscountMaintainCharge(), dis) != 0;
        patientRoom.setDiscountMaintainCharge(dis);
        //   patientRoom.setAdjustedMaintainCharge(value);
        if (changed) {
            getPatientRoomFacade().edit(patientRoom);
        }

        return dis;
    }

    private double updatePatientMoCharge(InwardChargeType inwardChargeType) {
        List<PatientRoom> list = patientRoomsForRun();
        AdmissionTypeTimeline roomTimeline = timelineForRun();
        double disTot = 0;
        if (list == null || list.isEmpty()) {
            return disTot;
        }

        for (PatientRoom bf : list) {
            if (getInwardBean().isTheatreTimeAsOt(bf)) {
                continue;
            }
            PriceMatrix pm = getPriceMatrixController().getInwardMemberDisCount(getPatientEncounter().getPaymentMethod(),
                    null, getPatientEncounter().getCreditCompany(), inwardChargeType, roomTimeline.typeAt(roomStartOf(bf)), bf.getRoomFacilityCharge().getRoomCategory());

            if (pm != null) {
                disTot += updatePatientMoCharge(bf, pm.getDiscountPercent());
            }
            // No membership-discount row: keep the Inward Discount Matrix
            // discount that setPatientRoomData() has just applied per room
            // category (issue #24011). It is already netted into the room
            // line total, so nothing is added to the returned discount.
        }

        disTot += calDiscountServicePatientItems(inwardChargeType);

        return disTot;
    }

    private double updatePatientMoCharge(PatientRoom patientRoom, double discountPercent) {

        double value = patientRoom.getCalculatedMoCharge();
        double dis = (value * discountPercent) / 100;
        boolean changed = Double.compare(patientRoom.getDiscountMoCharge(), dis) != 0;
        patientRoom.setDiscountMoCharge(dis);
        // patientRoom.setAdjustedMoCharge(value);
        if (changed) {
            getPatientRoomFacade().edit(patientRoom);
        }

        return dis;
    }

    private double updatePatientMedicalCareIcuCharge(InwardChargeType inwardChargeType) {
        List<PatientRoom> list = patientRoomsForRun();
        AdmissionTypeTimeline roomTimeline = timelineForRun();
        double disTot = 0;
        if (list == null || list.isEmpty()) {
            return disTot;
        }

        for (PatientRoom bf : list) {
            if (getInwardBean().isTheatreTimeAsOt(bf)) {
                continue;
            }
            PriceMatrix pm = getPriceMatrixController().getInwardMemberDisCount(getPatientEncounter().getPaymentMethod(),
                    null, getPatientEncounter().getCreditCompany(), inwardChargeType, roomTimeline.typeAt(roomStartOf(bf)), bf.getRoomFacilityCharge().getRoomCategory());

            if (pm != null) {
                disTot += updatePatientMedicalCareIcuCharge(bf, pm.getDiscountPercent());
            }
            // No membership-discount row: keep the Inward Discount Matrix
            // discount that setPatientRoomData() has just applied per room
            // category (issue #24011). It is already netted into the room
            // line total, so nothing is added to the returned discount.
        }

        disTot += calDiscountServicePatientItems(inwardChargeType);

        return disTot;
    }

    private double updatePatientMedicalCareIcuCharge(PatientRoom patientRoom, double discountPercent) {

        double value = patientRoom.getCalculatedMedicalCareCharge();
        double dis = (value * discountPercent) / 100;
        boolean changed = Double.compare(patientRoom.getDiscountMedicalCareCharge(), dis) != 0;
        patientRoom.setDiscountMedicalCareCharge(dis);
        //  patientRoom.setAjdustedMedicalCareCharge(value);
        if (changed) {
            getPatientRoomFacade().edit(patientRoom);
        }

        return dis;
    }

    private double updatePatientAdministrationCharge(InwardChargeType inwardChargeType) {
        List<PatientRoom> list = patientRoomsForRun();
        AdmissionTypeTimeline roomTimeline = timelineForRun();
        double disTot = 0;
        if (list == null || list.isEmpty()) {
            return disTot;
        }

        for (PatientRoom bf : list) {
            if (getInwardBean().isTheatreTimeAsOt(bf)) {
                continue;
            }
            PriceMatrix pm = getPriceMatrixController().getInwardMemberDisCount(getPatientEncounter().getPaymentMethod(),
                    null, getPatientEncounter().getCreditCompany(), inwardChargeType, roomTimeline.typeAt(roomStartOf(bf)), bf.getRoomFacilityCharge().getRoomCategory());
            if (pm != null) {
                disTot += updatePatientAdministrationCharge(bf, pm.getDiscountPercent());
            }
            // No membership-discount row: keep the Inward Discount Matrix
            // discount that setPatientRoomData() has just applied per room
            // category (issue #24011). It is already netted into the room
            // line total, so nothing is added to the returned discount.
        }

        disTot += calDiscountServicePatientItems(inwardChargeType);

        return disTot;
    }

    private double updatePatientAdministrationCharge(PatientRoom patientRoom, Double discountPercent) {

        double value = patientRoom.getCalculatedAdministrationCharge();

        double dis = (value * discountPercent) / 100;
        boolean changed = Double.compare(patientRoom.getDiscountAdministrationCharge(), dis) != 0;
        patientRoom.setDiscountAdministrationCharge(dis);
        //  patientRoom.setAjdustedAdministrationCharge(value);
        if (changed) {
            getPatientRoomFacade().edit(patientRoom);
        }

        return dis;
    }

    private double updatePatientLinenCharge(InwardChargeType inwardChargeType) {
        List<PatientRoom> list = patientRoomsForRun();
        AdmissionTypeTimeline roomTimeline = timelineForRun();
        double disTot = 0;
        if (list == null || list.isEmpty()) {
            return disTot;
        }

        for (PatientRoom bf : list) {
            if (getInwardBean().isTheatreTimeAsOt(bf)) {
                continue;
            }
            PriceMatrix pm = getPriceMatrixController().getInwardMemberDisCount(getPatientEncounter().getPaymentMethod(),
                    null, getPatientEncounter().getCreditCompany(), inwardChargeType, roomTimeline.typeAt(roomStartOf(bf)), bf.getRoomFacilityCharge().getRoomCategory());
            if (pm != null) {
                disTot += updatePatientLinenCharge(bf, pm.getDiscountPercent());
            }
            // No membership-discount row: keep the Inward Discount Matrix
            // discount that setPatientRoomData() has just applied per room
            // category (issue #24011). It is already netted into the room
            // line total, so nothing is added to the returned discount.
        }

        disTot += calDiscountServicePatientItems(inwardChargeType);
        return disTot;

    }

    private double updatePatientLinenCharge(PatientRoom patientRoom, double discountPercent) {

        double value = patientRoom.getCalculatedLinenCharge();
        double dis = (value * discountPercent) / 100;
        boolean changed = Double.compare(patientRoom.getDiscountLinenCharge(), dis) != 0;
        patientRoom.setDiscountLinenCharge(dis);
        //    patientRoom.setAjdustedLinenCharge(value);
        if (changed) {
            getPatientRoomFacade().edit(patientRoom);
        }
        return dis;

    }

    private double updatePatientNursingCharge(InwardChargeType inwardChargeType) {
        List<PatientRoom> list = patientRoomsForRun();
        AdmissionTypeTimeline roomTimeline = timelineForRun();
        double disTot = 0;
        if (list == null || list.isEmpty()) {
            return disTot;
        }

        for (PatientRoom bf : list) {
            if (getInwardBean().isTheatreTimeAsOt(bf)) {
                continue;
            }
            PriceMatrix pm = getPriceMatrixController().getInwardMemberDisCount(getPatientEncounter().getPaymentMethod(),
                    null, getPatientEncounter().getCreditCompany(), inwardChargeType, roomTimeline.typeAt(roomStartOf(bf)), bf.getRoomFacilityCharge().getRoomCategory());

            if (pm != null) {
                disTot += updatePatientNursingCharge(bf, pm.getDiscountPercent());
            }
            // No membership-discount row: keep the Inward Discount Matrix
            // discount that setPatientRoomData() has just applied per room
            // category (issue #24011). It is already netted into the room
            // line total, so nothing is added to the returned discount.
        }

        disTot += calDiscountServicePatientItems(inwardChargeType);

        return disTot;
    }

    private double updatePatientNursingCharge(PatientRoom patientRoom, double discountPercent) {

        double value = patientRoom.getCalculatedNursingCharge();
        double dis = (value * discountPercent) / 100;
        boolean changed = Double.compare(patientRoom.getDiscountNursingCharge(), dis) != 0;
        patientRoom.setDiscountNursingCharge(dis);
        //   patientRoom.setAjdustedNursingCharge(value);
        if (changed) {
            getPatientRoomFacade().edit(patientRoom);
        }

        return dis;
    }

    private static final String TIMED_SERVICE_FINAL_BILL_MESSAGE = "A final bill is already saved for this admission,"
            + " possibly in another session. Timed services cannot be changed. Nothing was changed.";

    /**
     * Runs a timed-service change only when no final bill is saved for the
     * admission. Timed services change the charges, so they stay fixed once a
     * final bill is saved, also when it was saved from another session after
     * this page was opened (#26394). The check reads the database, and the
     * check and the change run under the final-bill lock, so a final bill
     * cannot be saved between them.
     *
     * @return false when the change was refused
     */
    private boolean changeTimedServiceUnlessFinalized(PatientItem patientItem, Runnable change) {
        // The lock and the check use the admission that owns the item (the
        // mother's for a baby's service, as her final bill covers it), not the
        // page's current admission, which another request could change.
        PatientEncounter owner = patientItem != null && patientItem.getPatientEncounter() != null
                ? patientItem.getPatientEncounter() : getPatientEncounter();
        if (owner != null && owner.getParentEncounter() != null) {
            owner = owner.getParentEncounter();
        }
        if (owner == null || owner.getId() == null) {
            change.run();
            return true;
        }
        final Long ownerId = owner.getId();
        Boolean changed = getFinalBillLockBean().withFinalBillVersionLock(owner, () -> {
            if (isFinalizedInDatabase(ownerId)) {
                return false;
            }
            change.run();
            return true;
        });
        if (!Boolean.TRUE.equals(changed)) {
            JsfUtil.addErrorMessage(TIMED_SERVICE_FINAL_BILL_MESSAGE);
            return false;
        }
        return true;
    }

    public void updatePatientItem(PatientItem patientItem) {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> updatePatientItemUnderLock(patientItem));
    }

    private void updatePatientItemUnderLock(PatientItem patientItem) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        if (!changeTimedServiceUnlessFinalized(patientItem, () -> getInwardTimedItemController().finalizeService(patientItem))) {
            return;
        }
        createPatientItems();
        if (!createChargeItemTotals()) {
            return;
        }
        recomputeTotals();

    }

    /**
     * Stops a running timed service now: records the current time as its
     * Stopped Time and re-prices it. The service stays on the bill. This is
     * what staff mean to do when a service has ended - not Delete (#23940).
     * A refused stop leaves the service, and the page, unchanged.
     */
    public void stopTimedService(PatientItem patientItem) {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> stopTimedServiceUnderLock(patientItem));
    }

    private void stopTimedServiceUnderLock(PatientItem patientItem) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        if (patientItem == null || patientItem.getToTime() != null) {
            return;
        }
        if (!changeTimedServiceUnlessFinalized(patientItem, () -> {
            patientItem.setToTime(new Date());
            getInwardTimedItemController().finalizeService(patientItem);
        })) {
            return;
        }
        createPatientItems();
        if (!createChargeItemTotals()) {
            return;
        }
        recomputeTotals();
    }

    /**
     * Deletes a timed service entered by mistake, with its charge. It then
     * drops off the list - a deleted service is not part of the bill. The
     * list is reloaded here because SurgeryBillController#removeTimeService
     * only refreshes its own list, which left the deleted row showing on
     * this page as "Deleted By" until the page was reopened (#23940).
     */
    public void deleteTimedService(PatientItem patientItem) {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> deleteTimedServiceUnderLock(patientItem));
    }

    private void deleteTimedServiceUnderLock(PatientItem patientItem) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        if (patientItem == null) {
            return;
        }
        if (!changeTimedServiceUnlessFinalized(patientItem, () -> surgeryBillController.removeTimeService(patientItem))) {
            return;
        }
        createPatientItems();
        if (!createChargeItemTotals()) {
            return;
        }
        recomputeTotals();
        if (patientItem.isRetired()) {
            JsfUtil.addSuccessMessage("Timed service deleted.");
        }
    }

    /**
     * Marks a timed service's own bill as checked from the Interim Bill, so
     * timed services can be verified where they are listed instead of only from
     * Search &rarr; Service Bill.
     * <p>
     * Deliberately the same two fields, and the same "not once the payment is
     * finalized" refusal, as {@code InwardSearch#markAsChecked()} — a timed
     * service checked here has to be indistinguishable from one checked there,
     * because the settlement gate reads {@code Bill.checkedBy} and does not care
     * which screen set it.
     */
    public void markTimedServiceAsChecked(PatientItem patientItem) {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> markTimedServiceAsCheckedUnderLock(patientItem));
    }

    private void markTimedServiceAsCheckedUnderLock(PatientItem patientItem) {
        Bill b = billOfTimedService(patientItem);
        if (b == null) {
            return;
        }
        if (b.getCheckedBy() != null) {
            JsfUtil.addErrorMessage("This timed service has already been checked.");
            return;
        }
        // A running service has no final amount yet - its charge keeps growing,
        // and the discharge closes it and reprices it (see
        // finalizeRunningTimedServices). Checking one would stamp a verification
        // on a figure the system itself is about to change, which is exactly
        // what the checked-is-frozen rule exists to prevent. Verify a finished
        // charge, not a growing one.
        if (patientItem.getToTime() == null) {
            JsfUtil.addErrorMessage("This timed service is still running. Press Stop, or enter a Stopped Time and press Update, before checking it.");
            return;
        }
        b.setCheckeAt(new Date());
        b.setCheckedBy(getSessionController().getLoggedUser());
        getBillFacade().edit(b);

        patientItems = null;
        JsfUtil.addSuccessMessage("Timed service checked.");
    }

    /**
     * Reverses {@link #markTimedServiceAsChecked}. This is what reopens a
     * checked timed service for editing — see
     * {@code InwardTimedItemController#isCheckedAndLocked} — which is why it
     * sits behind its own {@code InwardUnCheck} privilege on the page.
     */
    public void markTimedServiceAsUnChecked(PatientItem patientItem) {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> markTimedServiceAsUnCheckedUnderLock(patientItem));
    }

    private void markTimedServiceAsUnCheckedUnderLock(PatientItem patientItem) {
        Bill b = billOfTimedService(patientItem);
        if (b == null) {
            return;
        }
        if (b.getCheckedBy() == null) {
            JsfUtil.addErrorMessage("This timed service has not been checked.");
            return;
        }
        b.setCheckeAt(null);
        b.setCheckedBy(null);
        getBillFacade().edit(b);

        patientItems = null;
        JsfUtil.addSuccessMessage("Timed service unchecked.");
    }

    /**
     * The bill a timed service can be checked on, or null with the reason
     * reported to the user. Only ward timed services own a bill; a
     * surgery-added or pre-redesign one is charged through the PatientItem
     * itself and has no bill of its own for a cashier to check.
     */
    private Bill billOfTimedService(PatientItem patientItem) {
        if (patientItem == null || patientItem.getBill() == null) {
            JsfUtil.addErrorMessage("This timed service has no bill of its own and cannot be checked.");
            return null;
        }
        Bill b = patientItem.getBill();
        if (b.isRetired() || b.isCancelled()) {
            JsfUtil.addErrorMessage("This timed service's bill has been removed or cancelled.");
            return null;
        }
        if (b.getPatientEncounter() != null && b.getPatientEncounter().isPaymentFinalized()) {
            JsfUtil.addErrorMessage("Final payment has been settled for this admission. Bills can no longer be checked or unchecked.");
            return null;
        }
        return b;
    }

    /**
     * Entry point for the "Save Changes" button. If the room's current
     * admitted/discharged times overlap another (non-Guardian/Theatre) room
     * period for the same patient or bed, ask for confirmation before saving
     * instead of saving immediately.
     */
    public void checkBeforeUpdatePatientRoom(PatientRoom patientRoom) {
        if (refuseStaleRequest()) {
            return;
        }
        if (hasOverlap(patientRoom)) {
            pendingOverlapRoom = patientRoom;
            PrimeFaces.current().executeScript("PF('dlgRoomOverlapConfirm').show();");
            return;
        }
        updatePatientRoom(patientRoom);
    }

    public void confirmUpdatePatientRoomWithOverlap() {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> confirmUpdatePatientRoomWithOverlapUnderLock());
    }

    private void confirmUpdatePatientRoomWithOverlapUnderLock() {
        updatePatientRoom(pendingOverlapRoom);
        pendingOverlapRoom = null;
    }

    public PatientRoom getPendingOverlapRoom() {
        return pendingOverlapRoom;
    }

    public String getPendingOverlapDescription() {
        return getOverlapDescription(pendingOverlapRoom);
    }

    /**
     * The other non-Guardian/Theatre room stay(s) for the same patient
     * encounter or same bed (RoomFacilityCharge) whose admitted/discharged time
     * range overlaps this room's. Returned (rather than just a count) so
     * callers can report exactly which room(s) are the conflict instead of a
     * generic "overlap detected" message.
     */
    public List<PatientRoom> getOverlappingRooms(PatientRoom patientRoom) {
        if (patientRoom == null || patientRoom.getAdmittedAt() == null || patientRoom.getPatientEncounter() == null) {
            return new ArrayList<>();
        }
        // A retired stay is a room record that was withdrawn - it never occupied the
        // bed, so it can neither have nor cause a conflict. The JPQL below already
        // keeps retired rows out of the candidate side; this guards the subject side,
        // which a caller can still reach with a stale in-memory row (Issue #23641).
        if (patientRoom.isRetired()) {
            return new ArrayList<>();
        }
        if (patientRoom.getDischargedAt() != null && patientRoom.getDischargedAt().before(patientRoom.getAdmittedAt())) {
            return new ArrayList<>();
        }
        if (patientRoom instanceof GuardianRoom || patientRoom instanceof TheatreRoom) {
            return new ArrayList<>();
        }
        StringBuilder jpql = new StringBuilder();
        jpql.append("SELECT pr2 FROM PatientRoom pr2 WHERE pr2.retired = false ");
        jpql.append("AND TYPE(pr2) != :guardianClass AND TYPE(pr2) != :theatreClass ");
        Map<String, Object> params = new HashMap<>();
        params.put("guardianClass", GuardianRoom.class);
        params.put("theatreClass", TheatreRoom.class);
        if (patientRoom.getId() != null) {
            jpql.append("AND pr2.id != :excludeId ");
            params.put("excludeId", patientRoom.getId());
        }
        if (patientRoom.getRoomFacilityCharge() != null) {
            jpql.append("AND (pr2.patientEncounter = :pe OR pr2.roomFacilityCharge = :rfc) ");
            params.put("rfc", patientRoom.getRoomFacilityCharge());
        } else {
            jpql.append("AND pr2.patientEncounter = :pe ");
        }
        params.put("pe", patientRoom.getPatientEncounter());
        if (patientRoom.getDischargedAt() != null) {
            jpql.append("AND pr2.admittedAt < :to ");
            params.put("to", patientRoom.getDischargedAt());
        }
        jpql.append("AND (pr2.dischargedAt IS NULL OR pr2.dischargedAt > :from)");
        params.put("from", patientRoom.getAdmittedAt());
        // TemporalType.TIMESTAMP is required: the 2-arg findByJpql overload binds
        // every Date with TemporalType.DATE, truncating admittedAt/dischargedAt to
        // midnight, so two stays merely sharing a calendar day were reported as
        // overlapping even when the times did not actually conflict.
        List<PatientRoom> overlaps = getPatientRoomFacade().findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
        if (overlaps == null) {
            return new ArrayList<>();
        }
        // Re-assert every condition in memory. The query already applies them, but
        // repeating the rule here keeps it enforced when a row arrives from a stale
        // persistence context, and makes it unit testable without a database.
        List<PatientRoom> conflicts = new ArrayList<>();
        for (PatientRoom candidate : overlaps) {
            if (isOverlapConflict(patientRoom, candidate)) {
                conflicts.add(candidate);
            }
        }
        return conflicts;
    }

    /**
     * True when {@code candidate} is a genuine room-time conflict for
     * {@code subject}: both are live (non-retired) ward stays, they belong either to
     * the same encounter or to the same bed, and their occupied time ranges
     * intersect. Mirrors the predicate in {@link #getOverlappingRooms(PatientRoom)}
     * exactly. Static and facade-free so the rules - above all "a retired stay never
     * counts, on either side" - are unit testable without a database (Issue #23641).
     */
    static boolean isOverlapConflict(PatientRoom subject, PatientRoom candidate) {
        if (subject == null || candidate == null || subject == candidate) {
            return false;
        }
        if (subject.getId() != null && subject.getId().equals(candidate.getId())) {
            return false;
        }
        if (subject.isRetired() || candidate.isRetired()) {
            return false;
        }
        if (isGuardianOrTheatreRoom(subject) || isGuardianOrTheatreRoom(candidate)) {
            return false;
        }
        Date from = subject.getAdmittedAt();
        Date to = subject.getDischargedAt();
        if (from == null || candidate.getAdmittedAt() == null) {
            return false;
        }
        if (to != null && to.before(from)) {
            return false;
        }
        if (!isSameEncounter(subject, candidate) && !isSameBed(subject, candidate)) {
            return false;
        }
        if (to != null && !candidate.getAdmittedAt().before(to)) {
            return false;
        }
        return candidate.getDischargedAt() == null || candidate.getDischargedAt().after(from);
    }

    private static boolean isGuardianOrTheatreRoom(PatientRoom patientRoom) {
        return patientRoom instanceof GuardianRoom || patientRoom instanceof TheatreRoom;
    }

    private static boolean isSameEncounter(PatientRoom a, PatientRoom b) {
        return a.getPatientEncounter() != null
                && b.getPatientEncounter() != null
                && a.getPatientEncounter().equals(b.getPatientEncounter());
    }

    private static boolean isSameBed(PatientRoom a, PatientRoom b) {
        return a.getRoomFacilityCharge() != null
                && b.getRoomFacilityCharge() != null
                && a.getRoomFacilityCharge().equals(b.getRoomFacilityCharge());
    }

    /**
     * True when this room's admitted/discharged time range overlaps another
     * non-Guardian/Theatre room period for the same patient encounter or the
     * same bed (RoomFacilityCharge). Used both to gate the save confirmation
     * and to render a persistent warning on the room row.
     */
    public boolean hasOverlap(PatientRoom patientRoom) {
        return !overlappingRoomsForRequest(patientRoom).isEmpty();
    }

    /**
     * {@link #getOverlappingRooms(PatientRoom)} memoised for one Render Response
     * pass (Issue #22430). The room-details page asks for the same room's
     * overlaps from the header, the row tag and its tooltip, so without this the
     * same query runs several times per row. Kept in the request (FacesContext
     * attributes), never in this session-scoped bean, and used only while
     * rendering: action-phase checks (e.g. the save confirmation) always query.
     */
    private List<PatientRoom> overlappingRoomsForRequest(PatientRoom patientRoom) {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (patientRoom == null || fc == null || fc.getCurrentPhaseId() != PhaseId.RENDER_RESPONSE) {
            return getOverlappingRooms(patientRoom);
        }
        @SuppressWarnings("unchecked")
        Map<PatientRoom, List<PatientRoom>> memo = (Map<PatientRoom, List<PatientRoom>>) fc.getAttributes()
                .computeIfAbsent(OVERLAP_MEMO_KEY, k -> new IdentityHashMap<PatientRoom, List<PatientRoom>>());
        return memo.computeIfAbsent(patientRoom, this::getOverlappingRooms);
    }

    private static final String OVERLAP_MEMO_KEY = BhtSummeryController.class.getName() + ".overlapsByRoom";

    /**
     * Human-readable summary of which specific room(s) this room's time range
     * conflicts with, e.g. "Room 412 (Active)". Used by the row-level "Overlap"
     * tag and the save confirmation dialog so a conflict can be identified and
     * resolved instead of showing a generic warning that stays stuck when there
     * are 3+ open (non-discharged) room stays.
     */
    public String getOverlapDescription(PatientRoom patientRoom) {
        return describeOverlaps(patientRoom, overlappingRoomsForRequest(patientRoom), resolveStayWindowPattern());
    }

    /**
     * The date/time pattern the row's own Admitted At / Discharged At pickers are
     * rendered with. The conflict description sits beside those fields and is read
     * against them, so a different format there would have staff comparing
     * "19:19" with "07:19 PM" on the one screen meant to resolve the conflict.
     */
    private String resolveStayWindowPattern() {
        if (sessionController != null && sessionController.getApplicationPreference() != null) {
            return sessionController.getApplicationPreference().getShortDateTimeFormat();
        }
        return DEFAULT_STAY_WINDOW_PATTERN;
    }

    /**
     * Formats the conflicts found for {@code subject}. A conflict on the same
     * encounter needs only the room name - the user can see the other row on the
     * same screen. A conflict with a DIFFERENT patient is named in full, because
     * the room name alone renders as "Room 90 overlaps with Room 90", which reads
     * as a false alarm and gives ward staff nothing to act on: the bed is held by
     * someone else and they cannot tell who from this page (Issue #23641).
     */
    static String describeOverlaps(PatientRoom subject, List<PatientRoom> overlaps, String dateTimePattern) {
        if (overlaps == null || overlaps.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("Overlaps with ");
        for (int i = 0; i < overlaps.size(); i++) {
            if (i > 0) {
                sb.append("; ");
            }
            sb.append(describeOverlap(subject, overlaps.get(i), dateTimePattern));
        }
        return sb.toString();
    }

    private static String describeOverlap(PatientRoom subject, PatientRoom other, String dateTimePattern) {
        String roomName = other.getRoomFacilityCharge() != null && other.getRoomFacilityCharge().getName() != null
                ? other.getRoomFacilityCharge().getName() : "an unnamed room";
        if (subject != null && isSameEncounter(subject, other)) {
            return roomName + (other.getDischargedAt() == null ? " (Active)" : " (Left)");
        }
        StringBuilder sb = new StringBuilder(roomName);
        sb.append(" - held by ").append(bhtLabelOf(other));
        String patientName = patientNameOf(other);
        if (patientName != null && !patientName.trim().isEmpty()) {
            sb.append(" (").append(patientName.trim()).append(")");
        }
        sb.append(", ").append(stayWindowOf(other, dateTimePattern));
        return sb.toString();
    }

    private static String bhtLabelOf(PatientRoom patientRoom) {
        PatientEncounter pe = patientRoom.getPatientEncounter();
        String bhtNo = pe != null ? pe.getBhtNo() : null;
        return bhtNo == null || bhtNo.trim().isEmpty() ? "another patient" : bhtNo.trim();
    }

    /**
     * The conflicting patient's name. Ward staff already see the occupant of every
     * bed - BHT number and patient name - on the Room Occupancy screen, so naming
     * them here discloses nothing that page does not.
     */
    private static String patientNameOf(PatientRoom patientRoom) {
        PatientEncounter pe = patientRoom.getPatientEncounter();
        if (pe == null || pe.getPatient() == null || pe.getPatient().getPerson() == null) {
            return null;
        }
        return pe.getPatient().getPerson().getName();
    }

    /**
     * Locale.ENGLISH rather than the JVM default: the rest of this UI is English,
     * and a default-locale month name would make the rendered text depend on the
     * server's locale (and make any assertion on it environment-dependent).
     */
    private static String stayWindowOf(PatientRoom patientRoom, String dateTimePattern) {
        String pattern = dateTimePattern == null || dateTimePattern.trim().isEmpty()
                ? DEFAULT_STAY_WINDOW_PATTERN : dateTimePattern;
        SimpleDateFormat formatter;
        try {
            formatter = new SimpleDateFormat(pattern, Locale.ENGLISH);
        } catch (IllegalArgumentException e) {
            // A malformed preference must not take the whole room table down.
            formatter = new SimpleDateFormat(DEFAULT_STAY_WINDOW_PATTERN, Locale.ENGLISH);
        }
        String from = patientRoom.getAdmittedAt() == null ? "unknown" : formatter.format(patientRoom.getAdmittedAt());
        String to = patientRoom.getDischargedAt() == null ? "still in room" : formatter.format(patientRoom.getDischargedAt());
        return from + " to " + to;
    }

    public boolean isAnyRoomOverlapping() {
        if (patientRooms == null) {
            return false;
        }
        for (PatientRoom pr : patientRooms) {
            if (pr == null || pr.isRetired()) {
                continue;
            }
            if (hasOverlap(pr)) {
                return true;
            }
        }
        return false;
    }

    /** Entry for the estimate page, which posts the page admission id: full guard, then the update. */
    public void updatePatientRoomFromEstimate(PatientRoom patientRoom) {
        if (refuseStaleRequest()) {
            return;
        }
        updatePatientRoom(patientRoom);
    }

    /** Full guard: every page that calls this posts the page admission id (room details, estimate). */
    public void updatePatientRoom(PatientRoom patientRoom) {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> updatePatientRoomUnderLock(patientRoom));
    }

    private void updatePatientRoomUnderLock(PatientRoom patientRoom) {
        if (refuseRoomStepAfterFinalBill("change the room")) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        if (patientRoom == null) {
            return;
        }

        List<PatientRoom> rooms = patientRooms;
        if (rooms != null) {
            if (rooms.size() > 1) {
                int currentRoomIndex = rooms.indexOf(patientRoom);
                if (currentRoomIndex > 0) {
                    PatientRoom previousRoom = rooms.get(currentRoomIndex - 1);

                    if (patientRoom.getAdmittedAt() != null && previousRoom.getDischargedAt() != null) {
                        if (patientRoom.getAdmittedAt().before(previousRoom.getDischargedAt())) {
                            JsfUtil.addErrorMessage("Admitted time must be after the discharge time of the previous room.");
                            return;
                        }
                    }
                }
            }
        }

        // If validation passes, save the room (edit or create)
        if (patientRoom.getId() != null) {
            getPatientRoomFacade().edit(patientRoom);
        } else {
            getPatientRoomFacade().create(patientRoom);
        }

        invalidateUnifiedGanttBarsCache();

        // Refresh the tables or any other necessary actions after saving
        createTables();
    }

    public void updateChargesForRoom(PatientRoom pr) {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> updateChargesForRoomUnderLock(pr));
    }

    private void updateChargesForRoomUnderLock(PatientRoom pr) {
        if (refuseRoomStepAfterFinalBill("change the room charges")) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        if (pr == null || pr.getRoomFacilityCharge() == null) {
            JsfUtil.addErrorMessage("Room facility charge not set");
            return;
        }
        RoomFacilityCharge rfc = pr.getRoomFacilityCharge();
        pr.setCurrentRoomCharge(rfc.getRoomCharge() != null ? rfc.getRoomCharge() : 0.0);
        pr.setCurrentMaintananceCharge(rfc.getMaintananceCharge() != null ? rfc.getMaintananceCharge() : 0.0);
        pr.setCurrentNursingCharge(rfc.getNursingCharge() != null ? rfc.getNursingCharge() : 0.0);
        pr.setCurrentMoCharge(rfc.getMoCharge() != null ? rfc.getMoCharge() : 0.0);
        pr.setCurrentMoChargeForAfterDuration(rfc.getMoChargeForAfterDuration() != null ? rfc.getMoChargeForAfterDuration() : 0.0);
        pr.setCurrentLinenCharge(rfc.getLinenCharge() != null ? rfc.getLinenCharge() : 0.0);
        pr.setCurrentAdministrationCharge(rfc.getAdminstrationCharge());
        pr.setCurrentMedicalCareCharge(rfc.getMedicalCareCharge());
        getPatientRoomFacade().edit(pr);
        getInwardBean().snapshotTimedItems(pr, rfc);
        patientRooms = null;
        createTables();
    }

    public void updatePrintingPatientRoom(PatientRoom patientRoom) {
        runUnderTablesLock(() -> updatePrintingPatientRoomUnderLock(patientRoom));
    }

    private void updatePrintingPatientRoomUnderLock(PatientRoom patientRoom) {
        if (patientRoom.getId() != null) {
            getPatientRoomFacade().edit(patientRoom);
        } else {
            getPatientRoomFacade().create(patientRoom);
        }

        patientRoom.setCurrentRoomCharge(patientRoom.getRoomFacilityCharge().getRoomCharge());
        calCulateRoomCharge(patientRoom);

        updatePaitentRoomAdjustedTotal();
    }

    private void updatePaitentRoomAdjustedTotal() {
        for (ChargeItemTotal cit : chargeItemTotals) {
            if (cit.getInwardChargeType() == InwardChargeType.RoomCharges) {
                double dbl = 0;
                for (PatientRoom pr : cit.getPatientRooms()) {
                    if (pr.getReferencePatientRoom() != null) {
                        dbl += pr.getReferencePatientRoom().getCalculatedRoomCharge();
                    }
                }
                cit.setAdjustedTotal(dbl);
            }
        }
    }

    private void calCulateRoomCharge(PatientRoom p) {
        double charge;
        //    System.err.println("1 " + p.getRoomFacilityCharge());
        //   System.err.println("2 " + p.getCurrentRoomCharge());
        if (p.getRoomFacilityCharge() == null || p.getCurrentRoomCharge() == 0) {
            return;
        }

        TimedItemFee timedFee = p.getRoomFacilityCharge().getTimedItemFee();
        double roomCharge = p.getCurrentRoomCharge();

        charge = roomCharge * getInwardBean().calCount(timedFee, p.getAdmittedAt(), p.getDischargedAt());

        p.setCalculatedRoomCharge(charge);
    }

    private boolean checkDischargeTime() {
        if (getPatientEncounter() == null) {
            return true;
        }

        if (getPatientEncounter().getDateOfAdmission() == null) {
            return true;
        }

        if (date == null) {
            return true;
        }

        if (getPatientEncounter().getDateOfAdmission().after(date)) {
            JsfUtil.addErrorMessage("Check Discharge Time should be after Admitted Time");
            return true;
        }

        // Whether room charges apply is judged by the type in force at the discharge time (#25814).
        AdmissionType typeAtDischarge = admissionTypeHistoryService.typeAt(getPatientEncounter(), date);
        if (typeAtDischarge != null
                && typeAtDischarge.isRoomChargesAllowed()) {
            boolean nursingDischargeRequired = configOptionApplicationController.getBooleanValueByKey(
                    "Inward Administrative Discharge - Require Nursing Discharge", true);
            if (nursingDischargeRequired && !getPatientEncounter().isNursingDischarged()) {
                JsfUtil.addErrorMessage("Nursing discharge must be completed before the bill can be settled.");
                return true;
            }
            Date nursingDt = getPatientEncounter().getNursingDischargeDateTime();
            if (nursingDt != null && date.before(nursingDt)) {
                JsfUtil.addErrorMessage("Discharge time must be on or after the nursing discharge time.");
                return true;
            }
            Date roomDt = getPatientEncounter().getRoomDischargeDateTime();
            if (roomDt != null && date.before(roomDt)) {
                JsfUtil.addErrorMessage("Discharge time must be on or after the room discharge time.");
                return true;
            }
        }

        return false;

    }

    public void checkDate() {
        runUnderTablesLock(() -> checkDateUnderLock());
    }

    private void checkDateUnderLock() {
        if (checkDischargeTime()) {
            return;
        }

        makeNull();
        createTables();
    }

    private List<BillItem> billItems;

    @Inject
    BillBeanController billBean;

    public BillBeanController getBillBean() {
        return billBean;
    }

    public void setBillBean(BillBeanController billBean) {
        this.billBean = billBean;
    }

    private void updatePaymentBillList() {
        for (Bill bill : getPaymentBill()) {
            //getBillBean().updateInwardDipositList(getCurrent().getPatientEncounter(), b);
            if (getCurrent().getPatientEncounter() != null && bill != null) {
                if (getCurrent().getPatientEncounter().isPaymentFinalized() && getCurrent().getPatientEncounter().getFinalBill() != null) {
                    bill.setForwardReferenceBill(getCurrent().getPatientEncounter().getFinalBill());
                    getBillFacade().edit(bill);
                    if (!getCurrent().getPatientEncounter().getFinalBill().getBackwardReferenceBills().contains(bill)) {
                        getCurrent().getPatientEncounter().getFinalBill().getBackwardReferenceBills().add(bill);
                    }
                    getBillFacade().edit(patientEncounter.getFinalBill());
                }
            }
        }
    }

    public void settleOriginalBill() {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> settleOriginalBillUnderLock());
    }

    private void settleOriginalBillUnderLock() {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (refuseEditedFallbackRows()) {
            return;
        }
        if (errorCheck()) {
            return;
        }

        saveOriginalBill();
        saveOriginalBillItem();

        JsfUtil.addSuccessMessage("Original Bill Saved");

    }

    /**
     * Guarantees the INWARD_ORIGINAL_FINAL_BILL snapshot exists before a final
     * or provisional bill is written against it.
     * <p>
     * It is created only here, at settle / provisional save time (since #25822; the
     * settle path calls this under the final-bill lock). Before that,
     * {@code settleOriginalBill()} created it while navigating in
     * ({@link #toSettle()} / {@link #createNewVersionFromBill(Bill)}), gated by the
     * full settlement {@link #errorCheck()}, so it could be missing on a page the
     * cashier can still settle from, and every page open in another session saved
     * one more. The reproducible case is a new final bill version
     * on a Credit admission: {@link #createNewVersionFromBill(Bill)} seeds the
     * allocation split from the source bill, but a payment or discount recorded
     * since then has already moved the live net due, so
     * {@link #checkCreditAllocationTotal()} rejects the seeded split and the
     * original bill is never written. The cashier corrects the split on screen,
     * errorCheck() then passes on Save Final Bill — and the settle path
     * dereferenced a null originalBill (NPE at
     * {@code originalBill.setDiscount(...)}).
     * <p>
     * Creating it here instead of failing means the snapshot is written at
     * settle time with the same values the final bill is settled on.
     */
    private void ensureOriginalBillSaved() {
        if (originalBill != null && originalBill.getId() != null) {
            return;
        }
        saveOriginalBill();
        saveOriginalBillItem();
    }

    public void createTempBill() {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> createTempBillUnderLock());
    }

    private void createTempBillUnderLock() {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (refuseEditedFallbackRows()) {
            return;
        }
        // Capture the current grouped (doctor-by-doctor) professional fee order so the
        // Temporary Bill preview shows the combined doctor list with the latest adjusted
        // values, in the same order shown on screen.
        persistGroupedProfessionalFeeOrder();
        tempBill = null;
        recomputeTotals();
        saveTempBill();
        saveTempBillItem();
    }

    public void saveProvisionalBill() {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> saveProvisionalBillUnderLock());
    }

    private void saveProvisionalBillUnderLock() {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (refuseEditedFallbackRows()) {
            return;
        }
        // A bill-level discount typed but not yet blurred is already bound; apply it to the VAT first.
        recalculateAfterBillLevelDiscountChange();
        if (errorCheck() || discountCommentMissing("saving") || lineDiscountCommentMissing("saving")) {
            return;
        }

        ensureOriginalBillSaved();

        originalBill.setDiscount(discount);
        originalBill.setNetTotal(originalBill.getGrantTotal() - discount);
        getBillFacade().edit(originalBill);

        saveBill();
        getCurrent().setBillTypeAtomic(BillTypeAtomic.INWARD_PROVISIONAL_BILL);
        getCurrent().setBillType(BillType.InwardProvisionalBill);
        getCurrent().setBackwardReferenceBill(originalBill);
        getBillFacade().edit(getCurrent());
        saveBillItem();
        JsfUtil.addSuccessMessage("Provisional Bill Saved");
        showOrginalBill = false;
        printPreview = true;
        originalBill = null;
    }

    /**
     * A business error (an {@code @ApplicationException}) keeps its own message;
     * any other failure gets one general message and no partial data.
     */
    private String finalBillSaveFailureMessage(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t.getClass().isAnnotationPresent(javax.ejb.ApplicationException.class)
                    && t.getMessage() != null && !t.getMessage().trim().isEmpty()) {
                return t.getMessage();
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return "Final bill was not saved. Please try again.";
    }

    /** Counts Saves of a final bill that reached commit on this page; read and written under the admission lock. */
    private int committedFinalBillSaves;

    public void settle() {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> settleUnderLock());
    }

    private void settleUnderLock() {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (refuseEditedFallbackRows()) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        // Same rule as Create Final Bill: after a reload the discharge can be cancelled (#26394).
        if (getPatientEncounter() != null && !getPatientEncounter().isDischarged()) {
            JsfUtil.addErrorMessage(" Please Discharge This Patient ");
            return;
        }
        // A bill-level discount typed but not yet blurred is already bound; apply it to the VAT first.
        recalculateAfterBillLevelDiscountChange();
        if (errorCheck() || discountCommentMissing("settling") || lineDiscountCommentMissing("settling")) {
            return;
        }
        if (companyShareBelowPaid()) {
            return;
        }

        persistGroupedProfessionalFeeOrder();

        // Checked, saved and confirmed under one lock, so a double submit cannot
        // get past errorCheck() twice (issue #24966). A saved current means the
        // same session has already submitted this bill; saving it again would
        // double its bill items, and a new version skips the finalized check.
        // Confirmed here (not in the shared saveBill()) because saveBill() is also called by
        // saveProvisionalBill() for a bill that is about to become BillType.InwardProvisionalBill,
        // not a final bill — flipping confirmedFinalBill there would wrongly unconfirm the real
        // confirmed version on every provisional save.
        // Everything this save writes (original bill, final bill, its bill items and
        // fees, credit company commitment bills, the admission's final-bill fields)
        // runs in this ONE locked transaction (#17562). Before, only the bills were
        // inside it; each bill item was saved in its own transaction after it, so a
        // failure part-way left a final bill with some or no items. The bill number
        // counters still commit in their own transactions before the bill is written,
        // so a rolled-back save can leave a gap in the numbers but never a duplicate.
        // The transaction commits before the lock is released (FinalBillLockBean).
        FinalBillSaveRollbackState rollbackState = new FinalBillSaveRollbackState(getCurrent(), getPatientEncounter(), originalBill);
        boolean saved;
        final boolean[] interimDiscountStale = {false};
        try {
            saved = getFinalBillLockBean().withFinalBillVersionLock(getPatientEncounter(), () -> {
                rollbackState.markLocked(committedFinalBillSaves);
                if (getCurrent().getId() != null || (!creatingNewVersion && isFinalizedInDatabase())) {
                    return false;
                }
                // A discount saved at the Interim Bill in another session after this page was
                // opened is not on this page, so the bill would miss it: refuse and ask for a reload.
                if (interimDiscountChangedElsewhere()) {
                    interimDiscountStale[0] = true;
                    return false;
                }
                // The original bill is saved under the same lock, after the check, so a
                // refused concurrent settle does not leave a second original bill (#25822).
                ensureOriginalBillSaved();
                originalBill.setDiscount(discount);
                originalBill.setNetTotal(originalBill.getGrantTotal() - discount);
                getBillFacade().edit(originalBill);
                saveBill();
                getCurrent().setConfirmedFinalBill(true);
                getBillFacade().edit(getCurrent());

                saveBillItem();

                if (getPatientEncounter().getPaymentMethod() == PaymentMethod.Credit) {
                    for (CreditCompanyAllocation alloc : creditCompanyAllocations) {
                        if (alloc.getAllocatedAmount() > 0) {
                            saveCCBillForAllocation(getPatientEncounter(), alloc);
                        }
                    }
                }

                // The last write of this bill: every edit(getCurrent()) re-saves the
                // session's confirmed flag, so a later one could undo the unconfirming
                // done by a concurrent save of another version.
                getCurrent().setReferenceBill(originalBill);
                // The bill was only persisted (IDENTITY id): flush so it has its id before the
                // unconfirm query binds it (#26767).
                getBillFacade().flush();
                getInwardBean().unconfirmOtherFinalBills(getPatientEncounter(), getCurrent());
                getBillFacade().edit(getCurrent());

                // After the commitment bills exist and this bill is the encounter's final
                // bill, so creditUsedAmount is taken from the cashier's allocation.
                saveFinalBillOnAdmission(getCurrent());
                // Counted before the commit, which still runs under the lock. This Save's
                // own restore, if the commit fails, must not see its own count as another Save's.
                committedFinalBillSaves++;
                rollbackState.markLocked(committedFinalBillSaves);
                return true;
            });
        } catch (RuntimeException e) {
            // The locked transaction rolled back: the final bill it created is gone, and so
            // is an original bill it created. Put the page back as it was, including an
            // original bill that existed before Save, so the next Settle starts clean.
            // The restore runs under the admission lock again, and is skipped when a
            // concurrent Save on this page committed meanwhile: that Save's page state
            // (bill id, items, admission fields) must not be undone.
            try {
                getFinalBillLockBean().withFinalBillVersionLock(getPatientEncounter(), () -> {
                    if (rollbackState.restoreUnlessSuperseded(committedFinalBillSaves)) {
                        originalBill = rollbackState.getOriginalBillBeforeSave();
                    }
                });
            } catch (RuntimeException restoreFailure) {
                e.addSuppressed(restoreFailure);
            }
            java.util.logging.Logger.getLogger(BhtSummeryController.class.getName())
                    .log(java.util.logging.Level.SEVERE, "Save Final Bill rolled back", e);
            JsfUtil.addErrorMessage(finalBillSaveFailureMessage(e));
            return;
        }
        if (!saved) {
            if (interimDiscountStale[0]) {
                JsfUtil.addErrorMessage(INTERIM_DISCOUNT_CHANGED_MESSAGE);
                return;
            }
            JsfUtil.addErrorMessage(getCurrent().getId() != null ? "This Final Bill is already saved" : PAYMENT_FINALIZED_MESSAGE);
            return;
        }

        // The paid and settled figures use the same recount as every later payment,
        // refund and receipt (#26152). It runs in its own locked transaction after the
        // settlement above has committed, so a failed recount cannot roll the settlement
        // back; the next payment, receipt or admin reset recounts it again.
        recountSettledFinalBillSafely();

        updatePaymentBillList();

        Map<String, Object> settlementState = new LinkedHashMap<>();
        settlementState.put("finalBillId", getCurrent().getId());
        settlementState.put("grantTotal", getCurrent().getGrantTotal());
        settlementState.put("discount", getCurrent().getDiscount());
        settlementState.put("netTotal", getCurrent().getNetTotal());
        settlementState.put("itemDiscountTotal", itemDiscountTotal);
        settlementState.put("chargeTypeDiscountTotal", chargeTypeDiscountTotal);
        settlementState.put("billLevelDiscount", billLevelDiscount);
        if (chargeItemTotals != null) {
            for (ChargeItemTotal cit : chargeItemTotals) {
                if (cit.getDiscount() != 0) {
                    settlementState.put("itemDiscount_" + cit.getInwardChargeType(), cit.getDiscount());
                }
                if (cit.getChargeTypeDiscount() != 0) {
                    settlementState.put("chargeTypeDiscount_" + cit.getInwardChargeType(), cit.getChargeTypeDiscount());
                }
            }
        }
        auditService.logEncounterAudit(getPatientEncounter(), "Final Bill Settled",
                null, settlementState, sessionController.getLoggedUser(),
                "Bill", getCurrent().getId());
        notificationController.createInwardFinalBillNotification(getCurrent(), "FinalBillCreated");

        JsfUtil.addSuccessMessage("Bill Saved");

        showOrginalBill = false;
        printPreview = true;
        originalBill = null;
        creatingNewVersion = false;
        // No-op here (current is a bill just settled by this call, so it is
        // never approved yet), but called unconditionally for the same
        // reason InwardSearch's navigation methods call its equivalent
        // unconditionally: it is the chokepoint that puts inward_bill_final
        // into print-preview mode, so it must keep the cache correct for
        // every future caller of this method too (issue #23848 finding I8).
        refreshFinalBillPdfSnapshot();
    }

    /**
     * Navigate to the appropriate payment collection page after the final bill
     * is settled. For Cash/Card/Cheque patients this goes to the standard
     * inward payment page; for Credit patients who have a patient co-payment
     * portion it goes to the dedicated co-payment page.
     */
    public String navigateToCollectPayment() {
        if (refuseStaleRequest()) {
            return "";
        }
        if (patientEncounter == null) {
            JsfUtil.addErrorMessage("No patient encounter selected");
            return "";
        }
        inwardPaymentController.makeNull();
        inwardPaymentController.getCurrent().setPatientEncounter(patientEncounter);
        inwardPaymentController.bhtListener();
        if (patientEncounter.getPaymentMethod() == PaymentMethod.Credit) {
            return "/credit/inward_patient_copay_payment?faces-redirect=true";
        }
        financialTransactionController.findNonClosedShiftStartFundBillIsAvailable();
        if (financialTransactionController.getNonClosedShiftStartFundBill() == null) {
            JsfUtil.addStartShiftFirstMessageForRedirect();
            return "/cashier/index?faces-redirect=true";
        }
        return "/inward/inward_bill_payment?faces-redirect=true";
    }

    public String settleProvisionalBill(Bill b) {
        return underTablesLock(() -> settleProvisionalBillUnderLock(b));
    }

    private String settleProvisionalBillUnderLock(Bill b) {

        if (b == null) {
            JsfUtil.addErrorMessage("Error : Bill Not Found!");
            return "";
        }

        if (b.getDiscount() > 0
                && (b.getDiscountCommentText() == null || b.getDiscountCommentText().isEmpty())
                && configOptionApplicationController.getBooleanValueByKey("Inward Final Bill - Discount Comment Required", false)) {
            JsfUtil.addErrorMessage("Please enter a Discount Comment (reason or approver) before settling a bill with a discount.");
            return "";
        }

        if (refuseEditedFallbackRows()) {
            return "";
        }

        setPatientEncounter(b.getPatientEncounter());
        Long settleEncounterId = patientEncounter == null ? null : patientEncounter.getId();

        // The refusal checks come first: a refused settle writes nothing. The rows and totals
        // are rebuilt for this admission on every settle, because the bean can hold another
        // admission's cached rows even when its admission id is the same (#27115). The
        // rebuild runs in the same per-admission lock as the conversion, after the
        // finalized check. The saved bill amounts come from the provisional bill itself.
        int outcome = getFinalBillLockBean().withFinalBillVersionLock(getPatientEncounter(), () -> {
            if (isFinalizedInDatabase()) {
                return SETTLE_FINALIZED;
            }
            if (!recalculateTables() || !isStillOnEncounter(settleEncounterId, "settleProvisionalBill")) {
                return SETTLE_ADMISSION_CHANGED;
            }
            return convertProvisionalToFinalBill(b) ? SETTLE_DONE : SETTLE_FINALIZED;
        });
        if (outcome == SETTLE_ADMISSION_CHANGED) {
            JsfUtil.addErrorMessage(ADMISSION_CHANGED_MESSAGE);
            return "";
        }
        if (outcome != SETTLE_DONE) {
            JsfUtil.addErrorMessage(PAYMENT_FINALIZED_MESSAGE);
            return "";
        }
        recountSettledFinalBillSafely();

        updatePaymentBillList();
        JsfUtil.addSuccessMessage("Bill Saved");

        showOrginalBill = false;
        printPreview = true;
        originalBill = null;

        refreshFinalBillPdfSnapshot();
        return withAdmissionId("inward_bill_final?faces-redirect=true");
    }

    /**
     * Links the saved final bill to the admission. The fields are set on the
     * page's copy (so the page and a rollback restore see them) and saved on a
     * fresh copy read from the database, never on the page's copy: that copy can
     * be older than the database (room, discharge or credit company changed in
     * another session) and merging it wrote those old values back (#26394).
     * Call under the final-bill lock, inside its transaction.
     */
    private void saveFinalBillOnAdmission(Bill finalBill) {
        PatientEncounter page = getPatientEncounter();
        page.setFinalBill(finalBill);
        page.setGrantTotal(finalBill.getGrantTotal());
        page.setDiscount(finalBill.getDiscount());
        page.setNetTotal(finalBill.getNetTotal());
        page.setPaymentFinalized(true);

        PatientEncounter fresh = getPatientEncounterFacade().findWithoutCache(page.getId());
        if (fresh == null) {
            throw new IllegalStateException("Admission " + page.getId() + " was not found while saving its final bill");
        }
        fresh.setFinalBill(finalBill);
        fresh.setGrantTotal(finalBill.getGrantTotal());
        fresh.setDiscount(finalBill.getDiscount());
        fresh.setNetTotal(finalBill.getNetTotal());
        fresh.setPaymentFinalized(true);
        getPatientEncounterFacade().edit(fresh);
        if (fresh.getPaymentMethod() == PaymentMethod.Credit) {
            getInwardBean().updateCreditDetail(fresh, finalBill.getNetTotal());
            page.setCreditUsedAmount(fresh.getCreditUsedAmount());
        }
    }

    /**
     * Must run under the final bill version lock, so that the check and the
     * confirmation cannot interleave with another final bill save.
     */
    private boolean convertProvisionalToFinalBill(Bill b) {
        if (isFinalizedInDatabase()) {
            return false;
        }

        originalBill = b.getBackwardReferenceBill();
        originalBill.setDiscount(b.getDiscount());
        originalBill.setNetTotal(originalBill.getGrantTotal() - b.getDiscount());
        getBillFacade().edit(originalBill);

//        current = new BilledBill();
//        getCurrent().copy(b);
//        getCurrent().copyValue(b);
//        getCurrent().setBillTypeAtomic(BillTypeAtomic.INWARD_FINAL_BILL);
//        getCurrent().setBillType(BillType.InwardFinalBill);
//        getBillFacade().create(getCurrent());
//        
//        for (BillItem bi : b.getBillItems()) {
//            BillItem bin = new BillItem();
//            bin.copy(bi);
//            bin.setBill(getCurrent());
//            getBillItemFacade().create(bin);
//            if (!bi.getProFees().isEmpty() || bi.getProFees() != null) {
//                for (BillFee bf : bi.getProFees()) {
//                    BillFee nbf = new BillFee();
//                    nbf.copy(bf);
//                    nbf.setBill(getCurrent());
//                    nbf.setBillItem(bin);
//                    billFeeFacade.create(nbf);
//                }
//            }
//            if(bi.getBillFees() != null || !bi.getBillFees().isEmpty()){
//                for(BillFee bf : bi.getBillFees()){
//                    BillFee nbf = new BillFee();
//                    nbf.copy(bf);
//                    nbf.setBill(getCurrent());
//                    nbf.setBillItem(bin);
//                    billFeeFacade.create(nbf);
//                }
//            }
//        }
        setCurrent(b);
        getCurrent().setBillTypeAtomic(BillTypeAtomic.INWARD_FINAL_BILL);
        getCurrent().setBillType(BillType.InwardFinalBill);

        getBillFacade().edit(current);

        if (getPatientEncounter().getPaymentMethod() == PaymentMethod.Credit) {
            createCreditBillForCreditCompany(getPatientEncounter(), getCurrent().getNetTotal());
        }

        getCurrent().setConfirmedFinalBill(true);
        getInwardBean().unconfirmOtherFinalBills(getPatientEncounter(), getCurrent());

        // After this bill is the encounter's final bill, so creditUsedAmount is
        // taken from its own commitment bills, not the previous version's.
        saveFinalBillOnAdmission(getCurrent());
        getCurrent().setReferenceBill(originalBill);
        getBillFacade().edit(getCurrent());
        return true;
    }

    /**
     * Recounts the paid figures of the final bill just saved (#26152), in its own
     * transaction under the per-admission lock, after the save has committed, so a
     * failed recount cannot undo it; the next payment, receipt or admin reset
     * recounts it again. The bill is reloaded inside the lock and only that fresh
     * copy is saved, so a stale session copy never writes back a confirmed flag
     * another session has changed since; the page copy only gets the figures.
     */
    private void recountSettledFinalBillSafely() {
        Bill shown = getCurrent();
        if (shown == null || shown.getId() == null) {
            return;
        }
        try {
            getFinalBillLockBean().withFinalBillVersionLock(getPatientEncounter(), () -> {
                Bill fresh = getBillFacade().findWithoutCache(shown.getId());
                if (fresh == null) {
                    return null;
                }
                getInwardBean().recountFinalBillPaid(fresh);
                getBillFacade().edit(fresh);
                // The new commitments start at the settle share; post final payments lower them (#26159).
                getInwardBean().recountCreditCompanyShares(fresh);
                shown.setPaidAmount(fresh.getPaidAmount());
                shown.setBalance(fresh.getBalance());
                shown.setSettledAmountByPatient(fresh.getSettledAmountByPatient());
                shown.setSettledAmountBySponsor(fresh.getSettledAmountBySponsor());
                return null;
            });
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(BhtSummeryController.class.getName())
                    .log(java.util.logging.Level.WARNING, "Paid recount of a saved final bill failed", e);
        }
    }

    /**
     * Starts a brand-new final bill version for the same admission, seeded from
     * {@code sourceBill}'s discount and credit-company allocations, but
     * recomputing all live charge tables fresh (the source bill's exact
     * BillItems are not frozen/replayed).
     */
    public String createNewVersionFromBill(Bill sourceBill) {
        return underTablesLock(() -> createNewVersionFromBillUnderLock(sourceBill));
    }

    private String createNewVersionFromBillUnderLock(Bill sourceBill) {
        if (refuseEditedFallbackRows()) {
            return null;
        }
        creatingNewVersion = true;
        setPatientEncounter(sourceBill.getPatientEncounter());
        Long startedEncounterId = patientEncounter == null ? null : patientEncounter.getId();

        if (!createTablesChecked(startedEncounterId)) {
            creatingNewVersion = false;
            JsfUtil.addErrorMessage(ADMISSION_CHANGED_MESSAGE);
            return null;
        }
        calculateDiscount();
        recomputeTotals();

        if (sourceBill.getBillFinanceDetails() != null
                && sourceBill.getBillFinanceDetails().getBillDiscount() != null
                && sourceBill.getBillFinanceDetails().getBillDiscount().doubleValue() != 0) {
            billLevelDiscount = sourceBill.getBillFinanceDetails().getBillDiscount().doubleValue();
            // Recompute discount/due for the restored bill-level discount, mirroring
            // listnerDiscontAmmountChanged() — done manually (not via that listener)
            // because creditCompanyAllocations isn't seeded yet at this point and the
            // listener would rebuild it from live data before rebuildAllocationsFromSourceBill runs.
            // The bill-level discount also changes the VAT, so recompute the totals.
            recalculateAfterBillLevelDiscountChange();
        }
        discountComment = sourceBill.getDiscountCommentText();

        creditCompanyAllocations = rebuildAllocationsFromSourceBill(sourceBill);

        // As in toSettle(): the original bill is saved at settle time, not here (#25822).
        originalBill = null;
        errorCheck();

        getCurrent().setPreviousVersion(sourceBill);

        refreshFinalBillPdfSnapshot();
        return withAdmissionId("inward_bill_final?faces-redirect=true");
    }

    /**
     * Rebuilds the on-screen credit-company allocation split from the CC
     * commitment bills recorded against {@code sourceBill}, so a new version
     * starts from the same split rather than forcing the cashier to re-allocate
     * from scratch.
     * <p>
     * {@code settle()} only persists a CC bill for allocations {@code > 0}, so a
     * company that was allocated 0.00 in the source bill has no CC bill to read
     * back here. Every company still on the encounter (from
     * {@link #fillCreditCompaniesByPatient}) is therefore always given a row —
     * defaulting to 0.00 when no CC bill is found — the same way
     * {@link #populateCreditCompanyAllocations()} always shows every company on
     * the normal settle flow. Without this, a zero-allocated company would
     * silently disappear from every subsequent version and could never be
     * re-allocated to.
     */
    private List<CreditCompanyAllocation> rebuildAllocationsFromSourceBill(Bill sourceBill) {
        List<CreditCompanyAllocation> allocations = new ArrayList<>();
        String jpql = "select b from Bill b where b.referenceBill = :sourceBill and b.billTypeAtomic = :atomic and b.cancelled = false";
        Map<String, Object> params = new HashMap<>();
        params.put("sourceBill", sourceBill);
        params.put("atomic", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        List<Bill> ccBills = getBillFacade().findByJpql(jpql, params);

        Map<Institution, Double> allocatedByCompany = new LinkedHashMap<>();
        if (ccBills != null) {
            for (Bill ccBill : ccBills) {
                // Sum rather than overwrite: normally one CC bill per institution, but
                // duplicate EncounterCreditCompany registrations for the same institution
                // are possible via older data paths (e.g. AdmissionController), which
                // would otherwise silently drop all but the last bill's amount here.
                // The share fixed at settle (total), not the netTotal a post final payment may have
                // lowered (#26159); the new version's own recount lowers it again.
                allocatedByCompany.merge(ccBill.getCreditCompany(),
                        ccBill.getTotal() > 0 ? ccBill.getTotal() : ccBill.getNetTotal(), Double::sum);
            }
        }

        double allocatedSoFar = 0.0;
        List<EncounterCreditCompany> eccs = fillCreditCompaniesByPatient(sourceBill.getPatientEncounter());
        if (eccs != null && !eccs.isEmpty()) {
            eccs.sort(Comparator.comparing(
                    ecc -> ecc.getInstitution() != null ? ecc.getInstitution().getName() : "",
                    Comparator.nullsLast(Comparator.naturalOrder())));
            for (EncounterCreditCompany ecc : eccs) {
                Double amount = allocatedByCompany.remove(ecc.getInstitution());
                double allocated = amount != null ? amount : 0.0;
                allocations.add(new CreditCompanyAllocation(ecc, allocated));
                allocatedSoFar += allocated;
            }
        }
        // Any CC bill for a company no longer in the encounter's active list (e.g.
        // retired since the source bill was settled) still keeps its allocated
        // amount visible instead of silently dropping it.
        for (Map.Entry<Institution, Double> leftover : allocatedByCompany.entrySet()) {
            allocations.add(new CreditCompanyAllocation(leftover.getKey(), leftover.getValue()));
            allocatedSoFar += leftover.getValue();
        }

        double newLiveNetDue = Math.max(0.0, (grantTotal - discount) - paidByPatient - paidByCompany);
        double patientPortion = Math.max(0.0, newLiveNetDue - allocatedSoFar);
        allocations.add(new CreditCompanyAllocation(patientPortion, true));

        return allocations;
    }

    public void createCreditBillForCreditCompany(PatientEncounter patientEncounter, Double netTotal) {
        runUnderTablesLock(() -> createCreditBillForCreditCompanyUnderLock(patientEncounter, netTotal));
    }

    private void createCreditBillForCreditCompanyUnderLock(PatientEncounter patientEncounter, Double netTotal) {
        recomputeTotals();
        Double due = netTotal - (paidByCompany + paidByPatient);
        List<EncounterCreditCompany> encounterCreditCompanys = fillCreditCompaniesByPatient(patientEncounter);
        for (int i = 0; i < encounterCreditCompanys.size(); i++) {
            EncounterCreditCompany ecc = encounterCreditCompanys.get(i);
            if (due > 0) {
                boolean isLastCompany = i == encounterCreditCompanys.size() - 1;
                // Credit limit is a guide for splitting across multiple companies, not a
                // hard cap: the last company (or the only one, the common case) always
                // takes whatever due remains rather than leaving it unallocated.
                double cap = (!isLastCompany && ecc.getCreditLimit() > 0) ? ecc.getCreditLimit() : due;
                if (due > cap) {
                    saveCreditBillForCreditCompany(patientEncounter, ecc, cap);
                    due = due - cap;
                } else {
                    saveCreditBillForCreditCompany(patientEncounter, ecc, due);
                    due = due - due;
                }
            }
        }
        JsfUtil.addSuccessMessage("Credit Bill Successfully Created.");
    }

    public List<EncounterCreditCompany> fillCreditCompaniesByPatient(PatientEncounter patientEncounter) {
        List<EncounterCreditCompany> encounterCreditCompanys = new ArrayList<>();
        // Ordered by id so callers see the companies in registration order rather
        // than whatever order the database happens to return. id is used instead
        // of createdAt because it is monotonic and never null - ordering on a
        // nullable createdAt would sort legacy rows with no timestamp to the front.
        String sql = "select ecc from EncounterCreditCompany ecc"
                + "  where ecc.retired=false "
                + " and ecc.patientEncounter=:pEnc "
                + " order by ecc.id ";
        HashMap hm = new HashMap();
        hm.put("pEnc", patientEncounter);
        encounterCreditCompanys = encounterCreditCompanyFacade.findByJpql(sql, hm);
        return encounterCreditCompanys;
    }

    /**
     * Payment Type line on the final bill print. For a credit admission it
     * shows the credit company names; for any other admission it shows the
     * payment method label. Returns an empty string when the bill has no
     * admission or no payment method, which the template uses to hide the line.
     */
    public String findThePaymentTypeForFinalBillPrint(Bill bill) {
        if (bill == null
                || bill.getPatientEncounter() == null
                || bill.getPatientEncounter().getPaymentMethod() == null) {
            return "";
        }

        PaymentMethod paymentMethod = bill.getPatientEncounter().getPaymentMethod();
        if (paymentMethod == PaymentMethod.Credit) {
            return creditCompanyNamesForPrint(bill);
        }
        return paymentMethod.getLabel();
    }

    /**
     * Comma-separated names of every credit company registered against the
     * bill's admission, for printing on a final bill.
     *
     * An admission can carry several sponsors - they live in the
     * EncounterCreditCompany collection, not in the single
     * Bill.creditCompany / PatientEncounter.creditCompany field, which only
     * ever holds one of them. Print templates that read the scalar therefore
     * show one sponsor and silently drop the rest.
     *
     * Duplicate registrations for the same institution are possible through
     * older data paths (see rebuildAllocationsFromSourceBill), so names are
     * de-duplicated here rather than printed twice.
     *
     * Falls back to the bill's own credit company when the admission has no
     * EncounterCreditCompany rows at all, so older admissions keep printing
     * the sponsor they always did. Returns an empty string when there is no
     * sponsor, which the template uses to hide the whole line.
     */
    public String creditCompanyNamesForPrint(Bill bill) {
        if (bill == null) {
            return "";
        }
        LinkedHashSet<String> names = new LinkedHashSet<>();
        if (bill.getPatientEncounter() != null) {
            List<EncounterCreditCompany> eccs = fillCreditCompaniesByPatient(bill.getPatientEncounter());
            if (eccs != null) {
                for (EncounterCreditCompany ecc : eccs) {
                    if (ecc.getInstitution() != null && ecc.getInstitution().getName() != null
                            && !ecc.getInstitution().getName().trim().isEmpty()) {
                        names.add(ecc.getInstitution().getName().trim());
                    }
                }
            }
        }
        if (names.isEmpty() && bill.getCreditCompany() != null && bill.getCreditCompany().getName() != null) {
            names.add(bill.getCreditCompany().getName().trim());
        }
        return String.join(", ", names);
    }

    private static final String CB4_HOSPITAL_CHARGES_ONLY_KEY = "Inward Final Bill - Custom Bill 4 - Calculate Totals And Due From Hospital Charges On Copies Without Professional Fees";

    /**
     * "Due from" rows printed on Custom Bill 4. On a copy without professional
     * fees with the option on, a list holding only the patient row is dropped:
     * that row is the whole-bill due, and the copy prints its own Due Amount
     * line instead. Lists with a credit company row are not changed (#26243).
     */
    public List<CreditCompanyAllocation> copyDueBreakdown(Bill bill, boolean showProfessional) {
        List<CreditCompanyAllocation> breakdown = creditCompanyDueBreakdownForPrint(bill);
        if (showProfessional || !configOptionApplicationController.getBooleanValueByKey(CB4_HOSPITAL_CHARGES_ONLY_KEY, false)) {
            return breakdown;
        }
        for (CreditCompanyAllocation row : breakdown) {
            if (!row.isPatientPortion()) {
                return breakdown;
            }
        }
        return new ArrayList<>();
    }

    /** With the option on, a final bill prints each line after its Type Discount. Off by default. */
    private boolean isPrintLinePricesAfterTypeDiscount() {
        return configOptionApplicationController.getBooleanValueByKey(InwardFinalBillPrintAmounts.OPTION_KEY, false);
    }

    /** The price a final bill print shows for one charge line. */
    public double printedLineAmount(BillItem line) {
        if (line == null) {
            return 0.0;
        }
        return isPrintLinePricesAfterTypeDiscount() ? InwardFinalBillPrintAmounts.lineAmount(line) : line.getAdjustedValue();
    }

    /** The Type Discounts already taken off the printed lines; 0 with the option off. */
    public double printedLineDiscountTotal(Bill bill) {
        return isPrintLinePricesAfterTypeDiscount() ? InwardFinalBillPrintAmounts.lineDiscountTotal(bill) : 0.0;
    }

    /** A saved total or discount of the bill, less the Type Discounts already taken off the printed lines. */
    public double printedBillAmount(Bill bill, double savedAmount) {
        return InwardFinalBillPrintAmounts.lessLineDiscounts(savedAmount, printedLineDiscountTotal(bill));
    }

    /**
     * Total for a final bill copy printed without professional fees. With the
     * option off this is the saved hospital fee. With it on, the saved charge
     * lines other than professional charges are added up, which is the same
     * definition as the hospital fee and keeps the cents (#26243).
     */
    public double copyHospitalChargesTotal(Bill bill) {
        if (bill == null) {
            return 0.0;
        }
        if (!configOptionApplicationController.getBooleanValueByKey(CB4_HOSPITAL_CHARGES_ONLY_KEY, false)
                || bill.getBillItems() == null || bill.getBillItems().isEmpty()) {
            return bill.getHospitalFee();
        }
        double total = 0.0;
        for (BillItem bi : bill.getBillItems()) {
            if (!bi.isRetired() && bi.getInwardChargeType() != InwardChargeType.ProfessionalCharge) {
                total += bi.getGrossValue();
            }
        }
        return Math.round(total * 100.0) / 100.0;
    }

    /**
     * Due Amount printed on Custom Bill 4. It is the due of the whole bill,
     * except on a copy without professional fees with the option on: there it is
     * the net total of that copy less everything paid, and may be negative.
     */
    public double copyDueAmount(Bill bill, boolean showProfessional) {
        if (bill == null) {
            return 0.0;
        }
        if (showProfessional || !configOptionApplicationController.getBooleanValueByKey(CB4_HOSPITAL_CHARGES_ONLY_KEY, false)) {
            return bill.getNetTotal() - bill.getPaidAmount();
        }
        double due = copyHospitalChargesTotal(bill) - bill.getDiscount() - bill.getPaidAmount();
        return Math.round(due * 100.0) / 100.0;
    }

    /**
     * Per-credit-company + patient due breakdown for Custom Bill 3. Only rows
     * with a due greater than zero are included.
     *
     * Each company's due reuses the same settlement-aware calculation as the
     * Inward Credit Company Debtor Report (committed amount minus actual
     * settlement BillItems, not the possibly-stale paidAmount field).
     *
     * The patient's due is deliberately NOT taken from
     * {@link InwardPaymentController#calculateFinalBillDue}, which bases the
     * patient's portion on PatientEncounter.creditUsedAmount - an aggregate
     * cap capped at the encounter's own overall credit limit. That limit can
     * be lower than the sum of what was actually committed to individual
     * companies at settlement (each company has its own separate limit), in
     * which case using it here would make the printed company + patient due
     * lines add up to more than the bill's own net total. Instead the
     * patient's portion is computed as whatever of the net total was not
     * committed to any company bill - guaranteeing the breakdown always
     * reconciles with the bill total.
     */
    public List<CreditCompanyAllocation> creditCompanyDueBreakdownForPrint(Bill bill) {
        List<CreditCompanyAllocation> breakdown = new ArrayList<>();
        if (bill == null) {
            return breakdown;
        }
        String sql = "Select b from Bill b where b.retired=false "
                + "and (b.cancelled=false or b.cancelled is null) "
                + "and b.billTypeAtomic=:bta and b.referenceBill=:ref";
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        hm.put("ref", bill);
        List<Bill> commitmentBills = getBillFacade().findByJpql(sql, hm);
        List<BillTypeAtomic> settlementTypes =
                BillTypeAtomic.findByCountedServiceType(CountedServiceType.CREDIT_SETTLE_BY_COMPANY);
        double totalCommitted = 0.0;
        for (Bill cb : commitmentBills) {
            totalCommitted += cb.getNetTotal();
            String settledSql = "Select sum(bi.netValue) from BillItem bi where bi.retired=false "
                    + "and bi.referenceBill=:bill and bi.bill.billTypeAtomic in :types";
            HashMap<String, Object> sp = new HashMap<>();
            sp.put("bill", cb);
            sp.put("types", settlementTypes);
            double settled = getBillItemFacade().findDoubleByJpql(settledSql, sp);
            double due = cb.getNetTotal() - settled;
            if (due > 0.01) {
                breakdown.add(new CreditCompanyAllocation(cb.getCreditCompany(), due));
            }
        }
        PatientEncounter pe = bill.getPatientEncounter();
        double patientPortion = Math.max(0.0, bill.getNetTotal() - totalCommitted);
        double paidByPatient = pe == null ? 0.0
                : getInwardBean().getPaidValue(pe) + inwardPaymentController.getPostFinalPaymentTotal(pe);
        double patientDue = Math.max(0.0, patientPortion - paidByPatient);
        if (patientDue > 0.01) {
            breakdown.add(new CreditCompanyAllocation(patientDue, true));
        }
        return breakdown;
    }

    public void saveCreditBillForCreditCompany(PatientEncounter pe, EncounterCreditCompany ecc, Double value) {
        saveCCBill(pe, ecc, value);
    }

    /**
     * Discards the on-screen credit-company allocation split and rebuilds it
     * from the present net due (total − discounts − paid). Called when Process
     * is clicked or any discount is changed so the allocation always follows
     * the latest discounts. Cashier-entered splits are intentionally reset here
     * — their total no longer matches the new net due.
     */
    private void rebuildCreditCompanyAllocations() {
        if (getPatientEncounter() == null
                || getPatientEncounter().getPaymentMethod() != PaymentMethod.Credit) {
            return;
        }
        // When creating a new final bill version, the allocation list was already
        // seeded from the source bill's credit-company split (see
        // createNewVersionFromBill/rebuildAllocationsFromSourceBill) — clicking
        // Process here must not discard that starting point. In the normal
        // interim-settle flow, always rebuild from live data.
        if (!creatingNewVersion) {
            creditCompanyAllocations = null;
        }
        populateCreditCompanyAllocations();
    }

    /**
     * Action for the Process button on the final bill page: recalculates all
     * totals and re-splits the credit company allocations against the
     * recalculated net due.
     */
    public void processFinalBill() {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> processFinalBillUnderLock());
    }

    private void processFinalBillUnderLock() {
        if (refuseEditedFallbackRows()) {
            return;
        }
        if (reloadIfChangedElsewhere()) {
            return;
        }
        recomputeTotals();
        rebuildCreditCompanyAllocations();
    }

    private void populateCreditCompanyAllocations() {
        // Preserve cashier-entered amounts — only build the list when it is empty/null
        if (creditCompanyAllocations != null && !creditCompanyAllocations.isEmpty()) {
            return;
        }
        creditCompanyAllocations = new ArrayList<>();
        double remaining = Math.max(0.0, (grantTotal - discount) - paidByPatient - paidByCompany);
        List<EncounterCreditCompany> eccs = fillCreditCompaniesByPatient(patientEncounter);
        if (eccs != null && !eccs.isEmpty()) {
            // Sort by institution name for a stable, deterministic split order
            eccs.sort(Comparator.comparing(
                    ecc -> ecc.getInstitution() != null ? ecc.getInstitution().getName() : "",
                    Comparator.nullsLast(Comparator.naturalOrder())));
            // Every registered company gets a row (0.00 when the due is already
            // covered) so the cashier can redistribute freely. Auto-split honours
            // each company's credit limit as a guide when one is recorded (>0);
            // an unset/zero limit (now optional) is treated as no cap rather than
            // always suggesting 0. Manual edits afterwards are not capped either way.
            for (EncounterCreditCompany ecc : eccs) {
                double cap = ecc.getCreditLimit() > 0 ? ecc.getCreditLimit() : remaining;
                double alloc = Math.min(Math.max(0.0, remaining), cap);
                creditCompanyAllocations.add(new CreditCompanyAllocation(ecc, alloc));
                remaining -= alloc;
            }
        } else if (patientEncounter.getCreditCompany() != null) {
            creditCompanyAllocations.add(new CreditCompanyAllocation(patientEncounter.getCreditCompany(),
                    Math.max(0.0, remaining)));
            remaining = 0;
        }
        // The patient co-payment row is ALWAYS shown (even at 0.00) so it can be
        // adjusted by hand against the company rows.
        creditCompanyAllocations.add(new CreditCompanyAllocation(Math.max(0.0, remaining), true));
    }

    /**
     * A credit company's share cannot fall below what that company has already
     * paid in this admission, over every final bill version (#26163). Runs on
     * Save Final Bill (settle), first settle or new version; a first settle has
     * nothing paid, so it never blocks.
     *
     * @return true when a share is too low (the error message is added)
     */
    private boolean companyShareBelowPaid() {
        if (getPatientEncounter() == null
                || getPatientEncounter().getPaymentMethod() != PaymentMethod.Credit) {
            return false;
        }
        java.util.Map<Institution, Double> shares = new java.util.LinkedHashMap<>();
        for (CreditCompanyAllocation alloc : creditCompanyAllocations == null
                ? new java.util.ArrayList<CreditCompanyAllocation>() : creditCompanyAllocations) {
            if (!alloc.isPatientPortion() && alloc.getCreditCompany() != null) {
                shares.merge(alloc.getCreditCompany(), alloc.getAllocatedAmount(), Double::sum);
            }
        }
        // Every company that has receipts on this admission, including one left out of the new version.
        java.util.Map<Institution, Double> paidByCompany = getInwardBean().fetchPaidByCompanyWithReceipts(getPatientEncounter());
        Institution low = firstCompanyBelowPaid(shares, paidByCompany);
        if (low != null) {
            JsfUtil.addErrorMessage(low.getName() + " has already paid "
                    + String.format("%.2f", paidByCompany.get(low)) + ". Its share cannot be less than that.");
            return true;
        }
        return false;
    }

    /**
     * The first company whose share (0 when it has no allocation row) is lower
     * than what it has paid, or null when none is.
     */
    static <K> K firstCompanyBelowPaid(java.util.Map<K, Double> shares, java.util.Map<K, Double> paidByCompany) {
        for (java.util.Map.Entry<K, Double> e : paidByCompany.entrySet()) {
            Double share = shares.get(e.getKey());
            double paid = e.getValue() == null ? 0.0 : e.getValue();
            if (isShareBelowPaid(share == null ? 0.0 : share, paid)) {
                return e.getKey();
            }
        }
        return null;
    }

    /** True when the share is lower than what was paid, beyond a 0.01 tolerance. */
    static boolean isShareBelowPaid(double allocated, double paid) {
        return Math.round((paid - allocated) * 100) > 1;
    }

    /** Allowed gap, in cents, between the allocation total and the net due, on either side: user decision 23 Dec (#1043). */
    static final long ALLOCATION_TOLERANCE_CENTS = 99;

    /** Converts a money amount to whole cents, rounding half up. */
    static long toCents(double amount) {
        return BigDecimal.valueOf(amount).setScale(2, java.math.RoundingMode.HALF_UP).movePointRight(2).longValue();
    }

    /** Adds the allocation rows in whole cents; each row is rounded on its own with the same HALF_UP rule as the net due. */
    static long sumAllocationCents(List<CreditCompanyAllocation> rows) {
        long cents = 0L;
        for (CreditCompanyAllocation alloc : rows) {
            cents += toCents(alloc.getAllocatedAmount());
        }
        return cents;
    }

    /** True when the allocation is outside the allowed gap to the net due (compared in whole cents). */
    static boolean isAllocationOutsideTolerance(long allocatedCents, long expectedCents) {
        return Math.abs(allocatedCents - expectedCents) > ALLOCATION_TOLERANCE_CENTS;
    }

    private boolean checkCreditAllocationTotal() {
        if (getPatientEncounter() == null
                || getPatientEncounter().getPaymentMethod() != PaymentMethod.Credit) {
            return false;
        }
        double expected = Math.max(0.0, (grantTotal - discount) - paidByPatient - paidByCompany);
        if (expected > 0 && (creditCompanyAllocations == null || creditCompanyAllocations.isEmpty())) {
            JsfUtil.addErrorMessage("Please allocate the full credit due amount before settlement");
            return true;
        }
        // Credit limits are enforced only when auto-generating the split; the
        // cashier may exceed them when adjusting by hand. The only hard rules at
        // settlement: no negative rows, and the rows must add up to the net due.
        for (CreditCompanyAllocation alloc : creditCompanyAllocations) {
            if (alloc.getAllocatedAmount() < 0) {
                JsfUtil.addErrorMessage("Allocated amounts cannot be negative");
                return true;
            }
        }
        long allocatedCents = sumAllocationCents(creditCompanyAllocations);
        long expectedCents = toCents(expected);
        if (isAllocationOutsideTolerance(allocatedCents, expectedCents)) {
            if (configOptionApplicationController.getBooleanValueByKey("Block Inward Final Bill When Credit Allocation Total Differs From Net Due Amount", true)) {
                JsfUtil.addErrorMessage("Total allocation (" + String.format("%.2f", allocatedCents / 100.0)
                        + ") must equal the net due amount (" + String.format("%.2f", expectedCents / 100.0)
                        + "). Difference: " + String.format("%.2f", (allocatedCents - expectedCents) / 100.0));
                return true;
            }
        }
        return false;
    }

    /**
     * Adds a credit company to this BHT from the final bill page. The
     * EncounterCreditCompany is persisted immediately — it becomes part of the
     * encounter's permanent company list, exactly as when added at admission —
     * and an allocation row is added so the cashier can settle against it right
     * away. The company takes up to its credit limit out of the patient's
     * remaining co-payment share.
     */
    public void addNewCreditCompany() {
        runUnderTablesLock(() -> addNewCreditCompanyUnderLock());
    }

    private void addNewCreditCompanyUnderLock() {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        boolean added = false;
        try {
            added = addNewCreditCompanyInternal();
        } finally {
            // Tell the client whether the add passed so the dialog closes only on
            // success (see btnAddCreditCompany oncomplete).
            if (PrimeFaces.current().isAjaxRequest()) {
                PrimeFaces.current().ajax().addCallbackParam("creditCompanyAdded", added);
            }
        }
    }

    /**
     * @return true when the company was persisted and allocated; false when a
     * validation check rejected the input.
     */
    private boolean addNewCreditCompanyInternal() {
        if (reloadIfChangedElsewhere()) {
            return false;
        }
        if (patientEncounter == null) {
            JsfUtil.addErrorMessage("No admission selected");
            return false;
        }
        if (patientEncounter.getPaymentMethod() != PaymentMethod.Credit) {
            JsfUtil.addErrorMessage("Credit companies can only be added to a credit admission");
            return false;
        }
        if (newEncounterCreditCompany == null || newEncounterCreditCompany.getInstitution() == null) {
            JsfUtil.addErrorMessage("Please select a credit company");
            return false;
        }
        if (creditCompanyAllocations == null) {
            creditCompanyAllocations = new ArrayList<>();
        }
        // Check what is actually registered against the encounter, not just what is
        // on screen: populateCreditCompanyAllocations() stops allocating once the due
        // is covered, so a registered company can be absent from the allocation list
        // and would otherwise be persisted a second time here.
        List<EncounterCreditCompany> alreadyRegistered = fillCreditCompaniesByPatient(patientEncounter);
        for (EncounterCreditCompany registered : alreadyRegistered) {
            if (newEncounterCreditCompany.getInstitution().equals(registered.getInstitution())) {
                JsfUtil.addErrorMessage(newEncounterCreditCompany.getInstitution().getName()
                        + " is already registered for this BHT");
                return false;
            }
        }
        for (CreditCompanyAllocation alloc : creditCompanyAllocations) {
            if (!alloc.isPatientPortion()
                    && newEncounterCreditCompany.getInstitution().equals(alloc.getCreditCompany())) {
                JsfUtil.addErrorMessage(newEncounterCreditCompany.getInstitution().getName()
                        + " is already allocated for this BHT");
                return false;
            }
        }

        newEncounterCreditCompany.setPatientEncounter(patientEncounter);
        newEncounterCreditCompany.setCreatedAt(new Date());
        newEncounterCreditCompany.setCreater(sessionController.getLoggedUser());
        newEncounterCreditCompany.setRetired(false);
        encounterCreditCompanyFacade.create(newEncounterCreditCompany);
        // Issue #26077 follow-up: the admission's company follows the first added company
        if (alreadyRegistered.isEmpty()
                && !newEncounterCreditCompany.getInstitution().equals(patientEncounter.getCreditCompany())) {
            patientEncounter.setCreditCompany(newEncounterCreditCompany.getInstitution());
            // Save on a fresh copy: the page's copy can be older than the database (#26394).
            PatientEncounter fresh = getPatientEncounterFacade().findWithoutCache(patientEncounter.getId());
            if (fresh != null) {
                fresh.setCreditCompany(newEncounterCreditCompany.getInstitution());
                getPatientEncounterFacade().edit(fresh);
            }
        }

        double expected = Math.max(0.0, (grantTotal - discount) - paidByPatient - paidByCompany);
        double ccSum = 0.0;
        for (CreditCompanyAllocation alloc : creditCompanyAllocations) {
            if (!alloc.isPatientPortion()) {
                ccSum += alloc.getAllocatedAmount();
            }
        }
        double remainingDue = expected - ccSum;
        // Suggested amount only — the cashier can raise it further in the allocation
        // table (checkCreditAllocationTotal doesn't cap by credit limit). A recorded
        // limit (>0) is used as the suggestion cap; an optional/unset limit suggests
        // the full remaining due instead of always defaulting to 0.
        double cap = newEncounterCreditCompany.getCreditLimit() > 0 ? newEncounterCreditCompany.getCreditLimit() : remainingDue;
        double allocatable = Math.max(0.0, Math.min(remainingDue, cap));
        creditCompanyAllocations.add(new CreditCompanyAllocation(newEncounterCreditCompany, allocatable));
        moveCompanyRowsAbovePatientRow();
        recalculatePatientPortionUnderLock();

        JsfUtil.addSuccessMessage(newEncounterCreditCompany.getInstitution().getName() + " added");
        newEncounterCreditCompany = new EncounterCreditCompany();
        return true;
    }

    /**
     * Clears the add-credit-company form so the popup opens blank rather than
     * showing whatever was typed the last time it was cancelled.
     */
    public void prepareNewCreditCompany() {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> prepareNewCreditCompanyUnderLock());
    }

    private void prepareNewCreditCompanyUnderLock() {
        newEncounterCreditCompany = new EncounterCreditCompany();
    }

    /**
     * Keeps every credit company row grouped together at the top of the
     * allocation table with the patient co-payment row displayed last. A newly
     * added company is appended to the end of the list, which would otherwise
     * push it below the patient row created earlier by
     * {@link #populateCreditCompanyAllocations()}. The sort is stable, so the
     * existing company order is preserved.
     */
    private void moveCompanyRowsAbovePatientRow() {
        if (creditCompanyAllocations == null) {
            return;
        }
        creditCompanyAllocations.sort(Comparator.comparing(CreditCompanyAllocation::isPatientPortion));
    }

    public EncounterCreditCompany getNewEncounterCreditCompany() {
        if (newEncounterCreditCompany == null) {
            newEncounterCreditCompany = new EncounterCreditCompany();
        }
        return newEncounterCreditCompany;
    }

    public void setNewEncounterCreditCompany(EncounterCreditCompany newEncounterCreditCompany) {
        this.newEncounterCreditCompany = newEncounterCreditCompany;
    }

    /**
     * Recalculates the patient co-payment row so it always equals: net due –
     * sum of all CC company allocations. Called via p:ajax whenever a CC
     * company amount is changed by the user.
     */
    public void recalculatePatientPortion() {
        runUnderTablesLock(() -> recalculatePatientPortionUnderLock());
    }

    private void recalculatePatientPortionUnderLock() {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (creditCompanyAllocations == null || creditCompanyAllocations.isEmpty()) {
            return;
        }
        double expected = Math.max(0.0, (grantTotal - discount) - paidByPatient - paidByCompany);
        double ccSum = 0.0;
        for (CreditCompanyAllocation alloc : creditCompanyAllocations) {
            if (!alloc.isPatientPortion()) {
                ccSum += alloc.getAllocatedAmount();
            }
        }
        double patientShare = expected - ccSum;
        for (CreditCompanyAllocation alloc : creditCompanyAllocations) {
            if (alloc.isPatientPortion()) {
                alloc.setAllocatedAmount(patientShare < 0 ? 0.0 : patientShare);
                return;
            }
        }
        // No patient row exists yet; add one if there is a remainder
        if (patientShare > 0.01) {
            creditCompanyAllocations.add(new CreditCompanyAllocation(patientShare, true));
        }
    }

    private void saveCCBillForAllocation(PatientEncounter pe, CreditCompanyAllocation alloc) {
        // Patient co-payment rows are NOT saved as CC commitment bills.
        // The patient settles their share via the normal inward payment flow.
        if (alloc.isPatientPortion()) {
            return;
        }
        if (alloc.getEncounterCreditCompany() != null) {
            saveCCBill(pe, alloc.getEncounterCreditCompany(), alloc.getAllocatedAmount());
        } else {
            saveCCBillByInstitution(pe, alloc.getCreditCompany(), alloc.getAllocatedAmount());
        }
    }

    /**
     * Closes off any timed service still running at discharge, stopping it at
     * the discharge time and pricing it for that duration.
     * <p>
     * This used to be a hard block ("Please Finalize Patient Timed Service")
     * that made staff go back and stop each service by hand. Stopping them at
     * the discharge time is what that manual step amounted to anyway, and doing
     * it here guarantees the charge is priced for the real length of stay
     * instead of whatever stale value was last persisted.
     */
    private void finalizeRunningTimedServices(Date dischargeTime) {
        if (childPatientEncouters == null || childPatientEncouters.isEmpty()) {
            childPatientEncouters = getInwardBean().fetchChildPatientEncounter(getPatientEncounter());
        }
        List<PatientItem> running = getInwardBean().fetchRunningTimedPatientItems(getPatientEncounter(), childPatientEncouters);
        if (running == null || running.isEmpty()) {
            return;
        }

        int closed = 0;
        for (PatientItem pi : running) {
            if (pi.getFromTime() != null && dischargeTime.before(pi.getFromTime())) {
                continue;
            }
            // getTimedItemFee never returns null — it hands back an empty fee
            // with durationHours = 0, which would price the service at zero.
            // Check for a real fee row instead, and skip rather than wipe the
            // charge of a service nobody has configured a price for.
            if (getInwardBean().getAllTimedItemFees((TimedItem) pi.getItem()).isEmpty()) {
                continue;
            }
            pi.setToTime(dischargeTime);
            // Priced through calTotalTimedChargeForItem, the same path the
            // manual stop uses, so tiered fee blocks and foreigner rates give
            // the same amount whether a service is stopped by hand or here.
            // The foreigner flag comes from the item's own encounter, which for
            // a baby's service is the child encounter, not the mother's.
            PatientEncounter owner = pi.getPatientEncounter() != null
                    ? pi.getPatientEncounter() : getPatientEncounter();
            pi.setServiceValue(getInwardBean().calTotalTimedChargeForItem(
                    (TimedItem) pi.getItem(), pi.getFromTime(), pi.getToTime(),
                    owner.isForiegner()));
            getPatientItemFacade().edit(pi);
            syncTimedServiceCharge(pi);
            closed++;
        }

        if (closed > 0) {
            patientItems = null;
            JsfUtil.addSuccessMessage(closed + " running timed service(s) were stopped at the discharge time.");
        }
    }

    /**
     * Pushes a recalculated timed-service charge onto its BillItem and Bill, so
     * the inward totals (which sum the BillItem side) never read a stale
     * duration.
     * <p>
     * The discount is read from the BillItem, not the PatientItem. The BillItem
     * is the side the discount routines clear when no price matrix applies, and
     * the bulk clear cannot reach the PatientItem (it filters on
     * {@code billItem is null}). Taking the discount from the PatientItem would
     * silently re-apply one that had just been removed. The PatientItem is
     * mirrored back so the breakdown screens still agree with the bill.
     */
    private void syncTimedServiceCharge(PatientItem patientItem) {
        if (patientItem == null || patientItem.getBillItem() == null) {
            return;
        }
        BillItem bi = patientItem.getBillItem();
        double discount = bi.getDiscount();
        bi.setGrossValue(patientItem.getServiceValue());
        bi.setNetValue(patientItem.getServiceValue() + bi.getMarginValue() - discount);
        bi.setFromTime(patientItem.getFromTime());
        bi.setToTime(patientItem.getToTime());
        getBillItemFacade().edit(bi);

        if (patientItem.getDiscount() != discount) {
            patientItem.setDiscount(discount);
            getPatientItemFacade().edit(patientItem);
        }

        Bill b = bi.getBill();
        if (b != null) {
            b.setTotal(bi.getGrossValue());
            b.setNetTotal(bi.getNetValue());
            getBillFacade().edit(b);
        }
    }

    public void dischargeCancel() {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> dischargeCancelUnderLock());
    }

    private void dischargeCancelUnderLock() {
        if (reloadIfChangedElsewhere()) {
            return;
        }

        if (getPatientEncounter().isDischarged() == false) {
            JsfUtil.addErrorMessage("There is no discharge to cancel");
            return;
        }

        Map<String, Object> before = new LinkedHashMap<>();
        // Under the lock, so a final bill can't be saved while the discharge is cancelled.
        String refusal = getFinalBillLockBean().withFinalBillVersionLock(getPatientEncounter(), () -> {
            if (isFinalizedInDatabase()) {
                return "Cancel all final bills before cancelling the discharge.";
            }
            // Read the database, not the page's copy, which can be older (#26394).
            PatientEncounter fresh = getPatientEncounterFacade().findWithoutCache(patientEncounter.getId());
            if (fresh == null || !fresh.isDischarged()) {
                return "This admission is not discharged now, possibly changed in another session."
                        + " Nothing was changed. Open the Interim Bill again to see the current state.";
            }

            if (getPatientEncounter().getCurrentPatientRoom() != null) {
                if (getPatientEncounter().getCurrentPatientRoom().getDischargedAt() == getPatientEncounter().getDateOfDischarge()) {
                    getPatientEncounter().getCurrentPatientRoom().setDischargedAt(null);
                    getPatientRoomFacade().edit(getPatientEncounter().getCurrentPatientRoom());
                }
            }

            before.put("discharged", fresh.isDischarged());
            before.put("dateOfDischarge", fresh.getDateOfDischarge());

            fresh.setDischarged(false);
            fresh.setDateOfDischarge(null);
            getPatientEncounterFacade().edit(fresh);
            patientEncounter.setDischarged(false);
            patientEncounter.setDateOfDischarge(null);
            return null;
        });
        if (refusal != null) {
            JsfUtil.addErrorMessage(refusal);
            return;
        }

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("discharged", patientEncounter.isDischarged());
        after.put("dateOfDischarge", patientEncounter.getDateOfDischarge());
        auditService.logEncounterAudit(patientEncounter, "Discharge Cancelled",
                before, after, sessionController.getLoggedUser());

        JsfUtil.addSuccessMessage("Discharge Cancelled Successfully");

    }

    public void addVat() {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> addVatUnderLock());
    }

    private void addVatUnderLock() {
        if (getPatientEncounter() == null) {
            return;
        }
        Double rc = 0.0;
        List<ChargeItemTotal> cts = getChargeItemTotals();
        for (ChargeItemTotal ci : cts) {
            if (ci.getInwardChargeType() == RoomCharges) {
                rc = ci.getNetTotal();
            }
        }

        String j = "select i from Item i where i.inwardChargeType=:ict and i.retired=false order by i.id desc";
        Map m = new HashMap();
        m.put("ict", InwardChargeType.VAT);
        Item i = getItemFacade().findFirstByJpql(j, m);

        if (i == null) {
            JsfUtil.addErrorMessage("No VAT service");
            return;
        } else {

        }

    }

    public void discharge() {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> dischargeUnderLock());
    }

    private void dischargeUnderLock() {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        if (getPatientEncounter() == null) {
            return;
        }

        if (getPatientEncounter().getParentEncounter() != null) {
            JsfUtil.addErrorMessage("Final bills can only be settled for the parent (mother) encounter. "
                    + "Settle it from the mother's admission — it will automatically include this baby's charges.");
            return;
        }

        if (getPatientEncounter().isDischarged()) {
            JsfUtil.addErrorMessage("Patient Already Discharged");
            return;
        }

        if (getPatientEncounter().getId() == null) {
            return;
        }

        // The page's copy of the admission can be older than the database:
        // another session may have discharged it or saved its final bill (#26394).
        PatientEncounter inDatabase = getPatientEncounterFacade().findWithoutCache(getPatientEncounter().getId());
        if (inDatabase == null) {
            JsfUtil.addErrorMessage("This admission could not be found. Open the Interim Bill again.");
            return;
        }
        if (isFinalizedInDatabase()) {
            JsfUtil.addErrorMessage(FINAL_BILL_SAVED_ELSEWHERE_MESSAGE);
            return;
        }
        if (inDatabase.isDischarged()) {
            JsfUtil.addErrorMessage(DISCHARGED_ELSEWHERE_MESSAGE);
            return;
        }

        if (date == null) {
            JsfUtil.addErrorMessage("Please Enter the Date");
            return;
        }

        if (checkDischargeTime()) {
            return;
        }

        // A baby's charges go on the mother's bill, so the mother cannot be
        // discharged while her baby is still on the ward (#24743).
        List<PatientEncounter> babiesOnWard = getInwardBean().findBabyAdmissionsNotNursingDischarged(getPatientEncounter());
        if (!babiesOnWard.isEmpty()) {
            List<String> bhtNos = new ArrayList<>();
            for (PatientEncounter baby : babiesOnWard) {
                bhtNos.add(baby.getBhtNo() != null ? baby.getBhtNo() : "(no BHT number)");
            }
            JsfUtil.addErrorMessage("Cannot discharge the mother: baby admission " + String.join(", ", bhtNos)
                    + " has not been nursing discharged. Complete the baby's nursing discharge first.");
            return;
        }

        // A ward return is credited to the BHT only when pharmacy accepts it, so the
        // patient cannot be discharged while one is still waiting (#23973).
        List<String> pendingReturns = getInwardBean().findWardReturnsAwaitingPharmacy(getPatientEncounter());
        if (!pendingReturns.isEmpty()) {
            JsfUtil.addErrorMessage("Cannot discharge: ward return " + String.join(", ", pendingReturns)
                    + " is waiting for pharmacy. Pharmacy must accept it in Accept Returns from Ward first.");
            return;
        }

        if (!getPatientEncounter().isClinicallyDischarged()) {
            JsfUtil.addErrorMessage("Warning: Clinical discharge has not been confirmed for this patient.");
        }

        // Whether room charges apply is judged by the type in force at the discharge time (#25814).
        AdmissionType typeAtDischarge = admissionTypeHistoryService.typeAt(getPatientEncounter(), date);
        if (typeAtDischarge != null
                && typeAtDischarge.isRoomChargesAllowed()) {
            // Re-fetch the encounter from the DB/L2 cache to get the authoritative currentPatientRoom FK.
            // The session-scoped patientEncounter may be stale: a room change via RoomChangeController
            // updates PatientEncounter.currentPatientRoom in the DB but not in this session object,
            // so reading currentPatientRoom directly from the session would check the OLD room (which
            // is already discharged) and incorrectly let the guard pass while the new room is still active.
            PatientEncounter freshEncounter = patientEncounterFacade.find(getPatientEncounter().getId());
            PatientRoom currentRoom = freshEncounter != null ? freshEncounter.getCurrentPatientRoom() : null;
            if (currentRoom != null && currentRoom.getDischargedAt() == null) {
                JsfUtil.addErrorMessage("Cannot discharge patient: the current room has not been discharged. " + "Please discharge the room first to record an accurate billing end time.");
                return;
            }
        }

        // Save a fresh copy read under the final-bill lock, never the page's copy:
        // merging the page's copy wrote its old values back (#26394).
        final Date dischargeDate = date;
        final Long encounterId = getPatientEncounter().getId();
        Object outcome = getFinalBillLockBean().withFinalBillVersionLock(getPatientEncounter(), () -> {
            if (isFinalizedInDatabase()) {
                return FINAL_BILL_SAVED_ELSEWHERE_MESSAGE;
            }
            PatientEncounter fresh = getPatientEncounterFacade().findWithoutCache(encounterId);
            if (!(fresh instanceof Admission)) {
                return "This admission could not be found. Open the Interim Bill again.";
            }
            if (fresh.isDischarged()) {
                return DISCHARGED_ELSEWHERE_MESSAGE;
            }
            // Stop running timed services only when the discharge is accepted,
            // in the same transaction, so a refused discharge changes nothing.
            finalizeRunningTimedServices(dischargeDate);
            fresh.setDateOfDischarge(dischargeDate);
            getDischargeController().setCurrent((Admission) fresh);
            getDischargeController().discharge();
            return fresh;
        });
        if (!(outcome instanceof PatientEncounter)) {
            JsfUtil.addErrorMessage((String) outcome);
            return;
        }

        JsfUtil.addSuccessMessage("Patient  Discharged");

        setPatientEncounter((PatientEncounter) outcome);
        createTables();
    }

    /**
     * Refuses a room step when the final bill is saved, with the same message the room change pages show. The admission is reloaded after a refusal.
     */
    private boolean refuseRoomStepAfterFinalBill(String step) {
        if (!admissionFinalBillCheck.refuseAfterFinalBill(patientEncounter, step)) {
            return false;
        }
        try {
            showAdmissionRoomsReadOnly(freshAdmission(patientEncounter));
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(BhtSummeryController.class.getName())
                    .log(java.util.logging.Level.WARNING, "Reload after a refused room step failed", e);
            // Never leave the lists null: the getters would recalculate and save rooms.
            clearRoomListsKeepAdmission();
        }
        return true;
    }

    /**
     * Empties the timeline cache and the room lists but keeps the selected admission.
     * The lists are never null, because their getters would then recalculate and save rooms.
     */
    public void clearRoomListsKeepAdmission() {
        runUnderTablesLock(() -> clearRoomListsKeepAdmissionUnderLock());
    }

    private void clearRoomListsKeepAdmissionUnderLock() {
        invalidateUnifiedGanttBarsCache();
        childPatientEncouters = new ArrayList<>();
        patientRooms = new ArrayList<>();
    }

    /**
     * Shows the given admission with its child encounters and rooms read from the
     * database. Read-only: recalculateTables() would run setPatientRoomData(), which
     * saves PatientRoom rows, so a refused room step must use this instead. The room
     * list is never left null, because its getter would then recalculate and save.
     */
    public void showAdmissionRoomsReadOnly(PatientEncounter admission) {
        runUnderTablesLock(() -> showAdmissionRoomsReadOnlyUnderLock(admission));
    }

    private void showAdmissionRoomsReadOnlyUnderLock(PatientEncounter admission) {
        invalidateUnifiedGanttBarsCache();
        patientEncounter = admission;
        if (admission == null) {
            childPatientEncouters = new ArrayList<>();
            patientRooms = new ArrayList<>();
            return;
        }
        childPatientEncouters = getInwardBean().fetchChildPatientEncounter(admission);
        List<PatientRoom> rooms = getInwardBean().fetchPatientRoomAll(admission, childPatientEncouters);
        patientRooms = rooms != null ? rooms : new ArrayList<>();
    }

    /**
     * Compares the page's admission with the database so a page opened before
     * a change in another session stops instead of acting on old values
     * (#26394 item 3). A New Version page has the same values as the database,
     * so it is not stopped. Returns true when the page was out of date; the
     * admission is then reloaded and the caller must stop.
     */
    private boolean reloadIfChangedElsewhere() {
        if (patientEncounter == null || patientEncounter.getId() == null) {
            return false;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("id", patientEncounter.getId());
        List<Object[]> rows = getPatientEncounterFacade().findRawResultsByJpql(
                "select pe.paymentFinalized, fb.id, pe.discharged"
                + " from PatientEncounter pe left join pe.finalBill fb"
                + " where pe.id = :id", params, TemporalType.TIMESTAMP);
        if (rows == null || rows.isEmpty()) {
            return false;
        }
        Object[] row = rows.get(0);
        boolean dbFinalized = Boolean.TRUE.equals(row[0]);
        Long dbFinalBillId = (Long) row[1];
        boolean dbDischarged = Boolean.TRUE.equals(row[2]);
        Long pageFinalBillId = patientEncounter.getFinalBill() == null ? null : patientEncounter.getFinalBill().getId();
        boolean finalBillChanged = dbFinalized != patientEncounter.isPaymentFinalized()
                || !Objects.equals(dbFinalBillId, pageFinalBillId);
        boolean dischargeChanged = dbDischarged != patientEncounter.isDischarged();
        if (!finalBillChanged && !dischargeChanged) {
            return false;
        }
        patientEncounter = freshAdmission(patientEncounter);
        // Rebuild the tables from the reloaded admission, so no old totals stay on the page.
        childPatientEncouters = null;
        recalculateTables();
        if (finalBillChanged) {
            JsfUtil.addErrorMessage("The final bill for this admission was saved in another session. The page is reloaded.");
        } else {
            JsfUtil.addErrorMessage("This admission was discharged or the discharge was cancelled in another session. The page is reloaded.");
        }
        return true;
    }

    /**
     * Whether the admission already has a final bill, read from the database.
     * The session's copy of the admission can predate a final bill saved from
     * another session, and trusting it let a second confirmed final bill
     * through (issue #24966).
     */
    private boolean isFinalizedInDatabase() {
        return isFinalizedInDatabase(getPatientEncounter().getId());
    }

    private boolean isFinalizedInDatabase(Long encounterId) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", encounterId);
        long finalized = getPatientEncounterFacade().findLongByJpql(
                "select count(pe) from PatientEncounter pe where pe.id = :id and pe.paymentFinalized = true", params);
        if (finalized > 0) {
            return true;
        }
        params.put("bta", BillTypeAtomic.INWARD_FINAL_BILL);
        return getBillFacade().findLongByJpql("select count(b) from Bill b"
                + " where b.patientEncounter.id = :id"
                + " and b.billTypeAtomic = :bta"
                + " and b.confirmedFinalBill = true"
                + " and b.retired = false"
                + " and b.cancelled = false", params) > 0;
    }

    private boolean errorCheck() {
        if (getPatientEncounter() == null) {
            return true;
        }

        if (!creatingNewVersion && isFinalizedInDatabase()) {
            JsfUtil.addErrorMessage(PAYMENT_FINALIZED_MESSAGE);
            return true;
        }

        if (checkCatTotal()) {
            return true;
        }

        if (checkCreditAllocationTotal()) {
            return true;
        }

        // Charges before VAT: the VAT row falls as the discount rises.
        if (InterimBillDiscount.exceedsCharges(discount, chargesTotalBeforeVat())) {
            JsfUtil.addErrorMessage("Total discount (" + discount + ") exceeds total charges (" + chargesTotalBeforeVat() + ")");
            return true;
        }

        // The bill-level discount falls only on discountable charge types (#26527).
        if (billLevelDiscountExceedsDiscountable()) {
            JsfUtil.addErrorMessage("Bill level discount (" + billLevelDiscount
                    + ") is more than the charges that allow discount (" + discountableNetOf(getChargeItemTotals()).doubleValue() + ")");
            return true;
        }

        return false;

    }

    /**
     * Discount Comment rule for the actions that save or settle a bill. Kept
     * out of errorCheck() because settleOriginalBill() also uses that and must
     * still create the original snapshot.
     */
    private boolean discountCommentMissing(String action) {
        if (discount > 0
                && (discountComment == null || discountComment.trim().isEmpty())
                && configOptionApplicationController.getBooleanValueByKey("Inward Final Bill - Discount Comment Required", false)) {
            JsfUtil.addErrorMessage("Please enter a Discount Comment (reason or approver) before " + action + " a bill with a discount.");
            return true;
        }
        return false;
    }

    /** Opt-in: a charge line with a Type Discount needs a Comment. Off by default. */
    public static final String LINE_DISCOUNT_COMMENT_REQUIRED_KEY
            = "Inward Final Bill - Line Discount Comment Required";

    /** True when the option is on; the page then marks the Comment boxes. */
    public boolean isLineDiscountCommentRuleOn() {
        return configOptionApplicationController.getBooleanValueByKey(LINE_DISCOUNT_COMMENT_REQUIRED_KEY, false);
    }

    /**
     * Line comment rule for the actions that save a bill. Kept out of
     * errorCheck() for the same reason as {@link #discountCommentMissing(String)}.
     */
    private boolean lineDiscountCommentMissing(String action) {
        if (!isLineDiscountCommentRuleOn()) {
            return false;
        }
        List<String> lines = new ArrayList<>();
        for (ChargeItemTotal cit : getChargeItemTotals()) {
            if (cit.getChargeTypeDiscount() != 0
                    && (cit.getComments() == null || cit.getComments().trim().isEmpty())) {
                InwardChargeType type = cit.getInwardChargeType();
                lines.add(type.getName() != null ? type.getName() : type.getLabel());
            }
        }
        if (lines.isEmpty()) {
            return false;
        }
        JsfUtil.addErrorMessage("Please enter a Comment for each line with a Type Discount before " + action
                + " the bill: " + String.join(", ", lines));
        return true;
    }

    private boolean checkCatTotal() {
        double tot = 0.0;
        double tot2 = 0.0;
        for (ChargeItemTotal cit : getChargeItemTotals()) {
            tot += cit.getTotal();
            tot2 += cit.getAdjustedTotal();
        }

        double different = Math.abs((tot - tot2));

        if (different > 0.1) {
            if (configOptionApplicationController.getBooleanValueByKey("Block Inward Final Bill When Category Adjusted Total Differs From Actual Total", true)) {
                JsfUtil.addErrorMessage("There is a difference between actual and adjusted values.");
                JsfUtil.addErrorMessage("Please Adjust category amount correctly.");
                return true;
            }
        }
        return false;
    }

    @Inject
    IntrimPrintController intrimPrintController;

    public IntrimPrintController getIntrimPrintController() {
        return intrimPrintController;
    }

    public void setIntrimPrintController(IntrimPrintController intrimPrintController) {
        this.intrimPrintController = intrimPrintController;
    }

    public String toPrintItrim() {
        if (stalePostWasRefused()) {
            return null;
        }
        return underTablesLock(() -> toPrintItrimUnderLock());
    }

    private String toPrintItrimUnderLock() {
        if (refuseWhenPageAdmissionDiffers()) {
            return null;
        }
        if (reloadIfChangedElsewhere()) {
            return null;
        }
        Date startTime = new Date();
        Date fromDate = null;
        Date toDate = null;
        //  makeNull();
        getIntrimPrintController().makeNull();
        if (getPatientEncounter() == null) {
            JsfUtil.addErrorMessage("Please Select Patient Encounter");
            return "";
        }

        createTables();

        getIntrimPrintController().getCurrentBill().setPatientEncounter(getPatientEncounter());
        getIntrimPrintController().getCurrentBill().setTotal(grantTotal);
        getIntrimPrintController().getCurrentBill().setPaidAmount(paid);
        getIntrimPrintController().getCurrentBill().setAdjustedTotal(grantTotal);
        // Interim discount (#26526): createTables() has just read it fresh from the admission.
        // The section shows the whole discount (item + charge type + bill level), so Net Total and Due match the screen.
        getIntrimPrintController().setInterimDiscount(isInterimDiscountEntryAllowed() && billLevelDiscount > 0 ? discount : 0);

        for (ChargeItemTotal cit : chargeItemTotals) {
            // Outside Charge items folded into this category's total are
            // listed as their own rows below (issue #22989) — the charge
            // type is derivable from each item, so they don't need to be
            // hidden inside the category row. Subtract their combined value
            // back out here so the category row shows only its non-Outside
            // Charge (service) portion, avoiding double counting; the
            // overall bill total is unaffected since it is set separately
            // above from grantTotal.
            double additionalTotal = 0.0;
            for (ChargeItemTotal.AdditionalChargeItem item : cit.getAdditionalChargeItems()) {
                additionalTotal += item.getAmount();
            }
            // additionalTotal and cit.getTotal() come from two separate bulk
            // queries (setChargeValueFromAdditional()), so a charge committed
            // between them could in theory make additionalTotal exceed the
            // total. Clamp rather than let the category row go negative.
            double categoryOnlyValue = Math.max(0.0, cit.getTotal() - additionalTotal);

            BillItem billItem = new BillItem();
            billItem.setInwardChargeType(cit.getInwardChargeType());
            billItem.setBill(getIntrimPrintController().getCurrentBill());
            billItem.setGrossValue(categoryOnlyValue);
            billItem.setAdjustedValue(categoryOnlyValue);
            billItem.setReferanceBillItem(getBillBean().fetchBillItem(patientEncounter, BillType.InwardIntrimBill, cit.getInwardChargeType()));
            getIntrimPrintController().getCurrentBill().getBillItems().add(billItem);

            for (ChargeItemTotal.AdditionalChargeItem item : cit.getAdditionalChargeItems()) {
                BillItem outsideChargeItemBillItem = new BillItem();
                outsideChargeItemBillItem.setInwardChargeType(cit.getInwardChargeType());
                outsideChargeItemBillItem.setBill(getIntrimPrintController().getCurrentBill());
                outsideChargeItemBillItem.setDescreption(item.getName());
                outsideChargeItemBillItem.setGrossValue(item.getAmount());
                outsideChargeItemBillItem.setAdjustedValue(item.getAmount());
                getIntrimPrintController().getCurrentBill().getBillItems().add(outsideChargeItemBillItem);
            }
        }

        return "inward_bill_intrim_print";
    }

    public boolean checkBill() {
        if (!isInwardBillCheckingEnforced()) {
            return false;
        }

        if (getInwardBean().checkByBillFee(getPatientEncounter(), new BilledBill(), BillType.InwardBill)) {
            JsfUtil.addErrorMessage("Some Inward Service Bills Are Not Checked ");
            return true;
        }

        // BillFee-side only catches inward service bills that carry fees. Timed
        // services get a bill with a BillItem and no BillFee at all
        // (InwardTimedItemController#createBillForTimedService), so an unchecked
        // timed service used to walk straight past this gate. The BillItem side
        // is a superset: every unchecked InwardBill BilledBill, fees or not.
        if (getInwardBean().checkByBillItem(getPatientEncounter(), new BilledBill(), BillType.InwardBill)) {
            JsfUtil.addErrorMessage("Some Inward Service Bills Are Not Checked ");
            return true;
        }

//        if (getInwardBean().checkByBillFee(getPatientEncounter(), new RefundBill(), BillType.InwardBill)) {
//            JsfUtil.addErrorMessage("Some Inward Service Bills Are Not Checked ");
//            return true;
//        }
        if (getInwardBean().checkByBillFee(getPatientEncounter(), new BilledBill(), BillType.InwardProfessional)) {
            JsfUtil.addErrorMessage("Some Inward Pro Bills Are Not Checked ");
            return true;
        }

//        if (getInwardBean().checkByBillFee(getPatientEncounter(), new RefundBill(), BillType.InwardProfessional)) {
//            JsfUtil.addErrorMessage("Some Inward Pro Bills Are Not Checked ");
//            return true;
//        }
        if (getInwardBean().checkByBillItem(getPatientEncounter(), new PreBill(), BillType.PharmacyBhtPre)) {
            JsfUtil.addErrorMessage("Some Pharmacy Issue Bills Are Not Checked 1 ");
            return true;
        }

        if (getInwardBean().checkByBillItem(getPatientEncounter(), new RefundBill(), BillType.PharmacyBhtPre)) {
            JsfUtil.addErrorMessage("Some Pharmacy Issue Bills Are Not Checked 2 ");
            return true;
        }

        if (getInwardBean().checkByBillItem(getPatientEncounter(), new PreBill(), BillType.StoreBhtPre)) {
            JsfUtil.addErrorMessage("Some Store Issue Bills Are Not Checked 1");
            return true;
        }

        if (getInwardBean().checkByBillItem(getPatientEncounter(), new RefundBill(), BillType.StoreBhtPre)) {
            JsfUtil.addErrorMessage("Some Store Issue Bills Are Not Checked 2");
            return true;
        }

        if (getInwardBean().checkByBillItem(getPatientEncounter(), new BilledBill(), BillType.InwardOutSideBill)) {
            JsfUtil.addErrorMessage("Some Inward Out Side Bills Are Not Checked ");
            return true;
        }

//        if (getInwardBean().checkByBillItem(getPatientEncounter(), new RefundBill(), BillType.InwardOutSideBill)) {
//            JsfUtil.addErrorMessage("Some Inward Out Side Bills Are Not Checked ");
//            return true;
//        }
        if (getInwardBean().checkByBillItem(getPatientEncounter(), new BilledBill(), BillType.InwardPaymentBill)) {
            JsfUtil.addErrorMessage("Some Inward Payment Bills Are Not Checked ");
            return true;
        }

        if (getInwardBean().checkByBillItem(getPatientEncounter(), new RefundBill(), BillType.InwardPaymentBill)) {
            JsfUtil.addErrorMessage("Some Inward Payment Bills Are Not Checked ");
            return true;
        }

        return false;
    }

    /**
     * Whether unchecked inward bills should block settlement.
     * <p>
     * This replaces the old {@code "Need to check inward bills before
     * discharge"} option, which was read inverted: switching it ON turned all
     * bill checking OFF, the opposite of what it says, so a hospital that
     * enabled it silently lost the gate entirely.
     * <p>
     * The fix is a new key rather than flipping how the old one is read. The
     * old key was consulted through the single-argument
     * {@code getBooleanValueByKey}, which <em>creates</em> the option row set to
     * {@code "false"} the first time it is read — so by now every deployment
     * that has ever settled an inward bill has it stored as {@code false},
     * meaning "enforce" under the old reading. Re-reading that same stored
     * {@code false} as "do not enforce" would have switched the gate off for
     * every hospital at once. A new key defaults to {@code true} everywhere and
     * means exactly what it says.
     * <p>
     * A hospital that had deliberately turned the old option on to bypass
     * checking must now turn this one off instead.
     */
    public static final String INWARD_BILL_CHECKING_REQUIRED
            = "Inward bills must be checked before the final bill is settled";

    private boolean isInwardBillCheckingEnforced() {
        return configOptionApplicationController.getBooleanValueByKey(
                INWARD_BILL_CHECKING_REQUIRED, true);
    }

    private boolean hasAnyUncheckedInwardBills() {
        return getInwardBean().checkByBillFee(getPatientEncounter(), new BilledBill(), BillType.InwardBill)
                || getInwardBean().checkByBillItem(getPatientEncounter(), new BilledBill(), BillType.InwardBill)
                || getInwardBean().checkByBillFee(getPatientEncounter(), new BilledBill(), BillType.InwardProfessional)
                || getInwardBean().checkByBillItem(getPatientEncounter(), new PreBill(), BillType.PharmacyBhtPre)
                || getInwardBean().checkByBillItem(getPatientEncounter(), new RefundBill(), BillType.PharmacyBhtPre)
                || getInwardBean().checkByBillItem(getPatientEncounter(), new PreBill(), BillType.StoreBhtPre)
                || getInwardBean().checkByBillItem(getPatientEncounter(), new RefundBill(), BillType.StoreBhtPre)
                || getInwardBean().checkByBillItem(getPatientEncounter(), new BilledBill(), BillType.InwardOutSideBill)
                || getInwardBean().checkByBillItem(getPatientEncounter(), new BilledBill(), BillType.InwardPaymentBill)
                || getInwardBean().checkByBillItem(getPatientEncounter(), new RefundBill(), BillType.InwardPaymentBill);
    }

    public String toSettle() {
        if (stalePostWasRefused()) {
            return null;
        }
        return underTablesLock(() -> toSettleUnderLock());
    }

    private String toSettleUnderLock() {
        if (refuseWhenPageAdmissionDiffers()) {
            return null;
        }
        if (refuseEditedFallbackRows()) {
            return null;
        }
        if (reloadIfChangedElsewhere()) {
            return null;
        }

        if (getPatientEncounter() == null) {
            return "";
        }

        // A New Version that was started and abandoned must not lift the
        // finalized guard for this ordinary settle.
        creatingNewVersion = false;

        // Check the database before createTables(): that recalculates and saves,
        // so a page opened before a final bill saved in another session must
        // stop here, not after the recalculation (#26394).
        if (isFinalizedInDatabase()) {
            JsfUtil.addErrorMessage(FINAL_BILL_SAVED_ELSEWHERE_MESSAGE);
            return "";
        }

        if (!getPatientEncounter().isDischarged()) {
            JsfUtil.addErrorMessage(" Please Discharge This Patient ");
            return "";
        }

        if (getPatientEncounter().getAdmissionType() == null) {
            return "";
        }

        System.out.println("Patient Encounter = " + getPatientEncounter());
        System.out.println("Admission Type = " + getPatientEncounter().getAdmissionType());
        System.out.println("Admission Type Enum = " + getPatientEncounter().getAdmissionType().getAdmissionTypeEnum());

        System.out.println("Match = " + (getPatientEncounter().getAdmissionType().getAdmissionTypeEnum() == AdmissionTypeEnum.Admission));

        System.out.println("Privilege = " + getWebUserController().hasPrivilege("InwardBillSettleWithoutCheck"));

        System.out.println("Bill checking enforced = " + isInwardBillCheckingEnforced());

        System.out.println("Starting Bills Checking Process.... ");
        if (getPatientEncounter().getAdmissionType().getAdmissionTypeEnum() == AdmissionTypeEnum.Admission) {
            if (!getWebUserController().hasPrivilege("InwardBillSettleWithoutCheck")) {
                System.out.println("Checking.... ---> ");
                if (checkBill()) {
                    return "";
                }
            } else if (isInwardBillCheckingEnforced()
                    && hasAnyUncheckedInwardBills()) {
                JsfUtil.addWarningMessage("Settling with unchecked Inward Service / Professional / Pharmacy / Store / Payment bills. "
                        + "Proceeding because you hold the 'Inward Bill Settle Without Check' privilege.");
            } else {
                System.out.println("Ignore Checking.... ---> ");
            }
        } else {
            System.out.println("Ignore Checking.... ---> ");
        }

        System.out.println("End Bills Checking Process.... ");

        if (getPatientEncounter().getPaymentMethod() == PaymentMethod.Credit) {
            if (getPatientEncounter().getCreditCompany() == null) {
                JsfUtil.addErrorMessage("Payment method is Credit So Please Select Credit Company");
            }
        }

        Long startedEncounterId = patientEncounter.getId();
        childPatientEncouters = getInwardBean().fetchChildPatientEncounter(patientEncounter);
        if (!createTablesChecked(startedEncounterId)) {
            JsfUtil.addErrorMessage(ADMISSION_CHANGED_MESSAGE);
            return "";
        }

        calculateDiscount();
        recalculateTotalsAndSplitAfterDiscount();
        // The original bill is saved at Settle / Save Provisional Bill (ensureOriginalBillSaved),
        // not when the page opens: opening it in two sessions saved two original bills (#25822).
        // errorCheck() still runs here so the cashier sees the same warnings on opening.
        originalBill = null;
        errorCheck();
        refreshFinalBillPdfSnapshot();
        return withAdmissionId("inward_bill_final?faces-redirect=true");

    }

    /**
     * Run after calculateDiscount() has changed the item discounts: rechecks the kept
     * interim discount against them, recounts the totals, and rebuilds the credit
     * company split from the final figures. The split built earlier in createTables()
     * used the discount as it stood before this step, so it is stale (#26526).
     */
    void recalculateTotalsAndSplitAfterDiscount() {
        runUnderTablesLock(() -> recalculateTotalsAndSplitAfterDiscountUnderLock());
    }

    private void recalculateTotalsAndSplitAfterDiscountUnderLock() {
        creatingNewVersion = false;
        dropInterimDiscountIfAboveCharges();
        recomputeTotals();
        rebuildCreditCompanyAllocations();
    }

    private void saveBill() {

        getCurrent().setGrantTotal(grantTotal);
        getCurrent().setTotal(grantTotal);
        getCurrent().setDiscount(discount);
        getCurrent().setNetTotal(grantTotal - discount);
        getCurrent().setPaidAmount(paid);
        getCurrent().setClaimableTotal(adjustedTotal);
        getCurrent().setSettledAmountBySponsor(paidByCompany);
        getCurrent().setSettledAmountByPatient(paidByPatient);
        getCurrent().setPaymentMethod(getPatientEncounter().getPaymentMethod());
        getCurrent().setCreditCompany(getPatientEncounter().getCreditCompany());
        getCurrent().setInstitution(patientEncounter.getInstitution());
        getCurrent().setDepartment(patientEncounter.getDepartment());
        getCurrent().setBillTypeAtomic(BillTypeAtomic.INWARD_FINAL_BILL);
        getCurrent().setBillType(BillType.InwardFinalBill);

        getCurrent().setBillDate(new Date());
        getCurrent().setBillTime(new Date());
        getCurrent().setPatientEncounter(patientEncounter);
        getCurrent().setPatient(patientEncounter.getPatient());
//        getCurrent().setMembershipScheme(membershipSchemeController.fetchPatientMembershipScheme(patientEncounter.getPatient(), getSessionController().getApplicationPreference().isMembershipExpires()));
        getCurrent().setCreatedAt(new Date());
        getCurrent().setCreater(getSessionController().getLoggedUser());

        writeDiscountBreakdownToFinanceDetails(getCurrent());

        // Version-serial assignment and persist are done under a per-encounter lock
        // (held for the read-count-then-write span, not just the read) so two
        // concurrent final-bill saves for the same admission cannot both compute
        // the same serial before either insert commits.
        getFinalBillLockBean().withFinalBillVersionLock(patientEncounter, () -> {
            int versionSerial = getBillNumberBean().computeNextFinalBillVersionSerial(patientEncounter);
            getCurrent().setFinalBillVersionSerial(versionSerial);
            boolean sharedFinalNumber = configOptionApplicationController.getBooleanValueByKey("Inward Final Bill - Number Without Department Code and Shared Serial", false);
            String finalNumber = sharedFinalNumber
                    ? getBillNumberBean().sharedInwardFinalBillNumberGeneratorInNewTransaction()
                    : getBillNumberBean().departmentBillNumberGeneratorInNewTransaction(patientEncounter.getDepartment(), BillType.InwardFinalBill, BillClassType.BilledBill, BillNumberSuffix.INWFINAL);
            getCurrent().setDeptId(finalNumber + "/" + versionSerial);
            getCurrent().setInsId(getBillNumberBean().institutionBillNumberGeneratorInNewTransaction(patientEncounter.getInstitution(), BillType.InwardFinalBill, BillClassType.BilledBill, BillNumberSuffix.INWFINAL) + "/" + versionSerial);

            if (getCurrent().getId() == null) {
                getBillFacade().create(getCurrent());
            } else {
                getBillFacade().edit(getCurrent());
            }
            return null;
        });
    }

    private void writeDiscountBreakdownToFinanceDetails(Bill bill) {
        BillFinanceDetails bfd = bill.getBillFinanceDetails();
        bfd.setBillDiscount(BigDecimal.valueOf(billLevelDiscount));
        bfd.setLineDiscount(BigDecimal.valueOf(itemDiscountTotal + chargeTypeDiscountTotal));
        bfd.setTotalDiscount(BigDecimal.valueOf(discount));
        String trimmed = discountComment == null ? null : discountComment.trim();
        bill.setDiscountCommentText(trimmed);
    }

    private void saveTempBill() {

        getTempBill().setGrantTotal(grantTotal);
        getTempBill().setTotal(grantTotal);
        getTempBill().setDiscount(discount);
        getTempBill().setNetTotal(grantTotal - discount);
        getTempBill().setPaidAmount(paid);
        getTempBill().setClaimableTotal(adjustedTotal);
        getTempBill().setSettledAmountBySponsor(paidByCompany);
        getTempBill().setSettledAmountByPatient(paidByPatient);
        getTempBill().setPaymentMethod(getPatientEncounter().getPaymentMethod());
        getTempBill().setCreditCompany(getPatientEncounter().getCreditCompany());
        getTempBill().setInstitution(getSessionController().getInstitution());
        getTempBill().setDeptId("Temp/Final Bill");
        getTempBill().setInsId("Temp/Final Bill");

        getTempBill().setBillDate(new Date());
        getTempBill().setBillTime(new Date());
        getTempBill().setPatientEncounter(patientEncounter);
        getTempBill().setPatient(patientEncounter.getPatient());
//        getCurrent().setMembershipScheme(membershipSchemeController.fetchPatientMembershipScheme(patientEncounter.getPatient(), getSessionController().getApplicationPreference().isMembershipExpires()));
        getTempBill().setCreatedAt(new Date());
        getTempBill().setCreater(getSessionController().getLoggedUser());

        writeDiscountBreakdownToFinanceDetails(getTempBill());
    }

    private void saveOriginalBill() {

        getOriginalBill().setGrantTotal(grantTotal);
        getOriginalBill().setTotal(grantTotal);
        getOriginalBill().setDiscount(discount);
        getOriginalBill().setNetTotal(grantTotal - discount);
        getOriginalBill().setPaidAmount(paid);
        getOriginalBill().setClaimableTotal(adjustedTotal);
        getOriginalBill().setSettledAmountBySponsor(paidByCompany);
        getOriginalBill().setSettledAmountByPatient(paidByPatient);
        getOriginalBill().setPaymentMethod(getPatientEncounter().getPaymentMethod());
        getOriginalBill().setCreditCompany(getPatientEncounter().getCreditCompany());
        getOriginalBill().setInstitution(patientEncounter.getInstitution());
        getOriginalBill().setDepartment(patientEncounter.getDepartment());
        getOriginalBill().setBillTypeAtomic(BillTypeAtomic.INWARD_ORIGINAL_FINAL_BILL);
        getOriginalBill().setDeptId(getBillNumberBean().departmentBillNumberGeneratorInNewTransaction(patientEncounter.getDepartment(), BillType.InwardOriginalFinalBill, BillClassType.BilledBill, BillNumberSuffix.INWFINALORG));
        getOriginalBill().setInsId(getBillNumberBean().institutionBillNumberGeneratorInNewTransaction(patientEncounter.getInstitution(), BillType.InwardOriginalFinalBill, BillClassType.BilledBill, BillNumberSuffix.INWFINALORG));

        getOriginalBill().setBillType(BillType.InwardOriginalFinalBill);

        getOriginalBill().setBillDate(new Date());
        getOriginalBill().setBillTime(new Date());
        getOriginalBill().setPatientEncounter(patientEncounter);
        getOriginalBill().setPatient(patientEncounter.getPatient());
//        getCurrent().setMembershipScheme(membershipSchemeController.fetchPatientMembershipScheme(patientEncounter.getPatient(), getSessionController().getApplicationPreference().isMembershipExpires()));
        getOriginalBill().setCreatedAt(new Date());
        getOriginalBill().setCreater(getSessionController().getLoggedUser());

        writeDiscountBreakdownToFinanceDetails(getOriginalBill());
        if (getOriginalBill().getId() == null) {
            getBillFacade().create(getOriginalBill());
        } else {
            getBillFacade().edit(getOriginalBill());
        }
    }

    private void saveCCBill(PatientEncounter pe, EncounterCreditCompany ecc, Double value) {

        Bill creditCompanyBill = new BilledBill();

        creditCompanyBill.setGrantTotal(value);
        creditCompanyBill.setTotal(value);
        creditCompanyBill.setNetTotal(value);
        creditCompanyBill.setInstitution(patientEncounter.getInstitution());
        creditCompanyBill.setDepartment(patientEncounter.getDepartment());
        creditCompanyBill.setCreditCompany(ecc.getInstitution());
        creditCompanyBill.setPaymentMethod(PaymentMethod.Credit);

        creditCompanyBill.setDeptId(getBillNumberBean().departmentBillNumberGeneratorInNewTransaction(patientEncounter.getDepartment(), BillType.InwardFinalBillCCPayment, BillClassType.BilledBill, BillNumberSuffix.INWFINALCCPAY));
        creditCompanyBill.setInsId(getBillNumberBean().institutionBillNumberGeneratorInNewTransaction(patientEncounter.getInstitution(), BillType.InwardFinalBillCCPayment, BillClassType.BilledBill, BillNumberSuffix.INWFINALCCPAY));

        creditCompanyBill.setBillType(BillType.InwardFinalBillCCPayment);
        creditCompanyBill.setBillTypeAtomic(BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);

        creditCompanyBill.setBillDate(new Date());
        creditCompanyBill.setBillTime(new Date());
        creditCompanyBill.setPatientEncounter(patientEncounter);
        creditCompanyBill.setPatient(patientEncounter.getPatient());
//        getCurrent().setMembershipScheme(membershipSchemeController.fetchPatientMembershipScheme(patientEncounter.getPatient(), getSessionController().getApplicationPreference().isMembershipExpires()));
        creditCompanyBill.setCreatedAt(new Date());
        creditCompanyBill.setCreater(getSessionController().getLoggedUser());
        creditCompanyBill.setReferenceBill(getCurrent());

        if (creditCompanyBill.getId() == null) {
            getBillFacade().create(creditCompanyBill);
        } else {
            getBillFacade().edit(creditCompanyBill);
        }
    }

    private void saveCCBillByInstitution(PatientEncounter pe, Institution company, Double value) {

        Bill creditCompanyBill = new BilledBill();

        creditCompanyBill.setGrantTotal(value);
        creditCompanyBill.setTotal(value);
        creditCompanyBill.setNetTotal(value);
        creditCompanyBill.setInstitution(patientEncounter.getInstitution());
        creditCompanyBill.setDepartment(patientEncounter.getDepartment());
        creditCompanyBill.setCreditCompany(company);
        creditCompanyBill.setPaymentMethod(PaymentMethod.Credit);

        creditCompanyBill.setDeptId(getBillNumberBean().departmentBillNumberGeneratorInNewTransaction(patientEncounter.getDepartment(), BillType.InwardFinalBillCCPayment, BillClassType.BilledBill, BillNumberSuffix.INWFINALCCPAY));
        creditCompanyBill.setInsId(getBillNumberBean().institutionBillNumberGeneratorInNewTransaction(patientEncounter.getInstitution(), BillType.InwardFinalBillCCPayment, BillClassType.BilledBill, BillNumberSuffix.INWFINALCCPAY));

        creditCompanyBill.setBillType(BillType.InwardFinalBillCCPayment);
        creditCompanyBill.setBillTypeAtomic(BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);

        creditCompanyBill.setBillDate(new Date());
        creditCompanyBill.setBillTime(new Date());
        creditCompanyBill.setPatientEncounter(patientEncounter);
        creditCompanyBill.setPatient(patientEncounter.getPatient());
        creditCompanyBill.setCreatedAt(new Date());
        creditCompanyBill.setCreater(getSessionController().getLoggedUser());
        creditCompanyBill.setReferenceBill(getCurrent());

        if (creditCompanyBill.getId() == null) {
            getBillFacade().create(creditCompanyBill);
        } else {
            getBillFacade().edit(creditCompanyBill);
        }
    }

//    public void edit
    // private void saveAdmissionBillFee
    private void saveBillItem() {
        double temProfFee = 0;
        double temHosFee = 0.0;
        for (ChargeItemTotal cit : chargeItemTotals) {
            BillItem temBi = new BillItem();
            temBi.setBill(getCurrent());
            temBi.setInwardChargeType(cit.getInwardChargeType());
            temBi.setGrossValue(cit.getTotal());
            temBi.setDiscount(cit.getDiscount() + cit.getChargeTypeDiscount());
            temBi.setChargeTypeDiscount(cit.getChargeTypeDiscount());
            temBi.setNetValue(cit.getNetTotal());
            temBi.setAdjustedValue(cit.getAdjustedTotal());
            if (cit.getInwardChargeType() == InwardChargeType.ComputedVAT) {
                temBi.setVat(cit.getTotal());
            }
            temBi.setDescreption(cit.getComments());
            temBi.setCreatedAt(new Date());
            temBi.setCreater(getSessionController().getLoggedUser());

            if (temBi.getId() == null) {
                getBillItemFacade().create(temBi);
            } else {
                getBillItemFacade().edit(temBi);
            }

            if (cit.getInwardChargeType() == InwardChargeType.ProfessionalCharge) {
                updateProBillFee(temBi);
                temProfFee += cit.getTotal();
            } else {
                if (configOptionApplicationController.getBooleanValueByKey("Create Professional Bill Fees For Assistant Chargers", false)) {
                    if (cit.getInwardChargeType() == InwardChargeType.DoctorAndNurses) {
                        updateProBillFeeForDocAndNeurses(temBi);
                    } else if (cit.getInwardChargeType() == InwardChargeType.TechnicianAndParamedicalCharge) {
                        // Technicians were part of the assistant bucket before
                        // #23874 split them out, so this option covers them too.
                        addMergedDoctorFeesToProFees(getTechnicianFee(), temBi, true);
                    }
                }
                temHosFee += cit.getTotal();
            }

            if (cit.getInwardChargeType() == InwardChargeType.RoomCharges) {
                saveRoomBillFee(getWardPatientRooms(), temBi);
            }
            if (cit.getInwardChargeType() == InwardChargeType.OperationTheatreCharges) {
                saveRoomBillFee(getTheatrePatientRooms(), temBi);
            }

            getBillItemFacade().edit(temBi);

            getCurrent().getBillItems().add(temBi);
        }

        getCurrent().setProfessionalFee(temProfFee);
        getCurrent().setHospitalFee(temHosFee);

        getBillFacade().edit(getCurrent());
    }

    private void saveTempBillItem() {
        double temProfFee = 0;
        double temHosFee = 0.0;
        for (ChargeItemTotal cit : chargeItemTotals) {
            BillItem temBi = new BillItem();
            temBi.setBill(getTempBill());
            temBi.setInwardChargeType(cit.getInwardChargeType());
            temBi.setGrossValue(cit.getTotal());
            temBi.setDiscount(cit.getDiscount() + cit.getChargeTypeDiscount());
            temBi.setChargeTypeDiscount(cit.getChargeTypeDiscount());
            temBi.setNetValue(cit.getNetTotal());
            temBi.setAdjustedValue(cit.getAdjustedTotal());
            if (cit.getInwardChargeType() == InwardChargeType.ComputedVAT) {
                temBi.setVat(cit.getTotal());
            }
            temBi.setDescreption(cit.getComments());
            temBi.setCreatedAt(new Date());
            temBi.setCreater(getSessionController().getLoggedUser());

            if (cit.getInwardChargeType() == InwardChargeType.ProfessionalCharge) {
                updateProTempBillFee(temBi);
                temProfFee += cit.getTotal();
            } else {
                if (configOptionApplicationController.getBooleanValueByKey("Create Professional Bill Fees For Assistant Chargers", false)) {
                    if (cit.getInwardChargeType() == InwardChargeType.DoctorAndNurses) {
                        updateProTempBillFeeForDocAndNeurses(temBi);
                    } else if (cit.getInwardChargeType() == InwardChargeType.TechnicianAndParamedicalCharge) {
                        addMergedDoctorFeesToProFees(getTechnicianFee(), temBi, false);
                    }
                }
                temHosFee += cit.getTotal();
            }

            if (cit.getInwardChargeType() == InwardChargeType.RoomCharges) {
                saveTempRoomBillFee(getWardPatientRooms(), temBi);
            }
            if (cit.getInwardChargeType() == InwardChargeType.OperationTheatreCharges) {
                saveTempRoomBillFee(getTheatrePatientRooms(), temBi);
            }

            getTempBill().getBillItems().add(temBi);
        }

        getTempBill().setProfessionalFee(temProfFee);
        getTempBill().setHospitalFee(temHosFee);
    }

    private void saveOriginalBillItem() {
        double temProfFee = 0;
        double temHosFee = 0.0;
        for (ChargeItemTotal cit : chargeItemTotals) {
            BillItem temBi = new BillItem();
            temBi.setBill(getOriginalBill());
            temBi.setInwardChargeType(cit.getInwardChargeType());
            temBi.setGrossValue(cit.getTotal());
            temBi.setDiscount(cit.getDiscount() + cit.getChargeTypeDiscount());
            temBi.setChargeTypeDiscount(cit.getChargeTypeDiscount());
            temBi.setNetValue(cit.getNetTotal());
            temBi.setAdjustedValue(cit.getAdjustedTotal());
            if (cit.getInwardChargeType() == InwardChargeType.ComputedVAT) {
                temBi.setVat(cit.getTotal());
            }
            temBi.setDescreption(cit.getComments());
            temBi.setCreatedAt(new Date());
            temBi.setCreater(getSessionController().getLoggedUser());

            if (temBi.getId() == null) {
                getBillItemFacade().create(temBi);
            } else {
                getBillItemFacade().edit(temBi);
            }

            if (cit.getInwardChargeType() == InwardChargeType.ProfessionalCharge) {
                updateProBillFee(temBi);
                temProfFee += cit.getTotal();
            } else {
                temHosFee += cit.getTotal();
            }

            if (cit.getInwardChargeType() == InwardChargeType.RoomCharges) {
                saveRoomBillFee(getWardPatientRooms(), temBi);
            }
            if (cit.getInwardChargeType() == InwardChargeType.OperationTheatreCharges) {
                saveRoomBillFee(getTheatrePatientRooms(), temBi);
            }

            getBillItemFacade().edit(temBi);

            getOriginalBill().getBillItems().add(temBi);
        }

        getOriginalBill().setProfessionalFee(temProfFee);
        getOriginalBill().setHospitalFee(temHosFee);
        getBillFacade().edit(getOriginalBill());
    }

    private List<BillFee> feesOrderedByOrderNo(List<BillFee> fees) {
        List<BillFee> ordered = new ArrayList<>(fees);
        ordered.sort(Comparator.comparingInt(BillFee::getOrderNo));
        return ordered;
    }

    /**
     * Pure per-staff summation used by {@link #addMergedDoctorFeesToProFees}:
     * sums {@code feeValue} and the effective adjusted value ({@code
     * feeAdjusted != 0 ? feeAdjusted : feeValue}) across every fee for the
     * same doctor, in first-appearance order after sorting by orderNo. Static
     * and CDI-free so it can be unit tested without standing up the bean.
     *
     * @return staff -&gt; {@code {feeValueSum, feeAdjustedSum}}
     */
    static Map<Staff, double[]> sumFeesByStaff(List<BillFee> fees) {
        List<BillFee> ordered = new ArrayList<>(fees);
        ordered.sort(Comparator.comparingInt(BillFee::getOrderNo));
        Map<Staff, double[]> sums = new LinkedHashMap<>();
        for (BillFee bf : ordered) {
            Staff staff = bf.getStaff();
            if (staff == null) {
                continue;
            }
            double adjusted = bf.getFeeAdjusted() != 0 ? bf.getFeeAdjusted() : bf.getFeeValue();
            double[] sum = sums.computeIfAbsent(staff, s -> new double[2]);
            sum[0] += bf.getFeeValue();
            sum[1] += adjusted;
        }
        return sums;
    }

    /**
     * Doctors with a genuine free-of-charge fee (issue #24085): a fee flagged
     * {@code freeOfCharge} (the "Free of Charge" tick on Add Professional
     * Fee), or a legacy zero {@code feeValue} fee, on a non-cancelled
     * {@link BilledBill}. A doctor in this set is listed on the final bill as
     * "Free of Charge" even though their fees sum to 0 — unlike a cancelled
     * or fully refunded fee, whose zero sum comes from a contra/refund bill
     * and which is still dropped. Static and CDI-free for unit testing.
     */
    static Set<Staff> staffWithFreeOfChargeFees(List<BillFee> fees) {
        Set<Staff> result = new HashSet<>();
        if (fees == null) {
            return result;
        }
        for (BillFee bf : fees) {
            if (bf == null || bf.getStaff() == null || bf.getBill() == null) {
                continue;
            }
            if (bf.getBill().isCancelled() || !(bf.getBill() instanceof BilledBill)) {
                continue;
            }
            if (bf.isFreeOfCharge() || Math.abs(bf.getFeeValue()) < 0.005) {
                result.add(bf.getStaff());
            }
        }
        return result;
    }

    /**
     * Stores ONE professional fee per doctor on the saved bill: a doctor's
     * individual fees are merged into a single new BillFee (summed feeValue and
     * feeAdjusted, via {@link #sumFeesByStaff}) attached to the final/temp bill
     * item via referenceBillItem, preserving the manual doctor order via
     * orderNo. A doctor whose summed feeValue AND feeAdjusted both net to ~0
     * (e.g. a fully refunded fee) is skipped entirely — not added to {@code
     * bItem.getProFees()} and not persisted — since there is nothing left to
     * show or pay. The exception is a doctor with a genuine free-of-charge fee
     * ({@link #staffWithFreeOfChargeFees}): they are kept with a zero merged
     * fee flagged {@code freeOfCharge}, so the final bill lists them as
     * "Free of Charge" (issue #24085).
     * <p>
     * The original per-encounter fees are left untouched on their
     * InwardProfessional bills, so doctor-payment/commission reports (which
     * read those bills) stay correct. The merged fees belong to the final bill
     * (InwardFinalBill), so they are distinguishable from the source fees by
     * bill type. When {@code persist} is false (temp preview) the merged fees
     * are kept in memory only.
     */
    private void addMergedDoctorFeesToProFees(List<BillFee> sourceFees, BillItem bItem, boolean persist) {
        Map<Staff, double[]> sums = sumFeesByStaff(sourceFees);
        Set<Staff> freeOfChargeStaff = staffWithFreeOfChargeFees(sourceFees);
        Map<Staff, BillFee> merged = new LinkedHashMap<>();
        for (BillFee bf : feesOrderedByOrderNo(sourceFees)) {
            Staff staff = bf.getStaff();
            if (staff == null || merged.containsKey(staff)) {
                continue;
            }
            double[] sum = sums.get(staff);
            boolean zeroSum = Math.abs(sum[0]) < 0.005 && Math.abs(sum[1]) < 0.005;
            if (zeroSum && !freeOfChargeStaff.contains(staff)) {
                continue;
            }
            BillFee m = new BillFee();
            m.setStaff(staff);
            m.setFee(bf.getFee());
            m.setBill(bItem.getBill());
            m.setBillItem(bItem);
            m.setReferenceBillItem(bItem);
            m.setOrderNo(bf.getOrderNo());
            m.setCreatedAt(new Date());
            m.setCreater(getSessionController().getLoggedUser());
            m.setFeeValue(sum[0]);
            m.setFeeAdjusted(sum[1]);
            m.setFreeOfCharge(zeroSum);
            merged.put(staff, m);
        }
        for (BillFee m : merged.values()) {
            if (persist) {
                getBillFeeFacade().create(m);
                keepSavedFeeInMemory(bItem, m);
            }
            bItem.getProFees().add(m);
        }
    }

    /**
     * Adds a fee that was just saved on its own (create) to the bill item's and
     * the bill's fee lists, which are the owning sides of orphanRemoval. Without
     * this, a later merge of the in-memory bill, whose lists are empty, removes
     * the saved fees from the database as orphans, and the printed final bill
     * has no doctor or room fees.
     */
    static void keepSavedFeeInMemory(BillItem bItem, BillFee fee) {
        if (bItem == null || fee == null) {
            return;
        }
        if (!bItem.getBillFees().contains(fee)) {
            bItem.getBillFees().add(fee);
        }
        Bill bill = bItem.getBill();
        if (bill != null && !bill.getBillFees().contains(fee)) {
            bill.getBillFees().add(fee);
        }
    }

    private void updateProBillFee(BillItem bItem) {
        addMergedDoctorFeesToProFees(getProfesionallFee(), bItem, true);
    }

    private void updateProTempBillFee(BillItem bItem) {
        addMergedDoctorFeesToProFees(getProfesionallFee(), bItem, false);
    }

    private void updateProBillFeeForDocAndNeurses(BillItem bItem) {
        addMergedDoctorFeesToProFees(getDoctorAndNurseFee(), bItem, true);
    }

    private void updateProTempBillFeeForDocAndNeurses(BillItem bItem) {
        addMergedDoctorFeesToProFees(getDoctorAndNurseFee(), bItem, false);
    }

    private void saveRefencePatientRoom(PatientRoom pr) {
        if (pr.getId() == null) {
            getPatientRoomFacade().create(pr);
        } else {
            getPatientRoomFacade().edit(pr);
        }
    }

    private void saveRoomBillFee(List<PatientRoom> patientRooms, BillItem bItem) {
        List<BillFee> list = new ArrayList<>();
        for (PatientRoom pt : patientRooms) {
            BillFee tmp = new BillFee();
            tmp.setBill(bItem.getBill());
            tmp.setBillItem(bItem);

            saveRefencePatientRoom(pt);

            tmp.setReferencePatientRoom(pt);

            if (tmp.getId() == null) {
                getBillFeeFacade().create(tmp);
            } else {
                getBillFeeFacade().edit(tmp);
            }

            list.add(tmp);
            keepSavedFeeInMemory(bItem, tmp);

        }

        // The fees are already on the item and the bill (keepSavedFeeInMemory), so
        // the lists stay in step with the database and a later merge of the bill
        // cannot remove them as orphans.
    }

    private void saveTempRoomBillFee(List<PatientRoom> patientRooms, BillItem bItem) {
        List<BillFee> list = new ArrayList<>();
        for (PatientRoom pt : patientRooms) {
            BillFee tmp = new BillFee();
            tmp.setBill(bItem.getBill());
            tmp.setBillItem(bItem);

            tmp.setReferencePatientRoom(pt);
            list.add(tmp);

        }

        bItem.setBillFees(list);

    }

    /**
     * Guards inward_bill_intrim.xhtml / inward_bill_intrim_estimate.xhtml
     * against being reached (e.g. via browser back/forward or a stale tab)
     * while patientEncounter still points at a baby (child) admission — closes
     * the gap where visiting any Inpatient Dashboard unconditionally mirrors
     * the current admission into patientEncounter, independent of the
     * createIntrimBillTable()/
     * createTablesWithEstimatedProfessionalFees()/navigateToIntrimBillFromPatientProfile()
     * guards. Safe to call on every page load.
     */
    public void redirectIfEncounterIsBabyAdmission() {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc.isPostback()) {
            return;
        }
        if (patientEncounter == null || patientEncounter.getParentEncounter() == null) {
            return;
        }
        try {
            fc.getExternalContext().getFlash().setKeepMessages(true);
            JsfUtil.addErrorMessage("Interim/Estimated bills can only be generated for the parent (mother) encounter. "
                    + "Generate it from the mother's admission — it will automatically include this baby's charges.");
            fc.getExternalContext().redirect(
                    fc.getExternalContext().getRequestContextPath() + "/faces/inward/admission_profile.xhtml");
        } catch (java.io.IOException e) {
            // redirect failed — nothing further we can do at render time
        }
    }

    public String createIntrimBillTable() {
        if (stalePostWasRefused()) {
            return "";
        }
        return underTablesLock(() -> createIntrimBillTableUnderLock());
    }

    private String createIntrimBillTableUnderLock() {
        if (admissionToOpen != null) {
            patientEncounter = admissionToOpen;
            admissionToOpen = null;
        }
        if (patientEncounter == null) {
            JsfUtil.addErrorMessage("No Admission Selected");
            return "";
        }
        if (patientEncounter.getParentEncounter() != null) {
            JsfUtil.addErrorMessage("Interim bills can only be generated for the parent (mother) encounter. "
                    + "Generate it from the mother's admission — it will automatically include this baby's charges.");
            clear();
            return "";
        }
        if (configOptionApplicationController.getBooleanValueByKey("Restrict Access to Intrim Bill if Provisional Bill is Created")) {
            if (admissionController.isAddmissionHaveProvisionalBill((Admission) patientEncounter)) {
                JsfUtil.addErrorMessage("There is a Provisional Bill For This Admission");
                clear();
                return "";
            }
        }
        childPatientEncouters = null;
        createTables();
        return withAdmissionId("/inward/inward_bill_intrim?faces-redirect=true");
    }

    public void createTables() {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> createTablesUnderLock());
    }

    private void createTablesUnderLock() {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        if (recalculateTables()) {
            if (patientEncounter != null) {
                JsfUtil.addSuccessMessage("Recalculated Successfully");
            }
        } else if (patientEncounter != null) {
            JsfUtil.addErrorMessage(ADMISSION_CHANGED_MESSAGE);
        }
    }

    private static final String ADMISSION_CHANGED_MESSAGE = "The admission changed in another tab. Please try again.";

    /**
     * Same as {@link #createTables()} but tells the caller whether the rebuild
     * ran on the admission the bean still holds. Callers that go on to use the
     * tables (new version, settle) must stop on false (#27115). Kept apart from
     * the void createTables(), which pages call as an action.
     *
     * @return false when the page was reloaded or the admission changed during the rebuild
     */
    private boolean createTablesChecked(Long startedEncounterId) {
        return underTablesLock(() -> createTablesCheckedUnderLock(startedEncounterId));
    }

    private boolean createTablesCheckedUnderLock(Long startedEncounterId) {
        if (reloadIfChangedElsewhere()) {
            return false;
        }
        boolean ran = recalculateTables();
        if (ran && isStillOnEncounter(startedEncounterId, "createTablesChecked")) {
            JsfUtil.addSuccessMessage("Recalculated Successfully");
            return true;
        }
        return false;
    }

    /**
     * The Inpatient Dashboard billing panel reads the snapshot stored on the
     * PatientEncounter by updateTotal(). That snapshot is only written when the
     * Interim Bill is opened, so it goes stale after deposits, payments or fees.
     * Recalculate only when a bill newer than the snapshot exists, so an
     * unchanged admission is not recalculated on every dashboard open.
     *
     * @return the encounter to display (a freshly loaded instance when recalculated)
     */
    public PatientEncounter refreshProcessingSnapshotIfStale(PatientEncounter pe) {
        return underTablesLock(() -> refreshProcessingSnapshotIfStaleUnderLock(pe));
    }

    private PatientEncounter refreshProcessingSnapshotIfStaleUnderLock(PatientEncounter pe) {
        if (pe == null || pe.getId() == null || pe.getParentEncounter() != null || pe.isPaymentFinalized()) {
            return pe;
        }
        String jpql = "select count(b) from Bill b left join b.patientEncounter e "
                + " where b.retired=false "
                + " and (e = :pe or e.parentEncounter = :pe) "
                + " and b.createdAt > :since";
        Map<String, Object> params = new HashMap<>();
        params.put("pe", pe);
        params.put("since", pe.getLastProcessAt() != null ? pe.getLastProcessAt() : new Date(0));
        long newerBills = getBillFacade().findLongByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (newerBills == 0) {
            return pe;
        }
        PatientEncounter fresh = getPatientEncounterFacade().find(pe.getId());
        if (fresh == null) {
            fresh = pe;
        }
        setPatientEncounter(fresh);
        childPatientEncouters = null;
        recalculateTables();
        return fresh;
    }

    private boolean recalculateTables() {
        return underTablesLock(() -> recalculateTablesUnderLock());
    }

    private boolean recalculateTablesUnderLock() {
        makeNull();

        if (patientEncounter == null) {
            return false;
        }
        Long startedEncounterId = patientEncounter.getId();

        // Interim discount (#26526): makeNull() cleared it; read it back from the admission.
        restoreInterimDiscount();

        if (childPatientEncouters == null || childPatientEncouters.isEmpty()) {
            childPatientEncouters = getInwardBean().fetchChildPatientEncounter(getPatientEncounter());
        }

        createPatientRooms();
        createPatientItems();

        if (!configOptionApplicationController.getBooleanValueByKey("Medicine, Sort by the type of department that issued it.", false)) {
            pharmacyIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters);
        } else {
            pharmacyIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters);
            etuMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Etu);
            pharmacyMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Pharmacy);
            inwardMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Inward);
            theatreMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Theatre);
            storeMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Store);
            inventryMedicineIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters, DepartmentType.Inventry);
        }

        storeIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.StoreBhtPre, childPatientEncouters);
        departmentBillItems = getInwardBean().createDepartmentBillItemsOptimized(patientEncounter, null, childPatientEncouters);
        additionalChargeBill = getInwardBean().fetchOutSideBill(getPatientEncounter(), childPatientEncouters);
        getInwardBean().setProfesionallFeeAdjusted(getPatientEncounter(), childPatientEncouters);
        getInwardBean().setAssistingFeeAdjusted(getPatientEncounter(), childPatientEncouters);
        getInwardBean().setTechnicianFeeAdjusted(getPatientEncounter(), childPatientEncouters);
        profesionallFee = getInwardBean().createProfesionallFee(getPatientEncounter(), childPatientEncouters);
        doctorAndNurseFee = getInwardBean().createDoctorAndNurseFee(getPatientEncounter(), childPatientEncouters);
        technicianFee = getInwardBean().createTechnicianFee(getPatientEncounter(), childPatientEncouters, estimatedBillView);
        paymentBill = getInwardBean().fetchPaymentBill(getPatientEncounter(), childPatientEncouters);

        if (!createChargeItemTotals() || !isStillOnEncounter(startedEncounterId, "recalculateTables")) {
            // Another request on this session reset or switched the bean meanwhile; it rebuilds the tables itself.
            return false;
        }
        // Before updateTotal(): the saved snapshot and the credit allocations must not use a rejected discount.
        dropInterimDiscountIfAboveCharges();
        recomputeTotals();

        if (patientEncounter != null && patientEncounter.getDateOfDischarge() != null) {
            date = patientEncounter.getDateOfDischarge();
        } else {
            date = null;
        }
        builtForEncounterId = startedEncounterId;
        builtWithEstimatedFees = false;
        return true;
    }

    public void createTablesWithEstimatedProfessionalFees() {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> createTablesWithEstimatedProfessionalFeesUnderLock());
    }

    private void createTablesWithEstimatedProfessionalFeesUnderLock() {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        Date startTime = new Date();
        Date fromDate = null;
        Date toDate = null;

        makeNull();
        estimatedBillView = true;

        if (patientEncounter == null) {
            return;
        }
        Long startedEncounterId = patientEncounter.getId();
        if (patientEncounter.getParentEncounter() != null) {
            JsfUtil.addErrorMessage("Estimated bills can only be generated for the parent (mother) encounter. "
                    + "Generate it from the mother's admission — it will automatically include this baby's charges.");
            clear();
            return;
        }

        if (childPatientEncouters == null || childPatientEncouters.isEmpty()) {
            childPatientEncouters = getInwardBean().fetchChildPatientEncounter(getPatientEncounter());
        }

        createPatientRooms();
        createPatientItems();
        pharmacyIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.PharmacyBhtPre, childPatientEncouters);
        storeIssues = getInwardBean().fetchIssueTable(getPatientEncounter(), BillType.StoreBhtPre, childPatientEncouters);
        departmentBillItems = getInwardBean().createDepartmentBillItemsOptimized(patientEncounter, null, childPatientEncouters);
        additionalChargeBill = getInwardBean().fetchOutSideBill(getPatientEncounter(), childPatientEncouters);
        getInwardBean().setProfesionallFeeAdjusted(getPatientEncounter(), childPatientEncouters);
        getInwardBean().setAssistingFeeAdjusted(getPatientEncounter(), childPatientEncouters);
        getInwardBean().setTechnicianFeeAdjusted(getPatientEncounter(), childPatientEncouters);
        profesionallFee = getInwardBean().createProfesionallFeeEstimated(getPatientEncounter());
        doctorAndNurseFee = getInwardBean().createDoctorAndNurseFee(getPatientEncounter(), childPatientEncouters);
        technicianFee = getInwardBean().createTechnicianFee(getPatientEncounter(), childPatientEncouters, estimatedBillView);
        paymentBill = getInwardBean().fetchPaymentBill(getPatientEncounter(), childPatientEncouters);

        if (!createChargeItemTotals() || !isStillOnEncounter(startedEncounterId, "createTablesWithEstimatedProfessionalFees")) {
            // Another request on this session reset or switched the bean meanwhile; it rebuilds the tables itself.
            return;
        }

        recomputeTotals();

        if (patientEncounter != null && patientEncounter.getDateOfDischarge() != null) {
            date = patientEncounter.getDateOfDischarge();
        } else {
            date = null;
        }
        builtForEncounterId = startedEncounterId;
        builtWithEstimatedFees = true;
    }

    private List<PatientItem> createPatientItems() {
        return underTablesLock(() -> createPatientItemsUnderLock());
    }

    private List<PatientItem> createPatientItemsUnderLock() {
        patientItems = getInwardBean().fetchPatientItem(getPatientEncounter(), childPatientEncouters);

        if (patientItems == null) {
            patientItems = new ArrayList<>();
        }

        // A stopped service shows its saved charge, the figure on its bill. Only a
        // running one is re-priced (in memory, as of now), through the same tiered,
        // foreigner-aware path as a manual stop, so the tab never shows a rate the
        // patient is not charged (#24655).
        Date now = new Date();
        for (PatientItem pi : patientItems) {
            if (pi.getToTime() != null || pi.getFromTime() == null || now.before(pi.getFromTime())) {
                continue;
            }
            if (!(pi.getItem() instanceof TimedItem)
                    || getInwardBean().getAllTimedItemFees((TimedItem) pi.getItem()).isEmpty()) {
                continue;
            }
            PatientEncounter owner = pi.getPatientEncounter() != null
                    ? pi.getPatientEncounter() : getPatientEncounter();
            pi.setServiceValue(getInwardBean().calTotalTimedChargeForItem(
                    (TimedItem) pi.getItem(), pi.getFromTime(), now, owner.isForiegner()));
        }

        return patientItems;
    }

    public List<PatientItem> getPatientItems() {
        if (!tryTablesLockForRender()) {
            // A rebuild in another tab did not finish in time: show the items as they are, never null.
            List<PatientItem> items = patientItems;
            return items != null ? items : new ArrayList<>();
        }
        try {
            if (patientItems == null) {
                patientItems = createPatientItems();
            }
            return patientItems;
        } finally {
            tablesLock().unlock();
        }
    }

    public void finalizeService(PatientItem patientItem) {
        runUnderTablesLock(() -> finalizeServiceUnderLock(patientItem));
    }

    private void finalizeServiceUnderLock(PatientItem patientItem) {
        if (patientItem.getToTime() != null) {
            if (patientItem.getToTime().before(patientItem.getFromTime())) {
                JsfUtil.addErrorMessage("Service Not Finalize check Service Start Time & End Time");
                return;
            }
        }

        if (patientItem.getToTime() == null) {
            patientItem.setToTime(Calendar.getInstance().getTime());
        }

        PatientEncounter owner = patientItem.getPatientEncounter() != null
                ? patientItem.getPatientEncounter() : getPatientEncounter();
        patientItem.setServiceValue(getInwardBean().calTotalTimedChargeForItem(
                (TimedItem) patientItem.getItem(), patientItem.getFromTime(), patientItem.getToTime(), owner.isForiegner()));

        getPatientItemFacade().edit(patientItem);
        syncTimedServiceCharge(patientItem);

        createPatientItems();

    }

    public void makeNull() {
        runUnderTablesLock(() -> makeNullUnderLock());
    }

    private void makeNullUnderLock() {
        editedOnPublishedRows = false;
        builtForEncounterId = null;
        changed = false;
        chargeItemTotals = null;
        packageAllocationsOfRows = null;
        billLevelDiscount = 0;
        billLevelDiscountPercent = 0;
        discountComment = null;
        itemDiscountTotal = 0;
        chargeTypeDiscountTotal = 0;
        grantTotal = 0.0;
        discount = 0.0;
        due = 0.0;
        paid = 0.0;
        profesionallFee = null;
        doctorAndNurseFee = null;
        technicianFee = null;
        patientItems = null;
        paymentBill = null;
        postFinalPaymentBill = null;
        departmentBillItems = null;
        latestCheckedBillItemsByItem = null;
        printPreview = false;
        current = null;
        finalBillPdfSnapshotCacheEntry = null;
        tmpPI = null;
        currentTime = null;
        toTime = null;
        patientRooms = null;
        creditCompanyAllocations = null;
        newEncounterCreditCompany = null;
        estimatedBillView = false;

        etuMedicineIssues = null;
        pharmacyMedicineIssues = null;
        inwardMedicineIssues = null;
        theatreMedicineIssues = null;
        storeMedicineIssues = null;
        inventryMedicineIssues = null;
    }

    public void onInstitutionChange() {
        runUnderTablesLock(() -> onInstitutionChangeUnderLock());
    }

    private void onInstitutionChangeUnderLock() {
        patientEncounter = null;
        billBhtController.resetBillData();
        makeNull();
    }

    public void clear() {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> clearUnderLock());
    }

    private void clearUnderLock() {
        patientEncounter = null;
        admissionToOpen = null;
        institution = sessionController.getInstitution();
        makeNull();
    }

    public List<Admission> completeAdmissionNotFinalized(String query) {
        return admissionController.completePatientNotFinalizedByInstitution(query, institution);
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public List<BillItem> getSummaryOfDoctorChargers(List<BillItem> bi, PatientEncounter pe) {
        return getSummaryOfDoctorChargers(bi, pe, true);
    }

    /**
     * Same as {@link #getSummaryOfDoctorChargers(List, PatientEncounter)}, but lets
     * a caller exclude ProfessionalCharge from the aggregation — needed by the
     * Hospital Copy print (showProfessional=false), whose printed Total uses
     * {@code Bill.hospitalFee}, which itself excludes ProfessionalCharge. Without
     * this, aggregating ProfessionalCharge in unconditionally on that copy makes
     * the printed charge rows sum to more than the printed Total (found in
     * review). DoctorAndNurses is always included regardless — it IS part of
     * {@code hospitalFee}.
     */
    public List<BillItem> getSummaryOfDoctorChargers(List<BillItem> bi, PatientEncounter pe, boolean includeProfessionalCharge) {
        List<BillItem> newBillItems = new ArrayList<>();
        // LinkedHashMap preserves first-appearance order of each staff member, which follows
        // the orderNo ordering of proFees, so the manual drag order survives in this layout too.
        Map<Staff, BillFee> staffFeeMap = new LinkedHashMap<>();
        double totalFee = 0.0;

        for (BillItem i : bi) {
            boolean isProfessionalCharge = i.getInwardChargeType() == InwardChargeType.ProfessionalCharge;
            boolean isDoctorAndNurses = i.getInwardChargeType() == InwardChargeType.DoctorAndNurses;
            // A ProfessionalCharge line whose only doctors are free of charge
            // totals 0 but must still be listed (issue #24085).
            if ((isProfessionalCharge || isDoctorAndNurses)
                    && (includeProfessionalCharge || !isProfessionalCharge)
                    && (i.getAdjustedValue() != 0 || i.isHasFreeOfChargeProFee())) {
//                System.out.println("i = " + i);
//                System.out.println("i.getInwardChargeType() = " + i.getInwardChargeType());

                if (i.getProFees() == null) {
                    List<BillFee> docAndNurseFee = new ArrayList<>();
                    for (BillFee bf : getInwardBean().createDoctorAndNurseFee(pe, childPatientEncouters)) {
                        bf.setFeeAdjusted(bf.getFeeValue());
                        docAndNurseFee.add(bf);
                        i.setProFees(docAndNurseFee);
                    }
                }

                for (BillFee bf : i.getProFees()) {
                    Staff staff = bf.getStaff();
//                    System.out.println("staff = " + staff.getPerson().getNameWithTitle());
//                    System.out.println("bf.fee = " + bf.getFeeAdjusted());
//                    System.out.println("bf.feeV = " + bf.getFeeValue());

                    if (staffFeeMap.containsKey(staff)) {
                        if (bf.getFeeAdjusted() > 0) {
                            staffFeeMap.get(staff).setFeeAdjusted(staffFeeMap.get(staff).getFeeAdjusted() + bf.getFeeAdjusted());
                        } else {
                            staffFeeMap.get(staff).setFeeAdjusted(staffFeeMap.get(staff).getFeeAdjusted() + bf.getFeeValue());
                        }
                        if (bf.isFreeOfCharge()) {
                            staffFeeMap.get(staff).setFreeOfCharge(true);
                        }
                    } else {
                        BillFee newBillFee = new BillFee();
                        newBillFee.setStaff(staff);
                        if (bf.getFeeAdjusted() > 0) {
                            newBillFee.setFeeAdjusted(bf.getFeeAdjusted());
                        } else {
                            newBillFee.setFeeAdjusted(bf.getFeeValue());
                        }
                        newBillFee.setFreeOfCharge(bf.isFreeOfCharge());

                        staffFeeMap.put(staff, newBillFee);
                    }
                }

                totalFee += i.getAdjustedValue();
            }
        }

        List<BillFee> proFees = new ArrayList<>(staffFeeMap.values());

        if (!proFees.isEmpty()) {
            BillItem newBillItem = new BillItem();
            newBillItem.setInwardChargeType(InwardChargeType.ProfessionalCharge);
            newBillItem.setProFees(proFees);
            newBillItem.setAdjustedValue(totalFee);
            newBillItems.add(newBillItem);
        }

        return newBillItems;
    }

    /**
     * Pure grouping/summing algorithm behind the "Bundled Custom 1" Final Bill
     * format (configurable charge-type grouping, #23340 follow-up). Kept
     * static and free of CDI-injected fields so it is directly unit-testable
     * (see BhtSummeryControllerBundledRowsTest), following the same pattern as
     * InwardProfessionalFeeSummaryController's static summary methods.
     *
     * <p>{@code groupByType}, {@code orderByType}, and {@code labelByType}
     * must share the same key set. A charge type <b>absent</b> from
     * {@code groupByType} is excluded from this bundled view entirely — its
     * BillItems are silently skipped (this is how callers keep charge types
     * with their own special rendering, like ProfessionalCharge, out of the
     * generic row list). A charge type <b>present</b> with a blank (after
     * trim) group value prints as its own row, labeled via
     * {@code labelByType}. Charge types sharing the same non-blank group text
     * are summed into one row labeled with that group text.
     *
     * <p>Rows whose final amount is exactly {@code 0.0} are dropped. The
     * result is sorted ascending by order; a grouped row's order is the
     * minimum {@code orderByType} value among its members.
     */
    public static List<FinalBillPrintRowDTO> buildBundledRows(
            List<BillItem> billItems,
            Map<InwardChargeType, String> groupByType,
            Map<InwardChargeType, Integer> orderByType,
            Map<InwardChargeType, String> labelByType) {
        return buildBundledRows(billItems, groupByType, orderByType, labelByType, BillItem::getAdjustedValue);
    }

    /** Same as above, with the amount to print for each line given by {@code amountOf}. */
    static List<FinalBillPrintRowDTO> buildBundledRows(
            List<BillItem> billItems,
            Map<InwardChargeType, String> groupByType,
            Map<InwardChargeType, Integer> orderByType,
            Map<InwardChargeType, String> labelByType,
            java.util.function.ToDoubleFunction<BillItem> amountOf) {

        Map<InwardChargeType, Double> totalsByType = new java.util.EnumMap<>(InwardChargeType.class);
        if (billItems != null) {
            for (BillItem bi : billItems) {
                InwardChargeType type = bi == null ? null : bi.getInwardChargeType();
                if (type == null || !groupByType.containsKey(type)) {
                    continue;
                }
                totalsByType.merge(type, amountOf.applyAsDouble(bi), Double::sum);
            }
        }

        List<FinalBillPrintRowDTO> individualRows = new ArrayList<>();
        Map<String, Double> groupedTotals = new LinkedHashMap<>();
        Map<String, Integer> groupedOrder = new LinkedHashMap<>();

        for (Map.Entry<InwardChargeType, Double> entry : totalsByType.entrySet()) {
            InwardChargeType type = entry.getKey();
            double amount = entry.getValue();
            String rawGroup = groupByType.get(type);
            String group = rawGroup == null ? "" : rawGroup.trim();
            int order = orderByType.getOrDefault(type, Integer.MAX_VALUE);

            if (group.isEmpty()) {
                String label = labelByType.getOrDefault(type, type.getLabel());
                individualRows.add(new FinalBillPrintRowDTO(label, amount, order));
            } else {
                groupedTotals.merge(group, amount, Double::sum);
                groupedOrder.merge(group, order, Math::min);
            }
        }

        // Merge on the FINAL printed label, not on the group key alone: an
        // ungrouped charge type whose own label already reads the same as a
        // group ("Room Charges" the charge type vs "Room Charges" the group)
        // would otherwise print as a second, visually identical line that no
        // one reading the bill can tell apart — which is exactly what COOP hit
        // after grouping two of three room-related charge types and leaving
        // RoomCharges itself ungrouped. Two rows carrying the same label are
        // indistinguishable on paper, so they are always one row.
        Map<String, Double> amountByLabel = new LinkedHashMap<>();
        Map<String, Integer> orderByLabel = new LinkedHashMap<>();
        for (FinalBillPrintRowDTO row : individualRows) {
            amountByLabel.merge(row.getLabel(), row.getAmount(), Double::sum);
            orderByLabel.merge(row.getLabel(), row.getOrder(), Math::min);
        }
        for (Map.Entry<String, Double> entry : groupedTotals.entrySet()) {
            String group = entry.getKey();
            amountByLabel.merge(group, entry.getValue(), Double::sum);
            orderByLabel.merge(group, groupedOrder.get(group), Math::min);
        }

        List<FinalBillPrintRowDTO> rows = new ArrayList<>();
        for (Map.Entry<String, Double> entry : amountByLabel.entrySet()) {
            rows.add(new FinalBillPrintRowDTO(entry.getKey(), entry.getValue(),
                    orderByLabel.get(entry.getKey())));
        }

        rows.removeIf(row -> Math.abs(row.getAmount()) < 0.005);
        rows.sort(Comparator.comparingInt(FinalBillPrintRowDTO::getOrder));
        return rows;
    }

    /**
     * CDI-aware wrapper around {@link #buildBundledRows}, used by
     * finalBillBundledCustom1.xhtml. Deliberately excludes ProfessionalCharge,
     * DoctorAndNurses and TechnicianAndParamedicalCharge from the charge-type
     * universe passed to buildBundledRows — those three are always printed
     * separately with their per-staff fee breakdown (see the composite),
     * never folded into a generic summed row, so their BillItems must not
     * double-count here. TechnicianAndParamedicalCharge was missing from this
     * exclusion until #24209 — it fell into the generic bucket and printed
     * with no staff name, unlike its two sibling professional-fee types.
     */
    public List<FinalBillPrintRowDTO> getBundledFinalBillRows(Bill bill) {
        List<BillItem> items = bill == null ? new ArrayList<>() : bill.getBillItems();

        // Only resolve config for charge types actually present on this bill —
        // NOT all 187 InwardChargeType values. buildBundledRows already treats a
        // type absent from groupByType as "skip its items", so this is behavior-
        // identical, but avoids up to ~560 ConfigOptionApplicationController
        // getter calls (and, worse, a synchronized full-cache reload per lazily-
        // created ConfigOption row) on every print of a hospital that has never
        // opened the Charge Type Labels admin page (found in final review).
        java.util.Set<InwardChargeType> presentTypes = java.util.EnumSet.noneOf(InwardChargeType.class);
        if (items != null) {
            for (BillItem bi : items) {
                InwardChargeType type = bi == null ? null : bi.getInwardChargeType();
                if (type != null) {
                    presentTypes.add(type);
                }
            }
        }

        Map<InwardChargeType, String> groupByType = new java.util.EnumMap<>(InwardChargeType.class);
        Map<InwardChargeType, Integer> orderByType = new java.util.EnumMap<>(InwardChargeType.class);
        Map<InwardChargeType, String> labelByType = new java.util.EnumMap<>(InwardChargeType.class);

        for (InwardChargeType type : presentTypes) {
            if (type == InwardChargeType.ProfessionalCharge || type == InwardChargeType.DoctorAndNurses
                    || type == InwardChargeType.TechnicianAndParamedicalCharge) {
                continue;
            }
            groupByType.put(type, configOptionApplicationController.getInwardChargeTypeFinalBillGroup(type));
            orderByType.put(type, configOptionApplicationController.getInwardChargeTypeFinalBillOrder(type));
            // Final-bill-specific resolver: keeps the legacy per-hospital charge
            // type names the non-bundled Final Bill already prints, so turning
            // bundling on changes grouping only, never row names. See
            // ConfigOptionApplicationController#getInwardChargeTypeFinalBillLabel.
            labelByType.put(type, configOptionApplicationController.getInwardChargeTypeFinalBillLabel(type));
        }

        return buildBundledRows(items, groupByType, orderByType, labelByType, this::printedLineAmount);
    }

    public String navigateToIntrimBill() {
        return underTablesLock(() -> navigateToIntrimBillUnderLock());
    }

    private String navigateToIntrimBillUnderLock() {
        patientEncounter = null;
        admissionToOpen = null;
        institution = sessionController.getInstitution();
        makeNull();
        return "/inward/inward_bill_intrim?faces-redirect=true";
    }

    /**
     * The admission as the database has it now. A receipt or profile page
     * holds its own copy, which can be older than the database; the Interim
     * Bill must not start from it (#26394). Returns the given copy when it is
     * not saved yet or cannot be read.
     */
    private PatientEncounter freshAdmission(PatientEncounter pe) {
        if (pe == null || pe.getId() == null) {
            return pe;
        }
        PatientEncounter fresh = getPatientEncounterFacade().findWithoutCache(pe.getId());
        return fresh != null ? fresh : pe;
    }

    public String navigateToIntrimBillFromPatientProfile() {
        return navigateToIntrimBillFromPatientProfile(requestParameterAsLong("admissionId"));
    }

    /**
     * Opens the Interim Bill for the admission the clicked page passed in the request
     * (the id the page rendered); the bean's own admission is not trusted, because
     * another tab of the same login can have changed it.
     */
    String navigateToIntrimBillFromPatientProfile(Long admissionId) {
        return underTablesLock(() -> {
            if (!selectPassedAdmission(admissionId)) {
                return "";
            }
            return navigateToIntrimBillFromPatientProfileUnderLock();
        });
    }

    /** Sets the bean's admission from the passed id and drops rows built for another admission. */
    private boolean selectPassedAdmission(Long admissionId) {
        if (admissionId == null) {
            return true;
        }
        PatientEncounter passed = getPatientEncounterFacade().findWithoutCache(admissionId);
        if (passed == null) {
            JsfUtil.addErrorMessage("No saved admission selected. Open the patient's admission from the admission list.");
            return false;
        }
        setPatientEncounterUnderLock(passed);
        makeNull();
        return true;
    }

    private String navigateToIntrimBillFromPatientProfileUnderLock() {
        if (patientEncounter == null || patientEncounter.getId() == null) {
            JsfUtil.addErrorMessage("No saved admission selected. Open the patient's admission from the admission list.");
            return "";
        }
        patientEncounter = freshAdmission(patientEncounter);
        if (patientEncounter != null && patientEncounter.getParentEncounter() != null) {
            JsfUtil.addErrorMessage("Interim bills can only be generated for the parent (mother) encounter. "
                    + "Generate it from the mother's admission — it will automatically include this baby's charges.");
            clear();
            return "";
        }
        childPatientEncouters = null;
        createTables();
        return withAdmissionId("/inward/inward_bill_intrim?faces-redirect=true");
    }

    public String navigateToIntrimBillRefresh() {
        return underTablesLock(() -> navigateToIntrimBillRefreshUnderLock());
    }

    private String navigateToIntrimBillRefreshUnderLock() {
        if (inwardPaymentController.getCurrent() != null
                && inwardPaymentController.getCurrent().getPatientEncounter() != null) {
            this.patientEncounter = freshAdmission(inwardPaymentController.getCurrent().getPatientEncounter());
        }
        childPatientEncouters = null;
        createTables();
        return withAdmissionId("/inward/inward_bill_intrim?faces-redirect=true");
    }

    public String navigateToIntrimBillRefreshFromRefund() {
        return underTablesLock(() -> navigateToIntrimBillRefreshFromRefundUnderLock());
    }

    private String navigateToIntrimBillRefreshFromRefundUnderLock() {
        if (inwardRefundController.getCurrent() != null
                && inwardRefundController.getCurrent().getPatientEncounter() != null) {
            this.patientEncounter = freshAdmission(inwardRefundController.getCurrent().getPatientEncounter());
        }
        childPatientEncouters = null;
        createTables();
        return withAdmissionId("/inward/inward_bill_intrim?faces-redirect=true");
    }

    /**
     * Interim Bill button on the Post Final Payment receipt. Takes the
     * admission from the post-final payment just saved, not from the Make a
     * Payment bean, which may hold a different admission (issue #24255).
     * With no admission it stops rather than fall back to whatever admission
     * this session bean already holds.
     */
    public String navigateToIntrimBillRefreshFromPostFinalPayment() {
        return underTablesLock(() -> navigateToIntrimBillRefreshFromPostFinalPaymentUnderLock());
    }

    private String navigateToIntrimBillRefreshFromPostFinalPaymentUnderLock() {
        PatientEncounter pe = freshAdmission(postFinalBillInwardPaymentController.getCurrent().getPatientEncounter());
        if (pe == null) {
            JsfUtil.addErrorMessage("No Admission Selected");
            return "";
        }
        this.patientEncounter = pe;
        childPatientEncouters = null;
        createTables();
        return withAdmissionId("/inward/inward_bill_intrim?faces-redirect=true");
    }

    /**
     * Interim Bill button on the Inward Deposit receipt. Takes the
     * admission from the deposit just saved, not from the Make a
     * Payment bean, which may hold a different admission (issue #24266).
     * With no admission it stops rather than fall back to whatever admission
     * this session bean already holds.
     */
    public String navigateToIntrimBillRefreshFromDeposit() {
        return underTablesLock(() -> navigateToIntrimBillRefreshFromDepositUnderLock());
    }

    private String navigateToIntrimBillRefreshFromDepositUnderLock() {
        PatientEncounter pe = inwardDepositController.getCurrent() == null ? null : freshAdmission(inwardDepositController.getCurrent().getPatientEncounter());
        if (pe == null) {
            JsfUtil.addErrorMessage("No Admission Selected");
            return "";
        }
        // Refuse a baby admission before createTables() saves anything for it
        if (pe.getParentEncounter() != null) {
            JsfUtil.addErrorMessage("Interim bills can only be generated for the parent (mother) encounter. "
                    + "Generate it from the mother's admission — it will automatically include this baby's charges.");
            return "";
        }
        this.patientEncounter = pe;
        childPatientEncouters = null;
        createTables();
        return withAdmissionId("/inward/inward_bill_intrim?faces-redirect=true");
    }

    public String toIntrimBillclear() {
        return underTablesLock(() -> toIntrimBillclearUnderLock());
    }

    private String toIntrimBillclearUnderLock() {
        patientEncounter = null;
        makeNull();
        return "/inward/inward_bill_intrim?faces-redirect=true";
    }

    public void updateAdmissionFee(AdmissionType at) {
        runUnderTablesLock(() -> updateAdmissionFeeUnderLock(at));
    }

    private void updateAdmissionFeeUnderLock(AdmissionType at) {
        if (reloadIfChangedElsewhere()) {
            return;
        }
        getAdmissionTypeFacade().edit(at);
        createTables();
    }

    public PatientEncounter getPatientEncounter() {
        return patientEncounter;
    }

    public PatientEncounter getAdmissionToOpen() {
        return admissionToOpen;
    }

    public void setAdmissionToOpen(PatientEncounter admissionToOpen) {
        this.admissionToOpen = admissionToOpen;
    }

    public List<EncounterCreditCompany> getEncounterCreditCompanys() {
        if (patientEncounter == null) {
            return new ArrayList<>();
        }
        return fillCreditCompaniesByPatient(patientEncounter);
    }

    public void setPatientEncounter(PatientEncounter patientEncounter) {
        runUnderTablesLock(() -> setPatientEncounterUnderLock(patientEncounter));
    }

    private void setPatientEncounterUnderLock(PatientEncounter patientEncounter) {
//        makeNull();
        Long previousId = this.patientEncounter == null ? null : this.patientEncounter.getId();
        Long newId = patientEncounter == null ? null : patientEncounter.getId();
        if (!java.util.Objects.equals(previousId, newId)) {
            // The six Medicine Issue lists (and childPatientEncouters) are lazily
            // recomputed by their getters (see getEtuMedicineIssues() etc.) so the
            // Interim Bill page still populates even when createTables() is skipped
            // (issue #23350). That lazy-init means a stale, non-null list from a
            // previously viewed encounter would otherwise leak into this encounter's
            // view instead of being recomputed - clear them here whenever the
            // encounter actually changes.
            etuMedicineIssues = null;
            pharmacyMedicineIssues = null;
            inwardMedicineIssues = null;
            theatreMedicineIssues = null;
            storeMedicineIssues = null;
            inventryMedicineIssues = null;
            childPatientEncouters = null;
            editedOnPublishedRows = false;
        }
        this.patientEncounter = patientEncounter;
        invalidateUnifiedGanttBarsCache();
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    private List<PatientRoom> createPatientRooms() {
        return underTablesLock(() -> createPatientRoomsUnderLock());
    }

    private List<PatientRoom> createPatientRoomsUnderLock() {

        patientRooms = getInwardBean().fetchPatientRoomAll(getPatientEncounter(), childPatientEncouters);

        setPatientRoomData();
        // totalLinen = getInwardBean().calTotalLinen(tmp);
        syncCurrentPatientRoom();

        return patientRooms;
    }

    /**
     * Points the session admission's currentPatientRoom at the room the database
     * holds as current, using the row object shown in {@link #patientRooms}.
     *
     * <p>The session admission keeps its own copy of the current room. A room
     * edited on Patient Room Details (opened from the Interim Bill) or changed
     * through another controller is saved on a different object, so the Interim
     * Bill header and the Final Bill built from this admission kept showing the
     * old room (issue #24688). Reusing the displayed row means later edits to
     * that row also reach the admission.
     */
    private void syncCurrentPatientRoom() {
        PatientEncounter encounter = getPatientEncounter();
        if (encounter == null || encounter.getId() == null) {
            return;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("id", encounter.getId());
        long currentRoomId = getPatientEncounterFacade().findLongByJpql(
                "select pe.currentPatientRoom.id from PatientEncounter pe where pe.id = :id", m);
        if (currentRoomId == 0L) {
            return;
        }
        PatientRoom current = null;
        if (patientRooms != null) {
            for (PatientRoom pr : patientRooms) {
                if (pr != null && pr.getId() != null && pr.getId() == currentRoomId) {
                    current = pr;
                    break;
                }
            }
        }
        if (current == null) {
            current = getPatientRoomFacade().find(currentRoomId);
        }
        if (current != null) {
            encounter.setCurrentPatientRoom(current);
        }
    }

    private void setPatientRoomData() {
        // Shared with the inward charge aggregation service, so the Invoice
        // Journal and debtor reports price rooms the same way (issue #24717).
        List<PatientRoomTimedItemCharge> timedCharges = inwardRoomChargeCalculationService.recalculate(patientRooms, getPatientEncounter());
        for (PatientRoom p : patientRooms) {
            getPatientRoomFacade().edit(p);
        }
        for (PatientRoomTimedItemCharge tc : timedCharges) {
            patientRoomTimedItemChargeFacade.edit(tc);
        }
    }

    public PatientRoomFacade getPatientRoomFacade() {
        return patientRoomFacade;
    }

    public void setPatientRoomFacade(PatientRoomFacade patientRoomFacade) {
        this.patientRoomFacade = patientRoomFacade;
    }

    @EJB
    private DepartmentFacade departmentFacade;
    @EJB
    private ItemFacade itemFacade;

    public ServiceFacade getServiceFacade() {
        return serviceFacade;
    }

    public void setServiceFacade(ServiceFacade serviceFacade) {
        this.serviceFacade = serviceFacade;
    }

    public List<BillFee> getProfesionallFee() {
        if (profesionallFee == null) {
            profesionallFee = getInwardBean().createProfesionallFee(getPatientEncounter(), childPatientEncouters);
        }
        return profesionallFee;
    }

    public void setProfesionallFee(List<BillFee> profesionallFee) {
        this.profesionallFee = profesionallFee;
    }

    /**
     * Invalidates the cached Professional Fees tab list so the next call to
     * {@link #getProfesionallFee()} re-queries the database. This bean is
     * @SessionScoped and many pages navigate directly to inward_bill_intrim.xhtml
     * without calling {@link #createTables()}, so professional fees added from
     * elsewhere (e.g. the surgery professional fee bill) would otherwise never
     * appear until some unrelated action happened to reset the cache. See
     * issue #20146.
     */
    public void refreshProfesionallFee() {
        profesionallFee = null;
        doctorAndNurseFee = null;
        technicianFee = null;
    }

    public List<Bill> getPaymentBill() {
        if (paymentBill == null) {
            paymentBill = getInwardBean().fetchPaymentBill(getPatientEncounter(), childPatientEncouters);
        }
        return paymentBill;
    }

    public void setPaymentBill(List<Bill> paymentBill) {
        this.paymentBill = paymentBill;
    }

    public List<Bill> getPostFinalPaymentBill() {
        if (postFinalPaymentBill == null) {
            postFinalPaymentBill = getInwardBean().fetchPostFinalPaymentBill(getPatientEncounter(), childPatientEncouters);
        }
        return postFinalPaymentBill;
    }

    public void setPostFinalPaymentBill(List<Bill> postFinalPaymentBill) {
        this.postFinalPaymentBill = postFinalPaymentBill;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public double getPaid() {
        return totalForRender(() -> paid, last -> last.paid);
    }

    public void setPaid(double paid) {
        this.paid = paid;
    }

    public void calFinalValue() {
        runUnderTablesLock(this::calFinalValueUnderLock);
    }

    private void calFinalValueUnderLock() {
        // Add / refresh the computed VAT row first, from the rows' net after
        // discounts, so every total below (and the due) includes it (#17491).
        applyComputedVat(getChargeItemTotals());
        // Sum into locals and set the fields once, so a page never reads a half-built total (#27115).
        double sumTotal = 0;
        double sumItemDiscount = 0;
        double sumChargeTypeDiscount = 0;
        double sumAdjusted = 0;
        double sumGross = 0;
        double sumMargin = 0;
        double sumVat = 0;
        for (ChargeItemTotal c : getChargeItemTotals()) {
            sumTotal += c.getTotal();
            sumItemDiscount += c.getDiscount();
            sumChargeTypeDiscount += c.getChargeTypeDiscount();
            sumAdjusted += c.getAdjustedTotal();
            sumGross += c.getGross();
            sumMargin += c.getMargin();
            sumVat += c.getVat();
        }
        grantTotal = sumTotal;
        itemDiscountTotal = sumItemDiscount;
        chargeTypeDiscountTotal = sumChargeTypeDiscount;
        adjustedTotal = sumAdjusted;
        grossTotal = sumGross;
        marginTotal = sumMargin;
        vatTotal = sumVat;
        discount = itemDiscountTotal + chargeTypeDiscountTotal + billLevelDiscount;
    }

    double adjustedTotal = 0;
    double grossTotal = 0;
    double marginTotal = 0;
    double vatTotal = 0;
    /**
     * Adds (or refreshes, or removes) the single ComputedVAT row (issue #17491).
     * <p>
     * VAT = sum over rows with a rate above 0 ("Inward VAT Percentage - &lt;type
     * name&gt;", set on the Inward Charge Type Labels page) of
     * round2(taxable base &times; rate / 100). The new row is an ordinary charge
     * row, so the grand total, net total, due, credit-company split and the
     * final bill items all include it without any special handling. With every
     * rate at 0 no row exists and nothing changes.
     * <p>
     * Tax rules:
     * <ol>
     * <li>Package-covered rows (held at the package's fixed allocated price)
     * are not taxed.</li>
     * <li>VAT is calculated after discounts: the base is the row net (total
     * less item and charge-type discounts) less the row's share of the
     * bill-level discount. That one discount is spread over all rows of discountable
     * charge types (taxed or not, never the VAT row; a type that is not discountable
     * gets no share, #26527) in proportion to each row's net; a row's share falls
     * on its taxable part only: share &times; (net - own-VAT items) / net. The base never
     * goes below 0.</li>
     * <li>Items that already carry their own VAT (service items, and staff
     * fees with a fee VAT other than 0) are left out of the base; the other items
     * of the same row stay taxed. See {@link ChargeItemTotal#getOwnVatItemsAmount()}.</li>
     * <li>Package excess is taxable: it sits in its own PackageExcessCharges
     * row, which is not package-covered, so rule 1 does not skip it.</li>
     * </ol>
     * The ComputedVAT row itself is never taxed.
     * <p>
     * Idempotent: it is called from {@link #calFinalValue()} on every
     * recalculation, reuses the existing ComputedVAT row (keeping its comment)
     * and replaces its amount, so the VAT is never counted twice.
     */
    private void applyComputedVat(List<ChargeItemTotal> rows) {
        if (rows == null) {
            return;
        }
        ChargeItemTotal vatRow = null;
        for (java.util.Iterator<ChargeItemTotal> it = rows.iterator(); it.hasNext();) {
            ChargeItemTotal row = it.next();
            if (row.getInwardChargeType() == InwardChargeType.ComputedVAT) {
                if (vatRow == null) {
                    vatRow = row;
                } else {
                    it.remove();
                }
            }
        }

        // Sum of the nets of every discountable non-VAT row (taxed or not): the
        // divisor for spreading the bill-level discount (rule 2). A charge type
        // that is not discountable gets no share (#26527).
        BigDecimal sumOfNets = discountableNetOf(rows);
        BigDecimal billDiscountExact = BigDecimal.valueOf(billLevelDiscount);

        Map<InwardChargeType, Double> packageAllocations = null;
        BigDecimal vatSumExact = BigDecimal.ZERO;
        for (ChargeItemTotal row : rows) {
            InwardChargeType type = row.getInwardChargeType();
            if (type == InwardChargeType.ComputedVAT) {
                continue;
            }
            double rate = configOptionApplicationController.getInwardVatPercentage(type);
            if (rate <= 0) {
                continue;
            }
            BigDecimal net = rowNetForVat(row);
            if (net.signum() <= 0) {
                continue;
            }
            if (getPatientEncounter() != null && getPatientEncounter().getInpatientPackage() != null) {
                if (packageAllocations == null) {
                    packageAllocations = packageAllocationsOfRows != null ? packageAllocationsOfRows
                            : resolvePackageChargeTypeAllocationsIfApplicable(getPatientEncounter().getInpatientPackage(), getPatientEncounter());
                }
                if (packageAllocations.containsKey(type)) {
                    continue;
                }
            }
            // The share uses the row's full net, not the reduced base.
            BigDecimal share = InwardDiscountableSpread.share(billDiscountExact, net,
                    configOptionApplicationController.isInwardChargeTypeDiscountable(type), sumOfNets);
            BigDecimal base = InwardVatCalculator.taxableBase(net, BigDecimal.valueOf(row.getOwnVatItemsAmount()), share);
            vatSumExact = vatSumExact.add(InwardVatCalculator.vatOnBase(base, rate));
        }
        double vatSum = vatSumExact.doubleValue();

        if (vatSum <= 0) {
            if (vatRow != null) {
                rows.remove(vatRow);
            }
            return;
        }
        if (vatRow == null) {
            vatRow = new ChargeItemTotal();
            vatRow.setInwardChargeType(InwardChargeType.ComputedVAT);
            rows.add(vatRow);
        }
        vatRow.setTotal(vatSum);
        vatRow.setGross(0.0);
        vatRow.setVat(vatSum);
        vatRow.setDiscount(0.0);
        vatRow.setChargeTypeDiscount(0.0);
        vatRow.setMargin(0.0);
        vatRow.setAdjustedTotal(vatSum);
    }

    /**
     * Sum of the nets (above zero) of the rows whose charge type is discountable,
     * never counting the VAT row: the most a bill-level discount may be (#26527).
     */
    private BigDecimal discountableNetOf(List<ChargeItemTotal> rows) {
        BigDecimal sum = BigDecimal.ZERO;
        if (rows == null) {
            return sum;
        }
        for (ChargeItemTotal row : rows) {
            InwardChargeType type = row.getInwardChargeType();
            if (type == InwardChargeType.ComputedVAT) {
                continue;
            }
            sum = sum.add(InwardDiscountableSpread.eligibleNet(rowNetForVat(row),
                    configOptionApplicationController.isInwardChargeTypeDiscountable(type)));
        }
        return sum;
    }

    /**
     * Row net used by the VAT: total less item and charge-type discounts. Built
     * from decimal operands so 1.15 - 0.10 is exactly 1.05, not 1.0499999999999998.
     */
    private static BigDecimal rowNetForVat(ChargeItemTotal row) {
        return BigDecimal.valueOf(row.getTotal())
                .subtract(BigDecimal.valueOf(row.getDiscount()))
                .subtract(BigDecimal.valueOf(row.getChargeTypeDiscount()));
    }

    /**
     * Charges total before the computed VAT row: the figure a bill-level
     * discount may not exceed (the VAT itself falls when the discount rises).
     */
    private double chargesTotalBeforeVat() {
        double vatRowTotal = 0;
        if (chargeItemTotals != null) {
            for (ChargeItemTotal c : chargeItemTotals) {
                if (c.getInwardChargeType() == InwardChargeType.ComputedVAT) {
                    vatRowTotal += c.getTotal();
                }
            }
        }
        return grantTotal - vatRowTotal;
    }

    /** Reloads the paid totals from the payments in the database. */
    void refreshPaidFromDatabase() {
        paidByPatient = getInwardBean().getPaidByPatientValue(getPatientEncounter());
        paidByCompany = getInwardBean().getPaidByCompanyValue(getPatientEncounter());
        paid = paidByPatient + paidByCompany;
    }

    /**
     * Re-runs the totals (and so the VAT row, which depends on the bill-level
     * discount) after billLevelDiscount changed, then refreshes discount and due.
     */
    private void recalculateAfterBillLevelDiscountChange() {
        runUnderTablesLock(() -> recalculateAfterBillLevelDiscountChangeUnderLock());
    }

    private void recalculateAfterBillLevelDiscountChangeUnderLock() {
        recountAfterBillLevelDiscountChange();
        publishTotals();
    }

    /**
     * The recount of recalculateAfterBillLevelDiscountChange() without the
     * publish. For steps inside a rebuild: the rebuild publishes once, at its
     * end, so a page never shows totals counted before the payments reload (#27115).
     * Call with tablesLock held.
     */
    private void recountAfterBillLevelDiscountChange() {
        calFinalValue();
        if (configOptionApplicationController.getBooleanValueByKey("Allow Final Bill Total Without Restrictions & Price Difference")) {
            grantTotal = adjustedTotal;
        }
        due = (grantTotal - discount) - paid;
    }

    public double getGrantTotal() {
        return totalForRender(() -> grantTotal, last -> last.grantTotal);
    }

    public void setGrantTotal(double grantTotal) {
        this.grantTotal = grantTotal;
    }

    public double getDiscount() {
        return totalForRender(() -> discount, last -> last.discount);
    }

    public void setDiscount(double discount) {
        this.discount = discount;
    }

    public String getDiscountComment() {
        return discountComment;
    }

    public void setDiscountComment(String discountComment) {
        this.discountComment = discountComment;
    }

    public double getBillLevelDiscount() {
        return totalForRender(() -> billLevelDiscount, last -> last.billLevelDiscount);
    }

    public double getBillLevelDiscountPercent() {
        return billLevelDiscountPercent;
    }

    public void setBillLevelDiscountPercent(double billLevelDiscountPercent) {
        runUnderTablesLock(() -> setBillLevelDiscountPercentUnderLock(billLevelDiscountPercent));
    }

    private void setBillLevelDiscountPercentUnderLock(double billLevelDiscountPercent) {
        this.billLevelDiscountPercent = billLevelDiscountPercent;
    }

    public void setBillLevelDiscount(double billLevelDiscount) {
        runUnderTablesLock(() -> setBillLevelDiscountUnderLock(billLevelDiscount));
    }

    private void setBillLevelDiscountUnderLock(double billLevelDiscount) {
        this.billLevelDiscount = billLevelDiscount;
    }

    public double getItemDiscountTotal() {
        return totalForRender(() -> itemDiscountTotal, last -> last.itemDiscountTotal);
    }

    public void setItemDiscountTotal(double itemDiscountTotal) {
        this.itemDiscountTotal = itemDiscountTotal;
    }

    public double getChargeTypeDiscountTotal() {
        return totalForRender(() -> chargeTypeDiscountTotal, last -> last.chargeTypeDiscountTotal);
    }

    public void setChargeTypeDiscountTotal(double chargeTypeDiscountTotal) {
        this.chargeTypeDiscountTotal = chargeTypeDiscountTotal;
    }

    public double getGrossTotal() {
        return totalForRender(() -> grossTotal, last -> last.grossTotal);
    }

    public void setGrossTotal(double grossTotal) {
        this.grossTotal = grossTotal;
    }

    public double getMarginTotal() {
        return totalForRender(() -> marginTotal, last -> last.marginTotal);
    }

    public void setMarginTotal(double marginTotal) {
        this.marginTotal = marginTotal;
    }

    public double getVatTotal() {
        return totalForRender(() -> vatTotal, last -> last.vatTotal);
    }

    public void setVatTotal(double vatTotal) {
        this.vatTotal = vatTotal;
    }

    /**
     * The due as the pages show it: a balance below the configured amount is
     * shown as zero (#26397). Only pages read this getter; the calculations
     * use the exact {@code due} field.
     */
    public double getDue() {
        return inwardBalanceDisplay.shown(totalForRender(() -> due, last -> last.due));
    }

    public void setDue(double due) {
        this.due = due;
    }

    /**
     * Sums the Bill Total column shown for a Medicine issue/return list.
     * The lists passed in (built by {@code InwardBeanController.fetchIssueTable()})
     * are already scoped to exactly the {@code BillTypeAtomic} set that
     * feeds the Medicine charge total, so every row here belongs in the
     * total - no further row-type filtering needed (issue #23871; this
     * used to only sum {@code PreBill}/linked-{@code RefundBill} rows,
     * silently excluding the porter-flow return's {@code BilledBill} rows).
     */
    public double getVisibleIssueTotal(List<Bill> issues) {
        if (issues == null) {
            return 0.0;
        }
        double total = 0.0;
        for (Bill iss : issues) {
            total += iss.getNetTotal();
        }
        return total;
    }

    public Date getCurrentTime() {
        currentTime = Calendar.getInstance().getTime();

        return currentTime;
    }

    public void setCurrentTime(Date currentTime) {
        this.currentTime = currentTime;
    }

    public PatientItemFacade getPatientItemFacade() {
        return patientItemFacade;
    }

    public void setPatientItemFacade(PatientItemFacade patientItemFacade) {
        this.patientItemFacade = patientItemFacade;
    }

    public TimedItemFeeFacade getTimedItemFeeFacade() {
        return timedItemFeeFacade;
    }

    public void setTimedItemFeeFacade(TimedItemFeeFacade timedItemFeeFacade) {
        this.timedItemFeeFacade = timedItemFeeFacade;
    }

    @Inject
    EnumController enumController;

    /**
     * True when the bean still holds the admission a rebuild started with. A
     * second request on the same session (another tab, another admission) can
     * switch the admission while a rebuild runs; the older rebuild must then
     * neither publish its rows nor save totals over the new admission.
     */
    boolean isStillOnEncounter(Long startedEncounterId, String where) {
        PatientEncounter current = patientEncounter;
        if (current != null && java.util.Objects.equals(current.getId(), startedEncounterId)) {
            return true;
        }
        java.util.logging.Logger.getLogger(BhtSummeryController.class.getName())
                .log(java.util.logging.Level.INFO,
                        "{0}: admission changed during the rebuild (started on id {1}); result dropped, nothing saved.",
                        new Object[]{where, startedEncounterId});
        return false;
    }

    /** The session lock; never null, also after a session is restored from its serialised form. */
    private ReentrantLock tablesLock() {
        ReentrantLock lock = tablesLock;
        if (lock == null) {
            synchronized (TABLES_LOCK_INIT) {
                lock = tablesLock;
                if (lock == null) {
                    lock = new ReentrantLock();
                    tablesLock = lock;
                }
            }
        }
        return lock;
    }

    /** Runs the action while this session holds tablesLock (#27115). Reentrant. */
    <T> T underTablesLock(Supplier<T> action) {
        tablesLock().lock();
        try {
            return action.get();
        } finally {
            tablesLock().unlock();
        }
    }

    /** Runs the action while this session holds tablesLock (#27115). Reentrant. */
    void runUnderTablesLock(Runnable action) {
        tablesLock().lock();
        try {
            action.run();
        } finally {
            tablesLock().unlock();
        }
    }

    /**
     * For page getters: waits at most renderLockWaitMillis for a rebuild in
     * another tab of this session. On a timeout it shows TABLES_BUSY_MESSAGE
     * once per request, and later getters of that request do not wait again.
     *
     * @return true when the caller now holds tablesLock and must unlock it
     */
    boolean tryTablesLockForRender() {
        if (tablesLock().tryLock()) {
            // Free, or already held by this thread (reentrant).
            return true;
        }
        FacesContext context = facesContextOrNull();
        Map<Object, Object> requestAttributes = context == null ? null : context.getAttributes();
        boolean timedOutBefore = requestAttributes != null && requestAttributes.containsKey(TABLES_BUSY_REQUEST_KEY);
        boolean locked;
        try {
            locked = timedOutBefore
                    ? tablesLock().tryLock()
                    : tablesLock().tryLock(renderLockWaitMillis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            locked = false;
        }
        if (!locked && !timedOutBefore) {
            java.util.logging.Logger.getLogger(BhtSummeryController.class.getName())
                    .log(java.util.logging.Level.INFO, "Page read while another tab rebuilds the bill; last published values shown.");
            if (requestAttributes != null) {
                requestAttributes.put(TABLES_BUSY_REQUEST_KEY, Boolean.TRUE);
                JsfUtil.addErrorMessage(TABLES_BUSY_MESSAGE);
            }
        }
        return locked;
    }

    /** The JSF context of this request, or null outside a JSF request (a unit test or another thread). */
    private static FacesContext facesContextOrNull() {
        try {
            return FacesContext.getCurrentInstance();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** A total for the page: the live value, or the last published one when a rebuild in another tab does not finish in time. */
    private double totalForRender(DoubleSupplier live, ToDoubleFunction<PublishedTotals> published) {
        if (tryTablesLockForRender()) {
            try {
                return live.getAsDouble();
            } finally {
                tablesLock().unlock();
            }
        }
        // No published totals of this admission yet: show 0 with the busy message, never a
        // field the other tab is still changing (the rows getter shows an empty list).
        PublishedTotals last = publishedForCurrentEncounter();
        return last != null ? published.applyAsDouble(last) : 0.0;
    }

    private PublishedTotals publishedForCurrentEncounter() {
        PublishedTotals last = publishedTotals;
        PatientEncounter current = patientEncounter;
        if (last == null || current == null || !java.util.Objects.equals(last.encounterId, current.getId())) {
            return null;
        }
        return last;
    }

    /** The live rows without a rebuild; for tests. */
    List<ChargeItemTotal> chargeItemTotalsForTest() {
        return chargeItemTotals;
    }

    /** The rows of the last published snapshot; for tests. */
    List<ChargeItemTotal> publishedRowsForTest() {
        return publishedTotals == null ? null : publishedTotals.rows;
    }

    /** Called with tablesLock held, after the totals of a rebuild are final. Package-private for tests. */
    void publishTotals() {
        PublishedTotals snapshot = new PublishedTotals(patientEncounter == null ? null : patientEncounter.getId(),
                chargeItemTotals, grossTotal, marginTotal, vatTotal, itemDiscountTotal, chargeTypeDiscountTotal,
                billLevelDiscount, discount, grantTotal, paid, due);
        // A value typed into a display copy would not reach the live rows: note it, so the
        // next recalculation is refused with the busy message instead of dropping the value.
        for (ChargeItemTotal row : snapshot.rows) {
            row.setOnDisplayEdit(() -> editedOnPublishedRows = true);
        }
        publishedTotals = snapshot;
    }

    /** Immutable copy of the totals one rebuild published (#27115). */
    private static final class PublishedTotals {

        private final Long encounterId;
        private final List<ChargeItemTotal> rows;
        private final double grossTotal;
        private final double marginTotal;
        private final double vatTotal;
        private final double itemDiscountTotal;
        private final double chargeTypeDiscountTotal;
        private final double billLevelDiscount;
        private final double discount;
        private final double grantTotal;
        private final double paid;
        private final double due;

        PublishedTotals(Long encounterId, List<ChargeItemTotal> rows, double grossTotal, double marginTotal,
                double vatTotal, double itemDiscountTotal, double chargeTypeDiscountTotal, double billLevelDiscount,
                double discount, double grantTotal, double paid, double due) {
            this.encounterId = encounterId;
            // Detached copies: the live rows change in the next rebuild.
            List<ChargeItemTotal> copies = new ArrayList<>();
            if (rows != null) {
                for (ChargeItemTotal row : rows) {
                    if (row != null) {
                        copies.add(row.copyForDisplay());
                    }
                }
            }
            this.rows = copies;
            this.grossTotal = grossTotal;
            this.marginTotal = marginTotal;
            this.vatTotal = vatTotal;
            this.itemDiscountTotal = itemDiscountTotal;
            this.chargeTypeDiscountTotal = chargeTypeDiscountTotal;
            this.billLevelDiscount = billLevelDiscount;
            this.discount = discount;
            this.grantTotal = grantTotal;
            this.paid = paid;
            this.due = due;
        }
    }

    /**
     * Rebuilds the charge rows and publishes them.
     *
     * @return false when the admission changed during the rebuild; the rows are
     * then not published and the caller must not save totals.
     */
    private boolean createChargeItemTotals() {
        return underTablesLock(() -> createChargeItemTotalsUnderLock());
    }

    private boolean createChargeItemTotalsUnderLock() {
        Long startedEncounterId = patientEncounter == null ? null : patientEncounter.getId();
        Map<InwardChargeType, Double> previousTypeDiscounts = new HashMap<>();
        Map<InwardChargeType, String> previousComments = new HashMap<>();
        List<ChargeItemTotal> previousRows = chargeItemTotals;
        if (previousRows != null) {
            for (ChargeItemTotal old : previousRows) {
                if (old.getChargeTypeDiscount() != 0) {
                    previousTypeDiscounts.put(old.getInwardChargeType(), old.getChargeTypeDiscount());
                }
                if (old.getComments() != null) {
                    previousComments.put(old.getInwardChargeType(), old.getComments());
                }
            }
        }
        // Work on a local list: a second request on this session bean can run makeNull()
        // while the bulk queries below run, which sets the field to null.
        List<ChargeItemTotal> rows = new ArrayList<>();
        packageAllocationsOfRows = null;

        for (InwardChargeType i : enumController.getInwardChargeTypesForSetting()) {
            ChargeItemTotal cit = new ChargeItemTotal();
            cit.setInwardChargeType(i);

            rows.add(cit);
        }

        if (getPatientEncounter() != null) {
            setKnownChargeTot(rows);

            setServiceTotCategoryWise(rows);

            setTimedServiceTotCategoryWise(rows);

            Map<InwardChargeType, Double> additionalChargeTotals = setChargeValueFromAdditional(rows);

            setGrossMarginVatBreakdown(rows, additionalChargeTotals);

            addRunningTimedServiceLiveTopUp(rows);

            applyPackagePricingIfApplicable(rows);

        }

        setNetAdjustValue(rows);

        restoreChargeItemComments(rows);

        for (ChargeItemTotal cit : rows) {
            Double previous = previousTypeDiscounts.get(cit.getInwardChargeType());
            if (previous != null) {
                cit.setChargeTypeDiscount(previous);
            }
            String previousComment = previousComments.get(cit.getInwardChargeType());
            if (previousComment != null) {
                cit.setComments(previousComment);
            }
        }

        if (!isStillOnEncounter(startedEncounterId, "createChargeItemTotals")) {
            return false;
        }
        // Publish the finished list once; the field is never half built.
        chargeItemTotals = rows;
        return true;
    }

    /**
     * For an admission under an InpatientPackage: overrides each
     * package-covered category's total with the package's own allocated
     * amount, and appends a PackageExcessCharges row if the admission's real
     * usage across those categories (whole-package netting, not per-category)
     * exceeds the package's total price. No-op for a non-package admission.
     */
    private void applyPackagePricingIfApplicable(List<ChargeItemTotal> rows) {
        InpatientPackage inpatientPackage = getPatientEncounter().getInpatientPackage();
        if (inpatientPackage == null) {
            return;
        }

        Map<InwardChargeType, Double> perCategoryAllocations = resolvePackageChargeTypeAllocationsIfApplicable(inpatientPackage, getPatientEncounter());
        packageAllocationsOfRows = perCategoryAllocations;

        Map<InwardChargeType, Double> actualTotalsByType = new HashMap<>();
        for (ChargeItemTotal cit : rows) {
            actualTotalsByType.put(cit.getInwardChargeType(), cit.getTotal());
        }

        double packageTotal = inpatientPackage.getTotalPrice() != null ? inpatientPackage.getTotalPrice() : 0.0;
        double excess = InpatientPackagePricing.calculatePackageExcess(perCategoryAllocations, actualTotalsByType, packageTotal);

        for (ChargeItemTotal cit : rows) {
            Double allocation = perCategoryAllocations.get(cit.getInwardChargeType());
            if (allocation != null) {
                setChargeItemTotalToFlatAmount(cit, allocation);
            }
        }

        if (excess > 0.0) {
            ChargeItemTotal excessRow = new ChargeItemTotal();
            excessRow.setInwardChargeType(InwardChargeType.PackageExcessCharges);
            setChargeItemTotalToFlatAmount(excessRow, excess);
            rows.add(excessRow);
        }
    }

    /**
     * Sets total/gross/net to the same flat amount and zeroes
     * discount/margin/vat, so a package-substituted row (or the
     * PackageExcessCharges row) is internally consistent for anyone
     * reconciling Gross - Discount - Service Charge = Net on the bill,
     * rather than leaving Gross holding the pre-substitution real cost.
     */
    private void setChargeItemTotalToFlatAmount(ChargeItemTotal cit, double amount) {
        cit.setTotal(amount);
        cit.setGross(amount);
        cit.setDiscount(0.0);
        cit.setMargin(0.0);
        cit.setVat(0.0);
    }

    /**
     * Tops up the charge-type totals with the amount every still-running timed
     * service ({@code toTime IS NULL}) would bill if it stopped right now.
     * <p>
     * The persisted-value queries behind {@link #setTimedServiceTotCategoryWise(List)}
     * and {@link #setGrossMarginVatBreakdown()} only ever contributed each
     * running service's add-time snapshot ({@code PatientItem.serviceValue} /
     * the mirrored {@code BillItem.grossValue}) — {@code save()} prices a timed
     * service once when it is added and it does not grow with elapsed time. The
     * Timed Service Charges tab, on the other hand, recomputes the live figure in
     * memory ({@link #createPatientItems()}), so tab and balance diverge the
     * longer a service runs (issue #23607 / #23606).
     * <p>
     * Here we re-price each running service as of "now" ({@code toTime} null →
     * current time, the same convention {@code calCount} already uses) with
     * {@link InwardBeanController#calTotalTimedChargeForItem} — the tiered-fee,
     * foreigner-rate path a manual stop or the discharge auto-close uses — and
     * add only the difference from the persisted value onto the matching
     * {@link ChargeItemTotal}'s {@code total} and {@code gross}. A running
     * service accrues gross only, so margin/VAT are left untouched.
     * <p>
     * Nothing is persisted: {@code toTime} stays null, the service is still
     * genuinely running and can be stopped/edited/removed normally, and merely
     * viewing or recalculating the interim bill writes nothing to the database.
     */
    private void addRunningTimedServiceLiveTopUp(List<ChargeItemTotal> rows) {
        List<PatientItem> running = getInwardBean()
                .fetchRunningTimedPatientItems(getPatientEncounter(), childPatientEncouters);
        if (running == null || running.isEmpty()) {
            return;
        }

        Date now = new Date();
        Map<InwardChargeType, Double> topUpByChargeType = new HashMap<>();

        for (PatientItem pi : running) {
            if (pi.getItem() == null || !(pi.getItem() instanceof TimedItem)) {
                continue;
            }
            // A start time in the future has not accrued anything yet.
            if (pi.getFromTime() == null || now.before(pi.getFromTime())) {
                continue;
            }
            // No configured fee -> would price at zero; leave the persisted value
            // alone rather than zero it out.
            if (getInwardBean().getAllTimedItemFees((TimedItem) pi.getItem()).isEmpty()) {
                continue;
            }

            PatientEncounter owner = pi.getPatientEncounter() != null
                    ? pi.getPatientEncounter() : getPatientEncounter();
            double liveValue = getInwardBean().calTotalTimedChargeForItem(
                    (TimedItem) pi.getItem(), pi.getFromTime(), now, owner.isForiegner());
            double persistedValue = pi.getServiceValue() != null ? pi.getServiceValue() : 0.0;
            double delta = liveValue - persistedValue;
            // Only ever add positive accrual. A running service can only have run
            // longer since it was priced, so the live value should never be below
            // the persisted one; if it is (e.g. the fee config was changed after
            // the service was added), pulling the charge-type total down here
            // would understate the balance against a figure the bill has not
            // actually recorded. Leave those to the explicit stop/recalc path.
            if (delta <= 0.0) {
                continue;
            }

            InwardChargeType chargeType = pi.getItem().getInwardChargeType();
            topUpByChargeType.merge(chargeType, delta, Double::sum);
        }

        if (topUpByChargeType.isEmpty()) {
            return;
        }

        for (ChargeItemTotal cit : rows) {
            Double delta = topUpByChargeType.get(cit.getInwardChargeType());
            if (delta != null && delta > 0.0) {
                cit.setTotal(cit.getTotal() + delta);
                cit.setGross(cit.getGross() + delta);
            }
        }
    }

    private void restoreChargeItemComments(List<ChargeItemTotal> rows) {
        if (getPatientEncounter() == null
                || !getPatientEncounter().isPaymentFinalized()
                || getPatientEncounter().getFinalBill() == null) {
            return;
        }

        if (getPatientEncounter().getFinalBill().getBillFinanceDetails() != null
                && getPatientEncounter().getFinalBill().getBillFinanceDetails().getBillDiscount() != null) {
            billLevelDiscount = getPatientEncounter().getFinalBill().getBillFinanceDetails().getBillDiscount().doubleValue();
        }
        discountComment = getPatientEncounter().getFinalBill().getDiscountCommentText();

        for (BillItem existing : getPatientEncounter().getFinalBill().getBillItems()) {
            for (ChargeItemTotal cit : rows) {
                if (existing.getInwardChargeType() == cit.getInwardChargeType()) {
                    cit.setComments(existing.getDescreption());
                    cit.setChargeTypeDiscount(existing.getChargeTypeDiscount());
                    break;
                }
            }
        }
    }

    private void setNetAdjustValue(List<ChargeItemTotal> rows) {
        for (ChargeItemTotal cit : rows) {
            cit.setAdjustedTotal(cit.getTotal());
        }
    }

    /**
     * Adds each charge type's Outside Charge total to its row total.
     *
     * @return those Outside Charge totals by charge type, for the gross breakdown
     */
    private Map<InwardChargeType, Double> setChargeValueFromAdditional(List<ChargeItemTotal> rows) {
        // OPTIMIZED: Fetch all totals in ONE bulk query
        Map<InwardChargeType, Double> bulkTotals = getInwardBean().caltValueFromAdditionalChargeBulk(getPatientEncounter(), childPatientEncouters);
        // The individual Outside Charge items (name + amount) behind those
        // totals, so callers can list the items themselves in place of the
        // category total instead of just the charge-type label (issue #22989).
        Map<InwardChargeType, List<ChargeItemTotal.AdditionalChargeItem>> bulkItems = getInwardBean().caltAdditionalChargeItemDetailsBulk(getPatientEncounter(), childPatientEncouters);

        for (ChargeItemTotal cit : rows) {
            double adj = bulkTotals.getOrDefault(cit.getInwardChargeType(), 0.0);
            double tot = cit.getTotal();
            cit.setTotal(tot + adj);
            List<ChargeItemTotal.AdditionalChargeItem> items = bulkItems.get(cit.getInwardChargeType());
            if (items != null) {
                cit.setAdditionalChargeItems(items);
            }
        }
        return bulkTotals;
    }

    /**
     * Medicine charge types whose gross/margin are already computed correctly in
     * {@link #setKnownChargeTot(List)} (from {@code Bill.total}/{@code Bill.margin}, not
     * {@code BillItem}) — {@link #setGrossMarginVatBreakdown} must not overwrite them with
     * its generic {@code cit.getTotal()} fallback, since the service-only breakdown map it
     * builds from is scoped to {@code BillType.InwardBill} and never contains a Medicine
     * entry (CodeRabbit review of #24213: the fallback was silently re-breaking the margin
     * fix for Medicine).
     */
    private static final Set<InwardChargeType> MEDICINE_CHARGE_TYPES_WITH_OWN_BREAKDOWN = new HashSet<>(Arrays.asList(
            InwardChargeType.Medicine, InwardChargeType.Etu_Medicine, InwardChargeType.Pharmacy_Medicine,
            InwardChargeType.Inward_Medicine, InwardChargeType.Theatre_Medicine, InwardChargeType.Store_Medicine,
            InwardChargeType.Inventry_Medicine));

    /**
     * Populates Gross/Service Charge (Margin)/VAT on each ChargeItemTotal so
     * the "Charges" summary table and the Summary panel can show the full
     * breakdown, not just the net total. Services/investigations
     * (BillItem-backed) come from a bulk JPQL sum grouped by InwardChargeType;
     * Professional/Assisting fees (BillFee-backed, staff fee records) are
     * summed from the lists already fetched for their respective tabs;
     * Room/Maintain/MO/Nursing/Medical Care/Administration/Linen charges
     * (PatientRoom-backed) are summed in-memory from the already-recalculated
     * {@link #getPatientRooms()} list, because PatientRoom's marginXxxCharge
     * fields are {@code @Transient} — display-only, recomputed on every
     * calculation, never persisted — so a JPQL sum over them is not possible
     * (issue #22975).
     *
     * @param additionalChargeTotals Outside Charge totals by charge type, as
     *                               already added to each row total
     */
    private void setGrossMarginVatBreakdown(List<ChargeItemTotal> rows, Map<InwardChargeType, Double> additionalChargeTotals) {
        Map<InwardChargeType, double[]> serviceBreakdown = getInwardBean().calServiceBillItemsGrossMarginVatByInwardChargeTypeBulk(getPatientEncounter(), childPatientEncouters);
        // Timed services that predate the bill-at-add change still carry their
        // charge on the PatientItem alone. They are part of the gross for their
        // charge type, so they have to be added to the BillItem-side breakdown —
        // otherwise a charge type holding both kinds would report only the
        // BillItem half as gross while Total and Net show the full amount.
        Map<InwardChargeType, Double> timedItemTotals = getInwardBean().getTimedItemFeeTotalByInwardChargeTypeBulk(getPatientEncounter(), childPatientEncouters);

        // Net of the service items that carry their own VAT, per charge type;
        // the computed inward VAT leaves them out (#17491).
        Map<InwardChargeType, Double> ownVatNets = getInwardBean().calServiceBillItemsOwnVatNetByInwardChargeTypeBulk(getPatientEncounter(), childPatientEncouters);
        ownVatServiceNets = ownVatNets;
        for (ChargeItemTotal cit : rows) {
            cit.setOwnVatItemsAmount(ownVatNets.getOrDefault(cit.getInwardChargeType(), 0.0));
        }

        for (ChargeItemTotal cit : rows) {
            double[] values = serviceBreakdown.get(cit.getInwardChargeType());
            Double timedTotal = timedItemTotals.get(cit.getInwardChargeType());
            if (values != null) {
                cit.setGross(values[0] + (timedTotal != null ? timedTotal : 0.0));
                cit.setMargin(values[1]);
                cit.setVat(values[2]);
            } else if (!MEDICINE_CHARGE_TYPES_WITH_OWN_BREAKDOWN.contains(cit.getInwardChargeType())) {
                cit.setGross(cit.getTotal());
            }
        }

        // Room/maintain/MO/nursing/medical-care/administration/linen charges are
        // computed straight from PatientRoom (not BillItem), so they never show up
        // in serviceBreakdown above. Their own price-matrix margin (issue #22975)
        // lives on PatientRoom's marginXxxCharge fields instead, and Total already
        // has it folded in the same way BillItem's does — pull it out here so the
        // Charge Types grid can show it as its own Matrix Value column. Added
        // (not set) onto whatever margin the charge type already has, since a
        // charge type can combine a room-backed total with a service-backed one
        // (e.g. additional/timed charges routed onto the same InwardChargeType)
        // and overwriting would silently drop the service-side margin.
        Map<InwardChargeType, Double> roomMargins = sumRoomMatrixMargins();
        for (ChargeItemTotal cit : rows) {
            Double roomMargin = roomMargins.get(cit.getInwardChargeType());
            if (roomMargin != null && roomMargin != 0.0) {
                cit.setMargin(cit.getMargin() + roomMargin);
                cit.setGross(cit.getTotal() - cit.getMargin());
            } else if (cit.getInwardChargeType() == InwardChargeType.OperationTheatreCharges
                    && getInwardBean().billTheatreTimeAsOt()
                    && serviceBreakdown.get(InwardChargeType.OperationTheatreCharges) != null) {
                // Theatre room time with no matrix margin, on top of service
                // items: gross above holds only the service side, so add the
                // room-backed amount to keep gross - discount + margin == total.
                cit.setGross(cit.getGross() + sumTheatreRoomNet());
            }
        }

        // Staff fees that carry their own VAT (fee VAT other than 0, so cancelled fees net out): their fee value
        // is what the row total counts, so that is what is left out of the VAT base.
        double proOwnVat = 0.0;
        double docOwnVat = 0.0;
        double techOwnVat = 0.0;
        double proGross = 0.0;
        double proMargin = 0.0;
        double proVat = 0.0;
        for (BillFee bf : getProfesionallFee()) {
            if (bf.getFeeVat() != 0) {
                proOwnVat += bf.getFeeValue();
            }
            proGross += bf.getFeeGrossValue() != null ? bf.getFeeGrossValue() : bf.getFeeValue();
            proMargin += bf.getFeeMargin();
            proVat += bf.getFeeVat();
        }

        double docGross = 0.0;
        double docMargin = 0.0;
        double docVat = 0.0;
        for (BillFee bf : getDoctorAndNurseFee()) {
            if (bf.getFeeVat() != 0) {
                docOwnVat += bf.getFeeValue();
            }
            docGross += bf.getFeeGrossValue() != null ? bf.getFeeGrossValue() : bf.getFeeValue();
            docMargin += bf.getFeeMargin();
            docVat += bf.getFeeVat();
        }

        double techGross = 0.0;
        double techMargin = 0.0;
        double techVat = 0.0;
        for (BillFee bf : getTechnicianFee()) {
            if (bf.getFeeVat() != 0) {
                techOwnVat += bf.getFeeValue();
            }
            techGross += bf.getFeeGrossValue() != null ? bf.getFeeGrossValue() : bf.getFeeValue();
            techMargin += bf.getFeeMargin();
            techVat += bf.getFeeVat();
        }

        // No merge special case: for a merged hospital getProfesionallFee() already
        // holds every consultant and assistant fee and getDoctorAndNurseFee() is
        // empty, and the assisting ChargeItemTotal does not exist at all (issue
        // #23543). Technician fees are always in getTechnicianFee() (#23982).
        for (ChargeItemTotal cit : rows) {
            if (cit.getInwardChargeType() == InwardChargeType.ProfessionalCharge) {
                // ProfessionalCharge combines two sources (issue #23723): the
                // InwardProfessional-bill pro fees (proGross/proMargin/proVat,
                // same as before) PLUS the service/investigation-item part
                // (serviceBreakdown + timedItemTotals) that the general loop
                // above already computes for every other charge type — the old
                // code here overwrote that part instead of adding to it.
                double[] serviceValues = serviceBreakdown.get(InwardChargeType.ProfessionalCharge);
                Double timedTotal = timedItemTotals.get(InwardChargeType.ProfessionalCharge);
                double serviceGross = serviceValues != null ? serviceValues[0] : 0.0;
                double serviceMargin = serviceValues != null ? serviceValues[1] : 0.0;
                double serviceVat = serviceValues != null ? serviceValues[2] : 0.0;
                cit.setGross(serviceGross + (timedTotal != null ? timedTotal : 0.0) + proGross);
                cit.setMargin(serviceMargin + proMargin);
                cit.setVat(serviceVat + proVat);
                cit.setOwnVatItemsAmount(cit.getOwnVatItemsAmount() + proOwnVat);
            } else if (cit.getInwardChargeType() == InwardChargeType.DoctorAndNurses) {
                cit.setGross(docGross);
                cit.setMargin(docMargin);
                cit.setVat(docVat);
                cit.setOwnVatItemsAmount(cit.getOwnVatItemsAmount() + docOwnVat);
            } else if (cit.getInwardChargeType() == InwardChargeType.TechnicianAndParamedicalCharge) {
                // Every source Total holds for this type: the staff fees, any
                // service/timed items filed under it, and its Outside Charges
                // (which carry no margin or VAT), so gross never drops a part
                // that Total already contains.
                double[] serviceValues = serviceBreakdown.get(InwardChargeType.TechnicianAndParamedicalCharge);
                Double timedTotal = timedItemTotals.get(InwardChargeType.TechnicianAndParamedicalCharge);
                double serviceGross = serviceValues != null ? serviceValues[0] : 0.0;
                double serviceMargin = serviceValues != null ? serviceValues[1] : 0.0;
                double serviceVat = serviceValues != null ? serviceValues[2] : 0.0;
                double outsideCharges = additionalChargeTotals != null
                        ? additionalChargeTotals.getOrDefault(InwardChargeType.TechnicianAndParamedicalCharge, 0.0) : 0.0;
                cit.setGross(serviceGross + (timedTotal != null ? timedTotal : 0.0) + techGross + outsideCharges);
                cit.setMargin(serviceMargin + techMargin);
                cit.setVat(serviceVat + techVat);
                cit.setOwnVatItemsAmount(cit.getOwnVatItemsAmount() + techOwnVat);
            } else if (cit.getInwardChargeType() == InwardChargeType.AdmissionFee) {
                cit.setGross(cit.getTotal());
                cit.setMargin(0.0);
                cit.setVat(0.0);
            }
        }
    }

    /**
     * Sums each PatientRoom's transient price-matrix margin fields, grouped by
     * the InwardChargeType they contribute to.
     * <p>
     * {@link #getPatientRooms()} only recalculates via {@code setPatientRoomData()}
     * the first time {@code patientRooms} is populated — the seven per-charge-type
     * discount listeners (e.g. {@link #changeDiscountListenerPatientRoomRoomCharge})
     * reload {@code patientRooms} straight from the DB afterward without calling
     * it, which would leave these {@code @Transient} margin fields at their
     * just-loaded default of 0. So the margin (and calculated-total) fields are
     * recomputed here unconditionally before summing — cheap relative to the rest
     * of a bill recalculation, and safe to repeat since {@code InwardRoomChargeCalculationService}
     * and its siblings are pure functions of the room's own charge/duration fields
     * plus the configured price matrix; they never touch discount/adjusted fields,
     * so this can't clobber a discount the user just edited.
     */
    private Map<InwardChargeType, Double> sumRoomMatrixMargins() {
        Map<InwardChargeType, Double> margins = new HashMap<>();
        inwardRoomChargeCalculationService.recalculateMargins(getPatientRooms(), getPatientEncounter());
        for (PatientRoom p : getPatientRooms()) {
            if (getInwardBean().isTheatreTimeAsOt(p)) {
                double theatreMargin = p.getMarginRoomCharge() + p.getMarginMaintainCharge()
                        + p.getMarginLinenCharge() + p.getMarginMoCharge() + p.getMarginNursingCharge()
                        + p.getMarginAdministrationCharge() + p.getMarginMedicalCareCharge();
                margins.merge(InwardChargeType.OperationTheatreCharges, theatreMargin, Double::sum);
                continue;
            }
            margins.merge(InwardChargeType.RoomCharges, p.getMarginRoomCharge(), Double::sum);
            margins.merge(InwardChargeType.MaintainCharges, p.getMarginMaintainCharge(), Double::sum);
            margins.merge(InwardChargeType.LinenCharges, p.getMarginLinenCharge(), Double::sum);
            margins.merge(InwardChargeType.MOCharges, p.getMarginMoCharge(), Double::sum);
            margins.merge(InwardChargeType.NursingCharges, p.getMarginNursingCharge(), Double::sum);
            margins.merge(InwardChargeType.AdministrationCharge, p.getMarginAdministrationCharge(), Double::sum);
            margins.merge(InwardChargeType.MedicalCareICU, p.getMarginMedicalCareCharge(), Double::sum);
        }
        return margins;
    }

    /**
     * Sum of (calculated - discount) over the seven room components of every
     * theatre room billed under Operation Theatre Charges. Mirrors the
     * OperationTheatreCharges room-backed sum in
     * {@link InwardBeanController#getPatientRoomChargeSumsBulk}.
     */
    private double sumTheatreRoomNet() {
        double sum = 0.0;
        for (PatientRoom p : getPatientRooms()) {
            if (!getInwardBean().isTheatreTimeAsOt(p)) {
                continue;
            }
            sum += (p.getCalculatedRoomCharge() - p.getDiscountRoomCharge())
                    + (p.getCalculatedMoCharge() - p.getDiscountMoCharge())
                    + (p.getCalculatedNursingCharge() - p.getDiscountNursingCharge())
                    + (p.getCalculatedMaintainCharge() - p.getDiscountMaintainCharge())
                    + (p.getCalculatedMedicalCareCharge() - p.getDiscountMedicalCareCharge())
                    + (p.getCalculatedAdministrationCharge() - p.getDiscountAdministrationCharge())
                    + (p.getCalculatedLinenCharge() - p.getDiscountLinenCharge());
        }
        return sum;
    }

    /**
     * Patient rooms billed under the room charge types (theatre rooms are
     * excluded when theatre time is billed under Operation Theatre Charges).
     */
    public List<PatientRoom> getWardPatientRooms() {
        List<PatientRoom> list = new ArrayList<>();
        List<PatientRoom> all = getPatientRooms();
        if (all != null) {
            for (PatientRoom p : all) {
                if (!getInwardBean().isTheatreTimeAsOt(p)) {
                    list.add(p);
                }
            }
        }
        return list;
    }

    /**
     * Theatre rooms billed under Operation Theatre Charges; empty when the
     * configuration is off.
     */
    public List<PatientRoom> getTheatrePatientRooms() {
        List<PatientRoom> list = new ArrayList<>();
        List<PatientRoom> all = getPatientRooms();
        if (all != null) {
            for (PatientRoom p : all) {
                if (getInwardBean().isTheatreTimeAsOt(p)) {
                    list.add(p);
                }
            }
        }
        return list;
    }

    private void updateRoomChargeList() {

        for (PatientRoom rcd : patientRooms) {
            getPatientRoomFacade().edit(rcd);
        }

    }

    @Inject
    private InwardBeanController inwardBean;

    /**
     * The page's blur listener for the adjusted total. It refuses when a value was typed
     * into the busy fallback rows. Server code uses {@link #recomputeTotals()}.
     */
    public void updateTotal() {
        runUnderTablesLock(() -> {
            if (!refuseWhenPageAdmissionDiffers() && !refuseEditedFallbackRows()) {
                updateTotalUnderLock();
            }
        });
    }

    /** Recomputes the totals; it never refuses, because its callers are save actions that already passed the guard. */
    private void recomputeTotals() {
        runUnderTablesLock(() -> updateTotalUnderLock());
    }

    /** The admission id this page renders; the page posts it back with every money action. */
    public Long getPageEncounterId() {
        return patientEncounter == null ? null : patientEncounter.getId();
    }

    /** Keeps the posted id for this request only, so a request of another tab cannot overwrite it. */
    public void setPageEncounterId(Long id) {
        javax.faces.context.FacesContext fc = javax.faces.context.FacesContext.getCurrentInstance();
        if (fc != null && fc.getExternalContext() != null) {
            fc.getExternalContext().getRequestMap().put(POSTED_PAGE_ENCOUNTER_KEY, id == null ? "" : id);
        } else {
            postedPageEncounterIdFallback = id;
        }
    }

    private Long postedPageEncounterId() {
        javax.faces.context.FacesContext fc = javax.faces.context.FacesContext.getCurrentInstance();
        if (fc != null && fc.getExternalContext() != null) {
            Object v = fc.getExternalContext().getRequestMap().get(POSTED_PAGE_ENCOUNTER_KEY);
            return v instanceof Long ? (Long) v : null;
        }
        return postedPageEncounterIdFallback;
    }

    private static Long requestParameterAsLong(String name) {
        javax.faces.context.FacesContext fc = javax.faces.context.FacesContext.getCurrentInstance();
        if (fc == null) {
            return null;
        }
        String v = fc.getExternalContext().getRequestParameterMap().get(name);
        if (v == null || v.trim().isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * A money action runs only on the admission the page shows and the rows were built for.
     * Refuses when the page's admission differs from the bean's, or the rows were built
     * for another admission. Nothing is saved on a refusal. Package-private for tests.
     *
     * @return true when the action must stop
     */
    boolean refuseWhenPageAdmissionDiffers() {
        if (stalePostWasRefused()) {
            return true;
        }
        Long beanId = getPageEncounterId();
        if (beanId == null) {
            return false;
        }
        Long pageId = postedPageEncounterId();
        Long builtFor = builtForEncounterId;
        if (beanId.equals(pageId) && (builtFor == null || beanId.equals(builtFor))) {
            return false;
        }
        JsfUtil.addErrorMessage(ADMISSION_CHANGED_IN_OTHER_TAB_MESSAGE);
        keepPagePanelsOfRefusedRequest(FacesContext.getCurrentInstance());
        rebuildForCurrentAdmission();
        return true;
    }

    /**
     * A refused request must not repaint the page with the values of the admission the bean
     * holds. An ajax request then renders only the message component; the page keeps what
     * it showed. A normal post renders the page again, after the rows are rebuilt.
     */
    void keepPagePanelsOfRefusedRequest(FacesContext fc) {
        if (fc == null) {
            return;
        }
        fc.getExternalContext().getRequestMap().put(REFUSED_REQUEST_KEY, Boolean.TRUE);
        try {
            PartialViewContext partial = fc.getPartialViewContext();
            if (partial != null && partial.isAjaxRequest()) {
                partial.setRenderAll(false);
                partial.getRenderIds().clear();
                partial.getRenderIds().add(MESSAGE_COMPONENT_CLIENT_ID);
            }
        } catch (UnsupportedOperationException e) {
            // no partial view context: nothing to restrict
        }
    }

    /** True while the current request was refused; the page shows the message once, in the template growl. */
    public boolean isRefusedRequest() {
        FacesContext fc = FacesContext.getCurrentInstance();
        return fc != null && fc.getExternalContext().getRequestMap().get(REFUSED_REQUEST_KEY) != null;
    }

    /**
     * preRenderView on the first load of a page: when the address names an admission other
     * than the bean's, the page shows that admission (a second tab of the same login can
     * have changed the bean). Acts only on a GET that carries admissionId; reload of the
     * same address does nothing.
     */
    public void openRequestedAdmissionForInterim() {
        openRequestedAdmissionFromRequest(RequestedPage.INTERIM);
    }

    public void openRequestedAdmissionForEstimate() {
        openRequestedAdmissionFromRequest(RequestedPage.ESTIMATE);
    }

    public void openRequestedAdmissionForFinal() {
        openRequestedAdmissionFromRequest(RequestedPage.FINAL);
    }

    public void openRequestedAdmissionForRoomDetails() {
        openRequestedAdmissionFromRequest(RequestedPage.ROOM_DETAILS);
    }

    enum RequestedPage {
        INTERIM, ESTIMATE, FINAL, ROOM_DETAILS
    }

    private void openRequestedAdmissionFromRequest(RequestedPage page) {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc == null || fc.isPostback()) {
            return;
        }
        openRequestedAdmission(requestParameterAsLong("admissionId"), page);
    }

    void openRequestedAdmission(Long requestedId, RequestedPage page) {
        if (requestedId == null || requestedId.equals(getPageEncounterId())) {
            return;
        }
        if (page == RequestedPage.FINAL) {
            // The settle page is built only by its own actions; open the interim page of the admission instead.
            redirectToInterimOf(requestedId);
            return;
        }
        runUnderTablesLock(() -> {
            PatientEncounter requested = getPatientEncounterFacade().findWithoutCache(requestedId);
            if (requested == null) {
                FacesContext fcNow = FacesContext.getCurrentInstance();
                if (fcNow != null && fcNow.getExternalContext() != null) {
                    fcNow.getExternalContext().getRequestMap().put(REQUESTED_UNAVAILABLE_KEY, Boolean.TRUE);
                }
                JsfUtil.addErrorMessage("No saved admission selected. Open the patient's admission from the admission list.");
                return;
            }
            setPatientEncounterUnderLock(requested);
            makeNull();
            if (requested.getParentEncounter() != null) {
                return;
            }
            childPatientEncouters = null;
            if (page == RequestedPage.ESTIMATE) {
                institution = sessionController.getInstitution();
                createTablesWithEstimatedProfessionalFees();
            } else {
                createTables();
            }
        });
    }

    /** Result of the check that runs after the admission of the address was opened. */
    enum RequestedAdmissionCheck {
        SAME, RETRY, BLOCKED
    }

    /**
     * Last preRenderView step of a first load: the bean must still hold the admission the
     * address names. A GET of another tab of this login can replace it in between. On a
     * difference the page is requested once more (attempt=1); a second difference blocks
     * the money panels and shows the message. Does nothing on a post.
     */
    public void recheckRequestedAdmission() {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc == null || fc.isPostback() || fc.getResponseComplete()) {
            return;
        }
        Long requested = requestParameterAsLong("admissionId");
        if (requested == null || fc.getExternalContext().getRequestMap().get(REQUESTED_UNAVAILABLE_KEY) != null) {
            return;
        }
        RequestedAdmissionCheck result = checkRequestedAdmission(requested,
                requestParameterAsLong(REQUESTED_ADMISSION_ATTEMPT_PARAM) != null);
        if (result == RequestedAdmissionCheck.RETRY) {
            retryRequestedAdmission(fc, requested);
        } else if (result == RequestedAdmissionCheck.BLOCKED) {
            blockPageOfOtherTab(fc);
        }
    }

    /** Compares under the session lock, so a rebuild in progress is finished first. Package-private for tests. */
    RequestedAdmissionCheck checkRequestedAdmission(Long requested, boolean alreadyRetried) {
        RequestedAdmissionCheck[] result = {RequestedAdmissionCheck.SAME};
        runUnderTablesLock(() -> {
            if (requested == null || requested.equals(getPageEncounterId())) {
                return;
            }
            result[0] = alreadyRetried ? RequestedAdmissionCheck.BLOCKED : RequestedAdmissionCheck.RETRY;
        });
        return result[0];
    }

    private void retryRequestedAdmission(FacesContext fc, Long requested) {
        try {
            String viewId = currentViewId(fc);
            if (viewId == null) {
                blockPageOfOtherTab(fc);
                return;
            }
            fc.getExternalContext().redirect(fc.getExternalContext().getRequestContextPath()
                    + "/faces" + viewId + "?admissionId=" + requested + "&" + REQUESTED_ADMISSION_ATTEMPT_PARAM + "=1");
        } catch (java.io.IOException e) {
            blockPageOfOtherTab(fc);
        }
    }

    String currentViewId(FacesContext fc) {
        return fc.getViewRoot() == null ? null : fc.getViewRoot().getViewId();
    }

    private void blockPageOfOtherTab(FacesContext fc) {
        if (fc.getExternalContext().getRequestMap().put(PAGE_BLOCKED_KEY, Boolean.TRUE) == null) {
            JsfUtil.addErrorMessage(ADMISSION_OPEN_IN_OTHER_TAB_MESSAGE);
        }
    }

    /**
     * Read by the page before its money panels render: true when this first load shows an
     * admission other than the one the address names. A post is never blocked here; its
     * hidden admission field and validator refuse every write.
     */
    public boolean isPageRenderBlocked() {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc == null || fc.getExternalContext() == null) {
            return false;
        }
        Map<String, Object> requestMap = fc.getExternalContext().getRequestMap();
        if (requestMap.get(PAGE_BLOCKED_KEY) != null) {
            return true;
        }
        if (fc.isPostback() || requestMap.get(REQUESTED_UNAVAILABLE_KEY) != null) {
            return false;
        }
        Long requested = requestParameterAsLong("admissionId");
        Long beanId = getPageEncounterId();
        if (requested == null || beanId == null || requested.equals(beanId)) {
            return false;
        }
        blockPageOfOtherTab(fc);
        return true;
    }

    private static final String PAGE_VIEW_KEY = BhtSummeryController.class.getName() + ".pageView";

    /**
     * Last preRenderView step of a first load. Takes one snapshot of what the page renders
     * (admission, rows, totals, hidden id) and decides once whether the page is blocked. The
     * page renders only from this snapshot, so a later request of another tab of this login
     * cannot change what this response shows. Does nothing on a post.
     */
    public void takePageSnapshot() {
        takePageSnapshot(null);
    }

    /**
     * Same as {@link #takePageSnapshot()}, and also captures what that page renders outside the
     * common tables: "final", "interim" or "estimate". A null page captures all of it.
     */
    public void takePageSnapshot(String page) {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc == null || fc.isPostback() || fc.getResponseComplete() || fc.getExternalContext() == null) {
            return;
        }
        Map<String, Object> requestMap = fc.getExternalContext().getRequestMap();
        requestMap.put(PAGE_VIEW_KEY, underTablesLock(() -> snapshotOfPage(isPageRenderBlocked(), page)));
    }

    /** Package-private for tests: builds the snapshot under tablesLock. */
    PageView snapshotOfPage(boolean blocked) {
        return snapshotOfPage(blocked, null);
    }

    /** Package-private for tests: builds the snapshot of one page kind under tablesLock. */
    PageView snapshotOfPage(boolean blocked, String page) {
        return underTablesLock(() -> PageView.snapshot(this, blocked, page));
    }

    /**
     * What the page renders: the snapshot of this request when preRenderView took one,
     * otherwise a live view of this bean (posts).
     */
    public PageView getView() {
        FacesContext fc = facesContextOrNull();
        if (fc != null && fc.getExternalContext() != null) {
            Object taken = fc.getExternalContext().getRequestMap().get(PAGE_VIEW_KEY);
            if (taken instanceof PageView) {
                return (PageView) taken;
            }
        }
        return PageView.live(this);
    }

    /** The hidden admission field: the id of the snapshot on a first load, the bean's id on a post. */
    public Long getRenderedPageEncounterId() {
        return getView().getPageEncounterId();
    }

    public void setRenderedPageEncounterId(Long id) {
        setPageEncounterId(id);
    }

    /**
     * Everything a page renders for identity and money. Snapshot mode holds the values taken
     * at the end of preRenderView; live mode reads the bean (posts rebuild the tables first).
     */
    public static final class PageView {

        private final BhtSummeryController owner;
        private final boolean snapshot;
        private boolean blocked;
        private PatientEncounter patientEncounter;
        private Long pageEncounterId;
        private List<PatientRoom> patientRooms = new ArrayList<>();
        private List<PatientRoom> wardPatientRooms = new ArrayList<>();
        private List<PatientRoom> theatrePatientRooms = new ArrayList<>();
        private List<PatientItem> patientItems = new ArrayList<>();
        private List<ChargeItemTotal> chargeItemTotals = new ArrayList<>();
        private List<ChargeItemTotal> displayOrderedChargeItemTotals = new ArrayList<>();
        private List<DepartmentBillItems> departmentBillItems = new ArrayList<>();
        private double grossTotal;
        private double marginTotal;
        private double itemDiscountTotal;
        private double chargeTypeDiscountTotal;
        private double billLevelDiscount;
        private double discount;
        private double vatTotal;
        private double grantTotal;
        private double paid;
        private double due;
        // Page-specific lists. A null list (or an uncaptured group) reads the live bean.
        private List<CreditCompanyAllocation> creditCompanyAllocations;
        private Bill tempBill;
        private List<DoctorFeeGroup> groupedProfessionalFees;
        private List<Bill> pharmacyIssues;
        private List<Bill> storeIssues;
        private List<Bill> etuMedicineIssues;
        private List<Bill> pharmacyMedicineIssues;
        private List<Bill> inwardMedicineIssues;
        private List<Bill> theatreMedicineIssues;
        private List<Bill> storeMedicineIssues;
        private List<Bill> inventryMedicineIssues;
        private List<Bill> additionalChargeBill;
        private List<BillFee> allStaffFees;
        private List<BillFee> doctorAndNurseFee;
        private List<Bill> paymentBill;
        private List<Bill> postFinalPaymentBill;
        private boolean finalTotalsTaken;
        private double paidByPatient;
        private double paidByCompany;
        private double adjustedTotal;
        private double creditDueToAllocate;
        private double unattributedProfessionalChargeTotal;
        private String duration;

        private PageView(BhtSummeryController owner, boolean snapshot) {
            this.owner = owner;
            this.snapshot = snapshot;
        }

        static PageView live(BhtSummeryController owner) {
            return new PageView(owner, false);
        }

        /** Call with tablesLock held. A blocked snapshot holds no admission, no rows and no money. */
        static PageView snapshot(BhtSummeryController owner, boolean blocked, String page) {
            PageView v = new PageView(owner, true);
            v.blocked = blocked;
            if (blocked) {
                v.creditCompanyAllocations = new ArrayList<>();
                v.tempBill = new BilledBill();
                v.groupedProfessionalFees = new ArrayList<>();
                v.pharmacyIssues = new ArrayList<>();
                v.storeIssues = new ArrayList<>();
                v.etuMedicineIssues = new ArrayList<>();
                v.pharmacyMedicineIssues = new ArrayList<>();
                v.inwardMedicineIssues = new ArrayList<>();
                v.theatreMedicineIssues = new ArrayList<>();
                v.storeMedicineIssues = new ArrayList<>();
                v.inventryMedicineIssues = new ArrayList<>();
                v.additionalChargeBill = new ArrayList<>();
                v.allStaffFees = new ArrayList<>();
                v.doctorAndNurseFee = new ArrayList<>();
                v.paymentBill = new ArrayList<>();
                v.postFinalPaymentBill = new ArrayList<>();
                v.finalTotalsTaken = true;
                return v;
            }
            v.patientEncounter = owner.getPatientEncounter();
            v.pageEncounterId = owner.getPageEncounterId();
            v.patientRooms = new ArrayList<>(owner.getPatientRooms());
            v.wardPatientRooms = new ArrayList<>(owner.getWardPatientRooms());
            v.theatrePatientRooms = new ArrayList<>(owner.getTheatrePatientRooms());
            v.patientItems = copyOf(owner.getPatientItems());
            v.chargeItemTotals = owner.getChargeItemTotals();
            v.displayOrderedChargeItemTotals = owner.getDisplayOrderedChargeItemTotals();
            v.departmentBillItems = copyOf(owner.getDepartmentBillItems());
            v.grossTotal = owner.getGrossTotal();
            v.marginTotal = owner.getMarginTotal();
            v.itemDiscountTotal = owner.getItemDiscountTotal();
            v.chargeTypeDiscountTotal = owner.getChargeTypeDiscountTotal();
            v.billLevelDiscount = owner.getBillLevelDiscount();
            v.discount = owner.getDiscount();
            v.vatTotal = owner.getVatTotal();
            v.grantTotal = owner.getGrantTotal();
            v.paid = owner.getPaid();
            v.due = owner.getDue();
            boolean all = page == null;
            if (all || "final".equals(page)) {
                v.creditCompanyAllocations = copyOf(owner.getCreditCompanyAllocations());
                v.tempBill = owner.getTempBill();
                v.groupedProfessionalFees = copyOf(owner.getGroupedProfessionalFees());
                v.paidByPatient = owner.getPaidByPatient();
                v.paidByCompany = owner.getPaidByCompany();
                v.adjustedTotal = owner.getAdjustedTotal();
                v.creditDueToAllocate = owner.getCreditDueToAllocate();
                v.unattributedProfessionalChargeTotal = owner.getUnattributedProfessionalChargeTotal();
                v.duration = owner.getDuration();
                v.finalTotalsTaken = true;
            }
            if (all || "estimate".equals(page)) {
                v.pharmacyIssues = copyOf(owner.getPharmacyIssues());
                v.storeIssues = copyOf(owner.getStoreIssues());
            }
            if (all || "interim".equals(page)) {
                v.pharmacyIssues = copyOf(owner.getPharmacyIssues());
                v.etuMedicineIssues = copyOf(owner.getEtuMedicineIssues());
                v.pharmacyMedicineIssues = copyOf(owner.getPharmacyMedicineIssues());
                v.inwardMedicineIssues = copyOf(owner.getInwardMedicineIssues());
                v.theatreMedicineIssues = copyOf(owner.getTheatreMedicineIssues());
                v.storeMedicineIssues = copyOf(owner.getStoreMedicineIssues());
                v.inventryMedicineIssues = copyOf(owner.getInventryMedicineIssues());
                v.postFinalPaymentBill = copyOf(owner.getPostFinalPaymentBill());
            }
            if (all || "interim".equals(page) || "estimate".equals(page)) {
                v.additionalChargeBill = copyOf(owner.getAdditionalChargeBill());
                v.allStaffFees = copyOf(owner.getAllStaffFees());
                v.doctorAndNurseFee = copyOf(owner.getDoctorAndNurseFee());
                v.paymentBill = copyOf(owner.getPaymentBill());
            }
            return v;
        }

        private static <T> List<T> copyOf(List<T> source) {
            return source == null ? new ArrayList<>() : new ArrayList<>(source);
        }

        /** Decided once at the end of preRenderView; a live view reads the request flag only. */
        public boolean isBlocked() {
            return snapshot ? blocked : owner.isPageRenderBlocked();
        }

        public PatientEncounter getPatientEncounter() {
            return snapshot ? patientEncounter : owner.getPatientEncounter();
        }

        public Long getPageEncounterId() {
            return snapshot ? pageEncounterId : owner.getPageEncounterId();
        }

        public List<PatientRoom> getPatientRooms() {
            return snapshot ? patientRooms : owner.getPatientRooms();
        }

        public List<PatientRoom> getWardPatientRooms() {
            return snapshot ? wardPatientRooms : owner.getWardPatientRooms();
        }

        public List<PatientRoom> getTheatrePatientRooms() {
            return snapshot ? theatrePatientRooms : owner.getTheatrePatientRooms();
        }

        public List<PatientItem> getPatientItems() {
            return snapshot ? patientItems : owner.getPatientItems();
        }

        public List<ChargeItemTotal> getChargeItemTotals() {
            return snapshot ? chargeItemTotals : owner.getChargeItemTotals();
        }

        public List<ChargeItemTotal> getDisplayOrderedChargeItemTotals() {
            return snapshot ? displayOrderedChargeItemTotals : owner.getDisplayOrderedChargeItemTotals();
        }

        public List<DepartmentBillItems> getDepartmentBillItems() {
            return snapshot ? departmentBillItems : owner.getDepartmentBillItems();
        }

        public double getGrossTotal() {
            return snapshot ? grossTotal : owner.getGrossTotal();
        }

        public double getMarginTotal() {
            return snapshot ? marginTotal : owner.getMarginTotal();
        }

        public double getItemDiscountTotal() {
            return snapshot ? itemDiscountTotal : owner.getItemDiscountTotal();
        }

        public double getChargeTypeDiscountTotal() {
            return snapshot ? chargeTypeDiscountTotal : owner.getChargeTypeDiscountTotal();
        }

        public double getBillLevelDiscount() {
            return snapshot ? billLevelDiscount : owner.getBillLevelDiscount();
        }

        public double getDiscount() {
            return snapshot ? discount : owner.getDiscount();
        }

        public double getVatTotal() {
            return snapshot ? vatTotal : owner.getVatTotal();
        }

        public double getGrantTotal() {
            return snapshot ? grantTotal : owner.getGrantTotal();
        }

        public double getPaid() {
            return snapshot ? paid : owner.getPaid();
        }

        public double getDue() {
            return snapshot ? due : owner.getDue();
        }

        public List<CreditCompanyAllocation> getCreditCompanyAllocations() {
            return snapshot && creditCompanyAllocations != null ? creditCompanyAllocations : owner.getCreditCompanyAllocations();
        }

        public List<Bill> getPharmacyIssues() {
            return snapshot && pharmacyIssues != null ? pharmacyIssues : owner.getPharmacyIssues();
        }

        public List<Bill> getStoreIssues() {
            return snapshot && storeIssues != null ? storeIssues : owner.getStoreIssues();
        }

        public List<Bill> getEtuMedicineIssues() {
            return snapshot && etuMedicineIssues != null ? etuMedicineIssues : owner.getEtuMedicineIssues();
        }

        public List<Bill> getPharmacyMedicineIssues() {
            return snapshot && pharmacyMedicineIssues != null ? pharmacyMedicineIssues : owner.getPharmacyMedicineIssues();
        }

        public List<Bill> getInwardMedicineIssues() {
            return snapshot && inwardMedicineIssues != null ? inwardMedicineIssues : owner.getInwardMedicineIssues();
        }

        public List<Bill> getTheatreMedicineIssues() {
            return snapshot && theatreMedicineIssues != null ? theatreMedicineIssues : owner.getTheatreMedicineIssues();
        }

        public List<Bill> getStoreMedicineIssues() {
            return snapshot && storeMedicineIssues != null ? storeMedicineIssues : owner.getStoreMedicineIssues();
        }

        public List<Bill> getInventryMedicineIssues() {
            return snapshot && inventryMedicineIssues != null ? inventryMedicineIssues : owner.getInventryMedicineIssues();
        }

        public List<Bill> getAdditionalChargeBill() {
            return snapshot && additionalChargeBill != null ? additionalChargeBill : owner.getAdditionalChargeBill();
        }

        public List<BillFee> getAllStaffFees() {
            return snapshot && allStaffFees != null ? allStaffFees : owner.getAllStaffFees();
        }

        public List<BillFee> getDoctorAndNurseFee() {
            return snapshot && doctorAndNurseFee != null ? doctorAndNurseFee : owner.getDoctorAndNurseFee();
        }

        public List<Bill> getPaymentBill() {
            return snapshot && paymentBill != null ? paymentBill : owner.getPaymentBill();
        }

        public List<Bill> getPostFinalPaymentBill() {
            return snapshot && postFinalPaymentBill != null ? postFinalPaymentBill : owner.getPostFinalPaymentBill();
        }

        public List<DoctorFeeGroup> getGroupedProfessionalFees() {
            return snapshot && groupedProfessionalFees != null ? groupedProfessionalFees : owner.getGroupedProfessionalFees();
        }

        public Bill getTempBill() {
            return snapshot && tempBill != null ? tempBill : owner.getTempBill();
        }

        public double getPaidByPatient() {
            return snapshot && finalTotalsTaken ? paidByPatient : owner.getPaidByPatient();
        }

        public double getPaidByCompany() {
            return snapshot && finalTotalsTaken ? paidByCompany : owner.getPaidByCompany();
        }

        public double getAdjustedTotal() {
            return snapshot && finalTotalsTaken ? adjustedTotal : owner.getAdjustedTotal();
        }

        public double getCreditDueToAllocate() {
            return snapshot && finalTotalsTaken ? creditDueToAllocate : owner.getCreditDueToAllocate();
        }

        public double getUnattributedProfessionalChargeTotal() {
            return snapshot && finalTotalsTaken ? unattributedProfessionalChargeTotal : owner.getUnattributedProfessionalChargeTotal();
        }

        public String getDuration() {
            return snapshot && finalTotalsTaken ? duration : owner.getDuration();
        }
    }

    private void redirectToInterimOf(Long admissionId) {
        FacesContext fc = FacesContext.getCurrentInstance();
        try {
            fc.getExternalContext().getFlash().setKeepMessages(true);
            JsfUtil.addErrorMessage(ADMISSION_CHANGED_IN_OTHER_TAB_MESSAGE);
            fc.getExternalContext().redirect(fc.getExternalContext().getRequestContextPath()
                    + "/faces/inward/inward_bill_intrim.xhtml?admissionId=" + admissionId);
        } catch (java.io.IOException e) {
            // redirect failed: the page keeps showing the admission the bean holds
        }
    }

    /** Adds the admission id to a redirect address, so the page that opens shows the admission it was asked for. */
    String withAdmissionId(String outcome) {
        Long id = getPageEncounterId();
        return id == null ? outcome : outcome + "&admissionId=" + id;
    }

    /**
     * Process Validations check of the hidden page admission field, wired with a
     * postValidate event on that field. A post of another admission fails the
     * validation of the whole request, so Update Model and the action never run.
     */
    public void validatePageAdmission(ComponentSystemEvent event) {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc == null) {
            return;
        }
        validatePostedPageAdmission(fc, event.getComponent().getClientId(fc));
    }

    /** Package-private for tests: the check of the field posted under clientId. */
    void validatePostedPageAdmission(FacesContext fc, String clientId) {
        String posted = fc.getExternalContext().getRequestParameterMap().get(clientId);
        if (pageAdmissionPostIsStale(posted)) {
            refuseStalePost(fc);
        }
    }

    /**
     * @param posted the posted field value; null when the field was not posted
     * @return true when the post does not belong to the admission the bean holds. An empty
     * value is the selection page, which shows no admission.
     */
    boolean pageAdmissionPostIsStale(String posted) {
        Long beanId = getPageEncounterId();
        if (beanId == null) {
            return false;
        }
        if (posted != null && posted.trim().isEmpty()) {
            return false;
        }
        if (posted == null) {
            return true;
        }
        try {
            return !beanId.equals(Long.valueOf(posted.trim()));
        } catch (NumberFormatException e) {
            return true;
        }
    }

    /** Fails the validation of the request and marks it; the page is rebuilt before it renders. */
    void refuseStalePost(FacesContext fc) {
        JsfUtil.addErrorMessage(ADMISSION_CHANGED_IN_OTHER_TAB_MESSAGE);
        keepPagePanelsOfRefusedRequest(fc);
        fc.validationFailed();
        // Skip Update Model and Invoke Application: no value is applied and no action runs.
        fc.renderResponse();
        fc.getExternalContext().getRequestMap().put(STALE_POST_REFUSED_KEY, Boolean.TRUE);
    }

    /**
     * Second guard for every action of the three pages, also for actions of other beans:
     * true when this request was already refused by the page admission check.
     */
    public static boolean stalePostWasRefused() {
        FacesContext fc = FacesContext.getCurrentInstance();
        return fc != null && fc.getExternalContext() != null
                && fc.getExternalContext().getRequestMap().get(STALE_POST_REFUSED_KEY) != null;
    }

    /** The guard at the top of an action: a refused request, or a page of another admission, stops it. */
    boolean refuseStaleRequest() {
        return stalePostWasRefused() || refuseWhenPageAdmissionDiffers();
    }

    /**
     * Guard for an action that may run before the page value is applied (immediate buttons):
     * reads the posted field of the request itself. A request without the field is not refused.
     */
    boolean refuseWhenRawPostedPageAdmissionDiffers() {
        if (stalePostWasRefused()) {
            return true;
        }
        FacesContext fc = FacesContext.getCurrentInstance();
        Long beanId = getPageEncounterId();
        if (fc == null || fc.getExternalContext() == null || beanId == null) {
            return false;
        }
        for (Map.Entry<String, String> e : fc.getExternalContext().getRequestParameterMap().entrySet()) {
            String k = e.getKey();
            if (k != null && (k.equals("pageAdmissionId") || k.endsWith(":pageAdmissionId"))) {
                String v = e.getValue() == null ? "" : e.getValue().trim();
                if (!v.isEmpty() && !v.equals(String.valueOf(beanId))) {
                    JsfUtil.addErrorMessage(ADMISSION_CHANGED_IN_OTHER_TAB_MESSAGE);
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * preRenderView step after a refused post: drops the typed values of the refused
     * request from the view and, for a normal post, draws the blocked page. Nothing is
     * rebuilt or saved.
     */
    public void finishRefusedPost() {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc == null || fc.getExternalContext().getRequestMap().remove(STALE_POST_REFUSED_KEY) == null) {
            return;
        }
        // A refused post writes nothing: no rebuild (it saves rooms). Update Model did not run,
        // so the bean holds no value of the refused request.
        blockPageAfterRefusedPost(fc);
        UIViewRoot root = fc.getViewRoot();
        if (root != null) {
            root.visitTree(VisitContext.createVisitContext(fc), (context, component) -> {
                if (component instanceof EditableValueHolder) {
                    ((EditableValueHolder) component).resetValue();
                }
                return VisitResult.ACCEPT;
            });
        }
    }

    /**
     * A normal (non ajax) refused post draws the page again. It must never draw the
     * admission the bean holds now: the page is blocked, holds no admission, rows, money
     * or page admission id, and shows a lasting message with a link to the admission list.
     * An ajax refusal renders only the message component, so it is left as it is.
     */
    private void blockPageAfterRefusedPost(FacesContext fc) {
        try {
            PartialViewContext partial = fc.getPartialViewContext();
            if (partial != null && partial.isAjaxRequest()) {
                return;
            }
        } catch (UnsupportedOperationException e) {
            // no partial view context: treat as a normal post
        }
        Map<String, Object> requestMap = fc.getExternalContext().getRequestMap();
        requestMap.put(PAGE_BLOCKED_KEY, Boolean.TRUE);
        requestMap.put(PAGE_VIEW_KEY, snapshotOfPage(true));
    }

    /** The text the blocked page keeps on screen (the growl vanishes). */
    public String getBlockedPageMessage() {
        return ADMISSION_CHANGED_IN_OTHER_TAB_MESSAGE;
    }

    /** Drops every typed or built value and builds the rows again for the admission the bean holds. */
    void rebuildForCurrentAdmission() {
        runUnderTablesLock(() -> {
            boolean estimated = builtWithEstimatedFees;
            makeNullUnderLock();
            if (patientEncounter == null || patientEncounter.getId() == null) {
                return;
            }
            if (estimated) {
                createTablesWithEstimatedProfessionalFeesUnderLock();
            } else if (!reloadIfChangedElsewhere()) {
                recalculateTables();
            }
        });
    }

    /**
     * A value typed into the read-only fallback rows (shown while another tab rebuilt the
     * bill) is not in the live rows. Refuse the action with the busy message, never drop
     * the value silently. Package-private for tests.
     *
     * @return true when the action must stop
     */
    boolean refuseEditedFallbackRows() {
        if (!editedOnPublishedRows) {
            return false;
        }
        editedOnPublishedRows = false;
        JsfUtil.addErrorMessage(TABLES_BUSY_MESSAGE);
        return true;
    }

    private void updateTotalUnderLock() {
        calFinalValue();

        if (configOptionApplicationController.getBooleanValueByKey("Allow Final Bill Total Without Restrictions & Price Difference")) {
            grantTotal = adjustedTotal;
        }

        paidByPatient = getInwardBean().getPaidByPatientValue(getPatientEncounter());
        paidByCompany = getInwardBean().getPaidByCompanyValue(getPatientEncounter());
        paid = paidByPatient + paidByCompany;

        due = (grantTotal - discount) - paid;

        changed = false;

        if (getPatientEncounter() != null && getPatientEncounter().getPaymentMethod() == PaymentMethod.Credit) {
            populateCreditCompanyAllocations();
        }

        //Update Last Processing Details
        persistLastProcessingSnapshot();
        publishTotals();

    }

    private void persistLastProcessingSnapshot() {
        // Never save an unsaved admission here: edit() would insert a new blank row on every call (#25820).
        if (patientEncounter == null || patientEncounter.getId() == null) {
            return;
        }
        Date processedAt = new Date();
        patientEncounter.setLastProcessBy(sessionController.getLoggedUser());
        patientEncounter.setLastProcessAt(processedAt);
        patientEncounter.setTotalAtFinalProcessing(grantTotal);
        patientEncounter.setTotalPatientPaidAtFinalProcessing(paidByPatient);
        patientEncounter.setTotalCompanyPaidAtFinalProcessing(paidByCompany);
        patientEncounter.setDiscountAvailableAtFinalProcessing(discount);
        patientEncounter.setAmountDueAtFinalProcessing(due);
        // Write only the seven snapshot columns. Merging the page's copy of the
        // admission wrote every field back, so a page opened before a final bill
        // or a discharge saved in another session undid them (#26394).
        Map<String, Object> params = new HashMap<>();
        params.put("by", sessionController.getLoggedUser());
        params.put("at", processedAt);
        params.put("total", grantTotal);
        params.put("patientPaid", paidByPatient);
        params.put("companyPaid", paidByCompany);
        params.put("discount", discount);
        params.put("due", due);
        params.put("id", patientEncounter.getId());
        // A failure propagates, as the old edit() did: inside a final-bill
        // transaction it rolls that back, so it is not hidden in a log.
        patientEncounterFacade.updateByJpql("update PatientEncounter pe set"
                + " pe.lastProcessBy = :by,"
                + " pe.lastProcessAt = :at,"
                + " pe.totalAtFinalProcessing = :total,"
                + " pe.totalPatientPaidAtFinalProcessing = :patientPaid,"
                + " pe.totalCompanyPaidAtFinalProcessing = :companyPaid,"
                + " pe.discountAvailableAtFinalProcessing = :discount,"
                + " pe.amountDueAtFinalProcessing = :due"
                + " where pe.id = :id", params);
    }

    public void changeIsMade() {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        changed = true;
    }

    /**
     * True when the Interim Bill may take a discount: the option is on and the
     * admission has no final bill yet. Default of the option is off, so the
     * Interim Bill then behaves as before (issue #26526).
     */
    public boolean isInterimDiscountEntryAllowed() {
        return patientEncounter != null
                && patientEncounter.getId() != null
                && !patientEncounter.isPaymentFinalized()
                && configOptionApplicationController.getBooleanValueByKey(InterimBillDiscount.OPTION_KEY, false);
    }

    /**
     * Puts the discount kept on the admission back into the page, so that
     * recalculating or opening the Final Bill does not lose it. Does nothing
     * when the option is off or a final bill exists.
     */
    private void restoreInterimDiscount() {
        if (!isInterimDiscountEntryAllowed()) {
            return;
        }
        // Read the two columns fresh from the database: another session may have saved a
        // discount with a JPQL update, which does not refresh the in-memory admission.
        Map<String, Object> params = new HashMap<>();
        params.put("id", patientEncounter.getId());
        List<Object[]> rows = getPatientEncounterFacade().findObjectArrayByJpql(
                "select pe.interimBillDiscount, pe.interimDiscountComment from PatientEncounter pe where pe.id = :id",
                params, null);
        if (rows != null && !rows.isEmpty()) {
            Object[] row = rows.get(0);
            patientEncounter.setInterimBillDiscount((Double) row[0]);
            patientEncounter.setInterimDiscountComment((String) row[1]);
        }
        billLevelDiscount = InterimBillDiscount.amountOrZero(patientEncounter.getInterimBillDiscount());
        discountComment = patientEncounter.getInterimDiscountComment();
        interimDiscountAtOpen = billLevelDiscount;
        interimDiscountCommentAtOpen = patientEncounter.getInterimDiscountComment();
    }

    /** The interim discount this page loaded from the admission; compared with the database at settle. */
    private double interimDiscountAtOpen = 0.0;

    /** The interim discount comment this page loaded from the admission; compared with the database at settle. */
    private String interimDiscountCommentAtOpen;

    /**
     * True when the discount saved on the admission is no longer the one this page
     * loaded, i.e. another session saved a new one. Reads the database fresh; call it
     * under the per-admission final bill lock. Always false when the option is off or
     * a final bill exists (the discount is then not read from the admission).
     */
    boolean interimDiscountChangedElsewhere() {
        if (!isInterimDiscountEntryAllowed()) {
            return false;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("id", patientEncounter.getId());
        List<Object[]> rows = getPatientEncounterFacade().findObjectArrayByJpql(
                "select pe.interimBillDiscount, pe.interimDiscountComment from PatientEncounter pe where pe.id = :id", params, null);
        if (rows == null || rows.isEmpty()) {
            return false;
        }
        Object saved = rows.get(0)[0];
        double savedAmount = InterimBillDiscount.amountOrZero(saved instanceof Double ? (Double) saved : null);
        Object savedComment = rows.get(0)[1];
        return Math.abs(savedAmount - interimDiscountAtOpen) > 0.005
                || !java.util.Objects.equals(savedComment instanceof String ? (String) savedComment : null,
                        interimDiscountCommentAtOpen);
    }

    /**
     * If the charges fell below the kept discount, the discount is not applied and the user is told.
     * The test uses the current item and charge-type discounts and the 26527 limit (the
     * charges that allow discount), so it must run after every step that changes them
     * and before the totals are saved.
     */
    private void dropInterimDiscountIfAboveCharges() {
        if (billLevelDiscount <= 0 || !isInterimDiscountEntryAllowed()) {
            return;
        }
        // Totals now, from the rows as they stand (item discounts may have just changed), with the
        // same total the settle uses (the adjusted one when "Allow Final Bill Total Without Restrictions" is on).
        // Not published here: the caller's updateTotal() publishes the finished totals.
        recountAfterBillLevelDiscountChange();
        if (InterimBillDiscount.exceedsCharges(itemDiscountTotal, chargeTypeDiscountTotal,
                billLevelDiscount, chargesTotalBeforeVat())
                || billLevelDiscountExceedsDiscountable()) {
            billLevelDiscount = 0;
            JsfUtil.addErrorMessage("The discount saved at the Interim Bill is more than the charges now, so it is not applied."
                    + " Enter the discount again.");
            recountAfterBillLevelDiscountChange();
        }
    }

    /**
     * Interim Bill page: saves the bill level discount (an amount) and its
     * comment on the admission. Writes only these two columns, so a stale copy
     * of the admission cannot undo other changes. The Final Bill reads them back.
     */
    public void saveInterimDiscount() {
        if (stalePostWasRefused()) {
            return;
        }
        runUnderTablesLock(() -> saveInterimDiscountUnderLock());
    }

    private void saveInterimDiscountUnderLock() {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (!isInterimDiscountEntryAllowed()) {
            JsfUtil.addErrorMessage("A discount cannot be saved at the Interim Bill for this admission.");
            return;
        }
        if (billLevelDiscount < 0) {
            billLevelDiscount = InterimBillDiscount.amountOrZero(patientEncounter.getInterimBillDiscount());
            JsfUtil.addErrorMessage("Bill level discount cannot be negative");
            return;
        }
        // Money precision: the amount is kept at 2 decimals, the same as the settle check uses.
        billLevelDiscount = InterimBillDiscount.roundToCents(billLevelDiscount);
        if (InterimBillDiscount.exceedsCharges(itemDiscountTotal, chargeTypeDiscountTotal,
                billLevelDiscount, chargesTotalBeforeVat())) {
            billLevelDiscount = InterimBillDiscount.amountOrZero(patientEncounter.getInterimBillDiscount());
            JsfUtil.addErrorMessage("Total discount cannot exceed total charges");
            return;
        }
        // The discount falls only on the charge types that allow discount (#26527).
        if (billLevelDiscountExceedsDiscountable()) {
            JsfUtil.addErrorMessage("Bill level discount cannot be more than the charges that allow discount ("
                    + discountableNetOf(getChargeItemTotals()).doubleValue() + "). Charge types that do not allow discount get no discount.");
            billLevelDiscount = InterimBillDiscount.amountOrZero(patientEncounter.getInterimBillDiscount());
            return;
        }
        Double toStore = InterimBillDiscount.amountToStore(billLevelDiscount);
        String comment = InterimBillDiscount.cleanComment(discountComment);
        // A null is written as a literal, not bound, so the update does not depend on how a null parameter is typed.
        Map<String, Object> params = new HashMap<>();
        params.put("id", patientEncounter.getId());
        StringBuilder set = new StringBuilder("update PatientEncounter pe set pe.interimBillDiscount = ");
        if (toStore == null) {
            set.append("null");
        } else {
            set.append(":amount");
            params.put("amount", toStore);
        }
        set.append(", pe.interimDiscountComment = ");
        if (comment == null) {
            set.append("null");
        } else {
            set.append(":comment");
            params.put("comment", comment);
        }
        set.append(" where pe.id = :id");
        // The finalized check and the write run under the per-admission lock that the Final Bill save
        // takes, so a Final Bill cannot be saved between them.
        final String updateJpql = set.toString();
        Boolean written = getFinalBillLockBean().withFinalBillVersionLock(patientEncounter, () -> {
            if (isFinalizedInDatabase()) {
                return false;
            }
            patientEncounterFacade.updateByJpql(updateJpql, params);
            patientEncounter.setInterimBillDiscount(toStore);
            patientEncounter.setInterimDiscountComment(comment);
            discountComment = comment;
            interimDiscountAtOpen = InterimBillDiscount.amountOrZero(toStore);
            interimDiscountCommentAtOpen = comment;
            // Payments may have been taken by another session since this page loaded; the due below must use them.
            refreshPaidFromDatabase();
            recalculateAfterBillLevelDiscountChange();
            rebuildCreditCompanyAllocations();
            // The saved snapshot (amount due) follows the new discount: no bill is created here, so nothing else
            // refreshes it. Written inside the lock, so it commits before the lock is released.
            persistLastProcessingSnapshot();
            return true;
        });
        if (!Boolean.TRUE.equals(written)) {
            billLevelDiscount = InterimBillDiscount.amountOrZero(patientEncounter.getInterimBillDiscount());
            JsfUtil.addErrorMessage(FINAL_BILL_SAVED_ELSEWHERE_MESSAGE);
            return;
        }
        JsfUtil.addSuccessMessage("Discount saved on the admission. The Final Bill will keep it.");
    }

    private boolean billLevelDiscountExceedsDiscountable() {
        return InwardDiscountableSpread.exceedsDiscountableNet(
                BigDecimal.valueOf(billLevelDiscount), discountableNetOf(getChargeItemTotals()));
    }

    /**
     * The user typed a percentage: it becomes an amount, the percentage of the
     * net of the charge types that allow discount (after item and charge-type
     * discounts, before VAT), rounded to 2 decimals. Then the normal amount
     * checks run on that amount (#26527).
     */
    public void listnerDiscountPercentChanged() {
        runUnderTablesLock(() -> listnerDiscountPercentChangedUnderLock());
    }

    private void listnerDiscountPercentChangedUnderLock() {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        if (billLevelDiscountPercent < 0 || billLevelDiscountPercent > 100) {
            billLevelDiscountPercent = 0;
            billLevelDiscount = 0;
            JsfUtil.addErrorMessage("Bill level discount percentage must be from 0 to 100");
        } else {
            billLevelDiscount = InwardDiscountableSpread.percentToAmount(billLevelDiscountPercent,
                    discountableNetOf(getChargeItemTotals())).doubleValue();
        }
        listnerDiscontAmmountChanged();
    }

    /** The user typed an amount: the helper percentage no longer matches, so it is cleared. */
    public void listnerDiscountAmountTyped() {
        runUnderTablesLock(() -> listnerDiscountAmountTypedUnderLock());
    }

    private void listnerDiscountAmountTypedUnderLock() {
        if (refuseWhenPageAdmissionDiffers()) {
            return;
        }
        billLevelDiscountPercent = 0;
        listnerDiscontAmmountChanged();
    }

    public void listnerDiscontAmmountChanged() {
        runUnderTablesLock(() -> listnerDiscontAmmountChangedUnderLock());
    }

    private void listnerDiscontAmmountChangedUnderLock() {
        if (billLevelDiscount < 0) {
            billLevelDiscount = 0;
            JsfUtil.addErrorMessage("Bill level discount cannot be negative");
        }
        if (billLevelDiscountExceedsDiscountable()) {
            JsfUtil.addErrorMessage("Bill level discount cannot be more than the charges that allow discount ("
                    + discountableNetOf(getChargeItemTotals()).doubleValue() + "). Charge types that do not allow discount get no discount.");
            billLevelDiscount = 0;
        }
        // Compared with the charges before VAT: the VAT row moves with the
        // discount, so it must not decide whether the discount is too large.
        if (itemDiscountTotal + chargeTypeDiscountTotal + billLevelDiscount > chargesTotalBeforeVat()) {
            billLevelDiscount = 0;
            JsfUtil.addErrorMessage("Total discount cannot exceed total charges");
        }
        // The discount changes the VAT, so recompute the VAT row and all totals.
        recalculateAfterBillLevelDiscountChange();
        rebuildCreditCompanyAllocations();
    }

    public boolean isShowOrginalBill() {
        return showOrginalBill;
    }

    public void setShowOrginalBill(boolean showOrginalBill) {
        this.showOrginalBill = showOrginalBill;
    }

    public String getChargeTypeLabel(com.divudi.core.data.inward.InwardChargeType type) {
        return configOptionApplicationController.getInwardChargeTypeLabel(type);
    }

    /**
     * Opt-in key for the configured Final Bill Order and labels on the
     * ungrouped final bill prints, the Custom 2 / Custom 3 totals and the
     * interim bill. Off by default: every method below then returns what the
     * page showed before.
     */
    public static final String USE_CONFIGURED_CHARGE_TYPE_ORDER_KEY
            = "Inward Final and Interim Bill - Use Configured Charge Type Order and Labels";

    public boolean isUseConfiguredChargeTypeOrderAndLabels() {
        Boolean on = configOptionApplicationController.getBooleanValueByKey(USE_CONFIGURED_CHARGE_TYPE_ORDER_KEY, false);
        return on != null && on;
    }

    /**
     * Bill items for display. Key off: the same list, untouched. Key on: a new
     * list in the configured Final Bill Order. Stored rows and values do not change.
     */
    public List<BillItem> getDisplayOrderedBillItems(List<BillItem> items) {
        if (items == null || !isUseConfiguredChargeTypeOrderAndLabels()) {
            return items;
        }
        return InwardChargeTypeDisplay.orderRows(items, BillItem::getInwardChargeType,
                configOptionApplicationController::getInwardChargeTypeFinalBillOrderIfSet);
    }

    /**
     * Charge rows of the interim screen for display. Key off: the live list.
     * Key on: a new list in the configured Final Bill Order (same row objects).
     */
    public List<ChargeItemTotal> getDisplayOrderedChargeItemTotals() {
        List<ChargeItemTotal> rows = getChargeItemTotals();
        if (rows == null || !isUseConfiguredChargeTypeOrderAndLabels()) {
            return rows;
        }
        // The same ordered list must come back on every request. The table sorts its
        // value list in place when a column header is clicked; a fresh list per request
        // would drop that sort. Rebuild only when a source row (same objects, same
        // order) or a configured order value changes.
        List<ChargeItemTotal> sourceSnapshot = new ArrayList<>(rows);
        List<Integer> orderSignature = new ArrayList<>(sourceSnapshot.size());
        for (ChargeItemTotal row : sourceSnapshot) {
            orderSignature.add(row.getInwardChargeType() == null ? null
                    : configOptionApplicationController.getInwardChargeTypeFinalBillOrderIfSet(row.getInwardChargeType()));
        }
        boolean sameRows = displayOrderedSource != null
                && displayOrderedSource.size() == sourceSnapshot.size();
        for (int i = 0; sameRows && i < sourceSnapshot.size(); i++) {
            sameRows = displayOrderedSource.get(i) == sourceSnapshot.get(i);
        }
        if (displayOrderedChargeItemTotals == null || !sameRows
                || !orderSignature.equals(displayOrderedSignature)) {
            displayOrderedChargeItemTotals = InwardChargeTypeDisplay.orderRows(rows, ChargeItemTotal::getInwardChargeType,
                    configOptionApplicationController::getInwardChargeTypeFinalBillOrderIfSet);
            displayOrderedSource = sourceSnapshot;
            displayOrderedSignature = orderSignature;
        }
        return displayOrderedChargeItemTotals;
    }

    private transient List<ChargeItemTotal> displayOrderedChargeItemTotals;
    /** Source rows, in order, that the cached list was built from. */
    private transient List<ChargeItemTotal> displayOrderedSource;
    /** Configured order value of each source row when the cached list was built. */
    private transient List<Integer> displayOrderedSignature;

    /**
     * Charge type name for the final and interim bill prints. Key off: the
     * enum's name, as the prints always showed. Key on: the custom label, then the "Name For" value, else that name.
     */
    public String getChargeTypeDisplayName(InwardChargeType type) {
        if (type == null) {
            return null;
        }
        if (!isUseConfiguredChargeTypeOrderAndLabels()) {
            return type.getName();
        }
        return configOptionApplicationController.getInwardChargeTypeConfiguredLabel(type, type.getName());
    }

    /**
     * Charge type label for the interim screen and the totals panels. Key off:
     * the label as before. Key on: the custom label, then the "Name For" value, else the same label as off.
     */
    public String getInterimChargeTypeLabel(InwardChargeType type) {
        if (type == null || !isUseConfiguredChargeTypeOrderAndLabels()) {
            return type == null ? null : getChargeTypeLabel(type);
        }
        return configOptionApplicationController.getInwardChargeTypeConfiguredLabel(type, getChargeTypeLabel(type));
    }

    /**
     * Opt-in toggle for folding grouped charge types into one summed line on the
     * standard Final Bill totals sections (Custom2 / Custom3). Uses the same
     * read-only getter and injected bean as {@code showBundledCustom1Format}
     * (see {@link #loadCustomBillFormatVisibility()}); the key auto-creates on
     * first read, so no migration is needed. Off by default: a hospital that
     * only set Final Bill Group values for the #23382 "Bundled Custom 1" feature
     * is unaffected until it explicitly enables this.
     */
    public boolean isBundleGroupedChargeTypesOnFinalBill() {
        return configOptionController.getBooleanValueByKeyReadOnly("Inward Final Bill - Bundle Grouped Charge Types", false);
    }

    /**
     * Read under tablesLock, also when the rows exist: calFinalValue() changes
     * the VAT row of the list, so a page must not iterate it meanwhile (#27115).
     * When a rebuild in another tab does not finish in time, the page gets the
     * last published rows of this admission (never null, never zeroed here).
     */
    public List<ChargeItemTotal> getChargeItemTotals() {
        if (!tryTablesLockForRender()) {
            PublishedTotals last = publishedForCurrentEncounter();
            return last != null ? last.rows : new ArrayList<>();
        }
        try {
            return chargeItemTotalsUnderLock();
        } finally {
            tablesLock().unlock();
        }
    }

    private List<ChargeItemTotal> chargeItemTotalsUnderLock() {
        if (chargeItemTotals == null) {
            if (childPatientEncouters == null || childPatientEncouters.isEmpty()) {
                childPatientEncouters = getInwardBean().fetchChildPatientEncounter(getPatientEncounter());
            }
            if (!createChargeItemTotals()) {
                // The admission changed during the rebuild; never hand the page a null list.
                return new ArrayList<>();
            }
            // This lazy path runs at render time when no action recomputed the
            // totals (e.g. the page is redisplayed after a validation failure).
            // Without recomputing here the charge tables show values while the
            // summary (gross/discount/total/due) stays at 0.
            calFinalValue();
            if (getPatientEncounter() != null) {
                paidByPatient = getInwardBean().getPaidByPatientValue(getPatientEncounter());
                paidByCompany = getInwardBean().getPaidByCompanyValue(getPatientEncounter());
                paid = paidByPatient + paidByCompany;
                due = (grantTotal - discount) - paid;
            }
            publishTotals();
        }
        // Read once: another request can run makeNull() after the rebuild.
        List<ChargeItemTotal> rows = chargeItemTotals;
        return rows != null ? rows : new ArrayList<>();
    }

    public void onEdit(RowEditEvent event) {
    }

    /**
     * The amount the allocation rows (companies + patient) must add up to: net
     * total after all discounts, less what is already paid.
     */
    public double getCreditDueToAllocate() {
        return Math.max(0.0, (grantTotal - discount) - paidByPatient - paidByCompany);
    }

    public List<CreditCompanyAllocation> getCreditCompanyAllocations() {
        return creditCompanyAllocations;
    }

    public void setCreditCompanyAllocations(List<CreditCompanyAllocation> creditCompanyAllocations) {
        this.creditCompanyAllocations = creditCompanyAllocations;
    }

    private List<Bill> additionalChargeBill;

    private void setKnownChargeTot(List<ChargeItemTotal> rows) {
        // The sums below read the saved PatientRoom columns, so make sure the
        // rooms have been recalculated and saved first. A lazy render that
        // reaches here with patientRooms still null would otherwise show the
        // last saved room charges (issue #24582).
        getPatientRooms();
        // Fetch all 7 PatientRoom charge sums in a single query
        Map<InwardChargeType, Double> roomSums = getInwardBean().getPatientRoomChargeSumsBulk(getPatientEncounter(), childPatientEncouters);

        // Shared with the Medicine issue/return list (InwardBeanController.fetchIssueTable())
        // so the total and the list can no longer drift apart (issue #23871).
        List<BillTypeAtomic> btas = getInwardBean().getInwardMedicineBillTypes();

        List<BillTypeAtomic> medicineCancellationBtas = new ArrayList<>();
        medicineCancellationBtas.add(BillTypeAtomic.PHARMACY_DIRECT_ISSUE_CANCELLED);
        medicineCancellationBtas.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION);
        medicineCancellationBtas.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_RETURN);
        medicineCancellationBtas.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_CANCELLATION);
        medicineCancellationBtas.add(BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_RETURN);
        medicineCancellationBtas.add(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION);
        medicineCancellationBtas.add(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_RETURN);
        // Credited on pharmacy accept, not on the ward's send (#25509).
        medicineCancellationBtas.add(BillTypeAtomic.ACCEPT_RETURN_MEDICINE_INWARD);
        medicineCancellationBtas.add(BillTypeAtomic.DIRECT_ISSUE_THEATRE_MEDICINE_CANCELLATION);
        medicineCancellationBtas.add(BillTypeAtomic.DIRECT_ISSUE_THEATRE_MEDICINE_RETURN);
        // A cancelled return adds back what the return deducted (#26105).
        medicineCancellationBtas.add(BillTypeAtomic.PHARMACY_RETURN_ITEMS_AND_PAYMENTS_CANCELLATION);

        for (ChargeItemTotal i : rows) {
            switch (i.getInwardChargeType()) {
                case AdmissionFee:
                    if (getPatientEncounter().getAdmissionType() != null) {
                        i.setTotal(getInwardBean().getAdmissionCharge(getPatientEncounter(), childPatientEncouters));
                    }
                    break;
                case Medicine:
                    if (!configOptionApplicationController.getBooleanValueByKey("Medicine, Sort by the type of department that issued it.", false)) {
                        double medicineNet = getInwardBean().calCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters);
                        double medicineGross = getInwardBean().calGrossCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters);
                        i.setTotal(medicineNet);
                        // Net total above already includes margin; break it out separately too
                        // so the Interim Bill's "Service Charge (Margin)" summary line isn't
                        // stuck at 0.00 for Medicine (QA report, 2026-10-01 — margin was always
                        // applied correctly per bill, just never surfaced here). Derived as
                        // net - gross rather than summed from Bill.margin directly: margin is
                        // set independently by close to a dozen different pharmacy issue/
                        // return/cancellation controllers, so deriving it from the two fields
                        // that actually drive the amount due elsewhere in the app (total,
                        // netTotal) is more robust than trusting a third field that could drift
                        // from them in an edge case (caught on #24213's follow-up review).
                        i.setGross(medicineGross);
                        i.setMargin(medicineNet - medicineGross);
                    }
                    break;
                case CancelledReturnedMedicine:
                    if (!configOptionApplicationController.getBooleanValueByKey("Medicine, Sort by the type of department that issued it.", false)) {
                        i.setTotal(getInwardBean().calCancelledCostOfIssueByBill(getPatientEncounter(), medicineCancellationBtas, childPatientEncouters));
                    }
                    break;
                case GeneralIssuing:
                    i.setTotal(getInwardBean().calNetCostOfIssue(getPatientEncounter(), BillType.StoreBhtPre, childPatientEncouters));
                    break;
                case ProfessionalCharge:
                    // Already covers assisting fees for a merged hospital.
                    i.setTotal(getInwardBean().calculateProfessionalCharges(getPatientEncounter(), childPatientEncouters, estimatedBillView));
                    break;
                case DoctorAndNurses:
                    i.setTotal(getInwardBean().calculateDoctorAndNurseCharges(getPatientEncounter(), childPatientEncouters));
                    break;
                case TechnicianAndParamedicalCharge:
                    // Its own bucket in merged and unmerged mode alike (issue #23982).
                    i.setTotal(getInwardBean().calculateTechnicianCharges(getPatientEncounter(), childPatientEncouters, estimatedBillView));
                    break;
            }
        }

        // Apply room-linked timed item sums after the category-specific switch above,
        // additively, so a timed item configured with one of the switch's own charge
        // categories (e.g. Medicine, ProfessionalCharge) is added on top of that
        // category's own total instead of being overwritten by it.
        for (ChargeItemTotal i : rows) {
            Double roomSum = roomSums.get(i.getInwardChargeType());
            if (roomSum != null) {
                i.setTotal(i.getTotal() + roomSum);
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("Medicine, Sort by the type of department that issued it.", false)) {
            List<DepartmentType> medicineIssueingDepartmentTypes = new ArrayList<>();
            medicineIssueingDepartmentTypes.add(DepartmentType.Etu);
            medicineIssueingDepartmentTypes.add(DepartmentType.Pharmacy);
            medicineIssueingDepartmentTypes.add(DepartmentType.Inward);
            medicineIssueingDepartmentTypes.add(DepartmentType.Theatre);
            medicineIssueingDepartmentTypes.add(DepartmentType.Store);
            medicineIssueingDepartmentTypes.add(DepartmentType.Inventry);

            for (DepartmentType dt : medicineIssueingDepartmentTypes) {
                switch (dt) {
                    case Etu: {
                        ChargeItemTotal etuDrugTotal = new ChargeItemTotal();
                        etuDrugTotal.setInwardChargeType(InwardChargeType.Etu_Medicine);
                        double net = getInwardBean().calCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Etu);
                        double gross = getInwardBean().calGrossCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Etu);
                        etuDrugTotal.setTotal(net);
                        etuDrugTotal.setGross(gross);
                        etuDrugTotal.setMargin(net - gross);
                        rows.add(etuDrugTotal);
                        break;
                    }
                    case Pharmacy: {
                        ChargeItemTotal pharmacyDrugTotal = new ChargeItemTotal();
                        pharmacyDrugTotal.setInwardChargeType(InwardChargeType.Pharmacy_Medicine);
                        double net = getInwardBean().calCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Pharmacy);
                        double gross = getInwardBean().calGrossCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Pharmacy);
                        pharmacyDrugTotal.setTotal(net);
                        pharmacyDrugTotal.setGross(gross);
                        pharmacyDrugTotal.setMargin(net - gross);
                        rows.add(pharmacyDrugTotal);
                        break;
                    }
                    case Inward: {
                        ChargeItemTotal inwardDrugTotal = new ChargeItemTotal();
                        inwardDrugTotal.setInwardChargeType(InwardChargeType.Inward_Medicine);
                        double net = getInwardBean().calCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Inward);
                        double gross = getInwardBean().calGrossCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Inward);
                        inwardDrugTotal.setTotal(net);
                        inwardDrugTotal.setGross(gross);
                        inwardDrugTotal.setMargin(net - gross);
                        rows.add(inwardDrugTotal);
                        break;
                    }
                    case Theatre: {
                        ChargeItemTotal theatreDrugTotal = new ChargeItemTotal();
                        theatreDrugTotal.setInwardChargeType(InwardChargeType.Theatre_Medicine);
                        double net = getInwardBean().calCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Theatre);
                        double gross = getInwardBean().calGrossCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Theatre);
                        theatreDrugTotal.setTotal(net);
                        theatreDrugTotal.setGross(gross);
                        theatreDrugTotal.setMargin(net - gross);
                        rows.add(theatreDrugTotal);
                        break;
                    }
                    case Store: {
                        ChargeItemTotal storeDrugTotal = new ChargeItemTotal();
                        storeDrugTotal.setInwardChargeType(InwardChargeType.Store_Medicine);
                        double net = getInwardBean().calCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Store);
                        double gross = getInwardBean().calGrossCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Store);
                        storeDrugTotal.setTotal(net);
                        storeDrugTotal.setGross(gross);
                        storeDrugTotal.setMargin(net - gross);
                        rows.add(storeDrugTotal);
                        break;
                    }
                    case Inventry: {
                        ChargeItemTotal inventryDrugTotal = new ChargeItemTotal();
                        inventryDrugTotal.setInwardChargeType(InwardChargeType.Etu_Medicine);
                        double net = getInwardBean().calCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Inventry);
                        double gross = getInwardBean().calGrossCostOfIssueByBill(getPatientEncounter(), btas, childPatientEncouters, DepartmentType.Inventry);
                        inventryDrugTotal.setTotal(net);
                        inventryDrugTotal.setGross(gross);
                        inventryDrugTotal.setMargin(net - gross);
                        rows.add(inventryDrugTotal);
                        break;
                    }
                    default:
                        throw new AssertionError();
                }
            }
        }
    }

    private void setServiceTotCategoryWise(List<ChargeItemTotal> rows) {
        // OPTIMIZED: Fetch all totals in ONE bulk query instead of N separate queries
        Map<InwardChargeType, Double> bulkTotals = getInwardBean().calServiceBillItemsTotalByInwardChargeTypeBulk(getPatientEncounter(), childPatientEncouters);
        // Service totals are gross + margin; show the discount already stored
        // on the service lines (Inward Discount Matrix, applied at billing) so
        // the interim due is net of it (issue #24011). Final-bill settle
        // recalculates it in calculateDiscount().
        Map<InwardChargeType, Double> bulkDiscounts = getInwardBean().calServiceBillItemsDiscountByInwardChargeTypeBulk(getPatientEncounter(), childPatientEncouters);

        for (ChargeItemTotal ch : rows) {
            Double total = bulkTotals.getOrDefault(ch.getInwardChargeType(), 0.0);
            ch.setTotal(ch.getTotal() + total);
            ch.setDiscount(ch.getDiscount() + bulkDiscounts.getOrDefault(ch.getInwardChargeType(), 0.0));
        }
    }

    public List<InwardBillItem> getInwardBillItemByType() {
        List<InwardBillItem> inwardBillItems = new ArrayList<>();
        for (InwardChargeType i : InwardChargeType.values()) {
            InwardBillItem tmp = new InwardBillItem();
            tmp.setInwardChargeType(i);
            tmp.setBillItems(getInwardBean().getService(i, getPatientEncounter()));
            inwardBillItems.add(tmp);
        }

        return inwardBillItems;

    }

    public void calculateDuration() {
        if (patientEncounter.getDateOfAdmission() != null && patientEncounter.getDateOfDischarge() != null) {
            // Convert java.util.Date to LocalDateTime
            LocalDateTime admissionDateTime = patientEncounter.getDateOfAdmission().toInstant()
                    .atZone(ZoneId.systemDefault())
                    .toLocalDateTime();
            LocalDateTime dischargeDateTime = patientEncounter.getDateOfDischarge().toInstant()
                    .atZone(ZoneId.systemDefault())
                    .toLocalDateTime();

            // Calculate duration between admission and discharge
            Duration durationObj = Duration.between(admissionDateTime, dischargeDateTime);

            long days = durationObj.toDays();
            long hours = durationObj.toHours() % 24;
            long minutes = durationObj.toMinutes() % 60;
            long seconds = durationObj.getSeconds() % 60;

            // Format the result as a string
            this.duration = String.format("%d days, %d hours, %d minutes, %d seconds", days, hours, minutes, seconds);
        }
    }

    private void setTimedServiceTotCategoryWise(List<ChargeItemTotal> rows) {
        // OPTIMIZED: Fetch all totals in ONE bulk query
        Map<InwardChargeType, Double> bulkTotals = getInwardBean().getTimedItemFeeTotalByInwardChargeTypeBulk(getPatientEncounter(), childPatientEncouters);

        for (ChargeItemTotal ch : rows) {
            Double total = bulkTotals.getOrDefault(ch.getInwardChargeType(), 0.0);
            ch.setTotal(ch.getTotal() + total);
        }
    }

    public void setChargeItemTotals(List<ChargeItemTotal> chargeItemTotals) {
        this.chargeItemTotals = chargeItemTotals;
    }

    public Bill getCurrent() {
        if (current == null) {
            current = new BilledBill();
        }
        return current;
    }

    public void setCurrent(Bill current) {
        this.current = current;
    }

    /**
     * Pure read: serves the PDF bytes already fetched/generated by whichever
     * navigation method routed into inward_bill_final.xhtml's print-preview
     * mode (see {@link #refreshFinalBillPdfSnapshot()}). Mirrors
     * {@code InwardSearch.getFinalBillPdfSnapshotStream()} exactly, including
     * resolving the PR #23848 review finding #1 cross-tab/cross-session leak
     * the same way: {@code p:media} is wired with {@code cache="false"},
     * which makes PrimeFaces re-invoke this getter completely fresh on the
     * async dynamic-resource fetch - a genuinely separate, later request
     * from the page's initial render, by which point this session's
     * {@link #current} / cache fields may have moved on to a different bill.
     * {@code inward_bill_final.xhtml} nests
     * {@code <f:param name="finalBillId" value="#{bhtSummeryController.current.id}" />}
     * inside the {@code p:media}, so PrimeFaces appends that id to the
     * resource URL and this getter can resolve the response for THAT id
     * independently of session state (see
     * {@link #buildFinalBillPdfSnapshotStreamForBillId(Long)}). Falls back to
     * the previous session-cache-based behavior only when no such parameter
     * is present.
     */
    public StreamedContent getFinalBillPdfSnapshotStream() {
        Long requestedBillId = readFinalBillIdRequestParam();
        if (requestedBillId != null) {
            return buildFinalBillPdfSnapshotStreamForBillId(requestedBillId);
        }

        FinalBillPdfSnapshotCacheEntry entry = this.finalBillPdfSnapshotCacheEntry;
        if (entry == null || entry.getBytes() == null) {
            return null;
        }
        if (current == null || current.getId() == null || !current.getId().equals(entry.getBillId())) {
            return null;
        }
        byte[] bytes = entry.getBytes();
        String fileName = sanitizedFinalBillPdfFileName(current.getDeptId(), current.getId());
        return DefaultStreamedContent.builder()
                .name(fileName)
                .contentType("application/pdf")
                .stream(() -> new ByteArrayInputStream(bytes))
                .build();
    }

    /**
     * Same sanitization {@code InwardSearch} applies before using
     * {@code deptId} in a downloaded file name: a raw {@code deptId} like
     * {@code "Inward/INWFINAL/192/1"} contains {@code /}, which is not valid
     * inside a file name and would otherwise truncate or corrupt the
     * browser's saved/displayed name.
     */
    private String sanitizedFinalBillPdfFileName(String deptId, Long billId) {
        String safeName = deptId == null ? String.valueOf(billId) : deptId.replaceAll("[^A-Za-z0-9._-]", "_");
        return safeName + ".pdf";
    }

    /**
     * Reads the {@code finalBillId} request parameter that {@code p:media}
     * appends to its dynamic-resource fetch URL (via the nested
     * {@code f:param} in {@code inward_bill_final.xhtml}), if present and
     * parseable. Returns {@code null} when absent or malformed so callers
     * can fall back to the legacy session-cache-based behavior. Mirrors
     * {@code InwardSearch.readFinalBillIdRequestParam()}.
     */
    private Long readFinalBillIdRequestParam() {
        try {
            String param = FacesContext.getCurrentInstance()
                    .getExternalContext().getRequestParameterMap().get("finalBillId");
            if (param == null || param.isEmpty()) {
                return null;
            }
            return Long.valueOf(param);
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * Resolves the PDF stream for a specific, explicitly-requested bill id,
     * independent of this session's mutable {@link #current} /
     * {@link #finalBillPdfSnapshotCacheEntry} fields. Serves the session cache
     * only when it happens to already match the requested id; otherwise
     * returns {@code null} rather than looking the requested id up
     * independently. Mirrors
     * {@code InwardSearch.buildFinalBillPdfSnapshotStreamForBillId(Long)},
     * including why: {@code finalBillId} is a plain, client-editable URL
     * query parameter (PrimeFaces' {@code DynamicContentSrcBuilder} just
     * string-concatenates it onto the generated resource URL; {@code pfdrid}
     * is a hash of the fixed EL expression string, constant across all
     * sessions/bills, not a per-render secret). An earlier version of this
     * method treated a mismatch as "resolve the requested id directly" -
     * {@code getBillFacade().find(requestedBillId)} followed by serving that
     * bill's PDF once approved - which let any authenticated user download
     * any other patient's approved final bill by hand-editing the id in the
     * URL. Returning {@code null} on mismatch still closes the original
     * cross-tab/cross-session race (a mismatched request never gets served
     * the WRONG bill's data - it just gets nothing, which the page already
     * renders as its existing "could not be loaded" fallback panel) without
     * that unauthorized lookup-and-serve path.
     */
    private StreamedContent buildFinalBillPdfSnapshotStreamForBillId(Long requestedBillId) {
        FinalBillPdfSnapshotCacheEntry entry = this.finalBillPdfSnapshotCacheEntry;
        if (entry != null && entry.getBytes() != null && requestedBillId.equals(entry.getBillId())) {
            byte[] cachedBytes = entry.getBytes();
            String fileName = (current != null && requestedBillId.equals(current.getId()))
                    ? sanitizedFinalBillPdfFileName(current.getDeptId(), current.getId())
                    : sanitizedFinalBillPdfFileName(null, requestedBillId);
            return DefaultStreamedContent.builder()
                    .name(fileName)
                    .contentType("application/pdf")
                    .stream(() -> new ByteArrayInputStream(cachedBytes))
                    .build();
        }

        // Session cache is absent or belongs to a different bill than the
        // one this resource request was generated for. Do NOT perform an
        // independent, unauthorized lookup of the requested id - that would
        // let a client-edited finalBillId serve any other patient's PDF.
        return null;
    }

    /**
     * Generates/fetches the final bill PDF snapshot for {@link #current} and
     * caches the bytes for {@link #getFinalBillPdfSnapshotStream()} to serve
     * as a pure read. A no-op (clears the cache and returns) whenever
     * {@link #current} is null or not yet approved - which is the case on
     * every normal path into this page's print-preview mode, since
     * {@link #current} is always a freshly created or just-settled,
     * unapproved bill there. It only actually populates the cache on the one
     * path this exists to guard against: this session's {@link #current}
     * happening to already be approved (e.g. approved from another tab/page
     * without this bean's state being reset) when print-preview mode is
     * (re-)entered. Must be called by every navigation method that puts this
     * page into print-preview mode, same convention as
     * {@code InwardSearch.refreshFinalBillPdfSnapshot()}.
     *
     * <p>Captures {@link #current} into a local at entry and uses only that
     * local for every check, the service call, and the cache entry's id -
     * never re-reading the {@link #current} field partway through, for the
     * same reason as {@code InwardSearch.refreshFinalBillPdfSnapshot()}: a
     * concurrent request reassigning {@link #current} between the service
     * call and the cache-entry construction could otherwise still produce
     * a mismatched (billId, bytes) pair.
     */
    private void refreshFinalBillPdfSnapshot() {
        Bill snapshotBill = current;
        finalBillPdfSnapshotCacheEntry = null;
        if (snapshotBill == null || snapshotBill.getApproveAt() == null) {
            return;
        }
        try {
            byte[] bytes = finalBillPdfSnapshotService.getOrCreateSnapshot(snapshotBill);
            finalBillPdfSnapshotCacheEntry = new FinalBillPdfSnapshotCacheEntry(snapshotBill.getId(), bytes);
        } catch (Exception ex) {
            // Degrade gracefully, same rationale as InwardSearch: a snapshot
            // failure must not block navigation into this page - the
            // rendered="...finalBillPdfSnapshotStream eq null" fallback panel
            // in inward_bill_final.xhtml covers this case.
            java.util.logging.Logger.getLogger(BhtSummeryController.class.getName())
                    .log(java.util.logging.Level.SEVERE, "Final bill PDF snapshot fetch/generation failed", ex);
        }
    }

    public Bill getOriginalBill() {
        if (originalBill == null) {
            originalBill = new BilledBill();
        }
        return originalBill;
    }

    public void setOriginalBill(Bill originalBill) {
        this.originalBill = originalBill;
    }

    public Bill getTempBill() {
        if (tempBill == null) {
            tempBill = new BilledBill();
        }
        return tempBill;
    }

    public void setTempBill(Bill tempBill) {
        this.tempBill = tempBill;
    }

    /** Saves the comment of an issued medicine bill shown on the interim page; refused when the page is stale. */
    public void saveIssueComment(Bill issueBill) {
        if (refuseStaleRequest()) {
            return;
        }
        billController.save(issueBill);
    }

    public void prepareNewBill() {
        if (refuseStaleRequest()) {
            return;
        }
        runUnderTablesLock(() -> prepareNewBillUnderLock());
    }

    private void prepareNewBillUnderLock() {
        patientEncounter = null;
        makeNull();

    }

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public FinalBillLockBean getFinalBillLockBean() {
        return finalBillLockBean;
    }

    public void setFinalBillLockBean(FinalBillLockBean finalBillLockBean) {
        this.finalBillLockBean = finalBillLockBean;
    }

    public DischargeController getDischargeController() {
        return dischargeController;
    }

    public void setDischargeController(DischargeController dischargeController) {
        this.dischargeController = dischargeController;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    public InwardTimedItemController getInwardTimedItemController() {
        return inwardTimedItemController;
    }

    public void setInwardTimedItemController(InwardTimedItemController inwardTimedItemController) {
        this.inwardTimedItemController = inwardTimedItemController;
    }

    public PatientEncounterFacade getPatientEncounterFacade() {
        return patientEncounterFacade;
    }

    public void setPatientEncounterFacade(PatientEncounterFacade patientEncounterFacade) {
        this.patientEncounterFacade = patientEncounterFacade;
    }

    public List<Bill> getAdditionalChargeBill() {
        if (additionalChargeBill == null) {
            additionalChargeBill = getInwardBean().fetchOutSideBill(getPatientEncounter(), childPatientEncouters);
        }
        return additionalChargeBill;
    }

    public void setAdditionalChargeBill(List<Bill> additionalChargeBill) {
        this.additionalChargeBill = additionalChargeBill;
    }

    public PatientItem getTmpPI() {
        return tmpPI;
    }

    public void setTmpPI(PatientItem tmpPI) {
        this.tmpPI = tmpPI;
    }

    public Date getToTime() {
        return toTime;
    }

    public void setToTime(Date toTime) {
        this.toTime = toTime;
    }

    public List<DepartmentBillItems> getDepartmentBillItems() {
        if (departmentBillItems == null) {
            departmentBillItems = getInwardBean().createDepartmentBillItemsOptimized(patientEncounter, null, childPatientEncouters);
        }
        return departmentBillItems;
    }

    public void setDepartmentBillItems(List<DepartmentBillItems> departmentBillItems) {
        this.departmentBillItems = departmentBillItems;
    }

    /**
     * Returns the most recently checked inward BillItem for the given service
     * item of the current patient encounter, or null if none has been checked.
     * The Service Details tab binds to its {@code bill.checkedBy} /
     * {@code bill.checkeAt} to show "Checked By" / "Checked At".
     */
    public BillItem getLatestCheckedBillItem(Item item) {
        if (item == null || item.getId() == null) {
            return null;
        }
        if (latestCheckedBillItemsByItem == null) {
            latestCheckedBillItemsByItem = getInwardBean().getLatestCheckedBillItemsByItem(patientEncounter);
        }
        return latestCheckedBillItemsByItem.get(item.getId());
    }

    public DepartmentFacade getDepartmentFacade() {
        return departmentFacade;
    }

    public void setDepartmentFacade(DepartmentFacade departmentFacade) {
        this.departmentFacade = departmentFacade;
    }

    public InwardMemberShipDiscount getInwardMemberShipDiscount() {
        return inwardMemberShipDiscount;
    }

    public void setInwardMemberShipDiscount(InwardMemberShipDiscount inwardMemberShipDiscount) {
        this.inwardMemberShipDiscount = inwardMemberShipDiscount;
    }

    public List<Bill> getPharmacyIssues() {
        return pharmacyIssues;
    }

    public void setPharmacyIssues(List<Bill> pharmacyIssues) {
        this.pharmacyIssues = pharmacyIssues;
    }

    public List<Bill> getStoreIssues() {
        return storeIssues;
    }

    public void setStoreIssues(List<Bill> storeIssues) {
        this.storeIssues = storeIssues;
    }

    public InwardBeanController getInwardBean() {
        return inwardBean;
    }

    public void setInwardBean(InwardBeanController inwardBean) {
        this.inwardBean = inwardBean;
    }

    public double getAdjustedTotal() {
        return adjustedTotal;
    }

    public void setAdjustedTotal(double adjustedTotal) {
        this.adjustedTotal = adjustedTotal;
    }

    public ItemFacade getItemFacade() {
        return itemFacade;
    }

    public void setItemFacade(ItemFacade itemFacade) {
        this.itemFacade = itemFacade;
    }

    public List<BillItem> getBillItems() {
        return billItems;
    }

    public void setBillItems(List<BillItem> billItems) {
        this.billItems = billItems;
    }

    public Item getItem() {
        return item;
    }

    public void setItem(Item item) {
        billItems = getInwardBean().createBillItems(item, getPatientEncounter());
        this.item = item;
    }

    public List<BillItem> getPharmacyItems() {
        return pharmacyItems;
    }

    public void setPharmacyItems(List<BillItem> pharmacyItems) {
        this.pharmacyItems = pharmacyItems;
    }

    public Date getDate() {
        return date;
    }

    public void setDate(Date date) {
        this.date = date;
    }

    public boolean isChanged() {
        return changed;
    }

    public void setChanged(boolean changed) {
        this.changed = changed;
    }

    public AdmissionTypeFacade getAdmissionTypeFacade() {
        return admissionTypeFacade;
    }

    public void setAdmissionTypeFacade(AdmissionTypeFacade admissionTypeFacade) {
        this.admissionTypeFacade = admissionTypeFacade;
    }

    public WebUserController getWebUserController() {
        return webUserController;
    }

    public void setWebUserController(WebUserController webUserController) {
        this.webUserController = webUserController;
    }

    public List<Bill> getSurgeryBills() {
        return surgeryBills;
    }

    public void setSurgeryBills(List<Bill> surgeryBills) {
        this.surgeryBills = surgeryBills;
    }

    public Bill getSurgeryBill() {
        return surgeryBill;
    }

    public void setSurgeryBill(Bill surgeryBill) {
        this.surgeryBill = surgeryBill;
    }

    public double getPaidByPatient() {
        return paidByPatient;
    }

    public void setPaidByPatient(double paidByPatient) {
        this.paidByPatient = paidByPatient;
    }

    public double getPaidByCompany() {
        return paidByCompany;
    }

    public void setPaidByCompany(double paidByCompany) {
        this.paidByCompany = paidByCompany;
    }

    public String getDuration() {
        calculateDuration();
        return duration;
    }

    public void setDuration(String duration) {
        this.duration = duration;
    }

    public boolean isPatientEncounterHasProvisionalBill() {
        return patientEncounterHasProvisionalBill;
    }

    public void setPatientEncounterHasProvisionalBill(boolean patientEncounterHasProvisionalBill) {
        this.patientEncounterHasProvisionalBill = patientEncounterHasProvisionalBill;
    }

    public List<PatientEncounter> getChildPatientEncouters() {
        return childPatientEncouters;
    }

    public void setChildPatientEncouters(List<PatientEncounter> childPatientEncouters) {
        this.childPatientEncouters = childPatientEncouters;
    }

    /**
     * Computes a detailed duration breakdown for a PatientRoom that mirrors the
     * slot-counting logic in InwardBeanController.calCount(). Used by the room
     * details page to show how the billed slot count is derived.
     */
    public RoomDurationBreakdown getRoomDurationBreakdown(PatientRoom pr) {
        if (pr == null || pr.getRoomFacilityCharge() == null
                || pr.getRoomFacilityCharge().getTimedItemFee() == null
                || pr.getAdmittedAt() == null) {
            return null;
        }
        TimedItemFee tif = pr.getRoomFacilityCharge().getTimedItemFee();
        Date dischargedAt = pr.getDischargedAt() != null ? pr.getDischargedAt() : new Date();

        long totalMinutes = CommonFunctions.calculateDurationMin(pr.getAdmittedAt(), dischargedAt);

        // A one-time charge is billed as a single slot regardless of the stay,
        // matching what calCount() returns for it.
        if (tif.isOneTime()) {
            return new RoomDurationBreakdown(totalMinutes, 0, 0, totalMinutes, 0, false, 1);
        }

        double slotMinutes = tif.getDurationMinutes();
        double overshootMinutes = tif.getOverShootMinutes();

        if (slotMinutes == 0) {
            return new RoomDurationBreakdown(totalMinutes, slotMinutes, 0, totalMinutes, overshootMinutes, false, 0);
        }

        long completeSlots = (long) (totalMinutes / slotMinutes);
        double remainderMinutes = totalMinutes - (completeSlots * slotMinutes);
        boolean extraSlotCharged = (overshootMinutes != 0 && overshootMinutes <= remainderMinutes) || completeSlots == 0;
        long billedSlots = completeSlots + (extraSlotCharged ? 1 : 0);

        return new RoomDurationBreakdown(totalMinutes, slotMinutes, completeSlots,
                remainderMinutes, overshootMinutes, extraSlotCharged, billedSlots);
    }

    /**
     * The room-category price-matrix margin percentage applied to this room's
     * Room Charge, derived from the already-computed calculated/margin fields
     * (set by InwardRoomChargeCalculationService). Returns null when no matrix row applied.
     */
    public Double getRoomMatrixPercent(PatientRoom pr) {
        if (pr == null || pr.getMarginRoomCharge() == 0.0) {
            return null;
        }
        double slotRate = pr.getCalculatedRoomCharge() - pr.getMarginRoomCharge();
        if (slotRate == 0.0) {
            return null;
        }
        return (pr.getMarginRoomCharge() / slotRate) * 100.0;
    }

    public static class RoomDurationBreakdown {

        private final long totalMinutes;
        private final double slotMinutes;
        private final long completeSlots;
        private final double remainderMinutes;
        private final double overshootMinutes;
        private final boolean extraSlotCharged;
        private final long billedSlots;

        public RoomDurationBreakdown(long totalMinutes, double slotMinutes, long completeSlots,
                double remainderMinutes, double overshootMinutes,
                boolean extraSlotCharged, long billedSlots) {
            this.totalMinutes = totalMinutes;
            this.slotMinutes = slotMinutes;
            this.completeSlots = completeSlots;
            this.remainderMinutes = remainderMinutes;
            this.overshootMinutes = overshootMinutes;
            this.extraSlotCharged = extraSlotCharged;
            this.billedSlots = billedSlots;
        }

        public long getTotalMinutes() {
            return totalMinutes;
        }

        public long getTotalHours() {
            return totalMinutes / 60;
        }

        public long getTotalRemainingMinutes() {
            return totalMinutes % 60;
        }

        public double getSlotMinutes() {
            return slotMinutes;
        }

        public double getSlotHours() {
            return slotMinutes / 60.0;
        }

        public long getCompleteSlots() {
            return completeSlots;
        }

        public double getRemainderMinutes() {
            return remainderMinutes;
        }

        public long getRemainderHours() {
            return (long) remainderMinutes / 60;
        }

        public long getRemainderRemainingMinutes() {
            return (long) remainderMinutes % 60;
        }

        public double getOvershootMinutes() {
            return overshootMinutes;
        }

        public double getOvershootHours() {
            return overshootMinutes / 60.0;
        }

        public boolean isExtraSlotCharged() {
            return extraSlotCharged;
        }

        public long getBilledSlots() {
            return billedSlots;
        }
    }

}
