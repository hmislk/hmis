package com.divudi.bean.channel;

import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.channel.SessionInstance;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The session payment pages must show the doctor who is paid (#26988).
 */
class ChannelSessionPaymentStaffTest {

    @Test
    void sessionDoctorThenSetupDoctorThenSelectedDoctor() {
        Staff sessionDoctor = new Staff();
        Staff selectedDoctor = new Staff();
        SessionInstance session = new SessionInstance();
        ChannelStaffPaymentBillController controller = new ChannelStaffPaymentBillController();

        assertNull(controller.getSessionPaymentStaff());

        controller.setCurrentStaff(selectedDoctor);
        controller.setSessionInstance(session);
        assertSame(selectedDoctor, controller.getSessionPaymentStaff());

        Staff setupDoctor = new Staff();
        ServiceSession setup = new ServiceSession();
        setup.setStaff(setupDoctor);
        session.setOriginatingSession(setup);
        assertSame(setupDoctor, controller.getSessionPaymentStaff());

        session.setStaff(sessionDoctor);
        assertSame(sessionDoctor, controller.getSessionPaymentStaff());
    }

    @Test
    void bothPagesShowThePaidDoctor() throws Exception {
        for (String page : new String[]{"channel_payment_session", "channel_payment_session_by_dates"}) {
            String xhtml = new String(Files.readAllBytes(Paths.get("src/main/webapp/channel/" + page + ".xhtml")),
                    StandardCharsets.UTF_8);
            assertTrue(xhtml.contains("channelStaffPaymentBillController.sessionPaymentStaff.person.nameWithTitle"), page);
            assertTrue(xhtml.contains("channelStaffPaymentBillController.sessionPaymentStaff.speciality.name"), page);
            assertFalse(xhtml.contains("originatingSession.staff"), page);
        }
    }
}
