/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.pharmacy;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.dto.ArchiveResult;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.archival.StockHistoryArchivalService;
import com.divudi.service.archival.StockHistoryArchivalTracker;
import java.io.Serializable;
import java.util.Calendar;
import java.util.Date;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Backing bean for the manual StockHistory archive admin page.
 *
 * Lets an authorised user pick a cutoff date, batch size and dry-run flag,
 * and run a one-off archive pass without waiting for the scheduled job.
 *
 * Issue #20726.
 */
@Named
@SessionScoped
public class StockHistoryArchivalController implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final Logger LOGGER = Logger.getLogger(StockHistoryArchivalController.class.getName());

    @EJB
    private StockHistoryArchivalService archivalService;

    @Inject
    private ConfigOptionApplicationController configOptionController;

    @Inject
    private StockHistoryArchivalTracker tracker;

    private Date cutoffDate;
    private int retentionDays;
    private int batchSize;
    private int maxBatches;
    private boolean dryRun = true;
    // Set when a live run is sent to the async service; keeps the status poll on until the tracker shows it.
    private Date liveRunRequestedAt;
    private static final long STATUS_POLL_GRACE_MILLIS = 5L * 60L * 1000L;
    private Long candidateCount;

    public String navigateToArchiveStockHistory() {
        resetDefaults();
        candidateCount = null;
        return "/dataAdmin/archive_stock_history?faces-redirect=true";
    }

    private void resetDefaults() {
        retentionDays = sanitisePositive(configOptionController.getIntegerValueByKey(
                "StockHistory Archive - Retention Days", 730), 730);
        recalculateCutoff();

        batchSize = sanitisePositive(configOptionController.getIntegerValueByKey(
                "StockHistory Archive - Batch Size", 2000), 2000);
        maxBatches = sanitisePositive(configOptionController.getIntegerValueByKey(
                "StockHistory Archive - Max Batches Per Run", 50), 50);
        dryRun = true;
    }

    public void recalculateCutoff() {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DATE, -retentionDays);
        cutoffDate = cal.getTime();
    }

    private static int sanitisePositive(Integer raw, int fallback) {
        return (raw == null || raw <= 0) ? fallback : raw;
    }

    public void preview() {
        try {
            doPreview();
        } finally {
            // @SessionScoped: the Dry Run box is honoured for this request only; reset to the safe default.
            dryRun = true;
        }
    }

    private void doPreview() {
        if (!validateInputs()) {
            return;
        }
        try {
            candidateCount = archivalService.countOlderThan(cutoffDate);
            JsfUtil.addSuccessMessage(candidateCount + " row(s) eligible for archival before "
                    + cutoffDate);
        } catch (Exception ex) {
            LOGGER.log(Level.SEVERE, "StockHistory archival preview failed", ex);
            JsfUtil.addErrorMessage("Preview failed. Please check server logs for details.");
        }
    }

    @Inject
    WebUserController webUserController;

    /**
     * Hardening, tracked under #26862. Refuses unless the session has a normally
     * logged-in user holding the Admin privilege or the privilege its page uses (ArchiveOldStockHistory). Data-fix actions call it first.
     */
    boolean requireAdmin() {
        if (webUserController != null && webUserController.isLoggedAdminOr("ArchiveOldStockHistory")) {
            return true;
        }
        JsfUtil.addErrorMessage("You are not allowed to do this. Log in as an administrator.");
        return false;
    }

    public void run() {
        try {
            doRun();
        } finally {
            // @SessionScoped: the Dry Run box is honoured for this request only; reset to the safe default.
            dryRun = true;
        }
    }

    private void doRun() {
        if (!requireAdmin()) {
            return;
        }
        if (!validateInputs()) {
            return;
        }
        // Also covers the gap after a live Run, before the async service starts the tracker.
        if (isStatusPollActive()) {
            JsfUtil.addErrorMessage("Archival is already in progress.");
            return;
        }
        try {
            if (dryRun) {
                ArchiveResult result = archivalService.archive(cutoffDate, batchSize, maxBatches, true);
                tracker.start(result.getCandidateCount(), 0);
                tracker.finish(result);
                JsfUtil.addSuccessMessage("Dry run: " + result.getCandidateCount()
                        + " row(s) would be archived");
            } else {
                liveRunRequestedAt = new Date();
                archivalService.archiveAsync(cutoffDate, batchSize, maxBatches);
            }
        } catch (Exception ex) {
            LOGGER.log(Level.SEVERE, "StockHistory archive run failed", ex);
            // The async call was not submitted; let the user retry at once.
            liveRunRequestedAt = null;
            JsfUtil.addErrorMessage("Archive run failed. Please check server logs for details.");
        }
    }

    private boolean validateInputs() {
        if (cutoffDate == null) {
            JsfUtil.addErrorMessage("Cutoff date is required");
            return false;
        }
        if (cutoffDate.after(new Date())) {
            JsfUtil.addErrorMessage("Cutoff date cannot be in the future");
            return false;
        }
        if (batchSize <= 0 || batchSize > 50000) {
            JsfUtil.addErrorMessage("Batch size must be between 1 and 50000");
            return false;
        }
        if (maxBatches <= 0 || maxBatches > 1000) {
            JsfUtil.addErrorMessage("Max batches must be between 1 and 1000");
            return false;
        }
        return true;
    }

    public Date getCutoffDate() { return cutoffDate; }
    public void setCutoffDate(Date cutoffDate) { this.cutoffDate = cutoffDate; }

    public int getRetentionDays() { return retentionDays; }
    public void setRetentionDays(int retentionDays) { this.retentionDays = retentionDays; }

    public int getBatchSize() { return batchSize; }
    public void setBatchSize(int batchSize) { this.batchSize = batchSize; }

    public int getMaxBatches() { return maxBatches; }
    public void setMaxBatches(int maxBatches) { this.maxBatches = maxBatches; }

    public boolean isDryRun() { return dryRun; }
    public void setDryRun(boolean dryRun) { this.dryRun = dryRun; }

    /**
     * True while the page status poll must run: an archive is running, or a live
     * run was just requested and the async service has not started it yet.
     */
    public boolean isStatusPollActive() {
        if (tracker.isRunning()) {
            return true;
        }
        if (liveRunRequestedAt == null) {
            return false;
        }
        // Only a live result ends the requested live run; a dry run or preview, from any session, does not.
        Date liveEndedAt = tracker.getLastLiveEndedAt();
        boolean finished = liveEndedAt != null && !liveEndedAt.before(liveRunRequestedAt);
        boolean expired = System.currentTimeMillis() - liveRunRequestedAt.getTime() > STATUS_POLL_GRACE_MILLIS;
        if (finished || expired) {
            // Clear the request here so later polls stop; the getter is the only place that sees the run end.
            liveRunRequestedAt = null;
            return false;
        }
        return true;
    }

    public ArchiveResult getLastResult() { return tracker.getLastResult(); }
    public ArchiveResult getLastLiveResult() { return tracker.getLastLiveResult(); }
    public ArchiveResult getLastDryRunResult() { return tracker.getLastDryRunResult(); }
    public StockHistoryArchivalTracker getTracker() { return tracker; }
    public Long getCandidateCount() { return candidateCount; }
}
