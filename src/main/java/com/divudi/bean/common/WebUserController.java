/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.common;

import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.hr.StaffController;
import com.divudi.core.data.AgencyDepartments;
import com.divudi.core.data.Dashboard;
import com.divudi.core.data.Privileges;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.WebUserDashboard;
import com.divudi.core.entity.WebUserPrivilege;
import com.divudi.core.entity.WebUserPasswordHistory;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.core.facade.WebUserDashboardFacade;
import com.divudi.core.facade.WebUserFacade;
import com.divudi.core.facade.WebUserPrivilegeFacade;
import com.divudi.core.facade.WebUserRoleFacade;
import com.divudi.core.facade.WebUserPasswordHistoryFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.bean.hr.StaffImageController;
import com.divudi.core.data.LoginPage;
import com.divudi.core.entity.UserNotification;
import com.divudi.core.entity.WebUserRole;
import com.divudi.core.entity.cashTransaction.Drawer;
import com.divudi.core.light.common.WebUserLight;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.event.FlowEvent;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class WebUserController implements Serializable {

    /**
     * EJBs
     */
    @EJB
    private WebUserFacade ejbFacade;
    @EJB
    WebUserRoleFacade roleFacade;
    @EJB
    private PersonFacade personFacade;
    @EJB
    private WebUserPrivilegeFacade webUserPrevilageFacade;
    @EJB
    private StaffFacade staffFacade;
    @EJB
    private WebUserDashboardFacade webUserDashboardFacade;
    @EJB
    private WebUserPasswordHistoryFacade webUserPasswordHistoryFacade;

    /**
     * Controllers
     */
    @Inject
    SessionController sessionController;
    @Inject
    SecurityController securityController;
    @Inject
    private UserPaymentSchemeController userPaymentSchemeController;
    @Inject
    private UserDepartmentController userDepartmentController;
    @Inject
    private DepartmentController departmentController;
    @Inject
    private StaffController staffController;
    @Inject
    private UserPrivilageController userPrivilageController;
    @Inject
    UserIconController userIconController;
    @Inject
    private TwoFactorAuthController twoFactorAuthController;
    @Inject
    TriggerSubscriptionController triggerSubscriptionController;
    @Inject
    UserNotificationController userNotificationController;
    @Inject
    WebUserRoleUserController webUserRoleUserController;
    @Inject
    private DrawerController drawerController;
    @Inject
    StaffImageController staffImageController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    WebUserRoleController webUserRoleController;
    @Inject
    private UserRoleManagementController userRoleManagementController;

    /**
     * Class Variables
     */
    List<WebUser> items;
    List<WebUser> searchItems;
    private WebUser current;
    private Long baselineUserId;
    private boolean baselineServiceAccount;
    private WebUser selected;
    private WebUserLight selectedLight;
    String selectText = "";
    List<Department> departments;
    List<Institution> institutions;
    @EJB
    private DepartmentFacade departmentFacade;
    @EJB
    private InstitutionFacade institutionFacade;
    private Institution institution;
    private Institution site;
    private Department department;
    private Privileges[] currentPrivilegeses;
    Speciality speciality;
    List<WebUserPrivilege> userPrivileges;
    private List<WebUser> webUsers;
    List<WebUserLight> itemsToRemove;
    private List<WebUserLight> webUseLights;

    Staff staff;
    boolean createOnlyUser = false;
    boolean createOnlyUserForExsistingUser = false;
    private String newPassword;
    private String newPasswordConfirm;

    private Dashboard dashboard;
    private WebUserDashboard webUserDashboard;
    private List<WebUserDashboard> webUserDashboards;
    private int manageDiscountIndex;
    private int manageUsersIndex;
    private List<Department> departmentsOfSelectedUsersInstitution;

    private WebUserRole webUserRole;

    private LoginPage loginPage;

    private boolean grantAllPrivilegesToAllUsersForTesting = false;

    private boolean skipDevelopersPrivilege = true;

    private List<UserNotification> userNotifications;
    private int userNotificationCount;
    private String output;

    public String navigateToRemoveMultipleUsers() {
        return "/admin/users/user_remove_multiple?faces-redirect=true";
    }

    public String navigateToManageUsersWithoutStaff() {
        fillLightUsersWithoutStaff();
        return "/admin/users/user_list_without_staff?faces-redirect=true";
    }

    public void removeMultipleUsers() {
        if (!canManageUsers()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return;
        }
        if (itemsToRemove == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return;
        }
        if (itemsToRemove.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing selected");
            return;
        }
        for (WebUserLight s : itemsToRemove) {
            if (s.getId() == null) {
                continue;
            }
            WebUser twu = getFacade().find(s.getId());
            if (twu == null) {
                continue;
            }
            twu.setRetired(true);
            twu.setRetireComments("Bulk Remove");
            twu.setRetirer(getSessionController().getLoggedUser());
            try {
                getFacade().edit(twu);
            } catch (Exception e) {
            }
        }
        itemsToRemove = null;
        fillLightUsers();
    }

    public void updateWebUser(WebUser webUser) {
        personFacade.edit(webUser.getWebUserPerson());
        staffFacade.edit(webUser.getStaff());
    }

    public void createWebUserDrawers() {
        String sql = "select c from WebUser c "
                + " where c.retired=false "
                + " c.drawer is not null "
                + " order by c.drawer.name,c.webUserPerson.name";
        webUsers = getFacade().findByJpql(sql);
    }

    public List<Department> getInstitutionDepatrments() {
        List<Department> d;
        if (getInstitution() == null) {
            return new ArrayList<>();
        } else {
            String sql = "Select d From Department d where d.retired=false and d.institution.id=" + getInstitution().getId();
            d = getDepartmentFacade().findByJpql(sql);
        }
        return d;
    }

    public void save(WebUser wu) {
        if (wu.getId() == null) {
            getFacade().create(wu);
        } else {
            getFacade().edit(wu);
        }
    }

    public WebUser findWebUserById(Long userID) {
        if (userID == null) {
            return null;
        } else {
            return getFacade().find(userID);
        }
    }

    public String findWebUserNameWithTitleById(Long userID) {
        WebUser user = findWebUserById(userID);
        if (user == null || user.getWebUserPerson() == null) {
            return "";
        }
        return user.getWebUserPerson().getNameWithTitle();
    }

    /**
     * Service account, 2FA Required and Allow SMS may be changed (or set on a
     * new user) only by a user with the user-management privilege. Without it
     * the flags go back to their stored values (false for a new user) and a
     * message is shown.
     */
    void refuseProtectedFlagsWithoutPrivilege(boolean wasTwoFactorRequired, boolean wasTwoFactorSmsAllowed, boolean wasServiceAccount) {
        if ((wasTwoFactorRequired != current.isTwoFactorRequired() || wasTwoFactorSmsAllowed != current.isTwoFactorSmsAllowed()
                || wasServiceAccount != current.isServiceAccount())
                && !hasPrivilege(Privileges.AdminManagingUsers.name())) {
            current.setTwoFactorRequired(wasTwoFactorRequired);
            current.setTwoFactorSmsAllowed(wasTwoFactorSmsAllowed);
            current.setServiceAccount(wasServiceAccount);
            JsfUtil.addErrorMessage("Two-factor settings were not changed. You do not have the privilege to manage users.");
        }
    }

    public void saveUser() {
        if (!canManageUsers()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return;
        }
        if (current == null) {
            return;
        }
        // Load the stored state before the Person is merged: Person.webUser cascades, so the merge can write the WebUser first
        WebUser saved = (current.getId() == null || current.getId() == 0) ? null : getFacade().find(current.getId());
        boolean activationChanged = saved != null && saved.isActivated() != current.isActivated();
        boolean wasTwoFactorRequired = saved != null && saved.isTwoFactorRequired();
        boolean wasTwoFactorSmsAllowed = saved != null && saved.isTwoFactorSmsAllowed();
        boolean wasServiceAccount = saved != null && saved.isServiceAccount();
        if (saved != null) {
            keepStoredServiceAccountUnlessChangedHere(wasServiceAccount);
        }
        boolean openSetupWindowAfterSave = false;
        // Manage User is reached only with this privilege, but a form can be posted without the menu; check it here,
        // before the Person merge below (Person.webUser cascades) can write the submitted flags. A new user counts
        // as "was off" for every flag, so creating a user with a flag ticked needs the privilege too.
        refuseProtectedFlagsWithoutPrivilege(wasTwoFactorRequired, wasTwoFactorSmsAllowed, wasServiceAccount);
        // webUserPerson has no cascade, so Contact fields (email, mobile) must be saved on the Person itself
        Person person = current.getWebUserPerson();
        if (person != null) {
            if (person.getId() == null) {
                getPersonFacade().create(person);
            } else {
                getPersonFacade().edit(person);
            }
        }
        if (current.getId() == null || current.getId() == 0) {
            if (current.isTwoFactorRequired()) {
                if (!twoFactorAuthController.hasUsableStaffMobile(current)) {
                    current.setTwoFactorRequired(false);
                    JsfUtil.addErrorMessage("2FA was not set to Required: the staff record has no valid mobile number. Add it, then tick Required on Manage User.");
                } else {
                    // Inserted together with the user
                    current.setTwoFactorSetupWindowStartedAt(new Date());
                }
            }
            getFacade().create(current);
            if (current.isTwoFactorRequired()) {
                twoFactorAuthController.logRequiredChange(current, false);
                twoFactorAuthController.logSetupWindowOpened(current);
            }
            if (current.isServiceAccount()) {
                // New user: was=false, so this writes the audit row for the flag
                twoFactorAuthController.saveServiceAccountFlag(current, false);
            }
            // The user now exists: later saves of this form compare against what was just stored
            rememberServiceAccountBaseline();
            JsfUtil.addSuccessMessage("Saved");
        } else {
            // Authenticator enrollment is written only by TwoFactorAuthController; don't let a stale copy overwrite it
            TwoFactorAuthController.copyEnrollment(saved, current);
            if (current.isTwoFactorRequired() && !wasTwoFactorRequired) {
                if (!twoFactorAuthController.hasUsableStaffMobile(current)) {
                    // Set-up is proved by an SMS to the staff-record mobile; without it the user could never set up
                    current.setTwoFactorRequired(false);
                    JsfUtil.addErrorMessage("2FA was not set to Required: the staff record of " + current.getName()
                            + " has no valid mobile number. Add the mobile number to the staff record first.");
                } else {
                    openSetupWindowAfterSave = true;
                }
            }
            // activatedAt records the last activation-state change, so it is also the inactive date (#25078)
            if (activationChanged) {
                current.setActivatedAt(new Date());
                current.setActivator(getSessionController().getLoggedUser());
            }
            getFacade().edit(current);
            if (wasTwoFactorRequired != current.isTwoFactorRequired() || wasTwoFactorSmsAllowed != current.isTwoFactorSmsAllowed()) {
                // The two flags are insert-only on the entity, so edit() does not write them
                twoFactorAuthController.saveAdminFlags(current, openSetupWindowAfterSave);
            }
            if (wasTwoFactorRequired != current.isTwoFactorRequired()) {
                twoFactorAuthController.logRequiredChange(current, wasTwoFactorRequired);
            }
            if (wasTwoFactorSmsAllowed != current.isTwoFactorSmsAllowed()) {
                twoFactorAuthController.logSmsAllowedChange(current, wasTwoFactorSmsAllowed);
            }
            // Insert-only on the entity, so edit() does not write it
            twoFactorAuthController.saveServiceAccountFlag(current, wasServiceAccount);
            rememberServiceAccountBaseline();
            JsfUtil.addSuccessMessage("Updated");
        }
    }

    /**
     * Hardening, tracked under #26862. True only for a normal web login whose user has the Admin privilege.
     */
    public boolean isLoggedAdmin() {
        return getSessionController().isLogged()
                && getSessionController().getLoggedUser() != null
                && getSessionController().getLoggedUser().getId() != null
                && hasPrivilege("Admin");
    }

    /**
     * Hardening, tracked under #26862. True for a normal web login whose user
     * has the Admin privilege or the given privilege (the one the page uses).
     */
    public boolean isLoggedAdminOr(String privilege) {
        if (!getSessionController().isLogged()
                || getSessionController().getLoggedUser() == null
                || getSessionController().getLoggedUser().getId() == null) {
            return false;
        }
        return hasPrivilege("Admin") || (privilege != null && hasPrivilege(privilege));
    }

    /**
     * Hardening, tracked under #26862. True for a normal web login with the
     * Admin or AdminManagingUsers privilege.
     */
    public boolean canManageUsers() {
        if (!getSessionController().isLogged()
                || getSessionController().getLoggedUser() == null
                || getSessionController().getLoggedUser().getId() == null) {
            return false;
        }
        return hasPrivilege("Admin") || hasPrivilege("AdminManagingUsers");
    }

    public void removeUser() {
        if (!canManageUsers()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return;
        }
        if (selected == null) {
            JsfUtil.addErrorMessage("Select a user to remove");
            return;
        }
        selected.getWebUserPerson().setRetired(true);
        selected.getWebUserPerson().setRetirer(getSessionController().getLoggedUser());
        selected.getWebUserPerson().setRetiredAt(Calendar.getInstance().getTime());
        getPersonFacade().edit(selected.getWebUserPerson());
// selected.setName(selected.getId().toString()); 
// ❌ This line is incorrect and should not be used.
// ⚠️ The username should never be altered during the retirement process.
// ✅ Preserving the original username is essential to:
//    - Prevent conflicts if a new user is later created with the same username.
//    - Allow reactivation of the same user by reversing the retirement, if needed.
        selected.setRetired(true);
        selected.setRetirer(getSessionController().getLoggedUser());
        selected.setRetiredAt(Calendar.getInstance().getTime());
        getFacade().edit(selected);
        selected = null;
        fillLightUsers();
        JsfUtil.addErrorMessage("User Removed");
    }

    public void cancelRetirement() {
        if (!canManageUsers()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return;
        }
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a retired user to revert.");
            return;
        }
        selected.getWebUserPerson().setRetired(false);
        getPersonFacade().edit(selected.getWebUserPerson());
        selected.setRetired(false);
        getFacade().edit(selected);
        selected = null;
        fillLightUsers();
        JsfUtil.addSuccessMessage("Retirement successfully reverted.");
    }

    public List<WebUser> completeUser(String qry) {
        List<WebUser> a = null;
        if (qry != null) {
            String jpql = "select c from WebUser c"
                    + " where c.retired=false"
                    + " and  ("
                    + " c.webUserPerson.name like :q"
                    + " or "
                    + " c.code like :q"
                    + " or"
                    + " c.name like :q"
                    + " )"
                    + " order by c.webUserPerson.name";
            java.util.Map<String, Object> m = new java.util.HashMap<>();
            m.put("q", "%" + qry.toUpperCase() + "%");
            a = getFacade().findByJpql(jpql, m);
        }
        if (a == null) {
            a = new ArrayList<>();
        }
        return a;
    }

    public void setUserPrivileges(List<WebUserPrivilege> userPrivileges) {
        this.userPrivileges = userPrivileges;
    }

    public StaffFacade getStaffFacade() {
        return staffFacade;
    }

    public void setStaffFacade(StaffFacade staffFacade) {
        this.staffFacade = staffFacade;
    }

    public boolean hasPrivilege(String privilege) {
        boolean hasPri = false;
        if (isGrantAllPrivilegesToAllUsersForTesting()) {
            return true;
        }
        if (configOptionApplicationController.getBooleanValueByKey("Disabling Developers Privileges in the System", true)) {
            if (privilege.equalsIgnoreCase("Developers")) {
                return false;
            }
        }

        if (getSessionController().getLoggedUser() == null) {
            return hasPri;
        }

        if (getSessionController().getLoggedUser().getId() == null) {
            return hasPri;
        }

        for (WebUserPrivilege w : getSessionController().getUserPrivileges()) {
            Privileges p;
            try {
                p = Privileges.valueOf(privilege);
            } catch (Exception e) {
                return hasPri;
            }
            if (w.getPrivilege() != null && UserPrivilageController.isSamePrivilege(w.getPrivilege(), p)) {
                hasPri = true;
                return hasPri;
            }
        }
        return hasPri;
    }

    /**
     * Check if a specific user has a specific privilege in a specific department
     * Used by admin interfaces to check privileges for other users
     */
    public boolean checkPrivilege(WebUser user, String privilegeName, Department department) {
        if (user == null || privilegeName == null || department == null) {
            return false;
        }

        if (isGrantAllPrivilegesToAllUsersForTesting()) {
            return true;
        }

        try {
            Privileges privilege = Privileges.valueOf(privilegeName);

            // Query WebUserPrivilege table to check if this user has this privilege in this department
            String jpql = "select w from WebUserPrivilege w where w.webUser=:user and w.privilege=:privilege and w.department=:dept and w.retired=:retired";
            Map<String, Object> params = new HashMap<>();
            params.put("user", user);
            params.put("privilege", privilege);
            params.put("dept", department);
            params.put("retired", false);

            WebUserPrivilege wup = getWebUserPrevilageFacade().findFirstByJpql(jpql, params);
            return wup != null;

        } catch (IllegalArgumentException e) {
            // Invalid privilege name
            return false;
        } catch (Exception e) {
            // Any other error
            return false;
        }
    }

    public Speciality getSpeciality() {
        return speciality;
    }

    public void setSpeciality(Speciality speciality) {
        this.speciality = speciality;
    }

    public List<Department> getDepartments() {
        if (departments == null) {
            String sql;
            if (getInstitution() != null && getInstitution().getId() != null) {
                sql = "select d from Department d where d.retired=false and d.institution.id = " + getInstitution().getId();
                departments = getDepartmentFacade().findByJpql(sql);
            }
        }
        if (departments == null) {
            departments = new ArrayList<>();
        }
        return departments;
    }

    public void setDepartments(List<Department> departments) {
        this.departments = departments;
    }

    public List<Institution> getInstitutions() {
        if (institutions == null) {
            String sql;
            sql = "select i from Institution i where i.retired=false order by i.name";
            institutions = getInstitutionFacade().findByJpql(sql);
        }
        return institutions;
    }

    public void setInstitutions(List<Institution> institutions) {
        this.institutions = institutions;
        departments = null; // This line is essential. Othervice departments will not be refreshed when institution is changed

    }
    boolean skip;

    public String onFlowProcess(FlowEvent event) {
        if (skip) {
            skip = false;   //reset in case user goes back
            return "confirm";
        } else {
            return event.getNewStep();
        }
    }

    public boolean isSkip() {
        return skip;
    }

    public void setSkip(boolean skip) {
        this.skip = skip;
    }

    public WebUserController() {
    }

    public List<WebUser> getItems() {
        if (items == null) {
            items = getFacade().findByJpql("Select d From WebUser d where d.retired = false order by d.webUserPerson.name");
            dycryptName();
        }

        return items;
    }

    private void dycryptName() {
        List<WebUser> temp = items;

        for (int i = 0; i < temp.size(); i++) {
            WebUser w = temp.get(i);
            w.setName((w.getName()).toLowerCase());
            temp.set(i, w);
        }

        items = temp;
    }

    public void setItems(List<WebUser> items) {
        this.items = items;
    }

    public WebUser getCurrent() {
        if (current == null) {
            WebUser fresh = new WebUser();
            fresh.setWebUserPerson(new Person());
            setCurrent(fresh);
        }
        return current;
    }

    public void setCurrent(WebUser current) {

        this.current = current;
        rememberServiceAccountBaseline();
    }

    /**
     * Remembers the stored Service account value as it was when this admin
     * opened the user, so saveUser can tell a change made in this edit session
     * from a stale copy of a value another admin has since changed (#25868).
     */
    private void rememberServiceAccountBaseline() {
        baselineUserId = current == null ? null : current.getId();
        baselineServiceAccount = current != null && current.isServiceAccount();
    }

    /**
     * Service account value to treat as stored when saving: the value from the
     * database unless this admin changed the checkbox since opening the user.
     * Returns the database value to keep, or the submitted value to write.
     */
    void keepStoredServiceAccountUnlessChangedHere(boolean storedNow) {
        // Another admin may have changed the flag since this page was opened; only an edit made here may overwrite it
        boolean openedWith = (baselineUserId != null && baselineUserId.equals(current.getId())) ? baselineServiceAccount : storedNow;
        current.setServiceAccount(resolveServiceAccountToSave(current.isServiceAccount(), openedWith, storedNow));
    }

    static boolean resolveServiceAccountToSave(boolean submitted, boolean openedWith, boolean storedNow) {
        return submitted != openedWith ? submitted : storedNow;
    }

    private WebUserFacade getFacade() {
        return ejbFacade;
    }

    private void recreateModel() {
        items = null;
    }

    public void prepareAdd() {
        setCurrent(new WebUser());
    }

    public String navigateToAddNewUser() {
        setCurrent(new WebUser());
        getCurrent().setActivated(true);
        Person p = new Person();
        getCurrent().setWebUserPerson(p);
        setSpeciality(null);
        currentPrivilegeses = null;
        createOnlyUser = false;
        createOnlyUserForExsistingUser = false;
        staff = null;
        department = null;
        institution = null;
        loginPage = null;
        webUserRoleController.setActivatediItems(null);
        return "/admin/users/user_add_new?faces-redirect=true";
    }

    public SecurityController getSecurityController() {
        return securityController;
    }

    public void setSecurityController(SecurityController securityController) {
        this.securityController = securityController;
    }

    public Boolean userNameAvailable(String userName) {
        boolean available = false;
        String j;
        j = "select w from WebUser w where w.retired=false";
        List<WebUser> allUsers = getFacade().findByJpql(j);
        if (allUsers == null) {
            return false;
        }
        for (WebUser w : allUsers) {

            if (userName != null && w != null && w.getName() != null) {
                if (userName.equalsIgnoreCase((w.getName()))) {
                    //////// // System.out.println("Ift");
                    available = true;
                    return available;// ok. that is may be the issue. we will try with it ok
                }
            }
        }
        return available;
    }

    public String saveNewUser() {
        if (!canManageUsers()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return "";
        }
        if (current == null) {
            JsfUtil.addErrorMessage("Nothing to save");
            return "";
        }
        if (createOnlyUserForExsistingUser && getStaff() == null) {
            JsfUtil.addErrorMessage("Select Staff");
            return "";
        }
        if (userNameAvailable(getCurrent().getName())) {
            JsfUtil.addErrorMessage("User name already exists. Plese enter another user name");
            return "";
        }
        if(webUserRole != null){
            if(!webUserRole.isActivated()){
                JsfUtil.addErrorMessage("Selected UserRole is Deactivated.");
            return "";
            }
        }
        
        getCurrent().setActivated(true);
        getCurrent().setActivatedAt(new Date());
        getCurrent().setActivator(getSessionController().getLoggedUser());
        getCurrent().getWebUserPerson().setCreatedAt(new Date());
        getCurrent().getWebUserPerson().setCreater(getSessionController().getLoggedUser());

        getCurrent().setLoginPage(loginPage);
        refuseProtectedFlagsWithoutPrivilege(false, false, false);

        if (site != null) {
            getCurrent().setSite(site);
        } else {
            getCurrent().setSite(sessionController.getLoggedSite());
        }

        if (!createOnlyUserForExsistingUser && AgencyDepartments.appliesTo(getInstitution())
                && !assignAgencyDepartment(getInstitution())) {
            JsfUtil.addErrorMessage("Select Department");
            return "";
        }

        getPersonFacade().create(getCurrent().getWebUserPerson());
        if (createOnlyUserForExsistingUser) {
            getCurrent().getWebUserPerson().setName(getStaff().getPerson().getName());
            getCurrent().getWebUserPerson().setAddress(getStaff().getPerson().getAddress());
            getCurrent().getWebUserPerson().setMobile(getStaff().getPerson().getMobile());
            getPersonFacade().edit(getCurrent().getWebUserPerson());
            getCurrent().setCode(getStaff().getCode());
            getCurrent().setStaff(getStaff());
            if (getStaff().getWorkingDepartment() != null) {
                getCurrent().setInstitution(getStaff().getWorkingDepartment().getInstitution());
                getCurrent().setDepartment(getStaff().getWorkingDepartment());
            } else {
                getCurrent().setInstitution(sessionController.getInstitution());
                getCurrent().setDepartment(sessionController.getDepartment());
            }

        } else {
            getCurrent().setInstitution(getInstitution() != null ? getInstitution() : sessionController.getInstitution());
            getCurrent().setDepartment(getDepartment() != null ? getDepartment() : sessionController.getDepartment());
            if (!createOnlyUser) {
                Staff staff = new Staff();
                //Save Staff
                staff.setPerson(getCurrent().getWebUserPerson());
                staff.setCreatedAt(Calendar.getInstance().getTime());
                staff.setDepartment(getCurrent().getDepartment());
                staff.setWorkingDepartment(getCurrent().getDepartment());
                staff.setInstitution(getCurrent().getInstitution());
                staff.setSpeciality(speciality);
                staff.setCode(getCurrent().getCode());
                getStaffFacade().create(staff);
                getCurrent().setStaff(staff);
            }
        }

        //Save Web User
        getCurrent().setCreatedAt(new Date());
        getCurrent().setCreater(sessionController.getLoggedUser());
        getCurrent().setName((getCurrent().getName()));
        getCurrent().setWebUserPassword(getSecurityController().hashAndCheck(getCurrent().getWebUserPassword()));
        if (getCurrent().isTwoFactorRequired()) {
            if (!twoFactorAuthController.hasUsableStaffMobile(getCurrent())) {
                getCurrent().setTwoFactorRequired(false);
                JsfUtil.addErrorMessage("2FA was not set to Required: the staff record has no valid mobile number. Add it, then tick Required on Manage User.");
            }
        }
        if (getCurrent().isTwoFactorRequired()) {
            // Inserted together with the user
            getCurrent().setTwoFactorSetupWindowStartedAt(new Date());
        }
        getFacade().create(getCurrent());
        if (getCurrent().isServiceAccount()) {
            // New user: was=false, so this writes the audit row for the flag
            twoFactorAuthController.saveServiceAccountFlag(getCurrent(), false);
        }
        if (getCurrent().isTwoFactorRequired()) {
            twoFactorAuthController.logRequiredChange(getCurrent(), false);
            twoFactorAuthController.logSetupWindowOpened(getCurrent());
        }
        if (getCurrent().isTwoFactorSmsAllowed()) {
            twoFactorAuthController.logSmsAllowedChange(getCurrent(), false);
        }
        if (createOnlyUser) {
            JsfUtil.addSuccessMessage("Add New User Only");
        } else if (createOnlyUserForExsistingUser) {
            JsfUtil.addSuccessMessage("Add New User To Exsisting Staff");
        } else {
            JsfUtil.addSuccessMessage("Add New User & Staff");
        }

        if (webUserRole != null) {
            //Added the Current Department for Permission
            userDepartmentController.setSelectedUser(current);
            userDepartmentController.setCurrentDepartment(department);
            userDepartmentController.addDepartmentForUser();

            //Add Permission to Web User From User Role
            webUserRoleUserController.getCurrent().setWebUser(current);
            webUserRoleUserController.getCurrent().setWebUserRole(webUserRole);
            webUserRoleUserController.getCurrent().setWebUser(current);
            webUserRoleUserController.setDepartment(department);
            webUserRoleUserController.fillUsers();
            webUserRoleUserController.addUsers();
        }
        recreateModel();
        selectText = "";
        return navigateToListUsers();
    }

    /**
     * Sets the department of a new agency user, creating the agency's
     * department if it has none (issue #26964).
     *
     * @return false when the administrator has to choose a department
     */
    private boolean assignAgencyDepartment(Institution agency) {
        Map<String, Object> params = new HashMap<>();
        params.put("ins", agency);
        List<Department> existing = AgencyDepartments.usable(getDepartmentFacade().findByJpql(
                "select d from Department d where d.retired=false and d.institution=:ins "
                + "and TYPE(d) <> Route order by d.id", params));
        Department chosen = AgencyDepartments.choose(agency, getDepartment(), existing);
        if (chosen == null) {
            if (!existing.isEmpty()) {
                return false;
            }
            chosen = AgencyDepartments.newFor(agency, sessionController.getLoggedUser());
            getDepartmentFacade().create(chosen);
            departmentController.refreshData();
        }
        department = chosen;
        return true;
    }

    public void onlyAddStaffListner() {
        createOnlyUserForExsistingUser = false;
    }

    public void onlyAddStaffForExsistingUserListner() {
        createOnlyUser = false;
    }

    public List<WebUser> getToApproveUsers() {
        String temSQL;
        temSQL = "SELECT u FROM WebUser u WHERE u.retired=false AND u.activated=false";
        return getEjbFacade().findByJpql(temSQL);
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public WebUserFacade getEjbFacade() {
        return ejbFacade;
    }

    public void setEjbFacade(WebUserFacade ejbFacade) {
        this.ejbFacade = ejbFacade;
    }

    public WebUserRoleFacade getRoleFacade() {
        return roleFacade;
    }

    public void setRoleFacade(WebUserRoleFacade roleFacade) {
        this.roleFacade = roleFacade;
    }

    public List<WebUser> getSearchItems() {
        if (searchItems == null) {
            if (selectText.isEmpty()) {
                searchItems = getFacade().findAll("name", true);
            } else {
                searchItems = getFacade().findAll("name", "%" + selectText + "%",
                        true);
                if (!searchItems.isEmpty()) {
                    setCurrent(searchItems.get(0));
                } else {
                    setCurrent(null);
                }
            }
        }
        return searchItems;
    }

    public void setSearchItems(List<WebUser> searchItems) {
        this.searchItems = searchItems;
    }

    public void delete() {
        if (!canManageUsers()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return;
        }
        if (current != null) {
            current.setRetired(true);
            current.setRetiredAt(new Date());
            current.setRetirer(sessionController.getLoggedUser());
            getFacade().edit(current);
            JsfUtil.addSuccessMessage("Deleted Successful");
        } else {
            JsfUtil.addErrorMessage("Nothing To Delete");
        }
        recreateModel();
        getItems();
        setCurrent(null);
    }

    public String navigateToListUsers() {
        fillLightUsers();
        selectedLight = null;
        return "/admin/users/user_list?faces-redirect=true";
    }

    public String navigateToListRetiredUsers() {
        fillLightUsersRetired();
        return "/admin/users/user_list_retired?faces-redirect=true";
    }

    private void fillLightUsers() {
        HashMap<String, Object> m = new HashMap<>();
        String jpql;
        jpql = "Select new com.divudi.core.light.common.WebUserLight("
                + "wu.name, "
                + "wu.webUserPerson.name, "
                + "wu.id, "
                + "wu.code, "
                + "COALESCE(sp.name, ''), "
                + "COALESCE(i.name, ''), "
                + "COALESCE(d.name, '')) "
                + "from WebUser wu "
                + "left join wu.staff s "
                + "left join s.person sp "
                + "left join wu.institution i "
                + "left join wu.department d "
                + "where wu.retired=:ret "
                + "order by wu.name";
        m.put("ret", false);
        webUseLights = (List<WebUserLight>) getPersonFacade().findLightsByJpql(jpql, m);
    }

    private void fillLightUsersRetired() {
        HashMap<String, Object> m = new HashMap<>();
        String jpql;
        jpql = "Select new com.divudi.core.light.common.WebUserLight("
                + "wu.name, "
                + "wu.webUserPerson.name, "
                + "wu.id, "
                + "wu.code, "
                + "COALESCE(sp.name, ''), "
                + "COALESCE(i.name, ''), "
                + "COALESCE(d.name, '')) "
                + "from WebUser wu "
                + "left join wu.staff s "
                + "left join s.person sp "
                + "left join wu.institution i "
                + "left join wu.department d "
                + "where wu.retired=:ret "
                + "order by wu.name";
        m.put("ret", true);
        webUseLights = (List<WebUserLight>) getPersonFacade().findLightsByJpql(jpql, m);
    }

    private void fillLightUsersWithoutStaff() {
        HashMap<String, Object> m = new HashMap<>();
        String jpql;
        jpql = "Select new com.divudi.core.light.common.WebUserLight(wu.name, wu.webUserPerson.name, wu.id)"
                + " from WebUser wu "
                + " where wu.retired=:ret "
                + " and wu.staff is null "
                + " order by wu.name";
        m.put("ret", false);
        webUseLights = (List<WebUserLight>) getPersonFacade().findLightsByJpql(jpql, m);
    }

    public List<WebUser> getSelectedItems() {

        return items;
    }

    public String getSelectText() {
        return selectText;
    }

    public void setSelectText(String selectText) {
        this.selectText = selectText;
    }

    public DepartmentFacade getDepartmentFacade() {
        return departmentFacade;
    }

    public void setDepartmentFacade(DepartmentFacade departmentFacade) {
        this.departmentFacade = departmentFacade;
    }

    public InstitutionFacade getInstitutionFacade() {
        return institutionFacade;
    }

    public void setInstitutionFacade(InstitutionFacade institutionFacade) {
        this.institutionFacade = institutionFacade;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        departments = null;
        this.institution = institution;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public Privileges[] getPrivilegeses() {
        return Privileges.values();
    }

    public PersonFacade getPersonFacade() {
        return personFacade;
    }

    public void setPersonFacade(PersonFacade personFacade) {
        this.personFacade = personFacade;
    }

//    public List<Privileges> getCurrentPrivilegeses() {
//        return currentPrivilegeses;
//    }
//
//    public void setCurrentPrivilegeses(List<Privileges> currentPrivilegeses) {
//        this.currentPrivilegeses = currentPrivilegeses;
//    }
    public WebUserPrivilegeFacade getWebUserPrevilageFacade() {
        return webUserPrevilageFacade;
    }

    public void setWebUserPrevilageFacade(WebUserPrivilegeFacade webUserPrevilageFacade) {
        this.webUserPrevilageFacade = webUserPrevilageFacade;
    }

    public Privileges[] getCurrentPrivilegeses() {
        return currentPrivilegeses;
    }

    public void setCurrentPrivilegeses(Privileges[] currentPrivilegeses) {
        this.currentPrivilegeses = currentPrivilegeses;
    }

    public List<WebUser> getWebUsers() {
        return webUsers;
    }

    public void setWebUsers(List<WebUser> webUsers) {
        this.webUsers = webUsers;
    }

    public List<WebUserLight> getItemsToRemove() {
        return itemsToRemove;
    }

    public void setItemsToRemove(List<WebUserLight> itemsToRemove) {
        this.itemsToRemove = itemsToRemove;
    }

    public boolean isCreateOnlyUser() {
        return createOnlyUser;
    }

    public void setCreateOnlyUser(boolean createOnlyUser) {
        this.createOnlyUser = createOnlyUser;
    }

    public boolean isCreateOnlyUserForExsistingUser() {
        return createOnlyUserForExsistingUser;
    }

    public void setCreateOnlyUserForExsistingUser(boolean createOnlyUserForExsistingUser) {
        this.createOnlyUserForExsistingUser = createOnlyUserForExsistingUser;
    }

    public Staff getStaff() {
        return staff;
    }

    public void setStaff(Staff staff) {
        this.staff = staff;
    }

    public WebUser getSelected() {
        return selected;
    }

    public void setSelected(WebUser selected) {
        this.selected = selected;
    }

    public String navigateToEditUser() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        setCurrent(selected);
        return "/admin/users/user?faces-redirect=true";
    }

    public String navigateToManageStaff() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        if (selected.getStaff() == null) {
            staff = new Staff();
            staff.setPerson(selected.getWebUserPerson());
            staffFacade.create(staff);
            selected.setStaff(staff);
            getFacade().edit(selected);
        }
        getStaffController().setCurrent(selected.getStaff());
        return "/hr/hr_staff_admin?faces-redirect=true";
    }

    public void addWebUserCodesFromUserNames() {
        if (!isLoggedAdmin()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return;
        }
        output = null;
        String jpql = "select wu from WebUser wu "
                + " where wu.retired=false "
                + " and (wu.code is null or length(wu.code)=0) "
                + " and wu.name is not null and length(wu.name)>0";
        List<WebUser> users = getFacade().findByJpql(jpql);
        int updated = 0;
        if (users != null) {
            for (WebUser wu : users) {
                if (wu == null) {
                    continue;
                }
                String uname = wu.getName();
                if (uname == null) {
                    continue;
                }
                String trimmed = uname.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                wu.setCode(trimmed);
                try {
                    getFacade().edit(wu);
                    updated++;
                } catch (Exception e) {
                    // skip and continue
                }
            }
        }
        output = "Updated web user codes: " + updated;
        JsfUtil.addSuccessMessage(output);
    }

    public void addStaffCodesFromUserCodes() {
        if (!isLoggedAdmin()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return;
        }
        output = null;
        String jpql = "select wu from WebUser wu "
                + " where wu.retired=false "
                + " and wu.staff is not null "
                + " and (wu.staff.code is null or length(wu.staff.code)=0) "
                + " and wu.code is not null and length(wu.code)>0";
        List<WebUser> users = getFacade().findByJpql(jpql);
        int updated = 0;
        if (users != null) {
            for (WebUser wu : users) {
                if (wu == null) {
                    continue;
                }
                Staff s = wu.getStaff();
                if (s == null) {
                    continue;
                }
                String ucode = wu.getCode();
                if (ucode == null) {
                    continue;
                }
                String trimmed = ucode.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                s.setCode(trimmed);
                try {
                    getStaffFacade().edit(s);
                    updated++;
                } catch (Exception e) {
                    // skip and continue
                }
            }
        }
        output = "Updated staff codes: " + updated;
        JsfUtil.addSuccessMessage(output);
    }

    public void addStaffStaffCodesFromCodes() {
        if (!isLoggedAdmin()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return;
        }
        output = null;
        String jpql = "select s from Staff s "
                + " where s.retired=false "
                + " and (s.staffCode is null or length(s.staffCode)=0) "
                + " and s.code is not null and length(s.code)>0";
        List<Staff> staffList = getStaffFacade().findByJpql(jpql);
        int updated = 0;
        if (staffList != null) {
            for (Staff s : staffList) {
                if (s == null) {
                    continue;
                }
                String c = s.getCode();
                if (c == null) {
                    continue;
                }
                String trimmed = c.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                s.setStaffCode(trimmed);
                try {
                    getStaffFacade().edit(s);
                    updated++;
                } catch (Exception e) {
                    // skip and continue
                }
            }
        }
        output = "Updated staff.staffCode: " + updated;
        JsfUtil.addSuccessMessage(output);
    }

    public String navigateToEditPasswordByAdmin() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        setCurrent(selected);
        return "/admin/users/change_password?faces-redirect=true";
    }

    public String navigateToManagePrivileges() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        getUserPrivilageController().setCurrentWebUser(selected);
        getUserPrivilageController().init();
        getUserPrivilageController().setDepartments(getUserPrivilageController().fillWebUserDepartments(selected));
        getUserPrivilageController().setPrivilegesLoaded(false);
        if (getUserPrivilageController().getDepartment() == null) {
            getUserPrivilageController().setDepartment(getSessionController().getDepartment());
        }
        return "/admin/users/user_privileges?faces-redirect=true";
    }

    public String navigateToManagePaymentSchemes() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        getUserPaymentSchemeController().setSelectedUser(selected);
        return "/admin/users/user_payment_schemes?faces-redirect=true";
    }

    public String navigateToManageUserIcons() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        userIconController.setUser(selected);
        userIconController.setDepartments(getUserPrivilageController().fillWebUserDepartments(selected));
        return "/admin/users/user_icons?faces-redirect=true";
    }

    public String navigateToManageUserIconsTree() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        userIconController.setUser(selected);
        userIconController.setDepartments(getUserPrivilageController().fillWebUserDepartments(selected));
        userIconController.setIconsLoaded(false);
        return "/admin/users/user_icons_tree?faces-redirect=true";
    }

    public String navigateToManageUserSubscriptions() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        triggerSubscriptionController.setUser(selected);
        triggerSubscriptionController.setDepartments(getUserPrivilageController().fillWebUserDepartments(selected));
        return "/admin/users/user_subscription?faces-redirect=true";
    }

    public String toManageSignature() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        getStaffController().setCurrent(selected.getStaff());
        return "/admin/institutions/admin_staff_signature?faces-redirect=true";
    }

    public String toManageSignatureURL() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        getStaffController().setCurrent(selected.getStaff());
        return "/admin/institutions/admin_staff_signature_url?faces-redirect=true";
    }

    public String navigateToManageSignature() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        getStaffController().setCurrent(selected.getStaff());
        return "/admin/users/manage_user_signature?faces-redirect=true";
    }

    public String navigateToSelectedSignatureType() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        String signatureType = staffImageController.getViewImageType();
        if (signatureType == null || signatureType.isEmpty()) {
            JsfUtil.addErrorMessage("Please select a Type");
            return "";
        } else if (signatureType.equalsIgnoreCase("URL")) {
            return toManageSignatureURL();
        } else if (signatureType.equalsIgnoreCase("UPLOADIMAGE")) {
            return toManageSignature();
        } else {
            JsfUtil.addErrorMessage("Please select a Type");
            return "";
        }

    }

    public String navigateToManageDepartments() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        getUserDepartmentController().setSelectedUser(selected);
        getUserDepartmentController().setItems(getUserDepartmentController().fillWebUserDepartments(selected));
        return "/admin/users/user_department?faces-redirect=true";
    }

    public String navigateToManageRoutes() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        getUserDepartmentController().setSelectedUser(selected);
        getUserDepartmentController().setItems(getUserDepartmentController().fillWebUserDepartments(selected));
        return "/admin/users/user_routes?faces-redirect=true";
    }
    
    public String navigateToManageUserRole() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        return userRoleManagementController.navigateToManageUserRoleDefaults(selected);
    }
    
    public List<Department> fillWebUserDepartments(WebUser wu) {
        Set<Department> departmentSet = new HashSet<>();
        String sql = "SELECT i.department "
                + " FROM WebUserDepartment i "
                + " WHERE i.retired = :ret "
                + " AND i.webUser = :wu "
                + " ORDER BY i.department.name";
        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("wu", wu);
        List<Department> depts = departmentFacade.findByJpql(sql, m);
        departmentSet.addAll(depts);
        return new ArrayList<>(departmentSet);
    }

    public String toManageDashboards() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        setCurrent(selected);
        listWebUserDashboards();
        return "/admin_manage_dashboards?faces-redirect=true";
    }

    public String toManageDrawers() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        setCurrent(selected);
        Drawer d = drawerController.getUsersDrawer(selected);
        drawerController.setCurrent(d);
        return "/admin/users/drawer?faces-redirect=true";
    }

    public String toManageUserPreferences() {
        if (selected == null) {
            JsfUtil.addErrorMessage("Please select a user");
            return "";
        }
        setCurrent(selected);
        return sessionController.navigateToManageWebUserPreferences(current);
    }

    public String getOutput() {
        return output;
    }

    public void setOutput(String output) {
        this.output = output;
    }

    public void addWebUserDashboard() {
        if (!canManageUsers()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return;
        }
        if (current == null) {
            JsfUtil.addErrorMessage("User ?");
            return;
        }

        WebUserDashboard d = new WebUserDashboard();
        d.setWebUser(selected);
        d.setDashboard(dashboard);
        d.setCreatedAt(new Date());
        d.setCreater(sessionController.getLoggedUser());
        getWebUserDashboardFacade().create(d);
        JsfUtil.addSuccessMessage("Added");
        listWebUserDashboards();
    }

    public void removeWebUserDashboard() {
        if (!canManageUsers()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return;
        }
        if (webUserDashboard == null) {
            JsfUtil.addErrorMessage("Dashboard ?");
            return;
        }
        WebUserDashboard d = webUserDashboard;
        d.setRetired(true);
        d.setRetiredAt(new Date());
        d.setRetirer(sessionController.getLoggedUser());
        getWebUserDashboardFacade().edit(d);
        JsfUtil.addSuccessMessage("Removed");
        listWebUserDashboards();
    }

    public List<WebUserDashboard> listWebUserDashboards(WebUser wu) {
        List<WebUserDashboard> wuds = new ArrayList<>();
        if (wu == null) {
            return wuds;
        }
        String j = "Select d from WebUserDashboard d "
                + " where d.retired=false "
                + " and d.webUser=:u "
                + " order by d.id";
        Map m = new HashMap();
        m.put("u", wu);
        wuds = getWebUserDashboardFacade().findByJpql(j, m);
        return wuds;
    }

    public void listWebUserDashboards() {
        webUserDashboards = listWebUserDashboards(current);
    }

    public String backToViewUsers() {
        return "/admin/users/user_list";
    }

    public String backToManageSignatureType() {
        return "/admin/users/manage_user_signature?faces-redirect=true";
    }

    public String changeCurrentUserPassword() {
        if (!canManageUsers()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return "";
        }
        if (getCurrent() == null) {
            JsfUtil.addErrorMessage("Select a User");
            return "";
        }
        if (newPassword == null || newPassword.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Enter a password");
            return "";
        }
        if (!newPassword.equals(newPasswordConfirm)) {
            JsfUtil.addErrorMessage("Password and Re-entered password are not maching");
            return "";
        }
        if (isPasswordReused(current, newPassword)) {
            JsfUtil.addErrorMessage("Cannot reuse previous password.");
            return "";
        }
        String hashedPassword;
        hashedPassword = getSecurityController().hashAndCheck(newPassword);
        current.setWebUserPassword(hashedPassword);
        current.setNeedToResetPassword(false);
        current.setLastPasswordResetAt(new Date());
        getFacade().editAndCommit(current);
        WebUserPasswordHistory wh = new WebUserPasswordHistory();
        wh.setWebUser(current);
        wh.setPassword(hashedPassword);
        wh.setCreater(sessionController.getLoggedUser());
        wh.setCreatedAt(new Date());
        webUserPasswordHistoryFacade.create(wh);
        
        // Purge old password history entries beyond the configured limit
        purgeOldPasswordHistory(current);
        
        JsfUtil.addSuccessMessage("Password changed");
        return navigateToListUsers();
    }

    public String forceChangePasswordOnNextLogin() {
        if (!canManageUsers()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return "";
        }
        if (getCurrent() == null) {
            JsfUtil.addErrorMessage("Select a User");
            return "";
        }
        current.setNeedToResetPassword(true);
        getFacade().edit(current);
        JsfUtil.addSuccessMessage("Password Reset Requested");
        return navigateToListUsers();
    }

    public String reverseChangePasswordOnNextLogin() {
        if (!canManageUsers()) {
            JsfUtil.addErrorMessage("You are not allowed to do this.");
            return "";
        }
        if (getCurrent() == null) {
            JsfUtil.addErrorMessage("Select a User");
            return "";
        }
        current.setNeedToResetPassword(false);
        getFacade().edit(current);
        JsfUtil.addSuccessMessage("Password Reset Request Cancelled");
        return navigateToListUsers();
    }

    public UserPaymentSchemeController getUserPaymentSchemeController() {
        return userPaymentSchemeController;
    }

    public UserDepartmentController getUserDepartmentController() {
        return userDepartmentController;
    }

    public StaffController getStaffController() {
        return staffController;
    }

    public String getNewPassword() {
        return newPassword;
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = newPassword;
    }

    public String getNewPasswordConfirm() {
        return newPasswordConfirm;
    }

    public void setNewPasswordConfirm(String newPasswordConfirm) {
        this.newPasswordConfirm = newPasswordConfirm;
    }

    public UserPrivilageController getUserPrivilageController() {
        return userPrivilageController;
    }

    public Dashboard getDashboard() {
        return dashboard;
    }

    public void setDashboard(Dashboard dashboard) {
        this.dashboard = dashboard;
    }

    public WebUserDashboard getWebUserDashboard() {
        return webUserDashboard;
    }

    public void setWebUserDashboard(WebUserDashboard webUserDashboard) {
        this.webUserDashboard = webUserDashboard;
    }

    public List<WebUserDashboard> getWebUserDashboards() {
        return webUserDashboards;
    }

    public void setWebUserDashboards(List<WebUserDashboard> webUserDashboards) {
        this.webUserDashboards = webUserDashboards;
    }

    public WebUserDashboardFacade getWebUserDashboardFacade() {
        return webUserDashboardFacade;
    }

    public WebUserPasswordHistoryFacade getWebUserPasswordHistoryFacade() {
        return webUserPasswordHistoryFacade;
    }

    public void setWebUserPasswordHistoryFacade(WebUserPasswordHistoryFacade webUserPasswordHistoryFacade) {
        this.webUserPasswordHistoryFacade = webUserPasswordHistoryFacade;
    }

    public List<Department> getDepartmentsOfSelectedUsersInstitution() {
        departmentsOfSelectedUsersInstitution = new ArrayList<>();
        if (getCurrent() == null) {
            return departmentsOfSelectedUsersInstitution;
        }
        if (getCurrent().getInstitution() == null) {
            return departmentsOfSelectedUsersInstitution;
        }
        String jpql = "select d "
                + " from Department d "
                + " where d.retired=false "
                + " and d.institution=:ins "
                + " order by d.name";
        Map m = new HashMap();
        m.put("ins", getCurrent().getInstitution());
        departmentsOfSelectedUsersInstitution = getDepartmentFacade().findByJpql(jpql, m);
        return departmentsOfSelectedUsersInstitution;
    }

    public void setDepartmentsOfSelectedUsersInstitution(List<Department> departmentsOfSelectedUsersInstitution) {
        this.departmentsOfSelectedUsersInstitution = departmentsOfSelectedUsersInstitution;
    }

    public int getManageUsersIndex() {
        return manageUsersIndex;
    }

    public void setManageUsersIndex(int manageUsersIndex) {
        this.manageUsersIndex = manageUsersIndex;
    }

    public int getManageDiscountIndex() {
        return manageDiscountIndex;
    }

    public void setManageDiscountIndex(int manageDiscountIndex) {
        this.manageDiscountIndex = manageDiscountIndex;
    }

    public String navigateToManageUsers() {
        return "/admin/users/index?faces-redirect=true";
    }

    public List<WebUserLight> getWebUseLights() {
        return webUseLights;
    }

    public void setWebUseLights(List<WebUserLight> webUseLights) {
        this.webUseLights = webUseLights;
    }

    public WebUserLight getSelectedLight() {
        return selectedLight;
    }

    public void setSelectedLight(WebUserLight selectedLight) {
        if (selectedLight != null) {
            selected = getFacade().find(selectedLight.getId());
        } else {
            selected = null;
        }
        this.selectedLight = selectedLight;
    }

    public WebUserRole getWebUserRole() {
        return webUserRole;
    }

    public void setWebUserRole(WebUserRole webUserRole) {
        this.webUserRole = webUserRole;
    }

    public LoginPage getLoginPage() {
        return loginPage;
    }

    public void setLoginPage(LoginPage loginPage) {
        this.loginPage = loginPage;
    }

    /**
     * The testing grant (all privileges, no password check). It never works
     * while two-factor login is switched on, whatever the field holds.
     */
    public boolean isGrantAllPrivilegesToAllUsersForTesting() {
        return grantAllPrivilegesToAllUsersForTesting
                && !configOptionApplicationController.isAuthenticatorAppTwoFactorLoginEnabled();
    }

    public void setGrantAllPrivilegesToAllUsersForTesting(boolean grantAllPrivilegesToAllUsersForTesting) {
        if (grantAllPrivilegesToAllUsersForTesting
                && configOptionApplicationController.isAuthenticatorAppTwoFactorLoginEnabled()) {
            this.grantAllPrivilegesToAllUsersForTesting = false;
            return;
        }
        this.grantAllPrivilegesToAllUsersForTesting = grantAllPrivilegesToAllUsersForTesting;
    }

    public DrawerController getDrawerController() {
        return drawerController;
    }

    public void setDrawerController(DrawerController drawerController) {
        this.drawerController = drawerController;
    }

    public boolean isSkipDevelopersPrivilege() {
        return skipDevelopersPrivilege;
    }

    public void setSkipDevelopersPrivilege(boolean skipDevelopersPrivilege) {
        this.skipDevelopersPrivilege = skipDevelopersPrivilege;
    }

    public Institution getSite() {
        return site;
    }

    public void setSite(Institution site) {
        this.site = site;
    }

    @FacesConverter(forClass = WebUser.class)
    public static class WebUserControllerConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.isEmpty()) {
                return null;
            }
            WebUserController controller = (WebUserController) facesContext.getApplication().getELResolver().
                    getValue(facesContext.getELContext(), null, "webUserController");
            return controller.getEjbFacade().find(getKey(value));
        }

        java.lang.Long getKey(String value) {
            java.lang.Long key;
            key = Long.valueOf(value);
            return key;
        }

        String getStringKey(java.lang.Long value) {
            return String.valueOf(value);
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof WebUser) {
                WebUser o = (WebUser) object;
                return getStringKey(o.getId());
            } else {
                throw new IllegalArgumentException("object " + object + " is of type "
                        + object.getClass().getName() + "; expected type: " + WebUserController.class.getName());
            }
        }
    }

    public List<UserNotification> getUserNotifications() {
        return userNotifications;
    }

    public void setUserNotifications(List<UserNotification> userNotifications) {
        this.userNotifications = userNotifications;
    }

    public int getUserNotificationCount() {
        // User notifications disabled system-wide due to stability issues in JPQL/transactions.
        // Returning 0 avoids triggering EJB calls during render (e.g., badge in menu).
        return 0;
    }

    public void setUserNotificationCount(int userNotificationCount) {
        this.userNotificationCount = userNotificationCount;
    }

    private boolean isPasswordReused(WebUser user, String newPassword) {
        if (!configOptionApplicationController.isPreventPasswordReuse()) {
            return false;
        }
        
        int historyLimit = configOptionApplicationController.getPasswordHistoryLimit();
        Map<String, Object> m = new HashMap<>();
        m.put("u", user);
        
        // Get recent password history entries within the limit, ordered by creation date descending
        String jpql = "select h from WebUserPasswordHistory h where h.retired=false and h.webUser=:u order by h.createdAt desc";
        List<WebUserPasswordHistory> hs = webUserPasswordHistoryFacade.findByJpql(jpql, m, historyLimit);
        
        for (WebUserPasswordHistory h : hs) {
            if (SecurityController.matchPassword(newPassword, h.getPassword())) {
                return true;
            }
        }
        if (SecurityController.matchPassword(newPassword, user.getWebUserPassword())) {
            return true;
        }
        return false;
    }
    
    private void purgeOldPasswordHistory(WebUser user) {
        if (!configOptionApplicationController.isPreventPasswordReuse()) {
            return;
        }
        
        int historyLimit = configOptionApplicationController.getPasswordHistoryLimit();
        Map<String, Object> m = new HashMap<>();
        m.put("u", user);
        
        // Get all password history entries for this user, ordered by creation date descending
        String jpql = "select h from WebUserPasswordHistory h where h.retired=false and h.webUser=:u order by h.createdAt desc";
        List<WebUserPasswordHistory> allHistory = webUserPasswordHistoryFacade.findByJpql(jpql, m);
        
        // If we have more entries than the limit, retire the older ones
        if (allHistory.size() > historyLimit) {
            for (int i = historyLimit; i < allHistory.size(); i++) {
                WebUserPasswordHistory oldEntry = allHistory.get(i);
                oldEntry.setRetired(true);
                oldEntry.setRetiredAt(new Date());
                oldEntry.setRetirer(getSessionController().getLoggedUser());
                webUserPasswordHistoryFacade.edit(oldEntry);
            }
        }
    }

}
