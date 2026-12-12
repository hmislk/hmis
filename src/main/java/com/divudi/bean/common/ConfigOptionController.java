package com.divudi.bean.common;

import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.OptionValueType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.bean.common.EnumController;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.ConfigOption;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.ConfigOptionFacade;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.InstitutionFacade;
import javax.inject.Named;
import javax.enterprise.context.SessionScoped;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import javax.ejb.EJB;
import javax.inject.Inject;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;
import com.divudi.service.AuditService;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.primefaces.PrimeFaces;
import org.primefaces.event.FileUploadEvent;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;
import org.primefaces.model.file.UploadedFile;

/**
 *
 * @author Dr M H B Ariyaratne <buddhika.ari at gmail.com>
 */
@Named
@SessionScoped
public class ConfigOptionController implements Serializable {

    /**
     * Prefix shared by every Inward Charge Type Label ConfigOption key
     * (e.g. "Inward Charge Type Label - ROOM_CHARGE"). These options are
     * dedicated a single-purpose editor at inward/inward_charge_type_labels.xhtml
     * (InwardChargeTypeLabelController); editing them from the generic
     * Application Options screen created two out-of-sync places to change the
     * same value (issue #23257), so this generic screen refuses to
     * create/edit/delete them.
     */
    private static final String INWARD_CHARGE_TYPE_LABEL_KEY_PREFIX = "Inward Charge Type Label - ";

    /**
     * Prefix shared by every Inward Charge Type Report Order ConfigOption key
     * (e.g. "Inward Charge Type Report Order - ROOM_CHARGE"). Same dedicated
     * editor as {@link #INWARD_CHARGE_TYPE_LABEL_KEY_PREFIX} (issue #23340).
     */
    private static final String INWARD_CHARGE_TYPE_REPORT_ORDER_KEY_PREFIX = "Inward Charge Type Report Order - ";

    /**
     * Prefix shared by every Inward Charge Type Final Bill Order ConfigOption
     * key (e.g. "Inward Charge Type Final Bill Order - ROOM_CHARGE"). Same
     * dedicated editor as {@link #INWARD_CHARGE_TYPE_LABEL_KEY_PREFIX} (issue
     * #23340).
     */
    private static final String INWARD_CHARGE_TYPE_FINAL_BILL_ORDER_KEY_PREFIX = "Inward Charge Type Final Bill Order - ";

    /**
     * Prefix shared by every Inward Charge Type Final Bill Group ConfigOption
     * key (e.g. "Inward Charge Type Final Bill Group - ROOM_CHARGE"). Same
     * dedicated editor as {@link #INWARD_CHARGE_TYPE_LABEL_KEY_PREFIX}
     * (configurable Final Bill charge-type grouping, #23340 follow-up).
     */
    private static final String INWARD_CHARGE_TYPE_FINAL_BILL_GROUP_KEY_PREFIX = "Inward Charge Type Final Bill Group - ";

    @EJB
    private ConfigOptionFacade optionFacade;

    @Inject
    SessionController sessionController;

    @Inject
    WebUserController webUserController;

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    TwoFactorAuthController twoFactorAuthController;

    @Inject
    EnumController enumController;

    @EJB
    AuditService auditService;

    @EJB
    private DepartmentFacade departmentFacade;

    @EJB
    private InstitutionFacade institutionFacade;

    private ConfigOption option;
    private Institution institution;
    private Department department;
    private WebUser webUser;
    private List<ConfigOption> options;
    private List<ConfigOption> filteredOptions;
    private List<ConfigOption> selectedOptions = new ArrayList<>();
    private List<ConfigOptionDuplicateGroup> duplicateGroups;
    private UploadedFile uploadedFile;
    private boolean importReplaceMode = true; // Default to replace mode (current behavior)

    private String key;
    private String value;
    private String enumType;
    private String enumValue;
    private OptionValueType optionValueType;
    private String globalFilter;

    /**
     * Backing field for the "Add New Option" dialog's Option Key input
     * (issue #23678). Deliberately separate from {@link #key} — on the
     * Department/Institution Options pages this holds only the suffix after
     * the "&lt;Department name&gt; - " / "&lt;Institution name&gt; - " prefix,
     * which {@link #saveNewOption()} adds back before creating the row. On
     * the Application Options page, this suffix is the whole key (no
     * prefix).
     */
    private String newOptionKeySuffix;

    // ---- Hardening (#25915) ----
    public static final String SECRET_MASK_SET = "\u2022\u2022\u2022\u2022\u2022\u2022 (set)";
    public static final String SECRET_MASK_NOT_SET = "(not set)";
    private static final String SECRET_AUDIT_MASK = "(hidden)";

    /**
     * True when the key names a secret: contains (case-insensitive, ignoring
     * spaces, dashes and underscores) api key, password, passphrase, secret,
     * token, credential, access key or private key.
     * <p>
     * Exclusions (the normalised key is not secret when it ends with): url,
     * regex, parameter, maxtokens. These name a location or a setting, not a
     * secret. Only the end is tested, so "Max Tokens - API Key" stays secret.
     * One rule for pages, audit display, REST and the AI assistant.
     */
    public static boolean isSecretKey(String key) {
        if (key == null) {
            return false;
        }
        String k = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (k.endsWith("url") || k.endsWith("regex") || k.endsWith("parameter")
                || k.endsWith("maxtokens")) {
            return false;
        }
        return k.contains("apikey") || k.contains("password") || k.contains("passphrase")
                || k.contains("secret") || k.contains("token") || k.contains("credential")
                || k.contains("accesskey") || k.contains("privatekey");
    }

    /**
     * Secret options are text values. A BOOLEAN or numeric (INTEGER, LONG,
     * DOUBLE) row is not secret while its value is empty or parses as that
     * kind of value, even if its key contains a word such as "token". A
     * non-conforming value in such a row stays masked, so changing the type
     * of a row cannot reveal it.
     */
    public static boolean isSecretOption(ConfigOption o) {
        if (o == null || !isSecretKey(o.getOptionKey())) {
            return false;
        }
        OptionValueType t = o.getValueType();
        String v = o.getOptionValue();
        if (t == OptionValueType.BOOLEAN) {
            return v != null && !v.isEmpty()
                    && !"true".equalsIgnoreCase(v) && !"false".equalsIgnoreCase(v);
        }
        if (t == OptionValueType.INTEGER || t == OptionValueType.LONG || t == OptionValueType.DOUBLE) {
            return !(v == null || v.isEmpty() || v.matches("-?[0-9]+(\\.[0-9]+)?"));
        }
        return true;
    }

    /** Value for REST and AI-assistant output: masked when the row is secret. */
    public static String maskForApi(ConfigOption o) {
        if (o == null) {
            return null;
        }
        String v = o.getOptionValue();
        if (v == null || v.isEmpty()) {
            return v;
        }
        return isSecretOption(o) ? "***masked***" : v;
    }

    /** Value that is safe to render, filter, sort, export or audit-display. */
    public String displayValue(ConfigOption o) {
        if (o == null) {
            return null;
        }
        if (isSecretOption(o)) {
            String v = o.getOptionValue();
            return (v == null || v.isEmpty()) ? SECRET_MASK_NOT_SET : SECRET_MASK_SET;
        }
        return o.getOptionValue();
    }

    private static boolean isNumericTypeName(String t) {
        return "INTEGER".equals(t) || "LONG".equals(t) || "DOUBLE".equals(t);
    }

