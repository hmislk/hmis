package com.divudi.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.lab.TestHistoryType;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.lab.LabTestHistory;
import com.divudi.core.facade.lab.LabTestHistoryFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The lab history of a failed SMS shows a fixed text that fits the 255-character comment column (#27089). */
class LabTestHistoryServiceCommentTest {

    @Test
    void historyShowsFixedTextNotTheGatewayAnswer() throws Exception {
        List<LabTestHistory> saved = new ArrayList<>();
        LabTestHistoryService service = new LabTestHistoryService();
        Field f = LabTestHistoryService.class.getDeclaredField("labTestHistoryFacade");
        f.setAccessible(true);
        f.set(service, new LabTestHistoryFacade() {
            @Override
            public void create(LabTestHistory entity) {
                saved.add(entity);
            }
        });
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 2000; i++) {
            sb.append('e');
        }
        service.addSentSMSFailureHistory(null, null, new Sms(), sb.toString());
        assertEquals(1, saved.size());
        assertEquals(LabTestHistoryService.SMS_FAILURE_COMMENT, saved.get(0).getComment());
        assertTrue(saved.get(0).getComment().length() <= 255);
        assertEquals(TestHistoryType.SENT_SMS_FAIL, saved.get(0).getTestHistoryType());
    }

    @Test
    void shortAndMissingTextsAreKept() {
        assertEquals("abc", LabTestHistoryService.fitComment("abc"));
        assertNull(LabTestHistoryService.fitComment(null));
    }
}
