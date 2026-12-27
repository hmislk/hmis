package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.util.ShownBillCheck;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.PharmacyBean;
import com.divudi.service.BillService;
import com.divudi.service.pharmacy.BhtIssueReversalService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.faces.context.ExternalContext;
import javax.faces.context.ExternalContextWrapper;
import javax.faces.context.Flash;
import javax.faces.context.FlashWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The login opens another bill while an inpatient medicine issue cancel or
 * reversal is running: only the bill checked under the lock is changed (#27290).
 * The stubs select the other bill at the first call the action makes.
 */
@Timeout(30)
public class InpatientIssueCancelLockedBillTest {

    private final Department department = new Department();
    private final Bill other = new PreBill();
    private final List<Bill> stocked = new ArrayList<>();
    private final List<Bill> saved = new ArrayList<>();
    private final List<Long> reversed = new ArrayList<>();
    private final Bill cancellation = new PreBill();
    private PharmacyBillSearch page;

    private void openOtherBill() {
        page.setBill(other);
    }

    private Bill issue(Long id, BillTypeAtomic atomic, String comments) {
        Bill bill = new PreBill();
        bill.setId(id);
        bill.setBillType(BillType.PharmacyBhtPre);
        bill.setBillTypeAtomic(atomic);
        bill.setDepartment(department);
        bill.setPatientEncounter(new PatientEncounter());
        bill.setComments(comments);
        return bill;
    }

    private void set(String name, Object value) {
        try {
            Field f = PharmacyBillSearch.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(page, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void open(Bill pageBill, Bill stored) {
        other.setId(99L);
        other.setComments("other comment");
        page = new PharmacyBillSearch();
        page.setBill(pageBill);
        set("billFacade", new BillFacade() {
            @Override
            public Bill findWithoutCache(Object id) {
                return stored.getId().equals(id) ? stored : other;
            }

            @Override
            public long findLongByJpql(String jpql, java.util.Map<String, Object> parameters) {
                // The ward-received check of a request issue.
                openOtherBill();
                return 0L;
            }

            @Override
            public void edit(Bill entity) {
                saved.add(entity);
            }
        });
        page.setWebUserController(new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return true;
            }
        });
        page.setSessionController(new SessionController() {
            @Override
            public Department getDepartment() {
                // The department check, which every action makes.
                openOtherBill();
                return department;
            }

            @Override
            public Institution getInstitution() {
                return null;
            }

            @Override
            public WebUser getLoggedUser() {
                return null;
            }
        });
        page.setBillNumberBean(new BillNumberGenerator() {
            @Override
            public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic billType) {
                return "NO/1";
            }
        });
        page.setPharmacyBean(new PharmacyBean() {
            @Override
            public String porterStockShortfallForIssueCancellation(Bill issueBill) {
                stocked.add(issueBill);
                return null;
            }

            @Override
            public boolean deductPorterStockForIssueCancellation(Bill issueBill) {
                stocked.add(issueBill);
                return true;
            }

            @Override
            public Bill reAddToStock(Bill bill, WebUser user, Department dep, BillNumberSuffix suffix) {
                stocked.add(bill);
                return cancellation;
            }

            @Override
            public <T> T runStockSave(Supplier<T> work) {
                return work.get();
            }
        });
        page.setBillBean(new BillBeanController() {
            @Override
            public void refreshSurgeryHeaderAfterChildChange(Bill header) {
            }
        });
        set("billService", new BillService() {
            @Override
            public void createBillFinancialDetailsForPharmacyBill(Bill b) {
            }
        });
        set("bhtIssueReversalService", new BhtIssueReversalService() {
            @Override
            public Bill reverse(Long originalBillId, WebUser user, Institution institution,
                    Department dep, String deptId, String comments) {
                reversed.add(originalBillId);
                return cancellation;
            }
        });
    }

    /** A faces context that accepts the keeping of messages over a redirect. */
    private static class RedirectingFacesContext extends RecordingFacesContext {

        private final Flash flash = new FlashWrapper() {
            @Override
            public Flash getWrapped() {
                return null;
            }

            @Override
            public void setKeepMessages(boolean newValue) {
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

    private final RedirectingFacesContext faces = new RedirectingFacesContext();

    private String click(String shownBillId, Function<PharmacyBillSearch, String> action) {
        faces.requestParameters.put("shownBillId", shownBillId);
        faces.install();
        try {
            return action.apply(page);
        } finally {
            faces.uninstall();
        }
    }

    private void assertOtherBillUntouched() {
        assertFalse(other.isCancelled());
        assertNull(other.getCancelledBill());
        assertEquals("other comment", other.getComments());
        assertFalse(saved.contains(other));
        assertFalse(stocked.contains(other));
    }

    private void assertResultViewShows(Bill processed) {
        assertSame(processed, page.getBill());
        assertTrue(page.isPrintPreview());
    }

    /**
     * Another eligible bill is opened after the action's first check of the
     * shown bill id and before the bill to cancel is taken from the session.
     */
    private void assertRefusedWhenOpenedAfterTheFirstCheck(BillTypeAtomic atomic,
            Function<PharmacyBillSearch, String> action) {
        Bill pageBill = new PreBill() {
            @Override
            public BillTypeAtomic getBillTypeAtomic() {
                // The cancellation bill check, which follows the first check.
                openOtherBill();
                return atomic;
            }
        };
        pageBill.setId(1L);
        open(pageBill, issue(1L, atomic, "issue comment"));

        String outcome = click("1", action);

        assertEquals(PharmacyBillSearch.BHT_ISSUE_CANCEL_REFUSED_OUTCOME, outcome);
        assertEquals(Collections.singletonList(ShownBillCheck.DIFFERENT_BILL_MESSAGE), faces.messages);
        assertSame(other, page.getBill());
        assertTrue(stocked.isEmpty());
        assertTrue(saved.isEmpty());
        assertOtherBillUntouched();
    }

    @Test
    public void aBillOpenedAfterTheFirstCheckIsNotCancelledAsARequestIssue() {
        assertRefusedWhenOpenedAfterTheFirstCheck(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD,
                PharmacyBillSearch::cancelPharmacyRequestIssueToBht);
    }

    @Test
    public void aBillOpenedAfterTheFirstCheckIsNotCancelledAsADirectIssue() {
        assertRefusedWhenOpenedAfterTheFirstCheck(BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE,
                PharmacyBillSearch::cancelPharmacyDirectIssueToBht);
    }

    @Test
    public void theCapturedBillMustBeTheShownBill() {
        Bill stored = issue(1L, BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE, "issue comment");
        open(issue(1L, BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE, "typed reason"), stored);
        openOtherBill();
        List<Bill> run = new ArrayList<>();
        faces.install();
        boolean refused;
        try {
            refused = page.cancelIssueToBhtOnceWithTypedReason(1L, (issue, typed) -> run.add(issue));
        } finally {
            faces.uninstall();
        }

        assertTrue(refused);
        assertTrue(run.isEmpty());
        assertEquals(Collections.singletonList(ShownBillCheck.DIFFERENT_BILL_MESSAGE), faces.messages);
        assertOtherBillUntouched();
    }

    @Test
    public void aRequestIssueCancelChangesOnlyTheCheckedBill() {
        Bill stored = issue(1L, BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD, "issue comment");
        open(issue(1L, BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD, "typed reason"), stored);

        click("1", PharmacyBillSearch::cancelPharmacyRequestIssueToBht);

        assertEquals(Collections.singletonList("Cancelled"), faces.messages);
        assertEquals(Arrays.asList(stored, stored, stored), stocked);
        assertEquals(Arrays.asList(cancellation, stored), saved);
        assertSame(stored, cancellation.getReferenceBill());
        assertTrue(stored.isCancelled());
        assertSame(cancellation, stored.getCancelledBill());
        assertEquals("typed reason", stored.getComments());
        assertResultViewShows(stored);
        assertOtherBillUntouched();
    }

    @Test
    public void aDirectIssueCancelChangesOnlyTheCheckedBill() {
        Bill stored = issue(1L, BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE, "issue comment");
        open(issue(1L, BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE, "typed reason"), stored);

        click("1", PharmacyBillSearch::cancelPharmacyDirectIssueToBht);

        assertEquals(Collections.singletonList("Cancelled"), faces.messages);
        assertEquals(Collections.singletonList(stored), stocked);
        assertEquals(Arrays.asList(cancellation, stored), saved);
        assertSame(stored, cancellation.getReferenceBill());
        assertTrue(stored.isCancelled());
        assertEquals("typed reason", stored.getComments());
        assertResultViewShows(stored);
        assertOtherBillUntouched();
    }

    @Test
    public void aReversalReversesOnlyTheCheckedBill() {
        Bill stored = issue(1L, BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE, "issue comment");
        open(issue(1L, BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE, "typed reason"), stored);

        click("1", PharmacyBillSearch::reversePharmacyDirectIssueToBht);

        assertEquals(Collections.singletonList(1L), reversed);
        assertTrue(stored.isCancelled());
        assertSame(cancellation, stored.getCancelledBill());
        assertResultViewShows(stored);
        assertOtherBillUntouched();
    }

    @Test
    public void aReversalFromAPageThatShowsAnotherBillDoesNothing() {
        Bill pageBill = issue(1L, BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE, "typed reason");
        Bill stored = issue(1L, BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE, "issue comment");
        open(pageBill, stored);

        String outcome = click("2", PharmacyBillSearch::reversePharmacyDirectIssueToBht);

        assertEquals(PharmacyBillSearch.BHT_ISSUE_CANCEL_REFUSED_OUTCOME, outcome);
        assertEquals(Collections.singletonList(ShownBillCheck.DIFFERENT_BILL_MESSAGE), faces.messages);
        assertTrue(reversed.isEmpty());
        assertTrue(saved.isEmpty());
        assertFalse(pageBill.isCancelled());
        // The stale page wrote its reason into the session bill; the stored one is put back.
        assertEquals("issue comment", pageBill.getComments());
    }
}
