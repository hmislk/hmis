package com.divudi.bean.clinical;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.PatientController;
import com.divudi.bean.inward.InpatientClinicalDataController;
import com.divudi.bean.pharmacy.PharmacySaleController;
import com.divudi.core.data.clinical.ClinicalFindingValueType;
import com.divudi.core.data.clinical.DocumentTemplateType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.entity.clinical.DocumentTemplate;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * A page makes its empty entries when it is drawn, and the controllers live as
 * long as the session. The entries must still go to the visit that is open.
 */
class EntriesOfOpenVisitTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final List<ClinicalFindingValue> saved = new ArrayList<>();
    private final PatientEncounter first = visit(1L);
    private final PatientEncounter second = visit(2L);
    private final PatientEncounterController visits = new PatientEncounterController() {
        @Override
        public void refreshIssuableSuggestions() {
        }
    };
    private final InpatientClinicalDataController admissions = new InpatientClinicalDataController();

    private final ClinicalFindingValueFacade findings = new ClinicalFindingValueFacade() {
        @Override
        public void create(ClinicalFindingValue v) {
            saved.add(v);
        }

        @Override
        public void edit(ClinicalFindingValue v) {
        }

        @Override
        public List<ClinicalFindingValue> findByJpql(String jpql, Map<String, Object> parameters) {
            return new ArrayList<>();
        }
    };
    private final PatientEncounterFacade encounters = new PatientEncounterFacade() {
        @Override
        public void edit(PatientEncounter e) {
        }
    };

    @BeforeEach
    void setUp() {
        faces.install();
        set(PatientEncounterController.class, visits, "clinicalFindingValueFacade", findings);
        set(PatientEncounterController.class, visits, "ejbFacade", encounters);
        set(PatientEncounterController.class, visits, "encounterFindingValues", new ArrayList<>());
        set(InpatientClinicalDataController.class, admissions, "clinicalFindingValueFacade", findings);
        set(InpatientClinicalDataController.class, admissions, "ejbFacade", encounters);
        set(InpatientClinicalDataController.class, admissions, "encounterFindingValues", new ArrayList<>());
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static void set(Class<?> type, Object target, String name, Object value) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static PatientEncounter visit(Long id) {
        Patient patient = new Patient();
        patient.setId(id + 100);
        patient.setPerson(new Person());
        PatientEncounter e = new PatientEncounter();
        e.setId(id);
        e.setPatient(patient);
        return e;
    }

    private void assertSavedInSecondVisit(ClinicalFindingValue entry) {
        assertEquals(List.of(entry), saved);
        assertSame(second, entry.getEncounter());
        assertSame(second.getPatient(), entry.getPatient());
        assertSame(second.getPatient().getPerson(), entry.getPerson());
    }

    @Test
    void investigationOfTheVisitPage() {
        visits.setCurrent(first);
        ClinicalFindingValue entry = visits.getEncounterInvestigation();
        visits.setCurrent(second);
        visits.setEncounterInvestigation(entry);
        entry.setItemValue(new Investigation());
        visits.addEncounterInvestigation();
        assertSavedInSecondVisit(entry);
    }

    /** The earlier visit can be a visit of the same patient, so the patient alone does not show the fault. */
    @Test
    void firstInvestigationOfTheNextVisitOfTheSamePatient() {
        second.setPatient(first.getPatient());
        visits.setCurrent(first);
        visits.getEncounterInvestigation();
        visits.setCurrent(second);
        visits.fillCurrentEncounterLists(second);
        ClinicalFindingValue entry = visits.getEncounterInvestigation();
        entry.setItemValue(new Investigation());
        visits.addEncounterInvestigation();
        assertSavedInSecondVisit(entry);
    }

    @Test
    void firstInvestigationOfTheNextAdmissionOfTheSamePatient() {
        second.setPatient(first.getPatient());
        admissions.setCurrent(first);
        admissions.getEncounterInvestigation();
        admissions.setCurrent(second);
        ClinicalFindingValue entry = admissions.getEncounterInvestigation();
        entry.setItemValue(new Investigation());
        admissions.addEncounterInvestigation();
        assertSavedInSecondVisit(entry);
    }

    @Test
    void datesOfTheMedicalCertificateStayWithTheirVisit() {
        visits.setCurrent(first);
        visits.setMedicalCertificateFromDate(new java.util.Date());
        visits.setMedicalCertificateToDate(new java.util.Date());
        visits.setCurrent(second);
        assertNull(visits.getMedicalCertificateFromDate());
        assertNull(visits.getMedicalCertificateToDate());
    }

    @Test
    void procedureOfTheVisitPage() {
        visits.setCurrent(first);
        ClinicalFindingValue entry = visits.getEncounterProcedure();
        visits.setCurrent(second);
        visits.setEncounterProcedure(entry);
        entry.setItemValue(new Investigation());
        visits.addEncounterProcedure();
        assertSavedInSecondVisit(entry);
    }

    @Test
    void planOfActionOfTheVisitPage() {
        visits.setCurrent(first);
        ClinicalFindingValue entry = visits.getEncounterPlanOfAction();
        visits.setCurrent(second);
        visits.setEncounterPlanOfAction(entry);
        entry.setItemValue(new Investigation());
        visits.addPlanOfAction();
        assertSavedInSecondVisit(entry);
    }

    @Test
    void investigationOfAnAdmission() {
        admissions.setCurrent(first);
        ClinicalFindingValue entry = admissions.getEncounterInvestigation();
        admissions.setCurrent(second);
        admissions.setEncounterInvestigation(entry);
        entry.setItemValue(new Investigation());
        admissions.addEncounterInvestigation();
        assertSavedInSecondVisit(entry);
    }

    @Test
    void procedureOfAnAdmission() {
        admissions.setCurrent(first);
        ClinicalFindingValue entry = admissions.getEncounterProcedure();
        admissions.setCurrent(second);
        admissions.setEncounterProcedure(entry);
        entry.setItemValue(new Investigation());
        admissions.addEncounterProcedure();
        assertSavedInSecondVisit(entry);
    }

    @Test
    void documentClosesWhenAnotherAdmissionIsOpened() {
        ClinicalFindingValue letter = new ClinicalFindingValue();
        letter.setEncounter(first);
        admissions.setCurrent(first);
        admissions.setEncounterReferral(letter);
        admissions.fillCurrentEncounterLists(visit(1L));
        assertSame(letter, admissions.getEncounterReferral());
        admissions.fillCurrentEncounterLists(second);
        assertNull(admissions.getEncounterReferral());
    }

    @Test
    void testResultOfTheVisitBeforeIsRemoved() {
        visits.setCurrent(first);
        ClinicalFindingValue entry = visits.getEncounterInvestigationResult();
        assertSame(first, entry.getEncounter());
        visits.setCurrent(second);
        visits.fillCurrentEncounterLists(second);
        assertSame(second, visits.getEncounterInvestigationResult().getEncounter());
    }

    @Test
    void testResultOfAnotherVisitIsNotSaved() {
        List<PatientEncounter> reports = new ArrayList<>();
        PatientEncounterController page = new PatientEncounterController() {
            @Override
            public void createNewResultReport(ClinicalFindingValue result) {
                reports.add(result.getEncounter());
            }

            @Override
            public BillItem getCurrentBillItem() {
                return new BillItem();
            }
        };
        set(PatientEncounterController.class, page, "clinicalFindingValueFacade", findings);
        set(PatientEncounterController.class, page, "ejbFacade", encounters);
        set(PatientEncounterController.class, page, "encounterFindingValues", new ArrayList<>());
        page.setCurrent(first);
        ClinicalFindingValue entry = page.getEncounterInvestigationResult();
        page.setCurrent(second);
        page.setEncounterInvestigationResult(entry);
        entry.setItemValue(new Investigation());
        page.addEncounterInvestigationResults();
        assertEquals(List.of(), saved);
        assertEquals(List.of(), reports);
    }

    @Test
    void entriesThatAreNotSavedStayInTheirVisit() {
        visits.setCurrent(first);
        ClinicalFindingValue medicine = visits.getEncounterMedicine();
        ClinicalFindingValue allergy = visits.getPatientAllergy();
        visits.setDiagnosisComments("typed for the first visit");
        visits.setEncounterPrescreption(new ClinicalFindingValue());
        visits.setCurrent(visit(1L));
        visits.fillCurrentEncounterLists(visit(1L));
        assertSame(medicine, visits.getEncounterMedicine());
        assertEquals("typed for the first visit", visits.getDiagnosisComments());
        visits.setCurrent(second);
        assertNotSame(medicine, visits.getEncounterMedicine());
        assertNotSame(allergy, visits.getPatientAllergy());
        assertEquals("", visits.getDiagnosisComments());
        assertNull(visits.getEncounterPrescreption());
    }

    @Test
    void entriesOfThePatientProfileStayWithTheirPatient() {
        visits.setPatient(first.getPatient());
        List<ClinicalFindingValue> typed = entriesOfTheProfile();
        visits.setPatient(first.getPatient());
        List<ClinicalFindingValue> samePatient = entriesOfTheProfile();
        visits.setPatient(second.getPatient());
        List<ClinicalFindingValue> nextPatient = entriesOfTheProfile();
        for (int i = 0; i < typed.size(); i++) {
            // equals compares only the ids, and these entries have no id.
            assertSame(typed.get(i), samePatient.get(i));
            assertNotSame(typed.get(i), nextPatient.get(i));
        }
    }

    private List<ClinicalFindingValue> entriesOfTheProfile() {
        return List.of(visits.getPatientAllergy(), visits.getPatientMedicine(),
                visits.getPatientDiagnosis(), visits.getPatientProcedure());
    }

    @Test
    void wardMedicineEntryStaysInItsAdmission() {
        admissions.setCurrent(first);
        ClinicalFindingValue medicine = admissions.getAdmissionWardMedicine();
        admissions.setCurrent(visit(1L));
        assertSame(medicine, admissions.getAdmissionWardMedicine());
        admissions.setCurrent(second);
        assertNotSame(medicine, admissions.getAdmissionWardMedicine());
    }

    @Test
    void documentOfAnotherVisitIsNotSavedOrRemoved() {
        ClinicalFindingValue letter = new ClinicalFindingValue();
        letter.setEncounter(first);
        letter.setLobValue("letter of the first visit");
        PastPatientEncounterController past = new PastPatientEncounterController();
        set(PastPatientEncounterController.class, past, "clinicalFindingValueFacade", findings);
        visits.setCurrent(second);
        visits.setEncounterReferral(letter);
        visits.saveEncounterReferral();
        visits.removeEncounterReferral();
        past.setCurrent(second);
        past.setEncounterReferral(letter);
        past.saveEncounterReferral();
        past.removeEncounterReferral();
        admissions.setCurrent(second);
        admissions.setEncounterReferral(letter);
        admissions.saveEncounterReferral();
        admissions.removeEncounterReferral();
        assertEquals(List.of(), saved);
        assertFalse(letter.isRetired());

        visits.setCurrent(visit(1L));
        visits.setEncounterReferral(letter);
        visits.saveEncounterReferral();
        assertEquals(List.of(letter), saved);
    }

    @Test
    void chartsOfTheVisitBeforeAreRemoved() {
        visits.setCurrent(first);
        visits.fillCurrentEncounterLists(first);
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{1, 2, 3});
        set(PatientEncounterController.class, visits, "bmiWeightData", rows);
        visits.fillCurrentEncounterLists(visit(1L));
        assertEquals(1, visits.getBmiWeightData().size());
        visits.fillCurrentEncounterLists(second);
        assertEquals(0, visits.getBmiWeightData().size());
    }

    /** Another visit can be open on the visit page while a visit of the queue goes to the pharmacy. */
    @Test
    void pharmacyBillTakesThePrescriptionAndTheMedicinesOfItsVisit() {
        List<PatientEncounter> read = new ArrayList<>();
        // A prescription that the doctor makes from a template on the visit page is saved as a document.
        DocumentTemplate template = new DocumentTemplate();
        template.setType(DocumentTemplateType.Prescription);
        ClinicalFindingValue letter = new ClinicalFindingValue();
        letter.setClinicalFindingValueType(ClinicalFindingValueType.VisitDocument);
        letter.setLobValue("a letter");
        ClinicalFindingValue prescription = new ClinicalFindingValue();
        prescription.setClinicalFindingValueType(ClinicalFindingValueType.VisitDocument);
        prescription.setDocumentTemplate(template);
        prescription.setLobValue("text of the second visit");
        ClinicalFindingValue medicine = new ClinicalFindingValue();
        PatientEncounterController open = new PatientEncounterController() {
            @Override
            public List<ClinicalFindingValue> fillCurrentEncounterFindingValues(PatientEncounter encounter, List<ClinicalFindingValueType> types) {
                read.add(encounter);
                return types == null ? List.of(letter, prescription) : List.of(medicine);
            }

            @Override
            public void fillCurrentEncounterLists(PatientEncounter encounter) {
                throw new IllegalStateException("the lists of the open visit must stay");
            }
        };
        List<Object> given = new ArrayList<>();
        PharmacySaleController sale = new PharmacySaleController() {
            @Override
            public void setPatient(Patient patient) {
            }

            @Override
            public PreBill getPreBill() {
                return null;
            }

            @Override
            public Bill getBill() {
                return null;
            }

            @Override
            public void setPrescriptionHtml(String html) {
                given.add(html);
            }

            @Override
            public void addBillItemsFromEncounterMedicines(List<ClinicalFindingValue> medicines) {
                given.addAll(medicines);
            }
        };
        PracticeBookingController queue = new PracticeBookingController();
        set(PracticeBookingController.class, queue, "patientEncounterController", open);
        set(PracticeBookingController.class, queue, "pharmacySaleController", sale);
        set(PracticeBookingController.class, queue, "patientEncounterFacade", new PatientEncounterFacade() {
            @Override
            public PatientEncounter findFirstByJpql(String jpql, Map<String, Object> parameters) {
                return second;
            }
        });
        queue.setBillSession(new BillSession());
        queue.issuePharmacyBill();
        assertEquals(List.of(second, second), read);
        assertEquals(List.of("text of the second visit", medicine), given);
    }

    @Test
    void visitFromTheQueueSelectsItsOwnPatient() {
        List<Patient> selected = new ArrayList<>();
        PatientController patients = new PatientController() {
            @Override
            public void setCurrent(Patient current) {
                selected.add(current);
            }
        };
        PracticeBookingController queue = new PracticeBookingController() {
            @Override
            public void opdVisitFromServiceSession() {
                setOpdVisit(second);
            }
        };
        set(PracticeBookingController.class, queue, "patientController", patients);
        set(PracticeBookingController.class, queue, "patientEncounterController", new PatientEncounterController() {
            @Override
            public void fillCurrentEncounterLists(PatientEncounter encounter) {
            }

            @Override
            public void generateDocumentsFromDocumentTemplates(PatientEncounter encounter) {
            }

            @Override
            public void saveSelected() {
            }
        });
        queue.setBillSession(new BillSession());
        queue.opdVisitFromQueue();
        assertEquals(List.of(second.getPatient()), selected);
    }
}
