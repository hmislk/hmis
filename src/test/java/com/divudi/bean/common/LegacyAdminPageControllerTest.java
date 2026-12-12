package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.RecordingFacesContext;
import org.junit.jupiter.api.Test;

/**
 * The delegates are left null: if a wrapper reached one, the test would fail
 * with a NullPointerException.
 */
class LegacyAdminPageControllerTest {

    private static LegacyAdminPageController notAdmin() {
        return new LegacyAdminPageController() {
            @Override
            protected boolean isAdminSession() {
                return false;
            }
        };
    }

    @Test
    void refusedSessionRunsNoAction() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            LegacyAdminPageController c = notAdmin();
            c.removeUser();
            c.savePrivileges();
            c.fillUserPrivileges();
            c.addDepartmentForUser();
            c.delete();
            assertNull(c.navigateToListUsers());
            assertNull(c.navigateToManageUsers());
            assertNull(c.changeCurrentUserPassword());
            assertEquals(8, ctx.messages.size());
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void refusedSessionReadsNoData() {
        LegacyAdminPageController c = notAdmin();
        assertTrue(c.completeUser("a").isEmpty());
        assertTrue(c.getWebUseLights().isEmpty());
        assertTrue(c.getSelectedItems().isEmpty());
        assertTrue(c.getItems().isEmpty());
        assertTrue(c.getDepartments().isEmpty());
        assertNull(c.getRootTreeNode());
    }

    @Test
    void loggedOutSessionIsRefused() {
        LegacyAdminPageController c = new LegacyAdminPageController();
        assertTrue(c.completeUser("a").isEmpty());
    }
}
