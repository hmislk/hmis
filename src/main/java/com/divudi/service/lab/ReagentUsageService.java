package com.divudi.service.lab;

import com.divudi.core.data.lab.InvestigationConsumptionUsageType;
import com.divudi.core.data.lab.LabRunUsageInput;
import com.divudi.core.data.lab.ReagentRuleLevel;
import com.divudi.core.data.lab.ReagentRuleValue;
import com.divudi.core.data.lab.ReagentUsageLine;
import com.divudi.core.facade.AbstractFacade;
import com.divudi.core.facade.AnalyzerTestConsumptionFacade;
import com.divudi.core.facade.InvestigationConsumptionFacade;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;

/**
 * Finds the reagent rules of a run and calculates the reagent usage.
 *
 * <ol>
 * <li>Analyzer and test code: counted for each result with that test code.</li>
 * <li>Analyzer with no test code: counted one time for each run. It adds to
 * level 1. When level 1 counted a rule of the same reagent and the same rule
 * usage type in the run, the rule for each run is not counted.</li>
 * <li>Investigation: for manual methods, for an analyzer with no rule, and for the
 * tests that have no rule when the analyzer has rules for some test codes only.
 * Counted one time for each patient investigation of the run, also when more than
 * one of its tests has no rule. A reagent that level 1 counted for a test of the
 * investigation is not counted again. An analyzer with a rule for each run does
 * not use this level.</li>
 * </ol>
 *
 * The usage type is the type of the run. For level 1 in a patient test or repeat
 * run, it comes from the repeat number of each result. A repeat uses all the
 * Patient Test rules in full, and adds all the Repeat rules. With Patient Test
 * 1 mL and Repeat 0.5 mL, one test and one repeat use 1 + (1 + 0.5) = 2.5 mL. This
 * is the same at all levels, and the same as in the Consumption Analysis report.
 * {@link ReagentUsageLine#getRuleUsageType()} shows the two parts of a repeat.
 * The other usage types use only the rules of that type. The analyzer task rules
 * (AnalyzerConsumption) are not used here.
 *
 * To get a total, add the lines by reagent AND unit: rules of one reagent can have
 * different units. The caller leaves out duplicate messages, retired runs, ignored
 * results, and runs that have ignored results only, and links each result to its
 * investigations. A run with no results still counts at levels 2 and 3.
 */
@Stateless
public class ReagentUsageService {

    @EJB
    private AnalyzerTestConsumptionFacade analyzerTestConsumptionFacade;
    @EJB
    private InvestigationConsumptionFacade investigationConsumptionFacade;

    public List<ReagentUsageLine> calculateUsage(LabRunUsageInput run) {
        return calculateUsage(Collections.singletonList(run));
    }

    /**
     * The usage lines of all the runs, in the order of the runs. The rules are
     * read one time.
     */
    public List<ReagentUsageLine> calculateUsage(Collection<LabRunUsageInput> runs) {
        Set<Long> machineIds = new HashSet<>();
        Set<Long> investigationIds = new HashSet<>();
        for (LabRunUsageInput run : runs) {
            if (run.getMachineId() != null) {
                machineIds.add(run.getMachineId());
            }
            investigationIds.addAll(run.getInvestigationIds());
        }
        investigationIds.remove(null);

        // Analyzer ID to (test code, or null for each run) to rules
        Map<Long, Map<String, List<ReagentRuleValue>>> analyzerRules = new HashMap<>();
        if (!machineIds.isEmpty()) {
            for (ReagentRuleValue r : fetchAnalyzerRules(machineIds)) {
                analyzerRules.computeIfAbsent(r.getOwnerId(), k -> new HashMap<>())
                        .computeIfAbsent(codeKey(r.getTestCode()), k -> new ArrayList<>()).add(r);
            }
        }
        Map<Long, List<ReagentRuleValue>> investigationRules = new HashMap<>();
        if (!investigationIds.isEmpty()) {
            for (ReagentRuleValue r : fetchInvestigationRules(investigationIds)) {
                investigationRules.computeIfAbsent(r.getOwnerId(), k -> new ArrayList<>()).add(r);
            }
        }

        List<ReagentUsageLine> lines = new ArrayList<>();
        for (LabRunUsageInput run : runs) {
            if (run.getRunType() == null) {
                continue;
            }
            Map<String, List<ReagentRuleValue>> rulesOfAnalyzer = run.getMachineId() == null ? null : analyzerRules.get(run.getMachineId());
            if (rulesOfAnalyzer != null) {
                addAnalyzerUsage(lines, run, rulesOfAnalyzer);
            }
            if (rulesOfAnalyzer == null || !rulesOfAnalyzer.containsKey(null)) {
                addInvestigationUsage(lines, run, investigationRules,
                        rulesOfAnalyzer == null ? Collections.emptyMap() : rulesOfAnalyzer);
            }
        }
        return lines;
    }

