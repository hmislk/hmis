package com.divudi.core.util;

/**
 * One rule for valuing a stock snapshot (opening or closing stock) from
 * stock-history rows. Used by the F15 daily stock values report and by the
 * Cost of Goods Sold report, so both give the same figure.
 *
 * <p>Rule:
 * <ul>
 * <li>Take the latest stock-history row for each department and batch at the
 * point in time. Do not filter the rows by their institution column.</li>
 * <li>Count the quantity of that row as it is: positive, zero or negative.</li>
 * <li>Value = quantity x the rate on the row. If the row rate is 0 or NULL,
 * use the rate of the item batch.</li>
 * <li>Cost rate: row cost rate, else batch cost rate, else batch purchase
 * rate (same as ItemBatch.getCostRate()).</li>
 * </ul>
 */
public final class StockSnapshotRule {

    public enum RateKind {
        RETAIL, PURCHASE, COST
    }

    private StockSnapshotRule() {
    }

    /**
     * Native SQL expression for the rate of one snapshot row.
     *
     * @param kind which rate
     * @param sh alias of the stock-history row, for example "sh"
     * @param ib alias of the item batch, for example "ib"
     */
    public static String nativeRate(RateKind kind, String sh, String ib) {
        switch (kind) {
            case RETAIL:
                return "COALESCE(NULLIF(" + sh + ".RETAILRATE, 0), " + ib + ".RETAILSALERATE, 0.0)";
            case PURCHASE:
                return "COALESCE(NULLIF(" + sh + ".PURCHASERATE, 0), " + ib + ".PURCAHSERATE, 0.0)";
            case COST:
                return "CASE WHEN " + sh + ".COSTRATE IS NOT NULL AND " + sh + ".COSTRATE != 0 THEN " + sh + ".COSTRATE "
                        + "WHEN " + ib + ".COSTRATE IS NOT NULL AND " + ib + ".COSTRATE != 0 THEN " + ib + ".COSTRATE "
                        + "WHEN " + ib + ".PURCAHSERATE IS NOT NULL AND " + ib + ".PURCAHSERATE != 0 THEN " + ib + ".PURCAHSERATE "
                        + "ELSE 0.0 END";
            default:
                throw new IllegalArgumentException("Unknown rate kind " + kind);
        }
    }

    /**
     * JPQL expression with the same meaning as {@link #nativeRate}.
     *
     * @param sh alias of StockHistory
     * @param ib alias of ItemBatch
     */
    public static String jpqlRate(RateKind kind, String sh, String ib) {
        switch (kind) {
            case RETAIL:
                return "(CASE WHEN " + sh + ".retailRate IS NOT NULL AND " + sh + ".retailRate <> 0 THEN " + sh + ".retailRate "
                        + "ELSE COALESCE(" + ib + ".retailsaleRate, 0.0) END)";
            case PURCHASE:
                return "(CASE WHEN " + sh + ".purchaseRate IS NOT NULL AND " + sh + ".purchaseRate <> 0 THEN " + sh + ".purchaseRate "
                        + "ELSE COALESCE(" + ib + ".purcahseRate, 0.0) END)";
            case COST:
                return "(CASE WHEN " + sh + ".costRate IS NOT NULL AND " + sh + ".costRate <> 0 THEN " + sh + ".costRate "
                        + "WHEN " + ib + ".costRate IS NOT NULL AND " + ib + ".costRate <> 0 THEN " + ib + ".costRate "
                        + "ELSE COALESCE(" + ib + ".purcahseRate, 0.0) END)";
            default:
                throw new IllegalArgumentException("Unknown rate kind " + kind);
        }
    }

    /** Java form of the rule for retail and purchase rates. */
    public static double resolveRate(Double rowRate, Double batchRate) {
        if (rowRate != null && rowRate != 0.0) {
            return rowRate;
        }
        return batchRate != null ? batchRate : 0.0;
    }

    /** Java form of the rule for the cost rate. */
    public static double resolveCostRate(Double rowCost, Double batchCost, Double batchPurchase) {
        if (rowCost != null && rowCost != 0.0) {
            return rowCost;
        }
        if (batchCost != null && batchCost != 0.0) {
            return batchCost;
        }
        return batchPurchase != null ? batchPurchase : 0.0;
    }

    /** Value of one snapshot row. The quantity can be negative. */
    public static double value(double stockQty, double rate) {
        return stockQty * rate;
    }
}
