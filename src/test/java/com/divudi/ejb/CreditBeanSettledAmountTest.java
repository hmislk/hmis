package com.divudi.ejb;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class CreditBeanSettledAmountTest {

    static class RecordingBillFacade extends BillFacade {

        final List<String> jpqls = new ArrayList<>();
        final List<Map<String, Object>> params = new ArrayList<>();
        double result;

        @Override
        public double findDoubleByJpql(String jpql, Map<String, Object> parameters) {
            jpqls.add(jpql);
            params.add(parameters);
            return result;
        }
    }

    static class RecordingBillItemFacade extends BillItemFacade {

        final List<String> jpqls = new ArrayList<>();
        final List<Map<String, Object>> params = new ArrayList<>();
        double result;

        @Override
        public double findDoubleByJpql(String jpql, Map<String, Object> parameters) {
            jpqls.add(jpql);
            params.add(parameters);
            return result;
        }
    }

    @Test
    void combinesItemAndReceiptSums() {
        assertEquals(150.0, CreditBean.combineSettledAmounts(100.0, 50.0), 0.001);
    }

    @Test
    void receiptOnlyAndItemOnly() {
        assertEquals(50.0, CreditBean.combineSettledAmounts(0.0, 50.0), 0.001);
        assertEquals(100.0, CreditBean.combineSettledAmounts(100.0, 0.0), 0.001);
    }

    @Test
    void settledAmountAddsItemAndReceiptQueries() {
        RecordingBillFacade bf = new RecordingBillFacade();
        RecordingBillItemFacade bif = new RecordingBillItemFacade();
        bf.result = 40.0;
        bif.result = 110.0;
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(bif);
        Bill b = new Bill();
        b.setId(77L);

        assertEquals(150.0, cb.getSettledAmountByPatient(b), 0.001);

        assertEquals(1, bif.jpqls.size());
        assertSame(b, bif.params.get(0).get("rB"));
        assertEquals(1, bf.jpqls.size());
        Map<String, Object> rp = bf.params.get(0);
        assertEquals(77L, rp.get("bid"));
        assertEquals(BillTypeAtomic.CREDIT_SETTLE_FOR_OPD_SERVICES_BY_PATIENT, rp.get("bta"));
        assertTrue(bf.jpqls.get(0).contains("exists"));
        assertTrue(bf.jpqls.get(0).contains("Payment"));
    }

    @Test
    void nullBillOrNullIdReturnsZeroWithoutQueries() {
        RecordingBillFacade bf = new RecordingBillFacade();
        RecordingBillItemFacade bif = new RecordingBillItemFacade();
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(bif);

        assertEquals(0.0, cb.getSettledAmountByPatient(null), 0.0);
        assertEquals(0.0, cb.getSettledAmountByPatient(new Bill()), 0.0);
        assertTrue(bf.jpqls.isEmpty());
        assertTrue(bif.jpqls.isEmpty());
    }
}
