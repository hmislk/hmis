package com.divudi.core.listener;

import com.divudi.bean.RecordingFacesContext;
import java.io.File;
import javax.faces.component.UIViewRoot;
import javax.faces.component.html.HtmlForm;
import javax.faces.component.html.HtmlInputSecret;
import javax.faces.event.PreRenderComponentEvent;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.primefaces.component.password.Password;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for #27428: all JSF forms default to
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
    public void facesConfigRegistersListenerForHtmlForm() throws Exception {
        Document config = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new File("src/main/webapp/WEB-INF/faces-config.xml"));
        NodeList listeners = config.getElementsByTagName("system-event-listener");
        String sourceClass = null;
        for (int i = 0; i < listeners.getLength(); i++) {
            Element listener = (Element) listeners.item(i);
            String listenerClass = listener.getElementsByTagName("system-event-listener-class")
                    .item(0).getTextContent().trim();
            if (FormAutocompleteOffListener.class.getName().equals(listenerClass)) {
                sourceClass = listener.getElementsByTagName("source-class").item(0).getTextContent().trim();
            }
        }

        assertEquals("javax.faces.component.html.HtmlForm", sourceClass);
    }

    @Test
    public void skipsFormWithPrimeFacesPassword() {
        HtmlForm form = new HtmlForm();
        form.getChildren().add(new Password());

        RecordingFacesContext fc = activateView("/inward/inward_admission.xhtml");
        try {
            new FormAutocompleteOffListener().processEvent(new PreRenderComponentEvent(form));
        } finally {
            fc.release();
        }

        assertFalse(form.getPassThroughAttributes(true).containsKey("autocomplete"));
    }

    @Test
    public void setsAutocompleteOffOnPatientForm() {
        FormAutocompleteOffListener listener = new FormAutocompleteOffListener();
        HtmlForm form = new HtmlForm();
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
        HtmlForm form = new HtmlForm();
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

        HtmlForm loginForm = new HtmlForm();
        RecordingFacesContext fc = activateView("/index.xhtml");
        try {
            listener.processEvent(new PreRenderComponentEvent(loginForm));
        } finally {
            fc.release();
        }
        assertFalse(loginForm.getPassThroughAttributes(true).containsKey("autocomplete"));

        HtmlForm passwordForm = new HtmlForm();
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
