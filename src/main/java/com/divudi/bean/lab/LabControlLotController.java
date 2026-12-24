package com.divudi.bean.lab;

import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.lab.LabControlExpiryStatus;
import com.divudi.core.data.lab.LabControlMaterialType;
import com.divudi.core.data.lab.LabControlTargetSource;
import com.divudi.core.data.lab.LabControlTargetStatus;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.LabControlLot;
import com.divudi.core.entity.lab.LabControlMaterial;
import com.divudi.core.entity.lab.LabControlTarget;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.lab.LabControlException;
import com.divudi.service.lab.LabControlRules;
import com.divudi.service.lab.LabControlService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.PrimeFaces;

/**
 * Lab Administration, Control Lots and Targets page.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
@Named
@SessionScoped
public class LabControlLotController implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final String STALE_DIALOG = "Another record was opened. Close this window and open the record again.";

    @EJB
    LabControlService labControlService;
    @Inject
    SessionController sessionController;
    @Inject
    WebUserController webUserController;

    // Null until the first read, so a refresh or a new session also loads the list.
    private List<LabControlLot> lots;
    private List<LabControlMaterial> materials = new ArrayList<>();
    private List<DepartmentMachine> departmentAnalyzers = new ArrayList<>();
    private long expiryWarningDays;
    private int expiredCount;
    private int nearExpiryCount;

    // The warnings of the last saved lot. They stay on the page until the next action.
    private List<String> lotWarnings = new ArrayList<>();

    // The lot whose targets are on the page
    private LabControlLot selectedLot;
    private List<LabControlTarget> allTargets = new ArrayList<>();
    private Map<Long, LabControlTargetStatus> targetStatuses = new HashMap<>();
    private boolean showTargetHistory;

    // Dialogs. Each dialog posts the key of the record it was opened for, with the state
    // of the record at that time. So a dialog that another tab opened later cannot change
    // a different record, or hide a change by another user.
    private LabControlLot draftLot;
    private String draftLotOpenedState;
    private boolean draftLotFixed;
    private String submittedLotKey;
    private String lotError;

    private LabControlTarget draftTarget;
    // The target that the open change is for, null for a new target
    private LabControlTarget changingTarget;
    private boolean changingPlannedTarget;
    private String changingTargetOpenedState;
    private String submittedTargetKey;
    private String targetError;

    private LabControlLot retiringLot;
    private LabControlTarget retiringTarget;
    private String retiringTargetOpenedState;
    private String retireText;
    private String submittedRetireKey;
    private String retireReason;
    private String retireError;

    public LabControlLotController() {
    }

    // <editor-fold defaultstate="collapsed" desc="Navigation">
    public String navigateToControlLots() {
        if (!isPermitted()) {
            JsfUtil.addErrorMessage("You do not have the privilege for this page");
            return "";
        }
        draftLot = null;
        draftTarget = null;
        changingTarget = null;
        retiringLot = null;
        retiringTarget = null;
        lotError = null;
        targetError = null;
        retireError = null;
        lotWarnings = new ArrayList<>();
        showTargetHistory = false;
        selectedLot = null;
        fillTargets();
        fillLots();
        return "/admin/lims/control_lots?faces-redirect=true";
    }
    // </editor-fold>

    private boolean isPermitted() {
        return webUserController.hasPrivilege(LabControlMaterialController.PRIVILEGE);
    }

    // <editor-fold defaultstate="collapsed" desc="Lots">
    private void fillLots() {
        lots = labControlService.findLots();
        expiryWarningDays = labControlService.getExpiryWarningDays();
        expiredCount = 0;
        nearExpiryCount = 0;
        for (LabControlLot l : lots) {
            if (l.isActive()) {
                LabControlExpiryStatus s = getExpiryStatus(l);
                if (s == LabControlExpiryStatus.EXPIRED) {
                    expiredCount++;
                } else if (s == LabControlExpiryStatus.NEAR_EXPIRY) {
                    nearExpiryCount++;
                }
            }
        }
    }

    private void loadLotsOnFirstRead() {
        if (lots == null) {
            fillLots();
        }
    }

    public LabControlExpiryStatus getExpiryStatus(LabControlLot lot) {
        return lot == null ? LabControlExpiryStatus.VALID
                : LabControlRules.expiryStatus(lot.getExpiryDate(), new Date(), expiryWarningDays);
    }

    public String getExpiryText(LabControlLot lot) {
        if (lot == null || lot.getExpiryDate() == null) {
            return "";
        }
        long days = LabControlRules.daysToExpiry(lot.getExpiryDate(), new Date());
        if (days < 0) {
            return "Expired";
        }
        return days == 0 ? "Expires today" : "Expires in " + days + (days == 1 ? " day" : " days");
    }

    public void prepareAddLot() {
        lotError = null;
        lotWarnings = new ArrayList<>();
        materials = labControlService.findMaterials();
        draftLotFixed = false;
        draftLot = new LabControlLot();
        draftLot.setActive(true);
        draftLotOpenedState = null;
        PrimeFaces.current().executeScript("PF('dlgLot').show()");
    }

    /**
     * Opens the lot whose ID the button posts.
     */
    public void prepareEditLot() {
        lotError = null;
        lotWarnings = new ArrayList<>();
        materials = labControlService.findMaterials();
        draftLot = labControlService.findLot(LabControlMaterialController.requestId("lotId"));
        if (draftLot == null) {
            JsfUtil.addErrorMessage("This lot is not available");
            fillLots();
            return;
        }
        draftLotOpenedState = labControlService.stateOf(draftLot);
        draftLotFixed = labControlService.hasTargets(draftLot);
        PrimeFaces.current().executeScript("PF('dlgLot').show()");
    }

    public void saveLot() {
        lotError = null;
        if (!isPermitted()) {
            lotError = "You do not have the privilege to save";
            return;
        }
        if (draftLot == null || !getLotKey().equals(submittedLotKey)) {
            draftLot = null;
            lotError = STALE_DIALOG;
            return;
        }
        try {
            LabControlLot saved = labControlService.saveLot(draftLot, draftLotOpenedState, sessionController.getLoggedUser());
            draftLot = null;
            lotWarnings = labControlService.findLotWarnings(saved);
            if (saved.equals(selectedLot)) {
                selectedLot = saved;
            }
            JsfUtil.addSuccessMessage("Saved " + labControlService.describe(saved));
            PrimeFaces.current().executeScript("PF('dlgLot').hide()");
        } catch (LabControlException ex) {
            lotError = ex.getMessage();
        }
        fillLots();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Targets">
    /**
     * Shows the targets of the lot whose ID the button posts.
     */
    public void openTargets() {
        lotWarnings = new ArrayList<>();
        showTargetHistory = false;
        selectedLot = labControlService.findLot(LabControlMaterialController.requestId("lotId"));
        if (selectedLot == null) {
            JsfUtil.addErrorMessage("This lot is not available");
            fillLots();
        }
        fillTargets();
    }

    private void fillTargets() {
        allTargets = labControlService.findTargets(selectedLot);
        targetStatuses = labControlService.findTargetStatuses(allTargets);
    }

    /**
     * The targets in force and planned. With the history: all targets.
     */
    public List<LabControlTarget> getTargets() {
        if (showTargetHistory) {
            return allTargets;
        }
        List<LabControlTarget> list = new ArrayList<>();
        for (LabControlTarget t : allTargets) {
            if (isChangeable(t)) {
                list.add(t);
            }
        }
        return list;
    }

    public LabControlTargetStatus getTargetStatus(LabControlTarget t) {
        return t == null ? null : targetStatuses.get(t.getId());
    }

    /**
     * True for a target that is in force or planned.
     */
    public boolean isChangeable(LabControlTarget t) {
        LabControlTargetStatus s = getTargetStatus(t);
        return s == LabControlTargetStatus.IN_FORCE || s == LabControlTargetStatus.PLANNED;
    }

    /**
     * Targets are for controls. A calibrator lot has none.
     */
    public boolean isTargetsAllowed() {
        return selectedLot != null && selectedLot.getMaterial() != null
                && selectedLot.getMaterial().getMaterialType() == LabControlMaterialType.CONTROL;
    }

    /**
     * True if the lot that the button posts is the lot on the page now. Another
     * tab of the same session can open a different lot.
     */
    private boolean isShownLot() {
        Long lotId = LabControlMaterialController.requestId("lotId");
        if (selectedLot != null && selectedLot.getId().equals(lotId)) {
            return true;
        }
        JsfUtil.addErrorMessage("Another record was opened in a different tab. Check the lot on this page and try again.");
        return false;
    }

    /**
     * The target whose ID the button posts, as it is now. Null, with a message,
     * when it is not a target of the lot on the page.
     */
    private LabControlTarget findPostedTarget() {
        fillTargets();
        if (!isShownLot()) {
            return null;
        }
        LabControlTarget t = labControlService.findTarget(selectedLot.getId(), LabControlMaterialController.requestId("targetId"));
        if (t == null || !isChangeable(t)) {
            JsfUtil.addErrorMessage("This target changed. Check the list and try again.");
            return null;
        }
        return t;
    }

    public void prepareAddTarget() {
        if (!isShownLot()) {
            fillTargets();
            return;
        }
        changingTarget = null;
        changingPlannedTarget = false;
        changingTargetOpenedState = null;
        draftTarget = new LabControlTarget();
        openTargetDialog();
    }

    /**
     * Opens the target whose ID the button posts. The change makes a new target
     * with the present values. For a planned target it also has the planned start.
     */
    public void prepareChangeTarget() {
        LabControlTarget old = findPostedTarget();
        if (old == null) {
            return;
        }
        changingTarget = old;
        changingPlannedTarget = labControlService.isPlanned(old);
        changingTargetOpenedState = labControlService.stateOf(old);
        draftTarget = new LabControlTarget();
        draftTarget.setDepartmentAnalyzer(old.getDepartmentAnalyzer());
        draftTarget.setTestCode(old.getTestCode());
        draftTarget.setUnit(old.getUnit());
        draftTarget.setTargetMean(old.getTargetMean());
        draftTarget.setTargetSd(old.getTargetSd());
        draftTarget.setSource(old.getSource());
        draftTarget.setFromDate(changingPlannedTarget ? old.getFromDate() : null);
        openTargetDialog();
    }

    private void openTargetDialog() {
        targetError = null;
        lotWarnings = new ArrayList<>();
        departmentAnalyzers = labControlService.findDepartmentAnalyzers();
        draftTarget.setControlLot(selectedLot);
        PrimeFaces.current().executeScript("PF('dlgTarget').show()");
    }

    public List<String> completeTestCodes(String query) {
        return labControlService.findTestCodes(draftTarget == null ? null : draftTarget.getDepartmentAnalyzer(), query);
    }

    public void saveTarget() {
        targetError = null;
        if (!isPermitted()) {
            targetError = "You do not have the privilege to save";
            return;
        }
        if (draftTarget == null || !getTargetKey().equals(submittedTargetKey)) {
            draftTarget = null;
            targetError = STALE_DIALOG;
            return;
        }
        try {
            LabControlTarget saved = changingTarget == null
                    ? labControlService.addTarget(draftTarget, sessionController.getLoggedUser())
                    : labControlService.changeTarget(changingTarget.getId(), changingTargetOpenedState, draftTarget, sessionController.getLoggedUser());
            draftTarget = null;
            JsfUtil.addSuccessMessage("Saved the target of " + saved.getTestCode());
            PrimeFaces.current().executeScript("PF('dlgTarget').hide()");
        } catch (LabControlException ex) {
            targetError = ex.getMessage();
        }
        fillTargets();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Retire">
    /**
     * Opens the retire window for the lot whose ID the button posts.
     */
    public void prepareRetireLot() {
        retiringTarget = null;
        retiringLot = labControlService.findLot(LabControlMaterialController.requestId("lotId"));
        if (retiringLot == null) {
            JsfUtil.addErrorMessage("This lot is not available");
            fillLots();
            return;
        }
        retireText = "The lot becomes inactive and leaves the list.";
        openRetireDialog();
    }

    /**
     * Opens the retire window for the target whose ID the button posts.
     */
    public void prepareRetireTarget() {
        retiringLot = null;
        retiringTarget = findPostedTarget();
        if (retiringTarget == null) {
            return;
        }
        retiringTargetOpenedState = labControlService.stateOf(retiringTarget);
        retireText = labControlService.describeAfterRetire(retiringTarget,
                sessionController.getApplicationPreference().getLongDateTimeFormat());
        openRetireDialog();
    }

    private void openRetireDialog() {
        retireReason = null;
        retireError = null;
        lotWarnings = new ArrayList<>();
        PrimeFaces.current().executeScript("PF('dlgRetire').show()");
    }

    public void retire() {
        retireError = null;
        if (!isPermitted()) {
            retireError = "You do not have the privilege to retire";
            return;
        }
        if ((retiringLot == null && retiringTarget == null) || !getRetireKey().equals(submittedRetireKey)) {
            retiringLot = null;
            retiringTarget = null;
            retireError = STALE_DIALOG;
            return;
        }
        try {
            if (retiringLot != null) {
                labControlService.retireLot(retiringLot.getId(), retireReason, sessionController.getLoggedUser());
                if (retiringLot.equals(selectedLot)) {
                    selectedLot = null;
                }
            } else {
                labControlService.retireTarget(retiringTarget.getControlLot().getId(), retiringTarget.getId(),
                        retiringTargetOpenedState, retireReason, sessionController.getLoggedUser());
            }
            retiringLot = null;
            retiringTarget = null;
            JsfUtil.addSuccessMessage("Retired");
            PrimeFaces.current().executeScript("PF('dlgRetire').hide()");
        } catch (LabControlException ex) {
            retireError = ex.getMessage();
        }
        fillLots();
        fillTargets();
    }

    public String getRetireText() {
        return retireText;
    }

    /**
     * The lot of the retire window: the lot to retire, or the lot of the target.
     */
    public LabControlLot getRetireLot() {
        return retiringLot != null ? retiringLot : retiringTarget != null ? retiringTarget.getControlLot() : null;
    }

    public LabControlTarget getRetiringTarget() {
        return retiringTarget;
    }
    // </editor-fold>

    /**
     * The department, the analyzer and the name of the department analyzer.
     */
    public String describeAnalyzer(DepartmentMachine da) {
        if (da == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        if (da.getDepartment() != null) {
            sb.append(da.getDepartment().getName()).append(" - ");
        }
        String machine = da.getMachine() == null ? null : da.getMachine().getName();
        String name = LabControlRules.clean(da.getName());
        sb.append(machine == null ? "" : machine);
        if (name != null && !name.equalsIgnoreCase(machine)) {
            sb.append(" (").append(name).append(")");
        }
        return sb.toString();
    }

    // <editor-fold defaultstate="collapsed" desc="Getters and Setters">
    public LabControlTargetSource[] getTargetSources() {
        return LabControlTargetSource.values();
    }

    public List<LabControlLot> getLots() {
        loadLotsOnFirstRead();
        return lots;
    }

    public List<LabControlMaterial> getMaterials() {
        return materials;
    }

    public List<DepartmentMachine> getDepartmentAnalyzers() {
        return departmentAnalyzers;
    }

    public long getExpiryWarningDays() {
        return expiryWarningDays;
    }

    public int getExpiredCount() {
        loadLotsOnFirstRead();
        return expiredCount;
    }

    public int getNearExpiryCount() {
        loadLotsOnFirstRead();
        return nearExpiryCount;
    }

    public List<String> getLotWarnings() {
        return lotWarnings;
    }

    public LabControlLot getSelectedLot() {
        return selectedLot;
    }

    public boolean isShowTargetHistory() {
        return showTargetHistory;
    }

    public void setShowTargetHistory(boolean showTargetHistory) {
        this.showTargetHistory = showTargetHistory;
    }

    public LabControlLot getDraftLot() {
        return draftLot;
    }

    /**
     * True when the material, lot number and level of the open lot cannot change.
     */
    public boolean isDraftLotFixed() {
        return draftLotFixed;
    }

    public String getLotKey() {
        return draftLot == null ? "none" : draftLot.getId() == null ? "new" : draftLot.getId() + "-" + draftLotOpenedState.hashCode();
    }

    public void setLotKey(String lotKey) {
        this.submittedLotKey = lotKey;
    }

    public String getLotError() {
        return lotError;
    }

    public LabControlTarget getDraftTarget() {
        return draftTarget;
    }

    public boolean isDraftTargetChange() {
        return changingTarget != null;
    }

    /**
     * True when the open change is for a target that has not started.
     */
    public boolean isDraftTargetChangePlanned() {
        return changingTarget != null && changingPlannedTarget;
    }

    /**
     * The lot, and for a change also the target. The dialog does not post these.
     */
    public String getTargetKey() {
        if (draftTarget == null) {
            return "none";
        }
        String key = "lot" + draftTarget.getControlLot().getId();
        return key + (changingTarget == null ? "-new" : "-target" + changingTarget.getId() + "-" + changingTargetOpenedState.hashCode());
    }

    public void setTargetKey(String targetKey) {
        this.submittedTargetKey = targetKey;
    }

    public String getTargetError() {
        return targetError;
    }

    public String getRetireKey() {
        return retiringLot != null ? "lot" + retiringLot.getId()
                : retiringTarget != null ? "target" + retiringTarget.getId() + "-" + retiringTargetOpenedState.hashCode() : "none";
    }

    public void setRetireKey(String retireKey) {
        this.submittedRetireKey = retireKey;
    }

    public String getRetireReason() {
        return retireReason;
    }

    public void setRetireReason(String retireReason) {
        this.retireReason = retireReason;
    }

    public String getRetireError() {
        return retireError;
    }
    // </editor-fold>

}
