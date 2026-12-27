package com.divudi.bean.membership;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.service.FlatRateDiscountService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.faces.application.Application;
import javax.faces.application.FacesMessage;
import javax.faces.component.UIViewRoot;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.faces.context.ResponseStream;
import javax.faces.context.ResponseWriter;
import javax.faces.render.RenderKit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Issue #26592: each action of the flat rate ranges section needs the option and
 * the privilege.
 */
class FlatRateRangeControllerAccessTest {

    private final List<String> messages = new ArrayList<>();
    private final List<String> serviceCalls = new ArrayList<>();
    private boolean optionOn;
    private boolean privileged;

    private final FlatRateRangeController controller = new FlatRateRangeController();
    private final CapturingFacesContext facesContext = new CapturingFacesContext();

    @BeforeEach
    void setUp() throws Exception {
        inject("configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return optionOn;
            }
        });
        inject("webUserController", new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return privileged && "MembershipSchemes".equals(privilege);
            }
        });
        inject("flatRateDiscountService", new FlatRateDiscountService() {
            @Override
            public String saveFlatRateRange(PaymentScheme scheme, PaymentMethod paymentMethod, Long rangeId,
                    Double fromAmount, Double toAmount, Double percentage, WebUser user) {
                serviceCalls.add("save");
                return null;
            }

            @Override
            public String retireFlatRateRange(PaymentScheme scheme, Long rangeId, WebUser user) {
                serviceCalls.add("retire");
                return null;
            }

            @Override
            public List<PaymentSchemeDiscount> fetchAllFlatRateRanges(PaymentScheme scheme) {
                serviceCalls.add("fetch");
                return new ArrayList<>();
            }
        });
        facesContext.install();
    }

    @AfterEach
    void tearDown() {
        facesContext.uninstall();
    }

    private void inject(String name, Object value) throws Exception {
        Field field = FlatRateRangeController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(controller, value);
    }

    private void assertEveryActionRefused() {
        controller.saveRange();
        controller.editRange();
        controller.removeRange();
        assertTrue(serviceCalls.isEmpty());
        assertEquals(3, messages.size());
        assertTrue(messages.stream().allMatch(m -> m.startsWith("You cannot change Flat Rate ranges.")));
    }

    @Test
    void withoutThePrivilegeEveryActionIsRefused() {
        optionOn = true;
        privileged = false;
        assertEveryActionRefused();
    }

    @Test
    void withTheOptionOffEveryActionIsRefused() {
        optionOn = false;
        privileged = true;
        assertEveryActionRefused();
    }

    private class CapturingFacesContext extends FacesContext {

        void install() {
            setCurrentInstance(this);
        }

        void uninstall() {
            setCurrentInstance(null);
        }

        @Override
        public void addMessage(String clientId, FacesMessage message) {
            messages.add(message.getSummary());
        }

        @Override
        public Application getApplication() {
            return null;
        }

        @Override
        public Iterator<String> getClientIdsWithMessages() {
            return null;
        }

        @Override
        public ExternalContext getExternalContext() {
            return null;
        }

        @Override
        public FacesMessage.Severity getMaximumSeverity() {
            return null;
        }

        @Override
        public Iterator<FacesMessage> getMessages() {
            return null;
        }

        @Override
        public Iterator<FacesMessage> getMessages(String clientId) {
            return null;
        }

        @Override
        public RenderKit getRenderKit() {
            return null;
        }

        @Override
        public boolean getRenderResponse() {
            return false;
        }

        @Override
        public boolean getResponseComplete() {
            return false;
        }

        @Override
        public ResponseStream getResponseStream() {
            return null;
        }

        @Override
        public void setResponseStream(ResponseStream responseStream) {
        }

        @Override
        public ResponseWriter getResponseWriter() {
            return null;
        }

        @Override
        public void setResponseWriter(ResponseWriter responseWriter) {
        }

        @Override
        public UIViewRoot getViewRoot() {
            return null;
        }

        @Override
        public void setViewRoot(UIViewRoot root) {
        }

        @Override
        public void release() {
        }

        @Override
        public void renderResponse() {
        }

        @Override
        public void responseComplete() {
        }
    }
}
