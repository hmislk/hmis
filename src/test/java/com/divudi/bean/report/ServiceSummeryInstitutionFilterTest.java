package com.divudi.bean.report;

import com.divudi.core.data.BillType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ensures Service Summary count and list queries filter by the same
 * institution field ({@code bi.bill.institution}) across all payment modes (#26230).
 */
public class ServiceSummeryInstitutionFilterTest {

    private static void assertUsesBillInstitutionOnly(String jpql) {
        assertTrue(jpql.contains("bi.bill.institution=:ins"), () -> "Expected bi.bill.institution=:ins in: " + jpql);
        assertFalse(jpql.contains("bi.bill.toInstitution"), () -> "Unexpected bi.bill.toInstitution in: " + jpql);
    }

    @Test
    public void opdNonCreditCountAndListBothFilterByBillInstitution() {
        assertUsesBillInstitutionOnly(ServiceSummery.serviceSummaryCountQuery(BillType.OpdBill, false, false));
        assertUsesBillInstitutionOnly(ServiceSummery.serviceSummaryListQuery(BillType.OpdBill, false, false, false));
        assertUsesBillInstitutionOnly(ServiceSummery.serviceSummaryListQuery(BillType.OpdBill, false, false, true));
    }

    @Test
    public void opdCreditAndInwardCountAndListBothFilterByBillInstitution() {
        assertUsesBillInstitutionOnly(ServiceSummery.serviceSummaryCountQuery(BillType.OpdBill, true, false));
        assertUsesBillInstitutionOnly(ServiceSummery.serviceSummaryListQuery(BillType.OpdBill, true, false, false));
        assertUsesBillInstitutionOnly(ServiceSummery.serviceSummaryCountQuery(BillType.InwardBill, false, false));
        assertUsesBillInstitutionOnly(ServiceSummery.serviceSummaryListQuery(BillType.InwardBill, false, false, false));
        assertUsesBillInstitutionOnly(ServiceSummery.serviceSummaryCountQuery(BillType.InwardBill, false, true));
        assertUsesBillInstitutionOnly(ServiceSummery.serviceSummaryListQuery(BillType.InwardBill, false, true, false));
    }

    @Test
    public void multiplePaymentCountSqlKeepsBillInstitutionAndReplacesMethodFilter() {
        String multipleSql = ServiceSummery.multiplePaymentCountSql(false);
        assertUsesBillInstitutionOnly(multipleSql);
        assertTrue(multipleSql.contains("bi.bill.paymentMethod = :pmMultiple"));
        assertTrue(multipleSql.contains("select bi.bill.id, count(bi)"));
        assertTrue(multipleSql.contains("group by bi.bill.id"));
    }
}
