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

    @Test
    void failedReloadAfterRefusalStillRefusesAndLeavesEmptyLists() throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        java.lang.reflect.Field f = BhtSummeryController.class.getDeclaredField("admissionFinalBillCheck");
        f.setAccessible(true);
        f.set(c, new com.divudi.service.AdmissionFinalBillCheck() {
            @Override
            public boolean refuseAfterFinalBill(PatientEncounter encounter, String step) {
                return true;
            }
        });
        Admission a = new Admission();
        a.setId(1L);
        // No facade is set, so the reload throws a NullPointerException.
        c.setPatientEncounter(a);
        java.lang.reflect.Method m = BhtSummeryController.class
                .getDeclaredMethod("refuseRoomStepAfterFinalBill", String.class);
        m.setAccessible(true);

        assertEquals(Boolean.TRUE, m.invoke(c, "change the room"));
        assertNotNull(c.getPatientRooms());
        assertEquals(0, c.getPatientRooms().size());
        assertSame(a, c.getPatientEncounter());
        assertEquals(0, c.getChildPatientEncouters().size());
    }

    @Test
    void roomChangePageFailedReloadKeepsSelectedAdmission() throws Exception {
        BhtSummeryController summary = new BhtSummeryController();
        Admission a = new Admission();
        a.setId(1L);
        summary.setPatientEncounter(a);
        RoomChangeController rc = new RoomChangeController();
        rc.bhtSummeryController = summary;
        rc.setInwardBean(new InwardBeanController() {
            @Override
            public PatientEncounter reloadAdmission(PatientEncounter pe) {
                throw new IllegalStateException("reload failed");
            }
        });
        PatientRoom pr = new PatientRoom();
        pr.setPatientEncounter(a);
        java.lang.reflect.Method m = RoomChangeController.class
                .getDeclaredMethod("reloadAfterRefusal", PatientRoom.class);
        m.setAccessible(true);

        m.invoke(rc, pr);

        assertSame(a, summary.getPatientEncounter());
        assertNotNull(summary.getPatientRooms());
        assertEquals(0, summary.getPatientRooms().size());
    }
}
