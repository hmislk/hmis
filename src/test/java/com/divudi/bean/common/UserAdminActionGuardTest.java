package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.WebUser;
import org.junit.jupiter.api.Test;

/**
 * Hardening, tracked under #26862. A session without the user-management
 * privilege must run nothing in the user, role and privilege actions. The
 * facade fields stay null, so any call that got past the check would throw.
 */
class UserAdminActionGuardTest {

    private static WebUserController refusedSession() {
        WebUserController w = new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return false;
            }
        };
        w.sessionController = new SessionController() {
            @Override
            public boolean isLogged() {
                return true;
            }

            @Override
            public WebUser getLoggedUser() {
                WebUser u = new WebUser();
                u.setId(1L);
                return u;
            }

            @Override
            public Boolean getFirstLogin() {
                return Boolean.TRUE;
            }
        };
        return w;
    }

    @Test
    void refusedSessionRunsNothing() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            WebUserController w = refusedSession();
            int calls = 0;

            w.removeMultipleUsers();
            w.saveUser();
            w.cancelRetirement();
            w.delete();
            assertEquals("", w.saveNewUser());
            assertEquals("", w.forceChangePasswordOnNextLogin());
            assertEquals("", w.reverseChangePasswordOnNextLogin());
            calls += 7;

            WebUserRoleController r = new WebUserRoleController();
            r.webUserController = w;
            r.saveCurrent();
            r.deleteCurrent();
            r.removeRole(null);
            calls += 3;

            WebUserRoleUserController ru = new WebUserRoleUserController();
            ru.webUserController = w;
            ru.addUsers();
            ru.removeUserRole(null);
            calls += 2;

            UserPrivilageController p = new UserPrivilageController();
            p.webUserController = w;
            p.saveUserRolePrivileges();
            p.saveWebUserRolePrivileges();
            assertFalse(p.saveWebUserPrivileges(null, null, null));
            calls += 3;

            UserRoleManagementController m = new UserRoleManagementController();
            m.webUserController = w;
            m.saveUserRole();
            m.executeResetToDefaultRole();
            m.executeResetToSelectedRole();
            m.executeExpand();
            m.executeNarrow();
            m.executeBulk("EXPAND");
            calls += 6;

            assertEquals(calls, ctx.messages.size());
        } finally {
            ctx.uninstall();
        }
    }
}
