package com.divudi.bean.lab;

import com.divudi.bean.common.BillBeanController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.ReportTemplateRow;
import com.divudi.core.data.dto.BillItemDTO;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Payment;
import com.divudi.core.light.common.BillLight;
import com.divudi.service.BillService;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests for #27247: service items go to Other Income in the Daily Lab Summary,
 * and the payments of a multiple payment batch are added once.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
class DailyLabSummaryServiceBillTest {

    private static final PaymentMethod MULTIPLE = PaymentMethod.MultiplePaymentMethods;

    private final Map<Long, Bill> bills = new HashMap<>();
    private final Map<Long, List<BillItemDTO>> items = new HashMap<>();
    private final Map<Long, List<Payment>> payments = new HashMap<>();
    private LaborataryReportController controller;
    private ReportTemplateRow normal;
    private ReportTemplateRow other;

    @BeforeEach
    void setUp() throws Exception {
        controller = new LaborataryReportController();
        setField("billBean", new BillBeanController() {
            @Override
            public List<BillItemDTO> fillBillItemDTOs(Long billId) {
                return items.get(billId);
            }

            @Override
            public Bill fetchBill(Long billId) {
                return bills.get(billId);
            }
        });
        setField("billService", new BillService() {
            @Override
            public List<Payment> fetchBillPayments(Bill bill) {
                return payments.getOrDefault(bill.getId(), Collections.emptyList());
            }
        });
    }

    @Test
    void cashServiceItemGoesToOtherIncome() throws Exception {
        bill(1L, BillTypeAtomic.OPD_BILL_WITH_PAYMENT, PaymentMethod.Cash, "Investigation", "Service");
        run(1L);
        assertEquals(100.0, normal.getCashValue(), 0.001);
        assertEquals(100.0, other.getCashValue(), 0.001);
        assertEquals(5.0, other.getDiscount(), 0.001);
        assertEquals(3.0, other.getServiceCharge(), 0.001);
    }

    @Test
    void batchPaymentsAreAddedOnceForTwoInvestigationBills() throws Exception {
        Bill batch = batch(10L, 200.0);
        bill(1L, BillTypeAtomic.OPD_BILL_WITH_PAYMENT, MULTIPLE, "Investigation").setBackwardReferenceBill(batch);
        bill(2L, BillTypeAtomic.OPD_BILL_WITH_PAYMENT, MULTIPLE, "Investigation").setBackwardReferenceBill(batch);
        run(1L, 2L);
        assertEquals(200.0, normal.getTotal(), 0.001);
        assertEquals(0.0, other.getTotal(), 0.001);
    }

    @Test
    void serviceOnlyMultiplePaymentBillKeepsDiscountAndServiceChargeOfEachItem() throws Exception {
        bill(1L, BillTypeAtomic.OPD_BILL_WITH_PAYMENT, MULTIPLE, "Service", "Service")
                .setBackwardReferenceBill(batch(10L, 200.0));
        run(1L);
        assertEquals(0.0, normal.getTotal(), 0.001);
        assertEquals(200.0, other.getTotal(), 0.001);
        assertEquals(10.0, other.getDiscount(), 0.001);
        assertEquals(6.0, other.getServiceCharge(), 0.001);
    }

    @Test
    void batchCancellationStaysInTheInvestigationRow() throws Exception {
        Bill cancellationBatch = batch(20L, -200.0);
        BillTypeAtomic type = BillTypeAtomic.OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION;
        bill(1L, type, MULTIPLE, "Service").setForwardReferenceBill(cancellationBatch);
        bill(2L, type, MULTIPLE, "Investigation").setForwardReferenceBill(cancellationBatch);
        run(1L, 2L);
        assertEquals(-200.0, normal.getTotal(), 0.001);
        assertEquals(0.0, other.getTotal(), 0.001);
    }

    @Test
    void singleCancellationAndCollectingCentreBillUseTheirOwnPayments() throws Exception {
        bill(1L, BillTypeAtomic.OPD_BILL_CANCELLATION, MULTIPLE, "Investigation");
        payments.put(1L, cash(-100.0));
        bill(2L, BillTypeAtomic.CC_BILL, MULTIPLE, "Investigation");
        payments.put(2L, cash(300.0));
        run(1L, 2L);
        assertEquals(200.0, normal.getCashValue(), 0.001);
    }

    private void run(Long... billIds) throws Exception {
        List<BillLight> lights = new ArrayList<>();
        for (Long id : billIds) {
            lights.add(new BillLight(id, bills.get(id).getBillTypeAtomic(), 0.0));
        }
        normal = new ReportTemplateRow();
        other = new ReportTemplateRow();
        controller.initializeRows(normal);
        controller.initializeRows(other);
        List<BillItemDTO> serviceItems = new ArrayList<>();
        Set<Long> counted = new HashSet<>();
        controller.genarateRowBundle(lights, normal, serviceItems, counted);
        Method m = LaborataryReportController.class.getDeclaredMethod(
                "addNonInvestigationIncome", List.class, ReportTemplateRow.class, Set.class);
        m.setAccessible(true);
        m.invoke(controller, serviceItems, other, counted);
    }

    private Bill bill(Long id, BillTypeAtomic type, PaymentMethod method, String... itemClasses) {
        Bill b = new BilledBill();
        b.setId(id);
        b.setBillTypeAtomic(type);
        bills.put(id, b);
        List<BillItemDTO> list = new ArrayList<>();
        for (String itemClass : itemClasses) {
            list.add(new BillItemDTO(id * 100 + list.size(), id, 1L, method, itemClass, 100.0, 5.0, 3.0));
        }
        items.put(id, list);
        return b;
    }

    private Bill batch(Long id, double paid) {
        Bill b = new BilledBill();
        b.setId(id);
        payments.put(id, cash(paid));
        return b;
    }

    private static List<Payment> cash(double value) {
        Payment p = new Payment();
        p.setPaymentMethod(PaymentMethod.Cash);
        p.setPaidValue(value);
        return Arrays.asList(p);
    }

    private void setField(String name, Object value) throws Exception {
        Field f = LaborataryReportController.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(controller, value);
    }
}
