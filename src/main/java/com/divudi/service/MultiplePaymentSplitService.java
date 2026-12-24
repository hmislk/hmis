package com.divudi.service;

import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.PaymentType;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Payment;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PaymentFacade;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.persistence.TemporalType;

/**
 * Splits the value of bills paid by Multiple Payment Methods by the Payment
 * rows of their batch bill (#26211).
 *
 * An OPD bill paid by Multiple Payment Methods has
 * Bill.paymentMethod = MultiplePaymentMethods. The individual bill has no
 * Payment rows. The Payment rows (for example Cash and Card) are on the batch
 * bill. The individual bill points to the batch bill with
 * backwardReferenceBill. An individual cancellation bill points to the
 * cancellation batch bill with forwardReferenceBill.
 *
 * Each Payment row gets a share of the batch: paidValue divided by the sum of
 * the paid values of all its rows. A bill takes its value times that share.
 * All individual bills of one batch use the same shares. The sign of the bill
 * value is kept, so cancellation and refund bills come out negative.
 *
 * Credit is never part of Multiple Payment Methods (policy), so this service
 * does not handle credit.
 */
@Stateless
public class MultiplePaymentSplitService {

    @EJB
    private BillFacade billFacade;
    @EJB
    private PaymentFacade paymentFacade;

    /**
     * One bill to split: its value and the ids of the two possible batch bills.
     */
    public static class BillValue {

        private final Long billId;
        private final double value;
        private final Long backwardBatchId;
        private final Long forwardBatchId;

        public BillValue(Long billId, double value, Long backwardBatchId, Long forwardBatchId) {
            this.billId = billId;
            this.value = value;
            this.backwardBatchId = backwardBatchId;
            this.forwardBatchId = forwardBatchId;
        }

        public Long getBillId() {
            return billId;
        }

        public double getValue() {
            return value;
        }

        public Long getBackwardBatchId() {
            return backwardBatchId;
        }

        public Long getForwardBatchId() {
            return forwardBatchId;
        }
    }

    /**
     * Splits one value by the paid amounts of the payment methods. The parts
     * add up to the value. Returns an empty map when there is nothing paid.
     *
     * Example: value 1000, paid Cash 400 and Card 600 gives Cash 400, Card 600.
     */
    public static Map<PaymentMethod, Double> splitValue(double value, Map<PaymentMethod, Double> paidByMethod) {
        Map<PaymentMethod, Double> result = new EnumMap<>(PaymentMethod.class);
        if (paidByMethod == null || paidByMethod.isEmpty()) {
            return result;
        }
        double paidTotal = 0;
        for (Double d : paidByMethod.values()) {
            if (d != null) {
                paidTotal += d;
            }
        }
        if (paidTotal == 0) {
            return result;
        }
        for (Map.Entry<PaymentMethod, Double> e : paidByMethod.entrySet()) {
            if (e.getKey() == null || e.getValue() == null) {
                continue;
            }
            result.put(e.getKey(), value * (e.getValue() / paidTotal));
        }
        return result;
    }

    /**
     * Splits each bill by its own Payment rows when it has them (the
     * cancellation of one bill has them), else by the payments of its batch
     * bill. A negative bill (cancellation or refund) looks at its forward
     * batch first, then at its backward batch. Other bills look at the
     * backward batch first. A bill with no payments anywhere is left out of
     * the result.
     *
     * @param bills the bills to split
     * @param paymentsByBatchId paid amounts by payment method, by batch bill id
     * @return for each bill id, the part of its value by payment method
     */
    public static Map<Long, Map<PaymentMethod, Double>> splitBills(Collection<BillValue> bills,
            Map<Long, Map<PaymentMethod, Double>> paymentsByBatchId) {
        Map<Long, Map<PaymentMethod, Double>> result = new HashMap<>();
        if (bills == null || paymentsByBatchId == null) {
            return result;
        }
        for (BillValue b : bills) {
            // A cancellation of one bill has its own Payment rows (one for each original method).
            Map<PaymentMethod, Double> paid = b.getBillId() == null ? null : paymentsByBatchId.get(b.getBillId());
            Long first = b.getValue() < 0 ? b.getForwardBatchId() : b.getBackwardBatchId();
            Long second = b.getValue() < 0 ? b.getBackwardBatchId() : b.getForwardBatchId();
            if (paid == null || paid.isEmpty()) {
                paid = first == null ? null : paymentsByBatchId.get(first);
            }
            if (paid == null || paid.isEmpty()) {
                paid = second == null ? null : paymentsByBatchId.get(second);
            }
            Map<PaymentMethod, Double> parts = splitValue(b.getValue(), paid);
            if (!parts.isEmpty()) {
                result.put(b.getBillId(), parts);
            }
        }
        return result;
    }

