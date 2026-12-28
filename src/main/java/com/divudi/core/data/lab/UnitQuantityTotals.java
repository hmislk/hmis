package com.divudi.core.data.lab;

import java.io.Serializable;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Quantities added per measurement unit. Quantities add only when the unit name is the
 * same, so the display can read "1,895 mL + 40 uL".
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class UnitQuantityTotals implements Serializable {

    private static final long serialVersionUID = 1L;

    private final LinkedHashMap<String, Double> totals = new LinkedHashMap<>();

    public static String formatNumber(Double value) {
        DecimalFormat df = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.ENGLISH));
        return df.format(value == null ? 0.0 : value);
    }

    public void add(String unit, Double quantity) {
        if (quantity == null) {
            return;
        }
        String key = unit == null ? "" : unit.trim();
        Double current = totals.get(key);
        totals.put(key, (current == null ? 0.0 : current) + quantity);
    }

    public void addAll(UnitQuantityTotals other) {
        if (other == null) {
            return;
        }
        for (Map.Entry<String, Double> e : other.totals.entrySet()) {
            add(e.getKey(), e.getValue());
        }
    }

    public Map<String, Double> getTotals() {
        return totals;
    }

    public boolean isEmpty() {
        return totals.isEmpty();
    }

    public String toDisplay() {
        if (totals.isEmpty()) {
            return "0";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Double> e : totals.entrySet()) {
            if (sb.length() > 0) {
                sb.append(" + ");
            }
            sb.append(formatNumber(e.getValue()));
            if (!e.getKey().isEmpty()) {
                sb.append(' ').append(e.getKey());
            }
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return toDisplay();
    }
}
