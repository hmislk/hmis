package com.divudi.service.channel;

import com.divudi.bean.channel.ChannelRescheduleRules;
import com.divudi.core.data.BillType;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.service.StaffService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.Stateless;

/**
 * Settles a channel credit booking of the By Date and By Month pages in one transaction (#27144).
 *
 * <p>It keeps the money rules of those pages, which differ from
 * {@link ChannelCreditSettleService}: the page gives the totals and the fee values, and the payment
 * scheme discount is applied here. Staff and patient balances take the net total. The staff limits
 * are checked here on the locked record.</p>
 *
 * <p>Changes only records that it reads itself. The caller copies the result onto the page objects
 * after the commit.</p>
 */
@Stateless
public class ChannelPageSettleService {

    public static final String FEES_CHANGED_MESSAGE = "The booking fees were changed. Open the booking again.";

    private static final String ITEM_FEE_SUM
            = "SELECT sum(bf.feeValue) FROM BillFee bf WHERE bf.fee.feeType=:ftp and bf.billItem=:of";
    private static final String BILL_FEE_SUM
            = "SELECT sum(bf.feeValue) FROM BillFee bf WHERE bf.fee.feeType=:ftp and bf.bill=:of";

    @EJB
    BillFacade billFacade;
    @EJB
    BillItemFacade billItemFacade;
    @EJB
    BillFeeFacade billFeeFacade;
    @EJB
    BillSessionFacade billSessionFacade;
    @EJB
    PaymentFacade paymentFacade;
    @EJB
    PatientFacade patientFacade;
    @EJB
    StaffFacade staffFacade;
    @EJB
    StaffService staffService;
    @EJB
    ChannelSettleStateService channelSettleStateService;

    /**
     * @throws ChannelCreditSettleException when the booking cannot be settled; any other failure
     * reaches the caller as an {@code EJBException}. The transaction is rolled back either way.
     */
    public ChannelPageSettleResult settle(ChannelPageSettleRequest request) {
        refuseIncompleteRequest(request);

        // The lock must be the first database access, so that every later read sees the last committed data.
        Bill booking = billFacade.findWithLock(request.getBookingBillId());
        if (booking == null) {
            throw new ChannelCreditSettleException(ChannelCreditSettleService.NOT_FOUND_MESSAGE);
        }
        String bookingError = ChannelSettleRules.freshBookingError(booking, request.getPagePatientId());
        if (bookingError != null) {
            throw new ChannelCreditSettleException(bookingError);
        }
        BillSession bookingSession = lockSession(request, booking);
        Patient depositPatient = lockDepositPatient(request, booking);
        Staff staff = lockStaff(request);
        refuseOverStaffLimit(request, staff);
        List<ChannelPageSettleRequest.ShownFee> shownFees = distinct(request.getFees());
        // This read refreshes the objects, so it must come before the first change.
        List<BillFee> bookingFees = readShownFees(shownFees, booking);

        BillItem bookingItem = bookingSession.getBillItem();
        putShownValues(request, booking, bookingItem, shownFees, bookingFees);

        Bill paidBill = savePaidBill(request, booking);
        BillItem paidItem = savePaidItem(request, bookingItem, paidBill);
        channelSettleStateService.copyFeesToPaidBill(bookingFees, Collections.singletonList(bookingItem),
                discountOf(request), paidBill, paidItem, request.getUser());
        billFacade.flush();
        saveFeeShares(booking, bookingItem, paidBill, paidItem);

        BillSession paidSession = savePaidSession(request, bookingSession, paidBill, paidItem);
        paidBill.setSingleBillItem(paidItem);
        paidBill.setSingleBillSession(paidSession);
        bookingSession.setPaidBillSession(paidSession);
        booking.setPaidAmount(paidBill.getPaidAmount());
        booking.setBalance(0.0);
        booking.setPaidBill(paidBill);

        List<Payment> payments = savePayments(request, paidBill);
        chargeStaff(request, paidBill.getNetTotal(), staff);
        Double runningBalance = takeFromPatientBalance(depositPatient, paidBill.getNetTotal());

        booking.setPrinted(true);
        booking.setPrintedAt(new Date());
        booking.setPrintedUser(request.getUser());
        billFacade.flush();

        return new ChannelPageSettleResult(booking, bookingFees, itemsOf(bookingItem, bookingFees),
                paidBill, paidItem, paidSession, payments, runningBalance);
    }

