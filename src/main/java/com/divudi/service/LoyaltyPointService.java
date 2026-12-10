package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.LoyaltyEntryType;
import com.divudi.core.data.dto.LoyaltyLedgerRowDTO;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.PaymentType;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.PatientMergeRecord;
import com.divudi.core.entity.membership.LoyaltyPointEntry;
import com.divudi.core.entity.membership.LoyaltyRate;
import com.divudi.core.entity.membership.MembershipScheme;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.LoyaltyPointEntryFacade;
import com.divudi.core.facade.LoyaltyRateFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientMergeRecordFacade;
import com.divudi.core.data.PatientMergeStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Objects;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.annotation.Resource;
import javax.ejb.EJB;
import javax.ejb.SessionContext;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import java.util.function.LongSupplier;
import javax.inject.Inject;

/**
 * Loyalty points (issue #25848). Points earned are a percent of the bill, by
 * membership scheme and bill type. Points are spent as the payment method
 * Patient Points. Every movement is a ledger row; the balance is the sum of
 * the rows of the patient. 1 point is 1 currency unit when spent.
 */
@Stateless
public class LoyaltyPointService {

    private static final Logger LOGGER = Logger.getLogger(LoyaltyPointService.class.getName());

    public static final String ENABLED_KEY = "Loyalty Points - Enabled";

    private static final List<LoyaltyEntryType> EARN_TYPES = Arrays.asList(
            LoyaltyEntryType.EARN, LoyaltyEntryType.EARN_CANCEL, LoyaltyEntryType.EARN_RETURN);
    private static final List<LoyaltyEntryType> REDEEM_TYPES = Arrays.asList(
            LoyaltyEntryType.REDEEM, LoyaltyEntryType.REDEEM_CANCEL, LoyaltyEntryType.REDEEM_RETURN);

    @EJB
    private LoyaltyPointEntryFacade entryFacade;
    @EJB
    private LoyaltyRateFacade rateFacade;
    @EJB
    private PatientFacade patientFacade;
    @EJB
    private PatientMergeRecordFacade patientMergeRecordFacade;
    @EJB
    private BillFacade billFacade;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @Resource
    private SessionContext sessionContext;

    /**
     * The business proxy of this bean: a call through it starts the transaction of the called
     * method. A call on "this" does not. Outside a container (unit tests) this is the bean itself.
     */
    LoyaltyPointService self() {
        return sessionContext == null ? this : sessionContext.getBusinessObject(LoyaltyPointService.class);
    }

    /** Reads the configuration cache (no database read), so it is cheap to call often. */
    public boolean isEnabled() {
        return configOptionApplicationController.getBooleanValueByKey(ENABLED_KEY, false);
    }

    /**
     * Whole points that pay an amount: 1 point is 1 currency unit, rounded up so
     * that the points never pay less than the amount.
     */
    public static long pointsForAmount(double amount) {
        if (amount <= 0) {
            return 0L;
        }
        return new BigDecimal(Double.toString(amount)).setScale(0, RoundingMode.CEILING).longValueExact();
    }

    /**
     * Whole points earned: bill value times the percent rate, rounded down.
     */
    public static long pointsEarned(double billValue, double ratePercent) {
        if (billValue <= 0 || ratePercent <= 0) {
            return 0L;
        }
        return new BigDecimal(Double.toString(billValue))
                .multiply(new BigDecimal(Double.toString(ratePercent)))
                .divide(new BigDecimal(100), 0, RoundingMode.FLOOR)
                .longValueExact();
    }

