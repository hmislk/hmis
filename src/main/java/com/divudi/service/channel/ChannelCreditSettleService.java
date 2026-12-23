package com.divudi.service.channel;

import com.divudi.bean.channel.ChannelRescheduleRules;
import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.Staff;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.service.StaffService;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.Stateless;

/**
 * Settles a channel credit booking in one transaction (#27144): the paid bill with its item,
 * fees and session, the links on the booking, the payments, and the staff or patient balance.
 *
 * <p>Changes only objects that it reads itself. The caller copies the result onto the page
 * objects after the commit.</p>
 */
@Stateless
public class ChannelCreditSettleService {

    static final String NOT_FOUND_MESSAGE = "The booking is not found. Please open the booking again.";
    static final double AMOUNT_TOLERANCE = 0.01;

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

    /**
     * @throws ChannelCreditSettleException when the booking cannot be settled; any other failure
     * reaches the caller as an {@code EJBException}. The transaction is rolled back either way.
     */
    public ChannelCreditSettleResult settle(ChannelCreditSettleRequest request) {
        refuseIncompleteRequest(request);

        // The lock must be the first database access, so that every later read sees the last committed data.
        Bill booking = billFacade.findWithLock(request.getBookingBillId());
        if (booking == null) {
            throw new ChannelCreditSettleException(NOT_FOUND_MESSAGE);
        }
        String bookingError = ChannelSettleRules.freshBookingError(booking, request.getPagePatientId());
        if (bookingError != null) {
            throw new ChannelCreditSettleException(bookingError);
        }
        BillSession bookingSession = lockSession(request.getBookingBillSessionId(), booking);
        if (Math.abs(booking.getNetTotal() - request.getExpectedNetTotal()) > AMOUNT_TOLERANCE) {
            throw new ChannelCreditSettleException("The booking amount was changed. Reload.");
        }

        // These reads refresh the objects, so they must come before the first change.
        Map<String, Object> params = new HashMap<>();
        params.put("id", booking.getId());
        List<BillFee> bookingFees = billFeeFacade.findByJpqlWithoutCache(
                "select bf from BillFee bf where bf.bill.id=:id order by bf.id", params);
        Patient depositPatient = lockDepositPatient(request, booking);
        Staff staff = lockStaff(request);
        // Patient Deposit, Staff Credit and Staff Welfare take the amount after the discount.
        double balanceAmount = booking.getNetTotal();
        refuseOverStaffCreditLimit(request.getSettlePaymentMethod(), staff, balanceAmount);
        refuseShortPatientDeposit(depositPatient, balanceAmount);

        Bill paidBill = savePaidBill(request, booking);
        BillItem paidItem = savePaidItem(request, bookingSession, paidBill);
        savePaidFees(request, bookingFees, paidBill, paidItem);
        BillSession paidSession = savePaidSession(request, bookingSession, paidBill, paidItem);
        billFacade.flush();
        paidBill.setSingleBillItem(paidItem);
        paidBill.setSingleBillSession(paidSession);

        bookingSession.setPaidBillSession(paidSession);
        booking.setPaidAmount(paidBill.getPaidAmount());
        booking.setBalance(0.0);
        booking.setPaidBill(paidBill);
        if (request.getBookingCashPaid() != null) {
            booking.setCashPaid(request.getBookingCashPaid());
        }
        if (request.isMarkBookingCompletelySettled()) {
            booking.setBillPaymentCompletelySettled(true);
        }

        List<Payment> payments = savePayments(request, paidBill);
        addToStaffBalance(request.getSettlePaymentMethod(), staff, balanceAmount);
        Double runningBalance = takeFromPatientBalance(depositPatient, balanceAmount);

        billFacade.flush();
        return new ChannelCreditSettleResult(paidBill, paidItem, paidSession, payments, runningBalance);
    }

    private void refuseIncompleteRequest(ChannelCreditSettleRequest request) {
        if (request == null || request.getBookingBillId() == null || request.getBookingBillSessionId() == null) {
            throw new ChannelCreditSettleException("No booking selected to settle.");
        }
        if (request.getSettlePaymentMethod() == null) {
            throw new ChannelCreditSettleException("Please select a payment method for settling.");
        }
        List<Payment> payments = request.getPayments();
        if (payments == null || payments.isEmpty() || payments.stream().anyMatch(p -> p == null)) {
            throw new ChannelCreditSettleException("There is no payment to save.");
        }
    }

    /**
     * Tests the session that the page shows. After a move, bill.singleBillSession still points to
     * the first session, so it cannot be used here.
     */
    private BillSession lockSession(Long sessionId, Bill booking) {
        BillSession session = billSessionFacade.findWithLock(sessionId);
        if (session == null || session.getBillItem() == null || session.getBill() == null
                || !booking.getId().equals(session.getBill().getId())) {
            throw new ChannelCreditSettleException(NOT_FOUND_MESSAGE);
        }
        if (ChannelRescheduleRules.isRescheduledAway(session)) {
            throw new ChannelCreditSettleException("This session has already been rescheduled. Please pay to the active session.");
        }
        return session;
    }

