package com.divudi.bean.channel;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.BillFeeFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ChannelFeeDueListTest {

    private final List<String> queries = new ArrayList<>();

    private ChannelStaffPaymentBillController controller() throws Exception {
        ChannelStaffPaymentBillController c = new ChannelStaffPaymentBillController();
        set(c, "billFeeFacade", new BillFeeFacade() {
            @Override
            public List<BillFee> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                queries.add(jpql);
                return new ArrayList<>();
            }

            @Override
            public List<BillFee> findByJpqlWithLeftJoinFetch(String jpql, Map<String, Object> parameters, TemporalType tt, String... paths) {
                queries.add(jpql);
                return new ArrayList<>();
            }
        });
        set(c, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key) {
                return false;
            }
        });
        return c;
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field f = ChannelStaffPaymentBillController.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    public void everyDueListQueryChecksTheFeeRow() throws Exception {
        ChannelStaffPaymentBillController c = controller();
        c.setSpeciality(new Speciality());
        c.setCurrentStaff(new Staff());
        c.setSessionInstance(new SessionInstance());
        c.calculateDueFees();
        c.calculateSessionDueFees();
        c.calculateSessionAllFees();
        c.calculateDueFeesAgency();
        assertEquals(6, queries.size());
        for (String jpql : queries) {
            assertTrue(jpql.contains(" and b.retired=false "), jpql);
        }
    }
}
