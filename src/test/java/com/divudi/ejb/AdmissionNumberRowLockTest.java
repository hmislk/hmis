package com.divudi.ejb;

import com.divudi.core.entity.inward.AdmissionNumber;
import com.divudi.core.facade.AdmissionNumberFacade;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The BHT / OPD card counter row is read under a database row lock (#26694),
 * so two app servers on one database cannot give the same number.
 */
public class AdmissionNumberRowLockTest {

    /** Records the ids locked and returns a fresh copy, as a database read would. */
    private static class LockRecordingFacade extends AdmissionNumberFacade {

        final List<Object> lockedIds = new ArrayList<>();
        AdmissionNumber lockedRow;

        @Override
        public AdmissionNumber findWithLock(Object id) {
            lockedIds.add(id);
            return lockedRow;
        }
    }

    private static BillNumberGenerator generatorWith(AdmissionNumberFacade facade) {
        BillNumberGenerator generator = new BillNumberGenerator();
        generator.admissionNumberFacade = facade;
        return generator;
    }

    @Test
    void savedRowIsReadAgainUnderTheRowLock() {
        LockRecordingFacade facade = new LockRecordingFacade();
        AdmissionNumber seen = new AdmissionNumber();
        seen.setId(7L);
        seen.setLastAdmissionNumber(10L);
        AdmissionNumber fresh = new AdmissionNumber();
        fresh.setId(7L);
        fresh.setLastAdmissionNumber(11L);
        facade.lockedRow = fresh;

        AdmissionNumber result = generatorWith(facade).lockCounterRow(seen);

        assertEquals(1, facade.lockedIds.size());
        assertEquals(7L, facade.lockedIds.get(0));
        // The counter value comes from the locked read, not from the earlier read.
        assertSame(fresh, result);
        assertEquals(11L, result.getLastAdmissionNumber());
    }

    @Test
    void unsavedRowAndNullAreNotLocked() {
        LockRecordingFacade facade = new LockRecordingFacade();
        BillNumberGenerator generator = generatorWith(facade);
        AdmissionNumber unsaved = new AdmissionNumber();

        assertSame(unsaved, generator.lockCounterRow(unsaved));
        assertNull(generator.lockCounterRow(null));
        assertTrue(facade.lockedIds.isEmpty());
    }

    @Test
    void rowGoneUnderTheLockGivesNull() {
        LockRecordingFacade facade = new LockRecordingFacade();
        AdmissionNumber seen = new AdmissionNumber();
        seen.setId(9L);

        assertNull(generatorWith(facade).lockCounterRow(seen));
        assertEquals(1, facade.lockedIds.size());
    }
}
