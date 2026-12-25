package com.divudi.core.util;

import com.divudi.core.entity.Bill;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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

    @Test
    void parseShownBillIdReadsNumber() {
        assertEquals(Long.valueOf(42L), ShownBillCheck.parseShownBillId("42"));
        assertEquals(Long.valueOf(42L), ShownBillCheck.parseShownBillId(" 42 "));
    }

    @Test
    void parseShownBillIdGivesNullForBadValues() {
        assertNull(ShownBillCheck.parseShownBillId(null));
        assertNull(ShownBillCheck.parseShownBillId(""));
        assertNull(ShownBillCheck.parseShownBillId("   "));
        assertNull(ShownBillCheck.parseShownBillId("abc"));
        assertNull(ShownBillCheck.parseShownBillId("12x"));
    }

    @Test
    void parsedOtherIdIsRefused() {
        assertFalse(ShownBillCheck.matches(ShownBillCheck.parseShownBillId("7"), bill(5L)));
        assertTrue(ShownBillCheck.matches(ShownBillCheck.parseShownBillId("5"), bill(5L)));
    }

    @Test
    void restoreKeepsSessionObjectAndPutsBackStoredComment() {
        Bill session = bill(5L);
        session.setComments("typed on the old page");
        Bill stored = bill(5L);
        stored.setComments("stored comment");
        Bill before = session;

        ShownBillCheck.restoreStoredValues(session, stored);

        assertSame(before, session);
        assertEquals("stored comment", session.getComments());
    }

    @Test
    void restoreWithNoStoredCopyChangesNothing() {
        Bill session = bill(5L);
        session.setComments("kept");
        ShownBillCheck.restoreStoredValues(session, null);
        assertEquals("kept", session.getComments());
        ShownBillCheck.restoreStoredValues(null, bill(5L));
    }
}
