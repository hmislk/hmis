package com.divudi.bean.pharmacy;

import com.divudi.core.entity.pharmacy.VirtualProductIngredient;
import com.divudi.core.entity.pharmacy.Vmp;
import com.divudi.core.entity.pharmacy.Vtm;
import com.divudi.core.facade.VmpFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VmpControllerVtmQueryTest {

    private static class CapturingVmpFacade extends VmpFacade {
        String jpql;
        Map<?, ?> parameters;

        @Override
        public List<Vmp> findByJpql(String jpql, Map<String, Object> parameters) {
            this.jpql = jpql;
            this.parameters = parameters;
            return new ArrayList<>();
        }
    }

    @Test
    void vmpsContainingVtm_queriesOnlyFieldsOfTheIngredient_andSkipsRetiredRows() throws Exception {
        CapturingVmpFacade facade = new CapturingVmpFacade();
        VmpController controller = new VmpController();
        Field facadeField = VmpController.class.getDeclaredField("vmpFacade");
        facadeField.setAccessible(true);
        facadeField.set(controller, facade);

        controller.vmpsContainingVtm(new Vtm());

        Matcher m = Pattern.compile("\\bviv\\.(\\w+)").matcher(facade.jpql);
        while (m.find()) {
            String name = m.group(1);
            assertDoesNotThrow(() -> VirtualProductIngredient.class.getDeclaredField(name),
                    "VirtualProductIngredient has no field " + name);
        }
        assertTrue(facade.jpql.contains("viv.retired=:ret"));
        assertEquals(Boolean.FALSE, facade.parameters.get("ret"));
    }
}
