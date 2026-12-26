package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.PreBill;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.util.ShownBillCheck;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import javax.faces.context.ExternalContext;
import javax.faces.context.ExternalContextWrapper;
import javax.faces.context.Flash;
import javax.faces.context.FlashWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A typed cancel reason does not erase the data correction record kept in the
 * same comments field, and stays with the bill it was typed for (#27290).
 */
@Timeout(30)
public class InpatientIssueCancelCorrectionRecordTest {

    private static final String RECORD = "[Bill Data Correction]\nTime: 2026-01-01 10:00:00\nTargetType: BILL";
    private static final String STORED = "note\n\n" + RECORD;

    private static Bill issue(Long id, String comments) {
        Bill bill = new PreBill();
        bill.setId(id);
        bill.setComments(comments);
        return bill;
    }

    private static PharmacyBillSearch page(Bill pageBill, Bill stored, List<Object> reads) {
        PharmacyBillSearch page = new PharmacyBillSearch();
        page.setBill(pageBill);
        try {
            Field f = PharmacyBillSearch.class.getDeclaredField("billFacade");
            f.setAccessible(true);
            f.set(page, new BillFacade() {
                @Override
                public Bill findWithoutCache(Object id) {
                    reads.add(id);
                    return stored;
                }
            });
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return page;
    }

    private static boolean cancel(PharmacyBillSearch page) {
        return page.cancelIssueToBhtOnceWithTypedReason(1L, (issue, typed) -> {
            PharmacyBillSearch.applyTypedCancelReason(issue, typed);
            page.setPrintPreview(true);
        });
    }

    /** The faces context of a click whose refusal keeps its message over a redirect. */
    private static class RedirectingFacesContext extends RecordingFacesContext {

        private boolean keepMessages;

        private final Flash flash = new FlashWrapper() {
            @Override
            public Flash getWrapped() {
                return null;
            }

            @Override
            public void setKeepMessages(boolean newValue) {
                keepMessages = newValue;
            }
        };

        private final ExternalContext external = new ExternalContextWrapper() {
            @Override
            public ExternalContext getWrapped() {
                return null;
            }

            @Override
            public Flash getFlash() {
                return flash;
            }

            @Override
            public java.util.Map<String, String> getRequestParameterMap() {
                return requestParameters;
            }
        };

        @Override
        public ExternalContext getExternalContext() {
            return external;
        }
    }

    /**
     * Another bill is selected after the action's checks on the shown bill, so
     * only the check after the lock can see it.
     */
    private static void assertRefusedAfterTheLock(Function<PharmacyBillSearch, String> action) {
        Bill other = issue(2L, "other comment");
        PharmacyBillSearch[] holder = new PharmacyBillSearch[1];
        Bill pageBill = new PreBill() {
            @Override
            public String getDiscountCommentText() {
                holder[0].setBill(other);
                return "typed reason";
            }
        };
        pageBill.setId(1L);
        List<Object> reads = new ArrayList<>();
        holder[0] = page(pageBill, issue(1L, STORED), reads);
        holder[0].setWebUserController(new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return true;
            }
        });
        RedirectingFacesContext faces = new RedirectingFacesContext();
        faces.requestParameters.put("shownBillId", "1");
        faces.install();
        String outcome;
        try {
            outcome = action.apply(holder[0]);
        } finally {
            faces.uninstall();
        }

        assertEquals(PharmacyBillSearch.BHT_ISSUE_CANCEL_REFUSED_OUTCOME, outcome);
        assertEquals(Collections.singletonList(ShownBillCheck.DIFFERENT_BILL_MESSAGE), faces.messages);
        assertTrue(faces.keepMessages);
        assertTrue(reads.isEmpty());
        assertSame(other, holder[0].getBill());
        assertFalse(other.isCancelled());
        assertEquals("other comment", other.getComments());
    }

    @Test
    public void aDirectIssueCancelRefusedAfterTheLockLeavesThePage() {
        assertRefusedAfterTheLock(PharmacyBillSearch::cancelPharmacyDirectIssueToBht);
    }

    @Test
    public void aRequestIssueCancelRefusedAfterTheLockLeavesThePage() {
        assertRefusedAfterTheLock(PharmacyBillSearch::cancelPharmacyRequestIssueToBht);
    }

    @Test
    public void aReversalRefusedAfterTheLockLeavesThePage() {
        assertRefusedAfterTheLock(PharmacyBillSearch::reversePharmacyDirectIssueToBht);
    }

    @Test
    public void theReasonGoesInFrontOfTheRecordThatIsKeptOnce() {
        Bill pageBill = issue(1L, STORED);
        Bill stored = issue(1L, STORED);
        // What the input field of the cancel page does on submit.
        pageBill.setDiscountCommentText("new reason");

        cancel(page(pageBill, stored, new ArrayList<>()));

        assertEquals("new reason\n\n" + RECORD, stored.getComments());
    }

    @Test
    public void theUntouchedPrefilledNoteLeavesTheStoredValueUnchanged() {
        Bill pageBill = issue(1L, STORED);
        Bill stored = issue(1L, STORED);
        pageBill.setDiscountCommentText(pageBill.getDiscountCommentText());

        cancel(page(pageBill, stored, new ArrayList<>()));

        assertEquals(STORED, stored.getComments());
    }

    @Test
    public void aRecordTypedIntoTheFieldDoesNotDoubleTheStoredOne() {
        Bill pageBill = issue(1L, STORED);
        Bill stored = issue(1L, STORED);
        pageBill.setDiscountCommentText("new reason\n\n[Bill Data Correction] edited");

        cancel(page(pageBill, stored, new ArrayList<>()));

        assertEquals("new reason\n\n" + RECORD, stored.getComments());
    }

    @Test
    public void aBlankReasonKeepsTheStoredValue() {
        Bill pageBill = issue(1L, STORED);
        Bill stored = issue(1L, STORED);
        pageBill.setDiscountCommentText("   ");

        cancel(page(pageBill, stored, new ArrayList<>()));

        assertEquals(STORED, stored.getComments());
    }

    @Test
    public void aBillSelectedWhileThePageBillIsReadIsNotCancelled() {
        Bill other = issue(2L, "other comment");
        PharmacyBillSearch[] holder = new PharmacyBillSearch[1];
        Bill pageBill = new PreBill() {
            @Override
            public String getDiscountCommentText() {
                holder[0].setBill(other);
                return "typed reason";
            }
        };
        pageBill.setId(1L);
        List<Object> reads = new ArrayList<>();
        holder[0] = page(pageBill, issue(1L, STORED), reads);
        List<String> cancelled = new ArrayList<>();
        RecordingFacesContext faces = new RecordingFacesContext();
        faces.install();
        boolean refused;
        try {
            refused = holder[0].cancelIssueToBhtOnceWithTypedReason(1L, (issue, typed) -> cancelled.add(typed));
        } finally {
            faces.uninstall();
        }

        assertTrue(refused);
        assertEquals(Collections.singletonList(ShownBillCheck.DIFFERENT_BILL_MESSAGE), faces.messages);
        assertTrue(cancelled.isEmpty());
        assertTrue(reads.isEmpty());
        assertEquals("other comment", other.getComments());
    }

    @Test
    public void aCancelThatThrowsKeepsTheTypedReasonOnThePage() {
        Bill stored = issue(1L, STORED);
        Bill pageBill = issue(1L, STORED);
        pageBill.setDiscountCommentText("typed reason");
        PharmacyBillSearch page = page(pageBill, stored, new ArrayList<>());
        IllegalStateException failure = new IllegalStateException("stock");

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> page.cancelIssueToBhtOnceWithTypedReason(1L, (issue, typed) -> {
                    throw failure;
                }));

        assertSame(failure, thrown);
        assertEquals("typed reason\n\n" + RECORD, page.getBill().getComments());
    }
}
