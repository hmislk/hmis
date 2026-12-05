package com.divudi.bean.store;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for {@link StoreBillSearch#markAsUnChecked()} (#26303).
 */
public class StoreBillSearchUnCheckTest {

    private static class TestStoreBillSearch extends StoreBillSearch {

        int reports = 0;

        @Override
        void reportUnChecked() {
            reports++;
        }
    }

    private static class StubBillFacade extends BillFacade {

        Bill stored;
        final List<Bill> edited = new ArrayList<>();

        @Override
        public Bill findWithoutCache(Object id) {
            return stored;
        }

        @Override
        public void edit(Bill entity) {
            edited.add(entity);
        }
    }

    private static class StubEncounterFacade extends PatientEncounterFacade {

        PatientEncounter stored;

        @Override
        public PatientEncounter findWithoutCache(Object id) {
            return stored;
        }
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = StoreBillSearch.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static PatientEncounter encounter(boolean finalized) {
        PatientEncounter e = new PatientEncounter();
        e.setId(7L);
        e.setPaymentFinalized(finalized);
        return e;
    }

    private static Bill checkedBill(PatientEncounter encounter) {
        Bill b = new RefundBill();
        b.setId(100L);
        b.setPatientEncounter(encounter);
        b.setCheckeAt(new Date());
        b.setCheckedBy(new WebUser());
        return b;
    }

    private static TestStoreBillSearch harness(StubBillFacade bills, StubEncounterFacade encounters, Bill sessionBill) throws Exception {
        TestStoreBillSearch search = new TestStoreBillSearch();
        setField(search, "billFacade", bills);
        setField(search, "patientEncounterFacade", encounters);
        setField(search, "bill", sessionBill);
        return search;
    }

    @Test
    public void clearsTheCheckOnTheFreshlyLoadedBill() throws Exception {
        StubBillFacade bills = new StubBillFacade();
        StubEncounterFacade encounters = new StubEncounterFacade();
        encounters.stored = encounter(false);
        Bill sessionBill = checkedBill(encounters.stored);
        bills.stored = checkedBill(encounters.stored);

        TestStoreBillSearch search = harness(bills, encounters, sessionBill);
        search.markAsUnChecked();

        assertEquals(1, bills.edited.size());
        assertSame(bills.stored, bills.edited.get(0));
        assertSame(bills.stored, search.bill);
        assertNull(bills.stored.getCheckeAt());
        assertNull(bills.stored.getCheckedBy());
        assertNotNull(sessionBill.getCheckeAt());
        assertEquals(1, search.reports);
    }

    @Test
    public void doesNothingWhenTheStoredEncounterIsFinalized() throws Exception {
        StubBillFacade bills = new StubBillFacade();
        StubEncounterFacade encounters = new StubEncounterFacade();
        encounters.stored = encounter(true);
        Bill sessionBill = checkedBill(encounter(false));
        bills.stored = checkedBill(encounter(false));

        TestStoreBillSearch search = harness(bills, encounters, sessionBill);
        search.markAsUnChecked();

        assertTrue(bills.edited.isEmpty());
        assertNotNull(bills.stored.getCheckeAt());
        assertEquals(0, search.reports);
    }

    @Test
    public void doesNothingWithoutABillOrAnEncounter() throws Exception {
        StubBillFacade bills = new StubBillFacade();
        StubEncounterFacade encounters = new StubEncounterFacade();

        harness(bills, encounters, null).markAsUnChecked();

        bills.stored = checkedBill(null);
        harness(bills, encounters, checkedBill(null)).markAsUnChecked();

        assertTrue(bills.edited.isEmpty());
    }
}
