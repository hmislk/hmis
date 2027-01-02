package com.divudi.bean.common;

import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.ejb.BillNumberGenerator;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/** The cancel bill of a deposit and its running balance. */
class PatientDepositCancelBillTest {

    private PatientControllerRetiredPatientTest.TestFacesContext faces;
    private final List<Bill> writtenBills = new ArrayList<>();
    private int writtenItems;
    private final Patients patients = new Patients();

    private static class Patients extends PatientControllerRetiredPatientTest.FakePatientFacade {

        private Patient stored;
        private final List<Patient> edited = new ArrayList<>();

        @Override
        public Patient findWithoutCache(Object id) {
            return stored != null && stored.getId().equals(id) ? stored : null;
        }

        @Override
        public void edit(Patient entity) {
            edited.add(entity);
        }
    }

    @BeforeEach
    void setUp() {
        faces = new PatientControllerRetiredPatientTest.TestFacesContext();
    }

    @AfterEach
    void tearDown() {
        faces.release();
    }

    private static void set(PatientController bean, String name, Object value) {
        try {
            Field field = PatientController.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(bean, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Patient patient(Long id) {
        Patient p = new Patient();
        p.setId(id);
        p.setRunningBalance(500.0);
        return p;
    }

    private PatientController controller(Patient selected, Bill bill) {
        PatientController c = new PatientController();
        c.setEjbFacade(patients);
        set(c, "current", selected);
        set(c, "bill", bill);
        set(c, "billFacade", new BillFacade() {
            @Override
            public void create(Bill entity) {
                writtenBills.add(entity);
            }

            @Override
            public void edit(Bill entity) {
                writtenBills.add(entity);
            }
        });
        set(c, "billItemFacade", new BillItemFacade() {
            @Override
            public void create(BillItem entity) {
                writtenItems++;
            }
        });
        BillNumberGenerator numbers = new BillNumberGenerator() {
            @Override
            public String institutionBillNumberGenerator(Institution ins, BillType billType,
                    BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
                return "1";
            }

            @Override
            public String departmentBillNumberGenerator(Department dep, Department toDept, BillType billType,
                    BillClassType billClassType) {
                return "1";
            }
        };
        set(c, "billNumberBean", numbers);
        set(c, "billNumberGenerator", numbers);
        set(c, "sessionController", new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return new WebUser();
            }

            @Override
            public Department getDepartment() {
                return new Department();
            }

            @Override
            public Institution getInstitution() {
                return new Institution();
            }
        });
        return c;
    }

    @Test
    void cancelBillSettles() {
        Patient ofBill = patient(1L);
        Patient selected = patient(2L);
        patients.stored = patient(1L);
        Bill bill = new Bill();
        bill.setPatient(ofBill);
        bill.setNetTotal(100.0);
        PatientController c = controller(selected, bill);
        c.setCancelBill(new Bill());

        assertEquals(0, c.settlePatientDepositReceiveCancelNew());

        assertSame(ofBill, c.getCancelBill().getPatient());
        assertEquals(1, patients.edited.size());
        assertSame(patients.stored, patients.edited.get(0));
        assertEquals(400.0, ofBill.getRunningBalance());
    }

    @Test
    void billWithoutAPatientWritesNothing() {
        for (Bill bill : new Bill[]{new Bill(), null}) {
            PatientController c = controller(patient(2L), bill);

            assertEquals(1, c.settlePatientDepositReceiveCancelNew());

            assertNull(c.getCancelBill());
            assertEquals(0, writtenBills.size());
            assertEquals(0, writtenItems);
            assertEquals(0, patients.edited.size());
        }
    }
}