    private static void addAnalyzerUsage(List<ReagentUsageLine> lines, LabRunUsageInput run, Map<String, List<ReagentRuleValue>> rules) {
        // Test code to (usage type to number of results)
        Map<String, Map<InvestigationConsumptionUsageType, Long>> counts = new LinkedHashMap<>();
        // Key to the test code as the line shows it: the first received spelling, in upper case
        Map<String, String> shown = new HashMap<>();
        for (LabRunUsageInput.Result result : run.getResults()) {
            String code = codeKey(result.getTestCode());
            if (code != null) {
                shown.putIfAbsent(code, AnalyzerTestConsumptionService.normalizeTestCode(result.getTestCode()).toUpperCase(Locale.ROOT));
                counts.computeIfAbsent(code, k -> new LinkedHashMap<>())
                        .merge(resultUsageType(run.getRunType(), result), 1L, Long::sum);
            }
        }
        // Rule usage type to the reagents that a test code rule of that type counted
        Map<InvestigationConsumptionUsageType, Set<Long>> counted = new EnumMap<>(InvestigationConsumptionUsageType.class);
        counts.forEach((code, byType) -> byType.forEach((usageType, count) -> {
            for (ReagentRuleValue rule : rulesFor(usageType, rules.get(code))) {
                lines.add(toLine(rule, ReagentRuleLevel.ANALYZER_TEST, run, null, shown.get(code), usageType, count));
                counted.computeIfAbsent(rule.getUsageType(), k -> new HashSet<>()).add(rule.getReagentId());
            }
        }));
        for (ReagentRuleValue rule : rulesFor(run.getRunType(), rules.get(null))) {
            if (!counted.getOrDefault(rule.getUsageType(), Collections.emptySet()).contains(rule.getReagentId())) {
                lines.add(toLine(rule, ReagentRuleLevel.ANALYZER_RUN, run, null, null, run.getRunType(), 1L));
            }
        }
    }

    private static void addInvestigationUsage(List<ReagentUsageLine> lines, LabRunUsageInput run, Map<Long, List<ReagentRuleValue>> rules,
            Map<String, List<ReagentRuleValue>> testCodeRules) {
        Map<Long, Long> counts = new LinkedHashMap<>();
        for (Long investigationId : run.getInvestigationIds()) {
            counts.merge(investigationId, 1L, Long::sum);
        }
        counts.forEach((investigationId, count) -> {
            List<LabRunUsageInput.Result> results = resultsOf(run, investigationId);
            for (ReagentRuleValue rule : rulesFor(run.getRunType(), rules.get(investigationId))) {
                if (!isReplaced(rule, run, results, testCodeRules)) {
                    lines.add(toLine(rule, ReagentRuleLevel.INVESTIGATION, run, investigationId, null, run.getRunType(), count));
                }
            }
        });
    }

    /**
     * The results that the caller linked to the investigation. When it linked
     * none, the results with no link, because each of them can belong to it.
     */
    private static List<LabRunUsageInput.Result> resultsOf(LabRunUsageInput run, Long investigationId) {
        List<LabRunUsageInput.Result> linked = new ArrayList<>();
        List<LabRunUsageInput.Result> noLink = new ArrayList<>();
        for (LabRunUsageInput.Result result : run.getResults()) {
            if (result.getInvestigationIds().contains(investigationId)) {
                linked.add(result);
            } else if (result.getInvestigationIds().isEmpty()) {
                noLink.add(result);
            }
        }
        return linked.isEmpty() ? noLink : linked;
    }

