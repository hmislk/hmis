package com.divudi.bean.pharmacy;

import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.service.pharmacy.PharmacyCostingService;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class TransferRequestTotalsTest {

    private static final double DELTA = 0.0001;

    private final TransferRequestController controller = new TransferRequestController();
    private Bill request;
    private BillItem first;
    private BillItem second;

    @BeforeEach
    public void setUp() throws Exception {
        Field service = TransferRequestController.class.getDeclaredField("pharmacyCostingService");
        service.setAccessible(true);
        service.set(controller, new PharmacyCostingService());

        request = new BilledBill();
        first = line(1, "300");
        second = line(2, "50");
        controller.setTransferRequestBillPre(request);
        controller.setBillItems(new ArrayList<>(Arrays.asList(first, second)));
        controller.onEdit(first);
        controller.onEdit(second);
    }

    private static BillItem line(double qty, String rate) {
        BillItem bi = new BillItem();
        bi.setItem(new Amp());
        bi.getPharmaceuticalBillItem();
        bi.setQty(qty);
        bi.getBillItemFinanceDetails().setLineGrossRate(new BigDecimal(rate));
        return bi;
    }

    private void assertTotals(double total) {
        assertEquals(total, request.getTotal(), DELTA);
        assertEquals(total, request.getNetTotal(), DELTA);
        assertEquals(total, request.getBillFinanceDetails().getNetTotal().doubleValue(), DELTA);
        double lines = 0;
        for (BillItem bi : controller.getBillItems()) {
            BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
            assertEquals(fd.getLineNetTotal().doubleValue(), fd.getNetTotal().doubleValue(), DELTA);
            assertEquals(fd.getLineNetTotal().doubleValue(), bi.getNetValue(), DELTA);
            lines += bi.getNetValue();
        }
        assertEquals(total, lines, DELTA);
    }

    private void editRate(BillItem bi, String rate) {
        bi.getBillItemFinanceDetails().setLineGrossRate(new BigDecimal(rate));
        controller.onLineGrossRateChange(bi);
    }

    @Test
    public void addedLines_totalsMatchLines() {
        assertTotals(400);
    }

    @Test
    public void rateEdit_updatesNetTotal() {
        editRate(first, "250");

        assertTotals(350);
    }

    @Test
    public void quantityEditAndRemove_keepTotalsConsistent() {
        editRate(first, "250");
        first.setQty(3.0);
        controller.onEdit(first);
        assertTotals(850);

        controller.remove(second);
        assertTotals(750);
    }

    @Test
    public void savedLineWithOldNetTotal_isCorrectedOnRecalculation() {
        first.getBillItemFinanceDetails().setNetTotal(new BigDecimal("999"));

        controller.onEdit(second);

        assertTotals(400);
    }
}