    private void refuseIncompleteRequest(ChannelPageSettleRequest request) {
        if (request == null || request.getBookingBillId() == null || request.getBookingBillSessionId() == null) {
            throw new ChannelCreditSettleException("No booking selected to settle.");
        }
        if (request.getSettlePaymentMethod() == null) {
            throw new ChannelCreditSettleException("Please select a payment method for settling.");
        }
        if (request.isPaymentMissing()) {
            throw new ChannelCreditSettleException(ChannelPageSettleRequest.NO_PAYMENT_MESSAGE);
        }
        // Only the allowed methods can be a split part.
        String splitError = request.isSplitPayment()
                ? ChannelSettleSplitRules.rowsError(request.getPayments(), request.getNetTotal()) : null;
        if (splitError != null) {
            throw new ChannelCreditSettleException(splitError);
        }
    }

    private BillSession lockSession(ChannelPageSettleRequest request, Bill booking) {
        BillSession session = billSessionFacade.findWithLock(request.getBookingBillSessionId());
        if (session == null || session.getBillItem() == null || session.getBill() == null
                || !booking.getId().equals(session.getBill().getId())) {
            throw new ChannelCreditSettleException(ChannelCreditSettleService.NOT_FOUND_MESSAGE);
        }
        if (ChannelRescheduleRules.isRescheduledAway(session)) {
            throw new ChannelCreditSettleException("This session has already been rescheduled. Please pay to the active session.");
        }
        return session;
    }

    private Patient lockDepositPatient(ChannelPageSettleRequest request, Bill booking) {
        if (request.getSettlePaymentMethod() != PaymentMethod.PatientDeposit) {
            return null;
        }
        Patient patient = booking.getPatient() == null ? null : patientFacade.findWithLock(booking.getPatient().getId());
        if (patient == null) {
            throw new ChannelCreditSettleException("This booking has no patient. Select another payment method.");
        }
        return patient;
    }

    /** The staff member of a Staff or Staff Welfare settle, or null for another method. */
    private Staff lockStaff(ChannelPageSettleRequest request) {
        PaymentMethod method = request.getSettlePaymentMethod();
        if (method != PaymentMethod.Staff && method != PaymentMethod.Staff_Welfare) {
            return null;
        }
        // A staff settle needs the staff member.
        Staff staff = request.getStaffId() == null ? null : staffFacade.findWithLock(request.getStaffId());
        if (staff == null) {
            throw new ChannelCreditSettleException(ChannelSettleRules.STAFF_MISSING_MESSAGE);
        }
        return staff;
    }

    private void refuseOverStaffLimit(ChannelPageSettleRequest request, Staff staff) {
        if (staff == null) {
            return;
        }
        String error = request.getSettlePaymentMethod() == PaymentMethod.Staff_Welfare
                ? ChannelSettleRules.staffWelfareLimitError(staff, request.getNetTotal())
                : ChannelSettleRules.staffCreditLimitError(staff, request.getNetTotal());
        if (error != null) {
            throw new ChannelCreditSettleException(error);
        }
    }

    /** One entry for each fee, in the order in which the page shows them first. */
    private static List<ChannelPageSettleRequest.ShownFee> distinct(List<ChannelPageSettleRequest.ShownFee> fees) {
        Map<Long, ChannelPageSettleRequest.ShownFee> first = new LinkedHashMap<>();
        for (ChannelPageSettleRequest.ShownFee fee : fees) {
            ChannelPageSettleRequest.ShownFee earlier = first.putIfAbsent(fee.getFeeId(), fee);
            if (earlier != null && !sameAmounts(earlier, fee)) {
                throw new ChannelCreditSettleException(FEES_CHANGED_MESSAGE);
            }
        }
        return new ArrayList<>(first.values());
    }

