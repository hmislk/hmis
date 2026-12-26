package com.divudi.service.pharmacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.dto.TransferReceiveItemRowDto;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.persistence.EntityManager;
import javax.persistence.Query;
import org.junit.jupiter.api.Test;

/**
 * SQL of the native Transfer Receive: the line keeps the porter stock,
 * cancelled receives are not counted as received, and a cancelled issue cannot
 * be received. All numbers are synthetic.
 */
class TransferReceiveNativeSqlServiceCancelTest {

    private final List<String> sqls = new ArrayList<>();
    private final Map<String, Map<Object, Object>> parameters = new HashMap<>();
    private int issueCancelledOrRetired = 0;
    private boolean activeReceive = false;
    private int persisted = 0;
    private int queriesBeforePersist = 0;

    private Query query(String sql) {
        return (Query) Proxy.newProxyInstance(Query.class.getClassLoader(), new Class<?>[]{Query.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "setParameter":
                            parameters.computeIfAbsent(sql, k -> new HashMap<>()).put(args[0], args[1]);
                            return proxy;
                        case "getResultList":
                            if (sql.startsWith("SELECT CASE WHEN")) {
                                return Collections.singletonList(issueCancelledOrRetired);
                            }
                            return activeReceive && sql.startsWith("SELECT ID FROM bill")
                                    ? Collections.singletonList(30L) : Collections.emptyList();
                        case "getSingleResult":
                            return sql.startsWith("SELECT LAST_INSERT_ID") ? (Object) 1L : new Object[]{10.0, 0.0};
                        case "executeUpdate":
                            // the stock deduction "fails", which ends settle() after the inserts
                            return sql.startsWith("INSERT") ? 1 : 0;
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
    }

    private TransferReceiveNativeSqlService service() throws Exception {
        EntityManager em = (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(), new Class<?>[]{EntityManager.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "createNativeQuery":
                            sqls.add((String) args[0]);
                            return query((String) args[0]);
                        case "persist":
                            ((Bill) args[0]).setId(100L);
                            persisted++;
                            queriesBeforePersist = sqls.size();
                            return null;
                        case "flush":
                            return null;
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
        TransferReceiveNativeSqlService service = new TransferReceiveNativeSqlService();
        set(service, "em", em);
        set(service, "tBill", "bill");
        set(service, "tBillItem", "billitem");
        set(service, "tPharmBillItem", "pharmaceuticalbillitem");
        set(service, "tItemBatch", "itembatch");
        set(service, "tItem", "item");
        set(service, "tStock", "stock");
        return service;
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field f = TransferReceiveNativeSqlService.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    void receiveLineIsSavedWithThePorterStock() throws Exception {
        TransferReceiveItemRowDto row = new TransferReceiveItemRowDto();
        row.setItemId(1L);
        row.setItemBatchId(2L);
        row.setStaffStockId(77L);
        row.setUnitsPerPack(1.0);
        row.setReceivingQty(BigDecimal.ONE);

        TransferReceiveNativeSqlService service = service();
        assertThrows(RuntimeException.class,
                () -> service.settle(receiveOfIssue(), Collections.singletonList(row), 1L, 1L));

        String insert = sqls.stream()
                .filter(s -> s.startsWith("INSERT INTO pharmaceuticalbillitem"))
                .findFirst().orElseThrow(AssertionError::new);
        assertTrue(insert.contains("doe, staffStock_ID)"));
        assertEquals(77L, parameters.get(insert).get(11));
    }

    private static BilledBill receiveOfIssue() {
        BilledBill issue = new BilledBill();
        issue.setId(5L);
        BilledBill receive = new BilledBill();
        receive.setBackwardReferenceBill(issue);
        return receive;
    }

    private static TransferReceiveItemRowDto oneUnit() {
        TransferReceiveItemRowDto row = new TransferReceiveItemRowDto();
        row.setItemId(1L);
        row.setItemBatchId(2L);
        row.setStaffStockId(77L);
        row.setUnitsPerPack(1.0);
        row.setReceivingQty(BigDecimal.ONE);
        return row;
    }

    private void assertSettleRefusedWithNoWrite(Bill receive) throws Exception {
        TransferReceiveNativeSqlService service = service();
        TransferIssueConflictException refusal = assertThrows(TransferIssueConflictException.class,
                () -> service.settle(receive, Collections.singletonList(oneUnit()), 1L, 1L));

        assertEquals("This issue is cancelled. It cannot be received.", refusal.getMessage());
        assertEquals(0, persisted);
        assertTrue(sqls.stream().allMatch(s -> s.startsWith("SELECT")), sqls.toString());
    }

    @Test
    void cancelledIssueCannotBeReceived() throws Exception {
        issueCancelledOrRetired = 1;

        assertSettleRefusedWithNoWrite(receiveOfIssue());
        assertEquals(1, sqls.size());
        assertTrue(sqls.get(0).endsWith("WHERE ID = ? FOR UPDATE"), sqls.get(0));
        assertEquals(5L, parameters.get(sqls.get(0)).get(1));
    }

    @Test
    void retiredIssueCountsAsCancelled() throws Exception {
        issueCancelledOrRetired = 1;

        assertSettleRefusedWithNoWrite(receiveOfIssue());
        assertTrue(sqls.get(0).contains("cancelled = 1 OR retired = 1"), sqls.get(0));
    }

    @Test
    void receiveWithoutAnIssueIsRefused() throws Exception {
        assertSettleRefusedWithNoWrite(new BilledBill());
    }

    @Test
    void activeIssueIsLockedThenReceived() throws Exception {
        TransferReceiveNativeSqlService service = service();
        // the fake stock deduction fails later, which ends settle()
        assertThrows(RuntimeException.class,
                () -> service.settle(receiveOfIssue(), Collections.singletonList(oneUnit()), 1L, 1L));

        assertEquals(1, persisted);
        assertEquals(1, queriesBeforePersist);
        assertTrue(sqls.get(0).endsWith("FOR UPDATE"), sqls.get(0));
    }

    @Test
    void issueCancelLocksTheIssueAndAllowsItWithoutAReceive() throws Exception {
        assertNull(service().lockIssueForCancel(5L));
        assertTrue(sqls.get(0).endsWith("FOR UPDATE"), sqls.get(0));
        assertTrue(sqls.get(1).contains("billTypeAtomic = 'PHARMACY_RECEIVE'"), sqls.get(1));
    }

    @Test
    void receivedIssueCannotBeCancelled() throws Exception {
        activeReceive = true;

        assertTrue(service().lockIssueForCancel(5L).contains("has been received"));
    }

    @Test
    void cancelledIssueCannotBeCancelledAgain() throws Exception {
        issueCancelledOrRetired = 1;

        assertTrue(service().lockIssueForCancel(5L).contains("already cancelled"));
        assertEquals(1, sqls.size());
    }

    @Test
    void cancelledReceivesAreNotCounted() throws Exception {
        TransferReceiveNativeSqlService service = service();
        service.isAlreadyReceived(5L);
        service.loadIssuedItemsForReceive(5L, false, false);

        long counting = sqls.stream()
                .filter(s -> s.contains("'PharmacyTransferReceive'"))
                .peek(s -> assertTrue(s.contains("(rb.cancelled IS NULL OR rb.cancelled = 0)"), s))
                .count();
        assertEquals(2, counting);
    }

    @Test
    void cancelledReceivesDoNotMakeTheIssueFullyIssued() throws Exception {
        // the count that settle() runs last, to decide whether to set fullyIssued
        Method update = TransferReceiveNativeSqlService.class
                .getDeclaredMethod("updateFullyIssuedIfComplete", long.class, Long.class);
        update.setAccessible(true);
        update.invoke(service(), 5L, 1L);

        assertEquals(1, sqls.size());
        assertTrue(sqls.get(0).contains("'PharmacyTransferReceive'"));
        assertTrue(sqls.get(0).contains("(rb.cancelled IS NULL OR rb.cancelled = 0)"), sqls.get(0));
    }
}
