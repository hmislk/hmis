package com.divudi.bean.inward;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.util.InterimBillDiscount;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Saving or settling the interim discount uses the payments and the saved comment as they are
 * in the database now, not the copy this page loaded (#26526).
 */
class BhtSummeryControllerInterimDiscountFreshnessTest {

    private static class OptionOn extends ConfigOptionApplicationController {
        @Override
        public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
            return InterimBillDiscount.OPTION_KEY.equals(key);
        }
    }

    private static class SavedRow extends PatientEncounterFacade {
        Double amount;
        String comment;

        @Override
        public List<Object[]> findObjectArrayByJpql(String jpql, Map<String, Object> parameters, javax.persistence.TemporalType tt) {
            List<Object[]> rows = new ArrayList<>();
            rows.add(new Object[]{amount, comment});
            return rows;
        }
    }

    private static class MutablePaid extends InwardBeanController {
        double byPatient;
        double byCompany;

        @Override
        public double getPaidByPatientValue(PatientEncounter pe) {
            return byPatient;
        }

        @Override
        public double getPaidByCompanyValue(PatientEncounter pe) {
            return byCompany;
        }
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = BhtSummeryController.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static BhtSummeryController controller(SavedRow facade, MutablePaid bean) throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        PatientEncounter pe = new PatientEncounter();
        pe.setId(1L);
        set(c, "patientEncounter", pe);
        set(c, "configOptionApplicationController", new OptionOn());
        set(c, "patientEncounterFacade", facade);
        set(c, "inwardBean", bean);
        return c;
    }

    @Test
    void changedCommentWithSameAmountIsDetected() throws Exception {
        SavedRow facade = new SavedRow();
        facade.amount = 100.0;
        facade.comment = "A";
        BhtSummeryController c = controller(facade, new MutablePaid());
        set(c, "interimDiscountAtOpen", 100.0);
        set(c, "interimDiscountCommentAtOpen", "A");
        assertFalse(c.interimDiscountChangedElsewhere());
        facade.comment = "B";
        assertTrue(c.interimDiscountChangedElsewhere());
    }

    @Test
    void changedAmountIsStillDetected() throws Exception {
        SavedRow facade = new SavedRow();
        facade.amount = 150.0;
        facade.comment = "A";
        BhtSummeryController c = controller(facade, new MutablePaid());
        set(c, "interimDiscountAtOpen", 100.0);
        set(c, "interimDiscountCommentAtOpen", "A");
        assertTrue(c.interimDiscountChangedElsewhere());
    }

    @Test
    void paidIsReloadedFromPayments() throws Exception {
        MutablePaid bean = new MutablePaid();
        BhtSummeryController c = controller(new SavedRow(), bean);
        set(c, "paid", 0.0);
        bean.byPatient = 60.0;
        bean.byCompany = 40.0;
        c.refreshPaidFromDatabase();
        assertEquals(100.0, c.getPaid(), 0.001);
    }
}
