package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SecurityController;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.WebUserFacade;
import java.lang.reflect.Proxy;
import javax.servlet.http.HttpServletRequest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class ApiUserAuthenticationServiceClientIpTest {

    private static HttpServletRequest request(String forwarded, String remote) {
        return (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> {
                    if ("getHeader".equals(method.getName())) {
                        return forwarded;
                    }
                    if ("getRemoteAddr".equals(method.getName())) {
                        return remote;
                    }
                    return null;
                });
    }

    @Test
    void usesRemoteAddressWhenNoForwardedHeader() {
        assertEquals("10.0.0.5", ApiUserAuthenticationService.clientIpOf(request(null, "10.0.0.5")));
    }

    private static HttpServletRequest requestWith(String realIp, String forwardedFor, String remote) {
        return (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> {
                    if ("getHeader".equals(method.getName())) {
                        String h = String.valueOf(args[0]);
                        if ("X-Real-IP".equalsIgnoreCase(h)) {
                            return realIp;
                        }
                        if ("X-Forwarded-For".equalsIgnoreCase(h)) {
                            return forwardedFor;
                        }
                        return null;
                    }
                    if ("getRemoteAddr".equals(method.getName())) {
                        return remote;
                    }
                    return null;
                });
    }

    private static final java.util.List<String> TRUSTED = java.util.Arrays.asList("127.0.0.1", "::1");

    @Test
    void forgedHeadersFromUntrustedRemoteAreIgnored() {
        HttpServletRequest r = requestWith("10.0.0.5", "10.0.0.5", "203.0.113.7");
        assertEquals("203.0.113.7", ApiUserAuthenticationService.clientIpOf(r, TRUSTED));
        WebUser u = new WebUser();
        u.setRestrictLoginByIp(true);
        u.setAllowedIpAddresses("10.0.0.5");
        assertFalse(u.isIpAllowed(ApiUserAuthenticationService.clientIpOf(r, TRUSTED)));
    }

    @Test
    void realIpFromTrustedProxyIsUsed() {
        HttpServletRequest r = requestWith("10.0.0.5", "198.51.100.1, 10.0.0.5", "127.0.0.1");
        assertEquals("10.0.0.5", ApiUserAuthenticationService.clientIpOf(r, TRUSTED));
        WebUser u = new WebUser();
        u.setRestrictLoginByIp(true);
        u.setAllowedIpAddresses("10.0.0.5");
        assertTrue(u.isIpAllowed(ApiUserAuthenticationService.clientIpOf(r, TRUSTED)));
    }

    @Test
    void trustedProxyWithoutRealIpUsesRemoteAddress() {
        HttpServletRequest r = requestWith(null, "10.0.0.5", "127.0.0.1");
        assertEquals("127.0.0.1", ApiUserAuthenticationService.clientIpOf(r, TRUSTED));
    }

    @Test
    void defaultListIgnoresForgedHeaderFromOutside() {
        HttpServletRequest r = requestWith("10.0.0.5", "10.0.0.5", "203.0.113.7");
        assertEquals("203.0.113.7", ApiUserAuthenticationService.clientIpOf(r));
    }

    @Test
    void noRequestGivesNull() {
        assertNull(ApiUserAuthenticationService.clientIpOf(null));
    }

    @Test
    void restrictedUserIsRefusedWithoutAddressOrOutsideList() {
        WebUser u = new WebUser();
        u.setRestrictLoginByIp(true);
        u.setAllowedIpAddresses("10.0.0.5, 10.0.0.6");
        assertTrue(u.isIpAllowed("10.0.0.6"));
        assertFalse(u.isIpAllowed("10.0.0.7"));
        assertFalse(u.isIpAllowed(null));
    }

    @Test
    void unrestrictedUserIsAllowedAnywhere() {
        assertTrue(new WebUser().isIpAllowed(null));
    }

    private static ApiUserAuthenticationService serviceWith(WebUser user) throws Exception {
        WebUserFacade facade = new WebUserFacade() {
            @Override
            public WebUser findFirstByJpql(String jpql, java.util.Map<String, Object> parameters) {
                return user;
            }
        };
        ConfigOptionApplicationController config = new ConfigOptionApplicationController() {
            @Override
            public boolean doesTwoFactorApplyToServiceLogin(WebUser u) {
                return false;
            }
        };
        ApiUserAuthenticationService service = new ApiUserAuthenticationService();
        setField(service, "webUserFacade", facade);
        setField(service, "configOptionApplicationController", config);
        return service;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        java.lang.reflect.Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static WebUser machineUser(boolean restricted) {
        WebUser u = new WebUser();
        u.setName("machine1");
        u.setWebUserPassword(new SecurityController().hashAndCheck("pw"));
        u.setRestrictLoginByIp(restricted);
        u.setAllowedIpAddresses("10.0.0.5");
        return u;
    }

    @Test
    void authenticateMachineRefusesRestrictedUserFromUnlistedAddress() throws Exception {
        ApiUserAuthenticationService s = serviceWith(machineUser(true));
        assertNull(s.authenticateMachine("machine1", "pw", "10.0.0.7"));
        assertNull(s.authenticateMachine("machine1", "pw", null));
    }

    @Test
    void authenticateMachineAllowsRestrictedUserFromListedAddress() throws Exception {
        ApiUserAuthenticationService s = serviceWith(machineUser(true));
        assertTrue(s.authenticateMachine("machine1", "pw", "10.0.0.5") != null);
    }

    @Test
    void authenticateMachineAllowsUserWithSettingOff() throws Exception {
        ApiUserAuthenticationService s = serviceWith(machineUser(false));
        assertTrue(s.authenticateMachine("machine1", "pw", "10.0.0.7") != null);
    }
}
