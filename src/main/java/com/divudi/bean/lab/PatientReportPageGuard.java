package com.divudi.bean.lab;

import com.divudi.core.util.JsfUtil;
import java.io.IOException;
import java.util.Collections;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.faces.event.PhaseEvent;
import javax.faces.event.PhaseId;
import javax.faces.event.PhaseListener;

/**
 * Stops a stale tab from writing into the wrong patient report.
 * <p>
 * {@link PatientReportController} is session scoped and holds one current
 * report. When the user opens report X, then opens report Y in another tab,
 * a post from the X tab would apply X's typed values to Y's value rows and
 * save Y. The report pages post the id of the report they show in the
 * {@link #PARAM} field. Before JSF applies any posted value, this listener
 * compares that id with the session report. On a mismatch it applies and
 * saves nothing and reloads the report page that fits the session report
 * (the bypass page only for a bypass-sample-workflow test).
 * <p>
 * A post without the field (for example a form in the page template) is not
 * checked.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public class PatientReportPageGuard implements PhaseListener {

    private static final long serialVersionUID = 1L;

    /**
     * Name of the hidden request field that carries the id of the report the
     * page showed when it was rendered.
     */
    public static final String PARAM = "patientReportPageId";

    static final String NORMAL_REPORT_VIEW = "/lab/patient_report.xhtml";
    static final String BYPASS_REPORT_VIEW = "/lab/patient_report_without_sample_sending_process.xhtml";

    @Override
    public void beforePhase(PhaseEvent event) {
        FacesContext context = event.getFacesContext();
        if (context == null || !context.isPostback()
                || context.getResponseComplete() || context.getRenderResponse()) {
            return;
        }
        ExternalContext ec = context.getExternalContext();
        String posted = ec.getRequestParameterMap().get(PARAM);
        if (posted == null) {
            return;
        }
        PatientReportController controller = context.getApplication()
                .evaluateExpressionGet(context, "#{patientReportController}", PatientReportController.class);
        if (controller == null || controller.isPageReportCurrent(posted)) {
            return;
        }
        JsfUtil.addErrorMessage("Nothing was saved. This tab showed a different report from the one you opened last. "
                + "The page now shows the last report you opened. Check the patient name before you continue.");
        ec.getFlash().setKeepMessages(true);
        String viewId = context.getViewRoot() == null ? null : context.getViewRoot().getViewId();
        viewId = reportViewIdFor(controller, viewId);
        if (viewId == null) {
            context.renderResponse();
            return;
        }
        try {
            ec.redirect(context.getApplication().getViewHandler()
                    .getRedirectURL(context, viewId, Collections.emptyMap(), false));
            context.responseComplete();
        } catch (IOException e) {
            System.err.println("PatientReportPageGuard redirect failed: " + e.getMessage());
            // Still skip applying values and the action.
            context.renderResponse();
        }
    }

    /**
     * The lab report page that fits the session report. A normal test must
     * not reload on the bypass page, which is only for tests marked "bypass
     * sample workflow", and a microbiology report has its own page. Any other
     * view is kept as it is.
     */
    static String reportViewIdFor(PatientReportController controller, String viewId) {
        if (viewId == null) {
            return null;
        }
        if (!NORMAL_REPORT_VIEW.equals(viewId) && !BYPASS_REPORT_VIEW.equals(viewId)) {
            return viewId;
        }
        if (controller.isCurrentReportBypassSampleWorkflow()) {
            return BYPASS_REPORT_VIEW;
        }
        return controller.patientReportPageFor(controller.getCurrentPatientReport()) + ".xhtml";
    }

    @Override
    public void afterPhase(PhaseEvent event) {
        // Nothing to do after the phase.
    }

    @Override
    public PhaseId getPhaseId() {
        return PhaseId.APPLY_REQUEST_VALUES;
    }
}
