package com.divudi.service;

import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.OnlineBooking;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.OnlineBookingFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.SessionInstanceFacade;
import com.divudi.ejb.BillNumberGenerator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Verifies Channel API booking cancellation writes a single negative Payment row (#27069).
 */
public class ChannelServiceCancelPaymentTest {

    private static class StubBillFacade extends BillFacade {
        long nextId = 100L;
        final List<Bill> created = new ArrayList<>();
        final List<Bill> stored = new ArrayList<>();

        @Override
        public void create(Bill entity) {
            entity.setId(nextId++);
            created.add(entity);
            stored.add(entity);
        }

        @Override
        public void edit(Bill entity) {
        }

        @Override
        public Bill find(Object id) {
            return lookup(id);
        }

        @Override
        public Bill findWithoutCache(Object id) {
            return lookup(id);
        }

        @Override
        public Bill findWithLock(Object id) {
            return lookup(id);
        }

        private Bill lookup(Object id) {
            for (Bill b : stored) {
                if (id != null && id.equals(b.getId())) {
                    return b;
                }
            }
            return null;
        }
    }

    private static class StubBillItemFacade extends BillItemFacade {
        long nextId = 200L;

        @Override
        public void create(BillItem entity) {
            entity.setId(nextId++);
        }
    }

    private static class StubBillFeeFacade extends BillFeeFacade {
        long nextId = 300L;

        @Override
        public List<BillFee> findByJpql(String jpql) {
            return Collections.emptyList();
        }

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            return 0L;
        }

        @Override
        public void create(BillFee entity) {
            entity.setId(nextId++);
        }
    }

    private static class StubBillSessionFacade extends BillSessionFacade {
        long nextId = 400L;
        final List<BillSession> stored = new ArrayList<>();

        @Override
        public void create(BillSession entity) {
            entity.setId(nextId++);
            stored.add(entity);
        }

        @Override
        public void edit(BillSession entity) {
        }

        @Override
        public BillSession find(Object id) {
            return lookup(id);
        }

        @Override
        public BillSession findWithoutCache(Object id) {
            return lookup(id);
        }

        @Override
        public BillSession findWithLock(Object id) {
            return lookup(id);
        }

        private BillSession lookup(Object id) {
            for (BillSession s : stored) {
                if (id != null && id.equals(s.getId())) {
                    return s;
                }
            }
            return null;
        }

        @Override
        public List<Object[]> findObjectArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
            return Collections.emptyList();
        }
    }

    private static class RecordingPaymentFacade extends PaymentFacade {
        long nextId = 500L;
        final List<Payment> created = new ArrayList<>();

        @Override
        public void create(Payment entity) {
            entity.setId(nextId++);
            created.add(entity);
        }
    }

    private static class StubOnlineBookingFacade extends OnlineBookingFacade {
        @Override
        public void edit(OnlineBooking entity) {
        }
    }

    private static class StubSessionInstanceFacade extends SessionInstanceFacade {
        @Override
        public void edit(SessionInstance entity) {
        }
    }

    @Test
    @DisplayName("cancelBookingBill creates exactly one Payment row on cancellation")
    public void cancelBookingBillCreatesSinglePayment() throws Exception {
        Institution hospital = new Institution();
        hospital.setId(1L);
        hospital.setName("Main Hospital");

        Institution agency = new Institution();
        agency.setId(2L);
        agency.setName("Channel Agency");

        Department department = new Department();
        department.setId(3L);
        department.setInstitution(hospital);

        ServiceSession originatingSession = new ServiceSession();
        originatingSession.setId(4L);
        originatingSession.setInstitution(hospital);
        originatingSession.setDepartment(department);
        originatingSession.setSessionStartingNumber("1");

        SessionInstance sessionInstance = new SessionInstance();
        sessionInstance.setId(5L);
        sessionInstance.setInstitution(hospital);
        sessionInstance.setDepartment(department);
        sessionInstance.setOriginatingSession(originatingSession);

        OnlineBooking booking = new OnlineBooking();
        booking.setId(6L);
        booking.setAgency(agency);

        BilledBill referenceBill = new BilledBill();
        referenceBill.setId(7L);
        referenceBill.setOnlineBooking(booking);

        Institution toHospital = new Institution();
        toHospital.setId(11L);
        toHospital.setName("Destination Hospital");

        Department toDepartment = new Department();
        toDepartment.setId(12L);
        toDepartment.setInstitution(toHospital);

        BilledBill bookingBill = new BilledBill();
        bookingBill.setId(8L);
        bookingBill.setBillType(BillType.ChannelAgent);
        bookingBill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        bookingBill.setInstitution(hospital);
        bookingBill.setDepartment(department);
        bookingBill.setToInstitution(toHospital);
        bookingBill.setToDepartment(toDepartment);
        bookingBill.setPaymentMethod(PaymentMethod.OnlineSettlement);
        bookingBill.setNetTotal(1500.0);
        bookingBill.setReferenceBill(referenceBill);
        bookingBill.setOnlineBooking(booking);

        BillItem item = new BillItem();
        item.setId(9L);
        item.setBill(bookingBill);
        bookingBill.setBillItems(Collections.singletonList(item));
        bookingBill.setSingleBillItem(item);

        BillSession bs = new BillSession();
        bs.setId(10L);
        bs.setBill(bookingBill);
        bs.setBillItem(item);
        bs.setSessionInstance(sessionInstance);
        bookingBill.setSingleBillSession(bs);

        RecordingPaymentFacade paymentFacade = new RecordingPaymentFacade();
        StubBillFacade billFacade = new StubBillFacade();
        billFacade.stored.add(referenceBill);
        billFacade.stored.add(bookingBill);
        StubBillSessionFacade billSessionFacade = new StubBillSessionFacade();
        billSessionFacade.stored.add(bs);

        ChannelService service = new ChannelService();
        service.setBillFacade(billFacade);
        service.setBillItemFacade(new StubBillItemFacade());
        service.setBillFeeFacade(new StubBillFeeFacade());
        service.setBillSessionFacade(billSessionFacade);
        service.setPaymentFacade(paymentFacade);
        service.setOnlineBookingFacade(new StubOnlineBookingFacade());
        service.setSessionInstanceFacade(new StubSessionInstanceFacade());
        service.setBillNumberBean(new BillNumberGenerator() {
            @Override
            public synchronized String institutionChannelBillNumberGenerator(Institution ins, Bill bill) {
                return "CH-1";
            }

            @Override
            public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic billType) {
                return "DEP-1";
            }
        });

        BillSession cancelledSession = service.cancelBookingBill(bookingBill, booking, bs);

        assertNotNull(cancelledSession);
        assertEquals(1, billFacade.created.size());
        CancelledBill cancelBill = (CancelledBill) billFacade.created.get(0);
        assertEquals(1, paymentFacade.created.size(), "must persist exactly one Payment row for the cancel bill");

        Payment payment = paymentFacade.created.get(0);
        assertSame(cancelBill, payment.getBill());
        assertSame(toHospital, payment.getInstitution());
        assertSame(toDepartment, payment.getDepartment());
        // getDepartment() falls back to the bill, so check the stored value too.
        java.lang.reflect.Field storedDepartment = Payment.class.getDeclaredField("department");
        storedDepartment.setAccessible(true);
        assertSame(toDepartment, storedDepartment.get(payment));
        assertEquals(PaymentMethod.Agent, payment.getPaymentMethod());
        assertEquals(-1500.0, payment.getPaidValue(), 0.001);
    }
}
