package com.divudi.service.lab;

import static com.divudi.core.data.lab.InvestigationConsumptionUsageType.CALIBRATION;
import static com.divudi.core.data.lab.InvestigationConsumptionUsageType.PATIENT_TEST;
import static com.divudi.core.data.lab.InvestigationConsumptionUsageType.QC;
import static com.divudi.core.data.lab.InvestigationConsumptionUsageType.REPEAT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.lab.InvestigationConsumptionAnalysisRow;
import com.divudi.core.data.lab.InvestigationConsumptionUsageType;
import com.divudi.core.data.lab.LabRunUsageInput;
import com.divudi.core.data.lab.ReagentQuantity;
import com.divudi.core.data.lab.ReagentRuleLevel;
import com.divudi.core.data.lab.ReagentRuleValue;
import com.divudi.core.data.lab.ReagentUsageLine;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

public class ReagentUsageServiceTest {

    private static final long HAEMATOLOGY = 1L;
    private static final long CHEMISTRY = 2L;
    private static final long LIPID = 10L;
    private static final long FBC = 11L;
    private static final long DILUENT = 100L;
    private static final long GLUCOSE_REAGENT = 101L;
    private static final long CREATININE_REAGENT = 102L;
    private static final long CUVETTE = 103L;

    private final StubService service = new StubService();

    private static class StubService extends ReagentUsageService {

        final List<ReagentRuleValue> analyzerRules = new ArrayList<>();
        final List<ReagentRuleValue> investigationRules = new ArrayList<>();

        @Override
        List<ReagentRuleValue> fetchAnalyzerRules(Set<Long> machineIds) {
            return analyzerRules.stream().filter(r -> machineIds.contains(r.getOwnerId())).collect(Collectors.toList());
        }

        @Override
        List<ReagentRuleValue> fetchInvestigationRules(Set<Long> ids) {
            return investigationRules.stream().filter(r -> ids.contains(r.getOwnerId())).collect(Collectors.toList());
        }
    }

    private void analyzerRule(long machineId, String testCode, long reagentId, InvestigationConsumptionUsageType type, double quantity) {
        service.analyzerRules.add(new ReagentRuleValue(machineId, testCode, type, reagentId, "Reagent " + reagentId, quantity, 500L, "mL"));
    }

    private void investigationRule(long investigationId, long reagentId, InvestigationConsumptionUsageType type, double quantity) {
        service.investigationRules.add(new ReagentRuleValue(investigationId, type, reagentId, "Reagent " + reagentId, quantity, 500L, "mL"));
    }

    private static LabRunUsageInput.Result result(String testCode, int repeatNo) {
        return new LabRunUsageInput.Result(testCode, repeatNo);
    }

    private static LabRunUsageInput.Result resultOf(String testCode, int repeatNo, Long... investigationIds) {
        return new LabRunUsageInput.Result(testCode, repeatNo, Arrays.asList(investigationIds));
    }

    private static LabRunUsageInput run(Long machineId, InvestigationConsumptionUsageType type, List<Long> investigationIds,
            LabRunUsageInput.Result... results) {
        return new LabRunUsageInput(machineId, type, investigationIds, Arrays.asList(results));
    }

    private static double total(List<ReagentUsageLine> lines, long reagentId) {
        return lines.stream().filter(l -> l.getReagentId() == reagentId).mapToDouble(ReagentUsageLine::getQuantity).sum();
    }

    /**
     * The quantity that the repeats used from the rules of one usage type.
     */
    private static double partOfRepeat(List<ReagentUsageLine> lines, long reagentId, InvestigationConsumptionUsageType ruleUsageType) {
        return lines.stream().filter(l -> l.getUsageType() == REPEAT && l.getRuleUsageType() == ruleUsageType && l.getReagentId() == reagentId)
                .mapToDouble(ReagentUsageLine::getQuantity).sum();
    }

