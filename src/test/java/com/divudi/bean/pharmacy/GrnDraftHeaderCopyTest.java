package com.divudi.bean.pharmacy;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Institution;
import java.util.Date;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The first Save of a new GRN continues with a new copy of the bill. The values
 * that the user entered must be on that copy (#27605).
 */
class GrnDraftHeaderCopyTest {

    @Test
    void commentChequeReferenceAndBillTaxStayOnTheNewCopy() {
        Bill entered = new BilledBill();
        entered.setComments("Two boxes damaged");
        entered.setChequeRefNo("REF-1");
        entered.setTax(12.5);

        Bill copy = new BilledBill();
        GrnCostingNativeSqlController.copyEnteredHeader(entered, copy);

        assertEquals("Two boxes damaged", copy.getComments());
        assertEquals("REF-1", copy.getChequeRefNo());
        assertEquals(12.5, copy.getTax());
    }

    @Test
    void theOtherEnteredValuesStayOnTheNewCopy() {
        Institution supplier = new Institution();
        Date invoiceDate = new Date(1_000L);
        Bill entered = new BilledBill();
        entered.setFromInstitution(supplier);
        entered.setPaymentMethod(PaymentMethod.Credit);
        entered.setCreditDuration(30);
        entered.setDiscount(5.0);
        entered.setConsignment(true);
        entered.setInvoiceNumber("INV-1");
        entered.setInvoiceDate(invoiceDate);

        Bill copy = new BilledBill();
        GrnCostingNativeSqlController.copyEnteredHeader(entered, copy);

        assertSame(supplier, copy.getFromInstitution());
        assertEquals(PaymentMethod.Credit, copy.getPaymentMethod());
        assertEquals(30, copy.getCreditDuration());
        assertEquals(5.0, copy.getDiscount());
        assertTrue(copy.isConsignment());
        assertEquals("INV-1", copy.getInvoiceNumber());
        assertEquals(invoiceDate, copy.getInvoiceDate());
    }
}
