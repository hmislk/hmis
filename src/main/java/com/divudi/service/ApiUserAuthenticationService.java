package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SecurityController;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.WebUserFacade;
import java.util.HashMap;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.inject.Inject;
import javax.servlet.http.HttpServletRequest;

/**
 * The one username + password check for callers that cannot ask for a
 * second-step code: the channelling API (which hands out API keys), lab
 * analysers and lab middleware (which run unattended).
 *
 * Service-login rule: an account is refused when two-factor login is on and
 * it is protected one by one (an authenticator app linked, "required" ticked
 * for the user, or SMS codes allowed), or when it is locked by invalid codes.
 * The "all users" switch is not applied, so unflagged machine accounts keep
 * working. Use a dedicated, never-flagged account for each machine.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Stateless
public class ApiUserAuthenticationService {

    @EJB
    private WebUserFacade webUserFacade;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;

    /**
     * @return the user when the name and password match and the account may
     * log in with name and password only (service-login rule); otherwise null
     */
    public WebUser authenticate(String userName, String password, String clientIp) {
        return authenticateMachine(userName, password, clientIp);
    }

    /**
     * Same check under the name the lab callers use.
     *
     * The per-user "restrict login by IP" setting is applied too. A refused
     * address gives null, the same as a wrong password.
     *
     * @return the user when the name and password match, the account may
     * log in with name and password only (service-login rule) and the client
     * address is allowed; otherwise null
     */
    public WebUser authenticateMachine(String userName, String password, String clientIp) {
        if (userName == null || userName.trim().isEmpty() || password == null) {
            return null;
        }
        String jpql = "select u from WebUser u"
                + " where u.retired=:ret"
                + " and u.name=:n"
                + " order by u.id desc";
        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("n", userName.trim().toLowerCase());
        WebUser u = webUserFacade.findFirstByJpql(jpql, m);
        if (u == null) {
            return null;
        }
        if (!SecurityController.matchPassword(password, u.getWebUserPassword())) {
            return null;
        }
        if (isPasswordOnlyLoginRefused(u)) {
            return null;
        }
        if (!u.isIpAllowed(clientIp)) {
            return null;
        }
        return u;
    }

    /**
     * The client address (see ClientAddress): the proxy header is used only
     * for a request from a trusted proxy, else the remote address. Null when
     * there is no request (a restricted user is then refused).
     */
    public static String clientIpOf(HttpServletRequest request) {
        return clientIpOf(request, trustedProxies());
    }

    /** The live trusted proxy list (Request Limiter setting). */
    public static java.util.List<String> trustedProxies() {
        return TRUSTED_PROXY_SETTINGS.get().trustedProxies;
    }

    /**
     * Same, with the trusted proxy list given. The forwarded address is used
     * only when the request comes from a trusted proxy.
     */
    public static String clientIpOf(HttpServletRequest request, java.util.List<String> trustedProxies) {
        if (request == null) {
            return null;
        }
        return com.divudi.web.filter.ClientAddress.resolve(request, trustedProxies);
    }

    private static final com.divudi.web.filter.RequestLimiterSettings TRUSTED_PROXY_SETTINGS
            = new com.divudi.web.filter.RequestLimiterSettings();

    /**
     * True when the account is locked, or two-factor login protects it one
     * by one (service-login rule, see the class comment).
     */
    public boolean isPasswordOnlyLoginRefused(WebUser u) {
        if (u == null) {
            return true;
        }
        if (u.isTwoFactorLocked()) {
            return true;
        }
        return configOptionApplicationController.doesTwoFactorApplyToServiceLogin(u);
    }
}
