package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.divudi.core.entity.Area;
import com.divudi.core.facade.AreaFacade;
import org.junit.jupiter.api.Test;

class AreaConverterTest {

    private static class StubFacade extends AreaFacade {

        Object lastKey;
        final Area result = new Area();

        @Override
        public Area find(Object id) {
            lastKey = id;
            return result;
        }
    }

    private final AreaController.AreaConverter converter = new AreaController.AreaConverter();

    @Test
    void freeTextGivesNullAndNoException() {
        StubFacade f = new StubFacade();
        assertNull(converter.getKey("abc"));
        assertNull(converter.getKey(""));
        assertNull(converter.getKey(null));
        assertNull(converter.findArea(f, "abc"));
        assertNull(converter.findArea(f, ""));
        assertNull(converter.findArea(f, null));
        assertNull(f.lastKey);
    }

    @Test
    void numericIdLoadsArea() {
        StubFacade f = new StubFacade();
        assertEquals(Long.valueOf(12), converter.getKey("12"));
        assertSame(f.result, converter.findArea(f, "12"));
        assertEquals(Long.valueOf(12), f.lastKey);
    }
}
