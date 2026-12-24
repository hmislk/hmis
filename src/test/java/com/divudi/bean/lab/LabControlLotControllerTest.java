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
    private final Map<Long, LabControlLot> lots = new HashMap<>();
    private final Map<Long, LabControlTarget> targets = new HashMap<>();
    private String serviceState = "state 1";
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
            Map<Long, LabControlTargetStatus> out = new HashMap<>();
            for (LabControlTarget t : list) {
                out.put(t.getId(), isPlanned(t) ? LabControlTargetStatus.PLANNED : LabControlTargetStatus.IN_FORCE);
            }
            return out;
        }

        @Override
        public LabControlTarget findTarget(Long lotId, Long targetId) {
            LabControlTarget t = targets.get(targetId);
            return t != null && t.getControlLot().getId().equals(lotId) ? t : null;
        }

        @Override
        public List<DepartmentMachine> findDepartmentAnalyzers() {
            return new ArrayList<>();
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
        t.setTestCode("GLU");
        t.setTargetMean((double) id);
        t.setFromDate(new Date(System.currentTimeMillis() + startsIn));
        targets.put(id, t);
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

        controller.prepareEditLot();
        controller.setLotKey(secondTab);
        controller.saveLot();
        assertEquals(Arrays.asList("saveLot 10 state 2"), calls);
        assertEquals("refused", controller.getLotError());
    }
}
