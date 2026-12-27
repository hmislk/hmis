package com.divudi.bean.channel;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.ServiceSessionFacade;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.faces.context.ExternalContext;
import javax.faces.context.ExternalContextWrapper;
import javax.faces.context.FacesContext;
import javax.faces.context.Flash;
import javax.persistence.TemporalType;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pay and Pay Session open the payment form for the new doctor or session,
 * not the bill of the payment before (#26988).
 */
class ChannelStaffPaymentResetTest {

    private final KeepMessagesFlash flash = new KeepMessagesFlash();
    private final RecordingFacesContext faces = new RecordingFacesContext() {
        private final ExternalContext external = new ExternalContextWrapper() {
            @Override
            public ExternalContext getWrapped() {
                return null;
            }

            @Override
            public Flash getFlash() {
                return flash;
            }
        };

        @Override
        public ExternalContext getExternalContext() {
            return external;
        }
    };
    private final BillFee due = new BillFee();
    private ChannelStaffPaymentBillController controller;

    @BeforeEach
    void afterAnEarlierPayment() throws Exception {
        faces.install();
        due.setFeeValue(500.0);

        controller = new ChannelStaffPaymentBillController();
        controller.billFeeFacade = new BillFeeFacade() {
            @Override
            public List<BillFee> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                return dues();
            }

            @Override
            public List<BillFee> findByJpqlWithLeftJoinFetch(String jpql, Map<String, Object> parameters, TemporalType tt, String... paths) {
                return dues();
            }
        };
        controller.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key) {
                return false;
            }
        };
        setField("serviceSessionFacade", new ServiceSessionFacade() {
            @Override
            public List<ServiceSession> findByJpql(String jpql, Map<String, Object> parameters) {
                return new ArrayList<>();
            }
        });

        SessionInstance paidSession = new SessionInstance();
        paidSession.setStaff(new Staff());
        controller.setSessionInstance(paidSession);
        controller.setCurrentStaff(paidSession.getStaff());
        controller.setPrintPreview(true);
    }

    @AfterEach
    void clearFacesContext() {
        faces.uninstall();
    }

    @Test
    void paySessionOpensTheFormOfTheNewSession() {
        SessionInstance next = new SessionInstance();
        next.setStaff(new Staff());

        controller.prepareSessionPayment(next);

        assertFalse(controller.getPrintPreview(), "The last paid bill must not show");
        assertSame(next, controller.getSessionInstance());
        assertSame(next.getStaff(), controller.getCurrentStaff());
        assertEquals(500.0, controller.getTotalDue());
    }

    @Test
    void payOnTheDueSearchOpensTheFormOfTheNewDoctor() {
        Staff nextDoctor = new Staff();
        due.setStaff(nextDoctor);
        due.setSpeciality(new Speciality());

        String page = controller.navigateToPayDueBillFee(due);

        assertTrue(page.startsWith("/channel/channel_payment_staff_bill"));
        assertFalse(controller.getPrintPreview(), "The last paid bill must not show");
        assertSame(nextDoctor, controller.getCurrentStaff());
        assertSame(nextDoctor, controller.getSessionPaymentStaff(), "The session paid before must be cleared");
        assertEquals(1, controller.getDueBillFees().size());
        assertEquals(500.0, controller.getTotalDue());
        assertTrue(flash.keepMessages);
    }

    private List<BillFee> dues() {
        List<BillFee> fees = new ArrayList<>();
        fees.add(due);
        return fees;
    }

    private void setField(String name, Object value) throws Exception {
        Field field = ChannelStaffPaymentBillController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(controller, value);
    }

    /** Only keeps the "keep messages" flag. */
    private static final class KeepMessagesFlash extends Flash {

        private boolean keepMessages;

        @Override
        public void setKeepMessages(boolean newValue) {
            keepMessages = newValue;
        }

        @Override
        public boolean isKeepMessages() {
            return keepMessages;
        }

        @Override
        public boolean isRedirect() {
            return false;
        }

        @Override
        public void setRedirect(boolean newValue) {
        }

        @Override
        public void putNow(String key, Object value) {
        }

        @Override
        public void keep(String key) {
        }

        @Override
        public void doPrePhaseActions(FacesContext ctx) {
        }

        @Override
        public void doPostPhaseActions(FacesContext ctx) {
        }

        @Override
        public int size() {
            return 0;
        }

        @Override
        public boolean isEmpty() {
            return true;
        }

        @Override
        public boolean containsKey(Object key) {
            return false;
        }

        @Override
        public boolean containsValue(Object value) {
            return false;
        }

        @Override
        public Object get(Object key) {
            return null;
        }

        @Override
        public Object put(String key, Object value) {
            return null;
        }

        @Override
        public Object remove(Object key) {
            return null;
        }

        @Override
        public void putAll(Map<? extends String, ?> m) {
        }

        @Override
        public void clear() {
        }

        @Override
        public Set<String> keySet() {
            return java.util.Collections.emptySet();
        }

        @Override
        public Collection<Object> values() {
            return java.util.Collections.emptyList();
        }

        @Override
        public Set<Map.Entry<String, Object>> entrySet() {
            return java.util.Collections.emptySet();
        }
    }
}
