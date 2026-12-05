package com.divudi.bean.membership;

import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.LoyaltyEntryType;
import com.divudi.core.data.dto.LoyaltyLedgerRowDTO;
import com.divudi.core.entity.Patient;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.LoyaltyPointService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Loyalty points ledger and balance report: ledger rows of a date-time range,
 * with the total of the rows shown. Needs the privilege LoyaltyPointsReport;
 * the action checks it on the server. Issue #26611.
 */
@Named
@SessionScoped
public class LoyaltyLedgerReportController implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final String PRIVILEGE = "LoyaltyPointsReport";

    @EJB
    private LoyaltyPointService loyaltyPointService;
    @Inject
    private WebUserController webUserController;

    private Date fromDate;
    private Date toDate;
    private Patient patient;
    private LoyaltyEntryType entryType;
    private List<LoyaltyLedgerRowDTO> rows = new ArrayList<>();
    private long total;
    private boolean limitReached;

    public String navigateToReport() {
        if (!webUserController.hasPrivilege(PRIVILEGE)) {
            JsfUtil.addErrorMessage("You have no privilege to view the loyalty points report.");
            return "";
        }
        fromDate = CommonFunctions.getStartOfDay();
        toDate = CommonFunctions.getEndOfDay();
        patient = null;
        entryType = null;
        rows = new ArrayList<>();
        total = 0L;
        limitReached = false;
        return "/membership/analytics/loyalty_ledger?faces-redirect=true";
    }

    public void process() {
        if (!webUserController.hasPrivilege(PRIVILEGE)) {
            JsfUtil.addErrorMessage("You have no privilege to view the loyalty points report.");
            return;
        }
        if (fromDate == null || toDate == null) {
            JsfUtil.addErrorMessage("Select the From and To date and time.");
            return;
        }
        if (toDate.before(fromDate)) {
            JsfUtil.addErrorMessage("The To date and time must not be before the From date and time.");
            return;
        }
        List<LoyaltyLedgerRowDTO> found = loyaltyPointService.ledgerRows(fromDate, toDate, patient, entryType);
        limitReached = found.size() > LoyaltyPointService.LEDGER_MAX_ROWS;
        if (limitReached) {
            found = new ArrayList<>(found.subList(0, LoyaltyPointService.LEDGER_MAX_ROWS));
            JsfUtil.addErrorMessage("The range has more than " + LoyaltyPointService.LEDGER_MAX_ROWS
                    + " rows. Only the newest " + LoyaltyPointService.LEDGER_MAX_ROWS
                    + " rows are shown. Use a shorter range.");
        }
        rows = found;
        total = LoyaltyPointService.sumPoints(rows);
    }

    public LoyaltyEntryType[] getEntryTypes() {
        return LoyaltyEntryType.values();
    }

    public Date getFromDate() {
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public Patient getPatient() {
        return patient;
    }

    public void setPatient(Patient patient) {
        this.patient = patient;
    }

    public LoyaltyEntryType getEntryType() {
        return entryType;
    }

    public void setEntryType(LoyaltyEntryType entryType) {
        this.entryType = entryType;
    }

    public List<LoyaltyLedgerRowDTO> getRows() {
        return rows;
    }

    public long getTotal() {
        return total;
    }

    public boolean isLimitReached() {
        return limitReached;
    }
}
