package com.divudi.bean.clinical;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #26840: verify FavouriteController's medicine type filter state
 * transitions and status summary text used by AJAX updates on
 * clinical_favourite_item_by_age.xhtml.
 */
class FavouriteControllerMedicineTypeFilterTest {

    @Test
    void selectedMedicineTypesTextMatchesToggleTransitions() {
        FavouriteController controller = new FavouriteController();

        assertEquals("All types selected", controller.getSelectedMedicineTypesText());
        assertEquals(4, controller.getSelectedMedicineTypesCount());

        controller.deselectAllMedicineTypes();
        assertFalse(controller.isIncludeVtm());
        assertFalse(controller.isIncludeAtm());
        assertFalse(controller.isIncludeVmp());
        assertFalse(controller.isIncludeAmp());
        assertEquals("No types selected", controller.getSelectedMedicineTypesText());
        assertEquals(0, controller.getSelectedMedicineTypesCount());

        controller.setIncludeAtm(true);
        assertEquals("ATM selected", controller.getSelectedMedicineTypesText());
        assertEquals(1, controller.getSelectedMedicineTypesCount());

        controller.setIncludeVtm(true);
        assertEquals("VTM, ATM selected", controller.getSelectedMedicineTypesText());
        assertEquals(2, controller.getSelectedMedicineTypesCount());

        controller.selectAllMedicineTypes();
        assertTrue(controller.isIncludeVtm());
        assertTrue(controller.isIncludeAtm());
        assertTrue(controller.isIncludeVmp());
        assertTrue(controller.isIncludeAmp());
        assertEquals("All types selected", controller.getSelectedMedicineTypesText());
    }
}
