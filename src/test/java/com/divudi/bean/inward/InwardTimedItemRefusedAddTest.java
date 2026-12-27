package com.divudi.bean.inward;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.inward.EncounterComponent;
import java.lang.reflect.Field;
import java.util.Date;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * A timed service add refused by the save-time admission check (a final bill
 * saved after the page check) leaves no pending component and keeps the input
 * for a retry (#26407 slice A).
 */
public class InwardTimedItemRefusedAddTest {

    /** Passes the first (page-level) check and refuses the second (save-time) one. */
    private static class RefuseSecondCheckBean extends InwardBeanController {
        int calls;

        @Override
        public boolean refuseChargesOnLatestState(PatientEncounter encounter) {
            return ++calls > 1;
        }

        @Override
        public PatientEncounter reloadAdmission(PatientEncounter encounter) {
            return encounter;
        }
    }

    @Test
    void refusedAddLeavesNoPendingComponentAndKeepsInput() throws Exception {
        InwardTimedItemController c = new InwardTimedItemController();
        c.setInwardBean(new RefuseSecondCheckBean());
        Field f = InwardTimedItemController.class.getDeclaredField("surgeryBillController");
        f.setAccessible(true);
        f.set(c, new SurgeryBillController() {
            @Override
            public boolean isSurgeryLockedForAdditions(Bill surgery) {
                return false;
            }
        });
        Bill batch = new BilledBill();
        batch.setPatientEncounter(new Admission());
        PatientEncounter procedure = new PatientEncounter();
        procedure.setItem(new Item());
        batch.setProcedure(procedure);
        c.setBatchBill(batch);

        EncounterComponent input = c.getTimedEncounterComponent();
        input.getBillFee().getPatientItem().setItem(new Item());
        input.getBillFee().getPatientItem().setFromTime(new Date());

        c.addTimedService();

        assertEquals(0, c.getTimedEncounterComponents().size());
        assertSame(input, c.getTimedEncounterComponent());
    }
}
