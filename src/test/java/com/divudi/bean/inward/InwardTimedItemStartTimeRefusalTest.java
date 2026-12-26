package com.divudi.bean.inward;

import com.divudi.core.entity.PatientItem;
import java.util.Date;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A timed service update with no Start Time is refused (#27213). */
public class InwardTimedItemStartTimeRefusalTest {

    @Test
    void nullStartTimeIsRefused() {
        PatientItem pi = new PatientItem();
        pi.setToTime(new Date());
        assertTrue(InwardTimedItemController.isStartTimeMissing(pi));
    }

    @Test
    void startTimeSetIsAccepted() {
        PatientItem pi = new PatientItem();
        pi.setFromTime(new Date());
        assertFalse(InwardTimedItemController.isStartTimeMissing(pi));
    }

    @Test
    void runningServiceWithNoStoppedTimeIsAccepted() {
        PatientItem pi = new PatientItem();
        pi.setFromTime(new Date());
        pi.setToTime(null);
        assertFalse(InwardTimedItemController.isStartTimeMissing(pi));
    }
}
