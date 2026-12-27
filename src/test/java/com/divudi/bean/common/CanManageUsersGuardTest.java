package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.WebUser;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CanManageUsersGuardTest {

    private static WebUserController user(boolean isLoggedIn, boolean withUser, boolean userHasId, Set<String> privileges) {
        WebUserController w = new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return privileges.contains(privilege);
            }
        };
        w.sessionController = new SessionController() {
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

            @Override
            public Boolean getFirstLogin() {
                return Boolean.TRUE;
            }
        };
        return w;
    }

    @Test
    void canManageUsersMatrix() {
        assertFalse(user(false, true, true, Set.of("Admin")).canManageUsers());
        assertFalse(user(true, false, true, Set.of("Admin")).canManageUsers());
        assertFalse(user(true, true, false, Set.of("Admin")).canManageUsers());
        assertFalse(user(true, true, true, Set.of()).canManageUsers());
        assertTrue(user(true, true, true, Set.of("Admin")).canManageUsers());
        assertTrue(user(true, true, true, Set.of("AdminManagingUsers")).canManageUsers());
    }

    @Test
    void unprivilegedDeleteAndSavePrivilegesRunNothing() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            WebUserController w = user(true, true, true, Set.of());
            UserDepartmentController d = new UserDepartmentController();
            d.webUserController = w;
            UserPrivilageController p = new UserPrivilageController();
            p.webUserController = w;
            // The facade fields are null: reaching any save or delete would throw.
            d.delete();
            d.addDepartmentForUser();
            p.savePrivileges();
            assertEquals(3, ctx.messages.size());
        } finally {
            ctx.uninstall();
        }
    }
}