    /**
     * Value to show or store for an audit record, from the key, the recorded
     * value type (null for old rows) and the value. Non-secret keys and empty
     * values pass through; true/false passes when the type is BOOLEAN or not recorded. A plain number passes only when the
     * recorded type is INTEGER, LONG or DOUBLE; everything else is hidden.
     */
    public static String auditDisplay(String key, String valueType, String value) {
        if (!isSecretKey(key) || value == null || value.isEmpty()) {
            return value;
        }
        boolean typeRecorded = valueType != null && !valueType.isEmpty() && !"null".equalsIgnoreCase(valueType);
        if (("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value))
                && (!typeRecorded || "BOOLEAN".equalsIgnoreCase(valueType))) {
            return value;
        }
        if (isNumericTypeName(valueType) && value.matches("-?[0-9]+(\\.[0-9]+)?")) {
            return value;
        }
        return SECRET_AUDIT_MASK;
    }

    /** Value to write into audit records. */
    public static String auditValue(ConfigOption o) {
        if (o == null) {
            return null;
        }
        String v = o.getOptionValue();
        if (v == null || v.isEmpty()) {
            return v;
        }
        return isSecretOption(o) ? SECRET_AUDIT_MASK : v;
    }

    /**
     * Edit-dialog binding. For a secret option the input always starts empty;
     * an empty submit keeps the stored value, a typed value replaces it.
     */
    public boolean isEditingSecretOption() {
        return isSecretOption(option);
    }

    public String getEditOptionValue() {
        if (option == null) {
            return null;
        }
        if (isSecretOption(option)) {
            return "";
        }
        return option.getOptionValue();
    }

    public void setEditOptionValue(String v) {
        if (option == null) {
            return;
        }
        if (isSecretOption(option) && (v == null || v.isEmpty())) {
            return;
        }
        option.setOptionValue(v);
    }

    /**
     * Creates a new instance of OptionController
     */
    public ConfigOptionController() {
    }

    public List<PaymentMethod> getPaymentMethodsForOpdBilling() {
        boolean allDepartmentsUseSame = configOptionApplicationController.getBooleanValueByKey(
                "All Departments Use Same Payment Methods for OPD Billing", true);
        List<PaymentMethod> pms = new ArrayList<>();

        if (allDepartmentsUseSame || sessionController == null || sessionController.getDepartment() == null) {
            if (enumController.getPaymentMethodsForOpdBilling() != null) {
                pms.addAll(enumController.getPaymentMethodsForOpdBilling());
            }
        } else {
            for (PaymentMethod pm : PaymentMethod.values()) {
                boolean include = getBooleanValueByKey(pm.getLabel() + " is available for OPD Billing", true);
                if (include) {
                    pms.add(pm);
                }
            }
        }
        // Remove disallowed entries from the visible OPD list are only restricted under Multiple Payment Methods
        return pms;
    }

    public List<PaymentMethod> getPaymentMethodsUnderMultipleForOpdBilling() {
        // Build from the same configuration as OPD Billing but exclude Multiple/Credit/Staff
        boolean allDepartmentsUseSame = configOptionApplicationController.getBooleanValueByKey(
                "All Departments Use Same Payment Methods for OPD Billing", true);
        List<PaymentMethod> pms = new ArrayList<>();

        if (allDepartmentsUseSame || sessionController == null || sessionController.getDepartment() == null) {
            for (PaymentMethod pm : PaymentMethod.values()) {
                boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for OPD Billing", true);
                if (include) {
                    pms.add(pm);
                }
            }
        } else {
            for (PaymentMethod pm : PaymentMethod.values()) {
                boolean include = getBooleanValueByKey(pm.getLabel() + " is available for OPD Billing", true);
                if (include) {
                    pms.add(pm);
                }
            }
        }

        // Remove methods not valid inside Multiple Payments
        pms.remove(PaymentMethod.MultiplePaymentMethods);
        pms.remove(PaymentMethod.Credit);
        pms.remove(PaymentMethod.Staff);
        return pms;
    }

    public boolean getBooleanValueByKey(String key) {
        return getBooleanValueByKey(key, true);
    }

    public boolean getBooleanValueByKey(String key, boolean defaultValue) {
        String departmentName;
        if (sessionController.getDepartment() != null) {
            departmentName = sessionController.getDepartment().getName();
        } else {
            return configOptionApplicationController.getBooleanValueByKey(key, defaultValue);
        }
        String deptKey = departmentName + " - " + key;
        ConfigOption appOption = configOptionApplicationController.getApplicationOption(deptKey);
        if (appOption == null || appOption.getValueType() != OptionValueType.BOOLEAN) {
            defaultValue=configOptionApplicationController.getBooleanValueByKey(key, defaultValue);
        }
        return configOptionApplicationController.getBooleanValueByKey(deptKey, defaultValue);
    }

    public void setBooleanValueByKey(String key, boolean value) {
        String departmentName;
        if (sessionController.getDepartment() != null) {
            departmentName = sessionController.getDepartment().getName();
            configOptionApplicationController.setBooleanValueByKey(departmentName + " - " + key, value);
        } else {
            configOptionApplicationController.setBooleanValueByKey(key, value);
        }
    }

    /**
     * Read-only variant of {@link #getBooleanValueByKey(String, boolean)} —
     * resolves the same department-scoped-key-first lookup, but never
     * persists a new ConfigOption row for either the department-scoped or
     * the plain key when neither exists yet. Use this for {@code rendered}
     * gates and other pure reads; use the mutating method only where reading
     * a not-yet-configured key is meant to seed its default value.
     */
    public boolean getBooleanValueByKeyReadOnly(String key, boolean defaultValue) {
        String departmentName;
        if (sessionController.getDepartment() != null) {
            departmentName = sessionController.getDepartment().getName();
        } else {
            return configOptionApplicationController.getBooleanValueByKeyReadOnly(key, defaultValue);
        }
        String deptKey = departmentName + " - " + key;
        ConfigOption appOption = configOptionApplicationController.getApplicationOption(deptKey);
        if (appOption == null || appOption.getValueType() != OptionValueType.BOOLEAN) {
            defaultValue = configOptionApplicationController.getBooleanValueByKeyReadOnly(key, defaultValue);
        }
        return configOptionApplicationController.getBooleanValueByKeyReadOnly(deptKey, defaultValue);
    }

    /**
     * Read-only variant of a department-scoped-key-first text lookup — the
     * text-value sibling of {@link #getBooleanValueByKeyReadOnly(String, boolean)}:
     * resolves {@code "<Department name> - <key>"} first and only falls back
     * to the plain application-scoped key (and finally {@code defaultValue})
     * when no department override exists. Never persists a new ConfigOption
     * row for either key. Use this for {@code rendered="..."}/output-value
     * reads (e.g. a per-department receipt title or registration number)
     * that must not silently create configuration rows just because a page
     * was viewed.
     */
    public String getShortTextValueByKeyReadOnly(String key, String defaultValue) {
        return getShortTextValueByKeyReadOnly(key, defaultValue, sessionController.getDepartment());
    }

    /**
     * Department-explicit overload of {@link #getShortTextValueByKeyReadOnly(String, String)}.
     * Use this on print/reprint templates and anywhere else the record being
     * rendered (a {@code Bill}, etc.) carries its own department that may
     * differ from {@code sessionController.getDepartment()} — e.g. a user
     * logged into one department reprinting a bill created in another. Pass
     * {@code bill.getDepartment()} rather than relying on the session's
     * currently-selected department, or the wrong department's override
     * (or no override at all) can be shown on that bill's receipt.
     */
    public String getShortTextValueByKeyReadOnly(String key, String defaultValue, Department department) {
        if (department == null) {
            return configOptionApplicationController.getShortTextValueByKeyReadOnly(key, defaultValue);
        }
        String deptKey = department.getName() + " - " + key;
        ConfigOption appOption = configOptionApplicationController.getApplicationOption(deptKey);
        if (appOption == null || appOption.getValueType() != OptionValueType.SHORT_TEXT) {
            defaultValue = configOptionApplicationController.getShortTextValueByKeyReadOnly(key, defaultValue);
        }
        return configOptionApplicationController.getShortTextValueByKeyReadOnly(deptKey, defaultValue);
    }

    public Long getLongValueByKey(String key) {
        return getLongValueByKey(key, 0L);
    }

    /**
     * Department-scoped-key-first lookup for a LONG option, mirroring
     * {@link #getBooleanValueByKey(String, boolean)}: resolves
     * {@code "<Department name> - <key>"} first and only falls back to the plain
     * application-scoped key (and finally {@code defaultValue}) when no
     * department override exists. Use this so an admin can tune a per-department
     * value from Department Options without a code change.
     */
    public Long getLongValueByKey(String key, Long defaultValue) {
        String departmentName;
        if (sessionController.getDepartment() != null) {
            departmentName = sessionController.getDepartment().getName();
        } else {
            return configOptionApplicationController.getLongValueByKey(key, defaultValue);
        }
        String deptKey = departmentName + " - " + key;
        ConfigOption deptOption = configOptionApplicationController.getApplicationOption(deptKey);
        if (deptOption == null || deptOption.getValueType() != OptionValueType.LONG) {
            // No department override — return the plain application value without
            // letting getLongValueByKey(deptKey, ...) persist a spurious department row.
            return configOptionApplicationController.getLongValueByKey(key, defaultValue);
        }
        return configOptionApplicationController.getLongValueByKey(deptKey, defaultValue);
    }

    public String navigateToDepartmentOptions() {
        institution = null;
        department = sessionController.getDepartment();
        webUser = null;
        return "/admin/institutions/admin_mange_department_options?faces-redirect=true";
    }

    public String navigateToApplicationOptions() {
        institution = null;
        department = null;
        webUser = null;
        options = getApplicationOptions();
        return "/admin/institutions/admin_mange_application_options?faces-redirect=true";
    }

    public String navigateToApplicationOptionsWithFilter(String filterKeyword) {
        institution = null;
        department = null;
        webUser = null;
        if (filterKeyword != null && !filterKeyword.trim().isEmpty()) {
            options = searchApplicationOptions(filterKeyword);
        } else {
            options = getApplicationOptions();
        }
        return "/admin/institutions/admin_mange_application_options?faces-redirect=true";
    }

    private List<ConfigOption> searchApplicationOptions(String filterKeyword) {
        List<ConfigOption> results = searchOptions(filterKeyword);
        results.removeIf(o -> o.getDepartment() != null || o.getInstitution() != null || o.getWebUser() != null);
        return results;
    }

    public String navigateToInstitutionOptions() {
        institution = sessionController.getInstitution();
        department = sessionController.getDepartment();
        webUser = null;
        return "/admin/institutions/admin_mange_institution_options?faces-redirect=true";
    }

    public String navigateToUserOptions() {
        institution = sessionController.getInstitution();
        department = sessionController.getDepartment();
        webUser = null;
        return "/admin/institutions/admin_mange_user_options?faces-redirect=true";
    }

    /**
     * Hardening, tracked under #26862. Refuses unless the session has a normally
     * logged-in user holding the Admin or AdminInstitutions privilege (the config pages menu gate). Every method that writes
     * config through this controller calls it first.
     */
    boolean requireAdmin() {
        boolean loggedIn = sessionController != null
                && sessionController.isLogged()
                && sessionController.getLoggedUser() != null
                && sessionController.getLoggedUser().getId() != null;
        if (loggedIn && webUserController != null
                && (webUserController.hasPrivilege("Admin") || webUserController.hasPrivilege("AdminInstitutions"))) {
            return true;
        }
        JsfUtil.addErrorMessage("You are not allowed to do this. Log in as an administrator.");
        return false;
    }

    public void deleteOption(ConfigOption delo) {
        if (!requireAdmin()) {
            return;
        }
        if (delo == null) {
            JsfUtil.addErrorMessage("Nothing Selected");
            return;
        }
        if (isInwardChargeTypeLabelKey(delo.getOptionKey())) {
            JsfUtil.addErrorMessage("Inward Charge Type Labels, Orders, and Groups can only be changed from the Inward Charge Type Labels page.");
            return;
        }
        Map<String, Object> before = new HashMap<>();
        before.put("optionKey", delo.getOptionKey());
        before.put("optionValue", auditValue(delo));
        before.put("valueType", delo.getValueType() == null ? null : delo.getValueType().name());

        delo.setRetireComments("del");
        delo.setRetired(true);
        delo.setRetiredAt(new Date());
        delo.setRetirer(sessionController.getLoggedUser());

        saveOption(delo);

        Map<String, Object> after = new HashMap<>();
        after.put("optionKey", delo.getOptionKey());
        after.put("retired", true);

        auditService.logAudit(before, after, sessionController.getLoggedUser(), ConfigOption.class.getSimpleName(), "Delete Config Option");
        configOptionApplicationController.loadApplicationOptions();
        listApplicationOptions();
        JsfUtil.addSuccessMessage("Deleted");
    }

    public void bulkDeleteSelectedOptions() {
        if (!requireAdmin()) {
            return;
        }
        if (selectedOptions == null || selectedOptions.isEmpty()) {
            JsfUtil.addErrorMessage("No options selected for deletion");
            return;
        }

        int deletedCount = 0;
        int skippedInwardLabelCount = 0;
        for (ConfigOption option : selectedOptions) {
            if (option != null) {
                if (isInwardChargeTypeLabelKey(option.getOptionKey())) {
                    skippedInwardLabelCount++;
                    continue;
                }

                Map<String, Object> before = new HashMap<>();
                before.put("optionKey", option.getOptionKey());
                before.put("optionValue", auditValue(option));
                before.put("valueType", option.getValueType() == null ? null : option.getValueType().name());

                option.setRetireComments("bulk del");
                option.setRetired(true);
                option.setRetiredAt(new Date());
                option.setRetirer(sessionController.getLoggedUser());

                saveOption(option);

                Map<String, Object> after = new HashMap<>();
                after.put("optionKey", option.getOptionKey());
                after.put("retired", true);

                auditService.logAudit(before, after, sessionController.getLoggedUser(), ConfigOption.class.getSimpleName(), "Bulk Delete Config Option");
                deletedCount++;
            }
        }

        selectedOptions.clear();
        configOptionApplicationController.loadApplicationOptions();
        listApplicationOptions();
        String message = "Deleted " + deletedCount + " options";
        if (skippedInwardLabelCount > 0) {
            message += ". Skipped " + skippedInwardLabelCount
                    + " Inward Charge Type Label option(s) - change those from the Inward Charge Type Labels page.";
        }
        JsfUtil.addSuccessMessage(message);
    }

    public StreamedContent exportSelectedOptions() {
        if (selectedOptions == null || selectedOptions.isEmpty()) {
            JsfUtil.addErrorMessage("No options selected for export");
            return null;
        }

        StringBuilder csvContent = new StringBuilder();
        csvContent.append("Option Key,Option Value,Value Type,Enum Type\n");

        for (ConfigOption option : selectedOptions) {
            if (option != null) {
                csvContent.append("\"").append(escapeQuotes(option.getOptionKey())).append("\",");
                csvContent.append("\"").append(escapeQuotes(isSecretOption(option) ? "" : option.getOptionValue())).append("\",");
                csvContent.append("\"").append(option.getValueType().toString()).append("\",");
                csvContent.append("\"").append(option.getEnumType() != null ? escapeQuotes(option.getEnumType()) : "").append("\"\n");
            }
        }

        InputStream stream = new ByteArrayInputStream(csvContent.toString().getBytes(StandardCharsets.UTF_8));
        return DefaultStreamedContent.builder()
                .name("config_options_export.csv")
                .contentType("text/csv")
                .stream(() -> stream)
                .build();
    }

    private String escapeQuotes(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\"", "\"\"");
    }

