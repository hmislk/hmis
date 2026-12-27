package com.divudi.bean.channel;

import com.divudi.core.entity.BilledBill;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The staff booking report menu buttons call makeNull(). The bean is session
 * scoped, so rows of the last report must not stay (#27285).
 */
public class ChannelReportTemplateControllerMakeNullTest {

    @Test
    public void makeNull_clearsRowsOfTheLastReport() {
        ChannelReportTemplateController controller = new ChannelReportTemplateController();
        controller.setChannelBills(Collections.singletonList(new BilledBill()));
        controller.setStaffBookingWithCounts(Collections.singletonList(controller.new StaffBookingWithCount()));

        controller.makeNull();

        assertNull(controller.getChannelBills());
        assertNull(controller.getStaffBookingWithCounts());
    }
}
