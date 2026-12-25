package com.divudi.service.pharmacy;

import com.divudi.core.data.dto.BillItemData;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.persistence.EntityManager;
import javax.persistence.Query;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests verifying WholesaleSaleNativeSqlService writes Rate, discount,
 * discountRate, and marginValue onto inserted BILLITEM rows (#26491).
 */
public class WholesaleSaleNativeSqlServiceBillItemInsertTest {

    private static final class RecordedInsert {
        final String sql;
        final Map<Integer, Object> params = new HashMap<>();

        RecordedInsert(String sql) {
            this.sql = sql;
        }
    }

    private static EntityManager recordingEntityManager(List<RecordedInsert> inserts) {
        return (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[]{EntityManager.class},
                (proxy, method, args) -> {
                    if ("createNativeQuery".equals(method.getName()) && args != null && args.length >= 1) {
                        String sql = String.valueOf(args[0]);
                        RecordedInsert current = sql.startsWith("INSERT INTO") ? new RecordedInsert(sql) : null;
                        if (current != null) {
                            inserts.add(current);
                        }
                        return Proxy.newProxyInstance(
                                Query.class.getClassLoader(),
                                new Class<?>[]{Query.class},
                                (qp, qm, qargs) -> {
                                    switch (qm.getName()) {
                                        case "setParameter":
                                            if (current != null && qargs != null && qargs.length == 2
                                                    && qargs[0] instanceof Integer) {
                                                current.params.put((Integer) qargs[0], qargs[1]);
                                            }
                                            return qp;
                                        case "executeUpdate":
                                            return 1;
                                        case "getSingleResult":
                                            if (sql.contains("SELECT LAST_INSERT_ID")) {
                                                return 900L + inserts.size();
                                            }
                                            return null;
                                        case "getResultList":
                                            return new ArrayList<>();
                                        default:
                                            return null;
                                    }
                                });
                    }
                    return null;
                });
    }

    private static WholesaleSaleNativeSqlService newService(EntityManager em) throws Exception {
        WholesaleSaleNativeSqlService service = new WholesaleSaleNativeSqlService();
        Field emField = WholesaleSaleNativeSqlService.class.getDeclaredField("em");
        emField.setAccessible(true);
        emField.set(service, em);

        Field billItemTable = WholesaleSaleNativeSqlService.class.getDeclaredField("tBillItem");
        billItemTable.setAccessible(true);
        billItemTable.set(service, "BILLITEM");
        return service;
    }

    @Test
    public void insertsRateDiscountDiscountRateAndMarginOnDiscountedWholesaleLine() throws Exception {
        List<RecordedInsert> inserts = new ArrayList<>();
        WholesaleSaleNativeSqlService service = newService(recordingEntityManager(inserts));

        BillItemData item = new BillItemData();
        item.setItemId(101L);
        item.setDescription("Amoxicillin 500mg");
        item.setQty(10.0);
        item.setRate(25.50);
        item.setGrossValue(-255.00);
        item.setDiscountValue(25.50); // 10% payment-scheme discount
        item.setNetValue(-229.50);
        item.setMarginValue(1.25);
        item.setCreatedAt(new Date(1_700_000_000_000L));
        item.setCreaterId(7L);

        long insertedId = service.insertBillItemRow(44L, item);
        assertEquals(901L, insertedId);
        assertEquals(1, inserts.size());

        RecordedInsert rec = inserts.get(0);
        assertTrue(rec.sql.contains("Rate, netRate, discount, discountRate, marginValue"), rec.sql);
        assertEquals(44L, rec.params.get(1));
        assertEquals(101L, rec.params.get(2));
        assertEquals(10.0, (Double) rec.params.get(3), 1e-6);
        assertEquals(229.50, (Double) rec.params.get(5), 1e-6);
        assertEquals(255.00, (Double) rec.params.get(6), 1e-6);
        assertEquals(25.50, (Double) rec.params.get(7), 1e-6);   // Rate
        assertEquals(22.95, (Double) rec.params.get(8), 1e-6);   // netRate
        assertEquals(25.50, (Double) rec.params.get(9), 1e-6);   // discount
        assertEquals(2.55, (Double) rec.params.get(10), 1e-6);   // discountRate
        assertEquals(1.25, (Double) rec.params.get(11), 1e-6);   // marginValue
        assertEquals(7L, rec.params.get(13));
    }

    @Test
    public void guardsZeroQtyAgainstDivisionByZero() throws Exception {
        List<RecordedInsert> inserts = new ArrayList<>();
        WholesaleSaleNativeSqlService service = newService(recordingEntityManager(inserts));

        BillItemData item = new BillItemData();
        item.setItemId(102L);
        item.setQty(0.0);
        item.setRate(10.0);
        item.setGrossValue(0.0);
        item.setDiscountValue(0.0);
        item.setNetValue(0.0);
        item.setMarginValue(0.0);
        item.setCreaterId(7L);

        service.insertBillItemRow(45L, item);

        RecordedInsert rec = inserts.get(0);
        assertEquals(0.0, (Double) rec.params.get(8), 1e-6);   // netRate
        assertEquals(0.0, (Double) rec.params.get(10), 1e-6);  // discountRate
    }
}
