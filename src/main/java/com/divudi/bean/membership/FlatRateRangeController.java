package com.divudi.bean.membership;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.FlatRateDiscountService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * The flat rate ranges section of the Discount Scheme page (#26592). It works on
 * the scheme that is selected in {@link PaymentSchemeController}.
 */
@Named
@SessionScoped
public class FlatRateRangeController implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private PaymentSchemeController paymentSchemeController;
    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @EJB
    private FlatRateDiscountService flatRateDiscountService;

    private Long loadedSchemeId;
    private List<PaymentSchemeDiscount> ranges = new ArrayList<>();

    private Long editingRangeId;
    private PaymentMethod paymentMethod;
    private Double fromAmount;
    private Double toAmount;
    private Double percentage;

    /**
     * True when the user can see the Flat Rate tick: the application option is
     * on and the user has the privilege of the discount scheme pages.
     */
    public boolean isFlatRateAvailable() {
        return configOptionApplicationController.getBooleanValueByKey(FlatRateDiscountService.FLAT_RATE_ENABLED_KEY, false)
                && webUserController.hasPrivilege("MembershipSchemes");
    }

    /**
     * True when the ranges section is shown. It also loads the ranges when the
     * selected scheme is not the one that is loaded.
     */
    public boolean isRangesShown() {
        PaymentScheme scheme = paymentSchemeController.getCurrent();
        if (!isFlatRateAvailable() || scheme.getId() == null || !scheme.isFlatRate()) {
            reset();
            return false;
        }
        if (!Objects.equals(loadedSchemeId, scheme.getId())) {
            reload();
        }
        return true;
    }

    /**
     * Forgets the loaded ranges and the entry fields, so that the next display
     * reads the selected scheme again.
     */
    public void reset() {
        clearEntry();
        loadedSchemeId = null;
        ranges = new ArrayList<>();
    }

    private void reload() {
        clearEntry();
        PaymentScheme scheme = paymentSchemeController.getCurrent();
        loadedSchemeId = scheme.getId();
        ranges = flatRateDiscountService.fetchAllFlatRateRanges(scheme);
    }

    public void clearEntry() {
        editingRangeId = null;
        paymentMethod = null;
        fromAmount = null;
        toAmount = null;
        percentage = null;
    }

    public void saveRange() {
        if (!isChangeAllowed() || !isSchemeOnScreenSelected()) {
            return;
        }
        // The range to change comes with the form: another browser tab can have opened another range.
        editingRangeId = requestId("flatRateRangeId");
        boolean isNew = editingRangeId == null;
        String error = flatRateDiscountService.saveFlatRateRange(paymentSchemeController.getCurrent(), paymentMethod,
                editingRangeId, fromAmount, toAmount, percentage, sessionController.getLoggedUser());
        if (error != null) {
            JsfUtil.addErrorMessage(error);
            return;
        }
        reload();
        JsfUtil.addSuccessMessage(isNew ? "Range added." : "Range updated.");
    }

    /**
     * Puts the range of the clicked row in the entry fields.
     */
    public void editRange() {
        if (!isChangeAllowed() || !isSchemeOnScreenSelected()) {
            return;
        }
        Long rangeId = requestId("rangeId");
        reload();
        for (PaymentSchemeDiscount range : ranges) {
            if (range.getId() != null && range.getId().equals(rangeId)) {
                editingRangeId = range.getId();
                paymentMethod = range.getPaymentMethod();
                fromAmount = range.getFromPrice() == null ? 0.0 : range.getFromPrice();
                toAmount = hasUpperLimit(range) ? range.getToPrice() : null;
                percentage = range.getDiscountPercent();
                return;
            }
        }
        JsfUtil.addErrorMessage("The range was not found. Select the Discount Scheme again.");
    }

    public void removeRange() {
        if (!isChangeAllowed() || !isSchemeOnScreenSelected()) {
            return;
        }
        String error = flatRateDiscountService.retireFlatRateRange(paymentSchemeController.getCurrent(),
                requestId("rangeId"), sessionController.getLoggedUser());
        reload();
        if (error != null) {
            JsfUtil.addErrorMessage(error);
            return;
        }
        JsfUtil.addSuccessMessage("Range removed.");
    }

    public boolean hasUpperLimit(PaymentSchemeDiscount range) {
        return range.getToPrice() != null && range.getToPrice() > FlatRateDiscountService.NO_UPPER_LIMIT;
    }

    // Every action checks again what the page checks before it shows the section.
    private boolean isChangeAllowed() {
        if (isFlatRateAvailable()) {
            return true;
        }
        JsfUtil.addErrorMessage("You cannot change Flat Rate ranges. Check your privilege and the application option.");
        return false;
    }

    // The selected scheme is held in the session, so another browser tab can
    // change it. A button then must not act on a scheme the user does not see.
    private boolean isSchemeOnScreenSelected() {
        Long selected = paymentSchemeController.getCurrent().getId();
        if (selected != null && selected.equals(requestId("flatRateSchemeId"))) {
            return true;
        }
        reload();
        JsfUtil.addErrorMessage("The selected Discount Scheme changed. Check the ranges and try again.");
        return false;
    }

    private static Long requestId(String name) {
        String value = FacesContext.getCurrentInstance().getExternalContext().getRequestParameterMap().get(name);
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public Long getSchemeId() {
        return loadedSchemeId;
    }

    public List<PaymentSchemeDiscount> getRanges() {
        return ranges;
    }

    public Long getEditingRangeId() {
        return editingRangeId;
    }

    public boolean isEditing() {
        return editingRangeId != null;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public Double getFromAmount() {
        return fromAmount;
    }

    public void setFromAmount(Double fromAmount) {
        this.fromAmount = fromAmount;
    }

    public Double getToAmount() {
        return toAmount;
    }

    public void setToAmount(Double toAmount) {
        this.toAmount = toAmount;
    }

    public Double getPercentage() {
        return percentage;
    }

    public void setPercentage(Double percentage) {
        this.percentage = percentage;
    }

}
