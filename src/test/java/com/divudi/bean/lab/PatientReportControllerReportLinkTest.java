package com.divudi.bean.lab;

import com.divudi.bean.common.SecurityController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.UserPreference;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.facade.PatientReportFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Which report, and which note, the controller holds after a report link or a
 * customer view page is opened.
 */
public class PatientReportControllerReportLinkTest {

    private static final String KEY = "test-key";

    private final Map<Long, PatientReport> stored = new HashMap<>();
    private final Map<Long, Boolean> approvedInDatabase = new HashMap<>();
    private final SecurityController security = new SecurityController();
    private PatientReportController controller;

    @BeforeEach
    void setUp() throws Exception {
        controller = new PatientReportController();
        UserPreference preference = new UserPreference();
        preference.setEncrptionKey(KEY);
        set("sessionController", new SessionController() {
            @Override
            public UserPreference getApplicationPreference() {
                return preference;
            }
        });
        set("securityController", security);
        set("ejbFacade", new PatientReportFacade() {
            @Override
            public PatientReport find(Object id) {
                return stored.get((Long) id);
            }

            @Override
            public List<Object> findObjectByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                Object id = parameters.get("rid");
                return stored.containsKey((Long) id)
                        ? Collections.singletonList(approvedInDatabase.get((Long) id)) : new ArrayList<>();
            }
        });
    }

    @Test
    void approvedReportIsHeldWithoutANote() throws Exception {
        PatientReport r = store(1L, true, "Test A", "Bill/A");
        open(1L);
        assertSame(r, controller.getCurrentPatientReport());
        assertSame(r.getPatientInvestigation(), controller.getCurrentPtIx());
        assertNull(controller.getPendingReportNote());
        assertEquals(1, loadedValues().size());
    }

    @Test
    void onlyTheNoteIsHeldWhenApprovalIsCancelled() throws Exception {
        assertOnlyNoteHeld(false);
    }

    @Test
    void onlyTheNoteIsHeldWhenApprovalIsNotSet() throws Exception {
        assertOnlyNoteHeld(null);
    }

    @Test
    void showBackgroundLinkHoldsOnlyTheNoteWhenNotApproved() throws Exception {
        store(1L, false, "Test A", "Bill/A");
        controller.setEncryptedPatientReportId(token(1L));
        controller.preparePatientReportForReportLink();
        assertNull(controller.getCurrentPatientReport());
        assertEquals("Test A", controller.getPendingReportNote().getTestName());
    }

    @Test
    void nextLinkReplacesTheNote() throws Exception {
        store(1L, false, "Test A", "Bill/A");
        store(2L, false, "Test B", "Bill/B");
        PatientReport approved = store(3L, true, "Test C", "Bill/C");
        open(1L);
        assertNull(controller.getCurrentPatientReport());
        assertEquals("Bill/A", controller.getPendingReportNote().getBillNo());
        open(2L);
        assertEquals("Bill/B", controller.getPendingReportNote().getBillNo());
        assertEquals("Test B", controller.getPendingReportNote().getTestName());
        open(3L);
        assertNull(controller.getPendingReportNote());
        assertSame(approved, controller.getCurrentPatientReport());
    }

    @Test
    void nextLinkReplacesTheReport() throws Exception {
        store(1L, true, "Test A", "Bill/A");
        store(2L, false, "Test B", "Bill/B");
        open(1L);
        assertNotNull(controller.getCurrentPtIx());
        open(2L);
        assertNull(controller.getCurrentPatientReport());
        assertNull(controller.getCurrentPtIx());
        assertEquals(0, loadedValues().size());
        assertEquals("Bill/B", controller.getPendingReportNote().getBillNo());
    }

    @Test
    void reportWithoutABillGivesANoteWithBlanks() throws Exception {
        PatientReport r = store(1L, false, "Test A", "Bill/A");
        r.getPatientInvestigation().setBillItem(null);
        open(1L);
        assertNull(controller.getCurrentPatientReport());
        assertEquals("Test A", controller.getPendingReportNote().getTestName());
        assertNull(controller.getPendingReportNote().getBillNo());
        assertNull(controller.getPendingReportNote().getPatientName());
        assertNull(controller.getPendingReportNote().getInstitutionName());

        r.setPatientInvestigation(null);
        open(1L);
        assertNull(controller.getCurrentPatientReport());
        assertNull(controller.getPendingReportNote().getTestName());
    }

    @Test
    void invalidLinkHoldsNoReportAndNoNote() throws Exception {
        store(1L, true, "Test A", "Bill/A");
        store(2L, false, "Test B", "Bill/B");
        String expired = security.createBillToken(SecurityController.LINK_REPORT, 1L, new Date(System.currentTimeMillis() - 60000), KEY);
        String otherKind = security.createBillToken(SecurityController.LINK_BILL, 1L, tomorrow(), KEY);
        for (String t : new String[]{"hmac.wrong", "wrong", expired, otherKind, token(99L), null}) {
            open(1L);
            assertNotNull(controller.getCurrentPatientReport());
            openToken(t);
            assertNull(controller.getCurrentPatientReport(), t);
            assertNull(controller.getPendingReportNote(), t);

            open(2L);
            assertNotNull(controller.getPendingReportNote());
            openToken(t);
            assertNull(controller.getCurrentPatientReport(), t);
            assertNull(controller.getPendingReportNote(), t);
        }
    }

    @Test
    void customerViewKeepsAnApprovedReport() throws Exception {
        PatientReport r = store(1L, true, "Test A", "Bill/A");
        open(1L);
        controller.prepareReportForCustomerView();
        assertSame(r, controller.getCurrentPatientReport());
        assertNull(controller.getPendingReportNote());
    }

    @Test
    void customerViewHoldsOnlyTheNoteWhenApprovalWasCancelledSinceTheReportWasLoaded() throws Exception {
        store(1L, true, "Test A", "Bill/A");
        open(1L);
        approvedInDatabase.put(1L, false);
        controller.prepareReportForCustomerView();
        assertNull(controller.getCurrentPatientReport());
        assertNull(controller.getCurrentPtIx());
        assertEquals("Bill/A", controller.getPendingReportNote().getBillNo());
        controller.prepareReportForCustomerView();
        assertEquals("Bill/A", controller.getPendingReportNote().getBillNo());
    }

    @Test
    void customerViewWithoutAReportGivesNoError() throws Exception {
        controller.prepareReportForCustomerView();
        assertNull(controller.getCurrentPatientReport());
        assertNull(controller.getPendingReportNote());
    }

    private void assertOnlyNoteHeld(Boolean approved) throws Exception {
        store(1L, approved, "Test A", "Bill/A");
        open(1L);
        assertNull(controller.getCurrentPatientReport());
        assertNull(controller.getCurrentPtIx());
        assertEquals(0, loadedValues().size());
        assertEquals("Test Institution", controller.getPendingReportNote().getInstitutionName());
        assertEquals("Test Patient", controller.getPendingReportNote().getPatientName());
        assertEquals("Test A", controller.getPendingReportNote().getTestName());
        assertEquals("Bill/A", controller.getPendingReportNote().getBillNo());
    }

    private void open(Long id) {
        openToken(token(id));
    }

    private void openToken(String token) {
        controller.setEncryptedPatientReportId(token);
        controller.preparePatientReportByIdForRequests();
    }

    private String token(Long id) {
        return security.createBillToken(SecurityController.LINK_REPORT, id, tomorrow(), KEY);
    }

    private static Date tomorrow() {
        return new Date(System.currentTimeMillis() + 86400000L);
    }

    private PatientReport store(Long id, Boolean approved, String testName, String billNo) {
        Person person = new Person();
        person.setName("Test Patient");
        Patient patient = new Patient();
        patient.setPerson(person);
        Institution institution = new Institution();
        institution.setName("Test Institution");
        Bill bill = new Bill();
        bill.setDeptId(billNo);
        bill.setInstitution(institution);
        bill.setPatient(patient);
        BillItem billItem = new BillItem();
        billItem.setBill(bill);
        Investigation investigation = new Investigation();
        investigation.setName(testName);
        PatientInvestigation pi = new PatientInvestigation();
        pi.setInvestigation(investigation);
        pi.setBillItem(billItem);
        PatientReportItemValue value = new PatientReportItemValue();
        value.setId(id * 10);
        value.setStrValue("5");
        PatientReport r = new PatientReport();
        r.setId(id);
        r.setPatientInvestigation(pi);
        r.setApproved(approved);
        r.setPatientReportItemValues(new ArrayList<>(Collections.singletonList(value)));
        stored.put(id, r);
        approvedInDatabase.put(id, approved);
        return r;
    }

    private Map<?, ?> loadedValues() throws Exception {
        Field f = PatientReportController.class.getDeclaredField("loadedValues");
        f.setAccessible(true);
        return (Map<?, ?>) f.get(controller);
    }

    private void set(String name, Object value) throws Exception {
        Field f = PatientReportController.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(controller, value);
    }
}
