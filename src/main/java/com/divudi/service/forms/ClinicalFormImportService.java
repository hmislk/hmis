package com.divudi.service.forms;

import com.divudi.core.data.web.ComponentDataType;
import com.divudi.core.data.web.ComponentPresentationType;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.web.DesignComponent;
import com.divudi.core.entity.web.DesignComponentChoice;
import com.divudi.core.facade.web.DesignComponentChoiceFacade;
import com.divudi.core.facade.web.DesignComponentFacade;
import com.divudi.core.util.forms.ClinicalFormRules;
import com.divudi.core.util.forms.FormCalculator;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Creates a clinical form, with its fields, choices and child forms, from a
 * JSON description. The whole description is checked before anything is saved.
 */
@Stateless
public class ClinicalFormImportService {

    @EJB
    private DesignComponentFacade designComponentFacade;
    @EJB
    private DesignComponentChoiceFacade designComponentChoiceFacade;

    public static class ImportResult implements Serializable {

        private static final long serialVersionUID = 1L;

        private final boolean ok;
        private final String message;
        private final Long formId;

        public ImportResult(boolean ok, String message, Long formId) {
            this.ok = ok;
            this.message = message;
            this.formId = formId;
        }

        public boolean isOk() {
            return ok;
        }

        public String getMessage() {
            return message;
        }

        public Long getFormId() {
            return formId;
        }
    }

    static final class FieldSpec {

        DesignComponent field;
        final List<DesignComponentChoice> choices = new ArrayList<>();
    }

    static final class FormSpec {

        DesignComponent form;
        final List<FieldSpec> fields = new ArrayList<>();
        final List<FormSpec> children = new ArrayList<>();
    }

