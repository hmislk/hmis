package com.divudi.core.util;

import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.inward.Admission;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.faces.application.FacesMessage;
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
    /** Request attribute with the text, and client id of the area at the top of the page template that shows it. */
    static final String REFUSED_PAGE_MESSAGE = "refusedPageMessage";
    /** Page attribute: the page was drawn with the error of a refused click. */
    private static final String PAGE_WITH_REFUSAL = ShownPageCheck.class.getName() + ".refusal";
    /**
     * The forms of the page template. The menu must work on an old page too.
     * The menu is a composite component, so the client id of a form has a
     * prefix, for example {@code j_idt146:menuForm}.
     */
    private static final String[] TEMPLATE_FORMS = {"menuForm", "notificationPushForm"};

    private ShownPageCheck() {
    }

    /**
     * @param record the record that is open now
     * @param id its id, or null when it is not saved
     * @param messagesId client id of the message area. A refused partial
     * request draws only this area and the error at the top of the page
     * @return false when the click was refused
     */
    public static boolean check(PhaseEvent event, Object record, Long id, String message, String messagesId) {
        return check(event, message, messagesId, new Shown(record, id));
    }

    /** For a page that works with more than one open record. One other record is enough to refuse the click. */
    public static boolean check(PhaseEvent event, String message, String messagesId, Shown... open) {
        FacesContext context = event.getFacesContext();
        if (event.getPhaseId() == PhaseId.RENDER_RESPONSE) {
            if (isFullRender(context)) {
                context.getViewRoot().getAttributes().put(KEY_OF_PAGE, keysOf(open));
            }
            removeOldRefusal(context);
            return true;
        }
        if (event.getPhaseId() != PhaseId.APPLY_REQUEST_VALUES || isTemplateFormSubmitted(context)) {
            return true;
        }
        Object keyOfPage = context.getViewRoot().getAttributes().get(KEY_OF_PAGE);
        if (isSame(keyOfPage, open)) {
            return true;
        }
        // First, because JSF goes on with the click when this method fails later.
        context.renderResponse();
        context.validationFailed();
        String text = message;
        PartialViewContext partial = context.getPartialViewContext();
        if (partial != null && partial.isPartialRequest()) {
            // The page keeps its content. Only the message is drawn, so that no part of the open record shows in it.
            partial.getRenderIds().clear();
            partial.getRenderIds().add(messagesId);
            partial.getRenderIds().add(REFUSED_PAGE_MESSAGE);
        } else {
            // The page is drawn again with the open record. The user must see that the patient changed.
            String name = nameOf(open);
            text = name.isEmpty() ? message : message + " This page now shows " + name + ".";
        }
        JsfUtil.addErrorMessage(text);
        context.getExternalContext().getRequestMap().put(REFUSED_PAGE_MESSAGE, text);
        return false;
    }

    /**
     * A page that was drawn again after a refused click works for the open
     * record. The first button click that passes with no error removes the
     * error at the top, so that nobody reads it as an error of that click.
     */
    private static void removeOldRefusal(FacesContext context) {
        Map<String, Object> attributes = context.getViewRoot().getAttributes();
        if (isFullRender(context)) {
            if (context.getExternalContext().getRequestMap().containsKey(REFUSED_PAGE_MESSAGE)) {
                attributes.put(PAGE_WITH_REFUSAL, true);
            } else {
                attributes.remove(PAGE_WITH_REFUSAL);
            }
        } else if (attributes.containsKey(PAGE_WITH_REFUSAL) && isButtonClick(context) && !hasError(context)) {
            context.getPartialViewContext().getRenderIds().add(REFUSED_PAGE_MESSAGE);
            attributes.remove(PAGE_WITH_REFUSAL);
        }
    }

    /** A button sends its own id as a parameter. A list, a tab or a search box sends an event or a query. */
    private static boolean isButtonClick(FacesContext context) {
        Map<String, String> parameters = context.getExternalContext().getRequestParameterMap();
        String source = parameters.get("javax.faces.source");
        return source != null && parameters.containsKey(source) && !parameters.containsKey("javax.faces.behavior.event");
    }

    private static boolean hasError(FacesContext context) {
        FacesMessage.Severity severity = context.getMaximumSeverity();
        return context.isValidationFailed()
                || (severity != null && severity.getOrdinal() >= FacesMessage.SEVERITY_ERROR.getOrdinal());
    }

    /** Name and PHN of the patient, and the BHT number of an admission. */
    private static String nameOf(Shown... open) {
        Patient patient = null;
        String bhtNo = null;
        for (Shown shown : open) {
            if (patient == null && shown.record instanceof Patient) {
                patient = (Patient) shown.record;
            }
            if (patient == null && shown.record instanceof PatientEncounter) {
                patient = ((PatientEncounter) shown.record).getPatient();
            }
            if (shown.record instanceof Admission) {
                bhtNo = ((Admission) shown.record).getBhtNo();
            }
        }
        List<String> parts = new ArrayList<>();
        if (patient != null && patient.getPerson() != null) {
            addPart(parts, "", patient.getPerson().getNameWithTitle());
        }
        if (patient != null) {
            addPart(parts, "PHN ", patient.getPhn());
        }
        addPart(parts, "BHT ", bhtNo);
        return String.join(", ", parts);
    }

    private static void addPart(List<String> parts, String label, String value) {
        if (value != null && !value.trim().isEmpty()) {
            parts.add(label + value.trim());
        }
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
            if (source != null && (":" + source).contains(":" + form + ":")) {
                return true;
            }
            for (String name : parameters.keySet()) {
                if ((":" + name).endsWith(":" + form)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static ArrayList<Object> keysOf(Shown... open) {
        ArrayList<Object> keys = new ArrayList<>();
        for (Shown shown : open) {
            keys.add(shown.id == null ? shown.unsavedKey() : shown.id);
        }
        return keys;
    }

    private static boolean isSame(Object keysOfPage, Shown... open) {
        if (!(keysOfPage instanceof List) || ((List<?>) keysOfPage).size() != open.length) {
            return false;
        }
        for (int i = 0; i < open.length; i++) {
            Object key = ((List<?>) keysOfPage).get(i);
            if (!key.equals(open[i].id) && !key.equals(open[i].unsavedKey())) {
                return false;
            }
        }
        return true;
    }

    /**
     * Counts how often another record was opened in the session. A page of
     * record A is old after record B was opened, also when A is open again,
     * because the entries of the page were removed with the change.
     */
    public static final class Opening implements Serializable {

        private static final long serialVersionUID = 1L;
        private ArrayList<Object> keys;
        private long number;

        /** @return true when other records are open than at the last call */
        public boolean isChangedTo(Shown... open) {
            boolean changed = !isSame(keys, open);
            keys = keysOf(open);
            if (changed) {
                number++;
            }
            return changed;
        }

        public Shown asShown() {
            return new Shown(null, number);
        }
    }

    /** Request parameter of a dialog button: the id of the entry that the dialog shows. */
    public static final String SHOWN_ENTRY = "shownEntry";

    /**
     * A dialog works with the entry that was selected last in the session, and
     * another tab can select another entry of the same record.
     *
     * @return false with a message, when the dialog showed another entry
     */
    public static boolean isEntryOfDialog(Long selectedId) {
        FacesContext context = FacesContext.getCurrentInstance();
        String shown = context == null ? null : context.getExternalContext().getRequestParameterMap().get(SHOWN_ENTRY);
        if (selectedId != null && selectedId.toString().equals(shown)) {
            return true;
        }
        JsfUtil.addErrorMessage("Nothing was saved. Another entry was selected in another browser tab. Select the entry again.");
        return false;
    }

    /** A record that is open now, with its id. */
    public static final class Shown {

        private final Object record;
        private final Long id;

        public Shown(Object record, Long id) {
            this.record = record;
            this.id = id;
        }

        /** A record that is not saved has no id. The object stays the same when it is saved. */
        private String unsavedKey() {
            return "unsaved " + System.identityHashCode(record);
        }
    }
}
