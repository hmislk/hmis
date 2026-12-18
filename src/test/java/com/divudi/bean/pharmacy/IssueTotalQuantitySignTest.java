package com.divudi.bean.pharmacy;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.Ampp;
import com.divudi.core.entity.pharmacy.ItemBatch;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.service.pharmacy.PharmacyCostingService;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Issue #27031: on an issue row all quantity fields of the item finance
 * details are negative, and on its cancel row all of them are positive.
 */
class IssueTotalQuantitySignTest {

    private static void inject(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static void invoke(Object target, String name, BillItem bi) throws Exception {
        Method m = target.getClass().getDeclaredMethod(name, BillItem.class);
        m.setAccessible(true);
        m.invoke(target, bi);
    }

    private static ItemBatch batch(Item item) {
        ItemBatch b = new ItemBatch();
        b.setItem(item);
        b.setPurcahseRate(8.0);
        b.setCostRate(8.0);
        b.setRetailsaleRate(10.0);
        b.setWholesaleRate(9.0);
        return b;
    }

    private static BillItem lineFor(Item item) {
        BillItem bi = new BillItem();
        bi.setItem(item);
        PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
        ph.setBillItem(bi);
        ph.setItemBatch(batch(item));
        bi.setPharmaceuticalBillItem(ph);
        return bi;
    }

    private static PharmacyIssueController disposalController() throws Exception {
        PharmacyIssueController c = new PharmacyIssueController();
        inject(c, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return defaultValue;
            }
        });
        inject(c, "pharmacyCostingService", new PharmacyCostingService());
        return c;
    }

    private static void assertQuantities(BillItemFinanceDetails fd, double packs, double units) {
        assertEquals(0, BigDecimal.valueOf(packs).compareTo(fd.getQuantity()), "quantity was " + fd.getQuantity());
        assertEquals(0, BigDecimal.valueOf(packs).compareTo(fd.getTotalQuantity()), "totalQuantity was " + fd.getTotalQuantity());
        assertEquals(0, BigDecimal.valueOf(units).compareTo(fd.getQuantityByUnits()), "quantityByUnits was " + fd.getQuantityByUnits());
        assertEquals(0, BigDecimal.valueOf(units).compareTo(fd.getTotalQuantityByUnits()), "totalQuantityByUnits was " + fd.getTotalQuantityByUnits());
    }

    @Test
    void disposalIssueRowHasAllQuantitiesNegative() throws Exception {
        BillItem bi = lineFor(new Amp());
        bi.setQty(3.0);

        invoke(disposalController(), "updateFinancialsForIssue", bi);

        assertQuantities(bi.getBillItemFinanceDetails(), -3, -3);
    }

    @Test
    void disposalIssueRowOfPackItemHasAllQuantitiesNegative() throws Exception {
        Ampp pack = new Ampp();
        pack.setDblValue(10.0);
        BillItem bi = lineFor(pack);
        bi.setQty(2.0);

        PharmacyIssueController c = disposalController();
        invoke(c, "updateFinancialsForIssue", bi);
        // A second run (quantity change, rate recalculation) keeps the signs.
        invoke(c, "updateFinancialsForIssue", bi);

        assertQuantities(bi.getBillItemFinanceDetails(), -2, -20);
    }

    @Test
    void disposalIssueCancelRowHasAllQuantitiesPositive() throws Exception {
        BillItem bi = lineFor(new Amp());
        bi.setQty(1.0);
        invoke(disposalController(), "updateFinancialsForIssue", bi);

        BillItemFinanceDetails cancel = new BillItemFinanceDetails().invertValue(bi.getBillItemFinanceDetails());

        assertQuantities(cancel, 1, 1);
    }

    private static BillItem transferLine(double packs) {
        BillItem bi = lineFor(new Amp());
        BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
        fd.setUnitsPerPack(BigDecimal.ONE);
        fd.setLineGrossRate(BigDecimal.valueOf(8.0));
        fd.setQuantity(BigDecimal.valueOf(packs));
        fd.setTotalQuantity(BigDecimal.valueOf(packs));
        return bi;
    }

    @Test
    void transferIssueForRequestsRowHasAllQuantitiesNegative() throws Exception {
        BillItem bi = transferLine(4);

        TransferIssueForRequestsController c = new TransferIssueForRequestsController();
        invoke(c, "updateBillItemRateAndValue", bi);
        // Save for approval and settle both run it; the signs must not flip.
        invoke(c, "updateBillItemRateAndValue", bi);

        assertQuantities(bi.getBillItemFinanceDetails(), -4, -4);
    }

    @Test
    void transferIssueForRequestsCancelRowHasAllQuantitiesPositive() throws Exception {
        BillItem bi = transferLine(4);
        invoke(new TransferIssueForRequestsController(), "updateBillItemRateAndValue", bi);

        BillItemFinanceDetails cancel = new BillItemFinanceDetails().invertValue(bi.getBillItemFinanceDetails());

        assertQuantities(cancel, 4, 4);
    }
}
