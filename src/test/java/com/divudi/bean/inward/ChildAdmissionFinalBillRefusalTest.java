package com.divudi.bean.inward;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.service.AdmissionFinalBillCheck;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A baby admission is refused after the final bill of the mother's admission
 * is saved (#26407). The facade returns one prepared row.
 */
public class ChildAdmissionFinalBillRefusalTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();

    @BeforeEach
    void install() {
        faces.install();
    }

    @AfterEach
    void uninstall() {
        faces.uninstall();
    }

    private static PatientEncounterFacade facadeReturning(Object[] row, boolean fail) {
        return new PatientEncounterFacade() {
            @Override
            public List<?> findLightsByJpqlStrict(String jpql, Map<String, Object> parameters) {
                if (fail) {
                    throw new IllegalStateException("db down");
                }
                List<Object[]> l = new ArrayList<>();
                if (row != null) {
                    l.add(row);
                }
                return l;
            }
        };
    }

    private static PatientEncounter encounter() {
        PatientEncounter pe = new PatientEncounter();
        pe.setId(5L);
        return pe;
    }

    private static InwardBeanController bean(PatientEncounterFacade f) {
        InwardBeanController c = new InwardBeanController();
        c.patientEncounterFacade = f;
        return c;
    }

    private static AdmissionFinalBillCheck check(PatientEncounterFacade f) throws Exception {
        AdmissionFinalBillCheck c = new AdmissionFinalBillCheck();
        Field fld = AdmissionFinalBillCheck.class.getDeclaredField("patientEncounterFacade");
        fld.setAccessible(true);
        fld.set(c, f);
        return c;
    }

    // changes row: own final, own time, own person, own user, parent final, parent time, parent person, parent user, parent bht
    private static Object[] changesRow(Boolean parentFinal) {
        return new Object[]{false, null, null, null, parentFinal, new Date(0), "mia", null, "BHT7"};
    }

    // charges row: 0..10 as the query, 11..15 mother final bill
    private static Object[] chargesRow(Boolean parentFinal) {
        return new Object[]{false, null, null, null, null, false, null, null, false, null, null,
            parentFinal, new Date(0), "mia", null, "BHT7"};
    }

    @Test
    void changesRefusedWhenMotherFinalBillSaved() {
        assertTrue(bean(facadeReturning(changesRow(true), false)).refuseChangesAfterFinalBill(encounter()));
        assertTrue(faces.messages.get(0).startsWith("The final bill of the mother's admission BHT7 was saved by mia at "));
        assertTrue(faces.messages.get(0).endsWith(". You cannot change charges."));
    }

    @Test
    void changesAllowedWhenMotherNotFinalBilled() {
        assertFalse(bean(facadeReturning(changesRow(false), false)).refuseChangesAfterFinalBill(encounter()));
        assertFalse(bean(facadeReturning(changesRow(null), false)).refuseChangesAfterFinalBill(encounter()));
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void changesOwnFinalBillStillRefusedWithOwnMessage() {
        Object[] r = changesRow(true);
        r[0] = true;
        assertTrue(bean(facadeReturning(r, false)).refuseChangesAfterFinalBill(encounter()));
        assertTrue(faces.messages.get(0).startsWith("The final bill for this patient was saved"));
    }

    @Test
    void changesFailClosedOnReadFailure() {
        assertTrue(bean(facadeReturning(null, true)).refuseChangesAfterFinalBill(encounter()));
        assertEquals(AdmissionStateMessages.checkFailed(), faces.messages.get(0));
    }

    @Test
    void chargesRefusedWhenMotherFinalBillSaved() {
        assertTrue(bean(facadeReturning(chargesRow(true), false)).refuseChargesOnLatestState(encounter()));
        assertTrue(faces.messages.get(0).startsWith("The final bill of the mother's admission BHT7 was saved"));
        assertTrue(faces.messages.get(0).endsWith("You cannot add charges."));
    }

    @Test
    void chargesAllowedWhenMotherNotFinalBilledOrNoParent() {
        assertFalse(bean(facadeReturning(chargesRow(false), false)).refuseChargesOnLatestState(encounter()));
        assertFalse(bean(facadeReturning(chargesRow(null), false)).refuseChargesOnLatestState(encounter()));
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void chargesFailClosedOnMissingRow() {
        assertTrue(bean(facadeReturning(null, false)).refuseChargesOnLatestState(encounter()));
        assertEquals(AdmissionStateMessages.checkFailed(), faces.messages.get(0));
    }

    @Test
    void roomStepRefusedWhenMotherFinalBillSaved() throws Exception {
        assertTrue(check(facadeReturning(changesRow(true), false)).refuseAfterFinalBill(encounter(), "change the room"));
        assertTrue(faces.messages.get(0).startsWith("The final bill of the mother's admission BHT7 was saved by mia"));
        assertTrue(faces.messages.get(0).endsWith("You cannot change the room."));
    }

    @Test
    void roomStepMessageFallsBackToUserNameWhenPersonNameBlank() throws Exception {
        Object[] r = changesRow(true);
        r[6] = " ";
        r[7] = "usr";
        assertTrue(check(facadeReturning(r, false)).refuseAfterFinalBill(encounter(), "change the room"));
        assertTrue(faces.messages.get(0).contains("saved by usr at "));
        faces.messages.clear();
        Object[] own = changesRow(false);
        own[0] = true;
        own[1] = new Date(0);
        own[2] = "";
        own[3] = "usr2";
        assertTrue(check(facadeReturning(own, false)).refuseAfterFinalBill(encounter(), "change the room"));
        assertTrue(faces.messages.get(0).contains("saved by usr2 at "));
    }

    @Test
    void roomStepAllowedWhenMotherNotFinalBilledOrNoParent() throws Exception {
        assertFalse(check(facadeReturning(changesRow(false), false)).refuseAfterFinalBill(encounter(), "x"));
        assertFalse(check(facadeReturning(changesRow(null), false)).refuseAfterFinalBill(encounter(), "x"));
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void roomStepFailClosedOnReadFailure() throws Exception {
        assertTrue(check(facadeReturning(null, true)).refuseAfterFinalBill(encounter(), "remove a room"));
        assertEquals(AdmissionFinalBillCheck.checkFailedMessage("remove a room"), faces.messages.get(0));
    }

    @Test
    void motherMessageDropsMissingParts() {
        assertEquals("The final bill of the mother's admission was saved. You cannot add charges.",
                AdmissionStateMessages.motherFinalBillSaved(" ", null, null, "add charges"));
    }
}
