package com.divudi.bean.channel;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.ConfigOptionController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.OptionScope;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.UserPreference;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.SmsFacade;
import com.divudi.ejb.SmsManagerEjb;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ChannelScheduleTimeChangeSmsTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final List<Sms> created = new ArrayList<>();
    private final List<Sms> edited = new ArrayList<>();
    private final List<Sms> sent = new ArrayList<>();

    @BeforeEach
    public void installFaces() {
        faces.install();
    }

    @AfterEach
    public void removeFaces() {
        faces.uninstall();
    }

    @Test
    public void emptyTemplate_sendsDefaultTextAsTimeChangeSms() throws Exception {
        Sms sms = send("   ");

        assertEquals("Your appointment No. 7 with Dr.Silva on 2026-01-05, at 09:00 time changed to 10:30.",
                sms.getSendingMessage());
        assertEquals(MessageType.ChannelTimeDateChange, sms.getSmsType());
        assertTrue(sms.getSentSuccessfully());
        assertEquals(Collections.singletonList(sms), edited);
    }

    @Test
    public void configuredTemplate_isUsed() throws Exception {
        assertEquals("No 7 now at 10:30", send("No {serial_no} now at {newTime}").getSendingMessage());
    }

    @Test
    public void patientWithoutNumber_getsNoSms() throws Exception {
        run("No {serial_no}", "");

        assertTrue(created.isEmpty());
        assertTrue(edited.isEmpty());
        assertTrue(sent.isEmpty());
    }

    private Sms send(String template) throws Exception {
        run(template, "0700000000");

        assertEquals(1, created.size());
        return created.get(0);
    }

    private void run(String template, String mobile) throws Exception {
        Person doctor = new Person();
        doctor.setName("Silva");
        Staff staff = new Staff();
        staff.setPerson(doctor);

        SessionInstance si = new SessionInstance();
        si.setOriginatingSession(new ServiceSession());

        BillSession bs = new BillSession();
        bs.setStaff(staff);
        bs.setSessionInstance(si);
        bs.setSerialNo(7);

        Person person = new Person();
        person.setName("Test Patient");
        person.setMobile(mobile);
        Patient patient = new Patient();
        patient.setPerson(person);
        Bill bill = new BilledBill();
        bill.setPatient(patient);
        bill.setSingleBillSession(bs);
        bs.setBill(bill);

        ChannelScheduleController c = new ChannelScheduleController() {
            @Override
            public void fillBillSessions() {
                setBillSessions(Collections.singletonList(bs));
            }
        };
        c.configOptionController = new ConfigOptionController() {
            @Override
            public String getLongTextValueByKey(String key, OptionScope scope, Institution institution, Department department, WebUser webUser) {
                return template;
            }
        };
        c.setSessionController(new SessionController() {
            private final WebUser user = new WebUser();
            private final UserPreference preference = new UserPreference();

            @Override
            public WebUser getLoggedUser() {
                return user;
            }

            @Override
            public UserPreference getApplicationPreference() {
                return preference;
            }
        });
        c.setSmsFacade(new SmsFacade() {
            @Override
            public void create(Sms sms) {
                created.add(sms);
            }

            @Override
            public void edit(Sms sms) {
                edited.add(sms);
            }
        });
        inject(c, "smsManager", new SmsManagerEjb() {
            @Override
            public boolean claimQueuedSms(Sms sms) {
                sms.setPending(false);
                return true;
            }

            @Override
            public void writeBatchResult(Sms sms) {
                edited.add(sms);
            }

            @Override
            public boolean sendSms(Sms sms) {
                sent.add(sms);
                return true;
            }
        });
        c.setSessionInstanceOldDayMonthFormatted("2026-01-05");
        c.setSessionInstanceOldTimeFormatted("09:00");
        c.setUpdatedSessionStartTimeFormatted("10:30");
        c.setUpdatedSessionDateFormatted("2026-01-05");

        c.sendSmsOnChannelAppointmentTimeChange();
    }

    private static void inject(ChannelScheduleController c, String name, Object value) throws Exception {
        Field f = ChannelScheduleController.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(c, value);
    }
}
