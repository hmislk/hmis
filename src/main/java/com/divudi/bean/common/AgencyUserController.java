package com.divudi.bean.common;

import com.divudi.core.data.InstitutionType;
import com.divudi.core.data.dto.AgencyUserDto;
import com.divudi.core.data.dto.InstitutionDto;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.LoginsFacade;
import com.divudi.core.facade.WebUserFacade;
import com.divudi.core.util.JsfUtil;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Read-only list of the users of an agency institution (issue #26714).
 * <p>
 * The agency page lists the users of the logged user's own institution. The
 * institution comes from the logged user on the server, never from the
 * request. The admin page lists the users of an agency institution that the
 * admin picks. Every action checks its privilege on the server. The rows are
 * {@link AgencyUserDto} objects, which never hold a password, a hash, an API
 * key or OTP data.
 */
@Named
@ViewScoped
public class AgencyUserController implements Serializable {

    private static final long serialVersionUID = 1L;

    static final String PRIVILEGE_OWN = "AgencyViewOwnUsers";
    static final String PRIVILEGE_ADMIN = "AdminViewAgencyUsers";
    static final String NOT_AUTHORIZED = "You are not authorized to view this list.";
    static final String SELECT_AGENCY = "Please select an agency.";

    /** Institution types that count as an agency for this list. */
    static final List<InstitutionType> AGENCY_TYPES = Collections.unmodifiableList(
            Arrays.asList(InstitutionType.Agency, InstitutionType.OnlineBookingAgent));

    @EJB
    WebUserFacade webUserFacade;
    @EJB
    LoginsFacade loginsFacade;
    @EJB
    InstitutionFacade institutionFacade;
    @Inject
    WebUserController webUserController;
    @Inject
    SessionController sessionController;

    private List<AgencyUserDto> ownUsers;
    private String ownInstitutionName;

    private List<InstitutionDto> agencyInstitutions;
    private Long selectedInstitutionId;
    private List<AgencyUserDto> adminUsers;
    private String adminInstitutionName;

    public AgencyUserController() {
    }

    // ---------------------------------------------------------------- navigation
    public String navigateToMyAgencyUsers() {
        if (!isOwnAllowed()) {
            JsfUtil.addErrorMessage(NOT_AUTHORIZED);
            return null;
        }
        return "/user_agency_users?faces-redirect=true";
    }

    public String navigateToAdminAgencyUsers() {
        if (!isAdminAllowed()) {
            JsfUtil.addErrorMessage(NOT_AUTHORIZED);
            return null;
        }
        return "/admin/agency_users?faces-redirect=true";
    }

    public boolean isOwnAllowed() {
        return webUserController != null && webUserController.hasPrivilege(PRIVILEGE_OWN);
    }

    public boolean isAdminAllowed() {
        return webUserController != null && webUserController.hasPrivilege(PRIVILEGE_ADMIN);
    }

    // ---------------------------------------------------------------- agency page
    /**
     * Users of the logged user's own institution. Loaded once for the view.
     */
    public List<AgencyUserDto> getOwnUsers() {
        if (ownUsers == null) {
            loadOwnUsers();
        }
        return ownUsers;
    }

    /**
     * Fills the list during page render, so it adds no message. The page shows
     * a text when the user has no privilege or no agency institution.
     */
    void loadOwnUsers() {
        ownUsers = new ArrayList<>();
        ownInstitutionName = null;
        if (!isOwnAllowed()) {
            return;
        }
        Institution own = ownAgencyInstitution();
        if (own == null) {
            return;
        }
        ownInstitutionName = own.getName();
        ownUsers = findUsers(own.getId());
    }

    /**
     * The logged user's own institution, read from the server session. Returns
     * null when it is not an agency institution.
     */
    Institution ownAgencyInstitution() {
        if (sessionController == null) {
            return null;
        }
        WebUser logged = sessionController.getLoggedUser();
        if (logged == null || logged.getInstitution() == null || logged.getInstitution().getId() == null) {
            return null;
        }
        Institution own = institutionFacade.find(logged.getInstitution().getId());
        if (!isAgency(own)) {
            return null;
        }
        return own;
    }

    public String getOwnInstitutionName() {
        if (ownUsers == null) {
            loadOwnUsers();
        }
        return ownInstitutionName;
    }

    // ---------------------------------------------------------------- admin page
    public List<InstitutionDto> getAgencyInstitutions() {
        if (agencyInstitutions == null) {
            agencyInstitutions = new ArrayList<>();
            if (!isAdminAllowed()) {
                return agencyInstitutions;
            }
            String jpql = "select new com.divudi.core.data.dto.InstitutionDto("
                    + "i.id, i.name, i.code, i.institutionCode, i.retired, i.inactive) "
                    + "from Institution i "
                    + "where i.retired = :ret "
                    + "and i.institutionType in :types "
                    + "order by i.name";
            Map<String, Object> m = new HashMap<>();
            m.put("ret", false);
            m.put("types", AGENCY_TYPES);
            List<InstitutionDto> found = (List<InstitutionDto>) institutionFacade.findLightsByJpql(jpql, m);
            if (found != null) {
                agencyInstitutions = found;
            }
        }
        return agencyInstitutions;
    }

    /**
     * Lists the users of the selected agency institution. The server checks
     * the admin privilege and that the institution is an agency.
     */
    public void listForSelectedInstitution() {
        adminUsers = new ArrayList<>();
        adminInstitutionName = null;
        if (!isAdminAllowed()) {
            JsfUtil.addErrorMessage(NOT_AUTHORIZED);
            return;
        }
        if (selectedInstitutionId == null) {
            JsfUtil.addErrorMessage(SELECT_AGENCY);
            return;
        }
        Institution selected = institutionFacade.find(selectedInstitutionId);
        if (!isAgency(selected)) {
            JsfUtil.addErrorMessage(SELECT_AGENCY);
            return;
        }
        adminInstitutionName = selected.getName();
        adminUsers = findUsers(selected.getId());
    }

    public List<AgencyUserDto> getAdminUsers() {
        return adminUsers;
    }

    public String getAdminInstitutionName() {
        return adminInstitutionName;
    }

    public Long getSelectedInstitutionId() {
        return selectedInstitutionId;
    }

    public void setSelectedInstitutionId(Long selectedInstitutionId) {
        this.selectedInstitutionId = selectedInstitutionId;
    }

    // ---------------------------------------------------------------- shared
    static boolean isAgency(Institution institution) {
        return institution != null
                && institution.getId() != null
                && AGENCY_TYPES.contains(institution.getInstitutionType());
    }

    /**
     * Users of one institution with their last login. Two queries: the users,
     * then the latest login time of each user.
     */
    List<AgencyUserDto> findUsers(Long institutionId) {
        if (institutionId == null) {
            return new ArrayList<>();
        }
        Map<String, Object> m = new HashMap<>();
        m.put("iid", institutionId);
        String jpql = "select new com.divudi.core.data.dto.AgencyUserDto("
                + "u.id, u.name, p.name, u.activated, u.retired) "
                + "from WebUser u "
                + "left join u.webUserPerson p "
                + "where u.institution.id = :iid "
                + "order by u.name";
        List<AgencyUserDto> users = (List<AgencyUserDto>) webUserFacade.findLightsByJpql(jpql, m);
        if (users == null || users.isEmpty()) {
            return new ArrayList<>();
        }
        String loginJpql = "select l.webUser.id, max(l.logedAt) "
                + "from Logins l "
                + "where l.webUser.institution.id = :iid "
                + "group by l.webUser.id";
        applyLastLogins(users, loginsFacade.findAggregates(loginJpql, new HashMap<>(m)));
        return users;
    }

    /**
     * Sets the last login time of each user from rows of {user id, max login
     * time}. A user without a row keeps a null time, which the page shows as
     * "Never".
     */
    static void applyLastLogins(List<AgencyUserDto> users, List<Object[]> rows) {
        if (users == null || rows == null) {
            return;
        }
        Map<Long, Date> lastLogins = new HashMap<>();
        for (Object[] row : rows) {
            if (row == null || row.length < 2 || !(row[0] instanceof Number) || !(row[1] instanceof Date)) {
                continue;
            }
            lastLogins.put(((Number) row[0]).longValue(), (Date) row[1]);
        }
        for (AgencyUserDto u : users) {
            if (u != null && u.getId() != null) {
                u.setLastLoginAt(lastLogins.get(u.getId()));
            }
        }
    }
}
