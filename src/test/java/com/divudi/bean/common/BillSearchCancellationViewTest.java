package com.divudi.bean.common;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.pharmacy.PharmacyBillSearch;
import com.divudi.core.data.BillType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillComponent;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.service.BillService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The view of a transfer issue cancellation document shows the cancelled issue with its
 * cancellation, also when the cancellation has no reference bill.
 */
public class BillSearchCancellationViewTest {

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = BillSearch.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static BillSearch search(PharmacyBillSearch page) throws Exception {
        BillSearch search = new BillSearch();
        set(search, "pharmacyBillSearch", page);
        set(search, "billBean", new BillBeanController() {
            @Override
            public Bill fetchBill(Long id) {
                return null;
            }

            @Override
            public List<Bill> fetchIndividualBillsOfBatchBill(Bill batchBill) {
                return new ArrayList<>();
            }

            @Override
            public List<Bill> fetchRefundBillsOfBilledBill(Bill billedBill) {
                return new ArrayList<>();
            }

            @Override
            public List<BillComponent> fetchBillComponents(Bill b) {
                return new ArrayList<>();
            }

            @Override
            public List<Payment> fetchBillPayments(Bill bill) {
                return new ArrayList<>();
            }
        });
        set(search, "billService", new BillService() {
            @Override
            public List<BillItem> fetchBillItems(Bill b) {
                return new ArrayList<>();
            }

            @Override
            public List<PharmaceuticalBillItem> fetchPharmaceuticalBillItems(Bill b) {
                return new ArrayList<>();
            }

            @Override
            public List<PatientInvestigation> fetchPatientInvestigations(Bill b) {
                return new ArrayList<>();
            }

            @Override
            public List<BillFee> fetchBillFees(Bill b) {
                return new ArrayList<>();
            }

            @Override
            public List<Bill> fetchAllReferanceBills(Bill b) {
                return new ArrayList<>();
            }
        });
        return search;
    }

    private static void assertShows(Bill issue, Bill cancellation) throws Exception {
        PharmacyBillSearch page = new PharmacyBillSearch();
        BillSearch search = search(page);
        search.setBill(cancellation);
        page.setPrintPreview(false);

        search.navigateToPharmacyIssueCancelled();

        assertSame(issue, page.getBill());
        assertSame(cancellation, page.getBill().getCancelledBill());
        assertTrue(page.isPrintPreview());
    }

    private static Bill cancellation() {
        Bill b = new CancelledBill();
        b.setId(3L);
        b.setBillType(BillType.PharmacyTransferIssue);
        return b;
    }

    @Test
    public void cancellationWithABilledBillOnly_showsTheCancelledIssue() throws Exception {
        Bill issue = new BilledBill();
        issue.setId(2L);
        Bill cancellation = cancellation();
        cancellation.setBilledBill(issue);

        assertShows(issue, cancellation);
    }

    @Test
    public void cancellationWithAReferenceBill_showsThatBill() throws Exception {
        Bill issue = new BilledBill();
        issue.setId(2L);
        Bill cancellation = cancellation();
        cancellation.setReferenceBill(issue);

        assertShows(issue, cancellation);
    }

    @Test
    public void cancellationWithNoOriginalBill_opensNoPageAndLeavesThePageBeanAsItWas() throws Exception {
        Bill earlier = new BilledBill();
        PharmacyBillSearch page = new PharmacyBillSearch();
        BillSearch search = search(page);
        search.setBill(cancellation());
        page.setBill(earlier);
        page.setPrintPreview(true);
        RecordingFacesContext faces = new RecordingFacesContext();
        faces.install();
        try {
            assertNull(search.navigateToPharmacyIssueCancelled());
        } finally {
            faces.uninstall();
        }

        assertSame(earlier, page.getBill());
        assertTrue(page.isPrintPreview());
        assertEquals(1, faces.messages.size());
    }
}
