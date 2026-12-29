package com.divudi.service.lab;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.lab.LabControlExpiryStatus;
import com.divudi.core.data.lab.LabControlMaterialType;
import com.divudi.core.data.lab.LabControlTargetSource;
import com.divudi.core.data.lab.LabControlTargetStatus;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.LabControlLot;
import com.divudi.core.entity.lab.LabControlMaterial;
import com.divudi.core.entity.lab.LabControlTarget;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.facade.DepartmentMachineFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.LabControlLotFacade;
import com.divudi.core.facade.LabControlMaterialFacade;
import com.divudi.core.facade.LabControlTargetFacade;
import com.divudi.service.AuditService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Control lots and targets (#27249): the sample number rules, the expiry
 * warning, and the target in force at a time. Lists stand in for the database.
 */
public class LabControlServiceTest {

    private static final long HOUR = 3600000L;
    private static final long DAY = 24 * HOUR;

    private final List<LabControlMaterial> materials = new ArrayList<>();
    private final List<LabControlLot> lots = new ArrayList<>();
    private final List<LabControlTarget> targets = new ArrayList<>();
    private final Set<Long> patientSampleNumbers = new HashSet<>();
    private final List<String> audits = new ArrayList<>();
    private long nextId = 1;
    private boolean locked;

    private LabControlService service;
    private WebUser user;
    private DepartmentMachine analyzerA;
    private DepartmentMachine analyzerB;
    private LabControlMaterial material;

    @BeforeEach
    public void setUp() {
        user = new WebUser();
        user.setId(1L);
        analyzerA = analyzer(101L);
        analyzerB = analyzer(102L);
        service = new LabControlService() {
            @Override
            boolean isPatientSampleNumber(Long number) {
                return patientSampleNumbers.contains(number);
            }
        };
        service.materialFacade = new LabControlMaterialFacade() {
            @Override
            public void lockFirst() {
                locked = true;
            }

            @Override
            public LabControlMaterial findWithLock(Object id) {
                assertTrue(locked, "the common row must be locked first");
                return materials.stream().filter(m -> m.getId().equals(id)).findFirst().orElse(null);
            }

            @Override
            public List<LabControlMaterial> findByJpql(String jpql, Map<String, Object> p, TemporalType tt) {
                return materials.stream().filter(m -> !m.isRetired()).collect(Collectors.toList());
            }

            @Override
            public void createAndFlush(LabControlMaterial m) {
                m.setId(nextId++);
                materials.add(m);
            }

            @Override
            public void editAndFlush(LabControlMaterial m) {
            }
        };
        service.lotFacade = new LabControlLotFacade() {
            @Override
            public LabControlLot findWithLock(Object id) {
                assertTrue(locked, "the common row must be locked first");
                return lots.stream().filter(l -> l.getId().equals(id)).findFirst().orElse(null);
            }

            @Override
            public List<LabControlLot> findByJpql(String jpql, Map<String, Object> p, TemporalType tt) {
                return lots.stream()
                        .filter(l -> !l.isRetired())
                        .filter(l -> !p.containsKey("act") || l.isActive())
                        .filter(l -> !p.containsKey("num") || (l.getRegisteredSampleNumber() != null
                        && l.getRegisteredSampleNumber().toLowerCase().equals(p.get("num"))))
                        .filter(l -> !p.containsKey("matId") || l.getMaterial().getId().equals(p.get("matId")))
                        .collect(Collectors.toList());
            }

            @Override
            public void createAndFlush(LabControlLot l) {
                l.setId(nextId++);
                lots.add(l);
            }

            @Override
            public void editAndFlush(LabControlLot l) {
            }
        };
        service.targetFacade = new LabControlTargetFacade() {
            @Override
            public LabControlTarget findWithLock(Object id) {
                assertTrue(locked, "the common row must be locked first");
                return targets.stream().filter(t -> t.getId().equals(id)).findFirst().orElse(null);
            }

            @Override
            public List<LabControlTarget> findByJpql(String jpql, Map<String, Object> p, TemporalType tt) {
                return findByJpqlWithoutCache(jpql, p, tt);
            }

            @Override
            public long findLongByJpqlStrict(String jpql, Map<String, Object> p) {
                return targets.stream().filter(t -> t.getControlLot().getMaterial().getId().equals(p.get("matId"))).count();
            }

            @Override
            public List<LabControlTarget> findByJpqlWithoutCache(String jpql, Map<String, Object> p, TemporalType tt) {
                return targets.stream()
                        .filter(t -> t.getControlLot().getId().equals(p.get("lotId")))
                        .filter(t -> !p.containsKey("daId") || t.getDepartmentAnalyzer().getId().equals(p.get("daId")))
                        .filter(t -> !p.containsKey("code") || t.getTestCode().toLowerCase().equals(p.get("code")))
                        .collect(Collectors.toList());
            }

            @Override
            public void createAndFlush(LabControlTarget t) {
                t.setId(nextId++);
                targets.add(t);
            }

            @Override
            public void editAndFlush(LabControlTarget t) {
            }
        };
        service.departmentMachineFacade = new DepartmentMachineFacade() {
            @Override
            public DepartmentMachine find(Object id) {
                return analyzerA.getId().equals(id) ? analyzerA : analyzerB.getId().equals(id) ? analyzerB : null;
            }
        };
        service.auditService = new AuditService() {
            @Override
            public void logAudit(Object before, Object after, WebUser u, String entityType, String trigger, Long objectId) {
                assertNotNull(objectId, "the audit record must have the ID");
                audits.add(trigger);
            }
        };
        service.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public Long getLongValueByKey(String key, Long defaultValue) {
                return defaultValue;
            }
        };
        material = service.saveMaterial(materialForm("Multi Control", LabControlMaterialType.CONTROL), null, user);
    }

    private static DepartmentMachine analyzer(Long id) {
        DepartmentMachine da = new DepartmentMachine();
        da.setId(id);
        return da;
    }

    private static LabControlMaterial materialForm(String name, LabControlMaterialType type) {
        LabControlMaterial m = new LabControlMaterial();
        m.setName(name);
        m.setMaterialType(type);
        return m;
    }

    private LabControlLot lotForm(String lotNumber, String level, String sampleNumber) {
        LabControlLot l = new LabControlLot();
        l.setMaterial(material);
        l.setLotNumber(lotNumber);
        l.setControlLevel(level);
        l.setRegisteredSampleNumber(sampleNumber);
        l.setExpiryDate(new Date(System.currentTimeMillis() + 365 * DAY));
        l.setActive(true);
        return l;
    }

    /**
     * The values of a saved lot, as the page posts them.
     */
    private LabControlLot editForm(LabControlLot saved) {
        LabControlLot l = lotForm(saved.getLotNumber(), saved.getControlLevel(), saved.getRegisteredSampleNumber());
        l.setId(saved.getId());
        l.setMaterial(saved.getMaterial());
        l.setExpiryDate(saved.getExpiryDate());
        l.setActive(saved.isActive());
        return l;
    }

    private LabControlLot saveLot(String lotNumber, String level, String sampleNumber) {
        return service.saveLot(lotForm(lotNumber, level, sampleNumber), null, user);
    }

    /**
     * Opens the lot, then saves the form.
     */
    private LabControlLot edit(LabControlLot form) {
        LabControlLot opened = lots.stream().filter(l -> l.getId().equals(form.getId())).findFirst().get();
        return service.saveLot(form, service.stateOf(opened), user);
    }

    /**
     * Opens the target, then saves the new values.
     */
    private LabControlTarget change(LabControlTarget old, double mean, double sd, Date from) {
        return service.changeTarget(old.getId(), service.stateOf(old), changeForm(old, mean, sd, from), user);
    }

    private LabControlTarget changeForm(LabControlTarget old, double mean, double sd, Date from) {
        return targetForm(old.getControlLot(), old.getDepartmentAnalyzer(), old.getTestCode(), mean, sd, from);
    }

    private void retire(LabControlTarget t) {
        service.retireTarget(t.getControlLot().getId(), t.getId(), service.stateOf(t), "Wrong value", user);
    }

    private double meanAt(LabControlLot lot, Date at) {
        return service.findTargetInForce(lot, analyzerA, "GLU", at).getTargetMean();
    }

    private LabControlTarget targetForm(LabControlLot lot, DepartmentMachine da, String code, double mean, double sd, Date from) {
        LabControlTarget t = new LabControlTarget();
        t.setControlLot(lot);
        t.setDepartmentAnalyzer(da);
        t.setTestCode(code);
        t.setTargetMean(mean);
        t.setTargetSd(sd);
        t.setSource(LabControlTargetSource.INSERT);
        t.setFromDate(from);
        return t;
    }

    private static Date fromNow(long millis) {
        return new Date(System.currentTimeMillis() + millis);
    }

    private static String refused(Runnable r) {
        return assertThrows(LabControlException.class, r::run).getMessage();
    }

    // Sample number rules

    @Test
    public void refusesTheNumberOfAPatientSample() {
        patientSampleNumbers.add(5012L);
        assertTrue(refused(() -> saveLot("L1", "1", "5012")).contains("patient sample"));
        assertTrue(refused(() -> saveLot("L1", "1", " 5012 ")).contains("patient sample"));
        assertTrue(refused(() -> saveLot("L1", "1", "005012")).contains("patient sample"));
        assertTrue(lots.isEmpty());
    }

    @Test
    public void refusesTheNumberOfAnotherActiveLotInAnyCase() {
        saveLot("L1", "1", "QCA");
        assertTrue(refused(() -> saveLot("L1", "2", "qca")).contains("active lot"));
        assertNotNull(saveLot("L1", "2", "QCB"));
    }

    @Test
    public void theNumberOfAnInactiveOrRetiredLotIsFree() {
        LabControlLot first = saveLot("L1", "1", "QCA");
        LabControlLot form = editForm(first);
        form.setActive(false);
        edit(form);
        LabControlLot second = saveLot("L2", "1", "QCA");

        // The first lot cannot become active again while the second one has the number.
        LabControlLot again = editForm(first);
        again.setActive(true);
        assertTrue(refused(() -> edit(again)).contains("active lot"));

        service.retireLot(second.getId(), service.stateOf(second), "Finished", user);
        assertTrue(edit(again).isActive());
    }

    @Test
    public void aLotKeepsItsOwnNumberWhenEdited() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlLot form = editForm(lot);
        form.setOpenDate(new Date());
        assertNotNull(edit(form).getOpenDate());
    }

    @Test
    public void aLotWhoseNumberAPatientSampleGotLaterCanOnlyBecomeInactive() {
        LabControlLot lot = saveLot("L1", "1", "9001");
        patientSampleNumbers.add(9001L);
        assertTrue(refused(() -> edit(editForm(lot))).contains("patient sample"));
        LabControlLot form = editForm(lot);
        form.setActive(false);
        assertFalse(edit(form).isActive());
    }

    @Test
    public void warnsAndDoesNotRefuseForDigitsOnly() {
        LabControlLot digits = saveLot("L1", "1", "9001");
        assertEquals(1, service.findLotWarnings(digits).size());
        assertTrue(service.findLotWarnings(digits).get(0).contains("digits only"));
        assertTrue(service.findLotWarnings(saveLot("L1", "2", "QCHIGH")).isEmpty());
    }

    @Test
    public void warnsForACutCharacter() {
        assertTrue(service.findLotWarnings(saveLot("L1", "1", "QC-A")).get(0).contains("cut the number"));
    }

    @Test
    public void warnsForTheSimilarNumberOfAPatientSample() {
        patientSampleNumbers.add(5012L);
        patientSampleNumbers.add(12L);
        String warning = "Patient sample 5012 has a similar number. Use another number for the control.";
        assertTrue(service.findLotWarnings(saveLot("L1", "1", "5012-1")).contains(warning));
        assertTrue(service.findLotWarnings(saveLot("L1", "2", "5012_1")).contains(warning));
        assertTrue(service.findLotWarnings(saveLot("L1", "3", "5012 1")).contains(warning));
        assertTrue(service.findLotWarnings(saveLot("L1", "4", "QC5012-7")).contains(warning));
        assertEquals(Arrays.asList("Patient sample 12 has a similar number. Use another number for the control."),
                service.findLotWarnings(saveLot("L1", "5", "QC12")));
        assertEquals(1, service.findLotWarnings(saveLot("L1", "6", "-A")).size());
        assertTrue(service.findLotWarnings(saveLot("L1", "7", "QCHIGH")).isEmpty());
    }

    @Test
    public void warnsForALotWithNoNumber() {
        LabControlLot lot = saveLot("L1", "1", "  ");
        assertNull(lot.getRegisteredSampleNumber());
        assertTrue(service.findLotWarnings(lot).get(0).contains("no registered sample number"));
    }

    // Lots

    @Test
    public void oneLotCanHaveTwoLevelsButNotTheSameLevelTwice() {
        saveLot("L1", "1", "QCA");
        saveLot("L1", "2", "QCB");
        assertTrue(refused(() -> saveLot("l1", "2", "QCC")).contains("already in the list"));
    }

    @Test
    public void lotNumberAndLevelAreFixedAfterTheFirstTarget() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        service.addTarget(targetForm(lot, analyzerA, "GLU", 5, 0.2, null), user);
        LabControlLot form = editForm(lot);
        form.setLotNumber("L2");
        assertTrue(refused(() -> edit(form)).contains("cannot change"));
        assertEquals("L1", lot.getLotNumber());
    }

    @Test
    public void oneManufacturerCannotHaveTheSameMaterialTwice() {
        // No manufacturer in the two records
        for (String name : new String[]{"Multi Control", " MULTI control ", "Multi  Control"}) {
            assertTrue(refused(() -> saveMaterial(name, " ")).contains("already in the list"), name);
        }
        // A different manufacturer is a different material.
        saveMaterial("Multi Control", "Bio Lab");
        for (String manufacturer : new String[]{"Bio Lab", " bio LAB ", "Bio  Lab"}) {
            assertTrue(refused(() -> saveMaterial("Multi Control", manufacturer)).contains("already in the list"), manufacturer);
        }
        LabControlMaterial other = saveMaterial("Multi Control", "Other Lab");
        assertEquals(3, materials.size());

        // An edit cannot make a second one, but it can correct the record itself.
        LabControlMaterial form = materialForm("Multi Control", LabControlMaterialType.CONTROL);
        form.setId(other.getId());
        form.setManufacturer("bio lab");
        assertTrue(refused(() -> service.saveMaterial(form, service.stateOf(other), user)).contains("already in the list"));
        form.setManufacturer("OTHER LAB");
        assertEquals("OTHER LAB", service.saveMaterial(form, service.stateOf(other), user).getManufacturer());

        // The name of a retired material is free.
        service.retireMaterial(other.getId(), service.stateOf(other), "Not used", user);
        saveMaterial("Multi Control", "Other Lab");
    }

    private LabControlMaterial saveMaterial(String name, String manufacturer) {
        LabControlMaterial form = materialForm(name, LabControlMaterialType.CONTROL);
        form.setManufacturer(manufacturer);
        return service.saveMaterial(form, null, user);
    }

    @Test
    public void aMaterialWithLotsCannotChangeTypeOrRetire() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlMaterial form = materialForm(material.getName(), LabControlMaterialType.CALIBRATOR);
        form.setId(material.getId());
        assertTrue(refused(() -> service.saveMaterial(form, service.stateOf(material), user)).contains("has lots"));
        assertTrue(refused(() -> service.retireMaterial(material.getId(), service.stateOf(material), "Not used", user)).contains("lots"));
        service.retireLot(lot.getId(), service.stateOf(lot), "Finished", user);
        service.retireMaterial(material.getId(), service.stateOf(material), "Not used", user);
        assertTrue(material.isRetired());
    }

    @Test
    public void retiredLotsWithTargetsKeepTheTypeOfTheMaterial() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        service.addTarget(targetForm(lot, analyzerA, "GLU", 5, 0.2, null), user);
        service.retireLot(lot.getId(), service.stateOf(lot), "Finished", user);
        LabControlMaterial form = materialForm(material.getName(), LabControlMaterialType.CALIBRATOR);
        form.setId(material.getId());
        assertTrue(refused(() -> service.saveMaterial(form, service.stateOf(material), user)).contains("retired lots"));
        assertEquals(LabControlMaterialType.CONTROL, material.getMaterialType());
    }

    @Test
    public void aSaveLocksTheCommonRowFirst() {
        locked = false;
        LabControlLot lot = saveLot("L1", "1", "QCA");
        assertTrue(locked);
        locked = false;
        LabControlTarget t = service.addTarget(targetForm(lot, analyzerA, "GLU", 5, 0.2, null), user);
        String opened = service.stateOf(t);
        locked = false;
        service.retireTarget(lot.getId(), t.getId(), opened, "Wrong", user);
        locked = false;
        service.retireLot(lot.getId(), service.stateOf(lot), "Finished", user);
        locked = false;
        service.retireMaterial(material.getId(), service.stateOf(material), "Not used", user);
        assertTrue(locked);
    }

    // Lookup by number

    @Test
    public void findsTheActiveLotOfANumber() {
        assertNull(service.findActiveControlLot("QCA"));
        LabControlLot lot = saveLot("L1", "1", "QCA");
        assertEquals(lot, service.findActiveControlLot(" qca "));
        assertNull(service.findActiveControlLot("QC"));
        assertNull(service.findActiveControlLot(null));
        assertNull(service.findActiveControlLot(""));
        service.retireLot(lot.getId(), service.stateOf(lot), "Finished", user);
        assertNull(service.findActiveControlLot("QCA"));
    }

    // Targets

    @Test
    public void twoLevelsAndTwoAnalyzersHaveTheirOwnTargets() {
        LabControlLot level1 = saveLot("L1", "1", "QCA");
        LabControlLot level2 = saveLot("L1", "2", "QCB");
        service.addTarget(targetForm(level1, analyzerA, "GLU", 5.0, 0.2, null), user);
        service.addTarget(targetForm(level1, analyzerB, "GLU", 5.3, 0.3, null), user);
        service.addTarget(targetForm(level2, analyzerA, "GLU", 15.0, 0.6, null), user);
        Date at = fromNow(HOUR);
        assertEquals(5.0, service.findTargetInForce(level1, analyzerA, "glu", at).getTargetMean());
        assertEquals(5.3, service.findTargetInForce(level1, analyzerB, "GLU", at).getTargetMean());
        assertEquals(15.0, service.findTargetInForce(level2, analyzerA, "GLU", at).getTargetMean());
        assertNull(service.findTargetInForce(level2, analyzerB, "GLU", at));
        assertNull(service.findTargetInForce(level1, analyzerA, "UREA", at));
    }

    @Test
    public void aChangeMakesANewRecordAndEarlierTimesKeepTheOldOne() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        Date start = fromNow(-10 * DAY);
        LabControlTarget old = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, start), user);
        LabControlTarget changed = change(old, 5.4, 0.1, null);

        assertNotEquals(old.getId(), changed.getId());
        assertEquals(5.0, old.getTargetMean());
        assertEquals(0.2, old.getTargetSd());
        assertFalse(old.isRetired());
        assertEquals(old, service.findTargetInForce(lot, analyzerA, "GLU", fromNow(-HOUR)));
        assertEquals(changed, service.findTargetInForce(lot, analyzerA, "GLU", fromNow(HOUR)));
        assertNull(service.findTargetInForce(lot, analyzerA, "GLU", fromNow(-11 * DAY)));

        Map<Long, LabControlTargetStatus> statuses = service.findTargetStatuses(targets);
        assertEquals(LabControlTargetStatus.REPLACED, statuses.get(old.getId()));
        assertEquals(LabControlTargetStatus.IN_FORCE, statuses.get(changed.getId()));
    }

    @Test
    public void aNewTargetIsInForceInTheSecondItIsSaved() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget t = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, null), user);
        assertEquals(0, t.getFromDate().getTime() % 1000);
        assertEquals(t, service.findTargetInForce(lot, analyzerA, "GLU", new Date()));
    }

    @Test
    public void aChangeCannotStartInThePast() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget old = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, fromNow(-10 * DAY)), user);
        assertTrue(refused(() -> change(old, 5.4, 0.1, fromNow(-HOUR)))
                .contains("earlier results"));
        assertEquals(1, targets.size());
        // The other analyzer has no target yet, so its first one can start in the past.
        assertNotNull(service.addTarget(targetForm(lot, analyzerB, "GLU", 5.4, 0.1, fromNow(-HOUR)), user));
    }

    @Test
    public void aPlannedTargetStartsAtItsTime() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget now = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, null), user);
        LabControlTarget planned = change(now, 5.4, 0.1, fromNow(2 * DAY));
        assertEquals(LabControlTargetStatus.PLANNED, service.findTargetStatuses(targets).get(planned.getId()));
        assertEquals(now, service.findTargetInForce(lot, analyzerA, "GLU", fromNow(DAY)));
        assertEquals(planned, service.findTargetInForce(lot, analyzerA, "GLU", fromNow(3 * DAY)));

        // A planned target that is retired before its start changes nothing.
        retire(planned);
        assertEquals(now, service.findTargetInForce(lot, analyzerA, "GLU", fromNow(3 * DAY)));
    }

    @Test
    public void aChangeOfAPlannedTargetReplacesIt() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget now = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, fromNow(-DAY)), user);
        LabControlTarget planned = change(now, 54.0, 0.1, fromNow(2 * DAY));
        audits.clear();

        // An empty start keeps the planned start.
        LabControlTarget corrected = change(planned, 5.4, 0.1, null);

        assertEquals(planned.getFromDate(), corrected.getFromDate());
        assertTrue(planned.isRetired());
        assertEquals(Arrays.asList("Retire Control Target", "Change Control Target"), audits);
        assertEquals(5.0, meanAt(lot, new Date()));
        assertEquals(5.0, meanAt(lot, fromNow(2 * DAY - HOUR)));
        assertEquals(5.4, meanAt(lot, fromNow(3 * DAY)));
        Map<Long, LabControlTargetStatus> statuses = service.findTargetStatuses(targets);
        assertEquals(LabControlTargetStatus.IN_FORCE, statuses.get(now.getId()));
        assertEquals(LabControlTargetStatus.RETIRED, statuses.get(planned.getId()));
        assertEquals(LabControlTargetStatus.PLANNED, statuses.get(corrected.getId()));
    }

    @Test
    public void thePlannedStartCanMoveLaterButNotEarlier() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget now = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, fromNow(-DAY)), user);
        LabControlTarget planned = change(now, 5.4, 0.1, fromNow(2 * DAY));

        assertTrue(refused(() -> change(planned, 5.5, 0.1, fromNow(DAY))).contains("before the planned start"));
        assertTrue(refused(() -> change(planned, 5.4, 0.1, null)).contains("same"));
        assertFalse(planned.isRetired());
        assertEquals(2, targets.size());

        // Only the start changes.
        LabControlTarget later = change(planned, 5.4, 0.1, fromNow(4 * DAY));
        assertEquals(5.0, meanAt(lot, fromNow(3 * DAY)));
        assertEquals(5.4, meanAt(lot, fromNow(5 * DAY)));

        // The page posts minutes, without the seconds.
        Date minute = new Date(later.getFromDate().getTime() / 60000L * 60000L);
        assertEquals(later.getFromDate(), change(later, 5.6, 0.1, minute).getFromDate());
    }

    @Test
    public void refusesTwoPlannedTargetsWithTheSameStart() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget now = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, null), user);
        LabControlTarget planned = change(now, 5.4, 0.1, fromNow(2 * DAY));
        assertTrue(refused(() -> change(now, 5.5, 0.1, planned.getFromDate())).contains("same start"));
    }

    // Changes by other users

    @Test
    public void refusesASaveOfAMaterialThatChangedAfterItWasOpened() {
        String opened = service.stateOf(material);
        LabControlMaterial first = materialForm("Name A", LabControlMaterialType.CONTROL);
        first.setId(material.getId());
        service.saveMaterial(first, opened, user);
        LabControlMaterial second = materialForm("Name B", LabControlMaterialType.CONTROL);
        second.setId(material.getId());
        assertTrue(refused(() -> service.saveMaterial(second, opened, user)).contains("open the material again"));
        assertTrue(refused(() -> service.saveMaterial(second, null, user)).contains("open the material again"));
        assertEquals("Name A", material.getName());
    }

    @Test
    public void refusesASaveOfALotThatChangedAfterItWasOpened() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        String opened = service.stateOf(lot);
        LabControlLot second = editForm(lot);
        LabControlLot first = editForm(lot);
        first.setRegisteredSampleNumber("QCB");
        service.saveLot(first, opened, user);
        assertTrue(refused(() -> service.saveLot(second, opened, user)).contains("open the lot again"));
        assertEquals("QCB", lot.getRegisteredSampleNumber());
    }

    @Test
    public void refusesAChangeOrARetireOfATargetThatChangedAfterItWasOpened() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget old = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, fromNow(-DAY)), user);
        String opened = service.stateOf(old);
        LabControlTarget planned = change(old, 5.4, 0.1, fromNow(DAY));
        String openedPlanned = service.stateOf(planned);

        assertTrue(refused(() -> service.changeTarget(old.getId(), opened, changeForm(old, 6, 0.1, null), user))
                .contains("open the target again"));
        assertTrue(refused(() -> service.retireTarget(lot.getId(), old.getId(), opened, "Wrong", user))
                .contains("open the target again"));

        // The planned target starts while the window is open.
        planned.setFromDate(fromNow(-HOUR));
        assertTrue(refused(() -> service.changeTarget(planned.getId(), openedPlanned, changeForm(planned, 6, 0.1, null), user))
                .contains("open the target again"));
        assertEquals(2, targets.size());
    }

    @Test
    public void refusesARetireOfALotOrMaterialThatChangedAfterItWasOpened() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        String openedLot = service.stateOf(lot);
        LabControlLot changed = editForm(lot);
        changed.setOpenDate(new Date());
        edit(changed);
        assertTrue(refused(() -> service.retireLot(lot.getId(), openedLot, "Finished", user)).contains("open the lot again"));
        assertFalse(lot.isRetired());
        service.retireLot(lot.getId(), service.stateOf(lot), "Finished", user);
        assertTrue(lot.isRetired());

        String openedMaterial = service.stateOf(material);
        LabControlMaterial form = materialForm(material.getName(), material.getMaterialType());
        form.setId(material.getId());
        form.setManufacturer("Other maker");
        service.saveMaterial(form, openedMaterial, user);
        assertTrue(refused(() -> service.retireMaterial(material.getId(), openedMaterial, "Not used", user))
                .contains("open the material again"));
        assertFalse(material.isRetired());
        service.retireMaterial(material.getId(), service.stateOf(material), "Not used", user);
        assertTrue(material.isRetired());
    }

    @Test
    public void theOpenedStateDiffersWhenFreeTextMovesBetweenFields() {
        LabControlMaterial one = new LabControlMaterial();
        one.setId(1L);
        one.setName("A");
        one.setManufacturer("M, manufacturer=X");
        one.setMaterialType(LabControlMaterialType.CONTROL);
        LabControlMaterial two = new LabControlMaterial();
        two.setId(1L);
        two.setName("A, manufacturer=M");
        two.setManufacturer("X");
        two.setMaterialType(LabControlMaterialType.CONTROL);
        assertNotEquals(service.stateOf(one), service.stateOf(two));
        assertEquals(service.stateOf(one), service.stateOf(one));

        LabControlLot lotOne = new LabControlLot();
        lotOne.setId(5L);
        lotOne.setMaterial(material);
        lotOne.setLotNumber("A");
        lotOne.setControlLevel("B, level=C");
        LabControlLot lotTwo = new LabControlLot();
        lotTwo.setId(5L);
        lotTwo.setMaterial(material);
        lotTwo.setLotNumber("A, level=B");
        lotTwo.setControlLevel("C");
        assertNotEquals(service.stateOf(lotOne), service.stateOf(lotTwo));
        assertEquals(service.stateOf(lotOne), service.stateOf(lotOne));
    }

    @Test
    public void refusesATargetOfADifferentLotOrTest() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlLot other = saveLot("L1", "2", "QCB");
        LabControlTarget t = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, null), user);
        String opened = service.stateOf(t);
        assertTrue(refused(() -> service.retireTarget(other.getId(), t.getId(), opened, "Wrong", user)).contains("not available"));
        assertTrue(refused(() -> service.changeTarget(t.getId(), opened, targetForm(other, analyzerA, "GLU", 6, 1, null), user))
                .contains("not available"));
        assertTrue(refused(() -> service.changeTarget(t.getId(), opened, targetForm(lot, analyzerA, "UREA", 6, 1, null), user))
                .contains("open the target again"));
        assertFalse(t.isRetired());
        assertEquals(1, targets.size());
    }

    // The text of the retire window

    @Test
    public void theRetireTextTellsWhatIsInForceAfterIt() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget now = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, fromNow(-DAY)), user);
        String pattern = "yyyy-MM-dd HH:mm";
        assertEquals("After this, the test has no target until you add a new one. An older target does not come back.",
                service.describeAfterRetire(now, pattern));

        LabControlTarget planned = change(now, 5.4, 0.1, fromNow(2 * DAY));
        String start = new java.text.SimpleDateFormat(pattern).format(planned.getFromDate());
        assertEquals("After this, the test has no target until " + start + ". Then the planned target (mean 5.4, SD 0.1) starts."
                + " An older target does not come back.", service.describeAfterRetire(now, pattern));
        assertEquals("This target is planned. The target that is in force now (mean 5, SD 0.2) stays in force.",
                service.describeAfterRetire(planned, pattern));

        LabControlTarget second = change(now, 5.8, 0.1, fromNow(5 * DAY));
        assertTrue(service.describeAfterRetire(planned, pattern).contains("Then the next planned target (mean 5.8, SD 0.1) starts."));
        retire(second);

        // The text is true.
        retire(now);
        assertNull(service.findTargetInForce(lot, analyzerA, "GLU", fromNow(DAY)));
        assertEquals(5.4, meanAt(lot, fromNow(3 * DAY)));
        assertEquals("After this, the test has no target until you add a new one.", service.describeAfterRetire(planned, pattern));
    }

    @Test
    public void aRetiredTargetKeepsItsPastAndNoOlderTargetComesBack() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget old = targetForm(lot, analyzerA, "GLU", 5.0, 0.2, fromNow(-10 * DAY));
        old.setId(nextId++);
        targets.add(old);
        LabControlTarget latest = targetForm(lot, analyzerA, "GLU", 5.4, 0.1, fromNow(-5 * DAY));
        latest.setId(nextId++);
        targets.add(latest);

        assertTrue(refused(() -> retire(old)).contains("newer target"));
        retire(latest);

        assertNull(service.findTargetInForce(lot, analyzerA, "GLU", fromNow(HOUR)));
        assertEquals(latest, service.findTargetInForce(lot, analyzerA, "GLU", fromNow(-DAY)));
        assertEquals(old, service.findTargetInForce(lot, analyzerA, "GLU", fromNow(-7 * DAY)));
        assertTrue(refused(() -> service.addTarget(targetForm(lot, analyzerA, "GLU", 5.2, 0.1, fromNow(-DAY)), user))
                .contains("earlier results"));
    }

    @Test
    public void aTargetRetiredInTheSecondOfItsStartDoesNotBringTheOlderOneBack() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget old = targetForm(lot, analyzerA, "GLU", 5.0, 0.2, date(2026, 12, 1, 0));
        old.setId(1L);
        LabControlTarget replacement = targetForm(lot, analyzerA, "GLU", 5.4, 0.1, date(2026, 12, 10, 0));
        replacement.setId(2L);
        replacement.setRetired(true);
        replacement.setRetiredAt(date(2026, 12, 10, 0));
        List<LabControlTarget> list = new ArrayList<>(Arrays.asList(old, replacement));
        assertNull(LabControlRules.findInForce(list, date(2026, 12, 10, 0)));
        assertNull(LabControlRules.findInForce(list, date(2026, 12, 11, 0)));
        assertEquals(old, LabControlRules.findInForce(list, date(2026, 12, 9, 0)));
        assertEquals(LabControlTargetStatus.REPLACED, LabControlRules.targetStatus(old, list, date(2026, 12, 11, 0)));

        // A new target in the same second is in force.
        LabControlTarget added = targetForm(lot, analyzerA, "GLU", 5.2, 0.1, date(2026, 12, 10, 0));
        added.setId(3L);
        list.add(added);
        assertEquals(added, LabControlRules.findInForce(list, date(2026, 12, 11, 0)));
    }

    @Test
    public void aPlannedTargetRetiredBeforeItsStartWasNeverInForce() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget old = targetForm(lot, analyzerA, "GLU", 5.0, 0.2, date(2026, 12, 1, 0));
        old.setId(1L);
        LabControlTarget planned = targetForm(lot, analyzerA, "GLU", 54.0, 0.1, date(2026, 12, 10, 0));
        planned.setId(2L);
        planned.setRetired(true);
        planned.setRetiredAt(new Date(planned.getFromDate().getTime() - 1000));
        List<LabControlTarget> list = new ArrayList<>(Arrays.asList(old, planned));
        assertEquals(old, LabControlRules.findInForce(list, date(2026, 12, 10, 0)));
        assertEquals(old, LabControlRules.findInForce(list, date(2026, 12, 11, 0)));

        // Its replacement has the same start, and an ID that is lower or higher.
        LabControlTarget corrected = targetForm(lot, analyzerA, "GLU", 5.4, 0.1, planned.getFromDate());
        list.add(corrected);
        for (long id : new long[]{0L, 3L}) {
            corrected.setId(id);
            assertEquals(old, LabControlRules.findInForce(list, date(2026, 12, 9, 0)));
            assertEquals(corrected, LabControlRules.findInForce(list, date(2026, 12, 10, 0)));
            assertEquals(corrected, LabControlRules.findInForce(list, date(2026, 12, 11, 0)));
        }
    }

    @Test
    public void aChangeAndARetireAtOnceLeaveNoTarget() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlTarget old = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, fromNow(-DAY)), user);
        retire(change(old, 5.4, 0.1, null));
        assertNull(service.findTargetInForce(lot, analyzerA, "GLU", new Date()));
        assertEquals(5.0, meanAt(lot, fromNow(-HOUR)));
    }

    @Test
    public void refusesWrongTargetInput() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        assertTrue(refused(() -> service.addTarget(targetForm(lot, null, "GLU", 5, 0.2, null), user)).contains("analyzer"));
        assertTrue(refused(() -> service.addTarget(targetForm(lot, analyzerA, " ", 5, 0.2, null), user)).contains("test code"));
        assertTrue(refused(() -> service.addTarget(targetForm(lot, analyzerA, "GLU", 5, 0, null), user)).contains("SD"));
        assertTrue(refused(() -> service.addTarget(targetForm(lot, analyzerA, "GLU", Double.NaN, 1, null), user)).contains("mean"));
        LabControlTarget t = service.addTarget(targetForm(lot, analyzerA, "GLU", 5, 0.2, null), user);
        assertTrue(refused(() -> change(t, 5, 0.2, null)).contains("same"));
        assertTrue(refused(() -> service.addTarget(targetForm(lot, analyzerA, "glu", 6, 0.2, null), user)).contains("Change button"));
        assertEquals(1, targets.size());
    }

    @Test
    public void aCalibratorLotHasNoTargets() {
        material = service.saveMaterial(materialForm("Calibrator A", LabControlMaterialType.CALIBRATOR), null, user);
        LabControlLot lot = saveLot("C1", "1", "CALA");
        assertTrue(refused(() -> service.addTarget(targetForm(lot, analyzerA, "GLU", 5, 0.2, null), user)).contains("calibrator"));
    }

    // Audit

    @Test
    public void everyChangeGoesToTheAuditTrail() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlLot changed = editForm(lot);
        changed.setOpenDate(new Date());
        edit(changed);
        LabControlTarget old = service.addTarget(targetForm(lot, analyzerA, "GLU", 5.0, 0.2, fromNow(-DAY)), user);
        retire(change(old, 5.4, 0.1, null));
        service.retireLot(lot.getId(), service.stateOf(lot), "Finished", user);
        service.retireMaterial(material.getId(), service.stateOf(material), "Not used", user);
        assertEquals(Arrays.asList("Create Control Material", "Create Control Lot", "Update Control Lot",
                "Create Control Target", "Change Control Target", "Retire Control Target",
                "Retire Control Lot", "Retire Control Material"), audits);
    }

    @Test
    public void aSaveWithNoChangeWritesNoAuditRow() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        LabControlMaterial same = materialForm(material.getName(), material.getMaterialType());
        same.setId(material.getId());
        audits.clear();
        assertEquals(lot, edit(editForm(lot)));
        assertEquals(material, service.saveMaterial(same, service.stateOf(material), user));
        assertTrue(audits.isEmpty());

        // An other material with the same name is a change.
        LabControlMaterial twin = materialForm(material.getName(), LabControlMaterialType.CONTROL);
        twin.setManufacturer("Other");
        LabControlLot form = editForm(lot);
        form.setMaterial(service.saveMaterial(twin, null, user));
        audits.clear();
        edit(form);
        assertEquals(Arrays.asList("Update Control Lot"), audits);
    }

    @Test
    public void refusesTextLongerThanTheColumn() {
        String longText = String.join("", java.util.Collections.nCopies(256, "W"));
        LabControlMaterial longName = materialForm(longText, LabControlMaterialType.CONTROL);
        LabControlMaterial longManufacturer = materialForm("Name", LabControlMaterialType.CONTROL);
        longManufacturer.setManufacturer(longText);
        assertTrue(refused(() -> service.saveMaterial(longName, null, user)).contains("maximum of 255"));
        assertTrue(refused(() -> service.saveMaterial(longManufacturer, null, user)).contains("maximum of 255"));
        assertTrue(refused(() -> saveLot(longText, "1", "QCA")).contains("maximum of 255"));
        assertTrue(refused(() -> saveLot("L1", longText, "QCA")).contains("maximum of 255"));
        assertTrue(refused(() -> saveLot("L1", "1", longText)).contains("maximum of 255"));
        LabControlLot lot = saveLot("L1", "1", "QCA");
        assertTrue(refused(() -> service.addTarget(targetForm(lot, analyzerA, longText, 5, 0.2, null), user)).contains("maximum of 255"));
        LabControlTarget longUnit = targetForm(lot, analyzerA, "GLU", 5, 0.2, null);
        longUnit.setUnit(longText);
        assertTrue(refused(() -> service.addTarget(longUnit, user)).contains("maximum of 255"));
        assertTrue(refused(() -> service.retireLot(lot.getId(), service.stateOf(lot), longText, user)).contains("maximum of 255"));
        assertFalse(lot.isRetired());
    }

    @Test
    public void theMeanCanBeZeroOrLessButNotTheSd() {
        LabControlLot lot = saveLot("L1", "1", "QCA");
        assertTrue(refused(() -> service.addTarget(targetForm(lot, analyzerA, "BE", -3, -2, null), user)).contains("SD more than zero"));
        assertEquals(-3.0, service.addTarget(targetForm(lot, analyzerA, "BE", -3, 2, null), user).getTargetMean());
        assertEquals(0.0, service.addTarget(targetForm(lot, analyzerB, "BE", 0, 2, null), user).getTargetMean());
    }

    // Expiry

    @Test
    public void expiryStatusUsesWholeDays() {
        Date today = date(2026, 12, 24, 15);
        assertEquals(LabControlExpiryStatus.EXPIRED, LabControlRules.expiryStatus(date(2026, 12, 23, 0), today, 30));
        assertEquals(LabControlExpiryStatus.NEAR_EXPIRY, LabControlRules.expiryStatus(date(2026, 12, 24, 0), today, 30));
        assertEquals(LabControlExpiryStatus.NEAR_EXPIRY, LabControlRules.expiryStatus(date(2027, 1, 23, 0), today, 30));
        assertEquals(LabControlExpiryStatus.VALID, LabControlRules.expiryStatus(date(2027, 1, 24, 0), today, 30));
        assertEquals(LabControlExpiryStatus.VALID, LabControlRules.expiryStatus(date(2026, 12, 25, 0), today, 0));
        // The database gives a java.sql.Date.
        assertEquals(LabControlExpiryStatus.EXPIRED,
                LabControlRules.expiryStatus(new java.sql.Date(date(2026, 12, 23, 0).getTime()), today, 30));
    }

    @Test
    public void warnsForAnActiveLotNearOrPastItsExpiryDate() {
        LabControlLot form = lotForm("L1", "1", "QCA");
        form.setExpiryDate(fromNow(-2 * DAY));
        LabControlLot lot = service.saveLot(form, null, user);
        assertTrue(service.findLotWarnings(lot).get(0).contains("past its expiry date"));
        lot.setExpiryDate(fromNow(5 * DAY));
        assertTrue(service.findLotWarnings(lot).get(0).contains("near its expiry date"));
        lot.setActive(false);
        assertTrue(service.findLotWarnings(lot).isEmpty());
    }

    /**
     * ITEM can be latin1. MySQL refuses to compare it with a letter that latin1
     * does not have.
     */
    @Test
    public void suggestionQueryGetsOnlyLettersThatTheItemTableCanHave() {
        List<Object> sent = new ArrayList<>();
        service.itemFacade = new ItemFacade() {
            @Override
            public List<?> findLightsByJpqlStrict(String jpql, Map<String, Object> p, TemporalType tt, int max) {
                assertFalse(jpql.contains("upper("), jpql);
                sent.add(p.get("q"));
                return new ArrayList<>(List.of("GLU"));
            }
        };
        DepartmentMachine analyzer = new DepartmentMachine();
        analyzer.setMachine(new Machine());
        analyzer.getMachine().setId(5L);
        assertTrue(service.findTestCodes(analyzer, "\u0394GLU").isEmpty());
        assertTrue(service.findTestCodes(analyzer, "\u03bcALB").isEmpty());
        assertTrue(sent.isEmpty(), "sent: " + sent);

        assertEquals(List.of("GLU"), service.findTestCodes(analyzer, " \u00b5ALB "));
        assertEquals(List.of("GLU"), service.findTestCodes(analyzer, null));
        assertEquals(List.of("%\u00b5alb%", "%%"), sent);
    }

    private static Date date(int year, int month, int day, int hour) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, day, hour, 0);
        return c.getTime();
    }
}
