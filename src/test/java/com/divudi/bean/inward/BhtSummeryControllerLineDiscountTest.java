package com.divudi.bean.inward;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.EnumController;
import com.divudi.core.data.dataStructure.ChargeItemTotal;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.util.InwardFinalBillPrintAmounts;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import javax.faces.application.Application;
import javax.faces.application.FacesMessage;
import javax.faces.component.UIViewRoot;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.faces.context.ResponseStream;
import javax.faces.context.ResponseWriter;
import javax.faces.render.RenderKit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Line comment rule, comments kept on a rebuild, and the opt-in discounted line print. */
class BhtSummeryControllerLineDiscountTest {

    private static class StubConfig extends ConfigOptionApplicationController {
        private final Set<String> on = new HashSet<>();

        @Override
        public Boolean getBooleanValueByKey(String key) {
            return on.contains(key);
        }

        @Override
        public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
            return on.contains(key);
        }
    }

    /** Only the error message call is used; it keeps the text. */
    private class QuietFacesContext extends FacesContext {
        QuietFacesContext() {
            setCurrentInstance(this);
        }

        @Override public Application getApplication() { return null; }
        @Override public Iterator<String> getClientIdsWithMessages() { return null; }
        @Override public ExternalContext getExternalContext() { return null; }
        @Override public FacesMessage.Severity getMaximumSeverity() { return null; }
        @Override public Iterator<FacesMessage> getMessages() { return null; }
        @Override public Iterator<FacesMessage> getMessages(String clientId) { return null; }
        @Override public RenderKit getRenderKit() { return null; }
        @Override public boolean getRenderResponse() { return false; }
        @Override public boolean getResponseComplete() { return false; }
        @Override public ResponseStream getResponseStream() { return null; }
        @Override public void setResponseStream(ResponseStream responseStream) { }
        @Override public ResponseWriter getResponseWriter() { return null; }
        @Override public void setResponseWriter(ResponseWriter responseWriter) { }
        @Override public UIViewRoot getViewRoot() { return null; }
        @Override public void setViewRoot(UIViewRoot root) { }
        @Override public void addMessage(String clientId, FacesMessage message) {
            messages.add(message.getSummary() + " " + message.getDetail());
        }
        @Override public void release() { setCurrentInstance(null); }
        @Override public void renderResponse() { }
        @Override public void responseComplete() { }
    }

    private final StubConfig config = new StubConfig();
    private final List<String> messages = new ArrayList<>();
    private BhtSummeryController c;
    private FacesContext faces;

    @BeforeEach
    void setUp() throws Exception {
        faces = new QuietFacesContext();
        c = new BhtSummeryController() {
            @Override
            boolean isStillOnEncounter(Long startedEncounterId, String where) {
                return true;
            }
        };
        set("configOptionApplicationController", config);
    }

    @AfterEach
    void tearDown() {
        faces.release();
    }

    private void set(String field, Object value) throws Exception {
        Field f = BhtSummeryController.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(c, value);
    }

    private static ChargeItemTotal row(InwardChargeType type, double typeDiscount, String comment) {
        ChargeItemTotal r = new ChargeItemTotal();
        r.setInwardChargeType(type);
        r.setTotal(7500);
        r.setChargeTypeDiscount(typeDiscount);
        r.setComments(comment);
        return r;
    }

    private void rows(ChargeItemTotal... rows) throws Exception {
        set("chargeItemTotals", new ArrayList<>(Arrays.asList(rows)));
    }

    private boolean refused() throws Exception {
        Method m = BhtSummeryController.class.getDeclaredMethod("lineDiscountCommentMissing", String.class);
        m.setAccessible(true);
        try {
            return (Boolean) m.invoke(c, "settling");
        } catch (InvocationTargetException e) {
            throw new AssertionError(e.getCause());
        }
    }

    @Test
    void optionOffNeverRefuses() throws Exception {
        rows(row(InwardChargeType.AdmissionFee, 500, null));
        assertFalse(refused());
    }

    @Test
    void refusesAndNamesOnlyTheLinesWithoutAComment() throws Exception {
        config.on.add(BhtSummeryController.LINE_DISCOUNT_COMMENT_REQUIRED_KEY);
        rows(row(InwardChargeType.AdmissionFee, 500, "  "),
                row(InwardChargeType.LinenCharges, 100, "Approved"),
                row(InwardChargeType.ProfessionalCharge, 100, null),
                row(InwardChargeType.Laboratory, 0, null));
        assertTrue(refused());
        String text = String.join(" ", messages);
        assertTrue(text.contains(InwardChargeType.AdmissionFee.getLabel()), text);
        assertTrue(text.contains(InwardChargeType.ProfessionalCharge.getLabel()), text);
        assertFalse(text.contains(InwardChargeType.LinenCharges.getLabel()), text);
        assertFalse(text.contains(InwardChargeType.Laboratory.getLabel()), text);
    }

    @Test
    void acceptsWhenEveryDiscountedLineHasAComment() throws Exception {
        config.on.add(BhtSummeryController.LINE_DISCOUNT_COMMENT_REQUIRED_KEY);
        rows(row(InwardChargeType.AdmissionFee, 500, "Approved"), row(InwardChargeType.Laboratory, 0, null));
        assertFalse(refused());
    }

    @Test
    void rebuildKeepsTypedDiscountAndComment() throws Exception {
        EnumController enums = new EnumController() {
            @Override
            public InwardChargeType[] getInwardChargeTypesForSetting() {
                return new InwardChargeType[]{InwardChargeType.AdmissionFee, InwardChargeType.LinenCharges};
            }
        };
        set("enumController", enums);
        rows(row(InwardChargeType.AdmissionFee, 500, "Approved"), row(InwardChargeType.LinenCharges, 0, null));
        Method m = BhtSummeryController.class.getDeclaredMethod("createChargeItemTotalsUnderLock");
        m.setAccessible(true);
        assertTrue((Boolean) m.invoke(c));
        Field f = BhtSummeryController.class.getDeclaredField("chargeItemTotals");
        f.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<ChargeItemTotal> rebuilt = (List<ChargeItemTotal>) f.get(c);
        assertEquals(500.0, rebuilt.get(0).getChargeTypeDiscount());
        assertEquals("Approved", rebuilt.get(0).getComments());
        assertEquals(null, rebuilt.get(1).getComments());
    }

    @Test
    void printChangesOnlyWithTheOptionOn() {
        BillItem line = new BillItem();
        line.setInwardChargeType(InwardChargeType.AdmissionFee);
        line.setAdjustedValue(7500);
        line.setChargeTypeDiscount(500);
        Bill bill = new BilledBill();
        bill.setBillItems(new ArrayList<>(Arrays.asList(line)));
        bill.setDiscount(500);
        line.setBill(bill);

        assertEquals(7500.0, c.printedLineAmount(line));
        assertEquals(500.0, c.printedBillAmount(bill, 500));

        config.on.add(InwardFinalBillPrintAmounts.OPTION_KEY);
        assertEquals(7000.0, c.printedLineAmount(line));
        assertEquals(0.0, c.printedBillAmount(bill, 500));
        assertEquals(7500.0, line.getAdjustedValue(), "the saved value does not change");
    }

    @Test
    void tableIsRefreshedOnlyWhenItsRowsChanged() {
        ChargeItemTotal a = new ChargeItemTotal();
        ChargeItemTotal b = new ChargeItemTotal();
        List<ChargeItemTotal> before = Arrays.asList(a, b);
        assertTrue(BhtSummeryController.sameRows(before, Arrays.asList(b, a)), "sorted");
        assertFalse(BhtSummeryController.sameRows(before, Arrays.asList(a)), "VAT row removed");
        assertFalse(BhtSummeryController.sameRows(before, Arrays.asList(a, b, new ChargeItemTotal())), "VAT row added");
        assertFalse(BhtSummeryController.sameRows(before, Arrays.asList(new ChargeItemTotal(), new ChargeItemTotal())), "reloaded");
    }
}
