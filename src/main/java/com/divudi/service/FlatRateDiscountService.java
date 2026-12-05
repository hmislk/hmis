package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dto.BillItemData;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.PaymentSchemeDiscountFacade;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.inject.Inject;

/**
 * Flat rate discount schemes (#26591). The discount rate of such a scheme depends
 * on the gross total of the whole bill and not on the item or the item category.
 * One range gives one percentage to every discountable item (not a progressive
 * scale).
 *
 * Each range is a {@link PaymentSchemeDiscount} row that has only the scheme, the
 * payment method, the limits and the percentage: no department, site,
 * institution, credit company, category or item. A range covers a gross total
 * above {@code fromPrice}, up to and including {@code toPrice}. A range with no
 * upper limit is stored with {@code toPrice} 0, the default of the column; null
 * is read the same way. So 1000-3000 and 3000-5000 follow each other without a
 * gap, and a total that no range covers gets no discount.
 *
 * Billing screens, the discount rate administration and the API use this one
 * service, so they all agree on which rows are the ranges.
 */
@Stateless
public class FlatRateDiscountService {

    public static final String FLAT_RATE_ENABLED_KEY = "Discount Schemes - Flat Rate Enabled";

    /**
     * The stored {@code toPrice} of a range that has no upper limit.
     */
    public static final double NO_UPPER_LIMIT = 0.0;

    static final String FLAT_RATE_JPQL = "select i from PaymentSchemeDiscount i"
            + " where i.retired=false"
            + " and i.paymentScheme=:scheme"
            + " and i.paymentMethod=:method"
            + " and i.membershipScheme is null"
            + " and i.department is null"
            + " and i.toInstitution is null"
            + " and i.institution is null"
            + " and i.creditCompany is null"
            + " and i.category is null"
            + " and i.item is null";

    /**
     * Condition for a lookup that asks only for "no department" on a scheme
     * ticked Flat Rate (channelling): it keeps the rows that have some other
     * target and so drops the flat rate ranges. It is the opposite of the
     * target conditions of {@link #FLAT_RATE_JPQL}; change both together.
     */
    public static final String NOT_A_FLAT_RATE_RANGE_JPQL = " and (i.membershipScheme is not null"
            + " or i.toInstitution is not null"
            + " or i.institution is not null"
            + " or i.creditCompany is not null"
            + " or i.category is not null"
            + " or i.item is not null)";

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    @EJB
    PaymentSchemeDiscountFacade paymentSchemeDiscountFacade;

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
     * The saved ranges of the scheme for the payment method, lowest range first.
     * This does not check the option or the Flat Rate flag, so that the ranges
     * can also be looked up before they are saved or changed.
     */
    public List<PaymentSchemeDiscount> fetchFlatRateRanges(PaymentScheme scheme, PaymentMethod paymentMethod) {
        List<PaymentSchemeDiscount> ranges = new ArrayList<>();
        if (scheme == null || scheme.getId() == null || paymentMethod == null) {
            return ranges;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("scheme", scheme);
        params.put("method", paymentMethod);
        List<PaymentSchemeDiscount> found = paymentSchemeDiscountFacade.findByJpql(FLAT_RATE_JPQL, params);
        if (found != null) {
            ranges.addAll(found);
        }
        ranges.sort(Comparator.<PaymentSchemeDiscount>comparingDouble(FlatRateDiscountService::lowerLimit)
                .thenComparing(PaymentSchemeDiscount::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        return ranges;
    }

    /**
     * The range that gives the rate of a bill, or null when the bill gets no
     * discount.
     */
    public PaymentSchemeDiscount fetchFlatRate(PaymentScheme scheme, PaymentMethod paymentMethod,
            double wholeBillGross, double discountableGross) {
        return selectRange(fetchFlatRateRanges(scheme, paymentMethod), rangeGross(wholeBillGross, discountableGross));
    }

    /**
     * The one place that decides which gross total is compared with the ranges:
     * the gross of the whole bill, as the bill shows it.
     *
     * @param wholeBillGross gross of every line of the bill
     * @param discountableGross gross of the lines of discountable items only
     */
    static double rangeGross(double wholeBillGross, double discountableGross) {
        return wholeBillGross;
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
        for (PaymentSchemeDiscount range : fetchFlatRateRanges(scheme, paymentMethod)) {
            if (excludedId != null && excludedId.equals(range.getId())) {
                continue;
            }
            if (Math.max(fromPrice, lowerLimit(range)) < Math.min(upperLimit(toPrice), upperLimit(range.getToPrice()))) {
                return range;
            }
        }
        return null;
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
        double whole = 0.0;
        double discountable = 0.0;
        for (BillItem line : lines) {
            if (line.isRetired()) {
                continue;
            }
            whole += Math.abs(line.getGrossValue());
            if (isDiscountable(line)) {
                discountable += Math.abs(line.getGrossValue());
            }
        }
        PaymentSchemeDiscount range = fetchFlatRate(scheme, paymentMethod, whole, discountable);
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
        double whole = 0.0;
        double discountable = 0.0;
        List<Boolean> allowed = new ArrayList<>();
        for (BillItemData line : lines) {
            boolean lineAllowed = discountableLine.test(line);
            allowed.add(lineAllowed);
            whole += Math.abs(line.getGrossValue());
            if (lineAllowed) {
                discountable += Math.abs(line.getGrossValue());
            }
        }
        PaymentSchemeDiscount range = fetchFlatRate(scheme, paymentMethod, whole, discountable);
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