    private static LabRunUsageInput.Result[] twentyValues(int repeatNo) {
        LabRunUsageInput.Result[] values = new LabRunUsageInput.Result[20];
        for (int i = 0; i < values.length; i++) {
            values[i] = result("CODE" + i, repeatNo);
        }
        return values;
    }

    @Test
    public void haematologyRunWithTwentyValuesCountsItsReagentOneTime() {
        analyzerRule(HAEMATOLOGY, null, DILUENT, PATIENT_TEST, 25);

        List<ReagentUsageLine> lines = service.calculateUsage(
                run(HAEMATOLOGY, PATIENT_TEST, Collections.singletonList(FBC), twentyValues(0)));

        assertEquals(1, lines.size());
        ReagentUsageLine line = lines.get(0);
        assertEquals(ReagentRuleLevel.ANALYZER_RUN, line.getLevel());
        assertEquals(PATIENT_TEST, line.getUsageType());
        assertEquals(1L, line.getCount());
        assertEquals(25, line.getQuantity(), 1e-9);
        assertEquals("mL", line.getUnitName());
    }

    @Test
    public void emptyTestCodeInTheRuleIsForEachRun() {
        analyzerRule(HAEMATOLOGY, "  ", DILUENT, PATIENT_TEST, 25);
        assertEquals(25, total(service.calculateUsage(
                run(HAEMATOLOGY, PATIENT_TEST, Collections.singletonList(FBC), twentyValues(0))), DILUENT), 1e-9);
    }

    @Test
    public void chemistryRunCountsTheReagentOfEachTest() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        analyzerRule(CHEMISTRY, "CREA", CREATININE_REAGENT, PATIENT_TEST, 0.3);
        analyzerRule(CHEMISTRY, "ALT", 199L, PATIENT_TEST, 9);