    public String importOptionsFromCsv() {
        if (!requireAdmin()) {
            return null;
        }
        if (uploadedFile == null || uploadedFile.getSize() == 0) {
            JsfUtil.addErrorMessage("Please select a CSV file to import");
            return null;
        }

        try (InputStream in = uploadedFile.getInputStream()) {
            importOptionsFromFile(in);
            return "/admin/institutions/admin_mange_application_options?faces-redirect=true";
        } catch (IOException e) {
            JsfUtil.addErrorMessage("Error reading uploaded file: " + e.getMessage());
            return null;
        } finally {
            uploadedFile = null;
        }
    }

    public void handleFileUpload(FileUploadEvent event) {
        if (!requireAdmin()) {
            return;
        }
        try {
            UploadedFile file = event.getFile();
            if (file != null) {
                importOptionsFromFile(file.getInputStream());
            }
        } catch (IOException e) {
            JsfUtil.addErrorMessage("Error reading uploaded file: " + e.getMessage());
        }
    }

    public void importOptionsFromFile(InputStream inputStream) {
        if (!requireAdmin()) {
            return;
        }
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            int nRead;
            byte[] data = new byte[1024];
            while ((nRead = inputStream.read(data, 0, data.length)) != -1) {
                buffer.write(data, 0, nRead);
            }

            String content = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            String[] lines = content.split("\n");

            if (lines.length < 2) {
                JsfUtil.addErrorMessage("Invalid file format. Expected CSV with headers.");
                return;
            }

            int importedCount = 0;
            int updatedCount = 0;
            int skippedCount = 0;
            int skippedInwardLabelCount = 0;
            int skippedSecretTypeCount = 0;

            for (int i = 1; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.isEmpty()) {
                    continue;
                }

                String[] parts = parseCsvLine(line);
                if (parts.length >= 3) {
                    String optionKey = parts[0];
                    String optionValue = parts[1];
                    String valueTypeStr = parts[2];
                    String enumType = parts.length > 3 ? parts[3] : null;

                    if (optionKey != null && !optionKey.trim().isEmpty() && isInwardChargeTypeLabelKey(optionKey.trim())) {
                        // Inward Charge Type Labels are managed exclusively via
                        // inward/inward_charge_type_labels.xhtml - see saveOption().
                        skippedInwardLabelCount++;
                        continue;
                    }

                    if (optionKey != null && !optionKey.trim().isEmpty()) {
                        OptionValueType valueType;
                        try {
                            valueType = OptionValueType.valueOf(valueTypeStr);
                        } catch (IllegalArgumentException e) {
                            valueType = OptionValueType.SHORT_TEXT;
                        }

                        ConfigOption existingOption = getOptionValueByKey(optionKey, OptionScope.APPLICATION, null, null, null);

                        if (existingOption != null) {
                            if (importReplaceMode) {
                                // Replace mode: Update existing option
                                Map<String, Object> before = new HashMap<>();
                                before.put("optionKey", existingOption.getOptionKey());
                                before.put("optionValue", auditValue(existingOption));
                                before.put("valueType", existingOption.getValueType() == null ? null : existingOption.getValueType().name());

                                if (!(isSecretOption(existingOption) && (optionValue == null || optionValue.isEmpty()))) {
                                    existingOption.setOptionValue(optionValue);
                                }
                                if (isSecretKey(existingOption.getOptionKey())
                                        && existingOption.getValueType() != valueType) {
                                    skippedSecretTypeCount++;
                                } else {
                                    existingOption.setValueType(valueType);
                                }
                                if (enumType != null && !enumType.trim().isEmpty()) {
                                    existingOption.setEnumType(enumType);
                                }
                                saveOption(existingOption);

                                Map<String, Object> after = new HashMap<>();
                                after.put("optionKey", existingOption.getOptionKey());
                                after.put("optionValue", auditValue(existingOption));
                                after.put("valueType", existingOption.getValueType() == null ? null : existingOption.getValueType().name());

                                auditService.logAudit(before, after, sessionController.getLoggedUser(), ConfigOption.class.getSimpleName(), "Import Update Config Option");
                                updatedCount++;
                            } else {
                                // Import missing only mode: Skip existing options
                                skippedCount++;
                            }
                        } else {
                            ConfigOption newOption = new ConfigOption();
                            newOption.setOptionKey(optionKey);
                            newOption.setOptionValue(optionValue);
                            newOption.setValueType(valueType);
                            newOption.setScope(OptionScope.APPLICATION);
                            if (enumType != null && !enumType.trim().isEmpty()) {
                                newOption.setEnumType(enumType);
                            }
                            newOption.setCreatedAt(new Date());
                            newOption.setCreater(sessionController.getLoggedUser());
                            optionFacade.create(newOption);

                            Map<String, Object> after = new HashMap<>();
                            after.put("optionKey", newOption.getOptionKey());
                            after.put("optionValue", auditValue(newOption));
                            after.put("valueType", newOption.getValueType() == null ? null : newOption.getValueType().name());

                            auditService.logAudit(null, after, sessionController.getLoggedUser(), ConfigOption.class.getSimpleName(), "Import Create Config Option");
                            importedCount++;
                        }
                    }
                }
            }

