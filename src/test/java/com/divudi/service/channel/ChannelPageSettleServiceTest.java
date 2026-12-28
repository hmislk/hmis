package com.divudi.service.channel;

import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.ItemFee;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The settle of the By Date and By Month pages runs as one unit (#27144). A refusal writes nothing,
 * and a failure leaves the service at once, so that the container rolls the transaction back.
 */
class ChannelPageSettleServiceTest {

    private final List<String> log = new ArrayList<>();
    private final List<BillFee> paidFees = new ArrayList<>();
    private final List<Payment> savedPayments = new ArrayList<>();
    private final List<String> charges = new ArrayList<>();
    private long nextId = 500;
    private int flushes;
    private int feeWrites;
    private String failAt;

    private Item scan;
    private Bill booking;
    private BillItem bookingItem;
    private BillSession bookingSession;
    private List<BillFee> bookingFees;
    private Patient patient;
    private Staff staff;
    private ChannelPageSettleService service;

    @BeforeEach
    void setUp() {
        scan = new Item();
        scan.setId(100L);
        patient = new Patient();
        patient.setId(5L);
        patient.setRunningBalance(3000.0);
        staff = new Staff();
        staff.setId(9L);
        staff.setCreditLimitQualified(100000);
        staff.setAnnualWelfareQualified(100000);

        booking = new BilledBill();
        booking.setId(1L);
        booking.setPatient(patient);
        booking.setBillType(BillType.ChannelOnCall);
        bookingItem = new BillItem();
        bookingItem.setId(2L);
        bookingItem.setBill(booking);
        bookingItem.setItem(scan);
        bookingSession = new BillSession();
        bookingSession.setId(3L);
        bookingSession.setBill(booking);
        bookingSession.setBillItem(bookingItem);
        bookingFees = new ArrayList<>(Arrays.asList(fee(11L, FeeType.Staff, 1000), fee(12L, FeeType.OwnInstitution, 500)));

        service = new ChannelPageSettleService();
        service.billFacade = new BillFacade() {
            @Override
            public Bill findWithLock(Object id) {
                log.add("lock bill");
                return id.equals(booking.getId()) ? booking : null;
            }

            @Override
            public void createAndFlush(Bill b) {
                write("create bill");
                b.setId(nextId++);
            }

            @Override
            public void flush() {
                write("flush " + (++flushes));
            }
        };
        service.billSessionFacade = new BillSessionFacade() {
            @Override
            public BillSession findWithLock(Object id) {
                log.add("lock session");
                return id.equals(bookingSession.getId()) ? bookingSession : null;
            }

            @Override
            public void createAndFlush(BillSession bs) {
                write("create session");
                bs.setId(nextId++);
            }
        };
        service.billItemFacade = new BillItemFacade() {
            private BillItem paid;

            @Override
            public void createAndFlush(BillItem bi) {
                write("create item");
                bi.setId(nextId++);
                paid = bi;
            }

            @Override
            public BillItem find(Object id) {
                return id.equals(bookingItem.getId()) ? bookingItem : paid;
            }
        };
        service.billFeeFacade = new BillFeeFacade() {
            @Override
            public List<BillFee> findByJpqlWithoutCache(String jpql, Map<String, Object> parameters) {
                log.add("read fees");
                return bookingFees;
            }

            @Override
            public BillFee find(Object id) {
                return bookingFees.stream().filter(f -> f.getId().equals(id)).findFirst().orElse(null);
            }

            @Override
            public void create(BillFee bf) {
                write("create fee " + (++feeWrites));
                bf.setId(nextId++);
                paidFees.add(bf);
            }

            @Override
            public List<?> findLightsByJpqlStrict(String jpql, Map<String, Object> parameters) {
                write("fee sum");
                Object of = parameters.get("of");
                List<BillFee> all = new ArrayList<>(bookingFees);
                all.addAll(paidFees);
                double sum = all.stream()
                        .filter(f -> f.getFee().getFeeType() == parameters.get("ftp"))
                        .filter(f -> of instanceof Bill ? f.getBill() == of : f.getBillItem() == of)
                        .mapToDouble(BillFee::getFeeValue).sum();
                return Arrays.asList(sum);
            }
        };
        service.paymentFacade = new PaymentFacade() {
            @Override
            public void create(Payment p) {
                write("create payment " + (savedPayments.size() + 1));
                savedPayments.add(p);
            }
        };
        service.patientFacade = new PatientFacade() {
            @Override
            public Patient findWithLock(Object id) {
                log.add("lock patient");
                return patient;
            }
        };
        service.staffFacade = new StaffFacade() {
            @Override
            public Staff findWithLock(Object id) {
                log.add("lock staff " + id);
                Staff found = new Staff();
                found.setId((Long) id);
                return id.equals(staff.getId()) ? staff : found;
            }
        };
        service.staffService = new StaffService() {
            @Override
            public void updateStaffCredit(Staff member, double value) {
                write("staff");
                charges.add("credit " + member.getId() + " " + value);
            }

            @Override
            public void updateStaffWelfare(Staff member, double value) {
                write("staff");
                charges.add("welfare " + member.getId() + " " + value);
            }
        };
        ChannelSettleStateService state = new ChannelSettleStateService();
        state.billFacade = service.billFacade;
        state.billItemFacade = service.billItemFacade;
        state.billFeeFacade = service.billFeeFacade;
        service.channelSettleStateService = state;
    }

    private void write(String step) {
        log.add(step);
        if (step.equals(failAt)) {
            throw new IllegalStateException("failed " + step);
        }
    }

    private BillFee fee(Long id, FeeType type, double value) {
        ItemFee itemFee = new ItemFee();
        itemFee.setId(id + 1000);
        itemFee.setItem(scan);
        itemFee.setFeeType(type);
        itemFee.setDiscountAllowed(true);
        BillFee fee = new BillFee();
        fee.setId(id);
        fee.setBill(booking);
        fee.setBillItem(bookingItem);
        fee.setFee(itemFee);
        fee.setFeeValue(value);
        fee.setFeeGrossValue(value);
        return fee;
    }

    /** The request of a page that shows two fees of 1000 and 500. */
    private ChannelPageSettleRequest request(PaymentMethod method, Double discountPercent) {
        double discount = discountPercent == null ? 0 : 1500 * discountPercent / 100;
        ChannelPageSettleRequest request = new ChannelPageSettleRequest();
        request.setBookingBillId(1L);
        request.setBookingBillSessionId(3L);
        request.setPagePatientId(5L);
        request.setTotal(1500);
        request.setDiscount(discount);
        request.setNetTotal(1500 - discount);
        request.setFees(Arrays.asList(new ChannelPageSettleRequest.ShownFee(11L, 1000, 0, 1000),
                new ChannelPageSettleRequest.ShownFee(12L, 500, 0, 500)));
        request.setItemGrossValue(1500);
        request.setItemNetValue(1500);
        request.setDiscountPercent(discountPercent);
        request.setBillNumber("N1");
        request.setPaidBillTypeAtomic(BillTypeAtomic.CHANNEL_PAYMENT_FOR_BOOKING_BILL);
        request.setSettlePaymentMethod(method);
        request.setUser(new WebUser());
        Payment row = new Payment();
        row.setPaymentMethod(method);
        request.setPayments(new ArrayList<>(Arrays.asList(row)));
        return request;
    }

    /** A split of 600 in cash and the rest by card. */
    private void splitInTwo(ChannelPageSettleRequest request) {
        request.setSplitPayment(true);
        request.setPayments(Arrays.asList(row(PaymentMethod.Cash, 600), row(PaymentMethod.Card, request.getNetTotal() - 600)));
    }

    private static Payment row(PaymentMethod method, double paidValue) {
        Payment p = new Payment();
        p.setPaymentMethod(method);
        p.setPaidValue(paidValue);
        return p;
    }

    private void assertRefused(ChannelPageSettleRequest request, String message) {
        ChannelCreditSettleException e = assertThrows(ChannelCreditSettleException.class, () -> service.settle(request));
        assertEquals(message, e.getMessage());
        assertTrue(log.stream().noneMatch(s -> s.startsWith("create") || s.startsWith("flush") || s.equals("staff")), log.toString());
    }

    @Test
    void locksAndReadsComeBeforeTheWrites() {
        service.settle(request(PaymentMethod.Cash, null));

        assertEquals("[lock bill, lock session, read fees, create bill, create item, create fee 1, create fee 2, flush 1, "
                + "fee sum, fee sum, fee sum, fee sum, create session, create payment 1, flush 2]", log.toString());
    }

    @Test
    void savesThePaidBillAndTheLinks() {
        ChannelPageSettleResult result = service.settle(request(PaymentMethod.Cash, null));

        Bill paid = result.getPaidBill();
        assertEquals(1500, paid.getNetTotal(), 0.001);
        assertEquals(1500, paid.getPaidAmount(), 0.001);
        assertEquals("N1", paid.getDeptId());
        assertEquals(500, paid.getHospitalFee(), 0.001);
        assertEquals(1000, paid.getStaffFee(), 0.001);
        assertSame(booking, paid.getReferenceBill());
        assertSame(result.getPaidItem(), paid.getSingleBillItem());
        assertSame(result.getPaidSession(), paid.getSingleBillSession());
        assertSame(paid, booking.getPaidBill());
        assertSame(result.getPaidSession(), bookingSession.getPaidBillSession());
        assertEquals(1500, booking.getPaidAmount(), 0.001);
        assertTrue(booking.isPrinted());
        assertEquals(1500, savedPayments.get(0).getPaidValue(), 0.001);
        assertEquals(1000, bookingItem.getStaffFee(), 0.001);
    }

    @Test
    void theDiscountOfTheSchemeIsAppliedOnceToTheShownFees() {
        ChannelPageSettleResult result = service.settle(request(PaymentMethod.Cash, 10.0));

        assertEquals(900, bookingFees.get(0).getFeeValue(), 0.001);
        assertEquals(100, bookingFees.get(0).getFeeDiscount(), 0.001);
        assertEquals(1350, result.getPaidItem().getNetValue(), 0.001);
        assertEquals(1350, bookingItem.getNetValue(), 0.001);
        assertEquals(1350, result.getPaidBill().getNetTotal(), 0.001);
        assertEquals(900, result.getPaidBill().getStaffFee(), 0.001);
        assertEquals(1350, savedPayments.get(0).getPaidValue(), 0.001);
    }

    @Test
    void aForeignerFeeThatIsOnlyOnThePageIsSaved() {
        ChannelPageSettleRequest request = request(PaymentMethod.Cash, null);
        request.setTotal(1800);
        request.setNetTotal(1800);
        request.setFees(Arrays.asList(new ChannelPageSettleRequest.ShownFee(11L, 1300, 0, 1300),
                new ChannelPageSettleRequest.ShownFee(12L, 500, 0, 500)));

        ChannelPageSettleResult result = service.settle(request);

        assertEquals(1800, result.getPaidBill().getNetTotal(), 0.001);
        assertEquals(1300, bookingFees.get(0).getFeeValue(), 0.001);
        assertEquals(1300, result.getPaidBill().getStaffFee(), 0.001);
    }

    @Test
    void splitRowsKeepTheirAmounts() {
        ChannelPageSettleRequest request = request(PaymentMethod.MultiplePaymentMethods, null);
        splitInTwo(request);

        service.settle(request);

        assertEquals(600, savedPayments.get(0).getPaidValue(), 0.001);
        assertEquals(900, savedPayments.get(1).getPaidValue(), 0.001);
    }

    @Test
    void staffAndDepositBalancesTakeTheNetTotal() {
        for (PaymentMethod method : new PaymentMethod[]{PaymentMethod.Staff, PaymentMethod.Staff_Welfare}) {
            setUp();
            charges.clear();
            savedPayments.clear();
            ChannelPageSettleRequest request = request(method, 10.0);
            request.setStaffId(9L);
            ChannelPageSettleResult result = service.settle(request);
            assertEquals((method == PaymentMethod.Staff ? "[credit" : "[welfare") + " 9 1350.0]", charges.toString());
            assertEquals(1350, savedPayments.get(0).getPaidValue(), 0.001);
            assertEquals(1350, result.getPaidBill().getPaidAmount(), 0.001);
        }

        setUp();
        ChannelPageSettleResult result = service.settle(request(PaymentMethod.PatientDeposit, 10.0));
        assertEquals(1650, result.getPatientRunningBalance(), 0.001);
        assertEquals(1650, patient.getRunningBalance(), 0.001);
    }

    @Test
    void aStaffSettleWithoutAStaffMemberIsRefused() {
        assertRefused(request(PaymentMethod.Staff, null), "Please select the staff member.");
        assertRefused(request(PaymentMethod.Staff_Welfare, null), "Please select the staff member.");
        assertEquals("[]", charges.toString());
    }

    @Test
    void aStaffCreditOverTheLimitIsRefused() {
        staff.setCurrentCreditValue(100);
        staff.setCreditLimitQualified(1449);
        ChannelPageSettleRequest request = request(PaymentMethod.Staff, 10.0);
        request.setStaffId(9L);
        assertRefused(request, "Staff credit limit exceeded. The booking was not settled.");
        assertNull(booking.getPaidBill());
    }

    @Test
    void aStaffWelfareOverTheLimitIsRefused() {
        staff.setAnnualWelfareUtilized(100);
        staff.setAnnualWelfareQualified(1449);
        ChannelPageSettleRequest request = request(PaymentMethod.Staff_Welfare, 10.0);
        request.setStaffId(9L);
        assertRefused(request, "No enough credit.");
        assertNull(booking.getPaidBill());
    }

    @Test
    void theNetTotalThatReachesTheLimitExactlyIsAllowed() {
        staff.setCurrentCreditValue(100);
        staff.setCreditLimitQualified(1450);
        staff.setAnnualWelfareUtilized(100);
        staff.setAnnualWelfareQualified(1450);
        ChannelPageSettleRequest request = request(PaymentMethod.Staff, 10.0);
        request.setStaffId(9L);
        service.settle(request);

        booking.setPaidAmount(0);
        booking.setPaidBill(null);
        bookingFees.forEach(f -> f.setFeeDiscount(0));
        ChannelPageSettleRequest welfare = request(PaymentMethod.Staff_Welfare, 10.0);
        welfare.setStaffId(9L);
        service.settle(welfare);

        assertEquals("[credit 9 1350.0, welfare 9 1350.0]", charges.toString());
    }

    @Test
    void refusalsWriteNothing() {
        booking.setCancelled(true);
        assertRefused(request(PaymentMethod.Cash, null), "Booking was cancelled. Reload.");

        setUp();
        booking.setPatient(null);
        ChannelPageSettleRequest deposit = request(PaymentMethod.PatientDeposit, null);
        deposit.setPagePatientId(null);
        assertRefused(deposit, "This booking has no patient. Select another payment method.");

        setUp();
        bookingFees.remove(1);
        assertRefused(request(PaymentMethod.Cash, null), ChannelPageSettleService.FEES_CHANGED_MESSAGE);
        assertEquals(1000, bookingFees.get(0).getFeeValue(), 0.001);
    }

    @Test
    void aMovedSessionIsRefused() {
        bookingSession.setRescheduledToBillSession(new BillSession());
        ChannelPageSettleRequest request = request(PaymentMethod.Cash, null);
        assertRefused(request, "This session has already been rescheduled. Please pay to the active session.");
    }

    @Test
    void aFailureAtAnyWriteLeavesTheServiceAtOnce() {
        for (String step : new String[]{"create bill", "create item", "create fee 1", "create fee 2", "flush 1", "fee sum",
            "create session", "create payment 1", "create payment 2", "staff", "flush 2"}) {
            setUp();
            log.clear();
            paidFees.clear();
            savedPayments.clear();
            flushes = 0;
            feeWrites = 0;
            failAt = step;
            ChannelPageSettleRequest request = request(PaymentMethod.Staff, 10.0);
            splitInTwo(request);
            request.setStaffId(9L);

            assertThrows(IllegalStateException.class, () -> service.settle(request), step);

            assertEquals(step, log.get(log.size() - 1));
            assertEquals(1000, request.getFees().get(0).getValue(), 0.001);
            assertEquals(1350, request.getNetTotal(), 0.001);
            failAt = null;
        }
    }

    @Test
    void eachSavedFeeIsCountedOnce() {
        ChannelPageSettleRequest request = request(PaymentMethod.Cash, 10.0);
        List<ChannelPageSettleRequest.ShownFee> twice = new ArrayList<>(request.getFees());
        twice.addAll(request.getFees());
        request.setFees(twice);

        ChannelPageSettleResult result = service.settle(request);

        assertEquals(2, paidFees.size());
        assertEquals(2, result.getBookingFees().size());
        assertEquals(900, bookingFees.get(0).getFeeValue(), 0.001);
        assertEquals(1350, result.getPaidItem().getNetValue(), 0.001);
    }

    @Test
    void twoValuesForOneFeeAreRefused() {
        ChannelPageSettleRequest request = request(PaymentMethod.Cash, null);
        List<ChannelPageSettleRequest.ShownFee> fees = new ArrayList<>(request.getFees());
        fees.add(new ChannelPageSettleRequest.ShownFee(11L, 800, 0, 800));
        request.setFees(fees);

        assertRefused(request, ChannelPageSettleService.FEES_CHANGED_MESSAGE);
    }

    @Test
    void aSavedFeeThatThePageDoesNotShowIsRefusedUnlessItIsRetired() {
        BillFee other = fee(13L, FeeType.OwnInstitution, 0);
        bookingFees.add(other);
        assertRefused(request(PaymentMethod.Cash, null), ChannelPageSettleService.FEES_CHANGED_MESSAGE);

        other.setRetired(true);
        assertEquals(1500, service.settle(request(PaymentMethod.Cash, null)).getPaidBill().getPaidAmount(), 0.001);
        assertEquals(2, paidFees.size());
    }

    @Test
    void aSettleWithoutAPaymentRowIsRefused() {
        ChannelPageSettleRequest noRow = request(PaymentMethod.MultiplePaymentMethods, null);
        noRow.setSplitPayment(true);
        noRow.setPayments(new ArrayList<>());
        assertRefused(noRow, ChannelPageSettleRequest.NO_PAYMENT_MESSAGE);
    }

    @Test
    void aSplitPartThatIsNotMoneyReceivedNowIsRefused() {
        for (PaymentMethod method : new PaymentMethod[]{PaymentMethod.Staff, PaymentMethod.Credit, PaymentMethod.PatientDeposit,
            PaymentMethod.Staff_Welfare, PaymentMethod.Agent, PaymentMethod.OnlineSettlement}) {
            ChannelPageSettleRequest request = request(PaymentMethod.MultiplePaymentMethods, null);
            request.setSplitPayment(true);
            request.setPayments(Arrays.asList(row(PaymentMethod.Cash, 600), row(method, 900)));
            assertRefused(request, method.getLabel() + " cannot be a part of a split payment here.");
        }
    }

    @Test
    void splitPartsThatDoNotAddUpToTheNetTotalAreRefused() {
        ChannelPageSettleRequest request = request(PaymentMethod.MultiplePaymentMethods, 10.0);
        request.setSplitPayment(true);
        request.setPayments(Arrays.asList(row(PaymentMethod.Cash, 600), row(PaymentMethod.Card, 750.01)));
        assertRefused(request, "The payment parts (1,350.01) do not add up to the net total (1,350.00).");
    }

    @Test
    void anIncompleteRequestIsRefused() {
        assertThrows(ChannelCreditSettleException.class, () -> service.settle(null));
        ChannelPageSettleRequest request = request(null, null);
        assertRefused(request, "Please select a payment method for settling.");
        assertNull(booking.getPaidBill());
    }
}
