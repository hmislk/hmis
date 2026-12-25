package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dto.BillItemData;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.PaymentSchemeDiscountFacade;
import com.divudi.core.facade.PaymentSchemeFacade;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.inject.Inject;

/**
 * Flat rate discount schemes (#26591). The discount rate of such a scheme depends
 * on a total of the bill and not on the item or the item category. That total is
 * the gross of the whole bill, or, with the option
 * {@link #RANGE_BY_DISCOUNTABLE_TOTAL_KEY}, the gross of the discountable items
 * only (#27138).
 * One range gives one percentage to every discountable item (not a progressive
 * scale).
 *
 * Each range is a {@link PaymentSchemeDiscount} row that has only the scheme, the
 * payment method, the limits and the percentage: no bill type, department, site,
 * institution, credit company, category or item. A range covers a gross total
 * above {@code fromPrice}, up to and including {@code toPrice}. A range with no
 * upper limit is stored with {@code toPrice} 0, the default of the column; null
 * is read the same way. So 1000-3000 and 3000-5000 follow each other without a
 * gap, and a total that no range covers gets no discount.
 *
 * Billing screens and the discount rate administration use this one service, so
 * they agree on which rows are the ranges. The API (#26593) must use it too.
 */
@Stateless
public class FlatRateDiscountService {

    public static final String FLAT_RATE_ENABLED_KEY = "Discount Schemes - Flat Rate Enabled";

    public static final String RANGE_BY_DISCOUNTABLE_TOTAL_KEY
            = "Discount Schemes - Flat Rate Range by Discountable Items Total";

    /**
     * The stored {@code toPrice} of a range that has no upper limit.
     */
    public static final double NO_UPPER_LIMIT = 0.0;

    private static final String FLAT_RATE_ROWS_JPQL = "select i from PaymentSchemeDiscount i"
            + " where i.retired=false"
            + " and i.paymentScheme=:scheme"
            + " and i.billType is null"
            + " and i.membershipScheme is null"
            + " and i.department is null"
            + " and i.toInstitution is null"
            + " and i.institution is null"
            + " and i.creditCompany is null"
            + " and i.category is null"
            + " and i.item is null";

    static final String FLAT_RATE_JPQL = FLAT_RATE_ROWS_JPQL + " and i.paymentMethod=:method";

    static final String ALL_FLAT_RATE_JPQL = FLAT_RATE_ROWS_JPQL + " and i.paymentMethod is not null";

    // Far above the number of ranges that one scheme can have.
    private static final int WRITE_GUARD_READ_LIMIT = 10000;

    private static final String UNTICKED_COMMENT = "Flat Rate tick removed from the discount scheme";

    /**
     * Condition for a lookup that asks only for "no department" on a scheme
     * ticked Flat Rate (channelling): it keeps the rows that have some other
     * target and so drops the flat rate ranges. It is the opposite of the
     * target conditions of {@link #FLAT_RATE_ROWS_JPQL}; change both together.
     */
    public static final String NOT_A_FLAT_RATE_RANGE_JPQL = " and (i.billType is not null"
            + " or i.membershipScheme is not null"
            + " or i.toInstitution is not null"
            + " or i.institution is not null"
            + " or i.creditCompany is not null"
            + " or i.category is not null"
            + " or i.item is not null)";

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    @EJB
    PaymentSchemeDiscountFacade paymentSchemeDiscountFacade;

    @EJB
    PaymentSchemeFacade paymentSchemeFacade;

    /**
     * True when the scheme discounts by its flat rate ranges: the application
     * option is on and the scheme is ticked Flat Rate. When false, the item,
     * category, department and credit company rates apply.
     */
    public boolean isFlatRateApplied(PaymentScheme scheme) {
        if (scheme == null || scheme.getId() == null) {
            return false;
        }
        return configOptionApplicationController.getBooleanValueByKey(FLAT_RATE_ENABLED_KEY, false)
                && scheme.isFlatRate();
    }

