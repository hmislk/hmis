package com.divudi.bean.inward;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.inward.EncounterComponent;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.PatientEncounter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * When the admission-state check refuses the save (a final bill was saved after
 * the page check), the checked save returns false and keeps the pending fees, so
 * the caller does not clear them or show a success message (#26407 slice A).
 */
public class InwardProfessionalBillSaveRefusalTest {

    private static class RefusingInwardBean extends InwardBeanController {
        @Override
        public boolean refuseChargesOnLatestState(PatientEncounter encounter) {
            return true;
        }

        @Override
        public PatientEncounter reloadAdmission(PatientEncounter encounter) {
            return encounter;
        }
    }

    @Test
    void checkedSaveReturnsFalseAndKeepsFeesWhenRefused() {
        InwardProfessionalBillController c = new InwardProfessionalBillController();
        c.setInwardBean(new RefusingInwardBean());
        Bill batch = new BilledBill();
        batch.setPatientEncounter(new Admission());
        PatientEncounter procedure = new PatientEncounter();
        procedure.setItem(new Item());
        batch.setProcedure(procedure);
        c.setBatchBill(batch);
        c.getProEncounterComponents().add(new EncounterComponent());

        assertFalse(c.saveSurgeryProfessionalChecked());
        assertEquals(1, c.getProEncounterComponents().size());
    }

    @Test
    void saveCheckedReturnsFalseWhenRefused() {
        InwardProfessionalBillController c = new InwardProfessionalBillController();
        c.setInwardBean(new RefusingInwardBean());
        Bill current = new BilledBill();
        current.setPatientEncounter(new Admission());
        c.setCurrent(current);

        assertFalse(c.saveChecked());
    }
}
