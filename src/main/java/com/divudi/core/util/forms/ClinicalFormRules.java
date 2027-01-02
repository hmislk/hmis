package com.divudi.core.util.forms;

import com.divudi.core.data.web.ComponentPresentationType;
import com.divudi.core.entity.web.CaptureComponent;
import com.divudi.core.entity.web.DesignComponent;
import com.divudi.core.entity.web.DesignComponentChoice;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Rules of the clinical forms that need no container and no database.
 */
public final class ClinicalFormRules {

    /** Length of the shortTextValue column */
    public static final int SHORT_TEXT_LIMIT = 255;

    public static final Comparator<CaptureComponent> DISPLAY_ORDER = Comparator
            .comparing(CaptureComponent::getOrderNo, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(CaptureComponent::getRowIndex, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(CaptureComponent::getId, Comparator.nullsLast(Comparator.naturalOrder()));

    private ClinicalFormRules() {
    }

    public static String groupOf(CaptureComponent cc) {
        String group = cc.getRepeatGroup();
        return group == null || group.trim().isEmpty() ? null : group.trim();
    }

    public static boolean isCalculated(CaptureComponent cc) {
        return cc.getCalculationScript() != null && !cc.getCalculationScript().trim().isEmpty();
    }

    /** The value of a component as a number, or null when it has none. */
    public static Double numericValue(CaptureComponent cc) {
        if (isCalculated(cc) || cc.getDoubleValue() != null) {
            return cc.getDoubleValue();
        }
        if (cc.getIntValue() != null) {
            return cc.getIntValue().doubleValue();
        }
        if (cc.getLongValue() != null) {
            return cc.getLongValue().doubleValue();
        }
        if (cc.getRatingIntValue() != null) {
            return cc.getRatingIntValue().doubleValue();
        }
        if (cc.getBooleanValue() != null) {
            return cc.getBooleanValue() ? 1d : 0d;
        }
        if (!isBlank(cc.getShortTextValue())) {
            try {
                return new BigDecimal(cc.getShortTextValue().trim()).doubleValue();
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static boolean isBooleanInput(ComponentPresentationType type) {
        return type == ComponentPresentationType.SelectBooleanButton
                || type == ComponentPresentationType.SelectBooleanCheckBox
                || type == ComponentPresentationType.ToggleSwitch
                || type == ComponentPresentationType.TriStateCheckBox;
    }

    /**
     * True when the user has given no answer. An unticked box is no answer; a
     * tri-state box set to "no" is an answer.
     */
    public static boolean isEmptyAnswer(CaptureComponent cc) {
        if (isCalculated(cc)) {
            return cc.getDoubleValue() == null;
        }
        return isBlank(cc.getShortTextValue())
                && isBlank(cc.getLongTextValue())
                && cc.getDoubleValue() == null
                && cc.getIntValue() == null
                && cc.getLongValue() == null
                && (cc.getRatingIntValue() == null || cc.getRatingIntValue() == 0)
                && cc.getDateValue() == null
                && cc.getItemValue() == null
                && !Boolean.TRUE.equals(cc.getBooleanValue())
                && !(cc.getComponentPresentationType() == ComponentPresentationType.TriStateCheckBox
                && cc.getBooleanValue() != null);
    }

    /**
     * A form is restricted when it, or its parent form, is marked restricted.
     */
    public static boolean isRestrictedForm(DesignComponent form) {
        if (form == null) {
            return false;
        }
        return form.isRestricted() || (form.getParent() != null && form.getParent().isRestricted());
    }

    /**
     * The components of repeat group rows in which the user has entered
     * nothing. Calculated fields do not count.
     */
    public static List<CaptureComponent> emptyRepeatRows(List<CaptureComponent> components) {
        Map<String, List<CaptureComponent>> rows = new LinkedHashMap<>();
        for (CaptureComponent cc : components) {
            if (groupOf(cc) != null) {
                rows.computeIfAbsent(groupOf(cc) + "\u0000" + cc.getRowIndex(), k -> new ArrayList<>()).add(cc);
            }
        }
        List<CaptureComponent> empty = new ArrayList<>();
        for (List<CaptureComponent> row : rows.values()) {
            if (row.stream().allMatch(cc -> isCalculated(cc) || isEmptyAnswer(cc))) {
                empty.addAll(row);
            }
        }
        return empty;
    }

    /** Numbers the rows of each repeat group 0, 1, 2 in their present order. */
    public static void renumberRows(List<CaptureComponent> components) {
        Map<String, List<Integer>> groups = new LinkedHashMap<>();
        for (CaptureComponent cc : components) {
            if (groupOf(cc) != null) {
                List<Integer> indexes = groups.computeIfAbsent(groupOf(cc), k -> new ArrayList<>());
                int index = cc.getRowIndex() == null ? 0 : cc.getRowIndex();
                if (!indexes.contains(index)) {
                    indexes.add(index);
                }
            }
        }
        groups.values().forEach(Collections::sort);
        for (CaptureComponent cc : components) {
            if (groupOf(cc) == null) {
                cc.setRowIndex(null);
            } else {
                int index = cc.getRowIndex() == null ? 0 : cc.getRowIndex();
                cc.setRowIndex(groups.get(groupOf(cc)).indexOf(index));
            }
        }
    }

    /**
     * Validates the answers. Empty repeat rows are skipped.
     *
     * @param calculationErrors from FormCalculator.calculateAll
     * @return messages for the user; empty when everything is valid
     */
    public static List<String> validate(List<CaptureComponent> components,
            List<FormCalculator.CalculationError> calculationErrors) {
        Map<CaptureComponent, Boolean> skipped = new IdentityHashMap<>();
        emptyRepeatRows(components).forEach(cc -> skipped.put(cc, true));
        List<String> errors = new ArrayList<>();
        for (CaptureComponent cc : components) {
            if (!skipped.containsKey(cc)) {
                validateComponent(cc, errors);
            }
        }
        for (FormCalculator.CalculationError e : calculationErrors) {
            if (!skipped.containsKey(e.getComponent())) {
                errors.add(label(e.getComponent()) + ": " + e.getMessage());
            }
        }
        return errors;
    }

    public static void validateComponent(CaptureComponent cc, List<String> errors) {
        String label = label(cc);
        ComponentPresentationType type = cc.getComponentPresentationType();
        if (Boolean.TRUE.equals(cc.getRequired()) && !isBooleanInput(type) && isEmptyAnswer(cc)) {
            errors.add(label + " is required.");
            return;
        }
        Double number = null;
        if (cc.getDoubleValue() != null) {
            number = cc.getDoubleValue();
        } else if (cc.getIntValue() != null) {
            number = cc.getIntValue().doubleValue();
        } else if (cc.getLongValue() != null) {
            number = cc.getLongValue().doubleValue();
        } else if (cc.getRatingIntValue() != null && cc.getRatingIntValue() != 0) {
            number = cc.getRatingIntValue().doubleValue();
        }
        if (number != null) {
            if (cc.getMinValue() != null && number < cc.getMinValue()) {
                errors.add(label + " must be at least " + plain(cc.getMinValue()) + ".");
            }
            if (cc.getMaxValue() != null && number > cc.getMaxValue()) {
                errors.add(label + " must be at most " + plain(cc.getMaxValue()) + ".");
            }
        }
        boolean multiSelect = type == ComponentPresentationType.SelectCheckBoxMenu
                || type == ComponentPresentationType.SelectManyButton
                || type == ComponentPresentationType.MultiSelectListBox
                || type == ComponentPresentationType.Signature;
        if (!multiSelect) {
            Integer max = cc.getMaxLength() != null && cc.getMaxLength() > 0 ? cc.getMaxLength() : null;
            int shortMax = max == null ? SHORT_TEXT_LIMIT : Math.min(max, SHORT_TEXT_LIMIT);
            if (cc.getShortTextValue() != null && cc.getShortTextValue().length() > shortMax) {
                errors.add(label + " can have at most " + shortMax + " characters.");
            } else if (max != null && cc.getLongTextValue() != null && cc.getLongTextValue().length() > max) {
                errors.add(label + " can have at most " + max + " characters.");
            }
        }
    }

    private static String label(CaptureComponent cc) {
        String name = cc.getName() == null ? "Field" : cc.getName();
        if (groupOf(cc) == null) {
            return name;
        }
        int row = cc.getRowIndex() == null ? 1 : cc.getRowIndex() + 1;
        return name + " (" + groupOf(cc) + ", row " + row + ")";
    }

    private static String plain(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    /** One line per choice: value, a tab, label. */
    public static String choicesSnapshot(List<DesignComponentChoice> choices) {
        if (choices == null || choices.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (DesignComponentChoice c : choices) {
            String value = oneLine(c.getValue() != null ? c.getValue() : c.getLabel());
            String label = oneLine(c.getLabel() != null ? c.getLabel() : c.getValue());
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(value).append('\t').append(label);
        }
        return sb.toString();
    }

    private static String oneLine(String s) {
        return s == null ? "" : s.replaceAll("[\\t\\r\\n]+", " ");
    }

    /** value to label, in the order of the snapshot */
    public static Map<String, String> parseChoicesSnapshot(String snapshot) {
        Map<String, String> choices = new LinkedHashMap<>();
        if (snapshot == null || snapshot.isEmpty()) {
            return choices;
        }
        for (String line : snapshot.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab >= 0) {
                choices.put(line.substring(0, tab), line.substring(tab + 1));
            }
        }
        return choices;
    }

    /** A new unsaved component for a field, with the settings copied. */
    public static CaptureComponent newComponent(DesignComponent field, List<DesignComponentChoice> choices) {
        CaptureComponent cc = new CaptureComponent();
        cc.setDesignComponent(field);
        cc.setName(field.getName());
        cc.setComponentPresentationType(field.getComponentPresentationType());
        cc.setComponentDataType(field.getComponentDataType());
        cc.setPlaceholder(field.getPlaceholder());
        cc.setMinValue(field.getMinValue());
        cc.setMaxValue(field.getMaxValue());
        cc.setStepSize(field.getStepSize());
        cc.setMaxRating(field.getMaxRating());
        cc.setOnLabel(field.getOnLabel());
        cc.setOffLabel(field.getOffLabel());
        cc.setEditHtml(field.getEditHtml());
        cc.setViewHtml(field.getViewHtml());
        cc.setCode(field.getCode());
        cc.setOrderNo(field.getOrderNo());
        cc.setRequired(field.isRequired());
        cc.setSectionTitle(field.getSectionTitle());
        cc.setUnit(field.getUnit());
        cc.setDecimalPlaces(field.getDecimalPlaces());
        cc.setMaxLength(field.getMaxLength());
        cc.setRepeatGroup(field.getRepeatGroup());
        cc.setRowIndex(groupOf(cc) == null ? null : 0);
        cc.setCalculationScript(field.getCalculationScript());
        cc.setEncounterTarget(field.getEncounterTarget());
        cc.setChoicesSnapshot(choicesSnapshot(choices));
        return cc;
    }

    /**
     * Fills the snapshot values of a component saved before they existed (by
     * the inpatient forms page), from the present field definition.
     */
    public static void fillMissingSnapshot(CaptureComponent cc, List<DesignComponentChoice> choices) {
        DesignComponent field = cc.getDesignComponent();
        if (field == null || cc.getRequired() != null) {
            return;
        }
        CaptureComponent live = newComponent(field, choices);
        cc.setCode(live.getCode());
        cc.setOrderNo(live.getOrderNo());
        cc.setRequired(live.getRequired());
        cc.setSectionTitle(live.getSectionTitle());
        cc.setUnit(live.getUnit());
        cc.setDecimalPlaces(live.getDecimalPlaces());
        cc.setMaxLength(live.getMaxLength());
        cc.setRepeatGroup(live.getRepeatGroup());
        if (cc.getRowIndex() == null) {
            // A stored row number stays: only an old component has none
            cc.setRowIndex(live.getRowIndex());
        }
        cc.setCalculationScript(live.getCalculationScript());
        cc.setEncounterTarget(live.getEncounterTarget());
        cc.setChoicesSnapshot(live.getChoicesSnapshot());
    }

    /** A new empty component with the settings of another one. */
    public static CaptureComponent emptyCopy(CaptureComponent source, int rowIndex) {
        CaptureComponent cc = copy(source);
        cc.setId(null);
        cc.setCreater(null);
        cc.setCreatedAt(null);
        cc.setPatientFormEntry(null);
        cc.setDoubleValue(null);
        cc.setLongValue(null);
        cc.setIntValue(null);
        cc.setShortTextValue(null);
        cc.setLongTextValue(null);
        cc.setRatingIntValue(null);
        cc.setByteArrayValue(null);
        cc.setBooleanValue(null);
        cc.setDateValue(null);
        cc.setItemValue(null);
        cc.setRowIndex(rowIndex);
        return cc;
    }

    /** A detached copy of all persistent fields, including the id. */
    public static CaptureComponent copy(CaptureComponent s) {
        CaptureComponent c = new CaptureComponent();
        c.setId(s.getId());
        c.setName(s.getName());
        c.setDescription(s.getDescription());
        c.setType(s.getType());
        c.setParent(s.getParent());
        c.setComponentPresentationType(s.getComponentPresentationType());
        c.setComponentDataType(s.getComponentDataType());
        c.setDesignComponent(s.getDesignComponent());
        c.setDoubleValue(s.getDoubleValue());
        c.setLongValue(s.getLongValue());
        c.setIntValue(s.getIntValue());
        c.setShortTextValue(s.getShortTextValue());
        c.setLongTextValue(s.getLongTextValue());
        c.setRatingIntValue(s.getRatingIntValue());
        c.setByteArrayValue(s.getByteArrayValue());
        c.setBooleanValue(s.getBooleanValue());
        c.setItemValue(s.getItemValue());
        c.setDateValue(s.getDateValue());
        c.setPlaceholder(s.getPlaceholder());
        c.setMinValue(s.getMinValue());
        c.setMaxValue(s.getMaxValue());
        c.setStepSize(s.getStepSize());
        c.setMaxRating(s.getMaxRating());
        c.setOnLabel(s.getOnLabel());
        c.setOffLabel(s.getOffLabel());
        c.setEditHtml(s.getEditHtml());
        c.setViewHtml(s.getViewHtml());
        c.setPatientFormEntry(s.getPatientFormEntry());
        c.setCreater(s.getCreater());
        c.setCreatedAt(s.getCreatedAt());
        c.setRetired(s.isRetired());
        c.setRetirer(s.getRetirer());
        c.setRetiredAt(s.getRetiredAt());
        c.setRetireComments(s.getRetireComments());
        c.setCode(s.getCode());
        c.setOrderNo(s.getOrderNo());
        c.setRequired(s.getRequired());
        c.setSectionTitle(s.getSectionTitle());
        c.setUnit(s.getUnit());
        c.setDecimalPlaces(s.getDecimalPlaces());
        c.setMaxLength(s.getMaxLength());
        c.setRepeatGroup(s.getRepeatGroup());
        c.setRowIndex(s.getRowIndex());
        c.setCalculationScript(s.getCalculationScript());
        c.setEncounterTarget(s.getEncounterTarget());
        c.setChoicesSnapshot(s.getChoicesSnapshot());
        return c;
    }

    /** Array of {code, name, rowIndex, value}; comments, if any, come last. */
    public static String answersJson(List<CaptureComponent> components, String comments) {
        JSONArray array = new JSONArray();
        for (CaptureComponent cc : components) {
            array.put(answer(cc.getCode(), cc.getName(), cc.getRowIndex(), value(cc)));
        }
        if (!isBlank(comments)) {
            array.put(answer(null, "Comments", null, comments));
        }
        return array.toString();
    }

    private static JSONObject answer(String code, String name, Integer rowIndex, Object value) {
        JSONObject o = new JSONObject();
        o.put("code", code == null ? JSONObject.NULL : code);
        o.put("name", name == null ? JSONObject.NULL : name);
        o.put("rowIndex", rowIndex == null ? JSONObject.NULL : rowIndex);
        o.put("value", value == null ? JSONObject.NULL : value);
        return o;
    }

    private static Object value(CaptureComponent cc) {
        Date date = cc.getDateValue();
        if (date != null) {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm").format(date);
        }
        Object[] candidates = {cc.getDoubleValue(), cc.getIntValue(), cc.getLongValue(), cc.getRatingIntValue(),
            cc.getBooleanValue(), cc.getShortTextValue(), cc.getLongTextValue()};
        for (Object candidate : candidates) {
            if (candidate != null) {
                return candidate;
            }
        }
        return null;
    }
}
