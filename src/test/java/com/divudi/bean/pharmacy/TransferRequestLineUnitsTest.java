package com.divudi.bean.pharmacy;

import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.Ampp;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.Vmpp;
import com.divudi.service.pharmacy.PharmacyCostingService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class TransferRequestLineUnitsTest {

    private static final double DELTA = 0.0001;

    private final PharmacyCostingService service = new PharmacyCostingService();

    private static BillItemFinanceDetails line(Item item, double packSize, String qty,
            String grossRate, String retailRate) {
        item.setDblValue(packSize);
        BillItem bi = new BillItem();
        bi.setItem(item);
        bi.getPharmaceuticalBillItem();
        BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
        fd.setQuantity(new BigDecimal(qty));
        fd.setLineGrossRate(new BigDecimal(grossRate));
        fd.setRetailSaleRate(new BigDecimal(retailRate));
        return fd;
    }

    private void recalculate(BillItemFinanceDetails fd) {
        service.recalculateFinancialsBeforeAddingBillItem(fd);
        TransferRequestController.applyPackLineUnits(fd);
    }

    private static void assertLine(BillItemFinanceDetails fd, double units, double purchaseRate,
            double retailRate, double retailPackRate, double retailValue) {
        PharmaceuticalBillItem pbi = fd.getBillItem().getPharmaceuticalBillItem();
        assertEquals(units, fd.getTotalQuantityByUnits().doubleValue(), DELTA);
        assertEquals(purchaseRate, pbi.getPurchaseRate(), DELTA);
        assertEquals(purchaseRate, fd.getLineCostRate().doubleValue(), DELTA);
        assertEquals(retailRate, pbi.getRetailRate(), DELTA);
        assertEquals(retailRate, fd.getRetailSaleRatePerUnit().doubleValue(), DELTA);
        assertEquals(retailPackRate, pbi.getRetailRatePack(), DELTA);
        assertEquals(retailValue, pbi.getRetailValue(), DELTA);
        assertEquals(retailValue, pbi.getRetailPackValue(), DELTA);
    }

    @Test
    public void packLine_retailValueIsUnitsTimesUnitRate_alsoAfterQuantityEdit() {
        BillItemFinanceDetails fd = line(new Ampp(), 10, "2", "80", "120");

        recalculate(fd);
        assertLine(fd, 20, 8, 12, 120, 240);
        assertEquals(160, fd.getLineGrossTotal().doubleValue(), DELTA);

        fd.setQuantity(new BigDecimal("3"));
        recalculate(fd);
        assertLine(fd, 30, 8, 12, 120, 360);
    }

    @Test
    public void virtualPackLine_usesPackSize() {
        BillItemFinanceDetails fd = line(new Vmpp(), 10, "2", "80", "120");

        recalculate(fd);
        assertLine(fd, 20, 8, 12, 120, 240);
    }

    @Test
    public void unitLine_keepsRates() {
        BillItemFinanceDetails fd = line(new Amp(), 0, "3", "8", "12");

        recalculate(fd);
        assertLine(fd, 3, 8, 12, 12, 36);
    }
}
