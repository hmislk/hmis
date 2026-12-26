package com.divudi.service.opd;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PaymentFacade;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Issue #26481: a cashier settle with a recalculated discount saves it on every individual bill, item and fee. */
class OpdPreSettleRecalculationTest {

    private static BillFee fee(long id, BillItem item, double gross, double discount) {
        BillFee f = new BillFee();
        f.setId(id);
        f.setBillItem(item);
        f.setFeeGrossValue(gross);
        f.setFeeDiscount(discount);
        f.setFeeValue(gross - discount);
        return f;
    }

    /** One pre-bill with one item of two fees, stored without discount and recalculated in memory with a 10 percent discount. */
    private static Bill discountedPreBill(long id, double feeA, double feeB) {
        Bill pre = new PreBill();
        pre.setId(id);
        pre.setTotal(feeA + feeB);
        pre.setNetTotal(feeA + feeB);
        pre.setDiscount(0.0);
        BillItem item = new BillItem();
        item.setId(id * 10);
        item.setGrossValue(feeA + feeB);
        item.setNetValue(feeA + feeB);
        item.setDiscount(0.0);
        pre.setBillItems(new ArrayList<>(List.of(item)));
        List<BillFee> fees = new ArrayList<>();
        fees.add(fee(id * 100, item, feeA, feeA * 0.1));
        fees.add(fee(id * 100 + 1, item, feeB, feeB * 0.1));
        pre.setBillFees(fees);
        item.setBillFees(fees);
        return pre;
    }

    @Test
    void queueTakesItemAndBillValuesFromTheRecalculatedFees() {
        Bill pre = discountedPreBill(1, 1000.0, 500.0);
        OpdPreSettleRequest request = new OpdPreSettleRequest();

        OpdPreSettleRecalculation.queue(List.of(pre), request);

        BillItem item = pre.getBillItems().get(0);
        assertEquals(1500.0, item.getGrossValue(), 0.001);
        assertEquals(150.0, item.getDiscount(), 0.001);
        assertEquals(1350.0, item.getNetValue(), 0.001);
        assertEquals(1500.0, pre.getTotal(), 0.001);
        assertEquals(150.0, pre.getDiscount(), 0.001);
        assertEquals(1350.0, pre.getNetTotal(), 0.001);
        assertEquals(2, request.getFeesToSave().size());
        assertEquals(1, request.getItemsToSave().size());
        assertEquals(List.of(pre), request.getBillsToSave());
    }

    @Test
    void retiredFeesAndItemsAreIgnored() {
        Bill pre = discountedPreBill(1, 1000.0, 500.0);
        BillItem retiredItem = new BillItem();
        retiredItem.setId(99L);
        retiredItem.setGrossValue(700.0);
        retiredItem.setNetValue(700.0);
        retiredItem.setRetired(true);
        pre.getBillItems().add(retiredItem);
        BillFee retiredFee = fee(998, pre.getBillItems().get(0), 300.0, 30.0);
        retiredFee.setRetired(true);
        pre.getBillFees().add(retiredFee);
        OpdPreSettleRequest request = new OpdPreSettleRequest();

        OpdPreSettleRecalculation.queue(List.of(pre), request);

        assertEquals(1500.0, pre.getTotal(), 0.001);
        assertEquals(150.0, pre.getDiscount(), 0.001);
        assertEquals(1350.0, pre.getNetTotal(), 0.001);
        assertEquals(2, request.getFeesToSave().size());
        assertEquals(1, request.getItemsToSave().size());
        assertTrue(!request.getItemsToSave().contains(retiredItem));
        assertTrue(!request.getFeesToSave().contains(retiredFee));
    }

    @Test
    void itemWithoutFeesKeepsItsStoredValuesAndStaysInTheBillTotal() {
        Bill pre = discountedPreBill(1, 1000.0, 500.0);
        BillItem lone = new BillItem();
        lone.setId(99L);
        lone.setGrossValue(200.0);
        lone.setDiscount(0.0);
        lone.setNetValue(200.0);
        pre.getBillItems().add(lone);

        OpdPreSettleRecalculation.queue(List.of(pre), new OpdPreSettleRequest());

        assertEquals(200.0, lone.getGrossValue(), 0.001);
        assertEquals(1700.0, pre.getTotal(), 0.001);
        assertEquals(1550.0, pre.getNetTotal(), 0.001);
    }

