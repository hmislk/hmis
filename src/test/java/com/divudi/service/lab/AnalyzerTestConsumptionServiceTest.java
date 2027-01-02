package com.divudi.service.lab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.lab.InvestigationConsumptionUsageType;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.AnalyzerTestConsumption;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.MeasurementUnit;
import com.divudi.core.facade.AnalyzerTestConsumptionFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.MachineFacade;
import com.divudi.service.AuditService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class AnalyzerTestConsumptionServiceTest {

    private final List<AnalyzerTestConsumption> stored = new ArrayList<>();
    private final List<String> audit = new ArrayList<>();
    private final List<Object> auditBefore = new ArrayList<>();
    private final List<Object> auditAfter = new ArrayList<>();
    private final AnalyzerTestConsumptionService service = new AnalyzerTestConsumptionService();
    private final Machine analyzer = new Machine();
    private final WebUser user = new WebUser();

    @BeforeEach
    public void setUp() {
        analyzer.setId(1L);
        user.setId(7L);
        service.machineFacade = new MachineFacade() {
            @Override
            public Machine findWithLock(Object id) {
                return analyzer.getId().equals(id) ? analyzer : null;
            }
        };
        service.ruleFacade = new AnalyzerTestConsumptionFacade() {
            @Override
            public void createAndFlush(AnalyzerTestConsumption r) {
                r.setId(stored.size() + 1L);
                stored.add(r);
            }

            @Override
            public void edit(AnalyzerTestConsumption r) {
            }

            @Override
            public AnalyzerTestConsumption findWithLock(Object id) {
                return stored.stream().filter(r -> r.getId().equals(id)).findFirst().orElse(null);
            }

            @Override
            public List<AnalyzerTestConsumption> findByJpql(String jpql, Map<String, Object> p, Map<String, TemporalType> t) {
                return stored.stream().filter(r -> !r.isRetired() && r.getMachine().getId().equals(p.get("mid"))).collect(Collectors.toList());
            }
        };
        service.auditService = new AuditService() {
            @Override
            public void logAudit(Object before, Object after, WebUser u, String entityType, String trigger, Long objectId) {
                audit.add(trigger + " " + objectId);
                auditBefore.add(before);
                auditAfter.add(after);
            }
        };
    }

    private AnalyzerTestConsumption values(Long id, String testCode, long reagentId, InvestigationConsumptionUsageType type, Double quantity) {
        Amp reagent = new Amp();
        reagent.setId(reagentId);
        AnalyzerTestConsumption r = new AnalyzerTestConsumption();
        r.setId(id);
        r.setMachine(analyzer);
        r.setTestCode(testCode);
        r.setReagent(reagent);
        r.setUsageType(type);
        r.setQuantity(quantity);
        r.setUnit(new MeasurementUnit());
        return r;
    }

    private String refusal(AnalyzerTestConsumption r) {
        return assertThrows(AnalyzerTestConsumptionException.class, () -> service.add(r, user)).getMessage();
    }

    private String updateRefusal(AnalyzerTestConsumption loaded, AnalyzerTestConsumption r) {
        return assertThrows(AnalyzerTestConsumptionException.class, () -> service.update(loaded, r, user)).getMessage();
    }

    /**
     * The rule as a user sees it now, not linked to the stored rule.
     */
    private AnalyzerTestConsumption opened(Long id) {
        return AnalyzerTestConsumptionService.copyForEdit(stored.get(id.intValue() - 1));
    }

    @Test
    public void editAfterAnotherUserChangedTheRuleIsRefusedAndKeepsThatChange() {
        service.add(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        AnalyzerTestConsumption firstUser = opened(1L);
        AnalyzerTestConsumption secondUser = opened(1L);
        service.update(firstUser, values(1L, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 2.5), user);

        String message = updateRefusal(secondUser, values(1L, "GLU2", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0));

        assertTrue(message.contains("open the rule again"));
        assertEquals("GLU", stored.get(0).getTestCode());
        assertEquals(2.5, stored.get(0).getQuantity());
        assertEquals(2, audit.size());
    }

    @Test
    public void auditOfARuleForEachRunKeepsTheTestCodeEmptyAndNamesTheScope() {
        service.add(values(null, "", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        service.update(opened(1L), values(1L, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        Map<?, ?> created = (Map<?, ?>) auditAfter.get(0);
        assertNull(created.get("testCode"));
        assertEquals("Each run", created.get("scope"));
        assertEquals("Each run", ((Map<?, ?>) auditBefore.get(1)).get("scope"));
        assertNull(((Map<?, ?>) auditBefore.get(1)).get("testCode"));
        assertEquals("GLU", ((Map<?, ?>) auditAfter.get(1)).get("testCode"));
        assertEquals("Test code", ((Map<?, ?>) auditAfter.get(1)).get("scope"));
        // The JSON writer of the audit service leaves out null, so the scope must show it
        assertTrue(new com.google.gson.Gson().toJson(created).contains("\"scope\":\"Each run\""));
    }

    @Test
    public void theTextEachRunIsRefusedAsATestCode() {
        service.add(values(null, null, 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        for (String code : new String[]{"Each run", "each run", " EACH RUN "}) {
            String message = "\"Each run\" is not a test code. Keep the test code empty for a rule for each run";
            assertEquals(message, refusal(values(null, code, 6, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0)));
            assertEquals(message, updateRefusal(opened(1L), values(1L, code, 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0)));
        }
        assertEquals(1, audit.size());
        assertNull(stored.get(0).getTestCode());
        service.add(values(null, "Each run 2", 6, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        assertEquals(2, stored.size());
    }

    @Test
    public void aStoredRuleWithTheTextEachRunCanBeCorrected() {
        service.add(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        stored.get(0).setTestCode("Each run");
        service.update(opened(1L), values(1L, null, 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        assertEquals(2, audit.size());
        assertEquals("Each run", ((Map<?, ?>) auditBefore.get(1)).get("testCode"));
        assertNull(((Map<?, ?>) auditAfter.get(1)).get("testCode"));
    }

    @Test
    public void testCodesAreEqualExactlyWhenEqualsIgnoreCaseSaysSo() {
        assertTrue(AnalyzerTestConsumptionService.sameTestCode("GLU", "glu"));
        assertTrue(AnalyzerTestConsumptionService.sameTestCode("\u0130", "i"));
        assertFalse(AnalyzerTestConsumptionService.sameTestCode("\u00df", "SS"));
        assertEquals(AnalyzerTestConsumptionService.testCodeKey("GLU"), AnalyzerTestConsumptionService.testCodeKey(" glu "));
        assertEquals(AnalyzerTestConsumptionService.testCodeKey("\u0130"), AnalyzerTestConsumptionService.testCodeKey("i"));
        assertNotEquals(AnalyzerTestConsumptionService.testCodeKey("\u00df"), AnalyzerTestConsumptionService.testCodeKey("SS"));
        assertNull(AnalyzerTestConsumptionService.testCodeKey("  "));
    }

    @Test
    public void suggestedCodesThatDifferOnlyByEqualsIgnoreCaseShowOnce() {
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{"glu", "A"});
        rows.add(new Object[]{"GLU", "B"});
        rows.add(new Object[]{"\u00df", "C"});
        rows.add(new Object[]{"SS", "D"});
        Map<String, String> codes = AnalyzerTestConsumptionService.describeTestCodes(rows, new ArrayList<>());
        assertEquals(3, codes.size());
        assertTrue(codes.containsKey("glu"));
    }

    @Test
    public void suggestedTestCodesShowTheirSourceAndResultCodesComeFirst() {
        List<Object[]> resultCodes = List.of(new Object[]{"GLU-S", "Fasting Glucose"}, new Object[]{"glu-s", "Random Glucose"},
                new Object[]{" ", "Empty"}, new Object[]{"CREA", "Creatinine"});
        List<Object[]> analyzerTests = List.of(new Object[]{"CREA", "Creatinine test"}, new Object[]{"GLU", null});
        Map<String, String> codes = AnalyzerTestConsumptionService.describeTestCodes(resultCodes, analyzerTests);
        assertEquals(List.of("GLU-S", "CREA", "GLU"), new ArrayList<>(codes.keySet()));
        assertEquals("Result code: Fasting Glucose and 1 more", codes.get("GLU-S"));
        assertEquals("Result code: Creatinine; Analyzer Test: Creatinine test", codes.get("CREA"));
        assertEquals("Analyzer Test", codes.get("GLU"));
    }

    @Test
    public void emptyTestCodeIsSavedAsNull() {
        AnalyzerTestConsumption saved = service.add(values(null, "  ", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        assertNull(saved.getTestCode());
        assertEquals(user, saved.getCreater());
        assertNotNull(saved.getCreatedAt());
        assertEquals(List.of("Analyzer Reagent Rule Create 1"), audit);
    }

    @Test
    public void testCodeIsSavedWithoutSpacesAtTheEnds() {
        assertEquals("Glu", service.add(values(null, " Glu ", 5, InvestigationConsumptionUsageType.QC, 1.0), user).getTestCode());
    }

    @Test
    public void duplicateActiveRuleIsRefused() {
        service.add(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        service.add(values(null, null, 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);

        assertTrue(refusal(values(null, " glu", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 2.0)).contains("test code glu"));
        assertTrue(refusal(values(null, "", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 2.0)).contains("each run"));

        service.add(values(null, "GLU", 6, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        service.add(values(null, "GLU", 5, InvestigationConsumptionUsageType.QC, 1.0), user);
        service.add(values(null, "CREA", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        assertEquals(5, stored.size());
    }

    @Test
    public void editToTheSameKeyAsAnotherRuleIsRefusedAndChangesNothing() {
        service.add(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        service.add(values(null, "CREA", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        updateRefusal(opened(2L), values(2L, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 3.0));
        assertEquals("CREA", stored.get(1).getTestCode());
        assertEquals(1.0, stored.get(1).getQuantity());
    }

    @Test
    public void editChangesTheStoredRuleAndIsAudited() {
        service.add(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        service.update(opened(1L), values(1L, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 2.5), user);
        assertEquals(1, stored.size());
        assertEquals(2.5, stored.get(0).getQuantity());
        assertEquals("Analyzer Reagent Rule Update 1", audit.get(1));
        assertEquals(1.0, ((Map<?, ?>) auditBefore.get(1)).get("quantity"));

        service.update(opened(1L), values(1L, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 2.5), user);
        assertEquals(2, audit.size(), "a save with no change is not audited");
    }

    @Test
    public void retiredRuleCannotChangeAndDoesNotBlockANewRule() {
        service.add(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        AnalyzerTestConsumption openedBefore = opened(1L);
        service.retire(1L, user);
        assertTrue(stored.get(0).isRetired());
        assertEquals(user, stored.get(0).getRetirer());
        assertEquals("Analyzer Reagent Rule Retire 1", audit.get(1));

        assertThrows(AnalyzerTestConsumptionException.class, () -> service.retire(1L, user));
        assertTrue(updateRefusal(openedBefore, values(1L, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 2.0)).contains("deleted"));
        service.add(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 2.0), user);
        assertEquals(2, stored.size());
    }

    @Test
    public void missingValuesAreRefused() {
        assertEquals("Enter a quantity more than zero", refusal(values(null, "GLU", 5, InvestigationConsumptionUsageType.QC, 0.0)));
        assertEquals("Enter a quantity more than zero", refusal(values(null, "GLU", 5, InvestigationConsumptionUsageType.QC, null)));
        assertEquals("Select a usage type", refusal(values(null, "GLU", 5, null, 1.0)));
        AnalyzerTestConsumption noAnalyzer = values(null, "GLU", 5, InvestigationConsumptionUsageType.QC, 1.0);
        noAnalyzer.setMachine(null);
        assertEquals("Select an analyzer", refusal(noAnalyzer));
        assertTrue(stored.isEmpty());
        assertTrue(audit.isEmpty());
    }

    @Test
    public void negativeQuantityIsRefusedInAddAndEdit() {
        assertEquals("Enter a quantity more than zero", refusal(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, -5.0)));
        assertTrue(stored.isEmpty());

        service.add(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        assertEquals("Enter a quantity more than zero",
                updateRefusal(opened(1L), values(1L, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, -5.0)));
        assertEquals(1.0, stored.get(0).getQuantity());
    }

    @Test
    public void testCodeLongerThanTheColumnIsRefusedAndNotCut() {
        String longest = "G".repeat(255);
        assertEquals("The test code can have a maximum of 255 characters",
                refusal(values(null, longest + "G", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0)));
        assertTrue(stored.isEmpty());

        service.add(values(null, longest, 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0), user);
        assertEquals(longest, stored.get(0).getTestCode());
        assertEquals("The test code can have a maximum of 255 characters",
                updateRefusal(opened(1L), values(1L, longest + "G", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.0)));
    }

    @Test
    public void quantityWithMoreThanFourDecimalsIsRefusedAndNotCut() {
        assertEquals("The quantity can have a maximum of 4 decimal places",
                refusal(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.23456)));
        assertEquals("The quantity can have a maximum of 4 decimal places",
                refusal(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 0.00001)));
        assertTrue(stored.isEmpty());
        service.add(values(null, "GLU", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1.2345), user);
        service.add(values(null, "CREA", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 1500.0), user);
        service.add(values(null, "UREA", 5, InvestigationConsumptionUsageType.PATIENT_TEST, 0.0001), user);
        assertEquals(1.2345, stored.get(0).getQuantity());
    }

    /**
     * ITEM and REPORTITEM can be latin1. MySQL refuses to compare them with a
     * letter that latin1 does not have.
     */
    @Test
    public void suggestionQueryGetsOnlyLettersThatTheTablesCanHave() {
        List<Object> sent = new ArrayList<>();
        service.itemFacade = new ItemFacade() {
            @Override
            public List<?> findLightsByJpqlStrict(String jpql, Map<String, Object> p, TemporalType t, int max) {
                assertTrue(!jpql.contains("upper("), jpql);
                sent.add(p.get("q"));
                return new ArrayList<>();
            }
        };
        assertTrue(service.findTestCodes(1L, "\u0394GLU").isEmpty());
        assertTrue(service.findTestCodes(1L, "\u03bcALB").isEmpty());
        assertTrue(sent.isEmpty(), "sent: " + sent);

        service.findTestCodes(1L, " \u00b5ALB ");
        assertEquals(List.of("%\u00b5alb%", "%\u00b5alb%"), sent);
    }
}
