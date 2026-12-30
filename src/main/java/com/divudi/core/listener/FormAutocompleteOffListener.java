package com.divudi.core.listener;

import java.util.Map;
import javax.faces.component.UIComponent;
import javax.faces.component.UIForm;
import javax.faces.component.UIViewRoot;
import javax.faces.component.html.HtmlInputSecret;
import javax.faces.context.FacesContext;
import javax.faces.event.AbortProcessingException;
import javax.faces.event.PreRenderComponentEvent;
import javax.faces.event.SystemEvent;
import javax.faces.event.SystemEventListener;
import org.primefaces.component.password.Password;

/**
 * Sets {@code autocomplete="off"} on all JSF forms, not only on pages with
 * patient data, unless the form already specifies an {@code autocomplete}
 * attribute, belongs to a login or password-change view, or contains a password
 * input ({@code h:inputSecret} or {@code p:password}).
 */
public class FormAutocompleteOffListener implements SystemEventListener {

    @Override
    public boolean isListenerForSource(Object source) {
        return source instanceof UIForm;
    }

    @Override
    public void processEvent(SystemEvent event) throws AbortProcessingException {
        if (!(event instanceof PreRenderComponentEvent)) {
            return;
        }
        UIComponent component = ((PreRenderComponentEvent) event).getComponent();
        if (!(component instanceof UIForm)) {
            return;
        }
        UIForm form = (UIForm) component;
        FacesContext context = FacesContext.getCurrentInstance();
        if (context != null) {
            UIViewRoot viewRoot = context.getViewRoot();
            if (viewRoot != null && isAuthView(viewRoot.getViewId())) {
                return;
            }
        }
        if (containsPasswordInput(form)) {
            return;
        }
        Map<String, Object> passThrough = form.getPassThroughAttributes(true);
        passThrough.putIfAbsent("autocomplete", "off");
    }

    private static boolean isAuthView(String viewId) {
        if (viewId == null) {
            return false;
        }
        return "/index.xhtml".equals(viewId) || viewId.contains("login") || viewId.contains("change_password");
    }

    private static boolean containsPasswordInput(UIComponent component) {
        if (component instanceof HtmlInputSecret || component instanceof Password) {
            return true;
        }
        for (UIComponent child : component.getChildren()) {
            if (containsPasswordInput(child)) {
                return true;
            }
        }
        for (UIComponent facet : component.getFacets().values()) {
            if (containsPasswordInput(facet)) {
                return true;
            }
        }
        return false;
    }
}
