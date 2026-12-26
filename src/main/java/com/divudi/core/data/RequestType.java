package com.divudi.core.data;

/**
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */

public enum RequestType {
    // Cancellation types
    BILL_CANCELLATION("Bill Cancellation", RequestCategory.CANCELLATION,"CAN"),
    
    // Refund types
    ITEM_REFUND("Item Refund", RequestCategory.REFUND,"I-REF"),
    FULL_REFUND("Full Refund", RequestCategory.REFUND,"F-REF"),
    PARTIAL_REFUND("Partial Refund", RequestCategory.REFUND,"P-REF"),
    SERVICE_REFUND("Service Refund", RequestCategory.REFUND,"S-REF"),
    
    // Edit types
    EDIT_REQUEST("Edit Request", RequestCategory.EDIT,"EDT"),
    INFORMATION_UPDATE("Information Update", RequestCategory.EDIT,"UPT"),
    QUANTITY_CHANGE("Quantity Change", RequestCategory.EDIT,"QCH"),
    DATE_MODIFICATION("Date Modification", RequestCategory.EDIT,"DMOD"),

    // Adjustment types
    DRAWER_ADJUSTMENT("Drawer Adjustment", RequestCategory.ADJUSTMENT, "DRADJ"),
    NON_CASH_SETTLEMENT_APPROVAL("Non-Cash Settlement Approval", RequestCategory.APROVEL, "NC-SET-APV"),
    
    PETTYCASH_APROVEL("Petty Cash Request" ,RequestCategory.APROVEL, "PTY-CH"),
    PETTYCASH_CANCELLATION("Cancel Petty Cash" ,RequestCategory.APROVEL, "CAN-PTY-CH"),
    PHARMACY_RETAIL_SALE_RETURN_APPROVAL("Pharmacy Retail Sale Return Approval", RequestCategory.APROVEL, "PH-RET-APV"),
    PHARMACY_STOCK_QTY_ADJUSTMENT_APPROVAL("Pharmacy Stock Quantity Adjustment Approval", RequestCategory.APROVEL, "PH-QTY-APV"),
    PHARMACY_PRICE_ADJUSTMENT_APPROVAL("Pharmacy Price Adjustment Approval", RequestCategory.APROVEL, "PH-PRC-APV"),
    PHARMACY_EXPIRY_DATE_ADJUSTMENT_APPROVAL("Pharmacy Expiry Date Adjustment Approval", RequestCategory.APROVEL, "PH-EXP-APV"),
    // Record of a GRN sent back for correction. It needs no approval.
    GRN_SEND_BACK("GRN Send Back", RequestCategory.EDIT, "GRN-SB");
    
    private final String displayName;
    private final RequestCategory category;
    private final String code;
    
    RequestType(String displayName, RequestCategory category,String code) {
        this.displayName = displayName;
        this.category = category;
        this.code = code;
    }

    public String getDisplayName() {
        return displayName;
    }

    public RequestCategory getCategory() {
        return category;
    }

    public String getCode() {
        return code;
    }
    
}
