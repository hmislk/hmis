package com.divudi.core.util;

import java.io.IOException;
import java.util.Map;
import javax.faces.FacesException;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.faces.context.PartialViewContext;
import javax.faces.event.PhaseEvent;
import javax.faces.event.PhaseId;

/**
 * A page checks that its record is still the open one before it acts. The page
 * calls a controller method before each phase
 * ({@code <f:view beforePhase="..."/>}), and that method calls {@link #check}.
 * The page keeps the key of its record in its own saved state. A refused click
 * stops before the values of the page are read.
 * <p>
 * Rule: a page with this check has no {@code update="@all"}. A refused partial
 * request draws only the message, and {@code @all} would draw the whole page.
 */
public final class ShownPageCheck {

    private static final String KEY_OF_PAGE = ShownPageCheck.class.getName() + ".key";
    /** Name of the text in the request, and client id of the area at the top of the page template that shows it. */
    static final String REFUSED_PAGE_MESSAGE = "refusedPageMessage";
    /**
     * The forms of the page template. The menu must work on an old page too.
     * The menu is a composite component, so the client id of a form has a
     * prefix, for example {@code j_idt146:menuForm}.
     */
    private static final String[] TEMPLATE_FORMS = {"menuForm", "notificationPushForm"};
    private static final String UNSAVED = "unsaved ";
    /** Parameter in the address of the next page after a refused click: the number of the text. */
    private static final String REFUSED = "refused";

    private ShownPageCheck() {
    }

    /** The texts of a refused click. */
    public static final class Refusal {

        private final String savedRecord;
        private final String newRecord;
        private final String newRecordIsSaved;
        private final String nextPage;

        /**
         * @param savedRecord text for a page of a saved record
         * @param newRecord text for a page of a new record
         * @param newRecordIsSaved text for a page of a new record that was saved in the meantime
         * @param nextPage view id without a form of the record, for a click that loads the page
         */
        public Refusal(String savedRecord, String newRecord, String newRecordIsSaved, String nextPage) {
            this.savedRecord = savedRecord;
            this.newRecord = newRecord;
            this.newRecordIsSaved = newRecordIsSaved;
            this.nextPage = nextPage;
        }

        /** @return the text for the address of this page, or null when the address has no valid number */
        public String textOfAddress() {
            String number = FacesContext.getCurrentInstance().getExternalContext().getRequestParameterMap().get(REFUSED);
            for (String text : new String[]{savedRecord, newRecord, newRecordIsSaved}) {
                if (numberOf(text).equals(number)) {
                    return text;
                }
            }
            return null;
        }

        private String numberOf(String text) {
            return text.equals(savedRecord) ? "1" : text.equals(newRecord) ? "2" : "3";
        }
    }

    /**
     * For a page that edits a record. A refused partial request leaves the page
     * as it is, with the values that the user typed, and each later click is
     * refused too. A refused request that loads the page goes to another page.
     *
     * @param record the record that is open now
     * @param id its id, or null when it is not saved. The page of a new record
     * is valid only as long as that record is not saved
     * @return false when the click was refused
     */
    public static boolean check(PhaseEvent event, Object record, Long id, Refusal refusal) {
        FacesContext context = event.getFacesContext();
        Object keyOfRecord = id == null ? unsavedKey(record) : id;
        if (event.getPhaseId() == PhaseId.RENDER_RESPONSE) {
            // After a partial update the page still shows its first record.
            if (isFullRender(context)) {
                context.getViewRoot().getAttributes().put(KEY_OF_PAGE, keyOfRecord);
            }
            return true;
        }
        if (event.getPhaseId() != PhaseId.APPLY_REQUEST_VALUES || isTemplateFormSubmitted(context)) {
            return true;
        }
        Object keyOfPage = context.getViewRoot().getAttributes().get(KEY_OF_PAGE);
        if (keyOfRecord.equals(keyOfPage)) {
            return true;
        }
        // First, because JSF goes on with the click when this method fails later.
        context.renderResponse();
        context.validationFailed();
        String text = refusal.savedRecord;
        if (unsavedKey(record).equals(keyOfPage)) {
            text = refusal.newRecordIsSaved;
        } else if (String.valueOf(keyOfPage).startsWith(UNSAVED)) {
            text = refusal.newRecord;
        }
        context.getExternalContext().getRequestMap().put(REFUSED_PAGE_MESSAGE, text);
        PartialViewContext partial = context.getPartialViewContext();
        if (partial != null && partial.isPartialRequest()) {
            partial.getRenderIds().clear();
            partial.getRenderIds().add(REFUSED_PAGE_MESSAGE);
        } else {
            goTo(context, refusal.nextPage + "?" + REFUSED + "=" + refusal.numberOf(text));
        }
        return false;
    }

    private static void goTo(FacesContext context, String page) {
        ExternalContext external = context.getExternalContext();
        try {
            external.redirect(external.getRequestContextPath() + "/faces" + page);
        } catch (IOException e) {
            throw new FacesException(e);
        }
        context.responseComplete();
    }

    private static boolean isFullRender(FacesContext context) {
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

    private static String unsavedKey(Object record) {
        return UNSAVED + System.identityHashCode(record);
    }
}