    public long balanceOf(Patient patient) {
        if (patient == null || patient.getId() == null) {
            return 0L;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("pid", patient.getId());
        return entryFacade.findLongByJpqlStrict(
                "select sum(e.points) from LoyaltyPointEntry e where e.patient.id=:pid", m);
    }

    /** True when the balance is shown for the patient: loyalty is on and the patient is saved. */
    public boolean isBalanceShown(Patient patient) {
        return isEnabled() && patient != null && patient.getId() != null;
    }

    /** Text for the screens, such as "120 points". Never throws. */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public String balanceText(Patient patient) {
        if (!isBalanceShown(patient)) {
            return "";
        }
        try {
            return formatBalance(balanceOf(patient));
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Loyalty balance could not be read. Patient " + patient.getId(), e);
            return "Not available";
        }
    }

    public static String formatBalance(long points) {
        return points + (points == 1 ? " point" : " points");
    }

    /** Percent rate for the scheme and bill type; 0 when none is set. */
    public double rateFor(MembershipScheme scheme, BillTypeAtomic billTypeAtomic) {
        if (scheme == null || scheme.getId() == null || billTypeAtomic == null) {
            return 0.0;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("ms", scheme.getId());
        m.put("bta", billTypeAtomic);
        m.put("ret", false);
        LoyaltyRate r = rateFacade.findFirstByJpql(
                "select r from LoyaltyRate r where r.retired=:ret and r.membershipScheme.id=:ms"
                + " and r.billTypeAtomic=:bta order by r.id desc", m);
        return r == null ? 0.0 : r.getRatePercent();
    }

    public static final String NO_POINTS_TO_RETURN_MESSAGE = "Patient Points cannot be the cancel or refund method for this bill."
            + " The bill was not paid by Patient Points, or its points are already returned."
            + " Choose another payment method.";

    public static final String POINTS_NOT_ON_THIS_SCREEN_MESSAGE = "Patient Points cannot pay on this screen yet."
            + " Choose another payment method.";

    /**
     * True when the method, or a line of Multiple Payment Methods, is Patient
     * Points.
     */
    public static boolean usesPatientPoints(PaymentMethod method, PaymentMethodData data) {
        if (method == PaymentMethod.PatientPoints) {
            return true;
        }
        if (method == PaymentMethod.MultiplePaymentMethods && data != null
                && data.getPaymentMethodMultiple() != null
                && data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() != null) {
            for (ComponentDetail cd : data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                if (cd != null && cd.getPaymentMethod() == PaymentMethod.PatientPoints) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Pure rule: a refund in Patient Points is refused when no points are
     * still spent on the paid bill. Returns null when it is fine.
     */
    public static String pointsRefundRefusal(boolean enabled, boolean refundInPoints, long stillSpent) {
        if (!enabled || !refundInPoints || stillSpent > 0) {
            return null;
        }
        return NO_POINTS_TO_RETURN_MESSAGE;
    }

    /**
     * Refusal message when Patient Points is chosen as the cancel or refund
     * method of a bill that has no points still spent; null when it is fine
     * or loyalty is off. An individual bill of a batch is mapped to its batch
     * bill, which holds the redeem row.
     */
    public String patientPointsRefundRefusal(Bill original, PaymentMethod method, PaymentMethodData data) {
        if (!isEnabled() || original == null || !usesPatientPoints(method, data)) {
            return null;
        }
        Bill paidBill = original.getBackwardReferenceBill() != null ? original.getBackwardReferenceBill() : original;
        return pointsRefundRefusal(true, true, redeemedNetOfBill(paidBill));
    }

    /**
     * Refusal message when Patient Points is chosen on a settle screen that
     * does not take points yet; null when it is fine or loyalty is off.
     */
    public String patientPointsNotSupportedRefusal(PaymentMethod method, PaymentMethodData data) {
        if (!isEnabled() || !usesPatientPoints(method, data)) {
            return null;
        }
        return POINTS_NOT_ON_THIS_SCREEN_MESSAGE;
    }

    /** Points still held by the bill: earned minus taken back. */
    public long earnedNetOfBill(Bill bill) {
        return sumForBill(bill, EARN_TYPES);
    }

    /** Points still spent on the bill (positive number): redeemed minus returned. */
    public long redeemedNetOfBill(Bill bill) {
        return 0 - sumForBill(bill, REDEEM_TYPES);
    }

    /** Points redeemed on the bill in total (positive number), before any give-back. */
    private long grossRedeemedOfBill(Bill bill) {
        return 0 - sumForBill(bill, Arrays.asList(LoyaltyEntryType.REDEEM));
    }

    private long sumForBill(Bill bill, List<LoyaltyEntryType> types) {
        if (bill == null || bill.getId() == null) {
            return 0L;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("bid", bill.getId());
        m.put("types", types);
        return entryFacade.findLongByJpqlStrict(
                "select sum(e.points) from LoyaltyPointEntry e where e.bill.id=:bid and e.entryType in :types", m);
    }

    private long grossEarnedOfBill(Bill bill) {
        Map<String, Object> m = new HashMap<>();
        m.put("bid", bill.getId());
        m.put("type", LoyaltyEntryType.EARN);
        return entryFacade.findLongByJpqlStrict(
                "select sum(e.points) from LoyaltyPointEntry e where e.bill.id=:bid and e.entryType=:type", m);
    }

    /**
     * Earns points for a settled bill. Does nothing when loyalty is off, the
     * patient has no membership scheme, no rate is set, the payment is not a
     * non-credit method, or the bill already earned points. The earn base is the
     * full bill value, also when points pay for the bill.
     *
     * @return points earned
     */
    public long earnForBill(Bill bill, Patient patient, PaymentMethod paymentMethod,
            WebUser creater, Department department, Institution institution) {
        if (!isEnabled() || bill == null || bill.getId() == null || patient == null || patient.getId() == null) {
            return 0L;
        }
        if (paymentMethod == null || paymentMethod.getPaymentType() != PaymentType.NON_CREDIT) {
            return 0L;
        }
        if (patient.getPerson() == null) {
            return 0L;
        }
        // The bill row lock is the first database statement. It serialises earns of one
        // bill, and the reads after it start their snapshot after the lock was granted,
        // so a second earn sees the first EARN row. The row exists, so there is no gap lock
        // (a locking read on the empty EARN range of a new bill would take one and deadlock).
        billFacade.findWithLock(bill.getId());
        return earnAfterBillLock(bill, patient, creater, department, institution);
    }

    /** Points earned and the message for the cashier when a bill needs a check. */
    public static class EarnResult {

        private final long points;
        private final String message;

        public EarnResult(long points, String message) {
            this.points = points;
            this.message = message;
        }

        public long getPoints() {
            return points;
        }

        /** Null when every bill was handled. */
        public String getMessage() {
            return message;
        }
    }

    /**
     * Earns points for each bill of a settle. Each bill is its own transaction. When the
     * database stops an earn because of a deadlock or lock wait, the earn runs once more in a
     * new transaction. A second failure logs SEVERE, sets the message "points need a check",
     * and the next bills still run. Never throws.
     *
     * Where the retry runs: here, with no transaction of its own (NOT_SUPPORTED), and the
     * controller calls it after the bill save has returned, so the bills are committed
     * before any earn starts. A retry is never inside the bill save: a later failure of the
     * bill save cannot leave an earn row for a bill that was rolled back.
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public EarnResult earnForBills(List<Bill> bills, Patient patient, PaymentMethod paymentMethod,
            WebUser creater, Department department, Institution institution) {
        long total = 0L;
        boolean failed = false;
        if (bills != null) {
            for (Bill b : bills) {
                try {
                    total += withRetry(() -> self().earnForBill(b, patient, paymentMethod, creater, department, institution));
                } catch (RuntimeException e) {
                    failed = true;
                    LOGGER.log(Level.SEVERE, "Loyalty points were not earned. Bill " + (b == null ? null : b.getId()), e);
                }
            }
        }
        return new EarnResult(total, failed
                ? "Some loyalty points were not earned. The points need a check. Please inform the administrator."
                : null);
    }

    /**
     * Runs the call; when it fails with a deadlock or lock wait, runs it once more. Each call
     * must start its own transaction (call through self()), and this method must have none.
     */
    long withRetry(LongSupplier call) {
        try {
            return call.getAsLong();
        } catch (RuntimeException first) {
            if (!isRetryable(first)) {
                throw first;
            }
            LOGGER.log(Level.WARNING, "Loyalty step stopped by the database; running it once more.", first);
            return call.getAsLong();
        }
    }

    /**
     * True when the cause chain holds a deadlock (SQL state 40001, MySQL error 1213), a lock wait
     * timeout (MySQL error 1205) or a lock failure of the persistence layer.
     */
    static boolean isRetryable(Throwable t) {
        int depth = 0;
        while (t != null && depth++ < 30) {
            if (t instanceof java.sql.SQLException) {
                java.sql.SQLException se = (java.sql.SQLException) t;
                if ("40001".equals(se.getSQLState()) || se.getErrorCode() == 1213 || se.getErrorCode() == 1205
                        || t instanceof java.sql.SQLTransactionRollbackException) {
                    return true;
                }
            }
            if (t instanceof javax.persistence.PessimisticLockException
                    || t instanceof javax.persistence.LockTimeoutException) {
                return true;
            }
            t = t.getCause() == t ? null : t.getCause();
        }
        return false;
    }

    long earnAfterBillLock(Bill bill, Patient patient, WebUser creater,
            Department department, Institution institution) {
        if (patient.getPerson().getMembershipScheme() == null
                && mergeChain(patient.getId(), new ArrayList<>()).size() == 1) {
            // No scheme and not merged: nothing to earn, and no patient lock is needed.
            return 0L;
        }
        Patient target = resolveEarnTarget(patient);
        MembershipScheme scheme = schemeFor(patient, target);
        double rate = rateFor(scheme, bill.getBillTypeAtomic());
        long points = pointsEarned(bill.getNetTotal(), rate);
        if (points <= 0) {
            return 0L;
        }
        if (grossEarnedOfBill(bill) > 0) {
            return 0L;
        }
        writeRow(target, bill, null, LoyaltyEntryType.EARN, points, creater, department, institution, null);
        return points;
    }

    /**
     * Returns a message when taking back the points of a cancel or a return
     * would take the balance below zero; null when it is fine.
     *
     * @param fractionOfBill 1.0 for a cancellation; returned value divided by
     * the bill value for a return
     */
    public String takeBackRefusal(Bill original, double fractionOfBill) {
        if (!isEnabled() || original == null || original.getPatient() == null) {
            return null;
        }
        return refusalFor(original, takeBackPoints(original, fractionOfBill));
    }

    private String refusalFor(Bill original, long takeBack) {
        if (takeBack <= 0) {
            return null;
        }
        long balance = balanceOf(holderOf(rowOf(original, LoyaltyEntryType.EARN), original.getPatient()));
        if (balance < takeBack) {
            return "This bill earned loyalty points that the patient has already used. It needs "
                    + takeBack + " points to be taken back, and the balance is " + balance
                    + ". The patient must have enough points first.";
        }
        return null;
    }

    /**
     * Same as takeBackRefusal for several bills of one patient (a batch bill
     * cancel): the points of all bills must be covered together.
     */
    public String takeBackRefusalForBills(List<Bill> originals) {
        if (!isEnabled() || originals == null || originals.isEmpty()) {
            return null;
        }
        // Points are taken back from the patient that holds the earn row of each bill.
        Map<Long, Patient> owners = new java.util.LinkedHashMap<>();
        Map<Long, Long> neededByOwner = new HashMap<>();
        for (Bill b : originals) {
            if (b == null || b.getPatient() == null) {
                continue;
            }
            long points = takeBackPoints(b, 1.0);
            if (points <= 0) {
                continue;
            }
            Patient owner = holderOf(rowOf(b, LoyaltyEntryType.EARN), b.getPatient());
            owners.put(owner.getId(), owner);
            neededByOwner.merge(owner.getId(), points, Long::sum);
        }
        for (Map.Entry<Long, Patient> e : owners.entrySet()) {
            long needed = neededByOwner.get(e.getKey());
            long balance = balanceOf(e.getValue());
            if (balance < needed) {
                return "These bills earned loyalty points that the patient has already used. It needs "
                        + needed + " points to be taken back, and the balance is " + balance
                        + ". The patient must have enough points first.";
            }
        }
        return null;
    }

    /**
     * Loyalty step of a bill cancellation, after the bill is cancelled: takes
     * back the points the bill earned and, when the refund is paid in points,
     * gives back the points the bill spent. Never throws; returns a message for
     * the cashier when a step failed, else null.
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public String reverseOnCancel(Bill original, Bill cancellationBill, WebUser creater,
            Department department, Institution institution) {
        String earnMessage = reverseEarnedOnCancel(original, cancellationBill, creater, department, institution);
        String redeemMessage = reverseRedeemedOnCancel(original, cancellationBill, creater, department, institution);
        return earnMessage != null ? earnMessage : redeemMessage;
    }

    /** Takes back the points the cancelled bill earned. Never throws. */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public String reverseEarnedOnCancel(Bill original, Bill cancellationBill, WebUser creater,
            Department department, Institution institution) {
        if (!isEnabled() || original == null || cancellationBill == null) {
            return null;
        }
        try {
            withRetry(() -> self().takeBackOnCancel(original, cancellationBill, creater, department, institution));
            return null;
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Loyalty points step failed on cancel. Bill " + original.getId(), e);
            return "The bill is cancelled, but the loyalty points need a check: " + e.getMessage()
                    + " Please inform the administrator.";
        }
    }

    /**
     * Gives back the points the cancelled bill spent, when the refund is paid
     * in points. Pay by another method gives no points back. Never throws.
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public String reverseRedeemedOnCancel(Bill original, Bill cancellationBill, WebUser creater,
            Department department, Institution institution) {
        if (!isEnabled() || original == null || cancellationBill == null
                || cancellationBill.getPaymentMethod() != PaymentMethod.PatientPoints) {
            return null;
        }
        try {
            withRetry(() -> self().returnRedeemed(original, cancellationBill, cancellationBill.getNetTotal(), true,
                    creater, department, institution));
            return null;
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Loyalty points step failed on cancel. Bill " + original.getId(), e);
            return "The bill is cancelled, but the loyalty points need a check: " + e.getMessage()
                    + " Please inform the administrator.";
        }
    }

    /** Refusal message for a return of part of a bill; null when it is fine. */
    public String takeBackRefusalForReturn(Bill original, double returnedValue) {
        if (original == null) {
            return null;
        }
        if (!isEnabled() || original == null || original.getPatient() == null) {
            return null;
        }
        long takeBack = takeBackPoints(original, Math.abs(original.getNetTotal()), Math.abs(returnedValue));
        return refusalFor(original, takeBack);
    }

    /**
     * Loyalty step of a return or refund, after the refund bill is saved: takes
     * back earned points in proportion and, when the refund is paid in points,
     * gives back the points. A refund paid by another method gives no points
     * back. Never throws; returns a message when a step failed, else null.
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public String reverseOnReturn(Bill original, Bill refundBill, double returnedValue, WebUser creater,
            Department department, Institution institution) {
        if (!isEnabled() || original == null || refundBill == null) {
            return null;
        }
        String message = null;
        try {
            withRetry(() -> self().takeBackOnReturn(original, refundBill, returnedValue, creater, department, institution));
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Loyalty take-back failed on return. Bill " + original.getId(), e);
            message = "The refund is saved, but the loyalty points need a check: " + e.getMessage()
                    + " Please inform the administrator.";
        }
        if (refundBill.getPaymentMethod() == PaymentMethod.PatientPoints) {
            try {
                withRetry(() -> self().returnRedeemed(original, refundBill, returnedValue, false, creater, department, institution));
            } catch (RuntimeException e) {
                LOGGER.log(Level.SEVERE, "Loyalty give-back failed on return. Bill " + original.getId(), e);
                String second = "The refund is saved, but the loyalty points need a check: " + e.getMessage()
                        + " Please inform the administrator.";
                message = message == null ? second : message + " " + second;
            }
        }
        return message;
    }

    private long takeBackPoints(Bill original, double fractionOfBill) {
        return takeBackPoints(original, 1.0, Math.max(0.0, fractionOfBill));
    }

    /**
     * Points to take back for a return of returnedValue from a bill of
     * billValue: all the remaining points when the whole bill is returned,
     * else the proportional share of the gross earned, rounded down.
     */
    private long takeBackPoints(Bill original, double billValue, double returnedValue) {
        if (original.getId() == null) {
            return 0L;
        }
        long remaining = earnedNetOfBill(original);
        if (remaining <= 0) {
            return 0L;
        }
        if (!(billValue > 0)) {
            return 0L;
        }
        if (returnedValue >= billValue) {
            return remaining;
        }
        long gross = grossEarnedOfBill(original);
        return Math.min(pointsTakenBackForReturn(gross, billValue, returnedValue), remaining);
    }

    /**
     * floor(gross x returnedValue / billValue), computed exactly: multiply
     * first, divide last. Returns 0 for a bill value or returned value of zero
     * or less, and gross when returnedValue is at least billValue.
     */
    public static long pointsTakenBackForReturn(long gross, double billValue, double returnedValue) {
        if (gross <= 0 || !(billValue > 0) || !(returnedValue > 0)) {
            return 0L;
        }
        if (returnedValue >= billValue) {
            return gross;
        }
        BigDecimal bill = new BigDecimal(Double.toString(billValue));
        BigDecimal returned = new BigDecimal(Double.toString(returnedValue));
        return BigDecimal.valueOf(gross).multiply(returned)
                .divide(bill, 0, RoundingMode.FLOOR).longValue();
    }

    /**
     * Takes back the points that the cancelled bill earned.
     *
     * @throws LoyaltyPointException when the balance is too low
     */
    public long takeBackOnCancel(Bill original, Bill cancellationBill, WebUser creater,
            Department department, Institution institution) {
        return takeBack(original, cancellationBill, 1.0, 1.0, LoyaltyEntryType.EARN_CANCEL, creater, department, institution);
    }

    /**
     * Takes back points in proportion to a return or refund of part of a bill.
     *
     * @throws LoyaltyPointException when the balance is too low
     */
    public long takeBackOnReturn(Bill original, Bill refundBill, double returnedValue, WebUser creater,
            Department department, Institution institution) {
        return takeBack(original, refundBill, Math.abs(original.getNetTotal()), Math.abs(returnedValue),
                LoyaltyEntryType.EARN_RETURN, creater, department, institution);
    }

    private long takeBack(Bill original, Bill referenceBill, double billValue, double returnedValue, LoyaltyEntryType type,
            WebUser creater, Department department, Institution institution) {
        if (!isEnabled() || original == null || original.getPatient() == null) {
            return 0L;
        }
        // The bill patient lock comes first, so the reads after it see committed rows, and all
        // take-backs of one bill lock the bill patient first, so they run one after the other.
        lockPatient(original.getPatient());
        LoyaltyPointEntry earnRow = rowOf(original, LoyaltyEntryType.EARN);
        Patient owner = lockHolderOfRow(original.getPatient(), earnRow);
        boolean moved = owner != original.getPatient();
        long takeBack = takeBackPoints(original, billValue, returnedValue);
        if (takeBack <= 0) {
            return 0L;
        }
        long balance = moved ? lockedBalanceOf(owner) : balanceOf(owner);
        if (balance < takeBack) {
            throw new LoyaltyPointException("The patient has not enough loyalty points to take back. Needed "
                    + takeBack + ", balance " + balance + ".");
        }
        writeRow(owner, original, referenceBill, type, 0 - takeBack, creater, department, institution, null, earnRow);
        return takeBack;
    }

    /**
     * Spends points as payment. Writes the row before the bill is saved; link
     * the row to the bill after the save, or call undoRedeem when the save
     * fails.
     *
     * @throws LoyaltyPointException when the balance is too low
     */
    public LoyaltyPointEntry redeem(Patient patient, double amount, WebUser creater,
            Department department, Institution institution) {
        if (patient == null || patient.getId() == null) {
            throw new LoyaltyPointException("Select a saved patient to pay with Patient Points.");
        }
        long points = pointsForAmount(amount);
        if (points <= 0) {
            throw new LoyaltyPointException("Nothing to pay with Patient Points.");
        }
        lockPatient(patient);
        long balance = balanceOf(patient);
        if (balance < points) {
            throw new LoyaltyPointException("Not enough Patient Points. Needed " + points + ", balance " + balance + ".");
        }
        return writeRow(patient, null, null, LoyaltyEntryType.REDEEM, 0 - points, creater, department, institution, null);
    }

    public void linkRedeemToBill(LoyaltyPointEntry entry, Bill bill) {
        if (entry == null || bill == null || bill.getId() == null) {
            return;
        }
        entry.setBill(bill);
        entryFacade.edit(entry);
    }

    /**
     * undoRedeem with one retry after a deadlock or lock wait, each try in a new transaction.
     * Call it after the failed bill save returned, with no caller transaction.
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void undoRedeemWithRetry(LoyaltyPointEntry entry) {
        withRetry(() -> {
            self().undoRedeem(entry);
            return 0L;
        });
    }

    /** Gives back points that were taken for a bill that was not saved. */
    public void undoRedeem(LoyaltyPointEntry entry) {
        if (entry == null || entry.getId() == null) {
            return;
        }
        // A merge can move the debit row to another patient. Read the holder without a
        // lock, lock both patients (lower id first, as a merge does), then read again.
        Long heldId = entry.getPatient() == null ? null : entry.getPatient().getId();
        Long holderId = holderOf(entry.getId());
        lockInIdOrder(heldId, holderId);
        // Locking read of the row: it sees the latest committed holder, not an older snapshot.
        LoyaltyPointEntry current = entryFacade.findWithLock(entry.getId());
        if (current == null) {
            current = entry;
        }
        Long nowId = current.getPatient() == null ? null : current.getPatient().getId();
        if (nowId != null && !nowId.equals(heldId) && !nowId.equals(holderId)) {
            throw new LoyaltyPointException("The patient of the points changed while the bill was saved."
                    + " Check the points of the patient and inform the administrator.");
        }
        if (current.getPoints() >= 0) {
            return;
        }
        writeRow(current.getPatient(), current.getBill(), null, LoyaltyEntryType.REDEEM_CANCEL, 0 - current.getPoints(),
                current.getCreater(), current.getDepartment(), current.getInstitution(), "Bill was not saved", current);
    }

    /**
     * Gives points back for a cancelled bill, or a bill refunded in points. The
     * points never exceed what is still spent on the bill.
     *
     * @param original the bill that was paid (an individual bill of a batch is
     * mapped to its batch bill, which holds the redeem row)
     * @return points returned
     */
    public long returnRedeemed(Bill original, Bill referenceBill, double amount, boolean onCancel,
            WebUser creater, Department department, Institution institution) {
        if (!isEnabled() || original == null || original.getPatient() == null) {
            return 0L;
        }
        Bill paidBill = original.getBackwardReferenceBill() != null ? original.getBackwardReferenceBill() : original;
        lockPatient(original.getPatient());
        LoyaltyPointEntry redeemRow = rowOf(paidBill, LoyaltyEntryType.REDEEM);
        Patient holder = lockHolderOfRow(original.getPatient(), redeemRow);
        long stillSpent = redeemedNetOfBill(paidBill);
        long points = 0L;
        if (stillSpent > 0) {
            double billValue = Math.abs(paidBill.getNetTotal());
            points = Math.min(pointsGivenBackForReturn(grossRedeemedOfBill(paidBill), billValue, Math.abs(amount)),
                    stillSpent);
        }
        if (points <= 0) {
            return 0L;
        }
        writeRow(holder, paidBill, referenceBill,
                onCancel ? LoyaltyEntryType.REDEEM_CANCEL : LoyaltyEntryType.REDEEM_RETURN,
                points, creater, department, institution, null, redeemRow);
        return points;
    }

    /**
     * ceil(gross x amount / billValue), computed exactly: the points given back
     * in proportion to the paid bill, so the VAT part of the points comes back
     * too. Returns gross when amount is at least billValue, and 0 for a bill
     * value or amount of zero or less. Rounds in the patient's favour.
     */
    public static long pointsGivenBackForReturn(long gross, double billValue, double amount) {
        if (gross <= 0 || !(billValue > 0) || !(amount > 0)) {
            return 0L;
        }
        if (amount >= billValue) {
            return gross;
        }
        BigDecimal bill = new BigDecimal(Double.toString(billValue));
        BigDecimal part = new BigDecimal(Double.toString(amount));
        return BigDecimal.valueOf(gross).multiply(part)
                .divide(bill, 0, RoundingMode.CEILING).longValue();
    }

    /**
     * Rule for a manual correction. Returns a message when the correction is
     * refused; null when it is fine. The reason is required, the points must
     * not be zero, and a removal must not take the balance below zero. There is
     * no upper limit.
     */
    public static String correctionRefusal(long points, String reason, long balance) {
        if (reason == null || reason.trim().isEmpty()) {
            return "Enter the reason for the correction.";
        }
        if (points == 0) {
            return "Enter the points to add or remove.";
        }
        if (points < 0 && balance + points < 0) {
            return "The patient has " + balance + " points. You cannot remove " + (0 - points)
                    + " points. The balance cannot go below zero.";
        }
        return null;
    }

    /**
     * Manual correction of the points of a patient: one new ADJUSTMENT row with
     * the reason as comment. Existing rows never change. The patient row is
     * locked first, so two corrections cannot take the balance below zero.
     * The caller must check the privilege LoyaltyPointsCorrect.
     *
     * @param points signed whole points: positive adds, negative removes
     * @throws LoyaltyPointException when the correction is refused
     */
    public LoyaltyPointEntry correct(Patient patient, long points, String reason, WebUser creater,
            Department department, Institution institution) {
        if (patient == null || patient.getId() == null) {
            throw new LoyaltyPointException("Select a saved patient.");
        }
        Patient locked = lockAndRefresh(patient.getId());
        if (locked == null || locked.isRetired()) {
            throw new LoyaltyPointException("This patient was merged into another patient or is retired. Select the patient again.");
        }
        patient = locked;
        String refusal = correctionRefusal(points, reason, balanceOf(patient));
        if (refusal != null) {
            throw new LoyaltyPointException(refusal);
        }
        return writeRow(patient, null, null, LoyaltyEntryType.ADJUSTMENT, points, creater, department,
                institution, reason.trim());
    }

    /** Most rows the ledger report returns. */
    public static final int LEDGER_MAX_ROWS = 5000;

    /** Sum of the points of the rows shown in the ledger report. */
    public static long sumPoints(List<LoyaltyLedgerRowDTO> rows) {
        long total = 0L;
        if (rows != null) {
            for (LoyaltyLedgerRowDTO r : rows) {
                if (r != null && r.getPoints() != null) {
                    total += r.getPoints();
                }
            }
        }
        return total;
    }

    /**
     * JPQL of the ledger report. The date-time range is always applied; the
     * patient and entry type filters only when set.
     */
    public static String ledgerJpql(boolean withPatient, boolean withType) {
        StringBuilder j = new StringBuilder("select new com.divudi.core.data.dto.LoyaltyLedgerRowDTO("
                + "e.id, e.createdAt, p.id, p.code, pp.name, e.entryType, e.points, b.deptId, e.comments, cp.name)"
                + " from LoyaltyPointEntry e"
                + " left join e.patient p left join p.person pp left join e.bill b"
                + " left join e.creater cu left join cu.webUserPerson cp"
                + " where e.createdAt between :fd and :td");
        if (withPatient) {
            j.append(" and p.id=:pid");
        }
        if (withType) {
            j.append(" and e.entryType=:et");
        }
        j.append(" order by e.createdAt desc, e.id desc");
        return j.toString();
    }

    /**
     * Ledger rows for a date-time range, newest first. At most
     * LEDGER_MAX_ROWS + 1 rows are returned so the caller can tell that the
     * range holds more rows than the limit.
     */
    @SuppressWarnings("unchecked")
    public List<LoyaltyLedgerRowDTO> ledgerRows(Date from, Date to, Patient patient, LoyaltyEntryType type) {
        Map<String, Object> m = new HashMap<>();
        m.put("fd", from);
        m.put("td", to);
        boolean withPatient = patient != null && patient.getId() != null;
        if (withPatient) {
            m.put("pid", patient.getId());
        }
        if (type != null) {
            m.put("et", type);
        }
        return (List<LoyaltyLedgerRowDTO>) entryFacade.findLightsByJpqlStrict(
                ledgerJpql(withPatient, type != null), m, TemporalType.TIMESTAMP, LEDGER_MAX_ROWS + 1);
    }

    private static final int MAX_MERGE_HOPS = 50;

    /**
     * Scheme that sets the earn rate: the scheme of the patient that receives
     * the points; the scheme of the original patient when the target has none.
     */
    static MembershipScheme schemeFor(Patient original, Patient target) {
        if (target != null && !Objects.equals(target.getId(), original.getId()) && target.getPerson() != null
                && target.getPerson().getMembershipScheme() != null) {
            return target.getPerson().getMembershipScheme();
        }
        return original.getPerson() == null ? null : original.getPerson().getMembershipScheme();
    }

    /**
     * Patient ids of the merge chain, starting with startId (plain read). The
     * ids of the merge records that were followed are added to recordIds.
     */
    private List<Long> mergeChain(Long startId, List<Long> recordIds) {
        List<Long> chain = new ArrayList<>();
        chain.add(startId);
        for (int hop = 0; hop < MAX_MERGE_HOPS; hop++) {
            Map<String, Object> m = new HashMap<>();
            m.put("sid", chain.get(chain.size() - 1));
            m.put("st", PatientMergeStatus.ACTIVE);
            List<PatientMergeRecord> records = patientMergeRecordFacade.findByJpql(
                    "select r from PatientMergeRecord r"
                    + " where r.secondaryPatient.id=:sid and r.status=:st order by r.id desc", m);
            if (records == null || records.isEmpty() || records.get(0).getPrimaryPatient() == null
                    || chain.contains(records.get(0).getPrimaryPatient().getId())) {
                return chain;
            }
            chain.add(records.get(0).getPrimaryPatient().getId());
            recordIds.add(records.get(0).getId());
        }
        return chain;
    }

    /**
     * Locks the patient and returns the patient that must receive an earn row.
     * When the patient was merged away, the row goes to the kept patient of the
     * active merge (a chain of merges is followed for a few hops). The chain is
     * read first, every patient of it is locked in ascending id order (the
     * order a merge and an unmerge use), and the chain is then checked with the
     * patient rows read under the locks: every patient except the last must be
     * retired, and the last must not be. Then each merge record of the chain
     * is locked by id (it exists, so there is no gap lock) and must still be
     * ACTIVE: patients first, then records, the order an unmerge uses. When a
     * check fails (a merge or unmerge committed in between), the original
     * patient is returned and a warning is logged. The earn is never refused.
     */
    Patient resolveEarnTarget(Patient original) {
        List<Long> recordIds = new ArrayList<>();
        List<Long> chain = mergeChain(original.getId(), recordIds);
        List<Long> sorted = new ArrayList<>(chain);
        Collections.sort(sorted);
        Map<Long, Patient> locked = new HashMap<>();
        for (Long id : sorted) {
            locked.put(id, lockAndRefresh(id));
        }
        for (int i = 0; i < chain.size(); i++) {
            Patient p = locked.get(chain.get(i));
            boolean isLast = i == chain.size() - 1;
            if (p == null || p.isRetired() == isLast) {
                LOGGER.log(Level.WARNING, "Loyalty earn: a merge or unmerge committed after the chain was read"
                        + " (or a patient is missing). The points go to the original patient {0}."
                        + " They stay on that patient if it is merged away.", original.getId());
                return original;
            }
        }
        // Patients are locked first, then the merge records (the order an unmerge uses).
        for (Long recordId : recordIds) {
            PatientMergeRecord r = patientMergeRecordFacade.findWithLock(recordId);
            if (r != null) {
                // The copy may be managed already (loaded by the chain read): read the status again.
                patientMergeRecordFacade.refresh(r);
            }
            if (r == null || r.getStatus() != PatientMergeStatus.ACTIVE) {
                LOGGER.log(Level.WARNING, "Loyalty earn: a merge of the chain was reversed after the chain was read."
                        + " The points go to the original patient {0}.", original.getId());
                return original;
            }
        }
        if (chain.size() == 1) {
            return original;
        }
        return locked.get(chain.get(chain.size() - 1));
    }

    /** First points row of the bill with the type (plain read); null when none. */
    private LoyaltyPointEntry rowOf(Bill bill, LoyaltyEntryType type) {
        if (bill == null || bill.getId() == null) {
            return null;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("bid", bill.getId());
        m.put("type", type);
        return entryFacade.findFirstByJpql(
                "select e from LoyaltyPointEntry e where e.bill.id=:bid and e.entryType=:type order by e.id", m);
    }

    /** Patient that holds the row; the fallback when there is no row. */
    private static Patient holderOf(LoyaltyPointEntry row, Patient fallback) {
        return row != null && row.getPatient() != null ? row.getPatient() : fallback;
    }

    /**
     * Returns the patient that holds the row. The caller has locked the bill
     * patient already. When the holder is another patient (after an unmerge),
     * this locks the holder too and reads the row again with a lock. The holder
     * lock comes after the bill patient lock, not in id order, only in this rare
     * case. A deadlock there is not a LoyaltyPointException: it surfaces as a
     * PersistenceException or an EJB exception from the lock call. The reverse step
     * (reverseEarnedOnCancel, reverseOnReturn) catches it, runs the take-back once more in
     * a new transaction, and shows "... the loyalty points need a check ..." when the
     * second try fails too.
     *
     * @return the bill patient itself when it holds the row or there is no row
     * @throws LoyaltyPointException when the holder changed
     */
    private Patient lockHolderOfRow(Patient billPatient, LoyaltyPointEntry row) {
        Patient holder = holderOf(row, billPatient);
        if (holder == null || billPatient == null || Objects.equals(holder.getId(), billPatient.getId())) {
            return billPatient;
        }
        lockPatient(holder);
        if (row.getId() != null) {
            LoyaltyPointEntry now = entryFacade.findWithLock(row.getId());
            if (now != null) {
                // rowOf loaded the row into the persistence context, so the locked find can
                // return the managed copy: read the holder from the database.
                entryFacade.refresh(now);
            }
            if (now != null && now.getPatient() != null
                    && !Objects.equals(now.getPatient().getId(), holder.getId())) {
                throw new LoyaltyPointException("The patient of the points changed while the bill was changed."
                        + " Check the points of the patient and inform the administrator.");
            }
        }
        return holder;
    }

    /** Balance read with a lock on the rows, as an unmerge does. */
    private long lockedBalanceOf(Patient patient) {
        if (patient == null || patient.getId() == null) {
            return 0L;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("pid", patient.getId());
        long sum = 0L;
        List<LoyaltyPointEntry> rows = entryFacade.findByJpqlWithLock(
                "select e from LoyaltyPointEntry e where e.patient.id=:pid", m,
                javax.persistence.LockModeType.PESSIMISTIC_READ);
        if (rows != null) {
            for (LoyaltyPointEntry e : rows) {
                sum += e.getPoints();
            }
        }
        return sum;
    }

    private Long holderOf(Long entryId) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", entryId);
        long id = entryFacade.findLongByJpqlStrict(
                "select e.patient.id from LoyaltyPointEntry e where e.id=:id", m);
        return id == 0L ? null : id;
    }

    /**
     * Locks the patient row and refreshes the managed copy, so the state read
     * afterwards (retired flag and so on) comes from the database.
     */
    private Patient lockAndRefresh(Long id) {
        Patient p = patientFacade.findWithLock(id);
        if (p != null) {
            patientFacade.refresh(p);
        }
        return p;
    }

    private void lockInIdOrder(Long a, Long b) {
        if (a != null && b != null) {
            lockAndRefresh(Math.min(a, b));
            if (!a.equals(b)) {
                lockAndRefresh(Math.max(a, b));
            }
        } else if (a != null) {
            lockAndRefresh(a);
        } else if (b != null) {
            lockAndRefresh(b);
        }
    }

    private void lockPatient(Patient patient) {
        if (patient != null && patient.getId() != null) {
            lockAndRefresh(patient.getId());
        }
    }

    private LoyaltyPointEntry writeRow(Patient patient, Bill bill, Bill referenceBill, LoyaltyEntryType type,
            long points, WebUser creater, Department department, Institution institution, String comments) {
        return writeRow(patient, bill, referenceBill, type, points, creater, department, institution, comments, null);
    }

    /** reversedEntry: the row this row reverses (set on cancel, return and give-back rows). */
    private LoyaltyPointEntry writeRow(Patient patient, Bill bill, Bill referenceBill, LoyaltyEntryType type,
            long points, WebUser creater, Department department, Institution institution, String comments,
            LoyaltyPointEntry reversedEntry) {
        LoyaltyPointEntry e = new LoyaltyPointEntry();
        e.setPatient(patient);
        e.setBill(bill);
        e.setReferenceBill(referenceBill);
        e.setEntryType(type);
        e.setPoints(points);
        e.setCreatedAt(new Date());
        e.setCreater(creater);
        e.setDepartment(department);
        e.setInstitution(institution);
        e.setComments(comments);
        e.setReversedEntry(reversedEntry);
        entryFacade.create(e);
        return e;
    }
}
