package com.divudi.bean.inward;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ChargeItemTotal;
import com.divudi.core.data.dataStructure.CreditCompanyAllocation;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.EncounterCreditCompany;
import com.divudi.core.facade.EncounterCreditCompanyFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.util.InterimBillDiscount;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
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

/**
 * The credit company split on the Final Bill is rebuilt after the item discounts and the
 * kept interim discount are settled, so it matches the final due (#26526).
 */
class BhtSummeryControllerInterimDiscountSplitTest {

    private static class StubConfig extends ConfigOptionApplicationController {
        @Override
        public Boolean getBooleanValueByKey(String key) {
            return InterimBillDiscount.OPTION_KEY.equals(key);
        }

        @Override
        public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
            return InterimBillDiscount.OPTION_KEY.equals(key);
        }

        @Override
        public boolean isInwardChargeTypeDiscountable(InwardChargeType type) {
            return type != InwardChargeType.ComputedVAT;
        }

        @Override
        public double getInwardVatPercentage(InwardChargeType type) {
            return 0.0;
        }
    }

    private static class StubInwardBean extends InwardBeanController {
        @Override
        public double getPaidByPatientValue(PatientEncounter patientEncounter) {
            return 0.0;
        }

        @Override
        public double getPaidByCompanyValue(PatientEncounter patientEncounter) {
            return 0.0;
        }
    }

    private static class StubEncounterFacade extends PatientEncounterFacade {
        @Override
        public int updateByJpql(String jpql, Map<String, Object> parameters) {
            return 1;
        }
    }

    private static class StubCreditCompanyFacade extends EncounterCreditCompanyFacade {
        @Override
        public List<EncounterCreditCompany> findByJpql(String jpql, Map<String, Object> parameters) {
            return new ArrayList<>();
        }
    }

    /** Only the error message call is used; messages are dropped. */
    private static class QuietFacesContext extends FacesContext {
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
        @Override public void addMessage(String clientId, FacesMessage message) { }
        @Override public void release() { setCurrentInstance(null); }
        @Override public void renderResponse() { }
        @Override public void responseComplete() { }
    }

    private FacesContext faces;

    @BeforeEach
    void setUp() {
        faces = new QuietFacesContext();
    }

    @AfterEach
    void tearDown() {
        faces.release();
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = BhtSummeryController.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private BhtSummeryController controller(double charges, double itemDiscounts, double interimDiscount) throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        PatientEncounter pe = new PatientEncounter();
        pe.setId(1L);
        pe.setPaymentMethod(PaymentMethod.Credit);
        pe.setCreditCompany(new Institution());
        pe.setInterimBillDiscount(interimDiscount);
        set(c, "patientEncounter", pe);
        set(c, "configOptionApplicationController", new StubConfig());
        set(c, "inwardBean", new StubInwardBean());
        set(c, "patientEncounterFacade", new StubEncounterFacade());
        set(c, "encounterCreditCompanyFacade", new StubCreditCompanyFacade());
        set(c, "sessionController", new SessionController());
        ChargeItemTotal row = new ChargeItemTotal();
        row.setInwardChargeType(InwardChargeType.RoomCharges);
        row.setTotal(charges);
        row.setAdjustedTotal(charges);
        List<ChargeItemTotal> rows = new ArrayList<>();
        rows.add(row);
        set(c, "chargeItemTotals", rows);
        set(c, "billLevelDiscount", interimDiscount);
        // The split as createTables() built it, before the item discounts were applied.
        c.setPageEncounterId(pe.getId());
        c.updateTotal();
        // Then calculateDiscount() puts the item discounts on the rows.
        row.setDiscount(itemDiscounts);
        return c;
    }

    private static double due(BhtSummeryController c) throws Exception {
        Field f = BhtSummeryController.class.getDeclaredField("due");
        f.setAccessible(true);
        return f.getDouble(c);
    }

    private static double companyAllocationTotal(BhtSummeryController c) {
        double sum = 0;
        for (CreditCompanyAllocation a : c.getCreditCompanyAllocations()) {
            sum += a.getAllocatedAmount();
        }
        return sum;
    }

    @Test
    void splitFollowsFinalDueWhenInterimDiscountIsDropped() throws Exception {
        // Charges 100, item discounts 50, interim discount 60: together above the charges,
        // so the interim discount is dropped and the due is 50.
        BhtSummeryController c = controller(100.0, 50.0, 60.0);
        c.recalculateTotalsAndSplitAfterDiscount();
        assertEquals(0.0, c.getBillLevelDiscount(), 0.001);
        assertEquals(50.0, due(c), 0.001);
        assertEquals(50.0, companyAllocationTotal(c), 0.001);
    }

    @Test
    void splitFollowsFinalDueWhenInterimDiscountIsKept() throws Exception {
        // Charges 100, item discounts 10, interim discount 60: kept, due 30.
        BhtSummeryController c = controller(100.0, 10.0, 60.0);
        c.recalculateTotalsAndSplitAfterDiscount();
        assertEquals(60.0, c.getBillLevelDiscount(), 0.001);
        assertEquals(30.0, due(c), 0.001);
        assertEquals(30.0, companyAllocationTotal(c), 0.001);
    }
}
