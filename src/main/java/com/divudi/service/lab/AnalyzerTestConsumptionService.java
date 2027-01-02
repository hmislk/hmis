package com.divudi.service.lab;

import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.ItemType;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.AnalyzerTestConsumption;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.facade.AnalyzerTestConsumptionFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.MachineFacade;
import com.divudi.service.AuditService;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.persistence.TemporalType;

/**
 * Lists, saves and retires the reagent rules of an analyzer. Each change goes to
 * the general audit trail. {@link ReagentUsageService} uses the rules.
 */
@Stateless
public class AnalyzerTestConsumptionService {

    static final String AUDIT_ENTITY_TYPE = "AnalyzerTestConsumption";
    static final String TRIGGER_CREATE = "Analyzer Reagent Rule Create";
    static final String TRIGGER_UPDATE = "Analyzer Reagent Rule Update";
    static final String TRIGGER_RETIRE = "Analyzer Reagent Rule Retire";

    static final String EACH_RUN = "Each run";

    private static final int MAX_TEXT_LENGTH = 255;
    private static final int MAX_DECIMALS = 4;
    private static final int MAX_CODE_ROWS = 200;
    private static final int MAX_CODES = 20;

    @EJB
    AnalyzerTestConsumptionFacade ruleFacade;
    @EJB
    MachineFacade machineFacade;
    @EJB
    ItemFacade itemFacade;
    @EJB
    AuditService auditService;

    /**
     * The active rules of one analyzer, with the rules for each run first and
     * then by test code.
     */
    public List<AnalyzerTestConsumption> findActiveRules(Long machineId) {
        if (machineId == null) {
            return new ArrayList<>();
        }
        String jpql = "select r from AnalyzerTestConsumption r "
                + " where r.retired = :ret "
                + " and r.machine.id = :mid "
                + " order by r.testCode, r.id";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("mid", machineId);
        // This overload throws on a query failure, so a duplicate check never passes on a failed read.
        return ruleFacade.findByJpql(jpql, params, new HashMap<String, TemporalType>());
    }

    /**
     * Saves a new rule. The given object is not changed.
     *
     * @throws AnalyzerTestConsumptionException if a value is missing, or an active
     * rule has the same analyzer, test code, reagent and usage type
     */
    public AnalyzerTestConsumption add(AnalyzerTestConsumption values, WebUser user) {
        validate(values);
        requireUser(user);
        AnalyzerTestConsumption rule = new AnalyzerTestConsumption();
        rule.setMachine(lockAnalyzer(values.getMachine()));
        refuseDuplicate(rule, values);
        copyValues(values, rule);
        rule.setCreater(user);
        rule.setCreatedAt(new Date());
        // Flush, so the audit row has the ID of the new rule.
        ruleFacade.createAndFlush(rule);
        auditService.logAudit(null, snapshot(rule), user, AUDIT_ENTITY_TYPE, TRIGGER_CREATE, rule.getId());
        return rule;
    }

    /**
     * Changes the test code, reagent, usage type, quantity and unit of a saved
     * rule. The analyzer of a rule does not change. The given objects are not
     * changed.
     *
     * @param loaded the rule as it was when the user opened it
     * @param values the rule as the user changed it
     * @throws AnalyzerTestConsumptionException as in add, or if the rule was
     * retired or changed after the user opened it
     */
    public AnalyzerTestConsumption update(AnalyzerTestConsumption loaded, AnalyzerTestConsumption values, WebUser user) {
        validate(values);
        requireUser(user);
        lockAnalyzer(loaded.getMachine());
        AnalyzerTestConsumption rule = findActiveWithLock(loaded.getId());
        if (!sameValues(rule, loaded)) {
            throw new AnalyzerTestConsumptionException(
                    "Another user changed this rule after you opened it. Close this window and open the rule again.");
        }
        refuseDuplicate(rule, values);
        Map<String, Object> before = snapshot(rule);
        copyValues(values, rule);
        Map<String, Object> after = snapshot(rule);
        if (!before.equals(after)) {
            ruleFacade.edit(rule);
            auditService.logAudit(before, after, user, AUDIT_ENTITY_TYPE, TRIGGER_UPDATE, rule.getId());
        }
        return rule;
    }

