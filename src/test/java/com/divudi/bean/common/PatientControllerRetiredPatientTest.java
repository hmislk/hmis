package com.divudi.bean.common;

import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Issue #26640: the shared patient save does not write a patient that was merged after it was selected. */
public class PatientControllerRetiredPatientTest {

    public static class FakePatientFacade extends PatientFacade {

        public long answer;
        public int calls;
        public int writes;
        public boolean fail;

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            calls++;
            if (fail) {
                throw new IllegalStateException("query failed");
            }
            return answer;
        }

        @Override
        public void edit(Patient entity) {
            writes++;
        }

        @Override
        public void editAndFlush(Patient entity) {
            writes++;
        }

        @Override
        public void create(Patient entity) {
            writes++;
        }

        @Override
        public void createAndFlush(Patient entity) {
            writes++;
        }
    }

    private static PatientController controllerWith(FakePatientFacade f) {
        PatientController c = new PatientController();
        c.setEjbFacade(f);
        return c;
    }

    private static Patient patientWithId(Long id) {
        Patient p = new Patient();
        p.setId(id);
        Person person = new Person();
        person.setName("Patient A");
        p.setPerson(person);
        return p;
    }

    /** A small FacesContext that records the messages, so the refusal path runs for real. */
    public static class TestFacesContext extends FacesContext {

        public final List<FacesMessage> messages = new ArrayList<>();

        public TestFacesContext() {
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
    void refusal_isRetiredMessage_whenDatabaseSaysRetired() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, controllerWith(f).retiredPatientRefusal(patientWithId(5L)));
    }

    @Test
    void refusal_isCheckFailedMessage_whenTheCheckQueryFails() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        assertEquals(PatientFacade.PATIENT_CHECK_FAILED_MESSAGE, controllerWith(f).retiredPatientRefusal(patientWithId(5L)));
    }

    @Test
    void refusal_isNull_whenPatientIsActive() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 0;
        assertNull(controllerWith(f).retiredPatientRefusal(patientWithId(5L)));
        assertEquals(1, f.calls);
    }

    @Test
    void refusal_isNull_forNewPatientWithoutQuery() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertNull(controllerWith(f).retiredPatientRefusal(patientWithId(null)));
        assertNull(controllerWith(f).retiredPatientRefusal(null));
        assertEquals(0, f.calls);
    }

    @Test
    void saveSelected_writesNothing_whenPatientRetiredInDatabase() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertFalse(controllerWith(f).saveSelected(patientWithId(5L)));
        assertEquals(0, f.writes);
        assertEquals(1, faces.messages.size());
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, faces.messages.get(0).getSummary());
    }

    @Test
    void save_writesNothing_whenPatientRetiredInDatabase() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        controllerWith(f).save(patientWithId(5L));
        assertEquals(0, f.writes);
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, faces.messages.get(0).getSummary());
    }
}
