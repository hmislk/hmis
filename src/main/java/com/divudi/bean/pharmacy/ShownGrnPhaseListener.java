package com.divudi.bean.pharmacy;

import com.divudi.core.entity.Bill;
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
 * GRN behind the first one (#23810). Each costing page sends the id of the GRN
 * that it shows. This runs before any submitted value goes into the bean. On a
 * different GRN it leaves the page, and nothing is changed.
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
        String page = request.get("shownGrnPage");
        if (page == null) {
            return;
        }
        Bill current = "native".equals(page)
                ? CDI.current().select(GrnCostingNativeSqlController.class).get().getCurrentGrnBillPre()
                : CDI.current().select(GrnCostingController.class).get().getCurrentGrnBillPre();
        // The order id also tells two new GRNs apart, which have no id yet.
        Long orderId = current.getReferenceBill() == null ? null : current.getReferenceBill().getId();
        if (!GrnStateCheck.isOtherGrn(request.get("shownGrnId"), current.getId())
                && !GrnStateCheck.isOtherGrn(request.get("shownGrnOrderId"), orderId)) {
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
