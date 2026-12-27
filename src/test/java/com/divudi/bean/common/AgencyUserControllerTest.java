package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.InstitutionType;
import com.divudi.core.data.dto.AgencyUserDto;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.LoginsFacade;
import com.divudi.core.facade.WebUserFacade;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Issue #26714: the agency user list reads the institution from the logged
 * user, checks the privilege on the server and never exposes secrets.
 */
class AgencyUserControllerTest {

    private static final long OWN_AGENCY = 10L;
    private static final long OTHER_AGENCY = 20L;
    private static final long HOSPITAL = 30L;

    /** Records the institution id each user query asks for. */
    private static final class RecordingWebUserFacade extends WebUserFacade {

        final List<Object> askedInstitutionIds = new ArrayList<>();

        @Override
        public List<?> findLightsByJpql(String jpql, Map<String, Object> parameters) {
            askedInstitutionIds.add(parameters.get("iid"));
            List<AgencyUserDto> rows = new ArrayList<>();
            rows.add(new AgencyUserDto(1L, "agent.one", "Agent One", true, false));
            rows.add(new AgencyUserDto(2L, "agent.two", "Agent Two", false, false));
            return rows;
        }
    }

    private static final class StubLoginsFacade extends LoginsFacade {

        final List<Object> askedInstitutionIds = new ArrayList<>();
        final Date lastLogin = new Date(1_700_000_000_000L);

        @Override
        public List<Object[]> findAggregates(String jpql, Map<String, Object> parameters) {
            askedInstitutionIds.add(parameters.get("iid"));
            List<Object[]> rows = new ArrayList<>();
            rows.add(new Object[]{1L, lastLogin});
            return rows;
        }
    }

    private static final class StubInstitutionFacade extends InstitutionFacade {

        final Map<Long, Institution> store = new HashMap<>();

        @Override
        public Institution find(Object id) {
            return store.get(id);
        }
    }

    private static Institution institution(long id, InstitutionType type) {
        Institution i = new Institution();
        i.setId(id);
        i.setName("Institution " + id);
        i.setInstitutionType(type);
        return i;
    }