    /**
     * Adds the split values of all bills into one total for each payment
     * method.
     */
    public static Map<PaymentMethod, Double> totalByMethod(Map<Long, Map<PaymentMethod, Double>> splitBills) {
        Map<PaymentMethod, Double> totals = new EnumMap<>(PaymentMethod.class);
        if (splitBills == null) {
            return totals;
        }
        for (Map<PaymentMethod, Double> parts : splitBills.values()) {
            for (Map.Entry<PaymentMethod, Double> e : parts.entrySet()) {
                totals.merge(e.getKey(), e.getValue(), Double::sum);
            }
        }
        return totals;
    }

    /**
     * Amounts to refund for one bill of a batch, one for each original payment
     * row. Each row gets the bill value times its share of the batch payments.
     * Whole cents are shared by the largest remainder (a tie goes to the later
     * row), so no amount is negative and the amounts add up to the bill value.
     *
     * Example: value 1750, rows Cash 700 and Card 1050 give 700 and 1050. If
     * the batch has two bills, each bill gets its own part of every row.
     *
     * @param billValue the value to refund, as a positive number
     * @param paidValues the paid value of each original payment row
     * @return one amount for each row, in the same order, as positive numbers
     */
    public static List<Double> amountsByShare(double billValue, List<Double> paidValues) {
        List<Double> amounts = new ArrayList<>();
        if (paidValues == null || paidValues.isEmpty()) {
            return amounts;
        }
        int n = paidValues.size();
        long[] weights = new long[n];
        long weightTotal = 0;
        for (int i = 0; i < n; i++) {
            Double d = paidValues.get(i);
            weights[i] = d == null ? 0 : Math.round(Math.abs(d) * 100.0);
            weightTotal += weights[i];
        }
        long targetCents = Math.round(Math.abs(billValue) * 100.0);
        long[] cents = new long[n];
        long[] remainders = new long[n];
        long used = 0;
        if (weightTotal > 0) {
            for (int i = 0; i < n; i++) {
                java.math.BigInteger[] qr = java.math.BigInteger.valueOf(targetCents).multiply(java.math.BigInteger.valueOf(weights[i]))
                        .divideAndRemainder(java.math.BigInteger.valueOf(weightTotal));
                cents[i] = qr[0].longValue();
                remainders[i] = qr[1].longValue();
                used += cents[i];
            }
        }
        long left = targetCents - used;
        if (weightTotal == 0) {
            cents[n - 1] = left;
        } else {
            while (left > 0) {
                int best = -1;
                for (int i = 0; i < n; i++) {
                    if (best < 0 || remainders[i] >= remainders[best]) {
                        best = i;
                    }
                }
                cents[best]++;
                remainders[best] = -1;
                left--;
            }
        }
        for (int i = 0; i < n; i++) {
            amounts.add(cents[i] / 100.0);
        }
        return amounts;
    }

    /**
     * The largest accepted difference between the refund lines and the refund
     * amount. Same as the Multiple Payment Methods check in PaymentService.
     */
    public static final double REFUND_TOLERANCE = 1.00;

    /**
     * A drawer balance in whole cents, keeping its sign (a drawer can go
     * negative). A null balance counts as zero.
     */
    public static long drawerCents(Double drawerValue) {
        return drawerValue == null ? 0 : Math.round(drawerValue * 100);
    }

    /**
     * True when the drawer balance covers the amount (absolute value, compared
     * in whole cents). A negative or null balance covers nothing above zero.
     */
    public static boolean drawerCovers(Double drawerValue, double amount) {
        return drawerCents(drawerValue) >= Math.round(Math.abs(amount) * 100);
    }

    /**
     * Checks the lines of a Multiple Payment Methods refund. The cashier may
     * change the default (the paid methods), but the lines must follow the
     * rules: no credit method, and the lines add up to the refund.
     *
     * @param components the refund lines, one per payment method
     * @param refundTotal the refund amount, as a positive number
     * @return an error message, or null when the lines are valid
     */
    public static String refundComponentsError(List<ComponentDetail> components, double refundTotal) {
        return refundComponentsError(components, refundTotal, null);
    }

