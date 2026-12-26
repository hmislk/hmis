package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.pharmacy.ItemBatch;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.facade.BillFacade;
import com.divudi.service.BillService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A transfer receive cancel gives the stock back to the porter, and a cancelled
 * receive no longer counts as received. All data is synthetic.
 */
class TransferReceiveCancelPorterStockTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final AtomicInteger billWrites = new AtomicInteger();

    @BeforeEach
    void setUp() {
        faces.install();
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static Stock porterStock() {
        Stock s = new Stock();
        s.setStaff(new Staff());
        return s;
    }

    private static BillItem line(double qty, Stock staffStock) {
        Item item = new Item();
        item.setName("Synthetic item");
        BillItem bi = new BillItem();
        bi.setItem(item);
        bi.setQty(qty);
        PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();
        ItemBatch batch = new ItemBatch();
        batch.setCostRate(1.0);
        phi.setItemBatch(batch);
        phi.setQty(qty);
        phi.setStaffStock(staffStock);
        return bi;
    }

    private static BillItem receiveLine(Stock ownStock, Stock issueLineStock) {
        BillItem bi = line(5, ownStock);
        bi.setReferanceBillItem(line(-5, issueLineStock));
        return bi;
    }

    private TransferReceiveCancellationController page(Bill receive) throws Exception {
        TransferReceiveCancellationController page = new TransferReceiveCancellationController();
        set(page, "billFacade", new BillFacade() {
            @Override
            public Bill find(Object id) {
                return receive;
            }

            @Override
            public void create(Bill b) {
                billWrites.incrementAndGet();
            }

            @Override
            public void edit(Bill b) {
                billWrites.incrementAndGet();
            }
        });
        set(page, "sessionController", new SessionController());
        set(page, "webUserController", new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return true;
            }
        });
        page.setOriginalReceiveBillId(1L);
        return page;
    }

    private static Bill receiveBill(BillItem... lines) {
        BilledBill b = new BilledBill();
        b.setId(1L);
        b.setBillItems(new ArrayList<>(Arrays.asList(lines)));
        return b;
    }

    private static Stock previewStaffStock(TransferReceiveCancellationController page) {
        return page.getCancellationBillItems().get(0).getPharmaceuticalBillItem().getStaffStock();
    }

    @Test
    void lineWithItsOwnPorterStockUsesIt() throws Exception {
        Stock own = porterStock();
        TransferReceiveCancellationController page = page(receiveBill(receiveLine(own, porterStock())));

        assertFalse(page.navigateToCancellationPreviewById().isEmpty());
        assertSame(own, previewStaffStock(page));
    }

    @Test
    void oldLineWithoutPorterStockUsesTheIssueLines() throws Exception {
        Stock issued = porterStock();
        TransferReceiveCancellationController page = page(receiveBill(receiveLine(null, issued)));

        assertFalse(page.navigateToCancellationPreviewById().isEmpty());
        assertSame(issued, previewStaffStock(page));
    }

    @Test
    void oneLineWithoutPorterStockRefusesTheWholeCancelBeforeAnyWrite() throws Exception {
        Bill receive = receiveBill(receiveLine(porterStock(), porterStock()), receiveLine(null, null));
        TransferReceiveCancellationController page = page(receive);

        assertEquals("", page.navigateToCancellationPreviewById());

        page.setOriginalReceiveBill(receive);
        page.setCancellationReason("synthetic reason");
        page.confirmCancellation();

        assertEquals(0, billWrites.get());
        assertFalse(receive.isCancelled());
        assertEquals(2, faces.messages.size());
        assertTrue(faces.messages.get(1).contains("Nothing was changed"));
    }

    @Test
    void openingAnotherReceiveDoesNotShowTheLastCancellation() throws Exception {
        TransferReceiveCancellationController page = page(receiveBill(receiveLine(porterStock(), porterStock())));
        page.setPrintPreview(true);
        page.setCancellationReason("reason of the last cancellation");

        assertFalse(page.navigateToCancellationPreviewById().isEmpty());
        assertFalse(page.isPrintPreview());
        assertNull(page.getCancellationReason());
    }

    @Test
    void cancelledReceiveIsNotCountedAsReceived() throws Exception {
        BilledBill issue = new BilledBill();
        issue.setId(10L);
        BillItem issued = line(-5, porterStock());
        issued.setId(11L);
        issued.setBill(issue);
        BillItem received = line(5, null);
        received.setReferanceBillItem(issued);
        BilledBill receive = new BilledBill();
        receive.setId(20L);
        receive.setBillType(BillType.PharmacyTransferReceive);

        TransferReceiveController controller = new TransferReceiveController();
        set(controller, "billFacade", new BillFacade() {
            @Override
            public Bill find(Object id) {
                return issue;
            }

            @Override
            public List<Bill> findByJpql(String jpql, Map<String, Object> params, TemporalType type) {
                return Collections.singletonList(receive);
            }
        });
        set(controller, "billService", new BillService() {
            @Override
            public List<BillItem> fetchBillItems(Bill b) {
                return Collections.singletonList(b == issue ? issued : received);
            }
        });

        assertTrue(controller.isAlreadyReceived(issue));
        receive.setCancelled(true);
        assertFalse(controller.isAlreadyReceived(issue));
    }
}