    private static final class ImportException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        ImportException(String message) {
            super(message);
        }
    }

    public ImportResult importForm(String json, WebUser user) {
        if (user == null) {
            return new ImportResult(false, "You are not logged in.", null);
        }
        FormSpec spec;
        try {
            spec = parse(json);
        } catch (IllegalArgumentException e) {
            return new ImportResult(false, e.getMessage(), null);
        }
        List<FormSpec> all = new ArrayList<>();
        all.add(spec);
        all.addAll(spec.children);
        for (FormSpec f : all) {
            if (formWithCodeExists(f.form.getCode())) {
                return new ImportResult(false, "A form with the code \"" + f.form.getCode() + "\" already exists.", null);
            }
        }
        save(spec, null);
        for (FormSpec child : spec.children) {
            save(child, spec.form);
        }
        designComponentFacade.flush();
        return new ImportResult(true, "Imported \"" + spec.form.getName() + "\" with " + spec.children.size()
                + " child forms.", spec.form.getId());
    }

    private boolean formWithCodeExists(String code) {
        Map<String, Object> m = new HashMap<>();
        m.put("pt", ComponentPresentationType.DataEntryForm);
        m.put("ret", false);
        m.put("code", code);
        return !designComponentFacade.findByJpql("select d from DesignComponent d "
                + " where d.componentPresentationType=:pt and d.retired=:ret and d.code=:code", m).isEmpty();
    }

    private void save(FormSpec spec, DesignComponent parent) {
        spec.form.setParent(parent);
        designComponentFacade.create(spec.form);
        for (FieldSpec f : spec.fields) {
            f.field.setDataEntryForm(spec.form);
            designComponentFacade.create(f.field);
            for (DesignComponentChoice choice : f.choices) {
                choice.setDesignComponent(f.field);
                designComponentChoiceFacade.create(choice);
            }
        }
    }

    /**
     * Builds the unsaved entities.
     *
     * @throws IllegalArgumentException with a message for the user
     */
    static FormSpec parse(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("The JSON is empty.");
        }
        try {
            Set<String> formCodes = new HashSet<>();
            JSONObject root = new JSONObject(json);
            FormSpec spec = parseForm(root, formCodes);
            JSONArray children = root.optJSONArray("children");
            if (children != null) {
                for (int i = 0; i < children.length(); i++) {
                    JSONObject child = children.getJSONObject(i);
                    if (child.has("children")) {
                        throw new ImportException("A child form cannot have child forms.");
                    }
                    FormSpec childSpec = parseForm(child, formCodes);
                    childSpec.form.setOrderNo(child.optInt("orderNo", i + 1));
                    spec.children.add(childSpec);
                }
            }
            return spec;
        } catch (JSONException e) {
            throw new IllegalArgumentException("The JSON is not valid: " + e.getMessage());
        } catch (ImportException e) {
            throw new IllegalArgumentException(e.getMessage());
        }
    }

    private static FormSpec parseForm(JSONObject o, Set<String> formCodes) {
        DesignComponent form = new DesignComponent();
        form.setCode(required(o, "code", "Each form needs a \"code\"."));
        form.setName(required(o, "name", "Each form needs a \"name\"."));
        if (!formCodes.add(form.getCode().toLowerCase(Locale.ROOT))) {
            throw new ImportException("The form code \"" + form.getCode() + "\" is used twice.");
        }
        form.setComponentPresentationType(ComponentPresentationType.DataEntryForm);
        form.setRestricted(o.optBoolean("restricted", false));
        form.setFormVersion(1);

        FormSpec spec = new FormSpec();
        spec.form = form;
        JSONArray fields = o.optJSONArray("fields");
        if (fields == null) {
            return spec;
        }
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < fields.length(); i++) {
            FieldSpec field = parseField(fields.getJSONObject(i), i + 1);
            String code = field.field.getCode();
            if (!codes.add(code)) {
                throw new ImportException("Form \"" + form.getCode() + "\": the field code \"" + code
                        + "\" is used twice.");
            }
            spec.fields.add(field);
        }
        for (FieldSpec field : spec.fields) {
            String script = field.field.getCalculationScript();
            if (script != null) {
                try {
                    FormCalculator.check(script, codes);
                } catch (FormCalculator.FormulaException e) {
                    throw new ImportException("Script of \"" + field.field.getName() + "\": " + e.getMessage());
                }
            }
        }
        return spec;
    }

    private static FieldSpec parseField(JSONObject o, int orderNo) {
        DesignComponent field = new DesignComponent();
        field.setName(required(o, "name", "Each field needs a \"name\"."));
        field.setCode(required(o, "code", "Field \"" + field.getName() + "\" needs a \"code\"."));
        field.setOrderNo(orderNo);
        field.setRequired(o.optBoolean("required", false));
        field.setSectionTitle(text(o, "section"));
        field.setUnit(text(o, "unit"));
        field.setRepeatGroup(text(o, "repeatGroup"));
        field.setPlaceholder(text(o, "placeholder"));
        field.setDecimalPlaces(wholeNumber(o, "decimals"));
        field.setMaxLength(wholeNumber(o, "maxLength"));
        field.setMinValue(number(o, "min"));
        field.setMaxValue(number(o, "max"));
        String script = o.optString("script", "").trim();
        field.setCalculationScript(script.isEmpty() ? null : script);
        String target = text(o, "encounterTarget");
        if (target != null && !target.equals("WEIGHT") && !target.equals("HEIGHT")) {
            throw new ImportException("\"encounterTarget\" must be WEIGHT or HEIGHT.");
        }
        field.setEncounterTarget(target);

        FieldSpec spec = new FieldSpec();
        spec.field = field;
        String type = required(o, "type", "Field \"" + field.getName() + "\" needs a \"type\".");
        switch (type) {
            case "TEXT":
                types(field, ComponentPresentationType.Input_text, ComponentDataType.Short_Text);
                // A one-line answer is stored in a 255 character column
                if (field.getMaxLength() != null && field.getMaxLength() > ClinicalFormRules.SHORT_TEXT_LIMIT) {
                    field.setMaxLength(ClinicalFormRules.SHORT_TEXT_LIMIT);
                }
                break;
            case "LONG_TEXT":
                types(field, ComponentPresentationType.Input_text_Area, ComponentDataType.Long_Text);
                break;
            case "NUMBER":
                types(field, ComponentPresentationType.Input_Number, ComponentDataType.Double);
                break;
            case "DATE":
                types(field, ComponentPresentationType.Calendar, ComponentDataType.Date);
                break;
            case "CHECK":
                types(field, ComponentPresentationType.SelectBooleanCheckBox, ComponentDataType.Boolean);
                break;
            case "YES_NO":
                types(field, ComponentPresentationType.SelectOneRadio, ComponentDataType.Short_Text);
                spec.choices.add(choice("Y", "Yes", 1));
                spec.choices.add(choice("N", "No", 2));
                break;
            case "CHOOSE_ONE":
                types(field, ComponentPresentationType.SelectOneRadio, ComponentDataType.Short_Text);
                parseOptions(o, spec);
                break;
            case "CHOOSE_MANY":
                types(field, ComponentPresentationType.SelectManyButton, ComponentDataType.Long_Text);
                parseOptions(o, spec);
                break;
            default:
                throw new ImportException("Field \"" + field.getName() + "\": unknown type \"" + type + "\".");
        }
        boolean number = "NUMBER".equals(type);
        if (field.getCalculationScript() != null && !number) {
            throw new ImportException("Field \"" + field.getName() + "\": only a NUMBER field can have a \"script\".");
        }
        if (field.getEncounterTarget() != null && !number) {
            throw new ImportException("Field \"" + field.getName()
                    + "\": only a NUMBER field can have an \"encounterTarget\".");
        }
        if (field.getEncounterTarget() != null && field.getRepeatGroup() != null) {
            throw new ImportException("Field \"" + field.getName()
                    + "\": a field in a repeat group cannot have an \"encounterTarget\".");
        }
        if (field.getMinValue() != null && field.getMaxValue() != null && field.getMinValue() > field.getMaxValue()) {
            throw new ImportException("Field \"" + field.getName() + "\": \"min\" is greater than \"max\".");
        }
        return spec;
    }

    private static void parseOptions(JSONObject o, FieldSpec spec) {
        JSONArray options = o.optJSONArray("options");
        if (options == null || options.length() == 0) {
            throw new ImportException("Field \"" + spec.field.getName() + "\" needs \"options\".");
        }
        for (int i = 0; i < options.length(); i++) {
            JSONObject option = options.getJSONObject(i);
            String value = required(option, "value", "Each option needs a \"value\".");
            String label = text(option, "label");
            // Stored multi-select answers are joined with this character
            if (value.contains("|")) {
                throw new ImportException("An option value cannot contain \"|\".");
            }
            spec.choices.add(choice(value, label == null ? value : label, i + 1));
        }
    }

    private static DesignComponentChoice choice(String value, String label, int orderNo) {
        DesignComponentChoice c = new DesignComponentChoice();
        c.setValue(value);
        c.setLabel(label);
        c.setOrderNo(orderNo);
        return c;
    }

    private static void types(DesignComponent field, ComponentPresentationType presentation, ComponentDataType data) {
        field.setComponentPresentationType(presentation);
        field.setComponentDataType(data);
    }

    private static String text(JSONObject o, String key) {
        String value = o.isNull(key) ? "" : o.get(key).toString().trim();
        if (value.length() > 255) {
            throw new ImportException("\"" + key + "\" is longer than 255 characters.");
        }
        return value.isEmpty() ? null : value;
    }

    private static String required(JSONObject o, String key, String message) {
        String value = text(o, key);
        if (value == null) {
            throw new ImportException(message);
        }
        return value;
    }

    private static Integer wholeNumber(JSONObject o, String key) {
        return o.isNull(key) ? null : o.getInt(key);
    }

    private static Double number(JSONObject o, String key) {
        return o.isNull(key) ? null : o.getDouble(key);
    }
}
