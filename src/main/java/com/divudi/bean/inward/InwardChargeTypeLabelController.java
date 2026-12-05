package com.divudi.bean.inward;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.util.JsfUtil;
import java.io.Serializable;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.PostConstruct;
import javax.inject.Inject;
import javax.inject.Named;
import javax.faces.view.ViewScoped;

/**
 * Backing bean for the inward charge type label configuration admin page.
 * Allows hospital admins to set custom display names for each InwardChargeType
 * enum value, stored as application-scoped ConfigOption entries. Also allows
 * setting per-type ordering numbers used to order charge type columns in
 * reports (Report Order) and, in future, on the Final Bill (Final Bill Order)
 * (issue #23340).
 */
@Named
@ViewScoped
public class InwardChargeTypeLabelController implements Serializable {

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    private List<InwardChargeType> chargeTypes;
    private Map<String, String> labelMap;
    private Map<String, String> reportOrderMap;
    private Map<String, String> finalBillOrderMap;
    private Map<String, String> finalBillGroupMap;
    private Map<String, String> vatPercentageMap;
    private Map<String, Boolean> discountableMap;

    @PostConstruct
    public void init() {
        chargeTypes = Arrays.asList(InwardChargeType.values());
        labelMap = new HashMap<>();
        reportOrderMap = new HashMap<>();
        finalBillOrderMap = new HashMap<>();
        finalBillGroupMap = new HashMap<>();
        vatPercentageMap = new HashMap<>();
        discountableMap = new HashMap<>();
        // Batched: on a hospital's first visit to this page, most/all of these
        // ~187 x 4 rows are missing and would otherwise be lazily created one at
        // a time, each triggering its own synchronized full ConfigOption cache
        // reload (found in review). seedInBatch() defers that reload to once,
        // after every row in this loop has been seeded.
        configOptionApplicationController.seedInBatch(() -> {
            for (InwardChargeType type : chargeTypes) {
                String custom = configOptionApplicationController.getShortTextValueByKey(
                        "Inward Charge Type Label - " + type.name(), "");
                labelMap.put(type.name(), custom == null ? "" : custom);
                // Kept as String (not Integer) the same way labelMap is: a p:inputText
                // bound to a Map<String, Integer> entry submits a raw String, since
                // MapELResolver.setValue() puts the value as-is without consulting the
                // map's erased generic type — an Integer-typed map caused a
                // ClassCastException on save (issue #23340 QA). Parsed back to int only
                // where actually needed, in orderOrDefault().
                reportOrderMap.put(type.name(), String.valueOf(configOptionApplicationController.getInwardChargeTypeReportOrder(type)));
                finalBillOrderMap.put(type.name(), String.valueOf(configOptionApplicationController.getInwardChargeTypeFinalBillOrder(type)));
                finalBillGroupMap.put(type.name(), configOptionApplicationController.getInwardChargeTypeFinalBillGroup(type));
                // Read-only getter: shows 0 for a type that has no VAT key yet.
                vatPercentageMap.put(type.name(), formatPercentage(configOptionApplicationController.getInwardVatPercentage(type)));
                // Read-only getter: a type with no key is discountable (issue #26527).
                discountableMap.put(type.name(), configOptionApplicationController.isInwardChargeTypeDiscountable(type));
            }
        });
    }

    public void saveAll() {
        if (!validateVatInputs(chargeTypes)) {
            return;
        }
        for (InwardChargeType type : chargeTypes) {
            String custom = labelMap.get(type.name());
            configOptionApplicationController.saveInwardChargeTypeLabel(type, custom);
            configOptionApplicationController.saveInwardChargeTypeReportOrder(type, orderOrDefault(reportOrderMap, type));
            configOptionApplicationController.saveInwardChargeTypeFinalBillOrder(type, orderOrDefault(finalBillOrderMap, type));
            configOptionApplicationController.saveInwardChargeTypeFinalBillGroup(type, finalBillGroupMap.get(type.name()));
            saveVatPercentage(type);
            saveDiscountable(type);
        }
    }

    public void saveOne(InwardChargeType type) {
        if (!validateVatInputs(Arrays.asList(type))) {
            return;
        }
        String custom = labelMap.get(type.name());
        configOptionApplicationController.saveInwardChargeTypeLabel(type, custom);
        configOptionApplicationController.saveInwardChargeTypeReportOrder(type, orderOrDefault(reportOrderMap, type));
        configOptionApplicationController.saveInwardChargeTypeFinalBillOrder(type, orderOrDefault(finalBillOrderMap, type));
        configOptionApplicationController.saveInwardChargeTypeFinalBillGroup(type, finalBillGroupMap.get(type.name()));
        saveVatPercentage(type);
        saveDiscountable(type);
    }

