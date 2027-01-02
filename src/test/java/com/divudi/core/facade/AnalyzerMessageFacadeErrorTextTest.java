package com.divudi.core.facade;

import com.divudi.core.entity.lab.AnalyzerMessage;
import com.divudi.service.lab.AnalyzerMessageSaveException;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import javax.persistence.EntityManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** An error of the database leaves the facade (an EJB) with class names only. */
public class AnalyzerMessageFacadeErrorTextTest {

    private static final String MARKER = "MARKERVALUE123";

    private static AnalyzerMessageFacade facade() throws Exception {
        EntityManager em = (EntityManager) Proxy.newProxyInstance(EntityManager.class.getClassLoader(), new Class<?>[]{EntityManager.class},
                (proxy, method, args) -> {
                    throw new RuntimeException("Call: INSERT bind => [" + MARKER + "]", new java.sql.SQLException(MARKER, "22001", 1406));
                });
        AnalyzerMessageFacade f = new AnalyzerMessageFacade();
        Field field = AnalyzerMessageFacade.class.getDeclaredField("em");
        field.setAccessible(true);
        field.set(f, em);
        return f;
    }

    private static void check(AnalyzerMessageSaveException e) {
        assertFalse(e.getMessage().contains(MARKER), e.getMessage());
        assertNull(e.getCause());
        assertTrue(e.isBodyDataError());
    }

    @Test
    public void createFlushAndEditHideTheText() throws Exception {
        AnalyzerMessageFacade f = facade();
        check(assertThrows(AnalyzerMessageSaveException.class, () -> f.create(new AnalyzerMessage())));
        check(assertThrows(AnalyzerMessageSaveException.class, () -> f.flush()));
        check(assertThrows(AnalyzerMessageSaveException.class, () -> f.edit(new AnalyzerMessage())));
    }

    @Test
    public void theDuplicateSearchHidesTheText() throws Exception {
        AnalyzerMessageFacade f = facade();
        check(assertThrows(AnalyzerMessageSaveException.class, () -> f.findEarlierId("select m from AnalyzerMessage m", new java.util.HashMap<>())));
        check(assertThrows(AnalyzerMessageSaveException.class, () -> f.findInNewTransaction(1L)));
    }
}
