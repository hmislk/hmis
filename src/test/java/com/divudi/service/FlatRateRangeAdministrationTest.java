package com.divudi.service;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.PaymentSchemeDiscountFacade;
import com.divudi.core.facade.PaymentSchemeFacade;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Issue #26592: what the Discount Scheme page may save and retire for the flat
 * rate ranges of a scheme.
 */
class FlatRateRangeAdministrationTest {

    /**
     * The writes in the order they happened.
     */
    private final List<String> writes = new ArrayList<>();

    private class RangeFacade extends PaymentSchemeDiscountFacade {

        final List<PaymentSchemeDiscount> rows = new ArrayList<>();

        boolean readFails;

        @Override
        public List<PaymentSchemeDiscount> findByJpqlWithRangeStrict(String jpql, Map<String, Object> parameters,
                int startPosition, int maxResults) {
            if (readFails) {
                throw new IllegalStateException("read failed");
            }
            return findByJpql(jpql, parameters);
        }

        @Override
        public List<PaymentSchemeDiscount> findByJpql(String jpql, Map<String, Object> parameters) {
            Object method = parameters.get("method");
            return rows.stream()
                    .filter(r -> !r.isRetired())
                    .filter(r -> method == null || r.getPaymentMethod() == method)
                    .collect(Collectors.toList());
        }

        @Override
        public void create(PaymentSchemeDiscount entity) {
            writes.add("create range");
            entity.setId(100L + rows.size());
            rows.add(entity);
        }

        @Override
        public void edit(PaymentSchemeDiscount entity) {
            writes.add("edit range " + entity.getId());
        }
    }

    private class SchemeFacade extends PaymentSchemeFacade {

        PaymentScheme stored;
        int locks;

        @Override
        public PaymentScheme findWithLock(Object id) {
            locks++;
            return stored;
        }

        @Override
        public void edit(PaymentScheme entity) {
            writes.add("edit scheme");
        }
    }

    private final RangeFacade ranges = new RangeFacade();
    private final SchemeFacade schemes = new SchemeFacade();
    private final FlatRateDiscountService service = new FlatRateDiscountService();
    private final WebUser user = new WebUser();

    @BeforeEach
    void setUp() {
        service.paymentSchemeDiscountFacade = ranges;
        service.paymentSchemeFacade = schemes;
        schemes.stored = scheme(true);
        saved(1L, PaymentMethod.Cash, 1000, 3000, 2);
        saved(2L, PaymentMethod.Cash, 3000, 5000, 3);
        saved(3L, PaymentMethod.Card, 0, 0, 1);
    }

    private static PaymentScheme scheme(boolean flatRate) {
        PaymentScheme s = new PaymentScheme();
        s.setId(1L);
        s.setFlatRate(flatRate);
        return s;
    }

    private PaymentSchemeDiscount saved(Long id, PaymentMethod method, double from, double to, double percent) {
        PaymentSchemeDiscount r = new PaymentSchemeDiscount();
        r.setId(id);
        r.setPaymentMethod(method);
        r.setFromPrice(from);
        r.setToPrice(to);
        r.setDiscountPercent(percent);
        ranges.rows.add(r);
        return r;
    }

    private String save(Long rangeId, PaymentMethod method, Double from, Double to, Double percent) {
        return service.saveFlatRateRange(scheme(true), method, rangeId, from, to, percent, user);
    }

    @Test
    void valuesThatCanBeSaved() {
        assertNull(FlatRateDiscountService.rangeInputError(PaymentMethod.Cash, 0.0, 1000.0, 0.0));
        assertNull(FlatRateDiscountService.rangeInputError(PaymentMethod.Cash, 5000.0, null, 100.0));
    }

    @Test
    void invalidValuesAreRefused() {
        PaymentMethod cash = PaymentMethod.Cash;
        assertNotNull(FlatRateDiscountService.rangeInputError(null, 0.0, 1000.0, 2.0));
        assertNotNull(FlatRateDiscountService.rangeInputError(cash, null, 1000.0, 2.0));
        assertNotNull(FlatRateDiscountService.rangeInputError(cash, -0.01, 1000.0, 2.0));
        assertNotNull(FlatRateDiscountService.rangeInputError(cash, 1000.0, 1000.0, 2.0));
        assertNotNull(FlatRateDiscountService.rangeInputError(cash, 1000.0, 999.0, 2.0));
        assertNotNull(FlatRateDiscountService.rangeInputError(cash, 0.0, 0.0, 2.0));
        assertNotNull(FlatRateDiscountService.rangeInputError(cash, 0.0, 1000.0, null));
        assertNotNull(FlatRateDiscountService.rangeInputError(cash, 0.0, 1000.0, -0.01));
        assertNotNull(FlatRateDiscountService.rangeInputError(cash, 0.0, 1000.0, 100.01));
    }

    @Test
    void anInvalidRangeSavesNothing() {
        assertNotNull(save(null, PaymentMethod.Cash, 0.0, 1000.0, 101.0));
        assertTrue(writes.isEmpty());
    }

