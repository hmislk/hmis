package com.divudi.bean.common;

import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.PatientFacade;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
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
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Issue #26631: settleOpdBatchBill, the action of the cashier pre-bill settle
 * button, checks the patient before anything else. With the patient retired in
 * the database it returns before it reads the payment method or writes.
 */
class OpdPreSettleControllerPatientCheckTest {

    private static class FakePatientFacade extends PatientFacade {

        long answer;
        boolean fail;
        int calls;

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            calls++;
            if (fail) {
                throw new IllegalStateException("query failed");
            }
            return answer;
        }
    }

    private static OpdPreSettleController controller(FakePatientFacade f) {
        OpdPreSettleController c = new OpdPreSettleController();
        c.setPatientFacade(f);
        Patient p = new Patient();
        p.setId(5L);
        PreBill pre = new PreBill();
        pre.setPatient(p);
        c.setPreBill(pre);
        c.setSaleBill(new BilledBill());
        return c;
    }

    /** A small FacesContext that records the messages, so the refusal path runs for real. */
    private static class TestFacesContext extends FacesContext {

        final List<FacesMessage> messages = new ArrayList<>();

        TestFacesContext() {
            setCurrentInstance(this);
        }

        @Override
        public void addMessage(String clientId, FacesMessage message) {
            messages.add(message);
        }

        @Override
        public Application getApplication() {
            return null;
        }

        @Override
        public Iterator<String> getClientIdsWithMessages() {
            return Collections.emptyIterator();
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
            return messages.iterator();
        }

        @Override
        public Iterator<FacesMessage> getMessages(String clientId) {
            return messages.iterator();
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
            setCurrentInstance(null);
        }

        @Override
        public void renderResponse() {
        }

        @Override
        public void responseComplete() {
        }
    }

    private TestFacesContext faces;

    @BeforeEach
    void setUpFaces() {
        faces = new TestFacesContext();
    }

    @AfterEach
    void releaseFaces() {
        faces.release();
    }

    @Test
    void settleOpdBatchBill_stopsFirst_whenPatientRetiredInDatabase() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        OpdPreSettleController c = controller(f);
        c.setEditingQty(3.0);
        c.settleOpdBatchBill();
        assertEquals(1, f.calls);
        assertEquals(1, faces.messages.size());
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, faces.messages.get(0).getSummary());
        // The statement after the guard clears editingQty; it did not run.
        assertEquals(3.0, c.getEditingQty());
        // Nothing past the check ran: no payment method was read from the pre-bill, no sale bill was saved.
        assertNull(c.getSaleBill().getId());
        assertNull(c.getPreBill().getPaymentMethod());
    }

    @Test
    void settleOpdBatchBill_stopsFirst_whenTheCheckFails() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        OpdPreSettleController c = controller(f);
        c.setEditingQty(3.0);
        c.settleOpdBatchBill();
        assertEquals(1, f.calls);
        assertEquals(1, faces.messages.size());
        assertEquals(PatientFacade.PATIENT_CHECK_FAILED_MESSAGE, faces.messages.get(0).getSummary());
        assertEquals(3.0, c.getEditingQty());
        assertNull(c.getSaleBill().getId());
    }
}
