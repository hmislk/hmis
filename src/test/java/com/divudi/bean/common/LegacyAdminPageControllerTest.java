package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.WebUser;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    private static LegacyAdminPageController real(boolean isLoggedIn, boolean withUser, boolean userHasId, boolean isAdmin) {
        LegacyAdminPageController c = new LegacyAdminPageController();
        c.sessionController = new SessionController() {
            @Override
            public boolean isLogged() {
                return isLoggedIn;
            }

            @Override
            public WebUser getLoggedUser() {
                if (!withUser) {
                    return null;
                }
                WebUser u = new WebUser();
                if (userHasId) {
                    u.setId(1L);
                }
                return u;
            }
        };
        c.webUserController = new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return isAdmin && "Admin".equals(privilege);
            }
        };
        c.webUserController.sessionController = c.sessionController;
        return c;
    }

    @Test
    void realGuardAcceptsOnlyNormalAdminLogin() {
        assertTrue(real(true, true, true, true).isAdminSession());
        // request-login state: user set, logged flag false
        assertFalse(real(false, true, true, true).isAdminSession());
        // no logged user
        assertFalse(real(true, false, true, true).isAdminSession());
        // user without id
        assertFalse(real(true, true, false, true).isAdminSession());
        // normal login, no Admin privilege
        assertFalse(real(true, true, true, false).isAdminSession());
        // logged out
        assertFalse(real(false, false, false, false).isAdminSession());
        // AdminManagingUsers alone is accepted through canManageUsers (see CanManageUsersGuardTest)
    }

    @Test
    void guardedAccessorsGiveNullAndIgnoreSettersWhenRefused() {
        LegacyAdminPageController c = notAdmin();
        // The delegates are null: any pass-through would throw.
        assertNull(c.getCurrentWebUser());
        assertNull(c.getDepartment());
        assertNull(c.getSelectedNodes());
        assertNull(c.getSelectedUser());
        assertNull(c.getCurrentInstitution());
        assertNull(c.getCurrentDepartment());
        assertNull(c.getCurrent());
        assertNull(c.getSelected());
        assertNull(c.getSelectedLight());
        assertNull(c.getSelectText());
        assertNull(c.getNewPassword());
        assertNull(c.getNewPasswordConfirm());
        assertNull(c.getCurrentUserName());
        assertNull(c.getCurrentUserPersonName());
        assertTrue(c.getInstitutions().isEmpty());
        c.setCurrentWebUser(null);
        c.setDepartment(null);
        c.setSelectedNodes(null);
        c.setSelectedUser(null);
        c.setCurrentInstitution(null);
        c.setCurrentDepartment(null);
        c.setCurrent(null);
        c.setSelected(null);
        c.setSelectedLight(null);
        c.setSelectText("x");
        c.setNewPassword("x");
        c.setNewPasswordConfirm("x");
    }
}
