package com.divudi.bean.common;

import com.divudi.core.entity.Patient;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import javax.servlet.ServletOutputStream;
import javax.servlet.WriteListener;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class ImageServletTest {

    private static final byte[] PHOTO = {1, 2, 3};

    private boolean hasSession = true;
    private boolean webLogin = true;
    private boolean setupHeld = false;
    private int lookups = 0;

    private final ByteArrayOutputStream body = new ByteArrayOutputStream();
    private final List<Integer> errors = new ArrayList<>();
    private ImageServlet servlet;

    @BeforeEach
    public void setUp() {
        servlet = new ImageServlet();
        servlet.sessionController = new SessionController() {
            @Override
            public boolean isLogged() {
                return webLogin;
            }

            @Override
            public com.divudi.core.entity.WebUser getLoggedUser() {
                return new com.divudi.core.entity.WebUser();
            }
        };
        servlet.twoFactorAuthController = new TwoFactorAuthController() {
            @Override
            public boolean isSetupRequiredNow() {
                return setupHeld;
            }
        };
        servlet.patientController = new PatientController() {
            @Override
            public Patient findPatientById(String pidString) {
                lookups++;
                if (!"1".equals(pidString)) {
                    return null;
                }
                Patient p = new Patient();
                p.setBaImage(PHOTO);
                p.setFileType("image/png");
                return p;
            }
        };
    }

    @Test
    public void servesImage() throws Exception {
        servlet.doGet(request("/1"), response());
        assertEquals(0, errors.size());
        assertEquals(1, lookups);
        assertArrayEquals(PHOTO, body.toByteArray());
    }

    @Test
    public void statusCaseOne() throws Exception {
        hasSession = false;
        assertStatusOnly("/1");
    }

    @Test
    public void statusCaseTwo() throws Exception {
        webLogin = false;
        assertStatusOnly("/1");
    }

    @Test
    public void statusCaseThree() throws Exception {
        setupHeld = true;
        assertStatusOnly("/1");
    }

    @Test
    public void statusCaseFour() throws Exception {
        assertStatusOnly(null);
    }

    @Test
    public void statusCaseFive() throws Exception {
        for (String path : new String[]{"/", "/abc", "/2"}) {
            errors.clear();
            servlet.doGet(request(path), response());
            assertEquals(404, errors.get(0).intValue());
        }
        assertEquals(0, body.size());
    }

    @Test
    public void statusCaseSix() throws Exception {
        servlet.doPost(request("/1"), response());
        assertEquals(404, errors.get(0).intValue());
        assertEquals(0, body.size());
    }

    private void assertStatusOnly(String path) throws Exception {
        servlet.doGet(request(path), response());
        assertEquals(404, errors.get(0).intValue());
        assertEquals(0, body.size());
        assertEquals(0, lookups);
    }

    private HttpServletRequest request(String pathInfo) {
        HttpSession session = (HttpSession) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{HttpSession.class}, (proxy, method, args) -> null);
        return (HttpServletRequest) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{HttpServletRequest.class}, (proxy, method, args) -> {
                    if ("getPathInfo".equals(method.getName())) {
                        return pathInfo;
                    }
                    if ("getSession".equals(method.getName())) {
                        assertEquals(Boolean.FALSE, args[0]);
                        return hasSession ? session : null;
                    }
                    return null;
                });
    }

    private HttpServletResponse response() {
        ServletOutputStream out = new ServletOutputStream() {
            @Override
            public void write(int b) {
                body.write(b);
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setWriteListener(WriteListener listener) {
            }
        };
        return (HttpServletResponse) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{HttpServletResponse.class}, (proxy, method, args) -> {
                    if ("sendError".equals(method.getName())) {
                        errors.add((Integer) args[0]);
                    }
                        return "getOutputStream".equals(method.getName()) ? out : null;
                });
    }
}
