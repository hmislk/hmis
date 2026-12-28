package com.divudi.bean.inward;

import com.divudi.core.entity.PatientEncounter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A charge rebuild that started on one admission must not publish or save
 * after the session bean moved to another admission (#27115).
 */
class BhtSummeryControllerEncounterGuardTest {

    private static PatientEncounter encounter(Long id) {
        PatientEncounter pe = new PatientEncounter();
        pe.setId(id);
        return pe;
    }

    @Test
    void sameAdmissionKeepsThePublish() {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(1L));
        assertTrue(c.isStillOnEncounter(1L, "test"));
    }

    @Test
    void otherAdmissionSkipsThePublish() {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(2L));
        assertFalse(c.isStillOnEncounter(1L, "test"));
    }

    @Test
    void clearedBeanSkipsThePublish() {
        BhtSummeryController c = new BhtSummeryController();
        assertFalse(c.isStillOnEncounter(1L, "test"));
    }
}