    /**
     * Locks the analyzer row before any other read: a second save for the same
     * analyzer waits until this one commits, so two users cannot both pass the
     * duplicate check.
     */
    private Machine lockAnalyzer(Machine analyzer) {
        Machine machine = machineFacade.findWithLock(analyzer.getId());
        if (machine == null || machine.isRetired()) {
            throw new AnalyzerTestConsumptionException("This analyzer is not available");
        }
        return machine;
    }

    private void refuseDuplicate(AnalyzerTestConsumption rule, AnalyzerTestConsumption values) {
        for (AnalyzerTestConsumption r : findActiveRules(rule.getMachine().getId())) {
            if (!Objects.equals(r.getId(), rule.getId())
                    && r.getUsageType() == values.getUsageType()
                    && values.getReagent().equals(r.getReagent())
                    && sameTestCode(r.getTestCode(), values.getTestCode())) {
                String testCode = normalizeTestCode(values.getTestCode());
                throw new AnalyzerTestConsumptionException("This analyzer already has a rule for "
                        + (testCode == null ? "each run" : "test code " + testCode)
                        + " with the same reagent and usage type. Edit that rule.");
            }
        }
    }

    /**
     * A copy of a rule for an edit form, so the rule stays as it was loaded.
     */
    public static AnalyzerTestConsumption copyForEdit(AnalyzerTestConsumption rule) {
        AnalyzerTestConsumption copy = new AnalyzerTestConsumption();
        copy.setId(rule.getId());
        copy.setMachine(rule.getMachine());
        copyValues(rule, copy);
        copy.setCreater(rule.getCreater());
        copy.setCreatedAt(rule.getCreatedAt());
        return copy;
    }

    private static void copyValues(AnalyzerTestConsumption from, AnalyzerTestConsumption to) {
        to.setTestCode(normalizeTestCode(from.getTestCode()));
        to.setReagent(from.getReagent());
        to.setUsageType(from.getUsageType());
        to.setQuantity(from.getQuantity());
        to.setUnit(from.getUnit());
    }

    private static boolean sameValues(AnalyzerTestConsumption a, AnalyzerTestConsumption b) {
        return Objects.equals(normalizeTestCode(a.getTestCode()), normalizeTestCode(b.getTestCode()))
                && Objects.equals(a.getReagent(), b.getReagent())
                && a.getUsageType() == b.getUsageType()
                && Objects.equals(a.getQuantity(), b.getQuantity())
                && Objects.equals(a.getUnit(), b.getUnit());
    }

    /**
     * @throws AnalyzerTestConsumptionException if the rule is not found or was
     * retired before
     */
    public void retire(Long ruleId, WebUser user) {
        requireUser(user);
        AnalyzerTestConsumption rule = findActiveWithLock(ruleId);
        Map<String, Object> before = snapshot(rule);
        rule.setRetired(true);
        rule.setRetirer(user);
        rule.setRetiredAt(new Date());
        ruleFacade.edit(rule);
        auditService.logAudit(before, snapshot(rule), user, AUDIT_ENTITY_TYPE, TRIGGER_RETIRE, rule.getId());
    }

