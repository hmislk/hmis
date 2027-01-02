package com.divudi.bean.pharmacy;

import com.divudi.core.util.GrnNotices;
import com.divudi.core.util.GrnStateCheck;
import com.divudi.core.util.JsfUtil;
import java.util.Map;
import javax.enterprise.inject.spi.CDI;
import javax.faces.context.FacesContext;
import javax.faces.event.PhaseEvent;
import javax.faces.event.PhaseId;
import javax.faces.event.PhaseListener;

/**
 * The GRN costing controllers are session scoped, so a second tab can change the
 * GRN behind the first one (#23810). The main form of each costing page sends the
 * token of the GRN that the controller held when the page was rendered. This runs
 * before any submitted value goes into the bean. On an old token it leaves the
 * page, and nothing is changed. Other forms on the page send no token.
 */
public class ShownGrnPhaseListener implements PhaseListener {

    private static final long serialVersionUID = 1L;

    private static final String LEAVE_TO
            = "/pharmacy/pharmacy_purchase_order_list_for_recieve_dto?faces-redirect=true";
    private static final String NOTICE = "grnNotice";

    /**
     * Leaves a GRN costing page for the PO list, and shows the message there.
     */
    static void leaveToPoList(FacesContext context, String message) {
        String key = GrnNotices.put(context.getExternalContext().getSessionMap(), message);
        context.getApplication().getNavigationHandler()
                .handleNavigation(context, null, LEAVE_TO + "&" + NOTICE + "=" + key);
    }

    /**
     * The same check again, for an action that holds the lock of its controller.
     * Another GRN can be opened while the action waits for that lock (#27626).
     *
     * @return true if the page is left. The action must then write nothing, and
     * the controller must drop its open GRN: the values of the old page can be
     * in it.
     */
    static boolean leftStalePage(String tokenParameter, String currentToken) {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context == null) {
            return false;
        }
        String shown = context.getExternalContext().getRequestParameterMap().get(tokenParameter);
        // Other forms and pages send no token.
        if (shown == null || !GrnStateCheck.isStalePage(shown, currentToken)) {
            return false;
        }
        leaveToPoList(context, GrnStateCheck.OTHER_GRN_OPENED);
        return true;
    }

    private void showNotice(FacesContext context) {
        String key = context.getExternalContext().getRequestParameterMap().get(NOTICE);
        // Test the key first: this runs for every page, also before a login.
        if (key == null || context.isPostback()) {
            return;
        }
        String message = GrnNotices.get(context.getExternalContext().getSessionMap(), key);
        if (message != null) {
            JsfUtil.addErrorMessage(message);
        }
    }

    @Override
    public PhaseId getPhaseId() {
        return PhaseId.ANY_PHASE;
    }

    @Override
    public void beforePhase(PhaseEvent event) {
        FacesContext context = event.getFacesContext();
        if (event.getPhaseId() == PhaseId.RENDER_RESPONSE) {
            showNotice(context);
            return;
        }
        if (event.getPhaseId() != PhaseId.APPLY_REQUEST_VALUES) {
            return;
        }
        Map<String, String> request = context.getExternalContext().getRequestParameterMap();
        String legacy = request.get("shownGrnTokenLegacy");
        String nativeToken = request.get("shownGrnTokenNative");
        boolean stale;
        if (nativeToken != null) {
            stale = GrnStateCheck.isStalePage(nativeToken,
                    CDI.current().select(GrnCostingNativeSqlController.class).get().getPageToken());
        } else if (legacy != null) {
            stale = GrnStateCheck.isStalePage(legacy,
                    CDI.current().select(GrnCostingController.class).get().getPageToken());
        } else {
            return;
        }
        if (!stale) {
            return;
        }
        leaveToPoList(context, GrnStateCheck.OTHER_GRN_OPENED);
    }

    @Override
    public void afterPhase(PhaseEvent event) {
        // Nothing to do
    }
}
