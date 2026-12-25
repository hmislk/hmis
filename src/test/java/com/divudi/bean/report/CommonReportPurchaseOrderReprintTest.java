package com.divudi.bean.report;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.pharmacy.PharmacyBillSearch;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.BillFacade;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The purchase order reprint opened from the GRN reports shows the order that its Cancel button
 * works on.
 */
public class CommonReportPurchaseOrderReprintTest {

    private static final String REPRINT = "/pharmacy/pharmacy_reprint_po_bill?faces-redirect=true";

    private final Bill earlier = new BilledBill();
    private final Bill order = new BilledBill();
    private final PharmacyBillSearch billPages = new PharmacyBillSearch();

    private CommonReport report() throws Exception {
        CommonReport report = new CommonReport();
        set(report, "pharmacyBillSearch", billPages);
        set(report, "billFacade", new BillFacade() {
            @Override
            public Bill find(Object id) {
                return Long.valueOf(5L).equals(id) ? order : null;
            }
        });
        billPages.setBill(earlier);
        billPages.setPrintPreview(true);
        billPages.setComment("earlier comment");
        return report;
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = CommonReport.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private void assertOpened(CommonReport report) {
        assertSame(order, report.getPreviewBill());
        assertSame(order, billPages.getBill());
        assertFalse(billPages.isPrintPreview());
        assertNull(billPages.getComment());
    }

    @Test
    public void orderOpenedFromTheGrnSummary_isTheOneTheCancelButtonWorksOn() throws Exception {
        CommonReport report = report();

        assertEquals(REPRINT, report.navigateToViewPOBillFromGRNSummary(order));

        assertOpened(report);
    }

    @Test
    public void orderOpenedFromTheGrnBillItemReport_isTheOneTheCancelButtonWorksOn() throws Exception {
        CommonReport report = report();

        assertEquals(REPRINT, report.navigateToViewPOBillFromGRNBillItemReport(5L));

        assertOpened(report);
    }

    @Test
    public void missingOrder_opensNoPage() throws Exception {
        CommonReport report = report();
        RecordingFacesContext faces = new RecordingFacesContext();
        faces.install();
        try {
            assertNull(report.navigateToViewPOBillFromGRNBillItemReport(6L));
        } finally {
            faces.uninstall();
        }

        assertSame(earlier, billPages.getBill());
        assertTrue(billPages.isPrintPreview());
    }
}