    /**
     * As refundComponentsError, and every line method must also be in the
     * allowed list (when it is not null). Used by channelling, where only some
     * methods can be reversed (#26378).
     *
     * @param allowed the methods a line may use, or null for any non-credit method
     */
    public static String refundComponentsError(List<ComponentDetail> components, double refundTotal, Collection<PaymentMethod> allowed) {
        if (components == null || components.isEmpty()) {
            return "Add at least one payment method for the refund.";
        }
        double sum = 0;
        for (ComponentDetail cd : components) {
            PaymentMethod pm = cd.getPaymentMethod();
            if (pm == null) {
                return "Select a payment method for every refund line.";
            }
            if (pm == PaymentMethod.MultiplePaymentMethods || pm.getPaymentType() == PaymentType.CREDIT) {
                return "Credit payments are not allowed inside Multiple Payment Methods.";
            }
            if (allowed != null && !allowed.contains(pm)) {
                return "The payment method " + pm.getLabel() + " cannot be used for a refund line. Select another method.";
            }
            sum += Math.abs(lineAmount(cd));
        }
        if (Math.abs(toCents(Math.abs(refundTotal) - sum)) > REFUND_TOLERANCE) {
            return "The refund lines total " + String.format("%.2f", sum)
                    + ". They must equal the refund amount " + String.format("%.2f", Math.abs(refundTotal)) + ".";
        }
        return null;
    }

    /**
     * The parts of a Multiple Payment Methods payment never include a credit method
     * (Staff Credit, Credit) or another Multiple Payment Methods part.
     *
     * @return the error message, or null when every part has a non-credit method
     */
    public static String creditPartError(List<ComponentDetail> parts) {
        if (parts == null) {
            return null;
        }
        for (ComponentDetail cd : parts) {
            PaymentMethod pm = cd == null ? null : cd.getPaymentMethod();
            if (pm == null) {
                return "Select a payment method for every payment part.";
            }
            if (pm == PaymentMethod.MultiplePaymentMethods || pm.getPaymentType() == PaymentType.CREDIT) {
                return "Credit payments are not allowed inside Multiple Payment Methods.";
            }
        }
        return null;
    }

    /**
     * A Multiple Payment Methods payment needs at least one part. Without a part,
     * a booking with a net total of zero would pass the sum check and save with
     * no payment row.
     *
     * @return the error message, or null when there is at least one part
     */
    public static String noPartsError(List<ComponentDetail> parts) {
        if (parts == null || parts.isEmpty()) {
            return "Add at least one payment part.";
        }
        return null;
    }

    /** A split may differ from the booking net total by this amount. */
    public static final double SPLIT_TOLERANCE = 1.0;

