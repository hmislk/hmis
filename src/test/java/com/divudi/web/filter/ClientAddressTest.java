package com.divudi.web.filter;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ClientAddressTest {

    private static final List<String> TRUSTED = Arrays.asList("127.0.0.1", "::1");

    private static HttpServletRequest request(String remote, String realIp) {
        return (HttpServletRequest) Proxy.newProxyInstance(
                ClientAddressTest.class.getClassLoader(), new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> {
                    if ("getRemoteAddr".equals(method.getName())) {
                        return remote;
                    }
                    if ("getHeader".equals(method.getName()) && "X-Real-IP".equals(args[0])) {
                        return realIp;
                    }
                    return null;
                });
    }

    @Test
    public void trustedProxyWithHeaderGivesHeaderAddress() {
        Assertions.assertEquals("203.0.113.9", ClientAddress.resolve(request("127.0.0.1", " 203.0.113.9 "), TRUSTED));
    }

    @Test
    public void untrustedRemoteWithHeaderGivesRemoteAddress() {
        Assertions.assertEquals("198.51.100.4", ClientAddress.resolve(request("198.51.100.4", "203.0.113.9"), TRUSTED));
    }

    @Test
    public void noHeaderGivesRemoteAddress() {
        Assertions.assertEquals("127.0.0.1", ClientAddress.resolve(request("127.0.0.1", null), TRUSTED));
        Assertions.assertEquals("127.0.0.1", ClientAddress.resolve(request("127.0.0.1", "  "), TRUSTED));
    }

    @Test
    public void noTrustedProxiesGivesRemoteAddress() {
        Assertions.assertEquals("127.0.0.1", ClientAddress.resolve(request("127.0.0.1", "203.0.113.9"), Collections.emptyList()));
    }

    @Test
    public void missingRemoteGivesUnknown() {
        Assertions.assertEquals("unknown", ClientAddress.resolve(request(null, null), TRUSTED));
    }

    @Test
    public void expandedIpv6LoopbackIsTrusted() {
        Assertions.assertEquals("10.0.0.5", ClientAddress.resolve(request("0:0:0:0:0:0:0:1", "10.0.0.5"), TRUSTED));
    }

    @Test
    public void mappedIpv4LoopbackIsTrusted() {
        Assertions.assertEquals("10.0.0.5", ClientAddress.resolve(request("::ffff:127.0.0.1", "10.0.0.5"), TRUSTED));
        Assertions.assertEquals("10.0.0.5", ClientAddress.resolve(request("127.0.0.2", "10.0.0.5"), TRUSTED));
    }

    @Test
    public void hostNameInListIsIgnored() {
        List<String> withName = Arrays.asList("localhost", "proxy.example.org");
        Assertions.assertEquals("127.0.0.1", ClientAddress.resolve(request("127.0.0.1", "10.0.0.5"), withName));
    }

    @Test
    public void untrustedIpv6RemoteWithForgedHeaderGivesRemote() {
        Assertions.assertEquals("2001:db8::7", ClientAddress.resolve(request("2001:db8::7", "10.0.0.5"), TRUSTED));
    }

    @Test
    public void nonLoopbackEntryMatchesNormalisedForm() {
        List<String> list = Arrays.asList("2001:db8::1");
        Assertions.assertEquals("10.0.0.5", ClientAddress.resolve(request("2001:0db8:0:0:0:0:0:1", "10.0.0.5"), list));
    }
}
