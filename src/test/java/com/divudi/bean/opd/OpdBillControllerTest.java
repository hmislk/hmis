package com.divudi.bean.opd;

import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Patient;
import com.divudi.core.facade.PatientFacade;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpdBillControllerTest {

    @Test
    void isPersistedBillItem_returnsFalse_whenNull() {
        assertFalse(OpdBillController.isPersistedBillItem(null));
    }

    @Test
    void isPersistedBillItem_returnsFalse_whenIdIsNull() {
        assertFalse(OpdBillController.isPersistedBillItem(new BillItem()));
    }

    @Test
    void isPersistedBillItem_returnsTrue_whenIdIsSet() {
        BillItem bi = new BillItem();
        bi.setId(1L);
        assertTrue(OpdBillController.isPersistedBillItem(bi));
    }

    private static class FakePatientFacade extends PatientFacade {
        long answer;
        int calls;
        boolean fail;

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            calls++;
            if (fail) {
                throw new IllegalStateException("query failed");
            }
            return answer;
        }
    }

    @Test
    void isPatientRetiredInDb_returnsFalse_withoutQuery_whenPatientIsNullOrNew() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertFalse(OpdBillController.isPatientRetiredInDb(f, null));
        assertFalse(OpdBillController.isPatientRetiredInDb(f, new Patient()));
        org.junit.jupiter.api.Assertions.assertEquals(0, f.calls);
    }

    @Test
    void isPatientRetiredInDb_returnsTrue_whenDatabaseHoldsRetiredPatient() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        Patient p = new Patient();
        p.setId(5L);
        p.setRetired(false); // stale session copy
        assertTrue(OpdBillController.isPatientRetiredInDb(f, p));
    }

    @Test
    void isPatientRetiredInDb_returnsFalse_whenDatabasePatientIsActive() {
        FakePatientFacade f = new FakePatientFacade();
        Patient p = new Patient();
        p.setId(5L);
        assertFalse(OpdBillController.isPatientRetiredInDb(f, p));
    }

    @Test
    void isPatientRetiredInDb_propagatesQueryFailure() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        Patient p = new Patient();
        p.setId(5L);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> OpdBillController.isPatientRetiredInDb(f, p));
    }

    private static OpdBillController controllerWith(FakePatientFacade f) {
        OpdBillController c = new OpdBillController();
        c.setPatientFacade(f);
        Patient p = new Patient();
        p.setId(5L);
        c.setPatient(p);
        return c;
    }

    @Test
    void savePatient_returnsFalse_andWritesNothing_whenDatabaseSaysRetired() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertFalse(controllerWith(f).savePatient());
        org.junit.jupiter.api.Assertions.assertEquals(1, f.calls);
    }

    @Test
    void savePatient_returnsFalse_whenTheCheckQueryFails() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        assertFalse(controllerWith(f).savePatient());
    }
}