    /**
     * True when the test code rules replace this investigation rule in the run:
     * each result of the investigation has its own rule, or a test code rule
     * counted the same reagent for one of the results.
     */
    private static boolean isReplaced(ReagentRuleValue rule, LabRunUsageInput run, List<LabRunUsageInput.Result> results,
            Map<String, List<ReagentRuleValue>> testCodeRules) {
        boolean eachResultHasARule = !results.isEmpty();
        for (LabRunUsageInput.Result result : results) {
            List<ReagentRuleValue> own = testCodeRules.get(codeKey(result.getTestCode()));
            if (own == null || own.stream().noneMatch(o -> replaces(o, rule))) {
                eachResultHasARule = false;
            } else if (rulesFor(resultUsageType(run.getRunType(), result), own).stream()
                    .anyMatch(o -> replaces(o, rule) && o.getReagentId().equals(rule.getReagentId()))) {
                return true;
            }
        }
        return eachResultHasARule;
    }

    /**
     * A rule replaces a rule of the same usage type. A Patient Test rule also
     * replaces a Repeat rule, because a repeat of a test with no Repeat rule adds
     * nothing. A Repeat rule does not replace a Patient Test rule.
     */
    private static boolean replaces(ReagentRuleValue own, ReagentRuleValue rule) {
        return own.getUsageType() == rule.getUsageType()
                || (own.getUsageType() == InvestigationConsumptionUsageType.PATIENT_TEST
                && rule.getUsageType() == InvestigationConsumptionUsageType.REPEAT);
    }

    private static InvestigationConsumptionUsageType resultUsageType(InvestigationConsumptionUsageType runType, LabRunUsageInput.Result result) {
        if (runType != InvestigationConsumptionUsageType.PATIENT_TEST && runType != InvestigationConsumptionUsageType.REPEAT) {
            return runType;
        }
        return result.getRepeatNo() > 0 ? InvestigationConsumptionUsageType.REPEAT : InvestigationConsumptionUsageType.PATIENT_TEST;
    }

    /**
     * The rules of one group (one test code, one analyzer or one investigation)
     * for a usage type. A repeat uses the Patient Test rules and the Repeat rules.
     */
    private static List<ReagentRuleValue> rulesFor(InvestigationConsumptionUsageType usageType, List<ReagentRuleValue> group) {
        List<ReagentRuleValue> out = new ArrayList<>();
        if (group == null) {
            return out;
        }
        for (ReagentRuleValue r : group) {
            if (r.getUsageType() == usageType || (usageType == InvestigationConsumptionUsageType.REPEAT
                    && r.getUsageType() == InvestigationConsumptionUsageType.PATIENT_TEST)) {
                out.add(r);
            }
        }
        return out;
    }

    private static String codeKey(String testCode) {
        return AnalyzerTestConsumptionService.testCodeKey(testCode);
    }

    List<ReagentRuleValue> fetchAnalyzerRules(Set<Long> machineIds) {
        return fetchRules(analyzerTestConsumptionFacade, "AnalyzerTestConsumption", "o.id, r.testCode", "machine", machineIds);
    }

    List<ReagentRuleValue> fetchInvestigationRules(Set<Long> investigationIds) {
        return fetchRules(investigationConsumptionFacade, "InvestigationConsumption", "o.id", "investigation", investigationIds);
    }

    /**
     * Reads only the values of the active, complete rules, not the entities. A
     * query failure is thrown, so a failed read never looks like "no rule".
     */
    @SuppressWarnings("unchecked")
    private static List<ReagentRuleValue> fetchRules(AbstractFacade<?> facade, String entity, String keyFields, String owner, Set<Long> ownerIds) {
        String jpql = "select new com.divudi.core.data.lab.ReagentRuleValue(" + keyFields
                + ", r.usageType, g.id, g.name, r.quantity, u.id, u.name) "
                + " from " + entity + " r join r." + owner + " o join r.reagent g left join r.unit u "
                + " where r.retired = :ret "
                + " and r.usageType is not null "
                + " and r.quantity is not null "
                + " and o.id in :ids "
                + " order by r.id";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("ids", new ArrayList<>(ownerIds));
        return (List<ReagentRuleValue>) facade.findLightsByJpqlStrict(jpql, params);
    }

    private static ReagentUsageLine toLine(ReagentRuleValue rule, ReagentRuleLevel level, LabRunUsageInput run, Long investigationId,
            String testCode, InvestigationConsumptionUsageType lineUsageType, long count) {
        return new ReagentUsageLine(level, run.getMachineId(), investigationId, testCode, lineUsageType, rule.getUsageType(),
                rule.getReagentId(), rule.getReagentName(), rule.getUnitId(), rule.getUnitName(),
                rule.getQuantity(), count);
    }
}
