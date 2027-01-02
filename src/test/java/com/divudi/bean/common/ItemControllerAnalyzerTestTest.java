package com.divudi.bean.common;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.ItemType;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.facade.ItemFacade;
import com.divudi.service.ItemAuditHelper;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The page Analyzer Tests: a new test needs an analyzer (#27372).
 */
class ItemControllerAnalyzerTestTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final List<Item> created = new ArrayList<>();
    private final List<Item> edited = new ArrayList<>();
    private ItemController controller;

    @BeforeEach
    void setUp() throws Exception {
        faces.install();
        controller = new ItemController();
        set("sessionController", new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return new WebUser();
            }
        });
        set("itemFacade", new ItemFacade() {
            @Override
            public void create(Item entity) {
                entity.setId(100L + created.size());
                created.add(entity);
            }

            @Override
            public void edit(Item entity) {
                edited.add(entity);
            }

            @Override
            public List<Item> findByJpql(String jpql, Map<String, Object> parameters) {
                return new ArrayList<>();
            }
        });
        set("itemAuditHelper", new ItemAuditHelper() {
            @Override
            public void logCreate(Item item, WebUser user, String source) {
            }

            @Override
            public Map<String, Object> snapshotFromDb(Long itemId) {
                return new HashMap<>();
            }

            @Override
            public void logUpdate(Map<String, Object> before, Item item, WebUser user, String source) {
            }
        });
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    @Test
    void addNewWithoutAnAnalyzerKeepsTheWindowClosed() {
        controller.toCreateNewTest();
        assertTrue(faces.validationFailed);
        assertNull(controller.getCurrent().getItemType(), "no new test was started");
        assertEquals(1, faces.messages.size());
        assertTrue(faces.messages.get(0).contains("Select an analyzer"), faces.messages.get(0));
    }

    @Test
    void aNewTestWithoutAnAnalyzerIsNotSaved() {
        controller.setCurrent(new Item());
        controller.createOrUpdateTest();
        assertTrue(faces.validationFailed);
        assertTrue(created.isEmpty());
    }

    @Test
    void eachAddNewStartsAnEmptyRecordOfTheSelectedAnalyzer() {
        Machine machine = machine(1L);
        controller.setMachine(machine);
        controller.toCreateNewTest();
        assertFalse(faces.validationFailed);
        controller.getCurrent().setName("First");
        controller.createOrUpdateTest();
        controller.toCreateNewTest();
        assertNull(controller.getCurrent().getName());
        controller.getCurrent().setName("Second");
        controller.createOrUpdateTest();
        assertEquals(2, created.size());
        assertNotSame(created.get(0), created.get(1));
        for (Item i : created) {
            assertSame(machine, i.getMachine());
            assertEquals(ItemType.AnalyzerTest, i.getItemType());
        }
    }

    @Test
    void editKeepsTheAnalyzerOfTheTest() {
        Machine own = machine(1L);
        Item old = new Item();
        old.setId(5L);
        old.setMachine(own);
        controller.setCurrent(old);
        controller.setMachine(machine(2L));
        controller.createOrUpdateTest();
        assertEquals(1, edited.size());
        assertSame(own, edited.get(0).getMachine());
    }

    private static Machine machine(Long id) {
        Machine m = new Machine();
        m.setId(id);
        return m;
    }

    private void set(String name, Object value) throws Exception {
        Field f = ItemController.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(controller, value);
    }
}
