package com.divudi.service.channel;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelSettlePaymentRowsTest {

    private final Institution institution = new Institution();
    private final Institution company = new Institution();
    private final Institution bank = new Institution();
    private final Department department = new Department();
    private final WebUser user = new WebUser();

    private static ComponentDetail part(PaymentMethod method) {
        ComponentDetail cd = new ComponentDetail();
        cd.setPaymentMethod(method);
        return cd;
    }

    private static PaymentMethodData split(ComponentDetail... parts) {
        PaymentMethodData data = new PaymentMethodData();
        for (ComponentDetail cd : parts) {
            data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(cd);
        }
        return data;
    }

    private void assertNoSplitDetails(PaymentMethodData data) {
        ChannelCreditSettleException e = assertThrows(ChannelCreditSettleException.class,
                () -> ChannelSettlePaymentRows.splitRows(data, company, institution, department, user));
        assertEquals(ChannelSettlePaymentRows.NO_SPLIT_DETAILS_MESSAGE, e.getMessage());
    }

    @Test
    void thePageMethodSelectsSplitRows() {
        assertTrue(ChannelSettlePaymentRows.usesSplitRows(PaymentMethod.Cash, PaymentMethod.MultiplePaymentMethods));
        assertFalse(ChannelSettlePaymentRows.usesSplitRows(PaymentMethod.MultiplePaymentMethods, PaymentMethod.Cash));
        assertFalse(ChannelSettlePaymentRows.usesSplitRows(PaymentMethod.MultiplePaymentMethods, null));
    }

    @Test
    void splitWithoutDetailsIsRefused() {
        assertNoSplitDetails(null);
        assertNoSplitDetails(new PaymentMethodData());
        assertNoSplitDetails(split(part(PaymentMethod.Cash), null));
        assertNoSplitDetails(split(part(null)));
    }

    @Test
    void eachPartKeepsItsMethodAmountAndDetails() {
        ComponentDetail cash = part(PaymentMethod.Cash);
        cash.getPaymentMethodData().getCash().setTotalValue(300.0);
        ComponentDetail card = part(PaymentMethod.Card);
        card.getPaymentMethodData().getCreditCard().setTotalValue(500.0);
        card.getPaymentMethodData().getCreditCard().setNo("1234");
        card.getPaymentMethodData().getCreditCard().setInstitution(bank);
        ComponentDetail online = part(PaymentMethod.OnlineSettlement);
        online.getPaymentMethodData().getOnlineSettlement().setTotalValue(200.0);

        List<Payment> rows = ChannelSettlePaymentRows.splitRows(split(cash, card, online), company, institution, department, user);

        assertEquals(3, rows.size());
        assertEquals(PaymentMethod.Cash, rows.get(0).getPaymentMethod());
        assertEquals(300.0, rows.get(0).getPaidValue());
        assertEquals(500.0, rows.get(1).getPaidValue());
        assertEquals("1234", rows.get(1).getCreditCardRefNo());
        assertSame(bank, rows.get(1).getBank());
        assertEquals(200.0, rows.get(2).getPaidValue());
        for (Payment p : rows) {
            assertNull(p.getId());
            assertNull(p.getBill());
            assertSame(institution, p.getInstitution());
            assertSame(department, p.getDepartment());
            assertSame(user, p.getCreater());
        }
    }

    @Test
    void singleRowFollowsTheSettleMethod() {
        PaymentMethodData data = new PaymentMethodData();
        data.getCreditCard().setNo("1234");
        data.getCreditCard().setInstitution(bank);
        for (PaymentMethod method : PaymentMethod.values()) {
            List<Payment> rows = ChannelSettlePaymentRows.singleRow(method, data, company, institution, department, user);
            assertEquals(1, rows.size());
            assertEquals(method, rows.get(0).getPaymentMethod());
        }
        Payment card = ChannelSettlePaymentRows.singleRow(PaymentMethod.Card, data, company, institution, department, user).get(0);
        assertEquals("1234", card.getCreditCardRefNo());
        assertSame(bank, card.getBank());
        Payment credit = ChannelSettlePaymentRows.singleRow(PaymentMethod.Credit, data, company, institution, department, user).get(0);
        assertSame(company, credit.getInstitution());
        Payment cash = ChannelSettlePaymentRows.singleRow(PaymentMethod.Cash, data, company, institution, department, user).get(0);
        assertSame(institution, cash.getInstitution());
    }

    @Test
    void pageSingleRowTakesTheAgencyForAgentOnlyAndTheSlipDetails() {
        PaymentMethodData data = new PaymentMethodData();
        Date slipDate = new Date();
        data.getSlip().setInstitution(bank);
        data.getSlip().setDate(slipDate);
        for (PaymentMethod method : PaymentMethod.values()) {
            Payment p = ChannelSettlePaymentRows.pageSingleRow(method, data, company, institution, department, user).get(0);
            assertEquals(method, p.getPaymentMethod());
            assertSame(method == PaymentMethod.Agent ? company : institution, p.getInstitution());
        }
        Payment slip = ChannelSettlePaymentRows.pageSingleRow(PaymentMethod.Slip, data, company, institution, department, user).get(0);
        assertSame(bank, slip.getBank());
        assertEquals(slipDate, slip.getRealizedAt());
    }
}
