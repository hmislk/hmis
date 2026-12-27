package com.divudi.bean.pharmacy;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.PreBill;
import com.divudi.core.facade.BillFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * The reason typed on an inpatient medicine issue cancel page is saved with the
 * cancelled bill, although the cancel loads the bill again (#27290).
 */
public class InpatientIssueCancelReasonTest {

    private static Bill issue(Long id, String comments) {
        Bill bill = new PreBill();
        bill.setId(id);
        bill.setComments(comments);
        return bill;
    }

    private static PharmacyBillSearch page(Bill pageBill, Bill stored) {
        PharmacyBillSearch page = new PharmacyBillSearch();
        page.setBill(pageBill);
        try {
            Field f = PharmacyBillSearch.class.getDeclaredField("billFacade");
            f.setAccessible(true);
            f.set(page, new BillFacade() {
                @Override
                public Bill findWithoutCache(Object id) {
                    return stored;
                }
            });
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return page;
    }

    @Test
    public void theTypedReasonReachesTheCancelThatRunsOnTheDatabaseCopy() {
        Bill pageBill = issue(1L, "typed reason");
        Bill stored = issue(1L, "issue comment");
        PharmacyBillSearch page = page(pageBill, stored);
        List<String> reasons = new ArrayList<>();

        page.cancelIssueToBhtOnceWithTypedReason(1L, (issue, typed) -> {
            assertSame(stored, issue);
            assertSame(stored, page.getBill());
            assertNotSame(pageBill, page.getBill());
            reasons.add(typed);
            PharmacyBillSearch.applyTypedCancelReason(issue, typed);
            page.setPrintPreview(true);
        });

        assertEquals("typed reason", reasons.get(0));
        assertEquals("typed reason", stored.getComments());
    }

    @Test
    public void aCancelThatDoesNotHappenKeepsTheTypedReasonOnThePage() {
        PharmacyBillSearch page = page(issue(1L, "typed reason"), issue(1L, "issue comment"));

        page.cancelIssueToBhtOnceWithTypedReason(1L, (issue, typed) -> {
        });

        assertEquals("typed reason", page.getBill().getComments());
    }

    @Test
    public void aBlankReasonKeepsTheStoredComment() {
        Bill stored = issue(1L, "issue comment");

        PharmacyBillSearch.applyTypedCancelReason(stored, null);
        PharmacyBillSearch.applyTypedCancelReason(stored, "   ");

        assertEquals("issue comment", stored.getComments());
    }

    @Test
    public void theReasonOfOneBillIsNotUsedForTheNext() {
        PharmacyBillSearch page = page(issue(1L, "typed reason"), issue(1L, null));
        page.cancelIssueToBhtOnceWithTypedReason(1L, (issue, typed) -> page.setPrintPreview(true));

        page.setBill(issue(2L, null));

        assertEquals(null, page.getBill().getComments());
    }
}
