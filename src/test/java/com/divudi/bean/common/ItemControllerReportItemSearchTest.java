package com.divudi.bean.common;

import com.divudi.core.entity.Item;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.facade.ItemFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Covers issue #27324 - the item search of reports lists AMPs only, active and
 * inactive, also when packs (AMPPs) are listed in item selection.
 */
class ItemControllerReportItemSearchTest {

    /** Keeps the query and the parameters that the search sends to the database. */
    private static class CapturingItemFacade extends ItemFacade {
        String jpql;
        Map<String, Object> parameters;

        @Override
        public List<Item> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt, int maxRecords) {
            this.jpql = jpql;
            this.parameters = parameters;
            return new ArrayList<>();
        }
    }

    @Test
    void reportSearchListsOnlyAmpsIncludingInactiveOnesWhenPacksAreListed() throws Exception {
        ItemController controller = new ItemController();
        CapturingItemFacade facade = new CapturingItemFacade();
        controller.setItemFacade(facade);
        Field f = ItemController.class.getDeclaredField("configOptionApplicationController");
        f.setAccessible(true);
        f.set(controller, new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return true;
            }
        });

        controller.completeAmpItemForReport("para");

        assertEquals(Amp.class, facade.parameters.get("amp"));
        assertEquals(Amp.class, facade.parameters.get("ampp"));
        assertFalse(facade.jpql.contains("inactive"));
    }
}
