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
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.context.FacesContext;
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
    private static final String LOT_WINDOW = "lot";
    private static final String TARGET_WINDOW = "target";
    private static final String RETIRE_WINDOW = "retire";
    private static final String REQUEST_STATUSES = "labControlTargetStatuses";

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

    // The warnings of the last saved lot. They stay on the page until the next action.
    private List<String> lotWarnings = new ArrayList<>();

    // The lot whose targets are on the page
    private LabControlLot selectedLot;
    private List<LabControlTarget> allTargets = new ArrayList<>();
    private boolean showTargetHistory;

    // The open windows, with the state of the record when the user opened it. Each window
    // posts its key, so a window of an older tab cannot change the record of a newer one.
    // The state shows a change by another user.
    // An atomic reference: a save clears its own window only, also when another tab opens
    // a window at the same moment.
    private final AtomicReference<OpenLot> openLot = new AtomicReference<>();
    private final AtomicReference<OpenTarget> openTarget = new AtomicReference<>();
    private final AtomicReference<OpenRetire> openRetire = new AtomicReference<>();

    private static final class OpenLot extends WindowRequest.Window {

        private static final long serialVersionUID = 1L;

        private final LabControlLot draft;
        private final String openedState;
        // True when the material, lot number and level cannot change
        private final boolean fixed;

        private OpenLot(LabControlLot draft, String openedState, boolean fixed) {
            this.draft = draft;
            this.openedState = openedState;
            this.fixed = fixed;
        }
    }

    private static final class OpenTarget extends WindowRequest.Window {

        private static final long serialVersionUID = 1L;

        private final LabControlTarget draft;
        // The target that the change is for, null for a new target
        private final LabControlTarget changing;
        private final boolean changingPlanned;
        private final String openedState;

        private OpenTarget(LabControlTarget draft, LabControlTarget changing, boolean changingPlanned, String openedState) {
            this.draft = draft;
            this.changing = changing;
            this.changingPlanned = changingPlanned;
            this.openedState = openedState;
        }
    }

    private static final class OpenRetire extends WindowRequest.Window {

        private static final long serialVersionUID = 1L;

        // The lot to retire, or the lot of the target
        private final LabControlLot lot;
        // Null to retire the lot
        private final LabControlTarget target;
        private final String openedState;
        private final String text;

        private OpenRetire(LabControlLot lot, LabControlTarget target, String openedState, String text) {
            this.lot = lot;
            this.target = target;
            this.openedState = openedState;
            this.text = text;
        }
    }

    public LabControlLotController() {
    }

    // <editor-fold defaultstate="collapsed" desc="Navigation">
    public String navigateToControlLots() {
        if (!isPermitted()) {
            JsfUtil.addErrorMessage("You do not have the privilege for this page");
            return "";
        }
        openLot.set(null);
        openTarget.set(null);
        openRetire.set(null);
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
    }

    /**
     * Counts for today on each read. The page can stay open past midnight.
     */
    private int countActiveLots(LabControlExpiryStatus status) {
        loadLotsOnFirstRead();
        int count = 0;
        for (LabControlLot l : lots) {
            if (l.isActive() && getExpiryStatus(l) == status) {
                count++;
            }
        }
        return count;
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

    private static WindowRequest<OpenLot> lotRequest() {
        return WindowRequest.of(LOT_WINDOW, "hidLotKey", () -> new OpenLot(new LabControlLot(), null, false));
    }

    private OpenLot shownLot() {
        return lotRequest().current(openLot.get());
    }

    public void prepareAddLot() {
        lotWarnings = new ArrayList<>();
        materials = labControlService.findMaterials();
        LabControlLot lot = new LabControlLot();
        lot.setActive(true);
        openLot.set(lotRequest().open(new OpenLot(lot, null, false)));
        PrimeFaces.current().executeScript("PF('dlgLot').show()");
    }

    /**
     * Opens the lot whose ID the button posts.
     */
    public void prepareEditLot() {
        lotWarnings = new ArrayList<>();
        materials = labControlService.findMaterials();
        LabControlLot lot = labControlService.findLot(LabControlMaterialController.requestId("lotId"));
        if (lot == null) {
            lotRequest().close();
            JsfUtil.addErrorMessage("This lot is not available");
            fillLots();
            return;
        }
        openLot.set(lotRequest().open(new OpenLot(lot, labControlService.stateOf(lot), labControlService.hasTargets(lot))));
        PrimeFaces.current().executeScript("PF('dlgLot').show()");
    }

    public void saveLot() {
        WindowRequest<OpenLot> request = lotRequest();
        if (!isPermitted()) {
            request.setError("You do not have the privilege to save");
            return;
        }
        OpenLot open = request.posted();
        if (open == null) {
            request.close();
            request.setError(STALE_DIALOG);
            return;
        }
        try {
            LabControlLot saved = labControlService.saveLot(open.draft, open.openedState, sessionController.getLoggedUser());
            openLot.compareAndSet(open, null);
            request.close();
            lotWarnings = labControlService.findLotWarnings(saved);
            if (saved.equals(selectedLot)) {
                selectedLot = saved;
            }
            JsfUtil.addSuccessMessage("Saved " + labControlService.describe(saved));
            PrimeFaces.current().executeScript("PF('dlgLot').hide()");
        } catch (LabControlException ex) {
            request.setError(ex.getMessage());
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
        requestMap().remove(REQUEST_STATUSES);
    }

    /**
     * The status of each target at the time of this request, worked out one time
     * for each request. A planned target can start while the page is open.
     */
    @SuppressWarnings("unchecked")
    private Map<Long, LabControlTargetStatus> targetStatuses() {
        return (Map<Long, LabControlTargetStatus>) requestMap()
                .computeIfAbsent(REQUEST_STATUSES, k -> labControlService.findTargetStatuses(allTargets));
    }

    private static Map<String, Object> requestMap() {
        return FacesContext.getCurrentInstance().getExternalContext().getRequestMap();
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
        return t == null ? null : targetStatuses().get(t.getId());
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
     * The lot on the page, if it is the lot that the button posts. Another tab of
     * the same session can open a different lot, so the caller keeps this one lot
     * and does not read the field again. Null, with a message, when it is another lot.
     */
    private LabControlLot postedShownLot() {
        LabControlLot lot = selectedLot;
        Long lotId = LabControlMaterialController.requestId("lotId");
        if (lot != null && lot.getId().equals(lotId)) {
            return lot;
        }
        JsfUtil.addErrorMessage("Another record was opened in a different tab. Check the lot on this page and try again.");
        return null;
    }

    /**
     * The target whose ID the button posts, as it is now. Null, with a message,
     * when it is not a target of the lot on the page.
     */
    private LabControlTarget findPostedTarget() {
        fillTargets();
        LabControlLot lot = postedShownLot();
        if (lot == null) {
            return null;
        }
        LabControlTarget t = labControlService.findTarget(lot.getId(), LabControlMaterialController.requestId("targetId"));
        if (t == null || !isChangeable(t)) {
            JsfUtil.addErrorMessage("This target changed. Check the list and try again.");
            return null;
        }
        return t;
    }

    private static WindowRequest<OpenTarget> targetRequest() {
        return WindowRequest.of(TARGET_WINDOW, "hidTargetKey", () -> new OpenTarget(new LabControlTarget(), null, false, null));
    }

    private OpenTarget shownTarget() {
        return targetRequest().current(openTarget.get());
    }

    public void prepareAddTarget() {
        LabControlLot lot = postedShownLot();
        if (lot == null) {
            targetRequest().close();
            fillTargets();
            return;
        }
        LabControlTarget draft = new LabControlTarget();
        draft.setControlLot(lot);
        openTargetWindow(new OpenTarget(draft, null, false, null));
    }

    /**
     * Opens the target whose ID the button posts. The change makes a new target
     * with the present values. For a planned target it also has the planned start.
     */
    public void prepareChangeTarget() {
        LabControlTarget old = findPostedTarget();
        if (old == null) {
            targetRequest().close();
            return;
        }
        boolean planned = labControlService.isPlanned(old);
        String state = labControlService.stateOf(old);
        LabControlTarget draft = new LabControlTarget();
        draft.setControlLot(old.getControlLot());
        draft.setDepartmentAnalyzer(old.getDepartmentAnalyzer());
        draft.setTestCode(old.getTestCode());
        draft.setUnit(old.getUnit());
        draft.setTargetMean(old.getTargetMean());
        draft.setTargetSd(old.getTargetSd());
        draft.setSource(old.getSource());
        draft.setFromDate(planned ? old.getFromDate() : null);
        openTargetWindow(new OpenTarget(draft, old, planned, state));
    }

    private void openTargetWindow(OpenTarget open) {
        lotWarnings = new ArrayList<>();
        departmentAnalyzers = labControlService.findDepartmentAnalyzers();
        openTarget.set(targetRequest().open(open));
        PrimeFaces.current().executeScript("PF('dlgTarget').show()");
    }

    /**
     * The autocomplete runs this when the request values are read, before JSF
     * writes the posted values into the window. So the analyzer comes from the
     * posted value of the analyzer list, as the window of this tab shows it. Only
     * an analyzer that the page offers is used. Without a posted value (the
     * analyzer of a change is text), the analyzer of the window is used.
     */
    public List<String> completeTestCodes(String query) {
        DepartmentMachine analyzer;
        String posted = postedAnalyzerId();
        if (posted == null) {
            LabControlTarget draft = getDraftTarget();
            analyzer = draft == null ? null : draft.getDepartmentAnalyzer();
        } else {
            analyzer = offeredAnalyzer(posted);
        }
        return labControlService.findTestCodes(analyzer, query);
    }

    private static String postedAnalyzerId() {
        for (Map.Entry<String, String> p : FacesContext.getCurrentInstance().getExternalContext()
                .getRequestParameterMap().entrySet()) {
            if (p.getKey().equals("cmbAnalyzer_input") || p.getKey().endsWith(":cmbAnalyzer_input")) {
                return p.getValue() == null ? "" : p.getValue().trim();
            }
        }
        return null;
    }

    private DepartmentMachine offeredAnalyzer(String id) {
        for (DepartmentMachine da : departmentAnalyzers) {
            if (da.getId() != null && String.valueOf(da.getId()).equals(id)) {
                return da;
            }
        }
        return null;
    }

    public void saveTarget() {
        WindowRequest<OpenTarget> request = targetRequest();
        if (!isPermitted()) {
            request.setError("You do not have the privilege to save");
            return;
        }
        OpenTarget open = request.posted();
        if (open == null) {
            request.close();
            request.setError(STALE_DIALOG);
            return;
        }
        try {
            LabControlTarget saved = open.changing == null
                    ? labControlService.addTarget(open.draft, sessionController.getLoggedUser())
                    : labControlService.changeTarget(open.changing.getId(), open.openedState, open.draft, sessionController.getLoggedUser());
            openTarget.compareAndSet(open, null);
            request.close();
            JsfUtil.addSuccessMessage("Saved the target of " + saved.getTestCode());
            PrimeFaces.current().executeScript("PF('dlgTarget').hide()");
        } catch (LabControlException ex) {
            request.setError(ex.getMessage());
        }
        fillTargets();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Retire">
    private static WindowRequest<OpenRetire> retireRequest() {
        return WindowRequest.of(RETIRE_WINDOW, "hidRetireKey", () -> null);
    }

    private OpenRetire shownRetire() {
        return retireRequest().current(openRetire.get());
    }

    /**
     * Opens the retire window for the lot whose ID the button posts.
     */
    public void prepareRetireLot() {
        LabControlLot lot = labControlService.findLot(LabControlMaterialController.requestId("lotId"));
        if (lot == null) {
            retireRequest().close();
            JsfUtil.addErrorMessage("This lot is not available");
            fillLots();
            return;
        }
        openRetireWindow(new OpenRetire(lot, null, labControlService.stateOf(lot), "The lot becomes inactive and leaves the list."));
    }

    /**
     * Opens the retire window for the target whose ID the button posts.
     */
    public void prepareRetireTarget() {
        LabControlTarget t = findPostedTarget();
        if (t == null) {
            retireRequest().close();
            return;
        }
        String state = labControlService.stateOf(t);
        openRetireWindow(new OpenRetire(t.getControlLot(), t, state,
                labControlService.describeAfterRetire(t, sessionController.getApplicationPreference().getLongDateTimeFormat())));
    }

    private void openRetireWindow(OpenRetire open) {
        openRetire.set(retireRequest().open(open));
        lotWarnings = new ArrayList<>();
        PrimeFaces.current().executeScript("PF('dlgRetire').show()");
    }

    public void retire() {
        WindowRequest<OpenRetire> request = retireRequest();
        if (!isPermitted()) {
            request.setError("You do not have the privilege to retire");
            return;
        }
        OpenRetire open = request.posted();
        if (open == null) {
            request.close();
            request.setError(STALE_DIALOG);
            return;
        }
        try {
            if (open.target == null) {
                labControlService.retireLot(open.lot.getId(), open.openedState, request.getText(), sessionController.getLoggedUser());
                if (open.lot.equals(selectedLot)) {
                    selectedLot = null;
                }
            } else {
                labControlService.retireTarget(open.lot.getId(), open.target.getId(), open.openedState, request.getText(),
                        sessionController.getLoggedUser());
            }
            openRetire.compareAndSet(open, null);
            request.close();
            JsfUtil.addSuccessMessage("Retired");
            PrimeFaces.current().executeScript("PF('dlgRetire').hide()");
        } catch (LabControlException ex) {
            request.setError(ex.getMessage());
        }
        fillLots();
        fillTargets();
    }

    public String getRetireText() {
        OpenRetire open = shownRetire();
        return open == null ? null : open.text;
    }

    /**
     * The lot of the retire window: the lot to retire, or the lot of the target.
     */
    public LabControlLot getRetireLot() {
        OpenRetire open = shownRetire();
        return open == null ? null : open.lot;
    }

    public LabControlTarget getRetiringTarget() {
        OpenRetire open = shownRetire();
        return open == null ? null : open.target;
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
        return countActiveLots(LabControlExpiryStatus.EXPIRED);
    }

    public int getNearExpiryCount() {
        return countActiveLots(LabControlExpiryStatus.NEAR_EXPIRY);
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
        OpenLot open = shownLot();
        return open == null ? null : open.draft;
    }

    /**
     * True when the material, lot number and level of the open lot cannot change.
     */
    public boolean isDraftLotFixed() {
        OpenLot open = shownLot();
        return open != null && open.fixed;
    }

    /**
     * The window posts this before its other values.
     */
    public String getLotKey() {
        return lotRequest().keyOf(openLot.get());
    }

    public void setLotKey(String lotKey) {
        lotRequest().post(lotKey, openLot.get());
    }

    public String getLotError() {
        return lotRequest().getError();
    }

    public LabControlTarget getDraftTarget() {
        OpenTarget open = shownTarget();
        return open == null ? null : open.draft;
    }

    public boolean isDraftTargetChange() {
        OpenTarget open = shownTarget();
        return open != null && open.changing != null;
    }

    /**
     * True when the open change is for a target that has not started.
     */
    public boolean isDraftTargetChangePlanned() {
        OpenTarget open = shownTarget();
        return open != null && open.changingPlanned;
    }

    /**
     * The window posts this before its other values.
     */
    public String getTargetKey() {
        return targetRequest().keyOf(openTarget.get());
    }

    public void setTargetKey(String targetKey) {
        targetRequest().post(targetKey, openTarget.get());
    }

    public String getTargetError() {
        return targetRequest().getError();
    }

    /**
     * The window posts this before the reason.
     */
    public String getRetireKey() {
        return retireRequest().keyOf(openRetire.get());
    }

    public void setRetireKey(String retireKey) {
        retireRequest().post(retireKey, openRetire.get());
    }

    public String getRetireReason() {
        return retireRequest().getText();
    }

    public void setRetireReason(String retireReason) {
        retireRequest().setText(retireReason);
    }

    public String getRetireError() {
        return retireRequest().getError();
    }
    // </editor-fold>

}
