package com.divudi.bean.pharmacy;

/**
 * What one deactivation dialog shows: the item and its stock at the time of the
 * click. It lives only in the request that opens the dialog, so a dialog in
 * another tab cannot change it (#27357).
 */
public final class DeactivationQuestion {

    /** Name of the request attribute that the pages read. */
    static final String REQUEST_KEY = "deactivationQuestion";

    private final Long itemId;
    private final String itemName;
    private final Double stockQty;

    DeactivationQuestion(Long itemId, String itemName, Double stockQty) {
        this.itemId = itemId;
        this.itemName = itemName;
        this.stockQty = stockQty;
    }

    /** The page still shows the selected item, with its present status. */
    static boolean isShown(Long id, boolean inactive, String shownItemId, String shownInactive) {
        return id != null && id.toString().equals(shownItemId)
                && String.valueOf(inactive).equals(shownInactive);
    }

    public Long getItemId() {
        return itemId;
    }

    public String getItemName() {
        return itemName;
    }

    public Double getStockQty() {
        return stockQty;
    }

    public boolean isStockRemaining() {
        return stockQty != null && Math.abs(stockQty) > 0.000001;
    }

    /** The stock could not be read. This is not the same as no stock. */
    public boolean isStockUnknown() {
        return stockQty == null;
    }
}
