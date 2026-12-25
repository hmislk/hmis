package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.PagePrivilegeStubs;
import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.ConfigOption;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Hardening, tracked under #26862. Each action needs Admin or the privilege its
 * page or menu uses today: a user with exactly that privilege passes, a
 * logged-in user without it is refused.
 */
class PagePrivilegeGuardCommonTest {

    private static final String REFUSAL = "You are not allowed to do this. Log in as an administrator.";

    @Test
    void searchControllerRetireListedBills() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            SearchController c = new SearchController();
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("OpdBillSearch"));
            c.retireAlllistedBills();
            assertEquals(1, ctx.messages.size());
            assertEquals(REFUSAL, ctx.messages.get(0));
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("Search"));
            assertTrue(c.requireAdmin());
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("Admin"));
            assertTrue(c.requireAdmin());
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void itemFeeManagerRetireAllCcFees() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            ItemFeeManager c = new ItemFeeManager();
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("Search"));
            c.retireAllCollectingCentreItemFees();
            assertEquals(1, ctx.messages.size());
            assertEquals(REFUSAL, ctx.messages.get(0));
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("AdminPrices"));
            assertTrue(c.requireAdmin());
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("Admin"));
            assertTrue(c.requireAdmin());
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void configWritersAllowAdminInstitutionsAndRefuseOthers() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            ConfigOptionController c = new ConfigOptionController();
            c.sessionController = PagePrivilegeStubs.loggedInWith(Set.of()).getSessionController();
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("AdminManagingUsers"));
            c.saveOption(new ConfigOption());
            c.saveNewOption(null);
            assertNull(c.importOptionsFromCsv());
            assertEquals(3, ctx.messages.size());
            assertEquals(REFUSAL, ctx.messages.get(0));
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("AdminInstitutions"));
            assertTrue(c.requireAdmin());
            c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("Admin"));
            assertTrue(c.requireAdmin());
            assertEquals(3, ctx.messages.size());
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void isLoggedAdminOrNeedsALoginAndThePrivilege() {
        assertTrue(PagePrivilegeStubs.loggedInWith(Set.of("MergePatients")).isLoggedAdminOr("MergePatients"));
        assertFalse(PagePrivilegeStubs.loggedInWith(Set.of("Search")).isLoggedAdminOr("MergePatients"));
        assertFalse(PagePrivilegeStubs.loggedInWith(Set.of()).isLoggedAdminOr(null));
    }
}
