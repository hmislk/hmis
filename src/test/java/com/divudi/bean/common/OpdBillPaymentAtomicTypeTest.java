package com.divudi.bean.common;

import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillFinanceType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentCategory;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

public class OpdBillPaymentAtomicTypeTest {

    @Test
    public void creditSettleForOpdServicesByPatientHasCashInFinanceType() {
        BillTypeAtomic atomic = BillTypeAtomic.CREDIT_SETTLE_FOR_OPD_SERVICES_BY_PATIENT;
        assertNotNull(atomic);
        assertEquals(BillFinanceType.CASH_IN, atomic.getBillFinanceType());
        assertEquals(PaymentCategory.CREDIT_COLLECTION, atomic.getPaymentCategory());
    }

    @Test
    public void opdCreditSettlementBillHasAtomicTypeSet() {
        BilledBill receiptBill = new BilledBill();
        receiptBill.setBillType(BillType.CashRecieveBill);
        receiptBill.setBillClassType(BillClassType.BilledBill);
        receiptBill.setBillTypeAtomic(BillTypeAtomic.CREDIT_SETTLE_FOR_OPD_SERVICES_BY_PATIENT);

        assertNotNull(receiptBill.getBillTypeAtomic(), "BillTypeAtomic must not be null on receipt bill");
        assertEquals(BillTypeAtomic.CREDIT_SETTLE_FOR_OPD_SERVICES_BY_PATIENT, receiptBill.getBillTypeAtomic());
        assertEquals(BillFinanceType.CASH_IN, receiptBill.getBillTypeAtomic().getBillFinanceType());
    }

    @Test
    public void paymentRowTakesTheReferencesOfTheReceipt() {
        Institution bank = new Institution();
        Date chequeDate = new Date();
        BilledBill receiptBill = new BilledBill();
        receiptBill.setBank(bank);
        receiptBill.setCreditCardRefNo("card-ref");
        receiptBill.setChequeRefNo("cheque-ref");
        receiptBill.setChequeDate(chequeDate);
        receiptBill.setComments("note");
        Payment payment = new Payment();

        BillController.copyPaymentReferences(receiptBill, payment);

        assertSame(bank, payment.getBank());
        assertEquals("card-ref", payment.getCreditCardRefNo());
        assertEquals("cheque-ref", payment.getChequeRefNo());
        assertEquals(chequeDate, payment.getChequeDate());
        assertEquals("note", payment.getComments());
    }

    @Test
    public void receiptPaymentUpdatesTheDrawerExactlyOnce() {
        List<Payment> applied = new ArrayList<>();
        BillController controller = new BillController();
        controller.drawerController = new DrawerController() {
            @Override
            public void updateDrawerForIns(Payment payment) {
                applied.add(payment);
            }
        };
        Payment payment = new Payment();

        controller.updateDrawerForReceipt(payment);

        assertEquals(1, applied.size());
        assertSame(payment, applied.get(0));
    }

    @Test
    public void noPaymentLeavesTheDrawerAlone() {
        List<Payment> applied = new ArrayList<>();
        BillController controller = new BillController();
        controller.drawerController = new DrawerController() {
            @Override
            public void updateDrawerForIns(Payment payment) {
                applied.add(payment);
            }
        };

        controller.updateDrawerForReceipt(null);

        assertEquals(0, applied.size());
    }

    @Test
    public void receiptAmountMustBeAboveZero() {
        assertEquals(true, BillController.isPositiveReceiptAmount(50));
        assertEquals(false, BillController.isPositiveReceiptAmount(0));
        assertEquals(false, BillController.isPositiveReceiptAmount(-50));
    }
}
