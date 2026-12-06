package com.divudi.bean.membership;

import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.entity.Patient;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.LoyaltyPointException;
import com.divudi.service.LoyaltyPointService;
import java.io.Serializable;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Screen for the manual correction of the loyalty points of a patient. Needs
 * the privilege LoyaltyPointsCorrect; the action checks it on the server.
 * Issue #26611.
 */
@Named
@ViewScoped
public class LoyaltyCorrectionController implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final String PRIVILEGE = "LoyaltyPointsCorrect";

    @EJB
    private LoyaltyPointService loyaltyPointService;
    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;

    private Patient patient;
    private boolean add = true;
    private Long points;
    private String reason;

    public String navigateToCorrection() {
        if (!webUserController.hasPrivilege(PRIVILEGE)) {
            JsfUtil.addErrorMessage("You have no privilege to correct loyalty points.");
            return "";
        }
        return "/membership/admin/loyalty_correction?faces-redirect=true";
    }

    public void clear() {
        patient = null;
        add = true;
        points = null;
        reason = null;
    }

    /** Current balance of the selected patient; 0 when no patient is selected. */
    public long getBalance() {
        return loyaltyPointService.balanceOf(patient);
    }

    /** Returns the refusal message for a points entry, or null when it is valid. */
    static String pointsError(Long points) {
        if (points == null || points <= 0) {
            return "Enter a number more than zero. To take points away, select Remove points.";
        }
        return null;
    }

    public void save() {
        if (!webUserController.hasPrivilege(PRIVILEGE)) {
            JsfUtil.addErrorMessage("You have no privilege to correct loyalty points.");
            return;
        }
        if (patient == null || patient.getId() == null) {
            JsfUtil.addErrorMessage("Select a patient.");
            return;
        }
        String pointsError = pointsError(points);
        if (pointsError != null) {
            JsfUtil.addErrorMessage(pointsError);
            return;
        }
        long signed = add ? points : 0 - points;
        try {
            loyaltyPointService.correct(patient, signed, reason, sessionController.getLoggedUser(),
                    sessionController.getDepartment(), sessionController.getInstitution());
        } catch (LoyaltyPointException e) {
            JsfUtil.addErrorMessage(e.getMessage());
            return;
        }
        points = null;
        reason = null;
        try {
            JsfUtil.addSuccessMessage("The correction is saved. The new balance is " + getBalance() + " points.");
        } catch (RuntimeException e) {
            JsfUtil.addSuccessMessage("The correction is saved. The new balance could not be read. Select the patient again to see it.");
        }
    }

    public Patient getPatient() {
        return patient;
    }

    public void setPatient(Patient patient) {
        this.patient = patient;
    }

    public boolean isAdd() {
        return add;
    }

    public void setAdd(boolean add) {
        this.add = add;
    }

    public Long getPoints() {
        return points;
    }

    public void setPoints(Long points) {
        this.points = points;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