    /**
     * The test codes that the analyzer can send, with the source of each code. A
     * received result is matched by the result code of the report item first, and
     * by the Analyzer Test code when the report item has no result code. So the
     * result codes come first.
     *
     * @return test code to its source, for example "Result code: Glucose"
     */
    public Map<String, String> findTestCodes(Long machineId, String query) {
        String text = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (machineId == null || !isLatin1(text)) {
            return new LinkedHashMap<>();
        }
        Map<String, Object> params = new HashMap<>();
        params.put("mid", machineId);
        params.put("ret", false);
        params.put("q", "%" + text + "%");
        params.put("types", Arrays.asList(InvestigationItemType.Value, InvestigationItemType.ReportImage));
        List<?> resultCodes = itemFacade.findLightsByJpqlStrict("select distinct ii.resultCode, ii.name "
                + " from InvestigationItem ii join ii.test t left join t.machine tm left join ii.machine m "
                + " where ii.retired = :ret "
                + " and ii.ixItemType in :types "
                + " and (tm.id = :mid or m.id = :mid) "
                + " and ii.resultCode is not null "
                + " and (lower(ii.resultCode) like :q or lower(ii.name) like :q) "
                + " order by ii.resultCode, ii.name", params, TemporalType.TIMESTAMP, MAX_CODE_ROWS);
        params.remove("types");
        params.put("type", ItemType.AnalyzerTest);
        List<?> analyzerTests = itemFacade.findLightsByJpqlStrict("select distinct i.code, i.name "
                + " from Item i "
                + " where i.retired = :ret "
                + " and i.itemType = :type "
                + " and i.machine.id = :mid "
                + " and i.code is not null "
                + " and (lower(i.code) like :q or lower(i.name) like :q) "
                + " order by i.code, i.name", params, TemporalType.TIMESTAMP, MAX_CODE_ROWS);
        return describeTestCodes(resultCodes, analyzerTests);
    }

    /**
     * The item tables are latin1 in some databases (windows-1252 in Java). MySQL
     * refuses to compare such a column with a letter that latin1 does not have.
     * Lower case is necessary: the upper case of the micro sign is not in latin1.
     */
    private static boolean isLatin1(String text) {
        return Charset.forName("windows-1252").newEncoder().canEncode(text);
    }

