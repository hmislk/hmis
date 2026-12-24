package com.divudi.bean.pharmacy;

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

    @Override
    public PhaseId getPhaseId() {
        return PhaseId.APPLY_REQUEST_VALUES;
    }

    @Override
    public void beforePhase(PhaseEvent event) {
        FacesContext context = event.getFacesContext();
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
        context.getExternalContext().getFlash().setKeepMessages(true);
        JsfUtil.addErrorMessage(GrnStateCheck.OTHER_GRN_OPENED);
        context.getApplication().getNavigationHandler().handleNavigation(context, null, LEAVE_TO);
    }

    @Override
    public void afterPhase(PhaseEvent event) {
        // Nothing to do
    }
}
