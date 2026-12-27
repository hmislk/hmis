package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.Ampp;
import java.lang.reflect.Field;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #27357: Deactivate reads the stock when clicked and changes nothing
 * until the user confirms. Activate is immediate and reads no stock.
 */
class ItemDeactivationStockWarningTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();

    static class FakeAmpController extends AmpController {
        double stock;
        Item asked;
        int reads;
        int toggles;
        int dialogs;

        @Override
        public double fetchStockQty(Item item) {
            asked = item;
            reads++;
            return stock;
        }

        @Override
        public void toggleAmpStatus() {
            toggles++;
            getCurrent().setInactive(!getCurrent().isInactive());
        }

        @Override
        void openDeactivationDialog() {
            dialogs++;
        }
    }

    static class FakeAmppController extends AmppController {
        int toggles;

        @Override
        public void toggleAmppStatus() {
            toggles++;
            getCurrent().setInactive(!getCurrent().isInactive());
        }

        @Override
        void openDeactivationDialog() {
        }
    }

    @BeforeEach
    void setUp() {
        faces.install();
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static Amp amp(long id) {
        Amp amp = new Amp();
        amp.setId(id);
        return amp;
    }

    private static FakeAmppController amppController(Ampp ampp, AmpController ampController) throws Exception {
        FakeAmppController controller = new FakeAmppController();
        controller.setCurrent(ampp);
        Field field = AmppController.class.getDeclaredField("ampController");
        field.setAccessible(true);
        field.set(controller, ampController);
        return controller;
    }

    @Test
    void deactivateShowsStockAndWaitsForYes() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));
        controller.stock = 12.5;

        controller.onToggleStatusClick();

        assertEquals(0, controller.toggles);
        assertEquals(1, controller.dialogs);
        assertEquals(12.5, controller.getDeactivationStockQty());
        assertTrue(controller.isDeactivationStockWarningNeeded());

        controller.confirmDeactivate();

        assertEquals(1, controller.toggles);
        assertTrue(controller.getCurrent().isInactive());
    }

    @Test
    void noStockShowsNoWarning() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));

        controller.onToggleStatusClick();

        assertFalse(controller.isDeactivationStockWarningNeeded());
    }

    @Test
    void stockIsReadAtEachClick() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));
        controller.stock = 5;
        controller.onToggleStatusClick();
        controller.stock = 0;
        controller.onToggleStatusClick();

        assertEquals(2, controller.reads);
        assertFalse(controller.isDeactivationStockWarningNeeded());
    }

    @Test
    void secondYesDoesNotActivateAgain() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));
        controller.onToggleStatusClick();

        controller.confirmDeactivate();
        controller.confirmDeactivate();

        assertEquals(1, controller.toggles);
        assertTrue(controller.getCurrent().isInactive());
    }

    @Test
    void yesDoesNothingWhenAnotherItemIsSelected() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));
        controller.onToggleStatusClick();
        controller.setCurrent(amp(2L));

        controller.confirmDeactivate();

        assertEquals(0, controller.toggles);
    }

    @Test
    void activateIsImmediateAndReadsNoStock() {
        FakeAmpController controller = new FakeAmpController();
        Amp amp = amp(1L);
        amp.setInactive(true);
        controller.setCurrent(amp);

        controller.onToggleStatusClick();

        assertEquals(1, controller.toggles);
        assertEquals(0, controller.reads);
        assertEquals(0, controller.dialogs);
    }

    @Test
    void amppUsesTheStockOfItsAmp() throws Exception {
        FakeAmpController ampController = new FakeAmpController();
        ampController.stock = 30;
        Amp amp = amp(1L);
        Ampp ampp = new Ampp();
        ampp.setId(2L);
        ampp.setAmp(amp);
        FakeAmppController controller = amppController(ampp, ampController);

        controller.onToggleStatusClick();

        assertSame(amp, ampController.asked);
        assertEquals(30, controller.getDeactivationStockQty());
        assertEquals(0, controller.toggles);
        controller.confirmDeactivate();
        assertEquals(1, controller.toggles);
    }

    @Test
    void amppWithoutAnAmpShowsNoWarning() throws Exception {
        Ampp ampp = new Ampp();
        ampp.setId(2L);
        FakeAmppController controller = amppController(ampp, new FakeAmpController());

        controller.onToggleStatusClick();

        assertFalse(controller.isDeactivationStockWarningNeeded());
    }
}