    /**
     * One entry for each code, without upper and lower case. A code that is a
     * result code and an Analyzer Test code shows both sources.
     */
    static Map<String, String> describeTestCodes(List<?> resultCodes, List<?> analyzerTests) {
        Map<String, String> spelling = new LinkedHashMap<>();
        Map<String, String> sources = new HashMap<>();
        addSources(resultCodes, "Result code", spelling, sources);
        addSources(analyzerTests, "Analyzer Test", spelling, sources);
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : spelling.entrySet()) {
            if (out.size() == MAX_CODES) {
                break;
            }
            out.put(e.getValue(), sources.get(e.getKey()));
        }
        return out;
    }

    private static void addSources(List<?> rows, String label, Map<String, String> spelling, Map<String, String> sources) {
        Map<String, List<String>> names = new LinkedHashMap<>();
        for (Object row : rows) {
            Object[] codeAndName = (Object[]) row;
            String code = normalizeTestCode((String) codeAndName[0]);
            if (code == null) {
                continue;
            }
            String key = testCodeKey(code);
            spelling.putIfAbsent(key, code);
            List<String> list = names.computeIfAbsent(key, k -> new ArrayList<>());
            String name = codeAndName[1] == null ? "" : ((String) codeAndName[1]).trim();
            if (!name.isEmpty() && !list.contains(name)) {
                list.add(name);
            }
        }
        names.forEach((key, list) -> {
            String text = list.isEmpty() ? label : label + ": " + list.get(0)
                    + (list.size() > 1 ? " and " + (list.size() - 1) + " more" : "");
            sources.merge(key, text, (a, b) -> a + "; " + b);
        });
    }

    private AnalyzerTestConsumption findActiveWithLock(Long ruleId) {
        AnalyzerTestConsumption rule = ruleId == null ? null : ruleFacade.findWithLock(ruleId);
        if (rule == null || rule.isRetired()) {
            throw new AnalyzerTestConsumptionException("This rule is not available. It was deleted.");
        }
        return rule;
    }

    private static void requireUser(WebUser user) {
        if (user == null) {
            throw new AnalyzerTestConsumptionException("Log in again to change the rules");
        }
    }

    private static void validate(AnalyzerTestConsumption r) {
        if (r == null || r.getMachine() == null || r.getMachine().getId() == null) {
            throw new AnalyzerTestConsumptionException("Select an analyzer");
        }
        String testCode = normalizeTestCode(r.getTestCode());
        if (EACH_RUN.equalsIgnoreCase(testCode)) {
            // the table shows this text for a rule with no test code
            throw new AnalyzerTestConsumptionException("\"" + EACH_RUN + "\" is not a test code. Keep the test code empty for a rule for each run");
        }
        if (testCode != null && testCode.length() > MAX_TEXT_LENGTH) {
            throw new AnalyzerTestConsumptionException("The test code can have a maximum of " + MAX_TEXT_LENGTH + " characters");
        }
        if (r.getReagent() == null) {
            throw new AnalyzerTestConsumptionException("Select a reagent");
        }
        if (r.getUsageType() == null) {
            throw new AnalyzerTestConsumptionException("Select a usage type");
        }
        if (r.getQuantity() == null || !(r.getQuantity() > 0)) {
            throw new AnalyzerTestConsumptionException("Enter a quantity more than zero");
        }
        if (BigDecimal.valueOf(r.getQuantity()).stripTrailingZeros().scale() > MAX_DECIMALS) {
            throw new AnalyzerTestConsumptionException("The quantity can have a maximum of " + MAX_DECIMALS + " decimal places");
        }
        if (r.getUnit() == null) {
            throw new AnalyzerTestConsumptionException("Select a unit");
        }
    }

    /**
     * The test code without spaces at the ends, or null when it is empty.
     */
    static String normalizeTestCode(String testCode) {
        String t = testCode == null ? "" : testCode.trim();
        return t.isEmpty() ? null : t;
    }

    /**
     * Test codes compare without upper and lower case, like the match of a
     * received result to a report item.
     */
    static boolean sameTestCode(String a, String b) {
        return Objects.equals(testCodeKey(a), testCodeKey(b));
    }

    /**
     * The key to compare test codes: the code without spaces at the ends, and
     * each character as String.equalsIgnoreCase sees it. So two codes have the
     * same key exactly when sameTestCode is true. Do not use String.toUpperCase
     * here: it changes the length and the letters of some characters.
     *
     * @return the key, or null when the code is empty
     */
    static String testCodeKey(String testCode) {
        String code = normalizeTestCode(testCode);
        if (code == null) {
            return null;
        }
        StringBuilder key = new StringBuilder(code.length());
        for (int i = 0; i < code.length(); i++) {
            key.append(Character.toLowerCase(Character.toUpperCase(code.charAt(i))));
        }
        return key.toString();
    }

    /**
     * Scalars only: a raw entity here makes the JSON writer walk the entity graph
     * and the audit row is lost.
     */
    private static Map<String, Object> snapshot(AnalyzerTestConsumption r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("analyzerId", r.getMachine() == null ? null : r.getMachine().getId());
        m.put("analyzer", r.getMachine() == null ? null : r.getMachine().getName());
        // The real value, null included. The scope says what a null code means.
        m.put("testCode", r.getTestCode());
        m.put("scope", r.getTestCode() == null ? EACH_RUN : "Test code");
        m.put("reagentId", r.getReagent() == null ? null : r.getReagent().getId());
        m.put("reagent", r.getReagent() == null ? null : r.getReagent().getName());
        m.put("usageType", r.getUsageType() == null ? null : r.getUsageType().name());
        m.put("quantity", r.getQuantity());
        m.put("unitId", r.getUnit() == null ? null : r.getUnit().getId());
        m.put("unit", r.getUnit() == null ? null : r.getUnit().getName());
        m.put("retired", r.isRetired());
        return m;
    }
}