    /**
     * Saves the discountable flag of one charge type (issue #26527). Applies to
     * the whole instance. A missing map entry leaves the stored value alone.
     */
    private void saveDiscountable(InwardChargeType type) {
        Boolean value = discountableMap.get(type.name());
        if (value != null) {
            configOptionApplicationController.saveInwardChargeTypeDiscountable(type, value);
        }
    }

    /**
     * Saves the VAT rate (percent) of one charge type (issue #17491). Kept as
     * String like the other maps. Blank or unparsable counts as 0 (VAT off);
     * the stored key is written only when the value changed, so saving the
     * whole page does not rewrite ~190 unchanged keys. The computed VAT type
     * itself never has a rate.
     */
    private void saveVatPercentage(InwardChargeType type) {
        if (type == InwardChargeType.ComputedVAT) {
            return;
        }
        double entered = parsePercentage(vatPercentageMap.get(type.name()));
        if (entered != configOptionApplicationController.getInwardVatPercentage(type)) {
            configOptionApplicationController.saveInwardVatPercentage(type, entered);
        }
    }

    /**
     * Rejects a VAT rate outside 0-100 (blank counts as 0). On a bad value
     * nothing is saved, an error message names the charge type, and the box is
     * reset to the stored rate so the page never shows a rate that is not stored.
     */
    private boolean validateVatInputs(List<InwardChargeType> types) {
        boolean ok = true;
        for (InwardChargeType type : types) {
            if (type == InwardChargeType.ComputedVAT) {
                continue;
            }
            String text = vatPercentageMap.get(type.name());
            if (text == null || text.trim().isEmpty()) {
                continue;
            }
            boolean valid;
            try {
                valid = ConfigOptionApplicationController.isValidInwardVatPercentage(Double.parseDouble(text.trim()));
            } catch (NumberFormatException e) {
                valid = false;
            }
            if (!valid) {
                ok = false;
                JsfUtil.addErrorMessage("VAT % for " + type.name() + " must be a number from 0 to 100. Nothing was saved.");
                vatPercentageMap.put(type.name(), formatPercentage(configOptionApplicationController.getInwardVatPercentage(type)));
            }
        }
        return ok;
    }

    private double parsePercentage(String text) {
        if (text == null || text.trim().isEmpty()) {
            return 0.0;
        }
        try {
            double v = Double.parseDouble(text.trim());
            return v > 0 && v <= 100 ? v : 0.0;
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private String formatPercentage(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    /**
     * Parses the submitted order string for a type, falling back to the same
     * ordinal-based default the ConfigOptionApplicationController getters use
     * when the field was left blank or holds something unparsable (never lets
     * a bad row block the save).
     */
    private int orderOrDefault(Map<String, String> orderMap, InwardChargeType type) {
        String order = orderMap.get(type.name());
        if (order == null || order.trim().isEmpty()) {
            return (type.ordinal() + 1) * 10;
        }
        try {
            return Integer.parseInt(order.trim());
        } catch (NumberFormatException e) {
            return (type.ordinal() + 1) * 10;
        }
    }

    public List<InwardChargeType> getChargeTypes() {
        return chargeTypes;
    }

    public Map<String, String> getLabelMap() {
        return labelMap;
    }

    public void setLabelMap(Map<String, String> labelMap) {
        this.labelMap = labelMap;
    }

    public Map<String, String> getReportOrderMap() {
        return reportOrderMap;
    }

    public void setReportOrderMap(Map<String, String> reportOrderMap) {
        this.reportOrderMap = reportOrderMap;
    }

    public Map<String, String> getFinalBillOrderMap() {
        return finalBillOrderMap;
    }

    public void setFinalBillOrderMap(Map<String, String> finalBillOrderMap) {
        this.finalBillOrderMap = finalBillOrderMap;
    }

    public Map<String, String> getVatPercentageMap() {
        return vatPercentageMap;
    }

    public void setVatPercentageMap(Map<String, String> vatPercentageMap) {
        this.vatPercentageMap = vatPercentageMap;
    }

    public Map<String, Boolean> getDiscountableMap() {
        return discountableMap;
    }

    public void setDiscountableMap(Map<String, Boolean> discountableMap) {
        this.discountableMap = discountableMap;
    }

    public Map<String, String> getFinalBillGroupMap() {
        return finalBillGroupMap;
    }

    public void setFinalBillGroupMap(Map<String, String> finalBillGroupMap) {
        this.finalBillGroupMap = finalBillGroupMap;
    }
}
