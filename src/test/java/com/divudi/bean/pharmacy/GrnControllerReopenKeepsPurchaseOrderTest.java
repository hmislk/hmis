package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.ItemBatch;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.PharmacyBean;
import com.divudi.ejb.PharmacyCalculation;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A saved GRN that is opened again must keep its own purchase order, not get a
 * new empty bill or the order of the GRN that was opened before it.
 */
class GrnControllerReopenKeepsPurchaseOrderTest {

    private static class RecordingBillFacade extends BillFacade {

        final List<Bill> created = new ArrayList<>();
        final List<Bill> edited = new ArrayList<>();
        final Map<Object, Bill> stored = new HashMap<>();
        private long nextId = 500;

        @Override
        public void create(Bill bill) {
            created.add(bill);
            bill.setId(nextId++);
            stored.put(bill.getId(), bill);
        }

        @Override
        public void edit(Bill bill) {
            edited.add(bill);
        }

        @Override
        public Bill findWithoutCache(Object id) {
            return stored.get(id);
        }
    }

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final RecordingBillFacade billFacade = new RecordingBillFacade();
    private GrnController controller;
    private final List<Object> itemWrites = new ArrayList<>();
    private int stockCalls;

    @BeforeEach
    void setUp() throws Exception {
        faces.install();
        controller = new GrnController();
        final WebUser user = new WebUser();
        user.setInstitution(new Institution());
        inject("sessionController", new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return user;
            }

            @Override
            public Department getDepartment() {
                return null;
            }

            @Override
            public Institution getInstitution() {
                return null;
            }
        });
        inject("webUserController", new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return true;
            }
        });
        inject("billFacade", billFacade);
        inject("billItemFacade", new BillItemFacade() {
            @Override
            public void create(BillItem item) {
                itemWrites.add(item);
            }

            @Override
            public void edit(BillItem item) {
                itemWrites.add(item);
            }
        });
        inject("pharmaceuticalBillItemFacade", new PharmaceuticalBillItemFacade() {
            @Override
            public void create(PharmaceuticalBillItem item) {
                itemWrites.add(item);
            }

            @Override
            public void edit(PharmaceuticalBillItem item) {
                itemWrites.add(item);
            }

            @Override
            public List<PharmaceuticalBillItem> getPharmaceuticalBillItems(Bill bill) {
                return new ArrayList<>();
            }
        });
        inject("paymentFacade", new PaymentFacade() {
            @Override
            public void create(Payment payment) {
            }
        });
        inject("billNumberBean", new BillNumberGenerator() {
            @Override
            public String institutionBillNumberGenerator(Department dep, BillType billType,
                    BillClassType billClassType, BillNumberSuffix suffix) {
                return "D1";
            }

            @Override
            public String institutionBillNumberGenerator(Institution ins, BillType billType,
                    BillClassType billClassType, BillNumberSuffix suffix) {
                return "I1";
            }
        });
        inject("pharmacyCalculation", new PharmacyCalculation() {
            @Override
            public String errorCheck(Bill bill, List<BillItem> items) {
                return "";
            }

            @Override
            public ItemBatch saveItemBatch(BillItem item) {
                stockCalls++;
                return new ItemBatch();
            }

            @Override
            public void editBillItem(PharmaceuticalBillItem item, WebUser user) {
            }

            @Override
            public void calculateRetailSaleValueAndFreeValueAtPurchaseRate(Bill bill) {
            }
        });
        inject("pharmacyBean", new PharmacyBean() {
            @Override
            public Stock addToStock(PharmaceuticalBillItem item, double qty, Department department) {
                stockCalls++;
                return new Stock();
            }
        });
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    @Test
    void reopenedGrnKeepsItsPurchaseOrderOnSave() {
        Bill po = purchaseOrder(10L);
        Bill grn = savedGrn(20L, po);

        reopen(grn);
        save(grn);

        assertSame(po, grn.getReferenceBill());
    }

    @Test
    void secondReopenedGrnKeepsItsOwnPurchaseOrder() {
        Bill poA = purchaseOrder(10L);
        Bill poB = purchaseOrder(11L);
        Bill grnA = savedGrn(20L, poA);
        Bill grnB = savedGrn(21L, poB);

        reopen(grnA);
        save(grnA);
        reopen(grnB);
        save(grnB);

        assertSame(poA, grnA.getReferenceBill());
        assertSame(poB, grnB.getReferenceBill());
    }

    @Test
    void grnWithoutPurchaseOrderIsNotLinkedToAnEarlierOneOrToANewBill() {
        Bill grnA = savedGrn(20L, purchaseOrder(10L));
        Bill grn = savedGrn(22L, null);

        reopen(grnA);
        save(grnA);
        billFacade.created.clear();
        billFacade.edited.clear();

        reopen(grn);
        save(grn);

        assertNull(grn.getReferenceBill());
        assertTrue(billFacade.created.isEmpty());
        assertTrue(billFacade.edited.stream().allMatch(b -> b == grn));
    }

    @Test
    void newGrnFromPurchaseOrderGetsThatPurchaseOrder() {
        Bill po = purchaseOrder(10L);
        controller.setApproveBill(po);

        controller.navigateToResiveWithSaveApprove();
        Bill grn = controller.getCurrentGrnBillPre();
        controller.requestWithSaveApprove();

        assertSame(po, grn.getReferenceBill());
        assertEquals(1, billFacade.created.size());
        assertSame(grn, billFacade.created.get(0));
    }

    @Test
    void approvingGrnWithoutPurchaseOrderWritesNoOtherBill() {
        Bill grn = savedGrn(22L, null);

        reopen(grn);
        approve(grn);

        assertEquals(BillTypeAtomic.PHARMACY_GRN, grn.getBillTypeAtomic());
        assertTrue(billFacade.created.isEmpty());
        assertTrue(billFacade.edited.stream().allMatch(b -> b == grn));
    }

    @Test
    void approvingReopenedGrnClosesItsOwnPurchaseOrder() {
        Bill po = purchaseOrder(10L);
        Bill grn = savedGrn(20L, po);

        reopen(grn);
        approve(grn);

        assertTrue(po.isFullyIssued());
        assertTrue(billFacade.edited.stream().allMatch(b -> b == grn || b == po));
    }

    @Test
    void saveIsRefusedAfterAnotherPurchaseOrderWasReceived() {
        Bill poA = purchaseOrder(10L);
        Bill grn = savedGrn(20L, poA);
        reopen(grn);
        receiveAnotherPurchaseOrder(purchaseOrder(11L));

        controller.requestWithSaveApprove();

        assertRefusedAndUnchanged(grn, poA);
    }

    @Test
    void approveIsRefusedAfterAnotherPurchaseOrderWasReceived() {
        Bill poA = purchaseOrder(10L);
        Bill grn = savedGrn(20L, poA);
        reopen(grn);
        receiveAnotherPurchaseOrder(purchaseOrder(11L));

        controller.approveGrnWithSaveApprove();

        assertRefusedAndUnchanged(grn, poA);
    }

    @Test
    void reopenedGrnCanBeSavedASecondTime() {
        Bill po = purchaseOrder(10L);
        Bill grn = savedGrn(20L, po);

        reopen(grn);
        save(grn);
        save(grn);

        assertSame(po, grn.getReferenceBill());
    }

    @Test
    void saveIsRefusedAfterTheSameOrderWasReceivedAgain() {
        Bill po = purchaseOrder(10L);
        Bill grn = savedGrn(20L, po);
        reopen(grn);
        receiveAnotherPurchaseOrder(po);

        controller.requestWithSaveApprove();

        assertRefusedAndUnchanged(grn, po);
    }

    @Test
    void approveIsRefusedAfterTheSameOrderWasReceivedAgain() {
        Bill po = purchaseOrder(10L);
        Bill grn = savedGrn(20L, po);
        reopen(grn);
        receiveAnotherPurchaseOrder(po);

        controller.approveGrnWithSaveApprove();

        assertRefusedAndUnchanged(grn, po);
    }

    @Test
    void saveIsRefusedWhenOnlyTheSessionOrderChanged() {
        Bill po = purchaseOrder(10L);
        Bill grn = savedGrn(20L, po);
        reopen(grn);
        controller.setApproveBill(purchaseOrder(11L));

        controller.requestWithSaveApprove();

        assertRefusedAndUnchanged(grn, po);
    }

    @Test
    void newGrnCanBeSavedASecondTime() {
        Bill po = purchaseOrder(10L);
        controller.setApproveBill(po);
        controller.navigateToResiveWithSaveApprove();
        Bill grn = controller.getCurrentGrnBillPre();

        save(grn);
        save(grn);

        assertSame(po, grn.getReferenceBill());
        assertEquals(1, billFacade.created.size());
    }

    @Test
    void approveKeepsAChangeAnotherUserMadeToTheOrder() {
        Bill loaded = purchaseOrder(10L);
        Bill grn = savedGrn(20L, loaded);
        reopen(grn);
        Bill fresh = purchaseOrder(10L);
        fresh.setBillClosed(true);

        approve(grn);

        assertTrue(billFacade.edited.stream().anyMatch(b -> b == fresh));
        assertTrue(billFacade.edited.stream().noneMatch(b -> b == loaded));
        assertTrue(fresh.isBillClosed());
        assertTrue(fresh.isFullyIssued());
    }

    /** What Receive on an order leaves in the session: that order and new item lines. */
    private void receiveAnotherPurchaseOrder(Bill po) {
        controller.setApproveBill(po);
        controller.navigateToResive();
        List<BillItem> items = new ArrayList<>(savedGrn(30L, po).getBillItems());
        items.get(0).setTmpQty(5);
        controller.setBillItems(items);
    }

    private void assertRefusedAndUnchanged(Bill grn, Bill po) {
        assertTrue(faces.messages.contains(
                "Another GRN or purchase order was opened after this GRN. Open this GRN again from the list."),
                faces.messages.toString());
        assertSame(po, grn.getReferenceBill());
        assertEquals(BillTypeAtomic.PHARMACY_GRN_PRE, grn.getBillTypeAtomic());
        assertEquals(1, grn.getBillItems().size());
        assertEquals(Long.valueOf(2000L), grn.getBillItems().get(0).getId());
        assertTrue(billFacade.created.isEmpty());
        assertTrue(billFacade.edited.isEmpty());
        assertTrue(itemWrites.isEmpty());
        assertEquals(0, stockCalls);
    }

    private void reopen(Bill grn) {
        controller.setCurrentGrnBillPre(grn);
        controller.navigateToEditGrn();
    }

    private void save(Bill grn) {
        faces.messages.clear();
        int before = billFacade.edited.size();
        controller.requestWithSaveApprove();
        assertTrue(faces.messages.contains("GRN Saved"), faces.messages.toString());
        assertEditedSince(before, grn);
    }

    private void approve(Bill grn) {
        faces.messages.clear();
        int before = billFacade.edited.size();
        controller.approveGrnWithSaveApprove();
        assertTrue(faces.messages.contains("GRN Finalized"), faces.messages.toString());
        assertEditedSince(before, grn);
    }

    private void assertEditedSince(int before, Bill grn) {
        assertTrue(billFacade.edited.subList(before, billFacade.edited.size()).stream().anyMatch(b -> b == grn));
    }

    private Bill purchaseOrder(Long id) {
        Bill po = new BilledBill();
        po.setId(id);
        po.setPaymentMethod(PaymentMethod.Cash);
        billFacade.stored.put(id, po);
        return po;
    }

    private Bill savedGrn(Long id, Bill po) {
        Bill grn = new BilledBill();
        grn.setId(id);
        grn.setBillType(BillType.PharmacyGrnBill);
        grn.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN_PRE);
        grn.setPaymentMethod(PaymentMethod.Cash);
        grn.setInvoiceNumber("INV");
        grn.setReferenceBill(po);
        billFacade.stored.put(id, grn);

        PharmaceuticalBillItem pbi = new PharmaceuticalBillItem();
        pbi.setQtyInUnit(5);
        BillItem item = new BillItem();
        item.setId(id * 100);
        item.setPharmaceuticalBillItem(pbi);
        pbi.setBillItem(item);
        List<BillItem> items = new ArrayList<>();
        items.add(item);
        grn.setBillItems(items);
        return grn;
    }

    private void inject(String name, Object value) throws Exception {
        Field field = GrnController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(controller, value);
    }
}
