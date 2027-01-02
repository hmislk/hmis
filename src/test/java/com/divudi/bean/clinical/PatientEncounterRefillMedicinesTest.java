package com.divudi.bean.clinical;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.clinical.ClinicalFindingValueType;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.entity.clinical.Prescription;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.core.facade.PrescriptionFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for #27426: Refill on the EMR visit page must copy Patient
 * Profile medicines into new VisitMedicine rows and Prescriptions instead of
 * moving the profile entries out of Patient Profile.
 */
public class PatientEncounterRefillMedicinesTest {

    private static void inject(Object target, String fieldName, Object value) throws Exception {
        Field f = PatientEncounterController.class.getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    public void secondRefillClickAddsNothingAndNamesSkippedMedicine() throws Exception {
        Patient patient = new Patient();
        patient.setId(1L);
        PatientEncounter encounter = new PatientEncounter();
        encounter.setId(2L);
        encounter.setPatient(patient);

        Item drug = new Item();
        drug.setId(10L);
        drug.setName("Test Medicine");

        Prescription profileRx = new Prescription();
        profileRx.setItem(drug);
        ClinicalFindingValue profileEntry = new ClinicalFindingValue();
        profileEntry.setClinicalFindingValueType(ClinicalFindingValueType.PatientMedicine);
        profileEntry.setPrescription(profileRx);

        List<Prescription> createdRx = new ArrayList<>();
        List<ClinicalFindingValue> createdCfv = new ArrayList<>();

        PatientEncounterController controller = new PatientEncounterController() {
            @Override
            public List<ClinicalFindingValue> fillCurrentPatientClinicalFindingValues(
                    Patient p, List<ClinicalFindingValueType> types) {
                return Collections.singletonList(profileEntry);
            }

            @Override
            public void refreshIssuableSuggestions() {
            }

            @Override
            public void updateOrGeneratePrescription() {
            }
        };
        controller.setCurrent(encounter);
        controller.setEncounterFindingValues(new ArrayList<>());

        inject(controller, "prescriptionFacade", new PrescriptionFacade() {
            @Override
            public void create(Prescription entity) {
                createdRx.add(entity);
            }
        });
        inject(controller, "clinicalFindingValueFacade", new ClinicalFindingValueFacade() {
            @Override
            public void create(ClinicalFindingValue entity) {
                createdCfv.add(entity);
            }
        });

        RecordingFacesContext faces = new RecordingFacesContext();
        faces.install();
        try {
            controller.fillMedicines(patient);
            assertTrue(faces.messages.isEmpty());

            controller.fillMedicines(patient);
        } finally {
            faces.uninstall();
        }

        assertEquals(1, createdRx.size());
        assertEquals(1, createdCfv.size());
        assertEquals(1, controller.getEncounterMedicines().size());
        assertEquals(1, faces.messages.size());
        assertTrue(faces.messages.get(0).contains("Test Medicine"));
    }

    @Test
    public void twoRegimensOfOneItemAreBothCopiedOnceOnly() throws Exception {
        Patient patient = new Patient();
        patient.setId(1L);
        PatientEncounter encounter = new PatientEncounter();
        encounter.setId(2L);
        encounter.setPatient(patient);

        Item drug = new Item();
        drug.setId(10L);
        drug.setName("Test Medicine");

        List<ClinicalFindingValue> profileEntries = new ArrayList<>();
        for (double dose : new double[]{1.0, 2.0}) {
            Prescription profileRx = new Prescription();
            profileRx.setItem(drug);
            profileRx.setDose(dose);
            ClinicalFindingValue profileEntry = new ClinicalFindingValue();
            profileEntry.setClinicalFindingValueType(ClinicalFindingValueType.PatientMedicine);
            profileEntry.setPrescription(profileRx);
            profileEntries.add(profileEntry);
        }

        List<Prescription> createdRx = new ArrayList<>();
        List<ClinicalFindingValue> createdCfv = new ArrayList<>();

        PatientEncounterController controller = new PatientEncounterController() {
            @Override
            public List<ClinicalFindingValue> fillCurrentPatientClinicalFindingValues(
                    Patient p, List<ClinicalFindingValueType> types) {
                return profileEntries;
            }

            @Override
            public void refreshIssuableSuggestions() {
            }

            @Override
            public void updateOrGeneratePrescription() {
            }
        };
        controller.setCurrent(encounter);
        controller.setEncounterFindingValues(new ArrayList<>());

        inject(controller, "prescriptionFacade", new PrescriptionFacade() {
            @Override
            public void create(Prescription entity) {
                createdRx.add(entity);
            }
        });
        inject(controller, "clinicalFindingValueFacade", new ClinicalFindingValueFacade() {
            @Override
            public void create(ClinicalFindingValue entity) {
                createdCfv.add(entity);
            }
        });

        RecordingFacesContext faces = new RecordingFacesContext();
        faces.install();
        try {
            controller.fillMedicines(patient);
            assertEquals(2, createdCfv.size());
            assertTrue(faces.messages.isEmpty());

            controller.fillMedicines(patient);
        } finally {
            faces.uninstall();
        }

        assertEquals(2, createdRx.size());
        assertEquals(2, createdCfv.size());
        assertEquals(2, controller.getEncounterMedicines().size());
        assertEquals(1, faces.messages.size());
        assertTrue(faces.messages.get(0).contains("Test Medicine"));
    }

    @Test
    public void fillMedicinesCopiesProfileEntriesInsteadOfMovingThem() throws Exception {
        Patient patient = new Patient();
        patient.setId(1L);
        PatientEncounter encounter = new PatientEncounter();
        encounter.setId(2L);
        encounter.setPatient(patient);

        Item drug = new Item();
        drug.setId(10L);
        drug.setName("Paracetamol 500mg");

        Prescription profileRx = new Prescription();
        profileRx.setId(100L);
        profileRx.setItem(drug);
        profileRx.setDose(500.0);
        profileRx.setDuration(5.0);
        profileRx.setComment("After meals");

        ClinicalFindingValue profileEntry = new ClinicalFindingValue();
        profileEntry.setId(200L);
        profileEntry.setPatient(patient);
        profileEntry.setClinicalFindingValueType(ClinicalFindingValueType.PatientMedicine);
        profileEntry.setOrderNo(1.0);
        profileEntry.setPrescription(profileRx);

        List<Prescription> createdRx = new ArrayList<>();
        List<Prescription> editedRx = new ArrayList<>();
        List<ClinicalFindingValue> createdCfv = new ArrayList<>();
        List<ClinicalFindingValue> editedCfv = new ArrayList<>();

        PatientEncounterController controller = new PatientEncounterController() {
            @Override
            public List<ClinicalFindingValue> fillCurrentPatientClinicalFindingValues(
                    Patient p, List<ClinicalFindingValueType> types) {
                return Collections.singletonList(profileEntry);
            }

            @Override
            public void refreshIssuableSuggestions() {
            }

            @Override
            public void updateOrGeneratePrescription() {
            }
        };
        controller.setCurrent(encounter);
        controller.setEncounterFindingValues(new ArrayList<>());

        inject(controller, "prescriptionFacade", new PrescriptionFacade() {
            @Override
            public void create(Prescription entity) {
                createdRx.add(entity);
            }

            @Override
            public void edit(Prescription entity) {
                editedRx.add(entity);
            }
        });
        inject(controller, "clinicalFindingValueFacade", new ClinicalFindingValueFacade() {
            @Override
            public void create(ClinicalFindingValue entity) {
                createdCfv.add(entity);
            }

            @Override
            public void edit(ClinicalFindingValue entity) {
                editedCfv.add(entity);
            }
        });

        controller.fillMedicines(patient);

        // Original Patient Profile entry and Prescription remain untouched.
        assertEquals(ClinicalFindingValueType.PatientMedicine, profileEntry.getClinicalFindingValueType());
        assertNull(profileEntry.getEncounter());
        assertSame(patient, profileEntry.getPatient());
        assertTrue(editedRx.isEmpty());
        assertTrue(editedCfv.isEmpty());

        // Visit gets its own copied ClinicalFindingValue and Prescription.
        assertEquals(1, createdRx.size());
        assertEquals(1, createdCfv.size());
        ClinicalFindingValue visitEntry = createdCfv.get(0);
        Prescription visitRx = createdRx.get(0);
        assertNotSame(profileEntry, visitEntry);
        assertNotSame(profileRx, visitRx);
        assertEquals(ClinicalFindingValueType.VisitMedicine, visitEntry.getClinicalFindingValueType());
        assertSame(encounter, visitEntry.getEncounter());
        assertNull(visitEntry.getPatient());
        assertSame(visitRx, visitEntry.getPrescription());
        assertSame(drug, visitRx.getItem());
        assertEquals(500.0, visitRx.getDose());
        assertEquals(5.0, visitRx.getDuration());
        assertEquals("After meals", visitRx.getComment());
        assertEquals(1, controller.getEncounterMedicines().size());
        assertSame(visitEntry, controller.getEncounterMedicines().get(0));
    }
}