            configOptionApplicationController.loadApplicationOptions();
            listApplicationOptions();

            String mode = importReplaceMode ? "Import and Replace" : "Import Missing Only";
            String message = mode + " completed. ";
            if (importedCount > 0) {
                message += importedCount + " new options created. ";
            }
            if (updatedCount > 0) {
                message += updatedCount + " options updated. ";
            }
            if (skippedCount > 0) {
                message += skippedCount + " existing options skipped. ";
            }
            if (skippedInwardLabelCount > 0) {
                message += skippedInwardLabelCount
                        + " Inward Charge Type Label option(s) skipped; manage them from the Inward Charge Type Labels page.";
            }
            JsfUtil.addSuccessMessage(message);
            if (skippedSecretTypeCount > 0) {
                JsfUtil.addErrorMessage(skippedSecretTypeCount
                        + " row(s) kept their current value type; the type of this kind of option cannot be changed by import.");
            }

        } catch (IOException e) {
            JsfUtil.addErrorMessage("Error processing file: " + e.getMessage());
        }
    }

    public String importAndReplaceOptionsFromCsv() {
        if (!requireAdmin()) {
            return null;
        }
        importReplaceMode = true;
        return importOptionsFromCsv();
    }

    public String importMissingOnlyOptionsFromCsv() {
        if (!requireAdmin()) {
            return null;
        }
        importReplaceMode = false;
        return importOptionsFromCsv();
    }

    private String[] parseCsvLine(String line) {
        List<String> result = new ArrayList<>();
        boolean inQuotes = false;
        StringBuilder field = new StringBuilder();

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                result.add(field.toString());
                field = new StringBuilder();
            } else {
                field.append(c);
            }
        }
        result.add(field.toString());

        return result.toArray(new String[0]);
    }

    public void saveDepartmentOption() {
        if (!requireAdmin()) {
            return;
        }
        if (getKey() == null || getKey().isEmpty()) {
            JsfUtil.addErrorMessage("No ConfigOption");
            return;
        }
        if (getValue() == null || getValue().isEmpty()) {
            JsfUtil.addErrorMessage("No ConfigOption value");
            return;
        }
        if (department == null) {
            JsfUtil.addErrorMessage("No Department");
            return;
        }
        String jpql = "";
        Map params = new HashMap();
        option = getFacade().findFirstByJpql(jpql, params);

        if (option == null) {
            option = new ConfigOption();
        } else {
            option.setOptionValue(value);

        }
        saveOption(option);
        JsfUtil.addSuccessMessage("Saved");
    }

    /**
     * Inward Charge Type Labels, Report Orders, and Final Bill Orders are all
     * edited exclusively via inward/inward_charge_type_labels.xhtml
     * (InwardChargeTypeLabelController). See
     * {@link #INWARD_CHARGE_TYPE_LABEL_KEY_PREFIX},
     * {@link #INWARD_CHARGE_TYPE_REPORT_ORDER_KEY_PREFIX}, and
     * {@link #INWARD_CHARGE_TYPE_FINAL_BILL_ORDER_KEY_PREFIX}.
     */
    public boolean isInwardChargeTypeLabelKey(String optionKey) {
        return optionKey != null
                && (optionKey.startsWith(INWARD_CHARGE_TYPE_LABEL_KEY_PREFIX)
                || optionKey.startsWith(INWARD_CHARGE_TYPE_REPORT_ORDER_KEY_PREFIX)
                || optionKey.startsWith(INWARD_CHARGE_TYPE_FINAL_BILL_ORDER_KEY_PREFIX)
                || optionKey.startsWith(INWARD_CHARGE_TYPE_FINAL_BILL_GROUP_KEY_PREFIX));
    }

    public void saveOption(ConfigOption option) {
        if (!requireAdmin()) {
            return;
        }
        if (option == null) {
            JsfUtil.addErrorMessage("Nothing to save");
            return;
        }
        if (isInwardChargeTypeLabelKey(option.getOptionKey())) {
            JsfUtil.addErrorMessage("Inward Charge Type Labels, Orders, and Groups can only be changed from the Inward Charge Type Labels page.");
            return;
        }
        Map<String, Object> before = null;
        boolean creating = option.getId() == null;
        if (!creating) {
            ConfigOption existing = optionFacade.find(option.getId());
            if (existing != null) {
                before = new HashMap<>();
                before.put("optionKey", existing.getOptionKey());
                before.put("optionValue", auditValue(existing));
                before.put("valueType", existing.getValueType() == null ? null : existing.getValueType().name());
            }
        }

        if (creating) {
            option.setCreatedAt(new Date());
            option.setCreater(sessionController.getLoggedUser());
            optionFacade.create(option);
        } else {
            optionFacade.edit(option);
        }
        configOptionApplicationController.loadApplicationOptions();
        if (before != null) {
            configOptionApplicationController.recordTwoFactorSwitchChange(option.getOptionKey(),
                    "true".equalsIgnoreCase(String.valueOf(before.get("optionValue"))),
                    "true".equalsIgnoreCase(option.getOptionValue()));
            if (ConfigOptionApplicationController.TWO_FACTOR_ALL_USERS_KEY.equals(option.getOptionKey())
                    && "true".equalsIgnoreCase(option.getOptionValue())) {
                twoFactorAuthController.warnUsersWithoutStaffMobile();
            }
        }

        Map<String, Object> after = new HashMap<>();
        after.put("optionKey", option.getOptionKey());
        after.put("optionValue", auditValue(option));
        after.put("valueType", option.getValueType() == null ? null : option.getValueType().name());

        String trigger = creating ? "Create Config Option" : "Update Config Option";
        auditService.logAudit(before, after, sessionController.getLoggedUser(), ConfigOption.class.getSimpleName(), trigger);
    }

    /**
     * Resets the "Add New Option" dialog to a blank state. Call before
     * showing the dialog (issue #23678) — mirrors
     * {@link #prepareOptionForApplicationEdit(String)}/
     * {@link #prepareOptionForDepartmentEdit(String, Department)}, but for a
     * brand-new key instead of an existing row.
     */
    public void prepareNewOption() {
        newOptionKeySuffix = null;
        value = null;
        optionValueType = null;
    }

    /**
     * Creates a brand-new ConfigOption from the "Add New Option" dialog
     * (issue #23678). Builds the full key from {@link #newOptionKeySuffix}
     * plus whichever scope prefix applies to the page this was called from
     * ({@link #department}, {@link #institution}, or neither for Application
     * Options), then delegates to the existing {@link #saveOption(ConfigOption)}
     * — the same create path every lazily-seeded key already goes through
     * ({@code scope=APPLICATION}, {@code department}/{@code institution}/
     * {@code webUser} all null; see {@code ConfigOptionFacade.createOptionIfNotExists}
     * and {@code ConfigOptionApplicationController.createApplicationOptionIfAbsent}
     * for the equivalent lazy-create shape this matches).
     *
     * @param scopePrefixSource the {@link Department} or {@link Institution}
     * the calling page is scoped to, or {@code null} for Application
     * Options. Passed explicitly (rather than read from {@link #department}/
     * {@link #institution}) so the same method serves all three pages
     * without guessing which field the caller meant.
     */
    public void saveNewOption(Object scopePrefixSource) {
        if (!requireAdmin()) {
            return;
        }
        if (newOptionKeySuffix == null || newOptionKeySuffix.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Option Key is required");
            rejectNewOption();
            return;
        }
        if (optionValueType == null) {
            JsfUtil.addErrorMessage("Value Type is required");
            rejectNewOption();
            return;
        }
        String fullKey;
        if (scopePrefixSource instanceof Department) {
            fullKey = ((Department) scopePrefixSource).getName() + " - " + newOptionKeySuffix.trim();
        } else if (scopePrefixSource instanceof Institution) {
            fullKey = ((Institution) scopePrefixSource).getName() + " - " + newOptionKeySuffix.trim();
        } else if (scopePrefixSource == null) {
            fullKey = newOptionKeySuffix.trim();
        } else {
            throw new IllegalArgumentException("Unsupported scope prefix source: " + scopePrefixSource.getClass());
        }

        // Same guard saveOption() applies silently (it just returns without
        // saving) - checked here too so this method can tell the caller the
        // create was rejected, instead of reporting success for a row that
        // was never actually persisted.
        if (isInwardChargeTypeLabelKey(fullKey)) {
            JsfUtil.addErrorMessage("Inward Charge Type Labels, Orders, and Groups can only be changed from the Inward Charge Type Labels page.");
            rejectNewOption();
            return;
        }

        ConfigOption existing = configOptionApplicationController.getApplicationOption(fullKey);
        if (existing != null) {
            JsfUtil.addErrorMessage("An option with key \"" + fullKey + "\" already exists. Edit it instead of creating a duplicate.");
            rejectNewOption();
            return;
        }

        String initialValue = value;
        if (optionValueType == OptionValueType.BOOLEAN && (initialValue == null || initialValue.trim().isEmpty())) {
            initialValue = "false";
        }
        if (initialValue == null) {
            initialValue = "";
        }

        ConfigOption newOption = new ConfigOption();
        newOption.setOptionKey(fullKey);
        newOption.setValueType(optionValueType);
        newOption.setOptionValue(initialValue);
        newOption.setScope(OptionScope.APPLICATION);
        // department/institution/webUser intentionally left null — the scope
        // lives entirely in the key text, matching every existing
        // "<Department name> - <key>" / "<Institution name> - <key>" row.

        saveOption(newOption);
        JsfUtil.addSuccessMessage("Created \"" + fullKey + "\"");
        PrimeFaces.current().ajax().addCallbackParam("newOptionSaved", true);
        prepareNewOption();
    }

    /**
     * Tells the "Add New Option" dialog's {@code oncomplete} that the create
     * was rejected, via the same PrimeFaces ajax callback-param channel the
     * success path uses ({@code newOptionSaved}) — so the dialog stays open
     * (with the error growl visible) instead of hiding as if the row had
     * been persisted. Missing/omitting the callback param defaults to
     * "falsy" client-side, but set it explicitly here for clarity at each
     * rejection call site in {@link #saveNewOption(Object)}.
     */
    private void rejectNewOption() {
        PrimeFaces.current().ajax().addCallbackParam("newOptionSaved", false);
    }

    public ConfigOption getOptionValueByKey(String key, OptionScope scope, Institution institution, Department department, WebUser webUser) {
        StringBuilder jpql = new StringBuilder("SELECT o FROM ConfigOption o WHERE o.optionKey = :key AND o.scope = :scope AND COALESCE(o.retired, false) = false");
        Map<String, Object> params = new HashMap<>();
        params.put("key", key);
        params.put("scope", scope);
        switch (scope) {
            case DEPARTMENT:
                if (department != null) {
                    jpql.append(" AND o.department = :department");
                    params.put("department", department);
                } else {
                    // Optionally handle the null department case if needed
                }
                break;
            case INSTITUTION:
                if (institution != null) {
                    jpql.append(" AND o.institution = :institution");
                    params.put("institution", institution);
                } else {
                    // Optionally handle the null institution case if needed
                }
                break;
            case USER:
                if (webUser != null) {
                    jpql.append(" AND o.webUser = :webUser");
                    params.put("webUser", webUser);
                } else {
                    // Optionally handle the null webUser case if needed
                }
                break;
            case APPLICATION:
                // For APPLICATION scope, ensure that department, institution, and webUser are all null
                jpql.append(" AND o.department IS NULL AND o.institution IS NULL AND o.webUser IS NULL");
                break;
            default:
                throw new AssertionError("Unhandled scope: " + scope);
        }
        return optionFacade.findFirstByJpql(jpql.toString(), params);
    }

    public <E extends Enum<E>> E getEnumValue(ConfigOption option, Class<E> enumClass) {
        if (option.getEnumType() == null || option.getEnumValue() == null) {
            return null; // Or throw an exception if appropriate
        }
        if (!option.getEnumType().equals(enumClass.getName())) {
            throw new IllegalArgumentException("The option does not match the expected enum type.");
        }
        return E.valueOf(enumClass, option.getEnumValue());
    }

    public <E extends Enum<E>> E getEnumValueByKey(String key, Class<E> enumClass, OptionScope scope, Institution institution, Department department, WebUser webUser) {
        ConfigOption option = getOptionValueByKey(key, scope, institution, department, webUser);

        if (option == null || option.getValueType() != OptionValueType.ENUM || !option.getEnumType().equals(enumClass.getName())) {
            option = optionFacade.createOptionIfNotExists(key, scope, institution, department, webUser, OptionValueType.ENUM, "");
            option.setEnumType(enumClass.getName());
            option.setCreater(sessionController.getLoggedUser());
            optionFacade.edit(option);
        }

        return getEnumValue(option, enumClass);
    }

    public Double getDoubleValueByKey(String key, OptionScope scope, Institution institution, Department department, WebUser webUser) {
        ConfigOption option = getOptionValueByKey(key, scope, institution, department, webUser);
        if (option == null || option.getValueType() != OptionValueType.DOUBLE) {
            option = optionFacade.createOptionIfNotExists(key, scope, institution, department, webUser, OptionValueType.DOUBLE, "0.0");
            option.setCreater(sessionController.getLoggedUser());
            optionFacade.edit(option);
        }
        try {
            return Double.parseDouble(option.getOptionValue());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public String getLongTextValueByKey(String key, OptionScope scope, Institution institution, Department department, WebUser webUser) {
        ConfigOption option = getOptionValueByKey(key, scope, institution, department, webUser);
        if (option == null || option.getValueType() != OptionValueType.LONG_TEXT) {
            option = optionFacade.createOptionIfNotExists(key, scope, institution, department, webUser, OptionValueType.LONG_TEXT, "");
            option.setCreater(sessionController.getLoggedUser());
            optionFacade.edit(option);
        }
        return option.getOptionValue();
    }

    public String getShortTextValueByKey(String key, OptionScope scope, Institution institution, Department department, WebUser webUser) {
        ConfigOption option = getOptionValueByKey(key, scope, institution, department, webUser);
        if (option == null || option.getValueType() != OptionValueType.SHORT_TEXT) {
            option = optionFacade.createOptionIfNotExists(key, scope, institution, department, webUser, OptionValueType.SHORT_TEXT, "");
            option.setCreater(sessionController.getLoggedUser());
            optionFacade.edit(option);
        }
        return option.getOptionValue();
    }

    public Long getLongValueByKey(String key, OptionScope scope, Institution institution, Department department, WebUser webUser) {
        ConfigOption option = getOptionValueByKey(key, scope, institution, department, webUser);
        if (option == null || option.getValueType() != OptionValueType.LONG) {
            option = optionFacade.createOptionIfNotExists(key, scope, institution, department, webUser, OptionValueType.LONG, "0");
            option.setCreater(sessionController.getLoggedUser());
            optionFacade.edit(option);
        }

        try {
            // Attempt to convert the option's value to a Long
            return Long.parseLong(option.getOptionValue());
        } catch (NumberFormatException e) {
// Log or handle the case where the value cannot be parsed into a Long
            return null;
        }
    }

    public Boolean getBooleanValueByKey(String key, OptionScope scope, Institution institution, Department department, WebUser webUser) {
        ConfigOption option = getOptionValueByKey(key, scope, institution, department, webUser);
        if (option == null || option.getValueType() != OptionValueType.BOOLEAN) {
            option = optionFacade.createOptionIfNotExists(key, scope, institution, department, webUser, OptionValueType.BOOLEAN, "false");
            option.setCreater(sessionController.getLoggedUser());
            optionFacade.edit(option);
        }
        return Boolean.parseBoolean(option.getOptionValue());
    }

    public ConfigOption getOptionValueByKeyForInstitution(String key, Institution institution) {
        return getOptionValueByKey(key, OptionScope.INSTITUTION, institution, null, null);
    }

    public ConfigOption getOptionValueByKeyForDepartment(String key, Department department) {
        return getOptionValueByKey(key, OptionScope.DEPARTMENT, null, department, null);
    }

    public ConfigOption getOptionValueByKeyForWebUser(String key, WebUser webUser) {
        return getOptionValueByKey(key, OptionScope.USER, null, null, webUser);
    }

    /**
     * Prepare an option for department editing, creating it if it doesn't exist
     * @param key The option key
     * @param department The department
     */
    public void prepareOptionForDepartmentEdit(String key, Department department) {
        if (key == null || department == null) {
            option = null;
            return;
        }

        option = getOptionValueByKey(key, OptionScope.DEPARTMENT, null, department, null);
        if (option == null) {
            // Create a new department option if it doesn't exist
            option = new ConfigOption();
            option.setOptionKey(key);
            option.setScope(OptionScope.DEPARTMENT);
            option.setDepartment(department);
            option.setValueType(OptionValueType.BOOLEAN); // Default type
            option.setOptionValue("false"); // Default value
            option.setCreatedAt(new Date());
            option.setCreater(sessionController.getLoggedUser());
        }
    }

    /**
     * Prepare an APPLICATION-scoped option for editing, creating it if it doesn't exist.
     * This is used for department-specific configs that are APPLICATION-scoped with department names in keys.
     * @param key The option key (with actual department name, not placeholder)
     */
    public void prepareOptionForApplicationEdit(String key) {
        if (key == null) {
            option = null;
            return;
        }

        option = configOptionApplicationController.getApplicationOption(key);
        if (option == null) {
            // Create a new APPLICATION option if it doesn't exist
            option = new ConfigOption();
            option.setOptionKey(key);
            option.setScope(OptionScope.APPLICATION);
            option.setValueType(OptionValueType.BOOLEAN); // Default type
            option.setOptionValue("false"); // Default value
            option.setCreatedAt(new Date());
            option.setCreater(sessionController.getLoggedUser());
        }
    }

    public List<ConfigOption> searchOptions(String searchText) {
        if (searchText == null || searchText.trim().isEmpty()) {
            return new ArrayList<>();
        }

        // Splitting the searchText into keywords
        String[] keywords = searchText.split("\\s+");

        // Starting the JPQL query construction
        StringBuilder jpql = new StringBuilder("SELECT o FROM ConfigOption o WHERE o.retired = false"); // Assuming there's a 'retired' field.

        // Parameters map for dynamic values
        Map<String, Object> params = new HashMap<>();

        // Constructing the dynamic part of the JPQL based on keywords
        for (int i = 0; i < keywords.length; i++) {
            String param = "keyword" + i;
            jpql.append(i == 0 ? " AND (" : " OR ");
            jpql.append("LOWER(o.optionKey) LIKE LOWER(:").append(param).append(")");
            params.put(param, "%" + keywords[i] + "%");
        }
        jpql.append(") ORDER BY o.optionKey"); // Closing the OR conditions and adding an ORDER BY clause

        // Utilizing the existing findByJpql method from AbstractFacade
        return getFacade().findByJpql(jpql.toString(), params);
    }

    public List<ConfigOption> getAllOptions(Object entity) {
        String jpql = "SELECT o FROM ConfigOption o WHERE COALESCE(o.retired, false) = false";
        Map<String, Object> params = new HashMap<>();

        if (entity == null) {
            jpql += " AND o.department IS NULL AND o.institution IS NULL AND o.webUser IS NULL";
        } else if (entity instanceof Department) {
            // Department-scoped options are never actually stored with the
            // `department` FK set (see ConfigOptionController.saveNewOption()
            // and every existing getXxxValueByKey department-scoped-key-first
            // lookup) - the scope lives entirely in a
            // "<Department name> - <key>" key prefix, with department left
            // NULL. Filtering on the FK here always returned an empty list
            // for the rows this page actually needs to manage (issue #23678).
            jpql += " AND o.department IS NULL AND o.institution IS NULL AND o.webUser IS NULL"
                    + " AND o.optionKey LIKE :keyPrefix";
            params.put("keyPrefix", ((Department) entity).getName() + " - %");
        } else if (entity instanceof Institution) {
            // Same key-prefix convention as the Department branch above -
            // see that comment.
            jpql += " AND o.department IS NULL AND o.institution IS NULL AND o.webUser IS NULL"
                    + " AND o.optionKey LIKE :keyPrefix";
            params.put("keyPrefix", ((Institution) entity).getName() + " - %");
        } else if (entity instanceof WebUser) {
            jpql += " AND o.webUser = :usr AND o.department IS NULL AND o.institution IS NULL";
            params.put("usr", (WebUser) entity);
        } else {
            throw new IllegalArgumentException("Unsupported entity type provided.");
        }

        jpql += " ORDER BY o.optionKey";

        List<ConfigOption> results = getFacade().findByJpql(jpql, params);

        // A plain "LIKE '<name> - %'" prefix match is ambiguous when one
        // department/institution's name is itself a prefix of another's
        // (e.g. "OPD" vs "OPD - Diagnostic Centre") - a key belonging to the
        // longer, more specific one (e.g. "OPD - Diagnostic Centre - Enable
        // token system...") also matches the shorter name's "LIKE" filter,
        // since the LOCATE-first-dash trick can't tell which department's
        // name the match is really rooted at. Resolve it by checking, for
        // every real department/institution name, whether it is a *longer*
        // match for this key than the one we searched for - if so, the key
        // actually belongs to that longer name and is excluded here
        // (issue #23678). Deliberately checked against *every* active
        // department/institution name (not just the current user's
        // sessionController.getLoggableDepartments()/getLoggableInstitutions()
        // — those are scoped to what this user can log into, and a
        // department/institution this user has no access to could still
        // exist with a name that collides, which the loggable-only lists
        // would silently miss, leaking that other entity's rows into this
        // one's list).
        if (entity instanceof Department) {
            results = filterOutLongerNameCollisions(results, ((Department) entity).getName(), getAllDepartmentNames());
            // Newer department-scoped options (getXxxValueByKeyForDepartment,
            // e.g. "Inward Raw Text Receipt Line Width") are stored with the
            // `department` FK set and no key prefix - list them too, or they
            // can never be edited from the UI (issue #24454).
            results = new ArrayList<>(results);
            results.addAll(getDepartmentLinkedOptions((Department) entity));
            results.sort(Comparator.comparing(ConfigOption::getOptionKey,
                    Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        } else if (entity instanceof Institution) {
            results = filterOutLongerNameCollisions(results, ((Institution) entity).getName(), getAllInstitutionNames());
        }

        return results;
    }

    /**
     * Options stored against {@code department} via the {@code department}
     * FK (no key prefix), as created by
     * {@code ConfigOptionApplicationController.getXxxValueByKeyForDepartment}.
     */
    private List<ConfigOption> getDepartmentLinkedOptions(Department department) {
        String jpql = "SELECT o FROM ConfigOption o WHERE COALESCE(o.retired, false) = false"
                + " AND o.department = :dept AND o.institution IS NULL AND o.webUser IS NULL";
        Map<String, Object> params = new HashMap<>();
        params.put("dept", department);
        return getFacade().findByJpql(jpql, params);
    }

    /**
     * All non-retired department names, for the key-prefix collision guard
     * in {@link #getAllOptions(Object)} — deliberately not
     * {@code sessionController.getLoggableDepartments()}, which is scoped to
     * the current user and would miss a colliding name outside that scope.
     */
    private List<String> getAllDepartmentNames() {
        List<Department> departments = departmentFacade.findByJpql("SELECT d FROM Department d WHERE COALESCE(d.retired, false) = false");
        List<String> names = new ArrayList<>();
        for (Department d : departments) {
            names.add(d.getName());
        }
        return names;
    }

    /**
     * Institution counterpart of {@link #getAllDepartmentNames()}.
     */
    private List<String> getAllInstitutionNames() {
        List<Institution> institutions = institutionFacade.findByJpql("SELECT i FROM Institution i WHERE COALESCE(i.retired, false) = false");
        List<String> names = new ArrayList<>();
        for (Institution i : institutions) {
            names.add(i.getName());
        }
        return names;
    }

    /**
     * Removes rows from {@code candidates} whose key is actually rooted at a
     * longer {@code allNames} entry than {@code targetName} (see the
     * "LIKE '<name> - %'" ambiguity note in {@link #getAllOptions(Object)}).
     * A row is kept only when no other name in {@code allNames} that is
     * longer than {@code targetName} is itself a prefix-match root for that
     * row's key.
     */
    private List<ConfigOption> filterOutLongerNameCollisions(List<ConfigOption> candidates, String targetName, List<String> allNames) {
        if (candidates.isEmpty() || allNames == null) {
            return candidates;
        }
        List<String> longerNames = new ArrayList<>();
        for (String name : allNames) {
            if (name != null && name.length() > targetName.length() && name.startsWith(targetName)) {
                longerNames.add(name);
            }
        }
        if (longerNames.isEmpty()) {
            return candidates;
        }
        List<ConfigOption> filtered = new ArrayList<>();
        for (ConfigOption option : candidates) {
            String key = option.getOptionKey();
            boolean belongsToLongerName = false;
            for (String longerName : longerNames) {
                if (key != null && key.startsWith(longerName + " - ")) {
                    belongsToLongerName = true;
                    break;
                }
            }
            if (!belongsToLongerName) {
                filtered.add(option);
            }
        }
        return filtered;
    }

    public List<ConfigOption> getDepartmentOptions(Department department) {
        return getAllOptions(department);
    }

    public List<ConfigOption> getInstitutionOptions(Institution institution) {
        return getAllOptions(institution);
    }

    public List<ConfigOption> getApplicationOptions() {
        return getAllOptions(null);
    }

    public List<ConfigOption> getWebUserOptions(WebUser webUser) {
        return getAllOptions(webUser);
    }

    public boolean filterByCustom(Object value, Object filter, Locale locale) {
        if (filter == null || filter.toString().isEmpty()) {
            return true;
        }
        String[] keywords = filter.toString().toLowerCase().split(" ");
        String optionKey = value.toString().toLowerCase();

        for (String keyword : keywords) {
            if (!optionKey.contains(keyword)) {
                return false;
            }
        }
        return true;
    }

    private <T> T convertOptionValue(ConfigOption option, Class<T> type) {
        String value = option.getOptionValue();
        OptionValueType valueType = option.getValueType();

        try {
            switch (valueType) {
                case LONG_TEXT:
                case SHORT_TEXT:
                    if (String.class.equals(type)) {
                        return type.cast(value);
                    }
                    break; // Could add more specific handling for text types if needed
                case BOOLEAN:
                    if (Boolean.class.equals(type) || boolean.class.equals(type)) {
                        return type.cast(Boolean.valueOf(value));
                    }
                    break;
                case LONG:
                    if (Long.class.equals(type) || long.class.equals(type)) {
                        return type.cast(Long.valueOf(value));
                    }
                    break;
                case DOUBLE:
                    if (Double.class.equals(type) || double.class.equals(type)) {
                        return type.cast(Double.valueOf(value));
                    }
                    break;
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Failed to convert value to the requested type.", e);
        }

        throw new IllegalArgumentException("Unsupported type conversion requested: " + type.getSimpleName() + " for value type " + valueType);
    }

    public ConfigOptionFacade getOptionFacade() {
        return optionFacade;
    }

    public void setOptionFacade(ConfigOptionFacade optionFacade) {
        this.optionFacade = optionFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public ConfigOption getOption() {
        return option;
    }

    public void setOption(ConfigOption option) {
        this.option = option;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public WebUser getWebUser() {
        return webUser;
    }

    public void setWebUser(WebUser webUser) {
        this.webUser = webUser;
    }

    public List<ConfigOption> getOptions() {
        return options;
    }

    public void setOptions(List<ConfigOption> options) {
        this.options = options;
    }

    public void listDepartmentOptions() {
        options = getDepartmentOptions(department);
    }

    public void listInstitutionOptions() {
        options = getInstitutionOptions(institution);
    }

    public void listApplicationOptions() {
        options = getApplicationOptions();
    }

    public void listWebUserOptions() {
        options = getWebUserOptions(webUser);
    }
    
    public String getGlobalFilter() {
        return globalFilter;
    }

    public void setGlobalFilter(String globalFilter) {
        this.globalFilter = globalFilter;
    }
    
    public boolean isPreventPasswordReuse() {
        return configOptionApplicationController.isPreventPasswordReuse();
    }

    public void setPreventPasswordReuse(boolean value) {
        if (!requireAdmin()) {
            return;
        }
        configOptionApplicationController.setPreventPasswordReuse(value);
    }

    private ConfigOptionFacade getFacade() {
        return optionFacade;
    }

    /**
     * Value types offered by the "Add New Option" dialog (issue #23678) —
     * the subset the issue asked for by name (BOOLEAN / SHORT_TEXT /
     * LONG_TEXT / LONG / DOUBLE). INTEGER/ENUM/COLOR are intentionally left
     * out here: ENUM needs an {@code enumType} the dialog has no way to
     * collect, and INTEGER/COLOR aren't part of what this issue asked for.
     */
    public List<OptionValueType> getNewOptionValueTypes() {
        return java.util.Arrays.asList(
                OptionValueType.BOOLEAN,
                OptionValueType.SHORT_TEXT,
                OptionValueType.LONG_TEXT,
                OptionValueType.LONG,
                OptionValueType.DOUBLE);
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getNewOptionKeySuffix() {
        return newOptionKeySuffix;
    }

    public void setNewOptionKeySuffix(String newOptionKeySuffix) {
        this.newOptionKeySuffix = newOptionKeySuffix;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }

    public String getEnumType() {
        return enumType;
    }

    public void setEnumType(String enumType) {
        this.enumType = enumType;
    }

    public String getEnumValue() {
        return enumValue;
    }

    public void setEnumValue(String enumValue) {
        this.enumValue = enumValue;
    }

    public OptionValueType getOptionValueType() {
        return optionValueType;
    }

    public void setOptionValueType(OptionValueType optionValueType) {
        this.optionValueType = optionValueType;
    }

    public List<ConfigOption> getFilteredOptions() {
        return filteredOptions;
    }

    public void setFilteredOptions(List<ConfigOption> filteredOptions) {
        this.filteredOptions = filteredOptions;
    }

    public List<ConfigOption> getSelectedOptions() {
        return selectedOptions;
    }

    public void setSelectedOptions(List<ConfigOption> selectedOptions) {
        this.selectedOptions = selectedOptions;
    }

    public UploadedFile getUploadedFile() {
        return uploadedFile;
    }

    public void setUploadedFile(UploadedFile uploadedFile) {
        this.uploadedFile = uploadedFile;
    }

    public List<ConfigOptionDuplicateGroup> getDuplicateGroups() {
        return duplicateGroups;
    }

    public String navigateToDuplicateOptions() {
        detectDuplicateOptions();
        return "/admin/institutions/config_option_duplicates?faces-redirect=true";
    }

    public void detectDuplicateOptions() {
        String jpql = "SELECT o FROM ConfigOption o WHERE o.retired=false ORDER BY o.optionKey, o.scope, o.id";
        List<ConfigOption> all = optionFacade.findByJpql(jpql);
        Map<String, List<ConfigOption>> grouped = all.stream().collect(Collectors.groupingBy(o -> o.getOptionKey() + "|" + o.getScope() + "|"
                + (o.getInstitution() == null ? "null" : o.getInstitution().getId()) + "|"
                + (o.getDepartment() == null ? "null" : o.getDepartment().getId()) + "|"
                + (o.getWebUser() == null ? "null" : o.getWebUser().getId())));
        duplicateGroups = grouped.values().stream()
                .filter(l -> l.size() > 1)
                .map(l -> new ConfigOptionDuplicateGroup(l))
                .collect(Collectors.toList());
    }

    public void retireDuplicateGroup(ConfigOptionDuplicateGroup g) {
        if (!requireAdmin()) {
            return;
        }
        if (g == null || g.getOptions() == null || g.getOptions().size() < 2) {
            return;
        }
        if (isInwardChargeTypeLabelKey(g.getOptions().get(0).getOptionKey())) {
            JsfUtil.addErrorMessage("Inward Charge Type Labels, Orders, and Groups can only be changed from the Inward Charge Type Labels page.");
            return;
        }
        g.getOptions().sort((a, b) -> a.getId().compareTo(b.getId()));
        ConfigOption keep = g.getOptions().get(0);
        for (int i = 1; i < g.getOptions().size(); i++) {
            ConfigOption o = g.getOptions().get(i);
            o.setRetired(true);
            o.setRetiredAt(new Date());
            o.setRetirer(sessionController.getLoggedUser());
            saveOption(o);
        }
        detectDuplicateOptions();
        configOptionApplicationController.loadApplicationOptions();
        JsfUtil.addSuccessMessage("Duplicates retired for " + keep.getOptionKey());
    }

    public boolean isImportReplaceMode() {
        return importReplaceMode;
    }

    public void setImportReplaceMode(boolean importReplaceMode) {
        this.importReplaceMode = importReplaceMode;
    }

    public static class ConfigOptionDuplicateGroup {

        private List<ConfigOption> options;

        public ConfigOptionDuplicateGroup(List<ConfigOption> options) {
            this.options = options;
        }

        public List<ConfigOption> getOptions() {
            return options;
        }

        public String getOptionKey() {
            return options.get(0).getOptionKey();
        }

        public OptionScope getScope() {
            return options.get(0).getScope();
        }
    }

    @FacesConverter(forClass = ConfigOption.class)
    public static class OptionConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.isEmpty()) {
                return null;
            }
            ConfigOptionController controller = (ConfigOptionController) facesContext.getApplication().getELResolver().
                    getValue(facesContext.getELContext(), null, "optionController");
            return controller.getFacade().find(getKey(value));
        }

        java.lang.Long getKey(String value) {
            java.lang.Long key;
            key = Long.valueOf(value);
            return key;
        }

        String getStringKey(java.lang.Long value) {
            return String.valueOf(value);
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof ConfigOption) {
                ConfigOption o = (ConfigOption) object;
                return getStringKey(o.getId());
            } else {
                throw new IllegalArgumentException("object " + object + " is of type "
                        + object.getClass().getName() + "; expected type: " + ConfigOption.class.getName());
            }
        }
    }

}