    /**
     * Rounds a money value to cents (half up), keeping its sign. A difference
     * made by subtraction (1000.10 - 999.10) then compares as exactly 1.00.
     */
    static double toCents(double value) {
        return java.math.BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * Every part of a Multiple Payment Methods payment must pay more than zero.
     * A negative part (for example from autofill) must not hide behind the sum.
     *
     * @return the error message, or null when every part has an amount above zero
     */
    public static String partAmountError(List<ComponentDetail> parts) {
        if (parts == null) {
            return null;
        }
        for (ComponentDetail cd : parts) {
            if (toCents(lineAmount(cd)) <= 0) {
                return "Every payment part must have an amount above zero.";
            }
        }
        return null;
    }

    /**
     * Multiple Payment Methods needs a net total of at least 0.01, because the
     * split tolerance would accept a small part against a free booking.
     *
     * @param netTotal the net total the bill saves (after discount)
     * @return the error message, or null when the net total is at least 0.01
     */
    public static String netTooSmallError(double netTotal) {
        if (toCents(netTotal) < 0.01) {
            return "A booking with a net total below 0.01 cannot use Multiple Payment Methods. Use a single payment method.";
        }
        return null;
    }

    /**
     * True when the parts add up to the net total of the booking, within the tolerance.
     *
     * @param netTotal the net total the bill saves (after discount)
     * @param partsTotal the sum of the parts
     */
    public static boolean splitMatchesNet(double netTotal, double partsTotal) {
        return Math.abs(toCents(netTotal - partsTotal)) <= SPLIT_TOLERANCE;
    }

    /**
     * Copies the details of a Cheque or eWallet part to its payment: the bank
     * of a cheque, and the provider and reference number of an eWallet.
     * Other methods are not changed.
     */
    public static void copyPartDetails(Payment p, ComponentDetail cd) {
        if (p == null || cd == null || cd.getPaymentMethod() == null) {
            return;
        }
        PaymentMethodData d = cd.getPaymentMethodData();
        switch (cd.getPaymentMethod()) {
            case Cheque:
                p.setBank(d.getCheque().getInstitution());
                break;
            case ewallet:
                p.setBank(d.getEwallet().getInstitution());
                p.setReferenceNo(d.getEwallet().getReferenceNo());
                break;
            case Slip:
                p.setBank(d.getSlip().getInstitution());
                p.setRealizedAt(d.getSlip().getDate());
                p.setReferenceNo(d.getSlip().getReferenceNo());
                p.setComments(d.getSlip().getComment());
                break;
            default:
                break;
        }
    }

    /**
     * True for a booking made on credit: its own payment method is Staff Credit
     * or Credit, or it is an On Call booking nobody has paid yet. Such a booking
     * keeps the old cancel and refund methods and flow, because no code on the
     * paid path gives credit back (#26378). A booking is NOT credit flow when an
     * On Call booking was paid later (it has a paid bill).
     *
     * @param bookingMethod the payment method of the booking itself
     * @param hasPaidBill true when the booking has a paid bill
     */
    public static boolean isCreditFlowBooking(PaymentMethod bookingMethod, boolean hasPaidBill) {
        return isCreditFlowBooking(bookingMethod, hasPaidBill, null);
    }

    /**
     * As above, and a booking whose paid bill was settled by a method that is
     * not money in (Staff Credit, Credit, Staff Welfare, Patient Deposit) is
     * credit flow too, for example an On Call booking settled later with Staff
     * Credit. Paying out cash for it would be wrong.
     *
     * @param paidBillMethod the payment method of the paid bill, or null
     */
    public static boolean isCreditFlowBooking(PaymentMethod bookingMethod, boolean hasPaidBill, PaymentMethod paidBillMethod) {
        if (paidBillMethod == PaymentMethod.Staff || paidBillMethod == PaymentMethod.Credit
                || paidBillMethod == PaymentMethod.Staff_Welfare || paidBillMethod == PaymentMethod.PatientDeposit) {
            return true;
        }
        if (bookingMethod == null) {
            return false;
        }
        if (bookingMethod == PaymentMethod.Staff || bookingMethod == PaymentMethod.Credit) {
            return true;
        }
        return bookingMethod == PaymentMethod.OnCall && !hasPaidBill;
    }

    /**
     * The methods a cashier can pick for a PAID channelling cancel or refund:
     * the lines methods, Agent only when the booking itself is an Agent
     * booking, and Multiple Payment Methods. Staff Credit is never in it: no
     * code gives staff credit back on the paid path (#26378).
     *
     * @param lineMethods the non-credit methods the channel code can reverse
     * @param bookingMethod the payment method of the booking
     */
    public static List<PaymentMethod> channelPaidMethods(List<PaymentMethod> lineMethods, PaymentMethod bookingMethod) {
        List<PaymentMethod> list = new ArrayList<>(lineMethods);
        list.remove(PaymentMethod.Staff);
        if (bookingMethod == PaymentMethod.Agent && !list.contains(PaymentMethod.Agent)) {
            list.add(PaymentMethod.Agent);
        }
        if (!list.contains(PaymentMethod.MultiplePaymentMethods)) {
            list.add(PaymentMethod.MultiplePaymentMethods);
        }
        return list;
    }

    /**
     * The default refund or cancel method for the paid rows of a booking: the
     * method of the only row, Multiple Payment Methods for more than one row,
     * or null when there are no rows.
     */
    public static PaymentMethod defaultMethodOfPayments(List<Payment> paid) {
        if (paid == null || paid.isEmpty()) {
            return null;
        }
        if (paid.size() == 1) {
            return paid.get(0).getPaymentMethod();
        }
        return PaymentMethod.MultiplePaymentMethods;
    }

    /**
     * The default lines of a Multiple Payment Methods refund or cancel: one line
     * for each paid row, with the share of the paid value. Card, cheque and
     * other details are copied from the paid row.
     *
     * @param paid the paid rows of the booking
     * @param amount the refund amount, as a positive number
     * @param patient the patient, for a Patient Deposit line
     * @return one line for each paid row, in the same order
     */
    public static List<ComponentDetail> refundLinesFromPayments(List<Payment> paid, double amount, Patient patient) {
        return refundLinesFromPayments(paid, amount, patient, null);
    }

    /**
     * As refundLinesFromPayments. A paid row whose method is not in the allowed
     * list (when it is not null) is not copied: its line has no method and no
     * amount, so the cashier must choose a method, and the lines do not add up
     * until the cashier does.
     *
     * @param allowed the methods a line may use, or null for all methods
     */
    public static List<ComponentDetail> refundLinesFromPayments(List<Payment> paid, double amount, Patient patient, Collection<PaymentMethod> allowed) {
        List<ComponentDetail> lines = new ArrayList<>();
        if (paid == null || paid.isEmpty()) {
            return lines;
        }
        List<Double> paidValues = new ArrayList<>();
        for (Payment p : paid) {
            paidValues.add(p.getPaidValue());
        }
        List<Double> amounts = amountsByShare(Math.abs(amount), paidValues);
        for (int i = 0; i < paid.size(); i++) {
            Payment p = paid.get(i);
            double value = amounts.get(i);
            ComponentDetail cd = new ComponentDetail();
            if (allowed == null || allowed.contains(p.getPaymentMethod())) {
                cd.setPaymentMethod(p.getPaymentMethod());
            }
            if (cd.getPaymentMethod() != null) {
                PaymentMethodData d = cd.getPaymentMethodData();
                switch (cd.getPaymentMethod()) {
                    case Cash:
                        d.getCash().setTotalValue(value);
                        d.getCash().setComment(p.getComments());
                        break;
                    case Card:
                        d.getCreditCard().setInstitution(p.getBank());
                        d.getCreditCard().setNo(p.getCreditCardRefNo());
                        d.getCreditCard().setComment(p.getComments());
                        d.getCreditCard().setTotalValue(value);
                        break;
                    case Cheque:
                        d.getCheque().setInstitution(p.getBank());
                        d.getCheque().setDate(p.getChequeDate());
                        d.getCheque().setNo(p.getChequeRefNo());
                        d.getCheque().setComment(p.getComments());
                        d.getCheque().setTotalValue(value);
                        break;
                    case Slip:
                        d.getSlip().setInstitution(p.getBank());
                        d.getSlip().setDate(p.getPaymentDate() != null ? p.getPaymentDate() : p.getRealizedAt());
                        d.getSlip().setReferenceNo(p.getReferenceNo());
                        d.getSlip().setComment(p.getComments());
                        d.getSlip().setTotalValue(value);
                        break;
                    case ewallet:
                        d.getEwallet().setReferenceNo(p.getReferenceNo());
                        d.getEwallet().setNo(p.getReferenceNo());
                        d.getEwallet().setComment(p.getComments());
                        d.getEwallet().setTotalValue(value);
                        break;
                    case PatientDeposit:
                        d.getPatient_deposit().setPatient(patient);
                        d.getPatient_deposit().setComment(p.getComments());
                        d.getPatient_deposit().setTotalValue(value);
                        break;
                    case Staff_Welfare:
                        d.getStaffWelfare().setToStaff(p.getToStaff());
                        d.getStaffWelfare().setComment(p.getComments());
                        d.getStaffWelfare().setTotalValue(value);
                        break;
                    case OnlineSettlement:
                        d.getOnlineSettlement().setReferenceNo(p.getReferenceNo());
                        d.getOnlineSettlement().setComment(p.getComments());
                        d.getOnlineSettlement().setTotalValue(value);
                        break;
                    default:
                        break;
                }
            }
            lines.add(cd);
        }
        return lines;
    }

    /**
     * The amount of one refund line, read from the field of its payment method.
     * The sign is kept as entered.
     */
    public static double lineAmount(ComponentDetail cd) {
        if (cd == null || cd.getPaymentMethod() == null) {
            return 0;
        }
        PaymentMethodData d = cd.getPaymentMethodData();
        switch (cd.getPaymentMethod()) {
            case Cash:
                return d.getCash().getTotalValue();
            case Card:
                return d.getCreditCard().getTotalValue();
            case Cheque:
                return d.getCheque().getTotalValue();
            case Slip:
                return d.getSlip().getTotalValue();
            case ewallet:
                return d.getEwallet().getTotalValue();
            case PatientDeposit:
                return d.getPatient_deposit().getTotalValue();
            case Staff_Welfare:
                return d.getStaffWelfare().getTotalValue();
            case OnlineSettlement:
                return d.getOnlineSettlement().getTotalValue();
            default:
                return 0;
        }
    }

    /**
     * The total of the parts: the sum of lineAmount of each part, so a part
     * counts one amount: the amount of its own method, the same amount that is
     * saved as a payment.
     */
    public static double partsTotal(List<ComponentDetail> parts) {
        double total = 0;
        if (parts == null) {
            return total;
        }
        for (ComponentDetail cd : parts) {
            total += lineAmount(cd);
        }
        return total;
    }

    /**
     * The part of a bill that was paid by the given payment methods, as a
     * share from 0 to 1. Example: Cash 400 and Patient Deposit 600 with
     * included = Cash gives 0.4.
     */
    public static double includedShare(Map<PaymentMethod, Double> splitOfOne, Set<PaymentMethod> included) {
        double share = 0;
        if (splitOfOne == null || included == null) {
            return share;
        }
        for (Map.Entry<PaymentMethod, Double> e : splitOfOne.entrySet()) {
            if (included.contains(e.getKey())) {
                share += e.getValue();
            }
        }
        return share;
    }

    /**
     * Adds up value times share for every bill that has a share.
     */
    public static double scaledSum(Map<Long, Double> valueByBillId, Map<Long, Double> shareByBillId) {
        double total = 0;
        if (valueByBillId == null || shareByBillId == null) {
            return total;
        }
        for (Map.Entry<Long, Double> e : valueByBillId.entrySet()) {
            Double share = shareByBillId.get(e.getKey());
            if (share != null && e.getValue() != null) {
                total += e.getValue() * share;
            }
        }
        return total;
    }

    /**
     * Net total of the non-retired bills of one bill type that were paid by
     * Multiple Payment Methods, split by the payment method of their payment
     * rows. Includes cancellation and refund bills as negative values.
     *
     * @param billType the bill type of the individual bills, for example OpdBill
     * @param fromDate start of the date-time range
     * @param toDate end of the date-time range
     * @param institution the institution of the bills
     * @return net total for each payment method, empty when there are none
     */
    public Map<PaymentMethod, Double> fetchNetTotalByPaymentMethod(BillType billType, Date fromDate, Date toDate, Institution institution) {
        List<Object[]> rows = fetchMultiplePaymentBillRows(billType, fromDate, toDate, institution);
        return totalByMethod(splitBills(toBillValues(rows, false), fetchPaidForBatchesOf(rows)));
    }

    /**
     * Share paid by the included payment methods, for each Multiple Payment
     * Methods bill of one bill type in a date-time range. Bills with no share
     * (nothing paid by an included method, or no payments found) are not in
     * the result.
     *
     * @param billType the bill type of the individual bills, for example OpdBill
     * @param fromDate start of the date-time range
     * @param toDate end of the date-time range
     * @param institution the institution of the bills
     * @param included the payment methods the report counts
     * @return share from 0 to 1 by bill id
     */
    public Map<Long, Double> fetchIncludedShares(BillType billType, Date fromDate, Date toDate, Institution institution, Set<PaymentMethod> included) {
        return sharesOf(fetchMultiplePaymentBillRows(billType, fromDate, toDate, institution), included);
    }

    /**
     * Same as the method above, for bills picked by id.
     */
    public Map<Long, Double> fetchIncludedShares(Collection<Long> billIds, Set<PaymentMethod> included) {
        List<Object[]> rows = new ArrayList<>();
        if (billIds == null || billIds.isEmpty()) {
            return new HashMap<>();
        }
        for (List<Long> chunk : chunks(billIds)) {
            Map<String, Object> m = new HashMap<>();
            String jpql = "select b.id, b.netTotal, bb.id, fb.id "
                    + " from Bill b "
                    + " left join b.backwardReferenceBill bb "
                    + " left join b.forwardReferenceBill fb "
                    + " where b.id in :ids ";
            m.put("ids", chunk);
            rows.addAll(billFacade.findObjectArrayByJpql(jpql, m, TemporalType.TIMESTAMP));
        }
        return sharesOf(rows, included);
    }

    private List<Object[]> fetchMultiplePaymentBillRows(BillType billType, Date fromDate, Date toDate, Institution institution) {
        Map<String, Object> m = new HashMap<>();
        String jpql = "select b.id, b.netTotal, bb.id, fb.id "
                + " from Bill b "
                + " left join b.backwardReferenceBill bb "
                + " left join b.forwardReferenceBill fb "
                + " where b.retired=false "
                + " and b.billType=:bt "
                + " and b.paymentMethod=:pm "
                + " and b.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate ";
        m.put("bt", billType);
        m.put("pm", PaymentMethod.MultiplePaymentMethods);
        m.put("ins", institution);
        m.put("fromDate", fromDate);
        m.put("toDate", toDate);
        return billFacade.findObjectArrayByJpql(jpql, m, TemporalType.TIMESTAMP);
    }

    private Map<Long, Double> sharesOf(List<Object[]> rows, Set<PaymentMethod> included) {
        Map<Long, Double> shares = new HashMap<>();
        if (rows.isEmpty()) {
            return shares;
        }
        // Use 1 or -1 as the value, so the result is the share and not a money value.
        Map<Long, Map<PaymentMethod, Double>> split = splitBills(toBillValues(rows, true), fetchPaidForBatchesOf(rows));
        for (Map.Entry<Long, Map<PaymentMethod, Double>> e : split.entrySet()) {
            double share = Math.abs(includedShare(e.getValue(), included));
            if (share > 0) {
                shares.put(e.getKey(), share);
            }
        }
        return shares;
    }

    private static List<BillValue> toBillValues(List<Object[]> rows, boolean signOnly) {
        List<BillValue> bills = new ArrayList<>();
        for (Object[] r : rows) {
            double value = r[1] == null ? 0.0 : ((Number) r[1]).doubleValue();
            if (signOnly) {
                value = value < 0 ? -1.0 : 1.0;
            }
            bills.add(new BillValue((Long) r[0], value, (Long) r[2], (Long) r[3]));
        }
        return bills;
    }

    private Map<Long, Map<PaymentMethod, Double>> fetchPaidForBatchesOf(List<Object[]> rows) {
        Set<Long> batchIds = new HashSet<>();
        for (Object[] r : rows) {
            if (r[0] != null) {
                batchIds.add((Long) r[0]);
            }
            if (r[2] != null) {
                batchIds.add((Long) r[2]);
            }
            if (r[3] != null) {
                batchIds.add((Long) r[3]);
            }
        }
        return fetchPaidByMethod(batchIds);
    }

    private static final int CHUNK_SIZE = 500;

    private static List<List<Long>> chunks(Collection<Long> ids) {
        List<List<Long>> result = new ArrayList<>();
        List<Long> all = new ArrayList<>(ids);
        for (int i = 0; i < all.size(); i += CHUNK_SIZE) {
            result.add(new ArrayList<>(all.subList(i, Math.min(i + CHUNK_SIZE, all.size()))));
        }
        return result;
    }

    private Map<Long, Map<PaymentMethod, Double>> fetchPaidByMethod(Collection<Long> batchIds) {
        Map<Long, Map<PaymentMethod, Double>> result = new HashMap<>();
        if (batchIds == null || batchIds.isEmpty()) {
            return result;
        }
        for (List<Long> chunk : chunks(batchIds)) {
            Map<String, Object> m = new HashMap<>();
            String jpql = "select p.bill.id, p.paymentMethod, sum(p.paidValue) "
                    + " from Payment p "
                    + " where p.retired=false "
                    + " and p.bill.id in :batchIds "
                    + " group by p.bill.id, p.paymentMethod ";
            m.put("batchIds", chunk);
            List<Object[]> rows = paymentFacade.findObjectArrayByJpql(jpql, m, TemporalType.TIMESTAMP);
            for (Object[] r : rows) {
                Long batchId = (Long) r[0];
                PaymentMethod pm = (PaymentMethod) r[1];
                double paid = r[2] == null ? 0.0 : ((Number) r[2]).doubleValue();
                if (batchId == null || pm == null) {
                    continue;
                }
                result.computeIfAbsent(batchId, k -> new EnumMap<>(PaymentMethod.class)).merge(pm, paid, Double::sum);
            }
        }
        return result;
    }
}
