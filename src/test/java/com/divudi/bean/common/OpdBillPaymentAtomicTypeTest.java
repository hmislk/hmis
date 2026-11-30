package com.divudi.bean.common;

import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillFinanceType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentCategory;
import com.divudi.core.entity.BilledBill;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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
}
