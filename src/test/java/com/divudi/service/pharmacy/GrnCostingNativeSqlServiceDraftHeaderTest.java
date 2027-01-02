package com.divudi.service.pharmacy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import javax.persistence.Cache;
import javax.persistence.EntityManager;
import javax.persistence.EntityManagerFactory;
import javax.persistence.Query;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The save of a draft GRN header must write the Bill Tax and the Consignment
 * mark (#27610).
 */
class GrnCostingNativeSqlServiceDraftHeaderTest {

    private final Map<Integer, Object> params = new HashMap<>();
    private String sql;

    @Test
    void billTaxAndConsignmentAreWrittenWithTheDraftHeader() throws Exception {
        GrnCostingNativeSqlService service = new GrnCostingNativeSqlService();
        set(service, "em", recordingEntityManager());
        set(service, "tBill", "BILL");

        service.updateDraftBillHeader(7L, "INV-1", null, "Credit", 30, null, null, "note", null,
                5.0, 12.5, true, 3L);

        assertEquals("tax=?", columnAt(9));
        assertEquals(12.5, params.get(9));
        assertEquals("consignment=?", columnAt(10));
        assertEquals(true, params.get(10));
        assertEquals(3L, params.get(11));
        assertEquals(7L, params.get(12));
    }

    /** The column of the SET list that receives the given parameter. */
    private String columnAt(int position) {
        String setList = sql.substring(sql.indexOf(" SET ") + 5, sql.indexOf(" WHERE "));
        return setList.split(",")[position - 1].trim();
    }

    private EntityManager recordingEntityManager() {
        Cache cache = stub(Cache.class, null, null);
        EntityManagerFactory factory = stub(EntityManagerFactory.class, "getCache", cache);
        Query[] query = new Query[1];
        query[0] = (Query) Proxy.newProxyInstance(Query.class.getClassLoader(), new Class<?>[]{Query.class},
                (proxy, method, args) -> {
                    if ("setParameter".equals(method.getName())) {
                        params.put((Integer) args[0], args[1]);
                        return proxy;
                    }
                    return "executeUpdate".equals(method.getName()) ? 1 : null;
                });
        return (EntityManager) Proxy.newProxyInstance(EntityManager.class.getClassLoader(),
                new Class<?>[]{EntityManager.class},
                (proxy, method, args) -> {
                    if ("createNativeQuery".equals(method.getName())) {
                        sql = (String) args[0];
                        return query[0];
                    }
                    return "getEntityManagerFactory".equals(method.getName()) ? factory : null;
                });
    }

    private static <T> T stub(Class<T> type, String methodName, Object result) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> method.getName().equals(methodName) ? result : null));
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }
}
