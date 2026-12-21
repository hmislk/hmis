package com.divudi.core.facade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.entity.BillFee;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.persistence.EntityManager;
import javax.persistence.TemporalType;
import javax.persistence.TypedQuery;
import org.eclipse.persistence.config.QueryHints;
import org.junit.jupiter.api.Test;

/**
 * A list that a page shows must load the patient in the same query, so the
 * page does not lazy-load it later from a cached object (#26395).
 */
class AbstractFacadeLeftJoinFetchTest {

    private final List<String> calls = new ArrayList<>();

    @SuppressWarnings("unchecked")
    private AbstractFacade<BillFee> facade() {
        TypedQuery<BillFee> query = (TypedQuery<BillFee>) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{TypedQuery.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "setHint":
                            calls.add("hint " + args[0] + "=" + args[1]);
                            return proxy;
                        case "setMaxResults":
                            calls.add("max " + args[0]);
                            return proxy;
                        case "setParameter":
                            calls.add("param " + args[0] + (args.length == 3 ? " " + args[2] : ""));
                            return proxy;
                        case "getResultList":
                            return Collections.emptyList();
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
        EntityManager em = (EntityManager) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{EntityManager.class},
                (proxy, method, args) -> {
                    if ("createQuery".equals(method.getName())) {
                        calls.add("jpql " + args[0]);
                        return query;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        return new AbstractFacade<BillFee>(BillFee.class) {
            @Override
            protected EntityManager getEntityManager() {
                return em;
            }
        };
    }

    @Test
    void setsLeftJoinFetchHintForEachPath() {
        Map<String, Object> params = new HashMap<>();
        params.put("fd", new Date());
        params.put("ret", false);

        facade().findByJpqlWithLeftJoinFetch("select bf from BillFee bf", params, TemporalType.TIMESTAMP, "bf.bill.patient");

        assertTrue(calls.contains("jpql select bf from BillFee bf"));
        assertTrue(calls.contains("hint " + QueryHints.LEFT_FETCH + "=bf.bill.patient"));
        assertTrue(calls.contains("param fd " + TemporalType.TIMESTAMP));
        assertTrue(calls.contains("param ret"));
        assertFalse(calls.stream().anyMatch(c -> c.startsWith("max ")));
    }

    @Test
    void limitsRowsOnlyWhenAsked() {
        facade().findByJpqlWithLeftJoinFetch("select bf from BillFee bf", new HashMap<>(), TemporalType.TIMESTAMP, 50, "bf.bill.patient");

        assertTrue(calls.contains("max 50"));
        assertEquals(1, calls.stream().filter(c -> c.startsWith("hint ")).count());
    }
}
