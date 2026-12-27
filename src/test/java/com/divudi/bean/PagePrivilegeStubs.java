package com.divudi.bean;

import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.entity.WebUser;
import java.util.Set;

/**
 * Hardening, tracked under #26862. Stubs for a logged-in session that holds
 * exactly the given privileges.
 */
public final class PagePrivilegeStubs {

    private PagePrivilegeStubs() {
    }

    public static WebUserController loggedInWith(Set<String> held) {
        WebUserController w = new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return held.contains(privilege);
            }
        };
        w.setSessionController(new SessionController() {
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
        });
        return w;
    }
}
