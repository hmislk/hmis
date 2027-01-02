package com.divudi.core.util;

import com.divudi.core.entity.Patient;
import java.io.IOException;
import java.util.Map;
import java.util.function.Supplier;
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
 * <p>
 * A page that edits a record uses {@link #check}. A billing page, on which the
 * user selects the patient, uses {@link #checkBillPage}.
 */
public final class ShownPageCheck {

    private static final String KEY_OF_PAGE = ShownPageCheck.class.getName() + ".key";
    /** Name of the text in the request, and client id of the area at the top of the page template that shows it. */
    static final String REFUSED_PAGE_MESSAGE = "refusedPageMessage";
    /**
     * The forms of the page template. The menu must work on an old page too.
     * The menu is a composite component, so the client id of a form has a
     * prefix, for example {@code j_idt146:menuForm}. depositMenuForm and
     * paymentMenuForm are the side menus of the deposit pages and the payment
     * pages. They hold menu buttons only.
     */
    private static final String[] TEMPLATE_FORMS = {"menuForm", "notificationPushForm",
        "depositMenuForm", "paymentMenuForm"};
    private static final String UNSAVED = "unsaved ";
    /** Request attribute of a click that passed the check of a billing page. */
    private static final String ACCEPTED = ShownPageCheck.class.getName() + ".accepted";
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
        private final String mark;

        /**
         * @param savedRecord text for a page of a saved record
         * @param newRecord text for a page of a new record
         * @param newRecordIsSaved text for a page of a new record that was saved in the meantime
         * @param nextPage view id without a form of the record, for a click that loads the page
         */
        public Refusal(String savedRecord, String newRecord, String newRecordIsSaved, String nextPage) {
            this("", savedRecord, newRecord, newRecordIsSaved, nextPage);
        }

        /**
         * @param mark put before the number of the text in the address, so that
         * the next page finds the text of this refusal
         */
        public Refusal(String mark, String savedRecord, String newRecord, String newRecordIsSaved, String nextPage) {
            this.mark = mark;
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
            return mark + (text.equals(savedRecord) ? "1" : text.equals(newRecord) ? "2" : "3");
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
        String text = refusal.savedRecord;
        if (unsavedKey(record).equals(keyOfPage)) {
            text = refusal.newRecordIsSaved;
        } else if (String.valueOf(keyOfPage).startsWith(UNSAVED)) {
            text = refusal.newRecord;
        }
        refuse(context, refusal, text);
        return false;
    }

    /**
     * For a billing page, where the user selects or enters the patient on the
     * page. The page checks its patient before it acts on a click. A full render
     * takes the patient of the page. So does a partial request that passed the
     * check. A refused request never does, and neither does a partial request of
     * the menu.
     * <p>
     * A new patient passes also after it is saved. Settle depends on that.
     *
     * @param open the patient in the bean. It is read for a click only
     * @param shown the patient that the page draws. It is asked for only when the
     * page takes its patient
     * @return false when the click was refused
     */
    public static boolean checkBillPage(PhaseEvent event, Patient open, Supplier<Patient> shown, Refusal refusal) {
        FacesContext context = event.getFacesContext();
        if (event.getPhaseId() == PhaseId.RENDER_RESPONSE) {
            Map<String, Object> request = context.getExternalContext().getRequestMap();
            if (!request.containsKey(REFUSED_PAGE_MESSAGE)
                    && (isFullRender(context) || request.containsKey(ACCEPTED))) {
                Patient patient = shown.get();
                Object keyOfShown = patient.getId() == null ? unsavedKey(patient) : patient.getId();
                context.getViewRoot().getAttributes().put(KEY_OF_PAGE, keyOfShown);
            }
            return true;
        }
        if (event.getPhaseId() != PhaseId.APPLY_REQUEST_VALUES || isTemplateFormSubmitted(context)) {
            return true;
        }
        Object keyOfPage = context.getViewRoot().getAttributes().get(KEY_OF_PAGE);
        if (open != null && (unsavedKey(open).equals(keyOfPage)
                || open.getId() != null && open.getId().equals(keyOfPage))) {
            context.getExternalContext().getRequestMap().put(ACCEPTED, Boolean.TRUE);
            return true;
        }
        refuse(context, refusal,
                String.valueOf(keyOfPage).startsWith(UNSAVED) ? refusal.newRecord : refusal.savedRecord);
        return false;
    }

    private static void refuse(FacesContext context, Refusal refusal, String text) {
        // First, because JSF goes on with the click when this method fails later.
        context.renderResponse();
        context.validationFailed();
        context.getExternalContext().getRequestMap().put(REFUSED_PAGE_MESSAGE, text);
        PartialViewContext partial = context.getPartialViewContext();
        if (partial != null && partial.isPartialRequest()) {
            partial.getRenderIds().clear();
            partial.getRenderIds().add(REFUSED_PAGE_MESSAGE);
        } else {
            goTo(context, refusal.nextPage + "?" + REFUSED + "=" + refusal.numberOf(text));
        }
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
