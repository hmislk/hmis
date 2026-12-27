package com.divudi.bean.clientportal;

import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.ClientAccountApprovalStatus;
import com.divudi.core.entity.ClientAccount;
import com.divudi.core.entity.Patient;
import com.divudi.core.facade.ClientAccountFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.util.JsfUtil;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Staff queue for client portal registrations that wait for approval (#25849).
 * Approving also activates the portal account. Every decision stores who decided,
 * when, and the outcome on the account.
 */
@Named
@ViewScoped
public class ClientPortalApprovalController implements Serializable {

    private static final Logger LOGGER = Logger.getLogger(ClientPortalApprovalController.class.getName());
    private static final String PRIVILEGE = "ClientPortalApproveRegistrations";

    @EJB
    private ClientAccountFacade clientAccountFacade;
    @EJB
    private PatientFacade patientFacade;

    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;

    private List<ClientAccount> pending;
    private Map<Long, String> phnByPersonId = new HashMap<>();
    private ClientAccount rejecting;
    private String rejectReason;

    public String navigateToApprovalQueue() {
        if (!webUserController.hasPrivilege(PRIVILEGE)) {
            JsfUtil.addErrorMessage("You do not have permission to approve client portal registrations.");
            return null;
        }
        pending = null;
        rejecting = null;
        rejectReason = null;
        return "/admin/client_portal/registration_approvals?faces-redirect=true";
    }

    public List<ClientAccount> getPending() {
        if (!webUserController.hasPrivilege(PRIVILEGE)) {
            return new ArrayList<>();
        }
        if (pending == null) {
            pending = clientAccountFacade.findPendingApproval();
            loadPhns();
        }
        return pending;
    }

    private void loadPhns() {
        phnByPersonId = new HashMap<>();
        List<Long> personIds = new ArrayList<>();
        for (ClientAccount a : pending) {
            if (a.getPerson() != null && a.getPerson().getId() != null) {
                personIds.add(a.getPerson().getId());
            }
        }
        if (personIds.isEmpty()) {
            return;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("ids", personIds);
        List<Patient> patients = patientFacade.findByJpql(
                "select p from Patient p where p.retired=false and p.person.id in :ids", params);
        if (patients != null) {
            for (Patient p : patients) {
                phnByPersonId.put(p.getPerson().getId(), p.getPhn());
            }
        }
    }

    public String phnOf(ClientAccount account) {
        if (account == null || account.getPerson() == null) {
            return null;
        }
        return phnByPersonId.get(account.getPerson().getId());
    }

    public void refresh() {
        pending = null;
    }

    /** Whole days since the patient registered. */
    public long ageInDays(ClientAccount account) {
        if (account == null || account.getCreatedAt() == null) {
            return 0;
        }
        return (System.currentTimeMillis() - account.getCreatedAt().getTime()) / (24L * 60 * 60 * 1000);
    }

    public void approve(ClientAccount account) {
        if (!decide(account, ClientAccountApprovalStatus.APPROVED, null)) {
            return;
        }
        // Approving only sets the status; the account is active when the status is approved.
        JsfUtil.addSuccessMessage("Registration approved. The portal account is active.");
    }

    public void startReject(ClientAccount account) {
        if (!webUserController.hasPrivilege(PRIVILEGE)) {
            JsfUtil.addErrorMessage("You do not have permission to approve client portal registrations.");
            return;
        }
        rejecting = account;
        rejectReason = null;
    }

    public void cancelReject() {
        rejecting = null;
        rejectReason = null;
    }

    public void reject() {
        if (rejectReason == null || rejectReason.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Enter the reason. The patient will see it.");
            return;
        }
        boolean decided = decide(rejecting, ClientAccountApprovalStatus.REJECTED, rejectReason.trim());
        rejecting = null;
        rejectReason = null;
        if (decided) {
            JsfUtil.addSuccessMessage("Registration rejected.");
        }
    }

    /**
     * Records the decision with one conditional UPDATE (only while still pending), so two staff
     * deciding the same registration cannot overwrite each other. Returns true when this call
     * made the decision.
     */
    private boolean decide(ClientAccount account, ClientAccountApprovalStatus status, String comments) {
        if (!webUserController.hasPrivilege(PRIVILEGE)) {
            JsfUtil.addErrorMessage("You do not have permission to approve client portal registrations.");
            return false;
        }
        if (account == null || account.getId() == null) {
            return false;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("id", account.getId());
        params.put("status", status);
        params.put("by", sessionController.getLoggedUser());
        params.put("at", new Date());
        params.put("comments", comments);
        params.put("pendingStatus", ClientAccountApprovalStatus.PENDING);
        int updated;
        try {
            updated = clientAccountFacade.updateByJpql(
                    "UPDATE ClientAccount c SET c.approvalStatus = :status, c.approvedBy = :by, "
                    + "c.approvedAt = :at, c.approvalComments = :comments "
                    + "WHERE c.id = :id AND c.retired = false AND c.approvalStatus = :pendingStatus", params);
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Client portal registration decision failed for account id " + account.getId(), e);
            JsfUtil.addErrorMessage("The decision could not be saved. Please try again.");
            return false;
        }
        pending = null;
        if (updated != 1) {
            JsfUtil.addErrorMessage("This registration was already decided. The list is refreshed.");
            return false;
        }
        return true;
    }

    public ClientAccount getRejecting() {
        return rejecting;
    }

    public String getRejectReason() {
        return rejectReason;
    }

    public void setRejectReason(String rejectReason) {
        this.rejectReason = rejectReason;
    }
}
