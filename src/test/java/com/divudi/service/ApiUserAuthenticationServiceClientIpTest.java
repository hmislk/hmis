package com.divudi.service;

import com.divudi.core.entity.WebUser;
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

    @Test
    void usesForwardedHeaderWhenPresent() {
        assertEquals("10.0.0.9", ApiUserAuthenticationService.clientIpOf(request("10.0.0.9", "10.0.0.5")));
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
}