        List<ReagentUsageLine> lines = service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID),
                result("glu ", 0), result("CREA", 0), result("NO-RULE", 0), result(null, 0)));

        assertEquals(2, lines.size());
        assertTrue(lines.stream().allMatch(l -> l.getLevel() == ReagentRuleLevel.ANALYZER_TEST));
        assertEquals(0.2, total(lines, GLUCOSE_REAGENT), 1e-9);
        assertEquals(0.3, total(lines, CREATININE_REAGENT), 1e-9);
    }

    @Test
    public void twoResultsOfOneTestCodeCountTwoTimes() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, CALIBRATION, 0.2);
        List<ReagentUsageLine> lines = service.calculateUsage(run(CHEMISTRY, CALIBRATION, null,
                result("GLU", 0), result("GLU", 0)));
        assertEquals(1, lines.size());
        assertEquals(2L, lines.get(0).getCount());
        assertEquals(0.4, lines.get(0).getQuantity(), 1e-9);
    }

    @Test
    public void analyzerWithNoRuleUsesTheInvestigationRule() {
        analyzerRule(HAEMATOLOGY, null, DILUENT, PATIENT_TEST, 25);
        investigationRule(LIPID, GLUCOSE_REAGENT, PATIENT_TEST, 1.5);

        List<ReagentUsageLine> lines = service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, Arrays.asList(LIPID, LIPID, FBC),
                result("CHOL", 0), result("TG", 0), result("HDL", 0)));

        assertEquals(1, lines.size());
        assertEquals(ReagentRuleLevel.INVESTIGATION, lines.get(0).getLevel());
        assertEquals(Long.valueOf(LIPID), lines.get(0).getInvestigationId());
        assertEquals(2L, lines.get(0).getCount());
        assertEquals(3.0, lines.get(0).getQuantity(), 1e-9);
    }

    @Test
    public void testWithNoRuleOfTheAnalyzerUsesItsInvestigationRule() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        investigationRule(FBC, CUVETTE, PATIENT_TEST, 7);
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);

        List<ReagentUsageLine> lines = service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, Arrays.asList(FBC, LIPID),
                resultOf("GLU", 0, FBC), resultOf("CHOL", 0, LIPID)));

        assertEquals(2, lines.size());
        assertEquals(0.2, total(lines, GLUCOSE_REAGENT), 1e-9);
        assertEquals(1, total(lines, CUVETTE), 1e-9);
        assertEquals(ReagentRuleLevel.INVESTIGATION, lines.get(1).getLevel());
        assertEquals(Long.valueOf(LIPID), lines.get(1).getInvestigationId());
    }

    @Test
    public void investigationWithARuleForEachOfItsTestsDoesNotUseItsInvestigationRule() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);
        investigationRule(LIPID, CUVETTE, REPEAT, 4);
        // The unmatched code is not a test of the investigation.
        assertEquals(0, total(service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID),
                resultOf("glu ", 0, LIPID), result("UNKNOWN", 0))), CUVETTE), 1e-9);
        assertEquals(0, total(service.calculateUsage(run(CHEMISTRY, REPEAT, Collections.singletonList(LIPID),
                resultOf("GLU", 1, LIPID))), CUVETTE), 1e-9);
        // The caller gave no link between the result and the investigation.
        assertEquals(0, total(service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID),
                result("GLU", 0))), CUVETTE), 1e-9);
    }

    @Test
    public void reagentInBothRulesCountsOneTimeForOneInvestigation() {
        analyzerRule(CHEMISTRY, "GLU", CUVETTE, PATIENT_TEST, 0.2);
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);
        investigationRule(LIPID, CUVETTE, REPEAT, 0.5);
        investigationRule(LIPID, DILUENT, PATIENT_TEST, 5);

        for (InvestigationConsumptionUsageType type : Arrays.asList(PATIENT_TEST, REPEAT)) {
            List<ReagentUsageLine> lines = service.calculateUsage(run(CHEMISTRY, type, Collections.singletonList(LIPID),
                    resultOf("GLU", type == REPEAT ? 1 : 0, LIPID), resultOf("CHOL", type == REPEAT ? 1 : 0, LIPID)));
            assertEquals(0.2, total(lines, CUVETTE), 1e-9);
            assertEquals(5, total(lines, DILUENT), 1e-9);
        }
    }

    @Test
    public void newRuleOfOneInvestigationDoesNotRemoveTheReagentOfAnother() {
        analyzerRule(CHEMISTRY, "GLU", CUVETTE, PATIENT_TEST, 0.2);
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);
        List<ReagentUsageLine> lines = service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, Arrays.asList(FBC, LIPID),
                resultOf("GLU", 0, FBC), resultOf("CHOL", 0, LIPID)));
        assertEquals(1.2, total(lines, CUVETTE), 1e-9);
    }

    @Test
    public void repeatOfATestWithNoRuleAddsTheRepeatQuantityOfItsInvestigation() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);
        investigationRule(LIPID, CUVETTE, REPEAT, 0.5);
        List<ReagentUsageLine> lines = service.calculateUsage(Arrays.asList(
                run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID), resultOf("GLU", 0, LIPID), resultOf("CHOL", 0, LIPID)),
                run(CHEMISTRY, REPEAT, Collections.singletonList(LIPID), resultOf("CHOL", 1, LIPID))));
        assertEquals(0.2, total(lines, GLUCOSE_REAGENT), 1e-9);
        assertEquals(2.5, total(lines, CUVETTE), 1e-9);
        assertEquals(0.5, partOfRepeat(lines, CUVETTE, REPEAT), 1e-9);
    }

    @Test
    public void testsOfOneInvestigationWithNoRuleCountItOneTime() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);
        LabRunUsageInput.Result[] results = {resultOf("GLU", 0, LIPID), resultOf("CHOL", 0, LIPID), resultOf("TG", 0, LIPID)};
        assertEquals(1, total(service.calculateUsage(
                run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID), results)), CUVETTE), 1e-9);
        // Two patient investigations, as with no analyzer rule
        assertEquals(2, total(service.calculateUsage(
                run(CHEMISTRY, PATIENT_TEST, Arrays.asList(LIPID, LIPID), results)), CUVETTE), 1e-9);
    }

    /**
     * A test has a rule only for the usage types that its rules name. A Repeat
     * rule or a QC rule does not switch off the patient test quantity.
     */
    @Test
    public void ruleOfAnotherUsageTypeDoesNotReplaceTheInvestigationRule() {
        analyzerRule(CHEMISTRY, "GLU", CUVETTE, REPEAT, 0.3);
        analyzerRule(CHEMISTRY, "GLU", CUVETTE, QC, 0.4);
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);
        investigationRule(LIPID, CUVETTE, REPEAT, 0.5);
        assertEquals(1, total(service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID),
                resultOf("GLU", 0, LIPID))), CUVETTE), 1e-9);
        assertEquals(1.3, total(service.calculateUsage(run(CHEMISTRY, REPEAT, Collections.singletonList(LIPID),
                resultOf("GLU", 1, LIPID))), CUVETTE), 1e-9);
        assertEquals(0.4, total(service.calculateUsage(run(CHEMISTRY, QC, null, result("GLU", 0))), CUVETTE), 1e-9);
    }

    @Test
    public void analyzerWithARuleForEachRunDoesNotUseTheInvestigationRule() {
        analyzerRule(HAEMATOLOGY, null, DILUENT, PATIENT_TEST, 25);
        investigationRule(FBC, CUVETTE, PATIENT_TEST, 1);
        List<ReagentUsageLine> lines = service.calculateUsage(
                run(HAEMATOLOGY, PATIENT_TEST, Collections.singletonList(FBC), resultOf("WBC", 0, FBC)));
        assertEquals(1, lines.size());
        assertEquals(25, total(lines, DILUENT), 1e-9);
    }

    @Test
    public void linkOfAResultChangesNothingWhenTheAnalyzerHasNoRule() {
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);
        investigationRule(LIPID, CUVETTE, REPEAT, 0.5);
        for (InvestigationConsumptionUsageType type : Arrays.asList(PATIENT_TEST, REPEAT)) {
            List<Long> ids = Arrays.asList(LIPID, LIPID, FBC);
            double withLink = total(service.calculateUsage(run(CHEMISTRY, type, ids, resultOf("GLU", 0, LIPID), resultOf("CHOL", 1, FBC))), CUVETTE);
            double noLink = total(service.calculateUsage(run(CHEMISTRY, type, ids, result("GLU", 0), result("CHOL", 1))), CUVETTE);
            double noResults = total(service.calculateUsage(run(CHEMISTRY, type, ids)), CUVETTE);
            assertEquals(type == REPEAT ? 3 : 2, withLink, 1e-9);
            assertEquals(withLink, noLink, 1e-9);
            assertEquals(withLink, noResults, 1e-9);
        }
    }

    @Test
    public void runWithNoResultsCountsItsInvestigation() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);
        assertEquals(1, total(service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID))), CUVETTE), 1e-9);
    }

    @Test
    public void manualMethodUsesTheInvestigationRule() {
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);
        List<ReagentUsageLine> lines = service.calculateUsage(run(null, PATIENT_TEST, Collections.singletonList(LIPID), result("X", 0)));
        assertEquals(1, total(lines, CUVETTE), 1e-9);
    }

    @Test
    public void manualRepeatAddsTheRepeatQuantityToThePatientTestQuantity() {
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);
        investigationRule(LIPID, CUVETTE, REPEAT, 0.5);
        investigationRule(LIPID, DILUENT, PATIENT_TEST, 5);
        LabRunUsageInput first = run(null, PATIENT_TEST, Collections.singletonList(LIPID), result("X", 0));
        LabRunUsageInput repeat = run(null, REPEAT, Collections.singletonList(LIPID), result("X", 1));

        List<ReagentUsageLine> lines = service.calculateUsage(repeat);
        assertEquals(1.5, total(lines, CUVETTE), 1e-9);
        assertEquals(5, total(lines, DILUENT), 1e-9);
        assertTrue(lines.stream().allMatch(l -> l.getUsageType() == REPEAT));
        assertEquals(1, partOfRepeat(lines, CUVETTE, PATIENT_TEST), 1e-9);
        assertEquals(0.5, partOfRepeat(lines, CUVETTE, REPEAT), 1e-9);

        assertEquals(2.5, total(service.calculateUsage(Arrays.asList(first, repeat)), CUVETTE), 1e-9);
    }

    @Test
    public void repeatAddsTheRepeatQuantityAtBothAnalyzerLevels() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 1);
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, REPEAT, 0.5);
        analyzerRule(HAEMATOLOGY, null, DILUENT, PATIENT_TEST, 1);
        analyzerRule(HAEMATOLOGY, null, DILUENT, REPEAT, 0.5);

        List<ReagentUsageLine> lines = service.calculateUsage(Arrays.asList(
                run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID), result("GLU", 0)),
                run(CHEMISTRY, REPEAT, Collections.singletonList(LIPID), result("GLU", 1)),
                run(HAEMATOLOGY, PATIENT_TEST, Collections.singletonList(FBC), twentyValues(0)),
                run(HAEMATOLOGY, REPEAT, Collections.singletonList(FBC), twentyValues(1))));

        assertEquals(2.5, total(lines, GLUCOSE_REAGENT), 1e-9);
        assertEquals(2.5, total(lines, DILUENT), 1e-9);
        assertEquals(1, partOfRepeat(lines, GLUCOSE_REAGENT, PATIENT_TEST), 1e-9);
        assertEquals(0.5, partOfRepeat(lines, GLUCOSE_REAGENT, REPEAT), 1e-9);
        assertEquals(1, partOfRepeat(lines, DILUENT, PATIENT_TEST), 1e-9);
        assertEquals(0.5, partOfRepeat(lines, DILUENT, REPEAT), 1e-9);
    }

    @Test
    public void repeatRuleOfATestCodeKeepsThePatientTestRuleForEachRun() {
        analyzerRule(CHEMISTRY, null, GLUCOSE_REAGENT, PATIENT_TEST, 9);
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, REPEAT, 0.5);

        assertEquals(9.5, total(service.calculateUsage(
                run(CHEMISTRY, REPEAT, Collections.singletonList(LIPID), result("GLU", 1))), GLUCOSE_REAGENT), 1e-9);
        // First results and repeats in one run
        assertEquals(9.5, total(service.calculateUsage(
                run(CHEMISTRY, REPEAT, Collections.singletonList(LIPID), result("GLU", 1), result("CREA", 0))), GLUCOSE_REAGENT), 1e-9);
    }

    @Test
    public void testCodeRuleReplacesTheRuleForEachRunOfTheSameReagentAndUsageType() {
        analyzerRule(CHEMISTRY, null, GLUCOSE_REAGENT, PATIENT_TEST, 9);
        analyzerRule(CHEMISTRY, null, GLUCOSE_REAGENT, REPEAT, 4);
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, REPEAT, 0.5);
        assertEquals(0.7, total(service.calculateUsage(
                run(CHEMISTRY, REPEAT, Collections.singletonList(LIPID), result("GLU", 1))), GLUCOSE_REAGENT), 1e-9);
    }

    /**
     * With investigation rules only, the totals are those of the Consumption
     * Analysis report for the same rules and counts.
     */
    @Test
    public void investigationTotalsAreEqualToTheConsumptionAnalysisReport() {
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 1);
        investigationRule(LIPID, CUVETTE, PATIENT_TEST, 0.25);
        investigationRule(LIPID, CUVETTE, REPEAT, 0.5);
        investigationRule(LIPID, DILUENT, PATIENT_TEST, 5);
        investigationRule(LIPID, GLUCOSE_REAGENT, REPEAT, 0.3);
        investigationRule(LIPID, CREATININE_REAGENT, QC, 0.7);
        InvestigationConsumptionAnalysisRow row = new InvestigationConsumptionAnalysisRow();
        for (ReagentRuleValue r : service.investigationRules) {
            row.addQuantity(r.getUsageType(), new ReagentQuantity(r.getReagentId(), r.getReagentName(), r.getUnitName(), r.getQuantity()));
        }
        row.setPatientTestCount(7L);
        row.setRepeatCount(3L);
        row.setQcCount(2L);
        List<LabRunUsageInput> runs = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            InvestigationConsumptionUsageType type = i < 7 ? PATIENT_TEST : i < 10 ? REPEAT : QC;
            runs.add(run(CHEMISTRY, type, Collections.singletonList(LIPID), result("CHOL", type == REPEAT ? 1 : 0)));
        }

        List<ReagentUsageLine> lines = service.calculateUsage(runs);

        assertEquals(4, row.getReagentTotals().size());
        for (ReagentQuantity expected : row.getReagentTotals()) {
            assertEquals(expected.getQuantity(), total(lines, expected.getReagentId()), 1e-9, expected.getReagentName());
        }
    }

    @Test
    public void repeatOnOneAnalyzerAddsOnlyTheUsageOfThatAnalyzer() {
        analyzerRule(HAEMATOLOGY, null, DILUENT, PATIENT_TEST, 25);
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        analyzerRule(CHEMISTRY, "CREA", CREATININE_REAGENT, PATIENT_TEST, 0.3);
        List<LabRunUsageInput> runs = new ArrayList<>();
        runs.add(run(HAEMATOLOGY, PATIENT_TEST, Collections.singletonList(LIPID), twentyValues(0)));
        runs.add(run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID), result("GLU", 0), result("CREA", 0)));
        List<ReagentUsageLine> before = service.calculateUsage(runs);

        runs.add(run(CHEMISTRY, REPEAT, Collections.singletonList(LIPID), result("GLU", 1)));
        List<ReagentUsageLine> after = service.calculateUsage(runs);

        assertEquals(before.size() + 1, after.size());
        ReagentUsageLine added = after.get(after.size() - 1);
        assertEquals(Long.valueOf(CHEMISTRY), added.getMachineId());
        assertEquals(REPEAT, added.getUsageType());
        assertEquals(0.4, total(after, GLUCOSE_REAGENT), 1e-9);
        assertEquals(total(before, CREATININE_REAGENT), total(after, CREATININE_REAGENT), 1e-9);
        assertEquals(total(before, DILUENT), total(after, DILUENT), 1e-9);
    }

    @Test
    public void repeatNumberOfEachResultGivesTheUsageTypeAtTestCodeLevel() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, REPEAT, 0.5);
        analyzerRule(CHEMISTRY, "CREA", CREATININE_REAGENT, PATIENT_TEST, 0.3);
        analyzerRule(CHEMISTRY, "CREA", CREATININE_REAGENT, REPEAT, 0.7);

        List<ReagentUsageLine> lines = service.calculateUsage(
                run(CHEMISTRY, REPEAT, Collections.singletonList(LIPID), result("GLU", 1), result("CREA", 0)));

        assertEquals(0.7, total(lines, GLUCOSE_REAGENT), 1e-9);
        assertEquals(0.3, total(lines, CREATININE_REAGENT), 1e-9);
    }

    @Test
    public void investigationRepeatQuantityIsReplacedWhenEachCodeHasItsOwnRepeatRule() {
        // Section 8.4: each result has its own Repeat rule, so the investigation Repeat quantity is replaced.
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, REPEAT, 0.3);
        analyzerRule(CHEMISTRY, "CREA", CREATININE_REAGENT, REPEAT, 0.4);
        investigationRule(LIPID, DILUENT, PATIENT_TEST, 1);
        investigationRule(LIPID, DILUENT, REPEAT, 0.5);

        List<ReagentUsageLine> lines = service.calculateUsage(
                run(CHEMISTRY, REPEAT, Collections.singletonList(LIPID), resultOf("GLU", 0, LIPID), resultOf("CREA", 1, LIPID)));

        assertEquals(1.0, total(lines, DILUENT), 1e-9);
    }

    @Test
    public void testCodeMatchIgnoresUpperAndLowerCaseAndShowsUpperCase() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        List<ReagentUsageLine> lines = service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, null, result("glu", 0)));
        assertEquals(0.2, total(lines, GLUCOSE_REAGENT), 1e-9);
        assertEquals("GLU", lines.get(0).getTestCode());
    }

    @Test
    public void testCodeMatchIsTheSameAsEqualsIgnoreCaseForSharpSAndDottedI() {
        analyzerRule(CHEMISTRY, "SS", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        assertFalse("\u00df".equalsIgnoreCase("SS"));
        assertEquals(0.0, total(service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, null, result("\u00df", 0))), GLUCOSE_REAGENT), 1e-9);

        analyzerRule(CHEMISTRY, "i", CREATININE_REAGENT, PATIENT_TEST, 0.3);
        assertTrue("\u0130".equalsIgnoreCase("i"));
        assertEquals(0.3, total(service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, null, result("\u0130", 0))), CREATININE_REAGENT), 1e-9);
    }

    @Test
    public void bothAnalyzerLevelsCountButOneReagentCountsAtTheTestCodeLevelOnly() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        analyzerRule(CHEMISTRY, null, CUVETTE, PATIENT_TEST, 1);
        analyzerRule(CHEMISTRY, null, GLUCOSE_REAGENT, PATIENT_TEST, 9);

        List<ReagentUsageLine> lines = service.calculateUsage(
                run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID), result("GLU", 0), result("CREA", 0)));
        assertEquals(0.2, total(lines, GLUCOSE_REAGENT), 1e-9);
        assertEquals(1, total(lines, CUVETTE), 1e-9);

        // The test code rule did not count in this run, so the rule for each run counts.
        lines = service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID), result("CREA", 0)));
        assertEquals(9, total(lines, GLUCOSE_REAGENT), 1e-9);
        assertEquals(1, total(lines, CUVETTE), 1e-9);
    }

    @Test
    public void controlRunUsesOnlyControlRules() {
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, PATIENT_TEST, 0.2);
        analyzerRule(CHEMISTRY, "GLU", GLUCOSE_REAGENT, QC, 0.25);
        analyzerRule(CHEMISTRY, "CREA", CREATININE_REAGENT, PATIENT_TEST, 0.3);

        List<ReagentUsageLine> lines = service.calculateUsage(run(CHEMISTRY, QC, null, result("GLU", 3), result("CREA", 0)));

        assertEquals(1, lines.size());
        assertEquals(QC, lines.get(0).getUsageType());
        assertEquals(0.25, lines.get(0).getQuantity(), 1e-9);
    }

    @Test
    public void runWithNoTypeUsesNothing() {
        analyzerRule(CHEMISTRY, null, CUVETTE, PATIENT_TEST, 1);
        assertTrue(service.calculateUsage(run(CHEMISTRY, null, null, result("GLU", 0))).isEmpty());
    }

    @Test
    public void withNoRulesNothingIsCounted() {
        assertTrue(service.calculateUsage(run(CHEMISTRY, PATIENT_TEST, Collections.singletonList(LIPID), result("GLU", 0))).isEmpty());
        assertTrue(service.calculateUsage(Collections.<LabRunUsageInput>emptyList()).isEmpty());
    }
}