    /**
     * True when only the gross of the discountable items picks the range. False,
     * the default, when the gross of the whole bill picks it.
     */
    public boolean isRangeByDiscountableTotal() {
        return configOptionApplicationController.getBooleanValueByKey(RANGE_BY_DISCOUNTABLE_TOTAL_KEY, false);
    }

    /**
     * The saved ranges of the scheme for the payment method, lowest range first.
     * This does not check the option or the Flat Rate flag, so that the ranges
     * can also be looked up before they are saved or changed.
     */
    public List<PaymentSchemeDiscount> fetchFlatRateRanges(PaymentScheme scheme, PaymentMethod paymentMethod) {
        if (scheme == null || scheme.getId() == null || paymentMethod == null) {
            return new ArrayList<>();
        }
        // A failed read gives no ranges, so that a bill can still be settled.
        return lowestFirst(paymentSchemeDiscountFacade.findByJpql(FLAT_RATE_JPQL, rangeParameters(scheme, paymentMethod)));
    }

    private static Map<String, Object> rangeParameters(PaymentScheme scheme, PaymentMethod paymentMethod) {
        Map<String, Object> params = new HashMap<>();
        params.put("scheme", scheme);
        if (paymentMethod != null) {
            params.put("method", paymentMethod);
        }
        return params;
    }

