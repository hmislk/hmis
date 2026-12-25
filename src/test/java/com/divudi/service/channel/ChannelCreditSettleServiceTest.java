package com.divudi.service.channel;

import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.service.StaffService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import javax.ejb.ApplicationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The settle of a channel credit booking runs as one unit (#27144). The rollback itself is
 * done by the container; these tests show that a refusal writes nothing and that a failure
 * leaves the service at once.
 */
class ChannelCreditSettleServiceTest {

    private static final double GROSS = 1100.0;
    private static final double NET = 1000.0;

    private final List<String> log = new ArrayList<>();
    private long nextId = 500;
    private boolean failPayment;

    private Bill booking;
    private BillItem bookingItem;
    private BillSession bookingSession;
    private List<BillFee> bookingFees;
    private Patient patient;
    private Staff staff;
    private BillSession sessionInDatabase;
    private ChannelCreditSettleService service;

    @BeforeEach
    void setUp() {
        patient = new Patient();
        patient.setId(5L);
        patient.setRunningBalance(3000.0);
        patient.setHasAnAccount(true);
        staff = new Staff();
        staff.setId(9L);
        staff.setCreditLimitQualified(5000.0);

        booking = new BilledBill();
        booking.setId(1L);
        booking.setPatient(patient);
        booking.setBillType(BillType.ChannelOnCall);
        booking.setTotal(GROSS);
        booking.setNetTotal(NET);
        booking.setBalance(NET);
        bookingItem = new BillItem();
        bookingItem.setId(2L);
        bookingItem.setBill(booking);
        bookingSession = session(3L, booking);
        booking.setSingleBillSession(bookingSession);
        sessionInDatabase = bookingSession;
        bookingFees = new ArrayList<>(Arrays.asList(fee(600.0), fee(400.0)));

        service = new ChannelCreditSettleService();
        service.billFacade = new BillFacade() {
            @Override
            public Bill findWithLock(Object id) {
                log.add("lock bill " + id);
                return id.equals(booking.getId()) ? booking : null;
            }

            @Override
            public void create(Bill b) {
                b.setId(nextId++);
                log.add("create bill");
            }

            @Override
            public void createAndFlush(Bill b) {
                create(b);
            }

            @Override
            public void edit(Bill b) {
                log.add("edit bill");
            }

            @Override
            public void editAndCommit(Bill b) {
                log.add("editAndCommit bill");
            }

            @Override
            public void flush() {
                log.add("flush");
            }
        };
        service.billItemFacade = new BillItemFacade() {
            @Override
            public void create(BillItem bi) {
                bi.setId(nextId++);
                log.add("create item");
            }

            @Override
            public void createAndFlush(BillItem bi) {
                create(bi);
            }
        };
        service.billFeeFacade = new BillFeeFacade() {
            @Override
            public List<BillFee> findByJpqlWithoutCache(String jpql, Map<String, Object> parameters) {
                log.add("read fees " + parameters.get("id"));
                return bookingFees;
            }

            @Override
            public void create(BillFee bf) {
                bf.setId(nextId++);
                log.add("create fee");
            }
        };
        service.billSessionFacade = new BillSessionFacade() {
            @Override
            public BillSession findWithLock(Object id) {
                log.add("lock session " + id);
                return sessionInDatabase != null && id.equals(sessionInDatabase.getId()) ? sessionInDatabase : null;
            }

            @Override
            public void create(BillSession bs) {
                bs.setId(nextId++);
                log.add("create session");
            }

            @Override
            public void edit(BillSession bs) {
                log.add("edit session");
            }
        };
        service.paymentFacade = new PaymentFacade() {
            @Override
            public void create(Payment p) {
                if (failPayment) {
                    throw new IllegalStateException("forced failure in the payment step");
                }
                p.setId(nextId++);
                log.add("create payment");
            }
        };
        service.patientFacade = new PatientFacade() {
            @Override
            public Patient findWithLock(Object id) {
                log.add("lock patient " + id);
                return id.equals(patient.getId()) ? patient : null;
            }
        };
        service.staffFacade = new StaffFacade() {
            @Override
            public Staff findWithLock(Object id) {
                log.add("lock staff " + id);
                return id.equals(staff.getId()) ? staff : null;
            }
        };
        service.staffService = new StaffService() {
            @Override
            public void updateStaffCredit(Staff s, double value) {
                assertSame(staff, s);
                log.add("staff credit " + value);
            }

            @Override
            public void updateStaffWelfare(Staff s, double value) {
                assertSame(staff, s);
                log.add("staff welfare " + value);
            }
        };
    }

    private BillSession session(Long id, Bill bill) {
        BillSession bs = new BillSession();
        bs.setId(id);
        bs.setBill(bill);
        bs.setBillItem(bookingItem);
        bs.setSerialNo(7);
        return bs;
    }

    private static BillFee fee(double value) {
        BillFee bf = new BillFee();
        bf.setFeeValue(value);
        return bf;
    }

    private static Payment payment(PaymentMethod method, double value) {
        Payment p = new Payment();
        p.setPaymentMethod(method);
        p.setPaidValue(value);
        return p;
    }

    private ChannelCreditSettleRequest request(PaymentMethod method) {
        ChannelCreditSettleRequest r = new ChannelCreditSettleRequest();
        r.setBookingBillId(1L);
        r.setBookingBillSessionId(3L);
        r.setPagePatientId(5L);
        r.setExpectedNetTotal(NET);
        r.setBillNumber("DEP/1");
        r.setPaidBillTypeAtomic(BillTypeAtomic.CHANNEL_PAYMENT_FOR_BOOKING_BILL);
        r.setSettlePaymentMethod(method);
        r.setDepartment(new Department());
        r.setInstitution(new Institution());
        r.setUser(new WebUser());
        r.setPayments(new ArrayList<>(Arrays.asList(payment(method, 0.0))));
        r.setMarkBookingCompletelySettled(true);
        return r;
    }

    private void assertRefused(String message, ChannelCreditSettleRequest r) {
        Double balanceBefore = patient.getRunningBalance();
        ChannelCreditSettleException e = assertThrows(ChannelCreditSettleException.class, () -> service.settle(r));
        assertEquals(message, e.getMessage());
        for (String step : log) {
            assertTrue(step.startsWith("lock ") || step.startsWith("read "), "A refused settle must not write: " + step);
        }
        assertNull(bookingSession.getPaidBillSession());
        assertEquals(balanceBefore, patient.getRunningBalance());
    }

    @Test
    void theBookingLockIsTheFirstDatabaseAccessAndAllReadsComeBeforeTheWrites() {
        service.settle(request(PaymentMethod.PatientDeposit));
        assertEquals(Arrays.asList("lock bill 1", "lock session 3", "read fees 1", "lock patient 5",
                "create bill", "create item", "create fee", "create fee", "create session", "flush",
                "create payment", "flush"), log);
    }

    @Test
    void requestWithoutTheNeededValuesIsRefusedBeforeAnyDatabaseAccess() {
        ChannelCreditSettleRequest noBill = request(PaymentMethod.Cash);
        noBill.setBookingBillId(null);
        assertRefused("No booking selected to settle.", noBill);
        ChannelCreditSettleRequest noSession = request(PaymentMethod.Cash);
        noSession.setBookingBillSessionId(null);
        assertRefused("No booking selected to settle.", noSession);
        assertRefused("No booking selected to settle.", null);
        ChannelCreditSettleRequest noMethod = request(PaymentMethod.Cash);
        noMethod.setSettlePaymentMethod(null);
        assertRefused("Please select a payment method for settling.", noMethod);
        ChannelCreditSettleRequest noPayments = request(PaymentMethod.Cash);
        noPayments.setPayments(new ArrayList<>());
        assertRefused("There is no payment to save.", noPayments);
        ChannelCreditSettleRequest nullPayment = request(PaymentMethod.Cash);
        nullPayment.setPayments(new ArrayList<>(Arrays.asList((Payment) null)));
        assertRefused("There is no payment to save.", nullPayment);
        ChannelCreditSettleRequest nullPayments = request(PaymentMethod.Cash);
        nullPayments.setPayments(null);
        assertRefused("There is no payment to save.", nullPayments);
        assertTrue(log.isEmpty());
    }

    @Test
    void missingBookingIsRefused() {
        ChannelCreditSettleRequest r = request(PaymentMethod.Cash);
        r.setBookingBillId(99L);
        assertRefused("The booking is not found. Please open the booking again.", r);
    }

    @Test
    void paidCancelledRefundedOrChangedBookingIsRefused() {
        booking.setPaidAmount(NET);
        assertRefused("Payment Already Settled.", request(PaymentMethod.Cash));
        booking.setPaidAmount(0.0);
        booking.setPaidBill(new BilledBill());
        assertRefused("Payment Already Settled.", request(PaymentMethod.Cash));
        booking.setPaidBill(null);
        booking.setCancelled(true);
        assertRefused("Booking was cancelled. Reload.", request(PaymentMethod.Cash));
        booking.setCancelled(false);
        booking.setRefunded(true);
        assertRefused("Booking was refunded. Reload.", request(PaymentMethod.Cash));
        booking.setRefunded(false);
        ChannelCreditSettleRequest otherPatient = request(PaymentMethod.Cash);
        otherPatient.setPagePatientId(6L);
        assertRefused("Patient was changed. Reload.", otherPatient);
    }

    @Test
    void movedMissingOrForeignSessionIsRefused() {
        bookingSession.setRecheduledSession(true);
        assertRefused("This session has already been rescheduled. Please pay to the active session.", request(PaymentMethod.Cash));
        bookingSession.setRecheduledSession(false);

        Bill otherBill = new BilledBill();
        otherBill.setId(77L);
        sessionInDatabase = session(3L, otherBill);
        assertRefused("The booking is not found. Please open the booking again.", request(PaymentMethod.Cash));

        sessionInDatabase = session(3L, booking);
        sessionInDatabase.setBillItem(null);
        assertRefused("The booking is not found. Please open the booking again.", request(PaymentMethod.Cash));

        sessionInDatabase = null;
        assertRefused("The booking is not found. Please open the booking again.", request(PaymentMethod.Cash));
    }

    @Test
    void movedBookingIsSettledOnItsNewSession() {
        BillSession newSession = session(4L, booking);
        bookingSession.setRecheduledSession(true);
        bookingSession.setRescheduledToBillSession(newSession);
        newSession.setRescheduledFromBillSession(bookingSession);
        sessionInDatabase = newSession;
        assertSame(bookingSession, booking.getSingleBillSession());
        ChannelCreditSettleRequest r = request(PaymentMethod.Cash);
        r.setBookingBillSessionId(4L);

        ChannelCreditSettleResult result = service.settle(r);

        assertSame(result.getPaidBillSession(), newSession.getPaidBillSession());
        assertNull(bookingSession.getPaidBillSession());
    }

    @Test
    void changedAmountIsRefused() {
        ChannelCreditSettleRequest r = request(PaymentMethod.Cash);
        r.setExpectedNetTotal(NET - 0.02);
        assertRefused("The booking amount was changed. Open the booking again.", r);
        r.setExpectedNetTotal(NET - 0.005);
        service.settle(r);
    }

    @Test
    void depositWithoutAPatientAndUnknownStaffAreRefused() {
        ChannelCreditSettleRequest unknownStaff = request(PaymentMethod.Staff);
        unknownStaff.setStaffId(88L);
        assertRefused("Please select the staff member.", unknownStaff);

        booking.setPatient(null);
        ChannelCreditSettleRequest deposit = request(PaymentMethod.PatientDeposit);
        deposit.setPagePatientId(null);
        assertRefused("This booking has no patient. Select another payment method.", deposit);
    }

    @Test
    void settledBookingHasItsPaidBillWithAllItsChildren() {
        ChannelCreditSettleRequest r = request(PaymentMethod.Cash);
        ChannelCreditSettleResult result = service.settle(r);

        Bill paid = result.getPaidBill();
        assertTrue(paid instanceof BilledBill);
        assertEquals(BillType.ChannelPaid, paid.getBillType());
        assertEquals(BillTypeAtomic.CHANNEL_PAYMENT_FOR_BOOKING_BILL, paid.getBillTypeAtomic());
        assertEquals(PaymentMethod.Cash, paid.getPaymentMethod());
        assertEquals(NET, paid.getNetTotal());
        assertEquals(GROSS, paid.getTotal());
        assertEquals(NET, paid.getPaidAmount());
        assertEquals(0.0, paid.getBalance());
        assertEquals("DEP/1", paid.getDeptId());
        assertEquals("DEP/1", paid.getInsId());
        assertEquals("DEP/1", paid.getBookingId());
        assertSame(booking, paid.getReferenceBill());
        assertSame(patient, paid.getPatient());
        assertSame(r.getDepartment(), paid.getDepartment());
        assertSame(r.getInstitution(), paid.getInstitution());
        assertSame(r.getUser(), paid.getCreater());
        assertTrue(paid.isBillPaymentCompletelySettled());

        BillItem item = result.getPaidBillItem();
        assertSame(paid, item.getBill());
        assertSame(item, paid.getSingleBillItem());
        assertEquals(1, paid.getBillItems().size());
        assertSame(item, paid.getBillItems().get(0));

        assertEquals(2, paid.getBillFees().size());
        assertEquals(2, item.getBillFees().size());
        for (int i = 0; i < 2; i++) {
            BillFee copy = paid.getBillFees().get(i);
            assertNotSame(bookingFees.get(i), copy);
            assertEquals(bookingFees.get(i).getFeeValue(), copy.getFeeValue());
            assertSame(paid, copy.getBill());
            assertSame(item, copy.getBillItem());
            assertSame(copy, item.getBillFees().get(i));
        }

        BillSession paidSession = result.getPaidBillSession();
        assertSame(paid, paidSession.getBill());
        assertSame(item, paidSession.getBillItem());
        assertEquals(7, paidSession.getSerialNo());
        assertSame(paidSession, paid.getSingleBillSession());

        assertSame(paidSession, bookingSession.getPaidBillSession());
        assertSame(paid, booking.getPaidBill());
        assertEquals(NET, booking.getPaidAmount());
        assertEquals(0.0, booking.getBalance());
        assertTrue(booking.isBillPaymentCompletelySettled());
        assertEquals(0.0, booking.getCashPaid());

        assertEquals(1, result.getPayments().size());
        assertSame(paid, result.getPayments().get(0).getBill());
        assertEquals(NET, result.getPayments().get(0).getPaidValue());
        assertEquals(result.getPayments(), paid.getPayments());
        assertNull(result.getPatientRunningBalance());
        assertEquals(3000.0, patient.getRunningBalance());
    }

    @Test
    void splitRowsKeepTheirAmountsAndTheCashPaidValueIsSaved() {
        ChannelCreditSettleRequest r = request(PaymentMethod.MultiplePaymentMethods);
        r.setSplitPayment(true);
        r.setPayments(new ArrayList<>(Arrays.asList(payment(PaymentMethod.Cash, 300.0), payment(PaymentMethod.Card, 700.0))));
        r.setBookingCashPaid(NET);
        r.setMarkBookingCompletelySettled(false);

        ChannelCreditSettleResult result = service.settle(r);

        assertEquals(300.0, result.getPaidBill().getPayments().get(0).getPaidValue());
        assertEquals(700.0, result.getPaidBill().getPayments().get(1).getPaidValue());
        assertEquals(NET, booking.getCashPaid());
        assertFalse(booking.isBillPaymentCompletelySettled());
    }

    @Test
    void failureInThePaymentStepLeavesTheServiceAndNothingRunsAfterIt() {
        failPayment = true;
        ChannelCreditSettleRequest staffRequest = request(PaymentMethod.Staff);
        staffRequest.setStaffId(9L);
        assertThrows(IllegalStateException.class, () -> service.settle(staffRequest));
        assertEquals("flush", log.get(log.size() - 1));
        assertFalse(log.contains("staff credit " + NET));
    }

    @Test
    void failureInThePaymentStepDoesNotChangeThePatientBalance() {
        failPayment = true;
        assertThrows(IllegalStateException.class, () -> service.settle(request(PaymentMethod.PatientDeposit)));
        assertEquals(3000.0, patient.getRunningBalance());
    }

    @Test
    void depositSettleTakesTheAmountAfterDiscountFromTheLockedPatient() {
        assertEquals(3000.0 - NET, service.settle(request(PaymentMethod.PatientDeposit)).getPatientRunningBalance());
        assertEquals(3000.0 - NET, patient.getRunningBalance());
    }

    @Test
    void depositSettleOfAPatientWithoutABalanceStartsFromZero() {
        patient.setRunningBalance(null);
        patient.setCreditLimit(NET);
        assertEquals(-NET, service.settle(request(PaymentMethod.PatientDeposit)).getPatientRunningBalance());
    }

    @Test
    void depositOfExactlyTheAmountAfterDiscountIsAccepted() {
        patient.setRunningBalance(NET);
        assertEquals(0.0, service.settle(request(PaymentMethod.PatientDeposit)).getPatientRunningBalance());
    }

    @Test
    void depositOneCentShortIsRefusedWithoutAnyWrite() {
        patient.setRunningBalance(NET - 0.01);
        assertRefused("No Sufficient Patient Deposit", request(PaymentMethod.PatientDeposit));
        assertNull(booking.getPaidBill());
    }

    @Test
    void theCreditLimitCountsWhateverItsSign() {
        patient.setRunningBalance(400.0);
        patient.setCreditLimit(-600.0);
        assertEquals(400.0 - NET, service.settle(request(PaymentMethod.PatientDeposit)).getPatientRunningBalance());
    }

    @Test
    void depositOverTheBalanceAndCreditLimitIsRefused() {
        patient.setRunningBalance(400.0);
        patient.setCreditLimit(599.99);
        assertRefused("No Sufficient Patient Deposit", request(PaymentMethod.PatientDeposit));
    }

    @Test
    void theSavedBalanceCountsNotTheOlderValueOfThePage() {
        Patient pageCopy = new Patient();
        pageCopy.setId(5L);
        pageCopy.setHasAnAccount(true);
        pageCopy.setRunningBalance(3000.0);
        booking.setPatient(pageCopy);
        patient.setRunningBalance(100.0);
        assertRefused("No Sufficient Patient Deposit", request(PaymentMethod.PatientDeposit));
    }

    @Test
    void depositOfAPatientWithoutAnAccountIsRefused() {
        patient.setHasAnAccount(false);
        assertRefused("Patient has not account. Can't proceed with Patient Deposits", request(PaymentMethod.PatientDeposit));
        patient.setHasAnAccount(null);
        assertRefused("Patient has not account. Can't proceed with Patient Deposits", request(PaymentMethod.PatientDeposit));
    }

    @Test
    void theDepositRuleDoesNotApplyToOtherMethods() {
        patient.setHasAnAccount(false);
        patient.setRunningBalance(0.0);
        service.settle(request(PaymentMethod.Cash));
    }

    @Test
    void staffSettleUsesTheLockedStaffAndTheAmountAfterDiscount() {
        ChannelCreditSettleRequest credit = request(PaymentMethod.Staff);
        credit.setStaffId(9L);
        service.settle(credit);
        assertTrue(log.contains("lock staff 9"));
        assertTrue(log.contains("staff credit " + NET));
    }

    @Test
    void staffSettleExactlyAtTheLimitIsAccepted() {
        // Over the limit with the gross total, exactly at it with the amount after discount.
        staff.setCurrentCreditValue(5000.0 - NET);
        ChannelCreditSettleRequest r = request(PaymentMethod.Staff);
        r.setStaffId(9L);
        service.settle(r);
        assertTrue(log.contains("staff credit " + NET));
    }

    @Test
    void staffSettleUnderTheLimitIsAccepted() {
        staff.setCurrentCreditValue(5000.0 - NET - 0.01);
        ChannelCreditSettleRequest r = request(PaymentMethod.Staff);
        r.setStaffId(9L);
        service.settle(r);
        assertTrue(log.contains("staff credit " + NET));
    }

    @Test
    void staffSettleOverTheLimitIsRefusedWithoutAnyWrite() {
        staff.setCurrentCreditValue(5000.0 - NET + 0.01);
        ChannelCreditSettleRequest r = request(PaymentMethod.Staff);
        r.setStaffId(9L);
        assertRefused("Staff credit limit exceeded. The booking was not settled.", r);
        assertNull(booking.getPaidBill());
        assertEquals(0.0, booking.getPaidAmount());
        assertEquals(5000.0 - NET + 0.01, staff.getCurrentCreditValue());
    }

    @Test
    void theStaffCreditLimitDoesNotStopAStaffWelfareSettle() {
        staff.setCurrentCreditValue(5000.0);
        ChannelCreditSettleRequest r = request(PaymentMethod.Staff_Welfare);
        r.setStaffId(9L);
        service.settle(r);
        assertTrue(log.contains("staff welfare " + NET));
    }

    @Test
    void welfareSettleUsesTheLockedStaffAndTheAmountAfterDiscount() {
        ChannelCreditSettleRequest welfare = request(PaymentMethod.Staff_Welfare);
        welfare.setStaffId(9L);
        service.settle(welfare);
        assertTrue(log.contains("staff welfare " + NET));
    }

    @Test
    void staffIsNotTouchedForOtherMethods() {
        ChannelCreditSettleRequest cash = request(PaymentMethod.Cash);
        cash.setStaffId(9L);
        service.settle(cash);
        assertFalse(log.contains("lock staff 9"));
    }

    @Test
    void cashWithoutAStaffMemberIsSettled() {
        service.settle(request(PaymentMethod.Cash));
        assertTrue(log.contains("create payment"));
        assertTrue(log.stream().noneMatch(s -> s.contains("staff")));
    }

    @Test
    void staffCreditWithoutAStaffMemberIsRefusedWithoutAnyWrite() {
        assertRefused("Please select the staff member.", request(PaymentMethod.Staff));
        assertNull(booking.getPaidBill());
    }

    @Test
    void staffWelfareWithoutAStaffMemberIsRefusedWithoutAnyWrite() {
        assertRefused("Please select the staff member.", request(PaymentMethod.Staff_Welfare));
        assertNull(booking.getPaidBill());
    }

    @Test
    void staffWelfareForAStaffMemberThatIsNotFoundIsRefused() {
        ChannelCreditSettleRequest r = request(PaymentMethod.Staff_Welfare);
        r.setStaffId(88L);
        assertRefused("Please select the staff member.", r);
        assertNull(booking.getPaidBill());
    }

    @Test
    void theBusinessExceptionRollsBack() {
        assertTrue(ChannelCreditSettleException.class.getAnnotation(ApplicationException.class).rollback());
    }
}
