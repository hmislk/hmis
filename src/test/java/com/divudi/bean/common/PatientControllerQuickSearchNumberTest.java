package com.divudi.bean.common;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.clinic.ClinicController;
import com.divudi.bean.inward.AdmissionController;
import com.divudi.core.entity.Patient;
import com.divudi.core.facade.PatientFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * New patient gets the search number only while the page still has the unsaved
 * patient that the search left there.
 */
class PatientControllerQuickSearchNumberTest {

    private static final String NUMBER = "0700000000";

    private PatientController controller;
    private OpdPreBillController page;
    private final List<Patient> found = new ArrayList<>();
    private final RecordingFacesContext faces = new RecordingFacesContext();

    @BeforeEach
    void setUp() {
        faces.install(); // the search adds messages
        controller = new PatientController() {
            @Override
            public boolean isPatientSearchRestrictedToOwnRegistrations() {
                return false;
            }
        };
        controller.ejbFacade = new PatientFacade() {
            @Override
            public List<Patient> findByJpql(String jpql, Map<String, Object> parameters) {
                return new ArrayList<>(found);
            }
        };
        controller.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return defaultValue;
            }
        };
        controller.admissionController = new AdmissionController() {
            @Override
            public void fillCurrentPatientAllergies(Patient pt) {
                // Not needed here.
            }
        };
        page = new OpdPreBillController();
        controller.setQuickSearchPhoneNumber(NUMBER);
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private void search() throws Exception {
        controller.quickSearchPatientLongPhoneNumber(page);
    }

    // setCurrent() needs more beans, so the row click is set on the field.
    private void select(Patient patient) throws Exception {
        Field current = PatientController.class.getDeclaredField("current");
        current.setAccessible(true);
        current.set(controller, patient);
    }

    private static void assertNumber(String expected, Patient patient) {
        assertEquals(expected, patient.getPhoneNumberStringTransient());
        assertEquals(expected, patient.getMobileNumberStringTransient());
    }

    private void assertNewPatientGets(String expected) {
        controller.quickSearchNewPatient(page);
        assertNumber(expected, page.getPatient());
    }

    @Test
    void onePatientFound_newPatientGetsNoNumber() throws Exception {
        Patient p = new Patient();
        found.add(p);
        search();
        assertSame(p, page.getPatient());
        assertNull(controller.getQuickSearchPhoneNumber());
        assertNewPatientGets(null);
    }

    @Test
    void patientSelectedFromTheList_newPatientGetsNoNumber() throws Exception {
        found.addAll(Arrays.asList(new Patient(), new Patient()));
        search();
        select(found.get(1));
        controller.selectQuickOneFromQuickSearchPatient(page);
        assertSame(found.get(1), page.getPatient());
        assertNull(controller.getQuickSearchPhoneNumber());
        assertNewPatientGets(null);
    }

    @Test
    void nobodyFound_newPatientGetsTheNumber_alsoASecondTime() throws Exception {
        search();
        assertNumber(NUMBER, page.getPatient());
        assertNewPatientGets(NUMBER);
        assertNewPatientGets(NUMBER);
    }

    @Test
    void severalFound_newPatientGetsTheNumber() throws Exception {
        found.addAll(Arrays.asList(new Patient(), new Patient()));
        search();
        assertNewPatientGets(NUMBER);
    }

    @Test
    void patientReplacedAfterTheSearch_newPatientGetsNoNumber() throws Exception {
        search();
        page.setPatient(null); // what a new bill does
        assertNewPatientGets(null);
        assertNull(controller.getQuickSearchPhoneNumber());
    }

    @Test
    void patientSavedAfterTheSearch_newPatientGetsNoNumber() throws Exception {
        search();
        page.getPatient().setId(1L);
        assertNewPatientGets(null);
    }

    @Test
    void viewScopedPage_numberTypedWithoutASearch_isStillUsed() {
        ClinicController clinic = new ClinicController();
        clinic.setQuickSearchPhoneNumber(NUMBER);
        clinic.quickSearchNewPatient();
        assertNumber(NUMBER, clinic.getPatient());
    }
}
