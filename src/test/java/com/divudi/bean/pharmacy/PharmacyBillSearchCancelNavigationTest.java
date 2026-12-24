package com.divudi.bean.pharmacy;

import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.service.BillService;
import java.lang.reflect.Field;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A cancel page opens with its form, also after an earlier cancel of the same login left the bean
 * on the print preview.
 */
public class PharmacyBillSearchCancelNavigationTest {

    private static PharmacyBillSearch pageAfterACancel(Bill bill) {
        PharmacyBillSearch page = new PharmacyBillSearch();
        page.setWebUserController(new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return true;
            }
        });
        page.setBill(bill);
        page.setPrintPreview(true);
        return page;
    }

    private static void assertOpensTheForm(Function<PharmacyBillSearch, String> navigate, Bill bill, String target) {
        PharmacyBillSearch page = pageAfterACancel(bill);

        String outcome = navigate.apply(page);

        assertTrue(outcome != null && outcome.startsWith(target), outcome);
        assertFalse(page.isPrintPreview());
    }

    @Test
    public void cancelOfARetailSale_opensTheCancelForm() {
        assertOpensTheForm(PharmacyBillSearch::navigateToCancelPharmacyRetailSale, new BilledBill(),
                "/pharmacy/pharmacy_cancel_bill_retail?");
    }

    @Test
    public void cancelOfADirectIssueToInpatients_opensTheCancelForm() {
        assertOpensTheForm(PharmacyBillSearch::navigateToCancelPharmacyDirectIssueToInpatients, new BilledBill(),
                "/inward/pharmacy_cancel_bill_retail_bht?");
    }

    @Test
    public void reversalOfADirectIssueToInpatients_opensTheReversalForm() {
        Bill issue = new BilledBill();
        issue.setBillTypeAtomic(BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE);

        assertOpensTheForm(PharmacyBillSearch::navigateToReversePharmacyDirectIssueToInpatients, issue,
                "/dataAdmin/pharmacy_bill_reverse_bht?");
    }

    @Test
    public void cancelOfABhtRequest_opensTheCancelForm() {
        assertOpensTheForm(PharmacyBillSearch::navigateToCancelBhtRequest, new BilledBill(),
                "/inward/bht_bill_cancel?");
    }

    private static final Bill LISTED = new BilledBill();

    private static void set(Object target, String field, Object value) {
        try {
            Field f = PharmacyBillSearch.class.getDeclaredField(field);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static PharmacyBillSearch listAfterACancel() {
        PharmacyBillSearch page = pageAfterACancel(new BilledBill());
        set(page, "billService", new BillService() {
            @Override
            public Bill reloadBill(Long billId) {
                return LISTED;
            }
        });
        set(page, "billBean", new BillBeanController() {
            @Override
            public Bill fetchBillWithItemsAndFees(Long billId) {
                return LISTED;
            }
        });
        return page;
    }

    @Test
    public void selectingABillByIdFromAList_leavesThePreview() {
        PharmacyBillSearch page = listAfterACancel();

        page.setBillId(1L);

        assertSame(LISTED, page.getBill());
        assertFalse(page.isPrintPreview());
    }

    @Test
    public void openingAPurchaseById_leavesThePreview() {
        PharmacyBillSearch page = listAfterACancel();

        page.navigateToPurchaseById(1L);

        assertSame(LISTED, page.getBill());
        assertFalse(page.isPrintPreview());
    }

    @Test
    public void openingADirectPurchaseFromItsId_leavesThePreview() {
        PharmacyBillSearch page = listAfterACancel();

        page.navigateToDirectPurchaseBillFromId(1L);

        assertSame(LISTED, page.getBill());
        assertFalse(page.isPrintPreview());
    }
}
