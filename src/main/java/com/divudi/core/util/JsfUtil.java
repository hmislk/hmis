package com.divudi.core.util;

import javax.faces.application.FacesMessage;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.model.SelectItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class JsfUtil {

    public static SelectItem[] getSelectItems(List<?> entities, boolean selectOne) {
        if (entities == null || entities.isEmpty()) {
            if (selectOne) {
                return new SelectItem[]{new SelectItem("", "---")};
            } else {
                return new SelectItem[0];
            }
        }

        int size = selectOne ? entities.size() + 1 : entities.size();
        SelectItem[] items = new SelectItem[size];
        int i = 0;
        if (selectOne) {
            items[0] = new SelectItem("", "---");
            i++;
        }
        for (Object x : entities) {
            items[i++] = new SelectItem(x, x.toString());
        }
        return items;
    }

    public static void addErrorMessages(List<String> messages) {
        for (String message : messages) {
            addErrorMessage(message);
        }
    }

    public static void addErrorMessage(String msg) {
        FacesMessage facesMsg = new FacesMessage(FacesMessage.SEVERITY_ERROR, msg, null);
        FacesContext.getCurrentInstance().addMessage(null, facesMsg);
    }

    /**
     * Message shown when a user without a started shift is redirected to the
     * cashier index page.
     */
    public static final String START_SHIFT_FIRST_MESSAGE
            = "Please start your shift before making payments or billing. Use Start Shift on this page.";

    /**
     * Adds an error message that survives a faces-redirect. Without
     * {@code Flash.setKeepMessages(true)} the message is dropped when the
     * browser follows the redirect.
     */
    public static void addErrorMessageForRedirect(String msg) {
        FacesContext.getCurrentInstance().getExternalContext().getFlash().setKeepMessages(true);
        addErrorMessage(msg);
    }

    /**
     * Adds a warning that is shown on the next page, also after a redirect.
     */
    public static void addWarningMessageForRedirect(String msg) {
        FacesContext.getCurrentInstance().getExternalContext().getFlash().setKeepMessages(true);
        addWarningMessage(msg);
    }

    /**
     * Adds the "start your shift" message so that it is shown on the cashier
     * index page after the redirect.
     */
    public static void addStartShiftFirstMessageForRedirect() {
        addErrorMessageForRedirect(START_SHIFT_FIRST_MESSAGE);
    }

    public static void addSuccessMessage(String msg) {
        FacesMessage facesMsg = new FacesMessage(FacesMessage.SEVERITY_INFO, msg, null);
        FacesContext.getCurrentInstance().addMessage(null, facesMsg);
    }

    public static void addInfoMessage(String string) {
        FacesMessage facesMsg = new FacesMessage(FacesMessage.SEVERITY_INFO, string, null);
        FacesContext.getCurrentInstance().addMessage(null, facesMsg);
    }

    public static void addWarningMessage(String msg) {
        FacesMessage facesMsg = new FacesMessage(FacesMessage.SEVERITY_WARN, msg, null);
        FacesContext.getCurrentInstance().addMessage(null, facesMsg);
    }

    public static String getRequestParameter(String key) {
        return FacesContext.getCurrentInstance().getExternalContext().getRequestParameterMap().get(key);
    }

    public static Object getObjectFromRequestParameter(String requestParameterName, Converter converter, UIComponent component) {
        String theId = JsfUtil.getRequestParameter(requestParameterName);
        return converter.getAsObject(FacesContext.getCurrentInstance(), component, theId);
    }

    public static <T> List<T> setToList(Set<T> set) {
        return new ArrayList<T>(set);
    }

    public static String getAsConvertedString(Object object, Converter converter) {
        return converter.getAsString(FacesContext.getCurrentInstance(), null, object);
    }

    public static void addErrorMessage(Exception ex, String defaultMsg) {
        String msg = ex.getLocalizedMessage();
        if (msg != null && !msg.isEmpty()) {
            addErrorMessage(msg);
        } else {
            addErrorMessage(defaultMsg);
        }
    }

    public static enum PersistAction {
        CREATE,
        DELETE,
        UPDATE
    }

    public static boolean isValidationPassed() {
        return !FacesContext.getCurrentInstance().isValidationFailed();
    }
}
