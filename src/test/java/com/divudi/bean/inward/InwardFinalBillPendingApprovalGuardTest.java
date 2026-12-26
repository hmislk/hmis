package com.divudi.bean.inward;

import com.divudi.bean.PagePrivilegeStubs;
import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.dto.InwardFinalBillPendingApprovalDTO;
import com.divudi.core.entity.Bill;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #26804: every action of the Final Bills Pending Approval list, and the
 * approve actions it opens, checks the privilege on the server. The facades
 * and services stay null, so an action that got past its check would throw.
 */
public class InwardFinalBillPendingApprovalGuardTest {

    private static final String APPROVE = "InwardFinalBillApprove";
    private static final String VIEW_UNAPPROVED = "InwardFinalBillViewUnapproved";
    private static final String MANAGE = "InwardSettleFinalBill";
    private static final String LIST_PAGE = "/inward/inward_final_bills_pending_approval?faces-redirect=true";
    private static final String MANAGE_PAGE = "/inward/inward_final_bill_list?faces-redirect=true";

    private RecordingFacesContext ctx;

    @BeforeEach
    void installContext() {
        ctx = new RecordingFacesContext();
        ctx.requestParameters.put("pendingFinalBillId", "5");
        ctx.install();
    }

    @AfterEach
    void uninstallContext() {
        ctx.uninstall();
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException ex) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Set<String> held(String... privileges) {
        return new HashSet<>(Arrays.asList(privileges));
    }

    private static InwardSearch inwardSearch(WebUserController w) throws Exception {
        InwardSearch s = new InwardSearch();
        s.setWebUserController(w);
        return s;
    }

    private static InwardFinalBillPendingApprovalController controller(WebUserController w, InwardSearch s) throws Exception {
        InwardFinalBillPendingApprovalController c = new InwardFinalBillPendingApprovalController();
        set(c, "webUserController", w);
        set(c, "inwardSearch", s);
        if (s != null) {
            set(s, "inwardFinalBillPendingApprovalController", c);
        }
        return c;
    }

    private static Bill pendingFinalBill() {
        Bill b = new Bill();
        b.setId(5L);
        b.setBillType(BillType.InwardFinalBill);
        b.setBillTypeAtomic(BillTypeAtomic.INWARD_FINAL_BILL);
        return b;
    }

    @Test
    void viewOnlyUserCannotApprove() throws Exception {
        WebUserController w = PagePrivilegeStubs.loggedInWith(held(VIEW_UNAPPROVED));
        InwardSearch s = inwardSearch(w);
        InwardFinalBillPendingApprovalController c = controller(w, s);
        Bill b = pendingFinalBill();

        assertEquals("", c.navigateToApproveFinalBill());
        assertEquals("", s.navigateToApproveFinalBill(b));
        s.approveFinalBillVersion(b);

        assertNull(b.getApproveAt());
        assertNull(b.getApproveUser());
        assertFalse(s.isFinalBillApproveFromPendingList());
        assertEquals(Collections.nCopies(3, "You are not authorized to approve final bills"), ctx.messages);
    }

    @Test
    void userWithoutManagePrivilegeCannotOpenManageFinalBills() throws Exception {
        WebUserController w = PagePrivilegeStubs.loggedInWith(held(APPROVE, VIEW_UNAPPROVED));
        InwardFinalBillPendingApprovalController c = controller(w, inwardSearch(w));

        assertEquals("", c.navigateToManageFinalBills());
        assertEquals(Collections.singletonList("You are not authorized to manage final bills"), ctx.messages);
    }

    @Test
    void userWithNeitherPrivilegeSeesAndOpensNothing() throws Exception {
        WebUserController w = PagePrivilegeStubs.loggedInWith(held(MANAGE));
        InwardFinalBillPendingApprovalController c = controller(w, inwardSearch(w));
        List<InwardFinalBillPendingApprovalDTO> oldRows = new ArrayList<>();
        oldRows.add(new InwardFinalBillPendingApprovalDTO());
        set(c, "items", oldRows);

        assertTrue(c.getItems().isEmpty(), "rows left in the session must not show");
        assertEquals("", c.navigateToPendingApprovalList());
        assertEquals("", c.navigateToViewFinalBill());
        c.search();
        assertFalse(c.isSearched());
        assertTrue(c.getItems().isEmpty());
        assertEquals(3, ctx.messages.size());
    }

    @Test
    void approvePageGoesBackToWhereTheUserCameFrom() throws Exception {
        WebUserController w = PagePrivilegeStubs.loggedInWith(held(APPROVE));
        InwardSearch s = inwardSearch(w);
        controller(w, s);

        assertEquals(MANAGE_PAGE, s.navigateBackFromApproveFinalBill());

        s.setFinalBillApproveFromPendingList(true);
        assertEquals(LIST_PAGE, s.navigateBackFromApproveFinalBill());
        assertTrue(ctx.messages.isEmpty());
    }
}
