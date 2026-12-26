package com.divudi.bean.inward;

import com.divudi.core.data.clinical.ClinicalFindingValueType;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.service.AuditService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdmissionPatientChangeControllerAllergyTest {

    private static class StubFacade extends ClinicalFindingValueFacade {

        final List<ClinicalFindingValue> created = new ArrayList<>();
        final List<ClinicalFindingValue> edited = new ArrayList<>();
        final List<ClinicalFindingValue> stored = new ArrayList<>();
        long nextId = 100;

        @Override
        public void create(ClinicalFindingValue entity) {
            entity.setId(nextId++);
            created.add(entity);
        }

        @Override
        public void edit(ClinicalFindingValue entity) {
            edited.add(entity);
        }

        @Override
        public List<ClinicalFindingValue> findByJpql(String jpql, Map<String, Object> parameters) {
            return new ArrayList<>(stored);
        }
    }

    private static class StubAudit extends AuditService {

        int calls;

        @Override
        public void logEncounterAudit(com.divudi.core.entity.PatientEncounter pe, String eventTrigger,
                Object before, Object after, com.divudi.core.entity.WebUser user,
                String entityType, Long objectId) {
            calls++;
        }
    }

    private AdmissionPatientChangeController controller;
    private StubFacade facade;
    private StubAudit audit;

    @BeforeEach
    void setUp() {
        controller = new AdmissionPatientChangeController();
        facade = new StubFacade();
        audit = new StubAudit();
        controller.setClinicalFindingValueFacade(facade);
        controller.setAuditService(audit);
    }

    private static Patient patient(Long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    private static ClinicalFindingValue allergy(Long id, String text) {
        ClinicalFindingValue a = new ClinicalFindingValue();
        a.setId(id);
        a.setClinicalFindingValueType(ClinicalFindingValueType.PatientFoodAllergy);
        a.setStringValue(text);
        return a;
    }

    @Test
    void anotherPatientResetsTheListAndLoadsSavedAllergies() {
        controller.setPatient(patient(1L));
        controller.getPatientAllergies().add(allergy(null, "Prawns"));

        facade.stored.add(allergy(7L, "Nuts"));
        controller.setPatient(patient(2L));

        assertEquals(1, controller.getPatientAllergies().size());
        assertEquals(Long.valueOf(7L), controller.getPatientAllergies().get(0).getId());
    }

    @Test
    void anotherPatientWithoutIdLeavesAnEmptyList() {
        controller.setPatient(patient(1L));
        controller.getPatientAllergies().add(allergy(null, "Prawns"));

        controller.setPatient(new Patient());

        assertTrue(controller.getPatientAllergies().isEmpty());
    }

    @Test
    void sameInstanceKeepsTheEntries() {
        Patient p = new Patient();
        controller.setPatient(p);
        controller.getPatientAllergies().add(allergy(null, "Prawns"));

        controller.setPatient(p);

        assertEquals(1, controller.getPatientAllergies().size());
    }

    @Test
    void sameIdKeepsTheEntries() {
        controller.setPatient(patient(5L));
        controller.getPatientAllergies().add(allergy(null, "Prawns"));

        controller.setPatient(patient(5L));

        assertEquals(1, controller.getPatientAllergies().size());
    }

    @Test
    void confirmCreatesNewEntriesForTheNewPatientOnlyOnce() {
        Patient p = patient(3L);
        controller.setPatient(p);
        ClinicalFindingValue added = allergy(null, "Prawns");
        controller.getPatientAllergies().add(added);
        ClinicalFindingValue existing = allergy(8L, "Nuts");
        controller.getPatientAllergies().add(existing);

        controller.saveAllergyChanges(p);
        controller.saveAllergyChanges(p);

        assertEquals(1, facade.created.size());
        assertSame(added, facade.created.get(0));
        assertSame(p, added.getPatient());
        assertTrue(facade.edited.isEmpty());
        assertEquals(1, audit.calls);
    }

    @Test
    void removingTheSecondUnsavedAllergyKeepsTheFirst() {
        Patient p = patient(3L);
        controller.setPatient(p);
        ClinicalFindingValue first = allergy(null, "Prawns");
        ClinicalFindingValue second = allergy(null, "Dust");
        controller.getPatientAllergies().add(first);
        controller.getPatientAllergies().add(second);

        controller.removePatientAllergy(second);
        controller.saveAllergyChanges(p);

        assertEquals(1, facade.created.size());
        assertSame(first, facade.created.get(0));
    }

    @Test
    void removedSavedAllergyIsRetiredOnlyAtConfirm() {
        Patient p = patient(3L);
        facade.stored.add(allergy(9L, "Nuts"));
        controller.setPatient(p);
        ClinicalFindingValue saved = controller.getPatientAllergies().get(0);
        ClinicalFindingValue unsaved = allergy(null, "Dust");
        controller.getPatientAllergies().add(unsaved);

        controller.removePatientAllergy(saved);
        controller.removePatientAllergy(unsaved);

        assertTrue(facade.edited.isEmpty());
        assertTrue(facade.created.isEmpty());

        controller.saveAllergyChanges(p);

        assertEquals(1, facade.edited.size());
        assertTrue(saved.isRetired());
        assertTrue(facade.created.isEmpty());
    }
}
