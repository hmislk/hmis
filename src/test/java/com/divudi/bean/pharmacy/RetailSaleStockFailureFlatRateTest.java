package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.SessionController;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.ItemBatch;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.ejb.PharmacyBean;
import com.divudi.service.AuditService;
import com.divudi.service.FlatRateDiscountService;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Issue #26591: a line fails on stock while a retail sale is settled. A flat
 * rate bill keeps the rates quoted before Settle, so the net total cannot rise
 * above the amount tendered.
 */
class RetailSaleStockFailureFlatRateTest {

    private final RecordingFacesContext facesContext = new RecordingFacesContext();

    @BeforeEach
    void setUp() {
        facesContext.install();
    }

    @AfterEach
    void tearDown() {
        facesContext.uninstall();
    }

    // Above 5000 gives 50%; at or below 5000 gives nothing.
    private static class TwoStepRates extends FlatRateDiscountService {

        boolean flatRate = true;
        int rangesChosen;

        @Override
        public boolean isFlatRateApplied(PaymentScheme scheme) {
            return flatRate;
        }

        @Override
        public void applyToRetailLines(Collection<BillItem> lines, PaymentScheme scheme,
                com.divudi.core.data.PaymentMethod paymentMethod) {
            rangesChosen++;
            double whole = lines.stream().mapToDouble(BillItem::getGrossValue).sum();
            double fraction = whole > 5000 ? 0.5 : 0.0;
            for (BillItem line : lines) {
                line.setPriceMatrix(new PaymentSchemeDiscount());
                line.setDiscountRate(line.getRate() * fraction);
                line.setNetRate(line.getRate() - line.getDiscountRate());
                line.setDiscount(line.getGrossValue() * fraction);
                line.setNetValue(line.getGrossValue() - line.getDiscount());
            }
        }
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        field(target.getClass(), name).set(target, value);
    }

    // A line as the screen shows it before Settle: quantity 1, 50% off.
    private static BillItem line(double rate) {
        ItemBatch batch = new ItemBatch();
        batch.setItem(new Amp());
        batch.setRetailsaleRate(rate);
        Stock stock = new Stock();
        stock.setItemBatch(batch);
        BillItem line = new BillItem();
        line.setItem(batch.getItem());
        PharmaceuticalBillItem pharmaceutical = new PharmaceuticalBillItem();
        pharmaceutical.setBillItem(line);
        pharmaceutical.setStock(stock);
        pharmaceutical.setQty(-1.0);
        line.setPharmaceuticalBillItem(pharmaceutical);
        line.setQty(1.0);
        line.setRate(rate);
        line.setDiscountRate(rate / 2);
        line.setNetRate(rate / 2);
        line.setGrossValue(rate);
        line.setDiscount(rate / 2);
        line.setNetValue(rate / 2);
        return line;
    }

    // Runs the stock step of a settle in which the second line has no stock left.
    private static Bill deductStock(Object controller, FlatRateDiscountService rates, BillItem kept, BillItem failing)
            throws Exception {
        inject(controller, "flatRateDiscountService", rates);
        inject(controller, "sessionController", new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return new WebUser();
            }

            @Override
            public Department getDepartment() {
                return new Department();
            }
        });
        inject(controller, "billItemFacade", new BillItemFacade() {
            @Override
            public void create(BillItem entity) {
            }

            @Override
            public void edit(BillItem entity) {
            }
        });
        inject(controller, "billFacade", new BillFacade() {
            @Override
            public void edit(Bill entity) {
            }
        });
        inject(controller, "pharmacyBean", new PharmacyBean() {
            @Override
            public boolean deductFromStock(Stock stock, double qty, PharmaceuticalBillItem pbi, Department d) {
                return stock != failing.getPharmaceuticalBillItem().getStock();
            }
        });
        inject(controller, "auditService", new AuditService() {
            @Override
            public void logAudit(Object before, Object after, WebUser user, String entityType, String eventTrigger) {
            }
        });
        if (controller instanceof PharmacySaleController) {
            inject(controller, "userStockController", new UserStockController() {
                @Override
                public void retiredAllUserStockContainer(WebUser user) {
                }
            });
        }
        PreBill preBill = new PreBill();
        preBill.setDepartment(new Department());
        preBill.setBillItems(new ArrayList<>(Arrays.asList(kept, failing)));
        preBill.setNetTotal(2550.0);
        inject(controller, "preBill", preBill);

        Method step = controller.getClass().getDeclaredMethod("savePreBillItems");
        step.setAccessible(true);
        step.invoke(controller);
        return preBill;
    }

    private void assertQuotedRateKept(Object controller) throws Exception {
        TwoStepRates rates = new TwoStepRates();
        BillItem kept = line(5000);
        BillItem failing = line(100);

        Bill bill = deductStock(controller, rates, kept, failing);

        String name = controller.getClass().getSimpleName();
        assertEquals(0, rates.rangesChosen, name);
        assertEquals(2500.0, kept.getDiscount(), 0.001, name);
        assertEquals(0.0, failing.getGrossValue(), 0.001, name);
        assertEquals(0.0, failing.getNetValue(), 0.001, name);
        assertEquals(5000.0, bill.getTotal(), 0.001, name);
        assertEquals(2500.0, bill.getDiscount(), 0.001, name);
        assertEquals(2500.0, bill.getNetTotal(), 0.001, name);
    }

    @Test
    void retailSaleKeepsTheQuotedFlatRate() throws Exception {
        assertQuotedRateKept(new PharmacySaleController());
    }

    @Test
    void retailSaleForCashierCopyKeepsTheQuotedFlatRate() throws Exception {
        assertQuotedRateKept(new PharmacySaleForCashierController());
    }

    // Other schemes are worked out again from the stock of each line, as before.
    @Test
    void anOrdinarySchemeIsWorkedOutAgain() throws Exception {
        TwoStepRates rates = new TwoStepRates();
        rates.flatRate = false;
        BillItem kept = line(5000);
        kept.getPharmaceuticalBillItem().getStock().getItemBatch().setRetailsaleRate(6000);

        Bill bill = deductStock(new PharmacySaleController(), rates, kept, line(100));

        // No scheme is selected, so there is no discount, and the price of the batch is read again.
        assertEquals(6000.0, kept.getRate(), 0.001);
        assertEquals(6000.0, bill.getNetTotal(), 0.001);
    }
}