    private static boolean sameAmounts(ChannelPageSettleRequest.ShownFee a, ChannelPageSettleRequest.ShownFee b) {
        double tolerance = ChannelCreditSettleService.AMOUNT_TOLERANCE;
        return Math.abs(a.getGrossValue() - b.getGrossValue()) <= tolerance
                && Math.abs(a.getDiscount() - b.getDiscount()) <= tolerance
                && Math.abs(a.getValue() - b.getValue()) <= tolerance;
    }

    /**
     * The saved fees that the page shows, in the order of the page. The page must show every saved
     * fee that is not retired.
     */
    private List<BillFee> readShownFees(List<ChannelPageSettleRequest.ShownFee> shownFees, Bill booking) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", booking.getId());
        Map<Long, BillFee> saved = new HashMap<>();
        for (BillFee fee : billFeeFacade.findByJpqlWithoutCache(
                "select bf from BillFee bf where bf.bill.id=:id order by bf.id", params)) {
            saved.put(fee.getId(), fee);
        }
        List<BillFee> shown = new ArrayList<>();
        for (ChannelPageSettleRequest.ShownFee fee : shownFees) {
            BillFee found = saved.remove(fee.getFeeId());
            if (found == null) {
                throw new ChannelCreditSettleException(FEES_CHANGED_MESSAGE);
            }
            shown.add(found);
        }
        if (saved.values().stream().anyMatch(fee -> !fee.isRetired())) {
            throw new ChannelCreditSettleException(FEES_CHANGED_MESSAGE);
        }
        return shown;
    }

    /** The page can show amounts that are not saved yet, such as a discount or a foreigner fee. */
    private void putShownValues(ChannelPageSettleRequest request, Bill booking, BillItem bookingItem,
            List<ChannelPageSettleRequest.ShownFee> shownFees, List<BillFee> bookingFees) {
        booking.setTotal(request.getTotal());
        booking.setDiscount(request.getDiscount());
        booking.setNetTotal(request.getNetTotal());
        bookingItem.setGrossValue(request.getItemGrossValue());
        bookingItem.setDiscount(request.getItemDiscount());
        bookingItem.setNetValue(request.getItemNetValue());
        for (int i = 0; i < bookingFees.size(); i++) {
            ChannelPageSettleRequest.ShownFee shown = shownFees.get(i);
            BillFee fee = bookingFees.get(i);
            fee.setFeeGrossValue(shown.getGrossValue());
            fee.setFeeDiscount(shown.getDiscount());
            fee.setFeeValue(shown.getValue());
        }
    }

    private Bill savePaidBill(ChannelPageSettleRequest request, Bill booking) {
        Bill paidBill = new BilledBill();
        paidBill.copy(booking);
        paidBill.copyValue(booking);
        paidBill.setPaidAmount(booking.getNetTotal());
        paidBill.setBalance(0.0);
        paidBill.setPaymentMethod(request.getSettlePaymentMethod());
        paidBill.setReferenceBill(booking);
        paidBill.setBillType(BillType.ChannelPaid);
        paidBill.setBillTypeAtomic(request.getPaidBillTypeAtomic());
        paidBill.setInsId(request.getBillNumber());
        paidBill.setDeptId(request.getBillNumber());
        paidBill.setBookingId(request.getBillNumber());
        paidBill.setDepartment(request.getDepartment());
        paidBill.setInstitution(request.getInstitution());
        paidBill.setBillDate(new Date());
        paidBill.setBillTime(new Date());
        paidBill.setCreatedAt(new Date());
        paidBill.setCreater(request.getUser());
        billFacade.createAndFlush(paidBill);
        return paidBill;
    }

    private BillItem savePaidItem(ChannelPageSettleRequest request, BillItem bookingItem, Bill paidBill) {
        BillItem paidItem = new BillItem();
        paidItem.copy(bookingItem);
        paidItem.setCreatedAt(new Date());
        paidItem.setCreater(request.getUser());
        paidItem.setBill(paidBill);
        billItemFacade.createAndFlush(paidItem);
        // Later saves of the paid bill cascade to its lists, so the lists must hold the real children.
        paidBill.getBillItems().add(paidItem);
        return paidItem;
    }

    private static PriceMatrix discountOf(ChannelPageSettleRequest request) {
        if (request.getDiscountPercent() == null) {
            return null;
        }
        PaymentSchemeDiscount discount = new PaymentSchemeDiscount();
        discount.setDiscountPercent(request.getDiscountPercent());
        return discount;
    }

    /** The hospital and staff shares of both items and both bills, from the saved fees. */
    private void saveFeeShares(Bill booking, BillItem bookingItem, Bill paidBill, BillItem paidItem) {
        bookingItem.setHospitalFee(feeSum(ITEM_FEE_SUM, FeeType.OwnInstitution, bookingItem));
        bookingItem.setStaffFee(feeSum(ITEM_FEE_SUM, FeeType.Staff, bookingItem));
        paidItem.setHospitalFee(bookingItem.getHospitalFee());
        paidItem.setStaffFee(bookingItem.getStaffFee());
        booking.setHospitalFee(feeSum(BILL_FEE_SUM, FeeType.OwnInstitution, booking));
        booking.setStaffFee(feeSum(BILL_FEE_SUM, FeeType.Staff, booking));
        paidBill.setHospitalFee(booking.getHospitalFee());
        paidBill.setStaffFee(booking.getStaffFee());
    }

    /** A failed read throws, so that the settle saves nothing. */
    private double feeSum(String jpql, FeeType type, Object owner) {
        Map<String, Object> params = new HashMap<>();
        params.put("ftp", type);
        params.put("of", owner);
        List<?> result = billFeeFacade.findLightsByJpqlStrict(jpql, params);
        Object sum = result.isEmpty() ? null : result.get(0);
        return sum == null ? 0.0 : ((Number) sum).doubleValue();
    }

    private BillSession savePaidSession(ChannelPageSettleRequest request, BillSession bookingSession, Bill paidBill, BillItem paidItem) {
        BillSession paidSession = new BillSession();
        paidSession.copy(bookingSession);
        paidSession.setBill(paidBill);
        paidSession.setBillItem(paidItem);
        paidSession.setCreatedAt(new Date());
        paidSession.setCreater(request.getUser());
        billSessionFacade.createAndFlush(paidSession);
        return paidSession;
    }

    private List<Payment> savePayments(ChannelPageSettleRequest request, Bill paidBill) {
        List<Payment> saved = new ArrayList<>();
        for (Payment payment : request.getPayments()) {
            payment.setBill(paidBill);
            if (!request.isSplitPayment()) {
                payment.setPaidValue(paidBill.getNetTotal());
            }
            paymentFacade.create(payment);
            paidBill.getPayments().add(payment);
            saved.add(payment);
        }
        return saved;
    }

    private void chargeStaff(ChannelPageSettleRequest request, double amount, Staff staff) {
        if (staff == null) {
            return;
        }
        if (request.getSettlePaymentMethod() == PaymentMethod.Staff_Welfare) {
            staffService.updateStaffWelfare(staff, amount);
        } else {
            staffService.updateStaffCredit(staff, amount);
        }
    }

    private Double takeFromPatientBalance(Patient patient, double amount) {
        if (patient == null) {
            return null;
        }
        double balance = patient.getRunningBalance() == null ? 0.0 : patient.getRunningBalance();
        patient.setRunningBalance(balance - amount);
        return patient.getRunningBalance();
    }

    private static List<BillItem> itemsOf(BillItem bookingItem, List<BillFee> bookingFees) {
        List<BillItem> items = new ArrayList<>();
        items.add(bookingItem);
        for (BillFee fee : bookingFees) {
            if (fee.getBillItem() != null && !items.contains(fee.getBillItem())) {
                items.add(fee.getBillItem());
            }
        }
        return items;
    }
}
