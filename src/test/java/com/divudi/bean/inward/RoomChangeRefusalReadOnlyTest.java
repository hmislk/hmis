package com.divudi.bean.inward;

import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.inward.PatientRoom;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * A refused room step shows the rooms from read-only fetches. The room list is
 * never left null, because its getter would recalculate and save rooms (#26407).
 */
public class RoomChangeRefusalReadOnlyTest {

    private static class FakeBean extends InwardBeanController {
        int roomFetches;
        final List<PatientRoom> rooms = new ArrayList<>();

        @Override
        public List<PatientEncounter> fetchChildPatientEncounter(PatientEncounter pe) {
            return new ArrayList<>();
        }

        @Override
        public List<PatientRoom> fetchPatientRoomAll(PatientEncounter pe, List<PatientEncounter> cpts) {
            roomFetches++;
            return rooms;
        }
    }

    @Test
    void refusalLoadsRoomsReadOnlyAndNeverLeavesNull() {
        BhtSummeryController c = new BhtSummeryController();
        FakeBean bean = new FakeBean();
        bean.rooms.add(new PatientRoom());
        c.setInwardBean(bean);
        Admission fresh = new Admission();

        c.showAdmissionRoomsReadOnly(fresh);

        assertSame(fresh, c.getPatientEncounter());
        assertEquals(1, bean.roomFetches);
        // getPatientRooms() would call the recalculating createPatientRooms() on null;
        // with the bean fake that would throw, so a plain return proves no recalculation.
        assertNotNull(c.getPatientRooms());
        assertEquals(1, c.getPatientRooms().size());
        assertEquals(1, bean.roomFetches);
    }

    @Test
    void nullAdmissionGivesEmptyListsNotNull() {
        BhtSummeryController c = new BhtSummeryController();
        c.showAdmissionRoomsReadOnly(null);
        assertNotNull(c.getPatientRooms());
        assertEquals(0, c.getPatientRooms().size());
    }
}
