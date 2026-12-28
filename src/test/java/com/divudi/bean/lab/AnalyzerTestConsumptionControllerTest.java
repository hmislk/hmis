package com.divudi.bean.lab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.PagePrivilegeStubs;
import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.SessionController;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.AnalyzerTestConsumption;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.facade.AnalyzerTestConsumptionFacade;
import com.divudi.service.lab.AnalyzerTestConsumptionException;
import com.divudi.service.lab.AnalyzerTestConsumptionService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class AnalyzerTestConsumptionControllerTest {

    private final RecordingFacesContext ctx = new RecordingFacesContext();
    private final List<String> calls = new ArrayList<>();
    private final AnalyzerTestConsumptionController c = new AnalyzerTestConsumptionController();
    private final List<AnalyzerTestConsumption> listed = new ArrayList<>();
    private String savedTestCode;
    private String refusal;

    @BeforeEach
    public void setUp() {
        ctx.install();
        ctx.requestParameters.put("frmReagentRules:acTestCode_input", "");
        ctx.requestParameters.put("frmEditRule:acEditTestCode_input", "");
        c.sessionController = new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return new WebUser();
            }
        };
        c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("LabAdiministrator"));
        c.ruleFacade = new AnalyzerTestConsumptionFacade() {
            @Override
            public AnalyzerTestConsumption findWithoutCache(Object id) {
                calls.add("find");
                return rule();
            }
        };
        c.ruleService = new AnalyzerTestConsumptionService() {
            @Override
            public List<AnalyzerTestConsumption> findActiveRules(Long machineId) {
                calls.add("list");
                return new ArrayList<>(listed);
            }

            @Override
            public AnalyzerTestConsumption add(AnalyzerTestConsumption values, WebUser user) {
                calls.add("add");
                refuse();
                savedTestCode = values.getTestCode();
                return rule();
            }

            @Override
            public AnalyzerTestConsumption update(AnalyzerTestConsumption loaded, AnalyzerTestConsumption values, WebUser user) {
                calls.add("update");
                assertNotSame(loaded, values);
                refuse();
                savedTestCode = values.getTestCode();
                return values;
            }

            @Override
            public void retire(Long ruleId, WebUser user) {
                calls.add("retire");
                refuse();
            }

            @Override
            public Map<String, String> findTestCodes(Long machineId, String query) {
                calls.add("codes");
                return Collections.singletonMap("GLU", "Result code: Glucose");
            }
        };
    }

    @AfterEach
    public void tearDown() {
        ctx.uninstall();
    }

    private void refuse() {
        if (refusal != null) {
            throw new AnalyzerTestConsumptionException(refusal);
        }
    }

    private static AnalyzerTestConsumption rule() {
        Machine m = new Machine();
        m.setId(1L);
        AnalyzerTestConsumption r = new AnalyzerTestConsumption();
        r.setId(3L);
        r.setMachine(m);
        return r;
    }

    /**
     * Opens the edit popup. The script that shows the popup needs a real page, so
     * its failure in a test does not matter.
     */
    private void openEdit() {
        try {
            c.toEdit(rule());
        } catch (RuntimeException e) {
            assertTrue(c.getEditing() != null, "failed before the popup: " + e);
        }
        calls.clear();
    }

    @Test
    public void eachActionNeedsTheLabAdministrationPrivilege() {
        openEdit();
        c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("Lab", "LabSetUp"));
        assertFalse(c.isAuthorized());
        c.onAnalyzerChange();
        c.save();
        c.toEdit(rule());
        c.saveEdit();
        c.retire(rule());
        assertEquals(5, ctx.messages.size());
        assertTrue(c.completeTestCode("G").isEmpty());
        assertTrue(c.completeReagent("G").isEmpty());
        assertTrue(calls.isEmpty(), "called: " + calls);

        c.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("LabAdiministrator"));
        assertTrue(c.isAuthorized());
        c.onAnalyzerChange();
        c.save();
        c.retire(rule());
        assertEquals(List.of("list", "add", "list", "retire", "list"), calls);
    }

    @Test
    public void listIsLoadedAgainAfterARefusal() {
        openEdit();
        refusal = "This rule is not available. It was deleted.";
        c.saveEdit();
        c.retire(rule());
        c.save();
        assertEquals(List.of("update", "list", "retire", "list", "add", "list"), calls);
        assertEquals(List.of(refusal, refusal, refusal), ctx.messages);
        assertTrue(c.getEditing() != null, "the popup keeps the values that the user typed");
    }

    @Test
    public void suggestionShowsItsSource() {
        assertEquals(List.of("GLU"), c.completeTestCode("g"));
        assertEquals("Result code: Glucose", c.testCodeSource("GLU"));
    }

    /**
     * Text can enter the field without a key or paste event. Then the
     * autocomplete posts an empty value next to the visible text.
     */
    @Test
    public void visibleTestCodeIsSaved() {
        ctx.requestParameters.put("frmReagentRules:acTestCode_input", "GLU");
        c.save();
        assertEquals("GLU", savedTestCode);

        openEdit();
        ctx.requestParameters.put("frmEditRule:acEditTestCode_input", "CREA");
        saveEditWithoutAPage();
        assertEquals("CREA", savedTestCode);
    }

    @Test
    public void ruleForEachRunComesOnlyFromAnEmptyVisibleField() {
        c.getCurrent().setTestCode("OLD");
        c.save();
        assertEquals("", savedTestCode);

        calls.clear();
        ctx.requestParameters.clear();
        c.save();
        openEdit();
        c.saveEdit();
        assertFalse(calls.contains("add") || calls.contains("update"), "called: " + calls);
        assertEquals("The test code was not received. Open the page again.", ctx.messages.get(ctx.messages.size() - 1));
    }

    @Test
    public void newRuleIsTheFirstRowAfterSave() {
        for (long id : new long[]{1, 2, 3, 4}) {
            AnalyzerTestConsumption r = rule();
            r.setId(id);
            listed.add(r);
        }
        c.save();
        assertEquals(3L, c.getItems().get(0).getId());
        assertEquals(4, c.getItems().size());
    }

    /**
     * The script that closes the popup needs a real page, so its failure in a
     * test does not matter.
     */
    private void saveEditWithoutAPage() {
        try {
            c.saveEdit();
        } catch (RuntimeException e) {
            assertTrue(c.getEditing() == null, "failed before the popup: " + e);
        }
    }
}