    private static AgencyUserController controller(Set<String> privileges, Long ownInstitutionId,
            RecordingWebUserFacade users, StubLoginsFacade logins) {
        StubInstitutionFacade institutions = new StubInstitutionFacade();
        institutions.store.put(OWN_AGENCY, institution(OWN_AGENCY, InstitutionType.Agency));
        institutions.store.put(OTHER_AGENCY, institution(OTHER_AGENCY, InstitutionType.OnlineBookingAgent));
        institutions.store.put(HOSPITAL, institution(HOSPITAL, InstitutionType.Company));

        AgencyUserController c = new AgencyUserController();
        c.webUserController = new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return privileges.contains(privilege);
            }
        };
        c.sessionController = new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                WebUser u = new WebUser();
                u.setId(99L);
                if (ownInstitutionId != null) {
                    Institution own = new Institution();
                    own.setId(ownInstitutionId);
                    u.setInstitution(own);
                }
                return u;
            }
        };
        c.webUserFacade = users;
        c.loginsFacade = logins;
        c.institutionFacade = institutions;
        return c;
    }

    @Test
    void agencyUserSeesOnlyOwnInstitution() {
        RecordingWebUserFacade users = new RecordingWebUserFacade();
        StubLoginsFacade logins = new StubLoginsFacade();
        AgencyUserController c = controller(Set.of(AgencyUserController.PRIVILEGE_OWN), OWN_AGENCY, users, logins);
        // A forged request value must not change the institution of the agency page
        c.setSelectedInstitutionId(OTHER_AGENCY);

        List<AgencyUserDto> rows = c.getOwnUsers();

        assertEquals(2, rows.size());
        assertEquals(Arrays.asList(OWN_AGENCY), users.askedInstitutionIds);
        assertEquals(Arrays.asList(OWN_AGENCY), logins.askedInstitutionIds);
        assertEquals("Institution " + OWN_AGENCY, c.getOwnInstitutionName());
    }

    @Test
    void agencyUserCannotUseTheAdminList() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            RecordingWebUserFacade users = new RecordingWebUserFacade();
            AgencyUserController c = controller(Set.of(AgencyUserController.PRIVILEGE_OWN), OWN_AGENCY, users,
                    new StubLoginsFacade());
            c.setSelectedInstitutionId(OTHER_AGENCY);

            c.listForSelectedInstitution();

            assertTrue(c.getAdminUsers().isEmpty());
            assertTrue(users.askedInstitutionIds.isEmpty());
            assertEquals(Arrays.asList(AgencyUserController.NOT_AUTHORIZED), ctx.messages);
            assertTrue(c.getAgencyInstitutions().isEmpty());
            assertNull(c.navigateToAdminAgencyUsers());
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void userWithoutPrivilegeSeesNothing() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            RecordingWebUserFacade users = new RecordingWebUserFacade();
            AgencyUserController c = controller(Set.of(), OWN_AGENCY, users, new StubLoginsFacade());

            assertFalse(c.isOwnAllowed());
            assertFalse(c.isAdminAllowed());
            assertTrue(c.getOwnUsers().isEmpty());
            assertNull(c.navigateToMyAgencyUsers());
            assertNull(c.navigateToAdminAgencyUsers());
            assertTrue(users.askedInstitutionIds.isEmpty());
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void ownListIsEmptyWhenOwnInstitutionIsNotAnAgency() {
        RecordingWebUserFacade users = new RecordingWebUserFacade();
        AgencyUserController c = controller(Set.of(AgencyUserController.PRIVILEGE_OWN), HOSPITAL, users,
                new StubLoginsFacade());

        assertTrue(c.getOwnUsers().isEmpty());
        assertNull(c.getOwnInstitutionName());
        assertTrue(users.askedInstitutionIds.isEmpty());
    }

    @Test
    void adminListsAnyAgencyButNotOtherInstitutions() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            RecordingWebUserFacade users = new RecordingWebUserFacade();
            AgencyUserController c = controller(Set.of(AgencyUserController.PRIVILEGE_ADMIN), null, users,
                    new StubLoginsFacade());

            c.setSelectedInstitutionId(OTHER_AGENCY);
            c.listForSelectedInstitution();
            assertEquals(2, c.getAdminUsers().size());
            assertEquals("Institution " + OTHER_AGENCY, c.getAdminInstitutionName());

            c.setSelectedInstitutionId(HOSPITAL);
            c.listForSelectedInstitution();
            assertTrue(c.getAdminUsers().isEmpty());

            c.setSelectedInstitutionId(null);
            c.listForSelectedInstitution();
            assertTrue(c.getAdminUsers().isEmpty());

            assertEquals(Arrays.asList(OTHER_AGENCY), users.askedInstitutionIds);
            assertEquals(Arrays.asList(AgencyUserController.SELECT_AGENCY, AgencyUserController.SELECT_AGENCY),
                    ctx.messages);
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void lastLoginIsSetAndMissingLoginStaysNull() {
        AgencyUserDto withLogin = new AgencyUserDto(1L, "a", "A", true, false);
        AgencyUserDto withoutLogin = new AgencyUserDto(2L, "b", "B", true, false);
        Date d = new Date(1_700_000_000_000L);
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{1L, d});
        rows.add(new Object[]{null, d});
        rows.add(new Object[]{3L, null});

        AgencyUserController.applyLastLogins(Arrays.asList(withLogin, withoutLogin), rows);

        assertEquals(d, withLogin.getLastLoginAt());
        assertNull(withoutLogin.getLastLoginAt());
    }

    @Test
    void activeStateNeedsActivatedAndNotRetired() {
        assertTrue(new AgencyUserDto(1L, "a", "A", true, false).isActive());
        assertFalse(new AgencyUserDto(1L, "a", "A", false, false).isActive());
        assertFalse(new AgencyUserDto(1L, "a", "A", true, true).isActive());
        assertFalse(new AgencyUserDto(1L, "a", "A", null, null).isActive());
        assertEquals("Inactive", new AgencyUserDto(1L, "a", "A", true, true).getStateLabel());
        assertEquals("Active", new AgencyUserDto(1L, "a", "A", true, false).getStateLabel());
    }

    @Test
    void dtoHasNoSecretFields() throws Exception {
        Set<String> names = new HashSet<>();
        for (PropertyDescriptor pd : Introspector.getBeanInfo(AgencyUserDto.class, Object.class).getPropertyDescriptors()) {
            names.add(pd.getName());
        }
        assertEquals(new HashSet<>(Arrays.asList("id", "userName", "displayName", "active", "stateLabel", "lastLoginAt")),
                names);
    }
}
