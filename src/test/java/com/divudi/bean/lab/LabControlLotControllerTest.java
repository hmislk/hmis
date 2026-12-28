package com.divudi.bean.lab;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.lab.LabControlMaterialType;
import com.divudi.core.data.lab.LabControlTargetStatus;
import com.divudi.core.entity.UserPreference;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.LabControlLot;
import com.divudi.core.entity.lab.LabControlMaterial;
import com.divudi.core.entity.lab.LabControlTarget;
import com.divudi.service.lab.LabControlException;
import com.divudi.service.lab.LabControlService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.primefaces.PrimeFaces;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The control pages (#27249): a row button acts on the record whose ID it posts,
 * and the lists load without the menu.
 */
public class LabControlLotControllerTest {

    private static final long DAY = 24 * 3600000L;

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final List<String> scripts = new ArrayList<>();
    private final List<String> calls = new ArrayList<>();
    private final List<String> retireStates = new ArrayList<>();
    private final List<DepartmentMachine> completedFor = new ArrayList<>();
    private final List<DepartmentMachine> offeredAnalyzers = new ArrayList<>();
    private final Map<Long, LabControlLot> lots = new HashMap<>();
    private final Map<Long, LabControlTarget> targets = new HashMap<>();
    private final DepartmentMachine analyzer = new DepartmentMachine();
    private String serviceState = "state 1";
    private Map<String, Object> parkedRequest = new HashMap<>();
    private int statusReads;
    private int targetQueries;
    private LabControlLotController controller;
    private LabControlMaterial material;

    private final LabControlService service = new LabControlService() {
        @Override
        public List<LabControlMaterial> findMaterials() {
            return Arrays.asList(material);
        }

        @Override
        public LabControlMaterial findMaterial(Long id) {
            return material.getId().equals(id) ? material : null;
        }

        @Override
        public List<LabControlLot> findLots() {
            return new ArrayList<>(lots.values());
        }

        @Override
        public long getExpiryWarningDays() {
            return 30;
        }

        @Override
        public LabControlLot findLot(Long id) {
            return lots.get(id);
        }

        @Override
        public boolean hasTargets(LabControlLot lot) {
            return false;
        }

        @Override
        public List<LabControlTarget> findTargets(LabControlLot lot) {
            targetQueries++;
            List<LabControlTarget> out = new ArrayList<>();
            for (LabControlTarget t : targets.values()) {
                if (t.getControlLot().equals(lot)) {
                    out.add(t);
                }
            }
            return out;
        }

        @Override
        public Map<Long, LabControlTargetStatus> findTargetStatuses(List<LabControlTarget> list) {
            statusReads++;
            return super.findTargetStatuses(list);
        }

        @Override
        public LabControlTarget findTarget(Long lotId, Long targetId) {
            LabControlTarget t = targets.get(targetId);
            return t != null && t.getControlLot().getId().equals(lotId) ? t : null;
        }

        @Override
        public List<String> findTestCodes(DepartmentMachine da, String query) {
            completedFor.add(da);
            return new ArrayList<>();
        }

        @Override
        public List<DepartmentMachine> findDepartmentAnalyzers() {
            return new ArrayList<>(offeredAnalyzers);
        }

        @Override
        public String stateOf(LabControlTarget t) {
            return serviceState;
        }

        @Override
        public String stateOf(LabControlLot l) {
            return serviceState;
        }

        @Override
        public String describeAfterRetire(LabControlTarget t, String pattern) {
            return "after " + t.getId();
        }

        @Override
        public LabControlLot saveLot(LabControlLot form, String openedState, WebUser user) {
            calls.add("saveLot " + form.getId() + " " + openedState);
            throw new LabControlException("refused");
        }

        @Override
        public void retireLot(Long id, String openedState, String reason, WebUser user) {
            retireStates.add(openedState);
            calls.add("retireLot " + id + " " + reason);
        }

        @Override
        public LabControlMaterial saveMaterial(LabControlMaterial form, String openedState, WebUser user) {
            calls.add("saveMaterial " + form.getId() + " " + form.getName());
            return form;
        }

        @Override
        public void retireMaterial(Long id, String openedState, String reason, WebUser user) {
            retireStates.add(openedState);
            calls.add("retireMaterial " + id + " " + reason);
        }

        @Override
        public String stateOf(LabControlMaterial m) {
            return serviceState;
        }

        @Override
        public LabControlTarget addTarget(LabControlTarget form, WebUser user) {
            calls.add("add");
            return form;
        }

        @Override
        public LabControlTarget changeTarget(Long id, String openedState, LabControlTarget form, WebUser user) {
            calls.add("change " + id + " " + openedState);
            return form;
        }

        @Override
        public void retireTarget(Long lotId, Long id, String openedState, String reason, WebUser user) {
            calls.add("retire " + lotId + " " + id + " " + openedState + " " + reason);
        }
    };

    @BeforeEach
    public void setUp() {
        faces.install();
        PrimeFaces.setCurrent(new PrimeFaces() {
            @Override
            public void executeScript(String statement) {
                scripts.add(statement);
            }
        });
        analyzer.setId(7L);
        material = new LabControlMaterial();
        material.setId(1L);
        material.setMaterialType(LabControlMaterialType.CONTROL);
        addLot(10L, new Date(System.currentTimeMillis() - 3 * DAY));
        addLot(20L, new Date(System.currentTimeMillis() + 5 * DAY));
        addTarget(101L, 10L, -DAY);
        addTarget(102L, 10L, 2 * DAY);
        addTarget(201L, 20L, -DAY);
        controller = newSession();
    }

    @AfterEach
    public void tearDown() {
        PrimeFaces.setCurrent(null);
        faces.uninstall();
    }

    private LabControlLotController newSession() {
        LabControlLotController c = new LabControlLotController();
        c.labControlService = service;
        c.webUserController = new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return true;
            }
        };
        c.sessionController = new SessionController() {
            @Override
            public UserPreference getApplicationPreference() {
                return new UserPreference();
            }

            @Override
            public WebUser getLoggedUser() {
                return new WebUser();
            }
        };
        return c;
    }

    private void addLot(Long id, Date expiry) {
        LabControlLot l = new LabControlLot();
        l.setId(id);
        l.setMaterial(material);
        l.setExpiryDate(expiry);
        l.setActive(true);
        lots.put(id, l);
    }

    private void addTarget(Long id, Long lotId, long startsIn) {
        LabControlTarget t = new LabControlTarget();
        t.setId(id);
        t.setControlLot(lots.get(lotId));
        t.setDepartmentAnalyzer(analyzer);
        t.setTestCode("GLU");
        t.setTargetMean((double) id);
        t.setFromDate(new Date(System.currentTimeMillis() + startsIn));
        targets.put(id, t);
    }

    /**
     * The next click. It can be in another tab of the same session.
     */
    private void newRequest() {
        assertFalse(faces.requestMap.containsValue(null), "a servlet request does not keep a null value");
        faces.requestMap.clear();
        faces.requestParameters.clear();
        faces.messages.clear();
    }

    /**
     * Parks the present request and goes on with the other one. Two requests of
     * one session can run at the same time.
     */
    private void switchRequest() {
        Map<String, Object> present = new HashMap<>(faces.requestMap);
        faces.requestMap.clear();
        faces.requestMap.putAll(parkedRequest);
        parkedRequest = present;
    }

    private void post(Long lotId, Long targetId) {
        faces.requestParameters.clear();
        faces.requestParameters.put("lotId", String.valueOf(lotId));
        if (targetId != null) {
            faces.requestParameters.put("targetId", String.valueOf(targetId));
        }
    }

    @Test
    public void aNewSessionLoadsTheLotsAndTheExpiryCounts() {
        assertEquals(1, newSession().getExpiredCount());
        assertEquals(1, newSession().getNearExpiryCount());
        assertEquals(2, newSession().getLots().size());
    }

    @Test
    public void aNewSessionLoadsTheMaterials() {
        LabControlMaterialController c = new LabControlMaterialController();
        c.labControlService = service;
        assertEquals(1, c.getItems().size());
    }

    @Test
    public void theRetireWindowOpensForThePostedTarget() {
        post(10L, null);
        controller.openTargets();
        post(10L, 102L);
        controller.prepareRetireTarget();
        assertEquals(102L, controller.getRetiringTarget().getId());
        assertEquals(10L, controller.getRetireLot().getId());
        assertEquals("after 102", controller.getRetireText());
        controller.setRetireKey(controller.getRetireKey());
        controller.setRetireReason("Wrong");
        controller.retire();
        assertEquals(Arrays.asList("retire 10 102 state 1 Wrong"), calls);
    }

    @Test
    public void refusesATargetWhenAnotherTabOpenedADifferentLot() {
        post(10L, null);
        controller.openTargets();
        post(20L, null);
        controller.openTargets();

        // The first tab still shows lot 10.
        scripts.clear();
        post(10L, 101L);
        controller.prepareRetireTarget();
        controller.prepareChangeTarget();
        post(10L, null);
        controller.prepareAddTarget();
        assertNull(controller.getRetiringTarget());
        assertNull(controller.getDraftTarget());
        assertTrue(scripts.isEmpty(), "no window opens");
        assertEquals(3, faces.messages.size());
        assertTrue(faces.messages.get(0).startsWith("Another record was opened"));

        // A target that is not of the posted lot
        post(20L, 101L);
        controller.prepareRetireTarget();
        assertNull(controller.getRetiringTarget());
        assertTrue(scripts.isEmpty());
    }

    @Test
    public void tellsTheUserWhenAnotherTabClosedTheLot() {
        post(10L, null);
        controller.openTargets();
        controller.navigateToControlLots();
        post(10L, 101L);
        controller.prepareRetireTarget();
        assertNull(controller.getRetiringTarget());
        assertTrue(faces.messages.get(0).startsWith("Another record was opened"));
    }

    @Test
    public void aChangeOfAPlannedTargetShowsItsStart() {
        post(10L, null);
        controller.openTargets();
        post(10L, 102L);
        controller.prepareChangeTarget();
        assertTrue(controller.isDraftTargetChangePlanned());
        assertEquals(targets.get(102L).getFromDate(), controller.getDraftTarget().getFromDate());

        post(10L, 101L);
        controller.prepareChangeTarget();
        assertTrue(controller.isDraftTargetChange());
        assertFalse(controller.isDraftTargetChangePlanned());
        assertNull(controller.getDraftTarget().getFromDate());

        controller.setTargetKey(controller.getTargetKey());
        controller.saveTarget();
        assertEquals(Arrays.asList("change 101 state 1"), calls);
    }

    @Test
    public void aWindowOfAnEarlierStateCannotSave() {
        post(10L, null);
        controller.prepareEditLot();
        String firstTab = controller.getLotKey();

        // A different user changes the lot, then a second tab opens it.
        serviceState = "state 2";
        controller.prepareEditLot();
        String secondTab = controller.getLotKey();

        controller.setLotKey(firstTab);
        controller.saveLot();
        assertTrue(calls.isEmpty());
        assertNotNull(controller.getLotError());

        newRequest();
        controller.setLotKey(secondTab);
        controller.saveLot();
        assertEquals(Arrays.asList("saveLot 10 state 2"), calls);
        assertEquals("refused", controller.getLotError());
    }

    @Test
    public void aReloadShowsAPlannedTargetThatStarted() {
        post(10L, null);
        controller.openTargets();
        newRequest();
        assertEquals(LabControlTargetStatus.IN_FORCE, controller.getTargetStatus(targets.get(101L)));
        assertEquals(LabControlTargetStatus.PLANNED, controller.getTargetStatus(targets.get(102L)));
        assertEquals(2, controller.getTargets().size());

        // The planned target starts, and nobody clicks a button that reads the list again.
        targets.get(102L).setFromDate(new Date(System.currentTimeMillis() - 1000));
        newRequest();
        int queries = targetQueries;
        statusReads = 0;
        assertEquals(Arrays.asList(targets.get(102L)), controller.getTargets());
        assertEquals(LabControlTargetStatus.IN_FORCE, controller.getTargetStatus(targets.get(102L)));
        controller.setShowTargetHistory(true);
        assertEquals(2, controller.getTargets().size());
        assertEquals(LabControlTargetStatus.REPLACED, controller.getTargetStatus(targets.get(101L)));
        assertFalse(controller.isChangeable(targets.get(101L)));
        assertEquals(1, statusReads, "one time for each request");
        assertEquals(queries, targetQueries, "no query");
    }

    @Test
    public void aReloadCountsTheExpiredLotsOfToday() {
        assertEquals(1, controller.getExpiredCount());
        assertEquals(1, controller.getNearExpiryCount());
        lots.get(20L).setExpiryDate(new Date(System.currentTimeMillis() - 3 * DAY));
        newRequest();
        assertEquals(2, controller.getExpiredCount());
        assertEquals(0, controller.getNearExpiryCount());
        lots.get(20L).setActive(false);
        newRequest();
        assertEquals(1, controller.getExpiredCount());
    }

    // An old tab posts its key and its values, and is refused. The page then shows it no
    // record and no key of the newer tab, or a second click could save the old values to
    // the wrong record. The next click is in the newer tab, and finds its record untouched.
    @Test
    public void aRefusedLotSaveLeavesTheLotOfTheNewerTab() {
        post(10L, null);
        controller.prepareEditLot();
        String oldTab = controller.getLotKey();
        newRequest();
        post(20L, null);
        controller.prepareEditLot();
        String newerTab = controller.getLotKey();

        newRequest();
        controller.setLotKey(oldTab);
        controller.getDraftLot().setLotNumber("typed in the old tab");
        controller.saveLot();
        assertNotNull(controller.getLotError());
        assertNull(controller.getDraftLot());
        assertEquals("none", controller.getLotKey());

        // The old tab clicks Save again.
        newRequest();
        controller.setLotKey("none");
        controller.saveLot();
        assertTrue(calls.isEmpty());

        newRequest();
        assertEquals(20L, controller.getDraftLot().getId());
        assertNull(controller.getDraftLot().getLotNumber());
        controller.setLotKey(newerTab);
        controller.saveLot();
        assertEquals(Arrays.asList("saveLot 20 state 1"), calls);
    }

    @Test
    public void aRefusedTargetSaveLeavesTheTargetOfTheNewerTab() {
        post(10L, null);
        controller.openTargets();
        controller.prepareAddTarget();
        String oldTab = controller.getTargetKey();
        newRequest();
        post(10L, 101L);
        controller.prepareChangeTarget();
        String newerTab = controller.getTargetKey();

        newRequest();
        controller.setTargetKey(oldTab);
        controller.getDraftTarget().setTargetMean(9.0);
        controller.saveTarget();
        assertNotNull(controller.getTargetError());
        assertNull(controller.getDraftTarget());
        assertEquals("none", controller.getTargetKey());
        assertTrue(calls.isEmpty());

        newRequest();
        assertEquals(101.0, controller.getDraftTarget().getTargetMean());
        controller.setTargetKey(newerTab);
        controller.saveTarget();
        assertEquals(Arrays.asList("change 101 state 1"), calls);
    }

    @Test
    public void aRefusedRetireLeavesTheRetireWindowOfTheNewerTab() {
        post(10L, null);
        controller.openTargets();
        controller.prepareRetireLot();
        String oldTab = controller.getRetireKey();
        newRequest();
        post(10L, 101L);
        controller.prepareRetireTarget();
        String newerTab = controller.getRetireKey();

        newRequest();
        controller.setRetireKey(oldTab);
        controller.setRetireReason("typed in the old tab");
        controller.retire();
        assertNotNull(controller.getRetireError());
        assertNull(controller.getRetireLot());
        assertNull(controller.getRetiringTarget());
        assertNull(controller.getRetireText());
        assertEquals("none", controller.getRetireKey());
        assertTrue(calls.isEmpty());

        // The old tab shows a different lot now, so its row button is refused too.
        newRequest();
        post(20L, 201L);
        controller.prepareRetireTarget();
        assertNull(controller.getRetiringTarget());
        newRequest();
        post(99L, null);
        controller.prepareRetireLot();
        assertNull(controller.getRetireLot());

        newRequest();
        assertNull(controller.getRetireReason());
        controller.setRetireKey(newerTab);
        controller.setRetireReason("Wrong");
        controller.retire();
        assertEquals(Arrays.asList("retire 10 101 state 1 Wrong"), calls);
    }

    @Test
    public void aRefusedLotRetireLeavesTheLotOfTheNewerTab() {
        post(10L, null);
        controller.prepareRetireLot();
        String oldTab = controller.getRetireKey();
        newRequest();
        post(20L, null);
        controller.prepareRetireLot();
        String newerTab = controller.getRetireKey();

        newRequest();
        controller.setRetireKey(oldTab);
        controller.retire();
        assertTrue(calls.isEmpty());

        newRequest();
        controller.setRetireKey(newerTab);
        controller.setRetireReason("Finished");
        controller.retire();
        assertEquals(Arrays.asList("retireLot 20 Finished"), calls);
    }

    @Test
    public void aRefusedMaterialSaveOrRetireLeavesTheMaterialOfTheNewerTab() {
        LabControlMaterialController c = new LabControlMaterialController();
        c.labControlService = service;
        c.webUserController = controller.webUserController;
        c.sessionController = controller.sessionController;
        material.setName("Serum");
        c.prepareAdd();
        String oldTab = c.getDraftKey();
        newRequest();
        faces.requestParameters.put("recordId", "1");
        c.prepareEdit();
        c.prepareRetire();
        String newerTab = c.getDraftKey();
        String newerRetire = c.getRetireKey();

        newRequest();
        c.setDraftKey(oldTab);
        c.getDraft().setName("typed in the old tab");
        c.save();
        assertNotNull(c.getDraftError());
        assertNull(c.getDraft());
        assertEquals("none", c.getDraftKey());
        c.setRetireKey("2");
        c.setRetireReason("typed in the old tab");
        c.retire();
        assertNotNull(c.getRetireError());
        assertNull(c.getRetiring());
        assertEquals("none", c.getRetireKey());
        assertTrue(calls.isEmpty());

        newRequest();
        c.setDraftKey(newerTab);
        c.save();
        assertNull(c.getRetireReason());
        c.setRetireKey(newerRetire);
        c.setRetireReason("Wrong");
        c.retire();
        assertEquals(Arrays.asList("saveMaterial 1 Serum", "retireMaterial 1 Wrong"), calls);
    }

    // Save in two tabs at the same moment: the steps of the two requests are mixed.

    @Test
    public void twoLotSavesAtTheSameMomentDoNotMix() {
        post(10L, null);
        controller.prepareEditLot();
        String oldTab = controller.getLotKey();
        newRequest();
        post(20L, null);
        controller.prepareEditLot();
        String newerTab = controller.getLotKey();
        newRequest();

        controller.setLotKey(oldTab);
        controller.getDraftLot().setLotNumber("old");
        switchRequest();
        controller.setLotKey(newerTab);
        controller.getDraftLot().setLotNumber("newer");
        switchRequest();
        controller.saveLot();
        assertTrue(calls.isEmpty(), "the old tab must not save the lot of the newer tab");
        assertTrue(controller.getLotError().startsWith("Another record"));
        switchRequest();
        assertNull(controller.getLotError(), "the message is for the old tab");
        assertEquals("newer", controller.getDraftLot().getLotNumber());
        controller.saveLot();
        assertEquals(Arrays.asList("saveLot 20 state 1"), calls);
        assertEquals("refused", controller.getLotError());
        switchRequest();
        assertTrue(controller.getLotError().startsWith("Another record"));
    }

    @Test
    public void twoTargetSavesAtTheSameMomentDoNotMix() {
        post(10L, null);
        controller.openTargets();
        controller.prepareAddTarget();
        String oldTab = controller.getTargetKey();
        newRequest();
        post(10L, 101L);
        controller.prepareChangeTarget();
        String newerTab = controller.getTargetKey();
        newRequest();

        controller.setTargetKey(oldTab);
        switchRequest();
        controller.setTargetKey(newerTab);
        switchRequest();
        controller.saveTarget();
        assertTrue(calls.isEmpty());
        assertNotNull(controller.getTargetError());
        switchRequest();
        assertNull(controller.getTargetError());
        controller.saveTarget();
        assertEquals(Arrays.asList("change 101 state 1"), calls);
        assertNull(controller.getDraftTarget());
    }

    @Test
    public void aSaveKeepsItsRecordWhenAnotherTabSavesOrOpensOne() {
        post(10L, null);
        controller.openTargets();
        controller.prepareAddTarget();
        String key = controller.getTargetKey();
        newRequest();

        // A second click in the same window saves while this one stores its values.
        controller.setTargetKey(key);
        switchRequest();
        controller.setTargetKey(key);
        controller.saveTarget();
        switchRequest();
        assertNotNull(controller.getDraftTarget());

        // A different tab opens a change while this one stores its values.
        newRequest();
        post(10L, null);
        controller.prepareAddTarget();
        key = controller.getTargetKey();
        newRequest();
        calls.clear();
        controller.setTargetKey(key);
        switchRequest();
        faces.requestMap.clear();
        post(10L, 101L);
        controller.prepareChangeTarget();
        String newerTab = controller.getTargetKey();
        switchRequest();
        controller.getDraftTarget().setTargetMean(9.0);
        assertFalse(controller.isDraftTargetChange());
        controller.saveTarget();
        assertEquals(Arrays.asList("add"), calls);

        newRequest();
        assertEquals(newerTab, controller.getTargetKey());
        assertEquals(101.0, controller.getDraftTarget().getTargetMean());
    }

    @Test
    public void twoTabsThatAddOrOpenTheSameRecordDoNotShareIt() {
        controller.prepareAddLot();
        String oldTab = controller.getLotKey();
        controller.prepareAddLot();
        String newerTab = controller.getLotKey();
        assertNotEquals(oldTab, newerTab);
        newRequest();
        controller.setLotKey(newerTab);
        controller.getDraftLot().setLotNumber("newer");
        switchRequest();
        controller.setLotKey(oldTab);
        controller.getDraftLot().setLotNumber("old");
        controller.saveLot();
        assertTrue(calls.isEmpty());
        switchRequest();
        assertEquals("newer", controller.getDraftLot().getLotNumber());
        controller.saveLot();
        assertEquals(Arrays.asList("saveLot null null"), calls);

        newRequest();
        post(10L, null);
        controller.prepareEditLot();
        oldTab = controller.getLotKey();
        controller.prepareEditLot();
        assertNotEquals(oldTab, controller.getLotKey());
    }

    // JSF reads the record before the window posts its key: it decodes and validates the
    // fields first. The save of the other tab can end between two of these reads.

    @Test
    public void aRequestReadsOneRecordFromItsFirstRead() {
        controller.prepareAddLot();
        post(10L, null);
        controller.openTargets();
        controller.prepareAddTarget();
        controller.prepareRetireLot();
        String oldLot = controller.getLotKey();
        String oldTarget = controller.getTargetKey();
        String oldRetire = controller.getRetireKey();
        newRequest();
        post(10L, null);
        controller.prepareAddLot();
        controller.prepareAddTarget();
        controller.prepareRetireLot();
        String newerTarget = controller.getTargetKey();
        String newerRetire = controller.getRetireKey();
        newRequest();

        // The old tab decodes, then the newer tab saves or retires.
        assertNotNull(controller.getDraftLot());
        assertNotNull(controller.getDraftTarget());
        assertNotNull(controller.getRetireLot());
        switchRequest();
        controller.setTargetKey(newerTarget);
        controller.saveTarget();
        controller.setRetireKey(newerRetire);
        controller.retire();
        controller.navigateToControlLots();
        calls.clear();
        switchRequest();
        assertNotNull(controller.getDraftLot());
        assertNotNull(controller.getDraftTarget());
        assertNotNull(controller.getRetireLot());

        // Then the old tab posts its keys and gets the normal message.
        controller.setLotKey(oldLot);
        controller.setTargetKey(oldTarget);
        controller.setRetireKey(oldRetire);
        controller.saveLot();
        controller.saveTarget();
        controller.retire();
        assertTrue(calls.isEmpty());
        assertTrue(controller.getLotError().startsWith("Another record"));
        assertTrue(controller.getTargetError().startsWith("Another record"));
        assertTrue(controller.getRetireError().startsWith("Another record"));
        assertNull(controller.getDraftLot());
        assertNull(controller.getDraftTarget());
        assertNull(controller.getRetireLot());
    }

    @Test
    public void aMaterialRequestReadsOneRecordFromItsFirstRead() {
        LabControlMaterialController c = new LabControlMaterialController();
        c.labControlService = service;
        c.webUserController = controller.webUserController;
        c.sessionController = controller.sessionController;
        faces.requestParameters.put("recordId", "1");
        c.prepareEdit();
        c.prepareRetire();
        String oldTab = c.getDraftKey();
        String oldRetire = c.getRetireKey();
        c.prepareEdit();
        c.prepareRetire();
        String newerTab = c.getDraftKey();
        String newerRetire = c.getRetireKey();
        assertNotEquals(oldTab, newerTab);
        assertNotEquals(oldRetire, newerRetire);
        newRequest();

        assertNotNull(c.getDraft());
        assertNotNull(c.getRetiring());
        switchRequest();
        c.setDraftKey(newerTab);
        c.save();
        c.setRetireKey(newerRetire);
        c.retire();
        assertEquals(2, calls.size());
        switchRequest();
        assertNotNull(c.getDraft());
        assertNotNull(c.getRetiring());
        c.setDraftKey(oldTab);
        c.setRetireKey(oldRetire);
        c.save();
        c.retire();
        assertEquals(2, calls.size());
        assertTrue(c.getDraftError().startsWith("Another record"));
        assertEquals(c.getDraftError(), c.getRetireError());
    }

    @Test
    public void twoRetiresAtTheSameMomentDoNotMix() {
        post(10L, null);
        controller.prepareRetireLot();
        String oldTab = controller.getRetireKey();
        newRequest();
        post(20L, null);
        controller.prepareRetireLot();
        String newerTab = controller.getRetireKey();
        newRequest();

        controller.setRetireKey(oldTab);
        controller.setRetireReason("old");
        switchRequest();
        controller.setRetireKey(newerTab);
        controller.setRetireReason("newer");
        switchRequest();
        controller.retire();
        assertTrue(calls.isEmpty());
        assertNotNull(controller.getRetireError());
        switchRequest();
        assertNull(controller.getRetireError());
        controller.retire();
        assertEquals(Arrays.asList("retireLot 20 newer"), calls);
    }

    @Test
    public void twoMaterialSavesOrRetiresAtTheSameMomentDoNotMix() {
        LabControlMaterialController c = new LabControlMaterialController();
        c.labControlService = service;
        c.webUserController = controller.webUserController;
        c.sessionController = controller.sessionController;
        material.setName("Serum");
        c.prepareAdd();
        String oldTab = c.getDraftKey();
        newRequest();
        faces.requestParameters.put("recordId", "1");
        c.prepareEdit();
        c.prepareRetire();
        String newerTab = c.getDraftKey();
        String newerRetire = c.getRetireKey();
        newRequest();

        c.setDraftKey(oldTab);
        c.setRetireKey("2");
        c.setRetireReason("old");
        switchRequest();
        c.setDraftKey(newerTab);
        c.setRetireKey(newerRetire);
        c.setRetireReason("newer");
        switchRequest();
        c.save();
        c.retire();
        assertTrue(calls.isEmpty());
        assertNotNull(c.getDraftError());
        assertNotNull(c.getRetireError());
        switchRequest();
        assertNull(c.getDraftError());
        assertNull(c.getRetireError());
        c.save();
        c.retire();
        assertEquals(Arrays.asList("saveMaterial 1 Serum", "retireMaterial 1 newer"), calls);
    }

    // The posted key decides the first read of a request (#27249)

    @Test
    public void aRenderAfterAValidationErrorDoesNotFollowTheNewerTab() {
        post(10L, null);
        controller.openTargets();
        controller.prepareAddLot();
        controller.prepareAddTarget();
        controller.prepareRetireLot();
        String oldLot = controller.getLotKey();
        String oldTarget = controller.getTargetKey();
        String oldRetire = controller.getRetireKey();
        newRequest();
        // The newer tab opens a change of a planned target, and the retire of a lot.
        post(10L, 102L);
        controller.prepareChangeTarget();
        post(20L, null);
        controller.prepareAddLot();
        controller.prepareRetireLot();
        LabControlLot newerLot = controller.getDraftLot();
        assertTrue(controller.isDraftTargetChange());
        assertTrue(controller.isDraftTargetChangePlanned());
        String newerLotKey = controller.getLotKey();
        newRequest();

        // The old tab fails validation: no key is set, and the first read is the render.
        faces.requestParameters.put("frmLotDialog:hidLotKey", oldLot);
        faces.requestParameters.put("frmTargetDialog:hidTargetKey", oldTarget);
        faces.requestParameters.put("frmRetireDialog:hidRetireKey", oldRetire);
        assertNotNull(controller.getDraftLot());
        assertNotSame(newerLot, controller.getDraftLot());
        assertNotNull(controller.getDraftTarget());
        assertFalse(controller.isDraftTargetChange());
        assertFalse(controller.isDraftTargetChangePlanned());
        assertNull(controller.getRetireLot());
        assertNull(controller.getRetiringTarget());

        // A request with the key of the open window reads that window.
        newRequest();
        faces.requestParameters.put("frmLotDialog:hidLotKey", newerLotKey);
        assertSame(newerLot, controller.getDraftLot());
    }

    @Test
    public void aMaterialRenderAfterAValidationErrorDoesNotFollowTheNewerTab() {
        LabControlMaterialController c = new LabControlMaterialController();
        c.labControlService = service;
        c.webUserController = controller.webUserController;
        c.sessionController = controller.sessionController;
        faces.requestParameters.put("recordId", "1");
        c.prepareEdit();
        c.prepareRetire();
        String oldTab = c.getDraftKey();
        String oldRetire = c.getRetireKey();
        c.prepareEdit();
        c.prepareRetire();
        LabControlMaterial newer = c.getDraft();
        newRequest();
        faces.requestParameters.put("frmMaterialDialog:hidMaterialKey", oldTab);
        faces.requestParameters.put("frmRetireDialog:hidRetireKey", oldRetire);
        assertNotNull(c.getDraft());
        assertNotSame(newer, c.getDraft());
        assertNull(c.getRetiring());
    }

    /**
     * The autocomplete runs its method when the request values are read, before
     * JSF writes the posted values into the window. So only the request
     * parameters are set here.
     */
    private List<DepartmentMachine> completeWithPosted(String key, String postedAnalyzer) {
        completedFor.clear();
        faces.requestParameters.put("frmTargetDialog:hidTargetKey", key);
        if (postedAnalyzer != null) {
            faces.requestParameters.put("frmTargetDialog:cmbAnalyzer_input", postedAnalyzer);
        }
        controller.completeTestCodes("g");
        return new ArrayList<>(completedFor);
    }

    private DepartmentMachine offeredAnalyzer(long id) {
        DepartmentMachine da = new DepartmentMachine();
        da.setId(id);
        offeredAnalyzers.add(da);
        return da;
    }

    @Test
    public void theCompletionOfAnOldTabUsesTheAnalyzerThatItPosts() {
        DepartmentMachine a = offeredAnalyzer(7L);
        DepartmentMachine b = offeredAnalyzer(8L);
        post(10L, null);
        controller.openTargets();
        controller.prepareAddTarget();
        String oldTab = controller.getTargetKey();
        newRequest();
        post(10L, null);
        controller.prepareAddTarget();
        controller.getDraftTarget().setDepartmentAnalyzer(b);
        newRequest();

        assertEquals(Arrays.asList(a), completeWithPosted(oldTab, "7"));
        // An analyzer that the page did not offer, or no analyzer selected
        assertEquals(Arrays.asList((DepartmentMachine) null), completeWithPosted(oldTab, "99"));
        assertEquals(Arrays.asList((DepartmentMachine) null), completeWithPosted(oldTab, ""));
        assertEquals(Arrays.asList((DepartmentMachine) null), completeWithPosted(oldTab, "abc"));
    }

    @Test
    public void theCompletionOfTheOpenWindowUsesTheDraftWhenNothingIsPosted() {
        DepartmentMachine a = offeredAnalyzer(7L);
        post(10L, null);
        controller.openTargets();
        controller.prepareAddTarget();
        controller.getDraftTarget().setDepartmentAnalyzer(a);
        String openKey = controller.getTargetKey();
        newRequest();
        faces.requestParameters.put("frmTargetDialog:hidTargetKey", openKey);
        controller.completeTestCodes("g");
        assertEquals(Arrays.asList(a), completedFor);
    }

    @Test
    public void aRetireGivesTheStateOfTheRecordWhenItWasOpened() {
        post(20L, null);
        serviceState = "state when opened";
        controller.prepareRetireLot();
        String key = controller.getRetireKey();
        newRequest();
        serviceState = "state later";
        controller.setRetireKey(key);
        controller.setRetireReason("Finished");
        controller.retire();
        assertEquals(Arrays.asList("state when opened"), retireStates);
    }

    @Test
    public void aMaterialRetireGivesTheStateOfTheRecordWhenItWasOpened() {
        LabControlMaterialController c = new LabControlMaterialController();
        c.labControlService = service;
        c.webUserController = controller.webUserController;
        c.sessionController = controller.sessionController;
        faces.requestParameters.put("recordId", "1");
        serviceState = "state when opened";
        c.prepareRetire();
        String key = c.getRetireKey();
        newRequest();
        serviceState = "state later";
        c.setRetireKey(key);
        c.setRetireReason("Not used");
        c.retire();
        assertEquals(Arrays.asList("state when opened"), retireStates);
    }
}
