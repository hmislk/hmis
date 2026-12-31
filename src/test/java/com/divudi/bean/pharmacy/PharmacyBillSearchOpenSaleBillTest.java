package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.BillFacade;
import com.divudi.service.BillService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One open of a sale bill from the bill search reads the bill exactly one time.
 */
public class PharmacyBillSearchOpenSaleBillTest {

    @Test
    public void openingASaleBillById_loadsItOnce() throws ReflectiveOperationException {
        Bill sale = new BilledBill();
        List<Object> loads = new ArrayList<>();

        PharmacyBillSearch page = new PharmacyBillSearch();
        page.setBillFacade(new BillFacade() {
            @Override
            public Bill findWithoutCache(Object id) {
                loads.add(id);
                return sale;
            }
        });
        Field billService = PharmacyBillSearch.class.getDeclaredField("billService");
        billService.setAccessible(true);
        billService.set(page, new BillService() {
            @Override
            public Bill reloadBill(Long billId) {
                throw new AssertionError("the bill must be read through the facade only");
            }

            @Override
            public Bill reloadBill(Bill bill) {
                throw new AssertionError("the bill must be read through the facade only");
            }
        });
        page.setPrintPreview(true);

        String outcome = page.navigatePharmacyReprintRetailBillById(1L);

        assertEquals(Collections.singletonList(1L), loads);
        assertSame(sale, page.getBill());
        assertEquals(Long.valueOf(1L), page.getBillId());
        assertFalse(page.isPrintPreview());
        assertTrue(outcome.startsWith("/pharmacy/pharmacy_reprint_bill_sale?"), outcome);
    }

    @Test
    public void openingWithoutAnId_loadsNothingAndStaysOnThePage() {
        List<Object> loads = new ArrayList<>();
        PharmacyBillSearch page = new PharmacyBillSearch();
        page.setBillFacade(new BillFacade() {
            @Override
            public Bill findWithoutCache(Object id) {
                loads.add(id);
                return new BilledBill();
            }
        });
        RecordingFacesContext context = new RecordingFacesContext();
        context.install();
        try {
            assertNull(page.navigatePharmacyReprintRetailBillById(null));
        } finally {
            context.uninstall();
        }

        assertTrue(loads.isEmpty());
        assertNull(page.getBill());
        assertEquals(Collections.singletonList("No Bill Selected"), context.messages);
    }
}
