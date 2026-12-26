package com.divudi.bean.clientportal;

import com.divudi.core.entity.ClientAccount;
import com.divudi.core.facade.ClientAccountFacade;
import java.io.Serializable;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Named;

@Named
@SessionScoped
public class ClientPortalSessionController implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private ClientAccountFacade clientAccountFacade;

    private ClientAccount loggedInAccount;

    public void login(ClientAccount account) {
        this.loggedInAccount = account;
    }

    public void logout() {
        this.loggedInAccount = null;
    }

    /** Reloads the account so a decision made by staff after login shows at once. */
    public void refreshAccount() {
        if (loggedInAccount == null || loggedInAccount.getId() == null) {
            return;
        }
        ClientAccount fresh = clientAccountFacade.find(loggedInAccount.getId());
        if (fresh != null) {
            loggedInAccount = fresh;
        }
    }

    /**
     * True when the patient is logged in and staff approval is not outstanding.
     * Booking and record pages must check this, not only isLoggedIn.
     */
    public boolean isApproved() {
        refreshAccount();
        return loggedInAccount != null && loggedInAccount.isApproved();
    }

    public boolean isApprovalPending() {
        refreshAccount();
        return loggedInAccount != null && loggedInAccount.isApprovalPending();
    }

    public boolean isApprovalRejected() {
        refreshAccount();
        return loggedInAccount != null && loggedInAccount.isApprovalRejected();
    }

    public boolean isLoggedIn() {
        return loggedInAccount != null;
    }

    public ClientAccount getLoggedInAccount() {
        return loggedInAccount;
    }

    public void setLoggedInAccount(ClientAccount loggedInAccount) {
        this.loggedInAccount = loggedInAccount;
    }
}
