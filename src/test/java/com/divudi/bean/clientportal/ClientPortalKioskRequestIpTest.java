package com.divudi.bean.clientportal;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;
import javax.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ClientPortalKioskRequestIpTest {

    private static final List<String> TRUSTED = Arrays.asList("127.0.0.1", "::1");

    private static HttpServletRequest request(String remote, String forwardedFor, String realIp) {
        return (HttpServletRequest) Proxy.newProxyInstance(
                ClientPortalKioskRequestIpTest.class.getClassLoader(), new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> {
                    if ("getRemoteAddr".equals(method.getName())) {
                        return remote;
                    }
                    if ("getHeader".equals(method.getName())) {
                        if ("X-Real-IP".equalsIgnoreCase((String) args[0])) {
                            return realIp;
                        }
                        if ("X-Forwarded-For".equalsIgnoreCase((String) args[0])) {
                            return forwardedFor;
                        }
                    }
                    return null;
                });
    }

    @Test
    public void forgedHeaderFromUntrustedCallerIsIgnored() {
        Assertions.assertEquals("198.51.100.4",
                ClientPortalKioskRegistrationController.requestIpOf(request("198.51.100.4", "10.1.1.1", "10.1.1.1"), TRUSTED));
    }

    @Test
    public void trustedProxyRealIpIsUsedAndForwardedForIgnored() {
        Assertions.assertEquals("203.0.113.9",
                ClientPortalKioskRegistrationController.requestIpOf(request("127.0.0.1", "10.1.1.1", "203.0.113.9"), TRUSTED));
    }
}
