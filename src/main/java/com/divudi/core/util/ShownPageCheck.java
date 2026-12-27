package com.divudi.core.util;

import java.util.Map;
import javax.faces.context.FacesContext;
import javax.faces.context.PartialViewContext;
import javax.faces.event.PhaseEvent;
import javax.faces.event.PhaseId;

/**
 * A page that was opened for one record (a visit, a patient) must not act on
 * another record that the session holds later. The page calls a controller
 * method before each phase ({@code <f:view beforePhase="..."/>}), and that
 * method calls {@link #check}. The page keeps the key of its record in its own
 * saved state. A click on a page of another record stops before the values of
 * the page are read, so no value is taken over and no action runs.
 */
public final class ShownPageCheck {

    private static final String KEY_OF_PAGE = ShownPageCheck.class.getName() + ".key";
    /** The forms of the page template. The menu must work on an old page too. */
    private static final String[] TEMPLATE_FORMS = {"menuForm", "notificationPushForm"};

    private ShownPageCheck() {
    }

    /**
     * @param record the record that is open now
     * @param id its id, or null when it is not saved
     * @param messagesId client id of the message area, which is all that a
     * refused partial request draws
     * @return false when the click was refused
     */
    public static boolean check(PhaseEvent event, Object record, Long id, String message, String messagesId) {
        FacesContext context = event.getFacesContext();
        if (event.getPhaseId() == PhaseId.RENDER_RESPONSE) {
            if (isFullRender(context)) {
                context.getViewRoot().getAttributes().put(KEY_OF_PAGE, id == null ? unsavedKey(record) : id);
            }
            return true;
        }
        if (event.getPhaseId() != PhaseId.APPLY_REQUEST_VALUES || isTemplateFormSubmitted(context)) {
            return true;
        }
        Object keyOfPage = context.getViewRoot().getAttributes().get(KEY_OF_PAGE);
        if (keyOfPage != null && (keyOfPage.equals(id) || keyOfPage.equals(unsavedKey(record)))) {
            return true;
        }
        // First, because JSF goes on with the click when this method fails later.
        context.renderResponse();
        JsfUtil.addErrorMessage(message);
        context.validationFailed();
        PartialViewContext partial = context.getPartialViewContext();
        if (partial != null && partial.isPartialRequest()) {
            // The page keeps its content. Only the message is drawn, so that no part of the open record shows in it.
            partial.getRenderIds().clear();
            partial.getRenderIds().add(messagesId);
        }
        return false;
    }

    /** After a partial update the page still shows its first record, so only a full render changes the key. */
    public static boolean isFullRender(FacesContext context) {
        PartialViewContext partial = context.getPartialViewContext();
        return partial == null || !partial.isPartialRequest() || partial.isRenderAll();
    }

    private static boolean isTemplateFormSubmitted(FacesContext context) {
        Map<String, String> parameters = context.getExternalContext().getRequestParameterMap();
        String source = parameters.get("javax.faces.source");
        for (String form : TEMPLATE_FORMS) {
            if (parameters.containsKey(form) || (source != null && source.startsWith(form + ":"))) {
                return true;
            }
        }
        return false;
    }

    /** A record that is not saved has no id. The object stays the same when it is saved. */
    private static String unsavedKey(Object record) {
        return "unsaved " + System.identityHashCode(record);
    }
}