    private Patient lockDepositPatient(ChannelCreditSettleRequest request, Bill booking) {
        if (request.getSettlePaymentMethod() != PaymentMethod.PatientDeposit) {
            return null;
        }
        Patient patient = booking.getPatient() == null ? null : patientFacade.findWithLock(booking.getPatient().getId());
        if (patient == null) {
            throw new ChannelCreditSettleException("This booking has no patient. Select another payment method.");
        }
        return patient;
    }

    private Staff lockStaff(ChannelCreditSettleRequest request) {
        PaymentMethod method = request.getSettlePaymentMethod();
        if (method != PaymentMethod.Staff && method != PaymentMethod.Staff_Welfare) {
            return null;
        }
        // A staff settle without the staff member would save a payment that is charged to nobody.
        Staff staff = request.getStaffId() == null ? null : staffFacade.findWithLock(request.getStaffId());
        if (staff == null) {
            throw new ChannelCreditSettleException("Please select the staff member.");
        }
        return staff;
    }

    /**
     * StaffService.updateStaffCredit only shows a message when the limit is passed, so the settle
     * must refuse here, before the first write. The test is the same as the one in StaffService.
     */
    private void refuseOverStaffCreditLimit(PaymentMethod method, Staff staff, double amount) {
        if (method == PaymentMethod.Staff && staff != null
                && staff.getCreditLimitQualified() < staff.getCurrentCreditValue() + amount) {
            throw new ChannelCreditSettleException("Staff credit limit exceeded. The booking was not settled.");
        }
    }

    /**
     * The same rule as the check of the page, on the locked patient row: the patient has an account,
     * and the running balance plus the absolute credit limit covers the amount.
     *
     * @param patient the locked patient of a Patient Deposit settle, or null for other methods
     */
    private void refuseShortPatientDeposit(Patient patient, double amount) {
        if (patient == null) {
            return;
        }
        if (!Boolean.TRUE.equals(patient.getHasAnAccount())) {
            throw new ChannelCreditSettleException("Patient has not account. Can't proceed with Patient Deposits");
        }
        double balance = patient.getRunningBalance() == null ? 0.0 : patient.getRunningBalance();
        if (amount > balance + Math.abs(patient.getCreditLimit())) {
            throw new ChannelCreditSettleException("No Sufficient Patient Deposit");
        }
    }

    private Bill savePaidBill(ChannelCreditSettleRequest request, Bill booking) {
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
        paidBill.setBillPaymentCompletelySettled(true);
        billFacade.createAndFlush(paidBill);
        return paidBill;
    }

    private BillItem savePaidItem(ChannelCreditSettleRequest request, BillSession bookingSession, Bill paidBill) {
        BillItem paidItem = new BillItem();
        paidItem.copy(bookingSession.getBillItem());
        paidItem.setCreatedAt(new Date());
        paidItem.setCreater(request.getUser());
        paidItem.setBill(paidBill);
        billItemFacade.createAndFlush(paidItem);
        // Later saves of the paid bill cascade to its lists, so the lists must hold the real children.
        paidBill.getBillItems().add(paidItem);
        return paidItem;
    }

    private void savePaidFees(ChannelCreditSettleRequest request, List<BillFee> bookingFees, Bill paidBill, BillItem paidItem) {
        for (BillFee bookingFee : bookingFees) {
            BillFee paidFee = new BillFee();
            paidFee.copy(bookingFee);
            paidFee.setCreatedAt(new Date());
            paidFee.setCreater(request.getUser());
            paidFee.setBill(paidBill);
            paidFee.setBillItem(paidItem);
            billFeeFacade.create(paidFee);
            paidBill.getBillFees().add(paidFee);
            paidItem.getBillFees().add(paidFee);
        }
    }

    private BillSession savePaidSession(ChannelCreditSettleRequest request, BillSession bookingSession, Bill paidBill, BillItem paidItem) {
        BillSession paidSession = new BillSession();
        paidSession.copy(bookingSession);
        paidSession.setBill(paidBill);
        paidSession.setBillItem(paidItem);
        paidSession.setCreatedAt(new Date());
        paidSession.setCreater(request.getUser());
        billSessionFacade.create(paidSession);
        return paidSession;
    }

    private List<Payment> savePayments(ChannelCreditSettleRequest request, Bill paidBill) {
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

    /**
     * The one place for the staff balance rule. The credit limit is checked before the first write.
     */
    private void addToStaffBalance(PaymentMethod method, Staff staff, double amount) {
        if (staff == null) {
            return;
        }
        if (method == PaymentMethod.Staff_Welfare) {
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
}