    private static List<PaymentSchemeDiscount> lowestFirst(List<PaymentSchemeDiscount> found) {
        List<PaymentSchemeDiscount> ranges = new ArrayList<>();
        if (found != null) {
            ranges.addAll(found);
        }
        ranges.sort(Comparator.<PaymentSchemeDiscount>comparingDouble(FlatRateDiscountService::lowerLimit)
                .thenComparing(PaymentSchemeDiscount::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        return ranges;
    }

    // The read before a write. A failed query must stop the write: it must not look like "no ranges".
    private List<PaymentSchemeDiscount> readRangesForWrite(String jpql, Map<String, Object> params) {
        return paymentSchemeDiscountFacade.findByJpqlWithRangeStrict(jpql, params, 0, WRITE_GUARD_READ_LIMIT);
    }

    /**
     * The range that gives the rate of a bill, or null when the bill gets no
     * discount.
     *
     * @param rangeTotal gross of every line of the bill, or of the lines of
     * discountable items only when {@link #isRangeByDiscountableTotal()}
     */
    public PaymentSchemeDiscount fetchFlatRate(PaymentScheme scheme, PaymentMethod paymentMethod,
            double rangeTotal) {
        return selectRange(fetchFlatRateRanges(scheme, paymentMethod), rangeTotal);
    }

    /**
     * The range that covers the gross total: above its lower limit, up to and
     * including its upper limit. Null when no range covers it. Saved ranges
     * should not overlap; if they do, the one with the higher lower limit wins.
     *
     * @param ranges lowest range first
     */
    static PaymentSchemeDiscount selectRange(List<PaymentSchemeDiscount> ranges, double grossTotal) {
        double gross = BigDecimal.valueOf(Math.abs(grossTotal)).setScale(2, RoundingMode.HALF_UP).doubleValue();
        PaymentSchemeDiscount covering = null;
        for (PaymentSchemeDiscount range : ranges) {
            if (gross > lowerLimit(range) && gross <= upperLimit(range.getToPrice())) {
                covering = range;
            }
        }
        return covering;
    }

    /**
     * True when the limits can be saved as a range: a lower limit of zero or
     * more, and an upper limit above it or {@link #NO_UPPER_LIMIT}.
     */
    public static boolean isValidRange(double fromPrice, double toPrice) {
        return fromPrice >= 0 && (toPrice == NO_UPPER_LIMIT || toPrice > fromPrice);
    }

    /**
     * The first saved range of the scheme and payment method that covers some
     * gross total the new limits would also cover, or null when the new range
     * overlaps none. Used before a range is saved or changed.
     *
     * @param toPrice upper limit, {@link #NO_UPPER_LIMIT} for none
     * @param excludedId id of the range that is being changed, or null for a
     * new range
     */
    public PaymentSchemeDiscount findOverlappingRange(PaymentScheme scheme, PaymentMethod paymentMethod,
            double fromPrice, double toPrice, Long excludedId) {
        if (scheme == null || scheme.getId() == null || paymentMethod == null) {
            return null;
        }
        for (PaymentSchemeDiscount range : lowestFirst(readRangesForWrite(FLAT_RATE_JPQL,
                rangeParameters(scheme, paymentMethod)))) {
            if (excludedId != null && excludedId.equals(range.getId())) {
                continue;
            }
            if (Math.max(fromPrice, lowerLimit(range)) < Math.min(upperLimit(toPrice), upperLimit(range.getToPrice()))) {
                return range;
            }
        }
        return null;
    }

    /**
     * The saved ranges of the scheme for every payment method, ordered by
     * payment method and then lowest range first.
     */
    public List<PaymentSchemeDiscount> fetchAllFlatRateRanges(PaymentScheme scheme) {
        if (scheme == null || scheme.getId() == null) {
            return new ArrayList<>();
        }
        return byPaymentMethod(paymentSchemeDiscountFacade.findByJpql(ALL_FLAT_RATE_JPQL, rangeParameters(scheme, null)));
    }

    private List<PaymentSchemeDiscount> readAllRangesForWrite(PaymentScheme scheme) {
        if (scheme == null || scheme.getId() == null) {
            return new ArrayList<>();
        }
        return byPaymentMethod(readRangesForWrite(ALL_FLAT_RATE_JPQL, rangeParameters(scheme, null)));
    }

    private static List<PaymentSchemeDiscount> byPaymentMethod(List<PaymentSchemeDiscount> found) {
        List<PaymentSchemeDiscount> ranges = new ArrayList<>();
        if (found != null) {
            ranges.addAll(found);
        }
        ranges.sort(Comparator.<PaymentSchemeDiscount, PaymentMethod>comparing(PaymentSchemeDiscount::getPaymentMethod,
                Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingDouble(FlatRateDiscountService::lowerLimit)
                .thenComparing(PaymentSchemeDiscount::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        return ranges;
    }

    /**
     * Why the values of a range cannot be saved, or null when they can. This
     * does not look at the saved ranges.
     *
     * @param toPrice upper limit, null for none
     */
    public static String rangeInputError(PaymentMethod paymentMethod, Double fromPrice, Double toPrice,
            Double percent) {
        if (paymentMethod == null) {
            return "Please select a Payment Method.";
        }
        if (fromPrice == null) {
            return "Please enter the From amount.";
        }
        if (fromPrice < 0) {
            return "The From amount cannot be below 0.";
        }
        if (toPrice != null && !(toPrice > fromPrice)) {
            return "The To amount must be above the From amount. Leave it empty for no upper limit.";
        }
        if (percent == null) {
            return "Please enter the discount percentage.";
        }
        if (!(percent >= 0 && percent <= 100)) {
            return "The discount percentage must be from 0 to 100.";
        }
        return null;
    }

    /**
     * Adds a range to a scheme saved with the Flat Rate tick, or changes one of
     * its ranges. Nothing is saved when a message is returned.
     *
     * @param rangeId id of the range to change, or null for a new range
     * @param toPrice upper limit, null for none
     * @return why the range was not saved, or null when it was saved
     */
    public String saveFlatRateRange(PaymentScheme scheme, PaymentMethod paymentMethod, Long rangeId,
            Double fromPrice, Double toPrice, Double percent, WebUser user) {
        String error = rangeInputError(paymentMethod, fromPrice, toPrice, percent);
        if (error != null) {
            return error;
        }
        // The lock makes two users who save ranges of one scheme take turns,
        // so that both cannot pass the overlap check.
        PaymentScheme stored = scheme == null || scheme.getId() == null
                ? null : paymentSchemeFacade.findWithLock(scheme.getId());
        if (stored == null || stored.isRetired() || !stored.isFlatRate()) {
            return "Save the Discount Scheme with Flat Rate ticked before you add ranges.";
        }
        PaymentSchemeDiscount range = null;
        if (rangeId != null) {
            range = findRange(stored, rangeId);
            if (range == null) {
                return "The range was not found. Select the Discount Scheme again.";
            }
        }
        double upper = toPrice == null ? NO_UPPER_LIMIT : toPrice;
        PaymentSchemeDiscount overlap = findOverlappingRange(stored, paymentMethod, fromPrice, upper, rangeId);
        if (overlap != null) {
            return "This range overlaps the saved range " + describe(overlap) + ". Nothing was saved.";
        }
        boolean isNew = range == null;
        if (isNew) {
            range = new PaymentSchemeDiscount();
            range.setPaymentScheme(stored);
            range.setCreater(user);
            range.setCreatedAt(new Date());
        }
        range.setPaymentMethod(paymentMethod);
        range.setFromPrice(fromPrice);
        range.setToPrice(upper);
        range.setDiscountPercent(percent);
        if (isNew) {
            paymentSchemeDiscountFacade.create(range);
        } else {
            paymentSchemeDiscountFacade.edit(range);
        }
        return null;
    }

    /**
     * Retires one range of the scheme.
     *
     * @return why nothing was removed, or null when the range was retired
     */
    public String retireFlatRateRange(PaymentScheme scheme, Long rangeId, WebUser user) {
        // The same lock as for a save, so that an edit of this range cannot put it back.
        if (scheme != null && scheme.getId() != null) {
            paymentSchemeFacade.findWithLock(scheme.getId());
        }
        PaymentSchemeDiscount range = rangeId == null ? null : findRange(scheme, rangeId);
        if (range == null) {
            return "The range was not found. Select the Discount Scheme again.";
        }
        retire(range, user, null);
        return null;
    }

    /**
     * Saves the changes of an existing scheme. When this removes the Flat Rate
     * tick, the ranges of the scheme are retired in the same transaction:
     * channelling would otherwise read them as ordinary rates.
     *
     * @return the number of ranges retired
     */
    public int updateScheme(PaymentScheme scheme, WebUser user) {
        PaymentScheme stored = paymentSchemeFacade.findWithLock(scheme.getId());
        boolean tickRemoved = stored != null && stored.isFlatRate() && !scheme.isFlatRate();
        int retired = 0;
        if (tickRemoved) {
            for (PaymentSchemeDiscount range : readAllRangesForWrite(scheme)) {
                retire(range, user, UNTICKED_COMMENT);
                retired++;
            }
        }
        paymentSchemeFacade.edit(scheme);
        return retired;
    }

    private PaymentSchemeDiscount findRange(PaymentScheme scheme, Long rangeId) {
        for (PaymentSchemeDiscount range : readAllRangesForWrite(scheme)) {
            if (rangeId.equals(range.getId())) {
                return range;
            }
        }
        return null;
    }

    private void retire(PaymentSchemeDiscount range, WebUser user, String comment) {
        range.setRetired(true);
        range.setRetirer(user);
        range.setRetiredAt(new Date());
        range.setRetireComments(comment);
        paymentSchemeDiscountFacade.edit(range);
    }

    private static String describe(PaymentSchemeDiscount range) {
        DecimalFormat amount = new DecimalFormat("#,##0.00");
        double upper = upperLimit(range.getToPrice());
        return "from " + amount.format(lowerLimit(range))
                + (upper == Double.MAX_VALUE ? " with no upper limit" : " to " + amount.format(upper))
                + " (" + amount.format(range.getDiscountPercent()) + "%)";
    }

    private static double lowerLimit(PaymentSchemeDiscount range) {
        return range.getFromPrice() == null ? 0.0 : range.getFromPrice();
    }

    private static double upperLimit(Double toPrice) {
        return toPrice == null || toPrice <= NO_UPPER_LIMIT ? Double.MAX_VALUE : toPrice;
    }

    /**
     * Puts the rate of the bill on every line of a retail sale. Lines of items
     * that are not discountable get no discount. The rates and gross values of
     * the lines must be worked out first; this changes the discount and the net
     * values.
     */
    public void applyToRetailLines(Collection<BillItem> lines, PaymentScheme scheme, PaymentMethod paymentMethod) {
        boolean discountableOnly = isRangeByDiscountableTotal();
        double rangeTotal = 0.0;
        for (BillItem line : lines) {
            if (line.isRetired() || (discountableOnly && !isDiscountable(line))) {
                continue;
            }
            rangeTotal += Math.abs(line.getGrossValue());
        }
        PaymentSchemeDiscount range = fetchFlatRate(scheme, paymentMethod, rangeTotal);
        for (BillItem line : lines) {
            if (line.isRetired()) {
                continue;
            }
            PaymentSchemeDiscount rate = isDiscountable(line) ? range : null;
            double fraction = rate == null ? 0.0 : rate.getDiscountPercent() / 100;
            line.setPriceMatrix(rate);
            line.setDiscountRate(line.getRate() * fraction);
            line.setNetRate(line.getRate() - line.getDiscountRate());
            line.setDiscount(line.getGrossValue() * fraction);
            line.setNetValue(line.getGrossValue() - line.getDiscount());
        }
    }

    /**
     * Works out the line values again from the rate and the discount rate that
     * each line already has, without choosing a range again. A retail sale uses
     * it when a line fails on stock during Settle: the money is already agreed,
     * and a lower gross total must not move the bill to another range. A failed
     * line has quantity 0, so the net total of the bill can only go down.
     */
    public void keepQuotedRates(Collection<BillItem> lines) {
        for (BillItem line : lines) {
            if (line.isRetired()) {
                continue;
            }
            line.setGrossValue(line.getRate() * line.getQty());
            line.setDiscount(line.getDiscountRate() * line.getQty());
            line.setNetValue(line.getGrossValue() - line.getDiscount());
        }
    }

    private static boolean isDiscountable(BillItem line) {
        return line.getItem() != null && line.getItem().isDiscountAllowed();
    }

    /**
     * Same as {@link #applyToRetailLines} for the line data of the native retail
     * sale screens, where gross and net values are held as negative figures.
     */
    public void applyToRetailLineData(List<BillItemData> lines, PaymentScheme scheme, PaymentMethod paymentMethod,
            Predicate<BillItemData> discountableLine) {
        if (lines == null) {
            return;
        }
        boolean discountableOnly = isRangeByDiscountableTotal();
        double rangeTotal = 0.0;
        List<Boolean> allowed = new ArrayList<>();
        for (BillItemData line : lines) {
            boolean discountable = discountableLine.test(line);
            allowed.add(discountable);
            if (!discountableOnly || discountable) {
                rangeTotal += Math.abs(line.getGrossValue());
            }
        }
        PaymentSchemeDiscount range = fetchFlatRate(scheme, paymentMethod, rangeTotal);
        for (int i = 0; i < lines.size(); i++) {
            BillItemData line = lines.get(i);
            double percent = allowed.get(i) && range != null ? range.getDiscountPercent() : 0.0;
            double gross = Math.abs(line.getGrossValue());
            double discount = gross * percent / 100;
            double qty = Math.abs(line.getQty());
            line.setDiscountPercent(percent);
            line.setDiscountValue(discount);
            line.setNetValue(-(gross - discount));
            line.setNetRate(qty > 0 ? (gross - discount) / qty : line.getRate());
        }
    }

    /**
     * Puts the rate of the bill on a fee that is already billed. The billed
     * gross value stays as it is; only the discount and the net value change.
     * Doctor fees and the fees of items that are not discountable get no
     * discount.
     *
     * @param rate the range of the bill, or null for no discount
     */
    public static void applyToBilledFee(BillFee fee, boolean discountAllowed, PaymentSchemeDiscount rate) {
        boolean doctorFee = fee.getFee() != null && fee.getFee().getFeeType() == FeeType.Staff;
        double discount = 0.0;
        if (discountAllowed && !doctorFee && rate != null) {
            discount = fee.getFeeGrossValue() * rate.getDiscountPercent() / 100;
        }
        fee.setFeeDiscount(discount);
        fee.setFeeValue(fee.getFeeGrossValue() - discount);
        fee.setPriceMatrix(discountAllowed ? rate : null);
    }

}
