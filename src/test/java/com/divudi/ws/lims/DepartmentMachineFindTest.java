package com.divudi.ws.lims;

import com.divudi.bean.common.DepartmentMachineController;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.facade.DepartmentMachineFacade;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.persistence.EntityManager;
import javax.persistence.TypedQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests of DepartmentMachineController.findDepartmentMachine(department, machine, create)
 * (issue 27340). The facade is the real class. Only the entity manager is a
 * fake that records the JPQL text, the parameters and the order of the calls.
 * A fake cannot compile JPQL, so the test checks the JPQL text itself: every
 * :name has a value, every value has a :name, and every path (dm.a.b) is a
 * real field of the entity. It does not check the SQL or a real lock.
 */
public class DepartmentMachineFindTest {

    private final List<String> calls = new ArrayList<>();
    private final Map<String, Object> params = new HashMap<>();
    private final List<Object> persisted = new ArrayList<>();
    private final List<Integer> maxResults = new ArrayList<>();
    private String jpql;
    private List<DepartmentMachine> rows = new ArrayList<>();

    private DepartmentMachineController controller;
    private Department department;
    private Machine machine;
    private WebUser user;

    @BeforeEach
    void setUp() {
        DepartmentMachineFacade facade = new DepartmentMachineFacade() {
            @Override
            protected EntityManager getEntityManager() {
                return fakeEntityManager();
            }
        };
        controller = new DepartmentMachineController();
        ResultTestKit.set(controller, "ejbFacade", facade);
        department = new Department();
        machine = new Machine();
        machine.setId(7L);
        machine.setName("BioRad D10");
        user = new WebUser();
    }

    private EntityManager fakeEntityManager() {
        InvocationHandler queryHandler = (proxy, m, args) -> {
            switch (m.getName()) {
                case "setParameter":
                    params.put((String) args[0], args[1]);
                    return proxy;
                case "setMaxResults":
                    calls.add("maxResults");
                    maxResults.add((Integer) args[0]);
                    return proxy;
                case "setLockMode":
                    calls.add("queryLock");
                    return proxy;
                case "getResultList":
                    calls.add("query");
                    return new ArrayList<>(rows);
                default:
                    throw new UnsupportedOperationException(m.getName());
            }
        };
        InvocationHandler emHandler = (proxy, m, args) -> {
            switch (m.getName()) {
                case "createQuery":
                    jpql = (String) args[0];
                    return Proxy.newProxyInstance(getClass().getClassLoader(),
                            new Class<?>[]{TypedQuery.class}, queryHandler);
                case "find":
                    calls.add("find " + ((Class<?>) args[0]).getSimpleName() + " " + args[2]);
                    return machine;
                case "persist":
                    calls.add("persist");
                    persisted.add(args[0]);
                    return null;
                default:
                    throw new UnsupportedOperationException(m.getName());
            }
        };
        return (EntityManager) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{EntityManager.class}, emHandler);
    }

    @Test
    void queryTextUsesRealPathsAndEveryNameHasAValue() {
        controller.findDepartmentMachine(department, machine, false);
        assertNotNull(jpql);
        assertQueryIsConsistent(jpql, params, DepartmentMachine.class, "dm");
    }

    @Test
    void validatorRejectsTheOldQueryText() {
        String old = "select dm  from DepartmentMachine dm  where dm.retired=:ret  and dm.department=:dep  and dm.setMachine=:ma ";
        Map<String, Object> oldParams = new HashMap<>();
        oldParams.put("dep", department);
        oldParams.put("ma", machine);
        AssertionError e = assertThrows(AssertionError.class,
                () -> assertQueryIsConsistent(old, oldParams, DepartmentMachine.class, "dm"));
        assertTrue(e.getMessage().contains("setMachine") || e.getMessage().contains("ret"), e.getMessage());
    }

    @Test
    void queryTakesActiveRowsOldestFirstOneRow() {
        controller.findDepartmentMachine(department, machine, false);
        String q = jpql.replaceAll("\\s+", " ");
        assertTrue(q.contains("dm.retired=false"), q);
        assertTrue(q.endsWith("order by dm.id"), q);
        assertEquals(List.of(1), maxResults);
        assertSame(department, params.get("dep"));
        assertSame(machine, params.get("ma"));
    }

    @Test
    void existingRowIsReturnedAndNothingIsCreated() {
        DepartmentMachine old = new DepartmentMachine(department, machine);
        rows.add(old);
        rows.add(new DepartmentMachine(department, machine));
        DepartmentMachine r = controller.findDepartmentMachine(department, machine, true, user);
        assertSame(old, r);
        assertTrue(persisted.isEmpty());
    }

    @Test
    void missingRowIsCreatedAfterTheMachineRowIsLocked() {
        DepartmentMachine r = controller.findDepartmentMachine(department, machine, true, user);
        assertEquals(1, persisted.size());
        assertSame(r, persisted.get(0));
        assertSame(department, r.getDepartment());
        assertSame(machine, r.getMachine());
        assertEquals("BioRad D10", r.getName());
        assertSame(user, r.getCreater());
        assertNotNull(r.getCreatedAt());
        // lock first, then search, then create: a second message waits at the lock
        assertEquals(List.of("find Machine PESSIMISTIC_WRITE", "maxResults", "query", "persist"), calls);
    }

    @Test
    void notFoundWithoutCreateReturnsNullAndTakesNoLock() {
        assertNull(controller.findDepartmentMachine(department, machine, false));
        assertTrue(persisted.isEmpty());
        assertEquals(List.of("maxResults", "query"), calls);
    }

    @Test
    void nullDepartmentOrMachineReturnsNullWithoutQuery() {
        assertNull(controller.findDepartmentMachine(null, machine, true));
        assertNull(controller.findDepartmentMachine(department, null, true));
        assertNull(jpql);
    }

    // ---- JPQL text check ----

    static void assertQueryIsConsistent(String jpql, Map<String, Object> values, Class<?> entity, String alias) {
        Matcher n = Pattern.compile(":(\\w+)").matcher(jpql);
        List<String> names = new ArrayList<>();
        while (n.find()) {
            names.add(n.group(1));
        }
        for (String name : names) {
            assertTrue(values.containsKey(name), "No value for :" + name + " in " + jpql);
        }
        for (String key : values.keySet()) {
            assertTrue(names.contains(key), "Value " + key + " is not used in " + jpql);
        }
        Matcher p = Pattern.compile("\\b" + alias + "\\.(\\w+(?:\\.\\w+)*)").matcher(jpql);
        int paths = 0;
        while (p.find()) {
            paths++;
            Class<?> c = entity;
            for (String part : p.group(1).split("\\.")) {
                Field f = field(c, part);
                assertNotNull(f, "Path " + alias + "." + p.group(1) + " cannot be resolved: no field " + part + " in " + c.getSimpleName());
                c = f.getType();
            }
        }
        assertTrue(paths > 0, "No path found in " + jpql);
    }

    private static Field field(Class<?> c, String name) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                return k.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                // try the parent class
            }
        }
        return null;
    }
}
