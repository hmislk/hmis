package com.divudi.bean.common;

import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.WebUserDepartment;
import com.divudi.core.light.common.WebUserLight;
import com.divudi.core.util.JsfUtil;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import javax.enterprise.context.RequestScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.model.TreeNode;

/**
 * Hardening, tracked under #26862.
 *
 * Page-only wrappers for fix.xhtml and the dev pages. Each wrapper checks the
 * session first and calls the shared method only for a normal login with the
 * Admin privilege. Otherwise it shows a message and nothing runs.
 */
@Named
@RequestScoped
public class LegacyAdminPageController implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    SessionController sessionController;
    @Inject
    WebUserController webUserController;
    @Inject
    UserPrivilageController userPrivilageController;
    @Inject
    UserDepartmentController userDepartmentController;
    @Inject
    InstitutionController institutionController;

    protected boolean isAdminSession() {
        return sessionController != null
                && sessionController.getLoggedUser() != null
                && sessionController.getLoggedUser().getId() != null
                && sessionController.isLogged()
                && webUserController != null
                && webUserController.hasPrivilege("Admin");
    }

    private boolean allowed() {
        if (isAdminSession()) {
            return true;
        }
        JsfUtil.addErrorMessage("You are not allowed to do this. Log in as an administrator.");
        return false;
    }

    // ---- webUserController ----
    public String navigateToManageUsers() {
        return allowed() ? webUserController.navigateToManageUsers() : null;
    }

    public String navigateToListUsers() {
        return allowed() ? webUserController.navigateToListUsers() : null;
    }

    public String navigateToEditUser() {
        return allowed() ? webUserController.navigateToEditUser() : null;
    }

    public String navigateToEditPasswordByAdmin() {
        return allowed() ? webUserController.navigateToEditPasswordByAdmin() : null;
    }

    public String navigateToManageStaff() {
        return allowed() ? webUserController.navigateToManageStaff() : null;
    }

    public String navigateToManageDepartments() {
        return allowed() ? webUserController.navigateToManageDepartments() : null;
    }

    public String navigateToManagePrivileges() {
        return allowed() ? webUserController.navigateToManagePrivileges() : null;
    }

    public String navigateToManagePaymentSchemes() {
        return allowed() ? webUserController.navigateToManagePaymentSchemes() : null;
    }

    public String navigateToManageUserIcons() {
        return allowed() ? webUserController.navigateToManageUserIcons() : null;
    }

    public String toManageSignature() {
        return allowed() ? webUserController.toManageSignature() : null;
    }

    public String toManageDashboards() {
        return allowed() ? webUserController.toManageDashboards() : null;
    }

    public String changeCurrentUserPassword() {
        return allowed() ? webUserController.changeCurrentUserPassword() : null;
    }

    public void removeUser() {
        if (allowed()) {
            webUserController.removeUser();
        }
    }

    public List<WebUser> completeUser(String qry) {
        if (!isAdminSession()) {
            return new ArrayList<>();
        }
        return webUserController.completeUser(qry);
    }

    public List<WebUserLight> getWebUseLights() {
        if (!isAdminSession()) {
            return new ArrayList<>();
        }
        return webUserController.getWebUseLights();
    }

    public List<WebUser> getSelectedItems() {
        if (!isAdminSession()) {
            return new ArrayList<>();
        }
        return webUserController.getSelectedItems();
    }

    // ---- userPrivilageController ----
    public void fillUserPrivileges() {
        if (allowed()) {
            userPrivilageController.fillUserPrivileges();
        }
    }

    public void savePrivileges() {
        if (allowed()) {
            userPrivilageController.savePrivileges();
        }
    }

    public TreeNode getRootTreeNode() {
        return isAdminSession() ? userPrivilageController.getRootTreeNode() : null;
    }

    public List<Department> getDepartments() {
        if (!isAdminSession()) {
            return new ArrayList<>();
        }
        return userPrivilageController.getDepartments();
    }

    // ---- userDepartmentController ----
    public void addDepartmentForUser() {
        if (allowed()) {
            userDepartmentController.addDepartmentForUser();
        }
    }

    public void delete() {
        if (allowed()) {
            userDepartmentController.delete();
        }
    }

    public List<WebUserDepartment> getItems() {
        if (!isAdminSession()) {
            return new ArrayList<>();
        }
        return userDepartmentController.getItems();
    }

    // ---- guarded value accessors: the getter gives null/empty and the setter does nothing unless admin session ----
    public WebUser getCurrentWebUser() {
        return isAdminSession() ? userPrivilageController.getCurrentWebUser() : null;
    }

    public void setCurrentWebUser(WebUser u) {
        if (isAdminSession()) {
            userPrivilageController.setCurrentWebUser(u);
        }
    }

    public Department getDepartment() {
        return isAdminSession() ? userPrivilageController.getDepartment() : null;
    }

    public void setDepartment(Department d) {
        if (isAdminSession()) {
            userPrivilageController.setDepartment(d);
        }
    }

    public TreeNode[] getSelectedNodes() {
        return isAdminSession() ? userPrivilageController.getSelectedNodes() : null;
    }

    public void setSelectedNodes(TreeNode[] nodes) {
        if (isAdminSession()) {
            userPrivilageController.setSelectedNodes(nodes);
        }
    }

    public WebUser getSelectedUser() {
        return isAdminSession() ? userDepartmentController.getSelectedUser() : null;
    }

    public void setSelectedUser(WebUser u) {
        if (isAdminSession()) {
            userDepartmentController.setSelectedUser(u);
        }
    }

    public Institution getCurrentInstitution() {
        return isAdminSession() ? userDepartmentController.getCurrentInstitution() : null;
    }

    public void setCurrentInstitution(Institution i) {
        if (isAdminSession()) {
            userDepartmentController.setCurrentInstitution(i);
        }
    }

    public Department getCurrentDepartment() {
        return isAdminSession() ? userDepartmentController.getCurrentDepartment() : null;
    }

    public void setCurrentDepartment(Department d) {
        if (isAdminSession()) {
            userDepartmentController.setCurrentDepartment(d);
        }
    }

    /**
     * UserDepartmentController has no active getter for the department list of
     * the chosen institution, so this page binding always gives an empty list.
     */
    public List<Department> getCurrentInsDepartments() {
        return new ArrayList<>();
    }

    public WebUserDepartment getCurrent() {
        return isAdminSession() ? userDepartmentController.getCurrent() : null;
    }

    public void setCurrent(WebUserDepartment d) {
        if (isAdminSession()) {
            userDepartmentController.setCurrent(d);
        }
    }

    public List<Institution> getInstitutions() {
        if (!isAdminSession()) {
            return new ArrayList<>();
        }
        return institutionController.getItems();
    }

    public WebUser getSelected() {
        return isAdminSession() ? webUserController.getSelected() : null;
    }

    public void setSelected(WebUser u) {
        if (isAdminSession()) {
            webUserController.setSelected(u);
        }
    }

    public WebUserLight getSelectedLight() {
        return isAdminSession() ? webUserController.getSelectedLight() : null;
    }

    public void setSelectedLight(WebUserLight u) {
        if (isAdminSession()) {
            webUserController.setSelectedLight(u);
        }
    }

    public String getSelectText() {
        return isAdminSession() ? webUserController.getSelectText() : null;
    }

    public void setSelectText(String t) {
        if (isAdminSession()) {
            webUserController.setSelectText(t);
        }
    }

    public String getNewPassword() {
        return isAdminSession() ? webUserController.getNewPassword() : null;
    }

    public void setNewPassword(String p) {
        if (isAdminSession()) {
            webUserController.setNewPassword(p);
        }
    }

    public String getNewPasswordConfirm() {
        return isAdminSession() ? webUserController.getNewPasswordConfirm() : null;
    }

    public void setNewPasswordConfirm(String p) {
        if (isAdminSession()) {
            webUserController.setNewPasswordConfirm(p);
        }
    }

    public String getCurrentUserName() {
        if (!isAdminSession() || webUserController.getCurrent() == null) {
            return null;
        }
        return webUserController.getCurrent().getName();
    }

    public String getCurrentUserPersonName() {
        if (!isAdminSession() || webUserController.getCurrent() == null
                || webUserController.getCurrent().getWebUserPerson() == null) {
            return null;
        }
        return webUserController.getCurrent().getWebUserPerson().getName();
    }
}
