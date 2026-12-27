package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.HistoryType;
import com.divudi.core.data.dto.PatientDepositHistoryDto;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientDeposit;
import com.divudi.core.entity.PatientDepositHistory;
import com.divudi.core.facade.PatientDepositFacade;
import com.divudi.core.facade.PatientDepositHistoryFacade;
import com.divudi.core.facade.PatientFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Deposit balance writes use the locked stored balance, not the page copy (#26643);
 * a lookup takes the lowest id; a row with no bill shows its history type.
 */
class PatientDepositServiceLockedBalanceTest {

    private PatientDeposit stored;
    private final List<String> queries = new ArrayList<>();

    private PatientDepositService service() throws Exception {
        PatientDepositService s = new PatientDepositService() {
            @Override
            PatientDepositHistory writeHistoryRow(HistoryType ht, PatientDeposit pd, com.divudi.core.entity.Bill b,
                    com.divudi.core.entity.WebUser creater, com.divudi.core.entity.Department department,
                    com.divudi.core.entity.Institution institution, Double before, Double after, Double value) {
                return new PatientDepositHistory();
            }
        };
        set(s, "patientDepositFacade", new PatientDepositFacade() {
            @Override
            public PatientDeposit findWithLock(Object id) {
                return stored;
            }

            @Override
            public void edit(PatientDeposit pd) {
            }

            @Override
            public PatientDeposit findFirstByJpql(String jpql, Map<String, Object> m) {
                queries.add(jpql);
                return stored;
            }
        });
        set(s, "patientDepositHistoryFacade", new PatientDepositHistoryFacade());
        set(s, "patientFacade", new PatientFacade() {
            @Override
            public Patient find(Object id) {
                return new Patient();
            }

            @Override
            public void edit(Patient p) {
            }
        });
        set(s, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return false;
            }
        });
        return s;
    }

    private static void set(Object o, String field, Object v) throws Exception {
        Field f = o.getClass().getSuperclass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(o, v);
    }

    private static PatientDeposit deposit(double balance) {
        PatientDeposit d = new PatientDeposit();
        d.setId(7L);
        d.setBalance(balance);
        return d;
    }

    @Test
    void aStalePageCopyDoesNotOverwriteTheStoredBalanceOnAReceipt() throws Exception {
        stored = deposit(800.0);
        PatientDeposit page = deposit(300.0);
        double[] ba = new double[2];

        service().applyToStoredBalance(page, 100.0, ba);

        assertEquals(900.0, stored.getBalance(), 0.001);
        assertEquals(900.0, page.getBalance(), 0.001);
        assertEquals(800.0, ba[0], 0.001);
        assertEquals(900.0, ba[1], 0.001);
    }

    @Test
    void aStalePageCopyDoesNotOverwriteTheStoredBalanceOnARefund() throws Exception {
        stored = deposit(800.0);
        PatientDeposit page = deposit(300.0);

        service().applyToStoredBalance(page, -100.0, new double[2]);

        assertEquals(700.0, stored.getBalance(), 0.001);
        assertEquals(700.0, page.getBalance(), 0.001);
    }

    @Test
    void aStalePageCopyDoesNotOverwriteTheStoredBalanceOnAUtilization() throws Exception {
        stored = deposit(800.0);
        PatientDeposit page = deposit(300.0);

        service().handleUtilization(new BilledBill(), page, 50.0);

        assertEquals(750.0, stored.getBalance(), 0.001);
        assertEquals(750.0, page.getBalance(), 0.001);
    }

    @Test
    void theLookupTakesTheLowestId() throws Exception {
        stored = deposit(1.0);
        Patient p = new Patient();
        p.setId(1L);

        service().getDepositOfThePatient(p, new com.divudi.core.entity.Department());

        assertEquals(1, queries.size());
        assertTrue(queries.get(0).endsWith("order by pd.id"), queries.get(0));
    }

    @Test
    void aRowWithNoBillShowsTheHistoryTypeAsWords() {
        PatientDepositHistoryDto dto = new PatientDepositHistoryDto(1L, new Date(), 5.0,
                HistoryType.PatientDepositTransfer, null, null, null);
        assertNull(dto.getBillTypeAtomicLabel());
        dto.fillTypeLabelFromHistoryType();
        assertEquals("Patient Deposit Transfer", dto.getBillTypeAtomicLabel());
    }

    @Test
    void aRowWithABillKeepsItsBillTypeLabel() {
        PatientDepositHistoryDto dto = new PatientDepositHistoryDto(1L, new Date(), 5.0,
                HistoryType.PatientDeposit, "Cash", BillTypeAtomic.PATIENT_DEPOSIT, "D1");
        String label = dto.getBillTypeAtomicLabel();
        dto.fillTypeLabelFromHistoryType();
        assertEquals(label, dto.getBillTypeAtomicLabel());
    }

    @Test
    void aTransferHistoryKeepsTheStoredNullInstitutionOfTheDeposit() throws Exception {
        PatientDeposit d = deposit(10.0);
        d.setPatient(new Patient());
        com.divudi.core.entity.Department dep = new com.divudi.core.entity.Department();
        dep.setInstitution(new com.divudi.core.entity.Institution());
        d.setDepartment(dep);
        d.setInstitution(null);
        PatientDepositService s = new PatientDepositService() {
            @Override
            PatientDepositHistory buildHistoryRow(HistoryType ht, PatientDeposit pd, com.divudi.core.entity.Bill b,
                    com.divudi.core.entity.WebUser creater, com.divudi.core.entity.Department department,
                    com.divudi.core.entity.Institution institution, Double before, Double after, Double value) {
                PatientDepositHistory h = new PatientDepositHistory();
                h.setDepartment(department);
                h.setInstitution(institution);
                return h;
            }
        };
        PatientDepositHistory h = s.buildTransferHistory(d, null, 1.0, 2.0, 1.0);
        assertNull(h.getInstitution());
        assertEquals(dep, h.getDepartment());
    }
}
