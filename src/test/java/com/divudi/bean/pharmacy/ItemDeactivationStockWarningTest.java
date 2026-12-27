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
import static org.junit.jupiter.api.Assertions.assertNull;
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
        Runnable duringRead;
        int toggles;
        DeactivationQuestion question;

        @Override
        double readStockQty(Item item) {
            asked = item;
            reads++;
            if (duringRead != null) {
                duringRead.run();
            }
            return stock;
        }

        @Override
        void saveStatus(Amp item, boolean inactive) {
            toggles++;
            item.setInactive(inactive);
        }

        @Override
        void openDeactivationDialog(DeactivationQuestion asked) {
            question = asked;
        }
    }

    static class FakeAmppController extends AmppController {
        int toggles;
        DeactivationQuestion question;

        @Override
        void saveStatus(Ampp item, boolean inactive) {
            toggles++;
            item.setInactive(inactive);
        }

        @Override
        void openDeactivationDialog(DeactivationQuestion asked) {
            question = asked;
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

    /** Clicks the button of a page that shows the item as it is now. */
    private static DeactivationQuestion click(FakeAmpController controller) {
        controller.question = null;
        controller.onToggleStatusClick(controller.getCurrent().getId().toString(),
                String.valueOf(controller.getCurrent().isInactive()));
        return controller.question;
    }

    @Test
    void deactivateShowsStockAndWaitsForYes() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));
        controller.stock = 12.5;

        DeactivationQuestion question = click(controller);

        assertEquals(0, controller.toggles);
        assertEquals(1L, question.getItemId());
        assertEquals(12.5, question.getStockQty(), 0);
        assertTrue(question.isStockRemaining());

        controller.confirmDeactivate("1");

        assertEquals(1, controller.toggles);
        assertTrue(controller.getCurrent().isInactive());
    }

    @Test
    void noStockShowsNoWarning() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));

        assertFalse(click(controller).isStockRemaining());
    }

    @Test
    void stockIsReadAtEachClick() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));
        controller.stock = 5;
        click(controller);
        controller.stock = 0;

        assertFalse(click(controller).isStockRemaining());
        assertEquals(2, controller.reads);
    }

    @Test
    void secondYesDoesNotActivateAgain() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));
        click(controller);

        controller.confirmDeactivate("1");
        controller.confirmDeactivate("1");

        assertEquals(1, controller.toggles);
        assertTrue(controller.getCurrent().isInactive());
    }

    @Test
    void yesOfAnOldDialogDoesNotDeactivateTheItemOfAnotherTab() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));
        click(controller);
        controller.setCurrent(amp(2L));
        click(controller);

        controller.confirmDeactivate("1");
        assertEquals(0, controller.toggles);
        assertFalse(controller.getCurrent().isInactive());

        controller.confirmDeactivate("2");
        assertEquals(1, controller.toggles);
        assertTrue(controller.getCurrent().isInactive());
    }

    @Test
    void anOldDeactivateButtonDoesNotActivate() {
        FakeAmpController controller = new FakeAmpController();
        Amp amp = amp(1L);
        amp.setInactive(true);
        controller.setCurrent(amp);

        controller.onToggleStatusClick("1", "false");

        assertEquals(0, controller.toggles);
        assertTrue(amp.isInactive());
        assertNull(controller.question);
        assertEquals(1, faces.messages.size());
    }

    @Test
    void aButtonOfAnotherItemDoesNothing() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(2L));

        controller.onToggleStatusClick("1", "false");

        assertEquals(0, controller.reads);
        assertNull(controller.question);
    }

    @Test
    void theDialogSaysThatTheStockCouldNotBeRead() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));
        controller.duringRead = () -> {
            throw new IllegalStateException("query failed");
        };

        DeactivationQuestion question = click(controller);

        assertTrue(question.isStockUnknown());
        assertFalse(question.isStockRemaining());
    }

    @Test
    void theDialogKeepsItsItemWhenAnotherTabSelectsOneDuringTheRead() {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));
        controller.duringRead = () -> controller.setCurrent(amp(2L));

        assertEquals(1L, click(controller).getItemId());
    }

    @Test
    void yesDoesNothingWhileTheItemIsOpenForEditingOrRetired() throws Exception {
        FakeAmpController controller = new FakeAmpController();
        controller.setCurrent(amp(1L));
        controller.setEditable(true);
        controller.confirmDeactivate("1");
        controller.setEditable(false);
        controller.getCurrent().setRetired(true);
        controller.confirmDeactivate("1");
        assertEquals(0, controller.toggles);

        Ampp ampp = new Ampp();
        ampp.setId(2L);
        FakeAmppController packs = amppController(ampp, controller);
        packs.setEditable(true);
        packs.confirmDeactivate("2");
        packs.setEditable(false);
        ampp.setRetired(true);
        packs.confirmDeactivate("2");
        assertEquals(0, packs.toggles);
    }

    @Test
    void activateIsImmediateAndReadsNoStock() {
        FakeAmpController controller = new FakeAmpController();
        Amp amp = amp(1L);
        amp.setInactive(true);
        controller.setCurrent(amp);

        assertNull(click(controller));

        assertEquals(1, controller.toggles);
        assertEquals(0, controller.reads);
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

        controller.onToggleStatusClick("2", "false");

        assertSame(amp, ampController.asked);
        assertEquals(30, controller.question.getStockQty(), 0);
        assertEquals(0, controller.toggles);
        controller.confirmDeactivate("1");
        assertEquals(0, controller.toggles);
        controller.confirmDeactivate("2");
        assertEquals(1, controller.toggles);
        controller.onToggleStatusClick("2", "false");
        assertEquals(1, controller.toggles);
    }

    @Test
    void amppWithoutAnAmpShowsNoWarning() throws Exception {
        Ampp ampp = new Ampp();
        ampp.setId(2L);
        FakeAmppController controller = amppController(ampp, new FakeAmpController());

        controller.onToggleStatusClick("2", "false");

        assertFalse(controller.question.isStockRemaining());
    }
}
