package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dto.BillItemData;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Fee;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.facade.PaymentSchemeDiscountFacade;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Issue #26591: when a discount scheme uses its flat rate, which range of the
 * bill total gives the rate, and which lines get it.
 */
class FlatRateDiscountServiceTest {

    private static class FixedOption extends ConfigOptionApplicationController {

        boolean enabled = true;
        boolean rangeByDiscountableTotal;
        final List<String> keysRead = new ArrayList<>();

        @Override
        public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
            keysRead.add(key);
            assertFalse(defaultValue);
            return FlatRateDiscountService.RANGE_BY_DISCOUNTABLE_TOTAL_KEY.equals(key)
                    ? rangeByDiscountableTotal : enabled;
        }
    }

    private static class RateFacade extends PaymentSchemeDiscountFacade {

        final List<PaymentSchemeDiscount> cashRanges = new ArrayList<>();
        final List<String> queries = new ArrayList<>();

        @Override
        public List<PaymentSchemeDiscount> findByJpql(String jpql, Map<String, Object> parameters) {
            queries.add(jpql);
            return parameters.get("method") == PaymentMethod.Cash ? cashRanges : new ArrayList<>();
        }

        @Override
        public List<PaymentSchemeDiscount> findByJpqlWithRangeStrict(String jpql, Map<String, Object> parameters,
                int startPosition, int maxResults) {
            return findByJpql(jpql, parameters);
        }
    }

    private final FixedOption option = new FixedOption();
    private final RateFacade facade = new RateFacade();
    private final FlatRateDiscountService service = new FlatRateDiscountService();

    private final PaymentSchemeDiscount two = range(1000, 3000, 2);
    private final PaymentSchemeDiscount three = range(3000, 5000, 3);
    private final PaymentSchemeDiscount four = range(5000, 0, 4);

    @BeforeEach
    void setUp() {
        service.configOptionApplicationController = option;
        service.paymentSchemeDiscountFacade = facade;
        // Saved in no particular order.
        facade.cashRanges.addAll(Arrays.asList(three, four, two));
    }

    private static PaymentSchemeDiscount range(double from, double to, double percent) {
        PaymentSchemeDiscount r = new PaymentSchemeDiscount();
        r.setFromPrice(from);
        r.setToPrice(to);
        r.setDiscountPercent(percent);
        return r;
    }

    private static PaymentScheme scheme(boolean flatRate) {
        PaymentScheme s = new PaymentScheme();
        s.setId(1L);
        s.setFlatRate(flatRate);
        return s;
    }

    private PaymentSchemeDiscount cashRangeOf(double gross) {
        return service.fetchFlatRate(scheme(true), PaymentMethod.Cash, gross);
    }

    private static BillItem line(double rate, double qty, boolean discountAllowed) {
        Item item = new Amp();
        item.setDiscountAllowed(discountAllowed);
        BillItem bi = new BillItem();
        bi.setItem(item);
        bi.setQty(qty);
        bi.setRate(rate);
        bi.setGrossValue(rate * qty);
        bi.setNetValue(rate * qty);
        return bi;
    }

    private static BillFee fee(double gross, FeeType type) {
        Fee f = new Fee();
        f.setFeeType(type);
        BillFee bf = new BillFee();
        bf.setFee(f);
        bf.setFeeGrossValue(gross);
        bf.setFeeValue(gross);
        return bf;
    }

    @Test
    void newSchemeIsNotFlatRate() {
        assertFalse(new PaymentScheme().isFlatRate());
    }

    @Test
    void appliedOnlyWhenOptionOnAndSchemeTicked() {
        assertTrue(service.isFlatRateApplied(scheme(true)));
        assertFalse(service.isFlatRateApplied(scheme(false)));
        option.enabled = false;
        assertFalse(service.isFlatRateApplied(scheme(true)));
        assertTrue(option.keysRead.contains("Discount Schemes - Flat Rate Enabled"));
    }

    @Test
    void notAppliedWithoutASavedScheme() {
        assertFalse(service.isFlatRateApplied(null));
        PaymentScheme unsaved = new PaymentScheme();
        unsaved.setFlatRate(true);
        assertFalse(service.isFlatRateApplied(unsaved));
    }

    @Test
    void lookupExcludesEveryNarrowerRateRow() {
        service.fetchFlatRateRanges(scheme(true), PaymentMethod.Cash);
        String jpql = facade.queries.get(0);
        for (String field : new String[]{"membershipScheme", "department", "toInstitution", "institution",
            "creditCompany", "category", "item"}) {
            assertTrue(jpql.contains("i." + field + " is null"), field);
        }
        assertTrue(jpql.contains("i.retired=false"));
        assertTrue(jpql.contains("i.paymentScheme=:scheme"));
        assertTrue(jpql.contains("i.paymentMethod=:method"));
    }

    @Test
    void noLookupWithoutSchemeOrPaymentMethod() {
        assertTrue(service.fetchFlatRateRanges(null, PaymentMethod.Cash).isEmpty());
        assertTrue(service.fetchFlatRateRanges(scheme(true), null).isEmpty());
        assertTrue(facade.queries.isEmpty());
    }

    @Test
    void theGrossTotalPicksTheRange() {
        assertNull(cashRangeOf(0));
        assertNull(cashRangeOf(1000));
        assertSame(two, cashRangeOf(1000.01));
        assertSame(two, cashRangeOf(1001));
        assertSame(two, cashRangeOf(3000));
        assertSame(three, cashRangeOf(3000.50));
        assertSame(three, cashRangeOf(5000));
        assertSame(four, cashRangeOf(5000.01));
        assertSame(four, cashRangeOf(6000));
        assertSame(four, cashRangeOf(1000000));
    }

    @Test
    void totalThatNoRangeCoversGetsNothing() {
        List<PaymentSchemeDiscount> ranges = Arrays.asList(range(1000, 2000, 2), range(4000, 5000, 3));
        assertNull(FlatRateDiscountService.selectRange(ranges, 999));
        assertNull(FlatRateDiscountService.selectRange(ranges, 3000));
        assertNull(FlatRateDiscountService.selectRange(ranges, 5001));
    }

    @Test
    void overlappingRangeWithTheHigherLowerLimitWins() {
        PaymentSchemeDiscount wide = range(0, 5000, 1);
        PaymentSchemeDiscount narrow = range(1000, 2000, 2);
        List<PaymentSchemeDiscount> ranges = Arrays.asList(wide, narrow);
        assertSame(narrow, FlatRateDiscountService.selectRange(ranges, 1500));
        assertSame(wide, FlatRateDiscountService.selectRange(ranges, 3000));
    }

    private PaymentSchemeDiscount overlapOf(double from, double to, Long excludedId) {
        return service.findOverlappingRange(scheme(true), PaymentMethod.Cash, from, to, excludedId);
    }

    @Test
    void rangesThatShareOnlyALimitDoNotOverlap() {
        assertNull(overlapOf(0, 1000, null));
    }

    @Test
    void overlappingRangeIsFound() {
        assertSame(two, overlapOf(500, 1500, null));
        assertSame(four, overlapOf(9000, 0, null));
        assertSame(two, overlapOf(0, 0, null));
    }

    @Test
    void theRangeBeingChangedIsNotAnOverlap() {
        two.setId(2L);
        assertNull(overlapOf(1000, 3000, 2L));
        assertSame(three, overlapOf(1000, 3500, 2L));
    }

    @Test
    void validRangeHasAnUpperLimitAboveTheLowerOrNone() {
        assertTrue(FlatRateDiscountService.isValidRange(0, 1000));
        assertTrue(FlatRateDiscountService.isValidRange(5000, FlatRateDiscountService.NO_UPPER_LIMIT));
        assertFalse(FlatRateDiscountService.isValidRange(1000, 1000));
        assertFalse(FlatRateDiscountService.isValidRange(2000, 1000));
        assertFalse(FlatRateDiscountService.isValidRange(-1, 1000));
    }

    @Test
    void methodWithoutRangesGetsNoDiscount() {
        assertNull(service.fetchFlatRate(scheme(true), PaymentMethod.Card, 4000));
    }

    @Test
    void retailLinesGetTheRateOfTheBillTotalAndNonDiscountableLinesGetNone() {
        BillItem a = line(100, 20, true);
        BillItem b = line(1000, 2, false);
        service.applyToRetailLines(Arrays.asList(a, b), scheme(true), PaymentMethod.Cash);
        assertEquals(60.0, a.getDiscount(), 0.0001);
        assertEquals(3.0, a.getDiscountRate(), 0.0001);
        assertEquals(1940.0, a.getNetValue(), 0.0001);
        assertSame(three, a.getPriceMatrix());
        assertEquals(0.0, b.getDiscount(), 0.0001);
        assertEquals(2000.0, b.getNetValue(), 0.0001);
        assertNull(b.getPriceMatrix());
    }

    @Test
    void theIssueExampleDiscountsOnlyTheDiscountablePartAtTheWholeBillRate() {
        BillItem discountable = line(2500, 1, true);
        BillItem other = line(1500, 1, false);
        service.applyToRetailLines(Arrays.asList(discountable, other), scheme(true), PaymentMethod.Cash);
        assertEquals(75.0, discountable.getDiscount() + other.getDiscount(), 0.0001);
    }

    @Test
    void retailRateChangesWhenTheBillChanges() {
        BillItem a = line(100, 20, true);
        BillItem b = line(1000, 2, true);
        service.applyToRetailLines(Arrays.asList(a, b), scheme(true), PaymentMethod.Cash);
        assertEquals(60.0, a.getDiscount(), 0.0001);
        b.setRetired(true);
        service.applyToRetailLines(Arrays.asList(a, b), scheme(true), PaymentMethod.Cash);
        assertEquals(40.0, a.getDiscount(), 0.0001);
    }

    @Test
    void nativeLineDataKeepsItsNegativeSign() {
        BillItemData a = lineData(1L, 4000);
        BillItemData b = lineData(2L, 2000);
        service.applyToRetailLineData(Arrays.asList(a, b), scheme(true), PaymentMethod.Cash, d -> d.getItemId() == 1L);
        assertEquals(4.0, a.getDiscountPercent(), 0.0001);
        assertEquals(160.0, a.getDiscountValue(), 0.0001);
        assertEquals(-3840.0, a.getNetValue(), 0.0001);
        assertEquals(0.0, b.getDiscountValue(), 0.0001);
        assertEquals(-2000.0, b.getNetValue(), 0.0001);
    }

    // Ranges: above 3000 up to 5000 is 3%, above 5000 is 4%. 4000 discountable and 2000 not discountable.

    @Test
    void optionOffPicksTheRangeByTheWholeBill() {
        BillItem discountable = line(4000, 1, true);
        BillItem other = line(2000, 1, false);
        service.applyToRetailLines(Arrays.asList(discountable, other), scheme(true), PaymentMethod.Cash);
        assertEquals(160.0, discountable.getDiscount(), 0.0001);
        assertEquals(0.0, other.getDiscount(), 0.0001);
    }

    @Test
    void optionOnPicksTheRangeByTheDiscountableLinesOnly() {
        option.rangeByDiscountableTotal = true;
        BillItem discountable = line(4000, 1, true);
        BillItem other = line(2000, 1, false);
        service.applyToRetailLines(Arrays.asList(discountable, other), scheme(true), PaymentMethod.Cash);
        assertEquals(120.0, discountable.getDiscount(), 0.0001);
        assertEquals(3880.0, discountable.getNetValue(), 0.0001);
        assertEquals(0.0, other.getDiscount(), 0.0001);
        assertEquals(2000.0, other.getNetValue(), 0.0001);
    }

    @Test
    void optionOnGivesNoDiscountWhenTheDiscountableTotalIsBelowEveryRange() {
        option.rangeByDiscountableTotal = true;
        BillItem discountable = line(1000, 1, true);
        BillItem other = line(9000, 1, false);
        service.applyToRetailLines(Arrays.asList(discountable, other), scheme(true), PaymentMethod.Cash);
        assertEquals(0.0, discountable.getDiscount(), 0.0001);
        assertNull(discountable.getPriceMatrix());
    }

    @Test
    void optionOnPicksTheRangeOfNativeLineDataByTheDiscountableLinesOnly() {
        option.rangeByDiscountableTotal = true;
        BillItemData a = lineData(1L, 4000);
        BillItemData b = lineData(2L, 2000);
        service.applyToRetailLineData(Arrays.asList(a, b), scheme(true), PaymentMethod.Cash, d -> d.getItemId() == 1L);
        assertEquals(3.0, a.getDiscountPercent(), 0.0001);
        assertEquals(120.0, a.getDiscountValue(), 0.0001);
        assertEquals(-3880.0, a.getNetValue(), 0.0001);
        assertEquals(0.0, b.getDiscountValue(), 0.0001);
    }

    private static BillItemData lineData(Long itemId, double gross) {
        BillItemData d = new BillItemData();
        d.setItemId(itemId);
        d.setQty(1);
        d.setRate(gross);
        d.setGrossValue(-gross);
        d.setNetValue(-gross);
        return d;
    }

    @Test
    void billedFeeKeepsItsGrossAndGetsTheRate() {
        BillFee bf = fee(500, FeeType.OwnInstitution);
        FlatRateDiscountService.applyToBilledFee(bf, true, two);
        assertEquals(500.0, bf.getFeeGrossValue(), 0.0001);
        assertEquals(10.0, bf.getFeeDiscount(), 0.0001);
        assertEquals(490.0, bf.getFeeValue(), 0.0001);
    }

    @Test
    void billedFeeLosesAnOldDiscountWhenThereIsNoRate() {
        BillFee bf = fee(500, FeeType.OwnInstitution);
        FlatRateDiscountService.applyToBilledFee(bf, true, two);
        FlatRateDiscountService.applyToBilledFee(bf, true, null);
        assertEquals(0.0, bf.getFeeDiscount(), 0.0001);
        assertEquals(500.0, bf.getFeeValue(), 0.0001);
        assertNull(bf.getPriceMatrix());
    }

    @Test
    void billedDoctorFeeAndNonDiscountableFeeGetNoDiscount() {
        BillFee doctor = fee(500, FeeType.Staff);
        FlatRateDiscountService.applyToBilledFee(doctor, true, two);
        assertEquals(500.0, doctor.getFeeValue(), 0.0001);
        BillFee notAllowed = fee(300, FeeType.OwnInstitution);
        FlatRateDiscountService.applyToBilledFee(notAllowed, false, two);
        assertEquals(300.0, notAllowed.getFeeValue(), 0.0001);
        assertEquals(0.0, notAllowed.getFeeDiscount(), 0.0001);
    }
}
