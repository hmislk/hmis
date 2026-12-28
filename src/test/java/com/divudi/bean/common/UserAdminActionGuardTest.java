package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.WebUser;
import java.util.ArrayList;
import java.util.List;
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

    private static final String REFUSAL = "You are not allowed to do this.";

    private static void assertRefused(RecordingFacesContext ctx, int expected) {
        assertEquals(expected, ctx.messages.size());
        for (String m : ctx.messages) {
            assertEquals(REFUSAL, m);
        }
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
            w.removeUser();
            assertEquals("", w.saveNewUser());
            assertEquals("", w.forceChangePasswordOnNextLogin());
            assertEquals("", w.reverseChangePasswordOnNextLogin());
            assertEquals("", w.changeCurrentUserPassword());
            w.addWebUserDashboard();
            w.removeWebUserDashboard();
            calls += 11;

            WebUserRoleController r = new WebUserRoleController();
            r.webUserController = w;
            r.saveCurrent();
            r.deleteCurrent();
            r.removeRole(null);
            r.save(null);
            calls += 4;

            WebUserRoleUserController ru = new WebUserRoleUserController();
            ru.webUserController = w;
            ru.addUsers();
            ru.removeUserRole(null);
            ru.save(null);
            calls += 3;

            UserPrivilageController p = new UserPrivilageController();
            p.webUserController = w;
            p.saveUserRolePrivileges();
            p.saveWebUserRolePrivileges();
            p.saveWebUserPrivileges();
            p.savePrivileges();
            assertFalse(p.saveWebUserPrivileges(null, null, null));
            p.clearUserAllDepartmentPrivileges(null, null);
            assertNull(p.addUserPrivilege(null, null, null));
            p.togglePrivilege("x");
            calls += 8;

            UserRoleManagementController m = new UserRoleManagementController();
            m.webUserController = w;
            m.saveUserRole();
            m.executeResetToDefaultRole();
            m.executeResetToSelectedRole();
            m.executeExpand();
            m.executeNarrow();
            m.executeBulk("EXPAND");
            calls += 6;

            UserDepartmentController d = new UserDepartmentController();
            d.webUserController = w;
            d.saveSelected();
            d.addRouteForUser();
            d.delete();
            d.addDepartmentForUser();
            calls += 4;

            UserRouteController rt = new UserRouteController();
            rt.webUserController = w;
            rt.saveSelected();
            rt.delete();
            rt.addRouteForUser();
            calls += 3;

            UserPaymentSchemeController ps = new UserPaymentSchemeController();
            ps.webUserController = w;
            ps.saveSelected();
            ps.delete();
            ps.addPaymentSchemeForUser();
            calls += 3;

            UserIconController ui = new UserIconController();
            ui.webUserController = w;
            ui.addUserIcon();
            ui.moveSelectedUserIconUp();
            ui.moveSelectedUserIconDown();
            ui.reOrderUserIcons();
            ui.save(null);
            ui.removeUserIcon();
            ui.saveIconsFromTree();
            calls += 7;

            UserRoleIconController ri = new UserRoleIconController();
            ri.webUserController = w;
            ri.addUserRoleIcon();
            ri.moveSelectedUserIconUp();
            ri.moveSelectedUserIconDown();
            ri.reOrderUserIcons();
            ri.save(null);
            ri.removeUserIcon();
            calls += 6;

            TriggerSubscriptionController ts = new TriggerSubscriptionController();
            ts.webUserController = w;
            ts.addUserSubscription();
            ts.moveSelectedUserSubscriptionUp();
            ts.moveSelectedUserSubscriptionDown();
            ts.reOrderUserSubscriptions();
            ts.save(null);
            ts.removeUserSubscription();
            calls += 6;

            UserRoleTriggerSubscriptionController rs = new UserRoleTriggerSubscriptionController();
            rs.webUserController = w;
            rs.addUserRoleSubscription();
            rs.moveSelectedUserSubscriptionUp();
            rs.moveSelectedUserSubscriptionDown();
            rs.reOrderUserSubscriptions();
            rs.save(null);
            rs.removeUserSubscription();
            calls += 6;

            assertRefused(ctx, calls);
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void bulkCodeFillersNeedAdmin() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            WebUserController w = refusedSession();
            w.addWebUserCodesFromUserNames();
            w.addStaffCodesFromUserCodes();
            w.addStaffStaffCodesFromCodes();
            assertRefused(ctx, 3);
        } finally {
            ctx.uninstall();
        }
    }

    private static SessionController firstInstall(long count, boolean failing) {
        return new SessionController() {
            @Override
            long countAllWebUsers() {
                if (failing) {
                    throw new IllegalStateException("query failed");
                }
                return count;
            }
        };
    }

    @Test
    void createFirstLoginRefusesWhenAnyUserRowExists() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            // Other fields are null: any create call would throw, so a null result means nothing ran.
            assertNull(firstInstall(1, false).createFirstLogin());
            assertNull(firstInstall(5, false).createFirstLogin());
            assertNull(firstInstall(0, true).createFirstLogin());
            assertRefused(ctx, 3);
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void createFirstLoginPassesTheCheckWhenNoUserRowExists() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            try {
                firstInstall(0, false).createFirstLogin();
            } catch (RuntimeException expectedBecauseNothingIsWired) {
                // the creation code ran and hit a null collaborator
            }
            assertTrue(ctx.messages.isEmpty());
        } finally {
            ctx.uninstall();
        }
    }
}
