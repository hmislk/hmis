package com.divudi.bean.pharmacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.PagePrivilegeStubs;
import com.divudi.bean.RecordingFacesContext;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Hardening, tracked under #26862. Each action needs Admin or the privilege its
 * page uses today. The facade fields stay null, so a call that got past the
 * check would throw.
 */
class PagePrivilegeGuardTest {

    private static final String REFUSAL = "You are not allowed to do this. Log in as an administrator.";

    @Test
    void pharmacyItemExcelManager() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            PharmacyItemExcelManager c = new PharmacyItemExcelManager();
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("Search"));
            c.removeStoreItem();
            c.updateCancelGRN();
            c.resetFinalBillPaidValue();
            c.restCreditUsedAmount();
            c.resetMarginAndDiscountAndNetTotal();
            c.updateBillDeptID();
            assertEquals(6, ctx.messages.size());
            for (String m : ctx.messages) {
                assertEquals(REFUSAL, m);
            }
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("Reports"));
            assertTrue(c.requireAdmin());
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("Admin"));
            assertTrue(c.requireAdmin());
            assertFalse(ctx.messages.isEmpty());
        } finally {
            ctx.uninstall();
        }
    }

    private static java.util.List<String> List1(String s) {
        return java.util.List.of(s);
    }
}
