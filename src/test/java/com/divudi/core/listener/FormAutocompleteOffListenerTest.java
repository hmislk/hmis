package com.divudi.core.listener;

import com.divudi.bean.RecordingFacesContext;
import javax.faces.component.UIForm;
import javax.faces.component.UIViewRoot;
import javax.faces.component.html.HtmlInputSecret;
import javax.faces.event.PreRenderComponentEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for #27428: JSF forms on patient-data pages default to
 * autocomplete="off" via FormAutocompleteOffListener without breaking explicit
 * overrides or password/login forms.
 */
public class FormAutocompleteOffListenerTest {

    private static RecordingFacesContext activateView(String viewId) {
        UIViewRoot root = new UIViewRoot();
        root.setViewId(viewId);
        return new RecordingFacesContext() {
            {
                setCurrentInstance(this);
            }

            @Override
            public UIViewRoot getViewRoot() {
                return root;
            }

            @Override
            public void release() {
                setCurrentInstance(null);
            }
        };
    }

    @Test
    public void setsAutocompleteOffOnPatientForm() {
        FormAutocompleteOffListener listener = new FormAutocompleteOffListener();
        UIForm form = new UIForm();
        assertTrue(listener.isListenerForSource(form));

        RecordingFacesContext fc = activateView("/opd/opd_bill.xhtml");
        try {
            listener.processEvent(new PreRenderComponentEvent(form));
        } finally {
            fc.release();
        }

        assertEquals("off", form.getPassThroughAttributes(false).get("autocomplete"));
    }

    @Test
    public void preservesExplicitAutocompleteAttribute() {
        FormAutocompleteOffListener listener = new FormAutocompleteOffListener();
        UIForm form = new UIForm();
        form.getPassThroughAttributes(true).put("autocomplete", "on");

        RecordingFacesContext fc = activateView("/pharmacy/pharmacy_sale.xhtml");
        try {
            listener.processEvent(new PreRenderComponentEvent(form));
        } finally {
            fc.release();
        }

        assertEquals("on", form.getPassThroughAttributes(false).get("autocomplete"));
    }

    @Test
    public void skipsAuthViewAndPasswordForms() {
        FormAutocompleteOffListener listener = new FormAutocompleteOffListener();

        UIForm loginForm = new UIForm();
        RecordingFacesContext fc = activateView("/index.xhtml");
        try {
            listener.processEvent(new PreRenderComponentEvent(loginForm));
        } finally {
            fc.release();
        }
        assertFalse(loginForm.getPassThroughAttributes(true).containsKey("autocomplete"));

        UIForm passwordForm = new UIForm();
        passwordForm.getChildren().add(new HtmlInputSecret());
        RecordingFacesContext fc2 = activateView("/inward/inward_admission.xhtml");
        try {
            listener.processEvent(new PreRenderComponentEvent(passwordForm));
        } finally {
            fc2.release();
        }
        assertFalse(passwordForm.getPassThroughAttributes(true).containsKey("autocomplete"));
    }
}