    @Test
    void settledIndividualBillsCarryTheDiscountAndTheirSumsMatchTheBatch() {
        Bill preA = discountedPreBill(1, 1000.0, 500.0);
        Bill preB = discountedPreBill(2, 800.0, 200.0);
        Bill batchPre = new PreBill();
        Bill sale = new BilledBill();
        OpdPreSettleRequest request = new OpdPreSettleRequest();
        request.setSaleBill(sale);
        request.setPreBill(batchPre);
        Payment payment = new Payment();
        payment.setPaymentMethod(PaymentMethod.Cash);
        request.setPayments(new ArrayList<>(List.of(payment)));
        List<Bill> pres = List.of(preA, preB);
        OpdPreSettleRecalculation.queue(pres, request);
        // The controller copies the recalculated batch totals to the batch bills and the payment.
        double batchGross = 0;
        double batchDiscount = 0;
        double batchNet = 0;
        for (Bill p : pres) {
            batchGross += p.getTotal();
            batchDiscount += p.getDiscount();
            batchNet += p.getNetTotal();
        }
        batchPre.setTotal(batchGross);
        batchPre.setDiscount(batchDiscount);
        batchPre.setNetTotal(batchNet);
        sale.setTotal(batchGross);
        sale.setDiscount(batchDiscount);
        sale.setNetTotal(batchNet);
        payment.setPaidValue(batchNet);
        request.setPreIndividualBills(pres);
        WebUser user = new WebUser();
        Department department = new Department();
        department.setInstitution(new Institution());
        user.setDepartment(department);
        request.setLoggedUser(user);

        final List<BillFee> storedFees = new ArrayList<>();
        OpdPreSettleWriter writer = new OpdPreSettleWriter() {
            @Override
            void applyPaymentMethodData(Bill bill, OpdPreSettleRequest r) {
            }
        };
        writer.billFacade = new BillFacade() {
            long next = 100;

            @Override
            public void create(Bill b) {
                b.setId(next++);
            }

            @Override
            public void edit(Bill b) {
            }
        };
        writer.billItemFacade = new BillItemFacade() {
            long next = 500;

            @Override
            public void create(BillItem i) {
                i.setId(next++);
            }

            @Override
            public void edit(BillItem i) {
            }
        };
        writer.billFeeFacade = new BillFeeFacade() {
            @Override
            public void edit(BillFee f) {
                if (!storedFees.contains(f)) {
                    storedFees.add(f);
                }
            }

            @Override
            public void create(BillFee f) {
            }

            @Override
            public List<BillFee> findByJpql(String jpql) {
                // The database now holds what the writer saved in this transaction.
                List<BillFee> found = new ArrayList<>();
                for (BillFee f : storedFees) {
                    if (jpql.endsWith("=" + f.getBillItem().getId())) {
                        found.add(f);
                    }
                }
                return found;
            }
        };
        writer.paymentFacade = new PaymentFacade() {
            @Override
            public void create(Payment p) {
            }
        };
        writer.patientFacade = new PatientFacade();

        List<Bill> settled = writer.settle(request);

        assertEquals(2, settled.size());
        double gross = 0;
        double discount = 0;
        double net = 0;
        for (Bill out : settled) {
            gross += out.getTotal();
            discount += out.getDiscount();
            net += out.getNetTotal();
            double itemDiscount = 0;
            double feeDiscount = 0;
            double feeNet = 0;
            for (BillItem i : out.getBillItems()) {
                itemDiscount += i.getDiscount();
            }
            for (BillFee f : out.getBillFees()) {
                feeDiscount += f.getFeeDiscount();
                feeNet += f.getFeeValue();
            }
            assertEquals(out.getDiscount(), itemDiscount, 0.001);
            assertEquals(out.getDiscount(), feeDiscount, 0.001);
            assertEquals(out.getNetTotal(), feeNet, 0.001);
            assertTrue(out.getDiscount() > 0);
        }
        assertEquals(2500.0, gross, 0.001);
        assertEquals(250.0, discount, 0.001);
        assertEquals(2250.0, net, 0.001);
        // The writer keeps the batch values it was given; they must equal the individual sums.
        assertEquals(gross, sale.getTotal(), 0.001);
        assertEquals(discount, sale.getDiscount(), 0.001);
        assertEquals(net, sale.getNetTotal(), 0.001);
        assertEquals(sale.getNetTotal(), payment.getPaidValue(), 0.001);
        assertEquals(sale, payment.getBill());
    }
}
