package com.divudi.service.lab;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.ItemType;
import com.divudi.core.data.lab.LabControlExpiryStatus;
import com.divudi.core.data.lab.LabControlMaterialType;
import com.divudi.core.data.lab.LabControlTargetStatus;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.LabControlLot;
import com.divudi.core.entity.lab.LabControlMaterial;
import com.divudi.core.entity.lab.LabControlTarget;
import com.divudi.core.facade.DepartmentMachineFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.LabControlLotFacade;
import com.divudi.core.facade.LabControlMaterialFacade;
import com.divudi.core.facade.LabControlTargetFacade;
import com.divudi.core.facade.PatientSampleFacade;
import com.divudi.service.AuditService;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.inject.Inject;
import javax.persistence.TemporalType;

/**
 * Business rules of the control materials, lots and targets for laboratory
 * quality control, and the two lookups that the control runs need: the active
 * lot of a sample number, and the target in force at a time.
 *
 * Every change goes to the general audit trail from here.
 *
 * The caller must check the privilege LabQualityControlSetup before a method
 * that saves or retires.
 *
 * Each of these methods locks the first material row before it reads anything
 * else, so two changes at the same time run one after the other. A unique index
 * cannot protect the sample number, because inactive and retired lots keep
 * theirs. These changes are few, so one lock for all of them is enough.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
@Stateless
public class LabControlService {

    public static final String CONFIG_EXPIRY_WARNING_DAYS = "Lab Quality Control - Days Before Expiry To Warn About A Control Lot";

    private static final long DEFAULT_EXPIRY_WARNING_DAYS = 30L;
    private static final int MAX_TEXT_LENGTH = 255;
    private static final int MAX_CODE_SUGGESTIONS = 50;
    private static final long MINUTE = 60000L;

    @EJB
    LabControlMaterialFacade materialFacade;
    @EJB
    LabControlLotFacade lotFacade;
    @EJB
    LabControlTargetFacade targetFacade;
    @EJB
    DepartmentMachineFacade departmentMachineFacade;
    @EJB
    PatientSampleFacade patientSampleFacade;
    @EJB
    ItemFacade itemFacade;
    @EJB
    AuditService auditService;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    // <editor-fold defaultstate="collapsed" desc="Lookups for control runs">
    /**
     * The active control lot (one level) that has this registered sample number.
     * Capital and small letters are the same.
     *
     * @return the lot, or null when no active lot has the number
     */
    public LabControlLot findActiveControlLot(String sampleNumber) {
        String number = LabControlRules.clean(sampleNumber);
        if (number == null) {
            return null;
        }
        List<LabControlLot> lots = fetchActiveLots(number);
        return lots.isEmpty() ? null : lots.get(0);
    }

    /**
     * The target in force at the given time for one test on one department
     * analyzer. Times are to the second, as in the database: a change or a retire
     * applies from the start of the second in which it is saved. The answer for an
     * earlier second does not change when a target is changed or retired later.
     *
     * @return the target, or null when no target is in force
     */
    public LabControlTarget findTargetInForce(LabControlLot lot, DepartmentMachine departmentAnalyzer, String testCode, Date at) {
        String code = LabControlRules.clean(testCode);
        if (lot == null || lot.getId() == null || departmentAnalyzer == null || departmentAnalyzer.getId() == null
                || code == null || at == null) {
            return null;
        }
        return LabControlRules.findInForce(fetchTargets(lot.getId(), departmentAnalyzer.getId(), code), at);
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Expiry">
    /**
     * A lot shows a warning when its expiry date is this number of days away or less.
     */
    public long getExpiryWarningDays() {
        Long days = configOptionApplicationController.getLongValueByKey(CONFIG_EXPIRY_WARNING_DAYS, DEFAULT_EXPIRY_WARNING_DAYS);
        return days == null ? DEFAULT_EXPIRY_WARNING_DAYS : days;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Materials">
    public List<LabControlMaterial> findMaterials() {
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        return materialFacade.findByJpql("select m from LabControlMaterial m where m.retired = :ret order by m.name, m.id",
                params, TemporalType.TIMESTAMP);
    }

    /**
     * A material that is not retired, as it is now, or null.
     */
    public LabControlMaterial findMaterial(Long id) {
        LabControlMaterial m = id == null ? null : materialFacade.findWithoutCache(id);
        return m == null || m.isRetired() ? null : m;
    }

    /**
     * Adds a material (no ID) or saves the changes to one.
     *
     * @param openedState {@link #stateOf(LabControlMaterial)} when the user
     * opened the material, not used for a new one
     * @throws LabControlException if the input is not valid or the material
     * changed after the user opened it
     */
    public LabControlMaterial saveMaterial(LabControlMaterial form, String openedState, WebUser user) {
        checkUser(user);
        if (form == null) {
            throw new LabControlException("Nothing to save");
        }
        String name = required(form.getName(), "the material name");
        String manufacturer = optional(form.getManufacturer(), "The manufacturer");
        if (form.getMaterialType() == null) {
            throw new LabControlException("Select the type");
        }
        materialFacade.lockFirst();
        LabControlMaterial m = form.getId() == null ? new LabControlMaterial() : lockMaterial(form.getId());
        if (m.getId() != null && !stateOf(m).equals(openedState)) {
            throw new LabControlException(changed("material"));
        }
        for (LabControlMaterial other : findMaterials()) {
            if (!other.equals(m) && sameText(oneSpace(name), oneSpace(other.getName()))
                    && sameText(oneSpace(manufacturer), oneSpace(other.getManufacturer()))) {
                throw new LabControlException("The material " + name + " is already in the list");
            }
        }
        if (m.getId() != null && m.getMaterialType() != form.getMaterialType()) {
            if (!fetchLotsOfMaterial(m.getId()).isEmpty()) {
                throw new LabControlException("The type cannot change, because this material has lots. Add a new material.");
            }
            if (hasLotsWithTargets(m.getId())) {
                throw new LabControlException("The type cannot change, because retired lots of this material have targets."
                        + " Add a new material.");
            }
        }
        Map<String, Object> before = m.getId() == null ? null : snapshot(m);
        m.setName(name);
        m.setManufacturer(manufacturer);
        m.setMaterialType(form.getMaterialType());
        if (m.getId() != null && stateOf(m).equals(openedState)) {
            // Nothing changed, so no audit record.
            return m;
        }
        if (m.getId() == null) {
            m.setCreater(user);
            m.setCreatedAt(new Date());
            // Flush, so the audit record has the ID.
            materialFacade.createAndFlush(m);
        } else {
            materialFacade.editAndFlush(m);
        }
        audit(before, snapshot(m), user, "LabControlMaterial", before == null ? "Create Control Material" : "Update Control Material", m.getId());
        return m;
    }

    /**
     * @param openedState {@link #stateOf(LabControlMaterial)} when the user opened
     * the material
     * @throws LabControlException if the material has lots, or changed after the
     * user opened it
     */
    public void retireMaterial(Long id, String openedState, String reason, WebUser user) {
        checkUser(user);
        String comments = required(reason, "the reason to retire");
        materialFacade.lockFirst();
        LabControlMaterial m = lockMaterial(id);
        if (!stateOf(m).equals(openedState)) {
            throw new LabControlException(changed("material"));
        }
        if (!fetchLotsOfMaterial(m.getId()).isEmpty()) {
            throw new LabControlException("Retire the lots of this material first");
        }
        Map<String, Object> before = snapshot(m);
        m.setRetired(true);
        m.setRetirer(user);
        m.setRetiredAt(new Date());
        m.setRetireComments(comments);
        materialFacade.editAndFlush(m);
        audit(before, snapshot(m), user, "LabControlMaterial", "Retire Control Material", m.getId());
    }

    private LabControlMaterial lockMaterial(Long id) {
        LabControlMaterial m = id == null ? null : materialFacade.findWithLock(id);
        if (m == null || m.isRetired()) {
            throw new LabControlException("This material is not available. It can be retired already.");
        }
        return m;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Lots">
    /**
     * Lots that are not retired, by material, lot number and level.
     */
    public List<LabControlLot> findLots() {
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        return lotFacade.findByJpql("select l from LabControlLot l where l.retired = :ret "
                + " order by l.material.name, l.lotNumber, l.controlLevel, l.id", params, TemporalType.TIMESTAMP);
    }

    /**
     * A lot that is not retired, as it is now, or null.
     */
    public LabControlLot findLot(Long id) {
        LabControlLot l = id == null ? null : lotFacade.findWithoutCache(id);
        return l == null || l.isRetired() ? null : l;
    }

    /**
     * Adds a lot level (no ID) or saves the changes to one. Use
     * {@link #findLotWarnings} after the save.
     *
     * @param openedState {@link #stateOf(LabControlLot)} when the user opened the
     * lot, not used for a new one
     * @throws LabControlException if the input is not valid, a patient sample
     * has the registered sample number, another active lot has it, or the lot
     * changed after the user opened it
     */
    public LabControlLot saveLot(LabControlLot form, String openedState, WebUser user) {
        checkUser(user);
        if (form == null) {
            throw new LabControlException("Nothing to save");
        }
        if (form.getMaterial() == null || form.getMaterial().getId() == null) {
            throw new LabControlException("Select the material");
        }
        String lotNumber = required(form.getLotNumber(), "the lot number");
        String level = required(form.getControlLevel(), "the level");
        if (form.getExpiryDate() == null) {
            throw new LabControlException("Enter the expiry date");
        }
        String sampleNumber = optional(form.getRegisteredSampleNumber(), "The registered sample number");

        materialFacade.lockFirst();
        LabControlMaterial material = lockMaterial(form.getMaterial().getId());
        LabControlLot lot = form.getId() == null ? new LabControlLot() : lockLot(form.getId());
        boolean isNew = lot.getId() == null;
        if (!isNew && !stateOf(lot).equals(openedState)) {
            throw new LabControlException(changed("lot"));
        }

        if (!isNew && (!material.equals(lot.getMaterial()) || !lotNumber.equals(lot.getLotNumber()) || !level.equals(lot.getControlLevel()))
                && hasTargets(lot)) {
            throw new LabControlException("The material, the lot number and the level cannot change, because this lot has targets."
                    + " Retire this lot and add a new one.");
        }
        for (LabControlLot other : fetchLotsOfMaterial(material.getId())) {
            if (!other.equals(lot) && sameText(lotNumber, other.getLotNumber()) && sameText(level, other.getControlLevel())) {
                throw new LabControlException("Lot " + lotNumber + ", level " + level + " of this material is already in the list");
            }
        }
        // An inactive lot that keeps its number is not checked, so a lot whose number
        // was given to a patient sample later can still be made inactive.
        if (sampleNumber != null && (form.isActive() || isNew || !sameText(sampleNumber, lot.getRegisteredSampleNumber()))) {
            checkSampleNumber(sampleNumber, lot);
        }

        Map<String, Object> before = isNew ? null : snapshot(lot);
        lot.setMaterial(material);
        lot.setLotNumber(lotNumber);
        lot.setControlLevel(level);
        lot.setExpiryDate(form.getExpiryDate());
        lot.setOpenDate(form.getOpenDate());
        lot.setRegisteredSampleNumber(sampleNumber);
        lot.setActive(form.isActive());
        if (!isNew && stateOf(lot).equals(openedState)) {
            // Nothing changed, so no audit record.
            return lot;
        }
        if (isNew) {
            lot.setCreater(user);
            lot.setCreatedAt(new Date());
            lotFacade.createAndFlush(lot);
        } else {
            lotFacade.editAndFlush(lot);
        }
        audit(before, snapshot(lot), user, "LabControlLot", isNew ? "Create Control Lot" : "Update Control Lot", lot.getId());
        return lot;
    }

    private void checkSampleNumber(String sampleNumber, LabControlLot lot) {
        Long patientSampleNumber = LabControlRules.toPatientSampleNumber(sampleNumber);
        if (patientSampleNumber != null && isPatientSampleNumber(patientSampleNumber)) {
            throw new LabControlException("A patient sample has the number " + sampleNumber
                    + " already. Use a different number, for example one with letters.");
        }
        for (LabControlLot other : fetchActiveLots(sampleNumber)) {
            if (!other.equals(lot)) {
                throw new LabControlException("The active lot " + describe(other) + " has the number " + sampleNumber
                        + " already. Make that lot inactive first, or use a different number.");
            }
        }
    }

    /**
     * Warnings about a lot that do not stop the save. Empty when there are none.
     */
    public List<String> findLotWarnings(LabControlLot lot) {
        List<String> warnings = new ArrayList<>();
        if (lot == null) {
            return warnings;
        }
        String number = LabControlRules.clean(lot.getRegisteredSampleNumber());
        if (number == null) {
            warnings.add("This lot has no registered sample number. Enter it before you use this lot.");
        } else if (LabControlRules.isDigitsOnly(number)) {
            warnings.add("The number " + number + " has digits only. A later patient sample can get the same number.");
        } else {
            for (Long similar : LabControlRules.similarNumbers(number)) {
                if (isPatientSampleNumber(similar)) {
                    warnings.add("Patient sample " + similar + " has a similar number. Use another number for the control.");
                }
            }
        }
        if (LabControlRules.hasCutCharacter(number)) {
            warnings.add("The number " + number + " has a \"-\", a \"_\" or a space. Some middleware programs cut the number there."
                    + " Register the number as it arrives from the analyzer.");
        }
        if (lot.isActive()) {
            LabControlExpiryStatus status = LabControlRules.expiryStatus(lot.getExpiryDate(), new Date(), getExpiryWarningDays());
            if (status == LabControlExpiryStatus.EXPIRED) {
                warnings.add("Lot " + describe(lot) + " is past its expiry date.");
            } else if (status == LabControlExpiryStatus.NEAR_EXPIRY) {
                warnings.add("Lot " + describe(lot) + " is near its expiry date.");
            }
        }
        return warnings;
    }

    /**
     * @param openedState {@link #stateOf(LabControlLot)} when the user opened the lot
     * @throws LabControlException if the lot changed after the user opened it
     */
    public void retireLot(Long id, String openedState, String reason, WebUser user) {
        checkUser(user);
        String comments = required(reason, "the reason to retire");
        materialFacade.lockFirst();
        LabControlLot lot = lockLot(id);
        if (!stateOf(lot).equals(openedState)) {
            throw new LabControlException(changed("lot"));
        }
        Map<String, Object> before = snapshot(lot);
        lot.setActive(false);
        lot.setRetired(true);
        lot.setRetirer(user);
        lot.setRetiredAt(new Date());
        lot.setRetireComments(comments);
        lotFacade.editAndFlush(lot);
        audit(before, snapshot(lot), user, "LabControlLot", "Retire Control Lot", lot.getId());
    }

    /**
     * True if the lot has a target, retired ones included. Its material, lot
     * number and level are then fixed.
     */
    public boolean hasTargets(LabControlLot lot) {
        return lot != null && lot.getId() != null && !findTargets(lot).isEmpty();
    }

    public String describe(LabControlLot lot) {
        return (lot.getMaterial() == null ? "" : lot.getMaterial().getName() + ", ") + lot.getLotNumber()
                + ", level " + lot.getControlLevel();
    }

    private LabControlLot lockLot(Long id) {
        LabControlLot lot = id == null ? null : lotFacade.findWithLock(id);
        if (lot == null || lot.isRetired()) {
            throw new LabControlException("This lot is not available. It can be retired already.");
        }
        return lot;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Targets">
    /**
     * Every target of a lot, retired ones included, newest first for each test.
     */
    public List<LabControlTarget> findTargets(LabControlLot lot) {
        if (lot == null || lot.getId() == null) {
            return new ArrayList<>();
        }
        Map<String, Object> params = new HashMap<>();
        params.put("lotId", lot.getId());
        return targetFacade.findByJpql("select t from LabControlTarget t where t.controlLot.id = :lotId "
                + " order by t.testCode, t.departmentAnalyzer.id, t.fromDate desc, t.id desc", params, TemporalType.TIMESTAMP);
    }

    /**
     * The state of each target now. Give every target of the lot. Key: target ID.
     */
    public Map<Long, LabControlTargetStatus> findTargetStatuses(List<LabControlTarget> targetsOfLot) {
        Date now = new Date();
        Map<Long, LabControlTargetStatus> out = new HashMap<>();
        for (LabControlTarget t : targetsOfLot) {
            List<LabControlTarget> sameTest = new ArrayList<>();
            for (LabControlTarget o : targetsOfLot) {
                if (LabControlRules.isSameTest(t, o)) {
                    sameTest.add(o);
                }
            }
            out.put(t.getId(), LabControlRules.targetStatus(t, sameTest, now));
        }
        return out;
    }

    /**
     * A target of the lot that is not retired, as it is now, or null.
     */
    public LabControlTarget findTarget(Long lotId, Long targetId) {
        LabControlTarget t = targetId == null ? null : targetFacade.findWithoutCache(targetId);
        return t == null || t.isRetired() || lotId == null || t.getControlLot() == null || !lotId.equals(t.getControlLot().getId())
                ? null : t;
    }

    /**
     * True if the target has not started.
     */
    public boolean isPlanned(LabControlTarget t) {
        return t != null && !t.isRetired() && t.getFromDate() != null && t.getFromDate().after(new Date());
    }

    /**
     * Adds a target for a test that has no target in force.
     *
     * @throws LabControlException if the input is not valid
     */
    public LabControlTarget addTarget(LabControlTarget form, WebUser user) {
        return saveTarget(form, null, null, user);
    }

    /**
     * Changes a target that is in force or planned. The change makes a new
     * record.
     *
     * A target in force is not touched. The new one starts now or later, so
     * earlier results keep their limits.
     *
     * A planned target is retired in the same transaction, because it was never
     * in force. The new one takes its start, or a later one, so the time before
     * the planned start does not change.
     *
     * @param openedState {@link #stateOf(LabControlTarget)} when the user opened
     * the target
     * @throws LabControlException if the input is not valid or the target changed
     * after the user opened it
     */
    public LabControlTarget changeTarget(Long targetId, String openedState, LabControlTarget form, WebUser user) {
        if (targetId == null) {
            throw new LabControlException("Select a target");
        }
        return saveTarget(form, targetId, openedState, user);
    }

    private LabControlTarget saveTarget(LabControlTarget form, Long oldId, String openedState, WebUser user) {
        checkUser(user);
        if (form == null || form.getControlLot() == null) {
            throw new LabControlException("Select a control lot");
        }
        if (form.getDepartmentAnalyzer() == null || form.getDepartmentAnalyzer().getId() == null) {
            throw new LabControlException("Select the department analyzer");
        }
        String code = required(form.getTestCode(), "the test code");
        String unit = optional(form.getUnit(), "The unit");
        if (!isNumber(form.getTargetMean())) {
            throw new LabControlException("Enter the target mean");
        }
        if (!isNumber(form.getTargetSd()) || form.getTargetSd() <= 0) {
            throw new LabControlException("Enter a target SD more than zero");
        }
        if (form.getSource() == null) {
            throw new LabControlException("Select the source");
        }
        materialFacade.lockFirst();
        LabControlLot lot = lockLot(form.getControlLot().getId());
        if (lot.getMaterial() == null || lot.getMaterial().getMaterialType() != LabControlMaterialType.CONTROL) {
            throw new LabControlException("Targets are for control materials only. This lot is a calibrator.");
        }
        DepartmentMachine analyzer = departmentMachineFacade.find(form.getDepartmentAnalyzer().getId());
        if (analyzer == null || analyzer.isRetired()) {
            throw new LabControlException("This department analyzer is not available");
        }
        LabControlTarget old = oldId == null ? null : lockTarget(lot, oldId, openedState);

        LabControlTarget t = new LabControlTarget();
        t.setControlLot(lot);
        t.setDepartmentAnalyzer(analyzer);
        t.setTestCode(code);
        t.setUnit(unit);
        t.setTargetMean(form.getTargetMean());
        t.setTargetSd(form.getTargetSd());
        t.setSource(form.getSource());
        if (old != null && !LabControlRules.isSameTest(old, t)) {
            throw new LabControlException(changed("target"));
        }

        // Whole seconds, because the database column has no part of a second.
        Date now = wholeSeconds(new Date());
        List<LabControlTarget> others = new ArrayList<>(fetchTargets(lot.getId(), analyzer.getId(), code));
        boolean replacesPlanned = old != null && old.getFromDate().after(now);
        if (replacesPlanned) {
            others.remove(old);
            t.setFromDate(startForPlanned(form.getFromDate(), old.getFromDate()));
            if (t.getFromDate().getTime() == old.getFromDate().getTime() && LabControlRules.hasSameValues(old, t)) {
                throw new LabControlException("These values are the same as the planned target");
            }
        } else {
            if (old == null && LabControlRules.findInForce(others, now) != null) {
                throw new LabControlException("This test has a target already. Close this window and use the Change button of that target.");
            }
            t.setFromDate(startFromNow(form.getFromDate(), now, others));
        }
        for (LabControlTarget o : others) {
            if (!o.isRetired() && o.getFromDate().after(now) && o.getFromDate().getTime() == t.getFromDate().getTime()) {
                throw new LabControlException("A different target of this test is planned for the same start. Change that target.");
            }
        }
        LabControlTarget present = LabControlRules.findInForce(others, t.getFromDate());
        if (present != null && LabControlRules.hasSameValues(present, t)) {
            throw new LabControlException("These values are the same as the target that is in force at that time");
        }

        Map<String, Object> before = old == null ? null : snapshot(old);
        if (replacesPlanned) {
            retire(old, "Changed before its start", now, user);
        }
        t.setCreater(user);
        t.setCreatedAt(new Date());
        targetFacade.createAndFlush(t);
        audit(before, snapshot(t), user, "LabControlTarget", old == null ? "Create Control Target" : "Change Control Target", t.getId());
        return t;
    }

    private static Date startForPlanned(Date entered, Date plannedStart) {
        if (entered == null) {
            return plannedStart;
        }
        Date from = wholeSeconds(entered);
        if (!from.before(plannedStart)) {
            return from;
        }
        if (plannedStart.getTime() - from.getTime() < MINUTE) {
            // The page enters minutes, so this is the planned minute.
            return plannedStart;
        }
        throw new LabControlException("The change of a planned target cannot start before the planned start."
                + " To start earlier, retire the planned target and make a new one.");
    }

    private static Date startFromNow(Date entered, Date now, List<LabControlTarget> sameTest) {
        Date from = entered == null ? now : wholeSeconds(entered);
        long lateBy = now.getTime() - from.getTime();
        if (lateBy > 0 && lateBy < MINUTE) {
            // The page enters minutes, so the present minute is "now".
            return now;
        }
        if (from.before(now)) {
            for (LabControlTarget t : sameTest) {
                if (LabControlRules.hasStarted(t, now)) {
                    throw new LabControlException("This test has a target already. A new target cannot start in the past, because"
                            + " earlier results must keep their limits. Leave the start time empty to start now.");
                }
            }
        }
        return from;
    }

    /**
     * Retires a target of the lot that is in force or planned. An older target
     * does not come back. {@link #describeAfterRetire} tells what is in force
     * after it.
     *
     * @param openedState {@link #stateOf(LabControlTarget)} when the user opened
     * the target
     */
    public void retireTarget(Long lotId, Long targetId, String openedState, String reason, WebUser user) {
        checkUser(user);
        String comments = required(reason, "the reason to retire");
        materialFacade.lockFirst();
        // One reading of the clock: the check and the retire time agree.
        Date now = new Date();
        LabControlTarget t = lockTarget(lockLot(lotId), targetId, openedState, now);
        retire(t, comments, wholeSeconds(now), user);
    }

    private void retire(LabControlTarget t, String comments, Date at, WebUser user) {
        Map<String, Object> before = snapshot(t);
        t.setRetired(true);
        t.setRetirer(user);
        t.setRetiredAt(at);
        t.setRetireComments(comments);
        targetFacade.editAndFlush(t);
        audit(before, snapshot(t), user, "LabControlTarget", "Retire Control Target", t.getId());
    }

    private LabControlTarget lockTarget(LabControlLot lot, Long targetId, String openedState) {
        return lockTarget(lot, targetId, openedState, new Date());
    }

    private LabControlTarget lockTarget(LabControlLot lot, Long targetId, String openedState, Date now) {
        LabControlTarget t = targetId == null ? null : targetFacade.findWithLock(targetId);
        if (t == null || t.isRetired() || !lot.equals(t.getControlLot())) {
            throw new LabControlException("This target is not available. It can be retired already.");
        }
        List<LabControlTarget> sameTest = fetchSameTest(t);
        if (!stateOf(sameTest).equals(openedState)) {
            throw new LabControlException(changed("target"));
        }
        if (LabControlRules.targetStatus(t, sameTest, now) == LabControlTargetStatus.REPLACED) {
            throw new LabControlException("A newer target replaced this one. It stays in the list for the earlier results.");
        }
        return t;
    }

    /**
     * What is in force for the test after this target is retired now.
     *
     * @param dateTimePattern the format for a start time
     */
    public String describeAfterRetire(LabControlTarget target, String dateTimePattern) {
        Date now = new Date();
        List<LabControlTarget> others = new ArrayList<>(fetchSameTest(target));
        LabControlTarget present = LabControlRules.findInForce(others, now);
        boolean retiresPresent = target.equals(present);
        others.remove(target);
        LabControlTarget next = LabControlRules.findNextPlanned(others, now);
        String start = next == null ? null : format(next.getFromDate(), dateTimePattern);
        if (present != null && !retiresPresent) {
            return "This target is planned. The target that is in force now (" + values(present) + ") stays in force"
                    + (next == null ? "." : " until " + start + ". Then the next planned target (" + values(next) + ") starts.");
        }
        if (next != null) {
            return "After this, the test has no target until " + start + ". Then the planned target (" + values(next) + ") starts."
                    + (retiresPresent ? " An older target does not come back." : "");
        }
        return "After this, the test has no target until you add a new one."
                + (retiresPresent ? " An older target does not come back." : "");
    }

    private static String values(LabControlTarget t) {
        return "mean " + number(t.getTargetMean()) + ", SD " + number(t.getTargetSd());
    }

    private static String number(Double value) {
        return value == null ? "" : BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    /**
     * Department analyzers that can have targets, by department and analyzer name.
     */
    public List<DepartmentMachine> findDepartmentAnalyzers() {
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        return departmentMachineFacade.findByJpql("select dm from DepartmentMachine dm "
                + " where dm.retired = :ret and dm.machine is not null and dm.machine.retired = :ret "
                + " and dm.department is not null "
                + " order by dm.department.name, dm.machine.name, dm.name, dm.id", params, TemporalType.TIMESTAMP);
    }

    /**
     * Test codes from Analyzer Tests of the analyzer, for suggestions.
     */
    @SuppressWarnings("unchecked")
    public List<String> findTestCodes(DepartmentMachine departmentAnalyzer, String query) {
        String text = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (departmentAnalyzer == null || departmentAnalyzer.getMachine() == null || !isLatin1(text)) {
            return new ArrayList<>();
        }
        Map<String, Object> params = new HashMap<>();
        params.put("type", ItemType.AnalyzerTest);
        params.put("machineId", departmentAnalyzer.getMachine().getId());
        params.put("ret", false);
        params.put("q", "%" + text + "%");
        return (List<String>) itemFacade.findLightsByJpqlStrict("select distinct i.code from Item i "
                + " where i.itemType = :type and i.machine.id = :machineId and i.retired = :ret "
                + " and i.code is not null and (lower(i.code) like :q or lower(i.name) like :q) "
                + " order by i.code", params, TemporalType.TIMESTAMP, MAX_CODE_SUGGESTIONS);
    }

    /**
     * The item table is latin1 in some databases (windows-1252 in Java). MySQL
     * refuses to compare such a column with a letter that latin1 does not have.
     * Lower case is necessary: the upper case of the micro sign is not in latin1.
     */
    private static boolean isLatin1(String text) {
        return Charset.forName("windows-1252").newEncoder().canEncode(text);
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Queries">
    // These use the overloads that throw on a query error. An empty list must mean
    // "nothing found", or a number that is in use could be saved.
    List<LabControlLot> fetchActiveLots(String sampleNumber) {
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("act", true);
        params.put("num", sampleNumber.toLowerCase(Locale.ROOT));
        return lotFacade.findByJpql("select l from LabControlLot l where l.retired = :ret and l.active = :act "
                + " and lower(l.registeredSampleNumber) = :num order by l.id desc", params, TemporalType.TIMESTAMP);
    }

    List<LabControlLot> fetchLotsOfMaterial(Long materialId) {
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("matId", materialId);
        return lotFacade.findByJpql("select l from LabControlLot l where l.retired = :ret and l.material.id = :matId",
                params, TemporalType.TIMESTAMP);
    }

    /**
     * All targets of one test on one department analyzer, retired ones included.
     */
    List<LabControlTarget> fetchTargets(Long lotId, Long departmentAnalyzerId, String testCode) {
        Map<String, Object> params = new HashMap<>();
        params.put("lotId", lotId);
        params.put("daId", departmentAnalyzerId);
        params.put("code", testCode.toLowerCase(Locale.ROOT));
        return targetFacade.findByJpqlWithoutCache("select t from LabControlTarget t where t.controlLot.id = :lotId "
                + " and t.departmentAnalyzer.id = :daId and lower(t.testCode) = :code", params, TemporalType.TIMESTAMP);
    }

    private List<LabControlTarget> fetchSameTest(LabControlTarget t) {
        return fetchTargets(t.getControlLot().getId(), t.getDepartmentAnalyzer().getId(), t.getTestCode());
    }

    /**
     * True if a lot of the material has a target, retired ones included.
     */
    boolean hasLotsWithTargets(Long materialId) {
        Map<String, Object> params = new HashMap<>();
        params.put("matId", materialId);
        return targetFacade.findLongByJpqlStrict("select count(t) from LabControlTarget t where t.controlLot.material.id = :matId", params) > 0;
    }

    /**
     * True if a patient sample has this ID or sample ID, cancelled and retired
     * samples included.
     */
    boolean isPatientSampleNumber(Long number) {
        Map<String, Object> params = new HashMap<>();
        params.put("num", number);
        return patientSampleFacade.findLongByJpqlStrict("select count(ps) from PatientSample ps where ps.id = :num", params) > 0
                || patientSampleFacade.findLongByJpqlStrict("select count(ps) from PatientSample ps where ps.sampleId = :num", params) > 0;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Changes by other users">
    // The page keeps the state of the record that the user opened. A save gives it
    // back, and is refused when the record is different now.
    public String stateOf(LabControlMaterial m) {
        return token(snapshot(m));
    }

    public String stateOf(LabControlLot l) {
        Map<String, Object> s = snapshot(l);
        s.put("material", l.getMaterial() == null ? null : l.getMaterial().getId());
        return token(s);
    }

    /**
     * The state of all targets of the same test, because a new target or a start
     * changes what a change or a retire of this one does.
     */
    public String stateOf(LabControlTarget t) {
        return stateOf(fetchSameTest(t));
    }

    private static String stateOf(List<LabControlTarget> sameTest) {
        Date now = new Date();
        Map<Long, String> s = new TreeMap<>();
        for (LabControlTarget t : sameTest) {
            s.put(t.getId(), LabControlRules.targetStatus(t, sameTest, now) + " " + token(snapshot(t)));
        }
        return s.toString();
    }

    /**
     * The state as text. Each name and value has its length in front, so free
     * text cannot look like the next field.
     */
    private static String token(Map<String, Object> fields) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> e : fields.entrySet()) {
            sb.append(e.getKey().length()).append(':').append(e.getKey()).append('=');
            if (e.getValue() == null) {
                sb.append('~');
            } else {
                String v = String.valueOf(e.getValue());
                sb.append(v.length()).append(':').append(v);
            }
            sb.append(';');
        }
        return sb.toString();
    }

    private static String changed(String what) {
        return "This " + what + " changed after you opened it. Close this window and open the " + what + " again.";
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Input and audit">
    private static void checkUser(WebUser user) {
        if (user == null) {
            throw new LabControlException("Log in again to save the changes");
        }
    }

    private static String required(String text, String what) {
        String t = LabControlRules.clean(text);
        if (t == null) {
            throw new LabControlException("Enter " + what);
        }
        return checkLength(t, "The text for " + what);
    }

    private static String optional(String text, String what) {
        String t = LabControlRules.clean(text);
        return t == null ? null : checkLength(t, what);
    }

    private static String checkLength(String text, String what) {
        if (text.length() > MAX_TEXT_LENGTH) {
            throw new LabControlException(what + " can have a maximum of " + MAX_TEXT_LENGTH + " characters");
        }
        return text;
    }

    private static boolean isNumber(Double value) {
        return value != null && !value.isNaN() && !value.isInfinite();
    }

    private static boolean sameText(String a, String b) {
        String x = LabControlRules.clean(a);
        String y = LabControlRules.clean(b);
        return x == null ? y == null : x.equalsIgnoreCase(y);
    }

    /**
     * The page shows two spaces between words as one.
     */
    private static String oneSpace(String text) {
        return text == null ? null : text.replaceAll("\\s+", " ");
    }

    private static Date wholeSeconds(Date date) {
        return new Date(date.getTime() / 1000L * 1000L);
    }

    private void audit(Map<String, Object> before, Map<String, Object> after, WebUser user, String entityType, String trigger, Long id) {
        auditService.logAudit(before, after, user, entityType, trigger, id);
    }

    private static Map<String, Object> snapshot(LabControlMaterial m) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("id", m.getId());
        s.put("name", m.getName());
        s.put("manufacturer", m.getManufacturer());
        s.put("type", m.getMaterialType());
        s.put("retired", m.isRetired());
        s.put("retireComments", m.getRetireComments());
        return s;
    }

    private static Map<String, Object> snapshot(LabControlLot l) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("id", l.getId());
        s.put("material", l.getMaterial() == null ? null : l.getMaterial().getName());
        s.put("lotNumber", l.getLotNumber());
        s.put("level", l.getControlLevel());
        s.put("expiryDate", format(l.getExpiryDate(), "yyyy-MM-dd"));
        s.put("openDate", format(l.getOpenDate(), "yyyy-MM-dd"));
        s.put("registeredSampleNumber", l.getRegisteredSampleNumber());
        s.put("active", l.isActive());
        s.put("retired", l.isRetired());
        s.put("retireComments", l.getRetireComments());
        return s;
    }

    private static Map<String, Object> snapshot(LabControlTarget t) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("id", t.getId());
        s.put("controlLotId", t.getControlLot() == null ? null : t.getControlLot().getId());
        s.put("departmentAnalyzerId", t.getDepartmentAnalyzer() == null ? null : t.getDepartmentAnalyzer().getId());
        s.put("testCode", t.getTestCode());
        s.put("unit", t.getUnit());
        s.put("targetMean", t.getTargetMean());
        s.put("targetSd", t.getTargetSd());
        s.put("source", t.getSource());
        s.put("fromDate", format(t.getFromDate(), "yyyy-MM-dd HH:mm:ss"));
        s.put("retired", t.isRetired());
        s.put("retireComments", t.getRetireComments());
        return s;
    }

    private static String format(Date date, String pattern) {
        return date == null ? null : new SimpleDateFormat(pattern).format(date);
    }
    // </editor-fold>
}
