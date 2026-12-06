package com.divudi.bean.report;

import com.divudi.core.data.HistoryType;
import com.divudi.core.data.dto.PatientDepositHistoryDto;
import java.util.Date;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The deposit history reports keep rows with no bill (patient merge transfers) (#26643).
 */
class DepositHistoryReportJpqlTest {

    private static void check(String jpql) {
        assertTrue(jpql.contains("LEFT JOIN pdh.bill b "), jpql);
        assertFalse(jpql.contains("pdh.bill."), jpql);
        for (String bad : new String[]{"pdh.institution.", "pdh.department.", "pdh.creater.", "pdh.patientDeposit.", "pdh.bill."}) {
            assertFalse(jpql.contains(bad), bad + " in " + jpql);
        }
        for (String alias : new String[]{"LEFT JOIN pdh.institution i ", "LEFT JOIN pdh.department d ", "LEFT JOIN pdh.creater u ",
            "LEFT JOIN pdh.patientDeposit pdp ", "LEFT JOIN pdp.patient pt ", "LEFT JOIN pt.person prs "}) {
            assertTrue(jpql.contains(alias), alias);
        }
        assertTrue(jpql.contains("COALESCE(b.cancelled, false)"), jpql);
        assertTrue(jpql.contains("COALESCE(b.refunded, false)"), jpql);
    }

    @Test
    void theAllPatientsReportLeftJoinsTheBill() {
        check(PatientDepositHistoryReportController.historySelectJpql().toString());
    }

    @Test
    void thePatientSpecificReportLeftJoinsTheBill() {
        check(PatientSpecificDepositHistoryReportController.historySelectJpql().toString());
    }

    @Test
    void aRowWithNoBillHasFalseStatusAndTheHistoryTypeAsLabel() {
        PatientDepositHistoryDto dto = new PatientDepositHistoryDto(1L, null, null, null, new Date(),
                HistoryType.PatientDepositTransfer, 2L, "n", "p", 0.0, 5.0, 5.0, 3L, "d", null, null, 4L, "i",
                5.0, 5.0, 5.0, 5.0, 5.0, 5.0, 5.0, (Object) null, (Object) null, "u", "note");
        assertFalse(dto.isCancelled());
        assertFalse(dto.isRefunded());
        assertEquals("Patient Deposit Transfer", dto.getBillTypeAtomicLabel());
        assertEquals("note", dto.getComment());
    }
}
