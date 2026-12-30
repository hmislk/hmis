package com.divudi.bean.clinical;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.SessionController;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for #27420: removing a medicine from an EMR visit must
 * regenerate the visit prescription text just like adding a medicine does.
 */
public class PatientEncounterRemoveMedicineRxTest {

    @Test
    public void removeEncounterMedicineRegeneratesPrescription() throws Exception {
        PatientEncounter encounter = new PatientEncounter();
        encounter.setId(1L);

        ClinicalFindingValue med = new ClinicalFindingValue();
        med.setId(10L);

        AtomicInteger regenerateCalls = new AtomicInteger();

        PatientEncounterController controller = new PatientEncounterController() {
            @Override
            public List<ClinicalFindingValue> fillEncounterMedicines(PatientEncounter enc) {
                return Collections.emptyList();
            }

            @Override
            public void refreshIssuableSuggestions() {
            }

            @Override
            void updateOrGeneratePrescription() {
                regenerateCalls.incrementAndGet();
            }
        };
        controller.setCurrent(encounter);
        controller.setRemovingCfv(med);

        Field fFacade = PatientEncounterController.class.getDeclaredField("clinicalFindingValueFacade");
        fFacade.setAccessible(true);
        fFacade.set(controller, new ClinicalFindingValueFacade() {
            @Override
            public void edit(ClinicalFindingValue entity) {
            }

            @Override
            public List<ClinicalFindingValue> findByJpql(String jpql, Map<String, Object> parameters) {
                return Collections.emptyList();
            }
        });
        controller.setEncounterFindingValues(new ArrayList<>(Collections.singletonList(med)));

        Department dept = new Department();
        dept.setId(2L);
        WebUser user = new WebUser();
        user.setId(3L);
        Field fSc = PatientEncounterController.class.getDeclaredField("sessionController");
        fSc.setAccessible(true);
        fSc.set(controller, new SessionController() {
            @Override
            public Department getDepartment() {
                return dept;
            }

            @Override
            public WebUser getLoggedUser() {
                return user;
            }
        });

        Field fEnc = PatientEncounterController.class.getDeclaredField("ejbFacade");
        fEnc.setAccessible(true);
        fEnc.set(controller, new PatientEncounterFacade() {
            @Override
            public void edit(PatientEncounter entity) {
            }
        });

        RecordingFacesContext fc = new RecordingFacesContext() {
            {
                setCurrentInstance(this);
            }

            @Override
            public void release() {
                setCurrentInstance(null);
            }
        };
        try {
            controller.removeEncounterMedicine();
        } finally {
            fc.release();
        }

        assertTrue(med.isRetired());
        assertEquals(1, regenerateCalls.get());
    }
}
