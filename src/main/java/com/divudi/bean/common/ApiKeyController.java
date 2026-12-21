/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.common;

import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.ApiKeyType;
import com.divudi.core.data.Privileges;
import com.divudi.core.entity.ApiKey;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.ApiKeyFacade;
import com.divudi.core.facade.WebUserPrivilegeFacade;
import java.io.Serializable;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class ApiKeyController implements Serializable {

    private static final long serialVersionUID = 1L;
    @Inject
    SessionController sessionController;
    @Inject
    WebUserController webUserController;
    @EJB
    private ApiKeyFacade ejbFacade;
    @EJB
    private WebUserPrivilegeFacade webUserPrivilegeFacade;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private ApiKey current;
    private ApiKey removing;
    private Long removingId;
    private List<ApiKey> items = null;

    public String toManageMyApiKeys() {
        if (!canChangeMyApiKeys()) {
            JsfUtil.addErrorMessage("You do not have the privilege to manage API keys.");
            return null;
        }
        listMyApiKeys();
        return "/user_api_key?faces-redirect=true";
    }

    private boolean canChangeMyApiKeys() {
        return webUserController != null
                && webUserController.hasPrivilege(Privileges.ChangeMyApiKeys.name());
    }

    private boolean loggedUserHoldsAdmin() {
        return webUserController != null
                && webUserController.hasPrivilege(Privileges.Admin.name());
    }

    // API key hardening
    public static List<ApiKeyType> selectableTypes(boolean holdsAdmin) {
        List<ApiKeyType> l = new ArrayList<>();
        for (ApiKeyType t : ApiKeyType.values()) {
            if (holdsAdmin || (t != ApiKeyType.Config && t != ApiKeyType.Admin)) {
                l.add(t);
            }
        }
        return l;
    }

    public List<ApiKeyType> getApiKeyTypes() {
        return selectableTypes(loggedUserHoldsAdmin());
    }

    // API key hardening
    public static String generateKeyValue() {
        byte[] b = new byte[32];
        SECURE_RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    // API key hardening
    public boolean isActiveAdminUser(WebUser user) {
        if (user == null || user.isRetired() || !user.isActivated()) {
            return false;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("u", user);
        m.put("p", Privileges.Admin);
        return !webUserPrivilegeFacade.findByJpql("select wp from WebUserPrivilege wp where wp.retired=false and wp.webUser=:u and wp.privilege=:p", m).isEmpty();
    }

    // API key hardening
    public WebUser resolveAdminKeyOwner(ApiKey apiKey) {
        if (apiKey == null || apiKey.isRetired()
                || apiKey.getDateOfExpiary() == null
                || apiKey.getDateOfExpiary().before(new Date())) {
            return null;
        }
        WebUser owner = apiKey.getWebUser();
        return isActiveAdminUser(owner) ? owner : null;
    }

    // API key hardening
    public WebUser resolveConfigKeyOwner(ApiKey apiKey) {
        if (apiKey == null || apiKey.getKeyType() != ApiKeyType.Config) {
            return null;
        }
        return resolveAdminKeyOwner(apiKey);
    }

    public void listMyApiKeys() {
        String j;
        j = "select a "
                + " from ApiKey a "
                + " where a.retired=false "
                + " and a.webUser=:wu "
                + " and a.dateOfExpiary > :ed "
                + " order by a.dateOfExpiary, a.id";
        Map m = new HashMap();
        m.put("wu", sessionController.getLoggedUser());
        m.put("ed", new Date());
        items = getFacade().findByJpql(j, m, TemporalType.DATE);
    }

    public boolean isValidKey(String key) {
        if (key == null || key.trim().isEmpty()) {
            return false;
        }
        ApiKey k = findApiKey(key);
        if (k == null) {
            return false;
        }
        if (k.isRetired()) {
            return false;
        }
        if (k.getDateOfExpiary().before(new Date())) {
            return false;
        }
        if (k.getWebUser() == null) {
            return false;
        }
        if (k.getWebUser().isRetired()) {
            return false;
        }
        if (!k.getWebUser().isActivated()) {
            return false;
        }

        return true;
    }

    public ApiKey findApiKey(String keyValue) {
        String j;
        j = "select a "
                + " from ApiKey a "
                + " where a.keyValue=:kv";
        Map m = new HashMap();
        m.put("kv", keyValue);
        return getFacade().findFirstByJpql(j, m);
    }

    public void prepareAdd() {
        createNewApiKey();
    }

    public void createNewApiKey() {
        current = new ApiKey();
        current.setWebUser(sessionController.getLoggedUser());
        current.setInstitution(sessionController.getInstitution());
        current.setKeyType(ApiKeyType.Token);
        Calendar c = Calendar.getInstance();
        c.add(Calendar.MONTH, 1);
        current.setDateOfExpiary(c.getTime());
    }

    private void recreateModel() {
        items = null;
    }

    public void saveSelected() {
        if (!canChangeMyApiKeys()) {
            JsfUtil.addErrorMessage("You do not have the privilege to manage API keys.");
            return;
        }
        if (getCurrent().getKeyType() == null
                || !selectableTypes(loggedUserHoldsAdmin()).contains(getCurrent().getKeyType())) {
            JsfUtil.addErrorMessage("This key type is not allowed for your account.");
            return;
        }

        Date expiry = getCurrent().getDateOfExpiary();
        if (expiry == null) {
            JsfUtil.addErrorMessage("Please enter the Date of Expiary");
            return;
        }
        // The column is a DATE, so the key expires at 00:00 of the chosen day:
        // a key expiring today would be invalid at once.
        Calendar tomorrow = Calendar.getInstance();
        tomorrow.set(Calendar.HOUR_OF_DAY, 0);
        tomorrow.set(Calendar.MINUTE, 0);
        tomorrow.set(Calendar.SECOND, 0);
        tomorrow.set(Calendar.MILLISECOND, 0);
        tomorrow.add(Calendar.DATE, 1);
        if (expiry.before(tomorrow.getTime())) {
            JsfUtil.addErrorMessage("The Date of Expiary must be after today");
            return;
        }
        Calendar limit = Calendar.getInstance();
        limit.add(Calendar.YEAR, 10);
        if (expiry.after(limit.getTime())) {
            JsfUtil.addErrorMessage("The Date of Expiary cannot be more than 10 years from today");
            return;
        }

        if (getCurrent().getId() != null && getCurrent().getId() > 0) {
            ApiKey stored = getFacade().find(getCurrent().getId());
            if (stored == null || stored.getWebUser() == null
                    || !stored.getWebUser().equals(sessionController.getLoggedUser())) {
                JsfUtil.addErrorMessage("Key not found.");
                return;
            }
            stored.setDateOfExpiary(current.getDateOfExpiary());
            getFacade().edit(stored);
            JsfUtil.addSuccessMessage("Updated Successfully.");
        } else {
            current.setKeyValue(generateKeyValue());
            current.setWebUser(sessionController.getLoggedUser());
            current.setCreatedAt(new Date());
            current.setCreater(getSessionController().getLoggedUser());
            getFacade().create(current);
            JsfUtil.addSuccessMessage("Saved Successfully");
        }
        recreateModel();
        listMyApiKeys();
        setCurrent(null);
        getCurrent();
    }

    public ApiKeyFacade getEjbFacade() {
        return ejbFacade;
    }

    public void setEjbFacade(ApiKeyFacade ejbFacade) {
        this.ejbFacade = ejbFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public ApiKeyController() {
    }

    public ApiKey getCurrent() {
        if (current == null) {
            createNewApiKey();
        }
        return current;
    }

    public void setCurrent(ApiKey current) {
        this.current = current;
    }

    public void delete() {
        if (!canChangeMyApiKeys()) {
            JsfUtil.addErrorMessage("You do not have the privilege to manage API keys.");
            removing = null;
            removingId = null;
            return;
        }
        removingId = null;
        removing = null;
        String idParam = FacesContext.getCurrentInstance().getExternalContext()
                .getRequestParameterMap().get("apiKeyId");
        try {
            if (idParam != null && !idParam.trim().isEmpty()) {
                removingId = Long.valueOf(idParam.trim());
            }
        } catch (NumberFormatException e) {
            removingId = null;
        }
        if (removingId == null) {
            JsfUtil.addErrorMessage("Key not found.");
            return;
        }
        removing = getFacade().findWithoutCache(removingId);
        if (removing == null) {
            JsfUtil.addErrorMessage("Key not found.");
            removingId = null;
            return;
        }
        if (removing != null && (removing.getWebUser() == null
                || !removing.getWebUser().equals(sessionController.getLoggedUser()))) {
            JsfUtil.addErrorMessage("Key not found.");
            removing = null;
            removingId = null;
            return;
        }
        if (removing != null && removing.isRetired()) {
            JsfUtil.addErrorMessage("Key already removed.");
            recreateModel();
            listMyApiKeys();
            removing = null;
            removingId = null;
            return;
        }
        if (removing != null) {
            removing.setRetired(true);
            removing.setRetiredAt(new Date());
            removing.setRetirer(getSessionController().getLoggedUser());
            getFacade().edit(removing);
            JsfUtil.addSuccessMessage("Removed Successfully");
        } else {
            JsfUtil.addErrorMessage("Nothing to Delete");
        }
        recreateModel();
        listMyApiKeys();
        removing = null;
        removingId = null;
    }

    private ApiKeyFacade getFacade() {
        return ejbFacade;
    }

    public List<ApiKey> getItems() {
        return items;
    }

    public ApiKey getRemoving() {
        return removing;
    }

    public void setRemoving(ApiKey removing) {
        this.removing = removing;
    }

    public Long getRemovingId() {
        return removingId;
    }

    public void setRemovingId(Long removingId) {
        this.removingId = removingId;
    }

    /**
     *
     */
    @FacesConverter(forClass = ApiKey.class)
    public static class ApiKeyConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.isEmpty()) {
                return null;
            }
            ApiKeyController controller = (ApiKeyController) facesContext.getApplication().getELResolver().
                    getValue(facesContext.getELContext(), null, "apiKeyController");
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
            if (object instanceof ApiKey) {
                ApiKey o = (ApiKey) object;
                return getStringKey(o.getId());
            } else {
                throw new IllegalArgumentException("object " + object + " is of type "
                        + object.getClass().getName() + "; expected type: " + ApiKeyController.class.getName());
            }
        }
    }

}
