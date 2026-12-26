package com.divudi.core.data.inward;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Display-time helpers for the inward final and interim bills when the option
 * "Inward Final and Interim Bill - Use Configured Charge Type Order and Labels"
 * is on. Pure functions: no stored row or value is changed, and the input list
 * is never modified.
 */
public final class InwardChargeTypeDisplay {

    private InwardChargeTypeDisplay() {
    }

    /**
     * Returns a new list of the rows in the configured Final Bill Order.
     * <ul>
     * <li>Rows whose charge type has an order value sort by that value.</li>
     * <li>Rows with the same order value keep their original relative order.</li>
     * <li>Rows whose charge type has no order value (null from
     * {@code orderOf}) sort after all of those, in enum order.</li>
     * <li>Rows with no charge type sort last, in original order.</li>
     * </ul>
     *
     * @param rows the rows to show; null gives an empty list
     * @param typeOf the charge type of a row
     * @param orderOf the configured order of a charge type, or null when none is set
     */
    public static <T> List<T> orderRows(Collection<T> rows,
            Function<T, InwardChargeType> typeOf,
            Function<InwardChargeType, Integer> orderOf) {
        List<T> out = new ArrayList<>();
        if (rows == null) {
            return out;
        }
        out.addAll(rows);
        Map<InwardChargeType, Integer> orders = new EnumMap<>(InwardChargeType.class);
        for (T row : out) {
            InwardChargeType type = typeOf.apply(row);
            if (type != null && !orders.containsKey(type)) {
                orders.put(type, orderOf.apply(type));
            }
        }
        Comparator<T> byOrder = (a, b) -> {
            InwardChargeType ta = typeOf.apply(a);
            InwardChargeType tb = typeOf.apply(b);
            if (ta == null || tb == null) {
                return ta == tb ? 0 : (ta == null ? 1 : -1);
            }
            Integer oa = orders.get(ta);
            Integer ob = orders.get(tb);
            if (oa != null && ob != null) {
                return Integer.compare(oa, ob);
            }
            if (oa != null) {
                return -1;
            }
            if (ob != null) {
                return 1;
            }
            return Integer.compare(ta.ordinal(), tb.ordinal());
        };
        out.sort(byOrder); // List.sort is stable
        return out;
    }

    /**
     * Label precedence when the option is on: the new label, then the old
     * "Name For" value, then the enum label. A blank value is skipped.
     */
    public static String resolveLabel(String newLabel, String oldName, String enumLabel) {
        if (newLabel != null && !newLabel.trim().isEmpty()) {
            return newLabel;
        }
        if (oldName != null && !oldName.trim().isEmpty()) {
            return oldName;
        }
        return enumLabel;
    }
}
