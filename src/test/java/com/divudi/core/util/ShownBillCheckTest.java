package com.divudi.core.util;

import com.divudi.core.entity.Bill;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * refuse() is matches() plus a JSF message, so these tests cover matches(),
 * which needs no FacesContext.
 */
class ShownBillCheckTest {

    private static Bill bill(Long id) {
        Bill b = new Bill();
        b.setId(id);
        return b;
    }

    @Test
    void sameIdMatches() {
        assertTrue(ShownBillCheck.matches(5L, bill(5L)));
    }

    @Test
    void otherIdIsRefused() {
        assertFalse(ShownBillCheck.matches(5L, bill(6L)));
    }

    @Test
    void missingShownIdIsRefused() {
        assertFalse(ShownBillCheck.matches(null, bill(5L)));
    }

    @Test
    void missingSessionBillIsRefused() {
        assertFalse(ShownBillCheck.matches(5L, null));
        assertFalse(ShownBillCheck.matches(5L, bill(null)));
    }
}
