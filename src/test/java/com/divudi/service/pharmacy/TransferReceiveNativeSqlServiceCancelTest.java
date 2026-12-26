package com.divudi.service.pharmacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.dto.TransferReceiveItemRowDto;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.WebUser;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.persistence.EntityManager;
import javax.persistence.Query;
import org.junit.jupiter.api.Test;

/**
 * SQL of the native Transfer Receive: the line keeps the porter stock,
 * cancelled receives are not counted as received, a cancelled issue cannot be
 * received, a saved receive request is used once, and no issue line is received
 * beyond its issued units. All numbers are synthetic.
 */
class TransferReceiveNativeSqlServiceCancelTest {

    private final List<String> sqls = new ArrayList<>();
    private final Map<String, Map<Object, Object>> parameters = new HashMap<>();
    private int issueCancelledOrRetired = 0;
    private boolean activeReceive = false;
    private int persisted = 0;
    private int queriesBeforePersist = 0;
    private Object[] request = {"PHARMACY_RECEIVE_PRE", false, false, 5L, 9L};
    private final List<Object[]> issuedLines = new ArrayList<>(Collections.singletonList(new Object[]{11L, 10.0}));
    private final List<Object[]> receivedLines = new ArrayList<>();

    private Query query(String sql) {
        return (Query) Proxy.newProxyInstance(Query.class.getClassLoader(), new Class<?>[]{Query.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "setParameter":
                            parameters.computeIfAbsent(sql, k -> new HashMap<>()).put(args[0], args[1]);
                            return proxy;
                        case "getResultList":
                            if (sql.startsWith("SELECT billTypeAtomic")) {
                                return request == null ? Collections.emptyList()
                                        : Collections.singletonList(request);
                            }
                            if (sql.startsWith("SELECT bi.ID, ABS(pbi.qty)")) {
                                return issuedLines;
                            }
                            if (sql.startsWith("SELECT rbi.referanceBillItem_ID")) {
                                return receivedLines;
                            }
                            if (sql.startsWith("SELECT CASE WHEN")) {
                                return Collections.singletonList(issueCancelledOrRetired);
                            }
                            return activeReceive && sql.startsWith("SELECT ID FROM bill")
                                    ? Collections.singletonList(30L) : Collections.emptyList();
                        case "getSingleResult":
                            return sql.startsWith("SELECT LAST_INSERT_ID") ? (Object) 1L : new Object[]{10.0, 0.0};
                        case "executeUpdate":
                            // the stock deduction "fails", which ends settle() after the inserts
                            return sql.startsWith("INSERT") || sql.contains("SET retired=1") ? 1 : 0;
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
        row.setIssuedBillItemId(11L);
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
        row.setIssuedBillItemId(11L);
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
        assertEquals(3, queriesBeforePersist);
        assertTrue(sqls.get(0).endsWith("FOR UPDATE"), sqls.get(0));
    }

    private static TransferReceiveItemRowDto line(long issueLineId, double packs, double unitsPerPack) {
        TransferReceiveItemRowDto row = oneUnit();
        row.setIssuedBillItemId(issueLineId);
        row.setReceivingQty(BigDecimal.valueOf(packs));
        row.setUnitsPerPack(unitsPerPack);
        return row;
    }

    private static BilledBill receiveByUser() {
        BilledBill receive = receiveOfIssue();
        WebUser user = new WebUser();
        user.setId(3L);
        receive.setCreater(user);
        return receive;
    }

    /** Runs settle() up to the fake stock deduction, which fails after the checks. */
    private void assertAccepted(Long preBillId, TransferReceiveItemRowDto... rows) throws Exception {
        TransferReceiveNativeSqlService service = service();
        RuntimeException later = assertThrows(RuntimeException.class,
                () -> service.settle(receiveByUser(), Arrays.asList(rows), 1L, 1L, preBillId));

        assertFalse(later instanceof TransferIssueConflictException, later.getMessage());
        assertEquals(1, persisted);
    }

    private void assertRefused(String message, Long preBillId, TransferReceiveItemRowDto... rows)
            throws Exception {
        sqls.clear();
        TransferReceiveNativeSqlService service = service();
        TransferIssueConflictException refusal = assertThrows(TransferIssueConflictException.class,
                () -> service.settle(receiveByUser(), Arrays.asList(rows), 1L, 1L, preBillId));

        assertEquals(message, refusal.getMessage());
        assertEquals(0, persisted);
        assertTrue(sqls.stream().allMatch(s -> s.startsWith("SELECT")), sqls.toString());
    }

    @Test
    void retiredRequestIsRefused() throws Exception {
        request[1] = true;

        assertRefused(TransferReceiveNativeSqlService.REQUEST_USED_MESSAGE, 40L, oneUnit());
    }

    @Test
    void missingCancelledOrWrongTypeRequestIsRefused() throws Exception {
        request[2] = 1;
        assertRefused(TransferReceiveNativeSqlService.REQUEST_USED_MESSAGE, 40L, oneUnit());

        request[2] = false;
        request[0] = "PHARMACY_RECEIVE";
        assertRefused(TransferReceiveNativeSqlService.REQUEST_USED_MESSAGE, 40L, oneUnit());

        request = null;
        assertRefused(TransferReceiveNativeSqlService.REQUEST_USED_MESSAGE, 40L, oneUnit());
    }

    @Test
    void requestOfAnotherIssueIsRefused() throws Exception {
        request[3] = 6L;

        assertRefused(TransferReceiveNativeSqlService.REQUEST_USED_MESSAGE, 40L, oneUnit());
    }

    @Test
    void requestThatIsNotFinalizedIsRefused() throws Exception {
        request[4] = null;

        assertRefused(TransferReceiveNativeSqlService.REQUEST_NOT_FINALIZED_MESSAGE, 40L, oneUnit());
    }

    @Test
    void locksCountAndRequestRetirementRunInOrderInTheSettle() throws Exception {
        assertAccepted(40L, oneUnit());

        assertTrue(sqls.get(0).startsWith("SELECT CASE WHEN") && sqls.get(0).endsWith("FOR UPDATE"), sqls.get(0));
        assertTrue(sqls.get(1).startsWith("SELECT billTypeAtomic") && sqls.get(1).endsWith("FOR UPDATE"), sqls.get(1));
        assertTrue(sqls.get(2).startsWith("SELECT bi.ID"), sqls.get(2));
        assertTrue(sqls.get(3).startsWith("SELECT rbi.referanceBillItem_ID"), sqls.get(3));
        assertTrue(sqls.get(4).contains("SET retired=1"), sqls.get(4));
        assertEquals(3L, parameters.get(sqls.get(4)).get(1));
        assertEquals(40L, parameters.get(sqls.get(4)).get(2));
        // retired before the header is saved, by the same settle() call and transaction
        assertEquals(5, queriesBeforePersist);
    }

    @Test
    void settleWithoutARequestRetiresNothing() throws Exception {
        assertAccepted(null, oneUnit());

        assertTrue(sqls.stream().noneMatch(s -> s.contains("SET retired=1")), sqls.toString());
    }

    @Test
    void secondReceiveOverTheRestIsRefused() throws Exception {
        receivedLines.add(new Object[]{11L, 10.0});

        assertRefused(TransferReceiveNativeSqlService.OVER_RECEIVE_MESSAGE, null, oneUnit());
    }

    @Test
    void moreThanTheRestKeepsTheRequest() throws Exception {
        receivedLines.add(new Object[]{11L, 8.0});

        assertRefused(TransferReceiveNativeSqlService.OVER_RECEIVE_MESSAGE, 40L, line(11L, 3, 1));
    }

    @Test
    void exactRestIsAccepted() throws Exception {
        receivedLines.add(new Object[]{11L, 4.0});

        assertAccepted(null, line(11L, 3, 2));
    }

    @Test
    void partialReceiveIsAccepted() throws Exception {
        assertAccepted(null, line(11L, 4, 1));
    }

    @Test
    void rowsOfOneIssueLineAreAddedTogether() throws Exception {
        assertRefused(TransferReceiveNativeSqlService.OVER_RECEIVE_MESSAGE, null,
                line(11L, 6, 1), line(11L, 6, 1));
    }

    @Test
    void twoIssueLinesOfTheSameItemAreCountedApart() throws Exception {
        issuedLines.add(new Object[]{12L, 10.0});
        receivedLines.add(new Object[]{11L, 10.0});

        assertAccepted(null, line(12L, 10, 1));
    }

    @Test
    void twoIssueLinesOfTheSameBatchAreNotAddedTogether() throws Exception {
        issuedLines.add(new Object[]{12L, 10.0});
        // line 11 has 6 units left and line 12 has 2, so 8 together
        receivedLines.add(new Object[]{11L, 4.0});
        receivedLines.add(new Object[]{12L, 8.0});
        TransferReceiveItemRowDto row = line(12L, 3, 1);
        row.setItemBatchId(2L); // the one batch of both issue lines

        assertRefused(TransferReceiveNativeSqlService.OVER_RECEIVE_MESSAGE, null, row);

        // the same when line 12 has no units left
        receivedLines.set(1, new Object[]{12L, 10.0});

        assertRefused(TransferReceiveNativeSqlService.OVER_RECEIVE_MESSAGE, null, row);
    }

    @Test
    void lineThatIsNotOfTheIssueIsRefused() throws Exception {
        assertRefused(TransferReceiveNativeSqlService.OVER_RECEIVE_MESSAGE, null, line(99L, 1, 1));
    }

    @Test
    void theCountUnderTheLockSkipsCancelledAndRetiredReceives() throws Exception {
        assertAccepted(null, oneUnit());

        String count = sqls.stream()
                .filter(s -> s.startsWith("SELECT rbi.referanceBillItem_ID"))
                .findFirst().orElseThrow(AssertionError::new);
        assertTrue(count.contains("rb.billTypeAtomic = 'PHARMACY_RECEIVE'"), count);
        assertTrue(count.contains("(rb.cancelled IS NULL OR rb.cancelled = 0)"), count);
        assertTrue(count.contains("(rb.retired IS NULL OR rb.retired = 0)"), count);
        assertTrue(count.contains("(rbi.retired IS NULL OR rbi.retired = 0)"), count);
        assertFalse(count.contains("FOR UPDATE"), count);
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
