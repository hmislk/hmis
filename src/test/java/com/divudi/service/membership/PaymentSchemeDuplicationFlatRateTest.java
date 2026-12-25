package com.divudi.service.membership;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.PaymentSchemeFacade;
import com.divudi.core.facade.PriceMatrixFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Issue #26592: a copy of a flat rate discount scheme has the tick and the
 * ranges.
 */
class PaymentSchemeDuplicationFlatRateTest {

    @Test
    void theCopyHasTheTickAndTheRanges() throws Exception {
        PaymentScheme source = new PaymentScheme();
        source.setId(1L);
        source.setName("Flat");
        source.setFlatRate(true);

        PaymentSchemeDiscount range = new PaymentSchemeDiscount();
        range.setId(10L);
        range.setPaymentScheme(source);
        range.setPaymentMethod(PaymentMethod.Cash);
        range.setFromPrice(1000.0);
        range.setToPrice(3000.0);
        range.setDiscountPercent(2);

        List<PriceMatrix> created = new ArrayList<>();
        PaymentSchemeDuplicationService service = new PaymentSchemeDuplicationService();
        inject(service, "paymentSchemeFacade", new PaymentSchemeFacade() {
            @Override
            public PaymentScheme find(Object id) {
                return source;
            }

            @Override
            public void create(PaymentScheme entity) {
                entity.setId(2L);
            }
        });
        inject(service, "priceMatrixFacade", new PriceMatrixFacade() {
            @Override
            public List<PriceMatrix> findByJpql(String jpql, Map<String, Object> parameters) {
                return Collections.singletonList(range);
            }

            @Override
            public void create(PriceMatrix entity) {
                created.add(entity);
            }
        });

        PaymentScheme copy = service.duplicate(1L, new WebUser());

        assertTrue(copy.isFlatRate());
        assertEquals(1, created.size());
        PriceMatrix copied = created.get(0);
        assertTrue(copied instanceof PaymentSchemeDiscount);
        assertSame(copy, copied.getPaymentScheme());
        assertEquals(PaymentMethod.Cash, copied.getPaymentMethod());
        assertEquals(1000.0, copied.getFromPrice(), 0.0001);
        assertEquals(3000.0, copied.getToPrice(), 0.0001);
        assertEquals(2.0, copied.getDiscountPercent(), 0.0001);
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
