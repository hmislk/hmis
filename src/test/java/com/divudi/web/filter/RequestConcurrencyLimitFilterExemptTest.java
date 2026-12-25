package com.divudi.web.filter;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import javax.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

class RequestConcurrencyLimitFilterExemptTest {

    private static HttpServletRequest request(String method) {
        return (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, m, args) -> "getMethod".equals(m.getName()) ? method : null);
    }

    @Test
    void staticExtensionIsExemptOutsideApi() {
        assertTrue(RequestConcurrencyLimitFilter.isExempt(request("GET"), "/theme/site.css"));
    }

    @Test
    void apiPathWithStaticSuffixIsStillCounted() {
        assertFalse(RequestConcurrencyLimitFilter.isExempt(request("GET"), "/api/lab/list.css"));
    }

    @Test
    void pagePostIsCounted() {
        assertFalse(RequestConcurrencyLimitFilter.isExempt(request("POST"), "/lab/dashboard.xhtml"));
    }

    @Test
    void headIsExempt() {
        assertTrue(RequestConcurrencyLimitFilter.isExempt(request("HEAD"), "/lab/dashboard.xhtml"));
    }
}