    @Test
    void aNewRangeIsCreated() {
        assertNull(save(null, PaymentMethod.Cash, 5000.0, null, 4.0));
        assertEquals("[create range]", writes.toString());
        PaymentSchemeDiscount added = ranges.rows.get(3);
        assertSame(schemes.stored, added.getPaymentScheme());
        assertEquals(PaymentMethod.Cash, added.getPaymentMethod());
        assertEquals(5000.0, added.getFromPrice(), 0.0001);
        assertEquals(FlatRateDiscountService.NO_UPPER_LIMIT, added.getToPrice(), 0.0001);
        assertEquals(4.0, added.getDiscountPercent(), 0.0001);
        assertSame(user, added.getCreater());
        assertNotNull(added.getCreatedAt());
        assertNull(added.getDepartment());
        assertNull(added.getCategory());
        assertNull(added.getItem());
    }

    @Test
    void anOverlappingRangeSavesNothing() {
        String message = save(null, PaymentMethod.Cash, 2000.0, 4000.0, 5.0);
        assertTrue(message.contains("overlaps"), message);
        assertTrue(writes.isEmpty());
    }

    @Test
    void theSameLimitsForAnotherPaymentMethodAreNotAnOverlap() {
        assertNull(save(null, PaymentMethod.Slip, 1000.0, 3000.0, 2.0));
    }

    @Test
    void aSavedRangeIsChanged() {
        assertNull(save(1L, PaymentMethod.Cash, 500.0, 3000.0, 2.5));
        assertEquals("[edit range 1]", writes.toString());
        assertEquals(500.0, ranges.rows.get(0).getFromPrice(), 0.0001);
        assertEquals(2.5, ranges.rows.get(0).getDiscountPercent(), 0.0001);
    }

    @Test
    void aChangeThatOverlapsLeavesTheRangeAsItWas() {
        assertNotNull(save(1L, PaymentMethod.Cash, 1000.0, 3500.0, 9.0));
        assertTrue(writes.isEmpty());
        assertEquals(3000.0, ranges.rows.get(0).getToPrice(), 0.0001);
        assertEquals(2.0, ranges.rows.get(0).getDiscountPercent(), 0.0001);
    }

    @Test
    void aRangeThatIsNotOfTheSchemeIsNotChanged() {
        assertNotNull(save(99L, PaymentMethod.Cash, 6000.0, 7000.0, 2.0));
        assertTrue(writes.isEmpty());
    }

    @Test
    void noRangeForASchemeSavedWithoutTheTick() {
        schemes.stored = scheme(false);
        assertNotNull(save(null, PaymentMethod.Cash, 6000.0, 7000.0, 2.0));
        assertTrue(writes.isEmpty());
    }

    @Test
    void oneRangeIsRetired() {
        assertNull(service.retireFlatRateRange(scheme(true), 2L, user));
        PaymentSchemeDiscount removed = ranges.rows.get(1);
        assertTrue(removed.isRetired());
        assertSame(user, removed.getRetirer());
        assertNotNull(removed.getRetiredAt());
        assertFalse(ranges.rows.get(0).isRetired());
        assertNotNull(service.retireFlatRateRange(scheme(true), 2L, user));
    }

    @Test
    void removingARangeTakesTheSameLockAsASave() {
        assertNull(service.retireFlatRateRange(scheme(true), 2L, user));
        assertEquals(1, schemes.locks);
    }

    // A failed query must not look like "no ranges" to a write.
    @Test
    void aFailedReadStopsEveryWrite() {
        ranges.readFails = true;
        assertThrows(IllegalStateException.class, () -> save(null, PaymentMethod.Cash, 2000.0, 4000.0, 5.0));
        assertThrows(IllegalStateException.class, () -> service.retireFlatRateRange(scheme(true), 2L, user));
        assertThrows(IllegalStateException.class, () -> service.updateScheme(scheme(false), user));
        assertTrue(writes.isEmpty());
    }

    @Test
    void allRangesAreListedByPaymentMethodAndLimit() {
        List<Long> ids = service.fetchAllFlatRateRanges(scheme(true)).stream()
                .map(PaymentSchemeDiscount::getId).collect(Collectors.toList());
        assertEquals("[1, 2, 3]", ids.toString());
    }

    @Test
    void removingTheTickRetiresEveryRangeBeforeTheSchemeIsSaved() {
        assertEquals(3, service.updateScheme(scheme(false), user));
        assertTrue(ranges.rows.stream().allMatch(PaymentSchemeDiscount::isRetired));
        assertEquals("[edit range 1, edit range 2, edit range 3, edit scheme]", writes.toString());
    }

    @Test
    void aSchemeThatKeepsTheTickKeepsItsRanges() {
        assertEquals(0, service.updateScheme(scheme(true), user));
        assertEquals("[edit scheme]", writes.toString());
    }

    @Test
    void aSchemeThatWasNeverTickedKeepsItsRates() {
        schemes.stored = scheme(false);
        assertEquals(0, service.updateScheme(scheme(false), user));
        assertEquals("[edit scheme]", writes.toString());
    }
}
