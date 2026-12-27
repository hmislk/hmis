package com.divudi.service.pharmacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.dto.TransferIssueItemRowDto;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;
import javax.persistence.EntityManager;
import javax.persistence.Query;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Remaining-quantity rules of the native Transfer Issue page (#26371).
 * All numbers are synthetic.
 */
class TransferIssueNativeSqlServiceRemainingTest {

    @Test
    void nothingIssuedLeavesFullRequestedQty() {
        assertEquals(10.0, TransferIssueNativeSqlService.computeRemainingQty(10.0, 0.0), 1e-9);
    }

    @Test
    void partialIssuesSumCorrectly() {
        // 4 issued, then 3 issued: net issued 7 of 10
        assertEquals(3.0, TransferIssueNativeSqlService.computeRemainingQty(10.0, 4.0 + 3.0), 1e-9);
    }

    @Test
    void lockOrderIsAscendingAndDistinct() {
        java.util.List<com.divudi.core.data.dto.TransferIssueItemRowDto> rows = new java.util.ArrayList<>();
        for (long id : new long[]{30L, 10L, 20L, 10L}) {
            com.divudi.core.data.dto.TransferIssueItemRowDto r = new com.divudi.core.data.dto.TransferIssueItemRowDto();
            r.setRequestedBillItemId(id);
            rows.add(r);
        }
        assertEquals(java.util.Arrays.asList(10L, 20L, 30L),
                TransferIssueNativeSqlService.sortedRequestItemIds(rows));
    }

    @Test
    void deadlockAndLockWaitAreLockConflicts() {
        assertTrue(TransferIssueNativeSqlService.isLockConflict(
                new RuntimeException("wrapped", new java.sql.SQLException("x", "40001", 1213))));
        assertTrue(TransferIssueNativeSqlService.isLockConflict(
                new RuntimeException(new java.sql.SQLException("x", "HY000", 1205))));
        assertFalse(TransferIssueNativeSqlService.isLockConflict(new RuntimeException("other")));
    }

    @Test
    void remainingIsNeverNegative() {
        assertEquals(0.0, TransferIssueNativeSqlService.computeRemainingQty(10.0, 12.0), 1e-9);
    }

    @Test
    void overIssueIsDetectedWithTolerance() {
        assertFalse(TransferIssueNativeSqlService.isOverIssued(10.0, 10.0));
        assertFalse(TransferIssueNativeSqlService.isOverIssued(10.0, 10.0005));
        assertTrue(TransferIssueNativeSqlService.isOverIssued(10.0, 10.5));
    }

    @Test
    void sqlFlagTrueHandlesDriverRepresentations() {
        assertTrue(TransferIssueNativeSqlService.isSqlFlagTrue(Boolean.TRUE));
        assertTrue(TransferIssueNativeSqlService.isSqlFlagTrue(1));
        assertTrue(TransferIssueNativeSqlService.isSqlFlagTrue(1L));
        assertFalse(TransferIssueNativeSqlService.isSqlFlagTrue(0));
        assertFalse(TransferIssueNativeSqlService.isSqlFlagTrue(Boolean.FALSE));
        assertFalse(TransferIssueNativeSqlService.isSqlFlagTrue(null));
    }

    @Test
    void settleRejectsCancelledRequestBeforePersistingOrMovingStock() throws Exception {
        AtomicInteger persistCalls = new AtomicInteger();
        Query cancelQuery = (Query) Proxy.newProxyInstance(
                Query.class.getClassLoader(),
                new Class<?>[]{Query.class},
                (proxy, method, args) -> {
                    if ("setParameter".equals(method.getName())) {
                        return proxy;
                    }
                    if ("getResultList".equals(method.getName())) {
                        return Collections.singletonList(new Object[]{1, 10L});
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        EntityManager em = (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[]{EntityManager.class},
                (proxy, method, args) -> {
                    if ("createNativeQuery".equals(method.getName())) {
                        return cancelQuery;
                    }
                    if ("persist".equals(method.getName()) || "merge".equals(method.getName())) {
                        persistCalls.incrementAndGet();
                    }
                    throw new UnsupportedOperationException(method.getName());
                });

        TransferIssueNativeSqlService service = new TransferIssueNativeSqlService();
        Field emField = TransferIssueNativeSqlService.class.getDeclaredField("em");
        emField.setAccessible(true);
        emField.set(service, em);
        Field tBillField = TransferIssueNativeSqlService.class.getDeclaredField("tBill");
        tBillField.setAccessible(true);
        tBillField.set(service, "bill");

        Bill req = new BilledBill();
        req.setId(20L);
        BilledBill issue = new BilledBill();
        issue.setBackwardReferenceBill(req);

        TransferIssueItemRowDto row = new TransferIssueItemRowDto();
        row.setDeptStockId(5L);
        row.setIssuingQty(BigDecimal.ONE);

        TransferIssueConflictException ex = assertThrows(
                TransferIssueConflictException.class,
                () -> service.settle(issue, Collections.singletonList(row), 1L, 1L, null));
        assertTrue(ex.getMessage().contains("cancelled"));
        assertEquals(0, persistCalls.get());
    }
}
